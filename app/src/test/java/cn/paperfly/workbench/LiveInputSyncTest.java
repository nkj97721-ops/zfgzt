package cn.paperfly.workbench;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class LiveInputSyncTest {
    public static final class FlagWindowManager {
        final List<String> calls = new ArrayList<>();

        public void syncInputTransactions(boolean waitForAnimations) {
            calls.add("flag:" + waitForAnimations);
        }

        public void syncInputTransactions() {
            calls.add("noarg");
        }
    }

    public static final class LegacyWindowManager {
        final List<String> calls = new ArrayList<>();

        public void syncInputTransactions() {
            calls.add("noarg");
        }
    }

    public static final class DeniedWindowManager {
        int attempts;

        public void syncInputTransactions(boolean waitForAnimations) {
            attempts++;
            throw new SecurityException("denied");
        }
    }

    public static final class TransientFailureWindowManager {
        int attempts;

        public void syncInputTransactions(boolean waitForAnimations) {
            attempts++;
            if (attempts == 1) throw new IllegalStateException("transient");
        }
    }

    @Test public void prefersWaitForAnimationsTrueOverload() {
        LiveInputSync sync = new LiveInputSync();
        FlagWindowManager wm = new FlagWindowManager();
        assertTrue(sync.sync(wm));
        assertTrue(sync.sync(wm));
        assertEquals(List.of("flag:true", "flag:true"), wm.calls);
    }

    @Test public void fallsBackToNoArgOverloadWhenFlagOverloadAbsent() {
        LiveInputSync sync = new LiveInputSync();
        LegacyWindowManager wm = new LegacyWindowManager();
        assertTrue(sync.sync(wm));
        assertEquals(List.of("noarg"), wm.calls);
    }

    @Test public void disablesAfterSecurityException() {
        LiveInputSync sync = new LiveInputSync();
        DeniedWindowManager wm = new DeniedWindowManager();
        assertFalse(sync.sync(wm));
        assertFalse(sync.sync(wm));
        assertEquals(1, wm.attempts);
    }

    @Test public void retriesAfterTransientFailure() {
        LiveInputSync sync = new LiveInputSync();
        TransientFailureWindowManager wm = new TransientFailureWindowManager();
        assertFalse(sync.sync(wm));
        assertTrue(sync.sync(wm));
        assertEquals(2, wm.attempts);
    }

    @Test public void handlesNullAndUnsupportedWindowManager() {
        LiveInputSync sync = new LiveInputSync();
        assertFalse(sync.sync(null));
        assertFalse(sync.sync(new Object()));
    }
}
