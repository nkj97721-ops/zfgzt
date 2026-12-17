package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public final class SecureWindowPolicyTest {
    private static final int NOT_VISIBLE = 0x2;
    private static final int SENSITIVE = 0x40000;

    @Test public void classifiesFlagSecureAppAndSubWindowsOnVirtualDisplay() {
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 1, 1f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 1000, 1f, 600, 400, NOT_VISIBLE, SENSITIVE));
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 2038, 1f, 600, 400, NOT_VISIBLE, SENSITIVE));
    }

    @Test public void classifiesSensitiveForPrivacyWithoutFlagSecure() {
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, SecureWindowPolicy.classifyWindow(
                15, SENSITIVE, 0, 2, 1f, 800, 1200, NOT_VISIBLE, SENSITIVE));
    }

    @Test public void classifiesSecureImeDistinctlyAndMergesWithAppWindowPrecedence() {
        int ime = SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 2011, 1f, 1080, 700, NOT_VISIBLE, SENSITIVE);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, ime);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME,
                SecureWindowPolicy.mergeKind(SecureWindowPolicy.KIND_NONE, ime));
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW,
                SecureWindowPolicy.mergeKind(ime, SecureWindowPolicy.KIND_APP_WINDOW));
    }

    @Test public void ignoresDisplayZeroInvisibleZeroSizedOrSystemChromeLayers() {
        // Physical display 0
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                0, 0, SecureWindowPolicy.FLAG_SECURE, 1, 1f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
        // Invisible via InputConfig.NOT_VISIBLE
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, NOT_VISIBLE, SecureWindowPolicy.FLAG_SECURE, 1, 1f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
        // Zero alpha
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 1, 0f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
        // Empty frame
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 1, 1f, 0, 1920, NOT_VISIBLE, SENSITIVE));
        // Unprotected window
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, 0, 0x81810120, 1, 1f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
        // Internal/system chrome window types (0, 2000 status bar, 2015 secure overlay, 2022 input sink)
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 0, 1f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 2000, 1f, 1080, 100, NOT_VISIBLE, SENSITIVE));
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 2015, 1f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
        assertEquals(SecureWindowPolicy.KIND_NONE, SecureWindowPolicy.classifyWindow(
                12, 0, SecureWindowPolicy.FLAG_SECURE, 2022, 1f, 1080, 1920, NOT_VISIBLE, SENSITIVE));
    }

    @Test public void trackerSuppressesUntilLeavingSecurePageOrNavigatingToNewActivity() {
        SecureWindowPolicy.Tracker tracker = new SecureWindowPolicy.Tracker();
        assertFalse(tracker.shouldShow());

        tracker.observe(SecureWindowPolicy.KIND_APP_WINDOW, "com.dragon.read/.VerifyCodeActivity");
        assertTrue(tracker.shouldShow());
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, tracker.kind());

        tracker.dismiss();
        assertFalse(tracker.shouldShow());

        // Same protected activity stays suppressed
        tracker.observe(SecureWindowPolicy.KIND_APP_WINDOW, "com.dragon.read/.VerifyCodeActivity");
        assertFalse(tracker.shouldShow());

        // Navigating to a different protected activity re-arms prompt
        tracker.observe(SecureWindowPolicy.KIND_APP_WINDOW, "com.dragon.read/.PayPasswordActivity");
        assertTrue(tracker.shouldShow());

        // Dismiss again, then leave protected page and come back to the same activity -> re-arms
        tracker.dismiss();
        assertFalse(tracker.shouldShow());
        tracker.observe(SecureWindowPolicy.KIND_NONE, "com.dragon.read/.MainActivity");
        assertFalse(tracker.shouldShow());
        tracker.observe(SecureWindowPolicy.KIND_APP_WINDOW, "com.dragon.read/.PayPasswordActivity");
        assertTrue(tracker.shouldShow());
    }

    @Test public void trackerClearsStateOnHandoffAndReclaim() {
        SecureWindowPolicy.Tracker tracker = new SecureWindowPolicy.Tracker();
        tracker.observe(SecureWindowPolicy.KIND_SECURE_IME, "com.dragon.read/.VerifyCodeActivity");
        assertTrue(tracker.shouldShow());

        tracker.onHandoffTriggered();
        assertFalse(tracker.shouldShow());
        assertEquals(SecureWindowPolicy.KIND_NONE, tracker.kind());

        tracker.observe(SecureWindowPolicy.KIND_APP_WINDOW, "com.dragon.read/.VerifyCodeActivity");
        tracker.dismiss();
        tracker.onReclaimed();
        assertFalse(tracker.shouldShow());

        // If user returns before finishing verification, fresh probe shows prompt again
        tracker.observe(SecureWindowPolicy.KIND_APP_WINDOW, "com.dragon.read/.VerifyCodeActivity");
        assertTrue(tracker.shouldShow());
    }
}
