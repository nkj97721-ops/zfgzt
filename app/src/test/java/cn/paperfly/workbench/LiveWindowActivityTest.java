package cn.paperfly.workbench;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import static org.junit.Assert.*;

public class LiveWindowActivityTest {
    private static final class Window implements LiveWindowActivity.Window {
        final int display,user;
        final Set<Object> tokens=new LinkedHashSet<>();
        boolean active;
        Window(int display,int user){this(display,user,true);}
        Window(int display,int user,boolean active){this.display=display;this.user=user;this.active=active;}
        @Override public int displayId(){return display;}
        @Override public int userId(){return user;}
        @Override public boolean isActive(){return active;}
        @Override public void setActive(boolean value){active=value;}
        @Override public Set<Object> inputTokens(){return tokens;}
    }
    private static LiveWindowActivity.Task task(int id,int display,int user){
        return task(id,display,user,false);
    }
    private static LiveWindowActivity.Task task(int id,int display,int user,boolean focused){
        return new LiveWindowActivity.Task(id,display,user,new Object(),focused);
    }
    private static final class Call {
        final List<LiveWindowActivity.Task> tasks;
        final boolean active;
        final Set<Object> tokens;
        Call(List<LiveWindowActivity.Task> tasks,boolean active,Set<Object> tokens){
            this.tasks=new ArrayList<>(tasks);this.active=active;this.tokens=new LinkedHashSet<>(tokens);
        }
        List<Integer> ids(){return tasks.stream().map(task->task.id).collect(Collectors.toList());}
    }
    private static final class Fake implements LiveWindowActivity.Backend {
        final List<LiveWindowActivity.Task> tasks;
        final List<Call> calls=new ArrayList<>();
        int failures,snapshots;
        boolean snapshotFailure;
        Fake(LiveWindowActivity.Task...tasks){this.tasks=Arrays.asList(tasks);}
        @Override public List<LiveWindowActivity.Task> snapshot()throws Exception{
            snapshots++;
            if(snapshotFailure)throw new Exception("snapshot failed");
            return tasks;
        }
        @Override public void apply(List<LiveWindowActivity.Task> selected,boolean active,Set<Object> tokens)throws Exception{
            calls.add(new Call(selected,active,tokens));
            if(failures-->0)throw new Exception("partial transaction");
        }
    }
    private static final class StatefulFake implements LiveWindowActivity.Backend {
        final List<LiveWindowActivity.Task> tasks;
        final List<Call> calls=new ArrayList<>();
        final java.util.Map<Integer,Boolean> states=new java.util.HashMap<>();
        int failuresAfterPartialWrite;
        StatefulFake(List<Window> windows,LiveWindowActivity.Task...tasks){
            this.tasks=Arrays.asList(tasks);
            for(Window window:windows)states.put(window.display,window.active);
        }
        @Override public List<LiveWindowActivity.Task> snapshot(){return tasks;}
        @Override public void apply(List<LiveWindowActivity.Task> selected,boolean active,Set<Object> tokens)throws Exception{
            calls.add(new Call(selected,active,tokens));
            if(failuresAfterPartialWrite>0){
                failuresAfterPartialWrite--;
                LiveWindowActivity.Task partiallyWritten=selected.get(0);
                states.put(partiallyWritten.display,active);
                throw new Exception("partial transaction");
            }
            for(LiveWindowActivity.Task task:selected)states.put(task.display,active);
        }
    }
    private static LiveWindowActivity.Result change(List<? extends LiveWindowActivity.Window> windows,
            int[] displays,boolean active,LiveWindowActivity.Backend backend){
        LiveWindowActivity.Result result=LiveWindowActivity.setActive(windows,displays,active,backend);
        assertNotNull(result.detail);
        return result;
    }

    @Test public void nullDisplayListIsRejectedWithoutReadingTasks(){
        Fake fake=new Fake(task(1,10,0));Window window=new Window(10,0);
        LiveWindowActivity.Result result=change(List.of(window),null,false,fake);
        assertFalse(result.success);assertEquals(0,fake.snapshots);assertTrue(fake.calls.isEmpty());assertTrue(window.active);
    }

    @Test public void emptyDisplayListIsRejectedWithoutReadingTasks(){
        Fake fake=new Fake(task(1,10,0));
        assertFalse(change(List.of(new Window(10,0)),new int[0],false,fake).success);
        assertEquals(0,fake.snapshots);assertTrue(fake.calls.isEmpty());
    }

