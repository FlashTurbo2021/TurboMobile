package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.clientonly.ModRoster;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerTabOverlay.class)
public abstract class PlayerTabBadgeMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void turbomobile$appendBadge(PlayerInfo player, CallbackInfoReturnable<Component> result) {
        var profile = player.getProfile();
        if (ModRoster.visible(profile.id(), profile.name()))
            result.setReturnValue(result.getReturnValue().copy()
                    .append(Component.literal(" ▣").withStyle(ChatFormatting.AQUA)));
    }
}
