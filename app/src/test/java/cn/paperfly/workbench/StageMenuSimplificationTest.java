package cn.paperfly.workbench;

import cn.paperfly.workbench.data.WorkspaceCodec;
import cn.paperfly.workbench.model.AppTarget;
import cn.paperfly.workbench.model.WorkspaceCard;
import cn.paperfly.workbench.model.WorkspaceDefinition;
import cn.paperfly.workbench.model.WorkspaceLibrary;
import cn.paperfly.workbench.model.WorkspaceOptions;
import cn.paperfly.workbench.model.WorkspaceStyle;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;
import static org.junit.Assert.*;

public class StageMenuSimplificationTest {
    @Test public void topCardsAreColorTogglesWithoutSwitchForwarding() throws Exception {
        String resource=StageMenu.class.getName().replace('.','/')+".class";
        try(java.io.InputStream input=StageMenu.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(resource,input);
            String bytecode=new String(input.readAllBytes(),java.nio.charset.StandardCharsets.ISO_8859_1);
            assertFalse("Top cards must use color state, not android.widget.Switch",bytecode.contains("android/widget/Switch"));
            assertFalse("Top cards must not forward clicks through performClick",bytecode.contains("performClick"));
            assertTrue("Card actions must retain the existing dismiss-first action path",bytecode.contains("runAfterDismiss"));
        }
    }

    @Test public void presentationHasNoAppFullscreenOrMinimizedStateApi() {
        assertNoMethods(StagePresentation.class,"appFullscreen","enterApp","leaveApp","isFullscreenApp",
                "minimized","minimize","restore","resetWindows","windowRemoved","showsWindow");
        assertNoFields(StagePresentation.class,"appWindow","minimized");
    }

    @Test public void layoutHasNoAppFullscreenOrHiddenRailApi() {
        assertNoMethods(StageLayout.class,"fullscreenApp");
        assertNoFields(StageLayout.class,"railHidden");
    }

    @Test public void menuAndWindowActionsNoLongerExposeDeletedCommands() {
        assertNoMethods(StageMenu.Actions.class,"appFullscreen","minimize","rail","apps");
        assertNoMethods(WindowChrome.Actions.class,"fullscreen","minimize");
        assertNoMethods(StageActivity.class,"enterAppFullscreen","leaveAppFullscreen","minimizeWindow","minimizeNow",
                "toggleRail","revealRail","updateRailReveal","isWindowShown");
        assertNoFields(StageActivity.class,"railReveal","railAutoHide","hideRailAgain","railCollapsed");
    }

    @Test public void dockItemsHaveNoMinimizedVisualState() {
        assertNoFields(StageDock.Item.class,"minimized");
        assertNoMethods(StageDock.Item.class,"minimized","isMinimized");
    }

    @Test public void legacyMinimizedIdsRemainPersistentCompatibilityDataOnly() throws Exception {
        AppTarget app=new AppTarget("a/.Main");
        WorkspaceDefinition definition=new WorkspaceDefinition("current","Current",
                Collections.singletonList(WorkspaceCard.single("card",app)),WorkspaceStyle.DEFAULT,
                WorkspaceOptions.DEFAULT.minimized(app.id,true));
        WorkspaceCodec codec=new WorkspaceCodec();
        WorkspaceLibrary decoded=codec.decode(codec.encode(new WorkspaceLibrary(definition,Collections.emptyList())));
        assertEquals(Collections.singleton(app.id),decoded.current.options.minimizedWindows);
        StagePresentation presentation=new StagePresentation();
        assertFalse(presentation.immersive());
        assertTrue(presentation.showsDock());
    }

    private static void assertNoMethods(Class<?> type,String... removed) {
        Set<String> actual=Arrays.stream(type.getDeclaredMethods()).map(Method::getName).collect(Collectors.toSet());
        Set<String> forbidden=new HashSet<>(Arrays.asList(removed));
        forbidden.retainAll(actual);
        assertEquals(type.getName()+" must not retain deleted operations",Collections.emptySet(),forbidden);
    }

    private static void assertNoFields(Class<?> type,String... removed) {
        Set<String> actual=Arrays.stream(type.getDeclaredFields()).map(Field::getName).collect(Collectors.toSet());
        Set<String> forbidden=new HashSet<>(Arrays.asList(removed));
        forbidden.retainAll(actual);
        assertEquals(type.getName()+" must not retain deleted state",Collections.emptySet(),forbidden);
    }
}
