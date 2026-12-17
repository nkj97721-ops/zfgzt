package cn.paperfly.workbench;

import android.annotation.SuppressLint;
import android.content.Context;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewParent;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/** Draggable Monochrome Silver glass button (default bottom-left) that auto-snaps to left/right screen edge. */
@SuppressLint("ViewConstructor")
final class ParallelDockHandle extends FrameLayout {
    private final Runnable reveal;
    private final int touchSlop;
    private final DecelerateInterpolator decel = new DecelerateInterpolator(1.6f);
    private float downRawX, downRawY, startTx, startTy;
    private boolean dragging, snappedRight;

    ParallelDockHandle(Context context, Runnable reveal) {
        super(context);
        this.reveal = reveal;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setBackground(WorkbenchUi.glass(context, 20));
        setElevation(WorkbenchUi.dp(context, 8));
        setClipToOutline(true);
        setFocusable(true);
        setContentDescription("显示多任务 Dock 与窗口控制");
        setTooltipText("轻点唤出 Dock · 拖动可贴边停靠");
        ImageView icon = WorkbenchUi.icon(context, WorkbenchIcon.Kind.DOCK, WorkbenchUi.INK);
        int iconSize = WorkbenchUi.dp(context, 19);
        addView(icon, new LayoutParams(iconSize, iconSize, Gravity.CENTER));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (changed && !dragging) snapToBounds(false);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            animate().cancel();
            downRawX = event.getRawX();
            downRawY = event.getRawY();
            startTx = getTranslationX();
            startTy = getTranslationY();
            dragging = false;
            animate().scaleX(.92f).scaleY(.92f).setDuration(80).start();
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = event.getRawX() - downRawX;
            float dy = event.getRawY() - downRawY;
            if (!dragging && Math.hypot(dx, dy) >= touchSlop) {
                dragging = true;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                animate().scaleX(1.08f).scaleY(1.08f).setDuration(100).start();
            }
            if (dragging) {
                ViewParent parent = getParent();
                if (parent instanceof View) {
                    View host = (View) parent;
                    int margin = WorkbenchUi.dp(getContext(), 16);
                    float maxTx = Math.max(0f, host.getWidth() - getWidth() - margin * 2f);
                    float minTy = -(Math.max(0f, host.getHeight() - getHeight() - margin * 2f));
                    setTranslationX(Math.max(0f, Math.min(maxTx, startTx + dx)));
                    setTranslationY(Math.max(minTy, Math.min(0f, startTy + dy)));
                }
            }
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean wasDragging = dragging;
            dragging = false;
            if (wasDragging) {
                ViewParent parent = getParent();
                if (parent instanceof View) {
                    View host = (View) parent;
                    float centerX = getLeft() + getTranslationX() + getWidth() / 2f;
                    snappedRight = centerX > host.getWidth() / 2f;
                }
                snapToBounds(true);
            } else {
                animate().scaleX(1f).scaleY(1f).setDuration(110).start();
                if (action == MotionEvent.ACTION_UP) {
                    performClick();
                    reveal.run();
                }
            }
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    private void snapToBounds(boolean animateMove) {
        ViewParent parent = getParent();
        if (!(parent instanceof View)) return;
        View host = (View) parent;
        if (host.getWidth() == 0 || host.getHeight() == 0 || getWidth() == 0) return;
        int margin = WorkbenchUi.dp(getContext(), 16);
        float maxTx = Math.max(0f, host.getWidth() - getWidth() - margin * 2f);
        float minTy = -(Math.max(0f, host.getHeight() - getHeight() - margin * 2f));
        float targetTx = snappedRight ? maxTx : 0f;
        float targetTy = Math.max(minTy, Math.min(0f, getTranslationY()));
        if (animateMove) {
            animate().translationX(targetTx).translationY(targetTy).scaleX(1f).scaleY(1f)
                    .setDuration(220).setInterpolator(decel).start();
        } else {
            setTranslationX(targetTx);
            setTranslationY(targetTy);
            setScaleX(1f);
            setScaleY(1f);
        }
    }
}
