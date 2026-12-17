package cn.paperfly.workbench;

import android.annotation.SuppressLint;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Shell-only task visibility transactions for displays already validated by the engine. */
@SuppressLint({"PrivateApi","BlockedPrivateApi"})
final class LiveTaskVisibility implements LiveWindowActivity.Backend {
    private final LiveTaskCompat tasks;
    private final LiveTaskTransaction transactions;

    LiveTaskVisibility()throws Exception{
        tasks = LiveTaskCompat.connect();
        transactions = new LiveTaskTransaction();
    }

    @Override public List<LiveWindowActivity.Task> snapshot()throws Exception{
        List<LiveWindowActivity.Task> result=new ArrayList<>();
        for (LiveTaskCompat.Root root : tasks.roots(true)) {
            result.add(new LiveWindowActivity.Task(root.id, root.displayId, root.userId, root.token, root.focused));
        }
        return result;
    }

    @Override public void apply(List<LiveWindowActivity.Task> tasks,boolean active,Set<Object> inputTokens)throws Exception{
        if(active&&LiveCanvasPolicy.needsTaskRevealTransition(android.os.Build.MANUFACTURER,
                android.os.Build.DEVICE,android.os.Build.VERSION.SDK_INT)){
            Object transaction=transactions.create();
            for(LiveWindowActivity.Task task:tasks)if(inputTokens.contains(task.token))
                transactions.setFocusableIfSupported(transaction,task.token,true);
            transactions.apply(transaction);
            for(LiveWindowActivity.Task task:tasks)transactions.show(task.token,true);
            Log.i("WorkbenchLive","VISIBILITY transition tasks="+tasks.size()+" inputTokens="+inputTokens.size());
            return;
        }
        Object transaction=transactions.create();
        for(LiveWindowActivity.Task task:tasks){
            transactions.setHidden(transaction,task.token,!active);
            if(inputTokens.contains(task.token))transactions.setFocusableIfSupported(transaction,task.token,active);
        }
        transactions.apply(transaction);
        Log.i("WorkbenchLive","VISIBILITY active="+active+" tasks="+tasks.size()+" inputTokens="+inputTokens.size());
    }
}
