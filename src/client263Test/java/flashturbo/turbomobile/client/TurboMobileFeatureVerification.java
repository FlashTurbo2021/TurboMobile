package flashturbo.turbomobile.client;

import flashturbo.turbomobile.platform.GuiCompat;
import flashturbo.turbomobile.clientonly.ClientMod;
import flashturbo.turbomobile.PhoneCourier;
import flashturbo.turbomobile.PhoneGame;
import flashturbo.turbomobile.PhoneHomeLayout;
import flashturbo.turbomobile.PhoneSolitaire;
import flashturbo.turbomobile.PocketPet;
import flashturbo.turbomobile.clientonly.CallHandsetVisual;
import flashturbo.turbomobile.clientonly.CallHandsetVisual.WallControl;
import flashturbo.turbomobile.clientonly.Catalog;
import flashturbo.turbomobile.clientonly.ModRoster;
import flashturbo.turbomobile.clientonly.PhoneAccessoryRender;
import flashturbo.turbomobile.clientonly.RenameModelButton;
import flashturbo.turbomobile.clientonly.mixin.PhoneAccessoryItemStateAccess;
import flashturbo.turbomobile.clientonly.mixin.PhoneAccessoryLayerAccess;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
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
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.phys.AABB;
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
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static flashturbo.turbomobile.client.PhoneMenuVerification.*;

/** Exercises the feature paths that need a live world, GUI and graphics device. */
final class TurboMobileFeatureVerification {
    private static String capture;
    private static HumanoidArm expectedHand;
    private static int holdingHands, otherHands;
    private static String handRenderError;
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
    private PhoneScreen phoneBeforeFox;
    private boolean foxRendered;
    private Vec3 movementOrigin;
    private float foldLift, swingBefore;
    private int orbShots, orbTargets;
    private int shownHandset;
    private boolean openEditorCaptured;
    private UUID droppedNothing;
    private CompletableFuture<Integer> chestPhones;
    private CompletableFuture<Boolean> creativePhone;
    private int creativeSlot;
    private ItemStack galleryHeld;

    private static final List<String> HANDSET_GALLERY = List.of("001", "002", "003", "005", "006", "007",
            "008", "008_open", "009", "009_open", "010", "010_open", "011", "012", "013", "014", "016", "015");

    private enum Step {
        START, LAUNCHER_GRID, LAUNCHER_CLOSE_GRID, LAUNCHER_DOCK, LAUNCHER_CLOSE_DOCK,
        MARKET_FILTERS, MARKET_INSTALLED, FOLD_SPREAD, FOLD_APP, FOLD_RECENT_READY, FOLD_RECENT_OPEN,
        FOLD_RECENT_CLOSE, FOLD_COLLAPSED,
        SEA_SETUP, CHESS_ART, SOLITAIRE_WIN,
        ARCADE_COURIER, ARCADE_JUMP, ARCADE_SLIDE, COURIER_VAN, COURIER_ROOF, ARCADE_ORBIT, ARCADE_AIM, ARCADE_BLAST, ARCADE_BIRD, ARCADE_PET,
        MARKUP_START, MARKUP, SHARED_PHOTO, CAMERA, CAMERA_PHOTO, CAMERA_VIDEO, CAMERA_FILE, GALLERY_VIDEO,
        ACCESSORY_GHOST, ACCESSORY_OVERLAP, ACCESSORIES,
        ACCESSORIES_OPEN, TRACK_READY, WALK, SPRINT, STILL, JUMP, LAND, HANDSET, LOWERED_WALK,
        ITEM_LAUNCHER, ITEM_FOLD, ITEM_LOOK_DOWN, ITEM_EDITOR, ITEM_SWING, ITEM_PAGE_FORWARD, ITEM_PAGE_REVERSE,
        ITEM_APP, ITEM_FOX_MAIN, ITEM_FOX_CONTACTS, ITEM_SWITCH, ITEM_WALK_GAME, ITEM_WALK_CAMERA,
        ITEM_OFFHAND, ITEM_RELEASE, ITEM_MAP, WALL_SETUP, WALL,
        PREVIEW, MOUNTED, WALL_SHUTTER, WALL_CAPTURE, WALL_ARM, WALL_VIDEO, WALL_STOP, WALL_FILE, WALL_REMOVED,
        TOSS, RAISED_TOSS_READY, RAISED_TOSS, TOSS_MISS, SPIN, TRICK_DROP, SPIN_HELD, SPIN_RELEASE,
        FLIP_OPEN, FLIP_CLOSED, FLIP_REOPEN, PROP_INSPECT, PROP_RELEASE, PROP_TOSS, PROP_MISS, PROP_DROP,
        F5_MI, F5_PRO, PRO_EDITOR, MODEL_CATALOG, GRIP_FRONT, GRIP_REAR, LOWERED_FOLD_OPEN, LOWERED_FOLD_CLOSED, OFFHAND_FOLD,
        HANDSET_GALLERY, NOTHING_GLASS_TURN, MELON_EDGE, MELON_HELD, MELON_RECENT, MELON_MENU, MELON_MARKET, MELON_F5, F5_RETURN,
        FLASHLIGHT_OFF, FLASHLIGHT_ON, FLASHLIGHT_FLOOR_OFF, FLASHLIGHT_FLOOR_ON,
        FLASHLIGHT_CLOSE_OFF, FLASHLIGHT_CLOSE_ON, FLASHLIGHT_CAMERA_OFF, FLASHLIGHT_CAMERA_ON,
        FLASHLIGHT_SELFIE_OFF, FLASHLIGHT_SELFIE_ON, FLASHLIGHT_COMPARE, FLASHLIGHT_F5,
        NOTHING_DAY, NOTHING_NIGHT, NOTHING_NIGHT_CHECK, GLYPH_DARK, GLYPH_DROP, GLYPH_PICKUP, GLYPH_COMPARE,
        ANVIL_PREVIEWS, ANVIL_CREATIVE, ANVIL_RECEIVED
    }

    TurboMobileFeatureVerification(PhoneScreen phone) {
        this.phone = phone;
    }

    String result() {
        return "FlashTurbo2021 metadata, filmed grid and dock icon transitions in both directions, "
                + "market category partition and filtered install, two interactive Fold pages and retained slots on collapse, "
                + "six Melon launcher columns, persistent recent shortcuts with distinct random suggestions, "
                + "recent-tile launch and return animations, held Melon recent-tile key navigation, "
                + "standalone 3D editor on the home screen and in the held launcher with cursor restoration, "
                + "filmed held page animation in both directions, captured cursor in Clock, Mines, Blocks, 3D editor and its previews, "
                + "walking and mouse look in the held camera and games, original movement keys without app shortcuts, "
                + "manual Battleship setup and first shot, textured chess board and legal move, Klondike victory and undo, "
                + "solo and friend courier controls, courier tap, lane swipes, jump, slide and a roof landing, "
                + "offline orb arena, orbit, aim and release, chain bursts, solo Floppy Bird and solo Tamagotchi, "
                + "Tamagotchi shell button; separate Pro and Max shells, registered displays, "
                + "F5 sizes for all 16 phones and 207 props, moving hinges and the covered outer screens, "
                + "Melon Phone with vanilla block textures and proportional edge UVs, case bumper, live screen and square launcher, "
                + "Nothing Phone clear glass at two angles, distinct handset finishes, Glyph guides at night and with its bumper, "
                + "16 selectable handset previews, first-person grip and both handset faces without changing inventory, "
                + "reduced motion raster and sharp detail after a drag, F8 on the regular held Duo and offhand Fold, "
                + PhoneAccessories.Design.CATALOG.size() + " catalog meshes, paintable folding melon popsocket, "
                + "matching accessory sets on closed, open and cased Fold, Flip and Duo, "
                + "phone and accessory paint, orbit, pan, zoom, fold, "
                + "mesh placement preview, alignment, blocked overlap and glass, vanilla melon block and slice quads, "
                + "filmed charm motion while walking, sprinting, jumping and landing, charm motion on folds and swings, "
                + "main-hand launcher, keyboard file import, "
                + (foxRendered ? "rendered Fox dialer and contacts with keyboard navigation and a captured cursor, " : "")
                + "one render per hand with a raised phone, while looking down, in the offhand and alongside a map, item switch and removal, "
                + "quick tumbling same-hand toss with a timed catch, raised toss and a missed catch, "
                + "fingertip spinner, held rotation past the timed limit, Flip screens in open and closed poses, prop spinner, catch and drop, "
                + "separate trick skill progress, "
                + "clock island, Tab preferences, PNG markup and sharing screen, camera controls, "
                + "both handheld poses, wall viewfinder, broad shutter targets, handheld and wall PNG/AVI, recorded video in the gallery, "
                + "wall shutter key and timed video, wall flashlight control, block removal, smooth flashlight falloff on the wall and floor, light in the rear and selfie camera frames, a glowing LED in F5, "
                + "nearby block illumination from a vanilla dropped Nothing until pickup, a chest containing all 16 phones, "
                + "textured anvil previews for all three vessels, and creative anvil handset delivery to the real inventory";
    }

