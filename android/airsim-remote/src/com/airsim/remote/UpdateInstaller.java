package com.airsim.remote;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;

/** Signature/package checks and the system PackageInstaller commit. */
public final class UpdateInstaller {
    private static final String PACKAGE = "com.airsim.remote";

    private UpdateInstaller() {}

    /** Returns null only for a newer, same-package, same-signature APK. */
    public static String verify(Context context, File file, String tag) {
        if (file == null || !file.isFile() || file.length() == 0) return "更新包为空";
        try {
            PackageManager manager = context.getPackageManager();
            PackageInfo current = manager.getPackageInfo(context.getPackageName(),
                    PackageManager.GET_SIGNING_CERTIFICATES);
            PackageInfo archive = manager.getPackageArchiveInfo(file.getAbsolutePath(),
                    PackageManager.GET_SIGNING_CERTIFICATES);
            if (archive == null) return "更新包无法解析";
            if (!PACKAGE.equals(archive.packageName)) return "更新包不是 AirSIM 远程客户端";
            if (archive.getLongVersionCode() <= current.getLongVersionCode()) {
                return "更新包版本不高于当前版本";
            }
            if (!sameSigner(current, archive)) return "更新包签名与当前安装不一致";
            return null;
        } catch (Exception error) {
            return error.getMessage() == null ? "更新包校验失败" : error.getMessage();
        }
    }

    public static void install(Context context, File file, String tag) throws Exception {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(context.getPackageName());
        int sessionId = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(sessionId)) {
            try (OutputStream output = session.openWrite("base.apk", 0, file.length());
                 InputStream input = new FileInputStream(file)) {
                byte[] buffer = new byte[16_384];
                int count;
                while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
                session.fsync(output);
            }
            Intent callback = new Intent(context, UpdateInstallReceiver.class)
                    .putExtra(UpdateInstallReceiver.EXTRA_TAG, tag)
                    .putExtra(UpdateInstallReceiver.EXTRA_PATH, file.getAbsolutePath());
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
            PendingIntent pending = PendingIntent.getBroadcast(context, sessionId, callback,
                    flags);
            session.commit(pending.getIntentSender());
        } catch (Exception error) {
            try { installer.abandonSession(sessionId); } catch (Exception ignored) {}
            throw error;
        }
    }

    private static boolean sameSigner(PackageInfo current, PackageInfo archive) {
        Signature[] left = signers(current);
        Signature[] right = signers(archive);
        if (left == null || right == null || left.length == 0 || right.length != left.length) {
            return false;
        }
        for (Signature signature : left) {
            boolean found = false;
            for (Signature candidate : right) {
                if (java.util.Arrays.equals(signature.toByteArray(), candidate.toByteArray())) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    private static Signature[] signers(PackageInfo info) {
        if (info.signingInfo == null) return null;
        return info.signingInfo.getApkContentsSigners();
    }
}
