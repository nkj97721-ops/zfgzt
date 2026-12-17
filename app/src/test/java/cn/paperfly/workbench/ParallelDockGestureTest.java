package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ParallelDockGestureTest {
    @Test public void upwardSwipeClaimsAndRevealsTheDock() {
        ParallelDockGesture gesture = new ParallelDockGesture(8, 28);
        gesture.begin(100, 200);
        assertFalse(gesture.move(100, 190));
        assertTrue(gesture.move(102, 160));
        assertTrue(gesture.claimed());
        assertTrue(gesture.finish());
        assertFalse(gesture.claimed());
    }

    @Test public void tapAndHorizontalScrollDoNotReveal() {
        ParallelDockGesture tap = new ParallelDockGesture(8, 28);
        tap.begin(100, 200);
        assertFalse(tap.move(102, 198));
        assertFalse(tap.finish());

        ParallelDockGesture horizontal = new ParallelDockGesture(8, 28);
        horizontal.begin(100, 200);
        assertFalse(horizontal.move(150, 198));
        assertFalse(horizontal.finish());
    }

    @Test public void downwardSwipeAndCancelDoNotReveal() {
        ParallelDockGesture down = new ParallelDockGesture(8, 28);
        down.begin(100, 100);
        assertFalse(down.move(100, 160));
        assertFalse(down.finish());

        ParallelDockGesture cancelled = new ParallelDockGesture(8, 28);
        cancelled.begin(100, 200);
        assertTrue(cancelled.move(100, 160));
        cancelled.cancel();
        assertFalse(cancelled.claimed());
        assertFalse(cancelled.finish());
    }
}
