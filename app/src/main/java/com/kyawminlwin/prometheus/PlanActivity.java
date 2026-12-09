package com.kyawminlwin.prometheus;

import android.app.Activity;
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

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

public final class PlanActivity extends Activity {
    private static final int PICK_PLAN = 1;
    private static final String SELECTED_DATE = "selected_date";
    private PlanStore store;
    private LocalDate selectedDate;
    private LinearLayout content;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new PlanStore(UnlockStore.get(this));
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
        if (item.submittedAt != null) {
            label(getString(R.string.task_pending, item.progress, time(item.submittedAt)));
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
