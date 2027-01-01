package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.CallHandsetVisual;
import com.createfly.vaporworks.clientonly.CallHandsetVisual.Viewfinder;
import com.createfly.vaporworks.clientonly.CallHandsetVisual.WallControl;
import com.createfly.vaporworks.clientonly.CallHandsetVisual.WallDisplay;
import com.createfly.vaporworks.clientonly.AccessoriesPresence;
import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import com.createfly.vaporworks.clientonly.RelayClient;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Local wall controls and short-lived visual state for nearby TurboMobile clients. */
public final class PhoneWallMount {
    private static final String PREFIX = "vaporworks:wall/";
    private static final int VALID_FLAGS = 31;
    private static final int VIDEO = 1, RECORDING = 2, COUNTDOWN = 4, LIGHT = 8, UNFOLDED = 16;
    private static final int[] TIMER_SECONDS = {0, 3, 5, 10};
    private static final long REFRESH = 2_500_000_000L, LIFETIME = 9_000_000_000L;
    private static final double REACH = 2.8, RENDER_DISTANCE_SQ = 48 * 48, VIEWFINDER_DISTANCE_SQ = 36;
    private static final Map<UUID, Remote> PEERS = new ConcurrentHashMap<>();
    private static final CallWorldCamera CAMERA = new CallWorldCamera(2);
    private static KeyMapping placeKey, removeKey, shutterKey, lightKey;
    private static ClientLevel world;
    private static Mount mounted;
    private static ItemStack mountedItem = ItemStack.EMPTY;
    private static Mount showing;
    private static Viewfinder frameUv;
    private static PhoneCameraCapture camera;
    private static boolean preview, video, light, altDown;
    private static int timer;
    private static long shootAt, nextAnnounce;
    private static long noticeUntil;
    private static String lastNotice = "";
    private static String room = "", sent = "";

    record Mount(BlockPos block, Direction face, PhoneHandset phone, boolean unfolded) {
        Vec3 normal() { return Vec3.atLowerCornerOf(face.getStep()); }
        Vec3 position() { return Vec3.atCenterOf(block).add(normal().scale(.56)); }
        String accessoryProfile() {
            return PhoneAccessoryStore.physical(phone.model(), phone.caseColor() != null, unfolded);
        }
    }

    private record Remote(Mount mount, int flags, int timer, long countdown, long expires) {}

    private PhoneWallMount() {}

