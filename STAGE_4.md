# Prometheus Stage 4

Daily plan import is local. Open **Daily plan** from the home screen, then paste
JSON or choose a JSON file. Preview the date, estimates, outcomes and evidence
requirements before importing. A plan can be imported once per date, and task
IDs are unique across dates. Open the date picker to revisit a saved day.

## Version 1 plan format

Try [the sample JSON](examples/daily-plan.json). Set `version` to `1`,
`date` to a calendar date in `YYYY-MM-DD` format, and provide 1 to 50
`tasks`. Set `availableMinutes` to your actual task budget (optional,
defaults to 1440). The app rejects estimates that exceed this budget.

Each task needs a unique `id`, `title`, `description`, `category`,
`estimatedMinutes`, `maxPoints`, `maxXp`, `expectedOutcome`,
`verificationMethod` and boolean `allowPartial`. Use letters, numbers,
dashes and underscores in IDs. Choose a new ID for each planned occurrence.
Reward amounts are caps for later verification.

## Samsung test

1. Import the sample file and check that both tasks appear on its date.
2. Import it again and confirm it is rejected. Try a copy with
   `availableMinutes` set to 10 and check the estimate validation.
3. Start the study task. Submit a short evidence note and report 50% progress.
   The claim should show **Pending verification**. Compare points and XP
   before and after submitting.
4. Move the other task to tomorrow, close and reopen Prometheus, and use the
   date picker to confirm the new schedule and saved claim.

## In-place updates

For a disposable phone test, the workflow publishes a
`prometheus-stage-4-preview` APK when no signing secrets are configured.
The preview uses a fresh debug key, so it can require uninstalling Stage 3.

Before importing real plans, configure the stable signer on Windows using
[`scripts/setup-signing.ps1`](scripts/setup-signing.ps1) from a local copy
of the repo. The script uses a JDK and authenticated GitHub CLI, creates or
reuses a private local PKCS12 key, saves two Actions secrets and starts a
signed build. Back up the keystore and store its password separately. Use the
`prometheus-stage-4` artifact from that run. Install it once after removing the
disposable preview if necessary. Future APKs signed by the same key can update
that copy in place.

Stage 5 takes pending claims through evidence verification and controlled
reward awards.

## Build status

[GitHub Actions run 6](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48230240279) built the preview, passed the plan, wallet and
timer tests and Android lint, and verified the APK signature. [Download the
preview APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48230240279/artifacts/16249679178). Kyaw confirmed the Stage 4 Samsung checks passed. The permanent signing key
was then used for the [verified signed build](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48232843125). Download the
[signed Stage 4 APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48232843125/artifacts/16250921230). The expected SHA-256
signing certificate fingerprint for future updates is
`ebda4fd58c3e01186c9d0fe7fb09328e131dcdbe5dfc9bd68b3c441663fb25be`. Kyaw confirmed the signed edition installed on the Samsung. See [Stage 5](STAGE_5.md).
