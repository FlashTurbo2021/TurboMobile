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
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;

/** Textured perspective viewport. Rendering and surface picking share the projection. */
final class PhoneAccessoryPreview {
    private static final Identifier IMAGE = Identifier.fromNamespaceAndPath("vaporworks", "phone_accessory_editor");
    private static final Identifier INTERACTIVE_IMAGE = Identifier.fromNamespaceAndPath("vaporworks", "phone_accessory_editor_motion");
    private static final Identifier THUMBNAILS = Identifier.fromNamespaceAndPath("vaporworks", "phone_accessory_thumbnails");
    private static final int THUMB = 64;
    private static final int ATLAS_COLUMNS = 8;
    private static final int MAX_EDGE = 1920;
    private static final int INTERACTIVE_EDGE = 560;
    private static final long REFINE_AFTER_NS = 100_000_000L;
    private static final float PERSPECTIVE = .46f;
    private static final float CHARM_CLEARANCE = .34f;
    private static final Vector3f LIGHT = new Vector3f(-.51f, .58f, 1).normalize();

    private final Quaternionf rotation = new Quaternionf().rotateX(-.23f).rotateY(.54f);
    private final Matrix3f view = new Matrix3f().set(rotation);
    private final PhoneAccessories.Pendulum pendulum = new PhoneAccessories.Pendulum();
    private final PhoneAccessories.Hinge hinge = new PhoneAccessories.Hinge();
    private final EnumMap<PhoneAccessories.VanillaItem, List<PhoneAccessoryModel.Surface>> itemModels =
            new EnumMap<>(PhoneAccessories.VanillaItem.class);
    private PhoneSmoothTexture thumbnails;
    private RenderBuffers full, interactive, active;
    private PhoneAccessoryModel model;
    private FoldingView folding;
    private PhoneAccessories.Placement ghost;
    private boolean ghostBlocked;
    private Vector3f center = new Vector3f();
    private float fit = 1, zoom = 1, panX, panY;
    private int x, y, width, height;
    private long physicsAt, refineAt;
    private boolean shellDirty = true, dirty = true, animated, grid, hasCharm, flip, screenSide;

    void model(PhoneAccessoryModel model) {
        this.model = model;
        center = model == null ? new Vector3f() : model.center();
        reframe();
        cameraChanged();
    }

    void foldState(boolean flip, boolean unfolded) {
        this.flip = flip;
        hinge.reset(unfolded);
        folding = null;
        updateView();
        cameraChanged();
    }

    void moveHinge(boolean unfolded, PhoneAccessoryModel previous, List<PhoneAccessories.Placement> openDesign) {
        var open = unfolded ? model : previous;
        var closed = unfolded ? previous : model;
        hinge.target(unfolded);
        folding = !hinge.moving() || open == null || closed == null ? null : FoldingView.of(open, closed, openDesign, flip);
        physicsAt = System.nanoTime();
        cameraChanged();
    }

    boolean folding() { return hinge.moving(); }

    private void updateView() {
        view.set(rotation);
        if (flip) view.rotateX(-.072f * hinge.speed());
        else view.rotateY(.072f * hinge.speed());
    }

