package cn.paperfly.workbench.activation;

import org.junit.Test;

import java.io.IOException;
import java.security.GeneralSecurityException;

import static org.junit.Assert.*;

public final class DiagnosticRedactorTest {

    @Test
    public void redactsPairingCodesWhilePreservingUidPortAndExitCode() {
        String raw = "adb pair 127.0.0.1:37123 482913\n"
                + "pairing_code=654321 pairingCode: \"918273\" 配对码：112233 配对码 445566 code=778899\n"
                + "Use a standard ADB shell for this activation (uid=0) exit_code=41 uid=110234";
        String out = DiagnosticRedactor.sanitizeShellOutput(raw);

        for (String leaked : new String[]{"482913", "654321", "918273", "112233", "445566", "778899"}) {
            assertFalse("must not leak " + leaked + ": " + out, out.contains(leaked));
        }
        assertTrue(out.contains("127.0.0.1:37123"));
        assertTrue(out.contains("Use a standard ADB shell for this activation (uid=0)"));
        assertTrue(out.contains("exit_code=41"));
        assertTrue(out.contains("uid=110234"));
    }

    @Test
    public void redactsTokensKeysHeadersJwtsAndSecrets() {
        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTYifQ.SflKxwRJSMeKKF2QT4fwpMeJf36POk6yJV_adQssw5c";
        String raw = "Authorization: Bearer " + jwt + "\n"
                + "Cookie: session=abc123; theme=dark\n"
                + "token=SuperSecretToken99 --password MySecretPass1 --api-key sk_test_123456\n"
                + "密钥：myChineseKey99 令牌=cnTok888 密码: hunter2\n"
                + "https://alice:topsecret@127.0.0.1:8080/path\n"
                + "uuid=550e8400-e29b-41d4-a716-446655440000 hex=0123456789abcdef0123456789abcdef\n"
                + "peer=adb-EXAMP123-AbCdEf\n"
                + "QAAAAL2k3j4h5g6f7d8s9a0z1x2c3v4b5n6m7q8w9e0r1t2y3u4i==\n"
                + "Use a standard ADB shell for this activation (uid=2000)";
        String out = DiagnosticRedactor.sanitizeDetail(raw);

        for (String leaked : new String[]{
                "eyJhbGci", "SflKxwRJSMe", "abc123", "SuperSecretToken99", "MySecretPass1",
                "sk_test_123456", "myChineseKey99", "cnTok888", "hunter2", "alice:topsecret",
                "550e8400-e29b-41d4-a716-446655440000", "0123456789abcdef0123456789abcdef",
                "adb-EXAMP123-AbCdEf", "QAAAAL2k3j4h5g6f7d8s9a0z1x2c3v4b5n6m7q8w9e0r1t2y3u4i=="
        }) {
            assertFalse("must not leak " + leaked + ": " + out, out.contains(leaked));
        }
        assertTrue(out.contains("Use a standard ADB shell for this activation (uid=2000)"));
        assertTrue(out.contains("https://[REDACTED]@127.0.0.1:8080/path"));
    }

    @Test
    public void redactsCompleteAndTruncatedMultilinePemBlocksAndKeepsTrailingReason() {
        String completePem = "-----BEGIN RSA PRIVATE KEY-----\n"
                + "MIIEpAIBAAKCAQEA0Z3VS5JJcds3xfn/ygWyF8PbnGy0AHB7Mhg\n"
                + "2jF0kL9mN8pQ7rS6tU5vW4xY3zA2bC1dE0fG9hI8jK7lM6nO5pQ==\n"
                + "-----END RSA PRIVATE KEY-----\n"
                + "Use a standard ADB shell for this activation (uid=0)";
        String sanitizedComplete = DiagnosticRedactor.sanitizeShellOutput(completePem);
        assertFalse(sanitizedComplete.contains("MIIEpAIB"));
        assertFalse(sanitizedComplete.contains("2jF0kL9m"));
        assertEquals("[REDACTED] Use a standard ADB shell for this activation (uid=0)", sanitizedComplete);
        String hint = AdbPrerequisites.launchFailureHint(41, sanitizedComplete, true);
        assertNotNull(hint);
        assertTrue(hint.contains("UID 0"));

        String truncatedPem = "key load failed:\n"
                + "-----BEGIN PRIVATE KEY-----\n"
                + "Proc-Type: 4,ENCRYPTED\n"
                + "DEK-Info: AES-128-CBC,1234567890ABCDEF\n\n"
                + "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQC7\n"
                + "partial_tail_bytes_without_end\n"
                + "OpenWorkbench is not installed";
        String sanitizedTruncated = DiagnosticRedactor.sanitizeShellOutput(truncatedPem);
        assertFalse(sanitizedTruncated.contains("MIIEvQIB"));
        assertFalse(sanitizedTruncated.contains("AES-128-CBC"));
        assertFalse(sanitizedTruncated.contains("partial_tail_bytes"));
        assertEquals("key load failed: [REDACTED] OpenWorkbench is not installed", sanitizedTruncated);

        String orphanEnd = "MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSjAgEAAoIBAQC7\n"
                + "-----END PRIVATE KEY-----\n"
                + "app_process is unavailable";
        String sanitizedOrphan = DiagnosticRedactor.sanitizeShellOutput(orphanEnd);
        assertFalse(sanitizedOrphan.contains("MIIEvQIB"));
        assertEquals("[REDACTED] app_process is unavailable", sanitizedOrphan);
    }

