package com.kyawminlwin.prometheus;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.time.ZonedDateTime;

public final class StageSixRulesTest {
    @Test
    public void overnightQuietHoursMoveDeliveryToTheMorning() {
        ZonedDateTime now = ZonedDateTime.parse("2026-12-09T21:00:00Z[Europe/London]");
        assertEquals(now.plusHours(10), ReminderSchedule.nextDaily(now, 23 * 60, 22 * 60, 7 * 60));
        assertEquals(now.plusHours(10), ReminderSchedule.nextDaily(now, 6 * 60, 22 * 60, 7 * 60));
        assertEquals(now.plusHours(2), ReminderSchedule.nextDaily(now, 23 * 60, 0, 0));
    }

    @Test
    public void gymDecisionAccountsForBothReportedAccuracyRadii() {
        assertEquals(GymProximity.Result.NEAR, GymProximity.assess(80, 30, 20));
        assertEquals(GymProximity.Result.UNCERTAIN, GymProximity.assess(120, 30, 20));
        assertEquals(GymProximity.Result.FAR, GymProximity.assess(210, 30, 20));
        assertEquals(GymProximity.Result.UNCERTAIN, GymProximity.assess(0, 70, 10));
    }
}
