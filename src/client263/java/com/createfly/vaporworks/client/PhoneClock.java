package com.createfly.vaporworks.client;

import java.util.Locale;
import java.util.function.LongSupplier;

final class PhoneClock {
    static final PhoneClock INSTANCE = new PhoneClock(System::nanoTime);
    private static final long SECOND = 1_000_000_000L;
    private static final int MAX_TIMER = 99 * 60 + 59;

    private final LongSupplier time;
    private int duration = 5 * 60;
    private long remaining = duration * SECOND;
    private long deadline;
    private boolean timerRunning;
    private boolean expired;
    private long stopwatchStart;
    private long stopwatchElapsed;
    private boolean stopwatchRunning;

    PhoneClock(LongSupplier time) {
        this.time = time;
    }

    void adjustTimer(int delta) {
        if (timerRunning) return;
        duration = Math.clamp(duration + delta, 1, MAX_TIMER);
        resetTimer();
    }

    void toggleTimer() {
        tick();
        if (timerRunning) {
            remaining = Math.max(0, deadline - time.getAsLong());
            timerRunning = false;
        } else {
            if (remaining == 0) remaining = duration * SECOND;
            deadline = time.getAsLong() + remaining;
            timerRunning = true;
            expired = false;
        }
    }

    void resetTimer() {
        timerRunning = false;
        expired = false;
        remaining = duration * SECOND;
    }

    void toggleStopwatch() {
        long now = time.getAsLong();
        if (stopwatchRunning) stopwatchElapsed += now - stopwatchStart;
        else stopwatchStart = now;
        stopwatchRunning = !stopwatchRunning;
    }

    void resetStopwatch() {
        stopwatchRunning = false;
        stopwatchElapsed = 0;
    }

    boolean tick() {
        if (!timerRunning || deadline - time.getAsLong() > 0) return false;
        timerRunning = false;
        remaining = 0;
        expired = true;
        return true;
    }

    boolean timerRunning() { return timerRunning; }
    boolean stopwatchRunning() { return stopwatchRunning; }
    boolean expired() { return expired; }

    String timerText() {
        long nanos = timerRunning ? Math.max(0, deadline - time.getAsLong()) : remaining;
        return minutes((nanos + SECOND - 1) / SECOND);
    }

    String stopwatchText() {
        long nanos = stopwatchElapsed + (stopwatchRunning ? time.getAsLong() - stopwatchStart : 0);
        return minutes(nanos / SECOND);
    }

    private static String minutes(long seconds) {
        return String.format(Locale.ROOT, "%02d:%02d", seconds / 60, seconds % 60);
    }

    String island() {
        if (expired) return "00:00";
        if (timerRunning) return timerText();
        return stopwatchRunning ? stopwatchText() : "";
    }

    static boolean hasIsland(String model) {
        return switch (model) {
            case "handset_001", "handset_004", "handset_005" -> true;
            default -> false;
        };
    }
}
