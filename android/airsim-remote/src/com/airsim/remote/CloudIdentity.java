package com.airsim.remote;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/**
 * The Android remote client is the Android equivalent of the iPhone: it owns
 * its own Relay identity, registers it directly, and hands the same
 * registration to the paired host during pairing.
 *
 * This class is deliberately Android-free so the identity/registration
 * contract can be tested on the JVM.
 */
public final class CloudIdentity {
    public static final String BUNDLE_ID = "com.airsim.remote";
    public static final String ENVIRONMENT = "production";
    public static final String MEDIA_TRANSPORT = "legacy_pcm";
    public static final String AUTHOR_RELAY_URL = "https://airsim-push.remotepilot.site";

    private CloudIdentity() {}

    /**
     * The upstream author's Relay is always the pre-filled default when the
     * user has not saved another Relay. Capability probes may still warn that
     * the deployed Worker needs an upgrade, but they must not leave the field
     * blank or hide the official channel from first-time users.
     */
    public static String defaultRelayUrl(RelayApi.Health ignoredHealth) {
        return AUTHOR_RELAY_URL;
    }

    public static String defaultRelayUrl() {
        return AUTHOR_RELAY_URL;
    }

    /** Same 32-byte secret shape as the iPhone (standard Base64). */
    public static String newSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    /**
     * Mirrors iOS PushDeviceIdentity: SHA-256(secret), first 16 bytes as a
     * version-4 UUID. Keeping the same derivation makes Relay records and
     * diagnostics interchangeable across the two clients.
     */
    public static String deviceId(String secret) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(secret.getBytes(StandardCharsets.UTF_8));
            byte[] bytes = new byte[16];
            System.arraycopy(digest, 0, bytes, 0, bytes.length);
            bytes[6] = (byte) ((bytes[6] & 0x0f) | 0x40);
            bytes[8] = (byte) ((bytes[8] & 0x3f) | 0x80);
            return new UUID(
                    ((long) (bytes[0] & 0xff) << 56) | ((long) (bytes[1] & 0xff) << 48)
                            | ((long) (bytes[2] & 0xff) << 40) | ((long) (bytes[3] & 0xff) << 32)
                            | ((long) (bytes[4] & 0xff) << 24) | ((long) (bytes[5] & 0xff) << 16)
                            | ((long) (bytes[6] & 0xff) << 8) | (bytes[7] & 0xff),
                    ((long) (bytes[8] & 0xff) << 56) | ((long) (bytes[9] & 0xff) << 48)
                            | ((long) (bytes[10] & 0xff) << 40) | ((long) (bytes[11] & 0xff) << 32)
                            | ((long) (bytes[12] & 0xff) << 24) | ((long) (bytes[13] & 0xff) << 16)
                            | ((long) (bytes[14] & 0xff) << 8) | (bytes[15] & 0xff)
            ).toString().toLowerCase(Locale.ROOT);
        } catch (Exception impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    /**
     * Validates and canonicalizes a Relay base URL. The client never disables
     * TLS verification, so only HTTPS is accepted.
     */
    public static String normalizeRelayUrl(String raw) {
        if (raw == null) throw new IllegalArgumentException("请输入 Relay HTTPS 地址");
        String value = raw.trim();
        while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
        if (value.isEmpty()) throw new IllegalArgumentException("请输入 Relay HTTPS 地址");
        URI uri;
        try {
            uri = URI.create(value);
        } catch (Exception invalid) {
            throw new IllegalArgumentException("Relay 地址格式无效");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || uri.getHost() == null || uri.getHost().isBlank()
                || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null
                || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Relay 必须是完整的 https:// 地址，且不含账号、查询参数或片段");
        }
        return value;
    }

    /**
     * Registration payload understood by both Relay and the Android host.
     * No APNs token is sent because the client consumes /v1/client/events.
     */
    public static JSONObject registration(String relayUrl, String secret) throws Exception {
        String url = normalizeRelayUrl(relayUrl);
        if (secret == null || secret.length() < 16 || secret.length() > 512) {
            throw new IllegalArgumentException("设备身份无效");
        }
        return new JSONObject()
                .put("cloud_enabled", true)
                .put("local_mode", false)
                .put("airsim_remote_client", true)
                .put("client_platform", "android")
                .put("device_id", deviceId(secret))
                .put("device_secret", secret)
                .put("voip_token", "")
                .put("alert_token", "")
                .put("watch_voip_token", "")
                .put("watch_bundle_id", "")
                .put("live_activity_push_to_start_token", "")
                .put("bundle_id", BUNDLE_ID)
                .put("environment", ENVIRONMENT)
                .put("relay_url", url)
                .put("media_transport", MEDIA_TRANSPORT)
                .put("app_media_capabilities", new JSONArray().put(MEDIA_TRANSPORT))
                .put("force_legacy_pcm", true);
    }

    public static String deviceIdHint(String secret) {
        if (secret == null || secret.isEmpty()) return "未生成";
        String id = deviceId(secret);
        return "…" + id.substring(Math.max(0, id.length() - 8)).toUpperCase(Locale.ROOT);
    }
}
