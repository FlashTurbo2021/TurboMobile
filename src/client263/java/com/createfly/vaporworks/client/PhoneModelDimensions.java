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
    public record Scale(float xFactor, float yFactor, float zFactor, float rear) {
        public float x(float value) { return 8 + (value - 8) * xFactor; }
        public float y(float value) { return 8 + (value - 8) * yFactor; }
        public float z(float value) { return 8 + (value - 8) * zFactor; }
    }

    private static final Scale STOCK = new Scale(1, 1, 1, 9.10f);
    private static final Scale MI_9T = new Scale(1, 1, 1, 8.49f);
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
                    profiles.put(entry.getKey(), new Scale(values.get(0).getAsFloat(), values.get(1).getAsFloat(),
                            values.get(2).getAsFloat(), values.get(3).getAsFloat()));
                }
            }
        } catch (IOException | RuntimeException error) {
            ClientMod.LOG.warn("Cannot load handset dimensions", error);
        }
        return Map.copyOf(profiles);
    }

    private PhoneModelDimensions() {}
}
