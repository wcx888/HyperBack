package dev.hyperback.gestures;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;

final class RearDisplayRules {
    static final String MASTER = "rear_display_enabled";
    static final String SMART = "rear_flip_aod"; // Reuse the user's existing switch.
    static final String FLIP = "rear_quick_flip";
    static final String FLIP_BACK_OFF = "rear_flip_back_off";
    static final String RULE = "rear_display_rule";
    static final String START = "rear_display_start";
    static final String END = "rear_display_end";
    static final int ALL_DAY = 0, DND = 1, SCHEDULE = 2;
    static final int DEFAULT_START = 22 * 60, DEFAULT_END = 7 * 60;

    static int minute(int value) { return Math.max(0,Math.min(1439,value)); }

    static boolean inWindow(int now,int start,int end) {
        if (start < end) return now >= start && now < end;
        return start > end && (now >= start || now < end);
    }

    static long nextBoundary(ZonedDateTime now,int start,int end) {
        LocalDate today = now.toLocalDate();
        var zone = now.getZone();
        var rules = zone.getRules();
        long current = now.toInstant().toEpochMilli();
        long earliest = Long.MAX_VALUE;
        for (int boundary : new int[]{start,end}) {
            for (int day = 0; day <= 1; day++) {
                var local = today.plusDays(day).atTime(LocalTime.of(boundary / 60,boundary % 60));
                var offsets = rules.getValidOffsets(local);
                for (var offset : offsets) {
                    long time = local.toInstant(offset).toEpochMilli();
                    if (time > current) earliest = Math.min(earliest,time);
                }
                if (offsets.isEmpty()) {
                    long time = local.atZone(zone).toInstant().toEpochMilli();
                    if (time > current) earliest = Math.min(earliest,time);
                }
            }
        }
        var transition = rules.nextTransition(now.toInstant());
        return transition == null ? earliest : Math.min(earliest,transition.getInstant().toEpochMilli());
    }
}
