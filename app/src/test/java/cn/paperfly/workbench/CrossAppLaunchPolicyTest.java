package cn.paperfly.workbench;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class CrossAppLaunchPolicyTest {

    @Test
    public void handoffsMovedPausedRailTaskBackToItsOwnedDisplay() {
        Object browserToken = new Object();
        Object biliToken = new Object();
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-bili", 11, "com.example.piliplus", 0, 202, biliToken, false, false)
        );
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 10, 0, true, "com.example.piliplus", "com.example.piliplus", biliToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true)
        );

        CrossAppLaunchPolicy.HandoffPlan plan = CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots);
        assertNotNull(plan);
        assertEquals("w-bili", plan.targetWindowId);
        assertEquals(11, plan.targetDisplayId);
        assertEquals(10, plan.sourceDisplayId);
        assertEquals(202, plan.taskId);
        assertEquals(biliToken, plan.taskToken);
        assertTrue(plan.targetWasPaused);
    }

    @Test
    public void handoffsMovedPausedRailTaskEvenWhenStillHiddenOnSourceDisplay() {
        Object browserToken = new Object();
        Object settingsToken = new Object();
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-settings", 11, "com.android.settings", 0, 202, settingsToken, false, false)
        );
        // On AOSP Android 16, a paused rail task reparented onto the source display may still carry
        // setHidden(true) and report visible=false while emptying its original rail display.
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 10, 0, false, "com.android.settings", "com.android.settings", settingsToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true)
        );

        CrossAppLaunchPolicy.HandoffPlan plan = CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots);
        assertNotNull(plan);
        assertEquals("w-settings", plan.targetWindowId);
        assertEquals(11, plan.targetDisplayId);
        assertEquals(202, plan.taskId);
        assertTrue(plan.targetWasPaused);
    }

    @Test
    public void handoffsFreshRootTaskWhenTargetDisplayIsEmpty() {
        Object browserToken = new Object();
        Object oldBiliToken = new Object();
        Object newBiliToken = new Object();
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-bili", 11, "com.example.piliplus", 0, 202, oldBiliToken, true, false)
        );
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(305, 10, 0, true, "com.example.piliplus", "com.example.piliplus", newBiliToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true)
        );

        CrossAppLaunchPolicy.HandoffPlan plan = CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots);
        assertNotNull(plan);
        assertEquals("w-bili", plan.targetWindowId);
        assertEquals(11, plan.targetDisplayId);
        assertEquals(305, plan.taskId);
        assertEquals(newBiliToken, plan.taskToken);
        assertFalse(plan.targetWasPaused);
    }

    @Test
    public void ignoresEmbeddedActivityInsideSourceTaskStack() {
        Object browserToken = new Object();
        Object biliToken = new Object();
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-bili", 11, "com.example.piliplus", 0, 202, biliToken, true, false)
        );
        // Same taskId=101 with basePackageName=browser and topPackageName=piliplus (startActivityForResult)
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.example.piliplus", browserToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(202, 11, 0, true, "com.example.piliplus", "com.example.piliplus", biliToken, true)
        );

        assertNull(CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots));
    }

    @Test
    public void ignoresSystemResolverAndUnopenedApps() {
        Object browserToken = new Object();
        Object resolverToken = new Object();
        Object otherAppToken = new Object();
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-bili", 11, "com.example.piliplus", 0, 202, new Object(), true, false)
        );
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(401, 10, 0, true, "com.android.intentresolver", "com.android.intentresolver", resolverToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(402, 10, 0, true, "com.unopened.app", "com.unopened.app", otherAppToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true)
        );

        assertNull(CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots));
    }

    @Test
    public void isolatesCloneUserFromPrimaryUser() {
        Object browserToken = new Object();
        Object wxPrimaryToken = new Object();
        Object wxCloneToken = new Object();
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-wx-0", 11, "com.tencent.mm", 0, 201, wxPrimaryToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-wx-128", 12, "com.tencent.mm", 128, 202, wxCloneToken, false, false)
        );
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 10, 128, true, "com.tencent.mm", "com.tencent.mm", wxCloneToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(201, 11, 0, true, "com.tencent.mm", "com.tencent.mm", wxPrimaryToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true)
        );

        CrossAppLaunchPolicy.HandoffPlan plan = CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots);
        assertNotNull(plan);
        assertEquals("w-wx-128", plan.targetWindowId);
        assertEquals(12, plan.targetDisplayId);
        assertTrue(plan.targetWasPaused);
    }

    @Test
    public void skipsAmbiguousMultiInstanceUnlessTaskIdentityMatches() {
        Object browserToken = new Object();
        Object inst1Token = new Object();
        Object inst2Token = new Object();
        Object newTaskToken = new Object();
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-doc-1", 11, "com.example.docs", 0, 201, inst1Token, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-doc-2", 12, "com.example.docs", 0, 202, inst2Token, true, true)
        );
        // Both displays still populated and a 3rd fresh task appeared -> ambiguous, do not guess.
        List<CrossAppLaunchPolicy.RootSnapshot> ambiguousRoots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(303, 10, 0, true, "com.example.docs", "com.example.docs", newTaskToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(201, 11, 0, true, "com.example.docs", "com.example.docs", inst1Token, true),
                new CrossAppLaunchPolicy.RootSnapshot(202, 12, 0, true, "com.example.docs", "com.example.docs", inst2Token, true)
        );
        assertNull(CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, ambiguousRoots));

        // Exact match on inst2Token moved to display 10 -> unambiguous.
        List<CrossAppLaunchPolicy.RootSnapshot> exactRoots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 10, 0, true, "com.example.docs", "com.example.docs", inst2Token, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(201, 11, 0, true, "com.example.docs", "com.example.docs", inst1Token, true)
        );
        CrossAppLaunchPolicy.HandoffPlan plan = CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, exactRoots);
        assertNotNull(plan);
        assertEquals("w-doc-2", plan.targetWindowId);
        assertEquals(12, plan.targetDisplayId);
    }

    @Test
    public void findsDisplacedTaskForRailResumeFallback() {
        Object browserToken = new Object();
        Object biliToken = new Object();
        CrossAppLaunchPolicy.WindowSnapshot browser = new CrossAppLaunchPolicy.WindowSnapshot(
                "w-browser", 10, "com.microsoft.emmx", 0, 101, browserToken, true, false);
        CrossAppLaunchPolicy.WindowSnapshot bili = new CrossAppLaunchPolicy.WindowSnapshot(
                "w-bili", 11, "com.example.piliplus", 0, 202, biliToken, false, false);
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(browser, bili);
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 10, 0, true, "com.example.piliplus", "com.example.piliplus", biliToken, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", browserToken, true)
        );

        CrossAppLaunchPolicy.RootSnapshot displaced = CrossAppLaunchPolicy.findDisplacedTask(bili, windows, roots);
        assertNotNull(displaced);
        assertEquals(202, displaced.taskId);
        assertEquals(10, displaced.displayId);

        // If display 11 still has its task, no displacement.
        List<CrossAppLaunchPolicy.RootSnapshot> normalRoots = Collections.singletonList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 11, 0, false, "com.example.piliplus", "com.example.piliplus", biliToken, true));
        assertNull(CrossAppLaunchPolicy.findDisplacedTask(bili, windows, normalRoots));
    }

    @Test
    public void validatesIsolatedTaskOnVirtualDisplay() {
        assertTrue(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 10, 0, 0, 1, 1, new int[]{202}));
        assertTrue(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 10, 0, 0, 1, 1, new int[0]));
        assertTrue(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 10, 0, 0, 1, 1, null));
        assertFalse(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 11, 0, 0, 1, 1, new int[]{202}));
        assertFalse(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 10, 10, 0, 1, 1, new int[]{202}));
        assertFalse(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 10, 0, 0, 2, 1, new int[]{202}));
        assertFalse(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 10, 0, 0, 1, 6, new int[]{202}));
        assertFalse(CrossAppLaunchPolicy.isIsolatedOnDisplay(202, 10, 10, 0, 0, 1, 1, new int[]{202, 203}));
    }

    @Test
    public void android10CrossAppHandoffWorksWithoutStackTokenAndPreservesAmbiguityGuard() {
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, null, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-settings", 11, "com.android.settings", 0, 202, null, true, false)
        );
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 10, 0, true, "com.android.settings", "com.android.settings", null, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", null, true)
        );

        // Android 11+ default (requireToken=true) continues to reject null tokens.
        assertNull(CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots));

        // Android 10 (requireToken=false) hands off verified standalone stack by taskId + package + user.
        CrossAppLaunchPolicy.HandoffPlan plan = CrossAppLaunchPolicy.findCrossAppHandoff(10, windows, roots, false);
        assertNotNull(plan);
        assertEquals("w-settings", plan.targetWindowId);
        assertEquals(11, plan.targetDisplayId);
        assertEquals(202, plan.taskId);
        assertNull(plan.taskToken);

        // Multi-instance ambiguity without an exact taskId match must still be rejected on Android 10.
        List<CrossAppLaunchPolicy.WindowSnapshot> multiInstance = Arrays.asList(
                new CrossAppLaunchPolicy.WindowSnapshot("w-browser", 10, "com.microsoft.emmx", 0, 101, null, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-doc-1", 11, "com.example.doc", 0, 201, null, true, false),
                new CrossAppLaunchPolicy.WindowSnapshot("w-doc-2", 12, "com.example.doc", 0, 202, null, true, true)
        );
        List<CrossAppLaunchPolicy.RootSnapshot> ambiguousFresh = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(999, 10, 0, true, "com.example.doc", "com.example.doc", null, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", null, true),
                new CrossAppLaunchPolicy.RootSnapshot(201, 11, 0, true, "com.example.doc", "com.example.doc", null, true),
                new CrossAppLaunchPolicy.RootSnapshot(202, 12, 0, true, "com.example.doc", "com.example.doc", null, true)
        );
        assertNull(CrossAppLaunchPolicy.findCrossAppHandoff(10, multiInstance, ambiguousFresh, false));
    }

    @Test
    public void android10ReclaimsDisplacedTaskWithoutStackToken() {
        CrossAppLaunchPolicy.WindowSnapshot browser = new CrossAppLaunchPolicy.WindowSnapshot(
                "w-browser", 10, "com.microsoft.emmx", 0, 101, null, true, false);
        CrossAppLaunchPolicy.WindowSnapshot settings = new CrossAppLaunchPolicy.WindowSnapshot(
                "w-settings", 11, "com.android.settings", 0, 202, null, true, false);
        List<CrossAppLaunchPolicy.WindowSnapshot> windows = Arrays.asList(browser, settings);
        List<CrossAppLaunchPolicy.RootSnapshot> roots = Arrays.asList(
                new CrossAppLaunchPolicy.RootSnapshot(202, 10, 0, true, "com.android.settings", "com.android.settings", null, true),
                new CrossAppLaunchPolicy.RootSnapshot(101, 10, 0, true, "com.microsoft.emmx", "com.microsoft.emmx", null, true)
        );

        assertNull(CrossAppLaunchPolicy.findDisplacedTask(settings, windows, roots));

        CrossAppLaunchPolicy.RootSnapshot displaced = CrossAppLaunchPolicy.findDisplacedTask(settings, windows, roots, false);
        assertNotNull(displaced);
        assertEquals(202, displaced.taskId);
        assertEquals(10, displaced.displayId);
        assertNull(displaced.token);
    }
}
