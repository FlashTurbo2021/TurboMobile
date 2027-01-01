package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

final class PhoneSmoothTexture extends DynamicTexture {
    PhoneSmoothTexture(String label, NativeImage image) {
        super(() -> label, image);
        sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    void register(Identifier id) {
        Minecraft.getInstance().getTextureManager().register(id, this);
    }

    static void release(Identifier id) {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}
