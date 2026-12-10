package com.kyawminlwin.prometheus;

import android.app.AlertDialog;
import android.widget.Button;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;

import java.util.Collections;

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
}
