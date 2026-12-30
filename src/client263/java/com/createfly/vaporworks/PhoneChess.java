package com.createfly.vaporworks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

/** Chess rules used by the handset bot. Cell zero is a8. Positive pieces are white. */
public final class PhoneChess {
    public static final int PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;
    public static final int CELLS = 64;
    private static final int MOVE_SPACE = CELLS * CELLS;
    private static final int[] VALUE = {0, 100, 320, 330, 500, 900, 0};

    public record Move(int from, int to, int promotion) {
        public int code() { return from * CELLS + to + promotion * MOVE_SPACE; }
        public static Move decode(int code) { return new Move(code / CELLS % CELLS, code % CELLS, code / MOVE_SPACE); }
    }

    private record Position(int[] board, int side, int castle, int enPassant, int halfMoves) {}
    private final HashMap<String, Integer> repetitions = new HashMap<>();
    private Position position = initial();
    private List<Move> moves = legal(position);
    private boolean finished;
    private int winner;

    public PhoneChess() { repetitions.put(positionKey(position, moves), 1); }

    private static Position initial() {
        int[] backRank = {ROOK, KNIGHT, BISHOP, QUEEN, KING, BISHOP, KNIGHT, ROOK};
        int[] board = new int[CELLS];
        for (int i = 0; i < 8; i++) {
            board[i] = -backRank[i];
            board[8 + i] = -PAWN;
            board[48 + i] = PAWN;
            board[56 + i] = backRank[i];
        }
        return new Position(board, 1, 15, -1, 0);
    }

    public int cell(int index) { return position.board[index]; }
    public int turn() { return position.side > 0 ? 1 : 2; }
    public boolean finished() { return finished; }
    public int winner() { return winner; }
    public boolean check() { return inCheck(position); }
    public List<Move> moves() { return finished ? List.of() : moves; }

    /** The offline player has white; the bot replies as black. */
    public boolean play(Move move) {
        if (!move(move)) return false;
        if (!finished) {
            var reply = moves.stream().max(java.util.Comparator.comparingInt(this::botScore)).orElseThrow();
            move(reply);
        }
        return true;
    }

    boolean move(Move move) {
        if (finished || !moves.contains(move)) return false;
        position = apply(position, move);
        moves = legal(position);
        if (moves.isEmpty()) {
            finished = true;
            winner = !inCheck(position) ? 0 : position.side < 0 ? 1 : 2;
        } else {
            int repeat = repetitions.merge(positionKey(position, moves), 1, Integer::sum);
            finished = repeat >= 3 || position.halfMoves >= 100 || insufficient(position.board);
        }
        return true;
    }

    private int botScore(Move move) {
        Position next = apply(position, move);
        var replies = legal(next);
        if (replies.isEmpty()) return inCheck(next) ? 100_000 : 0;
        int worst = Integer.MAX_VALUE;
        for (var reply : replies) worst = Math.min(worst, blackMaterial(apply(next, reply)));
        int row = move.to / 8, column = move.to % 8;
        return worst * 4 + 8 - Math.abs(2 * row - 7) - Math.abs(2 * column - 7);
    }

    private static int blackMaterial(Position position) {
        int score = 0;
        for (int piece : position.board) score -= Integer.signum(piece) * VALUE[Math.abs(piece)];
        return score;
    }

    private static List<Move> legal(Position position) {
        var moves = new ArrayList<Move>();
        var board = position.board;
        for (int from = 0; from < CELLS; from++) {
            int piece = board[from];
            if (piece * position.side <= 0) continue;
            for (int to = 0; to < CELLS; to++) {
                if (to == from || board[to] * position.side > 0 || Math.abs(board[to]) == KING
                        || !permitted(position, from, to)) continue;
                if (Math.abs(piece) == PAWN && (to / 8 == 0 || to / 8 == 7)) {
                    for (int upgrade = KNIGHT; upgrade <= QUEEN; upgrade++) addLegal(moves, position, new Move(from, to, upgrade));
                } else {
                    addLegal(moves, position, new Move(from, to, 0));
                }
            }
        }
        return List.copyOf(moves);
    }

    private static void addLegal(List<Move> moves, Position current, Move move) {
        Position next = apply(current, move);
        if (!attacked(next.board, king(next.board, current.side), -current.side)) moves.add(move);
    }

    private static boolean permitted(Position p, int from, int to) {
        var board = p.board;
        int dx = to % 8 - from % 8, dy = to / 8 - from / 8;
        return switch (Math.abs(board[from])) {
            case PAWN -> {
                if (Math.abs(dx) == 1 && dy == -p.side) yield board[to] != 0 || to == p.enPassant;
                if (dx != 0 || board[to] != 0) yield false;
                yield dy == -p.side || (dy == -2 * p.side && from / 8 == (p.side == 1 ? 6 : 1)
                        && board[from - 8 * p.side] == 0);
            }
            case KING -> Math.max(Math.abs(dx), Math.abs(dy)) == 1 || castle(p, from, to, dx, dy);
            default -> attacks(board, from, to);
        };
    }

