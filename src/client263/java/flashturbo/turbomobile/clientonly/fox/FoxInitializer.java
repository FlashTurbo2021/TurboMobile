package flashturbo.turbomobile.clientonly.fox;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public final class FoxInitializer implements ModInitializer, ClientModInitializer {
    private static final String FOX_PACKAGE = "dev.yukiinotenshi.simplephonepromax.";

    @Override public void onInitialize() {
        if (FabricLoader.getInstance().isModLoaded("voicechat")) {
            entrypoint("network.FabricLocalOperator", ModInitializer.class).onInitialize();
        }
    }

    @Override public void onInitializeClient() {
        if (FabricLoader.getInstance().isModLoaded("voicechat")) {
            entrypoint("SimpleVoiceCallClient", ClientModInitializer.class).onInitializeClient();
        }
    }

    private static <T> T entrypoint(String name, Class<T> type) {
        try {
            return Class.forName(FOX_PACKAGE + name).asSubclass(type).getConstructor().newInstance();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot initialize Fox Mobile " + name, error);
        }
    }
}
