package cn.paperfly.workbench;

import org.junit.Test;
import static org.junit.Assert.*;

public class LiveFocusPolicyTest {
    @Test public void workbenchDisplaysShareOneInputTarget(){
        int ownFocus=1<<5;
        int otherFlags=(1<<1)|(1<<3)|(1<<8);
        assertEquals(otherFlags,LiveFocusPolicy.withSharedFocus(otherFlags|ownFocus,ownFocus));
        assertEquals(otherFlags,LiveFocusPolicy.withSharedFocus(otherFlags,ownFocus));
        assertEquals(0,LiveFocusPolicy.withSharedFocus(0,0));
    }

    @Test public void restoresTaskFocusabilityOnRedmiK80UltraWithAndroid17(){
        assertTrue(LiveFocusPolicy.restoreTaskFocusability("Xiaomi","dali",37));
        assertFalse(LiveFocusPolicy.restoreTaskFocusability("Xiaomi","dali",36));
        assertFalse(LiveFocusPolicy.restoreTaskFocusability("Xiaomi","violin",37));
        assertFalse(LiveFocusPolicy.restoreTaskFocusability("Honor","dali",37));
    }
}
