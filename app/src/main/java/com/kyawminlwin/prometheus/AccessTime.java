package com.kyawminlwin.prometheus;

import java.time.Duration;
import java.time.ZonedDateTime;

final class AccessTime {
    private AccessTime() {}

    static long coveredMillis(long elapsed, ZonedDateTime start, ZonedDateTime now) {
        if (elapsed <= 0) {
            return 0;
        }
        if (start.toLocalDate().equals(now.toLocalDate())) {
            return elapsed;
        }
        long wall = Duration.between(start, now).toMillis();
        if (!start.getZone().equals(now.getZone()) || now.toLocalDate().isBefore(start.toLocalDate())
                || Math.abs(wall - elapsed) > 250) {
            // A clock or zone change made the boundary of the last interval uncertain.
            return 0;
        }
        long untilMidnight = Duration.between(start,
                start.toLocalDate().plusDays(1).atStartOfDay(start.getZone())).toMillis();
        return Math.max(0, Math.min(elapsed, untilMidnight));
    }
}
