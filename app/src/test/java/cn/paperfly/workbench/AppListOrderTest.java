package cn.paperfly.workbench;

import org.junit.Test;

import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AppListOrderTest {
    private final AppCatalog.Entry browser = app("浏览器", "browser", "Liu Lan Qi");
    private final AppCatalog.Entry notes = app("笔记", "notes", "Bi Ji");
    private final AppCatalog.Entry settings = app("设置", "settings", "She Zhi");
    private final List<AppCatalog.Entry> directory = List.of(settings, notes, browser);

    @Test public void everyLegacyModeUsesAlphabeticalPinyinOrder() {
        List<String> recent = List.of("browser/.Alias", "settings/.Main", "browser/.Main");
        assertEquals(List.of(notes, browser, settings),
                AppListOrder.sorted(directory, AppListOrder.Mode.RECENT, recent, Map.of()));
    }

    @Test public void recentWithoutHistoryAndNameUseThePinyinIndex() {
        assertEquals(List.of(notes, browser, settings),
                AppListOrder.sorted(directory, AppListOrder.Mode.RECENT, List.of(), Map.of()));
        assertEquals(List.of(notes, browser, settings),
                AppListOrder.sorted(directory, AppListOrder.Mode.NAME, List.of("browser/.Main"), Map.of()));
        assertTrue(browser.searchKey.contains("llq"));
        assertTrue(notes.searchKey.contains("biji"));
    }

    @Test public void installDatesDoNotChangeAlphabeticalOrder() {
        assertEquals(List.of(notes, browser, settings), AppListOrder.sorted(directory,
                AppListOrder.Mode.INSTALLED, List.of(), Map.of("notes", 12L, "settings", 19L)));
        assertEquals(List.of(notes, browser, settings), AppListOrder.sorted(directory,
                AppListOrder.Mode.INSTALLED, List.of(), Map.of("notes", 12L, "settings", 12L)));
    }

    private AppCatalog.Entry app(String name, String packageName, String romanized) {
        return new AppCatalog.Entry(name, packageName + "/.Main", packageName, romanized);
    }
}
