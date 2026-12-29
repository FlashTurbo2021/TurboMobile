package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.CallHandsetVisual;
import com.createfly.vaporworks.clientonly.CallHandsetVisual.WallControl;
import com.createfly.vaporworks.clientonly.ModRoster;
import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.tutorial.TutorialSteps;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import javax.imageio.ImageIO;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.createfly.vaporworks.client.PhoneMenuVerification.*;

/** Exercises the feature paths that need a live world, GUI and graphics device. */
final class TurboMobileFeatureVerification {
    private static String capture;
    private static boolean filming;
    private static long nextFilmFrame;
    private static int filmFrame;
    private final PhoneScreen phone;
    private Step step = Step.START;
    private int ticks;
    private Set<String> existingVideos, existingPhotos;
    private BlockPos wall;
    private BlockPos track;
    private PhoneWallMount.Mount mount;
    private String accessoryProfile;
    private List<PhoneAccessories.Placement> previousAccessories;
    private float runSwing, airborneLift;

    private enum Step {
        START, MARKUP, SHARED_PHOTO, CAMERA, CAMERA_PHOTO, CAMERA_VIDEO, CAMERA_FILE, ACCESSORIES,
        ACCESSORIES_OPEN, TRACK_READY, WALK, SPRINT, STILL, JUMP, LAND, HANDSET, LOWERED_WALK, WALL,
        PREVIEW, MOUNTED, WALL_SHUTTER, WALL_CAPTURE, WALL_ARM, WALL_VIDEO, WALL_STOP, WALL_FILE, WALL_REMOVED
    }

    TurboMobileFeatureVerification(PhoneScreen phone) {
        this.phone = phone;
    }

    String result() {
        return "textured 3D editor with device paint, a scrollable mesh catalog, drag orbit, pan, zoom, fold, "
                + "placement, alignment and display protection, filmed charm motion on a walk, sprint, jump and landing, "
                + "clock island, Tab preferences, PNG markup and sharing screen, camera controls, "
                + "both handheld poses, wall viewfinder, broad shutter targets, handheld and wall PNG/AVI, "
                + "wall shutter key and timed video, flashlight control and block removal";
    }

