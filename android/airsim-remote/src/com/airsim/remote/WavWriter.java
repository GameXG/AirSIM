package com.airsim.remote;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;

/** Minimal PCM16 WAV writer with a refreshed RIFF header for interrupted calls. */
public final class WavWriter implements Closeable {
    private static final int HEADER_BYTES = 44;
    private final RandomAccessFile file;
    private final int sampleRate;
    private final int channels;
    private long dataBytes;
    private int writes;
    private boolean closed;

    public WavWriter(File target, int sampleRate, int channels) throws IOException {
        this.sampleRate = sampleRate;
        this.channels = channels;
        file = new RandomAccessFile(target, "rw");
        file.setLength(0);
        writeHeader();
    }

    public synchronized void write(byte[] data, int count) throws IOException {
        if (closed || data == null || count <= 0) return;
        file.seek(HEADER_BYTES + dataBytes);
        file.write(data, 0, count);
        dataBytes += count;
        if (++writes % 50 == 0) writeHeader();
    }

    public synchronized long dataBytes() {
        return dataBytes;
    }

    private void writeHeader() throws IOException {
        file.seek(0);
        writeAscii("RIFF");
        writeIntLE(36 + dataBytes);
        writeAscii("WAVE");
        writeAscii("fmt ");
        writeIntLE(16);
        writeShortLE(1);
        writeShortLE(channels);
        writeIntLE(sampleRate);
        writeIntLE(sampleRate * channels * 2);
        writeShortLE(channels * 2);
        writeShortLE(16);
        writeAscii("data");
        writeIntLE(dataBytes);
        file.seek(HEADER_BYTES + dataBytes);
    }

    private void writeAscii(String value) throws IOException {
        file.write(value.getBytes(java.nio.charset.StandardCharsets.US_ASCII));
    }

    private void writeIntLE(long value) throws IOException {
        file.write((int) (value & 0xff));
        file.write((int) ((value >> 8) & 0xff));
        file.write((int) ((value >> 16) & 0xff));
        file.write((int) ((value >> 24) & 0xff));
    }

    private void writeShortLE(int value) throws IOException {
        file.write(value & 0xff);
        file.write((value >> 8) & 0xff);
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        writeHeader();
        closed = true;
        file.close();
    }
}
