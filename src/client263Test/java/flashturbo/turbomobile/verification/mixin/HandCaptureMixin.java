package flashturbo.turbomobile.verification.mixin;

import flashturbo.turbomobile.client.PhoneMenuVerification;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class HandCaptureMixin {
    @Inject(method = {"renderLeftHand", "submitLeftHand"}, at = @At("HEAD"))
    private void captureLeftHand(CallbackInfo ci) {
        PhoneMenuVerification.captureHand(HumanoidArm.LEFT);
    }

    @Inject(method = {"renderRightHand", "submitRightHand"}, at = @At("HEAD"))
    private void captureRightHand(CallbackInfo ci) {
        PhoneMenuVerification.captureHand(HumanoidArm.RIGHT);
    }
}
