package cn.paperfly.workbench;
import org.junit.Test;
import static org.junit.Assert.*;

public final class RailGestureTest {
    @Test public void smallMovementRemainsTap(){RailGesture g=new RailGesture(8);g.begin(100,100);g.move(105,104);assertTrue(g.tap());assertFalse(g.dismiss(200,54,0,400));}
    @Test public void eitherDirectionCanDismiss(){for(int direction:new int[]{-1,1}){RailGesture g=new RailGesture(8);g.begin(100,100);g.move(100+direction*90,103);assertTrue(g.dismiss(200,54,0,400));assertFalse(g.tap());}}
    @Test public void verticalScrollCannotBecomeDismissalWhenFingerDrifts(){RailGesture g=new RailGesture(8);g.begin(100,100);g.move(104,125);g.move(250,300);assertEquals(RailGesture.VERTICAL,g.axis);assertFalse(g.dismiss(200,54,0,400));}
    @Test public void shortHorizontalDragIsNotTapOrDismissal(){RailGesture g=new RailGesture(8);g.begin(100,100);g.move(125,101);assertEquals(RailGesture.HORIZONTAL,g.axis);assertFalse(g.tap());assertFalse(g.dismiss(200,54,0,400));}
    @Test public void ambiguousDiagonalDoesNotTriggerTap(){RailGesture g=new RailGesture(8);g.begin(100,100);g.move(130,130);assertFalse(g.tap());assertFalse(g.dismiss(200,54,0,400));}
    @Test public void inwardMovementCanStartMergeWithoutLongPress(){
        RailGesture left=new RailGesture(8);left.begin(100,100);left.move(125,102);assertTrue(left.towardMain(false));assertFalse(left.towardMain(true));
        RailGesture right=new RailGesture(8);right.begin(300,100);right.move(275,102);assertTrue(right.towardMain(true));assertFalse(right.towardMain(false));
    }
    @Test public void outwardAndVerticalMovementStayOutsideMerge(){
        RailGesture outward=new RailGesture(8);outward.begin(100,100);outward.move(75,102);assertFalse(outward.towardMain(false));
        RailGesture vertical=new RailGesture(8);vertical.begin(100,100);vertical.move(102,130);assertFalse(vertical.towardMain(false));
    }
    @Test public void mergeProgressIsDirectionalAndBounded(){
        RailGesture g=new RailGesture(8);g.begin(100,100);g.move(250,102);assertEquals(.75f,g.mergeProgress(200,false),.0001f);assertEquals(0,g.mergeProgress(200,true),.0001f);
        g.move(500,102);assertEquals(1,g.mergeProgress(200,false),.0001f);
    }

    @Test public void portraitSwipeCanDismissBeforeReachingEitherScreenEdge() {
        for (int direction : new int[]{-1, 1}) {
            RailGesture gesture = new RailGesture(26);
            int start = direction < 0 ? 132 : 1148;
            gesture.begin(start, 1180);
            gesture.move(start + direction * 65, 1182);
            assertFalse(gesture.dismiss(217, 176, 0, 1280));
            gesture.move(start + direction * 117, 1183);
            assertTrue(gesture.dismiss(217, 176, 0, 1280));
        }
    }

    @Test public void plentifulRoomKeepsOrdinaryThresholdAndEdgeTapsKeepSlopProtection() {
        RailGesture gesture = new RailGesture(8);
        gesture.begin(260, 100);
        gesture.move(200, 100);
        assertFalse(gesture.dismiss(220, 70, 0, 400));
        gesture.move(189, 100);
        assertTrue(gesture.dismiss(220, 70, 0, 400));

        gesture.begin(13, 100);
        gesture.move(1, 100);
        assertFalse(gesture.dismiss(220, 70, 0, 400));
    }

    @Test public void topRailDownwardDragStartsMergeAndUpwardSwipeDismissesWithTopEdgeCap() {
        RailGesture merge = new RailGesture(8);
        merge.begin(200, 120);
        merge.move(202, 160);
        assertTrue(merge.towardMainVertical());
        assertFalse(merge.dismissVertical(300, 48, 0));
        assertEquals(.2f, merge.mergeProgressVertical(200), .0001f);

        RailGesture scroll = new RailGesture(8);
        scroll.begin(200, 120);
        scroll.move(260, 122);
        assertEquals(RailGesture.HORIZONTAL, scroll.axis);
        assertFalse(scroll.towardMainVertical());
        assertFalse(scroll.dismissVertical(300, 48, 0));

        RailGesture dismiss = new RailGesture(12);
        dismiss.begin(200, 110);
        dismiss.move(202, 60);
        assertFalse(dismiss.dismissVertical(320, 48, 0));
        dismiss.move(202, 20);
        assertTrue(dismiss.dismissVertical(320, 48, 0));
    }

