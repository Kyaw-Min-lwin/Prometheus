package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.TreeSet;

final class HabitLog {
    private static final int PIANO = 42;
    private static final int DISCIPLINE = 43;
    private static final int SLEEP = 44;
    private static final String[] HABITS = {
            "Completed priority commitments", "Started work on time",
            "Respected distraction limits", "Kept training or rest plan", "Reflected honestly"
    };
    private static final int[] WEIGHTS = {25, 10, 10, 10, 5};

    private static SharedPreferences data(Context context) {
        return context.getSharedPreferences("personal_logs", Context.MODE_PRIVATE);
    }

    // An observed fortnight of low scores temporarily costs one rank.
    // Missing days and stale records cannot trigger a demotion.
    static int disciplineRank(Context context, int earnedRank) {
        SharedPreferences logs = data(context);
        LocalDate today = LocalDate.now();
        int count = 0;
        int total = 0;
        for (int offset = 0; offset < 14; offset++) {
            int score = logs.getInt("score." + today.minusDays(offset), -1);
            if (score >= 0) {
                count++;
                total += score;
            }
        }
        return count >= 10 && total < count * 50 ? Math.max(0, earnedRank - 1) : earnedRank;
    }

    private final Activity activity;
    private final LinearLayout form;
    private final LocalDate date = LocalDate.now();
    private final SharedPreferences logs;
    private final int skill;
    private final String key;
    private final EditText[] fields = new EditText[6];
    private final Spinner[] habits = new Spinner[HABITS.length];
    private CheckBox shift;

    static void open(Activity activity, int skill, Runnable refresh) {
        new HabitLog(activity, skill).show(refresh);
    }

    private HabitLog(Activity activity, int skill) {
        this.activity = activity;
        this.skill = skill;
        key = "habit." + skill + "." + date;
        logs = data(activity);
        form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        form.setPadding(inset, inset, inset, inset);
    }

