package com.airsim.remote;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * End-to-end encrypted cloud SMS (issue #24), Android-client side.
 *
 * The Android remote client takes the iPhone role: it creates the 256-bit key
 * inside the sealed pairing claim, the host seals each incoming SMS with the
 * "sms-in" subkey, and the Relay only sees {v, kid, n, ct}.
 */
public final class E2ESMS {
    public static final int KEY_BYTES = 32;
    private static final String LABEL = "AirSIM-E2E/v1";
    private static final String INFO_PREFIX = LABEL + "/";
    private static final String AAD_PREFIX = LABEL + "|incoming_sms|";
    private static final SecureRandom RANDOM = new SecureRandom();

    private E2ESMS() {}

    public static byte[] newKey() {
        byte[] key = new byte[KEY_BYTES];
        RANDOM.nextBytes(key);
        return key;
    }

    /** HKDF-SHA256 with the RFC 5869 default 32-byte zero salt, one 32-byte block. */
    public static byte[] subkey(byte[] e2eKey, String purpose) throws Exception {
        if (e2eKey == null || e2eKey.length != KEY_BYTES) {
            throw new IllegalArgumentException("invalid e2e key");
        }
        Mac hmac = Mac.getInstance("HmacSHA256");
        hmac.init(new SecretKeySpec(new byte[32], "HmacSHA256"));
        byte[] pseudoRandomKey = hmac.doFinal(e2eKey);
        hmac.init(new SecretKeySpec(pseudoRandomKey, "HmacSHA256"));
        hmac.update((INFO_PREFIX + purpose).getBytes(StandardCharsets.UTF_8));
        hmac.update((byte) 1);
        return hmac.doFinal();
    }

    public static String kid(byte[] e2eKey) throws Exception {
        byte[] value = subkey(e2eKey, "kid");
        StringBuilder out = new StringBuilder(8);
        for (int index = 0; index < 4; index++) {
            out.append(String.format(java.util.Locale.ROOT, "%02x", value[index] & 0xff));
        }
        return out.toString();
    }

    public static Plaintext open(JSONObject envelope, byte[] key, String deviceId,
                                 String agentId, String deliveryId) throws Exception {
        if (envelope == null || envelope.optInt("v", 0) != 1) {
            throw new IllegalArgumentException("unsupported e2e envelope");
        }
        String envelopeKid = envelope.optString("kid", "");
        String nonceText = envelope.optString("n", "");
        String sealedText = envelope.optString("ct", "");
        if (!envelopeKid.matches("[0-9a-f]{8}") || !nonceText.matches("[A-Za-z0-9_-]{16}")
                || !sealedText.matches("[A-Za-z0-9_-]{23,8192}")
                || !envelopeKid.equals(kid(key))) {
            throw new IllegalArgumentException("e2e envelope/key mismatch");
        }
        byte[] nonce = decodeBase64URL(nonceText);
        byte[] sealed = decodeBase64URL(sealedText);
        if (nonce.length != 12 || sealed.length < 17) {
            throw new IllegalArgumentException("invalid e2e envelope");
        }
        byte[] plaintext;
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(subkey(key, "sms-in"), "AES"),
                    new GCMParameterSpec(128, nonce));
            cipher.updateAAD((AAD_PREFIX + deviceId + "|" + agentId + "|" + deliveryId)
                    .getBytes(StandardCharsets.UTF_8));
            plaintext = cipher.doFinal(sealed);
        } catch (Exception failure) {
            throw new IllegalArgumentException("e2e SMS authentication failed", failure);
        }
        JSONObject body = new JSONObject(new String(plaintext, StandardCharsets.UTF_8));
        String sender = body.optString("sender", "");
        String content = body.optString("content", "");
        String timestamp = body.optString("timestamp", "");
        String simSlot = body.optString("sim_slot", "");
        boolean truncated = body.optBoolean("truncated", false);
        if (timestamp.isEmpty()) throw new IllegalArgumentException("e2e SMS timestamp missing");
        return new Plaintext(sender, content, timestamp, simSlot, truncated);
    }

    public static String base64URL(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }

    /** Strict unpadded canonical base64url, matching the Relay and iOS decoder. */
    public static byte[] decodeBase64URL(String text) {
        if (text == null || text.isEmpty() || !text.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("invalid base64url");
        }
        byte[] decoded = Base64.getUrlDecoder().decode(text);
        if (!base64URL(decoded).equals(text)) {
            throw new IllegalArgumentException("non-canonical base64url");
        }
        return decoded;
    }

    public static String sha256Hex(byte[] value) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(value);
        StringBuilder out = new StringBuilder(digest.length * 2);
        for (byte item : digest) {
            out.append(String.format(java.util.Locale.ROOT, "%02x", item & 0xff));
        }
        return out.toString();
    }

    public static final class Plaintext {
        public final String sender;
        public final String content;
        public final String timestamp;
        public final String simSlot;
        public final boolean truncated;

        Plaintext(String sender, String content, String timestamp, String simSlot,
                  boolean truncated) {
            this.sender = sender;
            this.content = content;
            this.timestamp = timestamp;
            this.simSlot = simSlot;
            this.truncated = truncated;
        }
    }
}
