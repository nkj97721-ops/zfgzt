package cn.paperfly.workbench;

import java.util.Objects;

/**
 * Pure-Java classification and prompt state machine for FLAG_SECURE / privacy-protected
 * windows rendered black on non-secure workbench virtual displays.
 */
final class SecureWindowPolicy {
    static final int FLAG_SECURE = 0x00002000;

    static final int KIND_NONE = 0;
    static final int KIND_APP_WINDOW = 1;
    static final int KIND_SECURE_IME = 2;

    static final int TYPE_FIRST_APPLICATION_WINDOW = 1;
    static final int TYPE_LAST_APPLICATION_WINDOW = 99;
    static final int TYPE_FIRST_SUB_WINDOW = 1000;
    static final int TYPE_LAST_SUB_WINDOW = 1999;
    static final int TYPE_PHONE = 2002;
    static final int TYPE_SYSTEM_ALERT = 2003;
    static final int TYPE_TOAST = 2005;
    static final int TYPE_SYSTEM_DIALOG = 2008;
    static final int TYPE_INPUT_METHOD = 2011;
    static final int TYPE_INPUT_METHOD_DIALOG = 2012;
    static final int TYPE_APPLICATION_OVERLAY = 2038;

    private SecureWindowPolicy() {}

    /**
     * Classify a single window handle reported by SurfaceFlinger on an owned non-secure
     * virtual display. Returns {@link #KIND_NONE} for Display 0, invisible/zero-sized windows,
     * internal SurfaceFlinger/system chrome layers, or unprotected windows.
     */
    static int classifyWindow(int displayId, int inputConfig, int layoutParamsFlags,
                              int layoutParamsType, float alpha, int frameWidth, int frameHeight,
                              int notVisibleFlag, int sensitiveForPrivacyFlag) {
        if (displayId <= 0) return KIND_NONE;
        if (notVisibleFlag != 0 && (inputConfig & notVisibleFlag) != 0) return KIND_NONE;
        if (alpha <= 0f) return KIND_NONE;
        if (frameWidth <= 0 || frameHeight <= 0) return KIND_NONE;
        boolean protectedWindow = (layoutParamsFlags & FLAG_SECURE) != 0
                || (sensitiveForPrivacyFlag != 0 && (inputConfig & sensitiveForPrivacyFlag) != 0);
        if (!protectedWindow) return KIND_NONE;
        if (isImeWindowType(layoutParamsType)) return KIND_SECURE_IME;
        if (isProtectedAppWindowType(layoutParamsType)) return KIND_APP_WINDOW;
        return KIND_NONE;
    }

    /** Combine multiple window classifications on the same display; app window takes precedence over IME. */
    static int mergeKind(int current, int incoming) {
        if (current == KIND_APP_WINDOW || incoming == KIND_APP_WINDOW) return KIND_APP_WINDOW;
        if (current == KIND_SECURE_IME || incoming == KIND_SECURE_IME) return KIND_SECURE_IME;
        return KIND_NONE;
    }

    static boolean isProtected(int kind) {
        return kind == KIND_APP_WINDOW || kind == KIND_SECURE_IME;
    }

    static boolean isImeWindowType(int type) {
        return type == TYPE_INPUT_METHOD || type == TYPE_INPUT_METHOD_DIALOG;
    }

    static boolean isProtectedAppWindowType(int type) {
        if (type >= TYPE_FIRST_APPLICATION_WINDOW && type <= TYPE_LAST_APPLICATION_WINDOW) return true;
        if (type >= TYPE_FIRST_SUB_WINDOW && type <= TYPE_LAST_SUB_WINDOW) return true;
        return type == TYPE_PHONE
                || type == TYPE_SYSTEM_ALERT
                || type == TYPE_TOAST
                || type == TYPE_SYSTEM_DIALOG
                || type == TYPE_APPLICATION_OVERLAY;
    }

    /**
     * Per-window banner state tracker. Remembers user dismissal for the current protected
     * screen/activity, and re-arms automatically once the window leaves the protected state,
     * navigates to another activity, or returns from a physical-display handoff.
     */
    static final class Tracker {
        private int kind = KIND_NONE;
        private String component = "";
        private boolean dismissed;
        private String dismissedComponent = "";

        void observe(int observedKind, String observedComponent) {
            int normalizedKind = isProtected(observedKind) ? observedKind : KIND_NONE;
            String normalizedComponent = observedComponent == null ? "" : observedComponent;
            if (normalizedKind == KIND_NONE) {
                kind = KIND_NONE;
                component = normalizedComponent;
                dismissed = false;
                dismissedComponent = "";
                return;
            }
            if (dismissed && !normalizedComponent.isEmpty() && !dismissedComponent.isEmpty()
                    && !Objects.equals(normalizedComponent, dismissedComponent)) {
                dismissed = false;
                dismissedComponent = "";
            }
            kind = normalizedKind;
            component = normalizedComponent;
        }

        void dismiss() {
            if (!isProtected(kind)) return;
            dismissed = true;
            dismissedComponent = component;
        }

        void onHandoffTriggered() {
            kind = KIND_NONE;
            dismissed = false;
            dismissedComponent = "";
        }

        void onReclaimed() {
            kind = KIND_NONE;
            dismissed = false;
            dismissedComponent = "";
        }

        void reset() {
            kind = KIND_NONE;
            component = "";
            dismissed = false;
            dismissedComponent = "";
        }

        int kind() {
            return kind;
        }

        boolean shouldShow() {
            return isProtected(kind) && !dismissed;
        }
    }
}
