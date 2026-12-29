package com.createfly.vaporworks.clientonly;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Properties;
import java.util.UUID;

/** Optional room-scoped badge for the player list. */
public final class ModRoster {
    private static final String PREFIX = "turbomobile:roster/";
    private static final long REFRESH = 5_000_000_000L;
    private static final long LIFETIME = 15_000_000_000L;
    private static final HashMap<UUID, Entry> REMOTE = new HashMap<>();

    private static Object connection;
    private static String scope = "";
    private static boolean loaded, share, showOthers = true, advertised;
    private static long next;
    private record Entry(String name, long expires) {}

    private ModRoster() {}

    private static void reset(Minecraft mc) {
        String current = RelayClient.room + '|' + RelayClient.endpoint;
        if (connection == mc.getConnection() && scope.equals(current)) return;
        connection = mc.getConnection();
        scope = current;
        advertised = false;
        next = 0;
        REMOTE.clear();
    }

    static JsonObject sample(Minecraft mc) {
        reset(mc);
        if (mc.player == null || mc.getSingleplayerServer() != null && !mc.getSingleplayerServer().isPublished())
            return null;
        long now = System.nanoTime();
        REMOTE.values().removeIf(entry -> now - entry.expires() >= 0);
        boolean enabled = share();
        if (enabled == advertised && (!enabled || next - now > 0)) return null;
        advertised = enabled;
        next = now + REFRESH;
        var packet = new JsonObject();
        packet.addProperty("op", "puff");
        packet.addProperty("phase", "bind");
        packet.addProperty("device", PREFIX + (enabled ? "on" : "off"));
        return packet;
    }

    static boolean receive(JsonObject event) {
        try {
            var data = JsonParser.parseString(event.get("body").getAsString()).getAsJsonObject();
            String device = data.get("device").getAsString();
            if (!device.startsWith(PREFIX)) return false;
            var mc = Minecraft.getInstance();
            reset(mc);
            long age = System.currentTimeMillis() / 1000 - event.get("at").getAsLong();
            if (mc.getConnection() == null || age < -5 || age >= 15) return true;
            UUID uuid = UUID.fromString(data.get("uuid").getAsString());
            var player = mc.getConnection().getPlayerInfo(uuid);
            if (player == null) return true;
            if (device.equals(PREFIX + "off")) REMOTE.remove(uuid);
            if (device.equals(PREFIX + "on"))
                REMOTE.put(uuid, new Entry(player.getProfile().name(), System.nanoTime() + LIFETIME - Math.max(0, age) * 1_000_000_000L));
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static boolean visible(UUID id, String name) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return false;
        reset(mc);
        if (mc.player.getUUID().equals(id)) return share();
        if (!showOthers()) return false;
        var entry = REMOTE.get(id);
        return entry != null && entry.name().equals(name) && entry.expires() - System.nanoTime() > 0;
    }

    public static boolean share() { load(); return share; }
    public static boolean showOthers() { load(); return showOthers; }

    public static boolean toggleShare() { load(); return save(!share, showOthers); }
    public static boolean toggleShowOthers() { load(); return save(share, !showOthers); }

    private static java.nio.file.Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("vaporworks/roster.properties");
    }

    private static void load() {
        if (loaded) return;
        loaded = true;
        if (!Files.isRegularFile(file())) return;
        var settings = new Properties();
        try (var in = Files.newInputStream(file())) {
            settings.load(in);
            share = Boolean.parseBoolean(settings.getProperty("share", "false"));
            showOthers = Boolean.parseBoolean(settings.getProperty("showOthers", "true"));
        } catch (IOException | IllegalArgumentException error) {
            ClientMod.LOG.warn("Could not read the TurboMobile player list preferences", error);
        }
    }

    private static boolean save(boolean newShare, boolean newShowOthers) {
        var settings = new Properties();
        settings.setProperty("share", Boolean.toString(newShare));
        settings.setProperty("showOthers", Boolean.toString(newShowOthers));
        try {
            Files.createDirectories(file().getParent());
            try (var out = Files.newOutputStream(file())) {
                settings.store(out, "TurboMobile player list");
            }
            share = newShare;
            showOthers = newShowOthers;
            return true;
        } catch (IOException error) {
            ClientMod.LOG.warn("Could not save TurboMobile player list preferences", error);
            return false;
        }
    }
}
