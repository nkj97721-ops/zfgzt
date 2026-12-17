package cn.paperfly.workbench;

import cn.paperfly.workbench.data.WorkspaceCodec;
import cn.paperfly.workbench.data.WorkspaceRepository;
import cn.paperfly.workbench.data.WorkspaceStorage;
import cn.paperfly.workbench.model.DockEntry;
import cn.paperfly.workbench.model.WorkspaceDefinition;
import cn.paperfly.workbench.model.WorkspaceLibrary;
import cn.paperfly.workbench.model.WorkspaceOptions;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.*;

public class DockFolderTest {
    @Test public void creatingEditingAndDissolvingMaintainFixedEntryOrder() {
        WorkspaceOptions options = WorkspaceOptions.DEFAULT.pin("a/.Main", true).pin("b/.Main", true).pin("c/.Main", true);
        WorkspaceOptions grouped = options.createDockFolder(" 创作 ", Arrays.asList("c/.Main", "a/.Main", "missing/.Main"));
        DockEntry folder = grouped.dockEntries.get(0);
        assertEquals("创作", folder.name);
        assertEquals(Arrays.asList("c/c.Main", "a/a.Main", "missing/missing.Main"), folder.members);
        assertEquals(Collections.singletonList("b/b.Main"), grouped.pinnedApps);
        assertEquals("app:b", grouped.dockEntries.get(1).id);
        assertEquals(4, grouped.dockAppCount());
        assertSame(grouped, grouped.pin("a/.Other", true));

        WorkspaceOptions edited = grouped.editDockFolder(folder.id, "阅读", Arrays.asList("missing/.Main", "b/.Main"));
        assertEquals(Arrays.asList("c/c.Main", "a/a.Main"), edited.pinnedApps);
        assertEquals(folder.id, edited.dockEntries.get(0).id);
        assertEquals("阅读", edited.dockEntries.get(0).name);
        assertEquals("app:c", edited.moveDockEntry(folder.id, 1).dockEntries.get(0).id);
        assertEquals(Arrays.asList("missing/missing.Main", "b/b.Main", "c/c.Main", "a/a.Main"),
                edited.dissolveDockFolder(folder.id).pinnedApps);
        assertEquals(3, options.dockAppCount());
    }

    @Test public void movingBetweenFoldersKeepsDestinationIdentityAndPrunesEmptyFolder() {
        WorkspaceOptions original = WorkspaceOptions.DEFAULT.createDockFolder("甲", Collections.singletonList("a/.Main"))
                .createDockFolder("乙", Collections.singletonList("b/.Main"));
        DockEntry source = original.dockLocation("a/.Other");
        DockEntry destination = original.dockLocation("b/.Main");
        WorkspaceOptions moved = original.moveToDockFolder(destination.id, "a/.Main");
        assertNull(moved.dockEntry(source.id));
        assertEquals(destination.id, moved.dockLocation("a/.Main").id);
        assertEquals(Arrays.asList("b/b.Main", "a/a.Main"), moved.dockEntries.get(0).members);
        WorkspaceOptions removed = moved.removeFromDockFolder(destination.id, "b/.Other")
                .removeFromDockFolder(destination.id, "a/.Main");
        assertNull(removed.dockEntry(destination.id));
        assertEquals(Arrays.asList("a/a.Main", "b/b.Main"), removed.pinnedApps);
    }

    @Test public void membersAndStandalonePinsShareOneLimitAndPackageIdentity() {
        WorkspaceOptions options = WorkspaceOptions.DEFAULT;
        for (int i = 0; i < WorkspaceOptions.MAX_DOCK_APPS; i++)
            options = options.pin("app" + i + "/.Main", true);
        WorkspaceOptions full = options.createDockFolder("项目", Arrays.asList("app0/.Main", "app1/.Main"));
        DockEntry folder = full.dockEntries.get(0);
        assertEquals(options.dockAppCount(), full.dockAppCount());
        assertThrows(IllegalArgumentException.class, () -> full.moveToDockFolder(folder.id, "extra/.Main"));
        assertThrows(IllegalArgumentException.class,
                () -> WorkspaceOptions.fromDockEntries(Arrays.asList(folder, DockEntry.app("app0/.Other")),
                        Collections.emptyList(), Collections.emptySet(), true, false));
    }

    @Test public void dockResolvesFolderMembersAndLeavesExtraInstancesIndependent() {
        WorkspaceOptions options = WorkspaceOptions.DEFAULT.createDockFolder("阅读", Arrays.asList("a/.Main", "missing/.Main"))
                .pin("x/.Main", true);
        List<DockModel.Entry> entries = DockModel.entries(options, Arrays.asList(new DockModel.Window(1, "a/.Main"),
                        new DockModel.Window(2, "a/.Main"), new DockModel.Window(3, "b/.Main")),
                Arrays.asList("a/.Main", "missing/.Main", "c/.Main", "d/.Main", "e/.Main", "f/.Main"));
        assertEquals(7, entries.size());
        DockModel.Entry folder = entries.get(0);
        assertEquals(options.dockEntries.get(0).id, folder.key);
        assertEquals(1, folder.children.get(0).id);
        assertEquals("app:a", folder.children.get(0).key);
        assertEquals(-1, folder.children.get(1).id);
        assertEquals("missing/missing.Main", folder.children.get(1).component);
        assertEquals("app:x", entries.get(1).key);
        assertEquals("window:2", entries.get(2).key);
        assertEquals("window:3", entries.get(3).key);
        assertEquals("app:c", entries.get(4).key);
        assertEquals("app:e", entries.get(6).key);
    }

