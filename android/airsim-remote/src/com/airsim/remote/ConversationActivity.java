package com.airsim.remote;

import android.app.Activity;
import android.content.res.Configuration;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** SMS thread backed by the paired Android host. */
public final class ConversationActivity extends Activity {
    public static final String EXTRA_PEER = "peer";
    public static final String EXTRA_NEW = "new_message";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            render();
            handler.postDelayed(this, 1_500);
        }
    };
    private String peer = "";
    private MessageStore messages;
    private HostStore hosts;
    private TextView titleView;
    private LinearLayout recipientBox;
    private EditText recipientInput;
    private LinearLayout messageList;
    private ScrollView scroll;
    private EditText input;
    private TextView send;
    private String lastSignature = "";
    private String draft = "";
    private int draftSelection = 0;
    private boolean draftFocused;
    private String recipientDraft = "";
    private int recipientSelection = 0;
    private boolean recipientFocused;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String requestedPeer = getIntent().getStringExtra(EXTRA_PEER);
        peer = requestedPeer == null ? "" : requestedPeer.trim();
        boolean newMessage = getIntent().getBooleanExtra(EXTRA_NEW, false);
        if (peer.isEmpty() && !newMessage) {
            finish();
            return;
        }
        messages = new MessageStore(this);
        hosts = new HostStore(this);
        if (!peer.isEmpty()) messages.markRead(peer);
        setContentView(buildPage());
    }

    private View buildPage() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        Ui.applySystemBars(this, root);

        int side = Math.max(16, AdaptiveLayout.sidePaddingDp(
                Ui.windowWidthDp(this), AdaptiveLayout.CONVERSATION_MAX_DP));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, side), Ui.dp(this, 10),
                Ui.dp(this, side), Ui.dp(this, 8));
        TextView back = Ui.secondaryButton(this, "‹ 短信");
        back.setOnClickListener(ignored -> finish());
        header.addView(back);
        titleView = Ui.label(this, peer.isEmpty() ? "新短信" : peer, 20, Ui.TEXT,
                Gravity.START);
        titleView.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titleParams.leftMargin = Ui.dp(this, 12);
        header.addView(titleView, titleParams);
        root.addView(header);

        recipientBox = null;
        recipientInput = null;
        if (peer.isEmpty()) {
            recipientBox = new LinearLayout(this);
            recipientBox.setOrientation(LinearLayout.VERTICAL);
            recipientBox.setPadding(Ui.dp(this, side), Ui.dp(this, 0),
                    Ui.dp(this, side), Ui.dp(this, 8));
            recipientBox.addView(Ui.overline(this, "新短信收件人"));
            recipientInput = Ui.input(this, "收件人手机号（含区号或服务号码）",
                    InputType.TYPE_CLASS_PHONE);
            recipientInput.setText(recipientDraft);
            if (!recipientDraft.isEmpty()) {
                recipientInput.setSelection(Math.max(0,
                        Math.min(recipientSelection, recipientDraft.length())));
            }
            recipientBox.addView(recipientInput, Ui.top(this, 5));
            root.addView(recipientBox);
        }

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        messageList = new LinearLayout(this);
        messageList.setOrientation(LinearLayout.VERTICAL);
        messageList.setPadding(Ui.dp(this, side), Ui.dp(this, 10),
                Ui.dp(this, side), Ui.dp(this, 18));
        scroll.addView(messageList, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(Ui.dp(this, side), Ui.dp(this, 8),
                Ui.dp(this, side), Ui.dp(this, 12));
        composer.setBackgroundColor(Ui.BG);
        input = Ui.input(this, "短信内容", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setSingleLine(false);
        input.setMaxLines(5);
        input.setText(draft);
        composer.addView(input, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        send = Ui.primaryButton(this, "发送", Ui.ACCENT);
        send.setTextColor(Ui.BG);
        send.setOnClickListener(ignored -> sendMessage());
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sendParams.leftMargin = Ui.dp(this, 8);
        composer.addView(send, sendParams);
        root.addView(composer);
        return root;
    }

    private void render() {
        render(false);
    }

    private void render(boolean force) {
        if (messageList == null) return;
        List<JSONObject> values = peer.isEmpty()
                ? new java.util.ArrayList<>() : messages.messages(peer);
        String signature = values.toString();
        if (!force && signature.equals(lastSignature) && messageList.getChildCount() > 0) {
            return;
        }
        lastSignature = signature;
        messageList.removeAllViews();
        if (values.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.label(this, peer.isEmpty() ? "新短信" : "暂无消息",
                    17, Ui.TEXT, Gravity.START));
            empty.addView(Ui.description(this, peer.isEmpty()
                    ? "输入收件人手机号，在下方编写短信内容后发送。"
                    : "发送一条短信开始会话。"), Ui.top(this, 4));
            messageList.addView(empty);
        } else {
            for (JSONObject value : values) messageList.addView(bubble(value), Ui.top(this, 7));
        }
        if (input == null || !input.hasFocus()) {
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private View bubble(JSONObject value) {
        boolean outgoing = value.optBoolean("outgoing", false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(outgoing ? Gravity.END : Gravity.START);
        LinearLayout bubble = new LinearLayout(this);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(Ui.dp(this, 13), Ui.dp(this, 10), Ui.dp(this, 13), Ui.dp(this, 9));
        bubble.setBackground(Ui.rounded(outgoing ? Ui.ACCENT : Ui.SURFACE_HIGH,
                16, outgoing ? 0 : Ui.BORDER, outgoing ? 0 : 1, this));
        TextView body = Ui.label(this, value.optString("body", ""), 15,
                outgoing ? Ui.BG : Ui.TEXT, Gravity.START);
        body.setTextIsSelectable(true);
        body.setMaxWidth(Ui.dp(this, AdaptiveLayout.bubbleMaxWidthDp(
                Ui.windowWidthDp(this))));
        bubble.addView(body);
        String timestamp = formatTime(value.optString("timestamp", ""));
        String simSlot = value.optString("sim_slot", "");
        if (!outgoing && !simSlot.isEmpty()) timestamp = simSlot + " · " + timestamp;
        TextView time = Ui.label(this, timestamp, 10,
                outgoing ? 0XAA07101A : Ui.MUTED, Gravity.END);
        bubble.addView(time, Ui.top(this, 3));
        row.addView(bubble);
        return row;
    }

    private void sendMessage() {
        String body = input.getText().toString().trim();
        if (body.isEmpty()) {
            toast("请输入短信内容");
            return;
        }
        String targetPeer = peer;
        if (targetPeer.isEmpty()) {
            if (recipientInput == null) return;
            targetPeer = recipientInput.getText().toString().trim();
            if (targetPeer.isEmpty()) {
                toast("请输入收件人手机号");
                recipientInput.requestFocus();
                return;
            }
        }
        RemoteHost host = hosts.active();
        if (host == null) {
            toast("请先配对安卓主机");
            return;
        }
        send.setEnabled(false);
        send.setText("发送中…");
        if (recipientInput != null) recipientInput.setEnabled(false);
        boolean relay = "relay".equals(RemoteState.transport)
                || (CloudRelayStore.isHostCurrent(this, host) && host.relayPreferred());
        String simAccount = host.simAccount == null ? "" : host.simAccount;
        final String finalTarget = targetPeer;
        new Thread(() -> {
            String error = "";
            try {
                if (relay) new RelayApi(host).sendSms(host.agentId, finalTarget, body, simAccount);
                else new AirSIMApi(host).sendSms(finalTarget, body, simAccount);
            } catch (Exception failure) {
                error = failure.getMessage() == null ? "短信发送失败" : failure.getMessage();
            }
            String finalError = error;
            runOnUiThread(() -> {
                send.setEnabled(true);
                send.setText("发送");
                if (recipientInput != null) recipientInput.setEnabled(true);
                if (!finalError.isEmpty()) {
                    toast(finalError);
                    return;
                }
                messages.addOutgoing(finalTarget, body);
                if (peer.isEmpty()) {
                    peer = finalTarget;
                    messages.markRead(peer);
                    CallNotifier.clearMessage(this, peer);
                    if (recipientBox != null) recipientBox.setVisibility(View.GONE);
                    if (titleView != null) titleView.setText(peer);
                }
                input.setText("");
                draft = "";
                draftSelection = 0;
                render(true);
            });
        }, "airsim-sms-send").start();
    }

    private static String formatTime(String iso) {
        if (iso == null || iso.isEmpty()) return "";
        try {
            return DateTimeFormatter.ofPattern("HH:mm")
                    .withZone(ZoneId.systemDefault())
                    .format(Instant.parse(iso));
        } catch (Exception ignored) {
            return "";
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        int scrollY = scroll == null ? 0 : scroll.getScrollY();
        boolean atBottom = scroll != null && messageList != null
                && scrollY + scroll.getHeight() >= messageList.getHeight()
                - Ui.dp(this, 8);
        if (input != null) {
            draft = input.getText().toString();
            draftSelection = Math.max(0, input.getSelectionStart());
            draftFocused = input.hasFocus();
        }
        if (recipientInput != null) {
            recipientDraft = recipientInput.getText().toString();
            recipientSelection = Math.max(0, recipientInput.getSelectionStart());
            recipientFocused = recipientInput.hasFocus();
        }
        setContentView(buildPage());
        if (input != null) {
            input.setText(draft);
            input.setSelection(Math.max(0, Math.min(draftSelection, draft.length())));
            if (draftFocused) input.requestFocus();
        }
        if (recipientInput != null) {
            recipientInput.setText(recipientDraft);
            recipientInput.setSelection(Math.max(0,
                    Math.min(recipientSelection, recipientDraft.length())));
            if (recipientFocused) recipientInput.requestFocus();
        }
        lastSignature = "";
        render(true);
        if (scroll != null) {
            scroll.post(() -> {
                if (atBottom) scroll.fullScroll(View.FOCUS_DOWN);
                else scroll.scrollTo(0, Math.max(0, scrollY));
            });
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (!peer.isEmpty()) messages.markRead(peer);
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
    }

    @Override protected void onPause() {
        if (input != null) {
            draft = input.getText().toString();
            draftSelection = Math.max(0, input.getSelectionStart());
        }
        if (recipientInput != null) {
            recipientDraft = recipientInput.getText().toString();
            recipientSelection = Math.max(0, recipientInput.getSelectionStart());
        }
        handler.removeCallbacks(refreshTask);
        super.onPause();
    }
}
