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
import android.widget.EditText;
import android.text.Editable;
import android.text.TextWatcher;
import java.util.Locale;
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
    private int inspected = -1;
    private String query = "";
    private boolean browsing;
    private LinearLayout results;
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
        if (state != null) {
            inspected = state.getInt("inspected", -1);
            query = state.getString("query", "");
            browsing = state.getBoolean("browsing");
        }
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xff142522);
        scroll.setFitsSystemWindows(true);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(18), dp(16), dp(18), dp(36));
        scroll.addView(page);
        setContentView(skill < 0 ? ViaductNav.wrap(this, scroll, 2) : scroll);
        if (state == null && skill >= 42 && getIntent().getBooleanExtra("log", false)) {
            HabitLog.open(this, skill, this::refresh);
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putInt("area", area);
        state.putInt("inspected", inspected);
        state.putBoolean("browsing", browsing);
        state.putString("query", query);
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

    private Recall.Snapshot snapshot;
    private void refresh() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        snapshot=new Recall.Snapshot(this);
        page.removeAllViews();
        if (skill < 0) {
            catalogue();
        } else {
            detail();
        }
    }

    private void catalogue() {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        page.addView(top);
        TextView title = text(top, browsing ? "All skills" : "Skills", 34, PAPER);
        title.setTypeface(Typeface.SERIF);
        title.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
        if(Folio.narrow(this)){
            top.setOrientation(LinearLayout.VERTICAL);
            title.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));
        }
        action(top, browsing ? "Skill map" : "All skills  ›", () -> {
            browsing = !browsing;
            scroll.scrollTo(0, 0);
            refresh();
        });
        if (!browsing) {
            HorizontalScrollView shortcuts = new HorizontalScrollView(this);
            LinearLayout pinned = new LinearLayout(this);
            shortcuts.addView(pinned);
            page.addView(shortcuts);
            for (int id : new int[]{27, 0, 42, 43, 44, 45}) {
                action(pinned, Atlas.NAMES[id] + " · " + Atlas.RANKS[effectiveRank(id)], () -> open(id));
            }
            text(page, "RESEARCH  /  CONNECTED SKILLS", 13, COPPER).setTypeface(Typeface.MONOSPACE);
            page.addView(SkillRoute.research(this, id -> {
                if (id >= 0) open(id);
                else startActivity(new Intent(this, ProjectsScreen.class));
            }));
            text(page, "Tap a skill to explore its ranks. Follow the research path into Projects.", 15, MUTED);
            text(page, "Review queue", 22, PAPER).setTypeface(Typeface.SERIF);
            int ready = 0;
            long now = System.currentTimeMillis();
            for (int i = 0; i < Atlas.NAMES.length; i++) {
                int id = i;
                if (snapshot.ready(id,now)) {
                    action(page, Atlas.NAMES[id] + "  ·  " + reminder(id), () -> open(id));
                    ready++;
                }
            }
            if (ready == 0) text(page, "No refreshers due today.", 15, MUTED);
            return;
        }
        EditText search = new EditText(this);
        search.setHint("Search all " + Atlas.NAMES.length + " skills");
        search.setHintTextColor(MUTED);
        search.setTextColor(PAPER);
        search.setSingleLine();
        search.setText(query);
        search.setSelection(query.length());
        page.addView(search);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {}
            public void afterTextChanged(Editable s) {
                query = s.toString();
                showResults();
            }
        });
        HorizontalScrollView rail = new HorizontalScrollView(this);
        page.addView(rail);
        LinearLayout tabs = new LinearLayout(this);
        rail.addView(tabs);
        for (int i = 0; i < AREAS.length; i++) {
            int index = i;
            Button tab = action(tabs, AREAS[i], () -> {
                area = index;
                query = "";
                scroll.scrollTo(0, 0);
                refresh();
            });
            if (area == i) {
                highlight(tab);
                rail.post(() -> rail.scrollTo(tab.getLeft() - dp(20), 0));
            }
        }
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        page.addView(results);
        showResults();
    }

    @Override public void onBackPressed() {
        if (skill < 0 && browsing) {
            browsing = false;
            scroll.scrollTo(0, 0);
            refresh();
        } else super.onBackPressed();
    }

    private void showResults() {
        results.removeAllViews();
        String term = query.toLowerCase(Locale.ROOT).trim();
        int start = term.isEmpty() ? START[area] : 0;
        int end = term.isEmpty() ? START[area + 1] : Atlas.NAMES.length;
        for (int i = start; i < end; i++) {
            if (!Atlas.NAMES[i].toLowerCase(Locale.ROOT).contains(term)) continue;
            int destination = i;
            int rank = effectiveRank(i);
            int xp = snapshot.xp[i];
            LinearLayout panel = card(results);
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
                text(panel, xp + " / 100 XP", 14, MUTED);
            }
            String note = reminder(i);
            if (!note.isEmpty()) {
                text(panel, note, 14, MUTED);
            }
        }
        if (results.getChildCount() == 0) text(results, "No matching skills. Try a shorter name.", 16, MUTED);
    }

    private int effectiveRank(int id) {
        int earned = snapshot.grade[id];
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
        long due = snapshot.due[id];
        if (snapshot.review[id]>0 && snapshot.review[id]<=now && (due==0||due>now)) return "Recall due";
        if (due > 0) {
            return now >= due ? "Retention check ready" :
                    "Retention check from " + DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(due));
        }
        long last = snapshot.review[id];
        return last>0 ? "Recall · "+DateFormat.getDateInstance().format(new Date(last)) : "";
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
        LinearLayout panel = card(page);
        panel.addView(new RankSeal(this,rank));
        text(panel, badge(rank, xp), 32, COPPER).setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        if (rank < earned) {
            text(panel, "Earned " + Atlas.RANKS[earned] + " · rebuild consistency to recover", 15, MUTED);
        }
        if (earned < 8) {
            LinearLayout divisions = new LinearLayout(this);
            divisions.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            panel.addView(divisions);
            for (int i=0; i<5; i++) {
                LinearLayout part = new LinearLayout(this);
                part.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0,-2,1);
                cell.setMargins(dp(2),0,dp(2),0);
                divisions.addView(part, cell);
                text(part, DIVISIONS[i], 13, xp >= i*20 ? COPPER : MUTED).setGravity(Gravity.CENTER);
                meter(part, Math.max(0,Math.min(100,(xp-i*20)*5)),true);
            }
            text(panel, xp + " / 100 XP toward " + Atlas.RANKS[earned + 1], 15, MUTED);
            int level = Math.min(5, xp / 20 + 1);
            text(panel, "Level " + level + " of 5  ·  " + (xp >= 100 ? "XP complete" :
                    (level * 20 - xp) + (level == 5 ? " XP to assessment" : " XP to next level")), 15, PAPER);
        } else {
            text(panel, "Highest rank reached  ·  Keep it sharp with recall", 15, MUTED);
        }
        String note = reminder(skill);
        if (!note.isEmpty()) {
            text(panel, note, 15, COPPER);
        }
        if (inspected < 0) inspected = Math.min(8, earned + 1);
        TextView status = new TextView(this);
        TextView objective = new TextView(this);
        page.addView(SkillRoute.ranks(this, skill, earned, inspected,
                index -> inspect(index, earned, status, objective)));
        status.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        status.setTextSize(14);
        status.setTextColor(COPPER);
        status.setPadding(0, dp(14), 0, dp(5));
        LinearLayout ticket = card(page);
        ticket.addView(status);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        objective.setTextSize(18);
        objective.setTextColor(PAPER);
        objective.setPadding(0, 0, 0, dp(12));
        ticket.addView(objective);
        inspect(inspected, earned, status, objective);
        if (skill >= 42) {
            highlight(action(page, "Log progress & view history",
                    () -> HabitLog.open(this, skill, this::refresh)));
        }
        long due = SkillStore.due(this, skill);
        boolean ready = xp >= 100 && earned < 8 && due <= System.currentTimeMillis();
        Button exam = action(page, ready ? (due > 0 ? "Retention check" : "Rank assessment") : "Practice & recall",
                () -> SkillExam.open(this, skill, this::refresh));
        if (skill < 42) {
            highlight(exam);
        }
        if (skill < 42) {
            text(page, "Study checkpoint", 22, PAPER).setTypeface(Typeface.SERIF);
            text(page, Continuity.summary(this,skill), 15, MUTED);
            action(page, "Edit checkpoint", () -> Continuity.edit(this,skill,this::refresh));
            action(page, "Continue in Chat  ›", () -> startActivity(new Intent(this,AssistantActivity.class)
                    .putExtra("study_id",skill).putExtra("draft","Help me resume "+Atlas.NAMES[skill]+
                            ". Ask one short recall question before the next step.")));
        }
        text(page,"Skill map",22,PAPER);
        text(page,"Foundations above · branches below. Swipe across or tap a skill.",15,MUTED);
        HorizontalScrollView graph=new HorizontalScrollView(this);
        graph.setFillViewport(true);
        graph.addView(SkillRoute.branches(this,skill,snapshot.grade,id->{
            if(id==skill)scroll.smoothScrollTo(0,0);else open(id);
        }));
        page.addView(graph);
        graph.post(()->graph.scrollTo(Math.max(0,(graph.getChildAt(0).getWidth()-graph.getWidth())/2),0));
        text(page, "Final challenge", 22, COPPER);
        text(page, Atlas.CAPSTONES[skill], 17, PAPER);
    }

    private void inspect(int index, int earned, TextView status, TextView objective) {
        inspected = index;
        String label = index == earned ? "EARNED RANK" : index < earned ? "REACHED" :
                index == earned + 1 ? "NEXT CHALLENGE" : "PREVIEW";
        status.setText(Atlas.RANKS[index] + "  /  " + label);
        objective.setText(Atlas.STEPS[skill][index]);
        if (objective.isLaidOut()) {
            if (ViaductNav.motion(this)) {
                objective.setAlpha(.55f);
                objective.animate().alpha(1).setDuration(180).start();
            }
            objective.post(() -> objective.requestRectangleOnScreen(
                    new android.graphics.Rect(0,0,objective.getWidth(),objective.getHeight()), false));
        }
    }

    private void meter(LinearLayout parent, int xp, boolean animate) {
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        parent.addView(bar, ViewGroup.LayoutParams.MATCH_PARENT, dp(14));
        bar.setMax(100);
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(COPPER));
        bar.setProgress(xp, animate && ViaductNav.motion(this));
    }

    private LinearLayout card(LinearLayout parent) {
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
        parent.addView(panel, params);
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
        button.setSingleLine(false);
        button.setText(title);
        button.setTextColor(PAPER);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff26453e));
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