    @Test public void duplicateDisplayIsRejectedBeforeReadingTasks(){
        Fake fake=new Fake(task(1,10,0));
        assertFalse(change(List.of(new Window(10,0)),new int[]{10,10},false,fake).success);
        assertEquals(0,fake.snapshots);assertTrue(fake.calls.isEmpty());
    }

    @Test public void unknownOrPhysicalDisplayIsRejected(){
        for(int display:new int[]{0,99}){
            Fake fake=new Fake(task(1,10,0));
            assertFalse(change(List.of(new Window(10,0)),new int[]{display},false,fake).success);
            assertEquals(0,fake.snapshots);assertTrue(fake.calls.isEmpty());
        }
    }

    @Test public void pauseFormerPrimaryAllowsFocusedRootsOnBothOwnedDisplays(){
        Window former=new Window(10,0),current=new Window(11,0);
        LiveWindowActivity.Task formerTask=task(1,10,0,true),currentTask=task(2,11,0,true);
        Fake fake=new Fake(formerTask,currentTask);
        LiveWindowActivity.Result result=change(List.of(former,current),new int[]{10},false,fake);
        assertTrue(result.detail,result.success);assertEquals(1,fake.calls.size());Call call=fake.calls.get(0);
        assertFalse(call.active);assertEquals(List.of(formerTask.id),call.ids());
        assertEquals(Collections.singleton(formerTask.token),call.tokens);
        assertEquals(Collections.singleton(formerTask.token),former.tokens);
        assertFalse(former.active);assertTrue(current.active);assertTrue(current.tokens.isEmpty());
    }

    @Test public void resumeFocusedPausedTaskRestoresConfirmedInput(){
        Window window=new Window(10,0,false);LiveWindowActivity.Task focused=task(1,10,0,true);
        Fake fake=new Fake(focused);
        LiveWindowActivity.Result result=change(List.of(window),new int[]{10},true,fake);
        assertTrue(result.detail,result.success);assertEquals(1,fake.calls.size());
        assertTrue(fake.calls.get(0).active);
        assertEquals(Collections.singleton(focused.token),fake.calls.get(0).tokens);
        assertEquals(Collections.singleton(focused.token),window.tokens);assertTrue(window.active);
    }

    @Test public void focusedPauseDoubleFailureRetainsInputProtectionForExplicitResume(){
        Window window=new Window(10,0);LiveWindowActivity.Task focused=task(1,10,0,true);
        Fake fake=new Fake(focused);fake.failures=2;
        LiveWindowActivity.Result result=change(List.of(window),new int[]{10},false,fake);
        assertFalse(result.success);assertEquals(2,fake.calls.size());assertFalse(window.active);
        assertFalse(fake.calls.get(0).active);assertTrue(fake.calls.get(1).active);
        for(Call call:fake.calls)assertEquals(Collections.singleton(focused.token),call.tokens);
        assertEquals(Collections.singleton(focused.token),window.tokens);
        LiveWindowActivity.Result resumed=change(List.of(window),new int[]{10},true,fake);
        assertTrue(resumed.detail,resumed.success);assertEquals(3,fake.calls.size());
        assertTrue(fake.calls.get(2).active);
        assertEquals(Collections.singleton(focused.token),fake.calls.get(2).tokens);assertTrue(window.active);
    }

    @Test public void everySelectedTaskMustMatchItsWindowUser(){
        Window first=new Window(10,0),second=new Window(11,0);
        Fake fake=new Fake(task(1,10,0),task(2,11,10));
        LiveWindowActivity.Result result=change(List.of(first,second),new int[]{10,11},false,fake);
        assertFalse(result.success);assertTrue(fake.calls.isEmpty());assertTrue(first.active);assertTrue(second.active);
    }

    @Test public void everyRequestedDisplayMustHaveCurrentRootTask(){
        Window first=new Window(10,0),second=new Window(11,0);
        Fake fake=new Fake(task(1,10,0));
        LiveWindowActivity.Result result=change(List.of(first,second),new int[]{10,11},false,fake);
        assertFalse(result.success);assertTrue(fake.calls.isEmpty());assertTrue(first.active);assertTrue(second.active);
    }

    @Test public void taskWithoutStableTokenIsRejected(){
        Window window=new Window(10,0);
        Fake fake=new Fake(new LiveWindowActivity.Task(1,10,0,null,false));
        assertFalse(change(List.of(window),new int[]{10},false,fake).success);
        assertTrue(fake.calls.isEmpty());assertTrue(window.active);
    }

