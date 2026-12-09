package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.sqlite.SQLiteException;

import java.util.Arrays;
import java.util.Collections;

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
    private Context context;
    private UnlockStore store;

    @Before
    public void openStore() {
        context = RuntimeEnvironment.getApplication();
        context.deleteDatabase(DB_NAME);
        store = new UnlockStore(context, DB_NAME);
    }

    @After
    public void closeStore() {
        store.close();
        context.deleteDatabase(DB_NAME);
    }

    @Test
    public void rejectsPurchaseWithoutEnoughPoints() {
        assertEquals(UnlockStore.Purchase.INSUFFICIENT_POINTS, store.buyChromeTime());
        assertEquals(0, store.read().chromeMs);
        assertTrue(store.recentPointChanges().isEmpty());
    }

    @Test
    public void buyingDeductsOnceAndKeepsXpSeparate() {
        store.addTestCredit();
        store.addTestCredit();
        assertEquals(UnlockStore.Purchase.BOUGHT, store.buyChromeTime());
        assertEquals(UnlockStore.Purchase.ALREADY_UNLOCKED, store.buyChromeTime());
        assertEquals(10, store.read().points);
        assertEquals(0, store.read().xp);
        assertEquals(AllowanceTimer.TRIAL_MS, store.read().chromeMs);
        assertEquals(Arrays.asList(-10, 10, 10), store.recentPointChanges());
    }

    @Test
    public void walletAndCheckpointSurviveReopening() {
        store.addTestCredit();
        assertEquals(UnlockStore.Purchase.BOUGHT, store.buyChromeTime());
        store.checkpoint(92_000);
        store.close();
        store = new UnlockStore(context, DB_NAME);
        assertEquals(0, store.read().points);
        assertEquals(92_000, store.read().chromeMs);
        assertEquals(Arrays.asList(-10, 10), store.recentPointChanges());
    }

    @Test
    public void rollsBackDebitAndAllowanceIfLedgerWriteFails() {
        store.addTestCredit();
        store.getWritableDatabase().execSQL("CREATE TRIGGER reject_debit BEFORE INSERT ON transactions "
                + "WHEN NEW.points_delta < 0 BEGIN SELECT RAISE(ABORT, 'test rejection'); END");
        assertThrows(SQLiteException.class, () -> store.buyChromeTime());
        assertEquals(10, store.read().points);
        assertEquals(0, store.read().chromeMs);
        assertEquals(Collections.singletonList(10), store.recentPointChanges());
    }
}
