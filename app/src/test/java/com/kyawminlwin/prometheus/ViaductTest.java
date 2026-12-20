package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import org.robolectric.util.ReflectionHelpers;

import java.util.function.Consumer;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class ViaductTest {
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

    private <T extends Activity> void launch(Class<T> type, Intent intent, Consumer<T> verify) {
        ActivityController<T> screen = Robolectric.buildActivity(type, intent).setup();
        try {
            verify.accept(screen.get());
        } finally {
            screen.pause().stop().destroy();
        }
    }

    private static TextView label(View view, String expected) {
        if (view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof TextView && expected.equalsIgnoreCase(
                ((TextView) view).getText().toString().trim())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = label(group.getChildAt(i), expected);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static SkillRoute routeIn(View view) {
        if (view instanceof SkillRoute) return (SkillRoute) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                SkillRoute route = routeIn(group.getChildAt(i));
                if (route != null) return route;
            }
        }
        return null;
    }

    private static void checkTabs(View root) {
        for (String tab : new String[]{"Today", "Projects", "Skills", "Chat", "More"}) {
            assertNotNull(tab, label(root, tab));
        }
    }

    @Test public void checkpointKeepsLearningThreadSeparateFromProjectsAndGeneralChat() {
        Continuity.save(context,27,"Washers","Last two lectures");
        assertTrue(Continuity.recent(context).contains("Washers"));
        assertTrue(Continuity.summary(context,27).contains("Last two lectures"));
        String study=Continuity.thread(0,27);
        String project=Continuity.thread(27,-1);
        assertTrue(!study.equals(project));
        assertEquals("chat",Continuity.thread(0,-1));
        context.getSharedPreferences("assistant",0).edit()
                .putString(study,"You\nWashers").putString(project,"You\nPrism").apply();
        launch(AssistantActivity.class,new Intent(context,AssistantActivity.class).putExtra("study_id",27),a->{
            View root=a.findViewById(android.R.id.content);
            assertNotNull(label(root,"Washers"));
            assertTrue(label(root,"Prism")==null);
        });
        launch(AssistantActivity.class,new Intent(context,AssistantActivity.class).putExtra("project_id",27L),a->{
            View root=a.findViewById(android.R.id.content);
            assertNotNull(label(root,"Prism"));
            assertTrue(label(root,"Washers")==null);
        });
    }

    @Test public void todayOpensProjectsTab() {
        launch(MainActivity.class, new Intent(context, MainActivity.class), activity -> {
            View root = activity.findViewById(android.R.id.content);
            checkTabs(root);
            View projects = label(root, "Projects");
            while (!projects.isClickable() && projects.getParent() instanceof View) {
                projects = (View) projects.getParent();
            }
            assertTrue(projects.performClick());
            Intent next = Shadows.shadowOf(activity).getNextStartedActivity();
            assertNotNull(next);
            assertEquals(ProjectsScreen.class.getName(), next.getComponent().getClassName());
        });
    }

    @Test public void moreShowsLogsAndKeepsAgendaOnToday() {
        launch(MoreActivity.class, new Intent(context, MoreActivity.class), activity -> {
            checkTabs(activity.findViewById(android.R.id.content));
            assertEquals(View.VISIBLE, activity.findViewById(R.id.more_panel).getVisibility());
            assertEquals(View.GONE, activity.findViewById(R.id.agenda).getVisibility());
            activity.findViewById(R.id.piano_log).performClick();
            Intent log = Shadows.shadowOf(activity).getNextStartedActivity();
            assertEquals(42, log.getIntExtra("skill", -1));
            assertTrue(log.getBooleanExtra("log", false));
        });
    }

    @Test @Config(sdk=33,qualifiers="w320dp-h640dp")
    public void narrowMoreStacksLogs() {
        launch(MoreActivity.class, new Intent(context, MoreActivity.class), a -> {
            View piano = a.findViewById(R.id.piano_log);
            View sleep = a.findViewById(R.id.discipline_log);
            assertTrue(piano.getParent() != sleep.getParent());
            assertTrue(piano.isClickable());
        });
    }

    @Test public void projectsHasItsOwnDestination() {
        launch(ProjectsScreen.class, new Intent(context, ProjectsScreen.class), activity -> {
            View root = activity.findViewById(android.R.id.content);
            checkTabs(root);
            for (String title : new String[]{"BABEL", "GHOST", "AETHER"}) {
                assertNotNull(title, label(root, title));
            }
        });
    }

    @Test public void projectPromptArrivesAsEditableDraft() {
        String draft = "Plan the next GHOST optics experiment";
        Intent chat = new Intent(context, AssistantActivity.class).putExtra("draft", draft);
        launch(AssistantActivity.class, chat, activity -> {
            View root = activity.findViewById(android.R.id.content);
            checkTabs(root);
            assertTrue(label(root, draft) instanceof EditText);
        });
    }

    @Test public void skillDetailsCoverFirstLastAndMasteredPathsWithoutAwardingXp() {
        launch(SkillsActivity.class, new Intent(context, SkillsActivity.class),
                activity -> checkTabs(activity.findViewById(android.R.id.content)));
        SkillStore.award(context, 28, "practice", 20);
        for (int id : new int[]{0, 3, 28, Atlas.NAMES.length - 1}) {
            int xp = SkillStore.xp(context, id);
            int grade = SkillStore.rank(context, id);
            Intent detail = new Intent(context, SkillsActivity.class).putExtra("skill", id);
            launch(SkillsActivity.class, detail, activity -> {
                View root = activity.findViewById(android.R.id.content);
                assertNotNull(Atlas.NAMES[id], label(root, Atlas.NAMES[id]));
                if (grade + 1 < Atlas.RANKS.length) {
                    assertNotNull(label(root, xp + " / 100 XP toward " + Atlas.RANKS[grade + 1]));
                }
                SkillRoute route = routeIn(root);
                assertNotNull(route);
                for (int rank = 0; rank < Atlas.RANKS.length; rank++) {
                    TextView stop = label(route, Atlas.RANKS[rank]);
                    assertNotNull(Atlas.RANKS[rank], stop);
                    assertTrue(stop.performClick());
                    assertTrue(stop.isSelected());
                    assertNotNull(label(root, Atlas.STEPS[id][rank]));
                }
            });
            assertEquals(xp, SkillStore.xp(context, id));
            assertEquals(grade, SkillStore.rank(context, id));
        }
    }
}
