package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PhoneHomeLayout;

/** Projects the saved four-column pages onto the current display. */
record PhoneLauncherGrid(String device, int left, int top, int width, int height, int columns) {
    static final int MAX_GROUPS = 24;
    static final int RECENT_COUNT = 4;
    static final int NAVIGATION_WIDTH = 48;
    private static final int SLOTS_PER_PAGE = 20;

    static int columns(String device, boolean unfolded) {
        if (PhoneHandset.MELON.equals(device)) return 6;
        var fold = PhoneFold.of(device);
        return unfolded && (fold == PhoneFold.DUO || fold == PhoneFold.FOLD) ? 8 : 4;
    }

    // Keep each pair of saved columns together so two-column widgets retain their anchors.
    static int group(int slot) { return slot / SLOTS_PER_PAGE * 2 + slot % 4 / 2; }
    static int view(int group, int columns) { return group / (columns / 2); }
    static boolean visible(int slot, int view, int columns) {
        if (recent(slot)) return columns > 4;
        return slot >= 0 && (PhoneHomeLayout.dock(slot) || view(group(slot), columns) == view);
    }

    // Recent tiles are display-only slots. Saved positions use nonnegative indices.
    static int recentSlot(int index) { return index - RECENT_COUNT - 1; }
    static int recentIndex(int slot) { return slot - recentSlot(0); }
    static boolean recent(int slot) { return slot >= recentSlot(0) && slot < -1; }
    static boolean dock(int slot) { return PhoneHomeLayout.dock(slot) || recent(slot); }
    private static int dockIndex(int slot) { return recent(slot) ? 4 + recentIndex(slot) : slot - 16; }
    private static int dockColumns(int columns) { return columns > 4 ? 4 + RECENT_COUNT : 4; }

    static int row(int slot) { return dock(slot) ? 4 : slot % SLOTS_PER_PAGE / 4; }

    static int column(int slot, int columns) {
        return group(slot) % (columns / 2) * 2 + slot % 2;
    }

    static int navigationX(int slot, int columns) {
        int span = dock(slot) ? dockColumns(columns) : columns;
        int index = dock(slot) ? dockIndex(slot) : column(slot, columns);
        return (index * 2 + 1) * NAVIGATION_WIDTH / (span * 2);
    }

    int view(int group) { return view(group, columns); }
    int firstGroup(int view) { return view * (columns / 2); }
    boolean visible(int slot, int view) { return visible(slot, view, columns); }
    boolean hasRecentDock() { return columns > 4; }

    private int hingeGap() { return columns == 8 ? 8 : 0; }
    int cell() { return hasRecentDock() ? (width - 22 - hingeGap()) / columns : dockCell(); }
    private int dockGap() { return hasRecentDock() ? 12 : 0; }
    private int dockCell() { return (width - 30 - dockGap()) / dockColumns(columns); }
    private int dockLeft() { return left + (width - dockCell() * dockColumns(columns) - dockGap()) / 2; }
    int dockDividerX() { return dockLeft() + 4 * dockCell() + dockGap() / 2; }
    private int gridLeft() { return left + (width - cell() * columns - hingeGap()) / 2; }
    private int columnLeft(int column) {
        return gridLeft() + column * cell() + (column >= columns / 2 ? hingeGap() : 0);
    }

    int cellX(int slot) {
        if (!dock(slot)) return columnLeft(column(slot, columns));
        int index = dockIndex(slot);
        return dockLeft() + index * dockCell() + (index >= 4 ? dockGap() : 0);
    }
    int cellY(int slot) {
        return dock(slot) ? dockY() + (dockTileSize() - tileSize(slot)) / 2 : gridTop() + row(slot) * step();
    }
    private int dockTileSize() { return PhoneStyle.pixel(device) ? 32 : 38; }
    int tileSize(int slot) {
        return dock(slot) ? Math.min(dockTileSize(), dockCell() - 6) : PhoneStyle.pixel(device) ? 32 : 40;
    }
    int tileX(int slot) {
        int span = dock(slot) ? dockCell() : cell();
        return cellX(slot) + (span - tileSize(slot)) / 2;
    }
    int buttonHeight() { return PhoneStyle.pixel(device) ? 46 : 59; }

    int step() { return PhoneStyle.rowStep(device); }
    int gridTop() { return top + PhoneStyle.gridY(device, height); }
    int dockY() { return top + PhoneStyle.dockY(device, height); }
    int dotsY() { return top + PhoneStyle.dotsY(device, height); }
    int widgetX(int group) { return columnLeft(group % (columns / 2) * 2) + 4; }
    int widgetY(int row) { return gridTop() + row * step(); }
    int widgetWidth() { return cell() * 2 - 8; }
    int widgetHeight() { return step() * 2 - 6; }

    int widgetGroupAt(int view, double x) {
        double local = x - gridLeft();
        int split = cell() * (columns / 2);
        if (local >= split + hingeGap()) local -= hingeGap();
        int group = Math.clamp((int) Math.floor(local / (2 * cell())), 0, columns / 2 - 1);
        return firstGroup(view) + group;
    }

    int widgetRowAt(double centerY) {
        return Math.clamp((int) Math.round((centerY - widgetHeight() / 2.0 - gridTop()) / step()), 0, 2);
    }

    int slotAt(int view, double x, double y) {
        if (y >= dockY() - 4 && y < dockY() + 44) {
            double dockX = x - dockLeft();
            int split = dockCell() * 4;
            if (dockX >= split) {
                if (dockX < split + dockGap()) return -1;
                dockX -= dockGap();
            }
            if (dockX < 0 || dockX >= dockCell() * dockColumns(columns)) return -1;
            int index = (int) (dockX / dockCell());
            return index < 4 ? 16 + index : recentSlot(index - 4);
        }
        double gridX = x - gridLeft(), gridY = y - gridTop();
        if (gridY < 0 || gridY >= 4 * step()) return -1;
        int split = cell() * (columns / 2);
        if (gridX >= split) {
            if (gridX < split + hingeGap()) return -1;
            gridX -= hingeGap();
        }
        if (gridX < 0 || gridX >= cell() * columns) return -1;
        int column = (int) (gridX / cell()), row = (int) (gridY / step());
        int group = firstGroup(view) + column / 2;
        return group < MAX_GROUPS ? group / 2 * SLOTS_PER_PAGE + row * 4 + group % 2 * 2 + column % 2 : -1;
    }
}
