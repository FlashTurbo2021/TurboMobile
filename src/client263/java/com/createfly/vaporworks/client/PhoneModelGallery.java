package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.Catalog;
import com.createfly.vaporworks.clientonly.ClientMod;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** One selection screen for every handset, using both faces of its baked model. */
final class PhoneModelGallery extends Screen {
    private static final Identifier ATLAS = Identifier.fromNamespaceAndPath("vaporworks", "handset_gallery");
    private static final int COLUMNS = 4;
    private static final int THUMB = 128;
    private static final int ATLAS_WIDTH = COLUMNS * THUMB * 2;
    private static final int MARGIN = 9;
    private static final int GAP = 5;
    private static final int TOP = 32;

    record Entry(PhoneHandset handset, String label, boolean unfolded) {}

    private final PhoneAccessoryEditor editor;
    private List<Entry> entries = List.of();
    private boolean atlasReady;

    PhoneModelGallery(PhoneAccessoryEditor editor) {
        super(Component.literal("Модели телефонов"));
        this.editor = editor;
    }

    boolean keyboardOnly() { return editor.keyboardOnly(); }

    static String label(String model) {
        return switch (model) {
            case "handset_001" -> "iPhone 18 Pro";
            case "handset_002" -> "TurboMobile";
            case "handset_003" -> "Pixel 10";
            case "handset_004" -> "iPhone · 004";
            case "handset_005" -> "iPhone 18 Pro Max";
            case "handset_006" -> "OnePlus 15";
            case "handset_007" -> "Xiaomi 17 Ultra";
            case "handset_009" -> "Galaxy Z Flip";
            case "handset_010" -> "Galaxy Z Fold";
            case "handset_011" -> "OPPO Find X8 Ultra";
            case "handset_012" -> "HONOR Magic7 Pro";
            default -> Catalog.parse(model).model().label();
        };
    }

    @Override
    protected void init() {
        if (entries.isEmpty()) entries = entries();
        int rows = Math.ceilDiv(entries.size(), COLUMNS);
        addRenderableWidget(new PhoneButton("Назад", width - MARGIN - 53, 8, 53, 17, this::onClose)
                .secondary(0xff303a4d, 0xfff0f3f8));
        int availableWidth = width - 2 * MARGIN + GAP;
        int availableHeight = height - TOP - MARGIN + GAP;
        for (int i = 0; i < entries.size(); i++) {
            int column = i % COLUMNS, row = i / COLUMNS;
            int x = MARGIN + availableWidth * column / COLUMNS;
            int y = TOP + availableHeight * row / rows;
            int w = MARGIN + availableWidth * (column + 1) / COLUMNS - x - GAP;
            int h = TOP + availableHeight * (row + 1) / rows - y - GAP;
            addRenderableWidget(new Card(i, x, y, w, h));
        }
    }

    private List<Entry> entries() {
        var available = new HashMap<String, PhoneHandset>();
        if (minecraft.player != null) {
            var inventory = minecraft.player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                var stack = inventory.getItem(i);
                if (!PhoneHandMode.smartphone(stack)) continue;
                var handset = PhoneHandset.from(stack, true);
                available.putIfAbsent(handset.model(), handset);
            }
        }
        available.put(editor.handset().model(), editor.handset());
        return Catalog.MODELS.stream()
                .filter(model -> model.kind().equals("phone") && PhoneAccessoryStore.supported(model.id()))
                .sorted(Comparator.comparing(Catalog.Model::id))
                .map(model -> new Entry(available.getOrDefault(model.id(),
                        new PhoneHandset(model.id(), PhoneClient.modelColor(model.id()), null)),
                        label(model.id()), PhoneHandMode.unfolded(model.id())))
                .toList();
    }

    private void bakeThumbnails() {
        int atlasHeight = Math.ceilDiv(entries.size(), COLUMNS) * THUMB;
        var image = new NativeImage(ATLAS_WIDTH, atlasHeight, true);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            var handset = entry.handset();
            try {
                var profile = PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null, entry.unfolded());
                var model = PhoneAccessoryModel.load(profile, handset);
                int x = i % COLUMNS * THUMB * 2, y = i / COLUMNS * THUMB;
                PhoneAccessoryPreview.paintHandsetThumbnail(image, model, x, y, THUMB, true);
                PhoneAccessoryPreview.paintHandsetThumbnail(image, model, x + THUMB, y, THUMB, false);
            } catch (RuntimeException error) {
                ClientMod.LOG.warn("Cannot preview gallery handset {}", handset.model(), error);
            }
        }
        minecraft.getTextureManager().register(ATLAS, new PhoneSmoothTexture("Handset gallery", image));
        atlasReady = true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        if (!atlasReady) bakeThumbnails();
        graphics.fill(0, 0, width, height, 0xff111318);
        PhoneTypography.left(graphics, font, title.getString(), MARGIN, 8, 12, width - 75, 0xfff0f3f8);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void removed() {
        if (atlasReady) minecraft.getTextureManager().release(ATLAS);
        atlasReady = false;
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(editor); }

    @Override
    public boolean isPauseScreen() { return false; }

    private final class Card extends Button {
        private final int index;

        Card(int index, int x, int y, int width, int height) {
            super(x, y, width, height, Component.literal(entries.get(index).label()),
                    button -> PhoneModelGallery.this.choose(index), DEFAULT_NARRATION);
            this.index = index;
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean selected = editor.handset().model().equals(entries.get(index).handset().model());
            int fill = isHoveredOrFocused() ? 0xff414f68 : selected ? 0xff303f58 : 0xff202530;
            PhoneButton.rounded(g, x, y, w, h, 5, fill);
            int size = Math.min(h - 15, (w - 4) / 2);
            if (size > 0) {
                int at = x + w / 2 - size;
                int top = y + (h - 13 - size) / 2;
                int u = index % COLUMNS * THUMB * 2, v = index / COLUMNS * THUMB;
                int atlasHeight = Math.ceilDiv(entries.size(), COLUMNS) * THUMB;
                g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, at, top, u, v,
                        size, size, THUMB, THUMB, ATLAS_WIDTH, atlasHeight);
                g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, at + size, top, u + THUMB, v,
                        size, size, THUMB, THUMB, ATLAS_WIDTH, atlasHeight);
            }
            PhoneTypography.centered(g, font, getMessage().getString(), x + w / 2, y + h - 12, 8, w - 8, 0xfff0f3f8);
            if (selected || isFocused()) PhoneButton.focusRing(g, x, y, w, h, 0xffacc7ff);
        }
    }

    private void choose(int index) {
        editor.chooseHandset(entries.get(index));
        onClose();
    }
}
