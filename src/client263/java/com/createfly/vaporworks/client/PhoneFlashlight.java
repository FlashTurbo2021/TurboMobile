package com.createfly.vaporworks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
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
    private static final double REACH = 16, SPREAD = .39;
    private static final double CANDIDATE_SPREAD = .44;
    private static final int FULLY_VISIBLE = 31;
    private static final Direction[] SIDES = Direction.values();
    private static final Map<UUID, Projection> CACHE = new HashMap<>();
    private static ClientLevel cachedLevel;

    record Source(UUID owner, PhoneWallMount.Mount mount) {}
    private record Beam(UUID owner, Vec3 origin, Vec3 forward, Player holder) {}
    private record Surface(AABB bounds, Direction side) {}
    private record Spot(Surface face, int visibility, double opacity) {}
    private record Projection(Beam beam, long refreshAt, List<Spot> spots) {}

    static void submit(Minecraft client, PoseStack pose, SubmitNodeCollector out, Vec3 eye,
                       PhoneWallMount.Mount mount, boolean enabled, List<Source> remote) {
        if (cachedLevel != client.level) {
            CACHE.clear();
            cachedLevel = client.level;
        }
        var beams = new ArrayList<Beam>();
        if (enabled) addBeam(client, beams, new Source(client.player.getUUID(), mount), eye);
        for (var source : remote) addBeam(client, beams, source, eye);
        beams.sort(Comparator.comparingDouble(beam -> beam.origin.distanceToSqr(eye)));
        long now = System.nanoTime();
        CACHE.values().removeIf(projected -> projected.refreshAt + 1_000_000_000L < now);
        for (var beam : beams.subList(0, Math.min(4, beams.size()))) {
            var projection = CACHE.get(beam.owner);
            if (projection == null || now >= projection.refreshAt
                    || projection.beam.forward.dot(beam.forward) < .999
                    || projection.beam.origin.distanceToSqr(beam.origin) > .023) {
                projection = project(client.level, beam, now);
                CACHE.put(beam.owner, projection);
            }
            if (projection.spots.isEmpty()) continue;
            var visible = projection;
            pose.pushPose();
            pose.translate(-eye.x, -eye.y, -eye.z);
            out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE), (part, vertices) -> {
                for (var spot : visible.spots) draw(part, vertices, beam, spot);
            });
            pose.popPose();
        }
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
        if (player == null || !player.isAlive() || player.isSpectator() || player.distanceToSqr(eye) > 1444
                || !holdingPhone(player)) return;
        float delta = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 forward = player.getViewVector(delta);
        if (player == client.player && PhoneWorldPhoto.selfieActive()) forward = forward.scale(-1);
        var origin = player.getEyePosition(delta).add(0, -.18, 0).add(forward.scale(.22));
        beams.add(new Beam(source.owner, origin, forward, player));
    }

    static boolean holdingPhone(Player player) {
        return PhoneCallView.holdingHandset(player) || PhoneHandMode.smartphone(player.getMainHandItem())
                || PhoneHandMode.smartphone(player.getOffhandItem());
    }

    private static Projection project(ClientLevel level, Beam beam, long now) {
        Vec3 end = beam.origin.add(beam.forward.scale(REACH + .5));
        double rim = (REACH + .5) * CANDIDATE_SPREAD;
        double dx = rim * Math.sqrt(Math.max(0, 1 - beam.forward.x * beam.forward.x));
        double dy = rim * Math.sqrt(Math.max(0, 1 - beam.forward.y * beam.forward.y));
        double dz = rim * Math.sqrt(Math.max(0, 1 - beam.forward.z * beam.forward.z));
        var bounds = new AABB(Math.min(beam.origin.x, end.x - dx), Math.min(beam.origin.y, end.y - dy),
                Math.min(beam.origin.z, end.z - dz), Math.max(beam.origin.x, end.x + dx),
                Math.max(beam.origin.y, end.y + dy), Math.max(beam.origin.z, end.z + dz)).inflate(1.05);
        var collision = beam.holder == null ? CollisionContext.empty() : CollisionContext.of(beam.holder);
        double ambient = level.getMaxLocalRawBrightness(BlockPos.containing(beam.origin)) / 15.0;
        double opacity = .88 - .42 * ambient;
        var spots = new ArrayList<Spot>();
        // Visit every candidate face, including those between rays on a slope or shallow floor.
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

    private static boolean nearBeam(Beam beam, Vec3 point, double padding) {
        var delta = point.subtract(beam.origin);
        double depth = delta.dot(beam.forward);
        double radius = Math.max(.28, CANDIDATE_SPREAD * depth) + padding;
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

    private static void draw(PoseStack.Pose pose, VertexConsumer out, Beam beam, Spot spot) {
        double distance = spot.face.bounds.getCenter().distanceToSqr(beam.origin);
        int detail = distance < 16 ? 4 : distance < 64 ? 3 : 2;
        boolean reverse = switch (spot.face.side) {
            case EAST, UP, NORTH -> true;
            default -> false;
        };
        for (int y = 0; y < detail; y++) for (int x = 0; x < detail; x++) {
            double u = (double) x / detail, v = (double) y / detail;
            double u1 = (double) (x + 1) / detail, v1 = (double) (y + 1) / detail;
            vertex(pose, out, beam, spot, u, v);
            vertex(pose, out, beam, spot, reverse ? u : u1, reverse ? v1 : v);
            vertex(pose, out, beam, spot, u1, v1);
            vertex(pose, out, beam, spot, reverse ? u1 : u, reverse ? v : v1);
        }
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer out, Beam beam, Spot spot, double u, double v) {
        Vec3 point = corner(spot.face, u, v);
        Vec3 delta = point.subtract(beam.origin);
        double depth = delta.dot(beam.forward);
        double radius = Math.max(.28, SPREAD * depth);
        double falloff = Math.clamp(1 - (delta.lengthSqr() - depth * depth) / (radius * radius), 0, 1);
        double range = depth <= 0 ? 0 : Math.clamp((REACH - depth) / 5, 0, 1);
        double edge = falloff * falloff * (3 - 2 * falloff);
        var side = spot.face.side;
        double facing = -(delta.x * side.getStepX() + delta.y * side.getStepY() + delta.z * side.getStepZ()) / Math.max(.01, delta.length());
        double incidence = .44 + .56 * Math.sqrt(Math.clamp(facing, 0, 1));
        double visibility = spot.visibility == FULLY_VISIBLE ? 1 : blendVisibility(spot.visibility, u, v);
        int alpha = (int) (255 * spot.opacity * edge * range * incidence * visibility);
        out.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
                .setColor(alpha << 24 | 0x00fff4dd).setUv(.5f, .5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0)
                .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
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
