package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.DatabaseUtils;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.kyawminlwin.prometheus.RecordsStore.Project;
import com.kyawminlwin.prometheus.RecordsStore.VerifiedTask;

public final class ProjectsScreen extends Activity {
    private static final int PAPER = 0xfff3e6cb, MUTED = 0xffb5c4b6, COPPER = 0xfff3b87b;
    private static final int[] FIELD = {0xff24463f, 0xff483b32, 0xff273e47, 0xff323f3b, 0xff28403b};
    private static final int[] LIGHT = {COPPER, 0xfff1bd88, 0xffa8decc, 0xffe4cc91, COPPER};
    private static final int[] SKILL = {15, 23, 36, 21, -1};
    private static final String[] TAG = {"QUANTUM STATE", "SPEECH ENVELOPE", "OPTICAL PATH", "EXPLODED VIEW", "FIELD NOTES"};
    private static final String[][] STARTERS = {
        {"Quantum research", "Target-conditioned state preparation", "Compare the RL agent with a random policy on six held-out targets."},
        {"BABEL", "Live speech translation", "Time a short translation from the first spoken word to the first audible reply."},
        {"GHOST", "Optical cloaking", "Trace a beam through the prism and compare the exit angle with the incident angle."},
        {"AETHER", "Spatial engineering", "Map a pinch gesture to a single axis and test how precisely you can rotate a model."}
    };
    private RecordsStore records;
    private ProjectHistory history;
    private SharedPreferences prefs;
    private ScrollView scroll;
    private LinearLayout page;
    private long expanded = -1;
    private boolean archive;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("project_shelf", MODE_PRIVATE);
        records = new RecordsStore(UnlockStore.get(this));
        if (state != null) {
            expanded = state.getLong("expanded", -1);
            archive = state.getBoolean("archive");
        }
        seed();
        seedArchive();
        history = new ProjectHistory(this);
        scroll = new ScrollView(this);
        page = column();
        page.setPadding(dp(21), dp(22), dp(21), dp(32));
        scroll.setBackgroundColor(0xff142522);
        scroll.addView(page);
        setContentView(ViaductNav.wrap(this, scroll, 1));
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putLong("expanded", expanded);
        out.putBoolean("archive", archive);
        super.onSaveInstanceState(out);
    }

    @Override protected void onResume() {
        super.onResume();
        render();
    }

    private static int kind(String name) {
        String key = name.toLowerCase(Locale.ROOT).trim();
        if (key.contains("quantum") && (key.contains("research") || key.contains("state preparation")
                || key.contains("rl") || key.contains("reinforcement"))) return 0;
        for (int i = 1; i < STARTERS.length; i++) {
            if (key.matches("(?s)^(project\\s+)?" + STARTERS[i][0].toLowerCase(Locale.ROOT) + "\\b.*")) return i;
        }
        return 4;
    }

    private void seed() {
        if (prefs.getBoolean("initialised", false)) return;
        boolean[] present = new boolean[5];
        SharedPreferences.Editor edit = prefs.edit();
        for (Project p : records.projects()) {
            present[kind(p.title)] = true;
            if (p.title.equalsIgnoreCase("AutoSim")) edit.putBoolean("archive" + p.id, true);
        }
        for (int i = 0; i < STARTERS.length; i++) {
            String[] s = STARTERS[i];
            if (!present[i]) records.saveProject(new Project(0, s[0], s[1], "", "", s[2]));
        }
        edit.putBoolean("initialised", true).apply();
    }

    private void seedArchive() {
        if (prefs.getBoolean("registered_history", false)) return;
        String[][] prior = {{"AutoSim", "University AI agent competition"},
                {"ViT vs CNN on MNIST", "Image classification comparison and presentation"}};
        SharedPreferences.Editor edit = prefs.edit();
        for (String[] pair : prior) {
            boolean exists = false;
            for (Project p : records.projects()) {
                if (p.title.trim().equalsIgnoreCase(pair[0])) { exists = true; break; }
            }
            if (exists) continue;
            records.saveProject(new Project(0, pair[0], pair[1], "", "", ""));
            for (Project p : records.projects()) {
                if (p.title.equals(pair[0])) edit.putBoolean("archive" + p.id, true);
            }
        }
        edit.putBoolean("registered_history", true).apply();
    }

    private void render() {
        page.removeAllViews();
        List<Project> list = new ArrayList<>();
        for (Project p : records.projects()) {
            if (prefs.getBoolean("archive" + p.id, false) == archive) list.add(p);
        }
        list.sort((a, b) -> Integer.compare(kind(a.title), kind(b.title)));
        if (expanded < 0 && !list.isEmpty()) expanded = list.get(0).id;
        LinearLayout title = row(page);
        grow(label(title, archive ? "Archive" : "Projects", Folio.narrow(this)?29:36, PAPER, Typeface.SERIF));
        mono(title, list.size() + (archive ? " STORED" : " ACTIVE"), MUTED);
        LinearLayout tools = row(page);
        grow(action(tools, archive ? "‹  Active projects" : "Archive & honours  ›", () -> {
            archive = !archive;
            expanded = -1;
            render();
            scroll.scrollTo(0, 0);
        }));
        if (!archive) action(tools, "+ New", () -> edit(null));
        if (archive) {
            heading(page, "Honours");
            mono(page, "PERSONAL HISTORY  /  NO XP", MUTED);
            for (ProjectHistory.Entry e : history.entries()) {
                divider(page);
                action(page, e.caption() + "   ›", () -> honour(e, e.project));
                label(page, e.result, 16, PAPER, null).setPadding(0, 0, 0, dp(12));
            }
            action(page, "+ Add achievement", () -> honour(null, 0));
            heading(page, "Stored projects");
        }
        for (Project p : list) card(p);
        divider(page);
    }

    private void honour(ProjectHistory.Entry entry, long projectId) {
        LinearLayout box = inset();
        heading(box, entry == null ? "Add achievement" : "Edit achievement");
        EditText title = field(box, "Achievement", entry == null ? "" : entry.title, true);
        EditText result = field(box, "Result", entry == null ? "" : entry.result, false);
        EditText period = field(box, "When · optional", entry == null ? "" : entry.period, true);
        List<Project> all = records.projects();
        String[] choices = new String[all.size() + 1];
        choices[0] = "No linked project";
        int[] selected = {0};
        for (int i=0; i<all.size(); i++) {
            choices[i+1] = all.get(i).title;
            if (all.get(i).id == projectId) selected[0] = i+1;
        }
        mono(box, "Linked project", COPPER);
        TextView link = label(box, choices[selected[0]] + "   ▾", 16, PAPER, null);
        link.setMinimumHeight(dp(48));
        link.setGravity(Gravity.CENTER_VERTICAL);
        link.setFocusable(true);
        link.setOnClickListener(v -> new AlertDialog.Builder(this).setTitle("Linked project")
                .setSingleChoiceItems(choices, selected[0], (picker,index) -> {
                    selected[0] = index;
                    link.setText(choices[index] + "   ▾");
                    picker.dismiss();
                }).show());
        AlertDialog dialog = new AlertDialog.Builder(this).setView(viewport(box)).create();
        LinearLayout buttons = row(box);
        grow(action(buttons, "Save", () -> {
            if (value(title).isEmpty()) { title.setError("Name this achievement"); return; }
            if (value(result).isEmpty()) { result.setError("Add the outcome"); return; }
            long id = selected[0] == 0 ? 0 : all.get(selected[0]-1).id;
            history.save(entry == null ? 0 : entry.id, id, value(title), value(result), value(period));
            dialog.dismiss();
            render();
        }));
        action(buttons, "Cancel", dialog::dismiss);
        if (entry != null) {
            action(box, "Remove achievement", () -> new AlertDialog.Builder(this)
                    .setTitle("Remove " + entry.title + "?")
                    .setMessage("The project and verified work will stay in your records.")
                    .setNegativeButton("Cancel",null)
                    .setPositiveButton("Remove", (d,index) -> {
                        history.remove(entry.id);
                        dialog.dismiss();
                        render();
                    }).show());
        }
        dialog.show();
    }

    private void card(Project p) {
        int k = kind(p.title);
        boolean open = p.id == expanded;
        divider(page);
        LinearLayout head = row(page);
        head.setPadding(0, dp(12), 0, dp(12));
        head.setMinimumHeight(dp(72));
        if (!open) head.addView(new Plate(k, true), dp(Folio.narrow(this)?54:72), dp(60));
        LinearLayout captions = column();
        head.addView(captions);
        grow(captions);
        captions.setPadding(open ? 0 : dp(14), 0, dp(6), 0);
        label(captions, p.title, open ? 25 : 21, PAPER, open ? Typeface.SERIF : Typeface.create("sans-serif-condensed", Typeface.BOLD));
        if (!open) label(captions, p.summary, 14, MUTED, null).setMaxLines(2);
        label(head, open ? "⌃" : "⌄", 20, MUTED, null);
        head.setFocusable(true);
        head.setContentDescription(p.title + (open ? ", collapse" : ", expand"));
        head.setOnClickListener(v -> {
            expanded = open ? 0 : p.id;
            render();
            if (!open) page.post(() -> {
                View selected = page.findViewWithTag("selected");
                if (selected != null) scroll.smoothScrollTo(0, selected.getTop());
            });
        });
        if (!open) return;
        head.setTag("selected");
        LinearLayout body = column();
        page.addView(body);
        body.addView(new Plate(k, false));
        List<VerifiedTask> verified = records.verifiedTasks(false, p.id);
        LinearLayout stats = row(body);
        stats.setPadding(0, dp(14), 0, dp(8));
        grow(mono(stats, "NEXT STEP", LIGHT[k]));
        mono(stats, verified.size() + " credited", MUTED);
        if (!verified.isEmpty()) {
            VerifiedTask recent = verified.get(0);
            mono(body, "Latest credit  ·  " + recent.date + "  ·  " + recent.percent + "%", MUTED);
            LinearLayout track = row(body);
            track.setBackgroundColor(0xff354943);
            track.setWeightSum(100);
            View fill = new View(this);
            fill.setBackgroundColor(LIGHT[k]);
            track.addView(fill, new LinearLayout.LayoutParams(0, dp(3), recent.percent));
        }
        label(body, p.nextStep.isEmpty() ? "Set a next step in the workspace." : p.nextStep,
                16, PAPER, null).setPadding(0, dp(8), 0, dp(3));
        LinearLayout links = row(body);
        TextView workspaceButton=action(links,"Workspace ↗",()->workspace(p,verified));
        if(Folio.narrow(this))links.setOrientation(LinearLayout.VERTICAL);
        else grow(workspaceButton);
        action(links, "Skills", () -> startActivity(new Intent(this, SkillsActivity.class).putExtra("skill", SKILL[k]))).setTextColor(MUTED);
        action(links, "Chat", () -> discuss(p)).setTextColor(MUTED);
        if (ViaductNav.motion(this)) {
            body.setAlpha(.4f);
            body.setTranslationY(dp(8));
            body.animate().alpha(1f).translationY(0).setDuration(300).start();
        }
    }

    private void discuss(Project p) {
        startActivity(new Intent(this, AssistantActivity.class).putExtra("project_id", p.id)
                .putExtra("chat_draft", archive ? "Help me reflect on what I learned from " + p.title + "."
                        : "Help me plan a 25-minute experiment for " + p.title + ". " + p.nextStep));
    }

    private void workspace(Project p, List<VerifiedTask> verified) {
        LinearLayout box = inset();
        AlertDialog dialog = new AlertDialog.Builder(this).setView(viewport(box)).create();
        heading(box, p.title);
        label(box, p.summary, 16, PAPER, null);
        section(box, "Next step", p.nextStep);
        if (!archive && !p.nextStep.trim().isEmpty()) {
            boolean scheduled = scheduled(p);
            action(box, scheduled ? "View today's plan  ›" : "+ Add 25 min to today", () -> {
                if (scheduled || append(p)) {
                    dialog.dismiss();
                    startActivity(new Intent(this, PlanActivity.class));
                }
            });
        }
        section(box, "Field notes & decisions", p.decisions);
        section(box, "Blockers", p.blockers);
        action(box, "Edit project & notes", () -> { dialog.dismiss(); edit(p); });
        action(box, "Discuss project", () -> { dialog.dismiss(); discuss(p); });
        int skill = SKILL[kind(p.title)];
        if (skill >= 0) action(box, Atlas.NAMES[skill] + "  ›", () ->
                startActivity(new Intent(this, SkillsActivity.class).putExtra("skill", skill)));
        if (!verified.isEmpty()) {
            heading(box, "Verified work");
            for (VerifiedTask t : verified) {
                label(box, t.title, 16, PAPER, null);
                mono(box, t.date + "  ·  " + t.percent + "%", MUTED);
            }
        }
        for (ProjectHistory.Entry e : history.entries()) {
            if (e.project != p.id) continue;
            action(box, e.caption() + "   ›", () -> { dialog.dismiss(); honour(e, p.id); });
            label(box, e.result, 16, PAPER, null);
        }
        action(box, "+ Record achievement", () -> { dialog.dismiss(); honour(null, p.id); });
        action(box, archive ? "Restore to active projects" : "Move to archive", () -> {
            prefs.edit().putBoolean("archive" + p.id, !archive).apply();
            expanded = -1;
            dialog.dismiss();
            render();
        });
        action(box, "Close", dialog::dismiss);
        dialog.show();
    }

    private void edit(Project p) {
        LinearLayout box = inset();
        heading(box, p == null ? "New project" : "Edit project");
        EditText title = field(box, "Name", p == null ? "" : p.title, true);
        EditText summary = field(box, "Summary", p == null ? "" : p.summary, false);
        EditText step = field(box, "Next step", p == null ? "" : p.nextStep, false);
        EditText notes = field(box, "Field notes & decisions", p == null ? "" : p.decisions, false);
        EditText blockers = field(box, "Blockers", p == null ? "" : p.blockers, false);
        AlertDialog dialog = new AlertDialog.Builder(this).setView(viewport(box)).create();
        LinearLayout controls = row(box);
        grow(action(controls, "Save", () -> {
            if (value(title).isEmpty()) { title.setError("Enter a name"); return; }
            try {
                records.saveProject(new Project(p == null ? 0 : p.id, value(title), value(summary),
                        value(notes), value(blockers), value(step)));
            } catch (SQLiteConstraintException e) {
                title.setError("That name is already in use");
                return;
            }
            dialog.dismiss();
            for (Project item : records.projects()) if (item.title.equals(value(title))) expanded = item.id;
            render();
        }));
        action(controls, "Cancel", dialog::dismiss);
        dialog.show();
    }

    private boolean scheduled(Project p) {
        return DatabaseUtils.longForQuery(UnlockStore.get(this).getReadableDatabase(),
                "SELECT COUNT(*) FROM plan_tasks t JOIN record_links r ON r.task_id=t.id "
                        + "WHERE r.project_id=? AND t.scheduled_date=?",
                new String[]{String.valueOf(p.id), LocalDate.now().toString()}) > 0;
    }

    // Append and link together. Importing a new daily plan would conflict with existing tasks.
    private boolean append(Project p) {
        SQLiteDatabase db = UnlockStore.get(this).getWritableDatabase();
        String day = LocalDate.now().toString();
        String[] args = {day};
        db.beginTransaction();
        try {
            if (scheduled(p)) return true;
            db.execSQL("INSERT OR IGNORE INTO daily_plans(plan_date,available_minutes) VALUES(?,1440)", args);
            long available = DatabaseUtils.longForQuery(db, "SELECT available_minutes FROM daily_plans WHERE plan_date=?", args);
            long used = DatabaseUtils.longForQuery(db, "SELECT COALESCE(SUM(minutes),0) FROM plan_tasks WHERE scheduled_date=?", args);
            if (used + 25 > available || DatabaseUtils.longForQuery(db,
                    "SELECT COUNT(*) FROM plan_tasks WHERE scheduled_date=?", args) >= 50) {
                Toast.makeText(this, "Today's plan is full. Move a task first.", Toast.LENGTH_LONG).show();
                return false;
            }
            String id = UUID.randomUUID().toString();
            String title = p.title.length() <= 107 ? p.title + " · experiment" : p.title;
            db.execSQL("INSERT INTO plan_tasks(id,scheduled_date,position,title,description,category,minutes,"
                    + "max_points,max_xp,outcome,verification,allow_partial) "
                    + "SELECT ?,?,COALESCE(MAX(position),-1)+1,?,?,'Research',25,25,25,?,?,1 "
                    + "FROM plan_tasks WHERE scheduled_date=?", new Object[]{id, day, title, p.nextStep,
                    p.nextStep, "Describe the experiment, result and one observation or artifact.", day});
            if (!new WeekStore(db).fits(day)) {
                Toast.makeText(this,"Today's timetable is full.",Toast.LENGTH_LONG).show();
                return false;
            }
            records.link(id, 0, p.id);
            int skill = SKILL[kind(p.title)];
            if (skill >= 0 && !SkillStore.link(this, id, new int[]{skill})) throw new SQLiteException();
            db.setTransactionSuccessful();
            return true;
        } catch (SQLiteException e) {
            Toast.makeText(this, "Could not add this experiment. Try again.", Toast.LENGTH_LONG).show();
            return false;
        } finally {
            db.endTransaction();
        }
    }

    private String value(EditText edit) { return edit.getText().toString().trim(); }

    private EditText field(LinearLayout box, String name, String value, boolean shortText) {
        mono(box, name, COPPER);
        EditText e = new EditText(this);
        e.setSingleLine(shortText);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(shortText ? RecordsStore.TITLE_LIMIT : RecordsStore.NOTE_LIMIT)});
        e.setText(value);
        e.setTextColor(PAPER);
        e.setTextSize(16);
        box.addView(e);
        return e;
    }

    private void section(LinearLayout box, String name, String value) {
        if (!value.isEmpty()) {
            mono(box, name, COPPER).setPadding(0, dp(12), 0, dp(4));
            label(box, value, 16, PAPER, null);
        }
    }

    private int dp(int d) { return Math.round(d * getResources().getDisplayMetrics().density); }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private LinearLayout inset() {
        LinearLayout box = column();
        box.setPadding(dp(20), dp(14), dp(20), dp(14));
        return box;
    }

    private ScrollView viewport(LinearLayout box) {
        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(0xff20352f);
        scroller.addView(box);
        return scroller;
    }

    private LinearLayout row(LinearLayout parent) {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(line);
        return line;
    }

    private void divider(LinearLayout parent) {
        View rule = new View(this);
        rule.setBackgroundColor(0xff446057);
        parent.addView(rule, -1, dp(1));
    }

    private void grow(View v) { v.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1)); }

    private TextView label(LinearLayout box, String text, int size, int color, Typeface face) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(color);
        if (face != null) t.setTypeface(face);
        box.addView(t);
        return t;
    }

    private TextView mono(LinearLayout box, String text, int color) {
        return label(box, text, 12, color, Typeface.MONOSPACE);
    }

    private void heading(LinearLayout box, String text) {
        label(box, text, 25, PAPER, Typeface.SERIF).setPadding(0, dp(6), 0, dp(12));
    }

    private TextView action(LinearLayout box, String text, Runnable run) {
        TextView t = label(box, text, 15, COPPER, Typeface.DEFAULT_BOLD);
        t.setMinimumHeight(dp(48));
        t.setMinimumWidth(dp(48));
        t.setPadding(0, dp(5), dp(10), dp(5));
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setBackgroundResource(android.R.drawable.list_selector_background);
        t.setOnClickListener(v -> run.run());
        t.setFocusable(true);
        return t;
    }

    // Native paths use the original prototype's centred 340 × 160 drafting coordinates.
    private final class Plate extends View {
        private final int k;
        private final boolean mini;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path line = new Path();

        Plate(int kind, boolean thumb) {
            super(ProjectsScreen.this);
            k = kind;
            mini = thumb;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onMeasure(int width, int height) {
            int w = MeasureSpec.getSize(width);
            setMeasuredDimension(w, mini ? MeasureSpec.getSize(height) : Math.round(w * 160f / 340));
        }

        private void wave(Canvas c, float... points) {
            line.reset();
            line.moveTo(points[0], points[1]);
            for (int i = 2; i < points.length; i += 2) line.lineTo(points[i], points[i + 1]);
            c.drawPath(line, p);
        }

        @Override protected void onDraw(Canvas c) {
            c.save();
            c.translate(getWidth()/2f, getHeight()/2f);
            float scale = getWidth() / (mini ? 144f : 340f);
            c.scale(scale, scale);
            int x = mini ? 72 : 170, y = mini ? 60 : 80;
            line.reset();
            line.moveTo(-x, -y + 8);
            line.lineTo(-x + 8, -y);
            line.lineTo(x, -y);
            line.lineTo(x, y - 8);
            line.lineTo(x - 8, y);
            line.lineTo(-x, y);
            line.close();
            c.clipPath(line);
            c.drawColor(FIELD[k]);
            if (!mini) {
                p.setStrokeWidth(.75f);
                p.setColor(0x25d5e7d3);
                for (int i = -165; i <= 165; i += 15) c.drawLine(i,-80,i,80,p);
                for (int i = -75; i <= 75; i += 15) c.drawLine(-170,i,170,i,p);
                p.setColor(0xffece4cc);
                p.setTypeface(Typeface.MONOSPACE);
                p.setTextSize(9);
                p.setStyle(Paint.Style.FILL);
                c.drawText(TAG[k],-146,59,p);
                p.setAlpha(155);
                for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) {
                    c.drawLine(a*156,b*66,a*150,b*66,p);
                    c.drawLine(a*156,b*66,a*156,b*60,p);
                }
            }
            p.setStyle(Paint.Style.STROKE);
            p.setColor(0xffe3dfc6);
            p.setStrokeWidth(mini ? 2f : 1.25f);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
            switch (k) {
            case 0:
                c.drawCircle(0,0,49,p);
                c.drawOval(-49,-15,49,15,p);
                c.save();
                c.rotate(29);
                c.drawOval(-21,-49,21,49,p);
                c.restore();
                p.setPathEffect(new DashPathEffect(new float[]{3,3},0));
                line.reset();
                line.moveTo(0,-60);
                line.lineTo(0,60);
                line.moveTo(-59,0);
                line.lineTo(59,0);
                line.moveTo(-41,41);
                line.lineTo(41,-41);
                line.moveTo(31,-33);
                line.lineTo(31,8);
                line.lineTo(0,0);
                c.drawPath(line,p);
                p.setPathEffect(null);
                line.reset();
                line.moveTo(-3,-56);
                line.lineTo(0,-60);
                line.lineTo(3,-56);
                line.moveTo(55,-3);
                line.lineTo(59,0);
                line.lineTo(55,3);
                c.drawPath(line,p);
                line.reset();
                line.moveTo(-15,-1);
                line.quadTo(-14,-15,0,-19);
                line.moveTo(-4,-21);
                line.lineTo(0,-19);
                line.lineTo(-3,-16);
                c.drawPath(line,p);
                if (!mini) {
                    p.setAlpha(160);
                    line.reset();
                    line.moveTo(-136,-32);
                    line.lineTo(-103,-32);
                    line.lineTo(-66,-7);
                    line.moveTo(-136,32);
                    line.lineTo(-94,32);
                    line.lineTo(-60,9);
                    line.moveTo(55,-24);
                    line.lineTo(123,-24);
                    line.moveTo(55,24);
                    line.lineTo(123,24);
                    line.moveTo(81,-24);
                    line.lineTo(81,24);
                    line.moveTo(74,-24);
                    line.lineTo(88,-24);
                    line.moveTo(81,-31);
                    line.lineTo(81,-17);
                    line.moveTo(75,24);
                    line.lineTo(87,24);
                    line.moveTo(81,18);
                    line.lineTo(81,30);
                    c.drawPath(line,p);
                }
                p.setColor(LIGHT[k]);
                p.setStrokeWidth(2.8f);
                line.reset();
                line.moveTo(0,0);
                line.lineTo(31,-33);
                line.moveTo(22,-31);
                line.lineTo(31,-33);
                line.lineTo(29,-24);
                c.drawPath(line,p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(31,-33,3.8f,p);
                break;
            case 1:
                p.setPathEffect(new DashPathEffect(new float[]{1,3},0));
                c.drawCircle(0,0,47,p);
                p.setPathEffect(null);
                c.drawRoundRect(-16,-39,16,15,16,16,p);
                c.drawArc(-25,-25,25,25,0,180,false,p);
                c.drawLine(-25,-10,-25,0,p);
                c.drawLine(25,-10,25,0,p);
                c.drawLine(0,25,0,38,p);
                c.drawLine(-15,38,15,38,p);
                for (int grille = -20; grille <= -6; grille += 7) {
                    c.drawLine(-16,grille,-5,grille,p);
                    c.drawLine(16,grille,5,grille,p);
                }
                if (!mini) {
                    p.setAlpha(160);
                    wave(c, -140,0,-128,0,-124,10,-118,-14,-112,19,-106,-28,-101,29,-96,-9,-92,8,-88,0,-69,0);
                    wave(c, 70,0,84,0,88,14,93,-22,98,20,104,-15,109,10,113,0,140,0);
                }
                p.setColor(LIGHT[k]);
                p.setStrokeWidth(2.8f);
                wave(c, -69,0,-60,0,-56,13,-50,-19,-45,24,-40,-10,-33,0);
                wave(c, 33,0,40,0,45,-19,50,23,56,-26,61,9,65,0,70,0);
                break;
            case 2:
                line.reset();
                line.moveTo(-49,35);
                line.lineTo(0,-46);
                line.lineTo(49,35);
                line.close();
                line.moveTo(-37,29);
                line.lineTo(0,-32);
                line.lineTo(37,29);
                line.close();
                line.moveTo(-49,35);
                line.lineTo(49,35);
                line.moveTo(0,-46);
                line.lineTo(16,-51);
                line.lineTo(65,30);
                line.lineTo(49,35);
                line.moveTo(16,-51);
                line.lineTo(-33,30);
                line.lineTo(-49,35);
                line.moveTo(-33,30);
                line.lineTo(65,30);
                c.drawPath(line,p);
                p.setPathEffect(new DashPathEffect(new float[]{3,3},0));
                line.reset();
                line.moveTo(-60,-27);
                line.lineTo(6,13);
                line.moveTo(-7,15);
                line.lineTo(58,-25);
                c.drawPath(line,p);
                p.setPathEffect(null);
                if (!mini) {
                    p.setAlpha(160);
                    line.reset();
                    line.moveTo(-142,-40);
                    line.lineTo(-85,-20);
                    line.moveTo(84,11);
                    line.lineTo(141,25);
                    line.moveTo(84,24);
                    line.lineTo(141,51);
                    line.moveTo(84,36);
                    line.lineTo(121,61);
                    c.drawPath(line,p);
                }
                p.setColor(LIGHT[k]);
                p.setStrokeWidth(2.8f);
                line.reset();
                line.moveTo(-85,-20);
                line.lineTo(-28,0);
                line.lineTo(26,-3);
                line.lineTo(84,11);
                line.moveTo(26,-3);
                line.lineTo(84,24);
                line.moveTo(26,-3);
                line.lineTo(84,36);
                c.drawPath(line,p);
                break;
            case 3:
                line.reset();
                line.moveTo(-45,-26);
                line.lineTo(0,-49);
                line.lineTo(45,-26);
                line.lineTo(0,-3);
                line.close();
                line.moveTo(-45,-26);
                line.lineTo(-45,-19);
                line.lineTo(0,4);
                line.lineTo(45,-19);
                line.lineTo(45,-26);
                line.moveTo(0,-3);
                line.lineTo(0,4);
                line.moveTo(-45,1);
                line.lineTo(0,24);
                line.lineTo(45,1);
                line.lineTo(45,8);
                line.lineTo(0,31);
                line.lineTo(-45,8);
                line.close();
                line.moveTo(-45,28);
                line.lineTo(0,51);
                line.lineTo(45,28);
                line.lineTo(45,35);
                line.lineTo(0,58);
                line.lineTo(-45,35);
                line.close();
                c.drawPath(line,p);
                p.setPathEffect(new DashPathEffect(new float[]{3,3},0));
                line.reset();
                line.moveTo(-45,-19);
                line.lineTo(-45,28);
                line.moveTo(45,-19);
                line.lineTo(45,28);
                line.moveTo(0,-49);
                line.lineTo(0,58);
                line.moveTo(-45,28);
                line.lineTo(0,6);
                line.lineTo(45,28);
                c.drawPath(line,p);
                p.setPathEffect(null);
                if (!mini) {
                    p.setAlpha(160);
                    line.reset();
                    line.moveTo(-123,-42);
                    line.lineTo(-88,-42);
                    line.lineTo(-54,-25);
                    line.moveTo(-123,42);
                    line.lineTo(-88,42);
                    line.lineTo(-54,26);
                    line.moveTo(54,1);
                    line.lineTo(109,1);
                    line.moveTo(89,-25);
                    line.lineTo(89,28);
                    line.moveTo(85,-21);
                    line.lineTo(89,-25);
                    line.lineTo(93,-21);
                    line.moveTo(85,24);
                    line.lineTo(89,28);
                    line.lineTo(93,24);
                    c.drawPath(line,p);
                }
                p.setColor(LIGHT[k]);
                p.setStrokeWidth(2.8f);
                line.reset();
                line.moveTo(-45,1);
                line.lineTo(0,-22);
                line.lineTo(45,1);
                line.lineTo(0,24);
                line.close();
                line.moveTo(-18,1);
                line.lineTo(0,-8);
                line.lineTo(18,1);
                line.lineTo(0,10);
                line.close();
                c.drawPath(line,p);
                break;
            default:
                c.drawRect(-39,-45,39,45,p);
                c.drawLine(-28,-45,-28,45,p);
                p.setColor(COPPER);
                for (int y0 = -25; y0 < 26; y0 += 12) c.drawLine(-17,y0,26,y0,p);
            }
            c.restore();
        }
    }
}
