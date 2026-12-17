package cn.paperfly.workbench;

import android.app.Activity;
import android.app.Dialog;
import android.widget.Toast;
import cn.paperfly.workbench.model.DockEntry;
import cn.paperfly.workbench.model.WorkspaceOptions;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Settings for the fixed shortcuts and the Dock display policy. */
final class DockPreferencesPanel {
    private final Activity activity;
    private final Supplier<WorkspaceOptions> options;
    private final Consumer<WorkspaceOptions> update;
    private final Consumer<Dialog> show;
    private final Function<String, String> label;
    private final DockFolderEditor folders;
    private final boolean parallel;

    DockPreferencesPanel(Activity activity, Supplier<WorkspaceOptions> options,
                         Consumer<WorkspaceOptions> update, Consumer<Dialog> show,
                         Function<String, String> label, DockFolderEditor folders) {
        this(activity, options, update, show, label, folders, false);
    }

    DockPreferencesPanel(Activity activity, Supplier<WorkspaceOptions> options,
                         Consumer<WorkspaceOptions> update, Consumer<Dialog> show,
                         Function<String, String> label, DockFolderEditor folders,
                         boolean parallel) {
        this.activity = activity;
        this.options = options;
        this.update = update;
        this.show = show;
        this.label = label;
        this.folders = folders;
        this.parallel = parallel;
    }

    void display() {
        WorkspaceOptions current = options.get();
        DockMenuPresentation presentation = new DockMenuPresentation(current, parallel);
        WorkbenchDialog dialog = new WorkbenchDialog(activity, "Dock 设置",
                parallel ? "长按图标管理，拖到目标窗口可替换或并入" : "长按图标管理，按住向上拖入分屏", 420).panelSurface();
        dialog.switchRow(WorkbenchIcon.Kind.DOCK, presentation.dockVisible.label, null,
                presentation.dockVisible.checked,
                () -> change(new DockMenuPresentation(options.get(), parallel).toggleDockVisible()));
        if (presentation.showsAutoHide) {
            dialog.switchRow(WorkbenchIcon.Kind.APPEARANCE, presentation.dockAutoHide.label, "点底部把手再次显示",
                    presentation.dockAutoHide.checked,
                    () -> change(new DockMenuPresentation(options.get(), parallel).toggleDockAutoHide()));
        }
        dialog.divider();
        for (DockEntry entry : current.dockEntries) {
            String title = entry.isFolder() ? entry.name : label.apply(entry.component);
            String detail = entry.isFolder() ? entry.members.size() + " 个应用" : null;
            dialog.row(entry.isFolder() ? WorkbenchIcon.Kind.FOLDER : WorkbenchIcon.Kind.APPS,
                    title, detail, true, false, () -> edit(entry.id));
        }
        dialog.row(WorkbenchIcon.Kind.FOLDER, "新建文件夹", null, true, false,
                () -> folders.create(null, this::display));
        if (current.dockAppCount() < WorkspaceOptions.MAX_DOCK_APPS) {
            dialog.row(WorkbenchIcon.Kind.PLUS, "添加固定应用", null, true, false, this::pick);
        }
        show.accept(dialog);
    }

    private void edit(String id) {
        WorkspaceOptions current = options.get();
        DockEntry entry = current.dockEntry(id);
        if (entry == null) return;
        int index = current.dockEntries.indexOf(entry);
        WorkbenchDialog dialog = new WorkbenchDialog(activity,
                entry.isFolder() ? entry.name : label.apply(entry.component), null, 320).panelSurface();
        if (index > 0) {
            dialog.row(WorkbenchIcon.Kind.BACK, "向前移", null, false, false,
                    () -> change(options.get().moveDockEntry(id, -1)));
        }
        if (index + 1 < current.dockEntries.size()) {
            dialog.row(WorkbenchIcon.Kind.NEXT, "向后移", null, false, false,
                    () -> change(options.get().moveDockEntry(id, 1)));
        }
        if (entry.isFolder()) {
            dialog.row(WorkbenchIcon.Kind.APPS, "编辑文件夹应用", null, true, false,
                    () -> folders.edit(id, this::display));
            dialog.row(WorkbenchIcon.Kind.RENAME, "重命名", null, true, false,
                    () -> folders.rename(id, this::display));
            dialog.row(WorkbenchIcon.Kind.REMOVE, "解散文件夹", "成员回到 Dock 固定区", false, false,
                    () -> change(options.get().dissolveDockFolder(id)));
        } else {
            dialog.row(WorkbenchIcon.Kind.CLOSE, "取消固定", null, false, false,
                    () -> change(options.get().pin(entry.component, false)));
        }
        show.accept(dialog);
    }

    private void change(WorkspaceOptions value) {
        update.accept(value);
        display();
    }

    private void pick() {
        AppPanel panel = new AppPanel(activity, new AppPanel.Host() {
            @Override public List<AppPanel.Item> selected() {
                List<String> pins = options.get().pinnedApps;
                List<AppPanel.Item> items = new ArrayList<>();
                for (int i = 0; i < pins.size(); i++) {
                    String component = pins.get(i);
                    items.add(new AppPanel.Item(i, component, label.apply(component), false, true, false, i, pins.size()));
                }
                return items;
            }
            @Override public void add(String component) {
                WorkspaceOptions current = options.get();
                DockEntry location = current.dockLocation(component);
                try {
                    update.accept(location != null && location.isFolder()
                            ? current.removeFromDockFolder(location.id, component) : current.pin(component, true));
                } catch (IllegalArgumentException error) {
                    Toast.makeText(activity, "最多固定 " + WorkspaceOptions.MAX_DOCK_APPS + " 个应用", Toast.LENGTH_SHORT).show();
                }
            }
            @Override public void remove(int id) {
                WorkspaceOptions current = options.get();
                if (id >= 0 && id < current.pinnedApps.size()) update.accept(current.pin(current.pinnedApps.get(id), false));
            }
            @Override public void move(int id, int delta) {
                WorkspaceOptions current = options.get();
                if (id >= 0 && id < current.pinnedApps.size()) {
                    DockEntry entry = current.dockLocation(current.pinnedApps.get(id));
                    if (entry != null) update.accept(current.moveDockEntry(entry.id, delta));
                }
            }
            @Override public void select(int id) {}
        }).forPins();
        show.accept(panel);
    }
}
