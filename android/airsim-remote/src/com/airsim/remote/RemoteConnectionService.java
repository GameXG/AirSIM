package com.airsim.remote;

import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.IBinder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground long-poll of the paired Android host while the app is not open. */
public final class RemoteConnectionService extends Service {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean running;
    private volatile String notifiedCallId = "";
    private HostStore hosts;
    private CallHistoryStore callHistory;
    private MessageStore messages;

    public static void start(Context context) {
        try {
            context.startForegroundService(new Intent(context, RemoteConnectionService.class));
        } catch (RuntimeException error) {
            android.util.Log.w("AirSIMRemote", "poll service start deferred: "
                    + error.getClass().getSimpleName());
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, RemoteConnectionService.class));
    }

    @Override public void onCreate() {
        super.onCreate();
        hosts = new HostStore(this);
        callHistory = new CallHistoryStore(this);
        messages = new MessageStore(this);
        startForeground(CallNotifier.STATUS_ID,
                statusNotification("AirSIM 正在连接", "等待已配对安卓主机"),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
        running = true;
        worker.execute(this::loop);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public void onDestroy() {
        running = false;
        worker.shutdownNow();
        super.onDestroy();
    }

    private void loop() {
        long lastSms = 0;
        while (running) {
            RemoteHost host = hosts.active();
            if (host == null) {
                RemoteState.setUnpaired();
                updateStatus("AirSIM 尚未配对", "请在 App 内选择安卓主机");
                sleep(2_000);
                continue;
            }
            if (host.relayPreferred()) {
                if (!relayReady(host)) {
                    RemoteState.setOffline("Relay 需要重新配对");
                    updateStatus("AirSIM Relay 需要重新配对",
                            "请先在设置配置 Relay，再与主机重新配对");
                    sleep(3_000);
                    continue;
                }
                try {
                    relayLoop(host);
                } catch (Exception error) {
                    relayFailure(host, error);
                }
                continue;
            }
            RemoteState.setConnecting("正在连接 " + host.displayName());
            updateStatus("AirSIM 正在连接", host.displayName());
            AirSIMApi api;
            try {
                api = new AirSIMApi(host);
            } catch (Exception invalid) {
                hosts.markError(host.agentId, "配对密钥无效");
                RemoteState.setOffline("配对密钥无效");
                sleep(2_000);
                continue;
            }
            long lastHealth = 0;
            try {
                AirSIMApi.Health health = api.health();
                applyHealth(host, health);
                hosts.updateHealth(host.agentId, health);
                RemoteState.publishHealth(health);
                RemoteState.setOnline(host, "在线 · " + host.addressLine());
                updateStatus("AirSIM 已连接", host.displayName() + " · 后台待机");
                lastHealth = System.currentTimeMillis();

                JSONObject snapshot = api.status();
                handleSnapshot(host, snapshot);
                long revision = snapshot.optLong("revision", 0);
                lastSms = 0;

                while (running && host.agentId.equals(hosts.activeId())) {
                    long now = System.currentTimeMillis();
                    if (now - lastSms > 30_000) {
                        try {
                            pollSms(api, host);
                        } catch (Exception ignored) {
                            // SMS transport must not tear down call control.
                        }
                        lastSms = now;
                    }
                    if (now - lastHealth > 30_000) {
                        AirSIMApi.Health refreshed = api.health();
                        applyHealth(host, refreshed);
                        hosts.updateHealth(host.agentId, refreshed);
                        RemoteState.publishHealth(refreshed);
                        RemoteState.setOnline(host, "在线 · " + host.addressLine());
                        lastHealth = now;
                    }
                    long waitStarted = System.currentTimeMillis();
                    long requestedRevision = revision;
                    JSONObject event = api.events(requestedRevision, 20_000);
                    long returnedRevision = event.optLong("revision", revision);
                    revision = returnedRevision;
                    handleSnapshot(host, event);
                    if (returnedRevision == requestedRevision
                            && System.currentTimeMillis() - waitStarted < 250) {
                        // A gateway that returns the same snapshot immediately
                        // must not turn the long poll into a busy loop.
                        sleep(250);
                    }
                    if (RemoteState.active == null) {
                        updateStatus("AirSIM 已连接", host.displayName() + " · 后台待机");
                    } else {
                        updateStatus("AirSIM 通话", RemoteState.active.title());
                    }
                }
            } catch (Exception error) {
                String message = error.getMessage();
                if (message == null || message.isBlank()) {
                    message = error.getClass().getSimpleName();
                }
                hosts.markError(host.agentId, message);
                RemoteState.setOffline(message);
                updateStatus("AirSIM 连接中断", message);
                if (notifiedCallId != null && !notifiedCallId.isEmpty()) {
                    CallNotifier.clearIncoming(this, notifiedCallId);
                    notifiedCallId = "";
                }
                if (relayReady(host) && !host.lanPreferred() && RemoteState.active == null) {
                    try {
                        relayLoop(host);
                    } catch (Exception relayError) {
                        relayFailure(host, relayError);
                    }
                    continue;
                }
                sleep(3_000);
            }
        }
    }

    private void relayFailure(RemoteHost host, Exception error) {
        String message = error.getMessage();
        if (message == null || message.isBlank()) message = error.getClass().getSimpleName();
        hosts.markError(host.agentId, message);
        RemoteState.setOffline(message);
        updateStatus("AirSIM Relay 中断", message);
        sleep(3_000);
    }

    private void refreshRelayStatus(RemoteHost host) {
        try {
            JSONObject status = RelayApi.status(host.relayUrl, host.relayDeviceId,
                    host.relayDeviceSecret);
            JSONArray agents = status.optJSONArray("agents");
            if (agents == null) return;
            JSONObject selected = null;
            for (int index = 0; index < agents.length(); index++) {
                JSONObject agent = agents.optJSONObject(index);
                if (agent != null && host.agentId.equals(agent.optString("agent_id", ""))) {
                    selected = agent;
                    break;
                }
            }
            if (selected == null) {
                String activeID = status.optString("active_agent_id", "");
                for (int index = 0; index < agents.length(); index++) {
                    JSONObject agent = agents.optJSONObject(index);
                    if (agent != null && activeID.equals(agent.optString("agent_id", ""))) {
                        selected = agent;
                        break;
                    }
                }
            }
            if (selected != null) {
                JSONArray slots = selected.optJSONArray("sim_slots");
                if (slots != null) RemoteState.simSlots = slots;
            }
        } catch (Exception ignored) {
            // SIM discovery is advisory; calls and events must keep flowing.
        }
    }

    private boolean relayReady(RemoteHost host) {
        return CloudRelayStore.isHostCurrent(this, host);
    }

    private void relayLoop(RemoteHost host) throws Exception {
        CloudRelayStore cloud = new CloudRelayStore(this);
        boolean clientIdentity = cloud.configured()
                && CloudRelayStore.isHostCurrent(this, host);
        if (clientIdentity
                && System.currentTimeMillis() - cloud.registeredAt() > 6 * 60 * 60 * 1000L) {
            // Re-assert the client-owned identity after app updates, Worker
            // storage loss or a long offline period. A failed attempt must not
            // prevent an already-registered identity from polling.
            try { cloud.register(); } catch (Exception ignored) {}
        }
        RelayApi relay = new RelayApi(host);
        long cursor = 0;
        long lastStatus = 0;
        RemoteState.setRelayOnline(host, "Relay 在线");
        updateStatus("AirSIM Relay 已连接", host.displayName() + " · 公网中继");
        while (running && host.agentId.equals(hosts.activeId())) {
            long now = System.currentTimeMillis();
            if (now - lastStatus > 30_000) {
                refreshRelayStatus(host);
                lastStatus = now;
            }
            RelayApi.EventBatch batch;
            try {
                batch = relay.events(cursor);
            } catch (RelayApi.RelayException error) {
                if (error.status != 401 || !clientIdentity) throw error;
                // The Relay lost or rejected the record; re-register once and
                // retry the same cursor instead of dropping live events.
                cloud.register();
                batch = relay.events(cursor);
            }
            cursor = batch.cursor;
            if (batch.events.isEmpty()) {
                sleep(800);
                continue;
            }
            for (JSONObject event : batch.events) {
                if (!running) return;
                handleRelayEvent(host, relay, event);
            }
        }
    }

    private void handleRelayEvent(RemoteHost host, RelayApi relay, JSONObject event) {
        String type = event.optString("event", "");
        if ("incoming_call".equals(type)) {
            long expires = parseInstant(event.optString("expires_at", ""));
            if (expires > 0 && expires < System.currentTimeMillis() - 5_000) return;
            RelayApi.RelayCall call = relay.fromIncomingEvent(event);
            if (call.callUuid.isEmpty()) return;
            RemoteState.publishRelayIncoming(call, "ringing", false);
            if (!call.callId.equals(notifiedCallId)) {
                if (!notifiedCallId.isEmpty()) CallNotifier.clearIncoming(this, notifiedCallId);
                CallNotifier.showIncoming(this, host, RemoteState.active);
                notifiedCallId = call.callId;
            }
            updateStatus("AirSIM Relay 来电", call.number);
        } else if ("call_state".equals(type)) {
            String phase = event.optString("phase", "");
            String uuid = event.optString("call_uuid", "").toLowerCase();
            RemoteState.ActiveCall current = RemoteState.active;
            if (current == null || !current.relay || !current.callUuid.equals(uuid)) return;
            if ("ended".equals(phase) || "failed".equals(phase) || "ending".equals(phase)) {
                CallHistoryStore history = new CallHistoryStore(this);
                history.addEnded(current);
                CallNotifier.clearIncoming(this, current.id);
                if (current.id.equals(notifiedCallId)) notifiedCallId = "";
                RemoteState.publishRelayState(uuid, "ended");
                CallAudioService.stop(this);
                updateStatus("AirSIM Relay 已连接", host.displayName() + " · 公网中继");
            } else {
                String state = "ringing".equals(phase) ? "ringing"
                        : "active".equals(phase) ? "active"
                        : "connecting".equals(phase) ? "dialing" : phase;
                RemoteState.publishRelayState(uuid, state);
                updateStatus("AirSIM Relay 通话", current.title());
            }
        } else if ("incoming_sms".equals(type)) {
            JSONObject normalized = normalizeIncomingSms(host, event);
            if (normalized == null) return;
            JSONArray one = new JSONArray().put(normalized);
            List<JSONObject> added = messages.mergeIncoming(one);
            for (JSONObject message : added) CallNotifier.showMessage(this, host, message);
        }
    }

    /**
     * Decrypts an E2E SMS event, rejects plaintext from an agent that has a
     * key, and never stores an unauthenticated body.
     */
    private JSONObject normalizeIncomingSms(RemoteHost host, JSONObject event) {
        String agentId = event.optString("agent_id", host == null ? "" : host.agentId);
        String deliveryId = event.optString("delivery_id", "");
        ClientE2EKeyStore store = new ClientE2EKeyStore(this);
        List<ClientE2EKeyStore.Record> keys = store.records(agentId);
        boolean encrypted = event.has("e2e");
        if (!encrypted) {
            if (!keys.isEmpty()) {
                CallNotifier.showWarning(this, "已忽略未加密短信",
                        "这台安卓主机使用加密短信；请更新两端后重新配对。");
                return null;
            }
            return event;
        }
        JSONObject envelope = event.optJSONObject("e2e");
        for (ClientE2EKeyStore.Record record : keys) {
            try {
                E2ESMS.Plaintext sms = E2ESMS.open(envelope, record.key, record.deviceId,
                        agentId, deliveryId);
                return new JSONObject()
                        .put("delivery_id", deliveryId)
                        .put("agent_id", agentId)
                        .put("sender", sms.sender == null || sms.sender.isBlank()
                                ? "未知号码" : sms.sender)
                        .put("content", sms.content)
                        .put("timestamp", sms.timestamp)
                        .put("sim_slot", sms.simSlot)
                        .put("content_truncated", sms.truncated);
            } catch (Exception ignored) {
                // Try the short key history before refusing the message.
            }
        }
        CallNotifier.showWarning(this, "加密短信无法解密",
                "这条加密短信暂时无法解密。请更新两端后在同一 Wi-Fi 下重新配对。");
        return null;
    }

    private static long parseInstant(String value) {
        try {
            return java.time.Instant.parse(value).toEpochMilli();
        } catch (Exception ignored) {
            return 0;
        }
    }

    private void handleSnapshot(RemoteHost host, JSONObject snapshot) throws Exception {
        if (snapshot == null) return;
        callHistory.observe(snapshot);
        RemoteState.publish(snapshot);
        RemoteState.ActiveCall active = RemoteState.active;
        if (active == null || active.terminal()) {
            if (!notifiedCallId.isEmpty()) {
                CallNotifier.clearIncoming(this, notifiedCallId);
                notifiedCallId = "";
            }
            if (CallAudioService.isRunning()) CallAudioService.stop(this);
            return;
        }
        if (active.ringing()) {
            if (!active.id.equals(notifiedCallId)) {
                if (!notifiedCallId.isEmpty()) {
                    CallNotifier.clearIncoming(this, notifiedCallId);
                }
                CallNotifier.showIncoming(this, host, active);
                notifiedCallId = active.id;
            }
        } else if (!notifiedCallId.isEmpty()) {
            CallNotifier.clearIncoming(this, notifiedCallId);
            notifiedCallId = "";
        }
    }

    private void pollSms(AirSIMApi api, RemoteHost host) throws Exception {
        JSONArray incoming = api.messages();
        if (incoming == null || incoming.length() == 0) return;
        List<JSONObject> added = messages.mergeIncoming(incoming);
        JSONArray ids = new JSONArray();
        for (int index = 0; index < incoming.length(); index++) {
            String id = incoming.optJSONObject(index).optString("delivery_id", "");
            if (!id.isEmpty()) ids.put(id);
        }
        for (JSONObject message : added) {
            CallNotifier.showMessage(this, host, message);
        }
        try {
            api.acknowledgeSms(ids);
        } catch (Exception ignored) {
            // Local history keeps the delivery IDs; the next poll deduplicates.
        }
    }

    private static void applyHealth(RemoteHost host, AirSIMApi.Health health) {
        if (health == null) return;
        if (health.deviceName != null && !health.deviceName.isBlank()) host.name = health.deviceName;
        host.manufacturer = health.manufacturer;
        host.model = health.model;
        host.phoneNumber = health.phoneNumber;
        host.lastError = "";
        host.lastSeen = System.currentTimeMillis();
    }

    private android.app.Notification statusNotification(String title, String detail) {
        CallNotifier.ensureChannels(this);
        android.content.Intent open = new android.content.Intent(this, MainActivity.class)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK
                        | android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP);
        android.app.PendingIntent content = android.app.PendingIntent.getActivity(this,
                CallNotifier.STATUS_ID, open,
                android.app.PendingIntent.FLAG_IMMUTABLE
                        | android.app.PendingIntent.FLAG_UPDATE_CURRENT);
        return new android.app.Notification.Builder(this, CallNotifier.STATUS_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
                .setContentTitle(title)
                .setContentText(detail)
                .setContentIntent(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }

    private void updateStatus(String title, String detail) {
        CallNotifier.showStatus(this, title, detail);
    }

    private void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            running = false;
        }
    }
}
