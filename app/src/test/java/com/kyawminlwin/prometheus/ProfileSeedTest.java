package com.kyawminlwin.prometheus;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
public class ProfileSeedTest {
    @Test public void firstLaunchSeedsAndRespectsExistingAndClearedFields() {
        SharedPreferences prefs = RuntimeEnvironment.getApplication()
                .getSharedPreferences("seed_test", Context.MODE_PRIVATE);
        prefs.edit().clear().putString("profile", "My own goals").apply();
        PrometheusApp.seedProfile(prefs);
        assertEquals("My own goals", prefs.getString("profile", ""));
        assertFalse(prefs.getString("notes", "").isEmpty());
        prefs.edit().putString("notes", "").apply();
        PrometheusApp.seedProfile(prefs);
        assertEquals("", prefs.getString("notes", null));
        prefs.edit().clear().apply();
        PrometheusApp.seedProfile(prefs);
        assertTrue(prefs.getString("profile", "").contains("quantum"));
    }
}
