package cn.paperfly.workbench;

import org.junit.Test;

import static org.junit.Assert.*;

public class EmptyDisplayRecoveryTest {
    @Test public void resizeRecoveryRunsAtMostOncePerEpochAndStaleChecksAreIgnored() {
        EmptyDisplayRecovery.State state = new EmptyDisplayRecovery.State();
        assertEquals(-1, state.onResizeCompleted(false));
        assertFalse(state.canCheckResize(0));

        int epoch1 = state.onResizeCompleted(true);
        assertEquals(1, epoch1);
        assertTrue(state.canCheckResize(epoch1));

        // While a recovery is in flight, no second resize or focus recovery may start.
        assertTrue(state.tryBeginResizeRecovery(epoch1, 1000L));
        assertFalse(state.canCheckResize(epoch1));
        assertFalse(state.tryBeginResizeRecovery(epoch1, 1100L));
        assertFalse(state.tryBeginFocusRecovery(5000L));

        // After finishing recovery for epoch 1, follow-up checks for epoch 1 must be skipped.
        state.finishRecovery();
        assertFalse(state.canCheckResize(epoch1));
        assertFalse(state.tryBeginResizeRecovery(epoch1, 2000L));

        // A new resize starts epoch 2; stale epoch 1 remains ignored, epoch 2 is eligible.
        int epoch2 = state.onResizeCompleted(true);
        assertEquals(2, epoch2);
        assertFalse(state.canCheckResize(epoch1));
        assertTrue(state.canCheckResize(epoch2));
        assertTrue(state.tryBeginResizeRecovery(epoch2, 2500L));
        state.finishRecovery();
    }

    @Test public void focusRecoveryRespectsCooldownAndInFlightGuard() {
        EmptyDisplayRecovery.State state = new EmptyDisplayRecovery.State();
        assertTrue(state.tryBeginFocusRecovery(100L));
        assertFalse(state.tryBeginFocusRecovery(5000L));
        state.finishRecovery();

        assertFalse(state.tryBeginFocusRecovery(100L + EmptyDisplayRecovery.FOCUS_RECOVERY_COOLDOWN_MS - 1));
        assertTrue(state.tryBeginFocusRecovery(100L + EmptyDisplayRecovery.FOCUS_RECOVERY_COOLDOWN_MS));
        state.finishRecovery();
    }
}
