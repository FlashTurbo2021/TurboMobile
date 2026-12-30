package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.client.PhoneHandset;
import com.mojang.math.Transformation;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelDebugName;
import net.minecraft.client.resources.model.cuboid.CuboidFace;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.client.resources.model.cuboid.CuboidModelElement;
import net.minecraft.client.resources.model.cuboid.UnbakedCuboidGeometry;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.QuadCollection;
import net.minecraft.client.resources.model.sprite.TextureSlots;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Objects;

/** Rebuilds the strip-based handset shells as continuous, UV-mapped surfaces at model bake time. */
final class HandsetShellGeometry {
    private static final float JOIN = .0002f;
    private static final int CURVE_STEPS = 8;
    private static final List<Direction> HORIZONTAL = List.of(Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);

    static void register() {
        ModelLoadingPlugin.register(context -> context.modifyModelOnLoad().register((model, loading) -> {
            if (!loading.id().getNamespace().equals("vaporworks")
                    || !loading.id().getPath().matches("item/handset_" + PhoneHandset.MODEL_NUMBER_PATTERN + "(?:_(?:cased|open|case))?")
                    || !(model instanceof CuboidModel cuboid)
                    || !(cuboid.geometry() instanceof UnbakedCuboidGeometry original)) return model;
            return new CuboidModel((slots, baker, state, name) -> bake(original, slots, baker, state, name),
                    cuboid.guiLight(), cuboid.ambientOcclusion(), cuboid.transforms(), cuboid.textureSlots(), cuboid.parent());
        }));
    }

    private static QuadCollection bake(UnbakedCuboidGeometry original, TextureSlots slots, ModelBaker baker,
                                       ModelState state, ModelDebugName name) {
        if (!Transformation.IDENTITY.equals(state.transformation())) {
            return original.bake(slots, baker, state, name);
        }
        var remainder = new ArrayList<>(original.elements());
        var details = new ArrayList<CuboidModelElement>();
        var result = new QuadCollection.Builder();
        boolean authored = remainder.stream().anyMatch(HandsetShellGeometry::authoredOutline);
        while (!remainder.isEmpty()) {
            var group = rows(remainder);
            var first = group.getFirst();
            if (group.size() >= 3 || !authored && group.size() == 1 && roundCameraPlate(first)) {
                var middle = group.stream().max(Comparator.comparingDouble(e -> e.to().x() - e.from().x())).orElseThrow();
                var last = group.getLast();
                var textures = new EnumMap<>(middle.faces());
                if (group.size() > 1) {
                    textures.remove(Direction.DOWN);
                    textures.remove(Direction.UP);
                    if (first.faces().containsKey(Direction.DOWN)) textures.put(Direction.DOWN, first.faces().get(Direction.DOWN));
                    if (last.faces().containsKey(Direction.UP)) textures.put(Direction.UP, last.faces().get(Direction.UP));
                    for (var face : List.of(Direction.NORTH, Direction.SOUTH)) {
                        if (outlineTexture(textures.get(face))) textures.put(face, planarFace(group, face));
                    }
                }
                var merged = new CuboidModelElement(new Vector3f(middle.from().x(), first.from().y(), first.from().z()),
                        new Vector3f(middle.to().x(), last.to().y(), first.to().z()),
                        textures, null, middle.shadeDirectionOverride(), middle.lightEmission());
                var reference = UnbakedCuboidGeometry.bake(List.of(merged), slots, baker, state, name);
                var faces = new EnumMap<Direction, BakedQuad>(Direction.class);
                for (var face : reference.getAll()) faces.put(face.direction(), face);
                mesh(result, faces, profile(group, middle), merged);
            } else details.addAll(group);
        }
        return result.addAll(UnbakedCuboidGeometry.bake(details, slots, baker, state, name)).build();
    }

    private static List<CuboidModelElement> rows(List<CuboidModelElement> available) {
        var group = new ArrayList<CuboidModelElement>();
        group.add(available.removeFirst());
        var first = group.getFirst();
        if (first.rotation() != null || first.to().y() - first.from().y() < JOIN) return group;
        // The narrow slices share depth and face materials. Join only nested slices with a common edge.
        boolean found;
        do {
            found = false;
            for (int i = 0; i < available.size(); i++) {
                var other = available.get(i);
                if (!sameLayer(first, other)) continue;
                var bottom = group.getFirst();
                var top = group.getLast();
                if (near(other.to().y(), bottom.from().y()) && nested(other, bottom)) {
                    group.addFirst(available.remove(i));
                } else if (near(other.from().y(), top.to().y()) && nested(top, other)) {
                    group.add(available.remove(i));
                } else continue;
                found = true;
                break;
            }
        } while (found);
        return group;
    }

