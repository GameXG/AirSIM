package com.airsim.remote;

import android.app.Activity;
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
import java.util.ArrayList;
import java.util.List;

/**
 * Reusable SMS thread / new-message pane used by the expanded two-pane
 * Messages page. It owns its recipient/body drafts so folding, unfolding or
 * rotation can recreate the views without losing the user's input.
 */
final class SmsConversationPanel {
    interface Listener {
        void onPeerChanged(String peer);
    }

    private final Activity activity;
    private final MessageStore messages;
    private final HostStore hosts;
    private final Listener listener;
    private final LinearLayout root;
    private final LinearLayout recipientBox;
    private final EditText recipientInput;
    private final ScrollView scroll;
    private final LinearLayout messageList;
    private final EditText input;
    private final TextView send;
    private String peer;
    private String lastSignature = "";
    private String draft;
    private int draftSelection;
    private boolean draftFocused;
    private String recipientDraft;
    private int recipientSelection;
    private boolean recipientFocused;

    SmsConversationPanel(Activity activity, String initialPeer, String recipientDraft,
                         String bodyDraft, int sidePadding, Listener listener) {
        this.activity = activity;
        this.messages = new MessageStore(activity);
        this.hosts = new HostStore(activity);
        this.listener = listener;
        this.peer = initialPeer == null ? "" : initialPeer.trim();
        this.recipientDraft = recipientDraft == null ? "" : recipientDraft;
        this.draft = bodyDraft == null ? "" : bodyDraft;

        root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        recipientBox = new LinearLayout(activity);
        recipientBox.setOrientation(LinearLayout.VERTICAL);
        recipientBox.setPadding(Ui.dp(activity, sidePadding), Ui.dp(activity, 0),
                Ui.dp(activity, sidePadding), Ui.dp(activity, 8));
        recipientBox.addView(Ui.overline(activity, "新短信收件人"));
        recipientInput = Ui.input(activity, "收件人手机号（含区号或服务号码）",
                InputType.TYPE_CLASS_PHONE);
        recipientInput.setText(this.recipientDraft);
        if (!this.recipientDraft.isEmpty()) {
            recipientInput.setSelection(this.recipientDraft.length());
        }
        recipientBox.addView(recipientInput, Ui.top(activity, 5));
        recipientBox.setVisibility(this.peer.isEmpty() ? View.VISIBLE : View.GONE);
        root.addView(recipientBox);

        scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        messageList = new LinearLayout(activity);
        messageList.setOrientation(LinearLayout.VERTICAL);
        messageList.setPadding(Ui.dp(activity, sidePadding), Ui.dp(activity, 10),
                Ui.dp(activity, sidePadding), Ui.dp(activity, 18));
        scroll.addView(messageList, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout composer = new LinearLayout(activity);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        composer.setGravity(Gravity.CENTER_VERTICAL);
        composer.setPadding(Ui.dp(activity, sidePadding), Ui.dp(activity, 8),
                Ui.dp(activity, sidePadding), Ui.dp(activity, 12));
        composer.setBackgroundColor(Ui.BG);
        input = Ui.input(activity, "短信内容", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setSingleLine(false);
        input.setMaxLines(5);
        input.setText(this.draft);
        if (!this.draft.isEmpty()) input.setSelection(this.draft.length());
        composer.addView(input, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        send = Ui.primaryButton(activity, "发送", Ui.ACCENT);
        send.setTextColor(Ui.BG);
        send.setOnClickListener(ignored -> sendMessage());
        LinearLayout.LayoutParams sendParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sendParams.leftMargin = Ui.dp(activity, 8);
        composer.addView(send, sendParams);
        root.addView(composer);
    }

    View view() {
        return root;
    }

    String peer() {
        return peer;
    }

    void capture() {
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
    }

    String bodyDraft() {
        return draft == null ? "" : draft;
    }

    String recipientDraft() {
        return recipientDraft == null ? "" : recipientDraft;
    }

    int bodySelection() {
        return draftSelection;
    }

    int recipientSelection() {
        return recipientSelection;
    }

    boolean bodyFocused() {
        return draftFocused;
    }

    boolean recipientFocused() {
        return recipientFocused;
    }

    void restoreDraftState(int bodySelection, boolean bodyFocused,
                           int recipientSelection, boolean recipientFocused) {
        if (input != null) {
            int end = input.getText() == null ? 0 : input.getText().length();
            input.setSelection(Math.max(0, Math.min(bodySelection, end)));
            if (bodyFocused) input.requestFocus();
        }
        if (recipientInput != null) {
            int end = recipientInput.getText() == null ? 0 : recipientInput.getText().length();
            recipientInput.setSelection(Math.max(0, Math.min(recipientSelection, end)));
            if (recipientFocused && peer.isEmpty()) recipientInput.requestFocus();
        }
    }

    void refresh() {
        if (!peer.isEmpty()) messages.markRead(peer);
        render(false);
    }

    void render(boolean force) {
        if (messageList == null) return;
        List<JSONObject> values = peer.isEmpty()
                ? new ArrayList<>() : messages.messages(peer);
        String signature = values.toString();
        if (!force && signature.equals(lastSignature) && messageList.getChildCount() > 0) {
            return;
        }
        lastSignature = signature;
        messageList.removeAllViews();
        if (values.isEmpty()) {
            LinearLayout empty = Ui.card(activity);
            empty.addView(Ui.label(activity, peer.isEmpty() ? "新短信" : "暂无消息",
                    17, Ui.TEXT, Gravity.START));
            empty.addView(Ui.description(activity, peer.isEmpty()
                    ? "输入收件人手机号，在下方编写短信内容后发送。"
                    : "发送一条短信开始会话。"), Ui.top(activity, 4));
            messageList.addView(empty);
        } else {
            for (JSONObject value : values) {
                messageList.addView(bubble(value), Ui.top(activity, 7));
            }
        }
        if (input == null || !input.hasFocus()) {
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        }
    }

    private View bubble(JSONObject value) {
        boolean outgoing = value.optBoolean("outgoing", false);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(outgoing ? Gravity.END : Gravity.START);
        LinearLayout bubble = new LinearLayout(activity);
        bubble.setOrientation(LinearLayout.VERTICAL);
        bubble.setPadding(Ui.dp(activity, 13), Ui.dp(activity, 10),
                Ui.dp(activity, 13), Ui.dp(activity, 9));
        bubble.setBackground(Ui.rounded(outgoing ? Ui.ACCENT : Ui.SURFACE_HIGH,
                16, outgoing ? 0 : Ui.BORDER, outgoing ? 0 : 1, activity));
        TextView body = Ui.label(activity, value.optString("body", ""), 15,
                outgoing ? Ui.BG : Ui.TEXT, Gravity.START);
        body.setTextIsSelectable(true);
        body.setMaxWidth(Ui.dp(activity, AdaptiveLayout.bubbleMaxWidthDp(
                Ui.windowWidthDp(activity))));
        bubble.addView(body);
        String timestamp = formatTime(value.optString("timestamp", ""));
        String simSlot = value.optString("sim_slot", "");
        if (!outgoing && !simSlot.isEmpty()) timestamp = simSlot + " · " + timestamp;
        TextView time = Ui.label(activity, timestamp, 10,
                outgoing ? 0XAA07101A : Ui.MUTED, Gravity.END);
        bubble.addView(time, Ui.top(activity, 3));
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
                || (CloudRelayStore.isHostCurrent(activity, host) && host.relayPreferred());
        String simAccount = host.simAccount == null ? "" : host.simAccount;
        final String finalTarget = targetPeer;
        new Thread(() -> {
            String error = "";
            try {
                if (relay) {
                    new RelayApi(host).sendSms(host.agentId, finalTarget, body, simAccount);
                } else {
                    new AirSIMApi(host).sendSms(finalTarget, body, simAccount);
                }
            } catch (Exception failure) {
                error = failure.getMessage() == null ? "短信发送失败" : failure.getMessage();
            }
            String finalError = error;
            activity.runOnUiThread(() -> {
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
                    CallNotifier.clearMessage(activity, peer);
                    recipientInput.setText("");
                    recipientBox.setVisibility(View.GONE);
                }
                input.setText("");
                draft = "";
                draftSelection = 0;
                recipientDraft = "";
                recipientSelection = 0;
                if (listener != null) listener.onPeerChanged(peer);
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
        Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
    }
}
