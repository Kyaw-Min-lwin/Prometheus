package com.kyawminlwin.prometheus;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Collections;
import java.util.Set;

public final class BlockingService extends AccessibilityService {
    private static final int WINDOW = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
    private static final int ACTIVITY = AccessibilityEvent.TYPE_VIEW_CLICKED | AccessibilityEvent.TYPE_VIEW_SCROLLED;
    private static BlockingService instance;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::onTick;
    private SharedPreferences preferences;
    private AccessStore store;
    private AccessStore.State state;
    private Set<String> restricted = Collections.emptySet();
    private String foreground;
    private String keyboard;
    private long runningGeneration;
    private long lastElapsed;
    private ZonedDateTime lastWall;
    private long lastToastAt = -1500;

    private final BroadcastReceiver systemChanges = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                advance(true, false);
                forget();
            } else {
                advance(screenAvailable(), true);
                refreshFilters();
            }
        }
    };

    static boolean isConnected() {
        return instance != null;
    }

    static void configurationChanged() {
        if (instance != null) {
            instance.advance(instance.screenAvailable(), false);
            // The dashboard is visible even if Android dropped its window event.
            instance.forget();
            instance.state = instance.store.state(LocalDate.now());
            instance.refreshFilters();
        }
    }

    static AccessStore.Result request(String pkg, long duration, boolean paid) {
        BlockingService service = instance;
        if (service == null) {
            return AccessStore.Result.SERVICE_UNAVAILABLE;
        }
        service.advance(service.screenAvailable(), false);
        AccessStore.Result result = service.store.request(pkg, duration, paid, LocalDate.now());
        service.state = service.store.state(LocalDate.now());
        service.refreshFilters();
        return result;
    }

    static void endSession() {
        BlockingService service = instance;
        if (service != null) {
            service.advance(service.screenAvailable(), false);
            service.store.end(LocalDate.now());
            service.state = service.store.state(LocalDate.now());
            service.forget();
            service.refreshFilters();
        }
    }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        if (store != null) {
            return;
        }
        preferences = BlockingSettings.preferences(this);
        store = new AccessStore(this, UnlockStore.get(this));
        state = store.reconnect(LocalDate.now());
        IntentFilter changes = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        changes.addAction(Intent.ACTION_TIME_CHANGED);
        changes.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(systemChanges, changes, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(systemChanges, changes);
        }
        instance = this;
        refreshFilters();
    }

    private void refreshFilters() {
        restricted = state.configured ? store.restrictions(BlockingSettings.protectedPackages(this))
                : Collections.emptySet();
        keyboard = BlockingSettings.keyboard(this);
        AccessibilityServiceInfo info = getServiceInfo();
        if (info != null) {
            info.eventTypes = restricted.isEmpty() ? 0 : WINDOW | ACTIVITY;
            info.packageNames = state.pkg == null ? restricted.toArray(new String[0]) : null;
            setServiceInfo(info);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (store == null || !state.configured) {
            return;
        }
        CharSequence source = event.getPackageName();
        if (source == null || SystemClock.uptimeMillis() - event.getEventTime() > 400) {
            // A delayed switch can invalidate the running timer, but cannot
            // establish a new foreground app or justify sending it Home.
            if (foreground != null && (source == null || !foreground.contentEquals(source))) {
                forget();
            }
            return;
        }
        if (!screenAvailable()) {
            advance(false, false);
            forget();
            return;
        }
        String pkg = source.toString();
        if (pkg.equals(keyboard)) {
            return;
        }
        boolean sameWindow = pkg.equals(foreground);
        advance(true, sameWindow);
        foreground = pkg;
        if (pkg.equals(state.pkg) && restricted.contains(pkg)) {
            if (lastWall == null) {
                runningGeneration = state.generation;
                lastElapsed = SystemClock.elapsedRealtime();
                lastWall = ZonedDateTime.now();
                scheduleTick();
            }
        } else {
            forget();
            if (restricted.contains(pkg) && !sameWindow) {
                returnHome(pkg);
            }
        }
    }

    private boolean screenAvailable() {
        PowerManager power = getSystemService(PowerManager.class);
        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        return power.isInteractive() && !keyguard.isKeyguardLocked();
    }

    private void advance(boolean interactive, boolean enforceExpiry) {
        ZonedDateTime wall = ZonedDateTime.now();
        String previous = state.pkg;
        if (lastWall != null) {
            long elapsed = SystemClock.elapsedRealtime();
            boolean observed = interactive && elapsed - lastElapsed <= 2000;
            state = store.observe(runningGeneration, foreground, observed, lastElapsed, elapsed, lastWall, wall);
            lastElapsed = elapsed;
            lastWall = wall;
        } else if (!wall.toLocalDate().equals(state.day) || state.clockBehind) {
            state = store.state(wall.toLocalDate());
        }
        if (previous != null && state.pkg == null) {
            if (enforceExpiry && interactive && previous.equals(foreground)) {
                returnHome(previous);
            }
            forget();
            refreshFilters();
        }
    }

    private void onTick() {
        if (lastWall == null) {
            return;
        }
        boolean interactive = screenAvailable();
        advance(interactive, true);
        if (interactive && lastWall != null && foreground.equals(state.pkg)) {
            scheduleTick();
        } else {
            forget();
        }
    }

    private void scheduleTick() {
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, Math.min(1000, state.remaining));
    }

    private void forget() {
        lastWall = null;
        foreground = null;
        handler.removeCallbacks(tick);
    }

    private void returnHome(String pkg) {
        if (BlockingSettings.protectedPackages(this).contains(pkg)) {
            return;
        }
        boolean success = performGlobalAction(GLOBAL_ACTION_HOME);
        preferences.edit().putString(BlockingSettings.LAST_PACKAGE, pkg)
                .putBoolean(BlockingSettings.LAST_SUCCESS, success).apply();
        long now = SystemClock.uptimeMillis();
        if (success && now - lastToastAt >= 1500) {
            lastToastAt = now;
            Toast.makeText(this, getString(R.string.blocked_toast,
                    BlockingSettings.appLabel(this, pkg)), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onInterrupt() {
        forget();
    }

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
        if (store != null) {
            forget();
            unregisterReceiver(systemChanges);
            store = null;
        }
    }
}
