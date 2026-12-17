package cn.paperfly.workbench;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.*;

public class LiveStageCleanupTest {
    private static final class FakeEngine implements LiveStageCleanup.CloseBackend {
        final LinkedHashSet<Integer> windows = new LinkedHashSet<>();
        final Map<Integer, String> windowIdsByDisplay = new LinkedHashMap<>();
        final Set<Integer> insetFails = new HashSet<>();
        final Map<Integer, RuntimeException> removeThrowsAfterDrop = new HashMap<>();
        final Map<Integer, Throwable> removeThrowsBeforeDrop = new HashMap<>();
        final List<Integer> releasedDisplays = new ArrayList<>();
        final List<Integer> forceRemovedDisplays = new ArrayList<>();
        final List<Boolean> prepareHandoffForces = new ArrayList<>();
        final List<Boolean> removeForces = new ArrayList<>();
        final List<String> openedWindowIds = new ArrayList<>();
        final List<String> reboundWindowIds = new ArrayList<>();
        final List<Integer> focusedDisplays = new ArrayList<>();
        final List<Integer> touchedDisplays = new ArrayList<>();
        int nextDisplayId = 30;
        boolean throwOnPrepareHandoff;
        boolean throwLinkageOnPrepareHandoff;
        boolean leaveWindowDespiteOkMessage;
        int host = 42;
        int focusedDisplay = 10;
        boolean resetAllCalled;
        boolean clearAllCalled;
        int partialCloseCalls;
        Boolean partialCloseHadRemaining;
        int releaseFailureLogs;
        int unexpectedForceLogs;

        FakeEngine(Integer... displayIds) {
            for (Integer id : displayIds) {
                windows.add(id);
                windowIdsByDisplay.put(id, "win-" + id);
            }
        }

        void registerWindow(int displayId, String windowId) {
            windows.add(displayId);
            windowIdsByDisplay.put(displayId, windowId);
        }

        int openWindow(String windowId) {
            if (windowIdsByDisplay.containsValue(windowId)) {
                throw new IllegalArgumentException("窗口已在工作台中");
            }
            int displayId = nextDisplayId++;
            windows.add(displayId);
            windowIdsByDisplay.put(displayId, windowId);
            openedWindowIds.add(windowId);
            return displayId;
        }

        int rebindWindow(String windowId) {
            for (Map.Entry<Integer, String> entry : windowIdsByDisplay.entrySet()) {
                if (windowId.equals(entry.getValue()) && windows.contains(entry.getKey())) {
                    reboundWindowIds.add(windowId);
                    return entry.getKey();
                }
            }
            throw new IllegalStateException("应用窗口已移出");
        }

        String closeSingleWindow(int displayId) {
            if (!windows.contains(displayId)) return LiveStageCleanup.WINDOW_REMOVED;
            if (insetFails.contains(displayId)) return LiveStageCleanup.INSET_CLEAR_FAILED;
            windows.remove(displayId);
            windowIdsByDisplay.remove(displayId);
            releasedDisplays.add(displayId);
            return LiveStageCleanup.WINDOW_CLOSED;
        }

        Map<String, Integer> liveWindowsSnapshot() {
            Map<String, Integer> snapshot = new LinkedHashMap<>();
            for (int id : windows) {
                String windowId = windowIdsByDisplay.get(id);
                if (windowId != null) snapshot.put(windowId, id);
            }
            return snapshot;
        }

        @Override public void cancelAppLockWatch() {}
        @Override public void restorePausedBeforeHandoff() {}
        @Override public void prepareHandoff(boolean force) {
            prepareHandoffForces.add(force);
            if (throwLinkageOnPrepareHandoff) throw new NoSuchMethodError("legacy api missing");
            if (throwOnPrepareHandoff && !force) throw new IllegalStateException("无法安全交还应用任务，请重试");
        }
        @Override public List<Integer> snapshotDisplayIds() { return new ArrayList<>(windows); }
        @Override public String removeDisplay(int displayId, boolean force) {
            removeForces.add(force);
            if (force) {
                forceRemoveDisplay(displayId);
                return LiveStageCleanup.WINDOW_RETURNED;
            }
            Throwable beforeError = removeThrowsBeforeDrop.get(displayId);
            if (beforeError instanceof RuntimeException) throw (RuntimeException) beforeError;
            if (beforeError instanceof LinkageError) throw (LinkageError) beforeError;
            boolean insetCleared = !insetFails.contains(displayId);
            if (LiveCanvasPolicy.shouldAbortDisplayReleaseOnInsetFailure(insetCleared, true)) {
                return LiveStageCleanup.INSET_CLEAR_FAILED;
            }
            if (!leaveWindowDespiteOkMessage) {
                windows.remove(displayId);
                windowIdsByDisplay.remove(displayId);
            }
            RuntimeException afterError = removeThrowsAfterDrop.get(displayId);
            if (afterError != null) throw afterError;
            releasedDisplays.add(displayId);
            return LiveStageCleanup.WINDOW_RETURNED;
        }
        @Override public void forceRemoveDisplay(int displayId) {
            forceRemovedDisplays.add(displayId);
            windows.remove(displayId);
            windowIdsByDisplay.remove(displayId);
            releasedDisplays.add(displayId);
        }
        @Override public boolean containsDisplay(int displayId) { return windows.contains(displayId); }
        @Override public boolean hasWindows() { return !windows.isEmpty(); }
        @Override public void finishHandoff() {}
        @Override public void resetPartialClose(boolean hasRemainingWindows) {
            partialCloseCalls++;
            partialCloseHadRemaining = hasRemainingWindows;
            focusedDisplay = -1;
            if (!hasRemainingWindows) host = -1;
        }
        @Override public void resetAllState() {
            resetAllCalled = true;
            host = -1;
            focusedDisplay = -1;
        }
        @Override public void clearAllWindowsAndResetState() {
            clearAllCalled = true;
            windows.clear();
            windowIdsByDisplay.clear();
            resetAllState();
        }
        @Override public void logReleaseFailure(int displayId, Throwable error) { releaseFailureLogs++; }
        @Override public void logUnexpectedForceFailure(Throwable error) { unexpectedForceLogs++; }
        @Override public void logFinalCleanupFailure(int displayId, Throwable error) {}
    }

