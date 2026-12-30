package com.createfly.vaporworks.client;

import com.createfly.vaporworks.Battleship;
import com.createfly.vaporworks.clientonly.AccessoriesPresence;
import com.createfly.vaporworks.clientonly.BoardGameRelay;
import com.createfly.vaporworks.clientonly.ModRoster;
import com.createfly.vaporworks.clientonly.RelayClient;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.createfly.vaporworks.client.PhoneMenuVerification.require;
import static com.createfly.vaporworks.clientonly.BoardGameRelay.BATTLESHIP;

/** Two clients on a loopback Minecraft server with a real MAX relay. */
final class PhonePeerVerification {
    private static final String OWNER = "TurboOwner", VIEWER = "TurboViewer";
    private static final BlockPos WALL = new BlockPos(0, 72, 0);
    private static final Vec3 DISPLAY = Vec3.atCenterOf(WALL).add(0, 0, -.56);
    private static List<PhoneAccessories.Placement> fixtureDesign(boolean melon) {
        int rear = melon ? 136 : 137;
        return List.of(
                placement(PhoneAccessories.Design.VINYL_MELON, PhoneAccessories.Face.POS_X, melon ? 192 : 182,
                        149, 128, 0, PhoneAccessories.Paint.ORIGINAL),
                placement(PhoneAccessories.Design.FOIL_MELON, PhoneAccessories.Face.POS_Z, 152, 94, rear, 3, PhoneAccessories.Paint.ORIGINAL),
                placement(PhoneAccessories.Design.CHARM_MELON_BLOCK, PhoneAccessories.Face.NEG_X, melon ? 64 : 80,
                        110, 128, 2, PhoneAccessories.Paint.MINT),
                placement(PhoneAccessories.Design.RESIN_MELON, PhoneAccessories.Face.POS_Z, 120, 159, rear, 0, PhoneAccessories.Paint.ORIGINAL),
                placement(PhoneAccessories.Design.GRIP_FLOWER, PhoneAccessories.Face.POS_Z, 128, 128, rear, 1, PhoneAccessories.Paint.BLUE),
                placement(PhoneAccessories.Design.CHARM_MELON_SLICE, PhoneAccessories.Face.POS_Y, 161, melon ? 198 : 190,
                        130, 1, PhoneAccessories.Paint.PEACH),
                placement(PhoneAccessories.Design.FOIL_COMPASS, PhoneAccessories.Face.POS_Z, 161, 160, rear, 1, PhoneAccessories.Paint.FOREST));
    }

    private static PhoneAccessories.Placement placement(PhoneAccessories.Design design, PhoneAccessories.Face face,
                                                         int x, int y, int z, int option, PhoneAccessories.Paint paint) {
        return new PhoneAccessories.Placement(design.style, face, x, y, z, option, design.variant, paint);
    }
    private final String server;
    private final String phone = System.getProperty("vaporworks.verify.phoneModel", "handset_008");
    private final List<PhoneAccessories.Placement> design = fixtureDesign(phone.equals(PhoneHandset.MELON));
    private final long deadline = System.nanoTime() + 100_000_000_000L;
    private long mountedAt, removedAt;
    private boolean connecting, prepared, seen;
    private boolean contactSent, inviteSent, fleetSent, shotSent, seaVerified;

    PhonePeerVerification(String server) {
        this.server = server;
    }

    boolean tick(Minecraft client) throws Exception {
        require(System.nanoTime() < deadline, "peer verification timed out (" + RelayClient.status + ", mount "
                + mountedAt + ", removal " + removedAt + ", seen " + seen + ")");
        if (!connecting) {
            if (client.gui.screen() instanceof AccessibilityOnboardingScreen) client.gui.setScreen(new TitleScreen());
            if (!(client.gui.screen() instanceof TitleScreen)) return false;
            client.options.pauseOnLostFocus = false;
            RelayClient.configure(System.getProperty("vaporworks.verify.phoneRelay", "http://127.0.0.1:18789/api"), "");
            ConnectScreen.startConnecting(new TitleScreen(), client, ServerAddress.parseString(server),
                    new ServerData("TurboMobile test", server, ServerData.Type.OTHER), false, null);
            connecting = true;
            return false;
        }
        require(!(client.gui.screen() instanceof DisconnectedScreen), "disconnected from the loopback test server");
        if (client.gui.screen() != null || client.level == null || client.player == null || client.getConnection() == null
                || !client.level.getBlockState(WALL).is(Blocks.STONE)
                || client.player.getEyePosition().distanceToSqr(DISPLAY) > 5) return false;
        boolean owner = OWNER.equals(client.player.getGameProfile().name());
        var peer = client.getConnection().getOnlinePlayers().stream()
                .filter(p -> p.getProfile().name().equals(owner ? VIEWER : OWNER)).findFirst().orElse(null);
        if (peer == null && (!owner || mountedAt == 0)) return false;
        client.player.lookAt(EntityAnchorArgument.Anchor.EYES, DISPLAY);
        if (owner) return ownerTick(client);

        var id = peer.getProfile().id();
        if (!seen) {
            var mounted = PhoneWallMount.mountedHandset(id);
            if (mounted == null || !ModRoster.visible(id, OWNER)
                    || !AccessoriesPresence.visible(id, phone).equals(design)
                    || field(PhoneWallMount.class, "frameUv").get(null) == null
                    || !((Map<?, ?>) field(PhoneFlashlight.class, "CACHE").get(null)).containsKey(id)) return false;
            require(phone.equals(mounted.model()), "the viewer sees the selected handset model");
            require(!PhoneWallMount.attack(client, true), "viewer cannot use owner's mounted camera");
            require(ModRoster.toggleShowOthers() && !ModRoster.visible(id, OWNER), "viewer can hide other badges");
            require(ModRoster.toggleShowOthers() && ModRoster.visible(id, OWNER), "viewer can restore other badges");
            seen = true;
            System.out.println("PEER CHECK: live wall viewfinder, flashlight, five melon designs, painted foil, popsocket and the owner's Tab badge");
        }
        if (!checkSeaBattle(false, id)) return false;
        return PhoneWallMount.mountedHandset(id) == null && !ModRoster.visible(id, OWNER);
    }

