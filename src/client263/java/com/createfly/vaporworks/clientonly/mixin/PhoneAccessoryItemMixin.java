package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneAccessoryStore;
import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
abstract class PhoneAccessoryItemMixin {
    @Inject(method = "appendItemLayers", at = @At("RETURN"))
    private void vaporworks$accessories(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context,
                                       Level level, ItemOwner owner, int seed, CallbackInfo info) {
        if (!(owner instanceof Player player) || state.isEmpty() || context == ItemDisplayContext.GUI
                || context == ItemDisplayContext.HEAD || context == ItemDisplayContext.NONE) return;
        String profile = PhoneAccessoryStore.profile(stack);
        if (profile.isEmpty()) return;
        var visual = PhoneAccessoryRender.visual(player, profile);
        if (visual.placements().isEmpty()) return;

        var first = ((PhoneAccessoryItemStateAccess)(Object)state).vaporworks$firstLayer();
        var layer = state.newLayer();
        layer.setItemTransform(((PhoneAccessoryLayerAccess)(Object)first).vaporworks$itemTransform());
        layer.setupSpecialModel(PhoneAccessoryRender.INSTANCE, visual);
    }
}
