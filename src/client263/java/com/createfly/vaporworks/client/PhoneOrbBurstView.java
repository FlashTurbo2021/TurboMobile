package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PhoneOrbBurst;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Quaternionf;

final class PhoneOrbBurstView {
    private static final PhoneArcadeScene SCENE = new PhoneArcadeScene("orb_burst");
    private static final double ORB_HEIGHT = .34;
    private static final int PLATE = 0xff283a57, ICE = 0xff9bf6f1, CHARGE = 0xffffce7b;
    private static final int[] COLORS = {0xff5dcee1, 0xffff6e96, 0xffa587f7, 0xff81d7ac};
    private static final int[] HIGHLIGHTS = {0xffc7fbff, 0xffffbae2, 0xffdcc6ff, 0xffd7ffe9};

    static void aim(PhoneOrbBurst game, PhoneArcadeInput.Bounds bounds, double x, double y) {
        double u = Math.clamp((x - bounds.x()) / bounds.width(), 0, 1);
        double v = Math.clamp((y - bounds.y()) / bounds.height(), 0, 1);
        var spot = PhoneArcadeScene.pointOnBoard(u, v, ORB_HEIGHT, game.pitch(), game.yaw(), cameraDistance(game));
        game.aim(spot.x, spot.z);
    }

    static void draw(GuiGraphicsExtractor graphics, PhoneArcadeInput.Bounds bounds, PhoneOrbBurst game, boolean frozen) {
        double pitch = game.pitch();
        double distance = cameraDistance(game);
        SCENE.start(0, (float)(Math.sin(pitch) * distance), (float)(-Math.cos(pitch) * distance),
                pitch, 0xff121b36, 0xff1d2b50, 0xff151f39);
        SCENE.sun(224, 275, 243, 0xff293a65);
        SCENE.rotateBoard(game.yaw());
        arena();
        trajectory(game);
        double fraction = game.fraction(frozen);
        for (var target : game.targets()) {
            double x = target.position().x(), z = target.position().z();
            int color = COLORS[target.color()];
            SCENE.cylinder(x, .006, z, .24, .014, 0xff25354b);
            if (target.charged()) SCENE.ring(x, .022, z, .33, .38, CHARGE);
            SCENE.sphere(x, ORB_HEIGHT, z, PhoneOrbBurst.TARGET_RADIUS, new Quaternionf().rotateZ((float)(x * .35 + .48)),
                    target.charged() ? CHARGE : color, target.charged() ? 0xfffff1c8 : HIGHLIGHTS[target.color()]);
        }
        for (var burst : game.bursts()) explosion(burst.target(), game.age(burst, fraction));
        launcher(game, fraction);
        SCENE.draw(graphics, bounds);
    }

    private static double cameraDistance(PhoneOrbBurst game) {
        // Ease the camera back as the arena turns to keep the near corners in view.
        double rotation = Math.min(Math.PI / 2, 2.5 * Math.abs(game.yaw()));
        return 7.7 + 1.65 * Math.sin(rotation);
    }

    private static void arena() {
        double w = PhoneOrbBurst.HALF_WIDTH, h = PhoneOrbBurst.HALF_DEPTH;
        SCENE.box(0, -.38, 0, 2 * w + .42, .20, 2 * h + .42, 0xff161f36);
        SCENE.box(0, -.18, 0, 2 * w + .25, .16, 2 * h + .25, PLATE);
        for (int row = 0; row < 8; row++) {
            double z = -h + row * h / 4;
            SCENE.ground(-w, 0, z, w, z + h / 4, (row & 1) == 0 ? 0xff334462 : 0xff2e3e5a);
            SCENE.ground(-w, .005, z, w, z + .016, 0xff516180);
        }
        for (int col = -2; col <= 2; col++) {
            double x = col * .84;
            SCENE.ground(x - .009, .004, -h, x + .009, h, 0xff516180);
        }
        for (int side : new int[]{-1, 1}) {
            SCENE.box(w * side, 0, 0, .15, .24, 2 * h + .16, 0xff528a9e);
            SCENE.box(w * side, .241, 0, .058, .026, 2 * h + .14, ICE);
            for (double z : new double[]{-2.7, -.9, .9, 2.7}) {
                SCENE.box(w * side, -.12, z, .30, .30, .19, PLATE);
            }
        }
        SCENE.box(0, 0, h, 2 * w + .14, .16, .15, 0xff755f9b);
        SCENE.box(0, .161, h, 2 * w + .05, .025, .055, 0xffbda4ed);
    }

    private static void trajectory(PhoneOrbBurst game) {
        var points = game.guide();
        for (int i = 1; i < points.size(); i++) {
            var from = points.get(i - 1);
            var to = points.get(i);
            double dx = to.x() - from.x(), dz = to.z() - from.z();
            double length = Math.hypot(dx, dz);
            for (double step = .32; step < length - .08; step += .30) {
                double f = step / length;
                SCENE.box(from.x() + dx * f, ORB_HEIGHT, from.z() + dz * f, .056, .025, .056, ICE);
            }
            if (i < points.size() - 1) SCENE.ring(to.x(), .015, to.z(), .09, .12, ICE);
        }
    }

    private static void launcher(PhoneOrbBurst game, double fraction) {
        double z = PhoneOrbBurst.LAUNCH_Z;
        SCENE.cylinder(0, .01, z, .37, .13, 0xff1c2a48);
        SCENE.ring(0, .147, z, .306, .355, ICE);
        double angle = game.angle();
        SCENE.sphere(Math.sin(angle) * .32, .20, z + Math.cos(angle) * .32, .082, null, ICE, 0xffd9fffa);
        var active = game.projectile(fraction);
        if (active == null && !game.canFire()) return;
        double x = active == null ? 0 : active.x(), depth = active == null ? z : active.z();
        SCENE.sphere(x, ORB_HEIGHT, depth, PhoneOrbBurst.SHOT_RADIUS, null, 0xff51eccc, 0xffe6fff6);
    }

    private static void explosion(PhoneOrbBurst.Target target, double age) {
        double x = target.position().x(), z = target.position().z();
        double travel = 1 - (1 - age) * (1 - age);
        double radius = .11 + travel * (target.charged() ? .79 : .45);
        int color = target.charged() ? CHARGE : HIGHLIGHTS[target.color()];
        SCENE.ring(x, .027, z, radius * .9, radius, color);
        for (int i = 0; i < 10; i++) {
            double direction = i * Math.TAU / 10 + x;
            double range = radius * (.66 + (i % 3) * .22);
            double height = .16 + Math.sin(age * Math.PI) * (.18 + .10 * (i % 4));
            double size = (.10 + .033 * (i % 3)) * (1 - age);
            SCENE.box(x + Math.cos(direction) * range, height, z + Math.sin(direction) * range,
                    size, size, size, i % 2 == 0 ? color : COLORS[target.color()]);
        }
    }

    private PhoneOrbBurstView() {}
}
