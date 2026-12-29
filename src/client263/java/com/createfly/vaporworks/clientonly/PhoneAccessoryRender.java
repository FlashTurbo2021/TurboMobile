package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.client.PhoneAccessories;
import com.createfly.vaporworks.client.PhoneAccessoryStore;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.client.PhoneHandset;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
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

    public record Visual(List<PhoneAccessories.Placement> placements, float swing, float sway, float lift) {
        public Visual(List<PhoneAccessories.Placement> placements) {
            this(placements, 0, 0, 0);
        }
    }

    private static final class Motion {
        PhoneAccessories.Pendulum pendulum = new PhoneAccessories.Pendulum();
        Vec3 position;
        Vec3 velocity = Vec3.ZERO;
        float swing, sway, lift, stride, yaw;
        boolean grounded;

        void update(Player player) {
            Vec3 point = player.position();
            boolean onGround = player.onGround();
            float heading = player.getYRot();
            if (position == null || point.distanceToSqr(position) > 4) {
                position = point;
                velocity = Vec3.ZERO;
                grounded = onGround;
                yaw = heading;
                stride = swing = sway = lift = 0;
                pendulum = new PhoneAccessories.Pendulum();
                return;
            }
            Vec3 movement = point.subtract(position);
            Vec3 measured = movement.scale(20);
            Vec3 speed = new Vec3((velocity.x + measured.x) * .5, measured.y, (velocity.z + measured.z) * .5);
            float radians = heading * Mth.DEG_TO_RAD;
            Vec3 relativeSpeed = speed.yRot(radians);
            Vec3 acceleration = speed.subtract(velocity).scale(20).yRot(radians);
            float gait = onGround ? (float)Math.min(1, speed.horizontalDistance() / 5.5) : 0;
            if (player.isSprinting()) gait *= 1.65f;
            stride = (float)((stride + movement.horizontalDistance() * 2.45) % Math.TAU);
            float bob = Mth.sin(stride);
            swing = pendulum.swing;
            sway = pendulum.sway;
            lift = pendulum.lift;
            if (grounded && !onGround && speed.y > 1) pendulum.impact(-2.7f);
            if (!grounded && onGround && velocity.y < -.9) pendulum.impact((float)(-velocity.y * 1.16));
            pendulum.step((float)(-.62 * acceleration.x) + 16 * bob * gait - .37f * Mth.wrapDegrees(heading - yaw),
                    (float)(-.57 * acceleration.z - 1.9 * relativeSpeed.z) + 6 * Mth.cos(stride) * gait,
                    (float)(-.16 * acceleration.y) + 2.8f * bob * bob * gait, .05f);
            position = point;
            velocity = speed;
            grounded = onGround;
            yaw = heading;
        }

        Visual visual(List<PhoneAccessories.Placement> placements, float partialTick) {
            return new Visual(placements, Mth.lerp(partialTick, swing, pendulum.swing),
                    Mth.lerp(partialTick, sway, pendulum.sway), Mth.lerp(partialTick, lift, pendulum.lift));
        }
    }

    static void tick(Minecraft client) {
        MOTION.keySet().removeIf(player -> player.isRemoved() || player.level() != client.level);
        MOTION.forEach((player, motion) -> motion.update(player));
    }

    public static Visual visual(Player player, String profile) {
        var placements = AccessoriesPresence.visible(player, profile);
        if (player == null || placements.stream().noneMatch(entry -> entry.style() == PhoneAccessories.Style.CHARM)) {
            return new Visual(placements);
        }
        var motion = MOTION.computeIfAbsent(player, holder -> {
            var sample = new Motion();
            sample.update(holder);
            return sample;
        });
        float partialTick = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        return motion.visual(placements, partialTick);
    }

    public static Visual handset(Player player, PhoneHandset handset, boolean unfolded) {
        return visual(player, PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null,
                unfolded || PhoneHandMode.alwaysOpen(handset.model())));
    }

    @Override
    public void submit(Visual visual, PoseStack pose, SubmitNodeCollector collector,
                       int light, int overlay, boolean foil, int outline) {
        if (visual == null || visual.placements.isEmpty()) return;
        var basis = pose.last().normal().transpose(new org.joml.Matrix3f());
        var viewer = basis.transform(new Vector3f(0, 0, 1)).normalize();
        var down = basis.transform(new Vector3f(0, -1, 0)).normalize();
        var mesh = PhoneAccessories.geometry(visual.placements, visual.swing, visual.sway, visual.lift, viewer, down,
                System.nanoTime());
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
        return new Visual(List.of());
    }

    private PhoneAccessoryRender() {}
}
