package cn.paperfly.workbench;

import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.*;

public class PlatformCapabilitiesTest {
    @Test public void android10UsesIsolatedFallbacksWithoutWeakeningAndroid11Plus() {
        assertFalse(PlatformCapabilities.supportsWindowTransactions(29));
        assertFalse(PlatformCapabilities.supportsWirelessPairing(29));
        assertTrue(PlatformCapabilities.usesLegacyStackApi(29));
        assertFalse(PlatformCapabilities.requiresStackToken(29));
        assertTrue(PlatformCapabilities.usesLegacyImeBooleanPolicy(29));
        assertTrue(PlatformCapabilities.usesLegacyFullscreenSurfaceReattach(29));
        assertFalse(PlatformCapabilities.supportsRailPause(29));
        assertTrue(PlatformCapabilities.usesLegacyForcedCleanup(29));
        assertFalse(PlatformCapabilities.isRailActivityEditable(false, 29));
        assertFalse(PlatformCapabilities.isRailActivityEditable(true, 29));
        assertFalse(PlatformCapabilities.supportsProviderAttributionTag(29));
    }

    @Test public void android11PreservesAllExistingContracts() {
        assertTrue(PlatformCapabilities.supportsWindowTransactions(30));
        assertTrue(PlatformCapabilities.supportsWirelessPairing(30));
        assertTrue(PlatformCapabilities.usesLegacyStackApi(30));
        assertTrue(PlatformCapabilities.requiresStackToken(30));
        assertTrue(PlatformCapabilities.usesLegacyImeBooleanPolicy(30));
        assertTrue(PlatformCapabilities.usesLegacyFullscreenSurfaceReattach(30));
        assertTrue(PlatformCapabilities.supportsRailPause(30));
        assertFalse(PlatformCapabilities.usesLegacyForcedCleanup(30));
        assertTrue(PlatformCapabilities.isRailActivityEditable(false, 30));
        assertFalse(PlatformCapabilities.isRailActivityEditable(true, 30));
        assertTrue(PlatformCapabilities.supportsProviderAttributionTag(30));
    }

    @Test public void android12Through17KeepModernPathsUnchanged() {
        for (int sdk : new int[]{31, 33, 34, 35, 36, 37}) {
            assertTrue("sdk=" + sdk, PlatformCapabilities.supportsWindowTransactions(sdk));
            assertTrue("sdk=" + sdk, PlatformCapabilities.supportsWirelessPairing(sdk));
            assertFalse("sdk=" + sdk, PlatformCapabilities.usesLegacyStackApi(sdk));
            assertTrue("sdk=" + sdk, PlatformCapabilities.requiresStackToken(sdk));
            assertFalse("sdk=" + sdk, PlatformCapabilities.usesLegacyImeBooleanPolicy(sdk));
            assertFalse("sdk=" + sdk, PlatformCapabilities.usesLegacyFullscreenSurfaceReattach(sdk));
            assertTrue("sdk=" + sdk, PlatformCapabilities.supportsRailPause(sdk));
            assertFalse("sdk=" + sdk, PlatformCapabilities.usesLegacyForcedCleanup(sdk));
            assertTrue("sdk=" + sdk, PlatformCapabilities.isRailActivityEditable(false, sdk));
            assertFalse("sdk=" + sdk, PlatformCapabilities.isRailActivityEditable(true, sdk));
            assertTrue("sdk=" + sdk, PlatformCapabilities.supportsProviderAttributionTag(sdk));
        }
    }

    @Test public void legacyImeOcclusionIncludesNavigationBarWhenKeyboardIsVisible() {
        // 3-button nav bar only (112 px), keyboard hidden -> 0 occlusion, not visible.
        assertFalse(PlatformCapabilities.isLegacyImeVisible(112, 112));
        assertEquals(0, PlatformCapabilities.legacyImeBottomOcclusion(112, 112));

        // 3-button nav bar (112 px) + IME (total system inset 600 px) -> full 600 px occlusion.
        assertTrue(PlatformCapabilities.isLegacyImeVisible(600, 112));
        assertEquals(600, PlatformCapabilities.legacyImeBottomOcclusion(600, 112));

        // Gesture/fullscreen (0 stable bottom) + IME (520 px) -> full 520 px occlusion.
        assertTrue(PlatformCapabilities.isLegacyImeVisible(520, 0));
        assertEquals(520, PlatformCapabilities.legacyImeBottomOcclusion(520, 0));

        // Small inset fluctuation within threshold -> treated as hidden.
        assertFalse(PlatformCapabilities.isLegacyImeVisible(160, 112));
        assertEquals(0, PlatformCapabilities.legacyImeBottomOcclusion(160, 112));
    }

    @Test public void legacyCloseRestoresOnlyTheForegroundReplacedByOwnedTasks() {
        Set<Integer> movedTaskIds = Set.of(201, 202);
        assertTrue(PlatformCapabilities.shouldRestoreLegacyForeground(100, 201, movedTaskIds));
        assertFalse(PlatformCapabilities.shouldRestoreLegacyForeground(100, 100, movedTaskIds));
        assertFalse(PlatformCapabilities.shouldRestoreLegacyForeground(100, 300, movedTaskIds));
        assertFalse(PlatformCapabilities.shouldRestoreLegacyForeground(-1, 201, movedTaskIds));
    }

    @Test public void legacyHomeRequiresSuccessfulCloseAndCurrentHostForeground() {
        assertTrue(PlatformCapabilities.shouldLaunchHomeAfterLegacyClose(true, true));
        assertFalse(PlatformCapabilities.shouldLaunchHomeAfterLegacyClose(false, true));
        assertFalse(PlatformCapabilities.shouldLaunchHomeAfterLegacyClose(true, false));
        assertFalse(PlatformCapabilities.shouldLaunchHomeAfterLegacyClose(false, false));
    }

    @Test public void legacyVisibleFrameOcclusionUsesScreenCoordinates() {
        assertEquals(800, PlatformCapabilities.legacyVisibleBottomOcclusion(900, 1700, 868, 820));
        assertEquals(0, PlatformCapabilities.legacyVisibleBottomOcclusion(900, 1700, 1700, 688));
        assertEquals(0, PlatformCapabilities.legacyVisibleBottomOcclusion(900, 1700, 1800, 800));
        assertEquals(800, PlatformCapabilities.legacyVisibleBottomOcclusion(900, 1700, 800, 800));
        assertEquals(0, PlatformCapabilities.legacyVisibleBottomOcclusion(900, 1700, 868, 0));
    }

    @Test public void legacyCloseCompletionIncludesDetachedServiceButNotHandoffFailure() {
        assertTrue(PlatformCapabilities.isLegacyCloseComplete("工作台已退出", false));
        assertTrue(PlatformCapabilities.isLegacyCloseComplete("会话已结束", false));
        assertTrue(PlatformCapabilities.isLegacyCloseComplete(null, true));
        assertFalse(PlatformCapabilities.isLegacyCloseComplete("无法安全交还应用任务，请重试", false));
        assertFalse(PlatformCapabilities.isLegacyCloseComplete(null, false));
    }

    @Test public void legacyMoveAllowsInternalNavigationButRejectsAnotherPackage() {
        assertTrue(PlatformCapabilities.sameLegacyTaskPackage("com.example.app", "com.example.app"));
        assertFalse(PlatformCapabilities.sameLegacyTaskPackage("com.example.app", "com.example.other"));
        assertFalse(PlatformCapabilities.sameLegacyTaskPackage("com.example.app", null));
    }
}
