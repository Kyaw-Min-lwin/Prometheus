# Prometheus Sync · Build 17.5

Use a private Google Drive folder named Prometheus Sync. Pair the original plan_inbox.json and app_status.json through More → Prometheus Sync. Android needs persistent read access to the inbox and write access to the status document. Keep the files private. Anyone able to edit the inbox can propose changes that the phone will automatically apply after validation.

## Publishing a plan from ChatGPT

1. After the owner approves the plan, read both original files using the Drive connector. For JSON, fetch the raw bytes if the text preview is empty. Check the timestamp, receipts, pending batches and conflicts before scheduling changes.
2. Append to the existing inbox. Use the next contiguous integer seq starting at 1 and a unique stable batch id. Keep unacknowledged batches. Update the original file in place by ID. Never delete and recreate it. Use one publisher at a time.
3. Read the updated inbox back. Report publication separately from delivery. Only the phone's matching receipt confirms application. If a conflict occurs, correct the unapplied batch or let the owner choose Keep local on the phone.
4. Use phone-local calendar dates and 24-hour times. Only unstarted tasks may change. Keep credentials, conversations, evidence and wallet instructions out of the inbox.

## Example

```json
{"schema":1,"batches":[{"seq":1,"id":"example-1","days":[{"date":"2030-01-07","actions":[{"op":"add","title":"Optics","category":"Physics","estimatedMinutes":25,"description":"Draw two rays","expectedOutcome":"A ray diagram","verificationMethod":"Explain the angles"}]}],"events":[{"date":"2030-01-07","minute":600,"duration":60,"title":"Lecture","kind":1,"step":7,"count":4}]}]}
```

Both arrays are required. Either can be empty. Each batch is atomic. Each day has 1–8 actions. Use the current id, title, minutes and revision from status for move and edit actions. Move adds a to date. Edit adds newMinutes and description. Use exactly the fields in PlanActions.instructions(). New task IDs and reward limits are assigned locally.

Use events for timed tasks (kind 0), fixed commitments (1) or deadlines (2, duration 0). Minute is minutes after midnight. Duration is minutes. Use step 1 for daily or 7 for weekly, count 1 for a single event, up to 52 occurrences each and 120 total per batch. Do not duplicate timed tasks in days. Status includes tasks from seven days ago through 21 days ahead, the next seven days of timetable, and the latest 40 receipts. Extra context is opt-in. The phone owns progress, project summaries and study history.

If setting up from scratch, initialize plan_inbox.json with {"schema":1,"batches":[]} and app_status.json with {"schema":1,"state":"awaiting_phone"}. Never reset sequence numbers on an existing installation. Use a fresh inbox for a fresh database to avoid replaying old plans.


## Project metadata (Build 17.5.1)

Check that app_status.json lists `project_metadata_v1` in its capabilities. Older versions do not process project batches. A batch can have a fifth key, `projects`, containing up to 20 operations. Keep `days` and `events` arrays even when empty.

A create operation uses exactly the following keys:

```json
{"op":"create","title":"Example project","summary":"Purpose","decisions":"Progress and field notes","blockers":"","nextStep":"Next milestone"}
```

The title must be unique (case insensitive). Titles are limited to 120 characters and the other text fields to 2000 characters each. Progress is saved in the project's Field notes & decisions, without awarding any XP or points. The new project is active.

To update a project, use the same fields with `op:"update"`, and add the numeric `id` and exact `revision` from `projectRecords` in the latest app status. Keep the existing title and preserve any notes the owner wants to retain. When extras sharing is enabled, status includes full workspace fields, revisions and archive flags for up to 100 projects alongside the existing summary. Project updates cannot modify task links, awards or archive flags. A locally edited record causes a conflict and rolls back the entire batch.

A batch receipt with result applied, matching the submitted id and seq, confirms delivery. Never tell the owner a queued project exists on the device until the receipt is available.

## Build 18 corrections

When capabilities includes plan_removal_v1, compare the requested plan with tasks and eventRecords in fresh status. Omission leaves an item unchanged. For a wrong date use move on the source date. For obsolete tasks send {"op":"drop","id":"...","title":"...","minutes":30,"revision":1} with exact current values on the source day. Started, submitted or linked tasks cannot be dropped. For fixed blocks and deadlines copy each unwanted eventRecords object unchanged into optional batch array removeEvents. For a move also add the replacement in events. Specify only affected occurrences. Send removals before additions in the same batch, then verify receipt and both dates. Status covers the last seven through next 21 days. Never infer deletion from a missing record.
