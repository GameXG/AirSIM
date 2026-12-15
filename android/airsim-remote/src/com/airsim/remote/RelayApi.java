package com.airsim.remote;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Authenticated HTTPS client for an AirSIM Cloudflare or self-hosted Relay. */
public final class RelayApi {
    public static final class RelayException extends IOException {
        public final int status;

        RelayException(int status, String message) {
            super(message);
            this.status = status;
        }
    }

    public static final class EventBatch {
        public final List<JSONObject> events;
        public final long cursor;

        EventBatch(List<JSONObject> events, long cursor) {
            this.events = events;
            this.cursor = cursor;
        }
    }

    public static final class RelayCall {
        public String callId;
        public String callUuid;
        public long generation = 1;
        public String callSecret;
        public String mediaUrl;
        public String mediaTransport = "legacy_pcm";
        public String agentId;
        public String direction;
        public String number;
        public int slotIndex = -1;

        public boolean mediaReady() {
            return callUuid != null && !callUuid.isBlank()
                    && callSecret != null && !callSecret.isBlank()
                    && mediaUrl != null && !mediaUrl.isBlank();
        }

        public String websocketUrl() {
            if (!mediaReady()) return "";
            String separator = mediaUrl.contains("?") ? "&" : "?";
            return mediaUrl + separator + "role=iphone&token="
                    + java.net.URLEncoder.encode(callSecret, StandardCharsets.UTF_8);
        }
    }

    private final RemoteHost host;
    private final String baseUrl;
    private final String deviceId;
    private final String deviceSecret;

    public RelayApi(RemoteHost host) {
        this(host, requireRelayBase(host));
    }

    private static String requireRelayBase(RemoteHost host) {
        if (host == null || !host.hasRelay()) {
            throw new IllegalArgumentException("Relay 尚未配置");
        }
        return host.relayUrl;
    }

    /** Package-private test seam; production construction always requires HTTPS. */
    RelayApi(RemoteHost host, String baseUrl) {
        if (host == null || baseUrl == null || baseUrl.isBlank()) {
            throw new IllegalArgumentException("Relay 尚未配置");
        }
        this.host = host;
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.deviceId = host.relayDeviceId;
        this.deviceSecret = host.relayDeviceSecret;
    }

    public EventBatch events(long after) throws Exception {
        JSONObject payload = auth()
                .put("after", after);
        JSONObject response = post("/v1/client/events", payload, 8_000);
        List<JSONObject> events = new ArrayList<>();
        JSONArray array = response.optJSONArray("events");
        if (array != null) {
            for (int index = 0; index < array.length(); index++) {
                JSONObject item = array.optJSONObject(index);
                if (item != null) events.add(item);
            }
        }
        return new EventBatch(events, response.optLong("cursor", after));
    }

    public RelayCall dial(String agentId, String number) throws Exception {
        return dial(agentId, number, "");
    }

    public RelayCall dial(String agentId, String number, String simAccount) throws Exception {
        String commandId = UUID.randomUUID().toString().toLowerCase();
        JSONObject payload = auth()
                .put("command_id", commandId)
                .put("type", "dial")
                .put("target_agent_id", agentId)
                .put("number", number)
                .put("media_transport", "legacy_pcm");
        if (simAccount != null && !simAccount.isEmpty()) payload.put("sim_account", simAccount);
        JSONObject response = post("/v2/commands/enqueue", payload, 15_000);
        JSONObject call = response.optJSONObject("call");
        if (call == null) {
            throw new RelayException(502, "Relay 未返回拨号通话描述");
        }
        RelayCall result = fromCall(call);
        result.agentId = agentId;
        result.direction = "outgoing";
        result.number = number;
        return result;
    }

    public String sendSms(String agentId, String number, String message) throws Exception {
        return sendSms(agentId, number, message, "");
    }

