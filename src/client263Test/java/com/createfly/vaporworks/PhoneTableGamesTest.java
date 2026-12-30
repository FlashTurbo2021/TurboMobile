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

        var manual = Battleship.manual();
        var draft = manual.setup();
        check(!manual.finished() && !manual.confirmFleet() && !manual.fire(0), "placement locks firing until the fleet is complete");
        check(!draft.place(4, false) && !draft.place(24, true), "ships stay within both board edges");
        check(draft.place(0, false) && !draft.place(2, true) && draft.place(6, true), "both orientations and no overlap");
        check(draft.place(10, false) && draft.place(35, false), "complete fleet");
        draft.undo();
        check(draft.cell(35) == Battleship.SEA && !manual.confirmFleet(), "undo removes the last ship and unsets ready");
        check(draft.place(34, false) && manual.confirmFleet(), "confirm a corrected layout");
        check(draft.placements().equals(java.util.List.of(0, 13, 20, 68)), "ordered placements encode cell and orientation");
        draft.undo();
        check(manual.setup() == null && manual.player(34) == Battleship.SHIP && manual.fire(0),
                "confirmed fleet is independent of the draft and playable");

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
        var race = new PhoneArcadeRace(18);
        var online = new PhoneArcadeRace(18);
        for (int i = 0; i < PhoneCourier.VISIBLE_WAVES; i++) {
            check(race.player().courier.wave(i).equals(online.player().courier.wave(i)), "courier seed synchronizes the opening");
        }
        race.tick();
        check(race.secondsLeft() == 45, "race waits for player");
        for (int i = 0; i < 904 && !race.player().over; i++) {
            race.player().courier.steer(race.player().courier.parcelLane());
            race.tick();
        }
        check(race.player().over && race.secondsLeft() == 0 && race.player().score > 0, "timed race records the player's score");

        var pet = PhoneData.JSON.fromJson("{\"updatedAt\":1,\"food\":85,\"mood\":75,\"energy\":90,\"assistant\":true}", PocketPet.class);
        long sixHours = 6 * 3_600_000L + 1;
        check(pet.needs(sixHours).food() == 49 && pet.care(PocketPet.Care.FEED, sixHours),
                "old pet saves still need manual care");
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
