package edu.linkup.controller;

import edu.linkup.model.User;
import edu.linkup.utils.*;
import javafx.animation.*;
import javafx.application.Platform;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.embed.swing.SwingFXUtils;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.fxml.Initializable;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.CacheHint;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.effect.BoxBlur;
import javafx.scene.effect.DropShadow;
import javafx.scene.effect.GaussianBlur;
import javafx.scene.image.Image;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.ImagePattern;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.SVGPath;
import javafx.stage.FileChooser;
import javafx.stage.Modality;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.scene.image.ImageView;
import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AuthController implements Initializable {

    private static final Interpolator SMOOTH_CURVE = edu.linkup.utils.Motion.EASE_OUT;
    private static final Interpolator ELASTIC_POP = edu.linkup.utils.Motion.SPRING;

    @FXML private AnchorPane rootPane;
    @FXML private StackPane formsContainer;
    @FXML private StackPane roundedContainer;
    @FXML private Pane dynamicBgPane;
    @FXML private HBox customTitleBar;
    @FXML private Label logoLabel;

    @FXML private Pane bgImage;
    @FXML private LinkUpEmblem logoEmblem;
    @FXML private Label lblLoginSubtitle;
    @FXML private HBox loginEmailCapsule;
    @FXML private Label loginError;
    @FXML private Button btnQrLogin;
    @FXML private Button btnGoogle;
    @FXML private HBox authOrRow;
    @FXML private Label lblAuthOr;
    @FXML private Button btnRegisterBack, btnTwoFactorBack, btnQrBack;
    @FXML private Label lblTwoFactorTitle, lblQrTitle, lblQrSubtitle;
    @FXML private GlassPane loginGlass;
    @FXML private GlassPane registerGlass;
    @FXML private GlassPane qrGlass;

    @FXML private StackPane loginForm;
    @FXML private TextField loginUsername;
    @FXML private Button btnLogin;
    @FXML private CheckBox rememberMeCheckbox;

    @FXML private StackPane registerForm;
    @FXML private TextField regName;
    @FXML private TextField regSurname;
    @FXML private TextField regEmail;
    @FXML private Button btnRegister;
    @FXML private Button btnAvatar;
    @FXML private Circle avatarCircle;

    @FXML private Button btnWindowMin;
    @FXML private Button btnWindowClose;
    @FXML private Label lblRegisterTitle;

    // Хмарний пароль (другий крок входу)
    @FXML private StackPane twoFactorForm;
    @FXML private GlassPane twoFactorGlass;
    @FXML private HBox twoFactorCapsule;
    @FXML private PasswordField twoFactorField;
    @FXML private Label twoFactorError;
    @FXML private Label lblTwoFactorHint;
    @FXML private Label lblTwoFactorSubtitle;
    @FXML private Button btnTwoFactor;
    @FXML private Button btnTwoFactorForgot;
    private String pendingEmail;
    private String pendingTicket;
    private boolean pendingRemember;
    private boolean forgotArmed = false;

    @FXML private StackPane qrForm;
    @FXML private ImageView qrCodeImageView;
    @FXML private Label qrStatusLabel;

    private SupabaseService supabaseService;
    private final EmailService emailService = EmailService.getInstance();
    private User currentUser;
    private File selectedAvatarFile;
    private String verifiedEmailForRegistration;
    private String registrationTicket;
    /** Фото профілю Google — аватар за замовчуванням при реєстрації через Google. */
    private String googleAvatarUrl;

    private boolean isReconnecting = false;
    private double xOffset = 0, yOffset = 0;
    private PauseTransition retryTimer;
    private StackPane reconnectingOverlay;

    private final String DEFAULT_AVATAR_URL = "https://xaamrjtilqulkgnyearz.supabase.co/storage/v1/object/public/avatars/avatar_dfolt.png";

    // ─── ПОЛЯ ПАТЧУ 1 ТА 3: БЕЗПЕКА, ОБМЕЖЕННЯ ТА ПУЛ ПОТОКІВ ─────────────────
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final Map<String, Long> lastCodeSentTime = new ConcurrentHashMap<>();
    private static final long RATE_LIMIT_MS = 60_000; // 1 хвилина обмеження спаму запитів

    private String currentQrToken = null;
    private boolean isWaitingForQr = false;

    // Багатопотоковий виконавець задач (не блокує закриття застосунку завдяки Daemon потокам)
    private final ExecutorService executor = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r);
        t.setDaemon(true);
        t.setName("linkup-auth-" + t.threadId());
        return t;
    });

    private void setupTextFieldAnimations() {
        String promptExample = "your.email@example.com";
        Timeline typewriter = new Timeline();

        for (int i = 0; i <= promptExample.length(); i++) {
            final String text = promptExample.substring(0, i);
            KeyFrame frame = new KeyFrame(Duration.millis(80 * i), e -> loginUsername.setPromptText(text));
            typewriter.getKeyFrames().add(frame);
        }

        typewriter.getKeyFrames().add(new KeyFrame(Duration.millis(80 * promptExample.length() + 2000), e -> loginUsername.setPromptText("")));
        typewriter.setCycleCount(Animation.INDEFINITE);
        edu.linkup.utils.AnimGuard.bind(typewriter, loginUsername);
        typewriter.play();

        final Timeline[] transition = {null};

        loginUsername.focusedProperty().addListener((obs, wasFocused, isNowFocused) -> {
            if (transition[0] != null) transition[0].stop();
            transition[0] = new Timeline();

            if (isNowFocused) {
                typewriter.pause();
                String current = loginUsername.getPromptText();
                if (current == null) current = "";

                for (int i = 0; i <= current.length(); i++) {
                    final String text = current.substring(0, current.length() - i);
                    transition[0].getKeyFrames().add(new KeyFrame(Duration.millis(15 * i), e -> loginUsername.setPromptText(text)));
                }

                transition[0].getKeyFrames().add(new KeyFrame(Duration.millis(15 * current.length() + 10), e -> loginUsername.setPromptText(tr("auth.login.prompt_email", "Електронна пошта"))));
                transition[0].play();

            } else if (loginUsername.getText().isEmpty()) {
                String current = loginUsername.getPromptText();
                if (current == null) current = "";

                for (int i = 0; i <= current.length(); i++) {
                    final String text = current.substring(0, current.length() - i);
                    transition[0].getKeyFrames().add(new KeyFrame(Duration.millis(15 * i), e -> loginUsername.setPromptText(text)));
                }

                transition[0].setOnFinished(e -> typewriter.playFromStart());
                transition[0].play();
            }
        });

        loginUsername.textProperty().addListener((obs, oldText, newText) -> {
            if (newText.length() > oldText.length()) {
                ScaleTransition pop = new ScaleTransition(edu.linkup.utils.Motion.T_PRESS, loginUsername);
                pop.setFromX(1.02); pop.setFromY(1.02);
                pop.setToX(1.03); pop.setToY(1.03);
                pop.setAutoReverse(true);
                pop.setCycleCount(2);
                pop.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);
                pop.play();
            }
        });
    }

    @Override
    public void initialize(URL location, ResourceBundle resources) {
        edu.linkup.utils.UpdateManager.checkForUpdates(supabaseService);
        setupWindow();
        setupTheme();
        setupAnimations();
        setupTextFieldAnimations();
        EmailInputHelper.install(loginUsername);
        loginUsername.textProperty().addListener((o, a, b) -> clearLoginError());
        formsContainer.setVisible(true);
        formsContainer.setDisable(false);
        Platform.runLater(this::playEntryAnimation);

        Platform.runLater(() -> {
            rootPane.requestFocus();
            String existingStyle = rootPane.getStyle();
            if (existingStyle == null) existingStyle = "";
            rootPane.setStyle(existingStyle + "; -fx-background-color: transparent !important;");
        });

        applyTranslations();
        edu.linkup.utils.LanguageManager.getInstance().addLanguageChangeListener(this::applyTranslations);
        stopQrWhenWindowCloses();
        hideGoogleIfDisabled();
    }

    /** Вікно входу закрили (або замінили сцену після входу) — припиняємо опитування QR. */
    private void stopQrWhenWindowCloses() {
        javafx.beans.value.ChangeListener<javafx.stage.Window> onWindow = (o, oldW, w) -> {
            if (w == null) { stopQrSession(); return; }
            w.showingProperty().addListener((ob, was, showing) -> { if (!showing) stopQrSession(); });
        };
        rootPane.sceneProperty().addListener((o, oldScene, scene) -> {
            if (oldScene != null) stopQrSession();
            if (scene != null) {
                scene.windowProperty().addListener(onWindow);
                if (scene.getWindow() != null) onWindow.changed(null, null, scene.getWindow());
            }
        });
        if (rootPane.getScene() != null) {
            rootPane.getScene().windowProperty().addListener(onWindow);
            if (rootPane.getScene().getWindow() != null) onWindow.changed(null, null, rootPane.getScene().getWindow());
        }
    }

    private void applyTranslations() {
        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();

        if (loginUsername != null) loginUsername.setPromptText(lang.getString("auth.login.prompt_email"));
        if (rememberMeCheckbox != null) rememberMeCheckbox.setText(lang.getString("auth.login.remember_me"));
        if (btnLogin != null) btnLogin.setText(lang.getString("auth.login.btn_continue"));

        if (lblRegisterTitle != null) lblRegisterTitle.setText(lang.getString("auth.register.title"));
        if (btnAvatar != null) btnAvatar.setText(lang.getString("auth.register.btn_avatar"));
        if (regName != null) regName.setPromptText(lang.getString("auth.register.prompt_name"));
        if (regSurname != null) regSurname.setPromptText(lang.getString("auth.register.prompt_surname"));
        if (regEmail != null) regEmail.setPromptText(lang.getString("auth.register.prompt_email"));
        if (btnRegister != null) btnRegister.setText(lang.getString("auth.register.btn_signup"));

        if (lblLoginSubtitle != null) lblLoginSubtitle.setText(tr("auth.login.subtitle", "Увійдіть за допомогою пошти"));
        if (btnQrLogin != null) btnQrLogin.setText(tr("auth.login.btn_qr", "Увійти через QR"));
        if (btnGoogle != null) btnGoogle.setText(tr("auth.google.btn", "Продовжити з Google"));
        if (lblAuthOr != null) lblAuthOr.setText(tr("auth.or", "або"));
        if (btnRegisterBack != null) btnRegisterBack.setText(tr("common.back", "Назад"));
        if (lblTwoFactorTitle != null) lblTwoFactorTitle.setText(tr("auth.tf.title", "Хмарний пароль"));
        if (twoFactorField != null) twoFactorField.setPromptText(tr("auth.tf.prompt", "Пароль"));
        if (btnTwoFactor != null) btnTwoFactor.setText(tr("auth.tf.btn_login", "Увійти"));
        if (btnTwoFactorForgot != null && !forgotArmed) btnTwoFactorForgot.setText(tr("auth.tf.forgot", "Забули пароль?"));
        if (btnTwoFactorBack != null) btnTwoFactorBack.setText(tr("common.back", "Назад"));
        if (lblQrTitle != null) lblQrTitle.setText(tr("auth.qr.title", "Вхід за QR-кодом"));
        if (lblQrSubtitle != null) lblQrSubtitle.setText(tr("auth.qr.subtitle", "LinkUp на телефоні → Налаштування → Підключити комп'ютер → Сканувати QR-код"));
        if (btnQrBack != null) btnQrBack.setText(tr("auth.qr.back", "Повернутися"));
    }

    private static String tr(String key, String fallback) {
        return edu.linkup.utils.I18n.tr(key, fallback);
    }

    private void setupWindow() {
        rootPane.setStyle("-fx-background-color: transparent;");
        Platform.runLater(this::setupRoundedCorners);
        makeStageDraggable();
        if (btnLogin != null) {
            btnLogin.setText(tr("auth.login.btn_continue", "Продовжити"));
        }

        formsContainer.setCache(true);
        formsContainer.setCacheHint(CacheHint.SPEED);
        dynamicBgPane.setCache(true);
        dynamicBgPane.setCacheHint(CacheHint.SPEED);
    }

    @FXML
    protected void onLoginClick() {
        String raw = loginUsername.getText();
        String email = EmailInputHelper.fixLayout(raw).trim().toLowerCase();
        if (!email.equals(raw)) loginUsername.setText(email);

        if (email.isEmpty()) {
            showLoginError(tr("auth.err.enter_email", "Введіть адресу пошти"));
            return;
        }
        if (!isValidEmail(email)) {
            showLoginError(EmailInputHelper.hasForeignChars(email)
                    ? tr("auth.err.latin_email", "Адреса пошти має бути латиницею")
                    : tr("auth.err.check_email", "Перевірте адресу пошти — наприклад, name@gmail.com"));
            return;
        }

        if (logoEmblem != null) logoEmblem.burst();

        // Кнопка стискається в кружок завантаження
        morphLoginToSpinner();

        // Код на цю пошту щойно надсилали — він ще дійсний: просто знову відкриваємо вікно коду
        Long lastSent = lastCodeSentTime.get(email);
        if (lastSent != null) {
            long elapsed = Instant.now().toEpochMilli() - lastSent;
            if (elapsed < RATE_LIMIT_MS) {
                int secondsLeft = (int) Math.ceil((RATE_LIMIT_MS - elapsed) / 1000.0);
                PauseTransition p = new PauseTransition(Duration.millis(450));
                p.setOnFinished(e -> openVerifyWindow(email, secondsLeft));
                p.play();
                return;
            }
        }

        startConnectionSequence(() -> {
            executor.submit(() -> {
                String code = String.format("%06d", 100000 + SECURE_RANDOM.nextInt(900000));
                lastCodeSentTime.put(email, Instant.now().toEpochMilli());

                try {
                    // Просто викликаємо твою оновлену функцію без передачі коду
                    emailService.sendVerificationEmail(email);

                    // Кружок лишається, поки поверх не з'явиться вікно коду
                    Platform.runLater(() -> openVerifyWindow(email, (int) (RATE_LIMIT_MS / 1000)));
                } catch (Throwable t) {
                    lastCodeSentTime.remove(email);
                    Platform.runLater(() -> {
                        restoreLoginButton();
                        showError(tr("auth.err.mail_send", "Помилка відправки листа. Перевірте підключення."));
                    });
                }
            });
        });
    }

    // ─────────────────────────── вхід через Google ───────────────────────────

    /** Сервер каже, що Google не налаштовано, — ховаємо кнопку й роздільник «або». */
    private void hideGoogleIfDisabled() {
        if (btnGoogle == null) return;
        executor.submit(() -> {
            Boolean enabled = null;
            try {
                Object v = edu.linkup.utils.EdgeFunctionClient.action("auth", "google-config").get("enabled");
                enabled = Boolean.TRUE.equals(v);
            } catch (Exception ignored) {
                // немає мережі — кнопку лишаємо, помилку покажемо при натисканні
            }
            if (Boolean.FALSE.equals(enabled)) {
                Platform.runLater(() -> {
                    for (Node n : new Node[]{btnGoogle, authOrRow}) {
                        if (n != null) { n.setVisible(false); n.setManaged(false); }
                    }
                });
            }
        });
    }

    /**
     * «Продовжити з Google»: сторінка Google у системному браузері → сервер перевіряє акаунт і видає
     * той самий квиток, що й код з пошти. Далі — звичайний вхід (з хмарним паролем, якщо він є) або реєстрація
     * з ім'ям і фото з Google.
     */
    @FXML
    protected void onGoogleClick() {
        clearLoginError();
        if (googleWaiting) {                       // повторне натискання — скасувати очікування браузера
            edu.linkup.utils.GoogleSignIn.cancel();
            return;
        }
        googleWaiting = true;
        btnGoogle.setText(tr("auth.google.waiting", "Завершіть вхід у браузері… (скасувати)"));
        executor.submit(() -> {
            try {
                edu.linkup.utils.GoogleSignIn.Result g = edu.linkup.utils.GoogleSignIn.signIn();
                emailService.putVerification(g.email(), new edu.linkup.utils.EmailService.Verification(g.ticket(), g.registered()));
                Platform.runLater(() -> {
                    googleIdle();
                    bringToFront();
                    if (!g.registered()) prefillFromGoogle(g);
                    handleVerificationSuccess(g.email());
                });
            } catch (edu.linkup.utils.GoogleSignIn.CancelledException c) {
                Platform.runLater(this::googleIdle);
            } catch (Exception ex) {
                String m = ex.getMessage() != null ? ex.getMessage() : "";
                Platform.runLater(() -> {
                    googleIdle();
                    bringToFront();
                    showLoginError(m.contains("EMAIL_NOT_VERIFIED")
                            ? tr("auth.google.err_unverified", "Пошта цього акаунта Google не підтверджена")
                            : m.contains("GOOGLE_DISABLED") || m.contains("NOT_CONFIGURED")
                            ? tr("auth.google.err_disabled", "Вхід через Google поки недоступний")
                            : m.contains("429")
                            ? tr("auth.google.err_rate", "Забагато спроб. Спробуйте пізніше")
                            : tr("auth.google.err", "Не вдалося увійти через Google. Спробуйте ще раз"));
                });
            }
        });
    }

    private boolean googleWaiting;

    private void googleIdle() {
        googleWaiting = false;
        btnGoogle.setText(tr("auth.google.btn", "Продовжити з Google"));
    }

    /** Нова реєстрація через Google: ім'я, прізвище й фото — з акаунта Google (можна змінити). */
    private void prefillFromGoogle(edu.linkup.utils.GoogleSignIn.Result g) {
        if (regName != null && regName.getText().isBlank()) regName.setText(g.firstName());
        if (regSurname != null && regSurname.getText().isBlank()) regSurname.setText(g.lastName());
        if (g.picture() != null && !g.picture().isBlank() && selectedAvatarFile == null) {
            // Google віддає 96 px — просимо 400 px для чіткого аватара
            String url = g.picture().replaceAll("=s\\d+(-c)?$", "=s400-c");
            googleAvatarUrl = url;
            Image img = new Image(url, true);
            img.progressProperty().addListener((o, a, b) -> {
                if (b.doubleValue() >= 1.0 && !img.isError()) avatarCircle.setFill(new ImagePattern(img));
            });
        }
    }

    /** Після браузера повертаємо вікно LinkUp наперед. */
    private void bringToFront() {
        if (rootPane.getScene() != null && rootPane.getScene().getWindow() instanceof Stage st) {
            st.setIconified(false);
            st.toFront();
            st.requestFocus();
        }
    }

    // ─────────────────────────── кнопка «Продовжити» ↔ кружок завантаження ───────────────────────────

    private boolean loginMorphed = false;
    private double loginBtnWidth = 0;
    private Animation loginSpin;
    private Timeline loginMorphAnim;
    private static final Interpolator MORPH_EASE = Interpolator.SPLINE(0.3, 0.0, 0.15, 1.0);

    /** Кнопка плавно стискається в круг, текст зникає, з'являється дуга, що крутиться. */
    private void morphLoginToSpinner() {
        if (loginMorphed || btnLogin == null) return;
        loginMorphed = true;
        clearLoginError();
        loginBtnWidth = btnLogin.getWidth() > 0 ? btnLogin.getWidth() : 300;
        double size = Math.max(46, btnLogin.getHeight());
        formsContainer.setMouseTransparent(true);

        javafx.scene.shape.Arc arc = new javafx.scene.shape.Arc(0, 0, 10, 10, 90, 270);
        arc.setType(javafx.scene.shape.ArcType.OPEN);
        arc.setFill(Color.TRANSPARENT);
        arc.setStroke(Color.WHITE);
        arc.setStrokeWidth(2.6);
        arc.setStrokeLineCap(javafx.scene.shape.StrokeLineCap.ROUND);
        StackPane spinner = new StackPane(arc);
        spinner.setMinSize(22, 22);
        spinner.setMaxSize(22, 22);
        spinner.setOpacity(0);
        spinner.setScaleX(0.4);
        spinner.setScaleY(0.4);

        RotateTransition rt = new RotateTransition(Duration.millis(850), arc);
        rt.setByAngle(360);
        rt.setCycleCount(Animation.INDEFINITE);
        rt.setInterpolator(Interpolator.LINEAR);
        loginSpin = rt;

        btnLogin.setText("");
        btnLogin.setGraphic(spinner);
        btnLogin.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
        btnLogin.setMinWidth(size);
        btnLogin.setMaxWidth(loginBtnWidth);

        if (loginMorphAnim != null) loginMorphAnim.stop();
        loginMorphAnim = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(btnLogin.maxWidthProperty(), loginBtnWidth)),
                new KeyFrame(Duration.millis(420), new KeyValue(btnLogin.maxWidthProperty(), size, MORPH_EASE)));
        loginMorphAnim.play();

        FadeTransition f = new FadeTransition(edu.linkup.utils.Motion.T_BASE, spinner);
        f.setToValue(1);
        ScaleTransition s = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, spinner);
        s.setToX(1); s.setToY(1);
        s.setInterpolator(MORPH_EASE);
        ParallelTransition in = new ParallelTransition(f, s);
        in.setDelay(Duration.millis(160));
        in.play();
        rt.play();
    }

    /** Кружок плавно розгортається назад у кнопку «Продовжити». */
    private void restoreLoginButton() {
        if (!loginMorphed || btnLogin == null) return;
        loginMorphed = false;
        if (loginSpin != null) loginSpin.stop();
        if (loginMorphAnim != null) loginMorphAnim.stop();
        double from = btnLogin.getWidth();
        loginMorphAnim = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(btnLogin.maxWidthProperty(), from)),
                new KeyFrame(Duration.millis(380), new KeyValue(btnLogin.maxWidthProperty(), loginBtnWidth, MORPH_EASE)));
        loginMorphAnim.setOnFinished(e -> {
            btnLogin.setMaxWidth(Double.MAX_VALUE);
            btnLogin.setMinWidth(Region.USE_COMPUTED_SIZE);
        });
        btnLogin.setGraphic(null);
        btnLogin.setContentDisplay(ContentDisplay.LEFT);
        btnLogin.setText(tr("auth.login.btn_continue", "Продовжити"));
        loginMorphAnim.play();
        formsContainer.setMouseTransparent(false);
        formsContainer.setDisable(false);
    }

    private void restoreLoginButtonQuiet() {
        if (!loginMorphed || btnLogin == null) return;
        loginMorphed = false;
        if (loginSpin != null) loginSpin.stop();
        if (loginMorphAnim != null) loginMorphAnim.stop();
        btnLogin.setGraphic(null);
        btnLogin.setContentDisplay(ContentDisplay.LEFT);
        btnLogin.setText(tr("auth.login.btn_continue", "Продовжити"));
        btnLogin.setMaxWidth(Double.MAX_VALUE);
        btnLogin.setMinWidth(Region.USE_COMPUTED_SIZE);
        formsContainer.setMouseTransparent(false);
    }

    /** Із вікна коду натиснули «Змінити пошту»: повертаємо кнопку і даємо виправити адресу. */
    public void onVerifyChangeEmail() {
        restoreLoginButton();
        if (loginUsername != null) {
            loginUsername.requestFocus();
            loginUsername.selectAll();
        }
    }

    /** Повторна відправка коду з вікна коду. Результат — у done (true = надіслано). */
    public void resendVerificationCode(String email, java.util.function.Consumer<Boolean> done) {
        executor.submit(() -> {
            boolean ok;
            try {
                edu.linkup.utils.EmailService.getInstance().sendVerificationEmail(email);
                lastCodeSentTime.put(email, Instant.now().toEpochMilli());
                ok = true;
            } catch (Throwable t) {
                ok = false;
            }
            final boolean res = ok;
            Platform.runLater(() -> done.accept(res));
        });
    }

    private boolean isValidEmail(String email) {
        return EmailInputHelper.isValid(email);
    }

    /** Показує помилку під полем пошти і підсвічує капсулу (знімається, щойно користувач почне друкувати). */
    private void showLoginError(String message) {
        if (loginError != null) {
            loginError.setText(message);
            loginError.setVisible(true);
            loginError.setManaged(true);
        }
        if (loginEmailCapsule != null && !loginEmailCapsule.getStyleClass().contains("capsule-error")) {
            loginEmailCapsule.getStyleClass().add("capsule-error");
        }
        shakeField(loginEmailCapsule != null ? loginEmailCapsule : loginUsername);
        loginUsername.requestFocus();
        loginUsername.positionCaret(loginUsername.getText().length());
    }

    private void clearLoginError() {
        if (loginError != null && loginError.isVisible()) {
            loginError.setVisible(false);
            loginError.setManaged(false);
        }
        if (loginEmailCapsule != null) loginEmailCapsule.getStyleClass().remove("capsule-error");
    }

    /** Робить знімок фону під скляними картками (викликати після зміни розміру/теми/анімації). */
    private void refreshGlass() {
        Platform.runLater(() -> {
            if (bgImage == null || roundedContainer == null || roundedContainer.getScene() == null) return;
            roundedContainer.applyCss();
            roundedContainer.layout();
            for (GlassPane g : new GlassPane[]{loginGlass, registerGlass, qrGlass, twoFactorGlass}) {
                if (g != null) g.capture(bgImage);
            }
        });
    }

    public void handleVerificationSuccess(String email) {
        formsContainer.setDisable(true);
        PauseTransition back = new PauseTransition(Duration.millis(700));
        back.setOnFinished(e -> restoreLoginButtonQuiet());
        back.play();

        // Квиток, виданий сервером після правильного коду з пошти
        edu.linkup.utils.EmailService.Verification v = edu.linkup.utils.EmailService.getInstance().takeVerification(email);
        if (v == null) {
            formsContainer.setDisable(false);
            showError(tr("auth.err.confirm_again", "Підтвердіть email ще раз"));
            return;
        }

        if (!v.registered()) {
            this.verifiedEmailForRegistration = email;
            this.registrationTicket = v.ticket();
            if (regEmail != null) {
                regEmail.setText(email);
                regEmail.setEditable(false);
                regEmail.setFocusTraversable(false);
            }
            formsContainer.setDisable(false);
            switchForms(loginForm, registerForm);
            return;
        }

        boolean remember = rememberMeCheckbox.isSelected();
        executor.submit(() -> {
            try {
                ensureServiceInitialized();
                SupabaseService.LoginResult lr = supabaseService.login(email, v.ticket(), remember, null);
                if (lr.twoFactorRequired()) {
                    Platform.runLater(() -> showTwoFactorStep(email, v.ticket(), remember, lr.hint(), lr.resetAt()));
                } else {
                    Platform.runLater(() -> completeLogin(lr.auth(), email, remember));
                }
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    formsContainer.setDisable(false);
                    showError(authErrorText(ex));
                });
            }
        });
    }

    /** Спільне завершення входу: активуємо сесію, за потреби зберігаємо її на диск, відкриваємо головне вікно. */
    private void completeLogin(SupabaseService.AuthResult r, String email, boolean remember) {
        if (r == null || r.user() == null || r.sessionToken() == null) {
            formsContainer.setDisable(false);
            showError(tr("auth.err.generic", "Помилка авторизації"));
            return;
        }
        SupabaseService.activateSession(r);
        if (remember) {
            SessionManager.saveSession(email != null ? email : r.user().getEmail(), r.sessionToken());
        } else {
            SessionManager.clearSession();
        }
        this.currentUser = r.user();
        startMainSequence();
    }

    private static String authErrorText(Exception ex) {
        String m = ex.getMessage() != null ? ex.getMessage() : "";
        if (m.contains("ACCOUNT_BANNED")) return tr("auth.err.banned", "Акаунт заблоковано");
        if (m.contains("TICKET_INVALID")) return tr("auth.err.ticket", "Код підтвердження застарів. Отримайте новий");
        return tr("auth.err.generic", "Помилка авторизації");
    }

    @FXML
    protected void onRegisterClick() {
        String name = regName.getText().trim();
        String surname = regSurname.getText().trim();

        if (name.isEmpty()) {
            shakeField(regName);
            return;
        }
        if (registrationTicket == null || verifiedEmailForRegistration == null) {
            showError(tr("auth.err.confirm_again", "Підтвердіть email ще раз"));
            switchForms(registerForm, loginForm);
            return;
        }

        setButtonLoadingState(btnRegister, true, tr("auth.register.btn_signup", "Зареєструватися"), tr("auth.creating", "Створення…"));
        boolean remember = rememberMeCheckbox.isSelected();
        String email = verifiedEmailForRegistration;
        String ticket = registrationTicket;

        executor.submit(() -> {
            try {
                ensureServiceInitialized();
                String avatarUrl = (selectedAvatarFile != null)
                        ? supabaseService.uploadAvatar(selectedAvatarFile)
                        : (googleAvatarUrl != null ? googleAvatarUrl : DEFAULT_AVATAR_URL);

                SupabaseService.AuthResult r = supabaseService.register(name, surname, email, ticket, avatarUrl, remember);
                registrationTicket = null;
                Platform.runLater(() -> completeLogin(r, email, remember));
            } catch (Exception e) {
                Platform.runLater(() -> {
                    setButtonLoadingState(btnRegister, false, tr("auth.register.btn_signup", "Зареєструватися"), null);
                    String msg = authErrorText(e);
                    if (e.getMessage() != null && e.getMessage().contains("TICKET_INVALID")) {
                        showError(msg);
                    } else {
                        edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
                        Alerts.showModal(roundedContainer, lang.getString("alert.register.title"), lang.getString("alert.register.desc"), Alerts.AlertType.ERROR);
                    }
                });
            }
        });
    }

    private void removeSplashLoader() {
        Node loader = rootPane.lookup("#splashLoader");
        if (loader != null) {
            rootPane.getChildren().remove(loader);
        }
    }

    private void startMainSequence() {
        DataHolder.usersFuture = CompletableFuture.supplyAsync(() -> supabaseService.getOtherUsers(currentUser.getEmail()));
        DataHolder.chatsFuture = CompletableFuture.supplyAsync(() -> supabaseService.getActiveChatEmails(currentUser.getId()));

        // Даємо 0.5 секунди затримки, щоб Splash Screen не "блимав" надто швидко,
        // перш ніж вікно різко розшириться до головного чату
        PauseTransition delay = new PauseTransition(Duration.millis(500));
        delay.setOnFinished(e -> {
            removeSplashLoader();
            animateWindowExpansion();
        });
        delay.play();
    }

    private void animateWindowExpansion() {
        Stage stage = (Stage) rootPane.getScene().getWindow();

        rootPane.setCache(true);
        rootPane.setCacheHint(CacheHint.SPEED);

        ScaleTransition scaleOut = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, rootPane);
        scaleOut.setToX(1.15);
        scaleOut.setToY(1.15);
        scaleOut.setInterpolator(SMOOTH_CURVE);

        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, rootPane);
        fadeOut.setToValue(0);
        fadeOut.setInterpolator(SMOOTH_CURVE);

        ParallelTransition pt = new ParallelTransition(scaleOut, fadeOut);
        pt.setOnFinished(e -> {
            Rectangle2D screen = Screen.getPrimary().getVisualBounds();
            double targetW = 1000;
            double targetH = 700;

            stage.setWidth(targetW);
            stage.setHeight(targetH);
            stage.setX((screen.getWidth() - targetW) / 2 + screen.getMinX());
            stage.setY((screen.getHeight() - targetH) / 2 + screen.getMinY());

            switchToMainView(stage);
        });
        pt.play();
    }

    private void switchToMainView(Stage stage) {
        var viewFuture = ViewPreloader.getMainView();

        viewFuture.thenAccept(pair -> {
            Platform.runLater(() -> {
                try {
                    MainController mc = pair.getValue();
                    Parent root = pair.getKey();
                    if (root.getScene() != null) {
                        root.getScene().setRoot(new StackPane());
                    }
                    showMainWindow(stage, root, mc);
                } catch (Exception e) {
                    System.err.println("MainView switch error:");
                    e.printStackTrace();
                    loadMainViewClassic(stage);
                }
            });
        }).exceptionally(ex -> {
            ex.printStackTrace();
            Platform.runLater(() -> loadMainViewClassic(stage));
            return null;
        });
    }

    /**
     * Головний екран відкривається в окремому вікні (звичайне вікно Windows без шапки — з рідними
     * анімаціями розгортання), а вікно входу закривається, коли головне вже проявилося.
     */
    private void showMainWindow(Stage authStage, Parent root, MainController mc) {
        Stage main = edu.linkup.App.createMainStage();
        Scene scene = new Scene(root, 1000, 700);
        scene.setFill(edu.linkup.App.mainWindowFill());
        main.setScene(scene);
        mc.setStage(main);
        if (currentUser != null) mc.setUserData(currentUser);

        // Головне вікно — по центру того ж екрана, де було вікно входу
        javafx.geometry.Rectangle2D vb = javafx.stage.Screen.getScreensForRectangle(
                        authStage.getX(), authStage.getY(), Math.max(1, authStage.getWidth()), Math.max(1, authStage.getHeight()))
                .stream().findFirst().orElse(javafx.stage.Screen.getPrimary()).getVisualBounds();
        main.setX(vb.getMinX() + (vb.getWidth() - 1000) / 2);
        main.setY(vb.getMinY() + (vb.getHeight() - 700) / 2);

        root.setOpacity(0);
        main.show();
        edu.linkup.App.setCurrentStage(main);

        FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, root);
        fadeIn.setToValue(1);
        fadeIn.setInterpolator(SMOOTH_CURVE);
        fadeIn.setOnFinished(e -> { if (authStage.isShowing()) authStage.close(); });
        fadeIn.play();
    }

    private void openVerifyWindow(String email, int resendSeconds) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/verify-view.fxml"));
            Parent root = loader.load();
            VerifyController vc = loader.getController();

            vc.setData(email, this, resendSeconds);

            Stage stage = new Stage();
            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);

            edu.linkup.utils.ThemeManager.getInstance().setScene(scene);

            boolean isDark = edu.linkup.utils.ThemeManager.getInstance().isDarkMode();
            root.getStyleClass().add(isDark ? "dark-theme" : "light-theme");

            String existingStyle = root.getStyle();
            if (existingStyle == null) existingStyle = "";
            root.setStyle(existingStyle + "; -fx-background-color: transparent !important; -fx-padding: 30;");

            stage.initStyle(javafx.stage.StageStyle.TRANSPARENT);
            stage.setScene(scene);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.initOwner(rootPane.getScene().getWindow());

            stage.setOnShown(e -> {
                Stage parent = (Stage) rootPane.getScene().getWindow();
                stage.setX(parent.getX() + (parent.getWidth() - stage.getWidth()) / 2);
                stage.setY(parent.getY() + (parent.getHeight() - stage.getHeight()) / 2);
            });

            stage.show();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }


    private void loadMainViewClassic(Stage stage) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/main-view.fxml"));
            Parent root = loader.load();
            MainController mc = loader.getController();
            showMainWindow(stage, root, mc);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // ─────────────────────────── хмарний пароль ───────────────────────────

    private void showTwoFactorStep(String email, String ticket, boolean remember, String hint, java.time.LocalDateTime resetAt) {
        pendingEmail = email;
        pendingTicket = ticket;
        pendingRemember = remember;
        forgotArmed = false;
        formsContainer.setDisable(false);
        twoFactorField.clear();
        clearTwoFactorError();
        if (btnTwoFactorForgot != null) btnTwoFactorForgot.setText(tr("auth.tf.forgot", "Забули пароль?"));
        if (hint != null && !hint.isBlank()) {
            lblTwoFactorHint.setText(tr("auth.tf.hint", "Підказка") + ": " + hint);
            lblTwoFactorHint.setVisible(true);
            lblTwoFactorHint.setManaged(true);
        } else {
            lblTwoFactorHint.setVisible(false);
            lblTwoFactorHint.setManaged(false);
        }
        lblTwoFactorSubtitle.setText(resetAt != null
                ? edu.linkup.utils.I18n.f("auth.tf.reset_pending", "Пароль буде скинуто {0}. До того часу для входу потрібен пароль.",
                        resetAt.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")))
                : tr("auth.tf.subtitle", "Ваш акаунт захищено додатковим паролем. Введіть його, щоб завершити вхід."));
        if (twoFactorCapsule != null && twoFactorCapsule.getProperties().get("tf-wired") == null) {
            twoFactorCapsule.getProperties().put("tf-wired", true);
            twoFactorField.focusedProperty().addListener((o, a, f) -> {
                if (f) { if (!twoFactorCapsule.getStyleClass().contains("capsule-focused")) twoFactorCapsule.getStyleClass().add("capsule-focused"); }
                else twoFactorCapsule.getStyleClass().remove("capsule-focused");
            });
            twoFactorCapsule.setOnMouseClicked(e -> twoFactorField.requestFocus());
            twoFactorField.textProperty().addListener((o, a, b) -> clearTwoFactorError());
        }
        switchForms(loginForm, twoFactorForm);
        refreshGlass();
        Platform.runLater(twoFactorField::requestFocus);
    }

    @FXML
    protected void onTwoFactorSubmit() {
        String password = twoFactorField.getText() == null ? "" : twoFactorField.getText();
        if (password.isEmpty()) {
            showTwoFactorError(tr("auth.tf.enter", "Введіть хмарний пароль"));
            shakeField(twoFactorCapsule);
            return;
        }
        if (pendingEmail == null || pendingTicket == null) {
            onTwoFactorBack();
            return;
        }
        setButtonLoadingState(btnTwoFactor, true, tr("auth.tf.btn_login", "Увійти"), tr("common.checking", "Перевірка…"));
        String email = pendingEmail, ticket = pendingTicket;
        boolean remember = pendingRemember;
        executor.submit(() -> {
            try {
                ensureServiceInitialized();
                SupabaseService.LoginResult lr = supabaseService.login(email, ticket, remember, password);
                Platform.runLater(() -> {
                    setButtonLoadingState(btnTwoFactor, false, tr("auth.tf.btn_login", "Увійти"), null);
                    if (lr.twoFactorRequired()) { showTwoFactorError(tr("auth.tf.enter", "Введіть хмарний пароль")); return; }
                    pendingTicket = null;
                    completeLogin(lr.auth(), email, remember);
                });
            } catch (Exception ex) {
                String m = ex.getMessage() != null ? ex.getMessage() : "";
                Platform.runLater(() -> {
                    setButtonLoadingState(btnTwoFactor, false, tr("auth.tf.btn_login", "Увійти"), null);
                    if (m.startsWith("WRONG_PASSWORD")) {
                        String left = m.contains(":") ? m.substring(m.indexOf(':') + 1) : "";
                        showTwoFactorError(left.isEmpty() ? tr("auth.tf.wrong", "Невірний пароль")
                                : edu.linkup.utils.I18n.f("auth.tf.wrong_left", "Невірний пароль. Залишилось спроб: {0}", left));
                        twoFactorField.selectAll();
                        shakeField(twoFactorCapsule);
                    } else if (m.contains("TICKET_INVALID")) {
                        showError(tr("auth.tf.too_many", "Забагато спроб або код застарів. Почніть вхід знову"));
                        onTwoFactorBack();
                    } else {
                        showTwoFactorError(authErrorText(ex));
                    }
                });
            }
        });
    }

    @FXML
    protected void onTwoFactorForgot() {
        if (pendingEmail == null || pendingTicket == null) return;
        if (!forgotArmed) {
            forgotArmed = true;
            btnTwoFactorForgot.setText(tr("auth.tf.forgot_confirm", "Скинути через 7 днів? Натисніть ще раз"));
            PauseTransition reset = new PauseTransition(Duration.seconds(4));
            reset.setOnFinished(e -> { if (forgotArmed) { forgotArmed = false; btnTwoFactorForgot.setText(tr("auth.tf.forgot", "Забули пароль?")); } });
            reset.play();
            return;
        }
        forgotArmed = false;
        String email = pendingEmail, ticket = pendingTicket;
        btnTwoFactorForgot.setDisable(true);
        executor.submit(() -> {
            try {
                ensureServiceInitialized();
                java.time.LocalDateTime at = supabaseService.requestTwoFactorReset(email, ticket);
                Platform.runLater(() -> {
                    btnTwoFactorForgot.setDisable(false);
                    pendingTicket = null;   // квиток використано
                    String when = at != null ? at.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")) : tr("auth.tf.in_7_days", "через 7 днів");
                    Alerts.showToast(roundedContainer, edu.linkup.utils.I18n.f("auth.tf.reset_scheduled", "Скидання заплановано: {0}. Після цього увійдіть через пошту.", when), Alerts.AlertType.INFO);
                    onTwoFactorBack();
                });
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    btnTwoFactorForgot.setDisable(false);
                    btnTwoFactorForgot.setText(tr("auth.tf.forgot", "Забули пароль?"));
                    showTwoFactorError(authErrorText(ex));
                });
            }
        });
    }

    @FXML
    protected void onTwoFactorBack() {
        pendingTicket = null;
        pendingEmail = null;
        forgotArmed = false;
        formsContainer.setDisable(false);
        if (twoFactorForm.isVisible()) switchForms(twoFactorForm, loginForm);
    }

    private void showTwoFactorError(String message) {
        twoFactorError.setText(message);
        twoFactorError.setVisible(true);
        twoFactorError.setManaged(true);
        if (!twoFactorCapsule.getStyleClass().contains("capsule-error")) twoFactorCapsule.getStyleClass().add("capsule-error");
    }

    private void clearTwoFactorError() {
        if (twoFactorError != null) { twoFactorError.setVisible(false); twoFactorError.setManaged(false); }
        if (twoFactorCapsule != null) twoFactorCapsule.getStyleClass().remove("capsule-error");
    }

    @FXML
    protected void openLogin() {
        stopQrSession(); // Зупиняємо опитування QR, якщо воно було
        if (registerForm.isVisible()) {
            switchForms(registerForm, loginForm);
        } else if (qrForm.isVisible()) {
            switchForms(qrForm, loginForm);
        }
    }

    @FXML
    protected void onChooseAvatar() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Image Files", "*.png", "*.jpg", "*.jpeg"));
        Stage stage = (Stage) rootPane.getScene().getWindow();
        File file = fileChooser.showOpenDialog(stage);
        if (file != null) {
            selectedAvatarFile = file;
            openCropWindow(new Image(file.toURI().toString()));
        }
    }

    private void switchForms(Node from, Node to) {
        to.setVisible(true);
        TranslateTransition moveOut = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, from);
        moveOut.setToX(from == loginForm ? -550 : 550);
        moveOut.setInterpolator(SMOOTH_CURVE);

        FadeTransition fadeOut = new FadeTransition(edu.linkup.utils.Motion.T_MEDIUM, from);
        fadeOut.setToValue(0);

        TranslateTransition moveIn = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, to);
        moveIn.setFromX((to == registerForm || to == twoFactorForm) ? 550 : -550);
        moveIn.setToX(0);
        moveIn.setInterpolator(SMOOTH_CURVE);

        FadeTransition fadeIn = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, to);
        fadeIn.setFromValue(0); fadeIn.setToValue(1);

        ParallelTransition pt = new ParallelTransition(moveOut, fadeOut, moveIn, fadeIn);
        pt.setOnFinished(e -> from.setVisible(false));
        pt.play();
    }

    private void playEntryAnimation() {
        dynamicBgPane.setOpacity(0);
        formsContainer.setOpacity(0);
        formsContainer.setTranslateY(50);
        formsContainer.setScaleX(0.9); formsContainer.setScaleY(0.9);

        if (logoLabel != null) {
            logoLabel.setOpacity(0);
            logoLabel.setTranslateY(-30);
            logoLabel.setScaleX(0.8); logoLabel.setScaleY(0.8);
        }

        FadeTransition bgFade = new FadeTransition(Duration.millis(600), dynamicBgPane);
        bgFade.setToValue(1);

        FadeTransition formFade = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, formsContainer);
        formFade.setToValue(1);

        TranslateTransition formSlide = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, formsContainer);
        formSlide.setToY(0); formSlide.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);

        ScaleTransition formScale = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, formsContainer);
        formScale.setToX(1); formScale.setToY(1); formScale.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);

        ParallelTransition formAnim = new ParallelTransition(formFade, formSlide, formScale);
        formAnim.setDelay(Duration.millis(120));

        ParallelTransition logoAnim = new ParallelTransition();
        if (logoLabel != null) {
            FadeTransition logoFade = new FadeTransition(edu.linkup.utils.Motion.T_SLOW, logoLabel);
            logoFade.setToValue(1);
            TranslateTransition logoSlide = new TranslateTransition(edu.linkup.utils.Motion.T_SLOW, logoLabel);
            logoSlide.setToY(0); logoSlide.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);
            ScaleTransition logoScale = new ScaleTransition(edu.linkup.utils.Motion.T_SLOW, logoLabel);
            logoScale.setToX(1); logoScale.setToY(1); logoScale.setInterpolator(edu.linkup.utils.Motion.EMPHASIZED);
            logoAnim.getChildren().addAll(logoFade, logoSlide, logoScale);
        }
        logoAnim.setDelay(Duration.millis(220));

        formAnim.setOnFinished(e -> refreshGlass());

        bgFade.play();
        formAnim.play();
        logoAnim.play();
    }

    private void setupTheme() {
        Platform.runLater(() -> {
            if (rootPane.getScene() != null) {
                ThemeManager.getInstance().setScene(rootPane.getScene());
                ThemeManager.getInstance().setDarkMode(ThemeManager.getInstance().isDarkMode());
                if (bgImage != null) {
                    bgImage.prefWidthProperty().bind(roundedContainer.widthProperty());
                    bgImage.prefHeightProperty().bind(roundedContainer.heightProperty());
                    WallpaperBuilder.applyAuroraBackground(bgImage);
                }
                setupAuroraBackground();
                refreshGlass();

                String existingStyle = rootPane.getStyle();
                if (existingStyle == null) existingStyle = "";
                rootPane.setStyle(existingStyle + "; -fx-background-color: transparent !important;");
            }
        });
    }

    private void setupAnimations() {
        setupLogoAnimation();
        setupDefaultAvatar();
        setupButtonAnimations();
        setupInputFieldAnimations();
        setupCheckboxAnimation();
    }

    private void setupCheckboxAnimation() {
        rememberMeCheckbox.selectedProperty().addListener((obs, oldVal, newVal) -> {
            ScaleTransition jump = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, rememberMeCheckbox);
            jump.setFromX(0.8); jump.setFromY(0.8); jump.setToX(1.0); jump.setToY(1.0);
            jump.setInterpolator(ELASTIC_POP);
            jump.play();
        });
    }

    private void setupAuroraBackground() {
        if (dynamicBgPane == null) return;
        dynamicBgPane.getChildren().clear();

        String accentHex = ThemeManager.getInstance().getCurrentAccent();
        Color accentColor = Color.web(accentHex);
        Color secondaryColor = accentColor.deriveColor(20, 1.0, 1.0, 1.0);

        double width = rootPane.getWidth();
        double height = rootPane.getHeight();

        createBlob(width * 0.2, height * 0.3, 300, accentColor, 0.4, 15);
        createBlob(width * 0.8, height * 0.8, 350, secondaryColor, 0.3, 20);
        createBlob(width * 0.5, height * 0.5, 200, accentColor.brighter(), 0.5, 12);
    }

    private void createBlob(double x, double y, double radius, Color color, double opacity, double durationSeconds) {
        javafx.scene.shape.Circle blob = new javafx.scene.shape.Circle(radius);

        javafx.scene.paint.RadialGradient gradient = new javafx.scene.paint.RadialGradient(
                0, 0, 0.5, 0.5, 0.5, true,
                javafx.scene.paint.CycleMethod.NO_CYCLE,
                new javafx.scene.paint.Stop(0, color.deriveColor(0, 1, 1, opacity)),
                new javafx.scene.paint.Stop(1, javafx.scene.paint.Color.TRANSPARENT)
        );

        blob.setCache(true);
        blob.setCacheHint(CacheHint.SPEED);
        blob.setFill(gradient);

        blob.setTranslateX(x);
        blob.setTranslateY(y);

        dynamicBgPane.getChildren().add(blob);

        TranslateTransition move = new TranslateTransition(Duration.seconds(durationSeconds), blob);
        move.setFromX(x); move.setFromY(y);
        move.setToX(x + (Math.random() * 100 - 50));
        move.setToY(y + (Math.random() * 100 - 50));
        move.setAutoReverse(true);
        move.setCycleCount(Animation.INDEFINITE);
        move.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);

        ScaleTransition breath = new ScaleTransition(Duration.seconds(durationSeconds * 0.8), blob);
        breath.setFromX(1.0); breath.setFromY(1.0);
        breath.setToX(1.2); breath.setToY(1.2);
        breath.setAutoReverse(true);
        breath.setCycleCount(Animation.INDEFINITE);
        breath.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);

        ParallelTransition animation = new ParallelTransition(move, breath);
        animation.setDelay(Duration.seconds(Math.random() * 2));
        // Охоронця прив'язуємо до спільної анімації: вкладені напряму зупиняти не можна
        edu.linkup.utils.AnimGuard.bind(animation, blob);
        animation.play();
    }

    private void setupLogoAnimation() {
        if (logoEmblem == null) return;
        // Інтро емблеми — разом із появою картки
        PauseTransition delay = new PauseTransition(Duration.millis(350));
        delay.setOnFinished(e -> logoEmblem.playIntro());
        delay.play();
        // Поки користувач друкує пошту — супутник і крапки "друкує…" пришвидшуються
        loginUsername.textProperty().addListener((o, a, b) -> {
            if (b != null && !b.isEmpty()) logoEmblem.setTyping(true);
        });
    }

    private void setupDefaultAvatar() {
        avatarCircle.setFill(Color.valueOf("#f1f2f6"));
        Image defaultAvatar = new Image(DEFAULT_AVATAR_URL, true);

        defaultAvatar.progressProperty().addListener((obs, oldProgress, newProgress) -> {
            if (newProgress.doubleValue() == 1.0 && !defaultAvatar.isError()) {
                Platform.runLater(() -> avatarCircle.setFill(new ImagePattern(defaultAvatar)));
            }
        });

        defaultAvatar.errorProperty().addListener((obs, oldError, newError) -> {
            if (newError) {
                Platform.runLater(() -> {
                    System.err.println("проблемс завантаження:");
                    if (defaultAvatar.getException() != null) {
                        defaultAvatar.getException().printStackTrace();
                    }
                });
            }
        });
    }

    private void startConnectionSequence(Runnable onSuccess) {
        executor.submit(() -> {
            if (isInternetAvailable()) {
                try {
                    SupabaseService.ensureConnection();

                    Platform.runLater(() -> {
                        isReconnecting = false;
                        closeConnectionErrorDialog();
                        onSuccess.run();
                    });
                } catch (Exception e) {
                    Platform.runLater(() -> showConnectionErrorDialog(onSuccess));
                }
            } else {
                Platform.runLater(() -> showConnectionErrorDialog(onSuccess));
            }
        });
    }

    private void showConnectionErrorDialog(Runnable retryCallback) {
        if (isReconnecting) return;
        isReconnecting = true;

        Platform.runLater(() -> {
            formsContainer.setDisable(true);
            if (reconnectingOverlay == null) {
                reconnectingOverlay = Alerts.showReconnectingModal(roundedContainer);
            }
        });

        if (retryTimer != null) retryTimer.stop();

        retryTimer = new PauseTransition(Duration.seconds(5));
        retryTimer.setOnFinished(e -> {
            isReconnecting = false;
            startConnectionSequence(retryCallback);
        });
        retryTimer.play();
    }

    private void closeConnectionErrorDialog() {
        if (retryTimer != null) retryTimer.stop();

        if (reconnectingOverlay != null) {
            Platform.runLater(() -> {
                Alerts.closeReconnectingModal(rootPane, reconnectingOverlay);
                reconnectingOverlay = null;
                formsContainer.setDisable(false);
            });
        }
    }

    private boolean isInternetAvailable() {
        try {
            java.net.Socket socket = new java.net.Socket();
            socket.connect(new java.net.InetSocketAddress("1.1.1.1", 53), 2000);
            socket.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void showConnectionErrorToast() {
        Platform.runLater(() -> {
            edu.linkup.utils.LanguageManager lang = edu.linkup.utils.LanguageManager.getInstance();
            Alerts.showToast(roundedContainer, lang.getString("alert.network.toast"), Alerts.AlertType.WARNING);
        });
    }

    private void showError(String message) {
        Platform.runLater(() ->
                Alerts.showToast(roundedContainer, message, Alerts.AlertType.ERROR)
        );
    }

    private void makeStageDraggable() {
        if (customTitleBar == null) return;
        customTitleBar.setOnMousePressed(event -> {
            Stage stage = (Stage) rootPane.getScene().getWindow();
            xOffset = stage.getX() - event.getScreenX();
            yOffset = stage.getY() - event.getScreenY();
        });
        customTitleBar.setOnMouseDragged(event -> {
            Stage stage = (Stage) rootPane.getScene().getWindow();
            stage.setX(event.getScreenX() + xOffset);
            stage.setY(event.getScreenY() + yOffset);
        });
    }

    private void setupRoundedCorners() {
        if (roundedContainer == null) return;
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(roundedContainer.widthProperty());
        clip.heightProperty().bind(roundedContainer.heightProperty());
        clip.setArcWidth(30); clip.setArcHeight(30);
        roundedContainer.setClip(clip);
    }

    private void ensureServiceInitialized() {
        if (this.supabaseService == null) {
            this.supabaseService = new SupabaseService();
        }
    }

    private void shakeField(Node node) {
        if (node == null) return;
        TranslateTransition shake = new TranslateTransition(edu.linkup.utils.Motion.T_PRESS, node);
        shake.setFromX(0);
        shake.setByX(6);
        shake.setCycleCount(6);
        shake.setAutoReverse(true);
        shake.setOnFinished(e -> node.setTranslateX(0));
        shake.play();

        // Для капсул помилку показує CSS-клас; для звичайних полів — тимчасова червона рамка
        if (!(node instanceof HBox)) {
            String oldStyle = node.getStyle() == null ? "" : node.getStyle();
            node.setStyle(oldStyle + "-fx-border-color: #ff6b6b;");
            PauseTransition restore = new PauseTransition(Duration.seconds(1.2));
            restore.setOnFinished(e -> node.setStyle(oldStyle));
            restore.play();
        }
    }

    private File saveImageToFile(Image image) {
        try {
            File f = File.createTempFile("avatar", ".png"); f.deleteOnExit();
            ImageIO.write(SwingFXUtils.fromFXImage(image, null), "png", f);
            return f;
        } catch (IOException e) { return null; }
    }

    private void setupButtonAnimations() {
        addHoverAnimation(btnLogin);
        addHoverAnimation(btnRegister);
        addHoverAnimation(btnAvatar);
    }

    private void addHoverAnimation(Button button) {
        if (button == null) return;
        ScaleTransition scaleUp = new ScaleTransition(edu.linkup.utils.Motion.T_MEDIUM, button);
        scaleUp.setToX(1.03); scaleUp.setToY(1.03); scaleUp.setInterpolator(ELASTIC_POP);
        ScaleTransition scaleDown = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, button);
        scaleDown.setToX(1.0); scaleDown.setToY(1.0); scaleDown.setInterpolator(edu.linkup.utils.Motion.EASE_OUT);

        button.setOnMouseEntered(e -> { scaleDown.stop(); edu.linkup.utils.Motion.playExclusive(scaleUp); });
        button.setOnMouseExited(e -> { scaleUp.stop(); edu.linkup.utils.Motion.playExclusive(scaleDown); });
    }

    private void setupWindowControlAnimations() {
        setupNavBtnHover(btnWindowMin, Color.TRANSPARENT, Color.web("rgba(255, 255, 255, 0.1)"));
        setupNavBtnHover(btnWindowClose, Color.TRANSPARENT, Color.web("#ff7675"));

        btnWindowClose.setOnMouseEntered(e -> {
            RotateTransition rot = new RotateTransition(edu.linkup.utils.Motion.T_MEDIUM, btnWindowClose);
            rot.setToAngle(90); rot.setInterpolator(edu.linkup.utils.Motion.EASE_OUT); edu.linkup.utils.Motion.playExclusive(rot);
            btnWindowClose.setStyle("-fx-background-color: #ff7675; -fx-background-radius: 50;");
            if (btnWindowClose.getGraphic() instanceof SVGPath) ((SVGPath) btnWindowClose.getGraphic()).setFill(Color.WHITE);
        });

        btnWindowClose.setOnMouseExited(e -> {
            RotateTransition rot = new RotateTransition(edu.linkup.utils.Motion.T_MEDIUM, btnWindowClose);
            rot.setToAngle(0); rot.setInterpolator(edu.linkup.utils.Motion.EASE_OUT); edu.linkup.utils.Motion.playExclusive(rot);
            btnWindowClose.setStyle("-fx-background-color: transparent;");
            if (btnWindowClose.getGraphic() instanceof SVGPath) ((SVGPath) btnWindowClose.getGraphic()).setFill(Color.web("#b2bec3"));
        });
    }

    private void setupNavBtnHover(Button btn, Color normalColor, Color hoverColor) {
        if (btn == null) return;
        btn.setOnMouseEntered(e -> {
            btn.setStyle("-fx-background-color: " + toHex(hoverColor) + "; -fx-background-radius: 50;");
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btn);
            st.setToX(1.1); st.setToY(1.1); edu.linkup.utils.Motion.playExclusive(st);
        });
        btn.setOnMouseExited(e -> {
            btn.setStyle("-fx-background-color: transparent;");
            ScaleTransition st = new ScaleTransition(edu.linkup.utils.Motion.T_BASE, btn);
            st.setToX(1.0); st.setToY(1.0); edu.linkup.utils.Motion.playExclusive(st);
        });
    }

    private String toHex(Color c) {
        return String.format("#%02X%02X%02X", (int) (c.getRed() * 255), (int) (c.getGreen() * 255), (int) (c.getBlue() * 255));
    }

    private void setupInputFieldAnimations() {
        TextField[] fields = {loginUsername, regName, regSurname, regEmail};
        for (TextField field : fields) {
            if (field == null || !(field.getParent() instanceof HBox capsule)) continue;
            field.focusedProperty().addListener((obs, oldVal, focused) -> {
                if (focused) {
                    if (!capsule.getStyleClass().contains("capsule-focused")) capsule.getStyleClass().add("capsule-focused");
                } else {
                    capsule.getStyleClass().remove("capsule-focused");
                }
            });
            // Клік по всій капсулі (іконка, відступи) ставить фокус у поле
            capsule.setOnMouseClicked(e -> field.requestFocus());
        }
    }

    private void openCropWindow(Image image) {
        try {
            FXMLLoader loader = new FXMLLoader(getClass().getResource("/edu/linkup/crop-view.fxml"));
            Parent root = loader.load();
            CropController cropController = loader.getController();

            cropController.setImage(image, 1.0, true, (croppedImage) -> {
                avatarCircle.setFill(new ImagePattern(croppedImage));
                btnAvatar.setText(tr("auth.register.btn_avatar_change", "Змінити фото"));
                File newFile = saveImageToFile(croppedImage);
                if (newFile != null) this.selectedAvatarFile = newFile;
            });

            Stage stage = new Stage();
            Scene scene = new Scene(root);
            scene.setFill(Color.TRANSPARENT);
            stage.initStyle(javafx.stage.StageStyle.TRANSPARENT);
            stage.setScene(scene);
            stage.initModality(Modality.APPLICATION_MODAL);
            stage.initOwner(rootPane.getScene().getWindow());
            stage.showAndWait();
        } catch (IOException e) { e.printStackTrace(); }
    }

    @FXML private void minimizeApp() { ((Stage) rootPane.getScene().getWindow()).setIconified(true); }

    @FXML
    private void closeApp() {
        executor.shutdownNow();
        Platform.exit();
        System.exit(0);
    }

    private void setButtonLoadingState(Button btn, boolean isLoading, String defaultText, String loadingText) {
        Platform.runLater(() -> {
            if (isLoading) {
                btn.setText(loadingText);

                HBox dotsBox = new HBox(4);
                dotsBox.setAlignment(Pos.CENTER);
                for (int i = 0; i < 3; i++) {
                    javafx.scene.shape.Circle dot = new javafx.scene.shape.Circle(3, Color.WHITE);
                    TranslateTransition jump = new TranslateTransition(edu.linkup.utils.Motion.T_MEDIUM, dot);
                    jump.setByY(-4);
                    jump.setAutoReverse(true);
                    jump.setCycleCount(Animation.INDEFINITE);
                    jump.setDelay(Duration.millis(i * 100));
                    jump.setInterpolator(edu.linkup.utils.Motion.EASE_IN_OUT);
                    edu.linkup.utils.AnimGuard.bind(jump, dot);
                    jump.play();
                    dotsBox.getChildren().add(dot);
                }

                btn.setGraphic(dotsBox);
                formsContainer.setDisable(true);
            } else {
                btn.setText(defaultText);
                btn.setGraphic(null);
                formsContainer.setDisable(false);
            }
        });
    }

    @FXML
    protected void openQrLogin() {
        switchForms(loginForm, qrForm);
        startQrSession();
    }

    // 2. Створюємо QR-сесію на сервері та показуємо QR
    private void startQrSession() {
        isWaitingForQr = true;
        qrStatusLabel.setText(tr("auth.qr.generating", "Генерація QR…"));
        qrCodeImageView.setImage(null);

        executor.submit(() -> {
            try {
                ensureServiceInitialized();
                Map<String, Object> qr = supabaseService.createQrSession();
                String token = String.valueOf(qr.get("token"));
                String pollSecret = String.valueOf(qr.get("pollSecret"));
                currentQrToken = token;

                // Мобільний LinkUp бере з тексту коду перший UUID (token)
                String qrText = "linkup://login?token=" + token;
                Image qrImage = QrCodeGenerator.generateQrCode(qrText, 250, 250, Color.BLACK, Color.WHITE);

                Platform.runLater(() -> {
                    if (qrImage != null) qrCodeImageView.setImage(qrImage);
                    qrStatusLabel.setText(tr("auth.qr.waiting", "Очікування сканування…"));
                });
                startQrPolling(token, pollSecret);
            } catch (Exception e) {
                e.printStackTrace();
                Platform.runLater(() -> qrStatusLabel.setText(tr("auth.qr.error", "Помилка генерації сесії")));
            }
        });
    }

    // 3. Полінг кожні 2 секунди; секрет опитування знає лише цей ПК
    private void startQrPolling(String token, String pollSecret) {
        // Вхід за QR — це прив'язка комп'ютера до телефону (як у Telegram): сесію завжди запам'ятовуємо.
        // Прапорець «Запам'ятати мене» лишився на формі входу за поштою, на екрані QR його не видно.
        final boolean remember = true;
        executor.submit(() -> {
            while (isWaitingForQr && token.equals(currentQrToken)) {
                try {
                    Thread.sleep(2000);
                    SupabaseService.AuthResult r = supabaseService.pollQrSession(token, pollSecret, remember);
                    if (r != null) {
                        stopQrSession();
                        Platform.runLater(() -> {
                            qrStatusLabel.setText(tr("auth.qr.success", "Входимо…"));
                            qrStatusLabel.setStyle("-fx-text-fill: #00b894;");
                            completeLogin(r, null, remember);
                        });
                        return;
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Exception e) {
                    // Прострочено або помилка — показуємо новий QR
                    if (isWaitingForQr && token.equals(currentQrToken)) {
                        Platform.runLater(this::startQrSession);
                    }
                    return;
                }
            }
        });
    }

    public void stopQrSession() {
        isWaitingForQr = false;
        currentQrToken = null; // Обнуляємо токен
        // Тут також можна надіслати запит на видалення токена з бази, щоб не смітити
    }
}