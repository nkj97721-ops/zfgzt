package cn.paperfly.workbench;

import cn.paperfly.workbench.model.WorkspaceCard;
import java.util.ArrayList;
import java.util.List;

/** Placement and divider hit geometry for up to four directly operable tiles across multiple presets. */
final class ParallelLayout {
    enum Axis {
        COLUMNS, ROWS, TRAILING_ROWS, SECOND_COLUMNS, SECOND_ROWS;
        boolean isColumn() { return this == COLUMNS || this == SECOND_COLUMNS; }
    }

    enum Preset {
        PAIR_LEFT_RIGHT("左右双分", 2),
        PAIR_TOP_BOTTOM("上下双分", 2),
        THREE_LEFT_MAIN("左一右二", 3),
        THREE_RIGHT_MAIN("左二右一", 3),
        THREE_TOP_MAIN("上一下二", 3),
        THREE_BOTTOM_MAIN("上二下一", 3),
        THREE_COLUMNS("三列并排", 3),
        FOUR_GRID("四宫格", 4),
        FOUR_TOP_THREE("上三下一", 4),
        FOUR_BOTTOM_THREE("上一下三", 4),
        FOUR_LEFT_MAIN("左一右三", 4),
        FOUR_RIGHT_MAIN("左三右一", 4);

        final String label;
        final int tileCount;
        Preset(String label, int tileCount) {
            this.label = label;
            this.tileCount = tileCount;
        }
        boolean usesTriColumns() {
            return this == THREE_COLUMNS || this == FOUR_TOP_THREE || this == FOUR_BOTTOM_THREE;
        }
        boolean usesTriRows() {
            return this == FOUR_LEFT_MAIN || this == FOUR_RIGHT_MAIN;
        }
        static List<Preset> forCount(int count) {
            List<Preset> list = new ArrayList<>();
            for (Preset preset : values()) if (preset.tileCount == count) list.add(preset);
            return list;
        }
        static Preset byName(String name, int expectedCount) {
            if (name == null || name.isEmpty()) return null;
            for (Preset preset : values()) if (preset.name().equals(name) && preset.tileCount == expectedCount) return preset;
            return null;
        }
    }

    static final int PAIR_AUTO = 0;
    static final int PAIR_SIDE_BY_SIDE = 1;
    static final int PAIR_STACKED = 2;

    static final int MEMBER_GUTTER_DP = 3;

    private static final float MARGIN_DP = 6;
    private static final float GUTTER_DP = 4;
    // A 36 dp hit target surrounds the 4 dp visible seam.
    private static final float GUTTER_TOUCH_PADDING_DP = 16;
    private static final float MIN_FRACTION = .28f;
    private static final float MAX_FRACTION = .72f;
    private static final float TRI_MIN = .18f;
    private static final float TRI_MAX = .82f;
    private static final float SOFT_LIMIT_ASPECT = 3f;
    private static final float MAX_SOFT_LIMIT = .38f;
    private static final float EXTREME_DRAG_SCALE = .4f;

    private final Preset preset;
    private final StageLayout.Bounds[] tiles;
    private final StageLayout.Bounds[] dividers = new StageLayout.Bounds[Axis.values().length];
    private final float left, columnGutter, rowGutter, usableWidth, usableHeight, usable3W, usable3H;
    private final float width, height, touchPadding;
    private final float triCol1, triRow1;

    ParallelLayout(int width, int height, float density, int tileCount, float columnFraction,
            float rowFraction, float trailingRowFraction, int pairAxis) {
        this(width, height, density, tileCount,
                new float[]{columnFraction, rowFraction, trailingRowFraction, 2f / 3f, 2f / 3f},
                pairAxis, null);
    }

