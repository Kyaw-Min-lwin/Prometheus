package com.kyawminlwin.prometheus;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

final class UnlockStore extends SQLiteOpenHelper {
    static final int CHROME_PRICE = 10;
    static final int TEST_CREDIT = 10;

    private static UnlockStore instance;
    private final Context context;

    static synchronized UnlockStore get(Context context) {
        if (instance == null) {
            instance = new UnlockStore(context.getApplicationContext(), "prometheus.db");
        }
        return instance;
    }

    UnlockStore(Context context, String name) {
        super(context, name, null, 5);
        this.context = context;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY CHECK (id = 1), "
                + "points INTEGER NOT NULL CHECK (points >= 0), "
                + "xp INTEGER NOT NULL CHECK (xp >= 0), "
                + "chrome_ms INTEGER NOT NULL CHECK (chrome_ms >= 0))");
        db.execSQL("CREATE TABLE transactions (id INTEGER PRIMARY KEY, "
                + "points_delta INTEGER NOT NULL CHECK (points_delta != 0), "
                + "created_at_ms INTEGER NOT NULL)");
        long priorMs = BlockingSettings.preferences(context)
                .getLong(BlockingSettings.CHROME_REMAINING_MS, 0);
        db.execSQL("INSERT INTO wallet VALUES (1, 0, 0, ?)",
                new Object[] {new AllowanceTimer(priorMs).remainingMs()});
        PlanStore.createTables(db);
        ReviewStore.createTables(db);
        RecordsStore.createTables(db);
        RecordsSyncStore.createTables(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (newVersion != 5 || oldVersion < 1 || oldVersion >= newVersion) {
            throw new IllegalStateException("Missing database migration from " + oldVersion + " to " + newVersion);
        }
        if (oldVersion == 1) {
            PlanStore.createTables(db);
        }
        if (oldVersion <= 2) {
            ReviewStore.createTables(db);
        }
        if (oldVersion <= 3) {
            RecordsStore.createTables(db);
        }
        RecordsSyncStore.createTables(db);
    }

    Snapshot read() {
        return read(getReadableDatabase());
    }

    private Snapshot read(SQLiteDatabase db) {
        try (Cursor cursor = db.rawQuery("SELECT points, xp, chrome_ms FROM wallet WHERE id = 1", null)) {
            if (!cursor.moveToFirst()) {
                throw new IllegalStateException("Wallet row missing");
            }
            return new Snapshot(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2));
        }
    }

    void addTestCredit() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.execSQL("UPDATE wallet SET points = points + ? WHERE id = 1",
                    new Object[] {TEST_CREDIT});
            insertTransaction(db, TEST_CREDIT);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    Purchase buyChromeTime() {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Snapshot current = read(db);
            if (current.chromeMs > 0) {
                return Purchase.ALREADY_UNLOCKED;
            }
            if (current.points < CHROME_PRICE) {
                return Purchase.INSUFFICIENT_POINTS;
            }
            db.execSQL("UPDATE wallet SET points = points - ?, chrome_ms = ? WHERE id = 1",
                    new Object[] {CHROME_PRICE, AllowanceTimer.TRIAL_MS});
            insertTransaction(db, -CHROME_PRICE);
            db.setTransactionSuccessful();
            return Purchase.BOUGHT;
        } finally {
            db.endTransaction();
        }
    }

    void checkpoint(long remainingMs) {
        getWritableDatabase().execSQL("UPDATE wallet SET chrome_ms = ? WHERE id = 1",
                new Object[] {remainingMs});
    }

    List<Integer> recentPointChanges() {
        List<Integer> changes = new ArrayList<>();
        try (Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT points_delta FROM transactions ORDER BY id DESC LIMIT 5", null)) {
            while (cursor.moveToNext()) {
                changes.add(cursor.getInt(0));
            }
        }
        return changes;
    }

    private void insertTransaction(SQLiteDatabase db, int delta) {
        ContentValues values = new ContentValues();
        values.put("points_delta", delta);
        values.put("created_at_ms", System.currentTimeMillis());
        db.insertOrThrow("transactions", null, values);
    }

    enum Purchase { BOUGHT, ALREADY_UNLOCKED, INSUFFICIENT_POINTS, BLOCKING_UNAVAILABLE }

    static final class Snapshot {
        final long points;
        final long xp;
        final long chromeMs;

        Snapshot(long points, long xp, long chromeMs) {
            this.points = points;
            this.xp = xp;
            this.chromeMs = chromeMs;
        }
    }
}
