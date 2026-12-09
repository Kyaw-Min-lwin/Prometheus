package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Pair;
import android.widget.CheckBox;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class MainActivity extends Activity {
    private SharedPreferences preferences;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        preferences = BlockingSettings.preferences(this);

        CheckBox blocking = findViewById(R.id.blocking_enabled);
        blocking.setChecked(preferences.getBoolean(BlockingSettings.ENABLED, false));
        blocking.setOnCheckedChangeListener((button, checked) ->
                preferences.edit().putBoolean(BlockingSettings.ENABLED, checked).apply());
        findViewById(R.id.accessibility_settings).setOnClickListener(view ->
                startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        findViewById(R.id.choose_app).setOnClickListener(view -> chooseSecondApp());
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
