package com.createfly.vaporworks.client;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Model-space placements shared by the editor, renderer and relay codec. */
public final class PhoneAccessories {
    public static final int LIMIT = 7;

    public enum Style {
        STICKER("Стикер 2D", 8), HOLOGRAPHIC("Холо", 8), CHARM("Брелок", 3), RESIN("Смола 3D", 8),
        POPSOCKET("Попсокет", 2);

        public final String label;
        final int options;

        Style(String label, int options) {
            this.label = label;
            this.options = options;
        }

        boolean attachesTo(Face face) {
            return switch (this) {
                case CHARM -> face != Face.NEG_Z;
                case POPSOCKET -> face == Face.POS_Z;
                default -> true;
            };
        }

        String optionLabel(int option) {
            return switch (this) {
                case CHARM -> switch (option) {
                    case 1 -> "Шнурок короткий";
                    case 2 -> "Шнурок длинный";
                    default -> "Шнурок средний";
                };
                case POPSOCKET -> option == 0 ? "Раскрыть упор" : "Сложить упор";
                default -> "Поворот " + option * 45 + "°";
            };
        }
    }

    public enum Face {
        NEG_X(-1, 0, 0), POS_X(1, 0, 0), NEG_Y(0, -1, 0), POS_Y(0, 1, 0), NEG_Z(0, 0, -1), POS_Z(0, 0, 1);

        private final int x, y, z;

        Face(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        public Vector3f normal() {
            return new Vector3f(x, y, z);
        }

        Vector3f up() {
            return y == 0 ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, -1);
        }
    }

    public record Placement(Style style, Face face, int x, int y, int z, int option) {
        public Placement {
            if (style == null || face == null || !valid(x) || !valid(y) || !valid(z)
                    || option < 0 || option >= style.options) {
                throw new IllegalArgumentException("Invalid phone accessory position");
            }
        }

        public Placement(Style style, Face face, int x, int y, int z) {
            this(style, face, x, y, z, 0);
        }

        public static Placement at(Style style, Face face, Vector3f point) {
            return at(style, face, point, 0);
        }

        static Placement at(Style style, Face face, Vector3f point, int option) {
            return new Placement(style, face, encodeCoordinate(point.x), encodeCoordinate(point.y), encodeCoordinate(point.z), option);
        }

        Placement nextOption() {
            return new Placement(style, face, x, y, z, (option + 1) % style.options);
        }

        public Vector3f point() {
            return new Vector3f((x - 128) / 192f, (y - 128) / 192f, (z - 128) / 192f);
        }
    }

    private static boolean valid(int value) {
        return value >= 0 && value <= 255;
    }

    private static int encodeCoordinate(float value) {
        return Math.clamp(Math.round(value * 192) + 128, 0, 255);
    }

    public static String encode(List<Placement> placements) {
        if (placements.size() > LIMIT) throw new IllegalArgumentException("Too many phone accessories");
        byte[] bytes = new byte[placements.size() * 4];
        int i = 0;
        for (var entry : placements) {
            // The original style and face occupy five bits. Old records have option zero.
            bytes[i++] = (byte)((entry.option << 5) | (entry.style.ordinal() * Face.values().length + entry.face.ordinal()));
            bytes[i++] = (byte)entry.x;
            bytes[i++] = (byte)entry.y;
            bytes[i++] = (byte)entry.z;
        }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static List<Placement> decode(String value) {
        if (value.length() > 38 || !value.matches("[A-Za-z0-9_-]*")) return List.of();
        try {
            byte[] bytes = Base64.getUrlDecoder().decode(value);
            if (bytes.length > LIMIT * 4 || bytes.length % 4 != 0) return List.of();
            var items = new ArrayList<Placement>(bytes.length / 4);
            var faces = Face.values();
            var styles = Style.values();
            for (int i = 0; i < bytes.length; i += 4) {
                int type = bytes[i] & 31;
                if (type >= faces.length * styles.length) return List.of();
                items.add(new Placement(styles[type / faces.length], faces[type % faces.length],
                        bytes[i + 1] & 255, bytes[i + 2] & 255, bytes[i + 3] & 255, (bytes[i] & 255) >>> 5));
            }
            return List.copyOf(items);
        } catch (IllegalArgumentException ignored) {
            return List.of();
        }
    }

    public record Quad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
        public Vector3f normal() {
            return b.sub(a, new Vector3f()).cross(c.sub(a, new Vector3f())).normalize();
        }
    }

