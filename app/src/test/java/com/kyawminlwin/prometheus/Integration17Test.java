package com.kyawminlwin.prometheus;

import static org.junit.Assert.*;

import android.content.Context;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import org.robolectric.util.ReflectionHelpers;

import java.time.LocalDate;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class Integration17Test {
    private Context context;
    private UnlockStore wallet;

    @Before public void setUp() {
        context = RuntimeEnvironment.getApplication();
        wallet = new UnlockStore(context, null);
        ReflectionHelpers.setStaticField(UnlockStore.class, "instance", wallet);
    }

    @After public void tearDown() {
        wallet.close();
        ReflectionHelpers.setStaticField(UnlockStore.class, "instance", null);
    }

    @Test public void recurringExperimentSurvivesReplanningAndNeedsRealFocus() throws Exception {
        LocalDate start = LocalDate.now().plusDays(1);
        String from = start.toString();
        String to = start.plusDays(1).toString();
        String later = start.plusDays(7).toString();
        String title = "Measure prism refraction";
        WeekStore week = new WeekStore(context);
        week.add(start, 600, 30, title, WeekStore.TASK, 7, 2);
        PlanStore plans = new PlanStore(wallet);
        String id = plans.tasksFor(from).get(0).task.id;
        String sibling = plans.tasksFor(later).get(0).task.id;
        assertNotEquals(id, sibling);
        assertTrue(WeekStore.summary(context, from).contains(title));

        RecordsStore records = new RecordsStore(wallet);
        records.saveProject(new RecordsStore.Project(0, "GHOST", "Optics", "", "", title));
        long project = records.projects().get(0).id;
        records.link(id, 0, project);
        assertTrue(SkillStore.link(context, id, new int[]{36}));
        int before = SkillStore.xp(context, 36);
        UnlockStore.Snapshot balances = wallet.read();

        // Simulate a provider response, keeping the review/apply boundary intact.
        org.json.JSONObject move = new org.json.JSONObject().put("op", "move")
                .put("title", title).put("minutes", 30)
                .put("revision", plans.tasksFor(from).get(0).revision).put("id", id).put("to", to);
        String reply = new org.json.JSONObject().put("date", from)
                .put("actions", new org.json.JSONArray().put(move)).toString();
        PlanActions proposal = PlanActions.parse(reply, from);
        assertTrue(plans.tasksFor(to).isEmpty());
        assertEquals(id, plans.tasksFor(from).get(0).task.id);
        week.add(start.plusDays(2),610,30,"Shift",WeekStore.BLOCK,1,1);
        assertFalse(plans.move(id,start.plusDays(2).toString()));
        proposal.apply(context);
        assertTrue(plans.tasksFor(from).isEmpty());
        assertEquals(id, plans.tasksFor(to).get(0).task.id);
        assertEquals(sibling, plans.tasksFor(later).get(0).task.id);
        assertEquals(project, records.links(id).project);
        assertArrayEquals(new int[]{36}, SkillStore.links(context, id));

        long t = System.currentTimeMillis() - 3_700_000L;
        assertTrue(plans.start(id, t));
        assertTrue(plans.pause(id, t + 30_000L));
        plans = new PlanStore(wallet);
        assertTrue(plans.tasksFor(to).get(0).paused());
        assertFalse(plans.move(id, from));
        String note = "I recorded the first beam angle but have no second measurement yet.";
        assertFalse(plans.submit(id, 100, note, t + 3_600_000L));
        assertTrue(plans.resume(id, t + 3_630_000L));
        long end = t + 3_660_000L;
        assertTrue(plans.submit(id, 100, note, end));
        PlanStore.ScheduledTask claim = plans.tasksFor(to).get(0);
        assertEquals(60_000L, claim.focusedMs(end));
        ClaimDecision decision = ClaimDecision.localCheck(claim);
        assertNotNull(decision);
        assertEquals(ClaimDecision.NEEDS, decision.status);
        ReviewStore reviews = new ReviewStore(wallet);
        assertTrue(reviews.finish(reviews.begin(claim, "local check"), claim, decision));
        assertEquals(0, reviews.highest(id));
        assertTrue(records.verifiedTasks(false, project).isEmpty());
        assertEquals(before, SkillStore.xp(context, 36));
        assertEquals(balances.xp, wallet.read().xp);
        assertEquals(balances.points, wallet.read().points);
    }
}
