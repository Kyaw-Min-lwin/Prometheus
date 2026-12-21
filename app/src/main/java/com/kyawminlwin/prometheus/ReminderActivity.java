package com.kyawminlwin.prometheus;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.function.IntConsumer;

public final class ReminderActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 1;
    private LinearLayout content;
    private SharedPreferences settings;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        settings = ReminderReceiver.settings(this);
        ReminderReceiver.createChannel(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(inset, inset, inset, inset);
        scroll.setBackgroundColor(Folio.INK);scroll.addView(content);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    private void render() {
        content.removeAllViews();
        Folio.title(content,"Reminders");
        TextView info = new TextView(this);
        info.setText(getString(R.string.reminder_timing_note)+"\nWater · up to four reminders, three hours apart from your chosen first time. Snooze for one hour.");
        Folio.copy(info);content.addView(info);
        CheckBox personal=new CheckBox(this);
        personal.setText("Personalise task reminders with your next task or due skill on this device");
        personal.setChecked(settings.getBoolean("personal19",false));
        personal.setOnCheckedChangeListener((v,on)->settings.edit().putBoolean("personal19",on).apply());
        personal.setTextColor(Folio.PAPER);personal.setMinHeight(ViaductNav.dp(this,52));
        if (!getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            button(getString(R.string.enable_notifications), this::enableNotifications);
        }
        Folio.section(content,"SCHEDULE");
        for (ReminderReceiver.Kind kind : ReminderReceiver.Kind.values()) {
            CheckBox enabled = new CheckBox(this);
            enabled.setText(kind.title);
            enabled.setChecked(settings.getBoolean(kind.enabledKey(), false));
            enabled.setOnCheckedChangeListener((view, checked) -> {
                settings.edit().putBoolean(kind.enabledKey(), checked).apply();
                ReminderReceiver.reschedule(this, kind);
            });
            enabled.setTextColor(Folio.PAPER);enabled.setMinHeight(ViaductNav.dp(this,48));
            content.addView(enabled);
            if(kind==ReminderReceiver.Kind.TASKS)content.addView(personal);
            int minute = settings.getInt(kind.timeKey(), kind.defaultMinute);
            button(getString(R.string.reminder_time, getString(kind.title), format(minute)), () ->
                    pickTime(minute, value -> {
                        settings.edit().putInt(kind.timeKey(), value).apply();
                        ReminderReceiver.reschedule(this, kind);
                        render();
                    }));
        }
        Folio.section(content,"QUIET HOURS");
        int start = settings.getInt(ReminderReceiver.QUIET_START, ReminderReceiver.DEFAULT_START);
        int end = settings.getInt(ReminderReceiver.QUIET_END, ReminderReceiver.DEFAULT_END);
        button(getString(R.string.quiet_start, format(start)), () ->
                pickTime(start, value -> updateQuiet(ReminderReceiver.QUIET_START, value)));
        button(getString(R.string.quiet_end, format(end)), () ->
                pickTime(end, value -> updateQuiet(ReminderReceiver.QUIET_END, value)));
        TextView quiet = new TextView(this);
        quiet.setText(R.string.quiet_hours_hint);
        Folio.copy(quiet);content.addView(quiet);
    }

    private void updateQuiet(String key, int value) {
        settings.edit().putInt(key, value).apply();
        ReminderReceiver.rescheduleAll(this);
        render();
    }

    private void enableNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
                && !settings.getBoolean("notification_requested", false)) {
            settings.edit().putBoolean("notification_requested", true).apply();
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REQUEST_NOTIFICATIONS);
            return;
        }
        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] permissions, int[] grants) {
        super.onRequestPermissionsResult(request, permissions, grants);
        if (request == REQUEST_NOTIFICATIONS) {
            render();
        }
    }

    private void pickTime(int current, IntConsumer callback) {
        new TimePickerDialog(this, (picker, hour, minute) -> callback.accept(hour * 60 + minute),
                current / 60, current % 60, android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private String format(int minute) {
        return LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT));
    }

    private void button(String text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(view -> action.run());
        Folio.control(button);content.addView(button);
    }
}
