package cn.paperfly.workbench;

import cn.paperfly.workbench.ParallelLayout.Axis;
import cn.paperfly.workbench.model.AppTarget;
import cn.paperfly.workbench.model.WindowPlacement;
import cn.paperfly.workbench.model.WorkspaceCard;
import java.util.List;
import java.util.Map;
import org.junit.Test;

import static cn.paperfly.workbench.ParallelLayout.PAIR_AUTO;
import static cn.paperfly.workbench.ParallelLayout.PAIR_SIDE_BY_SIDE;
import static cn.paperfly.workbench.ParallelLayout.PAIR_STACKED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ParallelLayoutTest {
    private static final float EPSILON = .001f;

    @Test public void singleTileFillsWorkAreaToTheTopAndBottomEdges() {
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 1, .5f, .5f, .5f, PAIR_AUTO);

        assertBounds(layout.tile(0), 12, 0, 1188, 800);
        for (Axis axis : Axis.values()) assertNull(layout.divider(axis));
    }

    @Test public void twoTilesFollowTheLongAxis() {
        ParallelLayout landscape = new ParallelLayout(1200, 800, 2, 2, .5f, .5f, .5f, PAIR_AUTO);
        assertBounds(landscape.tile(0), 12, 0, 596, 800);
        assertBounds(landscape.tile(1), 604, 0, 1188, 800);
        assertBounds(landscape.divider(Axis.COLUMNS), 596, 0, 604, 800);
        assertNull(landscape.divider(Axis.ROWS));

        ParallelLayout portrait = new ParallelLayout(800, 1200, 2, 2, .5f, .5f, .5f, PAIR_AUTO);
        assertBounds(portrait.tile(0), 12, 0, 788, 596);
        assertBounds(portrait.tile(1), 12, 604, 788, 1200);
        assertBounds(portrait.divider(Axis.ROWS), 12, 596, 788, 604);
        assertNull(portrait.divider(Axis.COLUMNS));
    }

    @Test public void twoTilesHonorAnExplicitAxisAgainstTheDisplayOrientation() {
        ParallelLayout portrait = new ParallelLayout(800, 1200, 2, 2, .5f, .5f, .5f, PAIR_SIDE_BY_SIDE);
        assertBounds(portrait.tile(0), 12, 0, 396, 1200);
        assertBounds(portrait.tile(1), 404, 0, 788, 1200);
        assertBounds(portrait.divider(Axis.COLUMNS), 396, 0, 404, 1200);
        assertNull(portrait.divider(Axis.ROWS));
        assertNull(portrait.divider(Axis.TRAILING_ROWS));

        ParallelLayout landscape = new ParallelLayout(1200, 800, 2, 2, .5f, .5f, .5f, PAIR_STACKED);
        assertBounds(landscape.tile(0), 12, 0, 1188, 396);
        assertBounds(landscape.tile(1), 12, 404, 1188, 800);
        assertBounds(landscape.divider(Axis.ROWS), 12, 396, 1188, 404);
        assertNull(landscape.divider(Axis.COLUMNS));
        assertNull(landscape.divider(Axis.TRAILING_ROWS));
    }

    @Test public void threeTilesHaveNoDividerThroughTheSpanningTile() {
        ParallelLayout landscape = new ParallelLayout(1200, 800, 2, 3, .5f, .5f, .5f, PAIR_STACKED);
        assertBounds(landscape.tile(0), 12, 0, 596, 800);
        assertBounds(landscape.tile(1), 604, 0, 1188, 396);
        assertBounds(landscape.tile(2), 604, 404, 1188, 800);
        assertBounds(landscape.divider(Axis.TRAILING_ROWS), 604, 396, 1188, 404);
        assertNull(landscape.divider(Axis.ROWS));

        ParallelLayout portrait = new ParallelLayout(800, 1200, 2, 3, .5f, .5f, .5f, PAIR_SIDE_BY_SIDE);
        assertBounds(portrait.tile(0), 12, 0, 788, 596);
        assertBounds(portrait.tile(1), 12, 604, 396, 1200);
        assertBounds(portrait.tile(2), 404, 604, 788, 1200);
        assertBounds(portrait.divider(Axis.COLUMNS), 396, 604, 404, 1200);
        assertNull(portrait.divider(Axis.TRAILING_ROWS));
    }

    @Test public void fourTilesUseIndependentRowsAndSharedColumns() {
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 4, .37f, .63f, .42f, PAIR_AUTO);
        assertEquals(4, layout.tileCount());
        StageLayout.Bounds column = layout.divider(Axis.COLUMNS);
        StageLayout.Bounds row = layout.divider(Axis.ROWS);
        StageLayout.Bounds trailingRow = layout.divider(Axis.TRAILING_ROWS);
        float columnFraction = layout.fractionFor(Axis.COLUMNS, (column.left + column.right) / 2);
        float rowFraction = layout.fractionFor(Axis.ROWS, (row.top + row.bottom) / 2);
        float trailingFraction = layout.fractionFor(Axis.TRAILING_ROWS, (trailingRow.top + trailingRow.bottom) / 2);
        assertEquals(.37f, columnFraction, EPSILON);
        assertEquals(.63f, rowFraction, EPSILON);
        assertEquals(.42f, trailingFraction, EPSILON);
        assertEquals(.28f, layout.fractionFor(Axis.COLUMNS, 0), EPSILON);
        assertEquals(.72f, layout.fractionFor(Axis.COLUMNS, 1200), EPSILON);
        assertEquals(.28f, layout.fractionFor(Axis.ROWS, 0), EPSILON);
        assertEquals(.72f, layout.fractionFor(Axis.TRAILING_ROWS, 800), EPSILON);
        assertEquals(8, column.width(), EPSILON);
        assertEquals(8, row.height(), EPSILON);
        assertEquals(column.left, row.right, EPSILON);
        assertEquals(column.right, trailingRow.left, EPSILON);
        assertTrue(trailingRow.bottom < row.top);

        ParallelLayout rebuilt = new ParallelLayout(1200, 800, 2, 4, columnFraction, rowFraction,
                trailingFraction, PAIR_STACKED);
        assertBounds(rebuilt.tile(0), 12, 0, column.left, row.top);
        assertBounds(rebuilt.tile(1), column.right, 0, 1188, trailingRow.top);
        assertBounds(rebuilt.tile(2), 12, row.bottom, column.left, 800);
        assertBounds(rebuilt.tile(3), column.right, trailingRow.bottom, 1188, 800);
    }

    @Test public void dividerTracksReachIntoBothAdjacentTilesWithoutWideningGutters() {
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 4, .5f, .5f, .5f, PAIR_AUTO);

        assertBounds(layout.divider(Axis.COLUMNS), 596, 0, 604, 800);
        assertBounds(layout.dividerHit(Axis.COLUMNS), 564, 0, 636, 800);
        assertBounds(layout.dividerHit(Axis.ROWS), 12, 364, 596, 436);
        assertBounds(layout.dividerHit(Axis.TRAILING_ROWS), 604, 364, 1188, 436);
        assertEquals(Axis.COLUMNS, layout.dividerAt(565, 140));
        assertEquals(Axis.COLUMNS, layout.dividerAt(635, 140));
        assertEquals(Axis.ROWS, layout.dividerAt(180, 365));
        assertEquals(Axis.ROWS, layout.dividerAt(180, 435));
        assertEquals(Axis.TRAILING_ROWS, layout.dividerAt(920, 365));
        assertEquals(Axis.TRAILING_ROWS, layout.dividerAt(920, 435));
        assertNull(layout.dividerAt(563, 140));
        assertNull(layout.dividerAt(637, 140));
        assertNull(layout.dividerAt(180, 437));
        assertNull(layout.dividerAt(920, 363));
    }

    @Test public void dividerJunctionUsesTheVisibleGutterThenTheClosestAxis() {
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 4, .5f, .5f, .5f, PAIR_AUTO);

        assertEquals(Axis.COLUMNS, layout.dividerAt(600, 400));
        assertEquals(Axis.ROWS, layout.dividerAt(588, 398));
        assertEquals(Axis.TRAILING_ROWS, layout.dividerAt(612, 402));
        assertEquals(Axis.COLUMNS, layout.dividerAt(590, 416));
        assertEquals(Axis.ROWS, layout.dividerAt(579, 411));
        assertEquals(Axis.TRAILING_ROWS, layout.dividerAt(621, 411));
        assertEquals(Axis.COLUMNS, layout.dividerAt(573, 435));
        assertEquals(Axis.ROWS, layout.dividerAt(568, 429));
        assertEquals(Axis.TRAILING_ROWS, layout.dividerAt(632, 371));
    }

    @Test public void touchPaddingDoesNotExtendDividersAcrossSpanningTiles() {
        ParallelLayout landscape = new ParallelLayout(1200, 800, 2, 3, .5f, .5f, .5f, PAIR_AUTO);
        assertNull(landscape.dividerAt(300, 400));
        assertEquals(Axis.TRAILING_ROWS, landscape.dividerAt(900, 414));

        ParallelLayout portrait = new ParallelLayout(800, 1200, 2, 3, .5f, .5f, .5f, PAIR_AUTO);
        assertNull(portrait.dividerAt(400, 300));
        assertEquals(Axis.COLUMNS, portrait.dividerAt(414, 900));
        assertEquals(Axis.ROWS, portrait.dividerAt(400, 600));

        ParallelLayout single = new ParallelLayout(800, 1200, 2, 1, .5f, .5f, .5f, PAIR_AUTO);
        assertNull(single.dividerAt(400, 600));
    }

    @Test public void resizeClampsAndTransientEmptyWorkAreaStaysInBounds() {
        assertEquals(.28f, ParallelLayout.clampFraction(-1), EPSILON);
        assertEquals(.72f, ParallelLayout.clampFraction(2), EPSILON);
        assertEquals(.5f, ParallelLayout.clampFraction(Float.NaN), EPSILON);
        assertEquals(.5f, ParallelLayout.clampFraction(Float.POSITIVE_INFINITY), EPSILON);

        ParallelLayout layout = new ParallelLayout(11, 2, 3, 4, .28f, .72f, .5f, PAIR_AUTO);
        for (int i = 0; i < 4; i++) {
            StageLayout.Bounds tile = layout.tile(i);
            assertTrue(tile.width() > 0 && tile.height() > 0);
            assertTrue(tile.left >= 0 && tile.right <= 11 && tile.top >= 0 && tile.bottom <= 2);
        }
        ParallelLayout empty = new ParallelLayout(0, 0, 3, 0, .5f, .5f, .5f, PAIR_AUTO);
        for (Axis axis : Axis.values()) assertNull(empty.divider(axis));
    }

    @Test public void ordinaryPanedDragsTrackTheRequestedFraction() {
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 4, .5f, .5f, .5f, PAIR_AUTO);
        for (Axis axis : Axis.values()) {
            assertEquals(.28f, layout.constrainedFraction(axis, -1), EPSILON);
            assertEquals(.42f, layout.constrainedFraction(axis, .42f), EPSILON);
            assertEquals(.72f, layout.constrainedFraction(axis, 2), EPSILON);
        }
    }

    @Test public void extremeWideAndTallPanesResistOnlyTheEndOfADrag() {
        ParallelLayout wide = new ParallelLayout(1800, 600, 2, 2, .5f, .5f, .5f, PAIR_STACKED);
        ParallelLayout tall = new ParallelLayout(600, 1800, 2, 2, .5f, .5f, .5f, PAIR_SIDE_BY_SIDE);
        assertSoftLimit(wide, Axis.ROWS);
        assertSoftLimit(tall, Axis.COLUMNS);
    }

    @Test public void resistanceStartsAtAnAlreadyExtremeCommittedGutter() {
        ParallelLayout squeezedTop = new ParallelLayout(1800, 600, 2, 2, .5f, .3f, .5f, PAIR_STACKED);
        ParallelLayout squeezedBottom = new ParallelLayout(1800, 600, 2, 2, .5f, .7f, .5f, PAIR_STACKED);

        StageLayout.Bounds gutter = squeezedTop.divider(Axis.ROWS);
        float anchor = squeezedTop.fractionFor(Axis.ROWS, (gutter.top + gutter.bottom) / 2);
        assertEquals(.3f, squeezedTop.constrainedFraction(Axis.ROWS, anchor), EPSILON);
        assertEquals(.292f, squeezedTop.constrainedFraction(Axis.ROWS, .28f), EPSILON);
        assertEquals(.32f, squeezedTop.constrainedFraction(Axis.ROWS, .32f), EPSILON);
        assertEquals(.7f, squeezedBottom.constrainedFraction(Axis.ROWS, .7f), EPSILON);
        assertEquals(.708f, squeezedBottom.constrainedFraction(Axis.ROWS, .72f), EPSILON);
        assertEquals(.68f, squeezedBottom.constrainedFraction(Axis.ROWS, .68f), EPSILON);
    }

    @Test public void resistanceUsesOnlyTilesTouchingTheDivider() {
        ParallelLayout threePortrait = new ParallelLayout(800, 1200, 2, 3, .5f, .5f, .5f, PAIR_AUTO);
        assertEquals(.28f, threePortrait.constrainedFraction(Axis.COLUMNS, .28f), EPSILON);

        ParallelLayout tallLowerPair = new ParallelLayout(800, 1200, 2, 3, .5f, .3f, .5f, PAIR_AUTO);
        assertTrue(tallLowerPair.constrainedFraction(Axis.COLUMNS, .28f) > .28f);

        ParallelLayout unequalColumns = new ParallelLayout(1200, 600, 2, 4, .72f, .5f, .5f, PAIR_AUTO);
        assertEquals(.34f, unequalColumns.constrainedFraction(Axis.ROWS, .28f), EPSILON);
        assertEquals(.28f, unequalColumns.constrainedFraction(Axis.TRAILING_ROWS, .28f), EPSILON);
    }

    @Test public void freeformMembersFillTheirParallelTileWithoutChangingSavedPositions() {
        WindowPlacement placement = new WindowPlacement(.08f, .06f, .84f, .88f);
        AppTarget video = new AppTarget("example.video/.Video");
        AppTarget calculator = new AppTarget("example.calc/.Calc");
        WorkspaceCard card = new WorkspaceCard("pair", List.of(video, calculator),
                video.id, .5f, 0, true, Map.of(video.id, placement));
        int gap = 2 * ParallelLayout.MEMBER_GUTTER_DP;
        StageLayout.Bounds wide = new StageLayout.Bounds(20, 16, 620, 416);
        assertBounds(ParallelLayout.member(wide, 0, card, gap), 20, 16, 317, 416);
        assertBounds(ParallelLayout.member(wide, 1, card, gap), 323, 16, 620, 416);
        StageLayout.Bounds tall = new StageLayout.Bounds(20, 16, 420, 616);
        assertBounds(ParallelLayout.member(tall, 0, card, gap), 20, 16, 420, 313);
        assertBounds(ParallelLayout.member(tall, 1, card, gap), 20, 319, 420, 616);
        assertTrue(card.effectiveFreeform());
        assertEquals(placement, card.placements.get(video.id));
    }

    @Test public void fourTopThreePlacesThreeTilesOnTopAndOneWideTileOnBottom() {
        float[] fractions = new float[]{1f / 3f, .5f, .5f, 2f / 3f, 2f / 3f};
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 4, fractions, PAIR_AUTO, ParallelLayout.Preset.FOUR_TOP_THREE);
        assertEquals(4, layout.tileCount());
        assertEquals(ParallelLayout.Preset.FOUR_TOP_THREE, layout.preset());
        // Top 3 tiles share the top half; bottom tile spans full width.
        assertEquals(layout.tile(0).bottom, layout.tile(1).bottom, EPSILON);
        assertEquals(layout.tile(1).bottom, layout.tile(2).bottom, EPSILON);
        assertEquals(12, layout.tile(3).left, EPSILON);
        assertEquals(1188, layout.tile(3).right, EPSILON);
        assertTrue(layout.tile(3).width() > layout.tile(0).width() * 2.5f);
        assertTrue(layout.divider(Axis.ROWS) != null);
        assertTrue(layout.divider(Axis.COLUMNS) != null);
        assertTrue(layout.divider(Axis.SECOND_COLUMNS) != null);
        assertNull(layout.divider(Axis.TRAILING_ROWS));
        assertNull(layout.divider(Axis.SECOND_ROWS));
    }

    @Test public void threeColumnsSplitsWidthIntoThreeEqualPanes() {
        float[] fractions = new float[]{1f / 3f, .5f, .5f, 2f / 3f, 2f / 3f};
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 3, fractions, PAIR_AUTO, ParallelLayout.Preset.THREE_COLUMNS);
        assertEquals(3, layout.tileCount());
        assertEquals(layout.tile(0).width(), layout.tile(1).width(), 1f);
        assertEquals(layout.tile(1).width(), layout.tile(2).width(), 1f);
        assertEquals(800, layout.tile(0).height(), EPSILON);
        assertTrue(layout.divider(Axis.COLUMNS) != null);
        assertTrue(layout.divider(Axis.SECOND_COLUMNS) != null);
        assertNull(layout.divider(Axis.ROWS));
    }

    @Test public void fourLeftMainPlacesOneTallTileLeftAndThreeStackedRight() {
        float[] fractions = new float[]{.5f, .5f, 1f / 3f, 2f / 3f, 2f / 3f};
        ParallelLayout layout = new ParallelLayout(1200, 800, 2, 4, fractions, PAIR_AUTO, ParallelLayout.Preset.FOUR_LEFT_MAIN);
        assertEquals(4, layout.tileCount());
        assertEquals(800, layout.tile(0).height(), EPSILON);
        assertEquals(layout.tile(1).left, layout.tile(2).left, EPSILON);
        assertEquals(layout.tile(2).left, layout.tile(3).left, EPSILON);
        assertTrue(layout.divider(Axis.COLUMNS) != null);
        assertTrue(layout.divider(Axis.TRAILING_ROWS) != null);
        assertTrue(layout.divider(Axis.SECOND_ROWS) != null);
    }

    private static void assertSoftLimit(ParallelLayout layout, Axis axis) {
        assertEquals(.34f, layout.constrainedFraction(axis, .28f), EPSILON);
        assertEquals(.372f, layout.constrainedFraction(axis, .36f), EPSILON);
        assertEquals(.38f, layout.constrainedFraction(axis, .38f), EPSILON);
        assertEquals(.39f, layout.constrainedFraction(axis, .39f), EPSILON);
        assertEquals(.62f, layout.constrainedFraction(axis, .62f), EPSILON);
        assertEquals(.66f, layout.constrainedFraction(axis, .72f), EPSILON);
    }

    private static void assertBounds(StageLayout.Bounds actual, float left, float top, float right,
            float bottom) {
        assertEquals(left, actual.left, EPSILON);
        assertEquals(top, actual.top, EPSILON);
        assertEquals(right, actual.right, EPSILON);
        assertEquals(bottom, actual.bottom, EPSILON);
    }
}
