package com.kyawminlwin.prometheus;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

final class RecordsStore {
    static final int TITLE_LIMIT = 120;
    static final int NOTE_LIMIT = 2000;
    enum Level { DRAFT, STUDIED, UNDERSTOOD, APPLIED }

    private final UnlockStore database;

    RecordsStore(UnlockStore database) {
        this.database = database;
    }

    static void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE skills (id INTEGER PRIMARY KEY, title TEXT NOT NULL COLLATE NOCASE UNIQUE, "
                + "level TEXT NOT NULL, notes TEXT NOT NULL)");
        db.execSQL("CREATE TABLE projects (id INTEGER PRIMARY KEY, title TEXT NOT NULL COLLATE NOCASE UNIQUE, "
                + "summary TEXT NOT NULL, decisions TEXT NOT NULL, blockers TEXT NOT NULL, next_step TEXT NOT NULL)");
        db.execSQL("CREATE TABLE record_links (task_id TEXT PRIMARY KEY NOT NULL, skill_id INTEGER, "
                + "project_id INTEGER, CHECK (skill_id IS NOT NULL OR project_id IS NOT NULL))");
        db.execSQL("CREATE INDEX record_links_skill ON record_links(skill_id)");
        db.execSQL("CREATE INDEX record_links_project ON record_links(project_id)");
    }

    List<Skill> skills() {
        List<Skill> result = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(
                "SELECT id, title, level, notes FROM skills ORDER BY title", null)) {
            while (rows.moveToNext()) {
                result.add(new Skill(rows.getLong(0), rows.getString(1), Level.valueOf(rows.getString(2)),
                        rows.getString(3)));
            }
        }
        return result;
    }

    List<Project> projects() {
        List<Project> result = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(
                "SELECT id, title, summary, decisions, blockers, next_step FROM projects ORDER BY title", null)) {
            while (rows.moveToNext()) {
                result.add(new Project(rows.getLong(0), rows.getString(1), rows.getString(2), rows.getString(3),
                        rows.getString(4), rows.getString(5)));
            }
        }
        return result;
    }

    void saveSkill(Skill item) {
        ContentValues values = skillValues(item);
        save("skills", item.id, values);
    }

    void addDrafts(List<Skill> drafts) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            for (Skill draft : drafts) {
                db.insertWithOnConflict("skills", null, skillValues(draft), SQLiteDatabase.CONFLICT_IGNORE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private ContentValues skillValues(Skill item) {
        ContentValues values = new ContentValues();
        values.put("title", item.title);
        values.put("level", item.level.name());
        values.put("notes", item.notes);
        return values;
    }

    void saveProject(Project item) {
        ContentValues values = new ContentValues();
        values.put("title", item.title);
        values.put("summary", item.summary);
        values.put("decisions", item.decisions);
        values.put("blockers", item.blockers);
        values.put("next_step", item.nextStep);
        save("projects", item.id, values);
    }

    private void save(String table, long id, ContentValues values) {
        SQLiteDatabase db = database.getWritableDatabase();
        if (id == 0) {
            db.insertOrThrow(table, null, values);
        } else if (db.update(table, values, "id = ?", new String[] {Long.toString(id)}) != 1) {
            throw new IllegalStateException("Record no longer exists");
        }
    }

    Links links(String taskId) {
        try (Cursor rows = database.getReadableDatabase().rawQuery(
                "SELECT skill_id, project_id FROM record_links WHERE task_id = ?", new String[] {taskId})) {
            return rows.moveToFirst() ? new Links(rows.getLong(0), rows.getLong(1)) : new Links(0, 0);
        }
    }

    void link(String taskId, long skillId, long projectId) {
        SQLiteDatabase db = database.getWritableDatabase();
        if (skillId == 0 && projectId == 0) {
            db.delete("record_links", "task_id = ?", new String[] {taskId});
            return;
        }
        ContentValues links = new ContentValues();
        links.put("task_id", taskId);
        if (skillId != 0) {
            links.put("skill_id", skillId);
        }
        if (projectId != 0) {
            links.put("project_id", projectId);
        }
        if (db.insertWithOnConflict("record_links", null, links, SQLiteDatabase.CONFLICT_REPLACE) < 0) {
            throw new IllegalStateException("Task links could not be saved");
        }
    }

    List<VerifiedTask> verifiedTasks(boolean skill, long id) {
        String column = skill ? "skill_id" : "project_id";
        List<VerifiedTask> result = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(
                "SELECT t.title, t.scheduled_date, MAX(r.percent) FROM credited_links l "
                        + "JOIN plan_tasks t ON t.id = l.task_id JOIN claim_reviews r ON r.task_id = t.id "
                        + "WHERE l." + column + " = ? AND r.percent > 0 "
                        + "GROUP BY t.id ORDER BY t.scheduled_date DESC, t.title",
                new String[] {Long.toString(id)})) {
            while (rows.moveToNext()) {
                result.add(new VerifiedTask(rows.getString(0), rows.getString(1), rows.getInt(2)));
            }
        }
        return result;
    }

    static final class Skill {
        final long id;
        final String title;
        final Level level;
        final String notes;

        Skill(long id, String title, Level level, String notes) {
            this.id = id;
            this.title = title;
            this.level = level;
            this.notes = notes;
        }
    }

    static final class Project {
        final long id;
        final String title;
        final String summary;
        final String decisions;
        final String blockers;
        final String nextStep;

        Project(long id, String title, String summary, String decisions, String blockers, String nextStep) {
            this.id = id;
            this.title = title;
            this.summary = summary;
            this.decisions = decisions;
            this.blockers = blockers;
            this.nextStep = nextStep;
        }
    }

    static final class Links {
        final long skill;
        final long project;

        Links(long skill, long project) {
            this.skill = skill;
            this.project = project;
        }
    }

    static final class VerifiedTask {
        final String title;
        final String date;
        final int percent;

        VerifiedTask(String title, String date, int percent) {
            this.title = title;
            this.date = date;
            this.percent = percent;
        }
    }
}
