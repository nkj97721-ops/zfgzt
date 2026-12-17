package cn.paperfly.workbench;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AppLockPolicyTest {

    @Test
    public void recognizesKnownOemAppLockActivitiesAndIgnoresUnrelatedScreens() {
        assertTrue(AppLockPolicy.isAppLockActivity(
                "com.miui.securitycenter", "com.miui.applicationlock.AppLockActivity"));
        assertTrue(AppLockPolicy.isAppLockActivity(
                "com.miui.securitycenter", "com.miui.applicationlock.ConfirmAccessControl"));
        assertTrue(AppLockPolicy.isAppLockActivity(
                "com.oplus.safecenter", "com.oplus.safecenter.privacy.view.ExchangePasswordActivity"));
        assertTrue(AppLockPolicy.isAppLockActivity(
                "com.coloros.safecenter", "com.coloros.safecenter.privacy.view.AppLockActivity"));
        assertTrue(AppLockPolicy.isAppLockActivity(
                "com.iqoo.secure", "com.iqoo.secure.applock.ConfirmLockActivity"));
        assertTrue(AppLockPolicy.isAppLockActivity(
                "com.hihonor.systemmanager", "com.hihonor.systemmanager.applock.view.AppLockActivity"));

        assertFalse(AppLockPolicy.isAppLockActivity(
                "com.miui.securitycenter", "com.miui.permcenter.install.AdbInstallActivity"));
        assertFalse(AppLockPolicy.isAppLockActivity(
                "com.tencent.mm", "com.tencent.mm.ui.LauncherUI"));
        assertFalse(AppLockPolicy.isAppLockActivity(null, "AppLockActivity"));
        assertFalse(AppLockPolicy.isAppLockActivity("com.miui.securitycenter", ""));
    }

    @Test
    public void detectsXiaomiCloneAppLockInterceptOnVirtualDisplay() {
        AppLockPolicy.RootSnapshot host = new AppLockPolicy.RootSnapshot(
                439, 0, 0, true,
                "cn.paperfly.workbench", "cn.paperfly.workbench.StageActivity",
                "cn.paperfly.workbench", "cn.paperfly.workbench.StageActivity");
        AppLockPolicy.RootSnapshot lockOnVirtual = new AppLockPolicy.RootSnapshot(
                447, 197, 0, true,
                "com.miui.securitycenter", "com.miui.applicationlock.AppLockActivity",
                "com.miui.securitycenter", "com.miui.applicationlock.AppLockActivity");

        AppLockPolicy.Intercept intercept = AppLockPolicy.findIntercept(
                197, "com.tencent.mm", 999, 439, Arrays.asList(host, lockOnVirtual));

        assertNotNull(intercept);
        assertEquals(447, intercept.taskId);
        assertEquals(197, intercept.displayId);
        assertTrue(intercept.onTargetDisplay);
        assertEquals("com.miui.securitycenter/com.miui.applicationlock.AppLockActivity", intercept.component);
    }

    @Test
    public void detectsAppLockRedirectedDirectlyOntoPrimaryDisplay() {
        AppLockPolicy.RootSnapshot host = new AppLockPolicy.RootSnapshot(
                439, 0, 0, false,
                "cn.paperfly.workbench", "cn.paperfly.workbench.StageActivity",
                "cn.paperfly.workbench", "cn.paperfly.workbench.StageActivity");
        AppLockPolicy.RootSnapshot oppoLock = new AppLockPolicy.RootSnapshot(
                512, 0, 0, true,
                "com.oplus.safecenter", "com.oplus.safecenter.privacy.view.ExchangePasswordActivity",
                "com.oplus.safecenter", "com.oplus.safecenter.privacy.view.ExchangePasswordActivity");

        AppLockPolicy.Intercept intercept = AppLockPolicy.findIntercept(
                197, "com.tencent.mm", 0, 439, Arrays.asList(host, oppoLock));

        assertNotNull(intercept);
        assertEquals(512, intercept.taskId);
        assertEquals(0, intercept.displayId);
        assertFalse(intercept.onTargetDisplay);
    }

    @Test
    public void returnsNullWhenTargetAppAlreadyArrivedCleanly() {
        AppLockPolicy.RootSnapshot wechat = new AppLockPolicy.RootSnapshot(
                450, 197, 999, true,
                "com.tencent.mm", "com.tencent.mm.ui.LauncherUI",
                "com.tencent.mm", "com.tencent.mm.ui.LauncherUI");

        assertNull(AppLockPolicy.findIntercept(
                197, "com.tencent.mm", 999, 439, Collections.singletonList(wechat)));
    }

    @Test
    public void unlockWaitTracksLockUnlockCancelAndUserIsolation() {
        AppLockPolicy.RootSnapshot hostVisible = new AppLockPolicy.RootSnapshot(
                439, 0, 0, true,
                "cn.paperfly.workbench", "cn.paperfly.workbench.StageActivity",
                "cn.paperfly.workbench", "cn.paperfly.workbench.StageActivity");
        AppLockPolicy.RootSnapshot lockVisible = new AppLockPolicy.RootSnapshot(
                448, 0, 0, true,
                "com.miui.securitycenter", "com.miui.applicationlock.AppLockActivity",
                "com.miui.securitycenter", "com.miui.applicationlock.AppLockActivity");
        AppLockPolicy.RootSnapshot mainUserWechat = new AppLockPolicy.RootSnapshot(
                451, 0, 0, true,
                "com.tencent.mm", "com.tencent.mm.ui.LauncherUI",
                "com.tencent.mm", "com.tencent.mm.ui.LauncherUI");
        AppLockPolicy.RootSnapshot cloneWechat = new AppLockPolicy.RootSnapshot(
                452, 0, 999, true,
                "com.tencent.mm", "com.tencent.mm.ui.LauncherUI",
                "com.tencent.mm", "com.tencent.mm.ui.LauncherUI");

        // While lock screen is visible, keep waiting even if host is translucent underneath.
        assertEquals(AppLockPolicy.WaitState.STILL_WAITING,
                AppLockPolicy.evaluateUnlockWait("com.tencent.mm", 999, 439,
                        Arrays.asList(hostVisible, lockVisible), true, 5, 0, 2000L));

        // Main-user WeChat must not satisfy a clone-user (999) unlock wait.
        assertEquals(AppLockPolicy.WaitState.STILL_WAITING,
                AppLockPolicy.evaluateUnlockWait("com.tencent.mm", 999, 439,
                        Collections.singletonList(mainUserWechat), true, 0, 1, 2000L));

        // Clone-user WeChat visible on display 0 with lock gone -> UNLOCKED.
        assertEquals(AppLockPolicy.WaitState.UNLOCKED,
                AppLockPolicy.evaluateUnlockWait("com.tencent.mm", 999, 439,
                        Collections.singletonList(cloneWechat), true, 0, 0, 2500L));

        // During initial grace period before lock opens, host visibility does not cancel.
        assertEquals(AppLockPolicy.WaitState.STILL_WAITING,
                AppLockPolicy.evaluateUnlockWait("com.tencent.mm", 999, 439,
                        Collections.singletonList(hostVisible), false, 3, 0, 600L));

        // After seeing lock screen, 3 consecutive host polls with no lock/target -> CANCELLED.
        assertEquals(AppLockPolicy.WaitState.CANCELLED,
                AppLockPolicy.evaluateUnlockWait("com.tencent.mm", 999, 439,
                        Collections.singletonList(hostVisible), true,
                        AppLockPolicy.CANCEL_HOST_CONSECUTIVE_POLLS, 0, 3000L));

        // Timeout -> EXPIRED.
        assertEquals(AppLockPolicy.WaitState.EXPIRED,
                AppLockPolicy.evaluateUnlockWait("com.tencent.mm", 999, 439,
                        Collections.singletonList(lockVisible), true, 0, 0,
                        AppLockPolicy.UNLOCK_TIMEOUT_MS));
    }
}
