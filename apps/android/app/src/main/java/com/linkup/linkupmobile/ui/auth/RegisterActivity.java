package com.linkup.linkupmobile.ui.auth;

import com.linkup.linkupmobile.utils.L;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.PopupWindow;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.AppCompatButton;
import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.bumptech.glide.Glide;
import com.canhub.cropper.CropImageContract;
import com.canhub.cropper.CropImageContractOptions;
import com.canhub.cropper.CropImageOptions;
import com.canhub.cropper.CropImageView;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.FileUtils;

import java.io.File;
import java.util.UUID;

public class RegisterActivity extends AppCompatActivity {

    // UI
    private EditText nameInput, surnameInput;
    private AppCompatButton registerButton;
    private CardView avatarButton, btnAdd;
    private ImageView avatarImage, icCamera;
    private ViewGroup rootLayout;

    // Logic
    private AuthRepository authRepository;
    private File selectedAvatarFile = null;
    private Uri cameraUri = null;
    private String userEmail;
    private String userTicket; // одноразовий квиток з auth/verify-code

    // 1. ЛОГІКА ВИБОРУ ФОТО З ГАЛЕРЕЇ (Android 13+)
    private final ActivityResultLauncher<PickVisualMediaRequest> photoPicker =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) processSelectedImage(uri);
            });

    // 2. ЛОГІКА КАМЕРИ (Запуск самої камери)
    private final ActivityResultLauncher<Uri> cameraLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicture(), success -> {
                if (success) processSelectedImage(cameraUri);
            });

    // 3. 🔥 НОВЕ: ЛОГІКА ЗАПИТУ ДОЗВОЛУ НА КАМЕРУ
    private final ActivityResultLauncher<String> requestCameraPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), isGranted -> {
                if (isGranted) {
                    // Якщо користувач натиснув "Дозволити", одразу відкриваємо камеру
                    openCamera();
                } else {
                    Toast.makeText(this, L.t("Для створення фото потрібен доступ до камери"), Toast.LENGTH_SHORT).show();
                }
            });

    // 4. ЛОГІКА ОБРІЗКИ (Cropper)
    private final ActivityResultLauncher<CropImageContractOptions> cropImageLauncher =
            registerForActivityResult(new CropImageContract(), result -> {
                if (result.isSuccessful() && result.getUriContent() != null) {
                    Uri croppedUri = result.getUriContent();
                    if (icCamera != null) icCamera.setVisibility(View.GONE);
                    Glide.with(this).load(croppedUri).circleCrop().into(avatarImage);
                    try {
                        selectedAvatarFile = FileUtils.getFileFromUri(this, croppedUri);
                    } catch (Exception e) {
                        Toast.makeText(this, L.t("Помилка обробки файлу"), Toast.LENGTH_SHORT).show();
                    }
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setupEdgeToEdge();
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_register);

        authRepository = new AuthRepository();

        userEmail = getIntent().getStringExtra("EMAIL");
        userTicket = getIntent().getStringExtra("TICKET");
        if (userTicket == null || userTicket.isEmpty()) {
            Toast.makeText(this, L.t("Підтвердження пошти застаріло — увійдіть ще раз"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        if (userEmail == null || userEmail.isEmpty()) {
            Toast.makeText(this, L.t("Не вдалося визначити пошту — увійдіть ще раз"), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        initViews();
        setupListeners();
        prefillFromGoogle();

        View root = findViewById(R.id.rootLayout);
        if (root != null) {
            androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
                androidx.core.graphics.Insets systemBars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
                androidx.core.graphics.Insets ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());
                // Клавіатура піднімає шторку; без неї шторка йде до низу, а вміст — над жестовою панеллю
                boolean imeVisible = insets.isVisible(androidx.core.view.WindowInsetsCompat.Type.ime());
                v.setPadding(0, 0, 0, imeVisible ? ime.bottom : 0);
                View sheetView = findViewById(R.id.glassCard);
                if (sheetView != null) {
                    int base = Math.round(22 * getResources().getDisplayMetrics().density);
                    sheetView.setPadding(sheetView.getPaddingLeft(), sheetView.getPaddingTop(), sheetView.getPaddingRight(),
                            base + (imeVisible ? 0 : systemBars.bottom));
                }
                View heroView = findViewById(R.id.heroContainer);
                if (heroView != null) heroView.setPadding(heroView.getPaddingLeft(), systemBars.top, heroView.getPaddingRight(), 0);
                return insets;
            });
        }

        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                finish();
            }
        });

        hideInnerContentForAnimation();
        new Handler(Looper.getMainLooper()).postDelayed(this::animateInnerContentAppearance, 300);
    }

    private void setupEdgeToEdge() {
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей
    }

    private void initViews() {
        rootLayout = findViewById(R.id.rootLayout);
        nameInput = findViewById(R.id.registerFirstName);
        surnameInput = findViewById(R.id.registerLastName);
        registerButton = findViewById(R.id.btnRegister);
        avatarButton = findViewById(R.id.btnAvatar);
        btnAdd = findViewById(R.id.btnAddAvatar);
        avatarImage = findViewById(R.id.regAvatarImage);
        icCamera = findViewById(R.id.icCamera);
    }

    private void setupListeners() {
        avatarButton.setOnClickListener(v -> showAnimatedAvatarMenu());
        btnAdd.setOnClickListener(v -> showAnimatedAvatarMenu());
        registerButton.setOnClickListener(v -> attemptRegistration());
        // Підсвічування активного поля (як на екрані входу)
        View firstField = findViewById(R.id.firstNameField);
        View lastField = findViewById(R.id.lastNameField);
        if (firstField != null) nameInput.setOnFocusChangeListener((v, f) -> firstField.setActivated(f));
        if (lastField != null) surnameInput.setOnFocusChangeListener((v, f) -> lastField.setActivated(f));
        // ім'я — лише літери (латиниця, кирилиця), цифри й кілька знаків: без емодзі та ієрогліфів
        nameInput.setFilters(com.linkup.linkupmobile.utils.NameRules.nameFilters());
        surnameInput.setFilters(com.linkup.linkupmobile.utils.NameRules.nameFilters());
    }

    private void attemptRegistration() {
        String name = nameInput.getText().toString().trim();
        String surname = surnameInput.getText().toString().trim();

        if (name.isEmpty()) {
            nameInput.setError(L.t("Як до вас звертатися?"));
            nameInput.requestFocus();
            return;
        }
        if (!com.linkup.linkupmobile.utils.NameRules.validName(name, false)) {
            nameInput.setError(L.t("Ім'я: літери, цифри й знаки _ . ' ! ? ( ) -"));
            nameInput.requestFocus();
            return;
        }
        if (!com.linkup.linkupmobile.utils.NameRules.validName(surname, true)) {
            surnameInput.setError(L.t("Ім'я: літери, цифри й знаки _ . ' ! ? ( ) -"));
            surnameInput.requestFocus();
            return;
        }
        name = com.linkup.linkupmobile.utils.NameRules.clean(name);
        surname = com.linkup.linkupmobile.utils.NameRules.clean(surname);

        setLoading(true);
        registerButton.setText(L.t("Підготовка..."));

        // Паролів більше немає: акаунт створюється за квитком з коду пошти (auth/register)
        finalizeRegistration(name, surname, userEmail);
    }

    /** Фото з Google (якщо людина не обрала своє). */
    private String googleAvatar;

    /** Прийшли з "Продовжити з Google": імʼя, прізвище й фото вже заповнені — лишається натиснути кнопку. */
    private void prefillFromGoogle() {
        // з Google можуть прийти ієрогліфи чи емодзі — лишаємо тільки дозволене
        String first = com.linkup.linkupmobile.utils.NameRules.strip(getIntent().getStringExtra("FIRST_NAME"));
        String last = com.linkup.linkupmobile.utils.NameRules.strip(getIntent().getStringExtra("LAST_NAME"));
        if (first != null && !first.isEmpty() && nameInput != null) nameInput.setText(first);
        if (last != null && !last.isEmpty() && surnameInput != null) surnameInput.setText(last);
        String pic = getIntent().getStringExtra("AVATAR_URL");
        if (pic != null && pic.startsWith("https://")) {
            googleAvatar = pic.replaceAll("=s\\d+-c$", "=s512-c");
            if (avatarImage != null) {
                com.bumptech.glide.Glide.with(this).load(googleAvatar).circleCrop().into(avatarImage);
                avatarImage.setVisibility(View.VISIBLE);
            }
            if (icCamera != null) icCamera.setVisibility(View.GONE);
        }
    }

    private String generateDefaultAvatar(String name, String surname) {
        if (googleAvatar != null && selectedAvatarFile == null) return googleAvatar;
        String fullName = name.trim() + (surname.isEmpty() ? "" : "+" + surname.trim());
        return "https://ui-avatars.com/api/?name=" + fullName + "&background=random&color=fff&bold=true&size=256";
    }

    private void finalizeRegistration(String name, String surname, String email) {
        registerButton.setText(selectedAvatarFile != null ? L.t("Створення акаунта та фото...") : L.t("Створення акаунта..."));

        authRepository.registerUser(name, surname, email, userTicket, generateDefaultAvatar(name, surname),
                selectedAvatarFile, new AuthRepository.RegisterCallback() {
            @Override
            public void onSuccess(User newUser) {
                saveSession(newUser);
                Toast.makeText(RegisterActivity.this, L.t("Вітаємо в LinkUp!"), Toast.LENGTH_SHORT).show();

                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    com.linkup.linkupmobile.utils.AppLock.markUnlocked();
                    Intent intent = new Intent(RegisterActivity.this, MainActivity.class);
                    intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(intent);

                    if (android.os.Build.VERSION.SDK_INT >= 34) {
                        overrideActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in, android.R.anim.fade_out);
                    } else {
                        //noinspection deprecation
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                    }
                    finish();
                }, 500);
            }

            @Override
            public void onError(String message) {
                setLoading(false);
                Toast.makeText(RegisterActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void saveSession(User user) {
        com.linkup.linkupmobile.utils.TokenManager tokenManager = new com.linkup.linkupmobile.utils.TokenManager(this);
        tokenManager.saveSession(user.getId(), user.getToken(), user.getFirstName(), user.getAvatarUrl());

        com.linkup.linkupmobile.utils.SessionManager sessionManager = new com.linkup.linkupmobile.utils.SessionManager(this);
        sessionManager.saveUser(user);
    }

    private void setLoading(boolean isLoading) {
        registerButton.setEnabled(!isLoading);
        nameInput.setEnabled(!isLoading);
        surnameInput.setEnabled(!isLoading);
        avatarButton.setEnabled(!isLoading);
        btnAdd.setEnabled(!isLoading);
        if (!isLoading) registerButton.setText(L.t("Завершити"));
    }

    // ==========================================
    // 🔥 МАГІЯ АНІМОВАНОГО МЕНЮ АВАТАРКИ
    // ==========================================

    private void showAnimatedAvatarMenu() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        View dimView = new View(this);
        dimView.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        dimView.setBackgroundColor(0x99000000);
        dimView.setAlpha(0f);
        overlay.addView(dimView);

        // Інфлейтимо вікно з правильним ID
        View menuView = getLayoutInflater().inflate(R.layout.pop_up_avatar_choice, overlay, false);

        int width = (int)(180 * getResources().getDisplayMetrics().density);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT);

        int[] location = new int[2];
        btnAdd.getLocationOnScreen(location);

        int xOffset = location[0] - width + btnAdd.getWidth() + (int)(16 * getResources().getDisplayMetrics().density);
        int yOffset = location[1] - (int)(100 * getResources().getDisplayMetrics().density);

        params.leftMargin = xOffset;
        params.topMargin = yOffset;
        menuView.setLayoutParams(params);
        menuView.setVisibility(View.INVISIBLE);
        overlay.addView(menuView);

        PopupWindow popupWindow = new PopupWindow(overlay,
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT, true);
        popupWindow.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        popupWindow.setAnimationStyle(0);
        popupWindow.showAtLocation(avatarButton, android.view.Gravity.NO_GRAVITY, 0, 0);

        final int cx = (location[0] + btnAdd.getWidth() / 2) - xOffset;
        final int cy = (location[1] + btnAdd.getHeight() / 2) - yOffset;
        final float startRadius = btnAdd.getWidth() / 2f;

        // Анімація ПОЯВИ
        menuView.post(() -> {
            float endRadius = (float) Math.hypot(menuView.getWidth(), menuView.getHeight());

            Animator reveal = ViewAnimationUtils.createCircularReveal(menuView, cx, cy, startRadius, endRadius);
            reveal.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
            reveal.setInterpolator(new DecelerateInterpolator(1.5f));

            menuView.setVisibility(View.VISIBLE);
            btnAdd.setVisibility(View.INVISIBLE);

            dimView.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();

            if(menuView instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) menuView;
                for(int i = 0; i < group.getChildCount(); i++) {
                    View child = group.getChildAt(i);
                    child.setAlpha(0f);
                    child.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setStartDelay(100).start();
                }
            }
            reveal.start();
        });

        // Анімація ЗНИКНЕННЯ
        Runnable closeMenu = new Runnable() {
            boolean isClosing = false;
            @Override
            public void run() {
                if(isClosing) return;
                isClosing = true;

                float startR = (float) Math.hypot(menuView.getWidth(), menuView.getHeight());
                float endR = btnAdd.getWidth() / 2f;

                Animator conceal = ViewAnimationUtils.createCircularReveal(menuView, cx, cy, startR, endR);
                conceal.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
                conceal.setInterpolator(new AccelerateDecelerateInterpolator());

                dimView.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();

                if(menuView instanceof ViewGroup) {
                    ViewGroup group = (ViewGroup) menuView;
                    for(int i = 0; i < group.getChildCount(); i++) {
                        group.getChildAt(i).animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
                    }
                }

                conceal.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        menuView.setVisibility(View.INVISIBLE);
                        popupWindow.dismiss();

                        btnAdd.setVisibility(View.VISIBLE);
                        btnAdd.setScaleX(0.8f);
                        btnAdd.setScaleY(0.8f);
                        btnAdd.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                                .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
                    }
                });
                conceal.start();
            }
        };

        dimView.setOnClickListener(v -> closeMenu.run());

        // Обробка кнопок меню
        View menuGallery = menuView.findViewById(R.id.menuOptionGallery);
        View menuCamera = menuView.findViewById(R.id.menuOptionCamera);

        if (menuGallery != null) {
            menuGallery.setOnClickListener(v -> {
                closeMenu.run();
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    photoPicker.launch(new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
                }, 300);
            });
        }

        if (menuCamera != null) {
            menuCamera.setOnClickListener(v -> {
                closeMenu.run();
                new Handler(Looper.getMainLooper()).postDelayed(this::checkCameraPermissionAndOpen, 300);
            });
        }
    }

    // 🔥 НОВЕ: ПЕРЕВІРКА ТА ЗАПИТ ДОЗВОЛУ ПЕРЕД ВІДКРИТТЯМ КАМЕРИ
    private void checkCameraPermissionAndOpen() {
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            // Дозвіл вже є, відкриваємо камеру
            openCamera();
        } else {
            // Дозволу немає, викликаємо системне віконце запиту
            requestCameraPermissionLauncher.launch(android.Manifest.permission.CAMERA);
        }
    }

    private void openCamera() {
        try {
            File dir = new File(getCacheDir(), "camera");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File photoFile = new File(dir, "temp_avatar.jpg");
            cameraUri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", photoFile);
            cameraLauncher.launch(cameraUri);
        } catch (Exception e) {
            Toast.makeText(this, L.t("Помилка відкриття камери"), Toast.LENGTH_SHORT).show();
            e.printStackTrace(); // Записуємо помилку в логи для дебагу
        }
    }

    private void processSelectedImage(Uri uri) {
        try {
            CropImageOptions options = com.linkup.linkupmobile.utils.CropStyle.avatar(this); // кругла 1:1, у стилі LinkUp
            cropImageLauncher.launch(new CropImageContractOptions(uri, options));
        } catch (Exception e) {
            Toast.makeText(this, L.t("Помилка обробки фотографії"), Toast.LENGTH_SHORT).show();
            e.printStackTrace();
        }
    }

    // ==========================================
    // АНІМАЦІЇ ПОЯВИ ЕКРАНУ
    // ==========================================

    private void hideInnerContentForAnimation() {
        View[] viewsToHide = {
                findViewById(R.id.textTitleLinkUp),
                findViewById(R.id.textSubtitle),
                findViewById(R.id.avatarContainer),
                findViewById(R.id.glassCard),
                findViewById(R.id.btnRegisterContainer)
        };

        for (View v : viewsToHide) {
            if (v != null) {
                v.setAlpha(0f);
                v.setTranslationY(40f);
            }
        }
    }

    private void animateInnerContentAppearance() {
        View[] viewsToAnimate = {
                findViewById(R.id.textTitleLinkUp),
                findViewById(R.id.textSubtitle),
                findViewById(R.id.avatarContainer),
                findViewById(R.id.glassCard),
                findViewById(R.id.btnRegisterContainer)
        };

        long delay = 0;

        for (View v : viewsToAnimate) {
            if (v != null) {
                ObjectAnimator alpha = ObjectAnimator.ofFloat(v, "alpha", 0f, 1f);
                ObjectAnimator moveY = ObjectAnimator.ofFloat(v, "translationY", 40f, 0f);

                alpha.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
                moveY.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);

                alpha.setStartDelay(delay);
                moveY.setStartDelay(delay);

                alpha.setInterpolator(new DecelerateInterpolator(1.5f));
                moveY.setInterpolator(new DecelerateInterpolator(1.5f));

                alpha.start();
                moveY.start();

                delay += 70;
            }
        }
    }

    @Override
    public void finish() {
        super.finish();
        if (android.os.Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(android.app.Activity.OVERRIDE_TRANSITION_CLOSE, R.anim.slide_in_left, R.anim.slide_out_right);
        } else {
            //noinspection deprecation
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
        }
    }
}