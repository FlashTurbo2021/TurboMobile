package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.CallHandsetVisual;
import com.createfly.vaporworks.clientonly.CallHandsetVisual.WallControl;
import com.createfly.vaporworks.clientonly.ModRoster;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.createfly.vaporworks.client.PhoneMenuVerification.*;

/** Exercises the feature paths that need a live world, GUI and graphics device. */
final class TurboMobileFeatureVerification {
    private static String capture;
    private final PhoneScreen phone;
    private Step step = Step.START;
    private int ticks;
    private Set<String> existingVideos, existingPhotos;
    private BlockPos wall;
    private PhoneWallMount.Mount mount;
    private String accessoryProfile;
    private List<PhoneAccessories.Placement> previousAccessories;

    private enum Step {
        START, MARKUP, SHARED_PHOTO, CAMERA, CAMERA_PHOTO, CAMERA_VIDEO, CAMERA_FILE, ACCESSORIES,
        ACCESSORIES_OPEN, HANDSET, WALL, PREVIEW, MOUNTED, WALL_SHUTTER, WALL_CAPTURE, WALL_VIDEO, WALL_FILE, WALL_REMOVED
    }

    TurboMobileFeatureVerification(PhoneScreen phone) {
        this.phone = phone;
    }

    String result() {
        return "3D editor with five accessory styles, orbit, pan, zoom, fold, selection, move and alignment, "
                + "clock island, Tab preferences, PNG markup and sharing screen, camera controls, "
                + "both handheld poses, wall viewfinder and compact controls, handheld and wall PNG/AVI, "
                + "timed wall recording, flashlight control and block removal";
    }

