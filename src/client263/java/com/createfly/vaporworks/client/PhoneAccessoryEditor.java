package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.ClientMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class PhoneAccessoryEditor extends Screen {
    private static final int PANEL = 0xff172130;
    private static final int TEXT = 0xffedf4ff;
    private static final int MUTED = 0xff9aaec7;
    private static final int ACCENT = 0xff95dfcf;
    private static final int MARGIN = 9;
    private static final int TOP = 35;
    private static final List<PhoneAccessories.Style> TOOLS = List.of(PhoneAccessories.Style.STICKER,
            PhoneAccessories.Style.RESIN, PhoneAccessories.Style.HOLOGRAPHIC, PhoneAccessories.Style.CHARM,
            PhoneAccessories.Style.POPSOCKET);

    private final PhoneScreen parent;
    private final PhoneHandset handset;
    private final String deviceName;
    private final PhoneAccessoryPreview viewport = new PhoneAccessoryPreview();
    private final List<PhoneAccessories.Placement> placements = new ArrayList<>();
    private final Map<String, PhoneAccessoryModel> models = new HashMap<>();
    private final Map<PhoneAccessories.Style, EditorButton> toolButtons = new EnumMap<>(PhoneAccessories.Style.class);
    private final List<EditorButton> alignment = new ArrayList<>();
    private PhoneAccessoryModel model;
    private PhoneAccessories.Style style = PhoneAccessories.Style.STICKER;
    private PhoneAccessories.Placement moving;
    private EditorButton hinge, option, remove, grid;
    private boolean unfolded, snapping;
    private int selected = -1;
    private int dragButton = -1;
    private int sidebar, canvasX, bottom, inspectorY;
    private String profile, status = "";

    private PhoneAccessoryEditor(PhoneScreen parent, PhoneHandset handset, String deviceName, boolean unfolded) {
        super(Component.literal("3D-редактор"));
        this.parent = parent;
        this.handset = handset;
        this.deviceName = deviceName;
        this.unfolded = unfolded;
        load();
    }

    static void open(PhoneScreen parent) {
        var client = Minecraft.getInstance();
        var phone = PhoneHandMode.findPhone(client);
        if (!PhoneHandMode.smartphone(phone)) {
            parent.feedback("Нужен смартфон в инвентаре");
            return;
        }
        var handset = PhoneHandset.from(phone, true);
        boolean unfolded = PhoneHandMode.alwaysOpen(handset.model())
                || PhoneCallView.localHolding(client) && PhoneHandMode.unfolded();
        client.gui.setScreen(new PhoneAccessoryEditor(parent, handset, ClientMod.device(phone).model().label(), unfolded));
    }

    @Override
    protected void init() {
        sidebar = Math.min(130, Math.max(92, (width - 3 * MARGIN) / 3));
        canvasX = sidebar + 2 * MARGIN;
        bottom = height - 29;
        int canvasWidth = width - canvasX - MARGIN;
        int viewTop = TOP + 27;
        int viewHeight = Math.max(32, bottom - viewTop - 25);
        int edge = Math.max(20, Math.min(canvasWidth - 10, viewHeight));
        viewport.bounds(canvasX + (canvasWidth - edge) / 2, viewTop + (viewHeight - edge) / 2, edge);
        button("Готово", width - MARGIN - 65, 8, 65, 20, this::onClose).emphasis = true;

        int toolsX = MARGIN + 6, toolsWidth = sidebar - 12;
        int row = Math.clamp((bottom - TOP - 31) / 8, 13, 23);
        int ry = TOP + 17;
        toolButtons.clear();
        for (var tool : TOOLS) {
            var control = button(tool.label, toolsX, ry, toolsWidth, row - 3, () -> {
                style = tool;
                status = "";
                select(-1);
            });
            control.swatch = swatch(tool);
            toolButtons.put(tool, control);
            ry += row;
        }
        inspectorY = ry + 2;
        ry += 15;
        alignment.clear();
        int third = (toolsWidth - 6) / 3;
        alignment.add(button("По X", toolsX, ry, third, row - 3, () -> align(true, false)));
        alignment.add(button("По Y", toolsX + third + 3, ry, third, row - 3, () -> align(false, true)));
        alignment.add(button("В центр", toolsX + 2 * (third + 3), ry, toolsWidth - 2 * (third + 3), row - 3,
                () -> align(true, true)));
        alignment.get(0).setTooltip(Tooltip.create(Component.literal("Выровнять по горизонтали грани")));
        alignment.get(1).setTooltip(Tooltip.create(Component.literal("Выровнять по вертикали грани")));
        ry += row;
        option = button("", toolsX, ry, toolsWidth, row - 3, () -> {
            if (selected >= 0) replace(placements.get(selected).nextOption());
        });
        ry += row;
        int half = (toolsWidth - 3) / 2;
        grid = button("Сетка", toolsX, ry, half, row - 3, () -> {
            snapping = !snapping;
            syncControls();
        });
        grid.setTooltip(Tooltip.create(Component.literal("Привязывать крепления к шагу 1/16")));
        remove = button("Удалить", toolsX + half + 3, ry, toolsWidth - half - 3, row - 3, this::removeSelected);

        int viewX = canvasX + 5;
        int count = PhoneHandMode.foldable(handset.model()) ? 4 : 3;
        int tab = (canvasWidth - 10 - (count - 1) * 3) / count;
        button("Экран", viewX, TOP + 5, tab, 17, () -> viewport.side(true));
        button("Крышка", viewX + tab + 3, TOP + 5, tab, 17, () -> viewport.side(false));
        button("По центру", viewX + 2 * (tab + 3), TOP + 5, tab, 17, viewport::centerView);
        if (count == 4) {
            hinge = button(foldLabel(), viewX + 3 * (tab + 3), TOP + 5, tab, 17, () -> {
                unfolded = !unfolded;
                load();
                syncControls();
            });
        }
        int zoomX = canvasX + canvasWidth / 2;
        button("−", zoomX - 51, bottom - 20, 22, 16, () -> viewport.zoom(-1))
                .setTooltip(Tooltip.create(Component.literal("Уменьшить")));
        button("+", zoomX + 29, bottom - 20, 22, 16, () -> viewport.zoom(1))
                .setTooltip(Tooltip.create(Component.literal("Приблизить")));
        syncControls();
    }

    private String foldLabel() { return unfolded ? "Сложить" : "Разложить"; }

    private void load() {
        profile = PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null, unfolded);
        placements.clear();
        placements.addAll(PhoneAccessoryStore.local(profile));
        selected = -1;
        moving = null;
        status = "";
        try {
            model = models.get(profile);
            if (model == null) {
                model = PhoneAccessoryModel.load(profile, handset);
                models.put(profile, model);
            }
        } catch (Exception error) {
            ClientMod.LOG.warn("Cannot preview handset {}", profile, error);
            model = null;
            status = "Не удалось открыть модель";
        }
        viewport.model(model);
    }

    private void select(int index) {
        selected = index;
        syncControls();
    }

    private void syncControls() {
        for (var tool : toolButtons.entrySet()) tool.getValue().emphasis = tool.getKey() == style;
        boolean hasSelection = selected >= 0;
        for (var button : alignment) button.active = hasSelection;
        option.active = remove.active = hasSelection;
        option.setMessage(Component.literal(hasSelection ? placements.get(selected).style().optionLabel(placements.get(selected).option()) : "Параметры"));
        grid.emphasis = snapping;
        if (hinge != null) hinge.setMessage(Component.literal(foldLabel()));
    }

    private void save(List<PhoneAccessories.Placement> next, int selectedAfterSave) {
        if (!PhoneAccessoryStore.save(profile, next)) {
            status = "Не удалось сохранить";
            return;
        }
        placements.clear();
        placements.addAll(next);
        status = "Сохранено";
        select(selectedAfterSave);
        viewport.changed();
    }

    private void replace(PhoneAccessories.Placement entry) {
        var next = new ArrayList<>(placements);
        next.set(selected, entry);
        save(next, selected);
    }

    private void align(boolean horizontal, boolean vertical) {
        if (selected < 0 || model == null) return;
        var adjusted = model.align(placements.get(selected), horizontal, vertical);
        if (adjusted != null) replace(adjusted);
        else status = "В этой точке нет места для крепления";
    }

    private void removeSelected() {
        if (selected < 0) return;
        var next = new ArrayList<>(placements);
        next.remove(selected);
        save(next, -1);
    }

    private int findAccessory(double x, double y) {
        int found = -1;
        double radius = 8;
        for (int i = placements.size() - 1; i >= 0; i--) {
            var entry = placements.get(i);
            var point = viewport.screenPoint(entry.point());
            double distance = Math.hypot(point.x - x, point.y - y);
            if (distance < radius && viewport.visible(entry, point)) {
                found = i;
                radius = distance;
            }
        }
        return found;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (!viewport.contains(event.x(), event.y())) return false;
        int button = event.button();
        if (button == InputConstants.MOUSE_BUTTON_RIGHT || button == InputConstants.MOUSE_BUTTON_MIDDLE) {
            dragButton = button;
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT || model == null) return false;
        int hit = findAccessory(event.x(), event.y());
        if (hit >= 0) {
            select(hit);
            status = "";
            dragButton = button;
        } else {
            var surface = viewport.pick(event.x(), event.y());
            if (surface == null) {
                select(-1);
                return true;
            }
            var item = model.place(style, surface, 0, snapping);
            if (item == null) status = placementHint(style);
            else if (placements.size() == PhoneAccessories.LIMIT) status = "В этой конфигурации уже семь креплений";
            else {
                var next = new ArrayList<>(placements);
                next.add(item);
                save(next, next.size() - 1);
            }
        }
        return true;
    }

    private static String placementHint(PhoneAccessories.Style style) {
        return switch (style) {
            case CHARM -> "Выбери ребро или крышку для шнурка";
            case POPSOCKET -> "Выбери ровное место на задней крышке";
            default -> "Выбери поверхность корпуса";
        };
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragButton != event.button()) return super.mouseDragged(event, dx, dy);
        if (dragButton == InputConstants.MOUSE_BUTTON_RIGHT) viewport.orbit(dx, dy);
        else if (dragButton == InputConstants.MOUSE_BUTTON_MIDDLE) viewport.pan(dx, dy);
        else if (selected >= 0 && model != null) {
            var entry = placements.get(selected);
            moving = model.place(entry.style(), viewport.pick(event.x(), event.y()), entry.option(), snapping);
            status = moving == null ? placementHint(entry.style()) : "";
            viewport.changed();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragButton != event.button()) return super.mouseReleased(event);
        dragButton = -1;
        if (moving != null && selected >= 0) {
            var entry = moving;
            moving = null;
            if (viewport.contains(event.x(), event.y())) replace(entry);
            viewport.changed();
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!viewport.contains(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        viewport.zoom(vertical, x, y);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_DELETE && selected >= 0) {
            removeSelected();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xff101724);
        graphics.text(font, title, MARGIN, 8, TEXT, false);
        var label = deviceName + (hinge == null ? "" : unfolded ? " · раскрыт" : " · сложен");
        graphics.text(font, font.plainSubstrByWidth(label, width - MARGIN * 3 - 65), MARGIN, 21, MUTED, false);
        PhoneButton.rounded(graphics, MARGIN, TOP, sidebar, bottom - TOP, 7, PANEL);
        PhoneButton.rounded(graphics, canvasX, TOP, width - canvasX - MARGIN, bottom - TOP, 7, PANEL);
        graphics.text(font, "Аксессуары", MARGIN + 7, TOP + 5, TEXT, false);
        graphics.text(font, placements.size() + "/" + PhoneAccessories.LIMIT,
                MARGIN + sidebar - 23, TOP + 5, MUTED, false);
        var current = selected < 0 ? null : moving != null ? moving : placements.get(selected);
        graphics.text(font, current == null ? "Выбери крепление" : current.style().label,
                MARGIN + 7, inspectorY, MUTED, false);
        List<PhoneAccessories.Placement> shown = placements;
        if (moving != null && selected >= 0) {
            shown = new ArrayList<>(placements);
            shown.set(selected, moving);
        }
        viewport.draw(graphics, shown);
        if (current != null) {
            var point = viewport.screenPoint(current.point());
            if (viewport.visible(current, point)) {
                int x = Math.round(point.x), y = Math.round(point.y);
                graphics.fill(x - 6, y, x + 7, y + 1, ACCENT);
                graphics.fill(x, y - 6, x + 1, y + 7, ACCENT);
            }
        }
        graphics.centeredText(font, viewport.zoomPercent() + "%", (canvasX + width - MARGIN) / 2, bottom - 16, TEXT);
        var help = "ЛКМ крепит / двигает   ·   ПКМ вращает   ·   СКМ сдвигает   ·   Колесо зумит";
        graphics.centeredText(font, font.plainSubstrByWidth(help, width - 2 * MARGIN), width / 2, bottom + 7,
                MUTED);
        if (!status.isEmpty()) graphics.centeredText(font, status, width / 2, bottom + 18, ACCENT);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private EditorButton button(String label, int x, int y, int width, int height, Runnable action) {
        return addRenderableWidget(new EditorButton(label, x, y, width, height, action));
    }

    private static int swatch(PhoneAccessories.Style tool) {
        return switch (tool) {
            case STICKER -> 0xffffa17c;
            case RESIN -> 0xff8fe4d3;
            case HOLOGRAPHIC -> 0xffc7a6fa;
            case CHARM -> 0xffffd6a1;
            case POPSOCKET -> 0xffa4baff;
        };
    }

    private final class EditorButton extends Button {
        private boolean emphasis;
        private int swatch;

        EditorButton(String label, int x, int y, int width, int height, Runnable action) {
            super(x, y, width, height, Component.literal(label), button -> action.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            int fill = !active ? 0xff1b2737 : emphasis ? 0xff30505b : isHoveredOrFocused() ? 0xff35485e : 0xff233249;
            PhoneButton.rounded(g, getX(), getY(), getWidth(), getHeight(), 4, fill);
            int indent = swatch == 0 ? 0 : 13;
            if (swatch != 0) PhoneButton.circle(g, getX() + 6, getY() + (getHeight() - 5) / 2, 5, swatch);
            int textWidth = font.width(getMessage());
            float scale = Math.min(1, (getWidth() - indent - 4f) / Math.max(1, textWidth));
            g.pose().pushMatrix();
            g.pose().translate(getX() + (getWidth() + indent) / 2f, getY() + (getHeight() - 8 * scale) / 2f);
            g.pose().scale(scale, scale);
            g.centeredText(font, getMessage(), 0, 0, !active ? 0xff75869b : emphasis ? 0xffc3f1e7 : TEXT);
            g.pose().popMatrix();
        }
    }

    @Override
    public void removed() { viewport.close(); }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
