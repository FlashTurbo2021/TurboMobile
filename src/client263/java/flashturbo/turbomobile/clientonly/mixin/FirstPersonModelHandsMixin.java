package flashturbo.turbomobile.clientonly.mixin;

import flashturbo.turbomobile.clientonly.PhoneHandRender;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.tr7zw.firstperson.LogicHandler", remap = false)
abstract class FirstPersonModelHandsMixin {
    @Inject(method = "showVanillaHands()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void vaporworks$allowCameraHands(CallbackInfoReturnable<Boolean> result) {
        if (PhoneHandRender.ownsCameraHands()) result.setReturnValue(true);
    }

    @Inject(method = "hideArmsAndItems(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemStack;)Z",
            at = @At("HEAD"), cancellable = true, require = 0)
    private void vaporworks$hideBodyArms(LivingEntity entity, ItemStack main, ItemStack off,
                                       CallbackInfoReturnable<Boolean> result) {
        if (entity == Minecraft.getInstance().player && PhoneHandRender.ownsCameraHands()) result.setReturnValue(true);
    }

    @Inject(method = "dynamicHandsEnabled()Z", at = @At("HEAD"), cancellable = true, require = 0)
    private void vaporworks$keepCameraHandsWhenLookingDown(CallbackInfoReturnable<Boolean> result) {
        if (PhoneHandRender.ownsCameraHands()) result.setReturnValue(false);
    }
}
