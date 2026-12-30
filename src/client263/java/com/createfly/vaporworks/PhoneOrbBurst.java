package com.createfly.vaporworks;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/** Offline arcade rules. The aiming guide and the moving orb use the same collision calculation. */
public final class PhoneOrbBurst {
    public static final double HALF_WIDTH = 2.55, HALF_DEPTH = 3.35, LAUNCH_Z = -2.72;
    public static final double SHOT_RADIUS = .185, TARGET_RADIUS = .30;
    public static final int BURST_TICKS = 13;
    private static final double WALL = HALF_WIDTH - SHOT_RADIUS, FAR_EDGE = HALF_DEPTH - SHOT_RADIUS;
    private static final double SPEED_PER_TICK = .79, REACH = SHOT_RADIUS + TARGET_RADIUS;
    private static final double BLAST_RANGE = 1.16;
    private static final int[][] WAVES = {
            {0b01110, 0b10101, 0b11011},
            {0b10001, 0b01110, 0b11111},
            {0b10101, 0b11011, 0b01110, 0b10001},
            {0b01110, 0b11011, 0b10101, 0b11111}
    };

    public record Point(double x, double z) {}
    public record Target(Point position, int color, boolean charged) {}
    public record Burst(Target target, int started) {}

    private record Shot(Point position, double vx, double vz) {
        Point at(double distance) {
            return new Point(position.x + vx * distance, position.z + vz * distance);
        }

        Shot at(Point point, boolean rebound) {
            return new Shot(point, rebound ? -vx : vx, vz);
        }
    }

    private record Contact(double distance, Target target, boolean rebound) {}

    private final Random random;
    private final List<Target> targets = new ArrayList<>();
    private final List<Burst> bursts = new ArrayList<>();
    private Shot shot, previousShot;
    private long frameAt;
    private double angle, yaw, pitch = 1.15;
    private int tick, wave, ammo, score;

    public PhoneOrbBurst(Random random) {
        this.random = random;
        nextWave();
    }

    public void aim(double x, double z) { aimAngle(Math.atan2(x, Math.max(.18, z - LAUNCH_Z))); }
    public void steer(double delta) { aimAngle(angle + delta); }

    private void aimAngle(double value) { angle = Math.clamp(value, -1.18, 1.18); }

    public void orbit(double horizontal, double vertical) {
        yaw = Math.clamp(yaw + horizontal, -.68, .68);
        pitch = Math.clamp(pitch + vertical, .86, 1.38);
    }

    public double angle() { return angle; }
    public double yaw() { return yaw; }
    public double pitch() { return pitch; }
    public int wave() { return wave; }
    public int score() { return score; }
    public int ammo() { return ammo; }
    public boolean over() { return ammo == 0 && shot == null && !targets.isEmpty() && bursts.isEmpty(); }
    public List<Target> targets() { return List.copyOf(targets); }
    public List<Burst> bursts() { return List.copyOf(bursts); }
    public boolean flying() { return shot != null; }
    public boolean canFire() { return !flying() && ammo > 0 && !targets.isEmpty(); }

    public boolean fire() {
        if (!canFire()) return false;
        shot = launch();
        previousShot = null;
        frameAt = System.nanoTime();
        ammo--;
        return true;
    }

    public double fraction(boolean frozen) {
        return frozen ? 1 : Math.clamp((System.nanoTime() - frameAt) / 50_000_000.0, 0, 1);
    }

    public Point projectile(double fraction) {
        if (shot == null) return null;
        if (previousShot == null || fraction >= 1) return shot.position;
        var point = previousShot.at(SPEED_PER_TICK * fraction);
        if (Math.abs(point.x) <= WALL) return point;
        return new Point(2 * Math.copySign(WALL, point.x) - point.x, point.z);
    }

    public double age(Burst burst, double fraction) {
        return Math.clamp((tick - burst.started + fraction) / BURST_TICKS, 0, 1);
    }

    public List<Point> guide() {
        if (!canFire()) return List.of();
        var ray = launch();
        var path = new ArrayList<Point>();
        path.add(ray.position);
        Contact contact;
        do {
            contact = trace(ray);
            var point = ray.at(contact.distance);
            path.add(point);
            ray = ray.at(point, true);
        } while (contact.rebound);
        return path;
    }

    public void tick() {
        tick++;
        frameAt = System.nanoTime();
        bursts.removeIf(burst -> tick - burst.started >= BURST_TICKS);
        if (targets.isEmpty() && bursts.isEmpty()) nextWave();
        if (shot == null) return;
        previousShot = shot;
        double remaining = SPEED_PER_TICK;
        while (remaining > .00001) {
            var contact = trace(shot);
            if (contact.distance > remaining) {
                shot = shot.at(shot.at(remaining), false);
                return;
            }
            if (!contact.rebound) {
                shot = null;
                if (contact.target != null) pop(contact.target);
                return;
            }
            shot = shot.at(shot.at(contact.distance), true);
            remaining -= contact.distance;
        }
    }

    private Shot launch() {
        return new Shot(new Point(0, LAUNCH_Z), Math.sin(angle), Math.cos(angle));
    }

    private Contact trace(Shot ray) {
        var point = ray.position;
        double side = ray.vx == 0 ? Double.POSITIVE_INFINITY : (Math.copySign(WALL, ray.vx) - point.x) / ray.vx;
        double end = (FAR_EDGE - point.z) / ray.vz;
        double nearest = Math.min(side, end);
        Target hit = null;
        for (var target : targets) {
            double dx = target.position.x - point.x, dz = target.position.z - point.z;
            double along = dx * ray.vx + dz * ray.vz;
            double across = dx * ray.vz - dz * ray.vx;
            if (along < 0 || Math.abs(across) > REACH) continue;
            double entry = Math.max(0, along - Math.sqrt(REACH * REACH - across * across));
            if (entry >= nearest) continue;
            nearest = entry;
            hit = target;
        }
        return new Contact(nearest, hit, hit == null && side < end);
    }

    private void pop(Target target) {
        var chain = new ArrayList<Target>();
        chain.add(target);
        targets.remove(target);
        for (int i = 0; i < chain.size(); i++) {
            var popped = chain.get(i);
            bursts.add(new Burst(popped, tick));
            if (!popped.charged) continue;
            for (Iterator<Target> rest = targets.iterator(); rest.hasNext();) {
                var nearby = rest.next();
                if (Math.hypot(nearby.position.x - popped.position.x, nearby.position.z - popped.position.z) > BLAST_RANGE) continue;
                rest.remove();
                chain.add(nearby);
            }
        }
        score += chain.size() * 100 + (chain.size() - 1) * 50;
    }

    private void nextWave() {
        int[] rows = WAVES[wave == 0 ? 0 : 1 + (wave - 1) % (WAVES.length - 1)];
        wave++;
        for (int row = 0; row < rows.length; row++) {
            for (int col = 0; col < 5; col++) {
                if ((rows[row] & 1 << col) == 0) continue;
                boolean charged = col == 2 && (row < 2 || row == rows.length - 1);
                targets.add(new Target(new Point((col - 2) * .84, .10 + row * .79), random.nextInt(4), charged));
            }
        }
        ammo = targets.size() + 1 - Math.min(3, wave - 1);
    }
}
