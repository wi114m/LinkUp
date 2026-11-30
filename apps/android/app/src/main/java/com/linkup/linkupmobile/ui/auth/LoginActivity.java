package com.linkup.linkupmobile.ui.auth;

import com.linkup.linkupmobile.utils.L;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.ui.custom.LinkUpEmblemView;

/**
 * Вхід: жива емблема зверху, скляна шторка з email знизу.
 * Клавіатура піднімає шторку, а емблема при цьому плавно зменшується.
 */
public class LoginActivity extends AppCompatActivity implements OtpStep.Host {

    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private View root, hero, sheet, emailField, tagline;
    private LinkUpEmblemView emblem;
    private EditText emailInput;
    private TextView emailError;
    private AppCompatButton continueButton;
    private ProgressBar progress;
    private android.view.ViewGroup loginContent;
    private OtpStep otpStep;

    private AuthRepository authRepository;
    private boolean keyboardShown = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable calmEmblem = () -> { if (emblem != null) emblem.setExcited(false); };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей
        setContentView(R.layout.activity_login);

        authRepository = new AuthRepository();

        root = findViewById(R.id.rootLayout);
        hero = findViewById(R.id.heroContainer);
        sheet = findViewById(R.id.loginSheet);
        emblem = findViewById(R.id.loginEmblem);
        tagline = findViewById(R.id.textTagline);
        emailField = findViewById(R.id.emailField);
        emailInput = findViewById(R.id.loginEmail);
        emailError = findViewById(R.id.textEmailError);
        continueButton = findViewById(R.id.btnContinue);
        progress = findViewById(R.id.loginProgressBar);
        loginContent = findViewById(R.id.loginContent);
        otpStep = new OtpStep(this, findViewById(R.id.otpStep), this);