    static void captureFrame() {
        if (capture == null && !filming) return;
        var client = Minecraft.getInstance();
        var frames = client.gameDirectory.toPath().resolve("verification-frames");
        if (capture != null) {
            Screenshot.grab(frames.toFile(), capture, client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
            capture = null;
        }
        long now = System.nanoTime();
        if (filming && now >= nextFilmFrame) {
            nextFilmFrame = now + 83_333_333L;
            Screenshot.grab(frames.resolve("charm-motion").toFile(), "%03d.png".formatted(filmFrame++),
                    client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
        }
    }

    boolean tick(Minecraft client) throws Exception {
        if (++ticks > 240) throw new AssertionError("timed out during " + step);
        if (filming) look(client, client.player.getEyePosition().add(0, 0, 1));
        var pictures = client.gameDirectory.toPath().resolve("screenshots");
        var videos = client.gameDirectory.toPath().resolve("videos");
        switch (step) {
            case START -> {
                client.getTutorial().setStep(TutorialSteps.NONE);
                Files.createDirectories(client.gameDirectory.toPath().resolve("verification-frames/charm-motion"));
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
                press(phone, "● Запись");
                require(phone.worldPhoto().recording(), "handheld recording started");
                capture = "turbomobile-camera-recording.png";
                next(Step.CAMERA_VIDEO);
            }
            case CAMERA_VIDEO -> {
                if (ticks < 25) return false;
                require(phone.keyPressed(new KeyEvent(InputConstants.KEY_SPACE, ' ', 0)), "space activates the handheld shutter");
                require(!phone.worldPhoto().recording(), "space stopped handheld recording");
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
                var editor = (PhoneAccessoryEditor) client.gui.screen();
                pressEditor(editor, "Разложить");
                var list = catalog(editor);
                list.setScrollAmount(list.maxScrollAmount());
                capture = "turbomobile-accessories-open.png";
                next(Step.ACCESSORIES_OPEN);
            }
            case ACCESSORIES_OPEN -> {
                if (capture != null || ticks < 3) return false;
                client.gui.setScreen(null);
                setPlayableCharm();
                prepareTrack(client);
                toggleHandset();
                next(Step.TRACK_READY);
            }
            case TRACK_READY -> {
                if (!client.player.onGround() || Math.abs(client.player.getY() - track.getY() - 1) > .01
                        || PhoneHandDisplay.frame() == null) return false;
                if (!filming) {
                    capture = "turbomobile-held.png";
                    filming = true;
                }
                if (ticks < 10) return false;
                client.options.keyUp.setDown(true);
                next(Step.WALK);
            }
            case WALK -> {
                if (ticks < 25) return false;
                require(client.player.getZ() > track.getZ() + 1.5 && PhoneCallView.inHand(), "raised handset during walking");
                client.options.keySprint.setDown(true);
                next(Step.SPRINT);
            }
            case SPRINT -> {
                var motion = PhoneAccessoryRender.visual(client.player, accessoryProfile);
                runSwing = Math.max(runSwing, Math.abs(motion.swing()));
                if (ticks < 30) return false;
                require(client.player.isSprinting() && client.player.getZ() > track.getZ() + 4, "sprinted while holding the phone");
                require(runSwing > .24f, "the rendered charm has a visible sideways swing from sprinting");
                client.options.keyUp.setDown(false);
                client.options.keySprint.setDown(false);
                next(Step.STILL);
            }
            case STILL -> {
                if (ticks < 24) return false;
                client.options.keyJump.setDown(true);
                next(Step.JUMP);
            }
            case JUMP -> {
                if (client.player.onGround() || client.player.getY() < track.getY() + 1.15) return false;
                client.options.keyJump.setDown(false);
                next(Step.LAND);
            }
            case LAND -> {
                float lift = PhoneAccessoryRender.visual(client.player, accessoryProfile).lift();
                if (!client.player.onGround()) {
                    airborneLift = Math.max(airborneLift, Math.abs(lift));
                    return false;
                }
                if (lift < .09f) return false;
                require(airborneLift > .045f, "the jumping player changed the cord tension in the air");
                client.gui.hud.setOverlayMessage(Component.empty(), false);
                next(Step.HANDSET);
            }
            case HANDSET -> {
                if (ticks < 16) return false;
                toggleHandset();
                client.options.keyUp.setDown(true);
                next(Step.LOWERED_WALK);
            }
            case LOWERED_WALK -> {
                if (ticks < 25) return false;
                require(!PhoneCallView.inHand() && PhoneCallView.itemHandset(client.player.getMainHandItem()) != null,
                        "lowered phone while walking");
                capture = "turbomobile-lowered.png";
                filming = false;
                client.options.keyUp.setDown(false);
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
                pressWall(client, WallControl.SHUTTER, 1);
                next(Step.WALL_CAPTURE);
            }
            case WALL_CAPTURE -> {
                var photo = newFile(pictures, existingPhotos, ".png");
                if (photo == null) return false;
                assertPhoto(photo, CallHandsetVisual.displayAspect(mount.phone().model(), mount.unfolded()));
                pressWall(client, WallControl.MODE);
                pressWall(client, WallControl.TIMER);
                look(client, glassCenter());
                capture = "turbomobile-wall-video.png";
                next(Step.WALL_ARM);
            }
            case WALL_ARM -> {
                if (capture != null) return false;
                clickBinding("shutterKey");
                existingVideos = names(videos);
                next(Step.WALL_VIDEO);
            }
            case WALL_VIDEO -> {
                if (ticks == 1) {
                    require(wallField("shootAt").getLong(null) > System.nanoTime(), "shutter key armed the timer from the center of the glass");
                    capture = "turbomobile-countdown.png";
                }
                if (ticks < 100) return false;
                require(wallCapture().recording(), "fixed camera started after its countdown");
                lookWall(client, WallControl.SHUTTER, -1);
                capture = "turbomobile-wall-recording.png";
                next(Step.WALL_STOP);
            }
            case WALL_STOP -> {
                if (capture != null) return false;
                pressWall(client, WallControl.SHUTTER, -1);
                require(!wallCapture().recording(), "the wide left edge stops recording");
                next(Step.WALL_FILE);
            }
            case WALL_FILE -> {
                if (!wallCapture().status().equals("Видео сохранено в videos")) return false;
                assertVideo(videos, existingVideos);
                require(PhoneWallMount.mounted(), "the shutter stopped video while leaving the phone mounted");
                setWall(client, false);
                next(Step.WALL_REMOVED);
            }
            case WALL_REMOVED -> {
                if (PhoneWallMount.mounted()) return false;
                require(PhoneHandMode.smartphone(PhoneHandMode.findPhone(client)), "broken wall returned phone to pocket");
                require(PhoneAccessoryStore.save(accessoryProfile, previousAccessories), "restore fixture accessory profile");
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
        var stack = PhoneHandMode.findPhone(client);
        int bodyColor = 0xffb670;
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(), List.of(bodyColor)));
        accessoryProfile = PhoneAccessoryStore.profile(PhoneHandMode.findPhone(client));
        previousAccessories = PhoneAccessoryStore.local(accessoryProfile);
        require(PhoneAccessoryStore.save(accessoryProfile, List.of()), "clear fixture accessory profile");
        var settings = (PhoneScrollList) field("scrollPanel").get(phone);
        phone.setFocused(settings);
        settings.restoreKeyboardFocus(new PhoneScrollList.KeyboardFocus(0, "3D-редактор", false));
        require("3D-редактор".equals(settings.keyboardFocus().title()), "settings lists the 3D editor");
        require(phone.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, InputConstants.KEY_RETURN, 0)), "settings opened the editor");
        require(client.gui.screen() instanceof PhoneAccessoryEditor, "opened the 3D accessory editor");
        var editor = (PhoneAccessoryEditor) client.gui.screen();
        var viewportField = PhoneAccessoryEditor.class.getDeclaredField("viewport");
        viewportField.setAccessible(true);
        var viewport = (PhoneAccessoryPreview) viewportField.get(editor);
        var origin = new Vector3f();

        var stock = PhoneAccessoryModel.load(accessoryProfile, new PhoneHandset("handset_008", null, null));
        require(hasTint(stock, 12039881), "preview borrows the default finish from the actual item model");
        int caseColor = 0xa264ee;
        var cased = PhoneAccessoryModel.load(accessoryProfile + "_cased", new PhoneHandset("handset_008", bodyColor, caseColor));
        require(hasTint(cased, bodyColor) && hasTint(cased, caseColor), "preview resolves body paint and the installed case independently");
        var modelField = PhoneAccessoryEditor.class.getDeclaredField("model");
        modelField.setAccessible(true);
        require(hasTint((PhoneAccessoryModel) modelField.get(editor), bodyColor), "editor uses the inventory phone's custom paint");

        int fullHeight = editor.height;
        editor.resize(editor.width, Math.min(fullHeight, 260));
        var compact = catalog(editor);
        require(compact.maxScrollAmount() > 0 && editor.mouseScrolled(compact.getX() + 6, compact.getY() + 6, 0, -2)
                && compact.scrollAmount() > 0, "wheel scrolls the clipped accessory catalog");
        compact.setScrollAmount(0);
        editor.resize(editor.width, fullHeight);
        pressEditor(editor, "Экран");
        for (var style : PhoneAccessories.Style.values()) {
            chooseAccessory(editor, style);
            clickViewport(editor, viewport.screenPoint(origin));
            require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "display does not accept " + style);
        }

