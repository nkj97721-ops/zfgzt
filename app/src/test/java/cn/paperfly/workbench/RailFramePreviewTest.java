package cn.paperfly.workbench;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class RailFramePreviewTest {
    @Test public void allZeroTransparentReadbackIsRejected() {
        assertFalse(RailFramePreview.hasReadablePixels(240, 512, (x, y) -> 0));
    }

    @Test public void videoCenterPunchHoleWithOpaqueUiBarsIsAccepted() {
        // Simulates a video player SurfaceView whose center rect is 0x00000000 while top/bottom UI is opaque.
        assertTrue(RailFramePreview.hasReadablePixels(240, 512, (x, y) -> {
            if (y < 60 || y > 450) return 0xFF181818;
            return 0x00000000;
        }));
    }

    @Test public void rgbxZeroAlphaVideoPixelsAreAccepted() {
        assertTrue(RailFramePreview.hasReadablePixels(240, 512, (x, y) -> 0x00224466));
    }

    @Test public void tinyOneByOneBoundsAreHandled() {
        assertTrue(RailFramePreview.hasReadablePixels(1, 1, (x, y) -> 0xFF000000));
        assertFalse(RailFramePreview.hasReadablePixels(1, 1, (x, y) -> 0));
    }

    @Test public void invalidBoundsOrSamplerReturnFalse() {
        assertFalse(RailFramePreview.hasReadablePixels(0, 100, (x, y) -> 0xFFFFFFFF));
        assertFalse(RailFramePreview.hasReadablePixels(100, 0, (x, y) -> 0xFFFFFFFF));
        assertFalse(RailFramePreview.hasReadablePixels(100, 100, null));
    }
}
