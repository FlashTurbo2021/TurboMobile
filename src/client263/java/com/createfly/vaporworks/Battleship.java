package com.createfly.vaporworks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/** Offline Battleship rules and the private fleet layout shared by both game modes. */
public final class Battleship {
    public static final int SIDE = 6;
    public static final int CELLS = SIDE * SIDE;
    public static final int SEA = 0, MISS = 1, HIT = 2, SHIP = 3, SUNK = 4;
    private static final int[] LENGTHS = {3, 2, 2, 1};
    private final Random random;
    private Fleet player;
    private final Fleet bot;
    private Setup setup;

    public Battleship() {
        this(new Random());
    }

    public Battleship(Random random) {
        this(random, false);
    }

    public static Battleship manual() {
        return new Battleship(new Random(), true);
    }

    private Battleship(Random random, boolean manual) {
        this.random = random;
        if (manual) setup = new Setup();
        else player = new Fleet(randomFleet(random));
        bot = new Fleet(randomFleet(random));
    }

    public Setup setup() { return setup; }

    public boolean confirmFleet() {
        if (setup == null || !setup.complete()) return false;
        player = new Fleet(setup);
        setup = null;
        return true;
    }

    private static Setup randomFleet(Random random) {
        var fleet = new Setup();
        fleet.randomize(random);
        return fleet;
    }

    public boolean fire(int cell) {
        if (setup != null || finished() || !bot.fire(cell)) return false;
        if (!bot.lost()) player.fire(botTarget());
        return true;
    }

    public int player(int cell) { return setup == null ? player.view(cell, true) : setup.cell(cell) == 0 ? SEA : SHIP; }
    public int opponent(int cell) { return bot.view(cell, false); }
    public boolean finished() { return setup == null && (player.lost() || bot.lost()); }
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

    public static final class Setup {
        private final int[] ships = new int[CELLS];
        private final ArrayList<Integer> placements = new ArrayList<>(LENGTHS.length);

        public int cell(int cell) { return ships[cell]; }
        public int placed() { return placements.size(); }
        public int remaining() { return LENGTHS.length - placed(); }
        public boolean complete() { return placed() == LENGTHS.length; }
        public int nextLength() { return complete() ? 0 : LENGTHS[placed()]; }
        public List<Integer> placements() { return List.copyOf(placements); }

        public boolean fits(int cell, boolean vertical) {
            int length = nextLength();
            if (length == 0 || cell < 0 || cell >= CELLS) return false;
            int line = vertical ? cell / SIDE : cell % SIDE;
            if (line + length > SIDE) return false;
            int step = vertical ? SIDE : 1;
            for (int part = 0; part < length; part++) if (ships[cell + part * step] != SEA) return false;
            return true;
        }

        public boolean place(int cell, boolean vertical) {
            if (!fits(cell, vertical)) return false;
            int step = vertical ? SIDE : 1;
            for (int part = 0; part < nextLength(); part++) ships[cell + part * step] = placed() + 1;
            placements.add(cell * 2 + (vertical ? 1 : 0));
            return true;
        }

        public void undo() {
            if (placements.isEmpty()) return;
            int ship = placed();
            placements.removeLast();
            for (int cell = 0; cell < CELLS; cell++) if (ships[cell] == ship) ships[cell] = SEA;
        }

        public void randomize() { randomize(new Random()); }

        private void randomize(Random random) {
            placements.clear();
            Arrays.fill(ships, SEA);
            while (!complete()) {
                var options = new ArrayList<Integer>();
                for (int cell = 0; cell < CELLS; cell++) {
                    if (fits(cell, false)) options.add(cell * 2);
                    if (nextLength() > 1 && fits(cell, true)) options.add(cell * 2 + 1);
                }
                int selected = options.get(random.nextInt(options.size()));
                place(selected / 2, selected % 2 == 1);
            }
        }
    }

    private static final class Fleet {
        final int[] ships;
        final boolean[] shots = new boolean[CELLS];
        final int[] intact = LENGTHS.clone();

        Fleet(Setup setup) {
            ships = setup.ships.clone();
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
