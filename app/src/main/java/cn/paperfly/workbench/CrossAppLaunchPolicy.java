package cn.paperfly.workbench;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Pure decision policy for cross-app launches between helper-owned virtual displays. */
final class CrossAppLaunchPolicy {
    private CrossAppLaunchPolicy() {}

    static final class WindowSnapshot {
        final String windowId;
        final int displayId;
        final String packageName;
        final int userId;
        final int taskId;
        final Object taskToken;
        final boolean active;
        final boolean additionalInstance;

        WindowSnapshot(String windowId, int displayId, String packageName, int userId,
                       int taskId, Object taskToken, boolean active, boolean additionalInstance) {
            this.windowId = windowId;
            this.displayId = displayId;
            this.packageName = packageName;
            this.userId = userId;
            this.taskId = taskId;
            this.taskToken = taskToken;
            this.active = active;
            this.additionalInstance = additionalInstance;
        }
    }

    static final class RootSnapshot {
        final int taskId;
        final int displayId;
        final int userId;
        final boolean visible;
        final String basePackageName;
        final String topPackageName;
        final Object token;
        final boolean isolated;

        RootSnapshot(int taskId, int displayId, int userId, boolean visible,
                     String basePackageName, String topPackageName, Object token, boolean isolated) {
            this.taskId = taskId;
            this.displayId = displayId;
            this.userId = userId;
            this.visible = visible;
            this.basePackageName = basePackageName;
            this.topPackageName = topPackageName;
            this.token = token;
            this.isolated = isolated;
        }
    }

    static final class HandoffPlan {
        final String targetWindowId;
        final int targetDisplayId;
        final int sourceDisplayId;
        final int taskId;
        final Object taskToken;
        final boolean targetWasPaused;

        HandoffPlan(String targetWindowId, int targetDisplayId, int sourceDisplayId,
                    int taskId, Object taskToken, boolean targetWasPaused) {
            this.targetWindowId = targetWindowId;
            this.targetDisplayId = targetDisplayId;
            this.sourceDisplayId = sourceDisplayId;
            this.taskId = taskId;
            this.taskToken = taskToken;
            this.targetWasPaused = targetWasPaused;
        }
    }

    /**
     * Never move a shared container, wrong display/user, Home, or PiP task.
     * On virtual displays, a standalone leaf root may report either empty children or itself.
     */
    static boolean isIsolatedOnDisplay(int taskId, int actualDisplayId, int expectedDisplayId,
                                       int actualUserId, int expectedUserId,
                                       int activityType, int windowingMode, int[] children) {
        if (taskId < 0 || actualDisplayId != expectedDisplayId || actualUserId != expectedUserId
                || expectedUserId < 0 || activityType != 1 || windowingMode != 1) {
            return false;
        }
        return children == null || children.length == 0
                || (children.length == 1 && children[0] == taskId);
    }

    /**
     * Detects when an owned source display has a visible standalone root task belonging to
     * another application window already open in this stage session.
     */
    static HandoffPlan findCrossAppHandoff(int sourceDisplayId,
                                           List<WindowSnapshot> windows,
                                           List<RootSnapshot> roots) {
        return findCrossAppHandoff(sourceDisplayId, windows, roots, true);
    }

    static HandoffPlan findCrossAppHandoff(int sourceDisplayId,
                                           List<WindowSnapshot> windows,
                                           List<RootSnapshot> roots,
                                           boolean requireToken) {
        if (sourceDisplayId <= 0 || windows == null || windows.size() < 2 || roots == null || roots.isEmpty()) {
            return null;
        }
        WindowSnapshot source = null;
        for (WindowSnapshot window : windows) {
            if (window != null && window.displayId == sourceDisplayId) {
                source = window;
                break;
            }
        }
        if (source == null || source.packageName == null) return null;

        Set<Integer> populatedDisplays = new HashSet<>();
        for (RootSnapshot root : roots) {
            if (root != null && root.displayId > 0) populatedDisplays.add(root.displayId);
        }

        for (RootSnapshot root : roots) {
            if (root == null || root.displayId != sourceDisplayId
                    || !root.isolated || (requireToken && root.token == null) || root.basePackageName == null) {
                continue;
            }
            // Never split an activity embedded in the source app's own task stack,
            // nor move another task owned by the same app and user.
            if (root.taskId == source.taskId) continue;
            if (root.userId == source.userId && source.packageName.equals(root.basePackageName)) continue;

            WindowSnapshot target = matchTargetWindow(sourceDisplayId, root, windows, populatedDisplays, requireToken);
            // Active targets must be visible on the source display; paused rail targets can arrive
            // on the source display while still carrying setHidden(true) from rail pause.
            if (target != null && (root.visible || !target.active)) {
                return new HandoffPlan(target.windowId, target.displayId, sourceDisplayId,
                        root.taskId, root.token, !target.active);
            }
        }
        return null;
    }