    static void captureFrame() {
        if (capture == null) return;
        var client = Minecraft.getInstance();
        var folder = client.gameDirectory.toPath().resolve("verification-frames").toFile();
        folder.mkdirs();
        Screenshot.grab(folder, capture,
                client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
        capture = null;
    }

    boolean tick(Minecraft client) throws Exception {
        if (++ticks > 240) throw new AssertionError("timed out during " + step);
        var pictures = client.gameDirectory.toPath().resolve("screenshots");
        var videos = client.gameDirectory.toPath().resolve("videos");
        switch (step) {
            case START -> {
                verifyClockAndRoster(client);
                open(phone, "home");
                phone.keyPressed(new KeyEvent(InputConstants.KEY_S, 's', InputConstants.MOD_CONTROL | InputConstants.MOD_SHIFT));
                next(Step.MARKUP);
            }
            case MARKUP -> {
                if (!app().equals("markup")) return false;
                var markup = (PhoneScreenMarkup) field("markup").get(phone);
                var canvas = (PhoneScreenMarkup.Canvas) method("markupCanvas").invoke(phone);
                markup.color(PhoneScreenMarkup.COLORS[2]);
                markup.stroke(canvas, canvas.x() + canvas.w() / 2.0, canvas.y() + canvas.h() / 2.0);
                markup.stopStroke();
                press(phone, "Поделиться");
                next(Step.SHARED_PHOTO);
            }
            case SHARED_PHOTO -> {
                if (!app().equals("photoshare")) return false;
                var image = ImageIO.read(pictures.resolve((String) field("picture").get(phone)).toFile());
                require(image.getRGB(image.getWidth() / 2, image.getHeight() / 2) == PhoneScreenMarkup.COLORS[2],
                        "screen capture contains the drawn stroke");
                method("openWorldPhoto", String.class).invoke(phone, "");
                next(Step.CAMERA);
            }
            case CAMERA -> {
                if (PhoneWorldPhoto.handsetFrame() == null) return false;
                for (var zoom : PhoneCameraCapture.Zoom.values()) {
                    press(phone, zoom.label);
                    require(phone.worldPhoto().zoom() == zoom, "camera zoom " + zoom.label);
                }
                press(phone, "Селфи");
                require(phone.worldPhoto().selfie(), "selfie camera");
                press(phone, "Снять фото");
                next(Step.CAMERA_PHOTO);
            }
            case CAMERA_PHOTO -> {
                if (!app().equals("photo")) return false;
                assertPhoto(pictures.resolve((String) field("picture").get(phone)), 4f / 3);
                method("openWorldPhoto", String.class).invoke(phone, "");
                existingVideos = names(videos);
                press(phone, "Видео");
                press(phone, "Записать или остановить видео");
                require(phone.worldPhoto().recording(), "handheld recording started");
                next(Step.CAMERA_VIDEO);
            }
            case CAMERA_VIDEO -> {
                if (ticks < 25) return false;
                press(phone, "Записать или остановить видео");
                next(Step.CAMERA_FILE);
            }
            case CAMERA_FILE -> {
                if (!phone.worldPhoto().status().equals("Видео сохранено в videos")) return false;
                assertVideo(videos, existingVideos);
                open(phone, "settings");
                verifyAccessoryPlacement(client);
                capture = "turbomobile-accessories.png";
                next(Step.ACCESSORIES);
            }
            case ACCESSORIES -> {
                if (capture != null || ticks < 3) return false;
                pressEditor((PhoneAccessoryEditor) client.gui.screen(), "Разложить");
                capture = "turbomobile-accessories-open.png";
                next(Step.ACCESSORIES_OPEN);
            }
            case ACCESSORIES_OPEN -> {
                if (capture != null || ticks < 3) return false;
                require(PhoneAccessoryStore.save(accessoryProfile, previousAccessories), "restore fixture accessory profile");
                client.gui.setScreen(null);
                client.gui.hud.setOverlayMessage(Component.empty(), false);
                capture = "turbomobile-lowered.png";
                var bind = PhoneHandMode.class.getDeclaredField("bind");
                bind.setAccessible(true);
                KeyMapping.click(((KeyMapping) bind.get(null)).getDefaultKey());
                next(Step.HANDSET);
            }
            case HANDSET -> {
                if (!PhoneHandMode.raised() || PhoneHandDisplay.frame() == null || ticks < 5) return false;
                require(PhoneCallView.inHand(), "raised handset render path");
                capture = "turbomobile-held.png";
                wall = BlockPos.containing(client.player.getEyePosition()).south(2);
                setWall(client, true);
                next(Step.WALL);
            }
            case WALL -> {
                if (!client.level.getBlockState(wall).is(Blocks.STONE)) return false;
                mount = new PhoneWallMount.Mount(wall, Direction.NORTH, PhoneHandset.local(), false);
                look(client, mount.position());
                client.hitResult = new BlockHitResult(Vec3.atCenterOf(wall).add(0, 0, -.5), Direction.NORTH, wall, false);
                clickBinding("placeKey");
                next(Step.PREVIEW);
            }
            case PREVIEW -> {
                if (!wallField("preview").getBoolean(null)) return false;
                require(!PhoneWallMount.mounted(), "G entered placement preview");
                require(PhoneWallMount.attack(client, true) && PhoneWallMount.mounted(), "left click mounted on the block");
                next(Step.MOUNTED);
            }
            case MOUNTED -> {
                look(client, glassCenter());
                if (wallField("frameUv").get(null) == null || ticks < 4) return false;
                require(mount.equals(wallField("showing").get(null)), "viewfinder is fed by the mounted camera");
                require(PhoneCallView.hideHeldItem(InteractionHand.MAIN_HAND, client.player.getMainHandItem())
                        && !PhoneCallView.hideHeldItem(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE)),
                        "mount hides the phone model and leaves other held items visible");
                require(CallHandsetVisual.wallButton(mount.phone(), mount.unfolded(), 0, 0) == null,
                        "the viewfinder center is left clear");
                capture = "turbomobile-mounted.png";
                client.gui.hud.setOverlayMessage(Component.empty(), false);
                next(Step.WALL_SHUTTER);
            }
            case WALL_SHUTTER -> {
                if (capture != null) return false;
                pressWall(client, WallControl.LIGHT);
                require(PhoneWallMount.lightOn(), "wall flashlight toggled");
                existingPhotos = names(pictures);
                pressWall(client, WallControl.SHUTTER);
                next(Step.WALL_CAPTURE);
            }
            case WALL_CAPTURE -> {
                var photo = newFile(pictures, existingPhotos, ".png");
                if (photo == null) return false;
                assertPhoto(photo, CallHandsetVisual.displayAspect(mount.phone().model(), mount.unfolded()));
                pressWall(client, WallControl.MODE);
                pressWall(client, WallControl.TIMER);
                pressWall(client, WallControl.SHUTTER);
                require(wallField("shootAt").getLong(null) > System.nanoTime(), "wall camera armed its countdown");
                look(client, glassCenter());
                capture = "turbomobile-countdown.png";
                existingVideos = names(videos);
                next(Step.WALL_VIDEO);
            }
            case WALL_VIDEO -> {
                if (ticks < 100) return false;
                require(wallCapture().recording(), "fixed camera started after its countdown");
                clickBinding("removeKey");
                next(Step.WALL_FILE);
            }
            case WALL_FILE -> {
                if (!wallCapture().status().equals("Видео сохранено в videos")) return false;
                assertVideo(videos, existingVideos);
                require(PhoneWallMount.mounted(), "Y stops video while leaving the phone mounted");
                setWall(client, false);
                next(Step.WALL_REMOVED);
            }
            case WALL_REMOVED -> {
                if (PhoneWallMount.mounted()) return false;
                require(PhoneHandMode.smartphone(PhoneHandMode.findPhone(client)), "broken wall returned phone to pocket");
                return true;
            }
        }
        return false;
    }

