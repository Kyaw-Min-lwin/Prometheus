package com.kyawminlwin.prometheus;

import java.time.LocalTime;
import java.time.ZonedDateTime;

final class ReminderSchedule {
    private ReminderSchedule() {}

    static ZonedDateTime water(ZonedDateTime now, int minute, int start, int end, long last) {
        ZonedDateTime best=nextDaily(now,minute,start,end);
        for(int i=1;i<4 && minute+i*180<1440;i++) {
            ZonedDateTime slot=nextDaily(now,minute+i*180,start,end);
            if(slot.isBefore(best)) best=slot;
        }
        // A late alarm should shift the next slot by its delay, not skip a full three hours.
        if(last>0 && last<=now.toInstant().toEpochMilli()){
            ZonedDateTime limit=java.time.Instant.ofEpochMilli(last).atZone(now.getZone()).plusHours(3);
            if(limit.isAfter(best))best=afterQuiet(limit,start,end);
        }
        return best;
    }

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
