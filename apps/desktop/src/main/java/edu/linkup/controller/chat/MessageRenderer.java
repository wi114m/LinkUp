package edu.linkup.controller.chat;

import edu.linkup.utils.Squircle;
import edu.linkup.controller.CreateChatController;
import edu.linkup.model.ChatHead;
import edu.linkup.model.Message;
import edu.linkup.model.User;
import edu.linkup.utils.CompressionUtils;
import edu.linkup.utils.I18n;
import edu.linkup.utils.LanguageManager;
import edu.linkup.utils.LuIcons;
import edu.linkup.utils.MediaContent;
import edu.linkup.utils.MediaLoad;
import edu.linkup.utils.MediaPlaceholder;
import edu.linkup.utils.MediaRestore;
import edu.linkup.utils.MediaUrls;
import edu.linkup.utils.Mentions;
import edu.linkup.utils.Motion;
import edu.linkup.utils.Reactions;
import edu.linkup.utils.SecretVault;
import edu.linkup.utils.SecureMedia;
import edu.linkup.utils.ServiceContent;
import edu.linkup.utils.StickerService;
import edu.linkup.utils.ThemeManager;
import javafx.animation.FadeTransition;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextArea;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.Paint;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.TextFlow;

import java.io.File;
import java.net.URI;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Побудова рядка повідомлення в стрічці чату: аватар автора, бульбашка з вмістом за типом
 * {@code content} (текст, фото, відео, стікер, файл, контакт, дзвінок, голосове…), час і статус,
 * шар реакцій і анімація появи. Також — склеювання фото одного альбому в сітку.
 *
 * <h2>Формат вмісту</h2>
 * Тип визначається префіксом: {@code IMAGE:}, {@code VIDEO:} (див. {@link MediaContent}),
 * {@code WEBP:url|name}, {@code STICKER:URL:<url>#pack=…} або {@code STICKER:<вбудований файл>},
 * {@code FILE:url|name}, {@code AUDIO:url|name}, {@code VOICE:…}, {@code CONTACT:…}, {@code CALL:…},
 * {@code SECRET_TTL:…}, {@code POLL:}, {@code CAPSULE:} та інше службове (див. {@link ServiceContent});
 * усе інше — текст (з ~тегами й посиланнями — через {@link Mentions}).
 *
 * <h2>Межі модуля</h2>
 * Рендерер лише будує вузли. Усе, що має власний стан або діє на екран (реакції, плеєри,
 * клавіатури ботів, контекстне меню, відкриття профілю чи фото), він бере в {@link Host}.
 * Рядок у стрічку не додається — це робить викликач.
 *
 * <p>Відмінності від старої реалізації в MainController: прев'ю відео — через
 * {@link MediaContent#videoThumbnail} (раніше дублювалось), колір тексту бульбашки задає CSS
 * (а не inline-стиль, що перебивав тему), файл відкривається у фоновому потоці (раніше
 * {@code Desktop.browse} на потоці JavaFX міг підвісити вікно).
 */
public final class MessageRenderer {

    /** Що рендерер бере в екрана чату. Усі методи викликаються в потоці JavaFX. */
    public interface Host {
        ChatHead currentChat();
        User currentUser();
        /** Поточна максимальна ширина бульбашки (залежить від ширини вікна). */
        double bubbleMaxWidth();
        boolean isFromMe(Message m);
        /** Повідомлення зі стрічки за id (для цитати у відповіді) або null. */
        Message findShown(String messageId);

        // ── аватари й підписи ──
        void applyChatAvatar(Squircle target, ChatHead chat);
        void loadAvatar(String url, Squircle target);
        Paint initialsAvatar(String key, String name);
        /** Колір у форматі #RRGGBB або fallback, якщо рядок не схожий на колір. */
        String safeColor(String hex, String fallback);
        boolean isBot(Message m);
        Node botBadge();
        String replySenderName(Message original);
        String callPreview(String content, boolean mine);
        String secretTtlNotice(String content);

        // ── вміст, який будують інші модулі ──
        Node contactCard(String content, boolean mine);
        Node callCard(String content, boolean mine);
        Node voicePlayer(String content, boolean mine);
        Node audioPlayer(String url, String name, boolean mine);
        TextFlow richText(String content, boolean mine);

        // ── реакції ──
        HBox reactionsBox(Message m, boolean mine);
        void positionReactions(VBox bubble, HBox box, boolean mine);
        void updateReactionsSpacing(HBox box);
        void toggleReaction(Message m, String emoji, Point2D screenPoint);

        // ── оздоблення рядка ──
        void attachContextMenu(HBox row, Message m);
        void decorateBotKeyboard(HBox row, Message m);
        /** Викликається перед побудовою кожного рядка (наприклад, прибрати «порожній чат»). */
        void beforeRender();

        // ── дії ──
        void openProfile(String email);
        void openImage(Image image, ImageView source);
        void openVideo(String url, Image poster, StackPane source);
        void openStickerPack(String shortName);
        void scrollToMessage(String messageId);
        Sheets.Host sheets();
    }

    // ── статус повідомлення (галочки) — також використовуються при оновленні статусу ──
    public static final double STATUS_ICON_SCALE = 0.62;
    public static final Color TICK_PENDING = Color.web("rgba(255,255,255,0.5)");
    public static final Color TICK_SENT = Color.web("rgba(255,255,255,0.65)");
    public static final Color TICK_READ = Color.WHITE;
    public static final String ICON_CLOCK = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM18 12A0.75 0.75 0 0 1 17.25 12.75L12 12.75A0.75 0.75 0 0 1 11.25 12L11.25 6.75A0.75 0.75 0 0 1 12.75 6.75L12.75 11.25L17.25 11.25A0.75 0.75 0 0 1 18 12Z";
    public static final String ICON_SINGLE_TICK = "M21.53 7.28L9.53 19.28A0.75 0.75 0 0 1 8.47 19.28L3.22 14.03A0.75 0.75 0 0 1 4.28 12.97L9 17.69L20.47 6.22A0.75 0.75 0 0 1 21.53 7.28Z";
    public static final String ICON_DOUBLE_TICK = "M14.03 8.04L5.63 16.29A0.75 0.75 0 0 1 4.57 16.29L0.97 12.75A0.75 0.75 0 1 1 2.03 11.68L5.1 14.7L12.98 6.96A0.75 0.75 0 1 1 14.03 8.04ZM23.04 6.97A0.75 0.75 0 0 0 21.97 6.96L14.1 14.7L12.33 12.96A0.75 0.75 0 0 0 11.28 14.04L13.57 16.29A0.75 0.75 0 0 0 14.62 16.29L23.02 8.04A0.75 0.75 0 0 0 23.04 6.97Z";
    public static final String ICON_EDIT = "M21.31 6.88L17.12 2.69A1.5 1.5 0 0 0 15 2.69L3.44 14.25A1.49 1.49 0 0 0 3 15.31L3 19.5A1.5 1.5 0 0 0 4.5 21L8.69 21A1.49 1.49 0 0 0 9.75 20.56L21.31 9A1.5 1.5 0 0 0 21.31 6.88ZM8.69 19.5L4.5 19.5L4.5 15.31L12.75 7.06L16.94 11.25ZM18 10.19L13.81 6L16.06 3.75L20.25 7.94Z";

    /** id вузла з медіа в бульбашці (за ним працюють альбоми й шар прогресу надсилання). */
    public static final String MEDIA_ID = "media-content";

    private static final String ICON_PLAY = "M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z";
    private static final String ICON_FILE = "M20.03 7.72L14.78 2.47A0.75 0.75 0 0 0 14.25 2.25L5.25 2.25A1.5 1.5 0 0 0 3.75 3.75L3.75 20.25A1.5 1.5 0 0 0 5.25 21.75L18.75 21.75A1.5 1.5 0 0 0 20.25 20.25L20.25 8.25A0.75 0.75 0 0 0 20.03 7.72ZM15 4.81L17.69 7.5L15 7.5ZM18.75 20.25L5.25 20.25L5.25 3.75L13.5 3.75L13.5 8.25A0.75 0.75 0 0 0 14.25 9L18.75 9L18.75 20.25Z";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    /** Одиночне фото/прев'ю відео: не ширше й не вище (високі кадри стають вужчими, як у iMessage). */
    private static final double MEDIA_MAX_W = 250, MEDIA_MAX_H = 340;
    private static final double ALBUM_W = 300, ALBUM_GAP = 3;
    static final String SENT = "msg-bubble-sent", RECEIVED = "msg-bubble-received";

    private final Host host;

    public MessageRenderer(Host host) {
        this.host = host;
    }

    // ═══════════════════════════ рядок повідомлення ═══════════════════════════

    /**
     * Рядок повідомлення.
     *
     * @param content вміст (див. формат у документації класу)
     * @param mine    моє повідомлення (праворуч, із галочками)
     * @param isSent  сервер підтвердив надсилання (інакше — годинник)
     * @param isRead  прочитано співрозмовником (дві галочки)
     * @param animate зіграти появу (нове повідомлення, а не історія)
     * @param msg     саме повідомлення; null — локальний плейсхолдер (без реакцій і меню)
     */
    public HBox build(String content, boolean mine, boolean isSent, boolean isRead, boolean animate, Message msg) {
        return build(content, mine, isSent, isRead, animate, msg, msg != null ? msg.getReplyToMessageId() : null);
    }

    /**
     * Моє текстове повідомлення, ще не підтверджене сервером (годинник замість галочок).
     * Цитата відповіді малюється одразу, щоб після підтвердження бульбашка не «підстрибнула»;
     * реакції й меню додає {@link #bindSent}, коли буде справжній id.
     */
    public HBox buildPending(String content, String replyToId, boolean animate) {
        return build(content, true, false, false, animate, null, replyToId);
    }

    /**
     * Сервер підтвердив надсилання: прив'язати повідомлення до вже показаного рядка
     * (дані, шар реакцій, контекстне меню) без перебудови — нічого не зсувається.
     */
    public void bindSent(HBox row, Message msg) {
        row.setUserData(msg);
        Node last = row.getChildren().isEmpty() ? null : row.getChildren().get(row.getChildren().size() - 1);
        if (last instanceof VBox bubble && bubble.lookup("#reactions-box") == null) {
            attachReactions(row, bubble, msg, true);   // шар реакцій не керується розміткою — висота не змінюється
        }
        host.attachContextMenu(row, msg);
    }

    private HBox build(String content, boolean mine, boolean isSent, boolean isRead, boolean animate, Message msg, String replyToId) {
        host.beforeRender();

        HBox row = new HBox(8);
        row.setAlignment(mine ? Pos.CENTER_RIGHT : Pos.BOTTOM_LEFT);
        row.getStyleClass().add("msg-row");
        if (msg != null) row.setUserData(msg);   // за ним працюють відповіді, альбоми й поллер
        if (!mine && showsAuthors()) row.getChildren().add(senderAvatar(msg));

        VBox bubble = new VBox(5);
        bubble.setMaxWidth(host.bubbleMaxWidth());
        bubble.getProperties().put("adaptive-bubble", Boolean.TRUE);

        Label who = senderLabel(msg, mine);
        if (who != null) bubble.getChildren().add(who);
        Node quote = replyHeader(replyToId, mine);
        if (quote != null) bubble.getChildren().add(quote);

        bubble.getChildren().addAll(content(content, mine, msg, bubble), metaRow(msg, mine, isSent, isRead));
        BubbleMeta.place(bubble, mine);
        if (msg != null) attachReactions(row, bubble, msg, mine);
        row.getChildren().add(bubble);

        if (msg != null) host.attachContextMenu(row, msg);
        if (animate) playAppear(bubble, mine && !isSent); else bubble.setOpacity(1);
        if (!mine && msg != null) host.decorateBotKeyboard(row, msg);
        return row;
    }

    /** Аватар поруч із повідомленням потрібен лише там, де авторів багато. */
    private boolean showsAuthors() {
        ChatHead chat = host.currentChat();
        return chat != null && (chat.isGroup() || chat.isChannel());
    }

    /** Аватар автора чужого повідомлення (у каналі — аватар каналу). Клік відкриває профіль. */
    private Node senderAvatar(Message msg) {
        Squircle ava = new Squircle(16);
        ava.setFill(Color.valueOf("#8E8E93"));
        ava.setStroke(Color.TRANSPARENT);

        ChatHead chat = host.currentChat();
        boolean channelPost = chat != null && chat.isChannel();
        if (channelPost) {
            host.applyChatAvatar(ava, chat);
        } else if (msg != null && msg.getAvatarUrl() != null && !msg.getAvatarUrl().isEmpty()) {
            host.loadAvatar(msg.getAvatarUrl(), ava);
        } else if (msg != null && msg.getSenderId() != null) {
            String name = msg.getSenderName() != null ? msg.getSenderName()
                    : msg.getSenderEmail() != null ? msg.getSenderEmail() : "?";
            ava.setFill(host.initialsAvatar(msg.getSenderId(), name));
        }

        if (msg != null && msg.getSenderEmail() != null && !channelPost) {
            ava.setCursor(Cursor.HAND);
            ava.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY) host.openProfile(msg.getSenderEmail());
            });
        }
        StackPane pane = new StackPane(ava);
        pane.setId("msg-avatar");
        pane.setPadding(new Insets(0, 0, 0, 5));
        return pane;
    }

    /** Ім'я автора над бульбашкою — лише в групах і каналах (у каналі — назва каналу). */
    private Label senderLabel(Message msg, boolean mine) {
        ChatHead chat = host.currentChat();
        if (mine || msg == null || chat == null || !(chat.isGroup() || chat.isChannel())) return null;

        boolean inChannel = chat.isChannel();
        String who = inChannel ? chat.getName()
                : msg.getSenderName() != null && !msg.getSenderName().isBlank() ? msg.getSenderName()
                : msg.getSenderEmail() != null ? msg.getSenderEmail().split("@")[0] : "?";
        Label label = new Label(who);
        label.getStyleClass().add("msg-sender-name");
        label.setMaxWidth(Double.MAX_VALUE);
        if (!inChannel && host.isBot(msg)) {
            label.setGraphic(host.botBadge());
            label.setContentDisplay(ContentDisplay.RIGHT);
            label.setGraphicTextGap(5);
        }

        String color;
        if (inChannel) {
            color = accentHex();
        } else {
            // Колір імені — аура профілю, а якщо її немає — стабільний колір за id (як у Telegram)
            color = host.safeColor(msg.getSenderAura(), null);
            if (color == null) {
                Color c = CreateChatController.colorFor(msg.getSenderId());
                // Кольори аватарів темні: на темній бульбашці ім'я треба висвітлити
                if (edu.linkup.utils.ThemeManager.getInstance().isDarkMode()) c = c.interpolate(Color.WHITE, 0.45);
                color = String.format("#%02X%02X%02X", (int) (c.getRed() * 255), (int) (c.getGreen() * 255), (int) (c.getBlue() * 255));
            }
        }
        label.setStyle("-fx-text-fill: " + color + ";");
        if (!inChannel && msg.getSenderEmail() != null) {
            label.setCursor(Cursor.HAND);
            label.setOnMouseClicked(e -> host.openProfile(msg.getSenderEmail()));
        }
        return label;
    }

    /** Цитата повідомлення, на яке відповідають (клік — прокрутити до нього). */
    private Node replyHeader(String replyId, boolean mine) {
        if (replyId == null) return null;
        Message original = host.findShown(replyId);
        if (original == null) return null;

        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().addAll("reply-quote", mine ? "reply-mine" : "reply-other");

        Region line = new Region();
        line.getStyleClass().add("reply-line");
        Label name = new Label(host.replySenderName(original));
        name.getStyleClass().add("reply-name");
        Label preview = new Label(replyPreview(original));
        LuIcons.decorate(preview);
        preview.getStyleClass().add("reply-preview");

        header.getChildren().addAll(line, new VBox(1, name, preview));
        header.setOnMouseClicked(e -> host.scrollToMessage(replyId));
        return header;
    }

    /** Короткий текст цитованого повідомлення (до 35 символів, тип вмісту — словом). */
    private String replyPreview(Message original) {
        LanguageManager lang = LanguageManager.getInstance();
        String c = original.getContent();
        String text;
        MediaContent media = MediaContent.parse(c);
        if (c == null) text = "...";
        else if (ServiceContent.kind(c) != null) text = ServiceContent.preview(c);
        else if (c.startsWith("CONTACT:")) text = "👤 " + tr("chatmenu.contact", "Контакт");
        else if (c.startsWith("CALL:")) {
            User me = host.currentUser();
            text = host.callPreview(c, original.getSenderId() != null && me != null && original.getSenderId().equals(me.getId()));
        }
        else if (c.startsWith("STICKER:")) text = lang.getString("preview.sticker");
        else if (media != null && media.hasCaption()) text = media.captionPreview();
        else if (c.startsWith("IMAGE:") || c.startsWith("WEBP:")) text = lang.getString("preview.image");
        else if (c.startsWith("VIDEO:")) text = lang.getString("preview.video");
        else if (c.startsWith("AUDIO:")) text = lang.getString("preview.audio");
        else if (c.startsWith("VOICE:")) text = "🎤 " + tr("voice.title", "Голосове повідомлення");
        else if (c.startsWith("FILE:")) {
            String[] parts = c.substring(5).split("\\|");
            text = "📎 " + (parts.length > 1 ? parts[1] : lang.getString("preview.file"));
        } else text = c;
        text = text.replaceAll("\\s+", " ").trim();
        return text.length() > 35 ? text.substring(0, 32) + "..." : text;
    }

    // ═══════════════════════════ вміст за типом ═══════════════════════════

    /** Вузол вмісту; заодно задає бульбашці фон (кольорова «пігулка» або прозора для медіа). */
    private Node content(String content, boolean mine, Message msg, VBox bubble) {
        if (content.startsWith("CONTACT:")) return colored(bubble, mine, host.contactCard(content, mine));
        if (content.startsWith("CALL:")) return colored(bubble, mine, host.callCard(content, mine));
        if (content.startsWith("SECRET_TTL:")) {
            Label l = new Label("⏱ " + host.secretTtlNotice(content));
            LuIcons.decorate(l);
            l.getStyleClass().add("secret-service-pill");
            bubble.setStyle("-fx-padding: 2; -fx-background-color: transparent; -fx-effect: null;");
            return l;
        }
        if (content.equals(SecretVault.LOCKED)) {
            Label l = new Label("🔒 " + tr("secret.locked", "Недоступно на цьому пристрої"));
            LuIcons.decorate(l);
            l.getStyleClass().add("secret-locked-text");
            return colored(bubble, mine, l);
        }
        if (content.startsWith("STICKER:")) return sticker(content.substring(8), bubble);
        if (content.startsWith("IMAGE:")) return withCaption(image(content), MediaContent.parse(content), mine, bubble);
        if (content.startsWith("WEBP:")) return webp(content.substring(5).split("\\|")[0], bubble);
        if (content.startsWith("VIDEO:")) return withCaption(video(content.substring(6).split("\\|")[0]), MediaContent.parse(content), mine, bubble);
        if (content.startsWith("VOICE:")) return colored(bubble, mine, host.voicePlayer(content, mine));
        if (content.startsWith("AUDIO:")) {
            String[] parts = content.substring(6).split("\\|");
            if (MediaUrls.isLegacyCloudinary(parts[0])) {   // плеєр для мертвого файлу не створюємо
                return colored(bubble, mine, fileCard(parts.length > 1 ? parts[1] : tr("preview.audio", "Аудіо"), parts[0], mine));
            }
            Node player = host.audioPlayer(parts[0], parts.length > 1 ? parts[1] : "0:00", mine);
            colored(bubble, mine, player);
            bubble.setStyle("-fx-padding: 0; -fx-background-color: transparent;");   // у плеєра власна підкладка
            return player;
        }
        if (content.startsWith("FILE:")) {
            String[] parts = content.substring(5).split("\\|");
            return colored(bubble, mine, fileCard(parts.length > 1 ? parts[1] : "File", parts[0], mine));
        }
        ServiceContent.Kind service = ServiceContent.kind(content);
        if (service == ServiceContent.Kind.AUTO_DELETE) {
            bubble.setStyle("-fx-padding: 2; -fx-background-color: transparent; -fx-effect: null;");
            return ServiceCards.pill(ServiceContent.preview(content));
        }
        if (service != null) return colored(bubble, mine, ServiceCards.card(content, msg, host.bubbleMaxWidth() - 50, host.sheets()));
        return text(content, mine, msg, bubble);
    }

    /** Звичайна кольорова бульбашка (моя — акцент, чужа — сіра). */
    private static Node colored(VBox bubble, boolean mine, Node content) {
        bubble.getStyleClass().add(mine ? SENT : RECEIVED);
        return content;
    }

    /** Текст; ~теги й посилання — клікабельні. Колір і шрифт задає CSS теми. */
    private Node text(String content, boolean mine, Message msg, VBox bubble) {
        Region node;
        if (Mentions.hasRich(content)) {
            TextFlow rich = host.richText(content, mine);
            rich.setMaxWidth(host.bubbleMaxWidth() - 50);
            node = rich;
        } else {
            Label l = new Label(content);
            l.setWrapText(true);
            l.setMinHeight(Region.USE_PREF_SIZE);   // багаторядковий текст (боти, \n) — без «…»
            l.setMaxWidth(host.bubbleMaxWidth() - 50);
            l.getStyleClass().add("message-text");
            node = l;
        }
        node.getProperties().put("adaptive-text", Boolean.TRUE);   // ширину перераховують при зміні розміру вікна
        bubble.getStyleClass().add(mine ? SENT : RECEIVED);
        if (msg != null && msg.isMentionsMe() && !mine) bubble.getStyleClass().add("msg-bubble-mentions-me");
        return node;
    }

    /** Стікер: з набору (клік відкриває набір, як у Telegram) або вбудований у застосунок. */
    private Node sticker(String info, VBox bubble) {
        ImageView iv = new ImageView();
        iv.setFitHeight(140);
        iv.setFitWidth(140);
        iv.setPreserveRatio(true);
        if (info.startsWith("URL:")) {
            String raw = info.substring(4);
            if (MediaUrls.isLegacyCloudinary(raw)) return MediaPlaceholder.create(140, 140, null);
            Image st = new Image(StickerService.thumb(raw, 280), true);
            iv.setImage(st);
            MediaLoad.whenReady(st, ok -> MediaRestore.forget(raw), () -> {
                StackPane stub = MediaPlaceholder.create(140, 140, null);
                if (iv.getParent() instanceof javafx.scene.layout.Pane parent) {
                    int at = parent.getChildren().indexOf(iv);
                    if (at >= 0) parent.getChildren().set(at, stub);
                }
            });
            String pack = StickerService.packOf(raw);
            if (pack != null) {
                iv.setCursor(Cursor.HAND);
                iv.setOnMouseClicked(e -> {
                    if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                        e.consume();
                        host.openStickerPack(pack);
                    }
                });
            }
        } else {
            var res = MessageRenderer.class.getResourceAsStream("/edu/linkup/images/" + info);
            if (res == null) return MediaPlaceholder.create(140, 140, null);   // стікер є лише в іншій версії програми
            iv.setImage(new Image(res));
        }
        bubble.setStyle("-fx-padding: 5; -fx-background-color: transparent; -fx-effect: null;");
        return iv;
    }

    /** Фото: заглушка зі спінером, потім картинка в справжніх пропорціях. */
    private Node image(String content) {
        String raw = content.substring(6).split("\\|")[0];
        if (SecureMedia.isSealed(raw)) return sealedImage(raw);
        // Старий Cloudinary: файлів там більше немає — одразу охайна заглушка, без запитів
        if (MediaUrls.isLegacyCloudinary(raw)) return missing(null);
        String url = MediaSender.displayUrl(raw);
        // Локальне прев'ю (поки фото надсилається): поворот із EXIF, як показує телефон
        int exif = 1;
        if (url.startsWith("file:")) {
            try { exif = CompressionUtils.exifOrientation(new File(URI.create(url))); } catch (Exception ignored) { }
        }
        final int orientation = exif;

        // Щойно надіслане фото вже декодоване (MediaSender) — бульбашка одразу у фінальному розмірі
        Image preview = MediaSender.previewImage(url);
        Image img = preview != null ? preview : new Image(url, true);
        ImageView iv = new ImageView(img);
        iv.setFitWidth(MEDIA_MAX_W);
        iv.setPreserveRatio(true);
        ProgressIndicator spinner = spinner(40);
        StackPane box = mediaBox(spinner, iv);
        Rectangle clip = (Rectangle) box.getClip();

        java.util.function.Consumer<Image> onReady = ready -> {
            MediaRestore.forget(raw);
            spinner.setVisible(false);
            box.setStyle("-fx-background-color: transparent;");
            boolean sideways = orientation >= 5;
            sizeMedia(box, clip, iv, sideways ? ready.getHeight() : ready.getWidth(), sideways ? ready.getWidth() : ready.getHeight());
            if (sideways) {
                double fw = iv.getFitWidth();
                iv.setFitWidth(iv.getFitHeight());
                iv.setFitHeight(fw);
                iv.setRotate(orientation == 8 || orientation == 7 ? -90 : 90);
            } else if (orientation == 3 || orientation == 4) {
                iv.setRotate(180);
            }
            iv.setCursor(Cursor.HAND);
            // На весь екран — у повній якості (прев'ю лише 640 px)
            iv.setOnMouseClicked(e -> host.openImage(preview != null ? new Image(url) : ready, iv));
        };
        Runnable[] retry = new Runnable[1];
        retry[0] = () -> {
            Image again = new Image(url, true);
            iv.setImage(again);
            MediaLoad.whenReady(again, onReady, () -> mediaFailed(raw, box, spinner, retry[0]));
        };
        MediaLoad.whenReady(img, onReady, () -> mediaFailed(raw, box, spinner, retry[0]));
        return box;
    }

    /**
     * Фото із секретного чату: шифротекст завантажується й розшифровується у фоні ({@link SecureMedia}),
     * декодується з пам'яті (JavaFX, а WEBP — через ImageIO). На диск розшифроване фото не пишеться.
     */
    private Node sealedImage(String urlWithKey) {
        ImageView iv = new ImageView();
        iv.setPreserveRatio(true);
        ProgressIndicator spinner = spinner(40);
        StackPane box = mediaBox(spinner, iv);
        Rectangle clip = (Rectangle) box.getClip();
        Runnable[] load = new Runnable[1];
        load[0] = () -> {
        Thread t = new Thread(() -> {
            try {
                byte[] bytes = SecureMedia.open(urlWithKey);
                Image fx = new Image(new java.io.ByteArrayInputStream(bytes));
                if (fx.isError() || fx.getWidth() <= 0) {
                    java.awt.image.BufferedImage decoded = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(bytes));
                    if (decoded == null) throw new IllegalStateException("unsupported image");
                    fx = javafx.embed.swing.SwingFXUtils.toFXImage(decoded, null);
                }
                java.util.Arrays.fill(bytes, (byte) 0);
                Image ready = fx;
                Platform.runLater(() -> {
                    MediaRestore.forget(urlWithKey);
                    iv.setImage(ready);
                    spinner.setVisible(false);
                    box.setStyle("-fx-background-color: transparent;");
                    sizeMedia(box, clip, iv, ready.getWidth(), ready.getHeight());
                    iv.setCursor(Cursor.HAND);
                    iv.setOnMouseClicked(e -> host.openImage(ready, iv));
                });
            } catch (Exception e) {
                Platform.runLater(() -> mediaFailed(urlWithKey, box, spinner, load[0]));
            }
        }, "e2e-image");
        t.setDaemon(true);
        t.start();
        };
        load[0].run();
        return box;
    }

    /** WEBP: JavaFX сам не читає — декодуємо через ImageIO (webp-imageio) у фоні. */
    private Node webp(String url, VBox bubble) {
        ImageView iv = new ImageView();
        iv.setFitWidth(MEDIA_MAX_W);
        iv.setPreserveRatio(true);
        ProgressIndicator spinner = spinner(40);
        StackPane box = mediaBox(spinner, iv);
        Rectangle clip = (Rectangle) box.getClip();
        bubble.setStyle("-fx-padding: 0; -fx-background-color: transparent;");
        if (MediaUrls.isLegacyCloudinary(url)) return missing(null);

        Runnable[] load = new Runnable[1];
        load[0] = () -> {
        Thread t = new Thread(() -> {
            try {
                java.awt.image.BufferedImage decoded = javax.imageio.ImageIO.read(URI.create(url).toURL());
                if (decoded == null) throw new IllegalStateException("unsupported image");
                Image fx = javafx.embed.swing.SwingFXUtils.toFXImage(decoded, null);
                Platform.runLater(() -> {
                    MediaRestore.forget(url);
                    iv.setImage(fx);
                    spinner.setVisible(false);
                    box.setStyle("-fx-background-color: transparent;");
                    sizeMedia(box, clip, iv, fx.getWidth(), fx.getHeight());
                    iv.setCursor(Cursor.HAND);
                    iv.setOnMouseClicked(e -> host.openImage(fx, iv));
                });
            } catch (Exception e) {
                Platform.runLater(() -> mediaFailed(url, box, spinner, load[0]));
            }
        }, "webp-decode");
        t.setDaemon(true);
        t.start();
        };
        load[0].run();
        return box;
    }

    /**
     * Відео: обкладинка ({@code .jpg} поруч із відео в сховищі) + кнопка відтворення; клік відкриває плеєр.
     * Обкладинки немає (локальний файл, ще не завантажилась, не вдалося) — темна плашка з «▶».
     */
    private Node video(String url) {
        if (SecureMedia.isSealed(url)) return sealedVideo(url);
        if (MediaUrls.isLegacyCloudinary(url)) return missing(null);
        String posterUrl = MediaContent.videoThumbnail(url);
        StackPane pane = new StackPane();
        pane.setPrefSize(MEDIA_MAX_W, 140);
        pane.setStyle("-fx-background-color: rgba(0,0,0,0.8); -fx-background-radius: 16; -fx-cursor: hand;");
        Rectangle clip = new Rectangle(MEDIA_MAX_W, 140);
        clip.setArcWidth(16);
        clip.setArcHeight(16);
        pane.setClip(clip);

        Image poster = posterUrl != null ? new Image(posterUrl, true) : null;
        ImageView thumb = new ImageView(poster);
        thumb.setFitWidth(MEDIA_MAX_W);
        thumb.setFitHeight(140);
        thumb.setPreserveRatio(false);

        StackPane play = playBadge(44, 1.3);
        play.setVisible(false);
        ProgressIndicator spinner = spinner(30);

        MediaLoad.whenReady(poster, ready -> {
            spinner.setVisible(false);
            play.setVisible(true);
            // Прев'ю — у справжніх пропорціях (вертикальне відео не сплющується в 250×140)
            sizeMedia(pane, clip, thumb, ready.getWidth(), ready.getHeight());
        }, () -> {
            // Без обкладинки — просто плашка відео (помилки обкладинки не показуємо)
            spinner.setVisible(false);
            play.setVisible(true);
        });
        pane.getChildren().addAll(thumb, spinner, play);

        // Наведення: кнопка відтворення трохи більшає (одна анімація за раз — без смикання)
        ScaleTransition up = new ScaleTransition(Motion.T_BASE, play);
        up.setToX(1.15);
        up.setToY(1.15);
        up.setInterpolator(Motion.EASE_OUT);
        ScaleTransition down = new ScaleTransition(Motion.T_BASE, play);
        down.setToX(1.0);
        down.setToY(1.0);
        pane.setOnMouseEntered(e -> { down.stop(); Motion.playExclusive(up); });
        pane.setOnMouseExited(e -> { up.stop(); Motion.playExclusive(down); });

        pane.setOnMouseClicked(e -> host.openVideo(url, poster, pane));
        return pane;
    }

    /**
     * Відео із секретного чату: кадру-прев'ю немає (сервер бачить лише шифротекст і не може його зробити) —
     * темна плашка з «▶» і замком. Клік: розшифрування в тимчасовий файл і плеєр.
     */
    private Node sealedVideo(String urlWithKey) {
        StackPane pane = new StackPane();
        pane.setPrefSize(MEDIA_MAX_W, 140);
        pane.setMaxSize(MEDIA_MAX_W, 140);
        pane.setStyle("-fx-background-color: #1c1c1e; -fx-background-radius: 16; -fx-cursor: hand;");
        Rectangle clip = new Rectangle(MEDIA_MAX_W, 140);
        clip.setArcWidth(16);
        clip.setArcHeight(16);
        pane.setClip(clip);
        Label lock = new Label("🔒 " + tr("e2e.media_label", "Наскрізне шифрування"));
        LuIcons.decorate(lock);
        lock.setStyle("-fx-text-fill: rgba(255,255,255,0.7); -fx-font-size: 11px;");
        StackPane.setAlignment(lock, Pos.BOTTOM_LEFT);
        StackPane.setMargin(lock, new Insets(0, 0, 8, 10));
        pane.getChildren().addAll(playBadge(44, 1.3), lock);
        pane.setOnMouseClicked(e -> host.openVideo(urlWithKey, null, pane));
        return pane;
    }

    /** Картка файлу; клік відкриває його в браузері системи. */
    private Node fileCard(String fileName, String url, boolean mine) {
        HBox card = new HBox(10);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("file-card");
        if (mine) card.setStyle("-fx-background-color: rgba(255,255,255,0.2);");

        SVGPath icon = new SVGPath();
        icon.setContent(ICON_FILE);
        icon.getStyleClass().add("file-icon");
        Label name = new Label(fileName);
        name.getStyleClass().add("file-name");
        Label hint = new Label(tr("preview.file_click_hint", "Натисніть, щоб відкрити"));
        hint.getStyleClass().add("file-hint");
        card.getChildren().addAll(icon, new VBox(2, name, hint));

        if (MediaUrls.isLegacyCloudinary(url)) {   // файлу вже немає: без кліку й без порожньої сторінки в браузері
            hint.setText(tr("media.gone", "Файл більше недоступний"));
            card.setOpacity(0.6);
            card.setCursor(Cursor.DEFAULT);
            return card;
        }

        card.setOnMouseClicked(e -> {
            // Desktop.browse може думати секунду — не на потоці JavaFX, щоб вікно не підвисало
            Thread t = new Thread(() -> {
                try {
                    if (SecureMedia.isSealed(url)) {
                        // Файл із секретного чату: розшифрувати в тимчасовий файл і відкрити програмою системи
                        String ext = fileName.contains(".") ? fileName.substring(fileName.lastIndexOf('.')) : ".bin";
                        java.awt.Desktop.getDesktop().open(SecureMedia.openToFile(url, ext));
                    } else {
                        java.awt.Desktop.getDesktop().browse(URI.create(url));
                    }
                }
                catch (Exception ex) { System.err.println("[file] не вдалося відкрити: " + ex.getMessage()); }
            }, "open-file");
            t.setDaemon(true);
            t.start();
        });
        return card;
    }

    // ═══════════════════════════ медіа: розміри, підпис, помилка ═══════════════════════════

    /** Контейнер медіа 250×250 зі спінером поки картинка вантажиться (кліп із заокругленням — у getClip()). */
    private static StackPane mediaBox(ProgressIndicator spinner, ImageView iv) {
        StackPane box = new StackPane(spinner, iv);
        box.setAlignment(Pos.CENTER);
        box.setPrefSize(MEDIA_MAX_W, MEDIA_MAX_W);
        box.setStyle("-fx-background-color: rgba(200,200,200,0.2); -fx-background-radius: 20;");
        Rectangle clip = new Rectangle(MEDIA_MAX_W, MEDIA_MAX_W);
        clip.setArcWidth(20);
        clip.setArcHeight(20);
        box.setClip(clip);
        return box;
    }

    /** Розміри контейнера, кліпа й ImageView за справжніми пропорціями картинки. */
    private static void sizeMedia(Region box, Rectangle clip, ImageView iv, double imgW, double imgH) {
        double[] s = MediaLoad.fit(imgW, imgH, MEDIA_MAX_W, MEDIA_MAX_H);
        iv.setPreserveRatio(false);
        iv.setFitWidth(s[0]);
        iv.setFitHeight(s[1]);
        box.setMinSize(s[0], s[1]);
        box.setPrefSize(s[0], s[1]);
        box.setMaxSize(s[0], s[1]);
        clip.setWidth(s[0]);
        clip.setHeight(s[1]);
    }

    /** Заглушка зниклого медіа розміру бульбашки. */
    private static StackPane missing(String hint) {
        StackPane box = MediaPlaceholder.create(MEDIA_MAX_W, MEDIA_PLACEHOLDER_H, hint);
        Rectangle clip = new Rectangle(MEDIA_MAX_W, MEDIA_PLACEHOLDER_H);
        clip.setArcWidth(20);
        clip.setArcHeight(20);
        box.setClip(clip);
        return box;
    }

    private static final double MEDIA_PLACEHOLDER_H = 150;

    /**
     * Медіа не завантажилось: для наших файлів — запит на повернення з архіву
     * ({@link MediaRestore}); тим часом і назавжди (якщо файлу немає) — нейтральна заглушка.
     * Коли файл повернувся — блок відновлюється і {@code retry} вантажить його знову.
     */
    private static void mediaFailed(String url, StackPane box, Node spinner, Runnable retry) {
        mediaFailed(url, box, spinner, retry, MEDIA_MAX_W, MEDIA_PLACEHOLDER_H, true);
    }

    private static void mediaFailed(String url, StackPane box, Node spinner, Runnable retry, double w, double h, boolean hints) {
        if (spinner != null) spinner.setVisible(false);
        // Як було до заглушки — щоб повернути, коли файл знайдеться
        List<Node> original = new ArrayList<>(box.getChildren());
        String style = box.getStyle();
        double[] size = {box.getMinWidth(), box.getMinHeight(), box.getPrefWidth(), box.getPrefHeight(), box.getMaxWidth(), box.getMaxHeight()};
        Rectangle clip = box.getClip() instanceof Rectangle r ? r : null;
        double[] clipSize = clip != null ? new double[]{clip.getWidth(), clip.getHeight()} : null;
        javafx.event.EventHandler<? super MouseEvent> click = box.getOnMouseClicked();

        MediaPlaceholder.fill(box, w, h, null);
        MediaRestore.recover(url, () -> {
            box.getStyleClass().remove("media-missing");
            box.setStyle(style);
            box.setMinSize(size[0], size[1]);
            box.setPrefSize(size[2], size[3]);
            box.setMaxSize(size[4], size[5]);
            if (clip != null) { clip.setWidth(clipSize[0]); clip.setHeight(clipSize[1]); }
            box.setOnMouseClicked(click);
            box.getChildren().setAll(original);
            if (spinner != null) spinner.setVisible(true);
            if (retry != null) retry.run();
        }, outcome -> {
            if (box.getStyleClass().contains("media-missing"))
                MediaPlaceholder.fill(box, w, h, hints ? MediaRestore.hint(outcome) : null);
        });
    }

    /** Підпис під фото/відео в тій самій бульбашці; без підпису бульбашка прозора. */
    private static Node withCaption(Node media, MediaContent mc, boolean mine, VBox bubble) {
        media.setId(MEDIA_ID);
        if (mc == null || !mc.hasCaption()) {
            bubble.setStyle("-fx-padding: 0; -fx-background-color: transparent;");
            return media;
        }
        VBox box = new VBox(6, media, captionLabel(mc.caption(), mine, MEDIA_MAX_W));
        box.setId(MEDIA_ID);
        media.setId(null);
        markCaptionBubble(bubble, mine);
        return box;
    }

    private static void markCaptionBubble(VBox bubble, boolean mine) {
        if (!bubble.getStyleClass().contains(mine ? SENT : RECEIVED)) bubble.getStyleClass().add(mine ? SENT : RECEIVED);
        if (!bubble.getStyleClass().contains("media-caption-bubble")) bubble.getStyleClass().add("media-caption-bubble");
        bubble.setStyle("-fx-padding: 4 4 6 4;");
    }

    private static Label captionLabel(String caption, boolean mine, double width) {
        Label cap = new Label(caption);
        cap.getStyleClass().add("media-caption");
        cap.setWrapText(true);
        cap.setMaxWidth(width);
        cap.setMinHeight(Region.USE_PREF_SIZE);
        cap.setPadding(new Insets(0, 8, 0, 8));
        cap.setStyle("-fx-font-size: 14px; -fx-text-fill: " + (mine ? "white" : "-fx-text-primary") + ";");
        return cap;
    }

    private static ProgressIndicator spinner(double size) {
        ProgressIndicator p = new ProgressIndicator();
        p.setMaxSize(size, size);
        p.setStyle("-fx-progress-color: -fx-accent;");
        return p;
    }

    /** Кругла напівпрозора кнопка «▶» поверх відео. */
    private static StackPane playBadge(double size, double iconScale) {
        StackPane play = new StackPane();
        play.setMaxSize(size, size);
        play.setStyle("-fx-background-color: rgba(0,0,0,0.5); -fx-background-radius: " + size / 2 + ";");
        SVGPath tri = new SVGPath();
        tri.setContent(ICON_PLAY);
        tri.setFill(Color.WHITE);
        tri.setScaleX(iconScale);
        tri.setScaleY(iconScale);
        tri.setTranslateX(iconScale > 1 ? 2 : 1.5);
        play.getChildren().add(tri);
        play.setMouseTransparent(true);
        return play;
    }

    // ═══════════════════════════ час, статус, реакції, поява ═══════════════════════════

    /** Рядок під вмістом: олівець «змінено», ⏱ (секретний чат), час і (для моїх) галочки. */
    private static HBox metaRow(Message msg, boolean mine, boolean isSent, boolean isRead) {
        HBox meta = new HBox(5);
        meta.setAlignment(Pos.CENTER_RIGHT);
        meta.setId(BubbleMeta.ID);

        if (msg != null && msg.isEdited()) {
            SVGPath pencil = new SVGPath();
            pencil.setContent(ICON_EDIT);
            pencil.getStyleClass().add("message-edited");
            pencil.setScaleX(0.48);
            pencil.setScaleY(0.48);
            meta.getChildren().add(pencil);
        }
        if (msg != null && msg.getTtlSeconds() != null && msg.getTtlSeconds() > 0) {
            Label ttl = new Label("⏱");
            ttl.setId("secret-ttl");
            ttl.getStyleClass().add("secret-ttl-badge");
            meta.getChildren().add(ttl);
        }

        LocalTime at = msg != null && msg.getTimestamp() != null ? msg.getTimestamp().toLocalTime() : LocalTime.now();
        Label time = new Label(at.format(TIME));
        time.getStyleClass().add("message-time");
        meta.getChildren().add(time);

        if (mine) meta.getChildren().add(statusIcon(isSent, isRead));
        return meta;
    }

    /** Годинник (надсилається) / одна галочка (надіслано) / дві (прочитано). id = status-icon. */
    public static SVGPath statusIcon(boolean isSent, boolean isRead) {
        SVGPath icon = new SVGPath();
        icon.setId("status-icon");
        icon.setScaleX(STATUS_ICON_SCALE);
        icon.setScaleY(STATUS_ICON_SCALE);
        if (!isSent) {
            icon.setContent(ICON_CLOCK);
            icon.setFill(TICK_PENDING);
        } else if (isRead) {
            icon.setContent(ICON_DOUBLE_TICK);
            icon.setFill(TICK_READ);
        } else {
            icon.setContent(ICON_SINGLE_TICK);
            icon.setFill(TICK_SENT);
        }
        return icon;
    }

    /** Реакції «висять» на нижньому краї бульбашки (не впливають на її ширину); подвійний клік — швидка реакція. */
    private void attachReactions(HBox row, VBox bubble, Message msg, boolean mine) {
        HBox box = host.reactionsBox(msg, mine);
        box.getProperties().put("row", row);
        box.setManaged(false);
        bubble.getChildren().add(box);

        Runnable place = () -> host.positionReactions(bubble, box, mine);
        bubble.layoutBoundsProperty().addListener((o, a, b) -> place.run());
        box.layoutBoundsProperty().addListener((o, a, b) -> place.run());
        // Змінився склад реакцій (перша реакція, нова емодзі) — перерахувати розмір і місце
        box.getChildren().addListener((ListChangeListener<Node>) c -> {
            place.run();
            Platform.runLater(place);
        });
        host.updateReactionsSpacing(box);

        bubble.addEventHandler(MouseEvent.MOUSE_CLICKED, e -> {
            if (e.getButton() != MouseButton.PRIMARY || e.getClickCount() != 2 || e.isConsumed()) return;
            // userData рядка може оновитись (редагування) — беремо актуальне повідомлення
            Message target = row.getUserData() instanceof Message m ? m : msg;
            // Подвійний клік по тексту виділяє слово — прибираємо виділення, це жест реакції
            Node n = e.getPickResult() != null ? e.getPickResult().getIntersectedNode() : null;
            while (n != null && !(n instanceof TextArea)) n = n.getParent();
            if (n instanceof TextArea ta) ta.deselect();
            host.toggleReaction(target, Reactions.QUICK, new Point2D(e.getScreenX(), e.getScreenY()));
        });
    }

    /**
     * Поява нового повідомлення: невеликий підйом + легке збільшення + проявлення.
     * Без растрового кешу (текст не розмивається) і без власної прокрутки — за низ чату
     * відповідає правило followBottom екрана.
     */
    private static void playAppear(VBox bubble, boolean outgoing) {
        bubble.setTranslateY(outgoing ? 12 : 8);
        bubble.setScaleX(outgoing ? 0.96 : 0.98);
        bubble.setScaleY(outgoing ? 0.96 : 0.98);
        bubble.setOpacity(0);

        TranslateTransition fly = new TranslateTransition(Motion.T_BASE, bubble);
        fly.setToY(0);
        fly.setInterpolator(Motion.EASE_OUT);
        ScaleTransition grow = new ScaleTransition(Motion.T_BASE, bubble);
        grow.setToX(1);
        grow.setToY(1);
        grow.setInterpolator(Motion.EASE_OUT);
        FadeTransition fade = new FadeTransition(Motion.T_FAST, bubble);
        fade.setToValue(1);
        fade.setInterpolator(Motion.EASE_OUT);

        ParallelTransition pt = new ParallelTransition(fade, fly, grow);
        pt.setOnFinished(e -> {
            bubble.setTranslateY(0);
            bubble.setScaleX(1);
            bubble.setScaleY(1);
            bubble.setOpacity(1);
        });
        pt.play();
    }

    // ═══════════════════════════ альбоми ═══════════════════════════
    // Формат мобільного 1.6.1: кожне фото альбому — окреме повідомлення з однаковим album.
    // На екрані — одна картка-сітка в рядку ОСТАННЬОГО повідомлення (його час і статус), решта рядків сховані.

    /**
     * Склеїти сусідні повідомлення одного автора з однаковим album у сітки.
     * Змінюється лише те, що справді змінилось (сітка не перебудовується щоразу — без мерехтіння).
     */
    public void groupAlbums(List<Node> rowsInOrder) {
        List<HBox> rows = new ArrayList<>();
        List<MediaContent> media = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (Node n : rowsInOrder) {
            if (!(n instanceof HBox row) || !(row.getUserData() instanceof Message m)) continue;
            MediaContent mc = MediaContent.parse(m.getContent());
            rows.add(row);
            media.add(mc);
            keys.add(mc != null && mc.hasAlbum() && m.getSenderId() != null ? m.getSenderId() + "|" + mc.album() : null);
        }
        int i = 0;
        while (i < rows.size()) {
            int j = i + 1;
            if (keys.get(i) != null) while (j < rows.size() && keys.get(i).equals(keys.get(j))) j++;
            if (j - i >= 2) {
                StringBuilder sig = new StringBuilder();
                for (int k = i; k < j; k++) sig.append(((Message) rows.get(k).getUserData()).getId()).append(',');
                for (int k = i; k < j - 1; k++) setAlbumHidden(rows.get(k), true);
                applyAlbumGrid(rows.get(j - 1), new ArrayList<>(media.subList(i, j)), sig.toString());
            } else {
                setAlbumHidden(rows.get(i), false);
                restoreAlbumRow(rows.get(i));
            }
            i = j;
        }
        BubbleGroups.apply(new ArrayList<>(rowsInOrder), host::isFromMe);
    }

    /**
     * Перетворити медіа рядка на сітку альбому з цих елементів (використовується і для плейсхолдера надсилання).
     *
     * @param signature відбиток складу альбому: якщо не змінився — сітка не перебудовується
     */
    public void applyAlbumGrid(HBox row, List<MediaContent> items, String signature) {
        setAlbumHidden(row, false);
        if (signature.equals(row.getProperties().get("album-sig"))) return;
        restoreAlbumRow(row);
        Node media = row.lookup("#" + MEDIA_ID);
        if (media == null || !(media.getParent() instanceof VBox bubble)) return;
        boolean mine = row.getUserData() instanceof Message m ? host.isFromMe(m)
                : row.getAlignment() == Pos.CENTER_RIGHT || row.getAlignment() == Pos.BOTTOM_RIGHT || row.getAlignment() == Pos.TOP_RIGHT;

        // Підпис альбому — перший непорожній (зазвичай у першого повідомлення)
        String caption = items.stream().filter(MediaContent::hasCaption).map(MediaContent::caption).findFirst().orElse(null);

        row.getProperties().put("album-orig", media);
        row.getProperties().put("album-bubble-style", bubble.getStyle());
        row.getProperties().put("album-bubble-classes", new ArrayList<>(bubble.getStyleClass()));

        Node grid = albumGrid(items);
        Node replacement;
        if (caption != null) {
            replacement = new VBox(6, grid, captionLabel(caption, mine, ALBUM_W));
            markCaptionBubble(bubble, mine);
        } else {
            replacement = grid;
            bubble.getStyleClass().removeAll(SENT, RECEIVED);
            bubble.setStyle("-fx-padding: 0; -fx-background-color: transparent;");
        }
        replacement.setId(MEDIA_ID);
        bubble.getChildren().set(bubble.getChildren().indexOf(media), replacement);
        row.getProperties().put("album-sig", signature);
        BubbleMeta.place(bubble, mine);
    }

    private static void setAlbumHidden(HBox row, boolean hidden) {
        if (hidden) restoreAlbumRow(row);
        if (hidden == Boolean.TRUE.equals(row.getProperties().get("album-hidden"))) return;
        row.getProperties().put("album-hidden", hidden);
        row.setVisible(!hidden);
        row.setManaged(!hidden);
    }

    /** Повернути рядку звичайний вигляд (якщо він був карткою альбому). */
    @SuppressWarnings("unchecked")
    private static void restoreAlbumRow(HBox row) {
        if (!row.getProperties().containsKey("album-sig")) return;
        Node orig = (Node) row.getProperties().remove("album-orig");
        Object style = row.getProperties().remove("album-bubble-style");
        Object classes = row.getProperties().remove("album-bubble-classes");
        row.getProperties().remove("album-sig");
        Node cur = row.lookup("#" + MEDIA_ID);
        if (orig == null || cur == null || !(cur.getParent() instanceof VBox bubble)) return;
        bubble.getChildren().set(bubble.getChildren().indexOf(cur), orig);
        if (style instanceof String st) bubble.setStyle(st);
        if (classes instanceof List<?> cl) bubble.getStyleClass().setAll((List<String>) cl);
        BubbleMeta.place(bubble, row.getAlignment() == Pos.CENTER_RIGHT);
    }

    /** Розкладка за рядками: 2→[2], 3→[1,2], 4→[2,2], 5→[2,3], 6→[3,3], 7→[2,2,3], 8→[2,3,3], 9→[3,3,3], 10→[2,2,3,3]. */
    static int[] albumRows(int n) {
        return switch (n) {
            case 1 -> new int[]{1};
            case 2 -> new int[]{2};
            case 3 -> new int[]{1, 2};
            case 4 -> new int[]{2, 2};
            case 5 -> new int[]{2, 3};
            case 6 -> new int[]{3, 3};
            case 7 -> new int[]{2, 2, 3};
            case 8 -> new int[]{2, 3, 3};
            case 9 -> new int[]{3, 3, 3};
            case 10 -> new int[]{2, 2, 3, 3};
            default -> {
                int rows = (n + 2) / 3;
                int[] r = new int[rows];
                Arrays.fill(r, 3);
                r[rows - 1] = n - 3 * (rows - 1);
                yield r;
            }
        };
    }

    /** Сітка альбому; клік по плитці відкриває саме її. */
    private Node albumGrid(List<MediaContent> items) {
        VBox grid = new VBox(ALBUM_GAP);
        int k = 0;
        for (int perRow : albumRows(items.size())) {
            double h = perRow == 1 ? 200 : perRow == 2 ? 150 : 100;
            double w = Math.floor((ALBUM_W - ALBUM_GAP * (perRow - 1)) / perRow);
            HBox line = new HBox(ALBUM_GAP);
            for (int j = 0; j < perRow && k < items.size(); j++, k++) line.getChildren().add(albumTile(items.get(k), w, h));
            grid.getChildren().add(line);
        }
        Rectangle clip = new Rectangle();
        clip.setArcWidth(18);
        clip.setArcHeight(18);
        clip.widthProperty().bind(grid.widthProperty());
        clip.heightProperty().bind(grid.heightProperty());
        grid.setClip(clip);
        grid.setMaxWidth(ALBUM_W);
        return grid;
    }

    /** Плитка альбому: картинка, обрізана по центру («cover»), для відео — кнопка «▶». */
    private Node albumTile(MediaContent mc, double w, double h) {
        StackPane tile = new StackPane();
        tile.setMinSize(w, h);
        tile.setPrefSize(w, h);
        tile.setMaxSize(w, h);
        tile.setStyle("-fx-background-color: rgba(128,128,128,0.18); -fx-cursor: hand;");

        if (MediaUrls.isLegacyCloudinary(mc.url())) {   // старий Cloudinary — одразу заглушка
            MediaPlaceholder.fill(tile, w, h, null);
            return tile;
        }
        String src = mc.video() ? MediaContent.videoThumbnail(mc.url()) : MediaSender.displayUrl(mc.url());
        Image preview = mc.video() || src == null ? null : MediaSender.previewImage(src);
        Image img = preview != null ? preview : src != null ? new Image(src, true) : null;
        ImageView iv = new ImageView(img);
        iv.setFitWidth(w);
        iv.setFitHeight(h);
        iv.setPreserveRatio(false);
        java.util.function.Consumer<Image> cover = ready -> {
            if (!mc.video()) MediaRestore.forget(mc.url());
            double scale = Math.max(w / ready.getWidth(), h / ready.getHeight());
            double vw = w / scale, vh = h / scale;
            iv.setViewport(new Rectangle2D((ready.getWidth() - vw) / 2, (ready.getHeight() - vh) / 2, vw, vh));
        };
        Runnable[] retry = new Runnable[1];
        // Фото не завантажилось — повернення з архіву; обкладинки відео просто немає — плитка з «▶»
        Runnable failed = mc.video() ? null : () -> mediaFailed(mc.url(), tile, null, retry[0], w, h, false);
        retry[0] = () -> {
            Image again = new Image(src, true);
            iv.setImage(again);
            MediaLoad.whenReady(again, cover, failed);
        };
        if (img != null) MediaLoad.whenReady(img, cover, failed);
        tile.getChildren().add(iv);

        if (mc.video()) {
            tile.getChildren().add(playBadge(36, 1.0));
            tile.setOnMouseClicked(e -> { if (e.getClickCount() == 1) host.openVideo(mc.url(), img, tile); });
        } else {
            tile.setOnMouseClicked(e -> {
                Image shown = iv.getImage();
                if (e.getClickCount() == 1 && shown != null && !shown.isError()) host.openImage(preview != null ? new Image(src) : shown, iv);
            });
        }
        return tile;
    }

    // ═══════════════════════════ дрібниці ═══════════════════════════

    private static String accentHex() {
        String a = ThemeManager.getInstance().getCurrentAccent();
        return a != null ? a : ThemeManager.DEFAULT_ACCENT;
    }

    private static String tr(String key, String fallback) {
        return I18n.tr(key, fallback);
    }
}
