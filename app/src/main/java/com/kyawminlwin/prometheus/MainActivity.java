package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Pair;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity {
    private SharedPreferences preferences;
    private UnlockStore store;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        preferences = BlockingSettings.preferences(this);
        store = UnlockStore.get(this);

        CheckBox blocking = findViewById(R.id.blocking_enabled);
        blocking.setChecked(preferences.getBoolean(BlockingSettings.ENABLED, false));
        blocking.setOnCheckedChangeListener((button, checked) -> {
            preferences.edit().putBoolean(BlockingSettings.ENABLED, checked).apply();
            showStatus();
        });
        findViewById(R.id.accessibility_settings).setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        findViewById(R.id.choose_app).setOnClickListener(view -> chooseSecondApp());
        findViewById(R.id.open_plan).setOnClickListener(view ->
                startActivity(new Intent(this, PlanActivity.class)));
        findViewById(R.id.open_records).setOnClickListener(view ->
                startActivity(new Intent(this, RecordsActivity.class)));
        findViewById(R.id.open_gym).setOnClickListener(view ->
                startActivity(new Intent(this, GymActivity.class)));
        findViewById(R.id.open_reminders).setOnClickListener(view ->
                startActivity(new Intent(this, ReminderActivity.class)));
        findViewById(R.id.buy_allowance).setOnClickListener(view -> {
            UnlockStore.Purchase purchase = BlockingService.buyChromeAllowance();
            int message;
            switch (purchase) {
                case BOUGHT:
                    message = R.string.purchase_succeeded;
                    break;
                case ALREADY_UNLOCKED:
                    message = R.string.purchase_already_unlocked;
                    break;
                case INSUFFICIENT_POINTS:
                    message = R.string.purchase_insufficient_points;
                    break;
                default:
                    message = R.string.purchase_blocking_unavailable;
                    break;
            }
            showPurchaseMessage(message);
            showStatus();
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        showStatus();
        findViewById(R.id.service_status).postDelayed(this::showStatus, 500);
    }

    private void showStatus() {
        TextView service = findViewById(R.id.service_status);
        service.setText(BlockingService.isConnected()
                ? R.string.service_connected : R.string.service_disconnected);

        TextView targets = findViewById(R.id.blocking_targets);
        String second = preferences.getString(BlockingSettings.SECOND_APP, null);
        targets.setText(second == null ? getString(R.string.chrome_target)
                : getString(R.string.two_targets, BlockingSettings.appLabel(this, second)));

        UnlockStore.Snapshot wallet = store.read();
        long seconds = (wallet.chromeMs + 999) / 1000;
        TextView allowance = findViewById(R.id.allowance_remaining);
        allowance.setText(getString(R.string.chrome_allowance_remaining, seconds / 60, seconds % 60));
        Button buy = findViewById(R.id.buy_allowance);
        buy.setText(getString(R.string.buy_chrome_allowance, UnlockStore.CHROME_PRICE));
        buy.setEnabled(BlockingService.isConnected() && wallet.chromeMs == 0
                && preferences.getBoolean(BlockingSettings.ENABLED, false));
        TextView balances = findViewById(R.id.wallet_balances);
        balances.setText(getString(R.string.wallet_balances, wallet.points, wallet.xp));
        TextView history = findViewById(R.id.point_history);
        List<String> changes = new ArrayList<>();
        for (int delta : store.recentPointChanges()) {
            changes.add(delta > 0 ? getString(R.string.point_credit, delta)
                    : getString(R.string.point_purchase, -delta));
        }
        history.setText(changes.isEmpty() ? getString(R.string.no_point_changes)
                : String.join("\n", changes));

        TextView result = findViewById(R.id.last_result);
        String lastPackage = preferences.getString(BlockingSettings.LAST_PACKAGE, null);
        if (lastPackage == null) {
            result.setText(R.string.no_attempts);
            return;
        }
        int message = preferences.getBoolean(BlockingSettings.LAST_SUCCESS, false)
                ? R.string.interception_succeeded : R.string.interception_failed;
        result.setText(getString(message, BlockingSettings.appLabel(this, lastPackage)));
    }

    private void showPurchaseMessage(int message) {
        TextView status = findViewById(R.id.purchase_status);
        status.setText(message);
    }

    private void chooseSecondApp() {
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Set<String> excluded = BlockingSettings.protectedPackages(this);
        excluded.add(BlockingSettings.CHROME);
        Set<String> seen = new HashSet<>();
        List<Pair<String, String>> apps = new ArrayList<>();
        for (ResolveInfo candidate : getPackageManager().queryIntentActivities(launcher, 0)) {
            String packageName = candidate.activityInfo.packageName;
            if (!excluded.contains(packageName) && seen.add(packageName)) {
                apps.add(Pair.create(packageName, BlockingSettings.appLabel(this, packageName)));
            }
        }
        Collator collator = Collator.getInstance();
        apps.sort((left, right) -> collator.compare(left.second, right.second));

        String selected = preferences.getString(BlockingSettings.SECOND_APP, null);
        String[] options = new String[apps.size() + 1];
        options[0] = getString(R.string.chrome_only);
        int current = 0;
        for (int index = 0; index < apps.size(); index++) {
            Pair<String, String> app = apps.get(index);
            options[index + 1] = app.second;
            if (app.first.equals(selected)) {
                current = index + 1;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.choose_app)
                .setSingleChoiceItems(options, current, (dialog, which) -> {
                    SharedPreferences.Editor editor = preferences.edit();
                    if (which == 0) {
                        editor.remove(BlockingSettings.SECOND_APP);
                    } else {
                        editor.putString(BlockingSettings.SECOND_APP,
                                apps.get(which - 1).first);
                    }
                    editor.apply();
                    dialog.dismiss();
                    showStatus();
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
