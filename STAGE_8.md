# Prometheus Stage 8

Kyaw confirmed that Stage 7 can add skills and link a task to a skill.
The standalone Markdown exports and sync can be tested together in Stage 8.

## Export

Open **Skills and projects**, select the Skills or Projects tab and tap
**Export Markdown**. Repeat on the other tab to save two standalone files.

## Reconcile external edits

From **Skills and projects**, open **Sync Markdown** and tap **Create sync
file**. Save the editable file to your chosen document provider. If your
Android picker offers Google Drive, you can use it. You can also save the file
locally and move it through Drive yourself.

Edit a field in a plain-text editor. Keep the revision comment, record IDs,
field headings, ending marker and the `>` prefix on every value line. Add
new records in the app. This keeps the links to verified tasks intact.
The app reads the selected file only after you tap **Open edited sync file**.
Review the changes before applying them.

Independent phone and file edits merge. If both changed the same field, the
app shows both values and asks you to choose. Both versions are recorded
locally, and the original file stays available. Each revision can be applied
once. Export a fresh file for another round. The app writes a new file and
uses only the individual document permissions from the Android picker.

This is manual reconciliation. It does not sign into Drive, track a remote
folder, or connect to ChatGPT. Daily plans can still be imported manually.

## Samsung test

1. Install Stage 8 over Stage 7. Save and open both Stage 7 Markdown exports.
2. Create a sync file, change a project next step in a text editor and change
   a different field in Prometheus. Reopen the file in Sync Markdown and
   apply it. Check both edits.
3. Create another sync file and edit the same field on the phone and in the
   file. Check that the preview shows both versions, then confirm your choice
   and inspect the saved conflict.
4. Try opening an interrupted or incomplete export. It should be rejected
   without changing records. Export a fresh file to retry.

## Build status

[GitHub Actions run 13](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48380826776) passed the automated tests and Android lint.
The APK uses the established Prometheus signing certificate. [Download the
signed Stage 8 APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48380826776/artifacts/16322234401). Both Markdown exports,
the Android picker and the full on-device sync flow still need Samsung
confirmation.

Kyaw confirmed Markdown export, merge and conflict tests on the Samsung. The file picker did not offer Google Drive. See [V2 Stage 1](V2_STAGE_1.md).
