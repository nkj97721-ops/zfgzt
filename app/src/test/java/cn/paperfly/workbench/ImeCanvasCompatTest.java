package cn.paperfly.workbench;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import cn.paperfly.workbench.model.ImeWidthCompatChoice;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.junit.Test;

public final class ImeCanvasCompatTest {
    private static final String WETYPE = "com.tencent.wetype/.plugin.hld.WxHldService";
    private static final String BAIDU_HONOR = "com.baidu.input_hihonor/com.baidu.input_honor.ImeService";
    private static final String BAIDU_MI = "com.baidu.input_mi/.ImeService";
    private static final String BAIDU_STD = "com.baidu.input/.ImeService";
    private static final String DOUBAO = "com.bytedance.android.doubaoime/.ImeService";
    private static final String SOGOU = "com.sohu.inputmethod.sogou.xiaomi/.SogouIME";
    private static final String SAMSUNG = "com.samsung.android.honeyboard/.service.HoneyBoardService";

    private static ImeCanvasCompat.Resolution optIn(String ime) {
        return ImeCanvasCompat.resolve(ime,
                Collections.singletonMap(ImeCanvasCompat.packageOf(ime), ImeWidthCompatChoice.ALIGN_WIDTH),
                null);
    }

    @Test
    public void recognizesBuiltInImeRuleCatalogAndExtractsPackages() {
        assertEquals("com.tencent.wetype", ImeCanvasCompat.packageOf(WETYPE));
        assertEquals("com.baidu.input_hihonor", ImeCanvasCompat.packageOf(BAIDU_HONOR));
        assertEquals("com.tencent.wetype", ImeCanvasCompat.packageOf(" com.tencent.wetype "));
        assertEquals("", ImeCanvasCompat.packageOf(""));
        assertEquals("", ImeCanvasCompat.packageOf(null));

        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope(WETYPE));
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope("com.tencent.wetype"));
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope(BAIDU_STD));
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope(BAIDU_HONOR));
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope(BAIDU_MI));
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope("com.baidu.input_huawei/.ImeService"));
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope(DOUBAO));
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, ImeCanvasCompat.builtInScope("com.bytedance.android.doubaoime"));

        assertTrue(ImeCanvasCompat.clampsHeightOnEnable(DOUBAO));
        assertFalse(ImeCanvasCompat.clampsHeightOnEnable(WETYPE));
        assertFalse(ImeCanvasCompat.clampsHeightOnEnable(BAIDU_HONOR));
        assertFalse(ImeCanvasCompat.clampsHeightOnEnable(SOGOU));

        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope(SOGOU));
        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope(SAMSUNG));
        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope("com.tencent.wetype.beta/.Ime"));
        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope("com.baidu.inputmethod/.Ime"));
        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope("com.bytedance.android.doubao/.Ime"));
        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope("com.bytedance.android.doubaoime.beta/.Ime"));
        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope(""));
        assertEquals(ImeCanvasCompat.Scope.NONE, ImeCanvasCompat.builtInScope(null));
    }

    @Test
    public void defaultsEveryImeToOneToOneUntilUserOptsIn() {
        CanvasSize phonePortrait = CanvasSize.nativeDisplay(1028, 2502, 456);
        CanvasSize tabletPortrait = CanvasSize.nativeDisplay(1396, 2354, 420);

        for (String ime : new String[]{WETYPE, BAIDU_HONOR, DOUBAO, SOGOU}) {
            ImeCanvasCompat.Resolution resolved = ImeCanvasCompat.resolve(ime, null, null);
            assertFalse(resolved.isActive());
            assertEquals(ImeCanvasCompat.Scope.NONE, resolved.scope);
            assertEquals(ImeCanvasCompat.Source.NONE, resolved.source);
            assertFalse(resolved.clampHeightToDisplay);
            assertSame(phonePortrait, ImeCanvasCompat.alignWidthIfNeeded(
                    phonePortrait, 1280, 2772, 520, true, true, false, ime));
            assertSame(tabletPortrait, ImeCanvasCompat.alignWidthIfNeeded(
                    tabletPortrait, 1680, 2520, 420, true, true, false, ime));
        }

        // Runtime overflow detection also stays 1:1 instead of silently reshaping the canvas.
        ImeCanvasCompat.Resolution runtimeOnly = ImeCanvasCompat.resolve(
                SOGOU, null, Collections.singleton("com.sohu.inputmethod.sogou.xiaomi"));
        assertFalse(runtimeOnly.isActive());
        assertEquals(ImeCanvasCompat.Source.NONE, runtimeOnly.source);

        // User opt-out keeps 1:1 and marks USER_DISABLED so reminders are suppressed.
        Map<String, ImeWidthCompatChoice> overrides = new HashMap<>();
        overrides.put("com.baidu.input_hihonor", ImeWidthCompatChoice.NATIVE_1_1);
        Set<String> detected = Collections.singleton("com.baidu.input_hihonor");
        ImeCanvasCompat.Resolution disabled = ImeCanvasCompat.resolve(BAIDU_HONOR, overrides, detected);
        assertFalse(disabled.isActive());
        assertEquals(ImeCanvasCompat.Source.USER_DISABLED, disabled.source);

        // User opt-in activates width alignment across all orientations for any IME.
        overrides.put("com.samsung.android.honeyboard", ImeWidthCompatChoice.ALIGN_WIDTH);
        ImeCanvasCompat.Resolution forced = ImeCanvasCompat.resolve(SAMSUNG, overrides, null);
        assertTrue(forced.isActive());
        assertEquals(ImeCanvasCompat.Source.USER_ENABLED, forced.source);
        assertEquals(ImeCanvasCompat.Scope.ALL_ORIENTATIONS, forced.scope);
        assertFalse(forced.clampHeightToDisplay);

        // Recommendation layer still identifies built-in and runtime-detected IMEs for prompts/hints.
        ImeCanvasCompat.Resolution recBuiltIn = ImeCanvasCompat.recommendation(BAIDU_HONOR, null);
        assertEquals(ImeCanvasCompat.Source.BUILT_IN, recBuiltIn.source);
        assertEquals(ImeCanvasCompat.Scope.PORTRAIT_AND_TABLET_LANDSCAPE, recBuiltIn.scope);

        ImeCanvasCompat.Resolution recRuntime = ImeCanvasCompat.recommendation(
                SOGOU, Collections.singleton("com.sohu.inputmethod.sogou.xiaomi"));
        assertEquals(ImeCanvasCompat.Source.RUNTIME_DETECTED, recRuntime.source);
        assertEquals(ImeCanvasCompat.Scope.ALL_ORIENTATIONS, recRuntime.scope);

        ImeCanvasCompat.Resolution recUpgraded = ImeCanvasCompat.recommendation(
                WETYPE, Collections.singleton("com.tencent.wetype"));
        assertEquals(ImeCanvasCompat.Source.RUNTIME_DETECTED, recUpgraded.source);
        assertEquals(ImeCanvasCompat.Scope.ALL_ORIENTATIONS, recUpgraded.scope);
    }

    @Test
    public void promptsOnlyWhenKeyboardVisibleOnNarrowLocalDisplayWithoutExplicitChoice() {
        CanvasSize phonePortrait = CanvasSize.nativeDisplay(1028, 2502, 456);
        CanvasSize phoneLand = CanvasSize.nativeDisplay(2100, 1180, 520);
        CanvasSize fullWidth = CanvasSize.nativeDisplay(1280, 2772, 520);
        CanvasSize splitHalf = CanvasSize.nativeDisplay(614, 2206, 272);

        // Never prompts when keyboard is not visible (browsing stays distraction-free).
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                DOUBAO, null, null, phonePortrait, 1280, 2772, 520, true, true, false, true, false));
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                SOGOU, null, Collections.singleton("com.sohu.inputmethod.sogou.xiaomi"),
                phonePortrait, 1280, 2772, 520, true, true, false, true, false));

        // Prompts with KNOWN_CLIPPING_IME when a known self-drawing IME opens in a narrowed portrait pane.
        assertEquals(ImeCanvasCompat.PromptReason.KNOWN_CLIPPING_IME, ImeCanvasCompat.promptReason(
                DOUBAO, null, null, phonePortrait, 1280, 2772, 520, true, true, false, true, true));
        assertEquals(ImeCanvasCompat.PromptReason.KNOWN_CLIPPING_IME, ImeCanvasCompat.promptReason(
                WETYPE, null, null, phonePortrait, 1280, 2772, 520, true, true, false, true, true));

        // Prompts with RUNTIME_OVERFLOW when runtime frame overflow is observed (even for unknown IME or phone landscape).
        assertEquals(ImeCanvasCompat.PromptReason.RUNTIME_OVERFLOW, ImeCanvasCompat.promptReason(
                SOGOU, null, Collections.singleton("com.sohu.inputmethod.sogou.xiaomi"),
                phonePortrait, 1280, 2772, 520, true, true, false, true, true));
        assertEquals(ImeCanvasCompat.PromptReason.RUNTIME_OVERFLOW, ImeCanvasCompat.promptReason(
                WETYPE, null, Collections.singleton("com.tencent.wetype"),
                phoneLand, 2772, 1280, 520, true, true, false, true, true));

        // Unknown IME without overflow never prompts.
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                SOGOU, null, null, phonePortrait, 1280, 2772, 520, true, true, false, true, true));

        // Phone landscape built-in IME without runtime overflow stays quiet (keeps games undisturbed).
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                WETYPE, null, null, phoneLand, 2772, 1280, 520, true, true, false, true, true));

        // Explicit user choices (ALIGN_WIDTH or NATIVE_1_1) suppress prompts permanently for that IME.
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                DOUBAO, Collections.singletonMap("com.bytedance.android.doubaoime", ImeWidthCompatChoice.NATIVE_1_1),
                Collections.singleton("com.bytedance.android.doubaoime"),
                phonePortrait, 1280, 2772, 520, true, true, false, true, true));
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                DOUBAO, Collections.singletonMap("com.bytedance.android.doubaoime", ImeWidthCompatChoice.ALIGN_WIDTH),
                null, phonePortrait, 1280, 2772, 520, true, true, false, true, true));

        // Already full width, stable canvas, budget fallback, freeform, or >1.65x split never prompt.
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                WETYPE, null, null, fullWidth, 1280, 2772, 520, true, true, false, true, true));
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                WETYPE, null, null, phonePortrait, 1280, 2772, 520, true, false, false, true, true));
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                WETYPE, null, null, phonePortrait, 1280, 2772, 520, false, true, false, true, true));
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                WETYPE, null, null, phonePortrait, 1280, 2772, 520, true, true, true, true, true));
        assertEquals(ImeCanvasCompat.PromptReason.NONE, ImeCanvasCompat.promptReason(
                WETYPE, null, null, splitHalf, 1280, 2772, 520, true, true, false, false, true));
    }

    @Test
    public void doubaoAlignsWidthAndClampsHeightWhenOptedInAcrossTabletsFoldablesAndPhones() {
        ImeCanvasCompat.Resolution optedIn = optIn(DOUBAO);
        assertEquals(ImeCanvasCompat.Source.USER_ENABLED, optedIn.source);
        assertEquals(ImeCanvasCompat.Scope.ALL_ORIENTATIONS, optedIn.scope);
        assertTrue(optedIn.clampHeightToDisplay);
        // Switching directly between opted-in WeType (unclamped) and Doubao (clamped) is a policy change.
        ImeCanvasCompat.Resolution wetype = optIn(WETYPE);
        assertFalse(wetype.clampHeightToDisplay);
        assertFalse(wetype.sameGeometryPolicy(optedIn));

        // Tablet portrait (e.g. 1680x2520 @ 420dpi, compact left rail): width-only would overshoot to 2832.
        CanvasSize tabletPortrait = CanvasSize.nativeDisplay(1396, 2354, 420);
        CanvasSize alignedTabletPortrait = ImeCanvasCompat.alignWidthIfNeeded(
                tabletPortrait, 1680, 2520, 420, true, true, false, optedIn);
        assertTrue(alignedTabletPortrait.matches(1680, 2520, 505, false));
        assertTrue(ImeCanvasCompat.isHeightClamped(tabletPortrait, alignedTabletPortrait));
        StageLayout.Bounds fitted = StageLayout.fitCanvas(
                new StageLayout.Bounds(0, 0, tabletPortrait.width, tabletPortrait.height),
                alignedTabletPortrait.width, alignedTabletPortrait.height);
        assertEquals(1396f, fitted.width(), 1f);
        assertEquals(2094f, fitted.height(), 1f);
        assertEquals(130f, fitted.top, 1f);
        assertSame(alignedTabletPortrait, ImeCanvasCompat.alignWidthIfNeeded(
                alignedTabletPortrait, 1680, 2520, 420, true, true, false, optedIn));

        // Tablet portrait on other brands (Honor 1440x2304 & Xiaomi Pad 8 Pro 2136x3200): clamps cleanly, sw preserved.
        CanvasSize honorPortrait = CanvasSize.nativeDisplay(1140, 2100, 360);
        CanvasSize alignedHonorPortrait = ImeCanvasCompat.alignWidthIfNeeded(
                honorPortrait, 1440, 2304, 360, true, true, false, optedIn);
        assertTrue(alignedHonorPortrait.matches(1440, 2304, 455, false));
        assertTrue(ImeCanvasCompat.isHeightClamped(honorPortrait, alignedHonorPortrait));
        CanvasSize xiaomiPortrait = CanvasSize.nativeDisplay(1750, 2950, 400);
        CanvasSize alignedXiaomiPortrait = ImeCanvasCompat.alignWidthIfNeeded(
                xiaomiPortrait, 2136, 3200, 400, true, true, false, optedIn);
        assertTrue(alignedXiaomiPortrait.matches(2136, 3200, 488, false));
        assertTrue(ImeCanvasCompat.isHeightClamped(xiaomiPortrait, alignedXiaomiPortrait));
        assertTrue(alignedXiaomiPortrait.width * 160 / alignedXiaomiPortrait.density >= 600);

        // Tablet landscape keeps pure width alignment so shortest-edge sw >= 600dp tablet layouts never break.
        CanvasSize honorLand = CanvasSize.nativeDisplay(1732, 1324, 353);
        CanvasSize alignedHonorLand = ImeCanvasCompat.alignWidthIfNeeded(
                honorLand, 2304, 1440, 360, true, true, false, optedIn);
        assertTrue(alignedHonorLand.matches(2304, 1762, 470, false));
        assertFalse(ImeCanvasCompat.isHeightClamped(honorLand, alignedHonorLand));
        assertTrue(alignedHonorLand.height * 160 / alignedHonorLand.density >= 599);

        CanvasSize oppoLand = CanvasSize.nativeDisplay(1970, 1480, 394);
        CanvasSize alignedOppoLand = ImeCanvasCompat.alignWidthIfNeeded(
                oppoLand, 2520, 1680, 420, true, true, false, optedIn);
        assertTrue(alignedOppoLand.matches(2520, 1894, 504, false));
        assertFalse(ImeCanvasCompat.isHeightClamped(oppoLand, alignedOppoLand));
        assertTrue(alignedOppoLand.height * 160 / alignedOppoLand.density >= 600);

        CanvasSize xiaomiLand = CanvasSize.nativeDisplay(2650, 1900, 400);
        CanvasSize alignedXiaomiLand = ImeCanvasCompat.alignWidthIfNeeded(
                xiaomiLand, 3200, 2136, 400, true, true, false, optedIn);
        assertTrue(alignedXiaomiLand.matches(3200, 2294, 483, false));
        assertFalse(ImeCanvasCompat.isHeightClamped(xiaomiLand, alignedXiaomiLand));

        // Phone portrait with compact left rail (1280x2772 @ 520dpi): clamps height from 3116 to 2772 (89% retention).
        CanvasSize phoneLeftRail = CanvasSize.nativeDisplay(1028, 2502, 456);
        CanvasSize alignedPhoneLeftRail = ImeCanvasCompat.alignWidthIfNeeded(
                phoneLeftRail, 1280, 2772, 520, true, true, false, optedIn);
        assertTrue(alignedPhoneLeftRail.matches(1280, 2772, 568, false));
        assertTrue(ImeCanvasCompat.isHeightClamped(phoneLeftRail, alignedPhoneLeftRail));

        // Phone portrait with top rail (1228x2206): scaled height 2300 <= 2772, keeps full width with no pillarbox.
        CanvasSize phoneTopRail = CanvasSize.nativeDisplay(1228, 2206, 520);
        CanvasSize alignedPhoneTopRail = ImeCanvasCompat.alignWidthIfNeeded(
                phoneTopRail, 1280, 2772, 520, true, true, false, optedIn);
        assertTrue(alignedPhoneTopRail.matches(1280, 2300, 542, false));
        assertFalse(ImeCanvasCompat.isHeightClamped(phoneTopRail, alignedPhoneTopRail));

        // Foldable extreme 35% wide rail (1220x1850 on 1968x2184): 2184/2984 = 73% < 80% skips height clamp.
        CanvasSize foldWideRail = CanvasSize.nativeDisplay(1220, 1850, 420);
        CanvasSize alignedFoldWide = ImeCanvasCompat.alignWidthIfNeeded(
                foldWideRail, 1968, 2184, 420, true, true, false, optedIn);
        assertTrue(alignedFoldWide.matches(1968, 2984, 640, false));
        assertFalse(ImeCanvasCompat.isHeightClamped(foldWideRail, alignedFoldWide));
        CanvasSize foldDock = CanvasSize.nativeDisplay(1720, 1680, 420);
        assertTrue(ImeCanvasCompat.alignWidthIfNeeded(
                foldDock, 1968, 2184, 420, true, true, false, optedIn).matches(1968, 1922, 481, false));
    }

    @Test
    public void doubaoSplitDividerDragNeverCausesAbruptHeightJump() {
        ImeCanvasCompat.Resolution optedIn = optIn(DOUBAO);
        int[] widths = {1018, 1020, 1200, 1240};
        for (int width : widths) {
            CanvasSize splitPane = CanvasSize.nativeDisplay(width, 2354, 420);
            CanvasSize result = ImeCanvasCompat.alignWidthIfNeeded(
                    splitPane, 1680, 2520, 420, true, true, false, false, optedIn);
            assertFalse(ImeCanvasCompat.isHeightClamped(splitPane, result));
            StageLayout.Bounds fitted = StageLayout.fitCanvas(
                    new StageLayout.Bounds(0, 0, width, 2354), result.width, result.height);
            assertEquals("width=" + width, 2354f, fitted.height(), 2f);
        }
    }

    @Test
    public void doubaoPreservesHeightClampOnManualOptInWhileRespectingGuards() {
        String pkg = "com.bytedance.android.doubaoime";
        Set<String> detected = Collections.singleton(pkg);
        CanvasSize tabletPortrait = CanvasSize.nativeDisplay(1396, 2354, 420);
        CanvasSize phoneLand = CanvasSize.nativeDisplay(2100, 1180, 520);

        // Manual ALIGN_WIDTH keeps height clamp so users who opted in manually do not see a bottom blank strip.
        ImeCanvasCompat.Resolution manual = ImeCanvasCompat.resolve(DOUBAO,
                Collections.singletonMap(pkg, ImeWidthCompatChoice.ALIGN_WIDTH), detected);
        assertEquals(ImeCanvasCompat.Scope.ALL_ORIENTATIONS, manual.scope);
        assertEquals(ImeCanvasCompat.Source.USER_ENABLED, manual.source);
        assertTrue(manual.clampHeightToDisplay);
        assertTrue(ImeCanvasCompat.alignWidthIfNeeded(
                tabletPortrait, 1680, 2520, 420, true, true, false, manual).matches(1680, 2520, 505, false));
        // Phone landscape aligns width when explicitly enabled (no height clamp in landscape).
        assertTrue(ImeCanvasCompat.alignWidthIfNeeded(
                phoneLand, 2772, 1280, 520, true, true, false, manual).matches(2772, 1558, 640, false));

        // Manual NATIVE_1_1 disables alignment completely.
        ImeCanvasCompat.Resolution disabled = ImeCanvasCompat.resolve(DOUBAO,
                Collections.singletonMap(pkg, ImeWidthCompatChoice.NATIVE_1_1), detected);
        assertFalse(disabled.isActive());
        assertFalse(disabled.clampHeightToDisplay);
        assertSame(tabletPortrait, ImeCanvasCompat.alignWidthIfNeeded(
                tabletPortrait, 1680, 2520, 420, true, true, false, disabled));

        // Budget fallback, stable canvas, freeform, side-by-side split, and stacked split guards still hold.
        assertSame(tabletPortrait, ImeCanvasCompat.alignWidthIfNeeded(tabletPortrait, 1680, 2520, 420, false, true, false, manual));
        assertSame(tabletPortrait, ImeCanvasCompat.alignWidthIfNeeded(tabletPortrait, 1680, 2520, 420, true, false, false, manual));
        assertSame(tabletPortrait, ImeCanvasCompat.alignWidthIfNeeded(tabletPortrait, 1680, 2520, 420, true, true, true, manual));
        CanvasSize splitSideBySide = CanvasSize.nativeDisplay(698, 2354, 310);
        assertSame(splitSideBySide, ImeCanvasCompat.alignWidthIfNeeded(splitSideBySide, 1680, 2520, 420, true, true, false, manual));
        CanvasSize splitStackedHalf = CanvasSize.nativeDisplay(1396, 1170, 420);
        assertSame(splitStackedHalf, ImeCanvasCompat.alignWidthIfNeeded(
                splitStackedHalf, 1680, 2520, 420, true, true, false, manual));
        CanvasSize splitStackedTall = CanvasSize.nativeDisplay(1396, 1550, 420);
        assertTrue(ImeCanvasCompat.alignWidthIfNeeded(
                splitStackedTall, 1680, 2520, 420, true, true, false, manual).matches(1680, 1866, 505, false));
    }

    @Test
    public void alignsPortraitTopRailAndCompactLeftRailWhenOptedIn() {
        ImeCanvasCompat.Resolution wetype = optIn(WETYPE);
        CanvasSize topRail = CanvasSize.nativeDisplay(1228, 2206, 520);
        CanvasSize alignedTop = ImeCanvasCompat.alignWidthIfNeeded(
                topRail, 1280, 2772, 520, true, true, false, wetype);
        assertEquals(1280, alignedTop.width);
        assertEquals(2300, alignedTop.height);
        assertEquals(542, alignedTop.density);
        assertFalse(alignedTop.portraitCompatibility);

        CanvasSize compactLeft = CanvasSize.nativeDisplay(1028, 2502, 456);
        CanvasSize alignedLeft = ImeCanvasCompat.alignWidthIfNeeded(
                compactLeft, 1280, 2772, 520, true, true, false, wetype);
        assertEquals(1280, alignedLeft.width);
        assertEquals(3116, alignedLeft.height);
        assertEquals(568, alignedLeft.density);
        assertEquals(compactLeft.width * 160 / compactLeft.density, alignedLeft.width * 160 / alignedLeft.density);
    }

    @Test
    public void clampsHeightToServiceMaxEdgeWhenOptedIn() {
        CanvasSize planned = CanvasSize.nativeDisplay(920, 2502, 408);
        CanvasSize aligned = ImeCanvasCompat.alignWidthIfNeeded(
                planned, 1280, 2772, 520, true, true, false, optIn(WETYPE));
        assertEquals(1280, aligned.width);
        assertEquals(ImeCanvasCompat.MAX_EDGE, aligned.height);
        assertEquals(568, aligned.density);
        StageLayout.Bounds fitted = StageLayout.fitCanvas(
                new StageLayout.Bounds(0, 0, 920, 2502), aligned.width, aligned.height);
        assertEquals(920f, fitted.width(), 0.5f);
        assertTrue(fitted.height() <= 2502f && fitted.height() >= 2299f);
    }

    @Test
    public void alignsTabletLandscapeAndNearSquareFoldableWhenOptedIn() {
        CanvasSize planned = CanvasSize.nativeDisplay(2650, 1900, 400);
        CanvasSize aligned = ImeCanvasCompat.alignWidthIfNeeded(
                planned, 3200, 2136, 400, true, true, false, optIn(WETYPE));
        assertEquals(3200, aligned.width);
        assertEquals(2294, aligned.height);
        assertEquals(483, aligned.density);

        CanvasSize honorDefaultRail = CanvasSize.nativeDisplay(1732, 1324, 353);
        CanvasSize honorAligned = ImeCanvasCompat.alignWidthIfNeeded(
                honorDefaultRail, 2304, 1440, 360, true, true, false, optIn(BAIDU_HONOR));
        assertEquals(2304, honorAligned.width);
        assertEquals(1762, honorAligned.height);
        assertEquals(470, honorAligned.density);

        // Portrait app window inside tablet landscape stays untouched (orientation mismatch).
        CanvasSize portraitInTablet = CanvasSize.nativeDisplay(1080, 1900, 360).asPortraitCompatibility();
        assertSame(portraitInTablet, ImeCanvasCompat.alignWidthIfNeeded(
                portraitInTablet, 3200, 2136, 400, true, true, false, optIn(WETYPE)));

        // Near-square foldable (1968x2184 @ 420dpi) aligns even when Dock/rail flips card aspect.
        CanvasSize foldSlightlyWide = CanvasSize.nativeDisplay(1720, 1680, 420);
        CanvasSize alignedPortrait = ImeCanvasCompat.alignWidthIfNeeded(
                foldSlightlyWide, 1968, 2184, 420, true, true, false, optIn(WETYPE));
        assertEquals(1968, alignedPortrait.width);
        assertEquals(1922, alignedPortrait.height);
        assertEquals(481, alignedPortrait.density);

        CanvasSize foldWideSidebar = CanvasSize.nativeDisplay(1220, 1850, 420);
        CanvasSize alignedWideSidebar = ImeCanvasCompat.alignWidthIfNeeded(
                foldWideSidebar, 1968, 2184, 420, true, true, false, optIn(WETYPE));
        assertEquals(1968, alignedWideSidebar.width);
        assertEquals(2984, alignedWideSidebar.height);

        CanvasSize foldLandscapeTall = CanvasSize.nativeDisplay(1520, 1760, 420);
        CanvasSize alignedLandscape = ImeCanvasCompat.alignWidthIfNeeded(
                foldLandscapeTall, 2184, 1968, 420, true, true, false, optIn(BAIDU_HONOR));
        assertEquals(2184, alignedLandscape.width);

        CanvasSize foldPortraitCompat = CanvasSize.nativeDisplay(1400, 1860, 420).asPortraitCompatibility();
        assertSame(foldPortraitCompat, ImeCanvasCompat.alignWidthIfNeeded(
                foldPortraitCompat, 2184, 1968, 420, true, true, false, optIn(WETYPE)));
    }

    @Test
    public void skipsLegacyBudgetFallbackAndGuardsWhenOptedIn() {
        ImeCanvasCompat.Resolution wetype = optIn(WETYPE);
        CanvasSize legacyTopRail = CanvasSize.paneWithin(1228, 2206, 520, 1228, 2206);
        assertSame(legacyTopRail, ImeCanvasCompat.alignWidthIfNeeded(
                legacyTopRail, 1280, 2772, 520, false, true, false, wetype));

        CanvasSize fullWidth = CanvasSize.nativeDisplay(1280, 2772, 520);
        assertSame(fullWidth, ImeCanvasCompat.alignWidthIfNeeded(
                fullWidth, 1280, 2772, 520, true, true, false, wetype));

        CanvasSize planned = CanvasSize.nativeDisplay(1028, 2502, 456);
        assertSame(planned, ImeCanvasCompat.alignWidthIfNeeded(
                planned, 1280, 2772, 520, true, false, false, wetype));
        assertSame(planned, ImeCanvasCompat.alignWidthIfNeeded(
                planned, 1280, 2772, 520, true, true, true, wetype));

        CanvasSize splitHalf = CanvasSize.nativeDisplay(614, 2206, 272);
        assertSame(splitHalf, ImeCanvasCompat.alignWidthIfNeeded(
                splitHalf, 1280, 2772, 520, true, true, false, wetype));

        CanvasSize highDpi = CanvasSize.nativeDisplay(1000, 2000, 560);
        CanvasSize clampedDpi = ImeCanvasCompat.alignWidthIfNeeded(
                highDpi, 1280, 2772, 520, true, true, false, wetype);
        assertEquals(1280, clampedDpi.width);
        assertEquals(2560, clampedDpi.height);
        assertEquals(ImeCanvasCompat.MAX_DENSITY, clampedDpi.density);
    }

    @Test
    public void detectsImeFrameHorizontalOverflowBeyondTolerance() {
        assertFalse(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, 0, 1732));
        assertFalse(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, 100, 1600));
        assertFalse(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, -1, 1733));
        assertFalse(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, 0, 1734));
        assertTrue(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, 0, 1735));
        assertTrue(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, 0, 2304));
        assertTrue(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, -10, 1720));
        assertTrue(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, 499, 2803));
        assertFalse(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 0, 0, 100));
        assertFalse(ImeCanvasCompat.isImeFrameOverflowingWidth(0, 1732, 0, 0));
    }

    @Test
    public void rejectsStaleVisibilityAndOverflowAcrossImeSwitches() {
        String oemIme = "com.example.oemime/.ImeService";
        assertTrue(ImeCanvasCompat.isCurrentImeProbe("com.example.oemime", 3, oemIme, 3));
        assertFalse(ImeCanvasCompat.isCurrentImeProbe("com.example.oemime", 3, SOGOU, 4));
        assertFalse(ImeCanvasCompat.isCurrentImeProbe("com.example.oemime", 3, oemIme, 5));
        assertFalse(ImeCanvasCompat.isCurrentImeProbe("com.example.oemime", 3, SOGOU, 3));
        assertFalse(ImeCanvasCompat.isCurrentImeProbe("", 3, "", 3));
        // Pausing invalidates an in-flight probe even if the same IME is still selected.
        assertFalse(ImeCanvasCompat.isCurrentImeProbe("com.tencent.wetype", 3, "com.tencent.wetype/.Ime", 4));
    }

    @Test
    public void formatsPolicyHintsForAllStates() {
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.ALIGN_WIDTH, ImeCanvasCompat.Resolution.INACTIVE)
                .contains("已开启"));
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.ALIGN_WIDTH,
                ImeCanvasCompat.recommendation(DOUBAO, null)).contains("限制高度"));
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.NATIVE_1_1, ImeCanvasCompat.Resolution.INACTIVE)
                .contains("不再主动提示"));
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.AUTO,
                ImeCanvasCompat.recommendation(BAIDU_HONOR, null)).contains("默认 1:1"));
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.AUTO,
                ImeCanvasCompat.recommendation(DOUBAO, null)).contains("竖屏"));
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.AUTO,
                ImeCanvasCompat.recommendation(SOGOU, Collections.singleton("com.sohu.inputmethod.sogou.xiaomi")))
                .contains("检测到此输入法超宽"));
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.AUTO,
                ImeCanvasCompat.recommendation(DOUBAO, Collections.singleton("com.bytedance.android.doubaoime")))
                .contains("竖屏"));
        assertTrue(ImeCanvasCompat.hintFor(ImeWidthCompatChoice.AUTO,
                ImeCanvasCompat.recommendation(SOGOU, null)).contains("1:1"));
    }
}
