package com.kyawminlwin.prometheus;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.Function;

final class AccessStore {
    static final long DAILY_MS = 180 * 60_000L;
    static final long PAID_MS = 120_000L;
    static final int PRICE = 10;

    enum Result { STARTED, BUFFER_FIRST, INSUFFICIENT_POINTS, PAID_TIME_RESERVED,
        ACTIVE_SESSION, INVALID_REQUEST, CLOCK_BEHIND, SERVICE_UNAVAILABLE }

    private final UnlockStore wallet;
    private final Context context;

    AccessStore(Context context, UnlockStore wallet) {
        this.context = context;
        this.wallet = wallet;
    }

    static void createTables(SQLiteDatabase db, Context context) {
        db.execSQL("CREATE TABLE restricted_packages (package TEXT PRIMARY KEY NOT NULL)");
        db.execSQL("CREATE TABLE essential_packages (package TEXT PRIMARY KEY NOT NULL)");
        db.execSQL("CREATE TABLE access_state (id INTEGER PRIMARY KEY CHECK(id=1),"
                + " configured INTEGER NOT NULL DEFAULT 0, day TEXT, buffer INTEGER NOT NULL DEFAULT 0 CHECK(buffer>=0 AND buffer<=10800000),"
                + " package TEXT, requested INTEGER NOT NULL DEFAULT 0 CHECK(requested>=0),"
                + " paid_session INTEGER NOT NULL DEFAULT 0, generation INTEGER NOT NULL DEFAULT 0,"
                + " observed_until INTEGER NOT NULL DEFAULT 0,"
                + " paid_package TEXT, paid_balance INTEGER NOT NULL DEFAULT 0 CHECK(paid_balance>=0))");
        db.execSQL("INSERT INTO access_state(id,paid_package,paid_balance)"
                + " SELECT 1, CASE WHEN chrome_ms>0 THEN ? ELSE NULL END, chrome_ms FROM wallet WHERE id=1",
                new Object[] {BlockingSettings.CHROME});
        db.execSQL("UPDATE wallet SET chrome_ms=0 WHERE id=1");
        addPackage(db, "restricted_packages", BlockingSettings.CHROME);
        String previous = BlockingSettings.preferences(context).getString(BlockingSettings.SECOND_APP, null);
        if (validPackage(previous) && !BlockingSettings.protectedPackages(context).contains(previous)) {
            addPackage(db, "restricted_packages", previous);
        }
    }

    private static boolean validPackage(String pkg) {
        return pkg != null && pkg.matches("[A-Za-z0-9_]+(?:\\.[A-Za-z0-9_]+)+");
    }

    private static void addPackage(SQLiteDatabase db, String table, String pkg) {
        ContentValues row = new ContentValues();
        row.put("package", pkg);
        db.insertWithOnConflict(table, null, row, SQLiteDatabase.CONFLICT_IGNORE);
    }

    boolean configure(Set<String> essential) {
        return transaction(db -> {
            State state = read(db);
            if (state.configured) {
                return false;
            }
            for (String pkg : essential) {
                if (validPackage(pkg) && !BlockingSettings.CHROME.equals(pkg)) {
                    addPackage(db, "essential_packages", pkg);
                }
            }
            state.configured = true;
            save(db, state);
            return true;
        });
    }

    void addRestrictions(Set<String> selection) {
        Set<String> excluded = BlockingSettings.protectedPackages(context);
        transaction(db -> {
            if (read(db).configured) {
                excluded.addAll(packages(db, "essential_packages"));
                for (String pkg : selection) {
                    if (validPackage(pkg) && !excluded.contains(pkg)) {
                        addPackage(db, "restricted_packages", pkg);
                    }
                }
            }
            return null;
        });
    }

    Set<String> restrictions(Set<String> protectedPackages) {
        SQLiteDatabase db = wallet.getReadableDatabase();
        Set<String> result = packages(db, "restricted_packages");
        result.removeAll(packages(db, "essential_packages"));
        result.removeAll(protectedPackages);
        return result;
    }

    Set<String> essential() {
        return packages(wallet.getReadableDatabase(), "essential_packages");
    }

    private static Set<String> packages(SQLiteDatabase db, String table) {
        Set<String> result = new LinkedHashSet<>();
        try (Cursor rows = db.rawQuery("SELECT package FROM " + table + " ORDER BY package", null)) {
            while (rows.moveToNext()) {
                result.add(rows.getString(0));
            }
        }
        return result;
    }

    State state(LocalDate today) {
        return transaction(db -> reconcile(db, read(db), today));
    }

