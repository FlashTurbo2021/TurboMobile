package flashturbo.turbomobile.clientonly.mixin;

import flashturbo.turbomobile.client.PhoneCallView;
import flashturbo.turbomobile.client.PhoneHandDisplay;
import flashturbo.turbomobile.client.PhoneWallMount;
import flashturbo.turbomobile.client.PhoneWorldPhoto;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class CallCameraRenderMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void vaporworks$closePhoneDisplay(CallbackInfo ci) {
        PhoneHandDisplay.close();
        PhoneWallMount.shutdown();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private void vaporworks$captureCallCamera(CallbackInfo ci) {
        PhoneWorldPhoto.captureWorld();
        PhoneWallMount.captureWorld();
        PhoneCallView.captureCamera();
        PhoneHandDisplay.render();
        PhoneCallView.bindHandsetDisplay();
    }
}
