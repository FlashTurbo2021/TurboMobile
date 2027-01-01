package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;

/** Owns the mutable image while the texture manager borrows its GPU view across resource reloads. */
final class PhoneSmoothTexture implements TextureHandle {
    private static final Map<Identifier, PhoneSmoothTexture> REGISTERED = new HashMap<>();

    static {
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            for (var id : new ArrayList<>(REGISTERED.keySet())) release(id);
        });
    }

    private final TextureResources resources;
    private NativeImage pixels;

    PhoneSmoothTexture(String label, NativeImage image) {
        pixels = image;
        resources = TextureResources.from2dImage(() -> label, image,
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
    }

    void register(Identifier id) {
        var previous = REGISTERED.put(id, this);
        Minecraft.getInstance().getTextureManager().registerProvider(id,
                new ExternalTextureProvider(this, resources::dumpContents));
        if (previous != null && previous != this) previous.close();
    }

    static void release(Identifier id) {
        var texture = REGISTERED.remove(id);
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(id);
            texture.close();
        }
    }

    NativeImage getPixels() { return pixels; }

    void setPixels(NativeImage image) {
        pixels.close();
        pixels = image;
    }

    void upload() {
        pixels.writeToGpuTexture(RenderSystem.getDevice().createCommandEncoder(), resources.texture());
    }

    private void close() {
        pixels.close();
        resources.close();
    }

    @Override public GpuTextureView textureView() { return resources.textureView(); }

    @Override public GpuSampler sampler() { return resources.sampler(); }
}
