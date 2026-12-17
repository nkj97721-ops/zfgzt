package cn.paperfly.workbench;

import android.os.*;
import android.view.*;
import cn.paperfly.workbench.data.WorkspaceCodec;
import cn.paperfly.workbench.model.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Private finite rail-drag regression, restored through the in-app draft after every run. */
final class RailMergeValidation {
    private final StageActivity activity;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final JSONArray checks=new JSONArray();
    private final JSONObject result=new JSONObject();
    private final long deadline=SystemClock.uptimeMillis()+180000;
    private WorkspaceDefinition original;
    private Map<String,String> resources;
    private Object side;
    private Trace trace;
    private long down;
    private RailMergeValidation(StageActivity activity){this.activity=activity;}
    static void attach(StageActivity activity){
        File arm=new File(activity.getFilesDir(),"rail-merge-validation-pending");
        if(arm.isFile()&&arm.delete()){RailMergeValidation test=new RailMergeValidation(activity);test.ready(test::start);}
    }
    private Object field(Object value,String name)throws Exception{Field f=value.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(value);}
    private Object call(String name,Object... args)throws Exception{for(Method m:StageActivity.class.getDeclaredMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length){m.setAccessible(true);return m.invoke(activity,args);}throw new NoSuchMethodException(name);}
    @SuppressWarnings("unchecked") private List<Object> windows()throws Exception{return new ArrayList<>((List<Object>)field(activity,"windows"));}
    private WorkspaceDraft draft()throws Exception{return (WorkspaceDraft)field(activity,"draft");}
    private CardSession slots()throws Exception{return (CardSession)field(activity,"slots");}
    private interface Step{void run()throws Exception;}
    private void later(long delay,Step next){main.postDelayed(()->{try{next.run();}catch(Exception error){fail(error);}},delay);}
    private void ready(Step next){later(250,()->{
        if(SystemClock.uptimeMillis()>deadline)throw new IOException("Timed out");
        if(!(Boolean)field(activity,"started")||(Boolean)field(activity,"resizing")||(Boolean)field(activity,"animating")){ready(next);return;}
        for(Object w:windows())if(!(Boolean)field(w,"ready")||field(w,"requestedCanvas")!=null){ready(next);return;}
        next.run();
    });}
    private void require(boolean value,String message)throws Exception{if(!value)throw new IOException(message);checks.put(message);save();}
    private Object window(String id)throws Exception{for(Object w:windows())if(id.equals(field(w,"windowId")))return w;return null;}
    private Map<String,String> identities()throws Exception{Map<String,String> values=new LinkedHashMap<>();for(Object w:windows())values.put((String)field(w,"windowId"),field(w,"display")+":"+System.identityHashCode(field(w,"activeSurface")));return values;}
    private int dp(int value){return WorkbenchUi.dp(activity,value);}
    private void start()throws Exception{
        File recovery=recovery();
        boolean recovering=recovery.isFile();
        WorkspaceDefinition baseline=recovering
                ?new WorkspaceCodec().decode(new String(java.nio.file.Files.readAllBytes(recovery.toPath()),StandardCharsets.UTF_8)).current
                :draft().snapshot();
        checkRestoreTargets(baseline);
        original=baseline;
        if(!recovering){
            try(FileOutputStream out=new FileOutputStream(recovery)){out.write(new WorkspaceCodec().encode(new WorkspaceLibrary(original,Collections.emptyList())).getBytes(StandardCharsets.UTF_8));}
        }
        for(WorkspaceCard card:original.cards)for(AppTarget app:card.apps)if(window(app.id)==null)call("addTarget",app);
        restoreAndReady(this::begin);
    }
    private void checkRestoreTargets(WorkspaceDefinition baseline)throws Exception{
        Set<String> targetIds=new HashSet<>();
        for(WorkspaceCard card:baseline.cards)for(AppTarget app:card.apps)targetIds.add(app.id);
        for(Object w:windows()){
            String id=(String)field(w,"windowId");
            if(!targetIds.contains(id))throw new IOException("Rail merge recovery baseline omits live window "+id);
        }
        for(AppTarget app:draft().targets()){
            if(!targetIds.contains(app.id))throw new IOException("Rail merge recovery baseline omits configured window "+app.id);
        }
    }
    private File recovery(){return new File(activity.getFilesDir(),"rail-merge-validation-baseline.json");}
    private void begin()throws Exception{
        require(original.cards.size()>1&&original.cards.get(1).apps.size()==1,"A single-app side card is available");
        side=window(original.cards.get(1).focusedWindowId);require(side!=null,"Original side window is live");resources=identities();
        result.put("phase","running");save();
        gesture("merge",false,()->restoreAndReady(()->gesture("cancel",true,()->{
            call("setFullscreen",true);later(800,()->gesture("fullscreen-merge",false,()->{
                call("setFullscreen",false);later(800,this::finish);
            }));
        })));
    }
    private void gesture(String label,boolean cancel,Step next)throws Exception{
        side=window(original.cards.get(1).focusedWindowId);require(side!=null&&!slots().primaryCard((Integer)field(side,"id")),label+" starts from the side card");
        WorkspaceDefinition before=draft().snapshot();float[] initial=sample((View)side);
        StageLayout.Bounds sideBounds=(StageLayout.Bounds)call("target",slots().slotOf((Integer)field(side,"id")));
        StageLayout.Bounds mainBounds=((StageLayout)call("layout")).target(0,0);
        final float startX=(sideBounds.left+sideBounds.right)/2,startY=(sideBounds.top+sideBounds.bottom)/2;
        final float endX=mainBounds.left+mainBounds.width()*.62f;
        final float endY=Math.max(mainBounds.top+dp(40),Math.min(mainBounds.bottom-dp(40),startY+dp(48)));
        trace=new Trace((View)side);down=SystemClock.uptimeMillis();result.put("phase",label);save();
        event(MotionEvent.ACTION_DOWN,startX,startY);event(MotionEvent.ACTION_MOVE,startX+dp(24),startY);
        require(SystemClock.uptimeMillis()-down<250,label+" inward movement arms merge without long-press");
        require((Boolean)field(activity,"railDragArmed")&&(Boolean)field(activity,"railDragDirect"),label+" direct drag owns the gesture");
        require((Boolean)field(side,"railDragging")&&((View)side).getAlpha()>.99f,label+" lifted card stays opaque");
        later(60,()->{
            event(MotionEvent.ACTION_MOVE,startX+(endX-startX)*.45f,startY+(endY-startY)*.45f);
            later(60,()->{
                event(MotionEvent.ACTION_MOVE,startX+(endX-startX)*.75f,startY+(endY-startY)*.75f);
                later(60,()->{
                    event(MotionEvent.ACTION_MOVE,endX,endY);
                    require(Math.abs(((StageMotion)field(side,"sweepY")).value-(endY-startY))<.5f,label+" follows vertical finger movement");
                    require(Math.abs(((View)side).getRotationY())<1,label+" flattens side perspective during approach");
                    later(60,()->{
                        trace.released=true;event(cancel?MotionEvent.ACTION_CANCEL:MotionEvent.ACTION_UP,endX,endY);
                        ready(()->{
                            trace.finish(label);require(resources.equals(identities()),label+" preserves displays and Surfaces");
                            require(!(Boolean)field(side,"railDragging"),label+" finishes the lifted state");
                            if(cancel){
                                require(draft().snapshot()==before,label+" leaves the draft unchanged");
                                float[] restored=sample((View)side);for(int i=0;i<4;i++)require(Math.abs(initial[i]-restored[i])<3,label+" restores display rectangle "+i);
                            }else{
                                require(draft().snapshot().cards.size()==original.cards.size()-1,label+" merges instead of dismissing");
                                require(draft().snapshot().cards.get(0).apps.size()==original.cards.get(0).apps.size()+original.cards.get(1).apps.size(),label+" appends the dragged app to the split");
                            }
                            next.run();
                        });
                    });
                });
            });
        });
    }
    private void event(int action,float x,float y)throws Exception{
        View scene=(View)field(activity,"scene");int[] origin=new int[2];scene.getLocationOnScreen(origin);
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x+origin[0],y+origin[1],0);
        event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);activity.dispatchTouchEvent(event);event.recycle();
    }
    private float[] sample(View view)throws Exception{return new float[]{view.getTranslationX(),view.getTranslationY(),(Integer)field(view,"canvasWidth")*view.getScaleX(),(Integer)field(view,"canvasHeight")*view.getScaleY(),view.getRotationY(),view.getAlpha()};}
    private final class Trace implements ViewTreeObserver.OnPreDrawListener{
        final View view;final JSONArray samples=new JSONArray();float[] previous;boolean released,checkedRelease;String error;
        Trace(View view){this.view=view;activity.getWindow().getDecorView().getViewTreeObserver().addOnPreDrawListener(this);}
        @Override public boolean onPreDraw(){try{
            float[] current=sample(view);
            if(released&&!checkedRelease){
                checkedRelease=true;if(previous==null)error="No pre-release frame";
                else{
                    float limit=dp(48);for(int i=0;i<4;i++)if(Math.abs(current[i]-previous[i])>limit)error="Release jumped display geometry "+i+": "+previous[i]+" -> "+current[i];
                    if(Math.abs(current[4]-previous[4])>12)error="Release jumped perspective";
                    if(Math.abs(current[5]-previous[5])>.05f)error="Release flashed card opacity";
                }
            }
            if((Boolean)field(view,"railDragging")&&current[5]<.99f)error="Merge drag reused dismissal fade";
            for(Object w:windows()){View cover=(View)field(w,"cover");if(cover.getVisibility()==View.VISIBLE&&cover.getAlpha()>.05f)error="Loading cover interrupted live drag";}
            JSONObject frame=new JSONObject().put("released",released).put("x",current[0]).put("y",current[1]).put("width",current[2]).put("height",current[3]).put("rotation",current[4]).put("alpha",current[5]);
            Object springY=field(view,"y"),springSweepY=field(view,"sweepY");
            frame.put("baseY",field(springY,"value")).put("sweepY",field(springSweepY,"value"));
            frame.put("resizing",field(activity,"resizing"));frame.put("requested",field(view,"requestedCanvas")!=null);samples.put(frame);previous=current;
        }catch(Exception exception){if(error==null)error=exception.toString();}return true;}
        void close(){activity.getWindow().getDecorView().getViewTreeObserver().removeOnPreDrawListener(this);if(trace==this)trace=null;}
        void finish(String label)throws Exception{close();result.put("frames-"+label,samples);require(checkedRelease,label+" sampled the release frame");require(samples.length()>3,label+" sampled continuous frames");require(error==null,label+" continuous handoff: "+error);}
    }
    private void applyOriginal()throws Exception{
        checkRestoreTargets(original);
        draft().replace(original);
        call("groupChanged");
    }
    private void restoreAndReady(Step next)throws Exception{applyOriginal();ready(next);}
    private void finish()throws Exception{restoreAndReady(()->{require(draft().snapshot()==original,"Original draft and stable card IDs restored");result.put("phase","complete");save();recovery().delete();});}
    private void fail(Exception error){
        Exception restoreError=null;
        try{
            if(trace!=null)trace.close();
            if(original!=null&&draft()!=null)applyOriginal();
        }catch(Exception failure){restoreError=failure;}
        try{
            result.put("phase","failed").put("error",error.toString());
            if(restoreError!=null)result.put("restoreError",restoreError.toString());
            save();
        }catch(Exception ignored){}
    }
    private void save()throws Exception{result.put("checks",checks);try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"rail-merge-validation-result.json"))){out.write(result.toString(2).getBytes(StandardCharsets.UTF_8));}}
}