    private static boolean castle(Position p, int from, int to, int dx, int dy) {
        int shift = p.side == 1 ? 0 : 2;
        if (from != (p.side == 1 ? 60 : 4) || dy != 0 || Math.abs(dx) != 2 || p.board[to] != 0) return false;
        int step = Integer.signum(dx), rook = from + (step == 1 ? 3 : -4);
        int right = (step == 1 ? 1 : 2) << shift;
        return (p.castle & right) != 0 && p.board[rook] == p.side * ROOK && clear(p.board, from, rook)
                && !attacked(p.board, from, -p.side) && !attacked(p.board, from + step, -p.side);
    }

    private static boolean inCheck(Position p) { return attacked(p.board, king(p.board, p.side), -p.side); }

    private static int king(int[] board, int side) {
        for (int i = 0; i < CELLS; i++) if (board[i] == KING * side) return i;
        throw new IllegalStateException("King missing");
    }

    private static boolean attacked(int[] board, int to, int attacker) {
        for (int from = 0; from < CELLS; from++) {
            if (from != to && board[from] * attacker > 0 && attacks(board, from, to)) return true;
        }
        return false;
    }

    private static boolean attacks(int[] board, int from, int to) {
        int dx = to % 8 - from % 8, dy = to / 8 - from / 8;
        int x = Math.abs(dx), y = Math.abs(dy);
        return switch (Math.abs(board[from])) {
            case PAWN -> x == 1 && dy == -Integer.signum(board[from]);
            case KNIGHT -> x * y == 2;
            case BISHOP -> x == y && clear(board, from, to);
            case ROOK -> (x == 0 || y == 0) && clear(board, from, to);
            case QUEEN -> (x == y || x == 0 || y == 0) && clear(board, from, to);
            case KING -> Math.max(x, y) == 1;
            default -> false;
        };
    }

    private static boolean clear(int[] board, int from, int to) {
        int step = Integer.signum(to / 8 - from / 8) * 8 + Integer.signum(to % 8 - from % 8);
        for (int cell = from + step; cell != to; cell += step) if (board[cell] != 0) return false;
        return true;
    }

    private static Position apply(Position p, Move move) {
        int from = move.from, to = move.to;
        int[] b = p.board.clone();
        int piece = b[from], captured = b[to];
        int rights = p.castle & ~rookRight(from, piece) & ~rookRight(to, captured);
        int enPassant = -1;
        b[from] = 0;
        b[to] = move.promotion == 0 ? piece : move.promotion * p.side;
        if (Math.abs(piece) == PAWN) {
            if (to == p.enPassant && captured == 0) b[to + p.side * 8] = 0;
            if (Math.abs(from - to) == 16) enPassant = (from + to) / 2;
        }
        if (Math.abs(piece) == KING) {
            rights &= p.side == 1 ? ~3 : ~12;
            if (Math.abs(from - to) == 2) {
                int step = Integer.signum(to - from);
                int rook = from + (step == 1 ? 3 : -4);
                b[from + step] = b[rook];
                b[rook] = 0;
            }
        }
        int halfMoves = Math.abs(piece) == PAWN || captured != 0 ? 0 : p.halfMoves + 1;
        return new Position(b, -p.side, rights, enPassant, halfMoves);
    }

    private static int rookRight(int square, int piece) {
        return switch (square) {
            case 63 -> piece == ROOK ? 1 : 0;
            case 56 -> piece == ROOK ? 2 : 0;
            case 7 -> piece == -ROOK ? 4 : 0;
            case 0 -> piece == -ROOK ? 8 : 0;
            default -> 0;
        };
    }

    private static String positionKey(Position p, List<Move> legal) {
        boolean canCapture = p.enPassant != -1 && legal.stream().anyMatch(move ->
                move.to == p.enPassant && Math.abs(p.board[move.from]) == PAWN);
        return Arrays.toString(p.board) + "/" + p.side + "/" + p.castle + "/" + (canCapture ? p.enPassant : -1);
    }

    private static boolean insufficient(int[] board) {
        int minor = 0, bishops = 0, bishopColor = -1;
        for (int i = 0; i < CELLS; i++) {
            int piece = Math.abs(board[i]);
            if (piece == PAWN || piece == ROOK || piece == QUEEN) return false;
            if (piece == KNIGHT || piece == BISHOP) minor++;
            if (piece == BISHOP) {
                int color = (i / 8 + i % 8) % 2;
                if (bishopColor >= 0 && bishopColor != color) return false;
                bishopColor = color;
                bishops++;
            }
        }
        return minor < 2 || minor == bishops;
    }
}
