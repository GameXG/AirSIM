package com.airsim.remote;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Small native-view design system for the remote client. */
public final class Ui {
    public static final int BG = Color.rgb(7, 14, 24);
    public static final int SURFACE = Color.rgb(16, 27, 41);
    public static final int SURFACE_HIGH = Color.rgb(22, 36, 52);
    public static final int BORDER = Color.rgb(40, 57, 75);
    public static final int TEXT = Color.rgb(244, 248, 252);
    public static final int MUTED = Color.rgb(157, 175, 194);
    public static final int ACCENT = Color.rgb(52, 227, 165);
    public static final int BLUE = Color.rgb(76, 141, 255);
    public static final int WARNING = Color.rgb(255, 190, 92);
    public static final int DANGER = Color.rgb(255, 105, 112);

    private Ui() {}

    public static int dp(Context context, int value) {
        return Math.round(context.getResources().getDisplayMetrics().density * value);
    }

    /** Current app window width directly from Android's configuration. */
    public static int windowWidthDp(Context context) {
        int width = context.getResources().getConfiguration().screenWidthDp;
        if (width > 0) return width;
        return Math.round(context.getResources().getDisplayMetrics().widthPixels
                / context.getResources().getDisplayMetrics().density);
    }

    public static boolean isExpanded(Context context) {
        return AdaptiveLayout.isExpanded(windowWidthDp(context));
    }

    public static boolean useSideRail(Context context) {
        return AdaptiveLayout.useSideRail(windowWidthDp(context));
    }

    public static GradientDrawable rounded(int fill, int radiusDp, int stroke, int strokeDp,
                                           Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(context, radiusDp));
        if (strokeDp > 0) drawable.setStroke(dp(context, strokeDp), stroke);
        return drawable;
    }

    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(context, 16), dp(context, 15), dp(context, 16), dp(context, 15));
        card.setBackground(rounded(SURFACE, 20, 0, 0, context));
        return card;
    }

    /** Form/detail page centered at a readable width on fold inner screens. */
    public static LinearLayout pageRoot(Context context) {
        return pageRoot(context, AdaptiveLayout.FORM_CONTENT_MAX_DP, false);
    }

    /** MainActivity page, leaving room for a side navigation rail when expanded. */
    public static LinearLayout mainPageRoot(Context context) {
        return pageRoot(context, AdaptiveLayout.MAIN_CONTENT_MAX_DP, true);
    }

    public static LinearLayout pageRoot(Context context, int maxContentDp, boolean withRail) {
        int width = windowWidthDp(context);
        if (withRail && AdaptiveLayout.useSideRail(width)) {
            width = Math.max(0, width - AdaptiveLayout.NAV_RAIL_WIDTH_DP);
        }
        int side = Math.max(18,
                AdaptiveLayout.sidePaddingDp(width, maxContentDp));
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(context, side), dp(context, 16), dp(context, side),
                dp(context, 28));
        return root;
    }

    public static ScrollView scroll(Context context, View content) {
        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    public static TextView label(Context context, String text, float size, int color, int gravity) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setGravity(gravity);
        view.setLineSpacing(dp(context, 3), 1f);
        return view;
    }

    public static TextView title(Context context, String text) {
        TextView view = label(context, text, 28, TEXT, Gravity.START);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        return view;
    }

    public static TextView overline(Context context, String text) {
        TextView view = label(context, text, 11, MUTED, Gravity.START);
        view.setLetterSpacing(0.08f);
        return view;
    }

    public static TextView sectionTitle(Context context, String text) {
        TextView view = label(context, text, 14, MUTED, Gravity.START);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(dp(context, 2), 0, 0, 0);
        return view;
    }

    public static TextView description(Context context, String text) {
        return label(context, text, 12, MUTED, Gravity.START);
    }

    public static TextView primaryButton(Context context, String text, int color) {
        TextView view = label(context, text, 15, Color.WHITE, Gravity.CENTER);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setPadding(dp(context, 16), dp(context, 13), dp(context, 16), dp(context, 13));
        view.setBackground(rounded(color, 16, 0, 0, context));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    public static TextView secondaryButton(Context context, String text) {
        TextView view = label(context, text, 14, TEXT, Gravity.CENTER);
        view.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        view.setBackground(rounded(SURFACE_HIGH, 15, BORDER, 1, context));
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    public static TextView dangerButton(Context context, String text) {
        TextView view = secondaryButton(context, text);
        view.setTextColor(DANGER);
        return view;
    }

    public static EditText input(Context context, String hint, int inputType) {
        EditText view = new EditText(context);
        view.setHint(hint);
        view.setTextColor(TEXT);
        view.setHintTextColor(MUTED);
        view.setTextSize(16);
        view.setInputType(inputType);
        view.setSingleLine(true);
        view.setPadding(dp(context, 14), dp(context, 12), dp(context, 14), dp(context, 12));
        view.setBackground(rounded(SURFACE_HIGH, 14, BORDER, 1, context));
        return view;
    }

    public static LinearLayout row(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    public static View dot(Context context, int color) {
        View dot = new View(context);
        dot.setBackground(rounded(color, 7, 0, 0, context));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                dp(context, 10), dp(context, 10));
        params.rightMargin = dp(context, 8);
        dot.setLayoutParams(params);
        return dot;
    }

    public static LinearLayout.LayoutParams top(Context context, int topDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(context, topDp);
        return params;
    }

    public static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
    }

    public static LinearLayout.LayoutParams weightEnd(Context context) {
        LinearLayout.LayoutParams params = weight();
        params.rightMargin = dp(context, 5);
        return params;
    }

    public static LinearLayout.LayoutParams weightStart(Context context) {
        LinearLayout.LayoutParams params = weight();
        params.leftMargin = dp(context, 5);
        return params;
    }

    public interface SystemBarInsetsListener {
        void onInsets(Insets bars, Insets ime);
    }

    public static void applySystemBars(Activity activity, View root) {
        applySystemBars(activity, root, null);
    }

    public static void applySystemBars(Activity activity, View root,
                                       SystemBarInsetsListener listener) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            activity.getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                // Include display cutouts so landscape foldables and cover
                // screens do not put controls under a camera cutout.
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout());
                Insets ime = insets.getInsets(WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, Math.max(bars.bottom, ime.bottom));
                if (listener != null) listener.onInsets(bars, ime);
                return insets;
            });
        }
    }

    public static void styleScrollbar(ScrollView scroll) {
        scroll.setVerticalScrollBarEnabled(false);
    }

    public static void tintClicks(View view, int color) {
        if (view instanceof TextView) {
            ((TextView) view).setTextColor(color);
        }
    }

    public static void setClickableBackground(View view, int fill, int radius, int stroke,
                                               Context context) {
        view.setBackground(rounded(fill, radius, stroke, stroke == 0 ? 0 : 1, context));
        view.setClickable(true);
        view.setFocusable(true);
    }

    public static ColorStateList stateList(int color) {
        return ColorStateList.valueOf(color);
    }
}
