package cn.paperfly.workbench;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** Compact three-dot menu handle at the top of the main area, below the top rail if present. */
@SuppressLint("ViewConstructor")
final class TopRailHandle extends FrameLayout {
    static final int TOUCH_WIDTH_DP = 68;
    static final int TOUCH_HEIGHT_DP = 28;
    private static final int PILL_WIDTH_DP = 40;
    private static final int PILL_HEIGHT_DP = 16;
    private static final int DOT_DP = 4;
    private static final int DOT_GAP_DP = 4;

    TopRailHandle(Context c, Runnable openMenu) {
        super(c);
        setFocusable(true);
        setClickable(true);
        setContentDescription(c.getString(R.string.stage_menu_description));
        setTooltipText(c.getString(R.string.stage_menu_description));
        setOnClickListener(v -> openMenu.run());

        LinearLayout pill = new LinearLayout(c);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        GradientDrawable bg = WorkbenchUi.shape(c, 0x5216181d, 999);
        bg.setStroke(Math.max(1, dp(c, .5f)), 0x26ffffff);
        pill.setBackground(bg);

        int dotSize = dp(c, DOT_DP);
        int gap = dp(c, DOT_GAP_DP);
        for (int i = 0; i < 3; i++) {
            View dot = new View(c);
            dot.setBackground(WorkbenchUi.shape(c, 0xd8ffffff, 999));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dotSize, dotSize);
            if (i > 0) lp.leftMargin = gap;
            pill.addView(dot, lp);
        }
        addView(pill, new LayoutParams(dp(c, PILL_WIDTH_DP), dp(c, PILL_HEIGHT_DP), Gravity.CENTER));
    }

    void appName(String name) {
        setContentDescription(getContext().getString(R.string.stage_menu_current_app, name));
        setTooltipText(getContext().getString(R.string.stage_menu_tooltip, name));
    }

    private static int dp(Context c, float value) {
        return WorkbenchUi.dp(c, value);
    }
}
