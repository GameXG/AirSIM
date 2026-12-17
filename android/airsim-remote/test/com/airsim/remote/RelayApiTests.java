package com.airsim.remote;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Relay v2 command contract: explicit Agent targeting and awaited host receipts. */
public final class RelayApiTests {
    public static void main(String[] args) throws Exception {
        List<String> paths = new ArrayList<>();
        List<JSONObject> bodies = new ArrayList<>();
        final String[] mode = {"success"};
        final String[] healthCapabilities = {
                "{\"agent_command_routing\":1,\"e2e_sms\":1}"};
        final int[] resultPolls = {0};
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            JSONObject body = readJson(exchange);
            synchronized (paths) {
                paths.add(path);
                bodies.add(body);
            }
            String response;
            if ("/healthz".equals(path)) {
                response = new JSONObject()
                        .put("ok", true).put("service", "airsim-push-relay")
                        .put("version", "0.2.1")
                        .put("capabilities", new JSONObject(healthCapabilities[0]))
                        .toString();
            } else if ("/v2/commands/enqueue".equals(path)) {
                response = new JSONObject()
                        .put("accepted", true)
                        .put("command_id", body.optString("command_id"))
                        .toString();
            } else if ("/v2/commands/result".equals(path)) {
                int poll;
                synchronized (resultPolls) {
                    poll = ++resultPolls[0];
                }
                if ("success".equals(mode[0])) {
                    response = poll == 1
                            ? new JSONObject().put("status", "delivered").toString()
                            : new JSONObject().put("status", "completed")
                                    .put("result", new JSONObject()
                                            .put("sent", true).put("segments", 2)).toString();
                } else if ("failed".equals(mode[0])) {
                    response = new JSONObject().put("status", "failed")
                            .put("error", "缺少 SEND_SMS 权限").toString();
                } else if ("unsent".equals(mode[0])) {
                    response = new JSONObject().put("status", "completed")
                            .put("result", new JSONObject().put("sent", false)).toString();
                } else {
                    response = new JSONObject().put("status", "pending").toString();
                }
            } else {
                respond(exchange, 404, "{\"error\":\"not found\"}");
                return;
            }
            respond(exchange, 200, response);
        });
        server.start();
        try {
            RemoteHost host = new RemoteHost("android-target-1", "127.0.0.1", 1, 2,
                    PairingCrypto.base64URL(PairingCrypto.randomSecret()));
            host.relayUrl = "https://relay.example";
            host.relayDeviceId = "device-test";
            host.relayDeviceSecret = "secret-test";
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            RelayApi api = new RelayApi(host, base);
            String commandId = api.sendSms("android-target-1", "+10086", "hello", "sim-1");
            if (commandId == null || commandId.isBlank()) {
                throw new AssertionError("command id missing");
            }
            if (paths.size() != 3 || !"/v2/commands/enqueue".equals(paths.get(0))
                    || !"/v2/commands/result".equals(paths.get(1))
                    || !"/v2/commands/result".equals(paths.get(2))) {
                throw new AssertionError("unexpected SMS relay paths: " + paths);
            }
            JSONObject enqueue = bodies.get(0);
            if (!"send_sms".equals(enqueue.optString("type"))
                    || !"android-target-1".equals(enqueue.optString("target_agent_id"))
                    || !"+10086".equals(enqueue.optString("number"))
                    || !"hello".equals(enqueue.optString("message"))
                    || !"sim-1".equals(enqueue.optString("sim_account"))
                    || !commandId.equals(enqueue.optString("command_id"))
                    || !"device-test".equals(enqueue.optString("device_id"))
                    || !"secret-test".equals(enqueue.optString("device_secret"))) {
                throw new AssertionError("SMS enqueue payload mismatch: " + enqueue);
            }
            for (int index = 1; index <= 2; index++) {
                JSONObject poll = bodies.get(index);
                if (!commandId.equals(poll.optString("command_id"))
                        || !"android-target-1".equals(poll.optString("target_agent_id"))
                        || !"device-test".equals(poll.optString("device_id"))) {
                    throw new AssertionError("SMS result poll mismatch: " + poll);
                }
            }

            mode[0] = "failed";
            reset(paths, bodies, resultPolls);
            expectSmsError(api, "android-target-1", "缺少 SEND_SMS 权限");

            mode[0] = "unsent";
            resultPolls[0] = 0;
            expectSmsError(api, "android-target-1", "主机发送短信失败");

            mode[0] = "pending";
            resultPolls[0] = 0;
            try {
                api.waitForCommand(commandId, "android-target-1", 100);
                throw new AssertionError("pending command did not time out");
            } catch (RelayApi.RelayException expected) {
                if (expected.status != 504 || !expected.getMessage().contains("勿立即重复发送")) {
                    throw new AssertionError("unexpected timeout error: " + expected.getMessage());
                }
            }

            RelayApi.Health upstream = RelayApi.health(base);
            if (upstream.androidClientEvents || !upstream.e2eSms
                    || !CloudIdentity.AUTHOR_RELAY_URL.equals(
                    CloudIdentity.defaultRelayUrl(upstream))) {
                throw new AssertionError("author Relay default must stay filled without capability");
            }
            healthCapabilities[0] =
                    "{\"agent_command_routing\":1,\"e2e_sms\":1,\"android_client_events\":1}";
            RelayApi.Health capable = RelayApi.health(base);
            if (!capable.androidClientEvents
                    || !CloudIdentity.AUTHOR_RELAY_URL.equals(
                    CloudIdentity.defaultRelayUrl(capable))) {
                throw new AssertionError("author Relay default not offered with capability");
            }
            System.out.println("AirSIM remote relay API tests passed");
        } finally {
            server.stop(0);
        }
    }

    private static void reset(List<String> paths, List<JSONObject> bodies, int[] polls) {
        paths.clear();
        bodies.clear();
        polls[0] = 0;
    }

    private static void expectSmsError(RelayApi api, String agentId, String message)
            throws Exception {
        try {
            api.sendSms(agentId, "+10086", "hello");
            throw new AssertionError("failed SMS was reported as sent");
        } catch (RelayApi.RelayException expected) {
            if (!message.equals(expected.getMessage())) {
                throw new AssertionError("unexpected SMS error: " + expected.getMessage());
            }
        }
    }

    private static JSONObject readJson(HttpExchange exchange) throws IOException {
        InputStream input = exchange.getRequestBody();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4_096];
        int count;
        while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
        String text = output.toString(StandardCharsets.UTF_8.name());
        return text.isBlank() ? new JSONObject() : new JSONObject(text);
    }

    private static void respond(HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] encoded = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, encoded.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(encoded);
        }
    }
}
