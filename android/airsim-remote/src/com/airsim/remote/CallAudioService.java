package com.airsim.remote;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground microphone service so remote call audio survives screen lock. */
public final class CallAudioService extends Service {
    public static final String EXTRA_HOST_ID = "host_id";
    public static final String EXTRA_CALL_ID = "call_id";
    public static final String EXTRA_RELAY_CALL_UUID = "relay_call_uuid";
    public static final String EXTRA_RELAY_GENERATION = "relay_generation";
    public static final String EXTRA_RELAY_SECRET = "relay_call_secret";
    public static final String EXTRA_RELAY_MEDIA_URL = "relay_media_url";
    public static final String EXTRA_RELAY_AGENT_ID = "relay_agent_id";
    private static volatile CallAudioService instance;
    private static volatile String audioState = "未启动";
    private static volatile boolean muted;
    private static volatile boolean speaker;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile CallAudioSession session;
    private volatile CallRecorder recorder;
    private volatile String recordingState = "未录音";
    private volatile String currentHostId = "";
    private volatile String currentCallId = "";
    private volatile boolean foregroundReady;

    public static void start(Context context, String hostId, String callId) {
        Intent intent = new Intent(context, CallAudioService.class)
                .putExtra(EXTRA_HOST_ID, hostId)
                .putExtra(EXTRA_CALL_ID, callId);
        try {
            context.startForegroundService(intent);
        } catch (RuntimeException error) {
            android.util.Log.w("AirSIMRemote", "audio service start deferred: "
                    + error.getClass().getSimpleName());
        }
    }

    public static void startRelay(Context context, String hostId, String callId,
                                  RelayApi.RelayCall call) {
        Intent intent = new Intent(context, CallAudioService.class)
                .putExtra(EXTRA_HOST_ID, hostId)
                .putExtra(EXTRA_CALL_ID, callId)
                .putExtra(EXTRA_RELAY_CALL_UUID, call.callUuid)
                .putExtra(EXTRA_RELAY_GENERATION, call.generation)
                .putExtra(EXTRA_RELAY_SECRET, call.callSecret)
                .putExtra(EXTRA_RELAY_MEDIA_URL, call.mediaUrl)
                .putExtra(EXTRA_RELAY_AGENT_ID, call.agentId);
        try {
            context.startForegroundService(intent);
        } catch (RuntimeException error) {
            android.util.Log.w("AirSIMRemote", "relay audio service start deferred: "
                    + error.getClass().getSimpleName());
        }
    }

    public static void stop(Context context) {
        context.stopService(new Intent(context, CallAudioService.class));
    }

    public static boolean isRunning() {
        return instance != null;
    }

    public static String status() {
        return audioState;
    }

    public static boolean isRecording() {
        CallAudioService active = instance;
        return active != null && active.recorder != null && active.recorder.isActive();
    }

    public static String recordingState() {
        CallAudioService active = instance;
        return active == null ? "未录音" : active.recordingState;
    }

    public static void stopRecording() {
        CallAudioService active = instance;
        CallRecorder current = active == null ? null : active.recorder;
        if (current == null) return;
        active.recordingState = "正在停止录音";
        try {
            active.worker.execute(() -> {
                current.stop();
                active.recordingState = "录音已停止";
                RemoteHost host = active.findHost(active.currentHostId);
                if (host != null) active.updateNotification(host, active.currentCallId);
            });
        } catch (RuntimeException rejected) {
            current.stop();
            active.recordingState = "录音已停止";
        }
    }

    public static boolean isMuted() {
        return muted;
    }

    public static boolean isSpeaker() {
        return speaker;
    }

    public static void setMuted(boolean value) {
        muted = value;
        CallAudioService active = instance;
        if (active != null && active.session != null) active.session.setMuted(value);
    }

