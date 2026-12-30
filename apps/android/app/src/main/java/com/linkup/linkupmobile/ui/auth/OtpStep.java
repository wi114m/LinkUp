package com.linkup.linkupmobile.ui.auth;

import android.animation.ObjectAnimator;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.ScreenGuard;
import com.linkup.linkupmobile.utils.SessionManager;
import com.linkup.linkupmobile.utils.TokenManager;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Крок "код з пошти" всередині розгорнутої шторки екрана входу (без окремого вікна).
 * Код вводиться в одне приховане поле (6 комірок — лише відображення): працює вставка, автозаповнення
 * й підказка клавіатури з буфера. Якщо в буфері вже є 6 цифр (скопіювали з листа) — зʼявляється
 * кнопка "Вставити код"; кнопка "Відкрити пошту" веде в поштовий застосунок.
 * Далі — перевірка коду, хмарний пароль, повторна відправка, анімації успіху/помилки.
 */
public class OtpStep {

    public interface Host {
        /** Повернутися до введення email (шторка стискається). */
        void onOtpBack();
    }

    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    private final AppCompatActivity activity;
    private final View root;
    private final Host host;
    private final AuthRepository authRepository = new AuthRepository();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final EditText[] cells = new EditText[6];
    private final AppCompatButton btnVerify;
    private final ProgressBar progress;
    private final TextView subtitle, resendTimerText, btnResend;
    private final ViewGroup content;

    private String email;
    private EditText hidden;
    private TextView pasteChip, mailChip;
    private String clipCode;
    private Runnable onLoginFail;
    private CountDownTimer resendTimer;
    private String pendingTicket, pendingHint;
    private boolean busy = false;

    public OtpStep(AppCompatActivity activity, View root, Host host) {
        this.activity = activity;
        this.root = root;
        this.host = host;
        content = root.findViewById(R.id.otpContent);
        cells[0] = root.findViewById(R.id.otp1);
        cells[1] = root.findViewById(R.id.otp2);
        cells[2] = root.findViewById(R.id.otp3);
        cells[3] = root.findViewById(R.id.otp4);
        cells[4] = root.findViewById(R.id.otp5);
        cells[5] = root.findViewById(R.id.otp6);
        btnVerify = root.findViewById(R.id.btnVerify);
        progress = root.findViewById(R.id.verifyProgressBar);
        subtitle = root.findViewById(R.id.textOtpSubtitle);
        resendTimerText = root.findViewById(R.id.textResendTimer);
        btnResend = root.findViewById(R.id.btnResend);

        root.findViewById(R.id.btnBack).setOnClickListener(v -> host.onOtpBack());
        btnVerify.setOnClickListener(v -> verify());
        btnResend.setOnClickListener(v -> resend());
        setupCells();
        buildHelpers();
        // повернулись із пошти — перевіряємо буфер
        root.getViewTreeObserver().addOnWindowFocusChangeListener(focus -> { if (focus && isShown()) checkClipboard(); });
    }

    // ── Показ / приховування ──