        pressEditor(editor, "Крышка");
        var center = viewport.screenPoint(origin);
        require(editor.mouseScrolled(center.x, center.y, 0, 2) && viewport.zoomPercent() > 100, "wheel zooms around the pointer");
        int left = InputConstants.MOUSE_BUTTON_LEFT, right = InputConstants.MOUSE_BUTTON_RIGHT;
        int middle = InputConstants.MOUSE_BUTTON_MIDDLE;
        var rim = new Vector3f(.19f, .19f, .045f);
        var beforeOrbit = viewport.screenPoint(rim);
        dragViewport(editor, center, left, 48, 23);
        require(viewport.screenPoint(rim).distance(beforeOrbit) > 2, "left-drag freely orbits the phone");
        require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "orbit with a catalog tool does not attach it");
        var beforePan = viewport.screenPoint(origin);
        dragViewport(editor, center, middle, 11, -9);
        require(viewport.screenPoint(origin).distance(beforePan) > 10, "middle-drag pans the view");
        pressEditor(editor, "Крышка");
        pressEditor(editor, "По центру");
        require(viewport.zoomPercent() == 100 && viewport.screenPoint(origin).distance(center) < .1, "center restores framing");

        pressEditor(editor, "Сетка");
        var positions = new float[][] {{-.145f, -.115f}, {.115f, .10f}, {-.19f, -.25f}, {-.133f, .15f}, {.12f, -.17f}};
        int index = 0;
        for (var style : PhoneAccessories.Style.values()) {
            chooseAccessory(editor, style);
            var point = positions[index];
            clickViewport(editor, viewport.screenPoint(new Vector3f(point[0], point[1], 0)));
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
        float closedSize = ((PhoneAccessoryModel) modelField.get(editor)).fitSize();
        pressEditor(editor, "Разложить");
        require(profile.get(editor).equals(accessoryProfile + "_open")
                        && ((PhoneAccessoryModel) modelField.get(editor)).fitSize() > closedSize * 1.3,
                "unfolded the actual Duo model");
        pressEditor(editor, "Экран");
        chooseAccessory(editor, PhoneAccessories.Style.RESIN);
        clickViewport(editor, viewport.screenPoint(new Vector3f(-.22f, 0, 0)));
        require(PhoneAccessoryStore.local(accessoryProfile + "_open").isEmpty(), "the open inner screen also rejects resin");
        pressEditor(editor, "Сложить");
        require(profile.get(editor).equals(accessoryProfile) && PhoneAccessoryStore.local(accessoryProfile).equals(design),
                "folded the Duo without losing its design");
        pressEditor(editor, "Крышка");
        var hanging = PhoneAccessories.geometry(List.of(design.get(2)), 0, 0, new Vector3f(0, 0, 1), 0);
        require(hanging.stream().flatMap(quad -> java.util.stream.Stream.of(quad.a(), quad.b(), quad.c(), quad.d()))
                .map(viewport::screenPoint).allMatch(p -> viewport.contains(p.x, p.y)), "full-length charm fits in the editor");
        dragViewport(editor, viewport.screenPoint(origin), right, 26, -13);
        catalog(editor).setScrollAmount(0);
    }

    private static boolean hasTint(PhoneAccessoryModel model, int rgb) {
        return model.surfaces().stream().anyMatch(surface -> (surface.quad().color() & 0xffffff) == rgb);
    }

    private static ObjectSelectionList<?> catalog(PhoneAccessoryEditor editor) {
        return editor.children().stream().filter(ObjectSelectionList.class::isInstance)
                .map(item -> (ObjectSelectionList<?>)item).findFirst().orElseThrow();
    }

    private static void chooseAccessory(PhoneAccessoryEditor editor, PhoneAccessories.Style style) {
        var list = catalog(editor);
        for (int i = 0; i < list.children().size(); i++) {
            var card = (ObjectSelectionList.Entry<?>)list.children().get(i);
            if (!card.getNarration().getString().startsWith(style.label + ".")) continue;
            list.setScrollAmount(i * 37);
            var point = new Vector3f(card.getX() + 12, card.getY() + 16, 0);
            require(editor.mouseClicked(mouse(point, InputConstants.MOUSE_BUTTON_LEFT), false), "catalog selected " + style);
            editor.mouseReleased(mouse(point, InputConstants.MOUSE_BUTTON_LEFT));
            return;
        }
        throw new AssertionError("missing catalog card " + style);
    }

    private static void clickViewport(PhoneAccessoryEditor editor, Vector3f point) {
        var click = mouse(point, InputConstants.MOUSE_BUTTON_LEFT);
        require(editor.mouseClicked(click, false) && editor.mouseReleased(click), "viewport accepted a placement click");
    }

    private static void dragViewport(PhoneAccessoryEditor editor, Vector3f origin, int button, float dx, float dy) {
        var end = mouse(origin.add(dx, dy, 0, new Vector3f()), button);
        require(editor.mouseClicked(mouse(origin, button), false) && editor.mouseDragged(end, dx, dy)
                && editor.mouseReleased(end), "viewport accepted mouse drag");
    }

    private void prepareTrack(Minecraft client) {
        var server = client.getSingleplayerServer();
        var uuid = client.player.getUUID();
        track = BlockPos.containing(client.player.position()).atY(180);
        server.execute(() -> {
            var level = server.overworld();
            for (var pos : BlockPos.betweenClosed(track.offset(-3, 0, -3), track.offset(3, 0, 26))) {
                level.setBlockAndUpdate(pos, Blocks.SMOOTH_STONE.defaultBlockState());
            }
            var player = server.getPlayerList().getPlayer(uuid);
            player.connection.teleport(track.getX() + .5, track.getY() + 1, track.getZ() + .5, 0, 0);
        });
    }

    private void setPlayableCharm() {
        var model = PhoneAccessoryModel.load(accessoryProfile, PhoneHandset.local());
        var rim = model.pick(new Vector3f(0, -1, 0), new Vector3f(0, -1, 0));
        var charm = model.place(PhoneAccessories.Style.CHARM, rim, 2, false);
        require(charm != null && charm.face() == PhoneAccessories.Face.NEG_Y, "mounted the long charm on the bottom rim");
        var design = new ArrayList<>(PhoneAccessoryStore.local(accessoryProfile));
        design.set(2, charm);
        require(PhoneAccessoryStore.save(accessoryProfile, design), "saved the rim attachment for the walking test");
    }

    private static void toggleHandset() throws ReflectiveOperationException {
        var bind = PhoneHandMode.class.getDeclaredField("bind");
        bind.setAccessible(true);
        KeyMapping.click(((KeyMapping) bind.get(null)).getDefaultKey());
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
        pressWall(client, control, 0);
    }

    private void pressWall(Minecraft client, WallControl control, int edge) {
        lookWall(client, control, edge);
        require(PhoneWallMount.attack(client, true), "wall control " + control + " was targetable");
    }

    private void lookWall(Minecraft client, WallControl control, int edge) {
        double sumX = 0, sumY = 0, minX = 1, maxX = -1;
        int samples = 0;
        for (int i = -75; i <= 75; i++) for (int j = -75; j <= 75; j++) {
            double y = i * .005;
            double x = j * .005;
            if (CallHandsetVisual.wallButton(mount.phone(), mount.unfolded(), x, y) != control) continue;
            sumX += x;
            sumY += y;
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            samples++;
        }
        require(samples > 0, "wall control " + control + " has a hit area");
        double x = sumX / samples;
        if (edge != 0) {
            x = x * .2 + (edge < 0 ? minX : maxX) * .8;
            require(Math.abs(x) > .06, "the shutter target extends to both sides of the glass");
        }
        var normal = mount.normal();
        look(client, glassCenter().add(normal.z * x, sumY / samples, -normal.x * x));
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