    public static void setSpeaker(boolean value) {
        speaker = value;
        CallAudioService active = instance;
        if (active != null && active.session != null) active.session.setSpeaker(value);
    }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        CallNotifier.ensureChannels(this);
        Notification notification = genericNotification();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(CallNotifier.AUDIO_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                                | ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING);
            } else if (Build.VERSION.SDK_INT >= 30) {
                startForeground(CallNotifier.AUDIO_ID, notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(CallNotifier.AUDIO_ID, notification);
            }
            foregroundReady = true;
        } catch (RuntimeException error) {
            android.util.Log.w("AirSIMRemote", "audio foreground rejected: "
                    + error.getClass().getSimpleName());
            stopSelf();
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null || !foregroundReady) return START_NOT_STICKY;
        String hostId = intent.getStringExtra(EXTRA_HOST_ID);
        String callId = intent.getStringExtra(EXTRA_CALL_ID);
        RemoteHost host = findHost(hostId);
        if (host == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (host.agentId.equals(currentHostId) && callId != null
                && callId.equals(currentCallId) && session != null) {
            updateNotification(host, callId);
            return START_NOT_STICKY;
        }
        currentHostId = host.agentId;
        currentCallId = callId == null ? "" : callId;
        muted = false;
        speaker = false;
        audioState = "正在连接";
        recorder = null;
        recordingState = "未录音";
        updateNotification(host, currentCallId);
        CallAudioSession previous = session;
        if (previous != null) previous.stop();
        String relayUuid = intent.getStringExtra(EXTRA_RELAY_CALL_UUID);
        String relaySecret = intent.getStringExtra(EXTRA_RELAY_SECRET);
        String relayMediaURL = intent.getStringExtra(EXTRA_RELAY_MEDIA_URL);
        boolean relay = relayUuid != null && !relayUuid.isBlank()
                && relaySecret != null && !relaySecret.isBlank()
                && relayMediaURL != null && !relayMediaURL.isBlank();
        PcmLink link;
        if (relay) {
            RelayApi.RelayCall relayCall = new RelayApi.RelayCall();
            relayCall.callId = currentCallId;
            relayCall.callUuid = relayUuid;
            relayCall.generation = Math.max(1,
                    intent.getLongExtra(EXTRA_RELAY_GENERATION, 1));
            relayCall.callSecret = relaySecret;
            relayCall.mediaUrl = relayMediaURL;
            relayCall.agentId = intent.getStringExtra(EXTRA_RELAY_AGENT_ID);
            link = new RelayPcmLink(relayCall);
        } else {
            link = new LocalPcmLink(host);
        }
        CallRecorder createdRecorder = null;
        if (CallRecordingPreference.enabled(this)) {
            RemoteState.ActiveCall activeCall = RemoteState.active;
            boolean matches = activeCall != null && currentCallId.equals(activeCall.id);
            createdRecorder = new CallRecorder(this, new CallRecorder.Config(
                    currentCallId, host.agentId,
                    matches ? activeCall.number : "",
                    matches ? activeCall.direction : "",
                    matches ? activeCall.slotIndex : -1,
                    relay ? "relay" : "local", System.currentTimeMillis()),
                    state -> {
                        recordingState = state;
                        RemoteHost current = findHost(currentHostId);
                        if (current != null) updateNotification(current, currentCallId);
                    });
            recorder = createdRecorder;
            recordingState = "准备录音";
        }
        CallAudioSession created = new CallAudioSession(this, link,
                new CallAudioSession.Listener() {
                    @Override public void onState(String state) {
                        audioState = state;
                    }

                    @Override public void onError(String message) {
                        audioState = message == null ? "音频不可用" : message;
                        android.util.Log.w("AirSIMRemote", "audio session failed: " + audioState);
                    }

                    @Override public void onRecording(String state) {
                        recordingState = state == null ? "录音不可用" : state;
                        RemoteHost current = findHost(currentHostId);
                        if (current != null) updateNotification(current, currentCallId);
                    }
                }, createdRecorder);
        created.setMuted(muted);
        created.setSpeaker(speaker);
        session = created;
        worker.execute(() -> {
            if (!created.start()) {
                audioState = "音频连接失败";
                CallAudioService active = instance;
                if (active != null && active.session == created) {
                    active.stopSelf();
                }
            }
        });
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public void onDestroy() {
        CallAudioSession active = session;
        session = null;
        if (active != null) active.stop();
        recorder = null;
        recordingState = "未录音";
        if (instance == this) instance = null;
        foregroundReady = false;
        worker.shutdownNow();
        audioState = "已停止";
        CallNotifier.clearAudio(this);
        super.onDestroy();
    }

    private RemoteHost findHost(String hostId) {
        HostStore store = new HostStore(this);
        RemoteHost host = store.active();
        if (host == null || hostId == null || hostId.isEmpty()
                || hostId.equals(host.agentId)) return host;
        for (RemoteHost item : store.hosts()) if (hostId.equals(item.agentId)) return item;
        return null;
    }

    private void updateNotification(RemoteHost host, String callId) {
        RemoteState.ActiveCall call = RemoteState.active;
        if (call == null || !call.id.equals(callId)) call = null;
        Notification notification = CallNotifier.audioNotification(this, host, call);
        android.app.NotificationManager manager = getSystemService(android.app.NotificationManager.class);
        if (manager != null) manager.notify(CallNotifier.AUDIO_ID, notification);
    }

    private Notification genericNotification() {
        Intent screen = new Intent(this, CallActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(this, CallNotifier.AUDIO_ID, screen,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this, CallNotifier.AUDIO_CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_phone_call)
                .setContentTitle("AirSIM 通话音频")
                .setContentText("正在建立双向音频")
                .setContentIntent(content)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .build();
    }
}
