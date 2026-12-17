package cn.paperfly.workbench;

import cn.paperfly.workbench.model.WorkspaceOptions;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DockMenuPresentationTest {
    @Test public void labelsStayStableInBothStates(){
        DockMenuPresentation shown=new DockMenuPresentation(WorkspaceOptions.DEFAULT.visible(true).autoHide(true));
        DockMenuPresentation hidden=new DockMenuPresentation(WorkspaceOptions.DEFAULT.visible(false).autoHide(false));
        assertEquals("显示 Dock",shown.dockVisible.label);
        assertEquals("显示 Dock",hidden.dockVisible.label);
        assertEquals("自动隐藏",shown.dockAutoHide.label);
        assertEquals("自动隐藏",hidden.dockAutoHide.label);
    }
    @Test public void checkedStateDirectlyReflectsPreferences(){
        DockMenuPresentation presentation=new DockMenuPresentation(WorkspaceOptions.DEFAULT.visible(false).autoHide(true));
        assertFalse(presentation.dockVisible.checked);
        assertTrue(presentation.dockAutoHide.checked);
        DockMenuPresentation opposite=new DockMenuPresentation(WorkspaceOptions.DEFAULT.visible(true).autoHide(false));
        assertTrue(opposite.dockVisible.checked);
        assertFalse(opposite.dockAutoHide.checked);
    }
    @Test public void visibilityToggleFlipsOnceWithoutMutatingOtherPreferences(){
        WorkspaceOptions original=WorkspaceOptions.DEFAULT.pin("a/.Main",true).remember("b/.Main").minimized("window-1",true).visible(true).autoHide(true);
        DockMenuPresentation presentation=new DockMenuPresentation(original);
        WorkspaceOptions changed=presentation.toggleDockVisible();
        assertFalse(changed.dockVisible);
        assertTrue(original.dockVisible);
        assertTrue(changed.dockAutoHide);
        assertEquals(original.pinnedApps,changed.pinnedApps);
        assertEquals(original.recentApps,changed.recentApps);
        assertEquals(original.minimizedWindows,changed.minimizedWindows);
    }
    @Test public void autoHideToggleFlipsOnceWithoutMutatingOtherPreferences(){
        WorkspaceOptions original=WorkspaceOptions.DEFAULT.pin("a/.Main",true).remember("b/.Main").minimized("window-1",true).visible(false).autoHide(false);
        DockMenuPresentation presentation=new DockMenuPresentation(original);
        WorkspaceOptions changed=presentation.toggleDockAutoHide();
        assertTrue(changed.dockAutoHide);
        assertFalse(original.dockAutoHide);
        assertFalse(changed.dockVisible);
        assertEquals(original.pinnedApps,changed.pinnedApps);
        assertEquals(original.recentApps,changed.recentApps);
        assertEquals(original.minimizedWindows,changed.minimizedWindows);
    }
}
