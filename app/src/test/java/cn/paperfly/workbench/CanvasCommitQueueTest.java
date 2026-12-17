package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class CanvasCommitQueueTest {
    @Test public void oldFramesKeepTheirGeometryUntilResizeHasDrawn(){
        CanvasCommitQueue queue=new CanvasCommitQueue();
        CanvasSize wide=CanvasSize.nativeDisplay(1600,1200,300);
        queue.add(wide,200);
        assertNull(queue.ready(150));assertNull(queue.ready(199));
        assertSame(wide,queue.ready(200));assertNull(queue.ready(201));
    }
    @Test public void consecutiveClosesCommitEachMatchingFrame(){
        CanvasCommitQueue queue=new CanvasCommitQueue();
        CanvasSize two=CanvasSize.nativeDisplay(1200,1500,300),one=CanvasSize.nativeDisplay(1920,1200,240);
        queue.add(two,200);queue.add(one,300);
        assertSame(two,queue.ready(250));assertNull(queue.ready(299));assertSame(one,queue.ready(310));
    }
    @Test public void consumerMaySkipAnIntermediateFrame(){
        CanvasCommitQueue queue=new CanvasCommitQueue();
        CanvasSize latest=CanvasSize.nativeDisplay(1920,1200,240);
        queue.add(CanvasSize.nativeDisplay(1200,1500,300),200);queue.add(latest,300);
        assertSame(latest,queue.ready(350));assertNull(queue.ready(400));
    }
    @Test public void callbackCanArriveAfterItsFrame(){
        CanvasCommitQueue queue=new CanvasCommitQueue();CanvasSize size=CanvasSize.nativeDisplay(600,1200,200);
        assertNull(queue.ready(500));queue.add(size,400);assertSame(size,queue.ready(500));
    }
    @Test public void newerRequestDropsGeometryFromAnObsoleteFrame(){
        CanvasCommitQueue queue=new CanvasCommitQueue();CanvasSize latest=CanvasSize.nativeDisplay(1000,1400,300);
        queue.add(CanvasSize.nativeDisplay(1400,1000,300),200);queue.clear();queue.add(latest,300);
        assertNull(queue.ready(250));assertSame(latest,queue.ready(300));
    }
    @Test public void deferringInteractionKeepsTheRealFrameFence(){
        CanvasCommitQueue queue=new CanvasCommitQueue();
        CanvasSize size=CanvasSize.nativeDisplay(800,1200,200);
        assertFalse(queue.deferInteraction());
        queue.add(size,200);
        assertFalse(queue.interactionDeferred());
        assertTrue(queue.deferInteraction());
        assertFalse(queue.deferInteraction());
        assertNull(queue.ready(199));
        assertTrue(queue.interactionDeferred());
        assertSame(size,queue.ready(200));
        assertFalse(queue.interactionDeferred());
    }
    @Test public void newRequestHasItsOwnInteractionWait(){
        CanvasCommitQueue queue=new CanvasCommitQueue();
        CanvasSize first=CanvasSize.nativeDisplay(800,1200,200),second=CanvasSize.nativeDisplay(900,1200,200);
        queue.add(first,200);
        queue.deferInteraction();
        queue.clear();
        queue.add(second,300);
        assertFalse(queue.interactionDeferred());
        assertNull(queue.ready(250));
        assertSame(second,queue.ready(300));
    }
}
