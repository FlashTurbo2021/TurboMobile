package com.createfly.vaporworks.client;

import javax.imageio.ImageIO;
import javax.imageio.IIOImage;
import javax.imageio.ImageWriteParam;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;

/** A streaming Motion JPEG AVI file. The frame index is written when recording stops. */
final class PhoneVideoFile implements AutoCloseable {
    static final int FPS = 10;
    static final int MAX_SECONDS = 60;
    private static final int MAX_LOCAL_BYTES = 64_000_000;
    private final RandomAccessFile file;
    private final Path temporary, destination;
    private final long totalFrames, streamFrames, moviSize;
    private final int fps;
    private final float quality;
    private final ArrayList<Index> frames = new ArrayList<>();
    private byte[] lastFrame;

    private record Index(int offset, int size) {}

    PhoneVideoFile(Path destination, int width, int height) throws IOException {
        this(destination, width, height, FPS, .75f);
    }

    private PhoneVideoFile(Path destination, int width, int height, int fps, float quality) throws IOException {
        this.destination = destination;
        this.fps = fps;
        this.quality = quality;
        Files.createDirectories(destination.getParent());
        temporary = Files.createTempFile(destination.getParent(), ".phone-", ".avi.part");
        try {
            file = new RandomAccessFile(temporary.toFile(), "rw");
        } catch (IOException error) {
            Files.deleteIfExists(temporary);
            throw error;
        }
        try {
            fourcc("RIFF"); integer(0); fourcc("AVI ");
            long header = startList("hdrl");
            fourcc("avih"); integer(56);
            integer(1_000_000 / fps); integer(0); integer(0); integer(0x10);
            totalFrames = file.getFilePointer();
            integer(0); integer(0); integer(1); integer(width * height * 3);
            integer(width); integer(height); integer(0); integer(0); integer(0); integer(0);

            long stream = startList("strl");
            fourcc("strh"); integer(56); fourcc("vids"); fourcc("MJPG");
            integer(0); integer(0); integer(0); integer(1); integer(fps); integer(0);
            streamFrames = file.getFilePointer();
            integer(0); integer(width * height * 3); integer(-1); integer(0);
            small(0); small(0); small(width); small(height);

            fourcc("strf"); integer(40); integer(40); integer(width); integer(height);
            small(1); small(24); fourcc("MJPG"); integer(width * height * 3);
            integer(0); integer(0); integer(0); integer(0);
            patchSize(stream);
            patchSize(header);
            moviSize = startList("movi");
        } catch (IOException error) {
            close();
            throw error;
        }
    }

    void frame(BufferedImage image, int index) throws IOException {
        if (index >= fps * MAX_SECONDS || index < frames.size()) return;
        var buffer = new ByteArrayOutputStream();
        var writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (var output = new javax.imageio.stream.MemoryCacheImageOutputStream(buffer)) {
            writer.setOutput(output);
            var settings = writer.getDefaultWriteParam();
            settings.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            settings.setCompressionQuality(quality);
            writer.write(null, new IIOImage(image, null, null), settings);
        } finally {
            writer.dispose();
        }
        byte[] current = buffer.toByteArray();
        while (frames.size() < index) append(lastFrame == null ? current : lastFrame);
        append(current);
        lastFrame = current;
    }

    Path finish(int expectedFrames) throws IOException {
        if (frames.isEmpty()) throw new IOException("No video frames");
        while (frames.size() < Math.min(fps * MAX_SECONDS, expectedFrames)) append(lastFrame);
        patchSize(moviSize);
        fourcc("idx1"); integer(frames.size() * 16);
        for (Index frame : frames) {
            fourcc("00dc"); integer(0x10); integer(frame.offset()); integer(frame.size());
        }
        patch(totalFrames, frames.size());
        patch(streamFrames, frames.size());
        patchSize(4);
        file.close();
        return Files.move(temporary, destination);
    }

    private void append(byte[] jpeg) throws IOException {
        frames.add(new Index((int) (file.getFilePointer() - moviSize - 4), jpeg.length));
        fourcc("00dc"); integer(jpeg.length); file.write(jpeg);
        if ((jpeg.length & 1) != 0) file.write(0);
    }

    private long startList(String type) throws IOException {
        fourcc("LIST");
        long offset = file.getFilePointer();
        integer(0); fourcc(type);
        return offset;
    }

    private void patchSize(long offset) throws IOException {
        patch(offset, (int) (file.getFilePointer() - offset - 4));
    }

    private void patch(long offset, int value) throws IOException {
        long current = file.getFilePointer();
        file.seek(offset);
        integer(value);
        file.seek(current);
    }

    private void fourcc(String value) throws IOException { file.writeBytes(value); }
    private void integer(int value) throws IOException { file.writeInt(Integer.reverseBytes(value)); }
    private void small(int value) throws IOException { file.writeShort(Short.reverseBytes((short) value)); }

