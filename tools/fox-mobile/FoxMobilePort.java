import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Packages the authorized Fox Mobile 1.7.9 client and maps the APIs changed in 26.4. */
public final class FoxMobilePort implements Opcodes {
    private static final String FOX = "dev/yukiinotenshi/simplephonepromax/";
    private static final String MC = "net/minecraft/";
    private static final String GUI = MC + "client/gui/";
    private static final String SCREEN = GUI + "screens/Screen";
    private static final String WIDGET = GUI + "components/AbstractWidget";
    private static final String BUTTON = GUI + "components/Button";
    private static final String TEXTURES = MC + "client/renderer/texture/";
    private static final String TEXTURE_MANAGER = TEXTURES + "TextureManager";
    private static final String TEXTURE_HANDLE = TEXTURES + "TextureHandle";
    private static final String ID = "L" + MC + "resources/Identifier;";
    private static final String GRAPHICS = GUI + "GuiGraphicsExtractor";
    private static final String OLD_RENDER = "(L" + GRAPHICS + ";IIF)V";
    private static final String RENDER = "(L" + GRAPHICS + ";)V";
    private static final String OLD_PIPELINE = "com/mojang/renderpearl/api/pipeline/RenderPipeline";
    private static final String GUI_PIPELINE = GUI + "GuiPipeline";
    private static final String DELTA_TRACKER = MC + "client/DeltaTracker";
    private static final String HUD_ELEMENT = "()Lnet/fabricmc/fabric/api/client/rendering/v1/hud/HudElement;";
    private static final String HUD_BRIDGE = "turboMobile$extractHud";
    private static final String GUI_COMPAT = "flashturbo/turbomobile/platform/GuiCompat";
    private static final String FOX_COMPAT = "flashturbo/turbomobile/platform/fox/";
    private static final String AVATAR_TEXTURE = FOX_COMPAT + "FoxAvatarTexture";
    private static final String SOUND = MC + "client/resources/sounds/SimpleSoundInstance";
    private static final String INIT = "flashturbo.turbomobile.clientonly.fox.";
    private static final String MIXINS = "svc-fox-mobile.mixins.json";
    private static final Set<String> PORT_CHANGES =
            Set.of("screens", "widget overrides", "widget calls", "pipelines", "blits", "keys", "avatar textures",
                    "sounds", "operator permissions", "HUD");

