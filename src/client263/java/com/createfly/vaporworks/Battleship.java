package com.createfly.vaporworks;

import java.util.ArrayList;
import java.util.Random;

/** Offline Battleship rules. The player and bot each get a private generated fleet. */
public final class Battleship {
    public static final int SIDE = 6;
    public static final int CELLS = SIDE * SIDE;
    public static final int SEA = 0, MISS = 1, HIT = 2, SHIP = 3, SUNK = 4;
    private static final int[] LENGTHS = {3, 2, 2, 1};
    private final Random random;
    private final Fleet player;
    private final Fleet bot;

    public Battleship() {
        this(new Random());
    }

    public Battleship(Random random) {
        this.random = random;
        player = new Fleet(random);
        bot = new Fleet(random);
    }

    public boolean fire(int cell) {
        if (finished() || !bot.fire(cell)) return false;
        if (!bot.lost()) player.fire(botTarget());
        return true;
    }

    public int player(int cell) { return player.view(cell, true); }
    public int opponent(int cell) { return bot.view(cell, false); }
    public boolean finished() { return player.lost() || bot.lost(); }
    public boolean won() { return bot.lost(); }

    private int botTarget() {
        var available = new ArrayList<Integer>();
        var hunt = new ArrayList<Integer>();
        for (int cell = 0; cell < CELLS; cell++) {
            if (player.shots[cell]) continue;
            available.add(cell);
            int row = cell / SIDE, col = cell % SIDE;
            if (row > 0 && player(cell - SIDE) == HIT || row < SIDE - 1 && player(cell + SIDE) == HIT
                    || col > 0 && player(cell - 1) == HIT || col < SIDE - 1 && player(cell + 1) == HIT) {
                hunt.add(cell);
            }
        }
        var targets = hunt.isEmpty() ? available : hunt;
        return targets.get(random.nextInt(targets.size()));
    }

    private static final class Fleet {
        final int[] ships = new int[CELLS];
        final boolean[] shots = new boolean[CELLS];
        final int[] intact = new int[LENGTHS.length];

        private record Placement(int start, int step) {}

        Fleet(Random random) {
            for (int ship = 0; ship < LENGTHS.length; ship++) {
                int length = LENGTHS[ship];
                var placements = new ArrayList<Placement>();
                for (int cell = 0; cell < CELLS; cell++) {
                    if (cell % SIDE + length <= SIDE && fits(cell, 1, length)) placements.add(new Placement(cell, 1));
                    if (length > 1 && cell / SIDE + length <= SIDE && fits(cell, SIDE, length)) {
                        placements.add(new Placement(cell, SIDE));
                    }
                }
                var selected = placements.get(random.nextInt(placements.size()));
                for (int part = 0; part < length; part++) ships[selected.start() + part * selected.step()] = ship + 1;
                intact[ship] = length;
            }
        }

        private boolean fits(int cell, int step, int length) {
            for (int part = 0; part < length; part++) if (ships[cell + part * step] != SEA) return false;
            return true;
        }

        boolean fire(int cell) {
            if (cell < 0 || cell >= CELLS || shots[cell]) return false;
            shots[cell] = true;
            if (ships[cell] != SEA) intact[ships[cell] - 1]--;
            return true;
        }

        int view(int cell, boolean own) {
            int ship = ships[cell];
            if (!shots[cell]) return own && ship != SEA ? SHIP : SEA;
            if (ship == SEA) return MISS;
            return intact[ship - 1] == 0 ? SUNK : HIT;
        }

        boolean lost() {
            for (int parts : intact) if (parts != 0) return false;
            return true;
        }
    }
}