    private void verifyClockAndRoster(Minecraft client) throws Exception {
        var oldPhone = client.player.getInventory().getItem(0);
        var islandPhone = oldPhone.copy();
        islandPhone.set(DataComponents.CUSTOM_NAME, Component.literal("handset_001"));
        client.player.getInventory().setItem(0, islandPhone);
        open(phone, "clock");
        press(phone, "Старт");
        open(phone, "home");
        require(phone.showClockIsland(), "running timer appeared on Dynamic Island");
        client.player.getInventory().setItem(0, oldPhone);
        phone.rebuildPhone();
        require(!phone.showClockIsland(), "phone without Dynamic Island omitted the timer badge");
        PhoneClock.INSTANCE.resetTimer();

        boolean share = ModRoster.share(), show = ModRoster.showOthers();
        var id = client.player.getUUID();
        var name = client.player.getGameProfile().name();
        require(ModRoster.toggleShare() && ModRoster.visible(id, name) != share, "own Tab badge preference");
        require(ModRoster.toggleShowOthers() && ModRoster.showOthers() != show
                && ModRoster.visible(id, name) != share, "separate Tab badge preferences");
        require(ModRoster.toggleShare() && ModRoster.toggleShowOthers(), "restore Tab badge preferences");
    }

    private void verifyAccessoryPlacement(Minecraft client) throws Exception {
        accessoryProfile = PhoneAccessoryStore.profile(PhoneHandMode.findPhone(client));
        previousAccessories = PhoneAccessoryStore.local(accessoryProfile);
        require(PhoneAccessoryStore.save(accessoryProfile, List.of()), "clear fixture accessory profile");
        PhoneAccessoryEditor.open(phone);
        require(client.gui.screen() instanceof PhoneAccessoryEditor, "opened the 3D accessory editor");
        var editor = (PhoneAccessoryEditor) client.gui.screen();
        var viewportField = PhoneAccessoryEditor.class.getDeclaredField("viewport");
        viewportField.setAccessible(true);
        var viewport = (PhoneAccessoryPreview) viewportField.get(editor);
        var origin = new Vector3f();

        pressEditor(editor, "Экран");
        pressEditor(editor, PhoneAccessories.Style.CHARM.label);
        editor.mouseClicked(mouse(viewport.screenPoint(origin), InputConstants.MOUSE_BUTTON_LEFT), false);
        require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "display will not accept a keychain");
        pressEditor(editor, PhoneAccessories.Style.POPSOCKET.label);
        editor.mouseClicked(mouse(viewport.screenPoint(origin), InputConstants.MOUSE_BUTTON_LEFT), false);
        require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "display will not accept a popsocket");

        pressEditor(editor, "Крышка");
        var center = viewport.screenPoint(origin);
        require(editor.mouseScrolled(center.x, center.y, 0, 2) && viewport.zoomPercent() > 100, "wheel zooms around the pointer");
        int right = InputConstants.MOUSE_BUTTON_RIGHT, middle = InputConstants.MOUSE_BUTTON_MIDDLE;
        var rim = new Vector3f(.19f, .19f, .045f);
        var beforeOrbit = viewport.screenPoint(rim);
        require(editor.mouseClicked(mouse(center, right), false), "viewport accepted orbit start");
        require(editor.mouseDragged(mouse(center, right), 48, 0), "viewport accepted orbit motion");
        require(editor.mouseReleased(mouse(center, right)), "viewport accepted orbit release");
        require(viewport.screenPoint(rim).distance(beforeOrbit) > 2, "right-drag orbits the phone");
        editor.mouseClicked(mouse(center, middle), false);
        var beforePan = viewport.screenPoint(origin);
        editor.mouseDragged(mouse(center, middle), 11, -9);
        editor.mouseReleased(mouse(center, middle));
        require(viewport.screenPoint(origin).distance(beforePan) > 10, "middle-drag pans the view");
        pressEditor(editor, "Крышка");
        pressEditor(editor, "По центру");
        require(viewport.zoomPercent() == 100 && viewport.screenPoint(origin).distance(center) < .1, "center restores framing");

        pressEditor(editor, "Сетка");
        var positions = new float[][] {{-.145f, -.115f}, {.115f, .16f}, {-.19f, -.25f}, {-.133f, .15f}, {.12f, -.17f}};
        int index = 0;
        for (var style : PhoneAccessories.Style.values()) {
            pressEditor(editor, style.label);
            var point = positions[index];
            var click = mouse(viewport.screenPoint(new Vector3f(point[0], point[1], 0)), InputConstants.MOUSE_BUTTON_LEFT);
            require(editor.mouseClicked(click, false), "picked a face in the 3D editor with " + style);
            var saved = PhoneAccessoryStore.local(accessoryProfile);
            require(saved.size() == ++index && saved.getLast().style() == style,
                    "persisted accessory " + style + " (" + saved.size() + " saved)");
            require(saved.getLast().x() % 12 == 8 && saved.getLast().y() % 12 == 8, "snap uses a model-space grid for " + style);
        }
        pressEditor(editor, "В центр");
        pressEditor(editor, "Раскрыть упор");
        var socket = PhoneAccessoryStore.local(accessoryProfile).getLast();
        require(Math.abs(socket.x() - 128) <= 1 && Math.abs(socket.y() - 128) <= 1 && socket.option() == 1,
                "popsocket aligned with the shell's geometric center and expanded");

        var charm = PhoneAccessoryStore.local(accessoryProfile).get(2);
        int left = InputConstants.MOUSE_BUTTON_LEFT;
        var from = mouse(viewport.screenPoint(charm.point()), left);
        var to = mouse(viewport.screenPoint(new Vector3f(-.19f, -.18f, .046f)), left);
        editor.mouseClicked(from, false);
        editor.mouseDragged(to, to.x() - from.x(), to.y() - from.y());
        editor.mouseReleased(to);
        pressEditor(editor, "Шнурок средний");
        pressEditor(editor, "Шнурок короткий");
        var design = PhoneAccessoryStore.local(accessoryProfile);
        require(design.get(2).y() != charm.y() && design.get(2).option() == 2, "drag moved the anchor and the cord length was saved");

        var profile = PhoneAccessoryEditor.class.getDeclaredField("profile");
        profile.setAccessible(true);
        var model = PhoneAccessoryEditor.class.getDeclaredField("model");
        model.setAccessible(true);
        float closedSize = ((PhoneAccessoryModel) model.get(editor)).fitSize();
        pressEditor(editor, "Разложить");
        require(profile.get(editor).equals(accessoryProfile + "_open")
                        && ((PhoneAccessoryModel) model.get(editor)).fitSize() > closedSize * 1.3,
                "unfolded the actual Duo model");
        pressEditor(editor, "Сложить");
        require(profile.get(editor).equals(accessoryProfile) && PhoneAccessoryStore.local(accessoryProfile).equals(design),
                "folded the Duo without losing its design");
        editor.mouseClicked(mouse(center, right), false);
        editor.mouseDragged(mouse(center, right), 14, -8);
        editor.mouseReleased(mouse(center, right));
    }

    private static MouseButtonEvent mouse(Vector3f at, int button) {
        return new MouseButtonEvent(at.x, at.y, new MouseButtonInfo(button, 0));
    }

    private static void pressEditor(PhoneAccessoryEditor editor, String label) {
        for (var child : editor.children()) {
            if (child instanceof Button button && button.active && button.getMessage().getString().equals(label)) {
                editor.setFocused(button);
                require(editor.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, InputConstants.KEY_RETURN, 0)), "activated " + label);
                return;
            }
        }
        throw new AssertionError("missing accessory editor button " + label);
    }

    private void setWall(Minecraft client, boolean present) {
        var server = client.getSingleplayerServer();
        server.execute(() -> server.overworld().setBlockAndUpdate(wall,
                (present ? Blocks.STONE : Blocks.AIR).defaultBlockState()));
    }

    private static void look(Minecraft client, Vec3 point) {
        client.player.lookAt(EntityAnchorArgument.Anchor.EYES, point);
    }

    private Vec3 glassCenter() {
        return mount.position().add(mount.normal().scale(CallHandsetVisual.wallGlassDepth(mount.phone(), mount.unfolded())));
    }

    private void pressWall(Minecraft client, WallControl control) {
        double sumX = 0, sumY = 0;
        int samples = 0;
        for (int i = -75; i <= 75; i++) for (int j = -75; j <= 75; j++) {
            double y = i * .005;
            double x = j * .005;
            if (CallHandsetVisual.wallButton(mount.phone(), mount.unfolded(), x, y) != control) continue;
            sumX += x;
            sumY += y;
            samples++;
        }
        require(samples > 0, "wall control " + control + " has a hit area");
        var normal = mount.normal();
        look(client, glassCenter().add(normal.z * sumX / samples, sumY / samples, -normal.x * sumX / samples));
        require(PhoneWallMount.attack(client, true), "wall control " + control + " was targetable");
    }

    private static PhoneCameraCapture wallCapture() throws ReflectiveOperationException {
        return (PhoneCameraCapture) wallField("camera").get(null);
    }

    private static Field wallField(String name) throws ReflectiveOperationException {
        var field = PhoneWallMount.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void clickBinding(String name) throws ReflectiveOperationException {
        KeyMapping.click(((KeyMapping) wallField(name).get(null)).getDefaultKey());
    }

    private static Set<String> names(Path folder) throws Exception {
        if (!Files.isDirectory(folder)) return Set.of();
        try (var files = Files.list(folder)) {
            return files.map(path -> path.getFileName().toString()).collect(Collectors.toSet());
        }
    }

    private static Path newFile(Path folder, Set<String> before, String extension) throws Exception {
        return names(folder).stream().filter(name -> !before.contains(name) && name.endsWith(extension))
                .findFirst().map(folder::resolve).orElse(null);
    }

    private static void assertPhoto(Path file, float aspect) throws Exception {
        var image = ImageIO.read(file.toFile());
        require(image != null && Math.abs(image.getWidth() - image.getHeight() * aspect) < 1.01f,
                "saved a camera PNG with the expected framing");
        require(image.getRGB(image.getWidth() / 2, 0) != image.getRGB(image.getWidth() / 2, image.getHeight() - 1),
                "camera photo contains a rendered scene");
    }

    private static void assertVideo(Path folder, Set<String> before) throws Exception {
        var file = newFile(folder, before, ".avi");
        require(file != null && Files.size(file) > 1024, "saved a nonempty video stream");
        try (var input = Files.newInputStream(file)) {
            byte[] head = input.readNBytes(12);
            require(new String(head, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                    && new String(head, 8, 4, StandardCharsets.US_ASCII).equals("AVI "), "AVI header");
        }
    }

    private void next(Step next) {
        step = next;
        ticks = 0;
    }

    private String app() throws ReflectiveOperationException {
        return (String) field("app").get(phone);
    }
}
