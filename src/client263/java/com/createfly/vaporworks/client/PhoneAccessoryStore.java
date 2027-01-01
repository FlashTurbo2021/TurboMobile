package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.ClientMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;
import org.joml.Vector3f;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public final class PhoneAccessoryStore {
    private static final int GEOMETRY_VERSION = 3;
    private static Path file;
    private static JsonObject designs = new JsonObject();
    private static final Map<String, FoldLayout> FOLDS = new HashMap<>();
    private static final Map<String, List<PhoneAccessories.Placement>> CASE_LAYOUTS = new HashMap<>();

    // Both positions have the same slots. Repainting, changing a cord and removing an item affect both.
    private record FoldLayout(List<PhoneAccessories.Placement> closed, List<PhoneAccessories.Placement> open) {
        List<PhoneAccessories.Placement> pose(boolean unfolded) { return unfolded ? open : closed; }
    }

    public static String profile(ItemStack stack) {
        var device = ClientMod.device(stack);
        if (device == null || !supported(device.model().id())) return "";
        String model = device.model().id();
        var data = stack.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
        return physical(model, Boolean.TRUE.equals(data.getBoolean(0)), false);
    }

    public static String physical(String model, boolean cased, boolean unfolded) {
        if (unfolded && PhoneHandMode.foldable(model)) return model + "_open";
        return cased && !model.equals(PhoneHandset.MI_9T) ? model + "_cased" : model;
    }

    public static boolean supported(String model) {
        return model.matches("handset_" + PhoneHandset.MODEL_NUMBER_PATTERN + "(?:_cased|_open)?");
    }

    public static List<PhoneAccessories.Placement> local(String profile) {
        if (!supported(profile) || Minecraft.getInstance().player == null) return List.of();
        load();
        String model = modelOf(profile);
        var hinge = PhoneFold.of(model);
        if (hinge == null) return saved(profile);
        var layout = FOLDS.computeIfAbsent(model, key -> loadFold(key, hinge));
        if (profile.endsWith("_cased")) {
            return CASE_LAYOUTS.computeIfAbsent(profile, key -> fitCase(key, layout.closed));
        }
        return layout.pose(profile.endsWith("_open"));
    }

    private static List<PhoneAccessories.Placement> saved(String profile) {
        return saved(designs, profile);
    }

    private static List<PhoneAccessories.Placement> saved(JsonObject source, String profile) {
        var value = source.get(profile);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? PhoneAccessories.decode(value.getAsString()) : List.of();
    }

    private static FoldLayout loadFold(String model, PhoneFold hinge) {
        var value = designs.get("fold_" + model);
        if (value != null && value.isJsonObject()) {
            var stored = value.getAsJsonObject();
            var closed = saved(stored, "closed");
            var open = saved(stored, "open");
            if (closed.size() == open.size()) return new FoldLayout(closed, open);
        }
        var oldClosed = saved(model);
        var oldCase = saved(model + "_cased");
        var oldOpen = saved(model + "_open");
        var closed = new ArrayList<PhoneAccessories.Placement>();
        var open = new ArrayList<PhoneAccessories.Placement>();
        if (oldClosed.isEmpty() && oldCase.isEmpty() && oldOpen.isEmpty()) return new FoldLayout(List.of(), List.of());
        try {
            var folded = shell(model);
            var unfolded = shell(model + "_open");
            migratePose(oldClosed, folded, unfolded, hinge, true, closed, open);
            var caseOnBareShell = oldCase.stream().map(entry -> folded.refit(entry, entry.point(), List.of()))
                    .filter(Objects::nonNull).toList();
            migratePose(caseOnBareShell, folded, unfolded, hinge, true, closed, open);
            migratePose(oldOpen, unfolded, folded, hinge, false, open, closed);
        } catch (RuntimeException error) {
            ClientMod.LOG.warn("Cannot migrate attachments on {}", model, error);
        }
        return new FoldLayout(List.copyOf(closed), List.copyOf(open));
    }

    private static void migratePose(List<PhoneAccessories.Placement> old, PhoneAccessoryModel source,
                                    PhoneAccessoryModel target, PhoneFold hinge, boolean opening,
                                    List<PhoneAccessories.Placement> here, List<PhoneAccessories.Placement> other) {
        for (var entry : old) {
            if (here.size() == PhoneAccessories.LIMIT) break;
            if (here.stream().anyMatch(known -> sameAppearance(known, entry) && known.overlaps(entry))) continue;
            var fitted = source.refit(entry, entry.point(), here);
            if (fitted == null) continue;
            var transferred = target.transfer(source, fitted, hinge, opening, other);
            if (transferred == null) continue;
            here.add(fitted);
            other.add(transferred);
        }
    }

    private static List<PhoneAccessories.Placement> fitCase(String profile, List<PhoneAccessories.Placement> closed) {
        if (closed.isEmpty()) return closed;
        try {
            var cased = shell(profile);
            var placements = new ArrayList<PhoneAccessories.Placement>(closed.size());
            for (var entry : closed) {
                var placed = cased.refit(entry, entry.point(), placements);
                placements.add(placed != null ? placed : entry);
            }
            return List.copyOf(placements);
        } catch (RuntimeException error) {
            ClientMod.LOG.warn("Cannot fit attachments to {}", profile, error);
            return closed;
        }
    }

    private static boolean sameAppearance(PhoneAccessories.Placement first, PhoneAccessories.Placement second) {
        return first.design() == second.design() && first.option() == second.option() && first.paint() == second.paint();
    }

    private static String modelOf(String profile) {
        return profile.substring(0, "handset_000".length());
    }

    private static PhoneAccessoryModel shell(String profile) {
        return PhoneAccessoryModel.load(profile, new PhoneHandset(modelOf(profile), null,
                profile.endsWith("_cased") ? 0xffffff : null));
    }

    public static boolean save(String profile, List<PhoneAccessories.Placement> items) {
        if (!supported(profile) || Minecraft.getInstance().player == null) return false;
        load();
        items = PhoneAccessories.onBody(items);
        var updated = designs.deepCopy();
        try {
            String model = modelOf(profile);
            var hinge = PhoneFold.of(model);
            FoldLayout layout = null;
            if (hinge == null) {
                if (items.isEmpty()) updated.remove(profile);
                else updated.addProperty(profile, PhoneAccessories.encode(items));
            } else {
                layout = editFold(profile, model, hinge, items);
                if (layout == null) return false;
                var stored = new JsonObject();
                stored.addProperty("closed", PhoneAccessories.encode(layout.closed));
                stored.addProperty("open", PhoneAccessories.encode(layout.open));
                updated.add("fold_" + model, stored);
            }
            PhoneClient.write(file, updated.toString());
            designs = updated;
            if (layout != null) {
                FOLDS.put(model, layout);
                CASE_LAYOUTS.remove(model + "_cased");
            }
            return true;
        } catch (IOException | RuntimeException error) {
            ClientMod.LOG.warn("Cannot save phone accessories", error);
            return false;
        }
    }

    private static FoldLayout editFold(String profile, String model, PhoneFold hinge,
                                       List<PhoneAccessories.Placement> items) {
        boolean opening = !profile.endsWith("_open");
        boolean cased = profile.endsWith("_cased");
        var previous = local(profile);
        var old = FOLDS.get(model);
        var here = new ArrayList<PhoneAccessories.Placement>(Collections.nCopies(items.size(), null));
        var other = new ArrayList<PhoneAccessories.Placement>(here);
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            for (int j = 0; j < previous.size(); j++) {
                // Appearance changes keep the paired anchor. The other slots never shift when one is edited.
                if (previous.get(j).design() != item.design() || !appearanceAt(previous.get(j), item).equals(item)) continue;
                here.set(i, appearanceAt(old.pose(!opening).get(j), item));
                other.set(i, appearanceAt(old.pose(opening).get(j), item));
                break;
            }
        }
        String sourceProfile = opening ? model : model + "_open";
        String targetProfile = opening ? model + "_open" : model;
        PhoneAccessoryModel source = null, target = null;
        for (int i = 0; i < items.size(); i++) {
            if (here.get(i) != null) continue;
            if (source == null) {
                source = shell(sourceProfile);
                target = shell(targetProfile);
            }
            var item = items.get(i);
            if (cased) item = source.refit(item, item.point(), here.stream().filter(Objects::nonNull).toList());
            if (item == null) return null;
            var mapped = target.transfer(source, item, hinge, opening, other.stream().filter(Objects::nonNull).toList());
            if (mapped == null) return null;
            here.set(i, item);
            other.set(i, mapped);
        }
        return opening ? new FoldLayout(List.copyOf(here), List.copyOf(other)) : new FoldLayout(List.copyOf(other), List.copyOf(here));
    }

    private static PhoneAccessories.Placement appearanceAt(PhoneAccessories.Placement anchor, PhoneAccessories.Placement item) {
        return new PhoneAccessories.Placement(item.style(), anchor.face(), anchor.x(), anchor.y(), anchor.z(),
                item.option(), item.variant(), item.paint());
    }

    private static void load() {
        Path path = PhoneClient.accessoriesPath();
        if (path.equals(file)) return;
        file = path;
        designs = new JsonObject();
        FOLDS.clear();
        CASE_LAYOUTS.clear();
        try {
            if (Files.isRegularFile(file) && Files.size(file) < 8192) {
                designs = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            }
        } catch (IOException | RuntimeException error) {
            ClientMod.LOG.warn("Cannot load phone accessories", error);
        }
        migrateGeometry();
    }

    private static void migrateGeometry() {
        var storedVersion = designs.get("geometry");
        int version = storedVersion != null && storedVersion.isJsonPrimitive() && storedVersion.getAsJsonPrimitive().isNumber()
                ? storedVersion.getAsInt() : 0;
        if (version >= GEOMETRY_VERSION) return;
        for (String profile : designs.keySet()) {
            if (!supported(profile)) continue;
            var entries = saved(profile);
            if (entries.isEmpty()) continue;
            String model = modelOf(profile);
            if (model.equals(PhoneHandset.MI_9T)) continue;
            var scale = PhoneModelDimensions.of(profile);
            var ratio = new Vector3f(scale.xFactor(), scale.yFactor(), scale.zFactor());
            if (version == 2) {
                var previous = switch (profile.replace("_cased", "")) {
                    // Version 2 used the Max mesh for both the Pro and the legacy alias.
                    case "handset_001" -> new Vector3f(.884691f, 1.017511f, .406103f);
                    case "handset_002" -> new Vector3f(1, 1, 1);
                    case "handset_008" -> new Vector3f(1.135744f, 1.27714f, .680026f);
                    case "handset_008_open" -> new Vector3f(1.190023f, 1.278945f, .615157f);
                    default -> new Vector3f(ratio);
                };
                ratio.div(previous);
            }
            var placements = new ArrayList<PhoneAccessories.Placement>();
            try {
                Integer caseColor = profile.endsWith("_cased") ? 0xffffff : null;
                var shell = PhoneAccessoryModel.load(profile, new PhoneHandset(model, null, caseColor));
                for (var entry : entries) {
                    var scaled = PhoneAccessories.Placement.at(entry.design(), entry.face(),
                            entry.point().mul(ratio), entry.option(), entry.paint());
                    var fitted = shell.refit(scaled, scaled.point(), placements);
                    placements.add(fitted != null ? fitted : scaled);
                }
                designs.addProperty(profile, PhoneAccessories.encode(placements));
            } catch (RuntimeException error) {
                ClientMod.LOG.warn("Cannot migrate handset attachments for {}", profile, error);
            }
        }
        designs.addProperty("geometry", GEOMETRY_VERSION);
    }

    private PhoneAccessoryStore() {}
}
