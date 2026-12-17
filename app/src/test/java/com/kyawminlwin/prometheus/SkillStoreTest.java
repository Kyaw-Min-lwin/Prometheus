package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;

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
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class SkillStoreTest {
    private static final String DATE = "2026-12-09";
    private static final String DB = "skills-test.db";
    private static final String EVIDENCE = "I demonstrated the algorithm using the input 4, 1, 3.";
    private Context context;
    private UnlockStore wallet;
    private PlanStore plans;

    @Before public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(DB);
        wallet = new UnlockStore(context, DB);
        ReflectionHelpers.setStaticField(UnlockStore.class, "instance", wallet);
        plans = new PlanStore(wallet);
    }

    @After public void tearDown() {
        wallet.close();
        ReflectionHelpers.setStaticField(UnlockStore.class, "instance", null);
        context.deleteDatabase(DB);
    }

    @Test public void everyPathHasNineStepsAndLoadsItsStartingPlacement() {
        assertEquals(46, Atlas.NAMES.length);
        for (int i = 0; i < 46; i++) {
            assertEquals(9, Atlas.STEPS[i].length);
            assertEquals(Atlas.START[i], SkillStore.rank(context, i));
            assertEquals(0, SkillStore.xp(context, i));
            for (int prerequisite : Atlas.NEEDS[i]) {
                assertTrue(prerequisite >= 0 && prerequisite < 46 && prerequisite != i);
            }
        }
        assertEquals("S", Atlas.RANKS[SkillStore.rank(context, 0)]);
        assertEquals("SSS", Atlas.RANKS[SkillStore.rank(context, 3)]);
        assertEquals("SS", Atlas.RANKS[SkillStore.rank(context, 27)]);
        assertEquals("F", Atlas.RANKS[SkillStore.rank(context, 43)]);
    }

    @Test public void evidenceIsIdempotentAndPromotionRequiresDelayedRetention() {
        int skill = 28;
        SkillStore.award(context, skill, "practice-a", 20);
        SkillStore.award(context, skill, "practice-a", 20);
        assertEquals(20, SkillStore.xp(context, skill));
        SkillStore.pass(context, skill);
        assertEquals(0, SkillStore.due(context, skill));
        for (int i = 0; i < 4; i++) {
            SkillStore.award(context, skill, "application-" + i, 20);
        }
        assertEquals(100, SkillStore.xp(context, skill));
        SkillStore.pass(context, skill);
        assertTrue(SkillStore.due(context, skill) > System.currentTimeMillis());
        SkillStore.pass(context, skill);
        assertEquals(0, SkillStore.rank(context, skill));
        assertEquals(0, wallet.read().xp);
        assertEquals(0, wallet.read().points);
    }

    @Test public void migrationPreservesExistingWalletAndSkillNotes() {
        try (SQLiteDatabase db = context.openOrCreateDatabase(DB, Context.MODE_PRIVATE, null)) {
            db.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY, points INTEGER, xp INTEGER, chrome_ms INTEGER)");
            db.execSQL("INSERT INTO wallet VALUES (1, 25, 7, 0)");
            PlanStore.createTables(db);
            ReviewStore.createTables(db);
            RecordsStore.createTables(db);
            RecordsSyncStore.createTables(db);
            AccessStore.createTables(db, context);
            db.execSQL("INSERT INTO skills VALUES (8, 'Python', 'APPLIED', 'keep my notes')");
            db.setVersion(6);
        }
        assertEquals(25, wallet.read().points);
        assertEquals(7, wallet.read().xp);
        assertEquals(7, wallet.getReadableDatabase().getVersion());
        assertEquals("keep my notes", new RecordsStore(wallet).skills().get(0).notes);
        assertEquals(0, SkillStore.xp(context, 0));
    }

    @Test public void partialReviewLocksAllocationAndRevisionCreditsOnlyDelta() throws Exception {
        PlanStore.ScheduledTask first = submit("coding", 50);
        assertTrue(SkillStore.link(context, "example", new int[]{0, 1}));
        ReviewStore reviews = new ReviewStore(wallet);
        long attempt = reviews.begin(first, "first");
        ClaimDecision half = decision(first, ClaimDecision.PARTIAL, 50, "demonstrated the algorithm");
        assertTrue(reviews.finish(attempt, first, half));
        assertFalse(reviews.finish(attempt, first, half));
        assertEquals(5, SkillStore.xp(context, 0) + SkillStore.xp(context, 1));
        assertFalse(SkillStore.link(context, "example", new int[]{2}));
        assertArrayEquals(new int[]{0, 1}, SkillStore.links(context, "example"));
        assertTrue(reviews.revise(first, 100, EVIDENCE + " I also verified the output.", ""));
        PlanStore.ScheduledTask revised = plans.tasksFor(DATE).get(0);
        assertTrue(reviews.finish(reviews.begin(revised, "second"), revised,
                decision(revised, ClaimDecision.VERIFIED, 100, "verified the output")));
        assertEquals(5, SkillStore.xp(context, 0));
        assertEquals(5, SkillStore.xp(context, 1));
        assertEquals(0, SkillStore.xp(context, 2));
        assertEquals(9, wallet.read().xp);
        assertEquals(7, wallet.read().points);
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
