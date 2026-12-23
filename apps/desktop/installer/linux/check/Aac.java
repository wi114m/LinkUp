import javafx.application.Platform; import javafx.scene.media.*; import java.nio.file.Path; import java.util.concurrent.*;
public class Aac { public static void main(String[] a) throws Exception { Platform.startup(() -> { }); var d = new CompletableFuture<String>(); var st = new StringBuffer();
 Platform.runLater(() -> { MediaPlayer p = new MediaPlayer(new Media(Path.of(a[0]).toUri().toString())); p.setOnError(() -> d.complete("error " + p.getError())); p.statusProperty().addListener((o, x, s) -> st.append(s).append(' ')); p.currentTimeProperty().addListener((o, x, t) -> { if (t.toMillis() > 300) d.complete("OK"); }); p.play(); });
 System.out.println(st + d.completeOnTimeout("STUCK", 8, TimeUnit.SECONDS).get()); if (a.length > 1) Thread.sleep(20000); Runtime.getRuntime().halt(0); } }
