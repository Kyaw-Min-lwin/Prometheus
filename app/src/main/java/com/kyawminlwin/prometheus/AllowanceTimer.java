package com.kyawminlwin.prometheus;

final class AllowanceTimer {
    static final long TRIAL_MS = 120_000;

    private long remainingMs;
    private long runningSinceMs = -1;

    AllowanceTimer(long remainingMs) {
        this.remainingMs = Math.max(0, Math.min(remainingMs, TRIAL_MS));
    }

    long remainingMs() {
        return remainingMs;
    }

    boolean isRunning() {
        return runningSinceMs >= 0;
    }

    void resume(long nowMs) {
        if (!isRunning() && remainingMs > 0) {
            runningSinceMs = nowMs;
        }
    }

    void checkpoint(long nowMs) {
        if (isRunning() && nowMs > runningSinceMs) {
            remainingMs = Math.max(0, remainingMs - (nowMs - runningSinceMs));
            runningSinceMs = remainingMs == 0 ? -1 : nowMs;
        }
    }

    void pause(long nowMs) {
        checkpoint(nowMs);
        suspend();
    }

    void suspend() {
        runningSinceMs = -1;
    }
}
