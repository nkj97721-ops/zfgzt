package cn.paperfly.workbench.activation;

import org.junit.Test;

import static cn.paperfly.workbench.activation.RootActivationPolicy.Result.*;
import static org.junit.Assert.*;

public final class RootActivationPolicyTest {
    @Test public void rootVirtualDisplayNeedsAndroid14AndPrimaryUser() {
        assertFalse(RootActivationPolicy.supported(33, true));
        assertTrue(RootActivationPolicy.supported(34, true));
        assertTrue(RootActivationPolicy.supported(37, true));
        assertFalse(RootActivationPolicy.supported(37, false));
    }

    @Test public void automaticLaunchRequiresPriorVerifiedRootAndEnabledPreference() {
        RootActivationPolicy policy = new RootActivationPolicy();
        assertFalse(policy.canStartAutomatically(true, false, false));
        assertFalse(policy.canStartAutomatically(false, true, false));
        assertFalse(policy.canStartAutomatically(true, true, true));
        assertTrue(policy.canStartAutomatically(true, true, false));
    }

    @Test public void oneAutomaticAttemptPerAppProcess() {
        RootActivationPolicy policy = new RootActivationPolicy();
        assertTrue(policy.canStartAutomatically(true, true, false));
        policy.automaticStarted();
        assertFalse(policy.canStartAutomatically(true, true, false));
        assertTrue(new RootActivationPolicy().canStartAutomatically(true, true, false));
    }

    @Test public void bootstrapDistinguishesWrongUidAndLaunchFailureFromManagerFailure() {
        assertNull(RootActivationPolicy.launchFailure(0));
        assertEquals(NOT_ROOT, RootActivationPolicy.launchFailure(41));
        assertEquals(START_FAILED, RootActivationPolicy.launchFailure(42));
        assertEquals(AUTHORIZATION_FAILED, RootActivationPolicy.launchFailure(1));
    }

    @Test public void activationSlotRejectsConcurrentLaunchUntilReleased() {
        assertTrue(ActivationAttempt.acquire());
        try {
            assertFalse(ActivationAttempt.acquire());
        } finally {
            ActivationAttempt.release();
        }
        assertTrue(ActivationAttempt.acquire());
        ActivationAttempt.release();
    }
}