    private static final class FakeServiceSession implements LiveStageCleanup.SessionBackend {
        final int sdkInt;
        final FakeEngine engine;
        Object activeSession;
        final List<Boolean> closeForces = new ArrayList<>();
        int stageEngineCleanups;
        int detachCalls;
        int warningLogs;
        boolean ownershipQueryUnavailable;

        FakeServiceSession(int sdkInt, FakeEngine engine, Object activeSession) {
            this.sdkInt = sdkInt;
            this.engine = engine;
            this.activeSession = activeSession;
        }

        @Override public boolean hasActiveSession() { return activeSession != null; }
        @Override public boolean hasWindows() { return engine.hasWindows(); }
        @Override public String closeLiveEngine(boolean force) {
            closeForces.add(force);
            return LiveStageCleanup.closeStage(sdkInt, force, engine);
        }
        @Override public void cleanupStageEngine() { stageEngineCleanups++; }
        @Override public void detachSession() {
            detachCalls++;
            activeSession = null;
        }
        @Override public void logCleanupWarning(String detail, Throwable error) { warningLogs++; }

        void simulateAttachSession(Object newToken) {
            if (newToken.equals(activeSession)) return;
            LiveStageCleanup.prepareSessionSwitch(this);
            activeSession = newToken;
        }

        LiveStageCleanup.SessionOwnership queryOwnership(Object token) {
            if (ownershipQueryUnavailable) return LiveStageCleanup.SessionOwnership.unverified();
            if (token == null || !token.equals(activeSession)) {
                return LiveStageCleanup.SessionOwnership.sessionEnded();
            }
            return LiveStageCleanup.SessionOwnership.verifiedActive(engine.liveWindowsSnapshot());
        }
    }

    private static final class FakeClientWindow {
        final String windowId;
        int displayId;
        int pendingCloseDisplayId = -1;
        boolean primary;
        boolean ready;
        boolean requested;
        boolean failed;
        boolean hasPendingLoad;
        boolean hasSurface = true;
        boolean available = true;
        boolean budgetReserved;
        boolean enqueuedAutoLoad;
        boolean enqueuedRebind;

        FakeClientWindow(String windowId, int displayId, boolean primary, boolean ready) {
            this.windowId = windowId;
            this.displayId = displayId;
            this.primary = primary;
            this.ready = ready;
            this.requested = displayId >= 0;
            this.budgetReserved = displayId >= 0;
        }

        LiveStageCleanup.ClientWindowState snapshot() {
            return new LiveStageCleanup.ClientWindowState(
                    windowId, displayId, pendingCloseDisplayId, ready, requested, failed,
                    hasPendingLoad, hasSurface, available, false);
        }
    }

    private static final class FakeStageClient {
        final FakeServiceSession service;
        final Object sessionToken;
        final List<FakeClientWindow> windows = new ArrayList<>();
        List<String> currentDraft;
        final Map<String, List<String>> savedSets = new LinkedHashMap<>();
        boolean railKeepActive;

        FakeStageClient(FakeServiceSession service, Object sessionToken, List<String> draftIds) {
            this.service = service;
            this.sessionToken = sessionToken;
            this.currentDraft = new ArrayList<>(draftIds);
        }

        boolean shouldAutoLoad(FakeClientWindow w) {
            return RailLazyLoadPolicy.shouldAutoLoad(
                    w.primary, w.requested || w.displayId >= 0, false, false, false, false, railKeepActive);
        }

        boolean attemptCloseAndRecover(List<String> nextDefinition) {
            String closeResult = null;
            try {
                closeResult = LiveStageCleanup.closeSession(service);
            } catch (RuntimeException ignored) {
                closeResult = null;
            }
            boolean completed = PlatformCapabilities.isLegacyCloseComplete(closeResult, false);
            if (completed) {
                if (nextDefinition != null) currentDraft = new ArrayList<>(nextDefinition);
                windows.clear();
                return true;
            }
            LiveStageCleanup.SessionOwnership ownership = service.queryOwnership(sessionToken);
            recover(ownership);
            resumeFocusAndInput();
            return false;
        }

