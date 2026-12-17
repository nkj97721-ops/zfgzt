package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class AppPanelGeometryTest {
    @Test public void landscapePickerIsCappedInsteadOfFillingTheScreen() {
        assertEquals(2205, AppPanelGeometry.width(3200, 2052, 2205));
        assertEquals(1539, AppPanelGeometry.height(2052, 2052, 0));
    }

    @Test public void portraitPickerUsesMostButNotAllOfTheWidth() {
        assertEquals(1922, AppPanelGeometry.width(2136, 3114, 2205));
        assertEquals(2336, AppPanelGeometry.height(3114, 3114, 0));
    }

    @Test public void keyboardAndMarginsReducePickerHeight() {
        assertEquals(900, AppPanelGeometry.height(2052, 950, 50));
        assertEquals(1, AppPanelGeometry.height(2052, 20, 50));
    }

    @Test public void phonePortraitUsesSlightlyWiderAndTallerSheetWithFourColumns() {
        // REDMI K80 Ultra portrait: 1280x2772 @ 520 dpi (density 3.25 -> ~394dp wide)
        float density = 3.25f;
        assertTrue(AppPanelGeometry.isPhonePortrait(1280, 2600, density));
        int panelWidth = AppPanelGeometry.width(1280, 2600, Math.round(840 * density), density);
        assertEquals(1178, panelWidth);
        assertTrue(AppPanelGeometry.isCompactWidth(panelWidth, density));
        int panelHeight = AppPanelGeometry.height(2600, 2600, Math.round(16 * density), true);
        assertEquals(2028, panelHeight);
        // Inner width: 1178 - 28dp*3.25 = 1087px (~334dp) -> 4 columns
        assertEquals(4, AppPanelGeometry.columns(1087, density, true));
        // Smaller 360dp phone: panelWidth ~331dp, inner ~303dp -> still 4 columns
        assertEquals(4, AppPanelGeometry.columns(Math.round(303 * 3f), 3f, true));
    }

    @Test public void tabletLayoutRetainsOriginalFractionsAndHigherColumnCaps() {
        // Tablet portrait: 2136x3114 @ 400 dpi (density 2.5 -> ~854dp wide)
        float density = 2.5f;
        assertFalse(AppPanelGeometry.isPhonePortrait(2136, 3114, density));
        assertEquals(1922, AppPanelGeometry.width(2136, 3114, 2205, density));
        assertEquals(2336, AppPanelGeometry.height(3114, 3114, 0, false));
        assertEquals(6, AppPanelGeometry.columns(Math.round(736 * density), density, true));
        assertEquals(8, AppPanelGeometry.columns(Math.round(808 * density), density, false));
    }
}
