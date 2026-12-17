package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class WallpaperBackdropTest {
    @Test public void liveStageDoesNotRequestContinuousCrossWindowBlur() {
        assertEquals(0,WallpaperBackdrop.blurBehindRadius(3.25f,false));
        assertEquals(0,WallpaperBackdrop.blurBehindRadius(1f,false));
    }

    @Test public void pickerKeepsItsExistingBoundedBlur() {
        assertEquals(150,WallpaperBackdrop.blurBehindRadius(3.25f,true));
        assertEquals(60,WallpaperBackdrop.blurBehindRadius(1f,true));
    }
}
