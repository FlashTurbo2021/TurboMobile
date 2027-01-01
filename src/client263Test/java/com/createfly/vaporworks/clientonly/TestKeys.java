package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.platform.GuiCompat;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.sdl.SDLKeyboard;

final class TestKeys {
    static KeyEvent event(int scan) {
        return GuiCompat.keyEvent(scan, SDLKeyboard.SDL_GetKeyFromScancode(scan, (short) 0, true), 0);
    }
}