    /**
     * Fallback for rail resume: if the target window's display has no root tasks because another
     * owned display (or display 0 for an exact verified task identity) pulled its task away, locate
     * that displaced standalone root task so it can be moved back before resuming visibility.
     */
    static RootSnapshot findDisplacedTask(WindowSnapshot target,
                                          List<WindowSnapshot> windows,
                                          List<RootSnapshot> roots) {
        return findDisplacedTask(target, windows, roots, true);
    }

    static RootSnapshot findDisplacedTask(WindowSnapshot target,
                                          List<WindowSnapshot> windows,
                                          List<RootSnapshot> roots,
                                          boolean requireToken) {
        if (target == null || target.displayId <= 0 || target.packageName == null
                || windows == null || roots == null || roots.isEmpty()) {
            return null;
        }
        for (RootSnapshot root : roots) {
            if (root != null && root.displayId == target.displayId) {
                return null;
            }
        }
        // 1. Exact verified task identity (safe from any owned display or physical display 0).
        if (target.taskId >= 0 && (!requireToken || target.taskToken != null)) {
            for (RootSnapshot root : roots) {
                if (root == null || root.displayId == target.displayId || !root.isolated
                        || (requireToken && root.token == null) || root.basePackageName == null) {
                    continue;
                }
                if (root.taskId == target.taskId
                        && (!requireToken || Objects.equals(target.taskToken, root.token))
                        && root.userId == target.userId
                        && target.packageName.equals(root.basePackageName)
                        && (root.displayId == 0 || findWindowByDisplay(windows, root.displayId) != null)) {
                    return root;
                }
            }
        }
        // 2. Fallback: a unique standalone task for this package+user currently sitting on another
        // owned workbench display (not that display's own task).
        RootSnapshot unique = null;
        for (RootSnapshot root : roots) {
            if (root == null || root.displayId <= 0 || root.displayId == target.displayId
                    || !root.isolated || (requireToken && root.token == null) || root.basePackageName == null) {
                continue;
            }
            WindowSnapshot host = findWindowByDisplay(windows, root.displayId);
            if (host == null || root.taskId == host.taskId) continue;
            if (root.userId != target.userId || !target.packageName.equals(root.basePackageName)) continue;
            if (unique != null) return null;
            unique = root;
        }
        return unique;
    }

    private static WindowSnapshot matchTargetWindow(int sourceDisplayId, RootSnapshot root,
                                                    List<WindowSnapshot> windows,
                                                    Set<Integer> populatedDisplays,
                                                    boolean requireToken) {
        // 1. Exact task identity match (handles multi-instance and moved paused rail tasks).
        for (WindowSnapshot window : windows) {
            if (window == null || window.displayId <= 0 || window.displayId == sourceDisplayId) continue;
            if (window.taskId >= 0 && window.taskId == root.taskId
                    && (!requireToken || (window.taskToken != null && window.taskToken.equals(root.token)))
                    && window.userId == root.userId
                    && root.basePackageName.equals(window.packageName)) {
                return window;
            }
        }

        // 2. Same package + user match.
        List<WindowSnapshot> samePackage = new ArrayList<>();
        List<WindowSnapshot> emptyDisplayCandidates = new ArrayList<>();
        for (WindowSnapshot window : windows) {
            if (window == null || window.displayId <= 0 || window.displayId == sourceDisplayId) continue;
            if (window.userId == root.userId && root.basePackageName.equals(window.packageName)) {
                samePackage.add(window);
                if (!populatedDisplays.contains(window.displayId)) {
                    emptyDisplayCandidates.add(window);
                }
            }
        }
        if (emptyDisplayCandidates.size() == 1) {
            return emptyDisplayCandidates.get(0);
        }
        if (samePackage.size() == 1 && !samePackage.get(0).additionalInstance) {
            return samePackage.get(0);
        }
        return null;
    }

    private static WindowSnapshot findWindowByDisplay(List<WindowSnapshot> windows, int displayId) {
        for (WindowSnapshot window : windows) {
            if (window != null && window.displayId == displayId) return window;
        }
        return null;
    }
}
