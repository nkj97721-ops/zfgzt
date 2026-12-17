package cn.paperfly.workbench;

/** Suppresses redundant cross-process focus IPCs during rapid touch streams on an already focused display. */
final class InputFocusGate {
    private int focusedDisplay = -1;

    boolean shouldRequestFocusOnTouch(int displayId) {
        return displayId <= 0 || focusedDisplay != displayId;
    }

    void recordFocusRequested(int displayId) {
        focusedDisplay = displayId >= 0 ? displayId : -1;
    }

    void invalidate() {
        focusedDisplay = -1;
    }

    int currentDisplay() {
        return focusedDisplay;
    }
}
