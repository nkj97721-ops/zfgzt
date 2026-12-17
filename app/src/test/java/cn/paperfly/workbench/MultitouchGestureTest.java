package cn.paperfly.workbench;
import org.junit.Test;
import static org.junit.Assert.*;
public class MultitouchGestureTest {
    private int gesture(float x,float y,float r){MultitouchGesture g=new MultitouchGesture(64);g.begin(400,400,200);return g.finish(x,y,r);}
    @Test public void directionRequiresDistanceAndDominance(){assertEquals(MultitouchGesture.NEXT,gesture(300,405,200));assertEquals(MultitouchGesture.PREVIOUS,gesture(500,405,200));assertEquals(MultitouchGesture.NONE,gesture(400,300,200));assertEquals(MultitouchGesture.NONE,gesture(420,400,200));assertEquals(MultitouchGesture.NONE,gesture(300,300,200));assertEquals(MultitouchGesture.NONE,gesture(400,500,200));}
    @Test public void pinchIsDistinctFromSwipe(){assertEquals(MultitouchGesture.HOME,gesture(400,400,90));assertEquals(MultitouchGesture.NONE,gesture(400,400,150));}
    @Test public void cancelAndFinishCannotRepeat(){MultitouchGesture g=new MultitouchGesture(64);g.begin(100,100,200);g.cancel();assertEquals(0,g.finish(0,100,200));g.begin(100,100,200);assertEquals(1,g.finish(0,100,200));assertEquals(0,g.finish(0,100,200));}

    @Test public void penOrPalmAfterClaimConsumesTheRestWithoutACommand() {
        for(int tool:new int[]{StylusInputPolicy.TOOL_TYPE_STYLUS, StylusInputPolicy.TOOL_TYPE_ERASER,
                StylusInputPolicy.TOOL_TYPE_PALM}) {
            MultitouchGesture g=new MultitouchGesture(64);
            assertEquals(MultitouchGesture.Route.PASS, g.route(StylusInputPolicy.ACTION_DOWN,1,false));
            assertEquals(MultitouchGesture.Route.CLAIM, g.route(StylusInputPolicy.ACTION_POINTER_DOWN,4,false));
            g.begin(300,100,200);
            boolean blocked=StylusInputPolicy.isStylusOrPalmPointer(tool, InputPolicy.SOURCE_TOUCHSCREEN);
            assertEquals(MultitouchGesture.Route.CONSUME, g.route(StylusInputPolicy.ACTION_POINTER_DOWN,5,blocked));
            assertFalse(g.needsCheck(StylusInputPolicy.ACTION_MOVE));
            assertTrue(g.needsCheck(StylusInputPolicy.ACTION_DOWN));
            assertEquals(MultitouchGesture.Route.CONSUME, g.route(StylusInputPolicy.ACTION_POINTER_UP,5,false));
            assertEquals(MultitouchGesture.NONE, g.finish(100,100,50));
            assertEquals(MultitouchGesture.Route.CONSUME, g.route(StylusInputPolicy.ACTION_UP,1,false));
            assertEquals(MultitouchGesture.Route.PASS, g.route(StylusInputPolicy.ACTION_DOWN,1,false));
            assertEquals(MultitouchGesture.Route.CLAIM, g.route(StylusInputPolicy.ACTION_POINTER_DOWN,4,false));
            assertEquals(MultitouchGesture.Route.RESTART, g.route(StylusInputPolicy.ACTION_POINTER_DOWN,5,false));
            assertEquals(MultitouchGesture.Route.FINISH, g.route(StylusInputPolicy.ACTION_POINTER_UP,5,false));
            assertEquals(MultitouchGesture.Route.CONSUME, g.route(StylusInputPolicy.ACTION_POINTER_UP,4,false));
        }
    }

    @Test public void unclaimedPalmGesturePassesThroughEvenAfterPalmLifts() {
        MultitouchGesture g=new MultitouchGesture(64);
        assertEquals(MultitouchGesture.Route.PASS, g.route(StylusInputPolicy.ACTION_DOWN,1,true));
        assertEquals(MultitouchGesture.Route.PASS, g.route(StylusInputPolicy.ACTION_POINTER_DOWN,4,false));
        assertEquals(MultitouchGesture.Route.PASS, g.route(StylusInputPolicy.ACTION_CANCEL,4,false));
    }
}
