package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.ClientMod;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomModelData;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class PhoneAccessoryStore {
    private static Path file;
    private static JsonObject designs = new JsonObject();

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
        return model.matches("handset_0(?:0[1-9]|1[0-4])(?:_cased|_open)?");
    }

    public static List<PhoneAccessories.Placement> local(String profile) {
        if (!supported(profile) || Minecraft.getInstance().player == null) return List.of();
        load();
        var value = designs.get(profile);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? PhoneAccessories.decode(value.getAsString()) : List.of();
    }

    public static boolean save(String profile, List<PhoneAccessories.Placement> items) {
        if (!supported(profile) || Minecraft.getInstance().player == null) return false;
        load();
        items = PhoneAccessories.onBody(items);
        var updated = designs.deepCopy();
        if (items.isEmpty()) updated.remove(profile);
        else updated.addProperty(profile, PhoneAccessories.encode(items));
        try {
            PhoneClient.write(file, updated.toString());
            designs = updated;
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
        try {
            if (Files.isRegularFile(file) && Files.size(file) < 8192) {
                designs = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            }
        } catch (IOException | RuntimeException error) {
            ClientMod.LOG.warn("Cannot load phone accessories", error);
        }
    }

    private PhoneAccessoryStore() {}
}