    @Test public void quickFlickDismissesBelowDistanceThresholdWhileSlowDragOrMicroMoveDoesNot() {
        RailGesture flick = new RailGesture(20);
        flick.begin(260, 400, 0);
        flick.move(230, 402, 16, true, false);
        flick.move(195, 403, 32, true, false);
        assertEquals(RailGesture.HORIZONTAL, flick.axis);
        assertFalse("Pure distance below threshold", flick.pastDismiss(440, 110, 0, 1200));
        assertTrue("Brisk flick should dismiss", flick.dismiss(440, 110, 0, 1200, 650));

        RailGesture slow = new RailGesture(20);
        slow.begin(260, 400, 0);
        slow.move(230, 402, 150, true, false);
        slow.move(195, 403, 300, true, false);
        assertFalse("Slow short drag must not dismiss", slow.dismiss(440, 110, 0, 1200, 650));

        RailGesture micro = new RailGesture(20);
        micro.begin(260, 400, 0);
        micro.move(235, 400, 10, true, false);
        assertFalse("Tiny fast twitch below minFlingDistance must not dismiss", micro.dismiss(440, 110, 0, 1200, 650));
    }

    @Test public void pauseBeforeReleaseOrReverseFlickCancelsDismissal() {
        RailGesture paused = new RailGesture(20);
        paused.begin(260, 400, 0);
        paused.move(195, 400, 25, true, false);
        paused.move(195, 400, 105, true, false);
        assertEquals(0f, paused.velocityX(), .001f);
        assertFalse("Holding finger still clears fling velocity", paused.dismiss(440, 110, 0, 1200, 650));

        RailGesture reversed = new RailGesture(20);
        reversed.begin(300, 400, 0);
        reversed.move(100, 400, 40, true, false);
        reversed.move(145, 400, 70, true, false);
        assertTrue("Still past distance threshold", reversed.pastDismiss(440, 110, 0, 1200));
        assertTrue("Velocity points back toward rail", reversed.velocityX() > 1000f);
        assertFalse("Brisk pull-back cancels dismissal", reversed.dismiss(440, 110, 0, 1200, 650));
    }

    @Test public void nonScrollableRailAcceptsNaturalDiagonalSwipeAndScrollableEliminatesDeadZone() {
        RailGesture nonScrollable = new RailGesture(20);
        nonScrollable.begin(200, 400, 0);
        nonScrollable.move(170, 434, 24, false, false);
        assertEquals(RailGesture.HORIZONTAL, nonScrollable.axis);
        assertTrue(nonScrollable.lockedOutward(false));

        RailGesture straightVertical = new RailGesture(20);
        straightVertical.begin(200, 400, 0);
        straightVertical.move(190, 445, 24, false, false);
        assertEquals(RailGesture.VERTICAL, straightVertical.axis);
        assertFalse(straightVertical.dismiss(440, 110, 0, 1200, 650));

        RailGesture obliqueScrollable = new RailGesture(20);
        obliqueScrollable.begin(200, 400, 0);
        obliqueScrollable.move(170, 425, 24, true, false);
        assertEquals("Previously stuck in 37.5-47.7 deg dead zone", RailGesture.HORIZONTAL, obliqueScrollable.axis);

        RailGesture topNonScrollable = new RailGesture(20);
        topNonScrollable.begin(300, 180, 0);
        topNonScrollable.move(334, 150, 24, false, true);
        assertEquals(RailGesture.VERTICAL, topNonScrollable.axis);
        assertTrue(topNonScrollable.lockedOutwardVertical());
    }

    @Test public void outwardLockPreventsPullBackFromHijackingIntoMergeAndSubtractsSlopJump() {
        RailGesture leftRail = new RailGesture(24);
        leftRail.begin(200, 400, 0);
        leftRail.move(174, 400, 16, true, false);
        assertEquals(RailGesture.HORIZONTAL, leftRail.axis);
        assertEquals(-2f, leftRail.dragDx(), .01f);
        assertTrue(leftRail.lockedOutward(false));
        leftRail.move(215, 400, 40, true, false);
        assertFalse("Pulling past start must not flip to inward merge", leftRail.towardMain(false));

        RailGesture rightRail = new RailGesture(24);
        rightRail.begin(900, 400, 0);
        rightRail.move(926, 400, 16, true, false);
        assertTrue(rightRail.lockedOutward(true));
        rightRail.move(885, 400, 40, true, false);
        assertFalse(rightRail.towardMain(true));

        RailGesture topRail = new RailGesture(24);
        topRail.begin(300, 180, 0);
        topRail.move(300, 154, 16, true, true);
        assertEquals(-2f, topRail.dragDy(), .01f);
        assertTrue(topRail.lockedOutwardVertical());
        topRail.move(300, 195, 40, true, true);
        assertFalse(topRail.towardMainVertical());
    }

    @Test public void topRailQuickFlickAndHistoricalSamplesWorkAccurately() {
        RailGesture topFlick = new RailGesture(20);
        topFlick.begin(300, 220, 0);
        topFlick.sample(300, 200, 10);
        topFlick.sample(300, 175, 20);
        topFlick.move(300, 155, 30, true, true);
        assertEquals(RailGesture.VERTICAL, topFlick.axis);
        assertTrue(topFlick.velocityY() < -2000f);
        assertTrue(topFlick.dismissVertical(360, 100, 0, 650));
    }

