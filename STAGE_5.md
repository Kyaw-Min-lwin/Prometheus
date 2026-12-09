# Prometheus Stage 5

Stage 4 passed on the Samsung, and the permanently signed build was installed.
Stage 5 adds evidence checks and reviews through Gemini 3.1 Flash-Lite.

In **Daily plan**, open **Gemini verification settings** and enter a dedicated
Gemini API key. The app encrypts the key on the phone. In a submitted task,
use **Add or revise evidence** to supply notes, a worked example or a relevant
excerpt. Choose **Review claim**, inspect the exact request, then confirm
**Send to Gemini**. The latest request for the current revision is visible on
the task. Earlier requests are retained in the private on-device database.

The request includes the task, user-entered evidence, optional source excerpt
and recorded session duration. Session timing does not prove that work happened.
The app does not observe app usage during a task session or open evidence links.
Reading claims require a source excerpt. Google receives only the data shown
in the request and the API credential used to authenticate it.

Incomplete, failed and malformed reviews remain pending. Reward amounts are
calculated on-device from the verified progress and task caps. Partial rewards
are cumulative, rounded down and credited only for an increase. Replaying a
decision or finishing an older evidence revision cannot pay twice.

## Samsung test

1. Update the signed Stage 4 installation and check that saved plans survive.
2. Review a reading claim without an excerpt. It should ask for evidence and
   grant no rewards before any request to Google.
3. Review a study or coding claim with concrete supporting evidence and inspect
   the request before confirming. Check the decision, reasoning and wallet.
4. Review a partial claim, add new evidence, and check that total rewards
   stay under the caps. Retry or reopen the app to check for duplicate rewards.
5. Test a conflicting claim or an invalid API key. The claim should stay pending.

## Build status

[GitHub Actions run 8](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48234724958) passed automated tests, Android lint and
APK signature verification. The certificate fingerprint matches the permanent
Stage 4 certificate. [Download the signed Stage 5 APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48234724958/artifacts/16251182599).
Kyaw confirmed the Stage 5 Gemini review passed on the Samsung. The Stage 4 to Stage 5 update was not tried because Stage 4 had been removed. See [Stage 6](STAGE_6.md).

Version 0.6.1 accepts Google AI Studio authentication keys with the `AQ.`
prefix. Install it over Stage 5 and paste the complete key into the app.
[Download signed 0.6.1 APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48237926188/artifacts/16253451286). The build passed the
input regression tests and retained the permanent signing certificate.