    public static List<Quad> geometry(List<Placement> placements, float swing, float sway, Vector3f viewer, long now) {
        return geometry(placements, swing, sway, viewer, new Vector3f(0, -1, 0), now);
    }

    static List<Quad> geometry(List<Placement> placements, float swing, float sway,
                               Vector3f viewer, Vector3f down, long now) {
        var quads = new ArrayList<Quad>();
        for (var entry : placements) {
            if (!entry.style.attachesTo(entry.face)) continue;
            Vector3f normal = entry.face.normal();
            Vector3f anchor = entry.point().fma(.006f, normal);
            Vector3f up = entry.face.up();
            if (entry.style.options == 8) up.rotateAxis(entry.option * (float)Math.PI / 4, normal.x, normal.y, normal.z);
            Vector3f right = up.cross(normal, new Vector3f());
            switch (entry.style) {
                case STICKER -> {
                    plate(quads, anchor, right, up, .066f, .066f, 0xffff9369);
                    plate(quads, anchor.fma(.0005f, normal, new Vector3f()), right, up, .037f, .037f, 0xffffd6a1);
                }
                case HOLOGRAPHIC -> hologram(quads, anchor, right, up, normal, viewer, now);
                case RESIN -> resin(quads, anchor, right, up, normal, viewer);
                case CHARM -> charm(quads, anchor, normal, down, swing, sway, entry.option);
                case POPSOCKET -> popsocket(quads, anchor, right, up, normal, entry.option == 1);
            }
        }
        return quads;
    }

    private static void hologram(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up,
                                 Vector3f normal, Vector3f viewer, long now) {
        float angle = normal.dot(viewer) * .27f + viewer.dot(right) * .18f;
        float phase = (now % 5_000_000_000L) / 5_000_000_000f;
        float hue = .58f + angle + phase;
        diamond(mesh, anchor, right, up, normal, .070f, .007f, java.awt.Color.HSBtoRGB(hue, .56f, 1));
        for (int i = 0; i < 7; i++) {
            double turn = i * 2.399963;
            float radius = i == 0 ? 0 : .022f + (i % 3) * .008f;
            var point = anchor.fma((float) Math.cos(turn) * radius, right, new Vector3f())
                    .fma((float) Math.sin(turn) * radius, up).fma(.009f, normal);
            float blink = Math.max(0, (float) Math.sin((phase * 2 + angle) * Math.TAU + turn));
            int alpha = 45 + Math.round(200 * blink * blink);
            int glitter = java.awt.Color.HSBtoRGB(hue + i * .13f, .17f, 1f) & 0x00ffffff;
            float size = .005f + blink * .010f;
            plate(mesh, point, right, up, size, size * .29f, alpha << 24 | glitter);
            plate(mesh, point, right, up, size * .29f, size, alpha << 24 | glitter);
        }
    }

