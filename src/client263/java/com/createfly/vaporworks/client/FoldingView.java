package com.createfly.vaporworks.client;

import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The editor uses the real open shell so the gaps, cameras and glass move with each leaf. */
record FoldingView(PhoneAccessoryModel open, PhoneAccessoryModel closed, boolean flip, Vector3f hinge,
                   List<PhoneAccessoryModel.Surface> stationary, List<PhoneAccessoryModel.Surface> moving,
                   List<PhoneAccessories.Placement> stationaryDesign, List<PhoneAccessories.Placement> movingDesign) {

    private record Vertex(Vector3f point, Vector2f uv) {}

    static FoldingView of(PhoneAccessoryModel open, PhoneAccessoryModel closed,
                          List<PhoneAccessories.Placement> design, boolean flip) {
        int axis = flip ? 1 : 0;
        var stationary = new ArrayList<PhoneAccessoryModel.Surface>();
        var moving = new ArrayList<PhoneAccessoryModel.Surface>();
        for (var surface : open.surfaces()) {
            var quad = surface.quad();
            var points = List.of(quad.a(), quad.b(), quad.c(), quad.d());
            if (points.stream().noneMatch(p -> p.get(axis) > 0)) {
                stationary.add(surface);
            } else if (points.stream().noneMatch(p -> p.get(axis) < 0)) {
                moving.add(surface);
            } else {
                clip(surface, points, axis, -1, stationary);
                clip(surface, points, axis, 1, moving);
            }
        }
        var stationaryDesign = new ArrayList<PhoneAccessories.Placement>();
        var movingDesign = new ArrayList<PhoneAccessories.Placement>();
        for (var attachment : design) {
            (attachment.point().get(axis) > 0 ? movingDesign : stationaryDesign).add(attachment);
        }
        var pivot = new Vector3f(0, 0, open.frontDepth() - .003f);
        return new FoldingView(open, closed, flip, pivot, stationary, moving, stationaryDesign, movingDesign);
    }

    private static void clip(PhoneAccessoryModel.Surface surface, List<Vector3f> points, int axis, int side,
                             List<PhoneAccessoryModel.Surface> layer) {
        var vertices = new ArrayList<Vertex>(5);
        for (int i = 0; i < 4; i++) {
            int next = (i + 1) % 4;
            var a = points.get(i);
            var b = points.get(next);
            float from = a.get(axis), to = b.get(axis);
            if (from * side >= 0) vertices.add(new Vertex(a, surface.uv()[i]));
            if (from * to < 0) {
                float t = from / (from - to);
                vertices.add(new Vertex(a.lerp(b, t, new Vector3f()), surface.uv()[i].lerp(surface.uv()[next], t, new Vector2f())));
            }
        }
        if (vertices.size() == 4) {
            append(surface, layer, vertices.get(0), vertices.get(1), vertices.get(2), vertices.get(3));
        } else {
            for (int i = 1; i + 1 < vertices.size(); i++) {
                append(surface, layer, vertices.getFirst(), vertices.get(i), vertices.get(i + 1), vertices.get(i + 1));
            }
        }
    }

    private static void append(PhoneAccessoryModel.Surface source, List<PhoneAccessoryModel.Surface> layer,
                               Vertex a, Vertex b, Vertex c, Vertex d) {
        var quad = new PhoneAccessories.Quad(a.point, b.point, c.point, d.point, source.quad().color());
        if (!quad.normal().isFinite()) return;
        layer.add(source.clipped(quad, new Vector2f[]{a.uv, b.uv, c.uv, d.uv}));
    }

    Quaternionf rotation(float openness) {
        float angle = (1 - openness) * (float) Math.PI;
        return flip ? new Quaternionf().rotationX(-angle) : new Quaternionf().rotationY(angle);
    }

    Vector3f closedCenter() {
        var center = open.center();
        center.setComponent(flip ? 1 : 0, -(flip ? open.height() : open.width()) / 4);
        center.z = hinge.z;
        return center;
    }

    boolean hasCharm() {
        return stationaryDesign.stream().anyMatch(a -> a.style() == PhoneAccessories.Style.CHARM)
                || movingDesign.stream().anyMatch(a -> a.style() == PhoneAccessories.Style.CHARM);
    }
}
