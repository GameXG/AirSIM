package com.airsim.remote;

import org.json.JSONArray;
import org.json.JSONObject;

/** The Android client owns the same Relay identity contract as the iPhone. */
public final class CloudIdentityTests {
    public static void main(String[] args) throws Exception {
        String secret = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=";
        assertEquals("905f28de-f18e-4ac0-9ae6-f12b2c345274",
                CloudIdentity.deviceId(secret));

        assertEquals("https://relay.example.com",
                CloudIdentity.normalizeRelayUrl(" https://relay.example.com/ "));
        assertEquals("https://relay.example.com/api",
                CloudIdentity.normalizeRelayUrl("https://relay.example.com/api/"));
        assertEquals(CloudIdentity.AUTHOR_RELAY_URL,
                CloudIdentity.normalizeRelayUrl(CloudIdentity.AUTHOR_RELAY_URL + "/"));
        assertEquals(CloudIdentity.AUTHOR_RELAY_URL, CloudIdentity.defaultRelayUrl(
                new RelayApi.Health("0.2.1", true, false)));
        assertEquals(CloudIdentity.AUTHOR_RELAY_URL, CloudIdentity.defaultRelayUrl(
                new RelayApi.Health("0.2.1", true, true)));
        assertEquals(CloudIdentity.AUTHOR_RELAY_URL, CloudIdentity.defaultRelayUrl(null));
        assertEquals(CloudIdentity.AUTHOR_RELAY_URL, CloudIdentity.defaultRelayUrl());
        expectInvalid("http://relay.example.com");
        expectInvalid("https://user:pass@relay.example.com");
        expectInvalid("https://relay.example.com?token=1");
        expectInvalid("https://relay.example.com#fragment");
        expectInvalid("https://");
        expectInvalid("");

        JSONObject registration = CloudIdentity.registration(
                "https://relay.example.com/", secret);
        assertEquals(CloudIdentity.deviceId(secret),
                registration.getString("device_id"));
        assertEquals(secret, registration.getString("device_secret"));
        assertEquals("com.airsim.remote", registration.getString("bundle_id"));
        assertEquals("production", registration.getString("environment"));
        assertEquals("android", registration.getString("client_platform"));
        assertEquals("https://relay.example.com", registration.getString("relay_url"));
        if (!registration.optBoolean("airsim_remote_client")) {
            throw new AssertionError("remote client marker missing");
        }
        if (registration.optBoolean("local_mode") || !registration.optBoolean("cloud_enabled")) {
            throw new AssertionError("client registration must own cloud mode");
        }
        for (String key : new String[]{"voip_token", "alert_token", "watch_voip_token",
                "live_activity_push_to_start_token"}) {
            if (!registration.optString(key).isEmpty()) {
                throw new AssertionError("tokenless client sent " + key);
            }
        }
        JSONArray capabilities = registration.optJSONArray("app_media_capabilities");
        if (capabilities == null || !"legacy_pcm".equals(capabilities.optString(0))) {
            throw new AssertionError("media capability missing");
        }
        if (CloudIdentity.newSecret().equals(CloudIdentity.newSecret())) {
            throw new AssertionError("client secrets are not random");
        }
        System.out.println("AirSIM remote cloud identity tests passed");
    }

    private static void expectInvalid(String value) {
        try {
            CloudIdentity.normalizeRelayUrl(value);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("accepted invalid Relay URL: " + value);
    }

    private static void assertEquals(String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("expected " + expected + " but got " + actual);
        }
    }
}
