package com.airsim.remote;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.concurrent.atomic.AtomicBoolean;

/** Full-screen remote call surface and audio lifecycle owner. */
public final class CallActivity extends Activity {
    public static final String EXTRA_HOST_ID = "host_id";
    public static final String EXTRA_CALL_ID = "call_id";
    public static final String EXTRA_ACTION = "action";
    public static final String EXTRA_OPERATION_ID = "operation_id";
    public static final String EXTRA_NUMBER = "number";
    public static final String EXTRA_RELAY_UUID = "relay_call_uuid";
    public static final String EXTRA_RELAY_GENERATION = "relay_generation";
    public static final String EXTRA_RELAY_SECRET = "relay_call_secret";
    public static final String EXTRA_RELAY_MEDIA_URL = "relay_media_url";
    public static final String EXTRA_RELAY_AGENT_ID = "relay_agent_id";
    public static final String ACTION_ANSWER = "answer";
    public static final String ACTION_REJECT = "reject";
    private static final int REQUEST_AUDIO = 301;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean polling = new AtomicBoolean();
    private final Runnable timerTask = new Runnable() {
        @Override public void run() {
            updateTimer();
            handler.postDelayed(this, 1_000);
        }
    };
    private RemoteHost host;
    private String callId;
    private String pendingAction;
    private String fallbackNumber = "";
    private volatile boolean running;
    private Thread pollThread;
    private TextView phaseTitle;
    private TextView phaseDetail;
    private TextView numberView;
    private TextView timerView;
    private TextView audioStatus;
    private TextView recordingStatus;
    private TextView recordingButton;
    private LinearLayout incomingActions;
    private LinearLayout activeActions;
    private LinearLayout callControls;
    private LinearLayout keypad;
    private TextView muteButton;
    private TextView speakerButton;
    private TextView hangupButton;
    private long activeSince;
    private boolean audioStarted;
    private boolean ending;
    private boolean sawActive;
    private boolean keypadVisible;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setShowWhenLocked(true);
        setTurnScreenOn(true);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        String hostId = getIntent().getStringExtra(EXTRA_HOST_ID);
        callId = getIntent().getStringExtra(EXTRA_CALL_ID);
        if (callId == null) callId = "";
        fallbackNumber = getIntent().getStringExtra(EXTRA_NUMBER);
        if (fallbackNumber == null) fallbackNumber = "";
        pendingAction = getIntent().getStringExtra(EXTRA_ACTION);
        host = findHost(hostId);
        if (host == null) {
            finish();
            return;
        }
        String relayUuid = getIntent().getStringExtra(EXTRA_RELAY_UUID);
        String relaySecret = getIntent().getStringExtra(EXTRA_RELAY_SECRET);
        String relayMediaURL = getIntent().getStringExtra(EXTRA_RELAY_MEDIA_URL);
        if (relayUuid != null && !relayUuid.isEmpty()
                && relaySecret != null && !relaySecret.isEmpty()
                && relayMediaURL != null && !relayMediaURL.isEmpty()) {
            RelayApi.RelayCall relay = new RelayApi.RelayCall();
            relay.callId = callId;
            relay.callUuid = relayUuid;
            relay.generation = Math.max(1,
                    getIntent().getLongExtra(EXTRA_RELAY_GENERATION, 1));
            relay.callSecret = relaySecret;
            relay.mediaUrl = relayMediaURL;
            relay.agentId = getIntent().getStringExtra(EXTRA_RELAY_AGENT_ID);
            relay.number = fallbackNumber;
            RemoteState.publishRelayIncoming(relay, "ringing", false);
            RemoteConnectionService.start(this);
        }
        setContentView(buildPage());
        running = true;
        if (RemoteState.active != null) update(new JSONObject());
        if (ACTION_REJECT.equals(pendingAction)) {
            reject();
        } else if (ACTION_ANSWER.equals(pendingAction)) {
            answer();
        }
        startPolling();
        handler.post(timerTask);
    }

    private View buildPage() {
        int widthDp = Ui.windowWidthDp(this);
        boolean twoPane = AdaptiveLayout.twoPaneCall(widthDp);
        int sideDp = Math.max(AdaptiveLayout.CALL_SIDE_PADDING_DP,
                AdaptiveLayout.sidePaddingDp(widthDp, AdaptiveLayout.CALL_MAX_DP));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(4, 10, 18));
        Ui.applySystemBars(this, scroll, (bars, ime) -> {
            int availablePx = getResources().getDisplayMetrics().widthPixels
                    - bars.left - bars.right;
            int availableDp = Math.round(availablePx
                    / getResources().getDisplayMetrics().density);
            resizeKeypad(availableDp, twoPane);
        });

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(twoPane ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        content.setPadding(Ui.dp(this, sideDp), Ui.dp(this, 28),
                Ui.dp(this, sideDp), Ui.dp(this, 24));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.CENTER_HORIZONTAL);
        phaseTitle = Ui.label(this, "AirSIM 通话", 17, Ui.MUTED, Gravity.CENTER);
        info.addView(phaseTitle);
        numberView = Ui.label(this, fallbackNumber.isEmpty() ? "正在获取通话…" : fallbackNumber,
                34, Ui.TEXT, Gravity.CENTER);
        numberView.setTypeface(Typeface.DEFAULT_BOLD);
        info.addView(numberView, Ui.top(this, 10));
        phaseDetail = Ui.label(this, "", 14, Ui.MUTED, Gravity.CENTER);
        info.addView(phaseDetail, Ui.top(this, 8));
        timerView = Ui.label(this, "", 16, Ui.ACCENT, Gravity.CENTER);
        info.addView(timerView, Ui.top(this, 9));
        audioStatus = Ui.label(this, "", 12, Ui.MUTED, Gravity.CENTER);
        info.addView(audioStatus, Ui.top(this, 6));
        recordingStatus = Ui.label(this, "", 12, Ui.WARNING, Gravity.CENTER);
        recordingStatus.setVisibility(View.GONE);
        info.addView(recordingStatus, Ui.top(this, 6));
        recordingButton = Ui.secondaryButton(this, "停止录音");
        recordingButton.setVisibility(View.GONE);
        recordingButton.setOnClickListener(ignored -> {
            CallAudioService.stopRecording();
            toast("录音已停止");
            update(new JSONObject());
        });
        info.addView(recordingButton, Ui.top(this, 6));

        LinearLayout actionsArea = new LinearLayout(this);
        actionsArea.setOrientation(LinearLayout.VERTICAL);
        actionsArea.setGravity(Gravity.CENTER_HORIZONTAL);

        keypad = buildKeypad();
        keypad.setVisibility(keypadVisible ? View.VISIBLE : View.GONE);
        actionsArea.addView(keypad, Ui.top(this, 8));

        incomingActions = Ui.row(this);
        incomingActions.setGravity(Gravity.CENTER);
        TextView answer = Ui.primaryButton(this, "接听", Ui.ACCENT);
        answer.setTextColor(Ui.BG);
        answer.setOnClickListener(ignored -> answer());
        incomingActions.addView(answer, rowWeightParams(0));
        TextView reject = Ui.primaryButton(this, "拒接", Ui.DANGER);
        reject.setOnClickListener(ignored -> reject());
        incomingActions.addView(reject, rowWeightParams(10));
        actionsArea.addView(incomingActions, Ui.top(this, 16));

        activeActions = new LinearLayout(this);
        activeActions.setOrientation(LinearLayout.VERTICAL);
        activeActions.setGravity(Gravity.CENTER_HORIZONTAL);
        activeActions.setVisibility(View.GONE);

        LinearLayout controls = Ui.row(this);
        controls.setGravity(Gravity.CENTER);
        callControls = controls;
        muteButton = compactSecondary("静音");
        muteButton.setOnClickListener(ignored -> toggleMute());
        controls.addView(muteButton, rowWeightParams(0));
        speakerButton = compactSecondary("扬声器");
        speakerButton.setOnClickListener(ignored -> toggleSpeaker());
        controls.addView(speakerButton, rowWeightParams(6));
        TextView keypadButton = compactSecondary("键盘");
        keypadButton.setOnClickListener(ignored -> toggleKeypad());
        controls.addView(keypadButton, rowWeightParams(6));
        activeActions.addView(controls, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        hangupButton = Ui.primaryButton(this, "挂断", Ui.DANGER);
        hangupButton.setOnClickListener(ignored -> hangup());
        LinearLayout.LayoutParams hangupParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hangupParams.topMargin = Ui.dp(this, 18);
        activeActions.addView(hangupButton, hangupParams);
        actionsArea.addView(activeActions, Ui.top(this, 12));

        if (twoPane) {
            content.addView(info, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            right.leftMargin = Ui.dp(this, AdaptiveLayout.KEYPAD_GAP_DP);
            content.addView(actionsArea, right);
        } else {
            content.addView(info, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            View spacer = new View(this);
            content.addView(spacer, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            content.addView(actionsArea, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return scroll;
    }

    private TextView compactSecondary(String text) {
        TextView button = Ui.secondaryButton(this, text);
        button.setTextSize(13);
        button.setSingleLine(true);
        button.setPadding(Ui.dp(this, 6), Ui.dp(this, 12),
                Ui.dp(this, 6), Ui.dp(this, 12));
        return button;
    }

    private LinearLayout.LayoutParams rowWeightParams(int leftMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (leftMarginDp > 0) params.leftMargin = Ui.dp(this, leftMarginDp);
        return params;
    }

    private LinearLayout buildKeypad() {
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setGravity(Gravity.CENTER);
        int widthDp = Ui.windowWidthDp(this);
        int keyWidth = AdaptiveLayout.keypadKeyWidthDp(widthDp,
                AdaptiveLayout.twoPaneCall(widthDp));
        String[][] keys = {{"1", "2", "3"}, {"4", "5", "6"}, {"7", "8", "9"}, {"*", "0", "#"}};
        for (String[] row : keys) {
            LinearLayout line = Ui.row(this);
            line.setGravity(Gravity.CENTER);
            for (String key : row) {
                TextView button = Ui.secondaryButton(this, key);
                button.setTextSize(20);
                button.setOnClickListener(ignored -> sendDtmf(key));
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        Ui.dp(this, keyWidth), Ui.dp(this, 52));
                params.leftMargin = Ui.dp(this, 3);
                params.rightMargin = Ui.dp(this, 3);
                params.topMargin = Ui.dp(this, 3);
                line.addView(button, params);
            }
            grid.addView(line);
        }
        return grid;
    }

    private void resizeKeypad(int widthDp, boolean twoPane) {
        if (keypad == null) return;
        int keyWidth = Ui.dp(this, AdaptiveLayout.keypadKeyWidthDp(widthDp, twoPane));
        for (int rowIndex = 0; rowIndex < keypad.getChildCount(); rowIndex++) {
            View row = keypad.getChildAt(rowIndex);
            if (!(row instanceof LinearLayout)) continue;
            LinearLayout line = (LinearLayout) row;
            for (int keyIndex = 0; keyIndex < line.getChildCount(); keyIndex++) {
                View key = line.getChildAt(keyIndex);
                ViewGroup.LayoutParams raw = key.getLayoutParams();
                if (!(raw instanceof LinearLayout.LayoutParams)) continue;
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) raw;
                if (params.width == keyWidth) continue;
                params.width = keyWidth;
                key.setLayoutParams(params);
            }
        }
    }

    private void startPolling() {
        RemoteState.ActiveCall current = RemoteState.active;
        if (host.relayPreferred() || "relay".equals(RemoteState.transport)
                || (current != null && current.relay)) {
            pollThread = new Thread(() -> {
                while (running) {
                    runOnUiThread(() -> update(new JSONObject()));
                    try {
                        Thread.sleep(500);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }, "airsim-relay-call-state");
            pollThread.start();
            return;
        }
        pollThread = new Thread(() -> {
            AirSIMApi api;
            try {
                api = new AirSIMApi(host);
            } catch (Exception invalid) {
                runOnUiThread(() -> {
                    phaseDetail.setText("配对密钥无效");
                    toast("配对密钥无效，请重新配对");
                    finish();
                });
                return;
            }
            while (running) {
                try {
                    JSONObject snapshot = api.status();
                    RemoteState.publish(snapshot);
                    runOnUiThread(() -> update(snapshot));
                    if (!running) break;
                } catch (Exception error) {
                    String message = error.getMessage() == null
                            ? "无法连接安卓手机" : error.getMessage();
                    runOnUiThread(() -> {
                        phaseDetail.setText(message);
                        audioStatus.setText("控制链路中断");
                    });
                }
                try {
                    Thread.sleep(1_000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }, "airsim-call-poll");
        pollThread.start();
    }

    private void update(JSONObject snapshot) {
        RemoteState.ActiveCall active = RemoteState.active;
        if (active == null) {
            if (recordingStatus != null) recordingStatus.setVisibility(View.GONE);
            if (recordingButton != null) recordingButton.setVisibility(View.GONE);
            if (sawActive && !ending) {
                endAndFinish();
                return;
            }
            if (!ending) {
                phaseTitle.setText("正在呼叫");
                phaseDetail.setText("等待安卓手机确认");
                incomingActions.setVisibility(View.GONE);
                activeActions.setVisibility(View.VISIBLE);
                callControls.setVisibility(View.GONE);
                hangupButton.setText("取消");
            }
            return;
        }
        sawActive = true;
        if (callId.isEmpty() || !callId.equals(active.id)) {
            if (callId.isEmpty() || active.ringing() || active.dialing()) callId = active.id;
        }
        numberView.setText(active.title());
        String slot = active.slotIndex >= 0 ? " · SIM " + (active.slotIndex + 1) : "";
        if (active.ringing()) {
            phaseTitle.setText("AirSIM 远程来电");
            phaseDetail.setText("安卓手机正在响铃" + slot);
            incomingActions.setVisibility(View.VISIBLE);
            activeActions.setVisibility(View.GONE);
            audioStatus.setText("接听后建立双向音频");
        } else if (active.dialing()) {
            phaseTitle.setText("正在呼叫");
            phaseDetail.setText("等待运营商接通");
            incomingActions.setVisibility(View.GONE);
            activeActions.setVisibility(View.VISIBLE);
            callControls.setVisibility(View.GONE);
            hangupButton.setText("取消");
        } else if (active.active() || "held".equals(active.state)) {
            CallNotifier.clearIncoming(this, active.id);
            hangupButton.setText("挂断");
            phaseTitle.setText("AirSIM 通话");
            phaseDetail.setText(("held".equals(active.state) ? "通话保持" : "通话中") + slot);
            incomingActions.setVisibility(View.GONE);
            activeActions.setVisibility(View.VISIBLE);
            callControls.setVisibility(View.VISIBLE);
            if (activeSince == 0 && active.active()) activeSince = System.currentTimeMillis();
            if (active.active()) startAudioIfPossible();
            audioStatus.setText(CallAudioService.isRunning()
                    ? CallAudioService.status()
                    : (audioStarted ? "音频不可用" : "正在建立音频…"));
        } else if (active.terminal()) {
            endAndFinish();
        }
        updateRecordingIndicator(active);
    }

    private void updateRecordingIndicator(RemoteState.ActiveCall active) {
        if (recordingStatus == null || recordingButton == null) return;
        boolean connected = active != null && !active.ringing() && !active.dialing()
                && !active.terminal();
        boolean recording = connected && CallAudioService.isRecording();
        String state = CallAudioService.recordingState();
        if (recording) {
            recordingStatus.setText("● 正在录音");
            recordingStatus.setTextColor(Ui.WARNING);
            recordingStatus.setVisibility(View.VISIBLE);
            recordingButton.setVisibility(View.VISIBLE);
        } else if (connected && state != null && state.startsWith("录音")) {
            recordingStatus.setText(state);
            recordingStatus.setTextColor(Ui.MUTED);
            recordingStatus.setVisibility(View.VISIBLE);
            recordingButton.setVisibility(View.GONE);
        } else {
            recordingStatus.setVisibility(View.GONE);
            recordingButton.setVisibility(View.GONE);
        }
    }

    private void answer() {
        if (ending) return;
        phaseDetail.setText("正在接听…");
        callId = callId == null ? "" : callId;
        RemoteState.ActiveCall active = RemoteState.active;
        if (active != null && active.relay) {
            sendRelayAction(active, "answer", "接听失败");
            return;
        }
        sendAction(api -> api.answer(callId), "接听失败");
    }

    private void sendRelayAction(RemoteState.ActiveCall active, String action, String label) {
        new Thread(() -> {
            String error = "";
            try {
                new RelayApi(host).callAction(relayCall(active), action);
            } catch (Exception failure) {
                error = failure.getMessage() == null ? label : failure.getMessage();
            }
            String finalError = error;
            runOnUiThread(() -> {
                if (!finalError.isEmpty()) {
                    phaseDetail.setText(finalError);
                    toast(finalError);
                }
            });
        }, "airsim-relay-call-action").start();
    }

    private static RelayApi.RelayCall relayCall(RemoteState.ActiveCall active) {
        RelayApi.RelayCall call = new RelayApi.RelayCall();
        call.callId = active.id;
        call.callUuid = active.callUuid;
        call.generation = active.generation;
        call.callSecret = active.callSecret;
        call.mediaUrl = active.mediaUrl;
        call.agentId = active.agentId;
        call.number = active.number;
        call.direction = active.direction;
        return call;
    }

    private void reject() {
        if (ending) return;
        ending = true;
        String target = callId;
        RemoteState.ActiveCall active = RemoteState.active;
        boolean relay = active != null && active.relay;
        new Thread(() -> {
            try {
                if (relay) new RelayApi(host).callAction(relayCall(active), "reject");
                else new AirSIMApi(host).reject(target);
            } catch (Exception ignored) {}
            runOnUiThread(() -> {
                CallNotifier.clearIncoming(this, target);
                finish();
            });
        }, "airsim-call-reject").start();
    }

    private void hangup() {
        if (ending) return;
        ending = true;
        String requested = callId;
        phaseDetail.setText("正在挂断…");
        RemoteState.ActiveCall active = RemoteState.active;
        boolean relay = active != null && active.relay;
        new Thread(() -> {
            String target = requested;
            if (relay) {
                try {
                    new RelayApi(host).callAction(relayCall(active), "end");
                } catch (Exception ignored) {}
            } else {
                AirSIMApi api;
                try {
                    api = new AirSIMApi(host);
                } catch (Exception invalid) {
                    runOnUiThread(this::finish);
                    return;
                }
                try {
                    if (target == null || target.isEmpty()) {
                        JSONObject status = api.status();
                        JSONObject raw = status.optJSONObject("active");
                        if (raw != null) target = raw.optString("id", "");
                    }
                    if (target != null && !target.isEmpty()) api.hangup(target);
                } catch (Exception ignored) {
                    // The call may already have ended; close the local surface anyway.
                }
            }
            String finalTarget = target == null ? "" : target;
            runOnUiThread(() -> {
                CallNotifier.clearIncoming(this, finalTarget);
                CallAudioService.stop(this);
                finish();
            });
        }, "airsim-call-hangup").start();
    }

    private void sendAction(Action action, String errorLabel) {
        String target = callId;
        new Thread(() -> {
            String error = "";
            try {
                action.run(new AirSIMApi(host));
            } catch (Exception failure) {
                error = failure.getMessage() == null ? errorLabel : failure.getMessage();
            }
            String finalError = error;
            runOnUiThread(() -> {
                if (!finalError.isEmpty()) {
                    phaseDetail.setText(finalError);
                    toast(finalError);
                }
            });
        }, "airsim-call-control").start();
    }

    private interface Action {
        void run(AirSIMApi api) throws Exception;
    }

    private void startAudioIfPossible() {
        if (audioStarted || ending) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO);
            return;
        }
        audioStarted = true;
        RemoteState.ActiveCall active = RemoteState.active;
        if (active != null && active.relay) {
            CallAudioService.startRelay(this, host.agentId, callId, relayCall(active));
            audioStatus.setText("正在建立 Relay 音频…");
        } else {
            CallAudioService.start(this, host.agentId, callId);
            audioStatus.setText("正在建立双向音频…");
        }
    }

    private void toggleMute() {
        boolean muted = !CallAudioService.isMuted();
        CallAudioService.setMuted(muted);
        muteButton.setText(muted ? "取消静音" : "静音");
        muteButton.setTextColor(muted ? Ui.WARNING : Ui.TEXT);
        RemoteState.ActiveCall active = RemoteState.active;
        if (active != null && active.relay) return;
        final RemoteHost target = host;
        new Thread(() -> {
            try {
                new AirSIMApi(target).setMuted(muted);
            } catch (Exception ignored) {}
        }, "airsim-mute").start();
    }

    private void toggleSpeaker() {
        boolean speaker = !CallAudioService.isSpeaker();
        CallAudioService.setSpeaker(speaker);
        speakerButton.setText(speaker ? "听筒" : "扬声器");
        speakerButton.setTextColor(speaker ? Ui.ACCENT : Ui.TEXT);
    }

    private void toggleKeypad() {
        keypadVisible = !keypadVisible;
        keypad.setVisibility(keypadVisible ? View.VISIBLE : View.GONE);
    }

    private void sendDtmf(String digit) {
        String target = callId;
        RemoteState.ActiveCall active = RemoteState.active;
        boolean relay = active != null && active.relay;
        new Thread(() -> {
            try {
                if (relay) new RelayApi(host).dtmf(
                        active.agentId == null || active.agentId.isEmpty()
                                ? host.agentId : active.agentId,
                        relayCall(active), digit);
                else new AirSIMApi(host).dtmf(target, digit);
            } catch (Exception error) {
                runOnUiThread(() -> toast("DTMF 发送失败"));
            }
        }, "airsim-dtmf").start();
    }

    private void updateTimer() {
        if (activeSince <= 0 || timerView == null) return;
        long seconds = (System.currentTimeMillis() - activeSince) / 1000;
        timerView.setText(String.format(java.util.Locale.ROOT, "%02d:%02d",
                seconds / 60, seconds % 60));
        if (CallAudioService.isRunning()) audioStatus.setText(CallAudioService.status());
    }

    private void endAndFinish() {
        if (ending) return;
        ending = true;
        running = false;
        CallAudioService.stop(this);
        handler.postDelayed(() -> {
            if (!isFinishing()) finish();
        }, 400);
    }

    private RemoteHost findHost(String hostId) {
        HostStore store = new HostStore(this);
        RemoteHost active = store.active();
        if (active == null || hostId == null || hostId.isEmpty()
                || hostId.equals(active.agentId)) return active;
        for (RemoteHost item : store.hosts()) if (hostId.equals(item.agentId)) return item;
        return null;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String incomingCall = intent.getStringExtra(EXTRA_CALL_ID);
        if (incomingCall != null && !incomingCall.isEmpty()) callId = incomingCall;
        String action = intent.getStringExtra(EXTRA_ACTION);
        if (ACTION_ANSWER.equals(action)) answer();
        else if (ACTION_REJECT.equals(action)) reject();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                                     int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_AUDIO && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startAudioIfPossible();
        } else if (requestCode == REQUEST_AUDIO) {
            phaseDetail.setText("未授权麦克风，仍可控制通话但无法双向语音");
        }
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (host == null || isFinishing()) return;
        // Rebuild only the view hierarchy; call id, audio session, timer and
        // polling thread survive folding/unfolding without re-dialing.
        setContentView(buildPage());
        keypad.setVisibility(keypadVisible ? View.VISIBLE : View.GONE);
        boolean muted = CallAudioService.isMuted();
        muteButton.setText(muted ? "取消静音" : "静音");
        muteButton.setTextColor(muted ? Ui.WARNING : Ui.TEXT);
        boolean speaker = CallAudioService.isSpeaker();
        speakerButton.setText(speaker ? "听筒" : "扬声器");
        speakerButton.setTextColor(speaker ? Ui.ACCENT : Ui.TEXT);
        update(new JSONObject());
        updateTimer();
    }

    @Override protected void onDestroy() {
        running = false;
        handler.removeCallbacks(timerTask);
        if (pollThread != null) pollThread.interrupt();
        super.onDestroy();
    }
}
