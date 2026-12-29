package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.mixin.PhoneAccessoryItemStateAccess;
import com.createfly.vaporworks.clientonly.mixin.PhoneAccessoryLayerAccess;
import com.createfly.vaporworks.clientonly.mixin.PhoneAccessorySpriteAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemDisplayContext;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

final class PhoneAccessoryModel {
    private static final float GRID = 1f / 16;

    private enum Material { CASE, GLASS, HARDWARE }

    record Sprite(int width, int height, int[] pixels) {
        int sample(float u, float v) {
            float x = Math.clamp(u * width - .5f, 0, width - 1);
            float y = Math.clamp(v * height - .5f, 0, height - 1);
            int x0 = (int) x, y0 = (int) y;
            int x1 = Math.min(x0 + 1, width - 1), y1 = Math.min(y0 + 1, height - 1);
            int a = pixels[y0 * width + x0], b = pixels[y0 * width + x1];
            int c = pixels[y1 * width + x0], d = pixels[y1 * width + x1];
            if (a == b && a == c && a == d) return a;
            int top = ARGB.srgbLerp(x - x0, a, b);
            int bottom = ARGB.srgbLerp(x - x0, c, d);
            return ARGB.srgbLerp(y - y0, top, bottom);
        }
    }

    record Surface(PhoneAccessories.Quad quad, PhoneAccessories.Face face, Material material,
                   Sprite sprite, Vector2f[] uv, Vector3f normal) {}
    record Hit(Surface surface, Vector3f point, float depth) {
        boolean onScreen() { return surface.face == PhoneAccessories.Face.NEG_Z || surface.material == Material.GLASS; }
    }

    private final List<Surface> surfaces;
    private final Vector3f min, max;
    private final PhoneFold fold;

    private PhoneAccessoryModel(List<Surface> surfaces, Vector3f min, Vector3f max, PhoneFold fold) {
        this.surfaces = List.copyOf(surfaces);
        this.min = min;
        this.max = max;
        this.fold = fold;
    }

    static PhoneAccessoryModel load(String profile, PhoneHandset handset) {
        var client = Minecraft.getInstance();
        boolean open = profile.endsWith("_open");
        var state = new ItemStackRenderState();
        client.getItemModelResolver().updateForTopItem(state, handset.stack(open ? profile : handset.model()),
                ItemDisplayContext.NONE, client.level, null, 0);
        var layer = ((PhoneAccessoryItemStateAccess)(Object)state).vaporworks$firstLayer();
        var baked = ((PhoneAccessoryLayerAccess)(Object)layer).vaporworks$quads();
        var tints = layer.tintLayers();
        var surfaces = new ArrayList<Surface>();
        var sprites = new IdentityHashMap<SpriteContents, Sprite>();
        var lower = new Vector3f(Float.POSITIVE_INFINITY);
        var upper = new Vector3f(Float.NEGATIVE_INFINITY);
        boolean mi = handset.model().equals(PhoneHandset.MI_9T);
        for (var face : baked.all()) {
            int tintIndex = face.materialInfo().tintIndex();
            int tint = tintIndex >= 0 && tintIndex < tints.size() ? tints.getInt(tintIndex) : -1;
            var quad = new PhoneAccessories.Quad(centered(face, 0), centered(face, 1), centered(face, 2), centered(face, 3), tint);
            var normal = quad.normal();
            if (!normal.isFinite()) continue;
            for (var point : List.of(quad.a(), quad.b(), quad.c(), quad.d())) {
                lower.min(point);
                upper.max(point);
            }
            var side = switch (face.direction()) {
                case WEST -> PhoneAccessories.Face.NEG_X;
                case EAST -> PhoneAccessories.Face.POS_X;
                case DOWN -> PhoneAccessories.Face.NEG_Y;
                case UP -> PhoneAccessories.Face.POS_Y;
                case NORTH -> PhoneAccessories.Face.NEG_Z;
                case SOUTH -> PhoneAccessories.Face.POS_Z;
            };
            var sprite = face.materialInfo().sprite();
            var pixels = sprites.computeIfAbsent(sprite.contents(), PhoneAccessoryModel::copySprite);
            var uv = new Vector2f[4];
            for (int i = 0; i < uv.length; i++) {
                long packed = face.packedUV(i);
                uv[i] = new Vector2f((UVPair.unpackU(packed) - sprite.getU0()) / (sprite.getU1() - sprite.getU0()),
                        (UVPair.unpackV(packed) - sprite.getV0()) / (sprite.getV1() - sprite.getV0()));
            }
            var material = sprite.contents().name().getPath().endsWith("/call_screen") || mi && tintIndex == 2
                    ? Material.GLASS : tintIndex == 0 || !mi && tintIndex == 1 ? Material.CASE : Material.HARDWARE;
            surfaces.add(new Surface(quad, side, material, pixels, uv, normal));
        }
        if (surfaces.isEmpty()) throw new IllegalStateException("Handset model has no faces");
        return new PhoneAccessoryModel(surfaces, lower, upper, open ? PhoneFold.of(handset.model()) : null);
    }

