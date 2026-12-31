package com.takoyune;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pure-Java embedded HTTP/1.1 + MessagePack + CDN-caching PrivateServer on 127.0.0.1:5055.
 */
public final class LocalServer {

    public static final int PORT = 5055;
    private static final String UPSTREAM_CDN = "https://yeuv.rwmoju.com/";
    private static final String ASSETS_URL_BUNDLE = "69-71b17854-c4f7-4272-b037-23ca864b271d/BundleAssets/";
    private static final String STATIC_URL_DIR = "f99e9fcd-ac02-4eb2-9faa-4a32ba544f67/DirectAssets/";
    private static final long BASE_PUBLISH_TS = 1797481324L;
    private static final int MAX_BODY_BYTES = 32 * 1024 * 1024;

    private static volatile LocalServer instance;

    private final byte[] masterDataBytes;
    private volatile byte[] annotatedMasterBytes;
    private final AssetProvider assetProvider;
    private final SaveStore store;
    private final GameplayHandlers gameplay;
    private final TabAndEconomyHandlers tabAndEconomy;
    private final Set<Long> bundledSceneIds = new HashSet<>();
    private final File cdnCacheDir;
    private final ServerSocket serverSocket;
    private final ExecutorService pool = Executors.newFixedThreadPool(16, r -> {
        Thread t = new Thread(r, "TakoYune-Worker");
        t.setDaemon(true);
        return t;
    });

    public static synchronized void ensureStarted(AssetProvider assetProvider, File filesDir) throws IOException {
        ensureStarted(assetProvider, filesDir, new File(filesDir, "logs"), "unknown-device");
    }

    public static synchronized void ensureStarted(AssetProvider assetProvider, File filesDir, File logDir, String deviceInfo) throws IOException {
        if (instance != null && !instance.serverSocket.isClosed()) {
            return;
        }
        ServerLog.init(logDir, "Starting LocalServer | " + (deviceInfo != null ? deviceInfo : "unknown"));
        instance = new LocalServer(assetProvider, filesDir, PORT);
    }

    public static synchronized String readRecentLog(int maxChars) {
        return ServerLog.readRecent(maxChars);
    }

    public static synchronized void clearLog() {
        ServerLog.clear();
    }

    public static synchronized File getLogFile() {
        return ServerLog.getLogFile();
    }

    /** PR #6: clears only episode read marks + scene branches; leaves Tag 75 unlocked. */
    public static synchronized boolean resetEpisodeProgress() {
        if (instance == null || instance.store == null) return false;
        instance.store.resetEpisodeProgress();
        ServerLog.info("ACTION", "resetEpisodeProgress -> manualEpisodeProgress=true");
        return true;
    }

    /** Resets both episode read marks/branches and Main Quest Normal/Hard stages to 0. */
    public static synchronized boolean resetAllQuestsAndEpisodes() {
        if (instance == null || instance.store == null) return false;
        instance.store.resetAllQuestsAndEpisodes();
        ServerLog.info("ACTION", "resetAllQuestsAndEpisodes -> " + getMainQuestStatusSummary());
        return true;
    }

    /** Re-enables Unlock-All: marks every episode read and clears all Main Quest/Location stages. */
    public static synchronized boolean clearAllQuestsAndEpisodes() {
        if (instance == null || instance.store == null) return false;
        instance.store.clearAllQuestsAndEpisodes();
        ServerLog.info("ACTION", "clearAllQuestsAndEpisodes -> " + getMainQuestStatusSummary());
        return true;
    }

    /**
     * Validated snapshot of the save file for the Tools backup export, or
     * null when the server is not running or no valid save exists yet.
     * Export only; there is deliberately no import path here.
     */
    public static synchronized byte[] exportSaveSnapshot() {
        if (instance == null || instance.store == null) return null;
        byte[] snapshot = instance.store.exportSaveSnapshot();
        if (snapshot != null) {
            ServerLog.info("ACTION", "exportSaveSnapshot -> " + snapshot.length + " bytes");
        }
        return snapshot;
    }

