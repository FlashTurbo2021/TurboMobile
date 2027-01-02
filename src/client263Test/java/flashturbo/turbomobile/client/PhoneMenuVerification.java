package flashturbo.turbomobile.client;

import flashturbo.turbomobile.platform.GuiCompat;
import flashturbo.turbomobile.PhoneGame;
import flashturbo.turbomobile.PhoneComms;
import flashturbo.turbomobile.PhoneData;
import flashturbo.turbomobile.clientonly.Distribution;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

public final class PhoneMenuVerification implements ClientModInitializer {
    private static final List<String> MENUS = List.of(
            "home", "callmode", "market", "doom", "loot", "solitaire", "durak", "four",
            "navigator", "navstation", "navroute", "telegram", "vpn", "discs", "musicedit",
            "discwrite", "callstandard", "numbers", "organization", "foxcalls", "updates",
            "changelog", "relaysettings", "settings", "tricks", "firmware", "appearance", "widgets",
            "accent", "strapcolor", "security", "facepreview", "pinsetup", "wallpapers",
            "groupcreate", "groupinfo", "sounds", "music", "boomboxskins", "boombox", "elytra",
            "style", "casino", "contactrequests", "max", "contacts", "phone", "gallery", "attach",
            "photo", "photoshare", "about", "clock", "ideas", "pocketpet", "tictactoe", "battleship",
            "chess", "colorcards", "courierrace", "petroom");

    private int ticks;
    private boolean opening, done;
    private int controls, screens, listRows;
    private TurboMobileFeatureVerification features;

    @Override public void onInitializeClient() {
        String peerServer = System.getProperty("vaporworks.verify.phoneServer", "");
        if (!peerServer.isEmpty()) {
            var peers = new PhonePeerVerification(peerServer);
            ClientTickEvents.END_CLIENT_TICK.register(client -> {
                if (done) return;
                try {
                    if (peers.tick(client)) finish(client, "PASS: two clients, signed MAX relay, mounted camera, "
                            + "flashlight, five melon designs, painted foil and popsocket, independent Tab badge preferences, "
                            + "manual Battleship fleets and the first hit\n");
                } catch (Throwable error) {
                    error.printStackTrace();
                    finish(client, "FAIL: " + error + "\n");
                }
            });
            return;
        }
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    public static void captureFrame() {
        TurboMobileFeatureVerification.captureFrame();
    }

    public static void captureHand(net.minecraft.world.entity.HumanoidArm arm) {
        TurboMobileFeatureVerification.captureHand(arm);
    }

    private void tick(Minecraft client) {
        if (done) return;
        try {
            if (features != null) {
                if (features.tick(client)) finish(client, "PASS: " + screens + " menu states, " + controls
                        + " controls in both tab directions, " + listRows + " selectable list rows; " + features.result() + "\n");
                return;
            }
            if (++ticks > 1800) throw new AssertionError("timed out waiting for a test world");
            if (!opening) {
                if (client.gui.screen() instanceof AccessibilityOnboardingScreen) client.gui.setScreen(new TitleScreen());
                if (!(client.gui.screen() instanceof TitleScreen)) return;
                opening = true;
                String name = "TurboMobileMenus-" + Long.toUnsignedString(System.nanoTime(), 36);
                var settings = new LevelSettings(name, GameType.CREATIVE, LevelSettings.DifficultySettings.DEFAULT,
                        true, WorldDataConfiguration.DEFAULT);
                client.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(84657, false, false),
                        WorldPresets::createTestWorldDimensions, client.gui.screen());
                return;
            }
            if (client.player == null || client.level == null || client.gui.screen() != null) return;
            client.options.pauseOnLostFocus = false;
            features = new TurboMobileFeatureVerification(run(client));
        } catch (Throwable error) {
            error.printStackTrace();
            finish(client, "FAIL: " + error + "\n");
        }
    }

