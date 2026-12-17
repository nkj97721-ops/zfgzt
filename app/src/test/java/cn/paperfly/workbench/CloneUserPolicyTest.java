package cn.paperfly.workbench;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CloneUserPolicyTest {
    @Test public void onlyNonOwnerUsersWithTheCloneFlagAreAccepted() {
        assertTrue(CloneUserPolicy.isClone(0, 128, 0x04000410));
        assertTrue(CloneUserPolicy.isClone(0, 129, 0x44000410));
        assertFalse(CloneUserPolicy.isClone(0, 0, 0x04000410));
        assertFalse(CloneUserPolicy.isClone(0, 10, 0x10));
        assertFalse(CloneUserPolicy.isClone(0, 11, 0));
        assertFalse(CloneUserPolicy.isClone(0, -1, 0x04000410));
    }

    @Test public void mainstreamRomCloneProfilesAreAccepted() {
        // Xiaomi HyperOS XSpace (verified on 25060RK16C: UserInfo{999:XSpace:801010}, profile.CLONE)
        assertTrue(CloneUserPolicy.isClone(0, 999, 0x00801010,
                "android.os.usertype.profile.CLONE", "XSpace", 0));
        // Xiaomi legacy MIUI XSpace without userType
        assertTrue(CloneUserPolicy.isClone(0, 999, 0x00800010,
                null, "XSpace", CloneUserPolicy.NO_PROFILE_GROUP_ID));
        // OPPO / OnePlus ColorOS MultiApp (verified on PKR110: UserInfo{999:MultiApp:4001010}, profile.CLONE)
        assertTrue(CloneUserPolicy.isClone(0, 999, 0x04001010,
                "android.os.usertype.profile.CLONE", "MultiApp", 0));
        // Older ColorOS / OriginOS dual-app profile on user 999 without clone flag or userType
        assertTrue(CloneUserPolicy.isClone(0, 999, 0x00001010,
                null, "MultiApp", 0));
        assertTrue(CloneUserPolicy.isClone(0, 999, 0x00001010,
                null, "DoubleApp", 0));
        assertTrue(CloneUserPolicy.isClone(0, 999, 0x00001010,
                "android.os.usertype.profile.DOUBLE_APP", "应用分身", 0));
        // Samsung One UI Dual Messenger
        assertTrue(CloneUserPolicy.isClone(0, 95, 0x20001010,
                "com.samsung.android.usertype.profile.DUALAPP", "DUAL_APP", 0));
        assertTrue(CloneUserPolicy.isClone(0, 95, 0x20001010,
                null, "DUAL_APP", 0));
        // Generic AOSP Android 12+ clone profile
        assertTrue(CloneUserPolicy.isClone(0, 10, 0x00001010,
                "android.os.usertype.profile.CLONE", "Clone", 0));
    }

    @Test public void nonCloneAndForeignProfilesRemainRejected() {
        // Work / managed profile
        assertFalse(CloneUserPolicy.isClone(0, 10, 0x00001030,
                "android.os.usertype.profile.MANAGED", "Work", 0));
        assertFalse(CloneUserPolicy.isClone(0, 999, 0x04001030,
                "android.os.usertype.profile.MANAGED", "XSpace", 0));
        // Android 15+ Private Space
        assertFalse(CloneUserPolicy.isClone(0, 11, 0x00001010,
                "android.os.usertype.profile.PRIVATE", "Private", 0));
        assertFalse(CloneUserPolicy.isClone(0, 999, 0x00001010,
                "android.os.usertype.profile.PRIVATE", "XSpace", 0));
        // Guest, restricted, disabled, secondary full user
        assertFalse(CloneUserPolicy.isClone(0, 11, 0x00000014,
                "android.os.usertype.full.GUEST", "Guest", CloneUserPolicy.NO_PROFILE_GROUP_ID));
        assertFalse(CloneUserPolicy.isClone(0, 12, 0x00000018,
                "android.os.usertype.full.RESTRICTED", "Kid", CloneUserPolicy.NO_PROFILE_GROUP_ID));
        assertFalse(CloneUserPolicy.isClone(0, 999, 0x00801050,
                "android.os.usertype.profile.CLONE", "XSpace", 0));
        assertFalse(CloneUserPolicy.isClone(0, 10, 0x00000410,
                "android.os.usertype.full.SECONDARY", "XSpace", CloneUserPolicy.NO_PROFILE_GROUP_ID));
        // Profile owned by a different parent user
        assertFalse(CloneUserPolicy.isClone(0, 999, 0x00801010,
                "android.os.usertype.profile.CLONE", "XSpace", 10));
    }

    @Test public void internalRomProfileNamesNormalizeToChineseCloneLabel() {
        assertEquals("分身", CloneUserPolicy.displayName("XSpace"));
        assertEquals("分身", CloneUserPolicy.displayName("MultiApp"));
        assertEquals("分身", CloneUserPolicy.displayName("DoubleApp"));
        assertEquals("分身", CloneUserPolicy.displayName("DUAL_APP"));
        assertEquals("分身", CloneUserPolicy.displayName("  "));
        assertEquals("分身", CloneUserPolicy.displayName(null));
        assertEquals("分身应用", CloneUserPolicy.displayName("分身应用"));
    }
}
