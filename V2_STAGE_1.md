# Prometheus V2 Stage 1

## Samsung test

1. Install the signed APK over Stage 8. Open Prometheus and confirm your
   existing plans, records and wallet. Use **Choose essential apps and start
   protection** to select your university app and any other essential apps.
   Review the migrated selections before starting. Check the Android
   accessibility service status and enable the service in Settings if needed.
2. Add another nonessential app and review the names before confirming.
   Try opening Chrome and the other app. Check Phone, WhatsApp, your
   university app and an incoming call.
3. Open **Request buffer time**, pick one app and request 30 seconds.
   Open it and compare elapsed use against a clock. Switch to WhatsApp,
   return, then lock and unlock. Time should pause outside the covered app
   and while locked. A tap or scroll may be needed after unlocking or
   dismissing a system overlay to re-establish which app is foreground.
4. Leave the app open until time expires. It should return to Home. Request
   another app or end a request early. Unused requested time remains in
   the day's shared buffer.
5. Restart the phone. Check saved restrictions, the daily balance and any
   requested time. Try the disconnected-service status by turning the
   service off in Android Settings, then restore it there. Check notification
   shade, rapid switching and Samsung battery behaviour.
6. Optionally leave a session open at local midnight. The existing session
   should expire, the balance should show 3:00:00, and opening a restricted
   app should require a fresh request. Full three-hour depletion, rollover
   and atomic paid purchases can be simulated in automated tests.

## Accounting and migration

- A fixed three-hour calendar-day balance is shared across restricted apps.
  A deliberate request covers one installed app. Starting another requires
  ending the current request. Cancelling does not use unspent buffer or
  previously purchased time.
- A purchase costs 10 points for two minutes, per the test rate in the
  plan. Purchases and existing paid time both wait for a zero daily buffer.
  Existing paid Chrome time is migrated without refund or extra debit.
  There is one saved paid entitlement, which stays tied to its original app.
- The latest observed local date is the high-water mark. A forward change
  to a later local date starts that day once. Going back suspends requests
  until the date catches up and never restores an older day's balance.
  DST uses the device zone's local midnight. A local clock is not a trusted
  source against deliberate forward changes.
- Connected protection uses window events and click/scroll activity.
  Timing uses monotonic intervals with checkpoints approximately once per
  second. On a normal live midnight transition only observed pre-midnight
  time can be charged. An ambiguous clock transition or callback gap over
  two seconds leaves that interval uncharged. A process exit can lose
  the last uncheckpointed interval. Reconnection requires a fresh signal.
- Android accessibility must be enabled for blocking. Input methods, system
  settings, telephony and selected essential apps are excluded. There is no
  in-app disable or removal path after setup.
- SQLite migrates to version 6 in place. This stage uses the Java app and
  the existing local database, Gradle workflow and signing identity.

## Build status

[GitHub Actions run 14](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48473429316) passed automated tests and Android lint.
The APK certificate matches Stage 8. [Download the signed APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48473429316/artifacts/16367182037).
Installation, protection, timing, interruptions and actual midnight rollover
on the Samsung still need phone verification. The automated suite exercised
covered-app debit, overlapping observations, session replacement, a simulated
UK midnight and DST, insufficient funds, duplicate requests, atomic rollback
and migration of paid Chrome time.

The Samsung setup and restriction selection were confirmed. Build 12 refreshes connection status while the dashboard is visible and checks each time request on tap. If disconnected it opens a recovery dialog. Phone timing and expiry verification remains pending.
