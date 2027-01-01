package com.createfly.vaporworks.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.gui.render.pip.GuiEntityRenderer;
import net.minecraft.client.gui.render.pip.GuiSkinRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.List;

/** Renders the existing phone apps into the display material on the held model. */
public final class PhoneHandDisplay {
    private static final GuiRenderState GUI = new GuiRenderState();
    private static final WindowRenderState WINDOW = new WindowRenderState();
    private static TextureTarget target;
    private static GuiRenderer renderer;
    private static boolean drawing;
    private static final Matrix4f inverseFace = new Matrix4f();
    private static float left, right, bottom, top, depth;
    private static boolean positioned;
    private static long nextLauncherFrame;
    private static int launcherPage, launcherFocus;
    private static boolean launcherLocked, launcherAnimating;
    private static PhoneScreen frameOwner;

    private PhoneHandDisplay() {}

    public static boolean active() {
        var mc = Minecraft.getInstance();
        return mc.options.getCameraType().isFirstPerson()
                && mc.gui.screen() instanceof PhoneScreen phone && phone.handDisplay();
    }

    private static boolean launcherActive() {
        return PhoneHandMode.raised() && PhoneHandMode.launcher() != null
                && PhoneCallView.showingHandMenu() && !PhoneCallView.showingCallHandset();
    }

    static RenderTarget frame() {
        var screen = active() ? Minecraft.getInstance().gui.screen()
                : launcherActive() ? PhoneHandMode.launcher() : null;
        return screen != null && screen == frameOwner ? target : null;
    }

    public static boolean hasClockIsland() {
        return frame() != null && frameOwner.showClockIsland();
    }

    public static float aspect() {
        var phone = (PhoneScreen) Minecraft.getInstance().gui.screen();
        return (float) Math.max(1, phone.handWidth()) / Math.max(1, phone.handHeight());
    }

    public static void render() {
        var mc = Minecraft.getInstance();
        var current = mc.gui.screen() instanceof PhoneScreen phone ? phone : null;
        boolean snapshot = current != null && current.screenCaptureRequested();
        boolean app = active();
        if (!snapshot && ((!app && !launcherActive()) || !PhoneCallView.inHand())) {
            positioned = false;
            frameOwner = null;
            if (target != null) {
                target.destroyBuffers();
                target = null;
            }
            return;
        }
        var phone = app || snapshot ? current : PhoneHandMode.launcher();
        int width, height;
        if (app || snapshot) {
            width = phone.handWidth();
            height = phone.handHeight();
        } else {
            float aspect = com.createfly.vaporworks.clientonly.CallHandsetVisual.displayAspect(
                    PhoneCallView.handset(mc.player).model(), PhoneHandMode.unfolded());
            width = Math.max(236, Math.round(440 * aspect));
            height = Math.round(width / aspect);
        }
        if (width <= 0 || height <= 0) return;
        if (!app && !snapshot) {
            long now = System.nanoTime();
            int page = PhoneLauncherGrid.view(PhoneHandMode.group(), PhoneHandMode.columns()), focus = PhoneHandMode.focus();
            boolean locked = PhoneHandMode.locked();
            boolean animating = !locked && phone.handPageAnimating();
            if (frameOwner == phone && target != null && target.width == width && target.height == height
                    && page == launcherPage && focus == launcherFocus && locked == launcherLocked
                    && !animating && !launcherAnimating && now < nextLauncherFrame) return;
            launcherPage = page;
            launcherFocus = focus;
            launcherLocked = locked;
            launcherAnimating = animating;
            nextLauncherFrame = now + 100_000_000;
        }
        if (renderer == null) {
            renderer = new GuiRenderer(GUI, mc.gameRenderer.featureRenderDispatcher(), List.of(
                    new GuiEntityRenderer(mc.getEntityRenderDispatcher()), new GuiSkinRenderer()));
        }
        if (target == null || target.width != width || target.height != height) {
            if (target != null) target.destroyBuffers();
            target = new TextureTarget("Held phone apps", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        }
        WINDOW.width = width;
        WINDOW.height = height;
        WINDOW.guiScale = 1;
        // The extractor uses these dimensions to initialize its scissor stack.
        var graphics = new GuiGraphicsExtractor(mc, GUI, -10000, -10000) {
            @Override public int guiWidth() { return WINDOW.width; }
            @Override public int guiHeight() { return WINDOW.height; }
        };
        if (app || snapshot) phone.extractHandDisplay(graphics);
        else phone.extractHandLauncher(graphics, width, height);
        var oldProjection = RenderSystem.getProjectionMatrixBuffer();
        var oldType = RenderSystem.getProjectionType();
        try {
            RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                    target.getColorTexture(), new org.joml.Vector4f(.063f, .071f, .098f, 1), target.getDepthTexture(), 0);
            drawing = true;
            renderer.render();
            frameOwner = phone;
            if (snapshot) phone.readScreenCapture(target);
        } finally {
            drawing = false;
            RenderSystem.setProjectionMatrix(oldProjection, oldType);
        }
    }

    public static void close() {
        frameOwner = null;
        if (target != null) {
            target.destroyBuffers();
            target = null;
        }
        if (renderer != null) {
            renderer.close();
            renderer = null;
        }
    }

    public static RenderTarget guiTarget(RenderTarget original) { return drawing ? target : original; }

    public static WindowRenderState guiWindow(WindowRenderState original) { return drawing ? WINDOW : original; }

    public static void locate(Matrix4f clipFromFace, float l, float r, float b, float t, float z) {
        inverseFace.set(clipFromFace).invert();
        left = l;
        right = r;
        bottom = b;
        top = t;
        depth = z;
        positioned = true;
    }

    static Vector3f pointer(double x, double y) {
        if (!positioned) return new Vector3f(-1, -1, 0);
        var window = Minecraft.getInstance().getWindow();
        float nx = (float) (x * 2 / window.getGuiScaledWidth() - 1);
        float ny = (float) (1 - y * 2 / window.getGuiScaledHeight());
        var near = inverseFace.transformProject(new Vector3f(nx, ny, .75f));
        var ray = inverseFace.transformProject(new Vector3f(nx, ny, .25f)).sub(near);
        if (Math.abs(ray.z) < 1e-6f) return new Vector3f(-1, -1, 0);
        near.fma((depth - near.z) / ray.z, ray);
        return new Vector3f((near.x - left) / (right - left), (top - near.y) / (top - bottom), 0);
    }
}
