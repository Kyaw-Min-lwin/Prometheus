# Prometheus Stage 6

Stage 5 passed the live Gemini review on the Samsung. The Stage 4 to Stage 5
upgrade was not exercised because Stage 4 was uninstalled first.

- **Verification provider** in Daily plan selects Gemini or OpenAI. Set an API
  key and model for each provider on the phone. The defaults are Gemini 3.1
  Flash-Lite and GPT‑4.1 mini. The existing Gemini key and claim records
  carry forward. Both providers use the same on-device claim and reward checks,
  and each request is previewed before you send it.
- **Gym check-in** lets you set the gym location while there and check in with
  a fresh foreground fix. Both reported accuracy radii are used when judging
  proximity. A marginal or poor fix stays uncertain. Check-ins and optional
  workout notes are kept locally. Location alone does not verify exercise.
- **Reminders** has separate daily times for water, supplements and tasks,
  with notification permission, quiet hours and a ten-minute snooze. Daily
  reminders are rescheduled after reboot and clock changes. Android inexact
  alarms can be delayed by Doze or Samsung battery restrictions. A pending
  snooze is not recovered after reboot.

## Samsung test

1. Install Stage 6 directly over the signed Stage 5 app. Check that the
   existing plans, claim results, wallet and Gemini configuration survive.
2. Select OpenAI, enter a separate API key in the app and review a valid
   claim. Test a failed review and make sure it stays pending. Switch back
   to Gemini and test a separate claim.
3. At the gym, set the location, check in and save an optional note. Check
   that poor accuracy or a fix well away from the gym does not support a
   check-in.
4. Enable notifications and set an upcoming reminder outside quiet hours.
   Verify delivery, snooze and the daily schedule after reboot. Allow for
   Android delivery delays while the phone is idle.

Stage 7 adds separate skill and project records and Markdown export.

## Build status

[GitHub Actions run 10](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48239407310) passed the automated tests and Android lint
and verified the APK with the permanent Stage 4 and Stage 5 certificate.
[Download the signed Stage 6 APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48239407310/artifacts/16253897021). Kyaw confirmed the in-place update, OpenAI reviews, gym check-ins and reminders worked on the Samsung. See [Stage 7](STAGE_7.md).