    @Test public void confirmedSwipeSurvivesLiftJitterOnAllEdges() {
        for (int sign : new int[]{-1, 1}) {
            RailGesture g = new RailGesture(8);
            g.begin(200, 200, 0);
            g.move(200 + sign * 49, 200, 160, true, false);
            assertTrue(g.pastDismiss(300, 32, 0, 400));
            g.move(200 + sign * 43, 200, 168, true, false);
            assertTrue(g.pastDismiss(300, 32, 0, 400));
            assertTrue(g.dismiss(300, 32, 0, 400, 260));
            g.move(200 + sign * 31, 200, 190, true, false);
            assertFalse(g.dismiss(300, 32, 0, 400, 260));
        }
        RailGesture top = new RailGesture(8);
        top.begin(200, 120, 0);
        top.move(203, 87, 100, true, true);
        assertTrue(top.pastDismissVertical(120, 32, 0));
        top.move(204, 92, 108, true, true);
        assertTrue(top.dismissVertical(120, 32, 0, 260));
        top.move(204, 108, 135, true, true);
        assertFalse(top.dismissVertical(120, 32, 0, 260));
    }

    @Test public void shortFlickWithNoisyLastSampleDismissesButSlowStrokeDoesNot() {
        for (int duration : new int[]{45, 220}) {
            RailGesture top = new RailGesture(8);
            top.begin(200, 120, 0);
            top.move(203, 104, duration, true, true);
            top.move(203, 106, duration + 6, true, true);
            assertEquals(duration == 45, top.dismissVertical(120, 32, 0, 260));
        }
    }

    @Test public void inwardMissKeepsOriginalThresholdAndNewGestureResetsPeak() {
        RailGesture g = new RailGesture(8);
        g.begin(100, 200, 0);
        g.move(150, 200, 300, true, false);
        assertFalse(g.dismissMissedMerge(300, 44, 0, 500, 260));
        g.begin(100, 200, 400);
        g.move(56, 200, 700, true, false);
        assertFalse(g.dismiss(300, 32, 0, 500, 260));
    }

    @Test public void inwardStartCanReverseToDismissOnEitherSideAndTop() {
        for (int sign : new int[]{-1, 1}) {
            RailGesture g = new RailGesture(8);
            g.begin(120, 120, 0);
            g.move(120 - sign * 60, 120, 100, true, false);
            assertTrue(g.towardMain(sign > 0));
            g.move(120 + sign * 28, 120, 500, true, false);
            assertFalse(g.pastDismiss(120, 32, 0, 240));
            assertFalse(g.dismiss(120, 32, 0, 240, 260));
            g.move(120 + sign * 34, 120, 550, true, false);
            assertTrue(g.pastDismiss(120, 32, 0, 240));
            g.move(120 + sign * 29, 120, 558, true, false);
            assertTrue(g.dismiss(120, 32, 0, 240, 260));
        }
        RailGesture top = new RailGesture(8);
        top.begin(120, 120, 0);
        top.move(120, 132, 20, true, true);
        assertTrue(top.towardMainVertical());
        top.move(120, 50, 95, true, true);
        assertTrue(top.pastDismissVertical(120, 32, 0));
        assertTrue(top.dismissVertical(120, 32, 0, 260));
        top.move(120, 110, 160, true, true);
        assertFalse(top.dismissVertical(120, 32, 0, 260));
    }

    @Test public void crossingOriginClearsOldConfirmationEvenAtSameDistance() {
        RailGesture g = new RailGesture(8);
        g.begin(120, 120, 0);
        g.move(155, 120, 100, true, false);
        g.move(91, 120, 500, true, false);
        assertFalse(g.pastDismiss(120, 32, 0, 240));
        assertFalse(g.dismiss(120, 32, 0, 240, 260));
    }

    @Test public void bottomRailDismissesDownwardMergesUpwardAndScrollsHorizontally() {
        RailGesture g = new RailGesture(8);
        g.begin(100, 930, 0, true);
        g.move(102, 978, 80, true, true);
        assertTrue(g.lockedOutwardVertical());
        assertTrue(g.pastDismissVertical(120, 32, 1000));
        assertTrue(g.dismissVertical(120, 32, 1000, 500));
        assertFalse(g.towardMainVertical());
        g.move(102, 868, 160, true, true);
        assertFalse(g.towardMainVertical());
        assertFalse(g.dismissVertical(120, 32, 1000, 500));
        g.begin(100, 930, 0, true);
        g.move(103, 870, 80, true, true);
        assertTrue(g.towardMainVertical());
        assertEquals(.5f, g.mergeProgressVertical(120), .001f);
        assertFalse(g.dismissVertical(120, 32, 1000));
        g.begin(100, 930, 0, true);
        g.move(16, 932, 40, true, true);
        assertEquals(RailGesture.HORIZONTAL, g.axis);
        assertFalse(g.outwardVertical());
        assertFalse(g.towardMainVertical());
    }
}
