package cn.paperfly.workbench;

import android.content.ComponentName;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class LiveTaskCompatTest {
    @Test public void readsAndMovesAndroid11StackUsingItsLeafOwner() throws Exception {
        StackInfo stack = new StackInfo();
        LegacyManager manager = new LegacyManager(stack);
        LiveTaskCompat compat = new LiveTaskCompat(manager, 30);

        LiveTaskCompat.Root root = compat.roots(true).get(0);
        assertEquals(7, root.id);
        assertEquals(3, root.displayId);
        assertEquals(10, root.userId);
        assertTrue(root.visible);
        assertTrue(root.focused);
        assertSame(stack.stackToken, root.token);
        assertArrayEquals(new int[]{7}, root.children());
        assertEquals(1, root.activityType());
        assertEquals(1, root.windowingMode());

        stack.taskIds[0] = 11;
        assertArrayEquals(new int[]{7}, root.children());
        assertEquals(1, compat.rootsOnDisplay(3).size());
        assertTrue(compat.rootsOnDisplay(0).isEmpty());
        compat.moveRootToDisplay(root, 0);
        assertEquals(7, manager.moved);
        assertEquals(0, manager.destination);
    }

    @Test public void doesNotAssignMixedUserStackToForegroundUser() throws Exception {
        StackInfo stack = new StackInfo();
        stack.taskIds = new int[]{7, 8};
        stack.taskUserIds = new int[]{0, 10};
        assertEquals(-1, new LiveTaskCompat(new LegacyManager(stack), 30).roots().get(0).userId);
        stack.taskUserIds = new int[]{0};
        assertEquals(-1, new LiveTaskCompat(new LegacyManager(stack), 30).roots().get(0).userId);
    }

    @Test public void focusedStackMustMatchTheLiveToken() throws Exception {
        StackInfo stack = new StackInfo();
        LegacyManager manager = new LegacyManager(stack);
        manager.focused = new StackInfo();
        LiveTaskCompat compat = new LiveTaskCompat(manager, 30);
        assertFalse(compat.roots(true).get(0).focused);
        manager.focused.stackToken = stack.stackToken;
        assertTrue(compat.roots(true).get(0).focused);
    }

    @Test public void olderFocusSkipsDisplaysWithoutAnEligibleTask() throws Exception {
        LegacyManager manager = new LegacyManager(new StackInfo());
        new LiveTaskCompat(manager, 30).focusDisplay(0, 23, 10);
        assertEquals(-1, manager.requestedFocus);
    }

    @Test public void usesModernRootTaskAndDisplayFocusMethods() throws Exception {
        ModernManager manager = new ModernManager();
        LiveTaskCompat compat = new LiveTaskCompat(manager, 34);
        LiveTaskCompat.Root root = compat.roots(true).get(0);
        assertEquals(19, root.id);
        assertEquals(12, root.userId);
        assertTrue(root.focused);
        assertSame(manager.root.token, compat.focusedRoot().token);
        compat.moveRootToDisplay(root, 0);
        assertEquals(19, manager.moved);
        assertEquals(0, manager.destination);
        assertEquals(1, compat.rootsOnDisplay(5).size());
        assertTrue(compat.rootsOnDisplay(0).isEmpty());
        compat.focusDisplay(5, -1, 12);
        assertEquals(5, manager.requestedDisplay);
    }

    @Test public void runningTasksEnumeratesAndroid11MultiTaskStackAndUsers() throws Exception {
        StackInfo stack = new StackInfo();
        stack.taskIds = new int[]{7, 8};
        stack.taskNames = new String[]{"com.example.a/.Main", "com.example.b/com.example.b.Home"};
        stack.taskUserIds = new int[]{0, 999};
        LiveTaskCompat compat = new LiveTaskCompat(new LegacyManager(stack), 30);

        List<LiveTaskCompat.RunningTask> running = compat.runningTasks();
        assertEquals(2, running.size());
        assertEquals(0, running.get(0).userId);
        assertEquals("com.example.a", running.get(0).packageName);
        assertEquals(1, running.get(0).activityType);
        assertEquals(999, running.get(1).userId);
        assertEquals("com.example.b", running.get(1).packageName);
        assertEquals(1, running.get(1).activityType);
    }

    @Test public void runningTasksThrowsWhenAndroid11MetadataIsIncomplete() {
        StackInfo missingNames = new StackInfo();
        missingNames.taskIds = new int[]{7, 8};
        missingNames.taskNames = null;
        missingNames.taskUserIds = new int[]{0, 0};
        assertThrows(IllegalStateException.class,
                () -> new LiveTaskCompat(new LegacyManager(missingNames), 30).runningTasks());

        StackInfo mismatchedLength = new StackInfo();
        mismatchedLength.taskIds = new int[]{7, 8};
        mismatchedLength.taskNames = new String[]{"com.example.a/.Main"};
        mismatchedLength.taskUserIds = new int[]{0, 0};
        assertThrows(IllegalStateException.class,
                () -> new LiveTaskCompat(new LegacyManager(mismatchedLength), 30).runningTasks());

        StackInfo mixedUnknown = new StackInfo();
        mixedUnknown.taskIds = new int[]{7, 8};
        mixedUnknown.taskNames = new String[]{"com.example.a/.Main", "unknown"};
        mixedUnknown.taskUserIds = new int[]{0, 0};
        assertThrows(IllegalStateException.class,
                () -> new LiveTaskCompat(new LegacyManager(mixedUnknown), 30).runningTasks());

        StackInfo negativeUser = new StackInfo();
        negativeUser.taskIds = new int[]{7, 8};
        negativeUser.taskNames = new String[]{"com.example.a/.Main", "com.example.b/.Main"};
        negativeUser.taskUserIds = new int[]{0, -1};
        assertThrows(IllegalStateException.class,
                () -> new LiveTaskCompat(new LegacyManager(negativeUser), 30).runningTasks());
    }

    @Test public void readsAndMovesAndroid10StackWithoutStackToken() throws Exception {
        Api29StackInfo stack = new Api29StackInfo();
        Api29Manager manager = new Api29Manager(stack);
        LiveTaskCompat compat = new LiveTaskCompat(manager, 29);

        LiveTaskCompat.Root root = compat.roots(true).get(0);
        assertEquals("Android 10 exposes leaf taskId as Root.id", 17, root.id);
        assertEquals("Android 10 preserves stackId for stack operations", 2, root.stackId);
        assertEquals(4, root.displayId);
        assertEquals(0, root.userId);
        assertTrue(root.visible);
        assertTrue(root.focused);
        assertNull(root.token);
        assertArrayEquals(new int[]{17}, root.children());
        assertEquals(1, compat.rootsOnDisplay(4).size());
        assertTrue(compat.rootsOnDisplay(0).isEmpty());

        stack.taskNames = new String[]{"com.example.a/.Main"};
        List<LiveTaskCompat.RunningTask> running = compat.runningTasks();
        assertEquals(1, running.size());
        assertEquals(0, running.get(0).userId);
        assertEquals("com.example.a", running.get(0).packageName);

        compat.moveRootToDisplay(root, 0);
        assertEquals("moveStackToDisplay receives stackId, not taskId", 2, manager.moved);
        assertEquals(0, manager.destination);

        stack.taskNames = null;
        Api29StackInfo other = new Api29StackInfo();
        other.stackId = 3;
        manager.focused = other;
        assertFalse(compat.roots(true).get(0).focused);

    }

    public static class Api29Manager {
        final Api29StackInfo stack;
        Api29StackInfo focused;
        int moved, destination, requestedFocus = -1;
        Api29Manager(Api29StackInfo stack) { this.stack = focused = stack; }
        public List<Api29StackInfo> getAllStackInfos() { return List.of(stack); }
        public Api29StackInfo getFocusedStackInfo() { return focused; }
        public void moveStackToDisplay(int stackId, int displayId) { moved = stackId; destination = displayId; }
        public void setFocusedStack(int stackId) { requestedFocus = stackId; }
    }

    public static class Api29StackInfo {
        public int stackId = 2, displayId = 4, userId = 0;
        public int[] taskIds = {17}, taskUserIds = {0};
        public String[] taskNames;
        public boolean visible = true;
        public ComponentName topActivity;
        public final FakeConfiguration configuration = new FakeConfiguration();
    }

    public static class LegacyManager {
        final StackInfo stack;
        StackInfo focused;
        int moved, destination, requestedFocus = -1;
        LegacyManager(StackInfo stack) { this.stack = focused = stack; }
        public List<StackInfo> getAllStackInfos() { return List.of(stack); }
        public StackInfo getFocusedStackInfo() { return focused; }
        public void moveStackToDisplay(int stackId, int displayId) { moved = stackId; destination = displayId; }
        public void setFocusedStack(int stackId) { requestedFocus = stackId; }
    }

    public static class StackInfo {
        public int stackId = 7, displayId = 3, userId = 0;
        public int[] taskIds = {7}, taskUserIds = {10};
        public String[] taskNames;
        public boolean visible = true;
        public Object stackToken = new Object();
        public ComponentName topActivity;
        public final FakeConfiguration configuration = new FakeConfiguration();
    }

    public static class ModernManager {
        final RootTaskInfo root = new RootTaskInfo();
        int moved, destination, requestedDisplay = -1;
        public List<RootTaskInfo> getAllRootTaskInfos() { return List.of(root); }
        public List<RootTaskInfo> getAllRootTaskInfosOnDisplay(int displayId) {
            return root.displayId == displayId ? List.of(root) : List.of();
        }
        public RootTaskInfo getFocusedRootTaskInfo() { return root; }
        public void moveRootTaskToDisplay(int taskId, int displayId) { moved = taskId; destination = displayId; }
        public void focusTopTask(int displayId) { requestedDisplay = displayId; }
    }

    public static class RootTaskInfo {
        public int taskId = 19, displayId = 5, userId = 12;
        public int[] childTaskIds = {19};
        public boolean visible = true, isFocused = true;
        public final Object token = new Object();
        public ComponentName topActivity, baseActivity;
        public final FakeConfiguration configuration = new FakeConfiguration();
    }

    public static class FakeConfiguration {
        public final FakeWindowConfiguration windowConfiguration = new FakeWindowConfiguration();
    }

    public static class FakeWindowConfiguration {
        public int getActivityType() { return 1; }
        public int getWindowingMode() { return 1; }
    }
}
