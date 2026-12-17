package cn.paperfly.workbench;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;

import static org.junit.Assert.*;

public final class ActivationTest {
    @Test public void rootBootstrapLoadsOnlyInstalledApkAndAvoidsShellFiles() {
        UUID request = UUID.randomUUID();
        String script = Activation.rootScriptBody(request);
        assertTrue(script.contains("[ \"$(id -u)\" = 0 ] || exit 41"));
        assertTrue(script.contains("pm path --user 0 cn.paperfly.workbench"));
        assertTrue(script.contains("cn.paperfly.workbench.StandaloneServer " + request));
        assertFalse(script.contains("/data/local/tmp"));
        assertFalse(script.contains("activate.sh"));
    }

    @Test public void usbScriptChecksShellIdentityBeforeTouchingShellFiles() throws Exception {
        String script = new String(Files.readAllBytes(Paths.get("src/main/assets/activate.sh")), StandardCharsets.UTF_8);
        int shellCheck = script.indexOf("[ \"$(id -u)\" = 2000 ]");
        assertTrue(shellCheck >= 0 && shellCheck < script.indexOf("/data/local/tmp/"));
        assertTrue(script.contains("exit 41"));
        assertTrue(script.contains("exit 42"));
        assertTrue(script.contains("exit 43"));
        assertTrue(script.contains("cmd package path cn.paperfly.workbench"));
    }
}
