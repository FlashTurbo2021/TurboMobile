package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Textured perspective viewport. Rendering and surface picking share the projection. */
final class PhoneAccessoryPreview {
    private static final Identifier IMAGE = Identifier.fromNamespaceAndPath("vaporworks", "phone_accessory_editor");
    private static final Identifier THUMBNAILS = Identifier.fromNamespaceAndPath("vaporworks", "phone_accessory_thumbnails");
    private static final int THUMB = 64;
    private static final float PERSPECTIVE = .46f;
    private static final float CHARM_CLEARANCE = .34f;
    private static final Vector3f LIGHT = new Vector3f(-.51f, .58f, 1).normalize();

    private final Quaternionf rotation = new Quaternionf().rotateX(-.23f).rotateY(.54f);
    private final Matrix3f view = new Matrix3f().set(rotation);
    private final PhoneAccessories.Pendulum pendulum = new PhoneAccessories.Pendulum();
    private PhoneSmoothTexture texture, thumbnails;
    private Raster shell, frame;
    private PhoneAccessoryModel model;
    private Vector3f center = new Vector3f();
    private float fit = 1, zoom = 1, panX, panY;
    private int x, y, width, height;
    private long physicsAt;
    private boolean shellDirty = true, dirty = true, animated, grid, hasCharm;

    void model(PhoneAccessoryModel model) {
        this.model = model;
        center = model == null ? new Vector3f() : model.center();
        reframe();
        cameraChanged();
    }

