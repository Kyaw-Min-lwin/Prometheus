package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.graphics.Typeface;
import android.widget.TextView;

import java.text.Collator;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

public class MainActivity extends Activity {
    private static final Pattern GYM = Pattern.compile("\\bgym\\b", Pattern.CASE_INSENSITIVE);
    private SharedPreferences preferences;
    private UnlockStore wallet;
    private AccessStore access;

    private long synced;
    private boolean displayedConnection;
    private LocalDate displayedDay;
    private final Runnable checkStatus = new Runnable() {
        @Override public void run() {
            if (synced != DriveSync.changed || displayedConnection != BlockingService.isConnected() || !LocalDate.now().equals(displayedDay)) {
                showStatus();
            }
            findViewById(R.id.service_status).postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        boolean more = this instanceof MoreActivity;
        View dashboard = getLayoutInflater().inflate(R.layout.activity_main, null);
        setContentView(ViaductNav.wrap(this, dashboard, more ? 4 : 0));
        for (int id : new int[]{R.id.landscape, R.id.today_panel, R.id.agenda})
            findViewById(id).setVisibility(more ? View.GONE : View.VISIBLE);
        for (int id : new int[]{R.id.more_panel, R.id.settings_panel})
            findViewById(id).setVisibility(more ? View.VISIBLE : View.GONE);
        // Keep the skyline. Let both labels share one wrapping column above it.
        android.widget.FrameLayout sky=findViewById(R.id.landscape);
        TextView brand=findViewById(R.id.brand);
        TextView todayTitle=(TextView)sky.getChildAt(sky.indexOfChild(brand)+1);
        sky.removeView(brand);sky.removeView(todayTitle);
        LinearLayout captions=new LinearLayout(this);
        captions.setOrientation(LinearLayout.VERTICAL);
        captions.setPadding(dp(20),dp(16),dp(20),0);
        captions.addView(brand,-1,-2);captions.addView(todayTitle,-1,-2);
        sky.addView(captions,-1,-2);
        brand.setTextSize(Folio.narrow(this)?12:14);
        todayTitle.setTextSize(Folio.narrow(this)?35:44);
        int[] logs = {R.id.piano_log, R.id.discipline_log, R.id.sleep_log, R.id.fitness_log};
        for (int i = 0; i < logs.length; i++) {
            int skill = i + 42;
            findViewById(logs[i]).setOnClickListener(v -> startActivity(new Intent(this,
                    SkillsActivity.class).putExtra("skill", skill).putExtra("log", true)));
        }
        findViewById(R.id.sync).setOnClickListener(v ->
                startActivity(new Intent(this, RecordsSyncActivity.class)));
        findViewById(R.id.history).setOnClickListener(v -> {
            LocalDate now = LocalDate.now();
            new android.app.DatePickerDialog(this, (picker, y, m, d) ->
                    startActivity(new Intent(this, PlanActivity.class).putExtra("day",
                            LocalDate.of(y, m + 1, d).toString())),
                    now.getYear(), now.getMonthValue() - 1, now.getDayOfMonth()).show();
        });
        SharedPreferences display = getSharedPreferences("viaduct", MODE_PRIVATE);
        Button motion = findViewById(R.id.motion);
        motion.setText(display.getBoolean("motion", true) ? "Motion   ·   On" : "Motion   ·   Off");
        motion.setOnClickListener(v -> {
            boolean enabled = !display.getBoolean("motion", true);
            display.edit().putBoolean("motion", enabled).apply();
            motion.setText(enabled ? "Motion   ·   On" : "Motion   ·   Off");
        });
        preferences = BlockingSettings.preferences(this);
        wallet = UnlockStore.get(this);
        access = new AccessStore(this, wallet);
        findViewById(R.id.accessibility_settings).setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        findViewById(R.id.setup_access).setOnClickListener(view -> chooseEssentials());
        findViewById(R.id.choose_app).setOnClickListener(view -> chooseRestrictions());
        findViewById(R.id.buy_allowance).setOnClickListener(view -> chooseSession());
        findViewById(R.id.end_session).setOnClickListener(view -> {
            if (BlockingService.isConnected()) {
                BlockingService.endSession();
            } else {
                access.end(LocalDate.now());
            }
            showStatus();
        });
        findViewById(R.id.open_plan).setOnClickListener(view -> startActivity(new Intent(this, PlanActivity.class)));
        findViewById(R.id.nav_records).setOnClickListener(view -> startActivity(new Intent(this, RecordsActivity.class)));
        findViewById(R.id.open_gym).setOnClickListener(view -> startActivity(new Intent(this, GymActivity.class)));
        findViewById(R.id.open_reminders).setOnClickListener(view -> startActivity(new Intent(this, ReminderActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!(this instanceof MoreActivity) && DriveSync.enabled(this)) DriveSync.schedule(this,false);
        BlockingService.configurationChanged();
        showStatus();
        findViewById(R.id.service_status).postDelayed(checkStatus, 1000);
    }

    @Override
    protected void onPause() {
        findViewById(R.id.service_status).removeCallbacks(checkStatus);
        super.onPause();
    }

    private AccessStore.State current() {
        BlockingService.configurationChanged();
        return access.state(LocalDate.now());
    }

    private void showStatus() {
        AccessStore.State state = access.state(LocalDate.now());
        boolean connected = BlockingService.isConnected();
        synced=DriveSync.changed;
        displayedConnection = connected;
        displayedDay = LocalDate.now();
        set(R.id.service_status, getString(!state.configured ? R.string.access_setup_status
                : connected ? R.string.access_running : R.string.service_disconnected));
        findViewById(R.id.setup_access).setVisibility(state.configured ? View.GONE : View.VISIBLE);
        findViewById(R.id.choose_app).setEnabled(state.configured);
        Set<String> restricted = access.restrictions(BlockingSettings.protectedPackages(this));
        Button targets = findViewById(R.id.blocking_targets);
        targets.setText(getString(R.string.dashboard_restricted_count, restricted.size()));
        targets.setEnabled(!restricted.isEmpty());
        targets.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle(R.string.dashboard_restricted_title)
                .setMessage(names(restricted))
                .setPositiveButton(android.R.string.ok, null)
                .show());
        boolean gymToday = new PlanStore(wallet).tasksFor(displayedDay.toString()).stream()
                .anyMatch(item -> GYM.matcher(item.task.category).find() || GYM.matcher(item.task.title).find());
        findViewById(R.id.open_gym).setVisibility(gymToday ? View.VISIBLE : View.GONE);
        findViewById(R.id.open_reminders).setVisibility(gymToday ? View.VISIBLE : View.GONE);
        set(R.id.allowance_remaining, getString(R.string.access_daily, time(state.clockBehind ? 0 : state.buffer)));
        String session = state.pkg == null ? getString(R.string.access_no_session)
                : getString(state.paidSession ? R.string.access_paid_session : R.string.access_buffer_session,
                        BlockingSettings.appLabel(this, state.pkg), time(state.remaining));
        set(R.id.access_session, state.clockBehind ? getString(R.string.access_clock_behind) : session);
        set(R.id.access_paid_saved, state.paidBalance == 0 ? "" : getString(R.string.access_paid_saved,
                BlockingSettings.appLabel(this, state.paidPackage), time(state.paidBalance)));
        findViewById(R.id.end_session).setEnabled(state.pkg != null);
        Button request = findViewById(R.id.buy_allowance);
        request.setText(state.buffer == 0 ? R.string.access_request_paid : R.string.access_request_buffer);
        UnlockStore.Snapshot balances = wallet.read();
        CharacterSheet.show(this, balances.xp);
        boolean more = this instanceof MoreActivity;
        findViewById(R.id.service_status).setVisibility(more || !connected || !state.configured ? View.VISIBLE : View.GONE);
        findViewById(R.id.end_session).setVisibility(state.pkg == null ? View.GONE : View.VISIBLE);
        findViewById(R.id.buy_allowance).setVisibility(state.pkg != null || !state.configured ? View.GONE : View.VISIBLE);
        findViewById(R.id.access_session).setVisibility(state.clockBehind || state.pkg != null ? View.VISIBLE : View.GONE);
        findViewById(R.id.access_paid_saved).setVisibility(state.paidBalance > 0 ? View.VISIBLE : View.GONE);
        if (!more) {
            set(R.id.brand, "PROMETHEUS      /      LV " + (1 + balances.xp / 500) + "   ·   " + balances.points + " pts");
            renderToday();
        }
        set(R.id.wallet_balances, getString(R.string.wallet_balances, balances.points, balances.xp));
        List<String> changes = new ArrayList<>();
        for (int delta : wallet.recentPointChanges()) {
            changes.add(delta > 0 ? getString(R.string.point_credit, delta)
                    : getString(R.string.access_point_purchase, -delta));
        }
        set(R.id.point_history, changes.isEmpty() ? getString(R.string.no_point_changes) : String.join("\n", changes));
        String last = preferences.getString(BlockingSettings.LAST_PACKAGE, null);
        set(R.id.last_result, last == null ? getString(R.string.no_attempts)
                : getString(preferences.getBoolean(BlockingSettings.LAST_SUCCESS, false)
                        ? R.string.interception_succeeded : R.string.interception_failed,
                        BlockingSettings.appLabel(this, last)));
    }

    private void renderToday() {
        LinearLayout focus = findViewById(R.id.focus_panel);
        LinearLayout queue = findViewById(R.id.task_list);
        focus.removeAllViews();
        queue.removeAllViews();
        PlanStore store = new PlanStore(wallet);
        List<PlanStore.ScheduledTask> tasks = store.tasksFor(displayedDay.toString());
        try (android.database.Cursor active=wallet.getReadableDatabase().rawQuery(
                "SELECT id,scheduled_date,title FROM plan_tasks WHERE started_at IS NOT NULL "
                +"AND submitted_at IS NULL AND scheduled_date<>?",new String[]{displayedDay.toString()})) {
            if(active.moveToFirst()){
                String id=active.getString(0), day=active.getString(1);
                action(focus,"Open unfinished session · "+day+"\n"+active.getString(2),
                        () -> startActivity(new Intent(this,PlanActivity.class).putExtra("day",day)
                                .putExtra("focus",id)),false);
            }
        }
        PlanStore.ScheduledTask first = null;
        int submitted = 0;
        for (PlanStore.ScheduledTask item : tasks) {
            if (item.submittedAt != null) submitted++;
            else if (first == null || item.startedAt != null) first = item;
        }
        PlanStore.ScheduledTask current = first;
        String day = displayedDay.format(java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", Locale.UK))
                .toUpperCase(Locale.UK);
        TextView caption = new TextView(this);
        caption.setTypeface(Typeface.MONOSPACE);
        caption.setTextColor(0xffffb77c);
        caption.setTextSize(13);
        caption.setText(day + (current == null ? "" : (current.startedAt == null ? "   /   UP NEXT" : current.paused() ? "   /   PAUSED" : "   /   ACTIVE")
                + "   ·   " + current.task.minutes + " MIN"));
        focus.addView(caption);
        TextView title = new TextView(this);
        title.setTypeface(Typeface.SERIF);
        title.setTextSize(28);
        title.setTextColor(0xfff3e6cb);
        title.setPadding(0, dp(6), 0, dp(12));
        title.setText(current != null ? current.task.title : tasks.isEmpty() ? "Plan your day" : "All tasks submitted");
        focus.addView(title);
        if (current != null) {
            action(focus, current.startedAt == null ? "Start task  →" : "Continue task  →", () -> {
                if (current.startedAt == null && !store.start(current.task.id, System.currentTimeMillis())) {
                    android.widget.Toast.makeText(this, R.string.cannot_start_task, android.widget.Toast.LENGTH_LONG).show();
                    startActivity(new Intent(this, PlanActivity.class));
                    return;
                }
                detail(current);
            }, true);
        }
        set(R.id.open_plan, tasks.isEmpty() ? "Daily plan   ›" : "Daily plan    " + submitted + "/" + tasks.size() + " submitted   ›");
        Folio.scale(queue,submitted,tasks.size());
        action(queue,"Week & deadlines  ›", () -> startActivity(new Intent(this,WeekActivity.class)
                .putExtra("day",displayedDay.toString())),false);
        action(tasks.isEmpty() ? focus : queue, "Plan with me  →", () -> startActivity(
                new Intent(this, AssistantActivity.class).putExtra("plan_mode", true)
                        .putExtra("plan_date", displayedDay.toString())), tasks.isEmpty());
        for (PlanStore.ScheduledTask item : tasks) {
            if (item != current) action(queue, item.task.title + "    ·    "
                    + (item.submittedAt == null ? item.task.minutes + " min" : "Submitted"),
                    () -> detail(item), false);
        }
    }

    private void detail(PlanStore.ScheduledTask item) {
        startActivity(new Intent(this, PlanActivity.class).putExtra("focus", item.task.id)
                .putExtra("day", displayedDay.toString()));
    }

    private int dp(int n) { return ViaductNav.dp(this, n); }

    private void action(LinearLayout parent, String name, Runnable run, boolean primary) {
        Button b = new Button(this, null, android.R.attr.borderlessButtonStyle);
        b.setText(name);
        b.setAllCaps(false);
        b.setTextColor(primary ? 0xff142522 : 0xfff3e6cb);
        b.setTextSize(16);
        b.setOnClickListener(v -> run.run());
        if (primary) {
            android.graphics.drawable.GradientDrawable pill = new android.graphics.drawable.GradientDrawable();
            pill.setColor(0xffefab70);
            pill.setCornerRadius(dp(28));
            b.setBackground(pill);
            b.setPadding(dp(20), dp(10), dp(20), dp(10));
        } else {
            View rule = new View(this);
            rule.setBackgroundColor(0xff395047);
            parent.addView(rule, -1, dp(1));
            b.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
            b.setPadding(0, dp(10), 0, dp(10));
        }
        b.setMinimumHeight(dp(50));
        parent.addView(b,-1,-2);
    }

    private void chooseEssentials() {
        Set<String> excluded = BlockingSettings.protectedPackages(this);
        Set<String> migrated = access.restrictions(excluded);
        Set<String> choices = launchable();
        choices.addAll(migrated);
        choices.removeAll(excluded);
        choices.remove(BlockingSettings.CHROME);
        pickMany(R.string.access_select_essentials, choices, essentials -> {
            Set<String> targets = new LinkedHashSet<>(migrated);
            targets.removeAll(essentials);
            new AlertDialog.Builder(this).setTitle(R.string.access_confirm_setup)
                    .setMessage(getString(R.string.access_confirm_setup_message, names(targets), names(essentials)))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.access_start_protection, (dialog, which) -> {
                        access.configure(essentials);
                        BlockingService.configurationChanged();
                        showStatus();
                    }).show();
        });
    }

    private void chooseRestrictions() {
        Set<String> protectedApps = BlockingSettings.protectedPackages(this);
        Set<String> choices = launchable();
        choices.removeAll(protectedApps);
        choices.removeAll(access.restrictions(protectedApps));
        choices.removeAll(access.essential());
        pickMany(R.string.access_select_restrictions, choices, selected -> {
            if (selected.isEmpty()) {
                return;
            }
            new AlertDialog.Builder(this).setTitle(R.string.access_confirm_add)
                    .setMessage(getString(R.string.access_confirm_add_message, names(selected)))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.access_confirm_add, (dialog, which) -> {
                        access.addRestrictions(selected);
                        BlockingService.configurationChanged();
                        showStatus();
                    }).show();
        });
    }

    private void chooseSession() {
        AccessStore.State state = current();
        if (!state.configured) {
            chooseEssentials();
            return;
        }
        if (state.clockBehind || state.pkg != null) {
            new AlertDialog.Builder(this)
                    .setMessage(state.clockBehind ? R.string.access_clock_behind : R.string.access_end_first)
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        if (!BlockingService.isConnected()) {
            showConnectionHelp();
            return;
        }
        Set<String> choices = access.restrictions(BlockingSettings.protectedPackages(this));
        choices.retainAll(launchable());
        if (state.buffer == 0 && state.paidBalance > 0) {
            choices.retainAll(java.util.Collections.singleton(state.paidPackage));
        }
        Map<String, String> apps = labels(choices);
        if (apps.isEmpty()) {
            new AlertDialog.Builder(this).setMessage(R.string.access_no_apps)
                    .setPositiveButton(android.R.string.ok, null).show();
            return;
        }
        List<String> packages = new ArrayList<>(apps.keySet());
        new AlertDialog.Builder(this).setTitle(R.string.access_choose_session_app)
                .setItems(apps.values().toArray(new String[0]), (dialog, which) -> {
                    String pkg = packages.get(which);
                    if (state.buffer > 0) {
                        offerDuration(pkg, state.buffer);
                    } else if (state.paidBalance > 0) {
                        start(pkg, 0, true);
                    } else {
                        new AlertDialog.Builder(this).setMessage(getString(R.string.access_confirm_purchase,
                                        AccessStore.PRICE, apps.get(pkg)))
                                .setNegativeButton(android.R.string.cancel, null)
                                .setPositiveButton(R.string.access_confirm_buy, (view, button) -> start(pkg, 0, true))
                                .show();
                    }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void showConnectionHelp() {
        new AlertDialog.Builder(this).setTitle(R.string.service_disconnected)
                .setMessage(R.string.access_connect_help)
                .setPositiveButton(R.string.accessibility_settings, (dialog, which) ->
                        startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void offerDuration(String pkg, long balance) {
        List<Long> values = new ArrayList<>();
        List<String> options = new ArrayList<>();
        for (long ms : new long[] {30_000, 60_000, 300_000, 900_000, 1_800_000}) {
            if (ms < balance) {
                values.add(ms);
                options.add(time(ms));
            }
        }
        values.add(balance);
        options.add(getString(R.string.access_use_remainder, time(balance)));
        new AlertDialog.Builder(this).setTitle(R.string.access_pick_duration)
                .setItems(options.toArray(new String[0]), (dialog, which) -> start(pkg, values.get(which), false))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void start(String pkg, long duration, boolean paid) {
        AccessStore.Result result = BlockingService.request(pkg, duration, paid);
        int text;
        switch (result) {
            case STARTED: text = R.string.access_session_started; break;
            case BUFFER_FIRST: text = R.string.access_buffer_first; break;
            case INSUFFICIENT_POINTS: text = R.string.purchase_insufficient_points; break;
            case ACTIVE_SESSION: text = R.string.access_end_first; break;
            case PAID_TIME_RESERVED: text = R.string.access_paid_reserved; break;
            case CLOCK_BEHIND: text = R.string.access_clock_behind; break;
            case SERVICE_UNAVAILABLE: showStatus(); showConnectionHelp(); return;
            default: text = R.string.access_request_changed;
        }
        set(R.id.purchase_status, getString(text));
        showStatus();
    }

    private void pickMany(int title, Set<String> choices, Consumer<Set<String>> confirm) {
        Map<String, String> apps = labels(choices);
        List<String> packages = new ArrayList<>(apps.keySet());
        Set<String> selected = new LinkedHashSet<>();
        new AlertDialog.Builder(this).setTitle(title)
                .setMultiChoiceItems(apps.values().toArray(new String[0]), null, (dialog, index, checked) -> {
                    if (checked) {
                        selected.add(packages.get(index));
                    } else {
                        selected.remove(packages.get(index));
                    }
                }).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.access_review_selection, (dialog, which) -> confirm.accept(selected)).show();
    }

    private Set<String> launchable() {
        Set<String> result = new LinkedHashSet<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo app : getPackageManager().queryIntentActivities(launcher, 0)) {
            result.add(app.activityInfo.packageName);
        }
        return result;
    }

    private Map<String, String> labels(Set<String> packages) {
        Map<String, String> values = new LinkedHashMap<>();
        List<String> sorted = new ArrayList<>(packages);
        Collator order = Collator.getInstance();
        sorted.sort((a, b) -> order.compare(BlockingSettings.appLabel(this, a), BlockingSettings.appLabel(this, b)));
        for (String pkg : sorted) {
            values.put(pkg, BlockingSettings.appLabel(this, pkg) + " (" + pkg + ")");
        }
        return values;
    }

    private String names(Set<String> packages) {
        return packages.isEmpty() ? getString(R.string.access_none) : String.join("\n", labels(packages).values());
    }

    private String time(long ms) {
        long seconds = (ms + 999) / 1000;
        return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60);
    }

    private void set(int id, String text) {
        TextView view = findViewById(id);
        view.setText(text);
    }
}
