package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PhoneCourier;
import com.createfly.vaporworks.PhoneGame;
import com.createfly.vaporworks.PhoneHomeLayout;
import com.createfly.vaporworks.PhoneSolitaire;
import com.createfly.vaporworks.PocketPet;
import com.createfly.vaporworks.clientonly.CallHandsetVisual;
import com.createfly.vaporworks.clientonly.CallHandsetVisual.WallControl;
import com.createfly.vaporworks.clientonly.Catalog;
import com.createfly.vaporworks.clientonly.ModRoster;
import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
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
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.SwingAnimation;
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
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.createfly.vaporworks.client.PhoneMenuVerification.*;

/** Exercises the feature paths that need a live world, GUI and graphics device. */
final class TurboMobileFeatureVerification {
    private static String capture;
    private static String film;
    private static long filmSpacing;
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
    private List<PhoneAccessories.Placement> fixtureDesign;
    private PhoneAccessoryPreview editorView;
    private PhoneTricks.Skill tossBefore, spinBefore;
    private ItemStack trickHandset;
    private ItemStack inspectedProp;
    private BlockPos lampWall;
    private float runSwing, airborneLift;
    private ItemStack heldFixture;
    private float foldLift, swingBefore;
    private int orbShots, orbTargets;
    private int shownHandset;
    private boolean openEditorCaptured;

    private static final List<String> HANDSET_GALLERY = List.of("001", "002", "003", "005", "006", "007",
            "008", "008_open", "009", "009_open", "010", "010_open", "011", "012", "013", "014", "016", "015");

    private enum Step {
        START, LAUNCHER_GRID, LAUNCHER_CLOSE_GRID, LAUNCHER_DOCK, LAUNCHER_CLOSE_DOCK,
        SEA_SETUP, CHESS_ART, SOLITAIRE_WIN,
        ARCADE_COURIER, ARCADE_JUMP, ARCADE_SLIDE, COURIER_VAN, COURIER_ROOF, ARCADE_ORBIT, ARCADE_AIM, ARCADE_BLAST, ARCADE_BIRD, ARCADE_PET,
        MARKUP_START, MARKUP, SHARED_PHOTO, CAMERA, CAMERA_PHOTO, CAMERA_VIDEO, CAMERA_FILE,
        ACCESSORY_GHOST, ACCESSORY_OVERLAP, ACCESSORIES,
        ACCESSORIES_OPEN, TRACK_READY, WALK, SPRINT, STILL, JUMP, LAND, HANDSET, LOWERED_WALK,
        ITEM_LAUNCHER, ITEM_FOLD, ITEM_SWING, ITEM_APP, ITEM_SWITCH, ITEM_OFFHAND, ITEM_RELEASE, WALL,
        PREVIEW, MOUNTED, WALL_SHUTTER, WALL_CAPTURE, WALL_ARM, WALL_VIDEO, WALL_STOP, WALL_FILE, WALL_REMOVED,
        TOSS, RAISED_TOSS_READY, RAISED_TOSS, TOSS_MISS, SPIN, TRICK_DROP, SPIN_HELD, SPIN_RELEASE,
        FLIP_OPEN, FLIP_CLOSED, FLIP_REOPEN, PROP_INSPECT, PROP_RELEASE, PROP_TOSS, PROP_MISS, PROP_DROP,
        F5_MI, F5_PRO, PRO_EDITOR, HANDSET_GALLERY, MELON_EDGE, MELON_HELD, MELON_MENU, MELON_F5, F5_RETURN,
        FLASHLIGHT_OFF, FLASHLIGHT_ON, FLASHLIGHT_FLOOR_OFF, FLASHLIGHT_FLOOR_ON, FLASHLIGHT_COMPARE,
        NOTHING_NIGHT, NOTHING_NIGHT_CHECK
    }

    TurboMobileFeatureVerification(PhoneScreen phone) {
        this.phone = phone;
    }

    String result() {
        return "FlashTurbo2021 metadata, filmed grid and dock icon transitions in both directions, "
                + "manual Battleship setup and first shot, textured chess board and legal move, Klondike victory and undo, "
                + "solo and friend courier controls, courier tap, lane swipes, jump, slide and a roof landing, "
                + "offline orb arena, orbit, aim and release, chain bursts, solo swift, "
                + "Tamagotchi shell button; separate Pro and Max shells, registered displays, "
                + "F5 sizes for all 16 phones and 207 props, moving hinges and the covered outer screens, "
                + "Melon Phone with vanilla block textures and proportional edge UVs, case bumper, live screen and square launcher, "
                + "Nothing Phone rear light guides at night and with its bumper, "
                + PhoneAccessories.Design.CATALOG.size() + " catalog meshes, six melon designs, "
                + "phone and accessory paint, orbit, pan, zoom, fold, "
                + "mesh placement preview, alignment, blocked overlap and glass, vanilla melon block and slice quads, "
                + "filmed charm motion while walking, sprinting, jumping and landing, charm motion on folds and swings, "
                + "main-hand launcher and app, offhand launcher, item switch and removal, "
                + "quick tumbling same-hand toss with a timed catch, raised toss and a missed catch, "
                + "fingertip spinner, held rotation past the timed limit, Flip screens in open and closed poses, prop spinner, catch and drop, "
                + "separate trick skill progress, "
                + "clock island, Tab preferences, PNG markup and sharing screen, camera controls, "
                + "both handheld poses, wall viewfinder, broad shutter targets, handheld and wall PNG/AVI, "
                + "wall shutter key and timed video, wall flashlight control, block removal and smooth illumination on a wall and floor";
    }

