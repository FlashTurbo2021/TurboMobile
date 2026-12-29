package com.createfly.vaporworks;

import java.util.Comparator;
import java.util.Random;

final class PhoneTableGamesTest {
    static void run() {
        var mate = new PhoneChess();
        check(mate.moves().size() == 20, "chess opening moves");
        move(mate, "f2f3", "e7e5", "g2g4", "d8h4");
        check(mate.finished() && mate.winner() == 2, "fool's mate");

        var chess = new PhoneChess();
        move(chess, "e2e4", "a7a6", "e4e5", "d7d5", "e5d6");
        check(chess.cell(square("d5")) == 0 && chess.cell(square("d6")) == PhoneChess.PAWN, "en passant");
        var castling = new PhoneChess();
        move(castling, "e2e4", "e7e5", "g1f3", "b8c6", "f1c4", "g8f6", "e1g1");
        check(castling.cell(square("g1")) == PhoneChess.KING && castling.cell(square("f1")) == PhoneChess.ROOK, "castling");

        var repetition = new PhoneChess();
        for (int i = 0; i < 2; i++) move(repetition, "g1f3", "g8f6", "f3g1", "f6g8");
        check(repetition.finished() && repetition.winner() == 0, "threefold repetition");
        var bot = new PhoneChess();
        check(bot.play(new PhoneChess.Move(square("e2"), square("e4"), 0))
                && bot.moves().stream().allMatch(move -> bot.cell(move.from()) > 0), "bot completes black's turn");

        var sea = new Battleship(new Random(25));
        int fleet = 0;
        for (int i = 0; i < Battleship.CELLS; i++) {
            if (sea.player(i) == Battleship.SHIP) fleet++;
            check(sea.opponent(i) == Battleship.SEA, "enemy ships hidden");
        }
        check(fleet == 8 && sea.fire(0) && !sea.fire(0) && !sea.fire(-1), "fleet and valid shots");
        for (int i = 1; i < Battleship.CELLS && !sea.finished(); i++) check(sea.fire(i), "take another shot");
        check(sea.finished(), "sea battle concludes");

        for (int seed = 0; seed < 36; seed++) {
            var cards = new PhoneColorCards(new Random(seed));
            check(cards.hand().size() == 7 && cards.otherCount() == 7, "separate hands");
            check(!cards.play(-1) && !cards.play(PhoneColorCards.DRAW + 1), "invalid card choice");
            for (int turn = 0; turn < 600 && !cards.finished(); turn++) {
                int next = cards.hand().stream().filter(card -> PhoneColorCards.matches(card, cards.top(), cards.color()))
                        .max(Comparator.naturalOrder()).map(card -> card * PhoneColorCards.COLORS).orElse(PhoneColorCards.DRAW);
                check(cards.play(next), "valid card choice");
            }
            check(cards.finished(), "card game concludes");
        }
        for (var kind : new PhoneGame.Kind[]{PhoneGame.Kind.BIRD, PhoneGame.Kind.COURIER}) {
            var race = new PhoneArcadeRace(kind, 18, true);
            race.tick();
            check(race.secondsLeft() == 45 && race.botScore() == 0, "race waits for player");
            for (int i = 0; i < 904 && !race.player().over; i++) {
                if (kind == PhoneGame.Kind.COURIER) race.player().courier.steer(race.player().courier.parcelLane());
                else if (race.player().birdVelocity > 0 && race.player().birdY > race.player().gateY + .07 || i == 0) race.player().key(32);
                race.tick();
            }
            check(race.player().over && race.botScore() >= 0, "race concludes");
        }

        var pet = new PocketPet(1);
        pet.toggleAssistant();
        check(pet.tend(6 * 3_600_000L + 1), "assistant feeds a hungry pet");
    }

    private static void move(PhoneChess chess, String... turns) {
        for (String turn : turns) {
            var move = new PhoneChess.Move(square(turn), square(turn.substring(2)), 0);
            check(chess.move(move), "legal move " + turn);
        }
    }

    private static int square(String name) { return (8 - (name.charAt(1) - '0')) * 8 + name.charAt(0) - 'a'; }

    private static void check(boolean passed, String operation) {
        if (!passed) throw new AssertionError(operation);
    }
}
