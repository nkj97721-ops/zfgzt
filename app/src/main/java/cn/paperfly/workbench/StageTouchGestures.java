package cn.paperfly.workbench;

import android.view.MotionEvent;
import java.util.function.*;

/** Claims a local four/five-finger stream and cancels the original app before switching. */
final class StageTouchGestures {
    private final MultitouchGesture gesture;private final BooleanSupplier blocked;
    private final Runnable cancelTouches;private final IntConsumer command;
    StageTouchGestures(float density,BooleanSupplier blocked,Runnable cancelTouches,IntConsumer command){
        gesture=new MultitouchGesture(64*density);this.blocked=blocked;this.cancelTouches=cancelTouches;this.command=command;
    }
    boolean dispatch(MotionEvent event,Predicate<MotionEvent> downstream){
        int action=event.getActionMasked(),count=event.getPointerCount();
        boolean bypass=gesture.needsCheck(action)&&StylusInputPolicy.shouldBypassMultitouchGesture(
                hasStylusOrPalm(event,count),blocked.getAsBoolean());
        MultitouchGesture.Route route=gesture.route(action,count,bypass);
        if(route==MultitouchGesture.Route.PASS)return downstream.test(event);
        if(route==MultitouchGesture.Route.CONSUME)return true;
        if(route==MultitouchGesture.Route.CLAIM){
            MotionEvent cancel=MotionEvent.obtain(event);
            try{
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                downstream.test(cancel);
            }finally{cancel.recycle();}
            cancelTouches.run();
        }
        float[] center=center(event);
        if(route==MultitouchGesture.Route.FINISH){
            int intent=gesture.finish(center[0],center[1],center[2]);
            if(intent!=MultitouchGesture.NONE)command.accept(intent);
        }else{
            gesture.begin(center[0],center[1],center[2]);
        }
        return true;
    }
    private static boolean hasStylusOrPalm(MotionEvent event,int count){
        int source=event.getSource();
        for(int i=0;i<count;i++){
            if(StylusInputPolicy.isStylusOrPalmPointer(event.getToolType(i),source))return true;
        }
        return false;
    }
    private float[] center(MotionEvent event){float x=0,y=0;int n=event.getPointerCount();for(int i=0;i<n;i++){x+=event.getX(i);y+=event.getY(i);}x/=n;y/=n;float radius=0;for(int i=0;i<n;i++)radius+=Math.hypot(event.getX(i)-x,event.getY(i)-y);return new float[]{x,y,radius/n};}
}
