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
public final class FocusTest {
    private static final String DATE = "2026-12-09";
    private static final String DB = "focus17-test.db";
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

    private void begin() throws Exception {
        plans.importPlan(DailyPlan.parse("{\"version\":1,\"date\":\"" + DATE
                + "\",\"tasks\":[" + TASK + "]}"));
        assertTrue(plans.start("review",1000));
    }

    private PlanStore.ScheduledTask task() {
        return plans.tasksFor(DATE).get(0);
    }

    @Test public void pausesSurviveReopenAndExcludeBreaksForBothReviewProviders() throws Exception {
        begin();
        assertFalse(plans.pause("review",900));
        assertTrue(plans.pause("review",11000));
        assertFalse(plans.pause("review",15000));
        assertFalse(plans.resume("review",10000));
        assertFalse(plans.submit("review",100,"Finished",15000));
        wallet.close();
        wallet = new UnlockStore(context,DB);
        plans = new PlanStore(wallet);
        assertTrue(task().paused());
        assertEquals(10000L,task().focusedMs(611000));
        assertTrue(plans.resume("review",611000));
        assertFalse(plans.resume("review",611100));
        assertTrue(plans.pause("review",621000));
        assertTrue(plans.resume("review",1021000));
        assertTrue(plans.submit("review",100,
                "A counterexample showed my original inference was wrong.",1026000));
        PlanStore.ScheduledTask claim = task();
        assertEquals(25000L,claim.focusedMs(2030000));
        assertEquals(ClaimDecision.NEEDS, ClaimDecision.localCheck(claim).status);
        org.json.JSONObject session = GeminiVerifier.evidence(claim).getJSONObject("observedSession");
        assertEquals(25,session.getInt("durationSeconds"));
        assertEquals(1000,session.getInt("pausedSeconds"));
        assertTrue(session.getBoolean("shortForClaimedProgress"));
        String raw = new OpenAiVerifier("test","test").requestBody(claim);
        org.json.JSONObject input = new org.json.JSONObject(new org.json.JSONObject(raw).getString("input"));
        assertEquals(25,input.getJSONObject("observedSession").getInt("durationSeconds"));
        assertFalse(plans.pause("review",1030000));
    }

    @Test public void discardResetsAllBreaksAndLearningNeedsAConcreteAnswer() throws Exception {
        begin();
        assertTrue(plans.pause("review",4000));
        assertTrue(plans.discardSession("review"));
        assertFalse(plans.resume("review",8000));
        assertTrue(plans.start("review",9000));
        assertEquals(1000L,task().focusedMs(10000));
        assertTrue(plans.submit("review",100,"I finished reviewing the results.", "My notes",1300000));
        assertEquals("My notes",task().source);
        assertTrue(ClaimDecision.localCheck(task()).question.contains("new example"));
        assertEquals(0, wallet.read().xp);
    }
}