    @Override public void close() throws IOException {
        try {
            file.close();
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static Reader read(Path path) throws IOException {
        try (var stream = Files.newInputStream(path)) {
            return new Reader(stream.readNBytes(MAX_LOCAL_BYTES + 1));
        }
    }

    static byte[] forSharing(Path path, int limit) throws IOException {
        var source = read(path);
        if (source.bytes.length <= limit) return source.bytes;
        var directory = Files.createTempDirectory("turbomobile-video-");
        var output = directory.resolve("clip.avi");
        try {
            for (var profile : new int[][]{{288, 10, 57}, {224, 5, 48}, {160, 5, 40}, {112, 4, 37}}) {
                int edge = profile[0], fps = profile[1];
                float scale = Math.min(1, edge / (float) Math.max(source.width, source.height));
                int width = Math.max(1, Math.round(scale * source.width));
                int height = Math.max(1, Math.round(scale * source.height));
                int count = Math.ceilDiv((int) (source.duration() * fps), 1000);
                boolean fits = true;
                try (var clip = new PhoneVideoFile(output, width, height, fps, profile[2] / 100f)) {
                    for (int i = 0; i < count; i++) {
                        var frame = source.frame(source.index(i * 1000L / fps));
                        var resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
                        var graphics = resized.createGraphics();
                        try {
                            graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                            graphics.drawImage(frame, 0, 0, width, height, null);
                        } finally {
                            graphics.dispose();
                        }
                        clip.frame(resized, i);
                        if (clip.file.length() + 8 + count * 16 > limit) {
                            fits = false;
                            break;
                        }
                    }
                    if (fits) {
                        clip.finish(count);
                        return Files.readAllBytes(output);
                    }
                }
            }
            throw new IOException("Видео слишком большое для MAX");
        } finally {
            Files.deleteIfExists(output);
            Files.deleteIfExists(directory);
        }
    }

    static final class Reader {
        private final byte[] bytes;
        private final ArrayList<Index> frames = new ArrayList<>();
        private final int width, height, micros;

        Reader(byte[] bytes) throws IOException {
            this.bytes = bytes;
            if (bytes.length < 88 || bytes.length > MAX_LOCAL_BYTES || !tag(0, "RIFF")
                    || number(4) != bytes.length - 8 || !tag(8, "AVI ") || !tag(12, "LIST")
                    || !tag(20, "hdrl") || !tag(24, "avih") || number(28) != 56) throw invalid();
            micros = number(32);
            int count = number(48);
            width = number(64);
            height = number(68);
            if ((micros != 100_000 && micros != 200_000 && micros != 250_000) || number(56) != 1
                    || count < 1 || count * (long) micros > MAX_SECONDS * 1_000_000L
                    || width < 1 || width > 384 || height < 1 || height > 384) throw invalid();
            int movie = next(12, bytes.length);
            int end = next(movie, bytes.length);
            if (!tag(movie, "LIST") || end < movie + 12 || !tag(movie + 8, "movi")) throw invalid();
            for (int at = movie + 12; at < end;) {
                int after = next(at, end);
                int length = number(at + 4);
                if (!tag(at, "00dc") || length < 4 || frames.size() >= count
                        || bytes[at + 8] != (byte) 0xff || bytes[at + 9] != (byte) 0xd8
                        || bytes[at + 6 + length] != (byte) 0xff || bytes[at + 7 + length] != (byte) 0xd9) throw invalid();
                frames.add(new Index(at + 8, length));
                at = after;
            }
            if (frames.size() != count) throw invalid();
        }

        long duration() { return micros * (long) frames.size() / 1000; }
        int index(long millis) { return (int) Math.clamp(millis * 1000 / micros, 0, frames.size() - 1); }

        BufferedImage frame(int index) throws IOException {
            var frame = frames.get(index);
            try (var input = new javax.imageio.stream.MemoryCacheImageInputStream(
                    new ByteArrayInputStream(bytes, frame.offset(), frame.size()))) {
                var reader = ImageIO.getImageReadersByFormatName("jpeg").next();
                try {
                    reader.setInput(input);
                    if (reader.getWidth(0) != width || reader.getHeight(0) != height) throw invalid();
                    return reader.read(0);
                } finally {
                    reader.dispose();
                }
            }
        }

        private int next(int offset, int end) throws IOException {
            if (offset > end - 8) throw invalid();
            int length = number(offset + 4);
            long next = (long) offset + 8 + length + (length & 1);
            if (length < 0 || next > end) throw invalid();
            return (int) next;
        }

        private int number(int offset) {
            return (bytes[offset] & 255) | ((bytes[offset + 1] & 255) << 8)
                    | ((bytes[offset + 2] & 255) << 16) | ((bytes[offset + 3] & 255) << 24);
        }

        private boolean tag(int offset, String value) {
            if (offset < 0 || offset > bytes.length - 4) return false;
            for (int i = 0; i < 4; i++) if (bytes[offset + i] != value.charAt(i)) return false;
            return true;
        }

        private static IOException invalid() { return new IOException("Видео недоступно или повреждено"); }
    }
}
