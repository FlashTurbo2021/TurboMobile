package com.createfly.vaporworks;

import java.util.Objects;
import java.util.Random;

/** A local tic-tac-toe match with the player as X and a tactical O opponent. */
public final class TicTacToe {
    public static final int EMPTY = 0;
    public static final int CROSS = 1;
    public static final int CIRCLE = 2;
    public static final int CELLS = 9;
    private static final int[][] LINES = {
        {0, 1, 2}, {3, 4, 5}, {6, 7, 8}, {0, 3, 6}, {1, 4, 7}, {2, 5, 8}, {0, 4, 8}, {2, 4, 6}
    };

    private final Random random;
    private final int[] board = new int[CELLS];
    private int moves;
    private int winner;

    public TicTacToe() {
        this(new Random());
    }

    public TicTacToe(Random random) {
        this.random = Objects.requireNonNull(random);
    }

    public boolean play(int cell) {
        if (cell < 0 || cell >= CELLS || finished() || board[cell] != EMPTY) return false;
        mark(cell, CROSS);
        if (!finished()) mark(botMove(), CIRCLE);
        return true;
    }

    public int cell(int index) {
        return board[index];
    }

    public int winner() {
        return winner;
    }

    public boolean finished() {
        return winner != EMPTY || moves == CELLS;
    }

    private void mark(int cell, int mark) {
        board[cell] = mark;
        moves++;
        if (hasLine(mark)) winner = mark;
    }

    private boolean hasLine(int mark) {
        for (int[] line : LINES) {
            if (board[line[0]] == mark && board[line[1]] == mark && board[line[2]] == mark) return true;
        }
        return false;
    }

    private int closingCell(int mark) {
        for (int cell = 0; cell < CELLS; cell++) {
            if (board[cell] != EMPTY) continue;
            board[cell] = mark;
            boolean closesLine = hasLine(mark);
            board[cell] = EMPTY;
            if (closesLine) return cell;
        }
        return -1;
    }

    private int botMove() {
        int win = closingCell(CIRCLE);
        if (win >= 0) return win;
        int block = closingCell(CROSS);
        if (block >= 0) return block;
        int emptyNumber = random.nextInt(CELLS - moves);
        for (int cell = 0; cell < CELLS; cell++) {
            if (board[cell] == EMPTY && emptyNumber-- == 0) return cell;
        }
        throw new IllegalStateException("Expected an empty tic-tac-toe cell");
    }
}