        setupInsets();
        setupInput();
        continueButton.setOnClickListener(v -> processEmail());
        setupGoogle();
        playEntrance();
        setupAddingBack();

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (sheetExpanded) collapseSheet();
                else if (keyboardShown) hideKeyboard();
                else if (com.linkup.linkupmobile.utils.Accounts.addingFrom(LoginActivity.this) != null)
                    com.linkup.linkupmobile.utils.Accounts.cancelAdd(LoginActivity.this);
                else finish();
            }
        });
    }

    /** Додаємо ще один акаунт: зверху — «Назад до …», щоб повернутись, не входячи. */
    private void setupAddingBack() {
        com.linkup.linkupmobile.utils.Accounts.Account from = com.linkup.linkupmobile.utils.Accounts.addingFrom(this);
        if (from == null) return;
        float d = getResources().getDisplayMetrics().density;
        TextView chip = new TextView(this);
        String n = from.name != null && !from.name.trim().isEmpty() ? from.name.trim() : L.t("попереднього акаунта");
        chip.setText("‹  " + L.t("Назад до") + " " + n);
        chip.setTextSize(14);
        chip.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        chip.setTextColor(getColor(R.color.lu_text_primary));
        chip.setSingleLine(true);
        chip.setEllipsize(android.text.TextUtils.TruncateAt.END);
        chip.setMaxWidth(Math.round(260 * d));
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(20 * d);
        g.setColor(getColor(R.color.lu_card));
        chip.setBackground(g);
        chip.setElevation(4 * d);
        chip.setPadding(Math.round(14 * d), Math.round(9 * d), Math.round(16 * d), Math.round(9 * d));
        chip.setOnClickListener(v -> com.linkup.linkupmobile.utils.Accounts.cancelAdd(this));
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-2, -2, android.view.Gravity.TOP | android.view.Gravity.START);
        lp.leftMargin = Math.round(16 * d);
        android.view.ViewGroup decor = (android.view.ViewGroup) getWindow().getDecorView();
        decor.addView(chip, lp);
        ViewCompat.setOnApplyWindowInsetsListener(chip, (v, insets) -> {
            Insets bars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
            android.widget.FrameLayout.LayoutParams l = (android.widget.FrameLayout.LayoutParams) v.getLayoutParams();
            l.topMargin = bars.top + Math.round(10 * d);
            l.leftMargin = Math.round(16 * d) + bars.left;
            v.setLayoutParams(l);
            return insets;
        });
        ViewCompat.requestApplyInsets(chip);
    }

    // ── Розкладка під системні панелі та клавіатуру ──

    private void setupInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            boolean imeVisible = insets.isVisible(WindowInsetsCompat.Type.ime());

            hero.setPadding(hero.getPaddingLeft(), bars.top, hero.getPaddingRight(), 0);
            // Шторка йде до самого низу; її вміст піднімаємо над жестовою панеллю або клавіатурою
            v.setPadding(0, 0, 0, imeVisible ? ime.bottom : 0);
            int base = dp(22);
            sheet.setPadding(sheet.getPaddingLeft(), sheet.getPaddingTop(), sheet.getPaddingRight(),
                    base + (imeVisible ? 0 : bars.bottom));
            onKeyboard(imeVisible);
            return insets;
        });
    }

    private void onKeyboard(boolean visible) {
        if (visible == keyboardShown) return;
        keyboardShown = visible;
        if (sheetExpanded) return; // на кроці коду герой уже схований
        float scale = visible ? 0.62f : 1f;
        emblem.animate().scaleX(scale).scaleY(scale).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
        tagline.animate().alpha(visible ? 0f : 1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        View terms = findViewById(R.id.textTerms);
        if (terms != null) terms.animate().alpha(visible ? 0f : 1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
    }

    // ── Поле email ──

    private void setupInput() {
        emailInput.setOnFocusChangeListener((v, hasFocus) -> emailField.setActivated(hasFocus));
        emailInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                processEmail();
                return true;
            }
            return false;
        });
        emailInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                showError(null);
                // Як на десктопі: поки людина друкує, супутник пришвидшується
                emblem.setExcited(true);
                handler.removeCallbacks(calmEmblem);
                handler.postDelayed(calmEmblem, 900);
            }
        });
    }

    private void showError(String message) {
        boolean has = message != null;
        emailField.setSelected(has);
        emailError.setText(has ? message : "");
        emailError.setVisibility(has ? View.VISIBLE : View.GONE);
    }

    private void shake(View v) {
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, 14, -14, 9, -9, 4, 0).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
    }

    // ── Вхід ──

    private void processEmail() {
        String email = emailInput.getText().toString().trim();
        if (email.isEmpty() || !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            showError(L.t("Введіть коректний email"));
            shake(emailField);
            emailInput.requestFocus();
            return;
        }
        continueButton.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        setLoading(true);

        authRepository.sendOtp(email, new AuthRepository.SendOtpCallback() {
            @Override
            public void onSuccess() {
                if (isFinishing() || isDestroyed()) return;
                // Шторка розгортається на весь екран, і в ній же з'являється крок коду — без зміни вікна
                expandSheet(() -> otpStep.show(email));
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                setLoading(false);
                showError(message);
                shake(emailField);
            }
        });
    }

    private void setLoading(boolean loading) {
        continueButton.setEnabled(!loading);
        emailInput.setEnabled(!loading);
        continueButton.setText(loading ? "" : L.t("Отримати код"));
        continueButton.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, loading ? 0 : R.drawable.lu_ic_arrow_forward, 0);
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    // ── Перехід "шторка на весь екран" (усе в одному вікні) ──

    /** Відступ шторки від статус-бару в розгорнутому стані. */
    public static int sheetTopGap(Context c) {
        return Math.round(12 * c.getResources().getDisplayMetrics().density);
    }

    private boolean sheetExpanded = false;
    private int collapsedHeight = 0;

    private View[] loginChildren() {
        android.view.ViewGroup g = loginContent;
        View[] out = new View[g.getChildCount()];
        for (int i = 0; i < g.getChildCount(); i++) out[i] = g.getChildAt(i);
        return out;
    }

    private void expandSheet(Runnable onExpanded) {
        if (sheetExpanded) return;
        sheetExpanded = true;
        hideKeyboard();

        // 1. Вміст кроку email м'яко "осідає" і згасає
        long i = 0;
        for (View v : loginChildren()) {
            v.animate().alpha(0f).translationY(dp(18)).setStartDelay(i * 25).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                    .setInterpolator(EASE).start();
            i++;
        }

        // 2. Шторка росте вгору до статус-бару; герой відлітає вгору; плями розходяться
        handler.postDelayed(() -> {
            collapsedHeight = sheet.getHeight();
            int target = root.getHeight() - hero.getPaddingTop() - sheetTopGap(this);
            setSheetHeight(collapsedHeight);
            loginContent.setVisibility(View.GONE); // висоту тримає setSheetHeight, тож нічого не стрибає

            android.animation.ValueAnimator grow = android.animation.ValueAnimator.ofInt(collapsedHeight, target);
            grow.setDuration(480);
            grow.setInterpolator(EASE);
            grow.addUpdateListener(a -> setSheetHeight((int) a.getAnimatedValue()));
            grow.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator animation) {
                    anchorSheetToTop(true);
                    if (onExpanded != null && !otpStep.isShown()) onExpanded.run();
                }
            });
            grow.start();
            // Під час росту крок коду вже починає з'являтися — без пауз між етапами
            handler.postDelayed(() -> { if (sheetExpanded && onExpanded != null && !otpStep.isShown()) onExpanded.run(); }, 300);

            hero.animate().alpha(0f).translationY(-dp(60)).scaleX(0.86f).scaleY(0.86f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
            View gt = findViewById(R.id.glowTop), gb = findViewById(R.id.glowBottom);
            if (gt != null) gt.animate().translationXBy(-dp(70)).translationYBy(-dp(40)).alpha(0.5f).setDuration(520).setInterpolator(EASE).start();
            if (gb != null) gb.animate().translationXBy(dp(70)).translationYBy(-dp(120)).alpha(0.7f).setDuration(520).setInterpolator(EASE).start();
        }, 150);
    }

    /** Назад до email: крок коду згасає, шторка стискається, герой і поле повертаються. */
    private void collapseSheet() {
        if (!sheetExpanded) return;
        sheetExpanded = false;
        setLoading(false);

        otpStep.hide(() -> {
            int from = sheet.getHeight();
            anchorSheetToTop(false);
            setSheetHeight(from);

            loginContent.setVisibility(View.VISIBLE);
            for (View v : loginChildren()) { v.setAlpha(0f); v.setTranslationY(dp(18)); }

            int to = collapsedHeight > 0 ? collapsedHeight : from / 2;
            android.animation.ValueAnimator shrink = android.animation.ValueAnimator.ofInt(from, to);
            shrink.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
            shrink.setInterpolator(EASE);
            shrink.addUpdateListener(a -> setSheetHeight((int) a.getAnimatedValue()));
            shrink.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator animation) {
                    setSheetHeight(android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                }
            });
            shrink.start();

            hero.animate().alpha(1f).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(80)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
            View gt = findViewById(R.id.glowTop), gb = findViewById(R.id.glowBottom);
            if (gt != null) gt.animate().translationXBy(dp(70)).translationYBy(dp(40)).alpha(1f).setDuration(480).setInterpolator(EASE).start();
            if (gb != null) gb.animate().translationXBy(-dp(70)).translationYBy(dp(120)).alpha(1f).setDuration(480).setInterpolator(EASE).start();

            long i = 0;
            for (View v : loginChildren()) {
                v.animate().alpha(1f).translationY(0f).setStartDelay(200 + i * 40).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                        .setInterpolator(EASE).start();
                i++;
            }
        });
    }

    /**
     * Розгорнута шторка "прив'язується" верхом до статус-бару (висота = простір до низу),
     * щоб клавіатура її стискала, а не виштовхувала за екран.
     */
    private void anchorSheetToTop(boolean anchored) {
        androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp =
                (androidx.constraintlayout.widget.ConstraintLayout.LayoutParams) sheet.getLayoutParams();
        if (anchored) {
            lp.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
            lp.topMargin = hero.getPaddingTop() + sheetTopGap(this);
            lp.height = 0; // MATCH_CONSTRAINT
        } else {
            lp.topToTop = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.UNSET;
            lp.topMargin = 0;
        }
        sheet.setLayoutParams(lp);
    }

    private void setSheetHeight(int h) {
        android.view.ViewGroup.LayoutParams lp = sheet.getLayoutParams();
        lp.height = h;
        sheet.setLayoutParams(lp);
    }

    @Override
    public void onOtpBack() {
        collapseSheet();
    }

    // ── Анімація появи ──

    private void playEntrance() {
        hero.setAlpha(0f);
        hero.setScaleX(0.92f);
        hero.setScaleY(0.92f);
        hero.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(600).setInterpolator(new DecelerateInterpolator(1.6f)).start();

        sheet.post(() -> {
            sheet.setTranslationY(sheet.getHeight());
            sheet.animate().translationY(0f).setStartDelay(120).setDuration(520).setInterpolator(EASE).start();
        });
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(emailInput.getWindowToken(), 0);
        emailInput.clearFocus();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (otpStep != null) otpStep.release();
        super.onDestroy();
    }

    // ═════════ Вхід через Google ═════════

    private boolean googleBusy;

    private void setupGoogle() {
        View block = findViewById(R.id.googleBlock);
        if (block == null || !GoogleAuth.available(this)) return;
        block.setVisibility(View.VISIBLE);
        ((android.widget.TextView) findViewById(R.id.textOr)).setText(L.t("або"));
        android.widget.TextView btn = findViewById(R.id.btnGoogle);
        btn.setText(L.t("Продовжити з Google"));
        btn.setOnClickListener(v -> googleSignIn());
    }

    private void setGoogleLoading(boolean on) {
        googleBusy = on;
        android.widget.TextView btn = findViewById(R.id.btnGoogle);
        btn.setEnabled(!on);
        btn.setTextColor(on ? android.graphics.Color.TRANSPARENT : getColor(R.color.lu_text_primary));
        btn.getCompoundDrawablesRelative()[0].setAlpha(on ? 0 : 255);
        findViewById(R.id.googleProgress).setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private void googleSignIn() {
        if (googleBusy) return;
        hideKeyboard();
        setGoogleLoading(true);
        GoogleAuth.signIn(this, new GoogleAuth.Callback() {
            @Override public void onToken(String idToken) {
                authRepository.googleAuth(idToken, new AuthRepository.GoogleCallback() {
                    @Override
                    public void onResult(String email, String ticket, boolean registered, String first, String last, String picture) {
                        if (isFinishing()) return;
                        if (registered) {
                            // далі — як після коду: хмарний пароль (якщо є), сесія, головний екран
                            otpStep.loginWithTicket(email, ticket, () -> setGoogleLoading(false));
                            return;
                        }
                        setGoogleLoading(false);
                        android.content.Intent i = new android.content.Intent(LoginActivity.this, RegisterActivity.class);
                        i.putExtra("EMAIL", email);
                        i.putExtra("TICKET", ticket);
                        i.putExtra("FIRST_NAME", first);
                        i.putExtra("LAST_NAME", last);
                        i.putExtra("AVATAR_URL", picture);
                        startActivity(i);
                        //noinspection deprecation
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing()) return;
                        setGoogleLoading(false);
                        android.widget.Toast.makeText(LoginActivity.this, message, android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            }
            @Override public void onCanceled() { setGoogleLoading(false); }
            @Override public void onError(String message) {
                setGoogleLoading(false);
                android.widget.Toast.makeText(LoginActivity.this, message, android.widget.Toast.LENGTH_LONG).show();
            }
        });
    }
}
