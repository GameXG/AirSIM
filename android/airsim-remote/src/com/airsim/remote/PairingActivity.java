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
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** Discovery + six-digit encrypted pairing with an AirSIM Android host. */
public final class PairingActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, PairingClient.Discovery> discovered = new LinkedHashMap<>();
    private PairingBrowser browser;
    private EditText hostInput;
    private EditText portInput;
    private EditText codeInput;
    private CheckBox localOnly;
    private TextView status;
    private TextView pairButton;
    private LinearLayout discoveredContainer;
    private ScrollView scroll;
    private PairingClient.Discovery selected;
    private volatile boolean pairing;
    private String hostValue = "";
    private String portValue = "";
    private String codeValue = "";
    private boolean localOnlyValue;
    private String statusValue = "正在扫描同一 Wi-Fi 下的配对窗口…";
    private int statusColor = Ui.MUTED;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(buildPage());
    }

    private View buildPage() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        Ui.applySystemBars(this, root);

        int side = Math.max(16, AdaptiveLayout.sidePaddingDp(
                Ui.windowWidthDp(this), AdaptiveLayout.FORM_CONTENT_MAX_DP));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, side), Ui.dp(this, 12),
                Ui.dp(this, side), Ui.dp(this, 10));
        TextView back = Ui.secondaryButton(this, "‹ 返回");
        back.setOnClickListener(ignored -> finish());
        header.addView(back);
        TextView heading = Ui.title(this, "配对新设备");
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        headingParams.leftMargin = Ui.dp(this, 14);
        header.addView(heading, headingParams);
        root.addView(header);

        LinearLayout content = Ui.pageRoot(this);
        content.setPadding(content.getPaddingLeft(), Ui.dp(this, 6),
                content.getPaddingRight(), content.getPaddingBottom());
        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.overline(this, "一次性加密配对"));
        intro.addView(Ui.label(this, "在安卓手机打开配对窗口", 18, Ui.TEXT, Gravity.START),
                Ui.top(this, 5));
        intro.addView(Ui.description(this, "安卓 AirSIM「配对 iPhone」会显示六位码和地址。"
                + "本机只保存派生出的 VoWLAN 密钥，不会读取安卓短信或联系人。"), Ui.top(this, 6));
        content.addView(intro);

        content.addView(Ui.sectionTitle(this, "自动发现"), Ui.top(this, 20));
        status = Ui.description(this, statusValue);
        status.setTextColor(statusColor);
        content.addView(status, Ui.top(this, 6));
        discoveredContainer = new LinearLayout(this);
        discoveredContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(discoveredContainer, Ui.top(this, 6));
        for (PairingClient.Discovery discovery : discovered.values()) {
            addDiscoveredCard(discovery);
        }

        content.addView(Ui.sectionTitle(this, "手动地址"), Ui.top(this, 20));
        LinearLayout manual = Ui.card(this);
        hostInput = Ui.input(this, "安卓局域网 IPv4 / Tailscale 地址",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        hostInput.setText(hostValue);
        manual.addView(hostInput);
        portInput = Ui.input(this, "配对端口（安卓配对页显示）", InputType.TYPE_CLASS_NUMBER);
        portInput.setText(portValue);
        manual.addView(portInput, Ui.top(this, 8));
        codeInput = Ui.input(this, "六位配对码", InputType.TYPE_CLASS_NUMBER);
        codeInput.setSingleLine(true);
        codeInput.setText(codeValue);
        manual.addView(codeInput, Ui.top(this, 8));
        localOnly = new CheckBox(this);
        localOnly.setText("仅本地配对（不写入云端 Relay）");
        localOnly.setTextColor(Ui.TEXT);
        localOnly.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        // Cloud pairing is the default; the official Relay is pre-filled as a
        // fallback when the user has not saved a Relay address yet.
        localOnly.setChecked(localOnlyValue);
        localOnly.setOnCheckedChangeListener((ignored, checked) ->
                localOnlyValue = checked);
        manual.addView(localOnly, Ui.top(this, 8));
        manual.addView(Ui.description(this, "云端配对会把本机的 Relay 身份交给主机，"
                + "替换主机原有的 iPhone 云端注册；之后 iPhone 需重新配对才能恢复。"
                + "未保存 Relay 时会使用官方 Relay 并自动注册。"),
                Ui.top(this, 4));
        pairButton = Ui.primaryButton(this, pairing ? "正在配对…" : "加密配对", Ui.ACCENT);
        pairButton.setTextColor(Ui.BG);
        pairButton.setEnabled(!pairing);
        pairButton.setOnClickListener(ignored -> pair());
        manual.addView(pairButton, Ui.top(this, 12));
        content.addView(manual, Ui.top(this, 8));

        content.addView(Ui.description(this, "配对窗口仅两分钟有效。首次使用请让两台设备在同一 Wi-Fi；"
                + "Tailscale 地址可直接填写 100.x.y.z，但安卓端必须已允许自定义私网。"),
                Ui.top(this, 12));
        scroll = Ui.scroll(this, content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void pair() {
        if (pairing) return;
        String code = codeInput.getText().toString().trim();
        if (!code.matches("[0-9]{6}")) {
            toast("请输入六位配对码");
            return;
        }
        String host = hostInput.getText().toString().trim();
        int port;
        try {
            port = Integer.parseInt(portInput.getText().toString().trim());
        } catch (NumberFormatException invalid) {
            toast("请输入安卓配对页显示的端口");
            return;
        }
        if (host.isEmpty() || port <= 0 || port > 65535) {
            toast("请输入有效的安卓地址和端口");
            return;
        }
        CloudRelayStore cloudStore = new CloudRelayStore(this);
        JSONObject cloudRegistration;
        try {
            if (!localOnly.isChecked() && !cloudStore.configured()) {
                cloudStore.saveUrl(CloudIdentity.AUTHOR_RELAY_URL);
            }
            cloudRegistration = localOnly.isChecked()
                    ? null : cloudStore.registration();
        } catch (Exception invalid) {
            toast(invalid.getMessage() == null ? "云端 Relay 未配置" : invalid.getMessage());
            return;
        }
        if (!localOnly.isChecked() && cloudRegistration == null) {
            toast("请先在设置配置云端 Relay，或勾选仅本地配对");
            return;
        }
        String secret = PairingCrypto.base64URL(PairingCrypto.randomSecret());
        PairingClient.Discovery target = selected;
        if (target == null || !host.equals(target.host) || port != target.port) target = null;
        PairingClient.Discovery finalTarget = target;
        JSONObject finalCloudRegistration = cloudRegistration;
        pairing = true;
        setBusy(true, finalCloudRegistration == null
                ? "正在与安卓手机完成本地加密配对…" : "正在配对并接管主机云端注册…");
        new Thread(() -> {
            String error = "";
            PairingClient.PairingResult result = null;
            try {
                CloudRelayStore cloud = new CloudRelayStore(this);
                boolean offerE2E = finalCloudRegistration != null && cloud.supportsE2E();
                String pairingClientId = cloud.pairingClientId();
                if (finalCloudRegistration != null) {
                    // Relay must know this identity before the host starts
                    // publishing heartbeats and events under it.
                    cloud.register();
                }
                result = finalTarget == null
                        ? PairingClient.pairManualResult(host, port, code, secret,
                                finalCloudRegistration, offerE2E, pairingClientId)
                        : PairingClient.pairDiscoveredResult(finalTarget, code, secret,
                                finalCloudRegistration, offerE2E, pairingClientId);
                if (result.cloudPairing && result.registrationConfirmed) {
                    ClientE2EKeyStore keys = new ClientE2EKeyStore(this);
                    if (result.e2eKey != null) {
                        keys.save(result.host.agentId, result.e2eKey, cloud.deviceId());
                    } else {
                        // Confirmed cloud pairing without a key turns encryption off.
                        keys.remove(result.host.agentId);
                    }
                }
            } catch (Exception failure) {
                error = failure.getMessage() == null ? "配对失败" : failure.getMessage();
            }
            String finalError = error;
            PairingClient.PairingResult finalResult = result;
            runOnUiThread(() -> {
                pairing = false;
                setBusy(false, finalError.isEmpty() ? "配对成功" : finalError);
                if (finalResult != null) {
                    HostStore store = new HostStore(this);
                    store.save(finalResult.host);
                    store.setActive(finalResult.host.agentId);
                    RemoteConnectionService.start(this);
                    String encryption = finalResult.e2eKey != null && finalResult.registrationConfirmed
                            ? " · 云端短信已加密"
                            : finalResult.cloudPairing && finalResult.registrationConfirmed
                            ? " · 云端短信未加密"
                            : "";
                    Toast.makeText(this, "已连接 " + finalResult.host.displayName() + encryption,
                            Toast.LENGTH_SHORT).show();
                    handler.postDelayed(this::finish, 450);
                }
            });
        }, "airsim-pairing").start();
    }

    private void setBusy(boolean busy, String text) {
        if (pairButton != null) {
            pairButton.setEnabled(!busy);
            pairButton.setText(busy ? "正在配对…" : "加密配对");
        }
        setStatus(text, busy ? Ui.WARNING : Ui.MUTED);
    }

    private void setStatus(String text, int color) {
        statusValue = text == null ? "" : text;
        statusColor = color;
        if (status != null) {
            status.setText(statusValue);
            status.setTextColor(statusColor);
        }
    }

    private void showDiscovered(PairingClient.Discovery discovery) {
        String key = discovery.host + ":" + discovery.port;
        if (discovered.containsKey(key)) return;
        discovered.put(key, discovery);
        addDiscoveredCard(discovery);
    }

    private void addDiscoveredCard(PairingClient.Discovery discovery) {
        if (discoveredContainer == null) return;
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        card.addView(Ui.label(this, discovery.host, 15, Ui.TEXT, Gravity.START));
        card.addView(Ui.description(this, "配对端口 " + discovery.port + " · "
                + (discovery.expiresAtMillis > 0
                ? "窗口剩余约 " + Math.max(0, (discovery.expiresAtMillis
                - System.currentTimeMillis()) / 1000) + " 秒" : "窗口已广播")),
                Ui.top(this, 3));
        TextView choose = Ui.secondaryButton(this, "选择此设备");
        choose.setOnClickListener(ignored -> {
            selected = discovery;
            hostInput.setText(discovery.host);
            portInput.setText(String.valueOf(discovery.port));
            codeInput.requestFocus();
            setStatus("已选择 " + discovery.host + "，请输入安卓端显示的六位码", Ui.ACCENT);
        });
        card.addView(choose, Ui.top(this, 9));
        discoveredContainer.addView(card, Ui.top(this, 8));
    }

    private void captureForm() {
        if (hostInput != null) hostValue = hostInput.getText().toString();
        if (portInput != null) portValue = portInput.getText().toString();
        if (codeInput != null) codeValue = codeInput.getText().toString();
        if (localOnly != null) localOnlyValue = localOnly.isChecked();
        if (status != null) {
            statusValue = status.getText().toString();
            statusColor = status.getCurrentTextColor();
        }
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        int scrollY = scroll == null ? 0 : scroll.getScrollY();
        captureForm();
        setContentView(buildPage());
        if (scroll != null && scrollY > 0) {
            scroll.post(() -> scroll.scrollTo(0, scrollY));
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override protected void onResume() {
        super.onResume();
        if (browser == null) {
            browser = new PairingBrowser(this, new PairingBrowser.Listener() {
                @Override public void onService(PairingClient.Discovery discovery) {
                    showDiscovered(discovery);
                }

                @Override public void onState(String state) {
                    if (!pairing) setStatus(state, Ui.MUTED);
                }

                @Override public void onError(String message) {
                    if (!pairing) setStatus(message, Ui.WARNING);
                }
            });
        }
        browser.start();
    }

    @Override protected void onPause() {
        if (browser != null) browser.close();
        browser = null;
        super.onPause();
    }
}