    void bounds(int x, int y, int width, int height) {
        this.x = x;
        this.y = y;
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
        float guiScale = Minecraft.getInstance().getWindow().getGuiScale();
        float resolution = Math.min(guiScale * 1.40f, MAX_EDGE / (float) Math.max(this.width, this.height));
        resolution = Math.min(resolution, (float) Math.sqrt(1_900_000.0 / (this.width * (double) this.height)));
        int w = Math.max(1, Math.round(this.width * resolution));
        int h = Math.max(1, Math.round(this.height * resolution));
        if (full == null || w != full.shell.width || h != full.shell.height) {
            releaseViewport();
            full = new RenderBuffers(IMAGE, w, h);
            float scale = Math.min(1, (float) INTERACTIVE_EDGE / Math.max(w, h));
            interactive = scale == 1 ? full : new RenderBuffers(INTERACTIVE_IMAGE,
                    Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
            reframe();
            cameraChanged();
        }
    }

    private void reframe() {
        if (model == null || full == null) return;
        fit = fit(model, hasCharm);
        if (grid) invalidateBackdrop();
    }

    private float fit(PhoneAccessoryModel shell, boolean charm) {
        float height = Math.max(.60f, shell.height()) + (charm ? CHARM_CLEARANCE : 0);
        return Math.min(full.shell.width * .78f / shell.width(), full.shell.height * (charm ? .89f : .81f) / height);
    }

    private float originY() { return (full.shell.height - (hasCharm ? fit * CHARM_CLEARANCE : 0)) / 2f; }

    boolean contains(double mx, double my) {
        return mx >= x && mx < x + width && my >= y && my < y + height;
    }

    int zoomPercent() { return Math.round(100 * zoom); }

    void zoom(double steps) { zoom(steps, x + width / 2.0, y + height / 2.0); }

    void zoom(double steps, double mx, double my) {
        float next = Math.clamp(zoom * (float)Math.pow(1.16, steps), .48f, 3.8f);
        float multiplier = 1 - next / zoom;
        panX += (pixelX(mx) - full.shell.width / 2f - panX) * multiplier;
        panY += (pixelY(my) - originY() - panY) * multiplier;
        zoom = next;
        movingCamera();
    }

    void centerView() {
        zoom = 1;
        panX = panY = 0;
        side(screenSide);
    }

    void side(boolean screen) {
        screenSide = screen;
        rotation.rotationY(screen ? (float)Math.PI : 0);
        updateView();
        cameraChanged();
    }

    void orbit(double dx, double dy) {
        float sensitivity = 3.8f / Math.max(80, Math.min(width, height));
        new Quaternionf().rotateX((float)dy * sensitivity).rotateY((float)dx * sensitivity)
                .mul(rotation, rotation).normalize();
        updateView();
        pendulum.step((float)dx * .88f, (float)dy * .75f, (float)Math.abs(dy) * .22f, .035f);
        movingCamera();
    }

    void pan(double dx, double dy) {
        int w = full.shell.width, h = full.shell.height;
        panX = Math.clamp(panX + (float)(dx * w / width), -w, w);
        panY = Math.clamp(panY + (float)(dy * h / height), -h, h);
        pendulum.step((float)dx * .4f, 0, (float)-dy, .03f);
        movingCamera();
    }

    void grid(boolean grid) {
        this.grid = grid;
        invalidateBackdrop();
        cameraChanged();
    }

    private void invalidateBackdrop() {
        if (full == null) return;
        full.backdrop = interactive.backdrop = null;
    }

    private void movingCamera() {
        refineAt = System.nanoTime() + REFINE_AFTER_NS;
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

    private float pixelX(double mx) { return (float)((mx - x) * full.shell.width / width); }
    private float pixelY(double my) { return (float)((my - y) * full.shell.height / height); }

    PhoneAccessoryModel.Hit pick(double mx, double my) {
        if (model == null || folding() || !contains(mx, my)) return null;
        var ray = ray(mx, my);
        return model.pick(ray.origin, ray.direction);
    }

    private record Ray(Vector3f origin, Vector3f direction) {}

    private Ray ray(double mx, double my) {
        var plane = new Vector3f((pixelX(mx) - full.shell.width / 2f - panX) / (fit * zoom),
                (originY() + panY - pixelY(my)) / (fit * zoom), 0);
        var direction = new Vector3f(-plane.x * PERSPECTIVE, -plane.y * PERSPECTIVE, 1);
        return new Ray(view.transformTranspose(plane).add(center), view.transformTranspose(direction));
    }

    int accessoryAt(double mx, double my, List<PhoneAccessories.Placement> placements) {
        if (model == null || folding() || !contains(mx, my)) return -1;
        var ray = ray(mx, my);
        var surface = model.pick(ray.origin, ray.direction);
        float depth = surface == null ? Float.NEGATIVE_INFINITY : surface.depth();
        int selected = -1;
        var camera = scene();
        var eye = camera.direction(0, 0, 1);
        var down = camera.direction(0, -1, 0);
        for (int i = 0; i < placements.size(); i++) {
            var mesh = PhoneAccessories.mesh(List.of(placements.get(i)), pendulum.swing, pendulum.sway,
                    pendulum.lift, eye, down, physicsAt);
            var geometry = new ArrayList<>(mesh.quads());
            for (var item : mesh.items()) {
                for (var face : itemModels.computeIfAbsent(item.item(), PhoneAccessoryModel::itemSurfaces)) {
                    geometry.add(face.posed(item, face.quad().color()));
                }
            }
            for (var part : geometry) {
                var normal = part.normal();
                float facing = normal.dot(ray.direction);
                if (!Float.isFinite(facing) || facing <= .0001f) continue;
                float distance = (normal.dot(part.a()) - normal.dot(ray.origin)) / facing;
                if (distance > depth && part.contains(ray.origin.fma(distance, ray.direction, new Vector3f()), normal)) {
                    depth = distance;
                    selected = i;
                }
            }
        }
        if (selected >= 0) return selected;
        // Make small cord anchors easy to grab even at the lowest zoom.
        double closest = 5;
        for (int i = 0; i < placements.size(); i++) {
            var entry = placements.get(i);
            var position = screenPoint(entry.point());
            double distance = Math.hypot(position.x - mx, position.y - my);
            if (distance < closest && visible(entry, position)) {
                closest = distance;
                selected = i;
            }
        }
        return selected;
    }

    Vector3f screenPoint(Vector3f point) {
        var projected = scene().project(point);
        return new Vector3f(x + projected.x * width / full.shell.width, y + projected.y * height / full.shell.height,
                (1 - 1 / projected.q) / PERSPECTIVE);
    }

    boolean visible(PhoneAccessories.Placement placement, Vector3f projected) {
        if (!contains(projected.x, projected.y) || view.transform(placement.face().normal()).z < .04f) return false;
        var surface = pick(projected.x, projected.y);
        return surface == null || projected.z >= surface.depth() - .012f;
    }

    private Scene scene() {
        return new Scene(view, center, full.shell.width / 2f + panX, originY() + panY, fit * zoom);
    }

    void draw(GuiGraphicsExtractor graphics, List<PhoneAccessories.Placement> placements,
              PhoneAccessories.Placement nextGhost, boolean blocked) {
        if (!java.util.Objects.equals(ghost, nextGhost) || ghostBlocked != blocked) {
            ghost = nextGhost;
            ghostBlocked = blocked;
            dirty = true;
        }
        long now = System.nanoTime();
        RenderBuffers target = now < refineAt || hinge.moving() ? interactive : full;
        if (active != target) {
            active = target;
            cameraChanged();
        }
        if (dirty || (animated || hinge.moving()) && now - physicsAt >= 16_000_000L) {
            float dt = (now - physicsAt) / 1_000_000_000f;
            if (hinge.moving()) {
                hinge.step(pendulum, flip, dt);
                if (!hinge.moving()) folding = null;
                updateView();
                shellDirty = true;
            }
            pendulum.step(0, 0, dt);
            physicsAt = now;
            animated = placements.stream().anyMatch(entry -> entry.style() == PhoneAccessories.Style.CHARM
                    || entry.style() == PhoneAccessories.Style.HOLOGRAPHIC)
                    || ghost != null && ghost.style() == PhoneAccessories.Style.HOLOGRAPHIC;
            redraw(target, placements, now);
            dirty = false;
        }
        int w = target.shell.width, h = target.shell.height;
        graphics.blit(RenderPipelines.GUI_TEXTURED, target.id, x, y, 0, 0, width, height, w, h, w, h);
    }

    private void redraw(RenderBuffers target, List<PhoneAccessories.Placement> placements, long now) {
        var shell = target.shell;
        var pose = folding;
        var scene = pose == null ? scene() : foldScene(pose);
        float sx = (float) shell.width / full.shell.width;
        float sy = (float) shell.height / full.shell.height;
        scene = scene.scaleTo(sx, sy);
        var movingScene = pose == null ? null : scene.rotateAround(pose.rotation(hinge.openness()), pose.hinge());
        if (shellDirty) {
            background(target, sx);
            var transparent = new ArrayList<Projected>();
            if (pose != null) {
                paintShell(shell, scene, pose.stationary(), transparent);
                paintShell(shell, movingScene, pose.moving(), transparent);
            } else if (model != null) {
                paintShell(shell, scene, model.surfaces(), transparent);
            }
            shell.finish(transparent);
            shellDirty = false;
        }
        var result = shell;
        if (pose != null || !placements.isEmpty() || ghost != null) {
            result = target.composite();
            System.arraycopy(shell.pixels, 0, result.pixels, 0, shell.pixels.length);
            System.arraycopy(shell.depth, 0, result.depth, 0, shell.depth.length);
            if (pose == null) {
                if (!placements.isEmpty()) result.accessories(scene, placements, pendulum, now, itemModels);
                if (ghost != null) result.ghost(scene, ghost, ghostBlocked, now, itemModels);
            } else {
                result.accessories(scene, pose.stationaryDesign(), pendulum, now, itemModels);
                result.accessories(movingScene, pose.movingDesign(), pendulum, now, itemModels);
            }
        }
        var texture = target.texture();
        result.uploadTo(texture.getPixels());
        texture.upload();
    }

    private static void paintShell(Raster shell, Scene scene, List<PhoneAccessoryModel.Surface> surfaces,
                                   List<Projected> transparent) {
        for (var face : surfaces) {
            shell.paint(scene, face.quad(), face.sprite(), face.uv(), transparent, face.lightEmission(), face.finish());
        }
    }

    private Scene foldScene(FoldingView pose) {
        float open = hinge.openness();
        boolean charm = hasCharm || pose.hasCharm();
        var origin = new Vector3f(pose.open().center()).lerp(pose.closedCenter(), 1 - open);
        float scale = fit(pose.closed(), charm) * (1 - open) + fit(pose.open(), charm) * open;
        float y = (full.shell.height - (charm ? scale * CHARM_CLEARANCE : 0)) / 2f + panY;
        return new Scene(view, origin, full.shell.width / 2f + panX, y, scale * zoom);
    }

    private void background(RenderBuffers target, float resolution) {
        var shell = target.shell;
        Arrays.fill(shell.depth, 0);
        if (target.backdrop != null) {
            System.arraycopy(target.backdrop, 0, shell.pixels, 0, target.backdrop.length);
            return;
        }
        int step = Math.max(5, Math.round(Math.max(8, fit / 16) * resolution));
        int pen = Math.max(1, shell.width / 540);
        for (int yy = 0; yy < shell.height; yy++) {
            float dy = (yy - .40f * shell.height) * 2 / shell.height;
            int row = yy * shell.width;
            for (int xx = 0; xx < shell.width; xx++) {
                float dx = (xx - .44f * shell.width) * 2 / shell.width;
                float glow = Math.max(0, 1 - .60f * dx * dx - .56f * dy * dy);
                boolean mark = grid && Math.floorMod(xx - shell.width / 2, step) < pen
                        && Math.floorMod(yy - shell.height / 2, step) < pen;
                int light = (int)(glow * glow * 22) + (mark ? 19 : 0);
                shell.pixels[row + xx] = 0xff000000 | (19 + light) << 16 | (22 + light) << 8 | (30 + light);
            }
        }
        if (grid) {
            int middleX = shell.width / 2, middleY = shell.height / 2;
            for (int i = 0; i < shell.width; i++) shell.pixels[middleY * shell.width + i] = 0xff455674;
            for (int i = 0; i < shell.height; i++) shell.pixels[i * shell.width + middleX] = 0xff455674;
        }
        target.backdrop = shell.pixels.clone();
    }

    void thumbnail(GuiGraphicsExtractor graphics, PhoneAccessories.Design design, int x, int y, int size) {
        int rows = Math.ceilDiv(PhoneAccessories.Design.CATALOG.size(), ATLAS_COLUMNS);
        if (thumbnails == null) {
            var image = new NativeImage(THUMB * ATLAS_COLUMNS, THUMB * rows, true);
            var icon = new Raster(THUMB, THUMB);
            for (var item : PhoneAccessories.Design.CATALOG) {
                Arrays.fill(icon.pixels, 0);
                Arrays.fill(icon.depth, 0);
                boolean charm = item.style == PhoneAccessories.Style.CHARM;
                var angle = new Matrix3f().rotateX(charm ? -.04f : -.39f).rotateY(charm ? .17f : .45f);
                var center = charm ? new Vector3f(0, -.143f, .04f) : new Vector3f(0, 0, .020f);
                var scene = new Scene(angle, center, THUMB / 2f, THUMB / 2f, charm ? 163 : 263);
                var entry = PhoneAccessories.Placement.at(item, PhoneAccessories.Face.POS_Z, new Vector3f(),
                        item.style == PhoneAccessories.Style.POPSOCKET ? 1 : 0, PhoneAccessories.Paint.ORIGINAL);
                icon.accessories(scene, List.of(entry), new PhoneAccessories.Pendulum(), 1_100_000_000L, itemModels);
                icon.copyTo(image, item.ordinal() % ATLAS_COLUMNS * THUMB, item.ordinal() / ATLAS_COLUMNS * THUMB);
            }
            thumbnails = new PhoneSmoothTexture("Phone accessory thumbnails", image);
            Minecraft.getInstance().getTextureManager().register(THUMBNAILS, thumbnails);
        }
        graphics.blit(RenderPipelines.GUI_TEXTURED, THUMBNAILS, x, y, design.ordinal() % ATLAS_COLUMNS * THUMB,
                design.ordinal() / ATLAS_COLUMNS * THUMB, size, size, THUMB, THUMB, THUMB * ATLAS_COLUMNS, THUMB * rows);
    }

    static void paintHandsetThumbnail(NativeImage image, PhoneAccessoryModel model, int x, int y,
                                      int size, boolean facingScreen) {
        var icon = new Raster(size, size);
        float yaw = facingScreen ? (float) Math.PI - .24f : -.22f;
        var angle = new Matrix3f().rotateX(-.09f).rotateY(yaw);
        var scene = new Scene(angle, model.center(), size / 2f, size / 2f, .86f * size / model.fitSize());
        var transparent = new ArrayList<Projected>();
        paintShell(icon, scene, model.surfaces(), transparent);
        icon.finish(transparent);
        icon.copyTo(image, x, y);
    }

    private record Vertex(float x, float y, float q, HandsetFinish.Reflection reflection) {}

    private record Scene(Matrix3f rotation, Vector3f center, float cx, float cy, float scale) {
        Scene scaleTo(float x, float y) {
            return new Scene(rotation, center, cx * x, cy * y, scale * Math.min(x, y));
        }

        Scene rotateAround(Quaternionf leaf, Vector3f hinge) {
            var localCenter = leaf.transformInverse(center.sub(hinge, new Vector3f())).add(hinge);
            return new Scene(new Matrix3f(rotation).rotate(leaf), localCenter, cx, cy, scale);
        }

        Vertex project(Vector3f point) {
            return project(point, null, HandsetFinish.NONE);
        }

        Vertex project(Vector3f point, Vector3f normal, HandsetFinish finish) {
            var camera = rotation.transform(point.sub(center, new Vector3f()));
            float q = 1 / (1 - camera.z * PERSPECTIVE);
            var reflection = finish.reflect(normal, -camera.x, -camera.y, 1 / PERSPECTIVE - camera.z);
            return new Vertex(cx + camera.x * scale * q, cy - camera.y * scale * q, q, reflection);
        }

        Vector3f direction(float x, float y, float z) {
            return rotation.transformTranspose(new Vector3f(x, y, z));
        }
    }

    private record Projected(Vertex a, Vertex b, Vertex c, Vertex d, int color, float light,
                             PhoneAccessoryModel.Sprite sprite, Vector2f[] uv, HandsetFinish finish) {
        float depth() { return a.q + b.q + c.q + d.q; }
    }

    private static final class RenderBuffers {
        final Identifier id;
        final Raster shell;
        private Raster composite;
        private int[] backdrop;
        private PhoneSmoothTexture texture;

        RenderBuffers(Identifier id, int width, int height) {
            this.id = id;
            shell = new Raster(width, height);
        }

        Raster composite() {
            if (composite == null) composite = new Raster(shell.width, shell.height);
            return composite;
        }

        PhoneSmoothTexture texture() {
            if (texture == null) {
                texture = new PhoneSmoothTexture("Phone accessory editor", new NativeImage(shell.width, shell.height, false));
                Minecraft.getInstance().getTextureManager().register(id, texture);
            }
            return texture;
        }

        void close() {
            if (texture != null) Minecraft.getInstance().getTextureManager().release(id);
        }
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
                   List<Projected> transparent, int lightEmission, HandsetFinish finish) {
            var normal = scene.rotation.transform(quad.normal());
            var point = scene.rotation.transform(quad.a().sub(scene.center, new Vector3f()));
            if (normal.z - PERSPECTIVE * normal.dot(point) < .00001f) return;
            float light = lightEmission == 15 ? 1f : .74f + Math.max(0, normal.dot(LIGHT)) * .34f;
            var surface = new Projected(scene.project(quad.a(), normal, finish), scene.project(quad.b(), normal, finish),
                    scene.project(quad.c(), normal, finish), scene.project(quad.d(), normal, finish),
                    quad.color(), light, sprite, uv, finish);
            if (quad.color() >>> 24 == 255) rasterize(surface);
            else transparent.add(surface);
        }

        void finish(List<Projected> transparent) {
            transparent.sort(Comparator.comparingDouble(Projected::depth));
            transparent.forEach(this::rasterize);
        }

        void accessories(Scene scene, List<PhoneAccessories.Placement> placements, PhoneAccessories.Pendulum pendulum,
                         long now, EnumMap<PhoneAccessories.VanillaItem, List<PhoneAccessoryModel.Surface>> models) {
            var mesh = PhoneAccessories.mesh(placements, pendulum.swing, pendulum.sway, pendulum.lift,
                    scene.direction(0, 0, 1), scene.direction(0, -1, 0), now);
            paintAccessories(scene, mesh, 255, false, models);
        }

        void ghost(Scene scene, PhoneAccessories.Placement ghost, boolean blocked, long now,
                   EnumMap<PhoneAccessories.VanillaItem, List<PhoneAccessoryModel.Surface>> models) {
            var mesh = PhoneAccessories.mesh(List.of(ghost), 0, 0, 0,
                    scene.direction(0, 0, 1), scene.direction(0, -1, 0), now);
            paintAccessories(scene, mesh, blocked ? 114 : 207, blocked, models);
        }

        private void paintAccessories(Scene scene, PhoneAccessories.Mesh mesh, int opacity, boolean blocked,
                                      EnumMap<PhoneAccessories.VanillaItem, List<PhoneAccessoryModel.Surface>> models) {
            var transparent = new ArrayList<Projected>();
            for (var part : mesh.quads()) {
                var quad = opacity == 255 ? part : new PhoneAccessories.Quad(part.a(), part.b(), part.c(), part.d(),
                        tintPreview(part.color(), opacity, blocked));
                paint(scene, quad, null, null, transparent, 0, HandsetFinish.NONE);
            }
            for (var item : mesh.items()) {
                for (var surface : models.computeIfAbsent(item.item(), PhoneAccessoryModel::itemSurfaces)) {
                    var quad = surface.posed(item, tintPreview(surface.quad().color(), opacity, blocked));
                    paint(scene, quad, surface.sprite(), surface.uv(), transparent, surface.lightEmission(), surface.finish());
                }
            }
            finish(transparent);
        }

        private static int tintPreview(int color, int opacity, boolean blocked) {
            int alpha = (color >>> 24) * opacity / 255;
            return alpha << 24 | (blocked ? 0x00ff786f : color & 0x00ffffff);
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
            var ra = a.reflection;
            var rb = b.reflection;
            var rc = c.reflection;
            var finish = part.finish;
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
                    if (finish != HandsetFinish.NONE) {
                        float su = (aq * ra.u() + bq * rb.u() + cq * rc.u()) / q;
                        float sv = (aq * ra.v() + bq * rb.v() + cq * rc.v()) / q;
                        float strength = (aq * ra.strength() + bq * rb.strength() + cq * rc.strength()) / q;
                        int highlight = Math.round(strength * finish.probe.sample(su, sv));
                        int reflected = blend(finish.color, color | 0xff000000, highlight);
                        color = alpha << 24 | reflected & 0x00ffffff;
                    }
                    depth[index] = q;
                    pixels[index] = alpha == 255 ? color : blend(color, pixels[index], alpha);
                }
            }
        }

        void copyTo(NativeImage image, int offsetX, int offsetY) {
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) image.setPixel(x + offsetX, y + offsetY, pixels[y * width + x]);
            }
        }

        void uploadTo(NativeImage image) {
            var target = MemoryUtil.memIntBuffer(image.getPointer(), pixels.length);
            for (int i = 0; i < pixels.length; i++) target.put(net.minecraft.util.ARGB.toABGR(pixels[i]));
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
        if (thumbnails != null) manager.release(THUMBNAILS);
        thumbnails = null;
        releaseViewport();
        itemModels.clear();
        cameraChanged();
    }

    private void releaseViewport() {
        if (full != null) full.close();
        if (interactive != null && interactive != full) interactive.close();
        full = interactive = active = null;
    }
}
