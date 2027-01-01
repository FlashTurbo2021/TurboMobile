package flashturbo.turbomobile.platform.fox.mixin;

import flashturbo.turbomobile.platform.fox.FoxAvatarTexture;
import net.minecraft.client.renderer.texture.TextureResources;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TextureResources.class)
abstract class TextureResourcesMixin {
    @Inject(method = "close", at = @At("HEAD"))
    private void turboMobile$discardAvatarPixels(CallbackInfo info) {
        FoxAvatarTexture.forgetSkin((TextureResources) (Object) this);
    }
}
