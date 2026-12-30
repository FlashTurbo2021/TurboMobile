package com.createfly.vaporworks.client;

import com.createfly.vaporworks.PhoneData;
import com.createfly.vaporworks.clientonly.ClientMod;
import com.createfly.vaporworks.clientonly.ClientSmoke;
import com.createfly.vaporworks.clientonly.RelayClient;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.UUID;

/** Timing, animations and independent local skill records for handset tricks. */
public final class PhoneTricks {
    private static final int[] LEVEL_XP = {0, 5, 12, 23, 37, 55, 77, 105};
    private static final int FALL_TICKS = 5;
    static final int TOSS_RELEASE_TICK = 4;
    private static final int TOSS_SETTLE_TICKS = 4;
    private static final int SPIN_HOLD_TICKS = 6;
    private static final int INSPECT_RAMP_TICKS = 8;
    private static final float INSPECT_SPEED = 54;
    private static final float RELEASE_HEIGHT = .20f;
    private static final float CATCH_HEIGHT = .055f;
    private static final float RELEASE_PITCH = 13;
    private static final float CATCH_PITCH = -5;
    private static final int CATCH_XP = 3;
    private static final int MISS_XP = 1;
    private static final Skill INITIAL = new Skill(0, 0, 0);

    private static final EnumMap<Trick, KeyMapping> KEYS = new EnumMap<>(Trick.class);
    private static final EnumMap<Trick, Skill> SKILLS = new EnumMap<>(Trick.class);
    private static UUID account;
    private static Attempt current;
    private static Inspection inspection;

    enum Trick {
        TOSS("Подброс вверх", "Лови", 25, 1, InputConstants.KEY_F9, "key.turbomobile.trick_toss"),
        SPIN("Спиннер", "Останови", 98, 3, InputConstants.KEY_F10, "key.turbomobile.trick_spin");

        final String label, cue, key;
        final int noviceTicks, speedPerLevel, defaultKey;

        Trick(String label, String cue, int noviceTicks, int speedPerLevel, int defaultKey, String key) {
            this.label = label;
            this.cue = cue;
            this.noviceTicks = noviceTicks;
            this.speedPerLevel = speedPerLevel;
            this.defaultKey = defaultKey;
            this.key = key;
        }

        String binding() { return KEYS.get(this).getTranslatedKeyMessage().getString(); }

        int duration(int level) { return noviceTicks - (level - 1) * speedPerLevel; }
    }

    record Skill(int xp, int attempts, int catches) {
        Skill {
            xp = Math.clamp(xp, 0, LEVEL_XP[LEVEL_XP.length - 1]);
            attempts = Math.max(0, attempts);
            catches = Math.clamp(catches, 0, attempts);
        }

        int level() {
            int level = 1;
            while (level < LEVEL_XP.length && xp >= LEVEL_XP[level]) level++;
            return level;
        }

        String progress() { return level() == LEVEL_XP.length ? "Макс. уровень" : xp + "/" + LEVEL_XP[level()] + " XP"; }

        Skill completed(boolean caught) {
            return new Skill(xp + (caught ? CATCH_XP : MISS_XP), Math.min(attempts, Integer.MAX_VALUE - 1) + 1,
                    catches + (caught && catches < Integer.MAX_VALUE ? 1 : 0));
        }
    }

    private record Source(int slot, InteractionHand hand, boolean raised) {}

    private static final class Inspection {
        final ClientLevel world;
        final LocalPlayer player;
        final Source source;
        final ItemStack stack;
        final boolean phone;
        final float startAngle, startSpeed;
        int elapsed, releaseTick = -1, settleTicks;
        float releaseAngle;

        Inspection(Minecraft mc, Source source, boolean phone, float startAngle, float startSpeed) {
            world = mc.level;
            player = mc.player;
            this.source = source;
            this.phone = phone;
            stack = player.getInventory().getItem(source.slot).copy();
            this.startAngle = startAngle;
            this.startSpeed = startSpeed;
        }

