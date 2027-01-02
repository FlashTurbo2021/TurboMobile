package flashturbo.turbomobile.clientonly.mixin;

import flashturbo.turbomobile.client.PhoneCallView;
import flashturbo.turbomobile.client.PhoneTricks;
import flashturbo.turbomobile.client.PhoneWallMount;
import flashturbo.turbomobile.clientonly.PhoneAccessoryRender;
import flashturbo.turbomobile.clientonly.PhoneHandRender;
import flashturbo.turbomobile.clientonly.HandsetAvatarState;
import flashturbo.turbomobile.clientonly.ClientSmoke;
import flashturbo.turbomobile.clientonly.CallHandsetVisual;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
abstract class HandsetAvatarMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("RETURN"))
    private void vaporworks$markHandset(Avatar avatar, AvatarRenderState state, float delta, CallbackInfo ci) {
        var phone = (HandsetAvatarState) state;
        var player = avatar instanceof Player p ? p : null;
        var torch = player == null ? null : PhoneWallMount.torchHand(player);
        var hand = torch != null ? torch : player != null && PhoneCallView.holdingHandset(player)
                ? PhoneCallView.handsetHand(player) : null;
        phone.vaporworks$setTorch(torch != null);
        phone.vaporworks$setHandsetHand(hand);
        if (hand != null) {
            var model = torch == null ? PhoneCallView.handset(player) : PhoneWallMount.torchHandset(player, hand);
            boolean unfolded = CallHandsetVisual.unfoldedFor(player, model);
            phone.vaporworks$setHandsetModel(model, CallHandsetVisual.extensionFor(player), unfolded,
                    PhoneAccessoryRender.handset(player, model, unfolded));
        }
        var uuid = avatar.getUUID();
        phone.vaporworks$setMountedHandset(PhoneWallMount.mountedHandset(uuid));
        boolean drawing = ClientSmoke.drawing(uuid);
        phone.vaporworks$setDraw(drawing ? ClientSmoke.hand(uuid) : null,
                drawing ? ClientSmoke.ticks(uuid) + delta : 0);
        var mc = Minecraft.getInstance();
        phone.vaporworks$setHideFirstPersonBodyItems(avatar == mc.player && PhoneHandRender.hidesFirstPersonBodyItems());
        phone.vaporworks$setTrick(avatar == mc.player ? PhoneTricks.avatarMotion(mc, delta) : null);
    }
}
