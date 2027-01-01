package com.createfly.vaporworks.clientonly.mixin;

import com.createfly.vaporworks.client.PhoneCallView;
import com.createfly.vaporworks.client.PhoneGripPreview;
import com.createfly.vaporworks.client.PhoneHandMode;
import com.createfly.vaporworks.client.PhoneTricks;
import com.createfly.vaporworks.client.PhoneWallMount;
import com.createfly.vaporworks.clientonly.CallHandsetVisual;
import com.createfly.vaporworks.clientonly.ClientMod;
import com.createfly.vaporworks.clientonly.ClientSmoke;
import com.createfly.vaporworks.clientonly.HookahHoses;
import com.createfly.vaporworks.clientonly.PhoneAccessoryRender;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FirstPersonHandsAndItemsRenderer.class)
public abstract class HandMixin {
    @Shadow
    private void renderPlayerHand(PoseStack pose, SubmitNodeCollector collector, int light,
                                  HumanoidArm arm, PlayerRenderState player) {}

    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void vaporworks$raise(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                 float dt, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                 float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof PhoneGripPreview) {
            ci.cancel();
            return;
        }
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND
                ? player.avatarRenderState.mainArm : player.avatarRenderState.mainArm.getOpposite();
        if (PhoneCallView.hideHeldItem(hand, stack)) {
            ci.cancel();
            return;
        }
        var handset = PhoneCallView.itemHandset(stack);
        boolean emitter = handset == null && mc.player != null && !mc.player.isUsingItem()
                && !(ClientSmoke.drawing() && ClientSmoke.hand() == hand) && PhoneTricks.isEmitter(stack);
        if (handset != null || emitter) {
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
            var skin = player.avatarRenderState.skin.body().texturePath();
            if (emitter) CallHandsetVisual.submitEmitter(pose, collector, light, arm, model, motion, skin, scale, false);
            else {
                CallHandsetVisual.submitGripFingers(pose, collector, light, skin, arm, handset, unfolded, grip);
                if (motion != null) motion.moveItem(pose, arm, scale, false);
                CallHandsetVisual.submitLowered(pose, collector, light, handset, unfolded, accessories,
                        PhoneWallMount.torchHand(mc.player) == hand);
            }
            pose.popPose();
            ci.cancel();
            return;
        }

        pose.pushPose();
        if (!ClientSmoke.drawing() || ClientSmoke.hand() != hand) return;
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
        if(renderer instanceof net.minecraft.client.renderer.entity.player.AvatarRenderer avatar){if(side>0)avatar.renderRightHand(pose,collector,light,player.avatarRenderState.skin.body().texturePath(),player.avatarRenderState.showRightSleeve);else avatar.renderLeftHand(pose,collector,light,player.avatarRenderState.skin.body().texturePath(),player.avatarRenderState.showLeftSleeve);}pose.popPose();
    }

    @Inject(method = "submitHandsWithItems", at = @At("RETURN"))
    private void vaporworks$callHandset(float delta, PoseStack pose, SubmitNodeCollector collector,
                                       PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof PhoneGripPreview preview && mc.player != null) {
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

    @Inject(method = "submitArmWithItem", at = @At("RETURN"))
    private void vaporworks$restore(PlayerRenderState player, FirstPersonHandsAndItemsRenderState hands,
                                    float dt, float pitch, InteractionHand hand, float swing, ItemStack stack,
                                    float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        pose.popPose();
    }
}
