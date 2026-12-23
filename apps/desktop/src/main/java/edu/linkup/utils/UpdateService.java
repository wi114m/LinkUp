package edu.linkup.utils;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import javafx.application.Platform;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.prefs.Preferences;
import java.util.zip.ZipFile;

/**
 * Оновлення LinkUp v2.
 * <ul>
 *   <li>Перевірка на старті й кожні 4 години; вручну — з налаштувань.</li>
 *   <li>Семантичне порівняння версій (1.10.0 &gt; 1.9.0), канали stable/beta, поступове розгортання (rollout %).</li>
 *   <li>Звичайне оновлення не блокує роботу: тихо завантажується у фоні й чекає «Перезапустити» або закриття програми.
 *       Критичне (або нижче за min_supported) — примусове вікно.</li>
 *   <li>Завантаження з докачуванням (Range), повторами, швидкістю/ETA; перевірка розміру, SHA-256 і що це справжній JAR.</li>
 *   <li>Встановлення: скрипт чекає, поки процес завершиться, робить резервну копію, підміняє JAR, при збої відкочує,
 *       перезапускає. Після запуску нової версії — «Оновлено до X» і прибирання резервної копії.</li>
 * </ul>
 */
public final class UpdateService {

    /** Поточна версія клієнта. Підвищувати перед кожним релізом. */
    public static final String CURRENT_VERSION = "1.7.0";

    public enum State { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, DOWNLOADING, READY, INSTALLING, ERROR }

    public record Release(long id, String version, String notes, String url, boolean critical, String sha256,
                          long size, String minSupported, String channel, int rollout, LocalDateTime createdAt) {}

    private static final String SUPABASE_URL = "https://xaamrjtilqulkgnyearz.supabase.co";
    private static final String ANON = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6InhhYW1yanRpbHF1bGtnbnllYXJ6Iiwicm9sZSI6ImFub24iLCJpYXQiOjE3Njg0MDM2OTUsImV4cCI6MjA4Mzk3OTY5NX0.pfcSp-qwGyAfo-KQL0NqgGFB25phsOdOacg-w4PH7eA";
    private static final long CHECK_EVERY_HOURS = 4;
    private static final int MAX_RETRIES = 3;

    private static final UpdateService INSTANCE = new UpdateService();
    public static UpdateService get() { return INSTANCE; }

    private final HttpClient http = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final ObjectMapper json = new ObjectMapper();
    private final Preferences prefs = Preferences.userNodeForPackage(UpdateService.class);
    private final List<Consumer<UpdateService>> listeners = new CopyOnWriteArrayList<>();
    private final Path dir = Path.of(System.getProperty("user.home"), ".linkup", "updates");

    private volatile State state = State.IDLE;
    private volatile Release latest;
    private volatile List<Release> changelog = List.of();
    private volatile boolean forced;
    private volatile String error;
    private volatile LocalDateTime lastCheck;
    private volatile long downloaded, total;
    private volatile double speed;          // байт/с (згладжено)
    private volatile boolean cancel;
    private volatile Path readyFile;
    private volatile boolean installOnExit;
    private ScheduledExecutorService scheduler;
    private Consumer<UpdateService> forcedHandler;   // показати примусове вікно
    private Consumer<UpdateService> readyHandler;    // підказка «оновлення готове»

    private UpdateService() {}

    // ───────────────────────── стан ─────────────────────────

    public State state() { return state; }
    public Release latest() { return latest; }
    public List<Release> changelog() { return changelog; }
    public boolean isForced() { return forced; }
    public String error() { return error; }
    public LocalDateTime lastCheck() { return lastCheck; }
    public long downloaded() { return downloaded; }
    public long total() { return total; }
    public double speed() { return speed; }
    public boolean installOnExitScheduled() { return installOnExit; }
    public double progress() { return total > 0 ? Math.min(1, (double) downloaded / total) : -1; }
    public boolean updateAvailable() { return state == State.AVAILABLE || state == State.DOWNLOADING || state == State.READY; }

    public boolean autoDownload() { return prefs.getBoolean("auto", true); }
    public void setAutoDownload(boolean v) { prefs.putBoolean("auto", v); }
    public boolean betaChannel() { return prefs.getBoolean("beta", false); }
    public void setBetaChannel(boolean v) { prefs.putBoolean("beta", v); }

