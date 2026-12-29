package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** The editor viewport. Picking and drawing use the same camera and depth convention. */
final class PhoneAccessoryPreview {
    private static final int SIZE = 384;
    private static final Identifier IMAGE = Identifier.fromNamespaceAndPath("vaporworks", "phone_accessory_editor");
    private static final Vector3f LIGHT = new Vector3f(-.35f, .52f, 1).normalize();
    private final int[] pixels = new int[SIZE * SIZE];
    private final float[] depth = new float[SIZE * SIZE];
    private final Quaternionf rotation = new Quaternionf().rotateX(-.18f).rotateY(.38f);
    private final Matrix3f view = new Matrix3f().set(rotation);
    private final PhoneAccessories.Pendulum pendulum = new PhoneAccessories.Pendulum();
    private PhoneSmoothTexture texture;
    private PhoneAccessoryModel model;
    private Vector3f center = new Vector3f();
    private float fit = SIZE * .66f, zoom = 1, panX, panY;
    private int x, y, edge;
    private long physicsAt;
    private boolean dirty = true;

    void model(PhoneAccessoryModel model) {
        this.model = model;
        if (model != null) {
            center = model.center();
            fit = SIZE * .65f / Math.max(.86f, model.fitSize());
        }
        dirty = true;
    }

    void bounds(int x, int y, int edge) {
        this.x = x;
        this.y = y;
        this.edge = edge;
    }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + edge && my >= y && my < y + edge;
    }

    int zoomPercent() { return Math.round(100 * zoom); }

    void zoom(double steps) { zoom(steps, x + edge / 2.0, y + edge / 2.0); }

    void zoom(double steps, double mx, double my) {
        float next = Math.clamp(zoom * (float)Math.pow(1.16, steps), .55f, 3.2f);
        float multiplier = 1 - next / zoom;
        panX += (pixelX(mx) - SIZE / 2f - panX) * multiplier;
        panY += (pixelY(my) - SIZE / 2f - panY) * multiplier;
        zoom = next;
        dirty = true;
    }

    void centerView() {
        zoom = 1;
        panX = panY = 0;
        dirty = true;
    }

    void side(boolean screen) {
        rotation.rotationY(screen ? (float)Math.PI : 0);
        view.set(rotation);
        dirty = true;
    }

    void orbit(double dx, double dy) {
        new Quaternionf().rotateX((float)dy * .021f).rotateY((float)dx * .021f).mul(rotation, rotation).normalize();
        view.set(rotation);
        pendulum.step((float)dx * .9f, (float)dy * .9f, .035f);
        dirty = true;
    }

    void pan(double dx, double dy) {
        panX = Math.clamp(panX + (float)(dx * SIZE / edge), -SIZE, SIZE);
        panY = Math.clamp(panY + (float)(dy * SIZE / edge), -SIZE, SIZE);
        pendulum.step((float)dx * .4f, (float)dy * .4f, .03f);
        dirty = true;
    }

    void changed() { dirty = true; }

    private float pixelX(double mx) { return (float)((mx - x) * SIZE / edge); }
    private float pixelY(double my) { return (float)((my - y) * SIZE / edge); }

    PhoneAccessoryModel.Hit pick(double mx, double my) {
        if (model == null || !contains(mx, my)) return null;
        var plane = new Vector3f((pixelX(mx) - SIZE / 2f - panX) / (fit * zoom),
                (SIZE / 2f + panY - pixelY(my)) / (fit * zoom), 0);
        return model.pick(view.transformTranspose(plane).add(center), direction(0, 0, 1));
    }

    Vector3f screenPoint(Vector3f point) {
        var projected = projectPoint(point);
        return projected.set(x + projected.x * edge / SIZE, y + projected.y * edge / SIZE, projected.z);
    }

    boolean visible(PhoneAccessories.Placement placement, Vector3f projected) {
        if (!contains(projected.x, projected.y) || view.transform(placement.face().normal()).z < .04f) return false;
        var surface = pick(projected.x, projected.y);
        return surface == null || projected.z >= surface.depth() - .012f;
    }

    private Vector3f direction(float x, float y, float z) {
        return view.transformTranspose(new Vector3f(x, y, z));
    }

    void draw(GuiGraphicsExtractor graphics, List<PhoneAccessories.Placement> placements) {
        long now = System.nanoTime();
        if (dirty || !placements.isEmpty() && now - physicsAt >= 33_000_000L) {
            pendulum.step(0, 0, (now - physicsAt) / 1_000_000_000f);
            physicsAt = now;
            redraw(placements, now);
            dirty = false;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, IMAGE, x, y, 0, 0, edge, edge, SIZE, SIZE, SIZE, SIZE);
    }

    private record Projected(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int rgb) {
        float depth() { return (a.z + b.z + c.z + d.z) / 4; }
    }

    private void redraw(List<PhoneAccessories.Placement> placements, long now) {
        if (texture == null) {
            texture = new PhoneSmoothTexture("Phone accessory editor", new NativeImage(SIZE, SIZE, true));
            Minecraft.getInstance().getTextureManager().register(IMAGE, texture);
        }
        Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                pixels[y * SIZE + x] = y == SIZE / 2 || x == SIZE / 2 ? 0xff293a4c
                        : y % 24 == 0 || x % 24 == 0 ? 0xff213044 : 0xff161f2e;
            }
        }
        var translucent = new ArrayList<Projected>();
        if (model != null) for (var surface : model.surfaces()) project(surface.quad(), false, translucent);
        var viewer = direction(0, 0, 1);
        var down = direction(0, -1, 0);
        for (var part : PhoneAccessories.geometry(placements, pendulum.swing, pendulum.sway, viewer, down, now)) {
            project(part, true, translucent);
        }
        translucent.sort(Comparator.comparingDouble(Projected::depth));
        translucent.forEach(this::rasterize);
        var image = texture.getPixels();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) image.setPixel(x, y, pixels[y * SIZE + x]);
        }
        texture.upload();
    }

    private void project(PhoneAccessories.Quad quad, boolean accessory, List<Projected> translucent) {
        var normal = view.transform(quad.normal());
        if (normal.z <= .0001f) return;
        float brightness = accessory ? .85f + Math.max(0, normal.dot(LIGHT)) * .15f
                : .64f + Math.max(0, normal.dot(LIGHT)) * .36f;
        int color = quad.color();
        color = (color & 0xff000000) | (int)((color >> 16 & 255) * brightness) << 16
                | (int)((color >> 8 & 255) * brightness) << 8 | (int)((color & 255) * brightness);
        var projected = new Projected(projectPoint(quad.a()), projectPoint(quad.b()), projectPoint(quad.c()), projectPoint(quad.d()), color);
        if (color >>> 24 == 255) rasterize(projected);
        else translucent.add(projected);
    }

    private Vector3f projectPoint(Vector3f point) {
        var pixel = view.transform(point.sub(center, new Vector3f()));
        pixel.x = SIZE / 2f + panX + pixel.x * fit * zoom;
        pixel.y = SIZE / 2f + panY - pixel.y * fit * zoom;
        return pixel;
    }

    private void rasterize(Projected quad) {
        triangle(quad.a, quad.b, quad.c, quad.rgb);
        triangle(quad.a, quad.c, quad.d, quad.rgb);
    }

    private void triangle(Vector3f a, Vector3f b, Vector3f c, int color) {
        float abX = b.x - a.x, abY = b.y - a.y;
        float acX = c.x - a.x, acY = c.y - a.y;
        float area = abX * acY - abY * acX;
        if (Math.abs(area) < .0001f) return;
        int left = Math.max(0, (int)Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
        int right = Math.min(SIZE - 1, (int)Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
        int top = Math.max(0, (int)Math.floor(Math.min(a.y, Math.min(b.y, c.y))));
        int bottom = Math.min(SIZE - 1, (int)Math.ceil(Math.max(a.y, Math.max(b.y, c.y))));
        float invArea = 1 / area;
        int alpha = color >>> 24;
        for (int y = top; y <= bottom; y++) {
            float dy = y + .5f - a.y;
            for (int x = left; x <= right; x++) {
                float dx = x + .5f - a.x;
                float u = (dx * acY - dy * acX) * invArea;
                float v = (abX * dy - abY * dx) * invArea;
                if (u < 0 || v < 0 || u + v > 1) continue;
                int index = y * SIZE + x;
                float z = a.z + u * (b.z - a.z) + v * (c.z - a.z);
                if (z <= depth[index] + .000001f) continue;
                depth[index] = z;
                pixels[index] = alpha == 255 ? color : blend(color, pixels[index], alpha);
            }
        }
    }

    private static int blend(int front, int back, int alpha) {
        int rest = 255 - alpha;
        int r = ((front >> 16 & 255) * alpha + (back >> 16 & 255) * rest) / 255;
        int g = ((front >> 8 & 255) * alpha + (back >> 8 & 255) * rest) / 255;
        int b = ((front & 255) * alpha + (back & 255) * rest) / 255;
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    void close() {
        if (texture == null) return;
        Minecraft.getInstance().getTextureManager().release(IMAGE);
        texture = null;
        dirty = true;
    }
}