    private static void resin(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up,
                              Vector3f normal, Vector3f viewer) {
        var top = anchor.fma(.040f, normal, new Vector3f());
        int sides = 12;
        for (int i = 0; i < sides; i++) {
            double a = i * Math.TAU / sides;
            double b = (i + 1) * Math.TAU / sides;
            var edgeA = ring(anchor, right, up, normal, a, .075f, 0);
            var edgeB = ring(anchor, right, up, normal, b, .075f, 0);
            var shoulderA = ring(anchor, right, up, normal, a, .069f, .018f);
            var shoulderB = ring(anchor, right, up, normal, b, .069f, .018f);
            var domeA = ring(anchor, right, up, normal, a, .047f, .034f);
            var domeB = ring(anchor, right, up, normal, b, .047f, .034f);
            int tone = (int) Math.round((Math.sin(a - .45) + 1) * 1.5);
            mesh.add(new Quad(edgeA, edgeB, shoulderB, shoulderA, shade(0xff3eaeb6, tone)));
            mesh.add(new Quad(shoulderA, shoulderB, domeB, domeA, shade(0xff88e2d9, tone)));
            mesh.add(new Quad(domeA, domeB, top, top, shade(0xffb3f1e2, tone / 2)));
        }
        float offset = Math.clamp(viewer.dot(right) * .036f, -.024f, .024f);
        var gloss = top.fma(offset, right, new Vector3f()).fma(.024f, up).fma(.002f, normal);
        plate(mesh, gloss, right, up, .027f, .007f, 0xd7ffffff);
        plate(mesh, gloss.fma(-.024f, up, new Vector3f()).fma(-.022f, right), right, up, .008f, .005f, 0x9de7fff8);
    }

    private static Vector3f ring(Vector3f anchor, Vector3f right, Vector3f up, Vector3f normal,
                                 double angle, float radius, float height) {
        return anchor.fma((float) Math.cos(angle) * radius, right, new Vector3f())
                .fma((float) Math.sin(angle) * radius, up).fma(height, normal);
    }

    private static void plate(List<Quad> mesh, Vector3f center, Vector3f right, Vector3f up,
                              float width, float height, int color) {
        mesh.add(new Quad(center.fma(height, up, new Vector3f()), center.fma(-width, right, new Vector3f()),
                center.fma(-height, up, new Vector3f()), center.fma(width, right, new Vector3f()), color));
    }

