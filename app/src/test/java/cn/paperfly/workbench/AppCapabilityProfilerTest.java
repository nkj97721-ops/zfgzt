package cn.paperfly.workbench;

import cn.paperfly.workbench.model.AppDisplayProfile;
import org.junit.Test;

import static org.junit.Assert.*;

public class AppCapabilityProfilerTest {
    @Test public void classifiesManifestAndLargeScreenDeclarationsIntoExpectedTiers() {
        AppCapabilitySignals honorWeChat = new AppCapabilitySignals(
                "com.tencent.mm", "com.tencent.mm/.ui.LauncherUI",
                true, false, true, false, false, 34, 0f);
        assertEquals(AppCapabilityProfiler.Tier.SPECIAL_NATIVE,
                AppCapabilityProfiler.classify("HONOR", "YLP-W00", 35, honorWeChat));
        assertFalse(AppCapabilityProfiler.shouldIgnoreActivitySizeRestrictions(
                "HONOR", "YLP-W00", 36, honorWeChat,
                new AppDisplayProfile(AppDisplayProfile.Mode.FILL, AppDisplayProfile.Scale.STANDARD)));

        AppCapabilitySignals embeddingApp = new AppCapabilitySignals(
                "com.xingin.xhs", "com.xingin.xhs/.index.v2.IndexActivityV2",
                true, false, true, true, false, 34, 0f);
        assertEquals(AppCapabilityProfiler.Tier.UNIVERSAL_ADAPTIVE,
                AppCapabilityProfiler.classify("Xiaomi", "piano", 36, embeddingApp));
        assertTrue(AppCapabilityProfiler.shouldIgnoreActivitySizeRestrictions(
                "Xiaomi", "piano", 36, embeddingApp, AppDisplayProfile.DEFAULT));
        assertFalse(AppCapabilityProfiler.shouldIgnoreActivitySizeRestrictions(
                "Xiaomi", "piano", 35, embeddingApp, AppDisplayProfile.DEFAULT));

        AppCapabilitySignals lockedPhoneApp = new AppCapabilitySignals(
                "com.eg.android.AlipayGphone", "com.eg.android.AlipayGphone/.AlipayLogin",
                true, false, true, false, false, 34, 0f);
        assertEquals(AppCapabilityProfiler.Tier.LOCKED_RESIZABLE,
                AppCapabilityProfiler.classify("Xiaomi", "piano", 36, lockedPhoneApp));
        // Option A: locked-portrait phone apps stay in a clean portrait window under AUTO,
        // and only unlock orientation restrictions when the user chooses FILL on API 36+.
        assertFalse(AppCapabilityProfiler.shouldIgnoreActivitySizeRestrictions(
                "Xiaomi", "piano", 36, lockedPhoneApp, AppDisplayProfile.DEFAULT));
        assertTrue(AppCapabilityProfiler.shouldIgnoreActivitySizeRestrictions(
                "Xiaomi", "piano", 36, lockedPhoneApp,
                new AppDisplayProfile(AppDisplayProfile.Mode.FILL, AppDisplayProfile.Scale.STANDARD)));
        assertFalse(AppCapabilityProfiler.shouldIgnoreActivitySizeRestrictions(
                "Xiaomi", "piano", 36, lockedPhoneApp,
                new AppDisplayProfile(AppDisplayProfile.Mode.PORTRAIT, AppDisplayProfile.Scale.STANDARD)));

        AppCapabilitySignals strictPortrait = new AppCapabilitySignals(
                "com.legacy.bank", "com.legacy.bank/.MainActivity",
                true, false, false, false, false, 30, 1.6f);
        assertEquals(AppCapabilityProfiler.Tier.STRICT_PORTRAIT,
                AppCapabilityProfiler.classify("Xiaomi", "piano", 36, strictPortrait));

        // Non-portrait apps with resizeableActivity="false" (e.g. OPPO App Market, NetEase Cloud
        // Music, system clocks) or non-portrait games (e.g. Moonlight streaming) must NEVER be
        // classified as portrait-only.
        AppCapabilitySignals oppoMarket = new AppCapabilitySignals(
                "com.heytap.market", "com.heytap.market/.activity.MainActivity",
                false, false, false, false, false, 36, 0f);
        assertEquals(AppCapabilityProfiler.Tier.UNIVERSAL_ADAPTIVE,
                AppCapabilityProfiler.classify("OPPO", "OPD2515", 37, oppoMarket));

        AppCapabilitySignals nonPortraitGame = new AppCapabilitySignals(
                "com.limelight", "com.limelight/.PcView",
                false, false, true, false, true, 34, 0f);
        assertEquals(AppCapabilityProfiler.Tier.UNIVERSAL_ADAPTIVE,
                AppCapabilityProfiler.classify("OPPO", "OPD2515", 37, nonPortraitGame));

        AppCapabilitySignals nonPortraitAspectCapped = new AppCapabilitySignals(
                "com.example.tablet", "com.example.tablet/.MainActivity",
                false, false, true, false, false, 34, 1.6f);
        assertEquals(AppCapabilityProfiler.Tier.UNIVERSAL_ADAPTIVE,
                AppCapabilityProfiler.classify("OPPO", "OPD2515", 37, nonPortraitAspectCapped));

        AppCapabilitySignals landscapeGame = new AppCapabilitySignals(
                "com.miHoYo.Yuanshen", "com.miHoYo.Yuanshen/.MainActivity",
                false, true, false, false, true, 34, 0f);
        assertEquals(AppCapabilityProfiler.Tier.LANDSCAPE_ONLY,
                AppCapabilityProfiler.classify("Xiaomi", "piano", 36, landscapeGame));
        assertFalse(AppCapabilityProfiler.shouldIgnoreActivitySizeRestrictions(
                "Xiaomi", "piano", 36, landscapeGame,
                new AppDisplayProfile(AppDisplayProfile.Mode.FILL, AppDisplayProfile.Scale.STANDARD)));
    }
}