    public static void main(String[] args) throws IOException {
        if (args.length != 3 || !Set.of("26.3", "26.4", "26.4.1").contains(args[2])) {
            throw new IllegalArgumentException("Expected ORIGINAL_JAR OUTPUT_JAR TARGET_MINECRAFT");
        }
        Path output = Path.of(args[1]);
        boolean port = !args[2].equals("26.3");
        var changes = new HashSet<String>();
        Files.createDirectories(output.toAbsolutePath().getParent());
        Path temp = Files.createTempFile(output.toAbsolutePath().getParent(), "fox-mobile-", ".jar");
        try {
            try (var source = new ZipFile(args[0]); var result = new ZipOutputStream(Files.newOutputStream(temp))) {
                var metadata = json(source, "fabric.mod.json");
                var dependencies = metadata.getAsJsonObject("depends");
                if (!metadata.get("id").getAsString().equals("svc-fox-mobile")
                        || !metadata.get("version").getAsString().equals("1.7.9")
                        || !dependencies.get("minecraft").getAsString().equals("~26.3")
                        || dependencies.get("voicechat") == null
                        || source.getEntry("LICENSE_svc-fox-mobile") == null) {
                    throw new IllegalArgumentException("Expected the original Fox Mobile 1.7.9 client for Minecraft 26.3");
                }
                var entrypoints = metadata.getAsJsonObject("entrypoints");
                var initializer = new JsonArray();
                initializer.add(INIT + "FoxInitializer");
                entrypoints.add("main", initializer);
                entrypoints.add("client", initializer);
                metadata.addProperty("environment", "client");
                var suggests = metadata.getAsJsonObject("suggests");
                if (suggests == null) {
                    suggests = new JsonObject();
                    metadata.add("suggests", suggests);
                }
                suggests.add("voicechat", dependencies.remove("voicechat"));
                if (port) dependencies.addProperty("minecraft", ">=26.4 <=26.4.1");

                var mixins = json(source, MIXINS);
                mixins.addProperty("plugin", INIT + "FoxMixinPlugin");
                var entries = source.entries();
                while (entries.hasMoreElements()) {
                    var entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    String name = entry.getName();
                    byte[] data = switch (name) {
                        case "fabric.mod.json" -> metadata.toString().getBytes(StandardCharsets.UTF_8);
                        case MIXINS -> mixins.toString().getBytes(StandardCharsets.UTF_8);
                        default -> read(source, entry);
                    };
                    if (port && name.endsWith(".class") && (name.startsWith(FOX + "gui/")
                            || name.startsWith(FOX + "sound/") || name.equals(FOX + "phone/PlayerAvatarCache.class")
                            || name.equals(FOX + "network/FabricLocalOperator.class")
                            || name.equals(FOX + "SimpleVoiceCallClient.class"))) {
                        data = adapt(data, changes);
                    }
                    var embedded = new ZipEntry(name);
                    embedded.setTime(0);
                    result.putNextEntry(embedded);
                    result.write(data);
                    result.closeEntry();
                }
                if (port && !changes.equals(PORT_CHANGES)) {
                    var missing = new HashSet<>(PORT_CHANGES);
                    missing.removeAll(changes);
                    throw new IllegalStateException("Missing expected Fox Mobile API calls: " + missing);
                }
            }
            Files.move(temp, output, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static JsonObject json(ZipFile jar, String name) throws IOException {
        return JsonParser.parseString(new String(read(jar, jar.getEntry(name)), StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static byte[] read(ZipFile jar, ZipEntry entry) throws IOException {
        try (var reader = jar.getInputStream(entry)) {
            return reader.readAllBytes();
        }
    }

    private static byte[] adapt(byte[] data, Set<String> changes) {
        var reader = new ClassReader(data);
        var writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        String superClass = reader.getSuperName();
        boolean screen = SCREEN.equals(superClass);
        boolean avatar = reader.getClassName().equals(FOX + "phone/PlayerAvatarCache");
        var visitor = new ClassVisitor(ASM9, writer) {
            private boolean changed;
            private Handle hud;

            @Override
            public void visit(int version, int access, String name, String signature, String parent, String[] interfaces) {
                if (screen) {
                    parent = GUI_COMPAT + "$ScreenBase";
                    changes.add("screens");
                    changed = true;
                }
                super.visit(version, access, name, signature, parent, interfaces);
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                // Vanilla now supplies mouse coordinates and frame time through the extractor.
                if (desc.equals(OLD_RENDER) && Set.of("extractWidgetRenderState", "extractContents").contains(name)) {
                    var bridge = writer.visitMethod(ACC_PROTECTED | ACC_SYNTHETIC, name, RENDER, null, null);
                    bridge.visitCode();
                    bridge.visitVarInsn(ALOAD, 0);
                    bridge.visitVarInsn(ALOAD, 1);
                    loadGraphicsValue(bridge, "mouseX", "()I");
                    loadGraphicsValue(bridge, "mouseY", "()I");
                    loadGraphicsValue(bridge, "partialTicks", "()F");
                    bridge.visitMethodInsn(INVOKEVIRTUAL, reader.getClassName(), name, OLD_RENDER, false);
                    bridge.visitInsn(RETURN);
                    bridge.visitMaxs(0, 0);
                    bridge.visitEnd();
                    changes.add("widget overrides");
                    changed = true;
                }
                return new MethodVisitor(ASM9, super.visitMethod(access, name, desc, signature, exceptions)) {
                    @Override
                    public void visitFieldInsn(int opcode, String owner, String field, String type) {
                        if (owner.equals(MC + "client/renderer/RenderPipelines") && field.equals("GUI_TEXTURED")) {
                            owner = GUI_PIPELINE;
                            field = "TEXTURED";
                            type = "L" + owner + ";";
                            changes.add("pipelines");
                            changed = true;
                        } else if (owner.equals(MC + "commands/Commands") && field.equals("LEVEL_OWNERS")) {
                            owner = MC + "commands/CommandPermissionLevels";
                            changes.add("operator permissions");
                            changed = true;
                        }
                        super.visitFieldInsn(opcode, owner, field, type);
                    }

                    @Override
                    public void visitMethodInsn(int opcode, String owner, String method, String desc, boolean itf) {
                        if (screen && opcode == INVOKESPECIAL && owner.equals(SCREEN)) {
                            super.visitMethodInsn(opcode, GUI_COMPAT + "$ScreenBase", method, desc, false);
                        } else if (owner.equals(GRAPHICS) && desc.contains("L" + GUI_PIPELINE + ";")) {
                            changes.add("blits");
                            changed = true;
                            super.visitMethodInsn(opcode, owner, method, desc, itf);
                        } else if ((owner.equals(WIDGET) || owner.equals(BUTTON))
                                && method.equals("extractRenderState") && desc.equals(OLD_RENDER)) {
                            changes.add("widget calls");
                            changed = true;
                            super.visitMethodInsn(INVOKESTATIC, GUI_COMPAT, "extract",
                                    "(L" + GUI + "components/Renderable;" + OLD_RENDER.substring(1), false);
                        } else if (owner.equals(MC + "client/input/KeyEvent") && method.equals("<init>") && desc.equals("(III)V")) {
                            changes.add("keys");
                            changed = true;
                            super.visitInsn(ICONST_0);
                            super.visitMethodInsn(opcode, owner, method, "(IIIZ)V", itf);
                        } else if (owner.equals(SOUND) && method.equals("forUI") && desc.startsWith("(Lnet/minecraft/sounds/SoundEvent;")) {
                            changes.add("sounds");
                            changed = true;
                            super.visitMethodInsn(INVOKESTATIC, FOX_COMPAT + "FoxSound", method, desc, false);
                        } else if (avatar && owner.equals(TEXTURE_MANAGER) && Set.of("getTexture", "register", "release").contains(method)) {
                            changes.add("avatar textures");
                            changed = true;
                            if (method.equals("register")) {
                                desc = desc.replace("L" + TEXTURE_HANDLE + ";", "L" + AVATAR_TEXTURE + ";");
                            }
                            super.visitMethodInsn(INVOKESTATIC, AVATAR_TEXTURE, method,
                                    "(L" + TEXTURE_MANAGER + ";" + desc.substring(1), false);
                        } else {
                            super.visitMethodInsn(opcode, owner, method, desc, itf);
                        }
                    }

                    @Override
                    public void visitInvokeDynamicInsn(String name, String desc, Handle bootstrap, Object... args) {
                        if (desc.equals(HUD_ELEMENT) && name.equals("extractRenderState")) {
                            hud = (Handle) args[1];
                            var method = Type.getMethodType(RENDER);
                            args = new Object[]{method,
                                    new Handle(H_INVOKESTATIC, reader.getClassName(), HUD_BRIDGE, RENDER, false), method};
                            changes.add("HUD");
                            changed = true;
                        }
                        super.visitInvokeDynamicInsn(name, desc, bootstrap, args);
                    }
                };
            }

            @Override
            public void visitEnd() {
                if (hud != null) {
                    var bridge = writer.visitMethod(ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, HUD_BRIDGE, RENDER, null, null);
                    bridge.visitCode();
                    bridge.visitVarInsn(ALOAD, 0);
                    bridge.visitVarInsn(ALOAD, 0);
                    bridge.visitMethodInsn(INVOKEVIRTUAL, GRAPHICS, "deltaTracker", "()L" + DELTA_TRACKER + ";", false);
                    bridge.visitMethodInsn(INVOKESTATIC, hud.getOwner(), hud.getName(), hud.getDesc(), false);
                    bridge.visitInsn(RETURN);
                    bridge.visitMaxs(0, 0);
                    bridge.visitEnd();
                }
                super.visitEnd();
            }
        };
        var mappings = new HashMap<String, String>();
        mappings.put(OLD_PIPELINE, GUI_PIPELINE);
        if (avatar) {
            mappings.put(TEXTURES + "AbstractTexture", TEXTURE_HANDLE);
            mappings.put(TEXTURES + "DynamicTexture", AVATAR_TEXTURE);
        }
        reader.accept(new ClassRemapper(visitor, new SimpleRemapper(ASM9, mappings)), 0);
        return visitor.changed ? writer.toByteArray() : data;
    }

    private static void loadGraphicsValue(MethodVisitor bridge, String name, String desc) {
        bridge.visitVarInsn(ALOAD, 1);
        bridge.visitMethodInsn(INVOKEVIRTUAL, GRAPHICS, name, desc, false);
    }
}
