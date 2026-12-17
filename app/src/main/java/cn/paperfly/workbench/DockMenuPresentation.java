package cn.paperfly.workbench;

import cn.paperfly.workbench.model.WorkspaceOptions;

final class DockMenuPresentation {
    private final WorkspaceOptions options;
    final Row dockVisible,dockAutoHide;
    final boolean showsAutoHide;
    DockMenuPresentation(WorkspaceOptions options){this(options,false);}
    DockMenuPresentation(WorkspaceOptions options,boolean parallel){
        this.options=options;
        dockVisible=new Row(parallel?"显示 Dock 应用列表":"显示 Dock",options.dockVisible);
        dockAutoHide=new Row("自动隐藏",options.dockAutoHide);
        showsAutoHide=!parallel;
    }
    WorkspaceOptions toggleDockVisible(){return options.visible(!options.dockVisible);}
    WorkspaceOptions toggleDockAutoHide(){return options.autoHide(!options.dockAutoHide);}
    static final class Row {
        final String label;
        final boolean checked;
        Row(String label,boolean checked){this.label=label;this.checked=checked;}
    }
}
