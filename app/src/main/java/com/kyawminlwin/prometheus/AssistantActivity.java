package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputFilter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class AssistantActivity extends Activity {
    private final List<CheckBox> memories = new ArrayList<>();
    private LinearLayout column;
    private EditText message;
    private Button send;
    private Button draftPlan;
    private String date;
    private boolean planning;
    private long project;
    private int study;
    private String threadKey;
    private CheckBox projectContext, studyContext, scheduleContext, registryContext, learningContext;
    private boolean hasPlan() {
        return !new PlanStore(UnlockStore.get(this)).tasksFor(date).isEmpty();
    }
    private void planLabel() {
        draftPlan.setText(hasPlan() ? "Edit plan" : "Draft plan");
    }
    private Button clear;
    private SharedPreferences data;

    private PendingReply pending;

    private static final class PendingReply {
        AssistantActivity listener;
        boolean complete;
        String question;
        String chat;
        DailyPlan proposal;
        PlanActions changes;
        boolean invalid;

        void deliver() {
            if (complete && listener != null) {
                listener.finishReply(this);
                listener = null;
            }
        }
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return pending;
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("draft", message.getText().toString());
        out.putString("date", date);
        boolean[] selected = new boolean[memories.size()];
        for (int i = 0; i < selected.length; i++) selected[i] = memories.get(i).isChecked();
        out.putBooleanArray("selected", selected);
        super.onSaveInstanceState(out);
    }

    @Override protected void onDestroy() {
        if (pending != null && pending.listener == this) {
            pending.listener = null;
        }
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        project = getIntent().getLongExtra("project_id",0);
        study = getIntent().getIntExtra("study_id",-1);
        if (study>=Atlas.NAMES.length || project>0) study=-1;
        threadKey = Continuity.thread(project,study);
        planning = getIntent().getBooleanExtra("plan_mode", false);
        date = getIntent().getStringExtra("plan_date");
        if (date == null) {
            date = LocalDate.now().toString();
        }
        data = getSharedPreferences("assistant", MODE_PRIVATE);

        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        column = stack();
        column.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
            View header = column.getChildAt(0);
            if (header != null) header.setVisibility(b - t < dp(410) ? View.GONE : View.VISIBLE);
            if(column.getChildCount()==5)column.getChildAt(3).setVisibility(b-t<dp(340)?View.GONE:View.VISIBLE);
        });
        column.setBackgroundColor(INK);
        setContentView(ViaductNav.wrap(this, column, 3));
        if (state != null) date = state.getString("date", date);
        render();
        if (state != null) {
            message.setText(state.getString("draft", ""));
            boolean[] selection = state.getBooleanArray("selected");
            if (selection != null && selection.length == memories.size()) {
                for (int i = 0; i < selection.length; i++) memories.get(i).setChecked(selection[i]);
            }
        } else {
            String draft = getIntent().getStringExtra("draft");
            if (draft == null) draft = getIntent().getStringExtra("chat_draft");
            if (draft != null) message.setText(draft);
        }
        PendingReply retained = (PendingReply) getLastNonConfigurationInstance();
        if (retained != null) attach(retained);
    }

    private static final int INK = 0xff142522, ENAMEL = 0xff223d36, CREAM = 0xffffe8c7,
            COPPER = 0xffefa967, DIM = 0xffb8cec1, EDGE = 0xff537063;
    private ScrollView thread;
    private LinearLayout messages;
    private Button sources, day;
    private String history;
    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }

    private LinearLayout stack() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private LinearLayout row() {
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.CENTER_VERTICAL);
        return line;
    }

    private GradientDrawable surface(int background, int border, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(background);
        shape.setCornerRadius(dp(radius));
        if (border != 0) shape.setStroke(dp(1), border);
        return shape;
    }

    private TextView text(String value, int size, int color) {
        TextView label = new TextView(this);
        label.setText(value);
        label.setTextSize(size);
        label.setTextColor(color);
        return label;
    }

    private Button chip(String title, View.OnClickListener action) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setTextSize(14);
        button.setTextColor(CREAM);
        int inset=dp(Folio.narrow(this)?4:7);
        button.setPadding(inset,dp(6),inset,dp(6));
        button.setSingleLine(false);
        button.setMinHeight(dp(48));
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x44efa967), surface(INK, EDGE, 22), null));
        button.setOnClickListener(action);
        return button;
    }

    private void weighted(LinearLayout row, View view) {
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
        if(view instanceof Button)lp.setMargins(dp(2),0,dp(2),0);
        row.addView(view,lp);
    }

    @Override protected void onResume() {
        super.onResume();
        if (draftPlan!=null) planLabel();
    }

    private void render() {
        column.removeAllViews();
        memories.clear();
        LinearLayout header = row();
        header.setBackgroundColor(ENAMEL);
        header.setPadding(dp(18), dp(8), dp(12), dp(8));
        LinearLayout info = stack();
        TextView title = text(project>0 ? Continuity.project(this,project).split("\n")[0] :
                study>=0 ? Atlas.NAMES[study] : planning ? "Plan" : "Chat",
                project>0 || study>=0 ? 23 : 34, CREAM);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setTypeface(Typeface.SERIF);
        info.addView(title);
        TextView model = text(ReviewEngine.chat(this).label + " · Preview before sending", 12, DIM);
        info.addView(model);
        weighted(header, info);
        header.addView(new Telegraph(), dp(Folio.narrow(this)?72:96), dp(62));
        column.addView(header);


        LinearLayout controls = row();
        controls.setPadding(dp(8), dp(6), dp(8), dp(6));
        controls.setBaselineAligned(false);
        day = chip(dayLabel(), v -> pickDay());
        sources = chip("Context", v -> chooseSources());
        draftPlan = chip("Draft plan", v -> preview(true));
        draftPlan.setTextColor(COPPER);
        planLabel();
        weighted(controls, day);
        weighted(controls, sources);
        weighted(controls, draftPlan);
        column.addView(controls);

        String profile = data.getString("profile", "");
        if (!profile.isEmpty()) {
            choice("Profile · " + profile);
            memories.get(0).setChecked(planning);
        }
        for (String line : data.getString("notes", "").split("\n")) {
            if (!line.trim().isEmpty()) choice(line.trim());
        }
        if(project>0) { projectContext=choice("This project and recent verified work"); projectContext.setChecked(true); }
        if(study>=0) { studyContext=choice("This skill and study checkpoint"); studyContext.setChecked(true); }
        scheduleContext=choice("Week, timetable and deadlines");
        registryContext=choice("Project registry and honours");
        learningContext=choice("Recent study checkpoints and ranks");
        choice("Selected day’s task titles and reported progress");
        updateSources();

        thread = new ScrollView(this);
        messages = stack();
        messages.setPadding(dp(16), dp(8), dp(16), dp(12));
        thread.addView(messages);
        column.addView(thread, new LinearLayout.LayoutParams(-1, 0, 1));
        history = data.getString(threadKey, "");
        drawThread();

        HorizontalScrollView strip = new HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout actions = row();
        actions.setPadding(dp(12), dp(6), dp(12), dp(6));
        actions.addView(chip("What’s next?", v -> suggest("What should I focus on next?")));
        actions.addView(chip("Week", v -> { if(send.isEnabled()) startActivity(
                new android.content.Intent(this,WeekActivity.class).putExtra("day",date)); }));
        actions.addView(chip("Replan", v -> replan()));
        actions.addView(chip("My shift moved up", v -> suggest("My shift moved up. Help me prioritise the remaining tasks.")));
        actions.addView(chip("Edit profile", v -> { if (send.isEnabled()) edit(); }));
        clear = chip("Clear chat", v -> new AlertDialog.Builder(this)
                .setTitle("Clear this conversation?")
                .setMessage("Your plans, profile and memories will stay on this device.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Clear", (d, i) -> {
                    data.edit().remove(threadKey).apply();
                    history = "";
                    drawThread();
                }).show());
        actions.addView(clear);
        strip.addView(actions);
        column.addView(strip);

        LinearLayout composer = row();
        composer.setBackground(surface(0xff101c1a, EDGE, 10));
        composer.setPadding(dp(12), dp(4), dp(4), dp(4));
        message = input("Message Prometheus…", 3000);
        message.setTextColor(CREAM);
        message.setHintTextColor(DIM);
        message.setBackground(null);
        message.setMaxLines(3);
        message.setMinHeight(dp(48));
        message.setTextSize(16);
        weighted(composer, message);
        send = chip("➤", v -> preview(false));
        send.setContentDescription("Preview message");
        send.setTextSize(21);
        send.setTextColor(INK);
        send.setBackground(surface(COPPER, 0, 8));
        send.setPadding(0,0,0,0);composer.addView(send, dp(50), dp(50));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(dp(12), dp(2), dp(12), dp(10));
        column.addView(composer, params);
    }

    private String dayLabel() {
        LocalDate d = LocalDate.parse(date);
        return (d.equals(LocalDate.now()) ? "Today" : d.format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))) + " ▾";
    }

    private void pickDay() {
        LocalDate d = LocalDate.parse(date);
        new android.app.DatePickerDialog(this, (picker, y, m, n) -> {
            date = LocalDate.of(y, m + 1, n).toString();
            day.setText(dayLabel());
            planLabel();
            if (history.isEmpty()) drawThread();
        }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth()).show();
    }

    private void suggest(String draft) {
        String current = message.getText().toString().trim();
        message.setText(current.isEmpty() ? draft : current + "\n" + draft);
        message.setSelection(message.length());
        message.requestFocus();
    }

    private void replan() {
        if (!send.isEnabled()) return;
        PlanStore plans = new PlanStore(UnlockStore.get(this));
        List<PlanStore.ScheduledTask> movable = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (PlanStore.ScheduledTask t : plans.tasksFor(date)) {
            if (t.startedAt == null) {
                movable.add(t);
                names.add(t.task.title + " · " + t.task.minutes + " min");
            }
        }
        if (names.isEmpty()) {
            Toast.makeText(this, "Only unstarted tasks can move. Choose a different date or discuss a new plan.", Toast.LENGTH_LONG).show();
            return;
        }
        String next = LocalDate.parse(date).plusDays(1).toString();
        new AlertDialog.Builder(this).setTitle("Move a task to " + next)
                .setItems(names.toArray(new String[0]), (d, index) ->
                        new AlertDialog.Builder(this).setTitle("Review change")
                        .setMessage(names.get(index) + "\n" + date + " → " + next)
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Move task", (dialog, i) -> {
                            boolean moved = plans.move(movable.get(index).task.id, next);
                            planLabel();
                            Toast.makeText(this, moved ? "Moved to " + next : "Task unavailable", Toast.LENGTH_LONG).show();
                        }).show())
                .setNegativeButton("Cancel", null).show();
    }

    private void updateSources() {
        int n = 0;
        for (CheckBox item : memories) if (item.isChecked()) n++;
        sources.setText("Context · " + n);
    }

    private void chooseSources() {
        CharSequence[] labels = new CharSequence[memories.size()];
        boolean[] checked = new boolean[memories.size()];
        for (int i = 0; i < checked.length; i++) {
            labels[i] = memories.get(i).getText();
            checked[i] = memories.get(i).isChecked();
        }
        new AlertDialog.Builder(this).setTitle("Include with recent chat")
                .setMultiChoiceItems(labels, checked, (d, i, value) -> checked[i] = value)
                .setNegativeButton("Cancel", null)
                .setNeutralButton("Edit profile", (d, i) -> edit())
                .setPositiveButton("Apply", (d, i) -> {
                    for (int j = 0; j < checked.length; j++) memories.get(j).setChecked(checked[j]);
                }).show();
    }

    private void drawThread() {
        messages.removeAllViews();
        if (history.isEmpty()) {
            bubble(false, planning ? "What’s fixed on " + date + "? Tell me how much time you have and what matters most. Tap Draft plan when you’re ready."
                    : "What are we tackling? Choose Context to include your profile or today’s progress. You’ll see exactly what gets sent.");
        } else {
            java.util.regex.Matcher marker = java.util.regex.Pattern.compile("(?m)^(You|Prometheus)\\n").matcher(history);
            int start = 0;
            boolean user = false;
            while (marker.find()) {
                bubble(user, history.substring(start, marker.start()).trim());
                user = "You".equals(marker.group(1));
                start = marker.end();
            }
            bubble(user, history.substring(start).trim());
        }
        thread.post(() -> thread.fullScroll(View.FOCUS_DOWN));
    }

    private void bubble(boolean user, String value) {
        if (value.isEmpty()) return;
        LinearLayout card = stack();
        card.setPadding(dp(14), dp(12), dp(14), dp(14));
        card.setBackground(surface(user ? 0xff394037 : 0xff253b33, 0, 10));
        TextView speaker = text(user ? "YOU" : "▸  PROMETHEUS", 12, COPPER);
        speaker.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        card.addView(speaker);
        TextView body = text(value, 16, CREAM);
        body.setTextIsSelectable(true);
        body.setPadding(0, dp(6), 0, 0);
        body.setLineSpacing(0, 1.12f);
        card.addView(body);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(user ? dp(28) : 0, 0, user ? 0 : dp(15), dp(14));
        messages.addView(card, p);
    }

    private final class Telegraph extends View {
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        Telegraph() { super(AssistantActivity.this); }
        @Override protected void onDraw(Canvas c) {
            c.scale(getWidth() / 112f, getHeight() / 66f);
            pen.setColor(INK);
            c.drawRoundRect(3, 52, 111, 61, 3, 3, pen);
            pen.setColor(0xffaf7650);
            c.drawRect(6, 52, 108, 57, pen);
            c.drawRect(68, 36, 75, 52, pen);
            c.drawRect(91, 44, 97, 52, pen);
            pen.setColor(INK);
            c.drawCircle(32, 30, 25, pen);
            pen.setColor(COPPER);
            c.drawCircle(32, 30, 23, pen);
            pen.setColor(CREAM);
            c.drawCircle(32, 30, 20, pen);
            pen.setColor(INK);
            pen.setStrokeWidth(1.4f);
            for (int i = -5; i <= 5; i++) {
                c.save();
                c.rotate(i * 23, 32, 30);
                c.drawLine(32, 12, 32, 15, pen);
                c.restore();
            }
            c.drawCircle(32, 30, 2.5f, pen);
            c.drawLine(32, 30, 41, 19, pen);
            c.drawLine(26, 40, 38, 40, pen);
            pen.setColor(COPPER);
            pen.setStrokeWidth(3);
            c.drawLine(57, 41, 96, 32, pen);
            pen.setColor(INK);
            c.drawRoundRect(86, 25, 105, 32, 3, 3, pen);
            pen.setColor(COPPER);
            c.drawCircle(58, 13, 3.5f, pen);
        }
    }

    private void attach(PendingReply request) {
        pending = request;
        request.listener = this;
        draftPlan.setEnabled(false);
        send.setEnabled(false);
        clear.setEnabled(false);
        day.setEnabled(false);
        sources.setEnabled(false);
        send.setText("…");
        send.setContentDescription("Waiting for reply");
        request.deliver();
    }

    private void edit() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText profile = input("Profile and goals", 1500);
        EditText notes = input("One memory per line", 3000);
        profile.setText(data.getString("profile", ""));
        notes.setText(data.getString("notes", ""));
        form.addView(profile);
        form.addView(notes);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        new AlertDialog.Builder(this).setTitle("Private profile").setView(scroll)
                .setNegativeButton("Cancel", null).setPositiveButton("Save locally", (d, i) -> {
                    data.edit().putString("profile", profile.getText().toString().trim())
                            .putString("notes", notes.getText().toString().trim()).apply();
                    String draft = message.getText().toString();
                    render();
                    message.setText(draft);
                }).show();
    }

    private void preview(boolean drafting) {
        String question = message.getText().toString().trim();
        String history = this.history;
        boolean editing = drafting && hasPlan();
        if (question.isEmpty() && (!drafting || history.trim().isEmpty())) {
            message.setError("Enter a message");
            return;
        }
        ReviewEngine engine = ReviewEngine.chat(this);
        ProviderKey key = new ProviderKey(this, engine);
        if (!key.configured()) {
            message.setError("Configure " + engine.label + " in More → AI & models first.");
            return;
        }
        String model = engine.chatModel(this);
        StringBuilder prompt = new StringBuilder("Selected context\n");
        for (CheckBox box : memories) {
            if (box.isChecked()) {
                prompt.append(box.getText()).append('\n');
            }
        }
        if (memories.get(memories.size() - 1).isChecked()) {
            prompt.append(date).append('\n');
            PlanStore plans = new PlanStore(UnlockStore.get(this));
            for (PlanStore.ScheduledTask item : plans.tasksFor(date)) {
                prompt.append(item.task.title).append(" · ").append(item.progress).append("%\n");
            }
        }
        if(project>0 && projectContext.isChecked()) prompt.append(Continuity.project(this,project)).append('\n');
        if(study>=0 && studyContext.isChecked()) prompt.append(Continuity.summary(this,study)).append('\n');
        if(scheduleContext.isChecked()) prompt.append(WeekStore.summary(this,date)).append('\n');
        if(registryContext.isChecked()) prompt.append(ProjectHistory.summary(this)).append('\n');
        if(learningContext.isChecked()) prompt.append(Continuity.recent(this)).append('\n');
        if (editing) {
            prompt.append("Propose changes for ").append(date).append("\n")
                    .append(PlanActions.context(this,date)).append('\n');
        } else if (drafting || planning) {
            prompt.append(drafting ? "Draft a plan for " : "Discuss priorities for ").append(date).append('\n');
        }
        prompt.append("\nRecent conversation\n").append(history).append("\nCurrent message\n").append(question);
        new AlertDialog.Builder(this).setTitle(engine.label + " · " + model)
                .setMessage(prompt.toString()).setNegativeButton("Cancel", null)
                .setPositiveButton("Send", (d, i) -> {
                    PendingReply request = new PendingReply();
                    request.question = question;
                    attach(request);
                    new Thread(() -> {
                        try {
                            String reply = AssistantClient.ask(engine, model, key.read(), prompt.toString(), drafting, editing);
                            if (editing) {
                                try {
                                    request.changes = PlanActions.parse(reply,date);
                                    reply = "Proposed changes (awaiting confirmation)\n" + request.changes.describe();
                                } catch (Exception malformed) {
                                    request.invalid=true;
                                    return;
                                }
                            } else if (drafting) {
                                try {
                                    request.proposal = PlannerDraft.parse(reply, date);
                                    reply = PlannerDraft.describe(request.proposal);
                                } catch (org.json.JSONException malformed) {
                                    request.invalid = true;
                                    return;
                                }
                            }
                            String chat = history + "\nYou\n" + question + "\n\nPrometheus\n" + reply + "\n";
                            request.chat = chat;
                        } catch (Exception error) {
                            request.chat = null;
                        } finally {
                            runOnUiThread(() -> {
                                request.complete = true;
                                request.deliver();
                            });
                        }
                    }).start();
                }).show();
    }

    private void finishReply(PendingReply request) {
        String question = request.question;
        String chat = request.chat;
        pending = request.proposal == null && request.changes == null ? null : request;
        if (isFinishing() || isDestroyed()) {
            return;
        }
        draftPlan.setEnabled(true);
        send.setEnabled(true);
        clear.setEnabled(true);
        day.setEnabled(true);
        sources.setEnabled(true);
        send.setText("➤");
        send.setContentDescription("Preview message");
        if (request.invalid) {
            Toast.makeText(this, "The draft did not fit the plan rules. Clarify your available minutes and try again.", Toast.LENGTH_LONG).show();
            return;
        }
        if (chat == null) {
            Toast.makeText(this, "Check connection, model and API key, then retry.", Toast.LENGTH_LONG).show();
            return;
        }
        String recent = chat.substring(Math.max(0, chat.length() - 16000));
        data.edit().putString(threadKey, recent).apply();
        history = recent;
        drawThread();
        if (message.getText().toString().trim().equals(question)) {
            message.setText("");
        }
        if (request.changes != null) {
            confirmChanges(request.changes);
        } else if (request.proposal != null) {
            confirmPlan(request.proposal);
        }
    }

    private void decision(String result) {
        pending=null;
        String log=history+"\nPrometheus\n"+result+"\n";
        history=log.substring(Math.max(0,log.length()-16000));
        data.edit().putString(threadKey,history).apply();
        drawThread();
        planLabel();
    }

    private void confirmChanges(PlanActions changes) {
        new AlertDialog.Builder(this).setTitle("Review changes · "+date)
                .setMessage(changes.describe())
                .setOnCancelListener(d -> decision("No changes applied."))
                .setNegativeButton("Keep plan",(d,w)->decision("No changes applied."))
                .setPositiveButton("Apply changes",(d,w)->{
                    try { changes.apply(this); }
                    catch(RuntimeException stale) {
                        decision("Plan unchanged. Check available time and task status, then request a fresh proposal.");
                        return;
                    }
                    decision("Changes saved for "+date+".");
                }).show();
    }

    private void confirmPlan(DailyPlan plan) {
        new AlertDialog.Builder(this).setTitle("Review daily plan")
                .setMessage(PlannerDraft.describe(plan))
                .setOnCancelListener(dialog -> pending = null)
                .setNegativeButton("Discuss changes", (dialog, which) -> pending = null)
                .setPositiveButton("Save plan", (dialog, which) -> {
                    pending = null;
                    PlanStore plans = new PlanStore(UnlockStore.get(this));
                    try {
                        if (!plans.tasksFor(plan.date).isEmpty()) {
                            Toast.makeText(this, "This day already has tasks.", Toast.LENGTH_LONG).show();
                            return;
                        }
                        plans.importPlan(plan);
                    } catch (android.database.sqlite.SQLiteException failure) {
                        Toast.makeText(this, "Could not save this plan. Check for an existing date or storage issue.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    android.content.Intent result = new android.content.Intent().putExtra("plan_date", plan.date);
                    if (planning) {
                        setResult(RESULT_OK, result);
                    } else {
                        startActivity(result.setClass(this, PlanActivity.class));
                    }
                    finish();
                }).show();
    }

    private CheckBox choice(String text) {
        CheckBox box = new CheckBox(this);
        box.setText(text);
        memories.add(box);
        box.setOnCheckedChangeListener((v, checked) -> updateSources());
        return box;
    }

    private EditText input(String hint, int limit) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        return field;
    }
}
