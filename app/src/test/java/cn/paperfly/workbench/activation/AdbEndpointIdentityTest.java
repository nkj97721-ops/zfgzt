package cn.paperfly.workbench.activation;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AdbEndpointIdentityTest {
    @Test public void matchingMajorAcceptsIntegerAndMinorVersions() {
        for (String api : new String[]{"36", "36.0", "36.1", " 36.10 "}) {
            assertTrue(api, AdbEndpointIdentity.local(true, "device", 36, "device", api));
        }
    }

    @Test public void honorCurrentAnnouncementIsAccepted(){
        assertTrue(AdbEndpointIdentity.local(true,"HES-W00",37,"HES-W00","37.0"));
    }
    @Test public void lenovoAnnouncementWithIncorrectHonorAddressIsRejected(){
        assertFalse(AdbEndpointIdentity.local(true,"HES-W00",37,"TB323FU","36"));
        assertFalse(AdbEndpointIdentity.local(true,"HES-W00",37,"TB323FU",null));
    }
    @Test public void sameModelWithRemoteAddressOrDifferentApiIsRejected(){
        assertFalse(AdbEndpointIdentity.local(false,"HES-W00",37,"HES-W00","37.1"));
        assertFalse(AdbEndpointIdentity.local(true,"HES-W00",37,"HES-W00","36.1"));
        assertFalse(AdbEndpointIdentity.local(true,"HES-W00",37,"other-model","37.1"));
    }
    @Test public void absentLegacyHintsStillRequireLocalAddress(){
        assertTrue(AdbEndpointIdentity.local(true,"HES-W00",37,null,null));
        assertTrue(AdbEndpointIdentity.local(true,"HES-W00",37,null," "));
        assertFalse(AdbEndpointIdentity.local(false,"HES-W00",37,null,null));
    }

    @Test public void malformedApiCannotTurnIntoMatchingVersion() {
        for (String api : new String[]{"invalid", "-37", "+37", "37e0", "37.", "37..1",
                "37.1.0", "37.x", "37. 1", "３７", "2147483648.1", "37.12345678901234"}) {
            assertFalse(api, AdbEndpointIdentity.local(true, "HES-W00", 37, "HES-W00", api));
        }
    }
}
