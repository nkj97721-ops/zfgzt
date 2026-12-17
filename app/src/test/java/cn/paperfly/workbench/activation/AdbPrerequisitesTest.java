package cn.paperfly.workbench.activation;

import org.junit.Test;
import static org.junit.Assert.*;

public final class AdbPrerequisitesTest {
    @Test public void honorDisabledAdbNeedsChargingSettingGuidance(){
        assertTrue(AdbPrerequisites.connectionHint("HONOR",0,1,-1).contains("仅充电"));
        assertTrue(AdbPrerequisites.connectionHint("HONOR",1,1,0).contains("仅充电"));
    }
    @Test public void missingVendorKeyDoesNotClaimItIsDisabled(){
        assertFalse(AdbPrerequisites.connectionHint("HONOR",1,1,-1).contains("仅充电"));
    }
    @Test public void otherDevicesDoNotRequireUsbDebuggingForWirelessConnection(){
        assertFalse(AdbPrerequisites.connectionHint("Google",0,1,0).contains("仅充电"));
        assertFalse(AdbPrerequisites.needsChargingGuide("vivo"));
    }
    @Test public void wirelessOffIsReportedBeforeDiscoveryFailure(){
        assertTrue(AdbPrerequisites.connectionHint("HONOR",1,0,1).contains("无线调试已关闭"));
    }
    @Test public void xiaomiNeedsSecuritySettingsGuidance(){
        assertTrue(AdbPrerequisites.needsXiaomiSecurityGuide("Xiaomi"));
        assertTrue(AdbPrerequisites.needsXiaomiSecurityGuide("Redmi"));
        assertTrue(AdbPrerequisites.needsXiaomiSecurityGuide("POCO"));
        assertFalse(AdbPrerequisites.needsXiaomiSecurityGuide("HONOR"));
        assertFalse(AdbPrerequisites.needsXiaomiSecurityGuide("samsung"));
        assertTrue(AdbPrerequisites.connectionHint("Xiaomi",1,1,-1).contains("USB 调试（安全设置）"));
    }
    @Test public void xiaomiUsersSeeSecureInputGuidanceBeforeActivation(){
        assertTrue(AdbPrerequisites.needsSecureInputGuide("Xiaomi"));
        assertTrue(AdbPrerequisites.needsSecureInputGuide("xiaomi"));
        assertTrue(AdbPrerequisites.needsSecureInputGuide("Redmi"));
        assertFalse(AdbPrerequisites.needsSecureInputGuide("HONOR"));
        assertFalse(AdbPrerequisites.needsSecureInputGuide("Google"));
    }
    @Test public void launchFailureHintDistinguishesRootAdbNonPrimaryUserAndMissingBinary(){
        String rootHint=AdbPrerequisites.launchFailureHint(41,"Use a standard ADB shell for this activation (uid=0)",true);
        assertNotNull(rootHint);
        assertTrue(rootHint.contains("UID 0"));
        assertTrue(rootHint.contains("Root 调试"));

        String nonShellHint=AdbPrerequisites.launchFailureHint(41,"Use a standard ADB shell for this activation (uid=1000)",true);
        assertNotNull(nonShellHint);
        assertFalse(nonShellHint.contains("UID 0"));
        assertTrue(nonShellHint.contains("UID 2000"));

        String secondaryUserHint=AdbPrerequisites.launchFailureHint(42,"OpenWorkbench is not installed",false);
        assertNotNull(secondaryUserHint);
        assertTrue(secondaryUserHint.contains("手机分身"));

        String missingApkHint=AdbPrerequisites.launchFailureHint(42,"OpenWorkbench is not installed",true);
        assertNotNull(missingApkHint);
        assertTrue(missingApkHint.contains("未找到纸飞工作台安装包"));

        String missingBinaryHint=AdbPrerequisites.launchFailureHint(43,"app_process is unavailable",true);
        assertNotNull(missingBinaryHint);
        assertTrue(missingBinaryHint.contains("app_process"));

        assertNull(AdbPrerequisites.launchFailureHint(1,"unexpected error",true));
    }
}
