package cn.paperfly.workbench;

/**
 * Pure-Java guardrails for detecting and recovering owned virtual displays left empty
 * after a resize/rotation (for example when an app kills itself on density change)
 * or when the user focuses an empty card.
 */
final class EmptyDisplayRecovery {
    static final long[] POST_RESIZE_CHECK_DELAYS_MS = {450L, 1100L};
    static final long FOCUS_RECOVERY_COOLDOWN_MS = 2000L;

    private EmptyDisplayRecovery() {}

    static final class State {
        private int resizeEpoch;
        private int recoveredResizeEpoch;
        private long lastRecoveryAtMs;
        private boolean hasRecovered;
        private boolean recoveryInFlight;

        int onResizeCompleted(boolean changed) {
            if (!changed) return -1;
            return ++resizeEpoch;
        }

        boolean canCheckResize(int expectedEpoch) {
            return !recoveryInFlight
                    && expectedEpoch > 0
                    && expectedEpoch == resizeEpoch
                    && recoveredResizeEpoch < expectedEpoch;
        }

        boolean tryBeginResizeRecovery(int expectedEpoch, long nowMs) {
            if (!canCheckResize(expectedEpoch)) return false;
            recoveryInFlight = true;
            recoveredResizeEpoch = expectedEpoch;
            lastRecoveryAtMs = nowMs;
            hasRecovered = true;
            return true;
        }

        boolean tryBeginFocusRecovery(long nowMs) {
            if (recoveryInFlight) return false;
            if (hasRecovered && nowMs - lastRecoveryAtMs < FOCUS_RECOVERY_COOLDOWN_MS) return false;
            recoveryInFlight = true;
            lastRecoveryAtMs = nowMs;
            hasRecovered = true;
            return true;
        }

        void finishRecovery() {
            recoveryInFlight = false;
        }
    }
}