    private static void charm(List<Quad> mesh, Vector3f anchor, Vector3f normal, Vector3f down,
                              float swing, float sway, int option) {
        Vector3f pin = anchor.fma(.025f, normal, new Vector3f());
        rod(mesh, anchor, pin, .014f, 0xffac9068);
        Vector3f direction = new Vector3f(down).add(swing, 0, sway).normalize();
        float length = switch (option) {
            case 1 -> .112f;
            case 2 -> .242f;
            default -> .174f;
        };
        if (normal.y > .5f && direction.y < 0) {
            // The top rim guides the string around the back of the handset.
            var edge = new Vector3f(pin.x, pin.y, Math.max(pin.z + .015f, .136f));
            rod(mesh, pin, edge, .008f, 0xffdebc94);
            pin = edge;
            direction.z = Math.max(direction.z, .08f);
        } else {
            // The phone's surface prevents the charm from swinging through the body.
            float inward = direction.dot(normal);
            if (inward < .05f) direction.fma(.05f - inward, normal);
        }
        direction.normalize();
        Vector3f end = pin.fma(length, direction, new Vector3f());
        var bend = pin.fma(length * .48f, direction, new Vector3f()).fma(.012f, normal);
        rod(mesh, pin, bend, .008f, 0xffeed3ae);
        rod(mesh, bend, end, .008f, 0xffd7b687);
        Vector3f reference = Math.abs(direction.z) > .9f ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, 1);
        Vector3f right = reference.cross(direction).normalize();
        Vector3f up = direction.negate(new Vector3f());
        Vector3f front = right.cross(up, new Vector3f()).normalize();
        diamond(mesh, end.fma(.049f, direction, new Vector3f()), right, up, front, .052f, .025f, 0xff65e3b8);
    }

    private static void popsocket(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up,
                                  Vector3f normal, boolean open) {
        float neck = open ? .066f : .014f;
        roundTier(mesh, anchor, right, up, normal, .096f, 0, .093f, .010f, 0xff252c3b, false);
        roundTier(mesh, anchor, right, up, normal, .084f, .010f, .047f, neck, 0xff434b60, false);
        roundTier(mesh, anchor, right, up, normal, .047f, neck, .089f, neck + .020f, 0xff6d7fab, false);
        roundTier(mesh, anchor, right, up, normal, .089f, neck + .020f, .077f, neck + .029f, 0xffa0b7ec, true);
        plate(mesh, anchor.fma(neck + .030f, normal, new Vector3f()), right, up, .035f, .035f, 0xff51628d);
        plate(mesh, anchor.fma(neck + .031f, normal, new Vector3f()), right, up, .020f, .020f, 0xffb5cafa);
    }

    private static void roundTier(List<Quad> mesh, Vector3f center, Vector3f right, Vector3f up, Vector3f normal,
                                  float startRadius, float base, float endRadius, float top, int color, boolean cap) {
        var crown = center.fma(top, normal, new Vector3f());
        int sides = 16;
        for (int i = 0; i < sides; i++) {
            double a = i * Math.TAU / sides;
            double b = (i + 1) * Math.TAU / sides;
            var lowA = ring(center, right, up, normal, a, startRadius, base);
            var lowB = ring(center, right, up, normal, b, startRadius, base);
            var highA = ring(center, right, up, normal, a, endRadius, top);
            var highB = ring(center, right, up, normal, b, endRadius, top);
            mesh.add(new Quad(lowA, lowB, highB, highA, shade(color, i % 4)));
            if (cap) mesh.add(new Quad(highA, highB, crown, crown, color));
        }
    }

    private static void rod(List<Quad> mesh, Vector3f start, Vector3f end, float size, int color) {
        Vector3f axis = end.sub(start, new Vector3f()).normalize();
        Vector3f ref = Math.abs(axis.x) > .8f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        Vector3f right = ref.cross(axis).normalize().mul(size / 2);
        Vector3f front = axis.cross(right, new Vector3f()).normalize().mul(size / 2);
        var offsets = new Vector3f[] {new Vector3f(right).add(front), new Vector3f(front).sub(right),
                new Vector3f(right).add(front).negate(), new Vector3f(right).sub(front)};
        for (int i = 0; i < 4; i++) {
            Vector3f a = offsets[i], b = offsets[(i + 1) % 4];
            mesh.add(new Quad(new Vector3f(start).add(a), new Vector3f(start).add(b),
                    new Vector3f(end).add(b), new Vector3f(end).add(a), color));
        }
    }

    private static void diamond(List<Quad> mesh, Vector3f center, Vector3f right, Vector3f up,
                                Vector3f outward, float size, float depth, int color) {
        var points = new Vector3f[] {center.fma(size, up, new Vector3f()), center.fma(-size, right, new Vector3f()),
                center.fma(-size, up, new Vector3f()), center.fma(size, right, new Vector3f())};
        Vector3f front = center.fma(depth, outward, new Vector3f());
        Vector3f back = center.fma(-depth / 2, outward, new Vector3f());
        for (int i = 0; i < 4; i++) {
            Vector3f a = points[i], b = points[(i + 1) % 4];
            mesh.add(new Quad(a, b, front, front, shade(color, i)));
            mesh.add(new Quad(b, a, back, back, shade(color, 3 - i)));
        }
    }

    private static int shade(int color, int face) {
        float brightness = 1 - .075f * face;
        return 0xff000000 | (int)((color >> 16 & 255) * brightness) << 16
                | (int)((color >> 8 & 255) * brightness) << 8 | (int)((color & 255) * brightness);
    }

    /** Damped pendulum driven by the handset holder's acceleration. */
    public static final class Pendulum {
        public float swing;
        public float sway;
        private float sideVelocity;
        private float frontVelocity;

        public void step(float sideAcceleration, float frontAcceleration, float dt) {
            dt = Math.clamp(dt, 0f, .05f);
            sideVelocity += (-42 * swing - 6 * sideVelocity + Math.clamp(sideAcceleration, -15, 15) * 2) * dt;
            frontVelocity += (-42 * sway - 6 * frontVelocity + Math.clamp(frontAcceleration, -15, 15) * 2) * dt;
            swing = Math.clamp(swing + sideVelocity * dt, -.66f, .66f);
            sway = Math.clamp(sway + frontVelocity * dt, -.66f, .66f);
        }
    }

    private PhoneAccessories() {}
}
