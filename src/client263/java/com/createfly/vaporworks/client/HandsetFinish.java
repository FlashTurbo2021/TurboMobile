package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.joml.Vector3fc;

/** Optical finish of a baked handset face, shared by the item renderer and the editor. */
public enum HandsetFinish {
    NONE(null, 0, 0, 0, 0),
    CLEAR_GLASS(Probe.CLEAR, .69f, .84f, .78f, 0xe6f3ff),
    GLOSS_GLASS(Probe.SHARP, .98f, 1.0f, .42f, 0xe9f3ff),
    DISPLAY_GLASS(Probe.SHARP, 1.03f, 1.06f, .31f, 0xd7e9ff),
    FROSTED_GLASS(Probe.SOFT, .79f, .84f, .23f, 0xe6eefe),
    POLISHED_METAL(Probe.SHARP, 1.12f, .66f, .39f, 0xf2f5fc),
    ALUMINUM(Probe.SOFT, .77f, 1.5f, .26f, 0xeff4fa),
    CERAMIC(Probe.SOFT, .94f, .84f, .27f, 0xfff4e9),
    MATTE(Probe.SOFT, .64f, .69f, .095f, 0xeaeef4),
    OPTIC(Probe.SHARP, .91f, .94f, .44f, 0xb9d7ff);

    public final Probe probe;
    public final int color;
    private final float scaleX, scaleY, strength;

    HandsetFinish(Probe probe, float scaleX, float scaleY, float strength, int color) {
        this.probe = probe;
        this.scaleX = scaleX;
        this.scaleY = scaleY;
        this.strength = strength;
        this.color = color;
    }

    public static HandsetFinish of(BakedQuad quad, String handset) {
        var material = quad.materialInfo();
        var sprite = material.sprite();
        var name = sprite.contents().name();
        if (material.lightEmission() > 0 || !name.getNamespace().equals("vaporworks")) return NONE;
        return switch (name.getPath()) {
            case "item/handset_nothing_back" -> CLEAR_GLASS;
            case "item/call_screen" -> DISPLAY_GLASS;
            case "item/handset_melon_side", "item/handset_melon_top" -> MATTE;
            case "item/mi_9t_back" -> GLOSS_GLASS;
            case "item/mi_9t_surface" -> material.tintIndex() == 2 ? DISPLAY_GLASS : ALUMINUM;
            case "item/handset_materials" -> {
                float u = 0, v = 0;
                for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                    long uv = quad.packedUV(i);
                    u += UVPair.unpackU(uv);
                    v += UVPair.unpackV(uv);
                }
                int col = Math.clamp((int)((u - 4 * sprite.getU0()) / (sprite.getU1() - sprite.getU0())), 0, 3);
                int row = Math.clamp((int)((v - 4 * sprite.getV0()) / (sprite.getV1() - sprite.getV0())), 0, 3);
                yield fromTile(row * 4 + col, handset, quad.direction());
            }
            default -> NONE;
        };
    }

    // The positions match the material tiles in rebuild_handset_models.py.
    private static HandsetFinish fromTile(int tile, String handset, Direction side) {
        return switch (tile) {
            case 0, 3, 5, 14 -> ALUMINUM;
            case 1 -> handset.equals("handset_003") && side == Direction.SOUTH ? GLOSS_GLASS : POLISHED_METAL;
            case 2 -> handset.equals("handset_007") ? MATTE : FROSTED_GLASS;
            case 6 -> DISPLAY_GLASS;
            case 7, 13 -> OPTIC;
            case 8 -> POLISHED_METAL;
            case 11 -> MATTE;
            case 12 -> switch (handset) {
                case "handset_006" -> MATTE;
                case "handset_011" -> FROSTED_GLASS;
                case "handset_013" -> GLOSS_GLASS;
                default -> CERAMIC;
            };
            default -> NONE;
        };
    }

    public record Reflection(float u, float v, float strength) {
        static final Reflection NONE = new Reflection(0, 0, 0);
    }

    public Reflection reflect(Vector3fc normal, float vx, float vy, float vz) {
        if (this == NONE) return Reflection.NONE;
        float inverse = 1 / Math.max(.001f, (float)Math.sqrt(vx * vx + vy * vy + vz * vz));
        vx *= inverse;
        vy *= inverse;
        vz *= inverse;
        float facing = Math.clamp(normal.x() * vx + normal.y() * vy + normal.z() * vz, 0, 1);
        float rx = 2 * normal.x() * facing - vx;
        float ry = 2 * normal.y() * facing - vy;
        // Reflect the view ray into a softbox and a broad sky highlight.
        float u = (this == CLEAR_GLASS ? .51f : .568f) + (.88f * rx - .475f * ry) * scaleX;
        float v = .51f + (.475f * rx + .88f * ry) * scaleY;
        float grazing = 1 - facing;
        float fresnel = this == CLEAR_GLASS ? .70f + .30f * grazing : .69f + .31f * grazing * grazing;
        return new Reflection(u, v, strength * fresnel);
    }

    public enum Probe {
        CLEAR("clear", .021f, .095f),
        SHARP("sharp", .019f, .043f),
        SOFT("soft", .146f, .18f);

        private static final int SIZE = 96;
        private final Identifier texture;
        private final int[] alpha = new int[SIZE * SIZE];
        private boolean registered;

        Probe(String name, float blurX, float blurY) {
            texture = Identifier.fromNamespaceAndPath("vaporworks", "handset_reflection_" + name);
            boolean clear = name.equals("clear");
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    float u = (x + .5f) / SIZE, v = (y + .5f) / SIZE;
                    float key = band(u, clear ? .33f : .34f, clear ? .43f : .48f, blurX) * band(v, .16f, .84f, blurY);
                    float rim = (clear ? .63f : .42f) * band(u, .67f, clear ? .76f : .73f, blurX)
                            * band(v, .24f, .75f, blurY);
                    float sky = (clear ? .26f : .19f) * band(u, .20f, .80f, .17f) * band(v, .24f, .58f, .22f);
                    float edge = band(u, .1f, .9f, .096f) * band(v, .1f, .9f, .096f);
                    alpha[y * SIZE + x] = Math.round(255 * edge * Math.min(1, key + rim + sky));
                }
            }
        }

        private static float band(float point, float low, float high, float feather) {
            float t = Math.clamp(1 + Math.min(point - low, high - point) / feather, 0, 1);
            return t * t * (3 - 2 * t);
        }

        public float sample(float u, float v) {
            float x = Math.clamp(u * SIZE - .5f, 0, SIZE - 1);
            float y = Math.clamp(v * SIZE - .5f, 0, SIZE - 1);
            int x0 = (int)x, y0 = (int)y;
            int x1 = Math.min(x0 + 1, SIZE - 1), y1 = Math.min(y0 + 1, SIZE - 1);
            float a = alpha[y0 * SIZE + x0], b = alpha[y0 * SIZE + x1];
            float c = alpha[y1 * SIZE + x0], d = alpha[y1 * SIZE + x1];
            return Mth.lerp(y - y0, Mth.lerp(x - x0, a, b), Mth.lerp(x - x0, c, d));
        }

        public Identifier texture() {
            if (!registered) {
                var image = new NativeImage(SIZE, SIZE, false);
                for (int y = 0; y < SIZE; y++) {
                    for (int x = 0; x < SIZE; x++) image.setPixel(x, y, alpha[y * SIZE + x] << 24 | 0xffffff);
                }
                Minecraft.getInstance().getTextureManager().register(texture, new PhoneSmoothTexture("Handset reflection", image));
                registered = true;
            }
            return texture;
        }
    }
}