    /** Показати крок для email: елементи випливають по черзі, потім відкривається клавіатура. */
    public void show(String email) {
        this.email = email;
        subtitle.setText(L.t("Введіть 6-значний код, надісланий на\n") + email);
        clearCells();
        setLoading(false);
        root.setVisibility(View.VISIBLE);
        root.setAlpha(1f);

        float dy = dp(28);
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            child.animate().cancel();
            child.setAlpha(0f);
            child.setTranslationY(dy);
            child.animate().alpha(1f).translationY(0f)
                    .setStartDelay(30L + i * 55L).setDuration(Motion.SLOW).setInterpolator(EASE).start();
        }
        startResendTimer();
        handler.postDelayed(() -> {
            if (root.getVisibility() != View.VISIBLE) return;
            focusInput();
            checkClipboard();
        }, 480);
    }

    /** Сховати крок (вміст згасає), потім викликати onHidden. */
    public void hide(Runnable onHidden) {
        hideKeyboard();
        cancelTimer();
        root.animate().alpha(0f).translationY(dp(16)).setDuration(Motion.FAST).setInterpolator(EASE)
                .withEndAction(() -> {
                    root.setVisibility(View.GONE);
                    root.setTranslationY(0f);
                    if (onHidden != null) onHidden.run();
                }).start();
    }

    public boolean isShown() {
        return root.getVisibility() == View.VISIBLE;
    }

    public void release() {
        cancelTimer();
        handler.removeCallbacksAndMessages(null);
    }

    // ── Комірки ──

    private void setupCells() {
        // комірки — лише показ; натискання будь-якої відкриває клавіатуру для прихованого поля,
        // довге — вставляє код із буфера
        for (EditText c : cells) {
            c.setFocusable(false);
            c.setFocusableInTouchMode(false);
            c.setCursorVisible(false);
            c.setLongClickable(false);
            c.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
            c.setOnClickListener(v -> focusInput());
            c.setOnLongClickListener(v -> { pasteFromClipboard(true); return true; });
        }
        View row = root.findViewById(R.id.otpCells);
        row.setOnClickListener(v -> focusInput());

        hidden = new EditText(activity);
        hidden.setInputType(InputType.TYPE_CLASS_NUMBER);
        hidden.setFilters(new InputFilter[]{new InputFilter.LengthFilter(32)});
        hidden.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        hidden.setCursorVisible(false);
        hidden.setBackground(null);
        hidden.setTextColor(Color.TRANSPARENT);
        hidden.setAlpha(0.01f);
        hidden.setAutofillHints("smsOTPCode");
        hidden.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_YES);
        // поле лежить під комірками: довге натискання по ньому дає системне "Вставити"
        ViewGroup parent = (ViewGroup) row.getParent();
        FrameLayout holder = new FrameLayout(activity);
        int idx = parent.indexOfChild(row);
        ViewGroup.LayoutParams rowLp = row.getLayoutParams();
        parent.removeView(row);
        holder.addView(hidden, new FrameLayout.LayoutParams(-1, -1));
        holder.addView(row, new FrameLayout.LayoutParams(-1, -2));
        parent.addView(holder, idx, rowLp);

        hidden.addTextChangedListener(new TextWatcher() {
            private boolean self;
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable e) {
                if (self) return;
                // лишаємо тільки цифри (вставка "Код: 123 456" теж працює), максимум 6
                String digits = e.toString().replaceAll("\\D", "");
                if (digits.length() > 6) digits = digits.substring(0, 6);
                if (!digits.equals(e.toString())) {
                    self = true;
                    e.replace(0, e.length(), digits);
                    self = false;
                }
                render(digits);
                if (digits.length() == 6) verify();
            }
        });
        hidden.setOnEditorActionListener((v, id, ev) -> { verify(); return true; });
        hidden.setOnFocusChangeListener((v, f) -> render(hidden.getText().toString()));
    }

    /** Показ цифр у комірках; активна (наступна) комірка підсвічена. */
    private void render(String digits) {
        boolean focus = hidden != null && hidden.hasFocus();
        for (int i = 0; i < cells.length; i++) {
            String ch = i < digits.length() ? String.valueOf(digits.charAt(i)) : "";
            if (!ch.equals(cells[i].getText().toString())) {
                cells[i].setText(ch);
                if (!ch.isEmpty()) popDigit(cells[i]);
                resetCellStyle(cells[i]);
            }
            cells[i].setActivated(focus && (i == digits.length() || (digits.length() == 6 && i == 5)));
        }
        if (pasteChip != null && !digits.isEmpty()) pasteChip.setVisibility(View.GONE);
    }

    private void focusInput() {
        if (hidden == null || busy) return;
        hidden.requestFocus();
        hidden.setSelection(hidden.getText().length());
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(hidden, InputMethodManager.SHOW_IMPLICIT);
    }

    private void clearCells() {
        if (hidden != null) hidden.setText("");
        for (EditText c : cells) {
            c.setText("");
            resetCellStyle(c);
        }
    }

    // ── Буфер обміну й пошта ──

    /** "Вставити код 123456" і "Відкрити пошту" — під комірками. */
    private void buildHelpers() {
        View holder = (View) root.findViewById(R.id.otpCells).getParent();
        ViewGroup parent = (ViewGroup) holder.getParent();
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER);
        mailChip = chip(L.t("Відкрити пошту"), R.drawable.lu_ic_mark_email, false);
        mailChip.setOnClickListener(v -> openMail());
        pasteChip = chip("", R.drawable.lu_ic_copy, true);
        pasteChip.setVisibility(View.GONE);
        pasteChip.setOnClickListener(v -> pasteFromClipboard(true));
        row.addView(mailChip);
        LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(-2, -2);
        pl.setMarginStart(dp(8));
        row.addView(pasteChip, pl);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(16);
        parent.addView(row, parent.indexOfChild(holder) + 1, lp);
    }

    private TextView chip(String text, int icon, boolean accent) {
        TextView t = new TextView(activity);
        t.setText(text);
        t.setTextSize(13.5f);
        t.setTypeface(LuFont.bold());
        int acc = LuTheme.accent(activity);
        t.setTextColor(accent ? Color.WHITE : acc);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(dp(14), dp(9), dp(16), dp(9));
        t.setCompoundDrawablePadding(dp(7));
        Drawable d = ContextCompat.getDrawable(activity, icon);
        if (d != null) {
            d = d.mutate();
            d.setTint(accent ? Color.WHITE : acc);
            d.setBounds(0, 0, dp(17), dp(17));
            t.setCompoundDrawablesRelative(d, null, null, null);
        }
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        g.setColor(accent ? acc : ColorUtils.setAlphaComponent(acc, 0x1F));
        t.setBackground(g);
        return t;
    }

    /** 6 цифр поспіль у буфері (лист із кодом) — пропонуємо вставити одним тапом. */
    private void checkClipboard() {
        // з Android 12 кожне читання буфера система показує людині — читаємо лише після тапу на «Вставити»
        boolean ask = Build.VERSION.SDK_INT >= 31;
        clipCode = ask ? null : readClipCode();
        boolean show = (ask ? freshText() : clipCode != null) && (hidden == null || hidden.getText().length() == 0) && !busy;
        if (show) {
            pasteChip.setText(ask ? L.t("Вставити ").trim() : L.t("Вставити ") + clipCode);
            if (pasteChip.getVisibility() != View.VISIBLE) {
                pasteChip.setVisibility(View.VISIBLE);
                pasteChip.setScaleX(0.6f);
                pasteChip.setScaleY(0.6f);
                pasteChip.setAlpha(0f);
                pasteChip.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(Motion.SLOW).setInterpolator(Motion.POP).start();
            }
        } else pasteChip.setVisibility(View.GONE);
    }

    /** У буфері щойно скопійований текст (вміст не читаємо, лише опис). */
    private boolean freshText() {
        try {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipDescription d = cm != null && cm.hasPrimaryClip() ? cm.getPrimaryClipDescription() : null;
            return d != null && d.hasMimeType("text/*") && System.currentTimeMillis() - d.getTimestamp() < 3 * 60_000L;
        } catch (Exception e) {
            return false;
        }
    }

    private String readClipCode() {
        try {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip() || cm.getPrimaryClip() == null || cm.getPrimaryClip().getItemCount() == 0) return null;
            CharSequence txt = cm.getPrimaryClip().getItemAt(0).coerceToText(activity);
            if (txt == null) return null;
            Matcher m = Pattern.compile("(?<!\\d)(\\d{3})[ -]?(\\d{3})(?!\\d)").matcher(txt);
            return m.find() ? m.group(1) + m.group(2) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void pasteFromClipboard(boolean fromLongPress) {
        String code = clipCode != null ? clipCode : readClipCode();
        if (code == null) {
            if (fromLongPress) Toast.makeText(activity, L.t("У буфері немає коду"), Toast.LENGTH_SHORT).show();
            return;
        }
        pasteChip.setVisibility(View.GONE);
        hidden.requestFocus();
        hidden.setText(code); // TextWatcher покаже цифри й одразу перевірить
    }

    /** Поштовий застосунок (або вибір, якщо їх кілька). */
    private void openMail() {
        try {
            Intent i = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_EMAIL);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            activity.startActivity(i);
        } catch (Exception e) {
            try {
                activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://mail.google.com")));
            } catch (Exception e2) {
                Toast.makeText(activity, L.t("Не знайдено поштового застосунку"), Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** Вхід за готовим квитком (Google): хмарний пароль і перехід — як після коду. */
    public void loginWithTicket(String email, String ticket, Runnable onFail) {
        this.email = email;
        this.pendingTicket = ticket;
        this.onLoginFail = onFail;
        authRepository.loginWithPassword(email, ticket, null, callback);
    }

    private void popDigit(EditText input) {
        input.setScaleX(0.5f);
        input.setScaleY(0.5f);
        input.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
    }

    private void resetCellStyle(EditText input) {
        input.setBackgroundTintList(null);
        input.setTextColor(ContextCompat.getColor(activity, R.color.lu_text_primary));
        input.setTranslationX(0f);
    }

    // ── Перевірка коду ──

    private void verify() {
        if (busy || email == null) return;
        String code = hidden != null ? hidden.getText().toString() : "";
        if (code.length() < 6) {
            Toast.makeText(activity, L.t("Введіть усі 6 цифр коду"), Toast.LENGTH_SHORT).show();
            return;
        }
        setLoading(true);
        authRepository.verifyOtp(email, code, callback);
    }

    private final AuthRepository.VerifyOtpCallback callback = new AuthRepository.VerifyOtpCallback() {
        @Override
        public void onSuccess(User user, boolean isNewUser) {
            if (activity.isFinishing()) return;
            playSuccess(() -> {
                if (isNewUser) {
                    Intent intent = new Intent(activity, RegisterActivity.class);
                    intent.putExtra("EMAIL", email);
                    intent.putExtra("TICKET", user.getToken()); // одноразовий квиток з verify-code
                    activity.startActivity(intent);
                    //noinspection deprecation
                    activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    activity.finish();
                } else {
                    new TokenManager(activity).saveSession(user.getId(), user.getToken(), user.getFirstName(), user.getAvatarUrl());
                    new SessionManager(activity).saveUser(user);
                    AppLock.markUnlocked(); // щойно увійшли поштою — PIN не питаємо
                    Intent intent = new Intent(activity, MainActivity.class);
                    intent.putExtra("CURRENT_USER", user);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    activity.startActivity(intent);
                    //noinspection deprecation
                    activity.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    activity.finish();
                }
            });
        }

        @Override
        public void onError(String message) {
            if (activity.isFinishing()) return;
            setLoading(false);
            if (onLoginFail != null && !isShown()) { onLoginFail.run(); onLoginFail = null; }
            else playError();
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            // Невірний хмарний пароль — квиток ще дійсний, питаємо пароль знову
            if (pendingTicket != null && message != null && message.startsWith(L.t("Невірний пароль"))) {
                askCloudPassword(pendingTicket, pendingHint);
            }
        }

        @Override
        public void onTwoFactorRequired(String ticket, String hint) {
            pendingTicket = ticket;
            pendingHint = hint;
            setLoading(false);
            askCloudPassword(ticket, hint);
        }
    };

    private void askCloudPassword(String ticket, String hint) {
        if (activity.isFinishing()) return;
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(hint != null && !hint.isEmpty() ? L.t("Підказка: ") + hint : L.t("Хмарний пароль"));
        ScreenGuard.sensitiveField(input);
        FrameLayout box = new FrameLayout(activity);
        box.setPadding(dp(20), dp(10), dp(20), 0);
        box.addView(input);

        ScreenGuard.secure(Glass.dialog(new MaterialAlertDialogBuilder(activity)
                .setTitle(L.t("Хмарний пароль"))
                .setMessage(L.t("На акаунті увімкнено додатковий пароль. Введіть його, щоб увійти."))
                .setView(box)
                .setCancelable(false)
                .setNegativeButton(L.t("Скасувати"), (d, w) -> {
                    if (onLoginFail != null && !isShown()) { onLoginFail.run(); onLoginFail = null; } else playError();
                })
                .setPositiveButton(L.t("Увійти"), (d, w) -> {
                    String password = input.getText().toString();
                    if (password.isEmpty()) {
                        askCloudPassword(ticket, hint);
                        return;
                    }
                    setLoading(true);
                    authRepository.loginWithPassword(email, ticket, password, callback);
                })
                .show()));
    }

    // ── Анімації результату ──

    private void playSuccess(Runnable then) {
        progress.setVisibility(View.GONE);
        int green = Color.parseColor("#2ECC71");
        btnVerify.setText(L.t("Готово"));
        btnVerify.setBackgroundTintList(ColorStateList.valueOf(green));
        long delay = 0;
        for (EditText c : cells) {
            handler.postDelayed(() -> {
                c.setBackgroundTintList(ColorStateList.valueOf(green));
                c.setTextColor(green);
                c.animate().scaleX(1.15f).scaleY(1.15f).setDuration(100)
                        .withEndAction(() -> c.animate().scaleX(1f).scaleY(1f).setDuration(100).start()).start();
            }, delay);
            delay += 70;
        }
        handler.postDelayed(then, delay + 320);
    }

    private void playError() {
        int red = Color.parseColor("#FF6B6B");
        btnVerify.setBackgroundTintList(ColorStateList.valueOf(red));
        btnVerify.setText(L.t("Невірний код"));
        for (EditText c : cells) {
            c.setBackgroundTintList(ColorStateList.valueOf(red));
            c.setTextColor(red);
        }
        View row = root.findViewById(R.id.otpCells);
        ObjectAnimator.ofFloat(row, View.TRANSLATION_X, 0, 16, -16, 10, -10, 4, 0).setDuration(Motion.SLOW).start();
        handler.postDelayed(() -> {
            clearCells();
            btnVerify.setBackgroundTintList(null);
            btnVerify.setText(L.t("Підтвердити"));
            focusInput();
        }, 1100);
    }

    private void setLoading(boolean loading) {
        busy = loading;
        btnVerify.setEnabled(!loading);
        if (hidden != null) hidden.setEnabled(!loading);
        btnVerify.setText(loading ? "" : L.t("Підтвердити"));
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
    }

    // ── Повторна відправка ──

    private void resend() {
        if (email == null) return;
        authRepository.sendOtp(email, new AuthRepository.SendOtpCallback() {
            @Override public void onSuccess() { Toast.makeText(activity, L.t("Новий код надіслано"), Toast.LENGTH_SHORT).show(); }
            @Override public void onError(String message) { Toast.makeText(activity, message, Toast.LENGTH_LONG).show(); }
        });
        startResendTimer();
    }

    private void startResendTimer() {
        cancelTimer();
        btnResend.setVisibility(View.GONE);
        resendTimerText.setVisibility(View.VISIBLE);
        resendTimer = new CountDownTimer(60_000, 1000) {
            @Override public void onTick(long ms) {
                long s = ms / 1000;
                resendTimerText.setText(L.t("Надіслати знову через 0") + (s / 60) + ":" + (s % 60 < 10 ? "0" : "") + (s % 60));
            }
            @Override public void onFinish() {
                resendTimerText.setVisibility(View.GONE);
                btnResend.setVisibility(View.VISIBLE);
            }
        }.start();
    }

    private void cancelTimer() {
        if (resendTimer != null) resendTimer.cancel();
        resendTimer = null;
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) activity.getSystemService(Context.INPUT_METHOD_SERVICE);
        View f = activity.getCurrentFocus();
        if (imm != null && f != null) imm.hideSoftInputFromWindow(f.getWindowToken(), 0);
        if (f != null) f.clearFocus();
    }

    private int dp(int v) {
        return Math.round(v * activity.getResources().getDisplayMetrics().density);
    }
}