    static void captureFrame() {
        if (capture == null && film == null) return;
        var client = Minecraft.getInstance();
        var frames = client.gameDirectory.toPath().resolve("verification-frames");
        if (capture != null) {
            Screenshot.grab(frames.toFile(), capture, client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
            capture = null;
        }
        long now = System.nanoTime();
        if (film != null && now >= nextFilmFrame) {
            nextFilmFrame = now + filmSpacing;
            Screenshot.grab(frames.resolve(film).toFile(), "%03d.png".formatted(filmFrame++),
                    client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
        }
    }

    private static void startFilm(Minecraft client, String name, int fps) throws java.io.IOException {
        Files.createDirectories(client.gameDirectory.toPath().resolve("verification-frames").resolve(name).resolve("screenshots"));
        film = name;
        filmSpacing = 1_000_000_000L / fps;
        filmFrame = 0;
        nextFilmFrame = 0;
    }

    boolean tick(Minecraft client) throws Exception {
        if (++ticks > 240) throw new AssertionError("timed out during " + step);
        if (film != null) look(client, client.player.getEyePosition().add(0, 0, 1));
        var pictures = client.gameDirectory.toPath().resolve("screenshots");
        var videos = client.gameDirectory.toPath().resolve("videos");
        switch (step) {
            case START -> {
                Files.createDirectories(client.gameDirectory.toPath().resolve("verification-frames/screenshots"));
                client.getTutorial().setStep(TutorialSteps.NONE);
                verifyClockAndRoster(client);
                var theme = (PhoneTheme) field("theme").get(phone);
                theme.installed.addAll(List.of("courier","bubbles","bird",PocketPet.APP,"match3"));
                open(phone, "home");
                field("statusUntil").setLong(phone, 0);
                var homeApps = (List<?>) method("homeApps").invoke(phone);
                require(!homeApps.contains("game_match3") && !homeApps.contains("birdrace"),
                        "retired games stay hidden with an old launcher profile");
                phone.handDisplay(false);
                next(Step.LAUNCHER_GRID);
            }
            case LAUNCHER_GRID -> {
                if (ticks == 10) startFilm(client, "app-launcher", 30);
                if (ticks < 20) return false;
                clickHomeIcon("settings");
                require(field("app").get(phone).equals("settings") && field("zoomIcon").get(phone).equals("settings"),
                        "tapping the grid starts at the settings icon");
                next(Step.LAUNCHER_CLOSE_GRID);
            }
            case LAUNCHER_CLOSE_GRID -> {
                if (ticks < 16) return false;
                require((float) method("appOpenness", long.class).invoke(phone, System.currentTimeMillis()) == 1,
                        "the settings animation reaches the full display");
                clickControl("Домой");
                require(field("appClosingAt").getLong(phone) > 0 && field("closeFrom").getFloat(phone) == 1,
                        "Home starts the reverse animation");
                next(Step.LAUNCHER_DOCK);
            }
            case LAUNCHER_DOCK -> {
                if (ticks < 16) return false;
                require(field("app").get(phone).equals("home") && field("zoomIcon").get(phone) == null,
                        "the grid is available after returning home");
                clickHomeIcon("contacts");
                require(field("app").get(phone).equals("contacts") && field("zoomIcon").get(phone).equals("contacts"),
                        "tapping the dock starts at the contacts icon");
                next(Step.LAUNCHER_CLOSE_DOCK);
            }
            case LAUNCHER_CLOSE_DOCK -> {
                if (ticks == 16) clickControl("Домой");
                if (ticks < 32) return false;
                film = null;
                require(field("app").get(phone).equals("home"), "closing the dock app returns to the launcher");
                method("launchApp", String.class).invoke(phone, "contacts");
                method("go", String.class).invoke(phone, "home");
                require(field("appClosingAt").getLong(phone) > 0 && field("closeFrom").getFloat(phone) < 1,
                        "closing mid-opening reverses from the current extent");
                open(phone, "battleship");
                next(Step.SEA_SETUP);
            }
            case SEA_SETUP -> {
                if (ticks == 1) {
                    clickControl("Поставить корабль A1");
                    clickControl("Горизонтально");
                    clickControl("Поставить корабль A2");
                    clickControl("Вертикально");
                    clickControl("Поставить корабль E2");
                    clickControl("Поставить корабль E6");
                    clickControl("Убрать последний");
                    clickControl("Поставить корабль F6");
                    capture = "turbomobile-sea-placement.png";
                    return false;
                }
                if (capture != null) return false;
                clickControl("Флот готов");
                clickControl("Выстрел A1");
                open(phone, "chess");
                next(Step.CHESS_ART);
            }
            case CHESS_ART -> {
                if (ticks == 1) {
                    clickControl("e2 · Пешка");
                    capture = "turbomobile-chess-pieces.png";
                    return false;
                }
                if (capture != null) return false;
                clickControl("e4");
                require(controlLabels().contains("e4 · Пешка"), "the piece moved onto e4");
                var deal = new PhoneSolitaire(new Random(5));
                deal.stock.clear();
                for (var column : deal.columns) column.clear();
                Arrays.fill(deal.hidden, 0);
                Arrays.fill(deal.foundation, 13);
                deal.foundation[0] = 12;
                deal.waste.add(12);
                field("solitaire").set(phone, deal);
                open(phone, "solitaire");
                int left = field("left").getInt(phone), top = field("top").getInt(phone);
                var waste = phonePointer(left + 16 + 29 + 12, top + 81 + 18);
                require(phone.mouseClicked(waste, false) && phone.mouseReleased(waste), "selected the final king");
                clickControl("В дом");
                require(deal.won() && field("solitaireWonAt").getLong(phone) > 0, "last foundation card triggers victory");
                next(Step.SOLITAIRE_WIN);
            }
            case SOLITAIRE_WIN -> {
                if (ticks == 9) capture = "turbomobile-solitaire-win.png";
                if (ticks < 12 || capture != null) return false;
                clickControl("Отмена");
                require(!((PhoneSolitaire) field("solitaire").get(phone)).won(), "undo removes the final card and victory overlay");
                launchArcade("game_courier");
                var modes = controlLabels();
                require(!modes.contains("С ботом") && modes.contains("С другом"), "courier menu has solo and friend play");
                press(phone, "Один");
                next(Step.ARCADE_COURIER);
            }
            case ARCADE_COURIER -> {
                if (ticks < 7) return false;
                var courier = arcade().courier;
                require(!courier.started(), "runner is waiting at the starting line");
                arcadeSwipe(0,0);
                require(courier.started(), "tap starts the runner");
                arcadeSwipe(38,0);
                require(courier.lane() == 2, "right swipe changes lanes");
                arcadeSwipe(-38,0);
                require(courier.lane() == 1, "left swipe changes lanes");
                arcadeSwipe(0,-38);
                next(Step.ARCADE_JUMP);
            }
            case ARCADE_JUMP -> {
                if (ticks == 1) {
                    require(arcade().courier.motion(true).height() > 0, "up swipe jumps");
                    capture = "turbomobile-courier.png";
                }
                if (ticks < 4 || arcade().courier.motion(true).height() > 0) return false;
                arcadeSwipe(0,38);
                next(Step.ARCADE_SLIDE);
            }
            case ARCADE_SLIDE -> {
                require(arcade().courier.motion(true).sliding(), "down swipe slides");
                field("game").set(phone, new PhoneGame(PhoneGame.Kind.COURIER, new Random(12)));
                next(Step.COURIER_VAN);
            }
            case COURIER_VAN -> {
                var courier = arcade().courier;
                int van = -1;
                for (int lane = 0; lane < PhoneCourier.LANES; lane++) {
                    if (courier.wave(0).at(lane) == PhoneCourier.Hazard.VAN) { van = lane; break; }
                }
                courier.steer(van < 0 ? courier.parcelLane() : van);
                if (van < 0) return false;
                double speed = Math.min(.064, .028 + Math.floor(courier.motion(true).distance()) * .0012);
                if (courier.progress(true) < 1 - PhoneCourier.VAN_LENGTH / PhoneCourier.WAVE_SPACING - 8 * speed) return false;
                arcadeSwipe(0,-38);
                next(Step.COURIER_ROOF);
            }
            case COURIER_ROOF -> {
                var courier = arcade().courier;
                require(!courier.crashed(), "the swipe clears the approaching van");
                if (ticks < 22 && courier.floor() == PhoneCourier.VAN_ROOF && courier.motion(true).height() == courier.floor()) {
                    capture = "turbomobile-courier-van.png";
                    ticks = 22;
                    return false;
                }
                if (ticks < 24 || capture != null) return false;
                require(Files.exists(client.gameDirectory.toPath().resolve("verification-frames/screenshots/turbomobile-courier-van.png")),
                        "the courier lands and runs on the roof");
                launchArcade("game_bubbles");
                next(Step.ARCADE_ORBIT);
            }
            case ARCADE_ORBIT -> {
                if (ticks < 7) return false;
                var board = arcade().orbBurst;
                double yaw = board.yaw(), pitch = board.pitch();
                orbShots = board.ammo();
                orbTargets = board.targets().size();
                clickControl("Прицел");
                arcadeSwipe(56,24);
                require(board.yaw() > yaw + .30 && board.pitch() > pitch + .08 && !board.flying() && board.ammo() == orbShots,
                        "pointer orbits the 3D arena without spending a shot");
                capture = "turbomobile-orb-arena.png";
                next(Step.ARCADE_AIM);
            }
            case ARCADE_AIM -> {
                if (capture != null) return false;
                arcadeSwipe(-56,-24);
                clickControl("Вращение");
                var start = arcadePointer(-39,12);
                var center = arcadePointer(0,0);
                require(phone.mouseClicked(start,false) && arcade().orbBurst.angle() < -.20, "touch points the launcher");
                require(phone.mouseDragged(center,center.x() - start.x(),center.y() - start.y()), "drag updates the trajectory");
                require(Math.abs(arcade().orbBurst.angle()) < .03 && !arcade().orbBurst.flying(), "aim drag waits for release");
                capture = "turbomobile-orb-aim.png";
                next(Step.ARCADE_BLAST);
            }
            case ARCADE_BLAST -> {
                var board = arcade().orbBurst;
                if (board.ammo() == orbShots) {
                    if (capture != null) return false;
                    require(phone.mouseReleased(arcadePointer(0,0)) && board.flying() && board.ammo() == orbShots - 1,
                            "releasing the pointer launches an orb");
                    return false;
                }
                if (board.bursts().isEmpty()) return false;
                require(board.targets().size() <= orbTargets - 3 && arcade().score >= 300, "a direct hit bursts neighboring spheres");
                if (ticks < 10) {
                    capture = "turbomobile-orb-burst.png";
                    return false;
                }
                if (capture != null) return false;
                launchArcade("game_bird");
                next(Step.ARCADE_BIRD);
            }
            case ARCADE_BIRD -> {
                if (ticks == 7) {
                    require(field("app").get(phone).equals("game_bird") && field("race").get(phone) == null,
                            "swift launches directly into a solo game");
                    arcadeSwipe(0,0);
                    require(arcade().birdStarted, "tap flaps the swift");
                    capture = "turbomobile-swift.png";
                }
                if (ticks < 9) return false;
                ((PhoneTheme)field("theme").get(phone)).pocketPet = new PocketPet(System.currentTimeMillis());
                launchArcade(PocketPet.APP);
                next(Step.ARCADE_PET);
            }
            case ARCADE_PET -> {
                if (ticks < 7) return false;
                require(controlLabels().stream().noneMatch(label -> label.startsWith("Помощник")), "Tamagotchi has manual care controls");
                var pet = ((PhoneTheme)field("theme").get(phone)).pocketPet;
                var toy = (PhoneTamagotchiView.Layout) method("petLayout", int.class, int.class, int.class, boolean.class)
                        .invoke(phone, field("left").getInt(phone) + 16, field("top").getInt(phone) + 77,
                                field("pw").getInt(phone) - 32, false);
                var key = phonePointer(toy.keyX(0),toy.keyY());
                phone.mouseClicked(key,false);
                phone.mouseReleased(key);
                require(pet.needs(System.currentTimeMillis()).food() == 100, "Tamagotchi shell button feeds the pet");
                capture = "turbomobile-tamagotchi.png";
                next(Step.MARKUP_START);
            }
            case MARKUP_START -> {
                if (ticks < 2) return false;
                phone.handDisplay(true);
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
                var editor = (PhoneAccessoryEditor) client.gui.screen();
                pressEditor(editor, "Крышка");
                chooseAccessory(editor, PhoneAccessories.Design.VINYL_MELON_BLOCK);
                movePointer(client, editorView.screenPoint(new Vector3f(.125f, .29f, .04f)));
                next(Step.ACCESSORY_GHOST);
            }
            case ACCESSORY_GHOST -> {
                var previewPoint = editorView.screenPoint(new Vector3f(.125f, .29f, .04f));
                var ghost = (PhoneAccessories.Placement) declared(PhoneAccessoryPreview.class, "ghost").get(editorView);
                boolean blocked = declared(PhoneAccessoryPreview.class, "ghostBlocked").getBoolean(editorView);
                if (ghost == null || ghost.design() != PhoneAccessories.Design.VINYL_MELON_BLOCK || blocked) {
                    if (ticks < 20) {
                        movePointer(client, previewPoint);
                        return false;
                    }
                    var window = client.getWindow();
                    throw new AssertionError("sticker mesh preview at " + previewPoint + ", pointer at "
                            + client.mouseHandler.getScaledXPos(window) + ", " + client.mouseHandler.getScaledYPos(window)
                            + ", hit " + editorView.pick(previewPoint.x, previewPoint.y) + ", ghost " + ghost + ", blocked " + blocked);
                }
                capture = "turbomobile-placement-preview.png";
                next(Step.ACCESSORY_OVERLAP);
            }
            case ACCESSORY_OVERLAP -> {
                if (capture != null) return false;
                var editor = (PhoneAccessoryEditor) client.gui.screen();
                var point = editorView.screenPoint(fixtureDesign.getFirst().point());
                if (!declared(PhoneAccessoryPreview.class, "ghostBlocked").getBoolean(editorView)) {
                    movePointer(client, point);
                    return false;
                }
                clickViewport(editor, point);
                require(PhoneAccessoryStore.local(accessoryProfile).equals(fixtureDesign), "rejected placing vinyl over vinyl");
                clickViewport(editor, editorView.screenPoint(new Vector3f(.125f, .29f, .04f)));
                var placed = PhoneAccessoryStore.local(accessoryProfile);
                require(placed.size() == PhoneAccessories.LIMIT && placed.getLast().design() == PhoneAccessories.Design.VINYL_MELON_BLOCK,
                        "placed the melon block sticker after showing its preview");
                catalog(editor).setScrollAmount(5 * 37);
                dragViewport(editor, editorView.screenPoint(new Vector3f()), InputConstants.MOUSE_BUTTON_RIGHT, -10, -5);
                capture = "turbomobile-accessories.png";
                next(Step.ACCESSORIES);
            }
            case ACCESSORIES -> {
                if (capture != null || ticks < 3) return false;
                var editor = (PhoneAccessoryEditor) client.gui.screen();
                startFilm(client, "editor-hinge", 24);
                pressEditor(editor, "Разложить");
                require(editorView.folding(), "editor starts a hinge transition when the phone opens");
                var list = catalog(editor);
                list.setScrollAmount(list.maxScrollAmount());
                next(Step.ACCESSORIES_OPEN);
            }
            case ACCESSORIES_OPEN -> {
                if (editorView.folding() || capture != null) return false;
                if (!openEditorCaptured) {
                    openEditorCaptured = true;
                    capture = "turbomobile-accessories-open.png";
                    return false;
                }
                film = null;
                client.gui.setScreen(null);
                setPlayableCharm();
                prepareTrack(client);
                toggleHandset();
                next(Step.TRACK_READY);
            }
            case TRACK_READY -> {
                if (!client.player.onGround() || Math.abs(client.player.getY() - track.getY() - 1) > .01
                        || PhoneHandDisplay.frame() == null) return false;
                if (film == null) {
                    capture = "turbomobile-held.png";
                    startFilm(client, "charm-motion", 12);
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
                film = null;
                client.options.keyUp.setDown(false);
                heldFixture = client.player.getMainHandItem().copy();
                client.options.keyUse.setDown(true);
                KeyMapping.click(client.options.keyUse.getDefaultKey());
                next(Step.ITEM_LAUNCHER);
            }
            case ITEM_LAUNCHER -> {
                if (ticks < 9 || PhoneHandDisplay.frame() == null) return false;
                require(client.gui.screen() == null && PhoneHandMode.usingHeldPhone()
                                && PhoneHandMode.displayHand() == InteractionHand.MAIN_HAND,
                        "holding right click raises the real main-hand phone exactly once");
                require(PhoneCallView.hideHeldItem(InteractionHand.MAIN_HAND, heldFixture)
                                && !PhoneCallView.hideHeldItem(InteractionHand.OFF_HAND, heldFixture),
                        "only the active hand's phone item is hidden by the launcher");
                capture = "turbomobile-item-launcher.png";
                client.options.keyUse.setDown(false);
                clickHandModeBinding("hingeBind");
                next(Step.ITEM_FOLD);
            }
            case ITEM_FOLD -> {
                var motion = PhoneAccessoryRender.visual(client.player, accessoryProfile + "_open");
                foldLift = Math.max(foldLift, Math.abs(motion.lift()));
                if (ticks == 4) {
                    require(PhoneHandMode.unfolded() && motion.hingeSpeed() > .5f
                                    && motion.placements().size() == 2,
                            "both melon charms stay attached while the held Duo unfolds");
                    capture = "turbomobile-item-fold.png";
                }
                if (ticks < 22) return false;
                require(foldLift > .045f && Math.abs(motion.hingeSpeed()) < .01f, "folding pulls the cords, then the hinge settles");
                clickHandModeBinding("hingeBind");
                next(Step.ITEM_SWING);
            }
            case ITEM_SWING -> {
                var motion = PhoneAccessoryRender.visual(client.player, accessoryProfile);
                if (ticks < 25) return false;
                if (ticks == 25) {
                    require(!PhoneHandMode.unfolded(), "the held Duo folds back");
                    swingBefore = motion.swing();
                    client.player.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT, false);
                    return false;
                }
                if (ticks < 28) return false;
                require(Math.abs(motion.swing() - swingBefore) > .12f, "a main-arm swing visibly moves the cords");
                for (int attempts = 0; attempts < 20 && !PhoneHandMode.apps().get(PhoneHandMode.focus()).id().equals("clock");
                        attempts++) {
                    PhoneHandMode.key(InputConstants.PRESS, new KeyEvent(InputConstants.KEY_RIGHT, 0, 0));
                }
                require(PhoneHandMode.apps().get(PhoneHandMode.focus()).id().equals("clock"), "launcher focus reached Clock");
                KeyMapping.click(client.options.keyUse.getDefaultKey());
                next(Step.ITEM_APP);
            }
            case ITEM_APP -> {
                if (ticks < 5 || PhoneHandDisplay.frame() == null) return false;
                require(client.gui.screen() instanceof PhoneScreen appScreen && appScreen.handDisplay()
                                && field("app").get(appScreen).equals("clock"),
                        "a second right click opens the selected app in hand");
                capture = "turbomobile-item-app.png";
                next(Step.ITEM_SWITCH);
            }
            case ITEM_SWITCH -> {
                if (capture != null) return false;
                client.player.getInventory().setItem(Inventory.SLOT_OFFHAND, heldFixture.copy());
                client.player.getInventory().setSelectedSlot(1);
                next(Step.ITEM_OFFHAND);
            }
            case ITEM_OFFHAND -> {
                if (ticks == 5) {
                    require(client.gui.screen() == null && !PhoneHandMode.raised(), "changing inventory slots closes the previous phone");
                    KeyMapping.click(client.options.keyUse.getDefaultKey());
                }
                if (ticks < 10 || PhoneHandDisplay.frame() == null) return false;
                require(client.gui.screen() == null && PhoneHandMode.usingHeldPhone()
                                && PhoneHandMode.displayHand() == InteractionHand.OFF_HAND,
                        "right click uses the real offhand phone when the main hand is empty");
                capture = "turbomobile-item-offhand.png";
                next(Step.ITEM_RELEASE);
            }
            case ITEM_RELEASE -> {
                if (capture != null) return false;
                if (ticks == 1 || !client.player.getOffhandItem().isEmpty()) {
                    client.player.getInventory().setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
                    return false;
                }
                if (PhoneHandMode.raised()) return false;
                client.player.getInventory().setSelectedSlot(0);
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
                client.gui.toastManager().clear();
                client.gui.hud.getChat().clearMessages(false);
                tossBefore = PhoneTricks.skill(client, PhoneTricks.Trick.TOSS);
                spinBefore = PhoneTricks.skill(client, PhoneTricks.Trick.SPIN);
                var player = client.player;
                int slot = player.getInventory().getSelectedSlot();
                trickHandset = player.getMainHandItem().copy();
                client.gameMode.handleCreativeModeItemAdd(trickHandset.copy(), 36 + slot);
                startFilm(client, "toss-motion", 24);
                clickTrick(PhoneTricks.Trick.TOSS);
                next(Step.TOSS);
            }
            case TOSS -> {
                var trick = declared(PhoneTricks.class, "current").get(null);
                if (trick == null) {
                    if (ticks < 2) return false;
                    require(PhoneTricks.skill(client, PhoneTricks.Trick.TOSS).equals(tossBefore.completed(true))
                            && PhoneTricks.skill(client, PhoneTricks.Trick.SPIN).equals(spinBefore)
                            && ItemStack.matches(client.player.getMainHandItem(), trickHandset), "catch keeps the same handset and trains toss only");
                    film = null;
                    toggleHandset();
                    client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    next(Step.RAISED_TOSS_READY);
                    return false;
                }
                int elapsed = declared(trick.getClass(), "elapsed").getInt(trick);
                int contact = declared(trick.getClass(), "contact").getInt(trick);
                int target = declared(trick.getClass(), "target").getInt(trick);
                var motion = PhoneTricks.motion(client, false, InteractionHand.MAIN_HAND, 1);
                require(motion != null && PhoneTricks.motion(client, false, InteractionHand.OFF_HAND, 1) == null,
                        "toss stays above the original hand");
                if (elapsed == 2) require(motion.rise() < 0 && motion.rise() == motion.handRise(), "wrist dips with the phone");
                if (elapsed == (PhoneTricks.TOSS_RELEASE_TICK + contact) / 2) {
                    require(motion.rise() > 1 && motion.rise() - motion.handRise() > 1
                            && contact < 22 && motion.tumble() > 115, "the faster toss visibly tumbles above the hand");
                    verifyVerticalToss(motion);
                    capture = "turbomobile-trick-toss.png";
                    client.keyboardHandler.keyPress(client.getWindow().handle(), InputConstants.REPEAT,
                            new KeyEvent(InputConstants.KEY_F9, InputConstants.KEY_F9, 0));
                }
                if (elapsed == target - 1) clickTrick(PhoneTricks.Trick.TOSS);
                if (elapsed == contact + 2) {
                    require(motion.rise() == motion.handRise() && motion.rise() < 0, "wrist follows through on contact");
                    capture = "turbomobile-trick-catch.png";
                }
            }
            case RAISED_TOSS_READY -> {
                if (!PhoneHandMode.raised()) return false;
                startFilm(client, "raised-toss-motion", 24);
                clickTrick(PhoneTricks.Trick.TOSS);
                next(Step.RAISED_TOSS);
            }
            case RAISED_TOSS -> {
                var trick = declared(PhoneTricks.class, "current").get(null);
                if (trick == null) {
                    if (ticks < 2) return false;
                    require(PhoneTricks.skill(client, PhoneTricks.Trick.TOSS).equals(tossBefore.completed(true).completed(false))
                            && PhoneTricks.skill(client, PhoneTricks.Trick.SPIN).equals(spinBefore)
                            && client.player.getMainHandItem().isEmpty(), "a missed toss drops the same inventory handset");
                    film = null;
                    next(Step.TOSS_MISS);
                    return false;
                }
                int elapsed = declared(trick.getClass(), "elapsed").getInt(trick);
                int contact = declared(trick.getClass(), "contact").getInt(trick);
                if (elapsed == (PhoneTricks.TOSS_RELEASE_TICK + contact) / 2) {
                    var avatar = PhoneTricks.avatarMotion(client, 1);
                    require(avatar != null && avatar.hand() == InteractionHand.OFF_HAND && avatar.motion().rise() > .8f,
                            "the raised model tosses above the visible off hand");
                    capture = "turbomobile-raised-toss.png";
                }
                if (elapsed == contact + 4) {
                    var motion = PhoneTricks.motion(client, true, InteractionHand.OFF_HAND, 1);
                    require(motion != null && motion.rise() < motion.handRise() - .8f, "missed phone falls below the hand");
                    capture = "turbomobile-trick-miss.png";
                }
            }
            case TOSS_MISS -> {
                if (!removeFixtureDrop(client)) return false;
                client.options.setCameraType(CameraType.FIRST_PERSON);
                PhoneHandMode.lower();
                trickHandset.set(DataComponents.CUSTOM_NAME, Component.literal("handset_009"));
                client.player.getInventory().setItem(Inventory.SLOT_OFFHAND, trickHandset.copy());
                client.gameMode.handleCreativeModeItemAdd(trickHandset.copy(), 45);
                clickTrick(PhoneTricks.Trick.SPIN);
                next(Step.SPIN);
            }
            case SPIN -> {
                if (ticks == 14) {
                    var motion = PhoneTricks.motion(client, false, InteractionHand.OFF_HAND, 1);
                    require(motion != null && motion.roll() > 5 && motion.grip() > .99f
                            && motion.rise() == 0 && motion.inward() == 0 && motion.tumble() == 0,
                            "off-hand phone spins around the fingertips without being tossed");
                    capture = "turbomobile-trick-spin.png";
                }
                if (ticks < 20 || declared(PhoneTricks.class, "current").get(null) != null) return false;
                require(PhoneTricks.skill(client, PhoneTricks.Trick.SPIN).equals(spinBefore.completed(false))
                        && PhoneTricks.skill(client, PhoneTricks.Trick.TOSS).equals(tossBefore.completed(true).completed(false))
                        && client.player.getOffhandItem().isEmpty(), "missed spinner drops the phone and only trains the spinner");
                next(Step.TRICK_DROP);
            }
            case TRICK_DROP -> {
                if (!removeFixtureDrop(client)) return false;
                client.gui.hud.setOverlayMessage(Component.empty(), false);
                equipInspectionStack(client, trickHandset);
                holdSpin(true);
                clickTrick(PhoneTricks.Trick.SPIN);
                startFilm(client, "held-spinner", 30);
                next(Step.SPIN_HELD);
            }
            case SPIN_HELD -> {
                if (ticks == 20) capture = "turbomobile-flip-spin.png";
                if (ticks < 115) return false;
                var motion = PhoneTricks.motion(client, false, InteractionHand.MAIN_HAND, 1);
                var nextPose = PhoneTricks.motion(client, false, InteractionHand.MAIN_HAND, 0);
                require(motion != null && nextPose != null && motion.grip() == 1
                        && Math.abs(motion.roll() - nextPose.roll()) > 45
                        && declared(PhoneTricks.class, "current").get(null) == null,
                        "holding continues active spin past the timed trick");
                holdSpin(false);
                next(Step.SPIN_RELEASE);
            }
            case SPIN_RELEASE -> {
                if (ticks < 15) return false;
                require(PhoneTricks.motion(client, false, InteractionHand.MAIN_HAND, 1) == null
                        && ItemStack.matches(client.player.getMainHandItem(), trickHandset)
                        && PhoneTricks.skill(client, PhoneTricks.Trick.SPIN).equals(spinBefore.completed(false)),
                        "releasing free spin keeps the phone and skill unchanged");
                film = null;
                capture = "turbomobile-flip-lowered.png";
                KeyMapping.click(client.options.keyUse.getDefaultKey());
                next(Step.FLIP_OPEN);
            }
            case FLIP_OPEN -> {
                if (ticks < 12 || PhoneHandDisplay.frame() == null) return false;
                require(PhoneHandMode.usingHeldPhone() && PhoneCallView.handset(client.player).model().equals("handset_009")
                        && PhoneHandMode.unfolded(), "the held Flip opens to its inner display");
                capture = "turbomobile-flip-open.png";
                clickHandModeBinding("hingeBind");
                next(Step.FLIP_CLOSED);
            }
            case FLIP_CLOSED -> {
                if (ticks < 12 || PhoneHandDisplay.frame() == null) return false;
                require(!PhoneHandMode.unfolded(), "F8 closes the Flip to its cover display");
                capture = "turbomobile-flip-closed.png";
                clickHandModeBinding("hingeBind");
                next(Step.FLIP_REOPEN);
            }
            case FLIP_REOPEN -> {
                if (ticks < 12 || PhoneHandDisplay.frame() == null) return false;
                require(PhoneHandMode.unfolded(), "F8 returns to the inner display");
                PhoneHandMode.lower();
                var model = Catalog.MODELS.stream().filter(entry -> entry.kind().equals("emitter")).findFirst().orElseThrow();
                inspectedProp = new ItemStack(Items.IRON_INGOT);
                inspectedProp.set(DataComponents.CUSTOM_NAME, Component.literal(model.id()));
                equipInspectionStack(client, inspectedProp);
                holdSpin(true);
                clickTrick(PhoneTricks.Trick.SPIN);
                next(Step.PROP_INSPECT);
            }
            case PROP_INSPECT -> {
                if (ticks < 110) return false;
                var motion = PhoneTricks.emitterMotion(client, InteractionHand.MAIN_HAND, 1);
                var previous = PhoneTricks.emitterMotion(client, InteractionHand.MAIN_HAND, 0);
                require(motion != null && previous != null && motion.grip() == 1
                        && Math.abs(net.minecraft.util.Mth.wrapDegrees(motion.roll() - previous.roll()) - 54) < .001f
                        && motion.rise() == 0 && PhoneTricks.motion(client, false, InteractionHand.MAIN_HAND, 1) == null,
                        "the prop uses the same sustained spinner speed and grip as the phone");
                capture = "turbomobile-prop-inspect.png";
                holdSpin(false);
                next(Step.PROP_RELEASE);
            }
            case PROP_RELEASE -> {
                if (ticks < 16) return false;
                require(PhoneTricks.emitterMotion(client, InteractionHand.MAIN_HAND, 1) == null
                        && ItemStack.matches(client.player.getMainHandItem(), inspectedProp), "the prop returns to its regular pose");
                tossBefore = PhoneTricks.skill(client, PhoneTricks.Trick.TOSS);
                clickTrick(PhoneTricks.Trick.TOSS);
                next(Step.PROP_TOSS);
            }
            case PROP_TOSS -> {
                var attempt = declared(PhoneTricks.class, "current").get(null);
                if (attempt == null) {
                    if (ticks < 2) return false;
                    require(ItemStack.matches(client.player.getMainHandItem(), inspectedProp)
                            && PhoneTricks.skill(client, PhoneTricks.Trick.TOSS).equals(tossBefore.completed(true)),
                            "catching an emitter keeps the original item and trains the common toss skill");
                    client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                    clickTrick(PhoneTricks.Trick.TOSS);
                    next(Step.PROP_MISS);
                    return false;
                }
                int elapsed = declared(attempt.getClass(), "elapsed").getInt(attempt);
                int contact = declared(attempt.getClass(), "contact").getInt(attempt);
                int target = declared(attempt.getClass(), "target").getInt(attempt);
                if (elapsed == (PhoneTricks.TOSS_RELEASE_TICK + contact) / 2) {
                    var motion = PhoneTricks.emitterMotion(client, InteractionHand.MAIN_HAND, 1);
                    require(motion != null && motion.rise() - motion.handRise() > 1 && motion.tumble() > 115,
                            "the emitter completes a vertical aerial tumble");
                    verifyVerticalToss(motion);
                    capture = "turbomobile-prop-toss.png";
                }
                if (elapsed == target - 1) clickTrick(PhoneTricks.Trick.TOSS);
            }
            case PROP_MISS -> {
                var attempt = declared(PhoneTricks.class, "current").get(null);
                if (attempt == null) {
                    if (ticks < 2) return false;
                    require(client.player.getMainHandItem().isEmpty()
                            && PhoneTricks.skill(client, PhoneTricks.Trick.TOSS).equals(tossBefore.completed(true).completed(false)),
                            "missing with an emitter drops the same inventory item");
                    next(Step.PROP_DROP);
                    return false;
                }
                if (ticks == 10) capture = "turbomobile-prop-f5.png";
            }
            case PROP_DROP -> {
                if (!removeFixtureDrop(client, inspectedProp)) return false;
                if (!client.gui.hud.isHidden()) client.gui.hud.toggle();
                equipInspectionStack(client, new PhoneHandset(PhoneHandset.MI_9T, null, null).stack(PhoneHandset.MI_9T));
                next(Step.F5_MI);
            }
            case F5_MI -> {
                if (ticks < 10) return false;
                capture = "turbomobile-f5-mi9t.png";
                next(Step.F5_PRO);
            }
            case F5_PRO -> {
                if (ticks == 1) equipInspectionStack(client, new PhoneHandset("handset_005", 0x7d3851, null).stack("handset_005"));
                if (ticks < 10) return false;
                capture = "turbomobile-f5-pro.png";
                next(Step.PRO_EDITOR);
            }
            case PRO_EDITOR -> {
                if (ticks == 1) {
                    if (client.gui.hud.isHidden()) client.gui.hud.toggle();
                    client.options.setCameraType(CameraType.FIRST_PERSON);
                    var pro = new PhoneHandset("handset_005", 0x7d3851, null).stack("handset_005");
                    pro.set(DataComponents.CUSTOM_NAME, Component.literal("handset_005"));
                    equipInspectionStack(client, pro);
                    PhoneAccessoryEditor.open(phone);
                    require(client.gui.screen() instanceof PhoneAccessoryEditor, "opened the iPhone 18 Pro Max in the editor");
                    var editor = (PhoneAccessoryEditor) client.gui.screen();
                    pressEditor(editor, "Крышка");
                    pressEditor(editor, "Стикеры");
                }
                if (ticks < 8) return false;
                capture = "turbomobile-pro-editor.png";
                next(Step.HANDSET_GALLERY);
            }
            case HANDSET_GALLERY -> {
                if (capture != null) return false;
                String profile = HANDSET_GALLERY.get(shownHandset);
                if (ticks < 3) {
                    if (ticks == 1) showHandset(client, profile);
                    return false;
                }
                var editor = (PhoneAccessoryEditor) client.gui.screen();
                var viewport = (PhoneAccessoryPreview) declared(PhoneAccessoryEditor.class, "viewport").get(editor);
                if (viewport.folding()) return false;
                capture = "turbomobile-handset-" + profile + ".png";
                if (++shownHandset == HANDSET_GALLERY.size()) next(Step.MELON_EDGE);
                else ticks = 0;
            }
            case MELON_EDGE -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    var viewport = (PhoneAccessoryPreview) declared(PhoneAccessoryEditor.class, "viewport")
                            .get(client.gui.screen());
                    viewport.side(false);
                    viewport.orbit(-49, 6);
                    viewport.zoom(.45);
                }
                if (ticks < 6) return false;
                capture = "turbomobile-melon-edge.png";
                next(Step.MELON_HELD);
            }
            case MELON_HELD -> {
                if (capture != null) return false;
                if (client.gui.screen() instanceof PhoneAccessoryEditor) {
                    client.gui.setScreen(null);
                    look(client, client.player.getEyePosition().add(0, .04, 1));
                    KeyMapping.click(client.options.keyUse.getDefaultKey());
                }
                if (ticks < 10 || PhoneHandDisplay.frame() == null) return false;
                require(PhoneHandMode.usingHeldPhone() && PhoneCallView.handset(client.player).model().equals(PhoneHandset.MELON),
                        "the renamed melon item opens the live launcher in hand");
                capture = "turbomobile-melon-held.png";
                next(Step.MELON_MENU);
            }
            case MELON_MENU -> {
                if (capture != null) return false;
                if (!(client.gui.screen() instanceof PhoneScreen)) {
                    PhoneClient.open();
                    var menu = (PhoneScreen) client.gui.screen();
                    field("locked").set(menu, false);
                    open(menu, "home");
                    float aspect = field("pw").getInt(menu) / (float) field("ph").getInt(menu);
                    require(aspect > .90f && aspect < .97f, "the melon launcher matches the square handset");
                }
                if (ticks < 12) return false;
                capture = "turbomobile-melon-menu.png";
                next(Step.MELON_F5);
            }
            case MELON_F5 -> {
                if (capture != null) return false;
                if (client.gui.screen() instanceof PhoneScreen) {
                    client.gui.setScreen(null);
                    if (PhoneHandMode.raised()) toggleHandset();
                    client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                }
                if (ticks < 12) return false;
                require(!PhoneHandMode.raised(), "melon handset is lowered for the F5 capture");
                capture = "turbomobile-melon-f5.png";
                next(Step.F5_RETURN);
            }
            case F5_RETURN -> {
                if (capture != null) return false;
                client.gui.setScreen(null);
                client.options.setCameraType(CameraType.FIRST_PERSON);
                equipInspectionStack(client, trickHandset);
                if (PhoneWallMount.lightOn()) PhoneWallMount.toggleLight();
                prepareFlashlightWall(client);
                next(Step.FLASHLIGHT_OFF);
            }
            case FLASHLIGHT_OFF -> {
                if (ticks < 24 || !client.level.getBlockState(lampWall).is(Blocks.STONE)) return false;
                look(client, Vec3.atCenterOf(lampWall));
                capture = "turbomobile-flashlight-off.png";
                next(Step.FLASHLIGHT_ON);
            }
            case FLASHLIGHT_ON -> {
                if (ticks < 8 || capture != null) return false;
                look(client, Vec3.atCenterOf(lampWall));
                if (!PhoneWallMount.lightOn()) PhoneWallMount.toggleLight();
                if (ticks < 14) return false;
                require(PhoneWallMount.lightOn() && PhoneFlashlight.holdingPhone(client.player), "the held beam is enabled");
                capture = "turbomobile-flashlight-on.png";
                next(Step.FLASHLIGHT_FLOOR_OFF);
            }
            case FLASHLIGHT_FLOOR_OFF -> {
                if (capture != null) return false;
                if (PhoneWallMount.lightOn()) PhoneWallMount.toggleLight();
                look(client, Vec3.atBottomCenterOf(track.offset(0, 1, 7)));
                if (ticks < 12) return false;
                capture = "turbomobile-flashlight-floor-off.png";
                next(Step.FLASHLIGHT_FLOOR_ON);
            }
            case FLASHLIGHT_FLOOR_ON -> {
                if (capture != null) return false;
                if (!PhoneWallMount.lightOn()) PhoneWallMount.toggleLight();
                look(client, Vec3.atBottomCenterOf(track.offset(0, 1, 7)));
                if (ticks < 12) return false;
                capture = "turbomobile-flashlight-floor-on.png";
                next(Step.FLASHLIGHT_COMPARE);
            }
            case FLASHLIGHT_COMPARE -> {
                if (ticks < 12 || capture != null) return false;
                var screenshots = client.gameDirectory.toPath().resolve("verification-frames/screenshots");
                var off = ImageIO.read(screenshots.resolve("turbomobile-flashlight-off.png").toFile());
                var on = ImageIO.read(screenshots.resolve("turbomobile-flashlight-on.png").toFile());
                // The camera uses a vertical field of view, so measure offsets in units of frame height.
                double horizontalUnit = on.getHeight() / (double) on.getWidth();
                double leftOfCenter = .5 - .22 * horizontalUnit;
                double middle = lightGain(off, on, .50, .44);
                double shoulder = lightGain(off, on, leftOfCenter, .44);
                require(middle > 30 && shoulder > 12 && middle > shoulder,
                        "the beam lights the center and fades across the eleven-block wall (" + middle + ", " + shoulder + ")");
                assertEvenBeam(off, on, leftOfCenter, .44, .012 * horizontalUnit, 0, 37, "wall");
                var floorOff = ImageIO.read(screenshots.resolve("turbomobile-flashlight-floor-off.png").toFile());
                var floorOn = ImageIO.read(screenshots.resolve("turbomobile-flashlight-floor-on.png").toFile());
                assertEvenBeam(floorOff, floorOn, .5 - .04 * horizontalUnit, .53, 0, .012, 28, "floor");
                PhoneWallMount.toggleLight();
                require(PhoneAccessoryStore.save(accessoryProfile, previousAccessories), "restore fixture accessory profile");
                var saved = client.gameDirectory.toPath().resolve("config/vaporworks-client")
                        .resolve("phone-tricks-" + client.getUser().getProfileId() + ".json");
                var skills = com.google.gson.JsonParser.parseString(Files.readString(saved)).getAsJsonObject();
                require(skills.getAsJsonObject("TOSS").get("xp").getAsInt() == tossBefore.completed(true).completed(false).xp()
                        && skills.getAsJsonObject("SPIN").get("xp").getAsInt() == spinBefore.completed(false).xp(),
                        "independent trick skills persisted to disk");
                next(Step.NOTHING_NIGHT);
            }
            case NOTHING_NIGHT -> {
                var location = new Vec3(track.getX() + .5, track.getY() + 2.55, track.getZ() - 2.9);
                if (ticks == 1) {
                    equipInspectionStack(client, ItemStack.EMPTY);
                    if (!client.gui.hud.isHidden()) client.gui.hud.toggle();
                    var server = client.getSingleplayerServer();
                    server.execute(() -> {
                        var commands = server.getCommands();
                        var sender = server.createCommandSourceStack().withSuppressedOutput();
                        commands.performPrefixedCommand(sender, "time set midnight");
                        String command = "summon minecraft:item_display %s %s %s ".formatted(location.x, location.y, location.z)
                                + "{item:{id:\"minecraft:iron_ingot\",count:1,components:{\"minecraft:item_model\":\"vaporworks:handset_016\"}},"
                                + "transformation:{scale:[2.45f,2.45f,2.45f],translation:[0f,0f,0f],"
                                + "left_rotation:[0f,.9914f,0f,.1305f],right_rotation:[0f,0f,0f,1f]}}";
                        commands.performPrefixedCommand(sender, command);
                    });
                }
                look(client, location);
                if (ticks < 22) return false;
                capture = "turbomobile-nothing-night.png";
                next(Step.NOTHING_NIGHT_CHECK);
            }
            case NOTHING_NIGHT_CHECK -> {
                if (ticks < 6 || capture != null) return false;
                var path = client.gameDirectory.toPath().resolve("verification-frames/screenshots/turbomobile-nothing-night.png");
                if (!Files.isRegularFile(path)) return false;
                var shot = ImageIO.read(path.toFile());
                if (shot == null) return false;
                int glass = shot.getRGB(shot.getWidth() / 2, shot.getHeight() * 47 / 100);
                require((glass >> 16 & 255) < 80 && (glass >> 8 & 255) < 80,
                        "the glass between the light guides stays dark at midnight");
                int bright = 0;
                for (int y = shot.getHeight() * 3 / 10; y < shot.getHeight() * 7 / 10; y++) {
                    for (int x = shot.getWidth() * 2 / 5; x < shot.getWidth() * 3 / 5; x++) {
                        int color = shot.getRGB(x, y);
                        if ((color >> 16 & 255) >= 155 && (color >> 8 & 255) >= 155 && (color & 255) >= 155) bright++;
                    }
                }
                require(bright > shot.getWidth() * shot.getHeight() / 1200,
                        "the rendered light guides stay bright at midnight (" + bright + " pixels)");
                return true;
            }
        }
        return false;
    }

