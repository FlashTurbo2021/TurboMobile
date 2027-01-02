package flashturbo.turbomobile.client;

import flashturbo.turbomobile.clientonly.ClientMod;
import flashturbo.turbomobile.clientonly.VoiceBridgeCalls;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

/** Launcher navigation for a raised phone, optionally bound to a held item. */
public final class PhoneHandMode {
    record App(String id, int slot) {}

    private record Entry(String label, Runnable action) {}

    record HeldPhone(LocalPlayer player, InteractionHand hand, int slot, ItemStack stack) {
        boolean stillHeld(Minecraft mc) {
            return mc.player == player && player.isAlive() && !player.isSpectator()
                    && (hand == InteractionHand.OFF_HAND || player.getInventory().getSelectedSlot() == slot)
                    && ItemStack.isSameItemSameComponents(stack, player.getItemInHand(hand));
        }
    }

    private static KeyMapping bind, hingeBind;
    private static final HashMap<String, Boolean> HINGES = new HashMap<>();
    private static Object level;
    private static boolean raised, waitUseRelease;
    private static HeldPhone heldPhone;
    private static int selection, group;
    private static PhoneScreen launcher;
    private static List<App> launcherApps = List.of();
    private static List<App> visibleApps = List.of();
    private static int visibleView = -1, visibleColumns;
    private static String launcherDevice = "", unlockedPin = "";

    private PhoneHandMode() {}

