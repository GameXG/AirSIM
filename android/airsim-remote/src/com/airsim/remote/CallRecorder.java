package com.airsim.remote;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.time.Instant;
import java.util.Arrays;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Taps the already-established 8 kHz PCM call in both directions into two
 * app-private WAV tracks. Audio threads only enqueue bounded copies; a writer
 * thread owns the files.
 */
public final class CallRecorder {
    private static final int SAMPLE_RATE = 8_000;
    private static final int MAX_QUEUE = 512;
    private static final long MAX_DURATION_MS = 2L * 60 * 60 * 1000;
    private static final long MIN_FREE_BYTES = 50L * 1024 * 1024;

    public interface Listener {
        void onState(String state);
    }

    public static final class Config {
        public final String callId;
        public final String agentId;
        public final String number;
        public final String direction;
        public final int slotIndex;
        public final String transport;
        public final long startedAtMs;

        public Config(String callId, String agentId, String number, String direction,
                      int slotIndex, String transport, long startedAtMs) {
            this.callId = callId == null ? "" : callId;
            this.agentId = agentId == null ? "" : agentId;
            this.number = number == null ? "" : number;
            this.direction = direction == null ? "" : direction;
            this.slotIndex = slotIndex;
            this.transport = transport == null ? "" : transport;
            this.startedAtMs = startedAtMs > 0 ? startedAtMs : System.currentTimeMillis();
        }
    }

    private static final Frame POISON = new Frame(false, new byte[0]);

    private final Context context;
    private final Config config;
    private final Listener listener;
    private final LinkedBlockingQueue<Frame> queue = new LinkedBlockingQueue<>(MAX_QUEUE);
    private volatile boolean active;
    private boolean closed;
    private Thread writer;
    private File directory;
    private WavWriter uplink;
    private WavWriter downlink;
    private long uplinkBytes;
    private long downlinkBytes;

    public CallRecorder(Context context, Config config, Listener listener) {
        this.context = context.getApplicationContext();
        this.config = config;
        this.listener = listener;
    }

    public synchronized void start() throws Exception {
        if (active) return;
        File root = RecordingStore.root(context);
        if (!root.exists() && !root.mkdirs()) throw new Exception("无法创建录音目录");
        if (root.getUsableSpace() < MIN_FREE_BYTES) throw new Exception("存储空间不足");
        directory = RecordingStore.directory(context, config.callId);
        try {
            if (!directory.mkdirs()) throw new Exception("无法创建通话录音目录");
            uplink = new WavWriter(new File(directory, "uplink.wav"), SAMPLE_RATE, 1);
            downlink = new WavWriter(new File(directory, "downlink.wav"), SAMPLE_RATE, 1);
            writeMeta(false);
        } catch (Exception failure) {
            closeWriters();
            if (directory != null) {
                File[] files = directory.listFiles();
                if (files != null) for (File file : files) file.delete();
                directory.delete();
                directory = null;
            }
            throw failure;
        }
        active = true;
        writer = new Thread(this::writeLoop, "airsim-remote-recorder");
        writer.start();
        listener.onState("正在录音");
    }

    public boolean isActive() {
        return active;
    }

    /** Non-blocking; the audio thread must never wait on storage. */
    public void write(boolean uplink, byte[] data, int count) {
        if (!active || data == null || count <= 0) return;
        Frame frame = new Frame(uplink, Arrays.copyOf(data, count));
        if (!queue.offer(frame)) {
            stopWithState("录音已停止：写入过载");
        }
    }

    public void writeSilence(boolean uplink, int count) {
        if (!active || count <= 0) return;
        if (!queue.offer(new Frame(uplink, new byte[count]))) {
            stopWithState("录音已停止：写入过载");
        }
    }

    public synchronized void stop() {
        if (closed) return;
        closed = true;
        active = false;
        try {
            if (!queue.offer(POISON, 1, TimeUnit.SECONDS)) {
                queue.clear();
                queue.offer(POISON);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            queue.clear();
            queue.offer(POISON);
        }
        Thread thread = writer;
        writer = null;
        if (thread != null) {
            try { thread.join(2_000); } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
            }
        }
        closeWriters();
        finishMeta();
        RecordingStore.prune(context);
    }

    private void stopWithState(String state) {
        synchronized (this) {
            if (!active) return;
            active = false;
        }
        listener.onState(state);
        queue.clear();
        queue.offer(POISON);
        // The writer thread closes the files after draining; stop() on the
        // call path will join it and write the final metadata.
    }

    private void writeLoop() {
        try {
            while (true) {
                Frame frame = queue.take();
                if (frame == POISON) break;
                if (frame.uplink) {
                    if (uplink != null) uplink.write(frame.data, frame.data.length);
                    uplinkBytes += frame.data.length;
                } else {
                    if (downlink != null) downlink.write(frame.data, frame.data.length);
                    downlinkBytes += frame.data.length;
                }
                if (System.currentTimeMillis() - config.startedAtMs > MAX_DURATION_MS) {
                    listener.onState("录音已停止：达到 2 小时上限");
                    break;
                }
                if ((uplinkBytes + downlinkBytes) % (SAMPLE_RATE * 2 * 50) == 0
                        && directory != null && directory.getUsableSpace() < MIN_FREE_BYTES / 2) {
                    listener.onState("录音已停止：存储空间不足");
                    break;
                }
            }
        } catch (Exception error) {
            listener.onState("录音已停止：写入失败");
        } finally {
            active = false;
            // Closing here makes a process kill after a full queue leave a
            // readable WAV; stop() closes idempotently.
            closeWriters();
        }
    }

    private void closeWriters() {
        try { if (uplink != null) uplink.close(); } catch (Exception ignored) {}
        try { if (downlink != null) downlink.close(); } catch (Exception ignored) {}
        uplink = null;
        downlink = null;
    }

    private void writeMeta(boolean finished) {
        if (directory == null) return;
        try {
            long now = System.currentTimeMillis();
            JSONObject meta = new JSONObject()
                    .put("call_id", config.callId)
                    .put("agent_id", config.agentId)
                    .put("number", config.number)
                    .put("direction", config.direction)
                    .put("slot_index", config.slotIndex)
                    .put("transport", config.transport)
                    .put("started_at_ms", config.startedAtMs)
                    .put("started_at", Instant.ofEpochMilli(config.startedAtMs).toString())
                    .put("uplink_bytes", uplinkBytes)
                    .put("downlink_bytes", downlinkBytes);
            if (finished) {
                meta.put("ended_at_ms", now)
                        .put("ended_at", Instant.ofEpochMilli(now).toString())
                        .put("duration_ms", Math.max(0, now - config.startedAtMs));
            }
            RecordingStore.writeMeta(directory, meta);
        } catch (Exception ignored) {}
    }

    private void finishMeta() {
        writeMeta(true);
    }

    private static final class Frame {
        final boolean uplink;
        final byte[] data;

        Frame(boolean uplink, byte[] data) {
            this.uplink = uplink;
            this.data = data;
        }
    }
}