    public static synchronized String getMainQuestStatusSummary() {
        if (instance == null || instance.store == null) return "";
        int[] p = instance.store.getMainQuestProgress();
        return "Normal: " + p[0] + "/" + p[1] + " | Hard: " + p[2] + "/" + p[3];
    }

    public interface AssetProvider {
        InputStream open(String relPath) throws IOException;
    }

    public LocalServer(AssetProvider assetProvider, File filesDir, int port) throws IOException {
        this.assetProvider = assetProvider;
        try (InputStream is = assetProvider.open("master_data.bin")) {
            this.masterDataBytes = MsgPack.readAllBytes(is);
        }
        this.cdnCacheDir = new File(filesDir, "cdn_cache");
        this.cdnCacheDir.mkdirs();

        File saveFile = new File(filesDir, "private_save.json");
        try (InputStream is = new java.io.ByteArrayInputStream(this.masterDataBytes)) {
            this.store = new SaveStore(is, saveFile);
        }
        this.gameplay = new GameplayHandlers(this.store);
        this.tabAndEconomy = new TabAndEconomyHandlers(this.store);
        loadScenesIndex();
        try {
            this.annotatedMasterBytes = this.store.buildAnnotatedMasterData(this.bundledSceneIds);
        } catch (IOException e) {
            this.annotatedMasterBytes = this.masterDataBytes;
        }

        this.serverSocket = new ServerSocket();
        this.serverSocket.setReuseAddress(true);
        this.serverSocket.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 64);

        int[] mq = this.store.getMainQuestProgress();
        ServerLog.info("BOOT", "Ready on 127.0.0.1:" + getPort()
            + " | master=" + this.store.masterVersion
            + " | chars=" + this.store.characters.size()
            + " | scenes=" + this.bundledSceneIds.size()
            + " | manualEp=" + this.store.manualEpisodeProgress
            + " | MQ=" + mq[0] + "/" + mq[1] + " hard=" + mq[2] + "/" + mq[3]);

