package cn.paperfly.workbench;

import org.junit.Test;

import static cn.paperfly.workbench.BridgeSource.NONE;
import static cn.paperfly.workbench.BridgeSource.ROOT;
import static cn.paperfly.workbench.BridgeSource.SHELL;
import static cn.paperfly.workbench.BridgeSource.SHIZUKU;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class BridgeSourceTest {
    @Test public void standaloneSourcesComeFromPrivilegedUids() {
        assertEquals(SHELL, BridgeSource.standalone(2000));
        assertEquals(ROOT, BridgeSource.standalone(0));
        assertEquals(NONE, BridgeSource.standalone(1000));
        assertEquals(NONE, BridgeSource.standalone(10000));
    }

    @Test public void pendingShizukuRequestReservesAnEmptyBridge() {
        assertTrue(NONE.allowsStandaloneAttach(SHELL, false));
        assertTrue(NONE.allowsStandaloneAttach(ROOT, false));
        assertFalse(NONE.allowsStandaloneAttach(SHIZUKU, false));
        assertFalse(NONE.allowsStandaloneAttach(NONE, false));
        assertFalse(NONE.allowsStandaloneAttach(SHELL, true));
        assertFalse(NONE.allowsStandaloneAttach(ROOT, true));
        assertTrue(NONE.allowsShizukuAttach(true));
        assertFalse(NONE.allowsShizukuAttach(false));
    }

    @Test public void activeSourceRejectsReplacementByEveryChannel() {
        for (BridgeSource current : new BridgeSource[]{SHELL, ROOT, SHIZUKU}) {
            assertFalse(current.allowsStandaloneAttach(SHELL, false));
            assertFalse(current.allowsStandaloneAttach(ROOT, false));
            assertFalse(current.allowsShizukuAttach(true));
        }
    }
}
