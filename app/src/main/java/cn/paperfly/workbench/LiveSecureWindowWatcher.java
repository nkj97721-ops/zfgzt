package cn.paperfly.workbench;

import android.annotation.SuppressLint;
import android.graphics.Rect;
import android.os.Build;
import android.util.Log;
import android.util.Pair;
import android.view.InputWindowHandle;
import android.window.WindowInfosListener;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Arrays;

/**
 * Service-side event-driven watcher backed by SurfaceFlinger's {@code WindowInfosListener}
 * (Android 13+ / API 33+). Tracks whether any visible window on an owned virtual display carries
 * {@code FLAG_SECURE} or {@code InputConfig.SENSITIVE_FOR_PRIVACY} without polling or dumpsys.
 *
 * <p>Registered only while the stage is presented and at least one owned window is active;
 * unregistered immediately on background/pause/exit so idle overhead is zero. Each registration
 * owns an isolated {@link Session} generation so stale callbacks arriving after {@link #unregister}
 * or across re-registration cycles can never pollute current state. Hot paths
 * ({@code onWindowInfosChanged} and {@link #protectionKind}) are lock-free and avoid per-callback
 * boxing/allocations in the common 0/1-display steady state.
 */
@SuppressLint({"PrivateApi", "BlockedPrivateApi"})
final class LiveSecureWindowWatcher {
    private static final String TAG = "WorkbenchLive";
    private static final int MIN_SDK_INT = Build.VERSION_CODES.TIRAMISU;
    private static final int[] EMPTY_INTS = new int[0];
    private static final long[] EMPTY_LONGS = new long[0];

    interface ListenerHandle {
        void attachListener() throws ReflectiveOperationException;

        boolean detachListener();
    }

    interface ListenerFactory {
        ListenerHandle create(LiveSecureWindowWatcher owner, Session session)
                throws ReflectiveOperationException;
    }

    interface Logger {
        void info(String message);

        void warn(String message, Throwable error);
    }

    private static final Logger ANDROID_LOGGER = new Logger() {
        @Override
        public void info(String message) {
            Log.i(TAG, message);
        }

        @Override
        public void warn(String message, Throwable error) {
            Log.w(TAG, message, error);
        }
    };

    private final int sdkInt;
    private final ListenerFactory listenerFactory;
    private final Logger logger;

    private final Object trackedLock = new Object();
    private volatile int[] trackedDisplayIds = EMPTY_INTS;

    private volatile Session activeSession;
    private ListenerHandle activeHandle;
    private ListenerHandle pendingDetachHandle;
    private long generation;
    private boolean registrationAttempted;

    LiveSecureWindowWatcher() {
        this(Build.VERSION.SDK_INT, null, ANDROID_LOGGER);
    }

    LiveSecureWindowWatcher(int sdkInt, ListenerFactory listenerFactory, Logger logger) {
        this.sdkInt = sdkInt;
        this.listenerFactory = listenerFactory;
        this.logger = logger;
    }

    void trackDisplay(int displayId) {
        if (displayId <= 0) return;
        synchronized (trackedLock) {
            int[] current = trackedDisplayIds;
            if (containsDisplay(current, displayId)) return;
            int[] next = Arrays.copyOf(current, current.length + 1);
            next[current.length] = displayId;
            trackedDisplayIds = next;
        }
    }

    void untrackDisplay(int displayId) {
        if (displayId <= 0) return;
        boolean removed = false;
        synchronized (trackedLock) {
            int[] current = trackedDisplayIds;
            int index = indexOfInt(current, displayId);
            if (index >= 0) {
                removed = true;
                if (current.length == 1) {
                    trackedDisplayIds = EMPTY_INTS;
                } else {
                    int[] next = new int[current.length - 1];
                    System.arraycopy(current, 0, next, 0, index);
                    System.arraycopy(current, index + 1, next, index, current.length - index - 1);
                    trackedDisplayIds = next;
                }
            }
        }
        if (removed) {
            Session session = activeSession;
            if (session != null) {
                session.clearDisplay(displayId);
            }
        }
    }

