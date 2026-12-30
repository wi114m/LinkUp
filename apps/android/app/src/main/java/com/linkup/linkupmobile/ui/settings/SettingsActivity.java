package com.linkup.linkupmobile.ui.settings;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.DatePickerDialog;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.Layout;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.WindowManager;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.canhub.cropper.CropImageContract;
import com.canhub.cropper.CropImageContractOptions;
import com.canhub.cropper.CropImageOptions;
import com.canhub.cropper.CropImageView;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.RelativeCornerSize;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.data.model.Streak;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.service.ChatsWidget;
import com.linkup.linkupmobile.ui.ConceptTabBar;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.ui.auth.LoginActivity;
import com.linkup.linkupmobile.ui.auth.PinLockActivity;
import com.linkup.linkupmobile.ui.chat.ChatActivity;
import com.linkup.linkupmobile.ui.chat.ChatLookPicker;
import com.linkup.linkupmobile.ui.chat.EarMode;
import com.linkup.linkupmobile.ui.chat.FloatingPlayer;
import com.linkup.linkupmobile.ui.chat.LinkPreview;
import com.linkup.linkupmobile.ui.chat.TotemSheet;
import com.linkup.linkupmobile.ui.custom.BannerEffectView;
import com.linkup.linkupmobile.ui.custom.LuSwitch;
import com.linkup.linkupmobile.ui.custom.LuVector;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.ui.custom.ProfileFrameView;
import com.linkup.linkupmobile.ui.custom.ReportSheet;
import com.linkup.linkupmobile.ui.custom.Skeleton;
import com.linkup.linkupmobile.ui.custom.TotemView;
import com.linkup.linkupmobile.ui.main.AccountsSheet;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.ui.main.ProfileActivity;
import com.linkup.linkupmobile.ui.nearby.NearbyActivity;
import com.linkup.linkupmobile.utils.Accounts;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.AutoDownload;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Celebrations;
import com.linkup.linkupmobile.utils.CropStyle;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.EdgeToEdge;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LocalCache;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.NameRules;
import com.linkup.linkupmobile.utils.NextUnread;
import com.linkup.linkupmobile.utils.Perf;
import com.linkup.linkupmobile.utils.PushHealth;
import com.linkup.linkupmobile.utils.RemoteConfig;
import com.linkup.linkupmobile.utils.SafeArea;
import com.linkup.linkupmobile.utils.ScreenGuard;
import com.linkup.linkupmobile.utils.SessionManager;
import com.linkup.linkupmobile.utils.SoftEdges;
import com.linkup.linkupmobile.utils.ThemeSwitch;
import com.linkup.linkupmobile.utils.UiSounds;
import com.linkup.linkupmobile.utils.theme.ThemePack;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Налаштування — як на десктопі: Акаунт (профіль, сповіщення, Premium) і Застосунок
 * (оформлення, мова, конфіденційність і безпека) + вихід. Одне вікно: вкладені сторінки
 * "заїжджають" справа і повертаються жестом/кнопкою "назад".
 */
public class SettingsActivity extends LuActivity implements FloatingPlayer.Host {

    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final String[] AURA_COLORS = {
            "#6C5CE7", "#5966F2", "#0984E3", "#00B894", "#00CEC9", "#FDCB6E", "#E17055", "#D63031", "#E84393", "#2D3436"
    };
    private static final DateTimeFormatter BIRTH_UI = DateTimeFormatter.ofPattern("d MMMM yyyy", L.locale());
    private static final DateTimeFormatter SESSION_UI = DateTimeFormatter.ofPattern("d MMM, HH:mm", L.locale());

    // Кольори значків (як кольорові іконки в меню десктопа)
    int C_ACCENT = 0xFF5966F2; // акцент теми — з LuTheme в onCreate
    static final int C_ORANGE = 0xFFF0932B, C_GOLD = 0xFFE58E26, C_PINK = 0xFFE84393,
            C_TEAL = 0xFF00B894, C_GREEN = 0xFF20BF6B, C_PURPLE = 0xFF8E44AD, C_BLUE = 0xFF0984E3, C_RED = 0xFFFF5F57,
            C_GRAY = 0xFF636E72;

    final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout host;
    final ArrayDeque<Page> stack = new ArrayDeque<>();
    private Insets bars = Insets.NONE;
    /** Висота плаваючого плеєра внизу: щоб він не закривав останні рядки. */
    private int playerSpace;

    @Override
    public void onPlayerSpace(int px) {
        if (px == playerSpace) return;
        playerSpace = px;
        for (Page p : stack) applyInsets(p, bars.bottom);
    }

    private JsonObject me = new JsonObject();
    private JsonObject security;
    private int sessionsCount = -1, blockedCount = -1;

    // Посилання на рядки, що оновлюються після завантаження
    private Row rowPremium, rowTwoFactor, rowAppLock, rowBio, rowLastSeen, rowSessions, rowBlocked;
    private Row rowPrivCalls, rowPrivEmail, rowPrivInvites, rowPrivMessages, rowPrivReads;
    private View heroView;

    // Редагування профілю
    private EditProfileForm editForm;
    private String cropTarget = "avatar";

    private final ActivityResultLauncher<CropImageContractOptions> cropLauncher =
            registerForActivityResult(new CropImageContract(), result -> {
                if (result.isSuccessful() && result.getUriContent() != null && editForm != null) {
                    if ("banner".equals(cropTarget)) editForm.onBannerPicked(result.getUriContent());
                    else editForm.onAvatarPicked(result.getUriContent());
                }
            });

