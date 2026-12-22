package edu.linkup.controller.chat;

import edu.linkup.model.Message;
import edu.linkup.model.User;
import edu.linkup.utils.MediaUploader;
import edu.linkup.utils.VideoPoster;
import edu.linkup.utils.CompressionUtils;
import edu.linkup.utils.I18n;
import edu.linkup.utils.MediaContent;
import edu.linkup.utils.MediaLoad;
import edu.linkup.utils.Motion;
import edu.linkup.utils.VideoCacheManager;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.collections.ObservableList;
import javafx.css.PseudoClass;
import javafx.geometry.Bounds;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.util.Duration;

import java.io.File;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.prefs.Preferences;

/**
 * Надсилання фото й відео (одиночних і альбомами) — як у iMessage.
 *
 * <ol>
 *   <li>Вікно вибору: мініатюри, підпис, перемикач «Стиснути фото» (вибір запам'ятовується).</li>
 *   <li>Після «Надіслати» в стрічку одразу вилітає бульбашка з <b>локальним</b> прев'ю і кільцем прогресу;
 *       поле вводу не блокується.</li>
 *   <li>Файли вантажаться в сховище LinkUp ({@link MediaUploader}) по черзі (кільце показує відправлені байти),
 *       потім повідомлення надсилаються строго в тому ж порядку.</li>
 *   <li>Плейсхолдер замінюється справжніми повідомленнями на тому ж місці без анімації. Щойно завантажені
 *       картинки показуються з локального файлу ({@link #displayUrl}), тож нічого не блимає.</li>
 *   <li>Помилка — бульбашка лишається з кнопкою «Повторити»; уже завантажене повторно не вантажиться.</li>
 * </ol>
 *
 * <p>Чат фіксується в момент натискання «Надіслати»: перехід в інший чат під час завантаження
 * не змінює адресата.
 */
public final class MediaSender {

    /** Що модуль бере в екрана чату. Усі методи викликаються в потоці JavaFX. */
    public interface Host {
        /** id відкритого чату або null. */
        String currentChatId();
        /** id повідомлення, на яке відповідаємо (або null), і вихід із режиму відповіді. */
        String takeReplyToId();
        String composerText();
        void clearComposer();
        /** Скляне модальне вікно; повертає дію «закрити». */
        Runnable sheet(VBox body, double width);
        /** Поставити повідомлення в чергу надсилання; clientId != null — повторити вже поставлене. */
        java.util.concurrent.CompletableFuture<String> enqueue(String clientId, String chatId, String content, String replyToId,
                                                               java.util.function.Consumer<String> onQueued);
        /** Рядок вихідного повідомлення (ще не надісланого) з таким content; у стрічку не додається. */
        HBox buildPendingRow(String content);
        /** Перетворити рядок на сітку альбому з цих елементів. */
        void applyAlbumGrid(HBox row, List<MediaContent> items, String signature);
        /** Рядки стрічки відкритого чату. */
        ObservableList<Node> rows();
        /** Прокрутити стрічку в самий низ (синхронно) і тримати її там, коли вона виросте. */
        void stickToBottom();
        User currentUser();
        /** Повідомлення з таким id уже є в стрічці (наприклад, прийшло з історії). */
        boolean isShown(String messageId);
        /** Готовий рядок надісланого повідомлення (зареєстрований у стрічці, з контекстним меню). */
        HBox buildSentRow(Message message);
        /** У стрічку додано count нових рядків (оновити лічильники; склеїти альбоми, якщо треба). */
        void onRowsInserted(int count);
    }

    private static final String PREF_COMPRESS = "media_compress";
    private static final int ALBUM_LIMIT = 10;

    /** URL у сховищі → локальний файл того самого вмісту (лише для відправника, лише в цій сесії). */
    private static final Map<String, String> LOCAL_COPIES = new ConcurrentHashMap<>();

    private final Host host;
    /** Спільний із поллером список: content, що ще надсилається, поллер не дублює. */
    private final List<String> pendingOutgoing;

    public MediaSender(Host host, List<String> pendingOutgoing) {
        this.host = host;
        this.pendingOutgoing = pendingOutgoing;
    }

    // ═══════════════════════════ публічне API ═══════════════════════════