    private void prepareFlashlightWall(Minecraft client) {
        var server = client.getSingleplayerServer();
        var uuid = client.player.getUUID();
        lampWall = track.offset(0, 3, 11);
        server.execute(() -> {
            var level = server.overworld();
            for (var pos : BlockPos.betweenClosed(lampWall.offset(-6, -2, 0), lampWall.offset(6, 3, 0))) {
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
            for (var pos : BlockPos.betweenClosed(track.offset(-7, 0, -3), track.offset(7, 0, 12))) {
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), "time set midnight");
            var player = server.getPlayerList().getPlayer(uuid);
            player.connection.teleport(track.getX() + .5, track.getY() + 1, track.getZ() + .5, 0, 0);
        });
    }

    private static void assertEvenBeam(java.awt.image.BufferedImage off, java.awt.image.BufferedImage on,
                                       double x, double y, double dx, double dy, int samples, String surface) {
        double peak = 0, sharpest = 0, previous = 0, before = 0;
        for (int i = 0; i < samples; i++) {
            double gain = lightGain(off, on, x + dx * i, y + dy * i);
            peak = Math.max(peak, gain);
            if (i >= 2) sharpest = Math.max(sharpest, Math.abs(previous - (before + gain) / 2));
            before = previous;
            previous = gain;
        }
        require(peak > 30 && sharpest < 10, "smooth flashlight profile on " + surface
                + " (peak " + peak + ", largest local jump " + sharpest + ")");
    }

