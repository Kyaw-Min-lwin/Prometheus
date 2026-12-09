# Prometheus Stage 3

Stage 2 passed on the Samsung Galaxy A32 5G. Chrome consumed allowance only
while in use and returned to Home at zero.

Stage 3 replaces the free grant with a points wallet. A Chrome purchase costs
10 points and grants two minutes of active use. The balance, ledger entry and
allowance are updated in one SQLite transaction. XP is stored separately and
is not spent. The **Add 10 test points** button provides development credit
until verified tasks supply it. Purchases are limited to one live allowance.

## Samsung test

1. Install the Stage 3 APK and turn on blocking. If the previous disposable
   debug signer prevents installation, uninstall Stage 2 first. Re-enable
   restricted settings and the accessibility service if required.
2. With zero points, tap **Unlock Chrome for 2 minutes**. Check that the app
   reports insufficient points, leaves the balance at zero and Chrome blocked.
3. Tap **Add 10 test points** twice. Purchase Chrome time once and check
   **10 points**, **0 XP** and **2:00** remaining. Check the activity history
   for two credits and one debit. The purchase is unavailable while time remains.
4. Use some Chrome time. Switch away and make sure it pauses. Reopen Prometheus
   after a device restart and check that your points, ledger and saved
   allowance survived. When Chrome is used up, verify it returns to Home and
   buying time is available again.

All points in this build are for testing. Configure a backed-up stable signer
before storing real plans or relying on in-place upgrades.

Stage 4 adds daily plan import and task-session tracking after the wallet and
purchase pass the phone test.

## Build status

[GitHub Actions run 5](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48228072062) built the APK, passed the timer and SQLite wallet
tests and Android lint, and verified the APK signature. [Download the Stage 3
APK ZIP](https://github.com/Kyaw-Min-lwin/Prometheus/actions/runs/48228072062/artifacts/16248561568). Kyaw confirmed all Stage 3 Samsung wallet and purchase checks passed.
See [Stage 4](STAGE_4.md) for daily plan import and task sessions.