    /** Що показувати для картинки: локальну копію, якщо вона є, інакше сам URL. */
    public static String displayUrl(String url) {
        String local = url == null ? null : LOCAL_COPIES.get(url);
        return local != null ? local : url;
    }

    /** Останній вибір перемикача «Стиснути фото» (за замовчуванням — так). */
    public static boolean compressPreference() {
        try { return Preferences.userNodeForPackage(MediaSender.class).getBoolean(PREF_COMPRESS, true); }
        catch (Exception e) { return true; }
    }

    private static void saveCompressPreference(boolean v) {
        try { Preferences.userNodeForPackage(MediaSender.class).putBoolean(PREF_COMPRESS, v); }
        catch (Exception ignored) { }
    }

    /**
     * Вікно перед надсиланням, як у iOS: ✕ і заголовок угорі, велике прев'ю (кілька файлів — стрічка
     * мініатюр), перемикач «HD» (оригінальна якість замість стиснення) і поле підпису з кнопкою
     * надсилання — так само, як поле вводу чату. Enter у підписі теж надсилає.
     *
     * @param media фото/відео (більше 10 — кілька альбомів)
     * @param then  що зробити після надсилання (наприклад, надіслати решту файлів), може бути null
     */
    public void showComposer(List<File> media, Runnable then) {
        if (media.isEmpty()) { if (then != null) then.run(); return; }
        VBox body = new VBox(14);
        body.getStyleClass().add("media-composer");

        long imageBytes = media.stream().filter(f -> MediaContent.isImageFile(f.getName())).mapToLong(File::length).sum();
        boolean hasImages = imageBytes > 0;

        // ── шапка: ✕ · заголовок · HD ──
        Button close = new Button();
        close.getStyleClass().add("media-composer-close");
        close.setGraphic(icon("M19.28 18.22A0.75 0.75 0 0 1 18.22 19.28L12 13.06L5.78 19.28A0.75 0.75 0 0 1 4.72 18.22L10.94 12L4.72 5.78A0.75 0.75 0 0 1 5.78 4.72L12 10.94L18.22 4.72A0.75 0.75 0 0 1 19.28 5.78L13.06 12Z", 0.62));
        Label title = new Label(composerTitle(media));
        title.getStyleClass().add("media-composer-title");
        javafx.scene.control.ToggleButton hd = new javafx.scene.control.ToggleButton("HD");
        hd.getStyleClass().add("media-hd-toggle");
        hd.setSelected(!compressPreference());
        hd.setVisible(hasImages);
        hd.setFocusTraversable(false);
        javafx.scene.control.Tooltip.install(hd, new javafx.scene.control.Tooltip(
                tr("album.hd_tip", "Оригінальна якість без стиснення")));
        StackPane header = new StackPane(title, close, hd);
        StackPane.setAlignment(close, Pos.CENTER_LEFT);
        StackPane.setAlignment(hd, Pos.CENTER_RIGHT);
        header.setMinHeight(34);

        // ── прев'ю ──
        Node preview = media.size() == 1 ? singlePreview(media.get(0)) : stripPreview(media);

        // ── якість (лише для фото): що саме буде надіслано ──
        Label quality = new Label();
        quality.getStyleClass().add("media-composer-quality");
        Runnable updateQuality = () -> quality.setText(hd.isSelected()
                ? I18n.f("album.compress_off", "Оригінальна якість: {0}.", humanSize(imageBytes))
                : tr("album.compress_on", "Менший розмір, швидше надсилання (до 1920 px)."));
        hd.selectedProperty().addListener((o, a, b) -> updateQuality.run());
        updateQuality.run();
        setShown(quality, hasImages);

        // ── підпис + надіслати (як поле вводу чату) ──
        javafx.scene.control.TextField caption = new javafx.scene.control.TextField(host.composerText().trim());
        caption.setPromptText(tr("album.caption_prompt", "Підпис (необов'язково)"));
        caption.getStyleClass().add("media-composer-caption");
        HBox.setHgrow(caption, javafx.scene.layout.Priority.ALWAYS);
        Button send = new Button();
        send.getStyleClass().add("send-button");
        send.setGraphic(icon("M22.5 11.99A1.5 1.5 0 0 1 21.73 13.3L5.99 22.3A1.51 1.51 0 0 1 5.25 22.5A1.5 1.5 0 0 1 3.84 20.5L6.38 13.01A0.38 0.38 0 0 1 6.72 12.75L13.5 12.75A0.75 0.75 0 0 0 14.25 11.95A0.77 0.77 0 0 0 13.48 11.25L6.73 11.25A0.38 0.38 0 0 1 6.37 11L3.84 3.5A1.5 1.5 0 0 1 5.99 1.69L21.73 10.68A1.5 1.5 0 0 1 22.5 11.99Z", 0.85));
        javafx.scene.control.Tooltip.install(send, new javafx.scene.control.Tooltip(tr("album.send", "Надіслати")));
        HBox captionBar = new HBox(8, caption, send);
        captionBar.setAlignment(Pos.CENTER_LEFT);
        captionBar.getStyleClass().add("input-capsule");
        captionBar.setPadding(new Insets(4, 4, 4, 14));

        if (media.size() > ALBUM_LIMIT) {
            Label more = new Label(tr("album.split_hint", "Більше 10 — надішлемо кількома альбомами."));
            more.getStyleClass().add("media-composer-quality");
            body.getChildren().addAll(header, preview, more, quality, captionBar);
        } else {
            body.getChildren().addAll(header, preview, quality, captionBar);
        }

        Runnable closeSheet = host.sheet(body, 460);
        close.setOnAction(e -> closeSheet.run());
        Runnable doSend = () -> {
            closeSheet.run();
            boolean compress = !hd.isSelected();
            saveCompressPreference(compress);
            String text = caption.getText().trim();
            // Підпис узяли з поля вводу — не лишаємо його там дублем
            if (!text.isEmpty() && text.equals(host.composerText().trim())) host.clearComposer();
            send(media, text, compress, then);
        };
        send.setOnAction(e -> doSend.run());
        caption.setOnAction(e -> doSend.run());
        Platform.runLater(caption::requestFocus);
    }

