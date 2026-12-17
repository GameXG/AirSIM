package com.airsim.remote;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** App-update check, permission flow and download hand-off for this APK only. */
public final class UpdateManager {
    private static final String FILE = "airsim_remote_updates";
    private static final String LAST_CHECK = "last_check";
    private static final String DISMISSED_TAG = "dismissed_tag";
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

    /**
     * Starts the foreground download and hands installation to the system
     * PackageInstaller. Do not pre-check canRequestPackageInstalls or send the
     * user to the unknown-sources settings page: Android 17 QPR2+ shows an
     * inline system prompt with "Only this time", "Always allow" and
     * "Don't allow", while older releases show their own system dialog. A
     * pre-check bypasses the temporary option on newer releases.
     */
    public static boolean beginUpdate(Context context, UpdateChecker.Release release) {
        UpdateService.start(context, release);
        return true;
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

    private static SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
