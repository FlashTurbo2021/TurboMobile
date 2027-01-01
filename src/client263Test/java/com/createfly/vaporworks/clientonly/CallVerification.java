package com.createfly.vaporworks.clientonly;
import com.createfly.vaporworks.PhoneData;
import com.createfly.vaporworks.client.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.nio.file.*;
import java.util.*;

/** Two actual clients, signed relay, and a separate SVC server; no fabricated player or voice API. */
public final class CallVerification implements ClientModInitializer {
    private final boolean legacy=Boolean.getBoolean("vaporworks.verify.legacyCalls");
    private int mediaStep,receivedMedia;
    private long recordAt;
    private boolean openedMedia,playingVideo;
    private int turnTicks, cameraSamples;
    private Vec3 firstCameraOffset, previousCameraOffset;
    private double cameraJump;
    private boolean checkedTurns, openedHandCall, verifiedGroup;
    private int ticks,phase;private long started,redialAfter;private boolean done;private Path result;
    private final boolean caller=System.getProperty("vaporworks.verify.call","").equals("CallAlice");
    private static final Path SHARED=Path.of(System.getProperty("vaporworks.verify.callDirectory","/mnt/Downloads/Downloads/vaporworks/build/client-26.3/call-check"));
    private static String capture;
    public void onInitializeClient(){ClientTickEvents.END_CLIENT_TICK.register(this::tick);}
    public static void captureFrame(){if(capture==null)return;var mc=Minecraft.getInstance();net.minecraft.client.Screenshot.grab(mc.gameDirectory,capture,mc.gameRenderer.mainRenderTarget(),1,c->{});capture=null;}
    private void check(boolean ok,String reason){if(!ok)throw new AssertionError(reason);ClientMod.LOG.info("CALL CHECK: {}",reason);}
    private void press(Minecraft mc,String text){for(var w:((Screen)mc.gui.screen()).children())if(w instanceof net.minecraft.client.gui.components.AbstractButton b&&b.getMessage().getString().equals(text)){b.onPress(null);return;}throw new AssertionError("Missing button "+text);}
    private static Object value(Class<?> type, Object owner, String name) throws ReflectiveOperationException {
        var field = type.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    private void checkVideoCall(Minecraft mc) throws Exception {
        if (!checkedTurns) {
            if (!caller && Files.exists(SHARED.resolve("alice-camera-ready")) && turnTicks < 64) {
                turnTicks++;
                if (turnTicks <= 32) mc.player.setYRot((turnTicks / 6 % 2 == 0) ? -55 : 75);
                else mc.player.setYRot(125);
            }
            if (caller && !sampleNearbyCamera(mc)) return;
            if (!caller && turnTicks < 64) return;
            checkedTurns = true;
            Files.writeString(SHARED.resolve(caller ? "alice-video" : "bob-video"), "ok");
            capture = "call-video-handset.png";
        }
        if (!caller) return;
        if (!Files.exists(SHARED.resolve("bob-video"))) return;
        if (!openedHandCall) {
            if (Boolean.getBoolean("vaporworks.verify.relayedCall")
                    && (value(PhoneCallView.class, null, "remoteFrame") == null || !PhoneCallView.screenReady())) return;
            if (Boolean.getBoolean("vaporworks.verify.relayedCall")) check(true, "Distant peer's relayed video is rendered");
            var key = (KeyMapping) value(PhoneCallView.class, null, "openCall");
            KeyMapping.click(key.getDefaultKey());
            openedHandCall = true;
            return;
        }
        if (!(mc.gui.screen() instanceof PhoneScreen screen) || !PhoneHandDisplay.active() || !PhoneCallView.screenReady())
            return;
        var method = PhoneScreen.class.getDeclaredMethod("opening");
        method.setAccessible(true);
        if (((Number) method.invoke(screen)).doubleValue() < .99) return;
        if (capture != null) return;
        if (!Files.exists(SHARED.resolve("held-call-captured"))) {
            capture = "call-hangup-gui.png";
            Files.writeString(SHARED.resolve("held-call-captured"), "ok");
            return;
        }
        clickHangup(mc, screen);
        check(PhoneClient.comms.state.phase().equals("idle") && mc.gui.screen() == null
                        && (!mc.isWindowActive() || mc.mouseHandler.isMouseGrabbed()),
                "Clicking End Call on the 3D handset stops the call and restores camera mouse control");
        redialAfter = System.currentTimeMillis() + 5500;
        phase = 6;
    }

    private boolean sampleNearbyCamera(Minecraft mc) throws Exception {
        var peer = VoiceBridgeCalls.videoPeer();
        if (peer == null || !VoiceBridgeCalls.peerCamera() || !PhoneCallView.screenReady()) return false;
        var player = mc.level.getPlayerByUUID(peer);
        if (player == null) return false;
        var camera = value(PhoneCallView.class, null, "CAMERA");
        var lens = value(camera.getClass(), camera, "nearbyLens");
        if (lens == null) return false;
        var pos = lens.getClass().getDeclaredMethod("position");
        pos.setAccessible(true);
        Vec3 offset = ((Vec3) pos.invoke(lens)).subtract(player.position());
        if (firstCameraOffset == null) {
            firstCameraOffset = offset;
            Files.writeString(SHARED.resolve("alice-camera-ready"), "ok");
        }
        if (previousCameraOffset != null) cameraJump = Math.max(cameraJump, previousCameraOffset.distanceTo(offset));
        previousCameraOffset = offset;
        if (++cameraSamples < 30 || offset.distanceTo(firstCameraOffset) < .7) return false;
        check(cameraJump < 1.65, "Rapid turns move the real selfie view without a camera jump (" + cameraJump + " blocks)");
        return true;
    }

    private void clickHangup(Minecraft mc, PhoneScreen screen) throws Exception {
        var end = screen.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(button -> button.getMessage().getString().equals("Завершить вызов")).findFirst().orElseThrow();
        int left = (int) value(PhoneScreen.class, screen, "left"), top = (int) value(PhoneScreen.class, screen, "top");
        int width = (int) value(PhoneScreen.class, screen, "pw"), height = (int) value(PhoneScreen.class, screen, "ph");
        float u = (end.getX() + end.getWidth() * .5f - left) / width;
        float v = (end.getY() + end.getHeight() * .5f - top) / height;
        float x0 = (float) value(PhoneHandDisplay.class, null, "left"), x1 = (float) value(PhoneHandDisplay.class, null, "right");
        float y0 = (float) value(PhoneHandDisplay.class, null, "bottom"), y1 = (float) value(PhoneHandDisplay.class, null, "top");
        float depth = (float) value(PhoneHandDisplay.class, null, "depth");
        var inverse = (Matrix4f) value(PhoneHandDisplay.class, null, "inverseFace");
        var clip = new Matrix4f(inverse).invert().transformProject(new Vector3f(x0 + u * (x1 - x0), y1 - v * (y1 - y0), depth));
        double x = (clip.x + 1) * mc.getWindow().getGuiScaledWidth() * .5;
        double y = (1 - clip.y) * mc.getWindow().getGuiScaledHeight() * .5;
        var right = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_RIGHT, 0));
        screen.mouseClicked(right, false);
        check(PhoneClient.comms.state.phase().equals("active"), "Right click does not trigger a call button");
        var leftClick = new MouseButtonEvent(x, y, new MouseButtonInfo(InputConstants.MOUSE_BUTTON_LEFT, 0));
        check(screen.mouseClicked(leftClick, false), "The projected End Call button accepts a left click");
        if (mc.gui.screen() == screen) screen.mouseReleased(leftClick);
    }
    private static void field(PhoneScreen screen,String name,Object value)throws Exception{var f=PhoneScreen.class.getDeclaredField(name);f.setAccessible(true);f.set(screen,value);}
    private PhoneScreen openChat(Minecraft mc,String peer)throws Exception{
        if(!(mc.gui.screen() instanceof PhoneScreen))PhoneClient.open();
        PhoneScreen screen=(PhoneScreen)mc.gui.screen();
        field(screen,"locked",false);field(screen,"contact",peer);
        var go=PhoneScreen.class.getDeclaredMethod("goNow",String.class);
        go.setAccessible(true);
        go.invoke(screen,"max");
        return screen;
    }

    private boolean buttonReady(Minecraft mc,String text){
        return mc.gui.screen() instanceof PhoneScreen screen && screen.children().stream().anyMatch(widget->
                widget instanceof AbstractButton button&&button.active&&button.getMessage().getString().equals(text));
    }

    private boolean sendMedia(Minecraft mc,String peer)throws Exception{
        long now=System.currentTimeMillis();
        switch(mediaStep){
            case 0 -> {openChat(mc,peer);press(mc,"Вложения");press(mc,"Камера");mediaStep++;}
            case 1 -> {if(buttonReady(mc,"Снять фото")){press(mc,"Снять фото");mediaStep++;}}
            case 2 -> {if(buttonReady(mc,"Отправить фото")){press(mc,"Отправить фото");mediaStep++;}}
            case 3 -> {
                if(buttonReady(mc,"Записать голосовое")){
                    press(mc,"Записать голосовое");recordAt=now;mediaStep++;
                }
            }
            case 4 -> {
                if(now-recordAt>900&&buttonReady(mc,"Отправить запись")){press(mc,"Отправить запись");mediaStep++;}
            }
            case 5 -> {
                if(Files.exists(SHARED.resolve("bob-voice"))&&buttonReady(mc,"Вложения")){
                    press(mc,"Вложения");press(mc,"Кружок");press(mc,"Записать кружок");recordAt=now;mediaStep++;
                }
            }
            case 6 -> {
                if(buttonReady(mc,"Отправить кружок")){press(mc,"Отправить кружок");mediaStep++;}
                else mc.player.setYRot((now-recordAt)*.042f);
            }
            case 7 -> {
                if(Files.exists(SHARED.resolve("bob-round"))&&buttonReady(mc,"Вложения")){
                    press(mc,"Вложения");press(mc,"Камера");press(mc,"Видео");press(mc,"● Запись");
                    recordAt=now;mediaStep++;
                }
            }
            case 8 -> {
                mc.player.setYRot((now-recordAt)*.075f);
                if(now-recordAt>1800&&buttonReady(mc,"■ Стоп")){press(mc,"■ Стоп");mediaStep++;}
            }
            case 9 -> {if(buttonReady(mc,"Отправить видео")){press(mc,"Отправить видео");mediaStep++;}}
            default -> {return Files.exists(SHARED.resolve("bob-video-media"));}
        }
        return false;
    }

    private void receiveMedia(Minecraft mc)throws Exception{
        if(receivedMedia>=4)return;
        String kind=List.of("photo","voice","round","video").get(receivedMedia);
        var message=PhoneClient.snapshot().messages().stream().filter(m->m.kind().equals(kind)).findFirst().orElse(null);
        if(message==null)return;
        if(!openedMedia){
            var phone=openChat(mc,message.from());
            var open=PhoneScreen.class.getDeclaredMethod("openChatMedia",PhoneData.Message.class);
            open.setAccessible(true);
            open.invoke(phone,message);
            openedMedia=true;
            check(PhoneClient.snapshot().messages().stream().noneMatch(m->m.body().startsWith("[vw-")),
                    "Attachment protocol hidden from MAX");
        }
        switch(kind){
            case "photo" -> {
                var image=javax.imageio.ImageIO.read(PhotoMessages.path(message.ref()).toFile());
                check(image.getWidth()>80&&image.getHeight()>60,"Real camera photo sent through MAX and decoded by the other client");
                capture="max-received-photo.png";
            }
            case "voice","round" -> {
                var clip=RoundMessages.unpack(Files.readAllBytes(PhotoMessages.roundPath(message.ref())));
                check(clip.audio().length>=RoundMessages.AUDIO_RATE/10,"Mic audio delivered as "+kind);
                check(kind.equals("round")== (clip.atlas().length>0),"Attachment has the expected audio and video streams");
                check(value(PhoneScreen.class,mc.gui.screen(),"mediaSound")!=null,"Received "+kind+" starts playback");
                if(kind.equals("round"))capture="max-received-round.png";
            }
            case "video" -> {
                var player=value(PhoneScreen.class,mc.gui.screen(),"videoView");
                int shown=(int)value(player.getClass(),player,"shown");
                if(shown<0){
                    String status=(String)value(player.getClass(),player,"status");
                    if(!status.isEmpty()&&!status.equals("Открывается видео…"))throw new AssertionError(status);
                    return;
                }
                if(!playingVideo){press(mc,"Воспроизвести / пауза");playingVideo=true;return;}
                if(shown==0)return;
                check(shown>0,"A real AVI sent through MAX loads and advances frames on the other client");
                capture="max-received-video.png";
            }
        }
        receivedMedia++;
        openedMedia=false;
        Files.writeString(SHARED.resolve(kind.equals("video")?"bob-video-media":"bob-"+kind),"ok");
    }
    private void tick(Minecraft mc){if(done)return;ticks++;try{
        if(result==null){result=mc.gameDirectory.toPath().resolve("verification.txt");Files.deleteIfExists(result);Files.createDirectories(SHARED);started=System.currentTimeMillis();}
        if(ticks==1)mc.options.pauseOnLostFocus=false;
        if(System.currentTimeMillis()-started>205000)throw new AssertionError("Timeout phase="+phase+" media="+mediaStep
                +"/"+receivedMedia+" state="+PhoneClient.comms.state+" relay="+RelayClient.status);
        if(ticks%200==0)ClientMod.LOG.info("CALL CHECK phase={} state={} relay={}",phase,PhoneClient.comms.state.phase(),RelayClient.status);
        if(phase<=2&&mc.gui.screen() instanceof net.minecraft.client.gui.screens.DeathScreen&&mc.player!=null){mc.player.respawn();mc.gui.setScreen(null);phase=1;return;}
        if(phase==1&&mc.gui.screen() instanceof DisconnectedScreen disconnected)
            throw new AssertionError("Local call fixture disconnected: " + disconnected.getTitle().getString());
        if(phase==0&&mc.gui.screen() instanceof AccessibilityOnboardingScreen)mc.gui.setScreen(new TitleScreen());
        if(phase==0&&ticks>50&&mc.gui.screen() instanceof TitleScreen){ConnectScreen.startConnecting(new TitleScreen(),mc,ServerAddress.parseString(System.getProperty("vaporworks.verify.callServer","127.0.0.1:25591")),new ServerData("Call test","127.0.0.1:25591",ServerData.Type.OTHER),false,null);phase=1;}
        else if(phase==1&&mc.player!=null&&mc.level!=null){RelayClient.configure("http://127.0.0.1:18789/api");var item=new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_INGOT);var model=Catalog.MODELS.stream().filter(m->m.kind().equals("phone")).findFirst().orElseThrow();item.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal(model.id()));mc.player.getInventory().setItem(0,item);mc.gameMode.handleCreativeModeItemAdd(item,36);PhoneClient.open();phase=2;}
        else if(phase==2&&VoiceBridge.api!=null&&!VoiceBridge.api.isDisconnected()&&(legacy?mc.getConnection().getOnlinePlayers().size()>1:PhoneClient.snapshot().contacts().stream().anyMatch(c->c.online()))){
            if(!legacy){var field=PhoneScreen.class.getDeclaredField("data");field.setAccessible(true);check(((com.createfly.vaporworks.PhoneData.Snapshot)field.get(mc.gui.screen())).contacts().stream().anyMatch(c->c.online()),"First open phone receives live presence without reopening menu");}
            check(!CallCompatibility.external()||CallCompatibility.selected().equals("legacy"),"Installed Simple Voice Call engine selected");if(CallCompatibility.external()){var detector=Class.forName("com.yogurt278990.simplevoicecall.phone.PhoneDetector");check(Boolean.TRUE.equals(detector.getMethod("isPhone",net.minecraft.world.item.ItemStack.class).invoke(null,mc.player.getMainHandItem())),"External detector recognizes Vaporworks phone");}PhoneClient.open();Files.writeString(SHARED.resolve(caller?"alice-ready":"bob-ready"),(legacy?"svc:"+mc.player.getUUID():RelayClient.account));if(!caller)mc.gui.setScreen(null);phase=3;
        }else if(phase==3){
            if(caller&&Files.exists(SHARED.resolve("bob-ready"))){String peer=Files.readString(SHARED.resolve("bob-ready"));check(!peer.equals(RelayClient.account),"Distinct player identities");VoiceBridgeCalls.call(peer,!legacy);phase=4;}
            else if(!caller&&PhoneClient.comms.state.phase().equals("incoming")){check(mc.gui.screen()==null,"Incoming call does not force open phone");var ringing=PhoneClient.class.getDeclaredField("ringing");ringing.setAccessible(true);check(ringing.get(null)!=null,"Ringtone starts with closed phone");PhoneClient.open();check(mc.gui.screen() instanceof PhoneScreen,"Opening phone shows incoming call UI");var buttons=((Screen)mc.gui.screen()).children();check(buttons.stream().anyMatch(w->w instanceof AbstractButton b&&b.getMessage().getString().equals(legacy?"Принять вызов":"Принять с видео")),"Accept button rendered");capture="call-incoming.png";Files.writeString(SHARED.resolve("incoming"),"ok");phase=4;}
        }else if(phase==4){
            if(!caller&&PhoneClient.comms.state.phase().equals("incoming")&&Files.exists(SHARED.resolve("incoming"))&&ticks%40==0)press(mc,legacy?"Принять вызов":"Принять с видео");
            if(PhoneClient.comms.state.phase().equals("active")){check(VoiceBridge.api.getGroup()!=null&&VoiceBridge.api.getGroup().getName().startsWith(legacy?"C":"VW-"),"Actual SVC group joined after acceptance");check(PhoneClient.snapshot().messages().stream().noneMatch(m->m.body().startsWith(VoiceBridgeCalls.PREFIX)),"Call signalling hidden from chat");Files.writeString(SHARED.resolve(caller?"alice-active":"bob-active"),VoiceBridge.api.getGroup().getId().toString());if(!legacy)mc.gui.setScreen(null);phase=5;}
        }else if(phase==5&&Files.exists(SHARED.resolve("alice-active"))&&Files.exists(SHARED.resolve("bob-active"))){
            if (!verifiedGroup) {
                check(Files.readString(SHARED.resolve("alice-active")).equals(Files.readString(SHARED.resolve("bob-active"))), "Both real clients share same voice group");
                verifiedGroup = true;
            }
            if(!caller&&PhoneClient.comms.state.phase().equals("idle")){Files.writeString(SHARED.resolve("bob-ended"),"ok");phase=6;}
            else if(!legacy)checkVideoCall(mc);
            else if(caller){press(mc,"Завершить вызов");redialAfter=System.currentTimeMillis()+5500;phase=6;}
        }else if(phase==6){
            if(!caller){Files.writeString(SHARED.resolve("bob-ended"),"ok");phase=7;}
            else if(Files.exists(SHARED.resolve("bob-ended"))&&System.currentTimeMillis()>redialAfter){
                String peer=Files.readString(SHARED.resolve("bob-ready"));
                if(!legacy&&!sendMedia(mc,peer))return;
                VoiceBridgeCalls.call(peer);phase=7;
            }
        }else if(phase==7){
            if(!caller&&!legacy)receiveMedia(mc);

            if(!caller&&PhoneClient.comms.state.phase().equals("incoming")){if(!(mc.gui.screen() instanceof PhoneScreen))PhoneClient.open();press(mc,"Отклонить вызов");check(PhoneClient.comms.state.phase().equals("idle"),"Decline button ends incoming call");Files.writeString(SHARED.resolve("bob-rejected"),"ok");phase=8;}
            else if(caller&&Files.exists(SHARED.resolve("bob-rejected"))&&PhoneClient.comms.state.phase().equals("idle")){check(true,"Caller receives declined call");phase=8;}
        }else if(phase==8&&ticks%40==0){
            if(!caller){Files.writeString(result,"PASS: two real clients: ringtone, incoming UI, actual SVC group, hidden signalling, hangup, decline"
                    +(legacy?"":", camera photo, voice, round and AVI playback")+"\n");done=true;mc.stop();}
            else if((legacy?mc.getConnection().getOnlinePlayers().size()==1:PhoneClient.snapshot().contacts().stream().noneMatch(c->c.online()))){Files.writeString(result,"PASS: two real clients: accepted SVC group, remote decline, immediate offline presence after peer disconnect"
                    +(legacy?"":", camera photo, voice, round and AVI sent from MAX")+"\n");done=true;mc.stop();}
        }
    }catch(Throwable e){ClientMod.LOG.error("CALL CHECK failed",e);try{Files.writeString(result,"FAIL: "+e);}catch(Exception ignored){}done=true;mc.stop();}}
}
