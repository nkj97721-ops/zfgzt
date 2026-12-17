package android.window;

import android.view.InputWindowHandle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

/**
 * Test-only double for AOSP hidden {@code WindowInfosListener}.
 *
 * <p>Deliberately declares {@code public void register()} and {@code public void unregister()}
 * matching the real framework signatures so reflective {@code Method.invoke(this)} from
 * {@code LiveSecureWindowWatcher.Bridge} exercises genuine virtual dispatch in JVM unit tests.
 */
public abstract class WindowInfosListener {
    public static final class DisplayInfo {}

    private static final Set<WindowInfosListener> ACTIVE =
            Collections.newSetFromMap(new ConcurrentHashMap<>());
    private static final List<WindowInfosListener> CREATED =
            Collections.synchronizedList(new ArrayList<>());
    private static final AtomicInteger REGISTER_CALLS = new AtomicInteger();
    private static final AtomicInteger UNREGISTER_CALLS = new AtomicInteger();
    private static final AtomicInteger UNREGISTER_ATTEMPTS = new AtomicInteger();
    private static final ThreadLocal<Integer> REGISTER_DEPTH = ThreadLocal.withInitial(() -> 0);
    private static final ThreadLocal<Integer> UNREGISTER_DEPTH = ThreadLocal.withInitial(() -> 0);

    private static volatile Throwable registerFailure;
    private static volatile Throwable unregisterFailure;
    private static volatile Consumer<WindowInfosListener> onRegisterHook;

    public WindowInfosListener() {
        CREATED.add(this);
    }

    public abstract void onWindowInfosChanged(
            InputWindowHandle[] windowHandles,
            DisplayInfo[] displayInfos);

    public void register() {
        int depth = REGISTER_DEPTH.get() + 1;
        REGISTER_DEPTH.set(depth);
        try {
            if (depth > 1) {
                throw new AssertionError("Recursive WindowInfosListener.register() dispatch detected");
            }
            Throwable failure = registerFailure;
            if (failure != null) {
                sneakyThrow(failure);
            }
            REGISTER_CALLS.incrementAndGet();
            if (!ACTIVE.add(this)) {
                throw new IllegalStateException("Listener registered twice: " + this);
            }
            Consumer<WindowInfosListener> hook = onRegisterHook;
            if (hook != null) {
                hook.accept(this);
            }
        } finally {
            REGISTER_DEPTH.set(depth - 1);
        }
    }

    public void unregister() {
        int depth = UNREGISTER_DEPTH.get() + 1;
        UNREGISTER_DEPTH.set(depth);
        try {
            if (depth > 1) {
                throw new AssertionError("Recursive WindowInfosListener.unregister() dispatch detected");
            }
            UNREGISTER_ATTEMPTS.incrementAndGet();
            Throwable failure = unregisterFailure;
            if (failure != null) {
                sneakyThrow(failure);
            }
            UNREGISTER_CALLS.incrementAndGet();
            if (!ACTIVE.remove(this)) {
                throw new IllegalStateException("Listener unregistered while not active: " + this);
            }
        } finally {
            UNREGISTER_DEPTH.set(depth - 1);
        }
    }

    public static void resetTestState() {
        ACTIVE.clear();
        CREATED.clear();
        REGISTER_CALLS.set(0);
        UNREGISTER_CALLS.set(0);
        UNREGISTER_ATTEMPTS.set(0);
        registerFailure = null;
        unregisterFailure = null;
        onRegisterHook = null;
    }

    public static int registerCount() {
        return REGISTER_CALLS.get();
    }

    public static int unregisterCount() {
        return UNREGISTER_CALLS.get();
    }

    public static int unregisterAttemptCount() {
        return UNREGISTER_ATTEMPTS.get();
    }

    public static int activeCount() {
        return ACTIVE.size();
    }

    public static List<WindowInfosListener> createdListeners() {
        synchronized (CREATED) {
            return new ArrayList<>(CREATED);
        }
    }

    public static WindowInfosListener latestCreated() {
        synchronized (CREATED) {
            return CREATED.isEmpty() ? null : CREATED.get(CREATED.size() - 1);
        }
    }

    public static void setRegisterFailure(Throwable failure) {
        registerFailure = failure;
    }

    public static void setUnregisterFailure(Throwable failure) {
        unregisterFailure = failure;
    }

    public static void setOnRegisterHook(Consumer<WindowInfosListener> hook) {
        onRegisterHook = hook;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Throwable> void sneakyThrow(Throwable t) throws T {
        throw (T) t;
    }
}
