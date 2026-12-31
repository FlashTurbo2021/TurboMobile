package com.createfly.vaporworks.client;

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
        VINYL_MELON_BLOCK(Style.STICKER, 9, "Блок арбуза", Motif.MELON_BLOCK, 0xff82bb4e),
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
        GRIP_STAR(Style.POPSOCKET, 4, "Звезда", Motif.STAR, 0xffffbc67),
        VINYL_RIDGE(Style.STICKER, 10, "Горный перевал", Motif.RIDGE, 0xff547fb4),
        VINYL_WAVE(Style.STICKER, 11, "Морская волна", Motif.WAVE, 0xff3eaebc),
        VINYL_GAMEPAD(Style.STICKER, 12, "Геймпад", Motif.GAMEPAD, 0xff7466cf),
        VINYL_GHOST(Style.STICKER, 13, "Привидение", Motif.GHOST, 0xffa4a2ef),
        RESIN_CLOUD(Style.RESIN, 6, "Воздушное облако", Motif.CLOUD, 0xff97c6f4),
        RESIN_GHOST(Style.RESIN, 7, "Сахарное привидение", Motif.GHOST, 0xffc7a6eb),
        RESIN_SHELL(Style.RESIN, 8, "Ракушка", Motif.SHELL, 0xffecaaa1),
        RESIN_BUTTERFLY(Style.RESIN, 9, "Бабочка в смоле", Motif.BUTTERFLY, 0xffd881bd),
        FOIL_COMPASS(Style.HOLOGRAPHIC, 6, "Северное сияние", Motif.COMPASS, 0xff5d96f0),
        FOIL_BUTTERFLY(Style.HOLOGRAPHIC, 7, "Призма", Motif.BUTTERFLY, 0xff9aa8ff),
        FOIL_WAVE(Style.HOLOGRAPHIC, 8, "Перелив волны", Motif.WAVE, 0xff53cfc4),
        FOIL_ROCKET(Style.HOLOGRAPHIC, 9, "Космический след", Motif.ROCKET, 0xffef79b4),
        CHARM_ROCKET(Style.CHARM, 8, "Ракета", Motif.ROCKET, 0xffe5695e),
        CHARM_GHOST(Style.CHARM, 9, "Бу", Motif.GHOST, 0xffdfd1f6),
        CHARM_GAMEPAD(Style.CHARM, 10, "Мини-геймпад", Motif.GAMEPAD, 0xff373f63),
        CHARM_SHELL(Style.CHARM, 11, "Морская ракушка", Motif.SHELL, 0xfff1b59c),
        CHARM_COMPASS(Style.CHARM, 12, "Компас", Motif.COMPASS, 0xffcd9250),
        GRIP_CLOUD(Style.POPSOCKET, 5, "Облако", Motif.CLOUD, 0xff9fc2f3),
        GRIP_GAMEPAD(Style.POPSOCKET, 6, "Джойпад", Motif.GAMEPAD, 0xff7a94ac),
        GRIP_COMPASS(Style.POPSOCKET, 7, "Роза ветров", Motif.COMPASS, 0xff529f95),
        GRIP_SHELL(Style.POPSOCKET, 8, "Перламутр", Motif.SHELL, 0xffeaaba4),
        GRIP_MELON(Style.POPSOCKET, 9, "Арбузный попсокет", Motif.MELON_GRIP, 0xffed6465);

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

        boolean paintable() { return style == Style.CHARM || motif.vanillaItem() == null; }
    }

    public enum Paint {
        ORIGINAL("Цвет модели", 0), PEARL("Жемчужный", 0xffe1e9f4), GRAPHITE("Графит", 0xff626b80),
        CORAL("Коралловый", 0xffef655b), PEACH("Персиковый", 0xffffa565), GOLD("Золотой", 0xffffcc5f),
        LIME("Лаймовый", 0xffaada70), MINT("Мятный", 0xff58d6ae), AQUA("Бирюзовый", 0xff47cbdf),
        BLUE("Синий", 0xff6694fa), LILAC("Сиреневый", 0xffa381ee), PINK("Розовый", 0xffed81b1),
        MIDNIGHT("Ночной", 0xff27293d), PLUM("Сливовый", 0xff8e446e), COPPER("Медный", 0xffc27853),
        FOREST("Хвойный", 0xff3d806c);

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
                    || paint == null || (!Design.of(style, variant).paintable() && paint != Paint.ORIGINAL)) {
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
            return adjustOption(1);
        }

        Placement adjustOption(int step) {
            return new Placement(style, face, x, y, z, Math.floorMod(option + step, style.options), variant, paint);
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
                    case MELON_SLICE, MELON_BLOCK -> .079f;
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
                var pigment = Design.of(style, variant).paintable() && paint < Paint.PALETTE.size()
                        ? Paint.PALETTE.get(paint) : Paint.ORIGINAL;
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
        RIDGE(.97f, -.47f, .37f, .59f, .04f, .33f, -.38f, .85f, -.97f, -.47f, -.59f, -.68f, .59f, -.68f),
        WAVE(.98f, -.39f, .81f, -.05f, .42f, -.12f, .20f, .13f, .34f, .49f, .67f, .49f,
                .39f, .80f, -.06f, .80f, -.51f, .51f, -.89f, -.09f, -.95f, -.46f, .07f, -.64f),
        GAMEPAD(.99f, -.48f, .91f, .19f, .64f, .56f, -.64f, .56f, -.91f, .19f, -.99f, -.48f,
                -.80f, -.65f, -.37f, -.33f, .37f, -.33f, .80f, -.65f),
        GHOST(.79f, -.67f, .77f, .30f, .59f, .69f, .29f, .89f, -.29f, .89f, -.59f, .69f, -.77f, .30f,
                -.79f, -.67f, -.49f, -.85f, -.24f, -.62f, 0, -.85f, .24f, -.62f, .49f, -.85f),
        CLOUD(.96f, -.27f, .96f, .03f, .77f, .27f, .48f, .29f, .37f, .59f, .07f, .73f,
                -.29f, .62f, -.51f, .32f, -.78f, .29f, -.95f, .08f, -.95f, -.27f, -.71f, -.47f, .71f, -.47f),
        SHELL(radial(28, i -> .86 + .10 * Math.cos(i * Math.TAU / 4))),
        COMPASS(radial(16, i -> i % 4 == 0 ? 1 : i % 2 == 0 ? .62 : .46)),
        MELON_GRIP(),
        ROCKET(.81f, -.78f, .74f, -.24f, .40f, .06f, .35f, .50f, 0, .98f, -.35f, .50f, -.40f, .06f,
                -.74f, -.24f, -.81f, -.78f, -.32f, -.62f, 0, -.98f, .32f, -.62f),
        BUTTERFLY(.87f, -.49f, .65f, .02f, .99f, .54f, .73f, .86f, .38f, .80f, 0, .36f,
                -.38f, .80f, -.73f, .86f, -.99f, .54f, -.65f, .02f, -.87f, -.49f, -.54f, -.76f,
                0, -.34f, .54f, -.76f),
        MELON_SLICE(),
        MELON_BLOCK();

        final float[] outline;

        Motif(float... outline) { this.outline = outline; }

        VanillaItem vanillaItem() {
            return switch (this) {
                case MELON_BLOCK -> VanillaItem.MELON;
                case MELON_SLICE -> VanillaItem.SLICE;
                default -> null;
            };
        }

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

    public enum VanillaItem {
        MELON(.122f, .110f, 1), SLICE(.170f, .140f, 1f / 16);

        private final float charmScale;
        private final float stickerScale;
        private final float modelDepth;

        VanillaItem(float charmScale, float stickerScale, float modelDepth) {
            this.charmScale = charmScale;
            this.stickerScale = stickerScale;
            this.modelDepth = modelDepth;
        }

        public ItemStack stack() { return new ItemStack(this == MELON ? Items.MELON : Items.MELON_SLICE); }
    }

    public record ItemAttachment(VanillaItem item, Vector3f center, Vector3f right, Vector3f up, Vector3f front,
                                 float size, float depthScale) {
        Vector3f position(Vector3f point) {
            return center.fma(point.x * size, right, new Vector3f()).fma(point.y * size, up)
                    .fma(point.z * depthScale, front);
        }
    }

    public record Mesh(List<Quad> quads, List<ItemAttachment> items) {}

    public static Mesh mesh(List<Placement> placements, float swing, float sway, float lift,
                            Vector3f viewer, Vector3f down, long now) {
        var quads = new ArrayList<Quad>();
        var items = new ArrayList<ItemAttachment>();
        for (var entry : placements) {
            if (!entry.style.attachesTo(entry.face)) continue;
            Vector3f normal = entry.face.normal();
            Vector3f anchor = entry.point().fma(.006f, normal);
            Vector3f up = entry.face.up();
            if (entry.style.options == 8) up.rotateAxis(entry.option * (float)Math.PI / 4, normal.x, normal.y, normal.z);
            Vector3f right = up.cross(normal, new Vector3f());
            Design design = entry.design();
            VanillaItem item = design.motif.vanillaItem();
            switch (entry.style) {
                case STICKER, HOLOGRAPHIC, RESIN -> {
                    if (item != null) melonSticker(quads, items, item, entry.style, anchor, right, up, normal, viewer, now);
                    else if (design.motif != Motif.ORIGINAL) decal(quads, anchor, right, up, normal, viewer, entry, now);
                    else switch (entry.style) {
                        case STICKER -> vinyl(quads, anchor, right, up, normal, entry.paint.tint(design.color));
                        case HOLOGRAPHIC -> hologram(quads, anchor, right, up, normal, viewer, entry.paint, now);
                        case RESIN -> resin(quads, anchor, right, up, normal, viewer, entry.paint.tint(design.color));
                        default -> throw new IllegalStateException();
                    }
                }
                case CHARM -> charm(quads, items, anchor, normal, down, swing, sway, lift, entry);
                case POPSOCKET -> popsocket(quads, anchor, right, up, normal, entry);
            }
        }
        return new Mesh(quads, items);
    }

    private static void melonSticker(List<Quad> quads, List<ItemAttachment> items, VanillaItem item, Style style,
                                     Vector3f anchor, Vector3f right, Vector3f up, Vector3f normal,
                                     Vector3f viewer, long now) {
        float thickness = switch (style) {
            case STICKER -> .001f;
            case HOLOGRAPHIC -> .004f;
            case RESIN -> .026f;
            default -> throw new IllegalArgumentException("Expected a sticker style");
        };
        var center = anchor.fma(thickness / 2, normal, new Vector3f());
        items.add(new ItemAttachment(item, center, right, up, normal, item.stickerScale, thickness / item.modelDepth));

        var face = anchor.fma(thickness + .001f, normal, new Vector3f());
        if (style == Style.RESIN) {
            float shift = Math.clamp(viewer.dot(right) * .022f, -.010f, .010f);
            var gloss = face.fma(.021f + shift, right, new Vector3f()).fma(.012f, up);
            plate(quads, gloss, right, up, .018f, .004f, 0xcaffffff);
        } else if (style == Style.HOLOGRAPHIC) {
            float phase = (now % 5_000_000_000L) / 5_000_000_000f
                    + normal.dot(viewer) * .27f + viewer.dot(right) * .18f;
            for (int i = 0; i < 3; i++) {
                float along = .022f * (1 - i);
                var spot = face.fma(along + .006f, right, new Vector3f()).fma(along - .004f, up);
                float pulse = Math.max(0, (float) Math.sin((phase * 2 + i * .38f) * Math.TAU));
                int color = java.awt.Color.HSBtoRGB(phase + i * .22f, .30f, 1) & 0x00ffffff;
                int sparkle = (70 + Math.round(160 * pulse)) << 24 | color;
                float size = .003f + .006f * pulse;
                plate(quads, spot, right, up, size, .0014f, sparkle);
                plate(quads, spot.fma(.0001f, normal, new Vector3f()), right, up, .0014f, size, sparkle);
            }
        }
    }

    private static void vinyl(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up, Vector3f normal, int color) {
        roundTier(mesh, anchor, right, up, normal, .071f, 0, .071f, .0003f, 0xffffe7ce, true);
        var ink = anchor.fma(.0005f, normal, new Vector3f());
        roundTier(mesh, ink, right, up, normal, .061f, 0, .061f, .0002f, color, true);
        var shine = ink.fma(.00035f, normal, new Vector3f());
        plate(mesh, shine, right, up, .040f, .013f, 0xffffefcf);
        plate(mesh, shine.fma(.0001f, normal, new Vector3f()), right, up, .013f, .046f, 0xffffefcf);
        plate(mesh, shine.fma(.032f, right, new Vector3f()).fma(.027f, up), right, up, .008f, .008f, 0xffffd7a3);
    }

    private static void hologram(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up,
                                 Vector3f normal, Vector3f viewer, Paint paint, long now) {
        float angle = normal.dot(viewer) * .27f + viewer.dot(right) * .18f;
        float phase = (now % 5_000_000_000L) / 5_000_000_000f;
        float hue = .58f + angle + phase;
        diamond(mesh, anchor, right, up, normal, .070f, .007f, foilColor(hue, .56f, paint));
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
                              Vector3f normal, Vector3f viewer, int color) {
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
            mesh.add(new Quad(edgeA, edgeB, shoulderB, shoulderA, shade(color, tone + 3)));
            mesh.add(new Quad(shoulderA, shoulderB, domeB, domeA, shade(color, tone)));
            mesh.add(new Quad(domeA, domeB, top, top, shade(highlight(color), tone / 2)));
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
                              Vector3f viewer, Placement placement, long now) {
        var design = placement.design();
        float angle = normal.dot(viewer) * .27f + viewer.dot(right) * .18f;
        float phase = (now % 5_000_000_000L) / 5_000_000_000f;
        int color = placement.paint.tint(design.color);
        float height = switch (design.style) {
            case STICKER -> .002f;
            case HOLOGRAPHIC -> .011f;
            default -> .031f;
        };
        if (design.style == Style.STICKER) {
            sculpt(mesh, anchor, right, up, normal, design.motif, .076f, .0006f, .97f, 0xfffff2de, 0xfffff2de);
            anchor = anchor.fma(.0007f, normal, new Vector3f());
        } else if (design.style == Style.HOLOGRAPHIC) {
            color = foilColor(phase + angle + design.variant * .12f, .50f, placement.paint);
        }
        float bevel = design.style == Style.RESIN ? .76f : .91f;
        sculpt(mesh, anchor, right, up, normal, design.motif, .069f, height, bevel, shade(color, 3), color);
        var face = anchor.fma(height + .0007f, normal, new Vector3f());
        details(mesh, face, right, up, normal, design.motif, .064f, color);
        if (design.style == Style.RESIN) {
            float offset = Math.clamp(viewer.dot(right) * .032f, -.014f, .014f);
            plate(mesh, face.fma(offset, right, new Vector3f()).fma(.018f, up).fma(.001f, normal),
                    right, up, .020f, .005f, 0xcaffffff);
        } else if (design.style == Style.HOLOGRAPHIC) {
            for (int i = 0; i < 6; i++) {
                double turn = i * 2.399963;
                var spot = ring(face, right, up, normal, turn, .009f + i * .0024f, .003f);
                float glow = (float) Math.max(0, Math.sin((phase * 2 + angle) * Math.TAU + turn));
                int sparkle = (100 + Math.round(155 * glow)) << 24 | 0x00fff7f9;
                plate(mesh, spot, right, up, .004f + .007f * glow, .0016f, sparkle);
                plate(mesh, spot.fma(.0001f, normal, new Vector3f()), right, up, .0016f, .004f + .007f * glow, sparkle);
            }
        }
    }

    private static int foilColor(float hue, float saturation, Paint paint) {
        int shimmer = java.awt.Color.HSBtoRGB(hue, saturation, 1);
        return paint == Paint.ORIGINAL ? shimmer : net.minecraft.util.ARGB.srgbLerp(.6f, shimmer, paint.color);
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
            case RIDGE -> {
                dot(mesh, face, right, up, size, -.34f, .38f, .16f, 0xffecf4ff);
                dot(mesh, face, right, up, size, .37f, .24f, .12f, 0xffecf4ff);
                plate(mesh, face.fma(-size * .40f, up, new Vector3f()), right, up, size * .42f, size * .05f, shade(color, 3));
            }
            case WAVE -> {
                dot(mesh, face, right, up, size, -.22f, .48f, .18f, 0xffe6f9ff);
                dot(mesh, face, right, up, size, .16f, .57f, .13f, 0xffe6f9ff);
                plate(mesh, face.fma(-size * .31f, up, new Vector3f()), right, up, size * .49f, size * .065f, light);
            }
            case GAMEPAD -> {
                var dpad = face.fma(-.41f * size, right, new Vector3f());
                plate(mesh, dpad, right, up, size * .16f, size * .055f, ink);
                plate(mesh, dpad.fma(.0003f, normal, new Vector3f()), right, up, size * .055f, size * .16f, ink);
                dot(mesh, face, right, up, size, .38f, -.06f, .105f, 0xffe9ad87);
                dot(mesh, face, right, up, size, .61f, .08f, .10f, 0xffb0e8ce);
            }
            case GHOST -> {
                dot(mesh, face, right, up, size, -.27f, .14f, .115f, ink);
                dot(mesh, face, right, up, size, .27f, .14f, .115f, ink);
                dot(mesh, face, right, up, size, 0, -.16f, .10f, ink);
                dot(mesh, face, right, up, size, -.47f, -.12f, .085f, 0xfff3b2cc);
                dot(mesh, face, right, up, size, .47f, -.12f, .085f, 0xfff3b2cc);
            }
            case CLOUD -> {
                dot(mesh, face, right, up, size, .08f, .35f, .19f, light);
                plate(mesh, face.fma(-.21f * size, up, new Vector3f()), right, up, size * .36f, size * .055f, shade(color, 2));
            }
            case SHELL -> {
                var hinge = face.fma(-.55f * size, up, new Vector3f());
                for (int i = -2; i <= 2; i++) {
                    var end = face.fma(i * .30f * size, right, new Vector3f()).fma((.57f - .11f * Math.abs(i)) * size, up);
                    rod(mesh, hinge.fma(i * .045f * size, right, new Vector3f()), end, size * .028f, light);
                }
            }
            case COMPASS -> {
                dot(mesh, face, right, up, size, 0, 0, .35f, ink);
                diamond(mesh, face.fma(.0007f, normal, new Vector3f()), right, up, normal, size * .23f, .002f, light);
            }
            case ROCKET -> {
                dot(mesh, face, right, up, size, 0, .25f, .23f, 0xff394d75);
                dot(mesh, face.fma(.0003f, normal, new Vector3f()), right, up, size, -.065f, .30f, .088f, 0xffb9e8fe);
                plate(mesh, face.fma(-.57f * size, up, new Vector3f()), right, up, size * .10f, size * .17f, 0xffffce7b);
            }
            case BUTTERFLY -> {
                for (int side : new int[]{-1, 1}) {
                    dot(mesh, face, right, up, size, .51f * side, .39f, .17f, light);
                    dot(mesh, face, right, up, size, .49f * side, -.37f, .13f, shade(color, 4));
                }
                plate(mesh, face, right, up, size * .055f, size * .31f, ink);
            }
            default -> {}
        }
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

    private static void charm(List<Quad> mesh, List<ItemAttachment> items, Vector3f anchor, Vector3f normal, Vector3f down,
                              float swing, float sway, float lift, Placement placement) {
        var design = placement.design();
        var item = design.motif.vanillaItem();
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
            items.add(new ItemAttachment(item, gem, right, up, front, item.charmScale, item.charmScale));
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
        } else if (design.motif == Motif.MELON_GRIP) {
            melonCap(mesh, anchor, right, up, normal, neck, color);
        } else {
            var cap = anchor.fma(neck, normal, new Vector3f());
            sculpt(mesh, cap, right, up, normal, design.motif, .104f, .025f, .92f, shade(color, 4), color);
            details(mesh, cap.fma(.026f, normal, new Vector3f()), right, up, normal, design.motif, .098f, color);
        }
    }

    private static void melonCap(List<Quad> mesh, Vector3f anchor, Vector3f right, Vector3f up,
                                 Vector3f normal, float neck, int color) {
        roundTier(mesh, anchor, right, up, normal, .080f, neck, .103f, neck + .013f, 0xff28643a, false);
        roundTier(mesh, anchor, right, up, normal, .103f, neck + .013f, .094f, neck + .024f, 0xff75b653, true);
        roundTier(mesh, anchor, right, up, normal, .081f, neck + .024f, .080f, neck + .025f, 0xffd9eabb, true);
        roundTier(mesh, anchor, right, up, normal, .071f, neck + .025f, .071f, neck + .027f, color, true);
        var face = anchor.fma(neck + .028f, normal, new Vector3f());
        for (int i = 0; i < 7; i++) {
            double angle = .62 + i * Math.TAU / 7;
            var seed = face.fma((float) Math.cos(angle) * .044f, right, new Vector3f())
                    .fma((float) Math.sin(angle) * .044f, up);
            var axis = new Vector3f(right).rotateAxis((float) angle, normal.x, normal.y, normal.z);
            plate(mesh, seed, axis.cross(normal, new Vector3f()), axis, .006f, .012f, 0xff4b2830);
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
        float openness() { return PhoneFold.hingeEase(travel); }
        public float speed() { return speed; }

        public void step(Pendulum cord, boolean flip, float dt) {
            dt = Math.clamp(dt, 0, .05f);
            if (dt == 0 || !moving()) return;
            float previous = openness();
            float distance = dt * 1000 / PhoneFold.HINGE_DURATION_MS;
            travel = Math.clamp(travel + (open ? distance : -distance), 0, 1);
            float velocity = (openness() - previous) / dt;
            float acceleration = velocity - speed;
            speed = velocity;
            cord.impulse(flip ? .35f * acceleration : 1.65f * acceleration,
                    flip ? 1.7f * acceleration : .72f * acceleration, 1.1f * acceleration);
        }
    }

    private PhoneAccessories() {}
}
