package com.createfly.vaporworks;

import java.util.Random;

/** Three-lane hover courier. Mint parcels mark safe lanes between red debris. */
public final class PhoneCourier {
    public static final int LANES = 3;
    private final Random random;
    private int obstacles;
    private int parcelLane;
    private int lane = 1;
    private double progress;
    private double previousProgress;
    private long updatedAt;
    private int score;
    private boolean started;
    private boolean crashed;

    PhoneCourier(Random random) {
        this.random = random;
        nextWave();
    }

    public int lane() { return lane; }
    public boolean started() { return started; }
    public boolean crashed() { return crashed; }
    public int score() { return score; }
    public int parcelLane() { return parcelLane; }
    public boolean blocked(int column) { return (obstacles & 1 << column) != 0; }

    public void steer(int selected) {
        if (crashed) return;
        lane = Math.clamp(selected, 0, LANES - 1);
        started = true;
    }

    void tick() {
        if (!started || crashed) return;
        updatedAt = System.nanoTime();
        previousProgress = progress;
        progress = Math.min(1, progress + Math.min(.056, .025 + score * .00042));
        if (progress < 1) return;
        if (blocked(lane)) {
            crashed = true;
            return;
        }
        score += lane == parcelLane ? 3 : 1;
        nextWave();
    }

    public double progress(boolean paused) {
        double fraction = paused || crashed ? 1 : Math.clamp((System.nanoTime() - updatedAt) / 50_000_000.0, 0, 1);
        return previousProgress + (progress - previousProgress) * fraction;
    }

    private void nextWave() {
        parcelLane = random.nextInt(LANES);
        int first = (parcelLane + 1 + random.nextInt(LANES - 1)) % LANES;
        obstacles = score >= 9 ? ((1 << LANES) - 1) ^ (1 << parcelLane) : 1 << first;
        previousProgress = progress = 0;
    }
}
