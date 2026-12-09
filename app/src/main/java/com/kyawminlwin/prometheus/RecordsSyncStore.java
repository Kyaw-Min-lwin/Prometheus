package com.kyawminlwin.prometheus;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class RecordsSyncStore {
    private final UnlockStore database;
    private final RecordsStore records;

    RecordsSyncStore(UnlockStore database) {
        this.database = database;
        records = new RecordsStore(database);
    }

    static void createTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE record_sync (id TEXT PRIMARY KEY NOT NULL, base TEXT NOT NULL, "
                + "exported_at INTEGER, imported_at INTEGER)");
        db.execSQL("CREATE TABLE record_sync_conflicts (revision TEXT NOT NULL, record TEXT NOT NULL, "
                + "field TEXT NOT NULL, phone TEXT NOT NULL, file TEXT NOT NULL)");
        db.execSQL("CREATE INDEX sync_conflicts_revision ON record_sync_conflicts(revision)");
    }

    SyncMarkdown.Snapshot createBaseline() {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            SyncMarkdown.Snapshot baseline = new SyncMarkdown.Snapshot(UUID.randomUUID().toString(), capture());
            String markdown = SyncMarkdown.write(baseline.id, baseline.records);
            if (markdown.getBytes(StandardCharsets.UTF_8).length > SyncMarkdown.LIMIT) {
                throw new IllegalArgumentException("The sync file would exceed 1 MiB.");
            }
            ContentValues row = new ContentValues();
            row.put("id", baseline.id);
            row.put("base", markdown);
            db.insertOrThrow("record_sync", null, row);
            db.setTransactionSuccessful();
            return baseline;
        } finally {
            db.endTransaction();
        }
    }

    void markExported(String id) {
        ContentValues date = new ContentValues();
        date.put("exported_at", System.currentTimeMillis());
        database.getWritableDatabase().update("record_sync", date, "id = ?", new String[] {id});
    }

    Preview preview(SyncMarkdown.Snapshot incoming) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransactionNonExclusive();
        try {
            Map<String, List<String>> phone = capture();
            SyncMarkdown.Snapshot base = findBaseline(db, incoming.id);
            return new Preview(incoming, phone, RecordsMerge.compare(base.records, phone, incoming.records));
        } finally {
            db.endTransaction();
        }
    }

    void apply(Preview preview, boolean preferFile) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            findBaseline(db, preview.incoming.id);
            if (!capture().equals(preview.phone)) {
                throw new IllegalArgumentException("Phone records changed after the preview. Open the file again.");
            }
            Map<String, List<String>> changed = preferFile ? preview.merge.keepFile : preview.merge.keepPhone;
            for (Map.Entry<String, List<String>> record : changed.entrySet()) {
                String key = record.getKey();
                if (!record.getValue().get(0).equals(preview.phone.get(key).get(0))) {
                    ContentValues temporary = new ContentValues();
                    temporary.put("title", "Prometheus sync " + UUID.randomUUID());
                    db.update(isSkill(key) ? "skills" : "projects", temporary, "id = ?",
                            new String[] {Long.toString(recordId(key))});
                }
            }
            for (Map.Entry<String, List<String>> record : changed.entrySet()) {
                String key = record.getKey();
                long id = recordId(key);
                List<String> values = record.getValue();
                if (isSkill(key)) {
                    records.saveSkill(new RecordsStore.Skill(id, values.get(0),
                            RecordsStore.Level.valueOf(values.get(1)), values.get(2)));
                } else {
                    records.saveProject(new RecordsStore.Project(id, values.get(0), values.get(1), values.get(2),
                            values.get(3), values.get(4)));
                }
            }
            ContentValues imported = new ContentValues();
            imported.put("imported_at", System.currentTimeMillis());
            for (RecordsMerge.Conflict conflict : preview.merge.conflicts) {
                db.execSQL("INSERT INTO record_sync_conflicts VALUES (?, ?, ?, ?, ?)", new Object[] {
                        preview.incoming.id, conflict.record, conflict.field, conflict.phone, conflict.file
                });
            }
            db.update("record_sync", imported, "id = ?", new String[] {preview.incoming.id});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    List<RecordsMerge.Conflict> lastConflicts() {
        List<RecordsMerge.Conflict> conflicts = new ArrayList<>();
        try (Cursor rows = database.getReadableDatabase().rawQuery(
                "SELECT record, field, phone, file FROM record_sync_conflicts WHERE revision = "
                        + "(SELECT s.id FROM record_sync s WHERE EXISTS (SELECT 1 FROM record_sync_conflicts c "
                        + "WHERE c.revision = s.id) ORDER BY s.imported_at DESC LIMIT 1) ORDER BY rowid", null)) {
            while (rows.moveToNext()) {
                conflicts.add(new RecordsMerge.Conflict(rows.getString(0), rows.getString(1),
                        rows.getString(2), rows.getString(3)));
            }
        }
        return conflicts;
    }

    long lastTime(boolean exported) {
        String column = exported ? "exported_at" : "imported_at";
        try (Cursor row = database.getReadableDatabase().rawQuery("SELECT MAX(" + column + ") FROM record_sync", null)) {
            return row.moveToFirst() ? row.getLong(0) : 0;
        }
    }

    static String conflictText(List<RecordsMerge.Conflict> conflicts) {
        StringBuilder summary = new StringBuilder();
        for (RecordsMerge.Conflict conflict : conflicts) {
            summary.append(conflict.record).append(" · ").append(conflict.field)
                    .append("\nOn phone\n").append(conflict.phone)
                    .append("\nIn file\n").append(conflict.file).append("\n\n");
        }
        return summary.toString();
    }

    private SyncMarkdown.Snapshot findBaseline(SQLiteDatabase db, String id) {
        try (Cursor row = db.rawQuery("SELECT base, imported_at FROM record_sync WHERE id = ?", new String[] {id})) {
            if (!row.moveToFirst()) {
                throw new IllegalArgumentException("This revision was not exported by this installation.");
            }
            if (!row.isNull(1)) {
                throw new IllegalArgumentException("This revision has already been applied. Export a fresh sync file.");
            }
            return SyncMarkdown.read(row.getString(0));
        }
    }

    private Map<String, List<String>> capture() {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (RecordsStore.Skill skill : records.skills()) {
            result.put("Skill " + skill.id, values(skill.title, skill.level.name(), skill.notes));
        }
        for (RecordsStore.Project project : records.projects()) {
            result.put("Project " + project.id, values(project.title, project.summary, project.decisions,
                    project.blockers, project.nextStep));
        }
        return result;
    }

    private List<String> values(String... values) {
        for (int i = 0; i < values.length; i++) {
            values[i] = SyncMarkdown.normalise(values[i]);
        }
        return Arrays.asList(values);
    }

    private static long recordId(String key) {
        return Long.parseLong(key.substring(key.indexOf(' ') + 1));
    }

    private static boolean isSkill(String key) {
        return key.startsWith("Skill ");
    }

    static final class Preview {
        final SyncMarkdown.Snapshot incoming;
        final Map<String, List<String>> phone;
        final RecordsMerge.Result merge;

        Preview(SyncMarkdown.Snapshot incoming, Map<String, List<String>> phone, RecordsMerge.Result merge) {
            this.incoming = incoming;
            this.phone = phone;
            this.merge = merge;
        }
    }
}
