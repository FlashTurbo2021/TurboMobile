package flashturbo.turbomobile.clientonly.mixin;

import flashturbo.turbomobile.client.PhoneCallView;
import flashturbo.turbomobile.client.PhoneScreen;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PhoneScreen.class)
abstract class CallPhoneScreenMixin {
    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lflashturbo/turbomobile/client/PhoneClient;isPhone(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean vaporworks$allowCallScreenWithHandsFree(boolean hasPhone) {
        return hasPhone || PhoneCallView.phoneGui();
    }
}
