package com.createfly.vaporworks;

import java.util.Random;

/** Timed attempt on the course shared by two players. */
public final class PhoneArcadeRace {
    private static final int TIME_LIMIT = 45 * 20;
    private final PhoneGame player;
    private int ticks;
    private boolean started;

    public PhoneArcadeRace(int seed) {
        player = new PhoneGame(PhoneGame.Kind.COURIER, new Random(seed));
    }

    public PhoneGame player() { return player; }
    public int secondsLeft() { return (TIME_LIMIT - ticks + 19) / 20; }

    public void tick() {
        if (player.paused || player.over) return;
        player.tick();
        if (!started) started = player.courier.started();
        if (!started) return;
        if (++ticks == TIME_LIMIT) player.over = true;
    }
}
