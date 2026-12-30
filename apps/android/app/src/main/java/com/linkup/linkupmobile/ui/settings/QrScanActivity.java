package com.linkup.linkupmobile.ui.settings;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.media.Image;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.OptIn;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.Camera;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ExperimentalGetImage;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.common.util.concurrent.ListenableFuture;
import com.google.mlkit.vision.barcode.BarcodeScanner;
import com.google.mlkit.vision.barcode.BarcodeScannerOptions;
import com.google.mlkit.vision.barcode.BarcodeScanning;
import com.google.mlkit.vision.barcode.common.Barcode;
import com.google.mlkit.vision.common.InputImage;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Сканер QR-коду входу на комп'ютері — у стилі LinkUp: камера на весь екран, затемнення з «вікном»,
 * дужки по кутах і світна лінія, що ходить у вікні. Розпізнає ML Kit на пристрої (через Play-сервіси),
 * приймає лише коди входу LinkUp (з токеном-UUID), решту ігнорує. Результат — EXTRA_QR.
 */
public class QrScanActivity extends LuActivity {

    public static final String EXTRA_QR = "qr";
    private static final Pattern QR_UUID = Pattern.compile("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}");

    private PreviewView preview;
    private Overlay overlay;
    private TextView hint;
    private ImageView torch;
    private Camera camera;
    private boolean torchOn, done;
    private BarcodeScanner scanner;
    private final ExecutorService exec = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String> camPerm = registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> {
        if (ok) startCamera();
        else noPermission();
    });

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(false);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(false);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        float d = getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        preview = new PreviewView(this);
        preview.setScaleType(PreviewView.ScaleType.FILL_CENTER);
        root.addView(preview, new FrameLayout.LayoutParams(-1, -1));
        overlay = new Overlay(this);
        root.addView(overlay, new FrameLayout.LayoutParams(-1, -1));

        // ── верх: закрити + назва ──
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int p = Math.round(16 * d);
        top.setPadding(p, p, p, p);
        ImageView close = glassButton(R.drawable.lu_ic_close, d);
        close.setOnClickListener(v -> finish());
        top.addView(close, new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(44 * d)));
        TextView title = new TextView(this);
        title.setText(L.t("Підключити комп'ютер"));
        title.setTextColor(Color.WHITE);
        title.setTextSize(18);
        title.setTypeface(LuFont.extrabold());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(Math.round(14 * d));
        top.addView(title, tl);
        torch = glassButton(R.drawable.lu_ic_flash, d);
        torch.setOnClickListener(v -> toggleTorch());
        top.addView(torch, new LinearLayout.LayoutParams(Math.round(44 * d), Math.round(44 * d)));
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        // ── низ: підказка на «склі» ──
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cg = new GradientDrawable();
        cg.setCornerRadius(26 * d);
        cg.setColor(0xCC14121F);
        cg.setStroke(Math.max(1, Math.round(d)), 0x26FFFFFF);
        card.setBackground(cg);
        card.setPadding(Math.round(20 * d), Math.round(18 * d), Math.round(20 * d), Math.round(18 * d));
        hint = new TextView(this);
        hint.setText(L.t("Наведіть камеру на QR-код"));
        hint.setTextColor(Color.WHITE);
        hint.setTextSize(16);
        hint.setTypeface(LuFont.bold());
        card.addView(hint);
        TextView how = new TextView(this);
        how.setText(L.t("На комп'ютері відкрийте LinkUp і натисніть «Увійти через QR»."));
        how.setTextColor(0xB3FFFFFF);
        how.setTextSize(13.5f);
        how.setPadding(0, Math.round(6 * d), 0, 0);
        card.addView(how);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        cl.setMargins(Math.round(16 * d), 0, Math.round(16 * d), Math.round(16 * d));
        root.addView(card, cl);

        setContentView(root);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            Insets s = ins.getInsets(WindowInsetsCompat.Type.systemBars());
            top.setPadding(p, s.top + Math.round(8 * d), p, p);
            FrameLayout.LayoutParams l = (FrameLayout.LayoutParams) card.getLayoutParams();
            l.bottomMargin = s.bottom + Math.round(16 * d);
            card.setLayoutParams(l);
            return ins;
        });

        scanner = BarcodeScanning.getClient(new BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build());
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera();
        else camPerm.launch(Manifest.permission.CAMERA);
    }

    private ImageView glassButton(int icon, float d) {
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        i.setColorFilter(Color.WHITE);
        int pad = Math.round(11 * d);
        i.setPadding(pad, pad, pad, pad);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0x6614121F);
        g.setStroke(Math.max(1, Math.round(d)), 0x33FFFFFF);
        i.setBackground(g);
        return i;
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> f = ProcessCameraProvider.getInstance(this);
        f.addListener(() -> {
            try {
                ProcessCameraProvider provider = f.get();
                Preview pv = new Preview.Builder().build();
                pv.setSurfaceProvider(preview.getSurfaceProvider());
                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
                analysis.setAnalyzer(exec, this::analyze);
                provider.unbindAll();
                camera = provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, pv, analysis);
                torch.setVisibility(camera.getCameraInfo().hasFlashUnit() ? View.VISIBLE : View.INVISIBLE);
            } catch (Exception e) {
                hint.setText(L.t("Не вдалося відкрити камеру"));
            }
        }, ContextCompat.getMainExecutor(this));
    }

    @OptIn(markerClass = ExperimentalGetImage.class)
    private void analyze(ImageProxy proxy) {
        Image img = proxy.getImage();
        if (img == null || done) { proxy.close(); return; }
        InputImage in = InputImage.fromMediaImage(img, proxy.getImageInfo().getRotationDegrees());
        scanner.process(in).addOnSuccessListener(list -> {
            if (done || list == null) return;
            for (Barcode bc : list) {
                String raw = bc.getRawValue();
                if (raw != null && QR_UUID.matcher(raw).find()) { found(raw); return; }
            }
            if (!list.isEmpty()) runOnUiThread(() -> hint.setText(L.t("Це не код входу LinkUp")));
        }).addOnCompleteListener(t -> proxy.close());
    }

    /** Знайшли: дужки зеленіють і «стискаються» на коді, коротка вібрація — і повертаємось. */
    private void found(String raw) {
        if (done) return;
        done = true;
        runOnUiThread(() -> {
            overlay.success();
            hint.setText(L.t("Код знайдено ✓"));
            try { overlay.performHapticFeedback(Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY); } catch (Exception ignored) { }
            overlay.postDelayed(() -> {
                setResult(RESULT_OK, new Intent().putExtra(EXTRA_QR, raw));
                finish();
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            }, 420);
        });
    }

    private void toggleTorch() {
        if (camera == null) return;
        torchOn = !torchOn;
        camera.getCameraControl().enableTorch(torchOn);
        GradientDrawable g = (GradientDrawable) torch.getBackground();
        g.setColor(torchOn ? 0xE6FFFFFF : 0x6614121F);
        torch.setColorFilter(torchOn ? 0xFF14121F : Color.WHITE);
    }

    private void noPermission() {
        hint.setText(L.t("Потрібен доступ до камери"));
        hint.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))));
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        exec.shutdown();
        if (scanner != null) scanner.close();
    }

    /** Затемнення з вікном, дужки по кутах і світна лінія сканування. */
    private static final class Overlay extends View {
        private final float d;
        private final Paint scrim = new Paint(Paint.ANTI_ALIAS_FLAG), corner = new Paint(Paint.ANTI_ALIAS_FLAG),
                line = new Paint(Paint.ANTI_ALIAS_FLAG), glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF frame = new RectF();
        private final Path path = new Path();
        private float scan, pulse = 1f;
        private int accent = 0xFF8B7CF6;
        private final ValueAnimator scanAnim;

        Overlay(Context c) {
            super(c);
            d = c.getResources().getDisplayMetrics().density;
            scrim.setColor(0xA614121F);
            corner.setStyle(Paint.Style.STROKE);
            corner.setStrokeWidth(5 * d);
            corner.setStrokeCap(Paint.Cap.ROUND);
            corner.setStrokeJoin(Paint.Join.ROUND);
            corner.setColor(Color.WHITE);
            try { accent = LuTheme.accent(c); } catch (Exception ignored) { }
            scanAnim = ValueAnimator.ofFloat(0f, 1f);
            scanAnim.setDuration(2200);
            scanAnim.setRepeatCount(ValueAnimator.INFINITE);
            scanAnim.setRepeatMode(ValueAnimator.REVERSE);
            scanAnim.setInterpolator(new PathInterpolator(0.45f, 0f, 0.55f, 1f));
            scanAnim.addUpdateListener(a -> { scan = (float) a.getAnimatedValue(); invalidate(); });
        }

        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); scanAnim.start(); }
        @Override protected void onDetachedFromWindow() { scanAnim.cancel(); super.onDetachedFromWindow(); }

        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            float s = Math.min(w, h) * 0.68f, cx = w / 2f, cy = h * 0.45f;
            frame.set(cx - s / 2, cy - s / 2, cx + s / 2, cy + s / 2);
        }

        void success() {
            scanAnim.cancel();
            corner.setColor(0xFF2ECC71);
            ValueAnimator a = ValueAnimator.ofFloat(1f, 0.9f, 1f);
            a.setDuration(380);
            a.addUpdateListener(x -> { pulse = (float) x.getAnimatedValue(); invalidate(); });
            a.start();
        }

        @Override protected void onDraw(Canvas c) {
            float r = 30 * d;
            RectF f = new RectF(frame);
            float shrink = (1f - pulse) * frame.width() / 2f;
            f.inset(shrink, shrink);
            // затемнення з прозорим вікном
            path.reset();
            path.setFillType(Path.FillType.EVEN_ODD);
            path.addRect(0, 0, getWidth(), getHeight(), Path.Direction.CW);
            path.addRoundRect(f, r, r, Path.Direction.CW);
            c.drawPath(path, scrim);
            // світна лінія, що ходить вгору-вниз
            if (scanAnim.isRunning()) {
                float y = f.top + r * 0.6f + (f.height() - r * 1.2f) * scan;
                float gh = 46 * d;
                glow.setShader(new LinearGradient(0, y - gh, 0, y, 0x00000000, (accent & 0x00FFFFFF) | 0x55000000, Shader.TileMode.CLAMP));
                c.drawRect(f.left + 14 * d, y - gh, f.right - 14 * d, y, glow);
                line.setShader(new LinearGradient(f.left, 0, f.right, 0, new int[]{0x00FFFFFF, accent, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
                c.drawRoundRect(f.left + 14 * d, y - 1.5f * d, f.right - 14 * d, y + 1.5f * d, 2 * d, 2 * d, line);
            }
            // дужки по кутах
            float len = 36 * d;
            path.reset();
            path.setFillType(Path.FillType.WINDING);
            path.moveTo(f.left, f.top + len); path.lineTo(f.left, f.top + r); path.quadTo(f.left, f.top, f.left + r, f.top); path.lineTo(f.left + len, f.top);
            path.moveTo(f.right - len, f.top); path.lineTo(f.right - r, f.top); path.quadTo(f.right, f.top, f.right, f.top + r); path.lineTo(f.right, f.top + len);
            path.moveTo(f.right, f.bottom - len); path.lineTo(f.right, f.bottom - r); path.quadTo(f.right, f.bottom, f.right - r, f.bottom); path.lineTo(f.right - len, f.bottom);
            path.moveTo(f.left + len, f.bottom); path.lineTo(f.left + r, f.bottom); path.quadTo(f.left, f.bottom, f.left, f.bottom - r); path.lineTo(f.left, f.bottom - len);
            c.drawPath(path, corner);
        }
    }
}
