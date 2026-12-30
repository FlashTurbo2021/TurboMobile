package com.createfly.vaporworks.clientonly;

import com.createfly.vaporworks.client.PhoneAccessories;
import com.createfly.vaporworks.client.PhoneAccessoryStore;
import com.createfly.vaporworks.client.PhoneCallView;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.client.PhoneHandset;
import com.createfly.vaporworks.client.PhoneWallMount;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Short-lived designs on the relay's existing signed visual event channel. */
public final class AccessoriesPresence {
    private static final String PREFIX = "vw/a1/";
    private static final long REFRESH = 2_500_000_000L;
    private static final long LIFETIME = 9_000_000_000L;
    private static final Map<String, Sent> SENT = new HashMap<>();
    private static final Map<Key, Seen> REMOTE = new HashMap<>();
    private static Object world;
    private static String room = "";
    private static String endpoint = "";
    private static String dimension = "";

    private record Key(UUID player, String profile) {}
    private record Seen(List<PhoneAccessories.Placement> placements, long expires) {}
    private record Sent(String code, long at) {}

    static JsonObject sample(Minecraft mc) {
        reset(mc);
        if (mc.player == null || mc.getSingleplayerServer() != null && !mc.getSingleplayerServer().isPublished()) return null;

        var active = new LinkedHashSet<String>();
        active.add(PhoneAccessoryStore.profile(mc.player.getMainHandItem()));
        active.add(PhoneAccessoryStore.profile(mc.player.getOffhandItem()));
        active.add(PhoneWallMount.mountedAccessoryProfile());
        if (PhoneCallView.localHolding(mc)) {
            var handset = PhoneCallView.handset(mc.player);
            active.add(PhoneAccessoryStore.physical(handset.model(), handset.caseColor() != null, PhoneHandMode.unfolded()));
        }
        active.remove("");
        SENT.keySet().retainAll(active);
        long now = System.nanoTime();
        REMOTE.values().removeIf(seen -> now >= seen.expires);
        String chosen = null, code = "";
        long oldest = Long.MAX_VALUE;
        for (String profile : active) {
            String current = PhoneAccessories.encode(PhoneAccessoryStore.local(profile));
            Sent previous = SENT.get(profile);
            if (previous == null && current.isEmpty()) continue;
            if (previous == null || !current.equals(previous.code)) {
                chosen = profile;
                code = current;
                break;
            }
            if (!current.isEmpty() && now - previous.at >= REFRESH && previous.at < oldest) {
                chosen = profile;
                code = current;
                oldest = previous.at;
            }
        }
        if (chosen == null) return null;
        SENT.put(chosen, new Sent(code, now));
        JsonObject packet = new JsonObject();
        packet.addProperty("op", "puff");
        packet.addProperty("phase", "bind");
        int split = code.indexOf('.');
        packet.addProperty("device", PREFIX + wireProfile(chosen) + '/' + (split < 0 ? code : code.substring(0, split)));
        if (split >= 0) packet.addProperty("decor", code.substring(split + 1));
        return packet;
    }

    private static String wireProfile(String profile) {
        char variant = profile.endsWith("_open") ? 'o' : profile.endsWith("_cased") ? 'c' : 'b';
        return profile.substring(8, 11) + variant;
    }

    static boolean receive(JsonObject event) {
        try {
            var data = JsonParser.parseString(event.get("body").getAsString()).getAsJsonObject();
            String named = data.get("device").getAsString();
            if (!named.startsWith(PREFIX)) return false;
            var mc = Minecraft.getInstance();
            reset(mc);
            if (mc.player == null || mc.level == null || !dimension.equals(data.get("dimension").getAsString())
                    || System.currentTimeMillis() / 1000 - event.get("at").getAsLong() > 5) return true;
            String value = named.substring(PREFIX.length());
            if (!value.matches(PhoneHandset.MODEL_NUMBER_PATTERN + "[bco]/[A-Za-z0-9_-]{0,38}")) return true;
            UUID uuid = UUID.fromString(data.get("uuid").getAsString());
            if (uuid.equals(mc.player.getUUID()) || mc.getConnection() == null
                    || mc.getConnection().getPlayerInfo(uuid) == null) return true;
            String profile = "handset_" + value.substring(0, 3) + switch (value.charAt(3)) {
                case 'o' -> "_open";
                case 'c' -> "_cased";
                default -> "";
            };
            var key = new Key(uuid, profile);
            if (value.length() == 5) REMOTE.remove(key);
            else {
                String base = value.substring(5);
                var decor = data.get("decor");
                var design = PhoneAccessories.decode(decor == null ? base : base + '.' + decor.getAsString());
                if (design.isEmpty() && decor != null) design = PhoneAccessories.decode(base);
                if (!design.isEmpty()) REMOTE.put(key, new Seen(design, System.nanoTime() + LIFETIME));
            }
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static List<PhoneAccessories.Placement> visible(Player player, String profile) {
        return player == null ? List.of() : visible(player.getUUID(), profile);
    }

    public static List<PhoneAccessories.Placement> visible(UUID owner, String profile) {
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(owner)) return PhoneAccessoryStore.local(profile);
        if (RelayClient.endpoint.isEmpty()) return List.of();
        reset(mc);
        var seen = REMOTE.get(new Key(owner, profile));
        return seen == null || seen.expires <= System.nanoTime() ? List.of() : seen.placements;
    }

    private static void reset(Minecraft mc) {
        String current = mc.level == null ? "" : mc.level.dimension().identifier().toString();
        if (world == mc.level && room.equals(RelayClient.room) && endpoint.equals(RelayClient.endpoint)
                && dimension.equals(current)) return;
        world = mc.level;
        room = RelayClient.room;
        endpoint = RelayClient.endpoint;
        dimension = current;
        SENT.clear();
        REMOTE.clear();
    }

    private AccessoriesPresence() {}
}
