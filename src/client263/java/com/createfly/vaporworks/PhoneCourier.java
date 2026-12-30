package com.createfly.vaporworks;

import java.util.ArrayList;
import java.util.Random;

/** A seeded three-lane course with obstacles that can be jumped or slid under. */
public final class PhoneCourier {
    public static final int LANES = 3;
    public static final int VISIBLE_WAVES = 4;
    public static final double WAVE_SPACING = 10;
    public static final double VAN_LENGTH = 3.2, VAN_ROOF = 1.12;
    public enum Hazard { NONE, CRATE, BARRIER, VAN }
    public record Wave(int parcelLane, Hazard left, Hazard middle, Hazard right) {
        public Hazard at(int lane) { return switch (lane) { case 0 -> left; case 1 -> middle; default -> right; }; }
    }
    public record Motion(double lane, double height, double progress, double distance, boolean sliding) {}

    private final Random random;
    private final ArrayList<Wave> waves = new ArrayList<>(VISIBLE_WAVES);
    private Wave departed;
    private int lane = 1;
    private int passed, generated, slide;
    private double progress, previousProgress;
    private double position = 1, previousPosition = 1;
    private double height, previousHeight, velocity, floor;
    private long updatedAt;
    private int score;
    private boolean started;
    private boolean crashed;

    PhoneCourier(Random random) {
        this.random = random;
        for (int i = 0; i < VISIBLE_WAVES; i++) waves.add(nextWave());
    }

    public int lane() { return lane; }
    public boolean started() { return started; }
    public boolean crashed() { return crashed; }
    public int score() { return score; }
    public Wave wave(int offset) { return waves.get(offset); }
    public Wave departedWave() { return departed; }
    public double floor() { return floor; }
    public int parcelLane() { return wave(0).parcelLane(); }
    public boolean blocked(int column) { return wave(0).at(column) != Hazard.NONE; }
    public void start() { if (!crashed) started = true; }

    public void steer(int selected) {
        if (crashed) return;
        lane = Math.clamp(selected, 0, LANES - 1);
        start();
    }

    public void jump() {
        start();
        if (height == floor && !crashed) {
            slide = 0;
            velocity = .278;
        }
    }

    public void slide() {
        start();
        if (crashed) return;
        if (height == floor) slide = 14;
        else velocity = Math.min(velocity, -.24);
    }

    void tick() {
        if (!started || crashed) return;
        updatedAt = System.nanoTime();
        previousPosition = position;
        position += (lane - position) * .46;
        previousHeight = height;
        previousProgress = progress;
        progress += Math.min(.064, .028 + passed * .0012);
        int currentLane = (int) Math.round(position);
        double depth = (1 - progress) * WAVE_SPACING;
        boolean onVehicle = depth > 0 && depth <= VAN_LENGTH && wave(0).at(currentLane) == Hazard.VAN;
        double nextHeight = height + velocity;
        if (onVehicle && Math.max(height, nextHeight) < VAN_ROOF) {
            crashed = true;
            return;
        }
        floor = onVehicle ? VAN_ROOF : 0;
        height = Math.max(floor, nextHeight);
        velocity = nextHeight <= floor ? 0 : velocity - .030;
        if (progress >= 1) {
            crashed = switch (wave(0).at(currentLane)) {
                case CRATE -> height < .48;
                case BARRIER -> slide == 0 || height > .08;
                case VAN, NONE -> false;
            };
            if (crashed) progress = 1;
            else {
                score += currentLane == parcelLane() ? 3 : 1;
                departed = waves.removeFirst();
                waves.add(nextWave());
                passed++;
                progress -= 1;
                previousProgress -= 1;
            }
        }
        slide = Math.max(0, slide - 1);
    }

    public Motion motion(boolean paused) {
        double fraction = paused || crashed ? 1 : Math.clamp((System.nanoTime() - updatedAt) / 50_000_000.0, 0, 1);
        double depth = previousProgress + (progress - previousProgress) * fraction;
        return new Motion(previousPosition + (position - previousPosition) * fraction,
                previousHeight + (height - previousHeight) * fraction, depth, passed + depth, slide > 0);
    }

    public double progress(boolean paused) { return Math.max(0, motion(paused).progress()); }

    private Wave nextWave() {
        int index = generated++;
        int parcel = random.nextInt(LANES);
        int first = (parcel + 1 + random.nextInt(LANES - 1)) % LANES;
        var hazards = new Hazard[]{Hazard.NONE, Hazard.NONE, Hazard.NONE};
        hazards[first] = index == 0 ? Hazard.CRATE : Hazard.values()[1 + random.nextInt(3)];
        if (index >= 3) hazards[3 - first - parcel] = Hazard.values()[1 + random.nextInt(3)];
        return new Wave(parcel, hazards[0], hazards[1], hazards[2]);
    }
}
