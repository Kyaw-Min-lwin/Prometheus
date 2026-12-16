package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.SQLiteMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@SQLiteMode(SQLiteMode.Mode.NATIVE)
public final class UnlockStoreTest {
    private static final String DB_NAME = "wallet-test.db";
    private static final String CHROME = BlockingSettings.CHROME;
    private static final String TIKTOK = "com.zhiliaoapp.musically";
    private static final ZonedDateTime START = ZonedDateTime.parse("2026-12-10T12:00:00Z[Europe/London]");
    private static final LocalDate TODAY = START.toLocalDate();
    private Context context;
    private UnlockStore wallet;
    private AccessStore access;

    @Before
    public void openStore() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(DB_NAME);
        BlockingSettings.preferences(context).edit().clear().commit();
        wallet = new UnlockStore(context, DB_NAME);
        access = new AccessStore(context, wallet);
    }

    @After
    public void closeStore() {
        wallet.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void restrictionsCanOnlyBeAddedAndEssentialsStayAvailable() {
        assertEquals(AccessStore.Result.INVALID_REQUEST, access.request(CHROME, 30_000, false, TODAY));
        access.configure(Collections.singleton("com.example.university"));
        access.addRestrictions(new HashSet<>(Arrays.asList(TIKTOK, "com.example.games", "com.whatsapp",
                "com.example.university", CHROME)));
        assertFalse(access.configure(Collections.singleton(TIKTOK)));
        assertEquals(new HashSet<>(Arrays.asList(CHROME, TIKTOK, "com.example.games")),
                access.restrictions(BlockingSettings.protectedPackages(context)));
        reopen();
        assertTrue(access.restrictions(BlockingSettings.protectedPackages(context)).contains(TIKTOK));
    }

    @Test
    public void pendingSessionDebitsOnlyCoveredInteractiveUseAndDoesNotCountOverlapTwice() {
        setup();
        assertEquals(AccessStore.DAILY_MS, access.state(TODAY).buffer);
        assertEquals(AccessStore.Result.STARTED, access.request(CHROME, 60_000, false, TODAY));
        assertEquals(AccessStore.Result.ACTIVE_SESSION, access.request(TIKTOK, 30_000, false, TODAY));
        long token = access.state(TODAY).generation;
        assertEquals(60_000, observe(token, TIKTOK, true, 0, 5_000).remaining);
        assertEquals(60_000, observe(token, CHROME, false, 0, 10_000).remaining);
        assertEquals(52_000, observe(token, CHROME, true, 10_000, 18_000).remaining);
        assertEquals(52_000, observe(token, CHROME, true, 10_000, 18_000).remaining);
        assertEquals(50_000, observe(token, CHROME, true, 16_000, 20_000).remaining);
        access.end(TODAY);
        assertEquals(AccessStore.Result.STARTED, access.request(TIKTOK, 30_000, false, TODAY));
        assertEquals(AccessStore.DAILY_MS - 10_000, access.state(TODAY).buffer);
        assertEquals(30_000, observe(token, CHROME, true, 20_000, 30_000).remaining);
        AccessStore.State recovered = access.reconnect(TODAY);
        assertEquals(30_000, observe(recovered.generation, TIKTOK, true, 0, 1).remaining + 1);
    }

    @Test
    public void purchaseIsBufferFirstAndDuplicateRequestCannotDebitTwice() {
        setup();
        wallet.addTestCredit();
        wallet.addTestCredit();
        assertEquals(AccessStore.Result.BUFFER_FIRST, access.request(TIKTOK, 0, true, TODAY));
        exhaust(TODAY);
        assertNull(access.state(TODAY).pkg);
        assertEquals(20, wallet.read().points);
        assertEquals(AccessStore.Result.STARTED, access.request(TIKTOK, 0, true, TODAY));
        assertEquals(AccessStore.Result.ACTIVE_SESSION, access.request(TIKTOK, 0, true, TODAY));
        assertEquals(10, wallet.read().points);
        assertEquals(0, wallet.read().xp);
        assertEquals(Arrays.asList(-10, 10, 10), wallet.recentPointChanges());
        access.end(TODAY);
        assertEquals(AccessStore.Result.PAID_TIME_RESERVED, access.request(CHROME, 0, true, TODAY));
        assertEquals(AccessStore.Result.STARTED, access.request(TIKTOK, 0, true, TODAY));
        assertEquals(10, wallet.read().points);
    }

    @Test
    public void failedPurchaseLeavesNoSessionAndRollsBackWallet() {
        setup();
        exhaust(TODAY);
        assertEquals(AccessStore.Result.INSUFFICIENT_POINTS, access.request(CHROME, 0, true, TODAY));
        wallet.addTestCredit();
        wallet.getWritableDatabase().execSQL("CREATE TRIGGER reject_debit BEFORE INSERT ON transactions "
                + "WHEN NEW.points_delta < 0 BEGIN SELECT RAISE(ABORT, 'test rejection'); END");
        assertThrows(SQLiteException.class, () -> access.request(CHROME, 0, true, TODAY));
        assertEquals(10, wallet.read().points);
        assertNull(access.state(TODAY).pkg);
        assertEquals(0, access.state(TODAY).paidBalance);
    }

    @Test
    public void midnightExpiresBufferStartsNewDayAndRefusesBackwardsGrants() {
        setup();
        LocalDate sunday = LocalDate.parse("2027-03-28");
        ZonedDateTime before = ZonedDateTime.parse("2027-03-28T23:59:59.500+01:00[Europe/London]");
        access.request(CHROME, 60_000, false, sunday);
        long generation = access.state(sunday).generation;
        ZonedDateTime next = before.plusSeconds(1);
        AccessStore.State rolled = access.observe(generation, CHROME, true, 500, 1500, before, next);
        assertNull(rolled.pkg);
        assertEquals(AccessStore.DAILY_MS, rolled.buffer);
        assertEquals(500, AccessTime.coveredMillis(1000, before, next));
        assertEquals(AccessStore.Result.CLOCK_BEHIND, access.request(CHROME, 500, false, sunday));
        assertEquals(AccessStore.DAILY_MS, access.state(next.toLocalDate()).buffer);
        assertEquals(0, AccessTime.coveredMillis(1000, before, before.withZoneSameInstant(java.time.ZoneId.of("Asia/Tokyo"))));
    }

    @Test
    public void migratesV5WalletRestrictionsAndPaidTimeAndClipsPaidAtMidnight() {
        BlockingSettings.preferences(context).edit().putString(BlockingSettings.SECOND_APP, TIKTOK).commit();
        try (SQLiteDatabase previous = context.openOrCreateDatabase(DB_NAME, Context.MODE_PRIVATE, null)) {
            previous.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY, points INTEGER, xp INTEGER, chrome_ms INTEGER)");
            previous.execSQL("INSERT INTO wallet VALUES (1, 25, 7, 8000)");
            PlanStore.createTables(previous);
            ReviewStore.createTables(previous);
            RecordsStore.createTables(previous);
            RecordsSyncStore.createTables(previous);
            previous.setVersion(5);
        }
        assertEquals(25, wallet.read().points);
        assertEquals(7, wallet.read().xp);
        assertEquals(8000, access.state(TODAY).paidBalance);
        assertTrue(access.restrictions(BlockingSettings.protectedPackages(context)).contains(TIKTOK));
        access.configure(Collections.emptySet());
        assertEquals(AccessStore.Result.BUFFER_FIRST, access.request(CHROME, 0, true, TODAY));
        exhaust(TODAY);
        assertEquals(AccessStore.Result.STARTED, access.request(CHROME, 0, true, TODAY));
        long token = access.state(TODAY).generation;
        ZonedDateTime before = START.withHour(23).withMinute(59).withSecond(59);
        AccessStore.State rolled = access.observe(token, CHROME, true, 20_000, 22_000, before, before.plusSeconds(2));
        assertEquals(7000, rolled.paidBalance);
        assertNull(rolled.pkg);
        reopen();
        assertEquals(7000, access.state(TODAY.plusDays(1)).paidBalance);
        assertEquals(AccessStore.Result.BUFFER_FIRST, access.request(CHROME, 0, true, TODAY.plusDays(1)));
        assertEquals(25, wallet.read().points);
    }

    @Test
    public void delayedSwitchAndDashboardPauseUntilFreshForegroundEvent() {
        org.robolectric.android.controller.ServiceController<BlockingService> controller =
                org.robolectric.Robolectric.buildService(BlockingService.class).create();
        BlockingService service = controller.get();
        AccessStore live = new AccessStore(service, UnlockStore.get(service));
        live.configure(Collections.emptySet());
        service.onServiceConnected();
        try {
            assertEquals(AccessStore.Result.STARTED, BlockingService.request(CHROME, 30_000, false));
            sendWindow(service, CHROME, 0);
            idleOneSecond();
            long left = live.state(LocalDate.now()).remaining;
            assertTrue(left < 30_000);
            sendWindow(service, "com.whatsapp", 500);
            idleOneSecond();
            assertEquals(left, live.state(LocalDate.now()).remaining);
            sendWindow(service, CHROME, 0);
            idleOneSecond();
            BlockingService.configurationChanged();
            long paused = live.state(LocalDate.now()).remaining;
            assertTrue(paused < left);
            idleOneSecond();
            assertEquals(paused, live.state(LocalDate.now()).remaining);
        } finally {
            BlockingService.endSession();
            controller.destroy();
        }
    }

    private void idleOneSecond() {
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(1, java.util.concurrent.TimeUnit.SECONDS);
    }

    private void sendWindow(BlockingService service, String pkg, long delay) {
        android.view.accessibility.AccessibilityEvent event = android.view.accessibility.AccessibilityEvent
                .obtain(android.view.accessibility.AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
        event.setEventTime(android.os.SystemClock.uptimeMillis() - delay);
        event.setPackageName(pkg);
        service.onAccessibilityEvent(event);
    }

    private void setup() {
        access.configure(Collections.emptySet());
        access.addRestrictions(Collections.singleton(TIKTOK));
    }

    private void exhaust(LocalDate day) {
        assertEquals(AccessStore.Result.STARTED, access.request(CHROME, AccessStore.DAILY_MS, false, day));
        long token = access.state(day).generation;
        observe(token, CHROME, true, 0, AccessStore.DAILY_MS);
        assertEquals(0, access.state(day).buffer);
    }

    private AccessStore.State observe(long token, String pkg, boolean interactive, long since, long end) {
        return access.observe(token, pkg, interactive, since, end, START.plusNanos(since * 1_000_000),
                START.plusNanos(end * 1_000_000));
    }

    private void reopen() {
        wallet.close();
        wallet = new UnlockStore(context, DB_NAME);
        access = new AccessStore(context, wallet);
    }
}
