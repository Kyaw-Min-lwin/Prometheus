package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;

public final class AllowanceTimerTest {
    @Test
    public void countsOnlyCombinedActiveIntervals() {
        AllowanceTimer allowance = new AllowanceTimer(AllowanceTimer.TRIAL_MS);
        allowance.resume(1000);
        allowance.resume(20_000);
        allowance.pause(31_000);
        allowance.checkpoint(90_000);
        assertEquals(90_000, allowance.remainingMs());

        allowance.resume(91_000);
        allowance.checkpoint(131_000);
        assertEquals(50_000, allowance.remainingMs());
        allowance.pause(141_000);
        assertEquals(40_000, allowance.remainingMs());
        assertFalse(allowance.isRunning());
    }

    @Test
    public void expiresAtZeroAndCannotRestartWithoutNewAllowance() {
        AllowanceTimer allowance = new AllowanceTimer(1500);
        allowance.resume(10);
        allowance.checkpoint(1010);
        assertEquals(500, allowance.remainingMs());
        allowance.checkpoint(1510);
        allowance.resume(1511);
        assertEquals(0, allowance.remainingMs());
        assertFalse(allowance.isRunning());
    }

    @Test
    public void suspendingAndReloadingDoesNotDebitUnobservedTime() {
        AllowanceTimer allowance = new AllowanceTimer(10_000);
        allowance.resume(100);
        allowance.checkpoint(1100);
        allowance.suspend();
        allowance.checkpoint(10_000);
        AllowanceTimer restored = new AllowanceTimer(allowance.remainingMs());
        restored.checkpoint(100_000);
        assertEquals(9000, restored.remainingMs());
        assertFalse(restored.isRunning());
    }
}