    Result request(String pkg, long duration, boolean paid, LocalDate today) {
        if (!validPackage(pkg) || BlockingSettings.protectedPackages(context).contains(pkg)) {
            return Result.INVALID_REQUEST;
        }
        return transaction(db -> {
            State state = reconcile(db, read(db), today);
            if (!state.configured || !packages(db, "restricted_packages").contains(pkg)
                    || packages(db, "essential_packages").contains(pkg)) {
                return Result.INVALID_REQUEST;
            }
            if (state.clockBehind) {
                return Result.CLOCK_BEHIND;
            }
            if (state.pkg != null) {
                return Result.ACTIVE_SESSION;
            }
            if (paid) {
                if (state.buffer > 0) {
                    return Result.BUFFER_FIRST;
                }
                if (state.paidBalance > 0 && !pkg.equals(state.paidPackage)) {
                    return Result.PAID_TIME_RESERVED;
                }
                if (state.paidBalance == 0) {
                    if (!wallet.debitAccess(db, PRICE)) {
                        return Result.INSUFFICIENT_POINTS;
                    }
                    state.paidPackage = pkg;
                    state.paidBalance = PAID_MS;
                }
                state.remaining = state.paidBalance;
            } else {
                if (duration <= 0 || duration > state.buffer) {
                    return Result.INVALID_REQUEST;
                }
                state.remaining = duration;
            }
            state.pkg = pkg;
            state.paidSession = paid;
            state.generation++;
            save(db, state);
            return Result.STARTED;
        });
    }

    void end(LocalDate today) {
        transaction(db -> {
            State state = reconcile(db, read(db), today);
            if (state.pkg != null) {
                state.end();
                save(db, state);
            }
            return null;
        });
    }

    State reconnect(LocalDate today) {
        return transaction(db -> {
            State state = reconcile(db, read(db), today);
            if (state.pkg != null) {
                state.generation++;
                state.observedUntil = 0;
                save(db, state);
            }
            return state;
        });
    }

    State observe(long generation, String pkg, boolean interactive, long since, long end,
            ZonedDateTime start, ZonedDateTime now) {
        return transaction(db -> {
            State state = read(db);
            if (state.configured && state.generation == generation && pkg != null && pkg.equals(state.pkg)
                    && interactive && start.toLocalDate().equals(state.day) && end > state.observedUntil) {
                long covered = AccessTime.coveredMillis(end - since, start, now);
                covered = Math.max(0, covered - Math.max(0, state.observedUntil - since));
                state.observedUntil = end;
                long spent = Math.min(covered, Math.min(state.remaining,
                        state.paidSession ? state.paidBalance : state.buffer));
                if (spent > 0 && (!state.paidSession || state.buffer == 0)) {
                    state.remaining -= spent;
                    if (state.paidSession) {
                        state.paidBalance -= spent;
                        if (state.paidBalance == 0) {
                            state.paidPackage = null;
                        }
                    } else {
                        state.buffer -= spent;
                    }
                    if (state.remaining == 0) {
                        state.end();
                    }
                }
                save(db, state);
            }
            return reconcile(db, state, now.toLocalDate());
        });
    }

    private State reconcile(SQLiteDatabase db, State state, LocalDate today) {
        if (state.day == null || today.isAfter(state.day)) {
            state.end();
            state.day = today;
            state.buffer = DAILY_MS;
            save(db, state);
        } else if (today.isBefore(state.day)) {
            if (state.pkg != null) {
                state.end();
                save(db, state);
            }
            state.clockBehind = true;
        }
        return state;
    }

    private <T> T transaction(Function<SQLiteDatabase, T> work) {
        SQLiteDatabase db = wallet.getWritableDatabase();
        db.beginTransaction();
        try {
            T result = work.apply(db);
            db.setTransactionSuccessful();
            return result;
        } finally {
            db.endTransaction();
        }
    }

    private static State read(SQLiteDatabase db) {
        try (Cursor c = db.rawQuery("SELECT configured,day,buffer,package,requested,paid_session,generation,"
                + "paid_package,paid_balance,observed_until FROM access_state WHERE id=1", null)) {
            if (!c.moveToFirst()) {
                throw new IllegalStateException("Access state is missing");
            }
            State s = new State();
            s.configured = c.getInt(0) != 0;
            s.day = c.isNull(1) ? null : LocalDate.parse(c.getString(1));
            s.buffer = c.getLong(2);
            s.pkg = c.getString(3);
            s.remaining = c.getLong(4);
            s.paidSession = c.getInt(5) != 0;
            s.generation = c.getLong(6);
            s.paidPackage = c.getString(7);
            s.paidBalance = c.getLong(8);
            s.observedUntil = c.getLong(9);
            return s;
        }
    }

    private static void save(SQLiteDatabase db, State s) {
        ContentValues v = new ContentValues();
        v.put("configured", s.configured);
        v.put("day", s.day == null ? null : s.day.toString());
        v.put("buffer", s.buffer);
        v.put("package", s.pkg);
        v.put("requested", s.remaining);
        v.put("paid_session", s.paidSession);
        v.put("generation", s.generation);
        v.put("paid_package", s.paidPackage);
        v.put("paid_balance", s.paidBalance);
        v.put("observed_until", s.observedUntil);
        db.update("access_state", v, "id=1", null);
    }

    static final class State {
        boolean configured;
        boolean clockBehind;
        LocalDate day;
        long buffer;
        String pkg;
        long remaining;
        boolean paidSession;
        long generation;
        String paidPackage;
        long paidBalance;
        long observedUntil;

        private void end() {
            pkg = null;
            remaining = 0;
            paidSession = false;
            observedUntil = 0;
            generation++;
        }
    }
}
