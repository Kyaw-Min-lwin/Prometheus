package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.graphics.Color;
import android.net.Uri;
import android.view.View;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.security.GeneralSecurityException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.Date;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

public final class PlanActivity extends Activity {
    private static final int PICK_PLAN = 1;
    private static final int DISCUSS_PLAN = 2;
    private static final String SELECTED_DATE = "selected_date";
    private PlanStore store;
    private ReviewStore reviews;
    private final Set<String> reviewing = new HashSet<>();
    private LocalDate selectedDate;
    private LinearLayout content;
    private String focus;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        UnlockStore database = UnlockStore.get(this);
        store = new PlanStore(database);
        reviews = new ReviewStore(database);
        selectedDate = state == null ? LocalDate.now() : LocalDate.parse(state.getString(SELECTED_DATE));
        if (state == null && getIntent().hasExtra("day"))
            selectedDate = LocalDate.parse(getIntent().getStringExtra("day"));
        if (state == null && getIntent().hasExtra("plan_date"))
            selectedDate = LocalDate.parse(getIntent().getStringExtra("plan_date"));
        focus = state == null ? getIntent().getStringExtra("focus") : state.getString("focus");
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(0xff142522);
        scroll.setFitsSystemWindows(true);
        content = column();
        int inset = dp(Folio.narrow(this)?16:20);
        content.setPadding(inset, inset, inset, inset);
        scroll.addView(content);
        setContentView(scroll);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putString("focus", focus);
        state.putString(SELECTED_DATE, selectedDate.toString());
        super.onSaveInstanceState(state);
    }

    private void render() {
        content.removeAllViews();
        boolean today = selectedDate.equals(LocalDate.now());
        String date = selectedDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL));
        TextView title = new TextView(this);
        title.setText(today ? R.string.daily_today : R.string.open_plan);
        title.setTextSize(Folio.narrow(this)?28:33);
        title.setTypeface(android.graphics.Typeface.SERIF);
        title.setTextColor(Color.rgb(243, 230, 203));
        content.addView(title);
        label(date);

        List<PlanStore.ScheduledTask> tasks = store.tasksFor(selectedDate.toString());
        if (focus != null) {
            for (PlanStore.ScheduledTask task : tasks) {
                if (focus.equals(task.task.id)) {
                    button(content, "View full day", () -> { focus = null; render(); });
                    renderTask(task);
                    return;
                }
            }
            focus = null;
        }
        if (tasks.isEmpty()) {
            TextView prompt = new TextView(this);
            prompt.setText(R.string.daily_empty);
            prompt.setTextSize(17);
            prompt.setLineSpacing(dp(3), 1);
            prompt.setPadding(0, dp(28), 0, dp(16));
            content.addView(prompt);
        } else {
            Folio.scale(content,(int)tasks.stream().filter(t->t.submittedAt!=null).count(),tasks.size());
            int minutes = tasks.stream().mapToInt(item -> item.task.minutes).sum();
            label(getResources().getQuantityString(R.plurals.daily_overview, tasks.size(), tasks.size(), minutes));
        }

        Button discuss = button(content, getString(tasks.isEmpty()
                ? R.string.daily_plan_together : R.string.daily_discuss), () -> {
            Intent chat = new Intent(this, AssistantActivity.class)
                    .putExtra("plan_mode", true)
                    .putExtra("plan_date", selectedDate.toString());
            startActivityForResult(chat, DISCUSS_PLAN);
        });
        discuss.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(255, 183, 124)));
        discuss.setTextColor(Color.rgb(20, 37, 34));
        button(content, getString(R.string.daily_options), this::showOptions);
        for (PlanStore.ScheduledTask task : tasks) {
            renderTask(task);
        }
    }

    private void showOptions() {
        CharSequence[] options = {
                getString(R.string.daily_other_day),
                getString(R.string.review_settings, ReviewEngine.selected(this).label),
                getString(R.string.paste_plan),
                getString(R.string.open_plan_file)
        };
        new AlertDialog.Builder(this).setTitle(R.string.daily_options)
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            pickDate(date -> {
                                selectedDate = date;
                                render();
                            });
                            break;
                        case 1:
                            chooseReviewProvider();
                            break;
                        case 2:
                            pastePlan();
                            break;
                        case 3:
                            Intent request = new Intent(Intent.ACTION_GET_CONTENT)
                                    .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                            startActivityForResult(request, PICK_PLAN);
                            break;
                    }
                }).setNegativeButton(android.R.string.cancel, null).show();
    }

    private void renderTask(PlanStore.ScheduledTask item) {
        DailyPlan.Task task = item.task;
        View rule = new View(this);
        rule.setBackgroundColor(Color.rgb(67, 81, 73));
        LinearLayout.LayoutParams divider = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1));
        divider.topMargin = dp(18);
        content.addView(rule, divider);
        Folio.section(content,item.submittedAt!=null?"SUBMITTED":item.startedAt==null?"PLANNED":item.paused()?"PAUSED":"IN PROGRESS");
        heading(task.title);
        label(getString(R.string.daily_task_meta, task.category, task.minutes));
        label(task.description);
        int[] skills = SkillStore.links(this, task.id);
        java.util.List<String> names = new java.util.ArrayList<>();
        for (int skill : skills) names.add(Atlas.NAMES[skill]);
        String selection = names.isEmpty() ? "Choose skills" : String.join(" · ", names);
        if (reviews.highest(task.id) > 0) {
            if (!names.isEmpty()) label("Skill credit · " + selection);
        } else {
            button(content, selection, () -> chooseSkills(task.id, skills));
        }
        button(content, getString(R.string.daily_details), () ->
                new AlertDialog.Builder(this).setTitle(task.title)
                        .setMessage(taskSummary(task))
                        .setNeutralButton(R.string.link_task_records,
                                (dialog, which) -> RecordsActivity.linkTask(this, task.id))
                        .setPositiveButton(android.R.string.ok, null).show());
        if (item.submittedAt != null) {
            label("Focus time  ·  " + duration(item.focusedMs(item.submittedAt))
                    + "    /    Breaks  ·  " + duration(item.excludedMs));
            renderReview(item);
            label(getString(R.string.submitted_evidence, item.evidence));
        } else if (item.startedAt != null) {
            label(getString(R.string.task_started, time(item.startedAt)));
            clock(item);
            button(content, item.paused() ? "Resume focus" : "Pause focus", () -> {
                long now = System.currentTimeMillis();
                boolean changed = item.paused() ? store.resume(task.id, now) : store.pause(task.id, now);
                if (!changed) notice("Check the device time and current session before trying again.");
                render();
            });
            if (item.paused()) {
                label("Breaks are excluded from verification. Resume before submitting or discard this session to start another task.");
            } else button(content, getString(R.string.submit_claim), () -> submit(item));
            button(content, getString(R.string.discard_session), () -> new AlertDialog.Builder(this)
                    .setMessage(R.string.discard_session_confirmation)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.discard_session, (dialog, which) -> {
                        store.discardSession(task.id);
                        render();
                    }).show());
        } else {
            button(content, getString(R.string.start_task), () -> {
                if (!store.start(task.id, System.currentTimeMillis())) {
                    notice(getString(R.string.cannot_start_task));
                }
                render();
            });
            button(content, getString(R.string.reschedule_task), () -> pickDate(date -> {
                if (store.move(task.id, date.toString())) {
                    selectedDate = date;
                } else notice("Check for a time conflict or a full day.");
                render();
            }));
        }
    }

    private String duration(long ms) {
        return String.format(java.util.Locale.UK, "%02d:%02d:%02d",
                ms / 3600000, ms / 60000 % 60, ms / 1000 % 60);
    }

    private void clock(PlanStore.ScheduledTask item) {
        TextView time = new TextView(this);
        time.setTextColor(0xffffb77c);
        time.setTextSize(20);
        time.setTypeface(android.graphics.Typeface.MONOSPACE);
        content.addView(time);
        Runnable tick = new Runnable() {
            @Override public void run() {
                time.setText((item.paused() ? "Paused   " : "Focus   ")
                        + duration(item.focusedMs(System.currentTimeMillis())));
                if (!item.paused() && time.isAttachedToWindow()) time.postDelayed(this, 1000);
            }
        };
        time.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            public void onViewAttachedToWindow(View v) { v.removeCallbacks(tick); v.post(tick); }
            public void onViewDetachedFromWindow(View v) { v.removeCallbacks(tick); }
        });
        if (time.isAttachedToWindow()) time.post(tick);
    }

    private void chooseSkills(String taskId, int[] current) {
        boolean[] checked = new boolean[Atlas.NAMES.length];
        for (int index : current) checked[index] = true;
        new AlertDialog.Builder(this).setTitle("Split skill XP across selected skills")
                .setMultiChoiceItems(Atlas.NAMES, checked, (dialog, index, selected) -> checked[index] = selected)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton("Save", (dialog, which) -> {
                    int[] selected = java.util.stream.IntStream.range(0, checked.length)
                            .filter(index -> checked[index]).toArray();
                    if (!SkillStore.link(this, taskId, selected)) {
                        notice("Skill credit is locked after the first verified award.");
                    }
                    render();
                }).show();
    }

    private void renderReview(PlanStore.ScheduledTask claim) {
        ReviewStore.Result latest = reviews.latest(claim);
        int credited = reviews.highest(claim.task.id);
        if (credited == 100) {
            label(getString(R.string.claim_verified));
        } else {
            label(getString(R.string.task_pending, claim.progress, time(claim.submittedAt)));
            if (credited > 0) {
                label(getString(R.string.claim_partially_verified, credited));
            }
        }
        if (latest != null) {
            if (latest.reason != null) {
                label(latest.reason);
            }
            if (latest.question != null && !latest.question.isEmpty()) {
                label(latest.question);
            }
            if (latest.request != null) {
                button(content, getString(R.string.view_review_request), () -> notice(latest.request));
            }
        }
        if (reviewing.contains(claim.task.id)) {
            label(getString(R.string.review_in_progress));
        } else if (credited < 100) {
            if (latest == null || !ClaimDecision.PARTIAL.equals(latest.status)) {
                button(content, getString(R.string.review_claim), () -> previewReview(claim));
            }
            button(content, getString(R.string.add_evidence), () -> reviseEvidence(claim));
        }
    }

    private void chooseReviewProvider() {
        ReviewEngine[] choices = ReviewEngine.values();
        CharSequence[] names = {choices[0].label, choices[1].label};
        new AlertDialog.Builder(this).setTitle(R.string.choose_review_provider)
                .setItems(names, (dialog, which) -> configureProvider(choices[which]))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    private void configureProvider(ReviewEngine engine) {
        ProviderKey credential = new ProviderKey(this, engine);
        EditText model = new EditText(this);
        model.setSingleLine();
        model.setHint(R.string.review_model);
        model.setText(engine.model(this));
        EditText key = new EditText(this);
        key.setHint(R.string.review_key_hint);
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        key.setSaveEnabled(false);
        key.setImportantForAutofill(android.view.View.IMPORTANT_FOR_AUTOFILL_NO);
        AlertDialog.Builder builder = new AlertDialog.Builder(this).setTitle(engine.label)
                .setMessage(credential.configured() ? R.string.review_key_saved : R.string.review_key_setup)
                .setView(dialogContent(model, key)).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.use_review_provider, null);
        if (credential.configured()) {
            builder.setNeutralButton(R.string.remove_gemini_key, (dialog, which) -> credential.clear());
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    String selectedModel = model.getText().toString().trim();
                    if (!ReviewEngine.validModel(selectedModel)) {
                        model.setError(getString(R.string.invalid_review_model));
                        return;
                    }
                    String value = key.getText().toString().trim();
                    if (value.isEmpty() && !credential.configured()) {
                        key.setError(getString(R.string.review_key_setup));
                        return;
                    }
                    try {
                        if (!value.isEmpty()) {
                            credential.save(engine.parseKey(value));
                        }
                        engine.select(this, selectedModel);
                        key.setText("");
                        dialog.dismiss();
                        render();
                    } catch (IllegalArgumentException invalid) {
                        key.setError(getString(R.string.invalid_review_key));
                    } catch (GeneralSecurityException | IOException error) {
                        key.setError(getString(R.string.review_key_unavailable));
                    }
                }));
        dialog.show();
    }

    private void reviseEvidence(PlanStore.ScheduledTask claim) {
        EditText notes = field(R.string.evidence_hint, 3);
        notes.setFilters(new InputFilter[] {new InputFilter.LengthFilter(DailyPlan.MAX_EVIDENCE)});
        notes.setText(claim.evidence);
        EditText source = field(R.string.source_excerpt_hint, 3);
        source.setFilters(new InputFilter[] {new InputFilter.LengthFilter(DailyPlan.MAX_EVIDENCE)});
        source.setText(claim.source);
        EditText progress = new EditText(this);
        progress.setInputType(InputType.TYPE_CLASS_NUMBER);
        progress.setHint(R.string.progress_hint);
        progress.setText(Integer.toString(claim.progress));
        LinearLayout fields = claim.task.partial ? dialogContent(notes, source, progress) : dialogContent(notes, source);
        ReviewStore.Result result = reviews.latest(claim);
        if (result != null && result.question != null && !result.question.isEmpty()) {
            TextView followUp = new TextView(this);
            followUp.setText(result.question);
            followUp.setTextColor(0xffffb77c);
            fields.addView(followUp, 0);
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(fields);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.add_evidence)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_evidence, null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    int percent;
                    try {
                        percent = claim.task.partial ? Integer.parseInt(progress.getText().toString()) : 100;
                        if (percent < 1 || percent > 100) {
                            throw new NumberFormatException();
                        }
                    } catch (NumberFormatException invalid) {
                        progress.setError(getString(R.string.invalid_progress));
                        return;
                    }
                    if (reviews.revise(claim, percent, notes.getText().toString(), source.getText().toString())) {
                        dialog.dismiss();
                        render();
                    } else {
                        notes.setError(getString(R.string.evidence_not_saved));
                    }
                }));
        dialog.show();
    }

    private void previewReview(PlanStore.ScheduledTask claim) {
        ClaimDecision local = ClaimDecision.localCheck(claim);
        if (local != null) {
            long attempt = reviews.begin(claim, null);
            reviews.finish(attempt, claim, local);
            render();
            return;
        }
        try {
            ReviewEngine engine = ReviewEngine.selected(this);
            VerificationProvider provider = engine.verifier(this, new ProviderKey(this, engine).read());
            String request = provider.requestBody(claim);
            String preview = getString(R.string.review_send_notice, engine.label, engine.model(this)) + "\n\n"
                    + new JSONObject(request).toString(2);
            new AlertDialog.Builder(this).setTitle(R.string.review_claim).setMessage(preview)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(getString(R.string.send_to_review_provider, engine.label), (dialog, which) ->
                            sendReview(claim, provider, request)).show();
        } catch (GeneralSecurityException | IOException | IllegalArgumentException unavailable) {
            notice(getString(R.string.review_key_unavailable));
        } catch (JSONException invalid) {
            notice(getString(R.string.review_request_failed));
        }
    }

    private void sendReview(PlanStore.ScheduledTask claim, VerificationProvider provider, String request) {
        long attempt = reviews.begin(claim, request);
        if (attempt < 0) {
            render();
            return;
        }
        reviewing.add(claim.task.id);
        render();
        new Thread(() -> {
            ClaimDecision result;
            try {
                result = provider.verify(request, claim);
            } catch (IOException | JSONException unavailable) {
                result = ClaimDecision.error(getString(R.string.provider_review_failed));
            }
            reviews.finish(attempt, claim, result);
            runOnUiThread(() -> {
                reviewing.remove(claim.task.id);
                if (!isFinishing() && !isDestroyed()) {
                    render();
                }
            });
        }, "claim-verification").start();
    }

    private String taskSummary(DailyPlan.Task task) {
        return getString(R.string.task_summary, task.category, task.minutes, task.description,
                task.outcome, task.verification, task.points, task.xp,
                getString(task.partial ? R.string.partial_allowed : R.string.full_only));
    }

    private void pickDate(Consumer<LocalDate> choose) {
        new DatePickerDialog(this, (picker, year, month, day) ->
                choose.accept(LocalDate.of(year, month + 1, day)), selectedDate.getYear(),
                selectedDate.getMonthValue() - 1, selectedDate.getDayOfMonth()).show();
    }

    private void pastePlan() {
        EditText input = field(R.string.plan_json_hint, 7);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.paste_plan)
                .setView(dialogContent(input)).setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.preview_plan, null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    try {
                        DailyPlan plan = DailyPlan.parse(input.getText().toString());
                        dialog.dismiss();
                        preview(plan);
                    } catch (JSONException invalid) {
                        input.setError(invalid.getMessage());
                    }
                }));
        dialog.show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == DISCUSS_PLAN) {
            if (result == RESULT_OK && data != null && data.hasExtra("plan_date")) {
                selectedDate = LocalDate.parse(data.getStringExtra("plan_date"));
            }
            render();
            return;
        }
        if (request != PICK_PLAN || result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        new Thread(() -> {
            try {
                DailyPlan plan = DailyPlan.parse(readFile(uri));
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        preview(plan);
                    }
                });
            } catch (IOException | JSONException | SecurityException invalid) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        notice(getString(R.string.plan_file_error, invalid.getMessage()));
                    }
                });
            }
        }, "plan-file-import").start();
    }

    private String readFile(Uri uri) throws IOException {
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            if (stream == null) {
                throw new IOException(getString(R.string.plan_file_unavailable));
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (bytes.size() + count > DailyPlan.MAX_INPUT) {
                    throw new IOException(getString(R.string.plan_file_too_large));
                }
                bytes.write(buffer, 0, count);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private void preview(DailyPlan plan) {
        int total = plan.tasks.stream().mapToInt(task -> task.minutes).sum();
        StringBuilder summary = new StringBuilder(getString(R.string.plan_preview_summary,
                plan.date, total, plan.availableMinutes));
        for (DailyPlan.Task task : plan.tasks) {
            summary.append("\n\n").append(task.title).append("\n").append(taskSummary(task));
        }
        new AlertDialog.Builder(this).setTitle(R.string.preview_plan).setMessage(summary)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.import_plan, (dialog, which) -> {
                    try {
                        store.importPlan(plan);
                        selectedDate = LocalDate.parse(plan.date);
                        render();
                    } catch (SQLiteConstraintException duplicate) {
                        notice("Timetable conflict".equals(duplicate.getMessage()) ? "The plan exceeds the free time on this day." : getString(R.string.duplicate_plan));
                    }
                }).show();
    }

    private void submit(PlanStore.ScheduledTask item) {
        EditText evidence = field(R.string.evidence_hint, 4);
        evidence.setFilters(new InputFilter[] {new InputFilter.LengthFilter(DailyPlan.MAX_EVIDENCE)});
        EditText progress = new EditText(this);
        progress.setInputType(InputType.TYPE_CLASS_NUMBER);
        progress.setHint(R.string.progress_hint);
        progress.setText(R.string.full_progress_value);
        EditText source = field(R.string.source_excerpt_hint, 2);
        source.setFilters(new InputFilter[]{new InputFilter.LengthFilter(DailyPlan.MAX_EVIDENCE)});
        source.setHint(ClaimDecision.isReading(item) ? "Paste a relevant passage from the reading"
                : "Supporting excerpt, output or worked example (optional)");
        LinearLayout fields = item.task.partial ? dialogContent(evidence, source, progress) : dialogContent(evidence, source);
        TextView prompt = new TextView(this);
        prompt.setText(ClaimDecision.isLearning(item)
                ? "Explain one concept in your own words. How would you apply it to a new example?"
                : item.task.verification);
        prompt.setTextColor(0xffffb77c);
        fields.addView(prompt, 0);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(fields);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.submit_claim)
                .setView(scroll)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.submit_for_verification, null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    int percent;
                    try {
                        percent = item.task.partial ? Integer.parseInt(progress.getText().toString()) : 100;
                        if (percent < 1 || percent > 100) {
                            throw new NumberFormatException();
                        }
                    } catch (NumberFormatException invalid) {
                        progress.setError(getString(R.string.invalid_progress));
                        return;
                    }
                    String note = evidence.getText().toString().trim();
                    if (note.isEmpty()) {
                        evidence.setError(getString(R.string.missing_evidence));
                    } else if (store.submit(item.task.id, percent, note, source.getText().toString(), System.currentTimeMillis())) {
                        dialog.dismiss();
                        render();
                    } else {
                        notice(getString(R.string.cannot_submit));
                    }
                }));
        dialog.show();
    }

    private EditText field(int hint, int lines) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        field.setMinLines(lines);
        field.setMaxLines(lines + 2);
        return field;
    }

    private LinearLayout dialogContent(EditText... fields) {
        LinearLayout box = column();
        box.setPadding(dp(24), 0, dp(24), 0);
        for (EditText field : fields) {
            box.addView(field);
        }
        return box;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private Button button(LinearLayout container, String title, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setTextColor(0xffffb77c);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff223b34));
        button.setAllCaps(false);
        button.setOnClickListener(view -> action.run());
        Folio.control(button);
        container.addView(button);
        return button;
    }

    private void heading(String title) {
        TextView heading = new TextView(this);
        heading.setTextAppearance(android.R.style.TextAppearance_Material_Title);
        heading.setPadding(0, dp(6), 0, dp(6));
        heading.setTypeface(android.graphics.Typeface.SERIF);
        heading.setTextColor(0xfff3e6cb);
        heading.setText(title);
        content.addView(heading);
    }

    private void label(String value) {
        TextView label = new TextView(this);
        label.setTextSize(16);
        label.setTextColor(0xffc5d3c8);
        label.setPadding(0, dp(4), 0, dp(6));
        label.setText(value);
        content.addView(label);
    }

    private String time(long millis) {
        return DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(millis));
    }

    private void notice(String text) {
        new AlertDialog.Builder(this).setMessage(text).setPositiveButton(android.R.string.ok, null).show();
    }

    private int dp(int dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }
}
