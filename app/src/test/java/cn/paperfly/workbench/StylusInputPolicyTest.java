package cn.paperfly.workbench;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class StylusInputPolicyTest {

    @Test
    public void palmStreamIsIgnoredWhileStylusStrokeIsActive() {
        long t0 = 10_000L;
        // Active stylus stroke on window: palm DOWN, MOVE, CANCEL, UP must all be ignored.
        assertEquals(StylusInputPolicy.StreamDecision.IGNORE,
                StylusInputPolicy.decideStream(true, true, t0, false, StylusInputPolicy.ACTION_DOWN, t0 + 10));
        assertEquals(StylusInputPolicy.StreamDecision.IGNORE,
                StylusInputPolicy.decideStream(true, true, t0, false, StylusInputPolicy.ACTION_MOVE, t0 + 18));
        assertEquals(StylusInputPolicy.StreamDecision.IGNORE,
                StylusInputPolicy.decideStream(true, true, t0, false, StylusInputPolicy.ACTION_CANCEL, t0 + 20));
        assertEquals(StylusInputPolicy.StreamDecision.IGNORE,
                StylusInputPolicy.decideStream(true, true, t0, false, StylusInputPolicy.ACTION_UP, t0 + 25));

        // Ongoing stylus MOVE and UP must still be forwarded.
        assertEquals(StylusInputPolicy.StreamDecision.FORWARD,
                StylusInputPolicy.decideStream(true, true, t0, true, StylusInputPolicy.ACTION_MOVE, t0 + 30));
        assertEquals(StylusInputPolicy.StreamDecision.FORWARD,
                StylusInputPolicy.decideStream(true, true, t0, true, StylusInputPolicy.ACTION_UP, t0 + 40));
    }

    @Test
    public void fingerDownRecoversAfterStaleStylusTimeoutAndWorksNormallyWhenIdle() {
        long t0 = 10_000L;
        // Normal finger touch when not stylus-active.
        assertEquals(StylusInputPolicy.StreamDecision.FORWARD,
                StylusInputPolicy.decideStream(false, false, 0L, false, StylusInputPolicy.ACTION_DOWN, t0));
        assertEquals(StylusInputPolicy.StreamDecision.FORWARD,
                StylusInputPolicy.decideStream(true, false, 0L, true, StylusInputPolicy.ACTION_DOWN, t0 + 5));

        // If stylus UP was somehow lost, a fresh finger DOWN after timeout recovers interaction.
        assertEquals(StylusInputPolicy.StreamDecision.FORWARD,
                StylusInputPolicy.decideStream(true, true, t0, false, StylusInputPolicy.ACTION_DOWN,
                        t0 + StylusInputPolicy.STYLUS_STALE_TIMEOUT_MS));
        // Non-DOWN events never break out on timeout alone.
        assertEquals(StylusInputPolicy.StreamDecision.IGNORE,
                StylusInputPolicy.decideStream(true, true, t0, false, StylusInputPolicy.ACTION_MOVE,
                        t0 + StylusInputPolicy.STYLUS_STALE_TIMEOUT_MS + 500));
    }

    @Test
    public void combinedSourceUsesExplicitToolTypeBeforeSourceFallback() {
        int combinedStylus = InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS;
        int lenovoPenSource = InputPolicy.SOURCE_KEYBOARD | combinedStylus;

        // Explicit finger/palm tool types on a stylus-capable device must NOT be misclassified as stylus.
        assertFalse(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_FINGER, combinedStylus));
        assertFalse(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_FINGER, lenovoPenSource));
        assertFalse(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_PALM, combinedStylus));
        assertFalse(StylusInputPolicy.isStylusOrPalmPointer(StylusInputPolicy.TOOL_TYPE_FINGER, combinedStylus));
        assertTrue(StylusInputPolicy.isStylusOrPalmPointer(StylusInputPolicy.TOOL_TYPE_PALM, combinedStylus));

        // Explicit stylus/eraser tool types are always stylus regardless of source.
        assertTrue(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_STYLUS, InputPolicy.SOURCE_TOUCHSCREEN));
        assertTrue(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_ERASER, InputPolicy.SOURCE_TOUCHSCREEN));
        assertTrue(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_STYLUS, lenovoPenSource));

        // Only TOOL_TYPE_UNKNOWN falls back to source capability bits.
        assertTrue(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_UNKNOWN, InputPolicy.SOURCE_STYLUS));
        assertTrue(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_UNKNOWN, lenovoPenSource));
        assertFalse(StylusInputPolicy.isStylusPointer(StylusInputPolicy.TOOL_TYPE_UNKNOWN, InputPolicy.SOURCE_TOUCHSCREEN));
    }

    @Test
    public void edgeAndMultitouchGesturesBypassStylusPalmAndActiveStylusSession() {
        int combinedStylus = InputPolicy.SOURCE_TOUCHSCREEN | InputPolicy.SOURCE_STYLUS;
        assertTrue(StylusInputPolicy.shouldBypassEdgeGesture(
                StylusInputPolicy.TOOL_TYPE_STYLUS, InputPolicy.SOURCE_TOUCHSCREEN, false));
        assertTrue(StylusInputPolicy.shouldBypassEdgeGesture(
                StylusInputPolicy.TOOL_TYPE_ERASER, InputPolicy.SOURCE_TOUCHSCREEN, false));
        assertTrue(StylusInputPolicy.shouldBypassEdgeGesture(
                StylusInputPolicy.TOOL_TYPE_UNKNOWN, InputPolicy.SOURCE_STYLUS, false));
        // Finger/palm on a combined device without active stylus should NOT bypass edge gesture.
        assertFalse(StylusInputPolicy.shouldBypassEdgeGesture(
                StylusInputPolicy.TOOL_TYPE_FINGER, combinedStylus, false));
        assertFalse(StylusInputPolicy.shouldBypassEdgeGesture(
                StylusInputPolicy.TOOL_TYPE_FINGER, InputPolicy.SOURCE_TOUCHSCREEN, false));
        // While another window has an active stylus stroke, palm/finger entering from the edge MUST bypass.
        assertTrue(StylusInputPolicy.shouldBypassEdgeGesture(
                StylusInputPolicy.TOOL_TYPE_FINGER, InputPolicy.SOURCE_TOUCHSCREEN, true));
        assertTrue(StylusInputPolicy.shouldBypassEdgeGesture(
                StylusInputPolicy.TOOL_TYPE_PALM, InputPolicy.SOURCE_TOUCHSCREEN, true));

        assertTrue(StylusInputPolicy.shouldBypassMultitouchGesture(true, false));
        assertTrue(StylusInputPolicy.shouldBypassMultitouchGesture(false, true));
        assertFalse(StylusInputPolicy.shouldBypassMultitouchGesture(false, false));

        assertTrue(StylusInputPolicy.isStylusOrPalmTool(StylusInputPolicy.TOOL_TYPE_STYLUS));
        assertTrue(StylusInputPolicy.isStylusOrPalmTool(StylusInputPolicy.TOOL_TYPE_ERASER));
        assertTrue(StylusInputPolicy.isStylusOrPalmTool(StylusInputPolicy.TOOL_TYPE_PALM));
        assertFalse(StylusInputPolicy.isStylusOrPalmTool(StylusInputPolicy.TOOL_TYPE_FINGER));
    }

    @Test public void palmNeverReachesViewGroupOrClearsTheStroke() {
        StylusInputPolicy.DispatchGuard guard = new StylusInputPolicy.DispatchGuard();
        guard.pen(0, 13, 100, 100);
        assertTrue(guard.consume(StylusInputPolicy.ACTION_DOWN, 6, 110, 110, false));
        assertTrue(guard.consume(StylusInputPolicy.ACTION_MOVE, 6, 110, 112, false));
        assertTrue(guard.consume(StylusInputPolicy.ACTION_CANCEL, 6, 110, 113, false));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_MOVE, 13, 100, 120, false));
        assertTrue(guard.ownedByOther(1, 120));
        guard.finish(1);
        assertTrue(guard.active(130));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_UP, 13, 100, 140, false));
        guard.finish(0);
        assertFalse(guard.filtering());
    }

    @Test public void mixedPointersStayTogetherAndRejectedTailCannotCancelNextFinger() {
        StylusInputPolicy.DispatchGuard guard = new StylusInputPolicy.DispatchGuard();
        guard.pen(0, 13, 100, 100);
        assertFalse(guard.consume(StylusInputPolicy.ACTION_POINTER_DOWN, 13, 100, 102, false));
        assertTrue(guard.consume(StylusInputPolicy.ACTION_DOWN, 6, 105, 105, false));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_POINTER_UP, 13, 100, 110, false));
        guard.finish(0);
        assertFalse(guard.active(111));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_MOVE, 13, 100, 115, false));
        assertTrue(guard.consume(StylusInputPolicy.ACTION_UP, 6, 105, 120, false));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_UP, 13, 100, 125, false));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_DOWN, 6, 130, 130, false));
    }

    @Test public void separateGestureOnSameDeviceAndStaleStrokeRecover() {
        StylusInputPolicy.DispatchGuard guard = new StylusInputPolicy.DispatchGuard();
        guard.pen(7, 13, 100, 100);
        assertTrue(guard.consume(StylusInputPolicy.ACTION_DOWN, 13, 110, 110, false));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_MOVE, 13, 100, 111, false));
        assertTrue(guard.consume(StylusInputPolicy.ACTION_CANCEL, 13, 110, 112, false));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_DOWN, 13, 120, 120, true));
        guard.pen(7, 13, 120, 151);
        assertTrue(guard.active(2150));
        assertFalse(guard.active(2151));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_DOWN, 6, 2151, 2151, false));
        assertFalse(guard.consume(StylusInputPolicy.ACTION_UP, 6, 2151, 2161, false));
    }

    @Test public void predictiveBackRemembersPenUntilInvokeOrCancel() {
        StylusInputPolicy.BackGuard back = new StylusInputPolicy.BackGuard();
        assertTrue(back.start(true));
        assertTrue(back.invoke(false));
        assertFalse(back.invoke(false));
        assertTrue(back.start(true));
        back.cancel();
        assertFalse(back.invoke(false));
        assertFalse(back.start(false));
        assertTrue(back.invoke(true));
        assertTrue(back.invoke(true)); // API 33 has no 'started' callback
        assertFalse(back.invoke(false));
    }

    @Test public void letterboxCoordinatesStayInsideCanvasWithoutMovingInteriorSamples() {
        StageLayout.CoverCrop crop = StageLayout.coverCrop(600, 1000, 2000, 1000);
        assertFalse(crop.opaque);
        assertEquals(0f, StylusInputPolicy.clampToCanvas((20 - crop.translateY) / crop.scaleY, 1000), .01f);
        assertEquals(500f, StylusInputPolicy.clampToCanvas((500 - crop.translateY) / crop.scaleY, 1000), .01f);
        assertEquals(999f, StylusInputPolicy.clampToCanvas((980 - crop.translateY) / crop.scaleY, 1000), .01f);
        assertEquals(24.75f, StylusInputPolicy.clampToCanvas(24.75f, 1000), 0f);
    }
}
