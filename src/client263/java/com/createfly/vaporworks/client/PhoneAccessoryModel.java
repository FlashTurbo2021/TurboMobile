package com.createfly.vaporworks.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

final class PhoneAccessoryModel {
    private static final float GRID = 1f / 16;

    private enum Material { CASE, GLASS, HARDWARE }

    record Surface(PhoneAccessories.Quad quad, PhoneAccessories.Face face, Material material) {}
    record Hit(Surface surface, Vector3f point, float depth) {}

    private final List<Surface> surfaces;
    private final Vector3f min, max;
    private final PhoneFold fold;

    private PhoneAccessoryModel(List<Surface> surfaces, Vector3f min, Vector3f max, PhoneFold fold) {
        this.surfaces = List.copyOf(surfaces);
        this.min = min;
        this.max = max;
        this.fold = fold;
    }

    static PhoneAccessoryModel load(String profile, PhoneHandset handset) throws IOException {
        // Both iPhone 15 aliases share the same model geometry.
        String asset = profile.startsWith("handset_004") ? profile.replace("handset_004", "handset_005") : profile;
        var id = Identifier.fromNamespaceAndPath("vaporworks", "models/item/" + asset + ".json");
        var resource = Minecraft.getInstance().getResourceManager().getResourceOrThrow(id);
        var surfaces = new ArrayList<Surface>();
        var lower = new Vector3f(Float.POSITIVE_INFINITY);
        var upper = new Vector3f(Float.NEGATIVE_INFINITY);
        try (var reader = resource.openAsReader()) {
            var elements = JsonParser.parseReader(reader).getAsJsonObject().getAsJsonArray("elements");
            int body = handset.color() != null ? handset.color() : defaultColor(handset.model());
            int caseColor = handset.caseColor() != null ? handset.caseColor() : 0xeeeef1;
            for (var item : elements) {
                var element = item.getAsJsonObject();
                Vector3f min = point(element.getAsJsonArray("from"));
                Vector3f max = point(element.getAsJsonArray("to"));
                lower.min(min);
                upper.max(max);
                var faces = element.getAsJsonObject("faces");
                for (String name : faces.keySet()) {
                    var face = switch (name) {
                        case "west" -> PhoneAccessories.Face.NEG_X;
                        case "east" -> PhoneAccessories.Face.POS_X;
                        case "down" -> PhoneAccessories.Face.NEG_Y;
                        case "up" -> PhoneAccessories.Face.POS_Y;
                        case "north" -> PhoneAccessories.Face.NEG_Z;
                        case "south" -> PhoneAccessories.Face.POS_Z;
                        default -> throw new IllegalArgumentException("Invalid handset model face");
                    };
                    var paint = faces.getAsJsonObject(name);
                    var material = material(paint);
                    int color = color(paint, material, body, caseColor);
                    var quad = face(min, max, face, color);
                    if (quad.b().distanceSquared(quad.a()) > 0 && quad.b().distanceSquared(quad.c()) > 0) {
                        surfaces.add(new Surface(quad, face, material));
                    }
                }
            }
        }
        if (surfaces.isEmpty()) throw new IOException("Handset model has no faces");
        return new PhoneAccessoryModel(surfaces, lower, upper, profile.endsWith("_open") ? PhoneFold.of(handset.model()) : null);
    }

    List<Surface> surfaces() { return surfaces; }

    Vector3f center() { return min.lerp(max, .5f, new Vector3f()); }

    float fitSize() { return Math.max(max.x - min.x, max.y - min.y); }

    Hit pick(Vector3f origin, Vector3f towardsViewer) {
        Hit visible = null;
        for (var surface : surfaces) {
            var normal = surface.face.normal();
            float facing = normal.dot(towardsViewer);
            if (facing <= .0001f) continue;
            var quad = surface.quad;
            float distance = (normal.dot(quad.a()) - normal.dot(origin)) / facing;
            if (visible != null && visible.depth >= distance) continue;
            var point = origin.fma(distance, towardsViewer, new Vector3f());
            var right = quad.b().sub(quad.a(), new Vector3f());
            var up = quad.d().sub(quad.a(), new Vector3f());
            var delta = point.sub(quad.a(), new Vector3f());
            float x = right.dot(delta), y = up.dot(delta);
            if (x >= 0 && x <= right.lengthSquared() && y >= 0 && y <= up.lengthSquared()) {
                visible = new Hit(surface, point, distance);
            }
        }
        return visible;
    }

    PhoneAccessories.Placement place(PhoneAccessories.Style style, Hit hit, int option, boolean snap) {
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
        return PhoneAccessories.Placement.at(style, hit.surface.face, hit.point, option);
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
        return place(entry.style(), pick(point, normal), entry.option(), false);
    }

    private boolean allowed(PhoneAccessories.Style style, Hit hit) {
        if (hit == null || !style.attachesTo(hit.surface.face)) return false;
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

    private static Vector3f point(JsonArray values) {
        return new Vector3f(values.get(0).getAsFloat() / 16 - .5f,
                values.get(1).getAsFloat() / 16 - .5f, values.get(2).getAsFloat() / 16 - .5f);
    }

    private static int defaultColor(String model) {
        return switch (model) {
            case "handset_001" -> 0x637787;
            case "handset_002" -> 0x8faab8;
            case "handset_003" -> 0xafc2ae;
            case "handset_004" -> 0xe4a66e;
            case "handset_005" -> 0xd8dbe0;
            case "handset_014" -> 0x34373b;
            default -> 0x7d859a;
        };
    }

    private static Material material(JsonObject face) {
        String texture = face.get("texture").getAsString();
        if (texture.contains("display") || texture.contains("screen")) return Material.GLASS;
        return face.has("tintindex") ? Material.CASE : Material.HARDWARE;
    }

    private static int color(JsonObject face, Material material, int body, int caseColor) {
        int tint = face.has("tintindex") ? face.get("tintindex").getAsInt() : -1;
        if (tint == 0) return body | 0xff000000;
        if (tint == 1) return caseColor | 0xff000000;
        return material == Material.GLASS ? 0xff131b2b : 0xff303843;
    }

    private static PhoneAccessories.Quad face(Vector3f min, Vector3f max, PhoneAccessories.Face face, int color) {
        var n = face.normal();
        var up = Math.abs(n.y) > 0 ? new Vector3f(0, 0, -1) : new Vector3f(0, 1, 0);
        var right = up.cross(n, new Vector3f());
        var width = max.sub(min, new Vector3f()).mul(.5f);
        var center = min.add(width, new Vector3f()).fma(width.dot(n.absolute(new Vector3f())), n);
        right.mul(width.dot(right.absolute(new Vector3f())));
        up.mul(width.dot(up.absolute(new Vector3f())));
        return new PhoneAccessories.Quad(center.sub(right, new Vector3f()).sub(up), center.add(right, new Vector3f()).sub(up),
                center.add(right, new Vector3f()).add(up), center.sub(right, new Vector3f()).add(up), color);
    }
}
