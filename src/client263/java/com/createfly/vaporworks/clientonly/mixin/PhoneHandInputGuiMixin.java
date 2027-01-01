package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneHandInput;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Gui.class)
abstract class PhoneHandInputGuiMixin {
    @Inject(method = "setScreen", at = @At("HEAD"))
    private void vaporworks$trackKeyboardApp(Screen screen, CallbackInfo info) {
        PhoneHandInput.entering(screen);
    }

    @Redirect(method = "setScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/MouseHandler;releaseMouse()V"))
    private void vaporworks$keepHandCursor(MouseHandler mouse) {
        if (PhoneHandInput.keyboardOnly(Minecraft.getInstance().gui.screen())) mouse.grabMouse();
        else mouse.releaseMouse();
    }

    @Redirect(method = "setScreen", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/KeyMapping;releaseAll()V"))
    private void vaporworks$keepMovementKeys() {
        PhoneHandInput.releaseKeysForScreen(Minecraft.getInstance());
    }
}