    private static double lightGain(java.awt.image.BufferedImage off, java.awt.image.BufferedImage on, double x, double y) {
        int cx = (int) (on.getWidth() * x), cy = (int) (on.getHeight() * y), total = 0;
        for (int dy = -9; dy <= 9; dy++) {
            for (int dx = -9; dx <= 9; dx++) {
                total += (on.getRGB(cx + dx, cy + dy) >> 8 & 255) - (off.getRGB(cx + dx, cy + dy) >> 8 & 255);
            }
        }
        return total / 361.0;
    }

    private boolean removeFixtureDrop(Minecraft client) {
        return removeFixtureDrop(client, trickHandset);
    }

    private boolean removeFixtureDrop(Minecraft client, ItemStack stack) {
        var area = client.player.getBoundingBox().inflate(5);
        var dropped = stack.copy();
        if (client.level.getEntitiesOfClass(ItemEntity.class, area,
                item -> ItemStack.matches(item.getItem(), dropped)).isEmpty()) return false;
        var server = client.getSingleplayerServer();
        var dimension = client.level.dimension();
        server.execute(() -> server.getLevel(dimension).getEntitiesOfClass(ItemEntity.class, area,
                item -> ItemStack.matches(item.getItem(), dropped)).forEach(ItemEntity::discard));
        return true;
    }

