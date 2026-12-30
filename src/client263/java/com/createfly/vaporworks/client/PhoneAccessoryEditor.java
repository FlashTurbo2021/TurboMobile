package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.ClientMod;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class PhoneAccessoryEditor extends Screen {
    private static final int PANEL = 0xff1a222d;
    private static final int TEXT = 0xffeef3f8;
    private static final int MUTED = 0xffa7b6c8;
    private static final int ACCENT = 0xffa4e7d0;
    private static final int BORDER = 0xff354252;
    private static final int MARGIN = 10;
    private static final int TOP = 38;
    private static final String OCCUPIED = "Это место уже занято";

    private final PhoneScreen parent;
    private final PhoneHandset handset;
    private final String deviceName;
    private final PhoneAccessoryPreview viewport = new PhoneAccessoryPreview();
    private final List<PhoneAccessories.Placement> placements = new ArrayList<>();
    private final Map<String, PhoneAccessoryModel> models = new HashMap<>();
    private final List<EditorButton> alignment = new ArrayList<>();
    private final List<PaintButton> palette = new ArrayList<>();
    private PhoneAccessoryModel model;
    private PhoneAccessories.Design tool;
    private PhoneAccessories.Paint toolPaint = PhoneAccessories.Paint.ORIGINAL;
    private PhoneAccessories.Placement moving;
    private EditorButton hinge, option, remove, grid;
    private AccessoryCatalog catalog;
    private boolean unfolded, snapping, dragged, grabbedAnchor;
    private int selected = -1;
    private int dragButton = -1;
    private double pressX, pressY;
    private int railX, canvasWidth, bottom, inspectorY, paletteY;
    private String profile, status = "";

    private PhoneAccessoryEditor(PhoneScreen parent, PhoneHandset handset, String deviceName, boolean unfolded) {
        super(Component.literal("3D-редактор"));
        this.parent = parent;
        this.handset = handset;
        this.deviceName = deviceName;
        this.unfolded = unfolded;
        viewport.foldState(PhoneHandMode.openByDefault(handset.model()), unfolded);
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
        boolean unfolded = PhoneCallView.localHolding(client) ? PhoneHandMode.unfolded()
                : PhoneHandMode.openByDefault(handset.model());
        client.gui.setScreen(new PhoneAccessoryEditor(parent, handset, ClientMod.device(phone).model().label(), unfolded));
    }

    @Override
    protected void init() {
        int sidebar = Math.clamp(width * 3 / 10, 122, 202);
        railX = width - MARGIN - sidebar;
        canvasWidth = railX - 2 * MARGIN + 2;
        bottom = height - 21;
        int viewTop = TOP + 26;
        viewport.bounds(MARGIN + 1, viewTop, canvasWidth - 2, bottom - viewTop - 25);
        button("Готово", width - MARGIN - 64, 8, 64, 21, this::onClose).emphasis = true;

        int toolsX = railX + 6, toolsWidth = sidebar - 12;
        int row = bottom - TOP < 150 ? 16 : 20;
        inspectorY = Math.max(TOP + 50, bottom - 3 * row - 36);
        int catalogTop = TOP + 21;
        double scroll = catalog == null ? 0 : catalog.scrollAmount();
        catalog = addRenderableWidget(new AccessoryCatalog(toolsX, catalogTop, toolsWidth, inspectorY - catalogTop - 4));
        catalog.setScrollAmount(scroll);

        int ry = inspectorY + 15;
        alignment.clear();
        int third = (toolsWidth - 6) / 3;
        alignment.add(button("По X", toolsX, ry, third, row - 3, () -> align(true, false)));
        alignment.add(button("По Y", toolsX + third + 3, ry, third, row - 3, () -> align(false, true)));
        alignment.add(button("В центр", toolsX + 2 * (third + 3), ry, toolsWidth - 2 * (third + 3), row - 3,
                () -> align(true, true)));
        alignment.get(0).setTooltip(Tooltip.create(Component.literal("На середину грани по горизонтали")));
        alignment.get(1).setTooltip(Tooltip.create(Component.literal("На середину грани по вертикали")));
        ry += row;
        option = button("", toolsX, ry, toolsWidth, row - 3, () -> replace(placements.get(selected).nextOption()));
        ry += row;
        int half = (toolsWidth - 3) / 2;
        grid = button("Сетка", toolsX, ry, half, row - 3, () -> {
            snapping = !snapping;
            viewport.grid(snapping);
            syncControls();
        });
        grid.setTooltip(Tooltip.create(Component.literal("Привязывать крепления к шагу 1/16")));
        remove = button("Удалить", toolsX + half + 3, ry, toolsWidth - half - 3, row - 3, this::removeSelected);

        palette.clear();
        int count = PhoneAccessories.Paint.PALETTE.size();
        int spacing = (toolsWidth + 1) / count;
        paletteY = ry + row + 1;
        for (var paint : PhoneAccessories.Paint.PALETTE) {
            var swatch = new PaintButton(paint, toolsX + paint.ordinal() * spacing, paletteY + 9, spacing - 1);
            palette.add(addRenderableWidget(swatch));
        }

        boolean folding = PhoneHandMode.foldable(handset.model());
        int tabs = folding ? 3 : 2;
        int tab = Math.min(76, (canvasWidth - 18) / 3);
        int viewX = MARGIN + (canvasWidth - (tabs * tab + (tabs - 1) * 3)) / 2;
        button("Экран", viewX, TOP + 5, tab, 17, () -> showSide(true));
        button("Крышка", viewX + tab + 3, TOP + 5, tab, 17, () -> showSide(false));
        hinge = null;
        if (folding) {
            hinge = button(foldLabel(), viewX + 2 * (tab + 3), TOP + 5, tab, 17, () -> {
                unfolded = !unfolded;
                load();
                viewport.moveHinge(unfolded);
                syncControls();
            });
        }
        int zoomX = MARGIN + canvasWidth / 2;
        button("−", zoomX - 55, bottom - 21, 21, 16, () -> viewport.zoom(-1))
                .setTooltip(Tooltip.create(Component.literal("Уменьшить")));
        button("+", zoomX + 2, bottom - 21, 21, 16, () -> viewport.zoom(1))
                .setTooltip(Tooltip.create(Component.literal("Приблизить")));
        button("По центру", zoomX + 30, bottom - 21, 53, 16, viewport::centerView);
        syncControls();
    }

    private void showSide(boolean screen) {
        viewport.side(screen);
        status = "";
    }

    private String foldLabel() { return unfolded ? "Сложить" : "Разложить"; }

    private void load() {
        profile = PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null, unfolded);
        placements.clear();
        placements.addAll(PhoneAccessoryStore.local(profile));
        selected = -1;
        tool = null;
        moving = null;
        status = "";
        try {
            model = models.computeIfAbsent(profile, key -> PhoneAccessoryModel.load(key, handset));
        } catch (RuntimeException error) {
            ClientMod.LOG.warn("Cannot preview handset {}", profile, error);
            model = null;
            status = "Не удалось открыть модель";
        }
        viewport.model(model);
        viewport.designChanged(placements);
    }

    private void choose(PhoneAccessories.Design design) {
        tool = design;
        toolPaint = PhoneAccessories.Paint.ORIGINAL;
        status = "";
        select(-1);
    }

    private void select(int index) {
        selected = index;
        syncControls();
    }

    private void syncControls() {
        boolean hasSelection = selected >= 0;
        for (var button : alignment) button.active = hasSelection;
        option.active = remove.active = hasSelection;
        var placement = hasSelection ? placements.get(selected) : null;
        option.setMessage(Component.literal(hasSelection ? placement.style().optionLabel(placement.option()) : "Параметры"));
        var style = hasSelection ? placement.style() : tool == null ? null : tool.style;
        for (var swatch : palette) swatch.visible = swatch.active = style != null && style.paintable();
        grid.emphasis = snapping;
        if (hinge != null) hinge.setMessage(Component.literal(foldLabel()));
    }

    private void paint(PhoneAccessories.Paint paint) {
        if (selected >= 0) replace(placements.get(selected).repaint(paint));
        else toolPaint = paint;
    }

    private void save(List<PhoneAccessories.Placement> next, int selectedAfterSave) {
        if (!PhoneAccessoryStore.save(profile, next)) {
            status = "Не удалось сохранить";
            return;
        }
        placements.clear();
        placements.addAll(next);
        tool = null;
        status = "";
        select(selectedAfterSave);
        viewport.designChanged(placements);
    }

    private void replace(PhoneAccessories.Placement entry) {
        if (selected < 0) return;
        var next = new ArrayList<>(placements);
        next.set(selected, entry);
        save(next, selected);
    }

    private void align(boolean horizontal, boolean vertical) {
        if (selected < 0 || model == null) return;
        var adjusted = model.align(placements.get(selected), horizontal, vertical);
        if (adjusted == null) status = "Здесь нет места для крепления";
        else if (occupied(adjusted, selected)) status = OCCUPIED;
        else replace(adjusted);
    }

    private void removeSelected() {
        if (selected < 0) return;
        var next = new ArrayList<>(placements);
        next.remove(selected);
        save(next, -1);
    }

    private boolean occupied(PhoneAccessories.Placement candidate, int except) {
        for (int i = 0; i < placements.size(); i++) {
            if (i != except && candidate.overlaps(placements.get(i))) return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        if (!viewport.contains(event.x(), event.y())) return false;
        int button = event.button();
        if (button != InputConstants.MOUSE_BUTTON_LEFT && button != InputConstants.MOUSE_BUTTON_RIGHT
                && button != InputConstants.MOUSE_BUTTON_MIDDLE) return false;
        pressX = event.x();
        pressY = event.y();
        dragButton = button;
        dragged = grabbedAnchor = false;
        status = "";
        if (button == InputConstants.MOUSE_BUTTON_LEFT && tool == null) {
            int hit = viewport.accessoryAt(pressX, pressY, placements);
            grabbedAnchor = hit >= 0;
            select(hit);
        }
        return true;
    }

    private void attach(double x, double y) {
        if (model == null || tool == null) return;
        var hit = viewport.pick(x, y);
        if (hit == null) return;
        var item = model.place(tool, hit, 0, toolPaint, snapping);
        if (item == null) status = placementHint(tool.style, hit);
        else if (occupied(item, -1)) status = OCCUPIED;
        else if (placements.size() == PhoneAccessories.LIMIT) status = "Все семь креплений заняты";
        else {
            var next = new ArrayList<>(placements);
            next.add(item);
            save(next, next.size() - 1);
        }
    }

    private static String placementHint(PhoneAccessories.Style style, PhoneAccessoryModel.Hit hit) {
        if (hit != null && hit.onScreen()) return "На экран крепить нельзя";
        return switch (style) {
            case CHARM -> "Выбери ребро или крышку для шнурка";
            case POPSOCKET -> "Выбери ровное место на задней крышке";
            default -> "Выбери поверхность корпуса";
        };
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragButton != event.button()) return super.mouseDragged(event, dx, dy);
        if (!dragged && Math.hypot(event.x() - pressX, event.y() - pressY) < 3) return true;
        dragged = true;
        if (dragButton == InputConstants.MOUSE_BUTTON_MIDDLE) viewport.pan(dx, dy);
        else if (grabbedAnchor && selected >= 0 && model != null) {
            var entry = placements.get(selected);
            var hit = viewport.pick(event.x(), event.y());
            moving = model.place(entry.design(), hit, entry.option(), entry.paint(), snapping);
            status = moving == null ? placementHint(entry.style(), hit) : occupied(moving, selected) ? OCCUPIED : "";
            viewport.changed();
        } else viewport.orbit(dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragButton != event.button()) return super.mouseReleased(event);
        dragButton = -1;
        if (moving != null && selected >= 0) {
            var entry = moving;
            moving = null;
            var hit = viewport.pick(event.x(), event.y());
            var target = model.place(entry.design(), hit, entry.option(), entry.paint(), snapping);
            if (target == null) status = placementHint(entry.style(), hit);
            else if (occupied(target, selected)) status = OCCUPIED;
            else replace(target);
            viewport.changed();
        } else if (!dragged && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            attach(event.x(), event.y());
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
        if (event.isEscape() && tool != null) {
            tool = null;
            status = "";
            syncControls();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, 0xff111820);
        var label = deviceName + (hinge == null ? "" : unfolded ? " · раскрыт" : " · сложен");
        PhoneTypography.left(graphics, font, title.getString(), MARGIN, 7, 13, width - MARGIN * 3 - 64, TEXT);
        PhoneTypography.left(graphics, font, label, MARGIN, 24, 8, width - MARGIN * 3 - 64, MUTED);
        PhoneButton.rounded(graphics, MARGIN, TOP, canvasWidth, bottom - TOP, 6, PANEL);
        PhoneButton.rounded(graphics, railX, TOP, width - railX - MARGIN, bottom - TOP, 6, PANEL);
        PhoneTypography.left(graphics, font, "Аксессуары", railX + 9, TOP + 7, 9,
                width - railX - MARGIN - 38, TEXT);
        PhoneTypography.centered(graphics, font, placements.size() + "/" + PhoneAccessories.LIMIT,
                width - MARGIN - 17, TOP + 7, 8, 24, MUTED);
        graphics.fill(MARGIN + 6, TOP + 24, MARGIN + canvasWidth - 6, TOP + 25, BORDER);
        graphics.fill(railX + 6, inspectorY, width - MARGIN - 6, inspectorY + 1, BORDER);

        var current = selected < 0 ? null : placements.get(selected);
        String inspector = current != null ? current.design().label : tool != null ? tool.label : "Размещение";
        int railWidth = width - railX - MARGIN;
        PhoneTypography.left(graphics, font, inspector, railX + 8, inspectorY + 5, 8, railWidth - 16, MUTED);
        if (palette.getFirst().visible) {
            var color = current != null ? current.paint() : toolPaint;
            PhoneTypography.left(graphics, font, color.label, railX + 8, paletteY, 7, railWidth - 16, MUTED);
        }

        List<PhoneAccessories.Placement> shown = placements;
        boolean blocked = moving != null && occupied(moving, selected);
        if (moving != null && selected >= 0 && !blocked) {
            shown = new ArrayList<>(placements);
            shown.set(selected, moving);
        }
        var hover = tool != null && dragButton < 0 ? viewport.pick(mouseX, mouseY) : null;
        var ghost = blocked ? moving : hover == null ? null : model.place(tool, hover, 0, toolPaint, snapping);
        String hint = status;
        if (hover != null) {
            blocked = ghost != null && (occupied(ghost, -1) || placements.size() == PhoneAccessories.LIMIT);
            if (ghost == null) hint = placementHint(tool.style, hover);
            else if (occupied(ghost, -1)) hint = OCCUPIED;
            else if (blocked) hint = "Все семь креплений заняты";
            else hint = "ЛКМ · закрепить";
        }
        viewport.draw(graphics, shown, ghost, blocked);
        if (current != null && moving == null) drawSelection(graphics, current);
        if (hint.isEmpty() && tool != null) hint = tool.style == PhoneAccessories.Style.CHARM
                ? "Выбери ребро или крышку для шнурка" : "Выбери место на корпусе · Esc отменяет";
        if (!hint.isEmpty()) {
            int pill = Math.min(canvasWidth - 12, font.width(hint) + 10);
            PhoneButton.rounded(graphics, MARGIN + 6, TOP + 32, pill, 17, 4, 0xe8202c3b);
            PhoneTypography.left(graphics, font, hint, MARGIN + 11, TOP + 37, 8, pill - 10, blocked ? 0xffffb3ac : ACCENT);
        }
        PhoneTypography.centered(graphics, font, viewport.zoomPercent() + "%", MARGIN + canvasWidth / 2 - 16,
                bottom - 17, 7, 31, TEXT);
        var help = "Перетаскивание вращает телефон   ·   Колесо — зум   ·   СКМ — сдвиг";
        PhoneTypography.left(graphics, font, help, MARGIN, bottom + 6, 7, width - 2 * MARGIN, MUTED);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawSelection(GuiGraphicsExtractor graphics, PhoneAccessories.Placement accessory) {
        var point = viewport.screenPoint(accessory.point());
        if (!viewport.visible(accessory, point)) return;
        int x = Math.round(point.x), y = Math.round(point.y);
        if (!viewport.contains(x - 5, y - 5) || !viewport.contains(x + 5, y + 5)) return;
        graphics.fill(x - 5, y - 5, x - 2, y - 4, ACCENT);
        graphics.fill(x - 5, y - 5, x - 4, y - 2, ACCENT);
        graphics.fill(x + 3, y + 4, x + 6, y + 5, ACCENT);
        graphics.fill(x + 5, y + 2, x + 6, y + 5, ACCENT);
    }

    private EditorButton button(String label, int x, int y, int width, int height, Runnable action) {
        return addRenderableWidget(new EditorButton(label, x, y, width, height, action));
    }

    private final class AccessoryCatalog extends ObjectSelectionList<AccessoryCatalog.Card> {
        AccessoryCatalog(int x, int y, int w, int h) {
            super(Minecraft.getInstance(), w, h, y, 37);
            setX(x);
            centerListVertically = false;
            setMessage(Component.literal("Каталог аксессуаров"));
            for (var design : PhoneAccessories.Design.CATALOG) addEntry(new Card(design));
        }

        @Override public int getRowLeft() { return getX(); }
        @Override public int getRowWidth() { return getWidth() - 8; }
        @Override protected int scrollBarX() { return getRight() - 4; }
        @Override protected void extractListBackground(GuiGraphicsExtractor g) {}
        @Override protected void extractListSeparators(GuiGraphicsExtractor g) {}

        @Override
        protected void extractScrollbar(GuiGraphicsExtractor g, int mx, int my) {
            if (!scrollable()) return;
            int x = scrollBarX(), y = scrollBarY();
            PhoneButton.rounded(g, x, getY(), 4, getHeight(), 2, 0xff111a28);
            PhoneButton.rounded(g, x, y, 4, scrollerHeight(), 2, 0xff697e98);
        }

        @Override
        protected void extractSelection(GuiGraphicsExtractor g, Card card, int color) {}

        final class Card extends ObjectSelectionList.Entry<Card> {
            private final PhoneAccessories.Design design;

            Card(PhoneAccessories.Design design) { this.design = design; }

            @Override
            public Component getNarration() { return Component.literal(design.label + ". " + design.style.label); }

            @Override
            public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
                if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return false;
                choose(design);
                return true;
            }

            @Override
            public boolean keyPressed(KeyEvent event) {
                if (!event.isConfirmation()) return false;
                choose(design);
                return true;
            }

            @Override
            public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
                int x = getX(), y = getY(), w = getWidth(), h = getHeight() - 3;
                boolean armed = tool == design;
                int fill = armed ? 0xff293f3b : hovered ? 0xff2e3b4a : 0xff222c39;
                PhoneButton.rounded(g, x, y, w, h, 4, fill);
                if (isFocused()) PhoneButton.focusRing(g, x, y, w, h, MUTED);
                if (armed) g.fill(x + 2, y + 6, x + 4, y + h - 6, ACCENT);
                PhoneButton.rounded(g, x + 6, y + 3, 28, h - 6, 4, 0xff151e28);
                viewport.thumbnail(g, design, x + 6, y + (h - 28) / 2, 28);
                PhoneTypography.left(g, font, design.label, x + 40, y + 7, 8, w - 45, TEXT);
                PhoneTypography.left(g, font, design.style.label, x + 40, y + 21, 7, w - 45, MUTED);
            }
        }
    }

    private final class PaintButton extends Button {
        private final PhoneAccessories.Paint pigment;

        PaintButton(PhoneAccessories.Paint pigment, int x, int y, int width) {
            super(x, y, width, 10, Component.literal(pigment.label), button -> paint(pigment), DEFAULT_NARRATION);
            this.pigment = pigment;
            setTooltip(Tooltip.create(getMessage()));
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            var placement = selected < 0 ? null : placements.get(selected);
            var design = placement == null ? tool : placement.design();
            if (design == null) return;
            boolean picked = pigment == (placement == null ? toolPaint : placement.paint());
            PhoneButton.rounded(g, getX(), getY(), getWidth(), getHeight(), 2, pigment.tint(design.color));
            if (picked || isHoveredOrFocused()) PhoneButton.focusRing(g, getX(), getY(), getWidth(), getHeight(), TEXT);
        }
    }

    private final class EditorButton extends Button {
        private boolean emphasis;

        EditorButton(String label, int x, int y, int width, int height, Runnable action) {
            super(x, y, width, height, Component.literal(label), button -> action.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            int fill = !active ? 0xff202a3a : emphasis ? 0xff2e514d : isHoveredOrFocused() ? 0xff394b61 : 0xff28374b;
            PhoneButton.rounded(g, getX(), getY(), getWidth(), getHeight(), 4, fill);
            if (isFocused()) PhoneButton.focusRing(g, getX(), getY(), getWidth(), getHeight(), ACCENT);
            PhoneTypography.centered(g, font, getMessage().getString(), getX() + getWidth() / 2,
                    getY() + (getHeight() - 8) / 2, 8, getWidth() - 5, !active ? 0xff8193a9 : emphasis ? ACCENT : TEXT);
        }
    }

    @Override
    public void removed() { viewport.close(); }

    @Override
    public void onClose() { minecraft.gui.setScreen(parent); }

    @Override
    public boolean isPauseScreen() { return false; }
}
