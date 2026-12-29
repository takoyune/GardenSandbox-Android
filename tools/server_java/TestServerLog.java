import com.takoyune.ServerLog;
import java.io.File;
import java.nio.file.Files;

/**
 * Unit tests for ServerLog: file creation, info/req/error logging,
 * rotation at 1 MB, readRecent truncation, and clear.
 */
public class TestServerLog {

    private static void check(boolean cond, String label) {
        if (!cond) throw new AssertionError("FAILED: " + label);
        System.out.println("ok - " + label);
    }

    public static void main(String[] args) throws Exception {
        File dir = Files.createTempDirectory("gs-server-log-test").toFile();
        ServerLog.init(dir, "TestDevice | Android 14");

        File logFile = ServerLog.getLogFile();
        check(logFile != null && logFile.exists(), "log file created");

        ServerLog.info("TEST", "hello world");
        ServerLog.req("POST", "/api/battle/start?token=secret", 12L);
        ServerLog.error("TEST", "boom", new IllegalStateException("sample"));

        String content = ServerLog.readRecent(4096);
        check(content.contains("TestDevice | Android 14"), "boot header written");
        check(content.contains("hello world"), "info line written");
        check(content.contains("POST /api/battle/start (12ms)"), "request logged");
        check(!content.contains("token=secret"), "query string stripped from request log");
        check(content.contains("IllegalStateException: sample"), "stack trace written");

        // Trigger 1 MB rotation
        String chunk = new String(new char[10_000]).replace('\0', 'x');
        for (int i = 0; i < 115; i++) {
            ServerLog.info("FILL", chunk);
        }
        File oldFile = new File(dir, "local_server.old.log");
        check(oldFile.exists() && oldFile.length() >= 1_048_576L, "rotated to local_server.old.log at 1 MB");

        String tail = ServerLog.readRecent(200);
        check(tail.length() <= 220 && tail.startsWith("...(truncated)"), "readRecent truncates cleanly");

        ServerLog.clear();
        check(!logFile.exists() && !oldFile.exists(), "clear deletes both current and old logs");

        dir.delete();
        System.out.println("ALL SERVER LOG TESTS PASSED!");
    }
}
