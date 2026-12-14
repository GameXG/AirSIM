package com.airsim.remote;

import android.content.Context;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** App-private call recordings; no media, number or key leaves the device. */
public final class RecordingStore {
    private static final int MAX_RECORDINGS = 50;
    private static final long MAX_BYTES = 1024L * 1024 * 1024;

    private RecordingStore() {}

    public static File root(Context context) {
        return new File(context.getFilesDir(), "recordings");
    }

    public static File directory(Context context, String callId) {
        String safe = callId == null ? "call" : callId.replaceAll("[^A-Za-z0-9._-]", "_");
        if (safe.isEmpty()) safe = "call";
        File root = root(context);
        File target = new File(root, safe);
        if (target.exists()) target = new File(root, safe + "-" + System.currentTimeMillis());
        return target;
    }

    public static void writeMeta(File directory, JSONObject meta) {
        if (directory == null || meta == null) return;
        File temporary = new File(directory, "meta.json.tmp");
        File target = new File(directory, "meta.json");
        try (FileOutputStream output = new FileOutputStream(temporary)) {
            output.write(meta.toString().getBytes(StandardCharsets.UTF_8));
            output.getFD().sync();
        } catch (Exception ignored) {
            return;
        }
        if (!temporary.renameTo(target)) temporary.delete();
    }

    public static List<Entry> list(Context context) {
        List<Entry> result = new ArrayList<>();
        File root = root(context);
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs == null) return result;
        for (File dir : dirs) {
            try {
                File metaFile = new File(dir, "meta.json");
                if (!metaFile.isFile()) continue;
                String encoded = new String(java.nio.file.Files.readAllBytes(metaFile.toPath()),
                        StandardCharsets.UTF_8);
                Entry entry = new Entry(dir, new JSONObject(encoded));
                if (entry.uplink().isFile() || entry.downlink().isFile()) result.add(entry);
            } catch (Exception ignored) {
                // An interrupted/corrupt recording is not listed, never fabricated.
            }
        }
        result.sort(Comparator.comparingLong((Entry entry) -> entry.startedAt).reversed());
        return result;
    }

    public static void delete(Entry entry) {
        if (entry == null || entry.directory == null) return;
        File[] files = entry.directory.listFiles();
        if (files != null) for (File file : files) file.delete();
        entry.directory.delete();
    }

    public static void prune(Context context) {
        List<Entry> entries = list(context);
        long total = 0;
        for (int index = 0; index < entries.size(); index++) {
            Entry entry = entries.get(index);
            total += entry.bytes();
            if (index >= MAX_RECORDINGS || total > MAX_BYTES) {
                delete(entry);
            }
        }
    }

    public static final class Entry {
        public final File directory;
        public final String callId;
        public final String agentId;
        public final String number;
        public final String direction;
        public final String transport;
        public final int slotIndex;
        public final long startedAt;
        public final long durationMs;
        public final long uplinkBytes;
        public final long downlinkBytes;

        Entry(File directory, JSONObject meta) {
            this.directory = directory;
            callId = meta.optString("call_id", directory.getName());
            agentId = meta.optString("agent_id", "");
            number = meta.optString("number", "");
            direction = meta.optString("direction", "");
            transport = meta.optString("transport", "");
            slotIndex = meta.optInt("slot_index", -1);
            startedAt = meta.optLong("started_at_ms", 0);
            durationMs = meta.optLong("duration_ms", 0);
            uplinkBytes = meta.optLong("uplink_bytes", 0);
            downlinkBytes = meta.optLong("downlink_bytes", 0);
        }

        public File uplink() { return new File(directory, "uplink.wav"); }
        public File downlink() { return new File(directory, "downlink.wav"); }

        public long bytes() {
            return (uplink().isFile() ? uplink().length() : 0)
                    + (downlink().isFile() ? downlink().length() : 0);
        }

        public String title() {
            return number == null || number.isBlank() ? "未知号码" : number;
        }

        public String subtitle() {
            StringBuilder value = new StringBuilder();
            if (startedAt > 0) {
                value.append(java.time.format.DateTimeFormatter.ofPattern("MM-dd HH:mm")
                        .withZone(java.time.ZoneId.systemDefault())
                        .format(Instant.ofEpochMilli(startedAt)));
            }
            if (durationMs > 0) {
                if (value.length() > 0) value.append(" · ");
                long seconds = durationMs / 1000;
                value.append(String.format(java.util.Locale.ROOT, "%02d:%02d",
                        seconds / 60, seconds % 60));
            }
            if ("relay".equals(transport)) value.append(" · Relay");
            else if (!transport.isEmpty()) value.append(" · 局域网");
            if (slotIndex >= 0) value.append(" · SIM ").append(slotIndex + 1);
            if ("incoming".equals(direction)) value.append(" · 来电");
            else if ("outgoing".equals(direction)) value.append(" · 去电");
            return value.toString();
        }
    }
}