        Thread acceptThread = new Thread(this::acceptLoop, "TakoYune-LocalServer");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    private void loadScenesIndex() {
        try (InputStream is = assetProvider.open("scenes_index.txt")) {
            String text = new String(MsgPack.readAllBytes(is), StandardCharsets.UTF_8);
            for (String line : text.split("\\r?\\n")) {
                String trimmed = line.trim();
                if (trimmed.endsWith(".bin")) {
                    trimmed = trimmed.substring(0, trimmed.length() - 4);
                }
                if (!trimmed.isEmpty()) {
                    try {
                        bundledSceneIds.add(Long.parseLong(trimmed));
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        } catch (IOException ignored) {
        }
    }

    public int getPort() {
        return serverSocket.getLocalPort();
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket client = serverSocket.accept();
                pool.execute(() -> handleClient(client));
            } catch (IOException e) {
                if (serverSocket.isClosed()) break;
            }
        }
    }

    private void handleClient(Socket sock) {
        try (Socket s = sock) {
            s.setSoTimeout(30_000);
            BufferedInputStream in = new BufferedInputStream(s.getInputStream());
            OutputStream out = s.getOutputStream();

            String requestLine = readLine(in);
            if (requestLine == null || requestLine.isEmpty()) return;
            String[] parts = requestLine.split(" ");
            if (parts.length < 2) return;

            String method = parts[0].toUpperCase(Locale.ROOT);
            String rawTarget = parts[1];
            int qIdx = rawTarget.indexOf('?');
            String path = qIdx >= 0 ? rawTarget.substring(0, qIdx) : rawTarget;
            String query = qIdx >= 0 ? rawTarget.substring(qIdx) : "";

            int contentLength = 0;
            boolean isChunked = false;
            boolean expectContinue = false;
            String hostHeader = null;
            String originHeader = null;
            String line;
            while ((line = readLine(in)) != null && !line.isEmpty()) {
                int colon = line.indexOf(':');
                if (colon > 0) {
                    String hName = line.substring(0, colon).trim().toLowerCase(Locale.ROOT);
                    String hVal = line.substring(colon + 1).trim();
                    if ("content-length".equals(hName)) {
                        try {
                            contentLength = Integer.parseInt(hVal);
                        } catch (NumberFormatException ignored) {
                        }
                    } else if ("transfer-encoding".equals(hName)
                        && hVal.toLowerCase(Locale.ROOT).contains("chunked")) {
                        isChunked = true;
                    } else if ("expect".equals(hName)
                        && hVal.toLowerCase(Locale.ROOT).contains("100-continue")) {
                        expectContinue = true;
                    } else if ("host".equals(hName)) {
                        hostHeader = hVal;
                    } else if ("origin".equals(hName)) {
                        originHeader = hVal;
                    }
                }
            }

            if (!isLocalHostHeader(hostHeader) || !isLocalOriginHeader(originHeader)) {
                sendResponse(out, 403, "text/plain", null, "Forbidden".getBytes(StandardCharsets.UTF_8), false);
                return;
            }

            if (expectContinue) {
                out.write("HTTP/1.1 100 Continue\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
                out.flush();
            }

            byte[] reqBody = new byte[0];
            if (isChunked) {
                reqBody = readChunkedBody(in);
            } else if (contentLength > 0 && contentLength <= MAX_BODY_BYTES) {
                reqBody = new byte[contentLength];
                int read = 0;
                while (read < contentLength) {
                    int n = in.read(reqBody, read, contentLength - read);
                    if (n < 0) break;
                    read += n;
                }
            }

            long t0 = System.currentTimeMillis();
            dispatch(method, path, query, reqBody, out);
            ServerLog.req(method, path, System.currentTimeMillis() - t0);
        } catch (Exception e) {
            ServerLog.error("HTTP", "Unhandled client error", e);
        }
    }

    private void dispatch(String method, String path, String query, byte[] reqBody, OutputStream out) throws IOException {
        String lower = path.toLowerCase(Locale.ROOT);
        while (lower.length() > 1 && lower.endsWith("/")) {
            lower = lower.substring(0, lower.length() - 1);
        }

        if ("GET".equals(method) && "/api/environment/envconfiguration".equals(lower)) {
            String base = "http://127.0.0.1:" + getPort();
            String json = "{\"result\":{"
                + "\"backendUrl\":\"" + base + "\","
                + "\"maintenanceUrl\":\"\","
                + "\"assetsUrl\":\"" + base + "/cdn/production-public/" + ASSETS_URL_BUNDLE + "\","
                + "\"isDebugMode\":false,"
                + "\"isAdult\":true,"
                + "\"staticContentUrl\":\"" + base + "/cdn/production-public/" + STATIC_URL_DIR + "\","
                + "\"masterDataUrl\":\"" + base + "/cdn/production-private/\","
                + "\"paymentHandlerUrl\":\"\","
                + "\"isMaintenance\":false,"
                + "\"contactFormUrl\":\"\","
                + "\"appId\":\"283\","
                + "\"isSandbox\":false,"
                + "\"isSubscription\":false"
                + "}}";
            sendResponse(out, 200, "application/json; charset=utf-8", null, json.getBytes(StandardCharsets.UTF_8));
            return;
        }

        if ("POST".equals(method) && "/api/account/erolabs/auth".equals(lower)) {
            Object[] res = new Object[] {
                new Object[] { 1, "local-auth-token", false },
                false,
                true,
                (int) SaveStore.WORLD_MASTER_ID,
                SaveStore.USER_CODE,
                true,
                store.playerRank,
                false,
                null,
                null
            };
            sendMsgPackOk(out, res);
            return;
        }

        if ("GET".equals(method) && "/api/worlds".equals(lower)) {
            Object[] ownUser = new Object[] {
                SaveStore.USER_NAME,
                store.playerRank,
                13505L,
                store.getFirstCharMasterIdOrDefault(),
                null,
                10001L
            };
            Object[] world = new Object[] { 1, 0, SaveStore.WORLD_MASTER_ID, "World 01-02", null, ownUser };
            Object[] group = new Object[] { 1, 0, "World 01", null, new Object[] { world } };
            Object[] res = new Object[] { new Object[] { group }, 1, null };
            sendMsgPackOk(out, res);
            return;
        }

        if ("POST".equals(method) && lower.startsWith("/api/worlds/") && lower.endsWith("/login")) {
            sendMsgPackOk(out, new Object[] { 1, "local-session-token", false });
            return;
        }

        if ("GET".equals(method) && "/api/data/master".equals(lower)) {
            int localCount = bundledSceneIds.size();
            String ver = "local_7_" + localCount;
            long publishTs = BASE_PUBLISH_TS + localCount + 7L;
            sendMsgPackOk(out, new Object[] { "local/master_data.bin", "", ver, publishTs });
            return;
        }

        if ("GET".equals(method) && "/api/data/user".equals(lower)) {
            sendMsgPackOk(out, store.getUserDataObjects());
            return;
        }

        if ("GET".equals(method) && "/api/home/soundtrack/configuration".equals(lower)) {
            sendMsgPackOk(out, store.getHomeSoundtrackRandomIds());
            return;
        }

        if ("GET".equals(method) && lower.startsWith("/api/episode/scenes/") && lower.endsWith("/datasource")) {
            long sceneId = parseFirstLongInPath(lower);
            if (bundledSceneIds.contains(sceneId)) {
                sendMsgPackOk(out, new Object[] { "local/scenes/" + sceneId + ".bin" });
                return;
            }
            try (InputStream is = assetProvider.open("scenes/" + sceneId + ".bin")) {
                if (is != null) {
                    sendMsgPackOk(out, new Object[] { "local/scenes/" + sceneId + ".bin" });
                    return;
                }
            } catch (IOException notBundled) {
                // Fall through to empty scene
            }
            sendMsgPackOk(out, new Object[] { "local/empty_scene/" + sceneId + ".bin" });
            return;
        }

        if ("POST".equals(method) && "/api/episodes/read".equals(lower)) {
            Object[] present = new Object[0];
            try {
                byte[] body = MsgPack.gunzipIfNeeded(reqBody);
                Object decoded = MsgPack.decode(body);
                if (decoded instanceof List<?> && ((List<?>) decoded).size() >= 2) {
                    List<?> arr = (List<?>) decoded;
                    boolean isSequenceUpdate = arr.get(0) instanceof Boolean && (Boolean) arr.get(0);
                    long epId = arr.get(1) instanceof Number ? ((Number) arr.get(1)).longValue() : 0L;
                    long locId = (arr.size() >= 3 && arr.get(2) instanceof Number)
                        ? ((Number) arr.get(2)).longValue() : 0L;
                    store.markEpisodeRead(epId, locId);
                    if (isSequenceUpdate) {
                        Object[] locEntry = store.advanceLocationForEpisode(epId, locId);
                        if (locEntry != null) present = new Object[] { locEntry };
                    }
                }
            } catch (Exception ignored) {
            }
            sendMsgPackOk(out, new Object[] { true }, present, new Object[0]);
            return;
        }

        if ("POST".equals(method) && lower.startsWith("/api/episodes/") && lower.endsWith("/read")) {
            long epId = parseFirstLongInPath(lower);
            if (epId > 0) store.markEpisodeRead(epId);
            sendMsgPackOk(out, new Object[] { true });
            return;
        }

        if ("POST".equals(method) && "/api/tutorial/progress".equals(lower)) {
            sendMsgPackOk(out, new Object[0]);
            return;
        }

        if ("POST".equals(method) && "/api/inboxes/check".equals(lower)) {
            sendMsgPackOk(out, new Object[] { false });
            return;
        }

        // Delegate Tier 2 Gameplay & Tab/Economy/SignalR handlers
        if (gameplay.tryHandle(method, lower, query, reqBody, out)) {
            return;
        }
        if (tabAndEconomy.tryHandle(method, lower, query, reqBody, out)) {
            return;
        }

        // ---- Circle & Circle Battle ----
        if ("GET".equals(method) && "/api/circle/current-status".equals(lower)) {
            sendMsgPackOk(out, new Object[] { 1, "LOCALCRC01", null });
            return;
        }
        if (("/api/circle/my-circle".equals(lower) || "/api/circle/search".equals(lower))) {
            sendMsgPackOk(out, createCircleResult());
            return;
        }
        if ("GET".equals(method) && "/api/circle/available-thumbnails".equals(lower)) {
            sendMsgPackOk(out, new Object[] { new long[] { 1L }, new long[] { 1L, 2L, 3L } });
            return;
        }
        if ("GET".equals(method) && "/api/circle/members".equals(lower)) {
            long firstChar = store.getFirstCharMasterIdOrDefault();
            Object[] member = new Object[] {
                1L, SaveStore.USER_CODE, SaveStore.USER_NAME, store.playerRank,
                null, 13505L, firstChar, null, MsgPack.DateTimeOffsetUtc.now(),
                500000L, 1, 0, true, firstChar, 5,
                null, null, null, null, null, 10001L
            };
            sendMsgPackOk(out, new Object[] { member });
            return;
        }
        if ("GET".equals(method) && ("/api/circle/recommendations".equals(lower)
            || "/api/circle/recommendations-from-tags".equals(lower)
            || "/api/circle/invitations".equals(lower)
            || "/api/circle/invited-members".equals(lower)
            || "/api/circle/requests".equals(lower)
            || "/api/circle-rankings".equals(lower)
            || "/api/circle-battle-rankings".equals(lower))) {
            sendMsgPackOk(out, new Object[0]);
            return;
        }
        if ("GET".equals(method) && lower.startsWith("/api/circle-battle/") && lower.endsWith("/check")) {
            sendMsgPackOk(out, new Object[] { null });
            return;
        }
        if ("POST".equals(method) && "/api/circle-battle/get".equals(lower)) {
            sendMsgPackOk(out, new Object[] { 1, 1.0f, null, null, 1L, 0.0f, 0, null, 1L, false, null });
            return;
        }
        if ("POST".equals(method) && "/api/circle-battle/get/reward".equals(lower)) {
            sendMsgPackOk(out, new Object[] { new Object[0], new Object[0], new Object[0] });
            return;
        }
        if ("GET".equals(method) && lower.startsWith("/api/circle-battle/") && lower.endsWith("/ranking/incircle")) {
            long firstChar = store.getFirstCharMasterIdOrDefault();
            Object[] u = new Object[] {
                SaveStore.USER_CODE, SaveStore.USER_NAME, 0L, 0.0f,
                13505L, firstChar, null, true, 10001L
            };
            sendMsgPackOk(out, new Object[] { u });
            return;
        }

        if (lower.startsWith("/cdn/")) {
            handleCdn(method, path.substring(5), query, out);
            return;
        }

        if (lower.startsWith("/api/")) {
            if (shouldReturnBooleanFallback(method, lower)) {
                sendMsgPackOk(out, new Object[] { true });
            } else {
                sendMsgPackOk(out, new Object[0]);
            }
            return;
        }

        sendResponse(out, 404, "text/plain", null, "Not Found".getBytes(StandardCharsets.UTF_8));
    }

    private static Object[] createCircleResult() {
        return new Object[] {
            "LOCALCRC01", 1, 0, 0, 1,
            "Local Brigade", "Local Private Circle", "Welcome!",
            1, 1L, 1L, null,
            0, 0, 0, 0
        };
    }

    private void handleCdn(String method, String relPath, String query, OutputStream out) throws IOException {
        boolean isHead = "HEAD".equals(method);
        String decoded;
        try {
            decoded = URLDecoder.decode(relPath, "UTF-8");
        } catch (Exception e) {
            sendResponse(out, 400, "text/plain", null, "Invalid path".getBytes(StandardCharsets.UTF_8), isHead);
            return;
        }
        String lower = decoded.toLowerCase(Locale.ROOT);
        if ("production-private/local/master_data.bin".equals(lower)) {
            byte[] payload = annotatedMasterBytes != null ? annotatedMasterBytes : masterDataBytes;
            String enc = isGzipped(payload) ? "gzip" : null;
            sendResponse(out, 200, "application/octet-stream", enc, payload, isHead);
            return;
        }

        if (lower.startsWith("production-private/local/scenes/") && lower.endsWith(".bin")) {
            long sceneId = parseFirstLongInPath(lower);
            try (InputStream is = assetProvider.open("scenes/" + sceneId + ".bin")) {
                byte[] sceneBytes = MsgPack.readAllBytes(is);
                String enc = isGzipped(sceneBytes) ? "gzip" : null;
                sendResponse(out, 200, "application/octet-stream", enc, sceneBytes, isHead);
                return;
            } catch (IOException e) {
                sendResponse(out, 404, "text/plain", null, new byte[0], isHead);
                return;
            }
        }

        if (lower.startsWith("production-private/local/empty_scene/") && lower.endsWith(".bin")) {
            long sceneId = parseFirstLongInPath(lower);
            String cfg = "{\"Phrase\":{\"SpeakerName\":\"Missing Scene\",\"Text\":\"This scene's .bin file (ID "
                + sceneId
                + ") has not been contributed yet. Help preserve it at github.com/takoyune/GardenSandbox-Scenes! Tap Skip to continue.\"}}";
            byte[] payload = MsgPack.encode(new Object[] { new Object[] { 1, sceneId, null, null, cfg } });
            sendResponse(out, 200, "application/octet-stream", null, payload, isHead);
            return;
        }

        if (lower.startsWith("production-private/local/")) {
            sendResponse(out, 404, "text/plain", null, new byte[0], isHead);
            return;
        }

        if (decoded.contains("..") || decoded.contains("\\") || decoded.startsWith("/") || decoded.indexOf('\0') >= 0) {
            sendResponse(out, 400, "text/plain", null, "Invalid path".getBytes(StandardCharsets.UTF_8), isHead);
            return;
        }

        File cached = new File(cdnCacheDir, decoded);
        String cacheRoot = cdnCacheDir.getCanonicalPath() + File.separator;
        if (!cached.getCanonicalPath().startsWith(cacheRoot)) {
            sendResponse(out, 400, "text/plain", null, "Invalid path".getBytes(StandardCharsets.UTF_8), isHead);
            return;
        }

        if (cached.isFile()) {
            byte[] bytes;
            try (FileInputStream fis = new FileInputStream(cached)) {
                bytes = MsgPack.readAllBytes(fis);
            }
            if (isValidBundleOrAsset(decoded, bytes)) {
                String ct = lower.contains(".json") ? "application/json" : "application/octet-stream";
                String enc = isGzipped(bytes) ? "gzip" : null;
                ServerLog.info("CDN", "HIT 200 " + decoded + " (" + bytes.length + "B)");
                sendResponse(out, 200, ct, enc, bytes, isHead);
                return;
            }
            cached.delete();
        }

        if (isHead) {
            sendResponse(out, 404, "text/plain", null, new byte[0], true);
            return;
        }

        // Fetch from upstream CDN and cache atomically after integrity check
        try {
            URL url = new URL(UPSTREAM_CDN + relPath + query);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(20_000);
            conn.setRequestProperty("Accept-Encoding", "identity");
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                long declaredLen = conn.getContentLengthLong();
                byte[] bytes;
                try (InputStream is = conn.getInputStream()) {
                    bytes = MsgPack.readAllBytes(is);
                }
                if (declaredLen >= 0 && bytes.length != declaredLen) {
                    sendResponse(out, 502, "text/plain", null, "Incomplete upstream response".getBytes(StandardCharsets.UTF_8), false);
                    return;
                }
                if (isValidBundleOrAsset(decoded, bytes)) {
                    File parent = cached.getParentFile();
                    if (parent != null) parent.mkdirs();
                    File tmp = new File(parent, cached.getName() + "." + UUID.randomUUID() + ".tmp");
                    try (FileOutputStream fos = new FileOutputStream(tmp)) {
                        fos.write(bytes);
                    }
                    if (!cached.exists()) {
                        tmp.renameTo(cached);
                    } else {
                        tmp.delete();
                    }
                }
                String ct = lower.contains(".json") ? "application/json" : "application/octet-stream";
                String enc = isGzipped(bytes) ? "gzip" : null;
                ServerLog.info("CDN", "MISS 200 " + decoded + " (" + bytes.length + "B)");
                sendResponse(out, 200, ct, enc, bytes, false);
                return;
            }
            ServerLog.info("CDN", "MISS " + code + " " + decoded);
            sendResponse(out, code, "text/plain", null, new byte[0], false);
        } catch (IOException e) {
            ServerLog.info("CDN", "MISS 502 " + decoded + " (" + e.getMessage() + ")");
            sendResponse(out, 502, "text/plain", null, "Upstream unreachable".getBytes(StandardCharsets.UTF_8), false);
        }
    }

    static boolean isValidBundleOrAsset(String relPath, byte[] bytes) {
        if (bytes == null || bytes.length == 0) return false;
        String lower = relPath.toLowerCase(Locale.ROOT);
        if (!lower.endsWith(".bundle")) return true;
        // UnityFS header: "UnityFS\0" + u32 formatVersion + cstr unityVersion + cstr generatorVersion + u64 big-endian fileSize
        if (bytes.length < 32) return false;
        byte[] magic = { 'U', 'n', 'i', 't', 'y', 'F', 'S', 0 };
        for (int i = 0; i < magic.length; i++) {
            if (bytes[i] != magic[i]) return false;
        }
        int p = 8 + 4; // skip formatVersion
        while (p < bytes.length && bytes[p] != 0) p++;
        p++; // skip NUL
        while (p < bytes.length && bytes[p] != 0) p++;
        p++; // skip NUL
        if (p + 8 > bytes.length) return false;
        long declared = 0L;
        for (int i = 0; i < 8; i++) {
            declared = (declared << 8) | (bytes[p + i] & 0xFFL);
        }
        return declared == bytes.length;
    }

    private static byte[] readChunkedBody(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(256);
        while (true) {
            String sizeLine = readLine(in);
            if (sizeLine == null) break;
            int semi = sizeLine.indexOf(';');
            if (semi >= 0) sizeLine = sizeLine.substring(0, semi);
            int chunkSize;
            try {
                chunkSize = Integer.parseInt(sizeLine.trim(), 16);
            } catch (NumberFormatException e) {
                break;
            }
            if (chunkSize <= 0) {
                // drain trailing headers
                while (true) {
                    String trailer = readLine(in);
                    if (trailer == null || trailer.isEmpty()) break;
                }
                break;
            }
            if (bos.size() + chunkSize > MAX_BODY_BYTES) {
                throw new IOException("Chunked request body exceeds limit");
            }
            byte[] buf = new byte[Math.min(chunkSize, 16384)];
            int rem = chunkSize;
            while (rem > 0) {
                int n = in.read(buf, 0, Math.min(buf.length, rem));
                if (n < 0) return bos.toByteArray();
                bos.write(buf, 0, n);
                rem -= n;
            }
            readLine(in); // CRLF after chunk
        }
        return bos.toByteArray();
    }

    private static boolean shouldReturnBooleanFallback(String method, String lowerPath) {
        if (lowerPath.endsWith("/read") || lowerPath.endsWith("/accept") || lowerPath.endsWith("/view")
            || lowerPath.endsWith("/viewed") || lowerPath.endsWith("/openviewed")
            || lowerPath.endsWith("/tutorialviewed") || lowerPath.endsWith("/setfirstviewed")) {
            return true;
        }
        if (!"POST".equals(method)) return false;
        return !(lowerPath.endsWith("/list") || lowerPath.endsWith("/images")
            || lowerPath.endsWith("/recommendations") || lowerPath.endsWith("/invitations")
            || lowerPath.endsWith("/requests") || lowerPath.endsWith("/members"));
    }

    static Object[] receivedThing(int type, long id, int qty) {
        return new Object[] { type, id, qty, null, null, null, false };
    }

    static long parseFirstLongInPath(String path) {
        for (String seg : path.split("/")) {
            if (seg.endsWith(".bin")) {
                seg = seg.substring(0, seg.length() - 4);
            }
            if (!seg.isEmpty()) {
                boolean digits = true;
                for (int i = 0; i < seg.length(); i++) {
                    if (!Character.isDigit(seg.charAt(i))) { digits = false; break; }
                }
                if (digits) {
                    try { return Long.parseLong(seg); } catch (NumberFormatException ignored) {}
                }
            }
        }
        return 0L;
    }

    private static boolean isGzipped(byte[] b) {
        return b.length >= 2 && (b[0] & 0xFF) == 0x1F && (b[1] & 0xFF) == 0x8B;
    }

    static void sendMsgPackOk(OutputStream out, Object result) throws IOException {
        byte[] body = MsgPack.encodeEnvelope(result);
        sendResponse(out, 200, "application/vnd.msgpack", null, body, false);
    }

    static void sendMsgPackOk(OutputStream out, Object result, Object present, Object deleted) throws IOException {
        byte[] body = MsgPack.encodeEnvelope(result, present, deleted);
        sendResponse(out, 200, "application/vnd.msgpack", null, body, false);
    }

    static void sendResponse(OutputStream out, int status, String contentType, String contentEncoding, byte[] body)
        throws IOException {
        sendResponse(out, status, contentType, contentEncoding, body, false);
    }

    static void sendResponse(OutputStream out, int status, String contentType, String contentEncoding, byte[] body, boolean headOnly)
        throws IOException {
        String reason = status == 200 ? "OK" : (status == 404 ? "Not Found" : "Error");
        StringBuilder hdr = new StringBuilder();
        hdr.append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n");
        hdr.append("Content-Type: ").append(contentType).append("\r\n");
        if (contentEncoding != null) {
            hdr.append("Content-Encoding: ").append(contentEncoding).append("\r\n");
        }
        hdr.append("Content-Length: ").append(body.length).append("\r\n");
        hdr.append("Connection: close\r\n\r\n");
        out.write(hdr.toString().getBytes(StandardCharsets.US_ASCII));
        if (!headOnly && body.length > 0) {
            out.write(body);
        }
        out.flush();
    }

    private static boolean isLocalHostHeader(String host) {
        if (host == null || host.isEmpty()) return true;
        String h = host.toLowerCase(Locale.ROOT).trim();
        int colon = h.lastIndexOf(':');
        if (colon > 0 && !h.endsWith("]")) {
            h = h.substring(0, colon);
        }
        return "127.0.0.1".equals(h) || "localhost".equals(h) || "[::1]".equals(h);
    }

    private static boolean isLocalOriginHeader(String origin) {
        if (origin == null || origin.isEmpty()) return true;
        String o = origin.toLowerCase(Locale.ROOT).trim();
        return o.startsWith("http://127.0.0.1") || o.startsWith("http://localhost")
            || o.startsWith("https://127.0.0.1") || o.startsWith("https://localhost");
    }

    private static String readLine(InputStream in) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream(128);
        int b;
        while ((b = in.read()) != -1) {
            if (b == '\n') break;
            if (b != '\r') bos.write(b);
        }
        if (b == -1 && bos.size() == 0) return null;
        return bos.toString("US-ASCII");
    }
}