    static void captureFrame() {
        if (capture == null && film == null) return;
        var client = Minecraft.getInstance();
        var frames = client.gameDirectory.toPath().resolve("verification-frames");
        if (capture != null) {
            Screenshot.grab(frames.toFile(), capture, client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
            if (expectedHand != null) {
                if (holdingHands != 1 || otherHands > 1) {
                    handRenderError = "%s drew the phone hand %d times and the other hand %d times"
                            .formatted(capture, holdingHands, otherHands);
                }
                expectedHand = null;
            }
            capture = null;
        }
        long now = System.nanoTime();
        if (film != null && now >= nextFilmFrame) {
            nextFilmFrame = now + filmSpacing;
            Screenshot.grab(frames.resolve(film).toFile(), "%03d.png".formatted(filmFrame++),
                    client.gameRenderer.mainRenderTarget(), 1, ignored -> {});
        }
    }

    static void captureHand(HumanoidArm arm) {
        if (expectedHand == null) return;
        if (arm == expectedHand) holdingHands++;
        else otherHands++;
    }

    private static void expectHand(Minecraft client, InteractionHand hand, String screenshot) {
        expectedHand = hand.asArm(client.player.getMainArm());
        holdingHands = 0;
        otherHands = 0;
        capture = screenshot;
    }

    private static void startFilm(Minecraft client, String name, int fps) throws java.io.IOException {
        Files.createDirectories(client.gameDirectory.toPath().resolve("verification-frames").resolve(name).resolve("screenshots"));
        film = name;
        filmSpacing = 1_000_000_000L / fps;
        filmFrame = 0;
        nextFilmFrame = 0;
    }

    boolean tick(Minecraft client) throws Exception {
        require(handRenderError == null, handRenderError);
        if (ticks == 0 && capture != null) return false;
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
                open(phone, "market");
                next(Step.MARKET_FILTERS);
            }
            case MARKET_FILTERS -> {
                var all = marketRows();
                clickControl("Игры");
                var games = marketRows();
                clickControl("Медиа");
                var media = marketRows();
                clickControl("Сервисы");
                var services = marketRows();
                var filtered = new java.util.HashSet<>(games);
                require(filtered.addAll(media) && filtered.addAll(services)
                                && filtered.size() == games.size() + media.size() + services.size()
                                && filtered.equals(Set.copyOf(all)), "three disjoint categories cover the entire available catalog");
                require(games.contains("solitaire") && media.contains("music") && services.contains("telegram"),
                        "representative apps appear under the right category");
                clickControl("Все");
                require(marketRows().equals(all), "All restores the complete catalog and its order");
                clickControl("Игры");
                var list = (PhoneScrollList) field("scrollPanel").get(phone);
                var install = phonePointer(list.getX() + list.getWidth() - 50, list.getY() + 66);
                require(phone.mouseClicked(install, false) && phone.mouseReleased(install)
                                && field("installing").get(phone).equals("solitaire"),
                        "the first filtered game can be installed from its row");
                next(Step.MARKET_INSTALLED);
            }
            case MARKET_INSTALLED -> {
                if (ticks < 42) return false;
                var theme = (PhoneTheme) field("theme").get(phone);
                require(theme.installed.contains("solitaire") && marketRows().contains("solitaire")
                                && !marketRows().contains("music"), "install completed in the chosen category");
                PhoneHomeLayout.move(theme.appSlots, "camera", 11);
                PhoneHomeLayout.move(theme.appSlots, "clock", 28);
                PhoneHomeLayout.move(theme.appSlots, "ideas", 30);
                theme.recentApps.clear();
                theme.save();
                open(phone, "home");
                require(launcherGrid(phone).columns() == 4 && !visibleHomeIcon(phone, "Часы"),
                        "the closed Duo shows its first four-column page");
                toggleLauncherFold();
                next(Step.FOLD_SPREAD);
            }
            case FOLD_SPREAD -> {
                if (ticks < 12 || (boolean) method("hingeMoving").invoke(phone)) return false;
                var grid = launcherGrid(phone);
                require(grid.columns() == 8 && visibleHomeIcon(phone, "Камера") && visibleHomeIcon(phone, "Часы"),
                        "the first and second pages are both interactive after unfolding, without paging");
                var theme = (PhoneTheme) field("theme").get(phone);
                require(grid.cellX(theme.appSlots.get("clock")) > grid.left() + grid.width() / 2
                                && theme.appSlots.get("clock") == 28 && theme.appSlots.get("ideas") == 30,
                        "the second page appears to the right and its original app slots are preserved");
                var suggestions = recentDock(phone);
                require(theme.recentApps.isEmpty() && suggestions.size() == 4 && Set.copyOf(suggestions).size() == 4
                                && suggestions.stream().noneMatch(id -> PhoneHomeLayout.dock(theme.appSlots.get(id))),
                        "an empty history fills all four recent positions with distinct unpinned apps");
                open(phone, "home");
                require(recentDock(phone).equals(suggestions), "random suggestions keep their order on a launcher rebuild");
                verifyLauncherProjection();
                capture = "turbomobile-fold-launcher.png";
                next(Step.FOLD_APP);
            }
            case FOLD_APP -> {
                if (ticks == 1) {
                    clickHomeIcon("clock");
                    require(app().equals("clock"), "clicking the right page opens Clock (opened " + app() + ")");
                    require("clock".equals(field("zoomIcon").get(phone)), "Clock opens from its tile on the right page");
                }
                if (ticks < 9) return false;
                open(phone, "home");
                require(recentDock(phone).getFirst().equals("clock"), "the last app takes the first recent position");
                method("launchApp", String.class).invoke(phone, "settings");
                next(Step.FOLD_RECENT_READY);
            }
            case FOLD_RECENT_READY -> {
                if (ticks < 9) return false;
                open(phone, "home");
                require(recentDock(phone).subList(0, 2).equals(List.of("settings", "clock"))
                                && PhoneTheme.load().recentApps.equals(List.of("settings", "clock")),
                        "opening another app saves a newest-first history without recording suggestions");
                capture = "turbomobile-recent-dock.png";
                next(Step.FOLD_RECENT_OPEN);
            }
            case FOLD_RECENT_OPEN -> {
                if (ticks == 1) {
                    int slot = PhoneLauncherGrid.recentSlot(1);
                    var at = launcherPointer(slot);
                    require(phone.mouseClicked(at, false), "touch the second recent tile");
                    method("startHomeDrag", long.class).invoke(phone, field("homeDownAt").getLong(phone) + 320);
                    require(field("draggedHome").get(phone).equals(""), "recent shortcuts remain in the dock on a long press");
                    require(phone.mouseReleased(at) && app().equals("clock") && field("zoomSlot").getInt(phone) == slot,
                            "the recent app opens from its tile rather than its grid position");
                }
                if (ticks < 16) return false;
                clickControl("Домой");
                require(field("appClosingAt").getLong(phone) > 0
                                && field("zoomSlot").getInt(phone) == PhoneLauncherGrid.recentSlot(0),
                        "closing animates to the recent app's new position");
                next(Step.FOLD_RECENT_CLOSE);
            }
            case FOLD_RECENT_CLOSE -> {
                if (ticks < 12) return false;
                require(app().equals("home") && recentDock(phone).subList(0, 2).equals(List.of("clock", "settings"))
                                && PhoneTheme.load().recentApps.equals(List.of("clock", "settings")),
                        "reopening the recent app moves it to the front without adding a duplicate");
                toggleLauncherFold();
                next(Step.FOLD_COLLAPSED);
            }
            case FOLD_COLLAPSED -> {
                if (ticks < 12 || (boolean) method("hingeMoving").invoke(phone)) return false;
                require(launcherGrid(phone).columns() == 4 && visibleHomeIcon(phone, "Часы")
                                && !visibleHomeIcon(phone, "Камера"), "collapse retains the page used in the open spread");
                field("homeGroup").setInt(phone, 0);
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
                            "Floppy Bird launches directly into a solo game");
                    require(method("appTitle",String.class).invoke(phone,"game_bird").equals("Floppy Bird"), "Floppy Bird display name");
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
                require(controlLabels().stream().noneMatch(label -> label.startsWith("Помощник") || label.equals("С другом")),
                        "Tamagotchi has manual care controls and no multiplayer mode");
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
                phone.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_S, 's', InputConstants.MOD_CONTROL | InputConstants.MOD_SHIFT));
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
                require(phone.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_SPACE, ' ', 0)), "space activates the handheld shutter");
                require(!phone.worldPhoto().recording(), "space stopped handheld recording");
                next(Step.CAMERA_FILE);
            }
            case CAMERA_FILE -> {
                if (!phone.worldPhoto().status().equals("Видео сохранено в галерею")) return false;
                assertVideo(videos, existingVideos);
                var name=newFile(videos,existingVideos,".avi").getFileName().toString();
                open(phone,"gallery");
                var gallery=phone.children().stream().filter(PhoneGallery.class::isInstance)
                        .map(PhoneGallery.class::cast).findFirst().orElseThrow();
                @SuppressWarnings("unchecked")
                var entries=(List<PhoneGallery.Entry>)declared(PhoneGallery.class,"entries").get(gallery);
                entries.stream().filter(entry->entry.video()&&entry.id().equals(name)).findFirst().orElseThrow().press().run();
                next(Step.GALLERY_VIDEO);
            }
            case GALLERY_VIDEO -> {
                var view=(PhoneVideoView)field("videoView").get(phone);
                if(declared(PhoneVideoView.class,"shown").getInt(view)<0)return false;
                require(app().equals("video"),"the recorded clip opens inside the gallery");
                press(phone,"Воспроизвести / пауза");
                phone.handDisplay(false);
                field("statusUntil").setLong(phone, 0);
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
                pressEditor(client.gui.screen(), "Готово");
                require(client.gui.screen() == phone && app().equals("home"),
                        "Done returns the editor's full-screen entry to the launcher");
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
                expectHand(client, InteractionHand.MAIN_HAND, "turbomobile-item-launcher.png");
                client.options.keyUse.setDown(false);
                next(Step.ITEM_FOLD);
            }
            case ITEM_FOLD -> {
                if (ticks == 1) pressHandKey(client, InputConstants.KEY_F8);
                var motion = PhoneAccessoryRender.visual(client.player, accessoryProfile + "_open");
                foldLift = Math.max(foldLift, Math.abs(motion.lift()));
                if (ticks == 4) {
                    require(PhoneHandMode.unfolded() && motion.hingeSpeed() > .5f, "the hinge moves while the held Duo unfolds");
                    requireSameAccessories(PhoneAccessoryStore.local(accessoryProfile), motion.placements(), "the held Duo");
                    capture = "turbomobile-item-fold.png";
                }
                if (ticks < 22) return false;
                require(foldLift > .045f && Math.abs(motion.hingeSpeed()) < .01f, "folding pulls the cords, then the hinge settles");
                var ids = PhoneHandMode.apps().stream().map(PhoneHandMode.App::id).toList();
                require(PhoneHandMode.columns() == 8 && ids.contains("camera") && ids.contains("clock")
                                && PhoneHandMode.apps().stream().filter(entry -> PhoneLauncherGrid.recent(entry.slot())).count() == 4,
                        "the raised Duo projects the same two launcher pages");
                look(client, client.player.getEyePosition().add(0, -2, 1));
                next(Step.ITEM_LOOK_DOWN);
            }
            case ITEM_LOOK_DOWN -> {
                if (ticks == 4) expectHand(client, InteractionHand.MAIN_HAND, "turbomobile-item-look-down.png");
                if (ticks < 6 || capture != null) return false;
                look(client, client.player.getEyePosition().add(0, 0, 1));
                focusHandApp(PhoneAccessoryEditor.APP);
                pressHandKey(client, InputConstants.KEY_RETURN);
                next(Step.ITEM_EDITOR);
            }
            case ITEM_EDITOR -> {
                if (ticks < 8) return false;
                require(client.gui.screen() instanceof PhoneAccessoryEditor, "Enter opens the editor from the held phone");
                var editor = (PhoneAccessoryEditor) client.gui.screen();
                requireCapturedMouse(client, "the held 3D editor");
                pressEditor(editor, "Модели");
                require(client.gui.screen() instanceof PhoneModelGallery, "the editor opens the model gallery");
                requireCapturedMouse(client, "the model gallery");
                pressHandKey(client, InputConstants.KEY_ESCAPE);
                require(client.gui.screen() == editor, "Escape returns to the editor from the model gallery");
                pressEditor(editor, "В руке");
                require(client.gui.screen() instanceof PhoneGripPreview, "the editor opens the grip preview");
                requireCapturedMouse(client, "the grip preview");
                pressHandKey(client, InputConstants.KEY_ESCAPE);
                require(client.gui.screen() == editor, "Escape returns to the editor from the grip preview");
                var aim = editor.children().stream().filter(child -> child instanceof AbstractWidget button
                        && button.getMessage().getString().equals("Модель телефона")).findFirst().orElseThrow();
                editor.setFocused(aim);
                var aimX = declared(aim.getClass(), "aimX");
                int before = aimX.getInt(aim);
                pressHandKey(client, InputConstants.KEY_RIGHT);
                require(aimX.getInt(aim) > before, "the held editor moves its placement aim with arrow keys");
                pressEditor(editor, "Готово");
                require(client.gui.screen() == null && PhoneHandMode.usingHeldPhone()
                                && (!client.isWindowActive() || client.mouseHandler.isMouseGrabbed()),
                        "Done returns to the held launcher and restores the gameplay cursor");
                require(PhoneHandMode.apps().contains(new PhoneHandMode.App(PhoneAccessoryEditor.APP, PhoneLauncherGrid.recentSlot(0))),
                        "the editor opens like other apps and appears first in recents");
                pressHandKey(client, InputConstants.KEY_F8);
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
                focusHandApp("camera");
                int firstPage = PhoneLauncherGrid.view(PhoneHandMode.group(), PhoneHandMode.columns());
                startFilm(client, "held-page-motion", 30);
                pressHandKey(client, InputConstants.KEY_RIGHT);
                require(PhoneLauncherGrid.view(PhoneHandMode.group(), PhoneHandMode.columns()) == firstPage + 1
                                && focusedHandApp().id().equals("clock") && PhoneHandMode.launcher().handPageAnimating(),
                        "Right advances to Clock with animation (focused " + focusedHandApp()
                                + ", group " + PhoneHandMode.group() + ", animation " + PhoneHandMode.launcher().handPageAnimating() + ")");
                next(Step.ITEM_PAGE_FORWARD);
            }
            case ITEM_PAGE_FORWARD -> {
                if (PhoneHandMode.launcher().handPageAnimating()) return false;
                require(focusedHandApp().id().equals("clock"), "the forward slide settles on the next page");
                pressHandKey(client, InputConstants.KEY_LEFT);
                require(focusedHandApp().id().equals("camera") && PhoneHandMode.launcher().handPageAnimating(),
                        "Left slides back to Camera on the previous page");
                next(Step.ITEM_PAGE_REVERSE);
            }
            case ITEM_PAGE_REVERSE -> {
                if (PhoneHandMode.launcher().handPageAnimating()) return false;
                require(focusedHandApp().id().equals("camera"), "the reverse slide settles on the previous page");
                film = null;
                pressHandKey(client, InputConstants.KEY_RIGHT);
                KeyMapping.click(client.options.keyUse.getDefaultKey());
                next(Step.ITEM_APP);
            }
            case ITEM_APP -> {
                if (ticks < 5) return false;
                if (ticks == 5) {
                    require(client.gui.screen() == null && client.mouseHandler.isMouseGrabbed(),
                            "a second right click leaves the cursor grabbed and does not launch an app");
                    PhoneHandMode.key(InputConstants.PRESS, GuiCompat.keyEvent(InputConstants.KEY_RETURN, 0, 0));
                    return false;
                }
                if (ticks < 15 || PhoneHandDisplay.frame() == null) return false;
                require(client.gui.screen() instanceof PhoneScreen && ((PhoneScreen) client.gui.screen()).handDisplay()
                                && field("app").get(client.gui.screen()).equals("clock"),
                        "Enter opens the selected app on the held display");
                var appScreen = (PhoneScreen) client.gui.screen();
                requireCapturedMouse(client, "Clock on the held display");
                var clock = PhoneClock.INSTANCE;
                var window = client.getWindow().handle();
                for (int button : new int[]{InputConstants.MOUSE_BUTTON_LEFT, InputConstants.MOUSE_BUTTON_RIGHT}) {
                    var input = new MouseButtonInfo(button, 0);
                    client.mouseHandler.onButton(window, input, InputConstants.PRESS);
                    client.mouseHandler.onButton(window, input, InputConstants.RELEASE);
                }
                require(client.gui.screen() == appScreen && !clock.timerRunning() && !clock.stopwatchRunning(),
                        "physical left and right clicks cannot operate the held app");
                for (int i = 0; i < 10; i++) {
                    if (appScreen.getFocused() instanceof AbstractWidget button && button.getMessage().getString().equals("Старт")) break;
                    pressHandKey(client, InputConstants.KEY_DOWN);
                }
                require(appScreen.getFocused() instanceof AbstractWidget button && button.getMessage().getString().equals("Старт"),
                        "arrow keys focus Start in Clock (focused: " + appScreen.getFocused() + ")");
                pressHandKey(client, InputConstants.KEY_RETURN);
                require(clock.timerRunning() || clock.stopwatchRunning(), "arrow keys and Enter start a clock control");
                requireCapturedMouse(client, "Clock after keyboard activation");
                capture = "turbomobile-item-app.png";
                next(Step.ITEM_FOX_MAIN);
            }
            case ITEM_FOX_MAIN -> {
                if (capture != null) return false;
                var open = (PhoneScreen) client.gui.screen();
                verifyHeldFileControls(client, open);
                var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
                if (FoxMobileApp.installed() && loader.isModLoaded("voicechat")) {
                    method("launchApp", String.class).invoke(open, FoxMobileApp.ID);
                    require(FoxMobileApp.owns(client.gui.screen()), "Fox opens from the held launcher");
                    requireCapturedMouse(client, "Fox Mobile opened from the held phone");
                    if ("1.7.9".equals(FoxMobileApp.version())) {
                        phoneBeforeFox = open;
                        capture = "turbomobile-fox-dialer.png";
                        next(Step.ITEM_FOX_CONTACTS);
                        return false;
                    }
                    client.gui.setScreen(open);
                }
                next(Step.ITEM_SWITCH);
            }
            case ITEM_FOX_CONTACTS -> {
                if (capture != null) return false;
                var fox = client.gui.screen();
                if (!foxRendered) {
                    require(fox.getClass().getSimpleName().equals("PhoneMainScreen"), "Fox opens its original dialer");
                    activateHandControl(client, fox, Component.translatable("phone.rp.tab_contacts").getString());
                    require(client.gui.screen().getClass().getSimpleName().equals("PhoneContactsScreen"),
                            "Fox opens its Contacts tab with the keyboard");
                    requireCapturedMouse(client, "Fox contacts");
                    capture = "turbomobile-fox-contacts.png";
                    foxRendered = true;
                    return false;
                }
                pressHandKey(client, InputConstants.KEY_ESCAPE);
                require(!FoxMobileApp.owns(client.gui.screen()), "Escape leaves the Fox interface");
                client.gui.setScreen(phoneBeforeFox);
                phoneBeforeFox = null;
                next(Step.ITEM_SWITCH);
            }
            case ITEM_SWITCH -> {
                var open = (PhoneScreen) client.gui.screen();
                method("launchGame", int.class).invoke(open, PhoneGame.Kind.MINES.ordinal());
                var mines = (PhoneGame) field("game").get(open);
                require(open.getFocused() == field("arcadeKeyboard").get(open),
                        "the held game opens with focus on its board");
                pressHandKey(client, InputConstants.KEY_RIGHT);
                pressHandKey(client, InputConstants.KEY_DOWN);
                require(field("gameCellX").getInt(open) == 1 && field("gameCellY").getInt(open) == 1,
                        "the arrow keys move the held Mines board selection");
                activateHandControl(client, open, "Открыть");
                open.setFocused((PhoneButton) field("arcadeKeyboard").get(open));
                pressHandKey(client, InputConstants.KEY_RETURN);
                require(mines.flags[1][1] && !mines.opened[1][1], "held Mines flags an arrow-selected cell in flag mode");
                pressHandKey(client, InputConstants.KEY_RETURN);
                activateHandControl(client, open, "Флаг");
                open.setFocused((PhoneButton) field("arcadeKeyboard").get(open));
                pressHandKey(client, InputConstants.KEY_RETURN);
                require(!mines.flags[1][1] && mines.opened[1][1], "held Mines reveals the cell with Enter");
                requireCapturedMouse(client, "Mines on the held display");

                method("launchGame", int.class).invoke(open, PhoneGame.Kind.BLOCK.ordinal());
                var blocks = (PhoneGame) field("game").get(open);
                activateHandControl(client, open, "Следующая фигура");
                require(blocks.selected == 1, "held Blocks switches the tray piece with the on-screen control");
                open.setFocused((PhoneButton) field("arcadeKeyboard").get(open));
                pressHandKey(client, InputConstants.KEY_RIGHT);
                pressHandKey(client, InputConstants.KEY_DOWN);
                pressHandKey(client, InputConstants.KEY_RETURN);
                require(blocks.score > 0 && blocks.tray[1] == null, "held Blocks places the piece with arrow keys and Enter");
                requireCapturedMouse(client, "Blocks on the held display");
                pressHandKey(client, InputConstants.KEY_ESCAPE);
                require(client.gui.screen() == null && PhoneHandMode.raised(),
                        "one Escape closes the app while leaving the phone raised (screen="
                                + client.gui.screen() + ", handset=" + PhoneHandMode.raised() + ")");
                require(!client.isWindowActive() || client.mouseHandler.isMouseGrabbed(),
                        "one Escape restores world mouse look when the game window has focus");
                focusHandApp("game_bird");
                movementOrigin = client.player.position();
                handKey(client, InputConstants.KEY_W, InputConstants.PRESS);
                pressHandKey(client, InputConstants.KEY_RETURN);
                require(client.options.keyUp.isDown(), "opening an app preserves an already-held movement key");
                next(Step.ITEM_WALK_GAME);
            }
            case ITEM_WALK_GAME -> {
                var open = (PhoneScreen) client.gui.screen();
                var bird = (PhoneGame) field("game").get(open);
                if (ticks == 1) handKey(client, InputConstants.KEY_SPACE, InputConstants.PRESS);
                if (ticks < 8) return false;
                require(client.player.position().distanceToSqr(movementOrigin) > .20 && !bird.birdStarted,
                        "movement and jump continue in Minecraft without starting Floppy Bird");
                handKey(client, InputConstants.KEY_W, InputConstants.RELEASE);
                handKey(client, InputConstants.KEY_SPACE, InputConstants.RELEASE);
                require(!client.options.keyUp.isDown() && !client.options.keyJump.isDown(), "held game forwards movement releases");
                requireCapturedMouse(client, "Floppy Bird on the held display");
                pressHandKey(client, InputConstants.KEY_RETURN);
                require(bird.birdStarted, "Enter controls the held bird");
                capture = "turbomobile-item-bird.png";
                next(Step.ITEM_WALK_CAMERA);
            }
            case ITEM_WALK_CAMERA -> {
                if (ticks == 1) {
                    pressHandKey(client, InputConstants.KEY_ESCAPE);
                    focusHandApp("camera");
                    pressHandKey(client, InputConstants.KEY_RETURN);
                }
                if (ticks == 3) {
                    require(PhoneWorldPhoto.active(), "Enter opens the held world camera");
                    requireCapturedMouse(client, "Camera on the held display");
                    movementOrigin = client.player.position();
                    client.options.keyUp.setKey(InputConstants.Type.KEYBOARD.getOrCreate(InputConstants.KEY_RIGHT));
                    KeyMapping.resetMapping();
                    handKey(client, InputConstants.KEY_RIGHT, InputConstants.PRESS);
                    float yaw = client.player.getYRot();
                    var mouse = client.mouseHandler;
                    var window = client.getWindow();
                    double x = mouse.getScaledXPos(window) * window.getScreenWidth() / window.getGuiScaledWidth();
                    double y = mouse.getScaledYPos(window) * window.getScreenHeight() / window.getGuiScaledHeight();
                    mouse.onMove(window.handle(), x, y, 22, -9);
                    mouse.onMove(window.handle(), x, y, 22, -9);
                    mouse.handleAccumulatedMovement();
                    require(client.player.getYRot() != yaw, "mouse turns the Minecraft camera inside the held app");
                }
                if (ticks < 10) return false;
                require(client.player.position().distanceToSqr(movementOrigin) > .20 && PhoneWorldPhoto.active(),
                        "a remapped movement key walks in Minecraft while the held camera stays open");
                handKey(client, InputConstants.KEY_RIGHT, InputConstants.RELEASE);
                client.options.keyUp.setKey(client.options.keyUp.getDefaultKey());
                KeyMapping.resetMapping();
                pressHandKey(client, InputConstants.KEY_ESCAPE);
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
                expectHand(client, InteractionHand.OFF_HAND, "turbomobile-item-offhand.png");
                next(Step.ITEM_RELEASE);
            }
            case ITEM_RELEASE -> {
                if (capture != null) return false;
                if (ticks == 1 || !client.player.getOffhandItem().isEmpty()) {
                    client.player.getInventory().setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
                    return false;
                }
                if (PhoneHandMode.raised()) return false;
                var map = new ItemStack(Items.FILLED_MAP);
                map.set(DataComponents.MAP_ID, new MapId(0));
                equipInspectionStack(client, map);
                toggleHandset();
                next(Step.ITEM_MAP);
            }
            case ITEM_MAP -> {
                if (ticks < 10 || PhoneHandDisplay.frame() == null) return false;
                require(PhoneCallView.inHand() && !PhoneHandMode.usingHeldPhone()
                                && PhoneHandMode.displayHand() == InteractionHand.OFF_HAND,
                        "F6 raises a virtual phone alongside the map");
                expectHand(client, InteractionHand.OFF_HAND, "turbomobile-item-map.png");
                next(Step.WALL_SETUP);
            }
            case WALL_SETUP -> {
                PhoneHandMode.lower();
                equipInspectionStack(client, ItemStack.EMPTY);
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
                if (!wallCapture().status().equals("Фото сохранено")) return false;
                var photo = newFile(pictures, existingPhotos, ".png");
                require(photo != null, "wall camera wrote a new photo");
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
                if (!wallCapture().status().equals("Видео сохранено в галерею")) return false;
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
                clickTrick(client, PhoneTricks.Trick.TOSS);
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
                            GuiCompat.keyEvent(InputConstants.KEY_F9, InputConstants.KEY_F9, 0));
                }
                if (elapsed == target - 1) clickTrick(client, PhoneTricks.Trick.TOSS);
                if (elapsed == contact + 2) {
                    require(motion.rise() == motion.handRise() && motion.rise() < 0, "wrist follows through on contact");
                    capture = "turbomobile-trick-catch.png";
                }
            }
            case RAISED_TOSS_READY -> {
                if (!PhoneHandMode.raised()) return false;
                startFilm(client, "raised-toss-motion", 24);
                clickTrick(client, PhoneTricks.Trick.TOSS);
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
                clickTrick(client, PhoneTricks.Trick.SPIN);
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
                holdSpin(client, true);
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
                holdSpin(client, false);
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
                pressHandKey(client, InputConstants.KEY_F8);
                next(Step.FLIP_CLOSED);
            }
            case FLIP_CLOSED -> {
                if (ticks < 12 || PhoneHandDisplay.frame() == null) return false;
                require(!PhoneHandMode.unfolded(), "F8 closes the Flip to its cover display");
                capture = "turbomobile-flip-closed.png";
                pressHandKey(client, InputConstants.KEY_F8);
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
                holdSpin(client, true);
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
                holdSpin(client, false);
                next(Step.PROP_RELEASE);
            }
            case PROP_RELEASE -> {
                if (ticks < 16) return false;
                require(PhoneTricks.emitterMotion(client, InteractionHand.MAIN_HAND, 1) == null
                        && ItemStack.matches(client.player.getMainHandItem(), inspectedProp), "the prop returns to its regular pose");
                tossBefore = PhoneTricks.skill(client, PhoneTricks.Trick.TOSS);
                clickTrick(client, PhoneTricks.Trick.TOSS);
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
                    clickTrick(client, PhoneTricks.Trick.TOSS);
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
                if (elapsed == target - 1) clickTrick(client, PhoneTricks.Trick.TOSS);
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
                next(Step.MODEL_CATALOG);
            }
            case MODEL_CATALOG -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    galleryHeld = client.player.getMainHandItem().copy();
                    pressEditor(client.gui.screen(), "Модели");
                    require(client.gui.screen() instanceof PhoneModelGallery, "the editor opens the model catalog");
                    long cards = client.gui.screen().children().stream().filter(Button.class::isInstance).count();
                    require(cards == 16, "all 16 model cards are available on one screen");
                }
                if (ticks < 6) return false;
                capture = "turbomobile-model-gallery.png";
                next(Step.GRIP_FRONT);
            }
            case GRIP_FRONT -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    pressEditor(client.gui.screen(), "Nothing Phone (2)");
                    require(client.gui.screen() instanceof PhoneAccessoryEditor editor
                                    && editor.handset().model().equals(PhoneHandset.NOTHING)
                                    && ItemStack.matches(galleryHeld, client.player.getMainHandItem()),
                            "choosing a model changes the editor without replacing the held item");
                    verifyViewportMotion(client, (PhoneAccessoryEditor) client.gui.screen());
                    client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    pressEditor(client.gui.screen(), "В руке");
                    require(client.gui.screen() instanceof PhoneGripPreview grip
                                    && grip.handset().model().equals(PhoneHandset.NOTHING)
                                    && client.options.getCameraType() == CameraType.FIRST_PERSON,
                            "the grip preview presents the selected model in first person");
                }
                if (ticks < 7) return false;
                capture = "turbomobile-grip-preview.png";
                next(Step.GRIP_REAR);
            }
            case GRIP_REAR -> {
                if (capture != null) return false;
                if (ticks == 1) pressEditor(client.gui.screen(), "Крышка");
                if (ticks < 11 || ((PhoneGripPreview) client.gui.screen()).angle() < 179.99f) return false;
                capture = "turbomobile-grip-rear.png";
                next(Step.LOWERED_FOLD_OPEN);
            }
            case LOWERED_FOLD_OPEN -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    pressEditor(client.gui.screen(), "Назад");
                    require(client.gui.screen() instanceof PhoneAccessoryEditor
                                    && client.options.getCameraType() == CameraType.THIRD_PERSON_BACK
                                    && ItemStack.matches(galleryHeld, client.player.getMainHandItem()),
                            "leaving grip preview restores the camera and current item");
                    client.options.setCameraType(CameraType.FIRST_PERSON);
                    client.gui.setScreen(null);
                    var duo = new PhoneHandset("handset_008", 0x346cc6, null).stack("handset_008");
                    duo.set(DataComponents.CUSTOM_NAME, Component.literal("handset_008"));
                    equipInspectionStack(client, duo);
                } else if (ticks == 4) {
                    require(!PhoneCallView.inHand() && !PhoneHandMode.unfolded("handset_008"), "the regular held Duo starts closed");
                    pressHandKey(client, InputConstants.KEY_F8);
                }
                if (ticks < 12) return false;
                require(!PhoneCallView.inHand() && PhoneHandMode.unfolded("handset_008")
                                && !PhoneHandMode.unfolded("handset_010"), "F8 opens only the held Duo");
                capture = "turbomobile-duo-lowered-open.png";
                next(Step.LOWERED_FOLD_CLOSED);
            }
            case LOWERED_FOLD_CLOSED -> {
                if (capture != null) return false;
                if (ticks == 1) pressHandKey(client, InputConstants.KEY_F8);
                if (ticks < 8) return false;
                require(!PhoneHandMode.unfolded("handset_008"), "F8 folds the regular held Duo again");
                capture = "turbomobile-duo-lowered-closed.png";
                next(Step.OFFHAND_FOLD);
            }
            case OFFHAND_FOLD -> {
                if (ticks == 1) {
                    equipInspectionStack(client, ItemStack.EMPTY);
                    var fold = new PhoneHandset("handset_010", null, null).stack("handset_010");
                    fold.set(DataComponents.CUSTOM_NAME, Component.literal("handset_010"));
                    client.player.getInventory().setItem(Inventory.SLOT_OFFHAND, fold.copy());
                    client.gameMode.handleCreativeModeItemAdd(fold, 45);
                } else if (ticks == 4) {
                    pressHandKey(client, InputConstants.KEY_F8);
                } else if (ticks == 9) {
                    require(PhoneHandMode.unfolded("handset_010") && !PhoneCallView.inHand(), "F8 unfolds the offhand Galaxy Fold");
                    pressHandKey(client, InputConstants.KEY_F8);
                }
                if (ticks < 14) return false;
                require(!PhoneHandMode.unfolded("handset_010"), "F8 folds the offhand Galaxy Fold again");
                client.player.getInventory().setItem(Inventory.SLOT_OFFHAND, ItemStack.EMPTY);
                client.gameMode.handleCreativeModeItemAdd(ItemStack.EMPTY, 45);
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
                shownHandset++;
                if (profile.equals("016")) next(Step.NOTHING_GLASS_TURN);
                else if (shownHandset == HANDSET_GALLERY.size()) next(Step.MELON_EDGE);
                else ticks = 0;
            }
            case NOTHING_GLASS_TURN -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    var editor = (PhoneAccessoryEditor) client.gui.screen();
                    var viewport = (PhoneAccessoryPreview) declared(PhoneAccessoryEditor.class, "viewport").get(editor);
                    dragViewport(editor, viewport.screenPoint(new Vector3f()), InputConstants.MOUSE_BUTTON_RIGHT, 16, -8);
                }
                if (ticks < 7) return false;
                capture = "turbomobile-nothing-glass-turned.png";
                next(Step.HANDSET_GALLERY);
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
                var recents = PhoneHandMode.apps().stream().filter(entry -> PhoneLauncherGrid.recent(entry.slot())).toList();
                require(recents.size() == 4 && recents.stream().map(PhoneHandMode.App::id).distinct().count() == 4,
                        "four distinct recent shortcuts appear on the held Melon");
                var target = recents.stream().filter(entry -> Set.of("clock", "settings", "ideas", "market").contains(entry.id()))
                        .findFirst().orElseThrow();
                selectHandTile(PhoneHandMode.apps().stream().filter(entry -> entry.slot() == 16).findFirst().orElseThrow());
                for (int attempts = 0; attempts < 24 && !PhoneHandMode.apps().get(PhoneHandMode.focus()).equals(target); attempts++) {
                    PhoneHandMode.key(InputConstants.PRESS, GuiCompat.keyEvent(InputConstants.KEY_RIGHT, 0, 0));
                }
                require(PhoneHandMode.apps().get(PhoneHandMode.focus()).equals(target),
                        "the arrow keys reach a recent tile");
                capture = "turbomobile-melon-held.png";
                next(Step.MELON_RECENT);
            }
            case MELON_RECENT -> {
                var target = PhoneHandMode.apps().get(PhoneHandMode.focus());
                if (ticks == 1) {
                    PhoneHandMode.key(InputConstants.PRESS, GuiCompat.keyEvent(InputConstants.KEY_RETURN, 0, 0));
                    return false;
                }
                if (ticks < 10) return false;
                require(client.gui.screen() instanceof PhoneScreen held && held.handDisplay()
                                && target.id().equals(field("app").get(held))
                                && field("zoomSlot").getInt(held) == target.slot(),
                        "Enter launches the chosen tile at its position on the held screen");
                var held = (PhoneScreen) client.gui.screen();
                String recent = (String) field("app").get(held);
                held.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_ESCAPE, 0, 0));
                require(client.gui.screen() == null && PhoneHandMode.usingHeldPhone()
                                && PhoneHandMode.apps().get(PhoneHandMode.focus()).equals(
                                        new PhoneHandMode.App(recent, PhoneLauncherGrid.recentSlot(0))),
                        "returning to the held launcher restores focus to the reordered tile");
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
                    var grid = launcherGrid(menu);
                    var theme = (PhoneTheme) field("theme").get(menu);
                    long occupied = theme.appSlots.values().stream()
                            .filter(slot -> grid.visible(slot, 0) && PhoneLauncherGrid.row(slot) == 2)
                            .map(slot -> PhoneLauncherGrid.column(slot, grid.columns())).distinct().count();
                    require(grid.columns() == 6 && occupied == 6 && PhoneHandMode.columns() == 6,
                            "six active shortcut columns fit the square screen and the held model");
                    require(recentDock(menu).equals(PhoneHandMode.apps().stream()
                                    .filter(entry -> PhoneLauncherGrid.recent(entry.slot())).map(PhoneHandMode.App::id).toList()),
                            "held and full-screen Melon launchers share the same dock order");
                }
                if (ticks < 12) return false;
                capture = "turbomobile-melon-menu.png";
                next(Step.MELON_MARKET);
            }
            case MELON_MARKET -> {
                if (ticks == 1) open((PhoneScreen) client.gui.screen(), "market");
                if (ticks < 3) return false;
                capture = "turbomobile-market-categories.png";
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
                next(Step.FLASHLIGHT_CLOSE_OFF);
            }
            case FLASHLIGHT_CLOSE_OFF, FLASHLIGHT_CLOSE_ON -> {
                boolean enabled = step == Step.FLASHLIGHT_CLOSE_ON;
                if (PhoneWallMount.lightOn() != enabled) PhoneWallMount.toggleLight();
                look(client, Vec3.atBottomCenterOf(track.above()).add(.27, 0, .38));
                if (ticks < 12) return false;
                capture = "turbomobile-flashlight-close-" + (enabled ? "on" : "off") + ".png";
                next(enabled ? Step.FLASHLIGHT_CAMERA_OFF : Step.FLASHLIGHT_CLOSE_ON);
            }
            case FLASHLIGHT_CAMERA_OFF, FLASHLIGHT_CAMERA_ON, FLASHLIGHT_SELFIE_OFF, FLASHLIGHT_SELFIE_ON -> {
                boolean selfie = step == Step.FLASHLIGHT_SELFIE_OFF || step == Step.FLASHLIGHT_SELFIE_ON;
                boolean enabled = step == Step.FLASHLIGHT_CAMERA_ON || step == Step.FLASHLIGHT_SELFIE_ON;
                if (PhoneWallMount.lightOn() != enabled) PhoneWallMount.toggleLight();
                look(client, Vec3.atCenterOf(lampWall));
                if (ticks == 1 && step == Step.FLASHLIGHT_CAMERA_OFF) {
                    PhoneClient.open();
                    var camera = (PhoneScreen) client.gui.screen();
                    field("locked").setBoolean(camera, false);
                    method("launchApp", String.class).invoke(camera, "camera");
                }
                if (ticks == 1 && step == Step.FLASHLIGHT_SELFIE_OFF) ((PhoneScreen) client.gui.screen()).worldPhoto().flip();
                var frame = PhoneWorldPhoto.handsetFrame();
                if (ticks < 16 || frame == null) return false;
                Screenshot.grab(client.gameDirectory.toPath().resolve("verification-frames").toFile(),
                        "turbomobile-flashlight-" + (selfie ? "selfie-" : "camera-") + (enabled ? "on" : "off") + ".png",
                        frame, 1, ignored -> {});
                next(switch (step) {
                    case FLASHLIGHT_CAMERA_OFF -> Step.FLASHLIGHT_CAMERA_ON;
                    case FLASHLIGHT_CAMERA_ON -> Step.FLASHLIGHT_SELFIE_OFF;
                    case FLASHLIGHT_SELFIE_OFF -> Step.FLASHLIGHT_SELFIE_ON;
                    default -> Step.FLASHLIGHT_COMPARE;
                });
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
                require(middle > 24 && middle < 70 && shoulder > middle * .65 && middle > shoulder,
                        "the soft beam lights the center and spreads across the eleven-block wall (" + middle + ", " + shoulder + ")");
                assertEvenBeam(off, on, leftOfCenter, .44, .012 * horizontalUnit, 0, 37, 24, 70, "wall");
                var floorOff = ImageIO.read(screenshots.resolve("turbomobile-flashlight-floor-off.png").toFile());
                var floorOn = ImageIO.read(screenshots.resolve("turbomobile-flashlight-floor-on.png").toFile());
                assertEvenBeam(floorOff, floorOn, .5 - .04 * horizontalUnit, .53, 0, .012, 28, 20, 90, "floor");
                var closeOff = ImageIO.read(screenshots.resolve("turbomobile-flashlight-close-off.png").toFile());
                var closeOn = ImageIO.read(screenshots.resolve("turbomobile-flashlight-close-on.png").toFile());
                assertEvenBeam(closeOff, closeOn, .5 - .25 * horizontalUnit, .46, .012 * horizontalUnit,
                        0, 43, 35, 115, "flat floor under the phone");
                var cameraOff = ImageIO.read(screenshots.resolve("turbomobile-flashlight-camera-off.png").toFile());
                var cameraOn = ImageIO.read(screenshots.resolve("turbomobile-flashlight-camera-on.png").toFile());
                double cameraGain = lightGain(cameraOff, cameraOn, .5, .47);
                require(cameraGain > 15, "the phone camera frame includes the beam (" + cameraGain + ")");
                var selfieOff = ImageIO.read(screenshots.resolve("turbomobile-flashlight-selfie-off.png").toFile());
                var selfieOn = ImageIO.read(screenshots.resolve("turbomobile-flashlight-selfie-on.png").toFile());
                double faceGain = lightGain(selfieOff, selfieOn, .5, .43);
                require(faceGain > 8, "the selfie light reaches the player's face (" + faceGain + ")");
                client.gui.setScreen(null);
                client.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                look(client, Vec3.atCenterOf(lampWall));
                next(Step.FLASHLIGHT_F5);
            }
            case FLASHLIGHT_F5 -> {
                if (ticks < 12 || capture != null) return false;
                if (ticks == 12) {
                    require(PhoneWallMount.torchHand(client.player) == InteractionHand.MAIN_HAND, "F5 torch follows the actual main hand");
                    capture = "turbomobile-flashlight-f5-front.png";
                    return false;
                }
                if (ticks == 15) client.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                if (ticks == 22) {
                    capture = "turbomobile-flashlight-f5-beam.png";
                    return false;
                }
                if (ticks < 26) return false;
                var front = ImageIO.read(client.gameDirectory.toPath().resolve(
                        "verification-frames/screenshots/turbomobile-flashlight-f5-front.png").toFile());
                int bright = 0;
                for (int y = front.getHeight() * 48 / 100; y < front.getHeight() * 62 / 100; y++) {
                    for (int x = front.getWidth() * 40 / 100; x < front.getWidth() * 48 / 100; x++) {
                        if ((front.getRGB(x, y) >> 8 & 255) > 145) bright++;
                    }
                }
                require(bright >= 2, "the flashlight LED is visible from in front of the player (" + bright + " bright pixels)");
                PhoneWallMount.toggleLight();
                client.options.setCameraType(CameraType.FIRST_PERSON);
                require(PhoneAccessoryStore.save(accessoryProfile, previousAccessories), "restore fixture accessory profile");
                var saved = client.gameDirectory.toPath().resolve("config/vaporworks-client")
                        .resolve("phone-tricks-" + client.getUser().getProfileId() + ".json");
                var skills = com.google.gson.JsonParser.parseString(Files.readString(saved)).getAsJsonObject();
                require(skills.getAsJsonObject("TOSS").get("xp").getAsInt() == tossBefore.completed(true).completed(false).xp()
                        && skills.getAsJsonObject("SPIN").get("xp").getAsInt() == spinBefore.completed(false).xp(),
                        "independent trick skills persisted to disk");
                next(Step.NOTHING_DAY);
            }
            case NOTHING_DAY -> {
                var location = nothingDisplayPosition();
                if (ticks == 1) {
                    equipInspectionStack(client, ItemStack.EMPTY);
                    if (!client.gui.hud.isHidden()) client.gui.hud.toggle();
                    var server = client.getSingleplayerServer();
                    server.execute(() -> {
                        var commands = server.getCommands();
                        var sender = server.createCommandSourceStack().withSuppressedOutput();
                        commands.performPrefixedCommand(sender, "time set noon");
                        String command = "summon minecraft:item_display %s %s %s ".formatted(location.x, location.y, location.z)
                                + "{item:{id:\"minecraft:iron_ingot\",count:1,components:{\"minecraft:item_model\":\"vaporworks:handset_016\"}},"
                                + "transformation:{scale:[2.45f,2.45f,2.45f],translation:[0f,0f,0f],"
                                + "left_rotation:[0f,.9914f,0f,.1305f],right_rotation:[0f,0f,0f,1f]}}";
                        commands.performPrefixedCommand(sender, command);
                    });
                    chestPhones = preparePhoneChest(client);
                }
                look(client, location);
                if (ticks < 22) return false;
                capture = "turbomobile-nothing-day.png";
                next(Step.NOTHING_NIGHT);
            }
            case NOTHING_NIGHT -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    var server = client.getSingleplayerServer();
                    server.execute(() -> server.getCommands().performPrefixedCommand(
                            server.createCommandSourceStack().withSuppressedOutput(), "time set midnight"));
                }
                look(client, nothingDisplayPosition());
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
                require(chestPhones.getNow(0) == 16, "the vanilla setblock command creates all 16 recognized handset stacks");
                next(Step.GLYPH_DARK);
            }
            case GLYPH_DARK -> {
                look(client, glyphFloor());
                if (ticks < 10) return false;
                require(!PhoneWallMount.lightOn(), "ordinary flashlight is off during the Glyph test");
                capture = "turbomobile-glyph-floor-dark.png";
                next(Step.GLYPH_DROP);
            }
            case GLYPH_DROP -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    var stack = new ItemStack(Items.IRON_INGOT);
                    stack.set(DataComponents.CUSTOM_NAME, Component.literal("Nothing Phone (2)"));
                    equipInspectionStack(client, stack);
                }
                if (ticks == 6) KeyMapping.click(client.options.keyDrop.getDefaultKey());
                if (ticks < 32) return false;
                var bounds = new AABB(client.player.position(), client.player.position()).inflate(6);
                var drops = client.level.getEntitiesOfClass(ItemEntity.class, bounds,
                        item -> item.getItem().getHoverName().getString().equals("Nothing Phone (2)")
                                && item.getY() < track.getY() + 1.15);
                if (drops.isEmpty()) return false;
                require(client.player.getMainHandItem().isEmpty(), "vanilla drop removed the selected Nothing stack");
                droppedNothing = drops.getFirst().getUUID();
                capture = "turbomobile-glyph-floor-drop.png";
                next(Step.GLYPH_PICKUP);
            }
            case GLYPH_PICKUP -> {
                if (capture != null) return false;
                if (ticks == 1) {
                    var server = client.getSingleplayerServer();
                    var picker = client.player.getUUID();
                    server.execute(() -> {
                        if (server.overworld().getEntityInAnyDimension(droppedNothing) instanceof ItemEntity item) {
                            var player = server.getPlayerList().getPlayer(picker);
                            item.setNoPickUpDelay();
                            item.playerTouch(player);
                            // Keep the camera and both held models identical for the comparison.
                            var inventory = player.getInventory();
                            if (inventory.getSelectedItem().getHoverName().getString().equals("Nothing Phone (2)")) {
                                inventory.setItem(inventory.getSelectedSlot(), ItemStack.EMPTY);
                            }
                        }
                    });
                }
                if (ticks < 12 || client.level.getEntitiesOfClass(ItemEntity.class,
                        new AABB(client.player.position(), client.player.position()).inflate(8),
                        item -> item.getUUID().equals(droppedNothing)).size() != 0) return false;
                capture = "turbomobile-glyph-floor-picked-up.png";
                next(Step.GLYPH_COMPARE);
            }
            case GLYPH_COMPARE -> {
                if (ticks < 8 || capture != null) return false;
                var shots = client.gameDirectory.toPath().resolve("verification-frames/screenshots");
                var dark = ImageIO.read(shots.resolve("turbomobile-glyph-floor-dark.png").toFile());
                var drop = ImageIO.read(shots.resolve("turbomobile-glyph-floor-drop.png").toFile());
                var picked = ImageIO.read(shots.resolve("turbomobile-glyph-floor-picked-up.png").toFile());
                int lit = 0, faded = 0;
                for (int y = dark.getHeight() / 2; y < dark.getHeight() * 9 / 10; y += 3) {
                    for (int x = dark.getWidth() * 3 / 8; x < dark.getWidth() * 5 / 8; x += 3) {
                        int before = dark.getRGB(x, y) & 255;
                        if ((drop.getRGB(x, y) & 255) - before < 18) continue;
                        lit++;
                        if (Math.abs((picked.getRGB(x, y) & 255) - before) < 6) faded++;
                    }
                }
                require(lit > 250 && faded > lit * .90,
                        "the dropped Nothing illuminates the floor only until pickup (" + lit + " lit, " + faded + " faded samples)");
                next(Step.ANVIL_PREVIEWS);
            }
            case ANVIL_PREVIEWS -> {
                if (ticks == 1) {
                    verifyVesselPreviews(client);
                    capture = "turbomobile-anvil-previews.png";
                }
                if (ticks < 4 || capture != null) return false;
                client.gui.setScreen(null);
                var server=client.getSingleplayerServer();
                var playerId=client.player.getUUID();
                server.execute(()->{
                    var player=server.getPlayerList().getPlayer(playerId);
                    var level=player.level();
                    var pos=player.blockPosition().east();
                    level.setBlockAndUpdate(pos,Blocks.ANVIL.defaultBlockState());
                    player.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inventory,ignored)->
                            new AnvilMenu(id,inventory,net.minecraft.world.inventory.ContainerLevelAccess.create(level,pos)),
                            Component.literal("Наковальня")));
                });
                next(Step.ANVIL_CREATIVE);
            }
            case ANVIL_CREATIVE -> {
                if(!(client.gui.screen() instanceof AnvilScreen anvil))return false;
                require(client.player.getAbilities().instabuild && !anvil.getMenu().getSlot(0).hasItem(),
                        "opened a real empty creative anvil");
                var inventory=client.player.getInventory();
                creativeSlot=inventory.getFreeSlot();
                require(creativeSlot>=0,"anvil test has an empty inventory slot");
                anvilSearch(anvil).setValue("handset_015");
                pressEditor(anvil,"Взять телефон");
                require(isMelonPhone(inventory.getItem(creativeSlot)) && !anvil.getMenu().getSlot(0).hasItem(),
                        "creative catalog adds the selected phone without an ingredient");
                capture="turbomobile-anvil-creative.png";
                next(Step.ANVIL_RECEIVED);
            }
            case ANVIL_RECEIVED -> {
                if(ticks<6||capture!=null)return false;
                if(creativePhone==null){
                    var server=client.getSingleplayerServer();
                    var playerId=client.player.getUUID();
                    creativePhone=server.submit(()->isMelonPhone(server.getPlayerList().getPlayer(playerId)
                            .getInventory().getItem(creativeSlot)));
                }
                if(!creativePhone.isDone())return false;
                require(creativePhone.join(),"the server received the creative handset in the same slot");
                client.gui.screen().onClose();
                return true;
            }
        }
        return false;
    }

    private static void verifyVesselPreviews(Minecraft client) {
        var inventory = client.player.getInventory();
        var anvil = new AnvilScreen(new AnvilMenu(1, inventory), inventory, Component.literal("Наковальня"));
        client.gui.setScreen(anvil);
        anvilSearch(anvil).setValue("vessel_");
        var previews = anvil.children().stream().filter(RenameModelButton.class::isInstance)
                .map(RenameModelButton.class::cast).filter(button -> button.visible).toList();
        for (int i = 1; i <= 3; i++) {
            String id = "vessel_%03d".formatted(i);
            var preview = previews.stream().map(button -> button.preview).filter(stack -> {
                var device = ClientMod.device(stack);
                return device != null && device.model().id().equals(id);
            }).findFirst().orElseThrow();
            var resolved = new net.minecraft.client.renderer.item.ItemStackRenderState();
            client.getItemModelResolver().updateForTopItem(resolved, preview, ItemDisplayContext.GUI, client.level, null, 0);
            var layer = ((PhoneAccessoryItemStateAccess) (Object) resolved).vaporworks$firstLayer();
            var quads = ((PhoneAccessoryLayerAccess) (Object) layer).vaporworks$quads().all();
            require(quads.size() > 30 && quads.stream().allMatch(quad ->
                            quad.materialInfo().sprite().contents().name().getNamespace().equals("vaporworks")),
                    "the anvil preview resolves real geometry and textures for " + id);
        }
    }

    private static EditBox anvilSearch(AnvilScreen anvil){
        return anvil.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .filter(box->box.getMessage().getString().equals("Поиск предмета")).findFirst().orElseThrow();
    }

    private static boolean isMelonPhone(ItemStack stack){
        var device=ClientMod.device(stack);
        return device!=null&&device.model().id().equals("handset_015");
    }

    private Vec3 nothingDisplayPosition() {
        return new Vec3(track.getX() + .5, track.getY() + 2.55, track.getZ() - 2.9);
    }

    private Vec3 glyphFloor() {
        return Vec3.atBottomCenterOf(track.offset(0, 1, 2));
    }

    private CompletableFuture<Integer> preparePhoneChest(Minecraft client) {
        var server = client.getSingleplayerServer();
        var pos = track.offset(5, 1, 7);
        String stacks = IntStream.range(0, 16).mapToObj(index ->
                "{Slot:%db,id:\"minecraft:iron_ingot\",count:1,components:{\"minecraft:custom_name\":{text:\"handset_%03d\"}}}"
                        .formatted(index, index + 1)).collect(Collectors.joining(","));
        return server.submit(() -> {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
                    "setblock %d %d %d minecraft:chest{Items:[%s]} keep".formatted(pos.getX(), pos.getY(), pos.getZ(), stacks));
            if (!(server.overworld().getBlockEntity(pos) instanceof ChestBlockEntity chest)) return 0;
            return (int) IntStream.range(0, 16).filter(index -> {
                var stack = chest.getItem(index);
                var model = flashturbo.turbomobile.clientonly.ClientMod.device(stack);
                return stack.getCount() == 1 && model != null && model.model().id().equals("handset_%03d".formatted(index + 1));
            }).count();
        });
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
                                       double x, double y, double dx, double dy, int samples,
                                       double minPeak, double maxPeak, String surface) {
        double peak = 0, sharpest = 0, previous = 0, before = 0;
        for (int i = 0; i < samples; i++) {
            double gain = lightGain(off, on, x + dx * i, y + dy * i);
            peak = Math.max(peak, gain);
            if (i >= 2) sharpest = Math.max(sharpest, Math.abs(previous - (before + gain) / 2));
            before = previous;
            previous = gain;
        }
        require(peak > minPeak && peak < maxPeak && sharpest < 5, "smooth flashlight profile on " + surface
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
        // Vanilla can merge drops from consecutive attempts before the client receives them.
        if (client.level.getEntitiesOfClass(ItemEntity.class, area,
                item -> ItemStack.isSameItemSameComponents(item.getItem(), dropped)).isEmpty()) return false;
        var server = client.getSingleplayerServer();
        var dimension = client.level.dimension();
        server.execute(() -> server.getLevel(dimension).getEntitiesOfClass(ItemEntity.class, area,
                item -> ItemStack.isSameItemSameComponents(item.getItem(), dropped)).forEach(ItemEntity::discard));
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
        var at = launcherPointer(theme.appSlots.get(id));
        require(phone.mouseClicked(at, false) && phone.mouseReleased(at), "touch launcher icon " + id);
    }

    private MouseButtonEvent launcherPointer(int slot) throws Exception {
        var grid = launcherGrid(phone);
        return phonePointer(grid.tileX(slot) + grid.tileSize(slot) / 2.0, grid.cellY(slot) + 14);
    }

    @SuppressWarnings("unchecked")
    private static List<String> recentDock(PhoneScreen screen) throws Exception {
        return (List<String>) field("recentDock").get(screen);
    }

    private static PhoneLauncherGrid launcherGrid(PhoneScreen screen) throws Exception {
        return (PhoneLauncherGrid) method("launcherGrid").invoke(screen);
    }

    private static boolean visibleHomeIcon(PhoneScreen screen, String label) {
        return screen.children().stream().filter(PhoneButton.class::isInstance).map(PhoneButton.class::cast)
                .anyMatch(button -> button.getMessage().getString().equals(label));
    }

    private void toggleLauncherFold() throws Exception {
        int x = (int) method("hingeButtonX").invoke(phone) + 15;
        int y = (int) method("hingeButtonY").invoke(phone) + 15;
        var pointer = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        require(phone.mouseClicked(pointer, false) && phone.mouseReleased(pointer), "touch the fold control");
    }

    private List<String> marketRows() throws Exception {
        return scrollRows().stream().map(PhoneScrollList.Row::icon).toList();
    }

    @SuppressWarnings("unchecked")
    private List<PhoneScrollList.Row> scrollRows() throws Exception {
        var rows = PhoneScrollList.class.getDeclaredField("rows");
        rows.setAccessible(true);
        return (List<PhoneScrollList.Row>) rows.get(field("scrollPanel").get(phone));
    }

    private static void verifyLauncherProjection() {
        var grids = List.of(
                new PhoneLauncherGrid("handset_008", 20, 30, PhoneFold.DUO.closedWidth, 440, 4),
                new PhoneLauncherGrid("handset_010", 20, 30, PhoneFold.FOLD.openWidth, 440,
                        PhoneLauncherGrid.columns("handset_010", true)),
                new PhoneLauncherGrid(PhoneHandset.MELON, 20, 30, 406, 440, 6));
        for (var grid : grids) {
            for (int slot = 0; slot < 240; slot++) {
                if (slot >= 20 && slot % 20 >= 16) continue;
                int group = PhoneLauncherGrid.group(slot), view = grid.view(group);
                require(grid.slotAt(view, grid.tileX(slot) + grid.tileSize(slot) / 2.0, grid.cellY(slot) + 14) == slot,
                        "every projected app tile maps back to its saved slot on " + grid.device());
                if (!PhoneHomeLayout.dock(slot)) {
                    require(grid.widgetGroupAt(view, grid.widgetX(group) + grid.widgetWidth() / 2.0) == group,
                            "widget dragging uses the same group as rendering on " + grid.device());
                }
            }
            for (int i = 0; i < PhoneLauncherGrid.RECENT_COUNT; i++) {
                int slot = PhoneLauncherGrid.recentSlot(i);
                require(grid.visible(slot, 0) == grid.hasRecentDock(), "recent tiles require a wide display");
                if (!grid.hasRecentDock()) continue;
                double center = grid.tileX(slot) + grid.tileSize(slot) / 2.0;
                require(center > grid.dockDividerX() && center < grid.left() + grid.width()
                                && grid.slotAt(0, center, grid.cellY(slot) + 14) == slot,
                        "every recent tile fits and maps to its own hit target on " + grid.device());
            }
            if (grid.hasRecentDock()) {
                require(grid.slotAt(0, grid.dockDividerX(), grid.dockY() + 14) == -1,
                        "the dock divider is outside the pin and recent hit targets");
            }
        }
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
        require(scrollRows().stream().noneMatch(row -> row.title().equals(PhoneAccessoryEditor.TITLE)),
                "settings leaves the standalone editor in the launcher");
        var theme = (PhoneTheme) field("theme").get(phone);
        open(phone, "home");
        field("homeGroup").setInt(phone, PhoneLauncherGrid.group(theme.appSlots.get(PhoneAccessoryEditor.APP)));
        phone.rebuildWidgets();
        clickHomeIcon(PhoneAccessoryEditor.APP);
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
        for (var profile : flashturbo.turbomobile.clientonly.LaptopDevices.profiles()) {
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
                            && rear.surface().finish() == HandsetFinish.CLEAR_GLASS
                            && shell.place(PhoneAccessories.Style.STICKER, rear, 0, false) != null,
                    "the Glyph decal leaves the physical rear glass available for accessories");
        }
        var clear = HandsetFinish.CLEAR_GLASS;
        var straight = clear.reflect(new Vector3f(0, 0, 1), 0, 0, 1);
        var tilted = clear.reflect(new Vector3f(-.12f, 0, .9928f), 0, 0, 1);
        float straightKey = straight.strength() * clear.probe.sample(straight.u(), straight.v());
        float tiltedKey = tilted.strength() * clear.probe.sample(tilted.u(), tilted.v());
        require(tiltedKey > 90 && tiltedKey - straightKey > 45, "clear glass has a strong viewing-angle highlight");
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
        boolean nothing = model.equals(PhoneHandset.NOTHING);
        if (nothing) viewport.zoom(.85);
        dragViewport(editor, viewport.screenPoint(new Vector3f()), InputConstants.MOUSE_BUTTON_RIGHT,
                nothing ? -6 : -22, nothing ? 4 : -9);
    }

    @SuppressWarnings("unchecked")
    private static void verifyViewportMotion(Minecraft client, PhoneAccessoryEditor editor) throws Exception {
        var view = (PhoneAccessoryPreview) declared(PhoneAccessoryEditor.class, "viewport").get(editor);
        var placements = (List<PhoneAccessories.Placement>) declared(PhoneAccessoryEditor.class, "placements").get(editor);
        var active = declared(PhoneAccessoryPreview.class, "active");
        var full = declared(PhoneAccessoryPreview.class, "full").get(view);
        var interactive = declared(PhoneAccessoryPreview.class, "interactive").get(view);
        var refineAt = declared(PhoneAccessoryPreview.class, "refineAt");
        require(interactive != full, "the live window has distinct interactive and full-resolution buffers");
        var state = new net.minecraft.client.renderer.state.gui.GuiRenderState();
        var graphics = new net.minecraft.client.gui.GuiGraphicsExtractor(client, state, -1, -1);
        long[] moving = new long[15], sharp = new long[15];
        for (int i = 0; i < moving.length + 5; i++) {
            double dx = i % 2 == 0 ? 2 : -2;
            view.orbit(dx, .25);
            long start = System.nanoTime();
            view.draw(graphics, placements, null, false);
            long faster = System.nanoTime() - start;
            require(active.get(view) == interactive, "rotation uses the motion resolution");
            state.reset();
            view.orbit(dx, .25);
            refineAt.setLong(view, 0);
            start = System.nanoTime();
            view.draw(graphics, placements, null, false);
            long slower = System.nanoTime() - start;
            require(active.get(view) == full, "the canvas returns to the sharp raster when movement settles");
            state.reset();
            if (i >= 5) {
                moving[i - 5] = faster;
                sharp[i - 5] = slower;
            }
        }
        Arrays.sort(moving);
        Arrays.sort(sharp);
        ClientMod.LOG.info("Handset viewport median CPU raster + upload: {} ms interactive, {} ms full",
                moving[moving.length / 2] / 1_000_000.0, sharp[sharp.length / 2] / 1_000_000.0);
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
        int left = InputConstants.MOUSE_BUTTON_LEFT, right = InputConstants.MOUSE_BUTTON_RIGHT;
        int middle = InputConstants.MOUSE_BUTTON_MIDDLE;
        var rimPoints = List.of(new Vector3f(.19f, .19f, .045f), new Vector3f(-.19f, .19f, .045f),
                new Vector3f(.19f, -.19f, .045f));
        var beforeOrbit = rimPoints.stream().map(viewport::screenPoint).toList();
        require(editor.mouseScrolled(center.x, center.y, 0, 2) && viewport.zoomPercent() > 100, "wheel zooms around the pointer");
        dragViewport(editor, center, left, 48, 23);
        require(IntStream.range(0, rimPoints.size())
                .anyMatch(i -> viewport.screenPoint(rimPoints.get(i)).distance(beforeOrbit.get(i)) > 2),
                "left-drag freely orbits the phone");
        require(PhoneAccessoryStore.local(accessoryProfile).isEmpty(), "orbit with a catalog tool does not attach it");
        var beforePan = viewport.screenPoint(origin);
        dragViewport(editor, center, middle, 11, -9);
        require(viewport.screenPoint(origin).distance(beforePan) > 10, "middle-drag pans the view");
        pressEditor(editor, "По центру");
        require(viewport.zoomPercent() == 100 && viewport.screenPoint(origin).distance(center) < .1, "center restores framing");
        require(IntStream.range(0,rimPoints.size()).allMatch(i->viewport.screenPoint(rimPoints.get(i)).distance(beforeOrbit.get(i))<.1),
                "center aligns the selected cover upright after an orbit");

        pressEditor(editor, "Сетка");
        var positions = new float[][] {{-.145f, -.175f}, {.175f, .10f}, {-.24f, -.25f}, {-.133f, .18f}, {.12f, -.17f}};
        var choices = List.of(PhoneAccessories.Design.VINYL_MELON, PhoneAccessories.Design.FOIL_MELON,
                PhoneAccessories.Design.CHARM_MELON_BLOCK, PhoneAccessories.Design.RESIN_MELON, PhoneAccessories.Design.GRIP_MELON);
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
        var collapsed=PhoneAccessoryStore.local(accessoryProfile).getLast();
        pressEditor(editor, "Раскрыть упор");
        pressEditor(editor, "Розовый");
        var socket = PhoneAccessoryStore.local(accessoryProfile).getLast();
        var caseCenter = ((PhoneAccessoryModel) modelField.get(editor)).center();
        require(Math.abs(socket.point().x - caseCenter.x) <= .0053f && Math.abs(socket.point().y - caseCenter.y) <= .0053f
                        && socket.design()==PhoneAccessories.Design.GRIP_MELON
                        && socket.option() == 1 && socket.paint() == PhoneAccessories.Paint.PINK,
                "melon popsocket centered, expanded and recolored");
        var closedMesh=PhoneAccessories.geometry(List.of(collapsed),0,0,new Vector3f(0,0,1),0);
        var openMesh=PhoneAccessories.geometry(List.of(socket),0,0,new Vector3f(0,0,1),0);
        require(openMesh.stream().mapToDouble(quad->quad.a().z).max().orElse(0)
                        >closedMesh.stream().mapToDouble(quad->quad.a().z).max().orElse(0)+.04
                        && openMesh.stream().anyMatch(quad->quad.color()==PhoneAccessories.Paint.PINK.color)
                        && closedMesh.stream().filter(quad->quad.color()==0xff4b2830 && quad.normal().z>.99f).count()==7,
                "melon popsocket has seeds, independent pigment and a moving 3D neck");
        pressEditor(editor,"Сложить упор");
        pressEditor(editor,"Цвет модели");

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
        var openDesign = PhoneAccessoryStore.local(accessoryProfile + "_open");
        requireSameAccessories(design, openDesign, "the open Duo");
        pressEditor(editor, "Экран");
        chooseAccessory(editor, PhoneAccessories.Style.RESIN);
        clickViewport(editor, viewport.screenPoint(new Vector3f(-.22f, 0, 0)));
        require(PhoneAccessoryStore.local(accessoryProfile + "_open").equals(openDesign), "the open inner screen also rejects resin");
        var repainted = new ArrayList<>(openDesign);
        repainted.set(2, openDesign.get(2).repaint(PhoneAccessories.Paint.PINK));
        require(PhoneAccessoryStore.save(accessoryProfile + "_open", repainted), "repaint a cord on the open Duo");
        var recolored = new ArrayList<>(design);
        recolored.set(2, design.get(2).repaint(PhoneAccessories.Paint.PINK));
        require(PhoneAccessoryStore.local(accessoryProfile).equals(recolored),
                "repainting an open slot changes its closed counterpart at the saved anchor");
        require(PhoneAccessoryStore.save(accessoryProfile + "_open", openDesign), "restore the original cord color");
        pressEditor(editor, "Сложить");
        require(profile.get(editor).equals(accessoryProfile) && PhoneAccessoryStore.local(accessoryProfile).equals(design),
                "folded the Duo without losing its design");
        pressEditor(editor, "Крышка");
        var hanging = PhoneAccessories.geometry(List.of(design.get(2)), 0, 0, new Vector3f(0, 0, 1), 0);
        require(hanging.stream().flatMap(quad -> java.util.stream.Stream.of(quad.a(), quad.b(), quad.c(), quad.d()))
                .map(viewport::screenPoint).allMatch(p -> viewport.contains(p.x, p.y)), "full-length charm fits in the editor");
        catalog(editor).setScrollAmount(0);
        fixtureDesign = design;
        verifyOtherFoldLayouts();
    }

    private static void requireSameAccessories(List<PhoneAccessories.Placement> expected,
                                               List<PhoneAccessories.Placement> actual, String surface) {
        require(expected.size() == actual.size(), surface + " retained all " + expected.size() + " accessories");
        for (int i = 0; i < actual.size(); i++) {
            var source = expected.get(i);
            var placement = actual.get(i);
            require(placement.design() == source.design() && placement.option() == source.option()
                            && placement.paint() == source.paint() && placement.face() != PhoneAccessories.Face.NEG_Z,
                    surface + " preserved the appearance and mounts on the body");
            require(actual.subList(0, i).stream().noneMatch(placement::overlaps), surface + " avoids accessory overlap");
        }
    }

    private static void verifyOtherFoldLayouts() {
        for (String id : List.of("handset_009", "handset_010")) {
            var handset = new PhoneHandset(id, null, null);
            var shell = PhoneAccessoryModel.load(id, handset);
            var original = PhoneAccessoryStore.local(id);
            var placements = new ArrayList<PhoneAccessories.Placement>();
            for (var design : List.of(PhoneAccessories.Design.VINYL_MELON, PhoneAccessories.Design.RESIN_MELON,
                    PhoneAccessories.Design.FOIL_MELON, PhoneAccessories.Design.GRIP_MELON,
                    PhoneAccessories.Design.CHARM_MELON_BLOCK)) {
                PhoneAccessories.Placement attachment = null;
                for (int y = -5; y <= 5 && attachment == null; y++) {
                    for (int x = -4; x <= 4 && attachment == null; x++) {
                        var point = shell.center().add(x * shell.fitSize() / 17, y * shell.fitSize() / 17, 0);
                        var hit = shell.pick(point, new Vector3f(0, 0, 1));
                        var candidate = shell.place(design, hit, 0, PhoneAccessories.Paint.ORIGINAL, false);
                        if (candidate != null && placements.stream().noneMatch(candidate::overlaps)) attachment = candidate;
                    }
                }
                require(attachment != null, "found a fixture anchor for " + design + " on " + id);
                placements.add(attachment);
            }
            require(PhoneAccessoryStore.save(id, placements), "saved the closed design on " + id);
            requireSameAccessories(placements, PhoneAccessoryStore.local(id + "_open"), id + " opened");
            requireSameAccessories(placements, PhoneAccessoryStore.local(id + "_cased"), id + " in a case");
            require(PhoneAccessoryStore.local(id).equals(placements), id + " keeps its original closed anchors");
            require(PhoneAccessoryStore.save(id, original), "restored the design on " + id);
        }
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

    private static void clickTrick(Minecraft client, PhoneTricks.Trick trick) {
        pressHandKey(client, trick.defaultKey);
    }

    private static void holdSpin(Minecraft client, boolean down) {
        handKey(client, PhoneTricks.Trick.SPIN.defaultKey, down ? InputConstants.PRESS : InputConstants.RELEASE);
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
        var bind = (KeyMapping) declared(PhoneHandMode.class, "bind").get(null);
        KeyMapping.click(bind.getDefaultKey());
    }

    private static void pressHandKey(Minecraft client, int key) {
        pressHandKey(client, key, 0);
    }

    private static void pressHandKey(Minecraft client, int key, int modifiers) {
        handKey(client, key, modifiers, InputConstants.PRESS);
        handKey(client, key, modifiers, InputConstants.RELEASE);
    }

    private static void handKey(Minecraft client, int key, int action) {
        handKey(client, key, 0, action);
    }

    private static void handKey(Minecraft client, int key, int modifiers, int action) {
        int shortcut = switch (key) {
            case InputConstants.KEY_RETURN -> '\r';
            case InputConstants.KEY_ESCAPE -> 27;
            case InputConstants.KEY_TAB -> '\t';
            default -> org.lwjgl.sdl.SDLKeycode.SDLK_SCANCODE_MASK | key;
        };
        var input = GuiCompat.keyEvent(key, shortcut, modifiers);
        client.keyboardHandler.keyPress(client.getWindow().handle(), action, input);
    }

    private static PhoneHandMode.App focusedHandApp() {
        return PhoneHandMode.apps().get(PhoneHandMode.focus());
    }

    private static void selectHandTile(PhoneHandMode.App app) throws ReflectiveOperationException {
        if (!PhoneLauncherGrid.dock(app.slot()))
            declared(PhoneHandMode.class, "group").setInt(null, PhoneLauncherGrid.group(app.slot()));
        int index = PhoneHandMode.apps().indexOf(app);
        require(index >= 0, "held launcher contains " + app.id());
        declared(PhoneHandMode.class, "selection").setInt(null, index);
    }

    private static void focusHandApp(String id) throws ReflectiveOperationException {
        var theme = (PhoneTheme) field("theme").get(PhoneHandMode.launcher());
        var slot = theme.appSlots.get(id);
        require(slot != null, "held launcher has a saved slot for " + id);
        selectHandTile(new PhoneHandMode.App(id, slot));
    }

    private static void activateHandControl(Minecraft client, Screen open, String label) {
        var control = open.children().stream().filter(child -> child instanceof AbstractWidget button
                && button.getMessage().getString().equals(label)).findFirst().orElseThrow();
        for (int attempt = 0; attempt < open.children().size() && open.getFocused() != control; attempt++)
            pressHandKey(client, InputConstants.KEY_TAB);
        require(open.getFocused() == control, "Tab focuses " + label + " in hand");
        pressHandKey(client, InputConstants.KEY_RETURN);
    }

    private static void requireCapturedMouse(Minecraft client, String screen) {
        require(PhoneHandInput.keyboardOnly(client.gui.screen()) && client.mouseHandler.isMouseGrabbed()
                        && org.lwjgl.sdl.SDLMouse.SDL_GetWindowRelativeMouseMode(client.getWindow().handle()),
                screen + " keeps the cursor captured");
    }

    private static void verifyHeldFileControls(Minecraft client, PhoneScreen open) throws Exception {
        var goNow = method("goNow", String.class);
        goNow.invoke(open, "wallpapers");
        require(field("wallpaperPath").get(open) instanceof EditBox && open.children().stream().noneMatch(
                        child -> child instanceof AbstractWidget button && button.getMessage().getString().equals("Выбрать файл…")),
                "held wallpapers use a path field without a desktop picker");
        requireCapturedMouse(client, "wallpaper settings in hand");
        goNow.invoke(open, "sounds");
        require(field("handFilePath").get(open) instanceof EditBox, "held ringtone import uses a path field");
        goNow.invoke(open, "doom");
        field("doomSettings").setBoolean(open, true);
        open.rebuildPhone();
        require(field("handFilePath").get(open) instanceof EditBox, "held IWAD import uses a path field");
        field("doomSettings").setBoolean(open, false);

        goNow.invoke(open, "discwrite");
        var path = Files.createTempFile("turbomobile-import-check-", ".wav");
        try {
            var format = new javax.sound.sampled.AudioFormat(8000, 16, 1, true, false);
            try (var silence = new java.io.ByteArrayInputStream(new byte[16]);
                 var sample = new javax.sound.sampled.AudioInputStream(silence, format, 8)) {
                javax.sound.sampled.AudioSystem.write(sample, javax.sound.sampled.AudioFileFormat.Type.WAVE, path.toFile());
            }
            var input = (EditBox) field("handFilePath").get(open);
            input.setValue(path.toString());
            open.setFocused(input);
            pressHandKey(client, InputConstants.KEY_TAB);
            require(open.getFocused() instanceof AbstractWidget button && button.getMessage().getString().equals("Открыть"),
                    "Tab takes the held file path field to its Open button");
            pressHandKey(client, InputConstants.KEY_RETURN);
            require(path.equals(field("discFile").get(open)), "the held app selects a local file with Enter");
            requireCapturedMouse(client, "local audio file selection in hand");
            field("discFile").set(open, null);
        } finally {
            Files.deleteIfExists(path);
        }
    }

    private List<String> controlLabels() {
        return phone.children().stream().filter(AbstractWidget.class::isInstance)
                .map(item -> ((AbstractWidget)item).getMessage().getString()).toList();
    }

    private static MouseButtonEvent mouse(Vector3f at, int button) {
        return new MouseButtonEvent(at.x, at.y, new MouseButtonInfo(button, 0));
    }

    private static void pressEditor(net.minecraft.client.gui.screens.Screen editor, String label) {
        for (var child : editor.children()) {
            if (child instanceof AbstractWidget button && button.active && button.getMessage().getString().equals(label)) {
                editor.setFocused(button);
                require(editor.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_RETURN, InputConstants.KEY_RETURN, 0)), "activated " + label);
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
        require(image != null, "camera PNG is readable: " + file.getFileName());
        require(Math.abs(image.getWidth() - image.getHeight() * aspect) < 1.01f,
                "camera framing " + image.getWidth() + "×" + image.getHeight() + ", expected aspect " + aspect);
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
        var clip=PhoneVideoFile.read(file);
        require(clip.duration()>0 && clip.frame(0).getWidth()>0,"phone playback decodes the captured AVI");
    }

    private void next(Step next) {
        step = next;
        ticks = 0;
    }

    private String app() throws ReflectiveOperationException {
        return (String) field("app").get(phone);
    }
}
