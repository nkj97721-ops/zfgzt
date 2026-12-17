package cn.paperfly.workbench;

import cn.paperfly.workbench.model.AppTarget;
import cn.paperfly.workbench.model.WorkspaceCard;
import cn.paperfly.workbench.model.WorkspaceDefinition;
import cn.paperfly.workbench.model.WorkspaceDraft;
import cn.paperfly.workbench.model.WorkspaceStyle;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class CloneAppTest {
    @Test public void cloneAndPrimaryHaveDistinctStableDefaultIdentities() {
        AppTarget primary = new AppTarget("com.tencent.mm/.ui.LauncherUI");
        AppTarget clone = new AppTarget("com.tencent.mm/.ui.LauncherUI", 128);

        assertEquals(0, primary.userId);
        assertEquals(128, clone.userId);
        assertEquals(primary.component, clone.component);
        assertNotEquals(primary.id, clone.id);
        assertNotEquals(primary.launchKey(), clone.launchKey());
        assertFalse(clone.additionalInstance());
        assertEquals(clone, new AppTarget(clone.id, clone.component, clone.userId));
    }

    @Test public void directoryDeduplicatesPerAndroidUserInsteadOfDroppingClones() {
        List<AppCatalog.Entry> entries = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        AppCatalog.Entry primary = entry(0, "微信", ".ui.LauncherUI");
        AppCatalog.Entry primaryAlias = entry(0, "微信", ".ui.AliasUI");
        AppCatalog.Entry clone = entry(128, "微信 · 分身", ".ui.LauncherUI");
        AppCatalog.Entry cloneAlias = entry(128, "微信 · 分身", ".ui.AliasUI");

        assertTrue(AppCatalog.appendDistinct(entries, seen, primary));
        assertFalse(AppCatalog.appendDistinct(entries, seen, primaryAlias));
        assertTrue(AppCatalog.appendDistinct(entries, seen, clone));
        assertFalse(AppCatalog.appendDistinct(entries, seen, cloneAlias));
        assertEquals(List.of(primary, clone), entries);
    }

    @Test public void primaryAndCloneCanShareCardsAndSurviveDraftReordering() {
        AppTarget primary = new AppTarget("com.tencent.mm/.ui.LauncherUI");
        AppTarget clone = new AppTarget("com.tencent.mm/.ui.LauncherUI", 128);
        WorkspaceCard pair = new WorkspaceCard("pair", Arrays.asList(primary, clone), clone.id);
        assertEquals(2, pair.apps.size());

        WorkspaceDraft draft = new WorkspaceDraft(new WorkspaceDefinition("current", "当前",
                Collections.emptyList(), WorkspaceStyle.DEFAULT));
        draft.add(primary);
        draft.add(clone);
        assertEquals(2, draft.targets().length);
        draft.orderVisible(Arrays.asList(clone.id, primary.id));
        assertEquals(clone.id, draft.snapshot().cards.get(0).apps.get(0).id);
        assertEquals(primary.id, draft.snapshot().cards.get(1).apps.get(0).id);
    }

    private AppCatalog.Entry entry(int userId, String label, String activity) {
        return new AppCatalog.Entry(label, "com.tencent.mm/" + activity,
                "com.tencent.mm", label, userId);
    }
}
