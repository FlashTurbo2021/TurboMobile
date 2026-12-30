package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3f;
import org.joml.Quaternionfc;
import org.joml.Vector3f;

import java.util.Arrays;

/** A depth-buffered perspective scene rendered into a phone texture. */
final class PhoneArcadeScene {
    static final int WIDTH = 448, HEIGHT = 560;
    private static final float LEN = 375;
    private static final Vector3f LIGHT = new Vector3f(-.43f, .84f, -.34f).normalize();
    private static final int SPHERE_BANDS = 10, SPHERE_SECTORS = 16;
    private static final Vector3f[][] SPHERE = sphereVertices();

    private final Identifier id;
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private final float[] depth = new float[pixels.length];
    private final Matrix3f model = new Matrix3f();
    private final Vector3f camera = new Vector3f();
    private final Vector3f normal = new Vector3f();
    private final Vector3f scratch = new Vector3f();
    private final Vector3f transformed = new Vector3f();
    private PhoneSmoothTexture texture;
    private float cos, sin;
    private int haze;

    private record Point(float x, float y, float q) {}

    PhoneArcadeScene(String name) { id = Identifier.fromNamespaceAndPath("vaporworks", "dynamic/arcade_" + name); }

    void start(float x, float y, float z, double pitch, int top, int horizon, int haze) {
        camera.set(x, y, z);
        cos = (float) Math.cos(pitch);
        sin = (float) Math.sin(pitch);
        this.haze = haze;
        model.identity();
        Arrays.fill(depth, 0);
        for (int line = 0; line < HEIGHT; line++) {
            int color = blend(top, horizon, Math.min(1, line / (HEIGHT * .66f)));
            if (line > HEIGHT * .66f) color = blend(horizon, haze, (line - HEIGHT * .66f) / (HEIGHT * .34f));
            Arrays.fill(pixels, line * WIDTH, (line + 1) * WIDTH, color);
        }
    }

    void rotateBoard(double yaw) { model.rotationY((float) yaw); }

    static Vector3f pointOnBoard(double u, double v, double height, double pitch, double yaw, double distance) {
        double cos = Math.cos(pitch), sin = Math.sin(pitch);
        double x = (u - .5) * WIDTH / LEN;
        double heightInView = (.5 - v) * HEIGHT / LEN;
        double depth = heightInView * sin + cos;
        double length = (height - distance * sin) / (heightInView * cos - sin);
        return new Vector3f((float)(x * length), (float)height, (float)(depth * length - distance * cos))
                .rotateY((float)-yaw);
    }

    void sun(int x, int y, int radius, int color) {
        for (int row = Math.max(0, y - radius); row < Math.min(HEIGHT, y + radius); row++) {
            int half = (int) Math.sqrt(radius * radius - (row - y) * (row - y));
            for (int col = Math.max(0, x - half); col < Math.min(WIDTH, x + half); col++) {
                double weight = 1 - Math.hypot(col - x, row - y) / radius;
                int at = row * WIDTH + col;
                pixels[at] = blend(pixels[at], color, (float) Math.min(1, weight * 3));
            }
        }
    }

    private Point project(Vector3f at) {
        model.transform(at, transformed).sub(camera);
        float distance = transformed.z * cos - transformed.y * sin;
        if (distance < .12f) return null;
        float q = 1 / distance;
        return new Point(WIDTH * .5f + transformed.x * LEN * q,
                HEIGHT * .5f - (transformed.y * cos + transformed.z * sin) * LEN * q, q);
    }

    private static Vector3f v(double x, double y, double z) { return new Vector3f((float) x, (float) y, (float) z); }

    void ground(double x, double y, double z, double toX, double toZ, int color) {
        face(v(x,y,z), v(x,y,toZ), v(toX,y,toZ), v(toX,y,z), color);
    }

    void box(double x, double y, double z, double width, double height, double length, int color) {
        float ax = (float) (x - width / 2), bx = (float) (x + width / 2);
        float az = (float) (z - length / 2), bz = (float) (z + length / 2);
        float ay = (float) y, by = (float) (y + height);
        var a = new Vector3f(ax, ay, az); var b = new Vector3f(bx, ay, az);
        var c = new Vector3f(bx, ay, bz); var d = new Vector3f(ax, ay, bz);
        var e = new Vector3f(ax, by, az); var f = new Vector3f(bx, by, az);
        var g = new Vector3f(bx, by, bz); var h = new Vector3f(ax, by, bz);
        face(a,e,f,b,color); face(b,f,g,c,color); face(c,g,h,d,color); face(d,h,e,a,color); face(e,h,g,f,color);
    }

    void ring(double x, double y, double z, double inner, double outer, int color) {
        for (int i = 0; i < 32; i++) {
            double a = i * Math.TAU / 32, b = (i + 1) * Math.TAU / 32;
            face(radial(x,y,z,a,inner), radial(x,y,z,b,inner), radial(x,y,z,b,outer), radial(x,y,z,a,outer), color);
        }
    }

    void cylinder(double x, double y, double z, double radius, double height, int color) {
        for (int i = 0; i < 16; i++) {
            double a = i * Math.TAU / 16, b = (i + 1) * Math.TAU / 16;
            face(radial(x,y,z,b,radius), radial(x,y,z,a,radius), radial(x,y+height,z,a,radius), radial(x,y+height,z,b,radius), color);
            face(v(x,y+height,z), radial(x,y+height,z,b,radius), radial(x,y+height,z,a,radius), null, color);
        }
    }

