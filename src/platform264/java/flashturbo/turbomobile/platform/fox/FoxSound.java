package flashturbo.turbomobile.platform.fox;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;

public final class FoxSound {
    private FoxSound() {}

    public static SimpleSoundInstance forUI(SoundEvent sound, float pitch, float volume) {
        return SimpleSoundInstance.forUI(Holder.direct(sound), pitch, volume);
    }
}
