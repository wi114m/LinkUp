package com.linkup.linkupmobile.ui.chat;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.transition.ChangeBounds;
import android.transition.ChangeImageTransform;
import android.transition.ChangeTransform;
import android.transition.TransitionSet;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.OvershootInterpolator;
import android.widget.ImageView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.google.common.util.concurrent.ListenableFuture;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.utils.EdgeToEdge;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.SafeArea;
import com.linkup.linkupmobile.utils.TransitionImageCache;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

public class CameraActivity extends LuActivity {

    private ImageCapture imageCapture;
    private PreviewView viewFinder;
    private ImageView transitionImage;
    private View captureButton;
    private ImageView btnClose;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Налаштування анімації
        setupSharedElementTransition();

        EdgeToEdge.apply(this);
        setContentView(R.layout.activity_camera_simple);

        supportPostponeEnterTransition();

        viewFinder = findViewById(R.id.viewFinder);
        transitionImage = findViewById(R.id.transitionImage);
        captureButton = findViewById(R.id.camera_capture_button);
        btnClose = findViewById(R.id.btn_close);
        // видошукач — на весь екран, а хрестик і кнопка знімка — не під годинником / вирізом і не під навігацією
        SafeArea.marginTop(btnClose);
        SafeArea.marginBottom(captureButton);

        // Кнопка «Назад»
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                // Анімація зникнення
                captureButton.animate()
                        .scaleX(0f).scaleY(0f).alpha(0f)
                        .setDuration(Motion.NORMAL)
                        .start();

                btnClose.animate()
                        .alpha(0f)
                        .setDuration(Motion.NORMAL)
                        .start();

                // Повертаємо скріншот для плавності
                if (transitionImage.getVisibility() == View.GONE || transitionImage.getAlpha() < 1f) {
                    transitionImage.setVisibility(View.VISIBLE);
                    transitionImage.animate()
                            .alpha(1f)
                            .setDuration(Motion.NORMAL)
                            .withEndAction(() -> {
                                viewFinder.setVisibility(View.INVISIBLE);
                                finishAfterTransition(); // Системний вихід
                            })
                            .start();
                } else {
                    finishAfterTransition();
                }
            }
        });

        // Клік по хрестику тепер викликає системний "Назад"
        btnClose.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        findViewById(R.id.btnTakePhotoInner).setOnClickListener(v -> takePhoto());
        captureButton.setOnClickListener(v -> takePhoto());

        // Ховаємо елементи на старті
        captureButton.setScaleX(0f);
        captureButton.setScaleY(0f);
        captureButton.setAlpha(0f);
        btnClose.setAlpha(0f);

        // Ставимо картинку
        Bitmap cachedBitmap = TransitionImageCache.getBitmap();
        if (cachedBitmap != null) {
            transitionImage.setImageBitmap(cachedBitmap);
            transitionImage.setVisibility(View.VISIBLE);
        }
        TransitionImageCache.clear();

        // Чекаємо малювання
        viewFinder.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                viewFinder.getViewTreeObserver().removeOnPreDrawListener(this);
                supportStartPostponedEnterTransition();
                return true;
            }
        });

        if (allPermissionsGranted()) {
            viewFinder.postDelayed(this::startCamera, 350);
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 10);
        }
    }

    private void setupSharedElementTransition() {
        TransitionSet transitionSet = new TransitionSet();
        transitionSet.addTransition(new ChangeBounds());
        transitionSet.addTransition(new ChangeTransform());
        transitionSet.addTransition(new ChangeImageTransform());
        transitionSet.setInterpolator(new FastOutSlowInInterpolator());
        transitionSet.setDuration(Motion.SLOW);
        getWindow().setSharedElementEnterTransition(transitionSet);
        getWindow().setSharedElementReturnTransition(transitionSet);
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                Preview preview = new Preview.Builder().build();

                preview.setSurfaceProvider(request -> {
                    viewFinder.getSurfaceProvider().onSurfaceRequested(request);

                    viewFinder.postDelayed(() -> {
                        if (transitionImage != null) {
                            transitionImage.animate()
                                    .alpha(0f)
                                    .setDuration(Motion.SLOW)
                                    .withEndAction(() -> transitionImage.setVisibility(View.GONE))
                                    .start();
                        }

                        // Пружинка появи кнопки
                        captureButton.animate()
                                .scaleX(1f).scaleY(1f).alpha(1f)
                                .setDuration(Motion.SLOW)
                                .setInterpolator(Motion.POP)
                                .start();

                        btnClose.animate().alpha(1f).setDuration(Motion.SLOW).start();

                    }, 150);
                });

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

                try {
                    cameraProvider.unbindAll();
                    cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);
                } catch (Exception exc) {
                    Toast.makeText(this, L.t("Помилка камери"), Toast.LENGTH_SHORT).show();
                }

            } catch (ExecutionException | InterruptedException e) {
                // Ignore
            }
        }, ContextCompat.getMainExecutor(this));
    }

    private void takePhoto() {
        if (imageCapture == null) return;

        View innerBtn = findViewById(R.id.btnTakePhotoInner);
        innerBtn.animate().scaleX(0.85f).scaleY(0.85f).setDuration(100).withEndAction(() ->
                innerBtn.animate().scaleX(1f).scaleY(1f).setDuration(100).start()
        ).start();

        // тимчасовий знімок — у внутрішньому кеші: на Android 10 і старших спільну папку читають інші застосунки
        File camDir = new File(getCacheDir(), "camera");
        //noinspection ResultOfMethodCallIgnored
        camDir.mkdirs();
        File photoFile = new File(camDir,
                new SimpleDateFormat("yyyy-MM-dd-HH-mm-ss-SSS", Locale.US).format(System.currentTimeMillis()) + ".jpg");

        ImageCapture.OutputFileOptions outputOptions = new ImageCapture.OutputFileOptions.Builder(photoFile).build();

        imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(this), new ImageCapture.OnImageSavedCallback() {
            @Override
            public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                Uri savedUri = Uri.fromFile(photoFile);
                Intent resultIntent = new Intent();
                resultIntent.setData(savedUri);
                setResult(RESULT_OK, resultIntent);
                finishAfterTransition();
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                Toast.makeText(CameraActivity.this, L.t("Помилка фото"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // Метод onBackPressed видалено, бо він тепер в Callback

    @Override
    protected void onDestroy() {
        super.onDestroy();
        TransitionImageCache.clear();
    }

    private boolean allPermissionsGranted() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 10) {
            if (allPermissionsGranted()) startCamera(); else finish();
        }
    }
}