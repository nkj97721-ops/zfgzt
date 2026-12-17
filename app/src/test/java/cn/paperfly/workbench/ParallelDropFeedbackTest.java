package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public final class ParallelDropFeedbackTest {
    @Test public void replacementUsesOneCompactLine() {
        ParallelDropFeedback.Lines lines = ParallelDropFeedback.lines("替换 浏览器");
        assertEquals("替换 浏览器", lines.title);
        assertTrue(lines.detail.isEmpty());
    }

    @Test public void swapAndAddStayCompact() {
        assertEquals("交换位置", ParallelDropFeedback.lines("交换位置").title);
        ParallelDropFeedback.Lines add = ParallelDropFeedback.lines("添加新格");
        assertEquals("添加新格", add.title);
        assertTrue(add.detail.isEmpty());
    }

    @Test public void edgeInsertionUsesOneCompactLine() {
        ParallelDropFeedback.Lines lines = ParallelDropFeedback.lines("边缘分屏");
        assertEquals("边缘分屏", lines.title);
        assertTrue(lines.detail.isEmpty());
    }

    @Test public void tileBadgeIsSmallAndAnchoredAwayFromThePointer() {
        StageLayout.Bounds tile = new StageLayout.Bounds(0, 0, 1200, 900);
        StageLayout.Bounds badge = ParallelDropFeedback.badge(tile, 2, false);
        assertEquals(24, badge.top, 0);
        assertEquals(60, badge.height(), 0);
        assertTrue(badge.left >= tile.left && badge.right <= tile.right);
        assertTrue(badge.bottom <= tile.bottom);
    }

    @Test public void addBadgeFloatsAboveItsDropZone() {
        StageLayout.Bounds add = new StageLayout.Bounds(400, 700, 800, 788);
        StageLayout.Bounds badge = ParallelDropFeedback.badge(add, 2, true);
        assertEquals(60, badge.height(), 0);
        assertTrue(badge.bottom <= add.top);
        assertTrue(badge.left >= add.left && badge.right <= add.right);
    }

    @Test public void narrowTileKeepsBadgeWithinItsBounds() {
        StageLayout.Bounds tile = new StageLayout.Bounds(20, 0, 180, 300);
        StageLayout.Bounds badge = ParallelDropFeedback.badge(tile, 2, false);
        assertTrue(badge.left >= tile.left && badge.right <= tile.right);
        assertTrue(badge.width() > 0 && badge.bottom <= tile.bottom);
    }
}