    public String sendSms(String agentId, String number, String message, String simAccount)
            throws Exception {
        String commandId = UUID.randomUUID().toString().toLowerCase();
        JSONObject payload = auth()
                .put("command_id", commandId)
                .put("type", "send_sms")
                .put("target_agent_id", agentId)
                .put("number", number)
                .put("message", message);
        if (simAccount != null && !simAccount.isEmpty()) payload.put("sim_account", simAccount);
        JSONObject response = post("/v2/commands/enqueue", payload, 15_000);
        if (!response.optBoolean("accepted", true)) {
            throw new RelayException(502, "Relay 未接受短信命令");
        }
        JSONObject result = waitForCommand(commandId, agentId, 95_000);
        JSONObject detail = result.optJSONObject("result");
        if (!"completed".equals(result.optString("status", ""))
                || detail == null || !detail.optBoolean("sent", false)) {
            String error = result.optString("error", "");
            throw new RelayException(502, error.isEmpty() ? "主机发送短信失败" : error);
        }
        return commandId;
    }

    public void dtmf(String agentId, RelayCall call, String digit) throws Exception {
        JSONObject payload = auth()
                .put("command_id", UUID.randomUUID().toString().toLowerCase())
                .put("type", "dtmf")
                .put("target_agent_id", agentId)
                .put("number", digit)
                .put("call_uuid", call.callUuid)
                .put("generation", call.generation);
        post("/v2/commands/enqueue", payload, 8_000);
    }

    public void callAction(RelayCall call, String action) throws Exception {
        String uuid = call.callUuid;
        JSONObject payload = auth()
                .put("command_id", UUID.randomUUID().toString().toLowerCase())
                .put("action", action)
                .put("call_id", call.callId)
                .put("call_uuid", uuid)
                .put("generation", call.generation)
                .put("owner", "iphone")
                .put("trace_id", "android-remote-" + System.currentTimeMillis());
        post("/v1/calls/" + uuid + "/actions", payload, 10_000);
    }

    public JSONObject commandResult(String commandId, String agentId) throws Exception {
        JSONObject payload = auth()
                .put("command_id", commandId)
                .put("target_agent_id", agentId);
        return post("/v2/commands/result", payload, 8_000);
    }

