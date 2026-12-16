package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.json.JSONException;
import org.json.JSONObject;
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
public final class ReviewStoreTest {
    private static final String DATE = "2026-12-09";
    private static final String DB = "review-test.db";
    private static final String EVIDENCE = "I demonstrated the algorithm using the input 4, 1, 3.";
    private Context context;
    private UnlockStore wallet;
    private PlanStore plans;
    private ReviewStore reviews;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(DB);
        wallet = new UnlockStore(context, DB);
        plans = new PlanStore(wallet);
        reviews = new ReviewStore(wallet);
    }

    @After
    public void tearDown() {
        wallet.close();
        context.deleteDatabase(DB);
    }

    @Test
    public void creditsOnlyTheIncreaseAcrossRevisionsAndRejectsDuplicate() throws Exception {
        PlanStore.ScheduledTask first = submit("study", 50);
        long attempt = reviews.begin(first, "request1");
        ClaimDecision half = decision(first, ClaimDecision.PARTIAL, 50, "demonstrated the algorithm");
        assertTrue(reviews.finish(attempt, first, half));
        assertFalse(reviews.finish(attempt, first, half));
        assertEquals(-1, reviews.begin(first, "repeat"));
        assertEquals(3, wallet.read().points);
        assertEquals(4, wallet.read().xp);
        assertEquals("request1", reviews.latest(first).request);

        assertTrue(reviews.revise(first, 100, EVIDENCE + " I also verified the output.", ""));
        PlanStore.ScheduledTask revised = plans.tasksFor(DATE).get(0);
        long next = reviews.begin(revised, "request2");
        assertTrue(reviews.finish(next, revised, decision(revised, ClaimDecision.VERIFIED, 100,
                "verified the output")));
        assertEquals(7, wallet.read().points);
        assertEquals(9, wallet.read().xp);
        assertFalse(reviews.revise(revised, 100, EVIDENCE, ""));
    }

    @Test
    public void inventedReadingEvidenceAndExcessProgressCannotEarnRewards() throws Exception {
        PlanStore.ScheduledTask claim = submit("reading", 50);
        assertNotNull(ClaimDecision.localCheck(claim));
        assertTrue(reviews.revise(claim, 50, EVIDENCE, "The example shows how an invariant stays true at every step."));
        PlanStore.ScheduledTask revised = plans.tasksFor(DATE).get(0);
        assertEquals(ClaimDecision.NEEDS,
                decision(revised, ClaimDecision.PARTIAL, 50, "demonstrated the algorithm").status);
        assertEquals(ClaimDecision.NEEDS,
                decision(revised, ClaimDecision.PARTIAL, 75, "an invariant stays true").status);
        long attempt = reviews.begin(revised, "request");
        assertTrue(reviews.finish(attempt, revised, ClaimDecision.error("Offline")));
        assertEquals(0, wallet.read().points);
        assertEquals(0, wallet.read().xp);
    }

    @Test
    public void staleAndMalformedDecisionsDoNotEarnRewards() throws Exception {
        PlanStore.ScheduledTask claim = submit("coding", 100);
        long attempt = reviews.begin(claim, "request");
        assertTrue(reviews.revise(claim, 100, EVIDENCE + " Added a comparison.", ""));
        assertFalse(reviews.finish(attempt, claim, decision(claim, ClaimDecision.VERIFIED, 100,
                "demonstrated the algorithm")));
        assertThrows(JSONException.class, () -> ClaimDecision.parse(new JSONObject(), claim));
        assertEquals(0, wallet.read().points);
    }

    @Test
    public void unusuallyShortSessionNeedsDistinctSupportBeforeSending() throws Exception {
        PlanStore.ScheduledTask claim = submit("coding", 100);
        ClaimDecision challenge = ClaimDecision.localCheck(claim);
        assertEquals(ClaimDecision.NEEDS, challenge.status);
        assertTrue(reviews.finish(reviews.begin(claim, null), claim, challenge));
        assertEquals(0, wallet.read().points);
        assertTrue(reviews.revise(claim, 100, EVIDENCE + " I wrote the program yesterday.",
                "Output for the sample was 1, 3, 4."));
        PlanStore.ScheduledTask revised = plans.tasksFor(DATE).get(0);
        org.junit.Assert.assertNull(ClaimDecision.localCheck(revised));
        assertTrue(GeminiVerifier.evidence(revised).getJSONObject("observedSession")
                .getBoolean("shortForClaimedProgress"));
        assertEquals(0, wallet.read().points);
    }

    @Test
    public void copiedPassageNeedsAnOriginalExplanation() throws Exception {
        PlanStore.ScheduledTask claim = submit("reading", 100);
        assertTrue(reviews.revise(claim, 100, EVIDENCE, "Quoted text. " + EVIDENCE));
        assertEquals(ClaimDecision.NEEDS, ClaimDecision.localCheck(plans.tasksFor(DATE).get(0)).status);
    }

    private PlanStore.ScheduledTask submit(String category, int progress) throws Exception {
        String plan = "{\"version\":1,\"date\":\"" + DATE + "\",\"tasks\":[{"
                + "\"id\":\"example\",\"title\":\"Check a result\",\"description\":\"Work through the example.\","
                + "\"category\":\"" + category + "\",\"estimatedMinutes\":15,\"maxPoints\":7,\"maxXp\":9,"
                + "\"expectedOutcome\":\"Report a result\",\"verificationMethod\":\"Explain the example\","
                + "\"allowPartial\":true}]}";
        plans.importPlan(DailyPlan.parse(plan));
        assertTrue(plans.start("example", 1000));
        assertTrue(plans.submit("example", progress, EVIDENCE, 20_000));
        return plans.tasksFor(DATE).get(0);
    }

    private ClaimDecision decision(PlanStore.ScheduledTask claim, String status, int percent, String quote)
            throws JSONException {
        return ClaimDecision.parse(new JSONObject().put("status", status).put("verifiedPercent", percent)
                .put("reason", "A concrete worked example is provided.").put("question", "")
                .put("evidenceQuote", quote), claim);
    }
}
