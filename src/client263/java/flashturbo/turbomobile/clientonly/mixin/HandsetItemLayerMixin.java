package flashturbo.turbomobile.clientonly.mixin;

import flashturbo.turbomobile.client.PhoneCallView;
import flashturbo.turbomobile.client.PhoneHandMode;
import flashturbo.turbomobile.client.PhoneTricks;
import flashturbo.turbomobile.client.PhoneWallMount;
import flashturbo.turbomobile.clientonly.CallHandsetVisual;
import flashturbo.turbomobile.clientonly.HandsetAvatarState;
import flashturbo.turbomobile.clientonly.PhoneAccessoryRender;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.PlayerItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PlayerItemInHandLayer.class)
abstract class HandsetItemLayerMixin extends ItemInHandLayer<AvatarRenderState, PlayerModel> {
    protected HandsetItemLayerMixin(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
        super(parent);
    }

    @Inject(method = "submitArmWithItem(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;"
            + "Lnet/minecraft/client/renderer/item/ItemStackRenderState;Lnet/minecraft/world/item/ItemStack;"
            + "Lnet/minecraft/world/entity/HumanoidArm;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V", at = @At("HEAD"), cancellable = true)
    private void vaporworks$holdPhone(AvatarRenderState state, ItemStackRenderState itemState, ItemStack stack,
            HumanoidArm arm, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        var handset = (HandsetAvatarState) state;
        if (handset.vaporworks$hideFirstPersonBodyItems() || PhoneWallMount.hidesItem(handset.vaporworks$mountedHandset(), stack)) {
            ci.cancel();
            return;
        }
        var trick = handset.vaporworks$trick();
        var motion = trick != null && trick.hand().asArm(state.mainArm) == arm ? trick.motion() : null;
        var hand = handset.vaporworks$handsetHand();
        if (hand == null) {
            if (motion != null) {
                var model = PhoneCallView.itemHandset(stack);
                boolean emitter = model == null && PhoneTricks.isEmitter(stack);
                if (model != null || emitter) {
                    pose.pushPose();
                    getParentModel().translateToHand(state, arm, pose);
                    var skin = state.skin.body().texturePath();
                    if (emitter) CallHandsetVisual.submitEmitterInHand(pose, collector, light, arm, stack, motion, skin);
                    else {
                        boolean unfolded = PhoneHandMode.unfolded(model.model());
                        var accessories = PhoneAccessoryRender.handset(Minecraft.getInstance().player, model, unfolded);
                        CallHandsetVisual.submitInHand(pose, collector, light, arm, model, 0, unfolded, accessories, motion, skin);
                    }
                    pose.popPose();
                    ci.cancel();
                }
            }
            return;
        }
        if (arm == hand.asArm(state.mainArm) && HandsetAvatarState.holdsPhone(state)) {
            pose.pushPose();
            getParentModel().translateToHand(state, arm, pose);
            if (handset.vaporworks$torch() && motion == null) {
                CallHandsetVisual.submitTorchInHand(pose, collector, light, handset.vaporworks$handsetModel(),
                        handset.vaporworks$unfolded(), handset.vaporworks$accessories());
            } else {
                CallHandsetVisual.submitInHand(pose, collector, light, arm, handset.vaporworks$handsetModel(),
                        handset.vaporworks$popUp(), handset.vaporworks$unfolded(), handset.vaporworks$accessories(), motion,
                        state.skin.body().texturePath());
            }
            pose.popPose();
            ci.cancel();
        } else if (PhoneCallView.isPhoneItem(stack)) {
            var local = Minecraft.getInstance().player;
            if (local == null || state.id != local.getId() || !PhoneHandMode.usingHeldPhone()) ci.cancel();
        }
    }
}
