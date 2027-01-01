package com.createfly.vaporworks.platform;

import com.createfly.vaporworks.client.LandlineControls;
import com.createfly.vaporworks.platform.mixin.GuiMouseAccessor;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractScrollArea;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ItemFrame;

import java.util.function.BiConsumer;

/** Bridges the vanilla GUI extraction hooks while sharing the phone layout and widget code. */
public final class GuiCompat {
    public static final GuiPipeline TEXTURED = GuiPipeline.TEXTURED;

    private GuiCompat() {}

    public static void attachHudBefore(Identifier before, Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> draw) {
        HudElementRegistry.attachElementBefore(before, id, graphics -> draw.accept(graphics, graphics.deltaTracker()));
    }

    public static KeyEvent keyEvent(int key, int shortcut, int modifiers) {
        return new KeyEvent(key, shortcut, modifiers, false);
    }

    public static TextureSetup texture(Identifier image) {
        if (image == null) return TextureSetup.noTexture();
        var texture = Minecraft.getInstance().getTextureManager().getTexture(image);
        return TextureSetup.singleTexture(texture.textureView(), texture.sampler());
    }

    public static void extract(Renderable widget, GuiGraphicsExtractor graphics, int x, int y, float partial) {
        withMouse(graphics, x, y, () -> widget.extractRenderState(graphics));
    }

    // PhoneScreen transforms the pointer into the same local space as its controls.
    private static void withMouse(GuiGraphicsExtractor graphics, int x, int y, Runnable draw) {
        var mouse = (GuiMouseAccessor) graphics;
        int originalX = mouse.turboMobile$mouseX(), originalY = mouse.turboMobile$mouseY();
        if (x == originalX && y == originalY) {
            draw.run();
            return;
        }
        mouse.turboMobile$setMouseX(x);
        mouse.turboMobile$setMouseY(y);
        try {
            draw.run();
        } finally {
            mouse.turboMobile$setMouseX(originalX);
            mouse.turboMobile$setMouseY(originalY);
        }
    }

    public abstract static class ScreenBase extends Screen {
        protected ScreenBase(Component title) {
            super(title);
        }

        @Override public final void extractRenderState(GuiGraphicsExtractor graphics) {
            extractRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial) {
            withMouse(graphics, x, y, () -> super.extractRenderState(graphics));
        }

        @Override public final void extractBackground(GuiGraphicsExtractor graphics) {
            extractBackground(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        public void extractBackground(GuiGraphicsExtractor graphics, int x, int y, float partial) {
            super.extractBackground(graphics);
        }
    }

    public abstract static class Landline extends LandlineControls {
        protected Landline(Kind kind, ItemFrame frame, NumberBook book) {
            super(kind, frame, book);
        }

        @Override public final void extractRenderState(GuiGraphicsExtractor graphics) {
            extractRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        public void extractRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial) {
            withMouse(graphics, x, y, () -> super.extractRenderState(graphics));
        }

        @Override public final void extractBackground(GuiGraphicsExtractor graphics) {
            extractBackground(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        public void extractBackground(GuiGraphicsExtractor graphics, int x, int y, float partial) {
            super.extractBackground(graphics);
        }
    }

    public abstract static class Widget extends AbstractWidget {
        protected Widget(int x, int y, int width, int height, Component message) {
            super(x, y, width, height, message);
        }

        @Override protected final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            extractWidgetRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        protected abstract void extractWidgetRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial);
    }

    public abstract static class ScrollArea extends AbstractScrollArea {
        protected ScrollArea(int x, int y, int width, int height, Component message, ScrollbarSettings settings) {
            super(x, y, width, height, message, settings);
        }

        @Override protected final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            extractWidgetRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        protected abstract void extractWidgetRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial);

        protected final void extractScrollbar(GuiGraphicsExtractor graphics, int x, int y) {
            super.extractScrollbar(graphics);
        }
    }

    public abstract static class Slider extends AbstractSliderButton {
        protected Slider(int x, int y, int width, int height, Component message, double value) {
            super(x, y, width, height, message, value);
        }

        @Override public final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            extractWidgetRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        public abstract void extractWidgetRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial);
    }

    public abstract static class TextField extends EditBox {
        protected TextField(Font font, int x, int y, int width, int height, Component message) {
            super(font, x, y, width, height, message);
        }

        @Override public final void extractWidgetRenderState(GuiGraphicsExtractor graphics) {
            extractWidgetRenderState(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        public abstract void extractWidgetRenderState(GuiGraphicsExtractor graphics, int x, int y, float partial);
    }

    public abstract static class Action extends AbstractButton {
        protected Action(int x, int y, int width, int height, Component message) {
            super(x, y, width, height, message);
        }

        @Override protected final void extractContents(GuiGraphicsExtractor graphics) {
            extractContents(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        protected abstract void extractContents(GuiGraphicsExtractor graphics, int x, int y, float partial);

        protected final boolean isHoveredOrFocused() { return isHovered() || isFocused(); }
    }

    public abstract static class PushButton extends Button {
        protected PushButton(int x, int y, int width, int height, Component message, OnPress action, CreateNarration narration) {
            super(x, y, width, height, message, action, narration);
        }

        @Override protected final void extractContents(GuiGraphicsExtractor graphics) {
            extractContents(graphics, graphics.mouseX(), graphics.mouseY(), graphics.partialTicks());
        }

        protected abstract void extractContents(GuiGraphicsExtractor graphics, int x, int y, float partial);

        protected final boolean isHoveredOrFocused() { return isHovered() || isFocused(); }
    }

    public abstract static class SelectionList<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList<E> {
        protected SelectionList(Minecraft client, int width, int height, int y, int rowHeight) {
            super(client, width, height, y, rowHeight);
        }

        @Override protected final void extractScrollbar(GuiGraphicsExtractor graphics) {
            extractScrollbar(graphics, graphics.mouseX(), graphics.mouseY());
        }

        protected abstract void extractScrollbar(GuiGraphicsExtractor graphics, int x, int y);
    }

    public abstract static class ListEntry<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList.Entry<E> {
        @Override public final void extractContent(GuiGraphicsExtractor graphics, boolean hovered) {
            extractContent(graphics, graphics.mouseX(), graphics.mouseY(), hovered, graphics.partialTicks());
        }

        public abstract void extractContent(GuiGraphicsExtractor graphics, int x, int y, boolean hovered, float partial);
    }

    public abstract static class PanelElement implements GuiElementRenderState {
        private final GuiPipeline pipeline;

        protected PanelElement(boolean textured) {
            this.pipeline = textured ? TEXTURED : GuiPipeline.DEFAULT;
        }

        protected PanelElement(GuiElementRenderState source) {
            this.pipeline = source.pipeline();
        }

        @Override public final GuiPipeline pipeline() { return pipeline; }
    }
}
