package flashturbo.turbomobile.clientonly;

import flashturbo.turbomobile.client.PhoneCallView;
import flashturbo.turbomobile.client.PhoneGripPreview;
import flashturbo.turbomobile.client.PhoneHandMode;
import flashturbo.turbomobile.client.PhoneTricks;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

public final class PhoneHandRender {
    private static Method firstPersonBody;

    private PhoneHandRender() {}

    public static boolean hidesItem(InteractionHand hand, ItemStack stack) {
        return Minecraft.getInstance().gui.screen() instanceof PhoneGripPreview
                || PhoneCallView.hideHeldItem(hand, stack);
    }

    public static boolean posesEmitter(InteractionHand hand, ItemStack stack) {
        var player = Minecraft.getInstance().player;
        return player != null && !player.isUsingItem()
                && !(ClientSmoke.drawing() && ClientSmoke.hand() == hand)
                && PhoneTricks.isEmitter(stack);
    }

    public static boolean claims(InteractionHand hand, ItemStack stack) {
        return stack != null && (hidesItem(hand, stack) || PhoneHandMode.smartphone(stack) || posesEmitter(hand, stack));
    }

    public static boolean ownsCameraHands() {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || client.getCameraEntity() != player || !player.isAlive() || player.isSpectator()
                || !client.options.getCameraType().isFirstPerson() || client.gui.hud.isHidden() || player.isScoping()) {
            return false;
        }
        if (client.gui.screen() instanceof PhoneGripPreview || PhoneCallView.inHand()) return true;
        // First-person Model can hide equipment getters during body extraction.
        var inventory = player.getInventory();
        var hands = client.gameRenderer.gameRenderState().levelRenderState.playerRenderState.firstPersonHandsAndItems;
        // On a hotbar change the outgoing item can still be in the hand renderer for a few frames.
        return claims(InteractionHand.MAIN_HAND, inventory.getItem(inventory.getSelectedSlot()))
                || claims(InteractionHand.OFF_HAND, inventory.getItem(Inventory.SLOT_OFFHAND))
                || claims(InteractionHand.MAIN_HAND, hands.mainHandItem) || claims(InteractionHand.OFF_HAND, hands.offHandItem);
    }

    public static boolean hidesFirstPersonBodyItems() {
        if (firstPersonBody == null) return false;
        try {
            return Boolean.TRUE.equals(firstPersonBody.invoke(null)) && ownsCameraHands();
        } catch (ReflectiveOperationException | LinkageError error) {
            ClientMod.LOG.warn("Could not read the First-person Model render pass", error);
            firstPersonBody = null;
            return false;
        }
    }

    static void registerAnimationCompatibility() {
        var loader = FabricLoader.getInstance();
        if (loader.isModLoaded("firstperson")) {
            try {
                var api = Class.forName("dev.tr7zw.firstperson.api.FirstPersonAPI");
                firstPersonBody = api.getMethod("isRenderingPlayer");
            } catch (ReflectiveOperationException | LinkageError error) {
                ClientMod.LOG.warn("First-person Model's render-pass API is unavailable", error);
            }
        }
        if (loader.isModLoaded("punchy")) {
            try {
                var api = Class.forName("punchy.api.PunchyApi");
                api.getMethod("disable", String.class, BooleanSupplier.class)
                        .invoke(null, "turbomobile/handset", (BooleanSupplier) PhoneHandRender::ownsCameraHands);
            } catch (ReflectiveOperationException | LinkageError error) {
                ClientMod.LOG.warn("Punchy's hand compatibility API is unavailable", error);
            }
        }
    }
}
