package cn.paperfly.workbench.model;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Persistent workspace preferences and legacy minimized IDs for compatibility. */
public final class WorkspaceOptions {
    public static final int MAX_DOCK_APPS = 24;
    public static final WorkspaceOptions DEFAULT = fromDockEntries(Collections.emptyList(), Collections.emptyList(),
            Collections.emptySet(), true, false);

    public final List<DockEntry> dockEntries;
    /** Standalone pins in their visible order. Folder membership also pins an app, see dockLocation. */
    public final List<String> pinnedApps;
    public final List<String> recentApps;
    public final Set<String> minimizedWindows;
    public final boolean dockVisible, dockAutoHide;
    private final Map<String, DockEntry> dockLocations;

    public WorkspaceOptions(List<String> pinned, List<String> recent, Set<String> minimized,
                            boolean visible, boolean autoHide) {
        this(asDockEntries(pinned), recent, minimized, visible, autoHide);
    }

    public static WorkspaceOptions fromDockEntries(List<DockEntry> entries, List<String> recent,
                                                  Set<String> minimized, boolean visible, boolean autoHide) {
        return new WorkspaceOptions(entries, recent, minimized, visible, autoHide);
    }

    private WorkspaceOptions(Collection<DockEntry> entries, List<String> recent, Set<String> minimized,
                             boolean visible, boolean autoHide) {
        List<String> pins = new ArrayList<>();
        Map<String, DockEntry> locations = new LinkedHashMap<>();
        Set<String> ids = new HashSet<>();
        for (DockEntry entry : entries) {
            if (entry == null || !ids.add(entry.id)) throw new IllegalArgumentException("Invalid Dock entry identity");
            if (entry.isFolder()) {
                for (String member : entry.members) addLocation(locations, member, entry);
            } else {
                pins.add(entry.component);
                addLocation(locations, entry.component, entry);
            }
        }
        if (locations.size() > MAX_DOCK_APPS) throw new IllegalArgumentException("Too many Dock entries");
        dockEntries = Collections.unmodifiableList(new ArrayList<>(entries));
        pinnedApps = Collections.unmodifiableList(pins);
        dockLocations = Collections.unmodifiableMap(locations);
        recentApps = DockEntry.shortcutComponents(recent, 8);
        if (minimized.size() > 1000 || minimized.stream().anyMatch(id -> id == null || id.isEmpty()))
            throw new IllegalArgumentException("Invalid minimized windows");
        minimizedWindows = Collections.unmodifiableSet(new LinkedHashSet<>(minimized));
        dockVisible = visible;
        dockAutoHide = autoHide;
    }

    private static List<DockEntry> asDockEntries(List<String> components) {
        List<DockEntry> entries = new ArrayList<>(components.size());
        for (String component : components) entries.add(DockEntry.app(component));
        return entries;
    }

    private static void addLocation(Map<String, DockEntry> locations, String component, DockEntry entry) {
        if (locations.put(new AppTarget(component).packageName, entry) != null)
            throw new IllegalArgumentException("Duplicate Dock application");
    }

    public DockEntry dockEntry(String id) {
        for (DockEntry entry : dockEntries) if (entry.id.equals(id)) return entry;
        return null;
    }

    public DockEntry dockLocation(String component) {
        return dockLocations.get(new AppTarget(component).packageName);
    }

    public int dockAppCount() { return dockLocations.size(); }

    public WorkspaceOptions pin(String component, boolean value) {
        AppTarget target = new AppTarget(component);
        DockEntry current = dockLocations.get(target.packageName);
        if (value && current != null && current.isFolder()) return this;
        if (!value && current == null) return this;
        List<DockEntry> entries = new ArrayList<>(dockEntries);
        if (current != null) {
            int index = entries.indexOf(current);
            DockEntry remaining = withoutPackages(current, Collections.singleton(target.packageName));
            if (remaining == null) entries.remove(index);
            else entries.set(index, remaining);
        }
        if (value) entries.add(DockEntry.app(target.component));
        return withEntries(entries);
    }

    public WorkspaceOptions movePin(int from, int delta) {
        int to = from + delta;
        if (!canMove(from, to, delta, pinnedApps.size())) return this;
        List<DockEntry> entries = new ArrayList<>(dockEntries);
        Collections.swap(entries, entries.indexOf(dockLocation(pinnedApps.get(from))),
                entries.indexOf(dockLocation(pinnedApps.get(to))));
        return withEntries(entries);
    }

    public WorkspaceOptions moveDockEntry(String id, int delta) {
        int from = dockEntries.indexOf(dockEntry(id));
        int to = from + delta;
        if (!canMove(from, to, delta, dockEntries.size())) return this;
        List<DockEntry> entries = new ArrayList<>(dockEntries);
        Collections.swap(entries, from, to);
        return withEntries(entries);
    }

    private static boolean canMove(int from, int to, int delta, int size) {
        return Math.abs(delta) == 1 && from >= 0 && to >= 0 && from < size && to < size;
    }

