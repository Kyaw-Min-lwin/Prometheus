package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONObject;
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
public final class RecordsStoreTest {
    private static final String DB_NAME = "records-test.db";
    private static final String DATE = "2026-12-09";
    private Context context;
    private UnlockStore database;
    private RecordsStore records;

    @Before
    public void openDatabase() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(DB_NAME);
        database = new UnlockStore(context, DB_NAME);
        records = new RecordsStore(database);
    }

    @After
    public void closeDatabase() {
        database.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void addingDraftsAgainPreservesEditedSkill() {
        RecordsStore.Skill draft = new RecordsStore.Skill(0, "Quantum computing", RecordsStore.Level.DRAFT, "Review");
        records.addDrafts(Collections.singletonList(draft));
        RecordsStore.Skill first = records.skills().get(0);
        records.saveSkill(new RecordsStore.Skill(first.id, first.title, RecordsStore.Level.STUDIED, "Updated notes"));
        records.addDrafts(Collections.singletonList(draft));
        assertEquals(1, records.skills().size());
        assertEquals(RecordsStore.Level.STUDIED, records.skills().get(0).level);
        assertEquals("Updated notes", records.skills().get(0).notes);
    }

    @Test
    public void reviewedTaskAppearsInLinkedRecordsAndMarkdownWithoutChangingLevel() throws Exception {
        records.saveSkill(new RecordsStore.Skill(0, "Quantum circuits", RecordsStore.Level.DRAFT, ""));
        records.saveProject(new RecordsStore.Project(0, "Simulator", "Build a prototype", "Use exact state vectors",
                "Current blocker", "Compare runs"));
        long skill = records.skills().get(0).id;
        long project = records.projects().get(0).id;
        PlanStore plans = new PlanStore(database);
        plans.importPlan(DailyPlan.parse("{\"version\":1,\"date\":\"" + DATE + "\",\"tasks\":[{"
                + "\"id\":\"example\",\"title\":\"Measure a circuit\",\"description\":\"Explain a result\","
                + "\"category\":\"study\",\"estimatedMinutes\":20,\"maxPoints\":10,\"maxXp\":10,"
                + "\"expectedOutcome\":\"A worked example\",\"verificationMethod\":\"Show the result\","
                + "\"allowPartial\":true}]}"));
        records.link("example", skill, project);
        assertEquals(project, records.links("example").project);
        assertTrue(plans.start("example", 1000));
        assertTrue(plans.submit("example", 100, "The circuit output matched the expected probabilities.", 5000));
        assertTrue(records.verifiedTasks(true, skill).isEmpty());
        assertTrue(records.verifiedTasks(false, project).isEmpty());
        PlanStore.ScheduledTask claim = plans.tasksFor(DATE).get(0);
        ReviewStore reviews = new ReviewStore(database);
        long attempt = reviews.begin(claim, "test request");
        ClaimDecision decision = ClaimDecision.parse(new JSONObject().put("status", ClaimDecision.VERIFIED)
                .put("verifiedPercent", 100).put("reason", "Concrete output").put("question", "")
                .put("evidenceQuote", "matched the expected probabilities"), claim);
        assertTrue(reviews.finish(attempt, claim, decision));
        assertEquals(100, records.verifiedTasks(true, skill).get(0).percent);
        assertEquals("Measure a circuit", records.verifiedTasks(false, project).get(0).title);
        assertEquals(RecordsStore.Level.DRAFT, records.skills().get(0).level);
        String skillsFile = RecordsMarkdown.export(records, true);
        String projectsFile = RecordsMarkdown.export(records, false);
        assertTrue(skillsFile.contains("100% verified · Measure a circuit"));
        assertFalse(skillsFile.contains("Simulator"));
        assertTrue(projectsFile.contains("### Next step\n\n> Compare runs"));
        assertFalse(projectsFile.contains("Quantum circuits"));
        records.link("example", skill, 0);
        assertEquals(0, records.links("example").project);
        // Removing the current link must preserve the original project's verified history.
        assertEquals(1, records.verifiedTasks(false, project).size());
        assertTrue(RecordsMarkdown.export(records, false).contains("100% verified · Measure a circuit"));
        assertEquals(1, records.verifiedTasks(true, skill).size());
    }

    @Test
    public void databaseUpgradePreservesExistingWalletAndCreatesRecordTables() {
        try (SQLiteDatabase previous = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null)) {
            previous.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY, points INTEGER, xp INTEGER, chrome_ms INTEGER)");
            previous.execSQL("INSERT INTO wallet VALUES (1, 25, 7, 8000)");
            PlanStore.createTables(previous);
            ReviewStore.createTables(previous);
            previous.setVersion(3);
        }
        assertEquals(25, database.read().points);
        assertEquals(7, database.read().xp);
        assertEquals(8000, new AccessStore(context, database).state(java.time.LocalDate.parse(DATE)).paidBalance);
        records.saveSkill(new RecordsStore.Skill(0, "Python", RecordsStore.Level.DRAFT, ""));
        assertEquals("Python", records.skills().get(0).title);
    }
}
