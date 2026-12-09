package com.kyawminlwin.prometheus;

import java.time.LocalTime;
import java.time.ZonedDateTime;

final class ReminderSchedule {
    private ReminderSchedule() {}

    static ZonedDateTime nextDaily(ZonedDateTime now, int minute, int quietStart, int quietEnd) {
        LocalTime time = timeOfDay(minute);
        ZonedDateTime target = now.toLocalDate().atTime(time).atZone(now.getZone());
        if (!target.isAfter(now)) {
            target = now.toLocalDate().plusDays(1).atTime(time).atZone(now.getZone());
        }
        return afterQuiet(target, quietStart, quietEnd);
    }

    static ZonedDateTime afterQuiet(ZonedDateTime target, int start, int end) {
        if (start == end) {
            return target;
        }
        LocalTime local = target.toLocalTime();
        LocalTime begins = timeOfDay(start);
        LocalTime ends = timeOfDay(end);
        if (start < end && !local.isBefore(begins) && local.isBefore(ends)) {
            return target.toLocalDate().atTime(ends).atZone(target.getZone());
        }
        if (start > end && !local.isBefore(begins)) {
            return target.toLocalDate().plusDays(1).atTime(ends).atZone(target.getZone());
        }
        if (start > end && local.isBefore(ends)) {
            return target.toLocalDate().atTime(ends).atZone(target.getZone());
        }
        return target;
    }

    private static LocalTime timeOfDay(int minutes) {
        return LocalTime.of(minutes / 60, minutes % 60);
    }
}
