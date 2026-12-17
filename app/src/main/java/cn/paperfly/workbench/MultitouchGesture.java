package cn.paperfly.workbench;

/** Four/five-finger intent, independent of Android and window identities. */
final class MultitouchGesture {
    static final int NONE=0,NEXT=1,PREVIOUS=2,HOME=4;
    enum Route { PASS, CLAIM, RESTART, CONSUME, FINISH }
    private boolean owned, finished;

    boolean needsCheck(int action) {
        return action == StylusInputPolicy.ACTION_DOWN || !finished;
    }

    Route route(int action, int count, boolean blocked) {
        if (action == StylusInputPolicy.ACTION_DOWN) {
            owned = finished = false;
            cancel();
        }
        if (blocked || count > 5) {
            finished = true;
            cancel();
        }
        if (action == StylusInputPolicy.ACTION_CANCEL || action == StylusInputPolicy.ACTION_UP) {
            boolean consumed = owned;
            owned = false;
            cancel();
            return consumed ? Route.CONSUME : Route.PASS;
        }
        if (!finished && action == StylusInputPolicy.ACTION_POINTER_DOWN && count >= 4) {
            if (owned) return Route.RESTART;
            owned = true;
            return Route.CLAIM;
        }
        if (!owned) return Route.PASS;
        if (!finished && action == StylusInputPolicy.ACTION_POINTER_UP) {
            finished = true;
            return Route.FINISH;
        }
        return Route.CONSUME;
    }

    private final float threshold;private float x,y,radius;private boolean active;
    MultitouchGesture(float threshold){this.threshold=threshold;}
    void begin(float x,float y,float radius){this.x=x;this.y=y;this.radius=radius;active=true;}
    int finish(float x,float y,float radius){if(!active)return NONE;active=false;float dx=x-this.x,dy=y-this.y;
        if(this.radius>=threshold&&radius<this.radius*.55f)return HOME;
        if(Math.abs(dx)>=threshold&&Math.abs(dx)>Math.abs(dy)*1.4f)return dx<0?NEXT:PREVIOUS;
        return NONE;
    }
    void cancel(){active=false;}
}
