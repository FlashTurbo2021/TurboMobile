package com.createfly.vaporworks.client;

import net.minecraft.util.ARGB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Model-space placements shared by the editor, renderer and relay codec. */
public final class PhoneAccessories {
    public static final int LIMIT = 7;
    private static final int DESIGN_BITS = 4;
    private static final int DESIGN_MASK = (1 << DESIGN_BITS) - 1;
    private static final int MELON_RIND = 0xff4a9d57;
    private static final int MELON_PITH = 0xffeff2b9;
    private static final int MELON_SEED = 0xff452638;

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
            return face != Face.NEG_Z && (this != POPSOCKET || face == Face.POS_Z);
        }

        boolean paintable() { return this == CHARM || this == POPSOCKET; }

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

    public enum Design {
        VINYL(Style.STICKER, 0, "Искра", Motif.ORIGINAL, 0xffe87859),
        RESIN_DOME(Style.RESIN, 0, "Мятная капля", Motif.ORIGINAL, 0xff88e2d9),
        FOIL(Style.HOLOGRAPHIC, 0, "Радужный ромб", Motif.ORIGINAL, 0xffab8ef4),
        CRYSTAL(Style.CHARM, 0, "Кристалл", Motif.ORIGINAL, 0xff37cda3),
        DISK(Style.POPSOCKET, 0, "Диск", Motif.ORIGINAL, 0xffa0b7ec),
        VINYL_MELON(Style.STICKER, 8, "Арбузный ломтик", Motif.MELON_SLICE, 0xfff45c73),
        VINYL_MELON_POP(Style.STICKER, 9, "Арбузное эскимо", Motif.MELON_POP, 0xffff7e98),
        RESIN_MELON(Style.RESIN, 5, "Арбуз в смоле", Motif.MELON_SLICE, 0xffff7586),
        FOIL_MELON(Style.HOLOGRAPHIC, 5, "Арбузное сияние", Motif.MELON_SLICE, 0xffff658d),
        CHARM_MELON_BLOCK(Style.CHARM, 6, "Арбузный блок", Motif.MELON_BLOCK, 0xff82bb4e),
        CHARM_MELON_SLICE(Style.CHARM, 7, "Долька арбуза", Motif.MELON_SLICE, 0xfffa6176),
        VINYL_HEART(Style.STICKER, 1, "Персиковое сердце", Motif.HEART, 0xffef7b83),
        VINYL_LIGHTNING(Style.STICKER, 2, "Молния", Motif.BOLT, 0xffffc757),
        VINYL_CAT(Style.STICKER, 3, "Котёнок", Motif.CAT, 0xffe7a36f),
        VINYL_MUSHROOM(Style.STICKER, 4, "Грибочек", Motif.MUSHROOM, 0xfff1796d),
        VINYL_PLANET(Style.STICKER, 5, "Орбита", Motif.PLANET, 0xff9f90ef),
        VINYL_PAW(Style.STICKER, 6, "Лапка", Motif.PAW, 0xff6ba5e9),
        VINYL_FLOWER(Style.STICKER, 7, "Ромашка", Motif.FLOWER, 0xffebefff),
        RESIN_HEART(Style.RESIN, 1, "Малиновое сердце", Motif.HEART, 0xffee6994),
        RESIN_FLOWER(Style.RESIN, 2, "Мятный цветок", Motif.FLOWER, 0xff62dbc7),
        RESIN_STAR(Style.RESIN, 3, "Медовая звезда", Motif.STAR, 0xffffc474),
        RESIN_PAW(Style.RESIN, 4, "Пухлая лапка", Motif.PAW, 0xffa494ed),
        FOIL_STAR(Style.HOLOGRAPHIC, 1, "Комета", Motif.STAR, 0xff82cbed),
        FOIL_BOLT(Style.HOLOGRAPHIC, 2, "Грозовая фольга", Motif.BOLT, 0xff8ce5a2),
        FOIL_HEART(Style.HOLOGRAPHIC, 3, "Ледяное сердце", Motif.HEART, 0xff9fa6f3),
        FOIL_PLANET(Style.HOLOGRAPHIC, 4, "Сатурн", Motif.PLANET, 0xffdca1ef),
        CHARM_STAR(Style.CHARM, 1, "Звёздочка", Motif.STAR, 0xffffca59),
        CHARM_HEART(Style.CHARM, 2, "Сердечко", Motif.HEART, 0xfff27caa),
        CHARM_TILE(Style.CHARM, 3, "Кубик", Motif.TILE, 0xff7c9fef),
        CHARM_CAT(Style.CHARM, 4, "Котик", Motif.CAT, 0xffffaf69),
        CHARM_PLANET(Style.CHARM, 5, "Планета", Motif.PLANET, 0xffad8cf1),
        GRIP_FLOWER(Style.POPSOCKET, 1, "Цветок", Motif.FLOWER, 0xffdf8dc6),
        GRIP_HEART(Style.POPSOCKET, 2, "Сердце", Motif.HEART, 0xfff08291),
        GRIP_TILE(Style.POPSOCKET, 3, "Плитка", Motif.TILE, 0xff84d7c9),
        GRIP_STAR(Style.POPSOCKET, 4, "Звезда", Motif.STAR, 0xffffbc67);

        static final List<Design> CATALOG = List.of(values());
        private static final Design[][] BY_STYLE = new Design[Style.values().length][DESIGN_MASK + 1];

        static {
            for (var design : CATALOG) BY_STYLE[design.style.ordinal()][design.variant] = design;
        }

        final Style style;
        final int variant;
        final String label;
        final Motif motif;
        final int color;

        Design(Style style, int variant, String label, Motif motif, int color) {
            this.style = style;
            this.variant = variant;
            this.label = label;
            this.motif = motif;
            this.color = color;
        }

        static Design of(Style style, int variant) {
            return variant >= 0 && variant <= DESIGN_MASK ? BY_STYLE[style.ordinal()][variant] : null;
        }
    }

    public enum Paint {
        ORIGINAL("Цвет модели", 0), PEARL("Жемчужный", 0xffe1e9f4), GRAPHITE("Графит", 0xff626b80),
        CORAL("Коралловый", 0xffef655b), PEACH("Персиковый", 0xffffa565), GOLD("Золотой", 0xffffcc5f),
        LIME("Лаймовый", 0xffaada70), MINT("Мятный", 0xff58d6ae), AQUA("Бирюзовый", 0xff47cbdf),
        BLUE("Синий", 0xff6694fa), LILAC("Сиреневый", 0xffa381ee), PINK("Розовый", 0xffed81b1);

        static final List<Paint> PALETTE = List.of(values());
        final String label;
        final int color;

        Paint(String label, int color) {
            this.label = label;
            this.color = color;
        }

        int tint(int fallback) { return this == ORIGINAL ? fallback : color; }
    }

    static List<Placement> onBody(List<Placement> placements) {
        return placements.stream().filter(entry -> entry.style.attachesTo(entry.face)).toList();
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

    public record Placement(Style style, Face face, int x, int y, int z, int option, int variant, Paint paint) {
        public Placement {
            if (style == null || face == null || !valid(x) || !valid(y) || !valid(z)
                    || option < 0 || option >= style.options || Design.of(style, variant) == null
                    || paint == null || (!style.paintable() && paint != Paint.ORIGINAL)) {
                throw new IllegalArgumentException("Invalid phone accessory position");
            }
        }

        public Placement(Style style, Face face, int x, int y, int z, int option) {
            this(style, face, x, y, z, option, 0, Paint.ORIGINAL);
        }

        public Placement(Style style, Face face, int x, int y, int z) {
            this(style, face, x, y, z, 0);
        }

        public static Placement at(Style style, Face face, Vector3f point) {
            return at(style, face, point, 0);
        }

        static Placement at(Style style, Face face, Vector3f point, int option) {
            return at(Design.of(style, 0), face, point, option, Paint.ORIGINAL);
        }

        static Placement at(Design design, Face face, Vector3f point, int option, Paint paint) {
            return new Placement(design.style, face, encodeCoordinate(point.x), encodeCoordinate(point.y),
                    encodeCoordinate(point.z), option, design.variant, paint);
        }

        Placement nextOption() {
            return new Placement(style, face, x, y, z, (option + 1) % style.options, variant, paint);
        }

        Placement repaint(Paint color) { return new Placement(style, face, x, y, z, option, variant, color); }

        Design design() { return Design.of(style, variant); }

        float footprint() {
            return switch (style) {
                case CHARM -> .023f;
                case POPSOCKET -> variant == 0 ? .096f : .106f;
                case RESIN -> .077f;
                case STICKER, HOLOGRAPHIC -> switch (design().motif) {
                    case PLANET -> .082f;
                    case MELON_SLICE, MELON_POP -> .079f;
                    default -> .073f;
                };
            };
        }

        boolean overlaps(Placement other) {
            var delta = point().sub(other.point());
            var normal = face.normal();
            if (face == other.face) {
                float depth = normal.dot(delta);
                if (Math.abs(depth) > .114f) return false;
                delta.fma(-depth, normal);
                float radius = footprint() + other.footprint();
                return delta.lengthSquared() < radius * radius;
            }
            var adjacent = other.face.normal();
            if (normal.dot(adjacent) != 0) return false;
            // Adjacent faces can only overlap along their shared edge.
            float firstReach = footprint() * footprint() - (float) Math.pow(adjacent.dot(delta), 2);
            float secondReach = other.footprint() * other.footprint() - (float) Math.pow(normal.dot(delta), 2);
            return firstReach > 0 && secondReach > 0
                    && Math.abs(normal.cross(adjacent).dot(delta)) < Math.sqrt(firstReach) + Math.sqrt(secondReach);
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
        byte[] decor = new byte[placements.size()];
        boolean customized = false;
        int i = 0;
        for (var entry : placements) {
            int appearance = (entry.variant << DESIGN_BITS) | entry.paint.ordinal();
            decor[i / 4] = (byte) appearance;
            customized |= appearance != 0;
            // The original style and face occupy five bits. Old records have option zero.
            bytes[i++] = (byte)((entry.option << 5) | (entry.style.ordinal() * Face.values().length + entry.face.ordinal()));
            bytes[i++] = (byte)entry.x;
            bytes[i++] = (byte)entry.y;
            bytes[i++] = (byte)entry.z;
        }
        var encoder = Base64.getUrlEncoder().withoutPadding();
        String base = encoder.encodeToString(bytes);
        return customized ? base + "." + encoder.encodeToString(decor) : base;
    }

    public static List<Placement> decode(String value) {
        if (value.length() > 49 || !value.matches("[A-Za-z0-9_-]{0,38}(\\.[A-Za-z0-9_-]{2,10})?")) return List.of();
        try {
            int split = value.indexOf('.');
            var decoder = Base64.getUrlDecoder();
            byte[] bytes = decoder.decode(split < 0 ? value : value.substring(0, split));
            if (bytes.length > LIMIT * 4 || bytes.length % 4 != 0) return List.of();
            byte[] decor = split < 0 ? new byte[bytes.length / 4] : decoder.decode(value.substring(split + 1));
            if (decor.length != bytes.length / 4) return List.of();
            var items = new ArrayList<Placement>(bytes.length / 4);
            var faces = Face.values();
            var styles = Style.values();
            for (int i = 0; i < bytes.length; i += 4) {
                int type = bytes[i] & 31;
                if (type >= faces.length * styles.length) return List.of();
                var style = styles[type / faces.length];
                int appearance = decor[i / 4] & 255;
                int variant = appearance >>> DESIGN_BITS;
                int paint = appearance & DESIGN_MASK;
                // Future designs still have a valid base model on an older client.
                if (Design.of(style, variant) == null) variant = 0;
                var pigment = style.paintable() && paint < Paint.PALETTE.size() ? Paint.PALETTE.get(paint) : Paint.ORIGINAL;
                var item = new Placement(style, faces[type % faces.length],
                        bytes[i + 1] & 255, bytes[i + 2] & 255, bytes[i + 3] & 255, (bytes[i] & 255) >>> 5,
                        variant, pigment);
                if (item.style.attachesTo(item.face)) items.add(item);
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

        boolean contains(Vector3f point, Vector3f normal) {
            return insideEdge(a, b, point, normal) && insideEdge(b, c, point, normal)
                    && insideEdge(c, d, point, normal) && insideEdge(d, a, point, normal);
        }

        private static boolean insideEdge(Vector3f a, Vector3f b, Vector3f point, Vector3f normal) {
            float dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
            float x = point.x - a.x, y = point.y - a.y, z = point.z - a.z;
            return normal.x * (dy * z - dz * y) + normal.y * (dz * x - dx * z)
                    + normal.z * (dx * y - dy * x) >= -.000001f;
        }
    }

    private enum Motif {
        ORIGINAL(new float[0]),
        STAR(radial(10, i -> i % 2 == 0 ? 1 : .53)),
        FLOWER(radial(24, i -> .84 + .16 * Math.cos(i * Math.TAU / 4))),
        PLANET(radial(16, i -> .82)),
        PAW(radial(16, i -> .86)),
        HEART(.74f, 0, .95f, .46f, .65f, .79f, .28f, .81f, 0, .48f, -.28f, .81f,
                -.65f, .79f, -.95f, .46f, -.74f, 0, 0, -.91f),
        BOLT(.95f, .28f, .19f, .24f, .64f, .96f, -.25f, .92f, -.91f, -.22f, -.13f, -.23f, -.43f, -.96f),
        CAT(.95f, -.25f, .86f, .89f, .57f, .94f, .27f, .51f, -.27f, .51f, -.57f, .94f, -.86f, .89f,
                -.95f, -.25f, -.70f, -.66f, -.35f, -.83f, .35f, -.83f, .70f, -.66f),
        MUSHROOM(.55f, -.86f, .47f, -.20f, 1, -.12f, .85f, .45f, .50f, .79f,
                -.50f, .79f, -.85f, .45f, -1, -.12f, -.47f, -.20f, -.55f, -.86f),
        TILE(.89f, -.67f, .89f, .67f, .67f, .89f, -.67f, .89f, -.89f, .67f, -.89f, -.67f,
                -.67f, -.89f, .67f, -.89f),
        MELON_SLICE(.08f, .84f, 0, .90f, -.08f, .84f, -.85f, -.24f, -.89f, -.37f,
                -.77f, -.53f, -.61f, -.68f, -.42f, -.80f, -.21f, -.86f, 0, -.88f,
                .21f, -.86f, .42f, -.80f, .61f, -.68f, .77f, -.53f, .89f, -.37f, .85f, -.24f),
        MELON_POP(.30f, .90f, -.30f, .90f, -.49f, .80f, -.59f, .63f, -.61f, -.30f,
                -.55f, -.43f, -.21f, -.45f, -.21f, -.86f, -.15f, -.97f, -.05f, -1,
                .05f, -1, .15f, -.97f, .21f, -.86f, .21f, -.45f, .55f, -.43f,
                .61f, -.30f, .59f, .63f, .49f, .80f),
        MELON_BLOCK();

        final float[] outline;

        Motif(float... outline) { this.outline = outline; }

        private static float[] radial(int sides, java.util.function.IntToDoubleFunction radius) {
            float[] points = new float[sides * 2];
            for (int i = 0; i < sides; i++) {
                double angle = Math.PI / 2 + i * Math.TAU / sides;
                points[i * 2] = (float) (Math.cos(angle) * radius.applyAsDouble(i));
                points[i * 2 + 1] = (float) (Math.sin(angle) * radius.applyAsDouble(i));
            }
            return points;
        }
    }

    public static List<Quad> geometry(List<Placement> placements, float swing, float sway, Vector3f viewer, long now) {
        return geometry(placements, swing, sway, viewer, new Vector3f(0, -1, 0), now);
    }

    static List<Quad> geometry(List<Placement> placements, float swing, float sway,
                               Vector3f viewer, Vector3f down, long now) {
        return geometry(placements, swing, sway, 0, viewer, down, now);
    }

    public static List<Quad> geometry(List<Placement> placements, float swing, float sway, float lift,
                                      Vector3f viewer, Vector3f down, long now) {
        return mesh(placements, swing, sway, lift, viewer, down, now).quads();
    }

    public enum PendantItem {
        MELON(.122f), SLICE(.170f);

        private final float scale;

        PendantItem(float scale) { this.scale = scale; }

        public ItemStack stack() { return new ItemStack(this == MELON ? Items.MELON : Items.MELON_SLICE); }
    }

    public record Pendant(PendantItem item, Vector3f center, Vector3f right, Vector3f up, Vector3f front) {
        public float scale() { return item.scale; }

        Vector3f position(Vector3f point) {
            return center.fma(point.x * scale(), right, new Vector3f()).fma(point.y * scale(), up)
                    .fma(point.z * scale(), front);
        }
    }

    public record Mesh(List<Quad> quads, List<Pendant> pendants) {}

    public static Mesh mesh(List<Placement> placements, float swing, float sway, float lift,
                            Vector3f viewer, Vector3f down, long now) {
        var quads = new ArrayList<Quad>();
        var pendants = new ArrayList<Pendant>();
        for (var entry : placements) {
            if (!entry.style.attachesTo(entry.face)) continue;
            Vector3f normal = entry.face.normal();
            Vector3f anchor = entry.point().fma(.006f, normal);
            Vector3f up = entry.face.up();
            if (entry.style.options == 8) up.rotateAxis(entry.option * (float)Math.PI / 4, normal.x, normal.y, normal.z);
            Vector3f right = up.cross(normal, new Vector3f());
            Design design = entry.design();
            switch (entry.style) {
                case STICKER, HOLOGRAPHIC, RESIN -> {
                    if (design.motif != Motif.ORIGINAL) decal(quads, anchor, right, up, normal, viewer, design, now);
                    else switch (entry.style) {
                        case STICKER -> vinyl(quads, anchor, right, up, normal);
                        case HOLOGRAPHIC -> hologram(quads, anchor, right, up, normal, viewer, now);
                        case RESIN -> resin(quads, anchor, right, up, normal, viewer);
                        default -> throw new IllegalStateException();
                    }
                }
                case CHARM -> charm(quads, pendants, anchor, normal, down, swing, sway, lift, entry);
                case POPSOCKET -> popsocket(quads, anchor, right, up, normal, entry);
            }
        }
        return new Mesh(quads, pendants);
    }

    private static void vinyl(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up, Vector3f normal) {
        roundTier(mesh, anchor, right, up, normal, .071f, 0, .071f, .0003f, 0xffffe7ce, true);
        var ink = anchor.fma(.0005f, normal, new Vector3f());
        roundTier(mesh, ink, right, up, normal, .061f, 0, .061f, .0002f, 0xffe87859, true);
        var shine = ink.fma(.00035f, normal, new Vector3f());
        plate(mesh, shine, right, up, .040f, .013f, 0xffffefcf);
        plate(mesh, shine.fma(.0001f, normal, new Vector3f()), right, up, .013f, .046f, 0xffffefcf);
        plate(mesh, shine.fma(.032f, right, new Vector3f()).fma(.027f, up), right, up, .008f, .008f, 0xffffd7a3);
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

    private static void decal(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up, Vector3f normal,
                              Vector3f viewer, Design design, long now) {
        float angle = normal.dot(viewer) * .27f + viewer.dot(right) * .18f;
        float phase = (now % 5_000_000_000L) / 5_000_000_000f;
        int color = design.color;
        float height = switch (design.style) {
            case STICKER -> .002f;
            case HOLOGRAPHIC -> .011f;
            default -> .031f;
        };
        if (design.style == Style.STICKER) {
            sculpt(mesh, anchor, right, up, normal, design.motif, .076f, .0006f, .97f, 0xfffff2de, 0xfffff2de);
            anchor = anchor.fma(.0007f, normal, new Vector3f());
        } else if (design.style == Style.HOLOGRAPHIC) {
            int sheen = java.awt.Color.HSBtoRGB(phase + angle + design.variant * .12f, .50f, 1);
            color = design.motif == Motif.MELON_SLICE ? ARGB.srgbLerp(.36f, color, sheen) : sheen;
        }
        float bevel = design.style == Style.RESIN ? .76f : .91f;
        int shellColor = design.motif == Motif.MELON_SLICE ? MELON_RIND : color;
        sculpt(mesh, anchor, right, up, normal, design.motif, .069f, height, bevel, shade(shellColor, 3), shellColor);
        var face = anchor.fma(height + .0007f, normal, new Vector3f());
        float inkSize = switch (design.motif) {
            case MELON_SLICE, MELON_POP -> .069f * bevel;
            default -> .064f;
        };
        details(mesh, face, right, up, normal, design.motif, inkSize, color);
        if (design.style == Style.RESIN) {
            float offset = Math.clamp(viewer.dot(right) * .032f, -.014f, .014f);
            plate(mesh, face.fma(offset, right, new Vector3f()).fma(.018f, up).fma(.001f, normal),
                    right, up, .020f, .005f, 0xcaffffff);
        } else if (design.style == Style.HOLOGRAPHIC) {
            for (int i = 0; i < 6; i++) {
                double turn = i * 2.399963;
                var spot = ring(face, right, up, normal, turn, .012f + i * .003f, .003f);
                float glow = (float) Math.max(0, Math.sin((phase * 2 + angle) * Math.TAU + turn));
                int sparkle = (100 + Math.round(155 * glow)) << 24 | 0x00fff7f9;
                plate(mesh, spot, right, up, .004f + .007f * glow, .0016f, sparkle);
                plate(mesh, spot.fma(.0001f, normal, new Vector3f()), right, up, .0016f, .004f + .007f * glow, sparkle);
            }
        }
    }

    private static void sculpt(List<Quad> mesh, Vector3f center, Vector3f right, Vector3f up, Vector3f normal,
                               Motif motif, float size, float height, float bevel, int edge, int color) {
        var crown = center.fma(height, normal, new Vector3f());
        float[] points = motif.outline;
        for (int i = 0; i < points.length; i += 2) {
            int j = (i + 2) % points.length;
            var a = center.fma(points[i] * size, right, new Vector3f()).fma(points[i + 1] * size, up);
            var b = center.fma(points[j] * size, right, new Vector3f()).fma(points[j + 1] * size, up);
            var c = crown.fma(points[i] * size * bevel, right, new Vector3f()).fma(points[i + 1] * size * bevel, up);
            var d = crown.fma(points[j] * size * bevel, right, new Vector3f()).fma(points[j + 1] * size * bevel, up);
            int tone = Math.round((1 + points[i] * .6f - points[i + 1] * .3f) * 2);
            mesh.add(new Quad(a, b, d, c, shade(edge, tone)));
            mesh.add(new Quad(c, d, crown, crown, color));
        }
    }

    private static void details(List<Quad> mesh, Vector3f face, Vector3f right, Vector3f up, Vector3f normal,
                                Motif motif, float size, int color) {
        int light = highlight(color);
        int ink = 0xff332842;
        switch (motif) {
            case CAT -> {
                for (int side : new int[]{-1, 1}) {
                    dot(mesh, face, right, up, size, side * .32f, .08f, .075f, ink);
                    dot(mesh, face, right, up, size, side * .51f, -.11f, .101f, light);
                    dot(mesh, face, right, up, size, side * .58f, .58f, .12f, light);
                }
                dot(mesh, face, right, up, size, 0, -.19f, .10f, ink);
            }
            case MUSHROOM -> {
                dot(mesh, face, right, up, size, -.42f, .24f, .15f, 0xfffff4d6);
                dot(mesh, face, right, up, size, .26f, .34f, .17f, 0xfffff4d6);
                dot(mesh, face, right, up, size, 0, -.58f, .23f, 0xffffd4a3);
            }
            case PAW -> {
                dot(mesh, face, right, up, size, 0, -.21f, .31f, light);
                for (int i = -1; i <= 1; i++) dot(mesh, face, right, up, size, i * .42f, .41f - .11f * Math.abs(i), .16f, light);
            }
            case PLANET -> {
                var tilted = right.lerp(up, .32f, new Vector3f()).normalize();
                var across = normal.cross(tilted, new Vector3f());
                for (int i = 0; i < 16; i++) {
                    double a = i * Math.TAU / 16, b = (i + 1) * Math.TAU / 16;
                    var p = face.fma((float) Math.cos(a) * size * 1.18f, tilted, new Vector3f())
                            .fma((float) Math.sin(a) * size * .29f, across);
                    var q = face.fma((float) Math.cos(b) * size * 1.18f, tilted, new Vector3f())
                            .fma((float) Math.sin(b) * size * .29f, across);
                    rod(mesh, p, q, size * .071f, i < 8 ? shade(color, 5) : light);
                }
            }
            case FLOWER -> dot(mesh, face, right, up, size, 0, 0, .31f, 0xffffd978);
            case TILE -> {
                dot(mesh, face, right, up, size, -.36f, .36f, .118f, light);
                dot(mesh, face, right, up, size, 0, 0, .118f, light);
                dot(mesh, face, right, up, size, .36f, -.36f, .118f, light);
            }
            case STAR -> plate(mesh, face, right, up, size * .22f, size * .34f, light);
            case HEART -> dot(mesh, face, right, up, size, -.42f, .45f, .12f, light);
            case BOLT -> plate(mesh, face.fma(size * .12f, up, new Vector3f()), right, up, size * .095f, size * .23f, light);
            case MELON_SLICE -> melonSlicePrint(mesh, face, right, up, normal, size, color);
            case MELON_POP -> melonPopPrint(mesh, face, right, up, normal, size);
            default -> {}
        }
    }

    private static void melonSlicePrint(List<Quad> mesh, Vector3f face, Vector3f right, Vector3f up,
                                        Vector3f normal, float size, int flesh) {
        var pith = face.fma(size * .035f, up, new Vector3f());
        print(mesh, Motif.MELON_SLICE, pith, right, up, size * .91f, MELON_PITH);
        var red = pith.fma(.001f, normal, new Vector3f()).fma(size * .046f, up);
        print(mesh, Motif.MELON_SLICE, red, right, up, size * .81f, flesh);
        var ink = face.fma(.002f, normal, new Vector3f());
        seed(mesh, ink, right, up, size, -.38f, -.21f);
        seed(mesh, ink, right, up, size, -.13f, -.35f);
        seed(mesh, ink, right, up, size, .19f, -.32f);
        seed(mesh, ink, right, up, size, .41f, -.18f);
        seed(mesh, ink, right, up, size, .03f, .19f);
    }

    private static void melonPopPrint(List<Quad> mesh, Vector3f face, Vector3f right, Vector3f up,
                                      Vector3f normal, float size) {
        faceRect(mesh, face, right, up, size, -.16f, -.89f, .16f, -.37f, 0xfff1ba79);
        faceRect(mesh, face, right, up, size, -.49f, -.37f, .49f, -.23f, MELON_RIND);
        faceRect(mesh, face, right, up, size, -.55f, -.23f, .55f, -.11f, MELON_PITH);
        var ink = face.fma(.001f, normal, new Vector3f());
        seed(mesh, ink, right, up, size, -.25f, .35f);
        seed(mesh, ink, right, up, size, .22f, .43f);
        seed(mesh, ink, right, up, size, .04f, .07f);
        plate(mesh, onFace(ink, right, up, -.34f * size, .66f * size), right, up, .14f * size, .05f * size, 0xffffe2ce);
    }

    private static void print(List<Quad> mesh, Motif motif, Vector3f center, Vector3f right, Vector3f up,
                              float size, int color) {
        float[] points = motif.outline;
        for (int i = 0; i < points.length; i += 2) {
            int next = (i + 2) % points.length;
            var a = onFace(center, right, up, points[i] * size, points[i + 1] * size);
            var b = onFace(center, right, up, points[next] * size, points[next + 1] * size);
            mesh.add(new Quad(a, b, center, center, color));
        }
    }

    private static void seed(List<Quad> mesh, Vector3f face, Vector3f right, Vector3f up, float size, float x, float y) {
        var center = onFace(face, right, up, x * size, y * size);
        mesh.add(new Quad(onFace(center, right, up, -.025f * size, .090f * size),
                onFace(center, right, up, -.057f * size, -.025f * size),
                onFace(center, right, up, .025f * size, -.083f * size),
                onFace(center, right, up, .062f * size, -.030f * size), MELON_SEED));
    }

    private static Vector3f onFace(Vector3f origin, Vector3f right, Vector3f up, float x, float y) {
        return origin.fma(x, right, new Vector3f()).fma(y, up);
    }

    private static void faceRect(List<Quad> mesh, Vector3f face, Vector3f right, Vector3f up, float size,
                                 float x0, float y0, float x1, float y1, int color) {
        mesh.add(new Quad(onFace(face, right, up, x0 * size, y0 * size), onFace(face, right, up, x1 * size, y0 * size),
                onFace(face, right, up, x1 * size, y1 * size), onFace(face, right, up, x0 * size, y1 * size), color));
    }
    private static void dot(List<Quad> mesh, Vector3f center, Vector3f right, Vector3f up, float scale,
                            float x, float y, float radius, int color) {
        var point = center.fma(scale * x, right, new Vector3f()).fma(scale * y, up);
        float size = scale * radius;
        for (int i = 0; i < 8; i++) {
            double a = i * Math.TAU / 8, b = (i + 1) * Math.TAU / 8;
            var p = point.fma((float) Math.cos(a) * size, right, new Vector3f()).fma((float) Math.sin(a) * size, up);
            var q = point.fma((float) Math.cos(b) * size, right, new Vector3f()).fma((float) Math.sin(b) * size, up);
            mesh.add(new Quad(p, q, point, point, color));
        }
    }

    private static int highlight(int color) {
        return 0xff000000 | ((255 + (color >> 16 & 255)) / 2) << 16
                | ((255 + (color >> 8 & 255)) / 2) << 8 | (255 + (color & 255)) / 2;
    }

    public static float charmRadius(Placement placement) {
        // Include the mounting pin, ring and crystal beyond the stretched cord.
        float pendantReach = switch (placement.design().motif) {
            case MELON_BLOCK, MELON_SLICE -> .19f;
            default -> .17f;
        };
        return cordLength(placement.option) + pendantReach;
    }

    private static float cordLength(int option) {
        return switch (option) {
            case 1 -> .112f;
            case 2 -> .242f;
            default -> .174f;
        };
    }

    private static void charm(List<Quad> mesh, List<Pendant> pendants, Vector3f anchor, Vector3f normal, Vector3f down,
                              float swing, float sway, float lift, Placement placement) {
        var design = placement.design();
        var item = switch (design) {
            case CHARM_MELON_BLOCK -> PendantItem.MELON;
            case CHARM_MELON_SLICE -> PendantItem.SLICE;
            default -> null;
        };
        var cord = item == null ? Paint.ORIGINAL : placement.paint;
        Vector3f pin = anchor.fma(.025f, normal, new Vector3f());
        rod(mesh, anchor, pin, .014f, 0xffac9068);
        Vector3f direction = new Vector3f(down).add(swing, 0, sway);
        if (direction.lengthSquared() < .001f) direction.set(down);
        direction.normalize();
        float length = cordLength(placement.option);
        if (normal.y > .5f && direction.y < 0) {
            // The top rim guides the string around the back of the handset.
            var edge = new Vector3f(pin.x, pin.y, Math.max(pin.z + .015f, .136f));
            rod(mesh, pin, edge, .008f, cord.tint(0xffdebc94));
            pin = edge;
            direction.z = Math.max(direction.z, .08f);
        } else {
            // The phone's surface prevents the charm from swinging through the body.
            float inward = direction.dot(normal);
            if (inward < .05f) direction.fma(.05f - inward, normal);
        }
        direction.normalize();
        float reach = length * (1 - .75f * Math.max(lift, 0));
        Vector3f end = pin.fma(reach, direction, new Vector3f());
        var last = pin;
        for (int i = 1; i <= 4; i++) {
            float t = i / 4f;
            var next = pin.lerp(end, t, new Vector3f()).fma(4 * t * (1 - t) * (.009f + length * .50f * lift), normal);
            int thread = cord.tint(i % 2 == 0 ? 0xffd7b687 : 0xffeed3ae);
            rod(mesh, last, next, .008f, i % 2 == 0 && cord != Paint.ORIGINAL ? shade(thread, 1) : thread);
            last = next;
        }
        Vector3f reference = Math.abs(direction.z) > .9f ? new Vector3f(0, 1, 0) : new Vector3f(0, 0, 1);
        Vector3f right = reference.cross(direction).normalize();
        Vector3f up = direction.negate(new Vector3f());
        right.rotateAxis(sway * .65f, direction.x, direction.y, direction.z);
        Vector3f front = right.cross(up, new Vector3f()).normalize();
        var loop = end.fma(.013f, direction, new Vector3f());
        for (int i = 0; i < 8; i++) {
            var a = ring(loop, right, up, front, i * Math.TAU / 8, .014f, 0);
            var b = ring(loop, right, up, front, (i + 1) * Math.TAU / 8, .014f, 0);
            rod(mesh, a, b, .006f, 0xffffcd86);
        }
        var gem = end.fma(.079f, direction, new Vector3f());
        if (item != null) {
            pendants.add(new Pendant(item, gem, right, up, front));
            return;
        }
        int color = placement.paint.tint(design.color);
        for (int side : new int[]{1, -1}) {
            var outward = front.mul(side, new Vector3f());
            var across = right.mul(side, new Vector3f());
            if (design.motif == Motif.ORIGINAL) {
                roundTier(mesh, gem, across, up, outward, .053f, 0, .035f, .028f, color, true);
                var cap = gem.fma(.029f, outward, new Vector3f()).fma(.009f, up);
                plate(mesh, cap, across, up, .016f, .016f, placement.paint == Paint.ORIGINAL ? 0xffa4ffe2 : highlight(color));
            } else {
                float depth = design.motif == Motif.TILE ? .038f : .025f;
                sculpt(mesh, gem, across, up, outward, design.motif, .069f, depth, .83f, shade(color, 3), color);
                var cap = gem.fma(depth + .001f, outward, new Vector3f());
                details(mesh, cap, across, up, outward, design.motif, .059f, color);
            }
        }
    }

    private static void popsocket(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up,
                                  Vector3f normal, Placement placement) {
        float neck = placement.option == 1 ? .066f : .014f;
        Design design = placement.design();
        int color = placement.paint.tint(design.color);
        roundTier(mesh, anchor, right, up, normal, .096f, 0, .093f, .010f, 0xff252c3b, false);
        roundTier(mesh, anchor, right, up, normal, .084f, .010f, .047f, neck, 0xff434b60, false);
        if (design.motif == Motif.ORIGINAL) {
            boolean standard = placement.paint == Paint.ORIGINAL;
            roundTier(mesh, anchor, right, up, normal, .047f, neck, .089f, neck + .020f,
                    standard ? 0xff6d7fab : shade(color, 4), false);
            roundTier(mesh, anchor, right, up, normal, .089f, neck + .020f, .077f, neck + .029f, color, true);
            plate(mesh, anchor.fma(neck + .030f, normal, new Vector3f()), right, up, .035f, .035f,
                    standard ? 0xff51628d : shade(color, 6));
            plate(mesh, anchor.fma(neck + .031f, normal, new Vector3f()), right, up, .020f, .020f,
                    standard ? 0xffb5cafa : highlight(color));
        } else {
            var cap = anchor.fma(neck, normal, new Vector3f());
            sculpt(mesh, cap, right, up, normal, design.motif, .104f, .025f, .92f, shade(color, 4), color);
            details(mesh, cap.fma(.026f, normal, new Vector3f()), right, up, normal, design.motif, .098f, color);
        }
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
        public float lift;
        private float sideVelocity;
        private float frontVelocity;
        private float liftVelocity;

        public void step(float sideAcceleration, float frontAcceleration, float dt) {
            step(sideAcceleration, frontAcceleration, 0, dt);
        }

        public void step(float sideAcceleration, float frontAcceleration, float verticalDrive, float dt) {
            dt = Math.clamp(dt, 0f, .05f);
            sideVelocity += (-42 * swing - 5.3f * sideVelocity + Math.clamp(sideAcceleration, -23, 23) * 2) * dt;
            frontVelocity += (-42 * sway - 5.3f * frontVelocity + Math.clamp(frontAcceleration, -23, 23) * 2) * dt;
            liftVelocity += (-64 * lift - 8 * liftVelocity + Math.clamp(verticalDrive, -16, 20) * 4) * dt;
            swing = Math.clamp(swing + sideVelocity * dt, -1.05f, 1.05f);
            sway = Math.clamp(sway + frontVelocity * dt, -1.05f, 1.05f);
            lift = Math.clamp(lift + liftVelocity * dt, -.10f, .65f);
        }

        public void impact(float strength) {
            liftVelocity += Math.clamp(strength, -3, 6.5f);
        }

        public void impulse(float side, float front, float vertical) {
            sideVelocity += Math.clamp(side, -6, 6);
            frontVelocity += Math.clamp(front, -6, 6);
            impact(vertical);
        }
    }

    /** Drives the cord from the acceleration and braking of the handset hinge. */
    public static final class Hinge {
        private boolean open;
        private float travel, speed;

        public void reset(boolean open) {
            this.open = open;
            travel = open ? 1 : 0;
            speed = 0;
        }

        public void target(boolean open) { this.open = open; }
        public boolean moving() { return travel != (open ? 1 : 0) || speed != 0; }
        public float speed() { return speed; }

        public void step(Pendulum cord, boolean flip, float dt) {
            dt = Math.clamp(dt, 0, .05f);
            if (dt == 0 || !moving()) return;
            float previous = PhoneFold.hingeEase(travel);
            float distance = dt * 1000 / PhoneFold.HINGE_DURATION_MS;
            travel = Math.clamp(travel + (open ? distance : -distance), 0, 1);
            float velocity = (PhoneFold.hingeEase(travel) - previous) / dt;
            float acceleration = velocity - speed;
            speed = velocity;
            cord.impulse(flip ? .35f * acceleration : 1.65f * acceleration,
                    flip ? 1.7f * acceleration : .72f * acceleration, 1.1f * acceleration);
        }
    }

    private PhoneAccessories() {}
}
