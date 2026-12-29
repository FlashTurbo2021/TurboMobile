package com.createfly.vaporworks;

import org.joml.Quaternionf;
import org.joml.Quaternionfc;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Fixed-step gravity and elastic collisions on a rotatable marble tray. */
public final class PhoneMarbles {
    public static final double HALF_WIDTH = 2.45, HALF_DEPTH = 2.8, RADIUS = .24;
    public static final double GOAL_X = 0, GOAL_Z = -2.02;
    private static final double STEP = 1.0 / 100, MAX_TILT = .35, RESTITUTION = .66;
    public record Peg(double x, double z, double radius) {}

    public static final class Marble {
        private double x, z, vx, vz, previousX, previousZ;
        private final Quaternionf roll = new Quaternionf();
        private final Quaternionf stepRotation = new Quaternionf();
        private final int color;
        private boolean home;

        private Marble(double x, double z, int color) {
            this.x = previousX = x;
            this.z = previousZ = z;
            this.color = color;
        }

        public double x(double fraction) { return previousX + (x - previousX) * fraction; }
        public double z(double fraction) { return previousZ + (z - previousZ) * fraction; }
        public int color() { return color; }
        public Quaternionfc roll() { return roll; }
        public boolean home() { return home; }
    }

    private final List<Marble> marbles;
    private final List<Peg> pegs;
    private double targetX, targetZ, tiltX, tiltZ;
    private double yaw = -.15, viewPitch = .89;
    private long updatedAt;
    private int score;

    PhoneMarbles(Random random) {
        marbles = List.of(new Marble(-1.06, 1.98, 0), new Marble(0, 2.02, 1), new Marble(1.06, 1.98, 2));
        var layout = new ArrayList<Peg>();
        layout.add(new Peg(-1.17, .87, .33));
        layout.add(new Peg(1.17, .87, .33));
        layout.add(new Peg(random.nextDouble(-.24, .24), -.04, .40));
        layout.add(new Peg(-1.4, -.94, .42));
        layout.add(new Peg(1.4, -.94, .42));
        pegs = List.copyOf(layout);
    }

    public List<Marble> marbles() { return marbles; }
    public List<Peg> pegs() { return pegs; }
    public int score() { return score; }
    public boolean won() { return score == marbles.size(); }
    public double tiltX() { return tiltX; }
    public double tiltZ() { return tiltZ; }
    public double yaw() { return yaw; }
    public double viewPitch() { return viewPitch; }

    public double fraction(boolean stopped) {
        return stopped || updatedAt == 0 ? 1 : Math.clamp((System.nanoTime() - updatedAt) / 50_000_000.0, 0, 1);
    }

    public void tilt(double screenX, double screenY) {
        double length = Math.max(1, Math.hypot(screenX, screenY));
        double cos = Math.cos(yaw), sin = Math.sin(yaw);
        targetX = (screenX * cos + screenY * sin) * MAX_TILT / length;
        targetZ = (screenX * sin - screenY * cos) * MAX_TILT / length;
    }

    public void orbit(double dx, double dy) {
        yaw = Math.IEEEremainder(yaw + dx, Math.TAU);
        viewPitch = Math.clamp(viewPitch + dy, .52, 1.26);
    }

    void tick() {
        updatedAt = System.nanoTime();
        tiltX += (targetX - tiltX) * .28;
        tiltZ += (targetZ - tiltZ) * .28;
        for (var ball : marbles) {
            ball.previousX = ball.x;
            ball.previousZ = ball.z;
        }
        for (int step = 0; step < 5; step++) advance();
    }

    private void advance() {
        for (var ball : marbles) {
            if (ball.home) continue;
            ball.vx = (ball.vx + Math.sin(tiltX) * 9.81 * STEP) * .987;
            ball.vz = (ball.vz + Math.sin(tiltZ) * 9.81 * STEP) * .987;
            double dx = ball.vx * STEP, dz = ball.vz * STEP;
            ball.x += dx;
            ball.z += dz;
            double travel = Math.hypot(dx, dz);
            if (travel > 1e-6) ball.roll.premul(ball.stepRotation.rotationAxis((float) (travel / RADIUS),
                    (float) (dz / travel), 0, (float) (-dx / travel))).normalize();
            walls(ball);
            for (var peg : pegs) contact(ball, peg.x, peg.z, peg.radius, null);
            if (Math.hypot(ball.x - GOAL_X, ball.z - GOAL_Z) < .44) {
                ball.home = true;
                score++;
            }
        }
        for (int i = 0; i < marbles.size(); i++) {
            var a = marbles.get(i);
            if (a.home) continue;
            for (int j = i + 1; j < marbles.size(); j++) {
                var b = marbles.get(j);
                if (!b.home) contact(a, b.x, b.z, RADIUS, b);
            }
            walls(a);
        }
    }

    private static void walls(Marble ball) {
        double x = Math.clamp(ball.x, -HALF_WIDTH + RADIUS, HALF_WIDTH - RADIUS);
        double z = Math.clamp(ball.z, -HALF_DEPTH + RADIUS, HALF_DEPTH - RADIUS);
        if (x != ball.x && ball.vx * ball.x > 0) ball.vx *= -RESTITUTION;
        if (z != ball.z && ball.vz * ball.z > 0) ball.vz *= -RESTITUTION;
        ball.x = x;
        ball.z = z;
    }

    private static void contact(Marble a, double x, double z, double radius, Marble b) {
        double dx = a.x - x, dz = a.z - z, distance = Math.hypot(dx, dz), overlap = radius + RADIUS - distance;
        if (overlap <= 0) return;
        double nx = distance < 1e-7 ? 1 : dx / distance, nz = distance < 1e-7 ? 0 : dz / distance;
        double massShare = b == null ? 1 : .5;
        double impulse = Math.max(0, -(1 + RESTITUTION) * ((a.vx - (b == null ? 0 : b.vx)) * nx
                + (a.vz - (b == null ? 0 : b.vz)) * nz)) * massShare;
        a.x += nx * overlap * massShare;
        a.z += nz * overlap * massShare;
        a.vx += nx * impulse;
        a.vz += nz * impulse;
        if (b != null) {
            b.x -= nx * overlap * massShare;
            b.z -= nz * overlap * massShare;
            b.vx -= nx * impulse;
            b.vz -= nz * impulse;
            walls(b);
        }
    }
}
