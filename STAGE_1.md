# Prometheus Stage 1

Stage 0 passed when the launch screen opened on the Samsung Galaxy A32 5G.
Stage 1 tests intercepting Chrome and one extra app. The accessibility service
listens for window-state events from those packages and sends Android Home
when blocking is enabled. It has no window-content access. The app keeps the
latest interception result on the phone for troubleshooting.

## Install and test on the Samsung

1. Extract `app-debug.apk` from the `prometheus-stage-1` Actions artifact.
   If Android rejects it as incompatible with the installed Stage 0 smoke test,
   uninstall Stage 0 first, then install this APK. Stage 0 stored no user data.
2. In Prometheus, tap **Open accessibility settings** and enable
   **Prometheus app blocking** under **Installed apps**. If Android reports a
   restricted setting, open **Settings → Apps → Prometheus**, then use the
   three-dot menu to **Allow restricted settings**. Return to Accessibility and
   enable the service. The Prometheus screen should show **Accessibility service
   connected**.
3. Enable **Enable app blocking** and launch Chrome from the launcher. It
   should return to Home. Open Prometheus and check **Last interception**.
4. Choose a second nonessential app, then repeat the launcher test for that app.
   Try opening both apps again from Recents. Note any missed intercepts or loops.
5. Open WhatsApp, your university app and Phone. Have someone place a normal
   incoming call and verify you can answer. Leave your university app out of the
   block selection.
6. Turn off **Enable app blocking** and verify Chrome opens. Re-enable it if
   you want to keep testing.

If Chrome stays open, note the connection status, where you opened Chrome
from and the last interception result. Stage 2 starts after the Samsung
interception test and checks whether a two-minute allowance counts only active
use and blocks again at expiry.

## Build status

[GitHub Actions run 2](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48223903287) built the APK, passed Android lint and
verified the signature. [Download the Stage 1 APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48223903287/artifacts/16247220960).
On the Samsung Galaxy A32 5G, Chrome and TikTok both returned to Home.
The first installation required replacing the Stage 0 APK and allowing
restricted settings. Essential-app and incoming-call observations can be
recorded during the [Stage 2 test](STAGE_2.md).
