package com.linkup.linkupmobile.ui.settings;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.SafeArea;

import java.util.Locale;

/**
 * Сторінка оплати LiqPay всередині застосунку. Коли LiqPay повертає на адресу result_url
 * (billing?done=1), вікно закривається з RESULT_OK, і екран Premium одразу перевіряє оплату.
 * Посилання на банківські застосунки (Приват24, mono тощо) відкриваються зовні.
 */
public class PaymentActivity extends LuActivity {

    public static final String EXTRA_URL = "url", EXTRA_RESULT_URL = "result_url";

    private WebView web;
    private String resultUrl;
    private boolean done;

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String url = getIntent().getStringExtra(EXTRA_URL);
        resultUrl = getIntent().getStringExtra(EXTRA_RESULT_URL);
        if (url == null) { finish(); return; }
        int accent = LuTheme.accent(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.lu_bg_solid));

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(8), dp(6), dp(16), dp(6));
        ImageView close = new ImageView(this);
        close.setImageResource(R.drawable.lu_ic_close_dark);
        close.setColorFilter(getColor(R.color.lu_text_primary));
        close.setPadding(dp(12), dp(12), dp(12), dp(12));
        close.setOnClickListener(v -> leave());
        bar.addView(close, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText(L.t("Оплата LinkUp Premium"));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        t.setTypeface(LuFont.bold());
        t.setTextColor(getColor(R.color.lu_text_primary));
        titles.addView(t);
        LinearLayout secure = new LinearLayout(this);
        secure.setGravity(Gravity.CENTER_VERTICAL);
        ImageView lock = new ImageView(this);
        lock.setImageResource(R.drawable.lu_ic_lock);
        lock.setColorFilter(0xFF2ECC71);
        secure.addView(lock, new LinearLayout.LayoutParams(dp(12), dp(12)));
        TextView s = new TextView(this);
        s.setText(L.t("Захищене з'єднання · LiqPay"));
        s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        s.setTextColor(getColor(R.color.lu_text_secondary));
        s.setPadding(dp(5), 0, 0, 0);
        secure.addView(s);
        titles.addView(secure);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(6));
        bar.addView(titles, tl);
        root.addView(bar);

        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setProgressTintList(ColorStateList.valueOf(accent));
        progress.setProgressBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        root.addView(progress, new LinearLayout.LayoutParams(-1, dp(3)));

        FrameLayout box = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        float r = dp(24);
        g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        g.setColor(Color.WHITE);
        box.setBackground(g);
        box.setClipToOutline(true);
        web = new WebView(this);
        box.addView(web, new FrameLayout.LayoutParams(-1, -1));
        root.addView(box, new LinearLayout.LayoutParams(-1, 0, 1f));
        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets b = Insets.max(SafeArea.of(insets), insets.getInsets(WindowInsetsCompat.Type.ime()));
            v.setPadding(0, b.top, 0, b.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setSupportMultipleWindows(false);
        ws.setAllowFileAccess(false);
        ws.setAllowContentAccess(false);
        ws.setGeolocationEnabled(false);
        ws.setSaveFormData(false);
        ws.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int p) {
                progress.setProgress(p);
                progress.animate().alpha(p >= 100 ? 0f : 1f).setDuration(Motion.NORMAL).start();
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return handle(req.getUrl().toString());
            }

            @Override
            public void onPageStarted(WebView view, String u, Bitmap favicon) {
                if (isResult(u)) finishPaid();
            }
        });
        web.loadUrl(url);

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (web.canGoBack()) web.goBack();
                else leave();
            }
        });
    }

    private boolean isResult(String u) {
        return u != null && resultUrl != null && u.startsWith(resultUrl);
    }

    private boolean handle(String u) {
        if (isResult(u)) { finishPaid(); return true; }
        if (u.startsWith("https://")) return false;
        if (u.startsWith("http://")) return true; // без шифрування на сторінці оплати не ходимо
        String low = u.toLowerCase(Locale.ROOT);
        if (low.startsWith("javascript:") || low.startsWith("file:") || low.startsWith("content:") || low.startsWith("data:"))
            return true;
        // privat24:, intent:, monobank: тощо — у застосунок банку, але тільки як "відкрити посилання":
        // сторінка не може назвати конкретний компонент чи запустити щось усередині LinkUp
        try {
            Intent i = low.startsWith("intent:") ? Intent.parseUri(u, Intent.URI_INTENT_SCHEME) : new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            i.addCategory(Intent.CATEGORY_BROWSABLE);
            i.setComponent(null);
            i.setSelector(null);
            if (getPackageName().equals(i.getPackage())) return true;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) { }
        return true;
    }

    private void finishPaid() {
        if (done) return;
        done = true;
        setResult(RESULT_OK);
        finish();
    }

    private void leave() {
        Glass.dialog(new MaterialAlertDialogBuilder(this)
                .setTitle(L.t("Закрити оплату?"))
                .setMessage(L.t("Якщо ви вже оплатили, Premium з'явиться за хвилину."))
                .setNegativeButton(L.t("Залишитись"), null)
                .setPositiveButton(L.t("Закрити"), (d, w) -> { setResult(RESULT_OK); finish(); })
                .show());
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