    @Test public void pauseUsesOneTransactionForTheWholeDisplayGroup(){
        Window first=new Window(10,0),second=new Window(11,0),untouched=new Window(12,0);
        Object firstInput=new Object(),secondInput=new Object();
        first.tokens.add(firstInput);second.tokens.add(secondInput);
        Fake fake=new Fake(task(1,10,0),task(2,11,0),task(3,10,0),task(4,0,0),task(5,12,0));
        LiveWindowActivity.Result result=change(List.of(first,second,untouched),new int[]{10,11},false,fake);
        assertTrue(result.detail,result.success);assertEquals(1,fake.calls.size());Call call=fake.calls.get(0);
        assertFalse(call.active);assertEquals(Set.of(1,2,3),new LinkedHashSet<>(call.ids()));
        assertEquals(Set.of(firstInput,secondInput),call.tokens);
        assertFalse(first.active);assertFalse(second.active);assertTrue(untouched.active);
    }

    @Test public void mixedCurrentStatesStillChangeAsOneGroup(){
        Window first=new Window(10,0),second=new Window(11,0,false);
        Fake fake=new Fake(task(1,10,0),task(2,11,0));
        assertTrue(change(List.of(first,second),new int[]{10,11},false,fake).success);
        assertEquals(1,fake.calls.size());assertEquals(List.of(1,2),fake.calls.get(0).ids());
        assertFalse(first.active);assertFalse(second.active);
    }

    @Test public void resumeRestoresVisibilityAndConfirmedInputWithoutFocusingTask(){
        Window window=new Window(10,0,false);LiveWindowActivity.Task focused=task(1,10,0,true);
        Object input=focused.token;window.tokens.add(input);Fake fake=new Fake(focused);
        LiveWindowActivity.Result result=change(List.of(window),new int[]{10},true,fake);
        assertTrue(result.detail,result.success);assertTrue(window.active);assertEquals(1,fake.calls.size());
        assertTrue(fake.calls.get(0).active);assertEquals(Collections.singleton(input),fake.calls.get(0).tokens);
    }

    @Test public void repeatedRequestIsIdempotent(){
        Window window=new Window(10,0);Fake fake=new Fake(task(1,10,0));
        assertTrue(change(List.of(window),new int[]{10},false,fake).success);
        LiveWindowActivity.Result repeated=change(List.of(window),new int[]{10},false,fake);
        assertTrue(repeated.success);assertEquals(1,fake.calls.size());assertFalse(window.active);
    }

    @Test public void pauseFailureRestoresVisibleAndFocusableState(){
        Window window=new Window(10,0);window.tokens.add(new Object());
        Fake fake=new Fake(task(1,10,0));fake.failures=1;
        LiveWindowActivity.Result result=change(List.of(window),new int[]{10},false,fake);
        assertFalse(result.success);assertEquals(2,fake.calls.size());
        assertFalse(fake.calls.get(0).active);assertTrue(fake.calls.get(1).active);
        assertTrue(window.active);assertTrue(result.detail.contains("已恢复可见和输入"));
    }

    @Test public void failedRollbackIsReportedAndMarksWindowForRecovery(){
        Window window=new Window(10,0);Fake fake=new Fake(task(1,10,0));fake.failures=2;
        LiveWindowActivity.Result result=change(List.of(window),new int[]{10},false,fake);
        assertFalse(result.success);assertEquals(2,fake.calls.size());assertFalse(window.active);
        assertTrue(result.detail.contains("恢复可见和输入失败"));
    }

    @Test public void explicitResumeAfterPartialPauseAndRollbackFailuresCommitsTransaction(){
        Window first=new Window(10,0),second=new Window(11,0);List<Window> windows=List.of(first,second);
        StatefulFake fake=new StatefulFake(windows,task(1,10,0),task(2,11,0));fake.failuresAfterPartialWrite=2;
        assertFalse(change(windows,new int[]{10,11},false,fake).success);
        assertEquals(2,fake.calls.size());
        boolean cacheMarkedForRecovery=!first.active&&!second.active;
        LiveWindowActivity.Result resumed=change(windows,new int[]{10,11},true,fake);
        assertTrue(resumed.detail,resumed.success);assertEquals(3,fake.calls.size());
        assertTrue(cacheMarkedForRecovery);assertTrue(fake.calls.get(2).active);
        assertTrue(first.active);assertTrue(second.active);
        assertTrue(fake.states.get(10));assertTrue(fake.states.get(11));
    }

