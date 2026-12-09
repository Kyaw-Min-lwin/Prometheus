package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;

import java.util.Collections;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class RecordsSyncStoreTest {
    private static final String NAME = "sync-test.db";
    private Context context;
    private UnlockStore database;
    private RecordsStore records;
    private RecordsSyncStore sync;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(NAME);
        database = new UnlockStore(context, NAME);
        records = new RecordsStore(database);
        sync = new RecordsSyncStore(database);
    }

    @After
    public void tearDown() {
        database.close();
        context.deleteDatabase(NAME);
    }

    @Test
    public void mergesIndependentEditsAfterRestartAndRejectsReplay() {
        records.saveSkill(new RecordsStore.Skill(0, "Circuits", RecordsStore.Level.DRAFT, "Earlier note"));
        SyncMarkdown.Snapshot base = sync.createBaseline();
        sync.markExported(base.id);
        RecordsStore.Skill skill = records.skills().get(0);
        records.saveSkill(new RecordsStore.Skill(skill.id, skill.title, RecordsStore.Level.STUDIED, skill.notes));
        String external = markdown(base).replace("> Earlier note", "> Updated externally\n> ## Heading");
        database.close();
        database = new UnlockStore(context, NAME);
        records = new RecordsStore(database);
        sync = new RecordsSyncStore(database);
        SyncMarkdown.Snapshot file = SyncMarkdown.read(external.replace("\n", "\r\n"));
        RecordsSyncStore.Preview preview = sync.preview(file);
        assertTrue(preview.merge.conflicts.isEmpty());
        sync.apply(preview, true);
        assertEquals("Updated externally\n## Heading", records.skills().get(0).notes);
        assertEquals(RecordsStore.Level.STUDIED, records.skills().get(0).level);
        assertTrue(sync.lastTime(false) > 0);
        assertThrows(IllegalArgumentException.class, () -> sync.preview(file));
    }

    @Test
    public void conflictKeepsBothValuesAndMergesOtherFields() {
        records.saveProject(new RecordsStore.Project(0, "Prototype", "", "", "", "Original step"));
        SyncMarkdown.Snapshot base = sync.createBaseline();
        RecordsStore.Project project = records.projects().get(0);
        records.saveProject(new RecordsStore.Project(project.id, project.title, "", "", "", "Phone step"));
        String source = markdown(base).replace("> Original step", "> File step")
                .replace("### Summary\n>", "### Summary\n> External summary");
        RecordsSyncStore.Preview preview = sync.preview(SyncMarkdown.read(source));
        assertEquals(1, preview.merge.conflicts.size());
        sync.apply(preview, false);
        RecordsStore.Project merged = records.projects().get(0);
        assertEquals("Phone step", merged.nextStep);
        assertEquals("External summary", merged.summary);
        assertEquals("Phone step", sync.lastConflicts().get(0).phone);
        assertEquals("File step", sync.lastConflicts().get(0).file);
    }

    @Test
    public void interruptedFilesAndStalePreviewsCannotChangeRecords() {
        records.saveSkill(new RecordsStore.Skill(0, "Python", RecordsStore.Level.DRAFT, "Note"));
        SyncMarkdown.Snapshot base = sync.createBaseline();
        String raw = markdown(base);
        assertThrows(IllegalArgumentException.class, () -> SyncMarkdown.read(
                raw.replace("<!-- end-prometheus-sync -->", "")));
        SyncMarkdown.Snapshot edited = SyncMarkdown.read(raw.replace("> Note", "> File note"));
        RecordsSyncStore.Preview preview = sync.preview(edited);
        records.addDrafts(Collections.singletonList(
                new RecordsStore.Skill(0, "New skill", RecordsStore.Level.DRAFT, "")));
        assertThrows(IllegalArgumentException.class, () -> sync.apply(preview, true));
        assertEquals("Note", records.skills().get(1).notes);
        sync.apply(sync.preview(edited), true);
        assertEquals("File note", records.skills().get(1).notes);
    }

    @Test
    public void duplicateTitleRollsBackAndLeavesRevisionAvailable() {
        records.saveSkill(new RecordsStore.Skill(0, "Python", RecordsStore.Level.DRAFT, "First"));
        records.saveSkill(new RecordsStore.Skill(0, "Calculus", RecordsStore.Level.DRAFT, "Second"));
        SyncMarkdown.Snapshot base = sync.createBaseline();
        SyncMarkdown.Snapshot duplicate = SyncMarkdown.read(markdown(base).replace("> Python", "> Calculus"));
        assertThrows(SQLiteConstraintException.class, () -> sync.apply(sync.preview(duplicate), true));
        assertEquals("Python", records.skills().get(1).title);
        SyncMarkdown.Snapshot valid = SyncMarkdown.read(markdown(base).replace("> Python", "> Statistics"));
        sync.apply(sync.preview(valid), true);
        assertEquals("Statistics", records.skills().get(1).title);
    }

    private String markdown(SyncMarkdown.Snapshot snapshot) {
        return SyncMarkdown.write(snapshot.id, snapshot.records);
    }
}
