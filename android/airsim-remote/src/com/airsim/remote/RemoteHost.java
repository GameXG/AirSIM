package com.airsim.remote;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/** Pure paired-host record, deliberately independent of Android storage. */
public final class RemoteHost {
    public String agentId;
    public String name;
    public String manufacturer;
    public String model;
    public String phoneNumber;
    public String host;
    public int controlPort;
    public int pcmPort;
    public String secret;
    public String relayUrl;
    public String relayDeviceId;
    public String relayDeviceSecret;
    /** True when pairing confirmed that the host publishes under this client's
     * own cloud identity (or a legacy pairing shared one). */
    public boolean cloudLinked;
    /** Selected SIM account for dial/SMS; empty follows the host default. */
    public String simAccount = "";
    public String connectionMode = "auto";
    public long clockOffsetSeconds;
    public long lastSeen;
    public String lastError;

    public RemoteHost(String agentId, String host, int controlPort, int pcmPort, String secret) {
        this.agentId = agentId;
        this.name = "Android 设备";
        this.host = host;
        this.controlPort = controlPort;
        this.pcmPort = pcmPort;
        this.secret = secret;
    }

    public String displayName() {
        if (name != null && !name.isBlank()) return name;
        if (model != null && !model.isBlank()) return model;
        return "Android 设备";
    }

    public String modelLine() {
        List<String> parts = new ArrayList<>();
        if (manufacturer != null && !manufacturer.isBlank()) parts.add(manufacturer);
        if (model != null && !model.isBlank()) parts.add(model);
        return String.join(" · ", parts);
    }

    public String addressLine() {
        return host + ":" + controlPort + " / PCM " + pcmPort;
    }

    public byte[] secretBytes() {
        try {
            return Base64.getUrlDecoder().decode(secret);
        } catch (IllegalArgumentException invalid) {
            return new byte[0];
        }
    }

    public boolean usable() {
        return agentId != null && !agentId.isBlank()
                && host != null && !host.isBlank()
                && controlPort > 0 && controlPort <= 65_535
                && pcmPort > 0 && pcmPort <= 65_535
                && secretBytes().length == 32;
    }

    public boolean hasRelay() {
        return relayUrl != null && relayUrl.startsWith("https://")
                && relayDeviceId != null && !relayDeviceId.isBlank()
                && relayDeviceSecret != null && relayDeviceSecret.length() >= 16;
    }

    public boolean relayPreferred() {
        return "relay".equals(connectionMode);
    }

    public boolean lanPreferred() {
        return "lan".equals(connectionMode);
    }

    public JSONObject toJson() throws Exception {
        return new JSONObject()
                .put("agent_id", agentId)
                .put("name", name == null ? "" : name)
                .put("manufacturer", manufacturer == null ? "" : manufacturer)
                .put("model", model == null ? "" : model)
                .put("phone_number", phoneNumber == null ? "" : phoneNumber)
                .put("host", host)
                .put("control_port", controlPort)
                .put("pcm_port", pcmPort)
                .put("secret", secret)
                .put("relay_url", relayUrl == null ? "" : relayUrl)
                .put("relay_device_id", relayDeviceId == null ? "" : relayDeviceId)
                .put("relay_device_secret", relayDeviceSecret == null ? "" : relayDeviceSecret)
                .put("cloud_linked", cloudLinked)
                .put("sim_account", simAccount == null ? "" : simAccount)
                .put("connection_mode", connectionMode == null ? "auto" : connectionMode)
                .put("clock_offset_s", clockOffsetSeconds)
                .put("last_seen", lastSeen)
                .put("last_error", lastError == null ? "" : lastError);
    }

    public static RemoteHost fromJson(JSONObject value) {
        RemoteHost result = new RemoteHost(value.optString("agent_id"), value.optString("host"),
                value.optInt("control_port"), value.optInt("pcm_port"),
                value.optString("secret"));
        result.name = value.optString("name", "");
        result.manufacturer = value.optString("manufacturer", "");
        result.model = value.optString("model", "");
        result.phoneNumber = value.optString("phone_number", "");
        result.relayUrl = value.optString("relay_url", "");
        result.relayDeviceId = value.optString("relay_device_id", "");
        result.relayDeviceSecret = value.optString("relay_device_secret", "");
        // Older records predate client-owned identities; their presence of a
        // shared Relay credential is the only signal we have.
        result.cloudLinked = value.optBoolean("cloud_linked", !result.relayUrl.isEmpty());
        result.simAccount = value.optString("sim_account", "");
        result.connectionMode = value.optString("connection_mode", "auto");
        result.clockOffsetSeconds = value.optLong("clock_offset_s", 0);
        result.lastSeen = value.optLong("last_seen", 0);
        result.lastError = value.optString("last_error", "");
        return result;
    }
}