    void clearTrackedDisplays() {
        synchronized (trackedLock) {
            trackedDisplayIds = EMPTY_INTS;
        }
        Session session = activeSession;
        if (session != null) {
            session.clearAll();
        }
    }

    int[] trackedDisplayIds() {
        return trackedDisplayIds;
    }

    int protectionKind(int displayId) {
        if (displayId <= 0) return SecureWindowPolicy.KIND_NONE;
        if (!containsDisplay(trackedDisplayIds, displayId)) return SecureWindowPolicy.KIND_NONE;
        Session session = activeSession;
        if (session == null || !session.isActive()) return SecureWindowPolicy.KIND_NONE;
        return session.protectionKind(displayId);
    }

    boolean isActive() {
        Session session = activeSession;
        return session != null && session.isActive();
    }

    long activeGeneration() {
        Session session = activeSession;
        return session != null && session.isActive() ? session.generation : 0L;
    }

    synchronized boolean hasPendingDetach() {
        return pendingDetachHandle != null;
    }

    synchronized void ensureRegistered() {
        if (activeSession != null || registrationAttempted) return;
        if (sdkInt < MIN_SDK_INT) return;
        if (pendingDetachHandle != null) {
            if (!pendingDetachHandle.detachListener()) {
                registrationAttempted = true;
                logger.warn("Previous WindowInfosListener detach still failing; skipping re-registration to avoid leak",
                        null);
                return;
            }
            pendingDetachHandle = null;
        }
        registrationAttempted = true;
        long gen = ++generation;
        Session session = new Session(gen);
        boolean attached = false;
        try {
            ListenerHandle created = listenerFactory != null
                    ? listenerFactory.create(this, session)
                    : createDefaultBridge(session);
            created.attachListener();
            activeSession = session;
            activeHandle = created;
            attached = true;
            logger.info("Registered WindowInfosListener for secure window detection (gen=" + gen + ")");
        } catch (Exception | LinkageError unavailable) {
            logger.warn("WindowInfosListener unavailable; automatic secure-window detection disabled", unavailable);
        } finally {
            if (!attached) {
                session.deactivate();
            }
        }
    }

    synchronized void unregister() {
        Session session = activeSession;
        ListenerHandle handle = activeHandle;
        activeSession = null;
        activeHandle = null;
        registrationAttempted = false;
        if (session != null) {
            session.deactivate();
        }
        ListenerHandle toDetach = handle != null ? handle : pendingDetachHandle;
        if (toDetach != null) {
            pendingDetachHandle = toDetach;
            if (toDetach.detachListener()) {
                pendingDetachHandle = null;
            }
        }
    }

    private ListenerHandle createDefaultBridge(Session session) throws ReflectiveOperationException {
        return new Bridge(this, session);
    }

