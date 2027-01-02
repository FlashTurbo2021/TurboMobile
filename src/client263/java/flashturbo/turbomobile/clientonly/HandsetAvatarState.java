package flashturbo.turbomobile.clientonly;

import flashturbo.turbomobile.client.PhoneHandset;
import flashturbo.turbomobile.client.PhoneTricks;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;

/** Render-only state; never changes the player's equipment or inventory. */
public interface HandsetAvatarState {
    PhoneHandset vaporworks$handsetModel();
    float vaporworks$popUp();
    boolean vaporworks$unfolded();
    PhoneAccessoryRender.Visual vaporworks$accessories();
    void vaporworks$setHandsetModel(PhoneHandset model, float popUp, boolean unfolded, PhoneAccessoryRender.Visual accessories);
    InteractionHand vaporworks$handsetHand();
    void vaporworks$setHandsetHand(InteractionHand hand);
    boolean vaporworks$torch();
    void vaporworks$setTorch(boolean torch);
    PhoneHandset vaporworks$mountedHandset();
    void vaporworks$setMountedHandset(PhoneHandset handset);
    InteractionHand vaporworks$drawHand();
    float vaporworks$drawTicks();
    void vaporworks$setDraw(InteractionHand hand, float ticks);
    PhoneTricks.AvatarMotion vaporworks$trick();
    void vaporworks$setTrick(PhoneTricks.AvatarMotion trick);
    boolean vaporworks$hideFirstPersonBodyItems();
    void vaporworks$setHideFirstPersonBodyItems(boolean hide);

    static boolean holdsPhone(AvatarRenderState state) {
        var phone = (HandsetAvatarState) state;
        var hand = phone.vaporworks$handsetHand();
        if (hand == null) return false;
        HumanoidArm holdingArm = hand.asArm(state.mainArm);
        if (phone.vaporworks$drawHand() != null && phone.vaporworks$drawHand().asArm(state.mainArm) == holdingArm)
            return false;
        if (state.currentSwing != null && state.currentSwing.hand().asArm(state.mainArm) == holdingArm)
            return false;
        if (!state.isUsingItem) return true;
        var activeArm = state.useItemHand.asArm(state.mainArm);
        return activeArm != holdingArm && !state.getArmPose(activeArm).isTwoHanded();
    }
}
