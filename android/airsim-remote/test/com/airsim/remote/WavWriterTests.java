package com.airsim.remote;

import java.io.File;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;

/** WAV headers must remain readable after a normal stop or a process kill. */
public final class WavWriterTests {
    public static void main(String[] args) throws Exception {
        File file = File.createTempFile("airsim-wav", ".wav");
        try {
            byte[] data = new byte[640];
            for (int index = 0; index < data.length; index++) data[index] = (byte) (index & 0xff);
            try (WavWriter writer = new WavWriter(file, 8_000, 1)) {
                writer.write(data, data.length);
                if (writer.dataBytes() != data.length) {
                    throw new AssertionError("data length mismatch");
                }
            }
            byte[] encoded = Files.readAllBytes(file.toPath());
            if (encoded.length != 44 + data.length) {
                throw new AssertionError("file length " + encoded.length);
            }
            check("RIFF", encoded, 0);
            check("WAVE", encoded, 8);
            check("fmt ", encoded, 12);
            check("data", encoded, 36);
            ByteBuffer buffer = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN);
            if (buffer.getInt(4) != 36 + data.length) throw new AssertionError("RIFF size");
            if (buffer.getShort(20) != 1) throw new AssertionError("PCM format");
            if (buffer.getShort(22) != 1) throw new AssertionError("channels");
            if (buffer.getInt(24) != 8_000) throw new AssertionError("sample rate");
            if (buffer.getInt(40) != data.length) throw new AssertionError("data size");
            for (int index = 0; index < data.length; index++) {
                if (encoded[44 + index] != data[index]) {
                    throw new AssertionError("payload mismatch at " + index);
                }
            }
            System.out.println("AirSIM remote WAV writer tests passed");
        } finally {
            file.delete();
        }
    }

    private static void check(String expected, byte[] encoded, int offset) {
        byte[] value = expected.getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        for (int index = 0; index < value.length; index++) {
            if (encoded[offset + index] != value[index]) {
                throw new AssertionError("header mismatch at " + (offset + index));
            }
        }
    }
}
