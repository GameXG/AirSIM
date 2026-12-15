package com.airsim.remote;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.util.Locale;
import java.util.UUID;

/**
 * Private storage for the client-owned Relay identity, mirroring the iPhone's
 * device secret + relay URL preferences. The secret is never displayed.
 */
public final class CloudRelayStore {
    private static final String FILE = "airsim_remote_cloud";
    private static final String KEY_URL = "relay_url";
    private static final String KEY_SECRET = "device_secret";
    private static final String KEY_REGISTERED_AT = "registered_at";
    private static final String KEY_LAST_ERROR = "last_error";
    private static final String KEY_PAIRING_CLIENT_ID = "pairing_client_id";
    private static final Object LOCK = new Object();

    private final Context context;
    private final SharedPreferences preferences;

    public CloudRelayStore(Context context) {
        this.context = context.getApplicationContext();
        preferences = this.context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public String relayUrl() {
        String value = preferences.getString(KEY_URL, "");
        return value == null ? "" : value;
    }

    public boolean configured() {
        try {
            return !CloudIdentity.normalizeRelayUrl(relayUrl()).isEmpty();
        } catch (Exception invalid) {
            return false;
        }
    }

    public String secret() {
        String value = preferences.getString(KEY_SECRET, "");
        return value == null ? "" : value;
    }

    public String ensureSecret() {
        synchronized (LOCK) {
            String value = secret();
            if (value != null && value.length() >= 16) return value;
            value = CloudIdentity.newSecret();
            preferences.edit().putString(KEY_SECRET, value).commit();
            return value;
        }
    }

    public String deviceId() {
        String value = secret();
        return value.length() < 16 ? "" : CloudIdentity.deviceId(value);
    }

    public String deviceIdHint() {
        String value = secret();
        return CloudIdentity.deviceIdHint(value.length() < 16 ? null : value);
    }

    /** Installation-scoped pairing record id; unrelated to the push/Relay identity. */
    public String pairingClientId() {
        synchronized (LOCK) {
            String value = preferences.getString(KEY_PAIRING_CLIENT_ID, "");
            if (value != null && value.length() == 36) {
                try {
                    UUID id = UUID.fromString(value);
                    if (id.version() == 4 && id.variant() == 2
                            && id.toString().equalsIgnoreCase(value)) return value;
                } catch (IllegalArgumentException ignored) {}
            }
            String generated = UUID.randomUUID().toString().toLowerCase(Locale.ROOT);
            preferences.edit().putString(KEY_PAIRING_CLIENT_ID, generated).commit();
            return generated;
        }
    }

    public void saveUrl(String raw) {
        String normalized = CloudIdentity.normalizeRelayUrl(raw);
        String previous = relayUrl();
        synchronized (LOCK) {
            preferences.edit()
                    .putString(KEY_URL, normalized)
                    .remove(KEY_LAST_ERROR)
                    .apply();
        }
        // E2E SMS keys belong to the Relay they were negotiated through.
        if (!previous.isEmpty() && !previous.equals(normalized)) {
            new ClientE2EKeyStore(context).removeAll();
        }
    }

    public JSONObject registration() throws Exception {
        return CloudIdentity.registration(relayUrl(), ensureSecret());
    }

    public JSONObject register() throws Exception {
        JSONObject registration = registration();
        JSONObject response = RelayApi.register(relayUrl(), registration);
        preferences.edit()
                .putLong(KEY_REGISTERED_AT, System.currentTimeMillis())
                .remove(KEY_LAST_ERROR)
                .apply();
        return response;
    }

    public String healthVersion() throws Exception {
        return RelayApi.healthVersion(relayUrl());
    }

    /** False on a missing/old Relay or a transient failure; never offer a key then. */
    public boolean supportsE2E() {
        if (!configured()) return false;
        try {
            return RelayApi.health(relayUrl()).e2eSms;
        } catch (Exception unavailable) {
            return false;
        }
    }

    public JSONObject status() throws Exception {
        return RelayApi.status(relayUrl(), deviceId(), ensureSecret());
    }

    public long registeredAt() {
        return preferences.getLong(KEY_REGISTERED_AT, 0L);
    }

    public String lastError() {
        String value = preferences.getString(KEY_LAST_ERROR, "");
        return value == null ? "" : value;
    }

    public void recordError(String error) {
        String safe = error == null ? "" : DebugRedact.safe(error);
        preferences.edit().putString(KEY_LAST_ERROR, safe).apply();
    }

    /**
     * True when the host's stored Relay credentials belong to the currently
     * configured client identity. Legacy pairings (no client-owned Relay) are
     * accepted as-is.
     */
    public static boolean isHostCurrent(Context context, RemoteHost host) {
        if (host == null || !host.hasRelay()) return false;
        CloudRelayStore cloud = new CloudRelayStore(context);
        if (!cloud.configured()) return true; // legacy host-shared identity
        String deviceId = cloud.deviceId();
        return cloud.relayUrl().equals(host.relayUrl)
                && !deviceId.isEmpty()
                && deviceId.equals(host.relayDeviceId);
    }

    /** Keep legacy diagnostics from writing pairing secrets or SMS text. */
    private static final class DebugRedact {
        static String safe(String value) {
            String trimmed = value.trim();
            if (trimmed.length() > 240) trimmed = trimmed.substring(0, 240);
            return trimmed.replaceAll("[0-9a-zA-Z_-]{32,}", "…");
        }
    }
}
