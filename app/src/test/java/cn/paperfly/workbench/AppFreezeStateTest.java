package cn.paperfly.workbench;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class AppFreezeStateTest {
    @Test public void normalPackageIsNotFrozen() {
        assertEquals(0, AppLaunchEntries.freezeState(true, false));
    }

    @Test public void pmDisableUserIsDetected() {
        assertEquals(1, AppLaunchEntries.freezeState(false, false));
    }

    @Test public void pmHideIsDetected() {
        assertEquals(2, AppLaunchEntries.freezeState(true, true));
    }

    @Test public void packageFrozenByBothMethodsIsDetected() {
        assertEquals(3, AppLaunchEntries.freezeState(false, true));
    }
}
