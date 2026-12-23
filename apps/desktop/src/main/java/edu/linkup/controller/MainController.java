package edu.linkup.controller;

import edu.linkup.model.ChatHead;
import edu.linkup.model.Message;
import edu.linkup.model.User;
import edu.linkup.utils.*;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.css.PseudoClass;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.media.Media;
import javafx.scene.media.MediaPlayer;
import javafx.scene.media.MediaView;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Text;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.util.Duration;

import java.io.*;
import java.net.URL;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.prefs.Preferences;

import static java.awt.SystemColor.text;
import javafx.geometry.Point2D;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;

public class MainController implements Initializable {

    // фхмл
    // леяут
    @FXML private StackPane rootStack;
    @FXML private HBox mainContent;
    @FXML private StackPane contentArea;

    /** Затемнення фону під панелями й вікнами (замість ColorAdjust на всьому контенті). */
    private edu.linkup.utils.DimLayer dimLayer;

    private edu.linkup.utils.DimLayer dimLayer() {
        if (dimLayer == null) {
            dimLayer = new edu.linkup.utils.DimLayer(mainContent);
            // одразу над контентом: під панелями налаштувань/новин/профілю та модальними вікнами
            int idx = rootStack.getChildren().indexOf(contentArea);
            rootStack.getChildren().add(idx >= 0 ? idx + 1 : rootStack.getChildren().size(), dimLayer);
        }
        return dimLayer;
    }
    @FXML private Pane bgImage;
    @FXML private HBox customTitleBar;
    @FXML private SVGPath iconMaximize;

    // сайдбар
    @FXML private Squircle myAvatar;
    @FXML private HBox meCard;
    @FXML private Squircle meAvatarRing;
    @FXML private Label myTagLabel;
    @FXML private Label searchKbdHint;
    @FXML private Button searchClearBtn;
    @FXML private HBox meBar;
    @FXML private StackPane createBtnWrap;
    @FXML private StackPane searchCancelWrap;
    @FXML private Button searchCancelBtn;
    @FXML private Label usernameLabel;
    @FXML private VBox chatListContainer;
    @FXML private TextField searchField;
    @FXML private Label lblMyStatus;
    @FXML private Button btnNewChannel;

    // чат
    @FXML private VBox chatContainer;
    @FXML private Label chatHeaderName;
    @FXML private Label chatHeaderStatus;
    @FXML private Squircle chatHeaderAvatar;
    @FXML private VBox messagesContainer;
    @FXML private ScrollPane messagesScroll;
    @FXML private Pane themeOverlay;
    @FXML private HBox chatHeaderPanel;
    @FXML private HBox chatHeaderInfoIsland;
    @FXML private VBox chatSearchIslandContainer;
    @FXML private HBox chatSearchIsland;
    @FXML private Button chatSearchButton;
    @FXML private TextField chatSearchField;
    @FXML private Label chatSearchErrorLabel;
    @FXML private HBox chatOptionsIsland;
    @FXML private HBox chatCallIsland;
    @FXML private Button btnVoiceCall, btnVideoCall;
    @FXML private Button btnChatOptions;
    @FXML private HBox chatHeaderBase;
    @FXML private SVGPath chatSearchIconSvg;
    @FXML private VBox chatHeaderLabelsBox;
    @FXML private StackPane middleDynamicZone;

    // ведення повід
    @FXML private VBox chatInputPanel;
    @FXML private edu.linkup.controller.chat.ChatInput inputField;
    @FXML private javafx.scene.control.Button attachBtn;
    @FXML private ScrollPane stickerScroll;

    // холдери та інші
    @FXML private VBox placeholderContainer;
    @FXML private SVGPath placeholderIcon;
    @FXML private Label typingLabel;
    @FXML private Circle placeholderGlow;
    @FXML private HBox typingIndicatorContainer;

    // налаштування
    @FXML private VBox settingsMenuBox;
    @FXML private Label settingsLabelText;
    @FXML private javafx.scene.control.Button btnEditProfile;
    @FXML private javafx.scene.control.Button btnAppearance;
    @FXML private javafx.scene.control.Button logoutButton;
    @FXML private Label lblSettingsAccount;
    @FXML private Label lblSettingsApp;
    @FXML private Button btnNotifications;
    @FXML private Button btnLanguage;
    @FXML private javafx.scene.control.Button btnSecurity;
    @FXML private Button btnUpdates;
    @FXML private Button btnBots;
    private Circle updatesDot;

    // плеєр
    @FXML private HBox globalPlayerPanel;
    @FXML private Label globalTrackName;
    @FXML private javafx.scene.control.Button globalPlayBtn;
    @FXML private SVGPath globalPlayIcon;
    @FXML private Slider globalVolumeSlider;
    @FXML private Label lblNowPlaying;
    @FXML private Circle notificationBadge;

    @FXML private StackPane animatedLogoContainer;
    @FXML private ChatIdleAnimation chatIdleAnimation;

    // новини (дзвіночок)
    @FXML private Button btnSysNotifications;
    @FXML private SVGPath bellIcon;
    @FXML private StackPane newsOverlay;
    @FXML private AnchorPane newsPane;
    @FXML private GlassPane newsGlass;
    @FXML private VBox newsBox;
    @FXML private Label lblNewsTitle;
    @FXML private Label lblNewsSubtitle;
    @FXML private ScrollPane newsScroll;
    @FXML private VBox newsList;

    // картка співрозмовника (клік по шапці чату)
    @FXML private StackPane profilePeekOverlay;
    @FXML private AnchorPane profilePeekPane;
    @FXML private VBox profilePeekBox;

    @FXML private VBox railTabs, chatListPage;
    @FXML private StackPane storiesSlot, bannerSlot;
    @FXML private Button btnReportApp;
    private edu.linkup.controller.chat.StoriesRow storiesRow;
    @FXML private HBox filterChips, settingsMeCard;
    @FXML private Label lblSideTitle;
    @FXML private Region sidebarColumn;
    @FXML private ScrollPane settingsPage;
    @FXML private Squircle settingsAvatar;
    @FXML private Button btnChatBack;
    private edu.linkup.controller.chat.SideRail rail;


    @FXML
    private StackPane rightPaneArea;

    // для анімки і тд
    private static final int BANDS = 20;
    private static final Color COLOR_READ = Color.valueOf("#74b9ff");
    private StackPane attachmentPreviewPane;

    private static final double STATUS_ICON_SCALE = edu.linkup.controller.chat.MessageRenderer.STATUS_ICON_SCALE;
    private static final Color TICK_SENT = edu.linkup.controller.chat.MessageRenderer.TICK_SENT;
    private static final Color TICK_READ = edu.linkup.controller.chat.MessageRenderer.TICK_READ;
    private static final Color TICK_FAILED  = Color.web("#FF453A");

    private static final Interpolator BACK_OUT = edu.linkup.utils.Motion.SPRING;


    private static final String ICON_SINGLE_TICK = edu.linkup.controller.chat.MessageRenderer.ICON_SINGLE_TICK;
    private static final String ICON_DOUBLE_TICK = edu.linkup.controller.chat.MessageRenderer.ICON_DOUBLE_TICK;

    private static final Interpolator SMOOTH_CURVE = edu.linkup.utils.Motion.EASE_OUT;
    private static final Interpolator ELASTIC_SPRING = edu.linkup.utils.Motion.SPRING;
    private static final Interpolator ELASTIC_POP = edu.linkup.utils.Motion.SPRING;
    private boolean isAppStarting = true;
    private String currentReplyQuote = null;

    private static final long POSITION_TIME_LIMIT_MS = 4 * 60 * 60 * 1000; // ⏱️ 4 години (після цього скролимо строго вниз)
    private static final String CRYPTO_KEY = "L1nkUpCh4tSecr3t"; // 🔑 16-байтний ключ для AES
    private final java.util.prefs.Preferences localPrefs = java.util.prefs.Preferences.userNodeForPackage(MainController.class);
    private boolean isHeaderSearchOpen = false;
    private Timeline searchErrorTimeline = null;

    private String[] QUOTES = loadQuotes();

    private String[] loadQuotes() {
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
        return new String[]{
                lang.getString("quote.0"),
                lang.getString("quote.1"),
                lang.getString("quote.2"),
                lang.getString("quote.3"),
                lang.getString("quote.4"),
                lang.getString("quote.5"),
                lang.getString("quote.6"),
                lang.getString("quote.7")
        };
    }

    // сервіси і тд

    private final SupabaseService supabaseService = new SupabaseService();
    private final edu.linkup.utils.EmailService emailService = edu.linkup.utils.EmailService.getInstance();

    private User currentUser;
    private User currentChatPartner;
    private edu.linkup.model.ChatHead currentChatHead;

    private volatile boolean isRunning = true;
    private volatile boolean keepPolling = false;
    private int pollingDelay = 1500;

    private boolean isMaximized = false;
    /** Вікно — звичайне вікно Windows (NativeWindow): розгортання, згортання й тінь робить сама ОС. */
    private boolean nativeMode = false;
    private double dragPressX, dragPressY;
    private double savedX, savedY, savedWidth, savedHeight;
    private double xOffset = 0, yOffset = 0;

    private long lastTypingTime = 0;
    private boolean isRemovingTyping = false;
    private HBox typingBubbleNode = null;

    private StackPane inheritedLoader;
    private Parent cachedAppearanceView;
    private PauseTransition searchDebounceTimer;
    private Timeline typingTimeline;

    private MediaPlayer currentActivePlayer;
    private Rectangle[] spectrumBars;

    private final List<MediaPlayer> activePlayers = new ArrayList<>();
    private final List<Animation> activeAnimations = new ArrayList<>();

    private final java.util.Map<String, Long> lastNotificationTime = new java.util.HashMap<>();
    /** LRU-кеш аватарів: найдавніше використані витісняються, а не очищається все одразу. */
    private final java.util.Map<String, Image> avatarCache = new java.util.LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, Image> e) { return size() > 300; }
    };
    /** Аватари, що зараз вантажаться: друге коло з тим самим url чекає той самий Image, а не качає вдруге. */
    private final java.util.Map<String, Image> avatarLoading = new java.util.HashMap<>();
    private static final double AVATAR_DECODE = 144;   // px: досить для кола r=48 на HiDPI, у рази менше пам'яті
    private final java.util.Map<MediaPlayer, String> trackNamesMap = new java.util.HashMap<>();
    private volatile int displayedMessageCount = 0;
    /** Тексти, які ми щойно відправили і ще чекаємо id від сервера (щоб опитування не задублювало їх). */
    private final List<String> pendingOutgoing = java.util.Collections.synchronizedList(new ArrayList<>());
    /** Нещодавно видалені локально — опитування не повинне «воскрешати» їх, поки сервер не підтвердив. */
    private final java.util.Set<String> recentlyDeletedIds = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private volatile long currentPollingSession = 0;

    private final java.util.Set<String> notifiedMessageIds = new java.util.HashSet<>();
    private boolean keepGlobalPolling = true;
    private Thread globalPollerThread;

    private static final String SVG_COPY = "M20.25 3L8.25 3A0.75 0.75 0 0 0 7.5 3.75L7.5 7.5L3.75 7.5A0.75 0.75 0 0 0 3 8.25L3 20.25A0.75 0.75 0 0 0 3.75 21L15.75 21A0.75 0.75 0 0 0 16.5 20.25L16.5 16.5L20.25 16.5A0.75 0.75 0 0 0 21 15.75L21 3.75A0.75 0.75 0 0 0 20.25 3ZM15 19.5L4.5 19.5L4.5 9L15 9ZM19.5 15L16.5 15L16.5 8.25A0.75 0.75 0 0 0 15.75 7.5L9 7.5L9 4.5L19.5 4.5Z";
    private static final String SVG_REPLY = "M21.75 18.75A0.75 0.75 0 0 1 20.25 18.75A8.26 8.26 0 0 0 12 10.5L4.81 10.5L8.03 13.72A0.75 0.75 0 0 1 6.97 14.78L2.47 10.28A0.75 0.75 0 0 1 2.47 9.22L6.97 4.72A0.75 0.75 0 0 1 8.03 5.78L4.81 9L12 9A9.76 9.76 0 0 1 21.75 18.75Z";
    private static final String SVG_EDIT = edu.linkup.controller.chat.MessageRenderer.ICON_EDIT;
    private static final String SVG_DELETE = "M20.25 4.5L16.5 4.5L16.5 3.75A2.25 2.25 0 0 0 14.25 1.5L9.75 1.5A2.25 2.25 0 0 0 7.5 3.75L7.5 4.5L3.75 4.5A0.75 0.75 0 0 0 3.75 6L4.5 6L4.5 19.5A1.5 1.5 0 0 0 6 21L18 21A1.5 1.5 0 0 0 19.5 19.5L19.5 6L20.25 6A0.75 0.75 0 0 0 20.25 4.5ZM9 3.75A0.75 0.75 0 0 1 9.75 3L14.25 3A0.75 0.75 0 0 1 15 3.75L15 4.5L9 4.5ZM18 19.5L6 19.5L6 6L18 6ZM10.5 9.75L10.5 15.75A0.75 0.75 0 0 1 9 15.75L9 9.75A0.75 0.75 0 0 1 10.5 9.75ZM15 9.75L15 15.75A0.75 0.75 0 0 1 13.5 15.75L13.5 9.75A0.75 0.75 0 0 1 15 9.75Z";
    private Message editingMessage = null;
    private Message replyingToMessage = null;
    private final java.util.Map<String, Message> loadedMessagesMap = new java.util.HashMap<>();
    private HBox replyPreviewPane;
    private HBox editPreviewPane;
    private TranslateTransition placeholderFloatAnim;
    private ScaleTransition placeholderPulseAnim;
    private FadeTransition placeholderFadeAnim;
    private int currentHistoryOffset = 30;
    private boolean isLoadingMoreHistory = false;
    private List<User> currentChatParticipants = new ArrayList<>();
    private edu.linkup.utils.Mentions.Autocomplete mentionAc;
    // Згадки мене в поточному чаті, які ще не переглянуто (кнопка «~» над полем вводу)
    private final java.util.Deque<String> pendingMentionIds = new java.util.ArrayDeque<>();
    private StackPane mentionJumpBtn;
    private Label mentionJumpCount;
    private final Map<String, String> existingPrivateChats = new java.util.concurrent.ConcurrentHashMap<>();


    // стан панелі новин і дзвіночка
    private boolean isNewsOpen = false;
    private Animation newsAnim;
    private javafx.scene.transform.Scale newsScale;
    private javafx.scene.transform.Rotate bellRotate;
    private Animation bellSwing;
    private Animation badgePulse;
    private static final double NEWS_MAX_VIEWPORT = 380;

    private volatile String lastGroupReadMessageId;

    // ── Код-пароль: екран блокування ──
    /** App ставить true, коли сесію відновлено з диска (запуск застосунку) — тоді просимо PIN. */
    public static volatile boolean lockOnStart = false;
    private edu.linkup.utils.AppLockOverlay lockOverlay;
    private volatile long lastActivityAt = System.currentTimeMillis();
    private Timeline idleLockTimer;
    private boolean idleFilterInstalled = false;
    private boolean isPeekOpen = false;
    private Animation peekAnim;
    private long peekSession = 0;
    private StackPane peekHeroAvatar;     // велике коло аватара на картці (ціль для "привида")

    // Анімація для скелетного завантаження
    private javafx.animation.Timeline skeletonTimeline;



    private static final Interpolator SETTINGS_SPRING = edu.linkup.utils.Motion.SPRING;

    

    /**
     * Іконки пунктів меню різної ширини зсували підписи (як у списку налаштувань iOS, текст має
     * починатися з однієї лінії). Кладемо кожну іконку в комірку фіксованої ширини.
     */
    private static void alignMenuIcons(Parent box) {
        if (box == null) return;
        for (Node n : box.lookupAll(".settings-menu-item")) {
            if (n instanceof Button b && b.getGraphic() != null && !(b.getGraphic() instanceof StackPane)) {
                StackPane cell = new StackPane(b.getGraphic());
                cell.setMinWidth(24);
                cell.setPrefWidth(24);
                cell.setMaxWidth(24);
                b.setGraphic(cell);
            }
        }
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        edu.linkup.utils.Motion.detect();
        edu.linkup.utils.UpdateManager.checkForUpdates(supabaseService);
        Platform.runLater(this::setupUpdatesUi);
        // спочатку візуалка!!
        edu.linkup.utils.LanguageManager.getInstance().addLanguageChangeListener(langListener);
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
        applyTranslations();
        prepareEntryAnimation();
        setupOverlayFix();

        // бг
        if (bgImage != null && rootStack != null) {
            bgImage.prefWidthProperty().bind(rootStack.widthProperty());
            bgImage.prefHeightProperty().bind(rootStack.heightProperty());
            applyWallpaper();
            // розмиття залежить від розміру (щоб краї не просвічували) — перераховуємо при зміні вікна
            javafx.beans.value.ChangeListener<Number> blurFit = (o, a, b) -> {
                if (wallpaperImage != null) applyWallpaperBlur(edu.linkup.utils.ThemeManager.getInstance().wall().blur());
            };
            bgImage.widthProperty().addListener(blurFit);
            bgImage.heightProperty().addListener(blurFit);
        }

        alignMenuIcons(settingsMenuBox);
        if (settingsAvatar != null) settingsAvatar.fillProperty().bind(myAvatar.fillProperty());

        // перетягування вікна
        makeStageDraggable();
        Platform.runLater(this::setupRoundedCorners);

        pinTitleBar();

        setupPlaceholderAnimations();

        // ініціілювання бг та інші
        chatListContainer.getChildren().clear();
        loadStickerPicker();
        Platform.runLater(this::applyWallpaper);

        // тема
        if (rootStack.getScene() != null) {
            edu.linkup.utils.ThemeManager.getInstance().setScene(rootStack.getScene());
        }
        rootStack.sceneProperty().addListener((obs, oldScene, newScene) -> {
            if (newScene != null) Platform.runLater(() -> edu.linkup.utils.ThemeManager.getInstance().setScene(newScene));
        });

        if (rootStack != null) {
            PauseTransition resizeDebounce = new PauseTransition(Duration.millis(150));
            resizeDebounce.setOnFinished(e -> {
                applyWallpaper();
                setupRoundedCorners();
            });

            javafx.beans.value.ChangeListener<Number> resizeListener = (obs, oldVal, newVal) -> {
                if (Math.abs(newVal.doubleValue() - oldVal.doubleValue()) > 80) {
                    resizeDebounce.playFromStart();
                }
            };

            rootStack.widthProperty().addListener(resizeListener);
            rootStack.heightProperty().addListener(resizeListener);
            rootStack.widthProperty().addListener((o, a, b) -> applyColumns());
        }
        setupAdaptiveChat();
        setupChatOptionsButton();
        setupRail();
        setupSidebarHeader();
        setupCalls();
        setupPlanner();
        setupFocus();
        setupVoice();
        setupAccessibleLabels();
        Platform.runLater(this::setupSidebarCulling);
        edu.linkup.utils.LuIcons.decorate(chatHeaderStatus);

        // превью файлів
        attachmentPreviewPane = new StackPane();
        attachmentPreviewPane.setManaged(false);
        attachmentPreviewPane.setVisible(false);
        attachmentPreviewPane.setStyle("-fx-border-color: rgba(255, 255, 255, 0.1); -fx-border-width: 1 0 0 0; -fx-padding: 10; -fx-background-color: transparent;");

        if (chatContainer != null && chatInputPanel != null) {
            int inputIndex = chatContainer.getChildren().indexOf(chatInputPanel);
            if (inputIndex != -1) {
                chatContainer.getChildren().add(inputIndex, attachmentPreviewPane);
            } else {
                chatContainer.getChildren().add(attachmentPreviewPane);
            }
        }

        // Дозволяємо контейнеру повідомлень розтягуватись на весь вільний простір
        messagesScroll.setFitToHeight(true);
        messagesScroll.setFitToWidth(true);

        // Дозволяємо контейнеру розтягуватись на всю висоту екрана
        if (messagesScroll != null) {
            messagesScroll.setFitToHeight(true);
            messagesScroll.setFitToWidth(true);
        }

        // інші юай компоненти
        if (messagesScroll != null) messagesScroll.setVisible(false);
        if (inputField != null) inputField.setDisable(true);

        makeNodeAlive(attachBtn, 1.2);

        if (globalPlayBtn != null) {
            makeNodeAlive(globalPlayBtn, 1.1);
        }

        if (customTitleBar != null) {
            customTitleBar.getChildren().stream()
                    .filter(n -> n instanceof javafx.scene.control.Button)
                    .forEach(n -> makeNodeAlive(n, 1.1));
        }

        if (chatInputPanel != null) {
            Node sendBtn = chatInputPanel.lookup(".send-button");
            if (sendBtn != null) makeNodeAlive(sendBtn, 1.15);
        }

        setupInputHandlers();
        setupStableDodgeAnimation();
        setupBottomButtonAnimations();
        setupSearchLogic();
        Platform.runLater(this::setupPlayerUI);
        setupMentions();
        refreshBackground();
        edu.linkup.utils.ThemeManager.getInstance().setOnThemeChanged(this::onThemeChangedRefresh);
        edu.linkup.utils.ThemeManager.getInstance().setOnBackgroundChanged(this::refreshWallpaper);

        // ініціалізація панелі прев'ю відповіді
        replyPreviewPane = new HBox(10);
        replyPreviewPane.setManaged(false);
        replyPreviewPane.setVisible(false);
        replyPreviewPane.setPadding(new Insets(6, 12, 6, 12));
        replyPreviewPane.getStyleClass().add("reply-edit-pane"); // Підключаємо CSS

        if (chatInputPanel != null) {
            chatInputPanel.getChildren().add(0, replyPreviewPane);
            VBox.setMargin(replyPreviewPane, new Insets(0, 0, 8, 0)); // Відступ від капсули
        }

        // ініціалізація панелі прев'ю редагування
        editPreviewPane = new HBox(10);
        editPreviewPane.setManaged(false);
        editPreviewPane.setVisible(false);
        editPreviewPane.setPadding(new Insets(6, 12, 6, 12));
        editPreviewPane.getStyleClass().add("reply-edit-pane"); // Підключаємо CSS

        if (chatInputPanel != null) {
            chatInputPanel.getChildren().add(0, editPreviewPane);
            VBox.setMargin(editPreviewPane, new Insets(0, 0, 8, 0)); // Відступ від капсули
        }

        if (messagesScroll != null && messagesContainer != null) {
            messagesScroll.setPannable(true);

            PauseTransition scrollTouchDelay = new PauseTransition(Duration.millis(150));
            scrollTouchDelay.setOnFinished(e -> {
                messagesContainer.setCache(false);
                messagesContainer.getChildren().forEach(node -> node.setCache(false));
            });

            messagesScroll.vvalueProperty().addListener((obs, oldVal, newVal) -> {
                // Кеш-растр рядків — лише коли гортає сам користувач (колесо/перетягування).
                // Для програмної прокрутки він давав «смикання»: рядки на мить ставали картинкою і назад.
                if (userScrolling && Math.abs(newVal.doubleValue() - oldVal.doubleValue()) > 0.0001) {
                    messagesContainer.setCache(true);
                    messagesContainer.setCacheHint(CacheHint.SPEED);
                    scrollTouchDelay.playFromStart();
                }
                if (!adjustingScroll) followBottom = isScrollAtBottom();

                // Старіші повідомлення — лише коли вгору гортає сам користувач
                // (програмна прокрутка при відкритті чату не повинна їх підвантажувати)
                if (userScrolling && newVal.doubleValue() <= 0.005 && oldVal.doubleValue() > 0.005) {
                    loadMoreHistory();
                }
            });

            PauseTransition userScrollEnd = new PauseTransition(Duration.millis(200));
            userScrollEnd.setOnFinished(e -> userScrolling = false);
            messagesScroll.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, scrollEvent -> {
                userScrolling = true;
                userScrollEnd.playFromStart();
                if (scrollEvent.getDeltaY() > 0) { stickToBottomUntil = 0; followBottom = false; }   // гортає вгору — не заважаємо
            });
            messagesScroll.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, e -> { stickToBottomUntil = 0; userScrolling = true; });
            messagesScroll.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_RELEASED, e -> userScrollEnd.playFromStart());
            // Єдине правило: якщо чат був унизу — він лишається внизу, хоч би що змінило висоту
            // (нове повідомлення, кнопки бота, картинка, панель емодзі, відкриття чату)
            messagesContainer.heightProperty().addListener((o, a, b) -> keepBottomIfFollowing());
            // Альбоми (кілька фото/відео підряд з однаковим album) — перегруповуємо після будь-якої зміни рядків
            PauseTransition albumRegroup = new PauseTransition(Duration.millis(30));
            albumRegroup.setOnFinished(e -> groupAlbums());
            messagesContainer.getChildren().addListener((javafx.collections.ListChangeListener<Node>) c -> albumRegroup.playFromStart());
            messagesScroll.viewportBoundsProperty().addListener((o, a, b) -> {
                if (a != null && Math.abs(a.getHeight() - b.getHeight()) > 0.5) keepBottomIfFollowing();
            });
        }

        if (chatSearchField != null) {
            // ↑/↓ — по результатах, Enter — перейти, Esc — закрити. Фільтр, бо TextField сам ковтає стрілки.
            chatSearchField.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, event -> {
                switch (event.getCode()) {
                    case ENTER -> { executeHeaderSearch(); event.consume(); }
                    case DOWN, UP -> {
                        if (chatSearchResults != null && chatSearchResults.isShowing()) {
                            chatSearchResults.move(event.getCode() == javafx.scene.input.KeyCode.DOWN ? 1 : -1);
                            event.consume();
                        }
                    }
                    case ESCAPE -> { closeHeaderSearch(); event.consume(); }
                    default -> { }
                }
            });
            // Результати з'являються під час набору (із затримкою), не лише по Enter
            chatSearchField.textProperty().addListener((obs, oldVal, text) -> {
                if (isHeaderSearchOpen) chatSearchResults().query(text);
            });

            // 🌟 Якщо користувач клікає кудись і поле втрачає фокус — згортаємо пошук!
            // Виняток — клік по самому списку результатів: він сам закриє пошук після переходу.
            chatSearchField.focusedProperty().addListener((obs, oldVal, isFocused) -> {
                if (!isFocused && isHeaderSearchOpen && !(chatSearchResults != null && chatSearchResults.isPointerInside())) {
                    closeHeaderSearch();
                }
            });
        }

        setupIdleAnimation();
        setupBellButton();

    }

    private void loadMoreHistory() {
        if (currentChatHead == null || isLoadingMoreHistory) return;

        isLoadingMoreHistory = true; // режим захисту від авто-скролу вниз
        String chatId = currentChatHead.getChatId();

        new Thread(() -> {
            List<edu.linkup.model.Message> allMessages = supabaseService.getMessagesByChatId(chatId);

            if (allMessages == null || allMessages.isEmpty() || currentHistoryOffset >= allMessages.size()) {
                isLoadingMoreHistory = false;
                return;
            }

            int endIdx = allMessages.size() - currentHistoryOffset;
            int startIdx = Math.max(0, endIdx - 30);
            List<edu.linkup.model.Message> olderBatch = allMessages.subList(startIdx, endIdx);

            Platform.runLater(() -> {
                if (currentChatHead == null || !currentChatHead.getChatId().equals(chatId)) {
                    isLoadingMoreHistory = false;
                    return;
                }

                Node anchorNode = messagesContainer.getChildren().stream()
                        .filter(n -> n.getStyleClass().contains("msg-row"))
                        .findFirst().orElse(null);

                double oldLayoutY = (anchorNode != null) ? anchorNode.getLayoutY() : 0;

                List<HBox> olderRows = new ArrayList<>();
                for (edu.linkup.model.Message msg : olderBatch) {
                    loadedMessagesMap.put(msg.getId(), msg);
                    olderRows.add(buildMessageRow(msg, isMessageFromMe(msg)));
                }

                int insertPosition = 0;
                for (int i = 0; i < messagesContainer.getChildren().size(); i++) {
                    if (messagesContainer.getChildren().get(i).getStyleClass().contains("msg-row")) {
                        insertPosition = i;
                        break;
                    }
                }

                messagesContainer.getChildren().addAll(insertPosition, olderRows);

                messagesContainer.applyCss();
                messagesContainer.layout();
                messagesScroll.layout();

                if (anchorNode != null) {
                    double newLayoutY = anchorNode.getLayoutY();
                    double pixelShift = newLayoutY - oldLayoutY;

                    double contentHeight = messagesContainer.getHeight();
                    double viewportHeight = messagesScroll.getViewportBounds().getHeight();
                    double scrollableHeight = contentHeight - viewportHeight;

                    if (scrollableHeight > 0) {
                        double currentVvalue = messagesScroll.getVvalue();
                        double deltaV = pixelShift / scrollableHeight;

                        messagesScroll.setVvalue(currentVvalue + deltaV);
                    }
                }

                currentHistoryOffset += olderBatch.size();

                Platform.runLater(() -> isLoadingMoreHistory = false);
            });
        }).start();
    }

    /** Онлайн співрозмовників (userId → онлайн) з останньої синхронізації. */
    private final java.util.Map<String, Boolean> presenceById = new java.util.concurrent.ConcurrentHashMap<>();
    /** Зліпок списку чатів із сервера — коли змінюється, список перезавантажується. */
    private volatile String lastSyncSig;

    /** Показати/сховати зелені точки онлайн у списку чатів (з легкою анімацією). */
    private void applyPresence(java.util.Map<String, Boolean> presence) {
        if (chatListContainer == null || presence == null || presence.isEmpty()) return;
        for (Node n : chatListContainer.getChildren()) {
            Node dotNode = n.lookup("#presence-dot");
            if (!(dotNode instanceof Circle dot) || !(dot.getUserData() instanceof String uid)) continue;
            Boolean on = presence.get(uid);
            if (on == null || on == dot.isVisible()) continue;
            Object prev = dot.getProperties().get("presenceAnim");
            if (prev instanceof Animation a) a.stop();
            ScaleTransition st = new ScaleTransition(Duration.millis(on ? 320 : 200), dot);
            if (on) {
                dot.setVisible(true);
                st.setToX(1);
                st.setToY(1);
                st.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);
            } else {
                st.setToX(0);
                st.setToY(0);
                st.setOnFinished(e -> dot.setVisible(false));
            }
            dot.getProperties().put("presenceAnim", st);
            st.play();
        }
    }

    private void startGlobalNotificationPoller() {
        // захист від подвійного запуску потоку
        if (globalPollerThread != null && globalPollerThread.isAlive()) {
            return;
        }

        keepGlobalPolling = true;

        globalPollerThread = new Thread(() -> {
            boolean isFirstCheck = true;

            while (keepGlobalPolling && currentUser != null) {
                try {
                    // Одна синхронізація: нові повідомлення, вхідний дзвінок, зліпок списку чатів, онлайн
                    edu.linkup.utils.SupabaseService.SyncState sync = supabaseService.sync();
                    java.util.List<edu.linkup.model.Message> unreadMsgs = sync != null ? sync.messages() : null;
                    edu.linkup.call.CallManager.get().onIncomingPolled(sync != null ? supabaseService.getIncomingCall() : null);
                    boolean listChanged = false;
                    if (sync != null) {
                        if (sync.sig() != null && !sync.sig().equals(lastSyncSig)) {
                            listChanged = lastSyncSig != null;
                            lastSyncSig = sync.sig();
                        }
                        if (sync.reminders() != null && !sync.reminders().isEmpty()) {
                            final java.util.List<edu.linkup.utils.PlannerService.Reminder> due = sync.reminders();
                            javafx.application.Platform.runLater(() -> showDueReminders(due));
                        }
                        final boolean refreshPlanned = (listChanged && !currentScheduled.isEmpty()) || scheduledDue();
                        if (refreshPlanned) javafx.application.Platform.runLater(this::refreshScheduled);
                        final java.util.Map<String, Boolean> presence = sync.presence();
                        presenceById.putAll(presence);
                        javafx.application.Platform.runLater(() -> applyPresence(presence));
                    }

                    refreshExtras();

                    boolean gotNew = false;
                    if (unreadMsgs != null) {
                        for (edu.linkup.model.Message msg : unreadMsgs) {
                            if (!notifiedMessageIds.contains(msg.getId())) {

                                notifiedMessageIds.add(msg.getId());

                                if (isFirstCheck) {
                                    continue;
                                }
                                gotNew = true;

                                javafx.application.Platform.runLater(() -> {
                                    boolean isCurrentlyInThisChat = currentChatHead != null && currentChatHead.getChatId().equals(msg.getChatId());

                                    boolean isAppFocused = false;
                                    if (contentArea != null && contentArea.getScene() != null && contentArea.getScene().getWindow() != null) {
                                        isAppFocused = contentArea.getScene().getWindow().isFocused();
                                    }

                                    if (!isCurrentlyInThisChat || !isAppFocused) {

                                        String rawEmail = msg.getSenderEmail();
                                        String displayName = tr("common.user", "Користувач");

                                        if (msg.getSenderName() != null && !msg.getSenderName().isBlank()) {
                                            displayName = msg.getSenderName();
                                        } else if (rawEmail != null && rawEmail.contains("@")) {
                                            displayName = rawEmail.split("@")[0];
                                            if (displayName.length() > 0) {
                                                displayName = displayName.substring(0, 1).toUpperCase() + displayName.substring(1);
                                            }
                                        }

                                        String notifyTitle = msg.isMentionsMe()
                                                ? "LinkUp | " + tr("mention.notify_title", "Вас згадали")
                                                : "LinkUp | " + tr("notify.new_message", "Нове повідомлення");
                                        String notifyBody = displayName + ": " + (edu.linkup.utils.SecretVault.isSecret(msg.getChatId())
                                                ? "🔒 " + tr("secret.notify", "Нове секретне повідомлення")
                                                : buildNotificationPreview(msg.getContent()));

                                        // Згадка ~тегом / відповідь мені — сповіщаємо навіть у вимкненому чаті (як у Telegram)
                                        if (!isChatMuted(msg.getChatId()) || msg.isMentionsMe()) edu.linkup.utils.NotificationManager.getInstance().showNotification(
                                                notifyTitle,
                                                notifyBody,
                                                msg.getChatId(),
                                                true,
                                                true
                                        );
                                    }
                                });
                            }
                        }
                    }

                    // Нові повідомлення або змінився список чатів (новий чат, моє повідомлення з іншого
                    // пристрою, видалення, прочитано деінде…) — оновлюємо список
                    if (gotNew || listChanged) {
                        javafx.application.Platform.runLater(() -> {
                            if (searchField == null || ((searchField.getText() == null || searchField.getText().isBlank()) && !searchField.isFocused())) loadSidebarContent();
                        });
                    }

                    // вимн режим тиші. наступні нові повідомлення вже будуть зі звуком.
                    isFirstCheck = false;

                    Thread.sleep(isAppWindowActive() ? 2500 : 6000);

                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    try { Thread.sleep(5000); } catch (InterruptedException ie) { break; }
                }
            }
        });

        globalPollerThread.setDaemon(true);
        globalPollerThread.start();
    }

    private final java.util.concurrent.atomic.AtomicBoolean extrasBusy = new java.util.concurrent.atomic.AtomicBoolean();

    /** Налаштування із сервера, папки й історії. Кожне саме знає, як часто питати; нові повідомлення на них не чекають. */
    private void refreshExtras() {
        String uid = currentUser != null ? currentUser.getId() : null;
        if (uid == null || !extrasBusy.compareAndSet(false, true)) return;
        Thread t = new Thread(() -> {
            try {
                edu.linkup.utils.RemoteConfig.refresh();
                if (edu.linkup.utils.RemoteConfig.on(edu.linkup.utils.RemoteConfig.FOLDERS))
                    edu.linkup.utils.ChatFolders.sync(uid, this::showFolders);
                Platform.runLater(() -> { if (storiesRow != null) storiesRow.refresh(false); });
            } finally {
                extrasBusy.set(false);
            }
        }, "extras");
        t.setDaemon(true);
        t.start();
    }

    private final Runnable langListener = this::applyTranslations;

    private void applyTranslations() {
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();

        // Сайдбар
        if (searchField != null)   searchField.setPromptText(lang.getString("main.search_prompt"));
        if (inputField != null)    inputField.setPromptText(lang.getString("main.input_prompt"));
        edu.linkup.utils.Tray.relabel();
        if (lblMyStatus != null)   lblMyStatus.setText(lang.getString("main.my_status"));

        // Меню створення

        // Плеєр
        if (lblNowPlaying != null) lblNowPlaying.setText(lang.getString("main.player_now_playing"));

        // Налаштування — заголовок і секції
        if (settingsLabelText != null)  settingsLabelText.setText(lang.getString("menu.settings"));
        if (lblSettingsAccount != null) lblSettingsAccount.setText(lang.getString("menu.account"));
        if (lblSettingsApp != null)     lblSettingsApp.setText(lang.getString("menu.app_settings"));

        // Кнопки налаштувань
        if (btnEditProfile != null)   btnEditProfile.setText(lang.getString("menu.edit_profile"));
        if (btnNotifications != null) btnNotifications.setText(lang.getString("menu.notifications"));
        if (btnAppearance != null)    btnAppearance.setText(lang.getString("menu.appearance"));
        if (btnLanguage != null)      btnLanguage.setText(lang.getString("menu.language"));
        if (logoutButton != null)     logoutButton.setText(lang.getString("menu.logout"));
        if (btnSecurity != null)      btnSecurity.setText(tr("menu.security", "Конфіденційність і безпека"));
        if (btnUpdates != null)       btnUpdates.setText(tr("menu.updates", "Оновлення"));
        if (btnBots != null)          btnBots.setText(tr("menu.bots", "Мої боти"));

        // Пошук у чаті, новини, меню «+»
        if (chatSearchField != null)      chatSearchField.setPromptText(tr("main.chat_search_prompt", "Пошук повідомлень у чаті…"));
        if (chatSearchErrorLabel != null) chatSearchErrorLabel.setText(tr("search.no_results", "Нічого не знайдено"));
        if (lblNewsTitle != null)         lblNewsTitle.setText(tr("broadcasts.title", "Новини LinkUp"));
        if (lblCreateTitle != null)       lblCreateTitle.setText(tr("main.menu_create", "Створити"));
        if (lblMenuGroupTitle != null)    lblMenuGroupTitle.setText(tr("main.menu_new_group", "Нова група"));
        if (lblMenuGroupDesc != null)     lblMenuGroupDesc.setText(tr("main.menu_new_group_desc", "Чат для кількох людей"));
        if (lblMenuChannelTitle != null)  lblMenuChannelTitle.setText(tr("main.menu_new_channel", "Новий канал"));
        if (lblMenuChannelDesc != null)   lblMenuChannelDesc.setText(tr("main.menu_new_channel_desc", "Публікації для підписників"));
        if (lblMenuFindTitle != null)     lblMenuFindTitle.setText(tr("main.menu_find_channel", "Знайти канал"));
        if (lblMenuFindDesc != null)      lblMenuFindDesc.setText(tr("main.menu_find_channel_desc", "Пошук за назвою чи @адресою"));
        if (lblMenuContactTitle != null)  lblMenuContactTitle.setText(tr("main.menu_add_contact", "Додати контакт"));
        if (lblMenuContactDesc != null)   lblMenuContactDesc.setText(tr("main.menu_add_contact_desc", "Почати особистий чат"));

        if (rail != null) rail.applyTexts();
        if (storiesRow != null) storiesRow.applyTexts();
        if (btnReportApp != null) btnReportApp.setText(tr("report.t_app", "Проблема із застосунком"));
        showBanner();
        // Динамічний вміст будувався старою мовою — перебудовуємо
        if (isPeekOpen) closeProfilePeek();
        if (isNewsOpen) toggleNewsPanel();
        if (currentUser != null && chatListContainer != null && (searchField == null || searchField.getText().isBlank())) loadSidebarContent();
        if (currentChatHead != null) {
            refreshChatHeaderStatus(currentChatHead);
            if (currentChatHead.isChannel() && !currentChatHead.canManage()) applyChannelInputMode(currentChatHead);
        }

        QUOTES = loadQuotes();
        if (typingTimeline != null) {
            typingTimeline.stop();
        }
        startTypewriterEffect();
    }

    // пошук

    private void setupSearchLogic() {
        if (searchField == null) return;

        Node searchContainer = searchField.getParent();

        searchField.focusedProperty().addListener((obs, oldVal, isFocused) -> {
            if (isFocused) expandSearch();
            else if (searchField.getText().trim().isEmpty()) collapseSearch();
            if (isFocused && searchField.getText().trim().isEmpty()) {
                showSearchingAnimation();
            } else if (!isFocused && searchField.getText().trim().isEmpty()) {
                // якщо користувач передумав шукати і клікнув десь в інше місце
                leaveSearchList();
            }
        });

        // введення тексту
        searchField.textProperty().addListener((obs, old, newVal) -> {
            if (searchContainer != null && newVal.length() > old.length()) {
                ScaleTransition bump = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, searchContainer);
                bump.setFromX(1.0); bump.setFromY(1.0);
                bump.setToX(1.01); bump.setToY(1.01);
                bump.setAutoReverse(true);
                bump.setCycleCount(2);
                bump.play();
            }

            if (searchDebounceTimer != null) searchDebounceTimer.stop();
            if (searchDebounceTimer == null) {
                searchDebounceTimer = new PauseTransition(Duration.millis(300));
            }
            // Одразу показуємо, що пошук працює: скелети або «приглушені» старі результати
            boolean prefixOnly = newVal != null && ("~".equals(newVal.trim()) || "@".equals(newVal.trim()));
            if (newVal != null && !newVal.trim().isEmpty() && !prefixOnly) {
                if (searchState == SearchState.RESULTS) {
                    for (Node n : chatListContainer.getChildren()) {
                        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
                        f.setToValue(0.45);
                        f.play();
                    }
                } else showSearchSkeleton();
            }

            searchDebounceTimer.setOnFinished(event -> {
                String text = searchField.getText().trim();
                if ("~".equals(text) || "@".equals(text)) { showSearchingAnimation(); return; }
                if (text.isEmpty()) {
                    if (searchField.isFocused()) {
                        showSearchingAnimation();
                    } else {
                        leaveSearchList();
                    }
                } else {
                    performSearch(text); // Виконуємо запит
                }
            });
            searchDebounceTimer.playFromStart();
        });
    }

    // ───────────────────────── стани пошуку ─────────────────────────

    private enum SearchState { NONE, IDLE, LOADING, RESULTS }
    private SearchState searchState = SearchState.NONE;
    private long searchSeq = 0;

    /** Плавна заміна вмісту списку чатів: старе тане, нове з'являється каскадом. */
    private void swapSidebarList(List<Node> fresh) {
        List<Node> old = new ArrayList<>(chatListContainer.getChildren());
        if (old.isEmpty()) { animateListEntrance(fresh); return; }
        ParallelTransition out = new ParallelTransition();
        int i = 0;
        for (Node n : old) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
            f.setToValue(0);
            if (i < 8) f.setDelay(Duration.millis(10 * i));
            i++;
            out.getChildren().add(f);
        }
        out.setOnFinished(e -> animateListEntrance(fresh));
        out.play();
    }

    /**
     * Порожній пошук у фокусі: над звичайним списком чатів плавно «розсувається» ряд недавніх.
     * Сам список не перебудовується — нічого не блимає і не вантажиться наново.
     */
    private void showSearchingAnimation() {
        if (searchState == SearchState.IDLE) return;
        SearchState was = searchState;
        searchState = SearchState.IDLE;
        searchSeq++;

        List<edu.linkup.model.ChatHead> chats = new ArrayList<>(lastSidebarChats);
        chats.sort((x, y) -> {
            java.time.LocalDateTime a1 = x.getLastMessageAt(), b1 = y.getLastMessageAt();
            if (a1 == null && b1 == null) return 0;
            if (a1 == null) return 1;
            if (b1 == null) return -1;
            return b1.compareTo(a1);
        });
        VBox head = buildIdleHead(chats);

        if (was == SearchState.NONE) {
            // Список чатів уже на екрані — лише вставляємо «шапку» з анімацією висоти
            chatListContainer.getChildren().removeIf(n -> "search-idle-head".equals(n.getId()));
            chatListContainer.getChildren().add(0, head);
            if (head.getChildren().isEmpty()) return;
            chatListContainer.applyCss();
            chatListContainer.layout();
            double w = chatListContainer.getWidth() - chatListContainer.getPadding().getLeft() - chatListContainer.getPadding().getRight();
            double h = head.prefHeight(w);
            Rectangle clip = new Rectangle(Math.max(w, 1), 0);
            head.setClip(clip);
            head.setMinHeight(0);
            head.setMaxHeight(0);
            head.setOpacity(0);
            Interpolator ease = edu.linkup.utils.Motion.EMPHASIZED;
            Timeline t = new Timeline(
                    new KeyFrame(edu.linkup.utils.Motion.ui(360),
                            new KeyValue(head.minHeightProperty(), h, ease),
                            new KeyValue(head.maxHeightProperty(), h, ease),
                            new KeyValue(clip.heightProperty(), h, ease)),
                    new KeyFrame(Duration.millis(120), new KeyValue(head.opacityProperty(), 0)),
                    new KeyFrame(edu.linkup.utils.Motion.ui(360), new KeyValue(head.opacityProperty(), 1, edu.linkup.utils.Motion.EASE_OUT)));
            t.setOnFinished(e -> {
                head.setClip(null);
                head.setMinHeight(Region.USE_COMPUTED_SIZE);
                head.setMaxHeight(Region.USE_COMPUTED_SIZE);
            });
            t.play();
            // чипи з'являються каскадом зліва направо
            Node row = head.lookup(".search-recent-row");
            if (row instanceof Pane p) {
                int i = 0;
                for (Node c : p.getChildren()) {
                    c.setOpacity(0);
                    c.setScaleX(0.7);
                    c.setScaleY(0.7);
                    FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, c);
                    f.setToValue(1);
                    ScaleTransition sc = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, c);
                    sc.setToX(1); sc.setToY(1);
                    sc.setInterpolator(SETTINGS_SPRING);
                    ParallelTransition pt = new ParallelTransition(f, sc);
                    pt.setDelay(Duration.millis(120 + 35 * i++));
                    pt.play();
                }
            }
        } else {
            // Після результатів пошуку — повертаємо повний список із «шапкою»
            List<Node> nodes = new ArrayList<>();
            nodes.add(head);
            for (edu.linkup.model.ChatHead c : chats) nodes.add(createChatHeadItem(c));
            swapSidebarList(nodes);
        }
    }

    private VBox buildIdleHead(List<edu.linkup.model.ChatHead> chats) {
        VBox head = new VBox(2);
        head.setId("search-idle-head");
        if (chats.isEmpty()) return head;
        Label recentTitle = new Label(tr("search.recent", "Недавні"));
        recentTitle.getStyleClass().add("search-section-title");

        HBox row = new HBox(4);
        row.getStyleClass().add("search-recent-row");
        for (edu.linkup.model.ChatHead c : chats.subList(0, Math.min(8, chats.size()))) row.getChildren().add(recentChip(c));
        ScrollPane sc = new ScrollPane(row);
        sc.setFitToHeight(true);
        sc.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sc.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sc.getStyleClass().add("search-recent-scroll");
        sc.setPannable(true);
        sc.addEventFilter(javafx.scene.input.ScrollEvent.SCROLL, e -> {
            if (e.getDeltaX() == 0 && e.getDeltaY() != 0) {
                double w = row.getWidth() - sc.getViewportBounds().getWidth();
                if (w > 0) { sc.setHvalue(sc.getHvalue() - e.getDeltaY() / w); e.consume(); }
            }
        });

        // «Недавні» — окрема картка, щоб читалось як швидкий доступ, а не частина списку
        SVGPath clock = new SVGPath();
        clock.setContent("M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM18 12A0.75 0.75 0 0 1 17.25 12.75L12 12.75A0.75 0.75 0 0 1 11.25 12L11.25 6.75A0.75 0.75 0 0 1 12.75 6.75L12.75 11.25L17.25 11.25A0.75 0.75 0 0 1 18 12Z");
        clock.getStyleClass().add("search-recent-icon");
        clock.setScaleX(0.55);
        clock.setScaleY(0.55);
        recentTitle.getStyleClass().setAll("search-recent-title");
        HBox recentHeader = new HBox(2, clock, recentTitle);
        recentHeader.setAlignment(Pos.CENTER_LEFT);
        recentHeader.setPadding(new Insets(0, 0, 0, 2));
        VBox card = new VBox(2, recentHeader, sc);
        card.getStyleClass().add("search-recent-card");

        // «Усі чати» — заголовок секції з лічильником і лінією-розділювачем
        Label allTitle = new Label(tr("search.all_chats", "Усі чати"));
        allTitle.getStyleClass().add("search-all-title");
        Label count = new Label(String.valueOf(chats.size()));
        count.getStyleClass().add("search-all-count");
        Region line = new Region();
        line.getStyleClass().add("search-all-line");
        line.setMinHeight(1);
        line.setMaxHeight(1);
        HBox.setHgrow(line, Priority.ALWAYS);
        HBox allHeader = new HBox(7, allTitle, count, line);
        allHeader.setAlignment(Pos.CENTER_LEFT);
        allHeader.setPadding(new Insets(14, 6, 4, 10));

        head.getChildren().addAll(card, allHeader);
        return head;
    }

    /** Кружечок недавнього чату з підписом. */
    private VBox recentChip(edu.linkup.model.ChatHead c) {
        Squircle av = new Squircle(22);
        applyChatAvatar(av, c);
        StackPane avBox = new StackPane(av);
        if (c.getUnreadCount() > 0) {
            Label badge = new Label(c.getUnreadCount() > 99 ? "99+" : String.valueOf(c.getUnreadCount()));
            badge.getStyleClass().add("search-recent-badge");
            StackPane.setAlignment(badge, Pos.TOP_RIGHT);
            avBox.getChildren().add(badge);
        }
        avBox.setMaxSize(48, 48);
        String n = c.getName() != null ? c.getName() : "";
        String first = n.contains(" ") ? n.substring(0, n.indexOf(' ')) : n;
        Label name = new Label(first);
        name.getStyleClass().add("search-recent-name");
        name.setMaxWidth(56);
        name.setAlignment(Pos.CENTER);
        name.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox chip = new VBox(5, avBox, name);
        chip.setAlignment(Pos.TOP_CENTER);
        chip.getStyleClass().add("search-recent-chip");
        chip.setMinWidth(62);
        chip.setPrefWidth(62);
        chip.setMaxWidth(62);
        chip.setOnMouseClicked(e -> {
            if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
            openChat(c, null);
        });
        return chip;
    }

    // ───────────────────────── розгортання пошуку ─────────────────────────

    private boolean searchExpanded = false;
    private final javafx.beans.property.DoubleProperty searchTopPad = new javafx.beans.property.SimpleDoubleProperty(2);

    private VBox searchWrap() {
        Node n = searchField != null ? searchField.getParent() : null;     // капсула
        n = n != null ? n.getParent() : null;                               // ряд з «+»
        n = n != null ? n.getParent() : null;                               // VBox із відступами
        return n instanceof VBox v ? v : null;
    }
    private Timeline searchExpandAnim;
    private double meBarHeight = -1;

    /** Поле пошуку займає всю шапку: профіль їде вгору, «+» поступається кнопці «Скасувати». */
    private void expandSearch() {
        if (searchExpanded || meBar == null) return;
        searchExpanded = true;
        if (isCreateOpen) closeCreateMenu();
        if (searchExpandAnim != null) searchExpandAnim.stop();

        if (meBarHeight < 0 || meBar.getHeight() > 0) meBarHeight = Math.max(meBar.getHeight(), meBarHeight);
        double h0 = meBar.getHeight() > 0 ? meBar.getHeight() : meBarHeight;
        Rectangle clip = new Rectangle(meBar.getWidth(), h0);
        meBar.setClip(clip);
        meBar.setMinHeight(h0);
        meBar.setMaxHeight(h0);

        double cw = createBtnWrap != null ? Math.max(40, createBtnWrap.getWidth()) : 0;
        if (createBtnWrap != null) {
            createBtnWrap.setMinWidth(cw);
            createBtnWrap.setMaxWidth(cw);
            createBtnWrap.setClip(new Rectangle(0, 0, 200, 60));
        }

        // «Скасувати»: вимірюємо ширину й виїжджаємо з нуля
        double tw = 0;
        if (searchCancelWrap != null) {
            searchCancelBtn.setText(tr("common.cancel", "Скасувати"));
            searchCancelWrap.setVisible(true);
            searchCancelWrap.setManaged(true);
            searchCancelWrap.applyCss();
            tw = searchCancelBtn.prefWidth(-1);
            searchCancelWrap.setMinWidth(0);
            searchCancelWrap.setMaxWidth(0);
            searchCancelWrap.setClip(new Rectangle(0, 0, 400, 60));
            searchCancelBtn.setOpacity(0);
            searchCancelBtn.setTranslateX(12);
        }

        VBox wrap = searchWrap();
        if (wrap != null && !Boolean.TRUE.equals(wrap.getProperties().get("padBound"))) {
            wrap.getProperties().put("padBound", Boolean.TRUE);
            searchTopPad.addListener((o, a1, v) -> wrap.setPadding(new Insets(v.doubleValue(), 14, 14, 14)));
        }

        Interpolator spring = SETTINGS_SPRING;
        Interpolator ease = edu.linkup.utils.Motion.EMPHASIZED;
        Timeline t = new Timeline(
                new KeyFrame(edu.linkup.utils.Motion.ui(320), new KeyValue(searchTopPad, 24, ease)),
                new KeyFrame(Duration.millis(140), new KeyValue(meBar.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN)),
                new KeyFrame(edu.linkup.utils.Motion.ui(320),
                        new KeyValue(meBar.minHeightProperty(), 0, ease),
                        new KeyValue(meBar.maxHeightProperty(), 0, ease),
                        new KeyValue(clip.heightProperty(), 0, ease),
                        new KeyValue(storiesSlot.minHeightProperty(), 0, ease),
                        new KeyValue(storiesSlot.maxHeightProperty(), 0, ease),
                        new KeyValue(storiesSlot.opacityProperty(), 0, ease),
                        new KeyValue(meBar.translateYProperty(), -12, ease)));
        if (createBtnWrap != null) {
            t.getKeyFrames().add(new KeyFrame(edu.linkup.utils.Motion.ui(260),
                    new KeyValue(createBtnWrap.minWidthProperty(), 0, ease),
                    new KeyValue(createBtnWrap.maxWidthProperty(), 0, ease),
                    new KeyValue(btnCreateMenu.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN),
                    new KeyValue(btnCreateMenu.scaleXProperty(), 0.6, ease),
                    new KeyValue(btnCreateMenu.scaleYProperty(), 0.6, ease)));
        }
        if (searchCancelWrap != null) {
            t.getKeyFrames().add(new KeyFrame(edu.linkup.utils.Motion.ui(380),
                    new KeyValue(searchCancelWrap.minWidthProperty(), tw, spring),
                    new KeyValue(searchCancelWrap.maxWidthProperty(), tw, spring),
                    new KeyValue(searchCancelBtn.translateXProperty(), 0, spring)));
            t.getKeyFrames().add(new KeyFrame(Duration.millis(120), new KeyValue(searchCancelBtn.opacityProperty(), 0)));
            t.getKeyFrames().add(new KeyFrame(edu.linkup.utils.Motion.ui(320), new KeyValue(searchCancelBtn.opacityProperty(), 1, edu.linkup.utils.Motion.EASE_OUT)));
        }
        t.setOnFinished(e -> {
            meBar.setVisible(false);
            if (createBtnWrap != null) createBtnWrap.setManaged(false);   // без зайвого проміжку справа
        });
        searchExpandAnim = t;
        t.play();
    }

    private void collapseSearch() {
        if (!searchExpanded || meBar == null) return;
        searchExpanded = false;
        if (searchExpandAnim != null) searchExpandAnim.stop();
        meBar.setVisible(true);
        if (createBtnWrap != null) createBtnWrap.setManaged(true);
        double h1 = meBarHeight > 0 ? meBarHeight : 74;
        Rectangle clip = meBar.getClip() instanceof Rectangle r ? r : new Rectangle(meBar.getWidth(), 0);
        meBar.setClip(clip);

        Interpolator spring = SETTINGS_SPRING;
        Interpolator ease = edu.linkup.utils.Motion.EMPHASIZED;
        Timeline t = new Timeline(
                new KeyFrame(edu.linkup.utils.Motion.ui(360), new KeyValue(searchTopPad, 2, ease),
                        new KeyValue(storiesSlot.minHeightProperty(), STORIES_H, ease),
                        new KeyValue(storiesSlot.maxHeightProperty(), STORIES_H, ease),
                        new KeyValue(storiesSlot.opacityProperty(), 1, ease)),
                new KeyFrame(edu.linkup.utils.Motion.ui(360),
                        new KeyValue(meBar.minHeightProperty(), h1, ease),
                        new KeyValue(meBar.maxHeightProperty(), h1, ease),
                        new KeyValue(clip.heightProperty(), h1, ease),
                        new KeyValue(meBar.translateYProperty(), 0, spring)),
                new KeyFrame(Duration.millis(120), new KeyValue(meBar.opacityProperty(), 0)),
                new KeyFrame(edu.linkup.utils.Motion.ui(340), new KeyValue(meBar.opacityProperty(), 1, edu.linkup.utils.Motion.EASE_OUT)));
        if (createBtnWrap != null) {
            t.getKeyFrames().add(new KeyFrame(edu.linkup.utils.Motion.ui(380),
                    new KeyValue(createBtnWrap.minWidthProperty(), 40, spring),
                    new KeyValue(createBtnWrap.maxWidthProperty(), 40, spring),
                    new KeyValue(btnCreateMenu.opacityProperty(), 1, edu.linkup.utils.Motion.EASE_OUT),
                    new KeyValue(btnCreateMenu.scaleXProperty(), 1, spring),
                    new KeyValue(btnCreateMenu.scaleYProperty(), 1, spring)));
        }
        if (searchCancelWrap != null) {
            t.getKeyFrames().add(new KeyFrame(edu.linkup.utils.Motion.ui(240),
                    new KeyValue(searchCancelWrap.minWidthProperty(), 0, ease),
                    new KeyValue(searchCancelWrap.maxWidthProperty(), 0, ease),
                    new KeyValue(searchCancelBtn.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN),
                    new KeyValue(searchCancelBtn.translateXProperty(), 12, ease)));
        }
        t.setOnFinished(e -> {
            meBar.setClip(null);
            meBar.setMinHeight(Region.USE_COMPUTED_SIZE);
            meBar.setMaxHeight(Region.USE_COMPUTED_SIZE);
            if (createBtnWrap != null) {
                createBtnWrap.setClip(null);
                createBtnWrap.setMinWidth(Region.USE_COMPUTED_SIZE);
                createBtnWrap.setMaxWidth(Region.USE_COMPUTED_SIZE);
            }
            if (searchCancelWrap != null) {
                searchCancelWrap.setVisible(false);
                searchCancelWrap.setManaged(false);
            }
        });
        searchExpandAnim = t;
        t.play();
    }

    /** Повний вихід із пошуку: очистити, зняти фокус, згорнути, повернути список чатів. */
    private void exitSearch() {
        if (rootStack != null) rootStack.requestFocus();
        if (searchField != null && !searchField.getText().isEmpty()) searchField.clear();
        collapseSearch();
        leaveSearchList();
    }

    /** Повернути звичайний список: «шапку» недавніх просто прибираємо, результати — перезавантажуємо. */
    private void leaveSearchList() {
        SearchState was = searchState;
        if (was == SearchState.NONE) return;
        searchState = SearchState.NONE;
        searchSeq++;
        Node head = chatListContainer.lookup("#search-idle-head");
        if (was == SearchState.IDLE && head instanceof Region r && head.getParent() == chatListContainer) {
            collapseAndRemove(r);
        } else {
            loadSidebarContent();
        }
    }

    private void collapseAndRemove(Region r) {
        double h = r.getHeight();
        Rectangle clip = new Rectangle(r.getWidth(), h);
        r.setClip(clip);
        r.setMinHeight(h);
        r.setMaxHeight(h);
        Interpolator ease = edu.linkup.utils.Motion.EASE_IN_OUT;
        Timeline t = new Timeline(
                new KeyFrame(Duration.millis(140), new KeyValue(r.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN)),
                new KeyFrame(edu.linkup.utils.Motion.ui(300),
                        new KeyValue(r.minHeightProperty(), 0, ease),
                        new KeyValue(r.maxHeightProperty(), 0, ease),
                        new KeyValue(clip.heightProperty(), 0, ease)));
        t.setOnFinished(e -> chatListContainer.getChildren().remove(r));
        t.play();
    }

    /** Поки йде запит — скелети рядків у формі майбутніх результатів. */
    private void showSearchSkeleton() {
        if (searchState == SearchState.LOADING) return;
        searchState = SearchState.LOADING;
        VBox box = new VBox(4);
        box.setId("search-skeleton");
        Region title = edu.linkup.utils.Skeleton.bar(70, 9);
        VBox.setMargin(title, new Insets(6, 0, 4, 10));
        box.getChildren().add(title);
        box.getChildren().addAll(edu.linkup.utils.Skeleton.list(4, 22).getChildren());
        swapSidebarList(new ArrayList<>(List.of(box)));
    }

    // анімка входу і тд

    private void prepareEntryAnimation() {
        if (bgImage != null) {
            bgImage.setEffect(new GaussianBlur(30));
        }

        if (mainContent != null) {
            mainContent.setOpacity(0);
            mainContent.setScaleX(0.96);
            mainContent.setScaleY(0.96);
        }
    }

    @FXML
    protected void onLogoutClicked() {
        edu.linkup.utils.Tray.remove();
        // Нові фічі: таймери, запис голосового, захист від скріншотів не мають пережити вихід з акаунта
        if (voiceRec != null) cancelVoiceRecording();
        if (focusTicker != null) focusTicker.stop();
        leaveSecretMode(false);
        // Активний дзвінок завершуємо коректно (співрозмовник одразу побачить «завершено»)
        try { edu.linkup.call.CallManager.get().hangup(); } catch (Throwable ignored) {}
        edu.linkup.utils.LanguageManager.getInstance().removeLanguageChangeListener(langListener);
        if (idleLockTimer != null) idleLockTimer.stop();
        if (signInAlerts != null) signInAlerts.bindUser(null);   // зупинити перевірку нових входів
        if (lockOverlay != null) {
            rootStack.getChildren().remove(lockOverlay);
            lockOverlay = null;
        }
        // КРОК 1: Зупиняємо ВСЕ негайно
        isRunning = false;
        keepPolling = false;
        keepGlobalPolling = false; // ← зупиняємо notification poller

        if (globalPollerThread != null) {
            globalPollerThread.interrupt(); // ← примусово переривамо
            globalPollerThread = null;
        }

        // КРОК 2: Скидаємо стан overlay
        if (dimLayer != null) dimLayer.hideNow();
        if (newsAnim != null) newsAnim.stop();
        if (newsOverlay != null) {
            newsOverlay.setVisible(false);
            newsOverlay.setOpacity(1);
        }
        isNewsOpen = false;
        if (peekAnim != null) peekAnim.stop();
        if (profilePeekOverlay != null) {
            profilePeekOverlay.setVisible(false);
            profilePeekOverlay.setOpacity(1);
        }
        isPeekOpen = false;
        if (badgePulse != null) badgePulse.stop();
        if (chatIdleAnimation != null) chatIdleAnimation.setActive(false);

        // КРОК 3: Скасовуємо всі активні анімації
        for (Animation anim : activeAnimations) {
            anim.stop();
        }
        activeAnimations.clear();

        // КРОК 4: Зупиняємо плеєри
        for (MediaPlayer mp : activePlayers) {
            mp.stop();
            mp.dispose();
        }
        activePlayers.clear();

        if (outboxView != null) { outboxView.dispose(); outboxView = null; }
        edu.linkup.utils.Outbox.get().bindUser(null);
        deleteSessionFile();
        edu.linkup.utils.LocalCache.clear();
        if (DataHolder.usersFuture != null) {
            DataHolder.clear();
        }

        // КРОК 5: НЕ блокуємо rootStack
        // rootStack.setDisable(true); ← ВИДАЛИТИ ЦЕ

        Stage stage = (Stage) rootStack.getScene().getWindow();
        Parent currentRoot = stage.getScene().getRoot();

        // Дзеркально до входу: головне вікно м'яко «відступає» (зменшується й тане),
        // а вже невидиме вікно змінює розмір — тож проміжних розмірів користувач не бачить.
        Interpolator smooth = edu.linkup.utils.Motion.EASE_OUT;
        currentRoot.setCache(true);
        currentRoot.setCacheHint(CacheHint.SPEED);
        ScaleTransition shrink = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, currentRoot);
        shrink.setToX(0.92);
        shrink.setToY(0.92);
        shrink.setInterpolator(smooth);
        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, currentRoot);
        fadeOut.setToValue(0);
        fadeOut.setInterpolator(smooth);
        ParallelTransition out = new ParallelTransition(shrink, fadeOut);
        if (nativeMode) {
            // Головне вікно не прозоре — вхід відкриваємо в окремому прозорому вікні, а це закривається після його появи
            out.setOnFinished(e -> edu.linkup.App.loadAuthView(edu.linkup.App.newAuthStage(), stage));
            out.play();
            return;
        }
        out.setOnFinished(e -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/auth-view.fxml"));
                Parent root = loader.load();
                root.setOpacity(0);

                // Вікно ховаємо на час зміни розміру, щоб не блимав «проміжний» кадр
                stage.setOpacity(0);
                isMaximized = false;
                Scene scene = new Scene(root, 800, 600);
                scene.setFill(Color.TRANSPARENT);
                stage.setScene(scene);
                stage.sizeToScene();
                javafx.geometry.Rectangle2D vb = javafx.stage.Screen.getPrimary().getVisualBounds();
                stage.setX(vb.getMinX() + (vb.getWidth() - stage.getWidth()) / 2);
                stage.setY(vb.getMinY() + (vb.getHeight() - stage.getHeight()) / 2);

                Platform.runLater(() -> {
                    stage.setOpacity(1);
                    root.setScaleX(1.06);
                    root.setScaleY(1.06);
                    FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, root);
                    fadeIn.setToValue(1);
                    fadeIn.setInterpolator(smooth);
                    ScaleTransition settle = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, root);
                    settle.setToX(1);
                    settle.setToY(1);
                    settle.setInterpolator(smooth);
                    new ParallelTransition(fadeIn, settle).play();
                });
            } catch (IOException ex) {
                ex.printStackTrace();
                stage.setOpacity(1);
                loadLoginScreen();
            }
        });
        out.play();
    }

    private void deleteSessionFile() {
        // Видаляємо обидва файли — старий і новий — для надійності
        String basePath = System.getProperty("user.home") + File.separator + ".linkup" + File.separator;

        String[] filesToDelete = {"session.dat", "session.enc", "session.salt"};

        for (String name : filesToDelete) {
            try {
                java.nio.file.Files.deleteIfExists(java.nio.file.Paths.get(basePath + name));
            } catch (Exception e) {
            }
        }

        // Також викликаємо офіційний метод на всяк випадок
        edu.linkup.utils.SessionManager.clearSession();
        // Завершуємо сесію і на сервері (токен перестає діяти)
        new Thread(edu.linkup.utils.SupabaseService::logout).start();
    }

    private void loadLoginScreen() {
        try {
            FXMLLoader fxmlLoader = new FXMLLoader(edu.linkup.App.class.getResource("auth-view.fxml"));
            Scene scene = new Scene(fxmlLoader.load(), 1000, 700);

            javafx.stage.Stage stage = (javafx.stage.Stage) rootStack.getScene().getWindow();
            stage.setScene(scene);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // анімка кнопок

    private void setupStableDodgeAnimation() {
        if (logoutButton == null) return;

        logoutButton.setOnMouseEntered(e -> {
            TranslateTransition shake = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, logoutButton);
            shake.setByX(5);
            shake.setCycleCount(4);
            shake.setAutoReverse(true);
            shake.setOnFinished(event -> logoutButton.setTranslateX(0));
            logoutButton.setTranslateX(0);
            edu.linkup.utils.Motion.playExclusive(shake);
        });
    }

    // пошук чатів/користувачів

    private void performSearch(String query) {
        final long seq = ++searchSeq;
        new Thread(() -> {
            String lowerQuery = query.toLowerCase();

            List<edu.linkup.model.ChatHead> allMyChats = userChatsOrKnown();
            List<edu.linkup.model.ChatHead> matchingChats = new ArrayList<>();
            java.util.Set<String> existingPrivateContactIds = new java.util.HashSet<>();

            for (edu.linkup.model.ChatHead chat : allMyChats) {
                if (chat.getName().toLowerCase().contains(lowerQuery)) {
                    matchingChats.add(chat);
                }
                if ("private".equals(chat.getType()) && chat.getPartnerId() != null) {
                    existingPrivateContactIds.add(chat.getPartnerId());
                }
            }

            List<User> foundGlobalUsers = query.startsWith("@") ? new ArrayList<>() : supabaseService.searchUsers(currentUser.getId(), query);
            java.util.Set<String> myChatIds = new java.util.HashSet<>();
            for (edu.linkup.model.ChatHead c : allMyChats) myChatIds.add(c.getChatId());
            List<edu.linkup.model.ChatHead> foundChannels = new ArrayList<>();
            if (query.replace("@", "").trim().length() >= 2) {
                for (edu.linkup.model.ChatHead ch : supabaseService.searchChannels(query)) {
                    if (!myChatIds.contains(ch.getChatId())) foundChannels.add(ch);
                }
            }

            Platform.runLater(() -> {
                // Поки йшов запит, користувач ввів інше або вийшов з пошуку
                if (seq != searchSeq || searchField.getText() == null || searchField.getText().trim().isEmpty()) return;
                List<Node> newNodes = new ArrayList<>();

                if (!matchingChats.isEmpty()) {
                    Label title = new Label(tr("search.my_chats", "Мої чати"));
                    title.getStyleClass().add("search-section-title");
                    newNodes.add(title);

                    for (edu.linkup.model.ChatHead chat : matchingChats) {
                        newNodes.add(createChatHeadItem(chat));
                    }
                }

                List<User> realNewUsers = new ArrayList<>();
                for (User u : foundGlobalUsers) {
                    if (!existingPrivateContactIds.contains(u.getId())) {
                        realNewUsers.add(u);
                    }
                }

                if (!realNewUsers.isEmpty()) {
                    Label globalTitle = new Label(tr("search.global", "Глобальний пошук"));
                    globalTitle.getStyleClass().add("search-section-title");
                    if (!newNodes.isEmpty()) globalTitle.setStyle("-fx-padding: 15 0 5 10;");
                    newNodes.add(globalTitle);

                    for (User u : realNewUsers) {
                        newNodes.add(createContactItem(u));
                    }
                }

                if (!foundChannels.isEmpty()) {
                    Label chTitle = new Label(tr("channel.search_title", "Публічні канали"));
                    chTitle.getStyleClass().add("search-section-title");
                    if (!newNodes.isEmpty()) chTitle.setStyle("-fx-padding: 15 0 5 10;");
                    newNodes.add(chTitle);
                    for (edu.linkup.model.ChatHead ch : foundChannels) newNodes.add(createChannelSearchItem(ch));
                }

                if (newNodes.isEmpty()) newNodes.add(buildSearchEmpty(query));

                searchState = SearchState.RESULTS;
                swapSidebarList(newNodes);
            });
        }).start();
    }

    // =========================================================================
    // Стікери: висувна панель наборів (controller.chat.StickerDrawer → utils.StickerPanel)
    // =========================================================================

    private edu.linkup.controller.chat.StickerDrawer stickerDrawer;

    private void loadStickerPicker() {
        if (stickerScroll == null) return;
        stickerDrawer = new edu.linkup.controller.chat.StickerDrawer(stickerScroll, new edu.linkup.controller.chat.StickerDrawer.Host() {
            @Override public boolean sendSticker(edu.linkup.model.StickerPack.Sticker sticker) {
                if (currentChatHead == null || currentUser == null) return false;
                MainController.this.sendSticker(edu.linkup.utils.StickerService.messagePayload(sticker, null));
                return true;
            }
            @Override public void toast(String text) { showToast(text); }
            @Override public Runnable sheet(VBox body, double width) { return showGlassSheet(body, width); }
            @Override public javafx.stage.Window window() {
                return rootStack != null && rootStack.getScene() != null ? rootStack.getScene().getWindow() : null;
            }
        });
    }

    /** Клік по стікеру в чаті — відкрити його набір (переглянути й додати собі). */
    private void openStickerPack(String shortName) {
        if (stickerDrawer != null) stickerDrawer.openPack(shortName);
    }

    /** Кнопка 😊 біля поля вводу. */
    @FXML
    protected void toggleStickerPicker() {
        if (stickerDrawer != null) stickerDrawer.toggle();
    }

    private void closeStickerPicker() {
        if (stickerDrawer != null) stickerDrawer.close();
    }

    // прикріпити файл лоігка
    //треба зробиьти для інших файлів
    @FXML
    protected void onAttachFile() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle(tr("file.send_title", "Надіслати файл"));
        List<File> chosen = fileChooser.showOpenMultipleDialog(rootStack.getScene().getWindow());
        if (chosen == null || chosen.isEmpty()) return;
        attachFiles(chosen, false);
    }

    /** @param ask перепитати, якщо серед файлів немає фото й відео (для них є своє вікно з підписом) */
    private void attachFiles(List<File> chosen, boolean ask) {
        if (currentChatHead == null) return;
        boolean secretChat = currentChatHead != null && currentChatHead.isSecret();
        List<File> media = new ArrayList<>(), others = new ArrayList<>();
        for (File f : chosen) {
            if (!f.isFile()) { showToast(tr("drop.folder", "Папки надіслати не можна — виберіть файли")); continue; }
            // Ліміти сервера — до запиту. Фото понад ліміт стиснеться, а відео десктоп не перекодовує.
            String tooBig = uploadSizeProblem(f, secretChat);
            if (tooBig != null) { showToast(tooBig); continue; }
            if (edu.linkup.utils.MediaContent.isImageFile(f.getName()) || edu.linkup.utils.MediaContent.isVideoFile(f.getName())) media.add(f);
            else others.add(f);
        }
        boolean secret = currentChatHead != null && currentChatHead.isSecret();
        if (!media.isEmpty() && !secret) {
            // Фото/відео — з підписом і (якщо кілька) одним альбомом, як у мобільному
            final edu.linkup.model.ChatHead target = currentChatHead;   // решта файлів — у той самий чат, навіть якщо відкрили інший
            mediaSender().showComposer(media, () -> sendFilesOneByOne(target, others, 0));
        } else {
            List<File> all = new ArrayList<>(media);
            all.addAll(others);
            if (all.isEmpty()) return;
            final edu.linkup.model.ChatHead target = currentChatHead;
            if (ask) fileDrop.confirm(all, () -> sendFilesOneByOne(target, all, 0));
            else sendFilesOneByOne(target, all, 0);
        }
    }

    private edu.linkup.controller.chat.FileDrop fileDrop;

    private void setupFileDrop() {
        if (rootStack == null || chatContainer == null || inputField == null) return;
        fileDrop = new edu.linkup.controller.chat.FileDrop(rootStack, chatContainer, new edu.linkup.controller.chat.FileDrop.Host() {
            @Override public String target() {
                boolean closed = currentChatHead == null || currentUser == null || inputField.isDisabled() || voiceRec != null || editingMessage != null || lockOverlay != null;
                return closed ? null : chatHeaderName != null ? chatHeaderName.getText() : "";
            }
            @Override public void files(List<File> files) { attachFiles(files, true); }
            @Override public Runnable sheet(VBox body, double width) { return showGlassSheet(body, width); }
        });
        inputField.setOnPaste(fileDrop::paste);
    }

    /** Звичайні файли по одному (кожен — окреме повідомлення). */
    private void sendFilesOneByOne(edu.linkup.model.ChatHead target, List<File> files, int i) {
        if (i >= files.size()) return;
        attachSingleFile(target, files.get(i), () -> sendFilesOneByOne(target, files, i + 1));
    }

    // =========================================================================
    // Фото й відео: вікно вибору та надсилання (controller.chat.MediaSender)
    // =========================================================================

    private edu.linkup.controller.chat.MediaSender mediaSender;

    /** Модуль надсилання медіа; створюється при першому використанні (потрібні вже готові поля екрана). */
    private edu.linkup.controller.chat.MediaSender mediaSender() {
        if (mediaSender == null) {
            mediaSender = new edu.linkup.controller.chat.MediaSender(new edu.linkup.controller.chat.MediaSender.Host() {
                @Override public String currentChatId() { return currentChatHead != null ? currentChatHead.getChatId() : null; }
                @Override public String takeReplyToId() {
                    String id = replyingToMessage != null ? replyingToMessage.getId() : null;
                    exitSpecialModes();
                    return id;
                }
                @Override public String composerText() { return inputField != null ? inputField.getText() : ""; }
                @Override public void clearComposer() { if (inputField != null) inputField.clear(); }
                @Override public Runnable sheet(VBox body, double width) { return showGlassSheet(body, width); }
                @Override public java.util.concurrent.CompletableFuture<String> enqueue(String clientId, String chatId, String content,
                        String replyToId, java.util.function.Consumer<String> onQueued) {
                    return outboxView().sendExternal(clientId, chatId, content, replyToId, onQueued);
                }
                @Override public HBox buildPendingRow(String content) {
                    return addMessageBubbleInternal(content, true, false, false, false, null);
                }
                @Override public void applyAlbumGrid(HBox row, List<edu.linkup.utils.MediaContent> items, String signature) {
                    MainController.this.applyAlbumGrid(row, items, signature);
                }
                @Override public javafx.collections.ObservableList<Node> rows() { return messagesContainer.getChildren(); }
                @Override public void stickToBottom() { snapAndHoldBottom(); }   // одразу вниз: політ має бути видно
                @Override public Pane root() { return rootStack; }
                @Override public VBox list() { return messagesContainer; }
                @Override public ScrollPane feed() { return messagesScroll; }
                @Override public User currentUser() { return currentUser; }
                @Override public boolean isShown(String messageId) { return loadedMessagesMap.containsKey(messageId); }
                @Override public HBox buildSentRow(Message message) {
                    loadedMessagesMap.put(message.getId(), message);
                    HBox row = buildMessageRow(message, true);
                    row.setUserData(message);
                    createMessageContextMenu(row, message);
                    return row;
                }
                @Override public void onRowsInserted(int count) {
                    displayedMessageCount += count;
                    // Одразу склеїти альбом (інакше на ~30 мс до відкладеного перегрупування видно окремі фото)
                    if (count > 1) groupAlbums();
                }
            }, pendingOutgoing);
        }
        return mediaSender;
    }

    /**
     * Чому файл не можна надіслати (ліміти сервера) або null. Фото понад ліміт не відкидаємо —
     * перед завантаженням воно стиснеться; відео більше за 50 МБ десктоп не перекодовує.
     */
    private String uploadSizeProblem(File f, boolean secret) {
        String name = f.getName();
        // У секретному чаті йде шифротекст .bin — для сервера це «інший файл» (20 МБ)
        long limit = edu.linkup.utils.MediaUploader.limitForFile(secret ? "sealed.bin" : name);
        if (f.length() <= limit) return null;
        String n = name.toLowerCase();
        boolean compressible = n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".bmp") || n.endsWith(".jfif");
        if (compressible) return null;   // стиснення на 2560 px / 85 % майже завжди вкладається в ліміт
        if (!secret && edu.linkup.utils.MediaContent.isVideoFile(name))
            return tr("upload.video_too_large", "Відео більше за 50 МБ — стисніть або обріжте його перед надсиланням");
        return edu.linkup.utils.MediaUploader.tooLargeText(limit);
    }

    private javafx.scene.control.ProgressIndicator attachSpinner;

    /** Один файл — як раніше (стиснення, сховище LinkUp, повідомлення). */
    private void attachSingleFile(edu.linkup.model.ChatHead target, File file, Runnable onDone) {
        if (file != null && target != null) {
            String tooBig = uploadSizeProblem(file, target.isSecret());
            if (tooBig != null) {
                showToast(tooBig);
                if (onDone != null) onDone.run();
                return;
            }

            attachBtn.setDisable(true);   // писати текст, поки файл вантажиться, можна

            showFileAttachmentPreview(file);
            final String targetChatId = target.getChatId();
            final String replyToId = isChatOpen(targetChatId) ? takeReplyToId() : null;
            // Секретний чат: вкладення шифрується на пристрої (SecureMedia) — у хмару йде лише шифротекст
            final boolean e2e = target.isSecret();

            new Thread(() -> {
                // 1. Стиснення картинки (якщо користувач не вимкнув його у вікні надсилання фото)
                File fileToUpload = edu.linkup.utils.CompressionUtils.prepareForUpload(file, edu.linkup.controller.chat.MediaSender.compressPreference());

                // 2. Завантаження в сховище (у секретному чаті — зашифрованого файлу, ключ іде в повідомленні)
                edu.linkup.utils.MediaUploader.Progress progress = (sent, total) -> Platform.runLater(() -> {
                    if (attachSpinner != null && total > 0) attachSpinner.setProgress(Math.min(0.99, (double) sent / total));
                });
                String url;
                String uploadError = null;
                if (e2e) {
                    String sealedUrl = null;
                    try {
                        edu.linkup.utils.SecureMedia.Sealed sealed = edu.linkup.utils.SecureMedia.seal(fileToUpload);
                        String uploaded = edu.linkup.utils.MediaUploader.getInstance().uploadFile(sealed.file(), "chat-files", progress);
                        uploadError = edu.linkup.utils.MediaUploader.lastError();
                        if (uploaded != null) {
                            sealedUrl = edu.linkup.utils.SecureMedia.withKey(uploaded, sealed.key());
                            edu.linkup.utils.SecureMedia.rememberPlain(sealedUrl, fileToUpload);   // відправник бачить оригінал одразу
                        }
                        sealed.file().delete();
                    } catch (Exception ex) {
                        System.err.println("[e2e] шифрування вкладення: " + ex.getMessage());
                    }
                    url = sealedUrl;
                } else {
                    url = edu.linkup.utils.MediaUploader.getInstance().uploadFile(fileToUpload, "chat-files", progress);
                    uploadError = edu.linkup.utils.MediaUploader.lastError();
                    if (url != null && edu.linkup.utils.MediaContent.isVideoFile(file.getName()))
                        edu.linkup.utils.VideoPoster.makeAndUploadAsync(file, url);   // обкладинка поруч (.jpg)
                }
                final String errorText = uploadError;

                Platform.runLater(() -> {
                    attachBtn.setDisable(false);
                    hideFileAttachmentPreview();

                    if (url != null) {
                        // Для метаданих чату зберігаємо оригінальне ім'я файлу
                        String fileName = file.getName();
                        String lowerName = fileName.toLowerCase();
                        String content;

                        // 🔥 СТРАТЕГІЯ ВІДПРАВНИКА: Якщо це відео — миттєво зберігаємо його копію в Temp
                        if (lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v") ||
                                lowerName.endsWith(".mov") || lowerName.endsWith(".avi")) {
                            edu.linkup.utils.VideoCacheManager.cacheFile(file, url);
                        }

                        if (lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
                                lowerName.endsWith(".jpeg") || lowerName.endsWith(".gif") ||
                                lowerName.endsWith(".bmp") || lowerName.endsWith(".jfif")
                                || (e2e && lowerName.endsWith(".webp"))) {   // зашифрований WEBP рендерер декодує сам
                            content = edu.linkup.utils.MediaContent.build(false, url, fileName, null, null);
                        } else if (e2e && !(lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v"))) {
                            // Аудіо й інші файли в секретному чаті — картка файлу: відкривається розшифрованою
                            content = "FILE:" + url + "|" + fileName;
                        } else if (lowerName.endsWith(".webp")) {
                            content = "WEBP:" + url + "|" + fileName;
                        } else if (lowerName.endsWith(".mp4") || lowerName.endsWith(".m4v")) {
                            content = edu.linkup.utils.MediaContent.build(true, url, fileName, null, null);
                        } else if (lowerName.endsWith(".mp3") || lowerName.endsWith(".wav") ||
                                lowerName.endsWith(".ogg") || lowerName.endsWith(".m4a")) {
                            content = "AUDIO:" + url + "|" + fileName;
                        } else {
                            content = "FILE:" + url + "|" + fileName;
                        }

                        // Чат уже інший — повідомлення піде куди треба, без бульбашки в чужій стрічці
                        if (isChatOpen(targetChatId)) {
                            displayedMessageCount++;
                            sendFlying(content, replyToId, onDone, edu.linkup.controller.chat.SendMorph.Start.shape(attachBtn, fieldColor()));
                        } else outboxView().send(targetChatId, content, replyToId, onDone);
                    } else {
                        Alerts.showModal(
                                rootStack,
                                tr("file.upload_error_title", "Помилка завантаження"),
                                errorText != null ? errorText : tr("file.upload_error_text", "Не вдалося завантажити файл. Перевірте з'єднання або спробуйте пізніше."),
                                Alerts.AlertType.ERROR
                        );
                        if (onDone != null) onDone.run();
                    }
                });
            }).start();
        }
    }

    private void showFileAttachmentPreview(File file) {
        attachmentPreviewPane.getChildren().clear();
        attachmentPreviewPane.setManaged(true);
        attachmentPreviewPane.setVisible(true);

        String lowerName = file.getName().toLowerCase();
        ImageView previewImage = new ImageView();
        previewImage.setFitHeight(80);
        previewImage.setPreserveRatio(true);

        if (lowerName.endsWith(".png") || lowerName.endsWith(".jpg") ||
                lowerName.endsWith(".jpeg") || lowerName.endsWith(".gif") ||
                lowerName.endsWith(".bmp") || lowerName.endsWith(".jfif")) {
            try {
                javafx.scene.image.Image img = new javafx.scene.image.Image(file.toURI().toString());
                previewImage.setImage(img);
            } catch (Exception e) {
                setDefaultFileIcon(previewImage);
            }
        } else {
            setDefaultFileIcon(previewImage);
        }

        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(previewImage.fitWidthProperty());
        clip.heightProperty().bind(previewImage.fitHeightProperty());
        clip.setArcWidth(10);
        clip.setArcHeight(10);
        previewImage.setClip(clip);

        javafx.scene.control.ProgressIndicator spinner = new javafx.scene.control.ProgressIndicator();
        spinner.setMaxSize(40, 40);
        spinner.setStyle("-fx-progress-color: -fx-accent;");
        attachSpinner = spinner;   // прогрес за відправленими байтами (attachSingleFile)

        StackPane innerStack = new StackPane(previewImage, spinner);
        innerStack.setAlignment(Pos.CENTER);

        attachmentPreviewPane.getChildren().add(innerStack);
    }

    private void setDefaultFileIcon(ImageView iv) {
        String iconPath = "/edu/linkup/images/generic_file_icon.png"; //тут треба пошукати картинку
        try {
            iv.setImage(new javafx.scene.image.Image(getClass().getResourceAsStream(iconPath)));
        } catch (Exception e) {
            // якщо немає іконки - пусте місце
        }
    }

    private void hideFileAttachmentPreview() {
        attachmentPreviewPane.getChildren().clear();
        attachmentPreviewPane.setManaged(false);
        attachmentPreviewPane.setVisible(false);
    }

    // юзердата і цикл вікна

    /**
     * Миттєвий запуск: до відповіді сервера показуємо ім'я, аватар і список чатів з локального кешу.
     * Сервер потім лише довантажує зміни (setUserData → звичайне оновлення списку без блимання).
     * Якщо увімкнено код-пароль — нічого не показуємо до екрана блокування.
     */
    public void previewFromCache() {
        User me = edu.linkup.utils.LocalCache.read("me");
        if (me == null || me.getId() == null || me.isAppLockEnabled() || currentUser != null) return;
        List<ChatHead> chats = edu.linkup.utils.LocalCache.read("linkup_sidebar_" + me.getId() + ".dat");
        previewing = true;
        currentUser = me;
        Platform.runLater(() -> {
            if (!previewing) return;
            usernameLabel.setText(me.getFirstName() != null ? me.getFirstName() : "LinkUp User");
            applyMyHeader(me);
            if (me.getAvatarUrl() != null && !me.getAvatarUrl().isEmpty()) loadAvatarAsync(me.getAvatarUrl(), myAvatar, me.getFullName());
            else setDefaultAvatar();

            if (chats != null && !chats.isEmpty()) {
                rememberSidebarChats(chats, false);
                chatListContainer.getChildren().clear();
                for (Node n : buildSidebarNodesList(chats, new ArrayList<>())) {
                    n.setOpacity(1.0);
                    n.setTranslateY(0);
                    chatListContainer.getChildren().add(n);
                }
            }
            // Поки сервер не підтвердив сесію — чати лише видно (відкриються за мить, після входу)
            chatListContainer.setMouseTransparent(true);
            playEntryAnimation();
        });
    }

    private boolean offlineNoticeShown;

    /** Сервер недоступний під час запуску: лишаємо збережені чати і кажемо, що перепідключаємося. */
    public void showOfflineNotice() {
        if (offlineNoticeShown) return;
        offlineNoticeShown = true;
        showToast(tr("conn.offline_cached", "Немає з'єднання. Показано збережені чати, підключаюся…"));
    }

    private edu.linkup.controller.chat.SignInAlerts signInAlerts;

    private edu.linkup.controller.chat.SignInAlerts signInAlerts() {
        if (signInAlerts == null) {
            signInAlerts = new edu.linkup.controller.chat.SignInAlerts(new edu.linkup.controller.chat.SignInAlerts.Host() {
                @Override public Runnable sheet(VBox body, double width) { return showGlassSheet(body, width); }
                @Override public void toast(String text) { showToast(text); }
            });
        }
        return signInAlerts;
    }

    public void setUserData(User user) {
        if (previewing) {
            previewing = false;
            Platform.runLater(() -> chatListContainer.setMouseTransparent(false));
        }
        if (offlineNoticeShown) {
            offlineNoticeShown = false;
            Platform.runLater(() -> showToast(tr("conn.back_online", "З'єднання відновлено")));
        }
        this.currentUser = user;
        // Профіль — у кеш для миттєвого наступного запуску
        if (user != null && user.getId() != null) edu.linkup.utils.LocalCache.write("me", user);
        // Набори стікерів — у фоні, щоб панель і привітання в порожньому чаті були готові одразу
        if (user != null && user.getId() != null) {
            Thread st = new Thread(edu.linkup.utils.StickerService::refresh, "stickers-init");
            st.setDaemon(true);
            st.start();
        }
        edu.linkup.utils.FocusMode.bindUser(user != null ? user.getId() : null);
        focusWasActive = null;
        // Сповіщення «Новий вхід в акаунт» з інших пристроїв (як в Apple ID)
        signInAlerts().bindUser(user != null ? user.getId() : null);
        edu.linkup.utils.SupabaseService.setCurrentUserId(user != null ? user.getId() : null);
        // Черга надсилання: дослати те, що лишилось із минулого разу
        edu.linkup.utils.EdgeFunctionClient.setOnReachable(() -> {
            edu.linkup.utils.Outbox.get().networkBack();
            loadSidebarContent();
        });
        Platform.runLater(() -> {
            showFolders();
            if (storiesRow != null) storiesRow.applyTexts();
            outboxView();
            edu.linkup.utils.Outbox.get().bindUser(user != null ? user.getId() : null);
        });

        // Код-пароль: при запуску з збереженою сесією — одразу екран блокування
        boolean lockNow = lockOnStart && user != null && user.isAppLockEnabled();
        lockOnStart = false;
        Platform.runLater(() -> {
            if (lockNow) showLockScreen();
            setupIdleLock();
        });

        Platform.runLater(() -> {
            isRunning = true;
            keepPolling = false;

            if (user != null) {
                usernameLabel.setText(user.getFirstName() != null ? user.getFirstName() : "LinkUp User");
                applyMyHeader(user);

                if (user.getAvatarUrl() != null && !user.getAvatarUrl().isEmpty()) {
                    loadAvatarAsync(user.getAvatarUrl(), myAvatar, user.getFullName());
                } else {
                    setDefaultAvatar();
                }
            }

            if (contentArea != null && contentArea.getScene() != null) {
                showWindow();
            }

            loadSidebarContent();

            edu.linkup.utils.NotificationManager.getInstance().setOnToastClickedHandler(clickedChatId -> {

                javafx.application.Platform.runLater(() -> {
                    // 1. Фокусуємо вікно
                    showWindow();

                    // 2. Шукаємо чат прямо в контейнері бічної панелі
                    if (chatListContainer != null) {

                        boolean found = false;
                        for (javafx.scene.Node node : chatListContainer.getChildren()) {
                            if (node instanceof javafx.scene.layout.HBox) {
                                javafx.scene.layout.HBox item = (javafx.scene.layout.HBox) node;

                                // Дістаємо об'єкт ChatHead, який ми ховали в Node при створенні
                                Object data = item.getUserData();

                                if (data instanceof edu.linkup.model.ChatHead) {
                                    edu.linkup.model.ChatHead chat = (edu.linkup.model.ChatHead) data;

                                    if (chat.getChatId().equals(clickedChatId)) {

                                        // Викликаємо твій метод відкриття чату
                                        // Передаємо і об'єкт чату, і саму 'плашку' для підсвітки
                                        openChat(chat, item);

                                        found = true;
                                        break;
                                    }
                                }
                            }
                        }
                    } else {
                        System.out.println("MAIN CONTROLLER null!");
                    }
                });
            });

            startGlobalListener();
            startHeartbeat();
            startContactStatusUpdater();

            playEntryAnimation();
            startGlobalNotificationPoller();
        });

        new Thread(() -> {
            boolean hasUnread = supabaseService.hasUnreadBroadcasts(currentUser.getId());
            Platform.runLater(() -> {
                setNewsBadge(hasUnread);
            });
        }).start();
    }

    // ==========================================
    // 🔔 ДЗВІНОЧОК + ПАНЕЛЬ НОВИН (скляний поп-ап, як налаштування)
    // ==========================================

    /** Переклад із запасним текстом (LanguageManager повертає сам ключ, якщо перекладу немає). */
    private static String tr(String key, String fallback) {
        String v = edu.linkup.utils.LanguageManager.getInstance().getString(key);
        return (v == null || v.isBlank() || v.equals(key)) ? fallback : v;
    }

    /** Мініатюра розмови в заглушці працює лише коли заглушку видно. */
    private void setupIdleAnimation() {
        if (chatIdleAnimation == null || placeholderContainer == null) return;
        chatIdleAnimation.setActive(placeholderContainer.isVisible());
        placeholderContainer.visibleProperty().addListener((o, was, now) -> chatIdleAnimation.setActive(now));
    }

    private void setupBellButton() {
        if (bellIcon != null) {
            // Дзвіночок гойдається з точки підвісу (верх іконки), а не з центру
            bellRotate = new javafx.scene.transform.Rotate(0, 12, 3);
            bellIcon.getTransforms().add(bellRotate);
        }
        if (btnSysNotifications != null) {
            btnSysNotifications.setOnMouseEntered(e -> { if (!isNewsOpen) playBellSwing(false); });
        }
        if (notificationBadge != null) {
            ScaleTransition pulse = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, notificationBadge);
            pulse.setFromX(1); pulse.setFromY(1);
            pulse.setToX(1.35); pulse.setToY(1.35);
            pulse.setAutoReverse(true);
            pulse.setCycleCount(2);
            pulse.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
            SequentialTransition loop = new SequentialTransition(pulse, new PauseTransition(Duration.millis(1800)));
            loop.setCycleCount(Animation.INDEFINITE);
            badgePulse = edu.linkup.utils.AnimGuard.bind(loop, notificationBadge, notificationBadge);
        }
    }

    private void setNewsBadge(boolean unread) {
        if (notificationBadge == null) return;
        if (unread && !notificationBadge.isVisible()) {
            notificationBadge.setScaleX(0);
            notificationBadge.setScaleY(0);
            notificationBadge.setVisible(true);
            ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, notificationBadge);
            pop.setToX(1); pop.setToY(1);
            pop.setInterpolator(SETTINGS_SPRING);
            pop.setOnFinished(e -> { if (badgePulse != null) badgePulse.play(); });
            pop.play();
            playBellSwing(true);
        } else if (!unread && notificationBadge.isVisible()) {
            if (badgePulse != null) badgePulse.stop();
            ScaleTransition out = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, notificationBadge);
            out.setToX(0); out.setToY(0);
            out.setOnFinished(e -> {
                notificationBadge.setVisible(false);
                notificationBadge.setScaleX(1);
                notificationBadge.setScaleY(1);
            });
            out.play();
        }
    }

    /** Гойдання дзвіночка: м'яке при наведенні, сильніше ("дзвін") при кліку. */
    private void playBellSwing(boolean strong) {
        if (bellRotate == null) return;
        if (bellSwing != null) bellSwing.stop();
        double a = strong ? 24 : 15;
        double[] angles = strong ? new double[]{-a, a * 0.9, -a * 0.7, a * 0.5, -a * 0.3, a * 0.15, 0}
                                 : new double[]{-a, a * 0.75, -a * 0.45, a * 0.2, 0};
        double step = strong ? 75 : 95;
        Timeline t = new Timeline();
        t.getKeyFrames().add(new KeyFrame(Duration.ZERO, new KeyValue(bellRotate.angleProperty(), bellRotate.getAngle())));
        for (int i = 0; i < angles.length; i++) {
            t.getKeyFrames().add(new KeyFrame(Duration.millis(step * (i + 1)),
                    new KeyValue(bellRotate.angleProperty(), angles[i], edu.linkup.utils.Motion.EASE_IN_OUT)));
        }
        bellSwing = t;
        t.play();
    }

    /** Клік: кнопка "натискається" і пружинить назад, дзвіночок дзвенить. */
    private void playBellPress() {
        playBellSwing(true);
        if (btnSysNotifications == null) return;
        Timeline press = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(btnSysNotifications.scaleXProperty(), 1.0),
                        new KeyValue(btnSysNotifications.scaleYProperty(), 1.0)),
                new KeyFrame(Duration.millis(90),
                        new KeyValue(btnSysNotifications.scaleXProperty(), 0.84, edu.linkup.utils.Motion.EASE_OUT),
                        new KeyValue(btnSysNotifications.scaleYProperty(), 0.84, edu.linkup.utils.Motion.EASE_OUT)),
                new KeyFrame(edu.linkup.utils.Motion.ui(420),
                        new KeyValue(btnSysNotifications.scaleXProperty(), 1.0, SETTINGS_SPRING),
                        new KeyValue(btnSysNotifications.scaleYProperty(), 1.0, SETTINGS_SPRING))
        );
        press.play();
    }

    /** Старий обробник — тепер просто відкриває панель новин. */
    @FXML
    protected void showSystemBroadcasts() {
        if (!isNewsOpen) toggleNewsPanel();
    }

    @FXML
    protected void toggleNewsPanel() {
        if (newsOverlay == null || newsPane == null || mainContent == null) return;

        if (!isNewsOpen && isPeekOpen) closeProfilePeek();
        isNewsOpen = !isNewsOpen;
        if (newsAnim != null) newsAnim.stop();

        if (newsScale == null) {
            newsScale = new javafx.scene.transform.Scale(1, 1, 0, 0);
            newsPane.getTransforms().add(newsScale);
        }

        if (isNewsOpen) {
            playBellPress();

            newsPane.setOpacity(0);
            newsOverlay.setOpacity(0);
            newsOverlay.setVisible(true);

            Node anchor = (btnSysNotifications != null) ? btnSysNotifications : newsPane;
            javafx.geometry.Bounds lb = anchor.getLayoutBounds();
            Point2D centerScene = anchor.localToScene(lb.getCenterX(), lb.getCenterY());
            Point2D c = newsOverlay.sceneToLocal(centerScene);

            StackPane.setAlignment(newsPane, Pos.TOP_LEFT);
            if (c != null) {
                double panelW = newsPane.getPrefWidth() > 0 ? newsPane.getPrefWidth() : 340;
                double maxLeft = Math.max(12, newsOverlay.getWidth() - panelW - 12);
                double left = Math.min(maxLeft, Math.max(12, c.getX() - panelW + 60));
                double top = c.getY() + lb.getHeight() / 2.0 + 8;
                StackPane.setMargin(newsPane, new Insets(top, 0, 0, left));
            }

            // Поки вантажимо — компактний лоадер
            showNewsLoading();

            newsOverlay.applyCss();
            newsOverlay.layout();

            Point2D anchorInPane = newsPane.sceneToLocal(centerScene);
            newsScale.setPivotX(anchorInPane != null ? anchorInPane.getX() : 40);
            newsScale.setPivotY(anchorInPane != null ? anchorInPane.getY() : 0);
            newsScale.setX(0.92);
            newsScale.setY(0.92);

            Timeline open = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(newsPane.opacityProperty(), 0.0),
                            new KeyValue(newsScale.xProperty(), 0.92),
                            new KeyValue(newsScale.yProperty(), 0.92)),
                    new KeyFrame(Duration.millis(140),
                            new KeyValue(newsPane.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(newsOverlay.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_OUT)),
                    new KeyFrame(edu.linkup.utils.Motion.ui(360),
                            new KeyValue(newsScale.xProperty(), 1.0, SETTINGS_SPRING),
                            new KeyValue(newsScale.yProperty(), 1.0, SETTINGS_SPRING))
            );
            newsAnim = open;
            dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0.15, edu.linkup.utils.Motion.ui(250), edu.linkup.utils.Motion.EASE_OUT);
            open.play();

            loadNews();
        } else {
            Timeline close = new Timeline(
                    new KeyFrame(edu.linkup.utils.Motion.ui(180),
                            new KeyValue(newsScale.xProperty(), 0.95, edu.linkup.utils.Motion.EASE_IN),
                            new KeyValue(newsScale.yProperty(), 0.95, edu.linkup.utils.Motion.EASE_IN),
                            new KeyValue(newsPane.opacityProperty(), 0.0, edu.linkup.utils.Motion.EASE_IN),
                            new KeyValue(newsOverlay.opacityProperty(), 0.0, edu.linkup.utils.Motion.EASE_IN))
            );
            close.setOnFinished(e -> {
                newsOverlay.setVisible(false);
                newsOverlay.setOpacity(1);
                newsPane.setOpacity(1);
                newsScale.setX(1);
                newsScale.setY(1);
            });
            newsAnim = close;
            dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0, edu.linkup.utils.Motion.ui(180), edu.linkup.utils.Motion.EASE_IN);
            close.play();
        }
    }

    private void showNewsLoading() {
        if (lblNewsTitle != null) lblNewsTitle.setText(tr("broadcasts.title", "Новини LinkUp"));
        if (lblNewsSubtitle != null) lblNewsSubtitle.setText(tr("broadcasts.subtitle", "Оновлення та оголошення"));
        if (newsList == null) return;
        newsList.getChildren().clear();
        // Скелети карток новин: кружечок-іконка + заголовок + текст
        for (int i = 0; i < 3; i++) {
            VBox body = new VBox(7, edu.linkup.utils.Skeleton.bar(i == 1 ? 120 : 170, 12),
                    edu.linkup.utils.Skeleton.bar(-1, 9), edu.linkup.utils.Skeleton.bar(i == 2 ? 120 : 200, 9),
                    edu.linkup.utils.Skeleton.bar(60, 8));
            HBox.setHgrow(body, Priority.ALWAYS);
            HBox card = new HBox(12, edu.linkup.utils.Skeleton.bar(34, 34, 11), body);
            card.getStyleClass().add("news-card");
            card.setAlignment(Pos.TOP_LEFT);
            newsList.getChildren().add(card);
        }
        if (newsScroll != null) newsScroll.setPrefViewportHeight(Math.min(NEWS_MAX_VIEWPORT, 270));
    }

    private void loadNews() {
        if (currentUser == null) return;
        final String userId = currentUser.getId();
        Thread t = new Thread(() -> {
            List<edu.linkup.model.SystemBroadcast> list;
            try {
                list = supabaseService.getAllBroadcasts();
            } catch (Exception ex) {
                list = new ArrayList<>();
            }
            try { supabaseService.markBroadcastsAsRead(userId); } catch (Exception ignored) { }
            final List<edu.linkup.model.SystemBroadcast> result = list;
            Platform.runLater(() -> {
                if (!isNewsOpen) return;
                setNewsBadge(false);
                // Скелети тануть, потім каскадом виїжджають справжні картки
                ParallelTransition out = new ParallelTransition();
                if (newsList != null) for (Node n : newsList.getChildren()) {
                    FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
                    f.setToValue(0);
                    out.getChildren().add(f);
                }
                out.setOnFinished(e -> { if (isNewsOpen) renderNews(result); });
                out.play();
            });
        }, "news-loader");
        t.setDaemon(true);
        t.start();
    }

    private void renderNews(List<edu.linkup.model.SystemBroadcast> items) {
        if (newsList == null) return;
        newsList.getChildren().clear();

        if (items == null || items.isEmpty()) {
            SVGPath icon = new SVGPath();
            icon.setContent("M20.79 16.49C20.27 15.6 19.5 13.06 19.5 9.75A7.5 7.5 0 1 0 4.5 9.75C4.5 13.06 3.73 15.6 3.21 16.49A1.5 1.5 0 0 0 4.5 18.75L8.33 18.75A3.75 3.75 0 0 0 15.67 18.75L19.5 18.75A1.5 1.5 0 0 0 20.79 16.49ZM12 20.25A2.25 2.25 0 0 1 9.88 18.75L14.12 18.75A2.25 2.25 0 0 1 12 20.25ZM4.5 17.25C5.22 16.01 6 13.13 6 9.75A6 6 0 1 1 18 9.75C18 13.13 18.78 16.01 19.5 17.25Z");
            icon.getStyleClass().add("news-empty-icon");
            icon.setScaleX(1.4);
            icon.setScaleY(1.4);
            Label text = new Label(tr("broadcasts.empty_list", "Тут поки тихо. Нових сповіщень немає."));
            text.getStyleClass().add("news-empty-text");
            text.setWrapText(true);
            text.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
            VBox empty = new VBox(14, icon, text);
            empty.setAlignment(Pos.CENTER);
            empty.setPadding(new Insets(26, 20, 26, 20));
            newsList.getChildren().add(empty);
            if (lblNewsSubtitle != null) lblNewsSubtitle.setText(tr("broadcasts.subtitle", "Оновлення та оголошення"));
        } else {
            for (edu.linkup.model.SystemBroadcast b : items) newsList.getChildren().add(createBroadcastCard(b));
            if (lblNewsSubtitle != null) {
                String latest = items.get(0).getCreatedAt() != null ? formatNewsTime(items.get(0).getCreatedAt()) : "";
                lblNewsSubtitle.setText(items.size() + " · " + latest);
            }
        }

        // Плавно підганяємо висоту під вміст (але не більше NEWS_MAX_VIEWPORT)
        newsList.applyCss();
        newsList.layout();
        double w = newsScroll != null && newsScroll.getViewportBounds().getWidth() > 0
                ? newsScroll.getViewportBounds().getWidth() : 330;
        double target = Math.min(NEWS_MAX_VIEWPORT, newsList.prefHeight(w));
        if (newsScroll != null) {
            new Timeline(new KeyFrame(edu.linkup.utils.Motion.ui(320),
                    new KeyValue(newsScroll.prefViewportHeightProperty(), target, edu.linkup.utils.Motion.EASE_OUT)))
                    .play();
            newsScroll.setVvalue(0);
        }

        // Каскадна поява карток
        int i = 0;
        for (Node n : newsList.getChildren()) {
            n.setOpacity(0);
            n.setTranslateY(10);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            f.setToValue(1);
            TranslateTransition s = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
            s.setToY(0);
            s.setInterpolator(SETTINGS_SPRING);
            ParallelTransition p = new ParallelTransition(f, s);
            p.setDelay(Duration.millis(40 + 45 * Math.min(i++, 8)));
            p.play();
        }
    }

    private static String formatNewsTime(java.time.LocalDateTime t) {
        java.time.LocalDate today = java.time.LocalDate.now();
        if (t.toLocalDate().equals(today)) return t.format(DateTimeFormatter.ofPattern("HH:mm"));
        if (t.getYear() == today.getYear()) return t.format(DateTimeFormatter.ofPattern("dd.MM, HH:mm"));
        return t.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));
    }

    // Компактна картка новини для поп-апу
    private HBox createBroadcastCard(edu.linkup.model.SystemBroadcast b) {
        String type = b.getType() == null ? "INFO" : b.getType();
        String typeClass;
        String iconPath;
        switch (type) {
            case "WARNING" -> {
                typeClass = "news-warning";
                iconPath = "M22.2 17.63L14 3.4L14 3.4A2.32 2.32 0 0 0 10 3.4L1.8 17.63A2.2 2.2 0 0 0 1.8 19.86A2.28 2.28 0 0 0 3.8 21L20.2 21A2.28 2.28 0 0 0 22.2 19.86A2.2 2.2 0 0 0 22.2 17.63ZM20.9 19.11A0.8 0.8 0 0 1 20.2 19.5L3.8 19.5A0.8 0.8 0 0 1 3.1 19.11A0.71 0.71 0 0 1 3.1 18.38L11.3 4.14A0.82 0.82 0 0 1 12.7 4.14L20.9 18.38A0.71 0.71 0 0 1 20.9 19.11ZM11.25 13.5L11.25 9.75A0.75 0.75 0 0 1 12.75 9.75L12.75 13.5A0.75 0.75 0 0 1 11.25 13.5ZM13.12 16.88A1.12 1.12 0 1 1 12 15.75A1.12 1.12 0 0 1 13.12 16.88Z";
            }
            case "UPDATE" -> {
                typeClass = "news-update";
                iconPath = "M21 4.5L21 9A0.75 0.75 0 0 1 20.25 9.75L15.75 9.75A0.75 0.75 0 0 1 15.75 8.25L18.44 8.25L17.07 6.88A7.46 7.46 0 0 0 11.81 4.68L11.76 4.68A7.46 7.46 0 0 0 6.52 6.82A0.75 0.75 0 0 1 5.48 5.74A9 9 0 0 1 18.13 5.82L19.5 7.19L19.5 4.5A0.75 0.75 0 0 1 21 4.5ZM17.48 17.18A7.5 7.5 0 0 1 6.93 17.12L5.56 15.75L8.25 15.75A0.75 0.75 0 0 0 8.25 14.25L3.75 14.25A0.75 0.75 0 0 0 3 15L3 19.5A0.75 0.75 0 0 0 4.5 19.5L4.5 16.81L5.87 18.18A8.95 8.95 0 0 0 12.19 20.82L12.24 20.82A8.94 8.94 0 0 0 18.52 18.26A0.75 0.75 0 0 0 17.48 17.18Z";
            }
            default -> {
                typeClass = "news-info";
                iconPath = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM13.5 16.5A0.75 0.75 0 0 1 12.75 17.25A1.5 1.5 0 0 1 11.25 15.75L11.25 12A0.75 0.75 0 0 1 11.25 10.5A1.5 1.5 0 0 1 12.75 12L12.75 15.75A0.75 0.75 0 0 1 13.5 16.5ZM10.5 7.88A1.12 1.12 0 1 1 11.62 9A1.12 1.12 0 0 1 10.5 7.88Z";
            }
        }

        SVGPath icon = new SVGPath();
        icon.setContent(iconPath);
        icon.getStyleClass().add("news-type-icon");
        icon.setScaleX(0.72);
        icon.setScaleY(0.72);
        StackPane chip = new StackPane(icon);
        chip.getStyleClass().add("news-type-chip");
        chip.setMinSize(34, 34);
        chip.setMaxSize(34, 34);

        Label title = new Label(b.getTitle());
        title.getStyleClass().add("news-card-title");
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        HBox.setHgrow(title, Priority.ALWAYS);
        title.setMaxWidth(Double.MAX_VALUE);

        Label date = new Label(b.getCreatedAt() != null ? formatNewsTime(b.getCreatedAt()) : "");
        date.getStyleClass().add("news-card-date");
        date.setMinWidth(Region.USE_PREF_SIZE);

        HBox head = new HBox(8, title, date);
        head.setAlignment(Pos.TOP_LEFT);

        String full = b.getContent() == null ? "" : b.getContent().strip();
        final int LIMIT = 160;
        boolean longText = full.length() > LIMIT;
        String shortText = longText ? full.substring(0, LIMIT).stripTrailing() + "…" : full;

        Label content = new Label(shortText);
        content.getStyleClass().add("news-card-text");
        content.setWrapText(true);
        content.setMinHeight(Region.USE_PREF_SIZE);
        content.setMaxWidth(Double.MAX_VALUE);

        VBox body = new VBox(4, head, content);
        HBox.setHgrow(body, Priority.ALWAYS);
        body.setMaxWidth(Double.MAX_VALUE);

        if (longText) {
            Label more = new Label(tr("broadcasts.more", "Докладніше"));
            more.getStyleClass().add("news-card-more");
            body.getChildren().add(more);
            final boolean[] expanded = {false};
            body.setOnMouseClicked(e -> {
                expanded[0] = !expanded[0];
                content.setText(expanded[0] ? full : shortText);
                more.setText(expanded[0] ? tr("broadcasts.less", "Згорнути") : tr("broadcasts.more", "Докладніше"));
                // Розгорнута новина може не вміститися — збільшуємо вікно до ліміту
                Platform.runLater(() -> {
                    if (newsScroll == null || newsList == null) return;
                    double w = newsScroll.getViewportBounds().getWidth();
                    double target = Math.min(NEWS_MAX_VIEWPORT, newsList.prefHeight(w > 0 ? w : 330));
                    new Timeline(new KeyFrame(edu.linkup.utils.Motion.ui(240),
                            new KeyValue(newsScroll.prefViewportHeightProperty(), target, edu.linkup.utils.Motion.EASE_IN_OUT))).play();
                });
            });
            body.setCursor(javafx.scene.Cursor.HAND);
        }

        HBox card = new HBox(12, chip, body);
        card.setAlignment(Pos.TOP_LEFT);
        card.getStyleClass().addAll("news-card", typeClass);
        return card;
    }

    // ==========================================
    // 👤 КАРТКА СПІВРОЗМОВНИКА / ЧАТУ (клік по шапці чату)
    // Скляний поп-ап у стилі налаштувань: випадає з шапки, закривається кліком поза ним.
    // ==========================================

    private static final double PEEK_W = edu.linkup.utils.Design.PROFILE_W;
    private static final double PEEK_BANNER_H = 120;
    private static final double PEEK_AVA = 44;

    /** Робить шапку чату клікабельною (аватар + острів з ім'ям). */
    private void bindChatHeaderPeek(edu.linkup.model.ChatHead chat) {
        if (isPeekOpen) {
            // Профіль у третій колонці лишається відкритим і показує вже новий чат
            if (peekDocked && !peekSelf && chat != null && chat.getChatId() != null) openProfilePeek();
            else closeProfilePeek();
        }

        Node avatarIsland = chatHeaderAvatar != null ? chatHeaderAvatar.getParent() : null;
        Node[] targets = {chatHeaderInfoIsland, avatarIsland};
        boolean clickable = chat != null && chat.getChatId() != null;
        for (Node n : targets) {
            if (n == null) continue;
            n.getStyleClass().remove("chat-header-clickable");
            if (clickable) n.getStyleClass().add("chat-header-clickable");
            n.setOnMouseClicked(clickable ? e -> {
                if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) toggleProfilePeek();
            } : null);
        }
        // старий обробник на VBox з ім'ям більше не потрібен
        if (chatHeaderName != null && chatHeaderName.getParent() != null) {
            chatHeaderName.getParent().setOnMouseClicked(null);
            chatHeaderName.getParent().setStyle("");
        }
    }

    @FXML
    protected void toggleProfilePeek() {
        if (isPeekOpen) closeProfilePeek();
        else openProfilePeek();
    }

    /** Показано мій власний профіль. */
    private boolean peekSelf;
    /** Панель стоїть третьою колонкою, а не поверх чату. */
    private boolean peekDocked;

    private Squircle peekAvatar() {
        return peekSelf ? myAvatar : chatHeaderAvatar;
    }

    private void openProfilePeek() {
        if (profilePeekOverlay == null || profilePeekPane == null || profilePeekBox == null || currentChatHead == null) return;
        if (isNewsOpen) toggleNewsPanel();
        peekSelf = false;

        // Вміст: спершу те, що вже відомо, потім дозавантажуємо
        edu.linkup.model.ChatHead chat = currentChatHead;
        if ("private".equals(chat.getType()) && currentChatPartner == null) {
            User tmp = new User();
            tmp.setId(chat.getPartnerId());
            tmp.setEmail(chat.getPartnerEmail());
            tmp.setFirstName(chat.getName());
            currentChatPartner = tmp;
        }
        if ("private".equals(chat.getType())) buildUserPeekSkeleton(currentChatPartner, chat);
        else buildGroupPeek(chat);

        showPeekPanel();

        // Дозавантаження свіжих даних
        final long session = ++peekSession;
        if ("private".equals(chat.getType()) && currentChatPartner != null) {
            final User partner = currentChatPartner;
            Thread t = new Thread(() -> {
                User fresh = null;
                try {
                    if (partner.getId() != null) fresh = supabaseService.getUserById(partner.getId());
                    if (fresh == null && partner.getEmail() != null) fresh = supabaseService.findUserByEmail(partner.getEmail());
                } catch (Exception ignored) { }
                boolean online = false;
                try { online = partner.getEmail() != null && supabaseService.isUserOnline(partner.getEmail()); } catch (Exception ignored) { }
                final User u = fresh != null ? fresh : partner;
                final boolean on = online;
                Platform.runLater(() -> revealUserPeek(u, chat, on, session));
            }, "peek-user");
            t.setDaemon(true);
            t.start();
        }
    }

    private void showPeekPanel() {
        boolean fresh = !isPeekOpen;
        isPeekOpen = true;
        if (peekAnim != null) peekAnim.stop();
        placePeekPanel();
        profilePeekBox.setOpacity(1);
        if (!fresh) {
            profilePeekPane.setOpacity(1);
            profilePeekPane.setTranslateX(0);
            return;
        }
        profilePeekPane.setOpacity(0);
        profilePeekPane.setTranslateX(32);
        peekAnim = new Timeline(new KeyFrame(edu.linkup.utils.Motion.T_BASE,
                new KeyValue(profilePeekPane.opacityProperty(), 1, edu.linkup.utils.Motion.EASE_OUT),
                new KeyValue(profilePeekPane.translateXProperty(), 0, edu.linkup.utils.Motion.EASE_OUT)));
        peekAnim.play();
    }

    /** У широкому вікні профіль стоїть третьою колонкою, у вужчому лягає поверх чату із затемненням. */
    private void placePeekPanel() {
        peekDocked = rootStack.getWidth() >= edu.linkup.utils.Design.THREE_COLUMNS;
        if (peekDocked) {
            profilePeekOverlay.getChildren().remove(profilePeekPane);
            if (!mainContent.getChildren().contains(profilePeekPane)) mainContent.getChildren().add(profilePeekPane);
        } else {
            mainContent.getChildren().remove(profilePeekPane);
            if (!profilePeekOverlay.getChildren().contains(profilePeekPane)) profilePeekOverlay.getChildren().add(profilePeekPane);
            StackPane.setAlignment(profilePeekPane, Pos.TOP_RIGHT);
            StackPane.setMargin(profilePeekPane, new Insets(customTitleBar != null ? customTitleBar.getHeight() : 0, 0, 0, 0));
        }
        profilePeekOverlay.setOpacity(1);
        profilePeekOverlay.setVisible(!peekDocked);
        dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, peekDocked ? 0 : 0.25, edu.linkup.utils.Motion.T_BASE, edu.linkup.utils.Motion.EASE_OUT);
    }

    private void closeProfilePeek() {
        if (!isPeekOpen || profilePeekOverlay == null) return;
        isPeekOpen = false;
        peekSession++;
        if (peekAnim != null) peekAnim.stop();
        Timeline close = new Timeline(new KeyFrame(edu.linkup.utils.Motion.T_FAST,
                new KeyValue(profilePeekPane.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN),
                new KeyValue(profilePeekPane.translateXProperty(), 32, edu.linkup.utils.Motion.EASE_IN)));
        close.setOnFinished(e -> {
            mainContent.getChildren().remove(profilePeekPane);
            profilePeekOverlay.setVisible(false);
        });
        peekAnim = close;
        if (!peekDocked) dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0, edu.linkup.utils.Motion.T_FAST, edu.linkup.utils.Motion.EASE_IN);
        close.play();
    }

    /** Клік по фону оверлею — закрити. */
    @FXML
    protected void onPeekBackdropClick() {
        closeProfilePeek();
    }

    private void cascadeIn(List<Node> nodes, int baseDelay) {
        int i = 0;
        for (Node n : new ArrayList<>(nodes)) {
            n.setOpacity(0);
            n.setTranslateY(8);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            f.setToValue(1);
            TranslateTransition s = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
            s.setToY(0);
            s.setInterpolator(SETTINGS_SPRING);
            ParallelTransition p = new ParallelTransition(f, s);
            p.setDelay(Duration.millis(baseDelay + 35 * Math.min(i++, 10)));
            p.play();
        }
    }

    // ───────────────────────── картка користувача ─────────────────────────

    /**
     * @param online null — ще невідомо (беремо текст із шапки чату)
     * @param withBack показати кнопку "назад" (коли відкрили учасника з картки групи)
     */
    private void buildUserPeek(User user, edu.linkup.model.ChatHead chat, Boolean online, boolean withBack) {
        profilePeekBox.getChildren().clear();
        if (user == null) return;

        String aura = safeColor(user.getAuraColor(), null);
        String name = user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName()
                : (chat != null ? chat.getName() : "User");
        String avatarUrl = user.getAvatarUrl() != null ? user.getAvatarUrl() : (chat != null ? chat.getAvatarUrl() : null);

        // Банер + аватар (+ оформлення профілю: рамка, ефект банера, рухомий аватар)
        edu.linkup.model.ProfileStyle pstyle = user.getProfileStyle();
        StackPane hero = buildPeekHero(user.getBannerUrl(), aura, avatarUrl, name, online, withBack, true, pstyle);
        profilePeekBox.getChildren().add(hero);
        String accent = pstyle != null && pstyle.getAccent() != null ? safeColor(pstyle.getAccent(), null) : null;

        // Ім'я, тег, статус
        VBox ident = new VBox(4);
        ident.setAlignment(Pos.CENTER);
        ident.setPadding(new Insets(4, 18, 6, 18));
        Label nameLbl = new Label(name);
        nameLbl.getStyleClass().add("peek-name");
        nameLbl.setWrapText(true);
        nameLbl.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        edu.linkup.utils.ProfileDecor.styleName(nameLbl, pstyle, null);
        Node extras = edu.linkup.utils.ProfileDecor.nameExtras(pstyle, 18,
                edu.linkup.utils.ProfileDecor.palette(pstyle, aura)[0]);
        if (extras != null) {
            HBox nameRow = new HBox(6, nameLbl, extras);
            nameRow.setAlignment(Pos.CENTER);
            ident.getChildren().add(nameRow);
        } else {
            ident.getChildren().add(nameLbl);
        }

        HBox metaRow = new HBox(8);
        metaRow.setAlignment(Pos.CENTER);
        if (user.getLinkTag() != null && !user.getLinkTag().isBlank()) {
            Label tag = new Label("~" + user.getLinkTag());
            tag.getStyleClass().add("peek-tag");
            String c = aura != null ? aura : edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent();
            tag.setStyle("-fx-text-fill: " + c + "; -fx-background-color: " + c + "26; -fx-border-color: " + c + "66;");
            metaRow.getChildren().add(tag);
        }
        Label status = new Label();
        status.getStyleClass().add("peek-status");
        if (online == null) {
            status.setText(chatHeaderStatus != null ? chatHeaderStatus.getText() : "");
        } else {
            status.setText(online ? tr("user_profile.status_online", "У мережі") : tr("user_profile.status_offline", "Не в мережі"));
            if (online) status.getStyleClass().add("peek-status-online");
        }
        metaRow.getChildren().add(status);
        ident.getChildren().add(metaRow);
        profilePeekBox.getChildren().add(ident);

        // Про себе
        if (user.getAboutMe() != null && !user.getAboutMe().isBlank()) {
            VBox about = peekSection(tr("user_profile.about", "Про себе"));
            Label text = new Label(user.getAboutMe().strip());
            text.getStyleClass().add("peek-about");
            text.setWrapText(true);
            text.setMinHeight(Region.USE_PREF_SIZE);
            about.getChildren().add(text);
            profilePeekBox.getChildren().add(about);
        }

        // Інфо-рядки (клік — копіювати)
        VBox info = peekSection(tr("user_profile.info_title", "Інформація"));
        if (user.getEmail() != null && !user.getEmail().isBlank()) {
            info.getChildren().add(peekInfoRow(
                    "M21 4.5L3 4.5A0.75 0.75 0 0 0 2.25 5.25L2.25 18A1.5 1.5 0 0 0 3.75 19.5L20.25 19.5A1.5 1.5 0 0 0 21.75 18L21.75 5.25A0.75 0.75 0 0 0 21 4.5ZM19.07 6L12 12.48L4.93 6ZM20.25 18L3.75 18L3.75 6.96L11.49 14.05A0.75 0.75 0 0 0 12.51 14.05L20.25 6.96L20.25 18Z",
                    user.getEmail(), tr("user_profile.lbl_email", "Електронна пошта"), user.getEmail()));
        }
        if (user.getLinkTag() != null && !user.getLinkTag().isBlank()) {
            info.getChildren().add(peekInfoRow(
                    "M15.53 8.47A0.75 0.75 0 0 1 15.53 9.53L9.53 15.53A0.75 0.75 0 0 1 8.47 14.47L14.47 8.47A0.75 0.75 0 0 1 15.53 8.47ZM20.21 3.79A5.25 5.25 0 0 0 12.79 3.79L9.97 6.6A0.75 0.75 0 0 0 11.03 7.67L13.85 4.85A3.75 3.75 0 0 1 19.15 10.16L16.33 12.97A0.75 0.75 0 0 0 17.39 14.04L20.21 11.21A5.25 5.25 0 0 0 20.21 3.79ZM12.97 16.33L10.15 19.15A3.75 3.75 0 1 1 4.85 13.85L7.67 11.03A0.75 0.75 0 0 0 6.6 9.97L3.79 12.79A5.25 5.25 0 0 0 11.21 20.21L14.03 17.39A0.75 0.75 0 0 0 12.97 16.33Z",
                    "~" + user.getLinkTag(), tr("user_profile.lbl_tag", "Link-тег"), "~" + user.getLinkTag()));
        }
        if (info.getChildren().size() > 1) profilePeekBox.getChildren().add(info);

        // Посилання з профілю
        if (pstyle != null && !pstyle.getLinks().isEmpty()) {
            VBox links = peekSection(tr("user_profile.links", "Посилання"));
            for (edu.linkup.model.ProfileStyle.Link l : pstyle.getLinks()) links.getChildren().add(peekLinkRow(l));
            profilePeekBox.getChildren().add(links);
        }
        // Акцент картки: рамка й легкий відтінок секцій
        if (accent != null) {
            for (Node n : profilePeekBox.getChildren()) {
                if (n.getStyleClass().contains("peek-section")) {
                    n.setStyle("-fx-border-color: " + accent + "55; -fx-border-radius: 16; -fx-border-width: 1;"
                            + "-fx-background-color: " + accent + "14;");
                }
            }
        }

        // Дії
        boolean isMe = currentUser != null && user.getId() != null && user.getId().equals(currentUser.getId());
        if (!isMe) {
            HBox actions = new HBox(8);
            actions.setPadding(new Insets(6, 14, 14, 14));
            if (!withBack && chat != null && btnVoiceCall != null && chatCallIsland.isVisible()) {
                actions.getChildren().add(peekAction("M20.85 14.86L16.43 12.88L16.42 12.87A1.5 1.5 0 0 0 15 13A0.76 0.76 0 0 0 14.93 13.05L12.64 15C11.2 14.3 9.71 12.82 9 11.39L10.95 9.07C10.97 9.05 10.99 9.03 11.01 9A1.5 1.5 0 0 0 11.13 7.59L11.13 7.58L9.14 3.15A1.5 1.5 0 0 0 7.59 2.26A5.27 5.27 0 0 0 3 7.5C3 14.94 9.06 21 16.5 21A5.27 5.27 0 0 0 21.74 16.41A1.5 1.5 0 0 0 20.85 14.86ZM16.5 19.5A12.01 12.01 0 0 1 4.5 7.5A3.77 3.77 0 0 1 7.77 3.75A0.06 0.06 0 0 0 7.77 3.76L9.74 8.17L7.8 10.49A0.57 0.57 0 0 0 7.75 10.56A1.5 1.5 0 0 0 7.65 12.03C8.5 13.77 10.25 15.51 12.01 16.35A1.5 1.5 0 0 0 13.48 16.25A0.79 0.79 0 0 0 13.55 16.19L15.83 14.25L20.24 16.22L20.24 16.22S20.25 16.22 20.25 16.22A3.77 3.77 0 0 1 16.5 19.5Z", tr("user_profile.action_call", "Дзвінок"), "peek-action-call",
                        () -> callCurrentChat(false)));
            }
            if (withBack) {
                actions.getChildren().add(peekAction(
                        "M12 2.25A9.75 9.75 0 0 0 3.39 16.58L2.33 19.77A1.5 1.5 0 0 0 4.23 21.67L7.42 20.61A9.75 9.75 0 1 0 12 2.25ZM12 20.25A8.24 8.24 0 0 1 7.87 19.14A0.75 0.75 0 0 0 7.26 19.08L3.75 20.25L4.92 16.74A0.75 0.75 0 0 0 4.86 16.13A8.25 8.25 0 1 1 12 20.25Z",
                        tr("user_profile.action_message", "Написати"), "peek-action-primary",
                        () -> { closeProfilePeek(); openAddContactDialogWithUser(user); }));
            } else {
                actions.getChildren().add(peekAction(
                        "M21.53 20.47L16.84 15.78A8.26 8.26 0 1 0 15.78 16.84L20.47 21.53A0.75 0.75 0 0 0 21.53 20.47ZM3.75 10.5A6.75 6.75 0 1 1 10.5 17.25A6.76 6.76 0 0 1 3.75 10.5Z",
                        tr("user_profile.action_search", "Пошук"), "peek-action-primary",
                        () -> { closeProfilePeek(); toggleHeaderSearch(); }));
            }
            actions.getChildren().add(peekAction(
                    "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM11.25 12.75L11.25 7.5A0.75 0.75 0 0 1 12.75 7.5L12.75 12.75A0.75 0.75 0 0 1 11.25 12.75ZM13.12 16.12A1.12 1.12 0 1 1 12 15A1.12 1.12 0 0 1 13.12 16.12Z",
                    tr("user_profile.action_report", "Скарга"), "peek-action-warn",
                    () -> { closeProfilePeek(); showReportDialogFromProfile(user); }));
            actions.getChildren().add(peekAction(
                    "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM20.25 12A8.21 8.21 0 0 1 18.34 17.28L6.72 5.66A8.25 8.25 0 0 1 20.25 12ZM3.75 12A8.21 8.21 0 0 1 5.66 6.72L17.28 18.34A8.25 8.25 0 0 1 3.75 12Z",
                    tr("user_profile.action_block", "Блок"), "peek-action-danger",
                    () -> { closeProfilePeek(); showBlockConfirmationDialog(user); }));
            for (Node n : actions.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);
            profilePeekBox.getChildren().add(actions);
        } else {
            Region pad = new Region();
            pad.setMinHeight(10);
            profilePeekBox.getChildren().add(pad);
        }
    }


    // ───────────────────────── скелет картки користувача ─────────────────────────

    /** Поки вантажаться свіжі дані: шапка з тим, що вже відомо, решта — скелети. */
    private void buildUserPeekSkeleton(User user, edu.linkup.model.ChatHead chat) {
        profilePeekBox.getChildren().clear();
        String aura = user != null ? safeColor(user.getAuraColor(), null) : null;
        String name = user != null && user.getFullName() != null && !user.getFullName().isBlank() ? user.getFullName() : chat.getName();
        String avatarUrl = user != null && user.getAvatarUrl() != null ? user.getAvatarUrl() : chat.getAvatarUrl();
        StackPane hero = buildPeekHero(user != null ? user.getBannerUrl() : null, aura, avatarUrl, name, null, false);
        profilePeekBox.getChildren().add(hero);

        VBox ident = new VBox(8);
        ident.setAlignment(Pos.CENTER);
        ident.setPadding(new Insets(6, 18, 8, 18));
        Label nameLbl = new Label(name);
        nameLbl.getStyleClass().add("peek-name");
        HBox meta = new HBox(8, edu.linkup.utils.Skeleton.bar(70, 18, 9), edu.linkup.utils.Skeleton.bar(90, 12));
        meta.setAlignment(Pos.CENTER);
        ident.getChildren().addAll(nameLbl, meta);
        profilePeekBox.getChildren().add(ident);

        VBox about = new VBox(8, edu.linkup.utils.Skeleton.bar(70, 9), edu.linkup.utils.Skeleton.bar(-1, 11), edu.linkup.utils.Skeleton.bar(170, 11));
        about.getStyleClass().add("peek-section");
        VBox.setMargin(about, new Insets(4, 12, 4, 12));
        profilePeekBox.getChildren().add(about);

        VBox info = new VBox(10, edu.linkup.utils.Skeleton.bar(90, 9),
                edu.linkup.utils.Skeleton.listRow(15, 160, 90), edu.linkup.utils.Skeleton.listRow(15, 110, 70));
        info.getStyleClass().add("peek-section");
        VBox.setMargin(info, new Insets(4, 12, 4, 12));
        profilePeekBox.getChildren().add(info);

        HBox actions = edu.linkup.utils.Skeleton.buttons(3, 52);
        actions.setPadding(new Insets(6, 14, 14, 14));
        profilePeekBox.getChildren().add(actions);
    }

    /** Свіжі дані прийшли — скелети плавно змінюються справжнім вмістом, шапка лишається на місці. */
    private void revealUserPeek(User u, edu.linkup.model.ChatHead chat, boolean online, long session) {
        revealPeekWith(() -> buildUserPeek(u, chat, online, false), session);
    }

    private void revealPeekWith(Runnable build, long session) {
        if (!isPeekOpen || session != peekSession) return;
        List<Node> old = new ArrayList<>(profilePeekBox.getChildren());
        StackPane oldAvatar = peekHeroAvatar;
        build.run();
        List<Node> fresh = new ArrayList<>(profilePeekBox.getChildren());
        StackPane newAvatar = peekHeroAvatar;
        profilePeekBox.getChildren().setAll(old);
        peekHeroAvatar = oldAvatar;
        if (old.isEmpty() || fresh.isEmpty()) { profilePeekBox.getChildren().setAll(fresh); return; }

        // Шапка: міняємо лише банер (плавно) і колір кільця, аватар не чіпаємо
        if (old.get(0) instanceof StackPane oldHero && fresh.get(0) instanceof StackPane newHero
                && !oldHero.getChildren().isEmpty() && !newHero.getChildren().isEmpty()) {
            Node newBanner = newHero.getChildren().get(0);
            Node oldBanner = oldHero.getChildren().get(0);
            newHero.getChildren().remove(newBanner);
            newBanner.setOpacity(0);
            oldHero.getChildren().add(1, newBanner);
            FadeTransition fb = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, newBanner);
            fb.setToValue(1);
            fb.setOnFinished(e -> oldHero.getChildren().remove(oldBanner));
            fb.play();
            if (oldAvatar != null && newAvatar != null) {
                Node oldRing = oldAvatar.lookup(".peek-avatar-ring");
                Node newRing = newAvatar.lookup(".peek-avatar-ring");
                if (oldRing != null && newRing != null) oldRing.setStyle(newRing.getStyle());
                // Рухомий аватар і рамка переїжджають у вже показаний аватар
                oldAvatar.getChildren().removeIf(n -> n.getStyleClass().contains("peek-anim-avatar") || n.getStyleClass().contains("profile-frame"));
                for (String cls : new String[]{"peek-anim-avatar", "profile-frame"}) {
                    Node moved = null;
                    for (Node n : newAvatar.getChildren()) if (n.getStyleClass().contains(cls)) { moved = n; break; }
                    if (moved != null) {
                        newAvatar.getChildren().remove(moved);
                        oldAvatar.getChildren().add(moved);
                    }
                }
                Node dot = newAvatar.lookup(".peek-online-dot");
                if (dot != null) {
                    newAvatar.getChildren().remove(dot);
                    dot.setScaleX(0); dot.setScaleY(0);
                    oldAvatar.getChildren().add(dot);
                    ScaleTransition sd = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, dot);
                    sd.setToX(1); sd.setToY(1);
                    sd.setInterpolator(SETTINGS_SPRING);
                    sd.play();
                }
            }
        }
        edu.linkup.utils.Skeleton.swap(profilePeekBox, fresh.subList(1, fresh.size()), 1);
    }

    // ───────────────────────── картка групи / каналу ─────────────────────────

    /** Кнопка "назад" у картці учасника повертає до картки групи. */
    private void hookPeekBack(edu.linkup.model.ChatHead chat) {
        Node back = profilePeekBox.lookup(".peek-back-btn");
        if (back != null) back.setOnMouseClicked(e -> {
            e.consume();
            buildGroupPeek(chat);
            cascadeIn(profilePeekBox.getChildren(), 0);
        });
    }

    // ───────────────────────── спільні будівельні блоки ─────────────────────────

    private StackPane buildPeekHero(String bannerUrl, String aura, String avatarUrl, String name, Boolean online, boolean withBack) {
        return buildPeekHero(bannerUrl, aura, avatarUrl, name, online, withBack, false, null);
    }

    /** Посилання з профілю: клік відкриває в браузері (лише http/https — перевіряє сервер). */
    private HBox peekLinkRow(edu.linkup.model.ProfileStyle.Link l) {
        String host = l.url();
        try { host = java.net.URI.create(l.url()).getHost(); } catch (Exception ignored) { }
        if (host != null && host.startsWith("www.")) host = host.substring(4);
        StackPane chip = new StackPane(edu.linkup.utils.LuIcons.icon("link", 16));
        chip.getStyleClass().add("peek-row-chip");
        chip.setMinSize(30, 30);
        chip.setMaxSize(30, 30);
        Label v = new Label(l.title());
        v.getStyleClass().add("peek-row-value");
        Label c = new Label(host != null ? host : l.url());
        c.getStyleClass().add("peek-row-caption");
        VBox texts = new VBox(0, v, c);
        HBox.setHgrow(texts, Priority.ALWAYS);
        HBox row = new HBox(10, chip, texts);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("peek-row", "peek-link-row");
        Tooltip.install(row, new Tooltip(l.url()));
        row.setOnMouseClicked(e -> {
            String url = l.url();
            if (url == null || !url.matches("(?i)^https?://.+")) return;
            new Thread(() -> {
                try { edu.linkup.utils.Os.browse(java.net.URI.create(url)); }
                catch (Exception ex) { System.err.println("[peek-link] " + ex.getMessage()); }
            }, "open-link").start();
        });
        return row;
    }

    private StackPane buildPeekHero(String bannerUrl, String aura, String avatarUrl, String name, Boolean online, boolean withBack,
                                    boolean animatedAllowed, edu.linkup.model.ProfileStyle pstyle) {
        javafx.scene.paint.Color[] pal = edu.linkup.utils.ProfileDecor.palette(pstyle, aura);
        // Банер: картинка або градієнт аури/акценту
        Region bannerBg = new Region();
        bannerBg.getStyleClass().add("peek-banner");
        if (aura != null) {
            bannerBg.setStyle("-fx-background-color: linear-gradient(to bottom right, " + aura + ", derive(" + aura + ", -35%));");
        }
        bannerBg.setPrefSize(PEEK_W, PEEK_BANNER_H);
        bannerBg.setMinHeight(PEEK_BANNER_H);
        bannerBg.setMaxHeight(PEEK_BANNER_H);

        ImageView bannerImg = new ImageView();
        bannerImg.setFitWidth(PEEK_W);
        bannerImg.setFitHeight(PEEK_BANNER_H);
        bannerImg.setPreserveRatio(false);
        if (bannerUrl != null && !bannerUrl.isBlank()) {
            Image img = new Image(bannerUrl, PEEK_W * 2, PEEK_BANNER_H * 2, false, true, true);
            bannerImg.setImage(img);
            bannerImg.setOpacity(0);
            img.progressProperty().addListener((o, a, v) -> {
                if (v.doubleValue() >= 1.0 && !img.isError()) {
                    FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, bannerImg);
                    f.setToValue(1);
                    f.play();
                }
            });
        }

        // Легке затемнення знизу, щоб аватар "сідав" на банер
        Region shade = new Region();
        shade.getStyleClass().add("peek-banner-shade");

        StackPane banner = new StackPane(bannerBg, bannerImg, shade);
        if (pstyle != null) {
            Node fx = edu.linkup.utils.ProfileDecor.bannerEffect(pstyle.getBannerEffect(), PEEK_W, PEEK_BANNER_H, pal[0], pal[1]);
            if (fx != null) banner.getChildren().add(2, fx);
        }
        banner.setMinHeight(PEEK_BANNER_H);
        banner.setMaxHeight(PEEK_BANNER_H);
        Rectangle clip = new Rectangle(PEEK_W, PEEK_BANNER_H);
        banner.setClip(clip);
        StackPane.setAlignment(banner, Pos.TOP_CENTER);

        // Аватар з кільцем
        Squircle ring = new Squircle(PEEK_AVA + 4);
        ring.getStyleClass().add("peek-avatar-ring");
        if (aura != null) ring.setStyle("-fx-stroke: " + aura + ";");
        // Заглушка з ініціалами під фото (фото накриває її, коли завантажиться)
        Squircle initialsBg = new Squircle(PEEK_AVA);
        initialsBg.setFill(edu.linkup.utils.Design.avatarColor(name));
        Label initials = new Label(initialsOf(name));
        initials.getStyleClass().add("peek-initials");

        // Фото: БЕЗ css-класу з -fx-fill, інакше стиль перекриває ImagePattern
        Squircle ava = new Squircle(PEEK_AVA);
        ava.setFill(Color.TRANSPARENT);
        boolean animated = animatedAllowed && edu.linkup.utils.ProfileDecor.isAnimated(avatarUrl);
        // рухомий аватар: спершу перший кадр (кеш списків), потім живий GIF поверх
        if (avatarUrl != null && !avatarUrl.isBlank()) loadAvatarAsync(edu.linkup.utils.ProfileDecor.staticUrl(avatarUrl), ava);
        else if (peekAvatar() != null && peekAvatar().getFill() instanceof ImagePattern) ava.setFill(peekAvatar().getFill());

        StackPane avatar = new StackPane(ring, initialsBg, initials, ava);
        if (animated) {
            Image gif = new Image(avatarUrl, PEEK_AVA * 4, PEEK_AVA * 4, false, true, true);
            javafx.scene.image.ImageView live = edu.linkup.utils.ProfileDecor.animatedAvatar(gif, PEEK_AVA);
            live.getStyleClass().add("peek-anim-avatar");
            live.setOpacity(0);
            avatar.getChildren().add(live);
            gif.progressProperty().addListener((o, a, v) -> {
                if (v.doubleValue() >= 1.0 && !gif.isError()) {
                    FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, live);
                    f.setToValue(1);
                    f.play();
                }
            });
            if (gif.getProgress() >= 1.0 && !gif.isError()) live.setOpacity(1);
        }
        if (pstyle != null) {
            Node fr = edu.linkup.utils.ProfileDecor.frame(pstyle.getFrame(), PEEK_AVA + 1, pal[0], pal[1]);
            if (fr != null) {
                avatar.getChildren().add(fr);
                ring.setStyle((ring.getStyle() == null ? "" : ring.getStyle()) + "-fx-stroke: transparent;");
            }
        }
        if (Boolean.TRUE.equals(online)) {
            Circle dot = new Circle(8);
            dot.getStyleClass().add("peek-online-dot");
            StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(dot, new Insets(0, 0, 0, 0));
            avatar.getChildren().add(dot);
        }
        avatar.setMaxSize(PEEK_AVA * 2 + 8, PEEK_AVA * 2 + 8);
        StackPane.setAlignment(avatar, Pos.BOTTOM_CENTER);
        peekHeroAvatar = avatar;

        StackPane hero = new StackPane(banner, avatar);
        hero.setMinHeight(PEEK_BANNER_H + PEEK_AVA + 4);
        hero.setPrefHeight(PEEK_BANNER_H + PEEK_AVA + 4);

        if (withBack) {
            SVGPath arrow = new SVGPath();
            arrow.setContent("M21 12A0.75 0.75 0 0 1 20.25 12.75L5.56 12.75L11.03 18.22A0.75 0.75 0 0 1 9.97 19.28L3.22 12.53A0.75 0.75 0 0 1 3.22 11.47L9.97 4.72A0.75 0.75 0 0 1 11.03 5.78L5.56 11.25L20.25 11.25A0.75 0.75 0 0 1 21 12Z");
            arrow.setScaleX(0.75);
            arrow.setScaleY(0.75);
            arrow.getStyleClass().add("peek-back-icon");
            StackPane back = new StackPane(arrow);
            back.getStyleClass().add("peek-back-btn");
            back.setMaxSize(30, 30);
            StackPane.setAlignment(back, Pos.TOP_LEFT);
            StackPane.setMargin(back, new Insets(10, 0, 0, 10));
            hero.getChildren().add(back);
        }
        SVGPath cross = new SVGPath();
        cross.setContent(IC_CLOSE);
        cross.setScaleX(0.62);
        cross.setScaleY(0.62);
        cross.getStyleClass().add("peek-back-icon");
        StackPane shut = new StackPane(cross);
        shut.getStyleClass().add("peek-back-btn");
        shut.setMaxSize(30, 30);
        shut.setOnMouseClicked(e -> closeProfilePeek());
        StackPane.setAlignment(shut, Pos.TOP_RIGHT);
        StackPane.setMargin(shut, new Insets(10, 10, 0, 0));
        hero.getChildren().add(shut);
        return hero;
    }

    private VBox peekSection(String title) {
        Label t = new Label(title);
        t.getStyleClass().add("peek-section-title");
        VBox box = new VBox(6, t);
        box.getStyleClass().add("peek-section");
        VBox.setMargin(box, new Insets(4, 12, 4, 12));
        return box;
    }

    private HBox peekInfoRow(String iconPath, String value, String caption, String copyValue) {
        SVGPath icon = new SVGPath();
        icon.setContent(iconPath);
        icon.getStyleClass().add("peek-row-icon");
        icon.setScaleX(0.75);
        icon.setScaleY(0.75);
        StackPane chip = new StackPane(icon);
        chip.getStyleClass().add("peek-row-chip");
        chip.setMinSize(30, 30);
        chip.setMaxSize(30, 30);

        Label v = new Label(value);
        v.getStyleClass().add("peek-row-value");
        Label c = new Label(caption);
        c.getStyleClass().add("peek-row-caption");
        VBox texts = new VBox(0, v, c);
        HBox.setHgrow(texts, Priority.ALWAYS);

        SVGPath copy = new SVGPath();
        copy.setContent("M20.25 3L8.25 3A0.75 0.75 0 0 0 7.5 3.75L7.5 7.5L3.75 7.5A0.75 0.75 0 0 0 3 8.25L3 20.25A0.75 0.75 0 0 0 3.75 21L15.75 21A0.75 0.75 0 0 0 16.5 20.25L16.5 16.5L20.25 16.5A0.75 0.75 0 0 0 21 15.75L21 3.75A0.75 0.75 0 0 0 20.25 3ZM15 19.5L4.5 19.5L4.5 9L15 9ZM19.5 15L16.5 15L16.5 8.25A0.75 0.75 0 0 0 15.75 7.5L9 7.5L9 4.5L19.5 4.5Z");
        copy.getStyleClass().add("peek-copy-icon");
        copy.setScaleX(0.62);
        copy.setScaleY(0.62);

        HBox row = new HBox(10, chip, texts, copy);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("peek-row");
        row.setOnMouseClicked(e -> {
            javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
            cc.putString(copyValue);
            javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
            showToast(tr("common.copied", "Скопійовано"));
            ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, row);
            pop.setFromX(0.96); pop.setFromY(0.96);
            pop.setToX(1); pop.setToY(1);
            pop.setInterpolator(SETTINGS_SPRING);
            pop.play();
        });
        return row;
    }

    private Button peekAction(String iconPath, String text, String styleClass, Runnable action) {
        SVGPath icon = new SVGPath();
        icon.setContent(iconPath);
        icon.getStyleClass().add("peek-action-icon");
        icon.setScaleX(0.7);
        icon.setScaleY(0.7);
        Button b = new Button(text, icon);
        b.setContentDisplay(ContentDisplay.TOP);
        b.setGraphicTextGap(2);
        b.getStyleClass().addAll("peek-action", styleClass);
        b.setMaxWidth(Double.MAX_VALUE);
        b.setOnAction(e -> action.run());
        return b;
    }

    private static String initialsOf(String name) {
        if (name == null || name.isBlank()) return "?";
        String[] parts = name.trim().split("\\s+");
        String first = parts[0].substring(0, 1);
        String second = parts.length > 1 && !parts[1].isEmpty() ? parts[1].substring(0, 1) : "";
        return (first + second).toUpperCase();
    }

    private static String safeColor(String hex, String fallback) {
        if (hex == null || hex.isBlank()) return fallback;
        try {
            Color c = Color.web(hex);
            return String.format("#%02X%02X%02X", (int) (c.getRed() * 255), (int) (c.getGreen() * 255), (int) (c.getBlue() * 255));
        } catch (Exception e) {
            return fallback;
        }
    }

    // ==========================================
    // 👥 ГРУПИ ТА КАНАЛИ
    // ==========================================

    private static final String ICON_TYPE_GROUP = "M10.99 14.8A5.62 5.62 0 1 0 4.76 14.8A8.98 8.98 0 0 0 0.33 18.34A0.75 0.75 0 1 0 1.59 19.16A7.5 7.5 0 0 1 14.16 19.16A0.75 0.75 0 0 0 15.42 18.34A8.98 8.98 0 0 0 10.99 14.8ZM3.75 10.12A4.12 4.12 0 1 1 7.88 14.25A4.13 4.13 0 0 1 3.75 10.12ZM23.45 19.38A0.75 0.75 0 0 1 22.41 19.16A7.48 7.48 0 0 0 16.12 15.75A0.75 0.75 0 0 1 16.12 14.25A4.12 4.12 0 1 0 14.59 6.29A0.75 0.75 0 1 1 14.04 4.9A5.62 5.62 0 0 1 19.24 14.8A8.98 8.98 0 0 1 23.67 18.34A0.75 0.75 0 0 1 23.45 19.38Z";
    private static final String ICON_TYPE_CHANNEL = "M23.25 11.25A4.5 4.5 0 0 0 18.75 6.75L15.02 6.75C14.75 6.73 9.99 6.4 5.46 2.6A1.5 1.5 0 0 0 3 3.75L3 18.75A1.5 1.5 0 0 0 5.46 19.9C9.01 16.93 12.68 16.08 14.25 15.84L14.25 18.81A1.5 1.5 0 0 0 14.92 20.06L15.95 20.75A1.5 1.5 0 0 0 18.23 19.88L19.34 15.72A4.51 4.51 0 0 0 23.25 11.25ZM4.5 18.74L4.5 3.75L4.5 3.75C8.51 7.12 12.62 7.97 14.25 8.18L14.25 14.32C12.62 14.53 8.52 15.38 4.5 18.74ZM16.78 19.49L16.78 19.5L15.75 18.82L15.75 15.75L17.77 15.75ZM18.75 14.25L15.75 14.25L15.75 8.25L18.75 8.25A3 3 0 1 1 18.75 14.25Z";

    private final Map<String, ImagePattern> initialsCache = new HashMap<>();

    /** Аватар-заглушка з ініціалами на градієнті (стабільний колір для кожного чату/людини). */
    private ImagePattern initialsPattern(String key, String name) {
        String cacheKey = key + "|" + name;
        ImagePattern cached = initialsCache.get(cacheKey);
        if (cached != null) return cached;

        Rectangle bg = new Rectangle(96, 96, edu.linkup.utils.Design.avatarColor(key));
        Label l = new Label(CreateChatController.initials(name == null ? "" : name));
        l.setStyle("-fx-text-fill: white; -fx-font-weight: bold; -fx-font-size: 36px; -fx-font-family: 'Onest';");
        StackPane sp = new StackPane(bg, l);
        sp.setStyle("-fx-background-color: transparent;");
        new Scene(new javafx.scene.Group(sp), Color.TRANSPARENT);
        sp.applyCss();
        sp.layout();
        SnapshotParameters p = new SnapshotParameters();
        p.setFill(Color.TRANSPARENT);
        ImagePattern pattern = new ImagePattern(sp.snapshot(p, null));
        if (initialsCache.size() > 300) initialsCache.clear();
        initialsCache.put(cacheKey, pattern);
        return pattern;
    }

    /** Аватар чату: фото або ініціали. */
    private void applyChatAvatar(Squircle target, edu.linkup.model.ChatHead chat) {
        if (target == null || chat == null) return;
        if (chat.isNotes()) { target.setFill(notesAvatarPattern()); return; }
        target.setFill(initialsPattern(chat.getChatId() != null ? chat.getChatId() : chat.getName(), chat.getName()));
        if (chat.getAvatarUrl() != null && !chat.getAvatarUrl().isBlank()) loadAvatarAsync(chat.getAvatarUrl(), target);
    }

    private static String plural(int n, String one, String few, String many) {
        return edu.linkup.utils.I18n.plural(n, one, few, many);
    }

    private static String membersText(edu.linkup.model.ChatHead chat) {
        int n = Math.max(chat.getMembersCount(), 1);
        return chat.isChannel()
                ? n + " " + plural(n, tr("chat_info.subscriber_1", "підписник"), tr("chat_info.subscriber_2", "підписники"), tr("chat_info.subscriber_5", "підписників"))
                : n + " " + plural(n, tr("chat_info.member_1", "учасник"), tr("chat_info.member_2", "учасники"), tr("chat_info.member_5", "учасників"));
    }

    private static String formatChatTime(java.time.LocalDateTime t) {
        if (t == null) return "";
        java.time.LocalDate today = java.time.LocalDate.now();
        if (t.toLocalDate().equals(today)) return t.format(DateTimeFormatter.ofPattern("HH:mm"));
        if (t.toLocalDate().equals(today.minusDays(1))) return tr("common.yesterday", "Вчора");
        if (t.toLocalDate().isAfter(today.minusDays(7))) {
            return t.format(DateTimeFormatter.ofPattern("EEE", edu.linkup.utils.I18n.locale()));
        }
        return t.format(DateTimeFormatter.ofPattern("dd.MM"));
    }

    /** Прев'ю останнього повідомлення для списку чатів. */
    private String chatPreviewText(edu.linkup.model.ChatHead chat) {
        String text = chat.getLastMessage();
        if (chat.isNotes() && (text == null || text.isBlank())) return tr("notes.empty_preview", "Зберігайте тут важливе");
        if (chat.isSecret() && (text == null || text.isBlank())) return "🔒 " + tr("secret.title", "Секретний чат");
        if (chat.isSecret()) return text;
        if (text == null || text.isBlank()) {
            if (chat.isGroup() || chat.isChannel()) {
                return (chat.isChannel() ? tr("chat_info.channel", "Канал") : tr("chat_info.group", "Група")) + " · " + membersText(chat);
            }
            return tr("chat_info.no_messages", "Немає повідомлень");
        }
        text = text.replace('\n', ' ').trim();
        edu.linkup.utils.MediaContent lastMedia = edu.linkup.utils.MediaContent.parse(text);
        String service = edu.linkup.utils.ServiceContent.preview(text);
        if (service != null) text = service;
        else if (text.startsWith("SECRET_TTL:")) text = "⏱ " + secretTtlNotice(text);
        else if (text.startsWith("STICKER:")) text = "🖼 " + tr("chat_info.sticker", "Стікер");
        else if (text.startsWith("WEBP:")) text = "🖼 " + tr("chat_info.photo", "Фото");
        else if (lastMedia != null) text = lastMedia.hasCaption() ? lastMedia.captionPreview()
                : lastMedia.video() ? tr("preview.video", "🎥 Відео") : "🖼 " + tr("chat_info.photo", "Фото");
        else if (text.startsWith("CONTACT:")) text = "👤 " + tr("chatmenu.contact", "Контакт");
        else if (text.startsWith("CALL:")) text = callPreview(text, currentUser != null && currentUser.getId() != null && currentUser.getId().equals(chat.getLastSenderId()));
        else if (text.startsWith("[STICKER]")) text = "🖼 " + tr("chat_info.sticker", "Стікер");
        else if (text.startsWith("FILE:") || text.startsWith("[FILE]")) text = "📎 " + tr("chat_info.file", "Файл");
        else if (text.startsWith("VOICE:")) text = "🎤 " + tr("voice.title", "Голосове повідомлення");
        else if (text.startsWith("AUDIO:")) text = tr("preview.audio", "🎵 Аудіо");
        else if (text.startsWith("[IMAGE]") || text.startsWith("IMAGE:")) text = "🖼 " + tr("chat_info.photo", "Фото");

        boolean mine = currentUser != null && currentUser.getId() != null && currentUser.getId().equals(chat.getLastSenderId());
        if (chat.isChannel() || chat.isNotes()) return text;
        if (mine) return tr("chat_info.you_prefix", "Ви") + ": " + text;
        if (chat.isGroup() && chat.getLastSenderName() != null && !chat.getLastSenderName().isBlank()) {
            return chat.getLastSenderName() + ": " + text;
        }
        return text;
    }

    private HBox findChatItemNode(String chatId) {
        if (chatId == null) return null;
        for (Node n : chatListContainer.getChildren()) {
            if (n instanceof HBox h && h.getUserData() instanceof edu.linkup.model.ChatHead c && chatId.equals(c.getChatId())) return h;
        }
        return null;
    }

    /** Оновлює сайдбар і відкриває чат за ID (після створення групи/каналу чи вступу в канал). */
    private void openChatById(String chatId) {
        if (chatId == null || currentUser == null) return;
        new Thread(() -> {
            List<edu.linkup.model.ChatHead> chats = userChatsOrKnown();
            edu.linkup.model.ChatHead found = chats.stream().filter(c -> chatId.equals(c.getChatId())).findFirst().orElse(null);
            Platform.runLater(() -> {
                loadSidebarContent();
                if (found == null) return;
                PauseTransition wait = new PauseTransition(Duration.millis(450));
                wait.setOnFinished(e -> openChat(found, findChatItemNode(chatId)));
                wait.play();
            });
        }, "open-chat-by-id").start();
    }

    // ───────────────────────── вікно створення ─────────────────────────

    @FXML
    protected void openCreateChannelDialog() {
        openCreateChat(CreateChatController.Mode.CHANNEL, null, null);
    }

    private void openCreateChat(CreateChatController.Mode mode, edu.linkup.model.ChatHead target, Collection<String> exclude) {
        if (isCreateOpen) closeCreateMenu();
        if (isPeekOpen) closeProfilePeek();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/create-chat-view.fxml"));
            StackPane view = loader.load();
            CreateChatController controller = loader.getController();

            dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0.25, edu.linkup.utils.Motion.ui(220), edu.linkup.utils.Motion.EASE_OUT);

            controller.setup(mode, currentUser, target, exclude, chatId -> {
                if (mode == CreateChatController.Mode.ADD_MEMBERS) {
                    showToast(tr("chat_info.members_added", "Учасників додано"));
                    loadSidebarContent();
                    if (currentChatHead != null && chatId.equals(currentChatHead.getChatId())) refreshChatHeaderStatus(currentChatHead);
                } else {
                    showToast(mode == CreateChatController.Mode.CHANNEL
                            ? tr("channel.created", "Канал створено")
                            : tr("create_group.created", "Групу створено"));
                    openChatById(chatId);
                }
            }, () -> {
                Timeline off = dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0, edu.linkup.utils.Motion.ui(200), edu.linkup.utils.Motion.EASE_IN);
                off.setOnFinished(e -> {
                    rootStack.getChildren().remove(view);
                    dimLayer().hideNow();
                });
            });

            rootStack.getChildren().add(view);
        } catch (Exception e) {
            System.err.println("Не вдалося відкрити вікно створення:");
            e.printStackTrace();
        }
    }

    // ───────────────────────── меню "+" (виростає з кнопки) ─────────────────────────

    @FXML private StackPane createOverlay;
    @FXML private AnchorPane createPane;
    @FXML private StackPane createMorph;
    @FXML private GlassPane createGlass;
    @FXML private Region createAccentFill;
    @FXML private VBox createBox;
    @FXML private StackPane createPlusBox;
    @FXML private SVGPath createPlusWhite;
    @FXML private SVGPath createPlusMuted;
    @FXML private Button btnCreateMenu;
    @FXML private Label lblCreateTitle;
    @FXML private Label lblMenuGroupTitle, lblMenuGroupDesc, lblMenuChannelTitle, lblMenuChannelDesc;
    @FXML private Label lblMenuFindTitle, lblMenuFindDesc, lblMenuContactTitle, lblMenuContactDesc;

    private boolean isCreateOpen = false;
    private Animation createAnim;
    private Rectangle createClip;
    private static final double CREATE_BTN_ARC = 28;   // .modern-add-btn має радіус 14px

    @FXML
    protected void toggleCreateMenu() {
        if (isCreateOpen) closeCreateMenu();
        else openCreateMenu();
    }

    private void openCreateMenu() {
        if (createOverlay == null || createPane == null || createMorph == null || btnCreateMenu == null) return;
        if (isNewsOpen) toggleNewsPanel();
        if (isPeekOpen) closeProfilePeek();
        if (createAnim != null) createAnim.stop();
        isCreateOpen = true;
        if (lblCreateTitle != null) lblCreateTitle.setText(tr("main.menu_create", "Створити"));

        createOverlay.setOpacity(1);
        createOverlay.setVisible(true);

        javafx.geometry.Bounds btn = btnCreateMenu.localToScene(btnCreateMenu.getLayoutBounds());
        Point2D tl = createOverlay.sceneToLocal(btn.getMinX(), btn.getMinY());
        double w = createPane.getPrefWidth() > 0 ? createPane.getPrefWidth() : 270;
        StackPane.setAlignment(createPane, Pos.TOP_LEFT);
        if (tl != null) StackPane.setMargin(createPane, new Insets(tl.getY(), 0, 0, Math.max(8, tl.getX() + btn.getWidth() - w)));

        createOverlay.applyCss();
        createOverlay.layout();
        // host = сама панель: на час знімка вона прозора, інакше скло розмиває саме себе

        javafx.geometry.Bounds start = createMorph.sceneToLocal(btn);
        double fullW = createMorph.getLayoutBounds().getWidth();
        double fullH = createMorph.getLayoutBounds().getHeight();

        Rectangle clip = new Rectangle(start.getMinX(), start.getMinY(), start.getWidth(), start.getHeight());
        clip.setArcWidth(CREATE_BTN_ARC);
        clip.setArcHeight(CREATE_BTN_ARC);
        createMorph.setClip(clip);
        createClip = clip;

        createAccentFill.setOpacity(1);
        createPlusWhite.setOpacity(1);
        createPlusMuted.setOpacity(0);
        createPlusBox.setRotate(0);
        btnCreateMenu.setOpacity(0);

        List<Node> body = new ArrayList<>(createBox.getChildren());
        Node header = body.isEmpty() ? null : body.remove(0);
        if (lblCreateTitle != null) lblCreateTitle.setOpacity(0);
        for (Node n : body) n.setOpacity(0);

        Interpolator ease = edu.linkup.utils.Motion.EMPHASIZED;
        Timeline open = new Timeline(
                new KeyFrame(Duration.millis(90),
                        new KeyValue(createAccentFill.opacityProperty(), 1.0)),
                new KeyFrame(edu.linkup.utils.Motion.ui(330),
                        new KeyValue(createAccentFill.opacityProperty(), 0.0, edu.linkup.utils.Motion.EASE_OUT),
                        new KeyValue(createPlusWhite.opacityProperty(), 0.0, edu.linkup.utils.Motion.EASE_OUT),
                        new KeyValue(createPlusMuted.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_OUT)),
                new KeyFrame(edu.linkup.utils.Motion.ui(400),
                        new KeyValue(createPlusBox.rotateProperty(), 135, SETTINGS_SPRING)),
                new KeyFrame(edu.linkup.utils.Motion.ui(440),
                        new KeyValue(clip.xProperty(), 0, ease),
                        new KeyValue(clip.yProperty(), 0, ease),
                        new KeyValue(clip.widthProperty(), fullW, SETTINGS_SPRING),
                        new KeyValue(clip.heightProperty(), fullH, SETTINGS_SPRING),
                        new KeyValue(clip.arcWidthProperty(), 40, ease),
                        new KeyValue(clip.arcHeightProperty(), 40, ease))
        );
        open.setOnFinished(e -> createMorph.setClip(null));
        createAnim = open;
        open.play();

        if (lblCreateTitle != null) {
            FadeTransition t = new FadeTransition(edu.linkup.utils.Motion.T_BASE, lblCreateTitle);
            t.setDelay(Duration.millis(200));
            t.setToValue(1);
            t.play();
        }
        int i = 0;
        for (Node n : body) {
            n.setTranslateY(8);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            f.setToValue(1);
            TranslateTransition s = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
            s.setToY(0);
            s.setInterpolator(SETTINGS_SPRING);
            ParallelTransition p = new ParallelTransition(f, s);
            p.setDelay(Duration.millis(200 + 40 * i++));
            p.play();
        }
        if (header != null) header.setOpacity(1);
    }

    @FXML
    protected void closeCreateMenu() {
        if (!isCreateOpen || createOverlay == null) return;
        isCreateOpen = false;
        if (createAnim != null) createAnim.stop();

        javafx.geometry.Bounds target = createMorph.sceneToLocal(btnCreateMenu.localToScene(btnCreateMenu.getLayoutBounds()));
        Rectangle clip = createClip;
        if (createMorph.getClip() == null || clip == null) {
            clip = new Rectangle(0, 0, createMorph.getLayoutBounds().getWidth(), createMorph.getLayoutBounds().getHeight());
            clip.setArcWidth(40);
            clip.setArcHeight(40);
            createMorph.setClip(clip);
            createClip = clip;
        }

        List<Node> body = new ArrayList<>(createBox.getChildren());
        if (!body.isEmpty()) body.remove(0);
        for (Node n : body) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
            f.setToValue(0);
            f.play();
        }
        if (lblCreateTitle != null) {
            FadeTransition t = new FadeTransition(edu.linkup.utils.Motion.T_FAST, lblCreateTitle);
            t.setToValue(0);
            t.play();
        }

        Interpolator easeIn = edu.linkup.utils.Motion.EASE_IN_OUT;
        Timeline close = new Timeline(
                new KeyFrame(Duration.millis(120),
                        new KeyValue(createAccentFill.opacityProperty(), createAccentFill.getOpacity())),
                new KeyFrame(edu.linkup.utils.Motion.ui(300),
                        new KeyValue(clip.xProperty(), target.getMinX(), easeIn),
                        new KeyValue(clip.yProperty(), target.getMinY(), easeIn),
                        new KeyValue(clip.widthProperty(), target.getWidth(), easeIn),
                        new KeyValue(clip.heightProperty(), target.getHeight(), easeIn),
                        new KeyValue(clip.arcWidthProperty(), CREATE_BTN_ARC, easeIn),
                        new KeyValue(clip.arcHeightProperty(), CREATE_BTN_ARC, easeIn),
                        new KeyValue(createAccentFill.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN),
                        new KeyValue(createPlusWhite.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN),
                        new KeyValue(createPlusMuted.opacityProperty(), 0.0, edu.linkup.utils.Motion.EASE_IN),
                        new KeyValue(createPlusBox.rotateProperty(), 0, easeIn))
        );
        close.setOnFinished(e -> {
            btnCreateMenu.setOpacity(1);
            createOverlay.setVisible(false);
            createMorph.setClip(null);
            createClip = null;
        });
        createAnim = close;
        close.play();
    }

    /** "Знайти канал" — фокус у пошук сайдбару. */
    @FXML
    protected void onFindChannel() {
        closeCreateMenu();
        if (searchField == null) return;
        searchField.requestFocus();
        if (searchField.getText() == null || searchField.getText().isBlank()) {
            searchField.setText("@");
            searchField.positionCaret(1);
        }
        showToast(tr("channel.find_hint", "Введіть назву або @адресу каналу"));
    }

    // ───────────────────────── шапка та поле вводу для груп/каналів ─────────────────────────

    private void refreshChatHeaderStatus(edu.linkup.model.ChatHead chat) {
        if (chatHeaderStatus == null || chat == null || !(chat.isGroup() || chat.isChannel())) return;
        chatHeaderStatus.getStyleClass().removeAll("status-online", "status-offline");
        chatHeaderStatus.setText(membersText(chat));
        if (!chat.isGroup()) return;
        final String chatId = chat.getChatId();
        new Thread(() -> {
            List<User> people = supabaseService.getChatParticipants(chatId);
            List<String> emails = new ArrayList<>();
            for (User u : people) if (u.getEmail() != null && (currentUser == null || !u.getEmail().equals(currentUser.getEmail()))) emails.add(u.getEmail());
            Map<String, Boolean> st = emails.isEmpty() ? new HashMap<>() : supabaseService.getOnlineStatuses(emails);
            long online = st.values().stream().filter(Boolean.TRUE::equals).count();
            Platform.runLater(() -> {
                if (currentChatHead == null || !chatId.equals(currentChatHead.getChatId())) return;
                if (!people.isEmpty()) chat.setMembersCount(people.size());
                String text = membersText(chat);
                if (online > 0) text += ", " + online + " " + tr("chat_info.online_count", "онлайн");
                chatHeaderStatus.setText(text);
            });
        }, "group-status").start();
    }

    /** У каналі писати можуть лише власник і адміни — для інших поле вводу стає підказкою. */
    private void applyChannelInputMode(edu.linkup.model.ChatHead chat) {
        if (chat == null || !chat.isChannel() || chat.canManage()) return;
        inputField.setDisable(true);
        inputField.clear();
        inputField.setPromptText(tr("channel.readonly", "Публікувати в каналі можуть лише адміністратори"));
        if (attachBtn != null) { attachBtn.setVisible(false); attachBtn.setManaged(false); }
        if (inputField.getParent() instanceof HBox capsule) {
            for (Node child : capsule.getChildren()) {
                if (child != inputField) { child.setVisible(false); child.setManaged(false); }
            }
        }
    }

    // ───────────────────────── пошук каналів ─────────────────────────

    private HBox createChannelSearchItem(edu.linkup.model.ChatHead ch) {
        HBox item = new HBox(12);
        item.setAlignment(Pos.CENTER_LEFT);
        item.setPadding(new Insets(10));
        item.getStyleClass().addAll("chat-item", "channel-search-item");

        Squircle avatar = new Squircle(22);
        applyChatAvatar(avatar, ch);

        SVGPath typeIcon = new SVGPath();
        typeIcon.setContent(ICON_TYPE_CHANNEL);
        typeIcon.getStyleClass().add("chat-type-icon");
        typeIcon.setScaleX(0.6);
        typeIcon.setScaleY(0.6);
        Label name = new Label(ch.getName());
        name.getStyleClass().add("chat-item-name");
        HBox nameBox = new HBox(3, typeIcon, name);
        nameBox.setAlignment(Pos.CENTER_LEFT);

        String sub = (ch.getHandle() != null ? "@" + ch.getHandle() + " · " : "") + membersText(ch);
        Label subLbl = new Label(sub);
        subLbl.getStyleClass().add("chat-item-message");
        VBox info = new VBox(3, nameBox, subLbl);
        HBox.setHgrow(info, Priority.ALWAYS);
        info.setMinWidth(0);

        Button join = new Button(tr("channel.join", "Приєднатися"));
        join.getStyleClass().add("channel-join-btn");
        join.setOnAction(e -> {
            join.setDisable(true);
            join.setText("…");
            new Thread(() -> {
                boolean ok = supabaseService.joinChannel(ch.getChatId());
                Platform.runLater(() -> {
                    if (ok) {
                        if (searchField != null) searchField.clear();
                        showToast(tr("channel.joined", "Ви підписались на канал"));
                        openChatById(ch.getChatId());
                    } else {
                        join.setDisable(false);
                        join.setText(tr("channel.join", "Приєднатися"));
                        showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз."));
                    }
                });
            }, "join-channel").start();
        });

        item.getChildren().addAll(avatar, info, join);
        return item;
    }

    // ───────────────────────── картка групи / каналу (поп-ап з шапки) ─────────────────────────

    private void buildGroupPeek(edu.linkup.model.ChatHead chat) {
        profilePeekBox.getChildren().clear();

        StackPane hero = buildPeekHero(null, null, chat.getAvatarUrl(), chat.getName(), null, false);
        // Заглушка з ініціалами чату замість кольору аури
        if (peekHeroAvatar != null && (chat.getAvatarUrl() == null || chat.getAvatarUrl().isBlank())) {
            for (Node n : peekHeroAvatar.getChildren()) {
                if (n instanceof Squircle c && c.getRadius() == PEEK_AVA && c.getFill() == Color.TRANSPARENT) {
                    c.setFill(initialsPattern(chat.getChatId(), chat.getName()));
                }
            }
        }
        profilePeekBox.getChildren().add(hero);

        boolean channel = chat.isChannel();
        VBox ident = new VBox(4);
        ident.setAlignment(Pos.CENTER);
        ident.setPadding(new Insets(4, 18, 6, 18));
        Label nameLbl = new Label(chat.getName());
        nameLbl.getStyleClass().add("peek-name");
        nameLbl.setWrapText(true);
        nameLbl.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        HBox metaRow = new HBox(6);
        metaRow.setAlignment(Pos.CENTER);
        Label kind = new Label((channel ? tr("chat_info.channel", "Канал") : tr("chat_info.group", "Група")) + " · " + membersText(chat));
        kind.getStyleClass().add("peek-status");
        metaRow.getChildren().add(kind);
        if (!"member".equals(chat.getMyRole())) {
            metaRow.getChildren().add(roleBadge(chat.getMyRole()));
        }
        ident.getChildren().addAll(nameLbl, metaRow);
        profilePeekBox.getChildren().add(ident);

        // Опис і @адреса
        boolean hasDesc = chat.getDescription() != null && !chat.getDescription().isBlank();
        boolean hasHandle = channel && chat.getHandle() != null && !chat.getHandle().isBlank();
        if (hasDesc || hasHandle) {
            VBox about = peekSection(tr("chat_info.about", "Про чат"));
            if (hasDesc) {
                Label d = new Label(chat.getDescription().strip());
                d.getStyleClass().add("peek-about");
                d.setWrapText(true);
                d.setMinHeight(Region.USE_PREF_SIZE);
                about.getChildren().add(d);
            }
            if (hasHandle) {
                about.getChildren().add(peekInfoRow(
                        "M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10h5v-2h-5c-4.34 0-8-3.66-8-8s3.66-8 8-8 8 3.66 8 8v1.43c0 .79-.71 1.57-1.5 1.57s-1.5-.78-1.5-1.57V12c0-2.76-2.24-5-5-5s-5 2.24-5 5 2.24 5 5 5c1.38 0 2.64-.56 3.54-1.47.65.89 1.77 1.47 2.96 1.47 1.97 0 3.5-1.6 3.5-3.57V12c0-5.52-4.48-10-10-10zm0 13c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3z",
                        "@" + chat.getHandle(),
                        chat.isPublic() ? tr("chat_info.public_link", "Публічна адреса") : tr("chat_info.private_link", "Адреса (приватний канал)"),
                        "@" + chat.getHandle()));
            }
            profilePeekBox.getChildren().add(about);
        }

        // Учасники
        VBox members = peekSection(channel ? tr("chat_info.subscribers", "Підписники") : tr("chat_info.members", "Учасники"));
        VBox list = new VBox(2);
        int guess = Math.max(1, Math.min(3, chat.getMembersCount() > 0 ? chat.getMembersCount() : 3));
        list.getChildren().addAll(edu.linkup.utils.Skeleton.list(guess, 17).getChildren());

        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().addAll("chat-scroll", "news-scroll");
        scroll.setPrefViewportHeight(guess * 48);
        members.getChildren().add(scroll);
        profilePeekBox.getChildren().add(members);

        // Дії
        HBox actions = new HBox(8);
        actions.setPadding(new Insets(6, 14, 14, 14));
        final List<String> memberIds = new ArrayList<>();
        boolean canAdd = chat.isGroup() || chat.canManage();
        if (canAdd) {
            actions.getChildren().add(peekAction(
                    "M24 12.75A0.75 0.75 0 0 1 23.25 13.5L21.75 13.5L21.75 15A0.75 0.75 0 0 1 20.25 15L20.25 13.5L18.75 13.5A0.75 0.75 0 0 1 18.75 12L20.25 12L20.25 10.5A0.75 0.75 0 0 1 21.75 10.5L21.75 12L23.25 12A0.75 0.75 0 0 1 24 12.75ZM18.57 18.27A0.75 0.75 0 0 1 17.43 19.23C15.54 16.99 12.95 15.75 10.12 15.75S4.71 16.99 2.82 19.23A0.75 0.75 0 0 1 1.68 18.27C3.08 16.6 4.82 15.42 6.75 14.78A6.38 6.38 0 1 1 13.5 14.78C15.43 15.42 17.17 16.6 18.57 18.27ZM10.12 14.25A4.88 4.88 0 1 0 5.25 9.38A4.88 4.88 0 0 0 10.12 14.25Z",
                    tr("chat_info.add", "Додати"), "peek-action-primary",
                    () -> openCreateChat(CreateChatController.Mode.ADD_MEMBERS, chat, new ArrayList<>(memberIds))));
        }
        actions.getChildren().add(peekAction(
                "M21.53 20.47L16.84 15.78A8.26 8.26 0 1 0 15.78 16.84L20.47 21.53A0.75 0.75 0 0 0 21.53 20.47ZM3.75 10.5A6.75 6.75 0 1 1 10.5 17.25A6.76 6.76 0 0 1 3.75 10.5Z",
                tr("user_profile.action_search", "Пошук"), canAdd ? "peek-action-warn" : "peek-action-primary",
                () -> { closeProfilePeek(); toggleHeaderSearch(); }));
        Button leave = peekAction(
                "M11.25 20.25A0.75 0.75 0 0 1 10.5 21L4.5 21A0.75 0.75 0 0 1 3.75 20.25L3.75 3.75A0.75 0.75 0 0 1 4.5 3L10.5 3A0.75 0.75 0 0 1 10.5 4.5L5.25 4.5L5.25 19.5L10.5 19.5A0.75 0.75 0 0 1 11.25 20.25ZM21.53 11.47L17.78 7.72A0.75 0.75 0 0 0 16.72 8.78L19.19 11.25L10.5 11.25A0.75 0.75 0 0 0 10.5 12.75L19.19 12.75L16.72 15.22A0.75 0.75 0 0 0 17.78 16.28L21.53 12.53A0.75 0.75 0 0 0 21.53 11.47Z",
                tr("chat_info.leave", "Покинути"), "peek-action-danger", () -> { });
        final boolean[] armed = {false};
        leave.setOnAction(e -> {
            if (!armed[0]) {
                armed[0] = true;
                leave.setText(tr("chat_info.leave_confirm", "Точно?"));
                PauseTransition reset = new PauseTransition(Duration.seconds(3));
                reset.setOnFinished(ev -> { armed[0] = false; leave.setText(tr("chat_info.leave", "Покинути")); });
                reset.play();
                return;
            }
            closeProfilePeek();
            leaveChatAndClose(chat);
        });
        actions.getChildren().add(leave);
        for (Node n : actions.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);
        profilePeekBox.getChildren().add(actions);

        final long session = ++peekSession;
        Thread t = new Thread(() -> {
            List<User> people;
            try { people = supabaseService.getChatParticipants(chat.getChatId()); } catch (Exception e) { people = new ArrayList<>(); }
            Map<String, Boolean> statuses = new HashMap<>();
            try {
                List<String> emails = new ArrayList<>();
                for (User u : people) if (u.getEmail() != null) emails.add(u.getEmail());
                if (!emails.isEmpty()) statuses = supabaseService.getOnlineStatuses(emails);
            } catch (Exception ignored) { }
            final List<User> res = people;
            final Map<String, Boolean> st = statuses;
            Platform.runLater(() -> {
                if (!isPeekOpen || session != peekSession) return;
                memberIds.clear();
                for (User u : res) if (u.getId() != null) memberIds.add(u.getId());
                if (!res.isEmpty()) chat.setMembersCount(res.size());

                long onlineCount = res.stream().filter(u -> Boolean.TRUE.equals(st.get(u.getEmail()))).count();
                kind.setText((channel ? tr("chat_info.channel", "Канал") : tr("chat_info.group", "Група")) + " · " + membersText(chat)
                        + (onlineCount > 0 ? " · " + onlineCount + " " + tr("chat_info.online_count", "онлайн") : ""));

                // Власник → адміни → онлайн → решта
                res.sort(Comparator.<User>comparingInt(u -> roleRank(u.getChatRole()))
                        .thenComparing(u -> !Boolean.TRUE.equals(st.get(u.getEmail()))));
                List<Node> skel = new ArrayList<>(list.getChildren());
                for (Node n : skel) {
                    FadeTransition fo = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
                    fo.setToValue(0);
                    fo.setOnFinished(ev -> list.getChildren().remove(n));
                    fo.play();
                }
                for (User u : res) list.getChildren().add(peekMemberRow(u, Boolean.TRUE.equals(st.get(u.getEmail())), chat));

                list.applyCss();
                list.layout();
                double w = scroll.getViewportBounds().getWidth() > 0 ? scroll.getViewportBounds().getWidth() : PEEK_W - 28;
                double target = 0;
                for (Node n : list.getChildren()) if (!skel.contains(n)) target += n.prefHeight(w) + 2;
                target = Math.min(360, Math.max(target, 40));
                new Timeline(new KeyFrame(edu.linkup.utils.Motion.ui(300),
                        new KeyValue(scroll.prefViewportHeightProperty(), target, edu.linkup.utils.Motion.EASE_OUT))).play();
                List<Node> real = new ArrayList<>(list.getChildren());
                real.removeAll(skel);
                for (Node n : real) n.setOpacity(0);
                PauseTransition wait = new PauseTransition(Duration.millis(120));
                wait.setOnFinished(ev -> cascadeIn(real, 0));
                wait.play();
            });
        }, "peek-members");
        t.setDaemon(true);
        t.start();
    }

    private static int roleRank(String role) {
        if ("owner".equals(role)) return 0;
        if ("admin".equals(role)) return 1;
        return 2;
    }

    private Label roleBadge(String role) {
        Label b = new Label("owner".equals(role) ? tr("chat_info.role_owner", "власник") : tr("chat_info.role_admin", "адмін"));
        b.getStyleClass().addAll("peek-role-badge", "owner".equals(role) ? "peek-role-owner" : "peek-role-admin");
        return b;
    }

    private HBox peekMemberRow(User u, boolean online, edu.linkup.model.ChatHead chat) {
        String memberName = u.getFullName() != null && !u.getFullName().isBlank() ? u.getFullName() : u.getEmail();
        Squircle ava = new Squircle(17);
        ava.setFill(initialsPattern(u.getId() != null ? u.getId() : memberName, memberName));
        if (u.getAvatarUrl() != null && !u.getAvatarUrl().isBlank()) loadAvatarAsync(u.getAvatarUrl(), ava);
        StackPane avaBox = new StackPane(ava);
        if (online) {
            Circle dot = new Circle(4.5);
            dot.getStyleClass().add("peek-online-dot");
            StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
            avaBox.getChildren().add(dot);
        }
        avaBox.setMinSize(34, 34);
        avaBox.setMaxSize(34, 34);

        boolean isMe = currentUser != null && u.getId() != null && u.getId().equals(currentUser.getId());
        Label nameLbl = new Label(isMe ? memberName + " (" + tr("chat_info.you", "ви") + ")" : memberName);
        nameLbl.getStyleClass().add("peek-member-name");
        nameLbl.setMinWidth(0);
        HBox nameRow = new HBox(6, nameLbl);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        String role = u.getChatRole();
        if ("owner".equals(role) || "admin".equals(role)) nameRow.getChildren().add(roleBadge(role));

        Label sub = new Label(u.getLinkTag() != null && !u.getLinkTag().isBlank() ? "~" + u.getLinkTag()
                : (online ? tr("user_profile.status_online", "У мережі") : tr("user_profile.status_offline", "Не в мережі")));
        sub.getStyleClass().add("peek-member-sub");
        if (u.getLinkTag() != null && u.getAuraColor() != null) {
            String c = safeColor(u.getAuraColor(), null);
            if (c != null) sub.setStyle("-fx-text-fill: " + c + ";");
        }
        VBox texts = new VBox(1, nameRow, sub);
        HBox.setHgrow(texts, Priority.ALWAYS);
        texts.setMinWidth(0);

        HBox row = new HBox(10, avaBox, texts);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("peek-member-row");
        if (!isMe) {
            SVGPath chevron = new SVGPath();
            chevron.setContent("M17.03 12.53L9.53 20.03A0.75 0.75 0 0 1 8.47 18.97L15.44 12L8.47 5.03A0.75 0.75 0 0 1 9.53 3.97L17.03 11.47A0.75 0.75 0 0 1 17.03 12.53Z");
            chevron.getStyleClass().add("peek-chevron");
            row.getChildren().add(chevron);
            row.setOnMouseClicked(e -> {
                if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
                buildUserPeek(u, null, online, true);
                hookPeekBack(chat);
                cascadeIn(profilePeekBox.getChildren(), 0);
            });
            attachMemberMenu(row, u, chat);
        }
        return row;
    }

    /** Права кнопка по учаснику: керування роллю та видалення (для власника/адмінів). */
    private void attachMemberMenu(HBox row, User u, edu.linkup.model.ChatHead chat) {
        if (!chat.canManage() || "owner".equals(u.getChatRole())) return;
        boolean iAmOwner = "owner".equals(chat.getMyRole());
        if ("admin".equals(u.getChatRole()) && !iAmOwner) return;

        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
        menu.getStyleClass().add("context-menu");
        if (iAmOwner) {
            boolean isAdmin = "admin".equals(u.getChatRole());
            javafx.scene.control.MenuItem roleItem = new javafx.scene.control.MenuItem(isAdmin
                    ? tr("chat_info.revoke_admin", "Зняти права адміна")
                    : tr("chat_info.make_admin", "Зробити адміном"));
            roleItem.setOnAction(e -> new Thread(() -> {
                boolean ok = supabaseService.setChatRole(chat.getChatId(), u.getId(), isAdmin ? "member" : "admin");
                Platform.runLater(() -> {
                    showToast(ok ? tr("chat_info.role_changed", "Роль змінено") : tr("chat_info.no_rights", "Недостатньо прав"));
                    if (ok && isPeekOpen) { buildGroupPeek(chat); cascadeIn(profilePeekBox.getChildren(), 0); }
                });
            }).start());
            menu.getItems().add(roleItem);
        }
        javafx.scene.control.MenuItem remove = new javafx.scene.control.MenuItem(chat.isChannel()
                ? tr("chat_info.remove_subscriber", "Видалити з каналу")
                : tr("chat_info.remove_member", "Видалити з групи"));
        remove.getStyleClass().add("delete-menu-item");
        remove.setOnAction(e -> new Thread(() -> {
            boolean ok = supabaseService.removeChatMember(chat.getChatId(), u.getId());
            Platform.runLater(() -> {
                if (!ok) { showToast(tr("chat_info.no_rights", "Недостатньо прав")); return; }
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, row);
                f.setToValue(0);
                f.setOnFinished(ev -> {
                    if (row.getParent() instanceof VBox p) p.getChildren().remove(row);
                    chat.setMembersCount(Math.max(1, chat.getMembersCount() - 1));
                    refreshChatHeaderStatus(chat);
                });
                f.play();
            });
        }).start());
        menu.getItems().add(remove);
        row.setOnContextMenuRequested(e -> menu.show(row, e.getScreenX(), e.getScreenY()));
    }

    private void leaveChatAndClose(edu.linkup.model.ChatHead chat) {
        new Thread(() -> {
            boolean ok = supabaseService.leaveChat(chat.getChatId());
            Platform.runLater(() -> {
                if (!ok) { showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.")); return; }
                showToast(chat.isChannel() ? tr("channel.left", "Ви відписались від каналу") : tr("chat_info.left", "Ви вийшли з групи"));
                if (currentChatHead != null && chat.getChatId().equals(currentChatHead.getChatId())) {
                    keepPolling = false;
                    currentChatHead = null;
                    chatContainer.setVisible(false);
                    chatInputPanel.setVisible(false);
                    placeholderContainer.setVisible(true);
                    setupPlaceholderAnimations();
                }
                HBox node = findChatItemNode(chat.getChatId());
                if (node != null) {
                    FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, node);
                    f.setToValue(0);
                    f.setOnFinished(e -> { chatListContainer.getChildren().remove(node); loadSidebarContent(); });
                    f.play();
                } else loadSidebarContent();
            });
        }, "leave-chat").start();
    }

    public void setStage(Stage stage) {
        if (stage.getStyle() == StageStyle.UNDECORATED) {
            Runnable attach = () -> {
                if (nativeMode) return;
                nativeMode = edu.linkup.utils.NativeWindow.attach(stage, this::isTitleBarCaption);
                if (!nativeMode) {
                    edu.linkup.utils.EdgeResize.install(stage, () -> isMaximized || windowAnimating);
                    return;
                }
                if (rootStack != null) rootStack.setClip(null);
                Runnable sync = () -> {
                    boolean m = edu.linkup.utils.NativeWindow.isMaximized(stage);
                    if (m == isMaximized) return;
                    isMaximized = m;
                    if (iconMaximize != null) iconMaximize.setContent(m ? ICON_WIN_RESTORE : ICON_WIN_MAXIMIZE);
                };
                stage.maximizedProperty().addListener((o, a, b) -> Platform.runLater(sync));
                stage.widthProperty().addListener((o, a, b) -> Platform.runLater(sync));
                stage.heightProperty().addListener((o, a, b) -> Platform.runLater(sync));
            };
            if (stage.isShowing()) Platform.runLater(attach);
            else stage.showingProperty().addListener(new javafx.beans.value.ChangeListener<>() {
                @Override public void changed(javafx.beans.value.ObservableValue<? extends Boolean> o, Boolean a, Boolean b) {
                    if (b) { stage.showingProperty().removeListener(this); Platform.runLater(attach); }
                }
            });
        }
        // Активність вікна: від неї залежать частота опитування і фонові анімації
        Runnable activity = () -> {
            appWindowActive = stage.isFocused() && !stage.isIconified() && !inTray;
            boolean visible = stage.isShowing() && !stage.isIconified() && !inTray;
            windowVisible = visible;
            if (chatIdleAnimation != null) chatIdleAnimation.setActive(visible && placeholderContainer != null && placeholderContainer.isVisible());
            edu.linkup.utils.AnimGuard.setWindowVisible(visible);
        };
        windowActivity = activity;
        edu.linkup.utils.Tray.install(this::showWindow, this::performShutdown);
        stage.showingProperty().addListener((o, a, b) -> { if (!b) edu.linkup.utils.Tray.remove(); });
        stage.focusedProperty().addListener((o, a, b) -> {
            if (b) new Thread(() -> edu.linkup.utils.ThemeManager.getInstance().syncWithSystem(), "system-theme").start();
            activity.run();
            if (b) edu.linkup.utils.ScreenGuard.capture(stage);
        });
        stage.iconifiedProperty().addListener((o, a, b) -> activity.run());
        stage.showingProperty().addListener((o, a, b) -> activity.run());
        stage.setOnCloseRequest(event -> {
            event.consume();
            if (hideToTray()) return;

            System.out.println("Сlose button clicked. Starting shutdown procedure...");

            isRunning = false;
            keepPolling = false;
            try { saveOpenChatToCache(); } catch (Exception ignored) { }

            new Thread(() -> {
                edu.linkup.utils.LocalCache.flush(1500);
                try { edu.linkup.call.CallManager.get().shutdown(); } catch (Throwable ignored) {}
                if (currentUser != null) {
                    try {
                        supabaseService.setUserOffline(currentUser.getEmail());
                    } catch (Exception e) {
                        e.printStackTrace();
                    }
                }

                Platform.runLater(() -> {
                    System.out.println("Bye bye");
                    Platform.exit();
                    System.exit(0);
                });
            }).start();
        });
    }

    // інші сервіси і поллінг

    private void startHeartbeat() {
        Thread heartbeatThread = new Thread(() -> {
            while (isRunning) {
                try {
                    if (currentUser != null && !inTray) {
                        supabaseService.sendHeartbeat(currentUser.getEmail());
                    }
                    Thread.sleep(20000); // 20 с (сервер вважає онлайн 45 с після останнього сигналу)
                } catch (InterruptedException e) {
                    break; // Зупинка потоку при виході
                } catch (Exception e) {
                    // Спрацює ТІЛЬКИ якщо немає інтернету або сервер впав
                    Platform.runLater(() -> showToast(tr("net.offline_mode", "Автономний режим: зв'язок із сервером втрачено.")));

                    // Пауза перед наступною спробою, щоб не спамити тостами
                    try { Thread.sleep(10000); } catch (InterruptedException ie) { break; }
                }
            }
        });

        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }

    private void startGlobalListener() {
        Thread listenerThread = new Thread(() -> {
            java.util.Set<String> lastKnownChatIds = new java.util.HashSet<>();
            boolean isFirstRun = true;

            while (isRunning) {
                try {
                    // нові чати з'являються рідко; у фоні перевіряємо рідше
                    // Основну роботу робить синхронізація (messages/sync); це — запасна перевірка
                    Thread.sleep(isFirstRun ? 0 : 20000);

                    if (!isRunning || currentUser == null) break;

                    java.util.Set<String> currentChatIds = supabaseService.getActiveChatEmails(currentUser.getId());

                    if (isFirstRun || !currentChatIds.equals(lastKnownChatIds)) {

                        lastKnownChatIds = new java.util.HashSet<>(currentChatIds);
                        isFirstRun = false;

                        Platform.runLater(() -> {
                            loadSidebarContent();
                        });
                    }

                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                } catch (Exception e) {
                    e.printStackTrace();
                    // Сповіщаємо користувача про проблеми з синхронізацією
                    Platform.runLater(() -> showToast(tr("net.sync_paused", "Синхронізацію призупинено: немає мережі.")));

                    // Чекаємо трохи довше перед повторним запитом
                    try { Thread.sleep(5000); } catch (InterruptedException ie) { break; }
                }
            }
        });

        listenerThread.setDaemon(true);
        listenerThread.start();
    }

    private void startMessagePoller() {
        keepPolling = true;

        final String pollingChatId = currentChatHead.getChatId();
        final long mySession = currentPollingSession;

        new Thread(() -> {
            boolean wasOnline = false;
            int tick = 0;

            while (isRunning && keepPolling) {
                try {
                    if (currentChatHead == null || !currentChatHead.getChatId().equals(pollingChatId) ||
                            mySession != currentPollingSession) break;

                    long startTime = System.currentTimeMillis();

                    // Лише хвіст розмови (без учасників): у рази менше трафіку, ніж повний список щоразу
                    List<edu.linkup.model.Message> polled = supabaseService.getRecentMessages(pollingChatId, 40);
                    if (polled == null) { Thread.sleep(3000); continue; }   // мережа — пробуємо пізніше
                    final List<edu.linkup.model.Message> messages = polled;
                    tick++;
                    if (chatHasBots) {
                        List<String> needKb = new ArrayList<>();
                        for (edu.linkup.model.Message pm : messages) {
                            if (pm.getId() != null && !edu.linkup.utils.BotKeyboards.isKnown(pm.getId())
                                    && pm.getSenderId() != null && edu.linkup.utils.BotCommands.cached(pm.getSenderId()) != null) needKb.add(pm.getId());
                        }
                        if (!needKb.isEmpty()) edu.linkup.utils.BotKeyboards.fetch(pollingChatId, needKb, null);
                    }
                    // Кнопки ботів: що змінилось (editMessageReplyMarkup, нові повідомлення з кнопками)
                    if (botKbSince != null && (tick % 2 == 0 || System.currentTimeMillis() < fastPollUntil)
                            && pollingChatId.equals(botKbChatId) && chatHasBots) {
                        edu.linkup.utils.BotKeyboards.Result kr = edu.linkup.utils.BotKeyboards.fetch(pollingChatId, null, botKbSince);
                        if (kr.now() != null) botKbSince = kr.now();
                        if (!kr.changed().isEmpty()) Platform.runLater(() -> {
                            if (currentChatHead != null && pollingChatId.equals(currentChatHead.getChatId())) applyBotKeyboards(kr.changed());
                        });
                    }

                    boolean isTyping = false;
                    boolean isOnline = wasOnline;

                    final User partnerSnap = currentChatPartner;   // інший потік може скинути його при зміні чату
                    if ("private".equals(currentChatHead.getType()) && partnerSnap != null) {
                        String partnerEmail = partnerSnap.getEmail();

                        isTyping = supabaseService.isUserTyping(partnerEmail, currentUser.getEmail());
                        // онлайн — із загальної синхронізації; окремий запит лише якщо її ще не було
                        Boolean synced = partnerSnap.getId() != null ? presenceById.get(partnerSnap.getId()) : null;
                        if (synced != null) isOnline = synced;
                        else if (tick % 3 == 1) isOnline = supabaseService.isUserOnline(partnerEmail);

                        boolean hasUnread = windowVisible && messages.stream()
                                .anyMatch(m -> m.getSenderEmail() != null &&
                                        m.getSenderEmail().equals(partnerEmail) &&
                                        !m.isRead());

                        if (hasUnread) {
                            supabaseService.markMessagesAsRead(pollingChatId, currentUser.getId());
                        }
                    } else if (currentUser.getId() != null) {
                        // Група/канал: прочитане позначаємо лише коли прийшло нове чуже повідомлення
                        String lastForeign = null;
                        for (edu.linkup.model.Message m : messages) {
                            if (m.getSenderId() != null && !m.getSenderId().equals(currentUser.getId())) lastForeign = m.getId();
                        }
                        if (windowVisible && lastForeign != null && !lastForeign.equals(lastGroupReadMessageId)) {
                            lastGroupReadMessageId = lastForeign;
                            supabaseService.markMessagesAsRead(pollingChatId, currentUser.getId());
                        }
                    }

                    boolean finalWasOnline = wasOnline;
                    boolean finalIsOnline = isOnline;
                    boolean finalIsTyping = isTyping;

                    Platform.runLater(() -> {
                        if (currentChatHead == null || !currentChatHead.getChatId().equals(pollingChatId) ||
                                mySession != currentPollingSession) return;

                        // Час власних повідомлень — серверний (локальний ставиться в момент відповіді сервера,
                        // тож швидка відповідь бота інакше опинялась би ВИЩЕ мого повідомлення)
                        for (edu.linkup.model.Message serverMsg : messages) {
                            edu.linkup.model.Message localMsg = serverMsg.getId() == null ? null : loadedMessagesMap.get(serverMsg.getId());
                            if (localMsg != null && serverMsg.getTimestamp() != null && !serverMsg.getTimestamp().equals(localMsg.getTimestamp())) {
                                localMsg.setTimestamp(serverMsg.getTimestamp());
                                for (Node n : messagesContainer.getChildren()) {
                                    if (n.getUserData() instanceof edu.linkup.model.Message um && serverMsg.getId().equals(um.getId()) && um != localMsg) {
                                        um.setTimestamp(serverMsg.getTimestamp());
                                    }
                                }
                            }
                        }
                        removeMessagesDeletedOnServer(messages);

                        // Нові = ті, яких ще немає на екрані (за id, а не за кількістю — хвіст має фіксовану довжину)
                        List<edu.linkup.model.Message> fresh = new ArrayList<>();
                        for (edu.linkup.model.Message m : messages) {
                            if (m.getId() == null || loadedMessagesMap.containsKey(m.getId()) || recentlyDeletedIds.contains(m.getId())) continue;
                            // власне повідомлення, на яке ще не прийшла відповідь сервера, — вже на екрані
                            if (isMessageFromMe(m) && pendingOutgoing.contains(m.getContent())) continue;
                            fresh.add(m);
                        }
                        if (!fresh.isEmpty()) {
                            if (typingBubbleNode != null) {
                                messagesContainer.getChildren().remove(typingBubbleNode);
                                typingBubbleNode = null;
                            }

                            for (edu.linkup.model.Message msg : fresh) {
                                {
                                    // Додаємо нове повідомлення з поллінгу в карту
                                    loadedMessagesMap.put(msg.getId(), msg);
                                    boolean fromMe = isMessageFromMe(msg);

                                    // 🔥 ГОЛОВНИЙ ФІКС: додаємо 'true' як другий параметр!
                                    insertMessageInChronologicalOrder(msg, true);
                                    // Згадали мене, а я не внизу чату — у кнопку «~»
                                    if (messagesScroll != null && messagesScroll.getVvalue() < 0.97) notePendingMention(msg);

                                    // Показуємо тост-сповіщення, якщо чат згорнутий або фокус не на ньому
                                    if (!fromMe && !isChatCurrentlyFocused() && (!isChatMuted(msg.getChatId()) || msg.isMentionsMe())) {
                                        String senderName = (currentChatPartner != null && currentChatPartner.getFirstName() != null)
                                                ? currentChatPartner.getFirstName()
                                                : (msg.getSenderEmail() != null ? msg.getSenderEmail() : tr("common.new_contact", "Новий контакт"));

                                        String preview = edu.linkup.utils.SecretVault.isSecret(msg.getChatId())
                                                ? "🔒 " + tr("secret.notify", "Нове секретне повідомлення")
                                                : buildNotificationPreview(msg.getContent());

                                        NotificationManager.getInstance()
                                                .showNotification(senderName, preview, msg.getChatId(), true, true);
                                    }
                                }
                            }

                            displayedMessageCount += fresh.size();
                        }

                        // Також перевіряємо, чи не було якесь із поточних повідомлень відредаговане іншим юзером
                        for (edu.linkup.model.Message serverMsg : messages) {
                            if (loadedMessagesMap.containsKey(serverMsg.getId())) {
                                edu.linkup.model.Message localMsg = loadedMessagesMap.get(serverMsg.getId());

                                syncReactionsFromServer(serverMsg);

                                // Настав час капсули: сервер віддає вже її текст
                                if (edu.linkup.utils.ServiceContent.capsuleOpened(localMsg.getContent(), serverMsg.getContent())) {
                                    localMsg.setContent(serverMsg.getContent());
                                    updateMessageNodeTextOnScreen(serverMsg);
                                }

                                // Якщо на сервері маркер редагування є, а локально ми про це ще не знали
                                if (serverMsg.isEdited() && (!localMsg.isEdited()
                                        || (serverMsg.getContent() != null && !serverMsg.getContent().equals(localMsg.getContent())))) {
                                    localMsg.setContent(serverMsg.getContent());
                                    localMsg.setEdited(true);

                                    // Точково перемальовуємо лише це одне повідомлення на екрані в реальному часі
                                    updateMessageNodeTextOnScreen(serverMsg);
                                }
                            }
                        }

                        updateReadStatusIcons(messages);
                        if (currentChatHead != null && currentChatHead.isSecret()) syncSecretExpiry(messages);
                        updateTypingBubble(finalIsTyping);

                        if ("private".equals(currentChatHead.getType()) && finalIsOnline != finalWasOnline) {
                            animateStatusChange(finalIsOnline);
                        }
                    });

                    wasOnline = isOnline;

                    long processTime = System.currentTimeMillis() - startTime;
                    // Вікно у фоні/згорнуте — опитуємо рідше (сповіщення все одно прийдуть через глобальний поллер)
                    int delay = System.currentTimeMillis() < fastPollUntil ? 300 : isAppWindowActive() ? pollingDelay : 5000;
                    Thread.sleep(Math.max(200, delay - processTime));

                } catch (InterruptedException e) {
                    break;
                }
            }
        }).start();
    }

    /** Вікно застосунку зараз на передньому плані (не згорнуте і у фокусі). */
    private volatile boolean appWindowActive = true;

    private boolean isAppWindowActive() { return appWindowActive; }

    private boolean isChatCurrentlyFocused() {
        if (rootStack == null || rootStack.getScene() == null) return false;

        javafx.stage.Window window = rootStack.getScene().getWindow();
        if (window == null) return false;

        // Stage.isFocused() — true якщо вікно зараз активне (юзер в ньому)
        // Додатково можна перевірити що чат взагалі відкритий (не placeholder)
        boolean windowFocused = window instanceof javafx.stage.Stage
                && ((javafx.stage.Stage) window).isFocused();

        boolean chatIsOpen = chatContainer != null && chatContainer.isVisible();

        return windowFocused && chatIsOpen;
    }

    private String buildNotificationPreview(String content) {
        if (content == null || content.isEmpty()) return tr("notify.new_message", "Нове повідомлення");

        String service = edu.linkup.utils.ServiceContent.preview(content);
        if (service != null) return service.length() > 60 ? service.substring(0, 57) + "..." : service;
        if (content.startsWith("CONTACT:"))       return "👤 " + tr("chatmenu.contact", "Контакт");
        if (content.startsWith("CALL:"))          return callPreview(content, false);
        if (content.startsWith("SECRET_TTL:"))    return "⏱ " + secretTtlNotice(content);
        if (content.equals(edu.linkup.utils.SecretVault.LOCKED)) return "🔒 " + tr("secret.preview", "Секретне повідомлення");
        if (content.startsWith("STICKER:"))       return "🎉 " + tr("notify.sent_sticker", "Надіслав стікер");
        edu.linkup.utils.MediaContent media = edu.linkup.utils.MediaContent.parse(content);
        if (media != null && media.hasCaption())  return media.captionPreview();
        if (content.startsWith("IMAGE:"))         return tr("preview.image", "📷 Фото");
        if (content.startsWith("WEBP:"))          return tr("preview.image", "📷 Фото");
        if (content.startsWith("VIDEO:"))         return tr("preview.video", "🎥 Відео");
        if (content.startsWith("AUDIO:"))         return tr("preview.audio", "🎵 Аудіо");
        if (content.startsWith("VOICE:"))         return "🎤 " + tr("voice.title", "Голосове повідомлення");
        if (content.startsWith("FILE:")) {
            // витягуємо ім'я файлу після "|"
            String[] parts = content.substring(5).split("\\|");
            return "📎 " + (parts.length > 1 ? parts[1] : tr("chat_info.file", "Файл"));
        }

        // Текст — обрізаємо до 60 символів
        return content.length() > 60 ? content.substring(0, 57) + "..." : content;
    }

    // юай індикатори та скелет завантаження

    private void animateListEntrance(List<Node> nodes) {
        chatListContainer.getChildren().clear();

        for (Node node : nodes) {
            node.setOpacity(0);
            node.setTranslateY(12);
            chatListContainer.getChildren().add(node);
        }

        int animatedCount = Math.min(nodes.size(), 6);

        for (int i = 0; i < nodes.size(); i++) {
            Node node = nodes.get(i);

            if (i < animatedCount) {
                FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, node);
                fade.setToValue(1);

                TranslateTransition slide = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, node);
                slide.setToY(0);
                slide.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

                ParallelTransition pt = new ParallelTransition(fade, slide);
                pt.setDelay(Duration.millis(i * 20));
                pt.play();
            } else {
                node.setOpacity(1);
                node.setTranslateY(0);
            }
        }
    }

    private void createTypingAnimation() {
        if (typingIndicatorContainer == null) return;

        typingIndicatorContainer.getChildren().clear();
        typingIndicatorContainer.setSpacing(5);
        typingIndicatorContainer.setAlignment(Pos.CENTER_LEFT);

        for (Animation a : activeAnimations) {
            a.stop();
        }
        activeAnimations.clear();

        for (int i = 0; i < 3; i++) {
            Circle dot = new Circle(4, Color.valueOf("#bd00ff"));
            typingIndicatorContainer.getChildren().add(dot);

            TranslateTransition jump = new TranslateTransition(edu.linkup.utils.Motion.T_LOOP, dot);
            jump.setByY(-5);
            jump.setAutoReverse(true);
            jump.setCycleCount(Animation.INDEFINITE);
            jump.setDelay(Duration.millis(i * 150));
            edu.linkup.utils.AnimGuard.bind(jump, dot, typingIndicatorContainer);
            edu.linkup.utils.Motion.playLoop(jump);

            activeAnimations.add(jump);
        }
    }

    private void animateStatusChange(boolean isOnline) {
        if (chatHeaderStatus == null) return;

        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, chatHeaderStatus);
        fadeOut.setToValue(0);
        fadeOut.setOnFinished(e -> {
            chatHeaderStatus.getStyleClass().removeAll("status-online", "status-offline");
            if (isOnline) {
                chatHeaderStatus.setText(tr("user_profile.status_online", "Онлайн"));
                chatHeaderStatus.getStyleClass().add("status-online");
            } else {
                chatHeaderStatus.setText(tr("user_profile.status_offline", "Офлайн"));
                chatHeaderStatus.getStyleClass().add("status-offline");
            }

            FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, chatHeaderStatus);
            fadeIn.setToValue(1);
            fadeIn.play();

            if (isOnline) {
                ScaleTransition pulse = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, chatHeaderStatus);
                pulse.setFromX(1.0); pulse.setFromY(1.0);
                pulse.setToX(1.1); pulse.setToY(1.1);
                pulse.setAutoReverse(true);
                pulse.setCycleCount(2);
                pulse.play();
            }
        });
        fadeOut.play();
    }

    // Допоміжний метод для динамічного пошуку кнопки відправки
    private Button getSendButton() {
        if (chatInputPanel != null) {
            Node btn = chatInputPanel.lookup(".send-button");
            if (btn instanceof Button) return (Button) btn;
        }
        return null;
    }

    // =========================================================================
    // 🔥 МАГІЯ: IOS / TELEGRAM АНІМАЦІЯ ВІДПРАВКИ (POLISH TRANSITION)
    // =========================================================================
    @FXML
    protected void onSendMessage() {
        if (voiceRec != null) { finishVoiceRecording(); return; }
        if (voiceSending) return;
        String rawText = inputField.getText().trim();
        if (rawText.isEmpty() || currentChatHead == null) return;
        if (!currentChatBots().isEmpty()) fastPollUntil = System.currentTimeMillis() + 8000;   // відповідь бота — без затримки
        followBottom = true;

        edu.linkup.controller.chat.SendMorph.Start words = editingMessage != null ? null
                : edu.linkup.controller.chat.SendMorph.Start.words(inputField, fieldColor());
        inputField.clear();

        ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, inputField);
        pop.setFromX(1.0); pop.setFromY(1.0);
        pop.setToX(0.97); pop.setToY(0.97);
        pop.setAutoReverse(true);
        pop.setCycleCount(2);
        pop.play();

        final int MAX_MSG_LENGTH = 1000;
        java.util.List<String> messageChunks = new java.util.ArrayList<>();

        if (rawText.length() > MAX_MSG_LENGTH) {
            for (int i = 0; i < rawText.length(); i += MAX_MSG_LENGTH) {
                messageChunks.add(rawText.substring(i, Math.min(rawText.length(), i + MAX_MSG_LENGTH)));
            }
        } else {
            messageChunks.add(rawText);
        }

        // ─── РЕДАГУВАННЯ ───
        if (editingMessage != null) {
            final Message msgToEdit = editingMessage;
            exitSpecialModes();
            final String textToSave = messageChunks.get(0);

            new Thread(() -> {
                boolean success = supabaseService.editMessage(msgToEdit.getId(), textToSave, currentUser.getId());
                Platform.runLater(() -> {
                    if (success) {
                        msgToEdit.setContent(textToSave);
                        msgToEdit.setEdited(true);
                        updateMessageNodeTextOnScreen(msgToEdit);
                    }
                });
            }).start();
            return;
        }

        // ─── ЗВИЧАЙНА ВІДПРАВКА ───
        final String initialReplyToId = (replyingToMessage != null) ? replyingToMessage.getId() : null;
        exitSpecialModes();

        final String partnerEmail = "private".equals(currentChatHead.getType()) && currentChatPartner != null
                ? currentChatPartner.getEmail() : null;
        if (words != null) words.rows(messagesContainer, messagesScroll);
        // Бульбашка одразу; надсилання, повтори й «Скасувати» веде черга
        List<HBox> sentRows = outboxView().sendText(currentChatHead.getChatId(), messageChunks, rawText, initialReplyToId, partnerEmail);
        displayedMessageCount += sentRows.size();
        snapAndHoldBottom();
        // Летить перша частина; решта довгого тексту просто стоїть нижче
        if (!sentRows.isEmpty()) edu.linkup.controller.chat.SendMorph.run(rootStack, sentRows.get(0), words);
    }

    private edu.linkup.controller.chat.OutboxView outboxView;

    /** Черга надсилання у стрічці чату. */
    private edu.linkup.controller.chat.OutboxView outboxView() {
        if (outboxView == null) {
            outboxView = new edu.linkup.controller.chat.OutboxView(new edu.linkup.controller.chat.OutboxView.Host() {
                @Override public String currentChatId() { return currentChatHead != null ? currentChatHead.getChatId() : null; }
                @Override public javafx.collections.ObservableList<Node> rows() { return messagesContainer.getChildren(); }
                @Override public HBox buildPending(String content, String replyToId, boolean animate) {
                    return renderer().buildPending(content, replyToId, animate);
                }
                @Override public void bindSent(HBox row, Message m) {
                    loadedMessagesMap.put(m.getId(), m);
                    renderer().bindSent(row, m);
                }
                @Override public HBox buildSent(Message m) {
                    loadedMessagesMap.put(m.getId(), m);
                    HBox row = buildMessageRow(m, true);
                    row.setUserData(m);
                    createMessageContextMenu(row, m);
                    return row;
                }
                @Override public void markSent(VBox bubble) { markMessageAsSent(bubble); }
                @Override public void markFailed(VBox bubble) { markMessageAsFailed(bubble); }
                @Override public void markPending(VBox bubble) {
                    animateStatusIcon(findStatusIcon(bubble), edu.linkup.controller.chat.MessageRenderer.ICON_CLOCK,
                            edu.linkup.controller.chat.MessageRenderer.TICK_PENDING);
                }
                @Override public Message newMessage(String id, String chatId, String content, java.time.LocalDateTime at, String replyToId) {
                    return new Message(id, chatId, currentUser.getId(), currentUser.getEmail(), content, at,
                            false, currentUser.getAvatarUrl(), replyToId, false);
                }
                @Override public boolean isShown(String messageId) { return loadedMessagesMap.containsKey(messageId); }
                @Override public void forget(String messageId) {
                    recentlyDeletedIds.add(messageId);
                    loadedMessagesMap.remove(messageId);
                    if (messagesContainer.getChildren().removeIf(n -> n.getUserData() instanceof Message m && messageId.equals(m.getId()))) rowRemoved();
                }
                @Override public void restore(String messageId) { recentlyDeletedIds.remove(messageId); }
                @Override public void rowRemoved() {
                    displayedMessageCount = Math.max(0, displayedMessageCount - 1);
                    boolean empty = messagesContainer.getChildren().stream().noneMatch(n -> n.getStyleClass().contains("msg-row"));
                    if (empty) showEmptyChatPlaceholder();
                }
                @Override public void stickToBottom() { snapAndHoldBottom(); }
                @Override public TextInputControl input() { return inputField; }
                @Override public void notifyByEmail(String partnerEmail, String content) {
                    new Thread(() -> checkAndSendEmailNotification(partnerEmail, content), "missed-mail").start();
                }
                @Override public void toast(String text) { showToast(text); }
            }, pendingOutgoing);
        }
        return outboxView;
    }

    /** На яке повідомлення відповідаємо; режим відповіді після цього закрито. */
    private String takeReplyToId() {
        String id = replyingToMessage != null ? replyingToMessage.getId() : null;
        exitSpecialModes();
        return id;
    }

    // ── політ надісланого (controller.chat.SendMorph) ──

    /** Поле в темі — запасний колір старту, якщо у самого вузла прозорий фон. */
    private Color fieldColor() {
        return edu.linkup.utils.ThemeManager.getInstance().isDarkMode() ? Color.web("#1C1C24") : Color.web("#F2F2F7");
    }

    /** Голосове, файл, стікер у відкритий чат: from — звідки виростає бульбашка або null (звичайна поява). */
    private void sendFlying(String content, String replyToId, Runnable onDone, edu.linkup.controller.chat.SendMorph.Start from) {
        if (from == null) from = edu.linkup.controller.chat.SendMorph.Start.none();
        from.rows(messagesContainer, messagesScroll);
        HBox row = outboxView().send(currentChatHead.getChatId(), content, replyToId, onDone, !from.flies());
        if (row != null) edu.linkup.controller.chat.SendMorph.run(rootStack, row, from);
    }

    /** Чи відкрито зараз саме цей чат. */
    private boolean isChatOpen(String chatId) {
        return currentChatHead != null && chatId != null && chatId.equals(currentChatHead.getChatId());
    }

    /** Надіслати вже завантажений файл, голосове тощо у відкритий чат. */
    private void sendFileMessage(String content) {
        sendFileMessage(content, null);
    }

    private void sendFileMessage(String content, edu.linkup.controller.chat.SendMorph.Start from) {
        if (currentChatHead == null) return;
        displayedMessageCount++;
        sendFlying(content, takeReplyToId(), null, from);
    }

    private void sendSticker(String stickerData) {
        if (currentChatHead == null) return;
        closeStickerPicker();
        sendFileMessage("STICKER:" + stickerData);   // stickerData: «URL:<адреса>#pack=…» або ім'я вбудованого
    }

    private SVGPath createMenuIcon(String svgContent, Color fillColor) {
        SVGPath svg = new SVGPath();
        svg.setContent(svgContent);
        svg.setFill(fillColor);
        svg.setScaleX(0.85); // Трохи зменшуємо для балансу з текстом
        svg.setScaleY(0.85);
        return svg;
    }

    private void createMessageContextMenu(javafx.scene.Node messageNode, edu.linkup.model.Message msg) {
        javafx.scene.control.ContextMenu contextMenu = new javafx.scene.control.ContextMenu();

        // 🔥 Підключаємо менеджер локалізації
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
        // 🔥 Визначаємо колір іконок залежно від теми
        boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
        javafx.scene.paint.Color iconColor = isDark ? javafx.scene.paint.Color.WHITE : javafx.scene.paint.Color.valueOf("#000000");

        // 1. ПУНКТ: Копіювати текст
        javafx.scene.control.MenuItem copyItem = new javafx.scene.control.MenuItem(lang.getString("context.copy"));
        copyItem.setGraphic(createMenuIcon(SVG_COPY, iconColor));
        copyItem.setOnAction(e -> {
            // 🔥 ВИПРАВЛЕНО: Звичайний javafx.scene.Node замість помилкового HongNode
            javafx.scene.Node textNode = messageNode.lookup(".message-text");
            String textToCopy = edu.linkup.utils.ServiceContent.plainText(msg.getContent());

            // Якщо це TextArea і юзер виділив шматок тексту — копіюємо ТІЛЬКИ його
            if (textNode instanceof javafx.scene.control.TextArea) {
                javafx.scene.control.TextArea msgArea = (javafx.scene.control.TextArea) textNode;
                if (msgArea.getSelection() != null && msgArea.getSelectedText() != null && !msgArea.getSelectedText().isEmpty()) {
                    textToCopy = msgArea.getSelectedText();
                }
            }

            javafx.scene.input.Clipboard clipboard = javafx.scene.input.Clipboard.getSystemClipboard();
            javafx.scene.input.ClipboardContent content = new javafx.scene.input.ClipboardContent();
            content.putString(textToCopy);
            clipboard.setContent(content);

            showToast(lang.getString("toast.copied"));
        });

        // 2. ПУНКТ: Відповісти (Універсальне)
        javafx.scene.control.MenuItem replyItem = new javafx.scene.control.MenuItem(lang.getString("context.reply"));
        replyItem.setGraphic(createMenuIcon(SVG_REPLY, iconColor));
        replyItem.setOnAction(e -> {
            javafx.scene.Node textNode = messageNode.lookup(".message-text");

            // Якщо це TextArea і є виділений текст — цитуємо його, інакше — відповідаємо на все повідомлення
            if (textNode instanceof javafx.scene.control.TextArea) {
                javafx.scene.control.TextArea msgArea = (javafx.scene.control.TextArea) textNode;
                if (msgArea.getSelectedText() != null && !msgArea.getSelectedText().trim().isEmpty()) {
                    initiateWordReply(msg, msgArea.getSelectedText().trim());
                    return; // Виходимо, щоб не спрацював звичайний режим
                }
            }

            startReplyMode(msg);
        });

        contextMenu.getItems().addAll(copyItem, replyItem);

        // Нагадати / зберегти в нотатки
        boolean inSecret = currentChatHead != null && currentChatHead.isSecret();
        // Службове (опитування, капсула…) не редагується; зберегти можна лише те, що має власний текст
        boolean service = edu.linkup.utils.ServiceContent.kind(msg.getContent()) != null;
        boolean savable = !service || edu.linkup.utils.ServiceContent.hasText(msg.getContent());
        if (!inSecret && msg.getId() != null && msg.getContent() != null && !msg.getContent().startsWith("CALL:")) {
            javafx.scene.control.MenuItem remindItem = new javafx.scene.control.MenuItem(tr("planner.remind", "Нагадати"));
            remindItem.setGraphic(createMenuIcon(IC_ALARM, iconColor));
            remindItem.setOnAction(e -> remindAboutMessage(msg));
            contextMenu.getItems().add(remindItem);
            if (savable && currentChatHead != null && !currentChatHead.isNotes()) {
                javafx.scene.control.MenuItem saveItem = new javafx.scene.control.MenuItem(tr("notes.save", "Зберегти в нотатки"));
                saveItem.setGraphic(createMenuIcon(IC_BOOKMARK_LINE, iconColor));
                saveItem.setOnAction(e -> saveToNotes(msg));
                contextMenu.getItems().add(saveItem);
            }
        }

        // 3. РОЗПОДІЛ ПРАВ: Свої повідомлення vs Чужі
        if (msg.getSenderId().equals(currentUser.getId())) {
            // --- ДЛЯ СВОЇХ ПОВІДОМЛЕНЬ (Редагування та Видалення) ---
            javafx.scene.control.MenuItem editItem = new javafx.scene.control.MenuItem(lang.getString("context.edit"));
            editItem.setGraphic(createMenuIcon(SVG_EDIT, iconColor));
            editItem.setOnAction(e -> startEditMode(msg));

            javafx.scene.control.MenuItem deleteItem = new javafx.scene.control.MenuItem(lang.getString("context.delete"));
            deleteItem.getStyleClass().add("delete-menu-item");
            deleteItem.setGraphic(createMenuIcon(SVG_DELETE, javafx.scene.paint.Color.web(edu.linkup.utils.Design.of(isDark).danger())));

            deleteItem.setOnAction(e -> animateMessagesRefresh(messageNode, msg));

            if (inSecret || service || (msg.getContent() != null && msg.getContent().startsWith("CALL:"))) contextMenu.getItems().add(deleteItem);
            else contextMenu.getItems().addAll(editItem, deleteItem);

        } else {
            // --- ДЛЯ ЧУЖИХ ПОВІДОМЛЕНЬ (Скарга) ---
            String reportText = lang.getString("context.report");
            if (reportText.equals("context.report")) reportText = tr("context.report", "Поскаржитися");

            javafx.scene.control.MenuItem reportItem = new javafx.scene.control.MenuItem(reportText);

            String SVG_REPORT = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM11.25 12.75L11.25 7.5A0.75 0.75 0 0 1 12.75 7.5L12.75 12.75A0.75 0.75 0 0 1 11.25 12.75ZM13.12 16.12A1.12 1.12 0 1 1 12 15A1.12 1.12 0 0 1 13.12 16.12Z";
            reportItem.setGraphic(createMenuIcon(SVG_REPORT, javafx.scene.paint.Color.web(edu.linkup.utils.Design.of(isDark).danger())));
            reportItem.getStyleClass().add("delete-menu-item");

            reportItem.setOnAction(e -> showReportDialog(msg.getChatId(), msg.getId()));

            contextMenu.getItems().add(reportItem);
        }

        // 4. Преміум-анімація вильоту (iOS/Telegram стиль)
        contextMenu.setOnShown(event -> {
            // Панель реакцій над меню
            Object rowData = messageNode.getUserData();
            showReactionBar(rowData instanceof Message m ? m : msg, contextMenu.getAnchorX(), contextMenu.getAnchorY(), contextMenu);
            javafx.scene.Node menuRoot = contextMenu.getSkin().getNode();
            if (menuRoot != null) {
                menuRoot.setOpacity(0);
                menuRoot.setScaleX(0.7);
                menuRoot.setScaleY(0.7);

                javafx.animation.FadeTransition fade = new javafx.animation.FadeTransition(edu.linkup.utils.Motion.T_FAST, menuRoot);
                fade.setToValue(1.0);

                javafx.animation.ScaleTransition scale = new javafx.animation.ScaleTransition(edu.linkup.utils.Motion.T_FAST, menuRoot);
                scale.setToX(1.0);
                scale.setToY(1.0);
                scale.setInterpolator(new javafx.animation.Interpolator() {
                    @Override
                    protected double curve(double t) {
                        return (t == 0 || t == 1) ? t : Math.pow(2, -10 * t) * Math.sin((t - 0.1) * 4 * Math.PI) + 1;
                    }
                });

                new javafx.animation.ParallelTransition(fade, scale).play();
            }
        });

        contextMenu.setConsumeAutoHidingEvents(false);
        contextMenu.setOnHidden(ev -> {
            PauseTransition later = new PauseTransition(Duration.millis(160));
            later.setOnFinished(x -> {
                if (reactionPopup != null && reactionPopup.isShowing()
                        && !(reactionPopup.getContent().get(0).isHover())) reactionPopup.hide();
            });
            later.play();
        });

        // 🔥 Ключовий момент: Відключаємо дефолтне меню і вішаємо наше на всю бульбашку
        messageNode.setOnContextMenuRequested(e -> {
            contextMenu.show(messageNode, e.getScreenX(), e.getScreenY());
            e.consume(); // Блокуємо спливання системних меню
        });

        // 🔥 БЕЗПЕЧНА ПРИВ'ЯЗКА: Прив'язуємо контекстне меню до тексту незалежно від того, це Label чи TextArea
        javafx.scene.Node textNode = messageNode.lookup(".message-text");
        if (textNode instanceof javafx.scene.control.TextArea) {
            ((javafx.scene.control.TextArea) textNode).setContextMenu(contextMenu);
        } else if (textNode instanceof javafx.scene.control.Label) {
            ((javafx.scene.control.Label) textNode).setContextMenu(contextMenu);
        }
    }

    private void showToast(String message) {
        if (rootStack == null) return;

        // Створюємо мітку для тексту тоста
        Label toastLabel = new Label(message);
        edu.linkup.utils.LuIcons.decorate(toastLabel);

        // Стилізуємо під сучасне темне скло (як в iOS/Android)
        toastLabel.setStyle(
                "-fx-background-color: rgba(30, 30, 30, 0.85);" + // Напівпрозорий темний фон
                        "-fx-text-fill: white;" +                          // Білий чіткий текст
                        "-fx-background-radius: 20;" +                     // Заокруглені краї капсули
                        "-fx-padding: 10 22 10 22;" +                      // Внутрішні відступи
                        "-fx-font-size: 13px;" +
                        "-fx-font-weight: bold;"
        );

        // М'яка елітна тінь, щоб тост "відривався" від чату
        toastLabel.setEffect(new DropShadow(15, Color.valueOf("rgba(0,0,0,0.4)")));

        // Центруємо плашку внизу екрана всередині нашого rootStack
        StackPane.setAlignment(toastLabel, Pos.BOTTOM_CENTER);
        // Робимо відступ 70 пікселів знизу, щоб тост висів акуратно над панеллю введення
        StackPane.setMargin(toastLabel, new Insets(0, 0, 85, 0));

        // Початковий стан для анімації (невидимий і зміщений трохи вниз)
        toastLabel.setOpacity(0);
        toastLabel.setTranslateY(25);

        // Додаємо тост на найвищий шар програми
        rootStack.getChildren().add(toastLabel);

        // 1. АНІМАЦІЯ ПОЯВИ (Плавне проявлення + м'який підйом вгору)
        FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, toastLabel);
        fadeIn.setToValue(1.0);
        TranslateTransition slideUp = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, toastLabel);
        slideUp.setToY(0);
        slideUp.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        ParallelTransition show = new ParallelTransition(fadeIn, slideUp);

        // 2. ПАУЗА (Скільки часу тост буде висіти на екрані перед зникненням)
        PauseTransition delay = new PauseTransition(Duration.millis(1600));

        // 3. АНІМАЦІЯ ЗНИКНЕННЯ (Плавне розчинення + легке опускання вниз)
        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_BASE, toastLabel);
        fadeOut.setToValue(0.0);
        TranslateTransition slideDown = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, toastLabel);
        slideDown.setToY(15);
        ParallelTransition hide = new ParallelTransition(fadeOut, slideDown);

        // Збираємо весь ланцюжок анімацій в один послідовний процес
        SequentialTransition fullToastAnim = new SequentialTransition(show, delay, hide);

        // Коли анімація повністю закінчилась — прибираємо Label з пам'яті програми
        fullToastAnim.setOnFinished(e -> rootStack.getChildren().remove(toastLabel));

        fullToastAnim.play();
    }

    private void exitSpecialModes() {
        this.editingMessage = null;
        this.replyingToMessage = null;
        this.currentReplyQuote = null; // Очищуємо також пам'ять цитат

        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
        inputField.clear();
        inputField.setPromptText(lang.getString("main.input_prompt"));
        inputField.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-focus-color: transparent; -fx-faint-focus-color: transparent;");

        // Викликаємо анімоване приховування замість жорсткого setVisible(false)
        hideSpecialPaneAnimated(replyPreviewPane);
        hideSpecialPaneAnimated(editPreviewPane);
    }

    private void startEditMode(Message msg) {
        this.editingMessage = msg;
        this.replyingToMessage = null;
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();

        editPreviewPane.getChildren().clear();
        hideSpecialPaneAnimated(replyPreviewPane);
        showSpecialPaneAnimated(editPreviewPane);

        String accentHex = edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent();
        if (accentHex == null) accentHex = edu.linkup.utils.ThemeManager.DEFAULT_ACCENT;

        // 🔥 АДАПТАЦІЯ ТЕКСТУ: Перевіряємо тему
        boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
        String subTextColor = edu.linkup.utils.Design.of(isDark).secondary();

        VBox line = new VBox();
        line.setPrefWidth(3);
        line.setStyle("-fx-background-color: " + accentHex + "; -fx-background-radius: 2;");

        SVGPath pencilIcon = createMenuIcon(SVG_EDIT, Color.web(accentHex));
        pencilIcon.setTranslateY(4);

        VBox textContent = new VBox(2);
        Label titleLabel = new Label(lang.getString("edit.title"));
        titleLabel.setStyle("-fx-text-fill: " + accentHex + "; -fx-font-weight: bold; -fx-font-size: 11px;");

        String previewText = msg.getContent().replace('\n', ' ');
        if (previewText.length() > 60) previewText = previewText.substring(0, 57) + "...";
        Label textLabel = new Label(previewText);
        // Застосовуємо адаптивний колір
        textLabel.setStyle("-fx-text-fill: " + subTextColor + "; -fx-font-size: 11px;");
        textContent.getChildren().addAll(titleLabel, textLabel);
        HBox.setHgrow(textContent, Priority.ALWAYS);

        Button closeBtn = new Button();
        SVGPath closeIcon = new SVGPath();
        closeIcon.setContent("M19.28 18.22A0.75 0.75 0 0 1 18.22 19.28L12 13.06L5.78 19.28A0.75 0.75 0 0 1 4.72 18.22L10.94 12L4.72 5.78A0.75 0.75 0 0 1 5.78 4.72L12 10.94L18.22 4.72A0.75 0.75 0 0 1 19.28 5.78L13.06 12Z");
        // Застосовуємо адаптивний колір до хрестика
        closeIcon.setFill(Color.valueOf(subTextColor));
        closeIcon.setScaleX(0.8); closeIcon.setScaleY(0.8);
        closeBtn.setGraphic(closeIcon);
        closeBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
        closeBtn.setOnAction(e -> exitSpecialModes());

        editPreviewPane.getChildren().addAll(line, pencilIcon, textContent, closeBtn);

        inputField.setText(msg.getContent());
        inputField.requestFocus();
        inputField.end();
        // 🔥 ФІКС РАМКИ: Прибираємо жорстко зашитий border-color, повертаємо прозорість
        inputField.setStyle("-fx-background-color: transparent; -fx-border-width: 0;");
    }

    /** ↑ у порожньому полі: останнє своє текстове повідомлення цього чату. */
    private boolean editLastOwn() {
        if (editingMessage != null || replyingToMessage != null || currentUser == null || voiceRec != null
                || currentChatHead == null || currentChatHead.isSecret()) return false;
        List<Node> rows = messagesContainer.getChildren();
        for (int i = rows.size() - 1; i >= 0; i--) {
            if (!(rows.get(i).getUserData() instanceof Message m) || m.getId() == null || m.getContent() == null) continue;
            if (!currentUser.getId().equals(m.getSenderId()) || !edu.linkup.controller.chat.OutboxView.isEditableText(m.getContent())) continue;
            startEditMode(m);
            return true;
        }
        return false;
    }

    private void startReplyMode(Message msg) {
        this.replyingToMessage = msg;
        this.editingMessage = null;

        replyPreviewPane.getChildren().clear();
        hideSpecialPaneAnimated(editPreviewPane);

        // 🔥 АДАПТАЦІЯ ТЕКСТУ: Перевіряємо тему
        boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
        String subTextColor = edu.linkup.utils.Design.of(isDark).secondary();

        VBox line = new VBox();
        line.setPrefWidth(3);
        String accentHex = edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent();
        line.setStyle("-fx-background-color: " + accentHex + "; -fx-background-radius: 2;");

        VBox textContent = new VBox(2);
        Label nameLabel = new Label(tr("reply.title", "Відповідь користувачу") + " " + msg.getSenderEmail().split("@")[0]);
        nameLabel.setStyle("-fx-text-fill: " + accentHex + "; -fx-font-weight: bold; -fx-font-size: 11px;");

        String previewText = msg.getContent();
        if (edu.linkup.utils.ServiceContent.kind(previewText) != null) previewText = edu.linkup.utils.ServiceContent.preview(previewText);
        else if (previewText.startsWith("CONTACT:")) previewText = "👤 " + tr("chatmenu.contact", "Контакт");
        else if (previewText.startsWith("CALL:")) previewText = callPreview(previewText, msg.getSenderId() != null && currentUser != null && msg.getSenderId().equals(currentUser.getId()));
        else if (previewText.startsWith("STICKER:")) previewText = tr("preview.sticker", "🎉 Стікер");
        else if (edu.linkup.utils.MediaContent.parse(previewText) != null) {
            edu.linkup.utils.MediaContent mc = edu.linkup.utils.MediaContent.parse(previewText);
            previewText = mc.hasCaption() ? mc.captionPreview() : mc.video() ? tr("preview.video", "🎥 Відео") : tr("preview.image", "📷 Фото");
        }
        else if (previewText.startsWith("FILE:")) previewText = tr("preview.file", "📎 Файл");
        previewText = previewText.replace('\n', ' ');
        if (previewText.length() > 60) previewText = previewText.substring(0, 57) + "...";

        Label textLabel = new Label(previewText);
        // Застосовуємо адаптивний колір
        textLabel.setStyle("-fx-text-fill: " + subTextColor + "; -fx-font-size: 11px;");
        textContent.getChildren().addAll(nameLabel, textLabel);
        HBox.setHgrow(textContent, Priority.ALWAYS);

        Button closeBtn = new Button();
        SVGPath closeIcon = new SVGPath();
        closeIcon.setContent("M19.28 18.22A0.75 0.75 0 0 1 18.22 19.28L12 13.06L5.78 19.28A0.75 0.75 0 0 1 4.72 18.22L10.94 12L4.72 5.78A0.75 0.75 0 0 1 5.78 4.72L12 10.94L18.22 4.72A0.75 0.75 0 0 1 19.28 5.78L13.06 12Z");
        // Застосовуємо адаптивний колір до хрестика
        closeIcon.setFill(Color.valueOf(subTextColor));
        closeIcon.setScaleX(0.8); closeIcon.setScaleY(0.8);
        closeBtn.setGraphic(closeIcon);
        closeBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
        closeBtn.setOnAction(e -> exitSpecialModes());

        replyPreviewPane.getChildren().addAll(line, textContent, closeBtn);
        inputField.requestFocus();
        showSpecialPaneAnimated(replyPreviewPane);
    }

    private void animateMessagesRefresh(javafx.scene.Node messageRow, Message msg) {
        if (messageRow == null || messagesContainer == null) return;

        // Блокуємо повторні кліки на це повідомлення під час анімації
        messageRow.setDisable(true);

        // 1. АНІМАЦІЯ ВИБУХУ (Стискання + Зникнення самої бульбашки)
        // Шукаємо за класом, якщо не знайдено — безпечно беремо елемент через кастинг до Pane
        javafx.scene.Node bubble = messageRow.lookup(".msg-bubble-sent");
        if (bubble == null && messageRow instanceof javafx.scene.layout.Pane) {
            // 🔥 ВИПРАВЛЕНО: міняємо Parent на Pane, де метод getChildren() є публічним
            bubble = ((javafx.scene.layout.Pane) messageRow).getChildren().stream()
                    .filter(n -> n instanceof javafx.scene.layout.Region)
                    .findFirst().orElse(messageRow);
        } else if (bubble == null) {
            bubble = messageRow;
        }

        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_FAST, bubble);
        fadeOut.setToValue(0.0);

        ScaleTransition scaleDown = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, bubble);
        scaleDown.setToX(0.2);
        scaleDown.setToY(0.2);
        scaleDown.setInterpolator(edu.linkup.utils.Motion.EASE_IN);

        ParallelTransition explosion = new ParallelTransition(fadeOut, scaleDown);

        // 2. АНІМАЦІЯ ПІДТЯГУВАННЯ (Згортання порожнього місця)
        explosion.setOnFinished(e -> {
            // Фіксуємо початкову висоту елемента
            double currentHeight = messageRow.getBoundsInLocal().getHeight();

            // Використовуємо універсальний Region замість HBox чи VBox
            Transition collapse = new Transition() {
                {
                    setCycleDuration(Duration.millis(250));
                    setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
                }
                @Override
                protected void interpolate(double frac) {
                    double newHeight = currentHeight * (1.0 - frac);

                    // Приводимо до Region, що підходить для будь-якого контейнера розмітки
                    if (messageRow instanceof javafx.scene.layout.Region) {
                        javafx.scene.layout.Region region = (javafx.scene.layout.Region) messageRow;
                        region.setMinHeight(newHeight);
                        region.setPrefHeight(newHeight);
                        region.setMaxHeight(newHeight);
                    }
                }
            };

            // Коли підтягування завершено — повністю видаляємо вузол з екрана
            collapse.setOnFinished(ev -> {
                messagesContainer.getChildren().remove(messageRow);

                // 🔥 ФІКС 1: Видаляємо з оперативної пам'яті
                loadedMessagesMap.remove(msg.getId());
                recentlyDeletedIds.add(msg.getId());

                // 🔥 ФІКС 2: Відновлюємо синхронізацію лічильника для поллера
                displayedMessageCount = Math.max(0, displayedMessageCount - 1);

                // 🔥 ФІКС 3: Одразу перезаписуємо локальний кеш без цього повідомлення!
                if (currentChatHead != null) {
                    List<edu.linkup.model.Message> currentMsgs = new ArrayList<>(loadedMessagesMap.values());
                    currentMsgs.sort(java.util.Comparator.comparing(edu.linkup.model.Message::getTimestamp));
                    saveLocalMessagesCache(currentChatHead.getChatId(), currentMsgs);
                }

                System.out.println("Повідомлення остаточно видалено з інтерфейсу та кешу!");
            });

            collapse.play();
        });

        // 3. ФОНОВИЙ ПОТІК (Запит до бази даних Supabase)
        explosion.play();

        new Thread(() -> {
            boolean success = supabaseService.deleteMessage(msg.getId(), currentUser.getId());
            if (!success) {
                Platform.runLater(() -> {
                    loadChatHistory(); // Перемальовуємо чат у разі збою мережі
                    NotificationManager.getInstance().showNotification(
                            "LinkUp | " + tr("alert.error.title", "Помилка"), tr("msg.delete_error", "Не вдалося видалити повідомлення із сервера."), null, true, false
                    );
                });
            }
        }).start();
    }

    private void checkAndSendEmailNotification(String partnerEmail, String messageContent) {
        boolean isOnline = supabaseService.isUserOnline(partnerEmail);

        if (!isOnline) {
            long currentTime = System.currentTimeMillis();
            long lastTime = lastNotificationTime.getOrDefault(partnerEmail, 0L);

            // антиспам 10 хв
            if (currentTime - lastTime > 600_000) {


                emailService.sendMissedMessageNotification(
                        partnerEmail,
                        currentUser.getFirstName() + " " + currentUser.getLastName(),
                        messageContent
                );

                lastNotificationTime.put(partnerEmail, currentTime);
            }
        }
    }

    private void showSpecialPaneAnimated(HBox pane) {
        if (pane.isVisible()) return;

        // 1. Дізнаємось ідеальну висоту контенту (працює навіть коли елемент невидимий)
        double targetHeight = pane.prefHeight(-1);

        // 2. ЖОРСТКО згортаємо всі розміри та відступи в НУЛЬ ДО включення
        pane.setMinHeight(0);
        pane.setPrefHeight(0);
        pane.setMaxHeight(0);
        pane.setOpacity(0);
        pane.setTranslateY(15);
        VBox.setMargin(pane, new Insets(0));

        // 3. Додаємо обрізку (Clip), щоб контент не випадав за межі під час розгортання
        javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle();
        clip.widthProperty().bind(pane.widthProperty());
        clip.heightProperty().bind(pane.heightProperty());
        pane.setClip(clip);

        // 4. ТЕПЕР включаємо. Оскільки все дорівнює нулю, стрибка не буде взагалі!
        pane.setVisible(true);
        pane.setManaged(true);

        // 5. Запускаємо ручну плавну анімацію
        javafx.animation.Transition expand = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(250));
                setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
            }
            @Override
            protected void interpolate(double frac) {
                double h = targetHeight * frac;
                pane.setMinHeight(h);
                pane.setPrefHeight(h);
                pane.setMaxHeight(h);

                pane.setOpacity(frac);
                pane.setTranslateY(15 * (1 - frac));

                // Плавно збільшуємо відступ знизу від 0 до 8 пікселів
                VBox.setMargin(pane, new Insets(0, 0, 8 * frac, 0));
            }
        };

        expand.setOnFinished(e -> {
            pane.setMinHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            pane.setPrefHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            pane.setMaxHeight(javafx.scene.layout.Region.USE_COMPUTED_SIZE);
            VBox.setMargin(pane, new Insets(0, 0, 8, 0)); // Фіксуємо фінальний відступ
        });

        expand.play();
    }

    private void hideSpecialPaneAnimated(HBox pane) {
        if (!pane.isVisible()) return;

        double startHeight = pane.getHeight();

        javafx.animation.Transition collapse = new javafx.animation.Transition() {
            {
                setCycleDuration(Duration.millis(200));
                setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
            }
            @Override
            protected void interpolate(double frac) {
                // frac йде від 0 до 1, нам треба навпаки (від 1 до 0)
                double reversedFrac = 1.0 - frac;

                double h = startHeight * reversedFrac;
                pane.setMinHeight(h);
                pane.setPrefHeight(h);
                pane.setMaxHeight(h);

                pane.setOpacity(reversedFrac);
                pane.setTranslateY(15 * frac);

                // Плавно зменшуємо відступ знизу до нуля
                VBox.setMargin(pane, new Insets(0, 0, 8 * reversedFrac, 0));
            }
        };

        collapse.setOnFinished(e -> {
            pane.setVisible(false);
            pane.setManaged(false);
            pane.getChildren().clear();
            pane.setClip(null); // Знімаємо обрізку
            VBox.setMargin(pane, new Insets(0)); // Очищаємо відступи
        });

        collapse.play();
    }

    // юай повідомлень
// коли є повідомлення в чаті
    private void addMessageBubble(edu.linkup.model.Message msg, boolean isMyMessage, boolean animate) {
        // 🔥 ФІКС: Передаємо сам об'єкт msg в кінець, а не null
        HBox row = addMessageBubbleInternal(msg.getContent(), isMyMessage, true,
                msg.isRead(), animate, msg);
        if (row != null) {
            messagesContainer.getChildren().add(row);
        }
    }

    // пишемо текст (миттєва локальна генерація до відповіді бази)
    private VBox addMessageBubble(String text, boolean isMyMessage, boolean isSent) {
        return addMessageBubble(text, isMyMessage, isSent, true);
    }

    private VBox addMessageBubble(String text, boolean isMyMessage, boolean isSent, boolean animate) {
        HBox row = addMessageBubbleInternal(text, isMyMessage, isSent, false, animate, null);
        if (row == null) return null;

        messagesContainer.getChildren().add(row);
        return (VBox) row.getChildren().stream()
                .filter(n -> n instanceof VBox)
                .findFirst()
                .orElse(null);
    }

    // =========================================================================
    // Рядки повідомлень: побудова бульбашок і альбомів (controller.chat.MessageRenderer)
    // =========================================================================

    private edu.linkup.controller.chat.MessageRenderer renderer;

    /** Рядок повідомлення — будує MessageRenderer (рядок у стрічку не додається). */
    private HBox addMessageBubbleInternal(String content, boolean isMyMessage, boolean isSent, boolean isRead, boolean animate, edu.linkup.model.Message msgObject) {
        return renderer().build(content, isMyMessage, isSent, isRead, animate, msgObject);
    }

    /** Склеїти фото одного альбому в сітки по всій стрічці. */
    private void groupAlbums() {
        if (messagesContainer != null) renderer().groupAlbums(messagesContainer.getChildren());
    }

    private void applyAlbumGrid(HBox row, List<edu.linkup.utils.MediaContent> items, String signature) {
        renderer().applyAlbumGrid(row, items, signature);
    }

    private edu.linkup.controller.chat.MessageRenderer renderer() {
        if (renderer != null) return renderer;
        renderer = new edu.linkup.controller.chat.MessageRenderer(new edu.linkup.controller.chat.MessageRenderer.Host() {
            @Override public ChatHead currentChat() { return currentChatHead; }
            @Override public User currentUser() { return currentUser; }
            @Override public double bubbleMaxWidth() { return bubbleMaxWidth; }
            @Override public boolean isFromMe(Message m) { return isMessageFromMe(m); }
            @Override public Message findShown(String id) { return loadedMessagesMap.get(id); }

            @Override public void applyChatAvatar(Squircle target, ChatHead chat) { MainController.this.applyChatAvatar(target, chat); }
            @Override public void loadAvatar(String url, Squircle target) { loadAvatarAsync(url, target); }
            @Override public javafx.scene.paint.Paint initialsAvatar(String key, String name) { return initialsPattern(key, name); }
            @Override public String safeColor(String hex, String fallback) { return MainController.safeColor(hex, fallback); }
            @Override public boolean isBot(Message m) { return isBotSender(m); }
            @Override public Node botBadge() { return MainController.this.botBadge(false); }
            @Override public String replySenderName(Message original) { return MainController.this.replySenderName(original); }
            @Override public String callPreview(String content, boolean mine) { return MainController.this.callPreview(content, mine); }
            @Override public String secretTtlNotice(String content) { return MainController.this.secretTtlNotice(content); }

            @Override public Node contactCard(String content, boolean mine) { return buildContactCard(content, mine); }
            @Override public Node callCard(String content, boolean mine) { return buildCallCard(content, mine); }
            @Override public Node voicePlayer(String content, boolean mine) { return createVoicePlayer(content, mine); }
            @Override public Node audioPlayer(String url, String name, boolean mine) { return createAudioPlayer(url, name, mine); }
            @Override public javafx.scene.text.TextFlow richText(String content, boolean mine) { return buildRichMessageText(content, mine); }

            @Override public HBox reactionsBox(Message m, boolean mine) { return buildReactionsBox(m, mine); }
            @Override public void positionReactions(VBox bubble, HBox box, boolean mine) { MainController.this.positionReactions(bubble, box, mine); }
            @Override public void updateReactionsSpacing(HBox box) { MainController.this.updateReactionsSpacing(box); }
            @Override public void toggleReaction(Message m, String emoji, Point2D at) { MainController.this.toggleReaction(m, emoji, at); }

            @Override public void attachContextMenu(HBox row, Message m) { createMessageContextMenu(row, m); }
            @Override public void decorateBotKeyboard(HBox row, Message m) { MainController.this.decorateBotKeyboard(row, m); }
            @Override public void beforeRender() { removeEmptyChatPlaceholder(); }

            @Override public void openProfile(String email) { openUserProfile(email); }
            @Override public void openImage(Image image, ImageView source) { openImageFullscreen(image, source); }
            @Override public void openVideo(String url, Image poster, StackPane source) { openVideoPreview(url, poster, source); }
            @Override public void openStickerPack(String shortName) { MainController.this.openStickerPack(shortName); }
            @Override public void scrollToMessage(String messageId) { scrollToAndHighlightMessage(messageId); }
            @Override public edu.linkup.controller.chat.Sheets.Host sheets() { return sheets; }
        });
        return renderer;
    }


    // ==========================================
    // 😀 РЕАКЦІЇ НА ПОВІДОМЛЕННЯ (як у Telegram)
    // ==========================================

    private javafx.stage.Popup reactionPopup;
    /** Повідомлення, для яких запит на реакцію ще в дорозі — поллер їх не чіпає, щоб не блимало. */
    private final java.util.Set<String> pendingReactionIds = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static final Interpolator REACTION_SPRING = edu.linkup.utils.Motion.SPRING;

    private static boolean canReact(Message msg) {
        return msg != null && msg.getId() != null && msg.getId().matches("[0-9a-fA-F-]{36}");
    }

    /** Рядок чипів-реакцій під вмістом бульбашки. */
    private HBox buildReactionsBox(Message msg, boolean onSent) {
        HBox box = new HBox(4);
        box.setId("reactions-box");
        box.getStyleClass().addAll("reactions-box", onSent ? "reactions-on-sent" : "reactions-on-received");
        box.setAlignment(Pos.CENTER_LEFT);
        fillReactionsBox(box, msg, onSent, null);
        return box;
    }

    /** Ставить шар реакцій на нижній край бульбашки: у чужих — зліва, у моїх — справа. */
    private void positionReactions(VBox bubble, HBox box, boolean onSent) {
        // Нові чипи ще без CSS — без цього розмір рахується як нульовий і «таблетка» зміщується вбік
        box.applyCss();
        box.autosize();
        box.layout();
        double w = box.getWidth(), h = box.getHeight();
        double bw = bubble.getWidth(), bh = bubble.getHeight();
        double x = onSent ? Math.max(6, bw - w - 10) : 10;
        box.relocate(x, bh - h / 2 + 2);
        box.toFront();
    }

    /** Під рядком з реакціями лишаємо місце, щоб «таблетки» не налазили на наступне повідомлення. */
    private void updateReactionsSpacing(HBox box) {
        Object row = box.getProperties().get("row");
        if (row instanceof Node r) VBox.setMargin(r, box.isVisible() ? new Insets(0, 0, 14, 0) : Insets.EMPTY);
    }

    private void fillReactionsBox(HBox box, Message msg, boolean onSent, String popEmoji) {
        box.getChildren().clear();
        for (Message.Reaction r : msg.getReactions()) {
            if (!edu.linkup.utils.Reactions.supported(r.emoji)) continue;
            Node chip = reactionChip(msg, r, onSent);
            box.getChildren().add(chip);
        }
        boolean any = !box.getChildren().isEmpty();
        box.setVisible(any);
        updateReactionsSpacing(box);
    }

    private Node reactionChip(Message msg, Message.Reaction r, boolean onSent) {
        ImageView icon = edu.linkup.utils.Reactions.view(r.emoji, 17);
        Label count = new Label(String.valueOf(r.count));
        count.getStyleClass().add("reaction-count");

        HBox chip = new HBox(4, icon, count);
        chip.setAlignment(Pos.CENTER_LEFT);
        chip.getStyleClass().add("reaction-chip");
        if (r.mine) chip.getStyleClass().add("reaction-chip-mine");
        chip.getProperties().put("emoji", r.emoji);

        if (!r.who.isEmpty()) {
            List<String> names = new ArrayList<>();
            for (String n : r.who) names.add(n == null || n.isBlank() ? "?" : n);
            String text = String.join(", ", names);
            if (r.count > names.size()) text += " +" + (r.count - names.size());
            Tooltip tip = new Tooltip(text);
            tip.setShowDelay(Duration.millis(350));
            Tooltip.install(chip, tip);
        }

        ScaleTransition up = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, chip);
        up.setToX(1.08); up.setToY(1.08);
        up.setInterpolator(REACTION_SPRING);
        ScaleTransition down = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, chip);
        down.setToX(1); down.setToY(1);
        chip.setOnMouseEntered(e -> { down.stop(); edu.linkup.utils.Motion.playExclusive(up); });
        chip.setOnMouseExited(e -> { up.stop(); edu.linkup.utils.Motion.playExclusive(down); });
        chip.setOnMouseClicked(e -> {
            if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
            e.consume();
            javafx.geometry.Bounds b = icon.localToScreen(icon.getBoundsInLocal());
            toggleReaction(msg, r.emoji, b != null ? new javafx.geometry.Point2D(b.getCenterX(), b.getCenterY()) : null);
        });
        return chip;
    }

    /** Знаходить рядок повідомлення на екрані. */
    private HBox findMessageRow(String messageId) {
        if (messagesContainer == null || messageId == null) return null;
        for (Node n : messagesContainer.getChildren()) {
            if (n instanceof HBox row && n.getUserData() instanceof Message m && messageId.equals(m.getId())) return row;
        }
        return null;
    }

    /**
     * Перемальовує реакції повідомлення. popEmoji — чип, який треба «вистрілити» (щойно додана реакція);
     * якщо задано fromScreen — емодзі прилітає з цієї точки екрана.
     */
    private void refreshReactionsOnScreen(Message msg, String popEmoji, javafx.geometry.Point2D fromScreen) {
        HBox row = findMessageRow(msg.getId());
        if (row == null) return;
        Node found = row.lookup("#reactions-box");
        if (!(found instanceof HBox box)) return;
        boolean onSent = box.getStyleClass().contains("reactions-on-sent");

        // Старі значення — щоб анімувати лише те, що змінилось
        Map<String, String> before = new HashMap<>();
        Map<String, Node> beforeNodes = new HashMap<>();
        for (Node c : box.getChildren()) {
            Object e = c.getProperties().get("emoji");
            if (e != null) {
                before.put(e.toString(), ((Label) ((HBox) c).getChildren().get(1)).getText());
                beforeNodes.put(e.toString(), c);
            }
        }
        boolean wasVisible = box.isVisible();

        // Зниклі чипи спершу плавно стискаються
        List<Node> gone = new ArrayList<>();
        for (Map.Entry<String, Node> en : beforeNodes.entrySet()) {
            boolean still = msg.getReactions().stream().anyMatch(r -> r.emoji.equals(en.getKey()));
            if (!still) gone.add(en.getValue());
        }
        Runnable rebuild = () -> {
            fillReactionsBox(box, msg, onSent, popEmoji);
            for (Node c : box.getChildren()) {
                String e = String.valueOf(c.getProperties().get("emoji"));
                Label cnt = (Label) ((HBox) c).getChildren().get(1);
                if (e.equals(popEmoji) && fromScreen != null) {
                    c.setOpacity(0);   // проявиться, коли долетить емодзі
                } else if (!before.containsKey(e) || e.equals(popEmoji)) {
                    popNode(c);
                } else if (!before.get(e).equals(cnt.getText())) {
                    bumpNode(cnt);
                }
            }
            if (!wasVisible && box.isVisible()) {
                box.setOpacity(0);
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, box);
                f.setToValue(1);
                f.play();
            }
            if (popEmoji != null && fromScreen != null) flyReaction(popEmoji, fromScreen, msg.getId());
        };
        if (gone.isEmpty()) { rebuild.run(); return; }
        ParallelTransition out = new ParallelTransition();
        for (Node g : gone) {
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, g);
            s.setToX(0.3); s.setToY(0.3);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, g);
            f.setToValue(0);
            out.getChildren().addAll(s, f);
        }
        out.setOnFinished(e -> rebuild.run());
        out.play();
    }

    private void popNode(Node n) {
        n.setScaleX(0.4); n.setScaleY(0.4);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(REACTION_SPRING);
        s.play();
    }

    private void bumpNode(Node n) {
        n.setTranslateY(-6);
        n.setOpacity(0.2);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
        t.setToY(0);
        t.setInterpolator(REACTION_SPRING);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
        f.setToValue(1);
        new ParallelTransition(t, f).play();
    }

    /** Емодзі летить дугою з точки кліку до свого чипа, а там чип «вистрілює». */
    private void flyReaction(String emoji, javafx.geometry.Point2D fromScreen, String messageId) {
        Platform.runLater(() -> {
            HBox row = findMessageRow(messageId);
            if (row == null || rootStack == null) return;
            Node target = null;
            for (Node c : row.lookupAll(".reaction-chip")) if (emoji.equals(c.getProperties().get("emoji"))) target = c;
            if (target == null) return;
            final Node chip = target;
            chip.applyCss();
            row.layout();
            Node icon = ((HBox) chip).getChildren().get(0);
            javafx.geometry.Bounds tb = icon.localToScreen(icon.getBoundsInLocal());
            javafx.geometry.Point2D from = rootStack.screenToLocal(fromScreen);
            javafx.geometry.Point2D to = tb != null ? rootStack.screenToLocal(tb.getCenterX(), tb.getCenterY()) : null;
            if (from == null || to == null) { chip.setOpacity(1); popNode(chip); return; }

            double size = 40;
            ImageView fly = edu.linkup.utils.Reactions.view(emoji, size);
            fly.setManaged(false);
            fly.setMouseTransparent(true);
            fly.setEffect(new DropShadow(12, Color.rgb(0, 0, 0, 0.3)));
            rootStack.getChildren().add(fly);

            double sx = from.getX() - size / 2, sy = from.getY() - size / 2;
            double ex = to.getX() - size / 2, ey = to.getY() - size / 2;
            double cx = (sx + ex) / 2, cy = Math.min(sy, ey) - 70;   // вершина дуги
            double endScale = 17.0 / size;
            fly.relocate(sx, sy);

            Transition arc = new Transition() {
                { setCycleDuration(Duration.millis(520)); setInterpolator(Interpolator.SPLINE(0.3, 0.0, 0.2, 1.0)); }
                @Override protected void interpolate(double t) {
                    double u = 1 - t;
                    double x = u * u * sx + 2 * u * t * cx + t * t * ex;
                    double y = u * u * sy + 2 * u * t * cy + t * t * ey;
                    fly.relocate(x, y);
                    double grow = t < 0.25 ? 1 + t * 1.6 : 1.4 - (t - 0.25) / 0.75 * (1.4 - endScale);
                    fly.setScaleX(grow);
                    fly.setScaleY(grow);
                    fly.setRotate(Math.sin(t * Math.PI) * -18);
                }
            };
            arc.setOnFinished(e -> {
                rootStack.getChildren().remove(fly);
                chip.setOpacity(1);
                popNode(chip);
            });
            arc.play();
        });
    }

    /** Поставити/змінити/зняти мою реакцію: одразу на екрані, потім — на сервері. */
    private void toggleReaction(Message msg, String emoji, javafx.geometry.Point2D fromScreen) {
        if (!canReact(msg) || !edu.linkup.utils.Reactions.supported(emoji)) return;
        List<Message.Reaction> old = msg.getReactions();
        String myOld = null;
        for (Message.Reaction r : old) if (r.mine) myOld = r.emoji;
        boolean adding = !emoji.equals(myOld);

        // Оптимістичний стан
        List<Message.Reaction> next = new ArrayList<>();
        String myName = currentUser != null && currentUser.getFirstName() != null ? currentUser.getFirstName() : "";
        for (Message.Reaction r : old) {
            if (r.mine) {
                List<String> who = new ArrayList<>(r.who);
                who.remove(myName);
                if (r.count > 1) next.add(new Message.Reaction(r.emoji, r.count - 1, false, who));
            } else if (adding && r.emoji.equals(emoji)) {
                List<String> who = new ArrayList<>(r.who);
                who.add(0, myName);
                next.add(new Message.Reaction(r.emoji, r.count + 1, true, who));
            } else {
                next.add(r);
            }
        }
        if (adding && next.stream().noneMatch(r -> r.emoji.equals(emoji))) next.add(new Message.Reaction(emoji, 1, true, List.of(myName)));

        applyReactions(msg, next);
        refreshReactionsOnScreen(msg, adding ? emoji : null, adding ? fromScreen : null);

        final String id = msg.getId();
        pendingReactionIds.add(id);
        new Thread(() -> {
            List<Message.Reaction> server = supabaseService.reactToMessage(id, emoji);
            Platform.runLater(() -> {
                pendingReactionIds.remove(id);
                if (server == null) {
                    applyReactions(msg, old);
                    refreshReactionsOnScreen(msg, null, null);
                    showToast(tr("reaction.error", "Не вдалося поставити реакцію"));
                    return;
                }
                Message probe = new Message(id, null, null, null, null, null, false, null, null, false);
                probe.setReactions(server);
                if (!probe.reactionsSignature().equals(msg.reactionsSignature())) {
                    applyReactions(msg, server);
                    refreshReactionsOnScreen(msg, null, null);
                }
            });
        }, "react").start();
    }

    /** Записує реакції і в об'єкт на екрані, і в кеш loadedMessagesMap (там може бути інший екземпляр). */
    private void applyReactions(Message msg, List<Message.Reaction> reactions) {
        msg.setReactions(reactions);
        Message cached = loadedMessagesMap.get(msg.getId());
        if (cached != null && cached != msg) cached.setReactions(reactions);
        HBox row = findMessageRow(msg.getId());
        if (row != null && row.getUserData() instanceof Message m && m != msg) m.setReactions(reactions);
    }

    /** Поллер: підтягнути чужі реакції. */
    private void syncReactionsFromServer(Message serverMsg) {
        if (pendingReactionIds.contains(serverMsg.getId())) return;
        Message local = loadedMessagesMap.get(serverMsg.getId());
        HBox row = findMessageRow(serverMsg.getId());
        Message onScreen = row != null && row.getUserData() instanceof Message m ? m : local;
        if (onScreen == null) return;
        if (serverMsg.reactionsSignature().equals(onScreen.reactionsSignature())) return;
        applyReactions(onScreen, serverMsg.getReactions());
        refreshReactionsOnScreen(onScreen, null, null);
    }

    /** Панель реакцій над контекстним меню (як у Telegram): 7 емодзі + розгортання до повного набору. */
    private void showReactionBar(Message msg, double screenX, double screenY, javafx.scene.control.ContextMenu menu) {
        if (!canReact(msg) || rootStack == null || rootStack.getScene() == null) return;
        if (reactionPopup != null) reactionPopup.hide();

        String mine = null;
        for (Message.Reaction r : msg.getReactions()) if (r.mine) mine = r.emoji;
        final String myEmoji = mine;

        List<String> all = edu.linkup.utils.Reactions.all();
        HBox quick = new HBox(2);
        quick.setAlignment(Pos.CENTER_LEFT);
        javafx.scene.layout.FlowPane full = new javafx.scene.layout.FlowPane(2, 4);
        full.setPrefWrapLength(8 * 44);
        full.setVisible(false);
        full.setManaged(false);

        javafx.stage.Popup popup = new javafx.stage.Popup();
        popup.setAutoHide(true);
        popup.setConsumeAutoHidingEvents(false);
        popup.setAutoFix(true);

        java.util.function.Function<String, Node> cell = emoji -> {
            ImageView iv = edu.linkup.utils.Reactions.view(emoji, 30);
            StackPane c = new StackPane(iv);
            c.getStyleClass().add("reaction-bar-item");
            if (emoji.equals(myEmoji)) c.getStyleClass().add("reaction-bar-item-mine");
            c.setMinSize(42, 42);
            c.setMaxSize(42, 42);
            ScaleTransition up = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, iv);
            up.setToX(1.32); up.setToY(1.32);
            up.setInterpolator(REACTION_SPRING);
            TranslateTransition lift = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, iv);
            lift.setToY(-5);
            lift.setInterpolator(REACTION_SPRING);
            ParallelTransition in = new ParallelTransition(up, lift);
            ScaleTransition down = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, iv);
            down.setToX(1); down.setToY(1);
            TranslateTransition drop = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, iv);
            drop.setToY(0);
            ParallelTransition out = new ParallelTransition(down, drop);
            c.setOnMouseEntered(e -> { out.stop(); edu.linkup.utils.Motion.playExclusive(in); });
            c.setOnMouseExited(e -> { in.stop(); edu.linkup.utils.Motion.playExclusive(out); });
            c.setOnMouseClicked(e -> {
                javafx.geometry.Bounds b = iv.localToScreen(iv.getBoundsInLocal());
                javafx.geometry.Point2D p = b != null ? new javafx.geometry.Point2D(b.getCenterX(), b.getCenterY()) : null;
                popup.hide();
                if (menu != null) menu.hide();
                toggleReaction(msg, emoji, p);
            });
            return c;
        };

        for (int i = 0; i < Math.min(edu.linkup.utils.Reactions.BAR_COUNT, all.size()); i++) quick.getChildren().add(cell.apply(all.get(i)));
        for (String e : all) full.getChildren().add(cell.apply(e));

        // Кнопка розгортання
        SVGPath chevron = new SVGPath();
        chevron.setContent("M11.47 17.03L3.97 9.53A0.75 0.75 0 0 1 5.03 8.47L12 15.44L18.97 8.47A0.75 0.75 0 0 1 20.03 9.53L12.53 17.03A0.75 0.75 0 0 1 11.47 17.03Z");
        chevron.getStyleClass().add("reaction-expand-icon");
        StackPane expand = new StackPane(chevron);
        expand.getStyleClass().add("reaction-expand");
        expand.setMinSize(32, 32);
        expand.setMaxSize(32, 32);
        quick.getChildren().add(expand);

        VBox pill = new VBox(quick, full);
        pill.getStyleClass().add("reaction-bar");

        StackPane rootPane = new StackPane(pill);
        rootPane.setPadding(new Insets(14));   // місце під тінь
        rootPane.setStyle(rootStack.getScene().getRoot().getStyle() + "; -fx-background-color: transparent;");
        rootPane.getStyleClass().addAll(rootStack.getScene().getRoot().getStyleClass());
        rootPane.getStylesheets().addAll(rootStack.getScene().getStylesheets());
        rootPane.getStylesheets().addAll(rootStack.getScene().getRoot().getStylesheets());
        popup.getContent().add(rootPane);

        expand.setOnMouseClicked(e -> {
            e.consume();
            quick.setVisible(false);
            quick.setManaged(false);
            full.setVisible(true);
            full.setManaged(true);
            popup.sizeToScene();
            int i = 0;
            for (Node c : full.getChildren()) {
                c.setScaleX(0.3); c.setScaleY(0.3); c.setOpacity(0);
                ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, c);
                s.setToX(1); s.setToY(1);
                s.setInterpolator(REACTION_SPRING);
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, c);
                f.setToValue(1);
                ParallelTransition p = new ParallelTransition(s, f);
                p.setDelay(Duration.millis(12 * i++));
                p.play();
            }
        });

        // Поява: пігулка розкривається, емодзі вискакують по черзі
        pill.setScaleX(0.6); pill.setScaleY(0.6); pill.setOpacity(0);
        int i = 0;
        for (Node c : quick.getChildren()) {
            c.setScaleX(0.2); c.setScaleY(0.2);
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, c);
            s.setToX(1); s.setToY(1);
            s.setInterpolator(REACTION_SPRING);
            s.setDelay(Duration.millis(40 + 28 * i++));
            s.play();
        }
        ScaleTransition ps = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, pill);
        ps.setToX(1); ps.setToY(1);
        ps.setInterpolator(REACTION_SPRING);
        FadeTransition pf = new FadeTransition(edu.linkup.utils.Motion.T_FAST, pill);
        pf.setToValue(1);
        new ParallelTransition(ps, pf).play();

        javafx.stage.Window owner = rootStack.getScene().getWindow();
        popup.show(owner, screenX - 30, screenY - 92);
        reactionPopup = popup;
    }

    // Інтелектуальний пошук слова, по якому клікнули правою кнопкою миші
    private String getWordAtCaret(TextArea textArea) {
        String text = textArea.getText();
        if (text == null || text.isEmpty()) return "";

        int caret = textArea.getCaretPosition();
        if (caret < 0 || caret > text.length()) return "";

        if (caret == text.length()) caret--;
        if (caret < 0) return "";

        int start = caret;
        while (start > 0 && isWordPart(text.charAt(start - 1))) {
            start--;
        }

        int end = caret;
        while (end < text.length() && isWordPart(text.charAt(end))) {
            end++;
        }

        if (start >= end) return "";
        return text.substring(start, end);
    }

    // Перевірка символу (підтримує українську кирилицю, апострофи та дефіси всередині слів)
    private boolean isWordPart(char ch) {
        return Character.isLetterOrDigit(ch) || ch == '\'' || ch == '-' || ch == '_';
    }

    // Метод ініціалізації та красивого відображення цитати в панелі над полем введення
    private void initiateWordReply(edu.linkup.model.Message msg, String quote) {
        if (replyPreviewPane == null || msg == null) return;

        // Якщо був відкритий режим редагування — плавно вимикаємо його
        editingMessage = null;
        hideSpecialPaneAnimated(editPreviewPane);

        this.replyingToMessage = msg;
        this.currentReplyQuote = quote; // Зберігаємо точну цитату слова

        replyPreviewPane.getChildren().clear();
        replyPreviewPane.setManaged(true);
        replyPreviewPane.setVisible(true);

        // Вертикальна акцентна лінія зліва (колір поточної теми додатка)
        VBox accentLine = new VBox();
        accentLine.setPrefWidth(3);
        String accentHex = edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent();
        if (accentHex == null) accentHex = edu.linkup.utils.ThemeManager.DEFAULT_ACCENT;
        accentLine.setStyle("-fx-background-color: " + accentHex + "; -fx-background-radius: 2;");

        // Текстовий блок прев'ю
        VBox textContainer = new VBox(2);
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();

        String senderName = (msg.getSenderEmail() != null) ? msg.getSenderEmail().split("@")[0] : lang.getString("main.my_status");
        Label titleLabel = new Label(lang.getString("main.reply_to") + " " + senderName);
        titleLabel.setStyle("-fx-font-weight: bold; -fx-font-size: 11px; -fx-text-fill: " + accentHex + ";");

        // Виводимо виділене слово/фразу в лапках та красивим італіком
        Label contentLabel = new Label("“" + quote + "”");
        contentLabel.setStyle("-fx-font-size: 11px; -fx-text-fill: rgba(255,255,255,0.6); -fx-font-style: italic;");

        textContainer.getChildren().addAll(titleLabel, contentLabel);

        // Кнопка-хрестик для скасування відповіді
        Label closeBtn = new Label("✕");
        closeBtn.setStyle("-fx-text-fill: rgba(255,255,255,0.4); -fx-cursor: hand; -fx-font-size: 12px; -fx-padding: 0 5 0 0;");
        closeBtn.setOnMouseEntered(e -> closeBtn.setStyle("-fx-text-fill: -fx-danger; -fx-cursor: hand; -fx-font-size: 12px; -fx-padding: 0 5 0 0;"));
        closeBtn.setOnMouseExited(e -> closeBtn.setStyle("-fx-text-fill: rgba(255,255,255,0.4); -fx-cursor: hand; -fx-font-size: 12px; -fx-padding: 0 5 0 0;"));
        closeBtn.setOnMouseClicked(e -> {
            replyPreviewPane.setVisible(false);
            replyPreviewPane.setManaged(false);
            replyingToMessage = null;
            currentReplyQuote = null;
        });

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        replyPreviewPane.getChildren().addAll(accentLine, textContainer, spacer, closeBtn);

        if (inputField != null) {
            inputField.requestFocus(); // Автоматично повертаємо фокус у поле вводу тексту
        }
    }

    private void scrollToAndHighlightMessage(String replyId) {
        if (replyId == null || messagesContainer == null || messagesScroll == null) return;

        Node targetRow = null;
        // 1. Шукаємо потрібний рядок повідомлення в ієрархії чату
        for (Node node : messagesContainer.getChildren()) {
            if (node.getUserData() instanceof Message) {
                Message m = (Message) node.getUserData();
                if (replyId.equals(m.getId())) {
                    targetRow = node;
                    break;
                }
            }
        }

        if (targetRow == null) {
            System.out.println("Оригінальне повідомлення занадто старе або видалене.");
            return;
        }

        final Node finalRow = targetRow;

        // 2. МАТЕМАТИКА СКРОЛУ: Розраховуємо точний Vvalue для відображення повідомлення ПО ЦЕНТРУ
        double containerHeight = messagesContainer.getBoundsInLocal().getHeight();
        double scrollPaneHeight = messagesScroll.getViewportBounds().getHeight();

        double targetY = finalRow.getBoundsInParent().getMinY();
        double rowHeight = finalRow.getBoundsInParent().getHeight(); // Висота самого рядка з повідомленням

        if (containerHeight > scrollPaneHeight) {
            // Знаходимо центр повідомлення в контейнері: targetY + (rowHeight / 2)
            // Віднімаємо половину висоти екрану чату (scrollPaneHeight / 2), щоб змістити viewport в центр
            double desiredScrollTop = (targetY + (rowHeight / 2.0)) - (scrollPaneHeight / 2.0);

            // Переводимо пікселі у відсоткове значення (від 0.0 до 1.0) для ScrollPane
            double vValue = desiredScrollTop / (containerHeight - scrollPaneHeight);

            // Автоматичний захист меж:
            if (vValue < 0) vValue = 0; // Якщо це початок чату — скрол плавно зупиниться на самому верху
            if (vValue > 1) vValue = 1; // Якщо це самий кінець чату — скрол зупиниться в самому низу

            // Плавна анімація прокрутки ScrollPane
            Timeline scrollAnim = new Timeline(new KeyFrame(
                    Duration.millis(350),
                    new KeyValue(messagesScroll.vvalueProperty(), vValue, edu.linkup.utils.Motion.EASE_IN_OUT)
            ));
            scrollAnim.play();
        }

        // 3. ПРЕМІУМ-ПІДСВІЧУВАННЯ (Telegram-style Flash Effect)
        Node bubbleNode = finalRow.lookup(".msg-bubble-sent");
        if (bubbleNode == null) bubbleNode = finalRow.lookup(".msg-bubble-received");
        if (bubbleNode == null) return;

        final Node finalBubble = bubbleNode;

        // Анімація легкого збільшення (пульсація)
        ScaleTransition pulse = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, finalBubble);
        pulse.setFromX(1.0); pulse.setFromY(1.0);
        pulse.setToX(1.03);  pulse.setToY(1.03);
        pulse.setAutoReverse(true);
        pulse.setCycleCount(2);

        // Створюємо ефект неонового свічення під акцентний колір користувача
        String accentHex = edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent();
        if (accentHex == null) accentHex = edu.linkup.utils.ThemeManager.DEFAULT_ACCENT;
        DropShadow glow = new DropShadow(0, Color.web(accentHex));
        finalBubble.setEffect(glow);

        // Плавне розгоряння та згасання тіні
        Timeline flashGlow = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(glow.radiusProperty(), 0)),
                new KeyFrame(edu.linkup.utils.Motion.ui(200), new KeyValue(glow.radiusProperty(), 25)),
                new KeyFrame(edu.linkup.utils.Motion.ui(650), new KeyValue(glow.radiusProperty(), 25)),
                new KeyFrame(Duration.millis(900), new KeyValue(glow.radiusProperty(), 0))
        );

        flashGlow.setOnFinished(e -> finalBubble.setEffect(null));

        pulse.play();
        flashGlow.play();
    }

    // ══════════════════════════════════════════════════════════
    // Згадки ~тег (як @username у Telegram)
    // ══════════════════════════════════════════════════════════

    private int openedChatMentions;

    /** Підказки учасників у полі вводу + кнопка «до згадки». */
    private void setupMentions() {
        if (inputField == null) return;
        mentionAc = new edu.linkup.utils.Mentions.Autocomplete(inputField,
                () -> currentChatHead != null && !currentChatHead.isSecret() ? currentChatParticipants : List.of(),
                (u, circle) -> loadAvatarAsync(u.getAvatarUrl(), circle, u.getFullName()));
        botCmdPopup = new edu.linkup.utils.BotCommands.Popup(inputField, this::currentBotCommands, cmd -> {
            inputField.setText(cmd);
            onSendMessage();
        });
        Platform.runLater(this::buildMentionJumpButton);
    }

    /** id повідомлень, які вже приходили з сервера в опитуванні (лише їх можна вважати видаленими). */
    private final java.util.Set<String> polledSeenIds = new java.util.HashSet<>();

    /**
     * Повідомлення, яке раніше було в «хвості» з сервера, а тепер зникло (видалив автор, напр. бот), — прибрати з екрана.
     * Враховуємо лише проміжок часу, який покриває отриманий хвіст.
     */
    private void removeMessagesDeletedOnServer(List<edu.linkup.model.Message> tail) {
        if (tail == null || tail.isEmpty()) return;
        java.time.LocalDateTime oldest = null;
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (edu.linkup.model.Message m : tail) {
            if (m.getId() != null) ids.add(m.getId());
            if (m.getTimestamp() != null && (oldest == null || m.getTimestamp().isBefore(oldest))) oldest = m.getTimestamp();
        }
        if (oldest == null) return;
        List<String> gone = new ArrayList<>();
        for (java.util.Map.Entry<String, edu.linkup.model.Message> e : loadedMessagesMap.entrySet()) {
            edu.linkup.model.Message m = e.getValue();
            if (!ids.contains(e.getKey()) && polledSeenIds.contains(e.getKey())
                    && m.getTimestamp() != null && m.getTimestamp().isAfter(oldest)) gone.add(e.getKey());
        }
        for (String id : gone) {
            loadedMessagesMap.remove(id);
            polledSeenIds.remove(id);
            messagesContainer.getChildren().removeIf(n -> n.getUserData() instanceof edu.linkup.model.Message um && id.equals(um.getId()));
        }
        polledSeenIds.addAll(ids);
    }

    // ───────────────────────── Боти в чаті ─────────────────────────

    private Button botMenuBtn;

    /** Особистий чат, де співрозмовник — бот (з кешу). */
    private boolean isBotChat(edu.linkup.model.ChatHead c) {
        return c != null && "private".equals(c.getType()) && c.getPartnerId() != null
                && edu.linkup.utils.BotCommands.cached(c.getPartnerId()) != null;
    }

    /** Значок «БОТ» біля імені (шапка чату, список чатів, підпис у групі). */
    private Node botBadge(boolean large) {
        Label l = new Label(tr("bots.badge", "БОТ"));
        l.setGraphic(edu.linkup.utils.BotCommands.robotIcon(large ? 12 : 10, Color.WHITE));
        l.setGraphicTextGap(3);
        l.getStyleClass().addAll("bot-badge", large ? "bot-badge-lg" : "bot-badge-sm");
        l.setId("bot-badge");
        l.setMinWidth(Region.USE_PREF_SIZE);
        Tooltip.install(l, new Tooltip(tr("bots.badge_tip", "Це бот — автоматичний акаунт, яким керує програма")));
        return l;
    }

    /** Свіжі команди ботів чату (бот міг змінити меню через setMyCommands) — і перемалювати відкрите меню. */
    private void refreshChatBotCommands() {
        List<String> ids = new ArrayList<>();
        for (edu.linkup.utils.BotCommands.Info i : currentChatBots()) ids.add(i.id());
        if (ids.isEmpty()) return;
        final String chatId = currentChatHead == null ? null : currentChatHead.getChatId();
        edu.linkup.utils.BotCommands.invalidateBots(ids);
        edu.linkup.utils.BotCommands.lookupAsync(ids, () -> {
            if (currentChatHead == null || !currentChatHead.getChatId().equals(chatId)) return;
            updateBotMenuButton();
            if (botCmdPopup != null && botCmdPopup.isShowing()) { botCmdPopup.hide(); botCmdPopup.toggleAll(); }
        });
    }

    /** Список чатів: дізнатися, хто зі співрозмовників бот, і позначити їх. */
    private void ensureSidebarBots() {
        List<String> ids = new ArrayList<>();
        for (Node n : chatListContainer.getChildren()) {
            if (n.getUserData() instanceof edu.linkup.model.ChatHead c && "private".equals(c.getType())
                    && c.getPartnerId() != null && !edu.linkup.utils.BotCommands.isKnown(c.getPartnerId())) ids.add(c.getPartnerId());
        }
        if (!ids.isEmpty()) edu.linkup.utils.BotCommands.lookupAsync(ids, this::decorateSidebarBots);
    }

    private void decorateSidebarBots() {
        for (Node n : chatListContainer.getChildren()) {
            if (!(n.getUserData() instanceof edu.linkup.model.ChatHead c) || !isBotChat(c)) continue;
            Node name = n.lookup(".chat-item-name");
            if (!(name != null && name.getParent() instanceof HBox nameBox) || nameBox.lookup("#bot-badge") != null) continue;
            nameBox.getChildren().removeIf(x -> x.getStyleClass().contains("streak-badge"));
            nameBox.getChildren().add(nameBox.getChildren().indexOf(name) + 1, botBadge(false));
        }
        if (isBotChat(currentChatHead)) applyBotHeader();
    }

    // ── Кнопки під повідомленнями ботів ──
    private volatile long fastPollUntil = 0;
    /** Чати, де ми вже бачили ботів, — щоб підвантажувати їхні кнопки ще до першого малювання. */
    private final java.util.Set<String> chatsWithBots = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** У поточному чаті є боти (оновлюється в потоці JavaFX; читає фоновий опитувач). */
    private volatile boolean chatHasBots = false;
    private volatile String botKbChatId;
    private volatile String botKbSince;
    private final java.util.Set<String> botKbPending = new java.util.LinkedHashSet<>();
    private PauseTransition botKbTimer;

    private boolean isBotSender(edu.linkup.model.Message m) {
        return m != null && m.getSenderId() != null && edu.linkup.utils.BotCommands.cached(m.getSenderId()) != null;
    }

    /** Новий рядок повідомлення: кнопки з кешу одразу, або дозавантажити пачкою. */
    private void decorateBotKeyboard(HBox row, edu.linkup.model.Message m) {
        if (m.getId() == null || !isBotSender(m)) return;
        if (edu.linkup.utils.BotKeyboards.isKnown(m.getId())) attachBotKeyboard(row, m.getId());
        else queueBotKeyboard(m.getId());
    }

    private void queueBotKeyboard(String messageId) {
        botKbPending.add(messageId);
        if (botKbTimer == null) {
            botKbTimer = new PauseTransition(Duration.millis(120));
            botKbTimer.setOnFinished(e -> flushBotKeyboards());
        }
        if (botKbTimer.getStatus() != javafx.animation.Animation.Status.RUNNING) botKbTimer.playFromStart();
    }

    private void flushBotKeyboards() {
        if (botKbPending.isEmpty() || currentChatHead == null) return;
        final String chatId = currentChatHead.getChatId();
        final List<String> ids = new ArrayList<>(botKbPending);
        botKbPending.clear();
        new Thread(() -> {
            edu.linkup.utils.BotKeyboards.Result r = edu.linkup.utils.BotKeyboards.fetch(chatId, ids, null);
            Platform.runLater(() -> {
                if (currentChatHead == null || !chatId.equals(currentChatHead.getChatId())) return;
                if (botKbSince == null && r.now() != null) botKbSince = r.now();
                applyBotKeyboards(ids);
            });
        }, "bot-kb").start();
    }

    /** Ботів дізналися пізніше за рендер — пройтись по видимих повідомленнях. */
    private void rescanBotKeyboards() {
        for (Node n : messagesContainer.getChildren()) {
            if (n instanceof HBox row && row.getUserData() instanceof edu.linkup.model.Message m && !isMessageFromMe(m)) decorateBotKeyboard(row, m);
        }
        if (botKbSince == null && !currentChatBots().isEmpty() && botKbPending.isEmpty() && currentChatHead != null) {
            final String chatId = currentChatHead.getChatId();
            new Thread(() -> {
                edu.linkup.utils.BotKeyboards.Result r = edu.linkup.utils.BotKeyboards.fetch(chatId, null, null);
                Platform.runLater(() -> {
                    if (currentChatHead == null || !chatId.equals(currentChatHead.getChatId())) return;
                    if (botKbSince == null && r.now() != null) botKbSince = r.now();
                    applyBotKeyboards(r.changed());
                });
            }, "bot-kb").start();
        }
    }

    private void applyBotKeyboards(java.util.Collection<String> ids) {
        if (ids == null || ids.isEmpty()) return;
        java.util.Set<String> set = new java.util.HashSet<>(ids);
        for (Node n : messagesContainer.getChildren()) {
            if (n instanceof HBox row && row.getUserData() instanceof edu.linkup.model.Message m && set.contains(m.getId())) attachBotKeyboard(row, m.getId());
        }
    }

    private void attachBotKeyboard(HBox row, String messageId) {
        Node bn = row.lookup(".msg-bubble-received");
        if (!(bn instanceof VBox bubble)) return;
        bubble.getChildren().removeIf(c -> "bot-kb".equals(c.getId()));
        List<List<edu.linkup.utils.BotKeyboards.Btn>> rows = edu.linkup.utils.BotKeyboards.get(messageId);
        if (rows.isEmpty()) return;
        Node kb = edu.linkup.utils.BotKeyboards.build(rows, (b, ui) -> pressBotButton(messageId, b, ui));
        int idx = bubble.getChildren().size();
        for (int i = 0; i < bubble.getChildren().size(); i++) if (!bubble.getChildren().get(i).isManaged()) { idx = i; break; }
        bubble.getChildren().add(idx, kb);
    }

    private void pressBotButton(String messageId, edu.linkup.utils.BotKeyboards.Btn b, Button ui) {
        if (b.isUrl()) { openExternalUrl(b.url()); return; }
        if (ui.isDisabled()) return;
        String label = ui.getText();
        ui.setDisable(true);
        ui.setText("⏳ " + label);
        fastPollUntil = System.currentTimeMillis() + 8000;
        new Thread(() -> {
            edu.linkup.utils.BotKeyboards.Answer a = edu.linkup.utils.BotKeyboards.press(messageId, b.data());
            Platform.runLater(() -> {
                ui.setDisable(false);
                ui.setText(label);
                if (a.error() != null) {
                    showToast(a.error().contains("BUTTON_GONE") ? tr("bots.btn_gone", "Ця кнопка вже неактивна")
                            : a.error().contains("TOO_FAST") ? tr("bots.btn_fast", "Забагато натискань — зачекайте трохи")
                            : a.error().contains("BOT_DISABLED") ? tr("bots.status_off", "бот · вимкнений")
                            : tr("common.send_error", "Помилка відправки"));
                } else if (a.text() != null) {
                    if (a.alert()) Alerts.showModal(rootStack, currentChatHead != null ? currentChatHead.getName() : "", a.text(), Alerts.AlertType.INFO);
                    else showToast(a.text());
                }
            });
        }, "bot-press").start();
    }

    /** Кнопка «Меню» ліворуч від поля введення — список команд ботів цього чату. */
    private void updateBotMenuButton() {
        if (inputField == null || !(inputField.getParent() instanceof HBox capsule)) return;
        if (botMenuBtn == null) {
            botMenuBtn = new Button(tr("bots.menu", "Меню"));
            botMenuBtn.setGraphic(edu.linkup.utils.BotCommands.robotIcon(15, Color.WHITE));
            botMenuBtn.getStyleClass().add("bot-menu-btn");
            botMenuBtn.setFocusTraversable(false);
            botMenuBtn.setOnAction(e -> {
                if (botCmdPopup == null) return;
                boolean opening = !botCmdPopup.isShowing();
                botCmdPopup.toggleAll();
                if (opening) refreshChatBotCommands();
            });
            Tooltip.install(botMenuBtn, new Tooltip(tr("bots.menu_tip", "Команди бота — або введіть «/»")));
        }
        chatHasBots = !currentChatBots().isEmpty();
        if (chatHasBots && currentChatHead != null) chatsWithBots.add(currentChatHead.getChatId());
        boolean show = !inputField.isDisabled() && !currentBotCommands().isEmpty();
        if (show && !capsule.getChildren().contains(botMenuBtn)) {
            int idx = capsule.getChildren().indexOf(inputField);
            capsule.getChildren().add(Math.max(0, idx), botMenuBtn);
        }
        botMenuBtn.setVisible(show);
        botMenuBtn.setManaged(show);
    }

    private edu.linkup.utils.BotCommands.Popup botCmdPopup;

    /** Учасники поточного чату, які є ботами (з кешу bots.info). */
    private List<edu.linkup.utils.BotCommands.Info> currentChatBots() {
        List<edu.linkup.utils.BotCommands.Info> out = new ArrayList<>();
        if (currentChatHead == null || currentChatHead.isSecret()) return out;
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        if ("private".equals(currentChatHead.getType()) && currentChatHead.getPartnerId() != null) ids.add(currentChatHead.getPartnerId());
        for (User u : currentChatParticipants) if (u.getId() != null) ids.add(u.getId());
        for (String id : ids) {
            edu.linkup.utils.BotCommands.Info i = edu.linkup.utils.BotCommands.cached(id);
            if (i != null && !i.deleted()) out.add(i);
        }
        return out;
    }

    /** Меню «/» — команди всіх ботів чату. */
    private List<edu.linkup.utils.BotCommands.Entry> currentBotCommands() {
        List<edu.linkup.utils.BotCommands.Entry> out = new ArrayList<>();
        for (edu.linkup.utils.BotCommands.Info bot : currentChatBots()) {
            String tag = null;
            for (User u : currentChatParticipants) if (bot.id().equals(u.getId())) tag = u.getLinkTag();
            for (edu.linkup.utils.BotCommands.Command c : bot.commands()) {
                out.add(new edu.linkup.utils.BotCommands.Entry(c.command(), c.description(), tag));
            }
        }
        return out;
    }

    /** Особистий чат із ботом: id бота або null. */
    private String currentBotPartnerId() {
        if (currentChatHead == null || !"private".equals(currentChatHead.getType())) return null;
        String id = currentChatHead.getPartnerId();
        return edu.linkup.utils.BotCommands.cached(id) != null ? id : null;
    }

    /** Ім'я автора повідомлення для цитати у відповіді (замість частини пошти). */
    private String replySenderName(edu.linkup.model.Message m) {
        String id = m.getSenderId();
        if (id != null && currentUser != null && id.equals(currentUser.getId())) return displayName(currentUser);
        if (id != null) {
            for (User u : currentChatParticipants) if (id.equals(u.getId())) return displayName(u);
            if (currentChatHead != null && id.equals(currentChatHead.getPartnerId()) && currentChatHead.getName() != null) return currentChatHead.getName();
        }
        String email = m.getSenderEmail();
        if (email != null && !email.endsWith("@hidden.linkup")) return email.split("@")[0];
        return tr("chat.reply_someone", "Повідомлення");
    }

    private static String displayName(User u) {
        String n = ((u.getFirstName() == null ? "" : u.getFirstName()) + " " + (u.getLastName() == null ? "" : u.getLastName())).trim();
        if (!n.isEmpty()) return n;
        return u.getLinkTag() != null ? "~" + u.getLinkTag() : "?";
    }

    /** Шапка чату з ботом: «бот» замість онлайн-статусу. */
    private void applyBotHeader() {
        String botId = currentBotPartnerId();
        if (botId == null || chatHeaderStatus == null) return;
        edu.linkup.utils.BotCommands.Info info = edu.linkup.utils.BotCommands.cached(botId);
        chatHeaderStatus.getStyleClass().removeAll("status-online", "status-offline");
        if (chatHeaderName != null) {
            chatHeaderName.setGraphic(botBadge(true));
            chatHeaderName.setContentDisplay(ContentDisplay.RIGHT);
            chatHeaderName.setGraphicTextGap(8);
        }
        headerStreakKey = null;
        updateHeaderStreak();   // у чаті з ботом немає ланцюжка й тотема
        chatHeaderStatus.setText(info != null && info.deleted() ? tr("bots.status_deleted", "бот видалений")
                : info != null && !info.enabled() ? tr("bots.status_off", "бот · вимкнений")
                : tr("bots.status", "бот"));
    }

    /** Текст повідомлення з клікабельними ~тегами й посиланнями. */
    private javafx.scene.text.TextFlow buildRichMessageText(String content, boolean mine) {
        boolean dark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
        Color text = mine || dark ? Color.WHITE : Color.web("#000000");
        Color accent = edu.linkup.utils.ProfileDecor.parse(edu.linkup.utils.ThemeManager.getInstance().getCurrentAccent(), Color.web(edu.linkup.utils.Design.ACCENT));
        Color link = dark ? accent.deriveColor(0, 0.75, 1.45, 1) : accent;
        String myTag = currentUser != null ? currentUser.getLinkTag() : null;
        return edu.linkup.utils.Mentions.richText(content, 14, text, link, mine,
                tag -> myTag != null && tag.equalsIgnoreCase(myTag),
                this::openMentionProfile, this::openExternalUrl);
    }

    /** Клік по ~тегу: свій профіль, учасник чату або пошук за тегом. */
    private void openMentionProfile(String tag) {
        if (tag == null || tag.isBlank()) return;
        if (currentUser != null && tag.equalsIgnoreCase(currentUser.getLinkTag())) { openSelfPeek(); return; }
        for (User u : currentChatParticipants) {
            if (u.getLinkTag() != null && u.getLinkTag().equalsIgnoreCase(tag)) {
                openUserProfile(profileKey(u));
                return;
            }
        }
        new Thread(() -> {
            User u = supabaseService.findUserByTag(tag);
            Platform.runLater(() -> {
                if (u != null) openUserProfile(profileKey(u));
                else showToast(edu.linkup.utils.I18n.f("mention.not_found", "Користувача ~{0} не знайдено", tag));
            });
        }, "mention-open").start();
    }

    /** Ключ для openUserProfile: пошта, а якщо її приховано — «id@hidden.linkup» (сервер відкриває за id). */
    private static String profileKey(User u) {
        if (u.getEmail() != null && !u.getEmail().isBlank()) return u.getEmail();
        return u.getId() + "@hidden.linkup";
    }

    private void openExternalUrl(String url) {
        if (url == null || !url.matches("(?i)^https?://.+")) return;
        new Thread(() -> {
            try { edu.linkup.utils.Os.browse(java.net.URI.create(url)); }
            catch (Exception e) { System.err.println("[open-url] " + e.getMessage()); }
        }, "open-url").start();
    }

    /** Після завантаження чату: останні N повідомлень, що згадують мене, — у чергу кнопки «~». */
    private void preparePendingMentions(List<edu.linkup.model.Message> msgs) {
        pendingMentionIds.clear();
        if (msgs != null && openedChatMentions > 0) {
            List<String> ids = new ArrayList<>();
            for (edu.linkup.model.Message m : msgs) if (m.isMentionsMe() && !isMessageFromMe(m)) ids.add(m.getId());
            int from = Math.max(0, ids.size() - openedChatMentions);
            pendingMentionIds.addAll(ids.subList(from, ids.size()));
        }
        openedChatMentions = 0;
        updateMentionJumpButton();
    }

    /** Нове повідомлення з поллера згадує мене у відкритому чаті — додаємо в чергу. */
    private void notePendingMention(edu.linkup.model.Message m) {
        if (m == null || !m.isMentionsMe() || isMessageFromMe(m) || m.getId() == null) return;
        if (!pendingMentionIds.contains(m.getId())) pendingMentionIds.addLast(m.getId());
        updateMentionJumpButton();
    }

    private void buildMentionJumpButton() {
        if (messagesScroll == null || !(messagesScroll.getParent() instanceof StackPane host) || mentionJumpBtn != null) return;
        Label tilde = new Label("~");
        tilde.getStyleClass().add("mention-jump-icon");
        mentionJumpCount = new Label();
        mentionJumpCount.getStyleClass().add("mention-jump-count");
        StackPane.setAlignment(mentionJumpCount, Pos.TOP_RIGHT);
        StackPane.setMargin(mentionJumpCount, new Insets(-6, -6, 0, 0));
        mentionJumpBtn = new StackPane(tilde, mentionJumpCount);
        mentionJumpBtn.getStyleClass().add("mention-jump-btn");
        mentionJumpBtn.setMinSize(42, 42);
        mentionJumpBtn.setMaxSize(42, 42);
        mentionJumpBtn.setPickOnBounds(false);
        javafx.scene.control.Tooltip.install(mentionJumpBtn, new javafx.scene.control.Tooltip(tr("mention.jump", "До згадки")));
        mentionJumpBtn.setOnMouseClicked(e -> jumpToNextMention());
        StackPane.setAlignment(mentionJumpBtn, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(mentionJumpBtn, new Insets(0, 22, 18, 0));
        mentionJumpBtn.setVisible(false);
        mentionJumpBtn.setManaged(false);
        host.getChildren().add(mentionJumpBtn);
    }

    private void updateMentionJumpButton() {
        if (mentionJumpBtn == null) return;
        int n = pendingMentionIds.size();
        mentionJumpCount.setText(n > 99 ? "99+" : String.valueOf(n));
        boolean show = n > 0;
        if (show == mentionJumpBtn.isVisible()) return;
        mentionJumpBtn.setVisible(true);
        mentionJumpBtn.setManaged(false);
        ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, mentionJumpBtn);
        st.setFromX(show ? 0.4 : 1); st.setFromY(show ? 0.4 : 1);
        st.setToX(show ? 1 : 0.4); st.setToY(show ? 1 : 0.4);
        FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_BASE, mentionJumpBtn);
        ft.setFromValue(show ? 0 : 1);
        ft.setToValue(show ? 1 : 0);
        ParallelTransition pt = new ParallelTransition(st, ft);
        pt.setOnFinished(e -> mentionJumpBtn.setVisible(show));
        pt.play();
    }

    /** Найстаріша непереглянута згадка — по центру екрана з підсвіткою. */
    private void jumpToNextMention() {
        String id = pendingMentionIds.pollFirst();
        updateMentionJumpButton();
        if (id != null) scrollToAndHighlightMessage(id);
    }

    private HBox buildMessageRow(edu.linkup.model.Message msg, boolean isMyMessage) {
        return addMessageBubbleInternal(
                msg.getContent(), isMyMessage, true,
                msg.isRead(), false, msg
        );
    }

    private void openVideoPreview(String videoUrl, javafx.scene.image.Image poster, StackPane videoPane) {
        if (videoUrl == null || videoUrl.isEmpty()) return;

        if (edu.linkup.utils.VideoCacheManager.isCached(videoUrl)) {
            File cachedFile = edu.linkup.utils.VideoCacheManager.getCachedFile(videoUrl);
            openVideoInAppOverlay(cachedFile.toURI().toString(), poster, videoPane);
            return;
        }

        // Відео з секретного чату: завантажити шифротекст, розшифрувати в тимчасовий файл і грати його
        if (edu.linkup.utils.SecureMedia.isSealed(videoUrl)) {
            showToast(tr("e2e.decrypting", "Розшифрування…"));
            new Thread(() -> {
                try {
                    File plain = edu.linkup.utils.SecureMedia.openToFile(videoUrl, ".mp4");
                    Platform.runLater(() -> openVideoInAppOverlay(plain.toURI().toString(), poster, videoPane));
                } catch (Exception ex) {
                    Platform.runLater(() -> showToast(tr("e2e.decrypt_failed", "Не вдалося розшифрувати вкладення")));
                }
            }, "e2e-video").start();
            return;
        }

        // Старий Cloudinary: відео там більше немає
        if (edu.linkup.utils.MediaUrls.isLegacyCloudinary(videoUrl)) {
            showToast(edu.linkup.utils.MediaRestore.hint(edu.linkup.utils.MediaRestore.Outcome.GONE));
            return;
        }

        showToast(tr("video.analyzing", "Аналіз відео…"));

        new Thread(() -> {
            // Файл міг переїхати в архів (404/400) — просимо повернути, а не відкриваємо порожній плеєр
            int status = edu.linkup.utils.MediaUrls.isOurs(videoUrl) ? edu.linkup.utils.MediaRestore.status(videoUrl) : 200;
            if (status == 404 || status == 400) {
                edu.linkup.utils.MediaRestore.recover(videoUrl,
                        () -> openVideoPreview(videoUrl, poster, videoPane),
                        outcome -> showToast(edu.linkup.utils.MediaRestore.hint(outcome)));
                return;
            }
            edu.linkup.utils.MediaRestore.forget(videoUrl);
            long fileSize = edu.linkup.utils.VideoCacheManager.getRemoteFileSize(videoUrl);
            long triggerSize = 50L * 1024L * 1024L; // 50 МБ

            if (fileSize > triggerSize) {
                // Якщо скачуємо — передаємо лоадеру інструкцію після успіху запустити оверлей з анімацією
                Platform.runLater(() -> showVideoDownloadOverlayWithAnimation(videoUrl, fileSize, poster, videoPane));
            } else {
                Platform.runLater(() -> openVideoInAppOverlay(videoUrl, poster, videoPane));
            }
        }).start();
    }

    /** Відео на весь екран: летить кадр-прев'ю, після прильоту — плеєр (controller.chat.MediaViewer). */
    private void openVideoInAppOverlay(String videoPath, javafx.scene.image.Image poster, StackPane videoPane) {
        edu.linkup.controller.chat.MediaViewer.showVideo(videoPath, poster, videoPane);
    }

    /**
     * Адаптація лоадера (для великих відео від отримувача), щоб після скачування відео теж вилітало з бульбашки
     */
    private void showVideoDownloadOverlayWithAnimation(String videoUrl, long totalBytes, javafx.scene.image.Image poster, StackPane videoPane) {
        if (rootStack == null) return;

        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.75);");

        VBox container = new VBox(15);
        container.setAlignment(Pos.CENTER);
        container.setMaxWidth(340);
        container.setStyle("-fx-background-color: -fx-bg-primary; -fx-background-radius: 16; -fx-padding: 30;");

        ProgressIndicator progressIndicator = new ProgressIndicator(0);
        progressIndicator.setMaxSize(55, 55);
        progressIndicator.setStyle("-fx-progress-color: -fx-accent;");

        Label titleLabel = new Label("📥 " + tr("video.downloading", "Завантаження відео…"));
        titleLabel.setStyle("-fx-font-size: 15px; -fx-font-weight: bold; -fx-text-fill: -fx-text-primary;");
        Label statusLabel = new Label("0% (0 / " + (totalBytes / 1024 / 1024) + " " + tr("unit.mb", "МБ") + ")");
        statusLabel.setStyle("-fx-font-size: 13px; -fx-text-fill: -fx-text-muted;");

        container.getChildren().addAll(titleLabel, progressIndicator, statusLabel);
        overlay.getChildren().add(container);
        rootStack.getChildren().add(overlay);

        new Thread(() -> {
            File targetFile = edu.linkup.utils.VideoCacheManager.getCachedFile(videoUrl);
            byte[] buffer = new byte[8192];
            long downloadedBytes = 0;

            try (InputStream is = new java.io.BufferedInputStream(new URL(videoUrl).openStream());
                 OutputStream os = new java.io.BufferedOutputStream(new java.io.FileOutputStream(targetFile))) {

                int bytesRead;
                while ((bytesRead = is.read(buffer)) != -1) {
                    os.write(buffer, 0, bytesRead);
                    downloadedBytes += bytesRead;
                    final double progress = (double) downloadedBytes / totalBytes;
                    final long currentMb = downloadedBytes / 1024 / 1024;
                    final long totalMb = totalBytes / 1024 / 1024;

                    Platform.runLater(() -> {
                        progressIndicator.setProgress(progress);
                        statusLabel.setText((int)(progress * 100) + "% (" + currentMb + " / " + totalMb + " " + tr("unit.mb", "МБ") + ")");
                    });
                }
                os.flush();

                Platform.runLater(() -> {
                    rootStack.getChildren().remove(overlay);
                    // 🔥 ЗАПУСК ОВЕРЛЕЮ ПІСЛЯ ЗАВАНТАЖЕННЯ КЕШУ
                    openVideoInAppOverlay(targetFile.toURI().toString(), poster, videoPane);
                });

            } catch (Exception e) {
                Platform.runLater(() -> {
                    rootStack.getChildren().remove(overlay);
                    openVideoInAppOverlay(videoUrl, poster, videoPane);
                });
            }
        }).start();
    }

    /** Фото на весь екран з польотом із бульбашки й назад (controller.chat.MediaViewer). */
    private void openImageFullscreen(javafx.scene.image.Image image, ImageView chatImageView) {
        edu.linkup.controller.chat.MediaViewer.showImage(image, chatImageView);
    }
    // аудіоплеєр
    private Node createAudioPlayer(String url, String fileName, boolean isMyMessage) {
        HBox playerBox = new HBox(12);
        playerBox.setAlignment(Pos.CENTER_LEFT);
        playerBox.setPrefWidth(260);

        playerBox.getStyleClass().addAll(isMyMessage ? "audio-player-sent" : "audio-player-received", TRACK);

        MediaPlayer mediaPlayer;
        // візуалка
        try {
            Media media = new Media(url);
            mediaPlayer = new MediaPlayer(media);
            trackNamesMap.put(mediaPlayer, fileName);
            activePlayers.add(mediaPlayer);
        } catch (Exception e) {
            return new Label(tr("audio.error", "Помилка аудіо"));
        }

        javafx.scene.control.Button playBtn = new javafx.scene.control.Button();
        playBtn.getStyleClass().add("audio-play-btn");

        SVGPath playIcon = new SVGPath();
        playIcon.setContent("M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z");
        playIcon.getStyleClass().add("audio-play-icon");
        playBtn.setGraphic(playIcon);

        playBtn.setOnMousePressed(e -> {
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, playBtn);
            st.setToX(0.9); st.setToY(0.9);
            edu.linkup.utils.Motion.playExclusive(st);
        });
        playBtn.setOnMouseReleased(e -> {
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, playBtn);
            st.setToX(1.0); st.setToY(1.0);
            st.setInterpolator(edu.linkup.utils.Motion.SPRING);
            edu.linkup.utils.Motion.playExclusive(st);
        });

        VBox infoBox = new VBox(4);
        infoBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(infoBox, javafx.scene.layout.Priority.ALWAYS);

        String cleanName = fileName.length() > 25 ? fileName.substring(0, 22) + "..." : fileName;
        Label nameLabel = new Label(cleanName);
        nameLabel.getStyleClass().add("audio-title");

        HBox controlsBox = new HBox(8);
        controlsBox.setAlignment(Pos.CENTER_LEFT);

        Slider slider = new Slider(0, 100, 0);
        slider.getStyleClass().add("audio-slider");
        HBox.setHgrow(slider, javafx.scene.layout.Priority.ALWAYS);

        Label timeLabel = new Label("00:00");
        timeLabel.getStyleClass().add("audio-time");
        timeLabel.setMinWidth(35);

        controlsBox.getChildren().addAll(slider, timeLabel);
        infoBox.getChildren().addAll(nameLabel, controlsBox);

        // логіка
        playBtn.setOnAction(e -> {
            MediaPlayer.Status status = mediaPlayer.getStatus();
            if (status == MediaPlayer.Status.UNKNOWN || status == MediaPlayer.Status.HALTED) return;

            if (status == MediaPlayer.Status.PAUSED || status == MediaPlayer.Status.READY || status == MediaPlayer.Status.STOPPED) {
                stopAllOtherPlayers(mediaPlayer);
                activateGlobalPlayer(mediaPlayer, fileName);
                mediaPlayer.play();
            } else {
                mediaPlayer.pause();
            }
        });

        mediaPlayer.statusProperty().addListener((obs, oldStatus, newStatus) -> {
            if (newStatus == MediaPlayer.Status.PLAYING) {
                playIcon.setContent("M20.25 4.5L20.25 19.5A1.5 1.5 0 0 1 18.75 21L15 21A1.5 1.5 0 0 1 13.5 19.5L13.5 4.5A1.5 1.5 0 0 1 15 3L18.75 3A1.5 1.5 0 0 1 20.25 4.5ZM9 3L5.25 3A1.5 1.5 0 0 0 3.75 4.5L3.75 19.5A1.5 1.5 0 0 0 5.25 21L9 21A1.5 1.5 0 0 0 10.5 19.5L10.5 4.5A1.5 1.5 0 0 0 9 3Z");
            } else {
                playIcon.setContent("M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z");
                if (newStatus == MediaPlayer.Status.STOPPED) {
                    slider.setValue(0);
                    Platform.runLater(() -> timeLabel.setText("00:00"));
                }
            }
        });

        mediaPlayer.currentTimeProperty().addListener((obs, oldTime, newTime) -> {
            if (!slider.isValueChanging()) {
                double total = mediaPlayer.getTotalDuration().toMillis();
                double current = newTime.toMillis();
                if (total > 0) {
                    slider.setValue((current / total) * 100);
                    Platform.runLater(() -> timeLabel.setText(formatTime(current)));
                }
            }
        });

        slider.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (slider.isPressed()) {
                double total = mediaPlayer.getTotalDuration().toMillis();
                mediaPlayer.seek(Duration.millis(total * (newVal.doubleValue() / 100.0)));
            }
        });

        slider.setOnMousePressed(e -> {
            double total = mediaPlayer.getTotalDuration().toMillis();
            double mouseX = e.getX();
            double width = slider.getWidth();
            slider.setValue((mouseX / width) * 100);
            mediaPlayer.seek(Duration.millis(total * (mouseX / width)));
        });

        mediaPlayer.setOnEndOfMedia(() -> mediaPlayer.stop());

        playerBox.getChildren().addAll(playBtn, infoBox);
        playerBox.getProperties().put(TRACK, mediaPlayer);
        return playerBox;
    }

    private static final String TRACK = "audio-track";

    /**
     * Треки відкритого чату в порядку стрічки (голосові сюди не входять). Саме зі стрічки: в activePlayers
     * лишаються й програвачі рядків, які вже перемальовано, — той самий трек був би двічі.
     */
    private List<MediaPlayer> audioTracks() {
        List<MediaPlayer> out = new ArrayList<>();
        for (Node row : messagesContainer.getChildren())
            for (Node box : row.lookupAll(".audio-track"))
                if (box.getProperties().get(TRACK) instanceof MediaPlayer p && !out.contains(p)) out.add(p);
        if (currentActivePlayer != null && !out.contains(currentActivePlayer) && trackNamesMap.containsKey(currentActivePlayer))
            out.add(0, currentActivePlayer);   // грає трек з іншого чату
        return out;
    }

    private void skipTrack(int step) {
        List<MediaPlayer> tracks = audioTracks();
        int i = tracks.indexOf(currentActivePlayer);
        if (i < 0) return;
        if (step < 0 && (i == 0 || currentActivePlayer.getCurrentTime().toSeconds() > 3)) {   // як у музичних програмах: спершу на початок
            currentActivePlayer.seek(Duration.ZERO);
            return;
        }
        if (i + step >= 0 && i + step < tracks.size()) playTrack(tracks.get(i + step));
    }

    private void playTrack(MediaPlayer next) {
        if (currentActivePlayer != null && currentActivePlayer != next) currentActivePlayer.stop();
        stopAllOtherPlayers(next);
        activateGlobalPlayer(next, trackNamesMap.getOrDefault(next, ""));
        next.play();
    }

    private void openNowPlaying() {
        if (playerThumb == null) return;
        edu.linkup.controller.chat.NowPlaying.open(rootStack, globalPlayerPanel, playerThumb, new edu.linkup.controller.chat.NowPlaying.Host() {
            @Override public MediaPlayer player() { return currentActivePlayer; }
            @Override public List<MediaPlayer> tracks() {
                List<MediaPlayer> t = audioTracks();
                return t.isEmpty() && currentActivePlayer != null ? List.of(currentActivePlayer) : t;
            }
            @Override public String name(MediaPlayer p) { return trackNamesMap.getOrDefault(p, ""); }
            @Override public void play(MediaPlayer p) { playTrack(p); }
            @Override public void toggle() { onGlobalPlayPause(); }
            @Override public void skip(int step) { skipTrack(step); }
            @Override public javafx.beans.property.DoubleProperty volume() { return globalVolumeSlider.valueProperty(); }
            @Override public boolean reveal(MediaPlayer p) {
                for (Node box : messagesContainer.lookupAll(".audio-track")) {
                    Message m = box.getProperties().get(TRACK) == p ? ownerMessage(box) : null;
                    if (m == null) continue;
                    scrollToAndHighlightMessage(m.getId());
                    return true;
                }
                return false;
            }
        });
    }

    /** Мініатюра обкладинки в міні-плеєрі. */
    private StackPane playerThumb;

    private void showPlayerCover() {
        if (playerThumb == null || currentActivePlayer == null) return;
        MediaPlayer p = currentActivePlayer;
        playerThumb.getChildren().setAll(edu.linkup.controller.chat.NowPlaying.cover(
                edu.linkup.controller.chat.NowPlaying.coverOf(p), trackNamesMap.getOrDefault(p, ""), 38, 7));
    }

    private void stopAllOtherPlayers(MediaPlayer current) {
        for (MediaPlayer mp : activePlayers) {
            if (mp != current) {
                mp.pause();
            }
        }
    }

    private String formatTime(double millis) {
        int seconds = (int) (millis / 1000) % 60;
        int minutes = (int) (millis / (1000 * 60));
        return String.format("%02d:%02d", minutes, seconds);
    }

    private void disposeAudioPlayers() {
        List<MediaPlayer> toKeep = new ArrayList<>();

        for (MediaPlayer mp : activePlayers) {
            if (mp == currentActivePlayer) {   // і на паузі: міні-плеєр лишається на екрані
                toKeep.add(mp);
            } else {
                mp.stop();
                mp.dispose();
            }
        }

        activePlayers.clear();
        activePlayers.addAll(toKeep);

        if (currentActivePlayer != null && trackNamesMap.containsKey(currentActivePlayer)) {
            String currentName = trackNamesMap.get(currentActivePlayer);
            trackNamesMap.clear();
            trackNamesMap.put(currentActivePlayer, currentName);
        } else {
            trackNamesMap.clear();
        }
    }

    private void updateGlobalPlayIcon(MediaPlayer.Status status) {
        if (status == MediaPlayer.Status.PLAYING) {
            globalPlayIcon.setContent("M20.25 4.5L20.25 19.5A1.5 1.5 0 0 1 18.75 21L15 21A1.5 1.5 0 0 1 13.5 19.5L13.5 4.5A1.5 1.5 0 0 1 15 3L18.75 3A1.5 1.5 0 0 1 20.25 4.5ZM9 3L5.25 3A1.5 1.5 0 0 0 3.75 4.5L3.75 19.5A1.5 1.5 0 0 0 5.25 21L9 21A1.5 1.5 0 0 0 10.5 19.5L10.5 4.5A1.5 1.5 0 0 0 9 3Z");
        } else {
            globalPlayIcon.setContent("M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z");
        }
    }

    @FXML
    protected void onGlobalPlayPause() {
        if (currentActivePlayer == null) return;

        if (currentActivePlayer.getStatus() == MediaPlayer.Status.PLAYING) {
            currentActivePlayer.pause();
        } else {
            currentActivePlayer.play();
        }
    }

    @FXML
    protected void onGlobalSkipBack() { skipTrack(-1); }

    @FXML
    protected void onGlobalSkipForward() { skipTrack(1); }

    private void setupPlayerUI() {
        if (globalPlayerPanel == null || globalVolumeSlider == null) return;

        playerThumb = new StackPane();
        playerThumb.setMinSize(38, 38);
        playerThumb.setMaxSize(38, 38);
        globalPlayerPanel.getChildren().add(0, playerThumb);
        for (Node n : new Node[]{playerThumb, globalTrackName.getParent()}) {
            n.setCursor(javafx.scene.Cursor.HAND);
            n.setOnMouseClicked(e -> openNowPlaying());
        }
        globalVolumeSlider.setValue(Preferences.userNodeForPackage(MainController.class).getDouble("app_volume", 1.0));
        globalVolumeSlider.valueProperty().addListener((o, a, b) -> {
            if (currentActivePlayer != null) currentActivePlayer.setVolume(b.doubleValue());
            Preferences.userNodeForPackage(MainController.class).putDouble("app_volume", b.doubleValue());
        });

        globalPlayerPanel.setAlignment(Pos.CENTER_LEFT);
        globalPlayerPanel.setPadding(new Insets(0, 10, 0, 10));

        globalPlayerPanel.setMinWidth(440);
        globalPlayerPanel.setMaxWidth(440);
        globalPlayerPanel.setPrefWidth(440);
        globalPlayerPanel.setPrefHeight(60);

        if (globalTrackName != null && globalTrackName.getParent() instanceof VBox) {
            VBox textBox = (VBox) globalTrackName.getParent();

            double TEXT_WIDTH = 130;

            textBox.setPrefWidth(TEXT_WIDTH);
            textBox.setMinWidth(TEXT_WIDTH);
            textBox.setAlignment(Pos.CENTER_LEFT);

            if (!(globalTrackName.getParent() instanceof Pane)) {
                int index = textBox.getChildren().indexOf(globalTrackName);
                if (index != -1) {
                    textBox.getChildren().remove(globalTrackName);

                    Pane marqueePane = new Pane(globalTrackName);

                    marqueePane.setPrefSize(TEXT_WIDTH, 24);
                    marqueePane.setMinSize(TEXT_WIDTH, 24);
                    marqueePane.setMaxSize(TEXT_WIDTH, 24);

                    javafx.scene.shape.Rectangle clip = new javafx.scene.shape.Rectangle(TEXT_WIDTH, 24);
                    marqueePane.setClip(clip);

                    globalTrackName.setStyle("-fx-text-fill: white !important; -fx-font-size: 13px; -fx-font-weight: bold;");
                    globalTrackName.setLayoutY(3);

                    textBox.getChildren().add(index, marqueePane);
                }
            }
        }

        if (!(globalVolumeSlider.getParent() instanceof StackPane)) {
            Pane volumeParent = (Pane) globalVolumeSlider.getParent();
            int sliderIndex = volumeParent.getChildren().indexOf(globalVolumeSlider);
            volumeParent.getChildren().remove(globalVolumeSlider);

            HBox spectrumBox = new HBox(2);
            spectrumBox.setAlignment(Pos.BOTTOM_CENTER);

            spectrumBox.setPrefSize(100, 25);
            spectrumBox.setMinSize(100, 25);
            spectrumBox.setMaxSize(100, 25);

            spectrumBars = new Rectangle[BANDS];
            for (int i = 0; i < BANDS; i++) {
                Rectangle bar = new Rectangle();
                bar.setWidth(3); bar.setHeight(4);
                bar.getStyleClass().add("spectrum-bar");
                bar.setOpacity(0.5);
                spectrumBars[i] = bar;
                spectrumBox.getChildren().add(bar);
            }

            globalVolumeSlider.getStyleClass().add("invisible-slider");
            globalVolumeSlider.setPrefWidth(100);

            StackPane volumeStack = new StackPane(spectrumBox, globalVolumeSlider);
            volumeStack.setAlignment(Pos.CENTER);
            volumeStack.setPrefSize(100, 30);
            volumeStack.setMinSize(100, 30);
            volumeStack.setMaxSize(100, 30);

            HBox.setHgrow(volumeStack, Priority.NEVER);
            volumeParent.getChildren().add(sliderIndex, volumeStack);

            globalVolumeSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
                double vol = newVal.doubleValue();
                int active = (int) (BANDS * vol);
                for(int i=0; i<BANDS; i++) spectrumBars[i].setOpacity(i<=active ? 1.0 : 0.3);
            });
        }

        globalPlayerPanel.getChildren().removeIf(n -> n instanceof Region && HBox.getHgrow(n) == Priority.ALWAYS);

        Node closeBtn = null;
        for(Node n : globalPlayerPanel.getChildren()) {
            if(n.getStyleClass().contains("player-close-btn")) { closeBtn = n; break; }
        }
        if(closeBtn == null && !globalPlayerPanel.getChildren().isEmpty()) {
            closeBtn = globalPlayerPanel.getChildren().get(globalPlayerPanel.getChildren().size()-1);
        }

        if (closeBtn != null) {
            globalPlayerPanel.getChildren().remove(closeBtn);

            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);

            globalPlayerPanel.getChildren().add(spacer);
            globalPlayerPanel.getChildren().add(closeBtn);
            HBox.setMargin(closeBtn, new Insets(0, 2, 0, 0));
        }
    }

    // активація плеєра

    private void activateGlobalPlayer(MediaPlayer player, String trackName) {
        this.currentActivePlayer = player;
        showPlayerCover();
        player.getMedia().getMetadata().addListener((javafx.collections.MapChangeListener<String, Object>) c -> {
            if (currentActivePlayer == player && "image".equals(c.getKey())) showPlayerCover();
        });
        edu.linkup.controller.chat.NowPlaying.refresh(rootStack);

        if (globalPlayerPanel != null && !globalPlayerPanel.isVisible()) {
            globalPlayerPanel.setVisible(true);
            globalPlayerPanel.setOpacity(0);
            globalPlayerPanel.setScaleX(0.85);
            globalPlayerPanel.setScaleY(0.85);
            globalPlayerPanel.setTranslateY(-15);

            FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, globalPlayerPanel);
            fade.setToValue(1);

            TranslateTransition slide = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, globalPlayerPanel);
            slide.setToY(15);
            slide.setInterpolator(edu.linkup.utils.Motion.SPRING);

            ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, globalPlayerPanel);
            scale.setToX(1);
            scale.setToY(1);
            scale.setInterpolator(edu.linkup.utils.Motion.SPRING);

            new ParallelTransition(fade, slide, scale).play();
        }

        if (globalTrackName != null) {
            globalTrackName.setText(trackName);
            globalTrackName.setTranslateX(0);

            Platform.runLater(() -> {
                double containerWidth = 170;

                if (globalTrackName.getParent() instanceof Pane parentPane) {
                    containerWidth = parentPane.getPrefWidth();
                }

                double textWidth = globalTrackName.getLayoutBounds().getWidth();

                if (textWidth > containerWidth) {
                    double offset = textWidth - containerWidth + 30;

                    TranslateTransition scroll = new TranslateTransition(Duration.seconds(4 + offset / 40), globalTrackName);
                    scroll.setFromX(0);
                    scroll.setToX(-offset);
                    scroll.setAutoReverse(true);
                    scroll.setCycleCount(Animation.INDEFINITE);
                    scroll.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
                    scroll.setDelay(Duration.seconds(1.0));
                    edu.linkup.utils.AnimGuard.bind(scroll, globalTrackName);
                    scroll.play();
                } else {
                    globalTrackName.setTranslateX(0);
                }
            });
        }

        player.setAudioSpectrumListener((timestamp, duration, magnitudes, phases) -> {
            if (spectrumBars == null) return;
            for (int i = 0; i < BANDS && i < magnitudes.length; i++) {
                Rectangle bar = spectrumBars[i];
                float mag = magnitudes[i];
                double boost = i * 0.9;
                double dbOffset = mag + 80 + boost;
                if (dbOffset < 0) dbOffset = 0;

                double newHeight = dbOffset * 0.5;

                // Restrict height bounds
                if (newHeight < 3) newHeight = 3;
                if (newHeight > 24) newHeight = 24; // макс 24

                bar.setHeight(newHeight);
            }
        });

        player.setAudioSpectrumInterval(0.04);
        player.setAudioSpectrumNumBands(BANDS);
        player.setAudioSpectrumThreshold(-80);

        if (globalVolumeSlider != null) player.setVolume(globalVolumeSlider.getValue());

        player.statusProperty().addListener((obs, oldStatus, newStatus) -> {
            if (currentActivePlayer == player) updateGlobalPlayIcon(newStatus);
        });
        updateGlobalPlayIcon(player.getStatus());
    }

    @FXML
    protected void onCloseGlobalPlayer() {
        if (globalPlayerPanel == null || !globalPlayerPanel.isVisible()) return;

        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, globalPlayerPanel);
        scale.setToX(0.9);
        scale.setToY(0.9);
        scale.setInterpolator(SMOOTH_CURVE);

        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, globalPlayerPanel);
        fade.setToValue(0);

        ParallelTransition closeAnim = new ParallelTransition(scale, fade);

        closeAnim.setOnFinished(e -> {
            if (currentActivePlayer != null) {
                currentActivePlayer.stop();
            }
            currentActivePlayer = null;
            globalPlayerPanel.setVisible(false);

            globalPlayerPanel.setScaleX(1);
            globalPlayerPanel.setScaleY(1);
        });

        closeAnim.play();
    }

    // логіка повідомлень

    private void addSystemMessage(String text) {
        HBox row = new HBox();
        row.setAlignment(Pos.CENTER);
        row.setPadding(new Insets(10));

        Label lbl = new Label(text);
        lbl.getStyleClass().add("system-message-text");

        row.getChildren().add(lbl);
        messagesContainer.getChildren().add(row);
    }

    //щоб воно не скакало
    private void scrollToBottom() {
        if (isLoadingMoreHistory) return;

        if (messagesScroll != null) {
            // 🔥 ФІКС: Даємо рушію один кадр на перерахунок геометрії нових повідомлень
            Platform.runLater(() -> {
                if (messagesContainer != null) {
                    messagesContainer.layout(); // Примусово оновлюємо координати
                }
                adjustingScroll = true;
                messagesScroll.setVvalue(1.0); // І тільки потім безпечно мотаємо вниз
                adjustingScroll = false;
                followBottom = true;
            });
        }
    }

    // імг і аватар кечінг

    /** Аватар з ім'ям: якщо фото не завантажиться — коло з першою літерою імені. */
    private void loadAvatarAsync(String rawUrl, Squircle targetCircle, String name) {
        if (targetCircle == null) return;
        if (name != null && !name.isBlank()) targetCircle.getProperties().put(AVATAR_NAME, name.trim());
        loadAvatarAsync(rawUrl, targetCircle);
    }

    private static final String AVATAR_NAME = "linkup-avatar-name";
    /** Адреси аватарів, що не завантажились у цьому сеансі: не смикаємо мережу щоразу при перемальовуванні списків. */
    private final java.util.Set<String> avatarFailed = new java.util.HashSet<>();

    /** Фото не завантажилось: коло з першою літерою імені (якщо ім'я відоме й іншої заглушки ще немає). */
    private void avatarFallback(Squircle c) {
        if (c.getFill() instanceof ImagePattern && !c.getProperties().containsKey(AVATAR_NAME)) return;   // уже є ініціали/своя заглушка
        Object n = c.getProperties().get(AVATAR_NAME);
        if (!(n instanceof String name) || name.isBlank()) return;
        String first = name.substring(0, name.offsetByCodePoints(0, 1));
        c.setFill(initialsPattern(name, first));
    }

    private void loadAvatarAsync(String rawUrl, Squircle targetCircle) {
        if (rawUrl == null || rawUrl.isEmpty() || targetCircle == null) return;
        // Маленькі кружечки — завжди перший кадр (ImagePattern GIF не анімує, а декодувати всі кадри дорого)
        String url = edu.linkup.utils.ProfileDecor.staticUrl(rawUrl);
        // Старий Cloudinary (файли видалено) або вже відомо, що не вантажиться — одразу літера
        if (edu.linkup.utils.MediaUrls.isLegacyCloudinary(url) || avatarFailed.contains(url)) {
            avatarFallback(targetCircle);
            return;
        }

        Image cached = avatarCache.get(url);
        if (cached != null) {
            targetCircle.setFill(new ImagePattern(cached));
            return;
        }

        Image image = avatarLoading.get(url);
        if (image == null) {
            // Декодуємо одразу в малому розмірі: фото 2000×2000 для кружечка 44px — марна пам'ять і CPU
            image = new Image(url, AVATAR_DECODE, AVATAR_DECODE, true, true, true);
            avatarLoading.put(url, image);
            final Image img = image;
            img.progressProperty().addListener((obs, oldVal, newVal) -> {
                if (newVal.doubleValue() >= 1.0) {
                    Platform.runLater(() -> {
                        avatarLoading.remove(url);
                        if (!img.isError()) avatarCache.put(url, img);
                        else avatarFailed.add(url);
                    });
                }
            });
            img.errorProperty().addListener((obs, was, err) -> {
                if (err) Platform.runLater(() -> { avatarLoading.remove(url); avatarFailed.add(url); });
            });
        }
        final Image img = image;
        if (img.isError()) { avatarFallback(targetCircle); return; }
        if (img.getProgress() >= 1.0) { targetCircle.setFill(new ImagePattern(img)); return; }
        img.progressProperty().addListener((obs, oldVal, newVal) -> {
            if (newVal.doubleValue() >= 1.0 && !img.isError()) {
                Platform.runLater(() -> targetCircle.setFill(new ImagePattern(img)));
            }
        });
        img.errorProperty().addListener((obs, was, err) -> { if (err) Platform.runLater(() -> avatarFallback(targetCircle)); });
    }

    //це треба прибрати

    private void setDefaultAvatar() {
        try {
            Image rocket = new Image(getClass().getResourceAsStream("/edu/linkup/images/avatar_dfolt.png"));
            myAvatar.setFill(new ImagePattern(rocket));
        } catch (Exception ignored) {}
    }

    // налаштування і анімки

    @FXML
    protected void openSecuritySettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/security-settings-view.fxml"));
            StackPane securityView = loader.load();
            SecuritySettingsController controller = loader.getController();
            Runnable close = showGlassSettings(securityView);
            controller.setup(currentUser, close, this::showLockScreen);
        } catch (Exception e) {
            System.err.println("Не вдалося відкрити налаштування безпеки:");
            e.printStackTrace();
        }
    }

    // ==========================================
    // 🔒 КОД-ПАРОЛЬ: ЕКРАН БЛОКУВАННЯ І АВТОБЛОКУВАННЯ
    // ==========================================

    /** Показує екран блокування (якщо код-пароль увімкнено). */
    public void showLockScreen() {
        if (lockOverlay != null || currentUser == null || !currentUser.isAppLockEnabled() || rootStack == null) return;
        if (isNewsOpen) toggleNewsPanel();
        if (isPeekOpen) closeProfilePeek();
        if (isCreateOpen) closeCreateMenu();

        lockOverlay = new edu.linkup.utils.AppLockOverlay(currentUser, () -> {
            lockOverlay = null;
            lastActivityAt = System.currentTimeMillis();
            if (inputField != null && chatContainer != null && chatContainer.isVisible()) inputField.requestFocus();
        }, () -> {
            lockOverlay = null;
            onLogoutClicked();
        });
        // Шапку вікна (згорнути/закрити, перетягування) лишаємо доступною — замок під нею
        double top = customTitleBar != null ? customTitleBar.getHeight() : 0;
        StackPane.setMargin(lockOverlay, new Insets(top > 0 ? top : 40, 0, 0, 0));
        rootStack.getChildren().add(lockOverlay);
        final edu.linkup.utils.AppLockOverlay overlay = lockOverlay;
        Platform.runLater(() -> {
            if (customTitleBar != null && customTitleBar.getHeight() > 0)
                StackPane.setMargin(overlay, new Insets(customTitleBar.getHeight(), 0, 0, 0));
        });
    }

    /** Відстежує бездіяльність і блокує застосунок через обраний час (налаштування в "Безпеці"). */
    private void setupIdleLock() {
        if (rootStack == null) return;
        if (!idleFilterInstalled) {
            rootStack.addEventFilter(javafx.scene.input.InputEvent.ANY, e -> lastActivityAt = System.currentTimeMillis());
            idleFilterInstalled = true;
        }
        lastActivityAt = System.currentTimeMillis();
        if (idleLockTimer != null) idleLockTimer.stop();
        idleLockTimer = new Timeline(new KeyFrame(Duration.seconds(15), e -> {
            if (currentUser == null || !currentUser.isAppLockEnabled() || lockOverlay != null) return;
            int minutes = edu.linkup.utils.AppLockManager.getAutoLockMinutes(currentUser.getId());
            if (minutes <= 0) return;
            if (System.currentTimeMillis() - lastActivityAt >= minutes * 60_000L) showLockScreen();
        }));
        idleLockTimer.setCycleCount(Animation.INDEFINITE);
        idleLockTimer.play();
    }

    private void makeNodeAlive(Node node, double scaleFactor) {
        makeNodeAlive(node, scaleFactor, ELASTIC_SPRING);
    }

    private void makeNodeAlive(Node node, double scaleFactor, Interpolator interpolator) {
        if (node == null) return;

        ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, node);
        scaleUp.setToX(scaleFactor);
        scaleUp.setToY(scaleFactor);
        scaleUp.setInterpolator(interpolator);

        ScaleTransition scaleDown = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, node);
        scaleDown.setToX(1.0);
        scaleDown.setToY(1.0);
        scaleDown.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

        node.setOnMouseEntered(e -> {
            scaleDown.stop();
            edu.linkup.utils.Motion.playExclusive(scaleUp);
        });

        node.setOnMouseExited(e -> {
            scaleUp.stop();
            edu.linkup.utils.Motion.playExclusive(scaleDown);
        });
    }

    // підпункти та оновлення профілю

    @FXML
    protected void openAppearanceSettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/themes-view.fxml"));
            StackPane view = loader.load();
            edu.linkup.controller.ThemesController controller = loader.getController();
            Runnable close = showGlassSettings(view);
            controller.setup(this, close);
        } catch (Exception e) {
            System.err.println("Помилка завантаження вікна оформлення: " + e.getMessage());
            e.printStackTrace();
        }
    }

    /**
     * Спільний показ скляного вікна налаштувань: закриває меню/попапи, затемнює фон,
     * кладе вікно під екран блокування. Повертає дію, яку вікно викликає після своєї анімації закриття.
     */
    private Runnable showGlassSettings(StackPane view) {
        if (isPeekOpen) closeProfilePeek();
        if (isNewsOpen) toggleNewsPanel();
        if (isCreateOpen) closeCreateMenu();

        // Затемнення — окремий чорний шар над контентом: ефекти фону (розмиття шпалер) не чіпаємо
        dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0.25, edu.linkup.utils.Motion.ui(220), edu.linkup.utils.Motion.EASE_OUT);

        int idx = lockOverlay != null ? rootStack.getChildren().indexOf(lockOverlay) : -1;
        if (idx >= 0) rootStack.getChildren().add(idx, view);
        else rootStack.getChildren().add(view);

        return () -> {
            Timeline off = dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0, edu.linkup.utils.Motion.ui(200), edu.linkup.utils.Motion.EASE_IN);
            off.setOnFinished(e -> {
                rootStack.getChildren().remove(view);
                dimLayer().hideNow();
            });
        };
    }

    // миттєво оновлює інформацію заголовка після того, як користувач редагує свій профіль!!

    public void updateUserInfo(User updatedUser) {
        this.currentUser = updatedUser;
        usernameLabel.setText(updatedUser.getFirstName());
        applyMyHeader(updatedUser);

        if (updatedUser.getAvatarUrl() != null) {
            avatarCache.remove(updatedUser.getAvatarUrl());
            avatarCache.remove(edu.linkup.utils.ProfileDecor.staticUrl(updatedUser.getAvatarUrl()));
            loadAvatarAsync(updatedUser.getAvatarUrl(), myAvatar, updatedUser.getFullName());
        }
    }

    @FXML
    protected void openEditProfile() {

        // 🔥 FXML у фоновому потоці
        CompletableFuture.supplyAsync(() -> {
            try {
                FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/edit-profile-view.fxml"));
                StackPane editView = loader.load();
                edu.linkup.controller.EditProfileController controller = loader.getController();
                return new Object[]{editView, controller};
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).thenAcceptAsync(result -> {
            StackPane editView = (StackPane) result[0];
            edu.linkup.controller.EditProfileController controller =
                    (edu.linkup.controller.EditProfileController) result[1];

            controller.setSetup(currentUser, this, () -> {
                FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_FAST, editView);
                fadeOut.setToValue(0);

                fadeOut.setOnFinished(e -> rootStack.getChildren().remove(editView));
                fadeOut.play();
                dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0, edu.linkup.utils.Motion.ui(200), edu.linkup.utils.Motion.EASE_IN);
            });

            editView.setOpacity(0);
            editView.setScaleX(0.95);
            editView.setScaleY(0.95);


            rootStack.getChildren().add(editView);

            FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, editView);
            fadeIn.setToValue(1);

            ScaleTransition scaleIn = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, editView);
            scaleIn.setToX(1);
            scaleIn.setToY(1);
            scaleIn.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

            ParallelTransition pt = new ParallelTransition(fadeIn, scaleIn);

            dimLayer().animateTo(edu.linkup.utils.DimLayer.Mode.FULL, 0.25, edu.linkup.utils.Motion.ui(200), edu.linkup.utils.Motion.EASE_OUT);
            pt.play();

        }, Platform::runLater).exceptionally(e -> {
            System.err.println("Помилка завантаження редагування профілю: " + e.getMessage());
            return null;
        });
    }

    @FXML
    protected void openLanguageSettings() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/languages-view.fxml"));
            StackPane view = loader.load();
            edu.linkup.controller.LanguageController controller = loader.getController();
            Runnable close = showGlassSettings(view);
            controller.setup(this, close);
        } catch (Exception e) {
            System.err.println("Помилка завантаження вікна мов: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @FXML
    private void openNotifications() {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/notifications-settings-view.fxml"));
            StackPane view = loader.load();
            NotificationSettingsController controller = loader.getController();
            Runnable close = showGlassSettings(view);
            controller.setup(close);
        } catch (Exception e) {
            System.err.println("Не вдалося відкрити налаштування сповіщень: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // доп візуалка та анімки кніпок

    private void setupBottomButtonAnimations() {
        if (logoutButton == null) return;

        ScaleTransition pulseLogOut = new ScaleTransition(edu.linkup.utils.Motion.T_LOOP, logoutButton);
        pulseLogOut.setFromX(1.0); pulseLogOut.setFromY(1.0);
        pulseLogOut.setToX(1.03); pulseLogOut.setToY(1.03);
        pulseLogOut.setAutoReverse(true);
        pulseLogOut.setCycleCount(Animation.INDEFINITE);

        logoutButton.setOnMouseEntered(e -> edu.linkup.utils.Motion.playExclusive(pulseLogOut));
        logoutButton.setOnMouseExited(e -> {
            pulseLogOut.stop();
            logoutButton.setScaleX(1.0);
            logoutButton.setScaleY(1.0);
        });

        if (logoutButton.getParent() instanceof VBox footer) {
            if (footer.getChildren().size() > 1 && footer.getChildren().get(1) instanceof Button closeBtn) {

                ScaleTransition scaleClose = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, closeBtn);
                scaleClose.setToX(1.02); scaleClose.setToY(1.02);

                closeBtn.setOnMouseEntered(e -> {
                    scaleClose.setRate(1.0);
                    scaleClose.play();
                });
                closeBtn.setOnMouseExited(e -> {
                    scaleClose.setRate(-1.0);
                    scaleClose.play();
                });
            }
        }
    }

    // чати і реком

    private volatile List<User> otherUsersCache;
    private volatile long otherUsersCachedAt;

    private PauseTransition sidebarReloadDebounce;
    private ScrollPane sidebarScroll;
    private boolean sidebarCullQueued;

    /**
     * «Легка віртуалізація» списку чатів: рядки далеко за межами видимої області не малюються
     * (visible=false, але місце в розкладці лишається — прокрутка й анімації не змінюються).
     * Для сотень чатів це прибирає основну вартість — малювання скляних рядків з аватарками.
     */
    private void setupSidebarCulling() {
        if (chatListContainer == null) return;
        for (Node p = chatListContainer.getParent(); p != null; p = p.getParent()) {
            if (p instanceof ScrollPane sp) { sidebarScroll = sp; break; }
        }
        if (sidebarScroll == null) return;
        Runnable queue = () -> {
            if (sidebarCullQueued) return;
            sidebarCullQueued = true;
            Platform.runLater(() -> { sidebarCullQueued = false; cullSidebarRows(); });
        };
        sidebarScroll.vvalueProperty().addListener((o, a, b) -> queue.run());
        sidebarScroll.viewportBoundsProperty().addListener((o, a, b) -> queue.run());
        chatListContainer.heightProperty().addListener((o, a, b) -> queue.run());
        chatListContainer.getChildren().addListener((javafx.collections.ListChangeListener<Node>) c -> queue.run());
    }

    private static final String CULLED = "sidebar-culled";

    private void cullSidebarRows() {
        if (sidebarScroll == null || chatListContainer == null) return;
        double vh = sidebarScroll.getViewportBounds().getHeight();
        double ch = chatListContainer.getHeight();
        if (vh <= 0 || ch <= 0) return;
        double top = Math.max(0, ch - vh) * sidebarScroll.getVvalue();
        double from = top - vh, to = top + 2 * vh;   // запас — екран зверху й знизу
        for (Node n : chatListContainer.getChildren()) {
            boolean ours = n.getProperties().containsKey(CULLED);
            if (!n.isManaged()) continue;                     // сховане іншою логікою (пошук тощо) — не чіпаємо
            if (!ours && !n.isVisible()) continue;
            double y = n.getLayoutY() + n.getTranslateY();
            boolean inView = y + n.getBoundsInParent().getHeight() >= from && y <= to;
            if (inView && ours) {
                n.getProperties().remove(CULLED);
                n.setVisible(true);
            } else if (!inView && !ours && n.getUserData() != null) {
                n.getProperties().put(CULLED, Boolean.TRUE);
                n.setVisible(false);
            }
        }
    }

    /**
     * Оновити список чатів. Кілька викликів поспіль (відкрив чат → прочитано → синхронізація…)
     * зливаються в один запит; перше завантаження — одразу.
     */
    private void loadSidebarContent() {
        if (!Platform.isFxApplicationThread()) { Platform.runLater(this::loadSidebarContent); return; }
        if (currentUser == null || chatListContainer == null) return;
        boolean empty = chatListContainer.getChildren().stream().noneMatch(n -> n.getStyleClass().contains("chat-item"));
        if (empty) { loadSidebarContentNow(); return; }
        if (sidebarReloadDebounce == null) {
            sidebarReloadDebounce = new PauseTransition(Duration.millis(300));
            sidebarReloadDebounce.setOnFinished(e -> loadSidebarContentNow());
        }
        sidebarReloadDebounce.playFromStart();
    }

    /** Чати з сервера, а без мережі — останні відомі. */
    private List<ChatHead> userChatsOrKnown() {
        List<ChatHead> chats = supabaseService.getUserChats(currentUser.getId());
        return chats != null ? chats : new ArrayList<>(lastSidebarChats);
    }

    private void loadSidebarContentNow() {

        // Перевіряємо, чи є вже елементи в списку, щоб не показувати скелетон без потреби
        boolean isContainerEmpty = chatListContainer.getChildren().stream()
                .noneMatch(n -> n.getStyleClass().contains("chat-item") || n.getStyleClass().contains("search-section-title"));

        // КРОК 1: Спроба миттєвого завантаження з локального зашифрованого кешу
        List<ChatHead> cached = loadEncryptedCache("linkup_sidebar_" + currentUser.getId() + ".dat");
        if (cached != null && !cached.isEmpty() && lastSidebarChats.isEmpty()) rememberSidebarChats(cached, false);
        if (cached  != null && !cached .isEmpty() && isContainerEmpty) {
            Platform.runLater(() -> {
                List<Node> cachedNodes = buildSidebarNodesList(cached , new ArrayList<>());
                // Виводимо локальний список миттєво і повністю без анімації появи (воно вже було там)
                chatListContainer.getChildren().clear();
                for (Node n : cachedNodes) {
                    n.setOpacity(1.0);
                    n.setTranslateY(0);
                    chatListContainer.getChildren().add(n);
                }
            });
        } else if (isContainerEmpty) {
            // Якщо кешу взагалі немає (перший старт) — вмикаємо скелетон як аварійний режим
            Platform.runLater(this::showSkeletonLoading);
        }

        // КРОК 2: Фонове фокусне оновлення мережі з Supabase
        CompletableFuture<List<edu.linkup.model.ChatHead>> chatsFuture =
                CompletableFuture.supplyAsync(() -> supabaseService.getUserChats(currentUser.getId()));

        // Список усіх людей змінюється рідко — не тягнемо його при кожному оновленні сайдбару
        CompletableFuture<List<User>> usersFuture = CompletableFuture.supplyAsync(() -> {
            long now = System.currentTimeMillis();
            List<User> cachedUsers = otherUsersCache;
            if (cachedUsers != null && now - otherUsersCachedAt < 120_000) return cachedUsers;
            List<User> fresh = supabaseService.getOtherUsers(currentUser.getId());
            if (fresh != null) { otherUsersCache = fresh; otherUsersCachedAt = now; }
            return fresh;
        });

        chatsFuture.thenAcceptBoth(usersFuture, (myChats, allUsers) -> {
            if (myChats == null) return;   // мережі немає — лишаємо показаний список
            rememberSidebarChats(myChats, true);
            // Зберігаємо свіжі дані в локальний зашифрований файл для наступних запусків
            if (!myChats.isEmpty()) {
                saveEncryptedCache("linkup_sidebar_" + currentUser.getId() + ".dat", myChats);
            }

            Platform.runLater(() -> {
                // Поки показані результати пошуку — список не чіпаємо (дані вже оновлені вище)
                if (searchState == SearchState.LOADING || searchState == SearchState.RESULTS) return;

                // Формуємо фінальний список нод, який має бути на екрані за даними з БД
                List<Node> freshNodes = buildSidebarNodesList(myChats, allUsers);

                // Пошук у фокусі: блок «Недавні» лишається зверху, оновлюється лише список під ним
                Node idleHead = searchState == SearchState.IDLE ? chatListContainer.lookup("#search-idle-head") : null;
                if (idleHead != null && idleHead.getParent() == chatListContainer) freshNodes.add(0, idleHead);

                // Якщо контейнер був порожній (або висів скелетон) — запускаємо звичайний вхід
                boolean runningSkeleton = chatListContainer.getChildren().stream()
                        .anyMatch(n -> n.getUserData() == null && !n.getStyleClass().contains("search-section-title")
                                && !"search-idle-head".equals(n.getId()));

                if (runningSkeleton || chatListContainer.getChildren().isEmpty()) {
                    animateListEntrance(freshNodes);
                } else {
                    // 🔥 КРОК 3: ІНТЕЛЕКТУАЛЬНЕ DIFF-ОНОВЛЕННЯ СПИСКУ (Без блимання)
                    updateSidebarChronologically(freshNodes);
                }
            });
        }).exceptionally(ex -> {
            ex.printStackTrace();
            // Якщо мережа впала, а на екрані все ще скелетон — тримаємо його, сигналізуючи про офлайн
            return null;
        });
    }

    // 🔥 НОВИЙ ДОПОМІЖНИЙ МЕТОД: Безпечно дістає ID з будь-якого елемента
    private String extractNodeId(Node n) {
        if (n.getUserData() != null) {
            return getUniqueIdOfData(n.getUserData());
        }
        if (n instanceof Label) {
            return ((Label) n).getText();
        }
        if (n.getId() != null) {
            return n.getId();
        }
        return String.valueOf(n.hashCode()); // Запасний варіант, щоб ніколи не було null
    }

    // 🔥 ОНОВЛЕНИЙ МЕТОД: Тепер 100% захищений від ClassCastException
    /** «Відбиток» рядка: якщо він не змінився — старий рядок лишається на місці (без перемальовування й блимання аватарки). */
    private String chatRowSignature(edu.linkup.model.ChatHead c) {
        return String.join("|",
                String.valueOf(c.getChatId()), String.valueOf(c.getType()), String.valueOf(c.getName()),
                String.valueOf(c.getAvatarUrl()), String.valueOf(c.getLastMessage()),
                formatChatTime(c.getLastMessage() != null ? c.getLastMessageAt() : null),
                String.valueOf(c.getLastSenderId()), String.valueOf(c.getUnreadCount()), String.valueOf(c.getUnreadMentions()),
                String.valueOf(c.isPinned()), String.valueOf(c.isMuted()), String.valueOf(c.getMembersCount()),
                String.valueOf(c.getStreak()), String.valueOf(c.getSecretState()), String.valueOf(isBotChat(c)),
                String.valueOf(c.isMarkedUnread()),
                edu.linkup.utils.LanguageManager.getInstance().getCurrentLang());
    }

    private void updateSidebarChronologically(List<Node> freshNodes) {
        // 1. Snapshot: Запам'ятовуємо старі координати Y всіх видимих елементів
        java.util.Map<String, Double> oldPositions = new java.util.HashMap<>();
        for (Node n : chatListContainer.getChildren()) {
            String id = extractNodeId(n);
            if (id != null) {
                oldPositions.put(id, n.getLayoutY() + n.getTranslateY());
            }
        }

        // 2. Збираємо новий відсортований список, повністю ПЕРЕВИКОРИСТОВУЮЧИ старі ноди (щоб не блимало)
        List<Node> newChildren = new ArrayList<>();
        for (Node fresh : freshNodes) {
            String freshId = extractNodeId(fresh);

            Node existingNode = chatListContainer.getChildren().stream()
                    .filter(n -> {
                        String id = extractNodeId(n);
                        return freshId != null && freshId.equals(id);
                    })
                    .findFirst().orElse(null);

            Object oldSig = existingNode != null ? existingNode.getProperties().get("sig") : null;
            boolean sameTitle = existingNode instanceof Label && fresh instanceof Label;   // заголовок секції з тим самим текстом
            if (existingNode != null && (sameTitle || (oldSig != null && oldSig.equals(fresh.getProperties().get("sig"))))) {
                // Нічого не змінилось — лишаємо той самий вузол (аватарка, hover, анімації не скидаються).
                // Непрозорість — повна: якщо оновлення прийшло посеред появи, вузол лишився б напівпрозорим назавжди.
                existingNode.setOpacity(1);
                newChildren.add(existingNode);
            } else if (existingNode != null) {
                // Свіжий рядок (нове прев'ю, час, лічильник), але без анімації появи
                if (existingNode.getStyleClass().contains("active-chat-item") && !fresh.getStyleClass().contains("active-chat-item")) {
                    fresh.getStyleClass().add("active-chat-item");
                }
                if (fresh.getUserData() instanceof edu.linkup.model.ChatHead fc && currentChatHead != null
                        && fc.getChatId() != null && fc.getChatId().equals(currentChatHead.getChatId())) {
                    // відкритий чат: його повідомлення вже прочитані
                    Node b = fresh.lookup("#unread-badge");
                    if (b != null) { b.setVisible(false); b.setManaged(false); }
                    Node mb = fresh.lookup("#mention-badge");
                    if (mb != null) { mb.setVisible(false); mb.setManaged(false); }
                }
                // Рядок уже був на екрані — показуємо одразу повністю (раніше копіювали проміжну
                // непрозорість старого вузла, і заголовки «Рекомендації» з кожним оновленням блідли до нуля)
                fresh.setOpacity(1);
                newChildren.add(fresh);
            } else {
                fresh.setOpacity(0);
                newChildren.add(fresh);
            }
        }

        // 3. Миттєво міняємо порядок елементів у контейнері
        chatListContainer.getChildren().setAll(newChildren);
        ensureSidebarBots();

        // 4. Примусово змушуємо JavaFX вирахувати нові координати VBox (Invert крок FLIP)
        chatListContainer.applyCss();
        chatListContainer.layout();

        // 5. Анімація польоту (Play крок FLIP)
        for (Node n : chatListContainer.getChildren()) {
            String id = extractNodeId(n);
            Double oldY = oldPositions.get(id);

            if (oldY != null) {
                double newY = n.getLayoutY();

                // Якщо елемент змінив свою позицію
                if (Math.abs(oldY - newY) > 0.5) {

                    // Відкидаємо його візуально на стару позицію
                    n.setTranslateY(oldY - newY);

                    // Якщо це той чат, який ми закріплюємо/відкріплюємо (він має viewOrder = -1)
                    boolean isFlyingNode = n.getViewOrder() < 0;
                    if (isFlyingNode) {
                        // Додаємо йому ефект тіні польоту
                        n.setEffect(new javafx.scene.effect.DropShadow(15, javafx.scene.paint.Color.color(0,0,0,0.4)));
                    }

                    // Плавно повертаємо його на нове законне місце
                    TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, n);
                    tt.setToY(0);
                    tt.setInterpolator(edu.linkup.utils.Motion.EASE_OUT); // Дуже плавний спуск
                    tt.setOnFinished(e -> {
                        n.setViewOrder(0); // Скидаємо Z-index
                        n.setEffect(null); // Прибираємо тінь
                    });
                    tt.play();
                } else {
                    n.setViewOrder(0);
                }
            } else {
                // Плавна поява повністю нового чату
                n.setTranslateY(-15);
                FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, n); ft.setToValue(1);
                TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n); tt.setToY(0);
                new ParallelTransition(ft, tt).play();
            }
        }
    }

    // Допоміжний метод витягування унікального ключа з ChatHead або User
    private String getUniqueIdOfData(Object data) {
        if (data instanceof edu.linkup.model.ChatHead) {
            return ((edu.linkup.model.ChatHead) data).getChatId();
        } else if (data instanceof User) {
            return ((User) data).getId();
        }
        return "";
    }

    /** Зашифрований локальний кеш (див. LocalCache). */
    private void saveEncryptedCache(String fileName, Object data) {
        if (data instanceof java.util.List<?> l) edu.linkup.utils.LocalCache.write(fileName, new ArrayList<>(l));
        else if (data instanceof java.io.Serializable ser) edu.linkup.utils.LocalCache.write(fileName, ser);
    }

    private <T> T loadEncryptedCache(String fileName) {
        return edu.linkup.utils.LocalCache.read(fileName);
    }

    // Допоміжний метод для збірки сирого списку нод (чиста бізнес-логіка)
    private List<Node> buildSidebarNodesList(List<edu.linkup.model.ChatHead> myChats, List<User> allUsers) {
        List<Node> nodes = new ArrayList<>();

        // 🔥 Сет для відстеження унікальних ID чатів, щоб уникати дублікатів
        java.util.Set<String> addedChatIds = new java.util.HashSet<>();

        // Рядки, що вже на екрані: якщо відбиток не змінився — беремо готовий вузол, а не будуємо новий
        // (без повторного завантаження аватарки, CSS і розкладки — оновлення списку майже безкоштовне)
        java.util.Map<String, Node> onScreen = new java.util.HashMap<>();
        for (Node n : chatListContainer.getChildren()) {
            if (n.getUserData() instanceof edu.linkup.model.ChatHead ch && ch.getChatId() != null) onScreen.put(ch.getChatId(), n);
        }

        if (myChats != null && !myChats.isEmpty()) {
            for (edu.linkup.model.ChatHead chat : myChats) {
                if ("private".equals(chat.getType()) && chat.getPartnerId() != null) {
                    existingPrivateChats.put(chat.getPartnerId(), chat.getChatId());
                }
            }
            for (edu.linkup.model.ChatHead chat : rail.arrange(myChats)) {
                // Додаємо чат тільки якщо його ще не було в списку!
                if (!addedChatIds.contains(chat.getChatId())) {
                    Node ready = onScreen.get(chat.getChatId());
                    Object readySig = ready != null ? ready.getProperties().get("sig") : null;
                    boolean person = rail.tab() == edu.linkup.controller.chat.SideRail.Tab.CONTACTS;
                    String sig = person ? personRowSignature(chat) : chatRowSignature(chat);
                    nodes.add(sig.equals(readySig) ? ready : person ? createPersonRow(chat) : createChatHeadItem(chat));
                    addedChatIds.add(chat.getChatId());
                }
            }
        }

        if (rail.showsEverything() && allUsers != null && !allUsers.isEmpty() && (myChats == null || myChats.size() <= 4)) {
            java.util.Set<String> existingPartnerIds = new java.util.HashSet<>();
            if (myChats != null) {
                for (edu.linkup.model.ChatHead c : myChats) {
                    if ("private".equals(c.getType()) && c.getPartnerId() != null) {
                        existingPartnerIds.add(c.getPartnerId());
                    }
                }
            }

            List<User> recommendations = new ArrayList<>();
            for (User u : allUsers) {
                if (!existingPartnerIds.contains(u.getId())) {
                    recommendations.add(u);
                }
            }

            if (!recommendations.isEmpty()) {
                Label recTitle = new Label(tr("search.recommendations", "Рекомендації"));
                recTitle.getStyleClass().add("search-section-title");
                nodes.add(recTitle);

                for (User u : recommendations) {
                    nodes.add(createContactItem(u));
                }
            }
        }
        if (nodes.isEmpty() && myChats != null) {
            Label empty = new Label(tr("filter.empty", "Тут поки порожньо"));
            empty.getStyleClass().addAll("search-section-title", "list-empty");
            empty.setMaxWidth(Double.MAX_VALUE);
            nodes.add(empty);
        }
        return nodes;
    }

    private void updateLocalChatList(String partnerEmail, String lastMessage) {
        for (Node node : chatListContainer.getChildren()) {
            if (node instanceof HBox && node.getStyleClass().contains("chat-item")) {

                if (node.getStyleClass().contains("active-chat-item")) {
                    HBox item = (HBox) node;
                    VBox info = (VBox) item.getChildren().get(1);
                    Label msgLabel = (Label) info.getChildren().get(1);

                    msgLabel.setText(tr("chat_info.you_prefix", "Ви") + ": " + lastMessage);

                    if (chatListContainer.getChildren().size() > 1) {
                        chatListContainer.getChildren().remove(node);
                        int insertIndex = 0;
                        while (insertIndex < chatListContainer.getChildren().size()) {
                            Node first = chatListContainer.getChildren().get(insertIndex);
                            boolean above = first.getUserData() instanceof ChatHead fc && (fc.isPinned() || fc.isNotes())
                                    && !(node.getUserData() instanceof ChatHead me && (me.isPinned() || me.isNotes()));
                            if (above || first instanceof Label || "search-idle-head".equals(first.getId())) insertIndex++;
                            else break;
                        }
                        chatListContainer.getChildren().add(insertIndex, node);
                    }
                    break;
                }
            }
        }
    }

    private void markMessageAsSent(VBox bubble) {
        animateStatusIcon(findStatusIcon(bubble), ICON_SINGLE_TICK, TICK_SENT);
    }

    private void markMessageAsFailed(VBox bubble) {
        SVGPath icon = findStatusIcon(bubble);
        if (icon == null) return;

        animateStatusIcon(icon,
                "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM11.25 12.75L11.25 7.5A0.75 0.75 0 0 1 12.75 7.5L12.75 12.75A0.75 0.75 0 0 1 11.25 12.75ZM13.12 16.12A1.12 1.12 0 1 1 12 15A1.12 1.12 0 0 1 13.12 16.12Z",
                TICK_FAILED);

        // легка "відмова": коротка тряска після появи іконки
        TranslateTransition shake = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, icon);
        shake.setByX(3);
        shake.setCycleCount(4);
        shake.setAutoReverse(true);
        shake.setDelay(Duration.millis(220));
        shake.setOnFinished(e -> icon.setTranslateX(0));
        shake.play();
    }

    // бульбашки (коли інший користувач шось друкує)
    private void updateTypingBubble(boolean isTyping) {
        if (isTyping) {
            if (typingBubbleNode == null || isRemovingTyping) {
                if (isRemovingTyping && typingBubbleNode != null) {
                    isRemovingTyping = false;
                    typingBubbleNode.setOpacity(1.0);
                } else {
                    typingBubbleNode = createTypingBubbleNode();
                    messagesContainer.getChildren().add(typingBubbleNode);
                    scrollToBottom();
                }
            }
        } else {
            if (typingBubbleNode != null && !isRemovingTyping) {
                isRemovingTyping = true;

                FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, typingBubbleNode);
                fadeOut.setFromValue(1.0);
                fadeOut.setToValue(0.0);

                fadeOut.setOnFinished(e -> {
                    if (isRemovingTyping) {
                        messagesContainer.getChildren().remove(typingBubbleNode);
                        typingBubbleNode = null;
                        isRemovingTyping = false;
                    }
                });
                fadeOut.play();
            }
        }
    }

    // візуал бульбашок
    private HBox createTypingBubbleNode() {
        HBox row = new HBox(10);
        row.setAlignment(Pos.CENTER_LEFT);

        VBox bubble = new VBox();
        bubble.getStyleClass().add("msg-bubble-received");
        bubble.setPadding(new javafx.geometry.Insets(10, 15, 10, 15));

        HBox dotsBox = new HBox(5);
        dotsBox.setAlignment(Pos.CENTER);

        for (int i = 0; i < 3; i++) {
            Circle dot = new Circle(3, Color.GRAY);
            TranslateTransition jump = new TranslateTransition(edu.linkup.utils.Motion.T_LOOP, dot);
            jump.setByY(-5);
            jump.setAutoReverse(true);
            jump.setCycleCount(Animation.INDEFINITE);
            jump.setDelay(Duration.millis(i * 150));
            dotsBox.getChildren().add(dot);
            edu.linkup.utils.AnimGuard.bind(jump, dot);   // бульбашку «друкує» прибрали — крапки зупиняються
            edu.linkup.utils.Motion.playLoop(jump);
        }

        bubble.getChildren().add(dotsBox);
        row.getChildren().add(bubble);

        row.setOpacity(0);
        row.setTranslateY(10);
        FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, row); ft.setToValue(1);
        TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, row); tt.setToY(0);
        ParallelTransition pt = new ParallelTransition(ft, tt);
        pt.play();

        return row;
    }

    // сайдбар

    /** Іконка 24×24 займає в рядку стільки, скільки видно, а не повну комірку. */
    private static StackPane smallIcon(Node icon) {
        StackPane box = new StackPane(icon);
        box.setMinSize(15, 15);
        box.setMaxSize(15, 15);
        return box;
    }

    private String personRowSignature(edu.linkup.model.ChatHead c) {
        return "c|" + c.getChatId() + "|" + c.getName() + "|" + c.getAvatarUrl() + "|" + presenceById.get(c.getPartnerId())
                + "|" + edu.linkup.utils.LanguageManager.getInstance().getCurrentLang();
    }

    /** Рядок вкладки «Контакти»: людина й чи вона в мережі. */
    private HBox createPersonRow(edu.linkup.model.ChatHead chat) {
        HBox item = new HBox(12);
        item.setUserData(chat);
        item.getProperties().put("sig", personRowSignature(chat));
        item.setAlignment(Pos.CENTER_LEFT);
        item.getStyleClass().addAll("chat-item", "contact-row");
        Squircle avatar = new Squircle(23);
        applyChatAvatar(avatar, chat);
        boolean on = Boolean.TRUE.equals(presenceById.get(chat.getPartnerId()));
        Label name = new Label(chat.getName());
        name.getStyleClass().add("chat-item-name");
        name.setMinWidth(0);
        Label status = new Label(on ? tr("user_profile.status_online", "У мережі") : tr("user_profile.status_offline", "Не в мережі"));
        status.getStyleClass().add("chat-item-message");
        if (on) status.getStyleClass().add("contact-online");
        VBox info = new VBox(3, name, status);
        info.setMinWidth(0);
        item.getChildren().addAll(avatar, info);
        item.setOnMouseClicked(e -> { if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) openChat(chat, item); });
        return item;
    }

    private HBox createChatHeadItem(edu.linkup.model.ChatHead chat) {
        HBox item = new HBox(12);

        item.setUserData(chat);
        item.getProperties().put("sig", chatRowSignature(chat));
        item.setAlignment(Pos.CENTER_LEFT);
        item.getStyleClass().add("chat-item");

        Squircle avatar = new Squircle(23);
        applyChatAvatar(avatar, chat);
        Node avatarNode = avatar;
        if ("private".equals(chat.getType()) && chat.getPartnerId() != null) {
            Circle dot = new Circle(6);
            dot.getStyleClass().add("presence-dot");
            dot.setId("presence-dot");
            dot.setUserData(chat.getPartnerId());
            boolean on = Boolean.TRUE.equals(presenceById.get(chat.getPartnerId()));
            dot.setVisible(on);
            dot.setScaleX(on ? 1 : 0);
            dot.setScaleY(on ? 1 : 0);
            StackPane.setAlignment(dot, Pos.BOTTOM_RIGHT);
            dot.setTranslateX(1);
            dot.setTranslateY(1);
            StackPane avWrap = new StackPane(avatar, dot);
            avWrap.setMinSize(46, 46);
            avWrap.setMaxSize(46, 46);
            avatarNode = avWrap;
        }

        VBox info = new VBox(3);
        info.setMinWidth(0);
        HBox.setHgrow(info, Priority.ALWAYS);

        HBox nameBox = new HBox(5);
        nameBox.setAlignment(Pos.CENTER_LEFT);

        if (chat.isGroup() || chat.isChannel() || chat.isSecret()) {
            SVGPath typeIcon = new SVGPath();
            typeIcon.setContent(chat.isSecret() ? IC_LOCK : chat.isChannel() ? ICON_TYPE_CHANNEL : ICON_TYPE_GROUP);
            typeIcon.getStyleClass().add(chat.isSecret() ? "secret-type-icon" : "chat-type-icon");
            typeIcon.setScaleX(0.6);
            typeIcon.setScaleY(0.6);
            StackPane typeBox = new StackPane(typeIcon);
            typeBox.setMinSize(14, 14);
            typeBox.setMaxSize(14, 14);
            nameBox.getChildren().add(typeBox);
        }

        Label nameLabel = new Label(chat.getName());
        nameLabel.getStyleClass().add("chat-item-name");
        if (chat.isSecret()) nameLabel.getStyleClass().add("chat-item-name-secret");
        nameLabel.setMinWidth(0);
        nameBox.getChildren().add(nameLabel);
        boolean botChat = isBotChat(chat);
        if (botChat) nameBox.getChildren().add(botBadge(false));
        else if (chat.getStreak() != null && chat.getStreak().visible()) nameBox.getChildren().add(streakBadge(chat.getStreak()));

        if (chat.isMuted()) {
            SVGPath muteIcon = new SVGPath();
            muteIcon.setContent(IC_BELL_OFF);
            muteIcon.getStyleClass().add("svg-path-muted");
            muteIcon.setScaleX(0.62); muteIcon.setScaleY(0.62); muteIcon.setTranslateY(1);
            muteIcon.setId("mute-icon");
            nameBox.getChildren().add(smallIcon(muteIcon));
        }

        Label typeLabel = new Label(chatPreviewText(chat));
        edu.linkup.utils.LuIcons.decorate(typeLabel);
        typeLabel.getStyleClass().add("chat-item-message");
        typeLabel.setMinWidth(0);
        typeLabel.setTextOverrun(OverrunStyle.ELLIPSIS);

        info.getChildren().addAll(nameBox, typeLabel);

        // Праворуч: час останнього повідомлення + лічильник непрочитаних
        Label timeLbl = new Label(formatChatTime(chat.getLastMessage() != null ? chat.getLastMessageAt() : null));
        timeLbl.getStyleClass().add("chat-item-time");
        Label badge = new Label(chat.getUnreadCount() > 99 ? "99+" : String.valueOf(chat.getUnreadCount()));
        badge.getStyleClass().add("chat-unread-badge");
        badge.setId("unread-badge");
        if (chat.getUnreadCount() <= 0) {   // позначено непрочитаним — крапка без числа
            badge.setText("");
            badge.getStyleClass().add("chat-unread-dot");
        }
        badge.setVisible(chat.looksUnread());
        badge.setManaged(chat.looksUnread());
        // Мене згадали (~тег / відповідь) — окремий значок «~» перед лічильником, як «@» у Telegram
        HBox badges = new HBox(4, badge);
        badges.setAlignment(Pos.CENTER_RIGHT);
        if (chat.getUnreadMentions() > 0 && chat.getUnreadCount() > 0) {
            Label mention = new Label("~");
            mention.getStyleClass().addAll("chat-unread-badge", "chat-mention-badge");
            mention.setId("mention-badge");
            javafx.scene.control.Tooltip.install(mention, new javafx.scene.control.Tooltip(
                    edu.linkup.utils.I18n.f("mention.badge_tip", "Вас згадали: {0}", chat.getUnreadMentions())));
            badges.getChildren().add(0, mention);
        }
        // Якщо чат вже закріплений при завантаженні (без анімації)
        if (chat.isPinned()) {
            SVGPath pinIcon = new SVGPath();
            pinIcon.setContent("M22.06 7.63L16.37 1.94A1.5 1.5 0 0 0 14.25 1.94L9.22 6.98C8.22 6.67 5.94 6.29 3.56 8.22A1.5 1.5 0 0 0 3.44 10.44L7.97 14.97L3.97 18.97A0.75 0.75 0 0 0 5.03 20.03L9.03 16.03L13.55 20.56A1.5 1.5 0 0 0 14.62 21C14.65 21 14.69 21 14.72 21A1.49 1.49 0 0 0 15.81 20.41C17.65 17.96 17.48 15.97 17.05 14.78L22.06 9.75A1.5 1.5 0 0 0 22.06 7.63ZM21 8.69L21 8.69L15.63 14.08A0.75 0.75 0 0 0 15.49 14.94C16.38 16.72 15.32 18.56 14.62 19.5L4.5 9.38C5.63 8.47 6.72 8.23 7.54 8.23A3.76 3.76 0 0 1 9.08 8.53A0.75 0.75 0 0 0 9.94 8.39L15.31 3L21 8.69Z");
            pinIcon.getStyleClass().add("svg-path-muted");
            pinIcon.setScaleX(0.6); pinIcon.setScaleY(0.6);
            pinIcon.setId("pin-icon");
            badges.getChildren().add(smallIcon(pinIcon));
        }
        VBox right = new VBox(5, timeLbl, badges);
        right.setAlignment(Pos.TOP_RIGHT);
        right.setMinWidth(Region.USE_PREF_SIZE);

        item.getChildren().addAll(avatarNode, info, right);

        javafx.scene.control.ContextMenu contextMenu = new javafx.scene.control.ContextMenu();
        contextMenu.getStyleClass().add("context-menu");

        // --- 1. Пункт: Закріпити / Відкріпити ---
        String pinText = chat.isPinned() ? tr("context.unpin_chat", "Відкріпити чат") : tr("context.pin_chat", "Закріпити чат");
        javafx.scene.control.MenuItem pinItem = new javafx.scene.control.MenuItem(pinText);
        pinItem.getStyleClass().add("menu-item");

        SVGPath pinMenuIcon = new SVGPath();
        pinMenuIcon.setContent("M22.06 7.63L16.37 1.94A1.5 1.5 0 0 0 14.25 1.94L9.22 6.98C8.22 6.67 5.94 6.29 3.56 8.22A1.5 1.5 0 0 0 3.44 10.44L7.97 14.97L3.97 18.97A0.75 0.75 0 0 0 5.03 20.03L9.03 16.03L13.55 20.56A1.5 1.5 0 0 0 14.62 21C14.65 21 14.69 21 14.72 21A1.49 1.49 0 0 0 15.81 20.41C17.65 17.96 17.48 15.97 17.05 14.78L22.06 9.75A1.5 1.5 0 0 0 22.06 7.63ZM21 8.69L21 8.69L15.63 14.08A0.75 0.75 0 0 0 15.49 14.94C16.38 16.72 15.32 18.56 14.62 19.5L4.5 9.38C5.63 8.47 6.72 8.23 7.54 8.23A3.76 3.76 0 0 1 9.08 8.53A0.75 0.75 0 0 0 9.94 8.39L15.31 3L21 8.69Z");
        pinMenuIcon.getStyleClass().add("svg-path-secondary");

        StackPane pinIconPane = new StackPane(pinMenuIcon);
        pinIconPane.setPrefSize(20, 20);
        pinMenuIcon.setScaleX(0.85); pinMenuIcon.setScaleY(0.85);
        pinItem.setGraphic(pinIconPane);

        pinItem.setOnAction(e -> {
            boolean isNowPinned = !chat.isPinned();
            chat.setPinned(isNowPinned);
            pinItem.setText(isNowPinned ? tr("context.unpin_chat", "Відкріпити чат") : tr("context.pin_chat", "Закріпити чат"));

            if (isNowPinned) {
                // 🔥 АНІМАЦІЯ ВСТРОМЛЯННЯ СКРІПКИ
                SVGPath pinIcon = new SVGPath();
                pinIcon.setContent("M22.06 7.63L16.37 1.94A1.5 1.5 0 0 0 14.25 1.94L9.22 6.98C8.22 6.67 5.94 6.29 3.56 8.22A1.5 1.5 0 0 0 3.44 10.44L7.97 14.97L3.97 18.97A0.75 0.75 0 0 0 5.03 20.03L9.03 16.03L13.55 20.56A1.5 1.5 0 0 0 14.62 21C14.65 21 14.69 21 14.72 21A1.49 1.49 0 0 0 15.81 20.41C17.65 17.96 17.48 15.97 17.05 14.78L22.06 9.75A1.5 1.5 0 0 0 22.06 7.63ZM21 8.69L21 8.69L15.63 14.08A0.75 0.75 0 0 0 15.49 14.94C16.38 16.72 15.32 18.56 14.62 19.5L4.5 9.38C5.63 8.47 6.72 8.23 7.54 8.23A3.76 3.76 0 0 1 9.08 8.53A0.75 0.75 0 0 0 9.94 8.39L15.31 3L21 8.69Z");
                pinIcon.getStyleClass().add("svg-path-muted");
                pinIcon.setId("pin-icon");

                // Початковий стан: високо, під кутом, нульовий розмір
                pinIcon.setOpacity(0);
                pinIcon.setScaleX(0); pinIcon.setScaleY(0);
                pinIcon.setTranslateY(-12);
                pinIcon.setTranslateX(8);
                pinIcon.setRotate(45);
                badges.getChildren().add(smallIcon(pinIcon));

                ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, pinIcon);
                st.setToX(0.6); st.setToY(0.6); st.setInterpolator(ELASTIC_POP);
                TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, pinIcon);
                tt.setToY(0); tt.setToX(0); tt.setInterpolator(ELASTIC_POP);
                RotateTransition rt = new RotateTransition(edu.linkup.utils.Motion.T_MEDIUM, pinIcon);
                rt.setToAngle(0); rt.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
                FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_BASE, pinIcon);
                ft.setToValue(1);

                new ParallelTransition(ft, st, tt, rt).play();
            } else {
                // 🔥 АНІМАЦІЯ ВИСМИКУВАННЯ СКРІПКИ
                Node pinIcon = badges.lookup("#pin-icon");
                if (pinIcon != null) {
                    ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, pinIcon);
                    st.setToX(0); st.setToY(0);
                    TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, pinIcon);
                    tt.setToY(-12); tt.setToX(8);
                    RotateTransition rt = new RotateTransition(edu.linkup.utils.Motion.T_BASE, pinIcon);
                    rt.setToAngle(45);
                    FadeTransition ft = new FadeTransition(edu.linkup.utils.Motion.T_BASE, pinIcon);
                    ft.setToValue(0);

                    ParallelTransition outAnim = new ParallelTransition(ft, st, tt, rt);
                    outAnim.setOnFinished(ev -> badges.getChildren().remove(pinIcon.getParent()));
                    outAnim.play();
                }
            }

            // 🔥 МАГІЯ ШАРІВ: Піднімаємо чат "над" усіма іншими для анімації польоту
            item.setViewOrder(-1.0);
            for(Node n : chatListContainer.getChildren()) {
                if (n != item) n.setViewOrder(0.0);
            }

            new Thread(() -> {
                boolean success = supabaseService.pinChat(chat.getChatId());
                if (success) {
                    // Пауза, щоб око встигло побачити анімацію скріпки перед польотом
                    try { Thread.sleep(150); } catch (Exception ignored) {}
                    Platform.runLater(() -> loadSidebarContent());
                }
            }).start();
        });

        // --- 2. Пункт: Видалити ---
        String deleteText;
        if (chat.isGroup() || chat.isChannel()) {
            boolean owner = "owner".equals(chat.getMyRole());
            deleteText = owner
                    ? (chat.isChannel() ? tr("chat_info.delete_channel", "Видалити канал") : tr("chat_info.delete_group", "Видалити групу"))
                    : (chat.isChannel() ? tr("chat_info.leave_channel", "Покинути канал") : tr("chat_info.leave_group", "Покинути групу"));
        } else {
            deleteText = tr("context.delete_chat", "Видалити чат");
        }
        javafx.scene.control.MenuItem deleteItem = new javafx.scene.control.MenuItem(deleteText);
        deleteItem.getStyleClass().addAll("menu-item", "delete-menu-item");

        SVGPath trashLid = new SVGPath();
        trashLid.setContent("M20.25 4.5L16.5 4.5L16.5 3.75A2.25 2.25 0 0 0 14.25 1.5L9.75 1.5A2.25 2.25 0 0 0 7.5 3.75L7.5 4.5L3.75 4.5A0.75 0.75 0 0 0 3.75 6L20.25 6A0.75 0.75 0 0 0 20.25 4.5ZM9 3.75A0.75 0.75 0 0 1 9.75 3L14.25 3A0.75 0.75 0 0 1 15 3.75L15 4.5L9 4.5Z");
        trashLid.setStyle("-fx-fill: -fx-danger;");

        SVGPath trashBin = new SVGPath();
        trashBin.setContent("M4.5 6L4.5 19.5A1.5 1.5 0 0 0 6 21L18 21A1.5 1.5 0 0 0 19.5 19.5L19.5 6L18 6L18 19.5L6 19.5L6 6ZM10.5 9.75L10.5 15.75A0.75 0.75 0 0 1 9 15.75L9 9.75A0.75 0.75 0 0 1 10.5 9.75ZM15 9.75L15 15.75A0.75 0.75 0 0 1 13.5 15.75L13.5 9.75A0.75 0.75 0 0 1 15 9.75Z");
        trashBin.setStyle("-fx-fill: -fx-danger;");

        javafx.scene.Group trashGroup = new javafx.scene.Group(trashBin, trashLid);
        StackPane deleteIconPane = new StackPane(trashGroup);
        deleteIconPane.setPrefSize(20, 20);
        trashGroup.setScaleX(0.85); trashGroup.setScaleY(0.85);
        deleteItem.setGraphic(deleteIconPane);

        deleteItem.setOnAction(e -> {
            FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, item);
            fade.setToValue(0);
            TranslateTransition slide = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, item);
            slide.setToX(-30);

            ParallelTransition pt = new ParallelTransition(fade, slide);
            pt.setOnFinished(ev -> {
                chatListContainer.getChildren().remove(item);
                if (currentChatHead != null && currentChatHead.getChatId().equals(chat.getChatId())) {
                    chatContainer.setVisible(false);
                    chatInputPanel.setVisible(false);
                    placeholderContainer.setVisible(true);
                    setupPlaceholderAnimations();
                }
            });
            pt.play();

            new Thread(() -> supabaseService.deleteChat(chat.getChatId())).start();
        });

        // «Мої нотатки» завжди зверху й не видаляються — меню їм не потрібне
        if (!chat.isNotes()) {
            contextMenu.getItems().add(pinItem);
            if (!chat.isSecret()) contextMenu.getItems().add(unreadItem(chat));
            contextMenu.getItems().add(deleteItem);
        }

        contextMenu.setOnShown(event -> {
            Node menuSkinNode = contextMenu.getSkin().getNode();
            if (menuSkinNode != null) {
                menuSkinNode.setOpacity(0);
                menuSkinNode.setScaleX(0.85); menuSkinNode.setScaleY(0.85);
                FadeTransition fadeMenu = new FadeTransition(edu.linkup.utils.Motion.T_FAST, menuSkinNode); fadeMenu.setToValue(1);
                ScaleTransition scaleMenu = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, menuSkinNode);
                scaleMenu.setToX(1.0); scaleMenu.setToY(1.0); scaleMenu.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
                new ParallelTransition(fadeMenu, scaleMenu).play();
            }

            Node pinRow = pinItem.getStyleableNode();
            if (pinRow != null) {
                pinRow.setOnMouseEntered(e -> {
                    RotateTransition rt = new RotateTransition(edu.linkup.utils.Motion.T_FAST, pinMenuIcon); rt.setToAngle(-30);
                    TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, pinMenuIcon); tt.setToY(-2); tt.setToX(-1);
                    edu.linkup.utils.Motion.playExclusive(new ParallelTransition(rt, tt));
                });
                pinRow.setOnMouseExited(e -> {
                    RotateTransition rt = new RotateTransition(edu.linkup.utils.Motion.T_FAST, pinMenuIcon); rt.setToAngle(0);
                    TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, pinMenuIcon); tt.setToY(0); tt.setToX(0);
                    edu.linkup.utils.Motion.playExclusive(new ParallelTransition(rt, tt));
                });
            }

            Node deleteRow = deleteItem.getStyleableNode();
            if (deleteRow != null) {
                deleteRow.setOnMouseEntered(e -> {
                    RotateTransition rt = new RotateTransition(edu.linkup.utils.Motion.T_FAST, trashLid); rt.setToAngle(-25);
                    TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, trashLid); tt.setToY(-3); tt.setToX(-1);
                    edu.linkup.utils.Motion.playExclusive(new ParallelTransition(rt, tt));
                });
                deleteRow.setOnMouseExited(e -> {
                    RotateTransition rt = new RotateTransition(edu.linkup.utils.Motion.T_FAST, trashLid); rt.setToAngle(0);
                    TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, trashLid); tt.setToY(0); tt.setToX(0);
                    edu.linkup.utils.Motion.playExclusive(new ParallelTransition(rt, tt));
                });
            }
        });

        item.setOnContextMenuRequested(event -> {
            if (!contextMenu.getItems().isEmpty()) contextMenu.show(item, event.getScreenX(), event.getScreenY());
        });
        item.setOnMouseClicked(e -> {
            if (contextMenu.isShowing()) contextMenu.hide();
            if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
            // Повторний клік по вже відкритому чату не перезавантажує його
            if (currentChatHead != null && chat.getChatId() != null && chat.getChatId().equals(currentChatHead.getChatId())
                    && chatContainer != null && chatContainer.isVisible()) {
                openingRow = item;
                chatOnScreen = true;
                applyColumns();
                return;
            }
            openChat(chat, item);
        });

        return item;
    }

    // юай для створ рек
    private HBox createContactItem(User user) {
        HBox item = new HBox(12);
        item.setUserData(user);   // id для порівняння при оновленні (без нього рядок вважався «скелетоном» і список щоразу перемальовувався з анімацією)
        item.getProperties().put("sig", "u|" + user.getId() + "|" + user.getFirstName() + "|" + user.getLastName() + "|" + user.getAvatarUrl()
                + "|" + edu.linkup.utils.LanguageManager.getInstance().getCurrentLang());
        item.setAlignment(Pos.CENTER_LEFT);
        item.setPadding(new Insets(10));
        item.getStyleClass().add("chat-item");

        StackPane avatarContainer = new StackPane();
        Squircle avatar = new Squircle(22, Color.valueOf("#8E8E93"));

        if (user.getAvatarUrl() != null) {
            loadAvatarAsync(user.getAvatarUrl(), avatar, user.getFullName());
        }
        avatarContainer.getChildren().add(avatar);

        Circle statusDot = new Circle(5, Color.TRANSPARENT);
        statusDot.setStrokeWidth(2);
        StackPane.setAlignment(statusDot, Pos.BOTTOM_RIGHT);
        statusDot.setUserData(user.getEmail());
        statusDot.setId("status-dot");
        avatarContainer.getChildren().add(statusDot);

        VBox info = new VBox(3);
        info.setAlignment(Pos.CENTER_LEFT);

        String fName = user.getFirstName() != null ? user.getFirstName() : "User";
        String lName = user.getLastName() != null ? user.getLastName() : "";
        String fullName = (fName + " " + lName).trim();

        Label nameLabel = new Label(fullName);
        nameLabel.getStyleClass().add("chat-item-name");

        Label msgLabel = new Label(tr("search.click_to_message", "Натисніть, щоб написати"));
        msgLabel.getStyleClass().add("chat-item-message");

        info.getChildren().addAll(nameLabel, msgLabel);
        item.getChildren().addAll(avatarContainer, info);

        ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, avatarContainer);
        scaleUp.setToX(1.15); scaleUp.setToY(1.15);
        scaleUp.setInterpolator(ELASTIC_SPRING);

        ScaleTransition scaleDown = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, avatarContainer);
        scaleDown.setToX(1.0); scaleDown.setToY(1.0);
        scaleDown.setInterpolator(SMOOTH_CURVE);

        item.setOnMouseEntered(e -> {
            scaleDown.stop();
            edu.linkup.utils.Motion.playExclusive(scaleUp);
        });

        item.setOnMouseExited(e -> {
            scaleUp.stop();
            edu.linkup.utils.Motion.playExclusive(scaleDown);
        });

        item.setOnMouseClicked(e -> {
            if (item.isDisabled()) return;
            item.setDisable(true); // Миттєво блокуємо від подвійних/спам кліків

            // 1. Анімація запускається незалежно і йде своїм фоном
            ScaleTransition press = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, item);
            press.setToX(0.95); press.setToY(0.95);
            ScaleTransition release = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, item);
            release.setToX(1.0); release.setToY(1.0);
            SequentialTransition clickAnim = new SequentialTransition(press, release);
            clickAnim.play();

            // 2. Перевіряємо локальний кеш (O(1) швидкість)
            String cachedChatId = existingPrivateChats.get(user.getId());

            if (cachedChatId != null) {
                // 🔥 Чат вже існує! Відкриваємо його МИТТЄВО.
                String uName = (user.getFirstName() != null ? user.getFirstName() : "User") +
                        " " + (user.getLastName() != null ? user.getLastName() : "");

                edu.linkup.model.ChatHead tempHead = new edu.linkup.model.ChatHead(
                        cachedChatId, uName.trim(), user.getAvatarUrl(), "private"
                );
                tempHead.setPartnerId(user.getId());
                tempHead.setPartnerEmail(user.getEmail());

                openChat(tempHead, null);

                // Після анімації просто розблоковуємо кнопку і оновлюємо сайдбар
                clickAnim.setOnFinished(ev -> {
                    item.setDisable(false);
                    loadSidebarContent();
                });

            } else {
                // 🌐 Чату немає. Робимо HTTP запит до Edge Function ПАРАЛЕЛЬНО з анімацією
                new Thread(() -> {
                    String newChatId = supabaseService.createPrivateChatIfNotExists(currentUser.getId(), user.getId());

                    Platform.runLater(() -> {
                        item.setDisable(false);

                        if (newChatId != null && !newChatId.isEmpty()) {
                            // Зберігаємо новий ID у кеш на майбутнє
                            existingPrivateChats.put(user.getId(), newChatId);

                            String uName = (user.getFirstName() != null ? user.getFirstName() : "User") +
                                    " " + (user.getLastName() != null ? user.getLastName() : "");

                            edu.linkup.model.ChatHead tempHead = new edu.linkup.model.ChatHead(
                                    newChatId, uName.trim(), user.getAvatarUrl(), "private"
                            );
                            tempHead.setPartnerId(user.getId());
                            tempHead.setPartnerEmail(user.getEmail());

                            openChat(tempHead, null);
                            loadSidebarContent();
                        } else {
                            Alerts.showModal(
                                    rootStack,
                                    tr("net.lost_title", "З'єднання втрачено"),
                                    tr("net.chat_create_error", "Не вдалося створити чат. Сервер недоступний або немає інтернету."),
                                    Alerts.AlertType.ERROR
                            );
                        }
                    });
                }).start();
            }
        });

        return item;
    }

    // анімка ведення тексту

    // анімка входу

    /** Анімацію входу вже показано (наприклад, під час показу з кешу) — вдруге не граємо. */
    private boolean entryPlayed = false;
    /** Показано дані з кешу; справжній вхід (setUserData) ще не завершився. */
    private boolean previewing = false;

    private void playEntryAnimation() {
        if (mainContent == null || entryPlayed) return;
        entryPlayed = true;

        mainContent.setVisible(true);

        ParallelTransition entryAnim = new ParallelTransition();

        if (bgImage != null) {
            FadeTransition fadeBg = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, bgImage);
            //fadeBg.setFromValue(0);
            fadeBg.setToValue(1);
            entryAnim.getChildren().add(fadeBg);
        }

        FadeTransition fadeMain = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, mainContent);
        fadeMain.setFromValue(0);
        fadeMain.setToValue(1);

        ScaleTransition scaleMain = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, mainContent);
        scaleMain.setFromX(0.985);
        scaleMain.setFromY(0.985);
        scaleMain.setToX(1.0);
        scaleMain.setToY(1.0);
        scaleMain.setInterpolator(SMOOTH_CURVE);

        entryAnim.getChildren().addAll(fadeMain, scaleMain);

        entryAnim.play();
        System.out.println("Entry animation started successfully");
    }

    // бар драггінг та лоігка кнопок навігації

    private void makeStageDraggable() {
        if (customTitleBar == null) return;

        customTitleBar.setOnMousePressed(event -> {
            if (nativeMode) return;
            dragPressX = event.getScreenX();
            dragPressY = event.getScreenY();
            if (isMaximized) return;

            if (rootStack.getScene() != null && rootStack.getScene().getWindow() != null) {
                xOffset = rootStack.getScene().getWindow().getX() - event.getScreenX();
                yOffset = rootStack.getScene().getWindow().getY() - event.getScreenY();
            }
        });

        customTitleBar.setOnMouseDragged(event -> {
            if (nativeMode || windowAnimating) return;
            if (isMaximized) {
                // Потягнули шапку розгорнутого вікна — повертаємо звичайний розмір і тягнемо далі
                if (Math.hypot(event.getScreenX() - dragPressX, event.getScreenY() - dragPressY) < 8) return;
                restoreFromMaximizedForDrag(event);
            }

            if (rootStack.getScene() != null && rootStack.getScene().getWindow() != null) {
                rootStack.getScene().getWindow().setX(event.getScreenX() + xOffset);
                rootStack.getScene().getWindow().setY(event.getScreenY() + yOffset);
            }
        });

        customTitleBar.setOnMouseClicked(event -> {
            if (!nativeMode && event.getClickCount() == 2 && event.getButton() == javafx.scene.input.MouseButton.PRIMARY) {
                toggleMaximize();
            }
        });
    }

    /** Точка сцени — порожнє місце шапки (не кнопка): Windows тягне вікно, розгортає подвійним кліком, Snap. */
    private boolean isTitleBarCaption(double sceneX, double sceneY) {
        if (customTitleBar == null || customTitleBar.getScene() == null || !customTitleBar.isVisible()) return false;
        javafx.geometry.Bounds b = customTitleBar.localToScene(customTitleBar.getLayoutBounds());
        if (b == null || !b.contains(sceneX, sceneY)) return false;
        return !hitsInteractive(customTitleBar, sceneX, sceneY);
    }

    private static boolean hitsInteractive(javafx.scene.Parent parent, double x, double y) {
        for (Node n : parent.getChildrenUnmodifiable()) {
            if (!n.isVisible() || n.isMouseTransparent()) continue;
            javafx.geometry.Bounds nb = n.localToScene(n.getLayoutBounds());
            if (nb == null || !nb.contains(x, y)) continue;
            if (n instanceof javafx.scene.control.Control || n.getOnMouseClicked() != null || n.getOnMousePressed() != null) return true;
            if (n instanceof javafx.scene.Parent p && hitsInteractive(p, x, y)) return true;
        }
        return false;
    }

    private void setupRoundedCorners() {
        if (rootStack == null) return;
        // Розгорнуте вікно — рівні краї (раніше debounce після resize повертав заокруглення і на весь екран)
        // Нативне вікно заокруглює сама Windows 11; розгорнуте — рівні краї
        if (nativeMode || isMaximized) { rootStack.setClip(null); return; }

        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(rootStack.widthProperty());
        clip.heightProperty().bind(rootStack.heightProperty());

        // Global window corner radius
        clip.setArcWidth(30);
        clip.setArcHeight(30);

        rootStack.setClip(clip);
    }

    // ==========================================
    // 🪟 РОЗГОРТАННЯ НА ВЕСЬ ЕКРАН (плавно) + АДАПТИВНИЙ ЧАТ
    // ==========================================

    private boolean windowAnimating = false;
    /** Поточна максимальна ширина бульбашки (росте на широкому екрані). */
    private double bubbleMaxWidth = 350;
    /** Ширина колонки повідомлень у «широкому режимі» (як у Telegram Desktop). */
    private static final double WIDE_COLUMN = 980;

    private static final Interpolator WINDOW_EASE = Interpolator.SPLINE(0.22, 1.0, 0.36, 1.0);

    /** Екран, на якому зараз вікно (а не завжди основний). */
    private javafx.stage.Screen screenOf(javafx.stage.Stage stage) {
        javafx.collections.ObservableList<javafx.stage.Screen> list = javafx.stage.Screen.getScreensForRectangle(
                stage.getX() + stage.getWidth() / 2, stage.getY() + stage.getHeight() / 2, 1, 1);
        return list.isEmpty() ? javafx.stage.Screen.getPrimary() : list.get(0);
    }

    @FXML
    protected void toggleMaximize() {
        if (windowAnimating || rootStack == null || rootStack.getScene() == null) return;
        javafx.stage.Stage stage = (javafx.stage.Stage) rootStack.getScene().getWindow();
        if (nativeMode) {
            // Рідна анімація Windows — як у будь-якого вікна
            if (reactionPopup != null) reactionPopup.hide();
            edu.linkup.utils.NativeWindow.toggleMaximize(stage);
            return;
        }
        javafx.geometry.Rectangle2D screen = screenOf(stage).getVisualBounds();
        if (!isMaximized) {
            savedX = stage.getX();
            savedY = stage.getY();
            savedWidth = stage.getWidth();
            savedHeight = stage.getHeight();
            animateWindow(stage,
                    new javafx.geometry.Rectangle2D(savedX, savedY, savedWidth, savedHeight), screen, true);
        } else {
            // Якщо збереженого розміру немає (вікно стартувало розгорнутим) — 75% екрана по центру
            if (savedWidth < 200 || savedHeight < 200) {
                savedWidth = Math.max(1000, screen.getWidth() * 0.75);
                savedHeight = Math.max(700, screen.getHeight() * 0.8);
                savedX = screen.getMinX() + (screen.getWidth() - savedWidth) / 2;
                savedY = screen.getMinY() + (screen.getHeight() - savedHeight) / 2;
            }
            animateWindow(stage, screen,
                    new javafx.geometry.Rectangle2D(savedX, savedY, savedWidth, savedHeight), false);
        }
    }

    /**
     * Плавна зміна розміру вікна без «стрибка» і без знімків.
     * Вікно ОС на час анімації займає більший прямокутник (воно прозоре), а справжній інтерфейс
     * анімується всередині нього через відступи кореня: він сам перекомпоновується на кожному кадрі,
     * тож нічого не розтягується. Реальний resize вікна — лише один, і в момент, коли розмір
     * інтерфейсу вже збігається з новим, тому переходу не видно.
     */
    private void animateWindow(javafx.stage.Stage stage, javafx.geometry.Rectangle2D from,
                               javafx.geometry.Rectangle2D to, boolean maximize) {
        windowAnimating = true;
        if (reactionPopup != null) reactionPopup.hide();

        javafx.geometry.Rectangle2D big = maximize ? to : from;
        Insets a = insetsIn(big, from), b = insetsIn(big, to);
        double ra = maximize ? 15 : 0, rb = maximize ? 0 : 15;

        Rectangle clip = new Rectangle();
        java.util.function.DoubleConsumer apply = p -> {
            double top = a.getTop() + (b.getTop() - a.getTop()) * p;
            double right = a.getRight() + (b.getRight() - a.getRight()) * p;
            double bottom = a.getBottom() + (b.getBottom() - a.getBottom()) * p;
            double left = a.getLeft() + (b.getLeft() - a.getLeft()) * p;
            double r = ra + (rb - ra) * p;
            rootStack.setPadding(new Insets(top, right, bottom, left));
            clip.setX(left);
            clip.setY(top);
            clip.setWidth(Math.max(0, big.getWidth() - left - right));
            clip.setHeight(Math.max(0, big.getHeight() - top - bottom));
            clip.setArcWidth(r * 2);
            clip.setArcHeight(r * 2);
        };

        Transition t = new Transition() {
            { setCycleDuration(Duration.millis(maximize ? 280 : 240)); setInterpolator(WINDOW_EASE); }
            @Override protected void interpolate(double p) { apply.accept(p); }
        };

        // Старт: інтерфейс лишається там, де був, а вікно ОС стає великим під «знімком» (див. resizeCovered)
        if (maximize) {
            resizeCovered(stage, big, () -> { apply.accept(0); rootStack.setClip(clip); }, t::play);
        } else {
            t.play();
        }

        t.setOnFinished(e -> {
            Runnable finish = () -> {
                rootStack.setPadding(Insets.EMPTY);
                isMaximized = maximize;
                setupRoundedCorners();
                iconMaximize.setContent(maximize ? ICON_WIN_RESTORE : ICON_WIN_MAXIMIZE);
                windowAnimating = false;
            };
            if (maximize) {
                finish.run();
            } else {
                // Інтерфейс уже рівно в розмірі «to»: під знімком прибираємо відступи й зменшуємо вікно ОС
                resizeCovered(stage, to, () -> { rootStack.setPadding(Insets.EMPTY); rootStack.setClip(null); }, finish);
            }
        });
    }

    /**
     * Змінює розмір і положення прозорого вікна без видимого стрибка й без «дірки».
     *
     * Windows застосовує переміщення вікна одразу, а прозорість і новий кадр — лише з наступним
     * малюванням, і на різних комп'ютерах у різному порядку. Через це раніше на 1–2 кадри старе
     * зображення «стрибало» в нове місце, а потім вікно зникало зовсім.
     *
     * Тепер поверх вікна на ці кадри стає окреме прозоре вікно з точним знімком інтерфейсу на тому ж місці.
     * Під ним справжнє вікно ховається, змінює розмір ({@code prepare} — у тому ж кадрі), малює новий кадр
     * і знову з'являється — і лише тоді знімок прибирається. Справжнє вікно і знімок перекриваються,
     * тож розриву немає.
     */
    private void resizeCovered(javafx.stage.Stage stage, javafx.geometry.Rectangle2D r,
                               Runnable prepare, Runnable after) {
        javafx.scene.Parent root = stage.getScene().getRoot();
        javafx.stage.Stage cover = null;
        try {
            double sx = stage.getOutputScaleX(), sy = stage.getOutputScaleY();
            SnapshotParameters sp = new SnapshotParameters();
            sp.setFill(Color.TRANSPARENT);
            sp.setTransform(javafx.scene.transform.Transform.scale(sx, sy));
            WritableImage shot = root.snapshot(sp, null);

            // Знімок займає об'єднання старого і нового прямокутників — щоб покрити обидва положення
            double minX = Math.min(stage.getX(), r.getMinX()), minY = Math.min(stage.getY(), r.getMinY());
            double maxX = Math.max(stage.getX() + stage.getWidth(), r.getMaxX());
            double maxY = Math.max(stage.getY() + stage.getHeight(), r.getMaxY());

            ImageView iv = new ImageView(shot);
            iv.setFitWidth(stage.getWidth());
            iv.setFitHeight(stage.getHeight());
            iv.setLayoutX(stage.getX() - minX);
            iv.setLayoutY(stage.getY() - minY);
            javafx.scene.layout.Pane pane = new javafx.scene.layout.Pane(iv);
            pane.setStyle("-fx-background-color: transparent;");
            pane.setMouseTransparent(true);

            cover = new javafx.stage.Stage(StageStyle.TRANSPARENT);
            cover.initOwner(stage);
            javafx.scene.Scene sc = new javafx.scene.Scene(pane, maxX - minX, maxY - minY, Color.TRANSPARENT);
            cover.setScene(sc);
            cover.setX(minX);
            cover.setY(minY);
            cover.show();
            stage.requestFocus();
        } catch (Throwable ex) {
            System.err.println("[window] snapshot cover failed: " + ex);
            cover = null;
        }
        final javafx.stage.Stage coverStage = cover;
        double prevOpacity = stage.getOpacity() > 0 ? stage.getOpacity() : 1.0;

        // Кроки по кадрах: 0–1 знімок з'являється, 2 ховаємо вікно, 3 змінюємо розмір,
        // 6 показуємо вікно, 8 прибираємо знімок
        new AnimationTimer() {
            int frame = 0;
            @Override public void handle(long now) {
                frame++;
                if (frame == 2) {
                    stage.setOpacity(0);
                } else if (frame == 3) {
                    if (prepare != null) prepare.run();
                    stage.setX(r.getMinX());
                    stage.setY(r.getMinY());
                    stage.setWidth(r.getWidth());
                    stage.setHeight(r.getHeight());
                } else if (frame == 6) {
                    stage.setOpacity(prevOpacity);
                } else if (frame >= 8) {
                    stop();
                    if (coverStage != null) coverStage.hide();
                    stage.requestFocus();
                    if (after != null) after.run();
                }
            }
        }.start();
    }

    /**
     * Швидка зміна розміру без знімка — лише для перетягування розгорнутого вікна за шапку
     * (там окреме вікно поверх перехопило б мишу, а розмір має змінитися одразу).
     */
    private void resizeHidden(javafx.stage.Stage stage, javafx.geometry.Rectangle2D r, Runnable after) {
        double prevOpacity = stage.getOpacity();
        stage.setOpacity(0);
        stage.setX(r.getMinX());
        stage.setY(r.getMinY());
        stage.setWidth(r.getWidth());
        stage.setHeight(r.getHeight());
        new AnimationTimer() {
            int frames = 0;
            @Override public void handle(long now) {
                if (++frames < 3) return;
                stop();
                stage.setOpacity(prevOpacity > 0 ? prevOpacity : 1.0);
                if (after != null) after.run();
            }
        }.start();
    }

    /** Відступи прямокутника r усередині прямокутника outer. */
    private static Insets insetsIn(javafx.geometry.Rectangle2D outer, javafx.geometry.Rectangle2D r) {
        return new Insets(
                Math.max(0, r.getMinY() - outer.getMinY()),
                Math.max(0, outer.getMaxX() - r.getMaxX()),
                Math.max(0, outer.getMaxY() - r.getMaxY()),
                Math.max(0, r.getMinX() - outer.getMinX()));
    }

    /** Перетягування шапки розгорнутого вікна: вікно повертається до звичайного розміру «під курсором». */
    private void restoreFromMaximizedForDrag(javafx.scene.input.MouseEvent event) {
        javafx.stage.Stage stage = (javafx.stage.Stage) rootStack.getScene().getWindow();
        javafx.geometry.Rectangle2D screen = screenOf(stage).getVisualBounds();
        double w = savedWidth > 200 ? savedWidth : Math.max(1000, screen.getWidth() * 0.75);
        double h = savedHeight > 200 ? savedHeight : Math.max(700, screen.getHeight() * 0.8);
        double ratio = (event.getScreenX() - stage.getX()) / Math.max(1, stage.getWidth());
        double nx = event.getScreenX() - w * ratio;
        double ny = Math.max(screen.getMinY(), event.getScreenY() - event.getSceneY());
        isMaximized = false;
        resizeHidden(stage, new javafx.geometry.Rectangle2D(nx, ny, w, h), null);
        setupRoundedCorners();
        applyWallpaper();
        iconMaximize.setContent(ICON_WIN_MAXIMIZE);
        xOffset = stage.getX() - event.getScreenX();
        yOffset = stage.getY() - event.getScreenY();
    }

    /**
     * Адаптивний чат: на широкому вікні бульбашки ширші, а колонка повідомлень і поле вводу
     * центруються з обмеженою шириною (як «широкий режим» Telegram Desktop).
     */
    private void setupAdaptiveChat() {
        if (messagesScroll == null || messagesContainer == null) return;
        PauseTransition debounce = new PauseTransition(Duration.millis(40));
        debounce.setOnFinished(e -> applyAdaptiveChat());
        messagesScroll.viewportBoundsProperty().addListener((o, a, b) -> {
            if (a == null || Math.abs(a.getWidth() - b.getWidth()) > 1) debounce.playFromStart();
        });
    }

    private void applyAdaptiveChat() {
        if (messagesScroll == null || messagesContainer == null) return;
        double vw = messagesScroll.getViewportBounds().getWidth();
        if (vw <= 0) return;

        double side = Math.max(20, (vw - WIDE_COLUMN) / 2);
        // Відступи — через inline-стиль з !important: стиль у FXML і styles_main.css
        // (-fx-padding: 20 … !important) інакше перекривають setPadding(...) з коду
        messagesContainer.setStyle(String.format(java.util.Locale.ROOT,
                "-fx-padding: 20 %.1f 20 %.1f !important; -fx-background-color: transparent;", side, side));

        double column = Math.min(vw, WIDE_COLUMN) - 40;
        double newMax = Math.max(350, Math.min(560, column * 0.62));
        if (Math.abs(newMax - bubbleMaxWidth) > 1) {
            bubbleMaxWidth = newMax;
            for (Node row : messagesContainer.getChildren()) applyBubbleWidth(row, 0);
        }

        if (chatInputPanel != null) {
            // Поле вводу — по центру, тієї ж ширини, що й колонка повідомлень
            double extra = Math.max(0, side - 20);
            chatInputPanel.setMaxWidth(Double.MAX_VALUE);
            if (chatInputPanel.getParent() instanceof VBox) VBox.setMargin(chatInputPanel, new Insets(0, extra, 0, extra));
        }
    }


    private void applyBubbleWidth(Node n, int depth) {
        if (depth > 4 || n == null) return;
        if (n.getProperties().containsKey("adaptive-bubble") && n instanceof Region r) r.setMaxWidth(bubbleMaxWidth);
        if (n.getProperties().containsKey("adaptive-text") && n instanceof Region r) r.setMaxWidth(bubbleMaxWidth - 50);
        if (n instanceof Parent p) for (Node c : p.getChildrenUnmodifiable()) applyBubbleWidth(c, depth + 1);
    }


    // чат інпут

    private void setupInputHandlers() {
        // 🔥 ФІКС: Повністю видалено блок messagesContainer.heightProperty().addListener
        // Тепер чат не буде мимовільно стрибати вниз при завантаженні старих реплік!

        if (inputField != null) {
            inputField.setOnSend(this::onSendMessage);
            inputField.setOnEditLast(this::editLastOwn);
            inputField.setOnCancel(() -> {
                if (editingMessage == null && replyingToMessage == null) return false;
                exitSpecialModes();
                return true;
            });
            setupFileDrop();

            // Кнопка відправки видима завжди (вона ж надсилає голосове під час запису)

            inputField.setOnKeyTyped(e -> {
                if (currentChatPartner != null) {
                    long now = System.currentTimeMillis();
                    if (now - lastTypingTime > 1500) {
                        lastTypingTime = now;
                        new Thread(() -> supabaseService.setTypingStatus(currentUser.getEmail(), currentChatPartner.getEmail())).start();
                    }
                }
            });
        }
    }

    // анімки до кнопок навігації

    @FXML
    protected void minimizeApp() {
        if (rootStack.getScene() == null) return;
        Stage stage = (Stage) rootStack.getScene().getWindow();
        if (nativeMode) { edu.linkup.utils.NativeWindow.minimize(stage); return; }

        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, rootStack);
        scale.setToX(0.8);
        scale.setToY(0.8);

        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, rootStack);
        fade.setToValue(0.0);

        ParallelTransition anim = new ParallelTransition(scale, fade);
        anim.setOnFinished(e -> {
            stage.setIconified(true);
            rootStack.setScaleX(1.0);
            rootStack.setScaleY(1.0);
            rootStack.setOpacity(1.0);
        });
        anim.play();
    }

    @FXML
    protected void closeApp() {
        if (hideToTray()) return;
        if (nativeMode && rootStack.getScene() != null) {
            // Вікно зникає з рідною анімацією Windows, а вихід завершується у фоні
            Platform.setImplicitExit(false);
            rootStack.getScene().getWindow().hide();
            performShutdown();
            return;
        }
        ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, rootStack);
        scale.setToX(0.9);
        scale.setToY(0.9);

        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, rootStack);
        fade.setToValue(0.0);

        ParallelTransition exitAnim = new ParallelTransition(scale, fade);
        exitAnim.setOnFinished(e -> performShutdown());
        exitAnim.play();
    }

    /** Вікно сховане у трей: не видиме, але чати далі оновлюються. */
    private volatile boolean inTray;
    /** Вікно видно на екрані (не згорнуте й не в треї): лише тоді повідомлення вважаються прочитаними. */
    private volatile boolean windowVisible = true;
    private Runnable windowActivity = () -> { };

    private Stage mainStage() {
        return rootStack != null && rootStack.getScene() != null && rootStack.getScene().getWindow() instanceof Stage st ? st : null;
    }

    private boolean hideToTray() {
        Stage stage = mainStage();
        if (stage == null || !nativeMode || currentUser == null
                || !edu.linkup.utils.Tray.enabled() || !edu.linkup.utils.Tray.installed()
                || edu.linkup.utils.UpdateService.get().installOnExitScheduled()) return false;   // оновлення чекає на справжнє закриття
        if (!edu.linkup.utils.NativeWindow.setHidden(stage, true)) return false;
        inTray = true;
        windowActivity.run();
        try { saveOpenChatToCache(); } catch (Exception ignored) { }
        String email = currentUser.getEmail();
        new Thread(() -> { if (inTray) supabaseService.setUserOffline(email); }, "tray-offline").start();
        edu.linkup.utils.Tray.explainOnce();
        return true;
    }

    /** Показати вікно, де б воно не було: у треї, згорнуте чи під іншими. */
    private void showWindow() {
        Stage stage = mainStage();
        if (stage == null) return;
        if (inTray) {
            edu.linkup.utils.NativeWindow.setHidden(stage, false);
            inTray = false;
            if (currentUser != null) {
                String email = currentUser.getEmail();
                new Thread(() -> supabaseService.sendHeartbeat(email), "tray-online").start();
            }
        }
        if (stage.isIconified()) stage.setIconified(false);
        // Windows не пускає вікно наперед з фонового процесу — короткий «поверх усіх» пускає
        stage.setAlwaysOnTop(true);
        stage.setAlwaysOnTop(false);
        stage.toFront();
        stage.requestFocus();
        windowActivity.run();
    }

    // вихід з проги

    private void performShutdown() {
        System.out.println("Closing Application...");
        isRunning = false;
        keepPolling = false;
        try { saveOpenChatToCache(); } catch (Exception ignored) { }

        new Thread(() -> {
            edu.linkup.utils.LocalCache.flush(1500);
            if (currentUser != null) {
                try {
                    supabaseService.setUserOffline(currentUser.getEmail());
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            Platform.runLater(() -> {
                System.out.println("Bye bye!");
                Platform.exit();
                System.exit(0);
            });
        }).start();
    }

    private void setupOverlayFix() {
        if (newsOverlay != null) {
            newsOverlay.setPickOnBounds(false);
            newsOverlay.visibleProperty().addListener((o, old, val) -> newsOverlay.setPickOnBounds(val));
        }
        if (profilePeekOverlay != null) {
            profilePeekOverlay.setPickOnBounds(false);
            profilePeekOverlay.visibleProperty().addListener((o, old, val) -> profilePeekOverlay.setPickOnBounds(val));
        }

        if (customTitleBar != null) {
            customTitleBar.setPickOnBounds(true);
        }
    }

    // доп метод - колір в hex
    private String toHex(Color c) {
        return String.format("#%02X%02X%02X",
                (int) (c.getRed() * 255),
                (int) (c.getGreen() * 255),
                (int) (c.getBlue() * 255));
    }

    private void startContactStatusUpdater() {
        Thread updaterThread = new Thread(() -> {
            while (isRunning) {
                try {
                    Thread.sleep(isAppWindowActive() ? 5000 : 15000);
                    if (!isRunning || currentUser == null) break;

                    CompletableFuture<java.util.Map<String, Circle>> dotsFuture = new CompletableFuture<>();

                    Platform.runLater(() -> {
                        java.util.Map<String, Circle> dotsMap = new java.util.HashMap<>();
                        for (Node node : chatListContainer.getChildren()) {
                            if (node instanceof HBox) {
                                HBox item = (HBox) node;
                                if (!item.getChildren().isEmpty() && item.getChildren().get(0) instanceof StackPane) {
                                    StackPane avatarPane = (StackPane) item.getChildren().get(0);
                                    for (Node child : avatarPane.getChildren()) {
                                        if (child instanceof Circle && "status-dot".equals(child.getId())) {
                                            String email = (String) child.getUserData();
                                            if (email != null) {
                                                dotsMap.put(email, (Circle) child);
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        dotsFuture.complete(dotsMap);
                    });

                    java.util.Map<String, Circle> dotsMap = dotsFuture.join();
                    if (dotsMap.isEmpty()) continue;

                    // Один пакетний запит на всі видимі контакти
                    java.util.Map<String, Boolean> statuses = supabaseService.getOnlineStatuses(dotsMap.keySet());
                    Platform.runLater(() -> dotsMap.forEach((email, dot) ->
                            updateStatusDotColor(dot, Boolean.TRUE.equals(statuses.get(email)))));

                } catch (InterruptedException e) {
                    break;
                } catch (Exception e) {
                    // мережа тощо — не зупиняємо оновлення назавжди, просто пробуємо пізніше
                }
            }
        });
        updaterThread.setDaemon(true);
        updaterThread.start();
    }

    // статус
    private SVGPath findStatusIcon(VBox bubble) {
        if (bubble == null) return null;
        // Після рядка часу можуть стояти реакції та кнопки бота
        for (Node child : bubble.getChildren()) {
            if (!(child instanceof HBox meta)) continue;
            for (Node n : meta.getChildren()) if (n instanceof SVGPath p && "status-icon".equals(n.getId())) return p;
        }
        return null;
    }

    /**
     * Плавна зміна іконки статусу: стискаємо стару -> міняємо контур і колір -> розкриваємо нову.
     */
    private void animateStatusIcon(SVGPath icon, String newContent, Color newFill) {
        if (icon == null) return;

        // зупиняємо попередню анімацію цієї іконки, якщо вона ще йде
        Object prev = icon.getProperties().get("statusAnim");
        if (prev instanceof Animation a) a.stop();

        // той самий контур: просто виставляємо колір, без анімації
        if (newContent.equals(icon.getContent())) {
            icon.setFill(newFill);
            icon.setOpacity(1.0);
            icon.setScaleX(STATUS_ICON_SCALE);
            icon.setScaleY(STATUS_ICON_SCALE);
            return;
        }

        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_PRESS, icon);
        fadeOut.setToValue(0.0);
        fadeOut.setInterpolator(edu.linkup.utils.Motion.EASE_IN);

        ScaleTransition shrink = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, icon);
        shrink.setToX(STATUS_ICON_SCALE * 0.4);
        shrink.setToY(STATUS_ICON_SCALE * 0.4);
        shrink.setInterpolator(edu.linkup.utils.Motion.EASE_IN);

        ParallelTransition out = new ParallelTransition(fadeOut, shrink);

        out.setOnFinished(e -> {
            icon.setContent(newContent);
            icon.setFill(newFill);

            FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_FAST, icon);
            fadeIn.setToValue(1.0);
            fadeIn.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

            ScaleTransition grow = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, icon);
            grow.setToX(STATUS_ICON_SCALE);
            grow.setToY(STATUS_ICON_SCALE);
            grow.setInterpolator(BACK_OUT);

            ParallelTransition in = new ParallelTransition(fadeIn, grow);
            in.setOnFinished(ev -> icon.getProperties().remove("statusAnim"));
            icon.getProperties().put("statusAnim", in);
            in.play();
        });

        icon.getProperties().put("statusAnim", out);
        out.play();
    }

    private void updateStatusDotColor(Circle dot, boolean isOnline) {
        if (dot == null) return;

        if (isOnline) {
            dot.setFill(Color.web("#34C759"));
            dot.setStroke(Color.WHITE);
        } else {
            dot.setFill(Color.TRANSPARENT);
            dot.setStroke(Color.TRANSPARENT);
        }
    }

    private void updateReadStatusIcons(List<edu.linkup.model.Message> serverMessages) {
        // зіставляємо за id, а не за індексом
        java.util.Map<String, edu.linkup.model.Message> byId = new java.util.HashMap<>();
        for (edu.linkup.model.Message m : serverMessages) byId.put(m.getId(), m);

        for (Node node : messagesContainer.getChildren()) {
            if (!node.getStyleClass().contains("msg-row")) continue;
            if (!(node.getUserData() instanceof Message local)) continue;   // ще не підтверджені пропускаємо

            edu.linkup.model.Message serverMsg = byId.get(local.getId());
            if (serverMsg == null || !isMessageFromMe(serverMsg)) continue;

            HBox row = (HBox) node;
            for (Node child : row.getChildren()) {
                if (!(child instanceof VBox bubble)) continue;

                SVGPath icon = findStatusIcon(bubble);
                if (icon == null) continue;

                if (serverMsg.isRead()) {
                    animateStatusIcon(icon, ICON_DOUBLE_TICK, TICK_READ);
                } else {
                    animateStatusIcon(icon, ICON_SINGLE_TICK, TICK_SENT);
                }
            }
        }
    }


    // профіль користувача (ПОВНІСТЮ ОНОВЛЕНО: Асинхронний захист UI від зависань)
    private void openUserProfile(String targetEmail) {
        if (targetEmail == null || targetEmail.trim().isEmpty() || "unknown".equals(targetEmail)) {
            return;
        }
        final StackPane profileView;
        final UserProfileController controller;
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/user-profile-view.fxml"));
            profileView = loader.load();
            controller = loader.getController();
        } catch (Exception e) {
            System.err.println("❌ Помилка завантаження вікна профілю:");
            e.printStackTrace();
            return;
        }
        Runnable close = () -> {
            FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_BASE, profileView);
            fadeOut.setToValue(0.0);
            fadeOut.setOnFinished(e -> rootStack.getChildren().remove(profileView));
            fadeOut.play();
        };
        controller.setMainController(this);
        // Вікно з'являється одразу — зі скелетами, поки йде запит
        controller.showLoading(close);
        rootStack.getChildren().add(profileView);

        profileView.setOpacity(0);
        Node card = profileView.lookup("#profileCard");
        FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, profileView);
        fade.setToValue(1.0);
        if (card != null) {
            card.setScaleX(0.88);
            card.setScaleY(0.88);
            ScaleTransition scale = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
            scale.setToX(1.0); scale.setToY(1.0);
            scale.setInterpolator(SETTINGS_SPRING);
            new ParallelTransition(fade, scale).play();
        } else fade.play();

        Thread t = new Thread(() -> {
            User freshUser = null;
            boolean isOnline = false;
            try {
                freshUser = supabaseService.findUserByEmail(targetEmail);
                if (freshUser != null) isOnline = supabaseService.isUserOnline(targetEmail);
            } catch (Exception e) {
                e.printStackTrace();
            }
            final User u = freshUser;
            final boolean on = isOnline;
            Platform.runLater(() -> {
                if (profileView.getParent() == null) return;   // уже закрили
                if (u == null) controller.showLoadError(tr("user_profile.not_found", "Користувача не знайдено"));
                else controller.setup(u, on, close);
            });
        }, "user-profile");
        t.setDaemon(true);
        t.start();
    }

    // ══════════════════════════════════════════════════════════
    // Фон вікна: одна точка правди — applyWallpaper()
    //   null       → фірмова «аврора» (залежить від теми)
    //   "#rrggbb"  → суцільний колір
    //   шлях       → власна картинка (cover) + розмиття з налаштувань
    // ══════════════════════════════════════════════════════════

    private String wallpaperImagePath;
    private javafx.scene.image.Image wallpaperImage;
    private Region wallpaperScrim;

    /** Намалювати фон за поточними налаштуваннями. Дешево: картинка кешується. */
    private void applyWallpaper() {
        if (bgImage == null) return;
        edu.linkup.utils.ThemeManager tm = edu.linkup.utils.ThemeManager.getInstance();
        edu.linkup.utils.ThemeManager.Wall wall = tm.wall();
        String path = wall.path();
        bgImage.setStyle("");
        bgImage.setScaleX(1);
        bgImage.setScaleY(1);

        if (path != null && path.startsWith("#")) {
            bgImage.getChildren().clear();
            bgImage.setEffect(null);
            try {
                bgImage.setBackground(new Background(new BackgroundFill(Color.web(path), CornerRadii.EMPTY, Insets.EMPTY)));
                return;
            } catch (IllegalArgumentException ignored) { /* зіпсований колір — нижче аврора */ }
        } else if (path != null && !path.isBlank()) {
            File file = new File(path);
            if (file.isFile()) {
                if (!path.equals(wallpaperImagePath) || wallpaperImage == null || wallpaperImage.isError()) {
                    wallpaperImagePath = path;
                    wallpaperImage = new javafx.scene.image.Image(file.toURI().toString(), true);
                    javafx.scene.image.Image img = wallpaperImage;
                    img.errorProperty().addListener((o, a, b) -> {
                        if (b && img == wallpaperImage) Platform.runLater(() -> {
                            System.err.println("[UI SYSTEM] Не вдалося завантажити шпалери: " + path);
                            wallpaperImage = null;
                            wallpaperImagePath = null;
                            edu.linkup.utils.WallpaperBuilder.applyAuroraBackground(bgImage);
                        });
                    });
                }
                bgImage.getChildren().clear();
                boolean tile = wall.tile() > 0;
                BackgroundRepeat repeat = tile ? BackgroundRepeat.REPEAT : BackgroundRepeat.NO_REPEAT;
                bgImage.setBackground(new Background(new BackgroundImage(wallpaperImage, repeat, repeat,
                        tile ? BackgroundPosition.DEFAULT : BackgroundPosition.CENTER,
                        tile ? new BackgroundSize(wall.tile(), BackgroundSize.AUTO, false, false, false, false)
                                : new BackgroundSize(1, 1, true, true, false, true))));
                if (wall.dim() > 0) {
                    Region dim = new Region();
                    dim.prefWidthProperty().bind(bgImage.widthProperty());
                    dim.prefHeightProperty().bind(bgImage.heightProperty());
                    dim.setStyle("-fx-background-color: " + tm.getPack().chatBackground() + ";");
                    dim.setOpacity(wall.dim());
                    bgImage.getChildren().add(dim);
                }
                applyWallpaperBlur(wall.blur());
                return;
            }
            System.out.println("[UI SYSTEM] Файл шпалер не знайдено (" + path + ") — повертаємо стандартний фон.");
        }
        wallpaperImagePath = null;
        wallpaperImage = null;
        edu.linkup.utils.WallpaperBuilder.applyAuroraBackground(bgImage);
    }

    /** Розмиття картинки без «прозорих» країв: фон трохи збільшується на радіус розмиття. */
    private void applyWallpaperBlur(double radius) {
        if (bgImage == null) return;
        if (radius <= 0 || wallpaperImage == null) {
            bgImage.setEffect(null);
            bgImage.setCache(false);
            bgImage.setScaleX(1);
            bgImage.setScaleY(1);
            return;
        }
        double r = Math.min(63, radius);
        if (!(bgImage.getEffect() instanceof javafx.scene.effect.GaussianBlur gb) || gb.getRadius() != r) {
            bgImage.setEffect(new javafx.scene.effect.GaussianBlur(r));
        }
        // Розмиті шпалери — готова текстура: на великому екрані розмиття не перераховується
        // щоразу, коли щось змінюється поверх фону (анімації, нові повідомлення)
        bgImage.setCache(true);
        bgImage.setCacheHint(CacheHint.QUALITY);
        double w = Math.max(1, bgImage.getWidth()), h = Math.max(1, bgImage.getHeight());
        double k = 1 + (2.2 * radius) / Math.min(w, h);
        bgImage.setScaleX(k);
        bgImage.setScaleY(k);
    }

    /** Лише фон (без перемальовування чату): для вибору шпалер і слайдера розмиття. */
    public void refreshWallpaper() {
        Platform.runLater(() -> {
            applyWallpaper();
        });
    }

    /** Швидке прев'ю розмиття під час руху слайдера (без запису налаштувань). */
    public void previewWallpaperBlur(double radius) {
        Platform.runLater(() -> applyWallpaperBlur(radius));
    }

    // примусове оновлення фону та кнопок (зміна теми/акценту)
    public void refreshBackground() {
        Platform.runLater(() -> {
            applyWallpaper();
            if (rootStack != null) {
                rootStack.applyCss();
                rootStack.layout();
            }
        });
    }

    /** Тема змінилась: фон + перемальовуємо бульбашки під нові кольори. */
    private void onThemeChangedRefresh() {
        refreshBackground();
        Platform.runLater(() -> {
            if (currentChatHead != null && messagesContainer != null) {
                List<edu.linkup.model.Message> orderedMessages = messagesContainer.getChildren().stream()
                        .filter(n -> n.getUserData() instanceof edu.linkup.model.Message)
                        .map(n -> (edu.linkup.model.Message) n.getUserData())
                        .collect(java.util.stream.Collectors.toList());

                if (!orderedMessages.isEmpty()) {
                    messagesContainer.getChildren().clear();

                    List<HBox> newRows = new ArrayList<>();
                    for (edu.linkup.model.Message msg : orderedMessages) {
                        newRows.add(buildMessageRow(msg, isMessageFromMe(msg)));
                    }
                    messagesContainer.getChildren().addAll(newRows);

                    Platform.runLater(() -> messagesScroll.setVvalue(1.0));
                }
            }
        });
    }

    // без обраного чату

    private final List<Animation> placeholderAnims = new ArrayList<>();

    private void setupPlaceholderAnimations() {
        if (placeholderContainer == null || !placeholderContainer.isVisible()) return;

        if (chatIdleAnimation != null) chatIdleAnimation.setActive(true);

        // Раніше кожен показ заглушки запускав НОВІ нескінченні анімації поверх старих
        for (Animation a : placeholderAnims) a.stop();
        placeholderAnims.clear();

        if (placeholderIcon != null) {
            TranslateTransition floatAnim = new TranslateTransition(Duration.seconds(3), placeholderIcon);
            floatAnim.setByY(-10);
            floatAnim.setAutoReverse(true);
            floatAnim.setCycleCount(Animation.INDEFINITE);
            floatAnim.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
            placeholderAnims.add(edu.linkup.utils.AnimGuard.bind(floatAnim, placeholderIcon, placeholderContainer));
            floatAnim.play();
        }

        if (placeholderGlow != null) {
            ScaleTransition pulse = new ScaleTransition(Duration.seconds(3), placeholderGlow);
            pulse.setFromX(1.0); pulse.setFromY(1.0);
            pulse.setToX(1.3); pulse.setToY(1.3);
            pulse.setAutoReverse(true);
            pulse.setCycleCount(Animation.INDEFINITE);
            placeholderAnims.add(edu.linkup.utils.AnimGuard.bind(pulse, placeholderGlow, placeholderContainer));
            pulse.play();

            FadeTransition fadeGlow = new FadeTransition(Duration.seconds(3), placeholderGlow);
            fadeGlow.setFromValue(0.4);
            fadeGlow.setToValue(0.8);
            fadeGlow.setAutoReverse(true);
            fadeGlow.setCycleCount(Animation.INDEFINITE);
            placeholderAnims.add(edu.linkup.utils.AnimGuard.bind(fadeGlow, placeholderGlow, placeholderContainer));
            fadeGlow.play();
        }

        startTypewriterEffect();
    }

    // фрази

    private void startTypewriterEffect() {
        if (typingLabel == null) return;

        if (typingTimeline != null) typingTimeline.stop();

        final int[] quoteIndex = {0};
        final int[] charIndex = {0};
        final boolean[] isDeleting = {false};

        final int PAUSE_TICKS = 60;

        typingTimeline = new Timeline(new KeyFrame(Duration.millis(80), e -> {
            String currentQuote = QUOTES[quoteIndex[0]];

            if (!isDeleting[0]) {
                if (charIndex[0] < currentQuote.length()) {
                    typingLabel.setText(currentQuote.substring(0, charIndex[0] + 1) + "|");
                    charIndex[0]++;
                } else {
                    if (charIndex[0] < currentQuote.length() + PAUSE_TICKS) {

                        int pauseTick = charIndex[0] - currentQuote.length();

                        if (pauseTick % 10 < 5) {
                            typingLabel.setText(currentQuote + "|");
                        } else {
                            typingLabel.setText(currentQuote);
                        }

                        charIndex[0]++;
                    } else {
                        isDeleting[0] = true;
                        charIndex[0] = currentQuote.length();
                    }
                }
            } else {
                if (charIndex[0] > 0) {
                    typingLabel.setText(currentQuote.substring(0, charIndex[0] - 1) + "|");
                    charIndex[0]--;
                } else {
                    isDeleting[0] = false;
                    quoteIndex[0] = (quoteIndex[0] + 1) % QUOTES.length;
                }
            }
        }));

        typingTimeline.setCycleCount(Animation.INDEFINITE);
        edu.linkup.utils.AnimGuard.bind(typingTimeline, typingLabel, placeholderContainer);
        typingTimeline.play();
    }

    // коли відкрив чат

    // ── Поява стрічки повідомлень без «стрибка» ──
    // Стрічка прозора, доки повідомлення не стануть унизу; потім одна коротка поява.
    // Так не видно ні порожнього кадру, ні верху історії, ні прокрутки вниз.
    private boolean messagesRevealPending;
    private PauseTransition messagesRevealFallback;
    private Animation messagesRevealAnim;

    private void beginMessagesReveal() {
        if (messagesScroll == null) return;
        if (messagesRevealAnim != null) messagesRevealAnim.stop();
        messagesRevealPending = true;
        messagesScroll.setOpacity(0.0);
        messagesScroll.setTranslateY(0.0);
        if (messagesRevealFallback == null) {
            // Кешу немає і сервер думає довго — показуємо, що є (скелет завантаження)
            messagesRevealFallback = new PauseTransition(Duration.millis(350));
            messagesRevealFallback.setOnFinished(e -> revealMessages());
        }
        messagesRevealFallback.playFromStart();
    }

    private void revealMessages() {
        if (!messagesRevealPending || messagesScroll == null) return;
        messagesRevealPending = false;
        if (messagesRevealFallback != null) messagesRevealFallback.stop();
        snapMessagesToBottom();
        messagesScroll.setTranslateY(6.0);
        FadeTransition fade = new FadeTransition(Duration.millis(170), messagesScroll);
        fade.setToValue(1.0);
        TranslateTransition slide = new TranslateTransition(Duration.millis(220), messagesScroll);
        slide.setToY(0.0);
        slide.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        messagesRevealAnim = new ParallelTransition(fade, slide);
        messagesRevealAnim.play();
    }

    /** Прокрутка в самий низ у цьому ж кадрі: спершу розмітка, потім позиція (без проміжного кадру зверху). */
    private void snapMessagesToBottom() {
        if (messagesScroll == null || messagesContainer == null) return;
        adjustingScroll = true;
        messagesScroll.applyCss();
        messagesScroll.layout();
        messagesContainer.layout();
        messagesScroll.setVvalue(1.0);
        messagesScroll.layout();
        adjustingScroll = false;
        followBottom = true;
    }

    /** Униз і втримати там, поки новий рядок (файл, фото) набирає остаточну висоту. */
    private void snapAndHoldBottom() {
        stickToBottomUntil = Math.max(stickToBottomUntil, System.currentTimeMillis() + 1000);
        snapMessagesToBottom();
    }

    private void playChatEntranceAnimation() {
        if (chatContainer == null || chatHeaderPanel == null || chatInputPanel == null) return;

        // 🔥 ВИЗНАЧАЄМО СТАН: Чи це найперше відкриття після запуску програми?
        boolean isFirstOpen = placeholderContainer != null && placeholderContainer.isVisible();

        javafx.application.Platform.runLater(() -> {

            // ======================================================================
            // 🏝️ СЦЕНАРІЙ А: НАЙПЕРШЕ ВІДКРИТТЯ ЧАТУ (Морфінг і розліт великого острова)
            // ======================================================================
            if (isFirstOpen) {
                double height = chatContainer.getHeight();
                if (height <= 0 && placeholderContainer != null) {
                    height = placeholderContainer.getHeight();
                }
                if (height <= 0) height = 650.0;
                double centerY = height / 2.0;

                // Склеюємо панелі в нульовій точці розколу
                chatHeaderPanel.setOpacity(0.0);
                chatHeaderPanel.setTranslateY(centerY - 32.0);

                chatInputPanel.setOpacity(0.0);
                chatInputPanel.setTranslateY(-centerY + 45.0);

                // Стрічку повідомлень показує revealMessages(), коли вона вже стоїть унизу

                // Миттєво гасимо велику стіну, щоб звільнити огляд для анімації
                if (placeholderContainer != null) {
                    placeholderContainer.setVisible(false);
                }
                chatContainer.setOpacity(1.0);
                chatContainer.setVisible(true);

                Interpolator fluidSpline = Interpolator.SPLINE(0.1, 0.9, 0.1, 1.0);

                TranslateTransition moveHeader = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, chatHeaderPanel);
                moveHeader.setToY(0.0); moveHeader.setInterpolator(fluidSpline);
                FadeTransition fadeHeader = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatHeaderPanel);
                fadeHeader.setToValue(1.0);

                TranslateTransition moveInput = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, chatInputPanel);
                moveInput.setToY(0.0); moveInput.setInterpolator(fluidSpline);
                FadeTransition fadeInput = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatInputPanel);
                fadeInput.setToValue(1.0);

                new ParallelTransition(fadeHeader, moveHeader, fadeInput, moveInput).play();

                // ======================================================================
                // 🔄 СЦЕНАРІЙ Б: ПЕРЕМИКАННЯ МІЖ ІСНУЮЧИМИ ЧАТАМИ (Premium Cross-Fade & Pop)
                // ======================================================================
            } else {
                // Панелі-обгортки (острови) стоять мертво на своїх місцях (setTranslateY(0))
                chatHeaderPanel.setTranslateY(0);
                chatInputPanel.setTranslateY(0);

                // 1. Стрічку повідомлень показує revealMessages(), коли вона вже стоїть унизу

                // 2. Анімуємо тексти всередині шапки чату, щоб нове ім'я та статус не перемикалися "грубо"
                if (chatHeaderName != null && chatHeaderStatus != null && chatHeaderAvatar != null) {
                    chatHeaderName.setOpacity(0.0);
                    chatHeaderStatus.setOpacity(0.0);
                    chatHeaderAvatar.setOpacity(0.2); // Старт з легкого силуету

                    // Слайд-ефект для імені (наплив збоку, як у Telegram)
                    chatHeaderName.setTranslateX(10.0);
                    TranslateTransition nameSlide = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, chatHeaderName);
                    nameSlide.setToX(0.0);

                    FadeTransition fn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatHeaderName); fn.setToValue(1.0);
                    FadeTransition fs = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatHeaderStatus); fs.setToValue(1.0);
                    FadeTransition fa = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatHeaderAvatar); fa.setToValue(1.0);

                    new ParallelTransition(nameSlide, fn, fs, fa).play();
                }
            }
        });
    }

    /**
     * 🔥 ЕФЕКТ СУВОЮ: Каскадне покрокове проявлення історії чату
     */
    private void playMessageCascadeAnimation(List<HBox> rows) {
        if (rows == null || rows.isEmpty()) return;

        // Для оптимізації та продуктивності анімуємо лише останні 12 видимих повідомлень на екрані
        int maxAnimateCount = Math.min(rows.size(), 12);
        int startAnimationIndex = rows.size() - maxAnimateCount;

        for (int i = 0; i < rows.size(); i++) {
            HBox row = rows.get(i);

            // Повідомлення, які вище екрану, показуємо миттєво без витрат процесора
            if (i < startAnimationIndex) {
                row.setOpacity(1.0);
                row.setTranslateY(0.0);
                continue;
            }

            // Готуємо повідомлення до каскаду (ховаємо та зміщуємо трохи вниз)
            row.setOpacity(0.0);
            row.setTranslateY(6.0);

            // Затримка через setDelay, а не через Timeline з одним KeyFrame: Timeline нульової тривалості
            // (перший рядок, затримка 0) не викликає обробник кадру — рядок назавжди лишався прозорим.
            double staggerDelay = (i - startAnimationIndex) * 20.0;

            FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, row);
            fade.setToValue(1.0);
            fade.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

            TranslateTransition slide = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, row);
            slide.setToY(0.0);
            slide.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

            ParallelTransition cascade = new ParallelTransition(fade, slide);
            cascade.setDelay(Duration.millis(staggerDelay));
            cascade.setOnFinished(e -> { row.setOpacity(1.0); row.setTranslateY(0.0); });
            cascade.play();
        }
    }

    @FXML
    protected void openAddContactDialog() {
        closeCreateMenu();
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/add-contact-view.fxml"));
            Parent root = loader.load();
            AddContactController controller = loader.getController();

            controller.setSetup(currentUser, (foundUser) -> {

                showSkeletonLoading();

                this.currentChatPartner = foundUser;

                chatHeaderName.setText(foundUser.getFullName());
                chatHeaderStatus.setText(tr("user_profile.status_offline", "Офлайн"));

                loadChatHistory();
            });

            Stage stage = new Stage();
            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);
            stage.initStyle(StageStyle.TRANSPARENT);
            stage.setScene(scene);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.initOwner(rootStack.getScene().getWindow());
            stage.showAndWait();

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /** Повідомлення з локального кешу: малюємо одразу внизу, без каскаду (сервер потім лише довантажує зміни). */
    private void renderCachedMessages(String chatId, List<edu.linkup.model.Message> cachedMessages) {
        if (currentChatHead == null || !currentChatHead.getChatId().equals(chatId)) return;
        if (cachedMessages == null || cachedMessages.isEmpty()) return;

        long currentVisibleRows = messagesContainer.getChildren().stream()
                .filter(n -> n.getStyleClass().contains("msg-row") && !edu.linkup.controller.chat.OutboxView.isQueued(n))
                .count();
        if (currentVisibleRows != 0) return;

        loadedMessagesMap.clear();
        int startIndex = Math.max(0, cachedMessages.size() - 30);
        List<edu.linkup.model.Message> limitedCache = cachedMessages.subList(startIndex, cachedMessages.size());
        for (edu.linkup.model.Message m : limitedCache) loadedMessagesMap.put(m.getId(), m);

        if (skeletonTimeline != null) skeletonTimeline.stop();
        messagesContainer.getChildren().removeIf(n -> n.getStyleClass().contains("msg-row")
                || n.getStyleClass().contains("skeleton-row"));

        List<HBox> rows = new ArrayList<>();
        for (edu.linkup.model.Message msg : limitedCache) rows.add(buildMessageRow(msg, isMessageFromMe(msg)));
        messagesContainer.getChildren().addAll(rows);
        displayedMessageCount = cachedMessages.size();
        outboxView().showQueued(chatId);

        if (messagesRevealPending) revealMessages();   // одразу внизу, одна коротка поява
        else snapMessagesToBottom();
    }

    // історія чату з лімітом порції в 30 повідомлень
    private void loadChatHistory() {
        if (currentChatHead == null) return;

        String chatId = currentChatHead.getChatId();

        final boolean knownBotChat = isBotChat(currentChatHead) || chatsWithBots.contains(chatId);
        // 1. ЗАВАНТАЖЕННЯ З КЕШУ: звичайні чати — одразу, в цьому ж кадрі (без порожнього кадру)
        if (!knownBotChat) renderCachedMessages(chatId, loadLocalMessagesCache(chatId));
        new Thread(() -> {
            // Кнопки ботів — до першого малювання, щоб повідомлення не «підстрибували», коли вони з'являться
            if (knownBotChat) {
                edu.linkup.utils.BotKeyboards.Result kr = edu.linkup.utils.BotKeyboards.fetch(chatId, null, null);
                if (kr.now() != null && chatId.equals(botKbChatId) && botKbSince == null) botKbSince = kr.now();
                List<edu.linkup.model.Message> cachedMessages = loadLocalMessagesCache(chatId);
                Platform.runLater(() -> renderCachedMessages(chatId, cachedMessages));
            }

            List<User> participants = supabaseService.getChatParticipants(chatId);
            Platform.runLater(() -> {
                // Перевіряємо, чи юзер ще не перемкнувся на інший чат
                if (currentChatHead == null || !currentChatHead.getChatId().equals(chatId)) return;

                currentChatParticipants.clear();

                // 🔥 ФІКС ДУБЛІКАТІВ: Створюємо набір для відстеження унікальних ID
                java.util.Set<String> uniqueIds = new java.util.HashSet<>();

                if (participants != null) {
                    for (User u : participants) {
                        // Додаємо всіх, крім себе (щоб не тегати самого себе)
                        if (u.getId() != null && !u.getId().equals(currentUser.getId())) {

                            // 🔥 Додаємо в список лише якщо такого ID ще немає
                            if (!uniqueIds.contains(u.getId())) {
                                currentChatParticipants.add(u);
                                uniqueIds.add(u.getId());
                            }

                        }
                    }
                }
                // Хто з учасників бот — для меню команд «/»
                if (!currentChatHead.isSecret() && !uniqueIds.isEmpty()) {
                    if (!"private".equals(currentChatHead.getType())) edu.linkup.utils.BotCommands.invalidateBots(uniqueIds);
                    edu.linkup.utils.BotCommands.lookupAsync(uniqueIds, () -> {
                        if (currentChatHead != null && currentChatHead.getChatId().equals(chatId)) { updateBotMenuButton(); rescanBotKeyboards(); }
                    });
                }
            });

            // 2. ЗАВАНТАЖЕННЯ З СЕРВЕРА SUPABASE
            final java.time.LocalDateTime requestedAt = java.time.LocalDateTime.now();
            List<edu.linkup.model.Message> serverMessages = supabaseService.getMessagesByChatId(chatId);

            Platform.runLater(() -> {
                if (currentChatHead == null || !currentChatHead.getChatId().equals(chatId)) return;

                if (serverMessages == null || serverMessages.isEmpty()) {
                    if (serverMessages != null) {
                        // Сервер каже «порожньо» — це правда, а не кеш: прибираємо намальоване з кешу і чистимо кеш
                        messagesContainer.getChildren().removeIf(n -> n.getStyleClass().contains("msg-row"));
                        loadedMessagesMap.clear();
                        displayedMessageCount = 0;
                        saveLocalMessagesCache(chatId, new ArrayList<>());
                    }
                    boolean queued = outboxView().showQueued(chatId);
                    revealMessages();
                    if (!queued && loadedMessagesMap.isEmpty()) showEmptyChatPlaceholder();
                    startMessagePoller(); // Обов'язково запускаємо поллер!
                    return; // Зупиняємо метод, щоб він не намагався малювати пусті списки
                }

                if (serverMessages != null && !serverMessages.isEmpty()) {
                    saveLocalMessagesCache(chatId, serverMessages);
                }
                preparePendingMentions(serverMessages);

                long currentVisibleRows = messagesContainer.getChildren().stream()
                        .filter(n -> n.getStyleClass().contains("msg-row") && !edu.linkup.controller.chat.OutboxView.isQueued(n))
                        .count();

                if (serverMessages == null) {
                    startMessagePoller();
                    if (loadedMessagesMap.isEmpty()) {
                        Alerts.showModal(
                                rootStack,
                                tr("net.problem_title", "Проблема з мережею"),
                                tr("net.history_error", "Не вдалося завантажити історію повідомлень. Перевірте з'єднання."),
                                Alerts.AlertType.WARNING
                        );
                    }
                    return;
                }

                // 🔥 ГОЛОВНА ОПТИМІЗАЦІЯ: Навіть якщо в базі 10 000 повідомлень,
                // ми беремо для рендерингу та Diff-порівняння СУВОРУ СВІЖУ ПОРЦІЮ з останніх 30!
                int startIndex = Math.max(0, serverMessages.size() - 30);
                List<edu.linkup.model.Message> limitedServer = serverMessages.subList(startIndex, serverMessages.size());

                // ----------------------------------------------------------------------
                // ВАРІАНТ А: Чисте завантаження сервера (якщо локального кешу не було)
                // ----------------------------------------------------------------------
                if (currentVisibleRows == 0) {
                    loadedMessagesMap.clear();
                    for (edu.linkup.model.Message m : limitedServer) {
                        loadedMessagesMap.put(m.getId(), m);
                    }

                    // Зупиняємо "дихання"
                    if (skeletonTimeline != null) {
                        skeletonTimeline.stop();
                    }

                    // Якщо це перше завантаження (не підвантаження скролом вгору),
                    // Якщо реальних повідомлень ще немає на екрані, значить там зараз висить скелет — чистимо його!
                    if (displayedMessageCount == 0) {
                        messagesContainer.getChildren().clear();
                    }

                    messagesContainer.getChildren().removeIf(n -> n.getStyleClass().contains("msg-row"));

                    List<HBox> rows = new ArrayList<>();
                    for (edu.linkup.model.Message msg : limitedServer) {
                        rows.add(buildMessageRow(msg, isMessageFromMe(msg)));
                    }
                    messagesContainer.getChildren().addAll(rows);
                    displayedMessageCount = serverMessages.size();
                    outboxView().showQueued(chatId);

                    // Чат завжди відкривається на останньому повідомленні — у цьому ж кадрі
                    startMessagePoller();
                    if (messagesRevealPending) {
                        revealMessages();
                    } else {
                        snapMessagesToBottom();
                        playMessageCascadeAnimation(rows);
                    }

                    // ----------------------------------------------------------------------
                    // ВАРІАНТ Б: Розумне Diff-оновлення (Безшовне злиття кешу та сервера)
                    // ----------------------------------------------------------------------
                } else {
                    boolean addedNew = false;

                    // ==========================================================
                    // 🔥 ФІКС 4: АЛГОРИТМ "Знищення привидів" (Синхронізація видалень)
                    // ==========================================================
                    // Збираємо всі ID повідомлень, які зараз є на сервері
                    java.util.List<String> serverIds = limitedServer.stream()
                            .map(edu.linkup.model.Message::getId)
                            .collect(java.util.stream.Collectors.toList());

                    java.util.List<String> idsToKill = new ArrayList<>();

                    // Шукаємо повідомлення, які є локально, але зникли з сервера
                    for (String localId : loadedMessagesMap.keySet()) {
                        // Надіслане вже після запиту історії у відповідь не потрапило — це не видалене
                        java.time.LocalDateTime at = loadedMessagesMap.get(localId).getTimestamp();
                        if (at != null && at.isAfter(requestedAt)) continue;
                        if (!serverIds.contains(localId)) {
                            idsToKill.add(localId);
                        }
                    }

                    // Знищуємо їх з екрану та пам'яті
                    for (String id : idsToKill) {
                        loadedMessagesMap.remove(id);
                        messagesContainer.getChildren().removeIf(n ->
                                n.getUserData() instanceof edu.linkup.model.Message &&
                                        ((edu.linkup.model.Message) n.getUserData()).getId().equals(id)
                        );
                    }
                    // ==========================================================

                    // Далі йде твій старий код перевірки нових/відредагованих...
                    for (edu.linkup.model.Message serverMsg : limitedServer) {
                        if (loadedMessagesMap.containsKey(serverMsg.getId())) {
                            edu.linkup.model.Message localMsg = loadedMessagesMap.get(serverMsg.getId());

                            // Будь-яка зміна тексту в базі (бот може редагувати те саме повідомлення багато разів)
                            if (!java.util.Objects.equals(serverMsg.getContent(), localMsg.getContent())
                                    || serverMsg.isEdited() != localMsg.isEdited()) {
                                localMsg.setContent(serverMsg.getContent());
                                localMsg.setEdited(serverMsg.isEdited());
                                updateMessageNodeTextOnScreen(serverMsg);
                            }
                        } else {
                            loadedMessagesMap.put(serverMsg.getId(), serverMsg);
                            insertMessageInChronologicalOrder(serverMsg, false);
                            addedNew = true;
                        }
                    }

                    // Реакції в кеші можуть бути застарілі — беремо серверні
                    for (edu.linkup.model.Message serverMsg : limitedServer) syncReactionsFromServer(serverMsg);

                    trimContainerToLimit(100);

                    // Синхронізуємо лічильник з реальною кількістю повідомлень на сервері!
                    displayedMessageCount = serverMessages.size();
                    outboxView().showQueued(chatId);
                    // Чат відкрився з кешу — живі оновлення (нові повідомлення, реакції) теж потрібні
                    startMessagePoller();

                    if (addedNew) {
                        scrollToBottomOrPosition(null);
                    }
                }
            });
        }).start();
    }

    // Допоміжний метод для утримання суворого ліміту повідомлень у графічній сітці
    private void trimContainerToLimit(int limit) {
        if (messagesContainer == null) return;

        // Збираємо всі видимі рядки повідомлень
        java.util.List<Node> msgRows = messagesContainer.getChildren().stream()
                .filter(n -> n.getStyleClass().contains("msg-row"))
                .collect(java.util.stream.Collectors.toList());

        // Якщо їх кількість перевищила ліміт (30)
        if (msgRows.size() > limit) {
            int toRemoveCount = msgRows.size() - limit;

            // Видаляємо найстаріші елементи зверху
            for (int i = 0; i < toRemoveCount; i++) {
                messagesContainer.getChildren().remove(msgRows.get(i));
            }
        }
    }

    /** Скільки останніх повідомлень чату тримаємо в локальному кеші. */
    private static final int CHAT_CACHE_SIZE = 50;

    private void saveLocalMessagesCache(String chatId, List<edu.linkup.model.Message> messages) {
        if (chatId == null || messages == null) return;
        // Секретні чати: розшифрований текст ніколи не потрапляє на диск
        if (edu.linkup.utils.SecretVault.isSecret(chatId)) {
            edu.linkup.utils.LocalCache.remove("chat-" + chatId);
            return;
        }
        // Лише повідомлення цього чату (запобіжник: чуже в кеші показалося б у цьому чаті)
        List<edu.linkup.model.Message> own = new ArrayList<>();
        for (edu.linkup.model.Message m : messages) if (belongsTo(m, chatId)) own.add(m);
        int startIndex = Math.max(0, own.size() - CHAT_CACHE_SIZE);
        edu.linkup.utils.LocalCache.write("chat-" + chatId, new ArrayList<>(own.subList(startIndex, own.size())));
    }

    private List<edu.linkup.model.Message> loadLocalMessagesCache(String chatId) {
        if (chatId == null || edu.linkup.utils.SecretVault.isSecret(chatId)) return null;
        List<edu.linkup.model.Message> cached = edu.linkup.utils.LocalCache.read("chat-" + chatId);
        if (cached == null) return null;
        // Кеш, зіпсований старою версією (там могли бути повідомлення іншого чату), — відсіюємо
        List<edu.linkup.model.Message> own = new ArrayList<>();
        for (Object o : cached) if (o instanceof edu.linkup.model.Message m && belongsTo(m, chatId)) own.add(m);
        return own;
    }

    /** Повідомлення з цього чату (без chat_id — довіряємо: старі кеші його могли не мати). */
    private static boolean belongsTo(edu.linkup.model.Message m, String chatId) {
        return m != null && (m.getChatId() == null || m.getChatId().isBlank() || m.getChatId().equals(chatId));
    }

    /** Поточний вміст відкритого чату — у кеш (щоб наступне відкриття одразу показало й нові повідомлення). */
    private void saveOpenChatToCache() {
        if (currentChatHead == null || currentChatHead.isSecret() || loadedMessagesMap.isEmpty()) return;
        List<edu.linkup.model.Message> list = new ArrayList<>(loadedMessagesMap.values());
        list.sort(java.util.Comparator.comparing(m -> m.getTimestamp() == null ? java.time.LocalDateTime.MIN : m.getTimestamp()));
        saveLocalMessagesCache(currentChatHead.getChatId(), list);
    }

    // Точкове оновлення тексту відредагованого повідомлення прямо на екрані
    private void updateMessageNodeTextOnScreen(Message serverMsg) {
        for (Node node : messagesContainer.getChildren()) {
            if (node.getUserData() instanceof Message) {
                Message m = (Message) node.getUserData();

                if (m.getId().equals(serverMsg.getId())) {
                    // Знайшли потрібний рядок повідомлення на екрані. Шукаємо всередині нього мітку тексту
                    // Текст з ~тегами/посиланнями (або щойно став таким) — просто перебудовуємо рядок
                    Node txtNode = node.lookup(".message-text");
                    if (!(txtNode instanceof Label txtLabel) || edu.linkup.utils.Mentions.hasRich(serverMsg.getContent())) {
                        int idx = messagesContainer.getChildren().indexOf(node);
                        if (idx != -1) messagesContainer.getChildren().set(idx, buildMessageRow(serverMsg, isMessageFromMe(serverMsg)));
                        break;
                    }
                    if (messagesContainer != null) {
                        for (Node msgNode : node.lookupAll(".message-text")) {
                            if (msgNode instanceof TextArea ta) {
                                boolean isSent = false;
                                Parent p = ta.getParent();
                                while (p != null) {
                                    if (p.getStyleClass().contains("msg-bubble-sent")) { isSent = true; break; }
                                    p = p.getParent();
                                }
                                String color = isSent ? "white" : "-fx-text-primary";
                                ta.setStyle(
                                        "-fx-font-size: 14px; -fx-font-family: 'Segoe UI', Helvetica, Arial, sans-serif; " +
                                                "-fx-text-fill: " + color + "; -fx-text-inner-color: " + color + ";"
                                );
                            }
                        }
                    }

                    String oldText = txtLabel.getText();
                    String newText = serverMsg.getContent();

                    // Створюємо кастомний покроковий таймлайн (20 мілісекунд на один крок зміни символу)
                    final int[] phase = {0}; // 0 = стирання (backspace), 1 = написання (typing)
                    final int[] charIndex = {oldText.length()};

                    Timeline pencilAnimation = new Timeline();
                    KeyFrame frame = new KeyFrame(Duration.millis(18), event -> {
                        // ФАЗА 1: Олівець стирає старе повідомлення
                        if (phase[0] == 0) {
                            if (charIndex[0] > 0) {
                                charIndex[0]--;
                                txtLabel.setText(oldText.substring(0, charIndex[0]));
                            } else {
                                // Текст повністю стерто, перемикаємо на фазу написання нового
                                phase[0] = 1;
                                charIndex[0] = 0;
                            }
                        }
                        // ФАЗА 2: Олівець пише нове повідомлення
                        else {
                            if (charIndex[0] < newText.length()) {
                                charIndex[0]++;
                                txtLabel.setText(newText.substring(0, charIndex[0]));
                            } else {
                                // Анімація повністю закінчена!
                                pencilAnimation.stop();

                                // Замінюємо рядок на фінальний варіант з підключеним оновленим msg (щоб промалювався олівець біля часу)
                                int index = messagesContainer.getChildren().indexOf(node);
                                if (index != -1) {
                                    HBox updatedRow = buildMessageRow(serverMsg, isMessageFromMe(serverMsg));
                                    messagesContainer.getChildren().set(index, updatedRow);
                                }
                            }
                        }
                    });

                    pencilAnimation.getKeyFrames().add(frame);
                    pencilAnimation.setCycleCount(Animation.INDEFINITE);
                    pencilAnimation.play();
                    break;
                }
            }
        }
    }

    // Хронологічне вставлення нового повідомлення в правильне місце списку
    private void insertMessageInChronologicalOrder(Message newMsg, boolean animate) {
        boolean fromMe = isMessageFromMe(newMsg);
        // 🔥 ФІКС: передаємо параметр 'animate' всередину побудови бульбашки
        HBox newRow = addMessageBubbleInternal(newMsg.getContent(), fromMe, true, newMsg.isRead(), animate, newMsg);

        int insertIndex = -1;

        // Шукаємо місце за часом створення
        for (int i = 0; i < messagesContainer.getChildren().size(); i++) {
            Node node = messagesContainer.getChildren().get(i);
            if (node.getStyleClass().contains("msg-row") && node.getUserData() instanceof Message) {
                Message existingMsg = (Message) node.getUserData();
                if (newMsg.getTimestamp().isBefore(existingMsg.getTimestamp())) {
                    insertIndex = i;
                    break;
                }
            }
        }

        // Без SPEED-кешу всього контейнера: він на мить перетворював увесь чат на картинку («смикання» й розмиття
        // при кожному новому повідомленні). Анімується лише новий рядок.

        if (insertIndex == -1) {
            if (typingBubbleNode != null && messagesContainer.getChildren().contains(typingBubbleNode)) {
                int typingIndex = messagesContainer.getChildren().indexOf(typingBubbleNode);
                messagesContainer.getChildren().add(typingIndex, newRow);
            } else {
                // Ще не надіслані тримаємо в самому низу
                int at = messagesContainer.getChildren().size();
                while (at > 0 && edu.linkup.controller.chat.OutboxView.isQueued(messagesContainer.getChildren().get(at - 1))) at--;
                messagesContainer.getChildren().add(at, newRow);
            }

            // Скролимо вниз миттєво лише за потреби
            if (animate) {
                scrollToBottom();
            }
        } else {
            messagesContainer.getChildren().add(insertIndex, newRow);
        }

    }

    // рендер батчів з паузою
    private void renderMessagesBatched(
            List<edu.linkup.model.Message> messages,
            String chatId,
            Runnable onComplete) {

        // Великі порції: менше проміжних «доростань» списку (кожна давала стрибок прокрутки при відкритті чату)
        final int BATCH_SIZE = 40;
        final int ANIMATED_TAIL = 6;   // анімуємо лише кілька останніх повідомлень, решта — одразу
        final int[] index = {0};

        // щоб була анімка!
        PauseTransition batchTimer = new PauseTransition(Duration.millis(16));

        batchTimer.setOnFinished(e -> {
            if (currentChatHead == null ||
                    !currentChatHead.getChatId().equals(chatId)) return;

            int end = Math.min(index[0] + BATCH_SIZE, messages.size());
            boolean isLastBatch = (end == messages.size());

            for (int i = index[0]; i < end; i++) {
                edu.linkup.model.Message msg = messages.get(i);
                HBox row = buildMessageRow(msg, isMessageFromMe(msg));

                if (isLastBatch && i >= messages.size() - ANIMATED_TAIL) {
                    // Без масштабу: масштабування тексту під час анімації дає «мерехтіння» гліфів
                    row.setOpacity(0);
                    row.setTranslateY(6);
                    messagesContainer.getChildren().add(row);

                    long delay = (i - (messages.size() - ANIMATED_TAIL)) * 20L;

                    FadeTransition fade = new FadeTransition(edu.linkup.utils.Motion.T_BASE, row);
                    fade.setFromValue(0);
                    fade.setToValue(1);
                    fade.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

                    TranslateTransition slide = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, row);
                    slide.setFromY(6);
                    slide.setToY(0);
                    slide.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

                    ParallelTransition entrance = new ParallelTransition(fade, slide);
                    entrance.setDelay(Duration.millis(delay));
                    entrance.setOnFinished(ev -> {
                        row.setTranslateY(0);
                        row.setScaleX(1.0);
                        row.setScaleY(1.0);
                    });

                    entrance.play();

                } else {
                    // старі повідомлення — миттєво, без анімації
                    row.setOpacity(1);
                    row.setTranslateY(0);
                    row.setScaleX(1.0);
                    row.setScaleY(1.0);
                    messagesContainer.getChildren().add(row);
                }
            }

            index[0] = end;

            if (!isLastBatch) {
                batchTimer.playFromStart();
            } else {
                onComplete.run();
            }
        });

        batchTimer.play();
    }

    @FXML
    protected void openCreateGroupDialog() {
        openCreateChat(CreateChatController.Mode.GROUP, null, null);
    }

    /** Старий обробник (FXML/меню) — тепер відкриває нове вікно створення каналу. */
    @FXML
    private void onOpenCreateChannelModal() {
        openCreateChannelDialog();
    }

    // відкриття чату
    private void openChat(edu.linkup.model.ChatHead chat, HBox itemNode) {
        openingRow = itemNode;
        // Після того, як колонка чату готова (playChatEntranceAnimation показує її так само — наступним кроком)
        Platform.runLater(() -> Platform.runLater(() -> {
            if (currentChatHead != chat || !chatContainer.isVisible()) return;
            chatOnScreen = true;
            applyColumns();
        }));
        saveOpenChatToCache();
        if (searchExpanded) {
            // чат відкрито з пошуку — повертаємо звичайний сайдбар
            Platform.runLater(this::exitSearch);
        }
        if (this.currentChatHead != null && messagesContainer != null && !messagesContainer.getChildren().isEmpty()) {
            List<Node> nodes = messagesContainer.getChildren();
            // Беремо останнє завантажене повідомлення як точку відліку
            Node lastNode = nodes.get(nodes.size() - 1);
            if (lastNode instanceof HBox && lastNode.getUserData() instanceof edu.linkup.model.Message) {
                edu.linkup.model.Message lastMsg = (edu.linkup.model.Message) lastNode.getUserData();
                saveChatPositionSecurely(this.currentChatHead.getChatId(), lastMsg.getId());
            }
        }

        currentHistoryOffset = 30;
        isLoadingMoreHistory = false;
        stickToBottomUntil = System.currentTimeMillis() + 2500;
        keepPolling = false;
        currentPollingSession++;
        if (typingTimeline != null) typingTimeline.pause();

        if (voiceRec != null) cancelVoiceRecording();
        if (outboxView != null) outboxView.onChatChanged();
        this.currentChatHead = chat;
        // Повідомлення попереднього чату — геть (раніше лишались, якщо новий чат порожній, і при наступному
        // перемиканні saveOpenChatToCache записував їх у кеш ЦЬОГО чату: чуже повідомлення в «Моїх нотатках»)
        loadedMessagesMap.clear();
        leaveSecretMode(chat.isSecret());
        updateMicVisibility();

        if ("private".equals(chat.getType())) {
            this.currentChatPartner = new User();
            this.currentChatPartner.setId(chat.getPartnerId());
            this.currentChatPartner.setEmail(chat.getPartnerEmail());
            this.currentChatPartner.setFirstName(chat.getName());
        } else {
            this.currentChatPartner = null;
        }

        disposeAudioPlayers();
        messagesContainer.getChildren().clear();

        // 🔥 МАГІЧНА РОЗПІРКА: Пружина, яка механічно притискає повідомлення до низу!
        javafx.scene.layout.Region topSpacer = new javafx.scene.layout.Region();
        javafx.scene.layout.VBox.setVgrow(topSpacer, javafx.scene.layout.Priority.ALWAYS);
        topSpacer.setId("chat-top-spacer");
        messagesContainer.getChildren().add(topSpacer);

        displayedMessageCount = 0;

        new Thread(() -> {
            if (chat.getChatId() != null && currentUser != null) {
                supabaseService.markMessagesAsRead(chat.getChatId(), currentUser.getId());
            }
        }).start();

        if (chatContainer != null) chatContainer.setVisible(true);
        if (chatInputPanel != null) {
            chatInputPanel.setVisible(true);
            chatInputPanel.setManaged(true);
        }

        if (placeholderContainer != null && placeholderContainer.isVisible()) {
            stopPlaceholderAnimations();

            // Фон уже намальовано applyWallpaper() (аврора, колір або власні шпалери) — лише показуємо його
            if (bgImage != null) {
                bgImage.setVisible(true);
                bgImage.setOpacity(1.0);
            }

            // 3. Тепер ЗАВЖДИ плавно ховаємо themeOverlay,
            // щоб показати те, що ми підготували на bgImage!
            if (themeOverlay != null && themeOverlay.getOpacity() > 0) {
                javafx.animation.FadeTransition fadeOverlay = new javafx.animation.FadeTransition(
                        edu.linkup.utils.Motion.T_MEDIUM, themeOverlay
                );
                fadeOverlay.setFromValue(1.0);
                fadeOverlay.setToValue(0.0);

                fadeOverlay.setOnFinished(e -> {
                    themeOverlay.setVisible(false); // Вимикаємо шар, щоб пропускав кліки
                });

                fadeOverlay.play();
            }
        }

        for (Node node : chatListContainer.getChildren()) {
            if (node instanceof HBox) node.getStyleClass().remove("active-chat-item");
        }
        if (itemNode != null) {
            itemNode.getStyleClass().add("active-chat-item");
        }

        if (chatHeaderName != null) {
            chatHeaderName.setText(chat.getName());
        }
        updateCallButtons(chat);

        if (chatHeaderAvatar != null) applyChatAvatar(chatHeaderAvatar, chat);

        // Відкрили — лічильник непрочитаних зникає; згадки — у кнопку «~» в чаті
        openedChatMentions = chat.getUnreadMentions();
        pendingMentionIds.clear();
        updateMentionJumpButton();
        chat.setUnreadMentions(0);
        chat.setUnreadCount(0);
        if (chat.isMarkedUnread()) {
            chat.setMarkedUnread(false);
            new Thread(() -> supabaseService.markUnread(chat.getChatId(), false), "mark-read").start();
        }
        if (itemNode != null) {
            Node mb = itemNode.lookup("#mention-badge");
            if (mb != null) { mb.setVisible(false); mb.setManaged(false); }
            Node badge = itemNode.lookup("#unread-badge");
            if (badge != null && badge.isVisible()) {
                ScaleTransition out = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, badge);
                out.setToX(0); out.setToY(0);
                out.setOnFinished(e -> { badge.setVisible(false); badge.setManaged(false); badge.setScaleX(1); badge.setScaleY(1); });
                out.play();
            }
        }

        // ─── 1. СКИДАННЯ СТАНУ ПАНЕЛІ ВВЕДЕННЯ ДО ДЕФОЛТУ (Для нормальних чатів) ───
        inputField.setDisable(false);
        inputField.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-focus-color: transparent; -fx-faint-focus-color: transparent;");
        inputField.setPromptText(edu.linkup.utils.LanguageManager.getInstance().getString("main.input_prompt"));

        if (attachBtn != null) {
            attachBtn.setVisible(true);
            attachBtn.setManaged(true);
            attachBtn.setDisable(false);
        }

        // Відновлюємо видимість усіх елементів всередині капсули
        if (inputField.getParent() instanceof HBox) {
            HBox capsule = (HBox) inputField.getParent();
            for (Node child : capsule.getChildren()) {
                if (child != inputField) {
                    if (child.getStyleClass().contains("send-button")) {
                        child.setVisible(true);
                        child.setManaged(true);
                        child.setScaleX(1);
                        child.setScaleY(1);
                    } else {
                        child.setVisible(true);  // Показуємо смайлик
                        child.setManaged(true);
                    }
                }
            }
        }
        // ─────────────────────────────────────────────────────────────────────────
        updateMicVisibility();
        polledSeenIds.clear();
        if (chatHeaderName != null) chatHeaderName.setGraphic(null);
        botKbChatId = chat.getChatId();
        botKbSince = null;
        botKbPending.clear();
        if (botCmdPopup != null) botCmdPopup.hide();
        updateBotMenuButton();

        applyChannelInputMode(chat);

        if (chatHeaderStatus != null) {
            if (chat.isSecret()) {
                chatHeaderStatus.getStyleClass().removeAll("status-online", "status-offline");
                chatHeaderStatus.setText(secretStatusText(chat));
            } else if (chat.isNotes()) {
                chatHeaderStatus.getStyleClass().removeAll("status-online", "status-offline");
                chatHeaderStatus.setText(tr("notes.subtitle", "Бачите лише ви · натисніть, щоб переглянути нагадування"));
            } else if (chat.isGroup() || chat.isChannel()) {
                refreshChatHeaderStatus(chat);
            } else {
                chatHeaderStatus.setText(tr("common.checking", "Перевірка…"));
                final String targetEmail = chat.getPartnerEmail();
                final String partnerId = chat.getPartnerId();
                final String myId = currentUser.getId();

                new Thread(() -> {
                    if (partnerId != null) {
                        edu.linkup.utils.BotCommands.invalidateBots(List.of(partnerId));   // свіжі команди при кожному відкритті
                        edu.linkup.utils.BotCommands.fetch(List.of(partnerId));
                        if (edu.linkup.utils.BotCommands.cached(partnerId) != null) {
                            Platform.runLater(() -> {
                                if (currentChatHead == null || !currentChatHead.getChatId().equals(chat.getChatId())) return;
                                applyBotHeader();
                                updateBotMenuButton();
                                rescanBotKeyboards();
                                Node empty = messagesContainer.lookup("#" + edu.linkup.controller.chat.EmptyChatView.NODE_ID);
                                if (empty != null) showEmptyChatPlaceholder();
                            });
                            return;
                        }
                    }
                    if (targetEmail == null || partnerId == null || myId == null) return;
                    if (currentChatHead == null || !currentChatHead.getChatId().equals(chat.getChatId())) return;

                    boolean online = supabaseService.isUserOnline(targetEmail);
                    boolean isMeBlocked = supabaseService.isBlockedBy(myId, partnerId);

                    Platform.runLater(() -> {
                        if (currentChatHead == null || !currentChatHead.getChatId().equals(chat.getChatId())) return;

                        chatHeaderStatus.getStyleClass().removeAll("status-online", "status-offline");
                        if (online) {
                            chatHeaderStatus.setText(tr("user_profile.status_online", "Онлайн"));
                            chatHeaderStatus.getStyleClass().add("status-online");
                        } else {
                            chatHeaderStatus.setText(tr("user_profile.status_offline", "Офлайн"));
                            chatHeaderStatus.getStyleClass().add("status-offline");
                        }

                        // 🔥 ОБРОБКА БЛОКУВАННЯ В UI
                        if (isMeBlocked) {
                            // Спочатку очищуємо режими відповіді або редагування, якщо вони висіли
                            editingMessage = null;
                            replyingToMessage = null;
                            if (replyPreviewPane != null) { replyPreviewPane.setVisible(false); replyPreviewPane.setManaged(false); replyPreviewPane.getChildren().clear(); }
                            if (editPreviewPane != null) { editPreviewPane.setVisible(false); editPreviewPane.setManaged(false); editPreviewPane.getChildren().clear(); }

                            // Блокуємо поле введення
                            inputField.setDisable(true);
                            inputField.clear();
                            inputField.setPromptText(tr("chat.blocked_by_partner", "Користувач заблокував вас. Надсилання повідомлень обмежено."));

                            // 🔥 ХАК СТИЛІВ: Заокруглюємо рамку та фон, щоб вони ідеально лягли у форму капсули
                            inputField.setStyle(
                                    "-fx-border-color: -fx-danger; " +
                                            "-fx-background-color: -lu-danger-soft; " +
                                            "-fx-prompt-text-fill: -fx-danger; " +
                                            "-fx-opacity: 1.0; " +
                                            "-fx-border-radius: 12; " +
                                            "-fx-background-radius: 12;"
                            );

                            // Повністю ховаємо ліву кнопку скріпки (файли)
                            if (attachBtn != null) {
                                attachBtn.setVisible(false);
                                attachBtn.setManaged(false);
                            }

                            // 🔥 ДИНАМІЧНИЙ NUKE: Ховаємо абсолютно всі інші іконки (смайлики, стрілочки)
                            if (inputField.getParent() instanceof HBox) {
                                HBox capsule = (HBox) inputField.getParent();
                                for (Node child : capsule.getChildren()) {
                                    if (child != inputField) {
                                        child.setVisible(false);
                                        child.setManaged(false); // Поле розтягнеться на 100% ширини капсули
                                    }
                                }
                            }

                            closeStickerPicker();
                        }
                    });
                }).start();
            }
        }

        // Клік по шапці (аватар / ім'я) — скляна картка співрозмовника або групи
        bindChatHeaderPeek(chat);
        if (chat.isNotes()) bindNotesHeader();
        if (chat.isSecret()) bindSecretHeader();
        updateHeaderStreak();
        refreshScheduled();

        messagesScroll.setVisible(true);
        inputField.requestFocus();

        beginMessagesReveal();
        playChatEntranceAnimation();
        if (chat.isSecret()) enterSecretChat(chat);
        else loadChatHistory();
    }

    private boolean isMessageFromMe(edu.linkup.model.Message msg) {
        if (currentUser == null) return false;

        String myId = currentUser.getId();
        String msgId = msg.getSenderId();

        if (myId != null && msgId != null) {
            if (myId.equals(msgId)) return true;
        }

        String myEmail = currentUser.getEmail();
        String msgEmail = msg.getSenderEmail();

        if (myEmail != null && msgEmail != null) {
            return myEmail.equalsIgnoreCase(msgEmail);
        }

        return false;
    }

    private void stopPlaceholderAnimations() {
        if (placeholderFloatAnim != null) placeholderFloatAnim.pause();
        if (placeholderPulseAnim != null) placeholderPulseAnim.pause();
        if (placeholderFadeAnim != null) placeholderFadeAnim.pause();
        if (typingTimeline != null) typingTimeline.pause();
    }

    /** Вікна з модулів чату: картка поверх головного вікна і спливне повідомлення. */
    private final edu.linkup.controller.chat.Sheets.Host sheets = new edu.linkup.controller.chat.Sheets.Host() {
        @Override public Runnable sheet(VBox body, double width) { return showGlassSheet(body, width); }
        @Override public void toast(String text) { showToast(text); }
    };

    private void showReportDialog(String chatId, String messageId) {
        edu.linkup.controller.chat.ReportSheet.message(sheets, chatId, messageId);
    }

    // =========================================================================
// 🔥 ПЕРЕПИСАНІ ОПТИМІЗОВАНІ МЕТОДИ ДЛЯ КАРТКИ ПРОФІЛЮ
// =========================================================================

    public void openAddContactDialogWithUser(User user) {
        if (user == null || currentUser == null) return;

        // Вмикаємо скелетон, щоб плавно завантажити кімнату чату
        showSkeletonLoading();

        new Thread(() -> {
            // Перевіряємо або створюємо кімнату чату на сервері
            String chatId = supabaseService.createPrivateChatIfNotExists(currentUser.getId(), user.getId());

            Platform.runLater(() -> {
                if (chatId != null) {
                    String uName = (user.getFirstName() != null ? user.getFirstName() : "User") +
                            " " + (user.getLastName() != null ? user.getLastName() : "");

                    ChatHead tempHead = new ChatHead(chatId, uName.trim(), user.getAvatarUrl(), "private");
                    tempHead.setPartnerId(user.getId());
                    tempHead.setPartnerEmail(user.getEmail());

                    // 💡 МАГІЯ: Відкриваємо чат на екрані, але loadSidebarContent() НЕ виведе його зліва,
                    // оскільки наш новий SQL-запит тепер ігнорує порожні приватні діалоги!
                    openChat(tempHead, null);
                    loadSidebarContent();
                } else {
                    loadSidebarContent();
                    showToast(tr("chat.connect_error", "Не вдалося підключитися до чату"));
                }
            });
        }).start();
    }

    public void showReportDialogFromProfile(User user) {
        if (user == null || currentUser == null) return;
        edu.linkup.controller.chat.ReportSheet.user(sheets, user.getId(), () -> blockInBackground(user));
    }

    private void blockInBackground(User user) {
        new Thread(() -> {
            supabaseService.blockUser(currentUser.getId(), user.getId(), "Локальне блокування користувачем");
            Platform.runLater(this::loadSidebarContent);
        }, "block-user").start();
    }

    public void showBlockConfirmationDialog(User user) {
        if (user == null || currentUser == null) return;

        StackPane overlay = new StackPane();
        overlay.setStyle("-fx-background-color: rgba(0, 0, 0, 0.55);");
        overlay.setOpacity(0);

        VBox card = new VBox(15);
        card.setMaxWidth(340);
        card.setAlignment(Pos.CENTER);
        card.setStyle("-fx-background-color: -fx-bg-elevated; -fx-background-radius: 22; -fx-padding: 25; -fx-effect: dropshadow(gaussian, rgba(0,0,0,0.25), 20, 0, 0, 8); -fx-border-color: rgba(255, 71, 87, 0.2); -fx-border-radius: 16; -fx-border-width: 1.5;");

        Label title = new Label("🚫 " + tr("block.title", "Блокування користувача"));
        title.setStyle("-fx-font-size: 18px; -fx-font-weight: bold; -fx-text-fill: -fx-danger;");

        Label desc = new Label(edu.linkup.utils.I18n.f("block.desc", "Заблокувати {0}? Ви не отримуватимете від нього повідомлень.", user.getFirstName()));
        desc.setWrapText(true);
        desc.setStyle("-fx-font-size: 13px; -fx-text-fill: -fx-text-secondary; -fx-text-alignment: center;");

        HBox actions = new HBox(12);
        actions.setAlignment(Pos.CENTER);
        actions.setPadding(new Insets(10, 0, 0, 0));

        Button btnCancel = new Button(tr("common.cancel", "Скасувати"));
        btnCancel.setStyle("-fx-background-color: -lu-field; -fx-background-radius: 12; -fx-text-fill: -fx-text-primary; -fx-cursor: hand; -fx-padding: 8 18; -fx-font-weight: bold;");

        Button btnConfirm = new Button(tr("block.confirm", "Заблокувати"));
        btnConfirm.setStyle("-fx-background-color: -fx-danger; -fx-text-fill: white; -fx-font-weight: bold; -fx-background-radius: 8; -fx-cursor: hand; -fx-padding: 8 18;");

        actions.getChildren().addAll(btnCancel, btnConfirm);
        card.getChildren().addAll(title, desc, actions);
        overlay.getChildren().add(card);
        rootStack.getChildren().add(overlay);

        FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, overlay); fadeIn.setToValue(1);
        card.setScaleX(0.8); card.setScaleY(0.8);
        ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, card); scaleUp.setToX(1); scaleUp.setToY(1); scaleUp.setInterpolator(SMOOTH_CURVE);
        new ParallelTransition(fadeIn, scaleUp).play();

        Runnable closeDialog = () -> {
            FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay); fadeOut.setToValue(0);
            fadeOut.setOnFinished(e -> rootStack.getChildren().remove(overlay));
            fadeOut.play();
        };

        btnCancel.setOnAction(e -> closeDialog.run());
        overlay.setOnMouseClicked(e -> { if (e.getTarget() == overlay) closeDialog.run(); });

        btnConfirm.setOnAction(e -> {
            closeDialog.run();
            showToast(tr("block.done", "Користувача заблоковано"));

            blockInBackground(user);
        });
    }

    /**
     * 🔒 Шифрує та зберігає останнє прочитане повідомлення чату з міткою часу (Base64 фікс)
     */
    private void saveChatPositionSecurely(String chatId, String messageId) {
        if (chatId == null || messageId == null) return;
        try {
            String rawData = messageId + "|" + System.currentTimeMillis();

            javax.crypto.spec.SecretKeySpec secretKey = new javax.crypto.spec.SecretKeySpec(CRYPTO_KEY.getBytes(), "AES");
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES");
            cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, secretKey);

            byte[] encryptedBytes = cipher.doFinal(rawData.getBytes());

            // 🔥 ФІКС ДЛЯ JAVA 11/17+: Використовуємо стандартний Base64 замість видаленого JAXB
            String encryptedBase64 = java.util.Base64.getEncoder().encodeToString(encryptedBytes);

            localPrefs.put("chat_pos_" + chatId, encryptedBase64);
        } catch (Exception e) {
            System.err.println("❌ Помилка шифрування позиції чату: " + e.getMessage());
        }
    }

    /**
     * 🔓 Розшифровує позицію чату та перевіряє її валідність за часом (Base64 фікс)
     */
    private String getSavedChatPositionSecurely(String chatId) {
        if (chatId == null) return null;
        try {
            String encryptedBase64 = localPrefs.get("chat_pos_" + chatId, null);
            if (encryptedBase64 == null) return null;

            // 🔥 ФІКС ДЛЯ JAVA 11/17+: Декодуємо через стандартний Base64
            byte[] encryptedBytes = java.util.Base64.getDecoder().decode(encryptedBase64);

            javax.crypto.spec.SecretKeySpec secretKey = new javax.crypto.spec.SecretKeySpec(CRYPTO_KEY.getBytes(), "AES");
            javax.crypto.Cipher cipher = javax.crypto.Cipher.getInstance("AES");
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, secretKey);

            String decryptedData = new String(cipher.doFinal(encryptedBytes));
            String[] parts = decryptedData.split("\\|");

            if (parts.length == 2) {
                String messageId = parts[0];
                long savedTimestamp = Long.parseLong(parts[1]);
                long timePassed = System.currentTimeMillis() - savedTimestamp;

                if (timePassed < POSITION_TIME_LIMIT_MS) {
                    return messageId;
                } else {
                    localPrefs.remove("chat_pos_" + chatId);
                }
            }
        } catch (Exception e) {
            localPrefs.remove("chat_pos_" + chatId);
        }
        return null;
    }

    /**
     * 🎯 СМАРТ-СКРОЛ: Залізобетонно опускає чат вниз або фокусується на місці зупинки користувача
     */
    /** До цього моменту чат тримається внизу при зміні висоти вмісту (після відкриття). */
    private volatile long stickToBottomUntil;
    /** Користувач унизу чату — нові повідомлення й зміни висоти не мають зсувати його вгору. */
    private boolean followBottom = true;
    private boolean userScrolling = false;
    private boolean adjustingScroll = false;
    private boolean bottomPending = false;

    private boolean isScrollAtBottom() {
        if (messagesScroll == null || messagesContainer == null) return true;
        double contentH = messagesContainer.getBoundsInLocal().getHeight();
        double viewH = messagesScroll.getViewportBounds().getHeight();
        if (contentH <= viewH + 1) return true;
        return (1.0 - messagesScroll.getVvalue()) * (contentH - viewH) < 48;   // у межах ~48px від низу
    }

    /** Одна прокрутка на кадр (кілька змін висоти поспіль не «смикають» чат). */
    private void keepBottomIfFollowing() {
        if (messagesScroll == null || isLoadingMoreHistory || bottomPending) return;
        if (!followBottom && System.currentTimeMillis() >= stickToBottomUntil) return;
        bottomPending = true;
        Platform.runLater(() -> {
            bottomPending = false;
            if (isLoadingMoreHistory) return;
            adjustingScroll = true;
            messagesScroll.layout();
            messagesScroll.setVvalue(1.0);
            adjustingScroll = false;
            followBottom = true;
        });
    }

    private void scrollToBottomOrPosition(String targetMessageId) {
        if (messagesScroll == null || messagesContainer == null) return;

        // Створюємо одноразовий слухач зміни висоти.
        // Він виконається ТОЧНО тоді, коли JavaFX прорахує геометрію всіх нових повідомлень!
        // Попередній ще не спрацьований слухач (висота не змінилась) знімаємо, щоб вони не накопичувались.
        if (pendingScrollListener != null) messagesContainer.heightProperty().removeListener(pendingScrollListener);
        pendingScrollListener = new javafx.beans.value.ChangeListener<Number>() {
            @Override
            public void changed(javafx.beans.value.ObservableValue<? extends Number> obs, Number oldVal, Number newVal) {
                // Одразу видаляємо слухач, щоб він не смикав чат при надсиланні нових реплік
                messagesContainer.heightProperty().removeListener(this);
                if (pendingScrollListener == this) pendingScrollListener = null;

                javafx.application.Platform.runLater(() -> {
                    messagesScroll.layout(); // Оновлюємо внутрішні індекси скролбара

                    // Перевіряємо, чи потрібно відновити стару позицію
                    if (targetMessageId != null) {
                        Node targetNode = null;
                        // Шукаємо рядок повідомлення, в який ми раніше закешували msgObject
                        for (Node node : messagesContainer.getChildren()) {
                            if (node instanceof HBox && node.getUserData() instanceof edu.linkup.model.Message) {
                                edu.linkup.model.Message m = (edu.linkup.model.Message) node.getUserData();
                                if (targetMessageId.equals(m.getId())) {
                                    targetNode = node;
                                    break;
                                }
                            }
                        }

                        // Якщо повідомлення знайдено серед завантажених — фокусуємося на ньому
                        if (targetNode != null) {
                            double vboxHeight = messagesContainer.getBoundsInLocal().getHeight();
                            double nodeY = targetNode.getBoundsInParent().getMinY();
                            double scrollV = nodeY / vboxHeight;

                            messagesScroll.setVvalue(scrollV);
                            System.out.println("[UX] Користувача успішно повернуто до повідомлення: " + targetMessageId);
                            return;
                        }
                    }

                    // ФОЛБЕК / ДЕФОЛТ: Якщо позиції немає або вона застаріла — йдемо строго в самий низ чату
                    messagesScroll.setVvalue(1.0);
                });
            }
        };
        messagesContainer.heightProperty().addListener(pendingScrollListener);
    }

    private javafx.beans.value.ChangeListener<Number> pendingScrollListener;

    /**
     * 🎬 ЖИВИЙ МОРФІНГ БЕЗ СІПАНЬ: Пошук виростає вліво, лупа крутиться, три крапки нерухомі!
     */
    @FXML
    protected void toggleHeaderSearch() {
        if (middleDynamicZone == null || chatSearchIsland == null || chatHeaderInfoIsland == null || chatSearchField == null || chatSearchIconSvg == null) return;

        Interpolator liveCurve = Interpolator.SPLINE(0.1, 0.85, 0.15, 1.0);

        if (!isHeaderSearchOpen) {
            isHeaderSearchOpen = true;

            // Знімаємо старі біндінги, якщо вони були
            chatSearchIsland.minWidthProperty().unbind();
            chatSearchIsland.maxWidthProperty().unbind();

            // Готуємо текстове поле
            chatSearchField.setManaged(true);
            chatSearchField.setVisible(true);
            chatSearchField.setOpacity(0.0);
            chatSearchField.setTranslateX(20.0); // Ефект паралаксу

            // Анімація обертання лупи
            RotateTransition rotateLoop = new RotateTransition(edu.linkup.utils.Motion.T_MEDIUM, chatSearchIconSvg);
            rotateLoop.setToAngle(90);
            rotateLoop.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
            rotateLoop.play();

            // Фінальна ширина — це повний розмір медіум-зони
            double targetSearchWidth = middleDynamicZone.getWidth();

            // 🔥 АНІМУЄМО ВСІ 3 ПАРАМЕТРИ ШИРИНИ: Це гарантує, що фон розтягнеться!
            Timeline expandTimeline = new Timeline(
                    new KeyFrame(edu.linkup.utils.Motion.ui(260),
                            new KeyValue(chatHeaderInfoIsland.opacityProperty(), 0.0, liveCurve),

                            new KeyValue(chatSearchIsland.minWidthProperty(), targetSearchWidth, liveCurve),
                            new KeyValue(chatSearchIsland.prefWidthProperty(), targetSearchWidth, liveCurve),
                            new KeyValue(chatSearchIsland.maxWidthProperty(), targetSearchWidth, liveCurve),

                            new KeyValue(chatSearchField.opacityProperty(), 1.0, liveCurve),
                            new KeyValue(chatSearchField.translateXProperty(), 0.0, liveCurve)
                    )
            );

            expandTimeline.setOnFinished(ev -> chatSearchField.requestFocus());
            expandTimeline.play();

        } else {
            closeHeaderSearch();
        }
    }

    /**
     * 🎬 ЗВОРТНЕ СХЛОПУВАННЯ: Поле ковзає назад у лупу, Kirilo проявляється
     */
    private void closeHeaderSearch() {
        if (!isHeaderSearchOpen) return;
        isHeaderSearchOpen = false;
        if (chatSearchResults != null) chatSearchResults.hide();

        Interpolator liveCurve = Interpolator.SPLINE(0.1, 0.85, 0.15, 1.0);

        if (chatSearchErrorLabel != null) {
            chatSearchErrorLabel.setVisible(false);
            chatSearchErrorLabel.setManaged(false);
        }

        // Повертаємо лупу
        RotateTransition rotateBack = new RotateTransition(edu.linkup.utils.Motion.T_MEDIUM, chatSearchIconSvg);
        rotateBack.setToAngle(0);
        rotateBack.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
        rotateBack.play();

        // 🔥 Анімуємо всі 3 параметри назад у кружечок 48px
        Timeline collapseTimeline = new Timeline(
                new KeyFrame(edu.linkup.utils.Motion.ui(240),
                        new KeyValue(chatHeaderInfoIsland.opacityProperty(), 1.0, liveCurve),

                        new KeyValue(chatSearchIsland.minWidthProperty(), 40.0, liveCurve),
                        new KeyValue(chatSearchIsland.prefWidthProperty(), 40.0, liveCurve),
                        new KeyValue(chatSearchIsland.maxWidthProperty(), 40.0, liveCurve),

                        new KeyValue(chatSearchField.opacityProperty(), 0.0, liveCurve),
                        new KeyValue(chatSearchField.translateXProperty(), 20.0, liveCurve)
                )
        );

        collapseTimeline.setOnFinished(ev -> {
            chatSearchField.setVisible(false);
            chatSearchField.setManaged(false);
            chatSearchField.clear();
        });

        collapseTimeline.play();
    }

    /**
     * 🎯 ЛОГІКА ПОШУКУ: Enter — перейти до виділеного результату (тексту чи голосового).
     * Якщо список ще не з'явився або показує попередній запит (Enter швидше за затримку набору) — спершу шукаємо.
     */
    private void executeHeaderSearch() {
        String query = chatSearchField.getText();
        if (query == null || query.isBlank()) return;
        edu.linkup.controller.chat.ChatSearchResults results = chatSearchResults();
        if (!results.isCurrent(query)) results.flush(query);
        else results.openSelected();
    }

    private edu.linkup.controller.chat.ChatSearchResults chatSearchResults;

    /**
     * Список результатів пошуку в чаті (текст — локально, голосові — за розшифровками на сервері).
     * Створюється при першому пошуку: панель кладеться в той самий шар шапки, що й плашка «Нічого не знайдено».
     */
    private edu.linkup.controller.chat.ChatSearchResults chatSearchResults() {
        if (chatSearchResults == null) {
            StackPane layer = (StackPane) chatSearchErrorLabel.getParent();
            chatSearchResults = new edu.linkup.controller.chat.ChatSearchResults(layer, chatSearchField,
                    new edu.linkup.controller.chat.ChatSearchResults.Host() {
                @Override public String chatId() { return currentChatHead != null ? currentChatHead.getChatId() : null; }
                @Override public boolean secretChat() { return currentChatHead != null && currentChatHead.isSecret(); }
                @Override public List<Message> loadedMessages() {
                    List<Message> out = new ArrayList<>();
                    for (Node node : messagesContainer.getChildren()) {
                        if (node.getStyleClass().contains("msg-row") && node.getUserData() instanceof Message m) out.add(m);
                    }
                    return out;
                }
                @Override public String senderLabel(String senderId, String serverName) {
                    if (senderId != null && currentUser != null && senderId.equals(currentUser.getId())) return tr("search.you", "Ви");
                    if (serverName != null && !serverName.isBlank()) return serverName;
                    if (senderId != null) {
                        for (Node node : messagesContainer.getChildren()) {
                            if (node.getUserData() instanceof Message m && senderId.equals(m.getSenderId())
                                    && m.getSenderName() != null && !m.getSenderName().isBlank()) return m.getSenderName();
                        }
                    }
                    return currentChatHead != null && currentChatHead.getName() != null ? currentChatHead.getName() : "";
                }
                @Override public List<edu.linkup.model.SearchHit> searchVoice(String chatId, String query) throws Exception {
                    return supabaseService.searchVoice(chatId, query);
                }
                @Override public void open(edu.linkup.model.SearchHit hit) { openSearchHit(hit); }
            });
        }
        return chatSearchResults;
    }

    /**
     * Перейти до знайденого повідомлення. Для голосового ще й розгортаємо розшифровку в бульбашці —
     * текст уже прийшов із пошуком, тож повторного запиту до сервера не буде.
     */
    private void openSearchHit(edu.linkup.model.SearchHit hit) {
        Node row = edu.linkup.controller.chat.SearchJump.findRow(messagesContainer.getChildren(), hit.messageId());
        closeHeaderSearch();
        if (row == null) {
            // Повідомлення є на сервері, але не в стрічці (старіше за завантажену історію)
            showSearchErrorPopup(tr("search.not_loaded", "Це повідомлення поза завантаженою історією"));
            return;
        }
        if (hit.isVoice()) {
            if (hit.fullText() != null) voiceTranscripts.put(hit.messageId(), hit.fullText());
            edu.linkup.controller.chat.SearchJump.expandTranscript(row);
        }
        // Розшифровка розгортається з анімацією — прокручуємо, коли бульбашка вже доросла
        if (hit.isVoice()) {
            PauseTransition wait = new PauseTransition(edu.linkup.controller.chat.TranscriptReveal.DURATION.add(Duration.millis(30)));
            wait.setOnFinished(e -> scrollToAndHighlightMessage(hit.messageId()));
            wait.play();
        } else {
            Platform.runLater(() -> scrollToAndHighlightMessage(hit.messageId()));
        }
    }

    /**
     * 🚨 ПЛАШКА ПОМИЛКИ: Вилітає вниз і зникає через 5 сек
     */
    private void showSearchErrorPopup(String text) {
        if (chatSearchErrorLabel == null) return;
        chatSearchErrorLabel.setText(text);

        if (searchErrorTimeline != null) searchErrorTimeline.stop();

        // Плашка поза розкладкою шапки (інакше шапка виростає й з'їжджає вниз) — ставимо її під островом пошуку
        chatSearchErrorLabel.setManaged(false);
        chatSearchErrorLabel.setVisible(true);
        if (chatSearchErrorLabel.getParent() instanceof StackPane layer) {
            layer.setViewOrder(-1);
            chatSearchErrorLabel.applyCss();
            chatSearchErrorLabel.autosize();
            javafx.geometry.Bounds a = layer.sceneToLocal(chatSearchIsland.localToScene(chatSearchIsland.getBoundsInLocal()));
            double y = a != null ? a.getMaxY() + 8 : 58;
            chatSearchErrorLabel.relocate(Math.max(0, (a != null ? a.getMaxX() : layer.getWidth() - 72) - chatSearchErrorLabel.getWidth()), y);
        }
        chatSearchErrorLabel.setOpacity(0.0);
        chatSearchErrorLabel.setTranslateY(-10);

        FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatSearchErrorLabel); fadeIn.setToValue(1.0);
        TranslateTransition slideDown = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, chatSearchErrorLabel);
        slideDown.setToY(0);
        slideDown.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

        new ParallelTransition(fadeIn, slideDown).play();

        // Таймер на 5 секунд
        searchErrorTimeline = new Timeline(new KeyFrame(Duration.seconds(5), event -> {
            FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatSearchErrorLabel); fadeOut.setToValue(0.0);
            TranslateTransition slideUp = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, chatSearchErrorLabel); slideUp.setToY(-10);

            ParallelTransition collapse = new ParallelTransition(fadeOut, slideUp);
            collapse.setOnFinished(e -> {
                chatSearchErrorLabel.setVisible(false);
                chatSearchErrorLabel.setManaged(false);
            });
            collapse.play();
        }));
        searchErrorTimeline.play();
    }

    // =========================================================================
    // Порожній чат. Вигляд будує controller.chat.EmptyChatView, тут — лише «що показати».
    // =========================================================================

    /** Показати стан «повідомлень ще немає» для відкритого чату (замінює попередній, якщо був). */
    private void showEmptyChatPlaceholder() {
        Platform.runLater(() -> {
            if (currentChatHead == null || messagesContainer == null) return;
            removeEmptyChatPlaceholder();
            // Гортати нічого — ховаємо смугу; removeEmptyChatPlaceholder() поверне її з першим повідомленням
            if (messagesScroll != null) messagesScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
            VBox view = edu.linkup.controller.chat.EmptyChatView.build(emptyChatModel(currentChatHead));
            messagesContainer.getChildren().add(view);
            edu.linkup.controller.chat.EmptyChatView.playEntrance(view);
        });
    }

    /** Прибрати стан порожнього чату і повернути смугу прокрутки (викликається на кожне нове повідомлення). */
    private void removeEmptyChatPlaceholder() {
        if (messagesContainer == null) return;
        boolean removed = messagesContainer.getChildren()
                .removeIf(n -> edu.linkup.controller.chat.EmptyChatView.NODE_ID.equals(n.getId()));
        if (removed && messagesScroll != null) messagesScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
    }

    /** Тексти, аватар і дія для порожнього чату залежно від його типу. */
    private edu.linkup.controller.chat.EmptyChatView.Model emptyChatModel(ChatHead chat) {
        // Аватар — той самий, що в шапці (лише справжнє фото; кольорова заглушка без ініціалів виглядає порожньо)
        javafx.scene.paint.Paint avatar = chatHeaderAvatar != null && chatHeaderAvatar.getFill() instanceof ImagePattern p ? p : null;
        String name = chatHeaderName != null && !chatHeaderName.getText().isBlank() ? chatHeaderName.getText() : chat.getName();
        String noMessages = tr("chat.empty_title", "Повідомлень ще немає");

        String botId = currentBotPartnerId();
        edu.linkup.utils.BotCommands.Info bot = botId != null ? edu.linkup.utils.BotCommands.cached(botId) : null;
        if (bot != null && !bot.deleted()) {
            String about = bot.description() != null ? bot.description()
                    : bot.about() != null ? bot.about() : tr("bots.empty_sub", "Натисніть «Почати», щоб розпочати розмову з ботом.");
            List<String> tips = bot.commands().isEmpty() ? List.of()
                    : List.of(tr("bots.empty_menu_hint", "Команди — у кнопці «Меню» біля поля введення або після «/»."));
            Node start = bot.enabled() ? edu.linkup.controller.chat.EmptyChatView.primaryButton(tr("bots.start", "Почати"), () -> {
                inputField.setText("/start");
                onSendMessage();
            }) : null;
            return new edu.linkup.controller.chat.EmptyChatView.Model(edu.linkup.controller.chat.EmptyChatView.Kind.BOT,
                    tr("bots.empty_title", "Що вміє цей бот?"), about, avatar, tips, start);
        }

        if (chat.isNotes()) {
            return new edu.linkup.controller.chat.EmptyChatView.Model(edu.linkup.controller.chat.EmptyChatView.Kind.NOTES,
                    tr("notes.empty_title", "Ваші нотатки"),
                    tr("notes.empty_sub", "Тут усе під рукою і бачите це лише ви:"), null,
                    List.of(tr("notes.empty_p1", "пересилайте сюди повідомлення з інших чатів"),
                            tr("notes.empty_p2", "зберігайте фото, файли й посилання"),
                            tr("notes.empty_p3", "ставте нагадування: правий клік по повідомленню")),
                    null);
        }
        if (chat.isChannel()) {
            return new edu.linkup.controller.chat.EmptyChatView.Model(edu.linkup.controller.chat.EmptyChatView.Kind.CHANNEL,
                    name, chat.canManage()
                            ? tr("channel.empty_sub_admin", "Опублікуйте перший допис: його побачать усі підписники.")
                            : tr("channel.empty_sub", "Щойно автори щось опублікують, дописи з'являться тут."),
                    avatar, List.of(), null);
        }
        if (chat.isGroup()) {
            return new edu.linkup.controller.chat.EmptyChatView.Model(edu.linkup.controller.chat.EmptyChatView.Kind.GROUP,
                    name, noMessages + "\n" + tr("group.empty_sub", "Почніть розмову в групі:"), avatar,
                    List.of(tr("group.empty_p1", "згадуйте учасників через @"),
                            tr("group.empty_p2", "надсилайте фото, голосові й стікери"),
                            tr("group.empty_p3", "відповідайте на повідомлення, щоб не губитися в гілках")),
                    greetingAction());
        }
        return new edu.linkup.controller.chat.EmptyChatView.Model(edu.linkup.controller.chat.EmptyChatView.Kind.PRIVATE,
                name, noMessages + "\n" + tr("chat.empty_sub_private", "Надішліть перше повідомлення або просто привітайтеся."),
                avatar, List.of(), greetingAction());
    }

    /** Привітання: стікер із моїх наборів (як у Telegram), а якщо їх немає — кнопка «👋 Привітатися». */
    private Node greetingAction() {
        edu.linkup.model.StickerPack.Sticker hello = greetingSticker();
        if (hello != null) {
            Image img = new Image(edu.linkup.utils.StickerService.thumb(hello.url(), 240), 208, 208, true, true, true);
            return edu.linkup.controller.chat.EmptyChatView.greetingSticker(img, tr("chat.empty_send_sticker", "Надіслати стікер"), () -> {
                sendSticker(edu.linkup.utils.StickerService.messagePayload(hello, null));
                edu.linkup.utils.StickerService.markUsed(hello);
            });
        }
        Node emoji = edu.linkup.utils.LuEmoji.supported("👋") ? edu.linkup.utils.LuEmoji.node("👋", 18)
                : edu.linkup.utils.Reactions.supported("👋") ? edu.linkup.utils.Reactions.view("👋", 18) : null;
        String text = tr("chat.empty_wave", "Привітатися");
        return edu.linkup.controller.chat.EmptyChatView.waveButton(emoji != null ? text : "👋  " + text, emoji, () -> {
            if (inputField == null) return;
            inputField.setText("👋");
            onSendMessage();
        });
    }

    /** Стікер для привітання: випадковий із перших стікерів моїх наборів. null — наборів ще немає. */
    private edu.linkup.model.StickerPack.Sticker greetingSticker() {
        edu.linkup.model.StickerPack.Library lib = edu.linkup.utils.StickerService.cached();
        if (lib == null) return null;
        List<edu.linkup.model.StickerPack.Sticker> pool = new ArrayList<>();
        for (edu.linkup.model.StickerPack p : lib.packs) {
            for (int i = 0; i < Math.min(8, p.getStickers().size()); i++) pool.add(p.getStickers().get(i));
            if (pool.size() >= 8) break;
        }
        if (pool.isEmpty()) return null;
        return pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
    }

    // =========================================================================
    // 🦴 СЕЛЕТНЕ ЗАВАНТАЖЕННЯ (SKELETON LOADER)
    // =========================================================================
    private void showSkeletonLoading() {
        // Очищаємо чат від старих повідомлень
        messagesContainer.getChildren().clear();

        // Створюємо контейнер для скелетів
        VBox skeletonWrapper = new VBox(15);
        skeletonWrapper.setPadding(new Insets(10, 0, 10, 0));
        skeletonWrapper.getStyleClass().add("skeleton-row");

        // Додаємо випадкову імітацію діалогу (чуже, своє, чуже...)
        skeletonWrapper.getChildren().addAll(
                createSkeletonRow(false, 180, 45),
                createSkeletonRow(false, 250, 65),
                createSkeletonRow(true, 140, 45),
                createSkeletonRow(true, 200, 45),
                createSkeletonRow(false, 160, 45),
                createSkeletonRow(true, 280, 85)
        );

        messagesContainer.getChildren().add(skeletonWrapper);

        // Зупиняємо стару анімацію, якщо вона раптом працювала
        if (skeletonTimeline != null) skeletonTimeline.stop();

        // М'яка пульсація "дихання"
        skeletonTimeline = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(skeletonWrapper.opacityProperty(), 0.85, edu.linkup.utils.Motion.EASE_IN_OUT)),
                new KeyFrame(Duration.millis(800), new KeyValue(skeletonWrapper.opacityProperty(), 1.0, edu.linkup.utils.Motion.EASE_IN_OUT)),
                new KeyFrame(Duration.millis(1600), new KeyValue(skeletonWrapper.opacityProperty(), 0.85, edu.linkup.utils.Motion.EASE_IN_OUT))
        );
        skeletonTimeline.setCycleCount(Timeline.INDEFINITE);
        edu.linkup.utils.AnimGuard.bind(skeletonTimeline, skeletonWrapper);
        skeletonTimeline.play();
    }

    private HBox createSkeletonRow(boolean isMine, double width, double height) {
        HBox row = new HBox(10);
        row.setAlignment(isMine ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);

        boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
        // У темній темі колір трохи світліший за фон, у світлій - світло-сірий
        String skeletonColor = isDark ? "#25252E" : "#E9E9EB";

        Region bubble = edu.linkup.utils.Skeleton.bar(width, height, 18);

        if (!isMine) {
            Region avatar = edu.linkup.utils.Skeleton.circle(16);

            VBox bubbleWrapper = new VBox(bubble);
            bubbleWrapper.setAlignment(Pos.BOTTOM_LEFT); // Щоб бульбашка була на рівні низу аватарки

            row.getChildren().addAll(avatar, bubbleWrapper);
        } else {
            row.getChildren().add(bubble);
        }

        return row;
    }

    // ==========================================
    // ⋮ МЕНЮ ЧАТУ: вибір повідомлень, сповіщення, поділитися, очистити, видалити
    // ==========================================

    private static final String IC_SELECT = "M16.28 9.22A0.75 0.75 0 0 1 16.28 10.28L11.03 15.53A0.75 0.75 0 0 1 9.97 15.53L7.72 13.28A0.75 0.75 0 0 1 8.78 12.22L10.5 13.94L15.22 9.22A0.75 0.75 0 0 1 16.28 9.22ZM21 4.5L21 19.5A1.5 1.5 0 0 1 19.5 21L4.5 21A1.5 1.5 0 0 1 3 19.5L3 4.5A1.5 1.5 0 0 1 4.5 3L19.5 3A1.5 1.5 0 0 1 21 4.5ZM19.5 19.5L19.5 4.5L4.5 4.5L4.5 19.5L19.5 19.5Z";
    private static final String IC_BELL = "M20.79 16.49C20.27 15.6 19.5 13.06 19.5 9.75A7.5 7.5 0 1 0 4.5 9.75C4.5 13.06 3.73 15.6 3.21 16.49A1.5 1.5 0 0 0 4.5 18.75L8.33 18.75A3.75 3.75 0 0 0 15.67 18.75L19.5 18.75A1.5 1.5 0 0 0 20.79 16.49ZM12 20.25A2.25 2.25 0 0 1 9.88 18.75L14.12 18.75A2.25 2.25 0 0 1 12 20.25ZM4.5 17.25C5.22 16.01 6 13.13 6 9.75A6 6 0 1 1 18 9.75C18 13.13 18.78 16.01 19.5 17.25Z";
    private static final String IC_BELL_OFF = "M5.05 3.25A0.75 0.75 0 1 0 3.94 4.25L5.51 5.98A7.46 7.46 0 0 0 4.5 9.75C4.5 13.06 3.73 15.6 3.21 16.49A1.5 1.5 0 0 0 4.5 18.75L8.32 18.75A3.75 3.75 0 0 0 15.67 18.75L17.12 18.75L18.95 20.75A0.75 0.75 0 1 0 20.05 19.75ZM12 20.25A2.25 2.25 0 0 1 9.88 18.75L14.12 18.75A2.25 2.25 0 0 1 12 20.25ZM4.5 17.25C5.22 16.01 6 13.13 6 9.75A5.97 5.97 0 0 1 6.59 7.16L15.76 17.25ZM20.06 16.81A0.76 0.76 0 0 1 19.79 16.86A0.75 0.75 0 0 1 19.09 16.38C18.41 14.64 18 12.16 18 9.75A6 6 0 0 0 9.04 4.53A0.75 0.75 0 0 1 8.3 3.23A7.5 7.5 0 0 1 19.5 9.75C19.5 13.06 20.25 15.24 20.49 15.83A0.75 0.75 0 0 1 20.06 16.8Z";
    private static final String IC_SHARE = "M16.5 15A3.74 3.74 0 0 0 13.82 16.13L9.5 13.36A3.73 3.73 0 0 0 9.5 10.64L13.82 7.87A3.75 3.75 0 1 0 13 6.61L8.68 9.38A3.75 3.75 0 1 0 8.68 14.62L13 17.39A3.75 3.75 0 1 0 16.5 15ZM16.5 3A2.25 2.25 0 1 1 14.25 5.25A2.25 2.25 0 0 1 16.5 3ZM6 14.25A2.25 2.25 0 1 1 8.25 12A2.25 2.25 0 0 1 6 14.25ZM16.5 21A2.25 2.25 0 1 1 18.75 18.75A2.25 2.25 0 0 1 16.5 21Z";
    private static final String IC_CLEAR = "M21.09 7.54L17.21 3.66A2.25 2.25 0 0 0 14.03 3.66L2.91 14.78A2.25 2.25 0 0 0 2.91 17.96L5.72 20.78A0.75 0.75 0 0 0 6.26 21L20.25 21A0.75 0.75 0 0 0 20.25 19.5L12.31 19.5L21.09 10.72A2.25 2.25 0 0 0 21.09 7.54ZM10.19 19.5L6.57 19.5L3.97 16.9A0.75 0.75 0 0 1 3.97 15.84L9 10.81L13.94 15.75ZM20.03 9.66L15 14.69L10.06 9.75L15.09 4.72A0.75 0.75 0 0 1 16.16 4.72L20.03 8.6A0.75 0.75 0 0 1 20.03 9.66Z";
    private static final String IC_TRASH = "M20.25 4.5L16.5 4.5L16.5 3.75A2.25 2.25 0 0 0 14.25 1.5L9.75 1.5A2.25 2.25 0 0 0 7.5 3.75L7.5 4.5L3.75 4.5A0.75 0.75 0 0 0 3.75 6L4.5 6L4.5 19.5A1.5 1.5 0 0 0 6 21L18 21A1.5 1.5 0 0 0 19.5 19.5L19.5 6L20.25 6A0.75 0.75 0 0 0 20.25 4.5ZM9 3.75A0.75 0.75 0 0 1 9.75 3L14.25 3A0.75 0.75 0 0 1 15 3.75L15 4.5L9 4.5ZM18 19.5L6 19.5L6 6L18 6ZM10.5 9.75L10.5 15.75A0.75 0.75 0 0 1 9 15.75L9 9.75A0.75 0.75 0 0 1 10.5 9.75ZM15 9.75L15 15.75A0.75 0.75 0 0 1 13.5 15.75L13.5 9.75A0.75 0.75 0 0 1 15 9.75Z";
    private static final String IC_LEAVE = "M11.25 20.25A0.75 0.75 0 0 1 10.5 21L4.5 21A0.75 0.75 0 0 1 3.75 20.25L3.75 3.75A0.75 0.75 0 0 1 4.5 3L10.5 3A0.75 0.75 0 0 1 10.5 4.5L5.25 4.5L5.25 19.5L10.5 19.5A0.75 0.75 0 0 1 11.25 20.25ZM21.53 11.47L17.78 7.72A0.75 0.75 0 0 0 16.72 8.78L19.19 11.25L10.5 11.25A0.75 0.75 0 0 0 10.5 12.75L19.19 12.75L16.72 15.22A0.75 0.75 0 0 0 17.78 16.28L21.53 12.53A0.75 0.75 0 0 0 21.53 11.47Z";
    private static final String IC_COPY = "M20.25 3L8.25 3A0.75 0.75 0 0 0 7.5 3.75L7.5 7.5L3.75 7.5A0.75 0.75 0 0 0 3 8.25L3 20.25A0.75 0.75 0 0 0 3.75 21L15.75 21A0.75 0.75 0 0 0 16.5 20.25L16.5 16.5L20.25 16.5A0.75 0.75 0 0 0 21 15.75L21 3.75A0.75 0.75 0 0 0 20.25 3ZM15 19.5L4.5 19.5L4.5 9L15 9ZM19.5 15L16.5 15L16.5 8.25A0.75 0.75 0 0 0 15.75 7.5L9 7.5L9 4.5L19.5 4.5Z";
    private static final String IC_POLL = "M16.28 9.22A0.75 0.75 0 0 1 16.28 10.28L11.03 15.53A0.75 0.75 0 0 1 9.97 15.53L7.72 13.28A0.75 0.75 0 0 1 8.78 12.22L10.5 13.94L15.22 9.22A0.75 0.75 0 0 1 16.28 9.22ZM21 4.5L21 19.5A1.5 1.5 0 0 1 19.5 21L4.5 21A1.5 1.5 0 0 1 3 19.5L3 4.5A1.5 1.5 0 0 1 4.5 3L19.5 3A1.5 1.5 0 0 1 21 4.5ZM19.5 19.5L19.5 4.5L4.5 4.5L4.5 19.5L19.5 19.5Z";
    private static final String IC_REPORT = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM11.25 12.75L11.25 7.5A0.75 0.75 0 0 1 12.75 7.5L12.75 12.75A0.75 0.75 0 0 1 11.25 12.75ZM13.12 16.12A1.12 1.12 0 1 1 12 15A1.12 1.12 0 0 1 13.12 16.12Z";
    private static final String IC_UNREAD = "M12 2.25A9.75 9.75 0 0 0 3.39 16.58L2.33 19.77A1.5 1.5 0 0 0 4.23 21.67L7.42 20.61A9.75 9.75 0 1 0 12 2.25ZM12 20.25A8.24 8.24 0 0 1 7.87 19.14A0.75 0.75 0 0 0 7.26 19.08L3.75 20.25L4.92 16.74A0.75 0.75 0 0 0 4.86 16.13A8.25 8.25 0 1 1 12 20.25Z";
    private static final String IC_CLOSE = "M19.28 18.22A0.75 0.75 0 0 1 18.22 19.28L12 13.06L5.78 19.28A0.75 0.75 0 0 1 4.72 18.22L10.94 12L4.72 5.78A0.75 0.75 0 0 1 5.78 4.72L12 10.94L18.22 4.72A0.75 0.75 0 0 1 19.28 5.78L13.06 12Z";
    private static final String IC_BACK = "M21 12A0.75 0.75 0 0 1 20.25 12.75L5.56 12.75L11.03 18.22A0.75 0.75 0 0 1 9.97 19.28L3.22 12.53A0.75 0.75 0 0 1 3.22 11.47L9.97 4.72A0.75 0.75 0 0 1 11.03 5.78L5.56 11.25L20.25 11.25A0.75 0.75 0 0 1 21 12Z";
    private static final String IC_CLOCK = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM18 12A0.75 0.75 0 0 1 17.25 12.75L12 12.75A0.75 0.75 0 0 1 11.25 12L11.25 6.75A0.75 0.75 0 0 1 12.75 6.75L12.75 11.25L17.25 11.25A0.75 0.75 0 0 1 18 12Z";
    private static final String IC_INFINITY = "M23.25 12A5.25 5.25 0 0 1 14.29 15.71L14.26 15.68L8.64 9.33A3.75 3.75 0 1 0 8.64 14.67L9.44 13.77A0.75 0.75 0 1 1 10.56 14.76L9.75 15.68L9.71 15.71A5.25 5.25 0 1 1 9.71 8.29L9.75 8.32L15.37 14.67A3.75 3.75 0 1 0 15.37 9.33L14.57 10.23A0.75 0.75 0 1 1 13.44 9.24L14.26 8.32L14.29 8.29A5.25 5.25 0 0 1 23.25 12Z";

    /** Чати з вимкненими сповіщеннями (оновлюється разом зі списком чатів). */
    private final java.util.Set<String> mutedChatIds = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final Map<String, java.time.LocalDateTime> mutedUntilById = new java.util.concurrent.ConcurrentHashMap<>();
    /** Останній список чатів — для вибору, куди поділитися контактом. */
    private volatile List<edu.linkup.model.ChatHead> lastSidebarChats = new ArrayList<>();

    private StackPane chatMenuOverlay;
    private StackPane chatMenuCard;
    private Timeline chatMenuAnim;
    private boolean isChatMenuOpen = false;

    private boolean isChatMuted(String chatId) {
        java.time.LocalDateTime until = chatId != null ? mutedUntilById.get(chatId) : null;
        return until != null && until.isAfter(java.time.LocalDateTime.now());
    }

    /** Список чатів прийшов із сервера — запам'ятовуємо, які з них без сповіщень. */
    private void rememberSidebarChats(List<edu.linkup.model.ChatHead> chats) { rememberSidebarChats(chats, true); }

    /** fresh=false — дані з локального кешу: стан ланцюжків не оновлюємо (інакше старий кеш «відкочує» стан і свято повторюється). */
    private void rememberSidebarChats(List<edu.linkup.model.ChatHead> chats, boolean fresh) {
        if (chats == null) return;
        lastSidebarChats = new ArrayList<>(chats);
        Platform.runLater(() -> { if (rail != null) edu.linkup.utils.Tray.setUnread(rail.countUnread(chats)); });
        mutedChatIds.clear();
        mutedUntilById.clear();
        for (edu.linkup.model.ChatHead c : chats) {
            if (c.getMutedUntil() != null) mutedUntilById.put(c.getChatId(), c.getMutedUntil());
            if (c.isMuted()) mutedChatIds.add(c.getChatId());
        }
        if (fresh) {
            List<edu.linkup.model.ChatHead> snapshot = new ArrayList<>(chats);
            Platform.runLater(() -> onStreaksUpdated(snapshot));
        }
    }

    private void setupChatOptionsButton() {
        if (btnChatOptions == null) return;
        btnChatOptions.setOnAction(e -> { if (isChatMenuOpen) closeChatMenu(); else openChatMenu(); });
    }

    private Node menuIcon(String path, String chipClass) {
        SVGPath p = new SVGPath();
        p.setContent(path);
        p.getStyleClass().add("create-item-icon");
        p.setScaleX(0.72);
        p.setScaleY(0.72);
        StackPane chip = new StackPane(p);
        chip.getStyleClass().addAll("create-item-chip", chipClass);
        return chip;
    }

    private Button menuItem(String iconPath, String chipClass, String title, String desc, boolean danger, Runnable action) {
        Label t = new Label(title);
        t.getStyleClass().add("create-item-title");
        if (danger) t.getStyleClass().add("chat-menu-danger");
        VBox text = new VBox(0, t);
        if (desc != null && !desc.isBlank()) {
            Label d = new Label(desc);
            d.getStyleClass().add("create-item-desc");
            text.getChildren().add(d);
        }
        HBox g = new HBox(12, menuIcon(iconPath, chipClass), text);
        g.setAlignment(Pos.CENTER_LEFT);
        Button b = new Button();
        b.setGraphic(g);
        b.getStyleClass().add("create-item");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        b.setGraphicTextGap(0);
        b.setOnAction(e -> action.run());
        return b;
    }

    private String mutedUntilText(String chatId) {
        java.time.LocalDateTime until = mutedUntilById.get(chatId);
        if (until == null) return "";
        if (until.getYear() > 9000) return tr("chatmenu.muted_forever", "Вимкнено назавжди");
        boolean today = until.toLocalDate().equals(java.time.LocalDate.now());
        String when = until.format(DateTimeFormatter.ofPattern(today ? "HH:mm" : "dd.MM, HH:mm"));
        return edu.linkup.utils.I18n.f("chatmenu.muted_until", "Вимкнено до {0}", when);
    }

    /** Головна сторінка меню «⋮». */
    private VBox buildChatMenuMain() {
        edu.linkup.model.ChatHead chat = currentChatHead;
        VBox box = new VBox(2);
        box.getStyleClass().add("create-box");
        box.setPadding(new Insets(10, 0, 10, 0));

        if (chat.isSecret()) {
            box.getChildren().add(menuItem(IC_TIMER, "create-chip-channel",
                    tr("secret.timer", "Таймер самознищення"), secretTtlLabel(chat.getSecretTtl()), false,
                    () -> switchChatMenuPage(buildSecretTimerPage())));
            box.getChildren().add(menuItem(IC_LOCK, "secret-chip",
                    tr("secret.key", "Ключ шифрування"), tr("secret.key_desc", "Перевірити, що чат захищений"), false,
                    () -> { closeChatMenu(); openSecretKeySheet(chat); }));
            box.getChildren().add(menuItem(IC_CLEAR, "create-chip-find",
                    tr("chatmenu.clear", "Очистити історію"), tr("chatmenu.clear_desc", "Видалити повідомлення цього чату"), false,
                    () -> { closeChatMenu(); confirmClearHistory(chat); }));
            box.getChildren().add(menuItem(IC_TRASH, "chat-chip-red", tr("secret.delete", "Видалити секретний чат"), null, true,
                    () -> { closeChatMenu(); confirmDeleteChat(chat); }));
            return box;
        }

        if (canPoll(chat)) {
            box.getChildren().add(menuItem(IC_POLL, "create-chip-group",
                    tr("poll.new", "Нове опитування"), tr("poll.menu_desc", "Запитання з варіантами відповіді"), false,
                    () -> { closeChatMenu(); openPollEditor(); }));
        }

        if (chat.isNotes()) {
            box.getChildren().add(menuItem(IC_ALARM, "create-chip-channel",
                    tr("planner.reminders", "Нагадування"), tr("planner.reminders_desc", "Усі заплановані нагадування"), false,
                    () -> { closeChatMenu(); openRemindersSheet(); }));
            box.getChildren().add(menuItem(IC_SELECT, "create-chip-group",
                    tr("chatmenu.select", "Вибрати повідомлення"), tr("chatmenu.select_desc", "Скопіювати або видалити кілька"), false,
                    () -> { closeChatMenu(); enterSelectionMode(null); }));
            box.getChildren().add(menuItem(IC_CLEAR, "create-chip-find",
                    tr("notes.clear", "Очистити нотатки"), tr("chatmenu.clear_desc", "Видалити повідомлення цього чату"), false,
                    () -> { closeChatMenu(); confirmClearHistory(chat); }));
            return box;
        }

        box.getChildren().add(menuItem(IC_SELECT, "create-chip-group",
                tr("chatmenu.select", "Вибрати повідомлення"), tr("chatmenu.select_desc", "Скопіювати або видалити кілька"), false,
                () -> { closeChatMenu(); enterSelectionMode(null); }));

        boolean muted = isChatMuted(chat.getChatId());
        box.getChildren().add(muted
                ? menuItem(IC_BELL, "create-chip-channel", tr("chatmenu.unmute", "Увімкнути сповіщення"), mutedUntilText(chat.getChatId()), false,
                        () -> { closeChatMenu(); applyMute(chat, null); })
                : menuItem(IC_BELL_OFF, "create-chip-channel", tr("chatmenu.mute", "Вимкнути сповіщення"), tr("chatmenu.mute_desc", "Без звуку і спливаючих вікон"), false,
                        () -> switchChatMenuPage(buildChatMenuMute())));

        boolean admin = "owner".equals(chat.getMyRole()) || "admin".equals(chat.getMyRole());
        if ("private".equals(chat.getType()) || (chat.isGroup() || chat.isChannel()) && admin) {
            box.getChildren().add(menuItem(IC_TIMER, "create-chip-contact",
                    tr("autodel.title", "Автовидалення"), tr("autodel.desc", "Нові повідомлення зникатимуть самі"), false,
                    () -> switchChatMenuPage(buildAutoDeletePage(chat))));
        }

        if (!chat.isNotes()) {
            boolean exc = edu.linkup.utils.FocusMode.isException(chat.getChatId());
            box.getChildren().add(menuItem(IC_FOCUS, exc ? "focus-chip" : "create-chip-group",
                    exc ? tr("focus.exc_remove", "Прибрати з винятків фокусу") : tr("focus.exc_add", "Дозволити у режимі фокусу"),
                    exc ? tr("focus.exc_remove_desc", "Під час фокусу чат буде тихим") : tr("focus.exc_add_desc", "Сповіщення приходитимуть навіть у фокусі"), false,
                    () -> {
                        closeChatMenu();
                        edu.linkup.utils.FocusMode.setException(chat.getChatId(), !exc);
                        showToast(!exc ? "🎯 " + tr("focus.exc_added", "Чат додано до винятків фокусу") : tr("focus.exc_removed", "Чат прибрано з винятків фокусу"));
                    }));
        }

        if ("private".equals(chat.getType()) && chat.getPartnerId() != null && !isBotChat(chat)) {
            box.getChildren().add(menuItem(IC_LINK, "streak-chip",
                    tr("totem.open", "Ланцюжок і тотем"),
                    chat.getStreak() != null && chat.getStreak().visible()
                            ? edu.linkup.utils.I18n.f("streak.tip", "Ланцюжок · днів поспіль: {0}", String.valueOf(chat.getStreak().streak()))
                            : tr("totem.menu_desc", "Пишіть щодня — і ваш тотем ростиме"), false,
                    () -> { closeChatMenu(); openTotemSheet(chat); }));
            box.getChildren().add(menuItem(IC_LOCK, "secret-chip",
                    tr("secret.start", "Почати секретний чат"), tr("secret.start_desc", "Наскрізне шифрування і самознищення"), false,
                    () -> { closeChatMenu(); startSecretChat(chat); }));
            box.getChildren().add(menuItem(IC_SHARE, "create-chip-contact",
                    tr("chatmenu.share_contact", "Поділитися контактом"), tr("chatmenu.share_contact_desc", "Надіслати контакт в інший чат"), false,
                    () -> { closeChatMenu(); openSharePicker(chat); }));
        } else if (chat.isChannel() && chat.isPublic() && chat.getHandle() != null) {
            box.getChildren().add(menuItem(IC_SHARE, "create-chip-contact",
                    tr("chatmenu.share_channel", "Поділитися каналом"), "@" + chat.getHandle(), false,
                    () -> { closeChatMenu(); openSharePicker(chat); }));
        }

        box.getChildren().add(menuItem(IC_CLEAR, "create-chip-find",
                tr("chatmenu.clear", "Очистити історію"), tr("chatmenu.clear_desc", "Видалити повідомлення цього чату"), false,
                () -> { closeChatMenu(); confirmClearHistory(chat); }));

        boolean multi = chat.isGroup() || chat.isChannel();
        boolean owner = "owner".equals(chat.getMyRole());
        String delTitle = !multi ? tr("context.delete_chat", "Видалити чат")
                : owner ? (chat.isChannel() ? tr("chat_info.delete_channel", "Видалити канал") : tr("chat_info.delete_group", "Видалити групу"))
                : (chat.isChannel() ? tr("chat_info.leave_channel", "Покинути канал") : tr("chat_info.leave_group", "Покинути групу"));
        if (multi && !owner) {
            box.getChildren().add(menuItem(IC_REPORT, "create-chip-find", tr("context.report", "Поскаржитися"), null, false,
                    () -> { closeChatMenu(); edu.linkup.controller.chat.ReportSheet.chat(sheets, chat.getChatId(), chat.isChannel()); }));
        }
        box.getChildren().add(menuItem(multi && !owner ? IC_LEAVE : IC_TRASH, "chat-chip-red", delTitle, null, true,
                () -> { closeChatMenu(); confirmDeleteChat(chat); }));
        return box;
    }

    /** Сторінка меню «⋮» зі стрілкою назад і заголовком. */
    private VBox chatMenuPage(String name) {
        VBox box = new VBox(2);
        box.getStyleClass().add("create-box");
        box.setPadding(new Insets(6, 0, 10, 0));

        SVGPath back = new SVGPath();
        back.setContent(IC_BACK);
        back.getStyleClass().add("create-plus-muted");
        back.setScaleX(0.75);
        back.setScaleY(0.75);
        StackPane backBtn = new StackPane(back);
        backBtn.getStyleClass().add("create-plus-box");
        backBtn.setMinSize(32, 32);
        backBtn.setMaxSize(32, 32);
        backBtn.setOnMouseClicked(e -> switchChatMenuPage(buildChatMenuMain()));
        Label title = new Label(name);
        title.getStyleClass().add("create-title");
        HBox header = new HBox(8, backBtn, title);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(2, 12, 6, 12));
        box.getChildren().add(header);
        return box;
    }

    private static final int[] AUTO_DELETE_TTLS = {0, 86_400, 604_800, 2_592_000};

    /** Сторінка «Автовидалення»: поточне значення дізнаємось із сервера, коли сторінку вже видно. */
    private VBox buildAutoDeletePage(ChatHead chat) {
        VBox box = chatMenuPage(tr("autodel.title", "Автовидалення"));
        VBox options = new VBox(2);
        fillAutoDelete(options, chat, -1);
        box.getChildren().add(options);
        new Thread(() -> {
            int ttl = supabaseService.getMessageTtl(chat.getChatId());
            if (ttl >= 0) Platform.runLater(() -> fillAutoDelete(options, chat, ttl));
        }, "auto-delete").start();
        return box;
    }

    private void fillAutoDelete(VBox options, ChatHead chat, int now) {
        options.getChildren().clear();
        for (int ttl : AUTO_DELETE_TTLS) {
            boolean current = ttl == now;
            options.getChildren().add(menuItem(ttl == 0 ? IC_INFINITY : IC_TIMER, current ? "secret-chip" : "create-chip-channel",
                    autoDeleteLabel(ttl), current ? tr("secret.ttl_current", "Зараз") : null, false, () -> {
                        closeChatMenu();
                        if (!current) applyAutoDelete(chat, ttl);
                    }));
        }
    }

    private static String autoDeleteLabel(int ttl) {
        return switch (ttl) {
            case 86_400 -> tr("svc.day1", "1 день");
            case 604_800 -> tr("svc.day7", "7 днів");
            case 2_592_000 -> tr("svc.day30", "30 днів");
            default -> tr("secret.ttl_off", "Вимкнено");
        };
    }

    /** Повідомлення про зміну в чат пише сам сервер. */
    private void applyAutoDelete(ChatHead chat, int ttl) {
        new Thread(() -> {
            boolean ok = supabaseService.setMessageTtl(chat.getChatId(), ttl);
            Platform.runLater(() -> showToast(ok ? tr("autodel.title", "Автовидалення") + ": " + autoDeleteLabel(ttl)
                    : tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.")));
        }, "auto-delete").start();
    }

    /** Сторінка «Вимкнути сповіщення на…». */
    private VBox buildChatMenuMute() {
        edu.linkup.model.ChatHead chat = currentChatHead;
        VBox box = chatMenuPage(tr("chatmenu.mute", "Вимкнути сповіщення"));

        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        Object[][] opts = {
                {tr("chatmenu.mute_1h", "На 1 годину"), now.plusHours(1)},
                {tr("chatmenu.mute_8h", "На 8 годин"), now.plusHours(8)},
                {tr("chatmenu.mute_1d", "На 1 день"), now.plusDays(1)},
                {tr("chatmenu.mute_week", "На тиждень"), now.plusWeeks(1)},
        };
        for (Object[] o : opts) {
            java.time.LocalDateTime until = (java.time.LocalDateTime) o[1];
            box.getChildren().add(menuItem(IC_CLOCK, "create-chip-channel", (String) o[0], null, false,
                    () -> { closeChatMenu(); applyMute(chat, until); }));
        }
        box.getChildren().add(menuItem(IC_INFINITY, "chat-chip-gray", tr("chatmenu.mute_forever", "Назавжди"), null, false,
                () -> { closeChatMenu(); applyMute(chat, java.time.LocalDateTime.of(9999, 12, 31, 0, 0)); }));
        return box;
    }

    private void switchChatMenuPage(VBox page) {
        if (chatMenuCard == null) return;
        StackPane host = (StackPane) chatMenuCard.lookup("#chat-menu-host");
        if (host == null) return;
        Node old = host.getChildren().isEmpty() ? null : host.getChildren().get(host.getChildren().size() - 1);
        boolean forward = page.getChildren().size() > 0 && page.getChildren().get(0) instanceof HBox;
        page.setOpacity(0);
        page.setTranslateX(forward ? 30 : -30);
        host.getChildren().add(page);
        FadeTransition fi = new FadeTransition(edu.linkup.utils.Motion.T_BASE, page);
        fi.setToValue(1);
        TranslateTransition ti = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, page);
        ti.setToX(0);
        ti.setInterpolator(SETTINGS_SPRING);
        ParallelTransition in = new ParallelTransition(fi, ti);
        if (old != null) {
            FadeTransition fo = new FadeTransition(edu.linkup.utils.Motion.T_FAST, old);
            fo.setToValue(0);
            TranslateTransition to = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, old);
            to.setToX(forward ? -30 : 30);
            ParallelTransition out = new ParallelTransition(fo, to);
            out.setOnFinished(e -> host.getChildren().remove(old));
            out.play();
        }
        in.play();
        int i = 0;
        for (Node n : page.getChildren()) {
            n.setOpacity(0);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, n);
            f.setToValue(1);
            f.setDelay(Duration.millis(60 + 30 * i++));
            f.play();
        }
    }

    /** Меню «виростає» з острівця з трьома крапками (як меню «+»). */
    private void openChatMenu() {
        if (currentChatHead == null || chatOptionsIsland == null || rootStack == null) return;
        if (isNewsOpen) toggleNewsPanel();
        if (isPeekOpen) closeProfilePeek();
        if (isCreateOpen) closeCreateMenu();
        if (chatMenuOverlay != null) rootStack.getChildren().remove(chatMenuOverlay);
        isChatMenuOpen = true;

        chatMenuOverlay = new StackPane();
        Pane catcher = new Pane();
        catcher.setStyle("-fx-background-color: transparent;");
        catcher.setOnMouseClicked(e -> closeChatMenu());
        chatMenuOverlay.getChildren().add(catcher);

        StackPane host = new StackPane();
        host.setId("chat-menu-host");
        host.setAlignment(Pos.TOP_LEFT);
        host.getChildren().add(buildChatMenuMain());

        GlassPane glass = new GlassPane();
        glass.setCornerRadius(20);
        StackPane morph = new StackPane(glass, host);
        morph.setAlignment(Pos.TOP_CENTER);
        chatMenuCard = new StackPane(morph);
        chatMenuCard.getStyleClass().addAll("settings-panel", "create-panel");
        double w = 290;
        chatMenuCard.setMinWidth(w);
        chatMenuCard.setPrefWidth(w);
        chatMenuCard.setMaxWidth(w);
        chatMenuCard.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(chatMenuCard, Pos.TOP_LEFT);
        chatMenuOverlay.getChildren().add(chatMenuCard);
        chatMenuOverlay.setOnKeyPressed(e -> { if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) closeChatMenu(); });

        int idx = lockOverlay != null ? rootStack.getChildren().indexOf(lockOverlay) : -1;
        if (idx >= 0) rootStack.getChildren().add(idx, chatMenuOverlay); else rootStack.getChildren().add(chatMenuOverlay);

        // Правий верхній кут картки — там, де острівець «⋮»
        javafx.geometry.Bounds isl = chatOptionsIsland.localToScene(chatOptionsIsland.getLayoutBounds());
        Point2D tl = chatMenuOverlay.sceneToLocal(isl.getMinX(), isl.getMinY());
        double left = tl != null ? Math.max(8, tl.getX() + isl.getWidth() - w) : 8;
        double top = tl != null ? tl.getY() : 60;
        StackPane.setMargin(chatMenuCard, new Insets(top, 0, 0, left));
        chatMenuOverlay.applyCss();
        chatMenuOverlay.layout();
        chatMenuOverlay.requestFocus();

        double fullW = morph.getLayoutBounds().getWidth(), fullH = morph.getLayoutBounds().getHeight();
        Rectangle clip = new Rectangle(fullW - isl.getWidth(), 0, isl.getWidth(), isl.getHeight());
        clip.setArcWidth(isl.getHeight());
        clip.setArcHeight(isl.getHeight());
        morph.setClip(clip);
        chatOptionsIsland.setOpacity(0);

        VBox page = (VBox) host.getChildren().get(0);
        for (Node n : page.getChildren()) { n.setOpacity(0); n.setTranslateY(8); }

        Interpolator ease = edu.linkup.utils.Motion.EMPHASIZED;
        if (chatMenuAnim != null) chatMenuAnim.stop();
        chatMenuAnim = new Timeline(new KeyFrame(edu.linkup.utils.Motion.ui(420),
                new KeyValue(clip.xProperty(), 0, ease),
                new KeyValue(clip.widthProperty(), fullW, SETTINGS_SPRING),
                new KeyValue(clip.heightProperty(), fullH, SETTINGS_SPRING),
                new KeyValue(clip.arcWidthProperty(), 40, ease),
                new KeyValue(clip.arcHeightProperty(), 40, ease)));
        chatMenuAnim.setOnFinished(e -> morph.setClip(null));
        chatMenuAnim.play();
        int i = 0;
        for (Node n : page.getChildren()) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, n);
            f.setToValue(1);
            TranslateTransition s = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
            s.setToY(0);
            s.setInterpolator(SETTINGS_SPRING);
            ParallelTransition p = new ParallelTransition(f, s);
            p.setDelay(Duration.millis(150 + 40 * i++));
            p.play();
        }
    }

    private void closeChatMenu() {
        if (!isChatMenuOpen || chatMenuOverlay == null || chatMenuCard == null) return;
        isChatMenuOpen = false;
        StackPane overlay = chatMenuOverlay;
        StackPane morph = (StackPane) chatMenuCard.getChildren().get(0);
        javafx.geometry.Bounds isl = chatOptionsIsland.localToScene(chatOptionsIsland.getLayoutBounds());
        javafx.geometry.Bounds target = morph.sceneToLocal(isl);
        Rectangle clip = new Rectangle(0, 0, morph.getLayoutBounds().getWidth(), morph.getLayoutBounds().getHeight());
        clip.setArcWidth(40);
        clip.setArcHeight(40);
        morph.setClip(clip);
        StackPane host = (StackPane) chatMenuCard.lookup("#chat-menu-host");
        if (host != null) {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, host);
            f.setToValue(0);
            f.play();
        }
        Interpolator easeIn = edu.linkup.utils.Motion.EASE_IN_OUT;
        if (chatMenuAnim != null) chatMenuAnim.stop();
        chatMenuAnim = new Timeline(new KeyFrame(edu.linkup.utils.Motion.ui(280),
                new KeyValue(clip.xProperty(), target.getMinX(), easeIn),
                new KeyValue(clip.yProperty(), target.getMinY(), easeIn),
                new KeyValue(clip.widthProperty(), target.getWidth(), easeIn),
                new KeyValue(clip.heightProperty(), target.getHeight(), easeIn),
                new KeyValue(clip.arcWidthProperty(), target.getHeight(), easeIn),
                new KeyValue(clip.arcHeightProperty(), target.getHeight(), easeIn)));
        chatMenuAnim.setOnFinished(e -> {
            chatOptionsIsland.setOpacity(1);
            rootStack.getChildren().remove(overlay);
        });
        chatMenuAnim.play();
    }

    // ───────────────────────── сповіщення ─────────────────────────

    private void applyMute(edu.linkup.model.ChatHead chat, java.time.LocalDateTime until) {
        String arg = until == null ? null
                : until.getYear() > 9000 ? "forever"
                : until.atZone(java.time.ZoneId.systemDefault()).toInstant().toString();
        // одразу локально
        if (until == null) { mutedUntilById.remove(chat.getChatId()); mutedChatIds.remove(chat.getChatId()); }
        else { mutedUntilById.put(chat.getChatId(), until); mutedChatIds.add(chat.getChatId()); }
        chat.setMutedUntil(until);
        showToast(until == null ? tr("chatmenu.unmuted", "Сповіщення увімкнено") : tr("chatmenu.muted", "Сповіщення вимкнено"));
        new Thread(() -> {
            boolean ok = supabaseService.setChatMute(chat.getChatId(), arg);
            Platform.runLater(() -> {
                if (!ok) showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз."));
                loadSidebarContent();
            });
        }, "mute").start();
    }

    // ───────────────────────── діалог підтвердження ─────────────────────────

    /**
     * Скляний діалог підтвердження поверх застосунку.
     * checkText != null — додає галочку (наприклад, «також для співрозмовника»); її стан приходить у onConfirm.
     */
    private void showConfirm(String iconPath, String title, String text, String checkText, String confirmText,
                             boolean danger, java.util.function.Consumer<Boolean> onConfirm) {
        StackPane overlay = new StackPane();
        overlay.getStyleClass().add("lu-dialog-overlay");

        StackPane chip = new StackPane(GlassModal.icon(iconPath, "lu-dialog-chip-icon", 0.9));
        chip.getStyleClass().addAll("lu-dialog-chip", danger ? "lu-dialog-chip-danger" : "lu-dialog-chip-accent");
        Label t = new Label(title);
        t.getStyleClass().add("lu-dialog-title");
        t.setWrapText(true);
        Label d = new Label(text);
        d.getStyleClass().add("lu-dialog-text");
        d.setWrapText(true);
        VBox body = new VBox(10, chip, t, d);
        body.setAlignment(Pos.CENTER);

        CheckBox check = null;
        if (checkText != null) {
            check = new CheckBox(checkText);
            check.getStyleClass().add("lu-dialog-check");
            body.getChildren().add(check);
        }
        final CheckBox fCheck = check;

        Button cancel = new Button(tr("common.cancel", "Скасувати"));
        cancel.getStyleClass().add("lu-dialog-ghost");
        Button ok = new Button(confirmText);
        ok.getStyleClass().add(danger ? "lu-dialog-danger" : "lu-dialog-primary");
        cancel.setMaxWidth(Double.MAX_VALUE);
        ok.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(cancel, Priority.ALWAYS);
        HBox.setHgrow(ok, Priority.ALWAYS);
        HBox buttons = new HBox(10, cancel, ok);
        buttons.setPadding(new Insets(8, 0, 0, 0));
        body.getChildren().add(buttons);

        GlassPane glass = new GlassPane();
        glass.setCornerRadius(24);
        body.setPadding(new Insets(24, 24, 20, 24));
        StackPane card = new StackPane(glass, body);
        card.getStyleClass().addAll("settings-panel", "lu-dialog-card");
        card.setMaxSize(360, Region.USE_PREF_SIZE);
        card.setPrefWidth(360);
        overlay.getChildren().add(card);

        Runnable close = () -> {
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
            s.setToX(0.92); s.setToY(0.92);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
            f.setToValue(0);
            ParallelTransition p = new ParallelTransition(s, f);
            p.setOnFinished(e -> rootStack.getChildren().remove(overlay));
            p.play();
        };
        cancel.setOnAction(e -> close.run());
        ok.setOnAction(e -> { close.run(); onConfirm.accept(fCheck != null && fCheck.isSelected()); });
        overlay.setOnMouseClicked(e -> { if (e.getTarget() == overlay) close.run(); });
        overlay.setOnKeyPressed(e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) close.run();
            if (e.getCode() == javafx.scene.input.KeyCode.ENTER) ok.fire();
        });

        int idx = lockOverlay != null ? rootStack.getChildren().indexOf(lockOverlay) : -1;
        if (idx >= 0) rootStack.getChildren().add(idx, overlay); else rootStack.getChildren().add(overlay);
        overlay.applyCss();
        overlay.layout();

        overlay.setOpacity(0);
        card.setScaleX(0.88);
        card.setScaleY(0.88);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
        f.setToValue(1);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(SETTINGS_SPRING);
        new ParallelTransition(f, s).play();
        Platform.runLater(ok::requestFocus);
    }

    // ───────────────────────── очистити / видалити ─────────────────────────

    private void confirmClearHistory(edu.linkup.model.ChatHead chat) {
        boolean priv = "private".equals(chat.getType());
        String name = chat.getName() != null ? chat.getName() : "";
        showConfirm(IC_CLEAR, tr("chatmenu.clear_title", "Очистити історію?"),
                priv ? tr("chatmenu.clear_text_private", "Усі повідомлення цього чату зникнуть у вас.")
                        : tr("chatmenu.clear_text_group", "Повідомлення зникнуть лише у вас — в інших учасників вони лишаться."),
                priv ? edu.linkup.utils.I18n.f("chatmenu.clear_both", "Також видалити для {0}", name) : null,
                tr("chatmenu.clear_btn", "Очистити"), true,
                both -> {
                    new Thread(() -> {
                        boolean ok = supabaseService.clearChatHistory(chat.getChatId(), both);
                        Platform.runLater(() -> {
                            if (!ok) { showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.")); return; }
                            if (currentChatHead != null && chat.getChatId().equals(currentChatHead.getChatId())) wipeChatOnScreen();
                            saveLocalMessagesCache(chat.getChatId(), new ArrayList<>());
                            showToast(tr("chatmenu.cleared", "Історію очищено"));
                            loadSidebarContent();
                        });
                    }, "clear-history").start();
                });
    }

    /** Повідомлення плавно зникають знизу вгору, лишається порожній чат. */
    private void wipeChatOnScreen() {
        exitSelectionMode();
        List<Node> rows = new ArrayList<>();
        for (Node n : messagesContainer.getChildren()) if (n.getStyleClass().contains("msg-row")) rows.add(n);
        ParallelTransition all = new ParallelTransition();
        int i = 0;
        for (int k = rows.size() - 1; k >= 0; k--) {
            Node r = rows.get(k);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, r);
            f.setToValue(0);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, r);
            t.setByY(-12);
            ParallelTransition p = new ParallelTransition(f, t);
            p.setDelay(Duration.millis(Math.min(20 * i++, 300)));
            all.getChildren().add(p);
        }
        all.setOnFinished(e -> {
            messagesContainer.getChildren().removeAll(rows);
            loadedMessagesMap.clear();
            displayedMessageCount = 0;
            showEmptyChatPlaceholder();
        });
        all.play();
    }

    private void confirmDeleteChat(edu.linkup.model.ChatHead chat) {
        boolean multi = chat.isGroup() || chat.isChannel();
        boolean owner = "owner".equals(chat.getMyRole());
        String title, text, btn;
        if (!multi) {
            title = tr("chatmenu.delete_title", "Видалити чат?");
            text = edu.linkup.utils.I18n.f("chatmenu.delete_text", "Чат з {0} і всі повідомлення буде видалено для вас обох.", chat.getName());
            btn = tr("chatmenu.delete_btn", "Видалити");
        } else if (owner) {
            title = chat.isChannel() ? tr("chatmenu.delete_channel_title", "Видалити канал?") : tr("chatmenu.delete_group_title", "Видалити групу?");
            text = tr("chatmenu.delete_multi_text", "Його буде видалено для всіх учасників разом з усіма повідомленнями.");
            btn = tr("chatmenu.delete_btn", "Видалити");
        } else {
            title = chat.isChannel() ? tr("chatmenu.leave_channel_title", "Покинути канал?") : tr("chatmenu.leave_group_title", "Покинути групу?");
            text = tr("chatmenu.leave_text", "Ви більше не отримуватимете звідти повідомлень.");
            btn = tr("chat_info.leave", "Покинути");
        }
        showConfirm(multi && !owner ? IC_LEAVE : IC_TRASH, title, text, null, btn, true, x -> {
            new Thread(() -> {
                boolean ok = multi && !owner ? supabaseService.leaveChat(chat.getChatId()) : supabaseService.deleteChat(chat.getChatId());
                Platform.runLater(() -> {
                    if (!ok) { showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.")); return; }
                    saveLocalMessagesCache(chat.getChatId(), new ArrayList<>());
                    if (chat.isSecret()) edu.linkup.utils.SecretVault.forget(chat.getChatId());
                    closeCurrentChatView();
                    loadSidebarContent();
                });
            }, "delete-chat").start();
        });
    }

    /** Закрити відкритий чат і показати заглушку. */
    private void closeCurrentChatView() {
        if (voiceRec != null) cancelVoiceRecording();
        leaveSecretMode(false);
        exitSelectionMode();
        keepPolling = false;
        currentPollingSession++;
        currentChatHead = null;
        currentChatPartner = null;
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, chatContainer);
        f.setToValue(0);
        f.setOnFinished(e -> {
            chatContainer.setVisible(false);
            chatContainer.setOpacity(1);
            chatInputPanel.setVisible(false);
            placeholderContainer.setVisible(true);
            setupPlaceholderAnimations();
        });
        f.play();
    }

    // ───────────────────────── поділитися ─────────────────────────

    private static String enc(String s) {
        return java.net.URLEncoder.encode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static String dec(String s) {
        try { return java.net.URLDecoder.decode(s == null ? "" : s, java.nio.charset.StandardCharsets.UTF_8); } catch (Exception e) { return s; }
    }

    /** Вміст повідомлення-контакту: CONTACT:id|ім'я|email|аватар|тег (поля url-кодовані). */
    private String contactPayload(edu.linkup.model.ChatHead chat) {
        return "CONTACT:" + enc(chat.getPartnerId()) + "|" + enc(chat.getName()) + "|" + enc(chat.getPartnerEmail())
                + "|" + enc(chat.getAvatarUrl()) + "|";
    }

    /** Вікно вибору чату, куди надіслати контакт (або посилання на канал). */
    private void openSharePicker(edu.linkup.model.ChatHead what) {
        boolean channel = what.isChannel();
        String payload = channel
                ? "📢 " + what.getName() + " — @" + what.getHandle()
                : contactPayload(what);

        StackPane overlay = new StackPane();
        overlay.getStyleClass().add("lu-dialog-overlay");

        Label title = new Label(channel ? tr("chatmenu.share_channel", "Поділитися каналом") : tr("chatmenu.share_contact", "Поділитися контактом"));
        title.getStyleClass().add("lu-dialog-title");
        Label sub = new Label(tr("chatmenu.share_pick", "Оберіть чат, куди надіслати"));
        sub.getStyleClass().add("lu-dialog-text");

        TextField search = new TextField();
        search.setPromptText(tr("main.search_prompt", "Пошук…"));
        search.getStyleClass().add("lu-dialog-search");

        VBox list = new VBox(2);
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("lu-dialog-scroll");
        scroll.setPrefHeight(320);

        Button cancel = new Button(tr("common.cancel", "Скасувати"));
        cancel.getStyleClass().add("lu-dialog-ghost");
        cancel.setMaxWidth(Double.MAX_VALUE);

        VBox body = new VBox(10, title, sub, search, scroll, cancel);
        body.setPadding(new Insets(22, 20, 18, 20));
        GlassPane glass = new GlassPane();
        glass.setCornerRadius(24);
        StackPane card = new StackPane(glass, body);
        card.getStyleClass().addAll("settings-panel", "lu-dialog-card");
        card.setMaxSize(380, Region.USE_PREF_SIZE);
        card.setPrefWidth(380);
        overlay.getChildren().add(card);

        Runnable close = () -> {
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
            s.setToX(0.92); s.setToY(0.92);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
            f.setToValue(0);
            ParallelTransition p = new ParallelTransition(s, f);
            p.setOnFinished(e -> rootStack.getChildren().remove(overlay));
            p.play();
        };
        cancel.setOnAction(e -> close.run());
        overlay.setOnMouseClicked(e -> { if (e.getTarget() == overlay) close.run(); });
        overlay.setOnKeyPressed(e -> { if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) close.run(); });

        Runnable render = () -> {
            list.getChildren().clear();
            String q = search.getText() == null ? "" : search.getText().trim().toLowerCase();
            for (edu.linkup.model.ChatHead c : lastSidebarChats) {
                if (c.getChatId() == null || c.getChatId().equals(what.getChatId())) continue;
                if (c.isChannel() && !c.canManage()) continue;   // у чужий канал писати не можна
                if ("private".equals(c.getType()) && what.getPartnerId() != null && what.getPartnerId().equals(c.getPartnerId())) continue;
                String name = c.getName() != null ? c.getName() : "";
                if (!q.isEmpty() && !name.toLowerCase().contains(q)) continue;
                Squircle av = new Squircle(18);
                applyChatAvatar(av, c);
                Label n = new Label(name);
                n.getStyleClass().add("create-item-title");
                Label k = new Label(c.isChannel() ? tr("chat_info.channel", "Канал") : c.isGroup() ? tr("chat_info.group", "Група") : tr("chatmenu.private_chat", "Особистий чат"));
                k.getStyleClass().add("create-item-desc");
                HBox row = new HBox(12, av, new VBox(0, n, k));
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("lu-pick-row");
                row.setOnMouseClicked(e -> {
                    close.run();
                    new Thread(() -> {
                        String id = supabaseService.sendMessageToChat(c.getChatId(), currentUser.getId(), payload, null);
                        Platform.runLater(() -> showToast(id != null
                                ? edu.linkup.utils.I18n.f("chatmenu.shared_to", "Надіслано в «{0}»", name)
                                : tr("common.send_error", "Помилка відправки")));
                    }, "share").start();
                });
                list.getChildren().add(row);
            }
            if (list.getChildren().isEmpty()) {
                Label empty = new Label(tr("search.no_results", "Нічого не знайдено"));
                empty.getStyleClass().add("lu-dialog-text");
                empty.setPadding(new Insets(20));
                list.getChildren().add(empty);
            }
        };
        search.textProperty().addListener((o, a, b) -> render.run());
        render.run();

        int idx = lockOverlay != null ? rootStack.getChildren().indexOf(lockOverlay) : -1;
        if (idx >= 0) rootStack.getChildren().add(idx, overlay); else rootStack.getChildren().add(overlay);
        overlay.applyCss();
        overlay.layout();
        overlay.setOpacity(0);
        card.setScaleX(0.9);
        card.setScaleY(0.9);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
        f.setToValue(1);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(SETTINGS_SPRING);
        new ParallelTransition(f, s).play();
        GlassModal.cascade(list.getChildren().subList(0, Math.min(8, list.getChildren().size())), 120);
        Platform.runLater(search::requestFocus);
    }

    /** Картка контакту в чаті. */
    private Node buildContactCard(String content, boolean isMyMessage) {
        String[] p = content.substring("CONTACT:".length()).split("\\|", -1);
        String userId = p.length > 0 ? dec(p[0]) : "";
        String name = p.length > 1 ? dec(p[1]) : "";
        String email = p.length > 2 ? dec(p[2]) : "";
        String avatar = p.length > 3 ? dec(p[3]) : "";

        Squircle av = new Squircle(22);
        if (!avatar.isBlank()) loadAvatarAsync(avatar, av, name);
        else av.setFill(initialsPattern(userId, name.isBlank() ? "?" : name));
        Label n = new Label(name.isBlank() ? tr("common.user", "Користувач") : name);
        n.getStyleClass().add("contact-card-name");
        Label kind = new Label("👤 " + tr("chatmenu.contact", "Контакт"));
        kind.getStyleClass().add("contact-card-sub");
        HBox top = new HBox(12, av, new VBox(2, n, kind));
        top.setAlignment(Pos.CENTER_LEFT);

        VBox card = new VBox(10, top);
        card.getStyleClass().addAll("contact-card", isMyMessage ? "contact-card-sent" : "contact-card-received");
        boolean isMe = currentUser != null && userId.equals(currentUser.getId());
        if (!email.isBlank() && !isMe) {
            Button open = new Button(tr("chatmenu.contact_open", "Переглянути профіль"));
            open.getStyleClass().add("contact-card-btn");
            open.setMaxWidth(Double.MAX_VALUE);
            open.setOnAction(e -> openUserProfile(email));
            card.getChildren().add(open);
        }
        card.setMinWidth(230);
        return card;
    }

    // ───────────────────────── вибір повідомлень ─────────────────────────

    private boolean selectionMode = false;
    private final java.util.LinkedHashSet<String> selectedIds = new java.util.LinkedHashSet<>();
    private HBox selectionBar;
    private Label selectionCountLabel;
    private Button selectionDeleteBtn, selectionCopyBtn;
    private javafx.event.EventHandler<javafx.scene.input.MouseEvent> selectionFilter;
    private javafx.event.EventHandler<javafx.scene.input.ContextMenuEvent> selectionMenuFilter;

    private HBox rowOf(Node n) {
        while (n != null && n != messagesContainer) {
            if (n instanceof HBox h && h.getStyleClass().contains("msg-row") && h.getUserData() instanceof Message) return h;
            n = n.getParent();
        }
        return null;
    }

    private void enterSelectionMode(Message first) {
        if (selectionMode || currentChatHead == null || messagesContainer == null) return;
        selectionMode = true;
        selectedIds.clear();
        if (reactionPopup != null) reactionPopup.hide();

        selectionFilter = e -> {
            HBox row = rowOf(e.getPickResult() != null ? e.getPickResult().getIntersectedNode() : null);
            e.consume();
            if (row == null || e.getEventType() != javafx.scene.input.MouseEvent.MOUSE_CLICKED || e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
            toggleRowSelection(row);
        };
        selectionMenuFilter = javafx.event.Event::consume;
        messagesContainer.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, selectionFilter);
        messagesContainer.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_CLICKED, selectionFilter);
        messagesContainer.addEventFilter(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, selectionFilter);
        messagesContainer.addEventFilter(javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, selectionMenuFilter);

        // Кружечки-позначки біля кожного повідомлення
        int i = 0;
        for (Node n : messagesContainer.getChildren()) {
            if (!(n instanceof HBox row) || !row.getStyleClass().contains("msg-row") || !(row.getUserData() instanceof Message)) continue;
            StackPane check = selectionCheck();
            row.getChildren().add(0, check);
            if (row.getAlignment() == Pos.CENTER_RIGHT || row.getAlignment() == Pos.BOTTOM_RIGHT || row.getAlignment() == Pos.TOP_RIGHT) {
                Region push = new Region();
                push.setId("sel-push");
                HBox.setHgrow(push, Priority.ALWAYS);
                row.getChildren().add(1, push);
            }
            check.setScaleX(0); check.setScaleY(0);
            ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, check);
            s.setToX(1); s.setToY(1);
            s.setInterpolator(SETTINGS_SPRING);
            s.setDelay(Duration.millis(Math.min(12 * i++, 200)));
            s.play();
        }
        showSelectionBar();
        if (first != null) {
            HBox row = findMessageRow(first.getId());
            if (row != null) toggleRowSelection(row);
        }
        updateSelectionBar();
        rootStack.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, selectionKeys);
    }

    private final javafx.event.EventHandler<javafx.scene.input.KeyEvent> selectionKeys = e -> {
        if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE && selectionMode) { exitSelectionMode(); e.consume(); }
    };

    private StackPane selectionCheck() {
        SVGPath tick = GlassModal.icon("M21.53 7.28L9.53 19.28A0.75 0.75 0 0 1 8.47 19.28L3.22 14.03A0.75 0.75 0 0 1 4.28 12.97L9 17.69L20.47 6.22A0.75 0.75 0 0 1 21.53 7.28Z", "sel-check-tick", 0.62);
        StackPane c = new StackPane(tick);
        c.setId("sel-check");
        c.getStyleClass().add("sel-check");
        c.setMinSize(22, 22);
        c.setMaxSize(22, 22);
        HBox.setMargin(c, new Insets(0, 6, 0, 0));
        return c;
    }

    private void toggleRowSelection(HBox row) {
        Message m = (Message) row.getUserData();
        if (m.getId() == null) return;
        boolean on = !selectedIds.contains(m.getId());
        if (on) selectedIds.add(m.getId()); else selectedIds.remove(m.getId());
        row.getStyleClass().remove("msg-row-selected");
        if (on) row.getStyleClass().add("msg-row-selected");
        Node check = row.lookup("#sel-check");
        if (check != null) {
            check.getStyleClass().remove("sel-check-on");
            if (on) check.getStyleClass().add("sel-check-on");
            ScaleTransition a = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, check);
            a.setToX(0.8); a.setToY(0.8);
            ScaleTransition b = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, check);
            b.setToX(1); b.setToY(1);
            b.setInterpolator(SETTINGS_SPRING);
            new SequentialTransition(a, b).play();
        }
        updateSelectionBar();
    }

    private List<Message> selectedMessages() {
        List<Message> out = new ArrayList<>();
        for (Node n : messagesContainer.getChildren()) {
            if (n.getUserData() instanceof Message m && m.getId() != null && selectedIds.contains(m.getId())) out.add(m);
        }
        out.sort(java.util.Comparator.comparing(m -> m.getTimestamp() != null ? m.getTimestamp() : java.time.LocalDateTime.MIN));
        return out;
    }

    private void showSelectionBar() {
        StackPane headerHost = chatHeaderPanel != null && chatHeaderPanel.getParent() instanceof StackPane sp ? sp : null;
        if (headerHost == null) return;

        Button close = new Button();
        close.setGraphic(GlassModal.icon(IC_CLOSE, "svg-path", 0.8));
        close.getStyleClass().add("icon-button");
        close.setOnAction(e -> exitSelectionMode());
        selectionCountLabel = new Label();
        selectionCountLabel.getStyleClass().add("sel-bar-count");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        selectionCopyBtn = new Button(tr("chatmenu.sel_copy", "Копіювати"), GlassModal.icon(IC_COPY, "sel-bar-icon", 0.7));
        selectionCopyBtn.getStyleClass().add("sel-bar-btn");
        selectionCopyBtn.setOnAction(e -> copySelected());
        selectionDeleteBtn = new Button(tr("chatmenu.delete_btn", "Видалити"), GlassModal.icon(IC_TRASH, "sel-bar-icon-danger", 0.7));
        selectionDeleteBtn.getStyleClass().addAll("sel-bar-btn", "sel-bar-btn-danger");
        selectionDeleteBtn.setOnAction(e -> deleteSelected());

        selectionBar = new HBox(10, close, selectionCountLabel, spacer, selectionCopyBtn, selectionDeleteBtn);
        selectionBar.setAlignment(Pos.CENTER_LEFT);
        selectionBar.getStyleClass().addAll("ui-island", "sel-bar");
        selectionBar.setMaxHeight(56);
        selectionBar.setMinHeight(56);
        selectionBar.setMaxWidth(Double.MAX_VALUE);
        StackPane.setAlignment(selectionBar, Pos.CENTER);
        StackPane.setMargin(selectionBar, new Insets(4, 20, 4, 0));
        headerHost.getChildren().add(selectionBar);

        selectionBar.setOpacity(0);
        selectionBar.setTranslateY(-14);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, selectionBar);
        f.setToValue(1);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, selectionBar);
        t.setToY(0);
        t.setInterpolator(SETTINGS_SPRING);
        new ParallelTransition(f, t).play();
    }

    private void updateSelectionBar() {
        if (selectionBar == null) return;
        int total = selectedIds.size();
        long mine = selectedMessages().stream().filter(this::isMessageFromMe).count();
        selectionCountLabel.setText(total == 0 ? tr("chatmenu.sel_hint", "Оберіть повідомлення")
                : edu.linkup.utils.I18n.f("chatmenu.sel_count", "Вибрано: {0}", total));
        selectionCopyBtn.setDisable(total == 0);
        selectionDeleteBtn.setDisable(mine == 0);
        selectionDeleteBtn.setText(mine > 0 && mine < total
                ? edu.linkup.utils.I18n.f("chatmenu.sel_delete_mine", "Видалити свої ({0})", mine)
                : tr("chatmenu.delete_btn", "Видалити"));
    }

    private void exitSelectionMode() {
        if (!selectionMode) return;
        selectionMode = false;
        selectedIds.clear();
        if (messagesContainer != null) {
            messagesContainer.removeEventFilter(javafx.scene.input.MouseEvent.MOUSE_PRESSED, selectionFilter);
            messagesContainer.removeEventFilter(javafx.scene.input.MouseEvent.MOUSE_CLICKED, selectionFilter);
            messagesContainer.removeEventFilter(javafx.scene.input.MouseEvent.MOUSE_DRAGGED, selectionFilter);
            messagesContainer.removeEventFilter(javafx.scene.input.ContextMenuEvent.CONTEXT_MENU_REQUESTED, selectionMenuFilter);
            for (Node n : messagesContainer.getChildren()) {
                if (!(n instanceof HBox row)) continue;
                row.getStyleClass().remove("msg-row-selected");
                Node check = row.lookup("#sel-check");
                if (check != null && check.getParent() == row) {
                    ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, check);
                    s.setToX(0); s.setToY(0);
                    s.setOnFinished(e -> row.getChildren().removeIf(c -> c == check || "sel-push".equals(c.getId())));
                    s.play();
                }
            }
        }
        rootStack.removeEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, selectionKeys);
        if (selectionBar != null) {
            HBox bar = selectionBar;
            selectionBar = null;
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, bar);
            f.setToValue(0);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, bar);
            t.setToY(-10);
            ParallelTransition p = new ParallelTransition(f, t);
            p.setOnFinished(e -> { if (bar.getParent() instanceof Pane pp) pp.getChildren().remove(bar); });
            p.play();
        }
    }

    private void copySelected() {
        StringBuilder sb = new StringBuilder();
        for (Message m : selectedMessages()) {
            String c = m.getContent();
            if (c == null) continue;
            String line = c.startsWith("CONTACT:") || c.startsWith("STICKER:") || c.startsWith("IMAGE:") || c.startsWith("WEBP:")
                    || c.startsWith("VIDEO:") || c.startsWith("AUDIO:") || c.startsWith("VOICE:") || c.startsWith("FILE:")
                    ? buildNotificationPreview(c) : edu.linkup.utils.ServiceContent.plainText(c);
            if (sb.length() > 0) sb.append("\n\n");
            sb.append(line);
        }
        javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
        cc.putString(sb.toString());
        javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
        showToast(tr("toast.copied", "Скопійовано"));
        exitSelectionMode();
    }

    private void deleteSelected() {
        List<Message> mine = selectedMessages().stream().filter(this::isMessageFromMe).collect(java.util.stream.Collectors.toList());
        if (mine.isEmpty()) return;
        showConfirm(IC_TRASH,
                edu.linkup.utils.I18n.f("chatmenu.sel_delete_title", "Видалити повідомлення ({0})?", mine.size()),
                tr("chatmenu.sel_delete_text", "Їх буде видалено для всіх учасників чату."),
                null, tr("chatmenu.delete_btn", "Видалити"), true, x -> {
                    List<HBox> rows = new ArrayList<>();
                    for (Message m : mine) { HBox r = findMessageRow(m.getId()); if (r != null) rows.add(r); }
                    exitSelectionMode();
                    int i = 0;
                    for (HBox r : rows) {
                        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, r);
                        f.setToValue(0);
                        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, r);
                        s.setToX(0.9); s.setToY(0.9);
                        ParallelTransition p = new ParallelTransition(f, s);
                        p.setDelay(Duration.millis(40 * i++));
                        p.setOnFinished(e -> {
                            messagesContainer.getChildren().remove(r);
                            if (r.getUserData() instanceof Message m) { loadedMessagesMap.remove(m.getId()); recentlyDeletedIds.add(m.getId()); }
                        });
                        p.play();
                    }
                    displayedMessageCount = Math.max(0, displayedMessageCount - mine.size());
                    new Thread(() -> {
                        int failed = 0;
                        for (Message m : mine) if (!supabaseService.deleteMessage(m.getId(), currentUser.getId())) failed++;
                        final int f = failed;
                        Platform.runLater(() -> {
                            if (f > 0) { showToast(tr("msg.delete_error", "Не вдалося видалити повідомлення із сервера.")); loadChatHistory(); }
                            else showToast(edu.linkup.utils.I18n.f("chatmenu.sel_deleted", "Видалено: {0}", mine.size()));
                        });
                    }, "delete-selected").start();
                });
    }



    // ───────────────────────── шапка сайдбару ─────────────────────────

    private void setupRail() {
        rail = new edu.linkup.controller.chat.SideRail(railTabs, filterChips, lblSideTitle, chatListPage, settingsPage,
                new edu.linkup.controller.chat.SideRail.Host() {
                    @Override public void rebuildList() {
                        boolean chats = rail == null || rail.tab() == edu.linkup.controller.chat.SideRail.Tab.CHATS;
                        storiesSlot.setVisible(chats);
                        storiesSlot.setManaged(chats);
                        rebuildSidebar();
                    }
                    @Override public void editFolder(edu.linkup.utils.ChatFolders.Folder f) { openFolder(f); }
                    @Override public void deleteFolder(edu.linkup.utils.ChatFolders.Folder f) {
                        edu.linkup.controller.chat.FolderSheet.confirmDelete(sheets, () -> removeFolder(f));
                    }
                    @Override public void beforeTabChange() {
                        if (searchExpanded) exitSearch();
                        if (isNewsOpen) toggleNewsPanel();
                        if (isCreateOpen) closeCreateMenu();
                        if (isPeekOpen && !peekDocked) closeProfilePeek();
                        // У широкому вікні чат лишається поруч зі списком — тож і після звуження видно його
                        if (rootStack.getWidth() < edu.linkup.utils.Design.ONE_COLUMN) chatOnScreen = false;
                        applyColumns();
                    }
                });
        if (settingsMeCard != null) settingsMeCard.setOnMouseClicked(e -> toggleSelfPeek());
        chatListContainer.getChildren().addListener((javafx.collections.ListChangeListener<Node>) c ->
                edu.linkup.controller.chat.SideRail.decorateRows(chatListContainer.getChildren()));
        chatContainer.visibleProperty().addListener((o, a, b) -> { chatOnScreen = b; applyColumns(); });
        Platform.runLater(this::applyColumns);
        setupStories();
        edu.linkup.utils.RemoteConfig.setOnChange(() -> {
            applyTranslations();
            showFolders();
            if (currentChatHead != null) updateCallButtons(currentChatHead);
        });
        if (attachBtn != null) attachBtn.setOnContextMenuRequested(e -> { showAttachMenu(); e.consume(); });
    }

    /** Висота рядка історій: під час пошуку він згортається до нуля. */
    private static final double STORIES_H = 86;

    private void setupStories() {
        storiesSlot.setMinHeight(STORIES_H);
        storiesSlot.setMaxHeight(STORIES_H);
        storiesRow = new edu.linkup.controller.chat.StoriesRow(storiesSlot, new edu.linkup.controller.chat.StoriesRow.Host() {
            @Override public void avatar(Squircle t, String id, String name, String url) { storyAvatar(t, id, name, url); }
            @Override public String myId() { return currentUser != null ? currentUser.getId() : ""; }
            @Override public String myName() { return currentUser != null ? currentUser.getFirstName() : ""; }
            @Override public String myAvatar() { return currentUser != null ? currentUser.getAvatarUrl() : null; }
            @Override public void add() {
                edu.linkup.controller.chat.StoryComposer.open(sheets, rootStack.getScene().getWindow(), () -> storiesRow.refresh(true));
            }
            @Override public void open(List<edu.linkup.utils.Stories.Author> authors, int index) {
                edu.linkup.controller.chat.StoryViewer.open(rootStack, authors, index, new edu.linkup.controller.chat.StoryViewer.Host() {
                    @Override public Runnable sheet(VBox body, double width) { return showGlassSheet(body, width); }
                    @Override public void toast(String text) { showToast(text); }
                    @Override public void avatar(Squircle t, String id, String name, String url) { storyAvatar(t, id, name, url); }
                    @Override public void changed(boolean reload) { if (reload) storiesRow.refresh(true); else storiesRow.repaint(); }
                });
            }
        });
    }

    private void storyAvatar(Squircle target, String id, String name, String url) {
        target.setFill(initialsPattern(id, name));
        if (url != null && !url.isBlank()) loadAvatarAsync(url, target);
    }

    // ── папки ──

    /** Перемалювати вкладки папок; вимкнені на сервері — не показуємо. */
    private void showFolders() {
        if (rail == null || currentUser == null) return;
        boolean on = edu.linkup.utils.RemoteConfig.on(edu.linkup.utils.RemoteConfig.FOLDERS);
        List<edu.linkup.utils.ChatFolders.Folder> list = on ? edu.linkup.utils.ChatFolders.list(currentUser.getId()) : List.of();
        rail.setFolders(list, on && list.size() < edu.linkup.utils.ChatFolders.MAX);
    }

    private void openFolder(edu.linkup.utils.ChatFolders.Folder folder) {
        edu.linkup.controller.chat.FolderSheet.open(sheets, folder, lastSidebarChats, f -> {
            edu.linkup.utils.ChatFolders.save(currentUser.getId(), f);
            showFolders();
        }, () -> removeFolder(folder));
    }

    private void removeFolder(edu.linkup.utils.ChatFolders.Folder folder) {
        edu.linkup.utils.ChatFolders.remove(currentUser.getId(), folder.id);
        showFolders();
    }

    // ── «непрочитане» ──

    private javafx.scene.control.MenuItem unreadItem(ChatHead chat) {
        boolean unread = chat.looksUnread();
        javafx.scene.control.MenuItem item = new javafx.scene.control.MenuItem(unread
                ? tr("context.mark_read", "Позначити прочитаним") : tr("context.mark_unread", "Позначити непрочитаним"));
        item.getStyleClass().add("menu-item");
        SVGPath icon = new SVGPath();
        icon.setContent(IC_UNREAD);
        icon.getStyleClass().add("svg-path-secondary");
        icon.setScaleX(0.85);
        icon.setScaleY(0.85);
        StackPane box = new StackPane(icon);
        box.setPrefSize(20, 20);
        item.setGraphic(box);
        item.setOnAction(e -> markChatUnread(chat, !unread));
        return item;
    }

    private void markChatUnread(ChatHead chat, boolean unread) {
        int count = chat.getUnreadCount();
        boolean marked = chat.isMarkedUnread();
        chat.setMarkedUnread(unread);
        if (!unread) chat.setUnreadCount(0);
        rebuildSidebar();
        rail.countUnread(lastSidebarChats);
        new Thread(() -> {
            if (count > 0 && !unread) supabaseService.markMessagesAsRead(chat.getChatId(), currentUser.getId());
            boolean ok = marked == unread || supabaseService.markUnread(chat.getChatId(), unread);
            if (ok) return;
            Platform.runLater(() -> {
                chat.setMarkedUnread(marked);
                rebuildSidebar();
                rail.countUnread(lastSidebarChats);
                showToast(tr("context.mark_error", "Не вдалося позначити чат"));
            });
        }, "mark-unread").start();
    }

    // ── опитування ──

    private boolean canPoll(ChatHead chat) {
        return chat != null && !chat.isSecret() && !isBotChat(chat) && attachBtn != null && attachBtn.isVisible()
                && chatInputPanel.isVisible() && edu.linkup.utils.RemoteConfig.on(edu.linkup.utils.RemoteConfig.POLLS);
    }

    private void openPollEditor() {
        ChatHead chat = currentChatHead;
        if (chat == null) return;
        edu.linkup.controller.chat.PollEditor.open(sheets, content -> {
            if (isChatOpen(chat.getChatId())) sendFileMessage(content);
            else outboxView().send(chat.getChatId(), content, null, null);
        });
    }

    /** Правий клік по скріпці: файл або опитування. Звичайний клік одразу відкриває вибір файлу. */
    private void showAttachMenu() {
        if (attachBtn.isDisabled()) return;
        javafx.scene.control.MenuItem file = new javafx.scene.control.MenuItem(tr("file.send_title", "Надіслати файл"));
        file.setOnAction(e -> onAttachFile());
        javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu(file);
        menu.getStyleClass().add("context-menu");
        if (canPoll(currentChatHead)) {
            javafx.scene.control.MenuItem poll = new javafx.scene.control.MenuItem(tr("poll.new", "Нове опитування"));
            poll.setOnAction(e -> openPollEditor());
            menu.getItems().add(poll);
        }
        menu.show(attachBtn, javafx.geometry.Side.TOP, 0, -6);
    }

    // ── оголошення від команди ──

    private void showBanner() {
        if (bannerSlot == null) return;
        edu.linkup.utils.RemoteRules.Banner b = edu.linkup.utils.RemoteConfig.banner();
        String text = b == null ? null : b.text(edu.linkup.utils.LanguageManager.getInstance().getCurrentLang());
        bannerSlot.setVisible(text != null);
        bannerSlot.setManaged(text != null);
        bannerSlot.getChildren().clear();
        if (text == null) return;
        Label l = new Label(text);
        l.setWrapText(true);
        l.setMinHeight(Region.USE_PREF_SIZE);
        l.getStyleClass().add("server-banner-text");
        HBox.setHgrow(l, Priority.ALWAYS);
        SVGPath x = new SVGPath();
        x.setContent(IC_CLOSE);
        x.getStyleClass().add("server-banner-close");
        x.setScaleX(0.6);
        x.setScaleY(0.6);
        Button close = new Button();
        close.setGraphic(x);
        close.getStyleClass().add("server-banner-btn");
        close.setAccessibleText(tr("common.close", "Закрити"));
        close.setOnAction(e -> { edu.linkup.utils.RemoteConfig.closeBanner(b.id()); showBanner(); });
        HBox box = new HBox(6, l, close);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("server-banner");
        bannerSlot.setMinHeight(Region.USE_PREF_SIZE);
        if (b.warn()) box.getStyleClass().add("server-banner-warn");
        bannerSlot.getChildren().add(box);
    }

    @FXML
    private void openAppReport() {
        edu.linkup.controller.chat.ReportSheet.app(sheets);
    }

    /** Показати список наново з уже відомих даних (зміна вкладки або фільтра). */
    private void rebuildSidebar() {
        List<Node> nodes = buildSidebarNodesList(lastSidebarChats, otherUsersCache);
        for (Node n : nodes) {
            n.setOpacity(1);
            n.setTranslateY(0);
            if (n.getUserData() instanceof edu.linkup.model.ChatHead c && currentChatHead != null
                    && c.getChatId() != null && c.getChatId().equals(currentChatHead.getChatId())
                    && !n.getStyleClass().contains("active-chat-item")) n.getStyleClass().add("active-chat-item");
        }
        chatListContainer.getChildren().setAll(nodes);
        ensureSidebarBots();
    }

    /** Вузьке вікно: зараз на екрані чат, а не список. */
    private boolean chatOnScreen;
    /** Рядок, з якого відкривають чат, — звідси він і розгортається в одній колонці. */
    private Node openingRow;

    private Node sidebarRowOf(edu.linkup.model.ChatHead chat) {
        if (chat == null || chat.getChatId() == null) return null;
        for (Node n : chatListContainer.getChildren())
            if (n.getUserData() instanceof edu.linkup.model.ChatHead c && chat.getChatId().equals(c.getChatId())) return n;
        return null;
    }

    /** Розкладка за шириною вікна: одна колонка, дві або три (з профілем праворуч). */
    private void applyColumns() {
        double w = rootStack != null ? rootStack.getWidth() : 0;
        if (w <= 0 || sidebarColumn == null || rightPaneArea == null) return;
        boolean one = w < edu.linkup.utils.Design.ONE_COLUMN;
        boolean list = !one || !chatOnScreen;
        boolean opens = one && chatOnScreen && sidebarColumn.isVisible() && !rightPaneArea.isVisible();
        boolean closes = one && !chatOnScreen && !sidebarColumn.isVisible() && rightPaneArea.isVisible();
        edu.linkup.controller.chat.ChatOpening.From from = opens
                ? edu.linkup.controller.chat.ChatOpening.capture(sidebarColumn, openingRow) : null;
        if (closes) edu.linkup.controller.chat.ChatOpening.finish();
        javafx.scene.image.ImageView chatShot = closes && !edu.linkup.utils.Motion.reduced() ? edu.linkup.utils.Shots.of(rightPaneArea) : null;
        sidebarColumn.setVisible(list);
        sidebarColumn.setManaged(list);
        rightPaneArea.setVisible(!one || chatOnScreen);
        rightPaneArea.setManaged(!one || chatOnScreen);
        double side = w >= 1500 ? edu.linkup.utils.Design.SIDEBAR_W_WIDE : edu.linkup.utils.Design.SIDEBAR_W;
        sidebarColumn.setMinWidth(side);
        sidebarColumn.setPrefWidth(side);
        sidebarColumn.setMaxWidth(one ? Double.MAX_VALUE : side);
        HBox.setHgrow(sidebarColumn, one ? Priority.ALWAYS : Priority.NEVER);
        btnChatBack.setVisible(one);
        btnChatBack.setManaged(one);
        if (isPeekOpen && peekDocked != (w >= edu.linkup.utils.Design.THREE_COLUMNS)) placePeekPanel();
        if (from != null) edu.linkup.controller.chat.ChatOpening.open(rootStack, rightPaneArea, from,
                edu.linkup.controller.chat.ChatOpening.background(sidebarColumn, fieldColor()));
        if (chatShot != null) edu.linkup.controller.chat.ChatOpening.close(rootStack, chatShot, sidebarRowOf(currentChatHead), sidebarColumn,
                edu.linkup.controller.chat.ChatOpening.background(sidebarColumn, fieldColor()));
    }

    @FXML
    protected void onChatBack() {
        chatOnScreen = false;
        applyColumns();
    }

    private void setupSidebarHeader() {
        if (meCard != null) {
            meCard.setOnMouseClicked(e -> {
                if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
                ScaleTransition a = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, meCard);
                a.setToX(0.97); a.setToY(0.97);
                ScaleTransition b = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, meCard);
                b.setToX(1); b.setToY(1);
                b.setInterpolator(SETTINGS_SPRING);
                new SequentialTransition(a, b).play();
                toggleSelfPeek();
            });
        }
        if (searchField == null) return;

        Runnable sync = () -> {
            boolean hasText = searchField.getText() != null && !searchField.getText().isEmpty();
            boolean focused = searchField.isFocused();
            if (searchClearBtn != null && searchClearBtn.isVisible() != hasText) {
                searchClearBtn.setVisible(hasText);
                searchClearBtn.setManaged(hasText);
                if (hasText) {
                    searchClearBtn.setScaleX(0.4); searchClearBtn.setScaleY(0.4);
                    ScaleTransition sc = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, searchClearBtn);
                    sc.setToX(1); sc.setToY(1);
                    sc.setInterpolator(SETTINGS_SPRING);
                    sc.play();
                }
            }
            if (searchKbdHint != null) {
                boolean show = !hasText && !focused;
                if (searchKbdHint.isVisible() != show) {
                    searchKbdHint.setVisible(show);
                    searchKbdHint.setManaged(show);
                }
            }
        };
        searchField.textProperty().addListener((o, a, b) -> sync.run());
        searchField.focusedProperty().addListener((o, a, b) -> sync.run());
        sync.run();

        if (searchClearBtn != null) searchClearBtn.setOnAction(e -> { searchField.clear(); searchField.requestFocus(); });
        if (searchCancelBtn != null) searchCancelBtn.setOnAction(e -> exitSearch());
        searchField.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) {
                exitSearch();
                e.consume();
            }
        });
        // Ctrl+K (⌘K на Mac) — швидкий перехід у пошук
        javafx.scene.input.KeyCombination ck = new javafx.scene.input.KeyCodeCombination(
                javafx.scene.input.KeyCode.K, javafx.scene.input.KeyCombination.SHORTCUT_DOWN);
        Runnable focusSearch = () -> { searchField.requestFocus(); searchField.selectAll(); };
        if (searchField.getScene() != null) searchField.getScene().getAccelerators().put(ck, focusSearch);
        searchField.sceneProperty().addListener((o, old, sc) -> {
            if (old != null) old.getAccelerators().remove(ck);
            if (sc != null) sc.getAccelerators().put(ck, focusSearch);
        });
        if (searchKbdHint != null) {
            boolean mac = System.getProperty("os.name", "").toLowerCase().contains("mac");
            searchKbdHint.setText(mac ? "⌘K" : "Ctrl K");
        }
    }

    /** Тег і колір аури у шапці сайдбару. */
    private void applyMyHeader(User user) {
        if (user == null) return;
        // Градієнт/шрифт імені в моїй картці
        if (usernameLabel != null) edu.linkup.utils.ProfileDecor.styleName(usernameLabel, user.getProfileStyle(), null);
        if (myTagLabel != null) {
            boolean has = user.getLinkTag() != null && !user.getLinkTag().isBlank();
            myTagLabel.setText(has ? "~" + user.getLinkTag() : "");
            myTagLabel.setVisible(has);
            myTagLabel.setManaged(has);
        }
        if (meAvatarRing != null) {
            String aura = safeColor(user.getAuraColor(), null);
            if (aura != null) meAvatarRing.setStyle("-fx-stroke: linear-gradient(to bottom right, derive(" + aura + ", 25%), " + aura + ");");
            else meAvatarRing.setStyle("");
        }
    }

    // ───────────────────────── мій профіль очима інших ─────────────────────────

    private void toggleSelfPeek() {
        if (isPeekOpen) { closeProfilePeek(); return; }
        openSelfPeek();
    }

    /** Картка «як мене бачать інші» виростає з власної картки в сайдбарі. */
    private void openSelfPeek() {
        if (profilePeekOverlay == null || profilePeekPane == null || profilePeekBox == null || currentUser == null || meCard == null) return;
        if (isNewsOpen) toggleNewsPanel();
        if (isCreateOpen) closeCreateMenu();
        if (isChatMenuOpen) closeChatMenu();
        peekSelf = true;
        buildSelfPeek(currentUser);
        showPeekPanel();

        // Свіжа версія профілю з сервера (раптом змінили на іншому пристрої)
        final long session = ++peekSession;
        final String id = currentUser.getId();
        Thread t = new Thread(() -> {
            User fresh = null;
            try { if (id != null) fresh = supabaseService.getUserById(id); } catch (Exception ignored) { }
            final User u = fresh;
            if (u == null) return;
            Platform.runLater(() -> revealPeekWith(() -> buildSelfPeek(u), session));
        }, "peek-self");
        t.setDaemon(true);
        t.start();
    }

    private void buildSelfPeek(User me) {
        buildUserPeek(me, null, true, false);

        // Плашка над карткою: це попередній перегляд
        Label hint = new Label(tr("self_peek.hint", "Так ваш профіль бачать інші"));
        hint.getStyleClass().add("self-peek-hint");
        SVGPath eye = new SVGPath();
        eye.setContent("M23.19 11.7C23.15 11.62 22.36 9.86 20.59 8.1C18.24 5.74 15.27 4.5 12 4.5S5.76 5.74 3.41 8.1C1.64 9.86 0.84 11.62 0.81 11.7A0.75 0.75 0 0 0 0.81 12.31C0.85 12.38 1.64 14.14 3.41 15.91C5.76 18.26 8.73 19.5 12 19.5S18.24 18.26 20.59 15.91C22.36 14.14 23.15 12.38 23.19 12.31A0.75 0.75 0 0 0 23.19 11.7ZM12 18C9.11 18 6.59 16.95 4.51 14.88A12.51 12.51 0 0 1 2.34 12A12.5 12.5 0 0 1 4.51 9.12C6.59 7.05 9.11 6 12 6S17.41 7.05 19.49 9.12A12.51 12.51 0 0 1 21.66 12C20.98 13.26 18.04 18 12 18ZM12 7.5A4.5 4.5 0 1 0 16.5 12A4.5 4.5 0 0 0 12 7.5ZM12 15A3 3 0 1 1 15 12A3 3 0 0 1 12 15Z");
        eye.getStyleClass().add("self-peek-hint-icon");
        eye.setScaleX(0.6);
        eye.setScaleY(0.6);
        HBox hintBox = new HBox(5, eye, hint);
        hintBox.setAlignment(Pos.CENTER);
        hintBox.getStyleClass().add("self-peek-hint-box");
        hintBox.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        // Під ім'ям і статусом — щоб нічого не перекривати на банері
        if (profilePeekBox.getChildren().size() > 1 && profilePeekBox.getChildren().get(1) instanceof VBox ident) {
            VBox.setMargin(hintBox, new Insets(4, 0, 0, 0));
            ident.getChildren().add(hintBox);
        }

        // Замість «Скарга/Блок» — дії для себе
        Node last = profilePeekBox.getChildren().isEmpty() ? null : profilePeekBox.getChildren().get(profilePeekBox.getChildren().size() - 1);
        if (last instanceof Region r && !(last instanceof HBox) && r.getChildrenUnmodifiable().isEmpty()) profilePeekBox.getChildren().remove(last);
        HBox actions = new HBox(8);
        actions.setPadding(new Insets(6, 14, 14, 14));
        actions.getChildren().add(peekAction(
                "M21.31 6.88L17.12 2.69A1.5 1.5 0 0 0 15 2.69L3.44 14.25A1.49 1.49 0 0 0 3 15.31L3 19.5A1.5 1.5 0 0 0 4.5 21L8.69 21A1.49 1.49 0 0 0 9.75 20.56L21.31 9A1.5 1.5 0 0 0 21.31 6.88ZM8.69 19.5L4.5 19.5L4.5 15.31L12.75 7.06L16.94 11.25ZM18 10.19L13.81 6L16.06 3.75L20.25 7.94Z",
                tr("menu.edit_profile", "Редагувати профіль"), "self-peek-edit",
                () -> { closeProfilePeek(); PauseTransition w = new PauseTransition(Duration.millis(320)); w.setOnFinished(e -> openEditProfile()); w.play(); }));
        if (me.getLinkTag() != null && !me.getLinkTag().isBlank()) {
            actions.getChildren().add(peekAction(
                    "M20.25 3L8.25 3A0.75 0.75 0 0 0 7.5 3.75L7.5 7.5L3.75 7.5A0.75 0.75 0 0 0 3 8.25L3 20.25A0.75 0.75 0 0 0 3.75 21L15.75 21A0.75 0.75 0 0 0 16.5 20.25L16.5 16.5L20.25 16.5A0.75 0.75 0 0 0 21 15.75L21 3.75A0.75 0.75 0 0 0 20.25 3ZM15 19.5L4.5 19.5L4.5 9L15 9ZM19.5 15L16.5 15L16.5 8.25A0.75 0.75 0 0 0 15.75 7.5L9 7.5L9 4.5L19.5 4.5Z",
                    tr("self_peek.copy_tag", "Копіювати тег"), "peek-action-warn",
                    () -> {
                        javafx.scene.input.ClipboardContent cc = new javafx.scene.input.ClipboardContent();
                        cc.putString("~" + me.getLinkTag());
                        javafx.scene.input.Clipboard.getSystemClipboard().setContent(cc);
                        showToast(tr("toast.copied", "Скопійовано"));
                    }));
        }
        for (Node n : actions.getChildren()) {
            HBox.setHgrow(n, Priority.ALWAYS);
            if (n instanceof Button b) { b.setContentDisplay(ContentDisplay.LEFT); b.setGraphicTextGap(7); }
        }
        profilePeekBox.getChildren().add(actions);
    }

    /** «Нічого не знайдено» — з іконкою і підказкою. */
    private Node buildSearchEmpty(String query) {
        SVGPath icon = new SVGPath();
        icon.setContent("M21.53 20.47L16.84 15.78A8.26 8.26 0 1 0 15.78 16.84L20.47 21.53A0.75 0.75 0 0 0 21.53 20.47ZM3.75 10.5A6.75 6.75 0 1 1 10.5 17.25A6.76 6.76 0 0 1 3.75 10.5Z");
        icon.getStyleClass().add("search-empty-icon");
        icon.setScaleX(1.2);
        icon.setScaleY(1.2);
        StackPane chip = new StackPane(icon);
        chip.getStyleClass().add("search-empty-chip");
        chip.setMaxSize(56, 56);
        Label t = new Label(tr("search.no_results", "Нічого не знайдено"));
        t.getStyleClass().add("search-idle-title");
        String q = query.length() > 24 ? query.substring(0, 22) + "…" : query;
        Label d = new Label(edu.linkup.utils.I18n.f("search.no_results_hint", "За запитом «{0}» нікого немає. Спробуйте ~тег або @канал.", q));
        d.getStyleClass().add("search-idle-text");
        d.setWrapText(true);
        d.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        d.setMaxWidth(220);
        VBox box = new VBox(10, chip, t, d);
        box.setAlignment(Pos.TOP_CENTER);
        box.setPadding(new Insets(44, 10, 10, 10));
        return box;
    }

    // ═════════════════════════ шапка вікна ═════════════════════════

    private static final String ICON_WIN_MAXIMIZE = "M1.5 1.5h9v9h-9z";
    private static final String ICON_WIN_RESTORE = "M3.5 3.5h7v7h-7z M1.5 8.5V1.5h7";

    /**
     * Шапку вікна (згорнути / розгорнути / закрити) переносимо на верхній шар вікна:
     * усе, що з'являється поверх контенту (діалоги, дзвінок, блокування, панелі), лягає ПІД неї.
     * На її колишньому місці лишається порожній відступ тієї ж висоти, тож розкладка не змінюється.
     */
    private void pinTitleBar() {
        if (customTitleBar == null || rootStack == null || !(customTitleBar.getParent() instanceof Pane parent)) return;
        int idx = parent.getChildren().indexOf(customTitleBar);
        Region spacer = new Region();
        spacer.setMouseTransparent(true);
        spacer.minHeightProperty().bind(customTitleBar.heightProperty());
        spacer.prefHeightProperty().bind(customTitleBar.heightProperty());
        spacer.maxHeightProperty().bind(customTitleBar.heightProperty());
        parent.getChildren().set(idx, spacer);

        customTitleBar.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(customTitleBar, Pos.TOP_CENTER);
        // Менший viewOrder = вище: і малюється, і отримує кліки першою серед дітей rootStack
        customTitleBar.setViewOrder(-1000);
        rootStack.getChildren().add(customTitleBar);
    }

    // ═════════════════════════ дзвінки ═════════════════════════

    private void setupCalls() {
        if (rootStack == null) return;
        new edu.linkup.call.CallOverlay(new edu.linkup.call.CallOverlay.Host() {
            @Override public StackPane root() { return rootStack; }
            @Override public Stage stage() {
                return rootStack.getScene() != null && rootStack.getScene().getWindow() instanceof Stage st ? st : null;
            }
            @Override public javafx.scene.paint.Paint initials(String key, String name) {
                String n = name == null || name.isBlank() ? "?" : name;
                return initialsPattern(key == null ? n : key, n);
            }
            @Override public void toast(String text) { showToast(text); }
            @Override public double topInset() { return customTitleBar != null && customTitleBar.isVisible() ? customTitleBar.getHeight() : 0; }
            @Override public Node glass(double radius) {
                GlassPane g = new GlassPane();
                g.setCornerRadius(radius);
                return g;
            }
        });
        // Нативна бібліотека WebRTC розпаковується при першому зверненні — робимо це заздалегідь у фоні
        Thread warm = new Thread(edu.linkup.call.CallEngine::probe, "webrtc-warmup");
        warm.setDaemon(true);
        warm.start();
        if (btnVoiceCall != null) {
            btnVoiceCall.setOnAction(e -> callCurrentChat(false));
            btnVoiceCall.setTooltip(new Tooltip(tr("call.voice", "Аудіодзвінок")));
        }
        if (btnVideoCall != null) {
            btnVideoCall.setOnAction(e -> callCurrentChat(true));
            btnVideoCall.setTooltip(new Tooltip(tr("call.video", "Відеодзвінок")));
        }
    }

    /** Дзвонити можна лише в особистому чаті з іншою людиною. */
    private boolean canCall(ChatHead chat) {
        return chat != null && "private".equals(chat.getType()) && chat.getPartnerId() != null
                && (currentUser == null || !chat.getPartnerId().equals(currentUser.getId()));
    }

    private void updateCallButtons(ChatHead chat) {
        if (chatCallIsland == null) return;
        boolean can = canCall(chat);
        chatCallIsland.setVisible(can);
        chatCallIsland.setManaged(can);
    }

    private void callCurrentChat(boolean video) {
        ChatHead c = currentChatHead;
        if (!canCall(c)) return;
        if (!edu.linkup.utils.RemoteConfig.on(edu.linkup.utils.RemoteConfig.CALLS)) {
            showToast(tr("common.unavailable", "Тимчасово недоступно"));
            return;
        }
        edu.linkup.call.CallManager.get().startCall(new edu.linkup.call.CallManager.Peer(
                c.getPartnerId(), c.getChatId(), c.getName(), c.getPartnerEmail(), c.getAvatarUrl(), null), video);
    }

    /** Розбір «CALL:вид|статус|секунди». */
    private record CallInfo(boolean video, String status, int seconds) {
        static CallInfo parse(String content) {
            String[] p = content.substring("CALL:".length()).split("\\|", -1);
            int sec = 0;
            try { sec = p.length > 2 ? Integer.parseInt(p[2].trim()) : 0; } catch (NumberFormatException ignored) {}
            return new CallInfo(p.length > 0 && "video".equals(p[0]), p.length > 1 ? p[1] : "ended", sec);
        }
    }

    /** Заголовок дзвінка з погляду того, хто дивиться (mine — я дзвонив). */
    private String callTitle(CallInfo c, boolean mine) {
        if ("ended".equals(c.status())) {
            if (mine) return c.video() ? tr("call.msg.out_video", "Вихідний відеодзвінок") : tr("call.msg.out", "Вихідний дзвінок");
            return c.video() ? tr("call.msg.in_video", "Вхідний відеодзвінок") : tr("call.msg.in", "Вхідний дзвінок");
        }
        if ("declined".equals(c.status())) return tr("call.msg.declined", "Відхилений дзвінок");
        if (!mine) return tr("call.msg.missed", "Пропущений дзвінок");
        return switch (c.status()) {
            case "canceled" -> tr("call.msg.canceled", "Скасований дзвінок");
            case "missed" -> tr("call.msg.no_answer", "Без відповіді");
            case "busy" -> tr("call.msg.busy", "Лінія зайнята");
            default -> tr("call.msg.failed", "Не вдалося з'єднатися");
        };
    }

    private static String callDuration(int sec) {
        return sec >= 3600 ? String.format("%d:%02d:%02d", sec / 3600, (sec / 60) % 60, sec % 60)
                : String.format("%d:%02d", sec / 60, sec % 60);
    }

    private String callPreview(String content, boolean mine) {
        CallInfo c = CallInfo.parse(content);
        String t = (c.video() ? "🎥 " : "📞 ") + callTitle(c, mine);
        return c.seconds() > 0 ? t + " · " + callDuration(c.seconds()) : t;
    }

    /** Повідомлення-історія дзвінка: значок, «вихідний/пропущений…», тривалість і «передзвонити». */
    private Node buildCallCard(String content, boolean mine) {
        CallInfo c = CallInfo.parse(content);
        boolean ok = "ended".equals(c.status());
        boolean bad = !ok && !mine && !"declined".equals(c.status());

        String iconPath = ok ? (mine ? edu.linkup.call.CallOverlay.ICON_OUT : edu.linkup.call.CallOverlay.ICON_IN)
                : (mine ? edu.linkup.call.CallOverlay.ICON_OUT : edu.linkup.call.CallOverlay.ICON_MISSED);
        StackPane chip = new StackPane(edu.linkup.call.CallOverlay.icon(iconPath, 0.8));
        chip.getStyleClass().addAll("call-msg-chip", ok ? "call-msg-chip-ok" : "call-msg-chip-bad");

        Label title = new Label(callTitle(c, mine));
        title.getStyleClass().add("call-msg-title");
        if (bad) title.getStyleClass().add("call-msg-title-bad");
        String subText = c.seconds() > 0 ? callDuration(c.seconds())
                : (c.video() ? tr("call.video", "Відеодзвінок") : tr("call.voice", "Аудіодзвінок"));
        Label sub = new Label(subText);
        sub.getStyleClass().add("call-msg-sub");
        VBox text = new VBox(1, title, sub);
        text.setAlignment(Pos.CENTER_LEFT);

        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        HBox row = new HBox(10, chip, text, grow);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("call-msg");
        row.setMinWidth(220);

        if (canCall(currentChatHead)) {
            Button again = new Button();
            again.getStyleClass().setAll("call-msg-again");
            again.setGraphic(edu.linkup.call.CallOverlay.icon(
                    c.video() ? edu.linkup.call.CallOverlay.ICON_CAM : edu.linkup.call.CallOverlay.ICON_PHONE, 0.7));
            again.setTooltip(new Tooltip(tr("call.msg.call_back", "Передзвонити")));
            again.setOnAction(e -> callCurrentChat(c.video()));
            row.getChildren().add(again);
        }
        return row;
    }

    // ═════════════════════════ нагадування · відкладене надсилання · «Мої нотатки» ═════════════════════════

    private static final String IC_ALARM = "M21 6.67A0.75 0.75 0 0 1 19.99 6.34A8.82 8.82 0 0 0 16.85 2.88A0.75 0.75 0 1 1 17.65 1.62A10.45 10.45 0 0 1 21.32 5.65A0.75 0.75 0 0 1 21 6.67ZM3.35 6.75A0.75 0.75 0 0 0 4.01 6.35A8.82 8.82 0 0 1 7.15 2.88A0.75 0.75 0 1 0 6.35 1.62A10.45 10.45 0 0 0 2.68 5.65A0.75 0.75 0 0 0 3.35 6.75ZM20.79 16.49A1.5 1.5 0 0 1 19.5 18.75L15.67 18.75A3.75 3.75 0 0 1 8.32 18.75L4.5 18.75A1.5 1.5 0 0 1 3.21 16.49C4.05 15.04 4.5 12.96 4.5 10.5A7.5 7.5 0 0 1 19.5 10.5C19.5 12.96 19.95 15.04 20.79 16.49ZM14.12 18.75L9.88 18.75A2.25 2.25 0 0 0 14.12 18.75ZM19.5 17.25C18.5 15.54 18 13.27 18 10.5A6 6 0 0 0 6 10.5C6 13.27 5.5 15.54 4.5 17.25Z";
    private static final String IC_BOOKMARK_LINE = "M17.25 3L6.75 3A1.5 1.5 0 0 0 5.25 4.5L5.25 21A0.75 0.75 0 0 0 6.4 21.64L12 18.13L17.6 21.64A0.75 0.75 0 0 0 18.75 21L18.75 4.5A1.5 1.5 0 0 0 17.25 3ZM6.75 4.5L17.25 4.5L17.25 19.65L12.4 16.6A0.75 0.75 0 0 0 11.6 16.6L6.75 19.65Z";
    private static final String IC_BOOKMARK = "M17.25 3L6.75 3A1.5 1.5 0 0 0 5.25 4.5L5.25 21A0.75 0.75 0 0 0 6.4 21.64L12 18.13L17.6 21.64A0.75 0.75 0 0 0 18.75 21L18.75 4.5A1.5 1.5 0 0 0 17.25 3Z";
    private static final String IC_SUN = "M11.25 3.75L11.25 1.5A0.75 0.75 0 0 1 12.75 1.5L12.75 3.75A0.75 0.75 0 0 1 11.25 3.75ZM18 12A6 6 0 1 1 12 6A6.01 6.01 0 0 1 18 12ZM16.5 12A4.5 4.5 0 1 0 12 16.5A4.5 4.5 0 0 0 16.5 12ZM5.47 6.53A0.75 0.75 0 0 0 6.53 5.47L5.03 3.97A0.75 0.75 0 0 0 3.97 5.03ZM5.47 17.47L3.97 18.97A0.75 0.75 0 0 0 5.03 20.03L6.53 18.53A0.75 0.75 0 0 0 5.47 17.47ZM18 6.75A0.75 0.75 0 0 0 18.53 6.53L20.03 5.03A0.75 0.75 0 0 0 18.97 3.97L17.47 5.47A0.75 0.75 0 0 0 18 6.75ZM18.53 17.47A0.75 0.75 0 0 0 17.47 18.53L18.97 20.03A0.75 0.75 0 0 0 20.03 18.97ZM4.5 12A0.75 0.75 0 0 0 3.75 11.25L1.5 11.25A0.75 0.75 0 0 0 1.5 12.75L3.75 12.75A0.75 0.75 0 0 0 4.5 12ZM12 19.5A0.75 0.75 0 0 0 11.25 20.25L11.25 22.5A0.75 0.75 0 0 0 12.75 22.5L12.75 20.25A0.75 0.75 0 0 0 12 19.5ZM22.5 11.25L20.25 11.25A0.75 0.75 0 0 0 20.25 12.75L22.5 12.75A0.75 0.75 0 0 0 22.5 11.25Z";
    private static final String IC_MOON = "M21.89 13.33A0.75 0.75 0 0 0 21.14 13.15A8.26 8.26 0 0 1 10.85 2.85A0.75 0.75 0 0 0 9.91 1.92A9.83 9.83 0 0 0 4.95 5.38A9.75 9.75 0 0 0 12.75 21A9.66 9.66 0 0 0 18.61 19.04A9.83 9.83 0 0 0 22.08 14.08A0.75 0.75 0 0 0 21.89 13.33ZM17.71 17.84A8.25 8.25 0 0 1 6.16 6.29A8.34 8.34 0 0 1 9.1 3.85A9.94 9.94 0 0 0 9 5.25A9.76 9.76 0 0 0 18.75 15A9.94 9.94 0 0 0 20.15 14.9A8.34 8.34 0 0 1 17.71 17.84Z";
    private static final String IC_CALENDAR = "M19.5 3L17.25 3L17.25 2.25A0.75 0.75 0 0 0 15.75 2.25L15.75 3L8.25 3L8.25 2.25A0.75 0.75 0 0 0 6.75 2.25L6.75 3L4.5 3A1.5 1.5 0 0 0 3 4.5L3 19.5A1.5 1.5 0 0 0 4.5 21L19.5 21A1.5 1.5 0 0 0 21 19.5L21 4.5A1.5 1.5 0 0 0 19.5 3ZM6.75 4.5L6.75 5.25A0.75 0.75 0 0 0 8.25 5.25L8.25 4.5L15.75 4.5L15.75 5.25A0.75 0.75 0 0 0 17.25 5.25L17.25 4.5L19.5 4.5L19.5 7.5L4.5 7.5L4.5 4.5ZM19.5 19.5L4.5 19.5L4.5 9L19.5 9L19.5 19.5Z";
    private static final String IC_SEND_LATER = "M22.5 11.99A1.5 1.5 0 0 1 21.73 13.3L5.99 22.3A1.51 1.51 0 0 1 5.25 22.5A1.5 1.5 0 0 1 3.84 20.5L6.38 13.01A0.38 0.38 0 0 1 6.72 12.75L13.5 12.75A0.75 0.75 0 0 0 14.25 11.95A0.77 0.77 0 0 0 13.48 11.25L6.73 11.25A0.38 0.38 0 0 1 6.37 11L3.84 3.5A1.5 1.5 0 0 1 5.99 1.69L21.73 10.68A1.5 1.5 0 0 1 22.5 11.99Z";

    private ImagePattern notesAvatar;
    private HBox scheduledStrip;
    private Label scheduledStripText;
    private volatile List<edu.linkup.utils.PlannerService.Scheduled> currentScheduled = new ArrayList<>();
    private VBox reminderStack;

    private void setupPlanner() {
        // Надіслати пізніше: правий клік по кнопці відправки або Ctrl+Shift+Enter
        Button send = getSendButton();
        if (send != null) {
            javafx.scene.control.ContextMenu menu = new javafx.scene.control.ContextMenu();
            boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
            Color ic = isDark ? Color.WHITE : Color.valueOf("#000000");
            javafx.scene.control.MenuItem later = new javafx.scene.control.MenuItem(tr("planner.send_later", "Надіслати пізніше"));
            later.setGraphic(createMenuIcon(IC_SEND_LATER, ic));
            later.setOnAction(e -> scheduleCurrentInput());
            javafx.scene.control.MenuItem remindMe = new javafx.scene.control.MenuItem(tr("planner.remind_text", "Нагадати мені цей текст"));
            remindMe.setGraphic(createMenuIcon(IC_ALARM, ic));
            remindMe.setOnAction(e -> remindFromInput());
            menu.getItems().addAll(later, remindMe);
            send.setOnContextMenuRequested(e -> menu.show(send, e.getScreenX(), e.getScreenY()));
            Tooltip.install(send, new Tooltip(tr("planner.send_hint", "Правий клік — надіслати пізніше")));
        }
        if (inputField != null) {
            inputField.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
                if (e.getCode() == javafx.scene.input.KeyCode.ENTER && e.isControlDown() && e.isShiftDown()) {
                    e.consume();
                    scheduleCurrentInput();
                }
            });
        }

        // Смужка «заплановані повідомлення» над полем вводу
        SVGPath clock = new SVGPath();
        clock.setContent(IC_CLOCK);
        clock.getStyleClass().add("scheduled-strip-icon");
        clock.setScaleX(0.7);
        clock.setScaleY(0.7);
        scheduledStripText = new Label();
        scheduledStripText.getStyleClass().add("scheduled-strip-text");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        Label open = new Label(tr("planner.view", "Переглянути"));
        open.getStyleClass().add("scheduled-strip-link");
        scheduledStrip = new HBox(8, new javafx.scene.Group(clock), scheduledStripText, grow, open);
        scheduledStrip.setAlignment(Pos.CENTER_LEFT);
        scheduledStrip.getStyleClass().add("scheduled-strip");
        scheduledStrip.setVisible(false);
        scheduledStrip.setManaged(false);
        scheduledStrip.setOnMouseClicked(e -> openScheduledSheet());
        if (chatContainer != null && chatInputPanel != null) {
            int idx = chatContainer.getChildren().indexOf(attachmentPreviewPane);
            if (idx < 0) idx = chatContainer.getChildren().indexOf(chatInputPanel);
            if (idx >= 0) chatContainer.getChildren().add(idx, scheduledStrip);
        }

        // Картки нагадувань — у правому верхньому куті, під шапкою вікна
        reminderStack = new VBox(10);
        reminderStack.setPickOnBounds(false);
        reminderStack.setAlignment(Pos.TOP_RIGHT);
        reminderStack.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        reminderStack.setViewOrder(-500);
        StackPane.setAlignment(reminderStack, Pos.TOP_RIGHT);
        StackPane.setMargin(reminderStack, new Insets(48, 18, 0, 0));
        if (rootStack != null) rootStack.getChildren().add(reminderStack);
    }

    // ───────────── «Мої нотатки» ─────────────

    /** Аватар «Мої нотатки»: градієнтне коло з закладкою (малюється один раз). */
    private ImagePattern notesAvatarPattern() {
        if (notesAvatar != null) return notesAvatar;
        Squircle bg = new Squircle(48);
        bg.setFill(new javafx.scene.paint.LinearGradient(0, 0, 1, 1, true, javafx.scene.paint.CycleMethod.NO_CYCLE,
                new javafx.scene.paint.Stop(0, Color.web("#8e7cf8")), new javafx.scene.paint.Stop(1, Color.web("#4E6FB8"))));
        SVGPath mark = new SVGPath();
        mark.setContent(IC_BOOKMARK);
        mark.setFill(Color.WHITE);
        mark.setScaleX(2.4);
        mark.setScaleY(2.4);
        StackPane p = new StackPane(bg, mark);
        p.setStyle("-fx-background-color: transparent;");
        new Scene(p, Color.TRANSPARENT);
        SnapshotParameters sp = new SnapshotParameters();
        sp.setFill(Color.TRANSPARENT);
        notesAvatar = new ImagePattern(p.snapshot(sp, null));
        return notesAvatar;
    }

    /** У нотатках клік по шапці відкриває нагадування (а не картку профілю). */
    private void bindNotesHeader() {
        Node avatarIsland = chatHeaderAvatar != null ? chatHeaderAvatar.getParent() : null;
        for (Node n : new Node[]{chatHeaderInfoIsland, avatarIsland}) {
            if (n == null) continue;
            n.setOnMouseClicked(e -> { if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) openRemindersSheet(); });
        }
    }

    private String cachedNotesChatId() {
        for (edu.linkup.model.ChatHead c : lastSidebarChats) if (c.isNotes()) return c.getChatId();
        return null;
    }

    private void saveToNotes(Message msg) {
        if (msg == null || msg.getContent() == null || currentUser == null) return;
        String content = edu.linkup.utils.ServiceContent.plainText(msg.getContent());
        new Thread(() -> {
            String notesId = cachedNotesChatId();
            if (notesId == null) notesId = edu.linkup.utils.PlannerService.notesChatId();
            String id = notesId != null ? supabaseService.sendMessageToChat(notesId, currentUser.getId(), content, null) : null;
            Platform.runLater(() -> showToast(id != null
                    ? tr("notes.saved", "Збережено в «Мої нотатки»")
                    : tr("common.send_error", "Помилка відправки")));
        }, "save-to-notes").start();
    }

    // ───────────── вибір часу ─────────────

    /** «сьогодні о 19:00» / «завтра о 09:00» / «пн, 27.10 о 09:00». */
    private String formatWhen(java.time.LocalDateTime t) {
        if (t == null) return "";
        java.time.LocalDate d = t.toLocalDate(), today = java.time.LocalDate.now();
        String time = t.format(DateTimeFormatter.ofPattern("HH:mm"));
        if (d.equals(today)) return edu.linkup.utils.I18n.f("planner.today_at", "сьогодні о {0}", time);
        if (d.equals(today.plusDays(1))) return edu.linkup.utils.I18n.f("planner.tomorrow_at", "завтра о {0}", time);
        String day = t.format(DateTimeFormatter.ofPattern("dd.MM"));
        return edu.linkup.utils.I18n.f("planner.date_at", "{0} о {1}", day, time);
    }

    // ───────────────────────── Оновлення (налаштування) ─────────────────────────

    private final SettingsSheets.Host sheetHost = new SettingsSheets.Host() {
        @Override public Runnable show(VBox body, double width) { return showGlassSheet(body, width); }
        @Override public void toast(String text) { showToast(text); }
        @Override public User user() { return currentUser; }
        @Override public void userChanged(User u) { if (u != null) updateUserInfo(u); }
        @Override public void openEditProfile() { MainController.this.openEditProfile(); }
        @Override public void openChat(String chatId) { openChatById(chatId); }
    };

    @FXML
    private void openBots() {
        BotsSheet.open(sheetHost);
    }

    @FXML
    private void openUpdates() {
        SettingsSheets.openUpdates(sheetHost);
    }

    /** Значки в меню налаштувань, крапка «є оновлення», повідомлення «оновлено до X». */
    private void setupUpdatesUi() {
        if (btnUpdates != null && updatesDot == null) {
            SVGPath icon = new SVGPath();
            icon.setContent("M21 4.5L21 9A0.75 0.75 0 0 1 20.25 9.75L15.75 9.75A0.75 0.75 0 0 1 15.75 8.25L18.44 8.25L17.07 6.88A7.46 7.46 0 0 0 11.81 4.68L11.76 4.68A7.46 7.46 0 0 0 6.52 6.82A0.75 0.75 0 0 1 5.48 5.74A9 9 0 0 1 18.13 5.82L19.5 7.19L19.5 4.5A0.75 0.75 0 0 1 21 4.5ZM17.48 17.18A7.5 7.5 0 0 1 6.93 17.12L5.56 15.75L8.25 15.75A0.75 0.75 0 0 0 8.25 14.25L3.75 14.25A0.75 0.75 0 0 0 3 15L3 19.5A0.75 0.75 0 0 0 4.5 19.5L4.5 16.81L5.87 18.18A8.95 8.95 0 0 0 12.19 20.82L12.24 20.82A8.94 8.94 0 0 0 18.52 18.26A0.75 0.75 0 0 0 17.48 17.18Z");
            icon.getStyleClass().add("svg-path");
            updatesDot = new Circle(4);
            updatesDot.getStyleClass().add("settings-update-dot");
            updatesDot.setVisible(false);
            StackPane g = new StackPane(icon, updatesDot);
            g.setMinWidth(24);
            g.setPrefWidth(24);
            g.setMaxWidth(24);
            StackPane.setAlignment(updatesDot, Pos.TOP_RIGHT);
            StackPane.setMargin(updatesDot, new Insets(-3, -4, 0, 0));
            btnUpdates.setGraphic(g);
        }
        edu.linkup.utils.UpdateService u = edu.linkup.utils.UpdateService.get();
        u.addListener(s -> { if (updatesDot != null) updatesDot.setVisible(s.updateAvailable()); });
        u.onReady(s -> showToast(edu.linkup.utils.I18n.f("update.ready_toast",
                "Оновлення {0} готове — Налаштування → Оновлення", s.latest() != null ? s.latest().version() : "")));
        String just = u.consumeJustUpdated();
        if (just != null) {
            PauseTransition later = new PauseTransition(Duration.seconds(2));
            later.setOnFinished(e -> showToast(just.startsWith("!")
                    ? tr("update.failed_rollback", "Оновлення не вдалося — повернуто попередню версію")
                    : edu.linkup.utils.I18n.f("update.just_updated", "LinkUp оновлено до {0}", just)));
            later.play();
        }
    }

    /** Скляна картка поверх вікна (як діалоги підтвердження). Повертає дію «закрити». */
    private Runnable showGlassSheet(VBox body, double width) {
        StackPane overlay = new StackPane();
        overlay.getStyleClass().add("lu-dialog-overlay");
        GlassPane glass = new GlassPane();
        glass.setCornerRadius(24);
        body.setPadding(new Insets(20, 18, 16, 18));
        StackPane card = new StackPane(glass, body);
        card.getStyleClass().addAll("settings-panel", "lu-dialog-card");
        card.setMaxSize(width, Region.USE_PREF_SIZE);
        card.setPrefWidth(width);
        overlay.getChildren().add(card);

        Runnable close = () -> {
            ScaleTransition sc = new ScaleTransition(edu.linkup.utils.Motion.T_FAST, card);
            sc.setToX(0.94);
            sc.setToY(0.94);
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
            f.setToValue(0);
            ParallelTransition p = new ParallelTransition(sc, f);
            p.setOnFinished(e -> rootStack.getChildren().remove(overlay));
            p.play();
        };
        overlay.setOnMouseClicked(e -> { if (e.getTarget() == overlay) close.run(); });
        overlay.setOnKeyPressed(e -> { if (e.getCode() == javafx.scene.input.KeyCode.ESCAPE) close.run(); });
        rootStack.getChildren().add(overlay);
        overlay.applyCss();
        overlay.layout();
        Runnable recapture = () -> {
            if (overlay.getScene() == null) return;
            double sx = card.getScaleX(), sy = card.getScaleY(), op = overlay.getOpacity();
            card.setScaleX(1);
            card.setScaleY(1);
            overlay.setOpacity(1);
            card.setScaleX(sx);
            card.setScaleY(sy);
            overlay.setOpacity(op);
        };
        recapture.run();
        // Вміст картки підвантажився (скелетон → дані) — скло має покривати нову висоту
        // Один знімок після того, як висота «вляглась» (а не на кожен кадр зміни) — без підтормажування
        PauseTransition recaptureLater = new PauseTransition(Duration.millis(120));
        recaptureLater.setOnFinished(e -> recapture.run());
        card.heightProperty().addListener((o, a, b) -> {
            if (Math.abs(b.doubleValue() - a.doubleValue()) > 1) recaptureLater.playFromStart();
        });

        overlay.setOpacity(0);
        card.setScaleX(0.92);
        card.setScaleY(0.92);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, overlay);
        f.setToValue(1);
        ScaleTransition sc = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, card);
        sc.setToX(1);
        sc.setToY(1);
        sc.setInterpolator(SETTINGS_SPRING);
        new ParallelTransition(f, sc).play();
        GlassModal.cascade(body.getChildren(), 60);
        Platform.runLater(overlay::requestFocus);
        return close;
    }

    private VBox sheetHeader(VBox body, String title, String subtitle) {
        Label t = new Label(title);
        t.getStyleClass().add("lu-dialog-title");
        body.getChildren().add(t);
        if (subtitle != null && !subtitle.isBlank()) {
            Label d = new Label(subtitle);
            d.getStyleClass().addAll("lu-dialog-text", "planner-quote");
            d.setWrapText(true);
            d.setMaxHeight(42);
            body.getChildren().add(d);
        }
        return body;
    }

    /** Варіанти часу (пресети + «обрати дату й час»). */
    private void openWhenPicker(String title, String subtitle, java.util.function.Consumer<java.time.LocalDateTime> onPick) {
        VBox body = new VBox(4);
        sheetHeader(body, title, subtitle);
        final Runnable[] close = new Runnable[1];

        java.time.LocalDateTime now = java.time.LocalDateTime.now().withSecond(0).withNano(0);
        java.time.LocalDateTime evening = now.toLocalDate().atTime(19, 0);
        java.time.LocalDateTime tomorrow = now.toLocalDate().plusDays(1).atTime(9, 0);
        java.time.LocalDateTime monday = now.toLocalDate().with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.MONDAY)).atTime(9, 0);

        java.util.List<Object[]> presets = new java.util.ArrayList<>();
        presets.add(new Object[]{IC_CLOCK, "create-chip-find", tr("planner.in_20m", "Через 20 хвилин"), now.plusMinutes(20)});
        presets.add(new Object[]{IC_CLOCK, "create-chip-find", tr("planner.in_1h", "Через годину"), now.plusHours(1)});
        if (now.getHour() < 18) presets.add(new Object[]{IC_MOON, "create-chip-group", tr("planner.this_evening", "Сьогодні ввечері"), evening});
        presets.add(new Object[]{IC_SUN, "create-chip-channel", tr("planner.tomorrow_morning", "Завтра вранці"), tomorrow});
        if (!monday.toLocalDate().equals(tomorrow.toLocalDate()))
            presets.add(new Object[]{IC_CALENDAR, "create-chip-contact", tr("planner.next_monday", "У понеділок"), monday});

        VBox list = new VBox(2);
        for (Object[] o : presets) {
            java.time.LocalDateTime when = (java.time.LocalDateTime) o[3];
            list.getChildren().add(menuItem((String) o[0], (String) o[1], (String) o[2], formatWhen(when), false,
                    () -> { close[0].run(); onPick.accept(when); }));
        }

        // Свій час: дата + «год:хв»
        DatePicker date = new DatePicker(now.toLocalDate().plusDays(1));
        date.getStyleClass().add("planner-date");
        date.setDayCellFactory(dp -> new DateCell() {
            @Override public void updateItem(java.time.LocalDate d, boolean empty) {
                super.updateItem(d, empty);
                setDisable(empty || d.isBefore(java.time.LocalDate.now()));
            }
        });
        TextField time = new TextField("09:00");
        time.getStyleClass().add("planner-time");
        time.setPrefColumnCount(5);
        Button ok = new Button(tr("planner.set", "Готово"));
        ok.getStyleClass().add("lu-dialog-primary");
        HBox custom = new HBox(8, date, time, ok);
        custom.setAlignment(Pos.CENTER_LEFT);
        custom.setPadding(new Insets(6, 4, 2, 4));
        HBox.setHgrow(date, Priority.ALWAYS);
        date.setMaxWidth(Double.MAX_VALUE);
        custom.setVisible(false);
        custom.setManaged(false);
        Runnable pickCustom = () -> {
            java.time.LocalDateTime t = null;
            try {
                java.time.LocalTime lt = java.time.LocalTime.parse(time.getText().trim().replace('.', ':'), DateTimeFormatter.ofPattern("H:mm"));
                if (date.getValue() != null) t = date.getValue().atTime(lt);
            } catch (Exception ignored) {}
            if (t == null || !t.isAfter(java.time.LocalDateTime.now())) {
                TranslateTransition sh = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, custom);
                sh.setFromX(0); sh.setByX(6); sh.setCycleCount(6); sh.setAutoReverse(true);
                sh.play();
                return;
            }
            close[0].run();
            onPick.accept(t);
        };
        ok.setOnAction(e -> pickCustom.run());
        time.setOnAction(e -> pickCustom.run());

        list.getChildren().add(menuItem(IC_CALENDAR, "chat-chip-gray", tr("planner.custom", "Обрати дату й час"), null, false, () -> {
            boolean show = !custom.isVisible();
            custom.setVisible(show);
            custom.setManaged(show);
            if (show) Platform.runLater(time::requestFocus);
        }));
        body.getChildren().addAll(list, custom);
        close[0] = showGlassSheet(body, 380);
    }

    // ───────────── нагадування ─────────────

    private void remindAboutMessage(Message msg) {
        if (msg == null || msg.getId() == null) return;
        String preview = buildNotificationPreview(msg.getContent());
        openWhenPicker(tr("planner.remind_title", "Нагадати про повідомлення"), preview, when -> new Thread(() -> {
            try {
                java.time.LocalDateTime at = edu.linkup.utils.PlannerService.remind(msg.getChatId(), msg.getId(), null, when);
                Platform.runLater(() -> showToast(edu.linkup.utils.I18n.f("planner.remind_set", "Нагадаю {0}", formatWhen(at != null ? at : when))));
            } catch (Exception ex) {
                Platform.runLater(() -> showToast(tr("planner.error", "Не вдалося зберегти. Спробуйте ще раз")));
            }
        }, "remind").start());
    }

    /** Нагадування з тексту в полі вводу (нічого не надсилаючи). */
    private void remindFromInput() {
        String text = inputField != null ? inputField.getText().trim() : "";
        if (text.isEmpty()) { showToast(tr("planner.type_first", "Спершу напишіть текст")); return; }
        String chatId = currentChatHead != null ? currentChatHead.getChatId() : null;
        openWhenPicker(tr("planner.remind_me", "Нагадати мені"), text, when -> {
            inputField.clear();
            new Thread(() -> {
                try {
                    java.time.LocalDateTime at = edu.linkup.utils.PlannerService.remind(chatId, null, text, when);
                    Platform.runLater(() -> showToast(edu.linkup.utils.I18n.f("planner.remind_set", "Нагадаю {0}", formatWhen(at != null ? at : when))));
                } catch (Exception ex) {
                    Platform.runLater(() -> { inputField.setText(text); showToast(tr("planner.error", "Не вдалося зберегти. Спробуйте ще раз")); });
                }
            }, "remind-text").start();
        });
    }

    /** Спливаючі картки нагадувань, що настали (і системне сповіщення, якщо вікно неактивне). */
    private void showDueReminders(List<edu.linkup.utils.PlannerService.Reminder> due) {
        if (reminderStack == null || due == null) return;
        boolean focused = isAppWindowActive();
        for (edu.linkup.utils.PlannerService.Reminder r : due) {
            String chatName = chatNameById(r.chatId());
            String text = r.text() == null || r.text().isBlank() ? tr("planner.reminder", "Нагадування") : buildNotificationPreview(r.text());
            try {
                edu.linkup.utils.NotificationManager.getInstance().showNotification(
                        "⏰ " + tr("planner.reminder", "Нагадування") + (chatName != null ? " · " + chatName : ""),
                        text, r.chatId(), !focused, true, true);
            } catch (Exception ignored) {}
            reminderStack.getChildren().add(0, buildReminderCard(r, chatName, text));
        }
        while (reminderStack.getChildren().size() > 4) reminderStack.getChildren().remove(reminderStack.getChildren().size() - 1);
    }

    private String chatNameById(String chatId) {
        if (chatId == null) return null;
        for (edu.linkup.model.ChatHead c : lastSidebarChats) if (chatId.equals(c.getChatId())) return c.getName();
        return null;
    }

    private Node buildReminderCard(edu.linkup.utils.PlannerService.Reminder r, String chatName, String text) {
        SVGPath bell = new SVGPath();
        bell.setContent(IC_ALARM);
        bell.getStyleClass().add("lu-dialog-chip-icon");
        bell.setScaleX(0.75);
        bell.setScaleY(0.75);
        StackPane chip = new StackPane(bell);
        chip.getStyleClass().addAll("reminder-chip");

        Label title = new Label(tr("planner.reminder", "Нагадування"));
        title.getStyleClass().add("reminder-title");
        Label sub = new Label(chatName != null ? chatName : formatWhen(r.remindAt()));
        sub.getStyleClass().add("reminder-sub");
        VBox head = new VBox(0, title, sub);
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        Button x = new Button();
        x.getStyleClass().add("reminder-close");
        SVGPath xi = new SVGPath();
        xi.setContent(IC_CLOSE);
        xi.getStyleClass().add("reminder-close-icon");
        xi.setScaleX(0.6);
        xi.setScaleY(0.6);
        x.setGraphic(xi);
        HBox top = new HBox(10, chip, head, grow, x);
        top.setAlignment(Pos.CENTER_LEFT);

        Label body = new Label(text);
        body.getStyleClass().add("reminder-text");
        body.setWrapText(true);
        body.setMaxHeight(60);

        Button open = new Button(tr("planner.open", "Відкрити"));
        open.getStyleClass().add("lu-dialog-primary");
        Button snooze = new Button(tr("planner.snooze", "+10 хв"));
        snooze.getStyleClass().add("lu-dialog-ghost");
        Button done = new Button(tr("planner.done", "Готово"));
        done.getStyleClass().add("lu-dialog-ghost");
        HBox actions = new HBox(8, open, snooze, done);
        actions.setAlignment(Pos.CENTER_RIGHT);
        if (r.chatId() == null) { open.setVisible(false); open.setManaged(false); }

        VBox content = new VBox(10, top, body, actions);
        content.setPadding(new Insets(14, 14, 12, 14));
        GlassPane glass = new GlassPane();
        glass.setCornerRadius(20);
        StackPane card = new StackPane(glass, content);
        card.getStyleClass().addAll("settings-panel", "reminder-card");
        card.setPrefWidth(340);
        card.setMaxWidth(340);

        Runnable dismiss = () -> {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, card);
            f.setToValue(0);
            TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, card);
            t.setToX(40);
            ParallelTransition p = new ParallelTransition(f, t);
            p.setOnFinished(e -> reminderStack.getChildren().remove(card));
            p.play();
        };
        x.setOnAction(e -> dismiss.run());
        done.setOnAction(e -> dismiss.run());
        open.setOnAction(e -> { dismiss.run(); openChatById(r.chatId(), r.messageId()); });
        snooze.setOnAction(e -> {
            dismiss.run();
            java.time.LocalDateTime when = java.time.LocalDateTime.now().plusMinutes(10);
            new Thread(() -> {
                try {
                    edu.linkup.utils.PlannerService.remind(r.messageId() == null ? r.chatId() : null, r.messageId(),
                            r.text(), when);
                    Platform.runLater(() -> showToast(edu.linkup.utils.I18n.f("planner.remind_set", "Нагадаю {0}", formatWhen(when))));
                } catch (Exception ex) {
                    Platform.runLater(() -> showToast(tr("planner.error", "Не вдалося зберегти. Спробуйте ще раз")));
                }
            }, "snooze").start();
        });

        card.setOpacity(0);
        card.setTranslateX(60);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, card);
        f.setToValue(1);
        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, card);
        t.setToX(0);
        t.setInterpolator(SETTINGS_SPRING);
        new ParallelTransition(f, t).play();
        return card;
    }

    /** Відкрити чат зі списку і підсвітити повідомлення (якщо воно є). */
    private void openChatById(String chatId, String messageId) {
        if (chatId == null) return;
        edu.linkup.model.ChatHead target = null;
        for (edu.linkup.model.ChatHead c : lastSidebarChats) if (chatId.equals(c.getChatId())) { target = c; break; }
        if (target == null) { showToast(tr("planner.chat_gone", "Чат недоступний")); return; }
        HBox item = null;
        for (Node n : chatListContainer.getChildren()) {
            if (n instanceof HBox h && h.getUserData() instanceof edu.linkup.model.ChatHead ch && chatId.equals(ch.getChatId())) { item = h; break; }
        }
        boolean same = currentChatHead != null && chatId.equals(currentChatHead.getChatId());
        if (!same) openChat(target, item);
        if (messageId != null) {
            PauseTransition wait = new PauseTransition(Duration.millis(same ? 50 : 900));
            wait.setOnFinished(e -> scrollToAndHighlightMessage(messageId));
            wait.play();
        }
    }

    /** Список майбутніх нагадувань (з нотаток або меню). */
    private void openRemindersSheet() {
        VBox body = new VBox(6);
        sheetHeader(body, tr("planner.reminders", "Нагадування"), null);
        VBox list = new VBox(4);
        list.getChildren().add(Skeleton.list(3, 18));
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setMaxHeight(360);
        scroll.getStyleClass().add("planner-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);

        Button add = new Button(tr("planner.new", "Нове нагадування"));
        add.getStyleClass().add("lu-dialog-primary");
        add.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().addAll(scroll, add);
        final Runnable close = showGlassSheet(body, 400);
        add.setOnAction(e -> { close.run(); openNewReminder(); });

        new Thread(() -> {
            List<edu.linkup.utils.PlannerService.Reminder> items = edu.linkup.utils.PlannerService.reminders();
            Platform.runLater(() -> {
                List<Node> rows = new ArrayList<>();
                if (items.isEmpty()) {
                    Label empty = new Label(tr("planner.empty", "Поки немає нагадувань.\nПравий клік на повідомлення → «Нагадати»."));
                    empty.getStyleClass().add("lu-dialog-text");
                    empty.setWrapText(true);
                    empty.setPadding(new Insets(10, 4, 10, 4));
                    rows.add(empty);
                }
                for (edu.linkup.utils.PlannerService.Reminder r : items) rows.add(reminderRow(r, close));
                Skeleton.swap(list, rows, 0);
            });
        }, "reminders").start();
    }

    private Node reminderRow(edu.linkup.utils.PlannerService.Reminder r, Runnable closeSheet) {
        Label when = new Label(formatWhen(r.remindAt()));
        when.getStyleClass().add("planner-when");
        String chatName = chatNameById(r.chatId());
        Label text = new Label(r.text() == null || r.text().isBlank() ? tr("planner.reminder", "Нагадування") : buildNotificationPreview(r.text()));
        text.getStyleClass().add("planner-row-text");
        text.setWrapText(true);
        text.setMaxHeight(38);
        VBox info = new VBox(2, when, text);
        if (chatName != null) {
            Label c = new Label(chatName);
            c.getStyleClass().add("planner-row-chat");
            info.getChildren().add(c);
        }
        HBox.setHgrow(info, Priority.ALWAYS);
        Button del = new Button();
        SVGPath xi = new SVGPath();
        xi.setContent(IC_CLOSE);
        xi.getStyleClass().add("reminder-close-icon");
        xi.setScaleX(0.6);
        xi.setScaleY(0.6);
        del.setGraphic(xi);
        del.getStyleClass().add("reminder-close");
        Tooltip.install(del, new Tooltip(tr("common.cancel", "Скасувати")));
        HBox row = new HBox(10, info, del);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("planner-row");
        row.setOnMouseClicked(e -> {
            if (e.getTarget() instanceof Node n && isInside(n, del)) return;
            if (r.chatId() != null) { closeSheet.run(); openChatById(r.chatId(), r.messageId()); }
        });
        del.setOnAction(e -> {
            FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, row);
            f.setToValue(0);
            f.setOnFinished(ev -> ((Pane) row.getParent()).getChildren().remove(row));
            f.play();
            new Thread(() -> edu.linkup.utils.PlannerService.cancelReminder(r.id()), "reminder-cancel").start();
        });
        return row;
    }

    // ══════════════════════════════════════════════════════════
    // Секретні чати: E2EE + самознищення + захист від скріншотів
    // ══════════════════════════════════════════════════════════

    private static final String IC_LOCK = "M19.5 7.5L16.5 7.5L16.5 5.25A4.5 4.5 0 0 0 7.5 5.25L7.5 7.5L4.5 7.5A1.5 1.5 0 0 0 3 9L3 19.5A1.5 1.5 0 0 0 4.5 21L19.5 21A1.5 1.5 0 0 0 21 19.5L21 9A1.5 1.5 0 0 0 19.5 7.5ZM9 5.25A3 3 0 0 1 15 5.25L15 7.5L9 7.5ZM19.5 19.5L4.5 19.5L4.5 9L19.5 9L19.5 19.5Z";
    private static final String IC_TIMER = "M18.75 7.09L18.75 3.75A1.5 1.5 0 0 0 17.25 2.25L6.75 2.25A1.5 1.5 0 0 0 5.25 3.75L5.25 7.12A1.51 1.51 0 0 0 5.85 8.32L10.75 12L5.85 15.67A1.51 1.51 0 0 0 5.25 16.88L5.25 20.25A1.5 1.5 0 0 0 6.75 21.75L17.25 21.75A1.5 1.5 0 0 0 18.75 20.25L18.75 16.91A1.51 1.51 0 0 0 18.15 15.71L13.24 12L18.15 8.29A1.5 1.5 0 0 0 18.75 7.09ZM17.25 20.25L6.75 20.25L6.75 16.88L12 12.94L17.25 16.91ZM17.25 7.09L12 11.06L6.75 7.12L6.75 3.75L17.25 3.75Z";
    private static final int[] SECRET_TTLS = {0, 5, 30, 60, 3600, 86400};

    private Timeline secretTicker, secretWaitPoll;

    private Stage currentStage() {
        return inputField != null && inputField.getScene() != null && inputField.getScene().getWindow() instanceof Stage s ? s : null;
    }

    /** Вихід із секретного чату: зупиняємо таймери, знімаємо захист від скріншотів. */
    private void leaveSecretMode(boolean nextIsSecret) {
        if (secretTicker != null) { secretTicker.stop(); secretTicker = null; }
        if (secretWaitPoll != null) { secretWaitPoll.stop(); secretWaitPoll = null; }
        if (messagesContainer != null) messagesContainer.getChildren().removeIf(n -> n.getStyleClass().contains("secret-info-card"));
        if (!nextIsSecret) edu.linkup.utils.ScreenGuard.set(currentStage(), false);
    }

    private String secretTtlLabel(int ttl) {
        return switch (ttl) {
            case 0 -> tr("secret.ttl_off", "Вимкнено");
            case 5 -> tr("secret.ttl_5s", "5 секунд");
            case 30 -> tr("secret.ttl_30s", "30 секунд");
            case 60 -> tr("secret.ttl_1m", "1 хвилина");
            case 3600 -> tr("secret.ttl_1h", "1 година");
            case 86400 -> tr("secret.ttl_1d", "1 день");
            default -> ttl + " s";
        };
    }

    private String secretTtlNotice(String content) {
        int ttl = 0;
        try { ttl = Integer.parseInt(content.substring("SECRET_TTL:".length()).trim()); } catch (Exception ignored) {}
        return ttl <= 0 ? tr("secret.ttl_notice_off", "Самознищення вимкнено")
                : edu.linkup.utils.I18n.f("secret.ttl_notice", "Самознищення: {0} після прочитання", secretTtlLabel(ttl));
    }

    private String secretStatusText(edu.linkup.model.ChatHead chat) {
        String s = "🔒 " + tr("secret.e2e", "наскрізне шифрування");
        if (chat.getSecretTtl() > 0) s += " · " + tr("secret.timer_short", "таймер") + " " + secretTtlLabel(chat.getSecretTtl());
        return s;
    }

    /** Клік по шапці секретного чату — ключ шифрування. */
    private void bindSecretHeader() {
        edu.linkup.model.ChatHead chat = currentChatHead;
        Node avatarIsland = chatHeaderAvatar != null ? chatHeaderAvatar.getParent() : null;
        for (Node n : new Node[]{chatHeaderInfoIsland, avatarIsland}) {
            if (n == null) continue;
            n.setOnMouseClicked(e -> { if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) openSecretKeySheet(chat); });
        }
    }

    private void setSecretInput(boolean enabled, String prompt) {
        if (inputField == null) return;
        inputField.setDisable(!enabled);
        inputField.setPromptText(prompt);
        if (attachBtn != null) { attachBtn.setVisible(false); attachBtn.setManaged(false); }
        updateMicVisibility();
    }

    private void showSecretInfoCard(String title, String text) {
        if (messagesContainer == null) return;
        messagesContainer.getChildren().removeIf(n -> n.getStyleClass().contains("secret-info-card"));
        SVGPath lock = new SVGPath();
        lock.setContent(IC_LOCK);
        lock.getStyleClass().add("secret-card-icon");
        lock.setScaleX(1.6);
        lock.setScaleY(1.6);
        StackPane icon = new StackPane(lock);
        icon.getStyleClass().add("secret-card-badge");
        icon.setMinSize(56, 56);
        icon.setMaxSize(56, 56);
        Label t = new Label(title);
        t.getStyleClass().add("secret-card-title");
        Label d = new Label(text);
        d.getStyleClass().add("secret-card-text");
        d.setWrapText(true);
        d.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox card = new VBox(10, icon, t, d);
        card.setAlignment(Pos.CENTER);
        card.setMaxWidth(340);
        card.getStyleClass().add("secret-info-inner");
        HBox wrap = new HBox(card);
        wrap.setAlignment(Pos.CENTER);
        wrap.setPadding(new Insets(40, 0, 20, 0));
        wrap.getStyleClass().add("secret-info-card");
        messagesContainer.getChildren().add(0, wrap);
    }

    /** Відкриття секретного чату: обмін ключами, потім історія. */
    private void enterSecretChat(edu.linkup.model.ChatHead chat) {
        String chatId = chat.getChatId();
        edu.linkup.utils.SecretVault.markSecret(chatId);
        edu.linkup.utils.ScreenGuard.set(currentStage(), true);
        setSecretInput(false, tr("secret.connecting", "Встановлюємо захищене з'єднання…"));

        new Thread(() -> {
            String state;            // ready | waiting | locked | error
            try {
                Map<String, Object> info = supabaseService.secretInfo(chatId);
                String myPub = info.get("myPub") instanceof String s ? s : null;
                String myDevice = info.get("myDevice") instanceof String s ? s : null;
                String partnerPub = info.get("partnerPub") instanceof String s ? s : null;
                Object ttl = info.get("ttl");
                if (ttl instanceof Number n) chat.setSecretTtl(n.intValue());
                if (myPub == null) {
                    String pub = edu.linkup.utils.SecretVault.createKeyPair(chatId);
                    try {
                        supabaseService.secretAccept(chatId, pub);
                        myDevice = edu.linkup.utils.SecretVault.deviceId();
                    } catch (edu.linkup.utils.EdgeFunctionClient.EdgeFunctionException ex) {
                        edu.linkup.utils.SecretVault.forget(chatId);
                        if (ex.status == 409) myDevice = "other"; else throw ex;
                    }
                }
                if (myDevice != null && !myDevice.equals(edu.linkup.utils.SecretVault.deviceId())
                        || !edu.linkup.utils.SecretVault.hasPrivate(chatId)) {
                    state = "locked";
                } else if (partnerPub == null) {
                    state = "waiting";
                } else {
                    state = edu.linkup.utils.SecretVault.establish(chatId, partnerPub) ? "ready" : "error";
                }
            } catch (Exception e) {
                System.err.println("[secret] " + e.getMessage());
                state = "error";
            }
            final String st = state;
            Platform.runLater(() -> {
                if (currentChatHead == null || !chatId.equals(currentChatHead.getChatId())) return;
                if (chatHeaderStatus != null) chatHeaderStatus.setText(secretStatusText(chat));
                switch (st) {
                    case "ready" -> {
                        messagesContainer.getChildren().removeIf(n -> n.getStyleClass().contains("secret-info-card"));
                        setSecretInput(true, tr("secret.input_prompt", "Секретне повідомлення…"));
                        loadChatHistory();
                        startSecretTicker();
                    }
                    case "waiting" -> {
                        setSecretInput(false, tr("secret.waiting_prompt", "Очікуємо співрозмовника…"));
                        showSecretInfoCard(tr("secret.title", "Секретний чат"),
                                edu.linkup.utils.I18n.f("secret.waiting", "Очікуємо, поки {0} відкриє чат. Повідомлення шифруються на пристроях — сервер їх не бачить.", chat.getName()));
                        if (secretWaitPoll != null) secretWaitPoll.stop();
                        secretWaitPoll = new Timeline(new KeyFrame(Duration.seconds(3), e -> pollSecretPartner(chat)));
                        secretWaitPoll.setCycleCount(Animation.INDEFINITE);
                        secretWaitPoll.play();
                    }
                    case "locked" -> {
                        setSecretInput(false, tr("secret.locked_prompt", "Чат відкрито на іншому пристрої"));
                        showSecretInfoCard(tr("secret.title", "Секретний чат"),
                                tr("secret.locked_text", "Цей секретний чат прив'язаний до іншого пристрою. Ключі шифрування ніколи не залишають пристрій, тому тут він недоступний."));
                    }
                    default -> {
                        setSecretInput(false, tr("secret.error_prompt", "Не вдалося встановити з'єднання"));
                        showSecretInfoCard(tr("secret.title", "Секретний чат"),
                                tr("secret.error_text", "Не вдалося встановити захищене з'єднання. Спробуйте відкрити чат ще раз."));
                    }
                }
            });
        }, "secret-enter").start();
    }

    private void pollSecretPartner(edu.linkup.model.ChatHead chat) {
        String chatId = chat.getChatId();
        new Thread(() -> {
            try {
                Map<String, Object> info = supabaseService.secretInfo(chatId);
                if (info.get("partnerPub") instanceof String pub && edu.linkup.utils.SecretVault.establish(chatId, pub)) {
                    Platform.runLater(() -> {
                        if (currentChatHead == null || !chatId.equals(currentChatHead.getChatId())) return;
                        if (secretWaitPoll != null) { secretWaitPoll.stop(); secretWaitPoll = null; }
                        messagesContainer.getChildren().removeIf(n -> n.getStyleClass().contains("secret-info-card"));
                        setSecretInput(true, tr("secret.input_prompt", "Секретне повідомлення…"));
                        showToast("🔒 " + tr("secret.established", "Захищене з'єднання встановлено"));
                        playSecretSeal();
                        loadChatHistory();
                        startSecretTicker();
                        inputField.requestFocus();
                    });
                }
            } catch (Exception ignored) {}
        }, "secret-poll").start();
    }

    /** Почати секретний чат з партнером приватного чату. */
    private void startSecretChat(edu.linkup.model.ChatHead base) {
        if (base == null || base.getPartnerId() == null) return;
        // Уже є секретний чат з цією людиною на цьому пристрої — відкриваємо його
        for (edu.linkup.model.ChatHead c : lastSidebarChats) {
            if (c.isSecret() && base.getPartnerId().equals(c.getPartnerId()) && edu.linkup.utils.SecretVault.hasPrivate(c.getChatId())) {
                openChat(c, findChatItemNode(c.getChatId()));
                return;
            }
        }
        new Thread(() -> {
            try {
                java.security.KeyPair kp = edu.linkup.utils.SecretVault.newKeyPair();
                String chatId = supabaseService.secretStart(base.getPartnerId(), edu.linkup.utils.SecretVault.publicKey(kp));
                if (chatId == null) throw new IllegalStateException("no chatId");
                edu.linkup.utils.SecretVault.savePrivate(chatId, kp);
                edu.linkup.utils.SecretVault.markSecret(chatId);
                edu.linkup.model.ChatHead head = new edu.linkup.model.ChatHead(chatId, base.getName(), base.getAvatarUrl(), "secret");
                head.setPartnerId(base.getPartnerId());
                head.setPartnerEmail(base.getPartnerEmail());
                head.setSecretState("pending");
                head.setSecretInitiatorId(currentUser != null ? currentUser.getId() : null);
                head.setSecretMyDevice(edu.linkup.utils.SecretVault.deviceId());
                Platform.runLater(() -> {
                    loadSidebarContent();
                    openChat(head, null);
                });
            } catch (Exception e) {
                System.err.println("[secret-start] " + e.getMessage());
                Platform.runLater(() -> showToast(tr("secret.start_error", "Не вдалося створити секретний чат")));
            }
        }, "secret-start").start();
    }

    private VBox buildSecretTimerPage() {
        edu.linkup.model.ChatHead chat = currentChatHead;
        VBox box = new VBox(2);
        box.getStyleClass().add("create-box");
        box.setPadding(new Insets(6, 0, 10, 0));
        SVGPath back = new SVGPath();
        back.setContent(IC_BACK);
        back.getStyleClass().add("create-plus-muted");
        back.setScaleX(0.75);
        back.setScaleY(0.75);
        StackPane backBtn = new StackPane(back);
        backBtn.getStyleClass().add("create-plus-box");
        backBtn.setMinSize(32, 32);
        backBtn.setMaxSize(32, 32);
        backBtn.setOnMouseClicked(e -> switchChatMenuPage(buildChatMenuMain()));
        Label title = new Label(tr("secret.timer", "Таймер самознищення"));
        title.getStyleClass().add("create-title");
        HBox header = new HBox(8, backBtn, title);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(2, 12, 6, 12));
        box.getChildren().add(header);
        if (chat == null) return box;
        for (int ttl : SECRET_TTLS) {
            boolean current = chat.getSecretTtl() == ttl;
            box.getChildren().add(menuItem(ttl == 0 ? IC_INFINITY : IC_TIMER, current ? "secret-chip" : "create-chip-channel",
                    secretTtlLabel(ttl), current ? tr("secret.ttl_current", "Зараз") : null, false,
                    () -> { closeChatMenu(); applySecretTtl(chat, ttl); }));
        }
        return box;
    }

    private void applySecretTtl(edu.linkup.model.ChatHead chat, int ttl) {
        if (chat.getSecretTtl() == ttl) return;
        new Thread(() -> {
            boolean ok = supabaseService.secretSetTtl(chat.getChatId(), ttl);
            Platform.runLater(() -> {
                if (!ok) { showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.")); return; }
                chat.setSecretTtl(ttl);
                if (currentChatHead == chat && chatHeaderStatus != null) chatHeaderStatus.setText(secretStatusText(chat));
                showToast("⏱ " + secretTtlNotice("SECRET_TTL:" + ttl));
            });
        }, "secret-ttl").start();
    }

    private void openSecretKeySheet(edu.linkup.model.ChatHead chat) {
        if (chat == null) return;
        VBox body = new VBox(10);
        sheetHeader(body, tr("secret.key", "Ключ шифрування"), null);
        int[] fp = edu.linkup.utils.SecretVault.fingerprintCodes(chat.getChatId());
        Node emoji = fingerprintGrid(fp);
        Label hint = new Label(fp != null
                ? edu.linkup.utils.I18n.f("secret.key_hint", "Якщо у {0} ці значки такі самі — ваше листування захищене наскрізним шифруванням. Сервер LinkUp не може його прочитати.", chat.getName())
                : tr("secret.key_none", "Ключ ще не узгоджено — співрозмовник має відкрити чат."));
        hint.getStyleClass().add("lu-dialog-text");
        hint.setWrapText(true);
        boolean guard = edu.linkup.utils.ScreenGuard.isSupported();
        Label shot = new Label((guard ? "🛡 " : "⚠ ") + (guard
                ? tr("secret.screen_on", "Скріншоти й запис екрана цього вікна заблоковано")
                : tr("secret.screen_off", "Захист від скріншотів недоступний у цій системі")));
        shot.getStyleClass().add("secret-guard-note");
        shot.setWrapText(true);
        edu.linkup.utils.LuIcons.decorate(shot);
        Button ok = new Button(tr("common.ok", "OK"));
        ok.getStyleClass().add("lu-dialog-primary");
        ok.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().addAll(emoji, hint, shot, ok);
        Runnable close = showGlassSheet(body, 380);
        ok.setOnAction(e -> close.run());
    }

    /** Відбиток ключа: 2 ряди по 4 кольорові іконки LinkUp (замість системних емодзі). */
    private Node fingerprintGrid(int[] codes) {
        VBox box = new VBox(10);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("secret-fingerprint");
        box.setMaxWidth(Double.MAX_VALUE);
        if (codes == null) {
            Label none = new Label("—");
            none.getStyleClass().add("totem-name");
            box.getChildren().add(none);
            return box;
        }
        for (int row = 0; row < 2; row++) {
            HBox line = new HBox(12);
            line.setAlignment(Pos.CENTER);
            for (int i = 0; i < 4; i++) {
                int code = codes[row * 4 + i];
                Color tint = edu.linkup.utils.LuIcons.fingerprintTint(code);
                StackPane chip = new StackPane(edu.linkup.utils.LuIcons.icon(edu.linkup.utils.LuIcons.fingerprintGlyph(code), 24, tint));
                chip.setMinSize(46, 46);
                chip.setMaxSize(46, 46);
                chip.setStyle("-fx-background-radius: 14; -fx-background-color: " + toRgba(tint, 0.14) + ";");
                line.getChildren().add(chip);
            }
            box.getChildren().add(line);
        }
        return box;
    }

    private static String toRgba(Color c, double a) {
        return String.format(java.util.Locale.ROOT, "rgba(%d, %d, %d, %.2f)",
                (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255), (int) Math.round(c.getBlue() * 255), a);
    }

    /** Переносимо expires_at/ttl із сервера на повідомлення, що вже на екрані. */
    private void syncSecretExpiry(List<edu.linkup.model.Message> serverMessages) {
        if (messagesContainer == null || serverMessages == null) return;
        Map<String, edu.linkup.model.Message> byId = new HashMap<>();
        for (edu.linkup.model.Message m : serverMessages) if (m.getId() != null) byId.put(m.getId(), m);
        for (Node n : messagesContainer.getChildren()) {
            if (!(n.getUserData() instanceof Message local) || local.getId() == null) continue;
            edu.linkup.model.Message s = byId.get(local.getId());
            if (s == null) continue;
            if (s.getTtlSeconds() != null) local.setTtlSeconds(s.getTtlSeconds());
            if (s.getExpiresAt() != null) local.setExpiresAt(s.getExpiresAt());
        }
        if (secretTicker == null) startSecretTicker();
    }

    private void startSecretTicker() {
        if (secretTicker != null) secretTicker.stop();
        secretTicker = new Timeline(new KeyFrame(Duration.seconds(1), e -> tickSecret()));
        secretTicker.setCycleCount(Animation.INDEFINITE);
        secretTicker.play();
    }

    /** Щосекунди: оновлюємо відлік і розчиняємо повідомлення, чий час вийшов. */
    private void tickSecret() {
        if (currentChatHead == null || !currentChatHead.isSecret() || messagesContainer == null) return;
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        for (Node n : new ArrayList<>(messagesContainer.getChildren())) {
            if (!(n.getUserData() instanceof Message m) || m.getTtlSeconds() == null || m.getTtlSeconds() <= 0) continue;
            if (n.getProperties().containsKey("secret-dying")) continue;
            Node badge = n.lookup("#secret-ttl");
            if (m.getExpiresAt() == null) continue;
            long left = java.time.Duration.between(now, m.getExpiresAt()).getSeconds();
            if (left <= 0) {
                n.getProperties().put("secret-dying", true);
                dissolveSecretRow(n, m);
                continue;
            }
            if (badge instanceof Label l) {
                l.setText("⏱ " + formatCountdown(left));
                if (!l.getStyleClass().contains("secret-ttl-live")) l.getStyleClass().add("secret-ttl-live");
            }
        }
    }

    private static String formatCountdown(long s) {
        if (s >= 3600) return (s / 3600) + ":" + String.format("%02d", (s % 3600) / 60) + "h";
        if (s >= 60) return (s / 60) + ":" + String.format("%02d", s % 60);
        return s + "s";
    }

    private void dissolveSecretRow(Node row, Message m) {
        javafx.scene.effect.GaussianBlur blur = new javafx.scene.effect.GaussianBlur(0);
        row.setEffect(blur);
        Timeline t = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(row.opacityProperty(), row.getOpacity()),
                        new KeyValue(blur.radiusProperty(), 0),
                        new KeyValue(row.scaleXProperty(), 1),
                        new KeyValue(row.scaleYProperty(), 1)),
                new KeyFrame(edu.linkup.utils.Motion.ui(520),
                        new KeyValue(row.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN),
                        new KeyValue(blur.radiusProperty(), 14, edu.linkup.utils.Motion.EASE_IN),
                        new KeyValue(row.scaleXProperty(), 0.94, edu.linkup.utils.Motion.EASE_IN),
                        new KeyValue(row.scaleYProperty(), 0.94, edu.linkup.utils.Motion.EASE_IN)));
        t.setOnFinished(e -> {
            if (row.getParent() instanceof Pane p) p.getChildren().remove(row);
            if (m.getId() != null) loadedMessagesMap.remove(m.getId());
        });
        t.play();
    }

    // ══════════════════════════════════════════════════════════
    // Режим фокусу: тиша для всіх, крім винятків; вручну або за розкладом
    // ══════════════════════════════════════════════════════════

    private static final String IC_FOCUS = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM12 6.75A5.25 5.25 0 1 0 17.25 12A5.26 5.26 0 0 0 12 6.75ZM12 15.75A3.75 3.75 0 1 1 15.75 12A3.75 3.75 0 0 1 12 15.75ZM12 10.5A1.5 1.5 0 1 0 13.5 12A1.5 1.5 0 0 0 12 10.5Z";

    private Button focusBtn;
    private Label focusLabel;
    private Timeline focusTicker;
    private Boolean focusWasActive;

    private void setupFocus() {
        if (customTitleBar == null) return;
        HBox controls = null;
        for (int i = customTitleBar.getChildren().size() - 1; i >= 0; i--) {
            if (customTitleBar.getChildren().get(i) instanceof HBox h) { controls = h; break; }
        }
        if (controls == null) return;
        SVGPath icon = new SVGPath();
        icon.setContent(IC_FOCUS);
        icon.getStyleClass().add("focus-icon");
        icon.setScaleX(0.62);
        icon.setScaleY(0.62);
        focusLabel = new Label();
        focusLabel.getStyleClass().add("focus-label");
        focusLabel.setVisible(false);
        focusLabel.setManaged(false);
        HBox g = new HBox(2, new javafx.scene.Group(icon), focusLabel);
        g.setAlignment(Pos.CENTER);
        focusBtn = new Button();
        focusBtn.setGraphic(g);
        focusBtn.getStyleClass().add("focus-btn");
        focusBtn.setOnAction(e -> openFocusSheet());
        focusBtn.setOnMousePressed(javafx.event.Event::consume);   // не тягнемо вікно за кнопку
        Tooltip.install(focusBtn, new Tooltip(tr("focus.title", "Режим фокусу")));
        controls.getChildren().add(0, focusBtn);
        HBox.setMargin(focusBtn, new Insets(0, 6, 0, 0));

        focusTicker = new Timeline(new KeyFrame(Duration.seconds(1), e -> refreshFocusUi()));
        focusTicker.setCycleCount(Animation.INDEFINITE);
        focusTicker.play();
        refreshFocusUi();
    }

    private String focusRemainingText() {
        long ms = edu.linkup.utils.FocusMode.remainingMs();
        if (ms == edu.linkup.utils.FocusMode.FOREVER) return "∞";
        long s = Math.max(0, ms / 1000);
        if (s >= 3600) return (s / 3600) + ":" + String.format("%02d", (s % 3600) / 60);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    private String focusRemainingLong() {
        long ms = edu.linkup.utils.FocusMode.remainingMs();
        if (ms == edu.linkup.utils.FocusMode.FOREVER) return tr("focus.until_off", "поки не вимкнете");
        java.time.LocalDateTime end = java.time.LocalDateTime.now().plusSeconds(ms / 1000);
        return edu.linkup.utils.I18n.f("focus.until", "до {0}", end.format(DateTimeFormatter.ofPattern("HH:mm")));
    }

    /** Щосекунди: кнопка в тайтлбарі + переходи «увімкнувся / завершився». */
    private void refreshFocusUi() {
        if (focusBtn == null || currentUser == null) return;
        boolean active = edu.linkup.utils.FocusMode.isActive();
        if (active) {
            if (!focusBtn.getStyleClass().contains("focus-on")) focusBtn.getStyleClass().add("focus-on");
            focusLabel.setText(focusRemainingText());
            focusLabel.setVisible(true);
            focusLabel.setManaged(true);
        } else {
            focusBtn.getStyleClass().remove("focus-on");
            focusLabel.setVisible(false);
            focusLabel.setManaged(false);
        }
        if (focusWasActive == null) {          // перший тік після входу — без тостів
            focusWasActive = active;
            return;
        }
        if (active && !focusWasActive) {
            edu.linkup.utils.FocusMode.takeMissed();
            showToast("🎯 " + (edu.linkup.utils.FocusMode.bySchedule()
                    ? tr("focus.started_schedule", "Фокус за розкладом — сповіщення приглушено")
                    : tr("focus.started", "Фокус увімкнено — сповіщення приглушено")));
            pulseFocusButton();
            playFocusWave(true);
        } else if (!active && focusWasActive) {
            playFocusWave(false);
            showFocusSummary();
        }
        focusWasActive = active;
    }

    private void pulseFocusButton() {
        ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, focusBtn);
        st.setFromX(1); st.setFromY(1);
        st.setToX(1.18); st.setToY(1.18);
        st.setAutoReverse(true);
        st.setCycleCount(2);
        st.play();
    }

    private void openFocusSheet() {
        boolean active = edu.linkup.utils.FocusMode.isActive();
        VBox body = new VBox(6);
        sheetHeader(body, "🎯 " + tr("focus.title", "Режим фокусу"),
                active ? edu.linkup.utils.I18n.f("focus.active_sub", "Активний {0}. Сповіщення приходять лише з винятків.", focusRemainingLong())
                        : tr("focus.sub", "Тиша для всіх чатів, крім винятків. Дзвінки від інших — без звуку."));
        final Runnable[] close = new Runnable[1];

        if (active) {
            Button stop = new Button(tr("focus.stop", "Завершити фокус"));
            stop.getStyleClass().add("lu-dialog-primary");
            stop.setMaxWidth(Double.MAX_VALUE);
            stop.setOnAction(e -> { close[0].run(); edu.linkup.utils.FocusMode.stop(); refreshFocusUi(); });
            body.getChildren().add(stop);
        }

        Label presetsTitle = new Label(active ? tr("focus.extend", "Змінити тривалість") : tr("focus.start", "Увімкнути"));
        presetsTitle.getStyleClass().add("focus-section");
        FlowPane presets = new FlowPane(6, 6);
        presets.setPrefWrapLength(360);
        java.time.LocalDateTime endOfDay = java.time.LocalDate.now().atTime(23, 59, 59);
        Object[][] opts = {
                {tr("focus.p_25", "25 хв"), 25L},
                {tr("focus.p_1h", "1 год"), 60L},
                {tr("focus.p_2h", "2 год"), 120L},
                {tr("focus.p_day", "До кінця дня"), -1L},
                {tr("focus.p_forever", "Поки не вимкну"), edu.linkup.utils.FocusMode.FOREVER},
        };
        for (Object[] o : opts) {
            Button b = new Button((String) o[0]);
            b.getStyleClass().add("focus-preset");
            long min = (Long) o[1];
            b.setOnAction(e -> {
                close[0].run();
                if (min == -1L) edu.linkup.utils.FocusMode.startUntil(endOfDay);
                else edu.linkup.utils.FocusMode.startFor(min);
                if (active) showToast("🎯 " + edu.linkup.utils.I18n.f("focus.changed", "Фокус {0}", focusRemainingLong()));
                refreshFocusUi();
            });
            presets.getChildren().add(b);
        }
        body.getChildren().addAll(presetsTitle, presets);

        int exc = (int) edu.linkup.utils.FocusMode.exceptions().stream()
                .filter(id -> lastSidebarChats.stream().anyMatch(c -> id.equals(c.getChatId()))).count();
        Label sep = new Label();
        sep.setMinHeight(4);
        body.getChildren().add(sep);
        body.getChildren().add(menuItem(IC_FOCUS, "focus-chip", tr("focus.exceptions", "Винятки"),
                exc == 0 ? tr("focus.exceptions_none", "Ніхто — повна тиша")
                        : edu.linkup.utils.I18n.f("focus.exceptions_n", "Чатів: {0}", String.valueOf(exc)), false,
                () -> { close[0].run(); openFocusExceptions(); }));
        body.getChildren().add(menuItem(IC_CALENDAR, "create-chip-contact", tr("focus.schedule", "Розклад"),
                focusScheduleText(), false,
                () -> { close[0].run(); openFocusSchedule(); }));
        close[0] = showGlassSheet(body, 400);
    }

    private String focusScheduleText() {
        if (!edu.linkup.utils.FocusMode.scheduleEnabled()) return tr("focus.schedule_off", "Вимкнено");
        DateTimeFormatter hm = DateTimeFormatter.ofPattern("HH:mm");
        return focusDaysText(edu.linkup.utils.FocusMode.scheduleDays()) + " · "
                + edu.linkup.utils.FocusMode.scheduleStart().format(hm) + "–" + edu.linkup.utils.FocusMode.scheduleEnd().format(hm);
    }

    private java.util.Locale uiLocale() {
        try { return java.util.Locale.forLanguageTag(edu.linkup.utils.LanguageManager.getInstance().getCurrentLang()); }
        catch (Exception e) { return java.util.Locale.getDefault(); }
    }

    private String dayShort(java.time.DayOfWeek d) {
        String s = d.getDisplayName(java.time.format.TextStyle.SHORT_STANDALONE, uiLocale());
        if (s.matches("\\d+")) s = d.getDisplayName(java.time.format.TextStyle.SHORT, uiLocale());
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private String focusDaysText(int mask) {
        if (mask == 0b1111111) return tr("focus.days_all", "Щодня");
        if (mask == 0b0011111) return tr("focus.days_work", "Будні");
        if (mask == 0b1100000) return tr("focus.days_weekend", "Вихідні");
        List<String> out = new ArrayList<>();
        for (java.time.DayOfWeek d : java.time.DayOfWeek.values()) if ((mask & (1 << (d.getValue() - 1))) != 0) out.add(dayShort(d));
        return out.isEmpty() ? "—" : String.join(", ", out);
    }

    private void openFocusExceptions() {
        VBox body = new VBox(8);
        sheetHeader(body, tr("focus.exceptions", "Винятки"),
                tr("focus.exceptions_sub", "Ці чати зможуть сповіщати вас навіть у режимі фокусу."));
        TextField search = new TextField();
        search.setPromptText(tr("focus.search", "Пошук чату"));
        search.getStyleClass().add("lu-dialog-search");
        VBox list = new VBox(2);
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(300);
        scroll.setMaxHeight(300);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("planner-scroll");

        java.util.Set<String> chosen = new java.util.LinkedHashSet<>(edu.linkup.utils.FocusMode.exceptions());
        List<edu.linkup.model.ChatHead> chats = new ArrayList<>();
        for (edu.linkup.model.ChatHead c : lastSidebarChats) if (!c.isNotes()) chats.add(c);
        chats.sort((a, b) -> Boolean.compare(chosen.contains(b.getChatId()), chosen.contains(a.getChatId())));
        Runnable render = () -> {
            String qy = search.getText() == null ? "" : search.getText().trim().toLowerCase();
            list.getChildren().clear();
            for (edu.linkup.model.ChatHead c : chats) {
                String name = c.getName() == null ? "" : c.getName();
                if (!qy.isEmpty() && !name.toLowerCase().contains(qy)) continue;
                CheckBox cb = new CheckBox();
                cb.getStyleClass().add("lu-dialog-check");
                cb.setSelected(chosen.contains(c.getChatId()));
                cb.setMouseTransparent(true);
                Label n = new Label((c.isSecret() ? "🔒 " : c.isChannel() ? "📢 " : c.isGroup() ? "👥 " : "") + name);
                edu.linkup.utils.LuIcons.decorate(n);
                n.getStyleClass().add("planner-row-text");
                n.setMaxWidth(Double.MAX_VALUE);
                HBox.setHgrow(n, Priority.ALWAYS);
                HBox row = new HBox(10, n, cb);
                row.setAlignment(Pos.CENTER_LEFT);
                row.getStyleClass().add("planner-row");
                row.setOnMouseClicked(e -> {
                    boolean on = !cb.isSelected();
                    cb.setSelected(on);
                    if (on) chosen.add(c.getChatId()); else chosen.remove(c.getChatId());
                });
                list.getChildren().add(row);
            }
            if (list.getChildren().isEmpty()) {
                Label empty = new Label(tr("focus.no_chats", "Чатів не знайдено"));
                empty.getStyleClass().add("lu-dialog-text");
                list.getChildren().add(empty);
            }
        };
        search.textProperty().addListener((o, a, b) -> render.run());
        render.run();
        Button done = new Button(tr("planner.set", "Готово"));
        done.getStyleClass().add("lu-dialog-primary");
        done.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().addAll(search, scroll, done);
        Runnable close = showGlassSheet(body, 400);
        done.setOnAction(e -> {
            java.util.Set<String> old = edu.linkup.utils.FocusMode.exceptions();
            for (String id : old) if (!chosen.contains(id)) edu.linkup.utils.FocusMode.setException(id, false);
            for (String id : chosen) edu.linkup.utils.FocusMode.setException(id, true);
            close.run();
            openFocusSheet();
        });
    }

    private void openFocusSchedule() {
        VBox body = new VBox(10);
        sheetHeader(body, tr("focus.schedule", "Розклад"),
                tr("focus.schedule_sub", "Фокус вмикатиметься сам у вибрані дні та години."));
        CheckBox on = new CheckBox(tr("focus.schedule_on", "Вмикати за розкладом"));
        on.getStyleClass().add("lu-dialog-check");
        on.setSelected(edu.linkup.utils.FocusMode.scheduleEnabled());

        int[] mask = {edu.linkup.utils.FocusMode.scheduleDays()};
        HBox days = new HBox(5);
        for (java.time.DayOfWeek d : java.time.DayOfWeek.values()) {
            int bit = 1 << (d.getValue() - 1);
            ToggleButton t = new ToggleButton(dayShort(d));
            t.getStyleClass().add("focus-day");
            t.setSelected((mask[0] & bit) != 0);
            t.selectedProperty().addListener((o, a, b) -> mask[0] = b ? (mask[0] | bit) : (mask[0] & ~bit));
            HBox.setHgrow(t, Priority.ALWAYS);
            t.setMaxWidth(Double.MAX_VALUE);
            days.getChildren().add(t);
        }
        DateTimeFormatter hm = DateTimeFormatter.ofPattern("HH:mm");
        TextField from = new TextField(edu.linkup.utils.FocusMode.scheduleStart().format(hm));
        TextField to = new TextField(edu.linkup.utils.FocusMode.scheduleEnd().format(hm));
        from.getStyleClass().add("planner-time");
        to.getStyleClass().add("planner-time");
        Label fromL = new Label(tr("focus.from", "з"));
        Label toL = new Label(tr("focus.to", "до"));
        fromL.getStyleClass().add("lu-dialog-text");
        toL.getStyleClass().add("lu-dialog-text");
        HBox times = new HBox(8, fromL, from, toL, to);
        times.setAlignment(Pos.CENTER_LEFT);
        Label hint = new Label(tr("focus.schedule_hint", "Можна й через північ, наприклад 22:00 – 07:00."));
        hint.getStyleClass().add("lu-dialog-text");
        hint.setWrapText(true);
        Runnable sync = () -> { days.setDisable(!on.isSelected()); times.setDisable(!on.isSelected()); };
        on.selectedProperty().addListener((o, a, b) -> sync.run());
        sync.run();

        Button save = new Button(tr("planner.set", "Готово"));
        save.getStyleClass().add("lu-dialog-primary");
        save.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().addAll(on, days, times, hint, save);
        Runnable close = showGlassSheet(body, 400);
        save.setOnAction(e -> {
            java.time.LocalTime s = parseHm(from.getText()), en = parseHm(to.getText());
            if (on.isSelected() && (s == null || en == null || s.equals(en) || mask[0] == 0)) {
                showToast(tr("focus.schedule_bad", "Перевірте дні та час (формат 09:00)"));
                return;
            }
            edu.linkup.utils.FocusMode.setSchedule(on.isSelected(), mask[0],
                    s != null ? s : edu.linkup.utils.FocusMode.scheduleStart(),
                    en != null ? en : edu.linkup.utils.FocusMode.scheduleEnd());
            close.run();
            refreshFocusUi();
            openFocusSheet();
        });
    }

    private static java.time.LocalTime parseHm(String s) {
        if (s == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^\\s*(\\d{1,2})[:.](\\d{2})\\s*$").matcher(s);
        if (!m.matches()) return null;
        int h = Integer.parseInt(m.group(1)), mi = Integer.parseInt(m.group(2));
        return h < 24 && mi < 60 ? java.time.LocalTime.of(h, mi) : null;
    }

    /** Після фокусу: що пропустили, з переходом у чати. */
    private void showFocusSummary() {
        Map<String, Integer> missed = edu.linkup.utils.FocusMode.takeMissed();
        if (missed.isEmpty()) {
            showToast("🎯 " + tr("focus.ended_quiet", "Фокус завершено — нічого не пропущено"));
            return;
        }
        int total = missed.values().stream().mapToInt(Integer::intValue).sum();
        VBox body = new VBox(6);
        sheetHeader(body, "🎯 " + tr("focus.ended", "Фокус завершено"),
                edu.linkup.utils.I18n.f("focus.missed", "Поки ви були у фокусі — сповіщень: {0}, чатів: {1}",
                        String.valueOf(total), String.valueOf(missed.size())));
        VBox list = new VBox(4);
        final Runnable[] close = new Runnable[1];
        for (Map.Entry<String, Integer> en : missed.entrySet()) {
            String name = chatNameById(en.getKey());
            Label n = new Label(name != null ? name : tr("common.chat", "Чат"));
            n.getStyleClass().add("planner-row-text");
            n.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(n, Priority.ALWAYS);
            Label c = new Label(String.valueOf(en.getValue()));
            c.getStyleClass().add("focus-count");
            HBox row = new HBox(10, n, c);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("planner-row");
            String chatId = en.getKey();
            row.setOnMouseClicked(e -> { close[0].run(); openChatById(chatId, null); });
            list.getChildren().add(row);
        }
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setMaxHeight(300);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("planner-scroll");
        Button ok = new Button(tr("common.ok", "OK"));
        ok.getStyleClass().add("lu-dialog-primary");
        ok.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().addAll(scroll, ok);
        close[0] = showGlassSheet(body, 400);
        ok.setOnAction(e -> close[0].run());
    }

    // ══════════════════════════════════════════════════════════
    // Голосові повідомлення: запис, відтворення з хвилею, розпізнавання в текст
    // ══════════════════════════════════════════════════════════

    private static final String IC_MIC = "M12 16.5A4.5 4.5 0 0 0 16.5 12L16.5 6A4.5 4.5 0 0 0 7.5 6L7.5 12A4.5 4.5 0 0 0 12 16.5ZM9 6A3 3 0 0 1 15 6L15 12A3 3 0 0 1 9 12ZM12.75 19.46L12.75 22.5A0.75 0.75 0 0 1 11.25 22.5L11.25 19.46A7.51 7.51 0 0 1 4.5 12A0.75 0.75 0 0 1 6 12A6 6 0 0 0 18 12A0.75 0.75 0 0 1 19.5 12A7.51 7.51 0 0 1 12.75 19.46Z";
    private static final String IC_TRANSCRIBE = "M8.18 4.93A0.75 0.75 0 0 0 6.82 4.93L0.82 17.68A0.75 0.75 0 1 0 2.18 18.32L3.74 15L11.26 15L12.82 18.32A0.75 0.75 0 1 0 14.18 17.68ZM4.45 13.5L7.5 7.01L10.55 13.5ZM18.75 9C17.55 9 16.62 9.33 15.97 9.97A0.75 0.75 0 0 0 17.03 11.03C17.38 10.68 17.97 10.5 18.75 10.5C19.99 10.5 21 11.34 21 12.38L21 12.68A4.01 4.01 0 0 0 18.75 12C16.68 12 15 13.51 15 15.38S16.68 18.75 18.75 18.75A4.01 4.01 0 0 0 21 18.07A0.75 0.75 0 0 0 22.5 18L22.5 12.38C22.5 10.51 20.82 9 18.75 9ZM18.75 17.25C17.51 17.25 16.5 16.41 16.5 15.38S17.51 13.5 18.75 13.5S21 14.34 21 15.38S19.99 17.25 18.75 17.25Z";
    private static final String IC_PLAY = "M22.5 12A1.48 1.48 0 0 1 21.79 13.27L8.28 21.53A1.5 1.5 0 0 1 6.76 21.56A1.49 1.49 0 0 1 6 20.26L6 3.74A1.49 1.49 0 0 1 6.76 2.44A1.5 1.5 0 0 1 8.28 2.47L21.79 10.73A1.48 1.48 0 0 1 22.5 12Z";
    private static final String IC_PAUSE = "M20.25 4.5L20.25 19.5A1.5 1.5 0 0 1 18.75 21L15 21A1.5 1.5 0 0 1 13.5 19.5L13.5 4.5A1.5 1.5 0 0 1 15 3L18.75 3A1.5 1.5 0 0 1 20.25 4.5ZM9 3L5.25 3A1.5 1.5 0 0 0 3.75 4.5L3.75 19.5A1.5 1.5 0 0 0 5.25 21L9 21A1.5 1.5 0 0 0 10.5 19.5L10.5 4.5A1.5 1.5 0 0 0 9 3Z";

    private Button micBtn;
    private edu.linkup.utils.VoiceRecorder voiceRec;
    private HBox voiceRecBar;
    private Label voiceRecTime;
    private HBox voiceRecWave;
    private Timeline voiceRecTimer;
    private boolean voiceSending;
    private double voiceRate = 1.0;
    private final java.util.Map<String, String> voiceTranscripts = new java.util.HashMap<>();

    private void setupVoice() {
        if (inputField == null || !(inputField.getParent() instanceof HBox capsule)) return;
        SVGPath mic = new SVGPath();
        mic.setContent(IC_MIC);
        mic.getStyleClass().add("svg-path");
        micBtn = new Button();
        micBtn.setGraphic(mic);
        micBtn.getStyleClass().addAll("icon-button", "voice-mic-btn");
        micBtn.setStyle("-fx-background-color: transparent; -fx-cursor: hand;");
        Tooltip.install(micBtn, new Tooltip(tr("voice.record", "Записати голосове")));
        micBtn.setOnAction(e -> startVoiceRecording());
        int sendIdx = -1;
        for (int i = 0; i < capsule.getChildren().size(); i++)
            if (capsule.getChildren().get(i).getStyleClass().contains("send-button")) { sendIdx = i; break; }
        capsule.getChildren().add(sendIdx < 0 ? capsule.getChildren().size() : sendIdx, micBtn);
        inputField.addEventFilter(javafx.scene.input.KeyEvent.KEY_PRESSED, e -> {
            if (voiceRec != null && e.getCode() == javafx.scene.input.KeyCode.ESCAPE) { cancelVoiceRecording(); e.consume(); }
        });
    }

    /** Мікрофон доступний у звичайних чатах; у секретних — ні (аудіофайли не шифруються наскрізно). */
    private void updateMicVisibility() {
        if (micBtn == null) return;
        boolean show = currentChatHead != null && !currentChatHead.isSecret() && voiceRec == null;
        micBtn.setVisible(show);
        micBtn.setManaged(show);
    }

    private void startVoiceRecording() {
        if (voiceRec != null || voiceSending || currentChatHead == null || currentChatHead.isSecret()) return;
        if (!(inputField.getParent() instanceof HBox capsule)) return;
        recFloor = 1;
        recPeak = 0;
        voiceRecWave = new HBox(2);
        voiceRecWave.setAlignment(Pos.CENTER_RIGHT);
        // Ширина хвилі не залежить від кількості стовпчиків — інакше вона розпирає панель і виштовхує кнопку відправки
        voiceRecWave.setMinWidth(0);
        voiceRecWave.setPrefWidth(0);
        voiceRecWave.setMaxWidth(Double.MAX_VALUE);
        voiceRecWave.setMaxHeight(26);
        javafx.scene.shape.Rectangle waveClip = new javafx.scene.shape.Rectangle();
        waveClip.widthProperty().bind(voiceRecWave.widthProperty());
        waveClip.heightProperty().bind(voiceRecWave.heightProperty());
        voiceRecWave.setClip(waveClip);
        HBox.setHgrow(voiceRecWave, Priority.ALWAYS);
        try {
            voiceRec = edu.linkup.utils.VoiceRecorder.start(level -> Platform.runLater(() -> pushRecLevel(level)));
        } catch (Exception ex) {
            System.err.println("[voice] " + ex.getMessage());
            showToast("🎤 " + tr("voice.no_mic", "Мікрофон недоступний. Перевірте пристрій і дозвіл у налаштуваннях Windows."));
            voiceRec = null;
            return;
        }

        Button cancel = new Button();
        SVGPath trash = new SVGPath();
        trash.setContent(IC_TRASH);
        trash.getStyleClass().add("voice-cancel-icon");
        cancel.setGraphic(trash);
        cancel.getStyleClass().add("voice-cancel-btn");
        Tooltip.install(cancel, new Tooltip(tr("voice.cancel", "Скасувати (Esc)")));
        cancel.setOnAction(e -> cancelVoiceRecording());

        javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(5);
        dot.getStyleClass().add("voice-rec-dot");
        FadeTransition blink = new FadeTransition(edu.linkup.utils.Motion.T_LOOP, dot);
        blink.setFromValue(1);
        blink.setToValue(0.25);
        blink.setAutoReverse(true);
        blink.setCycleCount(Animation.INDEFINITE);
        edu.linkup.utils.Motion.playLoop(blink);

        voiceRecTime = new Label("0:00");
        voiceRecTime.getStyleClass().add("voice-rec-time");
        voiceRecTime.setMinWidth(Region.USE_PREF_SIZE);

        voiceRecBar = new HBox(10, cancel, dot, voiceRecTime, voiceRecWave);
        voiceRecBar.setAlignment(Pos.CENTER_LEFT);
        voiceRecBar.getStyleClass().add("voice-rec-bar");
        HBox.setHgrow(voiceRecBar, Priority.ALWAYS);
        voiceRecBar.setMinWidth(0);
        voiceRecBar.setPrefWidth(0);
        voiceRecBar.setMaxWidth(Double.MAX_VALUE);

        for (Node n : capsule.getChildren()) {
            if (n.getStyleClass().contains("send-button")) continue;
            n.getProperties().put("voice-hidden", n.isVisible());
            n.setVisible(false);
            n.setManaged(false);
        }
        capsule.getChildren().add(capsule.getChildren().indexOf(inputField), voiceRecBar);
        voiceRecBar.setOpacity(0);
        voiceRecBar.setTranslateX(20);
        FadeTransition fi = new FadeTransition(edu.linkup.utils.Motion.T_FAST, voiceRecBar);
        fi.setToValue(1);
        TranslateTransition ti = new TranslateTransition(edu.linkup.utils.Motion.T_BASE, voiceRecBar);
        ti.setToX(0);
        new ParallelTransition(fi, ti).play();
        Node send = capsule.lookup(".send-button");
        if (send != null) {
            send.getStyleClass().add("voice-send-armed");
            if (rootStack != null) {
                Platform.runLater(() -> {
                    javafx.scene.layout.Pane layer = edu.linkup.utils.Celebrate.layer(rootStack);
                    javafx.geometry.Point2D c = edu.linkup.utils.Celebrate.center(layer, send);
                    edu.linkup.utils.Celebrate.ring(layer, c.getX(), c.getY(), Color.web("#e5484d", 0.7), 40, 600);
                });
            }
        }

        voiceRecTimer = new Timeline(new KeyFrame(Duration.millis(200), e -> {
            if (voiceRec == null) return;
            long ms = voiceRec.elapsedMs();
            voiceRecTime.setText(formatVoiceTime(ms));
            if (voiceRec.isLimitReached()) {
                showToast("🎤 " + tr("voice.limit", "Досягнуто ліміту 5 хвилин — надсилаємо"));
                finishVoiceRecording();
            }
        }));
        voiceRecTimer.setCycleCount(Animation.INDEFINITE);
        voiceRecTimer.play();
        inputField.requestFocus();
    }

    private double recFloor = 1, recPeak = 0;

    private void pushRecLevel(double raw) {
        if (voiceRecWave == null) return;
        // Адаптивна шкала: віднімаємо шум кімнати і тягнемося до піку — хвиля «дихає» з голосом
        recFloor = raw < recFloor ? raw : recFloor + (raw - recFloor) * 0.01;
        recPeak = raw > recPeak ? raw : recPeak - (recPeak - raw) * 0.02;
        double span = Math.max(0.12, recPeak - recFloor);
        double level = Math.max(0, Math.min(1, (raw - recFloor) / span));
        Region bar = new Region();
        double h = 3 + level * 22;
        bar.setMinSize(3, h);
        bar.setPrefSize(3, h);
        bar.setMaxSize(3, h);
        bar.getStyleClass().add("voice-rec-wave-bar");
        voiceRecWave.getChildren().add(bar);
        int max = Math.max(10, (int) (voiceRecWave.getWidth() / 5) + 1);
        while (voiceRecWave.getChildren().size() > max) voiceRecWave.getChildren().remove(0);
    }

    private void restoreInputAfterVoice() {
        if (voiceRecTimer != null) { voiceRecTimer.stop(); voiceRecTimer = null; }
        if (inputField == null || !(inputField.getParent() instanceof HBox capsule)) return;
        if (voiceRecBar != null) capsule.getChildren().remove(voiceRecBar);
        voiceRecBar = null;
        voiceRecWave = null;
        for (Node n : capsule.getChildren()) {
            Object was = n.getProperties().remove("voice-hidden");
            if (was instanceof Boolean b) { n.setVisible(b); n.setManaged(b); }
        }
        Node send = capsule.lookup(".send-button");
        if (send != null) send.getStyleClass().remove("voice-send-armed");
        updateMicVisibility();
    }

    private void cancelVoiceRecording() {
        if (voiceRec == null) return;
        edu.linkup.utils.VoiceRecorder r = voiceRec;
        voiceRec = null;
        new Thread(r::cancel, "voice-cancel").start();
        restoreInputAfterVoice();
    }

    /** Зупинити запис, завантажити в сховище LinkUp (chat-files) і надіслати «VOICE:url|мс|хвиля». */
    private void finishVoiceRecording() {
        if (voiceRec == null || voiceSending) return;
        edu.linkup.utils.VoiceRecorder r = voiceRec;
        voiceRec = null;
        voiceSending = true;
        if (voiceRecTimer != null) voiceRecTimer.stop();
        if (voiceRecTime != null) voiceRecTime.setText(tr("voice.sending", "Надсилання…"));
        String chatId = currentChatHead != null ? currentChatHead.getChatId() : null;
        new Thread(() -> {
            String content = null;
            String voiceError = null;
            boolean tooShort = false;
            try {
                edu.linkup.utils.VoiceRecorder.Result res = r.stop();
                if (res == null) tooShort = true;
                else {
                    String url = edu.linkup.utils.MediaUploader.getInstance().uploadFile(res.file(), "chat-files");
                    voiceError = edu.linkup.utils.MediaUploader.lastError();
                    try { java.nio.file.Files.deleteIfExists(res.file().toPath()); } catch (Exception ignored) {}
                    if (url != null) content = "VOICE:" + url + "|" + res.durationMs() + "|" + res.wave();
                }
            } catch (Exception ex) {
                System.err.println("[voice] " + ex.getMessage());
            }
            final String c = content;
            final String vErr = voiceError;
            final boolean shortRec = tooShort;
            Platform.runLater(() -> {
                voiceSending = false;
                edu.linkup.controller.chat.SendMorph.Start bar = c == null ? null
                        : edu.linkup.controller.chat.SendMorph.Start.shape(voiceRecBar, fieldColor());
                restoreInputAfterVoice();
                if (shortRec) { showToast("🎤 " + tr("voice.too_short", "Запис закороткий")); return; }
                if (c == null) { showToast(vErr != null ? vErr : tr("voice.send_error", "Не вдалося надіслати голосове")); return; }
                if (currentChatHead == null || !currentChatHead.getChatId().equals(chatId)) {
                    // Користувач уже в іншому чаті — надсилаємо в той, де записували
                    outboxView().send(chatId, c, null, null);
                    return;
                }
                sendFileMessage(c, bar);
            });
        }, "voice-finish").start();
    }

    /** Два обробники onReady по черзі (перший може бути null). */
    private static Runnable chainReady(Runnable first, Runnable second) {
        return () -> { if (first != null) first.run(); second.run(); };
    }

    private static String formatVoiceTime(long ms) {
        long s = Math.max(0, ms / 1000);
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }

    /** Знайти повідомлення, якому належить вузол (userData рядка). */
    private Message ownerMessage(Node n) {
        for (Node c = n; c != null; c = c.getParent()) if (c.getUserData() instanceof Message m) return m;
        return null;
    }

    private Node createVoicePlayer(String content, boolean isMine) {
        String[] parts = content.substring("VOICE:".length()).split("\\|");
        String url = parts[0];
        long durationMs = 0;
        try { durationMs = parts.length > 1 ? Long.parseLong(parts[1]) : 0; } catch (NumberFormatException ignored) {}
        double[] wave = edu.linkup.utils.VoiceRecorder.parseWave(parts.length > 2 ? parts[2] : null);
        // Сховище LinkUp віддає файл як є (m4a з Android, wav з десктопа) — обидва JavaFX грає сам.
        // Старі адреси Cloudinary мертві: плеєр навіть не створюємо.
        String playUrl = url;
        final boolean legacyVoice = edu.linkup.utils.MediaUrls.isLegacyCloudinary(url);
        final long totalMs = durationMs;

        SVGPath icon = new SVGPath();
        icon.setContent(IC_PLAY);
        icon.getStyleClass().add("voice-play-icon");
        StackPane play = new StackPane(icon);
        play.getStyleClass().add("voice-play");
        play.setMinSize(40, 40);
        play.setMaxSize(40, 40);

        HBox bars = new HBox(2);
        bars.setAlignment(Pos.CENTER_LEFT);
        bars.setMinHeight(28);
        bars.setCursor(javafx.scene.Cursor.HAND);
        List<Region> barNodes = new ArrayList<>();
        for (double v : wave) {
            Region b = new Region();
            double h = 4 + v * 20;
            b.setMinSize(3, h);
            b.setPrefSize(3, h);
            b.setMaxSize(3, h);
            b.getStyleClass().add("voice-bar");
            barNodes.add(b);
            bars.getChildren().add(b);
        }

        Label time = new Label(formatVoiceTime(totalMs));
        time.getStyleClass().add("voice-time");
        Label speed = new Label(rateText(voiceRate));
        speed.getStyleClass().add("voice-speed");
        Region grow = new Region();
        HBox.setHgrow(grow, Priority.ALWAYS);
        SVGPath tIcon = new SVGPath();
        tIcon.setContent(IC_TRANSCRIBE);
        tIcon.getStyleClass().add("voice-transcribe-icon");
        tIcon.setScaleX(0.62);
        tIcon.setScaleY(0.62);
        StackPane transcribe = new StackPane(tIcon);
        transcribe.getStyleClass().add("voice-transcribe");
        transcribe.setMinSize(26, 22);
        transcribe.setMaxSize(26, 22);
        Tooltip.install(transcribe, new Tooltip(tr("voice.to_text", "Перетворити в текст")));
        HBox meta = new HBox(8, time, speed, grow, transcribe);
        meta.setAlignment(Pos.CENTER_LEFT);

        VBox right = new VBox(4, bars, meta);
        HBox top = new HBox(10, play, right);
        top.setAlignment(Pos.CENTER_LEFT);

        Label transcript = new Label();
        transcript.getStyleClass().add("voice-transcript");
        transcript.setWrapText(true);
        transcript.setMaxWidth(270);
        transcript.setVisible(false);
        transcript.setManaged(false);
        // Розшифровка та її «скелет» (поки сервер розпізнає) живуть в обгортці, висоту якої анімуємо
        edu.linkup.controller.chat.TranscriptReveal reveal = new edu.linkup.controller.chat.TranscriptReveal(transcript);

        VBox root = new VBox(0, top, reveal.node());
        root.getStyleClass().addAll("voice-player", isMine ? "voice-mine" : "voice-theirs");
        root.setPadding(new Insets(4, 4, 0, 2));

        final MediaPlayer[] mp = new MediaPlayer[1];
        final double[] pendingSeek = {-1};
        // Поки грає — кнопка ледь «пульсує» в ритмі
        ScaleTransition beat = new ScaleTransition(edu.linkup.utils.Motion.T_LOOP, play);
        beat.setFromX(1);
        beat.setFromY(1);
        beat.setToX(1.07);
        beat.setToY(1.07);
        beat.setAutoReverse(true);
        beat.setCycleCount(Animation.INDEFINITE);
        root.sceneProperty().addListener((o, was, now) -> { if (was != null && now == null) beat.stop(); });
        Runnable paint = () -> {
            MediaPlayer p = mp[0];
            double frac = 0;
            if (p != null && p.getTotalDuration() != null && p.getTotalDuration().toMillis() > 0)
                frac = p.getCurrentTime().toMillis() / p.getTotalDuration().toMillis();
            int played = (int) Math.round(frac * barNodes.size());
            for (int i = 0; i < barNodes.size(); i++) {
                List<String> sc = barNodes.get(i).getStyleClass();
                boolean on = i < played;
                if (on && !sc.contains("voice-bar-played")) sc.add("voice-bar-played");
                if (!on) sc.remove("voice-bar-played");
            }
            boolean playing = p != null && p.getStatus() == MediaPlayer.Status.PLAYING;
            icon.setContent(playing ? IC_PAUSE : IC_PLAY);
            time.setText(p != null && (playing || p.getStatus() == MediaPlayer.Status.PAUSED)
                    ? formatVoiceTime((long) p.getCurrentTime().toMillis()) : formatVoiceTime(totalMs));
        };
        final boolean[] gone = {legacyVoice};
        if (legacyVoice) root.setOpacity(0.55);
        java.util.function.Supplier<MediaPlayer> ensure = () -> {
            if (gone[0]) { showToast(edu.linkup.utils.MediaRestore.hint(edu.linkup.utils.MediaRestore.Outcome.GONE)); return null; }
            if (mp[0] != null && mp[0].getStatus() != MediaPlayer.Status.DISPOSED) return mp[0];
            try {
                MediaPlayer p = new MediaPlayer(new Media(playUrl));
                p.setRate(voiceRate);
                trackNamesMap.put(p, "🎤 " + tr("voice.title", "Голосове повідомлення"));
                activePlayers.add(p);
                p.currentTimeProperty().addListener((o, a, b) -> paint.run());
                p.statusProperty().addListener((o, a, b) -> {
                    paint.run();
                    if (b == MediaPlayer.Status.PLAYING && !edu.linkup.utils.Motion.reduced()) beat.play();
                    else { beat.stop(); play.setScaleX(1); play.setScaleY(1); }
                });
                p.setOnReady(() -> {
                    if (pendingSeek[0] >= 0) { p.seek(p.getTotalDuration().multiply(pendingSeek[0])); pendingSeek[0] = -1; }
                });
                p.setOnEndOfMedia(() -> { p.stop(); p.seek(Duration.ZERO); paint.run(); });
                p.setOnReady(chainReady(p.getOnReady(), () -> edu.linkup.utils.MediaRestore.forget(playUrl)));
                p.setOnError(() -> {
                    System.err.println("[voice] " + p.getError());
                    activePlayers.remove(p);
                    p.dispose();
                    if (mp[0] == p) mp[0] = null;
                    // Можливо, файл переїхав в архів — просимо повернути (лише для наших адрес)
                    edu.linkup.utils.MediaRestore.recover(playUrl,
                            () -> showToast(tr("voice.restored", "Голосове повернулося з архіву — натисніть ▶")),
                            outcome -> {
                                if (outcome == edu.linkup.utils.MediaRestore.Outcome.GONE) { gone[0] = true; root.setOpacity(0.55); }
                                showToast(edu.linkup.utils.MediaRestore.hint(outcome));
                            });
                });
                mp[0] = p;
                return p;
            } catch (Exception ex) {
                showToast(tr("audio.error", "Помилка аудіо"));
                return null;
            }
        };
        Runnable toggle = () -> {
            MediaPlayer p = ensure.get();
            if (p == null) return;
            if (p.getStatus() == MediaPlayer.Status.PLAYING) { p.pause(); return; }
            stopAllOtherPlayers(p);
            activateGlobalPlayer(p, trackNamesMap.getOrDefault(p, "🎤"));
            p.setRate(voiceRate);
            p.play();
        };
        play.setOnMouseClicked(e -> { if (e.getButton() == javafx.scene.input.MouseButton.PRIMARY) { toggle.run(); e.consume(); } });
        bars.setOnMouseClicked(e -> {
            if (e.getButton() != javafx.scene.input.MouseButton.PRIMARY) return;
            double frac = Math.max(0, Math.min(1, e.getX() / Math.max(1, bars.getWidth())));
            MediaPlayer p = ensure.get();
            if (p == null) return;
            if (p.getTotalDuration() != null && p.getTotalDuration().toMillis() > 0) p.seek(p.getTotalDuration().multiply(frac));
            else pendingSeek[0] = frac;
            if (p.getStatus() != MediaPlayer.Status.PLAYING) toggle.run();
            e.consume();
        });
        speed.setOnMouseClicked(e -> {
            voiceRate = voiceRate == 1.0 ? 1.5 : voiceRate == 1.5 ? 2.0 : 1.0;
            speed.setText(rateText(voiceRate));
            if (mp[0] != null && mp[0].getStatus() != MediaPlayer.Status.DISPOSED) mp[0].setRate(voiceRate);
            e.consume();
        });
        transcribe.setOnMouseClicked(e -> {
            e.consume();
            if (transcript.isVisible()) {
                reveal.collapse();
                transcribe.getStyleClass().remove("voice-transcribe-on");
                return;
            }
            Message owner = ownerMessage(root);
            String id = owner != null ? owner.getId() : null;
            if (id == null) { showToast(tr("voice.wait_sent", "Зачекайте, повідомлення ще надсилається")); return; }
            Runnable show = () -> {
                reveal.show(voiceTranscripts.get(id).isBlank() ? tr("voice.no_speech", "(мовлення не розпізнано)") : voiceTranscripts.get(id));
                if (!transcribe.getStyleClass().contains("voice-transcribe-on")) transcribe.getStyleClass().add("voice-transcribe-on");
            };
            if (voiceTranscripts.containsKey(id)) { show.run(); return; }
            if (transcribe.getStyleClass().contains("voice-transcribe-busy")) return;
            transcribe.getStyleClass().add("voice-transcribe-busy");
            RotateTransition spin = new RotateTransition(Duration.millis(900), tIcon);
            spin.setByAngle(360);
            spin.setCycleCount(Animation.INDEFINITE);
            spin.play();
            reveal.loading();
            new Thread(() -> {
                String text = null, err = null;
                try { text = supabaseService.transcribeVoice(id); }
                catch (edu.linkup.utils.EdgeFunctionClient.EdgeFunctionException ex) {
                    if (ex.status == 502 && "AUDIO_UNAVAILABLE".equals(ex.getMessage())) {
                        // Сервер не дістав аудіо: найімовірніше, воно в архіві — просимо повернути
                        edu.linkup.utils.MediaRestore.recover(url, () -> { }, o -> { });
                    }
                    err = ex.status == 503 ? tr("voice.stt_off", "Розпізнавання тексту ще не налаштовано")
                            : ex.status == 429 ? tr("voice.stt_busy", "Забагато запитів — спробуйте за хвилину")
                            : ex.status == 502 && "AUDIO_UNAVAILABLE".equals(ex.getMessage())
                                ? tr("voice.stt_audio", "Аудіо зараз недоступне (можливо, в архіві) — спробуйте за хвилину")
                            : ex.status == 400 && "Bad voice url".equals(ex.getMessage())
                                ? tr("voice.stt_old_server", "Розпізнавання на сервері ще не оновлено для нового сховища")
                            : tr("voice.stt_error", "Не вдалося розпізнати голосове");
                } catch (Exception ex) {
                    err = tr("voice.stt_error", "Не вдалося розпізнати голосове");
                }
                final String t = text, er = err;
                Platform.runLater(() -> {
                    spin.stop();
                    tIcon.setRotate(0);
                    transcribe.getStyleClass().remove("voice-transcribe-busy");
                    if (er != null) { reveal.collapse(); showToast(er); return; }
                    voiceTranscripts.put(id, t == null ? "" : t);
                    show.run();
                });
            }, "voice-stt").start();
        });
        return root;
    }

    private static String rateText(double r) {
        return (r == 1.0 ? "1" : r == 1.5 ? "1.5" : "2") + "×";
    }

    // ══════════════════════════════════════════════════════════
    // Вогник (стрік) і тотем пари
    // ══════════════════════════════════════════════════════════

    /** Ланка ланцюжка (цілком) — для меню й статистики. */
    private static final String IC_LINK = "M15.53 8.47A0.75 0.75 0 0 1 15.53 9.53L9.53 15.53A0.75 0.75 0 0 1 8.47 14.47L14.47 8.47A0.75 0.75 0 0 1 15.53 8.47ZM20.21 3.79A5.25 5.25 0 0 0 12.79 3.79L9.97 6.6A0.75 0.75 0 0 0 11.03 7.67L13.85 4.85A3.75 3.75 0 0 1 19.15 10.16L16.33 12.97A0.75 0.75 0 0 0 17.39 14.04L20.21 11.21A5.25 5.25 0 0 0 20.21 3.79ZM12.97 16.33L10.15 19.15A3.75 3.75 0 1 1 4.85 13.85L7.67 11.03A0.75 0.75 0 0 0 6.6 9.97L3.79 12.79A5.25 5.25 0 0 0 11.21 20.21L14.03 17.39A0.75 0.75 0 0 0 12.97 16.33Z";
    private static final String IC_LINK_LEFT = "M3.9 12c0-1.71 1.39-3.1 3.1-3.1h4V7H7c-2.76 0-5 2.24-5 5s2.24 5 5 5h4v-1.9H7c-1.71 0-3.1-1.39-3.1-3.1z";
    private static final String IC_LINK_BAR = "M8 13h8v-2H8v2z";
    private static final String IC_LINK_RIGHT = "M17 7h-4v1.9h4c1.71 0 3.1 1.39 3.1 3.1s-1.39 3.1-3.1 3.1h-4V17h4c2.76 0 5-2.24 5-5s-2.24-5-5-5z";

    /**
     * Ланка з трьох частин (ліве кільце, перемичка, праве кільце), нахилена як у ланцюжку.
     * broken — ланка розімкнена: кільця розведені, перемички немає (день ще не зараховано).
     */
    private StackPane linkIcon(boolean broken, double scale) {
        SVGPath left = new SVGPath();
        left.setContent(IC_LINK_LEFT);
        SVGPath bar = new SVGPath();
        bar.setContent(IC_LINK_BAR);
        SVGPath right = new SVGPath();
        right.setContent(IC_LINK_RIGHT);
        String cls = broken ? "streak-link-risk" : "streak-link";
        for (SVGPath p : new SVGPath[]{left, bar, right}) p.getStyleClass().add(cls);
        left.setId("link-left");
        bar.setId("link-bar");
        right.setId("link-right");
        if (broken) {
            left.setTranslateX(-2.6);
            right.setTranslateX(2.6);
            bar.setOpacity(0);
        }
        javafx.scene.Group g = new javafx.scene.Group(left, bar, right);
        g.setRotate(-45);
        g.setScaleX(scale);
        g.setScaleY(scale);
        StackPane box = new StackPane(new javafx.scene.Group(g));
        box.getStyleClass().add("streak-link-box");
        return box;
    }

    private HBox headerStreakChip;
    private final java.util.prefs.Preferences streakPrefs = java.util.prefs.Preferences.userRoot().node("edu/linkup/streaks");

    private String speciesName(int sp) {
        return switch (Math.floorMod(sp, edu.linkup.utils.TotemView.SPECIES_COUNT)) {
            case 0 -> tr("totem.sp0", "Іскра");
            case 1 -> tr("totem.sp1", "Крапля");
            case 2 -> tr("totem.sp2", "Паросток");
            case 3 -> tr("totem.sp3", "Зірочка");
            default -> tr("totem.sp4", "Кристал");
        };
    }

    private String stageName(int stage) {
        return switch (stage) {
            case 0 -> tr("totem.st0", "Яйце");
            case 1 -> tr("totem.st1", "Малюк");
            case 2 -> tr("totem.st2", "Пустун");
            case 3 -> tr("totem.st3", "Підліток");
            case 4 -> tr("totem.st4", "Дорослий");
            case 5 -> tr("totem.st5", "Мудрець");
            default -> tr("totem.st6", "Легенда");
        };
    }

    private String totemDisplayName(edu.linkup.model.Streak s) {
        if (s == null || !s.hatched()) return tr("totem.egg", "Таємниче яйце");
        return s.totemName() != null && !s.totemName().isBlank() ? s.totemName() : speciesName(s.species());
    }

    /** Значок «ланка 12» для списку чатів і шапки. */
    private HBox streakBadge(edu.linkup.model.Streak s) {
        StackPane fb = linkIcon(s.atRisk(), 0.62);
        fb.setMinSize(16, 16);
        fb.setMaxSize(16, 16);
        Label n = new Label(String.valueOf(s.streak()));
        n.getStyleClass().add(s.atRisk() ? "streak-count-risk" : "streak-count");
        HBox box = new HBox(1, fb, n);
        box.setAlignment(Pos.CENTER_LEFT);
        box.setMinWidth(Region.USE_PREF_SIZE);
        box.getStyleClass().add("streak-badge");
        Tooltip.install(box, new Tooltip(s.atRisk()
                ? tr("streak.risk_tip", "Напишіть одне одному сьогодні, щоб не розірвати ланцюжок")
                : edu.linkup.utils.I18n.f("streak.tip", "Ланцюжок · днів поспіль: {0}", String.valueOf(s.streak()))));
        return box;
    }

    /** Чип у шапці особистого чату: тотем + вогник (або яйце з прогресом до 3 днів). */
    private Object headerStreakKey;

    private void updateHeaderStreak() {
        if (chatHeaderInfoIsland == null) return;
        edu.linkup.model.ChatHead cur = currentChatHead;
        Object key = cur == null ? null : java.util.List.of(String.valueOf(cur.getChatId()), String.valueOf(cur.getStreak()));
        if (key != null && key.equals(headerStreakKey) && (headerStreakChip == null || headerStreakChip.getParent() == chatHeaderInfoIsland)) return;
        headerStreakKey = key;
        if (headerStreakChip != null) chatHeaderInfoIsland.getChildren().remove(headerStreakChip);
        headerStreakChip = null;
        edu.linkup.model.ChatHead chat = currentChatHead;
        if (chat == null || !"private".equals(chat.getType()) || chat.getStreak() == null || isBotChat(chat)) return;
        edu.linkup.model.Streak s = chat.getStreak();
        if (!s.hatched() && s.streak() == 0) return;

        HBox chip = new HBox(6);
        chip.setAlignment(Pos.CENTER);
        chip.getStyleClass().add("streak-header-chip");
        // Компактна «пігулка» по центру шапки, а не на всю її висоту
        chip.setMinHeight(32);
        chip.setPrefHeight(32);
        chip.setMaxHeight(32);
        chip.setMinWidth(Region.USE_PREF_SIZE);
        if (s.atRisk()) chip.getStyleClass().add("streak-header-risk");
        // Тотем — у рівному кружечку зліва (малюнок яйця/істоти має різні пропорції, тож центруємо в рамці)
        edu.linkup.utils.TotemView mini = new edu.linkup.utils.TotemView(26, s.hatched() ? s.species() : 0, s.stage(),
                edu.linkup.utils.TotemView.moodOf(s), false);
        StackPane holder = new StackPane(mini);
        holder.getStyleClass().add("streak-totem-holder");
        holder.setMinSize(26, 26);
        holder.setPrefSize(26, 26);
        holder.setMaxSize(26, 26);
        javafx.scene.shape.Circle holderClip = new javafx.scene.shape.Circle(13, 13, 13);
        holder.setClip(holderClip);
        chip.getChildren().add(holder);
        if (s.visible()) chip.getChildren().add(streakBadge(s));
        else if (s.hatched()) {
            // Тотем є, але ланцюжок розірвався: розімкнена ланка без «x/3» (це не яйце)
            StackPane link = linkIcon(true, 0.62);
            link.setMinSize(16, 16);
            link.setMaxSize(16, 16);
            Label n = new Label(String.valueOf(s.streak()));
            n.getStyleClass().add("streak-count-risk");
            HBox broken = new HBox(2, link, n);
            broken.setAlignment(Pos.CENTER);
            chip.getChildren().add(broken);
            chip.getStyleClass().add("streak-header-risk");
        } else {
            Label egg = new Label(s.streak() + "/" + edu.linkup.model.Streak.VISIBLE_FROM);
            egg.getStyleClass().add("streak-count");
            chip.getChildren().add(egg);
        }
        Tooltip.install(chip, new Tooltip(tr("totem.open", "Ланцюжок і тотем")));
        chip.setOnMouseClicked(e -> { e.consume(); openTotemSheet(chat); });
        headerStreakChip = chip;
        chatHeaderInfoIsland.getChildren().add(chip);
        animateHeaderStreak(chip, s, chat.getChatId());
    }

    /** Нові дані зі списку чатів: оновлюємо шапку і святкуємо вогник / ріст тотема. */
    private void onStreaksUpdated(List<edu.linkup.model.ChatHead> chats) {
        if (currentUser == null || chats == null) return;
        java.util.prefs.Preferences node = streakPrefs.node(currentUser.getId().replaceAll("[^A-Za-z0-9-]", ""));
        for (edu.linkup.model.ChatHead c : chats) {
            edu.linkup.model.Streak s = c.getStreak();
            if (s == null) continue;
            // стан = етап*10 + (вогник видно ? 1 : 0)
            int state = s.stage() * 10 + (s.visible() ? 1 : 0);
            int old = node.getInt(c.getChatId(), -1);
            if (old != state) {
                node.putInt(c.getChatId(), state);
                if (old < 0) continue;                       // перше знайомство — без тостів
                int oldStage = old / 10;
                boolean oldVisible = old % 10 == 1;
                if (s.stage() > oldStage && !totemCelebrating && isAppWindowActive()) {
                    showTotemCelebration(c, s, oldStage);
                } else if (s.stage() > oldStage && oldStage == 0) {
                    showToast("🐣 " + edu.linkup.utils.I18n.f("totem.hatched", "У вас із {0} вилупився тотем!", c.getName()));
                } else if (s.stage() > oldStage) {
                    showToast("🎉 " + edu.linkup.utils.I18n.f("totem.grew", "Тотем «{0}» виріс: {1}", totemDisplayName(s), stageName(s.stage())));
                } else if (s.visible() && !oldVisible) {
                    showToast("🔗 " + edu.linkup.utils.I18n.f("streak.lit", "З {0} зчепився ланцюжок!", c.getName()));
                }
            }
            if (currentChatHead != null && c.getChatId().equals(currentChatHead.getChatId()) && "private".equals(currentChatHead.getType())) {
                currentChatHead.setStreak(s);
            }
        }
        updateHeaderStreak();
    }

    private void openTotemSheet(edu.linkup.model.ChatHead chat) {
        if (chat == null) return;
        VBox body = new VBox(10);
        body.setAlignment(Pos.TOP_CENTER);
        StackPane stage = new StackPane();
        stage.setMinHeight(170);
        stage.getStyleClass().add("totem-stage");
        VBox content = new VBox(10);
        content.setAlignment(Pos.TOP_CENTER);
        edu.linkup.model.Streak cached = chat.getStreak();
        if (cached == null) content.getChildren().add(edu.linkup.utils.Skeleton.list(3, 18));
        body.getChildren().addAll(stage, content);
        final Runnable close = showGlassSheet(body, 400);
        if (cached != null) fillTotemSheet(chat, cached, stage, content, close);

        new Thread(() -> {
            edu.linkup.model.Streak s;
            try { s = supabaseService.totemInfo(chat.getChatId()); }
            catch (Exception ex) { s = null; }
            final edu.linkup.model.Streak st = s;
            Platform.runLater(() -> {
                if (st == null) {
                    if (cached == null) { close.run(); showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз.")); }
                    return;
                }
                chat.setStreak(st);
                if (currentChatHead == chat) updateHeaderStreak();
                if (!st.equals(cached) && stage.getScene() != null) fillTotemSheet(chat, st, stage, content, close);
            });
        }, "totem-info").start();
    }

    private void fillTotemSheet(edu.linkup.model.ChatHead chat, edu.linkup.model.Streak s,
                                StackPane stage, VBox content, Runnable close) {
        edu.linkup.utils.TotemView totem = new edu.linkup.utils.TotemView(160, s.hatched() ? s.species() : 0, s.stage(),
                edu.linkup.utils.TotemView.moodOf(s), true);
        stage.getChildren().setAll(totem);
        installTotemTap(totem);
        totem.setScaleX(0.6);
        totem.setScaleY(0.6);
        ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, totem);
        pop.setToX(1);
        pop.setToY(1);
        pop.setInterpolator(SETTINGS_SPRING);
        pop.play();

        content.getChildren().clear();

        // Ім'я + перейменування
        Label name = new Label(totemDisplayName(s));
        name.getStyleClass().add("totem-name");
        HBox nameRow = new HBox(6, name);
        nameRow.setAlignment(Pos.CENTER);
        if (s.hatched()) {
            SVGPath pen = new SVGPath();
            pen.setContent(SVG_EDIT);
            pen.getStyleClass().add("totem-rename-icon");
            pen.setScaleX(0.6);
            pen.setScaleY(0.6);
            StackPane penBox = new StackPane(pen);
            penBox.getStyleClass().add("totem-rename");
            penBox.setMinSize(26, 26);
            penBox.setMaxSize(26, 26);
            Tooltip.install(penBox, new Tooltip(tr("totem.rename", "Дати ім'я")));
            nameRow.getChildren().add(penBox);
            penBox.setOnMouseClicked(e -> {
                TextField f = new TextField(s.totemName() != null ? s.totemName() : "");
                f.setPromptText(speciesName(s.species()));
                f.getStyleClass().add("lu-dialog-search");
                f.setPrefColumnCount(14);
                f.setTextFormatter(new TextFormatter<String>(ch -> ch.getControlNewText().codePointCount(0, ch.getControlNewText().length()) <= 20 ? ch : null));
                Button ok = new Button(tr("planner.set", "Готово"));
                ok.getStyleClass().add("lu-dialog-primary");
                HBox edit = new HBox(6, f, ok);
                edit.setAlignment(Pos.CENTER);
                nameRow.getChildren().setAll(edit);
                f.requestFocus();
                Runnable save = () -> {
                    String nn = f.getText() == null ? "" : f.getText().trim();
                    if (nn.isEmpty()) { nameRow.getChildren().setAll(name, penBox); return; }
                    ok.setDisable(true);
                    new Thread(() -> {
                        boolean done = supabaseService.renameTotem(chat.getChatId(), nn);
                        Platform.runLater(() -> {
                            if (done) {
                                edu.linkup.model.Streak ns = new edu.linkup.model.Streak(s.streak(), s.best(), s.xp(), s.todayMe(), s.todayOther(), s.species(), nn);
                                chat.setStreak(ns);
                                name.setText(nn);
                            } else showToast(tr("create_group.err_generic", "Не вдалося. Спробуйте ще раз."));
                            nameRow.getChildren().setAll(name, penBox);
                        });
                    }, "totem-rename").start();
                };
                ok.setOnAction(ev -> save.run());
                f.setOnAction(ev -> save.run());
            });
        }

        Label sub = new Label(s.hatched()
                ? speciesName(s.species()) + " · " + stageName(s.stage())
                : edu.linkup.utils.I18n.f("totem.egg_sub", "Вилупиться, коли ви з {0} писатимете {1} дні поспіль", chat.getName(), String.valueOf(edu.linkup.model.Streak.VISIBLE_FROM)));
        sub.getStyleClass().add("totem-sub");
        sub.setWrapText(true);
        sub.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        content.getChildren().addAll(nameRow, sub);

        // Прогрес
        ProgressBar bar = new ProgressBar(0);
        bar.getStyleClass().add("totem-progress");
        bar.setMaxWidth(Double.MAX_VALUE);
        Label barText = new Label();
        barText.getStyleClass().add("totem-progress-text");
        if (!s.hatched()) {
            double p = Math.min(1, s.streak() / (double) edu.linkup.model.Streak.VISIBLE_FROM);
            bar.setProgress(p);
            barText.setText(edu.linkup.utils.I18n.f("totem.egg_progress", "{0} з {1} днів", String.valueOf(s.streak()), String.valueOf(edu.linkup.model.Streak.VISIBLE_FROM)));
        } else if (s.nextStageXp() > 0) {
            int from = edu.linkup.model.Streak.STAGE_XP[s.stage()], to = s.nextStageXp();
            bar.setProgress(Math.max(0, Math.min(1, (s.xp() - from) / (double) (to - from))));
            barText.setText(edu.linkup.utils.I18n.f("totem.next", "До етапу «{0}» залишилось спільних днів: {1}", stageName(s.stage() + 1), String.valueOf(to - s.xp())));
        } else {
            bar.setProgress(1);
            barText.setText(tr("totem.max", "Максимальний етап — справжня легенда!"));
        }
        VBox prog = new VBox(4, bar, barText);
        prog.setAlignment(Pos.CENTER);
        prog.setPadding(new Insets(2, 6, 0, 6));
        content.getChildren().add(prog);

        // Статистика
        HBox stats = new HBox(8,
                totemStat(IC_LINK, "totem-ic-link", String.valueOf(s.streak()), tr("streak.stat_streak", "ланцюжок")),
                totemStat(IC_TROPHY, "totem-ic-trophy", String.valueOf(s.best()), tr("streak.stat_best", "рекорд")),
                totemStat(IC_PEOPLE, "totem-ic-people", String.valueOf(s.xp()), tr("streak.stat_days", "спільних днів")));
        stats.setAlignment(Pos.CENTER);
        content.getChildren().add(stats);

        // Сьогодні
        String partner = chat.getName() != null && !chat.getName().isBlank() ? chat.getName().split(" ")[0] : tr("common.contact", "Співрозмовник");
        Label todayL = new Label(tr("streak.today", "Сьогодні") + ":");
        todayL.getStyleClass().add("totem-today");
        HBox today = new HBox(8, todayL, todayPill(tr("streak.you", "ви"), s.todayMe()), todayPill(partner, s.todayOther()));
        today.setAlignment(Pos.CENTER);
        String hintText = s.todayDone()
                ? (s.hatched() ? tr("streak.saved", "Сьогоднішній день зараховано — тотем щасливий!")
                               : tr("streak.saved_egg", "Сьогоднішній день зараховано — яйце стало теплішим!"))
                : s.visible() ? tr("streak.risk", "Напишіть одне одному до кінця дня, щоб не розірвати ланцюжок.")
                : tr("streak.how", "День зараховується, коли пишете обоє. Тотем росте від спільних днів і засинає, коли ланцюжок рветься.");
        Label hint = new Label(hintText);
        hint.getStyleClass().add("lu-dialog-text");
        hint.setWrapText(true);
        hint.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        Button ok = new Button(tr("common.ok", "OK"));
        ok.getStyleClass().add("lu-dialog-primary");
        ok.setMaxWidth(Double.MAX_VALUE);
        ok.setOnAction(e -> close.run());
        content.getChildren().addAll(today, hint, ok);

        content.setOpacity(0);
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, content);
        f.setToValue(1);
        f.play();
    }

    private static final String IC_TROPHY = "M21.75 6L19.5 6L19.5 4.5A0.75 0.75 0 0 0 18.75 3.75L5.25 3.75A0.75 0.75 0 0 0 4.5 4.5L4.5 6L2.25 6A1.5 1.5 0 0 0 0.75 7.5L0.75 9A3.75 3.75 0 0 0 4.5 12.75L4.84 12.75A7.51 7.51 0 0 0 11.25 17.96L11.25 20.25L9 20.25A0.75 0.75 0 0 0 9 21.75L15 21.75A0.75 0.75 0 0 0 15 20.25L12.75 20.25L12.75 17.96C15.74 17.66 18.23 15.56 19.13 12.75L19.5 12.75A3.75 3.75 0 0 0 23.25 9L23.25 7.5A1.5 1.5 0 0 0 21.75 6ZM4.5 11.25A2.25 2.25 0 0 1 2.25 9L2.25 7.5L4.5 7.5L4.5 10.5Q4.5 10.88 4.54 11.25ZM18 10.42C18 13.75 15.28 16.48 12 16.5A6 6 0 0 1 6 10.5L6 5.25L18 5.25ZM21.75 9A2.25 2.25 0 0 1 19.5 11.25L19.45 11.25A7.67 7.67 0 0 0 19.5 10.42L19.5 7.5L21.75 7.5Z";
    private static final String IC_PEOPLE = "M10.99 14.8A5.62 5.62 0 1 0 4.76 14.8A8.98 8.98 0 0 0 0.33 18.34A0.75 0.75 0 1 0 1.59 19.16A7.5 7.5 0 0 1 14.16 19.16A0.75 0.75 0 0 0 15.42 18.34A8.98 8.98 0 0 0 10.99 14.8ZM3.75 10.12A4.12 4.12 0 1 1 7.88 14.25A4.13 4.13 0 0 1 3.75 10.12ZM23.45 19.38A0.75 0.75 0 0 1 22.41 19.16A7.48 7.48 0 0 0 16.12 15.75A0.75 0.75 0 0 1 16.12 14.25A4.12 4.12 0 1 0 14.59 6.29A0.75 0.75 0 1 1 14.04 4.9A5.62 5.62 0 0 1 19.24 14.8A8.98 8.98 0 0 1 23.67 18.34A0.75 0.75 0 0 1 23.45 19.38Z";
    private static final String IC_CHECK_CIRCLE = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25ZM16.28 9.22A0.75 0.75 0 0 1 16.28 10.28L11.03 15.53A0.75 0.75 0 0 1 9.97 15.53L7.72 13.28A0.75 0.75 0 0 1 8.78 12.22L10.5 13.94L15.22 9.22A0.75 0.75 0 0 1 16.28 9.22Z";
    private static final String IC_EMPTY_CIRCLE = "M12 2.25A9.75 9.75 0 1 0 21.75 12A9.76 9.76 0 0 0 12 2.25ZM12 20.25A8.25 8.25 0 1 1 20.25 12A8.26 8.26 0 0 1 12 20.25Z";

    private HBox todayPill(String who, boolean done) {
        SVGPath ic = new SVGPath();
        ic.setContent(done ? IC_CHECK_CIRCLE : IC_EMPTY_CIRCLE);
        ic.getStyleClass().add(done ? "totem-check-on" : "totem-check-off");
        ic.setScaleX(0.7);
        ic.setScaleY(0.7);
        StackPane ib = new StackPane(ic);
        ib.setMinSize(18, 18);
        ib.setMaxSize(18, 18);
        Label l = new Label(who);
        l.getStyleClass().add("totem-today-name");
        HBox pill = new HBox(4, ib, l);
        pill.setAlignment(Pos.CENTER);
        pill.getStyleClass().addAll("totem-today-pill", done ? "totem-today-done" : "totem-today-wait");
        return pill;
    }

    private VBox totemStat(String iconPath, String iconClass, String value, String caption) {
        SVGPath ic = new SVGPath();
        ic.setContent(iconPath);
        ic.getStyleClass().add(iconClass);
        ic.setScaleX(0.7);
        ic.setScaleY(0.7);
        StackPane ib = new StackPane(ic);
        ib.setMinSize(18, 18);
        ib.setMaxSize(18, 18);
        Label num = new Label(value);
        num.getStyleClass().add("totem-stat-value");
        HBox v = new HBox(3, ib, num);
        v.setAlignment(Pos.CENTER);
        Label c = new Label(caption);
        c.getStyleClass().add("totem-stat-caption");
        VBox box = new VBox(1, v, c);
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("totem-stat");
        HBox.setHgrow(box, Priority.ALWAYS);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    // ══════════════════════════════════════════════════════════
    // Анімації нових фіч: тотем, вогник, фокус, секретний чат, голосові
    // ══════════════════════════════════════════════════════════

    private boolean totemCelebrating;
    private String headerStreakChatId;
    private boolean headerStreakWasRisk;

    /** Великий момент: тотем вилупився або виріс — картка з анімацією перетворення. */
    private void showTotemCelebration(edu.linkup.model.ChatHead chat, edu.linkup.model.Streak s, int oldStage) {
        if (totemCelebrating || rootStack == null) return;
        totemCelebrating = true;
        boolean hatch = oldStage == 0;
        int species = s.hatched() ? s.species() : 0;

        StackPane stage = new StackPane();
        stage.setMinHeight(200);
        stage.setPrefHeight(200);
        stage.getStyleClass().add("totem-stage");
        Label title = new Label(hatch ? tr("totem.cel_hatch", "Тотем вилупився!") : tr("totem.cel_grow", "Тотем виріс!"));
        title.getStyleClass().add("totem-name");
        Label sub = new Label(hatch
                ? edu.linkup.utils.I18n.f("totem.cel_hatch_sub", "Знайомтеся: {0} — ваш спільний тотем із {1}", speciesName(species), chat.getName())
                : edu.linkup.utils.I18n.f("totem.cel_grow_sub", "{0} тепер — {1}", totemDisplayName(s), stageName(s.stage())));
        sub.getStyleClass().add("totem-sub");
        sub.setWrapText(true);
        sub.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        Button go = new Button(tr("totem.cel_open", "Подивитися"));
        go.getStyleClass().add("lu-dialog-primary");
        go.setMaxWidth(Double.MAX_VALUE);
        title.setOpacity(0);
        sub.setOpacity(0);
        go.setOpacity(0);
        VBox body = new VBox(10, stage, title, sub, go);
        body.setAlignment(Pos.TOP_CENTER);
        body.sceneProperty().addListener((o, was, now) -> { if (was != null && now == null) totemCelebrating = false; });
        Runnable close = showGlassSheet(body, 380);
        go.setOnAction(e -> { close.run(); openTotemSheet(chat); });

        edu.linkup.utils.TotemView before = new edu.linkup.utils.TotemView(150, species, hatch ? 0 : oldStage,
                edu.linkup.utils.TotemView.Mood.HAPPY, false);
        stage.getChildren().add(before);

        // 1) трусимо з наростанням
        Timeline shake = new Timeline();
        double[] amp = {3, -3, 5, -5, 8, -8, 11, -11, 14, -14, 0};
        for (int i = 0; i < amp.length; i++) {
            shake.getKeyFrames().add(new KeyFrame(Duration.millis(380 + i * 95), new KeyValue(before.rotateProperty(), amp[i], edu.linkup.utils.Motion.EASE_IN_OUT)));
        }
        shake.getKeyFrames().add(new KeyFrame(Duration.millis(380 + amp.length * 95),
                new KeyValue(before.scaleXProperty(), 1.12), new KeyValue(before.scaleYProperty(), 1.12)));
        shake.setOnFinished(e -> {
            // 2) спалах
            javafx.scene.shape.Circle flash = new javafx.scene.shape.Circle(80, Color.WHITE);
            flash.setScaleX(0.2);
            flash.setScaleY(0.2);
            flash.setMouseTransparent(true);
            stage.getChildren().add(flash);
            ScaleTransition fs = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, flash);
            fs.setToX(1.6);
            fs.setToY(1.6);
            FadeTransition ff = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, flash);
            ff.setFromValue(0.95);
            ff.setToValue(0);
            ParallelTransition fp = new ParallelTransition(fs, ff);
            fp.setOnFinished(ev -> stage.getChildren().remove(flash));
            fp.play();

            // 3) поява нової форми
            stage.getChildren().remove(before);
            edu.linkup.utils.TotemView after = new edu.linkup.utils.TotemView(150, species, s.stage(),
                    edu.linkup.utils.TotemView.Mood.HAPPY, true);
            after.setScaleX(0.15);
            after.setScaleY(0.15);
            stage.getChildren().add(0, after);
            ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, after);
            pop.setToX(1);
            pop.setToY(1);
            pop.setInterpolator(SETTINGS_SPRING);
            pop.play();
            installTotemTap(after);

            javafx.scene.layout.Pane layer = edu.linkup.utils.Celebrate.layer(rootStack);
            javafx.geometry.Point2D c = edu.linkup.utils.Celebrate.center(layer, stage);
            edu.linkup.utils.Celebrate.burst(layer, c.getX(), c.getY(), hatch ? edu.linkup.utils.Celebrate.PARTY : edu.linkup.utils.Celebrate.LINKS, 54, 170);
            edu.linkup.utils.Celebrate.ring(layer, c.getX(), c.getY(), Color.web("#ffcf5c"), 150, 700);
            for (int i = 0; i < 3; i++) {
                int k = i;
                PauseTransition d = new PauseTransition(Duration.millis(250 + i * 180));
                d.setOnFinished(ev -> edu.linkup.utils.Celebrate.floatUp(layer, c.getX() + (k - 1) * 40, c.getY() - 30, "✦", Color.web("#ffcf5c"), 16));
                d.play();
            }

            // 4) текст
            int i = 0;
            for (Node n : new Node[]{title, sub, go}) {
                n.setTranslateY(10);
                FadeTransition tf = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
                tf.setToValue(1);
                tf.setDelay(Duration.millis(350 + i * 110));
                TranslateTransition tt = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, n);
                tt.setToY(0);
                tt.setDelay(Duration.millis(350 + i * 110));
                tt.setInterpolator(SETTINGS_SPRING);
                new ParallelTransition(tf, tt).play();
                i++;
            }
        });
        if (edu.linkup.utils.Motion.reduced()) shake.setRate(40);   // без трусіння — одразу нова форма
        shake.play();
    }

    /** Тотем реагує на клік: підстрибує й пускає сердечка. */
    private void installTotemTap(edu.linkup.utils.TotemView totem) {
        totem.setCursor(javafx.scene.Cursor.HAND);
        totem.setPickOnBounds(true);
        totem.setOnMouseClicked(e -> {
            e.consume();
            Timeline jump = new Timeline(
                    new KeyFrame(Duration.ZERO,
                            new KeyValue(totem.translateYProperty(), 0),
                            new KeyValue(totem.scaleXProperty(), 1),
                            new KeyValue(totem.scaleYProperty(), 1)),
                    new KeyFrame(Duration.millis(90),
                            new KeyValue(totem.scaleXProperty(), 1.08, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(totem.scaleYProperty(), 0.9, edu.linkup.utils.Motion.EASE_OUT)),
                    new KeyFrame(edu.linkup.utils.Motion.ui(260),
                            new KeyValue(totem.translateYProperty(), -22, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(totem.scaleXProperty(), 0.95),
                            new KeyValue(totem.scaleYProperty(), 1.06)),
                    new KeyFrame(edu.linkup.utils.Motion.ui(440),
                            new KeyValue(totem.translateYProperty(), 0, edu.linkup.utils.Motion.EASE_IN),
                            new KeyValue(totem.scaleXProperty(), 1.06),
                            new KeyValue(totem.scaleYProperty(), 0.92)),
                    new KeyFrame(edu.linkup.utils.Motion.ui(560),
                            new KeyValue(totem.scaleXProperty(), 1, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(totem.scaleYProperty(), 1, edu.linkup.utils.Motion.EASE_OUT)));
            jump.play();
            if (rootStack == null) return;
            javafx.scene.layout.Pane layer = edu.linkup.utils.Celebrate.layer(rootStack);
            javafx.geometry.Point2D c = edu.linkup.utils.Celebrate.center(layer, totem);
            for (int i = 0; i < 3; i++) {
                int k = i;
                PauseTransition d = new PauseTransition(Duration.millis(i * 120));
                d.setOnFinished(ev -> edu.linkup.utils.Celebrate.floatUp(layer, c.getX() + (k - 1) * 22, c.getY() - 40, "♥", Color.web("#ff6b9a"), 15 + k * 2));
                d.play();
            }
        });
    }

    /** Живий вогник у шапці: мерехтить, а коли день зараховано — спалахує. */
    private void animateHeaderStreak(HBox chip, edu.linkup.model.Streak s, String chatId) {
        boolean sameChat = chatId.equals(headerStreakChatId);
        boolean ignite = sameChat && headerStreakWasRisk && !s.atRisk() && s.visible();
        headerStreakChatId = chatId;
        headerStreakWasRisk = s.atRisk();

        Node linkBox = chip.lookup(".streak-link-box");
        Node left = chip.lookup("#link-left"), right = chip.lookup("#link-right"), bar = chip.lookup("#link-bar");
        boolean calm = edu.linkup.utils.Motion.reduced();
        if (calm) { /* без декоративного руху */ }
        else if (linkBox != null && !s.atRisk()) {
            // Ціла ланка ледь гойдається, як підвіска на ланцюжку
            RotateTransition sway = new RotateTransition(Duration.millis(1400), linkBox);
            sway.setFromAngle(-7);
            sway.setToAngle(7);
            sway.setAutoReverse(true);
            sway.setCycleCount(Animation.INDEFINITE);
            sway.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
            sway.play();
            chip.sceneProperty().addListener((o, was, now) -> { if (was != null && now == null) sway.stop(); });
        } else if (left != null && right != null) {
            // Розімкнена ланка «тягнеться» одна до одної — нагадування, що треба написати
            Timeline reach = new Timeline(
                    new KeyFrame(Duration.ZERO, new KeyValue(left.translateXProperty(), -2.6), new KeyValue(right.translateXProperty(), 2.6)),
                    new KeyFrame(Duration.millis(900), new KeyValue(left.translateXProperty(), -1.2, edu.linkup.utils.Motion.EASE_IN_OUT),
                            new KeyValue(right.translateXProperty(), 1.2, edu.linkup.utils.Motion.EASE_IN_OUT)));
            reach.setAutoReverse(true);
            reach.setCycleCount(Animation.INDEFINITE);
            reach.play();
            chip.sceneProperty().addListener((o, was, now) -> { if (was != null && now == null) reach.stop(); });
        }
        if (ignite && !calm && left != null && right != null && bar != null) {
            // Ланка замикається: кільця зіштовхуються, перемичка «клацає»
            left.setTranslateX(-5);
            right.setTranslateX(5);
            bar.setOpacity(0);
            Timeline snap = new Timeline(
                    new KeyFrame(edu.linkup.utils.Motion.ui(260), new KeyValue(left.translateXProperty(), 0.6, edu.linkup.utils.Motion.EASE_IN),
                            new KeyValue(right.translateXProperty(), -0.6, edu.linkup.utils.Motion.EASE_IN)),
                    new KeyFrame(edu.linkup.utils.Motion.ui(340), new KeyValue(left.translateXProperty(), 0, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(right.translateXProperty(), 0, edu.linkup.utils.Motion.EASE_OUT),
                            new KeyValue(bar.opacityProperty(), 1)));
            snap.play();
        }
        if (ignite && !calm && rootStack != null) {
            Platform.runLater(() -> {
                javafx.scene.layout.Pane layer = edu.linkup.utils.Celebrate.layer(rootStack);
                javafx.geometry.Point2D c = edu.linkup.utils.Celebrate.center(layer, chip);
                edu.linkup.utils.Celebrate.burst(layer, c.getX(), c.getY(), edu.linkup.utils.Celebrate.LINKS, 26, 70);
                edu.linkup.utils.Celebrate.ring(layer, c.getX(), c.getY(), Color.web("#7f6bff"), 46, 520);
                edu.linkup.utils.Celebrate.floatUp(layer, c.getX(), c.getY() - 14, "+1", Color.web(edu.linkup.utils.Design.ACCENT), 15);
                ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, chip);
                pop.setFromX(1.25);
                pop.setFromY(1.25);
                pop.setToX(1);
                pop.setToY(1);
                pop.setInterpolator(SETTINGS_SPRING);
                pop.play();
            });
        }
    }

    /** Фокус увімкнено: від кнопки по вікну розходяться спокійні хвилі, краї ледь темніють. */
    private void playFocusWave(boolean on) {
        if (edu.linkup.utils.Motion.reduced()) return;
        if (rootStack == null || focusBtn == null || focusBtn.getScene() == null) return;
        javafx.scene.layout.Pane layer = edu.linkup.utils.Celebrate.layer(rootStack);
        javafx.geometry.Point2D c = edu.linkup.utils.Celebrate.center(layer, focusBtn);
        double far = Math.hypot(rootStack.getWidth(), rootStack.getHeight());
        Color col = Color.web("#8e7bff", on ? 0.55 : 0.35);
        for (int i = 0; i < (on ? 3 : 2); i++) {
            int k = i;
            PauseTransition d = new PauseTransition(Duration.millis(i * 220));
            d.setOnFinished(e -> edu.linkup.utils.Celebrate.ring(layer, c.getX(), c.getY(), col, on ? far : far * 0.4, on ? 1500 + k * 120 : 900));
            d.play();
        }
        if (!on) return;
        Region vignette = new Region();
        vignette.setMouseTransparent(true);
        vignette.setManaged(false);
        vignette.resize(rootStack.getWidth(), rootStack.getHeight());
        vignette.setStyle("-fx-background-color: radial-gradient(center 50% 50%, radius 75%, transparent 55%, rgba(108, 92, 231, 0.22));");
        vignette.setOpacity(0);
        layer.getChildren().add(0, vignette);
        Timeline t = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(vignette.opacityProperty(), 0)),
                new KeyFrame(edu.linkup.utils.Motion.ui(450), new KeyValue(vignette.opacityProperty(), 1, edu.linkup.utils.Motion.EASE_OUT)),
                new KeyFrame(Duration.millis(1700), new KeyValue(vignette.opacityProperty(), 0, edu.linkup.utils.Motion.EASE_IN)));
        t.setOnFinished(e -> {
            layer.getChildren().remove(vignette);
            if (layer.getChildren().isEmpty() && layer.getParent() instanceof Pane p) p.getChildren().remove(layer);
        });
        t.play();
    }

    /** Захищене з'єднання встановлено: замок «замикається» посеред чату. */
    private void playSecretSeal() {
        if (edu.linkup.utils.Motion.reduced()) return;
        if (rootStack == null || messagesContainer == null || messagesContainer.getScene() == null) return;
        javafx.scene.layout.Pane layer = edu.linkup.utils.Celebrate.layer(rootStack);
        Node anchor = messagesScroll != null ? messagesScroll : messagesContainer;
        javafx.geometry.Point2D c = edu.linkup.utils.Celebrate.center(layer, anchor);

        SVGPath lock = new SVGPath();
        lock.setContent(IC_LOCK);
        lock.setFill(Color.WHITE);
        lock.setScaleX(2.4);
        lock.setScaleY(2.4);
        StackPane badge = new StackPane(lock);
        badge.setStyle("-fx-background-color: linear-gradient(to bottom right, #3ee08a, #00a86b); -fx-background-radius: 44;"
                + " -fx-effect: dropshadow(gaussian, rgba(0,168,98,0.5), 26, 0.25, 0, 6);");
        badge.setMinSize(88, 88);
        badge.setMaxSize(88, 88);
        badge.resize(88, 88);
        badge.setManaged(false);
        badge.setLayoutX(c.getX() - 44);
        badge.setLayoutY(c.getY() - 44);
        badge.setScaleX(0);
        badge.setScaleY(0);
        layer.getChildren().add(badge);

        ScaleTransition in = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, badge);
        in.setToX(1);
        in.setToY(1);
        in.setInterpolator(SETTINGS_SPRING);
        // «клац»: замок трохи опускається, як дужка, що закрилась
        TranslateTransition click = new TranslateTransition(edu.linkup.utils.Motion.T_FAST, lock);
        click.setFromY(-6);
        click.setToY(0);
        click.setDelay(Duration.millis(380));
        PauseTransition hold = new PauseTransition(Duration.millis(650));
        ParallelTransition out = new ParallelTransition();
        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, badge);
        f.setToValue(0);
        ScaleTransition so = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, badge);
        so.setToX(0.7);
        so.setToY(0.7);
        out.getChildren().addAll(f, so);
        out.setOnFinished(e -> {
            layer.getChildren().remove(badge);
            if (layer.getChildren().isEmpty() && layer.getParent() instanceof Pane p) p.getChildren().remove(layer);
        });
        in.setOnFinished(e -> {
            edu.linkup.utils.Celebrate.ring(layer, c.getX(), c.getY(), Color.web("#00b36b", 0.8), 130, 650);
            edu.linkup.utils.Celebrate.burst(layer, c.getX(), c.getY(),
                    new Color[]{Color.web("#3ee08a"), Color.web("#00a86b"), Color.web("#b8ffd9")}, 22, 90);
        });
        new javafx.animation.SequentialTransition(new ParallelTransition(in, click), hold, out).play();
    }

    /** Кнопки-іконки отримують назву для екранного диктора і підказку при наведенні. */
    private void setupAccessibleLabels() {
        a11y(chatSearchButton, tr("a11y.search_chat", "Пошук у чаті"));
        a11y(btnChatOptions, tr("a11y.chat_menu", "Меню чату"));
        a11y(attachBtn, tr("a11y.attach", "Прикріпити файл"));
        a11y(btnVoiceCall, tr("call.voice", "Аудіодзвінок"));
        a11y(btnVideoCall, tr("call.video", "Відеодзвінок"));
        a11y(micBtn, tr("voice.record", "Записати голосове"));
        a11y(focusBtn, tr("focus.title", "Режим фокусу"));
        if (inputField != null && inputField.getParent() instanceof HBox capsule) {
            for (Node n : capsule.getChildren()) {
                if (!(n instanceof Button b) || n == attachBtn || n == micBtn) continue;
                if (b.getStyleClass().contains("send-button")) a11y(b, tr("a11y.send", "Надіслати"));
                else if (b.getAccessibleText() == null) a11y(b, tr("a11y.stickers", "Стікери та емодзі"));
            }
        }
    }

    private static void a11y(Control c, String text) {
        if (c == null || text == null) return;
        c.setAccessibleText(text);
        if (c.getTooltip() == null) c.setTooltip(new Tooltip(text));
    }

    private static boolean isInside(Node n, Node parent) {
        for (Node c = n; c != null; c = c.getParent()) if (c == parent) return true;
        return false;
    }

    /** Нове нагадування з текстом (без прив'язки до повідомлення). */
    private void openNewReminder() {
        VBox body = new VBox(10);
        sheetHeader(body, tr("planner.new", "Нове нагадування"), null);
        TextField text = new TextField();
        text.setPromptText(tr("planner.new_prompt", "Про що нагадати?"));
        text.getStyleClass().add("lu-dialog-search");
        Button next = new Button(tr("planner.pick_time", "Обрати час"));
        next.getStyleClass().add("lu-dialog-primary");
        next.setMaxWidth(Double.MAX_VALUE);
        body.getChildren().addAll(text, next);
        final Runnable close = showGlassSheet(body, 380);
        Platform.runLater(text::requestFocus);
        Runnable go = () -> {
            String t = text.getText().trim();
            if (t.isEmpty()) { text.requestFocus(); return; }
            close.run();
            String notesId = cachedNotesChatId();
            openWhenPicker(tr("planner.remind_me", "Нагадати мені"), t, when -> new Thread(() -> {
                try {
                    java.time.LocalDateTime at = edu.linkup.utils.PlannerService.remind(notesId, null, t, when);
                    Platform.runLater(() -> showToast(edu.linkup.utils.I18n.f("planner.remind_set", "Нагадаю {0}", formatWhen(at != null ? at : when))));
                } catch (Exception ex) {
                    Platform.runLater(() -> showToast(tr("planner.error", "Не вдалося зберегти. Спробуйте ще раз")));
                }
            }, "remind-new").start());
        };
        next.setOnAction(e -> go.run());
        text.setOnAction(e -> go.run());
    }

    // ───────────── відкладене надсилання ─────────────

    private void scheduleCurrentInput() {
        if (currentChatHead == null || inputField == null || inputField.isDisabled()) return;
        String text = inputField.getText().trim();
        if (text.isEmpty()) { showToast(tr("planner.type_first", "Спершу напишіть текст")); return; }
        String chatId = currentChatHead.getChatId();
        String replyTo = replyingToMessage != null ? replyingToMessage.getId() : null;
        openWhenPicker(tr("planner.send_later", "Надіслати пізніше"), text, when -> {
            inputField.clear();
            exitSpecialModes();
            new Thread(() -> {
                try {
                    java.time.LocalDateTime at = edu.linkup.utils.PlannerService.schedule(chatId, text, when, replyTo);
                    Platform.runLater(() -> {
                        showToast(edu.linkup.utils.I18n.f("planner.scheduled_set", "Надішлемо {0}", formatWhen(at != null ? at : when)));
                        refreshScheduled();
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        if (inputField.getText().isEmpty()) inputField.setText(text);
                        showToast(tr("planner.error", "Не вдалося зберегти. Спробуйте ще раз"));
                    });
                }
            }, "schedule").start();
        });
    }

    /** Чи настав час якогось із запланованих (тоді список треба оновити). */
    private boolean scheduledDue() {
        java.time.LocalDateTime soon = java.time.LocalDateTime.now().plusSeconds(1);
        for (edu.linkup.utils.PlannerService.Scheduled s : currentScheduled) if (s.sendAt() != null && !s.sendAt().isAfter(soon)) return true;
        return false;
    }

    /** Оновити смужку «заплановано» для відкритого чату. */
    private void refreshScheduled() {
        edu.linkup.model.ChatHead chat = currentChatHead;
        if (chat == null || scheduledStrip == null) return;
        String chatId = chat.getChatId();
        new Thread(() -> {
            List<edu.linkup.utils.PlannerService.Scheduled> items = edu.linkup.utils.PlannerService.scheduled(chatId);
            Platform.runLater(() -> {
                if (currentChatHead == null || !chatId.equals(currentChatHead.getChatId())) return;
                currentScheduled = items;
                boolean show = !items.isEmpty();
                if (show) {
                    String next = formatWhen(items.get(0).sendAt());
                    scheduledStripText.setText(items.size() == 1
                            ? edu.linkup.utils.I18n.f("planner.strip_one", "Заплановано повідомлення · {0}", next)
                            : edu.linkup.utils.I18n.f("planner.strip_many", "Заплановано: {0} · найближче {1}", String.valueOf(items.size()), next));
                }
                if (show != scheduledStrip.isVisible()) {
                    if (show) {
                        scheduledStrip.setVisible(true);
                        scheduledStrip.setManaged(true);
                        scheduledStrip.setOpacity(0);
                        scheduledStrip.setTranslateY(8);
                        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, scheduledStrip);
                        f.setToValue(1);
                        TranslateTransition t = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, scheduledStrip);
                        t.setToY(0);
                        t.setInterpolator(SETTINGS_SPRING);
                        new ParallelTransition(f, t).play();
                    } else {
                        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, scheduledStrip);
                        f.setToValue(0);
                        f.setOnFinished(e -> { scheduledStrip.setVisible(false); scheduledStrip.setManaged(false); });
                        f.play();
                    }
                }
            });
        }, "scheduled").start();
    }

    private void openScheduledSheet() {
        if (currentScheduled.isEmpty()) return;
        VBox body = new VBox(6);
        sheetHeader(body, tr("planner.scheduled", "Заплановані повідомлення"), null);
        VBox list = new VBox(4);
        ScrollPane scroll = new ScrollPane(list);
        scroll.setFitToWidth(true);
        scroll.setMaxHeight(360);
        scroll.getStyleClass().add("planner-scroll");
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        body.getChildren().add(scroll);
        final Runnable close = showGlassSheet(body, 420);

        for (edu.linkup.utils.PlannerService.Scheduled sch : currentScheduled) {
            Label when = new Label(formatWhen(sch.sendAt()));
            when.getStyleClass().add("planner-when");
            Label text = new Label(buildNotificationPreview(sch.content()));
            text.getStyleClass().add("planner-row-text");
            text.setWrapText(true);
            text.setMaxHeight(38);
            VBox info = new VBox(2, when, text);
            HBox.setHgrow(info, Priority.ALWAYS);
            Button now = new Button(tr("planner.send_now", "Надіслати зараз"));
            now.getStyleClass().add("lu-dialog-ghost");
            Button del = new Button();
            SVGPath xi = new SVGPath();
            xi.setContent(IC_CLOSE);
            xi.getStyleClass().add("reminder-close-icon");
            xi.setScaleX(0.6);
            xi.setScaleY(0.6);
            del.setGraphic(xi);
            del.getStyleClass().add("reminder-close");
            Tooltip.install(del, new Tooltip(tr("common.cancel", "Скасувати")));
            HBox row = new HBox(10, info, now, del);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("planner-row");
            Runnable removeRow = () -> {
                FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_FAST, row);
                f.setToValue(0);
                f.setOnFinished(ev -> {
                    list.getChildren().remove(row);
                    if (list.getChildren().isEmpty()) close.run();
                });
                f.play();
            };
            now.setOnAction(e -> {
                removeRow.run();
                new Thread(() -> {
                    edu.linkup.utils.PlannerService.sendScheduledNow(sch.id());
                    Platform.runLater(this::refreshScheduled);
                }, "scheduled-now").start();
            });
            del.setOnAction(e -> {
                removeRow.run();
                new Thread(() -> {
                    edu.linkup.utils.PlannerService.cancelScheduled(sch.id());
                    Platform.runLater(this::refreshScheduled);
                }, "scheduled-cancel").start();
            });
            list.getChildren().add(row);
        }
    }
}

