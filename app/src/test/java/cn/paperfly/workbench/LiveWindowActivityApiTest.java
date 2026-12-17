package cn.paperfly.workbench;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.fail;

public class LiveWindowActivityApiTest {
    @Test public void touchAndKeyEventSharePerEngineMonitorWithPauseAndSurfaceParking() throws Exception{
        Class<?> type=Class.forName("cn.paperfly.workbench.LiveWindowEngine");
        Class<?> motionEvent=Class.forName("android.view.MotionEvent");
        Class<?> keyEvent=Class.forName("android.view.KeyEvent");
        assertSynchronizedInstanceMethod(type.getDeclaredMethod("touch",int.class,motionEvent));
        assertSynchronizedInstanceMethod(type.getDeclaredMethod("keyEvent",int.class,keyEvent));
        assertSynchronizedInstanceMethod(type.getDeclaredMethod("setLiveWindowsActive",int[].class,boolean.class));
        assertSynchronizedInstanceMethod(type.getDeclaredMethod("setStagePresented",boolean.class));
        assertSynchronizedInstanceMethod(type.getDeclaredMethod("reconcileStage",boolean.class));
        assertSynchronizedInstanceMethod(type.getDeclaredMethod("rebind",String.class,Class.forName("android.view.Surface")));
        assertSynchronizedInstanceMethod(type.getDeclaredMethod("remove",int.class));
    }

    private static void assertSynchronizedInstanceMethod(java.lang.reflect.Method method){
        int modifiers=method.getModifiers();
        org.junit.Assert.assertTrue(method+" must use the per-engine monitor",
                !java.lang.reflect.Modifier.isStatic(modifiers)&&java.lang.reflect.Modifier.isSynchronized(modifiers));
    }

    @Test public void exposesPureJavaCoordinatorContract(){
        try{
            Class<?> type=Class.forName("cn.paperfly.workbench.LiveWindowActivity");
            Class<?> backend=Class.forName("cn.paperfly.workbench.LiveWindowActivity$Backend");
            Class.forName("cn.paperfly.workbench.LiveWindowActivity$Window");
            Class.forName("cn.paperfly.workbench.LiveWindowActivity$Task");
            Class<?> result=Class.forName("cn.paperfly.workbench.LiveWindowActivity$Result");
            Class<?> backendFactory=Class.forName("cn.paperfly.workbench.LiveWindowActivity$BackendFactory");
            Class<?> operation=Class.forName("cn.paperfly.workbench.LiveWindowActivity$CheckedOperation");
            type.getDeclaredMethod("setActive",List.class,int[].class,boolean.class,backend);
            type.getDeclaredMethod("runResumed",List.class,int[].class,backendFactory,operation);
            result.getDeclaredMethod("resumedDisplays");
        }catch(ReflectiveOperationException error){
            fail("侧栏暂停需要纯 Java 状态/校验协调器："+error);
        }
    }
}
