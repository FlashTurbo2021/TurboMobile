package com.createfly.vaporworks;

/** Persistent care game that keeps its progress while the phone app is closed. */
public final class PocketPet {
    public static final String APP = "pocketpet";
    public static final String TITLE = "Карманный питомец";
    static final long CARE_INTERVAL = 5_000;
    private static final long DECAY_STEP = 60 * 60 * 1000;
    public enum Care { FEED, PLAY, REST }
    public record Needs(int food, int mood, int energy, int bond) {}

    private long updatedAt;
    private long lastCare;
    private int food = 85;
    private int mood = 75;
    private int energy = 90;
    private int bond;
    private boolean assistant;

    public PocketPet(long now) {
        updatedAt = now;
    }

    public Needs needs(long now) {
        long elapsed = updatedAt > 0 && now > updatedAt ? now - updatedAt : 0;
        int hours = (int)Math.min(100, elapsed / DECAY_STEP);
        return new Needs(stat(stat(food) - hours * 6), stat(stat(mood) - hours * 4),
                stat(stat(energy) - hours * 3), Math.clamp(bond, 0, 1000));
    }

    public boolean care(Care care, long now) {
        if (lastCare > 0 && now >= lastCare && now - lastCare < CARE_INTERVAL) return false;
        var current = needs(now);
        int nextFood = current.food(), nextMood = current.mood(), nextEnergy = current.energy();
        switch (care) {
            case FEED -> nextFood += 28;
            case PLAY -> {
                if (nextFood < 12 || nextEnergy < 15) return false;
                nextFood -= 8;
                nextEnergy -= 14;
                nextMood += 30;
            }
            case REST -> nextEnergy += 34;
        }
        nextFood = stat(nextFood);
        nextMood = stat(nextMood);
        nextEnergy = stat(nextEnergy);
        if (nextFood == current.food() && nextMood <= current.mood() && nextEnergy == current.energy()) return false;
        food = nextFood;
        mood = nextMood;
        energy = nextEnergy;
        bond = Math.min(1000, current.bond() + 1);
        updatedAt = lastCare = now;
        return true;
    }

    public boolean assistant() { return assistant; }
    public void toggleAssistant() { assistant = !assistant; }

    public boolean tend(long now) {
        if (!assistant) return false;
        var current = needs(now);
        if (current.food() < 55) return care(Care.FEED, now);
        if (current.energy() < 52) return care(Care.REST, now);
        return current.mood() < 50 && care(Care.PLAY, now);
    }

    private static int stat(int value) {
        return Math.clamp(value, 0, 100);
    }
}
