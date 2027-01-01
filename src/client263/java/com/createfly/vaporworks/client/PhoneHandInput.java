package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.ToggleKeyMapping;
import net.minecraft.client.gui.components.EditBox;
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

    private static KeyMapping[] movement(Options options) {
        return new KeyMapping[]{options.keyUp, options.keyDown, options.keyLeft, options.keyRight,
                options.keyJump, options.keyShift, options.keySprint};
    }

    static boolean movementBound(Options options, InputConstants.Key key) {
        for (var mapping : movement(options)) {
            if (mapping.matches(key)) return true;
        }
        return false;
    }

    public static boolean move(Minecraft client, InputConstants.Key key, int action) {
        var screen = client.gui.screen();
        if (!keyboardOnly(screen) || client.player == null) return false;
        boolean typing = screen.getFocused() instanceof EditBox || screen instanceof PhoneScreen phone && phone.typingInBrowser();
        if (typing && action != InputConstants.RELEASE) return false;
        boolean matched = false;
        for (var mapping : movement(client.options)) {
            if (!mapping.matches(key)) continue;
            if (action != InputConstants.REPEAT) mapping.setDown(action == InputConstants.PRESS);
            matched = true;
        }
        return matched && !typing;
    }

    public static void releaseKeysForScreen(Minecraft client) {
        if (!keyboardOnly(client.gui.screen())) {
            KeyMapping.releaseAll();
            return;
        }
        var mappings = movement(client.options);
        var wasDown = new boolean[mappings.length];
        for (int i = 0; i < mappings.length; i++) wasDown[i] = mappings[i].isDown();
        KeyMapping.releaseAll();
        for (int i = 0; i < mappings.length; i++) {
            if (mappings[i] instanceof ToggleKeyMapping toggle) toggle.shouldRestoreStateOnScreenClosed();
            if (wasDown[i]) mappings[i].setDown(true);
        }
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
