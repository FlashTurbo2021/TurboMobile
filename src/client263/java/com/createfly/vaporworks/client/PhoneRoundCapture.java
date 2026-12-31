package com.createfly.vaporworks.client;

import com.createfly.vaporworks.clientonly.RoundMessages;
import com.mojang.blaze3d.pipeline.RenderTarget;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.util.Util;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

/** Records a short square clip from the same world view the player sees. */
final class PhoneRoundCapture implements AutoCloseable {
    private final Minecraft client;
    private final BiConsumer<byte[], Throwable> finished;
    private final PhoneMediaAudio.Recording microphone = new PhoneMediaAudio.Recording(RoundMessages.SECONDS);
    private final BufferedImage[] samples = new BufferedImage[RoundMessages.COUNT];
    private long started;
    private int next;
    private CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);
    private boolean finalizing, closed;

    PhoneRoundCapture(Minecraft client, BiConsumer<byte[], Throwable> finished) {
        this.client = client;
        this.finished = finished;
    }

    void accept(RenderTarget target) {
        if (closed || finalizing) return;
        long now = System.nanoTime();
        if (started == 0) started = now;
        int sample = (int) TimeUnit.NANOSECONDS.toMillis(now - started) / RoundMessages.INTERVAL_MS;
        if (sample >= RoundMessages.COUNT) {
            finish();
            return;
        }
        if (target == null || sample < next || !pending.isDone()) return;
        next = sample + 1;
        var crop = PhoneCameraCapture.Crop.center(target, 1, 1);
        var read = new CompletableFuture<Void>();
        pending = read;
        try {
            Screenshot.takeScreenshot(target, image -> Util.ioPool().execute(() -> {
                try (image) {
                    samples[sample] = PhoneCameraCapture.videoFrame(image, crop, RoundMessages.MAX_EDGE);
                    read.complete(null);
                } catch (RuntimeException error) {
                    read.completeExceptionally(error);
                }
            }));
        } catch (RuntimeException error) {
            read.completeExceptionally(error);
        }
    }

    private void finish() {
        finalizing = true;
        var audio = microphone.result.completeOnTimeout(new byte[0], 350, TimeUnit.MILLISECONDS)
                .exceptionally(error -> new byte[0]);
        pending.thenCombineAsync(audio, (ignored, sound) -> {
            var first = Arrays.stream(samples).filter(java.util.Objects::nonNull).findFirst().orElse(null);
            if (first == null) throw new CompletionException(new java.io.IOException("Камера не передала кадры"));
            var frames = new ArrayList<BufferedImage>(samples.length);
            var last = first;
            for (var frame : samples) {
                if (frame != null) last = frame;
                frames.add(last);
            }
            try {
                return sound.length == RoundMessages.SECONDS * RoundMessages.AUDIO_RATE
                        ? RoundMessages.encode(frames, sound) : RoundMessages.encode(frames);
            } catch (java.io.IOException error) {
                throw new CompletionException(error);
            }
        }, Util.ioPool()).whenComplete((bytes, error) -> client.execute(() -> {
            if (!closed) finished.accept(bytes, error);
            close();
        }));
    }

    @Override public void close() {
        closed = true;
        microphone.close();
    }
}
