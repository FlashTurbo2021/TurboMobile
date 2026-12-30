package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneCallView;
import com.createfly.vaporworks.client.PhoneTricks;
import com.createfly.vaporworks.client.PhoneWallMount;
import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import com.createfly.vaporworks.clientonly.HandsetAvatarState;
import com.createfly.vaporworks.clientonly.ClientSmoke;
import com.createfly.vaporworks.clientonly.CallHandsetVisual;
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
        var player = avatar instanceof Player p && PhoneCallView.holdingHandset(p) ? p : null;
        phone.vaporworks$setHandsetHand(player == null ? null : PhoneCallView.handsetHand(player));
        if (player != null) {
            var model = PhoneCallView.handset(player);
            boolean unfolded = CallHandsetVisual.unfoldedFor(player);
            phone.vaporworks$setHandsetModel(model, CallHandsetVisual.extensionFor(player), unfolded,
                    PhoneAccessoryRender.handset(player, model, unfolded));
        }
        var uuid = avatar.getUUID();
        phone.vaporworks$setMountedHandset(PhoneWallMount.mountedHandset(uuid));
        boolean drawing = ClientSmoke.drawing(uuid);
        phone.vaporworks$setDraw(drawing ? ClientSmoke.hand(uuid) : null,
                drawing ? ClientSmoke.ticks(uuid) + delta : 0);
        var mc = Minecraft.getInstance();
        phone.vaporworks$setTrick(avatar == mc.player ? PhoneTricks.avatarMotion(mc, delta) : null);
    }
}