        void recover(LiveStageCleanup.SessionOwnership ownership) {
            for (FakeClientWindow w : windows) {
                LiveStageCleanup.WindowRecovery recovery = LiveStageCleanup.planWindowRecovery(w.snapshot(), ownership);
                switch (recovery.action) {
                    case IGNORE:
                        break;
                    case KEEP_READY:
                        w.hasPendingLoad = false;
                        w.pendingCloseDisplayId = -1;
                        break;
                    case KEEP_EXISTING_UNREADY:
                        w.displayId = recovery.serverDisplayId;
                        w.pendingCloseDisplayId = -1;
                        w.requested = true;
                        w.ready = false;
                        w.hasPendingLoad = false;
                        if (!w.failed && shouldAutoLoad(w)) {
                            w.enqueuedRebind = true;
                            w.hasPendingLoad = true;
                        }
                        break;
                    case RESET_RELEASED:
                        resetClientWindow(w, -1, false);
                        if (w.available && shouldAutoLoad(w)) {
                            w.enqueuedAutoLoad = true;
                            w.hasPendingLoad = true;
                        }
                        break;
                    case RESET_SESSION_ENDED:
                        resetClientWindow(w, -1, true);
                        break;
                    case MARK_UNVERIFIED_RETRY:
                        resetClientWindow(w, recovery.pendingCloseDisplayId, true);
                        break;
                    case KEEP_UNOPENED:
                        w.hasPendingLoad = false;
                        if (!w.failed && LiveStageCleanup.shouldAutoLoadUnopened(ownership) && shouldAutoLoad(w)) {
                            w.enqueuedAutoLoad = true;
                            w.hasPendingLoad = true;
                        }
                        break;
                }
            }
        }

        private void resetClientWindow(FakeClientWindow w, int pendingCloseDisplayId, boolean failed) {
            w.displayId = -1;
            w.pendingCloseDisplayId = pendingCloseDisplayId;
            w.ready = false;
            w.requested = false;
            w.failed = failed;
            w.hasPendingLoad = false;
            w.budgetReserved = false;
            w.enqueuedAutoLoad = false;
            w.enqueuedRebind = false;
        }

        void resumeFocusAndInput() {
            FakeClientWindow primary = null;
            for (FakeClientWindow w : windows) {
                if (w.primary) {
                    primary = w;
                    break;
                }
            }
            if (primary != null && primary.ready && primary.displayId > 0) {
                service.engine.focusedDisplays.add(primary.displayId);
            } else {
                service.engine.focusedDisplays.add(0);
            }
        }

        boolean forwardTouch(FakeClientWindow w) {
            if (!w.ready || w.displayId < 0) return false;
            service.engine.touchedDisplays.add(w.displayId);
            return true;
        }

        void runPendingLoads() {
            for (FakeClientWindow w : windows) {
                if (!w.hasPendingLoad) continue;
                w.hasPendingLoad = false;
                if (w.requested) {
                    int displayId = service.engine.rebindWindow(w.windowId);
                    w.displayId = displayId;
                    w.ready = true;
                    w.failed = false;
                    w.pendingCloseDisplayId = -1;
                } else {
                    service.simulateAttachSession(sessionToken);
                    int displayId = service.engine.openWindow(w.windowId);
                    w.displayId = displayId;
                    w.requested = true;
                    w.ready = true;
                    w.failed = false;
                    w.budgetReserved = true;
                    w.pendingCloseDisplayId = -1;
                }
            }
        }

        boolean tapToRetry(FakeClientWindow w) {
            int displayToClose = w.displayId >= 0 ? w.displayId : w.pendingCloseDisplayId;
            if (w.failed && displayToClose >= 0) {
                String result = service.engine.closeSingleWindow(displayToClose);
                if (!LiveStageCleanup.isSingleWindowClosedForRetry(result)) {
                    return false;
                }
                if (w.displayId == displayToClose) w.displayId = -1;
                if (w.pendingCloseDisplayId == displayToClose) w.pendingCloseDisplayId = -1;
                w.requested = false;
                w.budgetReserved = false;
            }
            w.failed = false;
            w.hasPendingLoad = true;
            runPendingLoads();
            return w.ready;
        }
    }

    @Test public void android14TerminalCleanupNeverForceReleasesDisplayWhenInsetRemovalFails() {
        FakeEngine engine = new FakeEngine(10, 20);
        engine.insetFails.add(20);
        FakeServiceSession service = new FakeServiceSession(34, engine, "session-1");

        LiveStageCleanup.cleanupTerminal(34, service);

        assertEquals(List.of(false), service.closeForces);
        assertEquals(List.of(10), engine.releasedDisplays);
        assertTrue("WeChat display with uncleared inset must not be force-removed", engine.forceRemovedDisplays.isEmpty());
        assertFalse("Android 14+ must never blindly clear windows map", engine.clearAllCalled);
        assertTrue("Residual inset-protected display must stay tracked", engine.windows.contains(20));
        assertEquals(42, engine.host);
        assertEquals(1, service.warningLogs);
        assertEquals(1, service.stageEngineCleanups);
        assertNull("Dead session token is detached on terminal cleanup", service.activeSession);
    }

    @Test public void android14PlusRejectsForceCloseEvenIfRequestedDirectly() {
        for (int sdk : new int[]{30, 34, 36, 37}) {
            FakeEngine engine = new FakeEngine(20);
            engine.insetFails.add(20);

            String result = LiveStageCleanup.closeStage(sdk, true, engine);

            assertEquals("sdk=" + sdk, LiveStageCleanup.INSET_CLEAR_FAILED, result);
            assertTrue("sdk=" + sdk, engine.releasedDisplays.isEmpty());
            assertTrue("sdk=" + sdk, engine.forceRemovedDisplays.isEmpty());
            assertFalse("sdk=" + sdk, engine.clearAllCalled);
            assertTrue("sdk=" + sdk, engine.windows.contains(20));
            assertEquals("sdk=" + sdk, 42, engine.host);
        }
    }

