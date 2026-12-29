package com.takoyune;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pure-Java rolling diagnostic logger for the embedded local server.
 * Never logs credentials, session tokens, or personal data.
 */
public final class ServerLog {

    private static final long MAX_LOG_BYTES = 1_048_576L; // 1 MB
    private static File logFile = null;
    private static File oldLogFile = null;

    private ServerLog() {}

    public static synchronized void init(File logDir, String header) {
        if (logDir == null) return;
        try {
            if (!logDir.exists()) logDir.mkdirs();
            logFile = new File(logDir, "local_server.log");
            oldLogFile = new File(logDir, "local_server.old.log");
            if (header != null && !header.isEmpty()) {
                appendLine("INFO", "BOOT", header);
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized File getLogFile() {
        return logFile;
    }

    public static synchronized void info(String tag, String message) {
        appendLine("INFO", tag, message);
    }

    public static synchronized void req(String method, String path, long ms) {
        appendLine("HTTP", "REQ", method + " " + sanitizePath(path) + " (" + ms + "ms)");
    }

    public static synchronized void error(String tag, String message, Throwable t) {
        StringBuilder sb = new StringBuilder();
        sb.append(message != null ? message : "error");
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            String trace = sw.toString();
            if (trace.length() > 2000) trace = trace.substring(0, 2000) + "...";
            sb.append('\n').append(trace);
        }
        appendLine("ERROR", tag, sb.toString());
    }

    public static synchronized void clear() {
        if (logFile == null) return;
        try {
            if (logFile.exists()) logFile.delete();
            if (oldLogFile != null && oldLogFile.exists()) oldLogFile.delete();
        } catch (Throwable ignored) {
        }
    }

    public static synchronized String readRecent(int maxChars) {
        if (logFile == null || !logFile.exists()) {
            return "(log is empty)";
        }
        try (FileInputStream fis = new FileInputStream(logFile)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = fis.read(buf)) >= 0) {
                bos.write(buf, 0, n);
            }
            String text = new String(bos.toByteArray(), StandardCharsets.UTF_8);
            if (maxChars > 0 && text.length() > maxChars) {
                return "...(truncated)\n" + text.substring(text.length() - maxChars);
            }
            return text.isEmpty() ? "(log is empty)" : text;
        } catch (IOException e) {
            return "(failed to read log: " + e.getMessage() + ")";
        }
    }

    private static String sanitizePath(String path) {
        if (path == null) return "/";
        int q = path.indexOf('?');
        return q >= 0 ? path.substring(0, q) : path;
    }

    private static void appendLine(String level, String tag, String message) {
        if (logFile == null) return;
        try {
            rotateIfNeeded();
            String ts = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
            String line = ts + " [" + level + "] [" + tag + "] " + message + "\n";
            try (FileOutputStream fos = new FileOutputStream(logFile, true)) {
                fos.write(line.getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void rotateIfNeeded() {
        if (logFile == null || !logFile.exists() || logFile.length() < MAX_LOG_BYTES) return;
        if (oldLogFile != null) {
            if (oldLogFile.exists()) oldLogFile.delete();
            logFile.renameTo(oldLogFile);
        }
    }
}
