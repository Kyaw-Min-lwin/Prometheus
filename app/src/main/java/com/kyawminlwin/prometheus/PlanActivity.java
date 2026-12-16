package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.os.Build;
import android.provider.Settings;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.net.Uri;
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
import java.util.Date;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

public final class PlanActivity extends Activity {
    private static final int PICK_PLAN = 1;
    private static final String SELECTED_DATE = "selected_date";
    private PlanStore store;
    private ReviewStore reviews;
    private final Set<String> reviewing = new HashSet<>();
    private LocalDate selectedDate;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        UnlockStore database = UnlockStore.get(this);
        store = new PlanStore(database);
        reviews = new ReviewStore(database);
        selectedDate = state == null ? LocalDate.now() : LocalDate.parse(state.getString(SELECTED_DATE));
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        content = column();
        int inset = dp(24);
        content.setPadding(inset, inset, inset, inset);
        scroll.addView(content);
        setContentView(scroll);
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        state.putString(SELECTED_DATE, selectedDate.toString());
        super.onSaveInstanceState(state);
    }

    private void render() {
        content.removeAllViews();
        heading(getString(R.string.open_plan));
        button(content, getString(R.string.plan_date, selectedDate.toString()), () ->
                pickDate(date -> {
                    selectedDate = date;
                    render();
                }));
        button(content, getString(R.string.paste_plan), this::pastePlan);
        button(content, getString(R.string.review_settings, ReviewEngine.selected(this).label),
                this::chooseReviewProvider);
        button(content, getString(R.string.open_plan_file), () -> {
            Intent request = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("*/*");
            startActivityForResult(request, PICK_PLAN);
        });
        List<PlanStore.ScheduledTask> tasks = store.tasksFor(selectedDate.toString());
        if (tasks.isEmpty()) {
            label(getString(R.string.no_tasks_for_day));
        }
        for (PlanStore.ScheduledTask task : tasks) {
            renderTask(task);
        }
    }

    private void renderTask(PlanStore.ScheduledTask item) {
        DailyPlan.Task task = item.task;
        heading(task.title);
        label(taskSummary(task));
        button(content, getString(R.string.link_task_records), () -> RecordsActivity.linkTask(this, task.id));
        if (item.submittedAt != null) {
            renderReview(item);
            label(getString(R.string.submitted_evidence, item.evidence));
        } else if (item.startedAt != null) {
            label(getString(R.string.task_started, time(item.startedAt)));
            button(content, getString(R.string.submit_claim), () -> submit(item));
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
                }
                render();
            }));
        }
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
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.add_evidence)
                .setView(claim.task.partial ? dialogContent(notes, source, progress) : dialogContent(notes, source))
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
        if (Build.VERSION.SDK_INT < 28 || claim.submittedAt <= claim.startedAt
                || claim.submittedAt - claim.startedAt > 86_400_000L) {
            previewRequest(claim, null);
            return;
        }
        new AlertDialog.Builder(this).setTitle("Include screen time for this claim?")
                .setMessage("Usage access lets Prometheus read device activity. For this review it checks "
                        + "only the task interval and adds observed screen-on seconds to the preview. "
                        + "No app names or content are included. Sending saves the preview with this claim.")
                .setPositiveButton("Include", (dialog, which) -> readScreenTime(claim))
                .setNeutralButton("Skip", (dialog, which) -> previewRequest(claim, null))
                .setNegativeButton(android.R.string.cancel, null).show();
    }

    @android.annotation.TargetApi(28)
    private void readScreenTime(PlanStore.ScheduledTask claim) {
        AppOpsManager ops = getSystemService(AppOpsManager.class);
        if (ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,
                android.os.Process.myUid(), getPackageName()) != AppOpsManager.MODE_ALLOWED) {
            new AlertDialog.Builder(this).setMessage("Grant usage access to Prometheus, then retry this review.")
                    .setPositiveButton("Settings", (dialog, which) -> {
                        try {
                            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
                        } catch (android.content.ActivityNotFoundException unavailable) {
                            notice("Usage access settings are unavailable. Choose Skip to continue.");
                        }
                    }).setNegativeButton(android.R.string.cancel, null).show();
            return;
        }
        new Thread(() -> {
            Long seconds = observedSeconds(claim);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (seconds == null) {
                    new AlertDialog.Builder(this).setMessage("No usable screen transitions were recorded.")
                            .setPositiveButton("Continue without screen time",
                                    (dialog, which) -> previewRequest(claim, null))
                            .setNegativeButton(android.R.string.cancel, null).show();
                } else {
                    previewRequest(claim, seconds);
                }
            });
        }).start();
    }

    @android.annotation.TargetApi(28)
    private Long observedSeconds(PlanStore.ScheduledTask claim) {
        UsageEvents events;
        try {
            events = getSystemService(UsageStatsManager.class).queryEvents(claim.startedAt, claim.submittedAt);
        } catch (SecurityException denied) {
            return null;
        }
        UsageEvents.Event event = new UsageEvents.Event();
        long total = 0;
        long since = -1;
        boolean observed = false;
        while (events != null && events.hasNextEvent() && events.getNextEvent(event)) {
            long at = event.getTimeStamp();
            if (at < claim.startedAt || at >= claim.submittedAt) {
                continue;
            }
            if (event.getEventType() == UsageEvents.Event.SCREEN_INTERACTIVE && since < 0) {
                since = at;
                observed = true;
            } else if (event.getEventType() == UsageEvents.Event.SCREEN_NON_INTERACTIVE) {
                // The first screen-off event implies the screen was on at session start.
                if (!observed || since >= 0) {
                    total += at - (observed ? since : claim.startedAt);
                }
                observed = true;
                since = -1;
            }
        }
        if (since >= 0) {
            total += claim.submittedAt - since;
        }
        return observed ? total / 1000 : null;
    }

    private void previewRequest(PlanStore.ScheduledTask claim, Long seconds) {
        try {
            ReviewEngine engine = ReviewEngine.selected(this);
            VerificationProvider provider = engine.verifier(this, new ProviderKey(this, engine).read());
            String body = provider.requestBody(claim);
            if (seconds != null) {
                JSONObject envelope = new JSONObject(body);
                JSONObject evidence = GeminiVerifier.evidence(claim);
                evidence.getJSONObject("observedSession").put("estimatedScreenOnSeconds", seconds);
                if (envelope.has("input")) {
                    envelope.put("input", evidence.toString());
                } else {
                    envelope.getJSONArray("contents").getJSONObject(0).getJSONArray("parts")
                            .getJSONObject(0).put("text", evidence.toString());
                }
                body = envelope.toString();
            }
            String request = body;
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
                        notice(getString(R.string.duplicate_plan));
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
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(R.string.submit_claim)
                .setView(item.task.partial ? dialogContent(evidence, progress) : dialogContent(evidence))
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
                    } else if (store.submit(item.task.id, percent, note, System.currentTimeMillis())) {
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

    private void button(LinearLayout container, String title, Runnable action) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        button.setOnClickListener(view -> action.run());
        container.addView(button);
    }

    private void heading(String title) {
        TextView heading = new TextView(this);
        heading.setTextAppearance(android.R.style.TextAppearance_Material_Title);
        heading.setPadding(0, dp(16), 0, dp(6));
        heading.setText(title);
        content.addView(heading);
    }

    private void label(String value) {
        TextView label = new TextView(this);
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
