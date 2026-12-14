package com.airsim.remote;

import android.content.Context;

/** Default-off call recording; the call page can stop an active recording. */
public final class CallRecordingPreference {
    private static final String FILE = "airsim_remote_settings";
    private static final String KEY = "call_recording_enabled";

    private CallRecordingPreference() {}

    public static boolean enabled(Context context) {
        return context.getApplicationContext()
                .getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .getBoolean(KEY, false);
    }

    public static void set(Context context, boolean enabled) {
        context.getApplicationContext()
                .getSharedPreferences(FILE, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, enabled).apply();
    }
}
