package com.linkup.linkupmobile.ui.settings;

import com.linkup.linkupmobile.utils.L;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;

import com.bumptech.glide.Glide;
import com.canhub.cropper.CropImageContract;
import com.canhub.cropper.CropImageContractOptions;
import com.canhub.cropper.CropImageOptions;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.ui.auth.LoginActivity;
import com.linkup.linkupmobile.ui.custom.LuSwitch;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.ui.custom.ProfileFrameView;
import com.linkup.linkupmobile.ui.custom.BannerEffectView;
import com.linkup.linkupmobile.utils.SessionManager;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Налаштування — як на десктопі: Акаунт (профіль, сповіщення, Premium) і Застосунок
 * (оформлення, мова, конфіденційність і безпека) + вихід. Одне вікно: вкладені сторінки
 * "заїжджають" справа і повертаються жестом/кнопкою "назад".
 */
public class SettingsActivity extends AppCompatActivity {

    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final String[] AURA_COLORS = {
            "#6C5CE7", "#5966F2", "#0984E3", "#00B894", "#00CEC9", "#FDCB6E", "#E17055", "#D63031", "#E84393", "#2D3436"
    };
    private static final DateTimeFormatter BIRTH_UI = DateTimeFormatter.ofPattern("d MMMM yyyy", L.locale());
    private static final DateTimeFormatter SESSION_UI = DateTimeFormatter.ofPattern("d MMM, HH:mm", L.locale());

    // Кольори значків (як кольорові іконки в меню десктопа)
    private int C_ACCENT = 0xFF5966F2; // акцент теми — з LuTheme в onCreate
    private static final int C_ORANGE = 0xFFF0932B, C_GOLD = 0xFFE58E26, C_PINK = 0xFFE84393,
            C_TEAL = 0xFF00B894, C_GREEN = 0xFF20BF6B, C_PURPLE = 0xFF8E44AD, C_BLUE = 0xFF0984E3, C_RED = 0xFFFF5F57,
            C_GRAY = 0xFF636E72;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout host;
    private final ArrayDeque<Page> stack = new ArrayDeque<>();
    private Insets bars = Insets.NONE;

    private JsonObject me = new JsonObject();
    private JsonObject security;
    private int sessionsCount = -1, blockedCount = -1;