    public void addListener(Consumer<UpdateService> l) { listeners.add(l); }
    public void removeListener(Consumer<UpdateService> l) { listeners.remove(l); }
    public void onForced(Consumer<UpdateService> h) { forcedHandler = h; }
    public void onReady(Consumer<UpdateService> h) { readyHandler = h; }

    private void set(State s) {
        state = s;
        fire();
    }

    private void fire() {
        Runnable r = () -> { for (Consumer<UpdateService> l : listeners) { try { l.accept(this); } catch (Exception ignored) { } } };
        if (Platform.isFxApplicationThread()) r.run(); else Platform.runLater(r);
    }

    // ───────────────────────── запуск ─────────────────────────

    /** Один раз на старті: перевірка зараз + кожні 4 години. Повторні виклики ігноруються. */
    public synchronized void start() {
        if (scheduler != null) return;
        scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "updates");
            t.setDaemon(true);
            return t;
        });
        scheduler.schedule(this::cleanupAfterUpdate, 30, TimeUnit.SECONDS);
        scheduler.scheduleWithFixedDelay(() -> check(false), 3, CHECK_EVERY_HOURS * 3600, TimeUnit.SECONDS);
    }

    /** Перевірити зараз (manual — з налаштувань: ігнорує «пропустити версію» і rollout). */
    public void checkAsync(boolean manual) {
        Thread t = new Thread(() -> check(manual), "update-check");
        t.setDaemon(true);
        t.start();
    }

    private synchronized void check(boolean manual) {
        if (state == State.DOWNLOADING || state == State.INSTALLING) return;
        State before = state;
        set(State.CHECKING);
        try {
            List<Release> all = fetchReleases();
            lastCheck = LocalDateTime.now();
            String skipped = prefs.get("skip", "");
            int bucket = rolloutBucket();
            List<Release> newer = new ArrayList<>();
            for (Release r : all) {
                if (compare(r.version(), CURRENT_VERSION) <= 0) continue;
                if (!manual && r.rollout() < 100 && bucket >= r.rollout()) continue;
                newer.add(r);
            }
            newer.sort(Comparator.comparing(Release::version, UpdateService::compare).reversed());
            if (newer.isEmpty()) {
                latest = null;
                changelog = all.stream().filter(r -> compare(r.version(), CURRENT_VERSION) == 0).toList();
                forced = false;
                set(State.UP_TO_DATE);
                return;
            }
            Release top = newer.get(0);
            boolean mustUpdate = newer.stream().anyMatch(Release::critical)
                    || (top.minSupported() != null && compare(CURRENT_VERSION, top.minSupported()) < 0);
            if (!manual && !mustUpdate && top.version().equals(skipped)) {
                latest = null;
                set(State.UP_TO_DATE);
                return;
            }
            latest = top;
            changelog = newer;
            forced = mustUpdate;
            // вже завантажено й перевірено раніше?
            Path f = targetFile(top);
            if (Files.exists(f) && verify(f, top)) {
                readyFile = f;
                set(State.READY);
                announceReady();
            } else {
                set(State.AVAILABLE);
                if (forced && forcedHandler != null) Platform.runLater(() -> forcedHandler.accept(this));
                else if (autoDownload() && canInstall()) downloadAsync();
            }
        } catch (Exception e) {
            error = e.getMessage();
            lastCheck = LocalDateTime.now();
            System.err.println("[updates] check: " + e.getMessage());
            // фонова перевірка без мережі — не лякаємо помилкою
            set(manual ? State.ERROR : (before == State.CHECKING ? State.IDLE : before));
        }
    }

    private List<Release> fetchReleases() throws Exception {
        String channels = betaChannel() ? "in.(stable,beta)" : "eq.stable";
        String url = SUPABASE_URL + "/rest/v1/app_versions?select=id,version,release_notes,download_url,is_critical,sha256,size_bytes,"
                + "min_supported,channel,rollout,created_at&published=eq.true&channel=" + channels + "&order=id.desc&limit=30";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .header("apikey", ANON).header("Authorization", "Bearer " + ANON).header("Accept", "application/json")
                .timeout(Duration.ofSeconds(15)).GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode());
        List<Release> out = new ArrayList<>();
        for (JsonNode n : json.readTree(res.body())) {
            String v = n.path("version").asText("");
            String u = n.path("download_url").asText("");
            if (!v.matches("\\d+\\.\\d+\\.\\d+(-[0-9A-Za-z.]+)?") || !u.startsWith("https://")) continue;
            out.add(new Release(n.path("id").asLong(), v, text(n, "release_notes"), u, n.path("is_critical").asBoolean(false),
                    text(n, "sha256"), n.path("size_bytes").asLong(0), text(n, "min_supported"),
                    n.path("channel").asText("stable"), n.path("rollout").asInt(100),
                    SupabaseService.parseTimestamp(text(n, "created_at"))));
        }
        return out;
    }

    private static String text(JsonNode n, String f) {
        JsonNode v = n.get(f);
        return v == null || v.isNull() ? null : v.asText();
    }

    /** Стабільний «кошик» 0..99 для цієї інсталяції (поступове розгортання). */
    private int rolloutBucket() {
        String id = prefs.get("install_id", null);
        if (id == null) { id = UUID.randomUUID().toString(); prefs.put("install_id", id); }
        return Math.floorMod(id.hashCode(), 100);
    }

    public void skipLatest() {
        if (latest == null || forced) return;
        prefs.put("skip", latest.version());
        cancel = true;
        latest = null;
        set(State.UP_TO_DATE);
    }

    // ───────────────────────── завантаження ─────────────────────────

    public void downloadAsync() {
        if (latest == null || state == State.DOWNLOADING) return;
        cancel = false;
        Thread t = new Thread(this::download, "update-download");
        t.setDaemon(true);
        t.start();
    }

    public void cancelDownload() {
        cancel = true;
    }

    private Path targetFile(Release r) {
        String ext = r.url().toLowerCase().contains(".exe") ? ".exe" : ".jar";
        return dir.resolve("LinkUp-" + r.version() + ext);
    }

    private void download() {
        Release r = latest;
        if (r == null) return;
        error = null;
        downloaded = 0;
        total = r.size();
        speed = 0;
        set(State.DOWNLOADING);
        Path target = targetFile(r);
        Path part = target.resolveSibling(target.getFileName() + ".part");
        for (int attempt = 1; attempt <= MAX_RETRIES && !cancel; attempt++) {
            try {
                Files.createDirectories(dir);
                long have = Files.exists(part) ? Files.size(part) : 0;
                HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(r.url())).timeout(Duration.ofMinutes(30)).GET();
                if (have > 0) b.header("Range", "bytes=" + have + "-");
                HttpResponse<InputStream> res = http.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
                int code = res.statusCode();
                if (code == 416) { Files.deleteIfExists(part); have = 0; throw new IOException("range"); }
                if (code != 200 && code != 206) throw new IOException("HTTP " + code);
                boolean append = code == 206 && have > 0;
                if (!append) have = 0;
                long len = res.headers().firstValueAsLong("Content-Length").orElse(-1);
                if (len > 0) total = have + len;
                downloaded = have;
                long tick = System.nanoTime(), tickBytes = have;
                try (InputStream in = res.body();
                     OutputStream out = Files.newOutputStream(part, StandardOpenOption.CREATE,
                             append ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        if (cancel) break;
                        out.write(buf, 0, n);
                        downloaded += n;
                        long now = System.nanoTime();
                        if (now - tick > 250_000_000L) {
                            double inst = (downloaded - tickBytes) / ((now - tick) / 1e9);
                            speed = speed == 0 ? inst : speed * 0.7 + inst * 0.3;
                            tick = now;
                            tickBytes = downloaded;
                            fire();
                        }
                    }
                }
                if (cancel) break;
                if (!verify(part, r)) {
                    Files.deleteIfExists(part);
                    throw new IOException("CORRUPTED");
                }
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
                readyFile = target;
                set(State.READY);
                announceReady();
                return;
            } catch (Exception e) {
                error = e.getMessage();
                System.err.println("[updates] download attempt " + attempt + ": " + e.getMessage());
                if ("CORRUPTED".equals(e.getMessage()) && attempt >= 2) break;
                try { Thread.sleep(attempt * 3000L); } catch (InterruptedException ie) { break; }
            }
        }
        if (cancel) {
            set(latest != null ? State.AVAILABLE : State.UP_TO_DATE);
        } else {
            set(State.ERROR);
        }
    }

    /** Розмір, SHA-256 (якщо відомі) і що JAR справді відкривається та має Main-Class. */
    private boolean verify(Path f, Release r) {
        try {
            if (r.size() > 0 && Files.size(f) != r.size()) return false;
            if (r.sha256() != null && !r.sha256().isBlank()) {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                try (InputStream in = Files.newInputStream(f)) {
                    byte[] buf = new byte[256 * 1024];
                    int n;
                    while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
                }
                if (!HexFormat.of().formatHex(md.digest()).equalsIgnoreCase(r.sha256())) return false;
            }
            if (f.toString().toLowerCase().contains(".jar")) {
                try (ZipFile z = new ZipFile(f.toFile())) {
                    var mf = z.getEntry("META-INF/MANIFEST.MF");
                    if (mf == null) return false;
                    String m = new String(z.getInputStream(mf).readAllBytes(), StandardCharsets.UTF_8);
                    if (!m.contains("Main-Class")) return false;
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void announceReady() {
        if (readyHandler != null && !forced) Platform.runLater(() -> readyHandler.accept(this));
        if (forced && forcedHandler != null) Platform.runLater(() -> forcedHandler.accept(this));
    }

    // ───────────────────────── встановлення ─────────────────────────

    /** JAR, з якого запущено програму (null — запуск з IDE / класів). */
    public static Path runningJar() {
        try {
            Path p = Path.of(UpdateService.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isRegularFile(p) && p.toString().toLowerCase().endsWith(".jar") ? p : null;
        } catch (Exception e) {
            return null;
        }
    }

    public boolean canInstall() {
        return runningJar() != null && Os.WINDOWS;
    }

    /** Що відкрити в браузері, коли встановити самі не можемо: на Linux це сторінка з пакетами. */
    public static String downloadPage(Release r) {
        return Os.LINUX ? "https://github.com/wi114m/LinkUp/releases/latest" : r.url();
    }

    /** Перезапустити й оновити зараз. */
    public void installNow() {
        if (readyFile == null || !canInstall()) return;
        set(State.INSTALLING);
        try {
            launchUpdater(true);
            Platform.exit();
            System.exit(0);
        } catch (Exception e) {
            error = e.getMessage();
            set(State.ERROR);
        }
    }

    /** Встановити, коли користувач закриє програму (без перезапуску). */
    public synchronized void installOnExit() {
        if (readyFile == null || !canInstall() || installOnExit) return;
        installOnExit = true;
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try { launchUpdater(false); } catch (Exception ignored) { }
        }, "update-on-exit"));
        fire();
    }

    private void launchUpdater(boolean restart) throws IOException {
        Path jar = runningJar();
        Path src = readyFile;
        if (jar == null || src == null) throw new IOException("no jar");
        Files.createDirectories(dir);
        long pid = ProcessHandle.current().pid();
        String javaw = ProcessHandle.current().info().command()
                .map(c -> c.toLowerCase().endsWith("java.exe") ? c.substring(0, c.length() - 8) + "javaw.exe" : c)
                .orElse(Path.of(System.getProperty("java.home"), "bin", "javaw.exe").toString());
        Path marker = dir.resolve("installed.txt");
        Path log = dir.resolve("update.log");
        Path bak = jar.resolveSibling(jar.getFileName() + ".bak");
        String version = latest != null ? latest.version() : "?";

        String cmd = String.join("\r\n",
                "@echo off",
                "chcp 65001 >NUL",
                "setlocal EnableDelayedExpansion",
                "set \"SRC=" + src + "\"",
                "set \"DST=" + jar + "\"",
                "set \"BAK=" + bak + "\"",
                "set \"LOG=" + log + "\"",
                "echo [%date% %time%] update to " + version + " >> \"!LOG!\"",
                ":wait",
                "tasklist /FI \"PID eq " + pid + "\" 2>NUL | find \"" + pid + "\" >NUL",
                "if not errorlevel 1 ( ping -n 2 127.0.0.1 >NUL & goto wait )",
                "copy /Y \"!DST!\" \"!BAK!\" >NUL 2>&1",
                "set TRIES=0",
                ":copy",
                "copy /Y \"!SRC!\" \"!DST!\" >NUL 2>&1",
                "if errorlevel 1 (",
                "  set /a TRIES+=1",
                "  if !TRIES! LSS 15 ( ping -n 2 127.0.0.1 >NUL & goto copy )",
                "  echo copy failed, rollback >> \"!LOG!\"",
                "  copy /Y \"!BAK!\" \"!DST!\" >NUL 2>&1",
                "  goto launch",
                ")",
                "echo installed >> \"!LOG!\"",
                "> \"" + marker + "\" echo " + version,
                "del \"!SRC!\" >NUL 2>&1",
                ":launch",
                restart ? "start \"\" \"" + javaw + "\" -Xms128m -Xmx512m --enable-native-access=ALL-UNNAMED -jar \"!DST!\"" : "rem no restart",
                "(goto) 2>nul & del \"%~f0\"",
                "");
        Path bat = dir.resolve("updater.cmd");
        Files.writeString(bat, cmd, StandardCharsets.UTF_8);
        Path vbs = dir.resolve("updater.vbs");
        Files.writeString(vbs, "CreateObject(\"Wscript.Shell\").Run \"\"\"" + bat + "\"\"\", 0, False\r\n", StandardCharsets.UTF_8);
        new ProcessBuilder("wscript.exe", vbs.toString()).start();
    }

    // ───────────────────────── після оновлення ─────────────────────────

    /**
     * Версія, до якої щойно оновились (і показати «Що нового»), або null. Викликати один раз на старті.
     * Якщо маркер є, а версія інша — оновлення не вдалося (скрипт відкотив) → повертає "!" + версія.
     */
    public String consumeJustUpdated() {
        Path marker = dir.resolve("installed.txt");
        try {
            if (!Files.exists(marker)) return null;
            String v = Files.readString(marker, StandardCharsets.UTF_8).trim();
            Files.deleteIfExists(marker);
            return v.equals(CURRENT_VERSION) ? v : "!" + v;
        } catch (Exception e) {
            return null;
        }
    }

    /** Нова версія працює — резервну копію JAR і старі завантаження можна прибрати. */
    private void cleanupAfterUpdate() {
        try {
            Path jar = runningJar();
            if (jar != null) Files.deleteIfExists(jar.resolveSibling(jar.getFileName() + ".bak"));
            if (Files.isDirectory(dir)) {
                try (var s = Files.list(dir)) {
                    s.filter(p -> {
                        String n = p.getFileName().toString();
                        return n.startsWith("LinkUp-") && !n.contains(CURRENT_VERSION + ".") && !p.equals(readyFile)
                                && (latest == null || !n.contains(latest.version()));
                    }).forEach(p -> { try { Files.deleteIfExists(p); } catch (IOException ignored) { } });
                }
            }
        } catch (Exception ignored) { }
    }

    // ───────────────────────── версії ─────────────────────────

    /** Семантичне порівняння: 1.10.0 &gt; 1.9.0; 1.2.0-beta.1 &lt; 1.2.0. */
    public static int compare(String a, String b) {
        if (a == null || b == null) return a == null ? (b == null ? 0 : -1) : 1;
        String[] pa = a.split("-", 2), pb = b.split("-", 2);
        String[] na = pa[0].split("\\."), nb = pb[0].split("\\.");
        for (int i = 0; i < Math.max(na.length, nb.length); i++) {
            int x = i < na.length ? parse(na[i]) : 0, y = i < nb.length ? parse(nb[i]) : 0;
            if (x != y) return Integer.compare(x, y);
        }
        boolean preA = pa.length > 1, preB = pb.length > 1;
        if (preA != preB) return preA ? -1 : 1;
        return preA ? pa[1].compareTo(pb[1]) : 0;
    }

    private static int parse(String s) {
        try { return Integer.parseInt(s.replaceAll("\\D", "")); } catch (Exception e) { return 0; }
    }

    public static String humanSize(double bytes) {
        if (bytes < 1024) return Math.round(bytes) + " Б";
        if (bytes < 1024 * 1024) return String.format("%.0f КБ", bytes / 1024);
        return String.format("%.1f МБ", bytes / (1024 * 1024));
    }

    /** Шлях до папки завантажень (для «показати журнал»). */
    public File updatesDir() { return dir.toFile(); }
}
