package com.kyawminlwin.prometheus;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;

import java.util.ArrayList;
import java.util.List;

final class PlanStore {
    private final UnlockStore database;

    PlanStore(UnlockStore database) {
        this.database = database;
    }

    // Lazily upgrade existing installations, including unfinished sessions.
    private SQLiteDatabase withFocus() {
        SQLiteDatabase db = database.getWritableDatabase();
        db.execSQL("CREATE TABLE IF NOT EXISTS focus_ledger(task_id TEXT PRIMARY KEY NOT NULL, "
                + "pause_at INTEGER, excluded_ms INTEGER NOT NULL DEFAULT 0, changed_at INTEGER NOT NULL)");
        return db;
    }

    static void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE daily_plans (plan_date TEXT PRIMARY KEY NOT NULL, "
                + "available_minutes INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE plan_tasks (id TEXT PRIMARY KEY NOT NULL, "
                + "scheduled_date TEXT NOT NULL, position INTEGER NOT NULL, title TEXT NOT NULL, "
                + "description TEXT NOT NULL, category TEXT NOT NULL, minutes INTEGER NOT NULL, "
                + "max_points INTEGER NOT NULL, max_xp INTEGER NOT NULL, outcome TEXT NOT NULL, "
                + "verification TEXT NOT NULL, allow_partial INTEGER NOT NULL, "
                + "started_at INTEGER, submitted_at INTEGER, progress INTEGER, evidence TEXT, "
                + "CHECK (submitted_at IS NULL OR started_at IS NOT NULL))");
        db.execSQL("CREATE INDEX tasks_by_date ON plan_tasks (scheduled_date, position)");
        db.execSQL("CREATE UNIQUE INDEX one_active_session ON plan_tasks ((started_at IS NOT NULL)) "
                + "WHERE started_at IS NOT NULL AND submitted_at IS NULL");
    }

    void importPlan(DailyPlan plan) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues header = new ContentValues();
            header.put("plan_date", plan.date);
            header.put("available_minutes", plan.availableMinutes);
            // Rescheduling every task leaves an empty day. Reuse its header atomically.
            int reused = db.update("daily_plans", header,
                    "plan_date = ? AND NOT EXISTS (SELECT 1 FROM plan_tasks WHERE scheduled_date = ?)",
                    new String[] {plan.date, plan.date});
            if (reused == 0) {
                db.insertOrThrow("daily_plans", null, header);
            }
            for (int index = 0; index < plan.tasks.size(); index++) {
                DailyPlan.Task task = plan.tasks.get(index);
                ContentValues values = new ContentValues();
                values.put("id", task.id);
                values.put("scheduled_date", plan.date);
                values.put("position", index);
                values.put("title", task.title);
                values.put("description", task.description);
                values.put("category", task.category);
                values.put("minutes", task.minutes);
                values.put("max_points", task.points);
                values.put("max_xp", task.xp);
                values.put("outcome", task.outcome);
                values.put("verification", task.verification);
                values.put("allow_partial", task.partial);
                db.insertOrThrow("plan_tasks", null, values);
            }
            if (!new WeekStore(db).fits(plan.date))
                throw new android.database.sqlite.SQLiteConstraintException("Timetable conflict");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    List<ScheduledTask> tasksFor(String date) {
        List<ScheduledTask> tasks = new ArrayList<>();
        try (Cursor rows = withFocus().rawQuery(
                "SELECT id, title, description, category, minutes, max_points, max_xp, outcome, "
                        + "verification, allow_partial, started_at, submitted_at, progress, evidence, source, revision, f.pause_at, f.excluded_ms "
                        + "FROM plan_tasks LEFT JOIN focus_ledger f ON f.task_id=plan_tasks.id WHERE scheduled_date = ? ORDER BY position, id",
                new String[] {date})) {
            while (rows.moveToNext()) {
                DailyPlan.Task task = new DailyPlan.Task(rows.getString(0), rows.getString(1),
                        rows.getString(2), rows.getString(3), rows.getInt(4), rows.getInt(5),
                        rows.getInt(6), rows.getString(7), rows.getString(8), rows.getInt(9) != 0);
                tasks.add(new ScheduledTask(task, rows.isNull(10) ? null : rows.getLong(10),
                        rows.isNull(11) ? null : rows.getLong(11), rows.getInt(12), rows.getString(13),
                        rows.getString(14), rows.getInt(15), rows.isNull(16) ? null : rows.getLong(16),
                        rows.getLong(17)));
            }
        }
        return tasks;
    }

    boolean start(String id, long now) {
        ContentValues values = new ContentValues();
        values.put("started_at", now);
        return database.getWritableDatabase().update("plan_tasks", values,
                "id = ? AND started_at IS NULL AND NOT EXISTS (SELECT 1 FROM plan_tasks "
                        + "WHERE started_at IS NOT NULL AND submitted_at IS NULL)",
                new String[] {id}) == 1;
    }

    boolean pause(String id, long now) {
        SQLiteDatabase db = withFocus();
        db.beginTransaction();
        try {
            db.execSQL("INSERT OR IGNORE INTO focus_ledger(task_id, changed_at) "
                    + "SELECT id, started_at FROM plan_tasks WHERE id=? AND started_at IS NOT NULL "
                    + "AND submitted_at IS NULL", new Object[]{id});
            ContentValues values = new ContentValues();
            values.put("pause_at", now);
            values.put("changed_at", now);
            if (db.update("focus_ledger", values, "task_id=? AND pause_at IS NULL AND changed_at<=? "
                    + "AND EXISTS (SELECT 1 FROM plan_tasks WHERE id=task_id AND started_at IS NOT NULL "
                    + "AND submitted_at IS NULL)", new String[]{id, Long.toString(now)}) != 1) return false;
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    boolean resume(String id, long now) {
        try (SQLiteStatement stmt = withFocus().compileStatement(
                "UPDATE focus_ledger SET excluded_ms = excluded_ms + (? - pause_at), "
                + "pause_at = NULL, changed_at = ? WHERE task_id = ? AND pause_at <= ?")) {
            stmt.bindLong(1, now);
            stmt.bindLong(2, now);
            stmt.bindString(3, id);
            stmt.bindLong(4, now);
            return stmt.executeUpdateDelete() == 1;
        }
    }

    boolean move(String id, String date) {
        SQLiteDatabase db=database.getWritableDatabase();
        WeekStore calendar=new WeekStore(db);
        db.beginTransaction();
        try (SQLiteStatement stmt=db.compileStatement("UPDATE plan_tasks SET scheduled_date=?, revision=revision+1 "
                +"WHERE id=? AND started_at IS NULL AND submitted_at IS NULL")) {
            stmt.bindString(1,date);
            stmt.bindString(2,id);
            if(stmt.executeUpdateDelete()!=1 || !calendar.fits(date)) return false;
            db.execSQL("UPDATE week_events SET day=? WHERE id=? AND kind=0",new Object[]{date,id});
            db.setTransactionSuccessful();
            return true;
        } finally { db.endTransaction(); }
    }

    boolean submit(String id, int progress, String evidence, long now) {
        return submit(id, progress, evidence, "", now);
    }

    boolean submit(String id, int progress, String evidence, String source, long now) {
        if (source.length() > DailyPlan.MAX_EVIDENCE) return false;
        String note = evidence.trim();
        if (progress < 1 || progress > 100 || note.isEmpty() || note.length() > DailyPlan.MAX_EVIDENCE) {
            return false;
        }
        SQLiteDatabase db = withFocus();
        try (SQLiteStatement update = db.compileStatement(
                "UPDATE plan_tasks SET submitted_at = ?, progress = ?, evidence = ?, source = ? "
                        + "WHERE id = ? AND started_at IS NOT NULL AND submitted_at IS NULL "
                        + "AND (? = 100 OR allow_partial = 1) AND started_at <= ? "
                        + "AND NOT EXISTS (SELECT 1 FROM focus_ledger WHERE task_id = plan_tasks.id "
                        + "AND (pause_at IS NOT NULL OR changed_at > ?))")) {
            update.bindLong(1, now);
            update.bindLong(2, progress);
            update.bindString(3, note);
            update.bindString(4, source.trim());
            update.bindString(5, id);
            update.bindLong(6, progress);
            update.bindLong(7, now);
            update.bindLong(8, now);
            return update.executeUpdateDelete() == 1;
        }
    }

    boolean discardSession(String id) {
        ContentValues values = new ContentValues();
        values.putNull("started_at");
        SQLiteDatabase db = withFocus();
        db.beginTransaction();
        try {
            if (db.update("plan_tasks", values, "id = ? AND started_at IS NOT NULL "
                    + "AND submitted_at IS NULL", new String[]{id}) != 1) return false;
            db.delete("focus_ledger", "task_id=?", new String[]{id});
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    static final class ScheduledTask {
        final DailyPlan.Task task;
        final Long startedAt;
        final Long submittedAt;
        final int progress;
        final String evidence;
        final String source;
        final int revision;
        final Long pauseAt;
        final long excludedMs;

        boolean paused() { return pauseAt != null; }

        long focusedMs(long now) {
            if (startedAt == null) return 0L;
            long end = submittedAt != null ? submittedAt : pauseAt != null ? pauseAt : now;
            return Math.max(0L, end - startedAt - excludedMs);
        }

        ScheduledTask(DailyPlan.Task task, Long startedAt, Long submittedAt, int progress,
                String evidence, String source, int revision) {
            this(task, startedAt, submittedAt, progress, evidence, source, revision, null, 0);
        }

        private ScheduledTask(DailyPlan.Task task, Long startedAt, Long submittedAt, int progress,
                String evidence, String source, int revision, Long pauseAt, long excludedMs) {
            this.pauseAt = pauseAt;
            this.excludedMs = excludedMs;
            this.task = task;
            this.startedAt = startedAt;
            this.submittedAt = submittedAt;
            this.progress = progress;
            this.evidence = evidence;
            this.source = source;
            this.revision = revision;
        }
    }
}
