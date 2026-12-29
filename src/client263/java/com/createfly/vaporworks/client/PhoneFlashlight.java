package com.createfly.vaporworks.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Projects the handset's light onto visible block faces using the client's world geometry. */
final class PhoneFlashlight {
    private static final Identifier WHITE =
            Identifier.fromNamespaceAndPath("vaporworks", "textures/misc/boombox_white.png");
    private static final double REACH = 12, SPREAD = .27;
    private static final int GRID = 4;
    private static final Map<UUID, Projection> CACHE = new HashMap<>();
    private static ClientLevel cachedLevel;

    record Source(UUID owner, PhoneWallMount.Mount mount) {}
    private record Beam(UUID owner, Vec3 origin, Vec3 forward, Player holder) {}
    private record Surface(AABB bounds, Direction side) {}
    private record Spot(Surface face, double opacity) {}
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
                    || projection.beam.forward.dot(beam.forward) < .99
                    || projection.beam.origin.distanceToSqr(beam.origin) > .09) {
                projection = project(client.level, beam, now);
                CACHE.put(beam.owner, projection);
            }
            if (projection.spots.isEmpty()) continue;
            var visible = projection;
            pose.pushPose();
            pose.translate(-eye.x, -eye.y, -eye.z);
            out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE), (part, vertices) -> {
                for (var spot : visible.spots) draw(part, vertices, visible.beam, spot);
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
        Vec3 right = beam.forward.cross(new Vec3(0, 1, 0)).normalize();
        if (right.lengthSqr() < .5) right = new Vec3(1, 0, 0);
        Vec3 up = right.cross(beam.forward).normalize();
        var collision = beam.holder == null ? CollisionContext.empty() : CollisionContext.of(beam.holder);
        var faces = new LinkedHashMap<Surface, Double>();
        for (int y = -GRID; y <= GRID; y++) {
            for (int x = -GRID; x <= GRID; x++) {
                if (x * x + y * y > GRID * GRID + 1) continue;
                Vec3 end = beam.origin.add(beam.forward.scale(REACH))
                        .add(right.scale(x * REACH * SPREAD / GRID)).add(up.scale(y * REACH * SPREAD / GRID));
                var hit = level.clip(new ClipContext(beam.origin, end, ClipContext.Block.OUTLINE,
                        ClipContext.Fluid.NONE, collision));
                if (hit.getType() != HitResult.Type.BLOCK) continue;
                var pos = hit.getBlockPos();
                var point = hit.getLocation();
                var side = hit.getDirection();
                double ambient = level.getMaxLocalRawBrightness(pos.relative(side)) / 15.0;
                for (var box : level.getBlockState(pos).getShape(level, pos).toAabbs()) {
                    var bounds = box.move(pos);
                    if (bounds.inflate(.002).contains(point)
                            && Math.abs(plane(bounds, side) - coordinate(point, side)) < .002) {
                        faces.putIfAbsent(new Surface(bounds, side), .68 - .36 * ambient);
                    }
                }
            }
        }
        return new Projection(beam, now + 65_000_000L, faces.entrySet().stream()
                .map(entry -> new Spot(entry.getKey(), entry.getValue())).toList());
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
        double depth = plane(box, face.side) + face.side.getAxisDirection().getStep() * .004;
        return switch (face.side.getAxis()) {
            case X -> new Vec3(depth, y, z);
            case Y -> new Vec3(x, depth, z);
            case Z -> new Vec3(x, y, depth);
        };
    }

    private static void draw(PoseStack.Pose pose, VertexConsumer out, Beam beam, Spot spot) {
        int detail = 4;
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
        double radius = Math.max(.18, SPREAD * depth);
        double falloff = Math.clamp(1 - (delta.lengthSqr() - depth * depth) / (radius * radius), 0, 1);
        double range = depth <= 0 ? 0 : Math.clamp((REACH - depth) / 4, 0, 1);
        int alpha = (int) (255 * spot.opacity * falloff * falloff * range);
        var side = spot.face.side;
        out.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
                .setColor(alpha << 24 | 0x00fff0cf).setUv(.5f, .5f)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xf000f0)
                .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
    }

    private PhoneFlashlight() {}
}
