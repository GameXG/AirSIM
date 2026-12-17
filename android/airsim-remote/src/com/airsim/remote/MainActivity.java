package com.airsim.remote;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/** iOS-style remote client: calls, messages, paired hosts and settings. */
public final class MainActivity extends Activity {
    private enum Page { CALLS, MESSAGES, DEVICES, SETTINGS }

    private static final int REQUEST_PERMISSIONS = 200;
    private static final int REQUEST_AUDIO = 201;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refreshTask = new Runnable() {
        @Override public void run() {
            refreshHeader();
            refreshPage();
            handler.postDelayed(this, 1_500);
        }
    };

    private HostStore hosts;
    private MessageStore messages;
    private CallHistoryStore callHistory;
    private FrameLayout content;
    private LinearLayout bottomBar;
    private TextView subtitle;
    private View statusDot;
    private Page page = Page.CALLS;
    private final java.util.Map<Page, TextView> navItems = new java.util.LinkedHashMap<>();

    private TextView callsStatus;
    private TextView callsDetail;
    private LinearLayout activeCard;
    private TextView activeTitle;
    private TextView activeDetail;
    private TextView activeAction;
    private LinearLayout recentContainer;
    private EditText dialNumber;
    private TextView dialButton;
    private LinearLayout threadsContainer;
    private LinearLayout devicesContainer;
    private LinearLayout settingsPermissions;
    private LinearLayout simSelector;
    private LinearLayout deviceDetailPane;
    private String selectedDeviceId = "";
    private LinearLayout messagesDetailPane;
    private TextView messagesDetailTitle;
    private TextView messagesDetailNewButton;
    private SmsConversationPanel messagesPanel;
    private String messagesSelectedPeer = "";
    private String messagesRecipientDraft = "";
    private String messagesBodyDraft = "";
    private int messagesRecipientSelection;
    private int messagesBodySelection;
    private boolean messagesRecipientFocused;
    private boolean messagesBodyFocused;
    private String lastSimSignature = "";
    private EditText relayUrlInput;
    private TextView relayStatus;
    private TextView relaySelfTest;
    private volatile String authorRelayDefaultUrl = CloudIdentity.AUTHOR_RELAY_URL;
    private volatile String authorRelayProbeReport = "";
    private volatile boolean authorRelayProbeStarted;
    private String lastMessagesSignature;
    private int lastRecentSignature = Integer.MIN_VALUE;
    private String openedIncomingCall = "";
    private boolean updateDialogShowing;
    private String lastPromptedUpdateTag = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        hosts = new HostStore(this);
        messages = new MessageStore(this);
        callHistory = new CallHistoryStore(this);
        configureWindow();
        setContentView(buildShell());
        showPage(Page.CALLS);
        requestInitialPermissions();
        if (hosts.active() != null) RemoteConnectionService.start(this);
        if (getIntent() != null && "messages".equals(getIntent().getStringExtra("page"))) {
            showPage(Page.MESSAGES);
        }
        handler.postDelayed(this::maybeCheckUpdates, 1_500);
    }

    private void configureWindow() {
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private View buildShell() {
        boolean rail = Ui.useSideRail(this);
        navItems.clear();
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(rail ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);
        Ui.applySystemBars(this, root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(Ui.dp(this, rail ? 28 : 20), Ui.dp(this, 16),
                Ui.dp(this, rail ? 28 : 20), Ui.dp(this, 10));
        header.addView(Ui.overline(this, "AIRSIM REMOTE"));
        TextView title = Ui.label(this, "AirSIM", 30, Ui.TEXT, Gravity.START);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, Ui.top(this, 2));
        LinearLayout statusRow = Ui.row(this);
        statusDot = Ui.dot(this, Ui.MUTED);
        statusRow.addView(statusDot);
        subtitle = Ui.label(this, "尚未配对", 13, Ui.MUTED, Gravity.START);
        statusRow.addView(subtitle);
        header.addView(statusRow, Ui.top(this, 5));

        content = new FrameLayout(this);
        bottomBar = new LinearLayout(this);
        bottomBar.setBackgroundColor(Color.rgb(10, 19, 31));
        if (rail) {
            bottomBar.setOrientation(LinearLayout.VERTICAL);
            bottomBar.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            bottomBar.setPadding(Ui.dp(this, 6), Ui.dp(this, 16),
                    Ui.dp(this, 6), Ui.dp(this, 10));
        } else {
            bottomBar.setOrientation(LinearLayout.HORIZONTAL);
            bottomBar.setGravity(Gravity.CENTER);
            bottomBar.setPadding(Ui.dp(this, 8), Ui.dp(this, 6),
                    Ui.dp(this, 8), Ui.dp(this, 8));
        }
        addNav(Page.CALLS, "通话", android.R.drawable.ic_menu_call);
        addNav(Page.MESSAGES, "短信", android.R.drawable.sym_action_chat);
        addNav(Page.DEVICES, "设备", android.R.drawable.stat_sys_data_bluetooth);
        addNav(Page.SETTINGS, "设置", android.R.drawable.ic_menu_preferences);

        if (rail) {
            root.addView(bottomBar, new LinearLayout.LayoutParams(
                    Ui.dp(this, AdaptiveLayout.NAV_RAIL_WIDTH_DP),
                    ViewGroup.LayoutParams.MATCH_PARENT));
            LinearLayout main = new LinearLayout(this);
            main.setOrientation(LinearLayout.VERTICAL);
            main.addView(header);
            main.addView(content, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            root.addView(main, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        } else {
            root.addView(header);
            root.addView(content, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            root.addView(bottomBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 72)));
        }
        return root;
    }

    private void addNav(Page target, String label, int icon) {
        TextView item = Ui.label(this, label, 11, Ui.MUTED, Gravity.CENTER);
        item.setCompoundDrawablesWithIntrinsicBounds(0, icon, 0, 0);
        item.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.MUTED));
        item.setCompoundDrawablePadding(Ui.dp(this, 4));
        if (Ui.useSideRail(this)) {
            item.setPadding(Ui.dp(this, 4), Ui.dp(this, 12), Ui.dp(this, 4), Ui.dp(this, 8));
        } else {
            item.setPadding(Ui.dp(this, 6), Ui.dp(this, 5), Ui.dp(this, 6), Ui.dp(this, 3));
        }
        item.setOnClickListener(ignored -> showPage(target));
        navItems.put(target, item);
        if (Ui.useSideRail(this)) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 76));
            if (target == Page.CALLS) params.topMargin = Ui.dp(this, 6);
            bottomBar.addView(item, params);
        } else {
            bottomBar.addView(item, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
    }

    private void showPage(Page target) {
        page = target;
        for (java.util.Map.Entry<Page, TextView> item : navItems.entrySet()) {
            boolean selected = item.getKey() == target;
            item.getValue().setTextColor(selected ? Ui.ACCENT : Ui.MUTED);
            item.getValue().setCompoundDrawableTintList(
                    ColorStateList.valueOf(selected ? Ui.ACCENT : Ui.MUTED));
        }
        captureMessagesState();
        content.removeAllViews();
        callsStatus = null;
        callsDetail = null;
        activeCard = null;
        activeTitle = null;
        activeDetail = null;
        activeAction = null;
        recentContainer = null;
        dialNumber = null;
        dialButton = null;
        threadsContainer = null;
        messagesDetailPane = null;
        messagesDetailTitle = null;
        messagesDetailNewButton = null;
        messagesPanel = null;
        devicesContainer = null;
        deviceDetailPane = null;
        settingsPermissions = null;
        simSelector = null;
        lastSimSignature = "";
        relayUrlInput = null;
        relayStatus = null;
        relaySelfTest = null;
        View view = switch (target) {
            case CALLS -> callsPage();
            case MESSAGES -> messagesPage();
            case DEVICES -> devicesPage();
            case SETTINGS -> settingsPage();
        };
        content.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (target == Page.CALLS) {
            lastRecentSignature = Integer.MIN_VALUE;
        } else if (target == Page.MESSAGES) {
            lastMessagesSignature = null;
            refreshMessages();
        } else if (target == Page.DEVICES) {
            refreshDevices();
        } else if (target == Page.SETTINGS) {
            refreshSettings();
        }
        refreshHeader();
        refreshPage();
    }

    private View callsPage() {
        LinearLayout connection = Ui.card(this);
        connection.addView(Ui.overline(this, "连接"));
        callsStatus = Ui.label(this, "检查中", 18, Ui.TEXT, Gravity.START);
        callsStatus.setTypeface(Typeface.DEFAULT_BOLD);
        connection.addView(callsStatus, Ui.top(this, 5));
        callsDetail = Ui.label(this, "", 12, Ui.MUTED, Gravity.START);
        connection.addView(callsDetail, Ui.top(this, 4));
        LinearLayout actions = Ui.row(this);
        TextView pair = Ui.secondaryButton(this, "配对设备");
        pair.setOnClickListener(ignored -> startActivity(new Intent(this, PairingActivity.class)));
        actions.addView(pair, Ui.weightEnd(this));
        TextView reconnect = Ui.secondaryButton(this, "重新连接");
        reconnect.setOnClickListener(ignored -> restartConnection());
        actions.addView(reconnect, Ui.weightStart(this));
        connection.addView(actions, Ui.top(this, 10));

        activeCard = Ui.card(this);
        activeCard.setBackground(Ui.rounded(Ui.SURFACE_HIGH, 20, Ui.BORDER, 1, this));
        activeCard.setVisibility(View.GONE);
        activeTitle = Ui.label(this, "", 22, Ui.TEXT, Gravity.START);
        activeTitle.setTypeface(Typeface.DEFAULT_BOLD);
        activeCard.addView(activeTitle);
        activeDetail = Ui.label(this, "", 13, Ui.MUTED, Gravity.START);
        activeCard.addView(activeDetail, Ui.top(this, 5));
        activeAction = Ui.primaryButton(this, "返回通话", Ui.ACCENT);
        activeAction.setTextColor(Ui.BG);
        activeAction.setOnClickListener(ignored -> openActiveCall());
        activeCard.addView(activeAction, Ui.top(this, 10));

        LinearLayout dial = Ui.card(this);
        dial.addView(Ui.overline(this, "拨号"));
        dialNumber = Ui.input(this, "输入电话号码", android.text.InputType.TYPE_CLASS_PHONE);
        dial.addView(dialNumber, Ui.top(this, 8));
        dial.addView(Ui.overline(this, "通话卡"), Ui.top(this, 10));
        HorizontalScrollView simScroll = new HorizontalScrollView(this);
        simScroll.setHorizontalScrollBarEnabled(false);
        simSelector = new LinearLayout(this);
        simSelector.setOrientation(LinearLayout.HORIZONTAL);
        simScroll.addView(simSelector);
        dial.addView(simScroll, Ui.top(this, 4));
        dialButton = Ui.primaryButton(this, "通过安卓手机拨号", Ui.BLUE);
        dialButton.setOnClickListener(ignored -> startDial());
        dial.addView(dialButton, Ui.top(this, 12));
        dial.addView(Ui.description(this, "通话由已配对安卓手机的运营商 SIM 完成；"
                + "音频走同一 Wi-Fi 的 VoWLAN。"), Ui.top(this, 8));

        boolean split = Ui.isExpanded(this);
        LinearLayout recentBlock = new LinearLayout(this);
        recentBlock.setOrientation(LinearLayout.VERTICAL);
        recentBlock.addView(Ui.title(this, "最近通话"));
        recentBlock.addView(Ui.description(this, split
                ? "点选最近通话可填入右侧拨号。"
                : "点选最近通话可填入上方拨号。"), Ui.top(this, 4));
        recentContainer = new LinearLayout(this);
        recentContainer.setOrientation(LinearLayout.VERTICAL);
        recentBlock.addView(recentContainer, Ui.top(this, 10));

        if (split) {
            LinearLayout leftRoot = new LinearLayout(this);
            leftRoot.setOrientation(LinearLayout.VERTICAL);
            leftRoot.setPadding(0, 0, 0, Ui.dp(this, 20));
            leftRoot.addView(recentBlock);
            LinearLayout rightRoot = new LinearLayout(this);
            rightRoot.setOrientation(LinearLayout.VERTICAL);
            rightRoot.setPadding(0, 0, 0, Ui.dp(this, 20));
            rightRoot.addView(Ui.title(this, "通话"));
            rightRoot.addView(connection, Ui.top(this, 12));
            rightRoot.addView(activeCard, Ui.top(this, 10));
            rightRoot.addView(dial, Ui.top(this, 10));
            return splitPage(Ui.scroll(this, leftRoot), Ui.scroll(this, rightRoot), 0.42f, 0.58f);
        }
        LinearLayout root = Ui.mainPageRoot(this);
        root.addView(Ui.title(this, "通话"));
        root.addView(connection, Ui.top(this, 14));
        root.addView(activeCard, Ui.top(this, 10));
        root.addView(dial, Ui.top(this, 10));
        root.addView(recentBlock, Ui.top(this, 22));
        return Ui.scroll(this, root);
    }

    /**
     * Two-pane wrapper: panes are independently scrollable and split by a
     * subtle divider, while outer padding keeps them inside the readable area.
     */
    private View splitPage(View left, View right, float leftWeight, float rightWeight) {
        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        int side = Math.max(14, AdaptiveLayout.mainSidePaddingDp(Ui.windowWidthDp(this)));
        split.setPadding(Ui.dp(this, side), Ui.dp(this, 4), Ui.dp(this, side), 0);
        split.addView(left, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, leftWeight));
        View divider = new View(this);
        divider.setBackgroundColor(Ui.BORDER);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                Ui.dp(this, 1), ViewGroup.LayoutParams.MATCH_PARENT);
        dividerParams.topMargin = Ui.dp(this, 8);
        dividerParams.bottomMargin = Ui.dp(this, 12);
        dividerParams.leftMargin = Ui.dp(this, 10);
        dividerParams.rightMargin = Ui.dp(this, 10);
        split.addView(divider, dividerParams);
        split.addView(right, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.MATCH_PARENT, rightWeight));
        return split;
    }

    private View messagesPage() {
        boolean split = Ui.isExpanded(this);
        if (split) {
            LinearLayout leftRoot = new LinearLayout(this);
            leftRoot.setOrientation(LinearLayout.VERTICAL);
            LinearLayout heading = Ui.row(this);
            heading.addView(Ui.title(this, "短信"), Ui.weight());
            TextView refresh = Ui.secondaryButton(this, "刷新");
            refresh.setOnClickListener(ignored -> {
                RemoteConnectionService.start(this);
                toast("正在从安卓手机同步");
            });
            heading.addView(refresh);
            leftRoot.addView(heading);
            leftRoot.addView(Ui.description(this, "选择左侧会话，或在右侧向新号码发送。"),
                    Ui.top(this, 6));
            threadsContainer = new LinearLayout(this);
            threadsContainer.setOrientation(LinearLayout.VERTICAL);
            ScrollView listScroll = new ScrollView(this);
            listScroll.setFillViewport(true);
            listScroll.setClipToPadding(false);
            threadsContainer.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 20));
            listScroll.addView(threadsContainer, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            leftRoot.addView(listScroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            messagesDetailPane = new LinearLayout(this);
            messagesDetailPane.setOrientation(LinearLayout.VERTICAL);
            showMessagesDetail();
            return splitPage(leftRoot, messagesDetailPane, 0.42f, 0.58f);
        }
        LinearLayout root = Ui.mainPageRoot(this);
        LinearLayout heading = Ui.row(this);
        heading.addView(Ui.title(this, "短信"), Ui.weight());
        TextView compose = Ui.primaryButton(this, "新短信", Ui.ACCENT);
        compose.setTextColor(Ui.BG);
        compose.setOnClickListener(ignored -> startActivity(
                new Intent(this, ConversationActivity.class)
                        .putExtra(ConversationActivity.EXTRA_NEW, true)));
        LinearLayout.LayoutParams composeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        composeParams.rightMargin = Ui.dp(this, 8);
        heading.addView(compose, composeParams);
        TextView refresh = Ui.secondaryButton(this, "刷新");
        refresh.setOnClickListener(ignored -> {
            RemoteConnectionService.start(this);
            toast("正在从安卓手机同步");
        });
        heading.addView(refresh);
        root.addView(heading, Ui.top(this, 0));
        root.addView(Ui.description(this, "短信发送和接收均通过已配对的安卓手机；"
                + "点「新短信」可向任意号码发送。"), Ui.top(this, 6));
        threadsContainer = new LinearLayout(this);
        threadsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(threadsContainer, Ui.top(this, 14));
        return Ui.scroll(this, root);
    }

    private void showMessagesDetail() {
        if (messagesDetailPane == null) return;
        messagesDetailPane.removeAllViews();
        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 12), Ui.dp(this, 0), Ui.dp(this, 12), Ui.dp(this, 6));
        messagesDetailTitle = Ui.label(this, "", 20, Ui.TEXT, Gravity.START);
        messagesDetailTitle.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(messagesDetailTitle, Ui.weight());
        messagesDetailNewButton = Ui.secondaryButton(this, "新短信");
        messagesDetailNewButton.setOnClickListener(ignored -> openMessagesCompose());
        header.addView(messagesDetailNewButton);
        messagesDetailPane.addView(header);
        messagesPanel = new SmsConversationPanel(this, messagesSelectedPeer,
                messagesRecipientDraft, messagesBodyDraft, 12, peer -> {
            messagesSelectedPeer = peer == null ? "" : peer;
            messagesRecipientDraft = "";
            messagesBodyDraft = "";
            updateMessagesDetailHeader();
            refreshMessages();
        });
        messagesPanel.restoreDraftState(messagesBodySelection, messagesBodyFocused,
                messagesRecipientSelection, messagesRecipientFocused);
        messagesDetailPane.addView(messagesPanel.view(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        updateMessagesDetailHeader();
        messagesPanel.render(true);
    }

    private void updateMessagesDetailHeader() {
        if (messagesDetailTitle == null) return;
        boolean newMode = messagesSelectedPeer == null || messagesSelectedPeer.isEmpty();
        messagesDetailTitle.setText(newMode ? "新短信" : messagesSelectedPeer);
        if (messagesDetailNewButton != null) {
            messagesDetailNewButton.setVisibility(newMode ? View.GONE : View.VISIBLE);
        }
    }

    private void openMessagesCompose() {
        messagesSelectedPeer = "";
        messagesRecipientDraft = "";
        messagesBodyDraft = "";
        messagesRecipientSelection = 0;
        messagesBodySelection = 0;
        messagesRecipientFocused = false;
        messagesBodyFocused = false;
        showMessagesDetail();
        refreshMessages();
    }

    private void openMessagesThread(String peer) {
        if (peer == null || peer.isEmpty()) {
            openMessagesCompose();
            return;
        }
        messages.markRead(peer);
        CallNotifier.clearMessage(this, peer);
        messagesSelectedPeer = peer;
        messagesRecipientDraft = "";
        messagesBodyDraft = "";
        messagesRecipientSelection = 0;
        messagesBodySelection = 0;
        messagesRecipientFocused = false;
        messagesBodyFocused = false;
        showMessagesDetail();
        refreshMessages();
    }

    private void captureMessagesState() {
        if (messagesPanel == null) return;
        messagesPanel.capture();
        messagesSelectedPeer = messagesPanel.peer();
        messagesRecipientDraft = messagesPanel.recipientDraft();
        messagesBodyDraft = messagesPanel.bodyDraft();
        messagesRecipientSelection = messagesPanel.recipientSelection();
        messagesBodySelection = messagesPanel.bodySelection();
        messagesRecipientFocused = messagesPanel.recipientFocused();
        messagesBodyFocused = messagesPanel.bodyFocused();
    }

    private View devicesPage() {
        if (Ui.isExpanded(this)) {
            LinearLayout leftRoot = new LinearLayout(this);
            leftRoot.setOrientation(LinearLayout.VERTICAL);
            leftRoot.addView(Ui.title(this, "设备"));
            leftRoot.addView(Ui.description(this, "选择左侧安卓主机，在右侧查看详情或切换当前设备。"),
                    Ui.top(this, 6));
            devicesContainer = new LinearLayout(this);
            devicesContainer.setOrientation(LinearLayout.VERTICAL);
            devicesContainer.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 20));
            ScrollView scroll = new ScrollView(this);
            scroll.setFillViewport(true);
            scroll.setClipToPadding(false);
            scroll.addView(devicesContainer, new ScrollView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            leftRoot.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            deviceDetailPane = new LinearLayout(this);
            deviceDetailPane.setOrientation(LinearLayout.VERTICAL);
            return splitPage(leftRoot, deviceDetailPane, 0.42f, 0.58f);
        }
        LinearLayout root = Ui.mainPageRoot(this);
        root.addView(Ui.title(this, "设备"));
        root.addView(Ui.description(this, "一个 AirSIM 远程客户端可保存多台安卓主机；"
                + "拨号和短信使用当前选中的设备。"), Ui.top(this, 6));
        TextView pair = Ui.primaryButton(this, "配对新安卓主机", Ui.ACCENT);
        pair.setTextColor(Ui.BG);
        pair.setOnClickListener(ignored -> startActivity(new Intent(this, PairingActivity.class)));
        root.addView(pair, Ui.top(this, 14));
        devicesContainer = new LinearLayout(this);
        devicesContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(devicesContainer, Ui.top(this, 14));
        return Ui.scroll(this, root);
    }

    private View settingsPage() {
        LinearLayout tools = buildSettingsTools();
        settingsPermissions = new LinearLayout(this);
        settingsPermissions.setOrientation(LinearLayout.VERTICAL);
        if (Ui.isExpanded(this)) {
            LinearLayout leftRoot = new LinearLayout(this);
            leftRoot.setOrientation(LinearLayout.VERTICAL);
            leftRoot.addView(Ui.title(this, "设置"));
            leftRoot.addView(Ui.overline(this, "连接与权限"), Ui.top(this, 12));
            leftRoot.addView(settingsPermissions, Ui.top(this, 8));
            LinearLayout rightRoot = new LinearLayout(this);
            rightRoot.setOrientation(LinearLayout.VERTICAL);
            rightRoot.addView(Ui.title(this, "工具与设备"));
            rightRoot.addView(Ui.overline(this, "录音、更新与关于"), Ui.top(this, 12));
            rightRoot.addView(tools, Ui.top(this, 8));
            return splitPage(Ui.scroll(this, leftRoot), Ui.scroll(this, rightRoot), 0.56f, 0.44f);
        }
        LinearLayout root = Ui.mainPageRoot(this);
        root.addView(Ui.title(this, "设置"));
        root.addView(Ui.overline(this, "连接与权限"), Ui.top(this, 14));
        root.addView(settingsPermissions, Ui.top(this, 8));
        root.addView(tools, Ui.top(this, 18));
        return Ui.scroll(this, root);
    }

    private LinearLayout buildSettingsTools() {
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.VERTICAL);

        LinearLayout recording = Ui.card(this);
        recording.addView(Ui.overline(this, "通话录音"));
        CheckBox recordingToggle = new CheckBox(this);
        recordingToggle.setText("启用通话录音（默认关闭）");
        recordingToggle.setTextColor(Ui.TEXT);
        recordingToggle.setButtonTintList(ColorStateList.valueOf(Ui.ACCENT));
        recordingToggle.setChecked(CallRecordingPreference.enabled(this));
        recordingToggle.setOnCheckedChangeListener((ignored, checked) ->
                CallRecordingPreference.set(this, checked));
        recording.addView(recordingToggle, Ui.top(this, 5));
        recording.addView(Ui.description(this, "只录制 AirSIM 远程通话中已经传输的上下行 PCM，"
                + "保存在本机私有目录，不上传。部分地区要求通话双方同意；请自行确认合法性。"
                + "设置只影响新通话，通话页可停止当前录音。"), Ui.top(this, 4));
        TextView recordings = Ui.secondaryButton(this, "录音记录");
        recordings.setOnClickListener(ignored ->
                startActivity(new Intent(this, RecordingsActivity.class)));
        recording.addView(recordings, Ui.top(this, 9));
        tools.addView(recording);

        LinearLayout update = Ui.card(this);
        update.addView(Ui.overline(this, "应用更新"));
        update.addView(Ui.label(this, "当前版本 " + versionName()
                + " (" + UpdateManager.installedVersionCode(this) + ")", 17, Ui.TEXT, Gravity.START),
                Ui.top(this, 5));
        update.addView(Ui.description(this, "从 GitHub Releases 检查 AirSIM 远程客户端的新测试版；"
                + "下载完成后由系统安装器覆盖安装，同签名才会保留配对数据。"), Ui.top(this, 5));
        TextView checkUpdate = Ui.secondaryButton(this, "检查更新");
        checkUpdate.setOnClickListener(ignored -> checkForUpdates(true));
        update.addView(checkUpdate, Ui.top(this, 9));
        tools.addView(update, Ui.top(this, 12));

        LinearLayout about = Ui.card(this);
        about.addView(Ui.overline(this, "关于"));
        about.addView(Ui.label(this, "AirSIM 远程客户端", 17, Ui.TEXT, Gravity.START),
                Ui.top(this, 5));
        about.addView(Ui.description(this, "版本 " + versionName()
                + " · 通过 VoWLAN 控制已配对的安卓手机\n"
                + "不承载 SIM、不读取本机短信、不替代紧急呼叫。"), Ui.top(this, 5));
        tools.addView(about, Ui.top(this, 12));

        TextView disconnect = Ui.dangerButton(this, "删除当前配对");
        disconnect.setOnClickListener(ignored -> confirmForget());
        tools.addView(disconnect, Ui.top(this, 14));
        return tools;
    }

    private void refreshHeader() {
        if (subtitle == null) return;
        RemoteHost host = hosts.active();
        RemoteState.ActiveCall active = RemoteState.active;
        if (host == null) {
            statusDot.setBackground(Ui.rounded(Ui.MUTED, 7, 0, 0, this));
            subtitle.setText("尚未配对安卓主机");
            return;
        }
        int color = switch (RemoteState.connection) {
            case ONLINE -> Ui.ACCENT;
            case CONNECTING -> Ui.WARNING;
            default -> Ui.DANGER;
        };
        statusDot.setBackground(Ui.rounded(color, 7, 0, 0, this));
        String text;
        if (active != null && active.ringing()) text = "来电 · " + active.title();
        else if (active != null) text = "通话中 · " + active.title();
        else if (RemoteState.connection == RemoteState.Connection.ONLINE) {
            text = host.displayName() + ("relay".equals(RemoteState.transport)
                    ? " · Relay 在线" : " · 在线");
        } else if (RemoteState.connection == RemoteState.Connection.CONNECTING) {
            text = "正在连接 " + host.displayName();
        } else {
            text = host.displayName() + " · 离线";
        }
        subtitle.setText(text);
        if (active != null && active.ringing() && !active.id.equals(openedIncomingCall)) {
            openedIncomingCall = active.id;
            startActivity(new Intent(this, CallActivity.class)
                    .putExtra(CallActivity.EXTRA_HOST_ID, host.agentId)
                    .putExtra(CallActivity.EXTRA_CALL_ID, active.id));
        } else if (active == null || !active.ringing()) {
            openedIncomingCall = "";
        }
    }

    private void refreshPage() {
        switch (page) {
            case CALLS -> refreshCalls();
            case MESSAGES -> {
                if (threadsContainer == null) return;
                if (messagesPanel != null) messagesPanel.refresh();
                String signature = messageSignature();
                if (!signature.equals(lastMessagesSignature)) refreshMessages();
            }
            case DEVICES, SETTINGS -> {
                // These pages only change after a user action or a permission
                // return; rebuilding them on every timer would disrupt taps.
            }
        }
    }

    private void refreshCalls() {
        if (callsStatus == null) return;
        refreshSimSelector();
        RemoteHost host = hosts.active();
        if (host == null) {
            callsStatus.setText("尚未配对");
            callsStatus.setTextColor(Ui.WARNING);
            callsDetail.setText("先配对一个安卓主机，才能远程拨号、接听和收发短信。");
        } else {
            boolean online = RemoteState.connection == RemoteState.Connection.ONLINE;
            callsStatus.setText(online
                    ? ("relay".equals(RemoteState.transport) ? "Relay 已连接" : "已连接")
                    : "离线");
            callsStatus.setTextColor(online ? Ui.ACCENT : Ui.DANGER);
            callsDetail.setText(host.displayName() + "  "
                    + ("relay".equals(RemoteState.transport)
                    ? (host.relayUrl == null ? "Relay" : host.relayUrl)
                    : host.addressLine())
                    + (RemoteState.lastError.isEmpty() ? "" : "\n" + RemoteState.lastError));
        }
        RemoteState.ActiveCall active = RemoteState.active;
        if (active == null) {
            activeCard.setVisibility(View.GONE);
        } else {
            activeCard.setVisibility(View.VISIBLE);
            activeTitle.setText(active.ringing() ? "来电 · " + active.title()
                    : active.title());
            activeDetail.setText(activeStateText(active));
            activeAction.setText(active.ringing() ? "查看来电" : "返回通话");
        }
        if (recentContainer != null) {
            List<JSONObject> records = callHistory.recent();
            int signature = records.toString().hashCode();
            if (signature != lastRecentSignature) {
                lastRecentSignature = signature;
                recentContainer.removeAllViews();
                if (records.isEmpty()) {
                    recentContainer.addView(Ui.description(this, "暂无通话记录"));
                } else {
                    for (JSONObject record : records) recentContainer.addView(callRow(record),
                            Ui.top(this, 6));
                }
            }
        }
    }

    private void refreshSimSelector() {
        if (simSelector == null) return;
        RemoteHost host = hosts.active();
        JSONArray slots = RemoteState.simSlots == null ? new JSONArray() : RemoteState.simSlots;
        String selected = host == null || host.simAccount == null ? "" : host.simAccount;
        String signature = (host == null ? "" : host.agentId) + "|" + slots + "|" + selected;
        if (signature.equals(lastSimSignature)) return;
        lastSimSignature = signature;
        simSelector.removeAllViews();
        simSelector.addView(simButton("默认卡", "", selected.isEmpty()));
        boolean matched = selected.isEmpty();
        for (int index = 0; index < slots.length(); index++) {
            JSONObject slot = slots.optJSONObject(index);
            if (slot == null) continue;
            String id = slot.optString("id", "");
            if (id.isEmpty()) continue;
            String label = slot.optString("label", "").trim();
            if (label.isEmpty()) {
                int slotIndex = slot.optInt("slot_index", -1);
                label = slotIndex >= 0 ? "SIM " + (slotIndex + 1) : "SIM";
            }
            if (id.equals(selected)) matched = true;
            simSelector.addView(simButton(label, id, id.equals(selected)));
        }
        if (!matched && !selected.isEmpty()) {
            simSelector.addView(Ui.label(this, "原卡不可用", 12, Ui.WARNING, Gravity.START));
        }
    }

    private TextView simButton(String label, String id, boolean selected) {
        TextView button = Ui.secondaryButton(this, label);
        button.setTextColor(selected ? Ui.ACCENT : Ui.TEXT);
        button.setOnClickListener(ignored -> setSimAccount(id));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.rightMargin = Ui.dp(this, 8);
        params.bottomMargin = Ui.dp(this, 4);
        button.setLayoutParams(params);
        return button;
    }

    private void setSimAccount(String id) {
        RemoteHost host = hosts.active();
        if (host == null) return;
        host.simAccount = id == null ? "" : id;
        hosts.save(host);
        lastSimSignature = "";
        refreshCalls();
        toast(host.simAccount.isEmpty() ? "使用主机默认通话卡" : "已选择通话卡");
    }

    private static String simLabel(int slotIndex) {
        return slotIndex >= 0 ? "SIM " + (slotIndex + 1) : "";
    }

    private String messageSignature() {
        StringBuilder signature = new StringBuilder();
        for (MessageStore.ThreadSummary thread : messages.threads()) {
            signature.append(thread.peer).append('\u0000')
                    .append(thread.timestamp).append('\u0000')
                    .append(thread.unread).append('\u0000')
                    .append(thread.lastText).append('\n');
        }
        return signature.toString();
    }

    private View callRow(JSONObject record) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        LinearLayout top = Ui.row(this);
        boolean incoming = "incoming".equals(record.optString("direction"));
        boolean missed = record.optBoolean("missed", false);
        TextView number = Ui.label(this, record.optString("number", "未知号码"), 16,
                missed ? Ui.DANGER : Ui.TEXT, Gravity.START);
        number.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(number, Ui.weight());
        TextView state = Ui.label(this, missed ? "未接" : incoming ? "呼入" : "呼出",
                12, missed ? Ui.DANGER : Ui.MUTED, Gravity.END);
        top.addView(state);
        card.addView(top);
        card.addView(Ui.description(this, formatTime(record.optString("ended_at",
                record.optString("updated_at", record.optString("started_at", ""))))),
                Ui.top(this, 3));
        card.setOnClickListener(ignored -> {
            if (dialNumber != null) dialNumber.setText(record.optString("number", ""));
        });
        return card;
    }

    private void refreshMessages() {
        if (threadsContainer == null) return;
        threadsContainer.removeAllViews();
        List<MessageStore.ThreadSummary> threads = messages.threads();
        lastMessagesSignature = messageSignature();
        if (threads.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.label(this, "暂无短信", 17, Ui.TEXT, Gravity.START));
            empty.addView(Ui.description(this, messagesDetailPane != null
                    ? "在右侧输入收件人号码即可发送新短信；收到的短信会显示在这里。"
                    : "点上方「新短信」可向任意号码发送短信；"
                    + "已配对安卓手机收到的新短信也会显示在这里。"), Ui.top(this, 5));
            threadsContainer.addView(empty);
            return;
        }
        for (MessageStore.ThreadSummary thread : threads) {
            boolean selected = messagesDetailPane != null
                    && thread.peer.equals(messagesSelectedPeer);
            LinearLayout card = Ui.card(this);
            card.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
            if (selected) {
                card.setBackground(Ui.rounded(Ui.SURFACE_HIGH, 20, Ui.ACCENT, 1, this));
            }
            LinearLayout top = Ui.row(this);
            TextView peer = Ui.label(this, thread.peer, 16, Ui.TEXT, Gravity.START);
            peer.setTypeface(Typeface.DEFAULT_BOLD);
            top.addView(peer, Ui.weight());
            if (thread.unread > 0) {
                TextView badge = Ui.label(this, String.valueOf(thread.unread), 11, Ui.BG,
                        Gravity.CENTER);
                badge.setTypeface(Typeface.DEFAULT_BOLD);
                badge.setPadding(Ui.dp(this, 7), Ui.dp(this, 2), Ui.dp(this, 7), Ui.dp(this, 2));
                badge.setBackground(Ui.rounded(Ui.ACCENT, 10, 0, 0, this));
                top.addView(badge);
            }
            card.addView(top);
            String prefix = thread.outgoing ? "你：" : "";
            card.addView(Ui.label(this, prefix + thread.lastText, 13, Ui.MUTED, Gravity.START),
                    Ui.top(this, 4));
            card.addView(Ui.description(this, formatTime(thread.timestamp)), Ui.top(this, 4));
            card.setOnClickListener(ignored -> {
                if (messagesDetailPane != null) {
                    openMessagesThread(thread.peer);
                    return;
                }
                messages.markRead(thread.peer);
                CallNotifier.clearMessage(this, thread.peer);
                Intent intent = new Intent(this, ConversationActivity.class)
                        .putExtra(ConversationActivity.EXTRA_PEER, thread.peer);
                startActivity(intent);
            });
            threadsContainer.addView(card, Ui.top(this, 8));
        }
    }

    private void refreshDevices() {
        if (devicesContainer == null) return;
        devicesContainer.removeAllViews();
        List<RemoteHost> values = hosts.hosts();
        boolean split = deviceDetailPane != null;
        if (values.isEmpty()) {
            if (split) selectedDeviceId = "";
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.label(this, "尚未配对", 17, Ui.TEXT, Gravity.START));
            empty.addView(Ui.description(this, "在安卓手机打开 AirSIM 配对窗口，"
                    + "然后扫描或输入地址。"), Ui.top(this, 5));
            devicesContainer.addView(empty);
            if (split) showDeviceDetail();
            return;
        }
        String activeId = hosts.activeId();
        if (split) {
            boolean found = false;
            for (RemoteHost item : values) {
                if (item.agentId.equals(selectedDeviceId)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                selectedDeviceId = activeId != null && !activeId.isEmpty()
                        ? activeId : values.get(0).agentId;
            }
        }
        for (RemoteHost host : values) {
            boolean active = host.agentId.equals(activeId);
            boolean selected = split && host.agentId.equals(selectedDeviceId);
            LinearLayout card = Ui.card(this);
            card.setPadding(Ui.dp(this, 14), Ui.dp(this, 13),
                    Ui.dp(this, 14), Ui.dp(this, 13));
            if (selected) {
                card.setBackground(Ui.rounded(Ui.SURFACE_HIGH, 20, Ui.ACCENT, 1, this));
            }
            LinearLayout top = Ui.row(this);
            TextView name = Ui.label(this, host.displayName(), 17, Ui.TEXT, Gravity.START);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            top.addView(name, Ui.weight());
            TextView badge = Ui.label(this, active ? "当前" : "待机", 11,
                    active ? Ui.ACCENT : Ui.MUTED, Gravity.END);
            top.addView(badge);
            card.addView(top);
            card.addView(Ui.label(this, host.modelLine().isEmpty()
                    ? host.addressLine() : host.modelLine() + "\n" + host.addressLine(),
                    12, Ui.MUTED, Gravity.START), Ui.top(this, 4));
            if (host.lastError != null && !host.lastError.isEmpty()) {
                card.addView(Ui.label(this, host.lastError, 12, Ui.WARNING, Gravity.START),
                        Ui.top(this, 4));
            }
            if (split) {
                card.setOnClickListener(ignored -> {
                    selectedDeviceId = host.agentId;
                    refreshDevices();
                });
                devicesContainer.addView(card, Ui.top(this, 10));
                continue;
            }
            LinearLayout actions = Ui.row(this);
            if (!active) {
                TextView use = Ui.secondaryButton(this, "设为当前");
                use.setOnClickListener(ignored -> {
                    hosts.setActive(host.agentId);
                    RemoteConnectionService.start(this);
                    refreshDevices();
                    refreshHeader();
                });
                actions.addView(use, Ui.weightEnd(this));
            }
            TextView remove = Ui.dangerButton(this, "删除");
            remove.setOnClickListener(ignored -> confirmForget(host));
            actions.addView(remove, Ui.weightStart(this));
            card.addView(actions, Ui.top(this, 10));
            devicesContainer.addView(card, Ui.top(this, 10));
        }
        if (split) showDeviceDetail();
    }

    private void showDeviceDetail() {
        if (deviceDetailPane == null) return;
        deviceDetailPane.removeAllViews();
        LinearLayout header = Ui.row(this);
        header.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 8));
        TextView title = Ui.label(this, "设备详情", 20, Ui.TEXT, Gravity.START);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, Ui.weight());
        TextView pair = Ui.secondaryButton(this, "配对新主机");
        pair.setOnClickListener(ignored -> startActivity(new Intent(this, PairingActivity.class)));
        header.addView(pair);
        deviceDetailPane.addView(header);

        RemoteHost selected = null;
        for (RemoteHost item : hosts.hosts()) {
            if (item.agentId.equals(selectedDeviceId)) {
                selected = item;
                break;
            }
        }
        if (selected == null) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.label(this, "尚未配对", 17, Ui.TEXT, Gravity.START));
            empty.addView(Ui.description(this, "点右上角「配对新主机」添加安卓 AirSIM 主机。"),
                    Ui.top(this, 5));
            deviceDetailPane.addView(empty);
            return;
        }
        final RemoteHost chosen = selected;
        boolean active = chosen.agentId.equals(hosts.activeId());
        LinearLayout card = Ui.card(this);
        card.addView(Ui.overline(this, active ? "当前设备" : "已配对设备"));
        TextView name = Ui.label(this, chosen.displayName(), 22, Ui.TEXT, Gravity.START);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(name, Ui.top(this, 5));
        if (!chosen.modelLine().isEmpty()) {
            card.addView(Ui.description(this, chosen.modelLine()), Ui.top(this, 4));
        }
        card.addView(Ui.description(this, chosen.addressLine()), Ui.top(this, 4));
        if (chosen.hasRelay()) {
            card.addView(Ui.description(this, "Relay · " + chosen.relayUrl),
                    Ui.top(this, 4));
        }
        if (chosen.lastError != null && !chosen.lastError.isEmpty()) {
            card.addView(Ui.label(this, chosen.lastError, 12, Ui.WARNING, Gravity.START),
                    Ui.top(this, 6));
        }
        card.addView(Ui.description(this, "拨号和短信使用当前选中的安卓主机；"
                + "切换后后台连接会重新启动。"), Ui.top(this, 8));
        LinearLayout actions = Ui.row(this);
        if (!active) {
            TextView use = Ui.secondaryButton(this, "设为当前");
            use.setOnClickListener(ignored -> {
                hosts.setActive(chosen.agentId);
                RemoteConnectionService.start(this);
                refreshDevices();
                refreshHeader();
            });
            actions.addView(use, Ui.weightEnd(this));
        }
        TextView remove = Ui.dangerButton(this, "删除");
        remove.setOnClickListener(ignored -> confirmForget(chosen));
        actions.addView(remove, Ui.weightStart(this));
        card.addView(actions, Ui.top(this, 10));
        deviceDetailPane.addView(card);
    }

    private void refreshSettings() {
        if (settingsPermissions == null) return;
        settingsPermissions.removeAllViews();
        settingsPermissions.addView(permissionRow("麦克风", hasPermission(Manifest.permission.RECORD_AUDIO),
                "远程通话需要采集本机麦克风", () -> requestPermissions(
                        new String[]{Manifest.permission.RECORD_AUDIO}, REQUEST_AUDIO)));
        boolean notifications = android.os.Build.VERSION.SDK_INT < 33
                || hasPermission(Manifest.permission.POST_NOTIFICATIONS);
        settingsPermissions.addView(permissionRow("通知", notifications,
                "后台来电和短信提醒需要通知权限", this::openAppDetails));
        boolean fullScreen = CallNotifier.canUseFullScreenIntent(this);
        settingsPermissions.addView(permissionRow("全屏来电", fullScreen,
                "Android 14 特殊访问；未开启时显示可操作横幅", this::openFullScreenSettings));

        CloudRelayStore cloud = new CloudRelayStore(this);
        LinearLayout cloudCard = Ui.card(this);
        cloudCard.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        cloudCard.addView(Ui.overline(this, "云端 Relay"));
        String cloudUrl = cloud.relayUrl();
        String cloudHost = "";
        try {
            if (!cloudUrl.isEmpty()) cloudHost = java.net.URI.create(cloudUrl).getHost();
        } catch (Exception ignored) {}
        boolean defaultReady = cloudUrl.isEmpty() && !authorRelayDefaultUrl.isEmpty();
        relayStatus = Ui.label(this, cloud.configured()
                        ? "已配置 · " + (cloudHost == null ? cloudUrl : cloudHost)
                        : defaultReady ? "未保存 · 已填入官方 Relay" : "未配置",
                15, cloud.configured() ? Ui.ACCENT : Ui.WARNING, Gravity.START);
        cloudCard.addView(relayStatus, Ui.top(this, 5));
        cloudCard.addView(Ui.label(this, cloud.configured()
                        ? "本机拥有独立 Relay 身份 " + cloud.deviceIdHint()
                        + "。配对时主机会按这个身份上报来电、短信和命令。"
                        : defaultReady
                        ? "已默认填入官方 Relay（作者服务）；"
                        + "保存并注册后再重新配对主机。也可以改成自己的 Relay。"
                        : "像 iPhone 一样配置 Relay 地址并注册本机身份；"
                        + "保存后再重新配对主机。",
                12, cloud.configured() ? Ui.MUTED : Ui.WARNING, Gravity.START), Ui.top(this, 4));
        relayUrlInput = Ui.input(this, "https://relay.example.com",
                android.text.InputType.TYPE_CLASS_TEXT
                        | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        relayUrlInput.setSingleLine(true);
        relayUrlInput.setText(cloudUrl.isEmpty() ? authorRelayDefaultUrl : cloudUrl);
        cloudCard.addView(relayUrlInput, Ui.top(this, 9));
        TextView saveRelay = Ui.secondaryButton(this, "保存 Relay 地址并注册");
        saveRelay.setOnClickListener(ignored -> saveRelayAddress());
        cloudCard.addView(saveRelay, Ui.top(this, 9));
        TextView selfTest = Ui.secondaryButton(this, "云端连接自检");
        selfTest.setOnClickListener(ignored -> runCloudSelfTest());
        cloudCard.addView(selfTest, Ui.top(this, 6));
        relaySelfTest = Ui.description(this, cloud.configured()
                ? relayDiagnosticText(cloud)
                : !authorRelayProbeReport.isEmpty()
                ? authorRelayProbeReport : relayDiagnosticText(cloud));
        cloudCard.addView(relaySelfTest, Ui.top(this, 8));
        settingsPermissions.addView(cloudCard, Ui.top(this, 12));
        if (!cloud.configured() && !authorRelayProbeStarted) {
            authorRelayProbeStarted = true;
            probeAuthorRelayDefault();
        }

        RemoteHost activeHost = hosts.active();
        LinearLayout modeCard = Ui.card(this);
        modeCard.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        modeCard.addView(Ui.overline(this, "连接模式"));
        modeCard.addView(Ui.label(this, activeHost == null ? "尚未配对"
                        : activeHost.relayPreferred() ? "Relay 公网"
                        : activeHost.lanPreferred() ? "仅局域网" : "自动：局域网优先，失败回退 Relay",
                14, Ui.TEXT, Gravity.START), Ui.top(this, 5));
        modeCard.addView(Ui.description(this, relayReady(activeHost)
                ? "Relay 使用本机配置的自建／Cloudflare Relay 身份，不会在通话中切换。"
                : new CloudRelayStore(this).configured()
                ? "主机尚未接管本机 Relay 身份（或地址已变更）；请到「配对新设备」重新配对。"
                : "尚未保存云端 Relay；请在上方保存地址并重新配对主机，否则只能使用局域网。"),
                Ui.top(this, 4));
        LinearLayout modeRow = Ui.row(this);
        String modeValue = activeHost == null ? "auto" : activeHost.connectionMode;
        TextView auto = Ui.secondaryButton(this, "自动");
        auto.setTextColor("auto".equals(modeValue) ? Ui.ACCENT : Ui.TEXT);
        auto.setOnClickListener(ignored -> setConnectionMode("auto"));
        modeRow.addView(auto, Ui.weightEnd(this));
        TextView lan = Ui.secondaryButton(this, "局域网");
        lan.setTextColor("lan".equals(modeValue) ? Ui.ACCENT : Ui.TEXT);
        lan.setOnClickListener(ignored -> setConnectionMode("lan"));
        modeRow.addView(lan, Ui.weightEnd(this));
        TextView relay = Ui.secondaryButton(this, "Relay");
        relay.setTextColor("relay".equals(modeValue) ? Ui.ACCENT : Ui.TEXT);
        relay.setEnabled(relayReady(activeHost));
        relay.setOnClickListener(ignored -> setConnectionMode("relay"));
        modeRow.addView(relay, Ui.weightStart(this));
        modeCard.addView(modeRow, Ui.top(this, 10));
        settingsPermissions.addView(modeCard, Ui.top(this, 12));

        LinearLayout service = Ui.card(this);
        service.addView(Ui.overline(this, "后台连接"));
        service.addView(Ui.label(this, RemoteState.connection == RemoteState.Connection.ONLINE
                ? "正在后台保持连接" : "后台连接未就绪", 15, Ui.TEXT, Gravity.START),
                Ui.top(this, 5));
        service.addView(Ui.description(this, "Android 会显示一条低优先级常驻通知；"
                + "关闭通知权限不会停止通话，但锁屏来电提醒可能不可见。"), Ui.top(this, 5));
        TextView reconnect = Ui.secondaryButton(this, "重新启动后台连接");
        reconnect.setOnClickListener(ignored -> restartConnection());
        service.addView(reconnect, Ui.top(this, 10));
        settingsPermissions.addView(service, Ui.top(this, 12));
    }

    private void probeAuthorRelayDefault() {
        new Thread(() -> {
            String report;
            try {
                RelayApi.Health health = RelayApi.health(CloudIdentity.AUTHOR_RELAY_URL);
                if (health.androidClientEvents) {
                    report = "官方 Relay v" + health.version
                            + " 已声明 android_client_events，地址已默认填入；"
                            + "保存并注册后重新配对主机。";
                } else {
                    report = "官方 Relay v" + health.version
                            + " 尚未声明 android_client_events 能力；地址已默认填入，"
                            + "保存时若注册失败请稍后重试或填写自建 Relay。";
                }
            } catch (Exception failure) {
                report = "官方 Relay 暂不可达：" + relayMessage(failure)
                        + "；地址已默认填入，可稍后保存重试或填写自建 Relay。";
            }
            String finalReport = report;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                authorRelayProbeReport = finalReport;
                boolean configured = new CloudRelayStore(this).configured();
                if (configured) return;
                if (relaySelfTest != null) relaySelfTest.setText(finalReport);
                if (relayStatus != null) {
                    relayStatus.setText("未保存 · 已填入官方 Relay");
                }
            });
        }, "airsim-relay-default-probe").start();
    }

    private String relayDiagnosticText(CloudRelayStore cloud) {
        if (!cloud.configured()) {
            return "保存地址后会自动校验 Relay 服务并注册本机身份。";
        }
        long registered = cloud.registeredAt();
        StringBuilder text = new StringBuilder("设备身份 ").append(cloud.deviceIdHint());
        if (registered > 0) {
            text.append(" · 最近注册 ")
                    .append(DateTimeFormatter.ofPattern("MM-dd HH:mm")
                            .withZone(ZoneId.systemDefault())
                            .format(Instant.ofEpochMilli(registered)));
        } else {
            text.append(" · 尚未注册");
        }
        String error = cloud.lastError();
        if (!error.isEmpty()) text.append("\n最近错误：").append(error);
        return text.toString();
    }

    private void saveRelayAddress() {
        if (relayUrlInput == null) return;
        if (RemoteState.active != null) {
            toast("通话中不能修改 Relay 地址");
            return;
        }
        String raw = relayUrlInput.getText().toString();
        relayUrlInput.setEnabled(false);
        if (relaySelfTest != null) relaySelfTest.setText("正在保存、校验 Relay 并注册设备…");
        new Thread(() -> {
            String error = "";
            String version = "";
            try {
                CloudRelayStore cloud = new CloudRelayStore(this);
                cloud.saveUrl(raw);
                version = cloud.healthVersion();
                cloud.register();
                // The host keeps the identity it received during pairing. A
                // changed address or identity requires re-pairing, never a
                // silent rewrite that would leave the host publishing into the
                // old Relay.
            } catch (Exception failure) {
                error = relayMessage(failure);
                new CloudRelayStore(this).recordError(error);
            }
            String finalError = error;
            String finalVersion = version;
            runOnUiThread(() -> {
                if (relayUrlInput != null) {
                    relayUrlInput.setEnabled(true);
                    relayUrlInput.setText(new CloudRelayStore(this).relayUrl());
                }
                refreshSettings();
                refreshDevices();
                refreshHeader();
                if (!finalError.isEmpty()) {
                    toast("Relay 地址已保存，但注册失败：" + finalError);
                } else {
                    toast("Relay 已注册 · v" + finalVersion);
                    if (hosts.active() != null) RemoteConnectionService.start(this);
                }
            });
        }, "airsim-relay-save").start();
    }

    private void runCloudSelfTest() {
        if (relaySelfTest == null) return;
        relaySelfTest.setText("云端连接自检中…");
        new Thread(() -> {
            StringBuilder report = new StringBuilder();
            CloudRelayStore cloud = new CloudRelayStore(this);
            if (!cloud.configured()) {
                report.append("✗ 配置 · 尚未保存 Relay 地址");
            } else {
                report.append("✓ 配置 · ").append(cloud.relayUrl())
                        .append("\n  设备 ").append(cloud.deviceIdHint()).append('\n');
                try {
                    report.append("✓ Relay 服务 · v").append(cloud.healthVersion()).append('\n');
                } catch (Exception failure) {
                    report.append("✗ Relay 服务 · ").append(relayMessage(failure)).append('\n');
                }
                try {
                    cloud.register();
                    report.append("✓ 客户端注册 · Relay 已接受设备密钥\n");
                } catch (Exception failure) {
                    report.append("✗ 客户端注册 · ").append(relayMessage(failure)).append('\n');
                }
                RemoteHost host = hosts.active();
                if (host == null) {
                    report.append("· 主机 · 尚未配对\n");
                } else if (!relayReady(host)) {
                    report.append("✗ 主机 · 尚未接管本机云端注册（或地址已变更），请重新配对\n");
                } else {
                    try {
                        JSONObject status = cloud.status();
                        boolean online = status.optBoolean("cloud_online", false);
                        report.append(online ? "✓" : "✗").append(" 主机心跳 · ")
                                .append(online ? "150 秒内在线" : "无有效心跳")
                                .append(" · active=")
                                .append(status.optString("active_agent_id", "none"))
                                .append('\n');
                        JSONObject target = null;
                        JSONArray agents = status.optJSONArray("agents");
                        if (agents != null) {
                            for (int index = 0; index < agents.length(); index++) {
                                JSONObject agent = agents.optJSONObject(index);
                                if (agent != null && host.agentId.equals(
                                        agent.optString("agent_id", ""))) {
                                    target = agent;
                                    break;
                                }
                            }
                        }
                        JSONArray slots = target == null ? null : target.optJSONArray("sim_slots");
                        report.append(slots != null && slots.length() > 0 ? "✓" : "✗")
                                .append(" SIM 卡槽 · ")
                                .append(slots == null || slots.length() == 0
                                        ? "云端未确认" : slots.length() + " 张")
                                .append('\n');
                    } catch (Exception failure) {
                        report.append("✗ 主机心跳 · ").append(relayMessage(failure)).append('\n');
                    }
                    try {
                        RelayApi.EventBatch batch = RelayApi.events(
                                cloud.relayUrl(), cloud.deviceId(), cloud.ensureSecret(), 0);
                        report.append("✓ 事件队列 · cursor=").append(batch.cursor).append('\n');
                    } catch (Exception failure) {
                        report.append("✗ 事件队列 · ").append(relayMessage(failure)).append('\n');
                    }
                }
                report.append("\n自检不改变连接模式，也不发起通话。");
            }
            String result = report.toString().trim();
            runOnUiThread(() -> {
                if (relaySelfTest != null) relaySelfTest.setText(result);
            });
        }, "airsim-relay-selftest").start();
    }

    private static String relayMessage(Exception failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank()
                ? failure.getClass().getSimpleName() : message;
    }

    private View permissionRow(String title, boolean granted, String detail, Runnable action) {
        LinearLayout card = Ui.card(this);
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
        LinearLayout top = Ui.row(this);
        top.addView(Ui.label(this, title, 15, Ui.TEXT, Gravity.START), Ui.weight());
        top.addView(Ui.label(this, granted ? "已允许" : "需要授权", 12,
                granted ? Ui.ACCENT : Ui.WARNING, Gravity.END));
        card.addView(top);
        card.addView(Ui.description(this, detail), Ui.top(this, 4));
        if (!granted) {
            TextView button = Ui.secondaryButton(this, "去授权");
            button.setOnClickListener(ignored -> action.run());
            card.addView(button, Ui.top(this, 9));
        }
        return card;
    }

    private void startDial() {
        if (dialNumber == null || dialButton == null) return;
        RemoteHost host = hosts.active();
        if (host == null) {
            toast("请先配对安卓主机");
            startActivity(new Intent(this, PairingActivity.class));
            return;
        }
        String number = dialNumber.getText().toString().trim();
        if (number.isEmpty()) {
            toast("请输入电话号码");
            return;
        }
        dialButton.setEnabled(false);
        dialButton.setText("正在拨号…");
        String operationId = UUID.randomUUID().toString().toLowerCase();
        boolean relay = shouldUseRelay(host);
        String simAccount = host.simAccount == null ? "" : host.simAccount;
        new Thread(() -> {
            String error = "";
            RelayApi.RelayCall relayCall = null;
            try {
                if (relay) {
                    relayCall = new RelayApi(host).dial(host.agentId, number, simAccount);
                } else {
                    new AirSIMApi(host).dial(number, operationId, simAccount);
                }
            } catch (Exception failure) {
                error = failure.getMessage() == null ? "拨号失败" : failure.getMessage();
            }
            String finalError = error;
            RelayApi.RelayCall finalRelayCall = relayCall;
            runOnUiThread(() -> {
                if (!finalError.isEmpty()) {
                    toast(finalError);
                    dialButton.setEnabled(true);
                    dialButton.setText("通过安卓手机拨号");
                    return;
                }
                String callId = "";
                if (finalRelayCall != null) {
                    RemoteState.publishRelayOutgoing(finalRelayCall, "dialing");
                    callId = finalRelayCall.callId;
                }
                Intent call = new Intent(this, CallActivity.class)
                        .putExtra(CallActivity.EXTRA_HOST_ID, host.agentId)
                        .putExtra(CallActivity.EXTRA_OPERATION_ID, operationId)
                        .putExtra(CallActivity.EXTRA_NUMBER, number)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                if (!callId.isEmpty()) call.putExtra(CallActivity.EXTRA_CALL_ID, callId);
                startActivity(call);
                dialButton.setEnabled(true);
                dialButton.setText("通过安卓手机拨号");
            });
        }, "airsim-dial").start();
    }

    private boolean relayReady(RemoteHost host) {
        // A legacy pairing stores the identity the host shared. Once the user
        // configures a client-owned Relay, the host must have taken over that
        // exact address during pairing.
        return CloudRelayStore.isHostCurrent(this, host);
    }

    private boolean shouldUseRelay(RemoteHost host) {
        if (!relayReady(host)) return false;
        if (host.relayPreferred()) return true;
        if (host.lanPreferred()) return false;
        return RemoteState.connection != RemoteState.Connection.ONLINE
                || "relay".equals(RemoteState.transport);
    }

    private void setConnectionMode(String mode) {
        RemoteHost host = hosts.active();
        if (host == null) return;
        if (RemoteState.active != null) {
            toast("通话中不能切换连接模式");
            return;
        }
        if ("relay".equals(mode) && !relayReady(host)) {
            toast(new CloudRelayStore(this).configured()
                    ? "主机尚未接管本机 Relay 身份（或地址已变更），请重新配对主机"
                    : "请先在设置配置云端 Relay，并重新配对主机");
            return;
        }
        host.connectionMode = mode;
        hosts.save(host);
        restartConnection();
        refreshSettings();
    }

    private void restartConnection() {
        RemoteConnectionService.stop(this);
        handler.postDelayed(() -> {
            if (hosts.active() != null) RemoteConnectionService.start(this);
        }, 350);
        toast("正在重新连接");
    }

    private void openActiveCall() {
        RemoteHost host = hosts.active();
        if (host == null) return;
        RemoteState.ActiveCall active = RemoteState.active;
        if (active == null) return;
        startActivity(new Intent(this, CallActivity.class)
                .putExtra(CallActivity.EXTRA_HOST_ID, host.agentId)
                .putExtra(CallActivity.EXTRA_CALL_ID, active.id));
    }

    private void confirmForget() {
        RemoteHost host = hosts.active();
        if (host == null) return;
        confirmForget(host);
    }

    private void confirmForget(RemoteHost host) {
        new AlertDialog.Builder(this)
                .setTitle("删除配对？")
                .setMessage("将删除本机保存的 " + host.displayName()
                        + " 密钥，并停止后台连接。不会删除安卓手机上的数据。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (ignored, which) -> {
                    hosts.remove(host.agentId);
                    if (hosts.active() == null) {
                        RemoteConnectionService.stop(this);
                        RemoteState.setUnpaired();
                    } else {
                        RemoteConnectionService.start(this);
                    }
                    showPage(page);
                }).show();
    }

    private void requestInitialPermissions() {
        java.util.ArrayList<String> missing = new java.util.ArrayList<>();
        if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
            missing.add(Manifest.permission.RECORD_AUDIO);
        }
        if (android.os.Build.VERSION.SDK_INT >= 33
                && !hasPermission(Manifest.permission.POST_NOTIFICATIONS)) {
            missing.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (!missing.isEmpty()) {
            requestPermissions(missing.toArray(new String[0]), REQUEST_PERMISSIONS);
        }
    }

    private boolean hasPermission(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void openAppDetails() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        } catch (RuntimeException error) {
            toast("无法打开应用设置");
        }
    }

    private void openFullScreenSettings() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                        Uri.parse("package:" + getPackageName())));
            } else {
                openAppDetails();
            }
        } catch (RuntimeException error) {
            openAppDetails();
        }
    }

    private String activeStateText(RemoteState.ActiveCall active) {
        String text;
        if (active.ringing()) text = "安卓手机正在响铃，可直接接听或拒接";
        else if (active.dialing()) text = "正在呼叫安卓运营商网络";
        else if ("held".equals(active.state)) text = "通话保持中";
        else if (active.active()) text = "双向音频通话中";
        else text = active.state;
        String slot = simLabel(active.slotIndex);
        return slot.isEmpty() ? text : text + " · " + slot;
    }

    private static String formatTime(String iso) {
        if (iso == null || iso.isEmpty()) return "";
        try {
            return DateTimeFormatter.ofPattern("MM-dd HH:mm")
                    .withZone(ZoneId.systemDefault())
                    .format(Instant.parse(iso));
        } catch (Exception ignored) {
            return iso;
        }
    }

    private void maybeCheckUpdates() {
        if (isFinishing() || isDestroyed() || updateDialogShowing) return;
        if (!UpdateManager.shouldAutoCheck(this)) return;
        checkForUpdates(false);
    }

    private void checkForUpdates(boolean manual) {
        if (manual) toast("正在检查应用更新…");
        boolean started = UpdateManager.check(this, manual, (release, error, requested) -> {
            if (isFinishing() || isDestroyed()) return;
            if (error != null && !error.isEmpty()) {
                if (requested) toast("检查失败：" + error);
                return;
            }
            if (release == null) {
                if (requested) toast("当前已是最新版");
                return;
            }
            showUpdateDialog(release, requested);
        });
    }

    private void showUpdateDialog(UpdateChecker.Release release, boolean manual) {
        if (release == null || isFinishing() || isDestroyed() || updateDialogShowing) return;
        if (!manual && !lastPromptedUpdateTag.isEmpty()
                && lastPromptedUpdateTag.equals(release.tag)) return;
        lastPromptedUpdateTag = release.tag;
        updateDialogShowing = true;
        String size = release.size > 0
                ? String.format(java.util.Locale.ROOT, "%.1f MB", release.size / 1_048_576.0)
                : "大小未知";
        String notes = release.notes == null ? "" : release.notes.trim();
        String message = (notes.isEmpty() ? "包含最新修复。" : notes)
                + "\n\n安装包：" + size
                + "\n下载完成后由系统安装器确认安装；支持的系统可选择「仅本次允许」，"
                + "同签名覆盖安装可保留配对数据。";
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("发现新版本 " + release.version
                        + (release.serial > 0 ? " test" + release.serial : ""))
                .setMessage(message)
                .setNegativeButton("稍后", (ignored, which) -> UpdateManager.dismiss(this, release.tag))
                .setPositiveButton("下载并更新", (ignored, which) -> {
                    UpdateManager.beginUpdate(this, release);
                    toast("正在后台下载更新…");
                })
                .create();
        dialog.setOnDismissListener(ignored -> updateDialogShowing = false);
        dialog.show();
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            return "1.0.3";
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        rebuildForWindowChange();
    }

    /**
     * Fold/unfold, rotation and split-screen changes must not drop the current
     * page or what the user typed. With configChanges declared the activity is
     * reused, so rebuild the shell for the new window width and restore drafts.
     */
    private void rebuildForWindowChange() {
        if (hosts == null) return;
        captureMessagesState();
        String dialDraft = dialNumber == null ? null : dialNumber.getText().toString();
        int dialSelection = dialNumber == null ? 0 : dialNumber.getSelectionStart();
        String relayDraft = relayUrlInput == null ? null : relayUrlInput.getText().toString();
        int scrollY = currentScrollY();
        setContentView(buildShell());
        showPage(page);
        if (dialDraft != null && dialNumber != null) {
            dialNumber.setText(dialDraft);
            dialNumber.setSelection(Math.max(0, Math.min(dialSelection, dialDraft.length())));
        }
        if (relayDraft != null && relayUrlInput != null) {
            relayUrlInput.setText(relayDraft);
        }
        restoreScrollY(scrollY);
        refreshHeader();
        refreshPage();
    }

    private int currentScrollY() {
        if (content == null || content.getChildCount() == 0) return 0;
        View child = content.getChildAt(0);
        return child instanceof ScrollView ? ((ScrollView) child).getScrollY() : 0;
    }

    private void restoreScrollY(int scrollY) {
        if (scrollY <= 0 || content == null || content.getChildCount() == 0) return;
        View child = content.getChildAt(0);
        if (!(child instanceof ScrollView)) return;
        ScrollView scroll = (ScrollView) child;
        scroll.post(() -> scroll.scrollTo(0, scrollY));
    }

    @Override protected void onResume() {
        super.onResume();
        if (hosts.active() != null) RemoteConnectionService.start(this);
        handler.removeCallbacks(refreshTask);
        handler.post(refreshTask);
        if (page == Page.SETTINGS) {
            String relayDraft = relayUrlInput == null
                    ? null : relayUrlInput.getText().toString();
            showPage(Page.SETTINGS);
            if (relayDraft != null && relayUrlInput != null) {
                relayUrlInput.setText(relayDraft);
            }
        }
        handler.postDelayed(this::maybeCheckUpdates, 800);
    }

    @Override protected void onPause() {
        captureMessagesState();
        handler.removeCallbacks(refreshTask);
        super.onPause();
    }

    @Override public void onBackPressed() {
        if (page != Page.CALLS) {
            showPage(Page.CALLS);
        } else {
            super.onBackPressed();
        }
    }
}
