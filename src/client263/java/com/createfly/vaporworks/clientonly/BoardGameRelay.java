package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.Battleship;
import com.createfly.vaporworks.PhoneChess;
import com.createfly.vaporworks.PhoneColorCards;
import com.createfly.vaporworks.TicTacToe;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

public final class BoardGameRelay {
    public static final String TIC_TAC_TOE = "tictactoe";
    public static final String BATTLESHIP = "battleship";
    public static final String CHESS = "chess";
    public static final String COLOR_CARDS = "colorcards";
    public static final String COURIER_RACE = "courierrace", PET_ROOM = "petroom";
    public static final List<String> APPS = List.of(TIC_TAC_TOE, BATTLESHIP, CHESS, COLOR_CARDS, COURIER_RACE, PET_ROOM);

    public static String title(String app) {
        return switch (app) {
            case BATTLESHIP -> "Морской бой";
            case CHESS -> "Шахматы";
            case COLOR_CARDS -> "Цветные карты";
            case COURIER_RACE -> "Неоновый курьер";
            case PET_ROOM -> "Общий питомец";
            default -> "Крестики-нолики";
        };
    }
    public record Match(String id, String peer, List<Integer> board, List<Integer> fleet,
                        int seat, int turn, int winner, String state, int revision,
                        List<PhoneChess.Move> moves, boolean check, int otherCount, int topCard, int color, int seed,
                        boolean fleetReady) {
        public boolean invited() { return state.equals("invited"); }
        public boolean placingFleet() { return state.equals("setup"); }
        public boolean finished() { return state.equals("finished"); }
        public boolean canPlay() { return state.equals("playing") && seat == turn; }
    }
    public record View(boolean supported, Match match, String error) {}

    public static View view(String app) {
        JsonObject snapshot = RelayClient.view;
        if (!snapshot.has(app)) return new View(false, null, "");
        try {
            JsonObject data = snapshot.getAsJsonObject(app);
            String error = data.has("error") ? data.get("error").getAsString() : "";
            JsonObject raw = data.getAsJsonObject("match");
            if (raw == null) return new View(true, null, error);
            var cells = raw.getAsJsonArray("board");
            var board = switch (app) {
                case BATTLESHIP -> readBoard(cells, Battleship.CELLS, Battleship.CELLS, 0, Battleship.SUNK);
                case CHESS -> readBoard(cells, PhoneChess.CELLS, PhoneChess.CELLS, -PhoneChess.KING, PhoneChess.KING);
                case COLOR_CARDS -> readBoard(cells, 0, 48, 0, PhoneColorCards.WILD);
                case COURIER_RACE -> readBoard(cells, 2, 2, -1, 512);
                case PET_ROOM -> readBoard(cells, 4, 4, 0, 1000);
                default -> readBoard(cells, TicTacToe.CELLS, TicTacToe.CELLS, 0, TicTacToe.CIRCLE);
            };
            var fleet = BATTLESHIP.equals(app) ? readBoard(raw.getAsJsonArray("fleet"), Battleship.CELLS,
                    Battleship.CELLS, 0, Battleship.SUNK) : List.<Integer>of();
            var moves = CHESS.equals(app) ? readBoard(raw.getAsJsonArray("moves"), 0, 256, 0, 24575).stream()
                    .map(PhoneChess.Move::decode).toList() : List.<PhoneChess.Move>of();
            return new View(true, new Match(raw.get("id").getAsString(), raw.get("peer").getAsString(),
                    board, fleet, raw.get("seat").getAsInt(), raw.get("turn").getAsInt(),
                    raw.get("winner").getAsInt(), raw.get("state").getAsString(),
                    raw.has("revision") ? raw.get("revision").getAsInt() : -1,
                    moves, raw.has("check") && raw.get("check").getAsBoolean(),
                    bounded(raw, "otherCount", 48), bounded(raw, "top", PhoneColorCards.WILD),
                    bounded(raw, "color", PhoneColorCards.COLORS - 1),
                    bounded(raw, "seed", Integer.MAX_VALUE), raw.has("ready") && raw.get("ready").getAsBoolean()), error);
        } catch (RuntimeException malformed) {
            return new View(false, null, "");
        }
    }

    private static int bounded(JsonObject raw, String key, int max) {
        return raw.has(key) ? Math.clamp(raw.get(key).getAsInt(), 0, max) : 0;
    }

    private static List<Integer> readBoard(JsonArray cells, int minSize, int maxSize, int min, int max) {
        if (cells == null || cells.size() < minSize || cells.size() > maxSize) throw new IllegalArgumentException("Invalid board size");
        var board = new ArrayList<Integer>(cells.size());
        for (var entry : cells) {
            int cell = entry.getAsInt();
            if (cell < min || cell > max) throw new IllegalArgumentException("Unknown board value");
            board.add(cell);
        }
        return List.copyOf(board);
    }

    public static boolean send(String app, Match match, String action, String target, int cell) {
        var request = request(app, match, action);
        if (BATTLESHIP.equals(app) && (action.equals("invite") || action.equals("accept"))) {
            request.addProperty("fleetSetup", true);
        }
        if (!target.isEmpty()) request.addProperty("target", target);
        if (cell >= 0) request.addProperty("cell", cell);
        return RelayClient.enqueue(request);
    }

    public static boolean sendFleet(Match match, Battleship.Setup fleet) {
        var request = request(BATTLESHIP, match, "fleet");
        var placements = new JsonArray();
        for (int code : fleet.placements()) placements.add(code);
        request.add("placements", placements);
        return RelayClient.enqueue(request);
    }

    private static JsonObject request(String app, Match match, String action) {
        var request = new JsonObject();
        request.addProperty("op", app);
        request.addProperty("action", action);
        if (match != null) {
            request.addProperty("id", match.id());
            if (match.revision() >= 0) request.addProperty("revision", match.revision());
        }
        return request;
    }

    private BoardGameRelay() {}
}
