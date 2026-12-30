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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PhoneAccessoryStore {
    private static final int GEOMETRY_VERSION = 3;
    private static Path file;
    private static JsonObject designs = new JsonObject();
    private static final Map<String, List<PhoneAccessories.Placement>> FOLD_LAYOUTS = new HashMap<>();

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
        if (designs.has(profile)) return saved(profile);
        return FOLD_LAYOUTS.computeIfAbsent(profile, PhoneAccessoryStore::otherFoldLayout);
    }

    private static List<PhoneAccessories.Placement> saved(String profile) {
        var value = designs.get(profile);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? PhoneAccessories.decode(value.getAsString()) : List.of();
    }

    private static List<PhoneAccessories.Placement> otherFoldLayout(String profile) {
        String model = profile.substring(0, "handset_000".length());
        var fold = PhoneFold.of(model);
        if (fold == null) return List.of();
        boolean opening = profile.endsWith("_open");
        String other = opening ? model : model + "_open";
        var charms = charms(other);
        if (opening && charms.isEmpty()) {
            other = model + "_cased";
            charms = charms(other);
        }
        if (charms.isEmpty()) return List.of();
        try {
            var source = PhoneAccessoryModel.load(other, new PhoneHandset(model, null, other.endsWith("_cased") ? 0xffffff : null));
            var target = PhoneAccessoryModel.load(profile, new PhoneHandset(model, null, profile.endsWith("_cased") ? 0xffffff : null));
            var transferred = new ArrayList<PhoneAccessories.Placement>();
            for (var charm : charms) {
                var placed = target.transferCharm(source, charm, fold, opening, transferred);
                if (placed != null) transferred.add(placed);
            }
            return List.copyOf(transferred);
        } catch (RuntimeException error) {
            ClientMod.LOG.warn("Cannot fit the cord to fold layout {}", profile, error);
            return List.of();
        }
    }

    private static List<PhoneAccessories.Placement> charms(String profile) {
        return saved(profile).stream().filter(entry -> entry.style() == PhoneAccessories.Style.CHARM).toList();
    }

    public static boolean save(String profile, List<PhoneAccessories.Placement> items) {
        if (!supported(profile) || Minecraft.getInstance().player == null) return false;
        load();
        items = PhoneAccessories.onBody(items);
        var updated = designs.deepCopy();
        if (items.isEmpty() && otherFoldLayout(profile).isEmpty()) updated.remove(profile);
        else updated.addProperty(profile, PhoneAccessories.encode(items));
        try {
            PhoneClient.write(file, updated.toString());
            designs = updated;
            FOLD_LAYOUTS.clear();
            return true;
        } catch (IOException error) {
            ClientMod.LOG.warn("Cannot save phone accessories", error);
            return false;
        }
    }

    private static void load() {
        Path path = PhoneClient.accessoriesPath();
        if (path.equals(file)) return;
        file = path;
        designs = new JsonObject();
        FOLD_LAYOUTS.clear();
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
            String model = profile.substring(0, "handset_000".length());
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
