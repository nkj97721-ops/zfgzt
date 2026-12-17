package cn.paperfly.workbench.activation;
import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;

public final class ShellV2ResultTest {
    private byte[] packet(int id,byte[] payload)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();b.write(id);for(int i=0;i<4;i++)b.write(payload.length>>(8*i));b.write(payload);return b.toByteArray();}
    @Test public void stdoutAndStderrAreFramedUntilExit()throws Exception{ByteArrayOutputStream b=new ByteArrayOutputStream();b.write(packet(1,"started".getBytes("UTF-8")));b.write(packet(2,"note".getBytes("UTF-8")));b.write(packet(3,new byte[]{0}));assertEquals("startednote",ShellV2Result.read(new ByteArrayInputStream(b.toByteArray())));}
    @Test public void truncatedOutputCannotLookLikeSuccess()throws Exception{try{ShellV2Result.read(new ByteArrayInputStream(packet(1,"started".getBytes("UTF-8"))));fail();}catch(EOFException expected){}}
    @Test public void failureExitIsRejected()throws Exception{try{ShellV2Result.read(new ByteArrayInputStream(packet(3,new byte[]{1})));fail();}catch(ShellV2Result.ExitException expected){assertEquals(1,expected.exitCode);assertEquals("",expected.output);assertEquals("本机启动命令未完成（1）",expected.getMessage());}}
    @Test public void failureExitPreservesSanitizedStdoutAndStderr()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        b.write(packet(1,"Use a standard ADB shell (uid=0)\r\n".getBytes("UTF-8")));
        b.write(packet(2,"\u0007extra\tstderr\n".getBytes("UTF-8")));
        b.write(packet(3,new byte[]{41}));
        try{ShellV2Result.read(new ByteArrayInputStream(b.toByteArray()));fail();}
        catch(ShellV2Result.ExitException expected){
            assertEquals(41,expected.exitCode);
            assertEquals("Use a standard ADB shell (uid=0) extra stderr",expected.output);
            assertTrue(expected.getMessage().contains("（41）：Use a standard ADB shell (uid=0) extra stderr"));
        }
    }
    @Test public void failureOutputIsBounded()throws Exception{
        StringBuilder longText=new StringBuilder();
        for(int i=0;i<500;i++)longText.append('x');
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        b.write(packet(2,longText.toString().getBytes("UTF-8")));
        b.write(packet(3,new byte[]{42}));
        try{ShellV2Result.read(new ByteArrayInputStream(b.toByteArray()));fail();}
        catch(ShellV2Result.ExitException expected){
            assertEquals(42,expected.exitCode);
            assertEquals(ShellV2Result.MAX_ERROR_OUTPUT_CHARS+1,expected.output.length());
            assertTrue(expected.output.endsWith("…"));
        }
    }
    @Test public void failureOutputRedactsSecretsAcrossMultilineAndPreservesUidAndExitCode()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        b.write(packet(1,"pairing_code=482913\n-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQEFAASCBK\n-----END PRIVATE KEY-----\n".getBytes("UTF-8")));
        b.write(packet(1,"token=Split".getBytes("UTF-8")));
        b.write(packet(2,"Secret789\nAuthorization: Bearer eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjMifQ.sig999\nUse a standard ADB shell for this activation (uid=0)\n".getBytes("UTF-8")));
        b.write(packet(3,new byte[]{41}));
        try{ShellV2Result.read(new ByteArrayInputStream(b.toByteArray()));fail();}
        catch(ShellV2Result.ExitException expected){
            assertEquals(41,expected.exitCode);
            assertFalse(expected.output.contains("482913"));
            assertFalse(expected.output.contains("MIIEvQIB"));
            assertFalse(expected.output.contains("SplitSecret789"));
            assertFalse(expected.output.contains("eyJhbGci"));
            assertTrue(expected.output.contains("Use a standard ADB shell for this activation (uid=0)"));
            assertTrue(expected.getMessage().contains("（41）："));
            assertNotNull(AdbPrerequisites.launchFailureHint(expected.exitCode,expected.output,true));
        }
    }
    @Test public void exitExceptionSanitizesDirectConstructorInput(){
        ShellV2Result.ExitException error=new ShellV2Result.ExitException(42,"配对码：654321\ntoken=MySecretToken123\nOpenWorkbench is not installed");
        assertFalse(error.output.contains("654321"));
        assertFalse(error.output.contains("MySecretToken123"));
        assertTrue(error.output.contains("OpenWorkbench is not installed"));
        assertFalse(error.getMessage().contains("654321"));
        assertFalse(error.getMessage().contains("MySecretToken123"));
    }
    @Test public void exitExceptionHandlesLongQuotedAndNewlineSecretsWhilePreservingExitCodeAndUid(){
        StringBuilder sb=new StringBuilder();
        sb.append("password=\"");
        for(int i=0;i<8000;i++)sb.append('a');
        sb.append("\"\ntoken=\nexampleSecret\npairing_code:\n123456\ntoken=\"line1\nline2\"\n");
        sb.append("Use a standard ADB shell for this activation (uid=0)");
        ShellV2Result.ExitException error=new ShellV2Result.ExitException(41,sb.toString());
        assertEquals(41,error.exitCode);
        assertFalse(error.output.contains("aaaa"));
        assertFalse(error.output.contains("exampleSecret"));
        assertFalse(error.output.contains("123456"));
        assertFalse(error.output.contains("line2"));
        assertTrue(error.output.contains("Use a standard ADB shell for this activation (uid=0)"));
        String hint=AdbPrerequisites.launchFailureHint(error.exitCode,error.output,true);
        assertNotNull(hint);
        assertTrue(hint.contains("UID 0"));
    }
    @Test public void unboundedAndUnknownFramesAreRejected()throws Exception{for(byte[] data:new byte[][]{{1,-1,-1,-1,127},{9,0,0,0,0}}){try{ShellV2Result.read(new ByteArrayInputStream(data));fail();}catch(IOException expected){}}}
}
