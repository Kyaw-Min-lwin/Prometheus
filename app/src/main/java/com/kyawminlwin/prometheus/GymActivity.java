package com.kyawminlwin.prometheus;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputFilter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.TimeUnit;

public final class GymActivity extends Activity {
    private static final int REQUEST_LOCATION = 1;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> finishFix(this.bestLocation);
    private final LocationListener listener = new LocationListener() {
        @Override
        public void onLocationChanged(Location location) {
            long age = SystemClock.elapsedRealtimeNanos() - location.getElapsedRealtimeNanos();
            if (!requestActive || !location.hasAccuracy() || age < 0
                    || age > TimeUnit.SECONDS.toNanos(8)) {
                return;
            }
            if (bestLocation == null || location.getAccuracy() < bestLocation.getAccuracy()) {
                bestLocation = location;
            }
            if (GymProximity.usable(location.getAccuracy())) {
                finishFix(location);
            }
        }

        @Override public void onProviderEnabled(String provider) {}
        @Override public void onProviderDisabled(String provider) {}
        @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
    };

    private LocationManager locationManager;
    private SharedPreferences settings;
    private Location bestLocation;
    private boolean requestActive;
    private boolean savingAnchor;
    private TextView status;
    private TextView history;
    private Button checkIn;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = getSharedPreferences("gym", MODE_PRIVATE);
        locationManager = getSystemService(LocationManager.class);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(24 * getResources().getDisplayMetrics().density);
        layout.setPadding(inset, inset, inset, inset);
        scroll.setBackgroundColor(Folio.INK);
        scroll.addView(layout);
        Folio.title(layout,"Gym & training");
        setContentView(scroll);

        Button training=new Button(this);
        training.setText("Log exercises & training history");
        training.setOnClickListener(v->new Training(this).show());
        Folio.control(training);layout.addView(training);
        Folio.section(layout,"LOCATION CHECK-IN");
        Button anchor = new Button(this);
        anchor.setText(R.string.set_gym_location);
        anchor.setAllCaps(false);
        anchor.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setMessage(R.string.gym_anchor_confirmation)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.set_gym_location, (dialog, which) -> requestFix(true))
                .show());
        Folio.control(anchor);layout.addView(anchor);
        checkIn = new Button(this);
        checkIn.setText(R.string.gym_check_in);
        checkIn.setAllCaps(false);
        checkIn.setOnClickListener(view -> requestFix(false));
        Folio.control(checkIn);layout.addView(checkIn);
        status = new TextView(this);
        status.setAccessibilityLiveRegion(TextView.ACCESSIBILITY_LIVE_REGION_POLITE);
        Folio.copy(status);layout.addView(status);
        history = new TextView(this);
        Folio.copy(history);layout.addView(history);
        showSavedState();
    }

    private void showSavedState() {
        boolean configured = settings.contains("lat");
        checkIn.setEnabled(configured);
        status.setText(configured ? R.string.gym_configured : R.string.gym_not_configured);
        JSONArray entries = entries();
        StringBuilder text = new StringBuilder(getString(R.string.gym_recent));
        for (int i = entries.length() - 1; i >= 0 && i >= entries.length() - 10; i--) {
            JSONObject entry = entries.optJSONObject(i);
            if (entry != null) {
                text.append("\n\n").append(DateFormat.getDateTimeInstance().format(new Date(entry.optLong("time"))));
                String note = entry.optString("note");
                if (!note.isEmpty()) {
                    text.append("\n").append(note);
                }
            }
        }
        history.setText(text);
    }

    private JSONArray entries() {
        try {
            return new JSONArray(settings.getString("log", "[]"));
        } catch (JSONException invalid) {
            return new JSONArray();
        }
    }

    private void requestFix(boolean anchor) {
        savingAnchor = anchor;
        if (!hasLocation()) {
            requestPermissions(new String[] {Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQUEST_LOCATION);
            return;
        }
        startFix();
    }

    private boolean hasLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request == REQUEST_LOCATION) {
            if (hasLocation()) {
                startFix();
            } else {
                status.setText(R.string.gym_permission_needed);
            }
        }
    }

    private void startFix() {
        stopFix();
        if (!hasLocation() || locationManager == null) {
            status.setText(R.string.gym_permission_needed);
            return;
        }
        status.setText(R.string.gym_waiting);
        bestLocation = null;
        requestActive = true;
        boolean started = false;
        for (String provider : new String[] {LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                if (locationManager.isProviderEnabled(provider)) {
                    locationManager.requestLocationUpdates(provider, 1000, 0, listener, Looper.getMainLooper());
                    started = true;
                }
            } catch (IllegalArgumentException | SecurityException unavailable) {
                // Another enabled provider can still supply a fix.
            }
        }
        if (started) {
            handler.postDelayed(timeout, 20_000);
        } else {
            finishFix(null);
        }
    }

    private void stopFix() {
        handler.removeCallbacks(timeout);
        if (requestActive) {
            requestActive = false;
            locationManager.removeUpdates(listener);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (requestActive) {
            stopFix();
            status.setText(R.string.gym_fix_unavailable);
        }
    }

    private void finishFix(Location fix) {
        stopFix();
        if (fix == null) {
            status.setText(R.string.gym_fix_unavailable);
            return;
        }
        if (savingAnchor) {
            if (!GymProximity.usable(fix.getAccuracy())) {
                status.setText(getString(R.string.gym_anchor_uncertain, Math.round(fix.getAccuracy())));
                return;
            }
            settings.edit().putLong("lat", Double.doubleToLongBits(fix.getLatitude()))
                    .putLong("lon", Double.doubleToLongBits(fix.getLongitude()))
                    .putFloat("accuracy", fix.getAccuracy()).apply();
            showSavedState();
            return;
        }
        float[] metres = new float[1];
        Location.distanceBetween(fix.getLatitude(), fix.getLongitude(),
                Double.longBitsToDouble(settings.getLong("lat", 0)),
                Double.longBitsToDouble(settings.getLong("lon", 0)), metres);
        GymProximity.Result result = GymProximity.assess(metres[0], fix.getAccuracy(),
                settings.getFloat("accuracy", Float.NaN));
        int message = result == GymProximity.Result.NEAR ? R.string.gym_near
                : result == GymProximity.Result.FAR ? R.string.gym_far : R.string.gym_uncertain;
        status.setText(getString(message, Math.round(metres[0]), Math.round(fix.getAccuracy())));
        if (result == GymProximity.Result.NEAR) {
            logCheckIn(status.getText());
        }
    }

    private void logCheckIn(CharSequence details) {
        EditText note = new EditText(this);
        note.setHint(R.string.workout_note);
        note.setFilters(new InputFilter[] {new InputFilter.LengthFilter(500)});
        new AlertDialog.Builder(this).setMessage(details).setView(note)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_check_in, (dialog, which) -> {
                    JSONArray previous = entries();
                    JSONArray latest = new JSONArray();
                    for (int i = Math.max(0, previous.length() - 49); i < previous.length(); i++) {
                        latest.put(previous.optJSONObject(i));
                    }
                    try {
                        latest.put(new JSONObject().put("time", System.currentTimeMillis())
                                .put("note", note.getText().toString().trim()));
                        settings.edit().putString("log", latest.toString()).apply();
                        showSavedState();
                        status.setText(R.string.gym_check_in_saved);
                    } catch (JSONException invalid) {
                        status.setText(R.string.gym_save_failed);
                    }
                }).show();
    }
}
