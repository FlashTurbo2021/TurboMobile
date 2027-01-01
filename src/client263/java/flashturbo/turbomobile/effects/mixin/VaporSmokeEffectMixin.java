package flashturbo.turbomobile.effects.mixin;

import flashturbo.turbomobile.clientonly.Catalog;
import flashturbo.turbomobile.effects.ClientUse;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Only completed local puffs affect dependence; remote smoke stays cosmetic. */
@Pseudo
@Mixin(targets="flashturbo.turbomobile.clientonly.ClientSmoke",remap=false)
public abstract class VaporSmokeEffectMixin {
    @Inject(method="remote",at=@At("HEAD"),remap=false)
    private static void vaporfx$empty_vesselRemote(com.google.gson.JsonObject event,CallbackInfo ci) {
        flashturbo.turbomobile.effects.VisualSync.remote(event);
    }
    @Shadow private static Catalog.Device own;
    @Shadow private static int held;
    @Inject(method="finish",at=@At("HEAD"),remap=false)
    private static void vaporfx$rolledEffect(Minecraft mc,boolean puff,CallbackInfo ci) {
        if(puff && held>=12 && own!=null) {
            if(own.model().id().equals("effect_stick_003"))ClientUse.applyRolledCigarette(held);
            else { flashturbo.turbomobile.effects.VisualEffectsClient.state.consumePuff(held);
                flashturbo.turbomobile.effects.VisualEffectsClient.save(); }
        }
    }
}
