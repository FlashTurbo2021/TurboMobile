package com.createfly.vaporworks.client;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class PhoneAccessoriesTest {
    public static void main(String[] args) {
        run();
        System.out.println("Phone accessories: placement codec, geometry and pendulum passed");
    }

    public static void run() {
        var items = new ArrayList<PhoneAccessories.Placement>();
        var styles = PhoneAccessories.Style.values();
        var sides = PhoneAccessories.Face.values();
        var rear = PhoneAccessories.Face.POS_Z;
        for (int i = 0; i < PhoneAccessories.LIMIT; i++) {
            var style = styles[i % styles.length];
            items.add(PhoneAccessories.Placement.at(style, rear,
                    new Vector3f(i * .05f, -.3f, .067f), (i + 1) % style.options));
        }
        String encoded = PhoneAccessories.encode(items);
        require(("vw/a1/002b/" + encoded).length() <= 50, "fits existing relay visual event");
        require(PhoneAccessories.decode(encoded).equals(items), "all placements survive transport");
        for (String invalid : List.of("+/..", "A", "A".repeat(39), "_wAAAA")) {
            require(PhoneAccessories.decode(invalid).isEmpty(), "reject malformed placement");
        }
        require(PhoneAccessories.decode("BYCAgA").equals(List.of(new PhoneAccessories.Placement(
                PhoneAccessories.Style.STICKER, PhoneAccessories.Face.POS_Z, 128, 128, 128))), "reads the original codec");
        var stickersOnGlass = List.of(PhoneAccessories.Style.STICKER, PhoneAccessories.Style.RESIN,
                        PhoneAccessories.Style.HOLOGRAPHIC).stream()
                .map(style -> new PhoneAccessories.Placement(style, PhoneAccessories.Face.NEG_Z, 128, 128, 128)).toList();
        var oldDesign = new ArrayList<>(stickersOnGlass);
        oldDesign.add(items.getFirst());
        require(PhoneAccessories.decode(PhoneAccessories.encode(oldDesign)).equals(List.of(items.getFirst())),
                "an older local or relayed design loses screen stickers and keeps rear placements");

        for (var design : PhoneAccessories.Design.CATALOG) {
            var paint = design.style.paintable() ? PhoneAccessories.Paint.PINK : PhoneAccessories.Paint.ORIGINAL;
            var entry = PhoneAccessories.Placement.at(design, rear, new Vector3f(), 0, paint);
            String saved = PhoneAccessories.encode(List.of(entry));
            require(PhoneAccessories.decode(saved).equals(List.of(entry)), "load variant and paint for " + design);
            require(PhoneAccessories.decode(saved.split("\\.", 2)[0]).getFirst().variant() == 0,
                    "the base codec still loads each accessory");
            require(PhoneAccessories.geometry(List.of(entry), 0, 0, new Vector3f(0, 0, 1), 0)
                    .stream().allMatch(quad -> quad.normal().isFinite()), "finite variant mesh for " + design);
        }
        var vinyl = PhoneAccessories.Placement.at(PhoneAccessories.Style.STICKER, rear, new Vector3f());
        var resinOnVinyl = PhoneAccessories.Placement.at(PhoneAccessories.Style.RESIN, rear, new Vector3f(.09f, 0, .04f));
        var distant = PhoneAccessories.Placement.at(PhoneAccessories.Style.RESIN, rear, new Vector3f(.30f, 0, 0));
        var aroundEdge = PhoneAccessories.Placement.at(PhoneAccessories.Style.STICKER, PhoneAccessories.Face.POS_X,
                new Vector3f(.04f, .01f, -.02f));
        require(vinyl.overlaps(resinOnVinyl) && resinOnVinyl.overlaps(vinyl)
                && vinyl.overlaps(aroundEdge) && !vinyl.overlaps(distant), "blocks overlap, including around the corner");

        for (var side : sides) {
            for (var style : styles) {
                var place = new PhoneAccessories.Placement(style, side, 128, 128, 128);
                var mesh = PhoneAccessories.geometry(List.of(place), .3f, -.2f, new Vector3f(0, 0, 1), 0);
                require(mesh.isEmpty() != style.attachesTo(side), "physical attachments stay on supported faces");
                for (var part : mesh) {
                    require(part.normal().isFinite() && part.normal().lengthSquared() > .99f, "each quad has a finite normal");
                }
            }
        }
        var holo = List.of(new PhoneAccessories.Placement(PhoneAccessories.Style.HOLOGRAPHIC,
                PhoneAccessories.Face.POS_Z, 128, 128, 128));
        var viewer = new Vector3f(0, 0, 1);
        require(PhoneAccessories.geometry(holo, 0, 0, viewer, 0).getFirst().color()
                != PhoneAccessories.geometry(holo, 0, 0, new Vector3f(1, 0, 0), 0).getFirst().color(), "hologram varies with angle");
        var hologram = PhoneAccessories.geometry(holo, 0, 0, viewer, 0);
        var shimmer = PhoneAccessories.geometry(holo, 0, 0, viewer, 1_250_000_000L);
        require(hologram.getLast().color() >>> 24 != shimmer.getLast().color() >>> 24,
                "holographic flecks flicker independently of the phone's motion");

        var resin = List.of(new PhoneAccessories.Placement(PhoneAccessories.Style.RESIN,
                PhoneAccessories.Face.POS_Z, 128, 128, 128));
        var dome = PhoneAccessories.geometry(resin, 0, 0, viewer, 0);
        require(dome.stream().anyMatch(quad -> quad.c().z > .04f)
                && dome.stream().anyMatch(quad -> quad.color() >>> 24 < 255), "resin has a raised dome and a glossy highlight");
        var flat = List.of(new PhoneAccessories.Placement(PhoneAccessories.Style.STICKER,
                PhoneAccessories.Face.POS_Z, 128, 128, 128));
        require(PhoneAccessories.geometry(flat, 0, 0, viewer, 0).stream().allMatch(quad -> quad.c().z < .007f),
                "2D vinyl stays flush with the surface");
        verifyMelonStickers();

        var charm = new PhoneAccessories.Placement(PhoneAccessories.Style.CHARM, PhoneAccessories.Face.POS_Z, 128, 128, 128, 1);
        var shortCord = PhoneAccessories.geometry(List.of(charm), 0, 0, viewer, 0);
        var longCord = PhoneAccessories.geometry(List.of(charm.nextOption()), 0, 0, viewer, 0);
        require(lowest(longCord) < lowest(shortCord) - .11f, "the longer cord lowers the 3D charm");
        var turned = PhoneAccessories.geometry(List.of(charm), 0, 0, viewer, new Vector3f(1, 0, 0), 0);
        require(turned.getLast().c().x > .12f, "gravity still pulls the cord down when the viewport turns");
        var swinging = PhoneAccessories.geometry(List.of(charm), .4f, .3f, viewer, 0);
        require(!swinging.getLast().c().equals(shortCord.getLast().c()), "the cord and charm change with the pendulum");

        var grip = new PhoneAccessories.Placement(PhoneAccessories.Style.POPSOCKET, PhoneAccessories.Face.POS_Z, 128, 128, 128);
        require(highestDepth(PhoneAccessories.geometry(List.of(grip.nextOption()), 0, 0, viewer, 0))
                        > highestDepth(PhoneAccessories.geometry(List.of(grip), 0, 0, viewer, 0)) + .05f,
                "opening the popsocket extends the neck");

        var pendulum = new PhoneAccessories.Pendulum();
        pendulum.step(12, -9, .05f);
        require(pendulum.swing > 0 && pendulum.sway < 0, "pendulum responds to motion on both axes");
        pendulum.impact(5);
        pendulum.step(0, 0, 0, .05f);
        var lifted = PhoneAccessories.geometry(List.of(charm), 0, 0, pendulum.lift, viewer, new Vector3f(0, -1, 0), 0);
        require(pendulum.lift > .1f && lowest(lifted) > lowest(shortCord) + .002f,
                "vertical impact bows the cord and lifts the charm");
        for (int i = 0; i < 150; i++) pendulum.step(0, 0, .02f);
        require(Math.abs(pendulum.swing) < .001f && Math.abs(pendulum.sway) < .001f
                && Math.abs(pendulum.lift) < .001f, "pendulum settles");
    }

    private static void verifyMelonStickers() {
        var oldIcePop = PhoneAccessories.decode("BYCAgA.kA").getFirst();
        require(oldIcePop.design() == PhoneAccessories.Design.VINYL_MELON_BLOCK, "saved ice pop becomes the melon block sticker");
        var viewer = new Vector3f(0, 0, 1);
        var down = new Vector3f(0, -1, 0);
        for (var design : List.of(PhoneAccessories.Design.VINYL_MELON, PhoneAccessories.Design.VINYL_MELON_BLOCK,
                PhoneAccessories.Design.RESIN_MELON, PhoneAccessories.Design.FOIL_MELON)) {
            var placement = PhoneAccessories.Placement.at(design, PhoneAccessories.Face.POS_Z, new Vector3f(), 2,
                    PhoneAccessories.Paint.ORIGINAL);
            var mesh = PhoneAccessories.mesh(List.of(placement), 0, 0, 0, viewer, down, 0);
            require(mesh.items().size() == 1, "sticker has a single vanilla item surface");
            var item = mesh.items().getFirst();
            var expected = design == PhoneAccessories.Design.VINYL_MELON_BLOCK
                    ? PhoneAccessories.VanillaItem.MELON : PhoneAccessories.VanillaItem.SLICE;
            require(item.item() == expected && item.right().y > .99f, "vanilla sticker follows the saved rotation");
            if (placement.style() == PhoneAccessories.Style.STICKER) {
                require(mesh.quads().isEmpty() && item.center().z < .007f, "vinyl uses only the flush vanilla model");
            } else if (placement.style() == PhoneAccessories.Style.RESIN) {
                require(item.center().z > .015f && !mesh.quads().isEmpty(), "resin has thickness and a highlight");
            } else {
                var shifted = PhoneAccessories.mesh(List.of(placement), 0, 0, 0, viewer, down, 1_250_000_000L);
                require(shifted.items().equals(mesh.items()) && shifted.quads().getFirst().color() != mesh.quads().getFirst().color(),
                        "holographic flecks change while the Minecraft texture stays in place");
            }
        }
    }

    private static double lowest(List<PhoneAccessories.Quad> mesh) {
        return mesh.stream().mapToDouble(quad -> quad.c().y).min().orElseThrow();
    }

    private static double highestDepth(List<PhoneAccessories.Quad> mesh) {
        return mesh.stream().mapToDouble(quad -> quad.c().z).max().orElseThrow();
    }

    private static void require(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }

    private PhoneAccessoriesTest() {}
}
