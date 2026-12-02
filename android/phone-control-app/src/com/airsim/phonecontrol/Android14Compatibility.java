package com.airsim.phonecontrol;

/**
 * Pure Android 14 (API 34) admission checks used by the UI and notification
 * paths. Keeping this policy free of Android framework classes lets the JVM
 * tests cover the version boundaries without a device.
 */
final class Android14Compatibility {
    static final int API_34 = 34;

    private Android14Compatibility() {}

    /** Android 14 introduced a user-controlled full-screen intent grant for apps. */
    static boolean requiresFullScreenIntentAccess(int sdk) {
        return sdk >= API_34;
    }

    static boolean needsFullScreenIntentAccess(int sdk, boolean canUseFullScreenIntent) {
        return requiresFullScreenIntentAccess(sdk) && !canUseFullScreenIntent;
    }

    /** CallStyle keeps call notifications in the system's call surface on API 31+. */
    static boolean shouldUseCallStyle(int sdk) {
        return sdk >= 31;
    }

    /**
     * Full-screen presentation is a convenience, not a call-control prerequisite:
     * when Android 14 withholds it the call notification still carries answer,
     * reject and hang-up actions as a heads-up notification.
     */
    static boolean canPresentFullScreenCall(int sdk, boolean canUseFullScreenIntent) {
        return !requiresFullScreenIntentAccess(sdk) || canUseFullScreenIntent;
    }

    static boolean hasOutgoingSmsPrerequisites(boolean sendSmsGranted, boolean receiveSmsGranted) {
        return sendSmsGranted && receiveSmsGranted;
    }
}
