package com.createfly.vaporworks;

import java.util.Random;

/** One attempt on a shared course. The offline opponent goes through the same game simulation. */
public final class PhoneArcadeRace {
    private static final int TIME_LIMIT = 45 * 20;
    private final PhoneGame player;
    private final PhoneGame bot;
    private int ticks;
    private boolean started;

    public PhoneArcadeRace(PhoneGame.Kind kind, int seed, boolean versusBot) {
        if (kind != PhoneGame.Kind.BIRD && kind != PhoneGame.Kind.COURIER) {
            throw new IllegalArgumentException("Only race games are supported");
        }
        player = new PhoneGame(kind, new Random(seed));
        bot = versusBot ? new PhoneGame(kind, new Random(seed)) : null;
    }

    public PhoneGame player() { return player; }
    public boolean hasBot() { return bot != null; }
    public int botScore() { return bot == null ? 0 : bot.score; }
    public int secondsLeft() { return (TIME_LIMIT - ticks + 19) / 20; }

    public void tick() {
        if (player.paused || player.over) return;
        player.tick();
        if (!started) started = player.kind == PhoneGame.Kind.BIRD ? player.birdStarted : player.courier.started();
        if (!started) return;
        if (bot != null && !bot.over) {
            steerBot();
            bot.tick();
        }
        if (++ticks == TIME_LIMIT) player.over = true;
        if (bot != null && player.over) player.won = player.score > bot.score;
    }

    private void steerBot() {
        if (bot.kind == PhoneGame.Kind.COURIER) {
            // The bot reacts near each obstacle and occasionally misses the delivery.
            if (!bot.courier.started() || bot.courier.progress(true) > .71) {
                int lane = bot.courier.parcelLane();
                if (bot.score < 9 && (bot.score + lane) % 4 == 0) {
                    int alternate = (lane + 1) % PhoneCourier.LANES;
                    if (!bot.courier.blocked(alternate)) lane = alternate;
                }
                bot.courier.steer(lane);
            }
        } else {
            double target = bot.gateX > .68 || bot.gateX < .04 ? .52 : bot.gateY;
            if (!bot.birdStarted || bot.birdVelocity > 0 && bot.birdY > target + .07) PhoneArcade.flap(bot);
        }
    }
}
