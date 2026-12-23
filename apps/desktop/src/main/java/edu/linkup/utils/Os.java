package edu.linkup.utils;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.concurrent.TimeUnit;

/** Відмінності між системами: що це за ОС, відкриття посилань і файлів, права на теку з даними. */
public final class Os {

    private static final String NAME = System.getProperty("os.name", "").toLowerCase();
    public static final boolean WINDOWS = NAME.startsWith("win");
    public static final boolean LINUX = NAME.startsWith("linux");

    private Os() { }

    /** Відкрити посилання в браузері. Може тривати секунду — не викликати в потоці JavaFX. */
    public static void browse(URI uri) throws IOException {
        if (LINUX) xdgOpen(uri.toString());
        else Desktop.getDesktop().browse(uri);
    }

    /** Відкрити файл програмою системи. */
    public static void open(File file) throws IOException {
        if (LINUX) xdgOpen(file.getAbsolutePath());
        else Desktop.getDesktop().open(file);
    }

    // AWT Desktop працює не в усіх середовищах Linux і може зависнути поруч із GTK від JavaFX
    private static void xdgOpen(String target) throws IOException {
        new ProcessBuilder("xdg-open", target)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start();
    }

    /** Тека доступна лише власнику. На Windows це вже забезпечує профіль користувача. */
    public static void privateDir(Path dir) {
        if (WINDOWS) return;
        try {
            Files.createDirectories(dir);
            Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
        } catch (IOException | UnsupportedOperationException e) {
            System.err.println("[os] права на " + dir + ": " + e);
        }
    }

    /** Вивід короткої команди або null, якщо її немає, вона впала чи не встигла. */
    static String run(int timeoutSec, String stdin, String... cmd) {
        try {
            Process p = new ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try (var in = p.getOutputStream()) {
                if (stdin != null) in.write(stdin.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) { p.destroyForcibly(); return null; }
            String out = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            return p.exitValue() == 0 ? out.trim() : null;
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
