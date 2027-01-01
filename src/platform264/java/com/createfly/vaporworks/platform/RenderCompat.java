package com.createfly.vaporworks.platform;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import org.joml.Vector4fc;

import java.util.Optional;
import java.util.OptionalDouble;

public final class RenderCompat {
    private RenderCompat() {}

    public static RenderPass openPhoneScene(CommandEncoder encoder, RenderTarget target, Vector4fc sky) {
        return encoder.createRenderPass(() -> "Phone call view", RenderPassLayouts.COLOR_DEPTH, target.getColorTextureView(),
                Optional.of(sky), target.getDepthTextureView(), OptionalDouble.of(0));
    }

    public static void renderWeather(WeatherEffectRenderer renderer, WeatherRenderState weather, RenderPass pass) {
        renderer.render(weather, pass, null);
    }

    public static void submitArm(AvatarRenderer<?> renderer, PoseStack pose, SubmitNodeCollector collector,
                                 int light, AvatarRenderState state, boolean right) {
        var skin = state.skin.body().texturePath();
        if (right) renderer.submitRightHand(pose, collector, light, skin, state.showRightSleeve);
        else renderer.submitLeftHand(pose, collector, light, skin, state.showLeftSleeve);
    }
}
