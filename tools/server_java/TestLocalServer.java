import com.takoyune.LocalServer;
import java.io.File;
import java.io.FileInputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class TestLocalServer {
    private static int check(String method, String url, byte[] body, int expectedStatus) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setRequestMethod(method);
        if (body != null) {
            conn.setDoOutput(true);
            conn.setRequestProperty("Content-Type", "application/vnd.msgpack");
            try (OutputStream os = conn.getOutputStream()) {
                os.write(body);
            }
        }
        int code = conn.getResponseCode();
        byte[] resp;
        try {
            resp = conn.getInputStream().readAllBytes();
        } catch (Exception e) {
            resp = conn.getErrorStream() != null ? conn.getErrorStream().readAllBytes() : new byte[0];
        }
        if (code != expectedStatus) {
            throw new AssertionError(method + " " + url + " expected " + expectedStatus + " got " + code);
        }
        System.out.println(method + " " + url.replaceFirst("^http://127\\.0\\.0\\.1:\\d+", "")
            + " -> " + code + " | bytes=" + resp.length);
        return resp.length;
    }

    public static void main(String[] args) throws Exception {
        final String scenesDir = args.length > 1 ? args[1] : "local/scenes";
        LocalServer srv = new LocalServer(
            relPath -> {
                if ("master_data.bin".equals(relPath)) return new FileInputStream(args[0]);
                if ("scenes_index.txt".equals(relPath)) return new FileInputStream(new File(scenesDir, "scenes_index.txt"));
                File alt = new File(scenesDir, relPath.replace("scenes/", ""));
                return new FileInputStream(alt);
            },
            new File("build/test_java"),
            0 // ephemeral port
        );
        String base = "http://127.0.0.1:" + srv.getPort();

        // Tier 1 core
        check("GET", base + "/api/Environment/EnvConfiguration", null, 200);
        check("GET", base + "/api/data/master", null, 200);
        check("GET", base + "/api/data/user", null, 200);
        check("GET", base + "/cdn/production-private/local/master_data.bin", null, 200);
        check("HEAD", base + "/cdn/production-private/local/master_data.bin", null, 200);
        check("GET", base + "/cdn/production-private/local/unknown.bin", null, 404);
        check("GET", base + "/cdn/%2e%2e/secret.txt", null, 400);

        // Tier 2 gameplay & tabs
        check("POST", base + "/api/battle/start", new byte[0], 200);
        check("POST", base + "/api/maze/1/start", new byte[0], 200);
        check("POST", base + "/api/maze/1/command", new byte[0], 200);
        check("POST", base + "/api/maze/1/query", new byte[0], 200);
        check("POST", base + "/api/mg-battle/decide-opponents", new byte[0], 200);
        check("POST", base + "/api/mg-battle/start", new byte[0], 200);
        check("POST", base + "/api/exchange/exchangeThing?mExchangeThingId=10001", new byte[0], 200);
        check("POST", base + "/api/gachas/13/roll", new byte[0], 200);
        check("POST", base + "/api/modules/gears/customAndLockSetting", new byte[0], 200);
        check("POST", base + "/api/modules/1/gears/accept", new byte[0], 200);
        check("GET", base + "/api/rankings", null, 200);
        check("GET", base + "/api/grand-prix/get-battle-info", null, 200);
        check("GET", base + "/api/friends", null, 200);
        check("GET", base + "/api/announcements/articles", null, 200);
        check("GET", base + "/api/flashes", null, 200);
        check("GET", base + "/api/party/beforeBattle", null, 200);

        // Regression check: skill/OS levelup must NOT be swallowed by /api/character/{id}/levelup
        check("POST", base + "/api/character/skills/100201/10020101/levelup", new byte[0], 200);
        check("POST", base + "/api/character/100201/operatingSystem/levelUp", new byte[0], 200);

        // Tier 3 realtime & removed choices check
        check("POST", base + "/realtime/negotiate", new byte[0], 200);
        check("GET", base + "/sandbox/choices", null, 404);
        check("GET", base + "/sandbox/choices-ui", null, 404);

        // Security: reject non-local Origin header using raw socket (HttpURLConnection strips Origin)
        try (java.net.Socket s = new java.net.Socket("127.0.0.1", srv.getPort())) {
            s.getOutputStream().write((
                "GET /api/data/master HTTP/1.1\r\n" +
                "Host: 127.0.0.1:" + srv.getPort() + "\r\n" +
                "Origin: https://evil.example\r\n" +
                "Connection: close\r\n\r\n"
            ).getBytes(StandardCharsets.US_ASCII));
            s.getOutputStream().flush();
            String respLine = new String(s.getInputStream().readAllBytes(), StandardCharsets.US_ASCII).split("\r\n")[0];
            if (!respLine.contains(" 403 ")) {
                throw new AssertionError("Expected 403 for non-local Origin, got: " + respLine);
            }
            System.out.println("GET /api/data/master (bad Origin) -> " + respLine);
        }

        // Check EnvConfiguration URL points to 1.0.81 bundle
        HttpURLConnection c1 = (HttpURLConnection) new URL(base + "/api/Environment/EnvConfiguration").openConnection();
        String envJson = new String(c1.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        if (!envJson.contains("67-erolabs-b744f9ad-5529-4c11-aab3-006b45a52117")) {
            throw new AssertionError("EnvConfiguration missing 1.0.81 assetsUrl: " + envJson);
        }
        System.out.println("ALL ENDPOINT SMOKE TESTS PASSED!");
        System.exit(0);
    }
}
