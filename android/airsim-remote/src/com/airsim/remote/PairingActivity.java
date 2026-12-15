package com.airsim.remote;

import android.app.Activity;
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
    private PairingClient.Discovery selected;
    private volatile boolean pairing;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(buildPage());
    }

    private View buildPage() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        Ui.applySystemBars(this, root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 10));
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
        LinearLayout intro = Ui.card(this);
        intro.addView(Ui.overline(this, "一次性加密配对"));
        intro.addView(Ui.label(this, "在安卓手机打开配对窗口", 18, Ui.TEXT, Gravity.START),
                Ui.top(this, 5));
        intro.addView(Ui.description(this, "安卓 AirSIM「配对 iPhone」会显示六位码和地址。"
                + "本机只保存派生出的 VoWLAN 密钥，不会读取安卓短信或联系人。"), Ui.top(this, 6));
        content.addView(intro);

        content.addView(Ui.sectionTitle(this, "自动发现"), Ui.top(this, 20));
        status = Ui.description(this, "正在扫描同一 Wi-Fi 下的配对窗口…");
        content.addView(status, Ui.top(this, 6));
        discoveredContainer = new LinearLayout(this);
        discoveredContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(discoveredContainer, Ui.top(this, 6));

        content.addView(Ui.sectionTitle(this, "手动地址"), Ui.top(this, 20));
        LinearLayout manual = Ui.card(this);
        hostInput = Ui.input(this, "安卓局域网 IPv4 / Tailscale 地址",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        manual.addView(hostInput);
        portInput = Ui.input(this, "配对端口（安卓配对页显示）", InputType.TYPE_CLASS_NUMBER);
        manual.addView(portInput, Ui.top(this, 8));
        codeInput = Ui.input(this, "六位配对码", InputType.TYPE_CLASS_NUMBER);
        codeInput.setSingleLine(true);
        manual.addView(codeInput, Ui.top(this, 8));
        localOnly = new CheckBox(this);
        localOnly.setText("仅本地配对（不写入云端 Relay）");
        localOnly.setTextColor(Ui.TEXT);
        localOnly.setButtonTintList(android.content.res.ColorStateList.valueOf(Ui.ACCENT));
        // Cloud pairing is the default when a Relay is configured, matching the
        // iPhone; without a Relay the only usable path is local.
        localOnly.setChecked(!new CloudRelayStore(this).configured());
        manual.addView(localOnly, Ui.top(this, 8));
        manual.addView(Ui.description(this, "云端配对会把本机的 Relay 身份交给主机，"
                + "替换主机原有的 iPhone 云端注册；之后 iPhone 需重新配对才能恢复。"),
                Ui.top(this, 4));
        pairButton = Ui.primaryButton(this, "加密配对", Ui.ACCENT);
        pairButton.setTextColor(Ui.BG);
        pairButton.setOnClickListener(ignored -> pair());
        manual.addView(pairButton, Ui.top(this, 12));
        content.addView(manual, Ui.top(this, 8));

        content.addView(Ui.description(this, "配对窗口仅两分钟有效。首次使用请让两台设备在同一 Wi-Fi；"
                + "Tailscale 地址可直接填写 100.x.y.z，但安卓端必须已允许自定义私网。"),
                Ui.top(this, 12));
        root.addView(Ui.scroll(this, content), new LinearLayout.LayoutParams(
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
        JSONObject cloudRegistration;
        try {
            cloudRegistration = localOnly.isChecked()
                    ? null : new CloudRelayStore(this).registration();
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
        pairButton.setEnabled(!busy);
        pairButton.setText(busy ? "正在配对…" : "加密配对");
        status.setText(text);
        status.setTextColor(busy ? Ui.WARNING : Ui.MUTED);
    }

    private void showDiscovered(PairingClient.Discovery discovery) {
        String key = discovery.host + ":" + discovery.port;
        if (discovered.containsKey(key)) return;
        discovered.put(key, discovery);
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
            status.setText("已选择 " + discovery.host + "，请输入安卓端显示的六位码");
            status.setTextColor(Ui.ACCENT);
        });
        card.addView(choose, Ui.top(this, 9));
        discoveredContainer.addView(card, Ui.top(this, 8));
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
                    if (!pairing) {
                        status.setText(state);
                        status.setTextColor(Ui.MUTED);
                    }
                }

                @Override public void onError(String message) {
                    if (!pairing) {
                        status.setText(message);
                        status.setTextColor(Ui.WARNING);
                    }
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