    private static Vector3f radial(double x, double y, double z, double angle, double radius) {
        return v(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius);
    }

    void sphere(double x, double y, double z, double radius, Quaternionfc roll, int color, int stripe) {
        var center = v(x,y,z);
        for (int i = 0; i < SPHERE_BANDS; i++) {
            for (int j = 0; j < SPHERE_SECTORS; j++) {
                int next = (j + 1) % SPHERE_SECTORS;
                int paint = i == 3 || i == 7 && (j < 4 || j > 11) ? stripe : color;
                face(ballVertex(i,j,center,radius,roll), ballVertex(i,next,center,radius,roll),
                        ballVertex(i+1,next,center,radius,roll), ballVertex(i+1,j,center,radius,roll), paint);
            }
        }
    }

    private static Vector3f ballVertex(int i, int j, Vector3f center, double radius, Quaternionfc roll) {
        var point = new Vector3f(SPHERE[i][j]);
        if (roll != null) roll.transform(point);
        return point.mul((float) radius).add(center);
    }

    private static Vector3f[][] sphereVertices() {
        var result = new Vector3f[SPHERE_BANDS + 1][SPHERE_SECTORS];
        for (int i = 0; i <= SPHERE_BANDS; i++) {
            double angle = .001 + i * (Math.PI - .002) / SPHERE_BANDS;
            for (int j = 0; j < SPHERE_SECTORS; j++) {
                double azimuth = j * Math.TAU / SPHERE_SECTORS;
                result[i][j] = v(Math.sin(angle) * Math.cos(azimuth), Math.cos(angle), Math.sin(angle) * Math.sin(azimuth));
            }
        }
        return result;
    }

    private void face(Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
        b.sub(a, normal).cross(c.sub(a, scratch));
        if (normal.lengthSquared() < 1e-10f) return;
        model.transform(normal.normalize());
        model.transform(a, scratch);
        if (camera.sub(scratch, transformed).dot(normal) <= 0) return;
        Point pa = project(a), pb = project(b), pc = project(c);
        if (pa == null || pb == null || pc == null) return;
        Point pd = d == null ? null : project(d);
        float brightness = .70f + .38f * Math.max(0, normal.dot(LIGHT));
        int lit = blend(shade(color, brightness), haze, Math.clamp((1 / pc.q - 14) / 55, 0, .88f));
        triangle(pa,pb,pc,lit);
        if (pd != null) triangle(pa,pc,pd,lit);
    }

    private void triangle(Point a, Point b, Point c, int color) {
        float abX = b.x - a.x, abY = b.y - a.y, acX = c.x - a.x, acY = c.y - a.y;
        float area = abX * acY - abY * acX;
        if (Math.abs(area) < .001f) return;
        int left = Math.max(0, (int) Math.floor(Math.min(a.x, Math.min(b.x,c.x))));
        int right = Math.min(WIDTH - 1, (int) Math.ceil(Math.max(a.x, Math.max(b.x,c.x))));
        int top = Math.max(0, (int) Math.floor(Math.min(a.y, Math.min(b.y,c.y))));
        int bottom = Math.min(HEIGHT - 1, (int) Math.ceil(Math.max(a.y, Math.max(b.y,c.y))));
        float uStep = acY / area, vStep = -abY / area;
        for (int y = top; y <= bottom; y++) {
            float dy = y + .5f - a.y, dx = left + .5f - a.x;
            float u = (dx * acY - dy * acX) / area, v = (abX * dy - abY * dx) / area;
            for (int x = left; x <= right; x++, u += uStep, v += vStep) {
                if (u < -.0001f || v < -.0001f || u + v > 1.0001f) continue;
                float q = a.q + u * (b.q - a.q) + v * (c.q - a.q);
                int at = y * WIDTH + x;
                if (q <= depth[at]) continue;
                depth[at] = q;
                pixels[at] = color;
            }
        }
    }

    private static int shade(int color, float light) {
        int r = Math.min(255, (int) ((color >> 16 & 255) * light));
        int g = Math.min(255, (int) ((color >> 8 & 255) * light));
        int b = Math.min(255, (int) ((color & 255) * light));
        return 0xff000000 | r << 16 | g << 8 | b;
    }

    private static int blend(int a, int b, float weight) {
        int r = (int) ((a >> 16 & 255) * (1 - weight) + (b >> 16 & 255) * weight);
        int g = (int) ((a >> 8 & 255) * (1 - weight) + (b >> 8 & 255) * weight);
        int blue = (int) ((a & 255) * (1 - weight) + (b & 255) * weight);
        return 0xff000000 | r << 16 | g << 8 | blue;
    }

    void draw(GuiGraphicsExtractor graphics, PhoneArcadeInput.Bounds bounds) {
        if (texture == null) {
            texture = new PhoneSmoothTexture("Phone arcade scene", new NativeImage(WIDTH, HEIGHT, false));
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
        var image = texture.getPixels();
        for (int y = 0; y < HEIGHT; y++) for (int x = 0; x < WIDTH; x++) image.setPixel(x,y,pixels[y * WIDTH + x]);
        texture.upload();
        graphics.blit(RenderPipelines.GUI_TEXTURED, id, bounds.x(), bounds.y(), 0, 0,
                bounds.width(), bounds.height(), WIDTH, HEIGHT, WIDTH, HEIGHT, -1);
    }
}