        boolean valid(Minecraft mc) {
            return world == mc.level && player == mc.player && available(mc)
                    && source.equals(phone ? source(mc) : propSource(mc))
                    && (phone || !PhoneHandMode.raised() && !ClientSmoke.drawing())
                    && ItemStack.matches(stack, player.getInventory().getItem(source.slot));
        }

        void advance(boolean held) {
            if (!held && releaseTick < 0) {
                releaseTick = elapsed;
                releaseAngle = heldAngle(elapsed);
                float ramp = Math.min(1, elapsed / (float) INSPECT_RAMP_TICKS);
                float speed = startSpeed + (INSPECT_SPEED - startSpeed) * ramp;
                settleTicks = Math.clamp(Math.round(2 * (360 - releaseAngle) / Math.max(12, speed)), 4, 12);
            }
            elapsed++;
        }

        boolean finished() { return releaseTick >= 0 && elapsed > releaseTick + settleTicks; }

        private float heldAngle(double time) {
            double ramp = Math.min(time, INSPECT_RAMP_TICKS);
            double acceleration = ramp * ramp / (2 * INSPECT_RAMP_TICKS) + Math.max(0, time - ramp);
            return (float) ((startAngle + startSpeed * time + (INSPECT_SPEED - startSpeed) * acceleration) % 360);
        }

        Motion motion(float partialTick) {
            double time = Math.max(0, elapsed - 1 + (double) partialTick);
            float settle = releaseTick < 0 ? 0 : (float) Math.clamp((time - releaseTick) / settleTicks, 0, 1);
            float grip = (phone ? 1 : ease((float) time / 5)) * (1 - ease(settle));
            float roll = settle > 0 ? 360 - (360 - releaseAngle) * (1 - settle) * (1 - settle) : heldAngle(time);
            return new Motion(0, 0, 0, roll, 0, 0, grip);
        }
    }

    private static final class Attempt {
        final Trick trick;
        final ClientLevel world;
        final LocalPlayer player;
        final Source source;
        final ItemStack phone;
        final int level, duration, contact, target, window;
        int elapsed;
        boolean pressed, caught;

        Attempt(Minecraft mc, Trick trick, Source source, int level) {
            this.trick = trick;
            this.world = mc.level;
            this.player = mc.player;
            this.source = source;
            this.phone = player.getInventory().getItem(source.slot).copy();
            this.level = level;
            duration = trick.duration(level);
            contact = trick == Trick.TOSS ? duration - TOSS_SETTLE_TICKS : duration;
            window = 3 + (level - 1) / 3;
            target = contact - window - (trick == Trick.SPIN ? 2 : 0);
        }

        boolean valid(Minecraft mc) {
            return world == mc.level && player == mc.player && available(mc) && source.equals(source(mc))
                    && ItemStack.matches(phone, player.getInventory().getItem(source.slot));
        }
    }

    public record Motion(float rise, float inward, float tumble, float roll, float handRise, float wrist, float grip) {
        public void positionGrip(PoseStack pose, HumanoidArm arm) {
            pose.translate((arm == HumanoidArm.LEFT ? 1 : -1) * .17f * grip, .11f * grip, 0);
        }

        public void movePhone(PoseStack pose, HumanoidArm arm, float scale, boolean followsAvatarArm) {
            shiftUp(pose, (rise - (followsAvatarArm ? handRise : 0)) * scale);
            pose.translate((arm == HumanoidArm.LEFT ? 1 : -1) * inward, 0, 0);
            pose.rotate(Axis.ZP.rotationDegrees((arm == HumanoidArm.LEFT ? 1 : -1) * roll));
            pose.rotate(Axis.XP.rotationDegrees(tumble));
        }

        public void moveArm(PoseStack pose, float scale) {
            shiftUp(pose, handRise * scale);
        }

