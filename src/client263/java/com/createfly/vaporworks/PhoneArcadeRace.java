package com.createfly.vaporworks;

import java.util.Random;

/** One attempt on a shared course. The offline opponent goes through the same game simulation. */
public final class PhoneArcadeRace {
    private static final int TIME_LIMIT = 45 * 20;
    private final PhoneGame player;
    private final PhoneGame bot;
    private int ticks;
    private boolean started;

    public PhoneArcadeRace(int seed, boolean versusBot) {
        player = new PhoneGame(PhoneGame.Kind.COURIER, new Random(seed));
        bot = versusBot ? new PhoneGame(PhoneGame.Kind.COURIER, new Random(seed)) : null;
    }

    public PhoneGame player() { return player; }
    public boolean hasBot() { return bot != null; }
    public int botScore() { return bot == null ? 0 : bot.score; }
    public int secondsLeft() { return (TIME_LIMIT - ticks + 19) / 20; }

    public void tick() {
        if (player.paused || player.over) return;
        player.tick();
        if (!started) started = player.courier.started();
        if (!started) return;
        if (bot != null && !bot.over) {
            steerBot();
            bot.tick();
        }
        if (++ticks == TIME_LIMIT) player.over = true;
        if (bot != null && player.over) player.won = player.score > bot.score;
    }

    private void steerBot() {
        // The bot reacts near each obstacle and occasionally misses the delivery.
        if (!bot.courier.started() || bot.courier.progress(true) > .71) {
            int lane = bot.courier.parcelLane();
            if (bot.score < 9 && (bot.score + lane) % 4 == 0) {
                int alternate = (lane + 1) % PhoneCourier.LANES;
                if (!bot.courier.blocked(alternate)) lane = alternate;
            }
            bot.courier.steer(lane);
        }
    }
}