    /** «Фото», «Відео» або «3 фото й відео». */
    private static String composerTitle(List<File> media) {
        if (media.size() > 1) return I18n.f("album.title_many", "{0} фото й відео", media.size());
        return MediaContent.isVideoFile(media.get(0).getName())
                ? tr("album.title_video", "Відео") : tr("album.title_photo", "Фото");
    }

    /** Одне фото/відео: велике прев'ю в пропорціях кадру (не вище 300 px). */
    private static Node singlePreview(File f) {
        StackPane box = new StackPane();
        box.getStyleClass().add("media-composer-preview");
        double maxW = 424, maxH = 300;
        Rectangle clip = new Rectangle(maxW, 200);
        clip.setArcWidth(28);
        clip.setArcHeight(28);
        box.setClip(clip);
        if (MediaContent.isImageFile(f.getName())) {
            Image img = new Image(f.toURI().toString(), maxW * 2, maxH * 2, true, true, true);
            ImageView iv = new ImageView(img);
            iv.setPreserveRatio(true);
            box.getChildren().add(iv);
            box.setPrefSize(maxW, 200);
            MediaLoad.whenReady(img, ready -> {
                double[] s = MediaLoad.fit(ready.getWidth(), ready.getHeight(), maxW, maxH);
                iv.setFitWidth(s[0]);
                iv.setFitHeight(s[1]);
                box.setPrefSize(s[0], s[1]);
                box.setMaxSize(s[0], s[1]);
                clip.setWidth(s[0]);
                clip.setHeight(s[1]);
            }, null);
        } else {
            // Відео: темна плашка 16:9 з «▶» і назвою файлу
            box.setPrefSize(maxW, maxW * 9 / 16);
            box.setMaxSize(maxW, maxW * 9 / 16);
            clip.setHeight(maxW * 9 / 16);
            box.getStyleClass().add("media-composer-video");
            Label name = new Label(f.getName());
            name.getStyleClass().add("media-composer-video-name");
            StackPane.setAlignment(name, Pos.BOTTOM_LEFT);
            StackPane.setMargin(name, new Insets(0, 0, 10, 12));
            box.getChildren().addAll(icon("M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z", 1.8), name);
        }
        StackPane wrap = new StackPane(box);   // по центру картки
        return wrap;
    }