    private static void verifyVerticalToss(PhoneTricks.Motion motion) {
        var pose = new PoseStack();
        pose.translate(.54f, -.47f, -.8f);
        pose.rotate(Axis.ZP.rotationDegrees(-18));
        pose.scale(.31f, .31f, .31f);
        var matrix = pose.last().pose();
        float y = matrix.m31();
        motion.moveItem(pose, HumanoidArm.RIGHT, .31f, false);
        require(matrix.m30() == .54f && matrix.m32() == -.8f && Math.abs(matrix.m31() - y - motion.rise() * .31f) < .001f,
                "the tilted handset's toss moves along the view's vertical axis");
    }

    private void launchArcade(String id) throws Exception {
        method("launchApp", String.class).invoke(phone, id);
    }

    private PhoneGame arcade() throws Exception { return (PhoneGame) field("game").get(phone); }

    private void clickHomeIcon(String id) throws Exception {
        var theme = (PhoneTheme) field("theme").get(phone);
        int slot = theme.appSlots.get(id);
        int left = field("left").getInt(phone), top = field("top").getInt(phone);
        int pw = field("pw").getInt(phone), ph = field("ph").getInt(phone);
        int cell = (pw - 30) / 4;
        int x = left + (pw - 4 * cell) / 2 + slot % 4 * cell + cell / 2;
        int y = PhoneHomeLayout.dock(slot) ? top + PhoneStyle.dockY(theme.device, ph)
                : top + PhoneStyle.gridY(theme.device, ph) + slot % 20 / 4 * PhoneStyle.rowStep(theme.device);
        var at = phonePointer(x, y + 14);
        require(phone.mouseClicked(at, false) && phone.mouseReleased(at), "touch launcher icon " + id);
    }

