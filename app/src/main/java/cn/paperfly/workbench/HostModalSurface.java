package cn.paperfly.workbench;

import android.app.Activity;
import android.graphics.Insets;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;

/** A modal surface in the existing window; never changes wallpaper or live Surface ownership. */
final class HostModalSurface {
    private final FrameLayout host;
    private final FrameLayout overlay;
    private final View panel;
    private final View previousFocus;
    private final List<View> hidden=new ArrayList<>();
    private final List<Integer> accessibility=new ArrayList<>();
    private final Rect placedSafe=new Rect();
    private boolean showing,exiting,positioned;

    HostModalSurface(Activity activity,View panel,Runnable dismiss,Runnable fit){
        host=activity.findViewById(android.R.id.content);this.panel=panel;previousFocus=activity.getCurrentFocus();
        overlay=new FrameLayout(activity);overlay.setBackgroundColor(0x5e080a0e);
        overlay.setClickable(true);overlay.setOnClickListener(v->dismiss.run());
        overlay.setTranslationZ(WorkbenchUi.dp(panel.getContext(),100));
        overlay.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(showing&&(r-l!=or-ol||b-t!=ob-ot))fit.run();});
        overlay.setOnApplyWindowInsetsListener((v,insets)->{if(showing)overlay.post(fit);return insets;});
        panel.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(showing&&(r-l!=or-ol||b-t!=ob-ot))overlay.post(fit);});
    }
    void show(){
        if(showing)return;
        if(exiting)finishExit();
        showing=true;
        if(panel.getParent()!=null)((ViewGroup)panel.getParent()).removeView(panel);
        for(int i=0;i<host.getChildCount();i++){
            View child=host.getChildAt(i);hidden.add(child);accessibility.add(child.getImportantForAccessibility());
            child.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        panel.setClickable(true);panel.setFocusableInTouchMode(true);
        panel.setElevation(WorkbenchUi.dp(panel.getContext(),24));
        panel.setAlpha(0f);panel.setScaleX(.95f);panel.setScaleY(.95f);panel.setTranslationY(WorkbenchUi.dp(panel.getContext(),8));
        overlay.addView(panel,new FrameLayout.LayoutParams(1,1));
        overlay.setAlpha(0);host.addView(overlay,new FrameLayout.LayoutParams(-1,-1));panel.requestFocus();
        overlay.animate().alpha(1).setDuration(150).setInterpolator(new DecelerateInterpolator()).start();
        panel.animate().alpha(1).scaleX(1).scaleY(1).translationY(0).setDuration(190).setInterpolator(new DecelerateInterpolator(1.6f)).start();
    }
    boolean isShowing(){return showing;}
    Rect available(Rect screen,Insets safe,int keyboard){
        int[] origin=new int[2];host.getLocationOnScreen(origin);
        int w=host.getWidth()>0?host.getWidth():screen.width(),h=host.getHeight()>0?host.getHeight():screen.height();
        return new Rect(Math.max(0,screen.left+safe.left-origin[0]),Math.max(0,screen.top+safe.top-origin[1]),
                Math.min(w,screen.right-safe.right-origin[0]),Math.min(h,screen.bottom-Math.max(safe.bottom,keyboard)-origin[1]));
    }
    void place(int width,int height,Rect safe,View anchor){
        int gap=WorkbenchUi.dp(panel.getContext(),16);
        FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)panel.getLayoutParams();
        int x,y;
        if(positioned&&placedSafe.equals(safe)){
            x=Math.max(safe.left+gap,Math.min(lp.leftMargin,safe.right-width-gap));
            y=Math.max(safe.top+gap,Math.min(lp.topMargin,safe.bottom-height-gap));
        }else{
            x=safe.left+(safe.width()-width)/2;y=safe.top+(safe.height()-height)/2;
            if(anchor!=null&&anchor.isAttachedToWindow()&&anchor.isShown()&&anchor.getWidth()>0&&anchor.getHeight()>0){
                int[] a=new int[2],o=new int[2];anchor.getLocationOnScreen(a);host.getLocationOnScreen(o);
                x=Math.max(safe.left+gap,Math.min(a[0]-o[0],safe.right-width-gap));
                y=Math.max(safe.top+gap,Math.min(a[1]+anchor.getHeight()-o[1]+gap/2,safe.bottom-height-gap));
            }
            positioned=true;placedSafe.set(safe);
        }
        if(lp.width!=width||lp.height!=ViewGroup.LayoutParams.WRAP_CONTENT||lp.leftMargin!=x||lp.topMargin!=y){
            lp.width=width;lp.height=ViewGroup.LayoutParams.WRAP_CONTENT;lp.leftMargin=x;lp.topMargin=y;panel.setLayoutParams(lp);
        }
    }
    void dismiss(){
        if(!showing)return;showing=false;exiting=true;
        overlay.animate().cancel();panel.animate().cancel();
        overlay.setClickable(false);panel.setClickable(false);
        restoreHostState();
        if(!overlay.isAttachedToWindow()){finishExit();return;}
        overlay.animate().alpha(0f).setDuration(115).setInterpolator(new DecelerateInterpolator()).withEndAction(this::finishExit).start();
        panel.animate().alpha(0f).scaleX(.96f).scaleY(.96f).translationY(WorkbenchUi.dp(panel.getContext(),6)).setDuration(115).setInterpolator(new DecelerateInterpolator()).start();
    }
    private void restoreHostState(){
        for(int i=0;i<hidden.size();i++)hidden.get(i).setImportantForAccessibility(accessibility.get(i));
        hidden.clear();accessibility.clear();
        if(previousFocus!=null&&previousFocus.isAttachedToWindow())previousFocus.requestFocus();
    }
    private void finishExit(){
        if(!exiting)return;exiting=false;positioned=false;placedSafe.setEmpty();
        overlay.animate().cancel();panel.animate().cancel();
        host.removeView(overlay);overlay.removeView(panel);
        overlay.setClickable(true);panel.setClickable(true);
    }
}
