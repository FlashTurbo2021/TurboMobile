package com.createfly.vaporworks.platform;

import com.createfly.vaporworks.client.LandlineControls;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.decoration.ItemFrame;

import java.util.function.BiConsumer;

/** Bridges the vanilla GUI extraction hooks while sharing the phone layout and widget code. */
public final class GuiCompat {
    public static final RenderPipeline TEXTURED = RenderPipelines.GUI_TEXTURED;

    private GuiCompat() {}

    public static void attachHudBefore(Identifier before, Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> draw) {
        HudElementRegistry.attachElementBefore(before, id, draw::accept);
    }

    public static KeyEvent keyEvent(int key, int shortcut, int modifiers) {
        return new KeyEvent(key, shortcut, modifiers);
    }

    public static TextureSetup texture(Identifier image) {
        if (image == null) return TextureSetup.noTexture();
        var texture = Minecraft.getInstance().getTextureManager().getTexture(image);
        return TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler());
    }

    public static void extract(Renderable widget, GuiGraphicsExtractor graphics, int x, int y, float partial) {
        widget.extractRenderState(graphics, x, y, partial);
    }

    public abstract static class ScreenBase extends Screen {
        protected ScreenBase(Component title) {
            super(title);
        }
    }

    public abstract static class Landline extends LandlineControls {
        protected Landline(Kind kind, ItemFrame frame, NumberBook book) {
            super(kind, frame, book);
        }
    }

    public abstract static class Widget extends AbstractWidget {
        protected Widget(int x, int y, int width, int height, Component message) {
            super(x, y, width, height, message);
        }
    }

    public abstract static class ScrollArea extends AbstractScrollArea {
        protected ScrollArea(int x, int y, int width, int height, Component message, ScrollbarSettings settings) {
            super(x, y, width, height, message, settings);
        }
    }

    public abstract static class Slider extends AbstractSliderButton {
        protected Slider(int x, int y, int width, int height, Component message, double value) {
            super(x, y, width, height, message, value);
        }
    }

    public abstract static class TextField extends EditBox {
        protected TextField(Font font, int x, int y, int width, int height, Component message) {
            super(font, x, y, width, height, message);
        }
    }

    public abstract static class Action extends AbstractButton {
        protected Action(int x, int y, int width, int height, Component message) {
            super(x, y, width, height, message);
        }
    }

    public abstract static class PushButton extends Button {
        protected PushButton(int x, int y, int width, int height, Component message, OnPress action, CreateNarration narration) {
            super(x, y, width, height, message, action, narration);
        }
    }

    public abstract static class SelectionList<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList<E> {
        protected SelectionList(Minecraft client, int width, int height, int y, int rowHeight) {
            super(client, width, height, y, rowHeight);
        }
    }

    public abstract static class ListEntry<E extends ObjectSelectionList.Entry<E>> extends ObjectSelectionList.Entry<E> {
    }

    public abstract static class PanelElement implements GuiElementRenderState {
        private final RenderPipeline pipeline;

        protected PanelElement(boolean textured) {
            this.pipeline = textured ? TEXTURED : RenderPipelines.GUI;
        }

        protected PanelElement(GuiElementRenderState source) {
            this.pipeline = source.pipeline();
        }

        @Override public final RenderPipeline pipeline() { return pipeline; }
    }
}
