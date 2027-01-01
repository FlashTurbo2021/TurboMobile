package com.createfly.vaporworks.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.resources.Identifier;

/** Exposes the current camera attachment to the handset material without owning the attachment. */
public final class CallScreenTexture implements TextureHandle {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("vaporworks", "item/call_screen");
    public static final Identifier WALL_ID = Identifier.fromNamespaceAndPath("vaporworks", "item/wall_camera_screen");
    private static final Identifier STANDBY = Identifier.fromNamespaceAndPath(
            "vaporworks", "textures/item/phone_case_black.png");
    private static final CallScreenTexture HANDSET = new CallScreenTexture();
    private static final CallScreenTexture WALL = new CallScreenTexture();
    private static float aspect = 1;

    private boolean registered;
    private RenderTarget frame;

    static void bind(RenderTarget frame) {
        HANDSET.bind(ID, frame);
        if (frame != null) aspect = (float) frame.width / frame.height;
    }

    static void bindWall(RenderTarget frame) {
        if (frame != null || WALL.registered) WALL.bind(WALL_ID, frame);
    }

    private void bind(Identifier slot, RenderTarget frame) {
        this.frame = frame;
        if (!registered) {
            Minecraft.getInstance().getTextureManager().registerProvider(slot,
                    new ExternalTextureProvider(this, (id, path) -> {}));
            registered = true;
        }
    }

    public static float aspect() { return aspect; }

    @Override public GpuTextureView textureView() {
        if (frame != null) return frame.getColorTextureView();
        return Minecraft.getInstance().getTextureManager().getTexture(STANDBY).textureView();
    }

    @Override public GpuSampler sampler() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }
}
