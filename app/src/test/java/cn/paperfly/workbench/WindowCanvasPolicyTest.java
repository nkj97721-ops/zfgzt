package cn.paperfly.workbench;
import org.junit.Test;
import static org.junit.Assert.*;
public class WindowCanvasPolicyTest {
    @Test public void deferredResizeRequiresConfirmedDismissalAndIsPerWindow(){
        WindowCanvasPolicy.ImeResize first=new WindowCanvasPolicy.ImeResize();
        WindowCanvasPolicy.ImeResize second=new WindowCanvasPolicy.ImeResize();
        first.defer();
        first.defer();
        assertFalse(second.needsProbe());
        assertTrue(first.needsProbe());
        assertFalse(first.ready(false,false));
        assertFalse(first.ready(true,true));
        assertTrue(first.ready(true,false));
        first.clear();
        assertFalse(first.ready(true,false));
        assertFalse(first.needsProbe());
    }
    @Test public void normalSceneWaitsForNewFrameOnlyOnLiveAttachedResize(){
        assertTrue(WindowCanvasPolicy.awaitFrame(false,true,true,true,true));
        assertTrue(WindowCanvasPolicy.awaitFrame(true,false,true,true,true));
        assertFalse(WindowCanvasPolicy.awaitFrame(false,false,true,true,true));
        assertFalse(WindowCanvasPolicy.awaitFrame(false,true,false,true,true));
        assertFalse(WindowCanvasPolicy.awaitFrame(false,true,true,false,true));
        assertFalse(WindowCanvasPolicy.awaitFrame(false,true,true,true,false));
    }
    private final CanvasSize pane=CanvasSize.pane(1766,1104,360);
    @Test public void honorWechatUsesNativeBoundsAndDensity(){CanvasSize s=WindowCanvasPolicy.resolve("HONOR","com.tencent.mm/.ui.LauncherUI",pane,2304,1440,360);assertEquals(2304,s.width);assertEquals(1440,s.height);assertEquals(360,s.density);}
    @Test public void portraitFollowsDeviceRatherThanCard(){CanvasSize s=WindowCanvasPolicy.resolve("honor","com.tencent.mm/.ui.LauncherUI",pane,1440,2304,360);assertEquals(1440,s.width);assertEquals(2304,s.height);}
    @Test public void honorWechatWorkspaceFullscreenKeepsNativeCanvasAndRequiresAspectFit(){CanvasSize s=WindowCanvasPolicy.resolve("HONOR","com.tencent.mm/.ui.LauncherUI",pane,2304,1440,360);assertEquals(2304,s.width);assertEquals(1440,s.height);assertTrue(WindowCanvasPolicy.requiresNativeCanvas("HONOR","com.tencent.mm/.ui.LauncherUI"));}
    @Test public void unrelatedAppsDoNotRequireNativeAspectFit(){assertFalse(WindowCanvasPolicy.requiresNativeCanvas("HONOR","tv.danmaku.bili/.MainActivityV2"));assertFalse(WindowCanvasPolicy.requiresNativeCanvas("vivo","com.tencent.mm/.ui.LauncherUI"));}
    @Test public void unrelatedAppsAndManufacturersKeepPaneSize(){assertSame(pane,WindowCanvasPolicy.resolve("HONOR","com.tencent.mm.fake/.Main",pane,2304,1440,360));assertSame(pane,WindowCanvasPolicy.resolve("vivo","com.tencent.mm/.Main",pane,2304,1440,360));}
    @Test public void unsupportedNativeDimensionsKeepValidPane(){assertSame(pane,WindowCanvasPolicy.resolve("HONOR","com.tencent.mm/.Main",pane,4096,2560,360));}
}