    @Test public void resizeAfterPartialPauseAndRollbackFailuresResumesBeforeOperation(){
        Window first=new Window(10,0),second=new Window(11,0);List<Window> windows=List.of(first,second);
        StatefulFake fake=new StatefulFake(windows,task(1,10,0),task(2,11,0));fake.failuresAfterPartialWrite=2;
        assertFalse(change(windows,new int[]{10,11},false,fake).success);
        boolean cacheMarkedForRecovery=!first.active&&!second.active;
        int[] operations={0};boolean[] backendActiveDuringOperation={false};
        LiveWindowActivity.Result resized=LiveWindowActivity.runResumed(windows,new int[]{10,11},()->fake,()->{
            backendActiveDuringOperation[0]=fake.states.get(10)&&fake.states.get(11);operations[0]++;
        });
        assertTrue(resized.detail,resized.success);assertEquals(3,fake.calls.size());
        assertTrue(cacheMarkedForRecovery);assertTrue(backendActiveDuringOperation[0]);assertEquals(1,operations[0]);
        assertArrayEquals(new int[]{10,11},resized.resumedDisplays());
        assertTrue(first.active);assertTrue(second.active);
    }

    @Test public void resumeFailureAlsoAttemptsToLeaveWindowVisible(){
        Window window=new Window(10,0,false);Fake fake=new Fake(task(1,10,0));fake.failures=1;
        LiveWindowActivity.Result result=change(List.of(window),new int[]{10},true,fake);
        assertFalse(result.success);assertEquals(2,fake.calls.size());
        assertTrue(fake.calls.get(0).active);assertTrue(fake.calls.get(1).active);assertTrue(window.active);
    }

    @Test public void snapshotFailureDoesNotChangeWindowState(){
        Window window=new Window(10,0);Fake fake=new Fake(task(1,10,0));fake.snapshotFailure=true;
        LiveWindowActivity.Result result=change(List.of(window),new int[]{10},false,fake);
        assertFalse(result.success);assertTrue(fake.calls.isEmpty());assertTrue(window.active);
        assertTrue(result.detail.contains("snapshot failed"));
    }

    @Test public void activeResizeDoesNotCreateVisibilityBackendOrReportResume(){
        Window window=new Window(10,0);Fake fake=new Fake(task(1,10,0));
        int[] factories={0},operations={0};
        LiveWindowActivity.Result result=LiveWindowActivity.runResumed(List.of(window),new int[]{10},()->{
            factories[0]++;return fake;
        },()->operations[0]++);
        assertTrue(result.detail,result.success);assertEquals(1,operations[0]);assertEquals(0,factories[0]);
        assertEquals(0,fake.snapshots);assertTrue(fake.calls.isEmpty());assertArrayEquals(new int[0],result.resumedDisplays());
    }

    @Test public void pausedGroupIsFullyVisibleAndFocusableBeforeResize(){
        Window first=new Window(10,0,false),active=new Window(11,0),second=new Window(12,0,false);
        Object firstInput=new Object(),secondInput=new Object();first.tokens.add(firstInput);second.tokens.add(secondInput);
        Fake fake=new Fake(task(1,10,0),task(2,11,0),task(3,12,0));int[] operations={0};
        LiveWindowActivity.Result result=LiveWindowActivity.runResumed(List.of(first,active,second),
                new int[]{10,11,12},()->fake,()->{
                    assertTrue(first.active);assertTrue(active.active);assertTrue(second.active);
                    assertEquals(1,fake.calls.size());assertTrue(fake.calls.get(0).active);
                    operations[0]++;
                });
        assertTrue(result.detail,result.success);assertEquals(1,operations[0]);
        assertEquals(Set.of(1,3),new LinkedHashSet<>(fake.calls.get(0).ids()));
        assertEquals(Set.of(firstInput,secondInput),fake.calls.get(0).tokens);
        assertArrayEquals(new int[]{10,12},result.resumedDisplays());
    }

    @Test public void failedResumeAndFailedRollbackBlockResize(){
        Window window=new Window(10,0,false);Fake fake=new Fake(task(1,10,0));fake.failures=2;
        int[] operations={0};
        LiveWindowActivity.Result result=LiveWindowActivity.runResumed(List.of(window),new int[]{10},()->fake,
                ()->operations[0]++);
        assertFalse(result.success);assertEquals(0,operations[0]);assertEquals(2,fake.calls.size());
        assertFalse(window.active);assertArrayEquals(new int[0],result.resumedDisplays());
        assertTrue(result.detail.contains("恢复可见和输入失败"));
    }

    @Test public void resizeFailureRetainsSuccessfulResumeDiagnostic(){
        Window window=new Window(10,0,false);Fake fake=new Fake(task(1,10,0));
        LiveWindowActivity.Result result=LiveWindowActivity.runResumed(List.of(window),new int[]{10},()->fake,()->{
            assertTrue(window.active);throw new Exception("resize failed");
        });
        assertFalse(result.success);assertTrue(result.detail.contains("resize failed"));
        assertArrayEquals(new int[]{10},result.resumedDisplays());assertTrue(window.active);
    }