    private PhoneScreen run(Minecraft client) throws Exception {
        var metadata = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("vaporworks")
                .orElseThrow().getMetadata();
        require(metadata.getAuthors().stream().map(author -> author.getName()).toList().equals(List.of("FlashTurbo2021")),
                "TurboMobile metadata credits FlashTurbo2021");
        String pack = System.getProperty("vaporworks.verify.resourcePack");
        if (pack != null) {
            var shell = net.minecraft.resources.Identifier.fromNamespaceAndPath("vaporworks",
                    "textures/gui/phone/arcade/pet_device.png");
            require(client.getResourcePackRepository().getSelectedIds().contains(pack)
                    && client.getResourceManager().getResourceOrThrow(shell).sourcePackId().equals(pack),
                    "the author resource pack is selected and overrides the Tamagotchi shell");
        }
        var item = new ItemStack(Items.IRON_INGOT);
        item.set(DataComponents.CUSTOM_NAME, Component.literal("handset_008"));
        client.player.getInventory().setItem(0, item);
        var contacts = List.of(new PhoneData.Contact("a", "Alpha", true), new PhoneData.Contact("b", "Beta", true));
        var photo = new PhoneData.Message("a", "Alpha", "self", "You", "", 151, "photo", "test-b.png", 0);
        var data = new PhoneData.Snapshot(false, "self", 0, 0, contacts, List.of(photo), List.of(),
                "", 0, 0, 0, 0, 0, 0, 0, false, 0, 0, 0, 0, false, 0, 0, 0, 0);
        var phone = new PhoneScreen(data);
        field("locked").set(phone, false);
        phone.handDisplay(true);
        var pictures = client.gameDirectory.toPath().resolve("screenshots");
        Files.createDirectories(pictures);
        for (String name : List.of("test-a.png", "test-b.png", "test-c.png")) {
            javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(16, 16, 2), "png", pictures.resolve(name).toFile());
        }

        client.gui.setScreen(phone);
        field("numberService").set(phone, true);
        for (String menu : MENUS) {
            if (Distribution.CURSEFORGE && menu.equals("doom")) continue;
            open(phone, menu);
            checkTabCycle(phone, menu);
            checkListRows(phone, menu);
        }

        for (int i = 0; i < PhoneGame.IDS.length; i++) {
            method("launchGame", int.class).invoke(phone, i);
            ((PhoneGame) field("game").get(phone)).paused = true;
            phone.rebuildPhone();
            checkTabCycle(phone, PhoneGame.IDS[i] + " paused");
        }

