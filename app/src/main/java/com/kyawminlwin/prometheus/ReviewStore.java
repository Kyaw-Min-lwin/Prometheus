package com.kyawminlwin.prometheus;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteStatement;

final class ReviewStore {
    private final UnlockStore database;

    ReviewStore(UnlockStore database) {
        this.database = database;
    }

    static void createTables(SQLiteDatabase db) {
        db.execSQL("ALTER TABLE plan_tasks ADD COLUMN source TEXT NOT NULL DEFAULT ''");
        db.execSQL("ALTER TABLE plan_tasks ADD COLUMN revision INTEGER NOT NULL DEFAULT 1");
        db.execSQL("CREATE TABLE claim_reviews (id INTEGER PRIMARY KEY, task_id TEXT NOT NULL, "
                + "revision INTEGER NOT NULL, started_at INTEGER NOT NULL, request TEXT, "
                + "status TEXT NOT NULL, reason TEXT, question TEXT, percent INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE INDEX reviews_by_task ON claim_reviews(task_id, revision, id)");
    }

    boolean revise(PlanStore.ScheduledTask claim, int percent, String notes, String source) {
        if (notes.trim().isEmpty() || notes.length() > DailyPlan.MAX_EVIDENCE
                || source.length() > DailyPlan.MAX_EVIDENCE || percent < 1 || percent > 100
                || (!claim.task.partial && percent != 100)) {
            return false;
        }
        try (SQLiteStatement update = database.getWritableDatabase().compileStatement(
                "UPDATE plan_tasks SET evidence = ?, source = ?, progress = ?, revision = revision + 1 "
                        + "WHERE id = ? AND revision = ? AND submitted_at IS NOT NULL AND NOT EXISTS "
                        + "(SELECT 1 FROM claim_reviews WHERE task_id = ? AND percent = 100)")) {
            update.bindString(1, notes.trim());
            update.bindString(2, source.trim());
            update.bindLong(3, percent);
            update.bindString(4, claim.task.id);
            update.bindLong(5, claim.revision);
            update.bindString(6, claim.task.id);
            return update.executeUpdateDelete() == 1;
        }
    }

    long begin(PlanStore.ScheduledTask claim, String request) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try (Cursor rows = db.rawQuery("SELECT 1 FROM plan_tasks t WHERE t.id = ? AND t.revision = ? "
                + "AND t.submitted_at IS NOT NULL AND NOT EXISTS (SELECT 1 FROM claim_reviews r "
                + "WHERE r.task_id = t.id AND (r.percent = 100 OR (r.revision = t.revision AND r.percent > 0)))",
                new String[] {claim.task.id, Integer.toString(claim.revision)})) {
            if (!rows.moveToFirst()) {
                return -1;
            }
            ContentValues values = new ContentValues();
            values.put("task_id", claim.task.id);
            values.put("revision", claim.revision);
            values.put("started_at", System.currentTimeMillis());
            values.put("request", request);
            values.put("status", "unfinished");
            long id = db.insertOrThrow("claim_reviews", null, values);
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    boolean finish(long attempt, PlanStore.ScheduledTask claim, ClaimDecision decision) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            if (!mayFinish(db, attempt, claim)) {
                return false;
            }
            int previous = highest(db, claim.task.id);
            int percent = Math.min(decision.percent, claim.progress);
            int increase = Math.max(previous, percent);
            int points = claim.task.points * increase / 100 - claim.task.points * previous / 100;
            int xp = claim.task.xp * increase / 100 - claim.task.xp * previous / 100;
            ContentValues result = new ContentValues();
            result.put("status", decision.status);
            result.put("reason", decision.reason);
            result.put("question", decision.question);
            result.put("percent", percent);
            db.update("claim_reviews", result, "id = ?", new String[] {Long.toString(attempt)});
            SkillStore.review(db, claim.task, previous, increase, attempt);
            if (points > 0 || xp > 0) {
                db.execSQL("UPDATE wallet SET points = points + ?, xp = xp + ? WHERE id = 1",
                        new Object[] {points, xp});
                if (points > 0) {
                    db.execSQL("INSERT INTO transactions(points_delta, created_at_ms) VALUES (?, ?)",
                            new Object[] {points, System.currentTimeMillis()});
                }
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    private boolean mayFinish(SQLiteDatabase db, long attempt, PlanStore.ScheduledTask claim) {
        try (Cursor rows = db.rawQuery("SELECT 1 FROM claim_reviews r JOIN plan_tasks t ON t.id = r.task_id "
                + "WHERE r.id = ? AND t.id = ? AND t.revision = ? AND t.revision = r.revision AND r.status = 'unfinished' "
                + "AND NOT EXISTS (SELECT 1 FROM claim_reviews p WHERE p.task_id = t.id "
                + "AND (p.percent = 100 OR (p.revision = t.revision AND (p.percent > 0 OR p.id > r.id))))",
                new String[] {Long.toString(attempt), claim.task.id, Integer.toString(claim.revision)})) {
            return rows.moveToFirst();
        }
    }

    int highest(String task) {
        return highest(database.getReadableDatabase(), task);
    }

    private int highest(SQLiteDatabase db, String task) {
        try (Cursor row = db.rawQuery("SELECT MAX(percent) FROM claim_reviews WHERE task_id = ?",
                new String[] {task})) {
            return row.moveToFirst() ? row.getInt(0) : 0;
        }
    }

    Result latest(PlanStore.ScheduledTask claim) {
        try (Cursor row = database.getReadableDatabase().rawQuery(
                "SELECT status, reason, question, request FROM claim_reviews "
                        + "WHERE task_id = ? AND revision = ? ORDER BY id DESC LIMIT 1",
                new String[] {claim.task.id, Integer.toString(claim.revision)})) {
            return row.moveToFirst()
                    ? new Result(row.getString(0), row.getString(1), row.getString(2), row.getString(3))
                    : null;
        }
    }

    static final class Result {
        final String status;
        final String reason;
        final String question;
        final String request;

        Result(String status, String reason, String question, String request) {
            this.status = status;
            this.reason = reason;
            this.question = question;
            this.request = request;
        }
    }
}
