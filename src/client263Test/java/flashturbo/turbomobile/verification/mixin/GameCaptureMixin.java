package flashturbo.turbomobile.verification.mixin;

import flashturbo.turbomobile.client.PhoneMenuVerification;
import flashturbo.turbomobile.clientonly.GameVerification;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.DeltaTracker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
/** Capture after rendering: Vulkan starts a fresh render pass before client ticks. Test fixture only. */
@Mixin(GameRenderer.class)
public class GameCaptureMixin {
    @Inject(method="render",at=@At("RETURN"))
    private void capture(CallbackInfo ci){GameVerification.captureFrame();flashturbo.turbomobile.clientonly.LaptopVerification.captureFrame();flashturbo.turbomobile.clientonly.BrowserVerification.captureFrame();flashturbo.turbomobile.clientonly.MusicVerification.captureFrame();flashturbo.turbomobile.clientonly.CallVerification.captureFrame();flashturbo.turbomobile.clientonly.PhoneVerification.captureFrame();PhoneMenuVerification.captureFrame();}
}
