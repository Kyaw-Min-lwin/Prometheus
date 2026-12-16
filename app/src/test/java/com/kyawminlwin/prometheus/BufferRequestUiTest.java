package com.kyawminlwin.prometheus;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.widget.Button;
import android.widget.ListView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.time.LocalDate;
import java.util.Collections;

import static org.robolectric.Shadows.shadowOf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BufferRequestUiTest {
    @Test public void configuredUserCanTapRequestAndRecoverDisconnectedService() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        new AccessStore(activity, UnlockStore.get(activity)).configure(Collections.emptySet());
        Button request = activity.findViewById(R.id.buy_allowance);
        assertTrue(request.isEnabled());
        assertTrue(request.performClick());
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertEquals(activity.getString(R.string.accessibility_settings),
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
    }

    @Test public void serviceConnectingAfterDashboardOpensAllowsThirtySecondRequest() {
        MainActivity activity = Robolectric.buildActivity(MainActivity.class).setup().get();
        AccessStore access = new AccessStore(activity, UnlockStore.get(activity));
        access.configure(Collections.emptySet());
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        ResolveInfo chrome = new ResolveInfo();
        chrome.activityInfo = new ActivityInfo();
        chrome.activityInfo.applicationInfo = new ApplicationInfo();
        chrome.activityInfo.applicationInfo.packageName = BlockingSettings.CHROME;
        chrome.activityInfo.packageName = BlockingSettings.CHROME;
        chrome.activityInfo.name = "ChromeActivity";
        shadowOf(activity.getPackageManager()).addResolveInfoForIntent(launcher, chrome);

        BlockingService service = Robolectric.buildService(BlockingService.class).create().get();
        try {
            service.onServiceConnected();
            Button request = activity.findViewById(R.id.buy_allowance);
            assertTrue(request.isEnabled());
            assertTrue(request.performClick());
            selectFirstOption();
            selectFirstOption();
            AccessStore.State state = access.state(LocalDate.now());
            assertEquals(BlockingSettings.CHROME, state.pkg);
            assertEquals(30_000L, state.remaining);
            assertEquals(10_800_000L, state.buffer);
            assertTrue(activity.findViewById(R.id.end_session).performClick());
            assertEquals(10_800_000L, access.state(LocalDate.now()).buffer);
        } finally {
            service.onDestroy();
        }
    }

    private static void selectFirstOption() {
        ListView options = ShadowAlertDialog.getLatestAlertDialog().getListView();
        assertTrue(options.getCount() > 0);
        assertTrue(options.performItemClick(options.getAdapter().getView(0, null, options),
                0, options.getAdapter().getItemId(0)));
    }
}
