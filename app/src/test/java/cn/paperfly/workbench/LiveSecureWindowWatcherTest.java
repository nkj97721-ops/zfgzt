package cn.paperfly.workbench;

import android.os.InputConfig;
import android.view.InputWindowHandle;
import android.window.WindowInfosListener;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public final class LiveSecureWindowWatcherTest {
    private static final class RecordingLogger implements LiveSecureWindowWatcher.Logger {
        final List<String> infos = Collections.synchronizedList(new ArrayList<>());
        final List<String> warns = Collections.synchronizedList(new ArrayList<>());
        final List<Throwable> warnErrors = Collections.synchronizedList(new ArrayList<>());

        @Override
        public void info(String message) {
            infos.add(message);
        }

        @Override
        public void warn(String message, Throwable error) {
            warns.add(message);
            warnErrors.add(error);
        }
    }

    private RecordingLogger logger;

    @Before
    public void setUp() {
        WindowInfosListener.resetTestState();
        logger = new RecordingLogger();
    }

    @After
    public void tearDown() {
        WindowInfosListener.resetTestState();
    }

    private LiveSecureWindowWatcher newWatcher(int sdkInt) {
        return new LiveSecureWindowWatcher(sdkInt, null, logger);
    }

    private static InputWindowHandle secureAppWindow(int displayId) {
        return new InputWindowHandle(displayId, 0, SecureWindowPolicy.FLAG_SECURE, 1, 1f);
    }

    private static InputWindowHandle sensitiveAppWindow(int displayId) {
        return new InputWindowHandle(displayId, InputConfig.SENSITIVE_FOR_PRIVACY, 0, 1, 1f);
    }

    private static InputWindowHandle secureImeWindow(int displayId) {
        return new InputWindowHandle(displayId, 0, SecureWindowPolicy.FLAG_SECURE,
                SecureWindowPolicy.TYPE_INPUT_METHOD, 1f);
    }

    private static InputWindowHandle normalAppWindow(int displayId) {
        return new InputWindowHandle(displayId, 0, 0, 1, 1f);
    }

    @Test
    public void bridgeDoesNotShadowFrameworkRegisterOrUnregisterMethods() {
        boolean foundAttach = false;
        boolean foundDetach = false;
        for (Method method : LiveSecureWindowWatcher.Bridge.class.getDeclaredMethods()) {
            assertNotEquals("Bridge must not declare register() to avoid virtual dispatch recursion",
                    "register", method.getName());
            assertNotEquals("Bridge must not declare unregister() to avoid virtual dispatch recursion",
                    "unregister", method.getName());
            if ("attachListener".equals(method.getName())) foundAttach = true;
            if ("detachListener".equals(method.getName())) foundDetach = true;
        }
        assertTrue(foundAttach);
        assertTrue(foundDetach);
    }

    @Test
    public void repeatedRegisterAndUnregisterCyclesDispatchCleanlyWithoutLeaks() {
        LiveSecureWindowWatcher watcher = newWatcher(33);
        watcher.trackDisplay(56);

        for (int cycle = 1; cycle <= 10; cycle++) {
            watcher.ensureRegistered();
            // Redundant ensureRegistered must be a no-op.
            watcher.ensureRegistered();

            assertTrue("Cycle " + cycle + " should be active", watcher.isActive());
            assertEquals(cycle, watcher.activeGeneration());
            assertEquals(cycle, WindowInfosListener.registerCount());
            assertEquals(cycle - 1, WindowInfosListener.unregisterCount());
            assertEquals(1, WindowInfosListener.activeCount());

            WindowInfosListener current = WindowInfosListener.latestCreated();
            assertNotNull(current);
            current.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
            assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));

            watcher.unregister();
            // Redundant unregister must be a no-op.
            watcher.unregister();

            assertFalse("Cycle " + cycle + " should be inactive after unregister", watcher.isActive());
            assertEquals(0L, watcher.activeGeneration());
            assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
            assertEquals(cycle, WindowInfosListener.unregisterCount());
            assertEquals(0, WindowInfosListener.activeCount());
        }
        assertTrue("Expected zero warnings on clean cycles: " + logger.warns, logger.warns.isEmpty());
    }

    @Test
    public void staleCallbackAfterUnregisterCannotPolluteClearedState() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.ensureRegistered();

        WindowInfosListener gen1 = WindowInfosListener.latestCreated();
        assertNotNull(gen1);
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));

        watcher.unregister();
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));

        // Late callback from SurfaceFlinger targeting the already-unregistered gen1 bridge.
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertFalse(watcher.isActive());
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
    }

    @Test
    public void staleCallbackFromOldGenerationCannotPolluteNewRegistration() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.trackDisplay(57);

        watcher.ensureRegistered();
        WindowInfosListener gen1 = WindowInfosListener.latestCreated();
        assertNotNull(gen1);
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));

        watcher.unregister();
        watcher.ensureRegistered();
        WindowInfosListener gen2 = WindowInfosListener.latestCreated();
        assertNotNull(gen2);
        assertNotSame(gen1, gen2);
        assertEquals(2L, watcher.activeGeneration());

        // Gen 2 reports display 56 unprotected and display 57 showing secure IME.
        gen2.onWindowInfosChanged(new InputWindowHandle[] {
                normalAppWindow(56),
                secureImeWindow(57)
        }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(57));

        // Delayed callback from gen 1 arrives trying to mark 56 secure and omit 57.
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(57));
    }

    @Test
    public void deactivatedSessionWriteIsCompletelyIsolatedFromWatcher() {
        List<LiveSecureWindowWatcher.Session> captured = new ArrayList<>();
        LiveSecureWindowWatcher watcher = new LiveSecureWindowWatcher(35, (owner, session) -> {
            captured.add(session);
            return new LiveSecureWindowWatcher.ListenerHandle() {
                @Override public void attachListener() {}
                @Override public boolean detachListener() { return true; }
            };
        }, logger);
        watcher.trackDisplay(56);

        watcher.ensureRegistered();
        LiveSecureWindowWatcher.Session session1 = captured.get(0);
        session1.publishSingle(56, SecureWindowPolicy.KIND_APP_WINDOW, true);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));

        watcher.unregister();
        assertFalse(session1.isActive());
        session1.publishSingle(56, SecureWindowPolicy.KIND_APP_WINDOW, true);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));

        watcher.ensureRegistered();
        LiveSecureWindowWatcher.Session session2 = captured.get(1);
        session2.publishSingle(56, SecureWindowPolicy.KIND_SECURE_IME, true);
        session1.publishSingle(56, SecureWindowPolicy.KIND_APP_WINDOW, true);
        session1.publishEmpty(true);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(56));
    }

    @Test
    public void initialSnapshotAppliesWhenNoCallbackArrivedAndYieldsToNewerCallback() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);

        // Case 1: No callback during register -> initial snapshot populates state.
        watcher.ensureRegistered();
        LiveSecureWindowWatcher.Bridge bridge1 =
                (LiveSecureWindowWatcher.Bridge) WindowInfosListener.latestCreated();
        assertNotNull(bridge1);
        bridge1.applyWindowHandles(new InputWindowHandle[] { secureAppWindow(56) }, false);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));

        watcher.unregister();

        // Case 2: Callback arrives concurrently during register() -> older initial snapshot ignored.
        WindowInfosListener.setOnRegisterHook(listener ->
                listener.onWindowInfosChanged(new InputWindowHandle[] { secureImeWindow(56) }, null));
        watcher.ensureRegistered();
        LiveSecureWindowWatcher.Bridge bridge2 =
                (LiveSecureWindowWatcher.Bridge) WindowInfosListener.latestCreated();
        assertNotNull(bridge2);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(56));

        bridge2.applyWindowHandles(new InputWindowHandle[] { secureAppWindow(56) }, false);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(56));
    }

    @Test
    public void unregisterLogsRuntimeFailuresAndNeverSwallowsErrors() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.ensureRegistered();
        WindowInfosListener gen1 = WindowInfosListener.latestCreated();
        assertNotNull(gen1);
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);

        // RuntimeException during unregister is logged (not silently swallowed), and watcher clears
        // active state while retaining the pending handle for safe retry.
        WindowInfosListener.setUnregisterFailure(new SecurityException("denied"));
        watcher.unregister();
        assertFalse(watcher.isActive());
        assertTrue(watcher.hasPendingDetach());
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
        assertEquals(1, logger.warns.size());
        assertTrue(logger.warnErrors.get(0) instanceof SecurityException);

        // Error (such as StackOverflowError) must never be swallowed, and keeps pending detach.
        WindowInfosListener.resetTestState();
        LiveSecureWindowWatcher errorWatcher = newWatcher(36);
        errorWatcher.trackDisplay(56);
        errorWatcher.ensureRegistered();
        WindowInfosListener.setUnregisterFailure(new StackOverflowError("simulated recursion"));
        try {
            errorWatcher.unregister();
            fail("Expected StackOverflowError to propagate instead of being swallowed");
        } catch (StackOverflowError expected) {
            assertEquals("simulated recursion", expected.getMessage());
        }
        assertFalse(errorWatcher.isActive());
        assertTrue(errorWatcher.hasPendingDetach());
    }

    @Test
    public void preemptedInitialSnapshotCannotOverwriteLiveSingleEmptyOrMultiState() {
        // Case 1: Live callback publishes SINGLE; preempted initial snapshot later writes SINGLE,
        // MULTI, and EMPTY directly into the initial channel.
        LiveSecureWindowWatcher.Session s1 = new LiveSecureWindowWatcher.Session(1L);
        s1.publishSingle(56, SecureWindowPolicy.KIND_SECURE_IME, true);
        s1.writeInitialSingle(56, SecureWindowPolicy.KIND_APP_WINDOW);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, s1.protectionKind(56));

        s1.writeInitialMulti(new long[] {
                LiveSecureWindowWatcher.packDisplayKind(56, SecureWindowPolicy.KIND_APP_WINDOW),
                LiveSecureWindowWatcher.packDisplayKind(57, SecureWindowPolicy.KIND_APP_WINDOW)
        }, 2);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, s1.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_NONE, s1.protectionKind(57));

        s1.writeInitialEmpty();
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, s1.protectionKind(56));

        // Case 2: Live callback publishes EMPTY (cleared protection); preempted initial snapshot
        // later writes SINGLE and MULTI -> live EMPTY must win.
        LiveSecureWindowWatcher.Session s2 = new LiveSecureWindowWatcher.Session(2L);
        s2.publishEmpty(true);
        s2.writeInitialSingle(56, SecureWindowPolicy.KIND_APP_WINDOW);
        assertEquals(SecureWindowPolicy.KIND_NONE, s2.protectionKind(56));

        s2.writeInitialMulti(new long[] {
                LiveSecureWindowWatcher.packDisplayKind(56, SecureWindowPolicy.KIND_APP_WINDOW),
                LiveSecureWindowWatcher.packDisplayKind(57, SecureWindowPolicy.KIND_SECURE_IME)
        }, 2);
        assertEquals(SecureWindowPolicy.KIND_NONE, s2.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_NONE, s2.protectionKind(57));

        // Case 3: Live callback publishes MULTI; preempted initial snapshot later writes EMPTY,
        // SINGLE, and different MULTI -> live MULTI must win.
        LiveSecureWindowWatcher.Session s3 = new LiveSecureWindowWatcher.Session(3L);
        s3.publishMulti(new long[] {
                LiveSecureWindowWatcher.packDisplayKind(56, SecureWindowPolicy.KIND_SECURE_IME),
                LiveSecureWindowWatcher.packDisplayKind(57, SecureWindowPolicy.KIND_APP_WINDOW)
        }, 2, true);
        s3.writeInitialEmpty();
        s3.writeInitialSingle(56, SecureWindowPolicy.KIND_APP_WINDOW);
        s3.writeInitialMulti(new long[] {
                LiveSecureWindowWatcher.packDisplayKind(56, SecureWindowPolicy.KIND_APP_WINDOW),
                LiveSecureWindowWatcher.packDisplayKind(58, SecureWindowPolicy.KIND_APP_WINDOW)
        }, 2);
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, s3.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, s3.protectionKind(57));
        assertEquals(SecureWindowPolicy.KIND_NONE, s3.protectionKind(58));

        // Case 4: Initial snapshot arrives first (multi), then untrack clears one initial display,
        // then live callback supersedes initial state completely.
        LiveSecureWindowWatcher.Session s4 = new LiveSecureWindowWatcher.Session(4L);
        s4.publishMulti(new long[] {
                LiveSecureWindowWatcher.packDisplayKind(56, SecureWindowPolicy.KIND_APP_WINDOW),
                LiveSecureWindowWatcher.packDisplayKind(57, SecureWindowPolicy.KIND_SECURE_IME)
        }, 2, false);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, s4.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, s4.protectionKind(57));
        s4.clearDisplay(56);
        assertEquals(SecureWindowPolicy.KIND_NONE, s4.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, s4.protectionKind(57));
        s4.publishEmpty(true);
        assertEquals(SecureWindowPolicy.KIND_NONE, s4.protectionKind(57));
    }

    @Test
    public void concurrentInitialSnapshotAndLiveCallbackInterleavingNeverOverwritesLiveState()
            throws Exception {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.trackDisplay(57);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            InputWindowHandle[] initialMulti = new InputWindowHandle[] {
                    secureAppWindow(56),
                    secureAppWindow(57)
            };
            InputWindowHandle[] liveSingle = new InputWindowHandle[] {
                    secureImeWindow(56)
            };
            InputWindowHandle[] liveEmpty = new InputWindowHandle[] {
                    normalAppWindow(56),
                    normalAppWindow(57)
            };
            InputWindowHandle[] liveMulti = new InputWindowHandle[] {
                    secureImeWindow(56),
                    sensitiveAppWindow(57)
            };

            for (int round = 0; round < 60; round++) {
                watcher.ensureRegistered();
                LiveSecureWindowWatcher.Bridge bridge =
                        (LiveSecureWindowWatcher.Bridge) WindowInfosListener.latestCreated();
                assertNotNull(bridge);

                InputWindowHandle[] liveHandles;
                int expected56;
                int expected57;
                int mode = round % 3;
                if (mode == 0) {
                    liveHandles = liveSingle;
                    expected56 = SecureWindowPolicy.KIND_SECURE_IME;
                    expected57 = SecureWindowPolicy.KIND_NONE;
                } else if (mode == 1) {
                    liveHandles = liveEmpty;
                    expected56 = SecureWindowPolicy.KIND_NONE;
                    expected57 = SecureWindowPolicy.KIND_NONE;
                } else {
                    liveHandles = liveMulti;
                    expected56 = SecureWindowPolicy.KIND_SECURE_IME;
                    expected57 = SecureWindowPolicy.KIND_APP_WINDOW;
                }

                CyclicBarrier barrier = new CyclicBarrier(2);
                Future<?> initFuture = pool.submit(() -> {
                    try {
                        barrier.await(2, TimeUnit.SECONDS);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                    bridge.applyWindowHandles(initialMulti, false);
                });
                Future<?> liveFuture = pool.submit(() -> {
                    try {
                        barrier.await(2, TimeUnit.SECONDS);
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                    bridge.onWindowInfosChanged(liveHandles, null);
                });

                initFuture.get(5, TimeUnit.SECONDS);
                liveFuture.get(5, TimeUnit.SECONDS);

                assertEquals("Round " + round + " display 56", expected56, watcher.protectionKind(56));
                assertEquals("Round " + round + " display 57", expected57, watcher.protectionKind(57));
                watcher.unregister();
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(0, WindowInfosListener.activeCount());
    }

    @Test
    public void bridgeDetachRemainsRetryableAfterFailureAndIdempotentAfterSuccess() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.ensureRegistered();
        LiveSecureWindowWatcher.Bridge bridge =
                (LiveSecureWindowWatcher.Bridge) WindowInfosListener.latestCreated();
        assertNotNull(bridge);
        assertEquals(1, WindowInfosListener.activeCount());

        // First detach fails -> must return false and NOT mark detached permanently.
        WindowInfosListener.setUnregisterFailure(new SecurityException("transient"));
        assertFalse(bridge.detachListener());
        assertEquals(1, WindowInfosListener.unregisterAttemptCount());
        assertEquals(0, WindowInfosListener.unregisterCount());
        assertEquals(1, WindowInfosListener.activeCount());

        // Clear failure -> retry must invoke framework unregister() and succeed.
        WindowInfosListener.setUnregisterFailure(null);
        assertTrue(bridge.detachListener());
        assertEquals(2, WindowInfosListener.unregisterAttemptCount());
        assertEquals(1, WindowInfosListener.unregisterCount());
        assertEquals(0, WindowInfosListener.activeCount());

        // Subsequent detach after success must be a pure idempotent no-op.
        assertTrue(bridge.detachListener());
        assertEquals(2, WindowInfosListener.unregisterAttemptCount());
        assertEquals(1, WindowInfosListener.unregisterCount());
    }

    @Test
    public void failedUnregisterBlocksDuplicateRegistrationAndDegradesWithoutStalePollution() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.ensureRegistered();
        WindowInfosListener gen1 = WindowInfosListener.latestCreated();
        assertNotNull(gen1);
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));

        // Persistent unregister failure: active session deactivated, handle retained as pending.
        WindowInfosListener.setUnregisterFailure(new SecurityException("persistent failure"));
        watcher.unregister();
        assertFalse(watcher.isActive());
        assertTrue(watcher.hasPendingDetach());
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
        assertEquals(1, WindowInfosListener.registerCount());
        assertEquals(0, WindowInfosListener.unregisterCount());
        assertEquals(1, WindowInfosListener.unregisterAttemptCount());
        assertEquals(1, WindowInfosListener.activeCount());

        // Stale callbacks on the still-registered gen1 listener must never pollute state.
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));

        // Re-registering while detach still fails must retry detach once, refuse to stack a
        // second listener, degrade cleanly, and avoid retry spam on repeated ensureRegistered().
        watcher.ensureRegistered();
        assertFalse(watcher.isActive());
        assertTrue(watcher.hasPendingDetach());
        assertEquals(1, WindowInfosListener.registerCount());
        assertEquals(1, WindowInfosListener.activeCount());
        assertEquals(2, WindowInfosListener.unregisterAttemptCount());

        watcher.ensureRegistered();
        watcher.ensureRegistered();
        assertEquals(1, WindowInfosListener.registerCount());
        assertEquals(1, WindowInfosListener.activeCount());
        assertEquals(2, WindowInfosListener.unregisterAttemptCount());

        // Stale callbacks still cannot pollute degraded watcher.
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));

        // Another unregister while failure persists retries detach once and stays pending without leaking.
        watcher.unregister();
        assertTrue(watcher.hasPendingDetach());
        assertEquals(3, WindowInfosListener.unregisterAttemptCount());
        assertEquals(1, WindowInfosListener.activeCount());

        // Once failure clears, next ensureRegistered() detaches gen1 and activates gen2 cleanly.
        WindowInfosListener.setUnregisterFailure(null);
        watcher.ensureRegistered();
        assertTrue(watcher.isActive());
        assertFalse(watcher.hasPendingDetach());
        assertEquals(2L, watcher.activeGeneration());
        assertEquals(2, WindowInfosListener.registerCount());
        assertEquals(1, WindowInfosListener.unregisterCount());
        assertEquals(1, WindowInfosListener.activeCount());

        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
    }

    @Test
    public void failedUnregisterRetriesSafelyOnReRegisterAndRecoversWithoutStalePollution() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.trackDisplay(57);
        watcher.ensureRegistered();
        WindowInfosListener gen1 = WindowInfosListener.latestCreated();
        assertNotNull(gen1);
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));

        // Transient failure on unregister leaves gen1 pending detach.
        WindowInfosListener.setUnregisterFailure(new SecurityException("transient glitch"));
        watcher.unregister();
        assertFalse(watcher.isActive());
        assertTrue(watcher.hasPendingDetach());
        assertEquals(1, WindowInfosListener.activeCount());

        // Glitch resolves before next stage presentation -> ensureRegistered() detaches gen1 first
        // and then cleanly registers gen2 with activeCount bounded at 1.
        WindowInfosListener.setUnregisterFailure(null);
        watcher.ensureRegistered();
        WindowInfosListener gen2 = WindowInfosListener.latestCreated();
        assertNotNull(gen2);
        assertNotSame(gen1, gen2);
        assertTrue(watcher.isActive());
        assertFalse(watcher.hasPendingDetach());
        assertEquals(2L, watcher.activeGeneration());
        assertEquals(2, WindowInfosListener.registerCount());
        assertEquals(1, WindowInfosListener.unregisterCount());
        assertEquals(1, WindowInfosListener.activeCount());

        // Live callbacks on gen2 work; late callbacks from gen1 remain completely isolated.
        gen2.onWindowInfosChanged(new InputWindowHandle[] { secureImeWindow(57) }, null);
        gen1.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(57));

        // Final clean unregister brings activeCount to 0.
        watcher.unregister();
        assertFalse(watcher.isActive());
        assertFalse(watcher.hasPendingDetach());
        assertEquals(2, WindowInfosListener.registerCount());
        assertEquals(2, WindowInfosListener.unregisterCount());
        assertEquals(0, WindowInfosListener.activeCount());
    }

    @Test
    public void failedUnregisterRetriesSafelyOnSubsequentUnregister() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.ensureRegistered();
        assertEquals(1, WindowInfosListener.activeCount());

        // First unregister (e.g. onUserLeaveHint) fails transiently.
        WindowInfosListener.setUnregisterFailure(new SecurityException("transient"));
        watcher.unregister();
        assertFalse(watcher.isActive());
        assertTrue(watcher.hasPendingDetach());
        assertEquals(1, WindowInfosListener.activeCount());

        // Second unregister (e.g. onStop) retries and clears pending detach.
        WindowInfosListener.setUnregisterFailure(null);
        watcher.unregister();
        assertFalse(watcher.hasPendingDetach());
        assertEquals(1, WindowInfosListener.unregisterCount());
        assertEquals(0, WindowInfosListener.activeCount());

        // Third unregister is a pure no-op; re-register creates gen2 cleanly.
        watcher.unregister();
        assertEquals(1, WindowInfosListener.unregisterCount());
        watcher.ensureRegistered();
        assertTrue(watcher.isActive());
        assertEquals(2L, watcher.activeGeneration());
        assertEquals(1, WindowInfosListener.activeCount());
    }

    @Test
    public void registerFailureDoesNotActivateAndRecoversAfterUnregister() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        WindowInfosListener.setRegisterFailure(new SecurityException("blocked"));

        watcher.ensureRegistered();
        assertFalse(watcher.isActive());
        assertEquals(0L, watcher.activeGeneration());
        assertEquals(1, logger.warns.size());

        // Second ensureRegistered while registrationAttempted is true does not spam retries.
        watcher.ensureRegistered();
        assertEquals(1, logger.warns.size());

        // After unregister resets attempt flag and failure clears, registration succeeds.
        WindowInfosListener.setRegisterFailure(null);
        watcher.unregister();
        watcher.ensureRegistered();
        assertTrue(watcher.isActive());
        assertEquals(1, WindowInfosListener.activeCount());
    }

    @Test
    public void apiBelow33NeverRegistersListener() {
        LiveSecureWindowWatcher watcher = newWatcher(32);
        watcher.trackDisplay(56);
        watcher.ensureRegistered();
        assertFalse(watcher.isActive());
        assertEquals(0, WindowInfosListener.registerCount());
        assertEquals(0, WindowInfosListener.activeCount());
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
    }

    @Test
    public void multiDisplayTrackingMergesKindsAndUntrackClearsImmediately() {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.trackDisplay(57);
        watcher.trackDisplay(58);
        watcher.ensureRegistered();

        WindowInfosListener listener = WindowInfosListener.latestCreated();
        assertNotNull(listener);

        // Display 0 and untracked display 99 must be ignored; 56 merges IME + APP -> APP;
        // 57 is sensitive app; 58 is secure IME.
        listener.onWindowInfosChanged(new InputWindowHandle[] {
                secureAppWindow(0),
                secureAppWindow(99),
                secureImeWindow(56),
                secureAppWindow(56),
                sensitiveAppWindow(57),
                secureImeWindow(58)
        }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(0));
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(99));
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(57));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(58));

        // Untracking 57 immediately reports KIND_NONE even before next SurfaceFlinger callback.
        watcher.untrackDisplay(57);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(57));
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(58));

        // Transition 2 -> 1 -> 0.
        listener.onWindowInfosChanged(new InputWindowHandle[] { secureImeWindow(58) }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_SECURE_IME, watcher.protectionKind(58));

        listener.onWindowInfosChanged(new InputWindowHandle[] { normalAppWindow(58) }, null);
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(58));

        // clearTrackedDisplays clears active display state immediately.
        listener.onWindowInfosChanged(new InputWindowHandle[] { secureAppWindow(56) }, null);
        assertEquals(SecureWindowPolicy.KIND_APP_WINDOW, watcher.protectionKind(56));
        watcher.clearTrackedDisplays();
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
    }

    @Test
    public void concurrentLifecycleChurnAndStaleCallbacksNeverLeakOrPollute() throws Exception {
        LiveSecureWindowWatcher watcher = newWatcher(36);
        watcher.trackDisplay(56);
        watcher.trackDisplay(57);

        CopyOnWriteArrayList<WindowInfosListener> retired = new CopyOnWriteArrayList<>();
        AtomicBoolean running = new AtomicBoolean(true);
        CountDownLatch started = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            Future<?> lifecycleTask = pool.submit(() -> {
                started.countDown();
                for (int i = 0; i < 60; i++) {
                    watcher.ensureRegistered();
                    WindowInfosListener latest = WindowInfosListener.latestCreated();
                    if (latest != null) {
                        latest.onWindowInfosChanged(new InputWindowHandle[] {
                                secureAppWindow(56),
                                secureImeWindow(57)
                        }, null);
                    }
                    watcher.unregister();
                    if (latest != null) {
                        retired.add(latest);
                    }
                }
                running.set(false);
            });

            Future<?> staleCallbackTask = pool.submit(() -> {
                try {
                    started.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                InputWindowHandle[] staleHandles = new InputWindowHandle[] {
                        secureAppWindow(56),
                        secureAppWindow(57)
                };
                while (running.get()) {
                    for (WindowInfosListener old : retired) {
                        old.onWindowInfosChanged(staleHandles, null);
                    }
                }
            });

            Future<?> readerTask = pool.submit(() -> {
                try {
                    started.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                while (running.get()) {
                    int k56 = watcher.protectionKind(56);
                    int k57 = watcher.protectionKind(57);
                    assertTrue(k56 == SecureWindowPolicy.KIND_NONE
                            || k56 == SecureWindowPolicy.KIND_APP_WINDOW
                            || k56 == SecureWindowPolicy.KIND_SECURE_IME);
                    assertTrue(k57 == SecureWindowPolicy.KIND_NONE
                            || k57 == SecureWindowPolicy.KIND_APP_WINDOW
                            || k57 == SecureWindowPolicy.KIND_SECURE_IME);
                    watcher.isActive();
                }
            });

            lifecycleTask.get(10, TimeUnit.SECONDS);
            staleCallbackTask.get(10, TimeUnit.SECONDS);
            readerTask.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }

        watcher.unregister();
        assertFalse(watcher.isActive());
        assertEquals(WindowInfosListener.registerCount(), WindowInfosListener.unregisterCount());
        assertEquals(0, WindowInfosListener.activeCount());
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(56));
        assertEquals(SecureWindowPolicy.KIND_NONE, watcher.protectionKind(57));
        assertTrue("Unexpected warnings during churn: " + logger.warns, logger.warns.isEmpty());
    }
}
