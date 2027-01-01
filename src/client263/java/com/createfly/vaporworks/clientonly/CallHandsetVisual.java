package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.client.CallScreenTexture;
import com.createfly.vaporworks.client.PhoneAccessories;
import com.createfly.vaporworks.client.PhoneCallView;
import com.createfly.vaporworks.client.PhoneHandDisplay;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.client.PhoneHandset;
import com.createfly.vaporworks.client.PhoneModelDimensions;
import com.createfly.vaporworks.client.PhoneTricks;
import com.createfly.vaporworks.client.PhoneWallMount;
import com.createfly.vaporworks.client.PhoneWorldPhoto;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.EnumSet;

/** The case and live display sit in the same first-person pose as the holding arm. */
public final class CallHandsetVisual {
    private static final Identifier SHELL =
            Identifier.fromNamespaceAndPath("vaporworks", "textures/misc/boombox_white.png");
    private static final FontDescription PHONE_FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("vaporworks", "phone"));
    private static final float FRONT = .07f;
    private static final float MODEL_SCALE = 1.55f;
    public static final float MESH_UNIT = MODEL_SCALE / 16;
    private static final String DUO = "handset_008";
    private static final Popup LOCAL_POPUP = new Popup();
    private static final Popup PEER_POPUP = new Popup();
    private static final ModelPart.Cube LEFT_FINGER = fingerCube(36, 60);
    private static final ModelPart.Cube RIGHT_FINGER = fingerCube(44, 28);

    private record Screen(float left, float bottom, float right, float top, float depth, float corner) {
        float aspect() { return (right - left) / (top - bottom); }
        float cornerX() { return corner * (SCREEN_RIGHT - SCREEN_LEFT) / (right - left); }
        float cornerY() { return corner * (SCREEN_TOP - SCREEN_BOTTOM) / (top - bottom); }

        void position(PoseStack pose) {
            float xScale = (right - left) * MODEL_SCALE / (16 * (SCREEN_RIGHT - SCREEN_LEFT));
            float yScale = (top - bottom) * MODEL_SCALE / (16 * (SCREEN_TOP - SCREEN_BOTTOM));
            float x = (8 - (left + right) / 2) * MODEL_SCALE / 16;
            float y = ((bottom + top) / 2 - 8) * MODEL_SCALE / 16;
            pose.translate(x, y - (SCREEN_BOTTOM + SCREEN_TOP) * yScale / 2,
                    (8 - depth) * MODEL_SCALE / 16 - FRONT + .001f);
            pose.scale(xScale, yScale, 1);
        }
    }

    private static Screen screen(String model, boolean unfolded) {
        var face = PhoneModelDimensions.of(model, unfolded).display();
        return new Screen(face.left(), face.bottom(), face.right(), face.top(), face.depth(), face.corner());
    }

    public static float displayAspect(String model, boolean unfolded) {
        return screen(model, unfolded).aspect();
    }

    public static float callAspect(String model, boolean unfolded) {
        float aspect = screen(model, unfolded).aspect();
        return aspect > .70f && (!model.equals(DUO) || unfolded) ? 236f / 440f : aspect;
    }

    private static final class Popup {
        private boolean open;
        private float start;
        private long changed;

        float value(boolean enabled) {
            long now = System.nanoTime();
            float t = Math.clamp((now - changed) / 220_000_000f, 0, 1);
            float progress = net.minecraft.util.Mth.lerp(t * t * (3 - 2 * t), start, open ? 1f : 0f);
            if (enabled != open) {
                open = enabled;
                start = progress;
                changed = now;
            }
            return progress;
        }
    }

    public static float extension(boolean local) {
        return local ? LOCAL_POPUP.value(PhoneCallView.localFrontCamera()) : PEER_POPUP.value(VoiceBridgeCalls.peerCamera());
    }

    public static float extensionFor(net.minecraft.world.entity.player.Player player) {
        if (player == Minecraft.getInstance().player) return extension(true);
        if (HandsetPresence.front(player)) return 1f;
        return player.getUUID().equals(VoiceBridgeCalls.videoPeer()) ? extension(false) : 0f;
    }

    public static boolean unfoldedFor(net.minecraft.world.entity.player.Player player) {
        return player == Minecraft.getInstance().player ? PhoneHandMode.unfolded() : HandsetPresence.unfolded(player);
    }

    public static boolean unfoldedFor(net.minecraft.world.entity.player.Player player, PhoneHandset handset) {
        return player == Minecraft.getInstance().player ? PhoneHandMode.unfolded(handset.model()) : HandsetPresence.unfolded(player);
    }
    private static final float SCREEN_LEFT = -.415f, SCREEN_RIGHT = .415f;
    private static final float SCREEN_BOTTOM = -.754f, SCREEN_TOP = .787f;
    public static final float AVATAR_HANDSET_SCALE = .18f;
    private static final float FIRST_PERSON_HANDSET_SCALE = .295f;
    private static final float FIRST_PERSON_EMITTER_SCALE = .248f;
    private static final PhoneAccessoryRender.Visual EMPTY_ACCESSORIES = new PhoneAccessoryRender.Visual(java.util.List.of());

    private CallHandsetVisual() {}

    /** Keeps the handset inside narrow game windows while keeping the grip aligned. */
    private static float horizontalAdjustment(PhoneHandset handset, boolean unfolded) {
        var window = Minecraft.getInstance().getWindow();
        float aspect = (float) window.getWidth() / Math.max(1, window.getHeight());
        float wide = wideOpen(handset.model(), unfolded) ? .06f : 0;
        return wide + .52f * (1 - Math.min(1, aspect / 1.65f));
    }

    public static void submit(PoseStack pose, SubmitNodeCollector out, int light, PhoneHandset handset,
                              boolean unfolded, PhoneAccessoryRender.Visual accessories) {
        pose.pushPose();
        shell(pose, out, light, handset, extension(true), unfolded, accessories);
        var local = Minecraft.getInstance().player;
        if (local != null && PhoneWallMount.torchHand(local) != null)
            submitFlash(pose, out, PhoneModelDimensions.of(handset.model(), unfolded).emitter());
        Screen screen = screen(handset.model(), unfolded);
        screen.position(pose);
        boolean apps = PhoneHandDisplay.active();
        if (apps) {
            var game = Minecraft.getInstance().gameRenderer.gameRenderState();
            var camera = game.levelRenderState.cameraRenderState;
            var projection = new net.minecraft.client.renderer.Projection();
            projection.setupPerspective(.05f, camera.depthFar, camera.hudFov,
                    game.windowRenderState.width, game.windowRenderState.height);
            float sourceAspect = PhoneHandDisplay.aspect();
            float halfWidth = (SCREEN_RIGHT - SCREEN_LEFT) / 2 * Math.min(1, sourceAspect / screen.aspect());
            float halfHeight = (SCREEN_TOP - SCREEN_BOTTOM) / 2 * Math.min(1, screen.aspect() / sourceAspect);
            float center = (SCREEN_BOTTOM + SCREEN_TOP) / 2;
            PhoneHandDisplay.locate(projection.getMatrix(new Matrix4f()).mul(RenderSystem.getModelViewStack()).mul(pose.last().pose()),
                    -halfWidth, halfWidth, center-halfHeight, center+halfHeight, FRONT + .005f);
        }
        display(pose, out, SHELL, 0xff0a0e15, screen, 0, false);
        if (PhoneCallView.screenReady()) {
            float aspect = screen.aspect();
            float sourceAspect = CallScreenTexture.aspect();
            if (Math.abs(aspect / sourceAspect - 1) < .005f) {
                display(pose, out, CallScreenTexture.ID, -1, screen, .003f, false);
            } else {
                float halfWidth = (SCREEN_RIGHT - SCREEN_LEFT) / 2 * Math.min(1, sourceAspect / aspect);
                float halfHeight = (SCREEN_TOP - SCREEN_BOTTOM) / 2 * Math.min(1, aspect / sourceAspect);
                float center = (SCREEN_BOTTOM + SCREEN_TOP) / 2;
                out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(CallScreenTexture.ID), (p, c) ->
                        panel(c, p, 0xf000f0, -1, -halfWidth, center-halfHeight, halfWidth, center+halfHeight,
                                FRONT + .003f, 0, 1, 0, 1));
            }
        }
        if (!apps && PhoneCallView.showingCallHandset()) {
            caption(pose, out, Component.literal(PhoneCallView.peerName()), .663f, .012f, .72f, true);
            caption(pose, out, PhoneCallView.handsetStatus(), .554f, .008f);
            menu(pose, out);

        }
        if (unfolded && PhoneHandMode.foldable(handset.model())) foldCrease(pose, out, handset.model().equals("handset_009"));
        if (!PhoneHandDisplay.hasClockIsland()) frontCamera(pose, out, handset.model(), unfolded, screen);
        pose.popPose();
    }

    private static boolean wideOpen(String model, boolean unfolded) {
        return unfolded && (model.equals(DUO) || model.equals("handset_010"));
    }

    public static float positionHandset(PoseStack pose, HumanoidArm arm, PhoneHandset handset, boolean unfolded,
                                        boolean lowered, PhoneAccessoryRender.Visual accessories) {
        return positionHandset(pose, arm, handset, unfolded, lowered, accessories, FIRST_PERSON_HANDSET_SCALE);
    }

    private static float positionHandset(PoseStack pose, HumanoidArm arm, PhoneHandset handset, boolean unfolded,
                                         boolean lowered, PhoneAccessoryRender.Visual accessories, float baseScale) {
        float side = arm == HumanoidArm.LEFT ? 1 : -1;
        float adjustment = horizontalAdjustment(handset, unfolded);
        pose.translate(side * ((lowered ? -.41f : -.385f) + adjustment), lowered ? -.205f : -.09f, -.76f);
        pose.rotate(Axis.YP.rotationDegrees(side * (lowered ? 18 : handset.model().equals(DUO) && !unfolded ? 13 : 8)));
        pose.rotate(Axis.XP.rotationDegrees(lowered ? -14 : -6));
        pose.rotate(Axis.ZP.rotationDegrees(side * (lowered ? -11 : -6)));
        moveWithHinge(pose, handset, side, accessories.hingeSpeed());
        float scale = baseScale * PhoneModelDimensions.of(handset.model(), unfolded).handFit();
        pose.scale(scale, scale, scale);
        fitCharmInFrame(pose, scale, accessories);
        return scale;
    }

    private static void fitCharmInFrame(PoseStack pose, float scale, PhoneAccessoryRender.Visual accessories) {
        if (accessories.placements().isEmpty()) return;
        var camera = Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        float slope = .82f * (float) Math.tan(Math.toRadians(camera.hudFov / 2));
        float radiusScale = scale * MODEL_SCALE * (float) Math.hypot(1, slope);
        var matrix = pose.last().pose();
        var view = RenderSystem.getModelViewStack();
        var modelView = new Matrix4f(view).mul(matrix);
        float rise = 0;
        for (var entry : accessories.placements()) {
            if (entry.style() != PhoneAccessories.Style.CHARM) continue;
            // Project the whole swing envelope against a plane above the bottom of the view.
            Vector3f anchor = entry.point().mul(-MODEL_SCALE, MODEL_SCALE, -MODEL_SCALE);
            modelView.transformPosition(anchor);
            rise = Math.max(rise, slope * anchor.z - anchor.y + radiusScale * PhoneAccessories.charmRadius(entry));
        }
        if (rise > 0) {
            Vector3f lift = new Matrix4f(view).invert().transformDirection(0, rise, 0, new Vector3f());
            matrix.setTranslation(matrix.m30() + lift.x, matrix.m31() + lift.y, matrix.m32() + lift.z);
        }
    }

    public static void submitLowered(PoseStack pose, SubmitNodeCollector out, int light, PhoneHandset handset,
                                     boolean unfolded, PhoneAccessoryRender.Visual accessories) {
        submitLowered(pose, out, light, handset, unfolded, accessories, false);
    }

    public static void submitLowered(PoseStack pose, SubmitNodeCollector out, int light, PhoneHandset handset,
                                     boolean unfolded, PhoneAccessoryRender.Visual accessories, boolean torch) {
        pose.pushPose();
        var face = screen(handset.model(), unfolded);
        shell(pose, out, light, handset, 0, unfolded, accessories);
        if (torch) submitFlash(pose, out, PhoneModelDimensions.of(handset.model(), unfolded).emitter());
        face.position(pose);
        display(pose, out, SHELL, 0xff101923, face, 0, false);
        roundedPanel(pose, out, SHELL, 0x7562788c, 0, -.68f, .125f, .010f, .010f, pixelAspect(face), .005f);
        if (unfolded && PhoneHandMode.foldable(handset.model())) foldCrease(pose, out, handset.model().equals("handset_009"));
        frontCamera(pose, out, handset.model(), unfolded, face);
        pose.popPose();
    }

    private static void foldCrease(PoseStack pose, SubmitNodeCollector out, boolean horizontal) {
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(SHELL), (p, c) -> {
            float z = FRONT + .006f;
            if (horizontal) {
                panel(c, p, 0xf000f0, 0x10050810, SCREEN_LEFT, -.004f, SCREEN_RIGHT, .001f, z, 0, 1, 0, 1);
                panel(c, p, 0xf000f0, 0x08d1dcf0, SCREEN_LEFT, .001f, SCREEN_RIGHT, .004f, z, 0, 1, 0, 1);
            } else {
                panel(c, p, 0xf000f0, 0x10050810, -.003f, SCREEN_BOTTOM, .001f, SCREEN_TOP, z, 0, 1, 0, 1);
                panel(c, p, 0xf000f0, 0x08d1dcf0, .001f, SCREEN_BOTTOM, .003f, SCREEN_TOP, z, 0, 1, 0, 1);
            }
        });
    }

    private static void display(PoseStack pose, SubmitNodeCollector out, Identifier texture, int color,
                                Screen screen, float lift, boolean topDown) {
        display(pose, out, texture, color, screen, lift, topDown, new Viewfinder(0, 0, 1, 1));
    }

    private static void display(PoseStack pose, SubmitNodeCollector out, Identifier texture, int color,
                                Screen screen, float lift, boolean topDown, Viewfinder uv) {
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (p, c) -> {
            float height = SCREEN_TOP - SCREEN_BOTTOM;
            float radius = screen.cornerY();
            float z = FRONT + .002f + lift;
            panel(c, p, 0xf000f0, color, SCREEN_LEFT, SCREEN_BOTTOM + radius, SCREEN_RIGHT, SCREEN_TOP - radius,
                    z, uv.u0, uv.u1, uv.v(v(radius / height, topDown)), uv.v(v(1 - radius / height, topDown)));
            for (int i = 0; i < 6; i++) {
                float low = radius * i / 6, high = radius * (i + 1) / 6;
                float arc = 1 - (i + .27f) / 6;
                float inset = screen.cornerX() * (1 - (float)Math.sqrt(1 - arc * arc));
                float u = inset / (SCREEN_RIGHT - SCREEN_LEFT);
                panel(c, p, 0xf000f0, color, SCREEN_LEFT + inset, SCREEN_BOTTOM + low, SCREEN_RIGHT - inset, SCREEN_BOTTOM + high,
                        z, uv.u(u), uv.u(1-u), uv.v(v(low/height, topDown)), uv.v(v(high/height, topDown)));
                panel(c, p, 0xf000f0, color, SCREEN_LEFT + inset, SCREEN_TOP - high, SCREEN_RIGHT - inset, SCREEN_TOP - low,
                        z, uv.u(u), uv.u(1-u), uv.v(v(1-high/height, topDown)), uv.v(v(1-low/height, topDown)));
            }
        });
    }

    private static float v(float fromBottom, boolean topDown) { return topDown ? 1 - fromBottom : fromBottom; }

    private static void frontCamera(PoseStack pose, SubmitNodeCollector out, String model, boolean unfolded, Screen face) {
        if (model.equals(PhoneHandset.MI_9T) || model.equals("handset_009") && !unfolded) return;
        float ux = (SCREEN_RIGHT - SCREEN_LEFT) / (face.right - face.left);
        float uy = (SCREEN_TOP - SCREEN_BOTTOM) / (face.top - face.bottom);
        if (model.equals("handset_013")) {
            float w = 1.075f * ux, h = .205f * uy, y = SCREEN_TOP - h;
            roundedPanel(pose, out, SHELL, 0xff040609, 0, y, w, h, .14f * uy, pixelAspect(face), .009f);
            out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(SHELL), (part, vertices) ->
                    panel(vertices, part, 0xf000f0, 0xff040609, -w, SCREEN_TOP - .14f * uy, w,
                            SCREEN_TOP, FRONT + .0095f, .5f, .5f, .5f, .5f));
            roundedPanel(pose, out, SHELL, 0xff172332, 2.15f * .27f * ux, y,
                    .081f * ux, .081f * uy, .081f * uy, pixelAspect(face), .011f);
            return;
        }
        boolean island = model.equals("handset_001") || model.equals("handset_004") || model.equals("handset_005")
                || model.equals(DUO);
        float cameraX = switch (model) {
            case DUO -> unfolded ? (face.left + 8) * .5f : (face.left + face.right) * .5f;
            case "handset_010" -> unfolded ? face.right - 1.73f : 8;
            default -> 8;
        };
        float x = ((face.right + face.left) / 2 - cameraX) * ux;
        float y = SCREEN_TOP - .38f * uy;
        float halfWidth = (island ? .52f : .162f) * ux;
        float halfHeight = (island ? .135f : .162f) * uy;
        roundedPanel(pose, out, SHELL, 0xff040609, x, y, halfWidth, halfHeight,
                halfHeight, pixelAspect(face), .009f);
        roundedPanel(pose, out, SHELL, 0xff253750, x + (island ? halfWidth * .546f : 0),
                y, .072f * ux, .072f * uy, .072f * uy, pixelAspect(face), .010f);
    }

    private static void tile(PoseStack pose, SubmitNodeCollector out, Identifier texture, int color,
                             float x, float y, float width, float height, float layer) {
        out.submitCustomGeometry(pose, RenderTypes.entityCutout(texture), (p, c) ->
                panel(c, p, 0xf000f0, color, x - width / 2, y - height, x + width / 2, y,
                        FRONT + layer, 0, 1, 1, 0));
    }

    private static void menu(PoseStack pose, SubmitNodeCollector out) {
        var apps = PhoneHandMode.labels();
        int focus = PhoneHandMode.selected();
        float start = -.40f;
        for (int i = 0; i < apps.size(); i++) {
            float x = (i % 2 == 0 ? -.19f : .19f);
            float y = start - i / 2 * .18f;
            int color = i == focus ? 0xff426ec2 : 0xe5162334;
            out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(SHELL), (p, c) ->
                    panel(c, p, 0xf000f0, color, x - .178f, y - .108f, x + .178f, y + .037f,
                            FRONT + .004f, 0, 1, 0, 1));
            pose.pushPose();
            pose.translate(x, 0, 0);
            caption(pose, out, apps.get(i), y, .0085f, .32f);
            pose.popPose();
        }
    }

    public static void submitInHand(PoseStack pose, SubmitNodeCollector out, int light, HumanoidArm arm,
                                    PhoneHandset handset, float extension, boolean unfolded,
                                    PhoneAccessoryRender.Visual accessories, PhoneTricks.Motion motion, Identifier skin) {
        float side = arm == HumanoidArm.LEFT ? 1 : -1;
        pose.translate(side * .025f, .52f, -.10f);
        pose.rotate(Axis.XP.rotationDegrees(66));
        pose.rotate(Axis.YP.rotationDegrees(side * 12));
        pose.rotate(Axis.ZP.rotationDegrees(180));
        moveWithHinge(pose, handset, side, accessories.hingeSpeed());
        PhoneHandset shown = handset == null ? PhoneHandset.DEFAULT : handset;
        float scale = AVATAR_HANDSET_SCALE * PhoneModelDimensions.of(shown.model(), unfolded).handFit();
        pose.scale(scale, scale, scale);
        pose.translate(0, .52f, 0);
        if (motion != null) {
            pose.translate(0, -.26f * motion.grip(), 0);
            submitGripFingers(pose, out, light, skin, arm, shown, unfolded, motion.grip());
            motion.moveItem(pose, arm, scale, true);
        }
        shell(pose, out, light, shown, extension, unfolded, accessories);
    }

    public static float positionEmitter(PoseStack pose, HumanoidArm arm) {
        return positionHandset(pose, arm, PhoneHandset.DEFAULT, false, true, EMPTY_ACCESSORIES, FIRST_PERSON_EMITTER_SCALE);
    }

    public static void submitTorchInHand(PoseStack pose, SubmitNodeCollector out, int light, PhoneHandset handset,
                                         boolean unfolded, PhoneAccessoryRender.Visual accessories) {
        var dimensions = PhoneModelDimensions.of(handset.model(), unfolded);
        pose.translate(0, .65f, 0);
        pose.rotate(Axis.XP.rotationDegrees(90));
        pose.rotate(Axis.ZP.rotationDegrees(180));
        if (dimensions.emitter().front()) pose.rotate(Axis.YP.rotationDegrees(180));
        float scale = AVATAR_HANDSET_SCALE * dimensions.handFit();
        pose.scale(scale, scale, scale);
        pose.translate(0, .52f, 0);
        shell(pose, out, light, handset, 0, unfolded, accessories);
        submitFlash(pose, out, dimensions.emitter());
    }

    private static void submitFlash(PoseStack pose, SubmitNodeCollector out, PhoneModelDimensions.Emitter led) {
        pose.pushPose();
        pose.translate((8 - led.x()) * MESH_UNIT, (led.y() - 8) * MESH_UNIT, (8 - led.z()) * MESH_UNIT);
        if (!led.front()) pose.rotate(Axis.YP.rotationDegrees(180));
        pose.translate(0, 0, .006);
        // Let light spill past the lens so it still reads as lit at third-person scale.
        float w = 1.4f * led.halfWidth() * MESH_UNIT;
        float h = 1.4f * led.halfHeight() * MESH_UNIT;
        float glow = Math.max(.10f, 3.4f * Math.max(w, h));
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(SHELL), (part, vertices) -> {
            for (int i = 0; i < 20; i++) {
                double a = 2 * Math.PI * i / 20, b = 2 * Math.PI * (i + 1) / 20;
                float cos0 = (float) Math.cos(a), sin0 = (float) Math.sin(a);
                float cos1 = (float) Math.cos(b), sin1 = (float) Math.sin(b);
                float x0 = cos0 * w, y0 = sin0 * h;
                float x1 = cos1 * w, y1 = sin1 * h;
                vertex(vertices, part, 0xf000f0, 0xfffff9ed, 0, 0, 1, 0, 0, 0, .5f, .5f);
                vertex(vertices, part, 0xf000f0, 0xfffff9ed, 0, 0, 1, x0, y0, 0, .5f, .5f);
                vertex(vertices, part, 0xf000f0, 0xfffff9ed, 0, 0, 1, x1, y1, 0, .5f, .5f);
                vertex(vertices, part, 0xf000f0, 0xfffff9ed, 0, 0, 1, 0, 0, 0, .5f, .5f);
                vertex(vertices, part, 0xf000f0, 0xeffff4d8, 0, 0, 1, x0, y0, 0, .5f, .5f);
                vertex(vertices, part, 0xf000f0, 0x00fff4d8, 0, 0, 1, cos0 * glow, sin0 * glow, 0, .5f, .5f);
                vertex(vertices, part, 0xf000f0, 0x00fff4d8, 0, 0, 1, cos1 * glow, sin1 * glow, 0, .5f, .5f);
                vertex(vertices, part, 0xf000f0, 0xeffff4d8, 0, 0, 1, x1, y1, 0, .5f, .5f);
            }
        });
        pose.popPose();
    }

    public static ItemStackRenderState emitterModel(ItemStack stack) {
        var client = Minecraft.getInstance();
        var model = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(model, stack, ItemDisplayContext.NONE, client.level, client.player, 0);
        return model;
    }

    public static void positionEmitterArm(PoseStack pose, HumanoidArm arm, ItemStackRenderState model,
                                         float scale, float grip, float wrist) {
        var bounds = model.getModelBoundingBox();
        float side = arm == HumanoidArm.LEFT ? 1 : -1;
        float edge = (float) -(side > 0 ? bounds.maxX : bounds.minX) * MODEL_SCALE;
        float bottom = (float) bounds.minY * MODEL_SCALE + .16f;
        positionArm(pose, side, scale, grip, wrist, edge, bottom);
    }

    public static void submitEmitter(PoseStack pose, SubmitNodeCollector out, int light, HumanoidArm arm,
                                     ItemStackRenderState model, PhoneTricks.Motion motion, Identifier skin,
                                     float scale, boolean followsAvatarArm) {
        if (motion != null) {
            var bounds = model.getModelBoundingBox();
            submitGripFingers(pose, out, light, skin, arm, motion.grip(),
                    (float) -bounds.minZ * MODEL_SCALE, (float) -bounds.maxZ * MODEL_SCALE);
            motion.moveItem(pose, arm, scale, followsAvatarArm);
        }
        pose.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        pose.rotate(Axis.YP.rotationDegrees(180));
        model.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
    }

    public static void submitEmitterInHand(PoseStack pose, SubmitNodeCollector out, int light, HumanoidArm arm,
                                           ItemStack stack, PhoneTricks.Motion motion, Identifier skin) {
        float side = arm == HumanoidArm.LEFT ? 1 : -1;
        pose.translate(side * .025f, .52f, -.10f);
        pose.rotate(Axis.XP.rotationDegrees(66));
        pose.rotate(Axis.YP.rotationDegrees(side * 12));
        pose.rotate(Axis.ZP.rotationDegrees(180));
        pose.scale(AVATAR_HANDSET_SCALE, AVATAR_HANDSET_SCALE, AVATAR_HANDSET_SCALE);
        pose.translate(0, .52f - .26f * motion.grip(), 0);
        submitEmitter(pose, out, light, arm, emitterModel(stack), motion, skin, AVATAR_HANDSET_SCALE, true);
    }

    private static void moveWithHinge(PoseStack pose, PhoneHandset handset, float side, float speed) {
        if (speed == 0 || handset == null) return;
        if (PhoneHandMode.openByDefault(handset.model())) pose.rotate(Axis.XP.rotationDegrees(-4 * speed));
        else pose.rotate(Axis.YP.rotationDegrees(side * 4 * speed));
    }

    private static void shell(PoseStack pose, SubmitNodeCollector out, int light, PhoneHandset handset, float extension, boolean unfolded, PhoneAccessoryRender.Visual accessories) {
        pose.pushPose();
        pose.scale(MODEL_SCALE, MODEL_SCALE, MODEL_SCALE);
        pose.rotate(Axis.YP.rotationDegrees(180));
        String id = handset.model();
        if (unfolded && PhoneHandMode.foldable(id)) id += "_open";
        submitModel(pose, out, light, handset, id);
        PhoneAccessoryRender.INSTANCE.submit(accessories, pose, out, light, OverlayTexture.NO_OVERLAY, false, 0);
        if (handset.model().equals(PhoneHandset.MI_9T) && extension > .001f) {
            pose.translate(0, extension * .057f, 0);
            submitModel(pose, out, light, handset, "mi_9t_popup");
        }
        pose.popPose();
    }

    private static void submitModel(PoseStack pose, SubmitNodeCollector out, int light, PhoneHandset handset, String model) {
        var client = Minecraft.getInstance();
        var state = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(state, handset.stack(model),
                ItemDisplayContext.NONE, client.level, null, 0);
        state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
    }

    private static final float WALL_SCALE = .31f;

    public record Viewfinder(float u0, float v0, float u1, float v1) {
        float u(float position) { return u0 + (u1 - u0) * position; }
        float v(float position) { return v0 + (v1 - v0) * position; }
    }

    public enum WallControl {
        MODE(-.267f, .622f, .119f, .106f), TIMER(-.054f, .622f, .081f, .106f),
        LIGHT(.143f, .622f, .104f, .106f), REMOVE(.323f, .622f, .067f, .106f),
        SHUTTER(0, -.551f, .375f, .144f);

        private final float x, y, halfWidth, halfHeight;

        WallControl(float x, float y, float halfWidth, float halfHeight) {
            this.x = x;
            this.y = y;
            this.halfWidth = halfWidth;
            this.halfHeight = halfHeight;
        }
    }

    public record WallDisplay(boolean video, boolean recording, int countdown, int timer, boolean light,
                              String notice, boolean controls, WallControl focus, String shutterKey) {}

    public static void submitWall(PoseStack pose, SubmitNodeCollector out, PhoneHandset handset, boolean unfolded,
                                  WallDisplay display, Viewfinder viewfinder, PhoneAccessoryRender.Visual accessories,
                                  int light) {
        var face = screen(handset.model(), unfolded);
        pose.pushPose();
        pose.scale(WALL_SCALE, WALL_SCALE, WALL_SCALE);
        if (display != null) shell(pose, out, light, handset, 0, unfolded, accessories);
        face.position(pose);
        if (display == null) {
            roundedPanel(pose, out, SHELL, 0x395af5e9, 0, .012f, .42f, .786f, .075f, pixelAspect(face), .003f);
            frameCorners(pose, out, .385f, .72f, 0xff81f4e8);
        } else {
            if (viewfinder == null) display(pose, out, SHELL, 0xff101a22, face, 0, false);
            else display(pose, out, CallScreenTexture.WALL_ID, -1, face, 0, false, viewfinder);
            wallOverlay(pose, out, face, display);
        }
        pose.popPose();
    }

    private static void wallOverlay(PoseStack pose, SubmitNodeCollector out, Screen face, WallDisplay ui) {
        float pixel = pixelAspect(face);
        frameCorners(pose, out, .323f, .39f, 0xaaffffff);
        if (ui.countdown > 0) {
            roundedPanel(pose, out, SHELL, 0xb416222a, 0, .05f, .147f * pixel, .147f, .147f, pixel, .004f);
            wallText(pose, out, face, Integer.toString(ui.countdown), 0, .05f, .024f, .20f, 0xffffffff);
        }
        if (!ui.notice.isEmpty()) {
            roundedPanel(pose, out, SHELL, 0xcc141e25, 0, .408f, .31f, .067f, .032f, pixel, .004f);
            wallText(pose, out, face, ui.notice, 0, .408f, .012f, .53f, ui.recording ? 0xffff9293 : 0xffffffff);
        }
        if (!ui.controls) return;
        for (var button : WallControl.values()) {
            boolean focused = ui.focus == button;
            boolean shutter = button == WallControl.SHUTTER;
            int fill = focused ? 0xff3d636d : 0xe019252e;
            int ink = (button == WallControl.LIGHT && ui.light || button == WallControl.TIMER && ui.timer > 0)
                    ? 0xff91f6df : 0xfff3f6f7;
            if (shutter && ui.video) fill = focused ? 0xffcf3c50 : 0xffa52a3c;
            if (shutter && !ui.video) {
                fill = focused ? 0xffb3f4e7 : 0xfff3f6f5;
                ink = 0xff16272e;
            }
            String label = switch (button) {
                case MODE -> ui.video ? "Видео" : "Фото";
                case TIMER -> ui.timer + " с";
                case LIGHT -> "Свет";
                case REMOVE -> "×";
                case SHUTTER -> ui.countdown > 0 ? "Отмена" : ui.recording ? "■ Стоп" : ui.video ? "● Запись" : "Снять";
            };
            roundedPanel(pose, out, SHELL, fill, button.x, button.y, button.halfWidth, button.halfHeight,
                    .048f, pixel, .005f);
            boolean keyCap = shutter && !ui.shutterKey.isEmpty();
            wallText(pose, out, face, label, button.x - (keyCap ? .052f : 0), button.y,
                    shutter || button == WallControl.REMOVE ? .019f : .014f, button.halfWidth * (keyCap ? 1.34f : 1.75f), ink);
            if (keyCap) {
                roundedPanel(pose, out, SHELL, ui.video ? 0x44ffffff : 0x2615252e,
                        .271f, button.y, .064f, .085f, .022f, pixel, .007f);
                wallText(pose, out, face, ui.shutterKey, .271f, button.y, .012f, .1f, ink);
            }
        }
    }

    private static void frameCorners(PoseStack pose, SubmitNodeCollector out, float x, float y, int color) {
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(SHELL), (p, c) -> {
            for (int side : new int[]{-1, 1}) for (int end : new int[]{-1, 1}) {
                float xx = side * x, yy = end * y;
                float dx = -side * .069f, dy = -end * .105f;
                panel(c, p, 0xf000f0, color, Math.min(xx, xx + dx), yy - .004f,
                        Math.max(xx, xx + dx), yy + .004f, FRONT + .0035f, .5f, .5f, .5f, .5f);
                panel(c, p, 0xf000f0, color, xx - .004f, Math.min(yy, yy + dy),
                        xx + .004f, Math.max(yy, yy + dy), FRONT + .0035f, .5f, .5f, .5f, .5f);
            }
        });
    }

    private static void roundedPanel(PoseStack pose, SubmitNodeCollector out, Identifier texture, int color,
                                     float x, float y, float halfWidth, float halfHeight, float radius,
                                     float pixel, float lift) {
        float r = Math.min(radius, Math.min(halfHeight, halfWidth / pixel));
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(texture), (p, c) -> {
            float z = FRONT + lift;
            if (halfHeight > r) panel(c, p, 0xf000f0, color, x - halfWidth, y - halfHeight + r,
                    x + halfWidth, y + halfHeight - r, z, .5f, .5f, .5f, .5f);
            for (int i = 0; i < 10; i++) {
                float low = r * i / 10, high = r * (i + 1) / 10;
                float part = (i + .5f) / 10;
                float width = halfWidth - r * pixel * (1 - (float) Math.sqrt(1 - part * part));
                panel(c, p, 0xf000f0, color, x - width, y + halfHeight - r + low, x + width,
                        y + halfHeight - r + high, z, .5f, .5f, .5f, .5f);
                panel(c, p, 0xf000f0, color, x - width, y - halfHeight + r - high, x + width,
                        y - halfHeight + r - low, z, .5f, .5f, .5f, .5f);
            }
        });
    }

    private static float pixelAspect(Screen screen) {
        return (SCREEN_RIGHT - SCREEN_LEFT) / ((SCREEN_TOP - SCREEN_BOTTOM) * screen.aspect());
    }

    private static void wallText(PoseStack pose, SubmitNodeCollector out, Screen face, String text,
                                 float x, float y, float scale, float maxWidth, int color) {
        var font = Minecraft.getInstance().font;
        var label = Component.literal(text).withStyle(style -> style.withFont(PHONE_FONT));
        int width = Math.max(1, font.width(label));
        float pixel = pixelAspect(face);
        scale = Math.min(scale, maxWidth / (width * pixel));
        pose.pushPose();
        pose.translate(x, y + scale * 4, FRONT + .008f);
        pose.scale(scale * pixel, -scale, scale);
        out.submitText(pose, -width / 2f, 0, label.getVisualOrderText(), false, Font.DisplayMode.NORMAL,
                0xf000f0, color, 0, 0);
        pose.popPose();
    }

    public static float wallGlassDepth(PhoneHandset handset, boolean unfolded) {
        var face = screen(handset.model(), unfolded);
        return ((8 - face.depth) * MODEL_SCALE / 16 + .008f) * WALL_SCALE;
    }

    public static boolean wallGlass(PhoneHandset handset, boolean unfolded, double x, double y) {
        var face = screen(handset.model(), unfolded);
        double left = (8 - face.right) * MODEL_SCALE * WALL_SCALE / 16;
        double right = (8 - face.left) * MODEL_SCALE * WALL_SCALE / 16;
        double bottom = (face.bottom - 8) * MODEL_SCALE * WALL_SCALE / 16;
        double top = (face.top - 8) * MODEL_SCALE * WALL_SCALE / 16;
        return x >= left && x <= right && y >= bottom && y <= top;
    }

    public static WallControl wallButton(PhoneHandset handset, boolean unfolded, double x, double y) {
        var face = screen(handset.model(), unfolded);
        double screenX = (x / WALL_SCALE * 16 / MODEL_SCALE - 8 + (face.left + face.right) / 2) *
                (SCREEN_RIGHT - SCREEN_LEFT) / (face.right - face.left);
        double screenY = (y / WALL_SCALE * 16 / MODEL_SCALE + 8 - face.bottom) *
                (SCREEN_TOP - SCREEN_BOTTOM) / (face.top - face.bottom) + SCREEN_BOTTOM;
        for (var button : WallControl.values()) {
            if (Math.abs(screenX - button.x) <= button.halfWidth
                    && Math.abs(screenY - button.y) <= button.halfHeight) return button;
        }
        return null;
    }

    public static void positionArm(PoseStack pose, HumanoidArm arm, PhoneHandset handset, boolean unfolded,
                                   float scale, float grip, float wrist) {
        var face = screen(handset.model(), unfolded);
        float side = arm == HumanoidArm.LEFT ? 1 : -1;
        float edge = (8 - (arm == HumanoidArm.LEFT ? face.right : face.left)) * MODEL_SCALE / 16;
        float bottom = (face.bottom - 8) * MODEL_SCALE / 16 + .07f;
        positionArm(pose, side, scale, grip, wrist, edge, bottom);
    }

    private static void positionArm(PoseStack pose, float side, float scale, float grip, float wrist,
                                    float edge, float bottom) {
        pose.translate(Mth.lerp(grip, edge + side * .025f, -side * .26f), Mth.lerp(grip, bottom, -.29f), -.24f);
        if (wrist != 0) pose.rotate(Axis.XP.rotationDegrees(wrist));
        pose.scale(1 / scale, 1 / scale, 1 / scale);
        pose.rotate(new Quaternionf().rotationTo(0, 1, 0, side * .24f, .43f, -.35f));
        pose.scale(.46f, .46f, .46f);
        pose.translate(-side * 6 / 16f, -12 / 16f, 0);
    }

    public static void submitGripFingers(PoseStack pose, SubmitNodeCollector out, int light, Identifier skin,
                                         HumanoidArm arm, PhoneHandset handset, boolean unfolded, float grip) {
        float glass = (8 - screen(handset.model(), unfolded).depth) * MODEL_SCALE / 16;
        float rear = PhoneModelDimensions.of(handset.model(), unfolded).rear();
        submitGripFingers(pose, out, light, skin, arm, grip, glass, (8 - rear) * MODEL_SCALE / 16);
    }

    private static void submitGripFingers(PoseStack pose, SubmitNodeCollector out, int light, Identifier skin,
                                          HumanoidArm arm, float grip, float front, float back) {
        if (grip <= 0) return;
        float side = arm == HumanoidArm.LEFT ? 1 : -1;
        float loosen = (1 - grip) * .16f;
        var type = RenderTypes.entityCutout(skin);
        var cube = arm == HumanoidArm.LEFT ? LEFT_FINGER : RIGHT_FINGER;
        // The finger tips hold either side of the screen's spin axis.
        var knuckle = new Vector3f(-side * .20f, -.14f, front + .084f);
        finger(pose, out, type, cube, light, new Vector3f(-side * .34f, -.37f, -.10f), knuckle, .115f * grip);
        finger(pose, out, type, cube, light, knuckle, new Vector3f(0, -.016f, front + .038f + loosen), .092f * grip);
        var index = new Vector3f(-side * .12f, -.15f, back - .045f);
        finger(pose, out, type, cube, light, new Vector3f(-side * .27f, -.33f, -.24f), index, .108f * grip);
        finger(pose, out, type, cube, light, index, new Vector3f(0, -.015f, back - loosen), .085f * grip);
    }

    private static ModelPart.Cube fingerCube(int u, int v) {
        return new ModelPart.Cube(u, v, -.5f, 0, -.5f, 1, 1, 1, 0, 0, 0, false, 64, 64,
                EnumSet.allOf(Direction.class));
    }

    private static void finger(PoseStack pose, SubmitNodeCollector out, RenderType type,
                               ModelPart.Cube cube, int light, Vector3f start, Vector3f end, float width) {
        var direction = end.sub(start, new Vector3f());
        float length = direction.length();
        pose.pushPose();
        pose.translate(start.x, start.y, start.z);
        pose.rotate(new Quaternionf().rotationTo(0, 1, 0, direction.x / length, direction.y / length, direction.z / length));
        pose.scale(width * 16, (length + width * .24f) * 16, width * 16);
        out.submitCustomGeometry(pose, type, (p, consumer) -> cube.compile(p, consumer, light, OverlayTexture.NO_OVERLAY, -1));
        pose.popPose();
    }

    private static void caption(PoseStack pose, SubmitNodeCollector out, String text, float y, float scale) {
        caption(pose, out, text, y, scale, .72f);
    }

    private static void caption(PoseStack pose, SubmitNodeCollector out, String text, float y, float scale, float maxWidth) {
        Component label = Component.literal(text).withStyle(style -> style.withFont(PHONE_FONT));
        caption(pose, out, label, y, scale, maxWidth, false);
    }

    private static void caption(PoseStack pose, SubmitNodeCollector out, Component label, float y,
                                float scale, float maxWidth, boolean shadow) {
        if (label.getString().isEmpty()) return;
        var font = Minecraft.getInstance().font;
        int width = Math.max(1, font.width(label));
        scale = Math.min(scale, maxWidth / width);
        pose.pushPose();
        pose.translate(0, y, FRONT + .007f);
        pose.scale(scale, -scale, scale);
        out.submitText(pose, -width / 2f, 0, label.getVisualOrderText(),
                shadow, Font.DisplayMode.NORMAL, 0xf000f0, 0xffffffff, 0, 0);
        pose.popPose();
    }

    private static void panel(com.mojang.blaze3d.vertex.VertexConsumer c, PoseStack.Pose p, int light, int color,
                              float left, float bottom, float right, float top, float z,
                              float u0, float u1, float bottomV, float topV) {
        vertex(c, p, light, color, 0, 0, 1, left, bottom, z, u0, bottomV);
        vertex(c, p, light, color, 0, 0, 1, right, bottom, z, u1, bottomV);
        vertex(c, p, light, color, 0, 0, 1, right, top, z, u1, topV);
        vertex(c, p, light, color, 0, 0, 1, left, top, z, u0, topV);
    }

    private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer c, PoseStack.Pose p, int light, int color,
                               int nx, int ny, int nz, float x, float y, float z, float u, float v) {
        c.addVertex(p, x, y, z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
    }
}
