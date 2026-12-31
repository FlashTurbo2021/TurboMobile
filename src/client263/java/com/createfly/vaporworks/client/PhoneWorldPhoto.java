package com.createfly.vaporworks.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.function.Consumer;

/** Owns a world-only viewfinder and saves the same crop the phone displays. */
public final class PhoneWorldPhoto {
    private final Minecraft client;
    private final CallWorldCamera camera = new CallWorldCamera(2);
    private final PhoneCameraCapture capture;
    private boolean selfie, portrait, videoMode;
    private PhoneRoundCapture round;
    private PhoneCameraCapture.Zoom zoom = PhoneCameraCapture.Zoom.NORMAL;

    PhoneWorldPhoto(Minecraft client, Consumer<String> saved) {
        this(client, saved, ignored -> {});
    }

    PhoneWorldPhoto(Minecraft client, Consumer<String> saved, Consumer<String> videoSaved) {
        this.client = client;
        capture = new PhoneCameraCapture(client, file -> {
            PhonePictureView.invalidateFiles();
            if (current() == this) saved.accept(file);
        }, file -> {
            if (current() == this) videoSaved.accept(file);
        });
    }

    boolean selfie() { return selfie; }
    boolean videoMode() { return videoMode; }
    boolean recording() { return capture.recording(); }
    PhoneCameraCapture.Zoom zoom() { return zoom; }
    void zoom(PhoneCameraCapture.Zoom value) { zoom = value; }
    int ratioWidth() { return portrait ? 3 : 4; }
    int ratioHeight() { return portrait ? 4 : 3; }
    String ratio() { return portrait ? "3:4" : "4:3"; }
    void toggleRatio() {
        if (!capture.busy()) portrait = !portrait;
    }

    String status() { return capture.status(); }

    void videoMode(boolean value) {
        if (!capture.busy()) videoMode = value;
    }

    void flip() {
        selfie = !selfie;
    }

    void aim(double dx, double dy) {
        if (client.player != null) client.player.turn(dx * 1.65, dy * 1.65);
    }

    void take() {
        if (client.level != null) capture.shoot(videoMode);
    }

    boolean recordingRound() { return round != null; }

    void recordRound(java.util.function.BiConsumer<byte[], Throwable> finished) {
        if (round == null) round = new PhoneRoundCapture(client, (bytes, error) -> {
            round = null;
            finished.accept(bytes, error);
        });
    }

    void cancelRound() {
        if (round == null) return;
        round.close();
        round = null;
    }

    private static PhoneWorldPhoto current() {
        return Minecraft.getInstance().gui.screen() instanceof PhoneScreen phone ? phone.worldPhoto() : null;
    }

    public static boolean active() { return current() != null; }

    public static boolean selfieActive() {
        var photo = current();
        return photo != null && photo.selfie;
    }

    static RenderTarget handsetFrame() {
        var photo = current();
        return photo == null ? null : photo.frame();
    }

    public static void captureWorld() {
        var photo = current();
        if (photo != null) photo.capture();
    }

    private void capture() {
        if (client.player == null || client.level == null) {
            capture.unavailable();
            return;
        }
        camera.captureLocal(client, client.player, !selfie, zoom.fov(CallWorldCamera.FOV));
        var target = frame();
        if (round != null) round.accept(target);
        if (target == null) capture.unavailable();
        else capture.accept(target, crop(target));
    }

    private RenderTarget frame() {
        return camera.ready(client.player, !selfie, zoom.fov(CallWorldCamera.FOV)) ? camera.renderTarget() : null;
    }

    void draw(GuiGraphicsExtractor graphics, int x, int y, int w, int h) {
        graphics.fill(x, y, x + w, y + h, 0xff11151b);
        var target = frame();
        if (target == null || w <= 0 || h <= 0) return;
        var crop = crop(target);
        float scale = Math.min((float) w / crop.width(), (float) h / crop.height());
        int dw = Math.max(1, Math.round(crop.width() * scale));
        int dh = Math.max(1, Math.round(crop.height() * scale));
        int dx = x + (w - dw) / 2, dy = y + (h - dh) / 2;
        float u0 = (float) crop.x() / target.width, v0 = (float) crop.y() / target.height;
        float u1 = (float) (crop.x() + crop.width()) / target.width;
        float v1 = (float) (crop.y() + crop.height()) / target.height;
        graphics.blit(target.getColorTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR),
                dx, dy, dx + dw, dy + dh, u0, u1, 1 - v0, 1 - v1);
    }

    void drawRound(GuiGraphicsExtractor graphics, int x, int y, int diameter) {
        PhoneButton.circle(graphics, x, y, diameter, 0xff11151b);
        var target = frame();
        if (target == null) return;
        var crop = PhoneCameraCapture.Crop.center(target, 1, 1);
        float u = (float) crop.x() / target.width, v = 1 - (float) crop.y() / target.height;
        float du = crop.width() / (float) (target.width * diameter);
        float dv = crop.height() / (float) (target.height * diameter);
        var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        for (int first = 0; first < diameter;) {
            int inset = circleInset(first, diameter);
            int end = first + 1;
            while (end < diameter && circleInset(end, diameter) == inset) end++;
            graphics.blit(target.getColorTextureView(), sampler, x + inset, y + first,
                    x + diameter - inset, y + end, u + inset * du, u + (diameter - inset) * du,
                    v - first * dv, v - end * dv);
            first = end;
        }
    }

    private static int circleInset(int row, int diameter) {
        double radius = diameter / 2.0, y = row + .5 - radius;
        return (int) Math.round(radius - Math.sqrt(radius * radius - y * y));
    }

    private PhoneCameraCapture.Crop crop(RenderTarget frame) {
        return PhoneCameraCapture.Crop.center(frame, ratioWidth(), ratioHeight());
    }

    void close() {
        cancelRound();
        capture.close();
        camera.close();
    }
}