    static void registerKey() {
        bind = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vaporworks.handset",
                InputConstants.KEY_F6, KeyMapping.Category.MULTIPLAYER));
        hingeBind = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.vaporworks.handset_fold",
                InputConstants.KEY_F8, KeyMapping.Category.MULTIPLAYER));
    }

    static void tick(Minecraft mc) {
        if (!mc.options.keyUse.isDown()) waitUseRelease = false;
        if (mc.level != level || mc.player == null || !mc.player.isAlive() || mc.player.isSpectator()) {
            level = mc.level;
            lower();
            HINGES.clear();
        }
        if (heldPhone != null && !heldPhone.stillHeld(mc)) lower();
        if (raised && !calling()) {
            if (findPhone(mc).isEmpty()) lower();
            else if (mc.gui.screen() == null && !launcherDevice.equals(PhoneClient.device())) refreshLauncher();
        }
        while (bind.consumeClick()) {
            if (mc.gui.screen() != null || mc.player == null || mc.player.isSpectator() || !mc.player.isAlive()) continue;
            if (PhoneWallMount.mounted() && !calling()) {
                mc.gui.hud.setOverlayMessage(Component.literal("Телефон на стене · Y снять"), false);
                continue;
            }
            if (raised) {
                lower();
                continue;
            }
            if (!calling() && findPhone(mc).isEmpty()) {
                mc.gui.hud.setOverlayMessage(Component.literal("Телефон нужен в инвентаре"), false);
                continue;
            }
            raised = true;
            refreshLauncher();
        }
        while (hingeBind.consumeClick()) {
            if (PhoneHandInput.movementBound(mc.options, KeyMappingHelper.getBoundKeyOf(hingeBind))) continue;
            var model = foldableHeldModel(mc);
            if (model != null) toggleHinge(model);
        }
    }

    private static String foldableHeldModel(Minecraft client) {
        var player = client.player;
        if (client.gui.screen() != null || player == null || !player.isAlive() || player.isSpectator()
                || PhoneWallMount.mounted()) return null;
        if (raised || calling()) {
            String model = PhoneCallView.handset(player).model();
            return foldable(model) ? model : null;
        }
        for (var hand : InteractionHand.values()) {
            var phone = PhoneCallView.itemHandset(player.getItemInHand(hand));
            if (phone != null && foldable(phone.model())) return phone.model();
        }
        return null;
    }

    public static boolean useHeldPhone(Minecraft mc, InteractionHand hand) {
        var player = mc.player;
        if (player == null) return false;
        var stack = player.getItemInHand(hand);
        if (!smartphone(stack)) return false;
        if (mc.gui.screen() != null || player.isSpectator() || !player.isAlive() || waitUseRelease) return true;
        waitUseRelease = mc.options.keyUse.isDown();
        if (PhoneWallMount.mounted() && !calling()) {
            mc.gui.hud.setOverlayMessage(Component.literal("Телефон на стене · Y снять"), false);
            return true;
        }
        if (heldPhone != null && heldPhone.stillHeld(mc) && !player.isShiftKeyDown()) return true;
        if (player.isShiftKeyDown() || calling() || !PhoneCallView.visibleHands(mc)) {
            if (calling()) PhoneClient.openCall();
            else PhoneClient.openPreferred();
            return true;
        }
        if (raised) return true;
        int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().getSelectedSlot() : Inventory.SLOT_OFFHAND;
        heldPhone = new HeldPhone(player, hand, slot, stack.copy());
        raised = true;
        refreshLauncher();
        return true;
    }

    static void refreshLauncher() {
        if (!raised) return;
        String device = PhoneClient.device();
        App previous = null;
        if (!launcherDevice.equals(device)) {
            clearUnlock();
            group = 0;
            selection = 0;
            launcherDevice = device;
        } else {
            var before = apps();
            if (!before.isEmpty()) previous = before.get(Math.min(selection, before.size() - 1));
        }
        launcher = new PhoneScreen(PhoneClient.snapshot());
        launcherApps = launcher.handLauncher();
        group = Math.min(group, launcher.handLastGroup());
        visibleView = -1;
        if (previous != null && PhoneLauncherGrid.recent(previous.slot())) {
            var visible = apps();
            for (int i = 0; i < visible.size(); i++) {
                var entry = visible.get(i);
                if (PhoneLauncherGrid.recent(entry.slot()) && entry.id().equals(previous.id())) {
                    selection = i;
                    break;
                }
            }
        }
    }

    static void lower() {
        raised = false;
        heldPhone = null;
        launcher = null;
        launcherApps = List.of();
        visibleApps = List.of();
        visibleView = -1;
        selection = group = 0;
        clearUnlock();
    }

    static void markUnlocked(String pin) { unlockedPin = pin; }
    static void clearUnlock() { unlockedPin = ""; }
    static boolean unlocked(String pin) { return pin.equals(unlockedPin); }
    public static boolean locked() { return launcher != null && !unlocked(launcher.handPin()); }
    public static boolean raised() { return raised; }
    static HeldPhone heldPhone() { return heldPhone; }
    public static boolean usingHeldPhone() { return heldPhone != null; }
    public static InteractionHand displayHand() {
        return heldPhone != null ? heldPhone.hand() : InteractionHand.OFF_HAND;
    }
    public static boolean unfolded() {
        return unfolded(PhoneCallView.handset(Minecraft.getInstance().player).model());
    }

    public static boolean openByDefault(String model) { return PhoneFold.of(model) == PhoneFold.FLIP; }
    public static boolean unfolded(String model) { return HINGES.getOrDefault(model, openByDefault(model)); }
    public static void unfolded(boolean value) {
        setHinge(PhoneCallView.handset(Minecraft.getInstance().player).model(), value);
    }
    private static boolean toggleHinge(String model) {
        if (!foldable(model)) return false;
        setHinge(model, !unfolded(model));
        return true;
    }

    private static void setHinge(String model, boolean unfolded) {
        var before = model.equals(launcherDevice) ? apps() : List.<App>of();
        var focused = before.isEmpty() ? null : before.get(Math.min(selection, before.size() - 1));
        if (focused != null && !PhoneLauncherGrid.dock(focused.slot())) group = PhoneLauncherGrid.group(focused.slot());
        HINGES.put(model, unfolded);
        if (launcher != null) launcher.resetHandPageAnimation();
        if (focused != null) selection = Math.max(0, apps().indexOf(focused));
    }

    public static boolean foldable(String model) { return PhoneFold.of(model) != null; }
    static PhoneScreen launcher() { return launcher; }
    static int group() { return group; }
    static int columns() { return PhoneLauncherGrid.columns(launcherDevice, unfolded(launcherDevice)); }
    public static int focus() { return Math.min(selection, Math.max(0, apps().size() - 1)); }

    static boolean matchesHingeBind(KeyEvent event) { return hingeBind != null && hingeBind.matches(event); }

    static boolean matchesBind(KeyEvent event) { return bind != null && bind.matches(event); }

    static ItemStack findPhone(Minecraft mc) {
        var player = mc.player;
        if (player == null) return ItemStack.EMPTY;
        if (heldPhone != null && heldPhone.stillHeld(mc)) return player.getItemInHand(heldPhone.hand());
        if (smartphone(player.getMainHandItem())) return player.getMainHandItem();
        if (smartphone(player.getOffhandItem())) return player.getOffhandItem();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            var stack = inventory.getItem(i);
            if (smartphone(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    public static boolean smartphone(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        var device = ClientMod.device(stack);
        return device != null && device.model().kind().equals("phone");
    }

    private static boolean calling() { return !PhoneClient.comms.state.phase().equals("idle"); }

    private static List<Entry> entries() {
        var entries = new ArrayList<Entry>(4);
        entries.add(new Entry("Открыть", PhoneClient::openCall));
        if (VoiceBridgeCalls.incoming())
            entries.add(new Entry("Ответить", VoiceBridgeCalls::accept));
        if (VoiceBridgeCalls.canToggleCamera())
            entries.add(new Entry(VoiceBridgeCalls.localCamera() ? "Камера вкл." : "Камера выкл.", VoiceBridgeCalls::toggleCamera));
        if (PhoneClient.comms.state.phase().equals("active"))
            entries.add(new Entry(PhoneClient.callMicrophoneMuted ? "Микрофон выкл." : "Микрофон вкл.", PhoneHandMode::toggleMic));
        entries.add(new Entry("Завершить", VoiceBridgeCalls::hangup));
        return entries;
    }

    private static void toggleMic() {
        PhoneClient.callMicrophoneMuted = !PhoneClient.callMicrophoneMuted;
        PhoneClient.capture = !PhoneClient.callMicrophoneMuted;
        VoiceBridgeCalls.audio((PhoneClient.callMicrophoneMuted ? 1 : 0) | (PhoneClient.callSpeakerMuted ? 2 : 0));
    }

    public static List<String> labels() { return entries().stream().map(Entry::label).toList(); }
    public static int selected() { return Math.min(selection, entries().size() - 1); }

    static List<App> apps() {
        if (launcher == null) return List.of();
        int columns = columns(), view = PhoneLauncherGrid.view(group, columns);
        if (view != visibleView || columns != visibleColumns) {
            visibleApps = launcherApps.stream().filter(app -> PhoneLauncherGrid.visible(app.slot(), view, columns))
                    .sorted(Comparator.comparingInt(app -> PhoneLauncherGrid.row(app.slot()) * PhoneLauncherGrid.NAVIGATION_WIDTH
                            + PhoneLauncherGrid.navigationX(app.slot(), columns))).toList();
            visibleView = view;
            visibleColumns = columns;
        }
        return visibleApps;
    }

    private static void launcherKey(int step, boolean confirm) {
        var apps = apps();
        if (apps.isEmpty()) return;
        int focus = Math.min(selection, apps.size() - 1);
        if (confirm) {
            PhoneClient.openFromHand(locked() ? null : apps.get(focus));
            return;
        }
        int columns = columns();
        if (Math.abs(step) == 1) {
            int target = focus + step;
            var current = apps.get(focus);
            int row = PhoneLauncherGrid.row(current.slot());
            if (target < 0 || target >= apps.size() || PhoneLauncherGrid.row(apps.get(target).slot()) != row) {
                turnLauncherPage(current, row, columns, step);
                return;
            }
            selection = target;
        } else {
            int current = apps.get(focus).slot();
            int row = PhoneLauncherGrid.row(current), x = PhoneLauncherGrid.navigationX(current, columns);
            int nearest = Integer.MAX_VALUE;
            for (int i = 0; i < apps.size(); i++) {
                int slot = apps.get(i).slot();
                int rows = (PhoneLauncherGrid.row(slot) - row) * Integer.signum(step);
                if (rows <= 0) continue;
                int distance = rows * PhoneLauncherGrid.NAVIGATION_WIDTH
                        + Math.abs(PhoneLauncherGrid.navigationX(slot, columns) - x);
                if (distance < nearest) {
                    selection = i;
                    nearest = distance;
                }
            }
        }
        if (!apps.isEmpty()) {
            int slot = apps.get(Math.min(selection, apps.size() - 1)).slot();
            if (!PhoneLauncherGrid.dock(slot)) group = PhoneLauncherGrid.group(slot);
        }
    }

    private static void turnLauncherPage(App current, int row, int columns, int direction) {
        int view = PhoneLauncherGrid.view(group, columns);
        int next = view + direction;
        if (next < 0 || next > PhoneLauncherGrid.view(launcher.handLastGroup(), columns)) return;
        group = next * (columns / 2);
        var candidates = apps();
        if (PhoneLauncherGrid.dock(current.slot())) {
            selection = Math.max(0, candidates.indexOf(current));
        } else {
            selection = 0;
            int nearest = Integer.MAX_VALUE;
            for (int i = 0; i < candidates.size(); i++) {
                int slot = candidates.get(i).slot();
                if (PhoneLauncherGrid.dock(slot)) continue;
                int x = PhoneLauncherGrid.navigationX(slot, columns);
                int edge = direction > 0 ? x : PhoneLauncherGrid.NAVIGATION_WIDTH - x;
                int distance = Math.abs(PhoneLauncherGrid.row(slot) - row) * PhoneLauncherGrid.NAVIGATION_WIDTH + edge;
                if (distance < nearest) {
                    selection = i;
                    nearest = distance;
                }
            }
        }
        launcher.animateHandPage(view, direction);
    }

    public static boolean key(int action, KeyEvent event) {
        var mc = Minecraft.getInstance();
        // Other mods also use F8. Claim a physical press only when a hinge can move.
        if (action != InputConstants.RELEASE && matchesHingeBind(event)
                && !PhoneHandInput.movementBound(mc.options, InputConstants.getKey(event))) {
            var model = foldableHeldModel(mc);
            if (model != null) {
                if (action == InputConstants.PRESS) toggleHinge(model);
                return true;
            }
        }
        if ((!raised && !calling()) || mc.gui.screen() != null || !PhoneCallView.inHand()) return false;
        if (PhoneHandInput.movementBound(mc.options, InputConstants.getKey(event))) return false;
        int key = event.key();
        boolean confirm = key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER;
        boolean close = key == InputConstants.KEY_BACKSPACE;
        int step = key == InputConstants.KEY_LEFT ? -1 : key == InputConstants.KEY_RIGHT ? 1
                : key == InputConstants.KEY_UP ? -4 : key == InputConstants.KEY_DOWN ? 4 : 0;
        if (!confirm && !close && step == 0) return false;
        if (action == InputConstants.PRESS || (step != 0 && action == InputConstants.REPEAT)) {
            if (close) {
                if (!calling()) lower();
            }
            else if (!calling()) launcherKey(step, confirm);
            else {
                var entries = entries();
                int focus = Math.min(selection, entries.size() - 1);
                if (confirm) entries.get(focus).action().run();
                else selection = Math.floorMod(focus + (Math.abs(step) == 4 ? step / 2 : step), entries.size());
            }
        }
        return true;
    }
}
