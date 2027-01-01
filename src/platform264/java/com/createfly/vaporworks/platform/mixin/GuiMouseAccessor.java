package com.createfly.vaporworks.platform.mixin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(GuiGraphicsExtractor.class)
public interface GuiMouseAccessor {
    @Accessor("mouseX") int turboMobile$mouseX();
    @Accessor("mouseY") int turboMobile$mouseY();
    @Mutable @Accessor("mouseX") void turboMobile$setMouseX(int x);
    @Mutable @Accessor("mouseY") void turboMobile$setMouseY(int y);
}
