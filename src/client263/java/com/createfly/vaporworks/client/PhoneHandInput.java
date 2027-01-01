package com.createfly.vaporworks.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Keeps the world mouse captured while a held handset uses the keyboard. */
public final class PhoneHandInput {
    private static boolean openingFox, foxKeyboard;

    public static boolean keyboardOnly(Screen screen) {
        return switch (screen) {
            case PhoneScreen phone -> phone.handDisplay();
            case PhoneAccessoryEditor editor -> editor.keyboardOnly();
            case PhoneModelGallery gallery -> gallery.keyboardOnly();
            case PhoneGripPreview grip -> grip.keyboardOnly();
            case null, default -> foxKeyboard && FoxMobileApp.owns(screen);
        };
    }

    public static void entering(Screen screen) {
        foxKeyboard = (openingFox || foxKeyboard) && FoxMobileApp.owns(screen);
    }

    static boolean openFox(Minecraft client, boolean keyboard) {
        openingFox = keyboard;
        try {
            return FoxMobileApp.open(client);
        } finally {
            openingFox = false;
        }
    }

    private PhoneHandInput() {}
}
