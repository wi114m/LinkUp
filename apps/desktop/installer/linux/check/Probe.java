import edu.linkup.model.ChatHead;
import edu.linkup.model.User;
import edu.linkup.utils.LocalCache;
import edu.linkup.utils.OsKeystore;
import edu.linkup.utils.SessionManager;
import javafx.application.Platform;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/** Перевірка зібраного LinkUp.jar на Linux. Дані вигадані, сервер не потрібен. */
public class Probe {
    public static void main(String[] a) throws Exception {
        boolean ok = switch (a[0]) {
            case "keystore" -> keystore();
            case "calls" -> calls();
            case "media" -> media(a[1]);
            case "seed" -> seed();
            default -> false;
        };
        System.out.println((ok ? "OK " : "FAIL ") + a[0]);
        System.exit(ok ? 0 : 1);
    }

    static boolean keystore() throws Exception {
        byte[] blob = OsKeystore.protect("secret".getBytes());
        Path file = Path.of(System.getProperty("user.home"), ".linkup", "device.key");
        System.out.println("key in " + (blob[0] == 1 ? "system keyring" : "file " + Files.getPosixFilePermissions(file)));
        return new String(OsKeystore.unprotect(blob)).equals("secret");
    }

    /** Нативна бібліотека дзвінків вантажиться й бачить звук. */
    static boolean calls() {
        var audio = new dev.onvoid.webrtc.media.audio.HeadlessAudioDeviceModule();
        var factory = new dev.onvoid.webrtc.PeerConnectionFactory(audio);
        factory.dispose();
        System.out.println("mics " + dev.onvoid.webrtc.media.MediaDevices.getAudioCaptureDevices().size());
        return true;
    }

    private static MediaPlayer p;   // без посилання програвач може прибрати збирач сміття

    static boolean media(String file) throws Exception {
        Platform.startup(() -> { });
        CompletableFuture<String> done = new CompletableFuture<>();
        Platform.runLater(() -> {
            p = new MediaPlayer(new Media(Path.of(file).toUri().toString()));
            p.setOnError(() -> done.complete("error " + p.getError()));
            p.currentTimeProperty().addListener((o, x, t) -> { if (t.toMillis() > 300) done.complete("playing " + p.getMedia().getWidth()); });
            p.statusProperty().addListener((o, x, s) -> System.out.println("status " + s));
            p.play();
        });
        String r = done.completeOnTimeout("no playback, status stuck", 15, TimeUnit.SECONDS).get();
        System.out.println(r);
        return r.startsWith("playing");
    }

    /** Вигаданий профіль і чати, щоб побачити головне вікно без входу. */
    static boolean seed() {
        SessionManager.saveSession("demo@example.com", "demo-token");
        User me = new User("Demo", "User", "demo@example.com", null);
        me.setId("demo-id");
        ArrayList<ChatHead> chats = new ArrayList<>();
        String[][] rows = {{"Olena", "See you at six"}, {"Weekend trip", "Tickets are booked"}, {"Max", "Привіт! Працює на Linux 🐧"}};
        for (int i = 0; i < rows.length; i++) {
            ChatHead c = new ChatHead("demo-" + i, rows[i][0], null, i == 1 ? "group" : "private");
            c.setLastMessage(rows[i][1]);
            c.setLastMessageAt(LocalDateTime.now().minusMinutes(7L * i));
            c.setUnreadCount(i == 0 ? 2 : 0);
            chats.add(c);
        }
        LocalCache.write("me", me);
        LocalCache.write("linkup_sidebar_demo-id.dat", chats);
        LocalCache.flush(3000);
        SessionManager.SessionData s = SessionManager.loadSession();
        return s != null && "demo-token".equals(s.token) && LocalCache.read("me") != null;
    }
}
