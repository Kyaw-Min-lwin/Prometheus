package com.kyawminlwin.prometheus;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

public final class BlockingService extends AccessibilityService {
    private static final long MAX_EVENT_AGE_MS = 400;
    private static final long TOAST_INTERVAL_MS = 1500;
    private static final long CHECKPOINT_MS = 1000;
    private static final int WINDOW_EVENT = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
    private static final int CHROME_ACTIVITY_EVENTS = AccessibilityEvent.TYPE_VIEW_FOCUSED
            | AccessibilityEvent.TYPE_VIEW_CLICKED | AccessibilityEvent.TYPE_VIEW_SCROLLED;

    private static BlockingService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::advanceAllowance;
    private SharedPreferences preferences;
    private UnlockStore store;
    private AllowanceTimer allowance;
    private String secondApp;
    private String foregroundPackage;
    private String keyboardPackage;
    private long lastToastAt = -TOAST_INTERVAL_MS;
    private final SharedPreferences.OnSharedPreferenceChangeListener settingsListener =
            (settings, key) -> {
                if (BlockingSettings.SECOND_APP.equals(key)) {
                    refreshPackageFilter();
                } else if (BlockingSettings.ENABLED.equals(key)) {
                    pauseAndForget(SystemClock.uptimeMillis());
                    refreshPackageFilter();
                }
            };
    private final BroadcastReceiver screenOffReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                pauseAndForget(SystemClock.uptimeMillis());
            }
        }
    };

    static boolean isConnected() {
        return instance != null;
    }

    static UnlockStore.Purchase buyChromeAllowance() {
        BlockingService service = instance;
        if (service == null || !service.isBlockingEnabled()) {
            return UnlockStore.Purchase.BLOCKING_UNAVAILABLE;
        }
        UnlockStore.Purchase purchase = service.store.buyChromeTime();
        if (purchase == UnlockStore.Purchase.BOUGHT) {
            service.allowance = new AllowanceTimer(AllowanceTimer.TRIAL_MS);
            service.foregroundPackage = null;
            service.refreshPackageFilter();
        }
        return purchase;
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        if (preferences != null) {
            return;
        }
        preferences = BlockingSettings.preferences(this);
        store = UnlockStore.get(this);
        allowance = new AllowanceTimer(store.read().chromeMs);
        String keyboard = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.DEFAULT_INPUT_METHOD);
        ComponentName keyboardComponent = keyboard == null ? null
                : ComponentName.unflattenFromString(keyboard);
        keyboardPackage = keyboardComponent == null ? null : keyboardComponent.getPackageName();
        preferences.registerOnSharedPreferenceChangeListener(settingsListener);
        IntentFilter screenOff = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenOffReceiver, screenOff, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(screenOffReceiver, screenOff);
        }
        refreshPackageFilter();
        instance = this;
    }

    private void refreshPackageFilter() {
        String selection = preferences.getString(BlockingSettings.SECOND_APP, null);
        secondApp = selection != null && !BlockingSettings.protectedPackages(this).contains(selection)
                ? selection : null;
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) {
            return;
        }
        boolean trackingAllowance = isBlockingEnabled() && allowance.remainingMs() > 0;
        info.eventTypes = trackingAllowance ? WINDOW_EVENT | CHROME_ACTIVITY_EVENTS : WINDOW_EVENT;
        if (trackingAllowance) {
            info.packageNames = null;
        } else {
            info.packageNames = secondApp == null
                    ? new String[] {BlockingSettings.CHROME}
                    : new String[] {BlockingSettings.CHROME, secondApp};
        }
        setServiceInfo(info);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (!isBlockingEnabled() || event.getPackageName() == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - event.getEventTime() > MAX_EVENT_AGE_MS) {
            return;
        }
        if (!isScreenAvailable()) {
            pauseAndForget(now);
            return;
        }
        String packageName = event.getPackageName().toString();
        boolean chrome = BlockingSettings.CHROME.equals(packageName);
        boolean windowEvent = event.getEventType() == WINDOW_EVENT;
        boolean chromeActivity = chrome && allowance.remainingMs() > 0
                && (event.getEventType() & CHROME_ACTIVITY_EVENTS) != 0;
        if ((!windowEvent && !chromeActivity) || packageName.equals(keyboardPackage)) {
            return;
        }
        if (!packageName.equals(foregroundPackage)) {
            pauseAndForget(now);
            foregroundPackage = packageName;
        }
        if (chrome && allowance.remainingMs() > 0) {
            if (!allowance.isRunning()) {
                allowance.resume(now);
                scheduleCheckpoint();
            }
            return;
        }
        if (windowEvent && (chrome || packageName.equals(secondApp))) {
            returnHome(packageName, now);
        }
    }

    private boolean isBlockingEnabled() {
        return preferences != null && preferences.getBoolean(BlockingSettings.ENABLED, false);
    }

    private boolean isScreenAvailable() {
        PowerManager power = getSystemService(PowerManager.class);
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        return power.isInteractive() && !keyguard.isKeyguardLocked();
    }

    private void scheduleCheckpoint() {
        handler.postDelayed(tick, Math.min(CHECKPOINT_MS, allowance.remainingMs()));
    }

    private void advanceAllowance() {
        if (!allowance.isRunning()) {
            return;
        }
        if (!isBlockingEnabled() || !isScreenAvailable()
                || !BlockingSettings.CHROME.equals(foregroundPackage)) {
            // The last transition is uncertain. Preserve the last confirmed checkpoint.
            allowance.suspend();
            foregroundPackage = null;
            return;
        }
        long now = SystemClock.uptimeMillis();
        allowance.checkpoint(now);
        saveRemaining();
        if (allowance.remainingMs() == 0) {
            refreshPackageFilter();
            returnHome(BlockingSettings.CHROME, now);
        } else {
            scheduleCheckpoint();
        }
    }

    private void pauseAndForget(long now) {
        foregroundPackage = null;
        if (!allowance.isRunning()) {
            return;
        }
        handler.removeCallbacks(tick);
        allowance.pause(now);
        saveRemaining();
        if (allowance.remainingMs() == 0) {
            refreshPackageFilter();
        }
    }

    private void saveRemaining() {
        store.checkpoint(allowance.remainingMs());
    }

    private void returnHome(String packageName, long now) {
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
        disconnect();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        disconnect();
        super.onDestroy();
    }

    private void disconnect() {
        if (instance == this) {
            instance = null;
        }
        if (preferences != null) {
            pauseAndForget(SystemClock.uptimeMillis());
            unregisterReceiver(screenOffReceiver);
            preferences.unregisterOnSharedPreferenceChangeListener(settingsListener);
            preferences = null;
        }
    }
}