    /** Фото для аватара/банера: системний вибір фото → обрізка (без вікна «Камера / Галерея» бібліотеки). */
    private final ActivityResultLauncher<PickVisualMediaRequest> photoPick =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null && editForm != null) editForm.crop(uri);
            });

    private Uri camUri;
    private final ActivityResultLauncher<Uri> takePhoto =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), ok -> {
                if (Boolean.TRUE.equals(ok) && camUri != null && editForm != null) editForm.crop(camUri);
            });

    private final ActivityResultLauncher<String> camPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> {
                if (Boolean.TRUE.equals(ok)) launchCamera();
                else toast(L.t("Без доступу до камери фото не зробити"));
            });

    private void openCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) launchCamera();
        else camPermission.launch(Manifest.permission.CAMERA);
    }

    private void launchCamera() {
        try {
            File dir = new File(getCacheDir(), "camera");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            camUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider",
                    new File(dir, "profile_" + System.currentTimeMillis() + ".jpg"));
            takePhoto.launch(camUri);
        } catch (Exception e) {
            toast(L.t("Помилка відкриття камери"));
        }
    }

    /** Імпорт теми з файлу (.lutheme). */
    private final ActivityResultLauncher<String> themeFileLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) importTheme(uri);
            });

    private final ActivityResultLauncher<String> gifLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null && editForm != null) editForm.onGifPicked(uri);
            });

    // Життєвий цикл

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.apply(this); // справжні відступи системних панелей
        super.onCreate(savedInstanceState);
        C_ACCENT = LuTheme.accent(this);
        setContentView(R.layout.activity_settings);
        // Відкриття/закриття — "виїзд справа" без очікувань (раніше чекали до 450 мс на спільну аватарку
        // і по черзі гасили екрани — звідси затримка й "мильний" перехід)
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
        }
        reveal = getIntent().getIntArrayExtra(EXTRA_REVEAL);
        morph = getIntent().getIntArrayExtra(EXTRA_MORPH);
        concept = DesignConcept.enabled(this);
        if (concept) { // редизайн: вкладка, а не розкриття з шестерні — без кругового «вибуху» й перетворення
            reveal = null;
            morph = null;
            if (Build.VERSION.SDK_INT >= 34) {
                boolean m = DesignConcept.motion();
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, m ? R.anim.lu_v2_fade_in : 0, m ? R.anim.lu_v2_hold : 0);
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, m ? R.anim.lu_v2_hold : 0, m ? R.anim.lu_v2_fade_out : 0);
            }
            findViewById(R.id.settingsRoot).setBackgroundColor(DesignConcept.groupedBg(this));
        }
        if (savedInstanceState != null) {
            // вікно перестворене (тема, мова): без повторного розкриття; меню під нами вже немає — закриття плавним згасанням
            restored = true;
            morph = null;
            reveal = null;
        } else if (morph != null && morph.length >= 5) { reveal = null; morphIn(); }
        else { morph = null; revealIn(); }
        host = findViewById(R.id.pageHost);
        ThemeSwitch.play(this);
        AppPrefs.applyDoodles(findViewById(R.id.settingsRoot));

        // відкрили вкладкою (а не сторінкою з картки профілю) — вміст заїжджає справа, пігулка їде до «Налаштувань»
        boolean viaTab = concept && getIntent().getStringExtra("lu_open_page") == null
                && ConceptTabBar.lastTab >= 0
                && ConceptTabBar.lastTab != ConceptTabBar.SETTINGS;
        if (viaTab) findViewById(R.id.settingsRoot).post(() -> ConceptTabBar.slideIn(this, 1));
        if (concept) tabs = ConceptTabBar.attach(this, ConceptTabBar.SETTINGS,
                new ConceptTabBar.Host() {
                    @Override public void onTab(int tab) { // інша вкладка — на головному; тут лише закриваємось
                        if (tab == ConceptTabBar.PROFILE) { // «Профіль» — своє вікно
                            startActivity(new Intent(SettingsActivity.this, ProfileActivity.class));
                            toProfile = true;
                            finish();
                            return;
                        }
                        ConceptTabBar.pendingTab = tab;
                        finish();
                    }
                    @Override public void onReselect(int tab) { while (stack.size() > 1) pop(); }
                    @Override public void onCompose() {
                        ConceptTabBar.pendingCompose = true;
                        finish();
                    }
                });
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsRoot), (v, insets) -> {
            bars = SafeArea.of(insets);
            if (tabs != null) tabs.setBottomInset(bars.bottom);
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            for (Page p : stack) applyInsets(p, Math.max(bars.bottom, ime.bottom));
            return insets;
        });

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (stack.size() > 1) pop();
                else close();
            }
        });

        // З меню під шестернею відкривається одразу потрібна сторінка, без головної (назад — на головний екран)
        String startPage = savedInstanceState == null ? getIntent().getStringExtra("lu_open_page") : null;
        onlyPage = savedInstanceState != null ? savedInstanceState.getBoolean(STATE_ONLY)
                : startPage != null && getIntent().getBooleanExtra("lu_only_page", false);
        if (!onlyPage) pushRoot();
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_PAGE)) {
            openAppearance(false);
            if (savedInstanceState.getBoolean(STATE_THEMES)) openThemes(false);
        }
        else if (startPage != null) openStart(startPage);
        if (savedInstanceState != null) syncTabBar(false); // вікно перебудувала нова тема — лишаємось на вкладеній сторінці без панелі
        loadMe();
        loadSecurity();
    }

    private boolean enterStarted;
    private boolean onlyPage, instantPush;

    /** Відкрити сторінку на старті (з меню або картки профілю). */
    private void openStart(String page) {
        instantPush = onlyPage;
        switch (page) {
            case "language": openLanguage(false); break;
            case "appearance": openAppearance(false); break;
            case "themes": openAppearance(false); openThemes(false); break;
            case "notifications": openNotifications(); break;
            case "security": openSecurity(); break;
            case "devices": openSessions(); break;
            case "qr": openConnectDesktop(); break;
            case "storage": openStorage(); break;
            case "totems": openTotems(); break;
            case "bots": openBots(); break;
            default: pendingPage = page; return; // "edit" / "style" — щойно завантажиться профіль
        }
        instantPush = false;
    }

    private void startEnterOnce() {
        if (enterStarted) return;
        enterStarted = true;
        startPostponedEnterTransition();
    }

    private boolean restored;

    private void close() {
        if (morph != null) { morphOut(); return; }
        if (revealOut()) return;
        if (restored) {
            View root = findViewById(R.id.settingsRoot);
            if (root != null) {
                root.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(Motion.NORMAL)
                        .setInterpolator(Motion.ACCEL).withEndAction(this::finish).start();
                return;
            }
        }
        finish();
    }

    // Перетворення з картки меню
    // Вікно спершу має форму й колір картки меню (там, де вона стоїть), потім розростається на весь екран,
    // а вміст сторінки проступає крізь колір картки. Назад — те саме у зворотний бік, і під ним знову меню.

    public static final String EXTRA_MORPH = "lu_morph"; // {left, top, right, bottom, radius} картки у вікні
    private int[] morph;
    private final float[] morphRect = new float[5];
    private View morphVeil;
    private boolean morphClosing;

    private void applyMorph(View root, float f) {
        float W = root.getWidth(), H = root.getHeight();
        morphRect[0] = morph[0] * (1f - f);
        morphRect[1] = morph[1] * (1f - f);
        morphRect[2] = morph[2] + (W - morph[2]) * f;
        morphRect[3] = morph[3] + (H - morph[3]) * f;
        morphRect[4] = morph[4] * (1f - f);
        root.invalidateOutline();
        if (morphVeil != null) morphVeil.setAlpha(1f - Math.max(0f, Math.min(1f, (f - 0.12f) / 0.45f)));
        if (host != null) {
            float k = Math.max(0f, Math.min(1f, (f - 0.3f) / 0.5f));
            host.setAlpha(k);
            host.setTranslationY((1f - k) * dp(16));
        }
    }

    private void morphPrepare(View root) {
        root.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(Math.round(morphRect[0]), Math.round(morphRect[1]), Math.round(morphRect[2]), Math.round(morphRect[3]), morphRect[4]);
            }
        });
        root.setClipToOutline(true);
        if (morphVeil == null) {
            morphVeil = new View(this);
            morphVeil.setBackgroundColor(getColor(R.color.lu_card)); // колір картки меню
            ((ViewGroup) root).addView(morphVeil, new ViewGroup.LayoutParams(-1, -1));
        }
        morphVeil.bringToFront();
    }

    private void morphIn() {
        View root = findViewById(R.id.settingsRoot);
        if (root == null) { morph = null; return; }
        root.setVisibility(View.INVISIBLE);
        OneShotPreDrawListener.add(root, () -> {
            morphPrepare(root);
            applyMorph(root, 0f);
            root.setVisibility(View.VISIBLE);
            ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(Perf.isLowEnd(this) ? 300 : 360);
            va.setInterpolator(Motion.DECEL);
            va.addUpdateListener(an -> applyMorph(root, (float) an.getAnimatedValue()));
            va.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator a) {
                    root.setClipToOutline(false); // далі — звичайний повний екран без обрізання
                    if (morphVeil != null) morphVeil.setVisibility(View.GONE);
                }
            });
            va.start();
        });
    }

    private void morphOut() {
        View root = findViewById(R.id.settingsRoot);
        if (root == null || !root.isAttachedToWindow()) { finish(); return; }
        if (morphClosing) return;
        morphClosing = true;
        hideKeyboard();
        if (morphVeil != null) morphVeil.setVisibility(View.VISIBLE);
        morphPrepare(root);
        ValueAnimator va = ValueAnimator.ofFloat(1f, 0f);
        va.setDuration(Perf.isLowEnd(this) ? 260 : 300);
        va.setInterpolator(new PathInterpolator(0.3f, 0f, 0.1f, 1f));
        va.addUpdateListener(an -> applyMorph(root, (float) an.getAnimatedValue()));
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator a) {
                root.setVisibility(View.INVISIBLE);
                finish();
            }
        });
        va.start();
    }

    /** Тестовий редизайн (лише debug): вкладка з панеллю, сгрупований список. */
    private boolean concept;
    /** Закриваємось не «назад», а у вкладку «Профіль»: її вікно вже відкривається поверх. */
    private boolean toProfile;
    private ConceptTabBar tabs;

    @Override
    public void onEnterAnimationComplete() {
        super.onEnterAnimationComplete();
        Runnable r = ConceptTabBar.afterEnter;
        if (r != null) r.run();
    }

    @Override
    public void finish() {
        if (concept) ConceptTabBar.slideOut(this, 1); // «Налаштування» — крайні праворуч
        super.finish();
        if (concept) { ConceptTabBar.crossfade(this, toProfile); return; }
        //noinspection deprecation
        overridePendingTransition(0, 0);
    }

    // Розкриття з шестерні

    public static final String EXTRA_REVEAL = "lu_reveal"; // {x, y, радіус кнопки} у вікні
    private int[] reveal;
    private boolean revealClosing;
    private ImageView revealGear;

    private float revealMax(View root) {
        float w = root.getWidth(), h = root.getHeight();
        float dx = Math.max(reveal[0], w - reveal[0]), dy = Math.max(reveal[1], h - reveal[1]);
        return (float) Math.hypot(dx, dy);
    }

    /** Шестерня поверх, що крутиться в момент розкриття / згортання (саме вікно під нею — коло). */
    private void showRevealGear(float fromRot, float toRot, float fromA, float toA, long dur) {
        ViewGroup content = findViewById(android.R.id.content);
        if (content == null || reveal == null || reveal.length < 4 || reveal[3] != 1) return;
        if (revealGear == null) {
            revealGear = new ImageView(this);
            revealGear.setImageResource(R.drawable.lu_ic_gear);
            revealGear.setPadding(dp(11), dp(11), dp(11), dp(11));
            int s = reveal[2] * 2;
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(s, s);
            lp.leftMargin = reveal[0] - reveal[2];
            lp.topMargin = reveal[1] - reveal[2];
            content.addView(revealGear, lp);
        }
        revealGear.animate().cancel();
        revealGear.setRotation(fromRot);
        revealGear.setAlpha(fromA);
        revealGear.animate().rotation(toRot).alpha(toA).setDuration(dur)
                .setInterpolator(Motion.DECEL).start();
    }

    private void revealIn() {
        View root = findViewById(R.id.settingsRoot);
        if (reveal == null || root == null) return;
        root.setVisibility(View.INVISIBLE);
        OneShotPreDrawListener.add(root, () -> {
            try {
                Animator an = ViewAnimationUtils.createCircularReveal(
                        root, reveal[0], reveal[1], reveal[2], revealMax(root));
                an.setDuration(Perf.isLowEnd(this) ? 340 : 420);
                an.setInterpolator(new PathInterpolator(0.25f, 0.6f, 0.1f, 1f));
                root.setVisibility(View.VISIBLE);
                an.start();
                showRevealGear(0f, 120f, 1f, 0f, 320);
            } catch (Throwable t) {
                root.setVisibility(View.VISIBLE);
            }
        });
    }

    /** true — згортаємо в шестерню (finish — після анімації). */
    private boolean revealOut() {
        View root = findViewById(R.id.settingsRoot);
        if (reveal == null || root == null || !root.isAttachedToWindow()) return false;
        if (revealClosing) return true;
        revealClosing = true;
        try {
            Animator an = ViewAnimationUtils.createCircularReveal(
                    root, reveal[0], reveal[1], revealMax(root), reveal[2]);
            an.setDuration(Perf.isLowEnd(this) ? 280 : 320);
            an.setInterpolator(new PathInterpolator(0.4f, 0f, 0.6f, 1f));
            an.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator a) {
                    root.setVisibility(View.INVISIBLE);
                    finish();
                }
            });
            an.start();
            showRevealGear(120f, 0f, 0f, 1f, 320);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // Сторінки

    static final class Page {
        View root;
        LinearLayout content;
        TextView title;
        ProgressBar progress;
        View skeleton;
        NestedScrollView scroll;
        Runnable onReturn;
    }

    /** v3: будуємо корінь налаштувань — пункти в один рядок, без описів (як на макеті). */
    private boolean rootRows;

    Page newPage(String title) {
        rootRows = false;
        Page p = new Page();
        p.root = LayoutInflater.from(this).inflate(R.layout.page_settings, host, false);
        p.content = p.root.findViewById(R.id.pageContent);
        p.title = p.root.findViewById(R.id.pageTitle);
        p.progress = p.root.findViewById(R.id.pageProgress);
        p.scroll = p.root.findViewById(R.id.pageScroll);
        p.title.setText(title);
        p.root.findViewById(R.id.btnPageBack).setOnClickListener(v -> {
            if (stack.size() > 1) pop();
            else close();
        });
        if (concept) p.root.setBackgroundColor(DesignConcept.groupedBg(this));
        applyInsets(p, bars.bottom);
        SoftEdges.apply(p.scroll);
        // вуаль під шапкою з'являється разом із прокруткою: без неї вона вибілювала верх першої картки й аватарки
        View veil = p.root.findViewById(R.id.pageScrim);
        veil.setAlpha(0f);
        p.scroll.getViewTreeObserver().addOnScrollChangedListener(() ->
                veil.setAlpha(Math.min(1f, Math.max(0, p.scroll.getScrollY()) / (float) dp(28))));
        // шапка сторінки — матове скло, що проявляється, коли вміст поїхав під неї (лише вміст своєї сторінки)
        View header = p.root.findViewById(R.id.pageHeader);
        View scrim = p.root.findViewById(R.id.pageScrim);
        Glass.attach(header, findViewById(R.id.settingsRoot),
                new Glass.Style(getColor(R.color.lu_glass_bar), getColor(R.color.lu_bg_solid))
                        .blur(26).hairline(getColor(R.color.lu_card_edge)),
                on -> {
                    header.setBackground(on ? Glass.of(header).drawable() : null);
                    scrim.setVisibility(on ? View.GONE : View.VISIBLE);
                })
                .solo(host)
                .alpha(() -> Math.round(255 * Math.min(1f, p.scroll.getScrollY() / (float) dp(24))));
        return p;
    }

    /** Скелет сторінки замість кружечка, поки дані йдуть із сервера. */
    void showPageSkeleton(Page p) {
        p.progress.setVisibility(View.GONE);
        if (p.skeleton != null) return;
        p.skeleton = Skeleton.settingsRows(this, 2, 3);
        p.content.addView(p.skeleton, 0);
    }

    void hidePageSkeleton(Page p) {
        p.progress.setVisibility(View.GONE);
        if (p.skeleton != null) {
            if (p.skeleton.getParent() != null) ((ViewGroup) p.skeleton.getParent()).removeView(p.skeleton);
            p.skeleton = null;
        }
    }

    private void applyInsets(Page p, int bottom) {
        View header = p.root.findViewById(R.id.pageHeader);
        header.setPadding(header.getPaddingLeft(), bars.top + dp(8), header.getPaddingRight(), header.getPaddingBottom());
        p.content.setPadding(p.content.getPaddingLeft(), p.content.getPaddingTop(), p.content.getPaddingRight(),
                dp(32) + bottom + playerSpace + (concept && !onlyPage && (stack.isEmpty() || stack.peekLast() == p) ? dp(ConceptTabBar.HEIGHT_DP + 12) : 0));
        // вміст починається під шапкою, але при прокрутці підʼїжджає під неї й тане під вуаллю
        View scrim = p.root.findViewById(R.id.pageScrim);
        if (scrim.getBackground() == null) scrim.setBackground(SoftEdges.scrim(
                concept ? DesignConcept.groupedBg(this) : getColor(R.color.lu_bg_solid)));
        header.post(() -> {
            int h = header.getHeight();
            if (h <= 0) return;
            p.scroll.setPadding(0, h, 0, 0);
            ViewGroup.LayoutParams sl = scrim.getLayoutParams();
            sl.height = h + dp(28);
            scrim.setLayoutParams(sl);
            // розмітка з остаточними відступами готова — тепер можна запускати перехід
            OneShotPreDrawListener.add(p.scroll, this::startEnterOnce);
        });
    }

    /** Нова сторінка "заїжджає" справа, попередня трохи відступає й гасне. */
    void push(Page p) {
        Page prev = stack.peek();
        host.addView(p.root);
        stack.push(p);
        float w = Math.max(host.getWidth(), getResources().getDisplayMetrics().widthPixels);
        if (instantPush || prev == null) {
            // перша сторінка (з меню) — вже "розкривається" колом, без виїзду збоку
            instantPush = false;
            cascade(p.content, 120);
        } else {
            p.root.setTranslationX(w * 0.35f);
            p.root.setAlpha(0f);
            p.root.animate().translationX(0f).alpha(1f).setDuration(Motion.SLOW).setInterpolator(EASE).start();
            cascade(p.content, 60);
        }
        syncTabBar(true);
        if (prev != null) {
            prev.root.animate().translationX(-w * 0.1f).alpha(0f).setDuration(Motion.SLOW).setInterpolator(EASE)
                    .withEndAction(() -> { if (stack.peek() != prev) prev.root.setVisibility(View.INVISIBLE); }).start();
        }
    }

    void pop() {
        if (stack.size() <= 1) return;
        hideKeyboard();
        Page top = stack.pop();
        if (L.t("Оформлення").contentEquals(top.title.getText())) appearanceOpen = false;
        Page prev = stack.peek();
        float w = host.getWidth();
        prev.root.setVisibility(View.VISIBLE);
        prev.root.animate().translationX(0f).alpha(1f).setDuration(Motion.SLOW).setInterpolator(EASE).start();
        top.root.animate().translationX(w * 0.35f).alpha(0f).setDuration(Motion.SLOW).setInterpolator(EASE)
                .withEndAction(() -> host.removeView(top.root)).start();
        if (top == editPageRef) editForm = null;
        if (prev.onReturn != null) prev.onReturn.run();
        syncTabBar(true);
    }

    /** Панель вкладок — лише на головній сторінці Налаштувань; на вкладених (Мова, Оформлення…) її немає. */
    private void syncTabBar(boolean animate) {
        if (tabs == null) return;
        tabs.setShown(!onlyPage && stack.size() <= 1, animate);
    }

    /** Картки сторінки з'являються каскадом знизу. */
    void cascade(LinearLayout content, long baseDelay) {
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dp(18));
            c.animate().alpha(1f).translationY(0f).setStartDelay(baseDelay + Math.min(i, 8) * 40L)
                    .setDuration(Motion.SLOW).setInterpolator(EASE).start();
        }
    }

    // Плитка сторінки
    // Кожна сторінка відкривається пастельною плиткою свого кольору: великим — поточний стан
    // ("Увімкнено", "2 пристрої", "Українська"), під ним — одне речення, за що відповідає сторінка.

    static final int H_LILAC = 0, H_MINT = 1, H_SKY = 2, H_PEACH = 3, H_ROSE = 4;

    private int[] heroTone(int t) {
        switch (t) {
            case H_MINT: return new int[]{getColor(R.color.lu_tile_mint), getColor(R.color.lu_tile_mint_ink), getColor(R.color.lu_tile_mint_sub)};
            case H_SKY: return new int[]{getColor(R.color.lu_tile_sky), getColor(R.color.lu_tile_sky_ink), getColor(R.color.lu_tile_sky_sub)};
            case H_PEACH: return new int[]{getColor(R.color.lu_tile_peach), getColor(R.color.lu_tile_peach_ink), getColor(R.color.lu_tile_peach_sub)};
            case H_ROSE: {
                boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                        == Configuration.UI_MODE_NIGHT_YES;
                return night ? new int[]{0xFF4A2530, 0xFFFFD6DE, 0xFFF2A9B8} : new int[]{0xFFFCE4E8, 0xFF7A1F35, 0xFFA3384F};
            }
            default: return new int[]{getColor(R.color.lu_tile_lilac), getColor(R.color.lu_tile_lilac_ink), getColor(R.color.lu_tile_lilac_sub)};
        }
    }

    /** Плитка на початку сторінки; повертає поле стану, щоб оновити його, коли прийдуть дані. */
    TextView pageHero(LinearLayout c, int icon, int tone, String state, String desc) {
        int[] t = heroTone(tone);
        LinearLayout h = new LinearLayout(this);
        h.setOrientation(LinearLayout.VERTICAL);
        h.setPadding(dp(18), dp(16), dp(18), dp(18));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(26));
        g.setColor(t[0]);
        h.setBackground(g);
        FrameLayout ib = new FrameLayout(this);
        GradientDrawable ig = new GradientDrawable();
        ig.setShape(GradientDrawable.OVAL);
        ig.setColor(getColor(R.color.lu_tile_icon_bg));
        ib.setBackground(ig);
        ImageView ic = new ImageView(this);
        ic.setImageResource(icon);
        ic.setColorFilter(t[1]);
        ib.addView(ic, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        h.addView(ib, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView st = new TextView(this);
        st.setText(state);
        st.setTextSize(23f);
        st.setTypeface(LuFont.extrabold());
        st.setTextColor(t[1]);
        st.setPadding(0, dp(14), 0, 0);
        h.addView(st);
        TextView d = new TextView(this);
        d.setText(desc);
        d.setTextSize(13.5f);
        d.setLineSpacing(dp(2), 1f);
        d.setTextColor(t[2]);
        d.setPadding(0, dp(4), 0, 0);
        h.addView(d);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(6);
        c.addView(h, 0, lp);
        return st;
    }

    static String plural(int n, String one, String few, String many) {
        int m10 = n % 10, m100 = n % 100;
        String w = m10 == 1 && m100 != 11 ? one : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? few : many;
        return n + " " + w;
    }

    private TextView notifHero, secHero;

    // Будівельні блоки

    LinearLayout card(LinearLayout parent, String section) {
        if (concept) return groupedCard(parent, section);
        if (section != null) {
            TextView t = new TextView(this, null, 0, R.style.LuText_Section);
            t.setText(section);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(18), dp(20), 0, dp(8));
            parent.addView(t, lp);
        }
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.lu_settings_card);
        c.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (section == null) lp.topMargin = dp(14);
        parent.addView(c, lp);
        return c;
    }

    /** v3: підпис над групою там, де без нього незрозуміло (у старому стилі підпис ставить сама {@link #card}). */
    private void groupLabel(LinearLayout parent, String text) {
        if (!concept) return;
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13f);
        t.setTextColor(DesignConcept.pal(this).ink2);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(dp(16), dp(18), dp(16), -dp(4));
        parent.addView(t, lp);
    }

    /** Редизайн: секція сгрупованого списку — звичайний заголовок над білою карткою з кутами 12. */
    private LinearLayout groupedCard(LinearLayout parent, String section) {
        DesignConcept.Pal pal = DesignConcept.pal(this);
        if (section != null && false) { // v3: як на макеті — без підписів секцій, лише відступ між блоками
            TextView t = new TextView(this);
            t.setText(section);
            t.setTextSize(13f);
            t.setTextColor(pal.ink2);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(16), dp(24), 0, dp(6));
            parent.addView(t, lp);
        }
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(DesignConcept.groupedCell(this));
        g.setCornerRadius(dp(12));
        c.setBackground(g);
        // тема з об'ємом малює тінь поза карткою — обрізка по контуру її з'їла б
        ThemePack theme = ThemeRuntime.picked();
        c.setClipToOutline(theme == null || theme.depth == null);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(14);
        parent.addView(c, lp);
        return c;
    }

    final class Row {
        final View v;
        final TextView title, sub, value;
        final LuSwitch sw;
        final View chevron;
        final ImageView icon;
        final FrameLayout iconBg;

        Row(LinearLayout card, int iconRes, int color, String titleText, String subText) {
            if (card.getChildCount() > 0) {
                View div = new View(SettingsActivity.this);
                div.setBackgroundColor(getColor(R.color.lu_divider));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(1) / 2 + 1));
                lp.setMarginStart(dp(concept ? 52 : 62));
                lp.setMarginEnd(dp(14));
                card.addView(div, lp);
            }
            v = LayoutInflater.from(SettingsActivity.this).inflate(R.layout.item_settings_row, card, false);
            card.addView(v);
            title = v.findViewById(R.id.rowTitle);
            sub = v.findViewById(R.id.rowSubtitle);
            value = v.findViewById(R.id.rowValue);
            sw = v.findViewById(R.id.rowSwitch);
            chevron = v.findViewById(R.id.rowChevron);
            icon = v.findViewById(R.id.rowIconImg);
            iconBg = v.findViewById(R.id.rowIcon);
            if (concept) { // v3: компактні рядки, як на макеті (~46dp, дрібніший текст)
                v.setMinimumHeight(dp(46));
                v.setPaddingRelative(dp(14), dp(7), dp(12), dp(7));
                ViewGroup.LayoutParams ip = iconBg.getLayoutParams();
                ip.width = dp(26);
                ip.height = dp(26);
                iconBg.setLayoutParams(ip);
                ViewGroup.LayoutParams gp = icon.getLayoutParams();
                gp.width = dp(20);
                gp.height = dp(20);
                icon.setLayoutParams(gp);
                if (title.getParent() instanceof View && ((View) title.getParent()).getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    View col = (View) title.getParent();
                    ViewGroup.MarginLayoutParams cp = (ViewGroup.MarginLayoutParams) col.getLayoutParams();
                    cp.setMarginStart(dp(12));
                    col.setLayoutParams(cp);
                }
                title.setTextSize(14.5f);
                sub.setTextSize(12f);
                value.setTextSize(13.5f);
            }
            title.setText(titleText);
            setSub(subText);
            if (iconRes != 0 && concept) { // редизайн: монохромна синя іконка без кольорового квадрата
                icon.setImageResource(iconRes);
                iconBg.setBackground(null);
                icon.setColorFilter(color == C_RED ? DesignConcept.pal(SettingsActivity.this).red
                        : DesignConcept.pal(SettingsActivity.this).ink); // v3: білі монохромні іконки
            } else if (iconRes != 0) {
                icon.setImageResource(iconRes);
                iconBg.setBackground(chip(color));
                icon.setColorFilter(color);
            } else {
                iconBg.setVisibility(View.GONE);
            }
        }

        private String baseSub, valueText;

        Row setSub(String s) {
            baseSub = s;
            showSub(s);
            if (valueText != null) fitValue();
            return this;
        }

        private final boolean plain = rootRows;

        private void showSub(String s) {
            if (plain) { sub.setVisibility(View.GONE); return; }
            sub.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
            sub.setText(s);
        }

        Row value(String s) {
            valueText = s;
            value.setVisibility(s == null ? View.GONE : View.VISIBLE);
            value.setText(s);
            showSub(baseSub);
            if (s != null) fitValue();
            return this;
        }

        /** Значення-дія («Завершити»): лишається праворуч, навіть коли назва займає два рядки. */
        Row stickyValue(String s) {
            valueText = s;
            value.setVisibility(View.VISIBLE);
            value.setText(s);
            return this;
        }

        /**
         * Великий шрифт / довгий переклад: якщо назва поруч зі значенням не вміщається в один рядок
         * (і рветься посеред слова), значення переїжджає в підпис під назвою — назва отримує всю ширину.
         */
        private void fitValue() {
            final String want = valueText;
            OneShotPreDrawListener.add(v, () -> { // розкладка вже є, кадр ще не намальований
                if (want == null || !want.equals(valueText) || value.getVisibility() != View.VISIBLE) return;
                Layout l = title.getLayout();
                if (l == null || l.getLineCount() <= 1) return;
                // "✓" та інші значки лишаються праворуч — їм місця не треба
                if (want.length() <= 2) return;
                value.setVisibility(View.GONE);
                showSub(baseSub == null || baseSub.isEmpty() ? want : baseSub + " · " + want);
            });
        }

        Row click(Runnable r) {
            v.setOnClickListener(x -> r.run());
            return this;
        }

        Row toggle(boolean on, LuSwitch.OnChange change) {
            chevron.setVisibility(View.GONE);
            sw.setVisibility(View.VISIBLE);
            sw.setChecked(on, false);
            sw.setOnChange(change);
            v.setOnClickListener(x -> sw.performClick());
            return this;
        }

        Row noChevron() {
            chevron.setVisibility(View.GONE);
            return this;
        }

        Row danger() {
            title.setTextColor(C_RED);
            return this;
        }
    }

    private GradientDrawable chip(int color) {
        // пастельна плашка (як плитки головного екрана), іконка — насиченим кольором пункту
        boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        GradientDrawable g = new GradientDrawable();
        g.setColor((color & 0x00FFFFFF) | (night ? 0x3D000000 : 0x24000000));
        g.setCornerRadius(dp(12));
        return g;
    }

    private static int lighten(int c) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r = r + (255 - r) / 4;
        g = g + (255 - g) / 4;
        b = b + (255 - b) / 4;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    TextView note(LinearLayout parent, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(12.5f);
        t.setTextColor(getColor(R.color.lu_text_hint));
        t.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(18), dp(8), dp(18), 0);
        parent.addView(t, lp);
        return t;
    }

    // Головна сторінка

    private void pushRoot() {
        Page p = newPage(L.t("Налаштування"));
        LinearLayout c = p.content;
        if (concept) { // корінь вкладки — без «назад», заголовок по центру (v3)
            p.root.findViewById(R.id.btnPageBack).setVisibility(View.INVISIBLE);
            rootRows = true;
            TextView pt = p.root.findViewById(R.id.pageTitle);
            if (pt != null) {
                pt.setGravity(Gravity.CENTER);
                pt.setPaddingRelative(0, pt.getPaddingTop(), dp(42), pt.getPaddingBottom()); // врівноважити місце «назад» зліва
            }
        }

        heroView = LayoutInflater.from(this).inflate(R.layout.view_settings_profile_row, c, false);
        c.addView(heroView);
        heroView.setOnClickListener(v -> openEditProfile());
        heroView.findViewById(R.id.heroEdit).setOnClickListener(v -> openEditProfile());
        bindHero();

        LinearLayout acc = card(c, L.t("Акаунт"));
        new Row(acc, R.drawable.lu_ic_person_w, C_ACCENT, L.t("Редагувати профіль"), L.t("Імʼя, фото, тег, про себе")).click(this::openEditProfile);
        new Row(acc, R.drawable.lu_ic_bell_w, C_ORANGE, L.t("Сповіщення"), AppPrefs.notifyEnabled(this) ? L.t("Звук, вібрація, текст") : L.t("Вимкнено")).click(this::openNotifications);
        new Row(acc, R.drawable.lu_ic_devices, C_BLUE, L.t("Пристрої"), L.t("Де відкритий ваш акаунт")).click(this::openSessions);
        new Row(acc, R.drawable.lu_ic_laptop, C_PURPLE, L.t("Підключити комп'ютер"), L.t("Вхід на десктопі за QR-кодом")).click(this::openConnectDesktop);
        int accounts = Accounts.list(this).size();
        new Row(acc, R.drawable.lu_ic_group, C_BLUE, L.t("Акаунти"), L.t("Перемкнути або додати ще один"))
                .value(accounts > 1 ? String.valueOf(accounts) : null)
                .click(() -> AccountsSheet.show(this));
        if (RemoteConfig.on(RemoteConfig.NEARBY)) new Row(acc, R.drawable.lu_ic_nearby, C_GREEN, L.t("Поруч · тест"), L.t("Тестова функція: чат без інтернету через Bluetooth і Wi-Fi"))
                .click(() -> NearbyActivity.open(this));
        // LinkUp Premium поки не продаємо: усі його можливості доступні всім (вхід у тарифи прибрано)

        LinearLayout app = card(c, L.t("Застосунок"));
        new Row(app, R.drawable.lu_ic_palette, C_PINK, L.t("Оформлення"), L.t("Тема, колір, фон чатів")).click(this::openAppearance);
        new Row(app, R.drawable.lu_ic_globe, C_TEAL, L.t("Мова"), null).value(L.name()).click(this::openLanguage);
        new Row(app, R.drawable.lu_ic_shield, C_GREEN, L.t("Конфіденційність і безпека"), L.t("Код-пароль, хто бачить і пише")).click(this::openSecurity);
        new Row(app, R.drawable.lu_ic_download, C_TEAL, L.t("Пам'ять і дані"), L.t("Кеш фото, голосових і файлів")).click(this::openStorage);
        new Row(app, R.drawable.lu_ic_trophy, C_GOLD, L.t("Мої тотеми"), L.t("Колекція і рекорди ланцюжків")).click(this::openTotems);
        new Row(app, R.drawable.lu_ic_robot, C_BLUE, L.t("Мої боти"), L.t("Створення й налаштування ботів")).click(this::openBots);
        new Row(app, R.drawable.lu_ic_report, C_ORANGE, L.t("Повідомити про проблему"), L.t("Помилка, незручність або ідея")).click(() -> ReportSheet.app(this));
        new Row(app, R.drawable.lu_ic_group, C_PURPLE, L.t("Розробники"), L.t("Хто створює і тестує LinkUp")).click(this::openCredits);

        // Вихід — окремою карткою внизу, як у класичних налаштуваннях
        LinearLayout out = card(c, null);
        ((LinearLayout.LayoutParams) out.getLayoutParams()).topMargin = dp(22);
        Row logout = new Row(out, R.drawable.lu_ic_logout, C_RED, L.t("Вийти з акаунта"), null);
        logout.title.setTextColor(C_RED);
        logout.chevron.setVisibility(View.GONE);
        logout.click(() -> confirm(L.t("Вийти з акаунта?"), L.t("Ви завжди зможете увійти знову за кодом із пошти."),
                L.t("Вийти"), true, this::logout));
        Row del = new Row(out, R.drawable.lu_ic_delete, C_RED, L.t("Видалити акаунт"), L.t("Назавжди, разом з особистими чатами"));
        del.title.setTextColor(C_RED);
        del.chevron.setVisibility(View.GONE);
        del.click(this::deleteAccount);

        TextView footer = note(c, L.t("LinkUp Mobile · версія ") + versionName());
        footer.setGravity(Gravity.CENTER);
        if (DesignConcept.available(this)) { // прихований перемикач тестового концепту дизайну
            final int[] taps = {0};
            final long[] lastTap = {0};
            footer.setOnClickListener(v -> {
                long now = SystemClock.elapsedRealtime();
                taps[0] = now - lastTap[0] < 600 ? taps[0] + 1 : 1;
                lastTap[0] = now;
                if (taps[0] < 7) return;
                taps[0] = 0;
                boolean on = DesignConcept.toggle(this);
                toast(on ? L.t("Концепт дизайну: увімкнено") : L.t("Концепт дизайну: вимкнено"));
                recreate();
            });
        }

        stack.push(p);
        host.addView(p.root);
        cascade(c, 120);
        p.onReturn = this::bindHero;
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "—";
        }
    }

    /** Редизайн: проста шапка профілю — аватар, імʼя, тег; без банера, кільця, рамки й градієнта. */
    private void plainHero(View h) {
        for (int id : new int[]{R.id.heroBannerCard, R.id.heroAura, R.id.heroFrame}) {
            View v = h.findViewById(id);
            if (v != null) v.setVisibility(View.GONE);
        }
        View card = h.findViewById(R.id.heroCard);
        if (card == null) card = h;
        card.setBackground(null); // v3: шапка прямо на тлі сторінки — великий аватар по центру, під ним імʼя й тег
        card.setElevation(0f);
        if (!(card instanceof LinearLayout) || Boolean.TRUE.equals(card.getTag(R.id.heroEdit))) return;
        card.setTag(R.id.heroEdit, Boolean.TRUE);
        LinearLayout c = (LinearLayout) card;
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(0, dp(8), 0, dp(4));
        for (int i = 0; i < c.getChildCount(); i++) {
            View ch = c.getChildAt(i);
            if (ch.getVisibility() == View.GONE) continue;
            if (ch instanceof FrameLayout && ch.findViewById(R.id.heroAvatar) != null) {
                ch.setLayoutParams(new LinearLayout.LayoutParams(dp(84), dp(84)));
                for (int id : new int[]{R.id.heroAvatar, R.id.heroLetter}) {
                    View v = ch.findViewById(id);
                    if (v == null) continue;
                    v.setLayoutParams(new FrameLayout.LayoutParams(dp(80), dp(80), Gravity.CENTER));
                }
                View av = ch.findViewById(R.id.heroAvatar);
                if (av instanceof ShapeableImageView) {
                    ShapeableImageView s = (ShapeableImageView) av;
                    s.setShapeAppearanceModel(s.getShapeAppearanceModel().toBuilder()
                            .setAllCornerSizes(new RelativeCornerSize(0.3f)).build());
                }
                TextView letter = ch.findViewById(R.id.heroLetter);
                if (letter != null) letter.setTextSize(36f);
            } else if (ch instanceof LinearLayout) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(10);
                ch.setLayoutParams(lp);
                ((LinearLayout) ch).setGravity(Gravity.CENTER_HORIZONTAL);
                for (int id : new int[]{R.id.heroName, R.id.heroSub, R.id.heroAbout}) {
                    View t = ch.findViewById(id);
                    if (t instanceof TextView) ((TextView) t).setGravity(Gravity.CENTER_HORIZONTAL);
                }
                TextView name = ch.findViewById(R.id.heroName);
                if (name != null) name.setTextSize(17f);
                TextView subT = ch.findViewById(R.id.heroSub);
                if (subT != null) subT.setTextSize(12.5f);
            } else if (ch instanceof ImageView) {
                ch.setVisibility(View.GONE); // стрілка «›» — уся шапка й так натискається
            }
        }
    }

    private void bindHero() {
        if (heroView == null || isDestroyed()) return;
        String first = str(me, "firstName"), last = str(me, "lastName");
        String name = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
        ((TextView) heroView.findViewById(R.id.heroName)).setText(name.isEmpty() ? L.t("Завантаження…") : name);

        String tag = str(me, "link_tag"), email = str(me, "email");
        StringBuilder sub = new StringBuilder();
        if (tag != null && !tag.isEmpty()) sub.append("~").append(tag);
        if (email != null && !email.isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append(email);
        ((TextView) heroView.findViewById(R.id.heroSub)).setText(sub.toString());

        TextView about = heroView.findViewById(R.id.heroAbout);
        String a = str(me, "aboutMe");
        about.setVisibility(a == null || a.trim().isEmpty() ? View.GONE : View.VISIBLE);
        about.setText(a);

        heroView.findViewById(R.id.heroPremium).setVisibility(View.GONE); // значок — біля імені
        bindDecor(heroView, myStyle);
        if (concept) plainHero(heroView);

        if (rowPremium != null) rowPremium.value(EdgeClient.bool(me, "premium") ? L.t("Активний") : L.t("Немає"));
    }

    private int auraColor() {
        try {
            String c = str(me, "aura_color");
            return Color.parseColor(c != null && !c.isEmpty() ? c : "#6C5CE7");
        } catch (Exception e) {
            return 0xFF6C5CE7;
        }
    }

    /** Аура навколо аватара: м'яке сяйво + кольорове кільце. */
    private GradientDrawable auraRing(int color) {
        GradientDrawable g = new GradientDrawable();
        if (concept) g.setCornerRadius(dp(31)); // v3: аватари — заокруглені квадрати (30%), кільце — тієї ж форми
        else g.setShape(GradientDrawable.OVAL);
        g.setColor((color & 0x00FFFFFF) | 0x26000000);
        g.setStroke(dp(3), color);
        return g;
    }

    private void bindAvatar(ImageView iv, TextView letter, String url, String name) {
        if (isDestroyed()) return;
        letter.setVisibility(View.GONE);
        if (url != null && !url.isEmpty() && concept) { // v3: якщо фото не завантажилось — приглушена заглушка з літерою
            Drawable fill = DesignConcept.avatarFill(name);
            String n = name != null ? name.trim() : "";
            if (!n.isEmpty()) {
                letter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                letter.setVisibility(View.VISIBLE);
            }
            Glide.with(this).load(url).placeholder(fill).error(fill).centerCrop()
                    .listener(new RequestListener<Drawable>() {
                        @Override public boolean onLoadFailed(GlideException e, Object m,
                                @NonNull Target<Drawable> t, boolean f) { return false; }
                        @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                                Target<Drawable> t,
                                @NonNull DataSource s, boolean f) {
                            letter.setVisibility(View.GONE);
                            return false;
                        }
                    }).into(iv);
        } else if (url != null && !url.isEmpty()) {
            Glide.with(this).load(url).placeholder(R.drawable.lu_avatar_placeholder).transform(AvatarCrop.get()).into(iv);
        } else {
            if (concept) iv.setImageDrawable(DesignConcept.avatarFill(name));
            else iv.setImageResource(R.drawable.lu_avatar_placeholder);
            String n = name != null ? name.trim() : "";
            if (!n.isEmpty()) {
                letter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                letter.setVisibility(View.VISIBLE);
            }
        }
    }

    private String pendingPage;

    private void openPendingPage() {
        String p = pendingPage;
        pendingPage = null;
        if (p != null) instantPush = onlyPage;
        if ("edit".equals(p)) openEditProfile();
        else if ("style".equals(p)) openStyleEditor();
        instantPush = false;
    }

    private void loadMe() {
        SettingsRepository.cachedProfile("me", r -> {
            JsonObject u = EdgeClient.obj(r, "user");
            if (u != null) {
                me = u;
                myStyle = ProfileStyle.from(u.get("profile_style"));
                AppLock.setEnabled(this, EdgeClient.bool(u, "is_app_lock_enabled"));
                bindHero();
                if (tabs != null) { // аватар у панелі: сюди можна потрапити й повз список чатів (зміна мови)
                    String f = str(me, "firstName"), l = str(me, "lastName");
                    tabs.setMe(((f != null ? f : "") + " " + (l != null ? l : "")).trim(), str(me, "avatar_url"));
                }
                if (editForm != null && !editForm.filled) editForm.fill();
                openPendingPage();
            }
        }, err -> { });
    }

    // Розробники

    /** Список веде адмін у LUAS; тут його лише показуємо. */
    private void openCredits() {
        Page p = newPage(L.t("Розробники"));
        LinearLayout c = p.content;
        List<String> dev = RemoteConfig.developers(), test = RemoteConfig.testers();
        credits(c, L.t("Розробка"), dev, C_ACCENT);
        credits(c, L.t("Бета-тестування"), test, C_GREEN);
        if (dev.isEmpty() && test.isEmpty()) note(c, L.t("Список ще збираємо. Імена з'являться тут."));
        push(p);
    }

    private void credits(LinearLayout c, String role, List<String> names, int color) {
        if (names.isEmpty()) return;
        LinearLayout box = card(c, null);
        for (String n : names) new Row(box, R.drawable.lu_ic_person_w, color, n, role).noChevron();
    }

    /** Видалити свій акаунт: треба написати «ВИДАЛИТИ»; з хмарним паролем — ще й пароль. */
    private void deleteAccount() {
        SettingsRepository.profile("security-status", r -> {
            JsonObject tf = EdgeClient.obj(r, "twoFactor");
            boolean pass = tf != null ? EdgeClient.bool(tf, "enabled") : EdgeClient.bool(r, "twoFactor");
            String word = L.t("ВИДАЛИТИ");
            String[] hints = pass ? new String[]{L.t("Напишіть ") + word, L.t("Хмарний пароль")} : new String[]{L.t("Напишіть ") + word};
            int[] types = pass ? new int[]{InputType.TYPE_CLASS_TEXT, PASS} : new int[]{InputType.TYPE_CLASS_TEXT};
            form(L.t("Видалити акаунт назавжди?"),
                    L.t("Особисті чати, ваші повідомлення в групах і профіль зникнуть для всіх. Групи й канали, де ви власник, перейдуть іншим учасникам. Скасувати це неможливо."),
                    hints, types, L.t("Видалити акаунт"), true, (v, s) -> {
                        if (!word.equalsIgnoreCase(v[0].trim())) { s.error(L.t("Напишіть ") + word + L.t(", щоб підтвердити")); return; }
                        s.busy(true);
                        new ChatRepository().deleteAccount(null, pass ? v[1] : null,
                                new ChatRepository.ActionCallback() {
                                    @Override public void onSuccess() {
                                        s.dismiss();
                                        toast(L.t("Акаунт видалено"));
                                        logout();
                                    }
                                    @Override public void onError(String message) {
                                        s.fail(SettingsRepository.human(0, message));
                                    }
                                });
                    });
        }, this::toast);
    }

    private void logout() {
        new AuthRepository().logout();
        SessionManager sm = new SessionManager(this);
        sm.logoutUser();
        if (sm.switchedToOther) { Accounts.relaunch(this, null, 600); return; }
        Intent i = new Intent(this, LoginActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    // LinkUp Premium (billing)

    private static final String[][] PREMIUM_FEATURES = {
            {"palette", L.t("Оформлення профілю"), L.t("Градієнт імені, рамки, ефекти банера, емодзі-статус")},
            {"image", L.t("Рухомі аватар і банер"), L.t("GIF замість звичайних картинок")},
            {"cloud", L.t("Великі файли"), L.t("До 15 ГБ замість 7 ГБ")},
            {"mic", L.t("Більше нагадувань"), L.t("Нагадування й відкладені повідомлення без ліміту")},
            {"bolt", L.t("Захист ланцюжка"), L.t("Заморозки й відновлення розірваного ланцюжка")},
            {"diamond", L.t("Значок Premium"), L.t("Біля вашого імені в профілі")},
    };

    /** Окремий екран Premium (тарифи, оплата, подарунки, сім'я). Повернулись — оновлюємо профіль. */
    private final ActivityResultLauncher<Intent> premiumLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), r -> {
                loadMe();
                if (r.getResultCode() == RESULT_FIRST_USER) openStyleEditor();
            });

    private void openPremium() {
        premiumLauncher.launch(new Intent(this, PremiumActivity.class));
    }

    private void loadPremium(Page p) {
        final JsonObject[] res = new JsonObject[2];
        final int[] left = {2};
        final String[] error = {null};
        Runnable done = () -> {
            if (--left[0] > 0) return;
            hidePageSkeleton(p);
            p.content.removeAllViews();
            if (res[0] == null) {
                note(p.content, error[0] != null ? error[0] : L.t("Не вдалося завантажити дані. Перевірте з'єднання."));
                return;
            }
            renderPremium(p, res[0], res[1] != null ? res[1] : new JsonObject());
            cascade(p.content, 0);
        };
        SettingsRepository.call("billing", "status", r -> { res[0] = r; done.run(); }, e -> { error[0] = e; done.run(); });
        SettingsRepository.call("billing", "plans", r -> { res[1] = r; done.run(); }, e -> done.run());
    }

    private void renderPremium(Page p, JsonObject st, JsonObject plans) {
        LinearLayout c = p.content;
        boolean premium = EdgeClient.bool(st, "premium");
        String plan = str(st, "plan");
        boolean lifetime = EdgeClient.bool(st, "lifetime");
        boolean trial = premium && "trial".equals(plan);
        boolean canceled = EdgeClient.bool(st, "cancelAtPeriodEnd") || "canceled".equals(str(st, "status"));
        String until = str(st, "until");

        // ── Шапка: статус ──
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                premium ? new int[]{0xFFF6D365, 0xFFE58E26} : new int[]{LuTheme.accentEnd(this), C_ACCENT});
        bg.setCornerRadius(dp(24));
        hero.setBackground(bg);
        hero.setPadding(dp(18), dp(22), dp(18), dp(18));
        hero.setElevation(dp(6));
        if (DesignConcept.enabled(this) && !premium) { // тестовий редизайн: суцільна синя картка
            GradientDrawable flat = new GradientDrawable();
            flat.setColor(DesignConcept.pal(this).accent);
            flat.setCornerRadius(dp((int) DesignConcept.R_CARD));
            hero.setBackground(flat);
            hero.setElevation(0f);
        }
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(6);
        c.addView(hero, hl);

        FrameLayout crown = new FrameLayout(this);
        crown.setBackgroundResource(R.drawable.lu_tile_icon_light);
        ImageView ci = new ImageView(this);
        ci.setImageResource(R.drawable.lu_ic_crown);
        int cp = dp(14);
        ci.setPadding(cp, cp, cp, cp);
        crown.addView(ci, new FrameLayout.LayoutParams(-1, -1));
        hero.addView(crown, new LinearLayout.LayoutParams(dp(64), dp(64)));
        crown.animate().rotationBy(0).start();
        ObjectAnimator bob = ObjectAnimator.ofFloat(crown, View.TRANSLATION_Y, 0, -dp(4));
        bob.setDuration(1600);
        bob.setRepeatMode(ValueAnimator.REVERSE);
        bob.setRepeatCount(ValueAnimator.INFINITE);
        bob.setInterpolator(new AccelerateDecelerateInterpolator());
        if (!Perf.isLowEnd(this)) {
            crown.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(@NonNull View v) { }
                @Override public void onViewDetachedFromWindow(@NonNull View v) { bob.cancel(); }
            });
            bob.start();
        }

        TextView head = new TextView(this);
        head.setText(premium ? (trial ? L.t("Пробний Premium") : L.t("Premium активний")) : L.t("Безкоштовний план"));
        head.setTextColor(Color.WHITE);
        head.setTextSize(22);
        head.setTypeface(LuFont.extrabold());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(10);
        hero.addView(head, tl);

        TextView line = new TextView(this);
        String lineText;
        if (lifetime) lineText = L.t("Назавжди — дякуємо, що ви з нами!");
        else if (premium && until != null) lineText = (canceled ? L.t("Діє до ") : trial ? L.t("Пробний період до ") : L.t("Продовжиться ")) + longDate(until);
        else lineText = L.t("Оформлення профілю, великі файли й нагадування без ліміту");
        line.setText(lineText);
        line.setTextColor(0xE6FFFFFF);
        line.setTextSize(13.5f);
        line.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.topMargin = dp(4);
        hero.addView(line, ll);

        LinearLayout actions = new LinearLayout(this);
        actions.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = dp(16);
        hero.addView(actions, al);
        Runnable reload = () -> {
            showPageSkeleton(p);
            loadPremium(p);
            loadMe();
        };
        if (premium) {
            actions.addView(heroButton(L.t("Оформлення профілю"), true, this::openStyleEditor));
            boolean manageable = !lifetime && !trial && !"admin".equals(plan) && !"gift".equals(plan);
            if (manageable && canceled) {
                actions.addView(heroButton(L.t("Відновити"), false, () -> SettingsRepository.call("billing", "resume",
                        r -> { toast(L.t("Підписку відновлено")); reload.run(); }, this::toast)));
            } else if (manageable) {
                actions.addView(heroButton(L.t("Скасувати"), false, () -> confirm(L.t("Скасувати продовження?"),
                        L.t("Premium діятиме до кінця оплаченого періоду."), L.t("Так, скасувати"), true,
                        () -> SettingsRepository.call("billing", "cancel",
                                r -> { toast(L.t("Підписку скасовано — Premium діє до кінця періоду")); reload.run(); }, this::toast))));
            }
        } else if (!EdgeClient.bool(st, "trialUsed")) {
            int days = plans.has("trialDays") ? EdgeClient.integer(plans, "trialDays") : 7;
            actions.addView(heroButton(L.t("Спробувати ") + days + L.t(" днів безкоштовно"), true, () -> SettingsRepository.call("billing", "start-trial",
                    r -> { toast(L.t("Premium увімкнено! Спробуйте оформлення профілю")); reload.run(); }, this::toast)));
        } else {
            actions.addView(heroButton(L.t("Приміряти оформлення"), true, this::openStyleEditor));
        }

        // ── Використання цього місяця ──
        JsonObject limits = EdgeClient.obj(st, "limits");
        if (limits != null && limits.size() > 0) {
            LinearLayout usage = card(c, L.t("Цього місяця"));
            for (String key : limits.keySet()) {
                JsonObject l = limits.getAsJsonObject(key);
                int limit = EdgeClient.integer(l, "limit"), used = EdgeClient.integer(l, "used");
                if (!"stt_month".equals(key) && !"scheduled_pending".equals(key) && !"reminders_active".equals(key)) continue;
                Row r = new Row(usage, 0, 0, limitName(key, null), null).noChevron();
                r.value(limit < 0 ? used + L.t(" · без ліміту") : used + " / " + limit);
                if (limit > 0) {
                    ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                    bar.setMax(limit);
                    bar.setProgress(Math.min(limit, used));
                    bar.setProgressTintList(ColorStateList.valueOf(used >= limit ? C_RED : C_ACCENT));
                    bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xB3808080));
                    LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(6));
                    bl.setMargins(dp(14), 0, dp(14), dp(10));
                    usage.addView(bar, bl);
                }
            }
            if (usage.getChildCount() == 0) {
                ((ViewGroup) usage.getParent()).removeView(usage);
            }
        }

        // ── Що дає Premium ──
        LinearLayout feats = card(c, L.t("Що дає Premium"));
        int[] colors = {C_PINK, C_PURPLE, C_BLUE, C_TEAL, C_ORANGE, C_GOLD};
        int[] icons = {R.drawable.lu_ic_palette, R.drawable.lu_ic_wallpaper, R.drawable.lu_ic_file, R.drawable.lu_ic_sound,
                R.drawable.lu_ic_bell_w, R.drawable.lu_ic_crown};
        for (int i = 0; i < PREMIUM_FEATURES.length; i++) {
            Row r = new Row(feats, icons[i], colors[i], PREMIUM_FEATURES[i][1], PREMIUM_FEATURES[i][2]).noChevron();
            if (i == 0) {
                r.chevron.setVisibility(View.VISIBLE);
                r.click(this::openStyleEditor);
            }
        }

        // ── Free проти Premium ──
        JsonArray lims = EdgeClient.arr(plans, "limits");
        if (lims.size() > 0) {
            LinearLayout cmp = card(c, L.t("Free проти Premium"));
            for (JsonElement e : lims) {
                JsonObject l = e.getAsJsonObject();
                String key = str(l, "key");
                Row r = new Row(cmp, 0, 0, limitName(key, str(l, "description")), null).noChevron();
                r.value(limitValue(key, EdgeClient.integer(l, "free")) + "  →  " + limitValue(key, EdgeClient.integer(l, "premium")));
                r.value.setTextColor(C_ACCENT);
            }
        }

        // ── Плани ──
        JsonArray ps = EdgeClient.arr(plans, "plans");
        if (!premium || canceled) {
            if (ps.size() > 0) {
                LinearLayout box = card(c, L.t("Плани"));
                final String[] chosen = {null};
                double monthly = 0;
                for (JsonElement e : ps) if ("monthly".equals(str(e.getAsJsonObject(), "id"))) monthly = num(e.getAsJsonObject(), "amount");
                List<Row> rows = new ArrayList<>();
                TextView pay = new TextView(this);
                for (JsonElement e : ps) {
                    JsonObject pl = e.getAsJsonObject();
                    String id = str(pl, "id");
                    double amount = num(pl, "amount");
                    int months = EdgeClient.integer(pl, "months");
                    String per = months == 0 ? L.t("разово, назавжди") : months == 12 ? L.t("на рік") : L.t("на місяць");
                    String save = null;
                    if (months == 12 && monthly > 0) {
                        int pct = (int) Math.round(100 - amount / (monthly * 12) * 100);
                        if (pct > 0) save = "−" + pct + "%";
                    }
                    Row r = new Row(box, R.drawable.lu_ic_crown, "founder".equals(id) ? C_GOLD : C_ACCENT,
                            planName(id) + (save != null ? "   " + save : ""), per).noChevron();
                    r.value(money(amount) + " ₴");
                    r.value.setTextColor(getColor(R.color.lu_text_primary));
                    r.v.setTag(id);
                    rows.add(r);
                    r.click(() -> {
                        chosen[0] = id;
                        for (Row x : rows) {
                            boolean on = id.equals(x.v.getTag());
                            x.v.setBackgroundColor(on ? (C_ACCENT & 0x00FFFFFF) | 0x1F000000 : Color.TRANSPARENT);
                            x.title.setTypeface(on ? LuFont.bold() : LuFont.regular());
                        }
                        pay.setText(L.t("Оформити за ") + money(amount) + " ₴");
                    });
                    if ("monthly".equals(id) || chosen[0] == null) {
                        chosen[0] = id;
                    }
                }
                // попередньо обраний — місяць
                for (Row x : rows) if (x.v.getTag().equals(chosen[0])) x.v.performClick();

                pay.setGravity(Gravity.CENTER);
                pay.setTextColor(Color.WHITE);
                pay.setTextSize(15.5f);
                pay.setTypeface(LuFont.bold());
                pay.setBackgroundResource(R.drawable.lu_btn_cta);
                pay.setElevation(dp(6));
                LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-1, dp(54));
                pl.topMargin = dp(16);
                c.addView(pay, pl);
                pay.setOnClickListener(v -> {
                    if (chosen[0] == null) return;
                    pay.setEnabled(false);
                    SettingsRepository.call("billing", "checkout", r -> {
                        pay.setEnabled(true);
                        String url = str(r, "url");
                        if (url == null) { toast(L.t("Не вдалося. Спробуйте пізніше")); return; }
                        try {
                            Intent intent = new Intent(SettingsActivity.this, PaymentActivity.class);
                            intent.putExtra(PaymentActivity.EXTRA_URL, url);
                            intent.putExtra(PaymentActivity.EXTRA_RESULT_URL, "https://linkup.app/success");
                            startActivity(intent);
                            p.onReturn = () -> loadPremium(p); // повернулись з оплати — оновлюємо
                        } catch (Exception ex) {
                            toast(L.t("Немає браузера для оплати"));
                        }
                    }, err -> {
                        pay.setEnabled(true);
                        toast(err.contains("BILLING_NOT_CONFIGURED") ? L.t("Оплата ще налаштовується — зовсім скоро!") : err);
                    }, "plan", chosen[0]);
                });
                if (plans.has("configured") && !EdgeClient.bool(plans, "configured")) {
                    note(c, L.t("Оплата карткою з'явиться найближчим часом."));
                }
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // повернулися з браузера після оплати — оновлюємо сторінку Premium, якщо вона відкрита
        Page top = stack.peek();
        if (top != null && "LinkUp Premium".contentEquals(top.title.getText()) && top.onReturn != null) {
            Runnable r = top.onReturn;
            top.onReturn = null;
            r.run();
            loadMe();
        }
    }

    private TextView heroButton(String text, boolean primary, Runnable onClick) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(13.5f);
        b.setTypeface(LuFont.bold());
        b.setTextColor(primary ? C_ACCENT : Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(100));
        g.setColor(primary ? Color.WHITE : 0x33FFFFFF);
        b.setBackground(g);
        b.setPadding(dp(16), 0, dp(16), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(38));
        lp.setMargins(dp(4), 0, dp(4), 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private static double num(JsonObject o, String k) {
        try { return o.get(k).getAsDouble(); } catch (Exception e) { return 0; }
    }

    private static String money(double v) {
        return v == Math.floor(v) ? String.valueOf((long) v) : String.format(Locale.US, "%.2f", v);
    }

    private static String longDate(String iso) {
        try {
            return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(BIRTH_UI);
        } catch (Exception e) {
            return iso.length() >= 10 ? iso.substring(0, 10) : iso;
        }
    }

    private static String planName(String id) {
        switch (id == null ? "" : id) {
            case "monthly": return L.t("Місяць");
            case "yearly": return L.t("Рік");
            case "student": return L.t("Студентський");
            case "family": return L.t("Сімейний");
            case "founder": return L.t("Засновник · назавжди");
            default: return id;
        }
    }

    private static String limitName(String key, String fallback) {
        switch (key == null ? "" : key) {
            case "file_mb": return L.t("Розмір файлу");
            case "stt_month": return L.t("Розпізнавання голосових");
            case "voice_minutes": return L.t("Довжина голосового");
            case "reminders_active": return L.t("Активні нагадування");
            case "scheduled_pending": return L.t("Відкладені повідомлення");
            case "pinned_chats": return L.t("Закріплені чати");
            case "streak_freezes_month": return L.t("Заморозки ланцюжка / міс");
            case "streak_restores_week": return L.t("Відновлення ланцюжка / тиж");
            default: return fallback != null ? fallback : key;
        }
    }

    private static String limitValue(String key, int v) {
        if (v < 0) return "∞";
        switch (key == null ? "" : key) {
            case "file_mb": return v >= 1024 ? (v / 1024) + L.t(" ГБ") : v + L.t(" МБ");
            case "voice_minutes": return v + L.t(" хв");
            case "stt_month": return v + L.t(" / міс");
            default: return String.valueOf(v);
        }
    }

    // Оформлення профілю (Premium)

    private static final String[][] GRADIENTS = {
            {"#a29bfe", "#00cec9"}, {"#fd79a8", "#fdcb6e"}, {"#ff7675", "#fab1a0"}, {"#74b9ff", "#0984e3"},
            {"#55efc4", "#00b894"}, {"#e84393", "#a29bfe"}, {"#f6d365", "#fda085"}, {"#dfe6e9", "#81ecec"}};
    private static final String[] STYLE_ACCENTS = {"#6c5ce7", "#00b894", "#0984e3", "#e84393", "#e17055", "#fdcb6e", "#00cec9", "#2d3436"};
    private static final String[] EMOJIS = {"🔥", "❤️", "😎", "✨", "🎮", "💻", "🎨", "⭐", "🌙", "☀️", "🚀", "🎵", "☕",
            "🌿", "⚡", "💎", "🌸", "🐾", "❄️", "✈️", "📚", "🎁", "🎧", "👑", "🦄", "🍀"};

    private ProfileStyle myStyle;

    private void openStyleEditor() {
        boolean premium = EdgeClient.bool(me, "premium");
        ProfileStyle st = myStyle != null ? myStyle.copy() : new ProfileStyle();
        Page p = newPage(L.t("Оформлення профілю"));
        LinearLayout c = p.content;

        // ── Живий перегляд ──
        View preview = LayoutInflater.from(this).inflate(R.layout.view_settings_hero, c, false);
        preview.findViewById(R.id.heroEdit).setVisibility(View.GONE);
        preview.setClickable(false);
        c.addView(preview);
        Runnable apply = () -> bindDecor(preview, st);
        apply.run();

        if (!premium) note(c, L.t("Приміряйте все, що завгодно — зберегти оформлення можна з Premium 👑"));

        // ── Градієнт імені ──
        LinearLayout gradRow = chipRow(card(c, L.t("Градієнт імені")));
        List<View> gradChips = new ArrayList<>();
        View noneG = swatchChip(null, null, true);
        gradRow.addView(noneG);
        gradChips.add(noneG);
        for (String[] g : GRADIENTS) {
            View v = swatchChip(g[0], g[1], false);
            gradRow.addView(v);
            gradChips.add(v);
        }
        Runnable markGrad = () -> {
            for (int i = 0; i < gradChips.size(); i++) {
                boolean sel = i == 0 ? !st.hasGradient()
                        : st.hasGradient() && GRADIENTS[i - 1][0].equalsIgnoreCase(st.gradientFrom) && GRADIENTS[i - 1][1].equalsIgnoreCase(st.gradientTo);
                setSwatchSelected(gradChips.get(i), sel);
            }
        };
        for (int i = 0; i < gradChips.size(); i++) {
            final int idx = i;
            gradChips.get(i).setOnClickListener(v -> {
                if (idx == 0) { st.gradientFrom = null; st.gradientTo = null; }
                else { st.gradientFrom = GRADIENTS[idx - 1][0]; st.gradientTo = GRADIENTS[idx - 1][1]; }
                markGrad.run();
                apply.run();
                pop(v);
            });
        }
        markGrad.run();

        // ── Шрифт ──
        textChips(card(c, L.t("Шрифт імені")), ProfileStyle.FONTS, st.font(), ProfileDecor::fontLabel,
                id -> { st.setFont(id); apply.run(); }, true);

        // ── Рамка ──
        textChips(card(c, L.t("Рамка аватара")), ProfileStyle.FRAMES, st.frame(), ProfileDecor::frameLabel,
                id -> { st.setFrame(id); apply.run(); }, false);

        // ── Ефект банера ──
        textChips(card(c, L.t("Ефект банера")), ProfileStyle.EFFECTS, st.effect(), ProfileDecor::effectLabel,
                id -> { st.setEffect(id); apply.run(); }, false);

        // ── Емодзі-статус ──
        LinearLayout emojiCard = card(c, L.t("Емодзі-статус"));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(7);
        grid.setPadding(dp(6), dp(6), dp(6), dp(6));
        emojiCard.addView(grid);
        List<TextView> emojiViews = new ArrayList<>();
        List<String> emojis = new ArrayList<>();
        emojis.add(null);
        emojis.addAll(LuVector.statusChoices(this));
        for (String e : emojis) {
            TextView t = new TextView(this);
            Drawable vd = e == null ? null : LuVector.status(this, e, C_ACCENT);
            if (vd != null) {
                vd.setBounds(0, 0, dp(24), dp(24));
                t.setCompoundDrawables(vd, null, null, null);
                t.setPadding(dp(9), 0, 0, 0);
            } else {
                t.setText(e == null ? "∅" : e);
                t.setTextSize(e == null ? 18 : 22);
            }
            t.setGravity(Gravity.CENTER);
            t.setTextColor(getColor(R.color.lu_text_hint));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = dp(42);
            lp.height = dp(42);
            lp.setMargins(dp(2), dp(2), dp(2), dp(2));
            t.setLayoutParams(lp);
            t.setTag(e);
            t.setOnClickListener(v -> {
                st.emojiStatus = e;
                for (TextView x : emojiViews) markEmoji(x, Objects.equals(x.getTag(), st.emojiStatus));
                apply.run();
                pop(v);
            });
            emojiViews.add(t);
            grid.addView(t);
        }
        for (TextView x : emojiViews) markEmoji(x, Objects.equals(x.getTag(), st.emojiStatus));

        // ── Акцент ──
        LinearLayout accRow = chipRow(card(c, L.t("Колір акценту")));
        List<View> accChips = new ArrayList<>();
        View noneA = swatchChip(null, null, true);
        accRow.addView(noneA);
        accChips.add(noneA);
        for (String a : STYLE_ACCENTS) {
            View v = swatchChip(a, a, false);
            accRow.addView(v);
            accChips.add(v);
        }
        Runnable markAcc = () -> {
            for (int i = 0; i < accChips.size(); i++) {
                setSwatchSelected(accChips.get(i), i == 0 ? st.accent == null : STYLE_ACCENTS[i - 1].equalsIgnoreCase(st.accent));
            }
        };
        for (int i = 0; i < accChips.size(); i++) {
            final int idx = i;
            accChips.get(i).setOnClickListener(v -> {
                st.accent = idx == 0 ? null : STYLE_ACCENTS[idx - 1];
                markAcc.run();
                apply.run();
                pop(v);
            });
        }
        markAcc.run();

        // ── Посилання ──
        LinearLayout linksCard = card(c, L.t("Посилання в профілі"));
        linksCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        List<EditText[]> linkFields = new ArrayList<>();
        TextView addLink = new TextView(this);
        Runnable[] addRow = new Runnable[1];
        addRow[0] = () -> {
            if (linkFields.size() >= ProfileStyle.MAX_LINKS) return;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            EditText title = new EditText(this, null, 0, R.style.LuEditField_Code);
            title.setHint(L.t("Назва (напр. GitHub)"));
            title.setSingleLine(true);
            title.setFilters(new InputFilter[]{new InputFilter.LengthFilter(24)});
            EditText url = new EditText(this, null, 0, R.style.LuEditField_Code);
            url.setHint("https://…");
            url.setSingleLine(true);
            url.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
            row.addView(title, new LinearLayout.LayoutParams(-1, dp(48)));
            LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-1, dp(48));
            ul.topMargin = dp(6);
            row.addView(url, ul);
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            if (!linkFields.isEmpty()) rl.topMargin = dp(14);
            linksCard.addView(row, linksCard.getChildCount() - 1, rl);
            linkFields.add(new EditText[]{title, url});
            addLink.setVisibility(linkFields.size() >= ProfileStyle.MAX_LINKS ? View.GONE : View.VISIBLE);
        };
        addLink.setText(L.t("+ Додати посилання"));
        addLink.setTextColor(C_ACCENT);
        addLink.setTextSize(14.5f);
        addLink.setTypeface(LuFont.bold());
        addLink.setPadding(dp(8), dp(12), dp(8), dp(4));
        addLink.setOnClickListener(v -> addRow[0].run());
        linksCard.addView(addLink);
        for (ProfileStyle.Link l : st.links) {
            addRow[0].run();
            EditText[] f = linkFields.get(linkFields.size() - 1);
            f[0].setText(l.title);
            f[1].setText(l.url);
        }

        // ── Зберегти / скинути ──
        FrameLayout saveBox = new FrameLayout(this);
        TextView save = new TextView(this);
        save.setText(premium ? L.t("Зберегти оформлення") : L.t("Зберегти з Premium 👑"));
        save.setGravity(Gravity.CENTER);
        save.setTextColor(Color.WHITE);
        save.setTextSize(15.5f);
        save.setTypeface(LuFont.bold());
        save.setBackgroundResource(R.drawable.lu_btn_cta);
        save.setElevation(dp(6));
        saveBox.addView(save, new FrameLayout.LayoutParams(-1, -1));
        ProgressBar sp = new ProgressBar(this);
        sp.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        sp.setVisibility(View.GONE);
        sp.setElevation(dp(8));
        saveBox.addView(sp, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(54));
        sl.topMargin = dp(20);
        c.addView(saveBox, sl);

        TextView reset = new TextView(this);
        reset.setText(L.t("Скинути оформлення"));
        reset.setGravity(Gravity.CENTER);
        reset.setTextColor(C_RED);
        reset.setTextSize(14);
        reset.setPadding(0, dp(14), 0, dp(6));
        c.addView(reset, new LinearLayout.LayoutParams(-1, -2));

        save.setOnClickListener(v -> {
            if (!EdgeClient.bool(me, "premium")) {
                confirm(L.t("Потрібен LinkUp Premium"), L.t("Оформлення профілю бачать усі, хто відкриє ваш профіль — на телефоні й комп'ютері."),
                        L.t("Детальніше про Premium"), false, this::openPremium);
                return;
            }
            st.links.clear();
            for (EditText[] f : linkFields) {
                String t = f[0].getText().toString().trim(), u = f[1].getText().toString().trim();
                if (t.isEmpty() && u.isEmpty()) continue;
                if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
                if (!t.isEmpty()) st.links.add(new ProfileStyle.Link(t, u));
            }
            save.setText("");
            sp.setVisibility(View.VISIBLE);
            hideKeyboard();
            Object payload = st.isEmpty() ? JsonNull.INSTANCE : st.toJson();
            SettingsRepository.profile("update-style", r -> {
                myStyle = st.isEmpty() ? null : st;
                toast(L.t("Оформлення збережено ✨"));
                loadMe();
                pop();
            }, err -> {
                sp.setVisibility(View.GONE);
                save.setText(L.t("Зберегти оформлення"));
                toast(err);
            }, "style", payload);
        });
        reset.setOnClickListener(v -> confirm(L.t("Скинути оформлення?"), L.t("Профіль повернеться до звичайного вигляду."), L.t("Скинути"), true, () -> {
            if (!EdgeClient.bool(me, "premium")) {
                pop();
                return;
            }
            SettingsRepository.profile("update-style", r -> {
                myStyle = null;
                toast(L.t("Оформлення скинуто"));
                loadMe();
                pop();
            }, this::toast, "style", JsonNull.INSTANCE);
        }));
        push(p);
    }

    /** Малює оформлення на картці профілю (головна сторінка і перегляд у редакторі). */
    private void bindDecor(View card, ProfileStyle st) {
        if (isDestroyed()) return;
        String first = str(me, "firstName"), last = str(me, "lastName");
        String name = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
        boolean premium = EdgeClient.bool(me, "premium");
        int[] pal = ProfileDecor.palette(st, str(me, "aura_color"));
        TextView nameView = card.findViewById(R.id.heroName);
        ProfileDecor.decorateName(nameView, name.isEmpty() ? L.t("Завантаження…") : name, st, premium,
                LuFont.extrabold(), getColor(R.color.lu_text_primary));

        ImageView banner = card.findViewById(R.id.heroBanner);
        String b = str(me, "banner_url");
        if (b != null && !b.isEmpty()) Glide.with(this).load(b).centerCrop().into(banner);
        else {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1]});
            banner.setImageDrawable(g);
        }
        BannerEffectView fx = card.findViewById(R.id.heroEffect);
        fx.setEffect(st != null ? st.effect() : "none", pal[0], pal[1]);

        ProfileFrameView frame = card.findViewById(R.id.heroFrame);
        frame.setRingInset(dp(10)); // кільце на 46dp від центру; сяйво в межах 112dp-блоку
        String fr = st != null ? st.frame() : "none";
        frame.setFrame(fr, pal[0], pal[1]);
        card.findViewById(R.id.heroAura).setBackground("none".equals(fr) ? auraRing(auraColor()) : null);
        bindAvatar(card.findViewById(R.id.heroAvatar), card.findViewById(R.id.heroLetter), str(me, "avatar_url"), name);
    }

    private LinearLayout chipRow(LinearLayout card) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout row = new LinearLayout(this);
        row.setPadding(dp(8), dp(10), dp(8), dp(10));
        hs.addView(row);
        card.addView(hs);
        return row;
    }

    private interface Label { String of(String id); }
    private interface Picked { void on(String id); }

    /** Ряд текстових пігулок (шрифт / рамка / ефект). previewFont — показати назву шрифтом. */
    private void textChips(LinearLayout card, List<String> ids, String selected, Label label, Picked picked, boolean previewFont) {
        LinearLayout row = chipRow(card);
        List<TextView> chips = new ArrayList<>();
        for (String id : ids) {
            TextView t = new TextView(this, null, 0, R.style.LuChip);
            t.setText(label.of(id));
            if (previewFont) {
                Typeface tf = ProfileDecor.font(this, id);
                if (tf != null) t.setTypeface(tf);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
            lp.setMarginEnd(dp(8));
            t.setActivated(id.equals(selected));
            t.setOnClickListener(v -> {
                for (TextView x : chips) x.setActivated(x == v);
                picked.on(id);
                pop(v);
            });
            chips.add(t);
            row.addView(t, lp);
        }
    }

    private View swatchChip(String from, String to, boolean none) {
        FrameLayout ring = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(44), dp(44));
        lp.setMarginEnd(dp(6));
        ring.setLayoutParams(lp);
        View dot = new View(this);
        GradientDrawable g;
        if (none) {
            g = new GradientDrawable();
            g.setColor(0x14000000);
            g.setStroke(dp(1), 0x33000000);
        } else {
            g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{Color.parseColor(from), Color.parseColor(to)});
        }
        g.setShape(GradientDrawable.OVAL);
        dot.setBackground(g);
        ring.addView(dot, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
        if (none) {
            TextView x = new TextView(this);
            x.setText("∅");
            x.setGravity(Gravity.CENTER);
            x.setTextColor(getColor(R.color.lu_text_hint));
            ring.addView(x, new FrameLayout.LayoutParams(-1, -1));
        }
        return ring;
    }

    private void setSwatchSelected(View ring, boolean sel) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(Color.TRANSPARENT);
        g.setStroke(dp(2), sel ? getColor(R.color.lu_text_primary) : Color.TRANSPARENT);
        ring.setBackground(g);
    }

    private void markEmoji(TextView t, boolean sel) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(sel ? (C_ACCENT & 0x00FFFFFF) | 0x29000000 : Color.TRANSPARENT);
        if (sel) g.setStroke(dp(1), C_ACCENT);
        t.setBackground(g);
    }

    private void pop(View v) {
        v.animate().scaleX(0.88f).scaleY(0.88f).setDuration(80).withEndAction(() ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start()).start();
    }

    // Редагування профілю

    private Page editPageRef;

    private void openEditProfile() {
        Page p = newPage(L.t("Профіль"));
        View v = LayoutInflater.from(this).inflate(R.layout.view_edit_profile, p.content, false);
        p.content.addView(v);
        editPageRef = p;
        editForm = new EditProfileForm(v);
        editForm.fill();
        LinearLayout style = card(p.content, L.t("Персоналізація"));
        new Row(style, R.drawable.lu_ic_palette, C_PINK, L.t("Оформлення профілю"), L.t("Градієнт імені, рамка, ефект банера, емодзі"))
                .click(this::openStyleEditor);
        push(p);
    }

    private final class EditProfileForm {
        final View v;
        final ImageView avatar, banner;
        final View auraView, avatarProgress, tagProgress, saveProgress;
        final EditText first, last, about, tag;
        final TextView birth, counter, tagStatus, error, save;
        final LinearLayout swatches;
        boolean filled = false;
        String birthIso;        // yyyy-MM-dd
        String avatarUrl, bannerUrl;
        String aura = AURA_COLORS[0];
        String tagState = "same"; // same | ok | taken | invalid | checking | empty
        Runnable tagCheck;

        private void hideLetter() {
            View l = v.findViewById(R.id.editLetter);
            if (l != null) l.setVisibility(View.GONE);
        }

        EditProfileForm(View root) {
            v = root;
            avatar = v.findViewById(R.id.editAvatar);
            banner = v.findViewById(R.id.editBanner);
            auraView = v.findViewById(R.id.editAura);
            avatarProgress = v.findViewById(R.id.editAvatarProgress);
            tagProgress = v.findViewById(R.id.editTagProgress);
            saveProgress = v.findViewById(R.id.editSaveProgress);
            first = v.findViewById(R.id.editFirstName);
            last = v.findViewById(R.id.editLastName);
            about = v.findViewById(R.id.editAbout);
            tag = v.findViewById(R.id.editTag);
            birth = v.findViewById(R.id.editBirth);
            counter = v.findViewById(R.id.editAboutCounter);
            tagStatus = v.findViewById(R.id.editTagStatus);
            error = v.findViewById(R.id.editError);
            save = v.findViewById(R.id.editSave);
            swatches = v.findViewById(R.id.editAuraSwatches);

            v.findViewById(R.id.editAvatarFrame).setOnClickListener(x -> pickImage("avatar"));
            v.findViewById(R.id.editBannerBtn).setOnClickListener(x -> pickImage("banner"));
            banner.setOnClickListener(x -> pickImage("banner"));
            birth.setOnClickListener(x -> pickBirth());
            save.setOnClickListener(x -> save());
            View tagField = v.findViewById(R.id.editTagField);
            Drawable box = v.findViewById(R.id.editFirstName).getBackground(); // рамка, як у решти полів
            if (box != null && box.getConstantState() != null) tagField.setBackground(box.getConstantState().newDrawable(getResources()).mutate());
            tag.setOnFocusChangeListener((x, f) -> tagField.setActivated(f));

            about.addTextChangedListener(simpleWatcher(s -> counter.setText(s.length() + " / 160")));
            tag.addTextChangedListener(simpleWatcher(s -> scheduleTagCheck()));
            // ім'я — літери (латиниця, кирилиця), цифри, кілька знаків; тег — латиниця, цифри, _ . -
            first.setFilters(NameRules.nameFilters());
            last.setFilters(NameRules.nameFilters());
            tag.setFilters(NameRules.tagFilters());
        }

        void fill() {
            String f = str(me, "firstName");
            if (f == null && me.size() == 0) return; // ще не завантажено
            filled = true;
            first.setText(nz(f));
            last.setText(nz(str(me, "lastName")));
            about.setText(nz(str(me, "aboutMe")));
            counter.setText(about.length() + " / 160");
            tag.setText(nz(str(me, "link_tag")));
            tagState = "same";
            showTagStatus();
            birthIso = str(me, "birthDate");
            showBirth();
            avatarUrl = str(me, "avatar_url");
            bannerUrl = str(me, "banner_url");
            String a = str(me, "aura_color");
            aura = a != null && a.matches("#[0-9a-fA-F]{6}") ? a.toUpperCase() : AURA_COLORS[0];
            TextView letterView = v.findViewById(R.id.editLetter);
            bindAvatar(avatar, letterView != null ? letterView : new TextView(SettingsActivity.this), avatarUrl, f);
            { // без свого банера (або він недоступний) — кольори оформлення, а не порожнє місце
                ProfileStyle st = ProfileStyle.from(me.get("profile_style"));
                int[] c = ProfileDecor.palette(st, str(me, "aura_color"));
                GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{c[0], c[1]});
                if (bannerUrl != null && !bannerUrl.isEmpty()) Glide.with(SettingsActivity.this).load(bannerUrl).error(fill).centerCrop().into(banner);
                else banner.setImageDrawable(fill);
            }
            buildSwatches();
            applyAura();
        }

        void buildSwatches() {
            swatches.removeAllViews();
            List<String> colors = new ArrayList<>();
            for (String c : AURA_COLORS) colors.add(c.toUpperCase());
            if (!colors.contains(aura)) colors.add(0, aura);
            for (String c : colors) {
                FrameLayout ring = new FrameLayout(SettingsActivity.this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(42), dp(42));
                lp.setMarginEnd(dp(6));
                View dot = new View(SettingsActivity.this);
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(Color.parseColor(c));
                dot.setBackground(g);
                FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(dp(30), dp(30), Gravity.CENTER);
                ring.addView(dot, dl);
                ring.setTag(c);
                ring.setOnClickListener(x -> {
                    aura = c;
                    applyAura();
                    dot.animate().scaleX(0.8f).scaleY(0.8f).setDuration(90).withEndAction(() ->
                            dot.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start()).start();
                });
                swatches.addView(ring, lp);
            }
        }

        void applyAura() {
            aura = aura.toUpperCase();
            auraView.setBackground(auraRing(Color.parseColor(aura)));
            for (int i = 0; i < swatches.getChildCount(); i++) {
                View r = swatches.getChildAt(i);
                boolean sel = aura.equals(r.getTag());
                GradientDrawable g = new GradientDrawable();
                g.setShape(GradientDrawable.OVAL);
                g.setColor(Color.TRANSPARENT);
                g.setStroke(dp(2), sel ? getColor(R.color.lu_text_primary) : Color.TRANSPARENT);
                r.setBackground(g);
            }
        }

        void pickImage(String target) {
            cropTarget = target;
            boolean gif = EdgeClient.bool(me, "premium");
            String[] opts = gif
                    ? new String[]{L.t("Фото з галереї"), L.t("Зробити фото"), L.t("GIF-анімація")}
                    : new String[]{L.t("Фото з галереї"), L.t("Зробити фото")};
            choice("banner".equals(target) ? L.t("Банер") : L.t("Аватар"),
                    gif ? L.t("Можна поставити й рухомий GIF") : L.t("Звідки взяти зображення"), opts, -1, -1, i -> {
                        if (i == 0) photoPick.launch(new PickVisualMediaRequest.Builder()
                                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
                        else if (i == 1) openCamera();
                        else gifLauncher.launch("image/gif");
                    });
        }

        /** Обрізка вибраного фото (екран у стилі LinkUp). */
        void crop(Uri uri) {
            boolean b = "banner".equals(cropTarget);
            CropImageOptions o = b
                    ? CropStyle.banner(SettingsActivity.this)
                    : CropStyle.avatar(SettingsActivity.this);
            cropLauncher.launch(new CropImageContractOptions(uri, o));
        }

        void onGifPicked(Uri uri) {
            boolean isBanner = "banner".equals(cropTarget);
            ImageView target = isBanner ? banner : avatar;
            if (isBanner) Glide.with(SettingsActivity.this).asGif().load(uri).centerCrop().into(target);
            else Glide.with(SettingsActivity.this).asGif().load(uri).transform(AvatarCrop.get()).into(target);
            if (!isBanner) hideLetter();
            if (!isBanner) avatarProgress.setVisibility(View.VISIBLE);
            else banner.setAlpha(0.6f);
            SettingsRepository.uploadRaw(SettingsActivity.this, uri, "image/gif", isBanner ? "banner.gif" : "avatar.gif", url -> {
                if (isBanner) { bannerUrl = url; banner.animate().alpha(1f).setDuration(Motion.NORMAL).start(); }
                else { avatarUrl = url; avatarProgress.setVisibility(View.GONE); }
            }, err -> {
                avatarProgress.setVisibility(View.GONE);
                banner.setAlpha(1f);
                toast(L.t("Не вдалося завантажити GIF: ") + err);
            });
        }

        void pickStill(String target) {
            cropTarget = target;
            CropImageOptions o = CropStyle.avatar(SettingsActivity.this);
            if ("banner".equals(target)) {
                o.aspectRatioX = 3;
                o.aspectRatioY = 1;
                o.cropShape = CropImageView.CropShape.RECTANGLE;
            } else {
                o.aspectRatioX = 1;
                o.aspectRatioY = 1;
                o.cropShape = CropImageView.CropShape.OVAL;
            }
            o.fixAspectRatio = true;
            cropLauncher.launch(new CropImageContractOptions(null, o));
        }

        void onAvatarPicked(Uri uri) {
            Glide.with(SettingsActivity.this).load(uri).transform(AvatarCrop.get()).into(avatar);
            hideLetter();
            avatarProgress.setVisibility(View.VISIBLE);
            SettingsRepository.uploadImage(SettingsActivity.this, uri, 800, url -> {
                avatarUrl = url;
                avatarProgress.setVisibility(View.GONE);
            }, err -> {
                avatarProgress.setVisibility(View.GONE);
                toast(L.t("Не вдалося завантажити фото: ") + err);
            });
        }

        void onBannerPicked(Uri uri) {
            Glide.with(SettingsActivity.this).load(uri).centerCrop().into(banner);
            banner.setAlpha(0.6f);
            SettingsRepository.uploadImage(SettingsActivity.this, uri, 1500, url -> {
                bannerUrl = url;
                banner.animate().alpha(1f).setDuration(Motion.NORMAL).start();
            }, err -> {
                banner.setAlpha(1f);
                toast(L.t("Не вдалося завантажити банер: ") + err);
            });
        }

        void pickBirth() {
            LocalDate d = parseBirth();
            if (d == null) d = LocalDate.now().minusYears(20);
            DatePickerDialog dlg = new DatePickerDialog(SettingsActivity.this, (dp, y, m, day) -> {
                birthIso = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, day);
                showBirth();
            }, d.getYear(), d.getMonthValue() - 1, d.getDayOfMonth());
            dlg.getDatePicker().setMaxDate(System.currentTimeMillis());
            dlg.setButton(DatePickerDialog.BUTTON_NEUTRAL, L.t("Очистити"), (x, w) -> {
                birthIso = null;
                showBirth();
            });
            dlg.show();
        }

        LocalDate parseBirth() {
            try {
                return birthIso != null && !birthIso.isEmpty() ? LocalDate.parse(birthIso.substring(0, 10)) : null;
            } catch (Exception e) {
                return null;
            }
        }

        void showBirth() {
            LocalDate d = parseBirth();
            birth.setText(d != null ? "🎂  " + d.format(BIRTH_UI) : "");
        }

        void scheduleTagCheck() {
            if (tagCheck != null) handler.removeCallbacks(tagCheck);
            String t = tag.getText().toString().trim().toLowerCase(Locale.ROOT);
            String cur = nz(str(me, "link_tag")).toLowerCase(Locale.ROOT);
            if (t.isEmpty()) { tagState = "empty"; showTagStatus(); return; }
            if (t.equals(cur)) { tagState = "same"; showTagStatus(); return; }
            if (t.length() < 2 || !NameRules.validTag(t)) { tagState = "invalid"; showTagStatus(); return; }
            tagState = "checking";
            showTagStatus();
            tagCheck = () -> SettingsRepository.profile("check-tag", r -> {
                if (!t.equals(tag.getText().toString().trim().toLowerCase(Locale.ROOT))) return;
                tagState = EdgeClient.bool(r, "available") ? "ok"
                        : "profanity".equals(EdgeClient.str(r, "reason")) ? "profanity"
                        : "invalid".equals(EdgeClient.str(r, "reason")) ? "invalid" : "taken";
                showTagStatus();
            }, err -> { tagState = "ok"; showTagStatus(); }, "tag", t);
            handler.postDelayed(tagCheck, 450);
        }

        void showTagStatus() {
            tagProgress.setVisibility("checking".equals(tagState) ? View.VISIBLE : View.GONE);
            int color = getColor(R.color.lu_text_hint);
            String text;
            switch (tagState) {
                case "ok": text = L.t("✓ Тег вільний"); color = getColor(R.color.lu_online_text); break;
                case "taken": text = L.t("Цей тег уже зайнятий"); color = getColor(R.color.lu_error); break;
                case "invalid": text = L.t("Латинські літери, цифри, _ . - (від 2 до 32 символів)"); color = getColor(R.color.lu_error); break;
                case "profanity": text = L.t("Без нецензурних слів, будь ласка"); color = getColor(R.color.lu_error); break;
                case "checking": text = L.t("Перевіряємо…"); break;
                case "empty": text = L.t("Без тегу вас знайдуть лише за іменем або поштою"); break;
                default: text = L.t("За тегом вас знайдуть у пошуку");
            }
            tagStatus.setText(text);
            tagStatus.setTextColor(color);
        }

        void save() {
            String f = NameRules.clean(first.getText().toString());
            if (f.isEmpty()) {
                showError(L.t("Вкажіть ім'я"));
                shake(first);
                return;
            }
            if (!NameRules.validName(f, false)
                    || !NameRules.validName(last.getText().toString(), true)) {
                showError(L.t("Ім'я: літери, цифри й знаки _ . ' ! ? ( ) -"));
                shake(first);
                return;
            }
            if ("taken".equals(tagState) || "invalid".equals(tagState) || "profanity".equals(tagState)) {
                showError(L.t("Перевірте тег"));
                shake(v.findViewById(R.id.editTagField));
                return;
            }
            if ("checking".equals(tagState)) return;
            if (avatarProgress.getVisibility() == View.VISIBLE) {
                toast(L.t("Зачекайте, фото ще завантажується"));
                return;
            }
            error.setVisibility(View.GONE);
            busy(true);
            hideKeyboard();
            String t = tag.getText().toString().trim().toLowerCase(Locale.ROOT);
            SettingsRepository.profile("update", r -> SettingsRepository.profile("update-identity", r2 -> {
                busy(false);
                toast(L.t("Профіль збережено"));
                Celebrations.setMyBirthday(SettingsActivity.this, birthIso);
                loadMe();
                pop();
            }, err -> {
                busy(false);
                showError(err);
            }, "linkTag", t.isEmpty() ? null : t, "auraColor", aura), err -> {
                busy(false);
                showError(err);
            }, "firstName", f,
                    "lastName", NameRules.clean(last.getText().toString()),
                    "aboutMe", about.getText().toString().trim(),
                    "birthDate", birthIso != null ? birthIso : "",
                    "avatarUrl", avatarUrl != null ? avatarUrl : "",
                    "bannerUrl", bannerUrl != null ? bannerUrl : "");
        }

        void busy(boolean b) {
            save.setText(b ? "" : L.t("Зберегти"));
            save.setEnabled(!b);
            saveProgress.setVisibility(b ? View.VISIBLE : View.GONE);
        }

        void showError(String e) {
            error.setText(e);
            error.setVisibility(View.VISIBLE);
        }
    }

    // Сповіщення

    private void openNotifications() {
        Page p = newPage(L.t("Сповіщення"));
        LinearLayout c = p.content;
        notifHero = pageHero(c, R.drawable.lu_ic_bell, H_PEACH,
                AppPrefs.notifyEnabled(this) ? L.t("Увімкнено") : L.t("Вимкнено"),
                L.t("Як LinkUp повідомляє про нові повідомлення на цьому телефоні."));
        LinearLayout main = card(c, null);
        List<Row> deps = new ArrayList<>();
        Row master = new Row(main, R.drawable.lu_ic_bell_w, C_ORANGE, L.t("Сповіщення"), L.t("Push про нові повідомлення"));
        master.toggle(AppPrefs.notifyEnabled(this), on -> {
            AppPrefs.put(this, AppPrefs.NOTIFY, on);
            if (notifHero != null) notifHero.setText(on ? L.t("Увімкнено") : L.t("Вимкнено"));
            for (Row r : deps) setEnabledRow(r, on);
        });

        LinearLayout opts = card(c, L.t("Як сповіщати"));
        deps.add(new Row(opts, R.drawable.lu_ic_sound, C_PURPLE, L.t("Звук"), null)
                .toggle(AppPrefs.notifySound(this), on -> AppPrefs.put(this, AppPrefs.NOTIFY_SOUND, on)));
        deps.add(new Row(opts, R.drawable.lu_ic_vibrate, C_TEAL, L.t("Вібрація"), null)
                .toggle(AppPrefs.notifyVibrate(this), on -> AppPrefs.put(this, AppPrefs.NOTIFY_VIBRATE, on)));
        deps.add(new Row(opts, R.drawable.lu_ic_message_text, C_BLUE, L.t("Текст повідомлення"), L.t("Показувати текст у сповіщенні"))
                .toggle(AppPrefs.notifyPreview(this), on -> AppPrefs.put(this, AppPrefs.NOTIFY_PREVIEW, on)));
        Row melody = new Row(opts, R.drawable.lu_ic_music, C_PINK, L.t("Мелодія"), null).value("LinkUp Sound " + AppPrefs.melody(this));
        melody.click(() -> {
            String[] names = new String[9];
            for (int i = 0; i < 9; i++) names[i] = "LinkUp Sound " + (i + 1);
            choice(L.t("Мелодія сповіщень"), L.t("Натисніть, щоб послухати й обрати"), names, AppPrefs.melody(this) - 1, -1, i -> {
                AppPrefs.setMelody(this, i + 1);
                melody.value(names[i]);
                playMelody(i + 1);
            });
        });
        deps.add(melody);
        for (Row r : deps) setEnabledRow(r, AppPrefs.notifyEnabled(this));

        LinearLayout inApp = card(c, L.t("У застосунку"));
        new Row(inApp, R.drawable.lu_ic_chat_bubble, C_BLUE, L.t("Звуки в чаті"), L.t("Тихо: надіслано, нове повідомлення, реакція"))
                .toggle(AppPrefs.uiSounds(this), on -> {
                    AppPrefs.put(this, AppPrefs.UI_SOUNDS, on);
                    if (on) UiSounds.play(this, UiSounds.RECEIVE);
                });
        new Row(inApp, R.drawable.lu_ic_send, C_TEAL, L.t("Скасування надсилання"), L.t("5 секунд, щоб передумати: повідомлення зникне і в співрозмовника"))
                .toggle(AppPrefs.bool(this, ChatActivity.PREF_UNDO_SEND, true),
                        on -> AppPrefs.put(this, ChatActivity.PREF_UNDO_SEND, on));

        new Row(inApp, R.drawable.lu_ic_phone, C_PURPLE, L.t("Голосове біля вуха"), L.t("Піднесіть телефон — звук піде в розмовний динамік"))
                .toggle(AppPrefs.bool(this, EarMode.PREF, true),
                        on -> AppPrefs.put(this, EarMode.PREF, on));

        LinearLayout sys = card(c, L.t("Система"));
        new Row(sys, R.drawable.lu_ic_info, C_ORANGE, L.t("Не приходять сповіщення?"), L.t("Перевірити дозволи, автозапуск і надіслати тестове"))
                .click(() -> PushHealth.check(this, true));
        new Row(sys, R.drawable.lu_ic_info, C_GRAY, L.t("Системні налаштування"), L.t("Канали, екран блокування, «Не турбувати»"))
                .click(() -> {
                    Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                    i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    try { startActivity(i); } catch (Exception e) { toast(L.t("Не вдалося відкрити налаштування")); }
                });
        note(c, L.t("Ці налаштування діють на цьому телефоні. Вимкнути звук окремого чату можна в його профілі."));
        push(p);
    }

    private MediaPlayer melodyPlayer;

    private void playMelody(int n) {
        try {
            if (melodyPlayer != null) melodyPlayer.release();
            melodyPlayer = MediaPlayer.create(this, AppPrefs.melodyRes(this, n));
            if (melodyPlayer != null) {
                melodyPlayer.setOnCompletionListener(MediaPlayer::release);
                melodyPlayer.start();
            }
        } catch (Exception ignored) { }
    }

    private void setEnabledRow(Row r, boolean enabled) {
        r.v.animate().alpha(enabled ? 1f : 0.45f).setDuration(Motion.NORMAL).start();
        r.v.setEnabled(enabled);
        r.sw.setEnabled(enabled);
    }

    // Оформлення

    private static final String STATE_PAGE = "lu_settings_page";
    private static final String STATE_ONLY = "lu_settings_only";
    private static final String STATE_THEMES = "lu_settings_themes";
    /** Тему щойно змінили зі сторінки тем — після перебудови вікна відкрити її знову. */
    private boolean themesReopen;
    private boolean appearanceOpen = false;

    private final ActivityResultLauncher<String> wallpaperLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) importWallpaper(uri);
            });
    private Runnable appearanceRefresh;

    private void openAppearance() { openAppearance(true); }

    // Теми з файлу

    /** Файл обрано: перевіряємо й питаємо, чи застосувати. */
    private void importTheme(Uri uri) {
        ThemePack t;
        try {
            t = ThemePack.read(this, uri);
        } catch (Exception e) {
            toast(L.t("Це не файл теми LinkUp"));
            return;
        }
        String sub = (t.author != null && !t.author.isEmpty() ? L.t("Автор") + ": " + t.author + "\n" : "")
                + (t.dark ? L.t("Темна основа") : L.t("Світла основа"))
                + (t.depth != null ? " · " + L.t("м'який 3D-ефект") : "")
                + "\n\n" + L.t("Щоб застосувати тему, LinkUp перезапуститься.");
        confirm(L.t("Тема «") + L.t(t.name) + L.t("»"), sub, L.t("Застосувати"), false, () -> applyThemePack(t));
    }

    /** Застосувати тему (null — стандартна) і перезапустити застосунок, щоб її підхопили всі вікна. */
    private void applyThemePack(@Nullable ThemePack t) {
        applyThemePack(t, null);
    }

    /**
     * Застосувати тему без перезапуску: знімок екрана → нова тема → вікно перебудовується, і нова тема
     * проступає колом із натиснутого рядка (як зміна світлої / темної). Інші екрани перебудуються,
     * коли до них повернешся.
     */
    private void applyThemePack(@Nullable ThemePack t,
                                @Nullable View from) {
        ThemeSwitch.capture(this, from);
        try {
            ThemeRuntime.setActive(this, t);
            if (t != null) { // імпортовані — у «Мої теми», щоб повернутись до них пізніше
                boolean builtin = false;
                for (ThemePack b : ThemePack.builtIn(this))
                    if (b.id.equals(t.id)) builtin = true;
                if (!builtin) t.saveToLibrary(this);
            }
        } catch (Exception e) {
            toast(L.t("Не вдалося застосувати тему"));
            return;
        }
        themesReopen = true;
        // світла / темна основа теми: AppCompat сам перебудує вікна, якщо режим зміниться
        LuTheme.applyNightMode(this);
        recreateForTheme();
    }

    /** Поділитися файлом поточної теми. */
    private void shareTheme(ThemePack t) {
        try {
            File f = t.writeShareFile(this);
            Uri u = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f);
            Intent s = new Intent(Intent.ACTION_SEND).setType("application/json")
                    .putExtra(Intent.EXTRA_STREAM, u)
                    .putExtra(Intent.EXTRA_TEXT, L.t("Тема LinkUp «") + L.t(t.name) + L.t("»"))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(s, L.t("Поділитися темою")));
        } catch (Exception e) {
            toast(L.t("Не вдалося підготувати файл теми"));
        }
    }

    /** Аватарка співрозмовниці в прев'ю чату: така сама, як у справжньому списку — колір за іменем і літера. */
    /** Тонка рамка картки-прикладу: без неї вона зливається з фоном сторінки. */
    private GradientDrawable previewEdge() {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(24));
        g.setStroke(dp(1), getColor(R.color.lu_card_edge));
        return g;
    }

    private View previewAvatar() {
        String name = L.t("Олена");
        TextView av = new TextView(this);
        av.setBackground(DesignConcept.avatarFill(name));
        av.setText(name.substring(0, 1));
        av.setTextColor(Color.WHITE);
        av.setTextSize(14);
        av.setIncludeFontPadding(false);
        av.setGravity(Gravity.CENTER);
        return av;
    }

    private void openAppearance(boolean animate) {
        appearanceOpen = true;
        Page p = newPage(L.t("Оформлення"));
        LinearLayout c = p.content;

        // ── Живий перегляд ──
        CardView preview = new CardView(this);
        preview.setRadius(dp(24));
        preview.setCardElevation(0); // тінь обрізалась по краях сторінки
        preview.setForeground(previewEdge());
        preview.setCardBackgroundColor(Color.TRANSPARENT);
        FrameLayout pv = new FrameLayout(this);
        View bgLayer = LayoutInflater.from(this).inflate(R.layout.view_lu_background, pv, false);
        pv.addView(bgLayer);
        LinearLayout chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        pv.addView(chat, new FrameLayout.LayoutParams(-1, -2));
        // шапка
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundResource(R.drawable.lu_chat_header_bg);
        head.setPadding(dp(14), dp(10), dp(14), dp(10));
        View av = previewAvatar();
        head.addView(av, new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView pn = new TextView(this);
        pn.setText(L.t("Олена"));
        pn.setTextColor(getColor(R.color.lu_text_primary));
        pn.setTypeface(LuFont.extrabold());
        TextView ps = new TextView(this);
        ps.setText(L.t("у мережі"));
        ps.setTextSize(11.5f);
        ps.setTextColor(getColor(R.color.lu_online_text));
        names.addView(pn);
        names.addView(ps);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.setMarginStart(dp(10));
        head.addView(names, nl);
        chat.addView(head, new LinearLayout.LayoutParams(-1, -2));
        // бульбашки
        LinearLayout bubbles = new LinearLayout(this);
        bubbles.setOrientation(LinearLayout.VERTICAL);
        bubbles.setPadding(dp(12), dp(14), dp(12), dp(8));
        TextView in = previewBubble(L.t("Привіт! Як тобі новий LinkUp? 👋"), false);
        TextView out = previewBubble(L.t("Виглядає неймовірно 🔥"), true);
        bubbles.addView(in);
        bubbles.addView(out);
        chat.addView(bubbles);
        // поле вводу
        LinearLayout input = new LinearLayout(this);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setPadding(dp(10), dp(4), dp(10), dp(12));
        TextView cap = new TextView(this);
        cap.setText(L.message());
        cap.setTextColor(getColor(R.color.lu_text_hint));
        cap.setBackgroundResource(R.drawable.lu_input_capsule);
        cap.setGravity(Gravity.CENTER_VERTICAL);
        cap.setPadding(dp(16), 0, dp(16), 0);
        input.addView(cap, new LinearLayout.LayoutParams(0, dp(40), 1f));
        ImageView send = new ImageView(this);
        send.setImageResource(R.drawable.lu_ic_send);
        send.setBackgroundResource(R.drawable.lu_send_btn);
        send.setPadding(dp(11), dp(10), dp(9), dp(10));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(40), dp(40));
        sl.setMarginStart(dp(8));
        input.addView(send, sl);
        chat.addView(input);
        preview.addView(pv);
        Glass.attach(head, pv,
                new Glass.Style(getColor(R.color.lu_glass_bar), getColor(R.color.lu_header_glass))
                        .blur(18).corners(0, 0, dp(28), dp(28)).edge(getColor(R.color.lu_card_edge), 0), null);
        Glass.attach(cap, pv,
                new Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(14).corners(dp(26)).edge(getColor(R.color.lu_card_edge), 0), null);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.topMargin = dp(6);
        c.addView(preview, plp);
        appearanceRefresh = () -> {
            int sp = AppPrefs.textSize(this);
            in.setTextSize(sp);
            out.setTextSize(sp);
            LuTheme.applyChatBackground(pv);
        };
        appearanceRefresh.run();

        // ── Теми з файлу (.lutheme, як у Telegram) — окрема сторінка: тем може бути багато ──
        ThemePack curPack = ThemeRuntime.picked();
        LinearLayout packsEntry = card(c, null);
        Row themesRow = new Row(packsEntry, R.drawable.lu_ic_palette, C_PURPLE, L.t("Теми"),
                L.t("Готові теми, свої з файлу .lutheme"));
        themesRow.value(curPack == null ? L.t("Стандартна") : L.t(curPack.name));
        themesRow.click(() -> openThemes(true));

        // ── Тема ──
        LinearLayout themeCard = card(c, L.t("Тема"));
        LinearLayout modes = new LinearLayout(this);
        modes.setPadding(dp(8), dp(10), dp(8), dp(10));
        // тема з файлу сама задає світлу / темну основу — перемикач режиму тоді нічого б не змінив
        boolean modeByPack = ThemeRuntime.forcedDark() != null;
        if (!modeByPack) themeCard.addView(modes);
        String[][] modeDefs = {{LuTheme.MODE_LIGHT, L.t("Світла")},
                {LuTheme.MODE_DARK, L.t("Темна")},
                {LuTheme.MODE_SYSTEM, L.t("Як у системі")}};
        String curMode = LuTheme.mode(this);
        List<View> modeCards = new ArrayList<>();
        for (String[] m : modeDefs) {
            View card = modeCard(m[0], m[1], m[0].equals(curMode));
            modeCards.add(card);
            card.setOnClickListener(v -> {
                if (m[0].equals(LuTheme.mode(this))) return;
                pop(v);
                // Якщо вигляд не зміниться («Темна» → «Як у системі» при темній системі тощо), AppCompat
                // вікна не перестворює — тоді просто зберігаємо вибір і перемальовуємо позначку тут.
                boolean sysDark = (Resources.getSystem().getConfiguration().uiMode
                        & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
                boolean willDark = LuTheme.MODE_DARK.equals(m[0])
                        || (LuTheme.MODE_SYSTEM.equals(m[0]) && sysDark);
                if (willDark == LuTheme.isDark(this)) {
                    LuTheme.setMode(this, m[0]);
                    for (int k = 0; k < modeCards.size(); k++) markModeCard(modeCards.get(k), modeDefs[k][0].equals(m[0]));
                    return;
                }
                // AppCompat сам перестворить усі вікна з новою темою; ця сторінка відкриється знову
                // без очікувань: знімок і перемикання — у той самий кадр, що й натискання
                ThemeSwitch.capture(this, v); // нова тема проступить колом із цієї кнопки
                LuTheme.setMode(this, m[0]);
            });
            modes.addView(card, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        boolean glassOk = Glass.supported();
        Row glassRow = new Row(themeCard, R.drawable.lu_ic_glass, C_BLUE, L.t("Матове скло"),
                glassOk ? L.t("Розмиття під шапками, полем вводу й меню") : L.t("Потрібен Android 12 або новіший"))
                .toggle(glassOk && Glass.wanted(this),
                        on -> Glass.setEnabled(this, on));
        if (!glassOk) {
            glassRow.v.setEnabled(false);
            glassRow.sw.setEnabled(false);
            glassRow.v.setAlpha(0.55f);
        }

        // ── Акцентний колір ── (тема з файлу зі своїм акцентом — без палітри: вибір нічого б не змінив)
        boolean accentByPack = ThemeRuntime.accent() != null;
        LinearLayout accCard = accentByPack ? new LinearLayout(this) : card(c, L.t("Акцентний колір"));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(7);
        grid.setPadding(dp(8), dp(10), dp(8), dp(10));
        accCard.addView(grid);
        int curAcc = LuTheme.accentIndex(this);
        for (int i = 0; i < LuTheme.ACCENT_COLORS.length; i++) {
            final int idx = i;
            int col = LuTheme.ACCENT_COLORS[i];
            FrameLayout ring = new FrameLayout(this);
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = dp(42);
            lp.height = dp(42);
            lp.setMargins(dp(2), dp(3), dp(2), dp(3));
            ring.setLayoutParams(lp);
            View dot = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(col);
            dot.setBackground(g);
            dot.setElevation(dp(2));
            ring.addView(dot, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.CENTER));
            if (i == curAcc) {
                ImageView tick = new ImageView(this);
                tick.setImageResource(R.drawable.lu_ic_check);
                tick.setElevation(dp(3));
                tick.setPadding(dp(13), dp(13), dp(13), dp(13));
                ring.addView(tick, new FrameLayout.LayoutParams(-1, -1));
                setSwatchSelected(ring, true);
            }
            ring.setOnClickListener(v -> {
                if (idx == LuTheme.accentIndex(this)) return;
                pop(v);
                LuTheme.setAccent(this, idx);
                v.postDelayed(this::recreate, 180); // інші вікна перестворяться, коли на них повернемось
            });
            grid.addView(ring);
        }

        // ── Текст ──
        LinearLayout text = card(c, L.t("Текст"));
        Row size = new Row(text, R.drawable.lu_ic_text_size, C_BLUE, L.t("Розмір тексту повідомлень"), null).noChevron();
        size.value(AppPrefs.textSize(this) + " pt");
        SeekBar bar = new SeekBar(this);
        bar.setMax(7);
        bar.setProgress(AppPrefs.textSize(this) - 13);
        tintSeek(bar);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(40));
        blp.setMargins(dp(50), 0, dp(14), dp(8));
        text.addView(bar, blp);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) {
                AppPrefs.setTextSize(SettingsActivity.this, 13 + v);
                size.value((13 + v) + " pt");
                appearanceRefresh.run();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });

        // ── Фон чату ──
        LinearLayout chatCard = card(c, L.t("Чат"));
        Row quick = new Row(chatCard, R.drawable.lu_ic_chat_bubble, C_ORANGE, L.t("Швидка реакція"), L.t("Подвійний тап по повідомленню"));
        quick.value(AppPrefs.quickReaction(this));
        quick.click(() -> {
            List<String> all = LuVector.reactions(this);
            String[] opts = all.toArray(new String[0]);
            int sel = all.indexOf(AppPrefs.quickReaction(this));
            emojiChoice(L.t("Швидка реакція"), L.t("Ставиться подвійним тапом по повідомленню"), opts, sel, i -> {
                AppPrefs.setQuickReaction(this, opts[i]);
                quick.value(opts[i]);
            });
        });
        new Row(chatCard, R.drawable.lu_ic_globe, C_TEAL, L.t("Прев'ю посилань"), L.t("Заголовок і картинка сайту під посиланням"))
                .toggle(LinkPreview.enabled(this),
                        on -> AppPrefs.put(this, LinkPreview.PREF, on));

        LinearLayout bgCard = card(c, L.t("Фон чату"));
        LinearLayout tiles = chipRow(bgCard);
        List<View> tileViews = new ArrayList<>();
        List<String> values = new ArrayList<>();
        values.add(LuTheme.BG_AURORA);
        for (String s : LuTheme.SOLID_BGS) values.add(s);
        values.add(LuTheme.BG_CUSTOM);
        Row blurRow = null;
        SeekBar blurBar = new SeekBar(this);
        Runnable[] markTiles = new Runnable[1];
        for (String v : values) {
            View t = bgTile(v);
            tiles.addView(t);
            tileViews.add(t);
            if (LuTheme.BG_CUSTOM.equals(v)) customTile = t;
            t.setOnClickListener(x -> {
                pop(x);
                if (LuTheme.BG_CUSTOM.equals(v)) {
                    // свої шпалери вже є, але зараз обрано інший фон — просто повертаємо їх;
                    // якщо вони вже обрані (або ще немає) — відкриваємо галерею, щоб замінити
                    boolean has = LuTheme.wallpaperFile(this).exists();
                    boolean active = LuTheme.BG_CUSTOM.equals(LuTheme.chatBg(this));
                    if (!has || active) { wallpaperLauncher.launch("image/*"); return; }
                }
                LuTheme.setChatBg(this, v);
                markTiles[0].run();
                appearanceRefresh.run();
            });
        }
        if (concept) { // v3: тло й колір своїх бульбашок для всіх чатів
            Row look = new Row(bgCard, R.drawable.lu_ic_palette, C_PURPLE, L.t("Оформлення чатів"), L.t("тло й колір моїх бульбашок"));
            look.v.setOnClickListener(x -> ChatLookPicker.show(this, appearanceRefresh));
        }
        Row blur = new Row(bgCard, R.drawable.lu_ic_wallpaper, C_PURPLE, L.t("Розмиття шпалер"), null).noChevron();
        blur.value(LuTheme.blur(this) + " px");
        blurBar.setMax(25);
        blurBar.setProgress(LuTheme.blur(this));
        tintSeek(blurBar);
        LinearLayout.LayoutParams bl2 = new LinearLayout.LayoutParams(-1, dp(40));
        bl2.setMargins(dp(50), 0, dp(14), dp(8));
        bgCard.addView(blurBar, bl2);
        blurBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { blur.value(v + " px"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) {
                LuTheme.setBlur(SettingsActivity.this, s.getProgress());
                appearanceRefresh.run();
            }
        });
        markTiles[0] = () -> {
            String cur = LuTheme.chatBg(this);
            for (int i = 0; i < tileViews.size(); i++) setTileSelected(tileViews.get(i), values.get(i).equalsIgnoreCase(cur));
            boolean custom = LuTheme.BG_CUSTOM.equals(cur);
            blur.v.setVisibility(custom ? View.VISIBLE : View.GONE);
            blurBar.setVisibility(custom ? View.VISIBLE : View.GONE);
        };
        markTiles[0].run();
        appearanceTiles = markTiles[0];

        new Row(bgCard, R.drawable.lu_ic_palette, C_PINK, L.t("Візерунок на фоні"), L.t("Дудли, як на десктопі"))
                .toggle(AppPrefs.doodles(this), on -> {
                    AppPrefs.put(this, AppPrefs.DOODLES, on);
                    appearanceRefresh.run();
                    AppPrefs.applyDoodles(findViewById(R.id.settingsRoot));
                });
        new Row(bgCard, R.drawable.lu_ic_celebration, C_PINK, L.t("Святкові ефекти"), L.t("Сніг на Новий рік, конфеті в день народження"))
                .toggle(Celebrations.enabled(this),
                        on -> AppPrefs.put(this, Celebrations.PREF_ENABLED, on));
        LinearLayout chatsCard = card(c, L.t("Чати"));
        new Row(chatsCard, R.drawable.lu_ic_chat_bubble, C_BLUE, L.t("Наступний непрочитаний"),
                L.t("Дочитали чат — потягніть ще вгору, щоб відкрити наступний"))
                .toggle(AppPrefs.bool(this, NextUnread.PREF, true),
                        on -> AppPrefs.put(this, NextUnread.PREF, on));
        AppWidgetManager widgets = getSystemService(AppWidgetManager.class);
        if (widgets != null && widgets.isRequestPinAppWidgetSupported()) {
            new Row(chatsCard, R.drawable.lu_ic_phone_device, C_TEAL, L.t("Віджет на робочий стіл"), L.t("Останні чати й «Мої нотатки» без відкриття LinkUp"))
                    .click(() -> widgets.requestPinAppWidget(new ComponentName(this, ChatsWidget.class), null, null));
        }
        note(c, L.t("Тема й акцент діють у всьому застосунку, фон — у чатах. Налаштування зберігаються на цьому телефоні."));
        p.onReturn = null;
        if (animate) push(p);
        else {
            Page prev = stack.peek();
            host.addView(p.root);
            stack.push(p);
            if (prev != null) prev.root.setVisibility(View.INVISIBLE);
        }
    }

    /** Підпис теми: об'ємна / автор / світла чи темна. */
    private String themeSub(ThemePack t) {
        String base = t.dark ? L.t("Темна основа") : L.t("Світла основа");
        if (t.wallpaper != null) base += " · " + L.t("шпалери");
        if (t.depth != null) return base + " · " + (t.depth.hard() ? L.t("різкі контури") : L.t("м'який 3D-ефект"));
        return t.author != null && !t.author.isEmpty() ? base + " · " + t.author : base;
    }

    /** Мініатюра теми замість значка: її тло, чужа бульбашка й своя (null — стандартна). */
    private void swatch(Row r, @Nullable ThemePack t) {
        DesignConcept.Pal p = t == null
                ? DesignConcept.standard(DesignConcept.wantDark(this))
                : new DesignConcept.Pal(t);
        GradientDrawable page = new GradientDrawable(), in = new GradientDrawable(), out = new GradientDrawable();
        page.setColor(p.bg);
        page.setCornerRadius(dp(8));
        page.setStroke(Math.max(1, dp(1)), DesignConcept.pal(this).line);
        in.setColor(p.bubbleIn);
        in.setCornerRadius(dp(4));
        out.setColor(p.bubbleOut);
        out.setCornerRadius(dp(4));
        LayerDrawable l = new LayerDrawable(new Drawable[]{page, in, out});
        l.setLayerInset(1, dp(5), dp(6), dp(11), dp(17));
        l.setLayerInset(2, dp(9), dp(15), dp(5), dp(6));
        ViewGroup.LayoutParams lp = r.iconBg.getLayoutParams();
        lp.width = lp.height = dp(30);
        r.iconBg.setLayoutParams(lp);
        r.iconBg.setBackground(l);
        r.icon.setVisibility(View.GONE);
    }

    /** Сторінка тем: стандартна, вбудовані, імпорт і поширення файлу .lutheme. */
    private void openThemes(boolean animate) {
        Page p = newPage(L.t("Теми"));
        LinearLayout c = p.content;
        ThemePack heroPack = ThemeRuntime.picked();
        pageHero(c, R.drawable.lu_ic_palette, H_LILAC, heroPack == null ? L.t("Стандартна") : L.t(heroPack.name),
                L.t("Тема змінює кольори й об'єм усього застосунку. Своєю темою можна поділитися файлом."));
        ThemePack activePack = ThemeRuntime.picked();
        List<ThemePack> builtIn = ThemePack.builtIn(this);
        Set<String> builtInIds = new HashSet<>();
        for (ThemePack t : builtIn) builtInIds.add(t.id);
        // активна тема з файлу, імпортована ще до бібліотеки, — теж у «Мої теми»
        if (activePack != null && !builtInIds.contains(activePack.id)) {
            try { activePack.saveToLibrary(this); } catch (Exception ignored) { }
        }

        // ── Вбудовані ──
        LinearLayout packs = card(c, L.t("Вбудовані"));
        Row stdRow = new Row(packs, R.drawable.lu_ic_palette, C_BLUE, L.t("Стандартна"), L.t("Звичайне оформлення LinkUp"))
                .value(activePack == null ? "✓" : null);
        swatch(stdRow, null);
        stdRow.click(() -> { if (activePack != null) applyThemePack(null, stdRow.v); });
        for (ThemePack t : builtIn) {
            boolean on = activePack != null && t.id.equals(activePack.id);
            Row r = new Row(packs, R.drawable.lu_ic_palette, C_PURPLE, L.t(t.name), themeSub(t))
                    .value(on ? "✓" : null);
            swatch(r, t);
            r.click(() -> { if (!on) applyThemePack(t, r.v); });
        }

        // ── Мої теми (імпортовані) ──
        List<ThemePack> mine = new ArrayList<>();
        for (ThemePack t : ThemePack.library(this))
            if (!builtInIds.contains(t.id)) mine.add(t);
        if (!mine.isEmpty()) {
            LinearLayout my = card(c, L.t("Мої теми"));
            for (ThemePack t : mine) {
                boolean on = activePack != null && t.id.equals(activePack.id);
                Row r = new Row(my, R.drawable.lu_ic_palette, C_PINK, t.name, themeSub(t))
                        .value(on ? "✓" : null);
                swatch(r, t);
                r.click(() -> { if (!on) applyThemePack(t, r.v); });
                r.v.setOnLongClickListener(x -> {
                    if (on) { toast(L.t("Спершу оберіть іншу тему")); return true; }
                    confirm(L.t("Видалити тему «") + t.name + L.t("»") + "?", L.t("Її можна буде знову імпортувати з файлу."),
                            L.t("Видалити"), true, () -> {
                                ThemePack.deleteFromLibrary(this, t.id);
                                r.v.animate().alpha(0f).setDuration(180).withEndAction(() -> r.v.setVisibility(View.GONE)).start();
                                toast(L.t("Тему видалено"));
                            });
                    return true;
                });
            }
        }

        // ── Файл ──
        LinearLayout file = card(c, L.t("Файл"));
        new Row(file, R.drawable.lu_ic_download, C_GREEN, L.t("Імпортувати тему з файлу"), L.t("Файл .lutheme — з чату, пошти чи завантажень"))
                .click(() -> themeFileLauncher.launch("*/*"));
        if (activePack != null) {
            new Row(file, R.drawable.lu_ic_share, C_TEAL, L.t("Поділитися темою"), L.t("Надіслати файл поточної теми"))
                    .click(() -> shareTheme(activePack));
        }
        if (!mine.isEmpty()) note(c, L.t("Утримуйте свою тему, щоб видалити її з телефона."));
        note(c, L.t("Тему можна створити самому: це текстовий файл .lutheme з кольорами й параметрами об'єму."));
        if (animate) push(p);
        else {
            Page prev = stack.peek();
            host.addView(p.root);
            stack.push(p);
            if (prev != null) prev.root.setVisibility(View.INVISIBLE);
        }
    }

    private Runnable appearanceTiles;
    /** Плитка «свої шпалери» — після вибору нового фото показує його одразу, без перевідкриття сторінки. */
    private View customTile;

    private void refreshCustomTile() {
        if (!(customTile instanceof FrameLayout)) return;
        FrameLayout f = (FrameLayout) customTile;
        View fresh = bgTile(LuTheme.BG_CUSTOM);
        if (!(fresh instanceof FrameLayout)) return;
        List<View> kids = new ArrayList<>();
        FrameLayout ff = (FrameLayout) fresh;
        while (ff.getChildCount() > 0) { View k = ff.getChildAt(0); ff.removeViewAt(0); kids.add(k); }
        f.removeAllViews();
        for (View k : kids) f.addView(k);
    }

    private void importWallpaper(Uri uri) {
        new Thread(() -> {
            boolean ok = false;
            try (InputStream inS = getContentResolver().openInputStream(uri)) {
                Bitmap b = Perf.decode(this, uri, 1600);
                if (b != null) {
                    int max = 1600;
                    float k = Math.min(1f, (float) max / Math.max(b.getWidth(), b.getHeight()));
                    if (k < 1f) b = Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
                    try (FileOutputStream fo = new FileOutputStream(LuTheme.wallpaperFile(this))) {
                        b.compress(Bitmap.CompressFormat.JPEG, 88, fo);
                        ok = true;
                    }
                }
            } catch (Exception ignored) { }
            final boolean done = ok;
            runOnUiThread(() -> {
                if (!done) { toast(L.t("Не вдалося відкрити зображення")); return; }
                LuTheme.setChatBg(this, LuTheme.BG_CUSTOM);
                refreshCustomTile();
                if (appearanceTiles != null) appearanceTiles.run();
                if (appearanceRefresh != null) appearanceRefresh.run();
                toast(L.t("Шпалери встановлено"));
            });
        }).start();
    }

    private void tintSeek(SeekBar bar) {
        bar.setProgressTintList(ColorStateList.valueOf(C_ACCENT));
        bar.setThumbTintList(ColorStateList.valueOf(C_ACCENT));
        bar.setProgressBackgroundTintList(ColorStateList.valueOf(0xB3808080));
    }

    /** Картка режиму теми з мініатюрою (як gs-mode-card на десктопі). */
    /** Позначити / зняти позначку з картки теми без перестворення сторінки. */
    private void markModeCard(View card, boolean selected) {
        if (!(card instanceof LinearLayout)) return;
        LinearLayout box = (LinearLayout) card;
        if (box.getBackground() instanceof GradientDrawable) {
            GradientDrawable bgd = (GradientDrawable) box.getBackground();
            bgd.setColor(selected ? (C_ACCENT & 0x00FFFFFF) | 0x1A000000 : Color.TRANSPARENT);
            bgd.setStroke(dp(2), selected ? C_ACCENT : Color.TRANSPARENT);
        }
        View last = box.getChildCount() > 0 ? box.getChildAt(box.getChildCount() - 1) : null;
        if (last instanceof TextView) ((TextView) last).setTextColor(getColor(selected ? R.color.lu_text_primary : R.color.lu_text_secondary));
    }

    private View modeCard(String mode, String label, boolean selected) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(dp(6), dp(6), dp(6), dp(8));
        GradientDrawable bgd = new GradientDrawable();
        bgd.setCornerRadius(dp(16));
        bgd.setColor(selected ? (C_ACCENT & 0x00FFFFFF) | 0x1A000000 : Color.TRANSPARENT);
        bgd.setStroke(dp(2), selected ? C_ACCENT : Color.TRANSPARENT);
        box.setBackground(bgd);

        FrameLayout thumb = new FrameLayout(this);
        GradientDrawable tg;
        if ("dark".equals(mode)) tg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF1E2233, 0xFF2B2F45});
        else if ("light".equals(mode)) tg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFFFFFF, 0xFFE9EDF7});
        else tg = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFF3F5FB, 0xFFF3F5FB, 0xFF23273A, 0xFF23273A});
        tg.setCornerRadius(dp(11));
        tg.setStroke(dp(1), 0x40808080);
        thumb.setBackground(tg);
        boolean dark = "dark".equals(mode);
        LinearLayout lines = new LinearLayout(this);
        lines.setOrientation(LinearLayout.VERTICAL);
        lines.setPadding(dp(8), dp(8), dp(8), dp(8));
        for (int i = 0; i < 2; i++) {
            View bar = new View(this);
            GradientDrawable b = new GradientDrawable();
            b.setCornerRadius(dp(3));
            b.setColor(dark ? 0x29FFFFFF : 0x1A000000);
            bar.setBackground(b);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(i == 0 ? dp(34) : dp(24), dp(6));
            l.bottomMargin = dp(5);
            lines.addView(bar, l);
        }
        View bubble = new View(this);
        GradientDrawable bb = new GradientDrawable();
        bb.setCornerRadii(new float[]{dp(6), dp(6), dp(6), dp(6), dp(1), dp(1), dp(6), dp(6)});
        bb.setColor(C_ACCENT);
        bubble.setBackground(bb);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(dp(30), dp(10));
        bl.gravity = Gravity.END;
        bl.topMargin = dp(4);
        lines.addView(bubble, bl);
        thumb.addView(lines, new FrameLayout.LayoutParams(-1, -1));
        box.addView(thumb, new LinearLayout.LayoutParams(-1, dp(70)));

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(12.5f);
        t.setTypeface(LuFont.bold());
        t.setTextColor(getColor(selected ? R.color.lu_text_primary : R.color.lu_text_secondary));
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, -2);
        tl.topMargin = dp(6);
        box.addView(t, tl);
        LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(0, -2, 1f);
        outer.setMargins(dp(4), 0, dp(4), 0);
        box.setLayoutParams(outer);
        return box;
    }

    /** Плитка фону чату: аврора (градієнт), колір або «власні шпалери». */
    private View bgTile(String v) {
        FrameLayout f = new FrameLayout(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(58), dp(78));
        lp.setMarginEnd(dp(8));
        f.setLayoutParams(lp);
        f.setPadding(dp(3), dp(3), dp(3), dp(3));
        CardView inner = new CardView(this);
        inner.setRadius(dp(12));
        inner.setCardElevation(0);
        f.addView(inner, new FrameLayout.LayoutParams(-1, -1));
        if (LuTheme.BG_AURORA.equals(v)) {
            View g = new View(this);
            g.setBackgroundResource(R.drawable.lu_bg_app);
            inner.addView(g, new FrameLayout.LayoutParams(-1, -1));
            View d = new View(this);
            d.setBackgroundResource(R.drawable.lu_doodles_tiled);
            // зменшений візерунок: у натуральну величину в плитку влазив лише шматок одного малюнка
            d.setPivotX(0);
            d.setPivotY(0);
            d.setScaleX(0.4f);
            d.setScaleY(0.4f);
            inner.addView(d, new FrameLayout.LayoutParams(dp(135), dp(185)));
        } else if (LuTheme.BG_CUSTOM.equals(v)) {
            inner.setCardBackgroundColor(getColor(R.color.lu_k_0a));
            ImageView img = new ImageView(this);
            File wf = LuTheme.wallpaperFile(this);
            if (wf.exists()) {
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Glide.with(this).load(wf).skipMemoryCache(true)
                        .diskCacheStrategy(DiskCacheStrategy.NONE).into(img);
                inner.addView(img, new FrameLayout.LayoutParams(-1, -1));
                img = null;
                // значок «змінити»: плитка показує ваше фото, але її можна натиснути, щоб обрати інше
                ImageView badge = new ImageView(this);
                badge.setImageResource(R.drawable.lu_ic_plus);
                badge.setColorFilter(Color.WHITE);
                badge.setPadding(dp(4), dp(4), dp(4), dp(4));
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(C_ACCENT);
                bg.setStroke(Math.max(1, Math.round(1.5f * getResources().getDisplayMetrics().density)), Color.WHITE);
                badge.setBackground(bg);
                FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.END | Gravity.BOTTOM);
                bp.setMargins(0, 0, dp(4), dp(4));
                f.addView(badge, bp);
            } else {
                img.setImageResource(R.drawable.lu_ic_plus);
                img.setColorFilter(getColor(R.color.lu_text_hint));
                img.setPadding(dp(16), dp(24), dp(16), dp(24));
            }
            if (img != null) inner.addView(img, new FrameLayout.LayoutParams(-1, -1));
        } else {
            inner.setCardBackgroundColor(Color.parseColor(v));
        }
        return f;
    }

    private void setTileSelected(View tile, boolean sel) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(15));
        g.setColor(Color.TRANSPARENT);
        g.setStroke(dp(2), sel ? C_ACCENT : Color.TRANSPARENT);
        tile.setBackground(g);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean(STATE_PAGE, appearanceOpen && (stack.size() > 1 || onlyPage));
        boolean onThemes = themesReopen;
        for (Page pg : stack) if (L.t("Теми").contentEquals(pg.title.getText())) onThemes = true;
        out.putBoolean(STATE_THEMES, onThemes && appearanceOpen);
        out.putBoolean(STATE_ONLY, onlyPage);
    }

    private TextView previewBubble(String text, boolean mine) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(mine ? Color.WHITE : getColor(R.color.lu_text_primary));
        t.setBackgroundResource(mine ? R.drawable.lu_bubble_me : R.drawable.lu_bubble_other);
        t.setPadding(dp(14), dp(8), dp(14), dp(9));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = mine ? Gravity.END : Gravity.START;
        lp.topMargin = mine ? dp(8) : 0;
        if (mine) lp.setMarginStart(dp(60)); else lp.setMarginEnd(dp(60));
        t.setLayoutParams(lp);
        return t;
    }

    // Мова

    private void openLanguage() { openLanguage(true); }

    /** Список мов із прапорами (як на десктопі) і живим переглядом обраною мовою до застосування. */
    private void openLanguage(boolean animate) {
        Page p = newPage(L.t("Мова"));
        LinearLayout c = p.content;
        pageHero(c, R.drawable.lu_ic_globe, H_MINT, L.name(),
                L.t("Мова меню й кнопок на цьому телефоні. Повідомлення співрозмовників не перекладаються."));
        final int current = L.index();
        final int[] sel = {current};

        // ── Живий перегляд ──
        TextView caption = new TextView(this, null, 0, R.style.LuText_Section);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
        clp.setMargins(dp(18), dp(14), 0, dp(8));
        c.addView(caption, clp);
        CardView preview = new CardView(this);
        preview.setRadius(dp(24));
        preview.setCardElevation(0); // тінь обрізалась по краях сторінки
        preview.setForeground(previewEdge());
        preview.setCardBackgroundColor(Color.TRANSPARENT);
        FrameLayout pv = new FrameLayout(this);
        pv.addView(LayoutInflater.from(this).inflate(R.layout.view_lu_background, pv, false));
        LinearLayout chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        pv.addView(chat, new FrameLayout.LayoutParams(-1, -2));
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setBackgroundResource(R.drawable.lu_chat_header_bg);
        head.setPadding(dp(14), dp(10), dp(14), dp(10));
        View av = previewAvatar();
        head.addView(av, new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView pn = new TextView(this);
        pn.setTextColor(getColor(R.color.lu_text_primary));
        pn.setTypeface(LuFont.extrabold());
        TextView ps = new TextView(this);
        ps.setTextSize(11.5f);
        ps.setTextColor(getColor(R.color.lu_online_text));
        names.addView(pn);
        names.addView(ps);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.setMarginStart(dp(10));
        head.addView(names, nl);
        chat.addView(head, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout bubbles = new LinearLayout(this);
        bubbles.setOrientation(LinearLayout.VERTICAL);
        bubbles.setPadding(dp(12), dp(14), dp(12), dp(8));
        TextView in = previewBubble("", false);
        TextView out = previewBubble("", true);
        in.setTextSize(AppPrefs.textSize(this));
        out.setTextSize(AppPrefs.textSize(this));
        bubbles.addView(in);
        bubbles.addView(out);
        chat.addView(bubbles);
        LinearLayout input = new LinearLayout(this);
        input.setGravity(Gravity.CENTER_VERTICAL);
        input.setPadding(dp(10), dp(4), dp(10), dp(12));
        TextView cap = new TextView(this);
        cap.setTextColor(getColor(R.color.lu_text_hint));
        cap.setBackgroundResource(R.drawable.lu_input_capsule);
        cap.setGravity(Gravity.CENTER_VERTICAL);
        cap.setPadding(dp(16), 0, dp(16), 0);
        input.addView(cap, new LinearLayout.LayoutParams(0, dp(40), 1f));
        ImageView send = new ImageView(this);
        send.setImageResource(R.drawable.lu_ic_send);
        send.setBackgroundResource(R.drawable.lu_send_btn);
        send.setPadding(dp(11), dp(10), dp(9), dp(10));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(dp(40), dp(40));
        sl.setMarginStart(dp(8));
        input.addView(send, sl);
        chat.addView(input);
        preview.addView(pv);
        c.addView(preview, new LinearLayout.LayoutParams(-1, -2));
        LuTheme.applyChatBackground(pv);

        // ── Список мов ──
        LinearLayout list = card(c, L.t("Мова інтерфейсу"));
        Row[] rows = new Row[L.CODES.length];

        // ── Кнопка застосування (з'являється, коли обрано іншу мову) ──
        FrameLayout applyBox = new FrameLayout(this);
        TextView apply = new TextView(this);
        apply.setGravity(Gravity.CENTER);
        apply.setTextSize(15.5f);
        apply.setTypeface(LuFont.bold());
        apply.setTextColor(Color.WHITE);
        apply.setBackgroundResource(R.drawable.lu_btn_cta);
        applyBox.addView(apply, new FrameLayout.LayoutParams(-1, -1));
        TextView restartNote = new TextView(this);
        restartNote.setTextSize(12.5f);
        restartNote.setGravity(Gravity.CENTER);
        restartNote.setTextColor(getColor(R.color.lu_text_hint));

        Runnable refresh = () -> {
            String code = L.CODES[sel[0]];
            caption.setText(L.peek(code, "Перегляд"));
            pn.setText(L.peek(code, "Олена"));
            ps.setText(L.peek(code, "у мережі"));
            in.setText(L.peek(code, "Привіт! Як тобі новий LinkUp? 👋"));
            out.setText(L.peek(code, "Виглядає неймовірно 🔥"));
            cap.setText(L.message(code));
            apply.setText(L.peek(code, "Застосувати") + " · " + L.NAMES[sel[0]]);
            restartNote.setText(L.peek(code, "LinkUp перезапуститься, щоб змінити мову."));
            boolean changed = sel[0] != current;
            for (int i = 0; i < rows.length; i++) {
                rows[i].value.setVisibility(i == sel[0] ? View.VISIBLE : View.GONE);
                rows[i].v.setBackgroundColor(i == sel[0] ? (C_ACCENT & 0x00FFFFFF) | 0x14000000 : Color.TRANSPARENT);
            }
            View bar = (View) applyBox.getParent();
            if (bar != null && changed != (bar.getVisibility() == View.VISIBLE && bar.getTag() == null)) {
                View sp = ((LinearLayout) p.content).getChildAt(((LinearLayout) p.content).getChildCount() - 1);
                bar.animate().cancel();
                if (changed) {
                    bar.setTag(null);
                    bar.setVisibility(View.VISIBLE);
                    sp.setVisibility(View.VISIBLE);
                    bar.setAlpha(0f);
                    bar.setTranslationY(dp(40));
                    bar.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL)
                            .setInterpolator(Motion.DECEL).start();
                } else {
                    bar.setTag("hiding");
                    bar.animate().alpha(0f).translationY(dp(40)).setDuration(Motion.FAST)
                            .setInterpolator(Motion.ACCEL).withEndAction(() -> {
                                if ("hiding".equals(bar.getTag())) { bar.setVisibility(View.GONE); sp.setVisibility(View.GONE); bar.setTag(null); }
                            }).start();
                }
            }
        };

        final int[] ukTaps = {0}; // пасхалка: десять натискань на українську поспіль
        for (int i = 0; i < L.CODES.length; i++) {
            final int idx = i;
            Row r = new Row(list, R.drawable.lu_ic_globe, C_ACCENT, L.NAMES[i], L.REGIONS[i]).noChevron();
            r.icon.setVisibility(View.GONE);
            r.iconBg.setBackground(null);
            r.iconBg.addView(flagView(i), new FrameLayout.LayoutParams(dp(30), dp(21), Gravity.CENTER));
            r.value("✓");
            r.value.setTextColor(C_ACCENT);
            r.value.setTextSize(18f);
            r.value.setTypeface(LuFont.bold());
            r.click(() -> {
                ukTaps[0] = "uk".equals(L.CODES[idx]) ? ukTaps[0] + 1 : 0;
                if (ukTaps[0] == 10) {
                    ukTaps[0] = 0;
                    toast("ДА Я УВІМКНУВ ТВІЙ УКРАЇНСКИЙ");
                }
                if (sel[0] == idx) return;
                sel[0] = idx;
                refresh.run();
                preview.animate().cancel();
                preview.setScaleX(0.98f);
                preview.setScaleY(0.98f);
                preview.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(EASE).start();
            });
            rows[i] = r;
        }

        // плаваюча панель унизу сторінки: кнопка + підпис, над смужкою жестів; список під нею не ховається
        LinearLayout floatBar = new LinearLayout(this);
        floatBar.setOrientation(LinearLayout.VERTICAL);
        floatBar.setClipToPadding(false);
        floatBar.setPadding(dp(16), dp(10), dp(16), dp(12) + bars.bottom); // панелі вкладок на вкладених сторінках немає
        int fbBg = concept ? DesignConcept.groupedBg(this) : getColor(R.color.lu_bg_solid);
        floatBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{fbBg, fbBg, fbBg & 0x00FFFFFF}));
        applyBox.setElevation(dp(8));
        floatBar.addView(applyBox, new LinearLayout.LayoutParams(-1, dp(56)));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.topMargin = dp(8);
        floatBar.addView(restartNote, rlp);
        ((FrameLayout) p.root).addView(floatBar, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        floatBar.setVisibility(View.GONE);
        final View spacer = new View(this); // місце під панеллю, щоб останню мову було видно
        c.addView(spacer, new LinearLayout.LayoutParams(-1, dp(110)));
        spacer.setVisibility(View.GONE);
        apply.setOnClickListener(v -> {
            apply.setEnabled(false);
            apply.animate().alpha(0.6f).setDuration(120).start();
            v.postDelayed(() -> L.apply(this, L.CODES[sel[0]],
                    MainActivity.class, SettingsActivity.class), 140);
        });
        refresh.run();

        if (animate) push(p);
        else {
            Page prev = stack.peek();
            host.addView(p.root);
            stack.push(p);
            if (prev != null) prev.root.setVisibility(View.INVISIBLE);
        }
    }

    /** Прапор зі смуг із заокругленими кутами. */
    private View flagView(int i) {
        // Складні прапори (Велика Британія, Португалія) — векторні, решта — зі смуг
        String code = i >= 0 && i < L.CODES.length ? L.CODES[i] : "";
        int vec = "en".equals(code) ? R.drawable.lu_flag_gb : "pt".equals(code) ? R.drawable.lu_flag_pt : 0;
        if (vec != 0) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(vec);
            iv.setScaleType(ImageView.ScaleType.FIT_XY);
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(dp(5));
            shape.setColor(Color.TRANSPARENT);
            iv.setBackground(shape);
            iv.setClipToOutline(true);
            iv.setElevation(dp(1));
            FrameLayout wrap = new FrameLayout(this);
            wrap.addView(iv, new FrameLayout.LayoutParams(-1, -1));
            View border = new View(this);
            GradientDrawable b = new GradientDrawable();
            b.setCornerRadius(dp(5));
            b.setStroke(Math.max(1, dp(1) / 2 + 1), 0x22000000);
            border.setBackground(b);
            wrap.addView(border, new FrameLayout.LayoutParams(-1, -1));
            return wrap;
        }
        LinearLayout f = new LinearLayout(this);
        boolean horizontal = L.FLAG_HORIZONTAL[i];
        f.setOrientation(horizontal ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(5));
        shape.setColor(Color.TRANSPARENT);
        f.setBackground(shape);
        f.setClipToOutline(true);
        f.setElevation(dp(1));
        int[] cols = L.FLAG_COLORS[i];
        for (int k = 0; k < cols.length; k++) {
            View s = new View(this);
            s.setBackgroundColor(cols[k]);
            f.addView(s, horizontal ? new LinearLayout.LayoutParams(-1, 0, L.FLAG_WEIGHTS[i][k])
                    : new LinearLayout.LayoutParams(0, -1, L.FLAG_WEIGHTS[i][k]));
        }
        FrameLayout wrap = new FrameLayout(this);
        wrap.addView(f, new FrameLayout.LayoutParams(-1, -1));
        View border = new View(this);
        GradientDrawable b = new GradientDrawable();
        b.setCornerRadius(dp(5));
        b.setStroke(Math.max(1, dp(1) / 2 + 1), 0x22000000);
        border.setBackground(b);
        wrap.addView(border, new FrameLayout.LayoutParams(-1, -1));
        return wrap;
    }

    // Конфіденційність і безпека

    private void loadSecurity() {
        SettingsRepository.cachedProfile("security-status", r -> {
            security = r;
            bindSecurityRows();
        }, err -> { });
        SettingsRepository.cached(EdgeClient.FN_AUTH, "sessions", r -> {
            sessionsCount = EdgeClient.arr(r, "sessions").size();
            bindSecurityRows();
        }, err -> { });
        SettingsRepository.cached(EdgeClient.FN_CHAT, "blocked-list", r -> {
            blockedCount = EdgeClient.arr(r, "users").size();
            bindSecurityRows();
        }, err -> { });
    }

    private JsonObject sec(String key) {
        return security != null ? EdgeClient.obj(security, key) : null;
    }

    private void bindSecurityRows() {
        JsonObject tf = sec("twoFactor"), al = sec("appLock");
        if (al != null) AppLock.setEnabled(this, EdgeClient.bool(al, "enabled"));
        if (secHero != null) secHero.setText(AppLock.enabled(this) ? L.t("Код-пароль увімкнено") : L.t("Код-пароль вимкнено"));
        if (rowTwoFactor != null) {
            boolean on = tf != null && EdgeClient.bool(tf, "enabled");
            rowTwoFactor.value(security == null ? "…" : on ? L.t("Увімкнено") : L.t("Вимкнено"));
            String reset = tf != null ? str(tf, "resetAt") : null;
            rowTwoFactor.setSub(reset != null ? L.t("⚠ Заплановано скидання пароля") : L.t("Другий крок входу після коду з пошти"));
        }
        if (rowAppLock != null) {
            boolean on = al != null && EdgeClient.bool(al, "enabled");
            rowAppLock.value(security == null ? "…" : on ? L.t("Увімкнено") : L.t("Вимкнено"));
        }
        bindBioRow();
        if (rowLastSeen != null) rowLastSeen.value(security == null ? "…" : lastSeenLabel(str(security, "lastSeenPrivacy")));
        if (rowPrivCalls != null) rowPrivCalls.value(security == null ? "…" : lastSeenLabel(priv("calls")));
        if (rowPrivEmail != null) rowPrivEmail.value(security == null ? "…" : lastSeenLabel(priv("email")));
        if (rowPrivInvites != null) rowPrivInvites.value(security == null ? "…" : lastSeenLabel(priv("invites")));
        if (rowPrivMessages != null) rowPrivMessages.value(security == null ? "…" : lastSeenLabel(priv("messages")));
        if (rowPrivReads != null) rowPrivReads.value(security == null ? "…" : lastSeenLabel(priv("readReceipts")));
        if (rowSessions != null) rowSessions.value(sessionsCount < 0 ? "…" : String.valueOf(sessionsCount));
        if (rowBlocked != null) rowBlocked.value(blockedCount < 0 ? "…" : String.valueOf(blockedCount));
    }

    /** Значення приватності з security-status (або типове, якщо сервер ще старий). */
    private String priv(String key) {
        JsonObject pv = sec("privacy");
        String v = pv != null ? str(pv, key) : null;
        if (v != null) return v;
        return "email".equals(key) ? "contacts" : "everybody";
    }

    private void onPrivacy(String key, String title, String desc, String[] keys) {
        if (security == null) { loadSecurity(); return; }
        String cur = priv(key);
        String[] labels = new String[keys.length];
        int sel = 0;
        for (int i = 0; i < keys.length; i++) {
            labels[i] = lastSeenLabel(keys[i]);
            if (keys[i].equals(cur)) sel = i;
        }
        choice(title, desc, labels, sel, -1, i -> SettingsRepository.profile("set-privacy", r -> {
            JsonObject pv = sec("privacy");
            if (pv == null && security != null) { pv = new JsonObject(); security.add("privacy", pv); }
            if (pv != null) pv.addProperty(key, keys[i]);
            bindSecurityRows();
        }, this::toast, key, keys[i]));
    }

    private static String lastSeenLabel(String v) {
        if ("contacts".equals(v)) return L.t("Мої контакти");
        if ("nobody".equals(v)) return L.t("Ніхто");
        return L.t("Усі");
    }

    private void openSecurity() {
        Page p = newPage(L.t("Безпека"));
        LinearLayout c = p.content;
        secHero = pageHero(c, R.drawable.lu_ic_shield, H_LILAC,
                AppLock.enabled(this) ? L.t("Код-пароль увімкнено") : L.t("Код-пароль вимкнено"),
                L.t("Як захищений вхід у LinkUp і хто може вас бачити, писати й дзвонити."));
        LinearLayout login = card(c, L.t("Вхід"));
        rowTwoFactor = new Row(login, R.drawable.lu_ic_key, C_ACCENT, L.t("Хмарний пароль"), L.t("Другий крок входу після коду з пошти"))
                .click(this::onTwoFactor);
        rowAppLock = new Row(login, R.drawable.lu_ic_lock, C_PURPLE, L.t("Код-пароль"), L.t("PIN під час відкриття LinkUp"))
                .click(this::onAppLock);
        rowBio = new Row(login, R.drawable.lu_ic_fingerprint, C_TEAL, L.t("Відбиток пальця / обличчя"), null);
        bindBioRow();

        LinearLayout priv = card(c, L.t("Конфіденційність"));
        rowLastSeen = new Row(priv, R.drawable.lu_ic_eye, C_TEAL, L.t("Останній візит і «у мережі»"), null)
                .click(this::onLastSeen);
        rowPrivCalls = new Row(priv, R.drawable.lu_ic_phone, C_GREEN, L.t("Хто може дзвонити"), null)
                .click(() -> onPrivacy("calls", L.t("Хто може вам дзвонити"),
                        L.t("Якщо обрати «Ніхто», дзвінки до вас не проходитимуть, а кнопок дзвінка у вашому профілі не буде."),
                        new String[]{"everybody", "nobody"}));
        rowPrivEmail = new Row(priv, R.drawable.lu_ic_mail, C_BLUE, L.t("Хто бачить мою пошту"), null)
                .click(() -> onPrivacy("email", L.t("Хто бачить вашу пошту"),
                        L.t("Контакти — люди, з якими у вас уже є особистий чат. Знайти вас за точною адресою пошти можна завжди."),
                        new String[]{"everybody", "contacts", "nobody"}));
        rowPrivInvites = new Row(priv, R.drawable.lu_ic_group, C_PURPLE, L.t("Хто може додавати в групи"), null)
                .click(() -> onPrivacy("invites", L.t("Хто може додавати вас у групи й канали"),
                        L.t("Інші не зможуть додати вас без вашого відома — ви приєднаєтесь самі, якщо захочете."),
                        new String[]{"everybody", "contacts", "nobody"}));
        rowPrivMessages = new Row(priv, R.drawable.lu_ic_chat_bubble, C_ORANGE, L.t("Хто може писати мені"), null)
                .click(() -> onPrivacy("messages", L.t("Хто може починати з вами чат"),
                        L.t("«Мої контакти» — нові чати з вами зможуть почати лише ті, з ким ви вже листувались."),
                        new String[]{"everybody", "contacts"}));
        rowPrivReads = new Row(priv, R.drawable.lu_ic_eye, C_TEAL, L.t("Звіти про прочитання"), null)
                .click(() -> onPrivacy("readReceipts", L.t("Хто бачить, що ви прочитали"),
                        L.t("«Ніхто» — в особистих чатах співрозмовники не побачать синіх галочок від вас, а ви — від них. У групах нічого не змінюється."),
                        new String[]{"everybody", "nobody"}));
        // кольорові іконки — білим силуетом, як і решта рядків

        LinearLayout dev = card(c, L.t("Пристрої та люди"));
        rowSessions = new Row(dev, R.drawable.lu_ic_devices, C_BLUE, L.t("Активні сеанси"), null).click(this::openSessions);
        rowBlocked = new Row(dev, R.drawable.lu_ic_block, C_RED, L.t("Заблоковані"), null).click(this::openBlocked);
        note(c, L.t("Ті самі налаштування, що й на комп'ютері: змінене тут одразу діє на всіх ваших пристроях."));
        bindSecurityRows();
        p.onReturn = this::loadSecurity;
        push(p);
    }

    private void onTwoFactor() {
        JsonObject tf = sec("twoFactor");
        if (security == null) { loadSecurity(); return; }
        boolean on = tf != null && EdgeClient.bool(tf, "enabled");
        if (!on) {
            form(L.t("Увімкнути хмарний пароль"), L.t("Після коду з пошти LinkUp попросить і цей пароль. Тож навіть із доступом до вашої пошти чужа людина не увійде."),
                    new String[]{L.t("Новий пароль"), L.t("Повторіть пароль"), L.t("Підказка (необов'язково)")},
                    new int[]{PASS, PASS, InputType.TYPE_CLASS_TEXT}, L.t("Увімкнути"), false, (v, s) -> {
                        if (v[0].length() < 6) { s.error(L.t("Пароль має бути щонайменше 6 символів")); return; }
                        if (!v[0].equals(v[1])) { s.error(L.t("Паролі не збігаються")); return; }
                        s.busy(true);
                        SettingsRepository.profile("2fa-enable", r -> done(s, L.t("Хмарний пароль увімкнено")), s::fail,
                                "password", v[0], "hint", v[2].isEmpty() ? null : v[2]);
                    });
            return;
        }
        String hint = str(tf, "hint");
        boolean resetPlanned = str(tf, "resetAt") != null;
        List<String> opts = new ArrayList<>();
        opts.add(L.t("Змінити пароль"));
        if (resetPlanned) opts.add(L.t("Скасувати скидання пароля"));
        opts.add(L.t("Вимкнути"));
        choice(L.t("Хмарний пароль"), hint != null && !hint.isEmpty() ? L.t("Підказка: ") + hint : L.t("Увімкнено"),
                opts.toArray(new String[0]), -1, opts.size() - 1, i -> {
                    if (i == 0) {
                        form(L.t("Новий хмарний пароль"), null,
                                new String[]{L.t("Поточний пароль"), L.t("Новий пароль"), L.t("Повторіть новий"), L.t("Підказка (необов'язково)")},
                                new int[]{PASS, PASS, PASS, InputType.TYPE_CLASS_TEXT}, L.t("Змінити"), false, (v, s) -> {
                                    if (v[1].length() < 6) { s.error(L.t("Пароль має бути щонайменше 6 символів")); return; }
                                    if (!v[1].equals(v[2])) { s.error(L.t("Паролі не збігаються")); return; }
                                    s.busy(true);
                                    SettingsRepository.profile("2fa-change", r -> done(s, L.t("Пароль змінено")), s::fail,
                                            "currentPassword", v[0], "newPassword", v[1], "hint", v[3].isEmpty() ? null : v[3]);
                                });
                    } else if (resetPlanned && i == 1) {
                        SettingsRepository.profile("2fa-cancel-reset", r -> { toast(L.t("Скидання скасовано")); loadSecurity(); }, this::toast);
                    } else {
                        form(L.t("Вимкнути хмарний пароль"), L.t("Вхід знову буде лише за кодом із пошти."),
                                new String[]{L.t("Поточний пароль")}, new int[]{PASS}, L.t("Вимкнути"), true, (v, s) -> {
                                    s.busy(true);
                                    SettingsRepository.profile("2fa-disable", r -> done(s, L.t("Хмарний пароль вимкнено")), s::fail,
                                            "currentPassword", v[0]);
                                });
                    }
                });
    }

    /**
     * «Відбиток / обличчя» — під код-паролем, лише коли він увімкнений.
     * Немає доданого відбитка — рядок веде в налаштування телефону.
     */
    private void bindBioRow() {
        if (rowBio == null) return;
        boolean lock = AppLock.enabled(this);
        boolean hw = PinLockActivity.bioHardware(this);
        boolean ready = PinLockActivity.bioAvailable(this);
        boolean show = lock && hw;
        rowBio.v.setVisibility(show ? View.VISIBLE : View.GONE);
        ViewGroup card = (ViewGroup) rowBio.v.getParent();
        int at = card != null ? card.indexOfChild(rowBio.v) : -1;
        if (at > 0) card.getChildAt(at - 1).setVisibility(show ? View.VISIBLE : View.GONE); // роздільник над рядком
        if (!show) return;
        if (!ready) {
            AppPrefs.put(this, "app_lock_bio", false);
            rowBio.sw.setVisibility(View.GONE);
            rowBio.chevron.setVisibility(View.VISIBLE);
            rowBio.setSub(L.t("Спершу додайте відбиток у налаштуваннях телефону"));
            rowBio.v.setOnClickListener(x -> PinLockActivity.openBioSettings(this));
            return;
        }
        rowBio.setSub(L.t("Відкривати LinkUp без введення коду"));
        rowBio.toggle(AppPrefs.bool(this, "app_lock_bio", false), on -> {
            if (!on) {
                AppPrefs.put(this, "app_lock_bio", false);
                toast(L.t("Розблокування відбитком вимкнено"));
                return;
            }
            // вмикаємо лише після вдалої перевірки — так відомо, що відбиток справді працює
            PinLockActivity.confirmBio(this, L.t("Підтвердьте відбиток"), L.t("Скасувати"), () -> {
                AppPrefs.put(this, "app_lock_bio", true);
                toast(L.t("Тепер LinkUp можна відкрити відбитком або обличчям"));
            }, () -> rowBio.sw.setChecked(false, true));
        });
    }

    /** Щойно ввімкнули код-пароль — одразу запропонувати відбиток. */
    private void offerBio() {
        if (!PinLockActivity.bioAvailable(this) || AppPrefs.bool(this, "app_lock_bio", false)) return;
        choice(L.t("Відбиток пальця / обличчя"), L.t("Відкривати LinkUp відбитком замість коду? Код-пароль усе одно лишається запасним варіантом."),
                new String[]{L.t("Увімкнути"), L.t("Не зараз")}, -1, -1, i -> {
                    if (i != 0) return;
                    PinLockActivity.confirmBio(this, L.t("Підтвердьте відбиток"), L.t("Скасувати"), () -> {
                        AppPrefs.put(this, "app_lock_bio", true);
                        toast(L.t("Тепер LinkUp можна відкрити відбитком або обличчям"));
                        bindBioRow();
                    }, null);
                });
    }

    private void onAppLock() {
        JsonObject al = sec("appLock");
        if (security == null) { loadSecurity(); return; }
        boolean on = al != null && EdgeClient.bool(al, "enabled");
        if (!on) {
            form(L.t("Код-пароль"), L.t("4–8 цифр. LinkUp попросить його під час відкриття."),
                    new String[]{L.t("Код-пароль"), L.t("Повторіть код")}, new int[]{PIN, PIN}, L.t("Увімкнути"), false, (v, s) -> {
                        if (!v[0].matches("\\d{4,8}")) { s.error(L.t("Код-пароль — від 4 до 8 цифр")); return; }
                        if (!v[0].equals(v[1])) { s.error(L.t("Коди не збігаються")); return; }
                        s.busy(true);
                        SettingsRepository.profile("enable-app-lock", r -> {
                            done(s, L.t("Код-пароль увімкнено"));
                            AppLock.setEnabled(this, true);
                            bindBioRow();
                            if (rowBio != null) rowBio.v.postDelayed(this::offerBio, 450);
                        }, s::fail, "pin", v[0]);
                    });
            return;
        }
        List<String> opts = new ArrayList<>();
        opts.add(L.t("Змінити код"));
        opts.add(L.t("Вимкнути"));
        choice(L.t("Код-пароль"), L.t("Увімкнено"), opts.toArray(new String[0]), -1, opts.size() - 1, i -> {
            if (i == 0) {
                form(L.t("Новий код-пароль"), null, new String[]{L.t("Поточний код"), L.t("Новий код"), L.t("Повторіть новий")},
                        new int[]{PIN, PIN, PIN}, L.t("Змінити"), false, (v, s) -> {
                            if (!v[1].matches("\\d{4,8}")) { s.error(L.t("Код-пароль — від 4 до 8 цифр")); return; }
                            if (!v[1].equals(v[2])) { s.error(L.t("Коди не збігаються")); return; }
                            s.busy(true);
                            SettingsRepository.profile("enable-app-lock", r -> done(s, L.t("Код змінено")), s::fail,
                                    "pin", v[1], "currentPin", v[0]);
                        });
            } else {
                form(L.t("Вимкнути код-пароль"), null, new String[]{L.t("Поточний код")}, new int[]{PIN}, L.t("Вимкнути"), true, (v, s) -> {
                    s.busy(true);
                    SettingsRepository.profile("disable-app-lock", r -> done(s, L.t("Код-пароль вимкнено")), s::fail, "currentPin", v[0]);
                });
            }
        });
    }

    private void onLastSeen() {
        String cur = security != null ? str(security, "lastSeenPrivacy") : "everybody";
        String[] keys = {"everybody", "contacts", "nobody"};
        String[] labels = {L.t("Усі"), L.t("Мої контакти"), L.t("Ніхто")};
        int sel = 0;
        for (int i = 0; i < keys.length; i++) if (keys[i].equals(cur)) sel = i;
        choice(L.t("Хто бачить, що ви в мережі"), L.t("Якщо приховати від когось — ви теж не бачитимете їхній статус."),
                labels, sel, -1, i -> SettingsRepository.profile("set-privacy", r -> {
                    if (security != null) security.addProperty("lastSeenPrivacy", keys[i]);
                    bindSecurityRows();
                }, this::toast, "lastSeen", keys[i]));
    }

    private void done(Sheet s, String msg) {
        s.dismiss();
        toast(msg);
        loadSecurity();
    }

    // ── Сеанси ──

    // Підключити комп'ютер (QR)

    private void openConnectDesktop() {
        Page p = newPage(L.t("Підключити комп'ютер"));
        LinearLayout c = p.content;
        LinearLayout hero = card(c, null);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        hero.setPadding(dp(20), dp(22), dp(20), dp(20));
        {
            GradientDrawable hg = new GradientDrawable();
            hg.setCornerRadius(dp(26));
            hg.setColor(getColor(R.color.lu_tile_lilac));
            hero.setBackground(hg);
        }
        FrameLayout ib = new FrameLayout(this);
        ib.setBackground(chip(C_PURPLE));
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.lu_ic_laptop);
        ic.setColorFilter(C_PURPLE);
        ib.addView(ic, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
        hero.addView(ib, new LinearLayout.LayoutParams(dp(68), dp(68)));
        TextView h = new TextView(this);
        h.setText(L.t("Увійдіть на комп'ютері без коду з пошти"));
        h.setTextSize(19f);
        h.setTypeface(LuFont.extrabold());
        h.setTextColor(getColor(R.color.lu_tile_lilac_ink));
        h.setGravity(Gravity.CENTER);
        h.setPadding(0, dp(14), 0, dp(12));
        hero.addView(h);
        String[] steps = {L.t("Відкрийте LinkUp на комп'ютері"), L.t("На екрані входу оберіть «Увійти через QR»"), L.t("Натисніть кнопку нижче й наведіть камеру на код")};
        for (int i = 0; i < steps.length; i++) {
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(0, dp(5), 0, dp(5));
            TextView n = new TextView(this);
            n.setText(String.valueOf(i + 1));
            n.setGravity(Gravity.CENTER);
            n.setTextColor(C_ACCENT);
            n.setTypeface(LuFont.bold());
            GradientDrawable nb = new GradientDrawable();
            nb.setShape(GradientDrawable.OVAL);
            nb.setColor(getColor(R.color.lu_tile_icon_bg));
            n.setBackground(nb);
            r.addView(n, new LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView t = new TextView(this);
            t.setText(steps[i]);
            t.setTextSize(14.5f);
            t.setTextColor(getColor(R.color.lu_tile_lilac_ink));
            t.setPadding(dp(12), 0, 0, 0);
            r.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
            hero.addView(r, new LinearLayout.LayoutParams(-1, -2));
        }
        TextView scan = new TextView(this);
        scan.setText(L.t("Сканувати QR-код"));
        scan.setGravity(Gravity.CENTER);
        scan.setTextColor(Color.WHITE);
        scan.setTextSize(15.5f);
        scan.setTypeface(LuFont.bold());
        GradientDrawable sb = new GradientDrawable();
        sb.setCornerRadius(dp(18));
        sb.setColor(C_ACCENT);
        scan.setBackground(sb);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, dp(52));
        sl.topMargin = dp(18);
        hero.addView(scan, sl);
        scan.setOnClickListener(v -> scanDesktopQr());
        LinearLayout more = card(c, null);
        new Row(more, R.drawable.lu_ic_devices, C_BLUE, L.t("Пристрої"), L.t("Де відкритий ваш акаунт")).click(this::openSessions);
        note(c, L.t("Код діє кілька хвилин і спрацьовує один раз. Підключайте лише свій комп'ютер."));
        push(p);
    }

    /** Власний сканер у стилі LinkUp (QrScanActivity); результат — сирий текст QR. */
    private final ActivityResultLauncher<Intent> qrLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getResultCode() == RESULT_OK && res.getData() != null)
                    approveDesktopQr(res.getData().getStringExtra(QrScanActivity.EXTRA_QR));
            });

    private void scanDesktopQr() {
        qrLauncher.launch(new Intent(this, QrScanActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private static final Pattern QR_UUID =
            Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    /**
     * QR-код могли підсунути (у повідомленні, на сайті, «відскануй і отримай Premium») — тоді вхід
     * отримав би чужий комп'ютер. Тож спершу показуємо, який пристрій просить вхід, і питаємо людину.
     */
    private void approveDesktopQr(String raw) {
        if (raw == null || raw.isEmpty()) return;
        if (!QR_UUID.matcher(raw).find()) {
            Toast.makeText(this, L.t("Це не код входу LinkUp"), Toast.LENGTH_LONG).show();
            return;
        }
        SettingsRepository.call(EdgeClient.FN_AUTH, "qr-info", r -> confirmDesktopQr(raw, str(r, "deviceInfo")),
                err -> confirmDesktopQr(raw, null), "token", raw);
    }

    private void confirmDesktopQr(String raw, String device) {
        String sub = (device != null && !device.isEmpty() ? L.t("Пристрій") + ": " + device + "\n\n" : "")
                + L.t("Підтверджуйте, лише якщо цей код зараз на екрані вашого комп'ютера. Якщо код вам надіслали або показали на сайті, це спроба викрасти акаунт.");
        confirm(L.t("Увійти на комп'ютері?"), sub, L.t("Так, це мій комп'ютер"), false, () -> doApproveDesktopQr(raw));
    }

    private void doApproveDesktopQr(String raw) {
        SettingsRepository.call(EdgeClient.FN_AUTH, "qr-approve-session", r -> {
            Sheet s = sheet(L.t("Комп'ютер підключено"), L.t("LinkUp на комп'ютері вже відкривається з вашим акаунтом."));
            addCta(s, L.t("Готово"), false, s::dismiss);
        }, err -> {
            String e = err.toLowerCase(Locale.ROOT);
            Toast.makeText(this, e.contains("expired") || e.contains("used") ? L.t("Код застарів — оновіть його на комп'ютері")
                    : e.contains("invalid") ? L.t("Це не код входу LinkUp") : L.t("Не вдалося підключити комп'ютер"), Toast.LENGTH_LONG).show();
        }, "token", raw);
    }

    // Пам'ять і дані

    /** Перемикач автозавантаження; вимкнено — у чаті плитка «завантажити» замість файлу. */
    private void autoRow(LinearLayout card, int icon, int color, String title, String key) {
        new Row(card, icon, color, title, null).toggle(
                AppPrefs.bool(this, key, AutoDownload.def(key)), on -> AppPrefs.put(this, key, on));
    }

    private void openStorage() {
        Page p = newPage(L.t("Пам'ять і дані"));
        LinearLayout c = p.content;
        LinearLayout sum = card(c, null);
        sum.setPadding(dp(18), dp(18), dp(18), dp(18));
        {
            GradientDrawable sg = new GradientDrawable();
            sg.setCornerRadius(dp(26));
            sg.setColor(getColor(R.color.lu_tile_sky));
            sum.setBackground(sg);
        }
        TextView total = new TextView(this);
        total.setText("…");
        total.setTextSize(30f);
        total.setTypeface(LuFont.extrabold());
        total.setTextColor(getColor(R.color.lu_tile_sky_ink));
        sum.addView(total);
        TextView cap = new TextView(this);
        cap.setText(L.t("LinkUp займає на цьому телефоні"));
        cap.setTextSize(13.5f);
        cap.setTextColor(getColor(R.color.lu_tile_sky_sub));
        sum.addView(cap);
        LinearLayout bar = new LinearLayout(this);
        GradientDrawable bb = new GradientDrawable();
        bb.setCornerRadius(dp(6));
        bb.setColor(getColor(R.color.lu_tile_icon_bg));
        bar.setBackground(bb);
        bar.setClipToOutline(true);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, dp(12));
        bl.topMargin = dp(14);
        sum.addView(bar, bl);
        int[] colors = {C_PINK, C_ORANGE, C_TEAL};
        String[] names = {L.t("Фото й відео"), L.t("Голосові, файли, інше"), L.t("Кеш чатів")};
        View[] segs = new View[3];
        Row[] rows = new Row[3];
        LinearLayout list = card(c, null);
        for (int i = 0; i < 3; i++) {
            segs[i] = new View(this);
            segs[i].setBackgroundColor(colors[i]);
            bar.addView(segs[i], new LinearLayout.LayoutParams(0, -1, 0f));
            rows[i] = new Row(list, 0, 0, names[i], null).value("…");
            View dot = new View(this);
            GradientDrawable dg = new GradientDrawable();
            dg.setShape(GradientDrawable.OVAL);
            dg.setColor(colors[i]);
            dot.setBackground(dg);
            ((ViewGroup) rows[i].v).addView(dot, 0, new LinearLayout.LayoutParams(dp(10), dp(10)));
            rows[i].chevron.setVisibility(View.GONE);
        }
        Runnable[] refresh = new Runnable[1];
        refresh[0] = () -> LocalCache.IO.execute(() -> {
            File glide = Glide.getPhotoCacheDir(this);
            File chats = new File(getCacheDir(), "lu_cache");
            long media = dirSize(glide), chat = dirSize(chats);
            long all = dirSize(getCacheDir()) + dirSize(getExternalCacheDir());
            long other = Math.max(0, all - media - chat);
            long[] v = {media, other, chat};
            runOnUiThread(() -> {
                if (isFinishing()) return;
                total.setText(Formatter.formatShortFileSize(this, all));
                for (int i = 0; i < 3; i++) {
                    rows[i].value(Formatter.formatShortFileSize(this, v[i]));
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) segs[i].getLayoutParams();
                    lp.weight = all > 0 ? Math.max(v[i] > 0 ? 0.02f : 0f, v[i] / (float) all) : 0f;
                    segs[i].setLayoutParams(lp);
                }
            });
        });
        // Автозавантаження: окремо для Wi-Fi і мобільної мережі (Wi-Fi з лімітом рахується як мобільна)
        groupLabel(c, L.t("Автозавантаження через Wi-Fi")); // дві однакові групи — без підпису їх не розрізнити
        LinearLayout wifi = card(c, L.t("Автозавантаження через Wi-Fi"));
        autoRow(wifi, R.drawable.lu_ic_gallery, C_PINK, L.t("Фото"), AutoDownload.PHOTO_WIFI);
        autoRow(wifi, R.drawable.lu_ic_download, C_BLUE, L.t("Обкладинки відео"), AutoDownload.VIDEO_WIFI);
        groupLabel(c, L.t("Автозавантаження через мобільну мережу"));
        LinearLayout cell = card(c, L.t("Автозавантаження через мобільну мережу"));
        autoRow(cell, R.drawable.lu_ic_gallery, C_PINK, L.t("Фото"), AutoDownload.PHOTO_CELL);
        autoRow(cell, R.drawable.lu_ic_download, C_BLUE, L.t("Обкладинки відео"), AutoDownload.VIDEO_CELL);

        LinearLayout act = card(c, L.t("Очищення"));
        new Row(act, R.drawable.lu_ic_gallery, C_PINK, L.t("Очистити фото й відео"), L.t("Знову завантажаться, коли відкриєте")).click(() ->
                confirm(L.t("Очистити фото й відео?"), L.t("Повідомлення лишаються, а фото знову завантажаться, коли відкриєте."), L.t("Очистити"), true, () -> {
                    Glide.get(this).clearMemory();
                    LocalCache.IO.execute(() -> {
                        Glide.get(getApplicationContext()).clearDiskCache();
                        runOnUiThread(() -> { Toast.makeText(this, L.t("Очищено"), Toast.LENGTH_SHORT).show(); refresh[0].run(); });
                    });
                }));
        new Row(act, R.drawable.lu_ic_delete, C_ORANGE, L.t("Очистити голосові й файли"), L.t("Збережені на телефоні копії")).click(() ->
                confirm(L.t("Очистити голосові й файли?"), L.t("Повідомлення лишаються — файли знову завантажаться, коли відкриєте."), L.t("Очистити"), true, () ->
                        LocalCache.IO.execute(() -> {
                            File glide = Glide.getPhotoCacheDir(this);
                            File chats = new File(getCacheDir(), "lu_cache");
                            File[] fs = getCacheDir().listFiles();
                            if (fs != null) for (File f : fs) {
                                if (glide != null && f.getAbsolutePath().equals(glide.getAbsolutePath())) continue;
                                if (f.getAbsolutePath().equals(chats.getAbsolutePath())) continue;
                                if (System.currentTimeMillis() - f.lastModified() < 60_000) continue; // щойно записане (голосове в роботі)
                                deleteTree(f);
                            }
                            if (getExternalCacheDir() != null) deleteTree(getExternalCacheDir());
                            runOnUiThread(() -> { Toast.makeText(this, L.t("Очищено"), Toast.LENGTH_SHORT).show(); refresh[0].run(); });
                        })));
        note(c, L.t("Повідомлення зберігаються на сервері — очищення звільняє лише місце на телефоні."));
        push(p);
        refresh[0].run();
    }

    private static long dirSize(File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        File[] fs = f.listFiles();
        if (fs != null) for (File x : fs) s += dirSize(x);
        return s;
    }

    private static void deleteTree(File f) {
        if (f == null || !f.exists()) return;
        File[] fs = f.isDirectory() ? f.listFiles() : null;
        if (fs != null) for (File x : fs) deleteTree(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    // Мої тотеми

    private void openTotems() {
        Page p = newPage(L.t("Мої тотеми"));
        showPageSkeleton(p);
        push(p);
        new ChatRepository().cachedChats(new ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<Chat> chats) { runOnUiThread(() -> fillTotems(p, chats)); }
            @Override public void onError(String message) { runOnUiThread(() -> fillTotems(p, new ArrayList<>())); }
        });
    }

    private void fillTotems(Page p, List<Chat> chats) {
        if (isFinishing()) return;
        hidePageSkeleton(p);
        LinearLayout c = p.content;
        final class E { String id, name; Streak s; }
        List<E> list = new ArrayList<>();
        int hatched = 0, best = 0, days = 0;
        for (Chat ch : chats) {
            if (ch == null || ch.getId() == null) continue;
            Streak s = ch.getStreak() != null ? ch.getStreak()
                    : ChatRepository.STREAKS.get(ch.getId());
            if (s == null || !s.any()) continue;
            E e = new E();
            e.id = ch.getId();
            e.name = ch.getName() != null ? ch.getName() : "LinkUp";
            e.s = s;
            list.add(e);
            if (s.hatched()) hatched++;
            best = Math.max(best, Math.max(s.best, s.streak));
            days += s.xp;
        }
        Collections.sort(list, (x, y) -> {
            if (x.s.hatched() != y.s.hatched()) return x.s.hatched() ? -1 : 1;
            return Integer.compare(y.s.xp, x.s.xp);
        });

        // підсумок
        LinearLayout stats = new LinearLayout(this);
        String[][] m = {{String.valueOf(hatched), L.t("тотемів")}, {String.valueOf(best), L.t("днів — рекорд")}, {String.valueOf(days), L.t("спільних днів")}};
        int[] tints = {C_GOLD, C_ORANGE, C_PURPLE};
        for (int i = 0; i < 3; i++) {
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setPadding(dp(14), dp(12), dp(10), dp(12));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(20));
            g.setColor((tints[i] & 0x00FFFFFF) | 0x1F000000);
            t.setBackground(g);
            TextView n = new TextView(this);
            n.setText(m[i][0]);
            n.setTextSize(24f);
            n.setTypeface(LuFont.extrabold());
            n.setTextColor(getColor(R.color.lu_text_primary));
            t.addView(n);
            TextView l = new TextView(this);
            l.setText(m[i][1]);
            l.setTextSize(12f);
            l.setTextColor(getColor(R.color.lu_text_secondary));
            t.addView(l);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f); // усі три однакові заввишки
            if (i > 0) lp.setMarginStart(dp(8));
            stats.addView(t, lp);
        }
        LinearLayout.LayoutParams stl = new LinearLayout.LayoutParams(-1, -2);
        stl.topMargin = dp(10);
        c.addView(stats, stl);

        if (list.isEmpty()) {
            note(c, L.t("Ще немає тотемів. Пишіть другові 3 дні поспіль — і у вас вилупиться спільний тотем."));
            cascade(c, 40);
            return;
        }
        // сітка по 2
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            E e = list.get(i);
            if (i % 2 == 0) {
                row = new LinearLayout(this);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
                rl.topMargin = dp(8);
                c.addView(row, rl);
            }
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(dp(10), dp(14), dp(10), dp(12));
            cell.setBackgroundResource(R.drawable.lu_settings_card);
            TotemView tv = new TotemView(this);
            tv.set(e.s, !Perf.isLowEnd(this));
            cell.addView(tv, new LinearLayout.LayoutParams(dp(72), dp(72)));
            TextView nm = new TextView(this);
            nm.setText(e.s.hatched() && e.s.totemName != null && !e.s.totemName.isEmpty() ? e.s.totemName : e.name);
            nm.setTextSize(15f);
            nm.setTypeface(LuFont.extrabold());
            nm.setTextColor(getColor(R.color.lu_text_primary));
            nm.setSingleLine(true);
            nm.setEllipsize(TextUtils.TruncateAt.END);
            nm.setGravity(Gravity.CENTER);
            nm.setPadding(0, dp(6), 0, 0);
            cell.addView(nm);
            TextView sub = new TextView(this);
            String withWho = e.s.hatched() && e.s.totemName != null && !e.s.totemName.isEmpty() ? e.name + " · " : "";
            sub.setText(withWho + (e.s.visible() ? "🔥 " + e.s.streak : (e.s.hatched() ? L.t("рекорд") + " " + e.s.best : L.t("яйце"))));
            sub.setTextSize(12f);
            sub.setTextColor(getColor(R.color.lu_text_secondary));
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            sub.setGravity(Gravity.CENTER);
            cell.addView(sub);
            cell.setOnClickListener(v -> TotemSheet.show(this, e.id, e.s, e.name, s2 -> { }));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (i % 2 == 1) cl.setMarginStart(dp(8));
            row.addView(cell, cl);
            if (i == list.size() - 1 && i % 2 == 0) row.addView(new View(this), new LinearLayout.LayoutParams(0, 0, 1f));
        }
        cascade(c, 40);
    }

    private void openSessions() {
        Page p = newPage(L.t("Активні сеанси"));
        showPageSkeleton(p);
        push(p);
        SettingsRepository.call(EdgeClient.FN_AUTH, "sessions", r -> {
            hidePageSkeleton(p);
            fillSessions(p, r);
        }, err -> {
            hidePageSkeleton(p);
            note(p.content, err);
        });
    }

    private void fillSessions(Page p, JsonObject r) {
        LinearLayout c = p.content;
        c.removeAllViews();
        List<JsonObject> others = new ArrayList<>();
        JsonObject current = null;
        for (JsonElement e : EdgeClient.arr(r, "sessions")) {
            JsonObject s = e.getAsJsonObject();
            if (EdgeClient.bool(s, "current")) current = s;
            else others.add(s);
        }
        sessionsCount = others.size() + (current != null ? 1 : 0);
        pageHero(c, R.drawable.lu_ic_devices, H_SKY,
                plural(sessionsCount, L.t("пристрій"), L.t("пристрої"), L.t("пристроїв")),
                L.t("Де зараз відкритий ваш акаунт. Не впізнаєте пристрій — завершіть його сеанс."));
        if (current != null) {
            LinearLayout cur = card(c, L.t("Цей пристрій"));
            new Row(cur, deviceIcon(str(current, "device_info")), C_GREEN, deviceName(str(current, "device_info")), L.t("Активний зараз")).noChevron();
        }
        if (others.isEmpty()) {
            note(c, L.t("Інших сеансів немає: акаунт відкритий лише на цьому телефоні."));
        } else {
            LinearLayout list = card(c, L.t("Інші сеанси"));
            for (JsonObject s : others) {
                Row row = new Row(list, deviceIcon(str(s, "device_info")), C_BLUE, deviceName(str(s, "device_info")),
                        L.t("Останній вхід: ") + when(str(s, "last_used_at")));
                row.stickyValue(L.t("Завершити"));
                row.value.setTextColor(C_RED);
                row.noChevron();
                row.click(() -> confirm(L.t("Завершити сеанс?"), deviceName(str(s, "device_info")) + L.t(" вийде з акаунта."), L.t("Завершити"), true,
                        () -> SettingsRepository.call(EdgeClient.FN_AUTH, "revoke-session", x -> {
                            row.v.animate().alpha(0f).translationX(dp(40)).setDuration(Motion.NORMAL).withEndAction(() -> {
                                row.v.setVisibility(View.GONE);
                                toast(L.t("Сеанс завершено"));
                                openSessionsRefresh(p);
                            }).start();
                        }, this::toast, "sessionId", str(s, "id"))));
            }
            TextView all = new TextView(this);
            all.setText(L.t("Завершити всі інші сеанси"));
            all.setGravity(Gravity.CENTER);
            all.setTextColor(C_RED);
            all.setTextSize(15f);
            all.setTypeface(LuFont.bold());
            all.setBackgroundResource(R.drawable.lu_btn_danger_glass);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(52));
            lp.topMargin = dp(18);
            c.addView(all, lp);
            all.setOnClickListener(v -> confirm(L.t("Завершити всі інші сеанси?"), L.t("Усі інші пристрої вийдуть з акаунта. Цей залишиться."),
                    L.t("Завершити"), true, () -> SettingsRepository.call(EdgeClient.FN_AUTH, "logout-others", x -> {
                        toast(L.t("Інші сеанси завершено"));
                        openSessionsRefresh(p);
                    }, this::toast)));
        }
        cascade(c, 0);
    }

    private void openSessionsRefresh(Page p) {
        SettingsRepository.call(EdgeClient.FN_AUTH, "sessions", r -> fillSessions(p, r), err -> { });
    }

    private static int deviceIcon(String info) {
        String s = info != null ? info.toLowerCase(Locale.ROOT) : "";
        return s.contains("android") || s.contains("linkup admin") || s.contains("iphone") || s.contains("ios") ? R.drawable.lu_ic_phone_device : R.drawable.lu_ic_laptop;
    }

    private static String deviceName(String info) {
        if (info == null || info.trim().isEmpty()) return L.t("Невідомий пристрій");
        return info.length() > 48 ? info.substring(0, 48) + "…" : info;
    }

    private static String when(String iso) {
        if (iso == null) return "—";
        try {
            return OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(SESSION_UI);
        } catch (Exception e) {
            return iso.length() >= 16 ? iso.substring(0, 16).replace('T', ' ') : iso;
        }
    }

    // ── Заблоковані ──

    private void openBlocked() {
        Page p = newPage(L.t("Заблоковані"));
        showPageSkeleton(p);
        push(p);
        SettingsRepository.call(EdgeClient.FN_CHAT, "blocked-list", r -> {
            hidePageSkeleton(p);
            JsonArray users = EdgeClient.arr(r, "users");
            blockedCount = users.size();
            pageHero(p.content, R.drawable.lu_ic_block, H_ROSE,
                    users.size() == 0 ? L.t("Нікого") : plural(users.size(), L.t("людина"), L.t("людини"), L.t("людей")),
                    L.t("Заблоковані не можуть писати вам, дзвонити й додавати вас у групи."));
            if (users.size() == 0) {
                note(p.content, L.t("Ви нікого не блокували. Заблокувати людину можна в меню чату."));
                return;
            }
            LinearLayout list = card(p.content, null);
            for (JsonElement e : users) {
                JsonObject u = e.getAsJsonObject();
                String first = str(u, "first_name") != null ? str(u, "first_name") : str(u, "firstName");
                String last = str(u, "last_name") != null ? str(u, "last_name") : str(u, "lastName");
                String name = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
                String tag = str(u, "link_tag");
                Row row = new Row(list, R.drawable.lu_ic_person_w, C_GRAY, name.isEmpty() ? L.t("Користувач") : name,
                        tag != null ? "~" + tag : str(u, "email"));
                String av = str(u, "avatar_url");
                if (av != null && !av.isEmpty()) {
                    row.iconBg.setBackground(null);
                    ViewGroup.LayoutParams lp = row.icon.getLayoutParams();
                    lp.width = lp.height = dp(34);
                    row.icon.setLayoutParams(lp);
                    if (!isDestroyed()) Glide.with(this).load(av).transform(AvatarCrop.get()).into(row.icon);
                }
                row.noChevron();
                row.value(L.t("Розблокувати"));
                row.value.setTextColor(C_ACCENT);
                row.click(() -> SettingsRepository.call(EdgeClient.FN_CHAT, "unblock-user", x -> {
                    row.v.animate().alpha(0f).translationX(dp(40)).setDuration(Motion.NORMAL)
                            .withEndAction(() -> row.v.setVisibility(View.GONE)).start();
                    blockedCount = Math.max(0, blockedCount - 1);
                    toast((name.isEmpty() ? L.t("Користувача") : name) + L.t(" розблоковано"));
                }, this::toast, "blockedId", str(u, "id")));
            }
            cascade(p.content, 0);
        }, err -> {
            hidePageSkeleton(p);
            note(p.content, err);
        });
    }

    // Мої боти — у SettingsBots

    private final SettingsBots settingsBots = new SettingsBots(this);

    private void openBots() { settingsBots.openBots(); }

    // Шторки (форма / вибір / підтвердження)

    private static final int PASS = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD;
    private static final int PIN = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD;

    interface FormSubmit { void submit(String[] values, Sheet sheet); }
    interface Pick { void pick(int index); }

    final class Sheet {
        BottomSheetDialog dialog;
        LinearLayout body;
        TextView title, sub, error, cta;
        ProgressBar progress;
        String ctaText;
        boolean frosted;

        void error(String e) {
            busy(false);
            error.setText(e);
            error.setVisibility(View.VISIBLE);
            shake(error);
        }

        void fail(String e) { error(e); }

        void busy(boolean b) {
            if (cta == null) return;
            cta.setText(b ? "" : ctaText);
            cta.setEnabled(!b);
            progress.setVisibility(b ? View.VISIBLE : View.GONE);
            if (b) error.setVisibility(View.GONE);
        }

        void dismiss() { dialog.dismiss(); }
    }

    Sheet sheet(String titleText, String subText) {
        Sheet s = new Sheet();
        s.dialog = Glass.dialog(new BottomSheetDialog(this));
        s.frosted = Glass.canBlurDialogs(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // зі склом шторка напівпрозора — крізь неї видно розмитий екран
        root.setPadding(dp(20), dp(10), dp(20), dp(20));
        // довга форма над клавіатурою гортається, а не ховається під нею
        NestedScrollView host = new NestedScrollView(this);
        host.setBackground(Glass.sheetBackground(this, s.frosted, dp(32)));
        host.setVerticalScrollBarEnabled(false);
        host.addView(root, new FrameLayout.LayoutParams(-1, -2));
        host.setPadding(0, 0, 0, bars.bottom);
        ViewCompat.setOnApplyWindowInsetsListener(host, (v, ins) -> {
            int ime = ins.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            v.setPadding(0, 0, 0, Math.max(SafeArea.of(ins).bottom, ime));
            return ins;
        });
        // «Так, це мій комп'ютер», «Завершити сеанс» тощо не натиснути крізь чуже вікно поверх (tapjacking)
        root.setFilterTouchesWhenObscured(true);

        View handle = new View(this);
        handle.setBackgroundResource(R.drawable.lu_sheet_handle);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(dp(38), dp(4));
        hl.gravity = Gravity.CENTER_HORIZONTAL;
        hl.bottomMargin = dp(16);
        root.addView(handle, hl);

        s.title = new TextView(this, null, 0, R.style.LuText_Title);
        s.title.setTextSize(20);
        s.title.setText(titleText);
        root.addView(s.title);
        s.sub = new TextView(this, null, 0, R.style.LuText_Subtitle);
        s.sub.setText(subText);
        s.sub.setVisibility(subText == null ? View.GONE : View.VISIBLE);
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(4);
        root.addView(s.sub, sl);

        s.body = new LinearLayout(this);
        s.body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = dp(14);
        root.addView(s.body, bl);

        s.error = new TextView(this);
        s.error.setTextColor(getColor(R.color.lu_error));
        s.error.setTextSize(13);
        s.error.setVisibility(View.GONE);
        LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(-2, -2);
        el.topMargin = dp(10);
        el.gravity = Gravity.CENTER_HORIZONTAL;
        root.addView(s.error, el);

        s.dialog.setContentView(host);
        if (s.dialog.getWindow() != null) s.dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        // Шторка завжди розгорнута повністю: інакше на формах із 3–4 полями кнопка лишалась за краєм екрана
        s.dialog.getBehavior().setSkipCollapsed(true);
        s.dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        s.dialog.setOnShowListener(d -> {
            View bs = s.dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) bs.setBackgroundColor(Color.TRANSPARENT);
            s.dialog.getBehavior().setState(BottomSheetBehavior.STATE_EXPANDED);
        });
        return s;
    }

    private void addCta(Sheet s, String text, boolean danger, Runnable onClick) {
        FrameLayout f = new FrameLayout(this);
        s.ctaText = text;
        s.cta = new TextView(this);
        s.cta.setText(text);
        s.cta.setGravity(Gravity.CENTER);
        s.cta.setTextSize(15.5f);
        s.cta.setTypeface(LuFont.bold());
        s.cta.setTextColor(danger ? C_RED : Color.WHITE);
        s.cta.setBackgroundResource(danger ? R.drawable.lu_btn_danger_glass : R.drawable.lu_btn_cta);
        f.addView(s.cta, new FrameLayout.LayoutParams(-1, -1));
        s.progress = new ProgressBar(this);
        s.progress.setIndeterminateTintList(ColorStateList.valueOf(danger ? C_RED : Color.WHITE));
        s.progress.setVisibility(View.GONE);
        f.addView(s.progress, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        lp.topMargin = dp(16);
        ((LinearLayout) s.body.getParent()).addView(f, lp);
        s.cta.setOnClickListener(v -> onClick.run());
    }

    void form(String title, String sub, String[] hints, int[] types, String cta, boolean danger, FormSubmit submit) {
        Sheet s = sheet(title, sub);
        EditText[] fields = new EditText[hints.length];
        boolean secret = false;
        for (int i = 0; i < hints.length; i++) {
            EditText e = new EditText(this, null, 0, R.style.LuEditField_Code);
            e.setHint(hints[i]);
            e.setInputType(types[i]);
            e.setSingleLine(true);
            int variation = types[i] & InputType.TYPE_MASK_VARIATION;
            if (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD || variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD) {
                secret = true;
                ScreenGuard.sensitiveField(e);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
            if (i > 0) lp.topMargin = dp(10);
            s.body.addView(e, lp);
            fields[i] = e;
        }
        addCta(s, cta, danger, () -> {
            String[] v = new String[fields.length];
            for (int i = 0; i < fields.length; i++) v[i] = fields[i].getText().toString().trim();
            for (int i = 0; i < fields.length; i++) {
                if (v[i].isEmpty() && !hints[i].contains(L.t("необов"))) {
                    s.error(L.t("Заповніть поле «") + hints[i] + "»");
                    shake(fields[i]);
                    return;
                }
            }
            submit.submit(v, s);
        });
        // клавіатура піднімає шторку разом із кнопкою, а не перекриває її
        if (s.dialog.getWindow() != null) {
            s.dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        s.dialog.show();
        if (secret) ScreenGuard.secure(s.dialog); // PIN / пароль — без tapjacking
        if (fields.length > 0) fields[0].requestFocus();
    }

    /** Вибір зі списку: selected — поточний (✓), dangerIndex — червоний пункт. */
    void choice(String title, String sub, String[] options, int selected, int dangerIndex, Pick pick) {
        Sheet s = sheet(title, sub);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        if (s.frosted) {
            GradientDrawable bb = new GradientDrawable();
            bb.setCornerRadius(dp(22));
            bb.setColor((getColor(R.color.lu_card) & 0x00FFFFFF) | 0x99000000);
            bb.setStroke(Math.max(1, dp(1) / 2 + 1), getColor(R.color.lu_card_edge));
            box.setBackground(bb);
        } else {
            box.setBackgroundResource(R.drawable.lu_settings_card);
        }
        box.setPadding(dp(4), dp(4), dp(4), dp(4));
        s.body.addView(box);
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            Row r = new Row(box, 0, 0, options[i], null);
            r.noChevron();
            if (i == dangerIndex) r.danger();
            if (i == selected) {
                r.value("✓");
                r.value.setTextColor(C_ACCENT);
                r.value.setTextSize(17);
            }
            r.click(() -> {
                s.dismiss();
                pick.pick(idx);
            });
        }
        s.dialog.show();
    }

    /** Вибір емодзі сіткою: великі емодзі в м'яких кружечках, поточне — в акцентному кільці. */
    private void emojiChoice(String title, String sub, String[] options, int selected, Pick pick) {
        Sheet s = sheet(title, sub);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(5);
        s.body.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        boolean[] done = {false};
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            FrameLayout cell = new FrameLayout(this);
            TextView e = new TextView(this);
            e.setText(options[i]);
            e.setTextColor(Color.BLACK); // емодзі беруть прозорість кольору тексту: зі стандартним були бліді
            e.setTextSize(27);
            e.setGravity(Gravity.CENTER);
            e.setIncludeFontPadding(false);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (on) {
                g.setColor(LuTheme.accent(this, 0x2E));
                g.setStroke(dp(2), LuTheme.accent(this));
            } else {
                int base = s.frosted ? getColor(R.color.lu_card) : getColor(R.color.lu_bg_solid);
                g.setColor(s.frosted ? (base & 0x00FFFFFF) | 0xA6000000 : base);
                g.setStroke(Math.max(1, dp(1) / 2 + 1), getColor(R.color.lu_card_edge));
            }
            e.setBackground(g);
            cell.addView(e, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams(
                    GridLayout.spec(GridLayout.UNDEFINED),
                    GridLayout.spec(GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.height = dp(66);
            grid.addView(cell, lp);
            e.setOnClickListener(v -> {
                if (done[0]) return;
                done[0] = true;
                v.animate().scaleX(1.18f).scaleY(1.18f).setDuration(Motion.FAST)
                        .setInterpolator(Motion.POP)
                        .withEndAction(() -> { s.dismiss(); pick.pick(idx); }).start();
            });
            // кружечки "проростають" один за одним
            e.setScaleX(0.6f);
            e.setScaleY(0.6f);
            e.setAlpha(0f);
            e.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(60 + i * 12L)
                    .setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
        }
        s.dialog.show();
    }

    void confirm(String title, String sub, String cta, boolean danger, Runnable yes) {
        Sheet s = sheet(title, sub);
        addCta(s, cta, danger, () -> {
            s.dismiss();
            yes.run();
        });
        s.dialog.show();
    }

    private void info(String title, String text) {
        Sheet s = sheet(title, text);
        addCta(s, L.t("Зрозуміло"), false, s::dismiss);
        s.dialog.show();
    }

    // Дрібниці

    private interface TextChange { void on(CharSequence s); }

    private static TextWatcher simpleWatcher(TextChange c) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable s) { c.on(s); }
        };
    }

    void shake(View v) {
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, dp(8), -dp(7), dp(5), -dp(3), 0).setDuration(Motion.SLOW).start();
    }

    void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        View f = getCurrentFocus();
        if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    static String str(JsonObject o, String k) {
        String s = o != null ? EdgeClient.str(o, k) : null;
        return s != null && !"null".equals(s) ? s : null;
    }

    static String nz(String s) { return s != null ? s : ""; }

    int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