    private static Vector3f centered(BakedQuad quad, int vertex) {
        return new Vector3f(quad.position(vertex)).sub(.5f, .5f, .5f);
    }

    private static Sprite copySprite(SpriteContents contents) {
        var image = ((PhoneAccessorySpriteAccess)(Object)contents).vaporworks$originalImage();
        int width = contents.width(), height = contents.height();
        var pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) pixels[y * width + x] = image.getPixel(x, y);
        }
        return new Sprite(width, height, pixels);
    }

    List<Surface> surfaces() { return surfaces; }

    Vector3f center() { return min.lerp(max, .5f, new Vector3f()); }

    float fitSize() { return Math.max(max.x - min.x, max.y - min.y); }

    float width() { return max.x - min.x; }

    float height() { return max.y - min.y; }

    Hit pick(Vector3f origin, Vector3f towardsViewer) {
        Hit visible = null;
        for (var surface : surfaces) {
            var normal = surface.normal;
            float facing = normal.dot(towardsViewer);
            if (facing <= .0001f) continue;
            var quad = surface.quad;
            float distance = (normal.dot(quad.a()) - normal.dot(origin)) / facing;
            if (visible != null && visible.depth >= distance) continue;
            var point = origin.fma(distance, towardsViewer, new Vector3f());
            if (quad.contains(point, normal)) {
                visible = new Hit(surface, point, distance);
            }
        }
        return visible;
    }

    PhoneAccessories.Placement place(PhoneAccessories.Style style, Hit hit, int option, boolean snap) {
        return place(PhoneAccessories.Design.of(style, 0), hit, option, PhoneAccessories.Paint.ORIGINAL, snap);
    }

    PhoneAccessories.Placement place(PhoneAccessories.Design design, Hit hit, int option,
                                    PhoneAccessories.Paint paint, boolean snap) {
        var style = design.style;
        if (!allowed(style, hit)) return null;
        if (snap) {
            var normal = hit.surface.face.normal();
            var up = hit.surface.face.up();
            var right = up.cross(normal, new Vector3f());
            float across = hit.point.dot(right), along = hit.point.dot(up);
            var onGrid = hit.point.fma(Math.round(across / GRID) * GRID - across, right, new Vector3f())
                    .fma(Math.round(along / GRID) * GRID - along, up);
            Hit snapped = pick(onGrid, normal);
            if (allowed(style, snapped) && Math.abs(snapped.depth) < .024f) hit = snapped;
        }
        return PhoneAccessories.Placement.at(design, hit.surface.face, hit.point, option, paint);
    }

    PhoneAccessories.Placement align(PhoneAccessories.Placement entry, boolean horizontal, boolean vertical) {
        var point = entry.point();
        var middle = center();
        // The middle of an open rear panel is to either side of the hinge.
        if (fold == PhoneFold.FLIP && entry.face() == PhoneAccessories.Face.POS_Z) {
            middle.y = (point.y < 0 ? min.y : max.y) / 2;
        } else if (fold != null && entry.face() == PhoneAccessories.Face.POS_Z) {
            middle.x = (point.x < 0 ? min.x : max.x) / 2;
        }
        var normal = entry.face().normal();
        var up = entry.face().up();
        var right = up.cross(normal, new Vector3f());
        var delta = middle.sub(point);
        if (horizontal) point.fma(delta.dot(right), right);
        if (vertical) point.fma(delta.dot(up), up);
        return place(entry.design(), pick(point, normal), entry.option(), entry.paint(), false);
    }

    private boolean allowed(PhoneAccessories.Style style, Hit hit) {
        if (hit == null || hit.onScreen() || !style.attachesTo(hit.surface.face)) return false;
        return switch (style) {
            case CHARM -> hit.surface.material == Material.CASE;
            case POPSOCKET -> gripFits(hit);
            default -> true;
        };
    }

    private boolean gripFits(Hit hit) {
        if (hit.surface.material != Material.CASE) return false;
        var direction = hit.surface.face.normal();
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.TAU / 8;
            var point = hit.point.add(.088f * (float)Math.cos(angle), .088f * (float)Math.sin(angle), 0, new Vector3f());
            var edge = pick(point, direction);
            if (edge == null || edge.surface.material != Material.CASE || Math.abs(edge.depth) > .022f) return false;
        }
        // An open grip must fit on one panel so it can't bridge the hinge.
        return fold == null || Math.abs(fold == PhoneFold.FLIP ? hit.point.y : hit.point.x) >= .094f;
    }

}
