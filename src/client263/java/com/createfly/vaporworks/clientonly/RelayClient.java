package com.createfly.vaporworks.clientonly;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import net.fabricmc.loader.api.FabricLoader;
import java.net.*;
import java.io.IOException;
import java.net.http.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Signed HTTP relay protocol. No custom payload is ever sent to the Minecraft server. */
public final class RelayClient {
    public static final String DEFAULT_ENDPOINT=Distribution.RELAY_ENDPOINT;
    private static final String PREVIOUS_DEFAULT_ENDPOINT="https://max-2d0aa513.nip.io/api";
    public static final Path DIR=FabricLoader.getInstance().getConfigDir().resolve("vaporworks-client");
    private static final String MOD_VERSION=FabricLoader.getInstance().getModContainer("vaporworks")
        .orElseThrow().getMetadata().getVersion().getFriendlyString();
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    public static final int VIDEO_LIMIT=480_000;
    private static final String VIDEO_CONTENT_TYPE="application/vnd.turbomobile.video+json";
    private static final Pattern VIDEO_MESSAGE=Pattern.compile("\\[vw-video:1\\]([a-f0-9]{32}):([1-9][0-9]?)");
    private static final ExecutorService IO=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"TurboMobile relay");t.setDaemon(true);return t;});
    private static final ExecutorService VIDEO_IO=Executors.newSingleThreadExecutor(r->{
        Thread t=new Thread(r,"TurboMobile video transfer");t.setDaemon(true);return t;
    });
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(java.time.Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    private static final AtomicBoolean BUSY=new AtomicBoolean();
    private static final class Receipt {
        final long expires=System.nanoTime()+30_000_000_000L;
        final Consumer<String> result;
        int remaining;
        Receipt(Consumer<String> result,int remaining){this.result=result;this.remaining=remaining;}
    }
    private record Pending(String room,JsonObject data,Receipt receipt){
        Pending(String room,JsonObject data){this(room,data,null);}
    }
    private static final LinkedBlockingDeque<Pending> OUT=new LinkedBlockingDeque<>(64);
    private static volatile Identity identity;
    private static String identityPlayer="";
    private record Connection(String primary, String customBackup, RelayRoute route) {}
    private static volatile Connection connection=connection(Distribution.CURSEFORGE?"":DEFAULT_ENDPOINT,"");
    public static volatile String endpoint=Distribution.CURSEFORGE?"":DEFAULT_ENDPOINT,status="Сервис не настроен",account="",room="";
    public static volatile JsonObject view=new JsonObject();
    private record Media(long generation,List<PhotoMessages.Photo> photos,List<PhotoMessages.Photo> rounds){}
    private static volatile Media media=new Media(-1,List.of(),List.of());
    public static List<PhotoMessages.Photo> photos(){Media current=media;return current.generation==generation?current.photos:List.of();}
    public static List<PhotoMessages.Photo> rounds(){Media current=media;return current.generation==generation?current.rounds:List.of();}
    private static void decodeMedia(long gen,JsonArray messages){
        var cache=DIR.resolve("photos");
        media=new Media(gen,List.copyOf(PhotoMessages.decode(messages,cache)),List.copyOf(PhotoMessages.decodeRounds(messages,cache)));
    }
    private static volatile JsonArray history=new JsonArray();
    private static volatile long generation;
    private static volatile long recoverySync;
    private static volatile long recoveryGeneration=-1;
    public static JsonArray recoveryRules(){
        var current=view;
        if(endpoint.isEmpty()||room.isEmpty()||recoveryGeneration!=generation||System.nanoTime()-recoverySync>10_000_000_000L
            ||!current.has("room")||!room.equals(current.get("room").getAsString())||!current.has("recoveryRules")||!current.get("recoveryRules").isJsonArray())return new JsonArray();
        return current.getAsJsonArray("recoveryRules").deepCopy();
    }
    private static volatile long nextPoll;
    private static String loaded="";
    private static long cursor,eventCursor;
    public static void init(){
        try{
            identity=new Identity(DIR);account=identity.account();Path config=DIR.resolve(Distribution.CURSEFORGE?"relay-curseforge.properties":"relay.properties");
            Properties p=new Properties();if(Files.exists(config))try(var in=Files.newInputStream(config)){p.load(in);}
            String address=Distribution.CURSEFORGE?Distribution.relayEndpoint(p):p.getProperty("endpoint","").strip();
            if(address.equals(PREVIOUS_DEFAULT_ENDPOINT))address=DEFAULT_ENDPOINT;
            if(!Distribution.CURSEFORGE&&address.isEmpty()&&!Boolean.parseBoolean(p.getProperty("disabled","false")))address=DEFAULT_ENDPOINT;
            String backup=Distribution.CURSEFORGE?"":p.getProperty("backupEndpoint","").strip();
            try{connection=connection(address,backup);}
            catch(IllegalArgumentException invalidBackup){
                try{connection=connection(address,"");}
                catch(IllegalArgumentException invalidPrimary){
                    connection=connection("","");
                    status="Некорректный основной адрес MAX";
                }
            }
            endpoint=connection.primary();
            if(endpoint.isEmpty())status="MAX отключён. Включение — в настройках подключения";
        }catch(Exception e){status="Ошибка ключа: "+e.getMessage();ClientMod.LOG.error("Cannot load relay identity",e);}
    }
    private static void bindIdentity(String uuid)throws Exception{
        if(uuid.equals(identityPlayer))return;
        Path owner=DIR.resolve("identity-owner.txt");
        try{Files.writeString(owner,uuid,StandardOpenOption.CREATE_NEW);}catch(FileAlreadyExistsException ignored){}
        identity=new Identity(Files.readString(owner).strip().equals(uuid)?DIR:DIR.resolve("accounts").resolve(uuid));
        identityPlayer=uuid;account=identity.account();generation++;view=new JsonObject();history=new JsonArray();clearPending();nextPoll=0;
    }
    public static String normalizeRoom(String address){
        String v=address.strip().toLowerCase(Locale.ROOT);if(v.endsWith(":25565"))v=v.substring(0,v.length()-6);if(v.endsWith("."))v=v.substring(0,v.length()-1);return v;
    }
    private static Connection connection(String primary,String customBackup){
        String alternate=customBackup.isEmpty()&&primary.equals(DEFAULT_ENDPOINT)?RelayRoute.BACKUP:customBackup;
        return new Connection(primary,customBackup,new RelayRoute(primary,alternate));
    }
    public static String backupAddress(){return connection.customBackup();}
    public static void useDefault(){configure(DEFAULT_ENDPOINT,"");}
    public static String displayStatus(){return status.replace(DEFAULT_ENDPOINT,"сервис по умолчанию").replace(URI.create(DEFAULT_ENDPOINT).getHost(),"сервис по умолчанию");}
    public static void configure(String value){configure(value,backupAddress());}
    public static void configure(String value,String backup){
        try{
            value=value.strip();
            backup=backup.strip();
            if(Distribution.CURSEFORGE){
                Distribution.validateRelayEndpoint(value);
                backup="";
            }
            Connection updated=connection(value,backup);
            Properties p=new Properties();
            if(Distribution.CURSEFORGE)p.setProperty("enabled",Boolean.toString(!value.isEmpty()));
            else {
                p.setProperty("endpoint",value);
                p.setProperty("backupEndpoint",backup);
                p.setProperty("disabled",Boolean.toString(value.isEmpty()));
            }
            Files.createDirectories(DIR);
            Path temp=Files.createTempFile(DIR,"relay-",".tmp");
            try{
                try(var out=Files.newOutputStream(temp)){p.store(out,"TurboMobile relay endpoints, e.g. https://relay.example.org/api");}
                Files.move(temp,DIR.resolve(Distribution.CURSEFORGE?"relay-curseforge.properties":"relay.properties"),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
            }finally{Files.deleteIfExists(temp);}
            if(!value.equals(connection.primary())){
                generation++;view=new JsonObject();history=new JsonArray();clearPending();
            }
            connection=updated;
            endpoint=value;
            nextPoll=0;
            status=value.isEmpty()?"Сервис отключён":"Подключение…";
        }catch(Exception e){status=e.getMessage();}
    }
    private static String worldKey(Minecraft mc){
        try{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest((account+"|"+(mc.getSingleplayerServer()==null?"local":mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize())).getBytes(StandardCharsets.UTF_8))).substring(0,24);}catch(Exception e){throw new IllegalStateException(e);}
    }
    public static void tick(Minecraft mc){
        try{if(mc.player!=null)bindIdentity(mc.player.getUUID().toString());}catch(Exception e){status="Ошибка ключа: "+e.getMessage();return;}
        String current=mc.player==null?"":mc.getCurrentServer()==null?"singleplayer:"+worldKey(mc):normalizeRoom(mc.getCurrentServer().ip);
        if(!current.equals(room)){room=current;generation++;view=new JsonObject();history=new JsonArray();clearPending();nextPoll=0;if(current.isEmpty())status="Не подключено к миру";}
        final Connection currentConnection=connection;
        if(room.isEmpty()||currentConnection.primary().isEmpty()||identity==null)return;
        long now=System.currentTimeMillis();if(now<nextPoll||!BUSY.compareAndSet(false,true))return;
        nextPoll=now+(OUT.isEmpty()?500:275);
        final String scope=room,url=currentConnection.primary(),nick=mc.player.getName().getString(),uuid=mc.player.getUUID().toString(),dimension=mc.level.dimension().identifier().toString();final long gen=generation;final Identity signing=identity;
        final boolean phoneReady=VoiceBridgeCalls.numberReady();
        final String phoneCall=VoiceBridgeCalls.currentNumberCall();
        JsonObject scene;
        try {
            scene=com.createfly.vaporworks.client.PhoneCallView.relayScene(view);
        } catch (RuntimeException error) {
            ClientMod.LOG.debug("Could not sample phone call scene",error);
            scene=null;
        }
        final JsonObject callScene=scene;
        Pending pending = OUT.poll();
        final Pending queued = pending != null && pending.room.equals(scope) ? pending : null;
        final JsonObject presence = queued == null ? samplePresence(mc) : null;
        IO.execute(()->{
            Pending attempted=queued;
            boolean retryable=true;
            try{
                String cacheKey=cacheKey(url,scope+"|"+signing.account());
                if(!loaded.equals(cacheKey+"|"+gen)){
                    loaded=cacheKey+"|"+gen;cursor=eventCursor=0;Path path=DIR.resolve("history-"+cacheKey+".json");
                    JsonArray old=Files.exists(path)?JsonParser.parseString(Files.readString(path)).getAsJsonArray():new JsonArray();
                    if(gen==generation){decodeMedia(gen,old);history=old;for(var e:old)cursor=Math.max(cursor,e.getAsJsonObject().get("id").getAsLong());}
                }
                JsonObject data=queued!=null?queued.data:presence!=null?presence:new JsonObject();
                if(!data.has("op"))data.addProperty("op","sync");
                data.addProperty("room",scope);data.addProperty("nick",nick);data.addProperty("uuid",uuid);data.addProperty("dimension",dimension);data.addProperty("cursor",cursor);data.addProperty("eventCursor",eventCursor);
                data.addProperty("modVersion",MOD_VERSION);
                if(callScene!=null){
                    if(data.has("parts"))callScene.remove("frame");
                    data.add("callScene",callScene);
                }else data.remove("callScene");
                data.addProperty("phoneReady",phoneReady);
                if(!phoneCall.isEmpty())data.addProperty("phoneCall",phoneCall);
                var reply=currentConnection.route().send(HTTP,signedEnvelope(signing,data));
                var response=reply.response();
                if(response.body().length()>2_000_000)throw new IOException("Ответ сервиса слишком большой");
                JsonObject result=JsonParser.parseString(response.body()).getAsJsonObject();
                if(response.statusCode()!=200){
                    String problem=result.has("error")?result.get("error").getAsString():"HTTP "+response.statusCode();
                    retryable=response.statusCode()>=500||response.statusCode()==429||problem.equals("Rate limit");
                    throw new IOException(problem);
                }
                if(gen!=generation)return;
                JsonArray merged=history;
                var incoming=result.getAsJsonArray("messages");
                if(!incoming.isEmpty()){
                    merged=merged.deepCopy();
                    for(var entry:incoming)merged.add(entry);
                    while(merged.size()>2000)merged.remove(0);
                    Path target=DIR.resolve("history-"+cacheKey+".json"),temp=Files.createTempFile(DIR,"history-",".tmp");
                    try{Files.writeString(temp,GSON.toJson(merged));Files.move(temp,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}finally{Files.deleteIfExists(temp);}
                    if(gen!=generation)return;
                    decodeMedia(gen,merged);
                }
                if(gen!=generation)return;
                history=merged;cursor=result.get("cursor").getAsLong();eventCursor=result.get("eventCursor").getAsLong();view=result;recoverySync=System.nanoTime();recoveryGeneration=gen;status=(reply.backup()?"Резерв · ":"Подключено · ")+scope;
                mc.execute(()->{
                    if(gen!=generation)return;
                    applyPhoneResult(result);
                    PhoneIdeas.complete(data,result,null);
                    if(data.get("op").getAsString().startsWith("contact_") && mc.player!=null){
                        String notice=switch(data.get("op").getAsString()){
                            case "contact_request" -> "Запрос обмена контактами отправлен";
                            case "contact_accept" -> "Контакт добавлен";
                            default -> "Запрос отклонён";
                        };
                        mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal(notice),true);
                    }
                    com.createfly.vaporworks.client.PhoneClient.relayUpdated();
                    com.createfly.vaporworks.client.PhoneClient.received(result.getAsJsonArray("messages"));
                    for(var e:result.getAsJsonArray("events"))applyPresence(e.getAsJsonObject());
                });
                completeReceipt(queued,null);
            }catch(Exception e){if(gen==generation){recoveryGeneration=-1;
                boolean retry=retryable&&attempted!=null
                        &&(attempted.receipt==null||System.nanoTime()<attempted.receipt.expires)
                        &&(attempted.data.has("parts")||(attempted.data.has("body")&&retryableMessage(attempted.data.get("body").getAsString())))
                        &&OUT.offerFirst(attempted);
                if(!retry)completeReceipt(attempted,e.getMessage()==null?"Ошибка отправки":e.getMessage());
                status="Нет связи: "+e.getMessage();phoneOperationFailed(mc,gen,attempted,status);if(attempted!=null){var failed=attempted.data;String failure=status;
                    mc.execute(()->{if(gen==generation)PhoneIdeas.complete(failed,null,failure);});}if(attempted!=null&&attempted.data.has("op")&&attempted.data.get("op").getAsString().startsWith("contact_")){String error=e.getMessage();mc.execute(()->{if(gen==generation&&mc.player!=null)mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("Контакты: "+error),false);});}nextPoll=System.currentTimeMillis()+4000;}}
            finally{
                if(gen!=generation)completeReceipt(queued,"Соединение изменилось");
                BUSY.set(false);
            }
        });
    }

    private static int presenceCursor;

    private static JsonObject samplePresence(Minecraft mc) {
        for (int attempt = 0; attempt < 4; attempt++) {
            int kind = presenceCursor;
            presenceCursor = (presenceCursor + 1) % 4;
            var sample = switch (kind) {
                case 0 -> com.createfly.vaporworks.client.PhoneWallMount.sample(mc);
                case 1 -> HandsetPresence.sample(mc);
                case 2 -> AccessoriesPresence.sample(mc);
                default -> ModRoster.sample(mc);
            };
            if (sample != null) return sample;
        }
        return null;
    }

    private static void applyPresence(JsonObject event) {
        if (ModRoster.receive(event) || HandsetPresence.receive(event) || AccessoriesPresence.receive(event)
                || com.createfly.vaporworks.client.PhoneWallMount.receive(event)) return;
        ClientSmoke.remote(event);
    }
    private static boolean retryableMessage(String text) {
        return PhotoMessages.isAttachment(text)
                || text.startsWith(VoiceBridgeCalls.PREFIX + "{\"action\":\"camera\",");
    }

    public static JsonObject phoneDirectory(){
        var snapshot=view;
        return snapshot.has("phoneDirectory")?snapshot.getAsJsonObject("phoneDirectory"):new JsonObject();
    }
    private static void applyPhoneResult(JsonObject response){
        if(!response.has("phoneDirectory"))return;
        var result=response.getAsJsonObject("phoneDirectory");
        if(result.has("id"))VoiceBridgeCalls.numberResult(result);
        else if(result.has("notice")||result.has("error")){
            String notice=result.get(result.has("error")?"error":"notice").getAsString();
            if(Minecraft.getInstance().gui.screen() instanceof com.createfly.vaporworks.client.PhoneScreen screen)
                screen.numberFeedback(notice);
        }
    }
    private static void phoneOperationFailed(Minecraft mc,long gen,Pending attempted,String message){
        if(attempted==null||!attempted.data.has("op"))return;
        String op=attempted.data.get("op").getAsString();
        if(!op.equals("phone_dial")&&!op.equals("phone_members")&&!op.equals("phone_save_contact"))return;
        mc.execute(()->{
            if(gen!=generation)return;
            if(op.equals("phone_dial")){
                var result=new JsonObject();
                result.add("id",attempted.data.get("id"));
                result.addProperty("error",message);
                VoiceBridgeCalls.numberResult(result);
            }else if(mc.gui.screen() instanceof com.createfly.vaporworks.client.PhoneScreen screen){
                screen.numberFeedback(message);
            }
        });
    }
    private static String cacheKey(String url,String room)throws Exception{return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest((((url.equals(DEFAULT_ENDPOINT)||url.equals(RelayRoute.BACKUP))?PREVIOUS_DEFAULT_ENDPOINT:url)+"\n"+room).getBytes(StandardCharsets.UTF_8))).substring(0,24);}
    public static boolean isContact(String account){for(var value:list("users"))if(value.getAsJsonObject().get("account").getAsString().equals(account)&&!account.equals(RelayClient.account))return true;return false;}
    public static void requestContact(java.util.UUID uuid){JsonObject p=new JsonObject();p.addProperty("op","contact_request");p.addProperty("targetUuid",uuid.toString());send(p);}
    public static void respondContact(String account,boolean accept){JsonObject p=new JsonObject();p.addProperty("op",accept?"contact_accept":"contact_decline");p.addProperty("target",account);send(p);}
    public static void send(JsonObject data){enqueue(data);}
    public static synchronized boolean enqueue(JsonObject data){
        if(endpoint.isEmpty()||room.isEmpty()){status="Настрой сервис и подключись к серверу";return false;}
        if(OUT.offer(new Pending(room,data.deepCopy())))return true;
        status="Очередь заполнена, повтори позже";
        return false;
    }
    public static synchronized boolean photo(String target,List<String> parts){
        return photo(target,parts,null);
    }
    public static synchronized boolean photo(String target,List<String> parts,Consumer<String> result){
        if(!readyForAttachments()||parts.isEmpty())return false;
        var pending=new ArrayList<Pending>();
        boolean batch=protocol("attachmentProtocol");
        int step=batch?20:1;
        Receipt receipt=result==null?null:new Receipt(result,(parts.size()+step-1)/step);
        for(int i=0;i<parts.size();i+=step){
            JsonObject request=new JsonObject();request.addProperty("op",batch?"attachment":"message");
            request.addProperty("target",target);
            if(batch)request.add("parts",GSON.toJsonTree(parts.subList(i,Math.min(i+step,parts.size()))));
            else request.addProperty("body",parts.get(i));
            pending.add(new Pending(room,request,receipt));
        }
        if(OUT.remainingCapacity()<pending.size()){status="Дождись отправки предыдущих сообщений";return false;}
        OUT.addAll(pending);return true;
    }
    private static void completeReceipt(Pending pending,String failure){
        if(pending==null||pending.receipt==null)return;
        Receipt receipt=pending.receipt;
        if(failure!=null)OUT.removeIf(other->other.receipt==receipt);
        finishReceipt(receipt,failure);
    }
    private static void finishReceipt(Receipt receipt,String failure){
        Minecraft.getInstance().execute(()->{
            if(receipt.remaining<=0)return;
            if(failure==null&&--receipt.remaining>0)return;
            receipt.remaining=0;
            receipt.result.accept(failure);
        });
    }
    private static void clearPending(){
        var discarded=new ArrayList<Pending>();
        OUT.drainTo(discarded);
        for(Pending pending:discarded)if(pending.receipt!=null)finishReceipt(pending.receipt,"Соединение изменилось");
    }
    public static boolean readyForAttachments(){
        if(endpoint.isEmpty()||room.isEmpty()||identity==null){
            status="Настрой сервис MAX и подключись к миру";return false;
        }
        JsonObject snapshot=view;
        if(snapshot.has("room")&&room.equals(snapshot.get("room").getAsString()))return true;
        if(status.startsWith("Подключено")||status.equals("Сервис не настроен"))status="MAX подключается…";
        return false;
    }
    public record VideoMessage(String id,int seconds){}
    public static VideoMessage videoMessage(String body){
        var match=VIDEO_MESSAGE.matcher(body);
        if(!match.matches())return null;
        int seconds=Integer.parseInt(match.group(2));
        return seconds<=60?new VideoMessage(match.group(1),seconds):null;
    }
    public static boolean supportsVideo(){return readyForAttachments()&&protocol("videoProtocol");}
    private static boolean protocol(String name){
        JsonObject snapshot=view;
        return snapshot.has(name)&&snapshot.get(name).getAsInt()>=1;
    }
    public static CompletableFuture<Void> sendVideo(String target,String id,byte[] bytes){
        if(bytes.length>VIDEO_LIMIT)return CompletableFuture.failedFuture(new IOException("Видео слишком большое"));
        JsonObject data=new JsonObject();data.addProperty("op","video_send");data.addProperty("target",target);
        data.addProperty("id",id);data.addProperty("video",Base64.getEncoder().encodeToString(bytes));
        return exchangeVideo(data).thenAccept(reply->{});
    }
    public static CompletableFuture<byte[]> getVideo(String sender,String id){
        JsonObject data=new JsonObject();data.addProperty("op","video_get");
        data.addProperty("id",id);data.addProperty("sender",sender);
        return exchangeVideo(data).thenApply(result->Base64.getDecoder().decode(result.get("video").getAsString()));
    }
    private static CompletableFuture<JsonObject> exchangeVideo(JsonObject data){
        if(!supportsVideo())return CompletableFuture.failedFuture(new IOException("Сервис MAX ещё не поддерживает видео"));
        final long gen=generation;
        final Identity signing=identity;
        final Connection current=connection;
        data.addProperty("room",room);
        return CompletableFuture.supplyAsync(()->{
            try{
                if(gen!=generation)throw new IOException("Соединение изменилось");
                var route=connection(current.primary,current.customBackup).route();
                var response=route.send(HTTP,signedEnvelope(signing,data),VIDEO_CONTENT_TYPE).response();
                if(gen!=generation)throw new IOException("Соединение изменилось");
                if(response.body().length()>700_000)throw new IOException("Ответ сервиса слишком большой");
                var result=JsonParser.parseString(response.body()).getAsJsonObject();
                if(response.statusCode()!=200)throw new IOException(result.has("error")
                        ?result.get("error").getAsString():"Видео недоступно");
                return result;
            }catch(InterruptedException error){
                Thread.currentThread().interrupt();throw new CompletionException(error);
            }catch(Exception error){throw new CompletionException(error);}
        },VIDEO_IO);
    }
    private static String signedEnvelope(Identity signing,JsonObject data)throws Exception {
        String payload=Base64.getEncoder().encodeToString(GSON.toJson(data).getBytes(StandardCharsets.UTF_8));
        long timestamp=System.currentTimeMillis()/1000;
        String nonce=UUID.randomUUID().toString();
        JsonObject envelope=new JsonObject();
        envelope.addProperty("key",signing.publicKey());
        envelope.addProperty("timestamp",timestamp);
        envelope.addProperty("nonce",nonce);
        envelope.addProperty("payload",payload);
        envelope.addProperty("signature",signing.sign(timestamp+"\n"+nonce+"\n"+payload));
        return GSON.toJson(envelope);
    }
    public static boolean message(String target,String text){
        JsonObject p=new JsonObject();p.addProperty("op","message");p.addProperty("target",target);p.addProperty("body",text);
        if(text.startsWith(VoiceBridgeCalls.PREFIX)&&!room.isEmpty()&&!endpoint.isEmpty()){
            if(OUT.offerFirst(new Pending(room,p)))return true;
            status="Очередь заполнена, повтори позже";return false;
        }
        return enqueue(p);
    }
    public static void group(String name,List<String> members){JsonObject p=new JsonObject();p.addProperty("op","group");p.addProperty("name",name);p.add("members",GSON.toJsonTree(members));send(p);}
    public static JsonArray messages(){return history;}
    public static JsonArray list(String name){var v=view;return v.has(name)?v.getAsJsonArray(name):new JsonArray();}
    public static void close(){IO.shutdownNow();VIDEO_IO.shutdownNow();HTTP.close();}
    private RelayClient(){}
}
