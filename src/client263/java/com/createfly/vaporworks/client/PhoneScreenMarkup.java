package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.function.Consumer;

final class PhoneScreenMarkup implements AutoCloseable {
    static final int[] COLORS = {0xffff5969, 0xffffce59, 0xff53dcfa, 0xffffffff};
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("vaporworks", "phone_screen_markup");

    private final Minecraft client;
    private final NativeImage original;
    private final PhoneSmoothTexture texture;
    private int color = COLORS[0], lastX, lastY;
    private boolean drawing, saving;

    PhoneScreenMarkup(Minecraft client, NativeImage image) {
        this.client = client;
        original = image;
        texture = new PhoneSmoothTexture("TurboMobile screen markup", copy(image));
        client.getTextureManager().register(TEXTURE, texture);
    }

    boolean saving() { return saving; }
    boolean drawing() { return drawing; }
    int color() { return color; }
    void color(int value) { color = value; }
    void stopStroke() { drawing = false; }

    private static NativeImage copy(NativeImage image) {
        var copy = new NativeImage(image.getWidth(), image.getHeight(), false);
        image.copyRect(copy, 0, 0, 0, 0, image.getWidth(), image.getHeight(), false, false);
        return copy;
    }

    void reset() {
        original.copyRect(texture.getPixels(), 0, 0, 0, 0, original.getWidth(), original.getHeight(), false, false);
        texture.upload();
    }

    record Canvas(int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    Canvas canvas(int x, int y, int w, int h) {
        double scale = Math.min((double) w / original.getWidth(), (double) h / original.getHeight());
        int width = Math.max(1, (int) (scale * original.getWidth()));
        int height = Math.max(1, (int) (scale * original.getHeight()));
        return new Canvas(x + (w - width) / 2, y + (h - height) / 2, width, height);
    }

    void draw(GuiGraphicsExtractor graphics, Canvas canvas) {
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, canvas.x(), canvas.y(), 0, 0,
                canvas.w(), canvas.h(), canvas.w(), canvas.h(), canvas.w(), canvas.h());
    }

    void stroke(Canvas canvas, double mouseX, double mouseY) {
        if (saving) return;
        var image = texture.getPixels();
        int x = Math.clamp((int) ((mouseX - canvas.x()) * image.getWidth() / canvas.w()), 0, image.getWidth() - 1);
        int y = Math.clamp((int) ((mouseY - canvas.y()) * image.getHeight() / canvas.h()), 0, image.getHeight() - 1);
        if (!drawing) {
            lastX = x;
            lastY = y;
            drawing = true;
        }
        int samples = Math.max(1, Math.max(Math.abs(x - lastX), Math.abs(y - lastY)));
        int radius = Math.max(2, image.getWidth() / 100);
        for (int i = 0; i <= samples; i++) {
            int px = lastX + (x - lastX) * i / samples, py = lastY + (y - lastY) * i / samples;
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    if (dx * dx + dy * dy <= radius * radius && px + dx >= 0 && px + dx < image.getWidth()
                            && py + dy >= 0 && py + dy < image.getHeight())
                        image.setPixel(px + dx, py + dy, color);
                }
            }
        }
        lastX = x;
        lastY = y;
        texture.upload();
    }

    void save(Consumer<String> completion) {
        if (saving) return;
        saving = true;
        var export = copy(texture.getPixels());
        String name = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss"))
                + "_screen_" + UUID.randomUUID().toString().substring(0, 8) + ".png";
        var destination = client.gameDirectory.toPath().resolve("screenshots").resolve(name);
        Util.ioPool().execute(() -> {
            String result = null;
            try (export) {
                Files.createDirectories(destination.getParent());
                export.writeToFile(destination);
                result = name;
            } catch (IOException | RuntimeException error) {
                com.createfly.vaporworks.clientonly.ClientMod.LOG.warn("Could not save phone screen capture", error);
            }
            String saved = result;
            client.execute(() -> {
                saving = false;
                if (saved != null) PhonePictureView.invalidateFiles();
                completion.accept(saved);
            });
        });
    }

    @Override public void close() {
        client.getTextureManager().release(TEXTURE);
        original.close();
    }
}
