package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class ParallelControlsPresentationTest {
    @Test public void dockActionsUseLabelsOnlyWhenTheAvailableWidthCanFitThem() {
        assertTrue(ParallelControlsPresentation.showsActionLabels(840));
        assertFalse(ParallelControlsPresentation.showsActionLabels(839.9f));
        assertFalse(ParallelControlsPresentation.showsActionLabels(Float.NaN));
    }
}
