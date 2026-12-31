package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneAccessoryStore;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.clientonly.HandsetFinishRender;
import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
abstract class PhoneAccessoryItemMixin {
    @Inject(method = "appendItemLayers", at = @At("RETURN"))
    private void vaporworks$accessories(ItemStackRenderState state, ItemStack stack, ItemDisplayContext context,
                                       Level level, ItemOwner owner, int seed, CallbackInfo info) {
        if (state.isEmpty() || context == ItemDisplayContext.GUI || context == ItemDisplayContext.HEAD) return;
        var first = ((PhoneAccessoryItemStateAccess)(Object)state).vaporworks$firstLayer();
        var base = (PhoneAccessoryLayerAccess)(Object)first;
        String handset = HandsetFinishRender.handset(stack);
        if (!handset.isEmpty()) {
            var finish = HandsetFinishRender.INSTANCE.mesh(base.vaporworks$quads(), handset);
            if (!finish.isEmpty()) {
                var layer = state.newLayer();
                layer.setItemTransform(base.vaporworks$itemTransform());
                layer.setupSpecialModel(HandsetFinishRender.INSTANCE, finish);
            }
        }
        if (!(owner instanceof Player player) || context == ItemDisplayContext.NONE) return;
        String profile = PhoneAccessoryStore.profile(stack);
        if (profile.isEmpty()) return;
        boolean thirdPerson = context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        if (player == Minecraft.getInstance().player && thirdPerson && PhoneHandMode.unfolded(handset)) {
            profile = PhoneAccessoryStore.physical(handset, false, true);
        }
        var visual = PhoneAccessoryRender.visual(player, profile);
        if (visual.placements().isEmpty()) return;

        var layer = state.newLayer();
        layer.setItemTransform(base.vaporworks$itemTransform());
        // The item transform centers baked vertices. Accessory coordinates are already centered.
        layer.setLocalTransform(new Matrix4f().translation(.5f, .5f, .5f));
        layer.setupSpecialModel(PhoneAccessoryRender.INSTANCE, visual);
    }
}
