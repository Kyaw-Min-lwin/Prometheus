# Prometheus Stage 7

Stage 6 passed on the Samsung. The in-place update preserved the installation,
and OpenAI reviews, gym check-ins and reminders worked.

Open **Skills and projects** from the home screen. Skills track your own
assessment as Draft, Studied, Understood or Applied, with editable notes.
**Add draft skills** offers provisional topics and review prompts for Python,
calculus, machine learning, reinforcement learning, quantum computing and
software architecture. Select the relevant topics and edit their levels.

Projects keep a summary, decisions, blockers and a next step. A task can link
to one skill, one project, or both. In **Daily plan**, use **Link skill or
project** before or after review. Only confirmed progress appears in the
linked records, and an increase updates the existing entry. Skill levels
stay editable and reflect your own assessment.

**Export Markdown** saves the currently selected tab to a standalone UTF‑8
file using Android’s save picker. Exports include notes and verified task
titles, dates and percentages. Raw claim evidence and provider requests are
excluded. The two record types export as separate files.

## Samsung test

1. Install Stage 7 over Stage 6 and open **Skills and projects**.
2. Add a draft topic, edit the level and notes, then add a project and a next
   step.
3. Link a pending task to both records and confirm it only appears once it
   has verified progress. Try linking an already verified task too.
4. Export both tabs. Open each Markdown file in a file or text viewer and
   confirm it contains the correct records and verified progress.

Stage 8 covers optional synchronisation and integrations.

## Build status

[GitHub Actions run 12](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48377436545) passed the automated tests and Android lint.
The APK uses the established Prometheus signing certificate. [Download the
signed Stage 7 APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48377436545/artifacts/16323391620). Kyaw confirmed the skills screen, adding skills and linking a skill to a task. Both Markdown exports can be tested with [Stage 8](STAGE_8.md).
