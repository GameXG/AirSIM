package com.airsim.remote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Foreground download of the selected release; install is handed to PackageInstaller. */
public final class UpdateService extends Service {
    public static final String EXTRA_URL = "url";
    public static final String EXTRA_TAG = "tag";
    public static final String EXTRA_SIZE = "size";
    private static final String CHANNEL = "airsim_remote_updates_v1";
    private static final int NOTIFICATION_ID = 7401;
    private static final long MAX_BYTES = 60L * 1024 * 1024;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private volatile boolean running;
    private NotificationManager notifications;

    public static void start(Context context, UpdateChecker.Release release) {
        Intent intent = new Intent(context, UpdateService.class)
                .putExtra(EXTRA_URL, release.assetUrl)
                .putExtra(EXTRA_TAG, release.tag)
                .putExtra(EXTRA_SIZE, release.size);
        try {
            context.startForegroundService(intent);
        } catch (RuntimeException error) {
            android.util.Log.w("AirSIMRemote", "update service start deferred: "
                    + error.getClass().getSimpleName());
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        notifications = getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "AirSIM 应用更新",
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("下载远程客户端更新");
        notifications.createNotificationChannel(channel);
        running = true;
        try {
            startForeground(NOTIFICATION_ID, notification("正在准备更新", 0, true),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } catch (RuntimeException error) {
            stopSelf();
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        String url = intent.getStringExtra(EXTRA_URL);
        String tag = intent.getStringExtra(EXTRA_TAG);
        long size = intent.getLongExtra(EXTRA_SIZE, 0);
        if (url == null || tag == null || url.isEmpty() || tag.isEmpty()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        worker.execute(() -> download(url, tag, size));
        return START_NOT_STICKY;
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public void onDestroy() {
        running = false;
        worker.shutdownNow();
        super.onDestroy();
    }

    private void download(String url, String tag, long declaredSize) {
        File directory = new File(getCacheDir(), "updates");
        if (!directory.exists() && !directory.mkdirs()) {
            fail("无法创建更新缓存目录");
            return;
        }
        String safeTag = tag.replaceAll("[^A-Za-z0-9._-]", "_");
        File target = new File(directory, "AirSIM-" + safeTag + ".apk");
        File part = new File(directory, "AirSIM-" + safeTag + ".apk.part");
        File[] stale = directory.listFiles((ignored, name) ->
                name.endsWith(".apk") || name.endsWith(".part"));
        if (stale != null) {
            for (File file : stale) {
                if (!file.equals(target) && !file.equals(part)) file.delete();
            }
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15_000);
            connection.setReadTimeout(30_000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "AirSIM-Android-Remote");
            connection.setRequestProperty("Accept", "application/octet-stream");
            int status = connection.getResponseCode();
            if (status != 200) throw new java.io.IOException("下载 HTTP " + status);
            long total = connection.getContentLengthLong();
            if (total <= 0) total = declaredSize;
            if (total > MAX_BYTES) throw new java.io.IOException("更新包过大");
            try (InputStream input = connection.getInputStream();
                 FileOutputStream output = new FileOutputStream(part)) {
                byte[] buffer = new byte[16_384];
                long written = 0;
                int lastPercent = -1;
                int count;
                while (running && (count = input.read(buffer)) >= 0) {
                    written += count;
                    if (written > MAX_BYTES) throw new java.io.IOException("更新包过大");
                    output.write(buffer, 0, count);
                    if (total > 0) {
                        int percent = (int) Math.min(100, written * 100 / total);
                        if (percent != lastPercent) {
                            lastPercent = percent;
                            update("正在下载更新 " + percent + "%", percent, true);
                        }
                    }
                }
            }
            if (!running) return;
            if (target.exists() && !target.delete()) throw new java.io.IOException("无法替换旧更新包");
            if (!part.renameTo(target)) throw new java.io.IOException("无法保存更新包");
            update("正在校验更新", 100, true);
            String invalid = UpdateInstaller.verify(this, target, tag);
            if (invalid != null) {
                target.delete();
                fail(invalid);
                return;
            }
            try {
                UpdateInstaller.install(this, target, tag);
            } catch (Exception installError) {
                String detail = installError.getMessage();
                fail(detail == null || detail.isBlank() ? "无法启动系统安装器" : detail);
                return;
            }
            stopForeground(true);
            stopSelf();
        } catch (Exception error) {
            if (part.exists()) part.delete();
            fail(error.getMessage() == null ? "更新下载失败" : error.getMessage());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void fail(String detail) {
        Notification notification = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setContentTitle("AirSIM 更新失败")
                .setContentText(detail)
                .setStyle(new Notification.BigTextStyle().bigText(detail))
                .setAutoCancel(true)
                .setOngoing(false)
                .build();
        notifications.notify(NOTIFICATION_ID, notification);
        stopForeground(false);
        stopSelf();
    }

    private void update(String text, int percent, boolean ongoing) {
        notifications.notify(NOTIFICATION_ID, notification(text, percent, ongoing));
    }

    private Notification notification(String text, int percent, boolean ongoing) {
        Intent open = new Intent(this, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(this, NOTIFICATION_ID, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("AirSIM 应用更新")
                .setContentText(text)
                .setContentIntent(content)
                .setOnlyAlertOnce(true)
                .setOngoing(ongoing);
        if (percent > 0 && percent < 100) builder.setProgress(100, percent, false);
        return builder.build();
    }
}
