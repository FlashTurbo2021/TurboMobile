package flashturbo.turbomobile.platform.fox;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** Bridges Fox's avatar cache to the texture providers introduced in 26.4. */
public final class FoxAvatarTexture implements TextureHandle {
    private static final Map<Identifier, FoxAvatarTexture> AVATARS = new HashMap<>();
    private static final Map<TextureHandle, FoxAvatarTexture> PLAYER_SKINS = new IdentityHashMap<>();

    private final TextureResources resources;
    private final NativeImage pixels;
    private final boolean ownsResources;

    public FoxAvatarTexture(Supplier<String> label, NativeImage image) {
        this(TextureResources.from2dImage(label, image), image, true);
    }

    private FoxAvatarTexture(TextureResources resources, NativeImage image, boolean ownsResources) {
        this.resources = resources;
        this.pixels = image;
        this.ownsResources = ownsResources;
    }

    public static void register(TextureManager manager, Identifier id, FoxAvatarTexture texture) {
        manager.registerProvider(id, new ExternalTextureProvider(texture, texture.resources::dumpContents));
        var previous = AVATARS.put(id, texture);
        if (previous != null && previous != texture) previous.close();
    }

    public static TextureHandle getTexture(TextureManager manager, Identifier id) {
        var texture = manager.getTexture(id);
        var skin = PLAYER_SKINS.get(texture);
        return skin == null ? texture : skin;
    }

    public static void release(TextureManager manager, Identifier id) {
        var avatar = AVATARS.remove(id);
        try {
            manager.release(id);
        } finally {
            if (avatar != null) avatar.close();
        }
    }

    // The skin downloader closes its source image after upload. Fox uses the pixels for contacts.
    public static void rememberSkin(TextureResources texture, NativeImage image) {
        int height = image.getHeight();
        if (image.getWidth() != 64 || (height != 64 && height != 32)) return;
        var copy = new NativeImage(image.format(), 64, height, false);
        copy.copyFrom(image);
        PLAYER_SKINS.put(texture, new FoxAvatarTexture(texture, copy, false));
    }

    public static void forgetSkin(TextureResources texture) {
        var skin = PLAYER_SKINS.remove(texture);
        if (skin != null) skin.close();
    }

    public NativeImage getPixels() { return pixels; }

    public void close() {
        if (pixels.isClosed()) return;
        pixels.close();
        if (ownsResources) resources.close();
    }

    @Override public GpuTextureView textureView() { return resources.textureView(); }
    @Override public GpuSampler sampler() { return resources.sampler(); }
}
