package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class RailRadialMenuLayoutTest {
    @Test public void leftRailFansArcToTheRightWithMiddleOrbFurthestOut() {
        RailRadialMenuLayout.Result result = RailRadialMenuLayout.compute(
                2400, 1600,
                0f, 0f, 2400f, 1500f,
                20f, 600f, 340f, 920f,
                RailRadialMenuLayout.Placement.LEFT_RAIL,
                3, 140f, 48f, 30f, 45f);

        assertEquals(3, result.buttons.size());
        RailRadialMenuLayout.ButtonFrame top = result.buttons.get(0);
        RailRadialMenuLayout.ButtonFrame mid = result.buttons.get(1);
        RailRadialMenuLayout.ButtonFrame bottom = result.buttons.get(2);

        assertTrue("弧形菜单应位于左侧栏卡片右侧", top.circleLeft > 340f && mid.circleLeft > 340f && bottom.circleLeft > 340f);
        assertTrue("中间圆球应比上下圆球更向右凸出形成弧线", mid.centerX > top.centerX + 5f);
        assertEquals("上下圆球水平位置对称", top.centerX, bottom.centerX, 0.5f);
        assertTrue("三颗按钮自上而下排列且不重叠", top.circleBottom < mid.circleTop && mid.circleBottom < bottom.circleTop);
        assertTrue("局部模糊包围盒覆盖所有圆球", result.backdropLeft <= top.circleLeft
                && result.backdropRight >= mid.circleRight
                && result.backdropTop <= top.circleTop
                && result.backdropBottom >= bottom.circleBottom);
    }

    @Test public void rightRailMirrorsArcToTheLeft() {
        RailRadialMenuLayout.Result result = RailRadialMenuLayout.compute(
                2400, 1600,
                0f, 0f, 2400f, 1500f,
                2060f, 600f, 2380f, 920f,
                RailRadialMenuLayout.Placement.RIGHT_RAIL,
                3, 140f, 48f, 30f, 45f);

        assertEquals(3, result.buttons.size());
        RailRadialMenuLayout.ButtonFrame top = result.buttons.get(0);
        RailRadialMenuLayout.ButtonFrame mid = result.buttons.get(1);
        RailRadialMenuLayout.ButtonFrame bottom = result.buttons.get(2);

        assertTrue("右侧栏菜单应位于卡片左侧", top.circleRight < 2060f && mid.circleRight < 2060f && bottom.circleRight < 2060f);
        assertTrue("中间圆球应比上下圆球更向左凸出形成镜像弧线", mid.centerX < top.centerX - 5f);
        assertEquals(top.centerX, bottom.centerX, 0.5f);
    }

    @Test public void topRailFansSmileArcBelowCardAndClampsInsideHorizontalBounds() {
        RailRadialMenuLayout.Result result = RailRadialMenuLayout.compute(
                1080, 2400,
                0f, 0f, 1080f, 2260f,
                24f, 60f, 210f, 220f,
                RailRadialMenuLayout.Placement.TOP_RAIL,
                3, 140f, 48f, 30f, 42f);

        assertEquals(3, result.buttons.size());
        RailRadialMenuLayout.ButtonFrame left = result.buttons.get(0);
        RailRadialMenuLayout.ButtonFrame mid = result.buttons.get(1);
        RailRadialMenuLayout.ButtonFrame right = result.buttons.get(2);

        assertTrue("顶部栏圆球位于卡片下方", left.circleTop > 220f && mid.circleTop > 220f && right.circleTop > 220f);
        assertTrue("中间圆球更低形成向下微笑弧线", mid.centerY > left.centerY + 4f);
        assertEquals(left.centerY, right.centerY, 0.5f);
        assertTrue("靠左边缘卡片的圆球不超出左边界", left.circleLeft >= 30f - 0.5f);
        assertTrue("水平排列顺序正确且不重叠", left.circleRight < mid.circleLeft && mid.circleRight < right.circleLeft);
    }

    @Test public void topAndBottomEdgeCardsStayInsideSafeBoundsWithLabelRoom() {
        float safeTop = 0f, safeBottom = 1360f, edge = 28f, labelH = 44f;
        RailRadialMenuLayout.Result nearTop = RailRadialMenuLayout.compute(
                2400, 1500,
                0f, safeTop, 2400f, safeBottom,
                20f, 10f, 320f, 220f,
                RailRadialMenuLayout.Placement.LEFT_RAIL,
                3, 140f, labelH, edge, 42f);
        RailRadialMenuLayout.Result nearBottom = RailRadialMenuLayout.compute(
                2400, 1500,
                0f, safeTop, 2400f, safeBottom,
                20f, 1180f, 320f, 1360f,
                RailRadialMenuLayout.Placement.LEFT_RAIL,
                3, 140f, labelH, edge, 42f);

        for (RailRadialMenuLayout.ButtonFrame b : nearTop.buttons) {
            assertTrue(b.circleTop >= safeTop + edge - 0.5f);
            assertTrue(b.circleBottom + labelH <= safeBottom - edge + 0.5f);
        }
        for (RailRadialMenuLayout.ButtonFrame b : nearBottom.buttons) {
            assertTrue(b.circleTop >= safeTop + edge - 0.5f);
            assertTrue(b.circleBottom + labelH <= safeBottom - edge + 0.5f);
        }
    }

    @Test public void iconOnlyOrbsKeepComfortableSpacingWithoutLabels() {
        RailRadialMenuLayout.Result leftRail = RailRadialMenuLayout.compute(
                2400, 1080,
                0f, 0f, 2400f, 960f,
                20f, 280f, 340f, 520f,
                RailRadialMenuLayout.Placement.LEFT_RAIL,
                3, 132f, 0f, 33f, 38f);
        assertEquals(3, leftRail.buttons.size());
        float gap01 = leftRail.buttons.get(1).circleTop - leftRail.buttons.get(0).circleBottom;
        float gap12 = leftRail.buttons.get(2).circleTop - leftRail.buttons.get(1).circleBottom;
        assertTrue("纯图标圆钮间距保持自然留白", gap01 > 20f && gap12 > 20f);
    }

    @Test public void emptyOrInvalidGeometryReturnsEmptyResultSafely() {
        RailRadialMenuLayout.Result empty = RailRadialMenuLayout.compute(
                0, 1000, 0f, 0f, 0f, 1000f, 0f, 0f, 100f, 100f,
                RailRadialMenuLayout.Placement.LEFT_RAIL, 3, 140f, 40f, 20f, 30f);
        assertTrue(empty.buttons.isEmpty());
        assertEquals(0, empty.backdropWidth());
        assertEquals(0, empty.backdropHeight());
    }

    @Test public void bottomArcLiesAboveCardWithRoomForLabels() {
        RailRadialMenuLayout.Result result = RailRadialMenuLayout.compute(
                1080, 2400, 0, 0, 1080, 2260, 838, 2020, 1060, 2240,
                RailRadialMenuLayout.Placement.BOTTOM_RAIL, 3, 140, 48, 30, 42);
        for (RailRadialMenuLayout.ButtonFrame button : result.buttons) {
            assertTrue(button.circleBottom + 48 < 2020);
            assertTrue(button.circleRight <= 1050);
        }
        assertTrue(result.buttons.get(1).centerY < result.buttons.get(0).centerY);
    }
}
