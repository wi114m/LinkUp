package com.linkup.linkupmobile.ui.auth;

import com.linkup.linkupmobile.utils.L;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.SessionManager;
import com.linkup.linkupmobile.utils.TokenManager;

public class OtpActivity extends AppCompatActivity {

    private String userEmail;
    private AuthRepository authRepository;

    private EditText[] otpInputs = new EditText[6];
    private AppCompatButton btnVerify;
    private ProgressBar verifyProgressBar;
    private TextView textOtpSubtitle, textResendTimer, btnResend;

    private CountDownTimer resendTimer;

    // Хмарний пароль: квиток і підказка між спробами
    private String pendingTicket;
    private String pendingHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Робимо екран на всю висоту (Edge-to-edge)
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей

        setContentView(R.layout.activity_otp);

        authRepository = new AuthRepository();

        userEmail = getIntent().getStringExtra("EMAIL");

        initViews();
        setupOtpInputs();
        setupListeners();
        startResendTimer();

        View root = findViewById(R.id.otpRoot);
        if (root != null) {
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                androidx.core.graphics.Insets systemBars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
                androidx.core.graphics.Insets ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
                // Шторка на весь екран: верх — під статус-баром (так само, як закінчується анімація входу),
                // низ — над клавіатурою або жестовою панеллю
                boolean imeVisible = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                v.setPadding(0, 0, 0, imeVisible ? ime.bottom : 0);
                View sheetView = findViewById(R.id.otpSheet);
                if (sheetView != null && sheetView.getLayoutParams() instanceof android.view.ViewGroup.MarginLayoutParams) {
                    android.view.ViewGroup.MarginLayoutParams lp = (android.view.ViewGroup.MarginLayoutParams) sheetView.getLayoutParams();
                    lp.topMargin = systemBars.top + LoginActivity.sheetTopGap(this);
                    sheetView.setLayoutParams(lp);
                }
                View content = findViewById(R.id.otpContent);
                if (content != null) {
                    int base = Math.round(24 * getResources().getDisplayMetrics().density);
                    content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(),
                            base + (imeVisible ? 0 : systemBars.bottom));
                }
                return insets;
            });
        }

        setupBackPressedHandler();
        View btnBack = findViewById(R.id.btnBack);
        if (btnBack != null) btnBack.setOnClickListener(v -> goBackToLogin());
        playEnterAnimation();
    }

    // ==========================================
    // ПЕРЕХІД "ШТОРКА НА ВЕСЬ ЕКРАН"
    // ==========================================

    private boolean backToLogin = false;

    /** Елементи шторки випливають по черзі (шторку вже розгорнув екран входу). */
    private void playEnterAnimation() {
        android.view.ViewGroup content = findViewById(R.id.otpContent);
        if (content == null) return;
        float dy = 28 * getResources().getDisplayMetrics().density;
        android.view.animation.PathInterpolator ease = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            child.setAlpha(0f);
            child.setTranslationY(dy);
            child.animate().alpha(1f).translationY(0f)
                    .setStartDelay(40L + i * 55L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(ease).start();
        }
        // Клавіатуру — після появи комірок
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            if (isFinishing() || otpInputs[0] == null) return;
            otpInputs[0].requestFocus();
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(otpInputs[0], android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }, 520);
    }

    /** Назад до входу: вміст згасає, а шторку назад стискає LoginActivity. */
    private void goBackToLogin() {
        if (backToLogin) return;
        backToLogin = true;
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        View focus = getCurrentFocus();
        if (imm != null && focus != null) imm.hideSoftInputFromWindow(focus.getWindowToken(), 0);
        View content = findViewById(R.id.otpContent);
        if (content == null) { finish(); return; }
        content.animate().alpha(0f).translationY(20 * getResources().getDisplayMetrics().density)
                .setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(this::finish).start();
    }

    private void initViews() {
        otpInputs[0] = findViewById(R.id.otp1);
        otpInputs[1] = findViewById(R.id.otp2);
        otpInputs[2] = findViewById(R.id.otp3);
        otpInputs[3] = findViewById(R.id.otp4);
        otpInputs[4] = findViewById(R.id.otp5);
        otpInputs[5] = findViewById(R.id.otp6);

        btnVerify = findViewById(R.id.btnVerify);
        verifyProgressBar = findViewById(R.id.verifyProgressBar);
        textOtpSubtitle = findViewById(R.id.textOtpSubtitle);
        textResendTimer = findViewById(R.id.textResendTimer);
        btnResend = findViewById(R.id.btnResend);

        if (userEmail != null) {
            textOtpSubtitle.setText(L.t("Введіть 6-значний код, надісланий на ") + userEmail);
        }
    }

    private void setupListeners() {
        btnVerify.setOnClickListener(v -> verifyOtpCode());

        btnResend.setOnClickListener(v -> {
            resendOtpCode();
            startResendTimer();
        });
    }

    /**
     * Логіка автоматичного переходу фокусу та скидання кольорів
     */
    private void setupOtpInputs() {
        for (int i = 0; i < otpInputs.length; i++) {
            final int currentIndex = i;

            otpInputs[i].addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                    resetInputStyle(otpInputs[currentIndex]);
                }

                @Override
                public void afterTextChanged(Editable s) {
                    // Використовуємо afterTextChanged, щоб клавіатура встигла 100% відрендерити цифру
                    if (s.length() == 1) {

                        // 🔥 МАГІЯ: Цифра красиво "вистрибує" (Pop-ефект)
                        animateDigitAppearance(otpInputs[currentIndex]);

                        // Переходимо на наступне поле
                        if (currentIndex < otpInputs.length - 1) {
                            otpInputs[currentIndex + 1].requestFocus();
                        }
                        // Якщо це остання цифра - перевіряємо код
                        else if (currentIndex == otpInputs.length - 1) {
                            verifyOtpCode();
                        }
                    }
                }
            });

            // Правильна обробка натискання Backspace (видалення)
            otpInputs[i].setOnKeyListener((v, keyCode, event) -> {
                if (keyCode == KeyEvent.KEYCODE_DEL && event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (otpInputs[currentIndex].getText().toString().isEmpty() && currentIndex > 0) {
                        otpInputs[currentIndex - 1].setText(""); // Надійно стираємо попередню цифру
                        otpInputs[currentIndex - 1].requestFocus();
                        resetInputStyle(otpInputs[currentIndex - 1]);
                        return true;
                    }
                }
                return false;
            });
        }

        // Автоматично викликаємо клавіатуру
        otpInputs[0].requestFocus();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.showSoftInput(otpInputs[0], android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }
    }

    /**
     * Анімація появи тексту: цифра з'являється з ефектом збільшення і пружини
     */
    private void animateDigitAppearance(EditText input) {
        input.setScaleX(0.5f);
        input.setScaleY(0.5f);
        input.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP) // Сильна пружина
                .start();
    }

    private void verifyOtpCode() {
        StringBuilder code = new StringBuilder();
        for (EditText input : otpInputs) {
            code.append(input.getText().toString());
        }

        if (code.length() < 6) {
            Toast.makeText(this, L.t("Будь ласка, введіть 6-значний код"), Toast.LENGTH_SHORT).show();
            return;
        }

        if (userEmail == null) return;

        setLoading(true);

        authRepository.verifyOtp(userEmail, code.toString(), new AuthRepository.VerifyOtpCallback() {
            @Override
            public void onSuccess(User user, boolean isNewUser) {
                // Граємо переможну анімацію, а ПІСЛЯ неї переходимо далі
                playSuccessAnimation(() -> {
                    if (isNewUser) {
                        Intent intent = new Intent(OtpActivity.this, RegisterActivity.class);
                        intent.putExtra("EMAIL", userEmail);
                        intent.putExtra("TICKET", user.getToken()); // одноразовий квиток з verify-code
                        startActivity(intent);
                        if (android.os.Build.VERSION.SDK_INT >= 34) {
                            overrideActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_OPEN, R.anim.slide_in_right, R.anim.slide_out_left);
                        } else {
                            //noinspection deprecation
                            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                        }
                        finish();
                    } else {
                        saveSession(user);
                        Intent intent = new Intent(OtpActivity.this, MainActivity.class);
                        intent.putExtra("CURRENT_USER", user);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                    }
                });
            }

            @Override
            public void onError(String message) {
                setLoading(false);
                // Граємо анімацію помилки
                playErrorAnimation();
                Toast.makeText(OtpActivity.this, message, Toast.LENGTH_SHORT).show();
                // Невірний хмарний пароль — квиток ще дійсний, питаємо пароль знову
                if (pendingTicket != null && message != null && message.startsWith(L.t("Невірний пароль"))) {
                    showCloudPasswordDialog(pendingTicket, pendingHint, this);
                }
            }

            @Override
            public void onTwoFactorRequired(String ticket, String hint) {
                pendingTicket = ticket;
                pendingHint = hint;
                setLoading(false);
                showCloudPasswordDialog(ticket, hint, this);
            }
        });
    }

    /** Другий крок входу: хмарний пароль (увімкнений на десктопі). */
    private void showCloudPasswordDialog(String ticket, String hint, AuthRepository.VerifyOtpCallback callback) {
        if (isFinishing() || isDestroyed()) return;
        android.widget.EditText input = new android.widget.EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(hint != null && !hint.isEmpty() ? L.t("Підказка: ") + hint : L.t("Хмарний пароль"));
        com.linkup.linkupmobile.utils.ScreenGuard.sensitiveField(input);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setPadding(pad, pad / 2, pad, 0);
        box.addView(input);

        com.linkup.linkupmobile.utils.ScreenGuard.secure(com.linkup.linkupmobile.utils.Glass.dialog(new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(L.t("Хмарний пароль"))
                .setMessage(L.t("На акаунті увімкнено додатковий пароль. Введіть його, щоб увійти."))
                .setView(box)
                .setCancelable(false)
                .setNegativeButton(L.t("Скасувати"), (d, w) -> playErrorAnimation())
                .setPositiveButton(L.t("Увійти"), (d, w) -> {
                    String password = input.getText().toString();
                    if (password.isEmpty()) {
                        showCloudPasswordDialog(ticket, hint, callback);
                        return;
                    }
                    setLoading(true);
                    authRepository.loginWithPassword(userEmail, ticket, password, callback);
                })
                .show()));
    }

    // ==========================================
    // 🔥 МАГІЯ КОЛЬОРУ ТА АНІМАЦІЙ
    // ==========================================

    /**
     * Каскадно підсвічує віконця зеленим і плавно запускає наступний екран
     */
    private void playSuccessAnimation(Runnable onComplete) {
        verifyProgressBar.setVisibility(View.GONE);
        btnVerify.setText(L.t("Готово"));
        btnVerify.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#00E676"))); // Зелена кнопка

        long delay = 0;
        for (int i = 0; i < otpInputs.length; i++) {
            final EditText input = otpInputs[i];
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                // Фарбуємо в зелений
                input.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#00E676")));
                input.setTextColor(Color.parseColor("#00E676"));

                // Легкий "поп" ефект (збільшення і зменшення)
                input.animate()
                        .scaleX(1.15f)
                        .scaleY(1.15f)
                        .setDuration(100)
                        .withEndAction(() -> {
                            input.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
                        }).start();
            }, delay);
            delay += 80; // Наступна цифра загоряється через 80 мілісекунд
        }

        // Чекаємо завершення каскаду і виконуємо перехід
        new Handler(Looper.getMainLooper()).postDelayed(onComplete, delay + 300);
    }

    /**
     * Фарбує всі віконця в червоний, трясе їх і потім очищає
     */
    private void playErrorAnimation() {
        btnVerify.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FF4C4C"))); // Червона кнопка
        btnVerify.setText(L.t("Помилка"));

        for (EditText input : otpInputs) {
            // Фарбуємо в червоний
            input.setBackgroundTintList(ColorStateList.valueOf(Color.parseColor("#FF4C4C")));
            input.setTextColor(Color.parseColor("#FF4C4C"));

            // Ефект "трясучки" (Shake)
            ObjectAnimator shake = ObjectAnimator.ofFloat(input, "translationX", 0f, 15f, -15f, 15f, -15f, 0f);
            shake.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
            shake.start();
        }

        // Через секунду автоматично очищаємо поля, щоб юзер міг ввести знову
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            for (EditText input : otpInputs) {
                input.setText("");
                resetInputStyle(input);
            }
            btnVerify.setBackgroundTintList(null);
            btnVerify.setText(L.t("Підтвердити"));
            otpInputs[0].requestFocus();

            // Піднімаємо клавіатуру знову
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(android.content.Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(otpInputs[0], android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        }, 1200);
    }

    /**
     * Повертає поле до стандартного білого/скляного вигляду
     */
    private void resetInputStyle(EditText input) {
        input.setBackgroundTintList(null);
        input.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.lu_text_primary));
        input.setScaleX(1f);
        input.setScaleY(1f);
        input.setTranslationX(0f);
    }

    // ==========================================
    // ІНШІ МЕТОДИ
    // ==========================================

    private void saveSession(User user) {
        TokenManager tokenManager = new TokenManager(this);
        tokenManager.saveSession(user.getId(), user.getToken(), user.getFirstName(), user.getAvatarUrl());

        SessionManager sessionManager = new SessionManager(this);
        sessionManager.saveUser(user);
    }

    private void resendOtpCode() {
        if (userEmail == null) return;

        Toast.makeText(this, L.t("Відправляємо код знову..."), Toast.LENGTH_SHORT).show();

        authRepository.sendOtp(userEmail, new AuthRepository.SendOtpCallback() {
            @Override
            public void onSuccess() {
                Toast.makeText(OtpActivity.this, L.t("Код відправлено!"), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onError(String message) {
                Toast.makeText(OtpActivity.this, L.t("Помилка відправки: ") + message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void startResendTimer() {
        btnResend.setVisibility(View.GONE);
        textResendTimer.setVisibility(View.VISIBLE);

        if (resendTimer != null) {
            resendTimer.cancel();
        }

        resendTimer = new CountDownTimer(30000, 1000) {
            public void onTick(long millisUntilFinished) {
                long seconds = millisUntilFinished / 1000;
                textResendTimer.setText(L.t("Надіслати знову через 00:") + (seconds < 10 ? "0" + seconds : seconds));
            }

            public void onFinish() {
                textResendTimer.setVisibility(View.GONE);
                btnResend.setVisibility(View.VISIBLE);
            }
        }.start();
    }

    private void setLoading(boolean isLoading) {
        btnVerify.setEnabled(!isLoading);
        for (EditText input : otpInputs) {
            input.setEnabled(!isLoading);
        }

        if (isLoading) {
            btnVerify.setText("");
            verifyProgressBar.setVisibility(View.VISIBLE);
        } else {
            btnVerify.setText(L.t("Підтвердити"));
            verifyProgressBar.setVisibility(View.GONE);
        }
    }

    private void setupBackPressedHandler() {
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                goBackToLogin();
            }
        });
    }

    @Override
    public void finish() {
        super.finish();
        // Назад до входу — без системної анімації: шторку плавно стискає сам екран входу
        if (backToLogin) {
            if (android.os.Build.VERSION.SDK_INT >= 34) {
                overrideActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_CLOSE, 0, 0);
            } else {
                //noinspection deprecation
                overridePendingTransition(0, 0);
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (resendTimer != null) {
            resendTimer.cancel();
        }
    }
}