    static boolean containsDisplay(int[] ids, int displayId) {
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == displayId) return true;
        }
        return false;
    }

    private static int indexOfInt(int[] ids, int target) {
        for (int i = 0; i < ids.length; i++) {
            if (ids[i] == target) return i;
        }
        return -1;
    }

    static long packDisplayKind(int displayId, int kind) {
        return (((long) displayId) << 32) | (kind & 0xffffffffL);
    }

    static int unpackDisplay(long packed) {
        return (int) (packed >>> 32);
    }

    static int unpackKind(long packed) {
        return (int) packed;
    }

    private static int indexOfPackedDisplay(long[] entries, int count, int displayId) {
        for (int i = 0; i < count; i++) {
            if (unpackDisplay(entries[i]) == displayId) return i;
        }
        return -1;
    }

    private static boolean samePackedEntries(long[] current, long[] incoming, int count) {
        if (current.length != count) return false;
        for (int i = 0; i < count; i++) {
            long target = incoming[i];
            if (current[i] == target) continue;
            boolean found = false;
            for (int j = 0; j < count; j++) {
                if (current[j] == target) {
                    found = true;
                    break;
                }
            }
            if (!found) return false;
        }
        return true;
    }

    /**
     * Per-registration state container. Each registration allocates a fresh {@code Session}; once
     * deactivated on {@link #unregister()}, stale callbacks targeting this session either return
     * immediately or write only to this unreachable dead instance.
     *
     * <p>Initial snapshot state ({@code fromCallback == false}) and live callback state
     * ({@code fromCallback == true}) live in structurally separate fields. Live callbacks write
     * {@code live*} before publishing {@code liveStatePublished = true} (monotone {@code false ->
     * true}); once published, readers consult only {@code live*}. An in-flight initial snapshot
     * preempted after checking {@code liveStatePublished} can write only to {@code initial*} and
     * can never overwrite live state, with zero locks and zero per-callback allocations on hot
     * paths.
     */
    static final class Session {
        final long generation;
        private volatile boolean active = true;
        private volatile boolean liveStatePublished;

        // Live callback channel (written only by fromCallback == true, or cleared on untrack/deactivate).
        private volatile long liveSingleProtected;
        private volatile long[] liveMultiProtected = EMPTY_LONGS;

        // Initial snapshot channel (written only by fromCallback == false, or cleared on untrack/deactivate).
        private volatile long initialSingleProtected;
        private volatile long[] initialMultiProtected = EMPTY_LONGS;

        Session(long generation) {
            this.generation = generation;
        }

        boolean isActive() {
            return active;
        }

        boolean hasCallbackReceived() {
            return liveStatePublished;
        }

        void deactivate() {
            active = false;
            clearAll();
        }

        void clearAll() {
            if (liveSingleProtected != 0L) liveSingleProtected = 0L;
            if (liveMultiProtected.length != 0) liveMultiProtected = EMPTY_LONGS;
            if (initialSingleProtected != 0L) initialSingleProtected = 0L;
            if (initialMultiProtected.length != 0) initialMultiProtected = EMPTY_LONGS;
        }

        void clearDisplay(int displayId) {
            clearLiveDisplay(displayId);
            clearInitialDisplay(displayId);
        }

        private void clearLiveDisplay(int displayId) {
            long[] multi = liveMultiProtected;
            if (multi.length > 0) {
                int idx = indexOfPackedDisplay(multi, multi.length, displayId);
                if (idx >= 0) {
                    if (multi.length <= 1) {
                        liveSingleProtected = 0L;
                        liveMultiProtected = EMPTY_LONGS;
                    } else if (multi.length == 2) {
                        liveSingleProtected = multi[idx == 0 ? 1 : 0];
                        liveMultiProtected = EMPTY_LONGS;
                    } else {
                        long[] next = new long[multi.length - 1];
                        System.arraycopy(multi, 0, next, 0, idx);
                        System.arraycopy(multi, idx + 1, next, idx, multi.length - idx - 1);
                        liveMultiProtected = next;
                    }
                }
                return;
            }
            long single = liveSingleProtected;
            if (single != 0L && unpackDisplay(single) == displayId) {
                liveSingleProtected = 0L;
            }
        }

        private void clearInitialDisplay(int displayId) {
            long[] multi = initialMultiProtected;
            if (multi.length > 0) {
                int idx = indexOfPackedDisplay(multi, multi.length, displayId);
                if (idx >= 0) {
                    if (multi.length <= 1) {
                        initialSingleProtected = 0L;
                        initialMultiProtected = EMPTY_LONGS;
                    } else if (multi.length == 2) {
                        initialSingleProtected = multi[idx == 0 ? 1 : 0];
                        initialMultiProtected = EMPTY_LONGS;
                    } else {
                        long[] next = new long[multi.length - 1];
                        System.arraycopy(multi, 0, next, 0, idx);
                        System.arraycopy(multi, idx + 1, next, idx, multi.length - idx - 1);
                        initialMultiProtected = next;
                    }
                }
                return;
            }
            long single = initialSingleProtected;
            if (single != 0L && unpackDisplay(single) == displayId) {
                initialSingleProtected = 0L;
            }
        }

        int protectionKind(int displayId) {
            if (!active) return SecureWindowPolicy.KIND_NONE;
            long[] multi;
            long single;
            if (liveStatePublished) {
                multi = liveMultiProtected;
                if (multi.length > 0) return findInMulti(multi, displayId);
                single = liveSingleProtected;
            } else {
                multi = initialMultiProtected;
                if (multi.length > 0) return findInMulti(multi, displayId);
                single = initialSingleProtected;
            }
            return single != 0L && unpackDisplay(single) == displayId
                    ? unpackKind(single)
                    : SecureWindowPolicy.KIND_NONE;
        }

        private static int findInMulti(long[] multi, int displayId) {
            for (int i = 0; i < multi.length; i++) {
                long entry = multi[i];
                if (unpackDisplay(entry) == displayId) {
                    return unpackKind(entry);
                }
            }
            return SecureWindowPolicy.KIND_NONE;
        }

        void publishEmpty(boolean fromCallback) {
            if (!active) return;
            if (fromCallback) {
                if (liveSingleProtected != 0L) liveSingleProtected = 0L;
                if (liveMultiProtected.length != 0) liveMultiProtected = EMPTY_LONGS;
                if (!liveStatePublished) liveStatePublished = true;
                if (!active) clearAll();
                return;
            }
            if (liveStatePublished) return;
            writeInitialEmpty();
        }

        void writeInitialEmpty() {
            if (!active) return;
            if (initialSingleProtected != 0L) initialSingleProtected = 0L;
            if (initialMultiProtected.length != 0) initialMultiProtected = EMPTY_LONGS;
            if (!active) clearAll();
        }

        void publishSingle(int displayId, int kind, boolean fromCallback) {
            if (!active) return;
            if (fromCallback) {
                long packed = packDisplayKind(displayId, kind);
                if (liveSingleProtected != packed) liveSingleProtected = packed;
                if (liveMultiProtected.length != 0) liveMultiProtected = EMPTY_LONGS;
                if (!liveStatePublished) liveStatePublished = true;
                if (!active) clearAll();
                return;
            }
            if (liveStatePublished) return;
            writeInitialSingle(displayId, kind);
        }

        void writeInitialSingle(int displayId, int kind) {
            if (!active) return;
            long packed = packDisplayKind(displayId, kind);
            if (initialSingleProtected != packed) initialSingleProtected = packed;
            if (initialMultiProtected.length != 0) initialMultiProtected = EMPTY_LONGS;
            if (!active) clearAll();
        }

        void publishMulti(long[] entries, int count, boolean fromCallback) {
            if (!active) return;
            if (count <= 0) {
                publishEmpty(fromCallback);
                return;
            }
            if (count == 1) {
                publishSingle(unpackDisplay(entries[0]), unpackKind(entries[0]), fromCallback);
                return;
            }
            if (fromCallback) {
                long[] current = liveMultiProtected;
                if (!samePackedEntries(current, entries, count)) {
                    long[] published = new long[count];
                    System.arraycopy(entries, 0, published, 0, count);
                    liveMultiProtected = published;
                }
                if (!liveStatePublished) liveStatePublished = true;
                if (!active) clearAll();
                return;
            }
            if (liveStatePublished) return;
            writeInitialMulti(entries, count);
        }

        void writeInitialMulti(long[] entries, int count) {
            if (!active) return;
            if (count <= 0) {
                writeInitialEmpty();
                return;
            }
            if (count == 1) {
                writeInitialSingle(unpackDisplay(entries[0]), unpackKind(entries[0]));
                return;
            }
            long[] current = initialMultiProtected;
            if (!samePackedEntries(current, entries, count)) {
                long[] published = new long[count];
                System.arraycopy(entries, 0, published, 0, count);
                initialMultiProtected = published;
            }
            if (!active) clearAll();
        }
    }

    /**
     * Cached reflective metadata for {@code WindowInfosListener} and {@code InputWindowHandle},
     * initialized once per process so repeated register/unregister cycles do zero reflection lookup.
     */
    private static final class BridgeReflection {
        private static volatile BridgeReflection cached;

        final Field displayIdField;
        final Field inputConfigField;
        final Field layoutParamsFlagsField;
        final Field layoutParamsTypeField;
        final Field alphaField;
        final Field frameField;
        final int notVisibleFlag;
        final int sensitiveForPrivacyFlag;
        final Method registerMethod;
        final Method unregisterMethod;

        private BridgeReflection() throws ReflectiveOperationException {
            Class<?> handleClass = InputWindowHandle.class;
            displayIdField = requiredField(handleClass, "displayId");
            inputConfigField = requiredField(handleClass, "inputConfig");
            layoutParamsFlagsField = requiredField(handleClass, "layoutParamsFlags");
            layoutParamsTypeField = requiredField(handleClass, "layoutParamsType");
            alphaField = optionalField(handleClass, "alpha");
            frameField = optionalField(handleClass, "frame");
            notVisibleFlag = optionalInputConfigFlag("NOT_VISIBLE", 0x2);
            sensitiveForPrivacyFlag = optionalInputConfigFlag("SENSITIVE_FOR_PRIVACY", 0);
            registerMethod = WindowInfosListener.class.getMethod("register");
            unregisterMethod = WindowInfosListener.class.getMethod("unregister");
        }

        static BridgeReflection get() throws ReflectiveOperationException {
            BridgeReflection instance = cached;
            if (instance != null) return instance;
            synchronized (BridgeReflection.class) {
                instance = cached;
                if (instance == null) {
                    instance = new BridgeReflection();
                    cached = instance;
                }
                return instance;
            }
        }

        private static Field requiredField(Class<?> type, String name) throws NoSuchFieldException {
            Field field = type.getField(name);
            field.setAccessible(true);
            return field;
        }

        private static Field optionalField(Class<?> type, String name) {
            try {
                Field field = type.getField(name);
                field.setAccessible(true);
                return field;
            } catch (NoSuchFieldException | SecurityException unavailable) {
                return null;
            }
        }

        private static int optionalInputConfigFlag(String name, int fallback) {
            try {
                Class<?> inputConfigClass = Class.forName("android.os.InputConfig");
                Field field = inputConfigClass.getField(name);
                field.setAccessible(true);
                return field.getInt(null);
            } catch (Exception | LinkageError unavailable) {
                return fallback;
            }
        }
    }

    /**
     * Separate class so API < 33 devices never load {@code android.window.WindowInfosListener}.
     *
     * <p>IMPORTANT: Never declare methods named {@code register} or {@code unregister} on this
     * subclass. Real AOSP {@code WindowInfosListener} defines {@code public void/Pair register()}
     * and {@code public void unregister()}, so reflective {@code Method.invoke(this)} performs
     * virtual dispatch and would infinitely recurse if shadowed.
     */
    static final class Bridge extends WindowInfosListener implements ListenerHandle {
        private final LiveSecureWindowWatcher owner;
        private final Session session;
        private final BridgeReflection reflection;
        private boolean detached;

        Bridge(LiveSecureWindowWatcher owner, Session session) throws ReflectiveOperationException {
            this.owner = owner;
            this.session = session;
            this.reflection = BridgeReflection.get();
        }

        @Override
        public void attachListener() throws ReflectiveOperationException {
            Object initial;
            try {
                initial = reflection.registerMethod.invoke(this);
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof Error error) throw error;
                throw e;
            }
            if (initial != null) {
                try {
                    InputWindowHandle[] handles = extractInitialHandles(initial);
                    if (handles != null && handles.length > 0) {
                        applyWindowHandles(handles, false);
                    }
                } catch (Exception | LinkageError ignored) {
                    // Registration already succeeded; keep handle active so unregister() detaches it.
                }
            }
        }

        @Override
        public synchronized boolean detachListener() {
            if (detached) return true;
            try {
                reflection.unregisterMethod.invoke(this);
                detached = true;
                return true;
            } catch (InvocationTargetException e) {
                Throwable cause = e.getCause();
                if (cause instanceof Error error) throw error;
                owner.logger.warn("WindowInfosListener unregister failed", cause != null ? cause : e);
                return false;
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                owner.logger.warn("WindowInfosListener unregister failed", e);
                return false;
            }
        }

        @Override
        public void onWindowInfosChanged(InputWindowHandle[] windowHandles, DisplayInfo[] displayInfos) {
            applyWindowHandles(windowHandles, true);
        }

        void applyWindowHandles(InputWindowHandle[] windowHandles, boolean fromCallback) {
            if (!session.isActive()) return;
            if (!fromCallback && session.hasCallbackReceived()) return;
            int[] tracked = owner.trackedDisplayIds();
            if (windowHandles == null || windowHandles.length == 0 || tracked.length == 0) {
                session.publishEmpty(fromCallback);
                return;
            }
            // Fast path: skip all Display #0 and untracked handles with zero locks and zero
            // allocations in the 0/1-protected-display steady state.
            int firstDisplay = 0;
            int firstKind = SecureWindowPolicy.KIND_NONE;
            long[] multi = null;
            int multiCount = 0;
            for (int i = 0; i < windowHandles.length; i++) {
                InputWindowHandle handle = windowHandles[i];
                if (handle == null) continue;
                try {
                    int displayId = reflection.displayIdField.getInt(handle);
                    if (displayId <= 0 || !containsDisplay(tracked, displayId)) continue;
                    int inputConfig = reflection.inputConfigField.getInt(handle);
                    int lpFlags = reflection.layoutParamsFlagsField.getInt(handle);
                    int lpType = reflection.layoutParamsTypeField.getInt(handle);
                    float alpha = reflection.alphaField != null
                            ? reflection.alphaField.getFloat(handle) : 1f;
                    int width = 1;
                    int height = 1;
                    if (reflection.frameField != null) {
                        Object rawFrame = reflection.frameField.get(handle);
                        if (rawFrame instanceof Rect rect) {
                            width = rect.width();
                            height = rect.height();
                        }
                    }
                    int kind = SecureWindowPolicy.classifyWindow(
                            displayId, inputConfig, lpFlags, lpType, alpha, width, height,
                            reflection.notVisibleFlag, reflection.sensitiveForPrivacyFlag);
                    if (kind == SecureWindowPolicy.KIND_NONE) continue;
                    if (multi == null) {
                        if (firstDisplay == 0 || firstDisplay == displayId) {
                            firstDisplay = displayId;
                            firstKind = SecureWindowPolicy.mergeKind(firstKind, kind);
                        } else {
                            multi = new long[Math.max(4, Math.min(tracked.length, 8))];
                            multi[0] = packDisplayKind(firstDisplay, firstKind);
                            multi[1] = packDisplayKind(displayId, kind);
                            multiCount = 2;
                        }
                    } else {
                        int idx = indexOfPackedDisplay(multi, multiCount, displayId);
                        if (idx >= 0) {
                            int merged = SecureWindowPolicy.mergeKind(unpackKind(multi[idx]), kind);
                            multi[idx] = packDisplayKind(displayId, merged);
                        } else {
                            if (multiCount == multi.length) {
                                multi = Arrays.copyOf(multi, multi.length * 2);
                            }
                            multi[multiCount++] = packDisplayKind(displayId, kind);
                        }
                    }
                } catch (Exception | LinkageError ignored) {
                    // Ignore malformed single handle without aborting remaining handles.
                }
            }
            if (multi != null) {
                session.publishMulti(multi, multiCount, fromCallback);
            } else if (firstDisplay != 0) {
                session.publishSingle(firstDisplay, firstKind, fromCallback);
            } else {
                session.publishEmpty(fromCallback);
            }
        }

        private static InputWindowHandle[] extractInitialHandles(Object initial) {
            if (initial instanceof InputWindowHandle[] handles) {
                return handles;
            }
            if (initial instanceof Pair<?, ?> pair && pair.first instanceof InputWindowHandle[] handles) {
                return handles;
            }
            return null;
        }
    }
}