    private static boolean sameLayer(CuboidModelElement first, CuboidModelElement other) {
        return other.rotation() == null && near(first.from().z(), other.from().z()) && near(first.to().z(), other.to().z())
                && other.to().y() - other.from().y() >= JOIN
                && (authoredOutline(first) || first.faces().containsKey(Direction.NORTH) || first.faces().containsKey(Direction.SOUTH))
                && first.lightEmission() == other.lightEmission()
                && Objects.equals(first.shadeDirectionOverride(), other.shadeDirectionOverride())
                && HORIZONTAL.stream().allMatch(face -> sameMaterial(first.faces().get(face), other.faces().get(face)));
    }

    private static boolean authoredOutline(CuboidModelElement element) {
        return element.faces().values().stream().anyMatch(HandsetShellGeometry::outlineTexture);
    }

    private static boolean outlineTexture(CuboidFace face) {
        return face != null && face.texture().startsWith("#rounded_");
    }

    private static boolean sameMaterial(CuboidFace first, CuboidFace other) {
        return Objects.equals(first, other) || outlineTexture(first) && other != null
                && first.texture().equals(other.texture()) && first.tintIndex() == other.tintIndex()
                && first.cullForDirection() == other.cullForDirection() && first.rotation() == other.rotation();
    }

    private static CuboidFace planarFace(List<CuboidModelElement> group, Direction side) {
        var face = group.getFirst().faces().get(side);
        float u0 = Float.POSITIVE_INFINITY, v0 = Float.POSITIVE_INFINITY;
        float u1 = Float.NEGATIVE_INFINITY, v1 = Float.NEGATIVE_INFINITY;
        for (var row : group) {
            var part = row.faces().get(side).uvs();
            u0 = Math.min(u0, part.minU());
            v0 = Math.min(v0, part.minV());
            u1 = Math.max(u1, part.maxU());
            v1 = Math.max(v1, part.maxV());
        }
        return new CuboidFace(face.cullForDirection(), face.tintIndex(), face.texture(),
                new CuboidFace.UVs(u0, v0, u1, v1), face.rotation());
    }

    private static boolean nested(CuboidModelElement a, CuboidModelElement b) {
        float left = a.from().x() - b.from().x(), right = a.to().x() - b.to().x();
        return (left <= JOIN && right >= -JOIN || left >= -JOIN && right <= JOIN)
                && (Math.abs(left) > JOIN || Math.abs(right) > JOIN);
    }

    private static boolean near(float a, float b) { return Math.abs(a - b) <= JOIN; }

    private static boolean roundCameraPlate(CuboidModelElement part) {
        float width = part.to().x() - part.from().x(), height = part.to().y() - part.from().y();
        float depth = part.to().z() - part.from().z();
        return part.rotation() == null && part.from().z() >= 8.5f && depth > .045f && depth < .84f
                && width >= .56f && height >= .70f && part.faces().containsKey(Direction.SOUTH);
    }

    private record Row(float left, float right, float y) {
        Vector3f left(float z) { return vertex(left, y, z); }
        Vector3f right(float z) { return vertex(right, y, z); }
    }

    private static List<Row> profile(List<CuboidModelElement> group, CuboidModelElement middle) {
        var bottom = group.getFirst();
        var top = group.getLast();
        var result = new ArrayList<Row>(CURVE_STEPS * 2 + 2);
        float left = middle.from().x(), right = middle.to().x();
        float low = bottom.from().y(), high = top.to().y();
        if (group.size() == 1) {
            float radius = Math.min(.38f, Math.min(right - left, high - low) * .27f);
            curve(result, low, radius, left, right, radius, radius, true);
            curve(result, high, radius, left, right, radius, radius, false);
        } else {
            float lowerDepth = middle.from().y() - low;
            float upperDepth = high - middle.to().y();
            float lowerScale = insetScale(bottom.to().y() - low, lowerDepth);
            float upperScale = insetScale(high - top.from().y(), upperDepth);
            curve(result, low, lowerDepth, left, right, (bottom.from().x() - left) * lowerScale,
                    (right - bottom.to().x()) * lowerScale, true);
            curve(result, high, upperDepth, left, right, (top.from().x() - left) * upperScale,
                    (right - top.to().x()) * upperScale, false);
        }
        return result;
    }

    private static float insetScale(float firstSlice, float radius) {
        if (radius <= JOIN) return 1;
        double sample = 1 - firstSlice / (2 * radius);
        return (float) Math.min(1.7, 1 / (1 - Math.sqrt(Math.max(0, 1 - sample * sample))));
    }

    private static void curve(List<Row> rows, float y, float radius, float left, float right, float cutLeft,
                              float cutRight, boolean bottom) {
        if (radius <= JOIN) {
            rows.add(new Row(left, right, y));
            return;
        }
        float limit = (right - left) * .495f;
        for (int i = 0; i <= CURVE_STEPS; i++) {
            int step = bottom ? i : CURVE_STEPS - i;
            double angle = step * (Math.PI / 2) / CURVE_STEPS;
            float inset = (float) (1 - Math.sin(angle));
            float rise = (float) (1 - Math.cos(angle)) * radius * (bottom ? 1 : -1);
            rows.add(new Row(left + Math.clamp(cutLeft, 0, limit) * inset,
                    right - Math.clamp(cutRight, 0, limit) * inset, y + rise));
        }
    }

