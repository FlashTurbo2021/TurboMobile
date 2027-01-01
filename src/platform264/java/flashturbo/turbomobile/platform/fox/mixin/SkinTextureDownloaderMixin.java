package flashturbo.turbomobile.platform.fox.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.NativeImage;
import flashturbo.turbomobile.platform.fox.FoxAvatarTexture;
import net.minecraft.client.renderer.texture.SkinTextureDownloader;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.core.ClientAsset;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Supplier;

@Mixin(SkinTextureDownloader.class)
abstract class SkinTextureDownloaderMixin {
    @WrapOperation(method = "lambda$registerTextureInManager$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/texture/TextureResources;from2dImage(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/platform/NativeImage;)Lnet/minecraft/client/renderer/texture/TextureResources;"))
    private TextureResources turboMobile$keepAvatarPixels(Supplier<String> label, NativeImage image,
                                                            Operation<TextureResources> upload,
                                                            @Local(argsOnly = true) ClientAsset.Texture asset) {
        var texture = upload.call(label, image);
        if (asset.texturePath().getPath().startsWith("skins/")) FoxAvatarTexture.rememberSkin(texture, image);
        return texture;
    }
}
