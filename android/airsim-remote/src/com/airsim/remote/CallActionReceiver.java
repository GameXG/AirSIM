package com.airsim.remote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Reject/hang up from a notification without opening the call UI. */
public final class CallActionReceiver extends BroadcastReceiver {
    public static final String ACTION_REJECT = "com.airsim.remote.action.REJECT";
    public static final String ACTION_HANGUP = "com.airsim.remote.action.HANGUP";
    private static final String ACTION = "com.airsim.remote.CALL_ACTION";
    private static final String EXTRA_HOST = "host_id";
    private static final String EXTRA_CALL = "call_id";
    private static final String EXTRA_ACTION = "action";

    static Intent intent(Context context, String hostId, String callId, String action) {
        return new Intent(context, CallActionReceiver.class)
                .setAction(ACTION)
                .putExtra(EXTRA_HOST, hostId)
                .putExtra(EXTRA_CALL, callId)
                .putExtra(EXTRA_ACTION, action);
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || !ACTION.equals(intent.getAction())) return;
        String action = intent.getStringExtra(EXTRA_ACTION);
        if (!ACTION_REJECT.equals(action) && !ACTION_HANGUP.equals(action)) return;
        String hostId = intent.getStringExtra(EXTRA_HOST);
        String callId = intent.getStringExtra(EXTRA_CALL);
        if (callId == null || callId.isEmpty()) {
            RemoteState.ActiveCall active = RemoteState.active;
            callId = active == null ? "" : active.id;
        }
        if (callId.isEmpty()) return;
        PendingResult pending = goAsync();
        String targetHost = hostId;
        String targetCall = callId;
        new Thread(() -> {
            try {
                RemoteHost host = findHost(context, targetHost);
                if (host == null) return;
                AirSIMApi api = new AirSIMApi(host);
                if (ACTION_REJECT.equals(action)) api.reject(targetCall);
                else api.hangup(targetCall);
                CallNotifier.clearIncoming(context, targetCall);
                if (ACTION_HANGUP.equals(action)) CallAudioService.stop(context);
            } catch (Exception error) {
                android.util.Log.w("AirSIMRemote", "call action failed: "
                        + error.getClass().getSimpleName());
            } finally {
                pending.finish();
            }
        }, "airsim-call-action").start();
    }

    private static RemoteHost findHost(Context context, String hostId) {
        HostStore store = new HostStore(context);
        RemoteHost host = store.active();
        if (host == null || hostId == null || hostId.isEmpty()
                || hostId.equals(host.agentId)) return host;
        for (RemoteHost item : store.hosts()) {
            if (hostId.equals(item.agentId)) return item;
        }
        return null;
    }
}
