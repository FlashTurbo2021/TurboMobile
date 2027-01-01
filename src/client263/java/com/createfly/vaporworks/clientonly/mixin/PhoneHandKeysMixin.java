package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneHandInput;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.client.PhoneTricks;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class PhoneHandKeysMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void vaporworks$handsetKeys(long window, int action, KeyEvent event, CallbackInfo callback) {
        var client = Minecraft.getInstance();
        if (window != 0 && window != client.getWindow().handle()) return;
        if (PhoneHandInput.move(client, InputConstants.getKey(event), action)
                || PhoneHandMode.key(action, event) || PhoneTricks.ignoresRepeat(action, event)) callback.cancel();
    }
}
