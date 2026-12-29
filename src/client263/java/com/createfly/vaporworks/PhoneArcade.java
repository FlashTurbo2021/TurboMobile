package com.createfly.vaporworks;

import java.util.Random;

/** Flight and gate collisions for the solo swift game. */
final class PhoneArcade {
    private PhoneArcade() {}

    static void flap(PhoneGame game) {
        game.birdStarted = true;
        game.birdVelocity = -.046;
    }

    static double nextGap(Random random) { return .28 + random.nextDouble() * .44; }

    static void birdTick(PhoneGame game, Random random) {
        if (!game.birdStarted) return;
        game.birdPreviousY = game.birdY;
        game.gatePreviousX = game.gateX;
        game.birdFrameAt = System.nanoTime();
        game.birdVelocity += .0055;
        game.birdY += game.birdVelocity;
        double speed = .022 + Math.min(.013, game.score * .00065);
        game.gateX -= speed;
        if (game.birdY < .055 || game.birdY > .945
                || game.gateX < .285 && game.gateX + .16 > .185
                && Math.abs(game.birdY-game.gateY) > .155) {
            game.over = true;
            return;
        }
        if (game.gatePreviousX + .16 >= .185 && game.gateX + .16 < .185) game.score++;
        if (game.gateX < -.16) {
            game.gatePreviousX += 1.16;
            game.gateX += 1.16;
            game.gateY = game.nextGateY;
            game.nextGateY = nextGap(random);
        }
    }
}
