package com.ipdeon.sizechart.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

@Component
public class DailyQuota {
    private final Clock clock;
    private LocalDate day;
    private final Map<Long, Integer> counts = new HashMap<>();

    public DailyQuota() {
        this(Clock.systemUTC());
    }

    DailyQuota(Clock clock) {
        this.clock = clock.withZone(ZoneId.of("Asia/Seoul"));
    }

    public synchronized void forget(long memberId) {
        counts.remove(memberId);
    }

    public synchronized void reserve(long memberId) {
        var today = LocalDate.now(clock);
        if (!today.equals(day)) {
            counts.clear();
            day = today;
        }
        int count = counts.getOrDefault(memberId, 0);
        if (count >= 20) throw new Exceeded();
        counts.put(memberId, count + 1);
    }

    public static class Exceeded extends RuntimeException {}
}
