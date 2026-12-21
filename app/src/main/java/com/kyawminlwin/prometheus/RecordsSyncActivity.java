package com.kyawminlwin.prometheus;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.database.sqlite.SQLiteConstraintException;
import android.database.sqlite.SQLiteException;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.text.DateFormat;
import java.util.Date;
import java.util.List;

public final class RecordsSyncActivity extends Activity {
    private static final int CREATE = 1;
    private static final int OPEN = 2;
    private RecordsSyncStore store;
    private LinearLayout content;
    private boolean busy;
    private String message = "";

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new RecordsSyncStore(UnlockStore.get(this));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.setBackgroundColor(Folio.INK);scroll.addView(content);
        setContentView(scroll);
        render();
    }

    private void render() {
        content.removeAllViews();
        Folio.title(content,"Record backups");
        label(getString(R.string.sync_instructions));
        label(getString(R.string.sync_last_export, date(store.lastTime(true))));
        label(getString(R.string.sync_last_import, date(store.lastTime(false))));
        if (!message.isEmpty()) {
            label(message);
        }
        button(R.string.sync_create_revision, () -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/markdown")
                .putExtra(Intent.EXTRA_TITLE, "Prometheus-Sync.md"), CREATE));
        button(R.string.sync_import_revision, () -> startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), OPEN));
        List<RecordsMerge.Conflict> history = store.lastConflicts();
        if (!history.isEmpty()) {
            button(R.string.sync_conflict_history, () -> new AlertDialog.Builder(this)
                    .setTitle(R.string.sync_conflict_history).setMessage(RecordsSyncStore.conflictText(history))
                    .setPositiveButton(android.R.string.ok, null).show());
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if ((request != CREATE && request != OPEN) || result != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        startWork(() -> {
            if (request == CREATE) {
                SyncMarkdown.Snapshot base = store.createBaseline();
                try (OutputStream output = getContentResolver().openOutputStream(uri, "wt")) {
                    if (output == null) {
                        throw new IOException("Could not open destination");
                    }
                    output.write(SyncMarkdown.write(base.id, base.records).getBytes(StandardCharsets.UTF_8));
                }
                store.markExported(base.id);
                return () -> message = getString(R.string.sync_export_success);
            }
            RecordsSyncStore.Preview preview = store.preview(SyncMarkdown.read(read(uri)));
            return () -> confirmImport(preview);
        });
    }

    private String read(Uri uri) throws IOException {
        try (InputStream stream = getContentResolver().openInputStream(uri)) {
            if (stream == null) {
                throw new IOException("Could not open document");
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (bytes.size() + count > SyncMarkdown.LIMIT) {
                    throw new IllegalArgumentException("The sync file exceeds 1 MiB.");
                }
                bytes.write(buffer, 0, count);
            }
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes.toByteArray())).toString();
        }
    }

    private void confirmImport(RecordsSyncStore.Preview preview) {
        RecordsMerge.Result result = preview.merge;
        AlertDialog.Builder dialog = new AlertDialog.Builder(this).setTitle(R.string.sync_review_changes)
                .setNegativeButton(android.R.string.cancel, null);
        if (result.conflicts.isEmpty()) {
            if (result.keepFile.isEmpty()) {
                message = getString(R.string.sync_no_changes);
                return;
            }
            StringBuilder details = new StringBuilder(getString(R.string.sync_apply_summary, result.keepFile.size()));
            for (String key : result.keepFile.keySet()) {
                details.append("\n").append(result.keepFile.get(key).get(0));
            }
            dialog.setMessage(details).setPositiveButton(R.string.sync_apply, (view, which) -> apply(preview, true));
        } else {
            dialog.setMessage(getString(R.string.sync_conflict_summary, result.conflicts.size()) + "\n\n"
                    + RecordsSyncStore.conflictText(result.conflicts))
                    .setNeutralButton(R.string.sync_keep_phone, (view, which) -> apply(preview, false))
                    .setPositiveButton(R.string.sync_keep_file, (view, which) -> apply(preview, true));
        }
        dialog.show();
    }

    private void apply(RecordsSyncStore.Preview preview, boolean preferFile) {
        startWork(() -> {
            store.apply(preview, preferFile);
            return () -> message = getString(R.string.sync_import_success);
        });
    }

    private void startWork(Work work) {
        busy = true;
        message = getString(R.string.sync_working);
        render();
        new Thread(() -> {
            Runnable completed;
            try {
                completed = work.run();
            } catch (SQLiteConstraintException duplicate) {
                completed = () -> message = getString(R.string.sync_duplicate_title);
            } catch (IllegalArgumentException invalid) {
                completed = () -> message = invalid.getMessage();
            } catch (IOException | SecurityException | SQLiteException error) {
                completed = () -> message = getString(R.string.sync_file_failed);
            }
            Runnable update = completed;
            runOnUiThread(() -> {
                if (!isDestroyed() && !isFinishing()) {
                    busy = false;
                    message = "";
                    update.run();
                    render();
                }
            });
        }, "record-sync").start();
    }

    private interface Work {
        Runnable run() throws IOException;
    }

    private String date(long timestamp) {
        return timestamp == 0 ? getString(R.string.sync_never)
                : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(timestamp));
    }

    private void label(String value) {
        TextView text = new TextView(this);
        text.setText(value);
        Folio.copy(text);content.addView(text);
    }

    private void button(int text, Runnable action) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setEnabled(!busy);
        button.setOnClickListener(view -> action.run());
        Folio.control(button);content.addView(button);
    }
}
