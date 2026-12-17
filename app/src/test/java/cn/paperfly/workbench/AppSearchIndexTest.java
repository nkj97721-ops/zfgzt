package cn.paperfly.workbench;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AppSearchIndexTest {
    @Test public void preparesCjkAsciiBoundariesBeforeTransliteration() {
        assertEquals("QQ 音乐 HD", AppSearchIndex.prepareForTransliteration("QQ音乐HD"));
        assertEquals("哔哩哔哩 HD", AppSearchIndex.prepareForTransliteration("哔哩哔哩HD"));
        assertEquals("OPPO 健康", AppSearchIndex.prepareForTransliteration("OPPO 健康"));
        assertEquals("WPS Office PC", AppSearchIndex.prepareForTransliteration("WPS Office PC"));
    }

    @Test public void matchesBilibiliByNicknamePinyinAndInitials() {
        AppCatalog.Entry bili = new AppCatalog.Entry(
                "哔哩哔哩", "tv.danmaku.bili/.MainActivityV2", "tv.danmaku.bili", "Bi Li Bi Li");
        assertTrue(AppSearchIndex.matches(bili.searchKey, "B站"));
        assertTrue(AppSearchIndex.matches(bili.searchKey, "b站"));
        assertTrue(AppSearchIndex.matches(bili.searchKey, "bzhan"));
        assertTrue(AppSearchIndex.matches(bili.searchKey, "哔哩哔哩"));
        assertTrue(AppSearchIndex.matches(bili.searchKey, "bilibili"));
        assertTrue(AppSearchIndex.matches(bili.searchKey, "bili bili"));
        assertTrue(AppSearchIndex.matches(bili.searchKey, "blbl"));
        assertFalse(AppSearchIndex.matches(bili.searchKey, "抖音"));
    }

    @Test public void stripsPunctuationInFullPinyinAndCloneInitials() {
        AppCatalog.Entry starRail = new AppCatalog.Entry(
                "崩坏：星穹铁道", "com.miHoYo.hkrpg/.Main", "com.miHoYo.hkrpg",
                "Beng Huai: Xing Qiong Tie Dao");
        assertTrue(AppSearchIndex.matches(starRail.searchKey, "benghuaixingqiong"));
        assertTrue(AppSearchIndex.matches(starRail.searchKey, "崩坏星穹"));
        assertTrue(AppSearchIndex.matches(starRail.searchKey, "bhxqtd"));
        assertTrue(AppSearchIndex.matches(starRail.searchKey, "星铁"));

        AppCatalog.Entry cloneWeChat = new AppCatalog.Entry(
                "微信 · 分身", "com.tencent.mm/.ui.LauncherUI", "com.tencent.mm",
                "Wei Xin · Fen Shen", 999);
        assertTrue(AppSearchIndex.matches(cloneWeChat.searchKey, "wxfs"));
        assertTrue(AppSearchIndex.matches(cloneWeChat.searchKey, "微信分身"));
        assertTrue(AppSearchIndex.matches(cloneWeChat.searchKey, "weixinfenshen"));
    }

    @Test public void supportsMixedAsciiAcronymsAndCommonPolyphones() {
        AppCatalog.Entry qqMusic = new AppCatalog.Entry(
                "QQ音乐HD", "com.tencent.qqmusicpad/.Main", "com.tencent.qqmusicpad",
                "QQ Yin Le HD");
        assertTrue(AppSearchIndex.matches(qqMusic.searchKey, "qqyy"));
        assertTrue(AppSearchIndex.matches(qqMusic.searchKey, "yinyue"));
        assertTrue(AppSearchIndex.matches(qqMusic.searchKey, "qqylhd"));
        assertTrue(AppSearchIndex.matches(qqMusic.searchKey, "qylh"));

        AppCatalog.Entry cloudMusic = new AppCatalog.Entry(
                "网易云音乐", "com.netease.cloudmusic/.Main", "com.netease.cloudmusic",
                "Wang Yi Yun Yin Le");
        assertTrue(AppSearchIndex.matches(cloudMusic.searchKey, "yinyue"));
        assertTrue(AppSearchIndex.matches(cloudMusic.searchKey, "wyy"));

        AppCatalog.Entry bank = new AppCatalog.Entry(
                "招商银行", "cmb.pb/.Main", "cmb.pb", "Zhao Shang Yin Xing");
        assertTrue(AppSearchIndex.matches(bank.searchKey, "yinhang"));
        assertTrue(AppSearchIndex.matches(bank.searchKey, "yh"));
    }

    @Test public void appendDistinctKeepsDistinctLabelsWithinSamePackage() {
        List<AppCatalog.Entry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        AppCatalog.Entry dialer = new AppCatalog.Entry(
                "拨号", "com.android.contacts/.DialtactsActivityAlias", "com.android.contacts", "Bo Hao");
        AppCatalog.Entry contacts = new AppCatalog.Entry(
                "联系人", "com.android.contacts/.PeopleActivityAlias", "com.android.contacts", "Lian Xi Ren");
        AppCatalog.Entry dialerAlias = new AppCatalog.Entry(
                "拨号", "com.android.contacts/.DialtactsActivityAlias2", "com.android.contacts", "Bo Hao");

        assertTrue(AppCatalog.appendDistinct(entries, seen, dialer));
        assertTrue(AppCatalog.appendDistinct(entries, seen, contacts));
        assertFalse(AppCatalog.appendDistinct(entries, seen, dialerAlias));
        assertEquals(List.of(dialer, contacts), entries);
    }

    @Test public void publicEntryAcceptsSystemReturnedEntriesAndRejectsNonExportedOrIncomplete() {
        assertTrue(AppLaunchEntries.isPublicEntry("tv.danmaku.bili", "tv.danmaku.bili.MainActivityV2", true, true));
        assertFalse(AppLaunchEntries.isPublicEntry("tv.danmaku.bili", "tv.danmaku.bili.MainActivityV2", true, false));
        assertFalse(AppLaunchEntries.isPublicEntry("tv.danmaku.bili", "tv.danmaku.bili.MainActivityV2", false, true));
        assertFalse(AppLaunchEntries.isPublicEntry(null, "tv.danmaku.bili.MainActivityV2", true, true));
        assertFalse(AppLaunchEntries.isPublicEntry("tv.danmaku.bili", null, true, true));
    }
}
