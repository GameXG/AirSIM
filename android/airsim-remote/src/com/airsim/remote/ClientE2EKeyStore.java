package com.airsim.remote;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Private E2E SMS keys negotiated for each paired Android agent.
 *
 * The current key is kept for new SMS; previous keys are retained briefly so a
 * delayed encrypted push from just before a re-pairing can still be read.
 */
public final class ClientE2EKeyStore {
    private static final String FILE = "airsim_remote_e2e_sms";
    private static final String PREFIX = "agent:";
    private static final long HISTORY_LIFETIME_MS = 7L * 24 * 60 * 60 * 1000;
    private static final int MAX_RECORDS = 4;
    private static final Object LOCK = new Object();

    private final SharedPreferences preferences;

    public ClientE2EKeyStore(Context context) {
        preferences = context.getApplicationContext()
                .getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public static final class Record {
        public final byte[] key;
        public final String deviceId;

        Record(byte[] key, String deviceId) {
            this.key = key;
            this.deviceId = deviceId;
        }
    }

    public void save(String agentId, byte[] key, String deviceId) {
        if (agentId == null || agentId.isBlank() || key == null || key.length != E2ESMS.KEY_BYTES
                || deviceId == null || deviceId.isBlank()) {
            throw new IllegalArgumentException("invalid E2E key record");
        }
        synchronized (LOCK) {
            List<JSONObject> values = read(agentId);
            String encoded = E2ESMS.base64URL(key);
            long now = System.currentTimeMillis();
            List<JSONObject> next = new ArrayList<>();
            try {
                next.add(new JSONObject()
                        .put("key", encoded)
                        .put("device_id", deviceId)
                        .put("created_at", now));
                for (JSONObject existing : values) {
                    if (!agentId.equals(existing.optString("agent_id", agentId))) continue;
                    if (encoded.equals(existing.optString("key", ""))
                            && deviceId.equals(existing.optString("device_id", ""))) {
                        continue;
                    }
                    long created = existing.optLong("created_at", now);
                    if (now - created <= HISTORY_LIFETIME_MS) {
                        next.add(existing);
                    }
                }
            } catch (Exception impossible) {
                throw new IllegalStateException(impossible);
            }
            write(agentId, next.subList(0, Math.min(MAX_RECORDS, next.size())));
        }
    }

    public List<Record> records(String agentId) {
        List<Record> result = new ArrayList<>();
        if (agentId == null || agentId.isBlank()) return result;
        synchronized (LOCK) {
            long now = System.currentTimeMillis();
            for (JSONObject value : read(agentId)) {
                long created = value.optLong("created_at", 0);
                if (created > 0 && now - created > HISTORY_LIFETIME_MS) continue;
                try {
                    byte[] key = E2ESMS.decodeBase64URL(value.optString("key", ""));
                    String deviceId = value.optString("device_id", "");
                    if (key.length == E2ESMS.KEY_BYTES && !deviceId.isBlank()) {
                        result.add(new Record(key, deviceId));
                    }
                } catch (Exception ignored) {
                    // A corrupt record is not a reason to accept plaintext.
                }
            }
        }
        return result;
    }

    public boolean hasKey(String agentId) {
        return !records(agentId).isEmpty();
    }

    public void remove(String agentId) {
        if (agentId == null || agentId.isBlank()) return;
        synchronized (LOCK) {
            preferences.edit().remove(PREFIX + agentId).commit();
        }
    }

    public void removeAll() {
        synchronized (LOCK) {
            SharedPreferences.Editor editor = preferences.edit();
            for (String key : preferences.getAll().keySet()) {
                if (key.startsWith(PREFIX)) editor.remove(key);
            }
            editor.commit();
        }
    }

    private List<JSONObject> read(String agentId) {
        List<JSONObject> result = new ArrayList<>();
        String encoded = preferences.getString(PREFIX + agentId, "");
        if (encoded == null || encoded.isBlank()) return result;
        try {
            JSONArray array = new JSONArray(encoded);
            for (int index = 0; index < array.length(); index++) {
                JSONObject value = array.optJSONObject(index);
                if (value != null) result.add(value);
            }
        } catch (Exception ignored) {}
        return result;
    }

    private void write(String agentId, List<JSONObject> values) {
        JSONArray array = new JSONArray();
        for (JSONObject value : values) array.put(value);
        preferences.edit().putString(PREFIX + agentId, array.toString()).commit();
    }
}
