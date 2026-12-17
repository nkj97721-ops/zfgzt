package cn.paperfly.workbench;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;

public class LiveKeyCoordinatorTest {
    private static final class FakeBackend implements LiveKeyCoordinator.Backend {
        final List<String> steps = new ArrayList<>();
        boolean canPrepare = true;
        boolean imeVisible;
        boolean occupiedAfterWait = true;
        boolean restored = true;

        @Override public boolean prepare(boolean isBackKey) {
            steps.add("prepare:" + isBackKey);
            return canPrepare;
        }

        @Override public boolean imeWasVisible() {
            steps.add("checkIme:" + imeVisible);
            return imeVisible;
        }

        @Override public void injectKey(boolean waitForFinish) {
            steps.add("inject:wait=" + waitForFinish);
        }

        @Override public void waitForRootExit() {
            steps.add("wait");
        }

        @Override public boolean isDisplayOccupied() {
            steps.add("occupied:" + occupiedAfterWait);
            return occupiedAfterWait;
        }

        @Override public boolean restoreRootIfStillEmpty() {
            steps.add("restore:" + restored);
            return restored;
        }
    }

    @Test public void backWhileImeVisibleUsesFastInjectionAndSkipsSettleWait() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.imeVisible = true;
        assertTrue(LiveKeyCoordinator.run(true, backend));
        assertEquals(List.of("prepare:true", "checkIme:true", "inject:wait=false"), backend.steps);
    }

    @Test public void nonBackKeyUsesFastInjectionAndSkipsImeAndRootChecks() throws Exception {
        FakeBackend backend = new FakeBackend();
        assertTrue(LiveKeyCoordinator.run(false, backend));
        assertEquals(List.of("prepare:false", "inject:wait=false"), backend.steps);
    }

    @Test public void backInsideAppWaitsOutsideLockAndSkipsRestoreWhenStillOccupied() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.imeVisible = false;
        backend.occupiedAfterWait = true;
        assertTrue(LiveKeyCoordinator.run(true, backend));
        assertEquals(List.of("prepare:true", "checkIme:false", "inject:wait=true", "wait", "occupied:true"),
                backend.steps);
    }

    @Test public void backAtRootRestoresApplicationWhenDisplayBecomesEmpty() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.imeVisible = false;
        backend.occupiedAfterWait = false;
        assertTrue(LiveKeyCoordinator.run(true, backend));
        assertEquals(List.of("prepare:true", "checkIme:false", "inject:wait=true", "wait", "occupied:false",
                "restore:true"), backend.steps);
    }

    @Test public void rejectedPrepareSkipsAllFollowUpSteps() throws Exception {
        FakeBackend backend = new FakeBackend();
        backend.canPrepare = false;
        assertFalse(LiveKeyCoordinator.run(true, backend));
        assertEquals(List.of("prepare:true"), backend.steps);
    }
}
