package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.CallHandsetVisual;
import com.createfly.vaporworks.clientonly.ClientMod;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Projects the handset's light onto visible block faces using the client's world geometry. */
final class PhoneFlashlight {
    private static final Identifier WHITE =
            Identifier.fromNamespaceAndPath("vaporworks", "textures/misc/boombox_white.png");
    private static final double REACH = 14, SPREAD = .73;
    private static final double NEAR_RADIUS = .55;
    private static final double GLYPH_REACH = 3.2;
    private static final double GLYPH_RENDER_DISTANCE = 24;
    private static final Identifier GLYPH_MODEL = Identifier.fromNamespaceAndPath("vaporworks", PhoneHandset.NOTHING);
    private static final double CANDIDATE_SPREAD = SPREAD + .05;
    private static final int FULLY_VISIBLE = 31;
    private static final Direction[] SIDES = Direction.values();
    private static final Map<UUID, Projection> CACHE = new HashMap<>();
    private static final Map<UUID, Projection> GLYPH_CACHE = new HashMap<>();
    private static ClientLevel cachedLevel;

    record Source(UUID owner, PhoneWallMount.Mount mount, boolean flashlight) {}
    private record Beam(UUID owner, Vec3 origin, Vec3 forward, Player holder) {
        // A Glyph array lights the area around the handset instead of projecting a focused cone.
        boolean glyph() { return forward == null; }
    }
    private record Surface(AABB bounds, Direction side) {}
    private record Spot(Surface face, int visibility, double opacity) {}
    private record Projection(Beam beam, long refreshAt, List<Spot> spots) {}

    static void submit(Minecraft client, PoseStack pose, SubmitNodeCollector out, Vec3 eye,
                       PhoneWallMount.Mount mount, boolean enabled, List<Source> remote) {
        if (cachedLevel != client.level) {
            CACHE.clear();
            GLYPH_CACHE.clear();
            cachedLevel = client.level;
        }
        var beams = new ArrayList<Beam>();
        if (enabled) addBeam(client, beams, new Source(client.player.getUUID(), mount, true), eye);
        for (var source : remote) if (source.flashlight) addBeam(client, beams, source, eye);
        long now = System.nanoTime();
        submitBeams(client.level, pose, out, eye, beams, CACHE, now);
        submitBeams(client.level, pose, out, eye, glyphs(client, mount, remote, eye), GLYPH_CACHE, now);
    }

