package edu.linkup.utils;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Один LinkUp на профіль. Другий запуск (ярлик, поки програма у треї) просить перший показати вікно й виходить.
 * -Dlinkup.multi=true вимикає перевірку.
 */
public final class SingleInstance {

    private static final String HELLO = "linkup-show";
    private static FileChannel channel;   // тримає блокування до кінця процесу
    private static volatile Runnable onShow = () -> { };

    private SingleInstance() { }

    /** Виконується у фоновому потоці. */
    public static void setOnShow(Runnable r) { onShow = r; }

    /** false — LinkUp уже працює й отримав прохання показатись. */
    public static boolean acquire() {
        if (Boolean.getBoolean("linkup.multi")) return true;
        return acquire(Path.of(System.getProperty("user.home"), ".linkup"));
    }

    static boolean acquire(Path dir) {
        try {
            Files.createDirectories(dir);
            Path port = dir.resolve("instance.port");
            FileChannel ch = FileChannel.open(dir.resolve("instance.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            if (ch.tryLock() == null) {
                ch.close();
                return !signal(port);   // перший не відповідає — краще два вікна, ніж жодного
            }
            channel = ch;
            ServerSocket server = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
            Files.writeString(port, String.valueOf(server.getLocalPort()));
            Thread t = new Thread(() -> listen(server), "single-instance");
            t.setDaemon(true);
            t.start();
        } catch (Exception e) {
            System.err.println("[single-instance] " + e);
        }
        return true;
    }

    private static void listen(ServerSocket server) {
        while (!server.isClosed()) {
            try (Socket s = server.accept()) {
                s.setSoTimeout(1000);
                byte[] in = s.getInputStream().readNBytes(HELLO.length());
                if (!HELLO.equals(new String(in, StandardCharsets.US_ASCII))) continue;
                onShow.run();
                s.getOutputStream().write('1');
            } catch (IOException ignored) { }
        }
    }

    static boolean signal(Path port) throws InterruptedException {
        for (int i = 0; i < 10; i++) {   // перший міг ще не встигнути записати порт
            try (Socket s = new Socket()) {
                int p = Integer.parseInt(Files.readString(port).trim());
                s.connect(new InetSocketAddress(InetAddress.getLoopbackAddress(), p), 500);
                s.setSoTimeout(1500);
                s.getOutputStream().write(HELLO.getBytes(StandardCharsets.US_ASCII));
                if (s.getInputStream().read() == '1') return true;
            } catch (IOException | NumberFormatException ignored) { }
            Thread.sleep(200);
        }
        return false;
    }

    static void release() throws IOException {
        if (channel != null) channel.close();
        channel = null;
    }
}
