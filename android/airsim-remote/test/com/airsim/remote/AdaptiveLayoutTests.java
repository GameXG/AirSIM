package com.airsim.remote;

/** Foldable, tablet and split-window layout breakpoints. */
public final class AdaptiveLayoutTests {
    public static void main(String[] args) {
        check(!AdaptiveLayout.isExpanded(320), "cover screen is compact");
        check(!AdaptiveLayout.isExpanded(599), "below 600dp stays compact");
        check(AdaptiveLayout.isExpanded(600), "600dp is expanded");
        check(AdaptiveLayout.isExpanded(840), "unfolded inner screen is expanded");
        check(!AdaptiveLayout.useSideRail(599), "compact windows use bottom navigation");
        check(AdaptiveLayout.useSideRail(600), "expanded foldable keeps the left menu rail");
        check(AdaptiveLayout.useSideRail(840),
                "unfolded inner screen keeps the left menu rail beside two panes");
        check(AdaptiveLayout.useSideRail(1000), "tablet width uses the side rail");

        int compactSide = AdaptiveLayout.sidePaddingDp(360, 760);
        check(compactSide >= 16, "compact padding keeps content off edges");
        int wideSide = AdaptiveLayout.sidePaddingDp(1200, AdaptiveLayout.MAIN_CONTENT_MAX_DP);
        check(1200 - wideSide * 2 == AdaptiveLayout.MAIN_CONTENT_MAX_DP,
                "wide content is centered at the maximum width");
        int mainWideSide = AdaptiveLayout.mainSidePaddingDp(1200);
        int mainAvailable = 1200 - AdaptiveLayout.NAV_RAIL_WIDTH_DP;
        check(mainAvailable - mainWideSide * 2
                        == AdaptiveLayout.MAIN_CONTENT_MAX_DP,
                "main content width accounts for the navigation rail");
        check(AdaptiveLayout.mainSidePaddingDp(700) >= 18,
                "fold inner screen keeps normal padding beside the rail");
        check(AdaptiveLayout.mainSidePaddingDp(600) >= 18,
                "600dp expanded main content still has side padding beside the rail");

        check(AdaptiveLayout.twoPaneCall(600), "call screen uses two panes when wide");
        check(!AdaptiveLayout.twoPaneCall(599), "call screen stays single column when narrow");

        int compactBubble = AdaptiveLayout.bubbleMaxWidthDp(360);
        int foldedBubble = AdaptiveLayout.bubbleMaxWidthDp(700);
        check(foldedBubble > compactBubble, "bubbles use extra fold inner width");
        check(foldedBubble <= 520, "bubbles stay readable on very wide windows");
        check(compactBubble <= 360 - 32, "compact bubbles fit inside message padding");

        for (int width : new int[]{280, 320, 360, 480, 600, 700, 840, 1200}) {
            boolean twoPane = AdaptiveLayout.twoPaneCall(width);
            int key = AdaptiveLayout.keypadKeyWidthDp(width, twoPane);
            check(key >= AdaptiveLayout.KEYPAD_MIN_KEY_DP
                    && key <= AdaptiveLayout.KEYPAD_MAX_KEY_DP,
                    "keypad key width stays within touch bounds at " + width + "dp");
            int side = Math.max(AdaptiveLayout.CALL_SIDE_PADDING_DP,
                    AdaptiveLayout.sidePaddingDp(width, AdaptiveLayout.CALL_MAX_DP));
            int available = width - side * 2;
            if (twoPane) {
                available = (available - AdaptiveLayout.KEYPAD_GAP_DP) / 2;
            }
            check(key * 3 + 18 <= available,
                    "three keypad columns fit at " + width + "dp");
        }
        System.out.println("AirSIM remote adaptive layout tests passed");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