    @Test
    public void redactsBeforeTruncationAtBoundaryAndTruncatedTokens() {
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < 228; i++) prefix.append('x');
        String boundaryToken = prefix + " token=SuperSecretValue9876543210";
        String out = DiagnosticRedactor.sanitizeShellOutput(boundaryToken);
        assertFalse("secret prefix leaked across truncation boundary: " + out, out.contains("Super"));
        assertTrue(out.length() <= DiagnosticRedactor.MAX_SHELL_OUTPUT_CHARS + 1);
        assertTrue(out.endsWith("…"));
        assertFalse("must not leave broken redaction marker: " + out, out.endsWith("[RED…") || out.contains("[REDA"));

        String truncatedQuoteAndJwt = "secret=\"unclosedSecret999\neyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ0ZXN0";
        String out2 = DiagnosticRedactor.sanitizeShellOutput(truncatedQuoteAndJwt);
        assertFalse(out2.contains("unclosedSecret999"));
        assertFalse(out2.contains("eyJhbGci"));
        assertEquals("secret=\"[REDACTED]\"", out2);

        String closedMultilineAndTruncatedJwt = "secret=\"line1\nline2\"\neyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ0ZXN0";
        String out3 = DiagnosticRedactor.sanitizeShellOutput(closedMultilineAndTruncatedJwt);
        assertFalse(out3.contains("line1"));
        assertFalse(out3.contains("line2"));
        assertFalse(out3.contains("eyJhbGci"));
        assertEquals("secret=\"[REDACTED]\" [REDACTED]", out3);

        // Secret chopped mid-token across MAX_RAW_SCAN_CHARS after a huge redacted value must not leak its prefix.
        String hugeQuotedPrefix = "password=\"" + repeat('a', DiagnosticRedactor.MAX_RAW_SCAN_CHARS - 20) + "\" ";
        String midCutJwt = hugeQuotedPrefix + "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJ0ZXN0.sig";
        String out4 = DiagnosticRedactor.sanitizeShellOutput(midCutJwt);
        assertFalse("must not leak truncated JWT prefix: " + out4, out4.contains("eyJhb"));
        assertFalse("must not leak password body: " + out4, out4.contains("aaaa"));
        assertTrue(out4.endsWith("…"));