    private boolean ownerTick(Minecraft client) throws Exception {
        if (mountedAt == 0) {
            if (!prepared) {
                var handset = new ItemStack(Items.IRON_INGOT);
                handset.set(DataComponents.CUSTOM_NAME, Component.literal(phone.equals(PhoneHandset.MELON) ? "Melon Phone" : phone));
                client.player.getInventory().setItem(0, handset);
                client.gameMode.handleCreativeModeItemAdd(handset, 36);
                require(PhoneAccessoryStore.save(phone, design), "saved owner fixture accessories");
                require(ModRoster.share() || ModRoster.toggleShare(), "enabled the owner's badge");
                prepared = true;
            }
            if (!field(PhoneWallMount.class, "preview").getBoolean(null)) {
                KeyMapping.click(((KeyMapping) field(PhoneWallMount.class, "placeKey").get(null)).getDefaultKey());
                return false;
            }
            client.hitResult = new BlockHitResult(Vec3.atCenterOf(WALL).add(0, 0, -.5), Direction.NORTH, WALL, false);
            require(PhoneWallMount.attack(client, true) && PhoneWallMount.mounted(), "owner mounted the handset");
            PhoneWallMount.toggleLight();
            mountedAt = System.nanoTime();
            return false;
        }
        if (!checkSeaBattle(true, null)) return false;
        if (removedAt == 0) {
            if (System.nanoTime() - mountedAt < 15_000_000_000L) return false;
            KeyMapping.click(((KeyMapping) field(PhoneWallMount.class, "removeKey").get(null)).getDefaultKey());
            require(ModRoster.toggleShare() && !ModRoster.share(), "disabled the owner's badge");
            removedAt = System.nanoTime();
        }
        return !PhoneWallMount.mounted() && System.nanoTime() - removedAt >= 4_000_000_000L;
    }

    private boolean checkSeaBattle(boolean owner, UUID ownerId) {
        if (seaVerified) return true;
        var view = BoardGameRelay.view(BATTLESHIP);
        require(view.error().isEmpty(), "Battleship relay error: " + view.error());
        if (!view.supported()) return false;
        var match = view.match();
        if (match == null) {
            if (owner && !contactSent && !RelayClient.list("contactRequests").isEmpty()) {
                RelayClient.respondContact(RelayClient.list("contactRequests").get(0).getAsJsonObject()
                        .get("account").getAsString(), true);
                contactSent = true;
            }
            if (owner && !inviteSent) {
                for (var entry : RelayClient.list("users")) {
                    var user = entry.getAsJsonObject();
                    if (VIEWER.equals(user.get("nick").getAsString())) {
                        inviteSent = BoardGameRelay.send(BATTLESHIP, null, "invite", user.get("account").getAsString(), -1);
                    }
                }
            } else if (!owner && !contactSent) {
                RelayClient.requestContact(ownerId);
                contactSent = true;
            }
            return false;
        }
        if (match.invited() && !owner && !inviteSent) {
            inviteSent = BoardGameRelay.send(BATTLESHIP, match, "accept", "", -1);
        }
        if (match.placingFleet()) {
            require(match.board().stream().allMatch(tile -> tile == Battleship.SEA), "enemy fleet stays hidden");
            if (!fleetSent) {
                var fleet = new Battleship.Setup();
                require(fleet.place(0, false) && fleet.place(6, true) && fleet.place(10, false)
                        && fleet.place(35, false), "both players can place four ships");
                fleetSent = BoardGameRelay.sendFleet(match, fleet);
            }
        }
        if (match.canPlay() && owner && fleetSent && !shotSent) {
            require(match.fleet().getFirst() == Battleship.SHIP, "own placed fleet is visible");
            shotSent = BoardGameRelay.send(BATTLESHIP, match, "fire", "", 0);
        }
        if (fleetSent && (owner ? match.board() : match.fleet()).getFirst() == Battleship.HIT) {
            seaVerified = true;
            System.out.println("PEER CHECK: both clients confirmed their own fleet, and the first hit reached both clients");
        }
        return seaVerified;
    }

    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        var field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }
}