    // Посилання на рядки, що оновлюються після завантаження
    private Row rowPremium, rowTwoFactor, rowAppLock, rowBio, rowLastSeen, rowSessions, rowBlocked;
    private Row rowPrivCalls, rowPrivEmail, rowPrivInvites, rowPrivMessages;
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
    private final ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest> photoPick =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null && editForm != null) editForm.crop(uri);
            });

    private Uri camUri;
    private final ActivityResultLauncher<Uri> takePhoto =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.TakePicture(), ok -> {
                if (Boolean.TRUE.equals(ok) && camUri != null && editForm != null) editForm.crop(camUri);
            });

    private final ActivityResultLauncher<String> camPermission =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), ok -> {
                if (Boolean.TRUE.equals(ok)) launchCamera();
                else toast(L.t("Без доступу до камери фото не зробити"));
            });

    private void openCamera() {
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
                == android.content.pm.PackageManager.PERMISSION_GRANTED) launchCamera();
        else camPermission.launch(android.Manifest.permission.CAMERA);
    }

    private void launchCamera() {
        try {
            java.io.File dir = new java.io.File(getCacheDir(), "camera");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            camUri = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".fileprovider",
                    new java.io.File(dir, "profile_" + System.currentTimeMillis() + ".jpg"));
            takePhoto.launch(camUri);
        } catch (Exception e) {
            toast(L.t("Помилка відкриття камери"));
        }
    }

    private final ActivityResultLauncher<String> gifLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
                if (uri != null && editForm != null) editForm.onGifPicked(uri);
            });

    // ═════════════ Життєвий цикл ═════════════

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей
        super.onCreate(savedInstanceState);
        C_ACCENT = com.linkup.linkupmobile.utils.LuTheme.accent(this);
        setContentView(R.layout.activity_settings);
        // Відкриття/закриття — "виїзд справа" без очікувань (раніше чекали до 450 мс на спільну аватарку
        // і по черзі гасили екрани — звідси затримка й "мильний" перехід)
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
        }
        reveal = getIntent().getIntArrayExtra(EXTRA_REVEAL);
        morph = getIntent().getIntArrayExtra(EXTRA_MORPH);
        if (savedInstanceState != null) {
            // вікно перестворене (тема, мова): без повторного розкриття; меню під нами вже немає — закриття плавним згасанням
            restored = true;
            morph = null;
            reveal = null;
        } else if (morph != null && morph.length >= 5) { reveal = null; morphIn(); }
        else { morph = null; revealIn(); }
        host = findViewById(R.id.pageHost);
        com.linkup.linkupmobile.utils.ThemeSwitch.play(this);
        AppPrefs.applyDoodles(findViewById(R.id.settingsRoot));

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.settingsRoot), (v, insets) -> {
            bars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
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
        if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_PAGE)) openAppearance(false);
        else if (startPage != null) openStart(startPage);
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
                root.animate().alpha(0f).scaleX(0.96f).scaleY(0.96f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.ACCEL).withEndAction(this::finish).start();
                return;
            }
        }
        finish();
    }

    // ═════════════ Перетворення з картки меню ═════════════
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
        root.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline o) {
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
        androidx.core.view.OneShotPreDrawListener.add(root, () -> {
            morphPrepare(root);
            applyMorph(root, 0f);
            root.setVisibility(View.VISIBLE);
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
            va.setDuration(com.linkup.linkupmobile.utils.Perf.isLowEnd(this) ? 300 : 360);
            va.setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL);
            va.addUpdateListener(an -> applyMorph(root, (float) an.getAnimatedValue()));
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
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
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(1f, 0f);
        va.setDuration(com.linkup.linkupmobile.utils.Perf.isLowEnd(this) ? 260 : 300);
        va.setInterpolator(new android.view.animation.PathInterpolator(0.3f, 0f, 0.1f, 1f));
        va.addUpdateListener(an -> applyMorph(root, (float) an.getAnimatedValue()));
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator a) {
                root.setVisibility(View.INVISIBLE);
                finish();
            }
        });
        va.start();
    }

    @Override
    public void finish() {
        super.finish();
        //noinspection deprecation
        overridePendingTransition(0, 0);
    }

    // ═════════════ Розкриття з шестерні ═════════════

    public static final String EXTRA_REVEAL = "lu_reveal"; // {x, y, радіус кнопки} у вікні
    private int[] reveal;
    private boolean revealClosing;
    private android.widget.ImageView revealGear;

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
            revealGear = new android.widget.ImageView(this);
            revealGear.setImageResource(R.drawable.lu_ic_gear);
            revealGear.setPadding(dp(11), dp(11), dp(11), dp(11));
            int s = reveal[2] * 2;
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(s, s);
            lp.leftMargin = reveal[0] - reveal[2];
            lp.topMargin = reveal[1] - reveal[2];
            content.addView(revealGear, lp);
        }
        revealGear.animate().cancel();
        revealGear.setRotation(fromRot);
        revealGear.setAlpha(fromA);
        revealGear.animate().rotation(toRot).alpha(toA).setDuration(dur)
                .setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
    }

    private void revealIn() {
        View root = findViewById(R.id.settingsRoot);
        if (reveal == null || root == null) return;
        root.setVisibility(View.INVISIBLE);
        androidx.core.view.OneShotPreDrawListener.add(root, () -> {
            try {
                android.animation.Animator an = android.view.ViewAnimationUtils.createCircularReveal(
                        root, reveal[0], reveal[1], reveal[2], revealMax(root));
                an.setDuration(com.linkup.linkupmobile.utils.Perf.isLowEnd(this) ? 340 : 420);
                an.setInterpolator(new android.view.animation.PathInterpolator(0.25f, 0.6f, 0.1f, 1f));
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
            android.animation.Animator an = android.view.ViewAnimationUtils.createCircularReveal(
                    root, reveal[0], reveal[1], revealMax(root), reveal[2]);
            an.setDuration(com.linkup.linkupmobile.utils.Perf.isLowEnd(this) ? 280 : 320);
            an.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.6f, 1f));
            an.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator a) {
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

    // ═════════════ Сторінки ═════════════

    private static final class Page {
        View root;
        LinearLayout content;
        TextView title;
        ProgressBar progress;
        View skeleton;
        NestedScrollView scroll;
        Runnable onReturn;
    }

    private Page newPage(String title) {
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
        applyInsets(p, bars.bottom);
        com.linkup.linkupmobile.utils.SoftEdges.apply(p.scroll);
        // шапка сторінки — матове скло, що проявляється, коли вміст поїхав під неї (лише вміст своєї сторінки)
        View header = p.root.findViewById(R.id.pageHeader);
        View scrim = p.root.findViewById(R.id.pageScrim);
        com.linkup.linkupmobile.utils.Glass.attach(header, findViewById(R.id.settingsRoot),
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_bar), getColor(R.color.lu_bg_solid))
                        .blur(26).hairline(getColor(R.color.lu_card_edge)),
                on -> {
                    header.setBackground(on ? com.linkup.linkupmobile.utils.Glass.of(header).drawable() : null);
                    scrim.setVisibility(on ? View.GONE : View.VISIBLE);
                })
                .solo(host)
                .alpha(() -> Math.round(255 * Math.min(1f, p.scroll.getScrollY() / (float) dp(24))));
        return p;
    }

    /** Скелет сторінки замість кружечка, поки дані йдуть із сервера. */
    private void showPageSkeleton(Page p) {
        p.progress.setVisibility(View.GONE);
        if (p.skeleton != null) return;
        p.skeleton = com.linkup.linkupmobile.ui.custom.Skeleton.settingsRows(this, 2, 3);
        p.content.addView(p.skeleton, 0);
    }

    private void hidePageSkeleton(Page p) {
        p.progress.setVisibility(View.GONE);
        if (p.skeleton != null) {
            if (p.skeleton.getParent() != null) ((ViewGroup) p.skeleton.getParent()).removeView(p.skeleton);
            p.skeleton = null;
        }
    }

    private void applyInsets(Page p, int bottom) {
        View header = p.root.findViewById(R.id.pageHeader);
        header.setPadding(header.getPaddingLeft(), bars.top + dp(8), header.getPaddingRight(), header.getPaddingBottom());
        p.content.setPadding(p.content.getPaddingLeft(), p.content.getPaddingTop(), p.content.getPaddingRight(), dp(32) + bottom);
        // вміст починається під шапкою, але при прокрутці підʼїжджає під неї й тане під вуаллю
        View scrim = p.root.findViewById(R.id.pageScrim);
        if (scrim.getBackground() == null) scrim.setBackground(com.linkup.linkupmobile.utils.SoftEdges.scrim(getColor(R.color.lu_bg_solid)));
        header.post(() -> {
            int h = header.getHeight();
            if (h <= 0) return;
            p.scroll.setPadding(0, h, 0, 0);
            android.view.ViewGroup.LayoutParams sl = scrim.getLayoutParams();
            sl.height = h + dp(28);
            scrim.setLayoutParams(sl);
            // розмітка з остаточними відступами готова — тепер можна запускати перехід
            androidx.core.view.OneShotPreDrawListener.add(p.scroll, this::startEnterOnce);
        });
    }

    /** Нова сторінка "заїжджає" справа, попередня трохи відступає й гасне. */
    private void push(Page p) {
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
            p.root.animate().translationX(0f).alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
            cascade(p.content, 60);
        }
        if (prev != null) {
            prev.root.animate().translationX(-w * 0.1f).alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE)
                    .withEndAction(() -> { if (stack.peek() != prev) prev.root.setVisibility(View.INVISIBLE); }).start();
        }
    }

    private void pop() {
        if (stack.size() <= 1) return;
        hideKeyboard();
        Page top = stack.pop();
        if (L.t("Оформлення").contentEquals(top.title.getText())) appearanceOpen = false;
        Page prev = stack.peek();
        float w = host.getWidth();
        prev.root.setVisibility(View.VISIBLE);
        prev.root.animate().translationX(0f).alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
        top.root.animate().translationX(w * 0.35f).alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE)
                .withEndAction(() -> host.removeView(top.root)).start();
        if (top == editPageRef) editForm = null;
        if (prev.onReturn != null) prev.onReturn.run();
    }

    /** Картки сторінки з'являються каскадом знизу. */
    private void cascade(LinearLayout content, long baseDelay) {
        for (int i = 0; i < content.getChildCount(); i++) {
            View c = content.getChildAt(i);
            c.setAlpha(0f);
            c.setTranslationY(dp(18));
            c.animate().alpha(1f).translationY(0f).setStartDelay(baseDelay + Math.min(i, 8) * 40L)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
        }
    }

    // ═════════════ Плитка сторінки ═════════════
    // Кожна сторінка відкривається пастельною плиткою свого кольору: великим — поточний стан
    // ("Увімкнено", "2 пристрої", "Українська"), під ним — одне речення, за що відповідає сторінка.

    private static final int H_LILAC = 0, H_MINT = 1, H_SKY = 2, H_PEACH = 3, H_ROSE = 4;

    private int[] heroTone(int t) {
        switch (t) {
            case H_MINT: return new int[]{getColor(R.color.lu_tile_mint), getColor(R.color.lu_tile_mint_ink), getColor(R.color.lu_tile_mint_sub)};
            case H_SKY: return new int[]{getColor(R.color.lu_tile_sky), getColor(R.color.lu_tile_sky_ink), getColor(R.color.lu_tile_sky_sub)};
            case H_PEACH: return new int[]{getColor(R.color.lu_tile_peach), getColor(R.color.lu_tile_peach_ink), getColor(R.color.lu_tile_peach_sub)};
            case H_ROSE: {
                boolean night = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                        == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                return night ? new int[]{0xFF4A2530, 0xFFFFD6DE, 0xFFF2A9B8} : new int[]{0xFFFCE4E8, 0xFF7A1F35, 0xFFA3384F};
            }
            default: return new int[]{getColor(R.color.lu_tile_lilac), getColor(R.color.lu_tile_lilac_ink), getColor(R.color.lu_tile_lilac_sub)};
        }
    }

    /** Плитка на початку сторінки; повертає поле стану, щоб оновити його, коли прийдуть дані. */
    private TextView pageHero(LinearLayout c, int icon, int tone, String state, String desc) {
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
        st.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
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

    private static String plural(int n, String one, String few, String many) {
        int m10 = n % 10, m100 = n % 100;
        String w = m10 == 1 && m100 != 11 ? one : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? few : many;
        return n + " " + w;
    }

    private TextView notifHero, secHero;

    // ═════════════ Будівельні блоки ═════════════

    private LinearLayout card(LinearLayout parent, String section) {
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

    private final class Row {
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
                lp.setMarginStart(dp(62));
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
            title.setText(titleText);
            setSub(subText);
            if (iconRes != 0) {
                icon.setImageResource(iconRes);
                iconBg.setBackground(chip(color));
                icon.setColorFilter(color);
            } else {
                iconBg.setVisibility(View.GONE);
            }
        }

        Row setSub(String s) {
            sub.setVisibility(s == null || s.isEmpty() ? View.GONE : View.VISIBLE);
            sub.setText(s);
            return this;
        }

        Row value(String s) {
            value.setVisibility(s == null ? View.GONE : View.VISIBLE);
            value.setText(s);
            return this;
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
        boolean night = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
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

    private TextView note(LinearLayout parent, String text) {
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

    // ═════════════ Головна сторінка ═════════════

    private void pushRoot() {
        Page p = newPage(L.t("Налаштування"));
        LinearLayout c = p.content;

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
        new Row(acc, R.drawable.lu_ic_nearby, C_GREEN, L.t("Поруч · тест"), L.t("Тестова функція: чат без інтернету через Bluetooth і Wi-Fi"))
                .click(() -> com.linkup.linkupmobile.ui.nearby.NearbyActivity.open(this));
        // LinkUp Premium поки не продаємо: усі його можливості доступні всім (вхід у тарифи прибрано)

        LinearLayout app = card(c, L.t("Застосунок"));
        new Row(app, R.drawable.lu_ic_palette, C_PINK, L.t("Оформлення"), L.t("Тема, колір, фон чатів")).click(this::openAppearance);
        new Row(app, R.drawable.lu_ic_globe, C_TEAL, L.t("Мова"), null).value(L.name()).click(this::openLanguage);
        new Row(app, R.drawable.lu_ic_shield, C_GREEN, L.t("Конфіденційність і безпека"), L.t("Код-пароль, хто бачить і пише")).click(this::openSecurity);
        new Row(app, R.drawable.lu_ic_download, C_TEAL, L.t("Пам'ять і дані"), L.t("Кеш фото, голосових і файлів")).click(this::openStorage);
        new Row(app, R.drawable.lu_ic_trophy, C_GOLD, L.t("Мої тотеми"), L.t("Колекція і рекорди ланцюжків")).click(this::openTotems);
        new Row(app, R.drawable.lu_ic_robot, C_BLUE, L.t("Мої боти"), L.t("Створення й налаштування ботів")).click(this::openBots);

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
        g.setShape(GradientDrawable.OVAL);
        g.setColor((color & 0x00FFFFFF) | 0x26000000);
        g.setStroke(dp(3), color);
        return g;
    }

    private void bindAvatar(ImageView iv, TextView letter, String url, String name) {
        if (isDestroyed()) return;
        letter.setVisibility(View.GONE);
        if (url != null && !url.isEmpty()) {
            Glide.with(this).load(url).placeholder(R.drawable.lu_avatar_placeholder).circleCrop().into(iv);
        } else {
            iv.setImageResource(R.drawable.lu_avatar_placeholder);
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
                if (editForm != null && !editForm.filled) editForm.fill();
                openPendingPage();
            }
        }, err -> { });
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
                        new com.linkup.linkupmobile.data.repository.ChatRepository().deleteAccount(null, pass ? v[1] : null,
                                new com.linkup.linkupmobile.data.repository.ChatRepository.ActionCallback() {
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
        if (sm.switchedToOther) { com.linkup.linkupmobile.utils.Accounts.relaunch(this, null, 600); return; }
        Intent i = new Intent(this, LoginActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(i);
        finish();
    }

    // ═════════════ LinkUp Premium (billing) ═════════════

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
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), r -> {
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
                premium ? new int[]{0xFFF6D365, 0xFFE58E26} : new int[]{com.linkup.linkupmobile.utils.LuTheme.accentEnd(this), C_ACCENT});
        bg.setCornerRadius(dp(24));
        hero.setBackground(bg);
        hero.setPadding(dp(18), dp(22), dp(18), dp(18));
        hero.setElevation(dp(6));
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
        android.animation.ObjectAnimator bob = android.animation.ObjectAnimator.ofFloat(crown, View.TRANSLATION_Y, 0, -dp(4));
        bob.setDuration(1600);
        bob.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        bob.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        bob.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        if (!com.linkup.linkupmobile.utils.Perf.isLowEnd(this)) {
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
        head.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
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
                    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(used >= limit ? C_RED : C_ACCENT));
                    bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x33808080));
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
        com.google.gson.JsonArray lims = EdgeClient.arr(plans, "limits");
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
        com.google.gson.JsonArray ps = EdgeClient.arr(plans, "plans");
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
                            x.title.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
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
                pay.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
        b.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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

    // ═════════════ Оформлення профілю (Premium) ═════════════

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
        android.widget.GridLayout grid = new android.widget.GridLayout(this);
        grid.setColumnCount(7);
        grid.setPadding(dp(6), dp(6), dp(6), dp(6));
        emojiCard.addView(grid);
        List<TextView> emojiViews = new ArrayList<>();
        List<String> emojis = new ArrayList<>();
        emojis.add(null);
        emojis.addAll(com.linkup.linkupmobile.ui.custom.LuVector.statusChoices(this));
        for (String e : emojis) {
            TextView t = new TextView(this);
            android.graphics.drawable.Drawable vd = e == null ? null : com.linkup.linkupmobile.ui.custom.LuVector.status(this, e, C_ACCENT);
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
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
            lp.width = dp(42);
            lp.height = dp(42);
            lp.setMargins(dp(2), dp(2), dp(2), dp(2));
            t.setLayoutParams(lp);
            t.setTag(e);
            t.setOnClickListener(v -> {
                st.emojiStatus = e;
                for (TextView x : emojiViews) markEmoji(x, java.util.Objects.equals(x.getTag(), st.emojiStatus));
                apply.run();
                pop(v);
            });
            emojiViews.add(t);
            grid.addView(t);
        }
        for (TextView x : emojiViews) markEmoji(x, java.util.Objects.equals(x.getTag(), st.emojiStatus));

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
            title.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(24)});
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
        addLink.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
        save.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        save.setBackgroundResource(R.drawable.lu_btn_cta);
        save.setElevation(dp(6));
        saveBox.addView(save, new FrameLayout.LayoutParams(-1, -1));
        ProgressBar sp = new ProgressBar(this);
        sp.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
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
            Object payload = st.isEmpty() ? com.google.gson.JsonNull.INSTANCE : st.toJson();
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
            }, this::toast, "style", com.google.gson.JsonNull.INSTANCE);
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
                com.linkup.linkupmobile.utils.LuFont.extrabold(), getColor(R.color.lu_text_primary));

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
        android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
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
                android.graphics.Typeface tf = ProfileDecor.font(this, id);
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
                v.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start()).start();
    }

    // ═════════════ Редагування профілю ═════════════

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
            tag.setOnFocusChangeListener((x, f) -> tagField.setActivated(f));

            about.addTextChangedListener(simpleWatcher(s -> counter.setText(s.length() + " / 160")));
            tag.addTextChangedListener(simpleWatcher(s -> scheduleTagCheck()));
            // ім'я — літери (латиниця, кирилиця), цифри, кілька знаків; тег — латиниця, цифри, _ . -
            first.setFilters(com.linkup.linkupmobile.utils.NameRules.nameFilters());
            last.setFilters(com.linkup.linkupmobile.utils.NameRules.nameFilters());
            tag.setFilters(com.linkup.linkupmobile.utils.NameRules.tagFilters());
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
            bindAvatar(avatar, new TextView(SettingsActivity.this), avatarUrl, f);
            if (bannerUrl != null && !bannerUrl.isEmpty()) Glide.with(SettingsActivity.this).load(bannerUrl).centerCrop().into(banner);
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
                            dot.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start()).start();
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
                        if (i == 0) photoPick.launch(new androidx.activity.result.PickVisualMediaRequest.Builder()
                                .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
                        else if (i == 1) openCamera();
                        else gifLauncher.launch("image/gif");
                    });
        }

        /** Обрізка вибраного фото (екран у стилі LinkUp). */
        void crop(Uri uri) {
            boolean b = "banner".equals(cropTarget);
            com.canhub.cropper.CropImageOptions o = b
                    ? com.linkup.linkupmobile.utils.CropStyle.banner(SettingsActivity.this)
                    : com.linkup.linkupmobile.utils.CropStyle.avatar(SettingsActivity.this);
            cropLauncher.launch(new CropImageContractOptions(uri, o));
        }

        void onGifPicked(Uri uri) {
            boolean isBanner = "banner".equals(cropTarget);
            ImageView target = isBanner ? banner : avatar;
            if (isBanner) Glide.with(SettingsActivity.this).asGif().load(uri).centerCrop().into(target);
            else Glide.with(SettingsActivity.this).asGif().load(uri).circleCrop().into(target);
            if (!isBanner) avatarProgress.setVisibility(View.VISIBLE);
            else banner.setAlpha(0.6f);
            SettingsRepository.uploadRaw(SettingsActivity.this, uri, "image/gif", isBanner ? "banner.gif" : "avatar.gif", url -> {
                if (isBanner) { bannerUrl = url; banner.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start(); }
                else { avatarUrl = url; avatarProgress.setVisibility(View.GONE); }
            }, err -> {
                avatarProgress.setVisibility(View.GONE);
                banner.setAlpha(1f);
                toast(L.t("Не вдалося завантажити GIF: ") + err);
            });
        }

        void pickStill(String target) {
            cropTarget = target;
            CropImageOptions o = com.linkup.linkupmobile.utils.CropStyle.avatar(SettingsActivity.this);
            if ("banner".equals(target)) {
                o.aspectRatioX = 3;
                o.aspectRatioY = 1;
                o.cropShape = com.canhub.cropper.CropImageView.CropShape.RECTANGLE;
            } else {
                o.aspectRatioX = 1;
                o.aspectRatioY = 1;
                o.cropShape = com.canhub.cropper.CropImageView.CropShape.OVAL;
            }
            o.fixAspectRatio = true;
            cropLauncher.launch(new CropImageContractOptions(null, o));
        }

        void onAvatarPicked(Uri uri) {
            Glide.with(SettingsActivity.this).load(uri).circleCrop().into(avatar);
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
                banner.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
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
            String t = tag.getText().toString().trim().toLowerCase();
            String cur = nz(str(me, "link_tag")).toLowerCase();
            if (t.isEmpty()) { tagState = "empty"; showTagStatus(); return; }
            if (t.equals(cur)) { tagState = "same"; showTagStatus(); return; }
            if (t.length() < 2 || !com.linkup.linkupmobile.utils.NameRules.validTag(t)) { tagState = "invalid"; showTagStatus(); return; }
            tagState = "checking";
            showTagStatus();
            tagCheck = () -> SettingsRepository.profile("check-tag", r -> {
                if (!t.equals(tag.getText().toString().trim().toLowerCase())) return;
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
            String f = com.linkup.linkupmobile.utils.NameRules.clean(first.getText().toString());
            if (f.isEmpty()) {
                showError(L.t("Вкажіть ім'я"));
                shake(first);
                return;
            }
            if (!com.linkup.linkupmobile.utils.NameRules.validName(f, false)
                    || !com.linkup.linkupmobile.utils.NameRules.validName(last.getText().toString(), true)) {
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
            String t = tag.getText().toString().trim().toLowerCase();
            SettingsRepository.profile("update", r -> SettingsRepository.profile("update-identity", r2 -> {
                busy(false);
                toast(L.t("Профіль збережено"));
                com.linkup.linkupmobile.utils.Celebrations.setMyBirthday(SettingsActivity.this, birthIso);
                loadMe();
                pop();
            }, err -> {
                busy(false);
                showError(err);
            }, "linkTag", t.isEmpty() ? null : t, "auraColor", aura), err -> {
                busy(false);
                showError(err);
            }, "firstName", f,
                    "lastName", com.linkup.linkupmobile.utils.NameRules.clean(last.getText().toString()),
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

    // ═════════════ Сповіщення ═════════════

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
                    if (on) com.linkup.linkupmobile.utils.UiSounds.play(this, com.linkup.linkupmobile.utils.UiSounds.RECEIVE);
                });

        LinearLayout sys = card(c, L.t("Система"));
        new Row(sys, R.drawable.lu_ic_info, C_ORANGE, L.t("Не приходять сповіщення?"), L.t("Перевірити дозволи, автозапуск і надіслати тестове"))
                .click(() -> com.linkup.linkupmobile.utils.PushHealth.check(this, true));
        new Row(sys, R.drawable.lu_ic_info, C_GRAY, L.t("Системні налаштування"), L.t("Канали, екран блокування, «Не турбувати»"))
                .click(() -> {
                    Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                    i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
                    try { startActivity(i); } catch (Exception e) { toast(L.t("Не вдалося відкрити налаштування")); }
                });
        note(c, L.t("Ці налаштування діють на цьому телефоні. Вимкнути звук окремого чату можна в його профілі."));
        push(p);
    }

    private android.media.MediaPlayer melodyPlayer;

    private void playMelody(int n) {
        try {
            if (melodyPlayer != null) melodyPlayer.release();
            melodyPlayer = android.media.MediaPlayer.create(this, AppPrefs.melodyRes(this, n));
            if (melodyPlayer != null) {
                melodyPlayer.setOnCompletionListener(android.media.MediaPlayer::release);
                melodyPlayer.start();
            }
        } catch (Exception ignored) { }
    }

    private void setEnabledRow(Row r, boolean enabled) {
        r.v.animate().alpha(enabled ? 1f : 0.45f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        r.v.setEnabled(enabled);
        r.sw.setEnabled(enabled);
    }

    // ═════════════ Оформлення ═════════════

    private static final String STATE_PAGE = "lu_settings_page";
    private static final String STATE_ONLY = "lu_settings_only";
    private boolean appearanceOpen = false;

    private final ActivityResultLauncher<String> wallpaperLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) importWallpaper(uri);
            });
    private Runnable appearanceRefresh;

    private void openAppearance() { openAppearance(true); }

    private void openAppearance(boolean animate) {
        appearanceOpen = true;
        Page p = newPage(L.t("Оформлення"));
        LinearLayout c = p.content;

        // ── Живий перегляд ──
        androidx.cardview.widget.CardView preview = new androidx.cardview.widget.CardView(this);
        preview.setRadius(dp(24));
        preview.setCardElevation(dp(4));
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
        View av = new View(this);
        av.setBackgroundResource(R.drawable.lu_avatar_placeholder);
        head.addView(av, new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView pn = new TextView(this);
        pn.setText(L.t("Олена"));
        pn.setTextColor(getColor(R.color.lu_text_primary));
        pn.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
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
        cap.setText(L.t("Повідомлення"));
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
        com.linkup.linkupmobile.utils.Glass.attach(head, pv,
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_bar), getColor(R.color.lu_header_glass))
                        .blur(18).corners(0, 0, dp(28), dp(28)).edge(getColor(R.color.lu_card_edge), 0), null);
        com.linkup.linkupmobile.utils.Glass.attach(cap, pv,
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(14).corners(dp(26)).edge(getColor(R.color.lu_card_edge), 0), null);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.topMargin = dp(6);
        c.addView(preview, plp);
        appearanceRefresh = () -> {
            int sp = AppPrefs.textSize(this);
            in.setTextSize(sp);
            out.setTextSize(sp);
            com.linkup.linkupmobile.utils.LuTheme.applyChatBackground(pv);
        };
        appearanceRefresh.run();

        // ── Тема ──
        LinearLayout themeCard = card(c, L.t("Тема"));
        LinearLayout modes = new LinearLayout(this);
        modes.setPadding(dp(8), dp(10), dp(8), dp(10));
        themeCard.addView(modes);
        String[][] modeDefs = {{com.linkup.linkupmobile.utils.LuTheme.MODE_LIGHT, L.t("Світла")},
                {com.linkup.linkupmobile.utils.LuTheme.MODE_DARK, L.t("Темна")},
                {com.linkup.linkupmobile.utils.LuTheme.MODE_SYSTEM, L.t("Як у системі")}};
        String curMode = com.linkup.linkupmobile.utils.LuTheme.mode(this);
        List<View> modeCards = new ArrayList<>();
        for (String[] m : modeDefs) {
            View card = modeCard(m[0], m[1], m[0].equals(curMode));
            modeCards.add(card);
            card.setOnClickListener(v -> {
                if (m[0].equals(com.linkup.linkupmobile.utils.LuTheme.mode(this))) return;
                pop(v);
                // Якщо вигляд не зміниться («Темна» → «Як у системі» при темній системі тощо), AppCompat
                // вікна не перестворює — тоді просто зберігаємо вибір і перемальовуємо позначку тут.
                boolean sysDark = (android.content.res.Resources.getSystem().getConfiguration().uiMode
                        & android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES;
                boolean willDark = com.linkup.linkupmobile.utils.LuTheme.MODE_DARK.equals(m[0])
                        || (com.linkup.linkupmobile.utils.LuTheme.MODE_SYSTEM.equals(m[0]) && sysDark);
                if (willDark == com.linkup.linkupmobile.utils.LuTheme.isDark(this)) {
                    com.linkup.linkupmobile.utils.LuTheme.setMode(this, m[0]);
                    for (int k = 0; k < modeCards.size(); k++) markModeCard(modeCards.get(k), modeDefs[k][0].equals(m[0]));
                    return;
                }
                // AppCompat сам перестворить усі вікна з новою темою; ця сторінка відкриється знову
                // без очікувань: знімок і перемикання — у той самий кадр, що й натискання
                com.linkup.linkupmobile.utils.ThemeSwitch.capture(this, v); // нова тема проступить колом із цієї кнопки
                com.linkup.linkupmobile.utils.LuTheme.setMode(this, m[0]);
            });
            modes.addView(card, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        boolean glassOk = com.linkup.linkupmobile.utils.Glass.supported();
        Row glassRow = new Row(themeCard, R.drawable.lu_ic_glass, C_BLUE, L.t("Матове скло"),
                glassOk ? L.t("Розмиття під шапками, полем вводу й меню") : L.t("Потрібен Android 12 або новіший"))
                .toggle(glassOk && com.linkup.linkupmobile.utils.Glass.wanted(this),
                        on -> com.linkup.linkupmobile.utils.Glass.setEnabled(this, on));
        if (!glassOk) {
            glassRow.v.setEnabled(false);
            glassRow.sw.setEnabled(false);
            glassRow.v.setAlpha(0.55f);
        }

        // ── Акцентний колір ──
        LinearLayout accCard = card(c, L.t("Акцентний колір"));
        android.widget.GridLayout grid = new android.widget.GridLayout(this);
        grid.setColumnCount(7);
        grid.setPadding(dp(8), dp(10), dp(8), dp(10));
        accCard.addView(grid);
        int curAcc = com.linkup.linkupmobile.utils.LuTheme.accentIndex(this);
        for (int i = 0; i < com.linkup.linkupmobile.utils.LuTheme.ACCENT_COLORS.length; i++) {
            final int idx = i;
            int col = com.linkup.linkupmobile.utils.LuTheme.ACCENT_COLORS[i];
            FrameLayout ring = new FrameLayout(this);
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams();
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
                if (idx == com.linkup.linkupmobile.utils.LuTheme.accentIndex(this)) return;
                pop(v);
                com.linkup.linkupmobile.utils.LuTheme.setAccent(this, idx);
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
        quick.value(com.linkup.linkupmobile.utils.AppPrefs.quickReaction(this));
        quick.click(() -> {
            java.util.List<String> all = com.linkup.linkupmobile.ui.custom.LuVector.reactions(this);
            String[] opts = all.toArray(new String[0]);
            int sel = all.indexOf(com.linkup.linkupmobile.utils.AppPrefs.quickReaction(this));
            emojiChoice(L.t("Швидка реакція"), L.t("Ставиться подвійним тапом по повідомленню"), opts, sel, i -> {
                com.linkup.linkupmobile.utils.AppPrefs.setQuickReaction(this, opts[i]);
                quick.value(opts[i]);
            });
        });
        new Row(chatCard, R.drawable.lu_ic_globe, C_TEAL, L.t("Прев'ю посилань"), L.t("Заголовок і картинка сайту під посиланням"))
                .toggle(com.linkup.linkupmobile.ui.chat.LinkPreview.enabled(this),
                        on -> AppPrefs.put(this, com.linkup.linkupmobile.ui.chat.LinkPreview.PREF, on));

        LinearLayout bgCard = card(c, L.t("Фон чату"));
        LinearLayout tiles = chipRow(bgCard);
        List<View> tileViews = new ArrayList<>();
        List<String> values = new ArrayList<>();
        values.add(com.linkup.linkupmobile.utils.LuTheme.BG_AURORA);
        for (String s : com.linkup.linkupmobile.utils.LuTheme.SOLID_BGS) values.add(s);
        values.add(com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM);
        Row blurRow = null;
        SeekBar blurBar = new SeekBar(this);
        Runnable[] markTiles = new Runnable[1];
        for (String v : values) {
            View t = bgTile(v);
            tiles.addView(t);
            tileViews.add(t);
            if (com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM.equals(v)) customTile = t;
            t.setOnClickListener(x -> {
                pop(x);
                if (com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM.equals(v)) {
                    // свої шпалери вже є, але зараз обрано інший фон — просто повертаємо їх;
                    // якщо вони вже обрані (або ще немає) — відкриваємо галерею, щоб замінити
                    boolean has = com.linkup.linkupmobile.utils.LuTheme.wallpaperFile(this).exists();
                    boolean active = com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM.equals(com.linkup.linkupmobile.utils.LuTheme.chatBg(this));
                    if (!has || active) { wallpaperLauncher.launch("image/*"); return; }
                }
                com.linkup.linkupmobile.utils.LuTheme.setChatBg(this, v);
                markTiles[0].run();
                appearanceRefresh.run();
            });
        }
        Row blur = new Row(bgCard, R.drawable.lu_ic_wallpaper, C_PURPLE, L.t("Розмиття шпалер"), null).noChevron();
        blur.value(com.linkup.linkupmobile.utils.LuTheme.blur(this) + " px");
        blurBar.setMax(25);
        blurBar.setProgress(com.linkup.linkupmobile.utils.LuTheme.blur(this));
        tintSeek(blurBar);
        LinearLayout.LayoutParams bl2 = new LinearLayout.LayoutParams(-1, dp(40));
        bl2.setMargins(dp(50), 0, dp(14), dp(8));
        bgCard.addView(blurBar, bl2);
        blurBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int v, boolean user) { blur.value(v + " px"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) {
                com.linkup.linkupmobile.utils.LuTheme.setBlur(SettingsActivity.this, s.getProgress());
                appearanceRefresh.run();
            }
        });
        markTiles[0] = () -> {
            String cur = com.linkup.linkupmobile.utils.LuTheme.chatBg(this);
            for (int i = 0; i < tileViews.size(); i++) setTileSelected(tileViews.get(i), values.get(i).equalsIgnoreCase(cur));
            boolean custom = com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM.equals(cur);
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
                .toggle(com.linkup.linkupmobile.utils.Celebrations.enabled(this),
                        on -> AppPrefs.put(this, com.linkup.linkupmobile.utils.Celebrations.PREF_ENABLED, on));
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

    private Runnable appearanceTiles;
    /** Плитка «свої шпалери» — після вибору нового фото показує його одразу, без перевідкриття сторінки. */
    private View customTile;

    private void refreshCustomTile() {
        if (!(customTile instanceof FrameLayout)) return;
        FrameLayout f = (FrameLayout) customTile;
        View fresh = bgTile(com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM);
        if (!(fresh instanceof FrameLayout)) return;
        java.util.List<View> kids = new java.util.ArrayList<>();
        FrameLayout ff = (FrameLayout) fresh;
        while (ff.getChildCount() > 0) { View k = ff.getChildAt(0); ff.removeViewAt(0); kids.add(k); }
        f.removeAllViews();
        for (View k : kids) f.addView(k);
    }

    private void importWallpaper(Uri uri) {
        new Thread(() -> {
            boolean ok = false;
            try (java.io.InputStream inS = getContentResolver().openInputStream(uri)) {
                android.graphics.Bitmap b = com.linkup.linkupmobile.utils.Perf.decode(this, uri, 1600);
                if (b != null) {
                    int max = 1600;
                    float k = Math.min(1f, (float) max / Math.max(b.getWidth(), b.getHeight()));
                    if (k < 1f) b = android.graphics.Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
                    try (java.io.FileOutputStream fo = new java.io.FileOutputStream(com.linkup.linkupmobile.utils.LuTheme.wallpaperFile(this))) {
                        b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, fo);
                        ok = true;
                    }
                }
            } catch (Exception ignored) { }
            final boolean done = ok;
            runOnUiThread(() -> {
                if (!done) { toast(L.t("Не вдалося відкрити зображення")); return; }
                com.linkup.linkupmobile.utils.LuTheme.setChatBg(this, com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM);
                refreshCustomTile();
                if (appearanceTiles != null) appearanceTiles.run();
                if (appearanceRefresh != null) appearanceRefresh.run();
                toast(L.t("Шпалери встановлено"));
            });
        }).start();
    }

    private void tintSeek(SeekBar bar) {
        bar.setProgressTintList(android.content.res.ColorStateList.valueOf(C_ACCENT));
        bar.setThumbTintList(android.content.res.ColorStateList.valueOf(C_ACCENT));
        bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x33808080));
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
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
        androidx.cardview.widget.CardView inner = new androidx.cardview.widget.CardView(this);
        inner.setRadius(dp(12));
        inner.setCardElevation(0);
        f.addView(inner, new FrameLayout.LayoutParams(-1, -1));
        if (com.linkup.linkupmobile.utils.LuTheme.BG_AURORA.equals(v)) {
            View g = new View(this);
            g.setBackgroundResource(R.drawable.lu_bg_app);
            inner.addView(g, new FrameLayout.LayoutParams(-1, -1));
            View d = new View(this);
            d.setBackgroundResource(R.drawable.lu_doodles_tiled);
            inner.addView(d, new FrameLayout.LayoutParams(-1, -1));
        } else if (com.linkup.linkupmobile.utils.LuTheme.BG_CUSTOM.equals(v)) {
            inner.setCardBackgroundColor(getColor(R.color.lu_k_0a));
            ImageView img = new ImageView(this);
            java.io.File wf = com.linkup.linkupmobile.utils.LuTheme.wallpaperFile(this);
            if (wf.exists()) {
                img.setScaleType(ImageView.ScaleType.CENTER_CROP);
                Glide.with(this).load(wf).skipMemoryCache(true)
                        .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE).into(img);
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

    // ═════════════ Мова ═════════════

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
        androidx.cardview.widget.CardView preview = new androidx.cardview.widget.CardView(this);
        preview.setRadius(dp(24));
        preview.setCardElevation(dp(4));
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
        View av = new View(this);
        av.setBackgroundResource(R.drawable.lu_avatar_placeholder);
        head.addView(av, new LinearLayout.LayoutParams(dp(32), dp(32)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        TextView pn = new TextView(this);
        pn.setTextColor(getColor(R.color.lu_text_primary));
        pn.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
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
        com.linkup.linkupmobile.utils.LuTheme.applyChatBackground(pv);

        // ── Список мов ──
        LinearLayout list = card(c, L.t("Мова інтерфейсу"));
        Row[] rows = new Row[L.CODES.length];

        // ── Кнопка застосування (з'являється, коли обрано іншу мову) ──
        FrameLayout applyBox = new FrameLayout(this);
        TextView apply = new TextView(this);
        apply.setGravity(Gravity.CENTER);
        apply.setTextSize(15.5f);
        apply.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
            cap.setText(L.peek(code, "Повідомлення"));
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
                    bar.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
                } else {
                    bar.setTag("hiding");
                    bar.animate().alpha(0f).translationY(dp(40)).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.ACCEL).withEndAction(() -> {
                                if ("hiding".equals(bar.getTag())) { bar.setVisibility(View.GONE); sp.setVisibility(View.GONE); bar.setTag(null); }
                            }).start();
                }
            }
        };

        for (int i = 0; i < L.CODES.length; i++) {
            final int idx = i;
            Row r = new Row(list, R.drawable.lu_ic_globe, C_ACCENT, L.NAMES[i], L.REGIONS[i]).noChevron();
            r.icon.setVisibility(View.GONE);
            r.iconBg.setBackground(null);
            r.iconBg.addView(flagView(i), new FrameLayout.LayoutParams(dp(30), dp(21), Gravity.CENTER));
            r.value("✓");
            r.value.setTextColor(C_ACCENT);
            r.value.setTextSize(18f);
            r.value.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            r.click(() -> {
                if (sel[0] == idx) return;
                sel[0] = idx;
                refresh.run();
                preview.animate().cancel();
                preview.setScaleX(0.98f);
                preview.setScaleY(0.98f);
                preview.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
            });
            rows[i] = r;
        }

        // плаваюча панель унизу сторінки: кнопка + підпис, над смужкою жестів; список під нею не ховається
        LinearLayout floatBar = new LinearLayout(this);
        floatBar.setOrientation(LinearLayout.VERTICAL);
        floatBar.setClipToPadding(false);
        floatBar.setPadding(dp(16), dp(10), dp(16), dp(12) + bars.bottom);
        floatBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{getColor(R.color.lu_bg_solid), getColor(R.color.lu_bg_solid), (getColor(R.color.lu_bg_solid) & 0x00FFFFFF)}));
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
                    com.linkup.linkupmobile.ui.main.MainActivity.class, SettingsActivity.class), 140);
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

    // ═════════════ Конфіденційність і безпека ═════════════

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
        boolean hw = com.linkup.linkupmobile.ui.auth.PinLockActivity.bioHardware(this);
        boolean ready = com.linkup.linkupmobile.ui.auth.PinLockActivity.bioAvailable(this);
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
            rowBio.v.setOnClickListener(x -> com.linkup.linkupmobile.ui.auth.PinLockActivity.openBioSettings(this));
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
            com.linkup.linkupmobile.ui.auth.PinLockActivity.confirmBio(this, L.t("Підтвердьте відбиток"), L.t("Скасувати"), () -> {
                AppPrefs.put(this, "app_lock_bio", true);
                toast(L.t("Тепер LinkUp можна відкрити відбитком або обличчям"));
            }, () -> rowBio.sw.setChecked(false, true));
        });
    }

    /** Щойно ввімкнули код-пароль — одразу запропонувати відбиток. */
    private void offerBio() {
        if (!com.linkup.linkupmobile.ui.auth.PinLockActivity.bioAvailable(this) || AppPrefs.bool(this, "app_lock_bio", false)) return;
        choice(L.t("Відбиток пальця / обличчя"), L.t("Відкривати LinkUp відбитком замість коду? Код-пароль усе одно лишається запасним варіантом."),
                new String[]{L.t("Увімкнути"), L.t("Не зараз")}, -1, -1, i -> {
                    if (i != 0) return;
                    com.linkup.linkupmobile.ui.auth.PinLockActivity.confirmBio(this, L.t("Підтвердьте відбиток"), L.t("Скасувати"), () -> {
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
        java.util.List<String> opts = new java.util.ArrayList<>();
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

    // ═════════════ Підключити комп'ютер (QR) ═════════════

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
        h.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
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
            n.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
        scan.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), res -> {
                if (res.getResultCode() == RESULT_OK && res.getData() != null)
                    approveDesktopQr(res.getData().getStringExtra(QrScanActivity.EXTRA_QR));
            });

    private void scanDesktopQr() {
        qrLauncher.launch(new Intent(this, QrScanActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private static final java.util.regex.Pattern QR_UUID =
            java.util.regex.Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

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
            String e = err.toLowerCase(java.util.Locale.ROOT);
            Toast.makeText(this, e.contains("expired") || e.contains("used") ? L.t("Код застарів — оновіть його на комп'ютері")
                    : e.contains("invalid") ? L.t("Це не код входу LinkUp") : L.t("Не вдалося підключити комп'ютер"), Toast.LENGTH_LONG).show();
        }, "token", raw);
    }

    // ═════════════ Пам'ять і дані ═════════════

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
        total.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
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
        refresh[0] = () -> com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
            java.io.File glide = com.bumptech.glide.Glide.getPhotoCacheDir(this);
            java.io.File chats = new java.io.File(getCacheDir(), "lu_cache");
            long media = dirSize(glide), chat = dirSize(chats);
            long all = dirSize(getCacheDir()) + dirSize(getExternalCacheDir());
            long other = Math.max(0, all - media - chat);
            long[] v = {media, other, chat};
            runOnUiThread(() -> {
                if (isFinishing()) return;
                total.setText(android.text.format.Formatter.formatShortFileSize(this, all));
                for (int i = 0; i < 3; i++) {
                    rows[i].value(android.text.format.Formatter.formatShortFileSize(this, v[i]));
                    LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) segs[i].getLayoutParams();
                    lp.weight = all > 0 ? Math.max(v[i] > 0 ? 0.02f : 0f, v[i] / (float) all) : 0f;
                    segs[i].setLayoutParams(lp);
                }
            });
        });
        LinearLayout act = card(c, L.t("Очищення"));
        new Row(act, R.drawable.lu_ic_gallery, C_PINK, L.t("Очистити фото й відео"), L.t("Знову завантажаться, коли відкриєте")).click(() ->
                confirm(L.t("Очистити фото й відео?"), L.t("Повідомлення лишаються, а фото знову завантажаться, коли відкриєте."), L.t("Очистити"), true, () -> {
                    com.bumptech.glide.Glide.get(this).clearMemory();
                    com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
                        com.bumptech.glide.Glide.get(getApplicationContext()).clearDiskCache();
                        runOnUiThread(() -> { Toast.makeText(this, L.t("Очищено"), Toast.LENGTH_SHORT).show(); refresh[0].run(); });
                    });
                }));
        new Row(act, R.drawable.lu_ic_delete, C_ORANGE, L.t("Очистити голосові й файли"), L.t("Збережені на телефоні копії")).click(() ->
                confirm(L.t("Очистити голосові й файли?"), L.t("Повідомлення лишаються — файли знову завантажаться, коли відкриєте."), L.t("Очистити"), true, () ->
                        com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
                            java.io.File glide = com.bumptech.glide.Glide.getPhotoCacheDir(this);
                            java.io.File chats = new java.io.File(getCacheDir(), "lu_cache");
                            java.io.File[] fs = getCacheDir().listFiles();
                            if (fs != null) for (java.io.File f : fs) {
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

    private static long dirSize(java.io.File f) {
        if (f == null || !f.exists()) return 0;
        if (f.isFile()) return f.length();
        long s = 0;
        java.io.File[] fs = f.listFiles();
        if (fs != null) for (java.io.File x : fs) s += dirSize(x);
        return s;
    }

    private static void deleteTree(java.io.File f) {
        if (f == null || !f.exists()) return;
        java.io.File[] fs = f.isDirectory() ? f.listFiles() : null;
        if (fs != null) for (java.io.File x : fs) deleteTree(x);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    // ═════════════ Мої тотеми ═════════════

    private void openTotems() {
        Page p = newPage(L.t("Мої тотеми"));
        showPageSkeleton(p);
        push(p);
        new com.linkup.linkupmobile.data.repository.ChatRepository().cachedChats(new com.linkup.linkupmobile.data.repository.ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<com.linkup.linkupmobile.data.model.Chat> chats) { runOnUiThread(() -> fillTotems(p, chats)); }
            @Override public void onError(String message) { runOnUiThread(() -> fillTotems(p, new ArrayList<>())); }
        });
    }

    private void fillTotems(Page p, List<com.linkup.linkupmobile.data.model.Chat> chats) {
        if (isFinishing()) return;
        hidePageSkeleton(p);
        LinearLayout c = p.content;
        final class E { String id, name; com.linkup.linkupmobile.data.model.Streak s; }
        List<E> list = new ArrayList<>();
        int hatched = 0, best = 0, days = 0;
        for (com.linkup.linkupmobile.data.model.Chat ch : chats) {
            if (ch == null || ch.getId() == null) continue;
            com.linkup.linkupmobile.data.model.Streak s = ch.getStreak() != null ? ch.getStreak()
                    : com.linkup.linkupmobile.data.repository.ChatRepository.STREAKS.get(ch.getId());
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
        java.util.Collections.sort(list, (x, y) -> {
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
            n.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
            n.setTextColor(getColor(R.color.lu_text_primary));
            t.addView(n);
            TextView l = new TextView(this);
            l.setText(m[i][1]);
            l.setTextSize(12f);
            l.setTextColor(getColor(R.color.lu_text_secondary));
            t.addView(l);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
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
            com.linkup.linkupmobile.ui.custom.TotemView tv = new com.linkup.linkupmobile.ui.custom.TotemView(this);
            tv.set(e.s, !com.linkup.linkupmobile.utils.Perf.isLowEnd(this));
            cell.addView(tv, new LinearLayout.LayoutParams(dp(72), dp(72)));
            TextView nm = new TextView(this);
            nm.setText(e.s.hatched() && e.s.totemName != null && !e.s.totemName.isEmpty() ? e.s.totemName : e.name);
            nm.setTextSize(15f);
            nm.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
            nm.setTextColor(getColor(R.color.lu_text_primary));
            nm.setSingleLine(true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setGravity(Gravity.CENTER);
            nm.setPadding(0, dp(6), 0, 0);
            cell.addView(nm);
            TextView sub = new TextView(this);
            String withWho = e.s.hatched() && e.s.totemName != null && !e.s.totemName.isEmpty() ? e.name + " · " : "";
            sub.setText(withWho + (e.s.visible() ? "🔥 " + e.s.streak : (e.s.hatched() ? L.t("рекорд") + " " + e.s.best : L.t("яйце"))));
            sub.setTextSize(12f);
            sub.setTextColor(getColor(R.color.lu_text_secondary));
            sub.setSingleLine(true);
            sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
            sub.setGravity(Gravity.CENTER);
            cell.addView(sub);
            cell.setOnClickListener(v -> com.linkup.linkupmobile.ui.chat.TotemSheet.show(this, e.id, e.s, e.name, s2 -> { }));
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
                row.value(L.t("Завершити"));
                row.value.setTextColor(C_RED);
                row.noChevron();
                row.click(() -> confirm(L.t("Завершити сеанс?"), deviceName(str(s, "device_info")) + L.t(" вийде з акаунта."), L.t("Завершити"), true,
                        () -> SettingsRepository.call(EdgeClient.FN_AUTH, "revoke-session", x -> {
                            row.v.animate().alpha(0f).translationX(dp(40)).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).withEndAction(() -> {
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
            all.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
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
        String s = info != null ? info.toLowerCase() : "";
        return s.contains("android") || s.contains("iphone") || s.contains("ios") ? R.drawable.lu_ic_phone_device : R.drawable.lu_ic_laptop;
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
            com.google.gson.JsonArray users = EdgeClient.arr(r, "users");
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
                    if (!isDestroyed()) Glide.with(this).load(av).circleCrop().into(row.icon);
                }
                row.noChevron();
                row.value(L.t("Розблокувати"));
                row.value.setTextColor(C_ACCENT);
                row.click(() -> SettingsRepository.call(EdgeClient.FN_CHAT, "unblock-user", x -> {
                    row.v.animate().alpha(0f).translationX(dp(40)).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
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

    // ═════════════ Мої боти ═════════════

    private static final String[] KW_MODES = {"contains", "exact", "starts"};

    private static String kwModeLabel(String m) {
        if ("exact".equals(m)) return L.t("дорівнює");
        if ("starts".equals(m)) return L.t("починається з");
        return L.t("містить");
    }

    private static String botState(JsonObject b) {
        if (!EdgeClient.bool(b, "enabled")) return L.t("вимкнено");
        List<String> m = new ArrayList<>();
        if (EdgeClient.bool(b, "useBuilder")) m.add(L.t("конструктор"));
        if (str(b, "webhookUrl") != null) m.add("webhook");
        else if (str(b, "lastApiAt") != null) m.add("API");
        return android.text.TextUtils.join(" · ", m);
    }

    private void copyText(String s) {
        android.content.ClipboardManager cm = (android.content.ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(android.content.ClipData.newPlainText("LinkUp", s));
        toast(L.t("Скопійовано ✓"));
    }

    /** Поле форми з підписом над ним. */
    private EditText botField(LinearLayout parent, String label, String value, String hint, boolean multi, int maxLen) {
        if (label != null) {
            TextView l = new TextView(this);
            l.setText(label);
            l.setTextSize(12.5f);
            l.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            l.setTextColor(getColor(R.color.lu_text_secondary));
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
            ll.setMargins(dp(4), parent.getChildCount() > 0 ? dp(12) : 0, dp(4), dp(6));
            parent.addView(l, ll);
        }
        EditText e = new EditText(this, null, 0, R.style.LuEditField_Code);
        e.setText(value != null ? value : "");
        e.setHint(hint);
        if (maxLen > 0) e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(maxLen)});
        if (multi) {
            e.setSingleLine(false);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setGravity(Gravity.TOP | Gravity.START);
            e.setMinLines(2);
            e.setMaxLines(8);
            e.setPadding(dp(16), dp(13), dp(16), dp(13));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            if (label == null && parent.getChildCount() > 0) lp.topMargin = dp(8);
            parent.addView(e, lp);
        } else {
            e.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(50));
            if (label == null && parent.getChildCount() > 0) lp.topMargin = dp(8);
            parent.addView(e, lp);
        }
        return e;
    }

    private TextView botButton(LinearLayout parent, String text, boolean primary, Runnable click) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setGravity(Gravity.CENTER);
        b.setTextSize(15f);
        b.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        if (primary) {
            b.setTextColor(Color.WHITE);
            b.setBackgroundResource(R.drawable.lu_btn_cta);
        } else {
            b.setTextColor(C_ACCENT);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(16));
            g.setColor(com.linkup.linkupmobile.utils.LuTheme.accent(this, 0x1F));
            b.setBackground(g);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(primary ? 52 : 46));
        lp.topMargin = dp(14);
        parent.addView(b, lp);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private TextView botLink(LinearLayout parent, String text, Runnable click) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(C_ACCENT);
        t.setTextSize(14.5f);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        t.setPadding(dp(6), dp(12), dp(6), dp(4));
        parent.addView(t);
        t.setOnClickListener(v -> click.run());
        return t;
    }

    private TextView botError(LinearLayout parent) {
        TextView e = new TextView(this);
        e.setTextColor(getColor(R.color.lu_error));
        e.setTextSize(13);
        e.setVisibility(View.GONE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(10);
        parent.addView(e, lp);
        return e;
    }

    private LinearLayout formCard(LinearLayout parent, String section) {
        LinearLayout c = card(parent, section);
        c.setPadding(dp(12), dp(12), dp(12), dp(12));
        return c;
    }

    private TextView bullets(LinearLayout parent, String... lines) {
        StringBuilder sb = new StringBuilder();
        for (String l : lines) {
            if (sb.length() > 0) sb.append("\n\n");
            sb.append("•  ").append(l);
        }
        TextView t = new TextView(this);
        t.setText(sb);
        t.setTextSize(13f);
        t.setLineSpacing(dp(2), 1f);
        t.setTextColor(getColor(R.color.lu_text_secondary));
        t.setPadding(dp(6), dp(4), dp(6), dp(4));
        parent.addView(t);
        return t;
    }

    private void openBots() {
        Page p = newPage(L.t("Мої боти"));
        showPageSkeleton(p);
        push(p);
        p.onReturn = () -> loadBots(p);
        loadBots(p);
    }

    private void loadBots(Page p) {
        SettingsRepository.call(com.linkup.linkupmobile.data.repository.Bots.FN, "list", r -> {
            if (isDestroyed()) return;
            hidePageSkeleton(p);
            fillBots(p, EdgeClient.arr(r, "bots"));
        }, err -> {
            hidePageSkeleton(p);
            if (p.content.getChildCount() == 0) note(p.content, com.linkup.linkupmobile.data.repository.Bots.human(err));
        });
    }

    private void fillBots(Page p, com.google.gson.JsonArray bots) {
        LinearLayout c = p.content;
        c.removeAllViews();
        pageHero(c, R.drawable.lu_ic_robot, H_SKY,
                bots.size() == 0 ? L.t("Ботів ще немає") : plural(bots.size(), L.t("бот"), L.t("боти"), L.t("ботів")),
                L.t("Бот відповідає в чатах сам: за правилами конструктора або через ваш код (Bot API)."));
        if (bots.size() > 0) {
            LinearLayout list = card(c, L.t("Боти"));
            for (JsonElement e : bots) {
                if (!e.isJsonObject()) continue;
                JsonObject b = e.getAsJsonObject();
                String tag = str(b, "tag");
                Row row = new Row(list, R.drawable.lu_ic_robot, EdgeClient.bool(b, "enabled") ? C_BLUE : C_GRAY,
                        nz(str(b, "name")), tag != null ? "~" + tag : null);
                String st = botState(b);
                row.value(st.isEmpty() ? null : st);
                String av = str(b, "avatarUrl");
                if (av != null && !av.isEmpty() && !isDestroyed()) {
                    row.iconBg.setBackground(null);
                    ViewGroup.LayoutParams lp = row.icon.getLayoutParams();
                    lp.width = lp.height = dp(34);
                    row.icon.setLayoutParams(lp);
                    row.icon.clearColorFilter();
                    Glide.with(this).load(av).circleCrop().into(row.icon);
                }
                row.click(() -> openBotEditor(b, 0));
            }
        }
        botButton(c, L.t("Створити бота"), true, () -> createBot(p));
        LinearLayout sec = formCard(c, L.t("Безпека"));
        bullets(sec,
                L.t("Токен показується лише раз; на сервері зберігається тільки його відбиток."),
                L.t("Бот бачить лише нові повідомлення в чатах, куди його додали. У групах — тільки /команди, згадки ~бота й відповіді йому."),
                L.t("Секретні чати й пошта користувачів ботам недоступні. Писати першим бот не може."),
                L.t("Ліміти на повідомлення, webhook — лише https на публічну адресу."));
        cascade(c, 0);
    }

    private void createBot(Page listPage) {
        Page p = newPage(L.t("Новий бот"));
        LinearLayout f = formCard(p.content, null);
        EditText name = botField(f, L.t("Назва"), "", L.t("Назва, наприклад «Погода»"), false, 64);
        EditText tag = botField(f, L.t("Тег (~)"), "", L.t("тег, наприклад weather_bot"), false, 33);
        tag.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        TextView hint = new TextView(this);
        hint.setText(L.t("Тег має закінчуватися на «bot», наприклад weather_bot. За ним бота знаходять і згадують у чатах."));
        hint.setTextSize(12.5f);
        hint.setTextColor(getColor(R.color.lu_text_hint));
        hint.setPadding(dp(4), dp(6), dp(4), 0);
        f.addView(hint);
        EditText about = botField(f, L.t("Про бота"), "", L.t("Коротко про бота (необов'язково)"), false, 300);
        TextView err = botError(f);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(f, L.t("Створити"), true, () -> {
            String n = name.getText().toString().trim(), t = tag.getText().toString().trim().replaceFirst("^~", "");
            if (n.isEmpty()) { shake(name); return; }
            if (t.isEmpty()) { shake(tag); return; }
            err.setVisibility(View.GONE);
            cta[0].setEnabled(false);
            cta[0].setAlpha(0.6f);
            SettingsRepository.call(com.linkup.linkupmobile.data.repository.Bots.FN, "create", r -> {
                if (isDestroyed()) return;
                JsonObject bot = EdgeClient.obj(r, "bot");
                String token = str(r, "token");
                hideKeyboard();
                pop();
                handler.postDelayed(() -> showBotToken(token, true, () -> { if (bot != null) openBotEditor(bot, 0); }), 140);
            }, e -> {
                cta[0].setEnabled(true);
                cta[0].setAlpha(1f);
                err.setText(com.linkup.linkupmobile.data.repository.Bots.human(e));
                err.setVisibility(View.VISIBLE);
                shake(err);
            }, "name", n, "tag", t, "about", about.getText().toString().trim());
        });
        push(p);
        name.requestFocus();
    }

    /** Токен показується один раз: моноширинний, «Копіювати», попередження, «Я зберіг токен». */
    private void showBotToken(String token, boolean created, Runnable done) {
        Page p = newPage(L.t("Токен бота"));
        LinearLayout c = p.content;
        pageHero(c, R.drawable.lu_ic_key, H_MINT, created ? L.t("Бота створено!") : L.t("Новий токен"),
                L.t("Збережіть токен зараз — більше ми його не покажемо."));
        LinearLayout box = formCard(c, null);
        TextView t = new TextView(this);
        t.setText(token != null ? token : "—");
        t.setTypeface(android.graphics.Typeface.MONOSPACE);
        t.setTextSize(13.5f);
        t.setTextColor(getColor(R.color.lu_text_primary));
        t.setTextIsSelectable(true);
        t.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(com.linkup.linkupmobile.utils.LuTheme.accent(this, 0x14));
        t.setBackground(g);
        box.addView(t, new LinearLayout.LayoutParams(-1, -2));
        botButton(box, L.t("Копіювати"), false, () -> { if (token != null) copyText(token); });
        note(c, L.t("Хто має токен, той керує ботом. Не публікуйте його й не вставляйте в код, який бачать інші. Якщо токен витік — згенеруйте новий: старий одразу перестане працювати."));
        botButton(c, L.t("Я зберіг токен"), true, () -> {
            pop();
            if (done != null) handler.postDelayed(done::run, 140);
        });
        push(p);
    }

    // ── редактор ──

    private void openBotEditor(JsonObject bot, int tab) {
        Page p = newPage(nz(str(bot, "name")));
        JsonObject[] cur = {bot};
        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        tabs.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable tg = new GradientDrawable();
        tg.setCornerRadius(dp(18));
        tg.setColor(getColor(R.color.lu_card));
        tg.setStroke(Math.max(1, dp(1)), getColor(R.color.lu_card_edge));
        tabs.setBackground(tg);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-1, -2);
        tl.topMargin = dp(8);
        p.content.addView(tabs, tl);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        p.content.addView(body, new LinearLayout.LayoutParams(-1, -2));
        String[] titles = {L.t("Основне"), L.t("Конструктор"), "Bot API"};
        TextView[] tv = new TextView[titles.length];
        int[] sel = {tab};
        Runnable[] render = new Runnable[1];
        render[0] = () -> {
            for (int i = 0; i < tv.length; i++) {
                boolean on = i == sel[0];
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dp(14));
                g.setColor(on ? C_ACCENT : Color.TRANSPARENT);
                tv[i].setBackground(g);
                tv[i].setTextColor(on ? Color.WHITE : getColor(R.color.lu_text_secondary));
            }
            body.removeAllViews();
            JsonObject b = cur[0];
            Runnable reload = render[0];
            BotSaved saved = nb -> {
                cur[0] = nb;
                p.title.setText(nz(str(nb, "name")));
                com.linkup.linkupmobile.data.repository.Bots.forget(str(nb, "id"));
                render[0].run();
            };
            if (sel[0] == 1) botBuilderTab(body, b, saved);
            else if (sel[0] == 2) botApiTab(body, b, saved, reload);
            else botMainTab(p, body, b, saved);
            cascade(body, 0);
        };
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            TextView t = new TextView(this);
            t.setText(titles[i]);
            t.setGravity(Gravity.CENTER);
            t.setTextSize(13.5f);
            t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            t.setSingleLine(true);
            t.setOnClickListener(v -> {
                if (sel[0] == idx) return;
                sel[0] = idx;
                hideKeyboard();
                render[0].run();
                p.scroll.smoothScrollTo(0, 0);
            });
            tabs.addView(t, new LinearLayout.LayoutParams(0, dp(40), 1f));
            tv[i] = t;
        }
        render[0].run();
        push(p);
    }

    private interface BotSaved { void saved(JsonObject bot); }

    /** update { botId, ... } → новий вигляд бота. */
    private void botUpdate(JsonObject bot, TextView cta, TextView err, BotSaved ok, Object... kv) {
        if (cta != null) { cta.setEnabled(false); cta.setAlpha(0.6f); }
        if (err != null) err.setVisibility(View.GONE);
        Object[] args = new Object[kv.length + 2];
        args[0] = "botId";
        args[1] = str(bot, "id");
        System.arraycopy(kv, 0, args, 2, kv.length);
        SettingsRepository.call(com.linkup.linkupmobile.data.repository.Bots.FN, "update", r -> {
            if (isDestroyed()) return;
            if (cta != null) { cta.setEnabled(true); cta.setAlpha(1f); }
            toast(L.t("Збережено"));
            JsonObject nb = EdgeClient.obj(r, "bot");
            if (nb != null && ok != null) ok.saved(nb);
        }, e -> {
            if (cta != null) { cta.setEnabled(true); cta.setAlpha(1f); }
            String m = com.linkup.linkupmobile.data.repository.Bots.human(e);
            if (err != null) { err.setText(m); err.setVisibility(View.VISIBLE); shake(err); }
            else toast(m);
        }, args);
    }

    private void botMainTab(Page p, LinearLayout body, JsonObject bot, BotSaved saved) {
        LinearLayout f = formCard(body, L.t("Основне"));
        EditText name = botField(f, L.t("Назва"), str(bot, "name"), L.t("Назва"), false, 64);
        EditText about = botField(f, L.t("Про бота"), str(bot, "about"), L.t("Коротко про бота (необов'язково)"), false, 300);
        EditText desc = botField(f, L.t("Опис"), str(bot, "description"),
                L.t("Що вміє бот — це побачать у порожньому чаті перед «Почати»"), true, 512);

        boolean[] enabled = {EdgeClient.bool(bot, "enabled")}, privacy = {EdgeClient.bool(bot, "privacy")};
        LinearLayout sw = card(body, null);
        new Row(sw, R.drawable.lu_ic_robot, C_GREEN, L.t("Бот увімкнений"), null).toggle(enabled[0], on -> enabled[0] = on);
        new Row(sw, R.drawable.lu_ic_shield, C_PURPLE, L.t("Режим приватності"),
                L.t("У групах бот отримує лише /команди, згадки ~бота й відповіді йому")).toggle(privacy[0], on -> privacy[0] = on);

        TextView err = botError(body);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(body, L.t("Зберегти"), true, () -> {
            if (name.getText().toString().trim().isEmpty()) { shake(name); return; }
            hideKeyboard();
            botUpdate(bot, cta[0], err, saved,
                    "name", name.getText().toString().trim(), "about", about.getText().toString().trim(),
                    "description", desc.getText().toString().trim(), "enabled", enabled[0], "privacy", privacy[0]);
        });

        LinearLayout use = card(body, L.t("Використання"));
        new Row(use, R.drawable.lu_ic_chat_bubble, C_ACCENT, L.t("Відкрити чат із ботом"), null).click(() -> openBotChat(bot));
        note(body, L.t("Щоб додати бота в групу, відкрийте групу → «Додати учасників» і знайдіть ~") + nz(str(bot, "tag")));

        LinearLayout danger = card(body, null);
        ((LinearLayout.LayoutParams) danger.getLayoutParams()).topMargin = dp(22);
        new Row(danger, R.drawable.lu_ic_delete, C_RED, L.t("Видалити бота"), null).danger().noChevron().click(() ->
                confirm(L.t("Видалити бота?"), L.t("Бот зникне з усіх чатів, а його тег звільниться. Повідомлення бота лишаться в історії."),
                        L.t("Видалити"), true, () -> SettingsRepository.call(com.linkup.linkupmobile.data.repository.Bots.FN, "delete", r -> {
                            com.linkup.linkupmobile.data.repository.Bots.forget(str(bot, "id"));
                            toast(L.t("Бота видалено"));
                            if (stack.peek() == p) pop();
                        }, e -> toast(com.linkup.linkupmobile.data.repository.Bots.human(e)), "botId", str(bot, "id"))));
    }

    private void openBotChat(JsonObject bot) {
        String id = str(bot, "id");
        if (id == null) return;
        com.linkup.linkupmobile.data.repository.Bots.start(id, chatId -> {
            if (isDestroyed() || chatId == null) return;
            Intent i = new Intent(this, com.linkup.linkupmobile.ui.chat.ChatActivity.class);
            i.putExtra("CHAT_ID", chatId);
            i.putExtra("CHAT_NAME", nz(str(bot, "name")));
            i.putExtra("CHAT_AVATAR", str(bot, "avatarUrl"));
            i.putExtra("CURRENT_USER_ID", EdgeClient.getMyUserId());
            i.putExtra("CHAT_TYPE", "private");
            i.putExtra("OTHER_USER_ID", id);
            startActivity(i);
        }, this::toast);
    }

    // ── конструктор ──

    private static final class CmdRow { EditText cmd, desc, reply, buttons; View node; }
    private static final class KwRow { EditText match, reply, buttons; String[] mode = {"contains"}; View node; }

    private void botBuilderTab(LinearLayout body, JsonObject bot, BotSaved saved) {
        JsonObject rules = EdgeClient.obj(bot, "rules");
        if (rules == null) rules = new JsonObject();

        boolean[] use = {EdgeClient.bool(bot, "useBuilder")};
        LinearLayout head = card(body, null);
        new Row(head, R.drawable.lu_ic_robot, C_ACCENT, L.t("Відповідати за правилами конструктора"), null).toggle(use[0], on -> use[0] = on);
        note(body, L.t("Конструктор відповідає сам, без сервера й коду. У тексті можна писати {name} — ім'я співрозмовника, {tag} — його ~тег, {bot} — назву бота."));

        LinearLayout tips = formCard(body, L.t("Підказки"));
        bullets(tips,
                L.t("Змінні: {name}, {tag}, {bot}, {args} — текст після команди (/weather Київ → «Київ»), {text} — усе повідомлення, {date}, {time}."),
                L.t("Кілька варіантів відповіді розділіть рядком «---» — бот вибиратиме випадковий."),
                L.t("Кнопки: кожен рядок — ряд кнопок, кнопки в ряду через «|». «Текст -> /команда» запускає правило команди, «Текст -> слово» — правило ключового слова, «Текст -> https://…» відкриває посилання."),
                L.t("Поки код бота (Bot API) на зв'язку, конструктор мовчить; вмикається, коли код зупинено."));

        String btnHint = L.t("Кнопки (необов'язково): Погода -> /weather | Сайт -> https://…");

        LinearLayout st = formCard(body, L.t("Привітання (/start)"));
        EditText start = botField(st, null, str(rules, "start"), L.t("Привітання на /start, наприклад: Привіт, {name}! Я вмію…"), true, 2000);
        EditText startBtns = botField(st, null, str(rules, "start_buttons"), btnHint, true, 1000);

        // команди: меню «/» (commands) + відповіді конструктора (rules.commands)
        java.util.LinkedHashMap<String, String> descs = new java.util.LinkedHashMap<>();
        for (JsonElement e : EdgeClient.arr(bot, "commands")) {
            if (!e.isJsonObject()) continue;
            String c = str(e.getAsJsonObject(), "command");
            if (c != null) descs.put(c, nz(str(e.getAsJsonObject(), "description")));
        }
        java.util.LinkedHashMap<String, JsonObject> replies = new java.util.LinkedHashMap<>();
        for (JsonElement e : EdgeClient.arr(rules, "commands")) {
            if (!e.isJsonObject()) continue;
            String c = str(e.getAsJsonObject(), "command");
            if (c != null) replies.put(c, e.getAsJsonObject());
        }
        List<String> names = new ArrayList<>(descs.keySet());
        for (String k : replies.keySet()) if (!names.contains(k)) names.add(k);
        names.remove("start");

        LinearLayout cmds = formCard(body, L.t("Команди"));
        LinearLayout cmdBox = new LinearLayout(this);
        cmdBox.setOrientation(LinearLayout.VERTICAL);
        cmds.addView(cmdBox);
        List<CmdRow> cmdRows = new ArrayList<>();
        java.util.function.Consumer<String[]> addCmd = v -> {
            CmdRow row = new CmdRow();
            LinearLayout node = new LinearLayout(this);
            node.setOrientation(LinearLayout.VERTICAL);
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            TextView slash = new TextView(this);
            slash.setText("/");
            slash.setTextSize(18);
            slash.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
            slash.setTextColor(C_ACCENT);
            slash.setPadding(dp(4), 0, dp(6), 0);
            line.addView(slash);
            row.cmd = new EditText(this, null, 0, R.style.LuEditField_Code);
            row.cmd.setSingleLine(true);
            row.cmd.setHint("command");
            row.cmd.setText(v[0]);
            row.cmd.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            row.cmd.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(32)});
            line.addView(row.cmd, new LinearLayout.LayoutParams(0, dp(48), 1f));
            TextView rm = new TextView(this);
            rm.setText("✕");
            rm.setTextSize(16);
            rm.setGravity(Gravity.CENTER);
            rm.setTextColor(getColor(R.color.lu_text_hint));
            line.addView(rm, new LinearLayout.LayoutParams(dp(40), dp(48)));
            node.addView(line);
            row.desc = botField(node, null, v[1], L.t("Опис у меню"), false, 256);
            row.reply = botField(node, null, v[2], L.t("Відповідь (порожньо — обробляє ваш код)"), true, 2000);
            row.buttons = botField(node, null, v[3], btnHint, true, 1000);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            if (cmdBox.getChildCount() > 0) nl.topMargin = dp(18);
            cmdBox.addView(node, nl);
            row.node = node;
            cmdRows.add(row);
            rm.setOnClickListener(x -> { cmdRows.remove(row); cmdBox.removeView(node); });
        };
        for (String n : names) {
            JsonObject rr = replies.get(n);
            addCmd.accept(new String[]{n, nz(descs.get(n)), rr != null ? nz(str(rr, "reply")) : "", rr != null ? nz(str(rr, "buttons")) : ""});
        }
        botLink(cmds, L.t("+ Команда"), () -> addCmd.accept(new String[]{"", "", "", ""}));

        LinearLayout kws = formCard(body, L.t("Ключові слова"));
        TextView kwNote = new TextView(this);
        kwNote.setText(L.t("Відповідь, якщо повідомлення містить слово, дорівнює йому або починається з нього."));
        kwNote.setTextSize(12.5f);
        kwNote.setTextColor(getColor(R.color.lu_text_hint));
        kwNote.setPadding(dp(4), 0, dp(4), dp(8));
        kws.addView(kwNote);
        LinearLayout kwBox = new LinearLayout(this);
        kwBox.setOrientation(LinearLayout.VERTICAL);
        kws.addView(kwBox);
        List<KwRow> kwRows = new ArrayList<>();
        java.util.function.Consumer<String[]> addKw = v -> {
            KwRow row = new KwRow();
            row.mode[0] = java.util.Arrays.asList(KW_MODES).contains(v[2]) ? v[2] : "contains";
            LinearLayout node = new LinearLayout(this);
            node.setOrientation(LinearLayout.VERTICAL);
            LinearLayout line = new LinearLayout(this);
            line.setGravity(Gravity.CENTER_VERTICAL);
            TextView mode = new TextView(this);
            mode.setText(kwModeLabel(row.mode[0]) + " ▾");
            mode.setTextSize(13f);
            mode.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            mode.setTextColor(C_ACCENT);
            mode.setGravity(Gravity.CENTER);
            mode.setPadding(dp(10), 0, dp(10), 0);
            GradientDrawable mg = new GradientDrawable();
            mg.setCornerRadius(dp(14));
            mg.setColor(com.linkup.linkupmobile.utils.LuTheme.accent(this, 0x1F));
            mode.setBackground(mg);
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, dp(40));
            ml.setMarginEnd(dp(8));
            line.addView(mode, ml);
            mode.setOnClickListener(x -> {
                String[] labels = new String[KW_MODES.length];
                int s = 0;
                for (int i = 0; i < KW_MODES.length; i++) {
                    labels[i] = kwModeLabel(KW_MODES[i]);
                    if (KW_MODES[i].equals(row.mode[0])) s = i;
                }
                choice(L.t("Режим"), null, labels, s, -1, i -> {
                    row.mode[0] = KW_MODES[i];
                    mode.setText(kwModeLabel(row.mode[0]) + " ▾");
                });
            });
            row.match = new EditText(this, null, 0, R.style.LuEditField_Code);
            row.match.setSingleLine(true);
            row.match.setHint(L.t("Слово або фраза"));
            row.match.setText(v[0]);
            row.match.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
            line.addView(row.match, new LinearLayout.LayoutParams(0, dp(48), 1f));
            TextView rm = new TextView(this);
            rm.setText("✕");
            rm.setTextSize(16);
            rm.setGravity(Gravity.CENTER);
            rm.setTextColor(getColor(R.color.lu_text_hint));
            line.addView(rm, new LinearLayout.LayoutParams(dp(40), dp(48)));
            node.addView(line);
            row.reply = botField(node, null, v[1], L.t("Відповідь"), true, 2000);
            row.buttons = botField(node, null, v[3], btnHint, true, 1000);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            if (kwBox.getChildCount() > 0) nl.topMargin = dp(18);
            kwBox.addView(node, nl);
            row.node = node;
            kwRows.add(row);
            rm.setOnClickListener(x -> { kwRows.remove(row); kwBox.removeView(node); });
        };
        for (JsonElement e : EdgeClient.arr(rules, "keywords")) {
            if (!e.isJsonObject()) continue;
            JsonObject k = e.getAsJsonObject();
            String mode = str(k, "mode") != null ? str(k, "mode") : EdgeClient.bool(k, "exact") ? "exact" : "contains";
            addKw.accept(new String[]{nz(str(k, "match")), nz(str(k, "reply")), mode, nz(str(k, "buttons"))});
        }
        botLink(kws, L.t("+ Слово"), () -> addKw.accept(new String[]{"", "", "contains", ""}));

        LinearLayout fb = formCard(body, L.t("Інакше"));
        EditText fallback = botField(fb, null, str(rules, "fallback"),
                L.t("Якщо нічого не підійшло (лише в особистому чаті). Порожньо — мовчати."), true, 2000);
        EditText fallbackBtns = botField(fb, null, str(rules, "fallback_buttons"), btnHint, true, 1000);

        TextView err = botError(body);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(body, L.t("Зберегти"), true, () -> {
            hideKeyboard();
            com.google.gson.JsonArray menu = new com.google.gson.JsonArray();
            JsonObject startCmd = new JsonObject();
            startCmd.addProperty("command", "start");
            String sd = descs.get("start");
            startCmd.addProperty("description", sd != null && !sd.isEmpty() ? sd : L.t("Почати"));
            menu.add(startCmd);
            com.google.gson.JsonArray ruleCmds = new com.google.gson.JsonArray();
            java.util.Set<String> seen = new java.util.HashSet<>();
            seen.add("start");
            for (CmdRow r : cmdRows) {
                String c = r.cmd.getText().toString().trim().replaceFirst("^/", "").toLowerCase(Locale.ROOT);
                if (c.isEmpty() || !seen.add(c)) continue;
                JsonObject m = new JsonObject();
                m.addProperty("command", c);
                m.addProperty("description", r.desc.getText().toString().trim());
                menu.add(m);
                String reply = r.reply.getText().toString().trim();
                if (!reply.isEmpty()) {
                    JsonObject rc = new JsonObject();
                    rc.addProperty("command", c);
                    rc.addProperty("reply", reply);
                    rc.addProperty("buttons", r.buttons.getText().toString().trim());
                    ruleCmds.add(rc);
                }
            }
            com.google.gson.JsonArray kwArr = new com.google.gson.JsonArray();
            for (KwRow r : kwRows) {
                String m = r.match.getText().toString().trim(), reply = r.reply.getText().toString().trim();
                if (m.isEmpty() || reply.isEmpty()) continue;
                JsonObject k = new JsonObject();
                k.addProperty("match", m);
                k.addProperty("reply", reply);
                k.addProperty("mode", r.mode[0]);
                k.addProperty("buttons", r.buttons.getText().toString().trim());
                kwArr.add(k);
            }
            JsonObject nr = new JsonObject();
            nr.addProperty("start", start.getText().toString().trim());
            nr.addProperty("start_buttons", startBtns.getText().toString().trim());
            nr.addProperty("fallback", fallback.getText().toString().trim());
            nr.addProperty("fallback_buttons", fallbackBtns.getText().toString().trim());
            nr.add("commands", ruleCmds);
            nr.add("keywords", kwArr);
            botUpdate(bot, cta[0], err, saved, "useBuilder", use[0], "commands", menu, "rules", nr);
        });
    }

    // ── Bot API ──

    private void botApiTab(LinearLayout body, JsonObject bot, BotSaved saved, Runnable reload) {
        String apiBase = com.linkup.linkupmobile.data.repository.Bots.API_BASE;

        LinearLayout tok = card(body, L.t("Токен"));
        Row tr = new Row(tok, R.drawable.lu_ic_key, C_GOLD, "••••••••" + nz(str(bot, "tokenHint")),
                L.t("Повний токен показується лише при створенні. Загубили — згенеруйте новий."));
        tr.title.setTypeface(android.graphics.Typeface.MONOSPACE);
        tr.noChevron();
        tr.value(L.t("Згенерувати новий"));
        tr.value.setTextColor(C_ACCENT);
        tr.click(() -> confirm(L.t("Згенерувати новий токен?"), L.t("Старий токен одразу перестане працювати — код бота треба буде оновити."),
                L.t("Згенерувати"), true, () -> SettingsRepository.call(com.linkup.linkupmobile.data.repository.Bots.FN, "token", r -> {
                    if (isDestroyed()) return;
                    // після «Я зберіг» — свіжий бот (нові останні 4 символи токена)
                    showBotToken(str(r, "token"), false, () -> SettingsRepository.call(com.linkup.linkupmobile.data.repository.Bots.FN, "get", r2 -> {
                        JsonObject nb = EdgeClient.obj(r2, "bot");
                        if (nb != null && !isDestroyed()) saved.saved(nb);
                    }, e -> { }, "botId", str(bot, "id")));
                }, e -> toast(com.linkup.linkupmobile.data.repository.Bots.human(e)), "botId", str(bot, "id"))));

        LinearLayout ep = formCard(body, L.t("Адреса API"));
        TextView url = new TextView(this);
        url.setText(apiBase + "<method>");
        url.setTypeface(android.graphics.Typeface.MONOSPACE);
        url.setTextSize(12.5f);
        url.setTextColor(getColor(R.color.lu_text_primary));
        url.setTextIsSelectable(true);
        url.setPadding(dp(4), dp(2), dp(4), dp(2));
        ep.addView(url);
        botButton(ep, L.t("Копіювати"), false, () -> copyText(apiBase));
        TextView epHint = new TextView(this);
        epHint.setText(L.t("Заголовок Authorization: Bot <токен>. Методи: getMe, getUpdates, sendMessage, editMessageText, editMessageReplyMarkup, deleteMessage, answerCallbackQuery, setMyCommands, setWebhook, deleteWebhook, getWebhookInfo."));
        epHint.setTextSize(12.5f);
        epHint.setTextColor(getColor(R.color.lu_text_hint));
        epHint.setPadding(dp(4), dp(10), dp(4), 0);
        ep.addView(epHint);

        LinearLayout hook = formCard(body, "Webhook");
        TextView hookHint = new TextView(this);
        hookHint.setText(L.t("Без webhook ваш код забирає події через getUpdates. З webhook LinkUp сам надсилає POST з подією на вашу адресу (лише https), а секрет приходить у заголовку X-LinkUp-Bot-Secret."));
        hookHint.setTextSize(12.5f);
        hookHint.setTextColor(getColor(R.color.lu_text_hint));
        hookHint.setPadding(dp(4), 0, dp(4), dp(4));
        hook.addView(hookHint);
        EditText hookUrl = botField(hook, L.t("Адреса"), str(bot, "webhookUrl"), "https://example.com/linkup-bot", false, 512);
        hookUrl.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        EditText hookSecret = botField(hook, L.t("Секрет"), "", EdgeClient.bool(bot, "webhookSecretSet")
                ? L.t("Секрет задано — введіть новий, щоб змінити")
                : L.t("Секрет (необов'язково, 8–128 символів)"), false, 128);
        hookSecret.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        if (str(bot, "webhookError") != null) {
            TextView we = new TextView(this);
            we.setText(L.t("Остання помилка доставки: ") + str(bot, "webhookError"));
            we.setTextSize(12.5f);
            we.setTextColor(getColor(R.color.lu_error));
            we.setPadding(dp(4), dp(10), dp(4), 0);
            hook.addView(we);
        }
        int pending = EdgeClient.integer(bot, "pendingUpdates");
        if (pending > 0) {
            TextView pu = new TextView(this);
            pu.setText(L.t("Подій у черзі: ") + pending);
            pu.setTextSize(12.5f);
            pu.setTextColor(getColor(R.color.lu_text_secondary));
            pu.setPadding(dp(4), dp(8), dp(4), 0);
            hook.addView(pu);
        }
        TextView err = botError(hook);
        TextView[] cta = new TextView[1];
        cta[0] = botButton(hook, L.t("Зберегти"), true, () -> {
            String u = hookUrl.getText().toString().trim(), s = hookSecret.getText().toString().trim();
            if (!u.isEmpty() && !u.startsWith("https://")) {
                err.setText(L.t("Webhook має бути https://"));
                err.setVisibility(View.VISIBLE);
                shake(err);
                return;
            }
            if (!s.isEmpty() && !s.matches("[A-Za-z0-9_\\-]{8,128}")) {
                err.setText(L.t("Секрет: 8–128 символів — латинські літери, цифри, «_», «-»"));
                err.setVisibility(View.VISIBLE);
                shake(err);
                return;
            }
            hideKeyboard();
            if (u.isEmpty()) botUpdate(bot, cta[0], err, saved, "webhookUrl", "", "webhookSecret", "");
            else if (!s.isEmpty()) botUpdate(bot, cta[0], err, saved, "webhookUrl", u, "webhookSecret", s);
            else botUpdate(bot, cta[0], err, saved, "webhookUrl", u);
        });

        LinearLayout ex = formCard(body, L.t("Приклад"));
        String curl = "curl -H \"Authorization: Bot <TOKEN>\" " + apiBase + "getMe";
        TextView code = new TextView(this);
        code.setText(curl);
        code.setTypeface(android.graphics.Typeface.MONOSPACE);
        code.setTextSize(12f);
        code.setTextColor(getColor(R.color.lu_text_primary));
        code.setTextIsSelectable(true);
        code.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable cg = new GradientDrawable();
        cg.setCornerRadius(dp(14));
        cg.setColor(com.linkup.linkupmobile.utils.LuTheme.accent(this, 0x14));
        code.setBackground(cg);
        ex.addView(code, new LinearLayout.LayoutParams(-1, -2));
        botButton(ex, L.t("Копіювати"), false, () -> copyText(curl));
    }

    // ═════════════ Шторки (форма / вибір / підтвердження) ═════════════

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

    private Sheet sheet(String titleText, String subText) {
        Sheet s = new Sheet();
        s.dialog = com.linkup.linkupmobile.utils.Glass.dialog(new BottomSheetDialog(this));
        s.frosted = com.linkup.linkupmobile.utils.Glass.canBlurDialogs(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // зі склом шторка напівпрозора — крізь неї видно розмитий екран
        root.setBackground(com.linkup.linkupmobile.utils.Glass.sheetBackground(this, s.frosted, dp(32)));
        root.setPadding(dp(20), dp(10), dp(20), dp(20) + bars.bottom);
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

        s.dialog.setContentView(root);
        // Шторка завжди розгорнута повністю: інакше на формах із 3–4 полями кнопка лишалась за краєм екрана
        s.dialog.getBehavior().setSkipCollapsed(true);
        s.dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        s.dialog.setOnShowListener(d -> {
            View bs = s.dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) bs.setBackgroundColor(Color.TRANSPARENT);
            s.dialog.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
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
        s.cta.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        s.cta.setTextColor(danger ? C_RED : Color.WHITE);
        s.cta.setBackgroundResource(danger ? R.drawable.lu_btn_danger_glass : R.drawable.lu_btn_cta);
        f.addView(s.cta, new FrameLayout.LayoutParams(-1, -1));
        s.progress = new ProgressBar(this);
        s.progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(danger ? C_RED : Color.WHITE));
        s.progress.setVisibility(View.GONE);
        f.addView(s.progress, new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(54));
        lp.topMargin = dp(16);
        ((LinearLayout) s.body.getParent()).addView(f, lp);
        s.cta.setOnClickListener(v -> onClick.run());
    }

    private void form(String title, String sub, String[] hints, int[] types, String cta, boolean danger, FormSubmit submit) {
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
                com.linkup.linkupmobile.utils.ScreenGuard.sensitiveField(e);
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
            s.dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
                    | android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        s.dialog.show();
        if (secret) com.linkup.linkupmobile.utils.ScreenGuard.secure(s.dialog); // PIN / пароль — без tapjacking
        if (fields.length > 0) fields[0].requestFocus();
    }

    /** Вибір зі списку: selected — поточний (✓), dangerIndex — червоний пункт. */
    private void choice(String title, String sub, String[] options, int selected, int dangerIndex, Pick pick) {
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
        android.widget.GridLayout grid = new android.widget.GridLayout(this);
        grid.setColumnCount(5);
        s.body.addView(grid, new LinearLayout.LayoutParams(-1, -2));
        boolean[] done = {false};
        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            boolean on = i == selected;
            FrameLayout cell = new FrameLayout(this);
            TextView e = new TextView(this);
            e.setText(options[i]);
            e.setTextSize(27);
            e.setGravity(Gravity.CENTER);
            e.setIncludeFontPadding(false);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            if (on) {
                g.setColor(com.linkup.linkupmobile.utils.LuTheme.accent(this, 0x2E));
                g.setStroke(dp(2), com.linkup.linkupmobile.utils.LuTheme.accent(this));
            } else {
                int base = s.frosted ? getColor(R.color.lu_card) : getColor(R.color.lu_bg_solid);
                g.setColor(s.frosted ? (base & 0x00FFFFFF) | 0xA6000000 : base);
                g.setStroke(Math.max(1, dp(1) / 2 + 1), getColor(R.color.lu_card_edge));
            }
            e.setBackground(g);
            cell.addView(e, new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER));
            android.widget.GridLayout.LayoutParams lp = new android.widget.GridLayout.LayoutParams(
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED),
                    android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f));
            lp.width = 0;
            lp.height = dp(66);
            grid.addView(cell, lp);
            e.setOnClickListener(v -> {
                if (done[0]) return;
                done[0] = true;
                v.animate().scaleX(1.18f).scaleY(1.18f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP)
                        .withEndAction(() -> { s.dismiss(); pick.pick(idx); }).start();
            });
            // кружечки "проростають" один за одним
            e.setScaleX(0.6f);
            e.setScaleY(0.6f);
            e.setAlpha(0f);
            e.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(60 + i * 12L)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        }
        s.dialog.show();
    }

    private void confirm(String title, String sub, String cta, boolean danger, Runnable yes) {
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

    // ═════════════ Дрібниці ═════════════

    private interface TextChange { void on(CharSequence s); }

    private static TextWatcher simpleWatcher(TextChange c) {
        return new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) { }
            @Override public void afterTextChanged(Editable s) { c.on(s); }
        };
    }

    private void shake(View v) {
        android.animation.ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, dp(8), -dp(7), dp(5), -dp(3), 0).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
    }

    private void hideKeyboard() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        View f = getCurrentFocus();
        if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    private static String str(JsonObject o, String k) {
        String s = o != null ? EdgeClient.str(o, k) : null;
        return s != null && !"null".equals(s) ? s : null;
    }

    private static String nz(String s) { return s != null ? s : ""; }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
