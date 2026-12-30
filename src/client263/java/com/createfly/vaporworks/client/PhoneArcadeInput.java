package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PhoneGame;

/** Phone-local pointer gestures, independent of the scale and rotation of the handset. */
final class PhoneArcadeInput {
    record Bounds(int x, int y, int width, int height) {
        boolean contains(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    private PhoneGame game;
    private Bounds bounds;
    private double startX, startY, lastX, lastY;
    private int button;
    private boolean orbit, swiped;

    static Bounds bounds(int left, int top, int width, int height) {
        int fieldWidth = Math.min(224, width - 24);
        return new Bounds(left + (width - fieldWidth) / 2, top + 92, fieldWidth, Math.max(1, Math.min(284, height - 157)));
    }

    static boolean supports(PhoneGame game) {
        return game.kind == PhoneGame.Kind.COURIER || game.kind == PhoneGame.Kind.BIRD || game.kind == PhoneGame.Kind.ORB_BURST;
    }

    boolean press(PhoneGame session, Bounds field, int pointerButton, double x, double y, boolean orbitMode) {
        if (!supports(session) || !field.contains(x, y)) return false;
        if (game != null) return true;
        game = session;
        bounds = field;
        button = pointerButton;
        startX = lastX = x;
        startY = lastY = y;
        swiped = false;
        orbit = orbitMode;
        if (session.kind == PhoneGame.Kind.BIRD) session.key(32);
        if (session.orbBurst != null && !orbit) PhoneOrbBurstView.aim(session.orbBurst, field, x, y);
        return true;
    }

    boolean drag(int pointerButton, double x, double y) {
        if (game == null || button != pointerButton) return false;
        if (!game.paused && !game.over) {
            double dx = x - startX, dy = y - startY;
            if (game.courier != null && !swiped && Math.max(Math.abs(dx), Math.abs(dy)) >= 15) {
                if (Math.abs(dx) >= Math.abs(dy)) game.courier.steer(game.courier.lane() + (dx > 0 ? 1 : -1));
                else if (dy < 0) game.courier.jump();
                else game.courier.slide();
                swiped = true;
            }
            if (game.orbBurst != null) {
                if (orbit) game.orbBurst.orbit((x - lastX) * .011, (y - lastY) * .007);
                else PhoneOrbBurstView.aim(game.orbBurst, bounds, x, y);
            }
        }
        lastX = x;
        lastY = y;
        return true;
    }

    boolean release(int pointerButton, double x, double y) {
        if (!drag(pointerButton, x, y)) return false;
        if (game.courier != null && !swiped && !game.paused && !game.over && bounds.contains(x, y)) {
            if (!game.courier.started()) game.courier.start();
            else game.courier.steer(Math.clamp((int) ((x - bounds.x()) * 3 / bounds.width()), 0, 2));
        }
        if (game.orbBurst != null && !orbit && !game.paused && !game.over && bounds.contains(x, y)) {
            game.orbBurst.fire();
        }
        cancel();
        return true;
    }

    void cancel() {
        game = null;
    }
}
