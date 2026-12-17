package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.util.Date;
import java.util.concurrent.TimeUnit;

public final class SkillsActivity extends Activity {
    private static final String[] AREAS = {"Software", "AI & research", "Engineering",
            "Maths", "Physics", "Personal"};
    private static final int[] START = {0, 13, 19, 24, 34, 42, 46};
    private static final String[] DIVISIONS = {"V", "IV", "III", "II", "I"};
    private static final int COPPER = 0xffffb77c;
    private static final int PAPER = 0xfff3e6cb;
    private static final int MUTED = 0xffb5c6be;
    private static final int DARK = 0xff101e1c;
    private int area;
    private int skill;
    private ScrollView scroll;
    private LinearLayout page;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        skill = getIntent().getIntExtra("skill", -1);
        if (skill >= Atlas.NAMES.length) {
            skill = -1;
        }
        area = state == null ? 0 : state.getInt("area");
        scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(16), dp(18), dp(36));
        scroll.addView(page);
        setContentView(scroll);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("area", area);
        state.putInt("offset", scroll.getScrollY());
        super.onSaveInstanceState(state);
    }

    @Override protected void onRestoreInstanceState(Bundle state) {
        super.onRestoreInstanceState(state);
        scroll.post(() -> scroll.scrollTo(0, state.getInt("offset")));
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        page.removeAllViews();
        if (skill < 0) {
            catalogue();
        } else {
            detail();
        }
    }

    private void catalogue() {
        text(page, "Skill atlas", 36, PAPER).setTypeface(Typeface.SERIF);
        HorizontalScrollView rail = new HorizontalScrollView(this);
        page.addView(rail);
        LinearLayout tabs = new LinearLayout(this);
        rail.addView(tabs);
        for (int i = 0; i < AREAS.length; i++) {
            int index = i;
            Button tab = action(tabs, AREAS[i], () -> {
                area = index;
                scroll.scrollTo(0, 0);
                refresh();
            });
            if (area == i) {
                highlight(tab);
                rail.post(() -> rail.scrollTo(tab.getLeft() - dp(20), 0));
            }
        }
        for (int i = START[area]; i < START[area + 1]; i++) {
            int destination = i;
            int rank = effectiveRank(i);
            int xp = SkillStore.xp(this, i);
            LinearLayout panel = card();
            panel.setOnClickListener(view -> open(destination));
            panel.setFocusable(true);
            panel.setForeground(getDrawable(android.R.drawable.list_selector_background));
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            panel.addView(row);
            TextView name = text(row, Atlas.NAMES[i], 19, PAPER);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
            text(row, badge(rank, xp), 18, COPPER).setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            if (rank < 8) {
                meter(panel, xp, false);
            }
            String note = reminder(i);
            if (!note.isEmpty()) {
                text(panel, note, 14, MUTED);
            }
        }
    }

    private int effectiveRank(int id) {
        int earned = SkillStore.rank(this, id);
        return id == 43 ? HabitLog.disciplineRank(this, earned) : earned;
    }

    private String badge(int rank, int xp) {
        if (rank == 8) {
            return Atlas.RANKS[rank];
        }
        return Atlas.RANKS[rank] + " · " + DIVISIONS[Math.min(4, xp / 20)];
    }

    private String reminder(int id) {
        long now = System.currentTimeMillis();
        long due = SkillStore.due(this, id);
        if (due > 0) {
            return now >= due ? "Retention check ready" :
                    "Retention check from " + DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(due));
        }
        long last = SkillStore.last(this, id);
        return last > 0 && now - last >= TimeUnit.DAYS.toMillis(21) ? "Ready for a refresher" : "";
    }

    private void open(int id) {
        startActivity(new Intent(this, SkillsActivity.class).putExtra("skill", id));
    }

    private void detail() {
        action(page, "‹  Back", this::finish);
        int rank = effectiveRank(skill);
        int earned = SkillStore.rank(this, skill);
        int xp = SkillStore.xp(this, skill);
        text(page, Atlas.NAMES[skill], 32, PAPER).setTypeface(Typeface.SERIF);
        LinearLayout panel = card();
        text(panel, badge(rank, xp), 32, COPPER).setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        if (rank < earned) {
            text(panel, "Earned " + Atlas.RANKS[earned] + " · rebuild consistency to recover", 15, MUTED);
        }
        if (earned < 8) {
            meter(panel, xp, true);
            text(panel, xp + " / 100 XP toward " + Atlas.RANKS[earned + 1], 15, MUTED);
            text(panel, Atlas.STEPS[skill][earned + 1], 18, PAPER);
        }
        String note = reminder(skill);
        if (!note.isEmpty()) {
            text(panel, note, 15, COPPER);
        }
        if (skill >= 42) {
            highlight(action(page, "Log progress & view history",
                    () -> HabitLog.open(this, skill, this::refresh)));
        }
        Button exam = action(page, xp >= 100 && earned < 8 ? "Rank assessment" : "Practice & recall",
                () -> SkillExam.open(this, skill, this::refresh));
        if (skill < 42) {
            highlight(exam);
        }
        if (Atlas.NEEDS[skill].length > 0) {
            text(page, "Foundations", 22, PAPER);
            for (int id : Atlas.NEEDS[skill]) {
                action(page, Atlas.NAMES[id] + "  ›", () -> open(id));
            }
        }
        text(page, "Progression", 24, PAPER).setTypeface(Typeface.SERIF);
        LinearLayout path = card();
        for (int i = 0; i < Atlas.RANKS.length; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            path.addView(row);
            TextView tag = text(row, Atlas.RANKS[i], 17, i <= rank ? COPPER : MUTED);
            tag.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
            tag.setMinWidth(dp(48));
            text(row, Atlas.STEPS[skill][i], 16, i == rank ? COPPER : PAPER);
        }
        text(page, "Final challenge", 22, COPPER);
        text(page, Atlas.CAPSTONES[skill], 17, PAPER);
    }

    private void meter(LinearLayout parent, int xp, boolean animate) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        parent.addView(bar, ViewGroup.LayoutParams.MATCH_PARENT, dp(14));
        bar.setMax(100);
        bar.setProgress(xp, animate);
    }

    private LinearLayout card() {
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16), dp(8), dp(16), dp(10));
        GradientDrawable enamel = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xff203d36, 0xff172c28});
        enamel.setCornerRadius(dp(12));
        enamel.setStroke(dp(1), 0xff435149);
        panel.setBackground(enamel);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(10), 0, dp(8));
        page.addView(panel, params);
        return panel;
    }

    private TextView text(LinearLayout parent, String label, int size, int colour) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextSize(size);
        view.setTextColor(colour);
        view.setPadding(0, dp(7), 0, dp(7));
        parent.addView(view);
        return view;
    }

    private Button action(LinearLayout parent, String title, Runnable run) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setText(title);
        button.setTextColor(PAPER);
        button.setMinHeight(dp(52));
        button.setOnClickListener(view -> run.run());
        parent.addView(button);
        return button;
    }

    private void highlight(Button button) {
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(COPPER));
        button.setTextColor(DARK);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
