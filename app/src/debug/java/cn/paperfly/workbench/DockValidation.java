package cn.paperfly.workbench;

import android.os.*;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import cn.paperfly.workbench.model.*;
import java.io.*;
import java.lang.reflect.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

/** Private finite Dock regression. No apps are installed, added or removed. */
final class DockValidation {
    private final StageActivity activity;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final JSONArray checks=new JSONArray();
    private final JSONObject result=new JSONObject();
    private final long deadline=SystemClock.uptimeMillis()+90000;
    private WorkspaceDefinition baseline;
    private Map<Integer,String> resources;
    private Map<Integer,String> canvases;
    private SwapTrace swapTrace;
    private DockValidation(StageActivity activity){this.activity=activity;}
    static void attach(StageActivity activity){File arm=new File(activity.getFilesDir(),"dock-validation-pending");if(arm.isFile()&&arm.delete()){DockValidation test=new DockValidation(activity);test.ready(test::start);}}
    private Object field(Object value,String name)throws Exception{Field f=value.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(value);}
    private Object call(String name,Object... args)throws Exception{for(Method m:StageActivity.class.getDeclaredMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length){m.setAccessible(true);return m.invoke(activity,args);}throw new NoSuchMethodException(name);}
    private interface Step{void run()throws Exception;}
    private void later(long delay,Step next){main.postDelayed(()->{try{next.run();}catch(Exception e){fail(e);}},delay);}
    private void ready(Step next){later(300,()->{
        if(SystemClock.uptimeMillis()>deadline)throw new IOException("Timed out");
        if(!(Boolean)field(activity,"started")||(Boolean)field(activity,"resizing")||(Boolean)field(activity,"animating")){
            ready(next);return;
        }
        for(Object w:windows())if(!(Boolean)field(w,"ready")||field(w,"requestedCanvas")!=null){
            ready(next);return;
        }
        next.run();
    });}
    @SuppressWarnings("unchecked") private List<Object> windows()throws Exception{return new ArrayList<>((List<Object>)field(activity,"windows"));}
    private WorkspaceDraft draft()throws Exception{return (WorkspaceDraft)field(activity,"draft");}
    private StageDock dock()throws Exception{return (StageDock)field(activity,"dock");}
    private int dp(float n){return WorkbenchUi.dp(activity,n);}
    private void require(boolean ok,String message)throws Exception{if(!ok)throw new IOException(message);checks.put(message);save();}
    private Map<Integer,String> identities()throws Exception{return identities(true);}
    private Map<Integer,String> identities(boolean canvas)throws Exception{Map<Integer,String> map=new LinkedHashMap<>();for(Object w:windows())map.put((Integer)field(w,"id"),field(w,"display")+":"+System.identityHashCode(field(w,"activeSurface"))+(canvas?":"+field(w,"canvasWidth")+"x"+field(w,"canvasHeight")+"@"+field(w,"canvasDensity"):""));return map;}
    private void sameResources(String label)throws Exception{require(resources.equals(identities(false)),label+" preserves displays and Surfaces");}
    private void sameCanvases(String label)throws Exception{require(canvases.equals(identities()),label+" preserves canvases");}
    private void same(String label)throws Exception{sameResources(label);sameCanvases(label);}
    private void layout(StageDock view,int width){view.measure(View.MeasureSpec.makeMeasureSpec(dp(width),View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(view.heightPx(),View.MeasureSpec.EXACTLY));view.layout(0,0,view.getMeasuredWidth(),view.getMeasuredHeight());}
    private void bounds(StageDock view,String label)throws Exception{
        View add=(View)field(view,"addButton");require(add.getWidth()==dp(48)&&add.getHeight()==dp(48),label+" add target is 48dp");
        require(add.getTop()==dp(4)&&view.getHeight()-add.getBottom()==dp(4),label+" has equal 4dp top and bottom insets");
        if(view==dock()){
            FrameLayout.LayoutParams params=(FrameLayout.LayoutParams)view.getLayoutParams();
            require(view.getHeight()+params.bottomMargin==dp(StageLayout.DOCK_INSET_DP),label+" fits the reserved bottom inset");
        }
        require(add.getRight()==view.getWidth()-view.getPaddingRight()&&add.getBottom()<=view.getHeight()-view.getPaddingBottom(),label+" add action fits without trailing blank space");
        View scroll=(View)field(view,"scroll");require(scroll.getVisibility()==View.GONE||scroll.getRight()<=add.getLeft(),label+" app strip does not overlap add action");
        require(!contains(view,"窗口总览"),label+" has no overview entry");
    }
    private boolean contains(View view,String label){if((view.getContentDescription()!=null&&view.getContentDescription().toString().contains(label))||(view instanceof TextView&&((TextView)view).getText().toString().contains(label)))return true;if(view instanceof android.view.ViewGroup){android.view.ViewGroup g=(android.view.ViewGroup)view;for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),label))return true;}return false;}
    private void fixtures()throws Exception{
        StageDock test=new StageDock(activity);List<StageDock.Item> items=new ArrayList<>();
        for(int count:new int[]{0,1,4,24}){
            items.clear();for(int i=0;i<count;i++)items.add(new StageDock.Item(i,"test"+i+"/.Main","Window "+i,null,i==0,i<2?DockModel.PINNED:i<5?DockModel.RUNNING:DockModel.RECENT));
            test.render(items,item->{},item->{},()->{});layout(test,320);bounds(test,"Fixture "+count);
            require(test.getWidth()<=dp(320),"Fixture "+count+" respects available width");
        }
        HorizontalScrollView scroll=(HorizontalScrollView)field(test,"scroll");LinearLayout row=(LinearLayout)field(test,"row");View first=row.getChildAt(0);
        TextView selectedLabel=(TextView)field(first,"label");require(first.getWidth()==dp(132)&&selectedLabel.getVisibility()==View.VISIBLE&&"Window 0".contentEquals(selectedLabel.getText()),"Selected Dock item expands and displays its app name");
        scroll.scrollTo(row.getWidth(),0);int previous=scroll.getScrollX();require(previous>0,"Overflow apps can scroll");
        test.render(new ArrayList<>(items),item->{},item->{},()->{});layout(test,320);
        require(first==row.getChildAt(0)&&scroll.getScrollX()==previous,"Metadata refresh preserves tiles and scroll position");bounds(test,"Scrolled fixture");
        StageDock.Item child=new StageDock.Item(1,"fixture/.Main","Fixture app",null,true,DockModel.PINNED);
        StageDock.Item folder=new StageDock.Item("fixture","Fixture folder",Collections.singletonList(child));
        test.render(Collections.singletonList(folder),item->{},item->{},()->{});layout(test,320);
        View folderTile=test.tile(folder.key);
        require(folderTile.getWidth()==dp(48)&&folderTile.isSelected()&&contains(folderTile,"Fixture folder"),
                "Folder stays one tile wide and indicates its focused member");
        bounds(test,"Folder fixture");
        folderLabelFixture();
    }
    private void folderLabelFixture()throws Exception{
        FrameLayout scene=(FrameLayout)field(activity,"scene");
        DockPopover popover=(DockPopover)field(activity,"dockPopover");
        View anchor=new View(activity);
        int size=dp(48);
        scene.addView(anchor,new FrameLayout.LayoutParams(size,size,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL));
        int left=(scene.getWidth()-size)/2;
        int top=scene.getHeight()-size-dp(8);
        anchor.layout(left,top,left+size,top+size);
        String longName="崩坏：星穹铁道";
        List<StageDock.Item> members=new ArrayList<>();
        for(int i=0;i<6;i++)members.add(new StageDock.Item(-1,"fixture"+i+"/.Main",i==0?longName:"应用 "+i,null,false,DockModel.PINNED));
        StageDock.Item folder=new StageDock.Item("label-fixture","名称验证",members);
        try{
            popover.showFolder(anchor,folder,item->{},(item,view)->{});
            require(popover.isShowing(),"Folder label fixture opens on an attached stage anchor");
            View panel=(View)field(popover,"panel");
            FrameLayout.LayoutParams bounds=(FrameLayout.LayoutParams)panel.getLayoutParams();
            panel.layout(bounds.leftMargin,bounds.topMargin,bounds.leftMargin+bounds.width,bounds.topMargin+bounds.height);
            Map<?,?> tiles=(Map<?,?>)field(field(popover,"folderGrid"),"tiles");
            View tile=(View)tiles.get(members.get(0).key);
            TextView label=(TextView)field(tile,"label");
            Layout text=label.getLayout();
            require(text!=null&&text.getLineCount()==1&&label.getEllipsize()==TextUtils.TruncateAt.END
                            &&longName.contentEquals(label.getText())&&longName.contentEquals(tile.getContentDescription()),
                    "Folder app label uses one line and exposes its full accessible name");
            float labelSize=TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP,11,label.getResources().getDisplayMetrics());
            require(tile.getMeasuredWidth()<=dp(96)&&Math.abs(label.getTextSize()-labelSize)<.01f,
                    "Folder app labels use 11sp and cells stay within 96dp");
            if(scene.getWidth()>=dp(500)&&activity.getResources().getConfiguration().fontScale<=1f){
                require(tile.getMeasuredWidth()==dp(96)&&panel.getPaddingLeft()==dp(11)
                                &&panel.getPaddingRight()==dp(11)&&text.getEllipsisCount(0)==0,
                        "Tablet folder shows 崩坏：星穹铁道 in a 96dp cell with 11dp panel insets");
            }
        }finally{
            popover.dismiss();
            scene.removeView(anchor);
        }
    }
    private void start()throws Exception{
        baseline=draft().snapshot();resources=identities(false);canvases=identities();result.put("phase","running");fixtures();bounds(dock(),"Live normal Dock");menus(0);
    }
    private void menus(int index)throws Exception{
        if(index==3){modes();return;}
        if(index==1){longPressMenu();return;}
        if(index==0)call("windowMenu");else call("showShortcuts");
        later(200,()->{WorkbenchDialog dialog=(WorkbenchDialog)field(activity,"activeDialog");require(!contains(dialog.body,"总览")&&!contains(dialog.body,"此应用所有窗口"),"Menu "+index+" has no overview entry or instructions");
            if(index==0)require(!contains(dialog.body,"应用全屏")&&!contains(dialog.body,"最小化")&&!contains(dialog.body,"侧栏显示")&&!contains(dialog.body,"添加应用"),"Main menu omits deleted commands and keeps add actions outside");
            if(index==2)require(!contains(dialog.body,"Ctrl + Alt + F")&&!contains(dialog.body,"Ctrl + Alt + M")&&!contains(dialog.body,"Ctrl + Alt + R"),"Shortcut help omits deleted commands");
            dialog.dismiss();later(200,()->menus(index+1));});
    }

    @SuppressWarnings("unchecked") private Map<String,View> tiles()throws Exception{
        return (Map<String,View>)field(dock(),"tiles");
    }

    private View tileForWindow(int id)throws Exception{
        for(View tile:tiles().values()){
            StageDock.Item item=(StageDock.Item)field(tile,"item");
            if(item.id==id||item.children.stream().anyMatch(child->child.id==id))return tile;
        }
        throw new IOException("Missing Dock tile for window "+id);
    }

    private void touch(long down,int action,int x,int y){
        MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);
        event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
        try{activity.dispatchTouchEvent(event);}finally{event.recycle();}
    }

    private void revealTile(View tile)throws Exception{
        HorizontalScrollView scroll=(HorizontalScrollView)field(dock(),"scroll");
        if(tile.getLeft()<scroll.getScrollX()||tile.getRight()>scroll.getScrollX()+scroll.getWidth())scroll.scrollTo(tile.getLeft(),0);
    }

    private void longPressMenu()throws Exception{
        CardSession slots=(CardSession)field(activity,"slots");
        View tile=tileForWindow(slots.primary());
        revealTile(tile);
        int[] position=new int[2];tile.getLocationInWindow(position);
        Rect visible=new Rect();
        require(tile.getLocalVisibleRect(visible),"Dock long-press target is visible");
        int x=position[0]+visible.centerX(),y=position[1]+visible.centerY();
        DockPopover popover=(DockPopover)field(activity,"dockPopover");
        long down=SystemClock.uptimeMillis();
        touch(down,MotionEvent.ACTION_DOWN,x,y);
        later(ViewConfiguration.getLongPressTimeout()+175,()->{
            require(popover.isShowing(),"Long-press menu appears before touch release");
            View menu=(View)field(popover,"panel");
            Rect menuRect=new Rect(),tileRect=new Rect();
            require(menu.getGlobalVisibleRect(menuRect)&&tile.getGlobalVisibleRect(tileRect)&&menuRect.bottom<=tileRect.top,
                    "Dock menu is anchored above the tile");
            require(field(activity,"activeDialog")==null&&!contains(menu,"总览")&&!contains(menu,"当前应用全屏")&&!contains(menu,"最小化"),
                    "Dock menu stays in Stage and omits removed commands");
            touch(down,MotionEvent.ACTION_UP,x,y);
            require(popover.isShowing()&&popover.anchor()==tile,"Releasing a held tile keeps its menu open");
            activity.onBackPressed();
            require(!popover.isShowing(),"Back dismisses the Dock menu");
            same("Dock menu");
            long cancelled=SystemClock.uptimeMillis();
            touch(cancelled,MotionEvent.ACTION_DOWN,x,y);touch(cancelled,MotionEvent.ACTION_CANCEL,x,y);
            later(ViewConfiguration.getLongPressTimeout()+100,()->{
                require(!popover.isShowing(),"Cancelled touch never opens a menu");
                staleWindowMenu(tile,popover);
                menus(2);
            });
        });
    }
    private void staleWindowMenu(View tile,DockPopover popover)throws Exception{
        Object window=call("primary");
        int id=(Integer)field(window,"id");
        StageDock.Item item=(StageDock.Item)field(tile,"item");
        if(item.isFolder())item=item.children.stream().filter(child->child.id==id).findFirst().get();
        call("showDockActions",item,tile);
        require(popover.isShowing(),"A live Dock window opens its actions");
        View menu=(View)field(popover,"panel");
        ArrayList<View> close=new ArrayList<>();
        menu.findViewsWithText(close,"关闭此窗口",View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION);
        require(close.size()==1,"A live Dock window offers exactly one close action");

        WorkspaceDraft current=draft();
        WorkspaceDefinition before=current.snapshot();
        try{
            // Reproduce a recovery draft dropping a card while the old window and Dock tile still exist.
            current.removeWindow((String)field(window,"windowId"));
            CardSession slots=(CardSession)field(activity,"slots");
            require(slots.card(id)==null&&call("byId",id)==window,"The stale Dock item still has a view but no card");
            require(close.get(0).performClick()&&!popover.isShowing()&&call("byId",id)==window,
                    "A captured Dock close action ignores a window whose card has disappeared");
            call("showDockActions",item,tile);
            require(!popover.isShowing(),"A stale running Dock item cannot reopen its menu");
        }finally{
            current.replace(before);
            popover.dismiss();
        }
        same("Stale Dock actions");
    }
    private void primaryFillsWorkspace()throws Exception{
        View window=(View)call("primary");StageLayout.Bounds target=((StageLayout)call("layout")).target(0,0);
        float[] corners={0,0,(Integer)field(window,"canvasWidth"),(Integer)field(window,"canvasHeight")};window.getMatrix().mapPoints(corners);
        float left=corners[0]+window.getLeft(),top=corners[1]+window.getTop(),right=corners[2]+window.getLeft(),bottom=corners[3]+window.getTop();
        require(Math.abs(left-target.left)<2&&Math.abs(top-target.top)<2&&Math.abs(right-target.right)<2&&Math.abs(bottom-target.bottom)<2,"Workspace fullscreen primary fills every edge");
        View scene=(View)field(activity,"scene");
        float outerGap=draft().snapshot().style.railRight?left:scene.getWidth()-right;
        require(Math.abs(outerGap)<1,"Workspace fullscreen reaches the screen edge opposite the rail: gap="+outerGap);
    }
    private void workspaceFullscreenCanvas()throws Exception{
        CardSession slots=(CardSession)field(activity,"slots");Map<Integer,String> now=identities();
        for(Object w:windows()){
            int id=(Integer)field(w,"id");boolean primary=slots.primaryCard(id);
            require(primary!=canvases.get(id).equals(now.get(id)),(primary?"Workspace fullscreen resizes primary canvas":"Workspace fullscreen preserves side canvas")+" "+field(w,"windowId"));
            if(!primary)continue;
            float viewWidth=(float)((StageMotion)field(w,"width")).value,viewHeight=(float)((StageMotion)field(w,"height")).value;
            float shown=viewWidth/viewHeight;
            float canvas=(Integer)field(w,"canvasWidth")/(float)(Integer)field(w,"canvasHeight");
            StageLayout.Bounds target=((StageLayout)call("layout")).target(0,0);
            require(Math.abs(shown-canvas)<.003f,"Workspace fullscreen primary is not stretched: "+field(w,"windowId")+" shown="+shown+" ("+viewWidth+"x"+viewHeight+") canvas="+canvas+" ("+field(w,"canvasWidth")+"x"+field(w,"canvasHeight")+"@"+field(w,"canvasDensity")+") target="+target.left+","+target.top+"-"+target.right+","+target.bottom);
        }
        sameResources("Workspace fullscreen");
    }
    private void modes()throws Exception{
        call("setFullscreen",true);ready(()->{
            require(dock().getVisibility()==View.GONE,"Workspace fullscreen hides Dock");
            require(((View)field(activity,"dockReveal")).getVisibility()==View.GONE,"Workspace fullscreen hides Dock reveal");
            require(((View)field(activity,"restoreButton")).getVisibility()==View.VISIBLE,"Workspace fullscreen keeps menu");
            require(((StageLayout)call("layout")).target(1,0).width()>0,"Workspace fullscreen keeps sidebar geometry");
            require(((StageLayout)call("layout")).dockInset==0,"Workspace fullscreen releases Dock inset");primaryFillsWorkspace();workspaceFullscreenCanvas();fullscreenSwap();
        });
    }
    private void fullscreenSwap()throws Exception{
        CardSession slots=(CardSession)field(activity,"slots");
        Object original=call("primary");
        int originalId=(Integer)field(original,"id");
        for(Object side:windows()){
            int sideId=(Integer)field(side,"id");
            if(slots.primaryCard(sideId)||slots.card(sideId).apps.size()!=1||
                    WindowCanvasPolicy.requiresNativeCanvas(Build.MANUFACTURER,(String)field(side,"component")))continue;
            Map<Integer,String> before=identities();
            call("select",side);
            require(!(Boolean)field(activity,"resizing")&&before.equals(identities()),"Fullscreen swap starts moving on the existing canvases");
            later(80,()->{
                require(!(Boolean)field(activity,"resizing")&&before.equals(identities()),"Fullscreen swap keeps both canvases during motion");
                call("select",original);
                ready(()->{
                    require(before.equals(identities()),"Reversing fullscreen swap skips the obsolete canvas resize");
                    call("select",side);
                    ready(()->{
                        require(slots.primary()==sideId,"Fullscreen swap selects the side card");
                        primaryFillsWorkspace();
                        Map<Integer,String> adapted=identities();
                        require(!before.get(sideId).equals(adapted.get(sideId))&&before.get(originalId).equals(adapted.get(originalId)),
                                "Only the promoted fullscreen card adapts its canvas after motion");
                        call("select",original);
                        ready(()->{
                            require(slots.primary()==originalId&&adapted.equals(identities()),"Returning to the fullscreen card reuses both canvases");
                            sameResources("Fullscreen swaps");
                            exitFullscreen();
                        });
                    });
                });
            });
            return;
        }
        exitFullscreen();
    }
    private void exitFullscreen()throws Exception{
        call("setFullscreen",false);
        ready(()->{boolean expected=((DockAutoHide)field(activity,"dockVisibility")).visible();require(dock().getVisibility()==(expected?View.VISIBLE:View.GONE),"Fullscreen exit restores Dock preference");same("Fullscreen exit");switchWindow();});
    }
    private void switchWindow()throws Exception{
        CardSession slots=(CardSession)field(activity,"slots");
        for(Object w:windows())if(!slots.primaryCard((Integer)field(w,"id"))){int id=(Integer)field(w,"id");
            View original=(View)call("primary");
            View incoming=(View)w;
            boolean trace=canTraceSwap(slots,original,incoming);
            if(trace)swapTrace=new SwapTrace(original,incoming);
            View tile=tileForWindow(id);StageDock.Item item=(StageDock.Item)field(tile,"item");
            if(item.isFolder()){
                revealTile(tile);
                tile.performClick();
                DockPopover popover=(DockPopover)field(activity,"dockPopover");
                require(popover.isShowing(),"Folder tile opens an in-stage app grid");
                StageDock.Item child=item.children.stream().filter(entry->entry.id==id).findFirst().get();
                Map<?,?> children=(Map<?,?>)field(field(popover,"folderGrid"),"tiles");
                ((View)children.get(child.key)).performClick();
                require(!popover.isShowing(),"Folder app selection closes its grid");
            }else{
                tile.performClick();
                StageDock.Item updated=(StageDock.Item)field(tileForWindow(id),"item");
                require(updated.selected,"Dock highlights the new primary as soon as it is selected");
            }
            ready(()->{
                require(slots.primary()==id,"Dock click selects side card");same("Dock switch");
                if(trace){checkForwardSwap();reverseSwap(incoming,original,id);}
                else restoreAfterSwitch();
            });return;}
        picker();
    }
    private boolean canTraceSwap(CardSession slots,View original,View incoming)throws Exception{
        if(original==null||baseline.style.cardMode==WorkspaceStyle.CARDS_ICONS)return false;
        for(View view:new View[]{original,incoming}){
            if(slots.card((Integer)field(view,"id")).apps.size()!=1
                    ||WindowCanvasPolicy.requiresNativeCanvas(Build.MANUFACTURER,(String)field(view,"component")))return false;
        }
        return true;
    }
    private void checkForwardSwap()throws Exception{
        SwapTrace trace=finishSwapTrace("ordinary-swap");
        SwapFrame firstGrowing=trace.frames.stream()
                .filter(frame->frame.incoming.bounds.width()>trace.startIncoming.bounds.width()+dp(4))
                .findFirst().orElse(null);
        require(firstGrowing!=null&&firstGrowing.outgoing.bounds.width()<trace.startOutgoing.bounds.width()-dp(2),
                "Outgoing and incoming cards start moving together");
    }
    private void reverseSwap(View current,View previous,int currentId)throws Exception{
        swapTrace=new SwapTrace(current,previous);
        call("select",previous);
        long untilReverse=100-(SystemClock.uptimeMillis()-swapTrace.startedAt);
        later(Math.max(0,untilReverse),()->{
            SwapTrace trace=swapTrace;
            ProjectedCard beforeOutgoing=new ProjectedCard(current),beforeIncoming=new ProjectedCard(previous);
            trace.reverseAt=SystemClock.uptimeMillis()-trace.startedAt;
            CardSession slots=(CardSession)field(activity,"slots");
            require(slots.primary()==(Integer)field(previous,"id")&&(Boolean)field(activity,"animating")
                            &&beforeIncoming.bounds.width()>trace.startIncoming.bounds.width()+dp(2),
                    "Ordinary swap reverses while the incoming card is in motion: "+trace.reverseAt+" ms");
            call("select",current);
            require(slots.primary()==currentId&&beforeOutgoing.near(new ProjectedCard(current),dp(1))
                            &&beforeIncoming.near(new ProjectedCard(previous),dp(1)),
                    "Ordinary swap reversal retains both projected poses when retargeted");
            ready(()->{
                finishSwapTrace("ordinary-swap-reverse");
                require(slots.primary()==currentId&&trace.startOutgoing.near(new ProjectedCard(current),dp(2))
                                &&trace.startIncoming.near(new ProjectedCard(previous),dp(2)),
                        "Ordinary swap reversal settles at the original projected poses");
                same("Ordinary swap reversal");restoreAfterSwitch();
            });
        });
    }
    private void restoreAfterSwitch()throws Exception{restore();later(700,this::picker);}
    private SwapTrace finishSwapTrace(String name)throws Exception{
        SwapTrace trace=swapTrace;trace.close();swapTrace=null;
        JSONArray frames=new JSONArray();
        for(SwapFrame frame:trace.frames)frames.put(frame.toJson());
        result.put(name,new JSONObject().put("reverseAtMillis",trace.reverseAt).put("frames",frames));
        require(trace.error==null&&trace.frames.size()>=4,"Projected "+name+" records multiple drawn frames: "+trace.error);
        require(trace.frames.stream().noneMatch(frame->frame.resizing||frame.covered),
                "Projected "+name+" uses live frames without resize or loading cover");
        return trace;
    }
    private final class SwapTrace implements ViewTreeObserver.OnPreDrawListener{
        final View outgoing,incoming;
        final ProjectedCard startOutgoing,startIncoming;
        final List<SwapFrame> frames=new ArrayList<>();
        final long startedAt=SystemClock.uptimeMillis();
        long reverseAt=-1;
        Exception error;
        SwapTrace(View outgoing,View incoming){
            this.outgoing=outgoing;this.incoming=incoming;
            startOutgoing=new ProjectedCard(outgoing);startIncoming=new ProjectedCard(incoming);
            activity.getWindow().getDecorView().getViewTreeObserver().addOnPreDrawListener(this);
        }
        @Override public boolean onPreDraw(){
            try{
                CardSession slots=(CardSession)field(activity,"slots");
                frames.add(new SwapFrame(SystemClock.uptimeMillis()-startedAt,slots.primary(),
                        new ProjectedCard(outgoing),new ProjectedCard(incoming),(Boolean)field(activity,"resizing"),
                        covered(outgoing)||covered(incoming)));
            }catch(Exception failure){if(error==null)error=failure;}
            return true;
        }
        void close(){activity.getWindow().getDecorView().getViewTreeObserver().removeOnPreDrawListener(this);}
    }
    private boolean covered(View window)throws Exception{
        View cover=(View)field(window,"cover");return cover.getVisibility()==View.VISIBLE&&cover.getAlpha()>.05f;
    }
    private static final class SwapFrame{
        final long elapsed;
        final int focus;
        final ProjectedCard outgoing,incoming;
        final boolean resizing,covered;
        SwapFrame(long elapsed,int focus,ProjectedCard outgoing,ProjectedCard incoming,boolean resizing,boolean covered){
            this.elapsed=elapsed;this.focus=focus;this.outgoing=outgoing;this.incoming=incoming;
            this.resizing=resizing;this.covered=covered;
        }
        JSONObject toJson()throws JSONException{
            return new JSONObject().put("elapsedMillis",elapsed).put("focus",focus).put("outgoing",outgoing.toJson())
                    .put("incoming",incoming.toJson()).put("resizing",resizing).put("covered",covered);
        }
    }
    private static final class ProjectedCard{
        final float[] corners;
        final RectF bounds=new RectF();
        final float alpha,z;
        ProjectedCard(View view){
            Rect clip=view.getClipBounds();
            if(clip==null)clip=new Rect(0,0,view.getWidth(),view.getHeight());
            corners=new float[]{clip.left,clip.top,clip.right,clip.top,clip.right,clip.bottom,clip.left,clip.bottom};
            view.getMatrix().mapPoints(corners);
            for(int i=0;i<corners.length;i+=2){corners[i]+=view.getLeft();corners[i+1]+=view.getTop();}
            bounds.set(corners[0],corners[1],corners[0],corners[1]);
            for(int i=2;i<corners.length;i+=2)bounds.union(corners[i],corners[i+1]);
            alpha=clip.isEmpty()||view.getVisibility()!=View.VISIBLE?0:view.getAlpha();
            z=view.getZ();
        }
        boolean near(ProjectedCard other,float tolerance){
            for(int i=0;i<corners.length;i++)if(Math.abs(corners[i]-other.corners[i])>tolerance)return false;
            return Math.abs(alpha-other.alpha)<.05f;
        }
        JSONObject toJson()throws JSONException{
            JSONArray points=new JSONArray();for(float point:corners)points.put(point);
            return new JSONObject().put("corners",points).put("alpha",alpha).put("z",z);
        }
    }
    private void picker()throws Exception{
        long clicked=SystemClock.uptimeMillis();
        ((View)field(dock(),"addButton")).performClick();later(400,()->{
            AppPanel panel=(AppPanel)field(activity,"appPanel");
            require(panel!=null&&panel.isShowing(),"Pinned add action opens app picker");
            View decor=panel.getWindow().getDecorView();
            Rect bounds=WindowCompat.currentWindowBounds(activity);
            require(decor.getWidth()>0&&decor.getWidth()<bounds.width()&&decor.getHeight()>0&&decor.getHeight()<bounds.height(),
                    "App picker leaves Stage visible around a bounded window");
            require(activity.findViewById(android.R.id.content).getAlpha()==1f,
                    "App picker preserves the host scene instead of hiding it");
            require(contains(decor,"最近使用"),"App picker defaults to recent usage");
            pickerDirectory(panel,clicked);
        });
    }
    private void pickerDirectory(AppPanel panel,long clicked)throws Exception{
        if(!panel.hasAppDirectory()&&SystemClock.uptimeMillis()-clicked<8000){
            later(150,()->pickerDirectory(panel,clicked));return;
        }
        require(panel.hasAppDirectory()&&panel.visibleAppCount()>0,"App picker exposes a selectable application directory");
        GridView grid=(GridView)field(panel,"grid");
        View first=grid.getChildAt(0);
        require(first!=null&&first.isAttachedToWindow()&&first.isClickable()
                        &&((View)field(first,"name")).getGlobalVisibleRect(new Rect()),
                "The first app tile is attached, labeled and tappable after GridView measurement");
        panel.dismiss();later(400,()->{
            same("Picker dismissal");call("updateOptions",baseline.options.autoHide(true));later(2900,()->{
                require(dock().getVisibility()==View.GONE,"Auto-hide still hides Dock");DockAutoHide visibility=(DockAutoHide)field(activity,"dockVisibility");visibility.reveal();later(200,()->{
                    require(dock().getVisibility()==View.VISIBLE,"Auto-hide reveal restores Dock");same("Auto-hide and reveal");restore();ready(()->{bounds(dock(),"Restored Dock");require(draft().snapshot().cards.get(0).id.equals(baseline.cards.get(0).id),"Original primary card restored");result.put("phase","complete");save();});
                });
            });
        });
    }
    private void restore()throws Exception{if(baseline!=null){draft().replace(baseline);call("groupChanged");}}
    private void fail(Exception e){try{if(swapTrace!=null){swapTrace.close();swapTrace=null;}result.put("phase","failed").put("error",e.toString());call("dismissDockInteraction");restore();save();}catch(Exception ignored){}}
    private void save()throws Exception{result.put("checks",checks);try(FileOutputStream out=new FileOutputStream(new File(activity.getFilesDir(),"dock-validation-result.json"))){out.write(result.toString(2).getBytes(StandardCharsets.UTF_8));}}
}
