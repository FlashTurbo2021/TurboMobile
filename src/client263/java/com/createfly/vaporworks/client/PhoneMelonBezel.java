package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

import java.io.IOException;

final class PhoneMelonBezel {
    private static final Identifier RIND = Identifier.withDefaultNamespace("textures/block/melon_side.png");
    private static final Identifier RIM = Identifier.fromNamespaceAndPath("vaporworks", "phone_melon_rim");
    private static final int BORDER = 6, RADIUS = 14, SCALE = 2;
    private static int textureWidth, textureHeight;

    static void draw(GuiGraphicsExtractor graphics, int left, int top, int width, int height, int paint, int rim) {
        int w = width + BORDER * 2, h = height + BORDER * 2;
        int x = left - BORDER, y = top - BORDER;
        PhoneButton.rounded(graphics, x - 1, y - 1, w + 2, h + 2, RADIUS + 1, 0xff000000 | rim);
        if ((textureWidth == w && textureHeight == h) || prepare(w, h)) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, RIM, x, y, 0, 0, w, h,
                    w * SCALE, h * SCALE, w * SCALE, h * SCALE, 0xff000000 | paint);
        }
    }

    private static boolean prepare(int width, int height) {
        var client = Minecraft.getInstance();
        try (var stream = client.getResourceManager().open(RIND); var rind = NativeImage.read(stream)) {
            var image = new NativeImage(width * SCALE, height * SCALE, true);
            for (int row = 0; row < image.getHeight(); row++) {
                for (int column = 0; column < image.getWidth(); column++) {
                    double x = (column + .5) / SCALE, y = (row + .5) / SCALE;
                    double dx = Math.abs(x - width / 2.0) - (width / 2.0 - RADIUS);
                    double dy = Math.abs(y - height / 2.0) - (height / 2.0 - RADIUS);
                    double distance = Math.hypot(Math.max(dx, 0), Math.max(dy, 0)) + Math.min(Math.max(dx, dy), 0) - RADIUS;
                    int alpha = (int) Math.round(255 * Math.clamp(.5 - distance * SCALE, 0, 1));
                    if (alpha == 0) continue;
                    int u = (int) (x * rind.getWidth() / width);
                    int v = (int) (y * rind.getHeight() / height);
                    image.setPixel(column, row, alpha << 24 | rind.getPixel(u, v) & 0x00ffffff);
                }
            }
            client.getTextureManager().register(RIM, new PhoneSmoothTexture("Melon phone rim", image));
            textureWidth = width;
            textureHeight = height;
            return true;
        } catch (IOException error) {
            return false;
        }
    }

    private PhoneMelonBezel() {}
}
