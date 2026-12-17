package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ParallelEdgeDropTest {
    @Test public void onlyTheActualEdgeBandsTriggerInsertion() {
        assertEquals(ParallelEdgeDrop.Edge.LEFT, ParallelEdgeDrop.at(20, 400, 1200, 800, 2));
        assertEquals(ParallelEdgeDrop.Edge.RIGHT, ParallelEdgeDrop.at(1180, 400, 1200, 800, 2));
        assertEquals(ParallelEdgeDrop.Edge.TOP, ParallelEdgeDrop.at(500, 10, 1200, 800, 2));
        assertEquals(ParallelEdgeDrop.Edge.BOTTOM, ParallelEdgeDrop.at(500, 790, 1200, 800, 2));
        assertNull(ParallelEdgeDrop.at(500, 400, 1200, 800, 2));
    }

    @Test public void cornersUseTheClosestPhysicalEdge() {
        assertEquals(ParallelEdgeDrop.Edge.LEFT, ParallelEdgeDrop.at(5, 20, 1200, 800, 2));
        assertEquals(ParallelEdgeDrop.Edge.TOP, ParallelEdgeDrop.at(20, 5, 1200, 800, 2));
    }

    @Test public void secondTileFollowsTheCurrentPairDirection() {
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.LEFT, 0, 400, 1200, 800, 2, ParallelLayout.PAIR_AUTO));
        assertEquals(1, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.RIGHT, 1200, 400, 1200, 800, 2, ParallelLayout.PAIR_AUTO));
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.TOP, 500, 0, 800, 1200, 2, ParallelLayout.PAIR_AUTO));
        assertEquals(1, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.BOTTOM, 500, 1200, 800, 1200, 2, ParallelLayout.PAIR_AUTO));
        assertEquals(1, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.LEFT, 0, 1000, 800, 1200, 2, ParallelLayout.PAIR_AUTO));
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.TOP, 500, 0, 1200, 800, 2, ParallelLayout.PAIR_SIDE_BY_SIDE));
    }

    @Test public void thirdTileUsesTheLandscapeLargeSideAndTwoStackedSlots() {
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.LEFT, 0, 700, 1200, 800, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(1, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.RIGHT, 1200, 100, 1200, 800, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(2, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.RIGHT, 1200, 700, 1200, 800, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(1, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.TOP, 1000, 0, 1200, 800, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.BOTTOM, 100, 800, 1200, 800, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(2, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.BOTTOM, 1000, 800, 1200, 800, 3, ParallelLayout.PAIR_AUTO));
    }

    @Test public void thirdTileUsesPortraitTopAndBottomSlots() {
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.RIGHT, 800, 100, 800, 1200, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(2, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.RIGHT, 800, 1000, 800, 1200, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(1, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.BOTTOM, 100, 1200, 800, 1200, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(2, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.BOTTOM, 700, 1200, 800, 1200, 3, ParallelLayout.PAIR_AUTO));
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.TOP, 500, 0, 800, 1200, 3, ParallelLayout.PAIR_AUTO));
    }

    @Test public void fourthTileUsesThePointerQuadrant() {
        assertEquals(0, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.LEFT, 0, 100, 1200, 800, 4, ParallelLayout.PAIR_AUTO));
        assertEquals(1, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.TOP, 1000, 0, 1200, 800, 4, ParallelLayout.PAIR_AUTO));
        assertEquals(2, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.LEFT, 0, 700, 1200, 800, 4, ParallelLayout.PAIR_AUTO));
        assertEquals(3, ParallelEdgeDrop.slot(ParallelEdgeDrop.Edge.BOTTOM, 1000, 800, 1200, 800, 4, ParallelLayout.PAIR_AUTO));
    }
}
