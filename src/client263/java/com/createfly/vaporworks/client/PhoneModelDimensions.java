package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.ClientMod;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/** Calibration generated alongside the handheld meshes. */
public final class PhoneModelDimensions {
    public record Display(float left, float bottom, float right, float top, float depth, float corner) {}

    public record Scale(float xFactor, float yFactor, float zFactor, float rear, float handFit, Display display) {}

    private static final Scale STOCK = new Scale(1, 1, 1, 9.10f, 1,
            new Display(3.72f, .20f, 12.28f, 15.80f, 6.58f, .70f));
    private static final Scale MI_9T = new Scale(1, 1, 1, 8.49f, 1,
            new Display(4.57f, .44f, 11.43f, 15.70f, 7.51f, .55f));
    private static final Map<String, Scale> PROFILES = load();

    public static Scale of(String profile) {
        if (profile.endsWith("_cased")) profile = profile.substring(0, profile.length() - "_cased".length());
        return profile.equals(PhoneHandset.MI_9T) ? MI_9T : PROFILES.getOrDefault(profile, STOCK);
    }

    public static Scale of(String model, boolean unfolded) {
        return of(unfolded && PhoneHandMode.foldable(model) ? model + "_open" : model);
    }

    private static Map<String, Scale> load() {
        var profiles = new HashMap<String, Scale>();
        try (var stream = PhoneModelDimensions.class.getResourceAsStream("/assets/vaporworks/phone_mesh_sizes.json")) {
            if (stream == null) throw new IOException("Missing handset calibration");
            try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                var json = JsonParser.parseReader(reader).getAsJsonObject();
                for (var entry : json.entrySet()) {
                    var values = entry.getValue().getAsJsonArray();
                    var display = new Display(values.get(6).getAsFloat(), values.get(7).getAsFloat(),
                            values.get(8).getAsFloat(), values.get(9).getAsFloat(), values.get(4).getAsFloat(),
                            values.get(10).getAsFloat());
                    profiles.put(entry.getKey(), new Scale(values.get(0).getAsFloat(), values.get(1).getAsFloat(),
                            values.get(2).getAsFloat(), values.get(3).getAsFloat(), values.get(5).getAsFloat(), display));
                }
            }
        } catch (IOException | RuntimeException error) {
            ClientMod.LOG.warn("Cannot load handset dimensions", error);
        }
        return Map.copyOf(profiles);
    }

    private PhoneModelDimensions() {}
}