    private void show(Runnable refresh) {
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(form);
        boolean logged = logs.contains(key);
        if (!logged) {
            label(date + " · One final entry per day. Self-reports earn up to 5 skill XP.");
            buildFields();
        } else {
            // Recover an interrupted credit using the same unique ledger key.
            credit();
            label("Today's entry is saved.");
        }
        Folio.section(form,"RECENT ENTRIES");
        TreeSet<String> history = new TreeSet<>(Collections.reverseOrder());
        history.addAll(logs.getAll().keySet());
        int shown = 0;
        String prefix = "habit." + skill + ".";
        for (String item : history) {
            if (item.startsWith(prefix)) {
                label(item.substring(prefix.length()) + "\n" + logs.getString(item, ""));
                if (++shown == 30) break;
            }
        }
        if (shown == 0) label("Your first entry will appear here.");
        AlertDialog.Builder builder = new AlertDialog.Builder(activity).setTitle(Atlas.NAMES[skill])
                .setView(scroll).setNegativeButton("Close", null);
        if (!logged) builder.setPositiveButton("Save entry", null);
        AlertDialog dialog = builder.show();
        if (!logged) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                try {
                    save();
                    dialog.dismiss();
                    refresh.run();
                } catch (IllegalArgumentException error) {
                    Toast.makeText(activity, error.getMessage(), Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    private void buildFields() {
        if (skill == PIANO) {
            input(0, "Practice minutes");
            input(1, "Piece and passage practised");
        } else if (skill == DISCIPLINE) {
            int sleep = logs.getInt("night." + date, -1);
            label(sleep < 0 ? "Log sleep first to include it in today's score. Missing sleep is excluded."
                    : "Sleep contributed " + sleep + "/40.");
            label("A rolling average below 50% across at least 10 entries in 14 days temporarily lowers rank by one.");
            for (int i = 0; i < habits.length; i++) {
                label(HABITS[i] + " · " + WEIGHTS[i]);
                habits[i] = new Spinner(activity);
                habits[i].setAdapter(new ArrayAdapter<>(activity, android.R.layout.simple_spinner_dropdown_item,
                        new String[]{"Not applicable", "Yes", "No"}));
                form.addView(habits[i]);
            }
        } else if (skill == SLEEP) {
            label("Night ending today · use 24-hour HH:mm. A 30-minute window counts as on time. Targets are remembered separately for late shifts.");
            shift = new CheckBox(activity);
            shift.setText("Late shift");
            form.addView(shift);
            input(0, "Planned bedtime");
            input(1, "Planned wake time");
            input(2, "Target sleep hours");
            input(3, "Actual bedtime");
            input(4, "Actual wake time");
            input(5, "Estimated hours asleep");
            restoreTargets(false);
            shift.setOnCheckedChangeListener((button, late) -> restoreTargets(late));
        } else {
            label("Fill in the measures you took. Body weight alone earns no XP.");
            input(0, "Body weight in kg");
            input(1, "Push-ups in one set");
            input(2, "Bench press kg");
            input(3, "Reps per set");
            input(4, "Sets");
            input(5, "Technique or effort notes");
        }
    }

    private void restoreTargets(boolean late) {
        for (int i = 0; i < 3; i++) {
            fields[i].setText(logs.getString("target." + late + "." + i, ""));
        }
    }

    private void save() {
        if (!date.equals(LocalDate.now()) || logs.contains(key)) {
            throw new IllegalArgumentException("Reopen the log to refresh today's entry.");
        }
        SharedPreferences.Editor editor = logs.edit();
        String entry;
        int xp;
        if (skill == PIANO) {
            int minutes = integer(0, 1440);
            if (value(1).isEmpty()) throw new IllegalArgumentException("Describe the passage.");
            entry = minutes + " minutes · " + value(1);
            xp = Math.min(5, minutes);
        } else if (skill == SLEEP) {
            double target = number(2, 24);
            double slept = number(5, 24);
            int bed = minute(3);
            int wake = minute(4);
            if (slept * 60 > (wake - bed + 1440) % 1440 + 1) {
                throw new IllegalArgumentException("Sleep exceeds time in bed.");
            }
            boolean enough = slept >= target;
            int score = (onTime(bed, minute(0)) ? 15 : 0) + (enough ? 15 : 0)
                    + (enough && onTime(wake, minute(1)) ? 10 : 0);
            for (int i = 0; i < 3; i++) {
                editor.putString("target." + shift.isChecked() + "." + i, value(i));
            }
            editor.putInt("night." + date, score).putFloat("hours."+date,(float)slept);
            entry = (shift.isChecked() ? "Late shift" : "Standard") + " · " + value(3) + "–" + value(4)
                    + " · " + slept + " h\nGoal " + value(0) + "–" + value(1) + " · " + target
                    + " h · " + score + "/40";
            xp = score / 8;
        } else if (skill == DISCIPLINE) {
            int night = logs.getInt("night." + date, -1);
            int total = Math.max(0, night);
            int possible = night < 0 ? 0 : 40;
            StringBuilder details = new StringBuilder();
            for (int i = 0; i < habits.length; i++) {
                int answer = habits[i].getSelectedItemPosition();
                if (answer == 0) continue;
                possible += WEIGHTS[i];
                if (answer == 1) total += WEIGHTS[i];
                details.append("\n").append(HABITS[i]).append(answer == 1 ? " ✓" : " ×");
            }
            if (details.length() == 0) throw new IllegalArgumentException("Rate at least one commitment.");
            int score = Math.round(total * 100f / possible);
            editor.putInt("score." + date, score);
            entry = score + "% · " + total + "/" + possible + details;
            xp = total / 20;
        } else {
            StringBuilder summary = new StringBuilder();
            if (!value(0).isEmpty()) summary.append("Weight ").append(number(0, 1000)).append(" kg\n");
            boolean push = !value(1).isEmpty();
            boolean bench = !value(2).isEmpty() || !value(3).isEmpty() || !value(4).isEmpty();
            if (push) summary.append("Push-ups ").append(integer(1, 10000)).append("\n");
            if (bench) summary.append("Bench ").append(number(2, 1000)).append(" kg · ")
                    .append(integer(4, 100)).append(" × ").append(integer(3, 1000)).append("\n");
            if (summary.length() == 0) throw new IllegalArgumentException("Enter a measurement.");
            entry = summary.append(value(5)).toString().trim();
            xp = push || bench ? 5 : 0;
        }
        editor.putString(key, entry + " · +" + xp + " XP").putInt("xp." + key, xp).apply();
        credit();
    }

    private void credit() {
        int amount = logs.getInt("xp." + key, 0);
        if (amount > 0) SkillStore.award(activity, skill, key, amount);
    }

    private static boolean onTime(int actual, int target) {
        int delta = (actual - target + 1440) % 1440;
        return delta <= 30 || delta >= 1410;
    }

    private int minute(int index) {
        try {
            return LocalTime.parse(value(index)).toSecondOfDay() / 60;
        } catch (java.time.DateTimeException error) {
            throw new IllegalArgumentException("Use HH:mm, for example 23:30.");
        }
    }

    private double number(int index, int max) {
        String raw = value(index).replace(',', '.');
        if (raw.matches("[0-9]{1,6}([.][0-9]{1,2})?")) {
            double parsed = Double.parseDouble(raw);
            if (parsed > 0 && parsed <= max) return parsed;
        }
        throw new IllegalArgumentException("Check " + fields[index].getHint());
    }

    private int integer(int index, int max) {
        double parsed = number(index, max);
        if (parsed != (int) parsed) throw new IllegalArgumentException("Use a whole number.");
        return (int) parsed;
    }

    private String value(int index) {
        return fields[index].getText().toString().trim();
    }

    private void input(int index, String hint) {
        EditText field = new EditText(activity);
        TextView caption=new TextView(activity);
        caption.setText(hint);caption.setTextColor(Folio.MINT);
        field.setId(android.view.View.generateViewId());caption.setLabelFor(field.getId());
        form.addView(caption);
        field.setHint(hint);
        field.setMinHeight(ViaductNav.dp(activity,48));
        field.setSingleLine();
        field.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(160)});
        fields[index] = field;
        form.addView(field);
    }

    private void label(String text) {
        TextView view = new TextView(activity);
        view.setText(text);
        Folio.copy(view);
        form.addView(view);
    }
}
