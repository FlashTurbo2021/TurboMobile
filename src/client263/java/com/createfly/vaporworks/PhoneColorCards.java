package com.createfly.vaporworks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Two-player color and number matching game with an offline opponent. */
public final class PhoneColorCards {
    public static final int COLORS = 4, KINDS = 11;
    public static final int SKIP = 9, PICK_TWO = 10, WILD = COLORS * KINDS, DRAW = (WILD + 1) * COLORS;
    private final Random random;
    private final List<Integer> deck = new ArrayList<>();
    private final List<Integer> pile = new ArrayList<>();
    private final List<List<Integer>> hands = List.of(new ArrayList<>(), new ArrayList<>());
    private int color, turn, winner, passes;
    private boolean finished;

    public PhoneColorCards() { this(new Random()); }

    public PhoneColorCards(Random random) {
        this.random = random;
        for (int card = 0; card < WILD; card++) deck.add(card);
        for (int i = 0; i < COLORS; i++) deck.add(WILD);
        Collections.shuffle(deck, random);
        for (var hand : hands) for (int n = 0; n < 7; n++) hand.add(deck.removeLast());
        int index = deck.size() - 1;
        while (kind(deck.get(index)) >= SKIP || deck.get(index) == WILD) index--;
        pile.add(deck.remove(index));
        color = top() / KINDS;
    }

    public static int kind(int card) { return card % KINDS; }
    public static boolean matches(int card, int top, int color) {
        return card == WILD || card / KINDS == color || (top != WILD && kind(card) == kind(top));
    }

    public List<Integer> hand() { return List.copyOf(hands.getFirst()); }
    public int otherCount() { return hands.getLast().size(); }
    public int top() { return pile.getLast(); }
    public int color() { return color; }
    public int winner() { return winner; }
    public boolean finished() { return finished; }

    public boolean play(int choice) {
        if (!move(choice)) return false;
        while (turn == 1 && !finished) {
            var hand = hands.getLast();
            int choiceForBot = hand.stream().filter(card -> matches(card, top(), color))
                    .max(java.util.Comparator.comparingInt(card -> card == WILD ? -1 : kind(card)))
                    .map(card -> card * COLORS + (card == WILD ? preferredColor(hand) : 0)).orElse(DRAW);
            move(choiceForBot);
        }
        return true;
    }

    private boolean move(int choice) {
        if (finished || choice < 0 || choice > DRAW) return false;
        var hand = hands.get(turn);
        if (choice == DRAW) {
            passes = draw(hand) ? 0 : passes + 1;
            finished = passes >= 2;
            turn = 1 - turn;
            return true;
        }
        int card = choice / COLORS, shade = choice % COLORS;
        if ((card != WILD && shade != 0) || !matches(card, top(), color) || !hand.remove(Integer.valueOf(card))) return false;
        passes = 0;
        pile.add(card);
        color = card == WILD ? shade : card / KINDS;
        if (hand.isEmpty()) {
            winner = turn + 1;
            finished = true;
        } else if (card == WILD || kind(card) < SKIP) {
            turn = 1 - turn;
        } else if (kind(card) == PICK_TWO) {
            draw(hands.get(1 - turn));
            draw(hands.get(1 - turn));
        }
        return true;
    }

    private boolean draw(List<Integer> hand) {
        if (deck.isEmpty() && pile.size() > 1) {
            int top = pile.removeLast();
            deck.addAll(pile);
            pile.clear();
            pile.add(top);
            Collections.shuffle(deck, random);
        }
        if (deck.isEmpty()) return false;
        hand.add(deck.removeLast());
        return true;
    }

    private static int preferredColor(List<Integer> hand) {
        int[] counts = new int[COLORS];
        for (int card : hand) if (card != WILD) counts[card / KINDS]++;
        int best = 0;
        for (int i = 1; i < COLORS; i++) if (counts[i] > counts[best]) best = i;
        return best;
    }
}
