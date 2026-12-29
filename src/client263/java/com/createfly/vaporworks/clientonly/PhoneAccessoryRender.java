package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.client.PhoneAccessories;
import com.createfly.vaporworks.client.PhoneAccessoryStore;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.client.PhoneHandset;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class PhoneAccessoryRender implements SpecialModelRenderer<PhoneAccessoryRender.Visual> {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("vaporworks", "textures/misc/boombox_white.png");
    public static final PhoneAccessoryRender INSTANCE = new PhoneAccessoryRender();
    private static final WeakHashMap<Player, Motion> MOTION = new WeakHashMap<>();

    public record Visual(List<PhoneAccessories.Placement> placements, float swing, float sway) {}

    private static final class Motion {
        final PhoneAccessories.Pendulum pendulum = new PhoneAccessories.Pendulum();
        Vec3 position;
        Vec3 velocity = Vec3.ZERO;
        long sampled;

        void update(Player player) {
            long now = System.nanoTime();
            float seconds = (now - sampled) / 1_000_000_000f;
            if (seconds < .01f) return;
            Vec3 point = player.position();
            if (position == null || seconds > .4f || point.distanceToSqr(position) > 4) {
                position = point;
                velocity = Vec3.ZERO;
                sampled = now;
                return;
            }
            Vec3 speed = point.subtract(position).scale(1 / seconds);
            Vec3 smoothed = velocity.lerp(speed, Math.min(1, seconds * 7));
            Vec3 acceleration = smoothed.subtract(velocity).scale(1 / seconds).yRot((float)Math.toRadians(player.getYRot()));
            pendulum.step((float)-acceleration.x, (float)-acceleration.z, seconds);
            position = point;
            velocity = smoothed;
            sampled = now;
        }
    }

    public static Visual visual(Player player, String profile) {
        var placements = AccessoriesPresence.visible(player, profile);
        if (placements.isEmpty() || player == null) return new Visual(placements, 0, 0);
        var motion = MOTION.computeIfAbsent(player, ignored -> new Motion());
        motion.update(player);
        return new Visual(placements, motion.pendulum.swing, motion.pendulum.sway);
    }

    public static Visual handset(Player player, PhoneHandset handset, boolean unfolded) {
        return visual(player, PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null,
                unfolded || PhoneHandMode.alwaysOpen(handset.model())));
    }

    @Override
    public void submit(Visual visual, PoseStack pose, SubmitNodeCollector collector,
                       int light, int overlay, boolean foil, int outline) {
        if (visual == null || visual.placements.isEmpty()) return;
        Vector3f viewer = pose.last().normal().transpose(new org.joml.Matrix3f())
                .transform(new Vector3f(0, 0, 1)).normalize();
        var mesh = PhoneAccessories.geometry(visual.placements, visual.swing, visual.sway, viewer, System.nanoTime());
        var opaque = new ArrayList<PhoneAccessories.Quad>();
        var highlights = new ArrayList<PhoneAccessories.Quad>();
        for (var face : mesh) {
            ((face.color() >>> 24) == 255 ? opaque : highlights).add(face);
        }
        submitMesh(pose, collector, RenderTypes.entityCutout(WHITE), opaque, light, overlay);
        submitMesh(pose, collector, RenderTypes.entityTranslucentEmissive(WHITE), highlights, 0xf000f0, overlay);
    }

    private static void submitMesh(PoseStack pose, SubmitNodeCollector collector, RenderType material,
                                   List<PhoneAccessories.Quad> mesh, int light, int overlay) {
        if (mesh.isEmpty()) return;
        collector.submitCustomGeometry(pose, material, (matrix, out) -> {
            for (var face : mesh) {
                Vector3f normal = face.normal();
                for (var point : List.of(face.a(), face.b(), face.c(), face.d())) {
                    out.addVertex(matrix, point.x, point.y, point.z).setColor(face.color()).setUv(.5f, .5f)
                            .setOverlay(overlay).setLight(light).setNormal(matrix, normal.x, normal.y, normal.z);
                }
            }
        });
    }

    @Override
    public void getExtents(Consumer<Vector3fc> output) {}

    @Override
    public Visual extractArgument(ItemStack stack) {
        return new Visual(List.of(), 0, 0);
    }

    private PhoneAccessoryRender() {}
}
