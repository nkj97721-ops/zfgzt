package cn.paperfly.workbench;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class TaskHandoffTest {
    private static TaskHandoff.Task task(int id,int display,int user){return new TaskHandoff.Task(id,display,user,new Object());}
    private static final class Fake implements TaskHandoff.Backend {
        final List<TaskHandoff.Task> tasks;final Set<Integer> hidden=new HashSet<>(),background=new HashSet<>();
        final List<Integer> moved=new ArrayList<>();int failMove=-1;boolean failHide,failRestore;
        Fake(TaskHandoff.Task...tasks){this.tasks=Arrays.asList(tasks);}
        public List<TaskHandoff.Task> snapshot(){return tasks;}
        public void hide(List<TaskHandoff.Task> selected)throws Exception{
            for(TaskHandoff.Task task:selected)hidden.add(task.id);
            if(failHide)throw new Exception("partial hide");
        }
        public void moveToMain(TaskHandoff.Task task)throws Exception{
            assertTrue("A transferring app must not appear over Home",hidden.contains(task.id));
            if(task.id==failMove)throw new Exception("move failed");moved.add(task.id);
        }
        public void restoreBehind(List<TaskHandoff.Task> selected)throws Exception{
            for(TaskHandoff.Task task:selected){background.add(task.id);hidden.remove(task.id);}
            if(failRestore)throw new Exception("restore failed");
        }
    }
    @Test public void returnsOnlyOwnedDisplayAndUserWithoutTouchingHome()throws Exception{
        Fake f=new Fake(task(1,10,0),task(2,11,0),task(3,0,0),task(4,12,0),task(5,10,10),task(6,-1,0));
        TaskHandoff.returnBehind(Map.of(10,0,11,0,0,0,-1,0),f);
        assertEquals(Arrays.asList(1,2),f.moved);assertEquals(Set.of(1,2),f.background);assertTrue(f.hidden.isEmpty());
    }
    @Test public void singleRemovalDoesNotTouchRemainingStageDisplays()throws Exception{
        Fake f=new Fake(task(1,10,0),task(2,11,0),task(3,12,0),task(4,0,0));
        TaskHandoff.returnBehind(Collections.singletonMap(11,0),f);
        assertEquals(Collections.singletonList(2),f.moved);assertEquals(Set.of(2),f.background);assertTrue(f.hidden.isEmpty());
    }
    @Test public void partialTransferStillRestoresEverySelectedTask(){
        Fake f=new Fake(task(1,10,0),task(2,11,0));f.failMove=2;
        Exception e=assertThrows(Exception.class,()->TaskHandoff.returnBehind(Map.of(10,0,11,0),f));
        assertEquals("move failed",e.getMessage());assertEquals(Collections.singletonList(1),f.moved);
        assertEquals(Set.of(1,2),f.background);assertTrue(f.hidden.isEmpty());
    }
    @Test public void partialHideFailureIsUndoneBeforeCallerReleasesDisplays(){
        Fake f=new Fake(task(1,10,0),task(2,11,0));f.failHide=true;
        assertThrows(Exception.class,()->TaskHandoff.returnBehind(Map.of(10,0,11,0),f));
        assertTrue(f.moved.isEmpty());assertTrue(f.hidden.isEmpty());assertEquals(Set.of(1,2),f.background);
    }
    @Test public void missingTokensAndEndedSessionsDoNotMutateTasks()throws Exception{
        Fake f=new Fake(new TaskHandoff.Task(1,10,0,null),task(2,11,0));
        TaskHandoff.returnBehind(Map.of(10,0),f);TaskHandoff.returnBehind(Collections.emptyMap(),f);
        assertTrue(f.moved.isEmpty());assertTrue(f.background.isEmpty());
    }
    @Test public void reportsCleanupFailureWithoutLosingTransferFailure(){
        Fake f=new Fake(task(1,10,0));f.failMove=1;f.failRestore=true;
        Exception e=assertThrows(Exception.class,()->TaskHandoff.returnBehind(Map.of(10,0),f));
        assertEquals("move failed",e.getMessage());assertEquals("restore failed",e.getSuppressed()[0].getMessage());
    }
    @Test public void cleanupFailureIsNotReportedAsSuccessfulReturn(){
        Fake f=new Fake(task(1,10,0));f.failRestore=true;
        assertEquals("restore failed",assertThrows(Exception.class,()->TaskHandoff.returnBehind(Map.of(10,0),f)).getMessage());
    }
    @Test public void verifiedTaskHandoffMovesOnlyMatchingTaskAndTokenWithoutSweepingPeersOnDisplay()throws Exception{
        Object expectedToken=new Object();
        TaskHandoff.Task spawned=new TaskHandoff.Task(101,15,0,expectedToken);
        TaskHandoff.Task foreignPeerOnSameDisplay=new TaskHandoff.Task(102,15,0,new Object());
        TaskHandoff.Task mismatchedTokenSameId=new TaskHandoff.Task(103,15,0,new Object());
        TaskHandoff.Task alreadyOnMainDisplay=new TaskHandoff.Task(104,0,0,new Object());
        Fake f=new Fake(spawned,foreignPeerOnSameDisplay,mismatchedTokenSameId,alreadyOnMainDisplay);

        TaskHandoff.returnVerifiedTasksBehind(Arrays.asList(
                new TaskHandoff.Task(101,15,0,expectedToken),
                new TaskHandoff.Task(103,15,0,new Object()),
                new TaskHandoff.Task(104,0,0,alreadyOnMainDisplay.token)),f);

        assertEquals(Collections.singletonList(101),f.moved);
        assertEquals(Set.of(101),f.background);
        assertTrue(f.hidden.isEmpty());
    }

    private static final class FakeForeground implements TaskHandoff.ForegroundBackend {
        final List<TaskHandoff.Task> tasks;
        final List<String> events=new ArrayList<>();
        boolean failPrepare;
        boolean failMove;
        boolean failBringToFront;
        FakeForeground(TaskHandoff.Task...tasks){this.tasks=Arrays.asList(tasks);}
        @Override public List<TaskHandoff.Task> snapshot(){return tasks;}
        @Override public void prepareForForeground(TaskHandoff.Task task)throws Exception{
            events.add("prepare:"+task.id);
            if(failPrepare)throw new IllegalStateException("prepare failed");
        }
        @Override public void moveToMain(TaskHandoff.Task task)throws Exception{
            events.add("move:"+task.id);
            if(failMove)throw new IllegalStateException("move failed");
        }
        @Override public void bringToFront(TaskHandoff.Task task)throws Exception{
            events.add("front:"+task.id);
            if(failBringToFront)throw new IllegalStateException("bring to front failed");
        }
    }

    @Test public void foregroundHandoffMatchesExactTaskAndRunsStepsInOrder()throws Exception{
        Object expectedToken=new Object();
        TaskHandoff.Task target=new TaskHandoff.Task(201,18,0,expectedToken);
        TaskHandoff.Task peer=new TaskHandoff.Task(202,18,0,new Object());
        TaskHandoff.Task otherDisplay=new TaskHandoff.Task(203,19,0,new Object());
        FakeForeground f=new FakeForeground(peer,target,otherDisplay);

        TaskHandoff.ForegroundResult result=TaskHandoff.handoffToMainForeground(18,0,201,expectedToken,f);

        assertSame(target,result.task);
        assertTrue(result.movedToMain);
        assertTrue(result.broughtToFront);
        assertNull(result.failure);
        assertEquals(Arrays.asList("prepare:201","move:201","front:201"),f.events);
    }

    @Test public void foregroundHandoffFallsBackToSingleOwnedTaskForCloneUser()throws Exception{
        TaskHandoff.Task cloneTask=new TaskHandoff.Task(305,22,999,new Object());
        TaskHandoff.Task mainUserTask=new TaskHandoff.Task(306,22,0,new Object());
        FakeForeground f=new FakeForeground(mainUserTask,cloneTask);

        TaskHandoff.ForegroundResult result=TaskHandoff.handoffToMainForeground(22,999,-1,null,f);

        assertSame(cloneTask,result.task);
        assertTrue(result.movedToMain);
        assertTrue(result.broughtToFront);
        assertNull(result.failure);
        assertEquals(Arrays.asList("prepare:305","move:305","front:305"),f.events);
    }

    @Test public void foregroundHandoffRefusesAmbiguousOrInvalidTargetsWithoutMutating()throws Exception{
        FakeForeground ambiguous=new FakeForeground(task(1,10,0),task(2,10,0));
        TaskHandoff.ForegroundResult ambiguousResult=TaskHandoff.handoffToMainForeground(10,0,999,new Object(),ambiguous);
        assertNull(ambiguousResult.task);
        assertFalse(ambiguousResult.movedToMain);
        assertFalse(ambiguousResult.broughtToFront);
        assertTrue(ambiguous.events.isEmpty());

        FakeForeground mainDisplay=new FakeForeground(task(3,0,0),new TaskHandoff.Task(4,10,0,null));
        TaskHandoff.ForegroundResult mainResult=TaskHandoff.handoffToMainForeground(0,0,3,mainDisplay.tasks.get(0).token,mainDisplay);
        TaskHandoff.ForegroundResult nullTokenResult=TaskHandoff.handoffToMainForeground(10,0,4,null,mainDisplay);
        assertNull(mainResult.task);
        assertFalse(mainResult.movedToMain);
        assertNull(nullTokenResult.task);
        assertFalse(nullTokenResult.movedToMain);
        assertTrue(mainDisplay.events.isEmpty());
    }

    @Test public void foregroundHandoffRefusesSingleReplacementWhenExpectedIdentityMismatches()throws Exception{
        Object expectedToken=new Object();
        TaskHandoff.Task sameIdNewToken=new TaskHandoff.Task(201,18,0,new Object());
        FakeForeground sameIdFake=new FakeForeground(sameIdNewToken);
        TaskHandoff.ForegroundResult sameIdResult=
                TaskHandoff.handoffToMainForeground(18,0,201,expectedToken,sameIdFake);
        assertNull(sameIdResult.task);
        assertFalse(sameIdResult.movedToMain);
        assertFalse(sameIdResult.broughtToFront);
        assertNull(sameIdResult.failure);
        assertTrue(sameIdFake.events.isEmpty());

        TaskHandoff.Task differentId=new TaskHandoff.Task(202,18,0,new Object());
        FakeForeground differentIdFake=new FakeForeground(differentId);
        TaskHandoff.ForegroundResult differentIdResult=
                TaskHandoff.handoffToMainForeground(18,0,201,expectedToken,differentIdFake);
        assertNull(differentIdResult.task);
        assertFalse(differentIdResult.movedToMain);
        assertFalse(differentIdResult.broughtToFront);
        assertNull(differentIdResult.failure);
        assertTrue(differentIdFake.events.isEmpty());

        // Partial expected identity must also fail closed rather than falling back to an arbitrary task.
        FakeForeground partialFake=new FakeForeground(differentId);
        assertFalse(TaskHandoff.handoffToMainForeground(18,0,202,null,partialFake).movedToMain);
        assertFalse(TaskHandoff.handoffToMainForeground(18,0,-1,differentId.token,partialFake).movedToMain);
        assertTrue(partialFake.events.isEmpty());
    }

    @Test public void foregroundHandoffAbortsBeforeMoveWhenPrepareFails(){
        TaskHandoff.Task target=task(401,25,0);
        FakeForeground f=new FakeForeground(target);
        f.failPrepare=true;

        IllegalStateException err=assertThrows(IllegalStateException.class,
                ()->TaskHandoff.handoffToMainForeground(25,0,401,target.token,f));
        assertEquals("prepare failed",err.getMessage());
        assertEquals(Collections.singletonList("prepare:401"),f.events);
    }

    @Test public void foregroundHandoffAbortsWhenMoveToMainFails(){
        TaskHandoff.Task target=task(402,26,0);
        FakeForeground f=new FakeForeground(target);
        f.failMove=true;

        IllegalStateException err=assertThrows(IllegalStateException.class,
                ()->TaskHandoff.handoffToMainForeground(26,0,402,target.token,f));
        assertEquals("move failed",err.getMessage());
        assertEquals(Arrays.asList("prepare:402","move:402"),f.events);
    }

    @Test public void foregroundHandoffPreservesMovedTaskIdentityWhenBringToFrontFails()throws Exception{
        TaskHandoff.Task target=task(403,27,0);
        FakeForeground f=new FakeForeground(target);
        f.failBringToFront=true;

        TaskHandoff.ForegroundResult result=TaskHandoff.handoffToMainForeground(27,0,-1,null,f);

        assertSame(target,result.task);
        assertEquals(403,result.task.id);
        assertSame(target.token,result.task.token);
        assertTrue(result.movedToMain);
        assertFalse(result.broughtToFront);
        assertNotNull(result.failure);
        assertEquals("bring to front failed",result.failure.getMessage());
        assertEquals(Arrays.asList("prepare:403","move:403","front:403"),f.events);
    }
}