    public JSONObject waitForCommand(String commandId, String agentId, long timeoutMs)
            throws Exception {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            JSONObject result = commandResult(commandId, agentId);
            String status = result.optString("status", "");
            if ("completed".equals(status) || "failed".equals(status)
                    || "expired".equals(status)) {
                return result;
            }
            try {
                Thread.sleep(500);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new RelayException(499, "等待主机回执被中断");
            }
        }
        throw new RelayException(504, "等待主机短信回执超时；请先确认主机是否已发出，勿立即重复发送");
    }

    public RelayCall fromCall(JSONObject call) {
        RelayCall result = new RelayCall();
        result.callId = call.optString("call_id", "");
        result.callUuid = call.optString("call_uuid", "");
        result.generation = Math.max(1, call.optLong("generation", 1));
        result.callSecret = call.optString("call_secret", "");
        result.mediaUrl = call.optString("media_url", "");
        result.mediaTransport = call.optString("media_transport", "legacy_pcm");
        result.agentId = call.optString("agent_id", host.agentId);
        result.direction = call.optString("direction", "");
        result.number = call.optString("number", "");
        result.slotIndex = call.optInt("slot_index", -1);
        return result;
    }

    public RelayCall fromIncomingEvent(JSONObject event) {
        RelayCall result = fromCall(event);
        if (result.callId.isEmpty()) result.callId = event.optString("call_id", "");
        if (result.callUuid.isEmpty()) result.callUuid = event.optString("call_uuid", "");
        if (result.agentId == null || result.agentId.isBlank()) {
            result.agentId = event.optString("agent_id", host.agentId);
        }
        result.direction = "incoming";
        result.number = event.optString("number", "");
        return result;
    }

    private JSONObject auth() throws Exception {
        return new JSONObject()
                .put("device_id", deviceId)
                .put("device_secret", deviceSecret);
    }

    private JSONObject post(String path, JSONObject body, int timeoutMs) throws Exception {
        return postTo(baseUrl, path, body, timeoutMs);
    }

    /** One-shot registration for the client-owned Android identity. */
    public static JSONObject register(String baseUrl, JSONObject registration) throws Exception {
        String base = baseUrl.replaceAll("/+$", "");
        JSONObject response = postTo(base, "/v1/devices/register", registration, 8_000);
        if (!response.optBoolean("registered", false)) {
            throw new RelayException(200, "Relay 未确认设备注册");
        }
        return response;
    }

    public static final class Health {
        public final String version;
        public final boolean e2eSms;
        public final boolean androidClientEvents;

        Health(String version, boolean e2eSms, boolean androidClientEvents) {
            this.version = version;
            this.e2eSms = e2eSms;
            this.androidClientEvents = androidClientEvents;
        }
    }

    /** Verifies the service identity and advertised capabilities. */
    public static Health health(String baseUrl) throws Exception {
        String base = baseUrl.replaceAll("/+$", "");
        JSONObject response = getFrom(base, "/healthz", 8_000);
        if (!"airsim-push-relay".equals(response.optString("service", ""))) {
            throw new RelayException(200, "该地址不是 AirSIM Relay");
        }
        JSONObject capabilities = response.optJSONObject("capabilities");
        return new Health(response.optString("version", "未知版本"),
                capabilities != null && capabilities.optInt("e2e_sms", 0) == 1,
                capabilities != null && capabilities.optInt("android_client_events", 0) == 1);
    }

    public static String healthVersion(String baseUrl) throws Exception {
        return health(baseUrl).version;
    }

    public static JSONObject status(String baseUrl, String deviceId, String deviceSecret)
            throws Exception {
        JSONObject body = new JSONObject()
                .put("device_id", deviceId)
                .put("device_secret", deviceSecret);
        return postTo(baseUrl.replaceAll("/+$", ""), "/v1/devices/status", body, 8_000);
    }

    public static EventBatch events(String baseUrl, String deviceId, String deviceSecret,
                                    long after) throws Exception {
        JSONObject body = new JSONObject()
                .put("device_id", deviceId)
                .put("device_secret", deviceSecret)
                .put("after", after);
        JSONObject response = postTo(baseUrl.replaceAll("/+$", ""),
                "/v1/client/events", body, 8_000);
        List<JSONObject> values = new ArrayList<>();
        JSONArray array = response.optJSONArray("events");
        if (array != null) {
            for (int index = 0; index < array.length(); index++) {
                JSONObject item = array.optJSONObject(index);
                if (item != null) values.add(item);
            }
        }
        return new EventBatch(values, response.optLong("cursor", after));
    }

    private static JSONObject postTo(String baseUrl, String path, JSONObject body,
                                     int timeoutMs) throws Exception {
        URL url = URI.create(baseUrl + path).toURL();
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", "application/json");
            byte[] encoded = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(encoded.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(encoded);
            }
            int status = connection.getResponseCode();
            InputStream input = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String responseBody = read(input);
            if (status < 200 || status >= 300) {
                String error = "";
                try {
                    error = new JSONObject(responseBody).optString("error", "");
                } catch (Exception ignored) {}
                if (status == 404 && "/v1/client/events".equals(path)) {
                    throw new RelayException(status,
                            "Relay 版本不支持 Android 客户端事件队列，请部署新版 Worker");
                }
                throw new RelayException(status,
                        error.isEmpty() ? "Relay HTTP " + status : error);
            }
            if (responseBody.isBlank()) return new JSONObject();
            try {
                return new JSONObject(responseBody);
            } catch (Exception error) {
                throw new RelayException(status, "Relay 响应格式错误：" + error.getMessage());
            }
        } finally {
            connection.disconnect();
        }
    }

    private static JSONObject getFrom(String baseUrl, String path, int timeoutMs) throws Exception {
        URL url = URI.create(baseUrl + path).toURL();
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setRequestProperty("Accept", "application/json");
            int status = connection.getResponseCode();
            InputStream input = status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream();
            String responseBody = read(input);
            if (status < 200 || status >= 300) {
                throw new RelayException(status, "Relay HTTP " + status);
            }
            return responseBody.isBlank() ? new JSONObject() : new JSONObject(responseBody);
        } finally {
            connection.disconnect();
        }
    }

    private static String read(InputStream input) throws IOException {
        if (input == null) return "";
        try (InputStream source = input;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8_192];
            int total = 0;
            int count;
            while ((count = source.read(buffer)) >= 0) {
                total += count;
                if (total > 1_048_576) throw new IOException("Relay 响应过大");
                output.write(buffer, 0, count);
            }
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
