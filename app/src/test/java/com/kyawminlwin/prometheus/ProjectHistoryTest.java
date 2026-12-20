package com.kyawminlwin.prometheus;

import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=33)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public class ProjectHistoryTest {
    private static TextView find(View node, String label) {
        if (node instanceof TextView && ((TextView)node).getText().toString().equals(label)) return (TextView)node;
        if (node instanceof ViewGroup) {
            ViewGroup container = (ViewGroup)node;
            for (int i=0; i<container.getChildCount(); i++) {
                TextView match = find(container.getChildAt(i),label);
                if (match != null) return match;
            }
        }
        return null;
    }

    @Test public void achievementsPersistAndNeverChangeTheWallet() {
        Context ctx = RuntimeEnvironment.getApplication();
        UnlockStore wallet = UnlockStore.get(ctx);
        UnlockStore.Snapshot before = wallet.read();
        ProjectHistory h = new ProjectHistory(ctx);
        assertEquals(2,h.entries().size());
        h.save(1,0,"AutoSim","First place in the agent challenge","May");
        assertTrue(ProjectHistory.summary(ctx).contains("agent challenge"));
        h.remove(1);
        ProjectHistory opened = new ProjectHistory(ctx);
        assertEquals(1,opened.entries().size());
        assertFalse(ProjectHistory.summary(ctx).contains("agent challenge"));
        opened.save(0,0,"Research presentation","Delivered a live demonstration","2026");
        assertTrue(ProjectHistory.summary(ctx).contains("live demonstration"));
        assertEquals(before.xp,wallet.read().xp);
        assertEquals(before.points,wallet.read().points);
    }

    @Test public void historicalWorkIsArchivedAndProjectChatUsesStableId() {
        ActivityController<ProjectsScreen> controller = Robolectric.buildActivity(ProjectsScreen.class).setup();
        try {
            ProjectsScreen a = controller.get();
            String memory = ProjectHistory.summary(a);
            assertTrue(memory.contains("Archived · AutoSim"));
            assertTrue(memory.contains("Archived · ViT vs CNN"));
            assertTrue(memory.contains("Active · GHOST"));
            View root = a.findViewById(android.R.id.content);
            TextView launch = find(root,"Chat");
            assertNotNull(launch);
            assertTrue(launch.performClick());
            Intent next = Shadows.shadowOf(a).getNextStartedActivity();
            assertEquals(AssistantActivity.class.getName(),next.getComponent().getClassName());
            long id = next.getLongExtra("project_id",0);
            assertTrue(id > 0);
            String draft = next.getStringExtra("chat_draft");
            assertNotNull(draft);
            assertTrue(new RecordsStore(UnlockStore.get(a)).projects().stream()
                    .anyMatch(p -> p.id == id && draft.contains(p.title)));
        } finally {
            controller.pause().stop().destroy();
        }
    }
}
