package com.createfly.vaporworks.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.util.Util;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Local photo and video output. A single asynchronous readback can be in flight per recording. */
final class PhoneCameraCapture {
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss");
    private static final long FRAME_TIME = 1_000_000_000L / PhoneVideoFile.FPS;
    private static final System.Logger LOG = System.getLogger(PhoneCameraCapture.class.getName());
    private final Minecraft client;
    private final Consumer<String> saved;
    private final Consumer<String> videoSaved;
    private boolean photoRequested, savingPhoto, savingVideo;
    private Recording recording;
    private String status = "";

    enum Zoom {
        WIDE("0.5×", .5), NORMAL("1×", 1), TELE("2×", 2);

        final String label;
        private final double factor;

        Zoom(String label, double factor) {
            this.label = label;
            this.factor = factor;
        }

        float fov(float normalFov) {
            return (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(normalFov / 2)) / factor));
        }
    }

    record Crop(int x, int y, int width, int height) {
        static Crop center(RenderTarget frame, int ratioWidth, int ratioHeight) {
            int unit = Math.min(frame.width / ratioWidth, frame.height / ratioHeight);
            int width = ratioWidth * unit, height = ratioHeight * unit;
            return new Crop((frame.width - width) / 2, (frame.height - height) / 2, width, height);
        }

        static Crop center(RenderTarget frame, float aspect) {
            int width = Math.min(frame.width, Math.max(1, Math.round(frame.height * aspect)));
            int height = Math.min(frame.height, Math.max(1, Math.round(frame.width / aspect)));
            return new Crop((frame.width - width) / 2, (frame.height - height) / 2, width, height);
        }
    }

    private static final class Recording {
        final Path path;
        final long started;
        int nextIndex;
        PhoneVideoFile video;
        CompletableFuture<Void> pending = CompletableFuture.completedFuture(null);

        Recording(Path path) {
            this.path = path;
            started = System.nanoTime();
        }

        int index(long now) {
            return (int) Math.max(0, (now - started) / FRAME_TIME);
        }
    }

    PhoneCameraCapture(Minecraft client, Consumer<String> saved) {
        this(client, saved, ignored -> {});
    }

    PhoneCameraCapture(Minecraft client, Consumer<String> saved, Consumer<String> videoSaved) {
        this.client = client;
        this.saved = saved;
        this.videoSaved = videoSaved;
    }

    boolean recording() { return recording != null; }
    boolean busy() { return recording != null || savingPhoto || savingVideo; }

    String status() {
        if (recording != null) {
            int seconds = Math.min(PhoneVideoFile.MAX_SECONDS, recording.index(System.nanoTime()) / PhoneVideoFile.FPS);
            return "● %02d:%02d".formatted(seconds / 60, seconds % 60);
        }
        return status;
    }

    void shoot(boolean videoMode) {
        if (recording != null) stopVideo();
        else if (!busy()) {
            if (videoMode) recording = new Recording(path("videos", "avi"));
            else {
                photoRequested = savingPhoto = true;
                status = "Сохранение…";
            }
        }
    }

    void accept(RenderTarget target, Crop crop) {
        if (photoRequested) savePhoto(target, crop);
        if (recording == null) return;
        int index = recording.index(System.nanoTime());
        if (index >= PhoneVideoFile.MAX_SECONDS * PhoneVideoFile.FPS
                || recording.pending.isCompletedExceptionally()) stopVideo();
        else if (index >= recording.nextIndex && recording.pending.isDone()) sampleVideo(target, crop, index);
    }

    void unavailable() {
        if (photoRequested) {
            photoRequested = savingPhoto = false;
            status = "Снимок недоступен";
        }
        if (recording != null && recording.index(System.nanoTime()) >= PhoneVideoFile.MAX_SECONDS * PhoneVideoFile.FPS) {
            stopVideo();
        }
    }

    void close() {
        photoRequested = false;
        stopVideo();
    }

    private Path path(String folder, String extension) {
        String file = LocalDateTime.now().format(FILE_TIME) + "_phone_"
                + UUID.randomUUID().toString().substring(0, 8) + "." + extension;
        return client.gameDirectory.toPath().resolve(folder).resolve(file);
    }

    private void savePhoto(RenderTarget target, Crop crop) {
        photoRequested = false;
        Path destination = path("screenshots", "png");
        try {
            Screenshot.takeScreenshot(target, image -> Util.ioPool().execute(() -> {
                try (image; var picture = new NativeImage(image.format(), crop.width, crop.height, false)) {
                    Files.createDirectories(destination.getParent());
                    image.copyRect(picture, crop.x, crop.y, 0, 0, crop.width, crop.height, false, false);
                    picture.writeToFile(destination);
                    client.execute(() -> {
                        savingPhoto = false;
                        status = "Фото сохранено";
                        saved.accept(destination.getFileName().toString());
                    });
                } catch (IOException | RuntimeException error) {
                    client.execute(() -> photoFailed(error));
                }
            }));
        } catch (RuntimeException error) {
            photoFailed(error);
        }
    }

    private void photoFailed(Exception error) {
        LOG.log(System.Logger.Level.WARNING, "Phone photo could not be saved", error);
        savingPhoto = false;
        status = "Снимок недоступен";
    }

    private void sampleVideo(RenderTarget target, Crop crop, int index) {
        Recording active = recording;
        active.nextIndex = index + 1;
        var written = new CompletableFuture<Void>();
        active.pending = written;
        try {
            Screenshot.takeScreenshot(target, image -> Util.ioPool().execute(() -> {
                try (image) {
                    var frame = videoFrame(image, crop, 384);
                    if (active.video == null) active.video = new PhoneVideoFile(active.path, frame.getWidth(), frame.getHeight());
                    active.video.frame(frame, index);
                    written.complete(null);
                } catch (IOException | RuntimeException error) {
                    written.completeExceptionally(error);
                }
            }));
        } catch (RuntimeException error) {
            written.completeExceptionally(error);
        }
    }

    static BufferedImage videoFrame(NativeImage image, Crop crop, int maxEdge) {
        double scale = Math.min(1, (double) maxEdge / Math.max(crop.width, crop.height));
        int width = Math.max(1, (int) Math.round(crop.width * scale));
        int height = Math.max(1, (int) Math.round(crop.height * scale));
        var frame = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) {
            int sourceY = crop.y + y * crop.height / height;
            for (int x = 0; x < width; x++) {
                int sourceX = crop.x + x * crop.width / width;
                frame.setRGB(x, y, image.getPixel(sourceX, sourceY));
            }
        }
        return frame;
    }

    private void stopVideo() {
        Recording active = recording;
        if (active == null) return;
        int expectedFrames = Math.max(1, active.index(System.nanoTime()) + 1);
        recording = null;
        savingVideo = true;
        status = "Сохранение…";
        active.pending.whenCompleteAsync((ignored, failure) -> {
            try (var video = active.video) {
                if (failure != null) throw new IOException("Video frame unavailable", failure);
                if (video == null) throw new IOException("No video frames");
                video.finish(expectedFrames);
                client.execute(() -> {
                    status = "Видео сохранено в галерею";
                    PhoneVideoView.invalidateFiles();
                    videoSaved.accept(active.path.getFileName().toString());
                });
            } catch (IOException | RuntimeException error) {
                LOG.log(System.Logger.Level.WARNING, "Phone video could not be saved", error);
                client.execute(() -> status = "Видео недоступно");
            } finally {
                client.execute(() -> savingVideo = false);
            }
        }, Util.ioPool());
    }
}