    public static void register() {
        placeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.turbomobile.wall_mount",
                InputConstants.KEY_G, KeyMapping.Category.MULTIPLAYER));
        removeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.turbomobile.wall_remove",
                InputConstants.KEY_Y, KeyMapping.Category.MULTIPLAYER));
        shutterKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.turbomobile.wall_shutter",
                InputConstants.KEY_R, KeyMapping.Category.MULTIPLAYER));
        lightKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.turbomobile.flashlight",
                InputConstants.KEY_L, KeyMapping.Category.MULTIPLAYER));
        ClientTickEvents.END_CLIENT_TICK.register(PhoneWallMount::tick);
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            var client = Minecraft.getInstance();
            if (client.level == null || client.player == null) return;
            var cameraPosition = context.levelState().cameraRenderState.pos;
            if (cameraPosition == null) return;
            submit(client, context.poseStack(), context.submitNodeCollector(), cameraPosition);
        });
    }

    private static void tick(Minecraft client) {
        if (world != client.level) {
            clear();
            releaseViewfinder();
            world = client.level;
            PEERS.clear();
            sent = "";
            nextAnnounce = 0;
        }
        PEERS.values().removeIf(remote -> System.nanoTime() >= remote.expires);
        boolean available = client.player != null && client.level != null && client.player.isAlive()
                && !client.player.isSpectator() && !PhoneHandMode.findPhone(client).isEmpty();
        if (!available) clear();
        else if (mounted != null) {
            if (!client.player.getInventory().contains(mountedItem)) clear();
            else if (client.level.isLoaded(mounted.block) && !supported(client.level, mounted)) {
                remove(client, "Крепление сломано · телефон в кармане");
            }
        }
        while (placeKey.consumeClick()) {
            if (!available || client.gui.screen() != null || mounted != null) continue;
            if (preview) place(client);
            else {
                preview = true;
                hint(client, "Наведи на бок блока · ЛКМ или G закрепить · Y отменить");
            }
        }
        while (removeKey.consumeClick()) {
            if (!available || client.gui.screen() != null) continue;
            if (busyShooting()) stop();
            else if (preview) preview = false;
            else if (mounted != null) remove(client, "Телефон снят со стены");
        }
        while (shutterKey.consumeClick()) {
            if (available && client.gui.screen() == null && aimPoint(client, mounted) != null) shutter();
        }
        while (lightKey.consumeClick()) {
            if (available && client.gui.screen() == null && mounted == null && PhoneFlashlight.holdingPhone(client.player)) {
                toggleLight();
                hint(client, light ? "Фонарик включён" : "Фонарик выключен");
            }
        }
        boolean alt = InputConstants.isKeyDown(InputConstants.KEY_LALT) || InputConstants.isKeyDown(InputConstants.KEY_RALT);
        if (alt && !altDown && busyShooting()) stop();
        altDown = alt;
        if (shootAt != 0 && System.nanoTime() >= shootAt) {
            shootAt = 0;
            if (camera != null) camera.shoot(video);
        }
    }

    static void toggleLight() { light = !light; }
    static boolean lightOn() { return light; }
    static boolean mounted() { return mounted != null; }
    public static String mountedAccessoryProfile() { return mounted == null ? "" : mounted.accessoryProfile(); }

    public static InteractionHand torchHand(Player player) {
        var client = Minecraft.getInstance();
        if (player == client.player) {
            if (!light || mounted != null) return null;
        } else {
            var remote = PEERS.get(player.getUUID());
            if (remote == null || remote.mount != null || (remote.flags & LIGHT) == 0) return null;
        }
        return PhoneFlashlight.holdingHand(player);
    }

    public static PhoneHandset torchHandset(Player player, InteractionHand hand) {
        if (PhoneCallView.holdingHandset(player)) return PhoneCallView.handset(player);
        return PhoneHandset.from(player.getItemInHand(hand), false);
    }

    static boolean hidesLocalItem(ItemStack stack) {
        return mounted != null && ItemStack.isSameItemSameComponents(mountedItem, stack);
    }

    public static PhoneHandset mountedHandset(UUID owner) {
        var client = Minecraft.getInstance();
        if (client.player != null && owner.equals(client.player.getUUID())) return mounted == null ? null : mounted.phone;
        var remote = PEERS.get(owner);
        return remote == null || remote.mount == null ? null : remote.mount.phone;
    }

    public static boolean hidesItem(PhoneHandset mounted, ItemStack stack) {
        if (mounted == null || !PhoneHandMode.smartphone(stack)) return false;
        var held = PhoneHandset.from(stack, false);
        return mounted.model().equals(held.model()) && java.util.Objects.equals(mounted.caseColor(), held.caseColor());
    }

    private static boolean busyShooting() { return shootAt != 0 || camera != null && camera.recording(); }

    private static void stop() {
        shootAt = 0;
        if (camera != null && camera.recording()) camera.shoot(true);
    }

    private static void shutter() {
        if (busyShooting()) stop();
        else if (!camera.busy()) {
            if (timer == 0) camera.shoot(video);
            else shootAt = System.nanoTime() + TIMER_SECONDS[timer] * 1_000_000_000L;
        }
    }

    private static void clear() {
        if (camera != null) {
            camera.close();
            camera = null;
        }
        mounted = null;
        mountedItem = ItemStack.EMPTY;
        preview = video = light = false;
        shootAt = 0;
        timer = 0;
        lastNotice = "";
        noticeUntil = 0;
    }

    private static void detachViewfinder() {
        if (showing != null) CallScreenTexture.bindWall(null);
        showing = null;
        frameUv = null;
    }

    private static void releaseViewfinder() {
        detachViewfinder();
        CAMERA.close();
    }

    public static void shutdown() {
        clear();
        releaseViewfinder();
    }

    private static void hint(Minecraft client, String message) {
        client.gui.hud.setOverlayMessage(Component.literal(message), false);
    }

    private static Mount target(Minecraft client) {
        if (client.player == null || !(client.hitResult instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !hit.getDirection().getAxis().isHorizontal()) return null;
        var mount = new Mount(hit.getBlockPos(), hit.getDirection(), PhoneHandset.local(), PhoneHandMode.unfolded());
        return supported(client.level, mount) && client.player.getEyePosition().distanceToSqr(mount.position()) <= 25 ? mount : null;
    }

    static boolean supported(ClientLevel level, Mount mount) {
        BlockPos outside = mount.block.relative(mount.face);
        return level.getBlockState(mount.block).isFaceSturdy(level, mount.block, mount.face)
                && level.getBlockState(outside).getCollisionShape(level, outside).isEmpty();
    }

    private static void place(Minecraft client) {
        var target = target(client);
        if (target == null) return;
        mounted = target;
        mountedItem = PhoneHandMode.findPhone(client).copy();
        preview = false;
        PhoneHandMode.lower();
        camera = new PhoneCameraCapture(client, file -> PhonePictureView.invalidateFiles());
        hint(client, "Телефон на стене · подойди и наведи на экран");
    }

    private static void remove(Minecraft client, String message) {
        boolean flashlight = light;
        clear();
        light = flashlight;
        hint(client, message);
    }

    public static boolean attack(Minecraft client, boolean click) {
        if (client.player == null || client.level == null || client.gui.screen() != null) return false;
        if (preview && target(client) != null) {
            if (click) place(client);
            return true;
        }
        var point = aimPoint(client, mounted);
        if (point == null) return false;
        var button = CallHandsetVisual.wallButton(mounted.phone, mounted.unfolded, point.x, point.y);
        if (click && button != null) switch (button) {
            case MODE -> { if (!camera.busy() && shootAt == 0) video = !video; }
            case SHUTTER -> shutter();
            case TIMER -> { if (shootAt == 0) timer = (timer + 1) % TIMER_SECONDS.length; }
            case LIGHT -> toggleLight();
            case REMOVE -> remove(client, "Телефон снят со стены");
        }
        return true;
    }

    private static Vec3 aimPoint(Minecraft client, Mount mount) {
        if (!available(client, mount)) return null;
        var eye = client.player.getEyePosition();
        var normal = mount.normal();
        var look = client.player.getLookAngle();
        double approach = look.dot(normal);
        if (approach >= -.01) return null;
        Vec3 face = mount.position().add(normal.scale(CallHandsetVisual.wallGlassDepth(mount.phone, mount.unfolded)));
        double distance = face.subtract(eye).dot(normal) / approach;
        if (distance < 0 || distance > REACH) return null;
        var point = eye.add(look.scale(distance));
        if (client.hitResult != null && client.hitResult.getType() != HitResult.Type.MISS
                && distance * distance > client.hitResult.getLocation().distanceToSqr(eye) + .015) return null;
        var offset = point.subtract(face);
        double right = offset.x * normal.z - offset.z * normal.x;
        return CallHandsetVisual.wallGlass(mount.phone, mount.unfolded, right, offset.y)
                ? new Vec3(right, offset.y, 0) : null;
    }

    public static void captureWorld() {
        var client = Minecraft.getInstance();
        if (world != client.level || client.level == null || client.player == null) return;
        boolean shooting = camera != null && camera.busy();
        var mount = shooting ? mounted : nearestInView(client);
        if (!available(client, mount)) {
            detachViewfinder();
            if (shooting) camera.unavailable();
            return;
        }
        var frame = CAMERA.captureMounted(client, mount.position().add(mount.normal().scale(.12)), mount.normal());
        if (frame == null) {
            detachViewfinder();
            if (shooting) camera.unavailable();
            return;
        }
        var crop = PhoneCameraCapture.Crop.center(frame, CallHandsetVisual.displayAspect(mount.phone.model(), mount.unfolded));
        CallScreenTexture.bindWall(frame);
        showing = mount;
        frameUv = new Viewfinder((float) crop.x() / frame.width, (float) crop.y() / frame.height,
                (float) (crop.x() + crop.width()) / frame.width, (float) (crop.y() + crop.height()) / frame.height);
        if (shooting) camera.accept(frame, crop);
    }

    private static Mount nearestInView(Minecraft client) {
        var eye = client.gameRenderer.mainCamera().position();
        var look = client.gameRenderer.mainCamera().forwardVector();
        var best = mounted;
        double distance = viewDistance(client, best, eye, look);
        for (var remote : PEERS.values()) {
            double candidate = viewDistance(client, remote.mount, eye, look);
            if (candidate < distance) {
                best = remote.mount;
                distance = candidate;
            }
        }
        return distance < VIEWFINDER_DISTANCE_SQ ? best : null;
    }

    private static double viewDistance(Minecraft client, Mount mount, Vec3 eye, org.joml.Vector3fc look) {
        if (!available(client, mount)) return Double.POSITIVE_INFINITY;
        var offset = mount.position().subtract(eye);
        double distance = offset.lengthSqr();
        double projection = look.x() * offset.x + look.y() * offset.y + look.z() * offset.z;
        return offset.dot(mount.normal()) < 0 && projection > Math.sqrt(distance) * .55 ? distance : Double.POSITIVE_INFINITY;
    }

    private static boolean available(Minecraft client, Mount mount) {
        return mount != null && client.level.isLoaded(mount.block) && supported(client.level, mount);
    }

    private static int secondsLeft(long deadline) {
        if (deadline == 0) return 0;
        return Math.clamp((int) ((deadline - System.nanoTime() + 999_999_999L) / 1_000_000_000L), 0, 10);
    }

    private static String notice() {
        String status = camera.status();
        long now = System.nanoTime();
        if (!status.equals(lastNotice)) {
            lastNotice = status;
            noticeUntil = now + 2_500_000_000L;
        }
        if (shootAt != 0 || !camera.busy() && now >= noticeUntil) return "";
        return status.equals("Видео сохранено в videos") ? "Видео готово" : status;
    }

    private static WallDisplay display(Minecraft client, Mount mount, boolean owner, boolean video,
                                       boolean recording, long countdown, int timer, boolean light, String status) {
        var point = owner && client.gui.screen() == null ? aimPoint(client, mount) : null;
        WallControl button = point != null
                ? CallHandsetVisual.wallButton(mount.phone, mount.unfolded, point.x, point.y) : null;
        String key = point != null && !shutterKey.isUnbound() ? shutterKey.getTranslatedKeyMessage().getString() : "";
        return new WallDisplay(video, recording, secondsLeft(countdown), TIMER_SECONDS[timer], light, status,
                point != null, button, key);
    }

    private static void submit(Minecraft client, PoseStack pose, SubmitNodeCollector collector, Vec3 eye) {
        if (available(client, mounted)) {
            var display = display(client, mounted, true, video, camera.recording(), shootAt, timer, light, notice());
            draw(client.level, pose, collector, eye, mounted, client.player.getUUID(), display);
        }
        if (preview && client.gui.screen() == null) {
            var candidate = target(client);
            if (candidate != null) draw(client.level, pose, collector, eye, candidate, null, null);
        }
        for (var peer : PEERS.entrySet()) {
            Remote remote = peer.getValue();
            var mount = remote.mount;
            if (!available(client, mount)) continue;
            boolean video = (remote.flags & VIDEO) != 0;
            boolean recording = (remote.flags & RECORDING) != 0;
            var display = display(client, mount, false, video, recording, remote.countdown, remote.timer,
                    (remote.flags & LIGHT) != 0, recording ? "● Запись" : "");
            draw(client.level, pose, collector, eye, mount, peer.getKey(), display);
        }
        submitLighting(client, pose, collector, eye);
    }

    static void submitLighting(Minecraft client, PoseStack pose, SubmitNodeCollector collector, Vec3 eye) {
        PhoneFlashlight.submit(client, pose, collector, eye, mounted, light, PEERS.entrySet().stream()
                .filter(peer -> peer.getValue().mount != null || (peer.getValue().flags & LIGHT) != 0)
                .map(peer -> new PhoneFlashlight.Source(peer.getKey(), peer.getValue().mount,
                        (peer.getValue().flags & LIGHT) != 0)).toList());
    }

    private static void draw(ClientLevel level, PoseStack pose, SubmitNodeCollector out, Vec3 eye, Mount mount,
                             UUID owner, WallDisplay display) {
        var offset = mount.position().subtract(eye);
        if (offset.lengthSqr() > RENDER_DISTANCE_SQ || offset.dot(mount.normal()) > 0) return;
        pose.pushPose();
        pose.translate(offset.x, offset.y, offset.z);
        pose.rotate(Axis.YP.rotationDegrees(-mount.face.toYRot()));
        var accessories = owner == null ? null : new PhoneAccessoryRender.Visual(
                AccessoriesPresence.visible(owner, mount.accessoryProfile()));
        var front = mount.block.relative(mount.face);
        int light = LightCoordsUtil.pack(level.getBrightness(LightLayer.BLOCK, front), level.getBrightness(LightLayer.SKY, front));
        CallHandsetVisual.submitWall(pose, out, mount.phone, mount.unfolded, display,
                mount.equals(showing) ? frameUv : null, accessories, light);
        pose.popPose();
    }

    public static JsonObject sample(Minecraft client) {
        if (!room.equals(RelayClient.room)) {
            room = RelayClient.room;
            sent = "";
            nextAnnounce = 0;
        }
        if (client.player == null || client.getSingleplayerServer() != null && !client.getSingleplayerServer().isPublished()) return null;
        var mount = mounted;
        String value;
        if (mount == null) value = light && PhoneFlashlight.holdingPhone(client.player) ? "torch" : "off";
        else {
            int flags = (video ? VIDEO : 0) | (camera.recording() ? RECORDING : 0)
                    | (shootAt != 0 ? COUNTDOWN : 0) | (light ? LIGHT : 0) | (mount.unfolded ? UNFOLDED : 0);
            value = Long.toUnsignedString(mount.block.asLong(), 36) + '.' + mount.face.get3DDataValue()
                    + Character.forDigit(flags, 36) + mount.phone.model().substring("handset_".length())
                    + '.' + color(mount.phone.color()) + '.' + color(mount.phone.caseColor());
        }
        long now = System.nanoTime();
        int timing = mount == null ? 0 : timer * 16 + (shootAt != 0 ? secondsLeft(shootAt) : 0);
        String signature = value + '/' + timing;
        if ((signature.equals(sent) && (value.equals("off") || now < nextAnnounce)) || (value.equals("off") && sent.isEmpty())) return null;
        sent = signature;
        nextAnnounce = now + REFRESH;
        var packet = new JsonObject();
        packet.addProperty("op", "puff");
        packet.addProperty("phase", "bind");
        packet.addProperty("device", PREFIX + value);
        packet.addProperty("ticks", timing);
        return packet;
    }

    public static boolean receive(JsonObject event) {
        try {
            JsonObject data = JsonParser.parseString(event.get("body").getAsString()).getAsJsonObject();
            String device = data.get("device").getAsString();
            if (!device.startsWith(PREFIX)) return false;
            var client = Minecraft.getInstance();
            if (client.level == null || client.player == null || world != client.level
                    || !client.level.dimension().identifier().toString().equals(data.get("dimension").getAsString())
                    || Math.abs(System.currentTimeMillis() / 1000 - event.get("at").getAsLong()) > 7) return true;
            UUID id = UUID.fromString(data.get("uuid").getAsString());
            if (id.equals(client.player.getUUID())) return true;
            long expires = System.nanoTime() + LIFETIME;
            String value = device.substring(PREFIX.length());
            if (value.equals("off")) PEERS.remove(id);
            else if (value.equals("torch")) PEERS.put(id, new Remote(null, LIGHT, 0, 0, expires));
            else if (value.matches("[0-9a-z]{1,13}\\.[2-5][0-9a-v]" + PhoneHandset.MODEL_NUMBER_PATTERN + "\\.(?:-|[0-9a-f]{1,6})\\.(?:-|[0-9a-f]{1,6})")) {
                var parts = value.split("\\.");
                BlockPos block = BlockPos.of(Long.parseUnsignedLong(parts[0], 36));
                Direction face = Direction.from3DDataValue(parts[1].charAt(0) - '0');
                int flags = Character.digit(parts[1].charAt(1), 36) & VALID_FLAGS;
                var phone = new PhoneHandset("handset_" + parts[1].substring(2), paint(parts[2]), paint(parts[3]));
                if (client.player.distanceToSqr(Vec3.atCenterOf(block)) <= RENDER_DISTANCE_SQ) {
                    int timing = data.has("ticks") ? data.get("ticks").getAsInt() : 0;
                    int timer = Math.clamp(timing / 16, 0, TIMER_SECONDS.length - 1);
                    long countdown = (flags & COUNTDOWN) == 0 ? 0
                            : System.nanoTime() + Math.clamp(timing % 16, 1, 10) * 1_000_000_000L;
                    PEERS.put(id, new Remote(new Mount(block, face, phone, (flags & UNFOLDED) != 0),
                            flags, timer, countdown, expires));
                } else {
                    PEERS.remove(id);
                }
            }
            return true;
        } catch (RuntimeException error) {
            return false;
        }
    }

    private static String color(Integer value) { return value == null ? "-" : Integer.toHexString(value & 0xffffff); }
    private static Integer paint(String value) { return value.equals("-") ? null : Integer.parseInt(value, 16); }
}