    ParallelLayout(int width, int height, float density, int tileCount, float[] fractions,
            int pairAxis, Preset explicitPreset) {
        if (width < 0 || height < 0 || !Float.isFinite(density) || density <= 0
                || tileCount < 0 || tileCount > 4 || pairAxis < PAIR_AUTO || pairAxis > PAIR_STACKED) {
            throw new IllegalArgumentException("Invalid parallel scene dimensions");
        }
        this.width = width;
        this.height = height;
        touchPadding = Math.round(GUTTER_TOUCH_PADDING_DP * density);
        boolean portrait = height > width;
        int margin = Math.round(MARGIN_DP * density);
        int gutter = Math.round(GUTTER_DP * density);
        left = Math.min(margin, Math.max(0, width - 2) / 2f);
        float right = width - left;
        float bottom = height;

        columnGutter = Math.min(gutter, Math.max(0, right - left - 2));
        rowGutter = Math.min(gutter, Math.max(0, bottom - 2));
        usableWidth = right - left - columnGutter;
        usableHeight = bottom - rowGutter;
        usable3W = Math.max(1f, right - left - columnGutter * 2f);
        usable3H = Math.max(1f, bottom - rowGutter * 2f);

        float colF = fractions != null && fractions.length > 0 ? fractions[Axis.COLUMNS.ordinal()] : .5f;
        float rowF = fractions != null && fractions.length > 1 ? fractions[Axis.ROWS.ordinal()] : .5f;
        float trailF = fractions != null && fractions.length > 2 ? fractions[Axis.TRAILING_ROWS.ordinal()] : .5f;
        float secColF = fractions != null && fractions.length > 3 ? fractions[Axis.SECOND_COLUMNS.ordinal()] : 2f / 3f;
        float secRowF = fractions != null && fractions.length > 4 ? fractions[Axis.SECOND_ROWS.ordinal()] : 2f / 3f;

        Preset resolved = (explicitPreset != null && explicitPreset.tileCount == tileCount)
                ? explicitPreset : defaultPreset(tileCount, portrait, pairAxis);
        this.preset = resolved;

        float leftEnd = left + usableWidth * clampFraction(colF);
        float rightStart = leftEnd + columnGutter;
        float topEnd = usableHeight * clampFraction(rowF);
        float bottomStart = topEnd + rowGutter;
        float trailingTopEnd = usableHeight * clampFraction(trailF);
        float trailingBottomStart = trailingTopEnd + rowGutter;

        triCol1 = clampTriFirst(colF);
        float triCol2 = clampTriSecond(secColF, triCol1);
        float c1End = left + usable3W * triCol1;
        float c2Start = c1End + columnGutter;
        float c2End = left + columnGutter + usable3W * triCol2;
        float c3Start = c2End + columnGutter;

        float triRowRaw = resolved == Preset.FOUR_LEFT_MAIN ? trailF : rowF;
        triRow1 = clampTriFirst(triRowRaw);
        float triRow2 = clampTriSecond(secRowF, triRow1);
        float r1End = usable3H * triRow1;
        float r2Start = r1End + rowGutter;
        float r2End = rowGutter + usable3H * triRow2;
        float r3Start = r2End + rowGutter;

        if (tileCount == 0) {
            tiles = new StageLayout.Bounds[0];
        } else if (tileCount == 1) {
            tiles = new StageLayout.Bounds[]{new StageLayout.Bounds(left, 0, right, bottom)};
        } else {
            switch (resolved) {
                case PAIR_LEFT_RIGHT:
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, 0, rightStart, bottom);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, leftEnd, bottom),
                        new StageLayout.Bounds(rightStart, 0, right, bottom)};
                    break;
                case PAIR_TOP_BOTTOM:
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, topEnd, right, bottomStart);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, right, topEnd),
                        new StageLayout.Bounds(left, bottomStart, right, bottom)};
                    break;
                case THREE_LEFT_MAIN:
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, 0, rightStart, bottom);
                    dividers[Axis.TRAILING_ROWS.ordinal()] = new StageLayout.Bounds(rightStart, trailingTopEnd, right, trailingBottomStart);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, leftEnd, bottom),
                        new StageLayout.Bounds(rightStart, 0, right, trailingTopEnd),
                        new StageLayout.Bounds(rightStart, trailingBottomStart, right, bottom)};
                    break;
                case THREE_RIGHT_MAIN:
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, 0, rightStart, bottom);
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, topEnd, leftEnd, bottomStart);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, leftEnd, topEnd),
                        new StageLayout.Bounds(left, bottomStart, leftEnd, bottom),
                        new StageLayout.Bounds(rightStart, 0, right, bottom)};
                    break;
                case THREE_TOP_MAIN:
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, topEnd, right, bottomStart);
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, bottomStart, rightStart, bottom);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, right, topEnd),
                        new StageLayout.Bounds(left, bottomStart, leftEnd, bottom),
                        new StageLayout.Bounds(rightStart, bottomStart, right, bottom)};
                    break;
                case THREE_BOTTOM_MAIN:
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, topEnd, right, bottomStart);
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, 0, rightStart, topEnd);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, leftEnd, topEnd),
                        new StageLayout.Bounds(rightStart, 0, right, topEnd),
                        new StageLayout.Bounds(left, bottomStart, right, bottom)};
                    break;
                case THREE_COLUMNS:
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(c1End, 0, c2Start, bottom);
                    dividers[Axis.SECOND_COLUMNS.ordinal()] = new StageLayout.Bounds(c2End, 0, c3Start, bottom);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, c1End, bottom),
                        new StageLayout.Bounds(c2Start, 0, c2End, bottom),
                        new StageLayout.Bounds(c3Start, 0, right, bottom)};
                    break;
                case FOUR_TOP_THREE:
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, topEnd, right, bottomStart);
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(c1End, 0, c2Start, topEnd);
                    dividers[Axis.SECOND_COLUMNS.ordinal()] = new StageLayout.Bounds(c2End, 0, c3Start, topEnd);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, c1End, topEnd),
                        new StageLayout.Bounds(c2Start, 0, c2End, topEnd),
                        new StageLayout.Bounds(c3Start, 0, right, topEnd),
                        new StageLayout.Bounds(left, bottomStart, right, bottom)};
                    break;
                case FOUR_BOTTOM_THREE:
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, topEnd, right, bottomStart);
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(c1End, bottomStart, c2Start, bottom);
                    dividers[Axis.SECOND_COLUMNS.ordinal()] = new StageLayout.Bounds(c2End, bottomStart, c3Start, bottom);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, right, topEnd),
                        new StageLayout.Bounds(left, bottomStart, c1End, bottom),
                        new StageLayout.Bounds(c2Start, bottomStart, c2End, bottom),
                        new StageLayout.Bounds(c3Start, bottomStart, right, bottom)};
                    break;
                case FOUR_LEFT_MAIN:
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, 0, rightStart, bottom);
                    dividers[Axis.TRAILING_ROWS.ordinal()] = new StageLayout.Bounds(rightStart, r1End, right, r2Start);
                    dividers[Axis.SECOND_ROWS.ordinal()] = new StageLayout.Bounds(rightStart, r2End, right, r3Start);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, leftEnd, bottom),
                        new StageLayout.Bounds(rightStart, 0, right, r1End),
                        new StageLayout.Bounds(rightStart, r2Start, right, r2End),
                        new StageLayout.Bounds(rightStart, r3Start, right, bottom)};
                    break;
                case FOUR_RIGHT_MAIN:
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, 0, rightStart, bottom);
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, r1End, leftEnd, r2Start);
                    dividers[Axis.SECOND_ROWS.ordinal()] = new StageLayout.Bounds(left, r2End, leftEnd, r3Start);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, leftEnd, r1End),
                        new StageLayout.Bounds(left, r2Start, leftEnd, r2End),
                        new StageLayout.Bounds(left, r3Start, leftEnd, bottom),
                        new StageLayout.Bounds(rightStart, 0, right, bottom)};
                    break;
                case FOUR_GRID:
                default:
                    dividers[Axis.COLUMNS.ordinal()] = new StageLayout.Bounds(leftEnd, 0, rightStart, bottom);
                    dividers[Axis.ROWS.ordinal()] = new StageLayout.Bounds(left, topEnd, leftEnd, bottomStart);
                    dividers[Axis.TRAILING_ROWS.ordinal()] = new StageLayout.Bounds(rightStart, trailingTopEnd, right, trailingBottomStart);
                    tiles = new StageLayout.Bounds[]{
                        new StageLayout.Bounds(left, 0, leftEnd, topEnd),
                        new StageLayout.Bounds(rightStart, 0, right, trailingTopEnd),
                        new StageLayout.Bounds(left, bottomStart, leftEnd, bottom),
                        new StageLayout.Bounds(rightStart, trailingBottomStart, right, bottom)};
                    break;
            }
        }
    }

    static Preset defaultPreset(int tileCount, boolean portrait, int pairAxis) {
        if (tileCount == 2) {
            boolean stackPair = pairAxis == PAIR_STACKED || (pairAxis == PAIR_AUTO && portrait);
            return stackPair ? Preset.PAIR_TOP_BOTTOM : Preset.PAIR_LEFT_RIGHT;
        }
        if (tileCount == 3) return portrait ? Preset.THREE_TOP_MAIN : Preset.THREE_LEFT_MAIN;
        if (tileCount == 4) return Preset.FOUR_GRID;
        return null;
    }

    static float defaultFraction(Preset preset, Axis axis) {
        if (preset != null) {
            if (preset.usesTriColumns()) {
                if (axis == Axis.COLUMNS) return 1f / 3f;
                if (axis == Axis.SECOND_COLUMNS) return 2f / 3f;
            }
            if (preset.usesTriRows()) {
                if (axis == Axis.ROWS || axis == Axis.TRAILING_ROWS) return 1f / 3f;
                if (axis == Axis.SECOND_ROWS) return 2f / 3f;
            }
        }
        return axis == Axis.SECOND_COLUMNS || axis == Axis.SECOND_ROWS ? 2f / 3f : .5f;
    }

    Preset preset() { return preset; }

    int tileCount() { return tiles.length; }

    StageLayout.Bounds tile(int index) { return tiles[index]; }

    static StageLayout.Bounds member(StageLayout.Bounds tile, int index, WorkspaceCard card, int gap) {
        return PaneLayout.member(tile, index, card.weights, card.axis, gap);
    }

    StageLayout.Bounds divider(Axis axis) { return dividers[axis.ordinal()]; }

    StageLayout.Bounds dividerHit(Axis axis) {
        StageLayout.Bounds gutter = divider(axis);
        if (gutter == null || gutter.width() < 1 || gutter.height() < 1) return null;
        if (axis.isColumn()) {
            return new StageLayout.Bounds(Math.max(0, gutter.left - touchPadding), gutter.top,
                    Math.min(width, gutter.right + touchPadding), gutter.bottom);
        }
        return new StageLayout.Bounds(gutter.left, Math.max(0, gutter.top - touchPadding),
                gutter.right, Math.min(height, gutter.bottom + touchPadding));
    }

    Axis dividerAt(float x, float y) {
        Axis nearest = null;
        float nearestDistance = Float.POSITIVE_INFINITY;
        for (Axis axis : Axis.values()) {
            StageLayout.Bounds hit = dividerHit(axis);
            if (!contains(hit, x, y)) continue;
            StageLayout.Bounds gutter = divider(axis);
            if (contains(gutter, x, y)) return axis;
            float distance = axis.isColumn()
                    ? Math.abs(x - (gutter.left + gutter.right) / 2)
                    : Math.abs(y - (gutter.top + gutter.bottom) / 2);
            if (distance < nearestDistance) {
                nearest = axis;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private static boolean contains(StageLayout.Bounds bounds, float x, float y) {
        return bounds != null && x >= bounds.left && x < bounds.right && y >= bounds.top && y < bounds.bottom;
    }

    float fractionFor(Axis axis, float coordinate) {
        if (preset != null && preset.usesTriColumns()) {
            if (axis == Axis.COLUMNS) return clampTriFirst((coordinate - left - columnGutter / 2f) / usable3W);
            if (axis == Axis.SECOND_COLUMNS) return clampTriSecond((coordinate - left - columnGutter * 1.5f) / usable3W, triCol1);
        }
        if (preset != null && preset.usesTriRows()) {
            if (axis == Axis.ROWS || axis == Axis.TRAILING_ROWS) return clampTriFirst((coordinate - rowGutter / 2f) / usable3H);
            if (axis == Axis.SECOND_ROWS) return clampTriSecond((coordinate - rowGutter * 1.5f) / usable3H, triRow1);
        }
        return axis.isColumn()
                ? clampFraction((coordinate - left - columnGutter / 2) / usableWidth)
                : clampFraction((coordinate - rowGutter / 2) / usableHeight);
    }

    /** Reduces drag travel near extreme pane shapes without changing a committed ratio. */
    float constrainedFraction(Axis axis, float requested) {
        if (preset != null && (preset.usesTriColumns() && axis.isColumn()
                || preset.usesTriRows() && !axis.isColumn())) {
            if (axis == Axis.SECOND_COLUMNS) return clampTriSecond(requested, triCol1);
            if (axis == Axis.SECOND_ROWS) return clampTriSecond(requested, triRow1);
            return clampTriFirst(requested);
        }
        float fraction = clampFraction(requested);
        StageLayout.Bounds gutter = divider(axis);
        boolean column = axis.isColumn();
        float extent = column ? usableWidth : usableHeight;
        if (gutter == null || extent <= 0) return fraction;

        float crossExtent = column ? tallestTileAlong(gutter) : gutter.width();
        float softLimit = Math.max(MIN_FRACTION,
                Math.min(MAX_SOFT_LIMIT, crossExtent / extent / SOFT_LIMIT_ASPECT));
        // The committed gutter remains a valid grab point, even if it is already beyond the limit.
        float anchor = column ? (gutter.left - left) / extent : gutter.top / extent;
        float lower = Math.min(softLimit, anchor);
        float upper = Math.max(1 - softLimit, anchor);
        if (fraction < lower) return lower + (fraction - lower) * EXTREME_DRAG_SCALE;
        if (fraction > upper) return upper + (fraction - upper) * EXTREME_DRAG_SCALE;
        return fraction;
    }

    private float tallestTileAlong(StageLayout.Bounds gutter) {
        float maxHeight = 0;
        for (StageLayout.Bounds tile : tiles) {
            if (tile.right == gutter.left || tile.left == gutter.right) {
                maxHeight = Math.max(maxHeight, tile.height());
            }
        }
        return maxHeight;
    }

    static float clampFraction(float fraction) {
        return Float.isFinite(fraction)
                ? Math.max(MIN_FRACTION, Math.min(MAX_FRACTION, fraction))
                : .5f;
    }

    static float clampTriFirst(float fraction) {
        return Float.isFinite(fraction) ? Math.max(TRI_MIN, Math.min(.56f, fraction)) : 1f / 3f;
    }

    static float clampTriSecond(float fraction, float first) {
        float min = Math.min(TRI_MAX, Math.max(first + TRI_MIN, .36f));
        return Float.isFinite(fraction) ? Math.max(min, Math.min(TRI_MAX, fraction)) : 2f / 3f;
    }
}
