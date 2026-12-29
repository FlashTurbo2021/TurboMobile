package com.createfly.vaporworks.clientonly.mixin;

import net.minecraft.client.renderer.item.ItemStackRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(ItemStackRenderState.class)
public interface PhoneAccessoryItemStateAccess {
    @Invoker("firstLayer")
    ItemStackRenderState.LayerRenderState vaporworks$firstLayer();
}
