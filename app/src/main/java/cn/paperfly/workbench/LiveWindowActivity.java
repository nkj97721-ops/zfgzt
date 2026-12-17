package cn.paperfly.workbench;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Session-only live window activity coordination. No Android, UI or persistence dependencies. */
final class LiveWindowActivity {
    interface Window {
        int displayId();
        int userId();
        boolean isActive();
        void setActive(boolean active);
        Set<Object> inputTokens();
    }

    static final class Task {
        final int id,display,user;
        final Object token;
        final boolean focused;
        Task(int id,int display,int user,Object token,boolean focused){
            this.id=id;this.display=display;this.user=user;this.token=token;this.focused=focused;
        }
    }

    interface Backend {
        List<Task> snapshot() throws Exception;
        void apply(List<Task> tasks,boolean active,Set<Object> inputTokens) throws Exception;
    }

    interface BackendFactory {
        Backend create() throws Exception;
    }

    interface CheckedOperation {
        void run() throws Exception;
    }

    static boolean runInputIfActive(Map<Integer,? extends Window> windows,int displayId,
            CheckedOperation input) throws Exception{
        if(windows==null||input==null)return false;
        Window window=windows.get(displayId);
        if(window==null||!window.isActive())return false;
        input.run();
        return true;
    }

    static final class Result {
        final boolean success;
        final String detail;
        private final int[] resumed;
        Result(boolean success,String detail){this(success,detail,new int[0]);}
        Result(boolean success,String detail,int[] resumed){
            this.success=success;this.detail=detail;this.resumed=resumed==null?new int[0]:resumed.clone();
        }
        int[] resumedDisplays(){return resumed.clone();}
    }

    static Result runResumed(List<? extends Window> windows,int[] displayIds,BackendFactory backendFactory,
            CheckedOperation operation){
        if(windows==null||displayIds==null)return new Result(false,"窗口或显示器列表不可用");
        if(operation==null)return new Result(false,"画布调整操作不可用");
        Map<Integer,Window> owned=new HashMap<>();
        for(Window window:windows){
            if(window==null||owned.put(window.displayId(),window)!=null)return new Result(false,"自有显示器状态无效");
        }
        Set<Integer> requested=new LinkedHashSet<>();
        List<Integer> paused=new ArrayList<>();
        for(int display:displayIds){
            Window window=owned.get(display);
            if(display<=0||window==null)return new Result(false,"显示器不属于当前工作台："+display);
            if(!requested.add(display))return new Result(false,"显示器列表存在重复项："+display);
            if(!window.isActive())paused.add(display);
        }
        int[] resumed=new int[paused.size()];for(int i=0;i<resumed.length;i++)resumed[i]=paused.get(i);
        if(resumed.length>0){
            Result changed;
            try{changed=setActive(windows,resumed,true,backendFactory.create());}
            catch(Exception|LinkageError error){return new Result(false,"窗口状态事务不可用："+describe(error));}
            if(!changed.success)return new Result(false,changed.detail);
        }
        try{operation.run();}
        catch(Exception error){return new Result(false,describe(error),resumed);}
        return new Result(true,resumed.length==0?"窗口无需恢复":"已恢复 "+resumed.length+" 个显示器",resumed);
    }

    static Result restoreForBackground(List<? extends Window> windows,Backend backend){
        if(windows==null||backend==null)return new Result(false,"窗口事务不可用");
        List<Window> paused=new ArrayList<>();
        for(Window window:windows){
            if(window==null)return new Result(false,"自有显示器状态无效");
            if(!window.isActive())paused.add(window);
        }
        if(paused.isEmpty())return new Result(true,"没有暂停窗口需要后台恢复");
        int[] displays=new int[paused.size()];
        for(int i=0;i<displays.length;i++)displays[i]=paused.get(i).displayId();
        return setActive(paused,displays,true,backend,false,false);
    }

    static Result reapplyActive(List<? extends Window> windows,int[] displayIds,boolean active,Backend backend){
        return setActive(windows,displayIds,active,backend,true,true);
    }

    static Result setActive(List<? extends Window> windows,int[] displayIds,boolean active,Backend backend){
        return setActive(windows,displayIds,active,backend,true,false);
    }

    private static Result setActive(List<? extends Window> windows,int[] displayIds,boolean active,Backend backend,
            boolean updatePreference,boolean force){
        if(windows==null||backend==null)return new Result(false,"窗口事务不可用");
        if(displayIds==null||displayIds.length==0)return new Result(false,"显示器列表不能为空");
        Map<Integer,Window> owned=new HashMap<>();
        for(Window window:windows){
            if(window==null||owned.put(window.displayId(),window)!=null)return new Result(false,"自有显示器状态无效");
        }
        Set<Integer> requested=new LinkedHashSet<>();
        List<Window> selectedWindows=new ArrayList<>();
        for(int display:displayIds){
            Window window=owned.get(display);
            if(display<=0||window==null)return new Result(false,"显示器不属于当前工作台："+display);
            if(!requested.add(display))return new Result(false,"显示器列表存在重复项："+display);
            selectedWindows.add(window);
        }
        List<Task> snapshot;
        try{snapshot=backend.snapshot();}
        catch(Exception|LinkageError error){return new Result(false,"无法核实当前根任务："+describe(error));}
        List<Task> selectedTasks=new ArrayList<>();
        Set<Integer> populated=new LinkedHashSet<>();
        if(snapshot!=null)for(Task task:snapshot){
            if(task==null||!requested.contains(task.display))continue;
            Window owner=owned.get(task.display);
            if(task.id<0||task.token==null)return new Result(false,"显示器根任务身份无效："+task.display);
            if(task.user!=owner.userId())return new Result(false,"显示器根任务用户不匹配："+task.display);
            selectedTasks.add(task);populated.add(task.display);
        }
        for(int display:requested)if(!populated.contains(display))
            return new Result(false,"显示器当前没有可操作的根任务："+display);
        for(Task task:selectedTasks)if(task.focused)
            owned.get(task.display).inputTokens().add(task.token);
        boolean unchanged=true;
        Set<Object> inputTokens=new LinkedHashSet<>();
        for(Window window:selectedWindows){
            if(window.isActive()!=active)unchanged=false;
            inputTokens.addAll(window.inputTokens());
        }
        if(unchanged&&!force)return new Result(true,active?"窗口已经处于恢复状态":"窗口已经处于暂停状态");
        try{backend.apply(selectedTasks,active,inputTokens);}
        catch(Exception|LinkageError error){
            String detail=(active?"恢复窗口失败：":"暂停窗口失败：")+describe(error);
            try{
                backend.apply(selectedTasks,true,inputTokens);
                if(updatePreference)for(Window window:selectedWindows)window.setActive(true);
                return new Result(false,detail+"；已恢复可见和输入");
            }catch(Exception|LinkageError cleanup){
                if(updatePreference)for(Window window:selectedWindows)window.setActive(false);
                return new Result(false,detail+"；恢复可见和输入失败："+describe(cleanup));
            }
        }
        if(updatePreference)for(Window window:selectedWindows)window.setActive(active);
        return new Result(true,(active?"已恢复 ":"已暂停 ")+selectedWindows.size()+" 个显示器，共 "
                +selectedTasks.size()+" 个根任务");
    }

    private static String describe(Throwable error){
        Throwable cause=error;
        while(cause.getCause()!=null)cause=cause.getCause();
        return cause.toString();
    }
}
