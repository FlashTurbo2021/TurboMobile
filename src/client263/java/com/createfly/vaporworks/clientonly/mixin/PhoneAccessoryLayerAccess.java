package com.createfly.vaporworks.clientonly.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ItemStackRenderState.LayerRenderState.class)
public interface PhoneAccessoryLayerAccess {
    @Accessor("itemTransform")
    ItemTransform vaporworks$itemTransform();

    @Accessor("quads")
    ItemQuads vaporworks$quads();
}
