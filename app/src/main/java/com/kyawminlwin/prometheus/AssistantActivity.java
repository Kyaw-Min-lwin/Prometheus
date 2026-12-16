package com.kyawminlwin.prometheus;

import android.app.Activity;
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
    private TextView conversation;
    private Button send;
    private Button draftPlan;
    private String date;
    private boolean planning;
    private Button clear;
    private SharedPreferences data;

    private PendingReply pending;

    private static final class PendingReply {
        AssistantActivity listener;
        boolean complete;
        String question;
        String chat;
        DailyPlan proposal;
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
        planning = getIntent().getBooleanExtra("plan_mode", false);
        date = getIntent().getStringExtra("plan_date");
        if (date == null) {
            date = LocalDate.now().toString();
        }
        data = getSharedPreferences("assistant", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int inset = Math.round(getResources().getDisplayMetrics().density * 20);
        column.setPadding(inset, inset, inset, inset);
        scroll.addView(column);
        setContentView(scroll);
        render();
        if (state != null) {
            message.setText(state.getString("draft", ""));
        }
        PendingReply retained = (PendingReply) getLastNonConfigurationInstance();
        if (retained != null) {
            attach(retained);
        }
    }

    private void attach(PendingReply request) {
        pending = request;
        request.listener = this;
        draftPlan.setEnabled(false);
        send.setEnabled(false);
        clear.setEnabled(false);
        send.setText("Waiting for reply…");
        request.deliver();
    }

    private void render() {
        column.removeAllViews();
        memories.clear();
        label(planning ? "Plan · " + date : "Prometheus").setTextSize(28);
        label(planning ? "Tell me your commitments, available time and priorities. Discuss changes, then draft your plan."
                : "Choose what to share. Review each message before sending.");
        button("Edit profile and memories").setOnClickListener(v -> {
            if (send.isEnabled()) {
                edit();
            }
        });
        String profile = data.getString("profile", "");
        if (!profile.isEmpty()) {
            choice("Profile · " + profile);
            memories.get(0).setChecked(planning);
        }
        for (String line : data.getString("notes", "").split("\n")) {
            if (!line.trim().isEmpty()) {
                choice(line.trim());
            }
        }
        choice("Today’s task titles and reported progress");
        conversation = label(data.getString("chat", ""));
        conversation.setTextIsSelectable(true);
        message = input("Ask Prometheus", 3000);
        column.addView(message);
        send = button("Preview message");
        send.setOnClickListener(v -> preview(false));
        draftPlan = button("Draft plan · " + date);
        draftPlan.setOnClickListener(v -> preview(true));
        clear = button("Clear conversation");
        clear.setOnClickListener(v -> {
            data.edit().remove("chat").apply();
            conversation.setText("");
        });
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
        String history = conversation.getText().toString();
        if (drafting && !new PlanStore(UnlockStore.get(this)).tasksFor(date).isEmpty()) {
            Toast.makeText(this, "This day already has tasks. Choose another date in Daily Plan.", Toast.LENGTH_LONG).show();
            return;
        }
        if (question.isEmpty() && (!drafting || history.trim().isEmpty())) {
            message.setError("Enter a message");
            return;
        }
        ReviewEngine engine = ReviewEngine.selected(this);
        ProviderKey key = new ProviderKey(this, engine);
        if (!key.configured()) {
            message.setError("Configure " + engine.label + " in the daily plan screen first.");
            return;
        }
        String model = engine.model(this);
        StringBuilder prompt = new StringBuilder("Selected context\n");
        for (CheckBox box : memories) {
            if (box.isChecked()) {
                prompt.append(box.getText()).append('\n');
            }
        }
        if (memories.get(memories.size() - 1).isChecked()) {
            PlanStore plans = new PlanStore(UnlockStore.get(this));
            for (PlanStore.ScheduledTask item : plans.tasksFor(LocalDate.now().toString())) {
                prompt.append(item.task.title).append(" · ").append(item.progress).append("%\n");
            }
        }
        if (drafting || planning) {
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
                            String reply = AssistantClient.ask(engine, model, key.read(), prompt.toString(), drafting);
                            if (drafting) {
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
        pending = request.proposal == null ? null : request;
        if (isFinishing() || isDestroyed()) {
            return;
        }
        draftPlan.setEnabled(true);
        send.setEnabled(true);
        clear.setEnabled(true);
        send.setText("Preview message");
        if (request.invalid) {
            Toast.makeText(this, "The draft did not fit the plan rules. Clarify your available minutes and try again.", Toast.LENGTH_LONG).show();
            return;
        }
        if (chat == null) {
            Toast.makeText(this, "Check connection, model and API key, then retry.", Toast.LENGTH_LONG).show();
            return;
        }
        String recent = chat.substring(Math.max(0, chat.length() - 16000));
        data.edit().putString("chat", recent).apply();
        conversation.setText(recent);
        if (message.getText().toString().trim().equals(question)) {
            message.setText("");
        }
        if (request.proposal != null) {
            confirmPlan(request.proposal);
        }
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

    private void choice(String text) {
        CheckBox box = new CheckBox(this);
        box.setText(text);
        memories.add(box);
        column.addView(box);
    }

    private TextView label(String text) {
        TextView view = new TextView(this);
        view.setText(text);
        column.addView(view);
        return view;
    }

    private Button button(String text) {
        Button button = new Button(this);
        button.setText(text);
        column.addView(button);
        return button;
    }

    private EditText input(String hint, int limit) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(limit)});
        return field;
    }
}
