package flashturbo.turbomobile.clientonly.mixin;

import flashturbo.turbomobile.client.PhoneHandset;
import flashturbo.turbomobile.client.PhoneTricks;
import flashturbo.turbomobile.clientonly.HandsetAvatarState;
import flashturbo.turbomobile.clientonly.PhoneAccessoryRender;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.world.InteractionHand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(AvatarRenderState.class)
abstract class HandsetStateMixin implements HandsetAvatarState {
    @Unique private InteractionHand vaporworks$handsetHand;
    @Unique private InteractionHand vaporworks$drawHand;
    @Unique private float vaporworks$drawTicks;
    @Unique private PhoneTricks.AvatarMotion vaporworks$trick;
    @Unique private boolean vaporworks$torch;
    @Unique private boolean vaporworks$hideFirstPersonBodyItems;

    @Override public boolean vaporworks$hideFirstPersonBodyItems() { return vaporworks$hideFirstPersonBodyItems; }
    @Override public void vaporworks$setHideFirstPersonBodyItems(boolean hide) { vaporworks$hideFirstPersonBodyItems = hide; }

    @Override public PhoneTricks.AvatarMotion vaporworks$trick() { return vaporworks$trick; }
    @Override public void vaporworks$setTrick(PhoneTricks.AvatarMotion trick) { vaporworks$trick = trick; }

    @Override public InteractionHand vaporworks$drawHand() { return vaporworks$drawHand; }
    @Override public float vaporworks$drawTicks() { return vaporworks$drawTicks; }
    @Override public void vaporworks$setDraw(InteractionHand hand, float ticks) {
        vaporworks$drawHand = hand;
        vaporworks$drawTicks = ticks;
    }
    @Unique private PhoneHandset vaporworks$handsetModel;
    @Unique private PhoneHandset vaporworks$mountedHandset;
    @Unique private float vaporworks$popUp;
    @Unique private boolean vaporworks$unfolded;
    @Unique private PhoneAccessoryRender.Visual vaporworks$accessories;

    @Override public PhoneHandset vaporworks$handsetModel() { return vaporworks$handsetModel; }
    @Override public float vaporworks$popUp() { return vaporworks$popUp; }
    @Override public boolean vaporworks$unfolded() { return vaporworks$unfolded; }
    @Override public PhoneAccessoryRender.Visual vaporworks$accessories() { return vaporworks$accessories; }
    @Override public void vaporworks$setHandsetModel(PhoneHandset model, float popUp, boolean unfolded, PhoneAccessoryRender.Visual accessories) {
        vaporworks$handsetModel = model;
        vaporworks$popUp = popUp;
        vaporworks$unfolded = unfolded;
        vaporworks$accessories = accessories;
    }

    @Override public InteractionHand vaporworks$handsetHand() { return vaporworks$handsetHand; }
    @Override public void vaporworks$setHandsetHand(InteractionHand hand) { vaporworks$handsetHand = hand; }
    @Override public boolean vaporworks$torch() { return vaporworks$torch; }
    @Override public void vaporworks$setTorch(boolean torch) { vaporworks$torch = torch; }
    @Override public PhoneHandset vaporworks$mountedHandset() { return vaporworks$mountedHandset; }
    @Override public void vaporworks$setMountedHandset(PhoneHandset handset) { vaporworks$mountedHandset = handset; }
}
