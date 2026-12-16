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
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    List<ScheduledTask> tasksFor(String date) {
        List<ScheduledTask> tasks = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(
                "SELECT id, title, description, category, minutes, max_points, max_xp, outcome, "
                        + "verification, allow_partial, started_at, submitted_at, progress, evidence, source, revision "
                        + "FROM plan_tasks WHERE scheduled_date = ? ORDER BY position, id",
                new String[] {date})) {
            while (rows.moveToNext()) {
                DailyPlan.Task task = new DailyPlan.Task(rows.getString(0), rows.getString(1),
                        rows.getString(2), rows.getString(3), rows.getInt(4), rows.getInt(5),
                        rows.getInt(6), rows.getString(7), rows.getString(8), rows.getInt(9) != 0);
                tasks.add(new ScheduledTask(task, rows.isNull(10) ? null : rows.getLong(10),
                        rows.isNull(11) ? null : rows.getLong(11), rows.getInt(12), rows.getString(13),
                        rows.getString(14), rows.getInt(15)));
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

    boolean move(String id, String date) {
        ContentValues values = new ContentValues();
        values.put("scheduled_date", date);
        return database.getWritableDatabase().update("plan_tasks", values,
                "id = ? AND started_at IS NULL", new String[] {id}) == 1;
    }

    boolean submit(String id, int progress, String evidence, long now) {
        String note = evidence.trim();
        if (progress < 1 || progress > 100 || note.isEmpty() || note.length() > DailyPlan.MAX_EVIDENCE) {
            return false;
        }
        SQLiteDatabase db = database.getWritableDatabase();
        try (SQLiteStatement update = db.compileStatement(
                "UPDATE plan_tasks SET submitted_at = MAX(started_at, ?), progress = ?, evidence = ? "
                        + "WHERE id = ? AND started_at IS NOT NULL AND submitted_at IS NULL "
                        + "AND (? = 100 OR allow_partial = 1)")) {
            update.bindLong(1, now);
            update.bindLong(2, progress);
            update.bindString(3, note);
            update.bindString(4, id);
            update.bindLong(5, progress);
            return update.executeUpdateDelete() == 1;
        }
    }

    boolean discardSession(String id) {
        ContentValues values = new ContentValues();
        values.putNull("started_at");
        return database.getWritableDatabase().update("plan_tasks", values,
                "id = ? AND started_at IS NOT NULL AND submitted_at IS NULL", new String[] {id}) == 1;
    }

    static final class ScheduledTask {
        final DailyPlan.Task task;
        final Long startedAt;
        final Long submittedAt;
        final int progress;
        final String evidence;
        final String source;
        final int revision;

        ScheduledTask(DailyPlan.Task task, Long startedAt, Long submittedAt, int progress,
                String evidence, String source, int revision) {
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