    public WorkspaceOptions createDockFolder(String name, List<String> members) {
        DockEntry folder = DockEntry.folder(UUID.randomUUID().toString(), name, members);
        Set<String> moving = packages(folder.members);
        List<DockEntry> entries = new ArrayList<>();
        boolean inserted = false;
        for (DockEntry entry : dockEntries) {
            DockEntry remaining = withoutPackages(entry, moving);
            if (!inserted && !entry.isFolder() && remaining == null) {
                entries.add(folder);
                inserted = true;
            }
            if (remaining != null) entries.add(remaining);
        }
        if (!inserted) entries.add(folder);
        return withEntries(entries);
    }

    public WorkspaceOptions moveToDockFolder(String folderId, String component) {
        DockEntry folder = dockEntry(folderId);
        if (folder == null || !folder.isFolder() || dockLocation(component) == folder) return this;
        List<String> members = new ArrayList<>(folder.members);
        members.add(component);
        return editDockFolder(folderId, folder.name, members);
    }

    public WorkspaceOptions editDockFolder(String id, String name, List<String> members) {
        DockEntry previous = dockEntry(id);
        if (previous == null || !previous.isFolder()) return this;
        if (members.isEmpty()) return dissolveDockFolder(id);
        DockEntry folder = DockEntry.folder(id, name, members);
        Set<String> moving = packages(folder.members);
        List<DockEntry> entries = new ArrayList<>();
        for (DockEntry entry : dockEntries) {
            if (entry == previous) {
                entries.add(folder);
                for (String member : previous.members)
                    if (!moving.contains(new AppTarget(member).packageName)) entries.add(DockEntry.app(member));
            } else {
                DockEntry remaining = withoutPackages(entry, moving);
                if (remaining != null) entries.add(remaining);
            }
        }
        return withEntries(entries);
    }

    public WorkspaceOptions removeFromDockFolder(String id, String component) {
        DockEntry folder = dockEntry(id);
        if (folder == null || !folder.isFolder() || dockLocation(component) != folder) return this;
        String removing = new AppTarget(component).packageName;
        List<String> members = new ArrayList<>(folder.members);
        members.removeIf(member -> new AppTarget(member).packageName.equals(removing));
        return editDockFolder(id, folder.name, members);
    }

    public WorkspaceOptions dissolveDockFolder(String id) {
        DockEntry folder = dockEntry(id);
        if (folder == null || !folder.isFolder()) return this;
        List<DockEntry> entries = new ArrayList<>(dockEntries);
        int index = entries.indexOf(folder);
        entries.remove(index);
        entries.addAll(index, asDockEntries(folder.members));
        return withEntries(entries);
    }

    private static Set<String> packages(List<String> components) {
        Set<String> packages = new HashSet<>();
        for (String component : components) packages.add(new AppTarget(component).packageName);
        return packages;
    }

    private static DockEntry withoutPackages(DockEntry entry, Set<String> packages) {
        if (!entry.isFolder()) return packages.contains(new AppTarget(entry.component).packageName) ? null : entry;
        List<String> remaining = new ArrayList<>(entry.members);
        remaining.removeIf(member -> packages.contains(new AppTarget(member).packageName));
        if (remaining.size() == entry.members.size()) return entry;
        return remaining.isEmpty() ? null : DockEntry.folder(entry.id, entry.name, remaining);
    }

    private WorkspaceOptions withEntries(List<DockEntry> entries) {
        return entries.equals(dockEntries) ? this : fromDockEntries(entries, recentApps, minimizedWindows, dockVisible, dockAutoHide);
    }

    public WorkspaceOptions remember(String component) {
        AppTarget target = new AppTarget(component);
        List<String> recent = new ArrayList<>(recentApps);
        recent.removeIf(member -> new AppTarget(member).packageName.equals(target.packageName));
        recent.add(0, target.component);
        if (recent.size() > 8) recent.remove(8);
        return recent.equals(recentApps) ? this : fromDockEntries(dockEntries, recent, minimizedWindows, dockVisible, dockAutoHide);
    }

    public WorkspaceOptions minimized(String id, boolean value) {
        if (minimizedWindows.contains(id) == value) return this;
        Set<String> ids = new LinkedHashSet<>(minimizedWindows);
        if (value) ids.add(id);
        else ids.remove(id);
        return fromDockEntries(dockEntries, recentApps, ids, dockVisible, dockAutoHide);
    }

    public WorkspaceOptions retainWindows(Set<String> valid) {
        Set<String> ids = new LinkedHashSet<>(minimizedWindows);
        ids.retainAll(valid);
        return ids.equals(minimizedWindows) ? this : fromDockEntries(dockEntries, recentApps, ids, dockVisible, dockAutoHide);
    }

    public WorkspaceOptions visible(boolean value) {
        return value == dockVisible ? this : fromDockEntries(dockEntries, recentApps, minimizedWindows, value, dockAutoHide);
    }

    public WorkspaceOptions autoHide(boolean value) {
        return value == dockAutoHide ? this : fromDockEntries(dockEntries, recentApps, minimizedWindows, dockVisible, value);
    }

    public WorkspaceOptions recipe() {
        return fromDockEntries(dockEntries, Collections.emptyList(), Collections.emptySet(), dockVisible, dockAutoHide);
    }
}
