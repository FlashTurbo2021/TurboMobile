package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.client.PhoneAccessories;
import com.createfly.vaporworks.client.PhoneAccessoryStore;
import com.createfly.vaporworks.client.PhoneCallView;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.client.PhoneHandset;
import com.createfly.vaporworks.client.PhoneTricks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.joml.Matrix3f;
import org.joml.Quaternionf;

import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class PhoneAccessoryRender implements SpecialModelRenderer<PhoneAccessoryRender.Visual> {
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("vaporworks", "textures/misc/boombox_white.png");
    public static final PhoneAccessoryRender INSTANCE = new PhoneAccessoryRender();
    private static final WeakHashMap<Player, Motion> MOTION = new WeakHashMap<>();

    public record Visual(List<PhoneAccessories.Placement> placements, float swing, float sway, float lift,
                         float hingeSpeed) {
        public Visual(List<PhoneAccessories.Placement> placements) {
            this(placements, 0, 0, 0, 0);
        }
    }

    private static final class Motion {
        PhoneAccessories.Pendulum pendulum = new PhoneAccessories.Pendulum();
        final PhoneAccessories.Hinge hinge = new PhoneAccessories.Hinge();
        Vec3 position;
        Vec3 velocity = Vec3.ZERO;
        float swing, sway, lift, stride, yaw, pitch, hingeSpeed;
        float rise, riseSpeed, roll, tumble;
        boolean grounded, raised;
        int hurtTime;
        Pose posture;
        LivingEntity.SwingDescription armSwing;
        String handset = "";

        void update(Minecraft client, Player player) {
            Vec3 point = player.position();
            boolean onGround = player.onGround();
            float heading = player.getYRot();
            boolean fresh = position == null || point.distanceToSqr(position) > 4;
            boolean holding = PhoneCallView.holdingHandset(player);
            if (fresh) {
                position = point;
                velocity = Vec3.ZERO;
                grounded = onGround;
                yaw = heading;
                pitch = player.getXRot();
                stride = swing = sway = lift = hingeSpeed = rise = riseSpeed = roll = tumble = 0;
                pendulum = new PhoneAccessories.Pendulum();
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
            hingeSpeed = hinge.speed();
            react(player, holding, fresh);
            if (player == client.player) trick(client);
            if (grounded && !onGround && speed.y > 1) pendulum.impact(-2.7f);
            if (!grounded && onGround && velocity.y < -.9) pendulum.impact((float)(-velocity.y * 1.16));
            pendulum.step((float)(-.62 * acceleration.x) + 16 * bob * gait - .37f * Mth.wrapDegrees(heading - yaw),
                    (float)(-.57 * acceleration.z - 1.9 * relativeSpeed.z) + 6 * Mth.cos(stride) * gait
                            - .53f * (player.getXRot() - pitch),
                    (float)(-.16 * acceleration.y) + 2.8f * bob * bob * gait, .05f);
            position = point;
            velocity = speed;
            grounded = onGround;
            yaw = heading;
            pitch = player.getXRot();
        }

        private void react(Player player, boolean holding, boolean fresh) {
            var swing = player.getCurrentSwing();
            var pose = player.getPose();
            int hurt = player.hurtTime;
            if (!fresh) {
                if (swing != null && swing != armSwing) {
                    boolean left = swing.hand().asArm(player.getMainArm()) == HumanoidArm.LEFT;
                    pendulum.impulse(left ? -3.4f : 3.4f, -3.8f, 2.7f);
                }
                if (hurt > hurtTime) pendulum.impulse(-2.2f, 4.5f, 4.7f);
                if (holding != raised) pendulum.impulse(1.3f, holding ? 1.8f : -1.8f, holding ? -1.8f : 2.8f);
                if (pose != posture) pendulum.impulse(.7f, -1.45f, 2.2f);
            }
            var phone = holding ? PhoneCallView.handset(player) : PhoneCallView.itemHandset(player.getMainHandItem());
            if (!holding && (phone == null || !PhoneHandMode.foldable(phone.model()))) {
                var offhand = PhoneCallView.itemHandset(player.getOffhandItem());
                if (offhand != null) phone = offhand;
            }
            String model = phone == null ? "" : phone.model();
            boolean open = player == Minecraft.getInstance().player
                    ? PhoneHandMode.unfolded(model) : holding && CallHandsetVisual.unfoldedFor(player);
            if (fresh || !model.equals(handset)) {
                hinge.reset(open);
                hingeSpeed = 0;
            }
            hinge.target(open);
            hinge.step(pendulum, PhoneHandMode.openByDefault(model), .05f);
            armSwing = swing;
            posture = pose;
            hurtTime = hurt;
            raised = holding;
            handset = model;
        }

        private void trick(Minecraft client) {
            var action = PhoneTricks.avatarMotion(client, 1);
            var motion = action == null ? null : action.motion();
            float nextRise = motion == null ? 0 : motion.rise();
            float nextRoll = motion == null ? 0 : motion.roll();
            float nextTumble = motion == null ? 0 : motion.tumble();
            float speed = nextRise - rise;
            pendulum.impulse(.054f * Mth.wrapDegrees(roll - nextRoll),
                    .055f * Mth.wrapDegrees(tumble - nextTumble), (riseSpeed - speed) * 29);
            rise = nextRise;
            riseSpeed = speed;
            roll = nextRoll;
            tumble = nextTumble;
        }

        Visual visual(List<PhoneAccessories.Placement> placements, float partialTick) {
            return new Visual(placements, Mth.lerp(partialTick, swing, pendulum.swing),
                    Mth.lerp(partialTick, sway, pendulum.sway), Mth.lerp(partialTick, lift, pendulum.lift),
                    Mth.lerp(partialTick, hingeSpeed, hinge.speed()));
        }
    }

    static void tick(Minecraft client) {
        MOTION.keySet().removeIf(player -> player.isRemoved() || player.level() != client.level);
        MOTION.forEach((player, motion) -> motion.update(client, player));
    }

    public static Visual visual(Player player, String profile) {
        var placements = AccessoriesPresence.visible(player, profile);
        if (player == null || placements.stream().noneMatch(entry -> entry.style() == PhoneAccessories.Style.CHARM)) {
            return new Visual(placements);
        }
        var client = Minecraft.getInstance();
        var motion = MOTION.computeIfAbsent(player, holder -> {
            var sample = new Motion();
            sample.update(client, holder);
            return sample;
        });
        float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(true);
        return motion.visual(placements, partialTick);
    }

    public static Visual handset(Player player, PhoneHandset handset, boolean unfolded) {
        return visual(player, PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null, unfolded));
    }

    @Override
    public void submit(Visual visual, PoseStack pose, SubmitNodeCollector collector,
                       int light, int overlay, boolean foil, int outline) {
        if (visual == null || visual.placements.isEmpty()) return;
        var basis = pose.last().normal().transpose(new org.joml.Matrix3f());
        var viewer = basis.transform(new Vector3f(0, 0, 1)).normalize();
        var down = basis.transform(new Vector3f(0, -1, 0)).normalize();
        var mesh = PhoneAccessories.mesh(visual.placements, visual.swing, visual.sway, visual.lift, viewer, down,
                System.nanoTime());
        var opaque = new ArrayList<PhoneAccessories.Quad>();
        var highlights = new ArrayList<PhoneAccessories.Quad>();
        for (var face : mesh.quads()) {
            ((face.color() >>> 24) == 255 ? opaque : highlights).add(face);
        }
        submitMesh(pose, collector, RenderTypes.entityCutout(WHITE), opaque, light, overlay);
        submitMesh(pose, collector, RenderTypes.entityTranslucentEmissive(WHITE), highlights, 0xf000f0, overlay);
        var client = Minecraft.getInstance();
        for (var item : mesh.items()) {
            var state = new ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(state, item.item().stack(), ItemDisplayContext.NONE,
                    client.level, null, 0);
            pose.pushPose();
            pose.translate(item.center().x, item.center().y, item.center().z);
            var orientation = new Matrix3f().setColumn(0, item.right()).setColumn(1, item.up()).setColumn(2, item.front());
            pose.rotate(new Quaternionf().setFromNormalized(orientation));
            pose.scale(item.size(), item.size(), item.depthScale());
            state.submit(pose, collector, light, overlay, outline);
            pose.popPose();
        }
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