        private static void shiftUp(PoseStack pose, float height) {
            // The held model is tilted. Translate along the renderer's vertical axis.
            var matrix = pose.last().pose();
            matrix.setTranslation(matrix.m30(), matrix.m31() + height, matrix.m32());
        }
    }

    public record AvatarMotion(InteractionHand hand, Motion motion) {}

    public static void register() {
        for (var trick : Trick.values()) {
            KEYS.put(trick, KeyMappingHelper.registerKeyMapping(new KeyMapping(trick.key, trick.defaultKey,
                    KeyMapping.Category.MULTIPLAYER)));
        }
        ClientTickEvents.END_CLIENT_TICK.register(PhoneTricks::tick);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("vaporworks", "handset_trick"), PhoneTricks::hud);
    }

    private static boolean available(Minecraft mc) {
        var player = mc.player;
        return mc.level != null && mc.gameMode != null && player != null && player.isAlive()
                && !player.isSpectator() && !player.isUsingItem() && player.containerMenu == player.inventoryMenu
                && mc.gui.screen() == null && !PhoneWallMount.mounted() && !PhoneWorldPhoto.active()
                && !PhoneHandDisplay.active() && PhoneClient.comms.state.phase().equals("idle");
    }

    private static Source source(Minecraft mc) {
        var heldPhone = PhoneHandMode.heldPhone();
        if (heldPhone != null) {
            return heldPhone.stillHeld(mc) ? new Source(heldPhone.slot(), heldPhone.hand(), true) : null;
        }
        var inventory = mc.player.getInventory();
        int main = inventory.getSelectedSlot();
        boolean raised = PhoneHandMode.raised();
        if (PhoneHandMode.smartphone(inventory.getItem(main))) {
            return new Source(main, raised ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, raised);
        }
        if (PhoneHandMode.smartphone(inventory.getItem(Inventory.SLOT_OFFHAND))) {
            return new Source(Inventory.SLOT_OFFHAND, InteractionHand.OFF_HAND, raised);
        }
        if (raised) {
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) {
                if (PhoneHandMode.smartphone(inventory.getItem(i))) return new Source(i, InteractionHand.OFF_HAND, true);
            }
        }
        return null;
    }

    private static Source propSource(Minecraft mc) {
        var inventory = mc.player.getInventory();
        int main = inventory.getSelectedSlot();
        if (spinningProp(inventory.getItem(main))) return new Source(main, InteractionHand.MAIN_HAND, false);
        if (spinningProp(inventory.getItem(Inventory.SLOT_OFFHAND))) {
            return new Source(Inventory.SLOT_OFFHAND, InteractionHand.OFF_HAND, false);
        }
        return null;
    }

    private static boolean spinningProp(ItemStack stack) {
        var device = ClientMod.device(stack);
        return device != null && device.model().kind().equals("emitter");
    }

    private static void tick(Minecraft mc) {
        var spinKey = KEYS.get(Trick.SPIN);
        if (inspection != null) {
            if (!inspection.valid(mc)) inspection = null;
            else {
                inspection.advance(spinKey.isDown());
                if (inspection.finished()) inspection = null;
            }
        }
        if (current != null) {
            if (!current.valid(mc)) current = null;
            else current.elapsed++;
        }
        for (var trick : Trick.values()) {
            while (KEYS.get(trick).consumeClick()) press(mc, trick);
        }
        var attempt = current;
        if (attempt != null && attempt.trick == Trick.SPIN && !attempt.pressed
                && spinKey.isDown() && attempt.elapsed == SPIN_HOLD_TICKS) {
            float angle = spinAngle(attempt, attempt.elapsed - 1);
            float speed = spinAngle(attempt, attempt.elapsed) - angle;
            inspection = new Inspection(mc, attempt.source, true, angle, speed);
            current = null;
            return;
        }
        if (attempt != null && attempt.elapsed >= (attempt.caught ? attempt.duration : attempt.contact + FALL_TICKS)) {
            finish(mc, attempt);
        }
    }

    private static void press(Minecraft mc, Trick trick) {
        if (!available(mc) || inspection != null) return;
        if (current == null) {
            var source = source(mc);
            if (trick == Trick.SPIN && !PhoneHandMode.raised() && !ClientSmoke.drawing()) {
                var prop = propSource(mc);
                if (prop != null && (source == null || prop.hand == InteractionHand.MAIN_HAND)) {
                    inspection = new Inspection(mc, prop, false, 0, 12);
                    return;
                }
            }
            if (source != null) {
                current = new Attempt(mc, trick, source, skill(mc, trick).level());
                mc.gui.hud.setOverlayMessage(Component.empty(), false);
            }
            return;
        }
        if (current.trick != trick || current.pressed) return;
        current.pressed = true;
        int distance = Math.abs(current.target - current.elapsed);
        if (distance > current.window) return;
        current.caught = distance <= 1 || current.player.getRandom().nextFloat() < chance(current.level, distance, current.window);
    }

    public static boolean ignoresRepeat(int action, KeyEvent event) {
        if (action != InputConstants.REPEAT) return false;
        var client = Minecraft.getInstance();
        return available(client) && (KEYS.get(Trick.SPIN).matches(event) && propSource(client) != null
                || source(client) != null && KEYS.values().stream().anyMatch(key -> key.matches(event)));
    }

    static float chance(int level, int distance, int window) {
        return Math.min(.95f, .43f + .06f * (level - 1) + .18f * (1 - (float) distance / window));
    }

    private static void finish(Minecraft mc, Attempt attempt) {
        current = null;
        if (!attempt.valid(mc)) return;
        if (!attempt.caught && !drop(mc, attempt)) return;
        var before = skill(mc, attempt.trick);
        var after = before.completed(attempt.caught);
        SKILLS.put(attempt.trick, after);
        try {
            PhoneClient.write(path(account), PhoneData.JSON.toJson(SKILLS));
        } catch (Exception error) {
            ClientMod.LOG.warn("Cannot save handset trick skills", error);
            mc.gui.hud.setOverlayMessage(Component.literal("Не удалось сохранить навык трюка"), false);
            return;
        }
        String result = attempt.caught ? attempt.trick == Trick.TOSS ? "Поймано" : "Вращение остановлено" : "Телефон упал";
        String level = before.level() == after.level() ? "" : " · Уровень " + after.level();
        int earned = after.xp - before.xp;
        mc.gui.hud.setOverlayMessage(Component.literal(result + (earned == 0 ? "" : " · +" + earned + " XP") + level), false);
    }

    private static boolean drop(Minecraft mc, Attempt attempt) {
        var player = attempt.player;
        if (!player.canDropItems()) return false;
        var inventory = player.getInventory();
        if (attempt.source.slot == inventory.getSelectedSlot()) {
            mc.gameMode.dropItem(player, false);
        } else {
            for (var slot : player.inventoryMenu.slots) {
                if (slot.container == inventory && slot.getContainerSlot() == attempt.source.slot) {
                    mc.gameMode.handleContainerInput(player.inventoryMenu.containerId, slot.index, 0, ContainerInput.THROW, player);
                    break;
                }
            }
        }
        return inventory.getItem(attempt.source.slot).getCount() < attempt.phone.getCount();
    }

    static Skill skill(Minecraft mc, Trick trick) {
        UUID user = mc.getUser().getProfileId();
        if (!user.equals(account)) {
            account = user;
            SKILLS.clear();
            Path file = path(user);
            if (Files.isRegularFile(file)) {
                try {
                    var records = com.google.gson.JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                    for (var id : Trick.values()) {
                        var entry = records.get(id.name());
                        if (entry == null || !entry.isJsonObject()) continue;
                        var saved = PhoneData.JSON.fromJson(entry, Skill.class);
                        if (saved != null) SKILLS.put(id, saved);
                    }
                } catch (Exception error) {
                    ClientMod.LOG.warn("Cannot load handset trick skills", error);
                }
            }
        }
        return SKILLS.getOrDefault(trick, INITIAL);
    }

    private static Path path(UUID account) { return RelayClient.DIR.resolve("phone-tricks-" + account + ".json"); }

    public static Motion motion(Minecraft mc, boolean raised, InteractionHand hand, float partialTick) {
        var inspect = inspection;
        if (inspect != null && inspect.phone && inspect.source.raised == raised && inspect.source.hand == hand
                && inspect.valid(mc)) return inspect.motion(partialTick);
        var attempt = current;
        if (attempt == null || !attempt.valid(mc) || attempt.source.raised != raised || attempt.source.hand != hand) return null;
        float time = time(attempt, partialTick);
        if (attempt.trick == Trick.TOSS) return toss(attempt, time);

        float fall = Math.clamp((time - attempt.contact) / FALL_TICKS, 0, 1);
        float close = ease(time / 5);
        float open = attempt.caught ? ease((attempt.duration - time) / 5) : 1 - ease(fall * 2);
        return new Motion(-1.65f * fall * fall, .12f * fall, 34 * fall,
                spinAngle(attempt, time) + 60 * fall, 0, 0, Math.min(close, open));
    }

    private static float spinAngle(Attempt attempt, float time) {
        int rotations = 5 + (attempt.level - 1) / 2;
        return 360 * rotations * ease(time / attempt.duration);
    }

    public static void moveInspectedProp(Minecraft mc, InteractionHand hand, ItemStack stack,
                                         PoseStack pose, float armSide, float partialTick) {
        var inspect = inspection;
        if (inspect == null || inspect.phone || inspect.source.hand != hand
                || !ItemStack.matches(stack, inspect.stack) || !inspect.valid(mc)) return;
        var motion = inspect.motion(partialTick);
        pose.translate(-armSide * .15f * motion.grip(), .07f * motion.grip(), -.08f * motion.grip());
        pose.rotate(Axis.ZP.rotationDegrees(armSide * motion.roll()));
        pose.rotate(Axis.XP.rotationDegrees(18 * motion.grip() * (float) Math.sin(Math.toRadians(motion.roll()))));
    }

    private static Motion toss(Attempt attempt, float time) {
        if (time < TOSS_RELEASE_TICK) {
            float dip = ease(time / 2.4f);
            float flick = Math.clamp((time - 2.4f) / (TOSS_RELEASE_TICK - 2.4f), 0, 1);
            flick *= flick;
            float lift = -.18f * dip * (1 - flick) + RELEASE_HEIGHT * flick;
            float pitch = -9 * dip * (1 - flick) + RELEASE_PITCH * flick;
            return new Motion(lift, 0, pitch, 0, lift, pitch, 0);
        }

        float flightTicks = attempt.contact - TOSS_RELEASE_TICK;
        float air = Math.min((time - TOSS_RELEASE_TICK) / flightTicks, 1);
        float height = attempt.source.raised ? .95f : 1.20f;
        if (time < attempt.contact) {
            float arc = 4 * air * (1 - air);
            float lift = RELEASE_HEIGHT + air * (CATCH_HEIGHT - RELEASE_HEIGHT) + height * arc;
            int rotations = 1 + (attempt.level - 1) / 4;
            float pitch = RELEASE_PITCH + air * (360 * rotations + CATCH_PITCH - RELEASE_PITCH) + 10 * arc;
            float roll = (float) Math.sin(air * Math.PI * 2) * 28 + 12 * arc;
            float lowerHand = ease(air / .24f);
            float reach = ease((air - .68f) / .32f);
            float hand = RELEASE_HEIGHT - .39f * lowerHand + (.19f + CATCH_HEIGHT) * reach;
            float wrist = RELEASE_PITCH - 21 * lowerHand + (8 + CATCH_PITCH) * reach;
            return new Motion(lift, 0, pitch, roll, hand, wrist, 0);
        }

        float sinceContact = time - attempt.contact;
        float velocity = (CATCH_HEIGHT - RELEASE_HEIGHT - 4 * height) / flightTicks;
        float settle = Math.min(sinceContact / TOSS_SETTLE_TICKS, 1);
        float relaxed = 1 - ease(settle);
        if (attempt.caught) {
            float rebound = velocity * sinceContact * (1 - settle) * (1 - settle);
            float lift = CATCH_HEIGHT * relaxed + rebound;
            float pitch = CATCH_PITCH * relaxed + 27 * rebound;
            return new Motion(lift, 0, pitch, 0, lift, pitch, 0);
        }
        float fall = sinceContact / FALL_TICKS;
        float lift = CATCH_HEIGHT + velocity * sinceContact - .035f * sinceContact * sinceContact;
        return new Motion(lift, 0, CATCH_PITCH + 130 * fall, 35 * fall, CATCH_HEIGHT * relaxed, CATCH_PITCH * relaxed, 0);
    }

    private static float ease(float value) {
        float progress = Math.clamp(value, 0, 1);
        return progress * progress * (3 - 2 * progress);
    }

    public static AvatarMotion avatarMotion(Minecraft mc, float partialTick) {
        var attempt = current;
        var inspect = inspection;
        var source = attempt != null ? attempt.source : inspect != null && inspect.phone ? inspect.source : null;
        if (source == null) return null;
        var motion = motion(mc, source.raised, source.hand, partialTick);
        return motion == null ? null : new AvatarMotion(source.hand, motion);
    }

    private static float time(Attempt attempt, float partialTick) {
        return Math.max(0, attempt.elapsed - 1 + partialTick);
    }

    private static void hud(GuiGraphicsExtractor graphics, DeltaTracker delta) {
        var mc = Minecraft.getInstance();
        var attempt = current;
        if (attempt == null || !attempt.valid(mc) || mc.gui.hud.isHidden()) return;
        int width = Math.min(166, graphics.guiWidth() - 24);
        int x = (graphics.guiWidth() - width) / 2;
        int y = attempt.trick == Trick.TOSS ? Math.max(4, graphics.guiHeight() - 93) : Math.max(4, graphics.guiHeight() / 2 - 54);
        float time = time(attempt, delta.getGameTimeDeltaPartialTick(false));
        int left = x + 7, bar = width - 14;
        PhoneButton.rounded(graphics, x, y, width, 34, 6, 0xe9182330);
        String title = attempt.trick.label + " · Уровень " + attempt.level;
        PhoneTypography.centered(graphics, mc.font, title, x + width / 2, y + 5, 8, width - 12, 0xffedf5ff);
        graphics.fill(left, y + 16, left + bar, y + 20, 0xff35465b);
        int greenFrom = left + Math.round((attempt.target - attempt.window) * bar / (float) attempt.contact);
        int greenTo = left + Math.min(bar, Math.round((attempt.target + attempt.window + 1) * bar / (float) attempt.contact));
        graphics.fill(greenFrom, y + 16, greenTo, y + 20, 0xff77c4a4);
        int needle = left + Math.round(Math.min(time / attempt.contact, 1) * (bar - 1));
        graphics.fill(needle, y + 14, needle + 2, y + 22, 0xfff8fbff);
        boolean onTime = Math.abs(time - attempt.target) <= attempt.window + .5f;
        String cue = attempt.pressed && attempt.caught ? "Есть!"
                : time > attempt.target + attempt.window + 1 || attempt.pressed ? "Ускользает"
                : (onTime ? attempt.trick.cue + " · " : "Зелёная зона · ") + attempt.trick.binding();
        PhoneTypography.centered(graphics, mc.font, cue, x + width / 2, y + 24, 7, width - 12,
                onTime || attempt.caught ? 0xffa5f5cf : 0xffb7c8dc);
    }

    private PhoneTricks() {}
}
