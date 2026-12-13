package com.airsim.remote;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** App-update check, permission flow and download hand-off for this APK only. */
public final class UpdateManager {
    private static final String FILE = "airsim_remote_updates";
    private static final String LAST_CHECK = "last_check";
    private static final String DISMISSED_TAG = "dismissed_tag";
    private static final String PENDING_TAG = "pending_tag";
    private static final String PENDING_URL = "pending_url";
    private static final String PENDING_NOTES = "pending_notes";
    private static final String PENDING_SIZE = "pending_size";
    private static final long CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.atomic.AtomicBoolean CHECKING =
            new java.util.concurrent.atomic.AtomicBoolean();

    private UpdateManager() {}

    public interface Callback {
        void onResult(UpdateChecker.Release release, String error, boolean manual);
    }

    public static boolean shouldAutoCheck(Context context) {
        SharedPreferences preferences = preferences(context);
        long last = preferences.getLong(LAST_CHECK, 0);
        long now = System.currentTimeMillis();
        return last == 0 || (now >= last && now - last >= CHECK_INTERVAL_MS);
    }

    public static boolean check(Context context, boolean manual, Callback callback) {
        if (!CHECKING.compareAndSet(false, true)) return false;
        Context app = context.getApplicationContext();
        preferences(app).edit().putLong(LAST_CHECK, System.currentTimeMillis()).apply();
        WORKER.execute(() -> {
            UpdateChecker.Release release = null;
            String error = "";
            try {
                List<UpdateChecker.Release> releases = UpdateChecker.fetch();
                release = UpdateChecker.select(releases, installedVersion(app),
                        UpdateChecker.INSTALLED_SERIAL);
                if (release != null && !manual
                        && release.tag.equals(preferences(app).getString(DISMISSED_TAG, ""))) {
                    release = null;
                }
            } catch (Exception failure) {
                error = failure.getMessage() == null ? "检查更新失败" : failure.getMessage();
            } finally {
                CHECKING.set(false);
            }
            UpdateChecker.Release result = release;
            String message = error;
            new android.os.Handler(android.os.Looper.getMainLooper()).post(
                    () -> callback.onResult(result, message, manual));
        });
        return true;
    }

    public static void dismiss(Context context, String tag) {
        preferences(context).edit().putString(DISMISSED_TAG, tag == null ? "" : tag).apply();
    }

    /** Starts the foreground download, or asks for the unknown-sources grant first. */
    public static boolean beginUpdate(Context context, UpdateChecker.Release release) {
        if (!canInstall(context)) {
            rememberPending(context, release);
            openInstallPermission(context);
            return false;
        }
        forgetPending(context);
        UpdateService.start(context, release);
        return true;
    }

    /** After returning from the unknown-sources settings page. */
    public static UpdateChecker.Release resumePending(Context context) {
        if (!canInstall(context)) return null;
        SharedPreferences preferences = preferences(context);
        String tag = preferences.getString(PENDING_TAG, "");
        String url = preferences.getString(PENDING_URL, "");
        if (tag == null || tag.isEmpty() || url == null || url.isEmpty()) return null;
        UpdateChecker.Version version = null;
        try {
            java.util.regex.Matcher match = java.util.regex.Pattern
                    .compile("^airsim-remote-v([0-9]{1,9}(?:\\.[0-9]{1,9}){2})(?:-test([0-9]{1,6}))?$")
                    .matcher(tag);
            if (match.matches()) {
                String[] parts = match.group(1).split("\\.");
                version = new UpdateChecker.Version(Integer.parseInt(parts[0]),
                        Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            }
        } catch (Exception ignored) {}
        if (version == null) {
            forgetPending(context);
            return null;
        }
        int serial = 0;
        try {
            java.util.regex.Matcher match = java.util.regex.Pattern
                    .compile("-test([0-9]{1,6})$").matcher(tag);
            if (match.find()) serial = Integer.parseInt(match.group(1));
        } catch (Exception ignored) {}
        UpdateChecker.Release release = new UpdateChecker.Release(tag, version, serial,
                preferences.getString(PENDING_NOTES, ""), url,
                preferences.getLong(PENDING_SIZE, 0));
        forgetPending(context);
        UpdateService.start(context, release);
        return release;
    }

    public static boolean canInstall(Context context) {
        if (Build.VERSION.SDK_INT < 26) return true;
        return context.getPackageManager().canRequestPackageInstalls();
    }

    public static void openInstallPermission(Context context) {
        try {
            Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.getPackageName()));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (Exception unavailable) {
            // The user can still grant it from system settings.
        }
    }

    public static String installedVersion(Context context) {
        try {
            String value = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return value == null ? "" : value;
        } catch (Exception unknown) {
            return "";
        }
    }

    public static long installedVersionCode(Context context) {
        try {
            return context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).getLongVersionCode();
        } catch (Exception unknown) {
            return 0;
        }
    }

    private static void rememberPending(Context context, UpdateChecker.Release release) {
        preferences(context).edit()
                .putString(PENDING_TAG, release.tag)
                .putString(PENDING_URL, release.assetUrl)
                .putString(PENDING_NOTES, release.notes)
                .putLong(PENDING_SIZE, release.size)
                .apply();
    }

    private static void forgetPending(Context context) {
        preferences(context).edit()
                .remove(PENDING_TAG)
                .remove(PENDING_URL)
                .remove(PENDING_NOTES)
                .remove(PENDING_SIZE)
                .apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
