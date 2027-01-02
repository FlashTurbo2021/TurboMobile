package flashturbo.turbomobile.clientonly.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import flashturbo.turbomobile.platform.RenderCompat;

import flashturbo.turbomobile.client.PhoneCallView;
import flashturbo.turbomobile.client.PhoneGripPreview;
import flashturbo.turbomobile.client.PhoneHandMode;
import flashturbo.turbomobile.client.PhoneTricks;
import flashturbo.turbomobile.client.PhoneWallMount;
import flashturbo.turbomobile.clientonly.CallHandsetVisual;
import flashturbo.turbomobile.clientonly.ClientMod;
import flashturbo.turbomobile.clientonly.ClientSmoke;
import flashturbo.turbomobile.clientonly.HookahHoses;
import flashturbo.turbomobile.clientonly.PhoneAccessoryRender;
import flashturbo.turbomobile.clientonly.PhoneHandRender;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class HandMixin {
    @Shadow(aliases = "submitPlayerHand")
    private void renderPlayerHand(PoseStack pose, SubmitNodeCollector collector, int light,
                                  HumanoidArm arm, PlayerRenderState player) {}

    // Hold My Items redirects submitArmWithItem. Claim the slot before that call can be replaced.
    @ModifyExpressionValue(method = "submitHandsWithItems", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState$HandRenderSelection;renderMainHand:Z"))
    private boolean vaporworks$ordinaryMainHand(boolean selected, float dt, PoseStack pose, SubmitNodeCollector collector,
                                                PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands) {
        return selected && !(vaporworks$localHands(player, hands) && PhoneHandRender.claims(InteractionHand.MAIN_HAND, hands.mainHandItem));
    }

    @ModifyExpressionValue(method = "submitHandsWithItems", at = @At(value = "FIELD", target = "Lnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState$HandRenderSelection;renderOffHand:Z"))
    private boolean vaporworks$ordinaryOffHand(boolean selected, float dt, PoseStack pose, SubmitNodeCollector collector,
                                               PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands) {
        return selected && !(vaporworks$localHands(player, hands) && PhoneHandRender.claims(InteractionHand.OFF_HAND, hands.offHandItem));
    }

    @Unique
    private static boolean vaporworks$localHands(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands) {
        var client = Minecraft.getInstance();
        return client.player != null && client.getCameraEntity() == client.player
                && player.avatarRenderState != null && player.avatarRenderState.id == client.player.getId()
                && !hands.isScoping;
    }

    @Unique
    private void vaporworks$submitLoweredHand(float dt, PoseStack pose, SubmitNodeCollector collector,
                                             PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                             InteractionHand hand) {
        boolean main = hand == InteractionHand.MAIN_HAND;
        var stack = main ? hands.mainHandItem : hands.offHandItem;
        if (stack == null || PhoneHandRender.hidesItem(hand, stack)) return;
        var handset = PhoneCallView.itemHandset(stack);
        boolean emitter = handset == null && PhoneHandRender.posesEmitter(hand, stack);
        if (handset == null && !emitter) return;

        var mc = Minecraft.getInstance();
        var avatar = player.avatarRenderState;
        var arm = hand.asArm(avatar.mainArm);
        int light = avatar.lightCoords;
        float swing = hand == hands.attackHand ? avatar.swingAnimation : 0;
        float swapScale = main ? hands.mainHandSwapScale : hands.offHandSwapScale;
        float oldHeight = main ? hands.oldMainHandHeight : hands.oldOffHandHeight;
        float height = main ? hands.mainHandHeight : hands.offHandHeight;
        float equip = swapScale * (1 - Mth.lerp(dt, oldHeight, height));
        float direction = arm == HumanoidArm.LEFT ? -1 : 1;
        float stride = (float) Math.sin(Math.sqrt(swing) * Math.PI);
        var motion = emitter ? PhoneTricks.emitterMotion(mc, hand, dt) : PhoneTricks.motion(mc, false, hand, dt);
        boolean unfolded = handset != null && PhoneHandMode.unfolded(handset.model());
        var accessories = emitter ? null : PhoneAccessoryRender.handset(mc.player, handset, unfolded);
        var model = emitter ? CallHandsetVisual.emitterModel(stack) : null;
        pose.pushPose();
        pose.translate(direction * -.025f * stride, -.27f * equip + .042f * stride, -.035f * stride);
        float scale = emitter ? CallHandsetVisual.positionEmitter(pose, arm)
                : CallHandsetVisual.positionHandset(pose, arm, handset, unfolded, true, accessories);
        float grip = motion == null ? 0 : motion.grip();
        float wrist = motion == null ? 0 : motion.wrist();
        if (grip > 0) motion.positionGrip(pose, arm);
        pose.pushPose();
        if (motion != null) motion.moveArm(pose, scale);
        if (emitter) CallHandsetVisual.positionEmitterArm(pose, arm, model, scale, grip, wrist);
        else CallHandsetVisual.positionArm(pose, arm, handset, unfolded, scale, grip, wrist);
        renderPlayerHand(pose, collector, light, arm, player);
        pose.popPose();
        var skin = avatar.skin.body().texturePath();
        if (emitter) CallHandsetVisual.submitEmitter(pose, collector, light, arm, model, motion, skin, scale, false);
        else {
            CallHandsetVisual.submitGripFingers(pose, collector, light, skin, arm, handset, unfolded, grip);
            if (motion != null) motion.moveItem(pose, arm, scale, false);
            CallHandsetVisual.submitLowered(pose, collector, light, handset, unfolded, accessories,
                    PhoneWallMount.torchHand(mc.player) == hand);
        }
        pose.popPose();
    }

    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V", ordinal = 0, shift = At.Shift.AFTER))
    private void vaporworks$liftItem(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                    float dt, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                    float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (!ClientSmoke.drawing() || ClientSmoke.hand() != hand) return;
        var arm = hand.asArm(player.avatarRenderState.mainArm);
        float elapsed = ClientSmoke.ticks() + dt;
        float rise = Math.min(1, elapsed / 8f);
        rise = rise * rise * (3 - 2 * rise);
        float side = arm == HumanoidArm.RIGHT ? -1 : 1;
        var device = ClientMod.device(stack);
        boolean effectStick = device != null && device.model().kind().equals("effect_stick");
        pose.translate((effectStick ? .43f : .46f) * side * rise,
                (effectStick ? .35f : .32f) * rise + (float) Math.sin(elapsed * .18f) * .012f,
                (effectStick ? -.14f : -.18f) * rise);
        pose.rotate(Axis.XP.rotation((effectStick ? -.18f : -.22f) * rise));
    }

    @ModifyExpressionValue(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isEmpty()Z", ordinal = 1))
    private boolean vaporworks$offhandAvailableForMap(boolean empty, PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands) {
        return empty && !(vaporworks$localHands(player, hands) && PhoneCallView.inHand()
                && PhoneHandMode.displayHand() == InteractionHand.OFF_HAND);
    }

    @Inject(method="submitArmWithItem",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;III)V"))
    private void vaporworks$mouth(PlayerRenderState player,FirstPersonHandsAndItemsRenderState hands,float dt,float pitch,InteractionHand hand,float swing,ItemStack stack,float equip,PoseStack pose,SubmitNodeCollector collector,int light,CallbackInfo ci){
        var device=ClientMod.device(stack);
        if(device==null)return;
        boolean hose=device.model().kind().equals("hose");
        float side=(hand==InteractionHand.MAIN_HAND?player.avatarRenderState.mainArm:player.avatarRenderState.mainArm.getOpposite())==net.minecraft.world.entity.HumanoidArm.RIGHT?1:-1;
        if(!ClientSmoke.drawing()||ClientSmoke.hand()!=hand){
            if(hose)HookahHoses.captureMouthpiece(hand,side,pose);
            return;
        }
        float rise=Math.min(1,(ClientSmoke.ticks()+dt)/8f);rise=rise*rise*(3-2*rise);
        if(device.model().kind().equals("effect_stick"))return;
        var rotation=new org.joml.Quaternionf().rotationTo(new org.joml.Vector3f(-.1294095f*side,.9659258f,-.2241439f),new org.joml.Vector3f(-.365f*side,-.021f,.930f).normalize());
        var itemRotation=new org.joml.Quaternionf().slerp(rotation,rise);pose.rotate(itemRotation);
        if(hose)HookahHoses.captureMouthpiece(hand,side,pose);
        pose.pushPose();pose.translate(.0625f*side,-.0625f,-.125f);pose.rotate(new org.joml.Quaternionf(itemRotation).conjugate());pose.translate(0,-.13f,.03f);pose.rotate(Axis.ZP.rotationDegrees(side*(12+10*rise)));pose.rotate(Axis.XP.rotationDegrees(-12-8*rise));pose.scale(.82f,.82f,.82f);pose.translate(.4308f*side,-.6784f,0);
        var renderer=net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(net.minecraft.client.Minecraft.getInstance().player);
        if (renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer<?> avatar) {
            RenderCompat.submitArm(avatar, pose, collector, light, player.avatarRenderState, side > 0);
        }
        pose.popPose();
    }

    @Inject(method = "submitHandsWithItems", at = @At("RETURN"))
    private void vaporworks$callHandset(float delta, PoseStack pose, SubmitNodeCollector collector,
                                       PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, CallbackInfo ci) {
        if (!vaporworks$localHands(player, hands)) return;
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof PhoneGripPreview preview) {
            int light = mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, delta);
            HumanoidArm arm = preview.hand().asArm(player.avatarRenderState.mainArm);
            var handset = preview.handset();
            var accessories = preview.accessories();
            boolean unfolded = preview.unfolded();
            pose.pushPose();
            float scale = CallHandsetVisual.positionHandset(pose, arm, handset, unfolded, false, accessories);
            pose.pushPose();
            CallHandsetVisual.positionArm(pose, arm, handset, unfolded, scale, 0, 0);
            renderPlayerHand(pose, collector, light, arm, player);
            pose.popPose();
            float angle = preview.angle();
            if (angle != 0) pose.rotate(Axis.YP.rotationDegrees(arm == HumanoidArm.LEFT ? angle : -angle));
            CallHandsetVisual.submitLowered(pose, collector, light, handset, unfolded, accessories);
            pose.popPose();
            return;
        }
        var selection = hands.handRenderSelection;
        if (selection != null && selection.renderMainHand) {
            vaporworks$submitLoweredHand(delta, pose, collector, player, hands, InteractionHand.MAIN_HAND);
        }
        if (selection != null && selection.renderOffHand) {
            vaporworks$submitLoweredHand(delta, pose, collector, player, hands, InteractionHand.OFF_HAND);
        }
        if (!PhoneCallView.inHand()) return;
        int light = mc.getEntityRenderDispatcher().getPackedLightCoords(mc.player, delta);
        pose.pushPose();
        float stride = player.avatarRenderState.walkAnimationPos * .6662f;
        float pace = Math.min(1, player.avatarRenderState.walkAnimationSpeed);
        pose.translate(Math.sin(stride) * .014 * pace, -Math.cos(stride * 2) * .012 * pace, 0);
        pose.rotate(Axis.ZP.rotationDegrees((float) Math.sin(stride) * 2 * pace));
        var hand = PhoneHandMode.displayHand();
        HumanoidArm arm = hand.asArm(player.avatarRenderState.mainArm);
        var handset = PhoneCallView.handset(mc.player);
        boolean unfolded = PhoneHandMode.unfolded();
        var accessories = PhoneAccessoryRender.handset(mc.player, handset, unfolded);
        var motion = PhoneTricks.motion(mc, true, hand, delta);
        float scale = CallHandsetVisual.positionHandset(pose, arm, handset, unfolded, false, accessories);
        float grip = motion == null ? 0 : motion.grip();
        if (grip > 0) motion.positionGrip(pose, arm);
        pose.pushPose();
        if (motion != null) motion.moveArm(pose, scale);
        CallHandsetVisual.positionArm(pose, arm, handset, unfolded, scale, grip, motion == null ? 0 : motion.wrist());
        renderPlayerHand(pose, collector, light, arm, player);
        pose.popPose();
        CallHandsetVisual.submitGripFingers(pose, collector, light, player.avatarRenderState.skin.body().texturePath(),
                arm, handset, unfolded, grip);
        if (motion != null) motion.moveItem(pose, arm, scale, false);
        CallHandsetVisual.submit(pose, collector, light, handset, unfolded, accessories);
        pose.popPose();
    }

}
