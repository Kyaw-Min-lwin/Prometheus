package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONException;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class PlanStoreTest {
    private static final String DATE = "2026-12-09";
    private static final String DB = "plan-test.db";
    private static final String TASK = "{\"id\":\"review\",\"title\":\"Review results\","
            + "\"description\":\"Review the latest result.\",\"category\":\"study\","
            + "\"estimatedMinutes\":20,\"maxPoints\":8,\"maxXp\":10,"
            + "\"expectedOutcome\":\"One summary\",\"verificationMethod\":\"Provide the summary\","
            + "\"allowPartial\":true}";

    private Context context;
    private UnlockStore wallet;
    private PlanStore plans;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(DB);
        wallet = new UnlockStore(context, DB);
        plans = new PlanStore(wallet);
    }

    @After
    public void tearDown() {
        wallet.close();
        context.deleteDatabase(DB);
    }

    @Test
    public void rejectsOverscheduledPlanDuplicateIdsAndIncorrectTypes() {
        assertThrows(JSONException.class, () -> DailyPlan.parse(json(DATE, 10, TASK)));
        assertThrows(JSONException.class, () -> DailyPlan.parse(json(DATE, 60, TASK + "," + TASK)));
        assertThrows(JSONException.class, () -> DailyPlan.parse(json("2026-02-30", 60, TASK)));
        assertThrows(JSONException.class, () -> DailyPlan.parse(
                json(DATE, 60, TASK.replace("\"maxXp\":10", "\"maxXp\":\"10\""))));
    }

    @Test
    public void rejectsDuplicateDateAndRollsBackDuplicateTaskAcrossDates() throws Exception {
        plans.importPlan(DailyPlan.parse(json(DATE, 60, TASK)));
        assertThrows(SQLiteConstraintException.class,
                () -> plans.importPlan(DailyPlan.parse(json(DATE, 60, TASK))));
        String nextDay = "2026-12-10";
        assertThrows(SQLiteConstraintException.class,
                () -> plans.importPlan(DailyPlan.parse(json(nextDay, 60, TASK))));
        plans.importPlan(DailyPlan.parse(json(nextDay, 60, TASK.replace("\"review\"", "\"next\""))));
        assertEquals(1, plans.tasksFor(nextDay).size());
    }

    @Test
    public void movesTaskAndKeepsPartialClaimPendingWithoutAwardingPoints() throws Exception {
        wallet.addTestCredit();
        plans.importPlan(DailyPlan.parse(json(DATE, 60, TASK)));
        String nextDay = "2026-12-10";
        assertTrue(plans.move("review", nextDay));
        assertTrue(plans.tasksFor(DATE).isEmpty());
        assertTrue(plans.start("review", 100));
        assertFalse(plans.move("review", DATE));
        assertFalse(plans.submit("review", 50, "  ", 150));
        assertTrue(plans.submit("review", 50, "Half the outline", 200));
        assertFalse(plans.submit("review", 100, "Repeated claim", 220));
        wallet.close();
        wallet = new UnlockStore(context, DB);
        PlanStore.ScheduledTask claim = new PlanStore(wallet).tasksFor(nextDay).get(0);
        assertEquals(Long.valueOf(100), claim.startedAt);
        assertEquals(Long.valueOf(200), claim.submittedAt);
        assertEquals(50, claim.progress);
        assertEquals("Half the outline", claim.evidence);
        assertEquals(UnlockStore.TEST_CREDIT, wallet.read().points);
        assertEquals(0, wallet.read().xp);
    }

    @Test
    public void enforcesOneSessionAndRequiresFullClaimForFullOnlyTask() throws Exception {
        String second = TASK.replace("\"review\"", "\"second\"").replace("true", "false");
        plans.importPlan(DailyPlan.parse(json(DATE, 60, TASK + "," + second)));
        assertTrue(plans.start("review", 100));
        assertFalse(plans.start("second", 150));
        assertTrue(plans.discardSession("review"));
        assertTrue(plans.start("second", 200));
        assertFalse(plans.submit("second", 50, "Partial summary", 300));
        assertTrue(plans.submit("second", 100, "Complete summary", 400));
    }

    @Test
    public void upgradePreservesStageThreeWalletAndAllowance() throws Exception {
        try (SQLiteDatabase previous = context.openOrCreateDatabase(DB, Context.MODE_PRIVATE, null)) {
            previous.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY, points INTEGER, "
                    + "xp INTEGER, chrome_ms INTEGER)");
            previous.execSQL("INSERT INTO wallet VALUES (1, 10, 0, 32000)");
            previous.setVersion(1);
        }
        assertEquals(10, wallet.read().points);
        assertEquals(32_000, new AccessStore(context, wallet).state(java.time.LocalDate.parse(DATE)).paidBalance);
        plans.importPlan(DailyPlan.parse(json(DATE, 60, TASK)));
        assertEquals(1, plans.tasksFor(DATE).size());
    }

    private String json(String date, int minutes, String tasks) {
        return "{\"version\":1,\"date\":\"" + date + "\",\"availableMinutes\":" + minutes
                + ",\"tasks\":[" + tasks + "]}";
    }
}
