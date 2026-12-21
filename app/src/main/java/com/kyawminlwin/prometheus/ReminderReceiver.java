package com.kyawminlwin.prometheus;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.time.ZonedDateTime;

public final class ReminderReceiver extends BroadcastReceiver {
    static final String QUIET_START = "quiet_start";
    static final String QUIET_END = "quiet_end";
    static final int DEFAULT_START = 22 * 60;
    static final int DEFAULT_END = 7 * 60;
    private static final String DAILY = "prometheus.reminder.daily";
    private static final String SNOOZED = "prometheus.reminder.snoozed";
    private static final String SNOOZE = "prometheus.reminder.snooze_button";
    private static final String CHANNEL = "daily_reminders";

    enum Kind {
        WATER(R.string.reminder_water, R.string.reminder_water_message, 11 * 60),
        SUPPLEMENTS(R.string.reminder_supplements, R.string.reminder_supplements_message, 9 * 60),
        TASKS(R.string.reminder_tasks, R.string.reminder_tasks_message, 10 * 60);

        final int title;
        final int message;
        final int defaultMinute;

        Kind(int title, int message, int defaultMinute) {
            this.title = title;
            this.message = message;
            this.defaultMinute = defaultMinute;
        }

        String timeKey() {
            return name() + "_minute";
        }

        String enabledKey() {
            return name() + "_enabled";
        }
    }

    static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("reminders", Context.MODE_PRIVATE);
    }

    static void reschedule(Context context, Kind kind) {
        SharedPreferences preferences = settings(context);
        AlarmManager alarms = context.getSystemService(AlarmManager.class);
        alarms.cancel(action(context, kind, DAILY, 0));
        if (!preferences.getBoolean(kind.enabledKey(), false)) {
            alarms.cancel(action(context, kind, SNOOZED, 0));
            preferences.edit().remove(dueKey(kind, DAILY)).remove(dueKey(kind, SNOOZED)).apply();
            context.getSystemService(NotificationManager.class).cancel(kind.ordinal());
            return;
        }
        ZonedDateTime next = ReminderSchedule.nextDaily(ZonedDateTime.now(),
                preferences.getInt(kind.timeKey(), kind.defaultMinute),
                preferences.getInt(QUIET_START, DEFAULT_START), preferences.getInt(QUIET_END, DEFAULT_END));
        if(kind==Kind.WATER)
            next=ReminderSchedule.water(ZonedDateTime.now(),preferences.getInt(kind.timeKey(),kind.defaultMinute),
                preferences.getInt(QUIET_START,DEFAULT_START),preferences.getInt(QUIET_END,DEFAULT_END),
                preferences.getLong("lastWater",0));
        if(kind==Kind.WATER){
            long snooze=preferences.getLong(dueKey(kind,SNOOZED),0L);
            if(snooze>System.currentTimeMillis()){
                ZonedDateTime resume=java.time.Instant.ofEpochMilli(snooze).atZone(next.getZone()).plusHours(3);
                if(next.isBefore(resume))next=ReminderSchedule.afterQuiet(resume,
                    preferences.getInt(QUIET_START,DEFAULT_START),preferences.getInt(QUIET_END,DEFAULT_END));
            }
        }
        schedule(context, kind, DAILY, next);
    }

    static void rescheduleAll(Context context) {
        for (Kind kind : Kind.values()) {
            reschedule(context, kind);
        }
    }

    private static String dueKey(Kind kind, String action) {
        return action + "." + kind.name();
    }

    private static void schedule(Context context, Kind kind, String action, ZonedDateTime target) {
        long due = target.toInstant().toEpochMilli();
        settings(context).edit().putLong(dueKey(kind, action), due).apply();
        context.getSystemService(AlarmManager.class)
                .setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, due, action(context, kind, action, due));
    }

    private static PendingIntent action(Context context, Kind kind, String action, long due) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(action)
                .putExtra("kind", kind.ordinal()).putExtra("due", due);
        return PendingIntent.getBroadcast(context, kind.ordinal(), intent,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action) || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            rescheduleAll(context);
            return;
        }
        int index = intent.getIntExtra("kind", -1);
        if (index < 0 || index >= Kind.values().length) {
            return;
        }
        Kind kind = Kind.values()[index];
        SharedPreferences preferences = settings(context);
        if (!preferences.getBoolean(kind.enabledKey(), false)) {
            return;
        }
        ZonedDateTime now = ZonedDateTime.now();
        int start = preferences.getInt(QUIET_START, DEFAULT_START);
        int end = preferences.getInt(QUIET_END, DEFAULT_END);
        if (SNOOZE.equals(action)) {
            context.getSystemService(NotificationManager.class).cancel(kind.ordinal());
            schedule(context, kind, SNOOZED, ReminderSchedule.afterQuiet(now.plusMinutes(kind==Kind.WATER?60:10), start, end));
            if(kind==Kind.WATER)reschedule(context,kind);
            return;
        }
        if (!DAILY.equals(action) && !SNOOZED.equals(action)) {
            return;
        }
        long due = intent.getLongExtra("due", -1);
        if (due <= 0 || due != preferences.getLong(dueKey(kind, action), -1)
                || now.toInstant().toEpochMilli() < due) {
            return;
        }
        ZonedDateTime allowed = ReminderSchedule.afterQuiet(now, start, end);
        if (!allowed.equals(now)) {
            schedule(context, kind, action, allowed);
            return;
        }
        preferences.edit().remove(dueKey(kind, action)).apply();
        if(kind==Kind.WATER){
            preferences.edit().putLong("lastWater",now.toInstant().toEpochMilli()).apply();
            reschedule(context,kind);
        } else if (DAILY.equals(action)) {
            reschedule(context, kind);
        }
        notifyUser(context, kind);
    }

    static void createChannel(Context context) {
        context.getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, context.getString(R.string.reminders), NotificationManager.IMPORTANCE_DEFAULT));
    }

    private static void notifyUser(Context context, Kind kind) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        createChannel(context);
        Class<?> target = kind == Kind.TASKS ? PlanActivity.class : ReminderActivity.class;
        Intent destination=new Intent(context,target);
        String message=context.getString(kind.message);
        if(kind==Kind.TASKS && settings(context).getBoolean("personal19",false)){
            int review=new Recall.Snapshot(context).first(System.currentTimeMillis());
            String task=null;
            for(PlanStore.ScheduledTask t:new PlanStore(UnlockStore.get(context)).tasksFor(java.time.LocalDate.now().toString())){
                if(t.submittedAt!=null)continue;
                if(task==null)task="Next up · "+t.task.title;
                if(t.startedAt!=null){task=(t.paused()?"Resume · ":"In progress · ")+t.task.title;break;}
            }
            if(task!=null)message=task+(review>=0?" · Recall due in "+Atlas.NAMES[review]:"");
            else if(review>=0){
                message="Ready for recall · "+Atlas.NAMES[review];
                destination=new Intent(context,SkillsActivity.class).putExtra("skill",review);
            }else return;
        }
        PendingIntent open = PendingIntent.getActivity(context, kind.ordinal(), destination,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info).setAutoCancel(true)
                .setContentTitle(context.getString(kind.title)).setContentText(message).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setContentIntent(open).addAction(new Notification.Action.Builder(null,
                        kind==Kind.WATER?"Snooze 1 hour":context.getString(R.string.snooze_reminder), action(context, kind, SNOOZE, 0)).build())
                .build();
        context.getSystemService(NotificationManager.class).notify(kind.ordinal(), notification);
    }
}