    private void clickControl(String label) throws Exception {
        for (var child : phone.children()) {
            if (child instanceof PhoneButton button && button.isActive() && button.getMessage().getString().equals(label)) {
                var at = phonePointer(button.getX()+button.getWidth()/2.0,button.getY()+button.getHeight()/2.0);
                require(phone.mouseClicked(at,false), "touch button " + label);
                phone.mouseReleased(at);
                return;
            }
        }
        throw new AssertionError("missing touch button " + label);
    }

    private void arcadeSwipe(int dx, int dy) throws Exception {
        var start = arcadePointer(0,0);
        var end = arcadePointer(dx,dy);
        require(phone.mouseClicked(start,false), "touch target accepts press");
        if (dx != 0 || dy != 0) require(phone.mouseDragged(end,end.x()-start.x(),end.y()-start.y()), "touch target accepts swipe");
        require(phone.mouseReleased(end), "touch target accepts release");
    }

    private MouseButtonEvent arcadePointer(int dx, int dy) throws Exception {
        var board = PhoneArcadeInput.bounds(field("left").getInt(phone),field("top").getInt(phone),
                field("pw").getInt(phone),field("ph").getInt(phone));
        return phonePointer(board.x() + board.width() / 2.0 + dx,board.y() + board.height() / 2.0 + dy);
    }

    private MouseButtonEvent phonePointer(double x, double y) throws Exception {
        var window = Minecraft.getInstance().getWindow();
        float scale = (float) method("phoneScale").invoke(phone);
        double sx = window.getGuiScaledWidth() / 2.0 + (x-field("left").getInt(phone)-field("pw").getInt(phone)/2.0)*scale;
        double sy = window.getGuiScaledHeight() / 2.0 + (y-field("top").getInt(phone)-field("ph").getInt(phone)/2.0)*scale;
        return new MouseButtonEvent(sx,sy,new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT,0));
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
        editorView = viewport;
        var origin = new Vector3f();

