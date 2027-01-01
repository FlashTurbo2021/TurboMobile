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
    static final String APP = "editor3d";
    static final String TITLE = "3D-редактор";
    private static final int BACKGROUND = 0xff111318;
    private static final int PANEL = 0xff1b1e26;
    private static final int TEXT = 0xfff0f2f7;
    private static final int MUTED = 0xffb0b8c8;
    private static final int ACCENT = 0xffacc7ff;
    private static final int BORDER = 0xff383f4e;
    private static final int CONTROL = 0xff2b3240;
    private static final int HOVER = 0xff3f4a61;
    private static final int SELECTED = 0xff344a70;
    private static final int MARGIN = 9;
    private static final int TOP = 35;
    private static final int GAP = 3;
    private static final int BUTTON_HEIGHT = 17;
    private static final int ZOOM_BUTTON_WIDTH = 14;
    static final int CATALOG_ROW = 36;
    private static final String OCCUPIED = "Это место уже занято";

    private enum Filter {
        ALL("Все"), STICKERS("Стикеры"), CHARMS("Брелки"), GRIPS("Упоры");

        final String label;

        Filter(String label) { this.label = label; }

        boolean matches(PhoneAccessories.Design design) {
            return switch (this) {
                case ALL -> true;
                case STICKERS -> design.style != PhoneAccessories.Style.CHARM && design.style != PhoneAccessories.Style.POPSOCKET;
                case CHARMS -> design.style == PhoneAccessories.Style.CHARM;
                case GRIPS -> design.style == PhoneAccessories.Style.POPSOCKET;
            };
        }
    }

    private final PhoneScreen parent;
    private PhoneHandset handset;
    private String deviceName;
    private final PhoneAccessoryPreview viewport = new PhoneAccessoryPreview();
    private final List<PhoneAccessories.Placement> placements = new ArrayList<>();
    private final Map<String, PhoneAccessoryModel> models = new HashMap<>();
    private final List<EditorButton> alignment = new ArrayList<>();
    private final List<PaintButton> palette = new ArrayList<>();
    private final List<EditorButton> filters = new ArrayList<>();
    private PhoneAccessoryModel model;
    private PhoneAccessories.Design tool;
    private PhoneAccessories.Paint toolPaint = PhoneAccessories.Paint.ORIGINAL;
    private PhoneAccessories.Placement moving;
    private Filter filter = Filter.ALL;
    private EditorButton hinge, front, rear, option, previousOption, remove, grid;
    private KeyboardViewport keyboardViewport;
    private AccessoryCatalog catalog;
    private boolean unfolded, snapping, dragged, grabbedAnchor;
    private int selected = -1;
    private int dragButton = -1;
    private double pressX, pressY;
    private int railX, canvasWidth, bottom, inspectorY, paletteY, catalogTop, row, swatchesPerRow, zoomReadout, headerWidth;
    private String profile, status = "";

    private PhoneAccessoryEditor(PhoneScreen parent, PhoneHandset handset, String deviceName, boolean unfolded) {
        super(Component.literal(TITLE));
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
        var handset = PhoneHandset.from(phone, true);
        var editor = new PhoneAccessoryEditor(parent, handset, PhoneModelGallery.label(handset.model()),
                PhoneHandMode.unfolded(handset.model()));
        client.gui.setScreen(PhoneHandMode.smartphone(phone) ? editor : new PhoneModelGallery(editor));
    }

    PhoneHandset handset() { return handset; }

    boolean keyboardOnly() { return parent.handDisplay(); }

    void chooseHandset(PhoneModelGallery.Entry entry) {
        if (handset.equals(entry.handset())) return;
        handset = entry.handset();
        deviceName = entry.label();
        unfolded = entry.unfolded();
        models.clear();
        viewport.foldState(PhoneHandMode.openByDefault(handset.model()), unfolded);
        viewport.centerView();
        viewport.side(false);
        load();
    }

    @Override
    protected void init() {
        int filterMinimum = 0;
        for (var entry : Filter.values()) filterMinimum += buttonWidth(entry.label);
        int sidebar = Math.clamp(width / 3 + 9, Math.max(154, filterMinimum + 23), 224);
        railX = width - MARGIN - sidebar;
        canvasWidth = railX - MARGIN - 7;
        bottom = height - 19;
        int viewTop = TOP + 25;
        viewport.bounds(MARGIN + 1, viewTop, canvasWidth - 2, bottom - viewTop - 26);
        int done = buttonWidth("Готово") + 8;
        int grip = buttonWidth("В руке") + 8;
        int gallery = buttonWidth("Модели") + 8;
        int modelsX = width - MARGIN - done - grip - gallery - 2 * GAP;
        headerWidth = modelsX - MARGIN - 6;
        button("Модели", modelsX, 9, gallery, BUTTON_HEIGHT, () -> minecraft.gui.setScreen(new PhoneModelGallery(this)));
        button("В руке", modelsX + gallery + GAP, 9, grip, BUTTON_HEIGHT,
                () -> minecraft.gui.setScreen(new PhoneGripPreview(this, handset, deviceName, unfolded)));
        button("Готово", width - MARGIN - done, 9, done, BUTTON_HEIGHT, this::onClose).emphasis = true;

        int toolsX = railX + 7, toolsWidth = sidebar - 14;
        row = bottom - TOP < 172 ? 15 : 19;
        catalogTop = TOP + 42;
        double scroll = catalog == null ? 0 : catalog.scrollAmount();
        filters.clear();
        int filterX = toolsX;
        int filterExtra = toolsWidth - filterMinimum - (Filter.values().length - 1) * GAP;
        for (var entry : Filter.values()) {
            int space = filterExtra / Filter.values().length;
            if (entry == Filter.GRIPS) space += filterExtra % Filter.values().length;
            int filterWidth = buttonWidth(entry.label) + space;
            filters.add(button(entry.label, filterX, TOP + 19, filterWidth, BUTTON_HEIGHT, () -> filter(entry)));
            filterX += filterWidth + GAP;
        }
        catalog = addRenderableWidget(new AccessoryCatalog(toolsX, catalogTop, toolsWidth, 1));

        alignment.clear();
        int third = (toolsWidth - 6) / 3;
        alignment.add(button("По X", toolsX, 0, third, row - 2, () -> align(true, false)));
        alignment.add(button("По Y", toolsX + third + 3, 0, third, row - 2, () -> align(false, true)));
        alignment.add(button("В центр", toolsX + 2 * (third + 3), 0, toolsWidth - 2 * (third + 3), row - 2,
                () -> align(true, true)));
        alignment.get(0).setTooltip(Tooltip.create(Component.literal("На середину грани по горизонтали")));
        alignment.get(1).setTooltip(Tooltip.create(Component.literal("На середину грани по вертикали")));
        int previousWidth = 15;
        previousOption = button("‹", toolsX, 0, previousWidth, row - 2,
                () -> replace(placements.get(selected).adjustOption(-1)));
        previousOption.setTooltip(Tooltip.create(Component.literal("Предыдущий вариант")));
        int deleteWidth = buttonWidth("Удалить");
        option = button("", toolsX + previousWidth + GAP, 0, toolsWidth - deleteWidth - previousWidth - 2 * GAP, row - 2,
                () -> replace(placements.get(selected).nextOption()));
        remove = button("Удалить", toolsX + toolsWidth - deleteWidth, 0, deleteWidth, row - 2, this::removeSelected);
        remove.danger = true;

        palette.clear();
        int count = PhoneAccessories.Paint.PALETTE.size();
        swatchesPerRow = row == 15 ? count : count / 2;
        int spacing = (toolsWidth + 1) / swatchesPerRow;
        for (var paint : PhoneAccessories.Paint.PALETTE) {
            var swatch = new PaintButton(paint, toolsX + paint.ordinal() % swatchesPerRow * spacing, 0, spacing - 2);
            palette.add(addRenderableWidget(swatch));
        }

        boolean folding = PhoneHandMode.foldable(handset.model());
        int frontWidth = buttonWidth("Экран") - 2;
        int rearWidth = buttonWidth("Крышка") - 2;
        int hingeWidth = Math.max(buttonWidth("Разложить"), buttonWidth("Сложить")) - 2;
        int tabMinimum = frontWidth + GAP + rearWidth + (folding ? GAP + hingeWidth : 0);
        int tabExtra = Math.clamp((canvasWidth - 10 - tabMinimum) / (folding ? 3 : 2), 0, 12);
        frontWidth += tabExtra;
        rearWidth += tabExtra;
        int viewX = MARGIN + 5;
        front = button("Экран", viewX, TOP + 4, frontWidth, BUTTON_HEIGHT, () -> showSide(true));
        rear = button("Крышка", viewX + frontWidth + GAP, TOP + 4, rearWidth, BUTTON_HEIGHT, () -> showSide(false));
        hinge = null;
        if (folding) {
            hinge = button(foldLabel(), viewX + frontWidth + rearWidth + 2 * GAP, TOP + 4, hingeWidth + tabExtra, BUTTON_HEIGHT, () -> {
                var previous = model;
                var previousDesign = List.copyOf(placements);
                unfolded = !unfolded;
                load();
                viewport.moveHinge(unfolded, previous, unfolded ? placements : previousDesign);
                syncControls();
            });
        }
        keyboardViewport = keyboardOnly() ? addRenderableWidget(new KeyboardViewport(MARGIN + 1, viewTop,
                canvasWidth - 2, bottom - viewTop - 26)) : null;
        int controlY = bottom - 21;
        zoomReadout = PhoneTypography.controlWidth(font, "000%") + 2;
        button("−", viewX, controlY, ZOOM_BUTTON_WIDTH, BUTTON_HEIGHT, () -> viewport.zoom(-1))
                .setTooltip(Tooltip.create(Component.literal("Уменьшить")));
        int zoomInX = viewX + ZOOM_BUTTON_WIDTH + zoomReadout;
        button("+", zoomInX, controlY, ZOOM_BUTTON_WIDTH, BUTTON_HEIGHT, () -> viewport.zoom(1))
                .setTooltip(Tooltip.create(Component.literal("Приблизить")));
        int centerX = zoomInX + ZOOM_BUTTON_WIDTH + GAP;
        int gridWidth = buttonWidth("Сетка") - 2;
        int gridX = MARGIN + canvasWidth - gridWidth - 5;
        String centerLabel = gridX - centerX - GAP >= buttonWidth("По центру") - 2 ? "По центру" : "Центр";
        button(centerLabel, centerX, controlY, buttonWidth(centerLabel) - 2, BUTTON_HEIGHT, viewport::centerView)
                .setTooltip(Tooltip.create(Component.literal("Поставить выбранную сторону прямо по центру")));
        grid = button("Сетка", gridX, controlY, gridWidth, BUTTON_HEIGHT, () -> {
            snapping = !snapping;
            viewport.grid(snapping);
            syncControls();
        });
        grid.setTooltip(Tooltip.create(Component.literal("Показывать сетку и привязывать к шагу 1/16")));
        grid.emphasis = snapping;
        syncControls();
        catalog.setScrollAmount(scroll);
    }

    private void showSide(boolean screen) {
        viewport.side(screen);
        front.emphasis = screen;
        rear.emphasis = !screen;
        status = "";
    }

    private void filter(Filter next) {
        if (filter == next) return;
        filter = next;
        catalog.refresh();
        syncControls();
    }

    private String foldLabel() { return unfolded ? "Сложить" : "Разложить"; }

    private int buttonWidth(String text) { return PhoneTypography.controlWidth(font, text) + 8; }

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
        for (var button : alignment) button.active = button.visible = hasSelection;
        option.active = remove.active = previousOption.active = hasSelection;
        option.visible = remove.visible = previousOption.visible = hasSelection;
        var placement = hasSelection ? placements.get(selected) : null;
        if (hasSelection) option.setMessage(Component.literal(placement.style().optionLabel(placement.option())));
        var design = hasSelection ? placement.design() : tool;
        boolean pigment = design != null && design.paintable();
        int paletteHeight = pigment ? 10 + Math.ceilDiv(palette.size(), swatchesPerRow) * 12 : 0;
        inspectorY = bottom - 22 - (hasSelection ? row * 2 : 0) - paletteHeight;
        catalog.setHeight(Math.max(15, inspectorY - catalogTop - 4));
        catalog.setScrollAmount(catalog.scrollAmount());
        int controlsY = inspectorY + 17;
        for (var button : alignment) button.setY(controlsY);
        option.setY(controlsY + row);
        previousOption.setY(controlsY + row);
        remove.setY(controlsY + row);
        paletteY = controlsY + (hasSelection ? row * 2 : 0);
        for (var swatch : palette) {
            swatch.visible = swatch.active = pigment;
            swatch.setY(paletteY + 9 + swatch.pigment.ordinal() / swatchesPerRow * 12);
        }
        for (var entry : Filter.values()) filters.get(entry.ordinal()).emphasis = filter == entry;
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
        placements.addAll(PhoneAccessoryStore.local(profile));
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
        } else {
            front.emphasis = rear.emphasis = false;
            viewport.orbit(dx, dy);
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
        if (event.isEscape() && (tool != null || keyboardViewport != null && keyboardViewport.isFocused() && selected >= 0)) {
            tool = null;
            status = "";
            select(-1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, height, BACKGROUND);
        var label = deviceName + (hinge == null ? "" : unfolded ? " · раскрыт" : " · сложен");
        PhoneTypography.left(graphics, font, title.getString(), MARGIN, 6, 12, headerWidth, TEXT);
        PhoneTypography.left(graphics, font, label, MARGIN, 21, 8, headerWidth, MUTED);
        int railWidth = width - railX - MARGIN;
        panel(graphics, MARGIN, TOP, canvasWidth, bottom - TOP);
        panel(graphics, railX, TOP, railWidth, bottom - TOP);
        PhoneTypography.left(graphics, font, "Аксессуары", railX + 8, TOP + 7, 10, railWidth - 48, TEXT);
        PhoneTypography.control(graphics, font, placements.size() + " / " + PhoneAccessories.LIMIT,
                width - MARGIN - 39, TOP + 3, 34, 17, MUTED);
        graphics.fill(railX + 7, inspectorY, width - MARGIN - 7, inspectorY + 1, BORDER);

        var current = selected < 0 ? null : placements.get(selected);
        String inspector = current != null ? current.design().label : tool != null ? tool.label : "Выбери аксессуар";
        PhoneTypography.fixedLeft(graphics, font, inspector, railX + 8, inspectorY + 2, 14, railWidth - 16,
                current != null || tool != null ? TEXT : MUTED);
        if (palette.getFirst().visible) {
            var color = current != null ? current.paint() : toolPaint;
            PhoneTypography.fixedLeft(graphics, font, color.label, railX + 8, paletteY, 8, railWidth - 16, MUTED);
        }

        List<PhoneAccessories.Placement> shown = placements;
        boolean blocked = moving != null && occupied(moving, selected);
        if (moving != null && selected >= 0 && !blocked) {
            shown = new ArrayList<>(placements);
            shown.set(selected, moving);
        }
        if (keyboardViewport != null) {
            mouseX = keyboardViewport.isFocused() ? keyboardViewport.aimX : -1;
            mouseY = keyboardViewport.isFocused() ? keyboardViewport.aimY : -1;
        }
        var hover = tool != null && dragButton < 0 ? viewport.pick(mouseX, mouseY) : null;
        var ghost = blocked ? moving : hover == null ? null : model.place(tool, hover, 0, toolPaint, snapping);
        String hint = status;
        if (hover != null) {
            blocked = ghost != null && (occupied(ghost, -1) || placements.size() == PhoneAccessories.LIMIT);
            if (ghost == null) hint = placementHint(tool.style, hover);
            else if (occupied(ghost, -1)) hint = OCCUPIED;
            else if (blocked) hint = "Все семь креплений заняты";
            else hint = keyboardViewport == null ? "ЛКМ · закрепить" : "Enter · закрепить";
        }
        viewport.draw(graphics, shown, ghost, blocked);
        if (current != null && moving == null) drawSelection(graphics, current);
        if (hint.isEmpty() && tool != null) hint = tool.style == PhoneAccessories.Style.CHARM
                ? "Выбери ребро или крышку для шнурка" : "Выбери место на корпусе · Esc отменяет";
        if (!hint.isEmpty()) {
            int pill = Math.min(canvasWidth - 12, PhoneTypography.controlWidth(font, hint) + 10);
            PhoneButton.rounded(graphics, MARGIN + 6, TOP + 30, pill, 16, 3, 0xe8232c3c);
            PhoneTypography.fixedLeft(graphics, font, hint, MARGIN + 11, TOP + 30, 16, pill - 10,
                    blocked ? 0xffffb3ac : ACCENT);
        }
        PhoneTypography.control(graphics, font, viewport.zoomPercent() + "%", MARGIN + 5 + ZOOM_BUTTON_WIDTH,
                bottom - 21, zoomReadout, BUTTON_HEIGHT, TEXT);
        var help = keyboardViewport != null ? "Tab · выбор   Стрелки · прицел   Shift + стрелки · вращение   Enter · действие"
                : tool == null ? "ЛКМ или ПКМ — вращение   ·   СКМ — сдвиг   ·   Колесо — масштаб"
                : "ЛКМ — закрепить   ·   ПКМ — вращение   ·   Esc — отменить";
        PhoneTypography.fixedLeft(graphics, font, help, MARGIN, bottom + 3, 11, width - 2 * MARGIN, MUTED);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private static void panel(GuiGraphicsExtractor graphics, int x, int y, int width, int height) {
        PhoneButton.rounded(graphics, x, y, width, height, 5, BORDER);
        PhoneButton.rounded(graphics, x + 1, y + 1, width - 2, height - 2, 4, PANEL);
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

    private final class KeyboardViewport extends Button {
        private int aimX, aimY;

        KeyboardViewport(int x, int y, int w, int h) {
            super(x, y, w, h, Component.literal("Модель телефона"), button -> {}, DEFAULT_NARRATION);
            aimX = x + w / 2;
            aimY = y + h / 2;
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (event.isConfirmation()) {
                if (tool != null) attach(aimX, aimY);
                else {
                    int hit = viewport.accessoryAt(aimX, aimY, placements);
                    if (hit >= 0 || selected < 0 || model == null) select(hit);
                    else {
                        var entry = placements.get(selected);
                        var surface = viewport.pick(aimX, aimY);
                        var placed = model.place(entry.design(), surface, entry.option(), entry.paint(), snapping);
                        if (placed == null) status = placementHint(entry.style(), surface);
                        else if (occupied(placed, selected)) status = OCCUPIED;
                        else replace(placed);
                    }
                }
                return true;
            }
            int dx = (event.key() == InputConstants.KEY_RIGHT ? 1 : 0) - (event.key() == InputConstants.KEY_LEFT ? 1 : 0);
            int dy = (event.key() == InputConstants.KEY_DOWN ? 1 : 0) - (event.key() == InputConstants.KEY_UP ? 1 : 0);
            if (dx == 0 && dy == 0) return false;
            if (event.hasShiftDown()) {
                front.emphasis = rear.emphasis = false;
                viewport.orbit(dx * 7, dy * 7);
            } else if (event.hasControlDown()) viewport.pan(dx * 5, dy * 5);
            else {
                aimX = Math.clamp(aimX + dx * 3, getX() + 5, getRight() - 6);
                aimY = Math.clamp(aimY + dy * 3, getY() + 5, getBottom() - 6);
                status = "";
            }
            return true;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mx, int my, float delta) {
            if (!isFocused()) return;
            PhoneButton.focusRing(graphics, getX(), getY(), getWidth(), getHeight(), MUTED);
            graphics.fill(aimX - 4, aimY, aimX + 5, aimY + 1, ACCENT);
            graphics.fill(aimX, aimY - 4, aimX + 1, aimY + 5, ACCENT);
        }
    }

    private final class AccessoryCatalog extends ObjectSelectionList<AccessoryCatalog.Card> {
        AccessoryCatalog(int x, int y, int w, int h) {
            super(Minecraft.getInstance(), w, h, y, CATALOG_ROW);
            setX(x);
            centerListVertically = false;
            setMessage(Component.literal("Каталог аксессуаров"));
            refresh();
        }

        void refresh() {
            setFocused(null);
            setSelected(null);
            replaceEntries(PhoneAccessories.Design.CATALOG.stream().filter(filter::matches).map(Card::new).toList());
            setScrollAmount(0);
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
            PhoneButton.rounded(g, x, getY(), 3, getHeight(), 1, BACKGROUND);
            PhoneButton.rounded(g, x, y, 3, scrollerHeight(), 1, 0xff79869f);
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
                if (keyboardViewport != null) PhoneAccessoryEditor.this.setFocused(keyboardViewport);
                return true;
            }

            @Override
            public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
                int x = getX(), y = getY(), w = getWidth(), h = getHeight() - 3;
                boolean armed = tool == design;
                int fill = armed ? SELECTED : hovered ? HOVER : CONTROL;
                PhoneButton.rounded(g, x, y, w, h, 3, fill);
                if (isFocused()) PhoneButton.focusRing(g, x, y, w, h, MUTED);
                if (armed) g.fill(x + 1, y + 5, x + 3, y + h - 5, ACCENT);
                PhoneButton.rounded(g, x + 5, y + 3, 30, h - 6, 3, BACKGROUND);
                viewport.thumbnail(g, design, x + 5, y + (h - 30) / 2, 30);
                PhoneTypography.fixedLeft(g, font, design.label, x + 40, y + 4, 12, w - 45, TEXT);
                PhoneTypography.fixedLeft(g, font, design.style.label, x + 40, y + 17, 12, w - 45, armed ? ACCENT : MUTED);
                if (hovered && PhoneTypography.controlWidth(font, design.label) > w - 45) {
                    g.setTooltipForNextFrame(font, Component.literal(design.label), mouseX, mouseY);
                }
            }
        }
    }

    private final class PaintButton extends Button {
        private final PhoneAccessories.Paint pigment;

        PaintButton(PhoneAccessories.Paint pigment, int x, int y, int width) {
            super(x, y, width, 9, Component.literal(pigment.label), button -> paint(pigment), DEFAULT_NARRATION);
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
        private boolean emphasis, danger;

        EditorButton(String label, int x, int y, int width, int height, Runnable action) {
            super(x, y, width, height, Component.literal(label), button -> action.run(), DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float tick) {
            int fill = emphasis ? ACCENT : isHoveredOrFocused() ? HOVER : CONTROL;
            if (danger) fill = isHoveredOrFocused() ? 0xff69433d : 0xff49332e;
            PhoneButton.rounded(g, getX(), getY(), getWidth(), getHeight(), 3, fill);
            if (isFocused()) PhoneButton.focusRing(g, getX(), getY(), getWidth(), getHeight(), emphasis ? SELECTED : ACCENT);
            PhoneTypography.control(g, font, getMessage().getString(), getX(), getY(), getWidth(), getHeight(),
                    emphasis ? 0xff15243b : danger ? 0xffffc4b8 : TEXT);
        }
    }

    @Override
    public void removed() { viewport.close(); }

    @Override
    public void onClose() { parent.restoreLauncher(); }

    @Override
    public boolean isPauseScreen() { return false; }
}