    @Test public void sessionSwitchNeverForcesAndBlocksHandingResidualWindowsToNewSession() {
        FakeEngine engine = new FakeEngine(10, 20);
        engine.insetFails.add(20);
        FakeServiceSession service = new FakeServiceSession(36, engine, "session-1");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.simulateAttachSession("session-2"));

        assertEquals(LiveStageCleanup.INSET_CLEAR_FAILED, failure.getMessage());
        assertEquals(List.of(false), service.closeForces);
        assertTrue("Display 20 must remain unreleased", !engine.releasedDisplays.contains(20));
        assertTrue("Residual window must remain tracked", engine.windows.contains(20));
        assertEquals("Old session must stay intact on failed switch", "session-1", service.activeSession);
        assertEquals(0, service.detachCalls);
    }

    @Test public void newSessionAfterFailedTerminalCleanupCannotInheritResidualWindowsUntilCleared() {
        FakeEngine engine = new FakeEngine(20);
        engine.insetFails.add(20);
        FakeServiceSession service = new FakeServiceSession(35, engine, "dead-session");

        // App process dies -> terminal cleanup detaches dead session but keeps protected display 20.
        LiveStageCleanup.cleanupTerminal(35, service);
        assertNull(service.activeSession);
        assertTrue(engine.windows.contains(20));
        assertTrue(engine.releasedDisplays.isEmpty());

        // New session attempts to attach while inset clear still fails -> rejected, no inheritance.
        IllegalStateException rejected = assertThrows(IllegalStateException.class,
                () -> service.simulateAttachSession("new-session"));
        assertEquals(LiveStageCleanup.INSET_CLEAR_FAILED, rejected.getMessage());
        assertNull("New session must not attach while residual windows exist", service.activeSession);
        assertTrue(engine.windows.contains(20));
        assertTrue(engine.releasedDisplays.isEmpty());

        // Later retry succeeds in clearing inset -> display releases cleanly and new session attaches.
        engine.insetFails.clear();
        service.simulateAttachSession("new-session");
        assertEquals("new-session", service.activeSession);
        assertTrue(engine.windows.isEmpty());
        assertEquals(List.of(20), engine.releasedDisplays);
        assertEquals(-1, engine.host);
    }

    @Test public void ordinaryCloseDoesNotReportSuccessWhenInsetOrRemoveFails() {
        // Case 1: inset removal aborts display release.
        FakeEngine insetEngine = new FakeEngine(10, 20);
        insetEngine.insetFails.add(20);
        FakeServiceSession insetService = new FakeServiceSession(34, insetEngine, "session-1");
        String insetResult = LiveStageCleanup.closeSession(insetService);
        assertEquals(LiveStageCleanup.INSET_CLEAR_FAILED, insetResult);
        assertFalse(PlatformCapabilities.isLegacyCloseComplete(insetResult, false));
        assertEquals("session-1", insetService.activeSession);
        assertTrue(insetEngine.windows.contains(20));
        assertEquals(42, insetEngine.host);
        assertEquals(Boolean.TRUE, insetEngine.partialCloseHadRemaining);

        // Case 2: remove throws RuntimeException after dropping window from map.
        FakeEngine afterDropEngine = new FakeEngine(10);
        afterDropEngine.removeThrowsAfterDrop.put(10, new IllegalStateException("display release failed"));
        FakeServiceSession afterDropService = new FakeServiceSession(34, afterDropEngine, "session-1");
        String afterDropResult = LiveStageCleanup.closeSession(afterDropService);
        assertEquals(LiveStageCleanup.RELEASE_FAILED, afterDropResult);
        assertFalse(PlatformCapabilities.isLegacyCloseComplete(afterDropResult, false));
        assertEquals("session-1", afterDropService.activeSession);
        assertEquals(1, afterDropEngine.releaseFailureLogs);
        assertEquals(Boolean.FALSE, afterDropEngine.partialCloseHadRemaining);
        assertEquals(-1, afterDropEngine.host);

        // Case 3: remove throws LinkageError before dropping window from map.
        FakeEngine linkageEngine = new FakeEngine(10);
        linkageEngine.removeThrowsBeforeDrop.put(10, new NoSuchMethodError("missing method"));
        FakeServiceSession linkageService = new FakeServiceSession(34, linkageEngine, "session-1");
        String linkageResult = LiveStageCleanup.closeSession(linkageService);
        assertEquals(LiveStageCleanup.RELEASE_FAILED, linkageResult);
        assertEquals("session-1", linkageService.activeSession);
        assertTrue(linkageEngine.windows.contains(10));
        assertEquals(42, linkageEngine.host);

        // Case 4: remove returned OK string but failed to remove window from map.
        FakeEngine stuckEngine = new FakeEngine(10);
        stuckEngine.leaveWindowDespiteOkMessage = true;
        FakeServiceSession stuckService = new FakeServiceSession(34, stuckEngine, "session-1");
        String stuckResult = LiveStageCleanup.closeSession(stuckService);
        assertEquals(LiveStageCleanup.RELEASE_FAILED, stuckResult);
        assertEquals("session-1", stuckService.activeSession);
        assertTrue(stuckEngine.windows.contains(10));
    }

    @Test public void android10TerminalCleanupPreservesForcedReleaseAndFinalCleanup() {
        FakeEngine engine = new FakeEngine(10, 20);
        engine.throwLinkageOnPrepareHandoff = true;
        FakeServiceSession service = new FakeServiceSession(29, engine, "api29-session");

        LiveStageCleanup.cleanupTerminal(29, service);

        assertEquals(List.of(true), service.closeForces);
        assertEquals(List.of(true), engine.prepareHandoffForces);
        assertEquals(List.of(10, 20), engine.forceRemovedDisplays);
        assertEquals(List.of(10, 20), engine.releasedDisplays);
        assertTrue(engine.clearAllCalled);
        assertTrue(engine.windows.isEmpty());
        assertEquals(-1, engine.host);
        assertEquals(1, engine.unexpectedForceLogs);
        assertEquals(1, service.stageEngineCleanups);
        assertNull(service.activeSession);
    }

    @Test public void android10SessionSwitchUsesSafeCloseInsteadOfForcedCleanup() {
        FakeEngine engine = new FakeEngine(10);
        engine.throwOnPrepareHandoff = true;
        FakeServiceSession service = new FakeServiceSession(29, engine, "api29-session-1");

        IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> service.simulateAttachSession("api29-session-2"));

        assertEquals("无法安全交还应用任务，请重试", failure.getMessage());
        assertEquals(List.of(false), service.closeForces);
        assertEquals(List.of(false), engine.prepareHandoffForces);
        assertTrue(engine.forceRemovedDisplays.isEmpty());
        assertFalse(engine.clearAllCalled);
        assertTrue(engine.windows.contains(10));
        assertEquals("api29-session-1", service.activeSession);
    }

    @Test public void cleanCloseCompletesAndDetachesSession() {
        FakeEngine engine = new FakeEngine(10, 20);
        FakeServiceSession service = new FakeServiceSession(36, engine, "session-1");

        String result = LiveStageCleanup.closeSession(service);

        assertEquals(LiveStageCleanup.STAGE_CLOSED, result);
        assertTrue(PlatformCapabilities.isLegacyCloseComplete(result, false));
        assertTrue(engine.windows.isEmpty());
        assertEquals(List.of(10, 20), engine.releasedDisplays);
        assertTrue(engine.resetAllCalled);
        assertEquals(-1, engine.host);
        assertNull(service.activeSession);
        assertEquals(1, service.detachCalls);
    }

    @Test public void partialCloseResetsReleasedPrimaryWindowKeepsSurvivingMemberAndRetriesCleanly() {
        FakeEngine engine = new FakeEngine();
        engine.registerWindow(10, "win-a");
        engine.registerWindow(20, "win-b");
        engine.insetFails.add(20);
        FakeServiceSession service = new FakeServiceSession(34, engine, "session-1");
        FakeStageClient client = new FakeStageClient(service, "session-1", List.of("win-a", "win-b"));
        client.savedSets.put("work", List.of("win-a", "win-b"));
        client.savedSets.put("other", List.of("win-c"));

        FakeClientWindow winA = new FakeClientWindow("win-a", 10, true, true);
        FakeClientWindow winB = new FakeClientWindow("win-b", 20, false, true);
        client.windows.add(winA);
        client.windows.add(winB);

        // applyDefinition fails partially: display 10 (win-a) released, display 20 (win-b) kept.
        assertFalse(client.attemptCloseAndRecover(List.of("win-c")));

        // Released window must NOT stay ready or receive focus/input on released display 10.
        assertFalse(winA.ready);
        assertEquals(-1, winA.displayId);
        assertFalse(winA.budgetReserved);
        assertTrue("Primary released window is queued to safely reopen", winA.enqueuedAutoLoad);
        assertFalse(client.forwardTouch(winA));
        assertEquals(List.of(0), engine.focusedDisplays);
        assertTrue(engine.touchedDisplays.isEmpty());

        // Surviving member stays ready on display 20 and is NEVER recreated.
        assertTrue(winB.ready);
        assertEquals(20, winB.displayId);
        assertTrue(winB.budgetReserved);
        assertFalse(winB.enqueuedAutoLoad);
        assertFalse(winB.enqueuedRebind);
        assertTrue(client.forwardTouch(winB));
        assertEquals(List.of(20), engine.touchedDisplays);

        // Original draft and saved workspace sets stay untouched.
        assertEquals(List.of("win-a", "win-b"), client.currentDraft);
        assertEquals(List.of("win-a", "win-b"), client.savedSets.get("work"));
        assertEquals(List.of("win-c"), client.savedSets.get("other"));

        // Safe reopen creates a fresh display for win-a without touching win-b.
        client.runPendingLoads();
        assertTrue(winA.ready);
        assertEquals(30, winA.displayId);
        assertEquals(List.of("win-a"), engine.openedWindowIds);
        assertEquals(20, winB.displayId);

        // Once inset clear succeeds, retrying applyDefinition closes both 20 and 30 cleanly.
        engine.insetFails.clear();
        assertTrue(client.attemptCloseAndRecover(List.of("win-c")));
        assertEquals(List.of("win-c"), client.currentDraft);
        assertTrue(engine.windows.isEmpty());
        assertNull(service.activeSession);
        assertEquals(List.of(10, 20, 30), engine.releasedDisplays);
    }

    @Test public void partialCloseReleasedLazyRailWindowStaysUnloadedUntilTappedWhilePrimaryStaysLive() {
        FakeEngine engine = new FakeEngine();
        engine.registerWindow(10, "win-rail");
        engine.registerWindow(20, "win-primary");
        engine.insetFails.add(20);
        FakeServiceSession service = new FakeServiceSession(35, engine, "session-1");
        FakeStageClient client = new FakeStageClient(service, "session-1", List.of("win-primary", "win-rail"));
        client.railKeepActive = false;

        FakeClientWindow primary = new FakeClientWindow("win-primary", 20, true, true);
        FakeClientWindow rail = new FakeClientWindow("win-rail", 10, false, true);
        client.windows.add(primary);
        client.windows.add(rail);

        assertFalse(client.attemptCloseAndRecover(List.of("win-other")));

        // Primary survived -> keeps ready and gets focus on display 20, never duplicated.
        assertTrue(primary.ready);
        assertEquals(20, primary.displayId);
        assertEquals(List.of(20), engine.focusedDisplays);
        assertTrue(engine.openedWindowIds.isEmpty());

        // Released lazy rail window is reset, NOT auto-opened, and cannot receive input on display 10.
        assertFalse(rail.ready);
        assertEquals(-1, rail.displayId);
        assertFalse(rail.enqueuedAutoLoad);
        assertFalse(client.forwardTouch(rail));

        // Tapping the released rail window safely opens it on a new display without recreating primary.
        assertTrue(client.tapToRetry(rail));
        assertTrue(rail.ready);
        assertEquals(30, rail.displayId);
        assertEquals(List.of("win-rail"), engine.openedWindowIds);
        assertEquals(20, primary.displayId);
    }

    @Test public void fullCloseFailureKeepsAllSurvivingMembersReadyWithoutDuplicationAndRetries() {
        // Android 10 legacy return-home fails in prepareHandoff before releasing any window.
        FakeEngine api29Engine = new FakeEngine();
        api29Engine.registerWindow(10, "win-a");
        api29Engine.registerWindow(20, "win-b");
        api29Engine.throwOnPrepareHandoff = true;
        FakeServiceSession api29Service = new FakeServiceSession(29, api29Engine, "api29-session");
        FakeStageClient api29Client = new FakeStageClient(api29Service, "api29-session", List.of("win-a", "win-b"));
        FakeClientWindow a = new FakeClientWindow("win-a", 10, true, true);
        FakeClientWindow b = new FakeClientWindow("win-b", 20, false, true);
        api29Client.windows.add(a);
        api29Client.windows.add(b);

        assertFalse(api29Client.attemptCloseAndRecover(null));
        assertTrue(a.ready);
        assertEquals(10, a.displayId);
        assertTrue(b.ready);
        assertEquals(20, b.displayId);
        assertTrue(api29Engine.openedWindowIds.isEmpty());
        assertEquals(List.of(10), api29Engine.focusedDisplays);
        assertEquals(List.of("win-a", "win-b"), api29Client.currentDraft);

        // Retry after handoff issue resolves -> closes both cleanly.
        api29Engine.throwOnPrepareHandoff = false;
        assertTrue(api29Client.attemptCloseAndRecover(null));
        assertTrue(api29Engine.windows.isEmpty());
        assertNull(api29Service.activeSession);
        assertEquals(List.of(10, 20), api29Engine.releasedDisplays);

        // Android 14+ all-windows inset clear failure -> all survive untouched.
        FakeEngine api34Engine = new FakeEngine();
        api34Engine.registerWindow(11, "win-1");
        api34Engine.registerWindow(22, "win-2");
        api34Engine.insetFails.add(11);
        api34Engine.insetFails.add(22);
        FakeServiceSession api34Service = new FakeServiceSession(34, api34Engine, "api34-session");
        FakeStageClient api34Client = new FakeStageClient(api34Service, "api34-session", List.of("win-1", "win-2"));
        FakeClientWindow w1 = new FakeClientWindow("win-1", 11, true, true);
        FakeClientWindow w2 = new FakeClientWindow("win-2", 22, false, true);
        api34Client.windows.add(w1);
        api34Client.windows.add(w2);

        assertFalse(api34Client.attemptCloseAndRecover(List.of("win-next")));
        assertTrue(w1.ready);
        assertEquals(11, w1.displayId);
        assertTrue(w2.ready);
        assertEquals(22, w2.displayId);
        assertTrue(api34Engine.openedWindowIds.isEmpty());
        assertEquals(List.of("win-1", "win-2"), api34Client.currentDraft);
    }

    @Test public void failedCloseAfterAllDisplaysDroppedResetsEveryWindowAndBlocksDeadFocus() {
        FakeEngine engine = new FakeEngine();
        engine.registerWindow(10, "win-a");
        engine.registerWindow(20, "win-b");
        engine.removeThrowsAfterDrop.put(10, new IllegalStateException("display release failed"));
        FakeServiceSession service = new FakeServiceSession(34, engine, "session-1");
        FakeStageClient client = new FakeStageClient(service, "session-1", List.of("win-a", "win-b"));
        FakeClientWindow winA = new FakeClientWindow("win-a", 10, true, true);
        FakeClientWindow winB = new FakeClientWindow("win-b", 20, false, true);
        client.windows.add(winA);
        client.windows.add(winB);

        assertFalse(client.attemptCloseAndRecover(List.of("win-next")));

        assertTrue(engine.windows.isEmpty());
        assertFalse(winA.ready);
        assertEquals(-1, winA.displayId);
        assertFalse(winB.ready);
        assertEquals(-1, winB.displayId);
        assertEquals(List.of(0), engine.focusedDisplays);
        assertFalse(client.forwardTouch(winA));
        assertFalse(client.forwardTouch(winB));
        assertEquals(List.of("win-a", "win-b"), client.currentDraft);

        // Primary reopens safely; lazy rail stays unloaded until tapped.
        client.runPendingLoads();
        assertTrue(winA.ready);
        assertEquals(30, winA.displayId);
        assertFalse(winB.ready);
        assertEquals(-1, winB.displayId);
    }

    @Test public void survivingMidLoadWindowRebindsExistingDisplayInsteadOfDuplicating() {
        FakeEngine engine = new FakeEngine();
        engine.registerWindow(25, "win-mid");
        engine.insetFails.add(25);
        FakeServiceSession service = new FakeServiceSession(35, engine, "session-1");
        FakeStageClient client = new FakeStageClient(service, "session-1", List.of("win-mid"));

        // Client dropped LoadRequest callback while switchingDefinition=true, so displayId is still -1.
        FakeClientWindow mid = new FakeClientWindow("win-mid", -1, true, false);
        mid.requested = true;
        mid.hasPendingLoad = true;
        client.windows.add(mid);

        assertFalse(client.attemptCloseAndRecover(List.of("win-other")));

        assertFalse(mid.ready);
        assertEquals(25, mid.displayId);
        assertTrue(mid.requested);
        assertTrue(mid.enqueuedRebind);
        assertFalse(mid.enqueuedAutoLoad);

        client.runPendingLoads();
        assertTrue(mid.ready);
        assertEquals(25, mid.displayId);
        assertEquals(List.of("win-mid"), engine.reboundWindowIds);
        assertTrue("Surviving mid-load window must never call openInstance again", engine.openedWindowIds.isEmpty());
    }

    @Test public void legacyReturnHomeFailedPartialCloseOnApi29RecoversAndRetries() {
        FakeEngine engine = new FakeEngine();
        engine.registerWindow(10, "win-a");
        engine.registerWindow(20, "win-b");
        engine.removeThrowsBeforeDrop.put(20, new IllegalStateException("release failed"));
        FakeServiceSession service = new FakeServiceSession(29, engine, "api29-session");
        FakeStageClient client = new FakeStageClient(service, "api29-session", List.of("win-a", "win-b"));
        FakeClientWindow winA = new FakeClientWindow("win-a", 10, true, true);
        FakeClientWindow winB = new FakeClientWindow("win-b", 20, false, true);
        client.windows.add(winA);
        client.windows.add(winB);

        assertFalse(client.attemptCloseAndRecover(null));
        assertFalse(winA.ready);
        assertEquals(-1, winA.displayId);
        assertTrue(winB.ready);
        assertEquals(20, winB.displayId);
        assertEquals(List.of(0), engine.focusedDisplays);
        assertEquals(List.of("win-a", "win-b"), client.currentDraft);

        // Primary win-a safely reopens; win-b is NOT duplicated.
        client.runPendingLoads();
        assertTrue(winA.ready);
        assertEquals(30, winA.displayId);
        assertEquals(List.of("win-a"), engine.openedWindowIds);

        // Retry returnHome once display 20 error clears -> closes both 20 and 30.
        engine.removeThrowsBeforeDrop.clear();
        assertTrue(client.attemptCloseAndRecover(null));
        assertTrue(engine.windows.isEmpty());
        assertNull(service.activeSession);
        assertEquals(List.of(10, 20, 30), engine.releasedDisplays);
    }

    @Test public void unverifiedOwnershipClearsReadyBlocksDeadInputAndRetriesSafelyWithoutDuplicating() {
        FakeEngine engine = new FakeEngine();
        engine.registerWindow(10, "win-a");
        engine.registerWindow(20, "win-b");
        engine.insetFails.add(20);
        FakeServiceSession service = new FakeServiceSession(34, engine, "session-1");
        service.ownershipQueryUnavailable = true;
        FakeStageClient client = new FakeStageClient(service, "session-1", List.of("win-a", "win-b"));
        FakeClientWindow winA = new FakeClientWindow("win-a", 10, true, true);
        FakeClientWindow winB = new FakeClientWindow("win-b", 20, false, true);
        client.windows.add(winA);
        client.windows.add(winB);

        assertFalse(client.attemptCloseAndRecover(List.of("win-other")));

        // Neither window may remain ready or hold live displayId when ownership is unverified.
        assertFalse(winA.ready);
        assertEquals(-1, winA.displayId);
        assertEquals(10, winA.pendingCloseDisplayId);
        assertTrue(winA.failed);
        assertFalse(winB.ready);
        assertEquals(-1, winB.displayId);
        assertEquals(20, winB.pendingCloseDisplayId);
        assertTrue(winB.failed);
        assertEquals(List.of(0), engine.focusedDisplays);
        assertFalse(client.forwardTouch(winA));
        assertFalse(client.forwardTouch(winB));
        assertTrue("Unverified recovery must not auto-open and risk duplicating surviving windows",
                engine.openedWindowIds.isEmpty());

        // Tap-to-retry on already-released win-a: closeSingleWindow(10) -> WINDOW_REMOVED -> safely reopens!
        assertTrue(client.tapToRetry(winA));
        assertTrue(winA.ready);
        assertEquals(30, winA.displayId);
        assertEquals(-1, winA.pendingCloseDisplayId);
        assertEquals(List.of("win-a"), engine.openedWindowIds);

        // Tap-to-retry on still-protected win-b: closeSingleWindow(20) -> INSET_CLEAR_FAILED -> no duplicate!
        assertFalse(client.tapToRetry(winB));
        assertFalse(winB.ready);
        assertEquals(20, winB.pendingCloseDisplayId);
        assertEquals(List.of("win-a"), engine.openedWindowIds);

        // Once inset clear succeeds, tap-to-retry closes 20 cleanly and reopens win-b.
        engine.insetFails.clear();
        assertTrue(client.tapToRetry(winB));
        assertTrue(winB.ready);
        assertEquals(31, winB.displayId);
        assertEquals(-1, winB.pendingCloseDisplayId);
        assertEquals(List.of("win-a", "win-b"), engine.openedWindowIds);
    }

    @Test public void sessionEndedOwnershipResetsLiveWindowsAndDisablesAutoLoadForUnopened() {
        LiveStageCleanup.SessionOwnership ended = LiveStageCleanup.SessionOwnership.fromServiceReply(
                true, false, new String[0], new int[0]);
        assertEquals(LiveStageCleanup.OwnershipStatus.SESSION_ENDED, ended.status);
        assertFalse(LiveStageCleanup.shouldAutoLoadUnopened(ended));

        LiveStageCleanup.ClientWindowState live = new LiveStageCleanup.ClientWindowState(
                "win-a", 10, -1, true, true, false, false, true, true, false);
        LiveStageCleanup.WindowRecovery liveRecovery = LiveStageCleanup.planWindowRecovery(live, ended);
        assertEquals(LiveStageCleanup.RecoveryAction.RESET_SESSION_ENDED, liveRecovery.action);
        assertEquals(-1, liveRecovery.serverDisplayId);
        assertEquals(-1, liveRecovery.pendingCloseDisplayId);

        LiveStageCleanup.ClientWindowState unopened = new LiveStageCleanup.ClientWindowState(
                "win-b", -1, -1, false, false, false, false, true, true, false);
        LiveStageCleanup.WindowRecovery unopenedRecovery = LiveStageCleanup.planWindowRecovery(unopened, ended);
        assertEquals(LiveStageCleanup.RecoveryAction.KEEP_UNOPENED, unopenedRecovery.action);
    }

    @Test public void serviceReplyParsingAndRetryCloseResultsRespectBoundaries() {
        assertEquals(LiveStageCleanup.OwnershipStatus.UNVERIFIED,
                LiveStageCleanup.SessionOwnership.fromServiceReply(false, true, new String[]{"a"}, new int[]{10}).status);
        assertEquals(LiveStageCleanup.OwnershipStatus.UNVERIFIED,
                LiveStageCleanup.SessionOwnership.fromServiceReply(true, true, null, new int[]{10}).status);
        assertEquals(LiveStageCleanup.OwnershipStatus.UNVERIFIED,
                LiveStageCleanup.SessionOwnership.fromServiceReply(true, true, new String[]{"a"}, null).status);
        assertEquals(LiveStageCleanup.OwnershipStatus.UNVERIFIED,
                LiveStageCleanup.SessionOwnership.fromServiceReply(true, true, new String[]{"a", "b"}, new int[]{10}).status);

        LiveStageCleanup.SessionOwnership valid = LiveStageCleanup.SessionOwnership.fromServiceReply(
                true, true, new String[]{"a", "b"}, new int[]{10, 20});
        assertEquals(LiveStageCleanup.OwnershipStatus.VERIFIED_ACTIVE, valid.status);
        assertEquals(Map.of("a", 10, "b", 20), valid.ownedWindowDisplays);
        assertTrue(LiveStageCleanup.shouldAutoLoadUnopened(valid));

        assertTrue(LiveStageCleanup.isSingleWindowClosedForRetry(LiveStageCleanup.WINDOW_CLOSED));
        assertTrue(LiveStageCleanup.isSingleWindowClosedForRetry(LiveStageCleanup.WINDOW_REMOVED));
        assertTrue(LiveStageCleanup.isSingleWindowClosedForRetry(LiveStageCleanup.WINDOW_RETURNED));
        assertTrue(LiveStageCleanup.isSingleWindowClosedForRetry(LiveStageCleanup.SESSION_ENDED));
        assertFalse(LiveStageCleanup.isSingleWindowClosedForRetry(LiveStageCleanup.INSET_CLEAR_FAILED));
        assertFalse(LiveStageCleanup.isSingleWindowClosedForRetry(LiveStageCleanup.RELEASE_FAILED));
        assertFalse(LiveStageCleanup.isSingleWindowClosedForRetry(null));
    }
}