        var stock = PhoneAccessoryModel.load(accessoryProfile, new PhoneHandset("handset_008", null, null));
        require(hasTint(stock, 12039881), "preview borrows the default finish from the actual item model");
        int caseColor = 0xa264ee;
        var cased = PhoneAccessoryModel.load(accessoryProfile + "_cased", new PhoneHandset("handset_008", bodyColor, caseColor));
        require(hasTint(cased, bodyColor) && hasTint(cased, caseColor), "preview resolves body paint and the installed case independently");
        var modelField = PhoneAccessoryEditor.class.getDeclaredField("model");
        modelField.setAccessible(true);
        require(hasTint((PhoneAccessoryModel) modelField.get(editor), bodyColor), "editor uses the inventory phone's custom paint");
        verifyHandsetCatalog(client, bodyColor, caseColor);
        for (var entry : Catalog.MODELS) {
            if (!entry.kind().equals("emitter")) continue;
            var prop = new ItemStack(Items.IRON_INGOT);
            prop.set(DataComponents.CUSTOM_NAME, Component.literal(entry.id()));
            verifyHandheldSize(client, prop, .39);
        }
        for (var profile : com.createfly.vaporworks.clientonly.LaptopDevices.profiles()) {
            var portable = new ItemStack(Items.IRON_INGOT);
            portable.set(DataComponents.CUSTOM_NAME, Component.literal(profile.label()));
            verifyHandheldSize(client, portable, .58);
        }
        verifyAccessoryCatalog(client, editor, viewport, origin, modelField);
    }

    private static void verifyHandsetCatalog(Minecraft client, int bodyColor, int caseColor) {
        var pro = handsetShell("handset_001", false, false);
        var max = handsetShell("handset_005", false, false);
        require(pro.width() + .028f < max.width() && pro.height() + .074f < max.height(),
                "18 Pro and Pro Max resolve separate chassis");
        var mi = new PhoneHandset(PhoneHandset.MI_9T, null, null).stack(PhoneHandset.MI_9T);
        double limit = verifyHandheldSize(client, mi, .48) * 1.045;
        for (int id = 1; id <= 16; id++) {
            String model = "handset_%03d".formatted(id);
            var shell = handsetShell(model, false, false);
            require(shell.surfaces().stream().map(PhoneAccessoryModel.Surface::normal)
                    .anyMatch(n -> Math.abs(n.x) > .12f && Math.abs(n.y) > .12f), "rounded edges are baked for " + model);
            verifyHandheldSize(client, new PhoneHandset(model, null, null).stack(model), limit);
            verifyHandheldSize(client, new PhoneHandset(model, bodyColor, caseColor).stack(model), limit);
            verifyDisplayGeometry(model, false, false);
            verifyDisplayGeometry(model, false, true);
            if (PhoneHandMode.foldable(model)) {
                verifyHandheldSize(client, new PhoneHandset(model, bodyColor, null).stack(model + "_open"), limit);
                verifyDisplayGeometry(model, true, false);
                var open = handsetShell(model, true, false);
                boolean flip = model.equals("handset_009");
                var hit = open.pick(new Vector3f(flip ? 0 : .20f, flip ? .32f : 0, 0), new Vector3f(0, 0, 1));
                require(hit != null && hit.surface().glass() && open.place(PhoneAccessories.Style.RESIN, hit, 0, false) == null,
                        "outer display glass is present and disallows stickers on " + model);
                var folding = FoldingView.of(open, shell, List.of(), flip);
                require(!folding.stationary().isEmpty() && !folding.moving().isEmpty()
                                && folding.rotation(.5f).transform(flip ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0)).z < -.99f,
                        "the hinge can turn a separate physical leaf for " + model);
            }
        }
        verifyMelonShell();
        verifyNothingShell();
    }

    private static void verifyMelonShell() {
        var shell = handsetShell(PhoneHandset.MELON, false, false);
        var cased = handsetShell(PhoneHandset.MELON, false, true);
        var vanilla = PhoneAccessoryModel.itemSurfaces(PhoneAccessories.VanillaItem.MELON);
        require(shell.width() / shell.height() > .89f && shell.width() / shell.height() < .96f,
                "melon phone has a nearly square chassis");
        for (var direction : List.of(new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0))) {
            var hit = shell.pick(new Vector3f(), direction);
            require(hit != null && hit.surface().sprite().pixelArt() && vanilla.stream().anyMatch(face ->
                            Arrays.equals(face.sprite().pixels(), hit.surface().sprite().pixels())),
                    "the rear, side and top use the vanilla pixel texture");
            if (direction.z == 0) {
                var face = hit.surface();
                var quad = face.quad();
                var uv = face.uv();
                float across = uv[0].distance(uv[1]) / quad.a().distance(quad.b());
                float along = uv[0].distance(uv[3]) / quad.a().distance(quad.d());
                require(Math.max(across, along) / Math.min(across, along) < 1.24f,
                        "the rind has proportional texels along " + direction + " (" + across + ", " + along + ")");
            }
        }
        var rear = cased.pick(new Vector3f(), new Vector3f(0, 0, 1));
        require(rear != null && rear.surface().sprite().pixelArt() && hasTint(cased, 0x7b91cf),
                "the case bumper leaves the rind visible");
        require(cased.place(PhoneAccessories.Style.STICKER, rear, 0, false) != null
                        && cased.place(PhoneAccessories.Style.STICKER,
                                cased.pick(new Vector3f(), new Vector3f(0, 0, -1)), 0, false) == null,
                "the melon back accepts accessories and its screen blocks placement");
    }

    private static void verifyNothingShell() {
        for (boolean cased : List.of(false, true)) {
            var shell = handsetShell(PhoneHandset.NOTHING, false, cased);
            require(hasTint(shell, PhoneHandset.NOTHING_GRAY) && (!cased || hasTint(shell, 0x7b91cf)),
                    "the graphite Nothing finish shows through the open-back case");
            var glyph = shell.surfaces().stream().filter(face -> face.lightEmission() == 15).toList();
            require(glyph.size() == 1 && glyph.getFirst().face() == PhoneAccessories.Face.POS_Z,
                    "the Nothing rear light guides use a separate full-bright surface with or without a case");
            var pixels = glyph.getFirst().sprite().pixels();
            require(Arrays.stream(pixels).anyMatch(p -> (p >>> 24) == 0)
                            && Arrays.stream(pixels).anyMatch(p -> p == 0xfff2fbff),
                    "the Glyph texture leaves the rear components visible");
            var rear = shell.pick(new Vector3f(), new Vector3f(0, 0, 1));
            require(rear != null && rear.surface().lightEmission() == 0
                            && shell.place(PhoneAccessories.Style.STICKER, rear, 0, false) != null,
                    "the Glyph decal leaves the physical rear glass available for accessories");
        }
    }

    private static PhoneAccessoryModel handsetShell(String model, boolean unfolded, boolean cased) {
        var handset = new PhoneHandset(model, null, cased ? 0x7b91cf : null);
        return PhoneAccessoryModel.load(PhoneAccessoryStore.physical(model, cased, unfolded), handset);
    }

    private static void verifyDisplayGeometry(String model, boolean unfolded, boolean cased) {
        var display = PhoneModelDimensions.of(model, unfolded).display();
        var shell = handsetShell(model, unfolded, cased);
        var origin = new Vector3f((display.left() + display.right() - 16) / 32,
                (display.bottom() + display.top() - 16) / 32, (display.depth() - 8) / 16);
        var hit = shell.pick(origin, new Vector3f(0, 0, -1));
        require(hit != null && hit.surface().glass() && Math.abs(hit.depth()) < .006f,
                "live display follows glass for " + model + " unfolded=" + unfolded + " case=" + cased);
    }

    private void showHandset(Minecraft client, String profile) throws Exception {
        String model = "handset_" + profile.substring(0, 3);
        boolean melon = model.equals(PhoneHandset.MELON);
        var stack = melon ? new ItemStack(Items.IRON_INGOT) : new PhoneHandset(model, null, null).stack(model);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal(melon ? "Арбузный телефон" : model));
        equipInspectionStack(client, stack);
        PhoneAccessoryEditor.open(phone);
        require(client.gui.screen() instanceof PhoneAccessoryEditor, "opened the gallery model " + profile);
        var editor = (PhoneAccessoryEditor) client.gui.screen();
        boolean unfolded = profile.endsWith("_open");
        if (declared(PhoneAccessoryEditor.class, "unfolded").getBoolean(editor) != unfolded) {
            pressEditor(editor, unfolded ? "Разложить" : "Сложить");
        }
        pressEditor(editor, profile.equals("009") ? "Экран" : "Крышка");
        var viewport = (PhoneAccessoryPreview) declared(PhoneAccessoryEditor.class, "viewport").get(editor);
        dragViewport(editor, viewport.screenPoint(new Vector3f()), InputConstants.MOUSE_BUTTON_RIGHT, -22, -9);
    }

    private void verifyAccessoryCatalog(Minecraft client, PhoneAccessoryEditor editor, PhoneAccessoryPreview viewport,
                                        Vector3f origin, Field modelField) throws Exception {
        var vanillaBlock = PhoneAccessoryModel.itemSurfaces(PhoneAccessories.VanillaItem.MELON);
        var vanillaSlice = PhoneAccessoryModel.itemSurfaces(PhoneAccessories.VanillaItem.SLICE);
        require(PhoneAccessories.VanillaItem.MELON.stack().is(Items.MELON)
                        && vanillaBlock.stream().map(PhoneAccessoryModel.Surface::sprite).distinct().count() == 2,
                "block sticker and charm use the vanilla melon rind and top sprites");
        require(PhoneAccessories.VanillaItem.SLICE.stack().is(Items.MELON_SLICE)
                        && vanillaSlice.stream().anyMatch(face -> java.util.Arrays.stream(face.sprite().pixels())
                                .anyMatch(pixel -> (pixel >>> 24) == 0)),
                "slice sticker and charm use the vanilla melon slice with a transparent silhouette");

        int fullHeight = editor.height, fullWidth = editor.width;
        editor.resize(320, Math.min(fullHeight, 260));
        verifyEditorControls(client, editor);
        var compact = catalog(editor);
        require(compact.children().size() == PhoneAccessories.Design.CATALOG.size(), "all designs are available in the catalog");
        require(compact.maxScrollAmount() > 0 && editor.mouseScrolled(compact.getX() + 6, compact.getY() + 6, 0, -2)
                && compact.scrollAmount() > 0, "wheel scrolls the clipped accessory catalog");
        compact.setScrollAmount(0);
        editor.resize(fullWidth, fullHeight);
        verifyEditorControls(client, editor);
        pressEditor(editor, "Брелки");
        require(catalog(editor).children().size() == PhoneAccessories.Design.CATALOG.stream()
                .filter(design -> design.style == PhoneAccessories.Style.CHARM).count(), "charm filter shows only charms");
        pressEditor(editor, "Все");
        pressEditor(editor, "Экран");
        for (var style : PhoneAccessories.Style.values()) {
            chooseAccessory(editor, style);
            clickViewport(editor, viewport.screenPoint(origin));
            require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "display does not accept " + style);
        }

        pressEditor(editor, "Крышка");
        pressEditor(editor, "Стикеры");
        chooseAccessory(editor, PhoneAccessories.Design.FOIL_COMPASS);
        pressEditor(editor, "Хвойный");
        clickViewport(editor, viewport.screenPoint(origin));
        var painted = PhoneAccessoryStore.local(accessoryProfile);
        require(painted.size() == 1 && painted.getFirst().design() == PhoneAccessories.Design.FOIL_COMPASS
                && painted.getFirst().paint() == PhoneAccessories.Paint.FOREST, "filtered new foil design keeps the chosen pigment");
        editor.resize(320, Math.min(fullHeight, 240));
        verifyEditorControls(client, editor);
        editor.resize(fullWidth, fullHeight);
        pressEditor(editor, "Удалить");
        pressEditor(editor, "Все");
        require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "new tinted foil can be removed");
        var center = viewport.screenPoint(origin);
        require(editor.mouseScrolled(center.x, center.y, 0, 2) && viewport.zoomPercent() > 100, "wheel zooms around the pointer");
        int left = InputConstants.MOUSE_BUTTON_LEFT, right = InputConstants.MOUSE_BUTTON_RIGHT;
        int middle = InputConstants.MOUSE_BUTTON_MIDDLE;
        var rimPoints = List.of(new Vector3f(.19f, .19f, .045f), new Vector3f(-.19f, .19f, .045f),
                new Vector3f(.19f, -.19f, .045f));
        var beforeOrbit = rimPoints.stream().map(viewport::screenPoint).toList();
        dragViewport(editor, center, left, 48, 23);
        require(IntStream.range(0, rimPoints.size())
                .anyMatch(i -> viewport.screenPoint(rimPoints.get(i)).distance(beforeOrbit.get(i)) > 2),
                "left-drag freely orbits the phone");
        require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "orbit with a catalog tool does not attach it");
        var beforePan = viewport.screenPoint(origin);
        dragViewport(editor, center, middle, 11, -9);
        require(viewport.screenPoint(origin).distance(beforePan) > 10, "middle-drag pans the view");
        pressEditor(editor, "Крышка");
        pressEditor(editor, "По центру");
        require(viewport.zoomPercent() == 100 && viewport.screenPoint(origin).distance(center) < .1, "center restores framing");

        pressEditor(editor, "Сетка");
        var positions = new float[][] {{-.145f, -.175f}, {.175f, .10f}, {-.24f, -.25f}, {-.133f, .18f}, {.12f, -.17f}};
        var choices = List.of(PhoneAccessories.Design.VINYL_MELON, PhoneAccessories.Design.FOIL_MELON,
                PhoneAccessories.Design.CHARM_MELON_BLOCK, PhoneAccessories.Design.RESIN_MELON, PhoneAccessories.Design.GRIP_FLOWER);
        int index = 0;
        for (var accessory : choices) {
            chooseAccessory(editor, accessory);
            if (accessory.style == PhoneAccessories.Style.CHARM) pressEditor(editor, "Мятный");
            var point = positions[index];
            clickViewport(editor, viewport.screenPoint(new Vector3f(point[0], point[1], 0)));
            var saved = PhoneAccessoryStore.local(accessoryProfile);
            require(saved.size() == ++index && saved.getLast().design() == accessory,
                    "persisted accessory " + accessory + " (" + saved.size() + " saved)");
            require(saved.getLast().x() % 12 == 8 && saved.getLast().y() % 12 == 8, "snap uses a model-space grid for " + accessory);
        }
        pressEditor(editor, "В центр");
        pressEditor(editor, "Раскрыть упор");
        pressEditor(editor, "Розовый");
        var socket = PhoneAccessoryStore.local(accessoryProfile).getLast();
        var caseCenter = ((PhoneAccessoryModel) modelField.get(editor)).center();
        require(Math.abs(socket.point().x - caseCenter.x) <= .0053f && Math.abs(socket.point().y - caseCenter.y) <= .0053f
                        && socket.option() == 1 && socket.paint() == PhoneAccessories.Paint.PINK,
                "popsocket centered, expanded and recolored");

        var charm = PhoneAccessoryStore.local(accessoryProfile).get(2);
        var from = mouse(viewport.screenPoint(charm.point()), left);
        var to = mouse(viewport.screenPoint(new Vector3f(-.24f, -.12f, .046f)), left);
        editor.mouseClicked(from, false);
        editor.mouseDragged(to, to.x() - from.x(), to.y() - from.y());
        editor.mouseReleased(to);
        pressEditor(editor, "Шнурок средний");
        pressEditor(editor, "Шнурок короткий");
        var design = PhoneAccessoryStore.local(accessoryProfile);
        require(design.get(2).y() != charm.y() && design.get(2).option() == 2
                && design.get(2).paint() == PhoneAccessories.Paint.MINT, "drag and cord length preserve the selected charm color");
        var current = viewport.screenPoint(design.get(2).point());
        var blocked = viewport.screenPoint(design.getFirst().point());
        dragViewport(editor, current, left, blocked.x - current.x, blocked.y - current.y);
        require(PhoneAccessoryStore.local(accessoryProfile).equals(design), "moving an attachment cannot stack it on another");
        chooseAccessory(editor, PhoneAccessories.Design.CHARM_MELON_SLICE);
        clickViewport(editor, viewport.screenPoint(new Vector3f(.17f, -.135f, .04f)));
        design = PhoneAccessoryStore.local(accessoryProfile);
        require(design.size() == 6 && design.getLast().design() == PhoneAccessories.Design.CHARM_MELON_SLICE,
                "saved both melon keychains as separate models");

        var profile = PhoneAccessoryEditor.class.getDeclaredField("profile");
        profile.setAccessible(true);
        float closedSize = ((PhoneAccessoryModel) modelField.get(editor)).fitSize();
        pressEditor(editor, "Разложить");
        float openSize = ((PhoneAccessoryModel) modelField.get(editor)).fitSize();
        require(profile.get(editor).equals(accessoryProfile + "_open")
                        && Math.abs(openSize / closedSize - 164.6f / 117.8f) < .035f,
                "unfolded the Duo to the calibrated width");
        var openCharms = PhoneAccessoryStore.local(accessoryProfile + "_open");
        require(openCharms.stream().map(PhoneAccessories.Placement::design).toList().equals(List.of(
                PhoneAccessories.Design.CHARM_MELON_BLOCK, PhoneAccessories.Design.CHARM_MELON_SLICE)),
                "both melon keychains transfer to the open model");
        pressEditor(editor, "Экран");
        chooseAccessory(editor, PhoneAccessories.Style.RESIN);
        clickViewport(editor, viewport.screenPoint(new Vector3f(-.22f, 0, 0)));
        require(PhoneAccessoryStore.local(accessoryProfile + "_open").equals(openCharms), "the open inner screen also rejects resin");
        pressEditor(editor, "Сложить");
        require(profile.get(editor).equals(accessoryProfile) && PhoneAccessoryStore.local(accessoryProfile).equals(design),
                "folded the Duo without losing its design");
        pressEditor(editor, "Крышка");
        var hanging = PhoneAccessories.geometry(List.of(design.get(2)), 0, 0, new Vector3f(0, 0, 1), 0);
        require(hanging.stream().flatMap(quad -> java.util.stream.Stream.of(quad.a(), quad.b(), quad.c(), quad.d()))
                .map(viewport::screenPoint).allMatch(p -> viewport.contains(p.x, p.y)), "full-length charm fits in the editor");
        catalog(editor).setScrollAmount(0);
        fixtureDesign = design;
    }

    private static boolean hasTint(PhoneAccessoryModel model, int rgb) {
        return model.surfaces().stream().anyMatch(surface -> (surface.quad().color() & 0xffffff) == rgb);
    }

    private static void verifyEditorControls(Minecraft client, PhoneAccessoryEditor editor) {
        var buttons = editor.children().stream().filter(Button.class::isInstance)
                .map(Button.class::cast).filter(button -> button.visible && button.getHeight() >= 13).toList();
        for (int i = 0; i < buttons.size(); i++) {
            var button = buttons.get(i);
            String label = button.getMessage().getString();
            require(PhoneTypography.controlWidth(client.font, label) <= button.getWidth() - 4,
                    "editor label fits at " + editor.width + " GUI pixels: " + label);
            require(button.getX() >= 0 && button.getX() + button.getWidth() <= editor.width
                            && button.getY() >= 0 && button.getY() + button.getHeight() <= editor.height,
                    "editor button stays inside the screen: " + label);
            for (var other : buttons.subList(0, i)) {
                boolean overlap = button.getX() < other.getX() + other.getWidth()
                        && other.getX() < button.getX() + button.getWidth()
                        && button.getY() < other.getY() + other.getHeight()
                        && other.getY() < button.getY() + button.getHeight();
                require(!overlap, "editor controls are separated: " + label + " / " + other.getMessage().getString());
            }
        }
    }

    private static double verifyHandheldSize(Minecraft client, ItemStack stack, double maximum) {
        var state = new net.minecraft.client.renderer.item.ItemStackRenderState();
        double largest = 0;
        for (var hand : List.of(net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
            client.getItemModelResolver().updateForTopItem(state, stack, hand, client.level, client.player, 0);
            var bounds = state.getModelBoundingBox();
            double span = Math.max(bounds.getXsize(), Math.max(bounds.getYsize(), bounds.getZsize()));
            require(!state.isEmpty() && span > .15 && span <= maximum,
                    "hand-sized baked " + hand + " model for " + stack.getHoverName().getString() + " (" + span + ")");
            largest = Math.max(largest, span);
        }
        return largest;
    }

    private static ObjectSelectionList<?> catalog(PhoneAccessoryEditor editor) {
        return editor.children().stream().filter(ObjectSelectionList.class::isInstance)
                .map(item -> (ObjectSelectionList<?>)item).findFirst().orElseThrow();
    }

    private static void chooseAccessory(PhoneAccessoryEditor editor, PhoneAccessories.Style style) {
        chooseAccessory(editor, PhoneAccessories.Design.of(style, 0));
    }

    private static void chooseAccessory(PhoneAccessoryEditor editor, PhoneAccessories.Design design) {
        var list = catalog(editor);
        for (int i = 0; i < list.children().size(); i++) {
            var card = (ObjectSelectionList.Entry<?>)list.children().get(i);
            if (!card.getNarration().getString().startsWith(design.label + ".")) continue;
            list.setScrollAmount(Math.min(i * PhoneAccessoryEditor.CATALOG_ROW, list.maxScrollAmount()));
            var point = new Vector3f(card.getX() + 12, card.getY() + 16, 0);
            require(editor.mouseClicked(mouse(point, InputConstants.MOUSE_BUTTON_LEFT), false), "catalog selected " + design);
            editor.mouseReleased(mouse(point, InputConstants.MOUSE_BUTTON_LEFT));
            return;
        }
        throw new AssertionError("missing catalog card " + design);
    }

    private static Field declared(Class<?> type, String name) throws ReflectiveOperationException {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void movePointer(Minecraft client, Vector3f point) {
        var window = client.getWindow();
        client.mouseHandler.onMove(window.handle(),
                point.x * window.getScreenWidth() / window.getGuiScaledWidth(),
                point.y * window.getScreenHeight() / window.getGuiScaledHeight(), 0, 0);
    }

    private static void clickTrick(PhoneTricks.Trick trick) {
        KeyMapping.click(InputConstants.Type.KEYBOARD.getOrCreate(trick.defaultKey));
    }

    private static void holdSpin(boolean down) {
        KeyMapping.set(InputConstants.Type.KEYBOARD.getOrCreate(PhoneTricks.Trick.SPIN.defaultKey), down);
    }

    private static void equipInspectionStack(Minecraft client, ItemStack stack) {
        int slot = client.player.getInventory().getSelectedSlot();
        client.player.getInventory().setItem(slot, stack.copy());
        client.gameMode.handleCreativeModeItemAdd(stack.copy(), 36 + slot);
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
        var handset = PhoneHandset.local();
        var model = PhoneAccessoryModel.load(accessoryProfile, handset);
        float rear = PhoneModelDimensions.of(handset.model(), false).rear();
        var rim = model.pick(new Vector3f(.145f, -1, (rear - 8.22f) / 16), new Vector3f(0, -1, 0));
        var charm = model.place(PhoneAccessories.Design.CHARM_MELON_BLOCK, rim, 2, PhoneAccessories.Paint.ORIGINAL, false);
        require(charm != null && charm.face() == PhoneAccessories.Face.NEG_Y, "mounted the long charm on the bottom rim");
        var design = new ArrayList<>(PhoneAccessoryStore.local(accessoryProfile));
        design.set(2, charm);
        require(PhoneAccessoryStore.save(accessoryProfile, design), "saved the rim attachment for the walking test");
    }

    private static void toggleHandset() throws ReflectiveOperationException {
        clickHandModeBinding("bind");
    }

    private static void clickHandModeBinding(String name) throws ReflectiveOperationException {
        KeyMapping.click(((KeyMapping) declared(PhoneHandMode.class, name).get(null)).getDefaultKey());
    }

    private List<String> controlLabels() {
        return phone.children().stream().filter(AbstractWidget.class::isInstance)
                .map(item -> ((AbstractWidget)item).getMessage().getString()).toList();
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
