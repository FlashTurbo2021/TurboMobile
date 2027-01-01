package com.createfly.vaporworks.client;

import com.createfly.vaporworks.platform.GuiCompat;

import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;

/** Inspects a temporary handset through the normal first-person grip renderer. */
public final class PhoneGripPreview extends GuiCompat.ScreenBase {
    private final PhoneAccessoryEditor editor;
    private final PhoneHandset handset;
    private final String label;
    private CameraType previousCamera;
    private PhoneAccessoryRender.Visual accessories;
    private PhoneButton turn, hinge;
    private boolean unfolded, rear;
    private float fromAngle;
    private long turnedAt;

    PhoneGripPreview(PhoneAccessoryEditor editor, PhoneHandset handset, String label, boolean unfolded) {
        super(Component.literal("Предпросмотр в руке"));
        this.editor = editor;
        this.handset = handset;
        this.label = label;
        this.unfolded = unfolded;
        updateAccessories();
    }

    @Override
    protected void init() {
        if (previousCamera == null) previousCamera = minecraft.options.getCameraType();
        minecraft.options.setCameraType(CameraType.FIRST_PERSON);
        int right = width - 8;
        addRenderableWidget(new PhoneButton("Назад", right - 46, 8, 46, 17, this::onClose)
                .secondary(0xff303a4d, 0xfff0f3f8));
        turn = addRenderableWidget(new PhoneButton(faceLabel(), right - 103, 8, 53, 17, this::turn)
                .secondary(0xff303a4d, 0xfff0f3f8));
        if (PhoneHandMode.foldable(handset.model())) {
            hinge = addRenderableWidget(new PhoneButton(hingeLabel(), right - 168, 8, 61, 17, this::toggleHinge)
                    .secondary(0xff303a4d, 0xfff0f3f8));
        }
    }

    public PhoneHandset handset() { return handset; }

    boolean keyboardOnly() { return editor.keyboardOnly(); }

    public boolean unfolded() { return unfolded; }

    public PhoneAccessoryRender.Visual accessories() { return accessories; }

    public InteractionHand hand() {
        for (var hand : InteractionHand.values()) {
            var held = PhoneCallView.itemHandset(minecraft.player.getItemInHand(hand));
            if (held != null && handset.model().equals(held.model())) return hand;
        }
        return InteractionHand.MAIN_HAND;
    }

    public float angle() {
        float progress = Math.clamp((System.nanoTime() - turnedAt) / 265_000_000f, 0, 1);
        return fromAngle + ((rear ? 180 : 0) - fromAngle) * progress * progress * (3 - 2 * progress);
    }

    private void turn() {
        fromAngle = angle();
        turnedAt = System.nanoTime();
        rear = !rear;
        turn.setMessage(Component.literal(faceLabel()));
    }

    private String faceLabel() { return rear ? "Экран" : "Крышка"; }

    private String hingeLabel() { return unfolded ? "Сложить" : "Разложить"; }

    private void toggleHinge() {
        unfolded = !unfolded;
        updateAccessories();
        hinge.setMessage(Component.literal(hingeLabel()));
    }

    private void updateAccessories() {
        String profile = PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null, unfolded);
        accessories = new PhoneAccessoryRender.Visual(PhoneAccessoryStore.local(profile));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (hinge != null && PhoneHandMode.matchesHingeBind(event)) {
            toggleHinge();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {}

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(0, 0, width, 34, 0xcc141923);
        int available = width - (hinge == null ? 120 : 185);
        PhoneTypography.left(graphics, font, title.getString(), 9, 6, 10, available, 0xfff0f3f8);
        PhoneTypography.left(graphics, font, label, 9, 21, 8, available, 0xffc7d2e8);
        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    @Override
    public void removed() {
        if (previousCamera != null) minecraft.options.setCameraType(previousCamera);
        previousCamera = null;
    }

    @Override
    public void onClose() { minecraft.gui.setScreen(editor); }

    @Override
    public boolean isPauseScreen() { return false; }
}
