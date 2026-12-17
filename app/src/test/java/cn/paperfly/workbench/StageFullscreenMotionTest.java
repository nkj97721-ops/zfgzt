package cn.paperfly.workbench;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StageFullscreenMotionTest {
    @Test public void sceneInsetChangeKeepsRailEdgesInTheSameScreenPosition() {
        StageFullscreenMotion motion = new StageFullscreenMotion();
        motion.begin(true, 12, 24, 56, 400);
        assertEquals(12, motion.shiftX(0));
        assertEquals(24, motion.shiftY(0));
        motion.layoutApplied(motion.shiftY(0), 8, 420);

        assertEquals(80, motion.railTop(8), 0);
        assertEquals(424, motion.railBottom(420), 0);
        assertTrue(motion.step(.016));
        assertTrue(motion.railTop(8) < 80);
        for (int frame = 0; frame < 120 && motion.active(); frame++) motion.step(.016);
        assertFalse(motion.active());
        assertEquals(8, motion.railTop(8), 0);
        assertEquals(420, motion.railBottom(420), 0);
        assertEquals(1, motion.progress(), 0);
    }

    @Test public void reversingMidflightPreservesTheCurrentScreenPoseAndOpacity() {
        StageFullscreenMotion motion = new StageFullscreenMotion();
        motion.begin(true, 12, 24, 56, 400);
        motion.layoutApplied(motion.shiftY(0), 8, 420);
        motion.step(.04);
        float visibleTop = motion.railTop(8);
        float visibleBottom = motion.railBottom(420);
        float progress = motion.progress();

        motion.begin(false, 0, 0, 8, 420);
        motion.layoutApplied(motion.shiftY(24), 56, 400);

        assertEquals(visibleTop, motion.railTop(56) + 24, .001f);
        assertEquals(visibleBottom, motion.railBottom(400) + 24, .001f);
        assertEquals(progress, motion.progress(), 0);
        for (int frame = 0; frame < 120 && motion.active(); frame++) motion.step(.016);
        assertFalse(motion.active());
        assertEquals(0, motion.progress(), 0);
    }

    @Test public void settlingWhileBackgroundedDoesNotReplayWhenLayoutReturns() {
        StageFullscreenMotion motion = new StageFullscreenMotion();
        motion.begin(true, 12, 24, 56, 400);
        motion.finish();

        assertFalse(motion.layoutApplied(motion.shiftY(0), 8, 420));
        assertFalse(motion.active());
        assertEquals(1, motion.progress(), 0);
        assertEquals(8, motion.railTop(8), 0);
    }

    @Test public void snappingToRestoredFullscreenStartsFromFullProgressWhenExiting() {
        StageFullscreenMotion motion = new StageFullscreenMotion();
        motion.snap(true);
        assertFalse(motion.active());
        assertEquals(1, motion.progress(), 0);

        motion.begin(false, 0, 0, 8, 420);
        motion.layoutApplied(motion.shiftY(24), 56, 400);
        assertEquals(1, motion.progress(), 0);
        assertTrue(motion.step(.016));
        assertTrue(motion.progress() < 1f);
        for (int frame = 0; frame < 120 && motion.active(); frame++) motion.step(.016);
        assertFalse(motion.active());
        assertEquals(0, motion.progress(), 0);
    }
}
