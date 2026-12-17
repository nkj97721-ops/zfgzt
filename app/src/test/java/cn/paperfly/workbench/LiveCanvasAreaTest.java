package cn.paperfly.workbench;

import java.lang.reflect.InvocationTargetException;
import org.junit.Test;
import static org.junit.Assert.*;

public class LiveCanvasAreaTest {
    @Test public void legacyBufferNeverTriggersHighResolutionRejection() {
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(
                LiveCanvasArea.BUFFER_EDGE, new IllegalArgumentException("bounds")));
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(
                LiveCanvasArea.BUFFER_EDGE, new IllegalStateException("wm")));
    }

    @Test public void platformUnavailabilityFallsBackEvenForHighResolutionBuffer() {
        int highRes = 2800;
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(highRes, new SecurityException("denied")));
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(highRes, new NoSuchMethodException("missing")));
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(highRes, new UnsupportedOperationException("unsupported")));
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(highRes, new NoSuchMethodError("linkage")));
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(
                highRes, new InvocationTargetException(new SecurityException("denied"))));
        assertFalse(LiveCanvasArea.shouldRejectHighResolution(
                highRes, new InvocationTargetException(new UnsupportedOperationException("unsupported"))));
    }

    @Test public void highResolutionResizeRejectionRemainsExplicit() {
        int highRes = 2800;
        assertTrue(LiveCanvasArea.shouldRejectHighResolution(highRes, new IllegalArgumentException("画布尺寸无效")));
        assertTrue(LiveCanvasArea.shouldRejectHighResolution(highRes, new IllegalStateException("reject")));
        assertTrue(LiveCanvasArea.shouldRejectHighResolution(
                highRes, new InvocationTargetException(new IllegalArgumentException("oversized"))));
    }
}
