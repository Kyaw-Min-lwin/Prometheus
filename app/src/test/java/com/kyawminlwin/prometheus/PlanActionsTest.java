package com.kyawminlwin.prometheus;

import static org.junit.Assert.*;

import android.content.Context;
import org.json.JSONException;
import org.junit.Before;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class PlanActionsTest {
    private static final String DAY = "2026-12-21";
    private static final String NEXT = "2026-12-22";
    private static final String KEY = "\"id\":\"abc\",\"minutes\":30,\"revision\":1,\"title\":\"Calculus\"";
    private static final String EDIT = "{\"op\":\"edit\"," + KEY + ",\"description\":\"Morning\",\"newMinutes\":15}";
    private static final String MOVE = "{\"op\":\"move\"," + KEY + ",\"to\":\"" + NEXT + "\"}";
    private static final String ADD = "{\"op\":\"add\",\"title\":\"Optics\",\"estimatedMinutes\":20,"
            + "\"description\":\"Trace a ray\",\"category\":\"Physics\",\"expectedOutcome\":\"Sketch\","
            + "\"verificationMethod\":\"Describe the sketch\"}";
    private Context c;
    private UnlockStore wallet;
    private PlanStore plans;

    @Before public void setUp() throws Exception {
        c = RuntimeEnvironment.getApplication();
        wallet = new UnlockStore(c,null);
        ReflectionHelpers.setStaticField(UnlockStore.class,"instance",wallet);
        plans = new PlanStore(wallet);
        plans.importPlan(DailyPlan.parse("{\"version\":1,\"date\":\"" + DAY + "\",\"availableMinutes\":40,"
                + "\"tasks\":[{\"id\":\"abc\",\"title\":\"Calculus\",\"description\":\"Read notes\","
                + "\"category\":\"Maths\",\"estimatedMinutes\":30,\"maxPoints\":25,\"maxXp\":5,"
                + "\"expectedOutcome\":\"Summary\",\"verificationMethod\":\"Show notes\",\"allowPartial\":false}]}"));
    }

    @After public void tearDown() {
        wallet.close();
        ReflectionHelpers.setStaticField(UnlockStore.class,"instance",null);
    }

    private PlanActions proposal(String actions) throws JSONException {
        return PlanActions.parse("{\"date\":\"" + DAY + "\",\"actions\":[" + actions + "]}",DAY);
    }

    @Test public void editAndAppendRequireConfirmationAndKeepRewardRules() throws Exception {
        assertTrue(PlanActions.context(c,DAY).contains("Calculus"));
        PlanActions change = proposal(EDIT + "," + ADD);
        assertTrue(change.describe().contains("Morning"));
        assertEquals(1,plans.tasksFor(DAY).size());
        assertEquals(30,plans.tasksFor(DAY).get(0).task.minutes);
        change.apply(c);
        assertEquals(2,plans.tasksFor(DAY).size());
        DailyPlan.Task updated = plans.tasksFor(DAY).get(0).task;
        assertEquals(15,updated.minutes);
        assertEquals(15,updated.points);
        assertEquals(5,updated.xp);
        assertFalse(updated.partial);
        assertEquals("Show notes",updated.verification);
        assertEquals(20,plans.tasksFor(DAY).get(1).task.points);
        assertEquals(0,wallet.read().points);
        assertThrows(IllegalStateException.class, () -> change.apply(c));
    }

    @Test public void moveAndAppendChecksFinalCapacity() throws Exception {
        assertThrows(IllegalStateException.class, () -> proposal(ADD).apply(c));
        assertEquals(1,plans.tasksFor(DAY).size());
        proposal(ADD + "," + MOVE).apply(c);
        assertEquals("Optics",plans.tasksFor(DAY).get(0).task.title);
        assertEquals("abc",plans.tasksFor(NEXT).get(0).task.id);
    }

    @Test public void refusingStartedAndStaleChangesRollsBackWholeProposal() throws Exception {
        PlanActions change = proposal(ADD + "," + MOVE);
        assertTrue(plans.start("abc",1));
        assertFalse(PlanActions.context(c,DAY).contains("Calculus"));
        assertThrows(IllegalStateException.class, () -> change.apply(c));
        assertEquals(1,plans.tasksFor(DAY).size());
        assertTrue(plans.tasksFor(NEXT).isEmpty());
        assertTrue(plans.submit("abc",100,"Summary",1000));
        assertThrows(IllegalStateException.class, () -> proposal(EDIT).apply(c));
    }

    @Test public void malformedRequestsAndRewardInjectionRejected() {
        assertThrows(JSONException.class, () -> proposal(EDIT + "," + MOVE));
        assertThrows(JSONException.class, () -> proposal(MOVE.replace(NEXT,"2026-02-30")));
        assertThrows(JSONException.class, () -> proposal(ADD.replace("20","20,\"maxPoints\":1000")));
        assertThrows(JSONException.class, () -> proposal(EDIT.replace("15","-1")));
        assertThrows(JSONException.class, () -> proposal(MOVE.replace("move","delete")));
    }
}
