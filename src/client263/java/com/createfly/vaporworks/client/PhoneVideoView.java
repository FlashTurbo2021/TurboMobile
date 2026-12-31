package com.createfly.vaporworks.client;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Loads one frame at a time off the render thread and reuses the playback texture. */
final class PhoneVideoView {
    private static long scanned;
    private static List<String> files=List.of();
    private final Minecraft client=Minecraft.getInstance();
    private PhoneVideoFile.Reader video;
    private PhoneSmoothTexture texture;
    private NativeImage image;
    private Identifier id;
    private int generation,shown=-1;
    private long started,position;
    private boolean decoding;
    private String status="";

    static Path directory(){
        return Minecraft.getInstance().gameDirectory.toPath().resolve("videos");
    }

    static void invalidateFiles(){scanned=0;}

    static List<String> files(){
        long now=System.currentTimeMillis();
        if(now-scanned<2000)return files;
        scanned=now;
        try(var paths=Files.list(directory())){
            files=paths.filter(Files::isRegularFile).map(path->path.getFileName().toString())
                    .filter(name->name.toLowerCase(Locale.ROOT).endsWith(".avi")&&name.contains("_phone_"))
                    .sorted(Comparator.reverseOrder()).toList();
        }catch(IOException error){files=List.of();}
        return files;
    }

    void load(Path path){
        open(CompletableFuture.supplyAsync(()->{
            try{return PhoneVideoFile.read(path);}
            catch(IOException error){throw new CompletionException(error);}
        },Util.ioPool()));
    }

    void load(CompletableFuture<byte[]> contents){
        open(contents.thenApplyAsync(bytes->{
            try{return new PhoneVideoFile.Reader(bytes);}
            catch(IOException error){throw new CompletionException(error);}
        },Util.ioPool()));
    }

    private void open(CompletableFuture<PhoneVideoFile.Reader> source){
        close();
        int token=generation;
        status="Открывается видео…";
        source.whenComplete((reader,error)->client.execute(()->{
            if(token!=generation)return;
            if(error!=null){status=failure(error);return;}
            video=reader;
            status="";
        }));
    }

    boolean ready(){return video!=null;}

    void toggle(){
        if(video==null)return;
        if(started!=0){
            position=elapsed();
            started=0;
        }else{
            if(position>=video.duration())position=0;
            started=System.nanoTime();
        }
    }

    void pause(){
        if(started!=0)toggle();
    }

    private long elapsed(){
        return position+(started==0?0:(System.nanoTime()-started)/1_000_000);
    }

    private void requestFrame(int index){
        if(decoding||shown==index)return;
        int token=generation;
        var source=video;
        decoding=true;
        Util.ioPool().execute(()->{
            try{
                var frame=source.frame(index);
                client.execute(()->{if(token==generation)upload(frame,index);});
            }catch(IOException | RuntimeException error){
                client.execute(()->{
                    if(token!=generation)return;
                    video=null;
                    status=failure(error);
                    decoding=false;
                });
            }
        });
    }

    private void upload(BufferedImage frame,int index){
        int w=frame.getWidth(),h=frame.getHeight();
        boolean first=texture==null;
        if(first)image=new NativeImage(w,h,false);
        int[] pixels=frame.getRGB(0,0,w,h,null,0,w);
        for(int y=0;y<h;y++)for(int x=0;x<w;x++)image.setPixel(x,y,pixels[y*w+x]);
        if(first){
            texture=new PhoneSmoothTexture("Phone video",image);
            id=Identifier.fromNamespaceAndPath("vaporworks","phone_video/"+UUID.randomUUID());
            client.getTextureManager().register(id,texture);
        }else texture.upload();
        shown=index;
        decoding=false;
    }

    void draw(GuiGraphicsExtractor graphics,int x,int y,int w,int h,PhoneTheme theme){
        if(video==null){
            PhoneTypography.centered(graphics,client.font,status,x+w/2,y+h/2,11,w,theme.muted());
            return;
        }
        long at=Math.min(elapsed(),video.duration());
        if(at==video.duration()){position=at;started=0;}
        requestFrame(video.index(at));
        if(id!=null){
            int width=image.getWidth(),height=image.getHeight();
            float scale=Math.min(w/(float)width,(h-20)/(float)height);
            int dw=Math.max(1,Math.round(width*scale)),dh=Math.max(1,Math.round(height*scale));
            int dx=x+(w-dw)/2,dy=y+(h-20-dh)/2;
            graphics.blit(RenderPipelines.GUI_TEXTURED,id,dx,dy,0,0,dw,dh,width,height,width,height,-1);
        }
        PhoneButton.rounded(graphics,x,y+h-18,w,3,1,theme.card());
        if(at>0)PhoneButton.rounded(graphics,x,y+h-18,(int)(w*at/video.duration()),3,1,theme.accent());
        PhoneTypography.centered(graphics,client.font,time(at)+" / "+time(video.duration()),
                x+w/2,y+h-11,9,w,theme.muted());
    }

    private static String time(long millis){
        long seconds=millis/1000;
        return "%d:%02d".formatted(seconds/60,seconds%60);
    }

    static String failure(Throwable error){
        if(error instanceof CompletionException&&error.getCause()!=null)error=error.getCause();
        return error instanceof IOException&&error.getMessage()!=null?error.getMessage():"Не удалось открыть видео";
    }

    void close(){
        generation++;
        if(id!=null)client.getTextureManager().release(id);
        id=null;texture=null;image=null;video=null;
        decoding=false;shown=-1;position=started=0;status="";
    }
}