    /** Кілька файлів: горизонтальна стрічка квадратних мініатюр (обрізаних по центру). */
    private static Node stripPreview(List<File> media) {
        HBox strip = new HBox(8);
        strip.setAlignment(Pos.CENTER_LEFT);
        for (File f : media) strip.getChildren().add(thumbnail(f, 112));
        javafx.scene.control.ScrollPane sc = new javafx.scene.control.ScrollPane(strip);
        sc.getStyleClass().add("media-composer-strip");
        sc.setFitToHeight(true);
        sc.setVbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.NEVER);
        sc.setHbarPolicy(javafx.scene.control.ScrollPane.ScrollBarPolicy.AS_NEEDED);
        sc.setPrefViewportHeight(112);
        // Колесо миші гортає стрічку вбік
        sc.setOnScroll(e -> {
            double w = strip.getWidth() - sc.getViewportBounds().getWidth();
            if (w > 0) sc.setHvalue(sc.getHvalue() - e.getDeltaY() / w);
        });
        return sc;
    }

    /** Надіслати одразу, без вікна вибору (підпис — у першого файлу). */
    public void send(List<File> media, String caption, boolean compress, Runnable then) {
        String chatId = host.currentChatId();
        if (chatId == null || media.isEmpty()) { if (then != null) then.run(); return; }
        Upload up = new Upload(chatId, new ArrayList<>(media), caption, compress, then, host.takeReplyToId());
        // Спершу прев'ю (кілька десятків мс у фоні) — бульбашка одразу у фінальному розмірі
        preloadPreviews(up.media.subList(0, Math.min(up.media.size(), ALBUM_LIMIT)), () -> {
            if (!chatId.equals(host.currentChatId())) { run(up); return; }   // чат уже інший — лише надсилаємо
            addPlaceholder(up);
            run(up);
        });
    }

    // ═══════════════════════════ стан одного надсилання ═══════════════════════════

    /** Альбом або одиночний файл, що надсилається. Поля списків змінює лише фоновий потік надсилання. */
    private static final class Upload {
        final String chatId;
        final List<File> media;
        final String caption;
        final boolean compress;
        final Runnable then;
        final String replyToId;
        final List<String> contents = new ArrayList<>();   // уже завантажене (для «Повторити»)
        final List<String> clientIds = new ArrayList<>();   // уже поставлені в чергу
        final List<String> sentIds = new ArrayList<>();     // уже надіслані повідомлення
        /** Стабільний id альбому для кожної десятки (щоб «Повторити» не розірвало альбом навпіл). */
        final Map<Integer, String> albumIds = new HashMap<>();
        HBox row;
        StackPane overlay;
        ProgressIndicator ring;
        Label status;
        Button retry;
        /** Пояснення останньої помилки (показується під «Повторити»). */
        volatile String error;

        Upload(String chatId, List<File> media, String caption, boolean compress, Runnable then, String replyToId) {
            this.chatId = chatId;
            this.media = media;
            this.caption = caption;
            this.compress = compress;
            this.then = then;
            this.replyToId = replyToId;
        }

        String albumId(int chunk) {
            return albumIds.computeIfAbsent(chunk, k -> MediaContent.newAlbumId());
        }
    }

    // ═══════════════════════════ плейсхолдер у стрічці ═══════════════════════════

    /**
     * Зменшені копії локальних фото (file: URL → Image), уже декодовані. Рендерер бере їх замість
     * повторного завантаження, тож бульбашка з'являється одразу у фінальному розмірі — без «сірої
     * заглушки 250×250, що потім змінює висоту» посеред анімації (через це політ і був кривим).
     */
    private static final Map<String, Image> PREVIEWS = new ConcurrentHashMap<>();
    private static final int PREVIEW_PX = 640;   // ≈ 2× ширини бульбашки — чітко на HiDPI, легко в пам'яті

    /** Уже декодоване прев'ю для адреси (локальної або завантаженої відправником) або null. */
    public static Image previewImage(String url) {
        if (url == null) return null;
        Image img = PREVIEWS.get(url);
        if (img == null) {
            String local = LOCAL_COPIES.get(url);
            if (local != null) img = PREVIEWS.get(local);
        }
        return img;
    }

    /** Декодувати прев'ю фото (у фоні, бо великі фото декодуються десятки мс), потім — на потоці JavaFX. */
    private static void preloadPreviews(List<File> media, Runnable then) {
        Thread t = new Thread(() -> {
            for (File f : media) {
                if (!MediaContent.isImageFile(f.getName())) continue;
                String url = f.toURI().toString();
                if (!PREVIEWS.containsKey(url)) {
                    Image img = new Image(url, PREVIEW_PX, PREVIEW_PX, true, true, false);   // синхронно в цьому потоці
                    if (!img.isError()) PREVIEWS.put(url, img);
                }
            }
            Platform.runLater(then);
        }, "media-preview");
        t.setDaemon(true);
        t.start();
    }

    private void addPlaceholder(Upload up) {
        List<String> local = localContents(up.media.subList(0, Math.min(up.media.size(), ALBUM_LIMIT)), up.caption);
        // Та сама побудова, що й у справжнього повідомлення, — після заміни нічого не зсувається
        HBox row = host.buildPendingRow(local.get(0));
        if (row == null) return;
        row.getStyleClass().add("upload-row");
        up.row = row;
        host.rows().add(row);

        if (local.size() > 1) {
            List<MediaContent> items = new ArrayList<>();
            for (String c : local) items.add(MediaContent.parse(c));
            host.applyAlbumGrid(row, items, "upload-" + System.identityHashCode(up));
        }
        addProgressOverlay(up, row);
        host.stickToBottom();
        playSendAnimation(row);
    }

    /** Локальний content для прев'ю (той самий формат, що й справжній, лише з file: URL). */
    private static List<String> localContents(List<File> media, String caption) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < media.size(); i++) {
            File f = media.get(i);
            out.add(MediaContent.build(MediaContent.isVideoFile(f.getName()), f.toURI().toString(), f.getName(),
                    i == 0 ? caption : "", null));
        }
        return out;
    }

    /** Шар поверх медіа: затемнення + кільце + «2/5» (а при помилці — «Повторити»). */
    private void addProgressOverlay(Upload up, HBox row) {
        Node media = row.lookup("#media-content");
        if (media == null || !(media.getParent() instanceof VBox bubble)) return;

        // «Медіа + підпис» — VBox, останній елемент якого підпис (сітка альбому теж VBox, але без підпису)
        Node visual = media;
        Pane parent = bubble;
        if (media instanceof VBox withCaption && withCaption.getChildren().size() >= 2
                && withCaption.getChildren().get(withCaption.getChildren().size() - 1).getStyleClass().contains("media-caption")) {
            visual = withCaption.getChildren().get(0);
            parent = withCaption;
        }
        int idx = parent.getChildren().indexOf(visual);
        StackPane wrap = new StackPane();
        if (visual == media) { wrap.setId("media-content"); media.setId(null); }
        parent.getChildren().set(idx, wrap);
        wrap.getChildren().add(visual);

        boolean many = up.media.size() > 1;
        up.ring = new ProgressIndicator();
        up.ring.getStyleClass().add("upload-ring");
        up.ring.setMaxSize(40, 40);
        up.status = new Label(many ? "0/" + up.media.size() : "");
        up.status.getStyleClass().add("upload-status");
        setShown(up.status, many);
        up.retry = new Button(tr("upload.retry", "Повторити"));
        up.retry.getStyleClass().add("upload-retry");
        setShown(up.retry, false);
        up.retry.setOnAction(e -> { setFailed(up, false); run(up); });

        VBox center = new VBox(6, up.ring, up.status, up.retry);
        center.setAlignment(Pos.CENTER);
        up.overlay = new StackPane(center);
        up.overlay.getStyleClass().add("upload-overlay");
        wrap.getChildren().add(up.overlay);
    }

    /**
     * Поява бульбашки, як у iMessage: підйом від поля вводу + легке збільшення від правого нижнього
     * кута + проявлення. Рухається лише сама бульбашка (не рядок), без пружинного перельоту.
     * Розмітку рахуємо одразу, тож півот правильний з першого кадру (раніше він ставився кадром пізніше
     * і бульбашка спершу «їхала» з лівого верхнього кута).
     */
    private static void playSendAnimation(HBox row) {
        if (Motion.reduced() || row.getChildren().isEmpty()) return;
        Node bubble = row.getChildren().get(row.getChildren().size() - 1);
        if (row.getParent() instanceof javafx.scene.Parent p) {
            p.applyCss();
            p.layout();
        }
        Bounds b = bubble.getLayoutBounds();
        Scale grow = new Scale(0.9, 0.9, b.getMaxX(), b.getMaxY());
        bubble.getTransforms().add(grow);
        bubble.setOpacity(0);
        bubble.setTranslateY(28);

        Timeline t = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(bubble.translateYProperty(), 28),
                        new KeyValue(grow.xProperty(), 0.9),
                        new KeyValue(grow.yProperty(), 0.9),
                        new KeyValue(bubble.opacityProperty(), 0)),
                new KeyFrame(Motion.T_FAST,
                        new KeyValue(bubble.opacityProperty(), 1, Motion.EASE_OUT)),
                new KeyFrame(Motion.T_MEDIUM,
                        new KeyValue(bubble.translateYProperty(), 0, Motion.EMPHASIZED),
                        new KeyValue(grow.xProperty(), 1, Motion.EMPHASIZED),
                        new KeyValue(grow.yProperty(), 1, Motion.EMPHASIZED)));
        t.setOnFinished(e -> {
            bubble.getTransforms().remove(grow);
            bubble.setOpacity(1);
            bubble.setTranslateY(0);
        });
        t.play();
    }

    private static void setStatus(Upload up, int done) {
        if (up.status != null && up.media.size() > 1) up.status.setText(done + "/" + up.media.size());
    }

    private static void setFailed(Upload up, boolean failed) {
        if (up.ring == null) return;
        setShown(up.ring, !failed);
        setShown(up.retry, failed);
        if (failed) {
            up.status.setText(up.error != null ? up.error : tr("file.upload_failed_short", "Не вдалося надіслати"));
            up.status.setWrapText(true);
            up.status.setMaxWidth(200);
            up.status.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            setShown(up.status, true);
        } else {
            up.error = null;
            up.ring.setProgress(ProgressIndicator.INDETERMINATE_PROGRESS);
            setShown(up.status, up.media.size() > 1);
            setStatus(up, up.contents.size());
        }
        up.overlay.pseudoClassStateChanged(PseudoClass.getPseudoClass("failed"), failed);
    }

    // ═══════════════════════════ завантаження й надсилання ═══════════════════════════

    private void run(Upload up) {
        Thread t = new Thread(() -> {
            if (!uploadAll(up) || !sendAll(up)) {
                Platform.runLater(() -> setFailed(up, true));
                return;
            }
            Platform.runLater(() -> {
                finish(up);
                if (up.then != null) up.then.run();
            });
        }, "media-upload");
        t.setDaemon(true);
        t.start();
    }

    /** Завантажити ще не завантажені файли (продовжуючи з місця зупинки). false — помилка. */
    private boolean uploadAll(Upload up) {
        for (int i = up.contents.size(); i < up.media.size(); i++) {
            File f = up.media.get(i);
            boolean video = MediaContent.isVideoFile(f.getName());
            File file = video ? f : CompressionUtils.prepareForUpload(f, up.compress);
            int index = i, count = up.media.size();
            String url;
            try {
                // Кільце: частка вже відправлених байтів усього надсилання (файл за файлом)
                url = MediaUploader.getInstance().upload(file, "chat-files", (sent, total) -> {
                    double p = (index + (total > 0 ? (double) sent / total : 0)) / count;
                    Platform.runLater(() -> { if (up.ring != null) up.ring.setProgress(Math.min(0.99, p)); });
                });
            } catch (MediaUploader.UploadException e) {
                System.err.println("[media] " + f.getName() + ": " + e.getMessage());
                up.error = e.getMessage();
                return false;
            }
            if (video) {
                VideoCacheManager.cacheFile(f, url);
                VideoPoster.makeAndUploadAsync(f, url);   // обкладинка поруч (.jpg); помилки мовчки ігноруються
            } else if (file != f || CompressionUtils.exifOrientation(f) <= 1) {
                // Стиснений файл уже повернутий правильно; оригінал з EXIF-поворотом локально показався б боком
                LOCAL_COPIES.put(url, file.toURI().toString());
            }
            // Альбом — по 10; якщо в останній десятці лишився один файл — без album
            int chunkStart = i - i % ALBUM_LIMIT;
            String album = up.media.size() > 1 && up.media.size() - chunkStart > 1 ? up.albumId(i / ALBUM_LIMIT) : null;
            up.contents.add(MediaContent.build(video, url, f.getName(), i == 0 ? up.caption : "", album));
            int done = up.contents.size();
            Platform.runLater(() -> setStatus(up, done));
        }
        return true;
    }

    /** Надіслати повідомлення строго по черзі (поллер їх не дублює, поки вони в pendingOutgoing). */
    private boolean sendAll(Upload up) {
        for (int i = up.sentIds.size(); i < up.contents.size(); i++) {
            String content = up.contents.get(i);
            if (!pendingOutgoing.contains(content)) pendingOutgoing.add(content);
            String clientId = i < up.clientIds.size() ? up.clientIds.get(i) : null;
            try {
                // Через чергу: без мережі чекає зв'язку, а «Повторити» не створює дубль
                up.sentIds.add(host.enqueue(clientId, up.chatId, content, i == 0 ? up.replyToId : null, up.clientIds::add).get());
            } catch (Exception e) {
                System.err.println("[media] send: " + e.getMessage());
                pendingOutgoing.remove(content);
                return false;
            }
        }
        return true;
    }

    /** Замінити плейсхолдер справжніми повідомленнями на тому ж місці. */
    private void finish(Upload up) {
        boolean sameChat = up.chatId.equals(host.currentChatId());
        ObservableList<Node> rows = host.rows();
        int index = up.row == null ? -1 : rows.indexOf(up.row);
        User me = host.currentUser();
        List<HBox> realRows = new ArrayList<>();
        for (int i = 0; i < up.sentIds.size(); i++) {
            String content = up.contents.get(i);
            pendingOutgoing.remove(content);
            // Інший чат або чат перевідкрили і історія з сервера вже принесла це повідомлення
            if (!sameChat || host.isShown(up.sentIds.get(i))) continue;
            Message msg = new Message(up.sentIds.get(i), up.chatId, me.getId(), me.getEmail(), content,
                    LocalDateTime.now(), false, me.getAvatarUrl(), i == 0 ? up.replyToId : null, false);
            realRows.add(host.buildSentRow(msg));
        }
        if (!sameChat) return;
        if (index >= 0) {
            rows.remove(index);
            rows.addAll(index, realRows);
        } else {
            rows.addAll(realRows);
        }
        host.onRowsInserted(realRows.size());
    }

    // ═══════════════════════════ дрібниці ═══════════════════════════

    /** Квадратна мініатюра: фото обрізане по центру («cover»), відео — темна плитка з «▶». */
    private static StackPane thumbnail(File f, double size) {
        StackPane t = new StackPane();
        t.setMinSize(size, size);
        t.setPrefSize(size, size);
        t.setMaxSize(size, size);
        t.getStyleClass().add("media-composer-thumb");
        if (MediaContent.isImageFile(f.getName())) {
            Image img = new Image(f.toURI().toString(), size * 2, size * 2, true, true, true);
            ImageView iv = new ImageView(img);
            iv.setFitWidth(size);
            iv.setFitHeight(size);
            iv.setPreserveRatio(false);
            MediaLoad.whenReady(img, ready -> {
                double side = Math.min(ready.getWidth(), ready.getHeight());
                iv.setViewport(new javafx.geometry.Rectangle2D((ready.getWidth() - side) / 2, (ready.getHeight() - side) / 2, side, side));
            }, null);
            t.getChildren().add(iv);
        } else {
            t.getStyleClass().add("media-composer-video");
            t.getChildren().add(icon("M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z", 1.3));
        }
        Rectangle clip = new Rectangle(size, size);
        clip.setArcWidth(20);
        clip.setArcHeight(20);
        t.setClip(clip);
        return t;
    }

    /** Монохромна іконка (колір задає CSS через клас media-composer-icon). */
    private static javafx.scene.shape.SVGPath icon(String path, double scale) {
        javafx.scene.shape.SVGPath p = new javafx.scene.shape.SVGPath();
        p.setContent(path);
        p.setScaleX(scale);
        p.setScaleY(scale);
        p.getStyleClass().add("media-composer-icon");
        return p;
    }

    static String humanSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return Math.round(bytes / 1024.0) + " KB";
        return String.format(Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static void setShown(Node n, boolean shown) {
        n.setVisible(shown);
        n.setManaged(shown);
    }

    private static String tr(String key, String fallback) {
        return I18n.tr(key, fallback);
    }
}
