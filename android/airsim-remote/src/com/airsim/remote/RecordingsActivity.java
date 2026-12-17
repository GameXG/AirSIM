package com.airsim.remote;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.Configuration;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;

/** Local playback/delete of call recordings; no upload or hidden export. */
public final class RecordingsActivity extends Activity {
    private LinearLayout content;
    private ScrollView scroll;
    private MediaPlayer player;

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
        TextView heading = Ui.title(this, "录音记录");
        LinearLayout.LayoutParams headingParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        headingParams.leftMargin = Ui.dp(this, 14);
        header.addView(heading, headingParams);
        root.addView(header);

        LinearLayout page = Ui.pageRoot(this);
        page.addView(Ui.description(this, "录音保存在本机私有目录，不上传；"
                + "播放、删除均不会修改通话记录。"), Ui.top(this, 0));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        page.addView(content, Ui.top(this, 12));
        scroll = Ui.scroll(this, page);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        render();
        return root;
    }

    private void render() {
        if (content == null) return;
        content.removeAllViews();
        List<RecordingStore.Entry> entries = RecordingStore.list(this);
        if (entries.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.label(this, "暂无录音", 17, Ui.TEXT, Gravity.START));
            empty.addView(Ui.description(this, "在设置中开启通话录音，并在下一次 AirSIM 远程通话接通后自动开始。"),
                    Ui.top(this, 4));
            content.addView(empty);
            return;
        }
        for (RecordingStore.Entry entry : entries) {
            content.addView(card(entry), Ui.top(this, 8));
        }
    }

    private View card(RecordingStore.Entry entry) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.label(this, entry.title(), 17, Ui.TEXT, Gravity.START));
        card.addView(Ui.description(this, entry.subtitle()), Ui.top(this, 4));
        LinearLayout actions = Ui.row(this);
        TextView downlink = Ui.secondaryButton(this, "听对方");
        downlink.setOnClickListener(ignored -> play(entry.downlink(), "对方"));
        actions.addView(downlink, Ui.weightEnd(this));
        TextView uplink = Ui.secondaryButton(this, "听我方");
        uplink.setOnClickListener(ignored -> play(entry.uplink(), "我方"));
        actions.addView(uplink, Ui.weightStart(this));
        TextView delete = Ui.dangerButton(this, "删除");
        delete.setOnClickListener(ignored -> confirmDelete(entry));
        actions.addView(delete, Ui.weightStart(this));
        card.addView(actions, Ui.top(this, 9));
        return card;
    }

    private void play(File file, String label) {
        if (file == null || !file.isFile()) {
            toast("没有" + label + "音轨");
            return;
        }
        stopPlayback();
        try {
            player = new MediaPlayer();
            player.setDataSource(file.getAbsolutePath());
            player.setOnCompletionListener(ignored -> stopPlayback());
            player.setOnErrorListener((ignored, what, extra) -> {
                stopPlayback();
                toast("录音播放失败");
                return true;
            });
            player.prepare();
            player.start();
            toast("正在播放" + label + "音轨");
        } catch (Exception error) {
            stopPlayback();
            toast("录音播放失败");
        }
    }

    private void confirmDelete(RecordingStore.Entry entry) {
        new AlertDialog.Builder(this)
                .setTitle("删除录音？")
                .setMessage("将永久删除 " + entry.title() + " 的本机录音，不会影响通话记录。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (ignored, which) -> {
                    stopPlayback();
                    RecordingStore.delete(entry);
                    render();
                }).show();
    }

    private void stopPlayback() {
        if (player == null) return;
        try { player.stop(); } catch (Exception ignored) {}
        try { player.release(); } catch (Exception ignored) {}
        player = null;
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        int scrollY = scroll == null ? 0 : scroll.getScrollY();
        setContentView(buildPage());
        if (scroll != null && scrollY > 0) {
            scroll.post(() -> scroll.scrollTo(0, scrollY));
        }
    }

    @Override protected void onPause() {
        stopPlayback();
        super.onPause();
    }

    @Override protected void onDestroy() {
        stopPlayback();
        super.onDestroy();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
