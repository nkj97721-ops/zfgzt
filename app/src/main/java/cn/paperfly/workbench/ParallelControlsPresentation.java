package cn.paperfly.workbench;

/** Device-independent sizing for the parallel Dock and its edge handle. */
final class ParallelControlsPresentation {
    private static final float LABELLED_DOCK_MIN_WIDTH_DP = 840;

    private ParallelControlsPresentation() {}

    static boolean showsActionLabels(float availableWidthDp) {
        return Float.isFinite(availableWidthDp) && availableWidthDp >= LABELLED_DOCK_MIN_WIDTH_DP;
    }
}
