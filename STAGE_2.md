# Prometheus Stage 2

The allowance applies to Chrome and starts with two minutes. It counts down on
Android's monotonic uptime clock while Chrome is observed in the foreground and
the screen is interactive and unlocked. Prometheus checkpoints the remaining
time each second while active and pauses when it sees an app switch or screen
off. It returns to Home at expiry even if Chrome stays open. After a restart,
the timer resumes only after observing Chrome again. A sudden process exit can
lose the interval since the last persisted checkpoint.

Window changes sometimes only identify a system overlay. When focus is unclear,
counting pauses until Android reports Chrome again. If unlocking into an open
Chrome page does not produce a Chrome window event, a tap or scroll in Chrome
can provide a fresh signal. Record cases where this is needed or the timer
otherwise misses a transition.

## Samsung test

1. Extract and install `app-debug.apk`. If Android rejects an update due to
   the debug signer, uninstall Stage 1 and install Stage 2, then re-enable the
   accessibility service and blocking. See [Stage 1](STAGE_1.md) if Android
   restricts accessibility again.
2. Verify Chrome returns Home before granting any allowance. Open Prometheus,
   tap **Grant Chrome 2 minutes** and confirm **2:00**.
3. Use Chrome for about 30 seconds using a separate clock. Open Prometheus and
   confirm roughly **1:30** remains. Switch to WhatsApp for at least 30 seconds,
   then confirm the allowance has stayed near **1:30**.
4. Open Chrome again, lock the phone for 30 seconds, then unlock and compare
   the balance. Note whether a tap or scroll was needed to resume counting.
5. Return to Chrome and leave it in front until Prometheus sends you Home.
   Confirm the display reads **0:00** and Chrome is blocked when reopened.
6. Check that TikTok is still blocked if selected, and that WhatsApp, the
   university app and an ordinary incoming call still work. If possible,
   repeat with a reboot partway through a fresh allowance and check it did
   not debit the time the phone was off.

Stage 3 starts after confirming the allowance on the phone.

## Build status

[GitHub Actions run 3](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48225968188) built the APK, passed three timer tests and
Android lint, and verified the APK signature. [Download the Stage 2 APK
ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48225968188/artifacts/16247153204). Kyaw confirmed on the Samsung Galaxy A32 5G that Chrome consumed the allowance
only while in use and returned to Home when it reached zero. See [Stage 3](STAGE_3.md).