    void bounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        float resolution = Math.min(3, 680f / Math.max(this.width, this.height));
        int w = Math.max(1, Math.round(this.width * resolution));
        int h = Math.max(1, Math.round(this.height * resolution));
        if (frame == null || w != frame.width || h != frame.height) {
            if (texture != null) {
                Minecraft.getInstance().getTextureManager().release(IMAGE);
                texture = null;
            }
            shell = new Raster(w, h);
            frame = new Raster(w, h);
            reframe();
            cameraChanged();
        }
    }

    private void reframe() {
        if (model == null || frame == null) return;
        float height = Math.max(.60f, model.height()) + (hasCharm ? CHARM_CLEARANCE : 0);
        fit = Math.min(frame.width * .78f / model.width(), frame.height * (hasCharm ? .89f : .81f) / height);
    }

    private float originY() { return (frame.height - (hasCharm ? fit * CHARM_CLEARANCE : 0)) / 2f; }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    int zoomPercent() { return Math.round(100 * zoom); }

    void zoom(double steps) { zoom(steps, x + width / 2.0, y + height / 2.0); }

    void zoom(double steps, double mx, double my) {
        float next = Math.clamp(zoom * (float)Math.pow(1.16, steps), .48f, 3.8f);
        float multiplier = 1 - next / zoom;
        panX += (pixelX(mx) - frame.width / 2f - panX) * multiplier;
        panY += (pixelY(my) - originY() - panY) * multiplier;
        zoom = next;
        cameraChanged();
    }

    void centerView() {
        zoom = 1;
        panX = panY = 0;
        cameraChanged();
    }

    void side(boolean screen) {
        rotation.rotationY(screen ? (float)Math.PI : 0);
        view.set(rotation);
        cameraChanged();
    }

    void orbit(double dx, double dy) {
        float sensitivity = 3.8f / Math.max(80, Math.min(width, height));
        new Quaternionf().rotateX((float)dy * sensitivity).rotateY((float)dx * sensitivity)
                .mul(rotation, rotation).normalize();
        view.set(rotation);
        pendulum.step((float)dx * .88f, (float)dy * .75f, (float)Math.abs(dy) * .22f, .035f);
        cameraChanged();
    }

    void pan(double dx, double dy) {
        panX = Math.clamp(panX + (float)(dx * frame.width / width), -frame.width, frame.width);
        panY = Math.clamp(panY + (float)(dy * frame.height / height), -frame.height, frame.height);
        pendulum.step((float)dx * .4f, 0, (float)-dy, .03f);
        cameraChanged();
    }

    void grid(boolean grid) {
        this.grid = grid;
        cameraChanged();
    }

    private void cameraChanged() { shellDirty = dirty = true; }

    void changed() { dirty = true; }

    void designChanged(List<PhoneAccessories.Placement> placements) {
        boolean charm = placements.stream().anyMatch(entry -> entry.style() == PhoneAccessories.Style.CHARM);
        if (hasCharm != charm) {
            hasCharm = charm;
            reframe();
            cameraChanged();
        }
        dirty = true;
    }

    private float pixelX(double mx) { return (float)((mx - x) * frame.width / width); }
    private float pixelY(double my) { return (float)((my - y) * frame.height / height); }

    PhoneAccessoryModel.Hit pick(double mx, double my) {
        if (model == null || !contains(mx, my)) return null;
        var plane = new Vector3f((pixelX(mx) - frame.width / 2f - panX) / (fit * zoom),
                (originY() + panY - pixelY(my)) / (fit * zoom), 0);
        var ray = new Vector3f(-plane.x * PERSPECTIVE, -plane.y * PERSPECTIVE, 1);
        return model.pick(view.transformTranspose(plane).add(center), view.transformTranspose(ray));
    }

    Vector3f screenPoint(Vector3f point) {
        var projected = scene().project(point);
        return new Vector3f(x + projected.x * width / frame.width, y + projected.y * height / frame.height,
                (1 - 1 / projected.q) / PERSPECTIVE);
    }

    boolean visible(PhoneAccessories.Placement placement, Vector3f projected) {
        if (!contains(projected.x, projected.y) || view.transform(placement.face().normal()).z < .04f) return false;
        var surface = pick(projected.x, projected.y);
        return surface == null || projected.z >= surface.depth() - .012f;
    }

    private Scene scene() {
        return new Scene(view, center, frame.width / 2f + panX, originY() + panY, fit * zoom);
    }

    void draw(GuiGraphicsExtractor graphics, List<PhoneAccessories.Placement> placements) {
        long now = System.nanoTime();
        if (dirty || animated && now - physicsAt >= 16_000_000L) {
            pendulum.step(0, 0, (now - physicsAt) / 1_000_000_000f);
            physicsAt = now;
            animated = placements.stream().anyMatch(entry -> entry.style() == PhoneAccessories.Style.CHARM
                    || entry.style() == PhoneAccessories.Style.HOLOGRAPHIC);
            redraw(placements, now);
            dirty = false;
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, IMAGE, x, y, 0, 0,
                width, height, frame.width, frame.height, frame.width, frame.height);
    }

    private void redraw(List<PhoneAccessories.Placement> placements, long now) {
        if (texture == null) {
            texture = new PhoneSmoothTexture("Phone accessory editor", new NativeImage(frame.width, frame.height, true));
            Minecraft.getInstance().getTextureManager().register(IMAGE, texture);
        }
        var scene = scene();
        if (shellDirty) {
            background();
            var transparent = new ArrayList<Projected>();
            if (model != null) {
                for (var surface : model.surfaces()) {
                    shell.paint(scene, surface.quad(), surface.sprite(), surface.uv(), transparent);
                }
            }
            shell.finish(transparent);
            shellDirty = false;
        }
        System.arraycopy(shell.pixels, 0, frame.pixels, 0, shell.pixels.length);
        System.arraycopy(shell.depth, 0, frame.depth, 0, shell.depth.length);
        frame.accessories(scene, placements, pendulum, now);
        frame.copyTo(texture.getPixels(), 0);
        texture.upload();
    }

    private void background() {
        Arrays.fill(shell.depth, 0);
        int step = Math.max(8, shell.height / 12);
        for (int yy = 0; yy < shell.height; yy++) {
            float dy = 1 - yy * 2f / shell.height;
            int row = yy * shell.width;
            for (int xx = 0; xx < shell.width; xx++) {
                float dx = 1 - xx * 2f / shell.width;
                float glow = Math.max(0, 1 - .65f * dx * dx - .75f * dy * dy);
                boolean mark = (xx - shell.width / 2) % step == 0 && (yy - shell.height / 2) % step == 0;
                int light = (int)(glow * 12) + (mark ? grid ? 27 : 12 : 0);
                shell.pixels[row + xx] = 0xff000000 | (14 + light) << 16 | (20 + light) << 8 | (31 + light * 2);
            }
        }
        if (grid) {
            int middleX = shell.width / 2, middleY = shell.height / 2;
            for (int i = 0; i < shell.width; i++) shell.pixels[middleY * shell.width + i] = 0xff2e465d;
            for (int i = 0; i < shell.height; i++) shell.pixels[i * shell.width + middleX] = 0xff2e465d;
        }
    }

    void thumbnail(GuiGraphicsExtractor graphics, PhoneAccessories.Style style, int x, int y, int size) {
        int count = PhoneAccessories.Style.values().length;
        if (thumbnails == null) {
            var image = new NativeImage(THUMB, THUMB * count, true);
            var icon = new Raster(THUMB, THUMB);
            for (var item : PhoneAccessories.Style.values()) {
                Arrays.fill(icon.pixels, 0);
                Arrays.fill(icon.depth, 0);
                boolean charm = item == PhoneAccessories.Style.CHARM;
                var angle = new Matrix3f().rotateX(charm ? -.04f : -.39f).rotateY(charm ? .17f : .45f);
                var center = charm ? new Vector3f(0, -.143f, .04f) : new Vector3f(0, 0, .020f);
                var scene = new Scene(angle, center, THUMB / 2f, THUMB / 2f, charm ? 163 : 263);
                var entry = new PhoneAccessories.Placement(item, PhoneAccessories.Face.POS_Z, 128, 128, 128,
                        item == PhoneAccessories.Style.POPSOCKET ? 1 : 0);
                icon.accessories(scene, List.of(entry), new PhoneAccessories.Pendulum(), 1_100_000_000L);
                icon.copyTo(image, item.ordinal() * THUMB);
            }
            thumbnails = new PhoneSmoothTexture("Phone accessory thumbnails", image);
            Minecraft.getInstance().getTextureManager().register(THUMBNAILS, thumbnails);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, THUMBNAILS, x, y, 0, style.ordinal() * THUMB,
                size, size, THUMB, THUMB, THUMB, THUMB * count);
    }

    private record Vertex(float x, float y, float q) {}

    private record Scene(Matrix3f rotation, Vector3f center, float cx, float cy, float scale) {
        Vertex project(Vector3f point) {
            var camera = rotation.transform(point.sub(center, new Vector3f()));
            float q = 1 / (1 - camera.z * PERSPECTIVE);
            return new Vertex(cx + camera.x * scale * q, cy - camera.y * scale * q, q);
        }

        Vector3f direction(float x, float y, float z) {
            return rotation.transformTranspose(new Vector3f(x, y, z));
        }
    }

    private record Projected(Vertex a, Vertex b, Vertex c, Vertex d, int color, float light,
                             PhoneAccessoryModel.Sprite sprite, Vector2f[] uv) {
        float depth() { return a.q + b.q + c.q + d.q; }
    }

    private static final class Raster {
        final int width, height;
        final int[] pixels;
        final float[] depth;

        Raster(int width, int height) {
            this.width = width;
            this.height = height;
            pixels = new int[width * height];
            depth = new float[pixels.length];
        }

        void paint(Scene scene, PhoneAccessories.Quad quad, PhoneAccessoryModel.Sprite sprite, Vector2f[] uv,
                   List<Projected> transparent) {
            var normal = scene.rotation.transform(quad.normal());
            var point = scene.rotation.transform(quad.a().sub(scene.center, new Vector3f()));
            if (normal.z - PERSPECTIVE * normal.dot(point) < .00001f) return;
            float light = .74f + Math.max(0, normal.dot(LIGHT)) * .34f;
            var surface = new Projected(scene.project(quad.a()), scene.project(quad.b()), scene.project(quad.c()),
                    scene.project(quad.d()), quad.color(), light, sprite, uv);
            if (quad.color() >>> 24 == 255) rasterize(surface);
            else transparent.add(surface);
        }

        void finish(List<Projected> transparent) {
            transparent.sort(Comparator.comparingDouble(Projected::depth));
            transparent.forEach(this::rasterize);
        }

        void accessories(Scene scene, List<PhoneAccessories.Placement> placements, PhoneAccessories.Pendulum pendulum,
                         long now) {
            var transparent = new ArrayList<Projected>();
            var mesh = PhoneAccessories.geometry(placements, pendulum.swing, pendulum.sway, pendulum.lift,
                    scene.direction(0, 0, 1), scene.direction(0, -1, 0), now);
            for (var part : mesh) paint(scene, part, null, null, transparent);
            finish(transparent);
        }

        private void rasterize(Projected quad) {
            triangle(quad, quad.a, quad.b, quad.c, 1, 2);
            triangle(quad, quad.a, quad.c, quad.d, 2, 3);
        }

        private void triangle(Projected part, Vertex a, Vertex b, Vertex c, int bi, int ci) {
            float abX = b.x - a.x, abY = b.y - a.y;
            float acX = c.x - a.x, acY = c.y - a.y;
            float area = abX * acY - abY * acX;
            if (Math.abs(area) < .0001f) return;
            int left = Math.max(0, (int)Math.floor(Math.min(a.x, Math.min(b.x, c.x))));
            int right = Math.min(width - 1, (int)Math.ceil(Math.max(a.x, Math.max(b.x, c.x))));
            int top = Math.max(0, (int)Math.floor(Math.min(a.y, Math.min(b.y, c.y))));
            int bottom = Math.min(height - 1, (int)Math.ceil(Math.max(a.y, Math.max(b.y, c.y))));
            float invArea = 1 / area;
            int color = lit(part.color, -1, part.light);
            var uv = part.uv;
            for (int y = top; y <= bottom; y++) {
                float dy = y + .5f - a.y;
                for (int x = left; x <= right; x++) {
                    float dx = x + .5f - a.x;
                    float u = (dx * acY - dy * acX) * invArea;
                    float v = (abX * dy - abY * dx) * invArea;
                    if (u < 0 || v < 0 || u + v > 1) continue;
                    float aq = (1 - u - v) * a.q, bq = u * b.q, cq = v * c.q;
                    float q = aq + bq + cq;
                    int index = y * width + x;
                    if (q <= depth[index] + .000001f) continue;
                    if (uv != null) {
                        float tx = (aq * uv[0].x + bq * uv[bi].x + cq * uv[ci].x) / q;
                        float ty = (aq * uv[0].y + bq * uv[bi].y + cq * uv[ci].y) / q;
                        color = lit(part.color, part.sprite.sample(tx, ty), part.light);
                    }
                    int alpha = color >>> 24;
                    if (alpha == 0) continue;
                    depth[index] = q;
                    pixels[index] = alpha == 255 ? color : blend(color, pixels[index], alpha);
                }
            }
        }

        void copyTo(NativeImage image, int offsetY) {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) image.setPixel(x, y + offsetY, pixels[y * width + x]);
            }
        }
    }

    private static int lit(int tint, int texel, float light) {
        float scale = light / 255;
        int r = Math.min(255, Math.round((tint >> 16 & 255) * (texel >> 16 & 255) * scale));
        int g = Math.min(255, Math.round((tint >> 8 & 255) * (texel >> 8 & 255) * scale));
        int b = Math.min(255, Math.round((tint & 255) * (texel & 255) * scale));
        return ((tint >>> 24) * (texel >>> 24) / 255) << 24 | r << 16 | g << 8 | b;
    }

    private static int blend(int front, int back, int alpha) {
        int backWeight = (back >>> 24) * (255 - alpha) / 255;
        int opacity = alpha + backWeight;
        int r = ((front >> 16 & 255) * alpha + (back >> 16 & 255) * backWeight) / opacity;
        int g = ((front >> 8 & 255) * alpha + (back >> 8 & 255) * backWeight) / opacity;
        int b = ((front & 255) * alpha + (back & 255) * backWeight) / opacity;
        return opacity << 24 | r << 16 | g << 8 | b;
    }

    void close() {
        var manager = Minecraft.getInstance().getTextureManager();
        if (texture != null) manager.release(IMAGE);
        if (thumbnails != null) manager.release(THUMBNAILS);
        texture = thumbnails = null;
        cameraChanged();
    }
}
