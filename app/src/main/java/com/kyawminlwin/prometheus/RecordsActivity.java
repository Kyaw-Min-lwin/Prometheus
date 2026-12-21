package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class RecordsActivity extends Activity {
    private static final int EXPORT_SKILLS = 1;
    private static final int EXPORT_PROJECTS = 2;
    private RecordsStore store;
    private LinearLayout content;
    private boolean showingSkills = true;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new RecordsStore(UnlockStore.get(this));
        if (state != null) {
            showingSkills = state.getBoolean("skills", true);
        }
        content = column();
        ScrollView viewport = scroll(content);
        viewport.setFitsSystemWindows(true);
        viewport.setBackgroundColor(Folio.INK);setContentView(viewport);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("skills", showingSkills);
    }

    private void render() {
        content.removeAllViews();
        Folio.title(content,"Records");
        LinearLayout switcher = new LinearLayout(this);
        content.addView(switcher);
        Button skills = button(switcher, R.string.records_skills, () -> show(true));
        Button projects = button(switcher, R.string.records_projects, () -> show(false));
        skills.setEnabled(!showingSkills);
        projects.setEnabled(showingSkills);

        button(content, R.string.export_records, this::chooseExport);
        button(content, R.string.open_records_sync, () -> startActivity(new Intent(this, RecordsSyncActivity.class)));
        if (showingSkills) {
            button(content, R.string.add_skill, () -> editSkill(null));
            button(content, R.string.add_draft_skills, this::chooseDrafts);
            for (RecordsStore.Skill skill : store.skills()) {
                heading(skill.title);
                label(content, getResources().getStringArray(R.array.skill_levels)[skill.level.ordinal()]);
                label(content, skill.notes);
                showEvidence(true, skill.id);
                button(content, R.string.edit_skill, () -> editSkill(skill));
            }
        } else {
            button(content, R.string.add_project, () -> editProject(null));
            for (RecordsStore.Project project : store.projects()) {
                heading(project.title);
                labeled(R.string.project_summary, project.summary);
                labeled(R.string.project_decisions, project.decisions);
                labeled(R.string.project_blockers, project.blockers);
                labeled(R.string.project_next_step, project.nextStep);
                showEvidence(false, project.id);
                button(content, R.string.edit_project, () -> editProject(project));
            }
        }
    }

    private void show(boolean skills) {
        showingSkills = skills;
        render();
        ((ScrollView) content.getParent()).scrollTo(0, 0);
    }

    private void editSkill(RecordsStore.Skill item) {
        LinearLayout box = column();
        EditText title = field(box, R.string.record_title, RecordsStore.TITLE_LIMIT,
                item == null ? "" : item.title, false);
        label(box, getString(R.string.skill_level));
        Spinner level = spinner(this, getResources().getStringArray(R.array.skill_levels));
        level.setSelection(item == null ? 0 : item.level.ordinal());
        box.addView(level);
        EditText note = field(box, R.string.skill_notes, RecordsStore.NOTE_LIMIT,
                item == null ? "" : item.notes, true);
        editDialog(item == null ? R.string.add_skill : R.string.edit_skill, box, title, () ->
                store.saveSkill(new RecordsStore.Skill(item == null ? 0 : item.id, input(title),
                        RecordsStore.Level.values()[level.getSelectedItemPosition()], input(note))));
    }

    private void editProject(RecordsStore.Project item) {
        LinearLayout box = column();
        EditText title = field(box, R.string.record_title, RecordsStore.TITLE_LIMIT,
                item == null ? "" : item.title, false);
        EditText summary = field(box, R.string.project_summary, RecordsStore.NOTE_LIMIT,
                item == null ? "" : item.summary, true);
        EditText decisions = field(box, R.string.project_decisions, RecordsStore.NOTE_LIMIT,
                item == null ? "" : item.decisions, true);
        EditText blockers = field(box, R.string.project_blockers, RecordsStore.NOTE_LIMIT,
                item == null ? "" : item.blockers, true);
        EditText next = field(box, R.string.project_next_step, RecordsStore.NOTE_LIMIT,
                item == null ? "" : item.nextStep, true);
        editDialog(item == null ? R.string.add_project : R.string.edit_project, box, title, () ->
                store.saveProject(new RecordsStore.Project(item == null ? 0 : item.id, input(title),
                        input(summary), input(decisions), input(blockers), input(next))));
    }

    private void editDialog(int heading, LinearLayout fields, EditText title, Runnable save) {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(heading).setView(scroll(fields))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_record, null).create();
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(view -> {
                    if (input(title).isEmpty()) {
                        title.setError(getString(R.string.record_title_required));
                        return;
                    }
                    try {
                        save.run();
                        dialog.dismiss();
                        render();
                    } catch (SQLiteConstraintException duplicate) {
                        title.setError(getString(R.string.record_title_duplicate));
                    }
                }));
        dialog.show();
    }

    private void chooseDrafts() {
        String[] topics = getResources().getStringArray(R.array.starter_topics);
        String[] prompts = getResources().getStringArray(R.array.starter_prompts);
        boolean[] selected = new boolean[topics.length];
        new AlertDialog.Builder(this).setTitle(R.string.add_draft_skills)
                .setMultiChoiceItems(topics, selected, (dialog, index, checked) -> selected[index] = checked)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.add_selected_skills, (dialog, which) -> {
                    List<RecordsStore.Skill> drafts = new ArrayList<>();
                    for (int index = 0; index < topics.length; index++) {
                        if (selected[index]) {
                            drafts.add(new RecordsStore.Skill(0, topics[index], RecordsStore.Level.DRAFT, prompts[index]));
                        }
                    }
                    store.addDrafts(drafts);
                    render();
                }).show();
    }

    static void linkTask(Activity host, String taskId) {
        RecordsStore records = new RecordsStore(UnlockStore.get(host));
        List<RecordsStore.Skill> skills = records.skills();
        List<RecordsStore.Project> projects = records.projects();
        RecordsStore.Links saved = records.links(taskId);
        String[] skillNames = new String[skills.size() + 1];
        String[] projectNames = new String[projects.size() + 1];
        skillNames[0] = host.getString(R.string.no_skill_link);
        projectNames[0] = host.getString(R.string.no_project_link);
        int selectedSkill = 0;
        int selectedProject = 0;
        for (int i = 0; i < skills.size(); i++) {
            RecordsStore.Skill item = skills.get(i);
            skillNames[i + 1] = item.title;
            if (item.id == saved.skill) {
                selectedSkill = i + 1;
            }
        }
        for (int i = 0; i < projects.size(); i++) {
            RecordsStore.Project item = projects.get(i);
            projectNames[i + 1] = item.title;
            if (item.id == saved.project) {
                selectedProject = i + 1;
            }
        }
        Spinner skill = spinner(host, skillNames);
        Spinner project = spinner(host, projectNames);
        skill.setSelection(selectedSkill);
        project.setSelection(selectedProject);
        LinearLayout fields = new LinearLayout(host);
        fields.setOrientation(LinearLayout.VERTICAL);
        fields.addView(skill);
        fields.addView(project);
        new AlertDialog.Builder(host).setTitle(R.string.link_task_records)
                .setMessage(R.string.link_task_explanation).setView(fields)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_record, (dialog, which) -> {
                    int skillIndex = skill.getSelectedItemPosition();
                    int projectIndex = project.getSelectedItemPosition();
                    records.link(taskId, skillIndex == 0 ? 0 : skills.get(skillIndex - 1).id,
                            projectIndex == 0 ? 0 : projects.get(projectIndex - 1).id);
                }).show();
    }

    private static Spinner spinner(Activity host, String[] values) {
        Spinner spinner = new Spinner(host);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(host, android.R.layout.simple_spinner_item, values);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        return spinner;
    }

    private void chooseExport() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/markdown").putExtra(Intent.EXTRA_TITLE,
                        showingSkills ? "Prometheus-Skills.md" : "Prometheus-Projects.md");
        startActivityForResult(intent, showingSkills ? EXPORT_SKILLS : EXPORT_PROJECTS);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request != EXPORT_SKILLS && request != EXPORT_PROJECTS) || result != RESULT_OK
                || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        new Thread(() -> {
            int message = R.string.records_exported;
            try {
                byte[] markdown = RecordsMarkdown.export(store, request == EXPORT_SKILLS)
                        .getBytes(StandardCharsets.UTF_8);
                try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                    if (output == null) {
                        throw new IOException("Document could not be opened");
                    }
                    output.write(markdown);
                }
            } catch (IOException | SecurityException error) {
                message = R.string.records_export_failed;
            }
            int outcome = message;
            runOnUiThread(() -> Toast.makeText(this, outcome, Toast.LENGTH_SHORT).show());
        }, "records-export").start();
    }

    private void showEvidence(boolean skill, long id) {
        List<RecordsStore.VerifiedTask> tasks = store.verifiedTasks(skill, id);
        if (!tasks.isEmpty()) {
            label(content, getString(R.string.record_verified_progress));
        }
        for (RecordsStore.VerifiedTask task : tasks) {
            label(content, getString(R.string.record_verified_task, task.date, task.percent, task.title));
        }
    }

    private void labeled(int name, String value) {
        if (!value.isEmpty()) {
            label(content, getString(R.string.record_detail, getString(name), value));
        }
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(20 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);
        return layout;
    }

    private ScrollView scroll(LinearLayout layout) {
        ScrollView result = new ScrollView(this);
        result.addView(layout);
        return result;
    }

    private EditText field(LinearLayout box, int heading, int maximum, String value, boolean multiline) {
        label(box, getString(heading));
        EditText edit = new EditText(this);
        edit.setFilters(new InputFilter[] {new InputFilter.LengthFilter(maximum)});
        edit.setSingleLine(!multiline);
        if (multiline) {
            edit.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            edit.setMaxLines(5);
        }
        edit.setText(value);
        box.addView(edit);
        return edit;
    }

    private String input(EditText field) {
        return field.getText().toString().trim();
    }

    private Button button(LinearLayout box, int text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setOnClickListener(view -> action.run());
        Folio.control(button);
        if(box.getOrientation()==LinearLayout.HORIZONTAL){
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);
            lp.setMargins(0,0,ViaductNav.dp(this,4),0);box.addView(button,lp);
        }else box.addView(button);
        return button;
    }

    private void label(LinearLayout box, String text) {
        if (!text.isEmpty()) {
            TextView label = new TextView(this);
            label.setText(text);
            Folio.copy(label);box.addView(label);
        }
    }

    private void heading(String text) {
        TextView view = new TextView(this);
        view.setTextAppearance(android.R.style.TextAppearance_Material_Title);
        view.setTextColor(Folio.COPPER);view.setPadding(0,ViaductNav.dp(this,18),0,0);view.setText(text);
        content.addView(view);
    }
}
