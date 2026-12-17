package com.kyawminlwin.prometheus;

import android.content.Context;
import android.database.Cursor;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteDatabase;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

final class SkillStore {
    private SkillStore() {}

    static void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE skill_progress(skill INTEGER PRIMARY KEY, grade INTEGER NOT NULL, "
                + "xp INTEGER DEFAULT 0, studied INTEGER DEFAULT 0, last_ms INTEGER DEFAULT 0, due_ms INTEGER DEFAULT 0)");
        db.execSQL("CREATE TABLE skill_awards(skill INTEGER, evidence TEXT, amount INTEGER, "
                + "at_ms INTEGER, PRIMARY KEY(skill, evidence))");
        db.execSQL("CREATE TABLE skill_links(task_id TEXT, skill INTEGER, PRIMARY KEY(task_id, skill))");
        db.execSQL("CREATE TABLE credited_links(task_id TEXT PRIMARY KEY, skill_id INTEGER, project_id INTEGER)");
        db.execSQL("CREATE TABLE skill_evidence(digest TEXT PRIMARY KEY, owner TEXT NOT NULL)");
        for (int i = 0; i < Atlas.NAMES.length; i++) {
            db.execSQL("INSERT INTO skill_progress(skill, grade) VALUES (?, ?)", new Object[]{i, Atlas.START[i]});
        }
        // Freeze pre-upgrade history at the last known association, without replaying wallet rewards.
        db.execSQL("INSERT INTO credited_links SELECT DISTINCT r.task_id,l.skill_id,l.project_id "
                + "FROM claim_reviews r JOIN plan_tasks t ON t.id=r.task_id LEFT JOIN record_links l ON l.task_id=r.task_id WHERE r.percent>0");
        try (Cursor tasks = db.rawQuery("SELECT task_id FROM credited_links ORDER BY rowid", null)) {
            while (tasks.moveToNext()) {
                freezeSkills(db, tasks.getString(0));
                ownsEvidence(db, tasks.getString(0));
            }
        }
    }

    private static long read(SQLiteDatabase db, int skill, String field) {
        return DatabaseUtils.longForQuery(db, "SELECT " + field + " FROM skill_progress WHERE skill=?",
                new String[]{Integer.toString(skill)});
    }

    static int rank(Context c, int i) {
        return (int) read(UnlockStore.get(c).getReadableDatabase(), i, "grade");
    }

    static int xp(Context c, int i) {
        return (int) read(UnlockStore.get(c).getReadableDatabase(), i, "xp");
    }

    static long last(Context c, int i) {
        return read(UnlockStore.get(c).getReadableDatabase(), i, "last_ms");
    }

    static long due(Context c, int i) {
        return read(UnlockStore.get(c).getReadableDatabase(), i, "due_ms");
    }

    static String pass(Context c, int i) {
        SQLiteDatabase db = UnlockStore.get(c).getWritableDatabase();
        db.beginTransaction();
        try {
            int grade = (int) read(db, i, "grade");
            long due = read(db, i, "due_ms");
            long now = System.currentTimeMillis();
            if (grade == 8) {
                return "SSS achieved";
            }
            if (read(db, i, "xp") < 100) {
                return "Reach 100 skill XP before the promotion challenge.";
            }
            if (due > now) {
                return "Your retention challenge is scheduled.";
            }
            if (due == 0) {
                db.execSQL("UPDATE skill_progress SET due_ms=?, last_ms=? WHERE skill=?",
                        new Object[]{now + TimeUnit.DAYS.toMillis(7), now, i});
                db.setTransactionSuccessful();
                return "Challenge passed. Return in seven days for the retention check.";
            }
            db.execSQL("UPDATE skill_progress SET grade=grade+1,xp=0,studied=0,due_ms=0,last_ms=? WHERE skill=?",
                    new Object[]{now, i});
            db.setTransactionSuccessful();
            return "Promoted to " + Atlas.RANKS[grade + 1];
        } finally {
            db.endTransaction();
        }
    }

    static void award(Context c, int i, String evidence, int amount) {
        if (evidence == null || evidence.trim().isEmpty() || amount <= 0 || i < 0 || i >= Atlas.NAMES.length) {
            return;
        }
        SQLiteDatabase db = UnlockStore.get(c).getWritableDatabase();
        db.beginTransaction();
        try {
            credit(db, i, "activity:" + evidence, Math.min(25, amount), false);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void credit(SQLiteDatabase db, int skill, String key, int amount, boolean study) {
        if (DatabaseUtils.longForQuery(db, "SELECT COUNT(*) FROM skill_awards WHERE skill=? AND evidence=?",
                new String[]{Integer.toString(skill), key}) > 0) {
            return;
        }
        long now = System.currentTimeMillis();
        long applied = Math.min(amount, 100 - read(db, skill, "xp"));
        if (study) {
            applied = Math.min(applied, 20 - read(db, skill, "studied"));
        }
        if (read(db, skill, "grade") == 8) {
            applied = 0;
        }
        db.execSQL("INSERT INTO skill_awards VALUES(?,?,?,?)", new Object[]{skill, key, applied, now});
        db.execSQL("UPDATE skill_progress SET xp=xp+?,studied=studied+?,last_ms=? WHERE skill=?",
                new Object[]{applied, study ? applied : 0, now, skill});
    }

    static boolean link(Context c, String task, int[] skills) {
        SQLiteDatabase db = UnlockStore.get(c).getWritableDatabase();
        db.beginTransaction();
        try {
            if (DatabaseUtils.longForQuery(db, "SELECT COUNT(*) FROM plan_tasks WHERE id=? "
                    + "AND NOT EXISTS(SELECT 1 FROM credited_links WHERE task_id=plan_tasks.id)",
                    new String[]{task}) != 1) {
                return false;
            }
            db.delete("skill_links", "task_id=?", new String[]{task});
            for (int skill : skills) {
                if (skill < 0 || skill >= Atlas.NAMES.length) {
                    return false;
                }
                db.execSQL("INSERT OR IGNORE INTO skill_links VALUES(?,?)", new Object[]{task, skill});
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    static int[] links(Context c, String task) {
        return links(UnlockStore.get(c).getReadableDatabase(), task);
    }

    private static int[] links(SQLiteDatabase db, String task) {
        try (Cursor rows = db.rawQuery("SELECT skill FROM skill_links WHERE task_id=? ORDER BY skill",
                new String[]{task})) {
            int[] result = new int[rows.getCount()];
            while (rows.moveToNext()) {
                result[rows.getPosition()] = rows.getInt(0);
            }
            return result;
        }
    }

    private static void freezeSkills(SQLiteDatabase db, String task) {
        if (links(db, task).length > 0) {
            return;
        }
        try (Cursor row = db.rawQuery("SELECT s.title,t.category FROM plan_tasks t "
                + "LEFT JOIN credited_links l ON t.id=l.task_id LEFT JOIN skills s ON s.id=l.skill_id "
                + "WHERE t.id=?", new String[]{task})) {
            if (row.moveToFirst()) {
                for (int column = 0; column < 2; column++) {
                    for (int skill = 0; skill < Atlas.NAMES.length; skill++) {
                        if (Atlas.NAMES[skill].equalsIgnoreCase(row.getString(column))) {
                            db.execSQL("INSERT INTO skill_links VALUES(?,?)", new Object[]{task, skill});
                            return;
                        }
                    }
                }
            }
        }
    }

    private static boolean ownsEvidence(SQLiteDatabase db, String task) {
        String raw = DatabaseUtils.stringForQuery(db, "SELECT evidence FROM plan_tasks WHERE id=?",
                new String[]{task});
        if (raw == null) {
            return true;
        }
        String normalized = raw.toLowerCase(Locale.ROOT).replaceAll("(?U)\\s+", " ").trim();
        if (normalized.length() < 100) {
            return true;
        }
        String digest;
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(normalized.getBytes(StandardCharsets.UTF_8));
            digest = Base64.getEncoder().encodeToString(bytes);
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
        db.execSQL("INSERT OR IGNORE INTO skill_evidence VALUES(?,?)", new Object[]{digest, task});
        return task.equals(DatabaseUtils.stringForQuery(db,
                "SELECT owner FROM skill_evidence WHERE digest=?", new String[]{digest}));
    }

    static void review(SQLiteDatabase db, DailyPlan.Task task, int previous, int percent, long attempt) {
        if (percent <= previous) {
            return;
        }
        if (previous == 0) {
            db.execSQL("INSERT INTO credited_links SELECT ?,skill_id,project_id FROM (SELECT 1) "
                    + "LEFT JOIN record_links ON task_id=?", new Object[]{task.id, task.id});
            freezeSkills(db, task.id);
        }
        if (!ownsEvidence(db, task.id)) {
            return;
        }
        int[] skills = links(db, task.id);
        String work = (task.category + " " + task.title).toLowerCase(Locale.ROOT);
        boolean study = work.matches("(?s).*\\b(study|read|watch|lecture|reading|lectures)\\b.*");
        int budget = 10;
        if (study) {
            budget = 5;
        } else if (work.matches("(?s).*\\b(assessed milestone|assessment|milestone)\\b.*")) {
            budget = 25;
        } else if (work.matches("(?s).*\\b(project|implement|build)\\b.*")) {
            budget = 20;
        }
        // Divide cumulative credit so partial reviews and one complete review converge.
        for (int pos = 0; pos < skills.length; pos++) {
            int earned = share(budget * percent / 100, pos, skills.length)
                    - share(budget * previous / 100, pos, skills.length);
            if (earned > 0) {
                credit(db, skills[pos], "review:" + attempt, earned, study);
            }
        }
    }

    private static int share(int total, int position, int count) {
        return total / count + (position < total % count ? 1 : 0);
    }
}