        open(phone, "home");
        phone.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_F10, InputConstants.KEY_F10, InputConstants.MOD_SHIFT));
        checkTabCycle(phone, "launcher context menu");
        phone.setFocused(null);
        key(phone, InputConstants.KEY_TAB);
        enter(phone);
        require(field("app").get(phone).equals("widgets"), "open widgets from launcher context menu");

        method("openWorldPhoto", String.class).invoke(phone, "");
        checkTabCycle(phone, "camera");
        key(phone, InputConstants.KEY_ESCAPE);

        if (!Distribution.CURSEFORGE) {
            method("launchApp", String.class).invoke(phone, "browser");
            checkTabCycle(phone, "browser toolbar");
            method("toggleWebMenu").invoke(phone);
            checkTabCycle(phone, "browser menu");
            PhoneBrowser.shutdown();
        }

        for (String phase : List.of("incoming", "calling", "active")) {
            field("comms").set(phone, new PhoneComms.State(phase, "a", "Alpha", true, false, 1, ""));
            open(phone, "callmode");
            checkTabCycle(phone, phase + " call");
        }
        field("comms").set(phone, new PhoneComms.State("idle", "", "", false, false, 0, ""));

        open(phone, "settings");
        key(phone, InputConstants.KEY_DOWN);
        var settings = (PhoneScrollList) phone.getFocused();
        int last = -1;
        var rows = new ArrayList<Integer>();
        do {
            int index = settings.keyboardFocus().index();
            require(index > last, "settings row order");
            rows.add(index);
            last = index;
        } while (settings.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_DOWN, InputConstants.KEY_DOWN, 0)));
        require(rows.size() > 5, "settings rows selectable");
        phone.rebuildPhone();
        require(phone.getFocused() instanceof PhoneScrollList current && current.keyboardFocus().index() == last,
                "settings row focus survived rebuild");
        ((java.util.Map<?, ?>) field("listPositions").get(phone)).remove("settings");

        open(phone, "groupcreate");
        key(phone, InputConstants.KEY_DOWN);
        key(phone, InputConstants.KEY_DOWN);
        enter(phone);
        require(((java.util.Set<?>) field("selectedMembers").get(phone)).contains("b"), "select second group member");

        field("contact").set(phone, "a");
        open(phone, "max");
        checkTabCycle(phone, "MAX conversation");
        phone.setFocused(null);
        key(phone, InputConstants.KEY_DOWN);
        enter(phone);
        require(field("app").get(phone).equals("photo") && field("picture").get(phone).equals("test-b.png"),
                "open attached photo with keyboard");
        field("contact").set(phone, "");
        open(phone, "gallery");
        key(phone, InputConstants.KEY_DOWN);
        key(phone, InputConstants.KEY_RIGHT);
        enter(phone);
        require(field("picture").get(phone).equals("test-b.png"), "select second gallery photo");

        field("locked").set(phone, true);
        field("lockMode").set(phone, "pin");
        phone.rebuildPhone();
        checkTabCycle(phone, "PIN lock");
        field("locked").set(phone, false);

        for (String game : List.of("tictactoe", "battleship", "chess", "colorcards")) {
            open(phone, game);
            press(phone, "С ботом");
            checkTabCycle(phone, game + " with bot");
        }
        open(phone, "courierrace");
        checkTabCycle(phone, "courier mode selection");
        boolean bundledFox = Boolean.getBoolean("vaporworks.verify.foxBundle");
        String foxVersion = System.getProperty("vaporworks.verify.foxVersion");
        if (bundledFox || foxVersion != null) {
            var loader = net.fabricmc.loader.api.FabricLoader.getInstance();
            var fox = loader.getModContainer("svc-fox-mobile").orElseThrow();
            if (bundledFox) {
                require(fox.getContainingMod().orElseThrow().getMetadata().getId().equals("vaporworks"),
                        "Fox Mobile is loaded from the TurboMobile JAR");
            }
            if (foxVersion != null) require(FoxMobileApp.version().equals(foxVersion),
                    "the launcher reports Fox Mobile " + foxVersion);
            open(phone, "home");
            method("launchApp", String.class).invoke(phone, FoxMobileApp.ID);
            if (loader.isModLoaded("voicechat")) {
                require(FoxMobileApp.owns(client.gui.screen()), "Fox Mobile opens from its launcher icon");
                client.gui.setScreen(phone);
            } else {
                require(client.gui.screen() == phone && ((String) field("status").get(phone)).contains("Simple Voice Chat"),
                        "bundled Fox preserves access to TurboMobile without voice chat");
            }
        }
        return phone;
    }

    private void checkTabCycle(PhoneScreen phone, String menu) {
        var expected = new HashSet<>();
        for (var child : phone.children()) {
            if (child instanceof AbstractWidget widget && widget.isActive()
                    && widget.getWidth() > 0 && widget.getHeight() > 0
                    && (!(widget instanceof PhoneScrollList list) || list.hasSelectionTarget())) expected.add(widget);
        }
        require(!expected.isEmpty(), menu + " has controls");
        for (int modifiers : new int[]{0, InputConstants.MOD_SHIFT}) {
            var visited = new HashSet<>();
            phone.setFocused(null);
            for (int i = 0; i < expected.size(); i++) {
                phone.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_TAB, '\t', modifiers));
                require(visited.add(phone.getFocused()), menu + " repeats a control before visiting all");
            }
            require(visited.equals(expected), menu + " skipped controls");
        }
        screens++;
        controls += expected.size();
    }

    private void checkListRows(PhoneScreen phone, String menu) throws Exception {
        if (!(field("scrollPanel").get(phone) instanceof PhoneScrollList list) || !list.hasSelectionTarget()) return;
        phone.setFocused(list);
        var visited = new ArrayList<Integer>();
        while (list.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_DOWN, InputConstants.KEY_DOWN, 0))) {
            int index = list.keyboardFocus().index();
            require(visited.isEmpty() || index > visited.getLast(), menu + " list navigation stalled");
            visited.add(index);
        }
        require(!visited.isEmpty(), menu + " list has no reachable entries");
        for (int i = visited.size() - 2; i >= 0; i--) {
            require(list.keyPressed(GuiCompat.keyEvent(InputConstants.KEY_UP, InputConstants.KEY_UP, 0))
                    && list.keyboardFocus().index() == visited.get(i), menu + " could not navigate back through the list");
        }
        listRows += visited.size();
    }

    static void open(PhoneScreen phone, String app) throws Exception {
        method("goNow", String.class).invoke(phone, app);
    }

    static Field field(String name) throws ReflectiveOperationException {
        var field = PhoneScreen.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    static Method method(String name, Class<?>... parameters) throws ReflectiveOperationException {
        var method = PhoneScreen.class.getDeclaredMethod(name, parameters);
        method.setAccessible(true);
        return method;
    }

    private static void key(PhoneScreen phone, int key) {
        phone.keyPressed(GuiCompat.keyEvent(key, key, 0));
    }

    private static void enter(PhoneScreen phone) {key(phone, InputConstants.KEY_RETURN);}

    static void require(boolean passed, String label) {
        if (!passed) throw new AssertionError(label);
    }

    static void press(PhoneScreen phone, String label) {
        for (var child : phone.children()) {
            if (child instanceof AbstractWidget button && button.isActive() && button.getMessage().getString().equals(label)) {
                phone.setFocused(button);
                enter(phone);
                return;
            }
        }
        throw new AssertionError("missing button " + label);
    }

    private void finish(Minecraft client, String outcome) {
        done = true;
        System.out.println("MENU CHECK " + outcome.strip());
        try {
            Files.writeString(client.gameDirectory.toPath().resolve("verification.txt"), outcome);
        } catch (Exception error) {
            throw new IllegalStateException("Could not write menu verification result", error);
        } finally {
            client.stop();
        }
    }
}
