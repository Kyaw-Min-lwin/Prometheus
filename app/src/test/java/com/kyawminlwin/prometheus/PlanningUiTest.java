package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.TextView;

import org.json.JSONException;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public final class PlanningUiTest {
    private static final String GYM = "{\"title\":\"Go to the gym\",\"category\":\"Gym\","
            + "\"description\":\"Lift\",\"estimatedMinutes\":45,\"expectedOutcome\":\"3 sets\","
            + "\"verificationMethod\":\"Report reps\",\"maxPoints\":9999,\"maxXp\":9999}";

    @org.junit.Before public void isolateDatabase() {
        org.robolectric.util.ReflectionHelpers.setStaticField(UnlockStore.class, "instance", null);
    }

    @org.junit.After public void closeDatabase() {
        UnlockStore.get(org.robolectric.RuntimeEnvironment.getApplication()).close();
        org.robolectric.util.ReflectionHelpers.setStaticField(UnlockStore.class, "instance", null);
    }

    private String draft(String tasks) {
        return "{\"availableMinutes\":120,\"tasks\":[" + tasks + "]}";
    }

    @Test public void modelCannotSetRewardOrOverbookOrRepeatTasks() throws Exception {
        String today = LocalDate.now().toString();
        DailyPlan plan = PlannerDraft.parse(draft(GYM), today);
        assertEquals(today, plan.date);
        assertEquals(45, plan.tasks.get(0).points);
        assertEquals(45, plan.tasks.get(0).xp);
        assertThrows(JSONException.class, () -> PlannerDraft.parse(
                draft(GYM).replace("{\"availableMinutes\"", "{\"date\":\"2000-01-01\",\"availableMinutes\""), today));
        assertThrows(JSONException.class, () -> PlannerDraft.parse(draft(GYM + "," + GYM), today));
        assertThrows(JSONException.class, () -> PlannerDraft.parse(draft(GYM.replace("45", "121")), today));
    }

    @Test public void dashboardShowsGymToolsOnlyForTodayAndCollapsesPackageNames() throws Exception {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();
        UnlockStore database = UnlockStore.get(activity);
        new AccessStore(activity, database).configure(Collections.emptySet());
        PlanStore store = new PlanStore(database);
        LocalDate today = LocalDate.now();
        controller.pause();
        store.importPlan(PlannerDraft.parse(draft(GYM), today.plusDays(1).toString()));
        controller.resume();
        assertFalse(activity.findViewById(R.id.open_gym).isShown());
        assertFalse(activity.findViewById(R.id.open_reminders).isShown());
        TextView restricted = activity.findViewById(R.id.blocking_targets);
        assertFalse(restricted.getText().toString().contains(BlockingSettings.CHROME));
        assertTrue(restricted.performClick());
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
        ShadowAlertDialog.getLatestAlertDialog().dismiss();
        controller.pause();
        store.importPlan(PlannerDraft.parse(draft(GYM), today.toString()));
        controller.resume();
        assertTrue(activity.findViewById(R.id.open_gym).isShown());
        assertTrue(activity.findViewById(R.id.open_reminders).isShown());
    }

    @Test public void emptyDayOpensChatAndRefreshesWhenPlanIsSaved() throws Exception {
        ActivityController<PlanActivity> controller =
                Robolectric.buildActivity(PlanActivity.class).setup();
        PlanActivity activity = controller.get();
        assertTrue(visibleText(activity, activity.getString(R.string.paste_plan)).isEmpty());
        assertTrue(visibleText(activity, activity.getString(R.string.open_plan_file)).isEmpty());
        visibleText(activity, activity.getString(R.string.daily_plan_together)).get(0).performClick();
        Intent intent = shadowOf(activity).getNextStartedActivity();
        assertEquals(AssistantActivity.class.getName(), intent.getComponent().getClassName());
        assertTrue(intent.getBooleanExtra("plan_mode", false));
        String today = LocalDate.now().toString();
        assertEquals(today, intent.getStringExtra("plan_date"));
        controller.pause();
        new PlanStore(UnlockStore.get(activity)).importPlan(PlannerDraft.parse(draft(GYM), today));
        shadowOf(activity).receiveResult(intent, Activity.RESULT_OK, new Intent().putExtra("plan_date", today));
        controller.resume();
        assertFalse(visibleText(activity, "Go to the gym").isEmpty());
        assertFalse(visibleText(activity, activity.getString(R.string.daily_discuss)).isEmpty());
    }

    private ArrayList<View> visibleText(Activity activity, String text) {
        ArrayList<View> matches = new ArrayList<>();
        activity.getWindow().getDecorView().findViewsWithText(matches, text, View.FIND_VIEWS_WITH_TEXT);
        matches.removeIf(view -> !view.isShown());
        return matches;
    }
}
