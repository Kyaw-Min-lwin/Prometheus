package com.kyawminlwin.prometheus;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

/** Personal milestones are context only. They cannot create credits, claims or skill XP. */
final class ProjectHistory {
    private final SQLiteDatabase db;

    ProjectHistory(Context c) {
        db = UnlockStore.get(c).getWritableDatabase();
        db.execSQL("CREATE TABLE IF NOT EXISTS project_honours (id INTEGER PRIMARY KEY,"
                + "project INTEGER NOT NULL DEFAULT 0, title TEXT NOT NULL, result TEXT NOT NULL,"
                + "period TEXT NOT NULL DEFAULT '', removed INTEGER NOT NULL DEFAULT 0)");
        seed(1, "AutoSim", "1st place in the university AI agent competition", "AutoSim");
        seed(2, "ViT vs CNN on MNIST", "1st place for the model comparison and presentation", "ViT vs CNN on MNIST");
    }

    private void seed(long id, String name, String result, String project) {
        db.execSQL("INSERT OR IGNORE INTO project_honours(id,title,result,project) "
                + "VALUES (?,?,?,COALESCE((SELECT id FROM projects WHERE title=?),0))",
                new Object[]{id, name, result, project});
    }

    static final class Entry {
        final long id, project;
        final String title, result, period, projectName;
        Entry(Cursor row) {
            id = row.getLong(0);
            project = row.getLong(1);
            title = row.getString(2);
            result = row.getString(3);
            period = row.getString(4);
            projectName = row.getString(5);
        }

        String caption() {
            String when = period.isEmpty() ? "" : period + "  ·  ";
            return when + (projectName.isEmpty() || projectName.equalsIgnoreCase(title)
                    ? "" : projectName + "  ·  ") + title;
        }
    }

    List<Entry> entries() {
        List<Entry> items = new ArrayList<>();
        try (Cursor rows = db.rawQuery("SELECT h.id,h.project,h.title,h.result,h.period,"
                + "COALESCE(p.title,'') FROM project_honours h LEFT JOIN projects p ON h.project=p.id "
                + "WHERE h.removed=0 ORDER BY h.id DESC", null)) {
            while (rows.moveToNext()) items.add(new Entry(rows));
        }
        return items;
    }

    void save(long id, long project, String title, String result, String period) {
        if (title.trim().isEmpty() || result.trim().isEmpty() || title.length() > RecordsStore.TITLE_LIMIT
                || result.length() > RecordsStore.NOTE_LIMIT || period.length() > RecordsStore.TITLE_LIMIT) {
            throw new IllegalArgumentException("Check the achievement title and result.");
        }
        ContentValues values = new ContentValues();
        values.put("project", project);
        values.put("title", title.trim());
        values.put("result", result.trim());
        values.put("period", period.trim());
        if (id == 0) db.insertOrThrow("project_honours", null, values);
        else if (db.update("project_honours", values, "id=? AND removed=0",
                new String[]{String.valueOf(id)}) != 1) throw new IllegalStateException("Entry missing");
    }

    void remove(long id) {
        // Reserve removed starter IDs so their defaults never return on a later launch.
        db.execSQL("UPDATE project_honours SET removed=1, title='', result='', period='', project=0 WHERE id=?",
                new Object[]{id});
    }

    private static String excerpt(String value, int max) {
        String line = value.replace('\n',' ').replace('\r',' ').trim();
        return line.length() <= max ? line : line.substring(0,max) + "…";
    }

    static String summary(Context c) {
        SharedPreferences prefs = c.getSharedPreferences("project_shelf", Context.MODE_PRIVATE);
        List<RecordsStore.Project> projects = new RecordsStore(UnlockStore.get(c)).projects();
        StringBuilder result = new StringBuilder();
        for (boolean stored : new boolean[]{false,true}) {
            int count = 0;
            for (RecordsStore.Project p : projects) {
                if (prefs.getBoolean("archive" + p.id, false) != stored) continue;
                if (++count > (stored ? 5 : 8)) break;
                result.append(stored ? "Archived · " : "Active · ").append(excerpt(p.title,64));
                if (!stored && !p.nextStep.isEmpty()) result.append(" → ").append(excerpt(p.nextStep,128));
                result.append('\n');
            }
        }
        int count = 0;
        for (Entry e : new ProjectHistory(c).entries()) {
            if (++count > 6) break;
            result.append("Past achievement · ").append(excerpt(e.caption(),100))
                    .append(" · ").append(excerpt(e.result,140)).append('\n');
        }
        return result.toString().trim();
    }
}