    @Test public void primaryDockShortcutNeverBindsToACloneWindow() {
        WorkspaceOptions options = WorkspaceOptions.DEFAULT.pin("a/.Main", true);
        List<DockModel.Entry> cloneOnly = DockModel.entries(options,
                Collections.singletonList(new DockModel.Window(1, "a/.Main", 128)), Collections.emptyList());
        assertEquals(-1, cloneOnly.get(0).id);
        assertEquals("window:1", cloneOnly.get(1).key);

        List<DockModel.Entry> both = DockModel.entries(options, Arrays.asList(
                new DockModel.Window(1, "a/.Main", 128), new DockModel.Window(2, "a/.Main", 0)),
                Collections.emptyList());
        assertEquals(2, both.get(0).id);
        assertEquals("window:1", both.get(1).key);
    }

    @Test public void schemaNineMigrationPreservesBothListsAndRetriesAnUncommittedWrite() throws Exception {
        WorkspaceCodec codec = new WorkspaceCodec();
        WorkspaceDefinition existing = codec.migrateLegacy("[\"a/.Main\"]").current;
        WorkspaceDefinition current = existing.withOptions(existing.options.pin("b/.Main", true).pin("a/.Main", true).autoHide(true));
        WorkspaceDefinition saved = existing.named("saved", "原组合").withOptions(existing.options.pin("missing/.Main", true));
        JSONObject legacy = new JSONObject(codec.encode(new WorkspaceLibrary(current, Collections.singletonList(saved))));
        LegacyWorkspaceFixture.downgrade(legacy, 9);
        String source = legacy.toString();
        Disk disk = new Disk(source);
        disk.fail = true;
        WorkspaceRepository repo = new WorkspaceRepository(disk);
        assertThrows(IOException.class, repo::load);
        assertEquals(source, disk.value);
        disk.fail = false;
        WorkspaceLibrary migrated = repo.load();
        assertEquals(current.cards.get(0).id, migrated.current.cards.get(0).id);
        assertEquals("app:b", migrated.current.options.dockEntries.get(0).id);
        assertEquals(current.options.pinnedApps, migrated.current.options.pinnedApps);
        assertTrue(migrated.current.options.dockAutoHide);
        assertEquals("saved", migrated.saved.get(0).id);
        assertEquals(saved.options.pinnedApps, migrated.saved.get(0).options.pinnedApps);
        assertEquals(WorkspaceCodec.SCHEMA_VERSION, new JSONObject(disk.value).getInt("schemaVersion"));
    }

    @Test public void savedFolderSnapshotSurvivesEditsAndCorruptMembersPreserveSource() throws Exception {
        WorkspaceCodec codec = new WorkspaceCodec();
        WorkspaceDefinition existing = codec.migrateLegacy("[\"a/.Main\"]").current;
        WorkspaceOptions options = WorkspaceOptions.DEFAULT.createDockFolder("原名称", Arrays.asList("missing/.Main", "a/.Main"))
                .remember("a/.Main").minimized(existing.cards.get(0).focusedWindowId, true);
        WorkspaceDefinition current = existing.withOptions(options);
        DockEntry folder = options.dockEntries.get(0);
        Disk disk = new Disk(codec.encode(new WorkspaceLibrary(current, Collections.emptyList())));
        WorkspaceRepository repo = new WorkspaceRepository(disk);
        repo.saveAs(current, "组合");
        repo.saveCurrent(current.withOptions(options.editDockFolder(folder.id, "新名称", Collections.singletonList("a/.Main"))));
        WorkspaceLibrary reopened = new WorkspaceRepository(disk).load();
        assertEquals("新名称", reopened.current.options.dockEntry(folder.id).name);
        assertEquals(Collections.singletonList("missing/missing.Main"), reopened.current.options.pinnedApps);
        assertEquals(folder, reopened.saved.get(0).options.dockEntry(folder.id));
        assertTrue(reopened.saved.get(0).options.minimizedWindows.isEmpty());
        assertTrue(reopened.saved.get(0).options.recentApps.isEmpty());

        JSONObject invalid = new JSONObject(disk.value);
        invalid.getJSONObject("current").getJSONObject("options").getJSONArray("dockEntries")
                .getJSONObject(0).getJSONArray("members").put("a/.Other");
        disk.value = invalid.toString();
        String source = disk.value;
        assertThrows(IOException.class, () -> new WorkspaceRepository(disk).load());
        assertEquals(source, disk.value);
    }

    private static final class Disk implements WorkspaceStorage {
        String value;
        boolean fail;

        Disk(String value) { this.value = value; }
        @Override public String read() { return value; }
        @Override public String legacyComponents() { return "[]"; }
        @Override public void write(String next) throws IOException {
            if (fail) throw new IOException("full");
            value = next;
        }
    }
}
