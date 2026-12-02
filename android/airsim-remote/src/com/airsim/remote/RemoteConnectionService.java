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
                sleep(3_000);
            }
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
