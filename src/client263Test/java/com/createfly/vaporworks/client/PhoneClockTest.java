package com.createfly.vaporworks.client;

import java.util.concurrent.atomic.AtomicLong;

public final class PhoneClockTest {
    public static void run() {
        var time = new AtomicLong();
        var clock = new PhoneClock(time::get);
        check(clock.timerText().equals("05:00"), "default duration");
        clock.adjustTimer(-297);
        clock.toggleTimer();
        time.set(1_100_000_000L);
        check(clock.island().equals("00:02"), "round remaining time upward");
        clock.toggleTimer();
        time.addAndGet(5_000_000_000L);
        check(!clock.tick() && clock.timerText().equals("00:02"), "paused timer keeps remaining duration");
        clock.toggleStopwatch();
        clock.toggleTimer();
        time.addAndGet(2_000_000_000L);
        check(clock.tick() && !clock.tick(), "timer finishes once");
        check(clock.expired() && clock.island().equals("00:00"), "island shows elapsed timer");
        clock.resetTimer();
        check(clock.island().equals("00:02"), "running stopwatch takes over");
        clock.toggleStopwatch();
        check(clock.stopwatchText().equals("00:02") && clock.island().isEmpty(), "paused stopwatch");
        clock.resetStopwatch();
        check(clock.stopwatchText().equals("00:00"), "stopwatch reset");
        check(PhoneClock.hasIsland("handset_001") && !PhoneClock.hasIsland("handset_008"), "island model selection");
    }

    private static void check(boolean passed, String operation) {
        if (!passed) throw new AssertionError(operation);
    }
}
