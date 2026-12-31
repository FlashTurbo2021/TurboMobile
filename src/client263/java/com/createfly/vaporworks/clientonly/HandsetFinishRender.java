package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.client.HandsetFinish;
import com.createfly.vaporworks.client.PhoneHandset;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.geometry.ItemQuads;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Adds specular highlights over the original tinted model, using the same display transform. */
public final class HandsetFinishRender implements SpecialModelRenderer<HandsetFinishRender.Mesh> {
    public static final HandsetFinishRender INSTANCE = new HandsetFinishRender();
    private static final Pattern HANDSET = Pattern.compile("(handset_" + PhoneHandset.MODEL_NUMBER_PATTERN + ")(?:_open)?");
    private static final float SURFACE_OFFSET = .00010f;
    private final IdentityHashMap<ItemQuads, Mesh> meshes = new IdentityHashMap<>();

    private record Face(BakedQuad quad, Vector3f normal, HandsetFinish finish) {}

    public record Mesh(Map<HandsetFinish.Probe, List<Face>> faces) {
        public boolean isEmpty() { return faces.isEmpty(); }
    }

    public static String handset(ItemStack stack) {
        var id = stack.get(DataComponents.ITEM_MODEL);
        if (id != null && id.getNamespace().equals("vaporworks")) {
            var matches = HANDSET.matcher(id.getPath());
            if (matches.matches()) return matches.group(1);
        }
        var renamed = ClientMod.device(stack);
        return renamed != null && renamed.model().kind().equals("phone") ? renamed.model().id() : "";
    }

    public synchronized Mesh mesh(ItemQuads quads, String handset) {
        var cached = meshes.get(quads);
        if (cached != null) return cached;
        var faces = new EnumMap<HandsetFinish.Probe, List<Face>>(HandsetFinish.Probe.class);
        for (var quad : quads.all()) {
            var finish = HandsetFinish.of(quad, handset);
            if (finish == HandsetFinish.NONE) continue;
            var normal = quad.position1().sub(quad.position0(), new Vector3f())
                    .cross(quad.position2().sub(quad.position0(), new Vector3f())).normalize();
            if (normal.isFinite()) faces.computeIfAbsent(finish.probe, key -> new ArrayList<>()).add(new Face(quad, normal, finish));
        }
        var mesh = new Mesh(faces);
        // Baked quad objects change on resource reload. Bound the number of retained meshes.
        if (meshes.size() >= 128) meshes.clear();
        meshes.put(quads, mesh);
        return mesh;
    }

    @Override
    public void submit(Mesh mesh, PoseStack pose, SubmitNodeCollector out, int light, int overlay, boolean foil, int outline) {
        if (mesh == null || mesh.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        int sky = LightCoordsUtil.sky(light) - (level == null ? 0 : level.getSkyDarken());
        float illumination = Math.clamp(Math.max(sky, LightCoordsUtil.block(light)) / 15f, 0, 1);
        float ambient = .07f + .93f * illumination * illumination;
        mesh.faces.forEach((probe, faces) -> submit(pose, out, faces, probe, ambient, overlay));
    }

    private static void submit(PoseStack pose, SubmitNodeCollector out, List<Face> faces, HandsetFinish.Probe probe,
                               float ambient, int overlay) {
        if (faces.isEmpty()) return;
        out.submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(probe.texture()), (transform, vertices) -> {
            var normal = new Vector3f();
            var inView = new Vector3f();
            var eyeRay = new Vector3f();
            for (var face : faces) {
                transform.transformNormal(face.normal, normal).normalize();
                transform.pose().transformPosition(face.quad.position0(), inView);
                if (normal.dot(inView) >= 0) continue;
                for (int i = 0; i < BakedQuad.VERTEX_COUNT; i++) {
                    var point = face.quad.position(i);
                    transform.pose().transformPosition(point, eyeRay).negate();
                    var reflected = face.finish.reflect(normal, eyeRay.x, eyeRay.y, eyeRay.z);
                    int alpha = Math.round(reflected.strength() * ambient * 255);
                    vertices.addVertex(transform, point.x() + SURFACE_OFFSET * face.normal.x,
                                    point.y() + SURFACE_OFFSET * face.normal.y, point.z() + SURFACE_OFFSET * face.normal.z)
                            .setColor(alpha << 24 | face.finish.color).setUv(reflected.u(), reflected.v())
                            .setOverlay(overlay).setLight(LightCoordsUtil.FULL_BRIGHT)
                            .setNormal(transform, face.normal.x, face.normal.y, face.normal.z);
                }
            }
        });
    }

    @Override
    public Mesh extractArgument(ItemStack stack) { return null; }

    @Override
    public void getExtents(Consumer<Vector3fc> points) {}
}
