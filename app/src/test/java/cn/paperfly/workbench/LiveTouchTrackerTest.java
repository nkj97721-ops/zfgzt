package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveTouchTrackerTest {
    private static LiveTouchTracker.EventReader event(int actionIndex, long downTime, int source,
            int[] ids, float[] xs, float[] ys, int... tools) {
        return new LiveTouchTracker.EventReader() {
            @Override public int pointerCount() { return ids.length; }
            @Override public int actionIndex() { return actionIndex; }
            @Override public long downTime() { return downTime; }
            @Override public int source() { return source; }
            @Override public int metaState() { return 0; }
            @Override public int buttonState() { return 0; }
            @Override public int pointerId(int index) { return ids[index]; }
            @Override public float x(int index) { return xs[index]; }
            @Override public float y(int index) { return ys[index]; }
            @Override public int toolType(int index) { return tools.length == 0 ? StylusInputPolicy.TOOL_TYPE_FINGER : tools[index]; }
        };
    }

    @Test
    public void singlePointerLifecycleTracksAndClears() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        assertFalse(tracker.hasActivePointers(315));
        assertFalse(tracker.needsCancelBefore(315, LiveTouchTracker.ACTION_DOWN));

        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 1000L, 4098, new int[]{0}, new float[]{120f}, new float[]{240f}));
        assertTrue(tracker.hasActivePointers(315));
        assertTrue(tracker.needsCancelBefore(315, LiveTouchTracker.ACTION_DOWN));
        assertFalse(tracker.needsCancelBefore(315, LiveTouchTracker.ACTION_MOVE));

        // ACTION_MOVE is a no-op transition (zero allocation on hot path)
        assertFalse(LiveTouchTracker.isTrackedTransition(LiveTouchTracker.ACTION_MOVE));
        tracker.recordInjected(315, LiveTouchTracker.ACTION_MOVE, null);
        assertTrue(tracker.hasActivePointers(315));

        tracker.recordInjected(315, LiveTouchTracker.ACTION_UP, null);
        assertFalse(tracker.hasActivePointers(315));
        assertNull(tracker.snapshotCancel(315));
    }

    @Test
    public void multiPointerLeavesRemainingPointerForExactCancel() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        // Finger 0 down -> Finger 1 down -> Finger 0 lifts (reproduces Issue #24: pointer 1 remains)
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 2000L, 4098, new int[]{0}, new float[]{100f}, new float[]{200f}));
        tracker.recordInjected(315, LiveTouchTracker.ACTION_POINTER_DOWN,
                event(1, 2000L, 4098, new int[]{0, 1}, new float[]{100f, 300f}, new float[]{200f, 400f}));
        tracker.recordInjected(315, LiveTouchTracker.ACTION_POINTER_UP,
                event(0, 2000L, 4098, new int[]{0, 1}, new float[]{100f, 320f}, new float[]{200f, 410f}));

        assertTrue(tracker.hasActivePointers(315));
        assertTrue(tracker.needsCancelBefore(315, LiveTouchTracker.ACTION_DOWN));

        // A stale CANCEL containing {0, 1} must NOT match; only {1} matches.
        int[] staleIds = {0, 1};
        assertFalse(tracker.matchesActivePointers(315, staleIds.length, i -> staleIds[i]));
        int[] exactIds = {1};
        assertTrue(tracker.matchesActivePointers(315, exactIds.length, i -> exactIds[i]));

        LiveTouchTracker.CancelSpec spec = tracker.snapshotCancel(315);
        assertNotNull(spec);
        assertEquals(2000L, spec.downTime);
        assertEquals(4098, spec.source);
        assertEquals(1, spec.count);
        assertArrayEquals(new int[]{1}, spec.pointerIds);
        assertArrayEquals(new float[]{320f}, spec.xs, 0.001f);
        assertArrayEquals(new float[]{410f}, spec.ys, 0.001f);

        tracker.clear(315);
        assertFalse(tracker.hasActivePointers(315));
    }

    @Test
    public void splitTouchStartingWithNonZeroPointerIdIsTracked() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        // FLAG_SPLIT_TOUCH can deliver ACTION_DOWN with pointerId[0] == 1
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 3000L, 4098, new int[]{1}, new float[]{899.5f}, new float[]{2055.0f}));

        assertTrue(tracker.needsCancelBefore(315, LiveTouchTracker.ACTION_DOWN));
        LiveTouchTracker.CancelSpec spec = tracker.snapshotCancel(315);
        assertNotNull(spec);
        assertArrayEquals(new int[]{1}, spec.pointerIds);
    }

    @Test
    public void displaysAreIsolatedAndForgetClearsState() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 100L, 4098, new int[]{1}, new float[]{10f}, new float[]{20f}));
        tracker.recordInjected(316, LiveTouchTracker.ACTION_DOWN,
                event(0, 200L, 4098, new int[]{0}, new float[]{30f}, new float[]{40f}));

        tracker.forget(315);
        assertFalse(tracker.hasActivePointers(315));
        assertTrue(tracker.hasActivePointers(316));

        tracker.clearAll();
        assertFalse(tracker.hasActivePointers(316));
    }

    @Test
    public void cancelIndicesForSnapshotExcludesLiftingPointer() {
        assertArrayEquals(new int[]{1},
                LiveTouchTracker.cancelIndicesForSnapshot(LiveTouchTracker.ACTION_POINTER_UP, 2, 0));
        assertArrayEquals(new int[]{0},
                LiveTouchTracker.cancelIndicesForSnapshot(LiveTouchTracker.ACTION_POINTER_UP, 2, 1));
        assertArrayEquals(new int[]{0, 2},
                LiveTouchTracker.cancelIndicesForSnapshot(LiveTouchTracker.ACTION_POINTER_UP, 3, 1));
        assertArrayEquals(new int[0],
                LiveTouchTracker.cancelIndicesForSnapshot(LiveTouchTracker.ACTION_POINTER_UP, 1, 0));
        assertArrayEquals(new int[]{0, 1},
                LiveTouchTracker.cancelIndicesForSnapshot(LiveTouchTracker.ACTION_MOVE, 2, 0));
        assertArrayEquals(new int[0],
                LiveTouchTracker.cancelIndicesForSnapshot(LiveTouchTracker.ACTION_UP, 1, 0));
        assertArrayEquals(new int[0],
                LiveTouchTracker.cancelIndicesForSnapshot(LiveTouchTracker.ACTION_CANCEL, 2, 0));
    }

    @Test
    public void decideHandlesInactiveDisplayTerminalCleanupAndIgnoresNonTerminal() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        // Inactive with no active pointers -> IGNORE everything
        assertEquals(LiveTouchTracker.Action.IGNORE,
                tracker.decide(315, LiveTouchTracker.ACTION_DOWN, false, 1, null));
        assertEquals(LiveTouchTracker.Action.IGNORE,
                tracker.decide(315, LiveTouchTracker.ACTION_UP, false, 1, null));
        assertEquals(LiveTouchTracker.Action.IGNORE,
                tracker.decide(315, LiveTouchTracker.ACTION_CANCEL, false, 1, null));

        // Pointer becomes active while presentable, then display pauses/detaches
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 4000L, 4098, new int[]{1}, new float[]{50f}, new float[]{60f}));
        assertEquals(LiveTouchTracker.Action.IGNORE,
                tracker.decide(315, LiveTouchTracker.ACTION_MOVE, false, 1, null));
        assertEquals(LiveTouchTracker.Action.SYNTHESIZE_CANCEL_ONLY,
                tracker.decide(315, LiveTouchTracker.ACTION_UP, false, 1, null));
        assertEquals(LiveTouchTracker.Action.SYNTHESIZE_CANCEL_ONLY,
                tracker.decide(315, LiveTouchTracker.ACTION_CANCEL, false, 1, null));
    }

    @Test
    public void decideReplacesMismatchedCancelSkipsStrayCancelAndRecoversAfterRejectedUp() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        // Stray CANCEL with no active pointers -> IGNORE
        assertEquals(LiveTouchTracker.Action.IGNORE,
                tracker.decide(315, LiveTouchTracker.ACTION_CANCEL, true, 1, i -> 0));

        // Active pointer 1; rejected UP does NOT call recordInjected, so state stays active
        assertEquals(LiveTouchTracker.Action.INJECT,
                tracker.decide(315, LiveTouchTracker.ACTION_DOWN, true, 1, null));
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 5000L, 4098, new int[]{1}, new float[]{70f}, new float[]{80f}));

        // Mismatched CANCEL (pointer 0 instead of 1) -> SYNTHESIZE_CANCEL_ONLY
        assertEquals(LiveTouchTracker.Action.SYNTHESIZE_CANCEL_ONLY,
                tracker.decide(315, LiveTouchTracker.ACTION_CANCEL, true, 1, i -> 0));
        // Matching CANCEL (pointer 1) -> INJECT directly
        assertEquals(LiveTouchTracker.Action.INJECT,
                tracker.decide(315, LiveTouchTracker.ACTION_CANCEL, true, 1, i -> 1));

        // Next DOWN while pointer 1 is still active -> SYNTHESIZE_CANCEL_THEN_INJECT
        assertEquals(LiveTouchTracker.Action.SYNTHESIZE_CANCEL_THEN_INJECT,
                tracker.decide(315, LiveTouchTracker.ACTION_DOWN, true, 1, null));
        LiveTouchTracker.CancelSpec spec = tracker.snapshotCancel(315);
        assertNotNull(spec);
        assertArrayEquals(new int[]{1}, spec.pointerIds);
        tracker.clear(315);

        // After clearing, next DOWN injects cleanly without another cancel
        assertEquals(LiveTouchTracker.Action.INJECT,
                tracker.decide(315, LiveTouchTracker.ACTION_DOWN, true, 1, null));
    }

    @Test
    public void cancelActiveRetainsStateOnRejectionOrExceptionAndRetriesUntilAccepted() throws Exception {
        LiveTouchTracker tracker = new LiveTouchTracker();
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 6000L, 4098, new int[]{1}, new float[]{90f}, new float[]{100f}));

        // First recovery attempt rejected -> tracker MUST keep pointer 1 for retry
        assertFalse(tracker.cancelActive(315, spec -> {
            assertArrayEquals(new int[]{1}, spec.pointerIds);
            return false;
        }));
        assertTrue(tracker.hasActivePointers(315));
        assertEquals(LiveTouchTracker.Action.SYNTHESIZE_CANCEL_THEN_INJECT,
                tracker.decide(315, LiveTouchTracker.ACTION_DOWN, true, 1, null));

        // Second recovery attempt throws -> tracker MUST still keep pointer 1
        try {
            tracker.cancelActive(315, spec -> { throw new RuntimeException("transient"); });
            fail("Expected exception to propagate");
        } catch (RuntimeException expected) {
            assertEquals("transient", expected.getMessage());
        }
        assertTrue(tracker.hasActivePointers(315));

        // Third recovery attempt accepted -> tracker clears and allows clean DOWN
        assertTrue(tracker.cancelActive(315, spec -> {
            assertArrayEquals(new int[]{1}, spec.pointerIds);
            return true;
        }));
        assertFalse(tracker.hasActivePointers(315));
        assertEquals(LiveTouchTracker.Action.INJECT,
                tracker.decide(315, LiveTouchTracker.ACTION_DOWN, true, 1, null));
    }

    @Test
    public void tracksActiveStylusAndActivityTimestampUntilCleared() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        assertFalse(tracker.hasActiveStylus(315));
        assertEquals(0L, tracker.lastStylusEventTime(315));

        // Finger down does not mark stylus active
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 1000L, InputPolicy.SOURCE_TOUCHSCREEN, new int[]{0}, new float[]{10f}, new float[]{20f}));
        assertFalse(tracker.hasActiveStylus(315));

        // Explicit pen on a combined device marks stylus active and records timestamp
        tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                event(0, 2000L, InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS,
                        new int[]{0}, new float[]{30f}, new float[]{40f}, StylusInputPolicy.TOOL_TYPE_STYLUS));
        assertTrue(tracker.hasActiveStylus(315));
        assertEquals(2000L, tracker.lastStylusEventTime(315));

        tracker.noteStylusActivity(315, 2150L);
        assertEquals(2150L, tracker.lastStylusEventTime(315));

        tracker.recordInjected(315, LiveTouchTracker.ACTION_UP, null);
        assertFalse(tracker.hasActiveStylus(315));
        assertEquals(0L, tracker.lastStylusEventTime(315));
    }

    @Test public void combinedDigitizerAllowsCompleteFingerStreamAndNextDown() {
        for (int raw : new int[]{0x1002, 0x5002, 0x5103}) {
            LiveTouchTracker tracker = new LiveTouchTracker();
            int source = InputPolicy.normalizedPointerSource(raw);
            tracker.recordInjected(315, LiveTouchTracker.ACTION_DOWN,
                    event(0, 1000L, source, new int[]{0}, new float[]{5}, new float[]{8}));
            assertFalse(tracker.hasActiveStylus(315));
            assertFalse(tracker.ignoresTouch(315, false, LiveTouchTracker.ACTION_MOVE, 1010));
            assertFalse(tracker.ignoresTouch(315, false, LiveTouchTracker.ACTION_UP, 1020));
            tracker.recordInjected(315, LiveTouchTracker.ACTION_UP, null);
            assertFalse(tracker.hasActivePointers(315));
            assertFalse(tracker.ignoresTouch(315, false, LiveTouchTracker.ACTION_DOWN, 1030));
        }
    }

    @Test public void pointerUpReclassifiesOnlyRemainingToolsAndClearsPenTime() {
        int source = InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS;
        for (int pen : new int[]{StylusInputPolicy.TOOL_TYPE_STYLUS, StylusInputPolicy.TOOL_TYPE_ERASER,
                StylusInputPolicy.TOOL_TYPE_UNKNOWN}) {
            for (int lifted : new int[]{0, 1}) {
                LiveTouchTracker tracker = new LiveTouchTracker();
                LiveTouchTracker.EventReader pair = event(lifted, 1000L, source,
                        new int[]{4, 9}, new float[]{1, 2}, new float[]{3, 4},
                        pen, StylusInputPolicy.TOOL_TYPE_FINGER);
                tracker.recordInjected(315, LiveTouchTracker.ACTION_POINTER_DOWN, pair);
                assertTrue(tracker.ignoresTouch(315, false, LiveTouchTracker.ACTION_CANCEL, 1010));
                assertFalse(tracker.ignoresTouch(315, true, LiveTouchTracker.ACTION_POINTER_UP, 1020));
                tracker.recordInjected(315, LiveTouchTracker.ACTION_POINTER_UP, pair);
                tracker.noteStylusActivity(315, 1020);
                boolean penRemains = lifted == 1;
                assertEquals(penRemains, tracker.hasActiveStylus(315));
                assertEquals(penRemains ? 1020L : 0L, tracker.lastStylusEventTime(315));
                assertFalse(tracker.ignoresTouch(315, penRemains, LiveTouchTracker.ACTION_MOVE, 1030));
                assertFalse(tracker.ignoresTouch(315, penRemains, LiveTouchTracker.ACTION_UP, 1040));
                tracker.recordInjected(315, LiveTouchTracker.ACTION_UP, null);
                assertFalse(tracker.hasActivePointers(315));
            }
        }
    }

    @Test public void cachedPenStateCannotOutliveDisplayOrSession() {
        LiveTouchTracker tracker = new LiveTouchTracker();
        for (int id : new int[]{315, 316}) {
            tracker.recordInjected(id, LiveTouchTracker.ACTION_DOWN, event(0, 1000L,
                    InputPolicy.SOURCE_TOUCHSCREEN, new int[]{0}, new float[]{0}, new float[]{0},
                    StylusInputPolicy.TOOL_TYPE_STYLUS));
        }
        assertTrue(tracker.hasActiveStylus(315));
        tracker.forget(315);
        assertFalse(tracker.hasActiveStylus(315));
        assertTrue(tracker.hasActiveStylus(316));
        tracker.clearAll();
        assertFalse(tracker.hasActivePointers(316));
    }
}
