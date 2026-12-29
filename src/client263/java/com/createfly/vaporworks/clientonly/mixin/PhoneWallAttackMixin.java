package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneWallMount;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class PhoneWallAttackMixin {
    @Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
    private void turbomobile$pressWallControl(CallbackInfoReturnable<Boolean> ci) {
        var client = (Minecraft) (Object) this;
        if (PhoneWallMount.attack(client, true)) {
            if (client.gameMode != null) client.gameMode.stopDestroyBlock();
            ci.setReturnValue(true);
        }
    }

    @Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
    private void turbomobile$holdWallControl(boolean attacking, CallbackInfo ci) {
        var client = (Minecraft) (Object) this;
        if (attacking && PhoneWallMount.attack(client, false)) {
            if (client.gameMode != null) client.gameMode.stopDestroyBlock();
            ci.cancel();
        }
    }
}
