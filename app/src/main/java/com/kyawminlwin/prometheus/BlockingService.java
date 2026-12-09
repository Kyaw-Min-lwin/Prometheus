package com.kyawminlwin.prometheus;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public final class BlockingService extends AccessibilityService {
    private static final long MAX_EVENT_AGE_MS = 400;
    private static final long TOAST_INTERVAL_MS = 1500;

    private static boolean connected;

    private SharedPreferences preferences;
    private String secondApp;
    private long lastToastAt = -TOAST_INTERVAL_MS;
    private final SharedPreferences.OnSharedPreferenceChangeListener settingsListener =
            (settings, key) -> {
                if (BlockingSettings.SECOND_APP.equals(key)) {
                    refreshPackageFilter();
                }
            };

    static boolean isConnected() {
        return connected;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        preferences = BlockingSettings.preferences(this);
        preferences.registerOnSharedPreferenceChangeListener(settingsListener);
        refreshPackageFilter();
        connected = true;
    }

    private void refreshPackageFilter() {
        String selection = preferences.getString(BlockingSettings.SECOND_APP, null);
        secondApp = selection != null && !BlockingSettings.protectedPackages(this).contains(selection)
                ? selection : null;
        AccessibilityServiceInfo info = getServiceInfo();
        info.packageNames = secondApp == null
                ? new String[] {BlockingSettings.CHROME}
                : new String[] {BlockingSettings.CHROME, secondApp};
        setServiceInfo(info);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (preferences == null || !preferences.getBoolean(BlockingSettings.ENABLED, false)
                || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                || event.getPackageName() == null) {
            return;
        }
        String packageName = event.getPackageName().toString();
        if (!BlockingSettings.CHROME.equals(packageName) && !packageName.equals(secondApp)) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        PowerManager power = getSystemService(PowerManager.class);
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        if (now - event.getEventTime() > MAX_EVENT_AGE_MS || !power.isInteractive()
                || keyguard.isKeyguardLocked()) {
            return;
        }
        boolean success = performGlobalAction(GLOBAL_ACTION_HOME);
        preferences.edit()
                .putString(BlockingSettings.LAST_PACKAGE, packageName)
                .putBoolean(BlockingSettings.LAST_SUCCESS, success)
                .apply();
        if (success && now - lastToastAt >= TOAST_INTERVAL_MS) {
            lastToastAt = now;
            Toast.makeText(this, getString(R.string.blocked_toast,
                    BlockingSettings.appLabel(this, packageName)), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onInterrupt() {}

    @Override
    public boolean onUnbind(Intent intent) {
        connected = false;
        if (preferences != null) {
            preferences.unregisterOnSharedPreferenceChangeListener(settingsListener);
            preferences = null;
        }
        return super.onUnbind(intent);
    }
}
