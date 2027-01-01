package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneHandInput;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class PhoneHandInputMixin {
    @Redirect(method = "grabMouse", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;setScreen(Lnet/minecraft/client/gui/screens/Screen;)V"))
    private void vaporworks$keepKeyboardScreen(Gui gui, Screen screen) {
        if (!PhoneHandInput.keyboardOnly(gui.screen())) gui.setScreen(screen);
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void vaporworks$onlyKeyboard(long window, MouseButtonInfo button, int action, CallbackInfo info) {
        if (keyboardScreen(window)) {
            var client = Minecraft.getInstance();
            PhoneHandInput.move(client, InputConstants.Type.MOUSE.getOrCreate(button.button()), action);
            info.cancel();
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void vaporworks$onlyKeyboardScroll(long window, double x, double y, CallbackInfo info) {
        if (keyboardScreen(window)) info.cancel();
    }

    @Redirect(method = "handleAccumulatedMovement", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;screen()Lnet/minecraft/client/gui/screens/Screen;"))
    private Screen vaporworks$onlyTurnPlayer(Gui gui) {
        var screen = gui.screen();
        return PhoneHandInput.keyboardOnly(screen) ? null : screen;
    }

    private static boolean keyboardScreen(long window) {
        var client = Minecraft.getInstance();
        return client.getWindow().handle() == window && PhoneHandInput.keyboardOnly(client.gui.screen());
    }
}