    private static void submitBeams(ClientLevel level, PoseStack pose, SubmitNodeCollector out, Vec3 eye,
                                    List<Beam> beams, Map<UUID, Projection> cache, long now) {
        beams.sort(Comparator.comparingDouble(beam -> beam.origin.distanceToSqr(eye)));
        cache.values().removeIf(projected -> projected.refreshAt + 1_000_000_000L < now);
        for (var beam : beams.subList(0, Math.min(4, beams.size()))) {
            var projection = cache.get(beam.owner);
            if (projection == null || now >= projection.refreshAt
                    || !beam.glyph() && projection.beam.forward.dot(beam.forward) < .999
                    || projection.beam.origin.distanceToSqr(beam.origin) > .023) {
                projection = project(level, beam, now);
                cache.put(beam.owner, projection);
            }
            if (projection.spots.isEmpty()) continue;
            var visible = projection;
            out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE), (part, vertices) -> {
                for (var spot : visible.spots) draw(part, vertices, eye, beam, spot);
            });
        }
    }

    private static List<Beam> glyphs(Minecraft client, PhoneWallMount.Mount mount, List<Source> remote, Vec3 eye) {
        var beams = new ArrayList<Beam>();
        addMountedGlyph(client.level, beams, client.player.getUUID(), mount, eye);
        for (var source : remote) addMountedGlyph(client.level, beams, source.owner, source.mount, eye);

        double limit = GLYPH_RENDER_DISTANCE * GLYPH_RENDER_DISTANCE;
        float delta = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (var player : client.level.players()) {
            if (!player.isAlive() || player.isSpectator() || player.distanceToSqr(eye) > limit) continue;
            var mounted = PhoneWallMount.mountedHandset(player.getUUID());
            if (mounted != null && PhoneHandset.NOTHING.equals(mounted.model())) continue;
            boolean raised = PhoneCallView.holdingHandset(player);
            if (!(isNothing(player.getMainHandItem()) || isNothing(player.getOffhandItem())
                    || raised && PhoneHandset.NOTHING.equals(PhoneCallView.handset(player).model()))) continue;
            Vec3 origin = player.getEyePosition(delta).add(0, raised ? -.24 : -.57, 0)
                    .add(player.getViewVector(delta).scale(.35));
            beams.add(new Beam(player.getUUID(), origin, null, player));
        }
        var bounds = new AABB(eye, eye).inflate(GLYPH_RENDER_DISTANCE);
        for (var item : client.level.getEntitiesOfClass(ItemEntity.class, bounds,
                item -> item.isAlive() && item.distanceToSqr(eye) <= limit && isNothing(item.getItem()))) {
            // Match the vanilla item bob, with the emitter lifted clear of the supporting face.
            double bob = Math.sin((item.getAge() + delta) / 10 + item.bobOffs) * .1 + .25;
            beams.add(new Beam(item.getUUID(), item.getPosition(delta).add(0, bob, 0), null, null));
        }
        return beams;
    }

    private static void addMountedGlyph(ClientLevel level, List<Beam> beams, UUID owner,
                                        PhoneWallMount.Mount mount, Vec3 eye) {
        if (mount == null || !PhoneHandset.NOTHING.equals(mount.phone().model())
                || mount.position().distanceToSqr(eye) > GLYPH_RENDER_DISTANCE * GLYPH_RENDER_DISTANCE
                || !level.isLoaded(mount.block()) || !PhoneWallMount.supported(level, mount)) return;
        beams.add(new Beam(owner, mount.position().add(mount.normal().scale(.09)), null, null));
    }

    private static boolean isNothing(ItemStack stack) {
        if (GLYPH_MODEL.equals(stack.get(DataComponents.ITEM_MODEL))) return true;
        var device = ClientMod.device(stack);
        return device != null && PhoneHandset.NOTHING.equals(device.model().id());
    }

    private static void addBeam(Minecraft client, List<Beam> beams, Source source, Vec3 eye) {
        var mount = source.mount;
        var player = client.level.getPlayerByUUID(source.owner);
        if (mount != null) {
            if (client.level.isLoaded(mount.block()) && PhoneWallMount.supported(client.level, mount)
                    && mount.position().distanceToSqr(eye) <= 1444) {
                beams.add(new Beam(source.owner, mount.position().add(mount.normal().scale(.12)), mount.normal(), player));
            }
            return;
        }
        if (player == null || !player.isAlive() || player.isSpectator() || player.distanceToSqr(eye) > 1444) return;
        var hand = holdingHand(player);
        if (hand == null) return;
        float delta = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 forward = player.getViewVector(delta);
        Vec3 right = Vec3.directionFromRotation(0, player.getViewYRot(delta) + 90);
        Vec3 up = right.cross(forward).normalize();
        var handset = PhoneWallMount.torchHandset(player, hand);
        var dimensions = PhoneModelDimensions.of(handset.model(), CallHandsetVisual.unfoldedFor(player, handset));
        var led = dimensions.emitter();
        double unit = CallHandsetVisual.AVATAR_HANDSET_SCALE * dimensions.handFit() * CallHandsetVisual.MESH_UNIT;
        double side = hand.asArm(player.getMainArm()) == HumanoidArm.RIGHT ? 1 : -1;
        var eyes = player.getEyePosition(delta);
        var origin = eyes.add(right.scale(side * .30 + (led.x() - 8) * unit * (led.front() ? -1 : 1)))
                .add(up.scale(-.19 + (led.y() - 8) * unit))
                .add(forward.scale(.58 + Math.abs(led.z() - 8) * unit));
        var hit = client.level.clip(new ClipContext(eyes, origin, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.MISS) origin = hit.getLocation().add(hit.getDirection().getUnitVec3().scale(.018));
        if (player == client.player && PhoneWorldPhoto.selfieActive()) forward = forward.scale(-1);
        beams.add(new Beam(source.owner, origin, forward, player));
    }

    static boolean holdingPhone(Player player) {
        return holdingHand(player) != null;
    }

    static InteractionHand holdingHand(Player player) {
        if (player == null) return null;
        if (PhoneCallView.holdingHandset(player)) return PhoneCallView.handsetHand(player);
        if (PhoneHandMode.smartphone(player.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (PhoneHandMode.smartphone(player.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    private static Projection project(ClientLevel level, Beam beam, long now) {
        var bounds = beam.glyph() ? new AABB(beam.origin, beam.origin).inflate(GLYPH_REACH + 1.05) : coneBounds(beam);
        var collision = beam.holder == null ? CollisionContext.empty() : CollisionContext.of(beam.holder);
        double ambient = level.getMaxLocalRawBrightness(BlockPos.containing(beam.origin)) / 15.0;
        double opacity = beam.glyph() ? .64 * (1 - .93 * ambient) : .45 * (1 - .78 * ambient);
        var spots = new ArrayList<Spot>();
        // Test the entire lit area so steps and sloped surfaces still catch the light.
        for (var pos : BlockPos.betweenClosed(bounds)) {
            if (!nearBeam(beam, Vec3.atCenterOf(pos), 1.05) || !level.isLoaded(pos)) continue;
            var state = level.getBlockState(pos);
            if (state.isAir()) continue;
            for (var local : state.getShape(level, pos).toAabbs()) {
                var box = local.move(pos);
                for (var side : SIDES) {
                    if ((coordinate(beam.origin, side) - plane(box, side)) * side.getAxisDirection().getStep() <= 0) continue;
                    var face = new Surface(box, side);
                    double edge = side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0;
                    if (plane(local, side) == edge) {
                        var neighbor = pos.relative(side);
                        if (level.getBlockState(neighbor).isCollisionShapeFullBlock(level, neighbor)) continue;
                    }
                    int visible = visibility(level, beam.origin, collision, face);
                    if (visible != 0) spots.add(new Spot(face, visible, opacity));
                }
            }
        }
        return new Projection(beam, now + 83_000_000L, spots);
    }

    private static AABB coneBounds(Beam beam) {
        Vec3 end = beam.origin.add(beam.forward.scale(REACH + .5));
        double rim = (REACH + .5) * CANDIDATE_SPREAD;
        double dx = rim * Math.sqrt(Math.max(0, 1 - beam.forward.x * beam.forward.x));
        double dy = rim * Math.sqrt(Math.max(0, 1 - beam.forward.y * beam.forward.y));
        double dz = rim * Math.sqrt(Math.max(0, 1 - beam.forward.z * beam.forward.z));
        return new AABB(Math.min(beam.origin.x, end.x - dx), Math.min(beam.origin.y, end.y - dy),
                Math.min(beam.origin.z, end.z - dz), Math.max(beam.origin.x, end.x + dx),
                Math.max(beam.origin.y, end.y + dy), Math.max(beam.origin.z, end.z + dz)).inflate(1.05);
    }

    private static boolean nearBeam(Beam beam, Vec3 point, double padding) {
        var delta = point.subtract(beam.origin);
        if (beam.glyph()) return delta.lengthSqr() <= (GLYPH_REACH + padding) * (GLYPH_REACH + padding);
        double depth = delta.dot(beam.forward);
        double radius = Math.hypot(NEAR_RADIUS, CANDIDATE_SPREAD * depth) + padding;
        return depth >= -padding && depth <= REACH + padding && delta.lengthSqr() - depth * depth <= radius * radius;
    }

    private static int visibility(ClientLevel level, Vec3 origin, CollisionContext collision, Surface face) {
        int mask = clearPath(level, origin, collision, face, .5, .5) ? 16 : 0;
        for (int cell = 0; cell < 4; cell++) {
            double u = (cell & 1) == 0 ? .006 : .994;
            double v = (cell & 2) == 0 ? .006 : .994;
            if (clearPath(level, origin, collision, face, u, v)) mask |= 1 << cell;
        }
        return mask;
    }

    private static boolean clearPath(ClientLevel level, Vec3 origin, CollisionContext collision, Surface face, double u, double v) {
        return level.clip(new ClipContext(origin, corner(face, u, v), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, collision)).getType() == HitResult.Type.MISS;
    }

    private static double plane(AABB bounds, Direction side) {
        return switch (side) {
            case DOWN -> bounds.minY;
            case UP -> bounds.maxY;
            case NORTH -> bounds.minZ;
            case SOUTH -> bounds.maxZ;
            case WEST -> bounds.minX;
            case EAST -> bounds.maxX;
        };
    }

    private static double coordinate(Vec3 point, Direction side) {
        return switch (side.getAxis()) {
            case X -> point.x;
            case Y -> point.y;
            case Z -> point.z;
        };
    }

    private static Vec3 corner(Surface face, double u, double v) {
        var box = face.bounds;
        double x = box.minX + u * (box.maxX - box.minX);
        double y = box.minY + v * (box.maxY - box.minY);
        double z = box.minZ + (face.side.getAxis() == Direction.Axis.X ? u : v) * (box.maxZ - box.minZ);
        double depth = plane(box, face.side) + face.side.getAxisDirection().getStep() * .002;
        return switch (face.side.getAxis()) {
            case X -> new Vec3(depth, y, z);
            case Y -> new Vec3(x, depth, z);
            case Z -> new Vec3(x, y, depth);
        };
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, Beam beam, Spot spot) {
        double distance = spot.face.bounds.getCenter().distanceToSqr(beam.origin);
        int detail = !beam.glyph() && distance < 9 ? 10 : distance < 36 ? 4 : 2;
        boolean reverse = switch (spot.face.side) {
            case EAST, UP, NORTH -> true;
            default -> false;
        };
        for (int y = 0; y < detail; y++) for (int x = 0; x < detail; x++) {
            double u = (double) x / detail, v = (double) y / detail;
            double u1 = (double) (x + 1) / detail, v1 = (double) (y + 1) / detail;
            vertex(pose, out, eye, beam, spot, u, v);
            vertex(pose, out, eye, beam, spot, reverse ? u : u1, reverse ? v1 : v);
            vertex(pose, out, eye, beam, spot, u1, v1);
            vertex(pose, out, eye, beam, spot, reverse ? u1 : u, reverse ? v : v1);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Vec3 eye, Beam beam, Spot spot, double u, double v) {
        Vec3 point = corner(spot.face, u, v);
        Vec3 delta = point.subtract(beam.origin);
        double distance = delta.length();
        var side = spot.face.side;
        double facing = -(delta.x * side.getStepX() + delta.y * side.getStepY() + delta.z * side.getStepZ()) / Math.max(.01, distance);
        double diffuse = Math.sqrt(Math.clamp(facing, 0, 1));
        double power = beam.glyph() ? glyphPower(distance, diffuse) : flashlightPower(delta, beam.forward, diffuse);
        double visibility = spot.visibility == FULLY_VISIBLE ? 1 : blendVisibility(spot.visibility, u, v);
        int alpha = (int) (255 * spot.opacity * power * visibility);
        // Keep the small gap above the surface even at distant server coordinates.
        out.addVertex(pose, (float) (point.x - eye.x), (float) (point.y - eye.y), (float) (point.z - eye.z))
                .setColor(alpha << 24 | (beam.glyph() ? 0x00eaf7ff : 0x00fff4dd)).setUv(.5f, .5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0)
                .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
    }

    private static double glyphPower(double distance, double diffuse) {
        double range = Math.clamp(1 - distance / GLYPH_REACH, 0, 1);
        return range * range * (.19 + .81 * diffuse);
    }

    private static double flashlightPower(Vec3 delta, Vec3 forward, double diffuse) {
        double depth = delta.dot(forward);
        if (depth <= 0 || depth >= REACH) return 0;
        double radius = Math.hypot(NEAR_RADIUS, SPREAD * depth);
        double radial = Math.clamp(1 - (delta.lengthSqr() - depth * depth) / (radius * radius), 0, 1);
        double edge = Math.clamp((REACH - depth) / 4, 0, 1);
        double range = (1 - .60 * depth / REACH) * edge * edge * (3 - 2 * edge);
        return radial * radial * (3 - 2 * radial) * range * (.60 + .40 * diffuse);
    }

    private static double blendVisibility(int bits, double u, double v) {
        double a = bits & 1, b = bits >> 1 & 1, c = bits >> 2 & 1, d = bits >> 3 & 1;
        double lower = a + (b - a) * u, upper = c + (d - c) * u;
        double middle = (bits >> 4) - (a + b + c + d) * .25;
        double centerWeight = (1 - Math.abs(2 * u - 1)) * (1 - Math.abs(2 * v - 1));
        return Math.clamp(lower + (upper - lower) * v + middle * centerWeight, 0, 1);
    }

    private PhoneFlashlight() {}
}