        String explicitStraddle = "password=\"" + repeat('a', DiagnosticRedactor.MAX_RAW_SCAN_CHARS - 16) + "\" 482913";
        String out5 = DiagnosticRedactor.redactSingleLine(
                explicitStraddle, DiagnosticRedactor.MAX_SHELL_OUTPUT_CHARS, "482913");
        assertFalse("must not leak explicit secret prefix across scan cap: " + out5, out5.contains("482"));
        assertTrue(out5.endsWith("…"));
    }

    @Test
    public void redactsNewlineSeparatedAndMultilineQuotedSecretsWithoutExtraQuotes() {
        assertEquals("token= [REDACTED]", DiagnosticRedactor.sanitizeShellOutput("token=\nexampleSecret"));
        assertEquals("pairing_code: [REDACTED]", DiagnosticRedactor.sanitizeShellOutput("pairing_code:\n123456"));
        assertEquals("pairing code '[REDACTED]'", DiagnosticRedactor.sanitizeShellOutput("pairing code '123456'"));
        assertEquals("token=\"[REDACTED]\"", DiagnosticRedactor.sanitizeShellOutput("token=\"line1\nline2\""));
        assertEquals("token='[REDACTED]'", DiagnosticRedactor.sanitizeShellOutput("token='line1\nline2'"));
        assertEquals("token=\"[REDACTED]\"", DiagnosticRedactor.sanitizeShellOutput("token=\"line1\nline2"));
        assertEquals("uid=2000 exit=41", DiagnosticRedactor.sanitizeShellOutput("uid=2000 exit=41"));

        String escapedAndMultiline = "token=\"line1\\\"stillSecret\nline2\"\n"
                + "\\\"token\\\":\\\"escapedSecret99\\\"\n"
                + "--password\nCliPass99\n"
                + "--token\n\"cliLine1\ncliLine2\"\n"
                + "pairing code\n'998877'\n"
                + "配对码：\n654321\n"
                + "密码\n\"cnLine1\ncnLine2\"\n"
                + "Authorization:\nBearer headerTok123\n"
                + "Authorization: Bearer\ncontTok456\n"
                + "adb pair 127.0.0.1:37123\n482913\n"
                + "Use a standard ADB shell for this activation (uid=0)";
        String out = DiagnosticRedactor.sanitizeDetail(escapedAndMultiline);
        for (String leaked : new String[]{
                "line1", "stillSecret", "line2", "escapedSecret99", "CliPass99",
                "cliLine1", "cliLine2", "998877", "654321", "cnLine1", "cnLine2",
                "headerTok123", "contTok456", "482913"
        }) {
            assertFalse("must not leak " + leaked + ": " + out, out.contains(leaked));
        }
        assertTrue(out.contains("127.0.0.1:37123"));
        assertTrue(out.contains("Use a standard ADB shell for this activation (uid=0)"));
        assertEquals(out, DiagnosticRedactor.sanitizeDetail(out));
    }

    @Test
    public void handlesPathologicalLongInputsInLinearTimeWithoutStackOverflow() {
        String longDoubleQuoted = "password=\"" + repeat('a', 8000) + "\"";
        assertEquals("password=\"[REDACTED]\"", DiagnosticRedactor.sanitizeShellOutput(longDoubleQuoted));

        String oversizedDoubleQuoted = "password=\"" + repeat('a', 20000) + "\"";
        String redactedOversized = DiagnosticRedactor.sanitizeShellOutput(oversizedDoubleQuoted);
        assertFalse(redactedOversized.contains("aaaa"));
        assertEquals("password=\"[REDACTED]\"…", redactedOversized);

        String[] pathologicalInputs = {
                "password='" + repeat('a', 16000) + "'",
                "--token \"" + repeat('b', 16000) + "\"",
                "pairing code \"" + repeat('c', 16000) + "\"",
                "密码 \"" + repeat('d', 16000) + "\"",
                "basic " + repeat('A', 16000),
                "https://" + repeat("a:b", 5000),
                repeat('+', 16000),
                repeat("-----BEGIN PRIVATE KEY-----\n", 500),
                repeat("-----END PRIVATE KEY-----\n", 500),
                repeat("pair ", 3200),
                repeat("a_", 7000) + "token=secretTail"
        };

        long startNanos = System.nanoTime();
        for (String input : pathologicalInputs) {
            String out = DiagnosticRedactor.sanitizeShellOutput(input);
            assertNotNull(out);
            assertFalse("must not leak secretTail", out.contains("secretTail"));
            assertTrue("output must be bounded: " + out.length(),
                    out.length() <= DiagnosticRedactor.MAX_SHELL_OUTPUT_CHARS + 1);
        }
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000L;
        assertTrue("redaction must stay linear-time on pathological inputs, took " + elapsedMs + "ms",
                elapsedMs < 2000L);
    }

    @Test
    public void formatThrowableDetailSurvivesBrokenThrowableAccessors() {
        Throwable broken = new RuntimeException() {
            @Override
            public String getMessage() {
                throw new StackOverflowError("simulated message accessor failure");
            }

            @Override
            public synchronized Throwable getCause() {
                throw new IllegalStateException("simulated cause accessor failure");
            }
        };
        String detail = DiagnosticRedactor.formatThrowableDetail(broken, "123456");
        assertNotNull(detail);
        assertFalse(detail.isEmpty());
        assertFalse(detail.contains("123456"));
    }

    @Test
    public void preservesSafeDiagnosticMessagesAndIsIdempotent() {
        String[] safeMessages = {
                "Use a standard ADB shell for this activation (uid=0)",
                "Use a standard ADB shell for this activation (uid=1000)",
                "OpenWorkbench is not installed",
                "app_process is unavailable",
                "failed to connect to /127.0.0.1 (port 45567) after 12000ms",
                "basic authentication failed (exit_code=41, keycode=4)",
                "无线激活密钥格式不支持",
                "配对码需要 6 位数字",
                "本机启动命令未完成（41）：Use a standard ADB shell for this activation (uid=0)"
        };
        for (String msg : safeMessages) {
            assertEquals(msg, DiagnosticRedactor.sanitizeShellOutput(msg));
            assertEquals(msg, DiagnosticRedactor.sanitizeDetail(msg));
        }

        String once = DiagnosticRedactor.sanitizeShellOutput("token=abc123 uid=0");
        assertEquals("token=[REDACTED] uid=0", once);
        assertEquals(once, DiagnosticRedactor.sanitizeShellOutput(once));
        assertEquals(once, DiagnosticRedactor.sanitizeDetail(once));
    }

    @Test
    public void formatsThrowableChainWithExplicitSecretsMultilineAndStrictBounds() {
        ShellV2Result.ExitException root = new ShellV2Result.ExitException(
                41,
                "Authorization: Bearer topSecretToken123\nUse a standard ADB shell for this activation (uid=0)");
        IOException wrapper = new IOException(
                "SPAKE2 handshake rejected 482913 on peer adb-EXAMP123-AbCdEf\n"
                        + "-----BEGIN PRIVATE KEY-----\nMIIEvQIBADANBgkqhkiG9w0BAQEF",
                root);

        String detail = DiagnosticRedactor.formatThrowableDetail(wrapper, "482913", "adb-EXAMP123-AbCdEf");
        assertFalse(detail.contains("482913"));
        assertFalse(detail.contains("adb-EXAMP123-AbCdEf"));
        assertFalse(detail.contains("topSecretToken123"));
        assertFalse(detail.contains("MIIEvQIB"));
        assertTrue(detail.contains("IOException: SPAKE2 handshake rejected [REDACTED] on peer [REDACTED] [REDACTED]"));
        assertTrue(detail.contains("ExitException: 本机启动命令未完成（41）：Authorization: [REDACTED] Use a standard ADB shell for this activation (uid=0)"));

        // Verify strict bound across a deep chain of long messages.
        Throwable deep = new GeneralSecurityException("leaf secret=LeafSecret99 " + repeat('z', 600));
        for (int i = 0; i < 12; i++) {
            deep = new IOException("layer" + i + " token=Tok" + i + "Secret " + repeat('m', 500), deep);
        }
        String bounded = DiagnosticRedactor.formatThrowableDetail(deep);
        assertTrue("detail must be strictly bounded: len=" + bounded.length(),
                bounded.length() <= DiagnosticRedactor.MAX_DETAIL_CHARS + 1);
        assertTrue(bounded.endsWith("…"));
        assertFalse(bounded.contains("Tok0Secret"));
        assertFalse(bounded.contains("LeafSecret99"));
    }

    @Test
    public void handlesNullMessagesAndOversizedRawInputSafely() {
        assertEquals("IOException", DiagnosticRedactor.formatThrowableDetail(new IOException((String) null)));
        assertEquals("", DiagnosticRedactor.sanitizeShellOutput(null));
        assertEquals("", DiagnosticRedactor.sanitizeDetail("  \r\n\t "));

        String hugePem = "-----BEGIN PRIVATE KEY-----\n" + repeat("MIIEvQIBADANBgkqhkiG9w0BAQEFAASCBKcwggSj\n", 500);
        String redactedHuge = DiagnosticRedactor.sanitizeShellOutput(hugePem);
        assertFalse(redactedHuge.contains("MIIEvQIB"));
        assertTrue(redactedHuge.contains("[REDACTED]"));
        assertTrue(redactedHuge.endsWith("…"));

        String ansiSecret = "token=\u001b[31mAnsiSecret987\u001b[0m\nUse a standard ADB shell (uid=0)";
        String redactedAnsi = DiagnosticRedactor.sanitizeShellOutput(ansiSecret);
        assertFalse(redactedAnsi.contains("AnsiSecret987"));
        assertEquals("token=[REDACTED] Use a standard ADB shell (uid=0)", redactedAnsi);
    }

    private static String repeat(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }

    private static String repeat(String s, int count) {
        StringBuilder sb = new StringBuilder(s.length() * count);
        for (int i = 0; i < count; i++) sb.append(s);
        return sb.toString();
    }
}
