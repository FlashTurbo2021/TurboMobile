package com.createfly.vaporworks.client;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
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
    private final RandomAccessFile file;
    private final Path temporary, destination;
    private final long totalFrames, streamFrames, moviSize;
    private final ArrayList<Index> frames = new ArrayList<>();
    private byte[] lastFrame;

    private record Index(int offset, int size) {}

    PhoneVideoFile(Path destination, int width, int height) throws IOException {
        this.destination = destination;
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
            integer(1_000_000 / FPS); integer(0); integer(0); integer(0x10);
            totalFrames = file.getFilePointer();
            integer(0); integer(0); integer(1); integer(width * height * 3);
            integer(width); integer(height); integer(0); integer(0); integer(0); integer(0);

            long stream = startList("strl");
            fourcc("strh"); integer(56); fourcc("vids"); fourcc("MJPG");
            integer(0); integer(0); integer(0); integer(1); integer(FPS); integer(0);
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
        if (index >= FPS * MAX_SECONDS || index < frames.size()) return;
        var buffer = new ByteArrayOutputStream();
        if (!ImageIO.write(image, "jpeg", buffer)) throw new IOException("No JPEG encoder");
        byte[] current = buffer.toByteArray();
        while (frames.size() < index) append(lastFrame == null ? current : lastFrame);
        append(current);
        lastFrame = current;
    }

    Path finish(int expectedFrames) throws IOException {
        if (frames.isEmpty()) throw new IOException("No video frames");
        while (frames.size() < Math.min(FPS * MAX_SECONDS, expectedFrames)) append(lastFrame);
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
}
