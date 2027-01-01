package flashturbo.turbomobile.client;

import com.mojang.blaze3d.platform.NativeImage;
import flashturbo.turbomobile.clientonly.ClientMod;
import java.io.IOException;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.resources.Identifier;

final class FoxMobileApp {
    static final String ID = "foxmobile";
    private static final String MOD_ID = "svc-fox-mobile";
    private static final Identifier ICON = Identifier.fromNamespaceAndPath(MOD_ID, "icon.png");
    private static final Identifier BUNDLED_ICON = Identifier.fromNamespaceAndPath("vaporworks", "textures/gui/phone/fox_mobile.png");
    private static final Identifier TILE = Identifier.fromNamespaceAndPath("vaporworks", "phone_icons/fox_mobile");
    private static final Identifier TILE_MASK = Identifier.fromNamespaceAndPath(
            "vaporworks", "textures/gui/phone/packs/oneui/phone.png");
    private static final int TILE_SIZE = 256;
    private static final int TILE_INSET = 16;
    private static final int LOGO_SIZE = 225;
    private static final String PACKAGE = "dev.yukiinotenshi.simplephonepromax.";
    private static boolean tileLoaded;

    static boolean installed() {
        return FabricLoader.getInstance().isModLoaded(MOD_ID);
    }

    static String version() {
        return FabricLoader.getInstance().getModContainer(MOD_ID)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    static String launchError() {
        if (!installed()) return "Установи Fox Mobile для своей версии Minecraft";
        if (!FabricLoader.getInstance().isModLoaded("voicechat")) return "Установи Simple Voice Chat для Fox Mobile";
        return "Не удалось открыть Fox Mobile " + version();
    }

    static boolean owns(Screen screen) {
        return screen != null && screen.getClass().getName().startsWith(PACKAGE + "gui.");
    }

    static Identifier tile() {
        if (tileLoaded) return TILE;
        Minecraft minecraft = Minecraft.getInstance();
        var resources = minecraft.getResourceManager();
        try (var iconFile = resources.open(resources.getResource(ICON).isPresent() ? ICON : BUNDLED_ICON);
             var maskFile = resources.open(TILE_MASK);
             var logo = NativeImage.read(iconFile);
             var mask = NativeImage.read(maskFile)) {
            var tile = new NativeImage(TILE_SIZE, TILE_SIZE, true);
            for (int y = TILE_INSET; y < TILE_INSET + LOGO_SIZE; y++) {
                int logoY = (y - TILE_INSET) * logo.getHeight() / LOGO_SIZE;
                int maskY = y * mask.getHeight() / TILE_SIZE;
                for (int x = TILE_INSET; x < TILE_INSET + LOGO_SIZE; x++) {
                    int logoX = (x - TILE_INSET) * logo.getWidth() / LOGO_SIZE;
                    int maskX = x * mask.getWidth() / TILE_SIZE;
                    int pixel = logo.getPixel(logoX, logoY);
                    int alpha = (pixel >>> 24) * (mask.getPixel(maskX, maskY) >>> 24) / 255;
                    tile.setPixel(x, y, (alpha << 24) | (pixel & 0xffffff));
                }
            }
            new PhoneSmoothTexture("Fox Mobile launcher icon", tile).register(TILE);
            tileLoaded = true;
            return TILE;
        } catch (IOException error) {
            return null;
        }
    }

    static boolean open(Minecraft minecraft) {
        if (!installed() || !FabricLoader.getInstance().isModLoaded("voicechat")) return false;
        try {
            try {
                Class.forName(PACKAGE + "phone.PhoneClientActions")
                        .getMethod("openPhone", Minecraft.class, boolean.class)
                        .invoke(null, minecraft, false);
            } catch (ClassNotFoundException | NoSuchMethodException olderRelease) {
                var screen = Class.forName(PACKAGE + "gui.PhoneMainScreen").asSubclass(Screen.class);
                minecraft.gui.setScreen(screen.getConstructor().newInstance());
            }
            return owns(minecraft.gui.screen());
        } catch (ReflectiveOperationException | LinkageError | RuntimeException error) {
            ClientMod.LOG.warn("Cannot open Fox Mobile", error);
            return false;
        }
    }

    private FoxMobileApp() {}
}