    private static void mesh(QuadCollection.Builder out, EnumMap<Direction, BakedQuad> textureFaces,
                             List<Row> rows, CuboidModelElement extent) {
        float front = extent.from().z(), rear = extent.to().z();
        float bevel = Math.min(.12f, (rear - front) * .10f);
        if (bevel < .014f) bevel = 0;
        var center = vertex((extent.from().x() + extent.to().x()) / 2, (extent.from().y() + extent.to().y()) / 2, 0);
        float insetX = bevel * 2 / (extent.to().x() - extent.from().x());
        float insetY = bevel * 2 / (extent.to().y() - extent.from().y());
        var side = new ArrayList<Vector3f>(rows.size() * 2);
        for (int i = 0; i < rows.size(); i++) {
            var lower = rows.get(i);
            side.add(lower.right(0));
            if (i + 1 == rows.size()) break;
            var upper = rows.get(i + 1);
            emit(out, textureFaces.get(Direction.NORTH), Direction.NORTH,
                    inset(lower.left(front), center, insetX, insetY), inset(upper.left(front), center, insetX, insetY),
                    inset(upper.right(front), center, insetX, insetY), inset(lower.right(front), center, insetX, insetY));
            emit(out, textureFaces.get(Direction.SOUTH), Direction.SOUTH,
                    inset(lower.left(rear), center, insetX, insetY), inset(lower.right(rear), center, insetX, insetY),
                    inset(upper.right(rear), center, insetX, insetY), inset(upper.left(rear), center, insetX, insetY));
        }
        for (var row : rows.reversed()) side.add(row.left(0));
        for (int i = 0; i < side.size(); i++) {
            var a = side.get(i);
            var b = side.get((i + 1) % side.size());
            float dx = b.x - a.x, dy = b.y - a.y;
            if (dx * dx + dy * dy < 1e-12f) continue;
            Direction direction = Math.abs(dx) >= Math.abs(dy) ? (dx > 0 ? Direction.DOWN : Direction.UP)
                    : dy > 0 ? Direction.EAST : Direction.WEST;
            var material = textureFaces.get(direction);
            if (material == null) continue;
            var lowA = atDepth(a, front + bevel);
            var lowB = atDepth(b, front + bevel);
            var highA = atDepth(a, rear - bevel);
            var highB = atDepth(b, rear - bevel);
            emit(out, material, direction, lowA, lowB, highB, highA);
            if (bevel > 0) {
                emit(out, material, direction, inset(atDepth(a, front), center, insetX, insetY),
                        inset(atDepth(b, front), center, insetX, insetY), lowB, lowA);
                emit(out, material, direction, highA, highB, inset(atDepth(b, rear), center, insetX, insetY),
                        inset(atDepth(a, rear), center, insetX, insetY));
            }
        }
    }

    private static Vector3f vertex(float x, float y, float z) { return new Vector3f(x / 16, y / 16, z / 16); }

    private static Vector3f atDepth(Vector3f xy, float z) { return new Vector3f(xy.x, xy.y, z / 16); }

    private static Vector3f inset(Vector3f point, Vector3f center, float x, float y) {
        point.x += (center.x - point.x) * x;
        point.y += (center.y - point.y) * y;
        return point;
    }

    private static void emit(QuadCollection.Builder out, BakedQuad reference, Direction side,
                             Vector3f a, Vector3f b, Vector3f c, Vector3f d) {
        if (reference == null || b.sub(a, new Vector3f()).cross(d.sub(a, new Vector3f())).lengthSquared() < 1e-15f) return;
        out.addUnculledFace(new BakedQuad(a, b, c, d, textureUv(reference, a), textureUv(reference, b),
                textureUv(reference, c), textureUv(reference, d), side, reference.materialInfo()));
    }

    private static long textureUv(BakedQuad face, Vector3f point) {
        var offset = point.sub(face.position0(), new Vector3f());
        var across = new Vector3f(face.position1()).sub(face.position0());
        var along = new Vector3f(face.position3()).sub(face.position0());
        float x = Math.clamp(offset.dot(across) / across.lengthSquared(), 0, 1);
        float y = Math.clamp(offset.dot(along) / along.lengthSquared(), 0, 1);
        long start = face.packedUV0(), endX = face.packedUV1(), endY = face.packedUV3();
        float u = UVPair.unpackU(start), v = UVPair.unpackV(start);
        return UVPair.pack(u + (UVPair.unpackU(endX) - u) * x + (UVPair.unpackU(endY) - u) * y,
                v + (UVPair.unpackV(endX) - v) * x + (UVPair.unpackV(endY) - v) * y);
    }

    private HandsetShellGeometry() {}
}
