package com.airsim.remote;

/**
 * Pure-Java window-size policy for foldables, tablets and split-screen.
 *
 * Layout decisions use the current window width in dp instead of device names
 * or fixed screen resolutions, so unfolding, folding and resizing keep the same
 * screen readable. Kept Android-free so the breakpoints can be tested on JVM.
 */
public final class AdaptiveLayout {
    public static final int EXPANDED_MIN_WIDTH_DP = 600;
    /** Side navigation is reserved for tablets/very wide windows; foldables keep full width for two panes. */
    public static final int NAV_RAIL_MIN_WIDTH_DP = 1000;
    public static final int NAV_RAIL_WIDTH_DP = 88;
    public static final int MAIN_CONTENT_MAX_DP = 760;
    public static final int FORM_CONTENT_MAX_DP = 640;
    public static final int CONVERSATION_MAX_DP = 760;
    public static final int CALL_MAX_DP = 760;
    public static final int CALL_SIDE_PADDING_DP = 24;
    public static final int MIN_SIDE_PADDING_DP = 16;
    public static final int KEYPAD_MIN_KEY_DP = 52;
    public static final int KEYPAD_MAX_KEY_DP = 88;
    public static final int KEYPAD_GAP_DP = 20;

    private AdaptiveLayout() {}

    /** Expanded windows use two-pane content layouts. */
    public static boolean isExpanded(int widthDp) {
        return widthDp >= EXPANDED_MIN_WIDTH_DP;
    }

    /** Only very wide windows trade width for a persistent side navigation rail. */
    public static boolean useSideRail(int widthDp) {
        return widthDp >= NAV_RAIL_MIN_WIDTH_DP;
    }

    /** Horizontal padding that keeps content inside maxWidthDp and centered. */
    public static int sidePaddingDp(int widthDp, int maxContentDp) {
        if (maxContentDp <= 0) return MIN_SIDE_PADDING_DP;
        int side = Math.max(0, widthDp - maxContentDp + 1) / 2;
        return Math.max(MIN_SIDE_PADDING_DP, side);
    }

    /** MainActivity content sits beside the navigation rail only on very wide windows. */
    public static int mainSidePaddingDp(int widthDp) {
        int available = useSideRail(widthDp)
                ? Math.max(0, widthDp - NAV_RAIL_WIDTH_DP) : widthDp;
        return Math.max(18, sidePaddingDp(available, MAIN_CONTENT_MAX_DP));
    }

    /** Wide call surfaces show caller information and controls side by side. */
    public static boolean twoPaneCall(int widthDp) {
        return isExpanded(widthDp);
    }

    /** SMS bubbles grow with the window but stay readable on the inner screen. */
    public static int bubbleMaxWidthDp(int widthDp) {
        return Math.max(220, Math.min(520, widthDp - 112));
    }

    /**
     * DTMF key width that fits three columns in the current call pane without
     * overflowing narrow cover screens or half-folded split windows.
     */
    public static int keypadKeyWidthDp(int widthDp, boolean twoPane) {
        int side = Math.max(CALL_SIDE_PADDING_DP,
                sidePaddingDp(widthDp, CALL_MAX_DP));
        int available = Math.max(0, widthDp - side * 2);
        if (twoPane) {
            available = Math.max(0, (available - KEYPAD_GAP_DP) / 2);
        }
        int perKey = (available - 18) / 3;
        return Math.max(KEYPAD_MIN_KEY_DP, Math.min(KEYPAD_MAX_KEY_DP, perKey));
    }
}
