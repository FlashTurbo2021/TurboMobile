package com.createfly.vaporworks.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

/** Exposes the current camera attachment to the first-person handset material. */
public final class CallScreenTexture extends AbstractTexture {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("vaporworks", "item/call_screen");
    public static final Identifier WALL_ID = Identifier.fromNamespaceAndPath("vaporworks", "item/wall_camera_screen");
    private static final Identifier STANDBY = Identifier.fromNamespaceAndPath(
            "vaporworks", "textures/item/phone_case_black.png");
    private static CallScreenTexture binding, wallBinding;
    private static float aspect = 1;

    private CallScreenTexture() {
        sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    static void bind(RenderTarget frame) {
        binding = bind(ID, binding, frame);
        if (frame != null) aspect = (float) frame.width / frame.height;
    }

    static void bindWall(RenderTarget frame) {
        if (frame != null || wallBinding != null) wallBinding = bind(WALL_ID, wallBinding, frame);
    }

    private static CallScreenTexture bind(Identifier slot, CallScreenTexture texture, RenderTarget frame) {
        boolean firstBind = texture == null;
        if (firstBind) texture = new CallScreenTexture();
        if (frame == null) {
            var standby = Minecraft.getInstance().getTextureManager().getTexture(STANDBY);
            texture.texture = standby.getTexture();
            texture.textureView = standby.getTextureView();
        } else {
            texture.texture = frame.getColorTexture();
            texture.textureView = frame.getColorTextureView();
        }
        if (firstBind) Minecraft.getInstance().getTextureManager().register(slot, texture);
        return texture;
    }

    public static float aspect() { return aspect; }

    @Override public void close() {
        // The camera owns these attachments.
        texture = null;
        textureView = null;
        if (binding == this) binding = null;
        if (wallBinding == this) wallBinding = null;
    }
}
