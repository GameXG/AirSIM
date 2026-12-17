package com.airsim.remote;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import java.io.File;

/** Receives PackageInstaller status; the system installer owns the user confirmation. */
public final class UpdateInstallReceiver extends BroadcastReceiver {
    public static final String EXTRA_TAG = "tag";
    public static final String EXTRA_PATH = "path";
    private static final String CHANNEL = "airsim_remote_updates_v1";
    private static final int NOTIFICATION_ID = 7402;

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS,
                PackageInstaller.STATUS_FAILURE);
        String message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        String path = intent.getStringExtra(EXTRA_PATH);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Launch the system confirmation. Android 17 QPR2+ renders the
            // inline install-permission prompt (including "Only this time")
            // here; older systems show their own dialog/settings hand-off.
            Intent confirm = parcelable(intent);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { context.startActivity(confirm); } catch (Exception ignored) {}
            }
            return;
        }
        if (status == PackageInstaller.STATUS_SUCCESS) {
            if (path != null) new File(path).delete();
            notify(context, "AirSIM 更新已安装", "下次启动将使用新版本。", false);
        } else if (status == PackageInstaller.STATUS_FAILURE_ABORTED) {
            notify(context, "AirSIM 更新已取消", "未安装新版本，可稍后重新检查更新。", false);
        } else {
            notify(context, "AirSIM 更新安装失败",
                    message == null || message.isBlank() ? "系统安装器拒绝了更新" : message, true);
        }
    }

    @SuppressWarnings("deprecation")
    private static Intent parcelable(Intent intent) {
        if (Build.VERSION.SDK_INT >= 33) {
            return intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class);
        }
        return intent.getParcelableExtra(Intent.EXTRA_INTENT);
    }

    private static void notify(Context context, String title, String detail, boolean error) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "AirSIM 应用更新",
                NotificationManager.IMPORTANCE_LOW);
        manager.createNotificationChannel(channel);
        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent content = PendingIntent.getActivity(context, NOTIFICATION_ID, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(error ? android.R.drawable.stat_notify_error
                        : android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(detail)
                .setStyle(new Notification.BigTextStyle().bigText(detail))
                .setContentIntent(content)
                .setAutoCancel(true)
                .build();
        manager.notify(NOTIFICATION_ID, notification);
    }
}