    @Test public void unavailableVisibilityBackendBlocksResize(){
        Window window=new Window(10,0,false);int[] operations={0};
        LiveWindowActivity.Result result=LiveWindowActivity.runResumed(List.of(window),new int[]{10},()->{
            throw new Exception("backend unavailable");
        },()->operations[0]++);
        assertFalse(result.success);assertEquals(0,operations[0]);
        assertTrue(result.detail.contains("backend unavailable"));assertArrayEquals(new int[0],result.resumedDisplays());
    }

    @Test public void duplicateResizeDisplayIsRejectedBeforeResumeOrResize(){
        Window window=new Window(10,0,false);Fake fake=new Fake(task(1,10,0));int[] operations={0};
        LiveWindowActivity.Result result=LiveWindowActivity.runResumed(List.of(window),new int[]{10,10},()->fake,
                ()->operations[0]++);
        assertFalse(result.success);assertEquals(0,operations[0]);assertEquals(0,fake.snapshots);
        assertTrue(result.detail.contains("重复"));assertArrayEquals(new int[0],result.resumedDisplays());
    }

    @Test public void removedWindowDoesNotRunInputOperation() throws Exception{
        java.util.Map<Integer,Window> windows=new java.util.HashMap<>();Window removed=new Window(10,0);
        windows.put(10,removed);windows.remove(10);int[] injections={0};
        assertFalse(LiveWindowActivity.runInputIfActive(windows,10,()->injections[0]++));
        assertEquals(0,injections[0]);
    }

    @Test public void pausedWindowDoesNotRunInputOperation() throws Exception{
        java.util.Map<Integer,Window> windows=new java.util.HashMap<>();windows.put(10,new Window(10,0,false));
        int[] injections={0};
        assertFalse(LiveWindowActivity.runInputIfActive(windows,10,()->injections[0]++));
        assertEquals(0,injections[0]);
    }

    @Test public void activeWindowRunsInputAfterOneWindowLookup() throws Exception{
        final class CountingMap extends java.util.HashMap<Integer,Window>{
            int reads;
            @Override public Window get(Object key){reads++;return super.get(key);}
            @Override public boolean containsKey(Object key){throw new AssertionError("containsKey/get race");}
        }
        CountingMap windows=new CountingMap();windows.put(10,new Window(10,0));int[] injections={0};
        assertTrue(LiveWindowActivity.runInputIfActive(windows,10,()->injections[0]++));
        assertEquals(1,windows.reads);assertEquals(1,injections[0]);
    }

    @Test public void backgroundRestoreReleasesHiddenTaskWithoutForgettingPausePreference(){
        Window window=new Window(10,0,false);LiveWindowActivity.Task focused=task(1,10,0,true);
        Fake fake=new Fake(focused);
        LiveWindowActivity.Result result=LiveWindowActivity.restoreForBackground(List.of(window),fake);
        assertTrue(result.detail,result.success);assertEquals(1,fake.calls.size());
        assertTrue(fake.calls.get(0).active);
        assertEquals(Collections.singleton(focused.token),fake.calls.get(0).tokens);
        assertFalse("后台解除系统隐藏不能清除侧卡暂停偏好",window.active);
    }

    @Test public void returningFromBackgroundReappliesPausedStateBeforePresentation(){
        Window window=new Window(10,0,false);Fake fake=new Fake(task(1,10,0));
        assertTrue(LiveWindowActivity.restoreForBackground(List.of(window),fake).success);
        LiveWindowActivity.Result result=LiveWindowActivity.reapplyActive(
                List.of(window),new int[]{10},false,fake);
        assertTrue(result.detail,result.success);assertEquals(2,fake.calls.size());
        assertTrue(fake.calls.get(0).active);assertFalse(fake.calls.get(1).active);
        assertFalse(window.active);
    }

    @Test public void emptyBulkResizeKeepsSuccessfulNoOpSemantics(){
        int[] factories={0},operations={0};
        LiveWindowActivity.Result result=LiveWindowActivity.runResumed(Collections.emptyList(),new int[0],()->{
            factories[0]++;return new Fake();
        },()->operations[0]++);
        assertTrue(result.detail,result.success);assertEquals(1,operations[0]);assertEquals(0,factories[0]);
        assertArrayEquals(new int[0],result.resumedDisplays());
    }
}
