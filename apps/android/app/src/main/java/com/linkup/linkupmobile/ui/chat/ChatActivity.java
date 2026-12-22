package com.linkup.linkupmobile.ui.chat;

import com.linkup.linkupmobile.utils.L;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.bumptech.glide.Glide;
import com.google.common.util.concurrent.ListenableFuture;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.RealtimeManager;
import com.linkup.linkupmobile.data.repository.Bots;
import com.linkup.linkupmobile.ui.adapters.MessageAdapter;
import com.linkup.linkupmobile.ui.auth.LoginActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutionException;

public class ChatActivity extends AppCompatActivity implements FloatingPlayer.Host {

    // Перехід із головного: рядок чату розгортається у весь екран (container transform)
    public static final String SHARED_NAME = "lu_chat_container";
    public static final String EXTRA_SHARED = "SHARED_TRANSITION";
    public static final String EXTRA_START_COLOR = "SHARED_START_COLOR";
    private boolean sharedTransition = false;
    private boolean transitionRunning = false;
    private boolean depthTransition = false;
    private Runnable afterTransition;

    private String chatId;
    private String chatName;
    private String chatAvatarUrl;
    private String currentUserId;
    private RecyclerView messagesRecyclerView;
    private EditText inputMessage;
    private android.widget.LinearLayout skeletonLayout;
    private ObjectAnimator skeletonAnimator;
    private MessageAdapter messageAdapter;
    private List<Message> messageList = new ArrayList<>();
    private ChatRepository chatRepository;
    private View messageContextMenuOverlay;
    private View contextMenuDimBackground;
    private android.widget.FrameLayout clonedMessageContainer;
    private View contextMenuPanel;
    private View currentSelectedMessageView;
    private float originalMessageY;
    private Message currentSelectedMessage = null;
    private Message messageBeingEdited = null;
    private View editPreviewLayout;
    private TextView tvEditPreviewText;
    private ImageView btnSend;
    private View userProfileOverlay;
    private View profileDimBackground;
    private ImageView profileExpandedAvatar;
    private View profileInfoPanel;
    private TextView profileInfoName, profileInfoEmail, profileInfoAbout;
    private float profileAvatarOriginalX;
    private float profileAvatarOriginalY;
    private float profileAvatarOriginalScale;
    private ImageView currentHiddenSmallAvatarView;
    private View attachmentMenuLayout;
    private View attachmentDimBackground;
    private RecyclerView attachmentRecyclerView;
    private boolean isAttachmentMenuOpen = false;
    private TextView tvEmptyGallery;
    private com.google.android.material.bottomsheet.BottomSheetBehavior<View> bottomSheetBehavior;
    private com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton btnSendAttachments;
    private View photoPreviewOverlay;
    private com.github.chrisbanes.photoview.PhotoView imgPreviewFull;
    private ImageView btnClosePreview;
    private AttachAdapter attachAdapter;
    private com.google.android.material.floatingactionbutton.FloatingActionButton btnSendFromPreview;
    private android.net.Uri currentlyPreviewedUri;
    private String otherUserId;
    private float startScale;
    private int startX;
    private int startY;
    private View currentThumbView;
    private android.view.ViewGroup cameraFullContainer;
    private androidx.cardview.widget.CardView cameraTransitionCard;
    private androidx.camera.view.PreviewView cameraFullPreview;
    private View cameraControlsOverlay;
    private View btnTakePhoto;
    private View btnTakePhotoInner;
    private androidx.camera.core.ImageCapture imageCapture;
    private View currentCameraSourceView;
    public boolean isCameraExpanded = false;
    private RealtimeManager realtimeManager;
    private String chatType; // private | group | channel | notes (з MainActivity)
    // Завантаження: мережа вже відповіла / уся історія завантажена / іде догрузка / що вже позначили прочитаним
    private boolean netLoaded, fullHistory, historyLoading;
    // Повідомлення вже показано з пам'яті (без скелета й повторної появи) / застосувати навіть під час анімації
    private boolean instantShown, applyNow;

    // ── Відповіді, пересилання, міні-плеєр ──
    private Message replyingTo;          // на яке повідомлення відповідаємо
    private String flightReplyId;        // відповідь для бульбашки, що зараз "летить" з поля вводу
    private String pendingJump;          // перейти до повідомлення, щойно довантажиться історія
    private MiniPlayer miniPlayer;
    /** Черга голосових цього чату: після одного — наступне нижче. */
    private final VoicePlayer.Queue chatQueue = after -> {
        int i = indexOfMessage(after.id);
        if (i < 0) return null;
        for (int j = i + 1; j < messageList.size(); j++) {
            Message m = messageList.get(j);
            VoicePlayer.Track t = MediaBinder.track(m, com.linkup.linkupmobile.data.api.MediaInfo.parse(m.getRaw()), isMine(m), chatId);
            if (t != null && t.voice == after.voice) return t;
        }
        return null;
    };

    public String currentChatId() { return chatId; }

    private boolean isMine(Message m) {
        return m != null && m.getSenderId() != null && m.getSenderId().equals(currentUserId);
    }

    private int indexOfMessage(String id) {
        if (id == null) return -1;
        for (int i = messageList.size() - 1; i >= 0; i--) if (id.equals(messageList.get(i).getId())) return i;
        return -1;
    }
    private String lastMarkedId;
    private static long lastVerifyAt;
    private androidx.recyclerview.widget.RecyclerView recyclerView;

    // 🔥 СЛУХАЧ РЕАЛ-ТАЙМ СИГНАЛІВ ВІД FIREBASE 🔥
    /** Чат, який зараз відкритий на екрані (пуш про нього не показуємо — повідомлення й так зʼявиться). */
    public static volatile String visibleChatId;
    /** Чат, з якого щойно вийшли: головний одразу підставляє його останнє повідомлення в список. */
    public static volatile String lastClosedChatId;

    private final BroadcastReceiver messageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            // Як тільки Firebase Service кричить "Нове повідомлення!", ми тихо оновлюємо список
            loadMessagesFromDatabase(true);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // 1. Екран Edge-to-Edge
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей

        sharedTransition = getIntent().getBooleanExtra(EXTRA_SHARED, false);
        if (sharedTransition) setupContainerTransform();

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        com.linkup.linkupmobile.utils.LuTheme.applyChatBackground(findViewById(R.id.chatRootLayout)); // фон чату з «Оформлення»
        setupGlass();
        if (sharedTransition) findViewById(android.R.id.content).setTransitionName(SHARED_NAME);
        depthTransition = !sharedTransition && getIntent().getBooleanExtra(DepthTransition.EXTRA, false);
        if (depthTransition) {
            if (Build.VERSION.SDK_INT >= 34) {
                overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
                overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
            }
            transitionRunning = true;
            if (DepthTransition.enter(this, findViewById(R.id.avatarWrapper), this::onEnterTransitionDone)) {
                new Handler(Looper.getMainLooper()).postDelayed(this::onEnterTransitionDone, 1500); // страховка
            } else {
                depthTransition = false;
                transitionRunning = false;
            }
        }
        if (sharedTransition) {
            // Чекаємо перший кадр розмітки — інакше перші кадри анімації "смикаються"
            postponeEnterTransition();
            androidx.core.view.OneShotPreDrawListener.add(findViewById(android.R.id.content), this::startPostponedEnterTransition);
            new Handler(Looper.getMainLooper()).postDelayed(this::startPostponedEnterTransition, 400); // страховка
            new Handler(Looper.getMainLooper()).postDelayed(this::onEnterTransitionDone, 1200); // якщо анімацію перервали
        }

        // 2. Ініціалізація
        com.linkup.linkupmobile.utils.SessionManager sessionManager = new com.linkup.linkupmobile.utils.SessionManager(this);
        chatRepository = new ChatRepository();

        // 3. Дані з Intent
        chatId = getIntent().getStringExtra("CHAT_ID");
        chatName = getIntent().getStringExtra("CHAT_NAME");
        chatAvatarUrl = getIntent().getStringExtra("CHAT_AVATAR");
        otherUserId = getIntent().getStringExtra("OTHER_USER_ID");
        currentUserId = getIntent().getStringExtra("CURRENT_USER_ID");
        chatType = getIntent().getStringExtra("CHAT_TYPE");
        if (currentUserId == null || currentUserId.isEmpty()) currentUserId = com.linkup.linkupmobile.data.api.EdgeClient.getMyUserId();

        if (currentUserId == null && sessionManager.getCurrentUser() != null) {
            currentUserId = sessionManager.getCurrentUser().getId();
        }

        // 4. UI
        initViews();
        TextView tvHeaderName = findViewById(R.id.chatHeaderName);
        ImageView ivHeaderAvatar = findViewById(R.id.chatHeaderAvatar);

        // 🔥 ФІКС 1: РОЗШИФРОВКА "ПОДВІЙНОГО" ІМЕНІ (Ім'я + Прізвище)
        if (chatName != null && chatName.contains(" ")) {
            android.util.Log.e("ChatDebug", "Attempting to decrypt split name...");
            String[] parts = chatName.split(" ");
            StringBuilder decryptedFullName = new StringBuilder();

            for (String part : parts) {
                try {
                    if (part.length() > 10) { // Схоже на зашифрований блок
                        String dec = com.linkup.linkupmobile.utils.SecurityUtils.decrypt(part);
                        decryptedFullName.append(dec != null ? dec : part).append(" ");
                    } else {
                        decryptedFullName.append(part).append(" ");
                    }
                } catch (Exception e) {
                    decryptedFullName.append(part).append(" ");
                }
            }
            chatName = decryptedFullName.toString().trim();
            // (налагоджувальний журнал з іменем чату прибрано)
        }
        else if (chatName != null && chatName.length() > 20) {
            try {
                String dec = com.linkup.linkupmobile.utils.SecurityUtils.decrypt(chatName);
                if (dec != null) chatName = dec;
            } catch (Exception e) {}
        }

        tvHeaderName.setText(chatName != null ? chatName : L.t("Чат"));

        // 5. Пошук профілю (якщо otherUserId все ще null)
        boolean isGlobalChat = "00000000-0000-0000-0000-000000000000".equals(chatId);
        boolean isPersonalChat = chatType == null || "private".equals(chatType);
        if (!isGlobalChat && isPersonalChat) {
            if (otherUserId == null && chatId != null) {
                // Спробуємо отримати останнє повідомлення, щоб витягнути ID відправника
                chatRepository.getChatMessages(chatId, 30, new ChatRepository.LoadMessagesCallback() {
                    @Override
                    public void onSuccess(List<com.linkup.linkupmobile.data.model.Message> messages) {
                        for (com.linkup.linkupmobile.data.model.Message m : messages) {
                            if (!m.getSenderId().equals(currentUserId)) {
                                otherUserId = m.getSenderId();
                                loadUserProfile(otherUserId, tvHeaderName, ivHeaderAvatar);
                                break;
                            }
                        }
                    }
                    @Override public void onError(String m) { android.util.Log.e("ChatDebug", "Msg load fail: " + m); }
                });
            } else if (otherUserId != null) {
                loadUserProfile(otherUserId, tvHeaderName, ivHeaderAvatar);
            }
        }

        // 6. Realtime (спрощений блок)
        // Нові повідомлення — опитуванням Edge Function messages/list (як на десктопі)
        com.linkup.linkupmobile.utils.UiSounds.warmUp(this);
        realtimeManager = new RealtimeManager();
        realtimeManager.setChangeListener(new RealtimeManager.ChangeListener() {
            @Override public void onDeleted(String id) { runOnUiThread(() -> applyRemoteDelete(id)); }
            @Override public void onEdited(Message m) { runOnUiThread(() -> applyRemoteEdit(m)); }
        });

        realtimeManager.setMyUserId(currentUserId);
        realtimeManager.setCallback(rawMessage -> {
            runOnUiThread(() -> {
                // Не дублюємо повідомлення, яке вже є в списку
                for (Message existing : messageList) {
                    if (rawMessage.getId() != null && rawMessage.getId().equals(existing.getId())) return;
                }
                String content = rawMessage.getContent();
                String imageUrl = rawMessage.getImageUrl();

                // 1. Текст уже розшифровано на сервері

                // 🔥 ФІКС: Якщо це фото-повідомлення, примусово зануляємо текст.
                // Це гарантує, що адаптер намалює тільки картинку без зайвих підписів.
                if (imageUrl != null && !imageUrl.isEmpty()) {
                    content = null;
                }

                // 2. Створюємо об'єкт повідомлення
                Message finalMessage = new Message(
                        rawMessage.getId(),
                        rawMessage.getSenderId(),
                        content,
                        rawMessage.getTimestamp() != null && !rawMessage.getTimestamp().isEmpty() ? rawMessage.getTimestamp() : L.t("Зараз"),
                        rawMessage.getSenderName() != null ? rawMessage.getSenderName() : tvHeaderName.getText().toString().replace("￼", "").trim(),
                        rawMessage.getSenderAvatarUrl(),
                        imageUrl
                );
                finalMessage.setRaw(rawMessage.getRaw());
                finalMessage.setCreatedAt(rawMessage.getCreatedAt());
                finalMessage.setChatId(chatId);
                finalMessage.setReplyToId(rawMessage.getReplyToId());
                finalMessage.setForwardFrom(rawMessage.getForwardFromId(), rawMessage.getForwardFromName());
                finalMessage.setMentionsMe(rawMessage.isMentionsMe());

                finalMessage.setEdited(rawMessage.isEdited());
                finalMessage.setReactions(rawMessage.getReactions());

                // 3. На своє місце за серверним часом; униз прокручує лише «прилипання» (якщо користувач унизу)
                if (messageAdapter != null) insertByTime(finalMessage);
                if (finalMessage.getSenderId() != null && !finalMessage.getSenderId().equals(currentUserId) && hasWindowFocus())
                    com.linkup.linkupmobile.utils.UiSounds.play(this, com.linkup.linkupmobile.utils.UiSounds.RECEIVE);
            });
        });
        // Власне повідомлення повернулося із сервера — серверний id і час замість локальних
        realtimeManager.setOwnListener(m -> runOnUiThread(() -> adoptOwn(m)));
        // Нові повідомлення бота — вже з кнопками; кожне друге коло — кнопки, що змінились
        realtimeManager.setGate(this::holdForKeyboards);
        realtimeManager.setTick(round -> { if (round % 2 == 0) pollKeyboards(); });

        // Решта ініціалізацій
        initContextMenuViews();
        initUserProfileViews();
        setupInsets();
        setupBackButton();
        startBackgroundBlobsAnimation();
        LinearLayoutManager messagesLm = new LinearLayoutManager(this);
        messagesLm.setStackFromEnd(true);
        messagesRecyclerView.setLayoutManager(messagesLm);
        setupChatChrome();
        setupStickyBottom();
        setupChannelInput();
        setupCallButtons();
        setupStreakChip();
        setupSearch();
        setupPicking();
        setupPinnedBar();
        setupScheduled();
        setupMentions();
        setupBots();
        loadMyName();
        setupTypingSend();
        setupRichInput();
        consumeShare(savedInstanceState);
        restoreDraft();
        messagesRecyclerView.setItemAnimator(null);
        messagesRecyclerView.setHasFixedSize(true);
        // свайп повідомлення вліво — відповісти
        new androidx.recyclerview.widget.ItemTouchHelper(new ReplySwipe(this, new ReplySwipe.Host() {
            @Override public boolean canReply(int pos) {
                if (pos < 0 || pos >= messageList.size()) return false;
                if (messageAdapter != null && messageAdapter.isPicking()) return false; // у режимі вибору свайп не відповідає
                Message m = messageList.get(pos);
                String raw = m.getRaw();
                return m.getId() != null && !m.getId().startsWith("temp_") && (raw == null || !raw.startsWith("CALL:") && !raw.startsWith("SECRET_TTL:"));
            }
            @Override public void reply(int pos) { if (pos >= 0 && pos < messageList.size()) startReply(messageList.get(pos)); }
        })).attachToRecyclerView(messagesRecyclerView);
        setupMiniPlayer();
        VoicePlayer.get().setQueue(chatQueue);
        // відкрили з міні-плеєра на головному — до повідомлення, що грає
        final String jumpTo = getIntent().getStringExtra("JUMP_TO");
        if (jumpTo != null) messagesRecyclerView.postDelayed(() -> { if (!isFinishing()) jumpToMessage(jumpTo); }, 900); // розмір списку не залежить від вмісту — без зайвих перерахунків розмітки
        messagesRecyclerView.setItemViewCacheSize(com.linkup.linkupmobile.utils.Perf.isLowEnd(this) ? 4 : 12);
        // Догорнули майже до верху — догружаємо всю історію (спершу вантажимо лише останні TAIL)
        messagesRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@androidx.annotation.NonNull RecyclerView rv, int dx, int dy) {
                if (dy >= 0 || fullHistory || historyLoading || !netLoaded || messageList.size() < ChatRepository.TAIL) return;
                if (((LinearLayoutManager) rv.getLayoutManager()).findFirstVisibleItemPosition() <= 8) loadFullHistory();
            }
        });
        loadMessagesFromDatabase(false);
    }

    // Допоміжний метод (додай його в клас ChatActivity)
    private void loadUserProfile(String userId, TextView tvName, ImageView ivAvatar) {
        checkBlocked();
        com.linkup.linkupmobile.data.repository.SettingsRepository.cachedProfile("get", r -> {
            com.google.gson.JsonObject u = com.linkup.linkupmobile.data.api.EdgeClient.obj(r, "user");
            if (u == null || isFinishing() || isDestroyed()) return;
            String first = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "firstName");
            String last = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "lastName");
            String full = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
            if (!full.isEmpty() && !"null".equals(full)) chatName = full;
            String av = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "avatar_url");
            if (av != null && !av.isEmpty()) chatAvatarUrl = av;
            // Premium-оформлення імені (градієнт, шрифт, емодзі, значок) — як у шапці чату на десктопі
            com.linkup.linkupmobile.ui.custom.ProfileDecor.decorateName(tvName, chatName,
                    com.linkup.linkupmobile.data.model.ProfileStyle.from(u.get("profile_style")),
                    com.linkup.linkupmobile.data.api.EdgeClient.bool(u, "premium"),
                    com.linkup.linkupmobile.utils.LuFont.extrabold(),
                    getColor(R.color.lu_text_primary));
            if (botPartner()) markBotName();
            bindHeaderAvatar(ivAvatar, chatAvatarUrl, chatName);
            // День народження співрозмовника — конфеті раз на день у цьому чаті (якщо сервер дав дату)
            String birth = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "birthday");
            if (birth == null) birth = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "birthDate");
            com.linkup.linkupmobile.utils.Celebrations.onPartnerProfile(this, chatId != null ? chatId : userId, chatName, birth);
        }, err -> { }, "userId", userId);
    }

    private void initUserProfileViews() {
        userProfileOverlay = findViewById(R.id.userProfileOverlay);
        profileDimBackground = findViewById(R.id.profileDimBackground);
        profileExpandedAvatar = findViewById(R.id.profileExpandedAvatar);
        profileInfoPanel = findViewById(R.id.profileInfoPanel);
        profileInfoName = findViewById(R.id.profileInfoName);
        profileInfoEmail = findViewById(R.id.profileInfoEmail);
        profileInfoAbout = findViewById(R.id.profileInfoAbout);

        // Клік по фону закриває профіль
        profileDimBackground.setOnClickListener(v -> closeUserProfile());
        profileExpandedAvatar.setOnClickListener(v -> closeUserProfile());
    }

    private void initViews() {
        // 1. Основні UI елементи
        messagesRecyclerView = findViewById(R.id.messagesRecyclerView);
        inputMessage = findViewById(R.id.inputMessage);
        skeletonLayout = findViewById(R.id.skeletonLayout);
        btnSend = findViewById(R.id.btnSend);
        ImageView btnAttach = findViewById(R.id.btnAttach);

        // 2. Хедер чату
        TextView tvHeaderName = findViewById(R.id.chatHeaderName);
        ImageView ivHeaderAvatar = findViewById(R.id.chatHeaderAvatar);
        TextView tvHeaderSubtitle = findViewById(R.id.chatHeaderSubtitle);
        View statusDotContainer = findViewById(R.id.chatStatusDotContainer);

        setupChatHeader(tvHeaderName, ivHeaderAvatar, tvHeaderSubtitle, statusDotContainer);

        // 3. Меню вкладень та BottomSheet
        attachmentMenuLayout = findViewById(R.id.attachmentMenuLayout);
        btnSendAttachments = findViewById(R.id.btnSendAttachments);
        attachmentDimBackground = findViewById(R.id.attachmentDimBackground);
        attachmentRecyclerView = findViewById(R.id.attachmentRecyclerView);
        tvEmptyGallery = findViewById(R.id.tvEmptyGallery);

        setupBottomSheetLogic();

        // 4. Фото-прев'ю та Камера
        photoPreviewOverlay = findViewById(R.id.photoPreviewOverlay);
        imgPreviewFull = findViewById(R.id.imgPreviewFull);
        btnClosePreview = findViewById(R.id.btnClosePreview);
        cameraFullContainer = findViewById(R.id.cameraFullContainer);
        cameraFullPreview = findViewById(R.id.cameraFullPreview);
        cameraControlsOverlay = findViewById(R.id.cameraControlsOverlay);
        btnTakePhoto = findViewById(R.id.btnTakePhoto);
        btnTakePhotoInner = findViewById(R.id.btnTakePhotoInner);

        // 5. Налаштування Grid для галереї
        androidx.recyclerview.widget.StaggeredGridLayoutManager layoutManager =
                new androidx.recyclerview.widget.StaggeredGridLayoutManager(3, androidx.recyclerview.widget.StaggeredGridLayoutManager.VERTICAL);
        layoutManager.setGapStrategy(androidx.recyclerview.widget.StaggeredGridLayoutManager.GAP_HANDLING_NONE);
        attachmentRecyclerView.setLayoutManager(layoutManager);

        // --- СЛУХАЧІ ПОДІЙ ---

        btnClosePreview.setOnClickListener(v -> closePhotoPreview());
        photoPreviewOverlay.setOnClickListener(v -> closePhotoPreview());
        btnTakePhoto.setOnClickListener(v -> takePhoto());
        attachmentDimBackground.setOnClickListener(v -> toggleAttachmentMenu());

        // Клік по скріпці
        btnAttach.setOnClickListener(v -> openAttachSheet());

        btnSendFromPreview = findViewById(R.id.btnSendFromPreview);

        if (btnSendFromPreview != null) {
            btnSendFromPreview.setOnClickListener(v -> {
                if (currentlyPreviewedUri != null) {
                    // Анімація натискання (мікро-відгук)
                    v.animate().scaleX(0.8f).scaleY(0.8f).setDuration(100).withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();

                        // 1. Відправляємо фотку
                        sendPhotoMessage(currentlyPreviewedUri);

                        // 2. Закриваємо прев'ю
                        closePhotoPreview();

                        // 3. Скидаємо вибрані фотки в адаптері та закриваємо меню
                        if (attachAdapter != null) {
                            attachAdapter.getSelectedPhotos().clear();
                            attachAdapter.notifyDataSetChanged();
                            updateAttachmentSendButton(0);
                        }
                        if (bottomSheetBehavior != null) {
                            bottomSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN);
                        }
                    }).start();
                }
            });
        }

        // Клік по кнопці відправки вкладень (фото)
        btnSendAttachments.setOnClickListener(v -> handleSendAttachments());

        // Клік по кнопці відправки тексту (або редагування)
        btnSend.setOnClickListener(v -> handleSendMessage());
    }

// --- ДОПОМІЖНІ МЕТОДИ ДЛЯ ЧИСТОТИ КОДУ ---

    private void setupChatHeader(TextView tvName, ImageView ivAvatar, TextView tvSubtitle, View dot) {
        if (dot != null) dot.setVisibility(View.GONE); // крапку покаже presence
        String title = chatName;
        if (title == null || (title.contains("-") && title.length() > 30)) title = L.t("Чат");
        if ("notes".equals(chatType)) title = L.t("Мої нотатки");
        tvName.setText(title);
        if (tvSubtitle != null) {
            if ("notes".equals(chatType)) tvSubtitle.setText(L.t("Збережені повідомлення"));
            else if ("group".equals(chatType)) tvSubtitle.setText(L.t("Група"));
            else if ("channel".equals(chatType)) tvSubtitle.setText(L.t("Канал"));
            else tvSubtitle.setText("");
        }
        bindHeaderAvatar(ivAvatar, chatAvatarUrl, title);
    }

    /** Аватар у шапці: фото, нотатки або коло з першою літерою. */
    private void bindHeaderAvatar(ImageView iv, String url, String name) {
        TextView letter = findViewById(R.id.chatHeaderLetter);
        if (letter != null) letter.setVisibility(View.GONE);
        if ("notes".equals(chatType)) {
            iv.setImageResource(R.drawable.lu_avatar_notes);
            return;
        }
        if (url != null && !url.isEmpty()) {
            Glide.with(this).load(com.linkup.linkupmobile.utils.Img.avatar(url)).placeholder(R.drawable.lu_avatar_placeholder).circleCrop().into(iv);
        } else {
            iv.setImageResource(R.drawable.lu_avatar_placeholder);
            String n = name != null ? name.trim() : "";
            if (!n.isEmpty() && letter != null) {
                letter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                letter.setVisibility(View.VISIBLE);
            }
        }
    }

    private void setupBottomSheetLogic() {
        bottomSheetBehavior = com.google.android.material.bottomsheet.BottomSheetBehavior.from(attachmentMenuLayout);
        bottomSheetBehavior.setHideable(true);
        bottomSheetBehavior.setPeekHeight((int) dpToPx(400));
        bottomSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN);
        bottomSheetBehavior.setSkipCollapsed(false);

        bottomSheetBehavior.addBottomSheetCallback(new com.google.android.material.bottomsheet.BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@androidx.annotation.NonNull View bottomSheet, int newState) {
                if (newState == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN) {
                    attachmentDimBackground.setVisibility(View.GONE);
                    if (btnSendAttachments.getVisibility() == View.VISIBLE) {
                        btnSendAttachments.setVisibility(View.GONE);
                    }
                    // Скидаємо стан іконки скріпки, якщо закрили свайпом
                    isAttachmentMenuOpen = false;
                    findViewById(R.id.btnAttach).animate().rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
                    stopAttachCamera();
                } else {
                    attachmentDimBackground.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onSlide(@androidx.annotation.NonNull View bottomSheet, float slideOffset) {
                // Плавне затемнення
                attachmentDimBackground.setAlpha(Math.max(0f, 1f + slideOffset));

                // Рух кнопки разом з меню
                if (slideOffset < 0) {
                    btnSendAttachments.setTranslationY(-slideOffset * 300);
                } else {
                    btnSendAttachments.setTranslationY(0f);
                }
            }
        });
    }

    private void handleSendAttachments() {
        if (attachAdapter == null) return;

        List<android.net.Uri> selectedPhotos = new ArrayList<>(attachAdapter.getSelectedPhotos());
        if (selectedPhotos.isEmpty()) return;

        inputMessage.setText(""); // Очищаємо поле

        // Миттєво чистимо UI вибору
        attachAdapter.getSelectedPhotos().clear();
        attachAdapter.notifyDataSetChanged();
        updateAttachmentSendButton(0);
        toggleAttachmentMenu();

        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());

        for (android.net.Uri photoUri : selectedPhotos) {
            String currentTime = sdf.format(new Date());

            Message tempMessage = new Message(
                    "temp_" + System.currentTimeMillis(),
                    currentUserId,
                    null,
                    currentTime,
                    L.t("Я"),
                    null,
                    photoUri.toString()
            );

            if (messageAdapter != null) {
                messageList.add(tempMessage);
                messageAdapter.notifyItemInserted(messageList.size() - 1);
                messagesRecyclerView.scrollToPosition(messageList.size() - 1);
            }

            chatRepository.sendImageMessage(ChatActivity.this, chatId, currentUserId, otherUserId, photoUri, takeReplyId(), new ChatRepository.SendMessageCallback() {
                @Override
                public void onSuccess() { loadMessagesFromDatabase(true); }
                @Override
                public void onError(String message) {
                    Toast.makeText(ChatActivity.this, L.t("Помилка: ") + message, Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    private void handleSendMessage() {
        final String fullText = inputMessage.getText().toString().trim();
        if (captionEdit && messageBeingEdited != null) { submitCaption(fullText); return; }
        if (fullText.isEmpty()) return;

        if (messageBeingEdited != null) {
            final String editId = messageBeingEdited.getId();
            final String before = messageBeingEdited.getContent();
            inputMessage.setText("");
            cancelEditMode();
            if (editId == null || fullText.equals(before)) return; // нічого не змінилось
            // Список міг перезавантажитись, поки людина редагувала, — тож шукаємо за id, а не за об'єктом
            int index = indexOfId(editId);
            if (index != -1) {
                Message cur = messageList.get(index);
                cur.setContent(fullText);
                cur.setEdited(true);
                messageAdapter.notifyItemChanged(index, "EDIT_ANIMATION");
            }
            pendingEdits.put(editId, fullText);
            chatRepository.updateMessageText(editId, fullText, new ChatRepository.ActionCallback() {
                @Override public void onSuccess() { pendingEdits.remove(editId); }
                @Override public void onError(String error) {
                    pendingEdits.remove(editId);
                    Toast.makeText(ChatActivity.this, L.t("Не вдалося змінити повідомлення: ") + error, Toast.LENGTH_SHORT).show();
                    loadMessagesFromDatabase(true); // повертаємо, як є на сервері
                }
            });
        } else {
            // 🔥 НОВА ЛОГІКА ДЛЯ ДОВГИХ ПОВІДОМЛЕНЬ 🔥

            // Очищаємо поле вводу одразу, щоб юзер не чекав
            inputMessage.setText("");
            final String replyId = takeReplyId();

            // Розбиваємо великий текст на шматки по 4000 символів
            final List<String> pendingChunks = splitTextIntoChunks(fullText, 4000);

            if (chatId == null && otherUserId != null) {
                // Чат створює сервер (open-private) — отримуємо справжній ID, потім надсилаємо
                chatRepository.findPrivateChat(currentUserId, otherUserId, new ChatRepository.StringCallback() {
                    @Override
                    public void onResult(String id) {
                        if (id == null) {
                            Toast.makeText(ChatActivity.this, L.t("Не вдалося відкрити чат"), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        chatId = id;
                        if (realtimeManager != null) realtimeManager.connect(chatId, null);
                        sendChunksSequentially(pendingChunks, 0, replyId);
                    }

                    @Override
                    public void onError(String error) {
                        Toast.makeText(ChatActivity.this, L.t("Помилка: ") + error, Toast.LENGTH_SHORT).show();
                    }
                });
                return;
            }

            // Розбиваємо великий текст на шматки по 4000 символів
            List<String> messageChunks = splitTextIntoChunks(fullText, 4000);

            // Запускаємо ланцюгову відправку (починаємо з 0 індексу)
            sendChunksSequentially(messageChunks, 0, replyId);
        }
    }

    private List<String> splitTextIntoChunks(String text, int chunkSize) {
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < text.length(); i += chunkSize) {
            chunks.add(text.substring(i, Math.min(text.length(), i + chunkSize)));
        }
        return chunks;
    }

    // Допоміжний метод: Відправляє шматки по черзі, щоб не зламати порядок у базі
    private void sendChunksSequentially(List<String> chunks, int currentIndex) {
        sendChunksSequentially(chunks, currentIndex, null);
    }

    /** replyId — лише для першого шматка (відповідь на повідомлення). */
    private void sendChunksSequentially(List<String> chunks, int currentIndex, String replyId) {
        if (currentIndex >= chunks.size()) return; // Якщо все відправили — зупиняємось

        String chunkText = chunks.get(currentIndex);

        // Запускаємо твою кайфову анімацію польоту для ЦЬОГО шматка
        final String rid = currentIndex == 0 ? replyId : null;
        flightReplyId = rid;
        animateMessageFlight(chunkText);

        // Відправляємо на сервер
        chatRepository.createChatAndSendMessage(chatId, currentUserId, otherUserId, chunkText, null, rid, new ChatRepository.SendMessageCallback() {
            @Override
            public void onSuccess() {
                botBoost();
                // Як тільки сервер сказав "ОК", відправляємо наступний шматок!
                sendChunksSequentially(chunks, currentIndex + 1);
            }

            @Override
            public void onError(String message) {
                // Якщо помилка чату, пробуємо запасний варіант
                sendMessageSimple(chatId, chunkText);

                // Все одно продовжуємо ланцюжок, щоб текст не обірвався
                sendChunksSequentially(chunks, currentIndex + 1);
            }
        });
    }

    private void sendMessageSimple(String targetChatId, String text) {
        chatRepository.sendMessage(targetChatId, currentUserId, text, null, new ChatRepository.SendMessageCallback() {
            @Override
            public void onSuccess() {
            }
            @Override
            public void onError(String error) {
                Toast.makeText(ChatActivity.this, L.t("Помилка: ") + error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // Викликається з меню скріпки
    private void openPhotoPreview(Uri photoUri, View sourceView) {
        currentlyPreviewedUri = photoUri;
        // Передаємо photoUri, а imageUrl = null. НІЯКИХ setVisibility тут!
        startPhotoTransition(null, photoUri, sourceView);
    }

    // Викликається з адаптера чату
    public void viewSentPhoto(String imageUrl, View sourceView) {
        currentlyPreviewedUri = null;
        // Передаємо imageUrl, а photoUri = null. НІЯКИХ setVisibility тут!
        startPhotoTransition(imageUrl, null, sourceView);
    }

    // 🔥 УНІВЕРСАЛЬНА МАГІЯ ВІДКРИТТЯ 🔥
    private void startPhotoTransition(String imageUrl, Uri photoUri, View sourceView) {
        currentThumbView = sourceView;

        // 🔥 1. Вбиваємо старі анімації і жорстко ховаємо кнопку для ВСІХ
        if (btnSendFromPreview != null) {
            btnSendFromPreview.animate().cancel();
            btnSendFromPreview.setVisibility(View.GONE);
            btnSendFromPreview.setScaleX(0f);
            btnSendFromPreview.setScaleY(0f);
            btnSendFromPreview.setAlpha(0f);
        }

        // Вантажимо фото
        if (photoUri != null) {
            Glide.with(this).load(photoUri).fitCenter().into(imgPreviewFull);
        } else if (imageUrl != null) {
            Glide.with(this).load(imageUrl).fitCenter().into(imgPreviewFull);
        }

        photoPreviewOverlay.setVisibility(View.VISIBLE);
        photoPreviewOverlay.getBackground().setAlpha(0);
        imgPreviewFull.setAlpha(0f);
        btnClosePreview.setAlpha(0f);

        animateBackgroundBlur(true);

        photoPreviewOverlay.post(() -> {
            if (isDestroyed() || isFinishing() || currentThumbView == null) return;

            // Координати та центри
            int[] thumbLoc = new int[2];
            currentThumbView.getLocationInWindow(thumbLoc);

            int[] overlayLoc = new int[2];
            photoPreviewOverlay.getLocationInWindow(overlayLoc);

            float thumbW = currentThumbView.getWidth();
            float thumbH = currentThumbView.getHeight();
            float thumbCX = thumbLoc[0] - overlayLoc[0] + thumbW / 2f;
            float thumbCY = thumbLoc[1] - overlayLoc[1] + thumbH / 2f;

            float fullW = imgPreviewFull.getWidth();
            float fullH = imgPreviewFull.getHeight();
            float fullCX = fullW / 2f;
            float fullCY = fullH / 2f;

            imgPreviewFull.setPivotX(fullCX);
            imgPreviewFull.setPivotY(fullCY);

            startX = (int) (thumbCX - fullCX);
            startY = (int) (thumbCY - fullCY);
            startScale = Math.max(thumbW / fullW, thumbH / fullH);

            imgPreviewFull.setTranslationX(startX);
            imgPreviewFull.setTranslationY(startY);
            imgPreviewFull.setScaleX(startScale);
            imgPreviewFull.setScaleY(startScale);

            imgPreviewFull.setAlpha(1f);
            currentThumbView.setAlpha(0f);

            // Анімація польоту
            imgPreviewFull.animate()
                    .translationX(0f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP)
                    .withLayer()
                    .start();

            ObjectAnimator bgAnim = ObjectAnimator.ofInt(photoPreviewOverlay.getBackground(), "alpha", 0, 240);
            bgAnim.setDuration(com.linkup.linkupmobile.utils.Motion.SLOW);
            bgAnim.start();

            btnClosePreview.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setStartDelay(150).start();

            // 🔥 2. ГЕНІАЛЬНИЙ ФІКС: Кнопка з'являється ТІЛЬКИ якщо це фотка з галереї (photoUri != null)
            if (photoUri != null && btnSendFromPreview != null) {
                btnSendFromPreview.setVisibility(View.VISIBLE);
                btnSendFromPreview.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                        .setStartDelay(200)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP)
                        .withLayer()
                        .start();
            }
        });
    }

    private void closePhotoPreview() {
        if (photoPreviewOverlay.getVisibility() == View.GONE) return;

        // Скидаємо зум PhotoView
        if (imgPreviewFull != null && imgPreviewFull.getScale() > 1f) {
            imgPreviewFull.setScale(1f, false);
        }

        btnClosePreview.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        animateBackgroundBlur(false);

        ObjectAnimator bgAnim = ObjectAnimator.ofInt(photoPreviewOverlay.getBackground(), "alpha", photoPreviewOverlay.getBackground().getAlpha(), 0);
        bgAnim.setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL);
        bgAnim.start();

        // 🔥 3. Вбиваємо анімацію кнопки перед закриттям
        if (btnSendFromPreview != null && btnSendFromPreview.getVisibility() == View.VISIBLE) {
            btnSendFromPreview.animate().cancel();
            btnSendFromPreview.animate()
                    .scaleX(0f)
                    .scaleY(0f)
                    .alpha(0f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(new android.view.animation.AccelerateInterpolator())
                    .withEndAction(() -> btnSendFromPreview.setVisibility(View.GONE))
                    .start();
        }

        if (currentThumbView != null) {
            int[] thumbLoc = new int[2];
            currentThumbView.getLocationInWindow(thumbLoc);

            int[] overlayLoc = new int[2];
            photoPreviewOverlay.getLocationInWindow(overlayLoc);

            float thumbW = currentThumbView.getWidth();
            float thumbH = currentThumbView.getHeight();
            float thumbCX = thumbLoc[0] - overlayLoc[0] + thumbW / 2f;
            float thumbCY = thumbLoc[1] - overlayLoc[1] + thumbH / 2f;

            float fullW = imgPreviewFull.getWidth();
            float fullH = imgPreviewFull.getHeight();
            float fullCX = fullW / 2f;
            float fullCY = fullH / 2f;

            float targetX = thumbCX - fullCX;
            float targetY = thumbCY - fullCY;
            float targetScale = Math.max(thumbW / fullW, thumbH / fullH);

            imgPreviewFull.setPivotX(fullCX);
            imgPreviewFull.setPivotY(fullCY);

            currentThumbView.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).setStartDelay(100).start();

            imgPreviewFull.animate()
                    .translationX(targetX)
                    .translationY(targetY)
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .alpha(0f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                    .withLayer()
                    .withEndAction(this::resetPreviewState)
                    .start();
        } else {
            imgPreviewFull.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .withEndAction(this::resetPreviewState).start();
        }
    }

    // Скидання всіх параметрів, щоб наступного разу все відкрилося рівно
    private void resetPreviewState() {
        photoPreviewOverlay.setVisibility(View.GONE);
        photoBackHome();
        if (currentThumbView != null) currentThumbView.setAlpha(1f);
        imgPreviewFull.setScaleX(1f);
        imgPreviewFull.setScaleY(1f);
        imgPreviewFull.setTranslationX(0f);
        imgPreviewFull.setTranslationY(0f);
        imgPreviewFull.setAlpha(1f);
        currentThumbView = null;
    }

    private int getStatusBarHeight() {
        int result = 0;
        int resourceId = getResources().getIdentifier("status_bar_height", "dimen", "android");
        if (resourceId > 0) {
            result = getResources().getDimensionPixelSize(resourceId);
        }
        return result;
    }

    private void loadMessagesFromDatabase(boolean isSilentArg) {
        // Перевірка безпеки
        if (chatId == null || currentUserId == null) {
            Log.e("ChatActivity", "loadMessages: chatId або currentUserId is NULL");
            return;
        }
        // Є в пам'яті — показуємо одразу (ще до кінця анімації відкриття), мережа лише тихо оновить
        final List<Message> memo = !isSilentArg && messageList.isEmpty() ? ChatRepository.memo(chatId) : null;
        final boolean isSilent = isSilentArg || (memo != null && !memo.isEmpty());

        // 1. Анімація (Скелетон)
        if (!isSilent && !transitionRunning) {
            if (skeletonLayout != null) skeletonLayout.setVisibility(View.VISIBLE);
            if (messagesRecyclerView != null) messagesRecyclerView.setVisibility(View.INVISIBLE);

            if (skeletonLayout != null) {
                skeletonAnimator = android.animation.ObjectAnimator.ofFloat(skeletonLayout, View.ALPHA, 1f, 0.4f);
                skeletonAnimator.setDuration(600);
                skeletonAnimator.setRepeatCount(android.animation.ValueAnimator.INFINITE);
                skeletonAnimator.setRepeatMode(android.animation.ValueAnimator.REVERSE);
                skeletonAnimator.start();
            }
        }

        // 2. Спершу — збережене (миттєво), потім мережа
        final boolean useCache = !isSilent && messageList.isEmpty() && !netLoaded;
        final ChatRepository.LoadMessagesCallback cb = new ChatRepository.LoadMessagesCallback() {
            @Override
            public void onSuccess(List<Message> messages) {
                if (transitionRunning && !applyNow) {
                    // Вікно ще розгортається — застосуємо після анімації, щоб вона йшла рівно
                    afterTransition = () -> {
                        onSuccess(messages);
                        if (instantShown) return; // уже на екрані з пам'яті — без повторної появи
                        if (depthTransition) { popInMessages(); return; }
                        messagesRecyclerView.setAlpha(0f);
                        messagesRecyclerView.setTranslationY(dpToPx(16));
                        messagesRecyclerView.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                                .setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start();
                    };
                    return;
                }
                // Перевіряємо, чи Activity ще жива (щоб не було крашів при зміні UI)
                if (isFinishing() || isDestroyed()) return;

                // Ховаємо скелетон
                if (!isSilent && skeletonAnimator != null) {
                    skeletonAnimator.cancel();
                    if (skeletonLayout != null) skeletonLayout.setVisibility(View.GONE);
                    if (messagesRecyclerView != null) messagesRecyclerView.setVisibility(View.VISIBLE);
                }

                // Логування для перевірки (скільки прийшло)
                Log.d("ChatActivity", "Отримано повідомлень з БД: " + (messages != null ? messages.size() : "0"));

                // 3. Очищення та оновлення списку
                final List<String> oldKeys = new ArrayList<>(), oldSigs = new ArrayList<>();
                for (Message m : messageList) {
                    oldKeys.add(String.valueOf(m.getId()));
                    oldSigs.add(messageSig(m));
                }
                boolean wasAtBottom = messagesRecyclerView == null || !messagesRecyclerView.canScrollVertically(1);
                // медіа, що ще вантажаться, лишаються в кінці (інакше альбом "розсипається", поки летить решта)
                final List<Message> keepTemps = new ArrayList<>();
                for (Message m : messageList) if (m.getId() != null && pendingTemps.contains(m.getId())) keepTemps.add(m);
                messageList.clear();
                if (messages != null) {
                    for (Message m : messages) {
                        String mid = m.getId();
                        if (mid != null && pendingDeletes.contains(mid)) continue; // сервер ще не підтвердив видалення
                        String pe = mid != null ? pendingEdits.get(mid) : null;
                        if (pe != null) { m.setContent(pe); m.setEdited(true); }
                        String pr = mid != null ? pendingRaw.get(mid) : null;
                        if (pr != null) {
                            m.setRaw(pr);
                            m.setContent(com.linkup.linkupmobile.data.api.ContentFormat.caption(pr));
                            m.setEdited(true);
                        }
                        messageList.add(m);
                    }
                    if (realtimeManager != null) realtimeManager.markSeen(messages);
                }
                messageList.addAll(keepTemps);

                // 4. Налаштування адаптера
                if (messageAdapter == null) {
                    // Визначаємо тип чату (припустимо, "0" це група, або логіка з глобальним чатом)
                    boolean isGroup = "group".equals(chatType) || "channel".equals(chatType);

                    messageAdapter = new MessageAdapter(messageList, currentUserId, isGroup);
                    messageAdapter.setLinkPreviews(!"secret".equals(chatType) && LinkPreview.enabled(ChatActivity.this));
                    if (messagesRecyclerView != null) {
                        messagesRecyclerView.setAdapter(messageAdapter);
                        messageAdapter.registerAdapterDataObserver(new RecyclerView.AdapterDataObserver() {
                            @Override public void onChanged() { updateEmptyState(); updateDownBadge(); }
                            @Override public void onItemRangeInserted(int a, int b) { updateEmptyState(); updateDownBadge(); }
                            @Override public void onItemRangeRemoved(int a, int b) { updateEmptyState(); updateDownBadge(); }
                        });
                        // нові повідомлення, кнопки бота, правки — список лишається внизу, якщо користувач унизу
                        messageAdapter.registerAdapterDataObserver(stickObserver);
                    }
                } else {
                    // Адаптер уже є — оновлюємо лише те, що змінилось
                    final List<String> newKeys = new ArrayList<>(), newSigs = new ArrayList<>();
                    for (Message m : messageList) {
                        newKeys.add(String.valueOf(m.getId()));
                        newSigs.add(messageSig(m));
                    }
                    androidx.recyclerview.widget.DiffUtil.calculateDiff(new androidx.recyclerview.widget.DiffUtil.Callback() {
                        @Override public int getOldListSize() { return oldKeys.size(); }
                        @Override public int getNewListSize() { return newKeys.size(); }
                        @Override public boolean areItemsTheSame(int o, int n) { return oldKeys.get(o).equals(newKeys.get(n)); }
                        @Override public boolean areContentsTheSame(int o, int n) { return oldSigs.get(o).equals(newSigs.get(n)); }
                    }, false).dispatchUpdatesTo(messageAdapter);
                }

                // 5. Скрол до низу (якщо не гортали історію)
                if (messagesRecyclerView != null && !messageList.isEmpty() && (!isSilent || wasAtBottom)) {
                    // Скролимо до останнього елемента
                    messagesRecyclerView.scrollToPosition(messageList.size() - 1);
                }

                // 6. Помічаємо як прочитані (лише коли з'явилось нове)
                String lastId = messageList.isEmpty() ? null : messageList.get(messageList.size() - 1).getId();
                if (netLoaded && (lastMarkedId == null || !lastMarkedId.equals(lastId))) {
                    lastMarkedId = lastId != null ? lastId : "";
                    chatRepository.markMessagesAsRead(chatId, currentUserId);
                }
                updateEmptyState();
            }

            @Override
            public void onError(String errorMsg) {
                if (isFinishing() || isDestroyed()) return;

                // Ховаємо скелетон навіть при помилці
                if (!isSilent && skeletonAnimator != null) {
                    skeletonAnimator.cancel();
                    if (skeletonLayout != null) skeletonLayout.setVisibility(View.GONE);
                }
                Log.e("ChatActivity", "Помилка завантаження повідомлень: " + errorMsg);
                // Можна показати Toast, якщо треба
            }
        };
        if (memo != null && !memo.isEmpty()) {
            instantShown = true;
            applyNow = true;
            cb.onSuccess(new ArrayList<>(memo));
            applyNow = false;
        }
        if (useCache) {
            chatRepository.cachedMessages(chatId, new ChatRepository.LoadMessagesCallback() {
                @Override
                public void onSuccess(List<Message> cached) {
                    if (!netLoaded && messageList.isEmpty() && !cached.isEmpty()) cb.onSuccess(cached);
                }
                @Override public void onError(String message) { }
            });
        }
        chatRepository.getChatMessages(chatId, fullHistory ? 0 : ChatRepository.TAIL, new ChatRepository.LoadMessagesCallback() {
            @Override
            public void onSuccess(List<Message> messages) {
                netLoaded = true;
                // у чаті з ботом — спершу кнопки під його повідомленнями, щоб нічого не «підстрибувало»
                withKeyboards(messages, () -> cb.onSuccess(messages));
            }
            @Override
            public void onError(String message) { cb.onError(message); }
        });
    }

    /** Уся історія чату (коли користувач догорнув до верху); позиція прокрутки зберігається. */
    private void loadFullHistory() {
        historyLoading = true;
        chatRepository.getChatMessages(chatId, 0, new ChatRepository.LoadMessagesCallback() {
            @Override
            public void onSuccess(List<Message> all) {
                historyLoading = false;
                if (isFinishing() || isDestroyed() || messageAdapter == null) return;
                fullHistory = true;
                final Runnable after = afterHistory;
                afterHistory = null;
                if (after != null) messagesRecyclerView.postDelayed(after, 60);
                final String jump = pendingJump;
                pendingJump = null;
                if (jump != null) messagesRecyclerView.postDelayed(() -> {
                    if (indexOfMessage(jump) >= 0) jumpToMessage(jump);
                    else Toast.makeText(ChatActivity.this, L.t("Повідомлення не знайдено — можливо, його видалили"), Toast.LENGTH_SHORT).show();
                }, 80);
                if (all.size() <= messageList.size()) return;
                LinearLayoutManager lm = (LinearLayoutManager) messagesRecyclerView.getLayoutManager();
                int first = lm.findFirstVisibleItemPosition();
                View fv = lm.findViewByPosition(first);
                int off = fv != null ? fv.getTop() : 0;
                String anchor = first >= 0 && first < messageList.size() ? messageList.get(first).getId() : null;
                messageList.clear();
                messageList.addAll(all);
                if (realtimeManager != null) realtimeManager.markSeen(all);
                messageAdapter.notifyDataSetChanged();
                if (anchor != null) {
                    for (int i = 0; i < messageList.size(); i++) {
                        if (anchor.equals(messageList.get(i).getId())) { lm.scrollToPositionWithOffset(i, off); break; }
                    }
                }
            }

            @Override
            public void onError(String message) {
                historyLoading = false;
                Runnable after = afterHistory;
                afterHistory = null;
                if (after != null) after.run();
            }
        });
    }

    /** Що зробити, коли довантажиться вся історія (пошук у чаті). */
    private Runnable afterHistory;

    // 🔥 ЖИТТЄВИЙ ЦИКЛ СЛУХАЧА ПУШІВ 🔥
    @Override
    protected void onResume() {
        super.onResume();
        visibleChatId = chatId;
        com.linkup.linkupmobile.service.NotifCenter.clear(this, chatId);
        VoicePlayer.get().setQueue(chatQueue); // повернулись у цей чат — черга знову звідси
        presenceHandler.removeCallbacks(presenceTick);
        // онлайн співрозмовника — після історії: messages/sync важкий і не має гальмувати відкриття чату
        presenceHandler.postDelayed(presenceTick, 2500);
        startTypingWatch();

        // 🔍 МАЯЧОК 1: Вхід у метод
        Log.e("ChatDebug", "🚀 onResume викликано!");

        // 🔥 ДОДАНО: Сек'юріті перевірка на видалений акаунт ("Охоронець") 🔥
        com.linkup.linkupmobile.utils.SessionManager sessionManager = new com.linkup.linkupmobile.utils.SessionManager(this);
        if (sessionManager.isLoggedIn() && currentUserId != null && System.currentTimeMillis() - lastVerifyAt > 5 * 60_000) {
            lastVerifyAt = System.currentTimeMillis();
            if (chatRepository == null) chatRepository = new ChatRepository();

            chatRepository.verifyUserExists(currentUserId, (exists, isNetworkError) -> {
                runOnUiThread(() -> {
                    if (isNetworkError) return;

                    if (!exists) {
                        sessionManager.logoutUser();
                        // 🔥 Жорстко вказуємо ChatActivity.this 🔥
                        Toast.makeText(ChatActivity.this, L.t("Ваш акаунт було видалено або заблоковано."), Toast.LENGTH_LONG).show();
                        if (sessionManager.switchedToOther) { com.linkup.linkupmobile.utils.Accounts.relaunch(ChatActivity.this, null, 600); return; }

                        Intent intent = new Intent(ChatActivity.this, LoginActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                    }
                });
            });
        }

        // --- ІСНУЮЧА ЛОГІКА ---
        try {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(messageReceiver, new IntentFilter("NEW_MESSAGE_SIGNAL"), Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(messageReceiver, new IntentFilter("NEW_MESSAGE_SIGNAL"));
            }
        } catch (Exception e) {
            Log.e("ChatDebug", "Помилка реєстрації ресівера", e);
        }

        // 🔍 МАЯЧОК 2: Діагностика стану
        Log.e("ChatDebug", "🔍 СТАН ДАНИХ: " +
                "chatId=" + chatId +
                ", realtimeManager=" + (realtimeManager != null ? L.t("Є") : "NULL ❌"));

        // 2. Підключаємося до Realtime (АНОНІМНО)
        if (realtimeManager != null && chatId != null) {
            Log.e("ChatDebug", "✅ Дані є. Викликаю realtimeManager.connect() [ANON MODE]...");

            // 🔥 ВАЖЛИВО: Передаємо null замість токена!
            realtimeManager.connect(chatId, null);
        } else {
            Log.e("ChatDebug", "❌ ПОМИЛКА: Неможливо підключити Realtime (менеджер або ID чату == null)!");
        }

        // 🔥 ФІКС ЗАВМИРАННЯ КАМЕРИ 🔥
        // Переконайтеся, що змінна адаптера називається правильно (attachAdapter або attachAdapterObject)
        for (android.animation.Animator a : blobAnimators) if (a.isPaused()) a.resume();
        if (attachAdapter != null && isAttachmentMenuOpen) {
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && isAttachmentMenuOpen) {
                    attachAdapter.restartCamera();
                }
            }, 300);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (voice != null) voice.cancel(false); // вийшли з чату під час запису — запис скасовуємо
        saveDraft();
        if (chatId != null && chatId.equals(visibleChatId)) visibleChatId = null;
        presenceHandler.removeCallbacks(presenceTick);
        stopTypingWatch();
        // що бачили (разом з новими й надісланими) — у пам'ять: повернення в чат буде миттєвим
        if (chatId != null && !messageList.isEmpty()) ChatRepository.memoPut(chatId, new ArrayList<>(messageList));
        if (chatId != null) lastClosedChatId = chatId;
        for (android.animation.Animator a : blobAnimators) if (a.isRunning()) a.pause();
        VideoView vvp = findViewById(R.id.videoView);
        if (vvp != null && vvp.isPlaying()) vvp.pause();

        // 🔥 ФІКС КРАШУ: Безпечне відключення ресівера
        try {
            unregisterReceiver(messageReceiver);
        } catch (IllegalArgumentException e) {
            // Ресівер не був зареєстрований, ігноруємо помилку
        }

        if (realtimeManager != null) {
            realtimeManager.disconnect();
        }
    }

    /** Матове скло: повідомлення й фон проглядають розмитими крізь шапку та капсулу вводу. */
    private void setupGlass() {
        float d = getResources().getDisplayMetrics().density;
        View content = findViewById(android.R.id.content);
        com.linkup.linkupmobile.utils.Glass.attach(findViewById(R.id.chatHeaderLayout), content,
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_bar), getColor(R.color.lu_header_glass))
                        .blur(26).corners(0, 0, 28 * d, 28 * d).edge(getColor(R.color.lu_card_edge), 0), null);
        com.linkup.linkupmobile.utils.Glass.attach(findViewById(R.id.inputCapsule), content,
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(20).corners(26 * d).edge(getColor(R.color.lu_card_edge), com.linkup.linkupmobile.utils.LuTheme.accent(this, 0x99)),
                on -> {
                    View cap = findViewById(R.id.inputCapsule);
                    com.linkup.linkupmobile.utils.Glass.Handle g = com.linkup.linkupmobile.utils.Glass.of(cap);
                    int pl = cap.getPaddingLeft(), pt = cap.getPaddingTop(), pr = cap.getPaddingRight(), pb = cap.getPaddingBottom();
                    cap.setBackground(on ? g.drawable() : g.original());
                    cap.setPadding(pl, pt, pr, pb);
                    if (messagesRecyclerView != null) clipListBottom(messagesRecyclerView.getPaddingBottom());
                });
        // відповідь / редагування над полем вводу
        com.linkup.linkupmobile.utils.Glass.attach(findViewById(R.id.editPreviewLayout), content,
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(20).corners(20 * d).edge(getColor(R.color.lu_card_edge), 0), null);
        // кругла кнопка "вниз": скло + та сама хвиля від дотику
        View down = findViewById(R.id.btnScrollDown);
        com.linkup.linkupmobile.utils.Glass.attach(down, content,
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(16).corners(21 * d).edge(getColor(R.color.lu_card_edge), 0),
                on -> {
                    com.linkup.linkupmobile.utils.Glass.Handle g = com.linkup.linkupmobile.utils.Glass.of(down);
                    down.setBackground(on ? g.drawable() : g.original());
                    if (Build.VERSION.SDK_INT >= 23) {
                        android.graphics.drawable.ShapeDrawable mask = new android.graphics.drawable.ShapeDrawable(new android.graphics.drawable.shapes.OvalShape());
                        down.setForeground(on ? new android.graphics.drawable.RippleDrawable(
                                android.content.res.ColorStateList.valueOf(com.linkup.linkupmobile.utils.LuTheme.accent(this, 0x33)), null, mask) : null);
                    }
                });
    }

    private void setupInsets() {
        View root = findViewById(R.id.chatRootLayout);
        View header = findViewById(R.id.chatHeaderLayout);
        View inputContainer = findViewById(R.id.chatInputContainer);
        View attachmentMenu = findViewById(R.id.attachmentMenuLayout);
        View photoPreviewOverlay = findViewById(R.id.photoPreviewOverlay);

        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            androidx.core.graphics.Insets bars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
            androidx.core.graphics.Insets ime = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime());

            header.setPadding(header.getPaddingLeft(), bars.top + (int) dpToPx(8), header.getPaddingRight(), header.getPaddingBottom());
            int bottom = Math.max(bars.bottom, ime.bottom);
            inputContainer.setPadding(inputContainer.getPaddingLeft(), inputContainer.getPaddingTop(),
                    inputContainer.getPaddingRight(), bottom + (int) dpToPx(10));
            attachmentMenu.setPadding(0, bars.top, 0, 0);
            photoPreviewOverlay.setPadding(bars.left, bars.top, bars.right, bars.bottom);

            // Клавіатура з'явилась — тримаємо останні повідомлення на виду
            if (ime.bottom > 0 && messagesRecyclerView.getAdapter() != null && messagesRecyclerView.getAdapter().getItemCount() > 0) {
                messagesRecyclerView.postDelayed(() -> {
                    if (messagesRecyclerView.getAdapter() != null && messagesRecyclerView.getAdapter().getItemCount() > 0)
                        messagesRecyclerView.scrollToPosition(messagesRecyclerView.getAdapter().getItemCount() - 1);
                }, 120);
            }
            return insets;
        });

        // Повідомлення гортаються під скляною шапкою та полем вводу — відступи рівно під їхню висоту
        View.OnLayoutChangeListener padder = (v, l, t, r, b, ol, ot, or, ob) -> messagesRecyclerView.post(this::updateListPadding);
        header.addOnLayoutChangeListener(padder);
        inputContainer.addOnLayoutChangeListener(padder);
    }

    private void updateListPadding() {
        View header = findViewById(R.id.chatHeaderLayout);
        View input = findViewById(R.id.chatInputContainer);
        View edit = findViewById(R.id.editPreviewLayout);
        if (header == null || input == null || messagesRecyclerView == null) return;
        int top = header.getHeight() + (int) dpToPx(6);
        int bottom = input.getHeight() + (int) dpToPx(6)
                + (edit != null && edit.getVisibility() == View.VISIBLE ? edit.getHeight() + (int) dpToPx(8) : 0)
                + (miniPlayer != null ? miniPlayer.occupied() : 0)
                + (typingShown && typingView != null && typingView.getVisibility() == View.VISIBLE ? typingView.getHeight() + (int) dpToPx(8) : 0);
        clipListBottom(bottom);
        if (messagesRecyclerView.isVerticalFadingEdgeEnabled()) messagesRecyclerView.setVerticalFadingEdgeEnabled(false);
        if (messagesRecyclerView.getPaddingTop() == top && messagesRecyclerView.getPaddingBottom() == bottom) return;
        boolean atBottom = !messagesRecyclerView.canScrollVertically(1);
        messagesRecyclerView.setPadding(0, top, 0, bottom);
        if (skeletonLayout != null) skeletonLayout.setPadding(0, top, 0, bottom);
        if (atBottom && messagesRecyclerView.getAdapter() != null && messagesRecyclerView.getAdapter().getItemCount() > 0) {
            messagesRecyclerView.scrollToPosition(messagesRecyclerView.getAdapter().getItemCount() - 1);
        }
    }

    /**
     * Нижній край списку — рівно над полем вводу: повідомлення м'яко тануть над ним і не проглядають
     * під капсулою та біля смужки жестів (згори список і далі заходить під шапку).
     */
    private void clipListBottom(int bottomPad) {
        RecyclerView rv = messagesRecyclerView;
        if (rv == null) return;
        if (rv.getTag(R.id.lu_safe_area) == null) {
            rv.setTag(R.id.lu_safe_area, Boolean.TRUE);
            rv.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, orr, ob) -> clipListBottom(rv.getPaddingBottom()));
        }
        int w = rv.getWidth(), h = rv.getHeight();
        if (w <= 0 || h <= 0) return;
        android.graphics.Rect cur = rv.getClipBounds();
        int bottom = Math.max(0, h - bottomPad);
        // зі склом повідомлення заходять і під капсулу (розмиті), обрізаємо лише нижче неї
        View in = findViewById(R.id.chatInputContainer);
        com.linkup.linkupmobile.utils.Glass.Handle gl = com.linkup.linkupmobile.utils.Glass.of(findViewById(R.id.inputCapsule));
        if (gl != null && gl.on() && in != null) bottom = Math.max(bottom, h - in.getPaddingBottom());
        if (cur == null || cur.bottom != bottom || cur.right != w) rv.setClipBounds(new android.graphics.Rect(0, -h, w, bottom));
    }

    private void setupBackButton() {
        View btnBack = findViewById(R.id.btnBack);

        btnBack.setOnClickListener(v -> closeChatWithAnimation());

        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (messageMenu != null && messageMenu.isOpen()) { messageMenu.close(null); return; }
                if (messageAdapter != null && messageAdapter.isPicking()) { endPicking(); return; }
                if (chatSearch != null && chatSearch.isOpen()) { chatSearch.close(); return; }
                if (userProfileOverlay != null && userProfileOverlay.getVisibility() == View.VISIBLE) { closeUserProfile(); return; }
                // Якщо відкрито меню вкладень -> закриваємо його
                if (bottomSheetBehavior.getState() == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED) {
                    bottomSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN);
                    return;
                }

                // 🔥 Якщо відкрите ФОТО -> закриваємо ФОТО, а не чат
                if (findViewById(R.id.videoOverlay).getVisibility() == View.VISIBLE) {
                    closeVideo();
                    return;
                }
                if (photoPreviewOverlay.getVisibility() == View.VISIBLE) {
                    closePhotoPreview();
                    return;
                }

                // Інакше виходимо з чату
                closeChatWithAnimation();
            }
        });
    }

    private void closeChatWithAnimation() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && inputMessage != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        if (depthTransition && DepthTransition.exit(this, findViewById(R.id.avatarWrapper))) return;
        if (sharedTransition) {
            // Згортаємось назад у рядок, з якого відкрились
            supportFinishAfterTransition();
            return;
        }
        finish();
        if (Build.VERSION.SDK_INT < 34) {
            //noinspection deprecation
            overridePendingTransition(R.anim.lu_main_return, R.anim.lu_chat_exit);
        }
    }

    /** Material container transform: вікно чату "виростає" з рядка/плитки головного екрана. */
    /** Все, що видно в бульбашці: якщо не змінилось — рядок не перемальовуємо. */
    private static String messageSig(Message m) {
        return m.getId() + '\u0001' + m.getContent() + '\u0001' + m.getTimestamp() + '\u0001' + m.isEdited()
                + '\u0001' + m.isRead() + '\u0001' + m.getLocalStatus() + '\u0001' + m.getImageUrl()
                + '\u0001' + m.getSenderName() + '\u0001' + m.getSenderAvatarUrl() + '\u0001' + m.getRaw()
                + '\u0001' + m.reactionsSignature()
                + '\u0001' + m.getReplyToId() + '\u0001' + m.getForwardFromName();
    }

    private void setupContainerTransform() {
        android.view.Window w = getWindow();
        w.requestFeature(android.view.Window.FEATURE_ACTIVITY_TRANSITIONS);
        setEnterSharedElementCallback(new com.google.android.material.transition.platform.MaterialContainerTransformSharedElementCallback());
        int startColor = getIntent().getIntExtra(EXTRA_START_COLOR, getColor(R.color.lu_g_ff));
        com.google.android.material.transition.platform.MaterialContainerTransform enterT = buildContainerTransform(true, startColor);
        transitionRunning = true;
        enterT.addListener(new android.transition.TransitionListenerAdapter() {
            @Override public void onTransitionEnd(android.transition.Transition t) { onEnterTransitionDone(); }
            @Override public void onTransitionCancel(android.transition.Transition t) { onEnterTransitionDone(); }
        });
        w.setSharedElementEnterTransition(enterT);
        w.setSharedElementReturnTransition(buildContainerTransform(false, startColor));
        w.setEnterTransition(null);
        w.setReturnTransition(null);
        // Прозоре вікно — щоб під "ростучим" чатом було видно головний екран (фон дає сам layout)
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
    }

    private com.google.android.material.transition.platform.MaterialContainerTransform buildContainerTransform(boolean enter, int startColor) {
        com.google.android.material.transition.platform.MaterialContainerTransform t =
                new com.google.android.material.transition.platform.MaterialContainerTransform();
        t.addTarget(android.R.id.content);
        t.setStartContainerColor(startColor);
        t.setEndContainerColor(getColor(R.color.lu_bg_solid)); // тон фону чату
        t.setContainerColor(getColor(R.color.lu_bg_solid));
        t.setScrimColor(0x331B2140);        // головний екран м'яко притемнюється під чатом
        t.setFadeMode(com.google.android.material.transition.platform.MaterialContainerTransform.FADE_MODE_CROSS);
        t.setDuration(enter ? 430 : 360);
        t.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f)); // стандартна Material-крива, без ривка на старті
        t.setElevationShadowEnabled(true);
        return t;
    }

    // --- Анімація фону ---
    private void startBackgroundBlobsAnimation() {
        View blob1 = findViewById(R.id.blob1);
        View blob2 = findViewById(R.id.blob2);

        if (blob1 != null) animateBubble(blob1, 150f, 200f, 22000);
        if (blob2 != null) animateBubble(blob2, -200f, -150f, 26000);
    }

    private void animateBubble(View view, float moveX, float moveY, long duration) {
        PropertyValuesHolder pvhX = PropertyValuesHolder.ofFloat(View.TRANSLATION_X, view.getTranslationX(), view.getTranslationX() + moveX);
        PropertyValuesHolder pvhY = PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, view.getTranslationY(), view.getTranslationY() + moveY);

        ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder(view, pvhX, pvhY);
        animator.setDuration(duration);
        animator.setInterpolator(new AccelerateDecelerateInterpolator());
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        if (com.linkup.linkupmobile.utils.Perf.isLowEnd(this)) return; // слабкий телефон — без вічної анімації
        if (view.getVisibility() != View.VISIBLE) return; // плями сховані (пастельний дизайн) — не крутимо вічний таймер кадрів
        blobAnimators.add(animator);
        animator.start();
    }

    private final List<android.animation.Animator> blobAnimators = new ArrayList<>();

    // Метод для ініціалізації в'юшок меню (викличемо його в onCreate)
    private void initContextMenuViews() {
        messageContextMenuOverlay = findViewById(R.id.messageContextMenuOverlay);
        contextMenuDimBackground = findViewById(R.id.contextMenuDimBackground);
        clonedMessageContainer = findViewById(R.id.clonedMessageContainer);
        contextMenuPanel = findViewById(R.id.contextMenuPanel);

        // Ініціалізуємо елементи панелі редагування
        editPreviewLayout = findViewById(R.id.editPreviewLayout);
        tvEditPreviewText = findViewById(R.id.tvEditPreviewText);
        btnSend = findViewById(R.id.btnSend); // отримуємо доступ до кнопки відправки

        // Кнопка скасування редагування (Хрестик)
        findViewById(R.id.btnCancelEdit).setOnClickListener(v -> {
            if (replyingTo != null && messageBeingEdited == null) cancelReply();
            else cancelEditMode();
        });

        contextMenuDimBackground.setOnClickListener(v -> closeMessageContextMenu());

        // 1. КОПІЮВАТИ (Без Toast)
        findViewById(R.id.actionCopy).setOnClickListener(v -> {
            if (currentSelectedMessage != null) {
                android.content.ClipboardManager clipboard = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                android.content.ClipData clip = android.content.ClipData.newPlainText("Copied Text", currentSelectedMessage.getContent());
                clipboard.setPrimaryClip(clip);
            }
            closeMessageContextMenu();
        });

        // 2. РЕДАГУВАТИ
        findViewById(R.id.actionEdit).setOnClickListener(v -> {
            if (currentSelectedMessage != null) {
                messageBeingEdited = currentSelectedMessage;
                replyingTo = null;
                setPanelMode(false);

                // Показуємо панель і підставляємо текст
                editPreviewLayout.setVisibility(View.VISIBLE);
                tvEditPreviewText.setText(messageBeingEdited.getContent());

                // Змінюємо іконку відправки на олівець
                btnSend.setImageResource(R.drawable.lu_ic_check);
                updateSendButton(true, true);
                messagesRecyclerView.post(this::updateListPadding);

                inputMessage.setText(messageBeingEdited.getContent());
                inputMessage.setSelection(inputMessage.getText().length());
                inputMessage.requestFocus();

                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(inputMessage, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
            closeMessageContextMenu();
        });

        // 🔥 3. НОВЕ: ЗАВАНТАЖИТИ ФОТО 🔥
        View actionSave = findViewById(R.id.actionSave);
        if (actionSave != null) {
            actionSave.setOnClickListener(v -> {
                if (currentSelectedMessage != null) {
                    com.linkup.linkupmobile.data.api.MediaInfo mi = com.linkup.linkupmobile.data.api.MediaInfo.parse(currentSelectedMessage.getRaw());
                    boolean photo = mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.IMAGE
                            || (mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.TEXT && currentSelectedMessage.getImageUrl() != null);
                    if (photo && currentSelectedMessage.getImageUrl() != null) downloadPhoto(currentSelectedMessage.getImageUrl());
                    else if (mi.url != null) openFile(mi.url, mi.name);
                }
                closeMessageContextMenu();
            });
        }

        // 4. ВИДАЛИТИ — повідомлення розсипається пилом, сусіди плавно з'їжджають
        findViewById(R.id.actionDelete).setOnClickListener(v -> {
            Message sel = currentSelectedMessage;
            closeMessageContextMenu();
            if (sel != null) deleteMessage(sel);
        });
    }

    // ═════════════ Видалення й редагування ═════════════

    /** Видалені мною, але ще не підтверджені сервером: перезавантаження списку їх не повертає. */
    private final java.util.Set<String> pendingDeletes = new java.util.HashSet<>();
    /** id → новий текст, поки сервер не підтвердив редагування (опитування не відкочує правку). */
    private final java.util.Map<String, String> pendingEdits = new java.util.HashMap<>();

    /** Позиція за id: після перезавантаження списку старі об'єкти повідомлень у ньому вже інші. */
    private int indexOfId(String id) {
        if (id == null) return -1;
        for (int i = 0; i < messageList.size(); i++) if (id.equals(messageList.get(i).getId())) return i;
        return -1;
    }

    private void deleteMessage(Message m) {
        if (m == null || m.getId() == null) return;
        final String id = m.getId();
        if (!id.startsWith("temp_")) { // ще не надіслане — серверу нічого видаляти
            pendingDeletes.add(id);
            chatRepository.deleteMessageSoft(id, new ChatRepository.ActionCallback() {
                @Override public void onSuccess() { pendingDeletes.remove(id); }
                @Override public void onError(String error) {
                    pendingDeletes.remove(id);
                    Toast.makeText(ChatActivity.this, L.t("Не вдалося видалити: ") + error, Toast.LENGTH_SHORT).show();
                    loadMessagesFromDatabase(true); // повертаємо повідомлення на місце
                }
            });
        }
        animateRemoval(id);
    }

    /** Повідомлення розсипається пилом, а список закриває прогалину стандартним зсувом сусідів. */
    private void animateRemoval(String id) {
        int index = indexOfId(id);
        if (index < 0 || messageAdapter == null) return;
        RecyclerView.ViewHolder holder = messagesRecyclerView.findViewHolderForAdapterPosition(index);
        Runnable collapse = () -> {
            int i = indexOfId(id);
            if (i < 0) return;
            androidx.recyclerview.widget.DefaultItemAnimator ia = new androidx.recyclerview.widget.DefaultItemAnimator();
            ia.setRemoveDuration(0);
            ia.setAddDuration(0);
            ia.setChangeDuration(0);
            ia.setMoveDuration(com.linkup.linkupmobile.utils.Motion.NORMAL);
            messagesRecyclerView.setItemAnimator(ia);
            messageList.remove(i);
            messageAdapter.notifyItemRemoved(i);
            // сусіди могли змінити вигляд (хвостик бульбашки, групування) — перемальовуємо їх без анімації
            if (i > 0) messageAdapter.notifyItemChanged(i - 1, "STATUS");
            messagesRecyclerView.postDelayed(() -> messagesRecyclerView.setItemAnimator(null),
                    com.linkup.linkupmobile.utils.Motion.NORMAL + 200);
            updateEmptyState();
        };
        if (holder == null || !holder.itemView.isAttachedToWindow() || com.linkup.linkupmobile.utils.Perf.isVeryLow(this)) {
            collapse.run();
            return;
        }
        DustEffect.play(holder.itemView, collapse);
    }

    /** Співрозмовник (або я з іншого пристрою) видалив повідомлення — розсипаємо його й тут. */
    private void applyRemoteDelete(String id) {
        if (id == null || isFinishing() || isDestroyed()) return;
        if (messageMenu != null && messageMenu.isOpen() && currentSelectedMessage != null && id.equals(currentSelectedMessage.getId())) {
            messageMenu.close(null);
        }
        if (messageBeingEdited != null && id.equals(messageBeingEdited.getId())) {
            inputMessage.setText("");
            cancelEditMode();
        }
        animateRemoval(id);
    }

    /** Повідомлення змінилось на сервері (правка з іншого пристрою чи відкрилась капсула) — оновлюємо на місці. */
    private void applyRemoteEdit(Message nm) {
        if (nm == null || nm.getId() == null || isFinishing() || isDestroyed() || messageAdapter == null) return;
        if (pendingEdits.containsKey(nm.getId()) || pendingRaw.containsKey(nm.getId())) return; // моя правка ще в дорозі
        int i = indexOfId(nm.getId());
        if (i < 0) return;
        Message cur = messageList.get(i);
        boolean textEdit = nm.isEdited() && com.linkup.linkupmobile.data.api.MediaInfo.parse(nm.getRaw()).type
                == com.linkup.linkupmobile.data.api.MediaInfo.Type.TEXT && nm.getImageUrl() == null;
        if (textEdit) {
            if (nm.getContent() != null && nm.getContent().equals(cur.getContent())) return;
            cur.setContent(nm.getContent());
            cur.setRaw(nm.getRaw());
            cur.setEdited(true);
            messageAdapter.notifyItemChanged(i, "EDIT_ANIMATION");
        } else {
            messageList.set(i, nm);
            messageAdapter.notifyItemChanged(i);
        }
    }

    // ═════════════ Боти ═════════════

    /** Учасники чату (id → людина): імена для цитат і підписів у групах, ~теги ботів для команд. */
    private final java.util.Map<String, Mentions.Person> people = new java.util.HashMap<>();
    private BotUi.SlashPopup slash;
    private BotUi.MenuSheet botMenu;
    private View botMenuBtn;
    private boolean kbPolling;

    /** Ім'я учасника чату (як у його профілі) або null. */
    public String participantName(String userId) {
        Mentions.Person p = userId != null ? people.get(userId) : null;
        if (p == null) return null;
        String n = p.fullName();
        return n.isEmpty() ? null : n;
    }

    /** Особистий чат із ботом. */
    private boolean botPartner() {
        return isPrivateChat() && !"notes".equals(chatType) && Bots.isBot(otherUserId);
    }

    /** Відомі боти цього чату (з кешу bots.info). */
    private List<Bots.Info> chatBots() {
        List<Bots.Info> out = new ArrayList<>();
        if (isPrivateChat()) {
            Bots.Info i = Bots.cached(otherUserId);
            if (i != null) out.add(i);
        } else {
            for (String id : people.keySet()) {
                Bots.Info i = Bots.cached(id);
                if (i != null) out.add(i);
            }
        }
        return out;
    }

    private boolean hasBots() { return !chatBots().isEmpty(); }

    private void setupBots() {
        if ("notes".equals(chatType) || inputMessage == null) return;
        slash = new BotUi.SlashPopup(this, inputMessage, findViewById(R.id.inputCapsule), this::botCommands, this::sendBotCommand);
        View title = findViewById(R.id.chatHeaderTitleBlock);
        if (title != null) title.setOnLongClickListener(v -> {
            if (!botPartner()) return false;
            BotUi.tooltip(this);
            return true;
        });
        if (isPrivateChat() && otherUserId != null) {
            if (Bots.isKnown(otherUserId)) onBotsUpdated();
            // при кожному відкритті чату з ботом — свіжі команди й опис
            Bots.lookup(java.util.Collections.singletonList(otherUserId), true, this::onBotsUpdated);
        }
    }

    /** Прийшли учасники чату: імена в цитатах і підписах, а в групі — хто з них бот. */
    private void onParticipants(com.google.gson.JsonArray items) {
        if (isFinishing() || isDestroyed() || items == null) return;
        people.clear();
        for (com.google.gson.JsonElement e : items) {
            if (!e.isJsonObject()) continue;
            Mentions.Person p = new Mentions.Person(e.getAsJsonObject());
            if (p.id.isEmpty() || p.id.equals(currentUserId)) continue;
            people.put(p.id, p);
        }
        if (messageAdapter != null && !people.isEmpty() && messageAdapter.getItemCount() > 0) {
            messageAdapter.notifyItemRangeChanged(0, messageAdapter.getItemCount(), "GROUP");
            messageAdapter.notifyItemRangeChanged(0, messageAdapter.getItemCount(), "HEAD");
        }
        if (!isPrivateChat()) Bots.lookup(people.keySet(), true, this::onBotsUpdated);
    }

    /** Дізналися (чи оновили), хто в чаті бот. */
    private void onBotsUpdated() {
        if (isFinishing() || isDestroyed()) return;
        boolean has = hasBots();
        if (botPartner()) applyBotHeader();
        if (has && chatId != null && !Bots.markupLoaded(chatId)) {
            Bots.markup(chatId, null, false, changed -> {
                Bots.assumeNone(botMessageIds(messageList));
                refreshKeyboards(changed);
            });
        }
        if (has && !isPrivateChat() && messageAdapter != null && messageAdapter.getItemCount() > 0)
            messageAdapter.notifyItemRangeChanged(0, messageAdapter.getItemCount(), "GROUP");
        updateBotMenuButton();
        refreshBotEmpty();
    }

    /** Шапка чату з ботом: «бот» замість онлайну, значок після імені, без дзвінків, ланцюжка й тотема. */
    private void applyBotHeader() {
        Bots.Info i = Bots.cached(otherUserId);
        if (i == null) return;
        TextView sub = findViewById(R.id.chatHeaderSubtitle);
        View dot = findViewById(R.id.chatStatusDotContainer);
        if (dot != null) dot.setVisibility(View.GONE);
        if (sub != null) {
            sub.setText(i.deleted ? L.t("бот видалений") : !i.enabled ? L.t("бот · вимкнений") : L.t("бот"));
            sub.setTextColor(getColor(R.color.lu_text_hint));
        }
        markBotName();
        if (streakChip != null) streakChip.setVisibility(View.GONE);
        View vc = findViewById(R.id.btnVoiceCall), vv = findViewById(R.id.btnVideoCall);
        if (vc != null) vc.setVisibility(View.GONE); // у бота без дзвінків, але пошук лишається
        if (vv != null) vv.setVisibility(View.GONE);
    }

    private void markBotName() {
        TextView n = findViewById(R.id.chatHeaderName);
        if (n == null || BotUi.hasBadge(n.getText())) return;
        n.setText(BotUi.badge(this, n.getText(), n.getTextSize()));
    }

    /** Команди ботів чату для «Меню» й підказок «/»; у групі з кількома ботами — з ~тегом бота. */
    private List<BotUi.Cmd> botCommands() {
        List<Bots.Info> live = new ArrayList<>();
        for (Bots.Info b : chatBots()) if (b.enabled && !b.deleted && !b.commands.isEmpty()) live.add(b);
        boolean multi = live.size() > 1;
        List<BotUi.Cmd> out = new ArrayList<>();
        for (Bots.Info b : live) {
            Mentions.Person p = people.get(b.id);
            String tag = p != null && !p.tag.trim().isEmpty() ? p.tag.trim() : null;
            String who = multi ? (p != null && !p.fullName().isEmpty() ? p.fullName() : tag) : null;
            for (Bots.Command c : b.commands)
                out.add(new BotUi.Cmd("/" + c.command + (multi && tag != null ? "~" + tag : ""), c.description, who));
        }
        return out;
    }

    /** Кнопка «Меню» ліворуч від поля введення — лише коли в чаті є бот із командами. */
    private void updateBotMenuButton() {
        ViewGroup input = findViewById(R.id.chatInputContainer);
        View capsule = findViewById(R.id.inputCapsule);
        if (input == null || capsule == null) return;
        boolean show = capsule.getVisibility() == View.VISIBLE && !botCommands().isEmpty();
        if (show && botMenuBtn == null) {
            botMenuBtn = BotUi.menuButton(this, this::openBotMenu);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) dpToPx(50));
            lp.setMarginEnd((int) dpToPx(8));
            input.addView(botMenuBtn, 0, lp);
            botMenuBtn.setAlpha(0f);
            botMenuBtn.setScaleX(0.6f);
            botMenuBtn.setScaleY(0.6f);
            botMenuBtn.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        } else if (botMenuBtn != null) {
            botMenuBtn.setVisibility(show ? View.VISIBLE : View.GONE);
        }
    }

    private void openBotMenu() {
        if (slash != null) slash.hide();
        botMenu = BotUi.showMenu(this, botCommands(), this::sendBotCommand);
        // тихо підтягуємо свіжі команди й перемальовуємо список
        List<String> ids = new ArrayList<>();
        for (Bots.Info b : chatBots()) ids.add(b.id);
        Bots.lookup(ids, true, () -> {
            if (isFinishing() || isDestroyed()) return;
            if (botMenu != null) botMenu.update(botCommands());
            updateBotMenuButton();
        });
    }

    /** Надіслати команду (з меню, підказки чи «Почати») — як звичайне повідомлення. */
    private void sendBotCommand(String cmd) {
        if (cmd == null || inputMessage == null) return;
        if (messageBeingEdited != null) cancelEditMode();
        inputMessage.setText(cmd);
        handleSendMessage();
    }

    /** Після надсилання ботові — кілька секунд часте опитування: відповідь з'являється майже одразу. */
    private void botBoost() {
        if (realtimeManager != null && hasBots()) realtimeManager.boost(8000);
    }

    private static List<String> botMessageIds(List<Message> list) {
        List<String> ids = new ArrayList<>();
        if (list != null) for (Message m : list) if (m.getId() != null && Bots.isBot(m.getSenderId())) ids.add(m.getId());
        return ids;
    }

    /** Перед показом повідомлень у чаті з ботом — кнопки під ними (щоб нічого не «підстрибувало»). */
    private void withKeyboards(List<Message> messages, Runnable go) {
        if (chatId == null || messages == null || !hasBots()) { go.run(); return; }
        if (!Bots.markupLoaded(chatId)) {
            Bots.markup(chatId, null, false, ch -> {
                Bots.assumeNone(botMessageIds(messages));
                go.run();
            });
            return;
        }
        List<String> ids = new ArrayList<>();
        for (String id : botMessageIds(messages)) if (!Bots.keyboardKnown(id)) ids.add(id);
        if (ids.isEmpty()) { go.run(); return; }
        Bots.markup(chatId, ids, false, ch -> go.run());
    }

    /** Нові повідомлення бота з'являються вже з кнопками. */
    private void holdForKeyboards(List<Message> fresh, Runnable release) {
        List<String> ids = new ArrayList<>();
        if (chatId != null) for (String id : botMessageIds(fresh)) if (!Bots.keyboardKnown(id)) ids.add(id);
        if (ids.isEmpty()) { release.run(); return; }
        Bots.markup(chatId, ids, false, ch -> release.run());
    }

    /** Кожне друге коло опитування: кнопки, що змінилися (бот міг їх поміняти без нового повідомлення). */
    private void pollKeyboards() {
        if (kbPolling || chatId == null || isFinishing() || !hasBots()) return;
        kbPolling = true;
        Bots.markup(chatId, null, true, changed -> {
            kbPolling = false;
            refreshKeyboards(changed);
        });
    }

    private void refreshKeyboards(List<String> ids) {
        if (messageAdapter == null || ids == null || ids.isEmpty() || isFinishing() || isDestroyed()) return;
        for (String id : ids) {
            int i = indexOfId(id);
            if (i >= 0) messageAdapter.notifyItemChanged(i, "KB");
        }
    }

    /** Натискання кнопки під повідомленням бота. */
    public void pressBotButton(String messageId, Bots.Btn b, TextView v) {
        if (b == null) return;
        if (b.isUrl()) {
            if (b.url == null || !b.url.startsWith("https://")) return;
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(b.url)));
            } catch (Exception e) {
                Toast.makeText(this, L.t("Не вдалося відкрити посилання"), Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (messageId == null || b.data == null || Bots.isPressing(messageId, b.data)) return;
        Bots.setPressing(messageId, b.data, true);
        refreshKeyboards(java.util.Collections.singletonList(messageId));
        if (realtimeManager != null) realtimeManager.boost(8000);
        Bots.press(messageId, b.data, new Bots.PressDone() {
            @Override public void ok(boolean answered, String text, boolean alert) {
                done();
                if (text == null || isFinishing() || isDestroyed()) return;
                if (alert) {
                    com.linkup.linkupmobile.utils.Glass.dialog(new androidx.appcompat.app.AlertDialog.Builder(ChatActivity.this)
                            .setMessage(text).setPositiveButton(L.t("Зрозуміло"), null).create()).show();
                } else {
                    Toast.makeText(ChatActivity.this, text, Toast.LENGTH_SHORT).show();
                }
            }

            @Override public void error(String code) {
                done();
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(ChatActivity.this, Bots.human(code), Toast.LENGTH_SHORT).show();
                if (code != null && code.contains("BUTTON_GONE") && chatId != null) {
                    Bots.markup(chatId, java.util.Collections.singletonList(messageId), false, ChatActivity.this::refreshKeyboards);
                }
                if (code != null && code.contains("BOT_DISABLED")) {
                    List<String> ids = new ArrayList<>();
                    for (Bots.Info i : chatBots()) ids.add(i.id);
                    Bots.lookup(ids, true, ChatActivity.this::onBotsUpdated);
                }
            }

            private void done() {
                Bots.setPressing(messageId, b.data, false);
                refreshKeyboards(java.util.Collections.singletonList(messageId));
            }
        });
    }

    // ── порожній чат із ботом ──

    private void fillBotEmpty() {
        Bots.Info i = Bots.cached(otherUserId);
        TextView emoji = findViewById(R.id.chatEmptyEmoji);
        TextView title = findViewById(R.id.chatEmptyTitle);
        TextView sub = findViewById(R.id.chatEmptySubtitle);
        View box = findViewById(R.id.chatEmptyState);
        if (emoji == null || title == null || sub == null || !(box instanceof LinearLayout)) return;
        boolean live = i != null && i.enabled && !i.deleted;
        emoji.setText("🤖");
        title.setText(L.t("Що вміє цей бот?"));
        String blurb = i != null ? i.blurb() : "";
        String hint = L.t("Команди — у кнопці «Меню» біля поля введення або після «/».");
        if (i != null && i.deleted) sub.setText(L.t("бот видалений"));
        else if (!live) sub.setText((blurb.isEmpty() ? "" : blurb + "\n\n") + L.t("бот · вимкнений"));
        else sub.setText((blurb.isEmpty() ? "" : blurb + "\n\n") + hint);
        sub.setMaxWidth((int) dpToPx(280));
        LinearLayout empty = (LinearLayout) box;
        TextView start = empty.findViewWithTag("lu_bot_start");
        if (start == null) {
            start = new TextView(this);
            start.setTag("lu_bot_start");
            start.setText(L.t("Почати"));
            start.setGravity(android.view.Gravity.CENTER);
            start.setTextColor(0xFFFFFFFF);
            start.setTextSize(15.5f);
            start.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            start.setBackgroundResource(R.drawable.lu_btn_cta);
            start.setMinWidth((int) dpToPx(220));
            start.setPadding((int) dpToPx(24), 0, (int) dpToPx(24), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (int) dpToPx(50));
            lp.topMargin = (int) dpToPx(18);
            empty.addView(start, lp);
            start.setOnClickListener(v -> sendBotCommand("/start"));
        }
        start.setVisibility(live ? View.VISIBLE : View.GONE);
    }

    private void hideBotStart() {
        View box = findViewById(R.id.chatEmptyState);
        View start = box != null ? box.findViewWithTag("lu_bot_start") : null;
        if (start != null) start.setVisibility(View.GONE);
    }

    private void refreshBotEmpty() {
        View empty = findViewById(R.id.chatEmptyState);
        if (empty != null && empty.getVisibility() == View.VISIBLE && botPartner()) fillBotEmpty();
    }

    // ── порядок за серверним часом і прокрутка ──

    private static long isoMs(String iso) {
        if (iso == null || iso.isEmpty()) return 0;
        try {
            return java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli();
        } catch (Exception e) {
            return 0;
        }
    }

    /** Нове повідомлення — на своє місце за серверним часом (тимчасові власні лишаються останніми). */
    private void insertByTime(Message m) {
        if (messageAdapter == null || m == null) return;
        if (m.getId() != null && indexOfId(m.getId()) >= 0) return;
        long t = isoMs(m.getCreatedAt());
        int j = messageList.size();
        if (t != 0) {
            while (j > 0) {
                long p = isoMs(messageList.get(j - 1).getCreatedAt());
                if (p > t) j--; else break;
            }
        }
        messageList.add(j, m);
        messageAdapter.notifyItemInserted(j);
        if (j < messageList.size() - 1) messageAdapter.notifyItemChanged(j + 1, "GROUP");
        updateEmptyState();
        markReadSoon();
        if (typingShown && m.getSenderId() != null && m.getSenderId().equals(otherUserId)) showTyping(false);
    }

    /** Сервер повернув моє щойно надіслане: тимчасова бульбашка отримує справжній id і серверний час. */
    private void adoptOwn(Message sm) {
        if (sm == null || sm.getId() == null || messageAdapter == null || isFinishing() || isDestroyed()) return;
        if (indexOfId(sm.getId()) >= 0) return;
        String text = sm.getContent();
        if (text == null) return;
        for (int i = 0; i < messageList.size(); i++) {
            Message t = messageList.get(i);
            if (t.getId() == null || !t.getId().startsWith("temp_") || !text.equals(t.getContent())) continue;
            if (pendingTemps.contains(t.getId())) continue; // фото з таким самим підписом — не воно
            t.setId(sm.getId());
            t.setCreatedAt(sm.getCreatedAt());
            if (sm.getTimestamp() != null && !sm.getTimestamp().isEmpty()) t.setTimestamp(sm.getTimestamp());
            t.setRaw(sm.getRaw());
            t.setChatId(chatId);
            messageAdapter.notifyItemChanged(i, "TIME");
            reposition(i);
            return;
        }
    }

    /** Повідомлення стає на місце за своїм серверним часом. */
    private void reposition(int i) {
        if (i < 0 || i >= messageList.size()) return;
        Message m = messageList.get(i);
        long t = isoMs(m.getCreatedAt());
        if (t == 0) return;
        int j = i;
        while (j > 0) {
            long p = isoMs(messageList.get(j - 1).getCreatedAt());
            if (p > t) j--; else break;
        }
        if (j == i) {
            while (j < messageList.size() - 1) {
                long n = isoMs(messageList.get(j + 1).getCreatedAt());
                if (n != 0 && n < t) j++; else break;
            }
        }
        if (j == i) return;
        messageList.remove(i);
        messageList.add(j, m);
        messageAdapter.notifyItemMoved(i, j);
        int lo = Math.max(0, Math.min(i, j) - 1), hi = Math.min(messageList.size() - 1, Math.max(i, j) + 1);
        messageAdapter.notifyItemRangeChanged(lo, hi - lo + 1, "GROUP");
    }

    /** Користувач унизу (у межах ~48 dp) — кожна зміна висоти тримає чат унизу; прокрутив угору — не чіпаємо. */
    private boolean stickBottom = true, stickPosted;

    private void setupStickyBottom() {
        if (messagesRecyclerView == null) return;
        final int slop = (int) dpToPx(48);
        messagesRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrollStateChanged(@NonNull RecyclerView rv, int state) {
                if (state == RecyclerView.SCROLL_STATE_DRAGGING) autoScrolling = false; // користувач перехопив
                if (state != RecyclerView.SCROLL_STATE_IDLE) return;
                if (autoScrolling) {
                    // наш плавний доїзд униз скінчився — лишаємось «приклеєними» і доганяємо, якщо щось ще додалось
                    autoScrolling = false;
                    stickBottom = true;
                    keepBottom();
                    return;
                }
                stickBottom = distanceToBottom() <= slop;
            }

            @Override public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                // лише прокрутка користувача (жест / доведення), а не наш доїзд і не зміна розмітки
                if (autoScrolling) return;
                if (dy != 0 && rv.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) stickBottom = distanceToBottom() <= slop;
            }
        });
        messagesRecyclerView.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            if (stickBottom && messagesRecyclerView.getScrollState() == RecyclerView.SCROLL_STATE_IDLE && distanceToBottom() > 0) keepBottom();
        });
    }

    /** Одна прокрутка вниз на кадр, скільки б змін не прийшло. */
    private int stickTries;

    private void keepBottom() {
        if (stickPosted || messagesRecyclerView == null || !stickBottom) return;
        stickPosted = true;
        messagesRecyclerView.postOnAnimation(stickRun);
    }

    private final Runnable stickRun = new Runnable() {
        @Override public void run() {
            stickPosted = false;
            RecyclerView rv = messagesRecyclerView;
            if (!stickBottom || rv == null || messageAdapter == null || messageAdapter.getItemCount() == 0) { stickTries = 0; return; }
            if (rv.getScrollState() != RecyclerView.SCROLL_STATE_IDLE) { stickTries = 0; return; }
            // список ще докладає зміни (нове повідомлення, кнопки бота) — униз уже після них
            if (rv.hasPendingAdapterUpdates() || rv.isLayoutRequested() || rv.isComputingLayout()) {
                if (stickTries++ < 10) keepBottom();
                return;
            }
            int d = distanceToBottom();
            if (d == Integer.MAX_VALUE) {
                rv.scrollToPosition(messageAdapter.getItemCount() - 1);
                if (stickTries++ < 10) keepBottom(); // наступного кадру — дотягнути до самого низу
                return;
            }
            stickTries = 0;
            if (d <= 0) return;
            if (flightActive) return; // політ власної бульбашки сам веде список; доїдемо після нього
            if (d <= (int) dpToPx(6)) { rv.scrollBy(0, d); return; }
            autoScrolling = true;
            rv.smoothScrollBy(0, d, STICK_EASE, Math.min(380, 200 + (int) (d / getResources().getDisplayMetrics().density)));
        }
    };

    /** Плавний доїзд униз — наш, а не користувача (не «відклеює» чат від низу). */
    private boolean autoScrolling;
    /** Летить власна бульбашка з поля вводу — список рухає анімація польоту. */
    private boolean flightActive;
    private static final android.view.animation.Interpolator STICK_EASE = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
    private final Runnable flightGuard = () -> { if (flightActive) { flightActive = false; keepBottom(); } };

    /** Будь-яка зміна списку (нове повідомлення, кнопки бота, правка) — тримаємо внизу, якщо користувач унизу. */
    private final RecyclerView.AdapterDataObserver stickObserver = new RecyclerView.AdapterDataObserver() {
        @Override public void onChanged() { keepBottom(); }
        @Override public void onItemRangeChanged(int a, int b) { keepBottom(); }
        @Override public void onItemRangeChanged(int a, int b, Object p) { keepBottom(); }
        @Override public void onItemRangeInserted(int a, int b) { keepBottom(); }
        @Override public void onItemRangeRemoved(int a, int b) { keepBottom(); }
        @Override public void onItemRangeMoved(int a, int b, int c) { keepBottom(); }
    };

    /** Нове повідомлення прийшло, поки чат відкритий, — воно прочитане (інакше в списку чатів лишиться «1»). */
    private final Runnable markReadTask = () -> {
        if (chatId == null || isFinishing() || !chatId.equals(visibleChatId)) return;
        String last = messageList.isEmpty() ? null : messageList.get(messageList.size() - 1).getId();
        lastMarkedId = last != null ? last : "";
        chatRepository.markMessagesAsRead(chatId, currentUserId);
    };

    private void markReadSoon() {
        if (messagesRecyclerView == null) return;
        messagesRecyclerView.removeCallbacks(markReadTask);
        messagesRecyclerView.postDelayed(markReadTask, 600);
    }

    // ── моє ім'я (для «Переслано від») ──

    private String myDisplayName;

    /** Моє ім'я, як у профілі. Старе збережене при вході могло бути зашифрованим — його не беремо. */
    public String myName() {
        if (myDisplayName != null) return myDisplayName;
        String s = new com.linkup.linkupmobile.utils.SessionManager(this).getUserName();
        return s != null && !s.trim().isEmpty() && !MessageAdapter.looksEncrypted(s) ? s.trim() : null;
    }

    private void loadMyName() {
        com.linkup.linkupmobile.data.repository.SettingsRepository.cachedProfile("me", r -> {
            com.google.gson.JsonObject u = com.linkup.linkupmobile.data.api.EdgeClient.obj(r, "user");
            if (u == null || isFinishing() || isDestroyed()) return;
            String f = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "firstName");
            String l = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "lastName");
            String n = ((f != null && !"null".equals(f) ? f : "") + " " + (l != null && !"null".equals(l) ? l : "")).trim();
            if (n.isEmpty() || n.equals(myDisplayName)) return;
            myDisplayName = n;
            if (messageAdapter != null && messageAdapter.getItemCount() > 0)
                messageAdapter.notifyItemRangeChanged(0, messageAdapter.getItemCount(), "HEAD");
        }, err -> { });
    }


    /** На скільки пікселів низ останнього повідомлення нижче видимої області (MAX — воно далеко). */
    private int distanceToBottom() {
        RecyclerView rv = messagesRecyclerView;
        if (rv == null || rv.getAdapter() == null) return 0;
        int n = rv.getAdapter().getItemCount();
        if (n == 0) return 0;
        LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
        View last = lm != null ? lm.findViewByPosition(n - 1) : null;
        if (last == null) return Integer.MAX_VALUE;
        return lm.getDecoratedBottom(last) - (rv.getHeight() - rv.getPaddingBottom());
    }

    // ═════════════ Перегляд медіа (новий) ═════════════

    /** Фото чи відео повідомлення для переглядача (стікери — ні). */
    private MediaViewer.Item mediaItem(Message x) {
        if (x == null) return null;
        com.linkup.linkupmobile.data.api.MediaInfo mi = com.linkup.linkupmobile.data.api.MediaInfo.parse(x.getRaw());
        if (mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.STICKER) return null;
        String author;
        if (isMine(x)) author = L.t("Ви");
        else {
            author = participantName(x.getSenderId());
            if (author == null) author = x.getSenderName() != null && !x.getSenderName().trim().isEmpty() ? x.getSenderName() : chatName;
        }
        if (mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.VIDEO && mi.url != null)
            return new MediaViewer.Item(mi.url, com.linkup.linkupmobile.data.api.MediaInfo.videoThumb(mi.url), true, x, author);
        if (x.getImageUrl() != null && !x.getImageUrl().isEmpty() && !x.getImageUrl().startsWith("content:") && !x.getImageUrl().startsWith("file:"))
            return new MediaViewer.Item(x.getImageUrl(), null, false, x, author);
        return null;
    }

    /** Відкрити переглядач на цьому повідомленні; гортати можна всі фото й відео чату. */
    public void openMedia(Message m, View from) {
        List<MediaViewer.Item> items = new ArrayList<>();
        int idx = -1;
        for (Message x : messageList) {
            MediaViewer.Item it = mediaItem(x);
            if (it == null) continue;
            if (x == m || (m != null && m.getId() != null && m.getId().equals(x.getId()))) idx = items.size();
            items.add(it);
        }
        if (idx < 0) {
            MediaViewer.Item one = mediaItem(m);
            if (one == null) return;
            items.clear();
            items.add(one);
            idx = 0;
        }
        MediaViewer.open(this, items, idx, from, mediaHost());
    }

    /** За посиланням (з профілю, «Медіа», стікер): якщо це повідомлення чату — з гортанням, інакше саме воно. */
    public void openMediaUrl(String url, View from, boolean video) {
        if (url == null) return;
        for (Message x : messageList) {
            MediaViewer.Item it = mediaItem(x);
            if (it != null && url.equals(it.url)) { openMedia(x, from); return; }
        }
        List<MediaViewer.Item> one = new ArrayList<>();
        one.add(new MediaViewer.Item(url, video ? com.linkup.linkupmobile.data.api.MediaInfo.videoThumb(url) : null, video, null, null));
        MediaViewer.open(this, one, 0, from, mediaHost());
    }

    private MediaViewer.Host mediaHost() {
        return new MediaViewer.Host() {
            @Override public void reply(Message m) { startReply(m); }
            @Override public void forward(Message m) { ForwardSheet.show(ChatActivity.this, m, currentUserId, myName()); }
            @Override public void showInChat(Message m) { if (m.getId() != null) jumpToMessage(m.getId()); }
            @Override public View thumbOf(Message m) {
                int i = m != null ? indexOfId(m.getId()) : -1;
                RecyclerView.ViewHolder vh = i >= 0 ? messagesRecyclerView.findViewHolderForAdapterPosition(i) : null;
                return vh != null ? vh.itemView.findViewById(R.id.imgMessagePhoto) : null;
            }
        };
    }

    // ═════════════ «Друкує…» (як на десктопі) ═════════════

    private View typingView;
    private boolean typingShown, typingWatch;
    private long lastTypingSent;
    private CharSequence typingSavedSub;
    private int typingSavedColor;
    private final List<android.animation.Animator> typingAnims = new ArrayList<>();

    private boolean canTyping() {
        return isPrivateChat() && !"notes".equals(chatType) && otherUserId != null && !Bots.isBot(otherUserId)
                && chatId != null && !"00000000-0000-0000-0000-000000000000".equals(chatId);
    }

    /** Я друкую — повідомляємо співрозмовника (не частіше ніж раз на 2,5 с). */
    private void setupTypingSend() {
        if (inputMessage == null) return;
        inputMessage.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) {
                com.linkup.linkupmobile.data.repository.LiveSync.activity(); // людина тут — пульс частіше
                if (s.length() == 0 || messageBeingEdited != null || !canTyping()) return;
                long now = System.currentTimeMillis();
                if (now - lastTypingSent < 2500) return;
                lastTypingSent = now;
                com.linkup.linkupmobile.data.api.EdgeClient.action(com.linkup.linkupmobile.data.api.EdgeClient.FN_PRESENCE, "typing", null,
                        "partnerId", otherUserId);
            }
        });
    }

    /** Чи друкує співрозмовник — кожні 2 с, поки чат на екрані. */
    private final Runnable typingTick = new Runnable() {
        @Override public void run() {
            if (!typingWatch || messagesRecyclerView == null) return;
            // окремо питаємо лише старий сервер; новий — «друкує» в пульсі або підказкою Realtime
            if (com.linkup.linkupmobile.data.repository.LiveSync.legacyMode() && canTyping() && com.linkup.linkupmobile.data.api.EdgeClient.hasSession()) {
                com.linkup.linkupmobile.data.api.EdgeClient.action(com.linkup.linkupmobile.data.api.EdgeClient.FN_PRESENCE, "is-typing",
                        new com.linkup.linkupmobile.data.api.EdgeClient.ResultCallback() {
                            @Override public void onSuccess(@NonNull com.google.gson.JsonObject r) {
                                if (typingWatch && !isFinishing() && !isDestroyed())
                                    showTyping(com.linkup.linkupmobile.data.api.EdgeClient.bool(r, "typing"));
                            }
                            @Override public void onError(int status, @NonNull String error) { }
                        }, "senderId", otherUserId);
            }
            messagesRecyclerView.postDelayed(this, 2000);
        }
    };

    private void startTypingWatch() {
        if (typingWatch || messagesRecyclerView == null) return;
        typingWatch = true;
        messagesRecyclerView.postDelayed(typingTick, 1200);
        com.linkup.linkupmobile.data.repository.LiveSync.setWatcher(chatWatcher);
        com.linkup.linkupmobile.data.repository.LiveSync.addListener(presenceLive);
        com.linkup.linkupmobile.data.repository.LiveSync.kick(); // одразу: онлайн, «зліпок» чату
    }

    private void stopTypingWatch() {
        typingWatch = false;
        if (messagesRecyclerView != null) {
            messagesRecyclerView.removeCallbacks(typingTick);
            messagesRecyclerView.removeCallbacks(typingOff);
        }
        com.linkup.linkupmobile.data.repository.LiveSync.setWatcher(null);
        com.linkup.linkupmobile.data.repository.LiveSync.removeListener(presenceLive);
        showTyping(false);
    }

    /** Три крапки над полем вводу (як бульбашка співрозмовника) і «друкує…» у шапці. */
    private void showTyping(boolean on) {
        if (on == typingShown) return;
        typingShown = on;
        TextView sub = findViewById(R.id.chatHeaderSubtitle);
        if (on) {
            if (sub != null) {
                typingSavedSub = sub.getText();
                typingSavedColor = sub.getCurrentTextColor();
                sub.setText(L.t("друкує…"));
                sub.setTextColor(com.linkup.linkupmobile.utils.LuTheme.accent(this));
            }
            View b = typingBubble();
            if (b == null) return;
            b.animate().cancel();
            b.setVisibility(View.VISIBLE);
            b.setAlpha(0f);
            b.setScaleX(0.6f);
            b.setScaleY(0.6f);
            b.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
            for (android.animation.Animator an : typingAnims) an.start();
            b.post(this::updateListPadding);
        } else {
            if (sub != null && typingSavedSub != null) {
                Boolean po = partnerOnline;
                if (po != null) { partnerOnline = null; applyPresence(po); }
                else { sub.setText(typingSavedSub); sub.setTextColor(typingSavedColor); }
            }
            typingSavedSub = null;
            if (typingView == null) return;
            View b = typingView;
            b.animate().cancel();
            b.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(() -> {
                if (typingShown) return;
                b.setVisibility(View.GONE);
                for (android.animation.Animator an : typingAnims) an.cancel();
                updateListPadding();
            }).start();
        }
    }

    private View typingBubble() {
        if (typingView != null) return typingView;
        View input = findViewById(R.id.chatInputContainer);
        if (input == null || !(input.getParent() instanceof androidx.constraintlayout.widget.ConstraintLayout)) return null;
        androidx.constraintlayout.widget.ConstraintLayout parent = (androidx.constraintlayout.widget.ConstraintLayout) input.getParent();
        LinearLayout b = new LinearLayout(this);
        b.setGravity(android.view.Gravity.CENTER_VERTICAL);
        b.setBackgroundResource(R.drawable.lu_bubble_other);
        b.setElevation(dpToPx(1));
        b.setPadding((int) dpToPx(16), (int) dpToPx(13), (int) dpToPx(16), (int) dpToPx(13));
        b.setPivotX(0f);
        int dot = (int) dpToPx(7);
        typingAnims.clear();
        for (int i = 0; i < 3; i++) {
            View d = new View(this);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(getColor(R.color.lu_text_hint));
            d.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dot, dot);
            if (i > 0) lp.setMarginStart((int) dpToPx(5));
            b.addView(d, lp);
            // хвиля: крапки по черзі підстрибують і світлішають
            ObjectAnimator an = ObjectAnimator.ofPropertyValuesHolder(d,
                    PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, -dpToPx(4), 0f),
                    PropertyValuesHolder.ofFloat(View.ALPHA, 0.45f, 1f, 0.45f));
            an.setDuration(900);
            an.setStartDelay(i * 150L);
            an.setRepeatCount(ValueAnimator.INFINITE);
            an.setInterpolator(new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f));
            typingAnims.add(an);
            d.setAlpha(0.45f);
        }
        androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp =
                new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
        View edit = findViewById(R.id.editPreviewLayout);
        lp.bottomToTop = edit != null && edit.getParent() == parent ? R.id.editPreviewLayout : R.id.chatInputContainer;
        lp.setMarginStart((int) dpToPx(12));
        lp.bottomMargin = (int) dpToPx(6);
        b.setVisibility(View.GONE);
        parent.addView(b, lp);
        typingView = b;
        return b;
    }

    // ═════════════ Живе оновлення чату (LiveSync / Realtime) ═════════════

    private String lastStamp;
    private long liveTypingUntil;

    /** Відкритий чат для LiveSync: «зліпок» змінився — дотягуємо повідомлення; «друкує» — з пульсу чи Realtime. */
    private final com.linkup.linkupmobile.data.repository.LiveSync.ChatWatcher chatWatcher =
            new com.linkup.linkupmobile.data.repository.LiveSync.ChatWatcher() {
                @Override public String chatId() { return chatId; }
                @Override public String partnerId() { return canTyping() ? otherUserId : null; }
                @Override public void onStamp(String stamp) {
                    if (stamp == null) return;
                    if (lastStamp != null && !stamp.equals(lastStamp)) RealtimeManager.kick(chatId);
                    lastStamp = stamp;
                }
                @Override public void onTyping(boolean typing, boolean live) {
                    if (isFinishing() || isDestroyed() || !typingWatch || messagesRecyclerView == null) return;
                    long now = android.os.SystemClock.elapsedRealtime();
                    if (live) {
                        // підказка з Realtime: показуємо, поки приходять нові (співрозмовник шле їх кожні ~2,5 с)
                        liveTypingUntil = now + 5_000;
                        showTyping(true);
                        messagesRecyclerView.removeCallbacks(typingOff);
                        messagesRecyclerView.postDelayed(typingOff, 5_200);
                    } else if (typing || now >= liveTypingUntil) {
                        showTyping(typing);
                    }
                }
            };

    private final Runnable typingOff = () -> {
        if (android.os.SystemClock.elapsedRealtime() >= liveTypingUntil) showTyping(false);
    };

    /** Онлайн співрозмовника — з того самого пульсу, що й головний екран (без окремих запитів). */
    private final com.linkup.linkupmobile.data.repository.LiveSync.Listener presenceLive = (sig, p) -> {
        if (isFinishing() || isDestroyed() || !isPrivateChat() || otherUserId == null) return;
        applyPresence(p != null && Boolean.TRUE.equals(p.get(otherUserId)));
    };

    // ═════════════ Android: «Поділитися», клавіатура, картинка в картинці ═════════════

    public static final String EXTRA_SHARE_TEXT = "lu_share_text";
    public static final String EXTRA_SHARE_URIS = "lu_share_uris";
    /** Картинки, що надсилаються як є (GIF анімується, PNG/WebP зберігають прозорість). */
    private static final int RAW_IMAGE_LIMIT = 9_700_000;

    /** Тип вкладення за MIME: GIF/PNG/WebP — «сирою» картинкою, решта фото — зі стисненням. */
    private String kindFor(Uri u, @androidx.annotation.Nullable android.content.ClipDescription d) {
        String m = null;
        try { m = getContentResolver().getType(u); } catch (Exception ignored) { }
        if (m == null && d != null && d.getMimeTypeCount() > 0) m = d.getMimeType(0);
        if (m == null) return "FILE";
        if (m.equals("image/gif") || m.equals("image/png") || m.equals("image/webp")) return "RAWIMG";
        if (m.startsWith("image/")) return "IMAGE";
        if (m.startsWith("video/")) return "VIDEO";
        if (m.startsWith("audio/")) return "AUDIO";
        return "FILE";
    }

    /** Прийшли з «Поділитися»: текст — у поле вводу, вкладення — одразу в чат. Лише раз. */
    // ═════════════ Чернетки ═════════════

    private String draftKey() {
        if (chatId != null) return chatId;
        return otherUserId != null ? "u:" + otherUserId : null;
    }

    /** Недописане минулого разу — назад у поле (якщо туди нічого не поділилися). */
    private void restoreDraft() {
        if (inputMessage == null || inputMessage.length() > 0) return;
        String d = com.linkup.linkupmobile.utils.Drafts.get(this, draftKey());
        if (d == null && chatId != null && otherUserId != null) d = com.linkup.linkupmobile.utils.Drafts.get(this, "u:" + otherUserId);
        if (d == null) return;
        inputMessage.setText(d);
        inputMessage.setSelection(inputMessage.getText().length());
    }

    /** Вийшли з чату — що лишилось у полі, те й чернетка (під час редагування — не чіпаємо). */
    private void saveDraft() {
        if (inputMessage == null || messageBeingEdited != null) return;
        String t = inputMessage.getText().toString();
        com.linkup.linkupmobile.utils.Drafts.put(this, draftKey(), t);
        if (chatId != null && otherUserId != null) com.linkup.linkupmobile.utils.Drafts.clear(this, "u:" + otherUserId);
    }

    private void consumeShare(@androidx.annotation.Nullable Bundle saved) {
        Intent in = getIntent();
        if (saved != null || in == null) return;
        String text = in.getStringExtra(EXTRA_SHARE_TEXT);
        java.util.ArrayList<Uri> uris = Build.VERSION.SDK_INT >= 33
                ? in.getParcelableArrayListExtra(EXTRA_SHARE_URIS, Uri.class) : legacyUris(in);
        in.removeExtra(EXTRA_SHARE_TEXT);
        in.removeExtra(EXTRA_SHARE_URIS);
        if (text != null && inputMessage != null) {
            inputMessage.setText(text);
            inputMessage.setSelection(inputMessage.getText().length());
            inputMessage.requestFocus();
        }
        if (uris != null && !uris.isEmpty()) {
            for (int i = 0; i < uris.size(); i++) {
                final Uri u = uris.get(i);
                final String k = kindFor(u, null);
                messagesRecyclerView.postDelayed(() -> { if (!isFinishing()) sendAttachment(u, k); }, 700L + i * 200L);
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static java.util.ArrayList<Uri> legacyUris(Intent in) { return in.getParcelableArrayListExtra(EXTRA_SHARE_URIS); }

    /** GIF і стікери з клавіатури (Gboard, SwiftKey), вставка картинки з буфера чи перетягування — у чат. */
    private void setupRichInput() {
        if (inputMessage == null) return;
        androidx.core.view.ViewCompat.setOnReceiveContentListener(inputMessage, new String[]{"image/*", "video/*"}, (view, payload) -> {
            android.util.Pair<androidx.core.view.ContentInfoCompat, androidx.core.view.ContentInfoCompat> split =
                    payload.partition(item -> item.getUri() != null);
            androidx.core.view.ContentInfoCompat media = split.first;
            if (media != null) {
                android.content.ClipData clip = media.getClip();
                for (int i = 0; i < clip.getItemCount() && i < 10; i++) {
                    final Uri u = clip.getItemAt(i).getUri();
                    final String k = kindFor(u, clip.getDescription());
                    messagesRecyclerView.postDelayed(() -> { if (!isFinishing()) sendAttachment(u, k); }, i * 150L);
                }
            }
            return split.second; // текст — як звичайно
        });
    }

    /** Код з повідомлення (підтвердження, PIN): 5–8 цифр або 4+ поруч зі словом «код». */
    @androidx.annotation.Nullable
    private static String findCode(@androidx.annotation.Nullable String text) {
        if (text == null || text.length() > 400) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<![\\d.,:/-])(\\d{4,8})(?![\\d.,:/-])").matcher(text);
        if (!m.find()) return null;
        String code = m.group(1);
        boolean word = java.util.regex.Pattern.compile("(?iu)(код|code|pin|пін|пароль|otp|kod|código|codice|passwort|mot de passe)").matcher(text).find();
        return code.length() >= 5 || word ? code : null;
    }

    private void copyPlain(String s, String toast) {
        android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) cb.setPrimaryClip(android.content.ClipData.newPlainText("LinkUp", s));
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, toast, Toast.LENGTH_SHORT).show(); // Android 13+ показує своє
    }

    /** Фото — у буфер обміну (як картинку, а не посилання): вставляється в будь-який застосунок. */
    private void copyPhoto(@androidx.annotation.Nullable String url) {
        if (url == null || url.isEmpty()) return;
        UPLOAD_IO.execute(() -> {
            try {
                java.io.File src = com.bumptech.glide.Glide.with(getApplicationContext()).asFile().load(url).submit().get();
                java.io.File dir = new java.io.File(getCacheDir(), "clip");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                java.io.File[] old = dir.listFiles();
                if (old != null) for (java.io.File f : old) //noinspection ResultOfMethodCallIgnored
                    f.delete();
                String low = url.toLowerCase(Locale.ROOT);
                String ext = low.contains(".png") ? ".png" : low.contains(".gif") ? ".gif" : low.contains(".webp") ? ".webp" : ".jpg";
                java.io.File out = new java.io.File(dir, "linkup_" + System.currentTimeMillis() + ext);
                java.nio.file.Files.copy(src.toPath(), out.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                Uri u = androidx.core.content.FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", out);
                runOnUiThread(() -> {
                    android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cb != null) cb.setPrimaryClip(android.content.ClipData.newUri(getContentResolver(), "LinkUp", u));
                    if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, L.t("Фото скопійовано"), Toast.LENGTH_SHORT).show();
                });
            } catch (Throwable t) {
                runOnUiThread(() -> Toast.makeText(this, L.t("Не вдалося скопіювати фото"), Toast.LENGTH_SHORT).show());
            }
        });
    }

    /** Вийшли з LinkUp, поки грає відео з переглядача — воно продовжує грати маленьким вікном. */
    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (Build.VERSION.SDK_INT >= 26 && MediaViewer.pipReady()
                && getPackageManager().hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)) {
            try {
                enterPictureInPictureMode(new android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(MediaViewer.pipAspect()).build());
            } catch (Exception ignored) { }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPip, @NonNull android.content.res.Configuration cfg) {
        super.onPictureInPictureModeChanged(inPip, cfg);
        MediaViewer.pip(inPip);
    }

    // ═════════════ Канали: хто може писати ═════════════

    /** Моя роль у каналах — щоб поле вводу не блимало, поки сервер відповідає. */
    private static final java.util.Map<String, String> CHANNEL_ROLES = new java.util.HashMap<>();
    private boolean systemChat;

    private void setupChannelInput() {
        if (!"channel".equals(chatType) || chatId == null) return;
        systemChat = getIntent().getBooleanExtra("CHAT_SYSTEM", false);
        if (systemChat) markVerified();
        String known = CHANNEL_ROLES.get(chatId);
        if (known != null) applyChannelRole(known);
        else if (systemChat) applyChannelRole("member");
        chatRepository.chatInfo(chatId, new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(com.google.gson.JsonObject r) {
                if (isFinishing() || isDestroyed()) return;
                com.google.gson.JsonObject chat = com.linkup.linkupmobile.data.api.EdgeClient.obj(r, "chat");
                if (chat != null && com.linkup.linkupmobile.data.api.EdgeClient.bool(chat, "is_system") && !systemChat) {
                    systemChat = true;
                    markVerified();
                }
                String role = com.linkup.linkupmobile.data.api.EdgeClient.str(r, "myRole");
                if (role == null) role = "member";
                CHANNEL_ROLES.put(chatId, role);
                applyChannelRole(role);
            }
            @Override public void onError(String message) { }
        });
    }

    private void markVerified() {
        TextView n = findViewById(R.id.chatHeaderName);
        if (n == null) return;
        CharSequence cur = n.getText();
        if (cur instanceof android.text.Spanned && ((android.text.Spanned) cur).getSpans(0, cur.length(), android.text.style.ImageSpan.class).length > 0) return;
        n.setText(com.linkup.linkupmobile.ui.custom.Verified.name(this, cur, n.getTextSize()));
    }

    /** Писати в каналі можуть власник і адміни; решта бачить пояснення замість поля вводу. */
    private void applyChannelRole(String role) {
        boolean canPost = "owner".equals(role) || "admin".equals(role);
        ViewGroup input = findViewById(R.id.chatInputContainer);
        View capsule = findViewById(R.id.inputCapsule);
        if (input == null || capsule == null) return;
        TextView bar = input.findViewWithTag("lu_readonly");
        if (canPost) {
            capsule.setVisibility(View.VISIBLE);
            if (btnSend != null) btnSend.setVisibility(View.VISIBLE);
            if (bar != null) bar.setVisibility(View.GONE);
            return;
        }
        capsule.setVisibility(View.GONE);
        if (btnSend != null) btnSend.setVisibility(View.GONE);
        if (bar == null) {
            bar = new TextView(this);
            bar.setTag("lu_readonly");
            bar.setGravity(android.view.Gravity.CENTER);
            bar.setTextSize(13.5f);
            bar.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            bar.setTextColor(getColor(R.color.lu_text_secondary));
            bar.setMinHeight((int) dpToPx(50));
            bar.setPadding((int) dpToPx(16), (int) dpToPx(10), (int) dpToPx(16), (int) dpToPx(10));
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(dpToPx(26));
            g.setColor(getColor(R.color.lu_card));
            g.setStroke(Math.max(1, (int) dpToPx(1)), getColor(R.color.lu_card_edge));
            bar.setBackground(g);
            input.addView(bar, new android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        bar.setText(systemChat ? L.t("📢 Офіційний канал LinkUp: новини й оновлення")
                : L.t("📢 Писати в цьому каналі можуть лише адміністратори"));
        bar.setVisibility(View.VISIBLE);
        updateBotMenuButton();
    }

    // ═════════════ Відповідь ═════════════

    /** Заголовок панелі над полем вводу (спільна для редагування й відповіді). */
    private TextView panelTitle() {
        return (TextView) ((ViewGroup) tvEditPreviewText.getParent()).getChildAt(0);
    }

    /** reply = true — панель відповіді, false — редагування. */
    private void setPanelMode(boolean reply) {
        ImageView icon = findViewById(R.id.editPreviewIcon);
        if (icon != null) icon.setImageResource(reply ? R.drawable.lu_ic_reply : R.drawable.lu_ic_pencil);
        if (!reply) panelTitle().setText(R.string.lu_t_430);
    }

    /** Відповісти на повідомлення: панель над полем вводу з цитатою, фокус і клавіатура. */
    public void startReply(Message m) {
        if (m == null || m.getId() == null || m.getId().startsWith("temp_")) return;
        if (messageBeingEdited != null) {
            messageBeingEdited = null;
            inputMessage.setText("");
            btnSend.setImageResource(R.drawable.lu_ic_send);
        }
        replyingTo = m;
        setPanelMode(true);
        String who = isMine(m) ? L.t("Ви") : (m.getSenderName() != null && !m.getSenderName().trim().isEmpty() ? m.getSenderName() : L.t("Користувач"));
        panelTitle().setText(isMine(m) ? L.t("Відповідь на ваше повідомлення") : L.t("Відповідь для") + " " + who);
        tvEditPreviewText.setText(com.linkup.linkupmobile.ui.adapters.MessageAdapter.quoteText(m));
        if (editPreviewLayout.getVisibility() != View.VISIBLE) {
            editPreviewLayout.setVisibility(View.VISIBLE);
            editPreviewLayout.setAlpha(0f);
            editPreviewLayout.setTranslationY(dpToPx(14));
            editPreviewLayout.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        } else {
            tvEditPreviewText.setAlpha(0f);
            tvEditPreviewText.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        }
        messagesRecyclerView.post(this::updateListPadding);
        inputMessage.requestFocus();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(inputMessage, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    }

    /** Скасувати відповідь (набраний текст лишається). */
    private void cancelReply() {
        replyingTo = null;
        if (messageBeingEdited != null) return;
        editPreviewLayout.animate().alpha(0f).translationY(dpToPx(10)).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(() -> {
            if (replyingTo != null || messageBeingEdited != null) {
                editPreviewLayout.setAlpha(1f);
                editPreviewLayout.setTranslationY(0f);
                return;
            }
            editPreviewLayout.setVisibility(View.GONE);
            editPreviewLayout.setAlpha(1f);
            editPreviewLayout.setTranslationY(0f);
            setPanelMode(false);
            messagesRecyclerView.post(this::updateListPadding);
        }).start();
    }

    /** id повідомлення, на яке відповідаємо (і закрити панель) або null. */
    private String takeReplyId() {
        if (replyingTo == null) return null;
        String id = replyingTo.getId();
        cancelReply();
        return id;
    }

    /** Перейти до повідомлення (з цитати) і підсвітити його; якщо воно старіше — спершу довантажити історію. */
    public void jumpToMessage(String id) {
        int pos = indexOfMessage(id);
        if (pos < 0) {
            if (!fullHistory) {
                pendingJump = id;
                if (!historyLoading) loadFullHistory();
            } else {
                Toast.makeText(this, L.t("Повідомлення не знайдено — можливо, його видалили"), Toast.LENGTH_SHORT).show();
            }
            return;
        }
        LinearLayoutManager lm = (LinearLayoutManager) messagesRecyclerView.getLayoutManager();
        if (lm == null) return;
        stickBottom = false; // перейшли до старого повідомлення — не тягнемо вниз
        lm.scrollToPositionWithOffset(pos, Math.max(0, messagesRecyclerView.getHeight() / 3));
        messagesRecyclerView.postDelayed(() -> flashRow(pos), 60);
    }

    private void flashRow(int pos) {
        RecyclerView.ViewHolder vh = messagesRecyclerView.findViewHolderForAdapterPosition(pos);
        if (vh == null) return;
        View row = vh.itemView;
        android.graphics.drawable.ColorDrawable tint = new android.graphics.drawable.ColorDrawable(
                androidx.core.graphics.ColorUtils.setAlphaComponent(com.linkup.linkupmobile.utils.LuTheme.accent(this), 0x38));
        row.setForeground(tint);
        ValueAnimator va = ValueAnimator.ofInt(255, 0);
        va.setStartDelay(350);
        va.setDuration(1100);
        va.addUpdateListener(an -> tint.setAlpha((int) an.getAnimatedValue()));
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) { if (row.getForeground() == tint) row.setForeground(null); }
        });
        va.start();
        View b = row.findViewById(R.id.msgBubble);
        if (b == null || b.getVisibility() != View.VISIBLE) b = row.findViewById(R.id.cardMessagePhoto);
        if (b != null) {
            final View bb = b;
            bb.animate().scaleX(1.05f).scaleY(1.05f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(() ->
                    bb.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start()).start();
        }
    }

    // ═════════════ Міні-плеєр ═════════════

    /** Плаваючий плеєр (поверх профілю): своє голосове — до повідомлення, з іншого чату — через головний екран. */
    @Override
    public boolean onPlayerOpen(VoicePlayer.Track t) {
        if (t.chatId != null && !t.chatId.equals(chatId)) return false;
        jumpToMessage(t.id);
        return true;
    }

    /** Плеєр над полем вводу (і над панеллю відповіді, якщо вона відкрита). */
    private void setupMiniPlayer() {
        View edit = findViewById(R.id.editPreviewLayout);
        if (edit == null || !(edit.getParent() instanceof androidx.constraintlayout.widget.ConstraintLayout)) return;
        androidx.constraintlayout.widget.ConstraintLayout parent = (androidx.constraintlayout.widget.ConstraintLayout) edit.getParent();
        miniPlayer = new MiniPlayer(this);
        androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp = new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0, -2);
        lp.startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
        lp.endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
        lp.bottomToTop = R.id.editPreviewLayout;
        lp.leftMargin = lp.rightMargin = (int) dpToPx(12);
        lp.setMarginStart((int) dpToPx(12));
        lp.setMarginEnd((int) dpToPx(12));
        lp.bottomMargin = (int) dpToPx(8);
        parent.addView(miniPlayer, parent.indexOfChild(edit) + 1, lp);
        miniPlayer.setOnHeight(h -> {
            updateListPadding(); // кожен кадр анімації плеєра — без запізнення й ривка
            View down = findViewById(R.id.btnScrollDown);
            if (down != null) down.setTranslationY(-h);
            if (downBadge != null) downBadge.setTranslationY(-h + dpToPx(10));
        });
        miniPlayer.setOnOpen(t -> {
            if (t.chatId == null || t.chatId.equals(chatId)) jumpToMessage(t.id);
        });
    }

    // 🔥 ДОДАТКОВИЙ МЕТОД ДЛЯ СКИДАННЯ РЕДАГУВАННЯ 🔥
    private void cancelEditMode() {
        captionEdit = false;
        messageBeingEdited = null;
        replyingTo = null;
        editPreviewLayout.setVisibility(View.GONE);
        inputMessage.setText("");
        btnSend.setImageResource(R.drawable.lu_ic_send);
        messagesRecyclerView.post(this::updateListPadding); // Повертаємо іконку паперового літачка
    }

    // 🔥 ПУБЛІЧНИЙ МЕТОД: Його буде викликати MessageAdapter при довгому натисканні 🔥
    private MessageMenu messageMenu;

    // ═════════════ Пошук у чаті ═════════════

    private ChatSearch chatSearch;

    private void setupSearch() {
        LinearLayout box = findViewById(R.id.chatCallButtons);
        androidx.constraintlayout.widget.ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
        if (box == null || header == null) return;
        ImageView b = new ImageView(this);
        b.setImageResource(R.drawable.lu_ic_search);
        b.setColorFilter(com.linkup.linkupmobile.utils.LuTheme.accent(this));
        int p = (int) dpToPx(9);
        b.setPadding(p, p, p, p);
        android.util.TypedValue tv = new android.util.TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        b.setBackgroundResource(tv.resourceId);
        b.setContentDescription(L.t("Пошук у чаті"));
        box.addView(b, new LinearLayout.LayoutParams((int) dpToPx(40), (int) dpToPx(40)));
        chatSearch = new ChatSearch(header, new ChatSearch.Host() {
            @Override public List<Message> messages() { return messageList; }
            @Override public void jumpTo(int pos) { searchJump(pos); }
            @Override public void highlight(String q) { if (messageAdapter != null) messageAdapter.setSearch(q); }
            @Override public boolean fullHistory() { return fullHistory || chatId == null; }
            @Override public void loadHistory(Runnable done) {
                afterHistory = done;
                if (!historyLoading) loadFullHistory();
            }
        });
        b.setOnClickListener(v -> {
            if (messageAdapter != null && messageAdapter.isPicking()) endPicking();
            chatSearch.open();
        });
    }

    /** До збігу пошуку: у третину екрана й коротка підсвітка (альбом — його перша картка). */
    private void searchJump(int pos) {
        if (messageAdapter == null || pos < 0 || pos >= messageList.size()) return;
        while (pos > 0 && messageAdapter.albumTail(pos)) pos--;
        LinearLayoutManager lm = (LinearLayoutManager) messagesRecyclerView.getLayoutManager();
        if (lm == null) return;
        stickBottom = false;
        messagesRecyclerView.stopScroll();
        lm.scrollToPositionWithOffset(pos, Math.max(0, messagesRecyclerView.getHeight() / 3));
        final int fp = pos;
        messagesRecyclerView.postDelayed(() -> flashRow(fp), 60);
    }

    // ═════════════ Вибір кількох повідомлень ═════════════

    private LinearLayout pickBar;
    private TextView pickCount;
    private View pickCopy, pickForward, pickDelete;

    private void setupPicking() {
        // тап у режимі вибору — вибрати/зняти (самі рядки при цьому нічого не відкривають)
        final int slop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        messagesRecyclerView.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            float x0, y0;
            long t0;

            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull android.view.MotionEvent e) {
                if (messageAdapter == null || !messageAdapter.isPicking()) return false;
                switch (e.getActionMasked()) {
                    case android.view.MotionEvent.ACTION_DOWN:
                        x0 = e.getX();
                        y0 = e.getY();
                        t0 = e.getEventTime();
                        return false;
                    case android.view.MotionEvent.ACTION_UP:
                        if (Math.abs(e.getX() - x0) > slop || Math.abs(e.getY() - y0) > slop || e.getEventTime() - t0 > 450) return false;
                        View child = rv.findChildViewUnder(e.getX(), e.getY());
                        int pos = child != null ? rv.getChildAdapterPosition(child) : RecyclerView.NO_POSITION;
                        if (pos != RecyclerView.NO_POSITION) onPickToggled(messageAdapter.togglePick(pos));
                        return true; // дотик — наш, рядок отримає скасування
                    default:
                        return false;
                }
            }
        });
    }

    private void startPicking(Message first) {
        if (messageAdapter == null) return;
        if (chatSearch != null && chatSearch.isOpen()) chatSearch.close();
        androidx.constraintlayout.widget.ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
        if (header == null) return;
        if (pickBar == null) {
            pickBar = HeaderBar.create(header, R.id.avatarWrapper);
            pickBar.addView(HeaderBar.icon(this, R.drawable.lu_ic_close, 0, L.t("Скасувати"), v -> endPicking()));
            pickCount = new TextView(this);
            pickCount.setTextSize(17);
            pickCount.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
            pickCount.setTextColor(getColor(R.color.lu_text_primary));
            pickCount.setPadding((int) dpToPx(12), 0, 0, 0);
            pickBar.addView(pickCount, new LinearLayout.LayoutParams(0, -2, 1f));
            pickCopy = HeaderBar.icon(this, R.drawable.lu_ic_copy, 0, L.t("Копіювати"), v -> copyPicked());
            pickForward = HeaderBar.icon(this, R.drawable.lu_ic_forward, 0, L.t("Переслати"), v -> forwardPicked());
            pickDelete = HeaderBar.icon(this, R.drawable.lu_ic_delete, 0, L.t("Видалити"), v -> deletePicked());
            for (View v : new View[]{pickCopy, pickForward, pickDelete}) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
                lp.setMarginStart((int) dpToPx(6));
                pickBar.addView(v, lp);
            }
            ((ImageView) pickDelete).setColorFilter(getColor(R.color.lu_error));
        }
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        messageAdapter.setPicking(true);
        HeaderBar.swap(header, pickBar, true);
        int pos = messageList.indexOf(first);
        onPickToggled(pos >= 0 ? messageAdapter.togglePick(pos) : 0);
    }

    private void endPicking() {
        if (messageAdapter == null || !messageAdapter.isPicking()) return;
        messageAdapter.setPicking(false);
        androidx.constraintlayout.widget.ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
        if (header != null && pickBar != null) HeaderBar.swap(header, pickBar, false);
    }

    private void onPickToggled(int n) {
        if (n <= 0) { endPicking(); return; }
        if (pickCount == null) return;
        pickCount.setText(L.t("Вибрано:") + " " + n);
        List<Message> ms = messageAdapter.pickedMessages();
        boolean anyText = false, allMine = true, anyForward = false;
        for (Message m : ms) {
            if (pickText(m) != null) anyText = true;
            if (ForwardSheet.canForward(m)) anyForward = true;
            if (m.getSenderId() == null || !m.getSenderId().equals(currentUserId)) allMine = false;
        }
        setEnabledSoft(pickCopy, anyText);
        setEnabledSoft(pickForward, anyForward);
        setEnabledSoft(pickDelete, allMine);
    }

    private static void setEnabledSoft(View v, boolean on) {
        if (v == null) return;
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.3f);
    }

    /** Текст для копіювання: звичайний текст або підпис до фото/відео. */
    private static String pickText(Message m) {
        com.linkup.linkupmobile.data.api.MediaInfo mi = com.linkup.linkupmobile.data.api.MediaInfo.parse(m.getRaw());
        if (mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.TEXT && m.getImageUrl() == null) {
            String t = m.getContent();
            return t != null && !t.trim().isEmpty() ? t : null;
        }
        return mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.IMAGE || mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.VIDEO
                ? mi.caption : null;
    }

    private void copyPicked() {
        List<Message> ms = messageAdapter.pickedMessages();
        java.util.Set<String> senders = new java.util.HashSet<>();
        for (Message m : ms) if (pickText(m) != null) senders.add(String.valueOf(m.getSenderId()));
        StringBuilder b = new StringBuilder();
        for (Message m : ms) {
            String t = pickText(m);
            if (t == null) continue;
            if (b.length() > 0) b.append("\n\n");
            if (senders.size() > 1) { // кілька авторів — з іменами, як у Telegram
                boolean me = m.getSenderId() != null && m.getSenderId().equals(currentUserId);
                String who = me ? myName() : (participantName(m.getSenderId()) != null ? participantName(m.getSenderId()) : m.getSenderName());
                if (who != null && !who.isEmpty()) b.append(who).append(", [").append(m.getTimestamp() != null ? m.getTimestamp() : "").append("]:\n");
            }
            b.append(t);
        }
        if (b.length() == 0) return;
        copyPlain(b.toString(), L.t("Скопійовано"));
        endPicking();
    }

    private void forwardPicked() {
        List<Message> ms = messageAdapter.pickedMessages();
        endPicking();
        ForwardSheet.show(this, ms, currentUserId, myName());
    }

    private void deletePicked() {
        final List<Message> ms = messageAdapter.pickedMessages();
        if (ms.isEmpty()) return;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(ms.size() == 1 ? L.t("Видалити повідомлення?") : L.t("Видалити повідомлення:") + " " + ms.size() + "?")
                .setMessage(L.t("Повідомлення зникнуть в усіх учасників чату. Скасувати це не можна."))
                .setPositiveButton(L.t("Видалити"), (dlg, w) -> {
                    endPicking();
                    if (ms.size() == 1) { deleteMessage(ms.get(0)); return; }
                    deleteMany(ms);
                })
                .setNegativeButton(L.t("Скасувати"), null)
                .show();
    }

    /** Кілька моїх повідомлень — одним запитом (старий сервер без delete-many — по одному). */
    private void deleteMany(List<Message> ms) {
        final List<String> ids = new ArrayList<>();
        for (Message m : ms) {
            if (m.getId() == null) continue;
            if (!m.getId().startsWith("temp_")) { ids.add(m.getId()); pendingDeletes.add(m.getId()); }
            animateRemoval(m.getId());
        }
        if (ids.isEmpty()) return;
        chatRepository.deleteMany(ids, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() { pendingDeletes.removeAll(ids); }
            @Override public void onError(String error) {
                String low = error != null ? error.toLowerCase(java.util.Locale.ROOT) : "";
                if (low.contains("action") || low.contains("unknown")) { // сервер ще без delete-many
                    for (String id : ids) chatRepository.deleteMessageSoft(id, new ChatRepository.ActionCallback() {
                        @Override public void onSuccess() { pendingDeletes.remove(id); }
                        @Override public void onError(String e) { pendingDeletes.remove(id); loadMessagesFromDatabase(true); }
                    });
                    return;
                }
                pendingDeletes.removeAll(ids);
                Toast.makeText(ChatActivity.this, L.t("Не вдалося видалити: ") + error, Toast.LENGTH_SHORT).show();
                loadMessagesFromDatabase(true);
            }
        });
    }

    // ═════════════ Закріплене повідомлення ═════════════

    private static Object pinListenerOwner;
    private LinearLayout pinnedBar;
    private TextView pinnedText;
    private String pinnedShownId;

    /** Смужка під шапкою: «📌 Закріплене · текст» (тап — до повідомлення, ✕ — відкріпити). */
    private void setupPinnedBar() {
        androidx.constraintlayout.widget.ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
        if (header == null || chatId == null) return;
        int acc = com.linkup.linkupmobile.utils.LuTheme.accent(this);
        pinnedBar = new LinearLayout(this);
        pinnedBar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(dpToPx(16));
        bg.setColor((acc & 0x00FFFFFF) | 0x1A000000);
        pinnedBar.setBackground(bg);
        pinnedBar.setPadding((int) dpToPx(12), (int) dpToPx(7), (int) dpToPx(4), (int) dpToPx(7));
        ImageView pin = new ImageView(this);
        pin.setImageResource(R.drawable.lu_ic_pin);
        pin.setColorFilter(acc);
        pinnedBar.addView(pin, new LinearLayout.LayoutParams((int) dpToPx(18), (int) dpToPx(18)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding((int) dpToPx(10), 0, 0, 0);
        TextView label = new TextView(this);
        label.setText(L.t("Закріплене повідомлення"));
        label.setTextSize(12);
        label.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        label.setTextColor(acc);
        col.addView(label);
        pinnedText = new TextView(this);
        pinnedText.setTextSize(13.5f);
        pinnedText.setSingleLine(true);
        pinnedText.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pinnedText.setTextColor(getColor(R.color.lu_text_primary));
        col.addView(pinnedText);
        pinnedBar.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView x = new ImageView(this);
        x.setImageResource(R.drawable.lu_ic_close);
        x.setColorFilter(getColor(R.color.lu_text_hint));
        int p = (int) dpToPx(8);
        x.setPadding(p, p, p, p);
        x.setContentDescription(L.t("Відкріпити"));
        x.setOnClickListener(v -> pinMessage(null));
        pinnedBar.addView(x, new LinearLayout.LayoutParams((int) dpToPx(34), (int) dpToPx(34)));
        pinnedBar.setOnClickListener(v -> { if (pinnedShownId != null) jumpToMessage(pinnedShownId); });
        pinnedBar.setVisibility(View.GONE);
        androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp =
                new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(0, -2);
        lp.startToStart = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
        lp.endToEnd = androidx.constraintlayout.widget.ConstraintLayout.LayoutParams.PARENT_ID;
        lp.topToBottom = R.id.avatarWrapper;
        lp.topMargin = (int) dpToPx(10);
        header.addView(pinnedBar, lp);
        pinListenerOwner = this;
        ChatRepository.setPinListener(id -> { if (id.equals(chatId)) applyPinned(); });
        applyPinned();
    }

    private void applyPinned() {
        if (pinnedBar == null || chatId == null) return;
        Message m = ChatRepository.pinnedFor(chatId);
        boolean show = m != null && m.getId() != null;
        pinnedShownId = show ? m.getId() : null;
        if (show) pinnedText.setText(MessageAdapter.quoteText(m));
        if (show == (pinnedBar.getVisibility() == View.VISIBLE)) return;
        pinnedBar.animate().cancel();
        if (show) {
            pinnedBar.setVisibility(View.VISIBLE);
            pinnedBar.setAlpha(0f);
            pinnedBar.setTranslationY(-dpToPx(8));
            pinnedBar.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
        } else {
            pinnedBar.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                    .withEndAction(() -> { if (pinnedShownId == null) pinnedBar.setVisibility(View.GONE); }).start();
        }
    }

    private void pinMessage(Message m) {
        if (chatId == null) return;
        chatRepository.pinMessage(chatId, m, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() { }
            @Override public void onError(String error) {
                String low = error != null ? error.toLowerCase(java.util.Locale.ROOT) : "";
                Toast.makeText(ChatActivity.this, low.contains("admin") ? L.t("Закріплювати можуть лише адміністратори")
                        : L.t("Не вдалося закріпити: ") + error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ═════════════ Хто прочитав (групи) ═════════════

    private void showReaders(Message m) {
        chatRepository.readers(m.getId(), new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(com.google.gson.JsonObject r) {
                if (isFinishing() || isDestroyed()) return;
                com.google.gson.JsonArray arr = com.linkup.linkupmobile.data.api.EdgeClient.arr(r, "readers");
                List<String> rows = new ArrayList<>();
                for (com.google.gson.JsonElement e : arr) {
                    com.google.gson.JsonObject o = e.getAsJsonObject();
                    String n = ((nz(com.linkup.linkupmobile.data.api.EdgeClient.str(o, "first_name")) + " "
                            + nz(com.linkup.linkupmobile.data.api.EdgeClient.str(o, "last_name"))).trim());
                    if (n.isEmpty()) n = L.t("Користувач");
                    rows.add(n + "  ·  " + whenShort(com.linkup.linkupmobile.data.api.EdgeClient.str(o, "read_at")));
                }
                androidx.appcompat.app.AlertDialog.Builder b = new androidx.appcompat.app.AlertDialog.Builder(ChatActivity.this)
                        .setTitle(L.t("Хто прочитав"))
                        .setPositiveButton(L.t("Закрити"), null);
                if (rows.isEmpty()) b.setMessage(L.t("Ще ніхто не прочитав"));
                else b.setItems(rows.toArray(new String[0]), null);
                b.show();
            }
            @Override public void onError(String message) {
                Toast.makeText(ChatActivity.this, L.t("Не вдалося завантажити: ") + message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static String nz(String s) { return s != null ? s : ""; }

    /** «12:30» сьогодні, інакше «13.11 12:30». */
    private static String whenShort(String iso) {
        if (iso == null) return "";
        try {
            java.time.ZonedDateTime t = java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneId.systemDefault());
            boolean today = t.toLocalDate().equals(java.time.LocalDate.now());
            return t.format(java.time.format.DateTimeFormatter.ofPattern(today ? "HH:mm" : "dd.MM HH:mm"));
        } catch (Exception e) {
            return "";
        }
    }

    // ═════════════ Відкладені повідомлення ═════════════

    private TextView scheduledChip;
    private final List<com.google.gson.JsonObject> scheduledItems = new ArrayList<>();
    private final Runnable scheduledTick = this::refreshScheduled;

    /** Довге натискання «Надіслати» — надіслати пізніше; годинник у полі — список відкладених. */
    private void setupScheduled() {
        if (btnSend == null || chatId == null || "secret".equals(chatType)) return;
        btnSend.setOnLongClickListener(v -> {
            String text = inputMessage.getText().toString().trim();
            if (!sendActive || messageBeingEdited != null || text.isEmpty()) return false;
            com.linkup.linkupmobile.utils.UiSounds.feedback(v, android.view.HapticFeedbackConstants.LONG_PRESS);
            askScheduleTime(text);
            return true;
        });
        LinearLayout capsule = findViewById(R.id.inputCapsule);
        if (capsule != null) {
            scheduledChip = new TextView(this);
            scheduledChip.setTextSize(13);
            scheduledChip.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            int acc = com.linkup.linkupmobile.utils.LuTheme.accent(this);
            scheduledChip.setTextColor(acc);
            android.graphics.drawable.Drawable clock = androidx.core.content.ContextCompat.getDrawable(this, R.drawable.ic_access_time);
            if (clock != null) {
                clock = clock.mutate();
                clock.setTint(acc);
                int sz = (int) dpToPx(17);
                clock.setBounds(0, 0, sz, sz);
                scheduledChip.setCompoundDrawablesRelative(clock, null, null, null);
                scheduledChip.setCompoundDrawablePadding((int) dpToPx(4));
            }
            scheduledChip.setGravity(android.view.Gravity.CENTER_VERTICAL);
            scheduledChip.setPadding((int) dpToPx(8), 0, (int) dpToPx(10), 0);
            scheduledChip.setContentDescription(L.t("Відкладені повідомлення"));
            scheduledChip.setOnClickListener(v -> showScheduledList());
            scheduledChip.setVisibility(View.GONE);
            capsule.addView(scheduledChip, new LinearLayout.LayoutParams(-2, (int) dpToPx(50)));
        }
        refreshScheduled();
    }

    private void refreshScheduled() {
        if (chatId == null || scheduledChip == null) return;
        scheduledChip.removeCallbacks(scheduledTick);
        chatRepository.scheduled(chatId, new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(com.google.gson.JsonObject r) {
                if (isFinishing() || isDestroyed()) return;
                scheduledItems.clear();
                long next = Long.MAX_VALUE;
                for (com.google.gson.JsonElement e : com.linkup.linkupmobile.data.api.EdgeClient.arr(r, "scheduled")) {
                    com.google.gson.JsonObject o = e.getAsJsonObject();
                    scheduledItems.add(o);
                    try { next = Math.min(next, java.time.OffsetDateTime.parse(com.linkup.linkupmobile.data.api.EdgeClient.str(o, "sendAt")).toInstant().toEpochMilli()); }
                    catch (Exception ignored) { }
                }
                scheduledChip.setText(String.valueOf(scheduledItems.size()));
                scheduledChip.setVisibility(scheduledItems.isEmpty() ? View.GONE : View.VISIBLE);
                // щойно настане час найближчого — оновимо (сервер надсилає їх щохвилини)
                if (next != Long.MAX_VALUE) {
                    long wait = Math.max(30_000, next - System.currentTimeMillis() + 70_000);
                    if (wait < 6 * 3600_000L) scheduledChip.postDelayed(scheduledTick, wait);
                }
            }
            @Override public void onError(String message) { }
        });
    }

    private void askScheduleTime(String text) {
        java.time.ZonedDateTime now = java.time.ZonedDateTime.now();
        java.util.List<String> labels = new ArrayList<>();
        java.util.List<java.time.ZonedDateTime> times = new ArrayList<>();
        java.time.ZonedDateTime inHour = now.plusHours(1).withSecond(0).withNano(0);
        labels.add(L.t("Через годину") + " · " + inHour.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
        times.add(inHour);
        if (now.getHour() < 19) {
            labels.add(L.t("Сьогодні о 20:00"));
            times.add(now.withHour(20).withMinute(0).withSecond(0).withNano(0));
        }
        labels.add(L.t("Завтра о 9:00"));
        times.add(now.plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0));
        labels.add(L.t("Вибрати дату й час…"));
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(L.t("Надіслати пізніше"))
                .setItems(labels.toArray(new String[0]), (d, i) -> {
                    if (i < times.size()) scheduleSend(text, times.get(i));
                    else pickScheduleTime(text);
                })
                .setNegativeButton(L.t("Скасувати"), null)
                .show();
    }

    private void pickScheduleTime(String text) {
        java.time.ZonedDateTime n = java.time.ZonedDateTime.now().plusMinutes(5);
        new android.app.DatePickerDialog(this, (dp, y, mo, day) ->
                new android.app.TimePickerDialog(this, (tp, h, mi) -> {
                    java.time.ZonedDateTime t = java.time.ZonedDateTime.of(y, mo + 1, day, h, mi, 0, 0, java.time.ZoneId.systemDefault());
                    if (t.isBefore(java.time.ZonedDateTime.now())) {
                        Toast.makeText(this, L.t("Цей час уже минув"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    scheduleSend(text, t);
                }, n.getHour(), n.getMinute(), android.text.format.DateFormat.is24HourFormat(this)).show(),
                n.getYear(), n.getMonthValue() - 1, n.getDayOfMonth()).show();
    }

    private void scheduleSend(String text, java.time.ZonedDateTime when) {
        if (chatId == null) return;
        final String replyId = takeReplyId();
        inputMessage.setText("");
        chatRepository.schedule(chatId, text, when.toOffsetDateTime().toString(), replyId, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(ChatActivity.this, L.t("Буде надіслано") + " " + when.format(java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm")),
                        Toast.LENGTH_SHORT).show();
                refreshScheduled();
            }
            @Override public void onError(String error) {
                if (inputMessage.length() == 0) { inputMessage.setText(text); inputMessage.setSelection(text.length()); }
                Toast.makeText(ChatActivity.this, L.t("Не вдалося запланувати: ") + error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showScheduledList() {
        if (scheduledItems.isEmpty()) return;
        String[] rows = new String[scheduledItems.size()];
        for (int i = 0; i < rows.length; i++) {
            com.google.gson.JsonObject o = scheduledItems.get(i);
            String t = nz(com.linkup.linkupmobile.data.api.EdgeClient.str(o, "content")).replace('\n', ' ');
            if (t.length() > 80) t = t.substring(0, 80) + "…";
            rows[i] = whenShort(com.linkup.linkupmobile.data.api.EdgeClient.str(o, "sendAt")) + "  ·  " + t;
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(L.t("Відкладені повідомлення"))
                .setItems(rows, (d, i) -> scheduledActions(scheduledItems.get(i)))
                .setPositiveButton(L.t("Закрити"), null)
                .show();
    }

    private void scheduledActions(com.google.gson.JsonObject o) {
        String id = com.linkup.linkupmobile.data.api.EdgeClient.str(o, "id");
        if (id == null) return;
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(L.t("Відкладене повідомлення"))
                .setMessage(com.linkup.linkupmobile.data.api.EdgeClient.str(o, "content"))
                .setPositiveButton(L.t("Надіслати зараз"), (d, w) -> chatRepository.scheduledNow(id, new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() { refreshScheduled(); loadMessagesFromDatabase(true); }
                    @Override public void onError(String e) { Toast.makeText(ChatActivity.this, e, Toast.LENGTH_SHORT).show(); }
                }))
                .setNegativeButton(L.t("Не надсилати"), (d, w) -> chatRepository.scheduledCancel(id, new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() { refreshScheduled(); }
                    @Override public void onError(String e) { Toast.makeText(ChatActivity.this, e, Toast.LENGTH_SHORT).show(); }
                }))
                .setNeutralButton(L.t("Закрити"), null)
                .show();
    }

    // ═════════════ Підпис до фото/відео ═════════════

    /** Правка підпису (не тексту): «Надіслати» з порожнім полем прибирає підпис. */
    private boolean captionEdit;
    /** id → новий content медіа, поки сервер не підтвердив (перезавантаження списку не відкочує). */
    private final java.util.Map<String, String> pendingRaw = new java.util.HashMap<>();

    /** Повідомлення, у якому зберігається підпис: в альбомі — те, що вже має підпис, інакше перше. */
    private Message captionTarget(Message m) {
        if (messageAdapter == null) return m;
        List<Message> all = messageAdapter.albumMembers(m);
        for (Message x : all) if (com.linkup.linkupmobile.data.api.MediaInfo.parse(x.getRaw()).caption != null) return x;
        return all.isEmpty() ? m : all.get(0);
    }

    private void startCaptionEdit(Message m) {
        Message t = captionTarget(m);
        if (t == null || t.getId() == null) return;
        String cap = com.linkup.linkupmobile.data.api.MediaInfo.parse(t.getRaw()).caption;
        currentSelectedMessage = t;
        legacyAction(R.id.actionEdit, t); // та сама панель редагування над полем
        captionEdit = true;
        tvEditPreviewText.setText(L.t("Підпис до фото"));
        inputMessage.setText(cap != null ? cap : "");
        inputMessage.setSelection(inputMessage.getText().length());
    }

    private void submitCaption(String cap) {
        Message t = messageBeingEdited;
        captionEdit = false;
        inputMessage.setText("");
        cancelEditMode();
        if (t == null || t.getId() == null || t.getRaw() == null) return;
        com.linkup.linkupmobile.data.api.MediaInfo mi = com.linkup.linkupmobile.data.api.MediaInfo.parse(t.getRaw());
        String old = mi.caption != null ? mi.caption : "";
        if (old.equals(cap)) return;
        String prefix = mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.VIDEO ? "VIDEO:" : "IMAGE:";
        String name = mi.name != null ? mi.name : (mi.type == com.linkup.linkupmobile.data.api.MediaInfo.Type.VIDEO ? "video.mp4" : "photo.jpg");
        final String raw = prefix + mi.url + "|" + name + com.linkup.linkupmobile.data.api.MediaInfo.extras(cap, mi.album);
        final String id = t.getId();
        int i = indexOfId(id);
        if (i >= 0) {
            Message cur = messageList.get(i);
            cur.setRaw(raw);
            cur.setContent(cap.isEmpty() ? null : cap);
            cur.setEdited(true);
            messageAdapter.notifyItemChanged(i); // альбом перемалюється сам
        }
        pendingRaw.put(id, raw);
        chatRepository.updateMessageText(id, raw, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() { pendingRaw.remove(id); }
            @Override public void onError(String error) {
                pendingRaw.remove(id);
                Toast.makeText(ChatActivity.this, L.t("Не вдалося змінити підпис: ") + error, Toast.LENGTH_SHORT).show();
                loadMessagesFromDatabase(true);
            }
        });
    }

    // ═════════════ Дзвінки ═════════════

    private Boolean pendingCallVideo;
    private final androidx.activity.result.ActivityResultLauncher<String[]> callPerms =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(), res -> {
                Boolean v = pendingCallVideo;
                pendingCallVideo = null;
                if (v == null) return;
                if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED) startCall(v);
                else Toast.makeText(this, L.t("Для дзвінка потрібен доступ до мікрофона"), Toast.LENGTH_SHORT).show();
            });

    private void setupCallButtons() {
        View box = findViewById(R.id.chatCallButtons);
        if (box == null) return;
        boolean can = isPrivateChat() && otherUserId != null && !"notes".equals(chatType) && !Bots.isBot(otherUserId);
        box.setVisibility(View.VISIBLE); // тут і кнопка пошуку
        findViewById(R.id.btnVoiceCall).setVisibility(can ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnVideoCall).setVisibility(can ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnVoiceCall).setOnClickListener(v -> requestCall(false));
        findViewById(R.id.btnVideoCall).setOnClickListener(v -> requestCall(true));
    }

    // ═════════════ Ланцюжок і тотем пари (як на десктопі) ═════════════

    private View streakChip;
    private com.linkup.linkupmobile.ui.custom.TotemView streakTotem;
    private ImageView streakCount;
    private com.linkup.linkupmobile.data.model.Streak streak;

    /** Чип у шапці особистого чату: міні-тотем + ланцюжок; тап — картка тотема. */
    private void setupStreakChip() {
        boolean grp = "group".equals(chatType);
        if ((!isPrivateChat() && !grp) || "notes".equals(chatType) || chatId == null || (!grp && otherUserId == null)) return;
        LinearLayout box = findViewById(R.id.chatCallButtons);
        if (box == null) return;
        if (grp) {
            box.setVisibility(View.VISIBLE);
            findViewById(R.id.btnVoiceCall).setVisibility(View.GONE);
            findViewById(R.id.btnVideoCall).setVisibility(View.GONE);
        }
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout chip = new LinearLayout(this);
        chip.setGravity(android.view.Gravity.CENTER_VERTICAL);
        chip.setPadding(Math.round(3 * dp), 0, Math.round(10 * dp), 0);
        android.widget.FrameLayout holder = new android.widget.FrameLayout(this);
        android.graphics.drawable.GradientDrawable hb = new android.graphics.drawable.GradientDrawable();
        hb.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        hb.setColor(getColor(R.color.lu_tile_icon_bg));
        holder.setBackground(hb);
        streakTotem = new com.linkup.linkupmobile.ui.custom.TotemView(this);
        holder.addView(streakTotem, new android.widget.FrameLayout.LayoutParams(Math.round(26 * dp), Math.round(26 * dp), android.view.Gravity.CENTER));
        chip.addView(holder, new LinearLayout.LayoutParams(Math.round(28 * dp), Math.round(28 * dp)));
        streakCount = new ImageView(this);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
        cl.setMarginStart(Math.round(4 * dp));
        chip.addView(streakCount, cl);
        chip.setContentDescription(L.t("Ланцюжок"));
        chip.setOnClickListener(v -> {
            if (streak == null) return;
            TotemSheet.nextGroup = "group".equals(chatType);
            TotemSheet.nextMood = totemMood;
            TotemSheet.nextNote = totemNote;
            TotemSheet.show(this, chatId, streak, chatName, s -> {
                com.linkup.linkupmobile.data.repository.ChatRepository.STREAKS.put(chatId, s);
                applyStreak(s);
            });
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Math.round(34 * dp));
        lp.setMarginEnd(Math.round(4 * dp));
        box.addView(chip, 0, lp);
        streakChip = chip;
        chip.setVisibility(View.GONE);
        applyStreak(com.linkup.linkupmobile.data.repository.ChatRepository.STREAKS.get(chatId));
        chatRepository.totem(chatId, new com.linkup.linkupmobile.data.repository.ChatRepository.StreakCallback() {
            @Override public void onResult(com.linkup.linkupmobile.data.model.Streak s) {
                runOnUiThread(() -> {
                    if (isFinishing() || s == null) return;
                    com.linkup.linkupmobile.data.repository.ChatRepository.STREAKS.put(chatId, s);
                    applyStreak(s);
                });
            }
            @Override public void onError(String message) { }
        });
    }

    // ── настрій тотема з розмови ──
    private com.linkup.linkupmobile.ui.custom.TotemView.Mood totemMood;
    private String totemNote;
    private boolean moodLoop;
    private final Runnable moodTick = new Runnable() {
        @Override public void run() {
            updateTotemMood();
            if (!isFinishing() && messagesRecyclerView != null) messagesRecyclerView.postDelayed(this, 4000);
        }
    };

    private void updateTotemMood() {
        if (streakTotem == null || streak == null) return;
        TotemMood.Result r = TotemMood.of(messageList, currentUserId, streak, "group".equals(chatType));
        totemMood = r.mood;
        totemNote = r.note;
        streakTotem.setMood(r.mood);
    }

    private void applyStreak(com.linkup.linkupmobile.data.model.Streak s) {
        if (streakChip == null) return;
        if (botPartner()) { streakChip.setVisibility(View.GONE); return; } // у ботів немає ланцюжка й тотема
        streak = s;
        if (s == null || !s.any()) { streakChip.setVisibility(View.GONE); return; }
        float dp = getResources().getDisplayMetrics().density;
        int accent = com.linkup.linkupmobile.utils.LuTheme.accent(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setCornerRadius(17 * dp);
        if (s.atRisk()) {
            bg.setColor(android.graphics.Color.TRANSPARENT);
            bg.setStroke(Math.max(1, Math.round(dp)), getColor(R.color.lu_text_hint), 4 * dp, 3 * dp);
        } else {
            bg.setColor(androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x1A));
            bg.setStroke(Math.max(1, Math.round(dp)), androidx.core.graphics.ColorUtils.setAlphaComponent(accent, 0x38));
        }
        streakChip.setBackground(bg);
        streakTotem.set(s, true);
        if (!moodLoop && messagesRecyclerView != null) { moodLoop = true; messagesRecyclerView.postDelayed(moodTick, 1200); }
        if (s.visible()) {
            streakCount.setImageDrawable(new com.linkup.linkupmobile.ui.custom.StreakBadge(this, s, null, 13f));
            streakCount.setVisibility(View.VISIBLE);
            streakChip.setPadding(Math.round(3 * dp), 0, Math.round(10 * dp), 0);
        } else {
            streakCount.setVisibility(View.GONE);
            streakChip.setPadding(Math.round(3 * dp), 0, Math.round(3 * dp), 0);
        }
        streakChip.setVisibility(View.VISIBLE);
    }

    // ═════════════ Звернення за ~тегами ═════════════

    private Mentions mentions;

    private void setupMentions() {
        if (inputMessage == null || chatId == null || "notes".equals(chatType)) return;
        mentions = new Mentions(this, inputMessage, findViewById(R.id.inputCapsule), currentUserId);
        chatRepository.participants(chatId, new com.linkup.linkupmobile.data.repository.ChatRepository.JsonArrayCallback() {
            @Override public void onResult(com.google.gson.JsonArray items) { runOnUiThread(() -> { if (mentions != null) mentions.setPeople(items); onParticipants(items); }); }
            @Override public void onError(String message) { }
        });
    }

    /** Тап по ~тегу в повідомленні — профіль цієї людини. */
    public void openMention(String tag) {
        Mentions.Person p = mentions != null ? mentions.find(tag) : null;
        if (p == null) {
            Toast.makeText(this, L.t("Користувача з таким тегом немає в цьому чаті"), Toast.LENGTH_SHORT).show();
            return;
        }
        ImageView from = findViewById(R.id.chatHeaderAvatar);
        expandUserProfile(from, p.id, p.avatar.isEmpty() ? null : p.avatar);
    }

    private void requestCall(boolean video) {
        com.linkup.linkupmobile.call.CallManager cm = com.linkup.linkupmobile.call.CallManager.get(this);
        if (cm.busy()) { Toast.makeText(this, L.t("Ви вже в дзвінку"), Toast.LENGTH_SHORT).show(); return; }
        if (chatId == null) return;
        List<String> need = new ArrayList<>();
        if (androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) need.add(android.Manifest.permission.RECORD_AUDIO);
        if (video && androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) need.add(android.Manifest.permission.CAMERA);
        if (need.isEmpty()) { startCall(video); return; }
        pendingCallVideo = video;
        callPerms.launch(need.toArray(new String[0]));
    }

    private void startCall(boolean video) {
        com.linkup.linkupmobile.call.CallManager.get(this).startCall(
                new com.linkup.linkupmobile.call.CallManager.Peer(otherUserId, chatId, chatName, chatAvatarUrl, null), video);
    }

    /** Нове контекстне меню: бульбашка над розмитим чатом, панель реакцій зверху, дії знизу. */
    public void showMessageContextMenu(View fullItemRow, View messageBubble, Message message) {
        if (messageMenu != null && messageMenu.isOpen()) return;
        if (messageAdapter != null && messageAdapter.isPicking()) { // у режимі вибору довге натискання теж просто вибирає
            int pp = messageList.indexOf(message);
            if (pp >= 0) onPickToggled(messageAdapter.togglePick(pp));
            return;
        }
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        currentSelectedMessage = message;
        boolean mine = message.getSenderId() != null && message.getSenderId().equals(currentUserId);
        com.linkup.linkupmobile.data.api.MediaInfo mi = com.linkup.linkupmobile.data.api.MediaInfo.parse(message.getRaw());
        com.linkup.linkupmobile.data.api.MediaInfo.Type type = mi.type;
        boolean photo = message.getImageUrl() != null || type == com.linkup.linkupmobile.data.api.MediaInfo.Type.IMAGE;
        boolean text = type == com.linkup.linkupmobile.data.api.MediaInfo.Type.TEXT && message.getImageUrl() == null;
        boolean isCall = type == com.linkup.linkupmobile.data.api.MediaInfo.Type.CALL;
        boolean savable = photo || (mi.url != null && type != com.linkup.linkupmobile.data.api.MediaInfo.Type.CONTACT && !isCall);
        boolean real = message.getId() != null && !message.getId().startsWith("temp_");

        List<MessageMenu.Item> items = MessageMenu.list();
        if (real && !isCall) items.add(new MessageMenu.Item(R.drawable.lu_ic_reply, L.t("Відповісти"), false, () -> startReply(message)));
        if (ForwardSheet.canForward(message)) items.add(new MessageMenu.Item(R.drawable.lu_ic_forward, L.t("Переслати"), false,
                () -> ForwardSheet.show(this, message, currentUserId, myName())));
        if (text) items.add(new MessageMenu.Item(R.drawable.lu_ic_copy, L.t("Копіювати"), false, () -> {
            android.content.ClipboardManager cb = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cb != null) cb.setPrimaryClip(android.content.ClipData.newPlainText("LinkUp", message.getContent()));
            Toast.makeText(this, L.t("Скопійовано"), Toast.LENGTH_SHORT).show();
        }));
        String code = text ? findCode(message.getContent()) : null;
        if (code != null) items.add(new MessageMenu.Item(R.drawable.lu_ic_copy, L.t("Копіювати код") + " " + code, false,
                () -> copyPlain(code, L.t("Код скопійовано"))));
        if (photo) {
            String purl = message.getImageUrl() != null ? message.getImageUrl() : mi.url;
            if (purl != null && !purl.startsWith("content:") && !purl.startsWith("file:"))
                items.add(new MessageMenu.Item(R.drawable.lu_ic_copy, L.t("Копіювати фото"), false, () -> copyPhoto(purl)));
        }
        if (savable) items.add(new MessageMenu.Item(R.drawable.lu_ic_download, photo ? L.t("Зберегти в галерею") : L.t("Завантажити"), false,
                () -> legacyAction(R.id.actionSave, message)));
        if (real && !isCall && !"notes".equals(chatType)) items.add(new MessageMenu.Item(R.drawable.lu_ic_bookmark, L.t("Зберегти в нотатки"), false,
                () -> chatRepository.saveToNotes(message.getRaw() != null ? message.getRaw() : message.getContent(), new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() { Toast.makeText(ChatActivity.this, L.t("Збережено в нотатки"), Toast.LENGTH_SHORT).show(); }
                    @Override public void onError(String e) { Toast.makeText(ChatActivity.this, L.t("Не вдалося зберегти"), Toast.LENGTH_SHORT).show(); }
                })));
        if (mine && text && real) items.add(new MessageMenu.Item(R.drawable.lu_ic_edit, L.t("Редагувати"), false, () -> legacyAction(R.id.actionEdit, message)));
        boolean media = type == com.linkup.linkupmobile.data.api.MediaInfo.Type.IMAGE || type == com.linkup.linkupmobile.data.api.MediaInfo.Type.VIDEO;
        if (mine && media && real && !"secret".equals(chatType)) {
            boolean hasCap = captionTarget(message) != null && com.linkup.linkupmobile.data.api.MediaInfo.parse(captionTarget(message).getRaw()).caption != null;
            items.add(new MessageMenu.Item(R.drawable.lu_ic_edit, hasCap ? L.t("Змінити підпис") : L.t("Додати підпис"), false,
                    () -> startCaptionEdit(message)));
        }
        if (real && messageAdapter != null) items.add(new MessageMenu.Item(R.drawable.lu_ic_check, L.t("Вибрати"), false, () -> startPicking(message)));
        if (real && !isCall && chatId != null && !"secret".equals(chatType)) {
            Message cur = ChatRepository.pinnedFor(chatId);
            boolean isPinned = cur != null && message.getId().equals(cur.getId());
            items.add(new MessageMenu.Item(R.drawable.lu_ic_pin, isPinned ? L.t("Відкріпити") : L.t("Закріпити"), false,
                    () -> pinMessage(isPinned ? null : message)));
        }
        if (mine && real && "group".equals(chatType)) items.add(new MessageMenu.Item(R.drawable.lu_ic_eye, L.t("Хто прочитав"), false,
                () -> showReaders(message)));
        if (mine) items.add(new MessageMenu.Item(R.drawable.lu_ic_delete, L.t("Видалити"), true, () -> legacyAction(R.id.actionDelete, message)));
        if (!mine && real) items.add(new MessageMenu.Item(R.drawable.lu_ic_block, L.t("Поскаржитися"), true, () -> reportMessage(message)));

        final View row = fullItemRow;
        messageMenu = MessageMenu.show(this, row, messageBubble, mine, message.myReaction(), real && !isCall, items, new MessageMenu.Host() {
            @Override public void onReact(String emoji) { toggleReaction(message, emoji); }
            @Override public void onBlur(boolean on) { animateBackgroundBlur(on); }
            @Override public void onClosed() { row.setAlpha(1f); }
        });
        row.setAlpha(0f);
    }

    /** Дії, що вже реалізовані кнопками старого меню (редагування, видалення, збереження). */
    private void legacyAction(int id, Message m) {
        currentSelectedMessage = m;
        View v = findViewById(id);
        if (v != null) v.performClick();
    }

    private void reportMessage(Message m) {
        String[] reasons = {L.t("Спам або реклама"), L.t("Образа або агресія"), L.t("Шахрайство / фішинг"),
                L.t("Неприйнятний контент"), L.t("Інше")};
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(L.t("Скарга на повідомлення"))
                .setItems(reasons, (dlg, which) -> chatRepository.report(chatId, m.getId(), reasons[which], new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() { Toast.makeText(ChatActivity.this, L.t("Скаргу надіслано"), Toast.LENGTH_SHORT).show(); }
                    @Override public void onError(String e) { Toast.makeText(ChatActivity.this, e, Toast.LENGTH_SHORT).show(); }
                }))
                .setNegativeButton(L.t("Скасувати"), null)
                .show();
    }

    // ═════════════ Реакції ═════════════

    /** Поставити / зняти реакцію: одразу на екрані, потім звіряємо з сервером. */
    public void toggleReaction(Message m, String emoji) {
        if (m == null || emoji == null || m.getId() == null || m.getId().startsWith("temp_")) return;
        List<Message.Reaction> old = m.getReactions();
        String myOld = m.myReaction();
        boolean adding = !emoji.equals(myOld);
        if (adding) com.linkup.linkupmobile.utils.UiSounds.play(this, com.linkup.linkupmobile.utils.UiSounds.TAP);
        com.linkup.linkupmobile.data.model.User cu = new com.linkup.linkupmobile.utils.SessionManager(this).getCurrentUser();
        String me = cu != null && cu.getName() != null ? cu.getName().trim().split(" ")[0] : "";
        List<Message.Reaction> next = new ArrayList<>();
        for (Message.Reaction r : old) {
            if (r.mine) {
                List<String> who = new ArrayList<>(r.who);
                who.remove(me);
                if (r.count > 1) next.add(new Message.Reaction(r.emoji, r.count - 1, false, who));
            } else if (adding && r.emoji.equals(emoji)) {
                List<String> who = new ArrayList<>(r.who);
                who.add(0, me);
                next.add(new Message.Reaction(r.emoji, r.count + 1, true, who));
            } else next.add(r);
        }
        boolean present = false;
        for (Message.Reaction r : next) if (r.emoji.equals(emoji)) present = true;
        if (adding && !present) next.add(new Message.Reaction(emoji, 1, true, java.util.Collections.singletonList(me)));
        applyReactions(m, next, adding ? emoji : null);
        chatRepository.react(m.getId(), emoji, new ChatRepository.ReactionsCallback() {
            @Override
            public void onResult(List<Message.Reaction> server) {
                if (isFinishing() || isDestroyed()) return;
                Message probe = new Message(m.getId(), null, null, null, null, null);
                probe.setReactions(server);
                if (!probe.reactionsSignature().equals(m.reactionsSignature())) applyReactions(m, server, null);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                applyReactions(m, old, null);
                Toast.makeText(ChatActivity.this, L.t("Не вдалося поставити реакцію"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void applyReactions(Message m, List<Message.Reaction> rs, String pop) {
        m.setReactions(rs);
        if (messageAdapter == null) return;
        int pos = messageList.indexOf(m);
        if (pos < 0) {
            for (int i = 0; i < messageList.size(); i++) {
                if (m.getId() != null && m.getId().equals(messageList.get(i).getId())) {
                    messageList.get(i).setReactions(rs);
                    pos = i;
                    break;
                }
            }
        }
        if (pos < 0) return;
        messageAdapter.markPop(m.getId(), pop);
        messageAdapter.notifyItemChanged(pos, "REACTIONS");
    }

    /** Подвійний тап: швидка реакція (обирається в Оформленні, типово 👍) з "вибухом" емодзі з місця дотику. */
    public void quickReact(Message m, float rawX, float rawY) {
        if (m == null || m.getId() == null || m.getId().startsWith("temp_")) return;
        if (messageAdapter != null && messageAdapter.isPicking()) return;
        String quick = com.linkup.linkupmobile.utils.AppPrefs.quickReaction(this);
        boolean adding = !quick.equals(m.myReaction());
        toggleReaction(m, quick);
        if (!adding) return;
        android.graphics.drawable.Drawable e = com.linkup.linkupmobile.ui.custom.LuVector.emoji(this, quick);
        if (e == null) return;
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        ImageView burst = new ImageView(this);
        burst.setImageDrawable(e);
        int size = Math.round(dpToPx(64));
        decor.addView(burst, new android.widget.FrameLayout.LayoutParams(size, size));
        int[] dl = new int[2];
        decor.getLocationOnScreen(dl);
        burst.setX(rawX - dl[0] - size / 2f);
        burst.setY(rawY - dl[1] - size / 2f);
        burst.setScaleX(0.2f);
        burst.setScaleY(0.2f);
        burst.setRotation(-18f);
        burst.animate().scaleX(1.25f).scaleY(1.25f).rotation(8f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP)
                .withEndAction(() -> burst.animate().translationYBy(-dpToPx(46)).alpha(0f).scaleX(0.8f).scaleY(0.8f)
                        .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(new android.view.animation.AccelerateInterpolator())
                        .withEndAction(() -> decor.removeView(burst)).start()).start();
    }

    private void closeMessageContextMenu() {
        contextMenuDimBackground.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        animateBackgroundBlur(false);

        contextMenuPanel.animate()
                .alpha(0f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                .start();

        clonedMessageContainer.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationY(originalMessageY) // 🔥 ПОВЕРТАЄМО ІДЕАЛЬНО НА ОРИГІНАЛЬНУ ПОЗИЦІЮ 🔥
                .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                .setInterpolator(new android.view.animation.DecelerateInterpolator()) // Плавне гальмування
                .withEndAction(() -> {
                    // 🔥 СПОЧАТКУ проявляємо оригінал, щоб не було миготіння
                    if (currentSelectedMessageView != null) {
                        currentSelectedMessageView.setAlpha(1f);
                        currentSelectedMessageView = null;
                    }
                    // 🔥 І ТІЛЬКИ ПОТІМ ховаємо клон
                    messageContextMenuOverlay.setVisibility(View.GONE);
                    clonedMessageContainer.removeAllViews();
                })
                .start();
    }

    // М'який хардверний блюр (БЕЗ блюру самої фотки)
    private void animateBackgroundBlur(boolean show) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            // Беремо конкретні елементи заднього плану, а НЕ весь екран
            View messages = findViewById(R.id.messagesRecyclerView);
            View header = findViewById(R.id.chatHeaderLayout);
            View input = findViewById(R.id.chatInputContainer);

            android.graphics.RenderEffect blurEffect = null;

            if (show && !com.linkup.linkupmobile.utils.Perf.isLowEnd(this)) {
                // Створюємо блюр тільки якщо треба показати
                blurEffect = android.graphics.RenderEffect.createBlurEffect(15f, 15f, android.graphics.Shader.TileMode.CLAMP);
            }

            // Застосовуємо блюр тільки до фонових шарів. Оверлей з фоткою залишається чистим!
            if (messages != null) messages.setRenderEffect(blurEffect);
            if (header != null) header.setRenderEffect(blurEffect);
            if (input != null) input.setRenderEffect(blurEffect);
        }
    }

    /** Профіль людини (тап по аватарці): аватарка розростається у фото на весь екран — див. PartnerProfile. */
    public void expandUserProfile(ImageView smallAvatar, String userId, String avatarUrl) {
        if (smallAvatar == null || userId == null) return;
        android.view.inputmethod.InputMethodManager imm0 = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm0 != null && inputMessage != null) imm0.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        PartnerProfile.show(this, smallAvatar, userId, avatarUrl, knownName(userId), profileHost());
    }

    /** Картка групи / каналу (тап по шапці). */
    public void expandGroupProfile() {
        android.view.inputmethod.InputMethodManager imm0 = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm0 != null && inputMessage != null) imm0.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        TextView tvName = findViewById(R.id.chatHeaderName);
        PartnerProfile.showGroup(this, findViewById(R.id.chatHeaderAvatar), chatId, chatType,
                tvName != null ? tvName.getText().toString() : chatName, chatAvatarUrl, profileHost());
    }

    private PartnerProfile.Host profileHost() {
        return new PartnerProfile.Host() {
            @Override public boolean isPartner(String id) {
                return id != null && id.equals(otherUserId) && !"group".equals(chatType) && !"channel".equals(chatType);
            }
            @Override public boolean isMe(String id) { return id != null && id.equals(currentUserId); }
            @Override public String presence() {
                TextView sub = findViewById(R.id.chatHeaderSubtitle);
                return sub != null ? sub.getText().toString() : null;
            }
            @Override public String chatId() { return chatId; }
            @Override public com.linkup.linkupmobile.data.model.Streak streak() { return streak; }
            @Override public void openTotem() { if (streakChip != null) streakChip.performClick(); }
            @Override public void call(boolean video) { requestCall(video); }
            @Override public void message(String id, String name, String avatar) { openContact(id, name, avatar); }
            @Override public void openPhoto(String url, View from) { openMediaUrl(url, from, false); }
            @Override public List<String> chatPhotos() {
                List<String> out = new ArrayList<>();
                for (int i = messageList.size() - 1; i >= 0 && out.size() < 30; i--) {
                    String u = messageList.get(i).getImageUrl();
                    if (u != null && u.startsWith("http")) out.add(u);
                }
                return out;
            }
            @Override public List<Message> chatMessages() { return new ArrayList<>(messageList); }
            @Override public void playVideo(String url) { openMediaUrl(url, null, true); }
            @Override public void openFile(String url, String name) { ChatActivity.this.openFile(url, name); }
            @Override public boolean backOverlay() {
                if (findViewById(R.id.videoOverlay).getVisibility() == View.VISIBLE) { closeVideo(); return true; }
                if (photoPreviewOverlay.getVisibility() == View.VISIBLE) { closePhotoPreview(); return true; }
                return false;
            }
            @Override public void addMembers(List<String> exclude, Runnable done) {
                AddMembersSheet.show(ChatActivity.this, chatId, "channel".equals(chatType), exclude, done);
            }
            @Override public void leftChat() {
                if (isFinishing()) return;
                closeChatWithAnimation();
            }
            @Override public void pickImage(java.util.function.Consumer<Uri> cb) {
                pickedImage = cb;
                imagePicker.launch(new androidx.activity.result.PickVisualMediaRequest.Builder()
                        .setMediaType(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
            }
            @Override public void chatUpdated(String name, String avatarUrl) {
                if (name != null && !name.isEmpty()) {
                    chatName = name;
                    TextView tv = findViewById(R.id.chatHeaderName);
                    if (tv != null) tv.setText(name);
                }
                if (avatarUrl != null) {
                    chatAvatarUrl = avatarUrl;
                    ImageView iv = findViewById(R.id.chatHeaderAvatar);
                    if (iv != null) bindHeaderAvatar(iv, avatarUrl, chatName);
                }
            }
            @Override public void blockChanged(String id, boolean blocked) {
                if (id != null && id.equals(otherUserId)) showBlockBar(blocked);
            }
        };
    }

    // Перегляд фото з профілю: оверлей фото тимчасово переносимо на верхній шар вікна (над профілем)
    private ViewGroup photoHomeParent;
    private int photoHomeIndex;
    private ViewGroup.LayoutParams photoHomeLp;

    private void photoAboveEverything() {
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        ViewGroup parent = (ViewGroup) photoPreviewOverlay.getParent();
        if (parent == null || parent == decor) return;
        photoHomeParent = parent;
        photoHomeIndex = parent.indexOfChild(photoPreviewOverlay);
        photoHomeLp = photoPreviewOverlay.getLayoutParams();
        parent.removeView(photoPreviewOverlay);
        decor.addView(photoPreviewOverlay, new android.widget.FrameLayout.LayoutParams(-1, -1));
    }

    private ViewGroup videoHomeParent;
    private int videoHomeIndex;
    private ViewGroup.LayoutParams videoHomeLp;

    private void videoAboveEverything() {
        View ov = findViewById(R.id.videoOverlay);
        if (ov == null) return;
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        ViewGroup parent = (ViewGroup) ov.getParent();
        if (parent == null || parent == decor) return;
        videoHomeParent = parent;
        videoHomeIndex = parent.indexOfChild(ov);
        videoHomeLp = ov.getLayoutParams();
        parent.removeView(ov);
        decor.addView(ov, new android.widget.FrameLayout.LayoutParams(-1, -1));
    }

    private void videoBackHome(View ov) {
        if (videoHomeParent == null || ov == null) return;
        ViewGroup p = (ViewGroup) ov.getParent();
        if (p != null) p.removeView(ov);
        videoHomeParent.addView(ov, Math.min(videoHomeIndex, videoHomeParent.getChildCount()), videoHomeLp);
        videoHomeParent = null;
    }

    private void photoBackHome() {
        if (photoHomeParent == null) return;
        ViewGroup p = (ViewGroup) photoPreviewOverlay.getParent();
        if (p != null) p.removeView(photoPreviewOverlay);
        photoHomeParent.addView(photoPreviewOverlay, Math.min(photoHomeIndex, photoHomeParent.getChildCount()), photoHomeLp);
        photoHomeParent = null;
    }

    /** Старий профіль (оверлей у розмітці) — більше не відкривається, лишено для сумісності. */
    private void expandUserProfileLegacy(ImageView smallAvatar, String userId, String avatarUrl) {
        if (smallAvatar == null || userProfileOverlay.getVisibility() == View.VISIBLE) return;
        profileClosing = false;
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);

        // 1. Зберігаємо посилання на маленьку аватарку
        this.currentHiddenSmallAvatarView = smallAvatar;

        // Що вже знаємо — показуємо одразу (ім'я з шапки чи повідомлень), решта підтягнеться
        String known = knownName(userId);
        profileInfoName.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        profileInfoName.setText(known != null ? known : L.t("Завантаження…"));
        profileInfoEmail.setText("");
        profileInfoAbout.setText("");
        android.widget.LinearLayout panel0 = (android.widget.LinearLayout) profileInfoPanel;
        View oldLinks = panel0.findViewWithTag("profileLinks");
        if (oldLinks != null) panel0.removeView(oldLinks);

        // 2. Ставимо картинку: з маленької (миттєво) → велика; без фото — літера на акцентному тлі
        if (avatarUrl != null && !avatarUrl.isEmpty()) {
            Glide.with(this).load(com.linkup.linkupmobile.utils.Img.avatarLarge(avatarUrl))
                    .placeholder(smallAvatar.getDrawable())
                    .into(profileExpandedAvatar);
        } else {
            Glide.with(this).clear(profileExpandedAvatar);
            profileExpandedAvatar.setImageBitmap(letterAvatar(known));
        }

        // ЖОРСТКЕ СКИДАННЯ КООРДИНАТ
        profileExpandedAvatar.setTranslationX(0f);
        profileExpandedAvatar.setTranslationY(0f);
        profileExpandedAvatar.setScaleX(1f);
        profileExpandedAvatar.setScaleY(1f);

        // Робимо оверлей ВИДИМИМ, але повністю ПРОЗОРИМ для розрахунків
        userProfileOverlay.setAlpha(0f);
        userProfileOverlay.setVisibility(View.VISIBLE);

        // Чекаємо ідеального розрахунку розмірів від системи
        userProfileOverlay.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                userProfileOverlay.getViewTreeObserver().removeOnGlobalLayoutListener(this);

                int largeWidth = profileExpandedAvatar.getWidth();
                int largeHeight = profileExpandedAvatar.getHeight();

                if (largeWidth <= 0 || largeHeight <= 0) {
                    userProfileOverlay.setVisibility(View.GONE);
                    return;
                }

                // 3. Збираємо координати ЦЕНТРІВ картинок
                int[] smallLoc = new int[2];
                smallAvatar.getLocationInWindow(smallLoc);
                float smallCenterX = smallLoc[0] + smallAvatar.getWidth() / 2f;
                float smallCenterY = smallLoc[1] + smallAvatar.getHeight() / 2f;

                int[] largeLoc = new int[2];
                profileExpandedAvatar.getLocationInWindow(largeLoc);
                float largeCenterX = largeLoc[0] + largeWidth / 2f;
                float largeCenterY = largeLoc[1] + largeHeight / 2f;

                // 4. Ідеальна математика (відстань між центрами)
                profileAvatarOriginalScale = (float) smallAvatar.getWidth() / Math.max(1, largeWidth);
                profileAvatarOriginalX = smallCenterX - largeCenterX;
                profileAvatarOriginalY = smallCenterY - largeCenterY;

                // Задаємо стартові параметри великій аватарці
                profileExpandedAvatar.setTranslationX(profileAvatarOriginalX);
                profileExpandedAvatar.setTranslationY(profileAvatarOriginalY);
                profileExpandedAvatar.setScaleX(profileAvatarOriginalScale);
                profileExpandedAvatar.setScaleY(profileAvatarOriginalScale);

                // Панель інфи ховаємо вниз
                profileInfoPanel.setAlpha(0f);
                profileInfoPanel.setTranslationY(100f);

                // 🔥 ОСЬ ТУТ МАГІЯ ЗНИКНЕННЯ 🔥
                // Перед самим початком анімації робимо оригінал невидимим (INVISIBLE),
                // щоб він продовжував займати місце, але не малювався.
                if (currentHiddenSmallAvatarView != null) {
                    currentHiddenSmallAvatarView.setVisibility(View.INVISIBLE);
                }

                // 5. ЗАПУСК АНІМАЦІЇ
                userProfileOverlay.setAlpha(1f);
                // кругла аватарка плавно стає заокругленим квадратом
                if (profileShape == null && profileExpandedAvatar instanceof com.google.android.material.imageview.ShapeableImageView)
                    profileShape = ((com.google.android.material.imageview.ShapeableImageView) profileExpandedAvatar).getShapeAppearanceModel();
                if (profileShape == null) profileShape = new com.google.android.material.shape.ShapeAppearanceModel();
                float finalCorner = profileShape.getTopLeftCornerSize().getCornerSize(new android.graphics.RectF(0, 0, largeWidth, largeHeight));
                morphProfileCorners(largeWidth / 2f, finalCorner, 300);

                profileDimBackground.setAlpha(0f);
                profileDimBackground.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
                animateBackgroundBlur(true);

                profileExpandedAvatar.animate()
                        .translationX(0f)
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP)
                        .start();

                profileInfoPanel.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(100)
                        .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator())
                        .start();

                // 6. Йдемо в базу даних за інфою (код той самий...)
                if (userId != null) {
                    com.linkup.linkupmobile.data.repository.SettingsRepository.cachedProfile("get", r -> {
                        com.google.gson.JsonObject u = com.linkup.linkupmobile.data.api.EdgeClient.obj(r, "user");
                        if (u == null || userProfileOverlay.getVisibility() != View.VISIBLE) return;
                        bindProfileOverlay(u);
                    }, err -> profileInfoName.setText(L.t("Помилка завантаження")), "userId", userId);
                }
            }
        });
    }

    /** Профіль співрозмовника з Premium-оформленням: градієнт імені, емодзі, значок, акцент і посилання. */
    private void bindProfileOverlay(com.google.gson.JsonObject u) {
        String first = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "firstName");
        if (first == null) first = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "first_name");
        String last = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "lastName");
        if (last == null) last = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "last_name");
        String full = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
        com.linkup.linkupmobile.data.model.ProfileStyle st = com.linkup.linkupmobile.data.model.ProfileStyle.from(u.get("profile_style"));
        boolean premium = com.linkup.linkupmobile.data.api.EdgeClient.bool(u, "premium");
        com.linkup.linkupmobile.ui.custom.ProfileDecor.decorateName(profileInfoName, full.isEmpty() ? L.t("Користувач") : full, st, premium,
                com.linkup.linkupmobile.utils.LuFont.extrabold(), getColor(R.color.lu_text_primary));
        String email = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "email");
        String tag = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "link_tag");
        StringBuilder sub = new StringBuilder();
        if (tag != null && !tag.isEmpty()) sub.append("~").append(tag);
        if (email != null && !email.isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append(email);
        profileInfoEmail.setText(sub.length() > 0 ? sub : L.t("Пошта прихована"));
        int[] pal = com.linkup.linkupmobile.ui.custom.ProfileDecor.palette(st, com.linkup.linkupmobile.data.api.EdgeClient.str(u, "aura_color"));
        profileInfoEmail.setTextColor(pal[0]);
        String about = com.linkup.linkupmobile.data.api.EdgeClient.str(u, "aboutMe");
        profileInfoAbout.setText(about != null && !about.isEmpty() ? about : L.t("Немає інформації"));

        // Посилання — пігулки під "Про себе"
        android.widget.LinearLayout panel = (android.widget.LinearLayout) profileInfoPanel;
        View old = panel.findViewWithTag("profileLinks");
        if (old != null) panel.removeView(old);
        if (st != null && !st.links.isEmpty()) {
            android.widget.LinearLayout box = new android.widget.LinearLayout(this);
            box.setOrientation(android.widget.LinearLayout.VERTICAL);
            box.setTag("profileLinks");
            for (com.linkup.linkupmobile.data.model.ProfileStyle.Link l : st.links) {
                TextView t = new TextView(this);
                t.setText("🔗  " + l.title);
                t.setTextColor(pal[0]);
                t.setTextSize(14.5f);
                t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setCornerRadius(dpToPx(14));
                g.setColor((pal[0] & 0x00FFFFFF) | 0x1F000000);
                t.setBackground(g);
                t.setPadding((int) dpToPx(14), (int) dpToPx(10), (int) dpToPx(14), (int) dpToPx(10));
                t.setOnClickListener(v -> {
                    com.linkup.linkupmobile.utils.SafeLinks.open(this, l.url);
                });
                android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = (int) dpToPx(8);
                box.addView(t, lp);
            }
            android.widget.LinearLayout.LayoutParams bl = new android.widget.LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = (int) dpToPx(10);
            panel.addView(box, bl);
        }
    }

    private void closeUserProfile() {
        if (profileClosing || userProfileOverlay.getVisibility() != View.VISIBLE) return;
        profileClosing = true;
        if (profileShape != null && profileExpandedAvatar.getWidth() > 0) {
            float w = profileExpandedAvatar.getWidth();
            morphProfileCorners(profileShape.getTopLeftCornerSize().getCornerSize(new android.graphics.RectF(0, 0, w, w)), w / 2f, 250);
        }
        profileDimBackground.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        animateBackgroundBlur(false);

        profileInfoPanel.animate()
                .alpha(0f)
                .translationY(50f)
                .setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                .start();

        profileExpandedAvatar.animate()
                .translationX(profileAvatarOriginalX)
                .translationY(profileAvatarOriginalY)
                .scaleX(profileAvatarOriginalScale)
                .scaleY(profileAvatarOriginalScale)
                .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                .setInterpolator(new android.view.animation.DecelerateInterpolator())
                .withEndAction(() -> {
                    userProfileOverlay.setVisibility(View.GONE);

                    // 🔥 ОСЬ ТУТ МАГІЯ ПОЯВИ 🔥
                    // Як тільки анімація завершилася, повертаємо оригінал на місце.
                    if (currentHiddenSmallAvatarView != null) {
                        currentHiddenSmallAvatarView.setVisibility(View.VISIBLE);
                        currentHiddenSmallAvatarView = null; // Очищаємо посилання
                    }

                    profileClosing = false;
                    if (profileShape != null && profileExpandedAvatar instanceof com.google.android.material.imageview.ShapeableImageView)
                        ((com.google.android.material.imageview.ShapeableImageView) profileExpandedAvatar).setShapeAppearanceModel(profileShape);
                    profileInfoPanel.setTranslationY(0f);
                    // Контрольний постріл: скидаємо координати
                    profileExpandedAvatar.setTranslationX(0f);
                    profileExpandedAvatar.setTranslationY(0f);
                    profileExpandedAvatar.setScaleX(1f);
                    profileExpandedAvatar.setScaleY(1f);
                })
                .start();
    }

    private boolean profileClosing;
    private com.google.android.material.shape.ShapeAppearanceModel profileShape;

    /** Кути великої аватарки: від кола (половина ширини) до заокругленого квадрата й назад. */
    private void morphProfileCorners(float from, float to, long ms) {
        if (!(profileExpandedAvatar instanceof com.google.android.material.imageview.ShapeableImageView) || profileShape == null) return;
        com.google.android.material.imageview.ShapeableImageView iv = (com.google.android.material.imageview.ShapeableImageView) profileExpandedAvatar;
        ValueAnimator va = ValueAnimator.ofFloat(from, to);
        va.setDuration(ms);
        va.setInterpolator(new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f));
        va.addUpdateListener(an -> iv.setShapeAppearanceModel(profileShape.toBuilder().setAllCornerSizes((float) an.getAnimatedValue()).build()));
        va.start();
    }

    /** Ім'я, яке вже є на екрані: співрозмовник у шапці або автор повідомлення. */
    private String knownName(String userId) {
        if (userId == null) return null;
        if (userId.equals(otherUserId) && chatName != null && !chatName.trim().isEmpty() && !"group".equals(chatType) && !"channel".equals(chatType)) return chatName;
        for (int i = messageList.size() - 1; i >= 0; i--) {
            Message m = messageList.get(i);
            if (userId.equals(m.getSenderId()) && m.getSenderName() != null && !m.getSenderName().trim().isEmpty() && !L.t("Я").equals(m.getSenderName()))
                return m.getSenderName();
        }
        return null;
    }

    /** Аватар-заглушка: перша літера імені на акцентному градієнті. */
    private android.graphics.Bitmap letterAvatar(String name) {
        int s = 480;
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(s, s, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, s, s, com.linkup.linkupmobile.utils.LuTheme.accent(this),
                com.linkup.linkupmobile.utils.LuTheme.accentEnd(this), android.graphics.Shader.TileMode.CLAMP));
        c.drawRect(0, 0, s, s, p);
        String n = name != null ? name.trim() : "";
        String letter = n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase();
        android.graphics.Paint t = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        t.setColor(android.graphics.Color.WHITE);
        t.setTextSize(s * 0.42f);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        t.setTextAlign(android.graphics.Paint.Align.CENTER);
        android.graphics.Paint.FontMetrics fm = t.getFontMetrics();
        c.drawText(letter, s / 2f, s / 2f - (fm.ascent + fm.descent) / 2f, t);
        return b;
    }

    // ═════════════ Жести (як у Telegram) ═════════════
    // Свайп вправо — назад (чат їде за пальцем, під ним головний екран); у фото — тягни вгору/вниз, щоб закрити
    // (щипок — зум, його робить PhotoView); у профілі співрозмовника — тягни вниз, щоб закрити.

    private static final int G_NONE = 0, G_BACK = 1, G_PHOTO = 2, G_PROFILE = 3;
    private int gCandidate, gMode, gSlop = -1;
    private float gDownX, gDownY;
    private android.view.VelocityTracker gVel;
    private View[] gScene;

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (gesture(e)) return true;
        return super.dispatchTouchEvent(e);
    }

    private boolean gesture(android.view.MotionEvent e) {
        if (gSlop < 0) gSlop = android.view.ViewConfiguration.get(this).getScaledTouchSlop();
        int act = e.getActionMasked();
        if (act == android.view.MotionEvent.ACTION_DOWN) {
            gMode = G_NONE;
            gDownX = e.getRawX();
            gDownY = e.getRawY();
            gCandidate = pickGesture(e);
            if (gVel != null) { gVel.recycle(); gVel = null; }
            if (gCandidate != G_NONE) gVel = android.view.VelocityTracker.obtain();
        }
        if (gCandidate == G_NONE && gMode == G_NONE) return false;
        if (gVel != null) gVel.addMovement(e);
        float dx = e.getRawX() - gDownX, dy = e.getRawY() - gDownY;
        switch (act) {
            case android.view.MotionEvent.ACTION_POINTER_DOWN:
                if (gMode == G_NONE) gCandidate = G_NONE; // другий палець — це щипок, не наш жест
                return gMode != G_NONE;
            case android.view.MotionEvent.ACTION_MOVE: {
                if (gMode == G_NONE) {
                    if (e.getPointerCount() > 1) return false;
                    boolean start;
                    if (gCandidate == G_BACK) {
                        start = dx > gSlop * 2 && dx > Math.abs(dy) * 1.8f && canSwipeBack();
                        if (!start && (Math.abs(dy) > gSlop * 2 || dx < -gSlop)) gCandidate = G_NONE; // прокрутка чи свайп-відповідь
                    } else if (gCandidate == G_PHOTO) {
                        start = Math.abs(dy) > gSlop * 1.5f && Math.abs(dy) > Math.abs(dx) * 1.4f
                                && (imgPreviewFull == null || imgPreviewFull.getScale() <= 1.02f);
                    } else {
                        start = Math.abs(dy) > gSlop * 1.5f && Math.abs(dy) > Math.abs(dx) * 1.2f;
                    }
                    if (!start) return false;
                    gMode = gCandidate;
                    android.view.MotionEvent c = android.view.MotionEvent.obtain(e);
                    c.setAction(android.view.MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(c); // кнопки й списки під пальцем відпускають дотик
                    c.recycle();
                    onGestureStart();
                }
                onGestureMove(dx, dy);
                return true;
            }
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL: {
                if (gMode == G_NONE) { gCandidate = G_NONE; return false; }
                float vx = 0f, vy = 0f;
                if (gVel != null) {
                    gVel.computeCurrentVelocity(1000);
                    vx = gVel.getXVelocity();
                    vy = gVel.getYVelocity();
                }
                int mode = gMode;
                gMode = G_NONE;
                gCandidate = G_NONE;
                onGestureEnd(mode, dx, dy, vx, vy, act == android.view.MotionEvent.ACTION_CANCEL);
                return true;
            }
        }
        return gMode != G_NONE;
    }

    private int pickGesture(android.view.MotionEvent e) {
        if (userProfileOverlay != null && userProfileOverlay.getVisibility() == View.VISIBLE) return profileClosing ? G_NONE : G_PROFILE;
        if (photoPreviewOverlay != null && photoPreviewOverlay.getVisibility() == View.VISIBLE) return G_PHOTO;
        if (!canSwipeBack()) return G_NONE;
        if (blocksHorizontal(getWindow().getDecorView(), (int) e.getRawX(), (int) e.getRawY())) return G_NONE;
        return G_BACK;
    }

    /** Свайп назад можливий, лише коли поверх чату нічого не відкрито. */
    private boolean canSwipeBack() {
        if (transitionRunning || isFinishing()) return false;
        if (AttachSheet.isOpen()) return false;
        if (messageMenu != null && messageMenu.isOpen()) return false;
        View vo = findViewById(R.id.videoOverlay);
        if (vo != null && vo.getVisibility() == View.VISIBLE) return false;
        if (messageContextMenuOverlay != null && messageContextMenuOverlay.getVisibility() == View.VISIBLE) return false;
        if (attachmentDimBackground != null && attachmentDimBackground.getVisibility() == View.VISIBLE) return false;
        if (bottomSheetBehavior != null && bottomSheetBehavior.getState() == com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED) return false;
        View[] sc = DepthTransition.scene(this);
        if (sc == null) return false;
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        for (int i = 0; i < decor.getChildCount(); i++) {
            View v = decor.getChildAt(i);
            if (v == sc[0] || v == sc[1] || v == sc[2]) continue;
            if (v.getVisibility() == View.VISIBLE && v.isClickable()) return false; // пересилання, меню тощо
        }
        return true;
    }

    /** Під пальцем щось, що саме тягнеться вбік (хвиля голосового, повзунок, горизонтальний список). */
    private boolean blocksHorizontal(View v, int x, int y) {
        if (v.getVisibility() != View.VISIBLE) return false;
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        if (x < l[0] || y < l[1] || x >= l[0] + v.getWidth() || y >= l[1] + v.getHeight()) return false;
        if (v instanceof com.linkup.linkupmobile.ui.custom.WaveformView || v instanceof android.widget.SeekBar
                || v instanceof android.widget.HorizontalScrollView) return true;
        if (v instanceof RecyclerView && v != messagesRecyclerView) {
            RecyclerView.LayoutManager lm = ((RecyclerView) v).getLayoutManager();
            if (lm != null && lm.canScrollHorizontally()) return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) if (blocksHorizontal(g.getChildAt(i), x, y)) return true;
        }
        return false;
    }

    private void onGestureStart() {
        if (gMode == G_BACK) {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && inputMessage != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
            gScene = DepthTransition.scene(this);
            if (gScene != null) {
                gScene[2].animate().cancel();
                gScene[2].setElevation(com.linkup.linkupmobile.utils.Perf.isVeryLow(this) ? 0f : dpToPx(18));
            }
        }
    }

    /** p — наскільки чат відсунуто (0..1): чат за пальцем, головний виїжджає з-під нього й світлішає. */
    private void applyBack(float x) {
        if (gScene == null) return;
        float W = Math.max(1, getWindow().getDecorView().getWidth());
        float p = Math.max(0f, Math.min(1f, x / W));
        gScene[2].setTranslationX(x);
        gScene[0].setTranslationX(-W * 0.22f * (1f - p));
        gScene[1].setAlpha(0.35f * (1f - p));
    }

    private void onGestureMove(float dx, float dy) {
        float H = Math.max(1, getWindow().getDecorView().getHeight());
        if (gMode == G_BACK) {
            applyBack(Math.max(0f, dx));
        } else if (gMode == G_PHOTO) {
            float f = Math.min(1f, Math.abs(dy) / (H * 0.45f));
            imgPreviewFull.setTranslationY(dy);
            imgPreviewFull.setTranslationX(dx * 0.35f);
            float s = 1f - Math.min(0.22f, Math.abs(dy) / H * 0.5f);
            imgPreviewFull.setScaleX(s);
            imgPreviewFull.setScaleY(s);
            photoPreviewOverlay.getBackground().setAlpha(Math.round(240 * (1f - f)));
            btnClosePreview.setAlpha(1f - f);
            if (btnSendFromPreview != null && btnSendFromPreview.getVisibility() == View.VISIBLE) btnSendFromPreview.setAlpha(1f - f);
        } else if (gMode == G_PROFILE) {
            float ty = dy > 0 ? dy : dy * 0.35f;
            profileExpandedAvatar.setTranslationY(ty);
            profileInfoPanel.setTranslationY(ty);
            profileDimBackground.setAlpha(1f - Math.min(1f, Math.abs(ty) / (H * 0.5f)));
        }
    }

    private void onGestureEnd(int mode, float dx, float dy, float vx, float vy, boolean cancel) {
        float d = getResources().getDisplayMetrics().density;
        android.view.animation.Interpolator decel = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        android.view.animation.Interpolator spring = com.linkup.linkupmobile.utils.Motion.POP;
        if (mode == G_BACK) {
            if (gScene == null) return;
            float W = getWindow().getDecorView().getWidth();
            float x = Math.max(0f, dx);
            boolean go = !cancel && (x > W * 0.33f || vx > 900 * d) && vx > -250 * d;
            ValueAnimator va = ValueAnimator.ofFloat(x, go ? W : 0f);
            va.setDuration(go ? Math.round(80 + 220 * (1f - x / Math.max(1f, W))) : 320);
            va.setInterpolator(go ? decel : spring);
            va.addUpdateListener(an -> applyBack((float) an.getAnimatedValue()));
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(android.animation.Animator an) {
                    if (go) {
                        if (chatId != null && !messageList.isEmpty()) ChatRepository.memoPut(chatId, new ArrayList<>(messageList));
                        DepthTransition.clear();
                        finish();
                        //noinspection deprecation
                        overridePendingTransition(0, 0);
                    } else if (gScene != null) {
                        gScene[2].setElevation(0f);
                        gScene[0].setTranslationX(0f);
                    }
                }
            });
            va.start();
        } else if (mode == G_PHOTO) {
            if (!cancel && (Math.abs(dy) > 110 * d || Math.abs(vy) > 1100 * d)) {
                closePhotoPreview();
            } else {
                imgPreviewFull.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(spring).start();
                ObjectAnimator.ofInt(photoPreviewOverlay.getBackground(), "alpha", photoPreviewOverlay.getBackground().getAlpha(), 240).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
                btnClosePreview.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
                if (btnSendFromPreview != null && btnSendFromPreview.getVisibility() == View.VISIBLE) btnSendFromPreview.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
            }
        } else if (mode == G_PROFILE) {
            float ty = profileInfoPanel.getTranslationY();
            if (!cancel && (Math.abs(ty) > 100 * d || Math.abs(vy) > 1100 * d)) {
                closeUserProfile();
            } else {
                profileExpandedAvatar.animate().translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(spring).start();
                profileInfoPanel.animate().translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(spring).start();
                profileDimBackground.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
            }
        }
    }

    // ═════════════ Нова шторка вкладень (галерея + камера) ═════════════

    private final androidx.activity.result.ActivityResultLauncher<String[]> galleryAccess =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
                    res -> AttachSheet.reload());

    private final androidx.activity.result.ActivityResultLauncher<String> cameraAccess =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), ok -> {
                if (ok) openCameraScreen();
                else Toast.makeText(this, L.t("Без доступу до камери фото не зробити"), Toast.LENGTH_SHORT).show();
            });

    // ═════════════ Вкладення: відео, аудіо, файли ═════════════

    private final androidx.activity.result.ActivityResultLauncher<String> audioAccess =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), ok -> AttachSheet.reload());

    private String pickKind = "FILE";
    private final androidx.activity.result.ActivityResultLauncher<String[]> filePicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris == null || uris.isEmpty()) return;
                final String kind = pickKind;
                int n = Math.min(uris.size(), 10);
                if (uris.size() > 10) Toast.makeText(this, L.t("Можна вибрати до 10"), Toast.LENGTH_SHORT).show();
                for (int i = 0; i < n; i++) {
                    final Uri u = uris.get(i);
                    messagesRecyclerView.postDelayed(() -> { if (!isFinishing()) sendAttachment(u, kind); }, i * 150L);
                }
            });

    private static final long MAX_UPLOAD = 100L * 1024 * 1024;
    private static final java.util.concurrent.ExecutorService UPLOAD_IO = java.util.concurrent.Executors.newSingleThreadExecutor();

    /**
     * Фото — як і раніше (стиснення); відео, аудіо чи файл — одразу картка в чаті, у фоні читання,
     * завантаження й надсилання у форматі десктопа (VIDEO:/AUDIO:/FILE:url|назва).
     */
    private void sendAttachment(Uri uri, String kind) { sendAttachment(uri, kind, null, null, false); }

    /** @return тимчасове повідомлення в чаті (або null, якщо не надсилаємо) */
    private Message sendAttachment(Uri uri, String kind, String caption, String album, boolean fly) {
        if ("IMAGE".equals(kind)) return sendPhotoMessage(uri, caption, album, takeReplyId(), fly);
        String name = null;
        long size = -1;
        try (android.database.Cursor c = getContentResolver().query(uri,
                new String[]{android.provider.OpenableColumns.DISPLAY_NAME, android.provider.OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                if (!c.isNull(0)) name = c.getString(0);
                if (!c.isNull(1)) size = c.getLong(1);
            }
        } catch (Exception ignored) { }
        String mime = getContentResolver().getType(uri);
        if (mime == null) mime = "VIDEO".equals(kind) ? "video/mp4" : "AUDIO".equals(kind) ? "audio/mpeg" : "application/octet-stream";
        if (name == null || name.trim().isEmpty()) {
            String ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
            name = ("VIDEO".equals(kind) ? "video" : "AUDIO".equals(kind) ? "audio" : "file") + "_" + System.currentTimeMillis() + (ext != null ? "." + ext : "");
        }
        name = name.replace('|', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        if (size > MAX_UPLOAD) {
            Toast.makeText(this, L.t("Файл завеликий — до 100 МБ"), Toast.LENGTH_LONG).show();
            return null;
        }
        final String fName = name, fMime = mime, replyId = takeReplyId();
        final long fSize = size;
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        final boolean rawImg = "RAWIMG".equals(kind);
        final boolean video = "VIDEO".equals(kind);
        final String extras = rawImg || video ? com.linkup.linkupmobile.data.api.MediaInfo.extras(caption, album) : "";
        final String cap = rawImg || video ? caption : null;
        Message temp = rawImg
                ? new Message(tempId(), currentUserId, cap, time, L.t("Я"), null, uri.toString())
                : new Message(tempId(), currentUserId, cap, time, L.t("Я"), null);
        if (rawImg) temp.setRaw("IMAGE:" + uri + "|" + fName + extras);
        else if (video) temp.setRaw("VIDEO:" + uri + "|" + fName + extras); // обкладинка — кадр із самого файлу
        else temp.setRaw("FILE:" + uri + "|" + fName);
        temp.setChatId(chatId);
        final MediaSlot slot = mediaSlot(temp, replyId);
        if (messageAdapter != null) {
            if (fly) messageAdapter.setFlying(temp, true);
            messageList.add(temp);
            messageAdapter.notifyItemInserted(messageList.size() - 1);
            stickBottom = true;
            if (!fly) messagesRecyclerView.smoothScrollToPosition(messageList.size() - 1);
        }
        java.util.function.Consumer<String> fail = slot::fail;
        UPLOAD_IO.execute(() -> {
            byte[] bytes = null;
            String err = null;
            try (java.io.InputStream in = getContentResolver().openInputStream(uri)) {
                if (in == null) throw new java.io.IOException("no stream");
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(fSize > 0 ? (int) fSize : 64 * 1024);
                byte[] buf = new byte[64 * 1024];
                long total = 0;
                int r;
                while ((r = in.read(buf)) > 0) {
                    total += r;
                    if (total > MAX_UPLOAD) throw new java.io.IOException("too big");
                    bo.write(buf, 0, r);
                }
                bytes = bo.toByteArray();
            } catch (Throwable e) {
                err = "too big".equals(e.getMessage()) ? L.t("Файл завеликий — до 100 МБ") : L.t("Не вдалося прочитати файл");
            }
            if (bytes != null && rawImg && bytes.length > RAW_IMAGE_LIMIT) {
                if ("image/gif".equals(fMime)) {
                    bytes = com.linkup.linkupmobile.utils.GifShrink.fit(getApplicationContext(), bytes, 720, RAW_IMAGE_LIMIT);
                    if (bytes == null) err = L.t("GIF завеликий: не вдалося стиснути до 10 МБ. Спробуйте коротший");
                } else { // велика статична картинка — звичайним шляхом, зі стисненням (місце в черзі те саме)
                    runOnUiThread(() -> chatRepository.uploadImage(ChatActivity.this, uri,
                            new com.linkup.linkupmobile.data.api.CloudinaryUploader.UploadCallback() {
                                @Override public void onSuccess(@NonNull String url) {
                                    slot.ready(com.linkup.linkupmobile.data.api.ContentFormat.image(url, "photo.jpg") + extras);
                                }
                                @Override public void onError(@NonNull String message) { slot.fail(L.t("Помилка: ") + message); }
                            }));
                    return;
                }
            }
            final byte[] data = bytes;
            final String error = err;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (data == null) { fail.accept(error); return; }
                // великий файл — сповіщення з прогресом (видно, навіть якщо вийти з чату)
                final com.linkup.linkupmobile.service.UploadNotif un = data.length >= com.linkup.linkupmobile.service.UploadNotif.MIN_BYTES
                        ? new com.linkup.linkupmobile.service.UploadNotif(ChatActivity.this, fName) : null;
                com.linkup.linkupmobile.data.api.CloudinaryUploader.upload(data, fName, fMime,
                        com.linkup.linkupmobile.data.api.CloudinaryUploader.FOLDER_CHAT, "VIDEO".equals(kind),
                        un != null ? un::progress : null,
                        new com.linkup.linkupmobile.data.api.CloudinaryUploader.UploadCallback() {
                            @Override public void onSuccess(@NonNull String url) {
                                if (un != null) un.done();
                                String content = rawImg ? com.linkup.linkupmobile.data.api.ContentFormat.image(url, fName) + extras
                                        : kind + ":" + url + "|" + fName + extras;
                                slot.ready(content);
                            }
                            @Override public void onError(@NonNull String message) {
                                if (un != null) un.failed(message);
                                fail.accept(L.t("Не вдалося надіслати файл: ") + message);
                            }
                        });
            });
        });
        return temp;
    }

    // ═════════════ Черга медіа: вантажимо паралельно, на сервер — по порядку ═════════════

    /** Тимчасові медіа, які ще вантажаться чи стоять у черзі (переживають перезавантаження списку). */
    private final java.util.Set<String> pendingTemps = new java.util.HashSet<>();
    private final java.util.ArrayDeque<MediaSlot> mediaQueue = new java.util.ArrayDeque<>();
    private boolean mediaSending;
    private int tempSeq;

    private String tempId() { return "temp_" + System.currentTimeMillis() + "_" + (++tempSeq); }

    /** Місце в черзі: альбом приходить співрозмовнику в тому порядку, у якому фото вибрали. */
    private final class MediaSlot {
        final Message temp;
        final String replyId;
        String content, error;
        boolean failed;

        MediaSlot(Message temp, String replyId) {
            this.temp = temp;
            this.replyId = replyId;
        }

        void ready(String c) { content = c; pumpMedia(); }

        void fail(String msg) { failed = true; error = msg; pumpMedia(); }
    }

    private MediaSlot mediaSlot(Message temp, String replyId) {
        MediaSlot s = new MediaSlot(temp, replyId);
        pendingTemps.add(temp.getId());
        mediaQueue.add(s);
        return s;
    }

    private void pumpMedia() {
        if (mediaSending || isFinishing() || isDestroyed()) return;
        while (!mediaQueue.isEmpty()) {
            MediaSlot s = mediaQueue.peek();
            if (s.failed) { mediaQueue.poll(); dropTemp(s.temp, s.error); continue; }
            if (s.content == null) return; // чекаємо, поки довантажиться саме це — наступні почекають
            mediaQueue.poll();
            mediaSending = true;
            chatRepository.createChatAndSendMessage(chatId, currentUserId, otherUserId, s.content, null, s.replyId,
                    new ChatRepository.SendMessageCallback() {
                        @Override public void onSuccess() {
                            mediaSending = false;
                            pendingTemps.remove(s.temp.getId());
                            if (isFinishing() || isDestroyed()) return;
                            loadMessagesFromDatabase(true);
                            pumpMedia();
                        }
                        @Override public void onError(String message) {
                            mediaSending = false;
                            dropTemp(s.temp, L.t("Не вдалося надіслати файл: ") + message);
                            pumpMedia();
                        }
                    });
            return;
        }
    }

    private void dropTemp(Message temp, String msg) {
        pendingTemps.remove(temp.getId());
        if (messageAdapter != null) messageAdapter.setFlying(temp, false);
        int p = messageList.indexOf(temp);
        if (p >= 0 && messageAdapter != null) {
            messageList.remove(p);
            messageAdapter.notifyItemRemoved(p);
        }
        if (msg != null && !isFinishing()) Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    /**
     * Вибране у шторці: кілька фото/відео — один альбом, підпис — до першого медіа.
     * Мініатюри злітають зі шторки й сідають на свої місця в бульбашці.
     */
    private void sendPicks(List<AttachSheet.Pick> items, String caption) {
        int media = 0;
        for (AttachSheet.Pick p : items) if ("IMAGE".equals(p.kind) || "VIDEO".equals(p.kind)) media++;
        String album = media >= 2 ? Long.toString(System.currentTimeMillis(), 36) + Integer.toString(new java.util.Random().nextInt(46656), 36) : null;
        String cap = caption != null && !caption.trim().isEmpty() ? caption.trim() : null;
        List<Message> temps = new ArrayList<>();
        List<AttachSheet.Pick> flown = new ArrayList<>();
        for (AttachSheet.Pick it : items) {
            boolean m = "IMAGE".equals(it.kind) || "VIDEO".equals(it.kind);
            String k = it.kind;
            if ("IMAGE".equals(k)) {
                String mt = null;
                try { mt = getContentResolver().getType(it.uri); } catch (Exception ignored) { }
                if ("image/gif".equals(mt)) k = "RAWIMG"; // GIF з галереї — анімованим
            }
            String c = m ? cap : null;
            if (c != null) cap = null; // підпис — лише один, до першого
            boolean fly = m && messageAdapter != null;
            Message t = sendAttachment(it.uri, k, c, m ? album : null, fly);
            if (t != null && fly) { temps.add(t); flown.add(it); }
        }
        flyMedia(temps, flown);
    }

    /** Мініатюри летять зі шторки на свої місця (плитки альбому чи картка фото). */
    private void flyMedia(List<Message> temps, List<AttachSheet.Pick> picks) {
        if (temps.isEmpty() || messageAdapter == null || messagesRecyclerView == null) return;
        flightActive = true;
        messagesRecyclerView.removeCallbacks(flightGuard);
        messagesRecyclerView.postDelayed(flightGuard, 2200);
        messagesRecyclerView.stopScroll();
        stickBottom = true;
        autoScrolling = false;
        messagesRecyclerView.scrollToPosition(messageList.size() - 1);
        final int[] left = {temps.size()};
        Runnable oneLanded = () -> {
            if (--left[0] > 0) return;
            flightActive = false;
            keepBottom();
        };
        androidx.core.view.OneShotPreDrawListener.add(messagesRecyclerView, () -> {
            for (int i = 0; i < temps.size(); i++) {
                final Message t = temps.get(i);
                final AttachSheet.Pick p = picks.get(i);
                View target = flightTarget(t);
                MediaFlight.fly(this, p.thumb, p.from, target, i * 45L, () -> {
                    messageAdapter.setFlying(t, false);
                    View now = flightTarget(t); // за час польоту рядок могли перемалювати
                    if (now != null) MediaFlight.settle(now);
                    else {
                        int pos = messageList.indexOf(t);
                        if (pos >= 0) messageAdapter.notifyItemChanged(pos);
                    }
                    oneLanded.run();
                });
            }
        });
    }

    /** Куди сідає мініатюра: плитка альбому з цим повідомленням або картка фото. */
    private View flightTarget(Message t) {
        int pos = messageList.indexOf(t);
        if (pos < 0) return null;
        int host = pos;
        while (host > 0 && messageAdapter.albumTail(host)) host--;
        RecyclerView.ViewHolder vh = messagesRecyclerView.findViewHolderForAdapterPosition(host);
        if (vh == null) return null;
        View tile = vh.itemView.findViewWithTag("alb:" + t.getId());
        if (tile != null) return tile;
        View card = vh.itemView.findViewById(R.id.cardMessagePhoto);
        return card != null && card.getVisibility() == View.VISIBLE ? card : null;
    }

    private void openAttachSheet() {
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && inputMessage != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        View attach = findViewById(R.id.btnAttach);
        if (attach != null) attach.animate().rotation(AttachSheet.isOpen() ? 0f : 45f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        AttachSheet.toggle(this, new AttachSheet.Host() {
            @Override public void send(@NonNull List<AttachSheet.Pick> items) { send(items, null); }
            @Override public void send(@NonNull List<AttachSheet.Pick> items, String caption) {
                if (attach != null) attach.animate().rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
                sendPicks(items, caption);
            }
            @Override public void pickFiles(@NonNull String[] mimes, @NonNull String kind) {
                pickKind = kind;
                AttachSheet.dismiss();
                if (attach != null) attach.animate().rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
                try { filePicker.launch(mimes); }
                catch (Exception e) { Toast.makeText(ChatActivity.this, L.t("Не вдалося відкрити файли"), Toast.LENGTH_SHORT).show(); }
            }
            @Override public void requestAudioAccess() {
                audioAccess.launch(Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_AUDIO" : Manifest.permission.READ_EXTERNAL_STORAGE);
            }
            @Override public void openCamera() {
                if (ContextCompat.checkSelfPermission(ChatActivity.this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) openCameraScreen();
                else cameraAccess.launch(Manifest.permission.CAMERA);
            }
            @Override public boolean canCapsule() {
                return !"secret".equals(chatType) && !"channel".equals(chatType);
            }
            @Override public void openCapsule() {
                AttachSheet.dismiss();
                if (attach != null) attach.animate().rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
                CapsuleSheet.show(ChatActivity.this, (text, iso) -> chatRepository.sendCapsule(chatId, text, iso, new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() {
                        Toast.makeText(ChatActivity.this, L.t("Капсулу запечатано 💌"), Toast.LENGTH_SHORT).show();
                        loadMessagesFromDatabase(true);
                    }
                    @Override public void onError(String message) {
                        Toast.makeText(ChatActivity.this, L.t("Не вдалося запечатати капсулу"), Toast.LENGTH_SHORT).show();
                    }
                }));
            }
            @Override public void requestGalleryAccess() {
                if (Build.VERSION.SDK_INT >= 34) galleryAccess.launch(new String[]{Manifest.permission.READ_MEDIA_IMAGES, "android.permission.READ_MEDIA_VIDEO", Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED});
                else if (Build.VERSION.SDK_INT >= 33) galleryAccess.launch(new String[]{Manifest.permission.READ_MEDIA_IMAGES, "android.permission.READ_MEDIA_VIDEO"});
                else galleryAccess.launch(new String[]{Manifest.permission.READ_EXTERNAL_STORAGE});
            }
        });
        // скріпка повертається, коли шторку закрили будь-як (змах, тап поза нею, "назад")
        if (attach != null) attach.postDelayed(new Runnable() {
            @Override public void run() {
                if (isFinishing()) return;
                if (AttachSheet.isOpen()) attach.postDelayed(this, 250);
                else attach.animate().rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
            }
        }, 400);
    }

    /** Перезавантажити повідомлення (напр., щойно відкрилась капсула часу). */
    public void refreshMessages() {
        if (!isFinishing() && !isDestroyed()) loadMessagesFromDatabase(true);
    }

    private void openCameraScreen() {
        AttachSheet.dismiss();
        cameraLauncher.launch(new Intent(this, CameraActivity.class));
    }

    // ═════════════ Блокування ═════════════

    private LinearLayout blockBar;

    /** Я заблокував співрозмовника: замість поля вводу — смужка «Розблокувати». */
    private void checkBlocked() {
        if (otherUserId == null || !(chatType == null || "private".equals(chatType))) return;
        chatRepository.isBlocked(otherUserId, (mine, theirs) -> {
            if (isFinishing()) return;
            inboxClosed = ChatRepository.inboxClosed(otherUserId);
            if (inboxClosed) { // адміністратору не пишуть і не дзвонять
                findViewById(R.id.btnVoiceCall).setVisibility(View.GONE);
                findViewById(R.id.btnVideoCall).setVisibility(View.GONE);
            }
            showBlockBar(mine);
        });
    }

    private boolean inboxClosed;

    private void showBlockBar(boolean blocked) {
        LinearLayout input = findViewById(R.id.chatInputContainer);
        if (input == null) return;
        boolean show = blocked || inboxClosed;
        if (blockBar != null && (!show || !Boolean.valueOf(blocked).equals(blockBar.getTag()))) { input.removeView(blockBar); blockBar = null; }
        for (int i = 0; i < input.getChildCount(); i++) {
            View c = input.getChildAt(i);
            if (c != blockBar) c.setVisibility(show ? View.GONE : View.VISIBLE);
        }
        if (!show || blockBar != null) return;
        if (!blocked) { showClosedBar(input); return; }
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(android.view.Gravity.CENTER_VERTICAL);
        bar.setPadding((int) dpToPx(18), 0, (int) dpToPx(8), 0);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dpToPx(26));
        g.setColor(getColor(R.color.lu_card));
        g.setStroke(Math.max(1, (int) dpToPx(1)), getColor(R.color.lu_card_edge));
        bar.setBackground(g);
        bar.setElevation(dpToPx(6));
        TextView t = new TextView(this);
        t.setText(L.t("Ви заблокували цього користувача"));
        t.setTextSize(14);
        t.setTextColor(getColor(R.color.lu_text_secondary));
        bar.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView un = new TextView(this);
        un.setText(L.t("Розблокувати"));
        un.setTextSize(14);
        un.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
        un.setTextColor(com.linkup.linkupmobile.utils.LuTheme.accent(this));
        un.setPadding((int) dpToPx(12), (int) dpToPx(10), (int) dpToPx(12), (int) dpToPx(10));
        un.setOnClickListener(v -> chatRepository.unblockUser(otherUserId, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(ChatActivity.this, L.t("Користувача розблоковано"), Toast.LENGTH_SHORT).show();
                showBlockBar(false);
            }
            @Override public void onError(String message) {
                Toast.makeText(ChatActivity.this, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
            }
        }));
        bar.addView(un);
        bar.setTag(Boolean.TRUE);
        input.addView(bar, new LinearLayout.LayoutParams(0, (int) dpToPx(52), 1f));
        blockBar = bar;
    }

    /** Співрозмовник — адміністратор LinkUp: замість поля вводу — тиха смужка «писати не можна». */
    private void showClosedBar(LinearLayout input) {
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(android.view.Gravity.CENTER);
        bar.setPadding((int) dpToPx(18), 0, (int) dpToPx(18), 0);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dpToPx(26));
        g.setColor(getColor(R.color.lu_card));
        g.setStroke(Math.max(1, (int) dpToPx(1)), getColor(R.color.lu_card_edge));
        bar.setBackground(g);
        bar.setElevation(dpToPx(6));
        ImageView ic = new ImageView(this);
        ic.setImageResource(R.drawable.lu_ic_lock);
        ic.setColorFilter(getColor(R.color.lu_text_secondary));
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams((int) dpToPx(16), (int) dpToPx(16));
        il.setMarginEnd((int) dpToPx(8));
        bar.addView(ic, il);
        TextView t = new TextView(this);
        t.setText(L.t("Адміністратору LinkUp писати не можна"));
        t.setTextSize(14);
        t.setTextColor(getColor(R.color.lu_text_secondary));
        bar.addView(t, new LinearLayout.LayoutParams(-2, -2));
        bar.setTag(Boolean.FALSE);
        input.addView(bar, new LinearLayout.LayoutParams(0, (int) dpToPx(52), 1f));
        blockBar = bar;
    }

    // ═════════════ Фото для групи (з профілю групи) ═════════════

    private java.util.function.Consumer<Uri> pickedImage;
    private final androidx.activity.result.ActivityResultLauncher<androidx.activity.result.PickVisualMediaRequest> imagePicker =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(), uri -> {
                java.util.function.Consumer<Uri> cb = pickedImage;
                pickedImage = null;
                if (cb != null) cb.accept(uri);
            });

    private void launchCameraPermissionRequest() {
        requestPermissionsLauncher.launch(new String[]{android.Manifest.permission.CAMERA});
    }

    /**
     * Відправка: поле вводу "перетікає" в бульбашку (SendMorph), а попередні повідомлення плавно
     * підіймаються, звільняючи місце. Справжня бульбашка прихована, поки йде анімація.
     */
    private void animateMessageFlight(String text) {
        String currentTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        Message tempMessage = new Message("temp_" + System.currentTimeMillis(), currentUserId, text, currentTime, L.t("Я"), null, null);
        tempMessage.setReplyToId(flightReplyId); // цитата з'являється одразу, ще до відповіді сервера
        flightReplyId = null;
        if (messageAdapter == null) return;

        // Звідки "витікає" бульбашка: область тексту в полі вводу (координати вікна)
        int[] il = new int[2];
        inputMessage.getLocationInWindow(il);
        final android.graphics.RectF start = new android.graphics.RectF(il[0], il[1],
                il[0] + inputMessage.getWidth(), il[1] + inputMessage.getHeight());
        final float startTextX = il[0] + inputMessage.getTotalPaddingLeft();
        final float startTextY = il[1] + inputMessage.getTotalPaddingTop();
        final float startTextSize = inputMessage.getTextSize();
        final int startTextColor = inputMessage.getCurrentTextColor();
        final int startFill = getColor(R.color.lu_g_fa);
        SendMorph.squish(findViewById(R.id.inputCapsule));
        com.linkup.linkupmobile.utils.UiSounds.play(this, com.linkup.linkupmobile.utils.UiSounds.SEND);

        tempMessage.setAnimating(true);
        messageList.add(tempMessage);
        int targetPos = messageList.size() - 1;
        messageAdapter.notifyItemInserted(targetPos);
        stickBottom = true; // власне повідомлення — завжди донизу
        autoScrolling = false;
        flightActive = true;
        messagesRecyclerView.removeCallbacks(flightGuard);
        messagesRecyclerView.postDelayed(flightGuard, 1500); // страховка, якщо анімація не дійде до кінця
        messagesRecyclerView.stopScroll();
        messagesRecyclerView.scrollToPosition(targetPos);

        messagesRecyclerView.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                messagesRecyclerView.getViewTreeObserver().removeOnPreDrawListener(this);
                RecyclerView.ViewHolder holder = messagesRecyclerView.findViewHolderForAdapterPosition(targetPos);
                View bubble = holder != null ? holder.itemView.findViewById(R.id.msgBubble) : null;
                TextView tv = holder != null ? holder.itemView.findViewById(R.id.textMessageContent) : null;
                if (bubble == null || tv == null) {
                    tempMessage.setAnimating(false);
                    flightActive = false;
                    messageAdapter.notifyItemChanged(targetPos);
                    return true;
                }
                bubble.setVisibility(View.INVISIBLE);

                // Попередні повідомлення вже стрибнули вгору на висоту нового — повертаємо й ведемо плавно
                int shift = holder.itemView.getHeight();
                android.view.animation.Interpolator lift = new android.view.animation.PathInterpolator(0.25f, 1.1f, 0.4f, 1f);
                for (int i = 0; i < messagesRecyclerView.getChildCount(); i++) {
                    View c = messagesRecyclerView.getChildAt(i);
                    if (c == holder.itemView) continue;
                    c.animate().cancel();
                    c.setTranslationY(shift);
                    c.animate().translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(lift).start();
                }

                SendMorph.run(ChatActivity.this, bubble, tv, start, startTextX, startTextY, startTextSize, startTextColor, startFill, () -> {
                    tempMessage.setAnimating(false);
                    int pos = messageList.indexOf(tempMessage);
                    if (pos >= 0) messageAdapter.notifyItemChanged(pos, "FLIGHT_FINISHED");
                    flightActive = false;
                    keepBottom();
                });
                return true;
            }
        });
    }

    // Лаунчер для дозволів (Галерея/Камера)
    private final androidx.activity.result.ActivityResultLauncher<String[]> requestPermissionsLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean cameraGranted = result.getOrDefault(android.Manifest.permission.CAMERA, false);
                String galleryPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ?
                        android.Manifest.permission.READ_MEDIA_IMAGES : android.Manifest.permission.READ_EXTERNAL_STORAGE;
                Boolean galleryGranted = result.getOrDefault(galleryPerm, false);

                if (galleryGranted != null && galleryGranted) {
                    loadGalleryImages();
                } else {
                    if (tvEmptyGallery != null) {
                        tvEmptyGallery.setText(L.t("Немає доступу до фото"));
                        tvEmptyGallery.setVisibility(View.VISIBLE);
                    }
                    // Ініціалізуємо пустий адаптер, щоб не було крашу
                    if (attachAdapter == null) {
                        // 🔥 ВИПРАВЛЕНО: Використовуємо посилання на метод (::) замість прямого виклику
                        attachAdapter = new AttachAdapter(
                                this,
                                count -> updateAttachmentSendButton(count),
                                this::openPhotoPreview,
                                this::launchCameraPermissionRequest // <--- ТУТ БУЛА ПОМИЛКА
                        );
                        if (attachmentRecyclerView != null) attachmentRecyclerView.setAdapter(attachAdapter);
                    }
                    attachAdapter.setItems(new ArrayList<>());
                }
            });

    // Лаунчер для Камери (отримання фото)
    private final androidx.activity.result.ActivityResultLauncher<Intent> cameraLauncher =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri photoUri = result.getData().getData();
                    // Якщо камера повернула null (буває на деяких телефонах), треба пробувати через Bitmap (але поки так)
                    if (photoUri == null && result.getData().getExtras() != null) {
                        // Тут можна обробити thumbnail, але краще Uri
                        // Поки ігноруємо складний кейс
                    }
                    if (photoUri != null) {
                        sendPhotoMessage(photoUri);
                    }
                }
            });

    private void toggleAttachmentMenu() {
        if (bottomSheetBehavior.getState() != com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN) {
            // --- ЗАКРИТТЯ ПЛАВНО ---
            bottomSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_HIDDEN);

            attachmentDimBackground.animate()
                    .alpha(0f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .withEndAction(() -> attachmentDimBackground.setVisibility(View.GONE))
                    .start();

            findViewById(R.id.btnAttach).animate()
                    .rotation(0f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                    .setInterpolator(new AccelerateDecelerateInterpolator())
                    .start();

            isAttachmentMenuOpen = false;
        } else {
            // --- ВІДКРИТТЯ ЖИВО ТА ОБ'ЄМНО ---

            // 1. Спочатку ховаємо клавіатуру і перевіряємо, чи була вона відкрита
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            boolean wasKeyboardOpen = false;
            if (imm != null && getCurrentFocus() != null) {
                wasKeyboardOpen = imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
            }
            inputMessage.clearFocus();

            // 2. Анімація іконки на 45 градусів
            findViewById(R.id.btnAttach).animate()
                    .rotation(45f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP)
                    .start();

            // 3. Показуємо затемнення фону
            attachmentDimBackground.setVisibility(View.VISIBLE);
            attachmentDimBackground.setAlpha(0f);
            attachmentDimBackground.animate()
                    .alpha(1f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .start();

            // 4. Динамічна затримка: чекаємо довше, тільки якщо треба сховати клавіатуру
            long delay = wasKeyboardOpen ? 200 : 50;

            attachmentMenuLayout.postDelayed(() -> {
                if (isDestroyed() || isFinishing()) return;

                // 🔥 МАГІЯ ТУТ: Анімуємо НЕ сам BottomSheet, а його ВМІСТ (галерею)
                // Це дає той самий ефект живого вильоту, але не ламає систему
                if (attachmentRecyclerView != null) {
                    attachmentRecyclerView.setTranslationY(150f); // Опускаємо контент трохи вниз
                    attachmentRecyclerView.setAlpha(0f);
                    attachmentRecyclerView.animate()
                            .translationY(0f)
                            .alpha(1f)
                            .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP) // Пружинка
                            .start();
                }

                // Стандартна команда для виїзду BottomSheet
                bottomSheetBehavior.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED);

                // Завантажуємо фотки
                checkAndLoadGallery();

            }, delay);

            isAttachmentMenuOpen = true;
        }
    }

    /** Живе прев'ю камери в шторці вкладень — лише поки шторка відкрита (інакше камера працює у фоні). */
    private void stopAttachCamera() {
        try {
            com.google.common.util.concurrent.ListenableFuture<androidx.camera.lifecycle.ProcessCameraProvider> f =
                    androidx.camera.lifecycle.ProcessCameraProvider.getInstance(this);
            f.addListener(() -> {
                try {
                    if (!isAttachmentMenuOpen) f.get().unbindAll();
                } catch (Exception ignored) { }
            }, androidx.core.content.ContextCompat.getMainExecutor(this));
        } catch (Exception ignored) { }
    }

    private void checkAndLoadGallery() {
        String galleryPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ?
                android.Manifest.permission.READ_MEDIA_IMAGES : android.Manifest.permission.READ_EXTERNAL_STORAGE;

        if (ContextCompat.checkSelfPermission(this, galleryPerm) == PackageManager.PERMISSION_GRANTED) {
            loadGalleryImages();
        } else {
            requestPermissionsLauncher.launch(new String[]{Manifest.permission.CAMERA, galleryPerm});
        }
    }

    private class AttachAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final List<Uri> items = new ArrayList<>();
        private final List<Uri> selectedItems = new ArrayList<>();
        private int itemSize = 0;
        private final androidx.lifecycle.LifecycleOwner lifecycleOwner;

        private static final String PAYLOAD_UPDATE_SELECTION = "PAYLOAD_UPDATE_SELECTION";

        public interface OnSelectionChangedListener { void onSelectionChanged(int count); }
        public interface OnPhotoPrevewListener { void onPhotoPreview(Uri uri, View sourceView); }

        private final OnSelectionChangedListener selectionListener;
        private final OnPhotoPrevewListener previewListener;

        // Зберігаємо listener для прав, щоб можна було викликати з адаптера
        private final Runnable requestPermissionAction;

        public AttachAdapter(androidx.lifecycle.LifecycleOwner lifecycleOwner,
                             OnSelectionChangedListener selectionListener,
                             OnPhotoPrevewListener previewListener,
                             Runnable requestPermissionAction) {
            this.lifecycleOwner = lifecycleOwner;
            this.selectionListener = selectionListener;
            this.previewListener = previewListener;
            this.requestPermissionAction = requestPermissionAction;
        }

        public void restartCamera() {
            notifyItemChanged(0); // Це змусить адаптер оновити нульовий елемент (камеру)
        }

        public void setItems(List<Uri> newItems) {
            items.clear();
            items.addAll(newItems);
            notifyDataSetChanged();
        }

        public List<Uri> getSelectedPhotos() { return selectedItems; }

        private void calculateItemSize(ViewGroup parent) {
            if (itemSize == 0) {
                int screenWidth = parent.getResources().getDisplayMetrics().widthPixels;
                float density = parent.getResources().getDisplayMetrics().density;
                itemSize = (int) ((screenWidth - (4 * density)) / 3);
            }
        }

        @Override
        public int getItemViewType(int position) {
            return position == 0 ? 0 : 1;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            calculateItemSize(parent);
            float density = parent.getResources().getDisplayMetrics().density;
            int gapHeight = (int) (4 * density);

            if (viewType == 0) { // 📷 КАМЕРА
                View view = getLayoutInflater().inflate(R.layout.item_attach_camera, parent, false);
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                lp.height = (itemSize * 2) + gapHeight;
                if (lp instanceof androidx.recyclerview.widget.StaggeredGridLayoutManager.LayoutParams) {
                    ((androidx.recyclerview.widget.StaggeredGridLayoutManager.LayoutParams) lp).setFullSpan(false);
                }
                view.setLayoutParams(lp);

                CameraViewHolder cvh = new CameraViewHolder(view);

                // 🔥 ОНОВЛЕНИЙ КЛІК В AttachAdapter 🔥
                cvh.itemView.setOnClickListener(v -> {
                    if (androidx.core.content.ContextCompat.checkSelfPermission(ChatActivity.this, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {

                        // 1. Скріншот
                        android.graphics.Bitmap snapshot = cvh.previewView.getBitmap();
                        if (snapshot != null) {
                            com.linkup.linkupmobile.utils.TransitionImageCache.setBitmap(snapshot);
                        }

                        Intent intent = new Intent(ChatActivity.this, CameraActivity.class);

                        // 2. Анімуємо ТІЛЬКИ картку (без іконки)
                        // Це прибере "політ вгору"
                        androidx.core.app.ActivityOptionsCompat options =
                                androidx.core.app.ActivityOptionsCompat.makeSceneTransitionAnimation(
                                        ChatActivity.this,
                                        v, // v - це сама картка з transitionName="camera_transition"
                                        "camera_transition"
                                );

                        cameraLauncher.launch(intent, options);
                    } else {
                        if (requestPermissionAction != null) requestPermissionAction.run();
                    }
                });

                return cvh;
            } else { // 🖼️ ФОТО
                View view = getLayoutInflater().inflate(R.layout.item_attach_photo, parent, false);
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                lp.height = itemSize;
                lp.width = itemSize;
                view.setLayoutParams(lp);
                return new PhotoViewHolder(view);
            }
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            if (getItemViewType(position) == 0) {
                ((CameraViewHolder) holder).bindCamera();
            } else {
                PhotoViewHolder pvh = (PhotoViewHolder) holder;
                Uri imageUri = items.get(position - 1);
                Glide.with(pvh.imgPhoto).load(imageUri).centerCrop().override(itemSize / 2).thumbnail(0.1f).into(pvh.imgPhoto);
                bindSelectionState(pvh, imageUri);
                pvh.imgPhoto.setOnClickListener(v -> previewListener.onPhotoPreview(imageUri, pvh.imgPhoto));
                pvh.selectCircleContainer.setOnClickListener(v -> {
                    int pos = pvh.getBindingAdapterPosition();
                    if (pos != RecyclerView.NO_POSITION) toggleSelection(imageUri, pos);
                });
            }
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position, @NonNull List<Object> payloads) {
            if (!payloads.isEmpty() && holder instanceof PhotoViewHolder) {
                bindSelectionState((PhotoViewHolder) holder, items.get(position - 1));
            } else {
                super.onBindViewHolder(holder, position, payloads);
            }
        }

        private void bindSelectionState(PhotoViewHolder holder, Uri uri) {
            int index = selectedItems.indexOf(uri);
            if (index != -1) {
                holder.selectedOverlay.setVisibility(View.VISIBLE);
                holder.tvSelectCircle.setText(String.valueOf(index + 1));
                holder.tvSelectCircle.setBackgroundResource(R.drawable.bg_circle_selected);
                holder.imgPhoto.setScaleX(0.9f);
                holder.imgPhoto.setScaleY(0.9f);
            } else {
                holder.selectedOverlay.setVisibility(View.GONE);
                holder.tvSelectCircle.setText("");
                holder.tvSelectCircle.setBackgroundResource(R.drawable.bg_circle_unselected);
                holder.imgPhoto.setScaleX(1f);
                holder.imgPhoto.setScaleY(1f);
            }
        }

        public void toggleSelection(Uri uri, int position) {
            if (selectedItems.contains(uri)) {
                selectedItems.remove(uri);
                notifyItemChanged(position, PAYLOAD_UPDATE_SELECTION);
                for (Uri selectedUri : selectedItems) {
                    int posToUpdate = items.indexOf(selectedUri) + 1;
                    notifyItemChanged(posToUpdate, PAYLOAD_UPDATE_SELECTION);
                }
            } else {
                if (selectedItems.size() < 10) {
                    selectedItems.add(uri);
                    notifyItemChanged(position, PAYLOAD_UPDATE_SELECTION);
                } else {
                    Toast.makeText(ChatActivity.this, L.t("Максимум 10 фото"), Toast.LENGTH_SHORT).show();
                }
            }
            selectionListener.onSelectionChanged(selectedItems.size());
        }

        @Override
        public int getItemCount() { return items.size() + 1; }

        class CameraViewHolder extends RecyclerView.ViewHolder {
            androidx.camera.view.PreviewView previewView;
            View placeholder;
            View iconContainer;

            CameraViewHolder(@NonNull View itemView) {
                super(itemView);
                previewView = itemView.findViewById(R.id.cameraPreviewView);
                placeholder = itemView.findViewById(R.id.cameraPlaceholder);
                iconContainer = itemView.findViewById(R.id.cameraIconContainer); // 🔥 Знаходимо його
            }

            void bindCamera() {
                if (androidx.core.content.ContextCompat.checkSelfPermission(itemView.getContext(), android.Manifest.permission.CAMERA)
                        != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    placeholder.setVisibility(View.VISIBLE);
                    return;
                }

                placeholder.setVisibility(View.GONE);

                // Тут ми запускаємо лише ПРЕВ'Ю для списку. Воно автоматично запаузиться, коли ми відкриємо нову Activity.
                com.google.common.util.concurrent.ListenableFuture<androidx.camera.lifecycle.ProcessCameraProvider> cameraProviderFuture =
                        androidx.camera.lifecycle.ProcessCameraProvider.getInstance(itemView.getContext());

                cameraProviderFuture.addListener(() -> {
                    try {
                        androidx.camera.lifecycle.ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                        androidx.camera.core.Preview preview = new androidx.camera.core.Preview.Builder().build();
                        preview.setSurfaceProvider(previewView.getSurfaceProvider());
                        androidx.camera.core.CameraSelector cameraSelector = androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA;

                        try {
                            cameraProvider.unbindAll();
                            cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview);
                        } catch (Exception e) {}

                    } catch (Exception e) {}
                }, androidx.core.content.ContextCompat.getMainExecutor(itemView.getContext()));
            }
        }

        class PhotoViewHolder extends RecyclerView.ViewHolder {
            ImageView imgPhoto;
            View selectedOverlay, selectCircleContainer;
            TextView tvSelectCircle;

            PhotoViewHolder(@NonNull View itemView) {
                super(itemView);
                imgPhoto = itemView.findViewById(R.id.imgPhoto);
                selectedOverlay = itemView.findViewById(R.id.selectedOverlay);
                tvSelectCircle = itemView.findViewById(R.id.tvSelectCircle);
                selectCircleContainer = itemView.findViewById(R.id.selectCircleContainer);
            }
        }
    }
    // 3. ЛОГІКА CAMERAX (Винесена в Activity)
    private void startCameraX(androidx.camera.view.PreviewView previewView) {
        com.google.common.util.concurrent.ListenableFuture<androidx.camera.lifecycle.ProcessCameraProvider> cameraProviderFuture =
                androidx.camera.lifecycle.ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                androidx.camera.lifecycle.ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                // Прев'ю
                androidx.camera.core.Preview preview = new androidx.camera.core.Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                // 🔥 ImageCapture для фото 🔥
                imageCapture = new androidx.camera.core.ImageCapture.Builder()
                        .setCaptureMode(androidx.camera.core.ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                androidx.camera.core.CameraSelector cameraSelector = androidx.camera.core.CameraSelector.DEFAULT_BACK_CAMERA;

                try {
                    cameraProvider.unbindAll(); // Відв'язуємо від адаптера
                    cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);
                } catch (Exception e) {
                    android.util.Log.e("CameraX", "Use case binding failed", e);
                }

            } catch (Exception e) {
                android.util.Log.e("CameraX", "Use case binding failed", e);
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(this));
    }

    // 4. РОБИМО ФОТО
    private void takePhoto() {
        if (imageCapture == null) return;

        // Анімація натискання кнопки
        btnTakePhotoInner.animate().scaleX(0.8f).scaleY(0.8f).setDuration(100).withEndAction(() -> {
            btnTakePhotoInner.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
        }).start();

        // Створюємо файл
        String fileName = "LinkUp_Cam_" + System.currentTimeMillis() + ".jpg";
        android.content.ContentValues contentValues = new android.content.ContentValues();
        contentValues.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        contentValues.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        if(Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
            contentValues.put(android.provider.MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LinkUp");
        }

        androidx.camera.core.ImageCapture.OutputFileOptions outputOptions =
                new androidx.camera.core.ImageCapture.OutputFileOptions.Builder(getContentResolver(),
                        android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        contentValues)
                        .build();

        imageCapture.takePicture(outputOptions, androidx.core.content.ContextCompat.getMainExecutor(this),
                new androidx.camera.core.ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull androidx.camera.core.ImageCapture.OutputFileResults outputFileResults) {
                        Uri savedUri = outputFileResults.getSavedUri();
                        if (savedUri != null) {
                            Toast.makeText(ChatActivity.this, L.t("Фото зроблено!"), Toast.LENGTH_SHORT).show();

                            // Відправляємо фото (або додаємо в список вибраних)
                            sendPhotoMessage(savedUri);
                        }
                    }

                    @Override
                    public void onError(@NonNull androidx.camera.core.ImageCaptureException exception) {
                        Toast.makeText(ChatActivity.this, L.t("Помилка фото: ") + exception.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // Хелпер для dp -> px
    private float dpToPx(int dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    // Окремий метод для відправки (щоб не дублювати код)
    private void sendPhotoMessage(Uri photoUri) { sendPhotoMessage(photoUri, null, null, takeReplyId(), false); }

    /**
     * Фото зі стисненням: одразу тимчасова картка в чаті (з підписом, у своєму альбомі), у фоні — стиснення
     * й завантаження; на сервер іде в черзі, тож альбом приходить у порядку вибору.
     */
    private Message sendPhotoMessage(Uri photoUri, String caption, String album, String replyId, boolean fly) {
        String currentTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        final String extras = com.linkup.linkupmobile.data.api.MediaInfo.extras(caption, album);
        // текст — лише підпис (без "📷 Фото", щоб адаптер не малював зайву бульбашку)
        Message tempMessage = new Message(tempId(), currentUserId, caption, currentTime, L.t("Я"), null, photoUri.toString());
        tempMessage.setRaw("IMAGE:" + photoUri + "|photo.jpg" + extras);
        tempMessage.setChatId(chatId);
        final MediaSlot slot = mediaSlot(tempMessage, replyId);
        if (fly && messageAdapter != null) messageAdapter.setFlying(tempMessage, true);
        messageList.add(tempMessage);
        if (messageAdapter != null) {
            messageAdapter.notifyItemInserted(messageList.size() - 1);
            stickBottom = true;
            if (!fly) messagesRecyclerView.scrollToPosition(messageList.size() - 1);
        }
        chatRepository.uploadImage(this, photoUri, new com.linkup.linkupmobile.data.api.CloudinaryUploader.UploadCallback() {
            @Override public void onSuccess(@NonNull String url) {
                slot.ready(com.linkup.linkupmobile.data.api.ContentFormat.image(url, "photo.jpg") + extras);
            }
            @Override public void onError(@NonNull String message) { slot.fail(L.t("Помилка: ") + message); }
        });
        return tempMessage;
    }

    private void loadGalleryImages() {
        List<android.net.Uri> images = new ArrayList<>();
        android.net.Uri collection;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            collection = android.provider.MediaStore.Images.Media.getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL);
        } else {
            collection = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        }

        // Створюємо адаптер, якщо його ще немає
        if (attachAdapter == null) {
            attachAdapter = new AttachAdapter(
                    this,
                    count -> updateAttachmentSendButton(count),
                    this::openPhotoPreview,
                    this::launchCameraPermissionRequest // <--- Додаємо сюди теж
            );
            if (attachmentRecyclerView != null) attachmentRecyclerView.setAdapter(attachAdapter);
        }

        String[] projection = new String[]{android.provider.MediaStore.Images.Media._ID};
        String sortOrder = android.provider.MediaStore.Images.Media.DATE_ADDED + " DESC";

        try (android.database.Cursor cursor = getContentResolver().query(collection, projection, null, null, sortOrder)) {
            if (cursor != null) {
                int idColumn = cursor.getColumnIndexOrThrow(android.provider.MediaStore.Images.Media._ID);
                int count = 0;
                while (cursor.moveToNext() && count < 60) {
                    long id = cursor.getLong(idColumn);
                    android.net.Uri contentUri = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
                    images.add(contentUri);
                    count++;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (images.isEmpty()) {
            if (tvEmptyGallery != null) {
                tvEmptyGallery.setText(L.t("Немає фотографій"));
                tvEmptyGallery.setVisibility(View.VISIBLE);
            }
        } else {
            if (tvEmptyGallery != null) tvEmptyGallery.setVisibility(View.GONE);
        }

        attachAdapter.setItems(images);
    }

    private void updateAttachmentSendButton(int count) {
        // Якщо вибрано хоча б одне фото
        if (count > 0) {
            btnSendAttachments.setText(L.t("Відправити ") + count);

            // Якщо кнопка не видима або прихована - показуємо з анімацією
            if (btnSendAttachments.getVisibility() != View.VISIBLE || btnSendAttachments.getScaleX() == 0f) {
                btnSendAttachments.setVisibility(View.VISIBLE);
                btnSendAttachments.setScaleX(0f);
                btnSendAttachments.setScaleY(0f);
                btnSendAttachments.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP)
                        .start();
            }
        }
        // Якщо нічого не вибрано - ховаємо
        else {
            if (btnSendAttachments.getVisibility() == View.VISIBLE) {
                btnSendAttachments.animate()
                        .scaleX(0f)
                        .scaleY(0f)
                        .setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                        .setInterpolator(new android.view.animation.AccelerateInterpolator())
                        .withEndAction(() -> btnSendAttachments.setVisibility(View.GONE))
                        .start();
            }
        }
    }

    private void downloadPhoto(String url) {
        try {
            android.app.DownloadManager downloadManager = (android.app.DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            android.net.Uri uri = android.net.Uri.parse(url);
            android.app.DownloadManager.Request request = new android.app.DownloadManager.Request(uri);

            // Показуємо завантаження в шторці сповіщень
            request.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            // Зберігаємо в папку "Pictures" на телефоні
            request.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_PICTURES, "LinkUp_" + System.currentTimeMillis() + ".jpg");

            downloadManager.enqueue(request);
            Toast.makeText(this, L.t("Завантаження розпочато..."), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, L.t("Помилка: ") + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private String generateStableChatId(String user1, String user2) {
        String combined;
        if (user1.compareTo(user2) < 0) {
            combined = user1 + "_" + user2;
        } else {
            combined = user2 + "_" + user1;
        }
        return java.util.UUID.nameUUIDFromBytes(combined.getBytes()).toString();
    }

    // ═════════════ Новий інтерфейс чату ═════════════

    private final Handler presenceHandler = new Handler(Looper.getMainLooper());
    private Boolean partnerOnline = null;
    private boolean sendActive = true;
    private boolean scrollDownShown = false;

    private boolean isPrivateChat() {
        return chatType == null || "private".equals(chatType);
    }

    private void setupChatChrome() {
        // Капсула підсвічується у фокусі, кнопка відправки "оживає", коли є текст
        View capsule = findViewById(R.id.inputCapsule);
        inputMessage.setOnFocusChangeListener((v, f) -> capsule.setActivated(f));
        inputMessage.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                updateSendButton(s.toString().trim().length() > 0 || messageBeingEdited != null, true);
            }
        });
        voice = new VoiceRecorder(this, btnSend, capsule, new VoiceRecorder.Host() {
            @Override public void onVoiceReady(java.io.File file, long durationMs, String wave) { sendVoice(file, durationMs, wave); }
            @Override public void requestMicPermission() { micPermission.launch(android.Manifest.permission.RECORD_AUDIO); }
            @Override public boolean hasMicPermission() {
                return androidx.core.content.ContextCompat.checkSelfPermission(ChatActivity.this, android.Manifest.permission.RECORD_AUDIO)
                        == android.content.pm.PackageManager.PERMISSION_GRANTED;
            }
        });
        updateSendButton(false, false);
        btnSend.setOnTouchListener((v, e) -> {
            // поле порожнє — кнопка є мікрофоном: затиснути й говорити
            if (voice != null && (voice.isRecording() || (!sendActive && messageBeingEdited == null))) return voice.onTouch(e);
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && sendActive) {
                v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(90).start();
            } else if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP || e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                float t = sendActive ? 1f : 0.9f;
                v.animate().scaleX(t).scaleY(t).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
            }
            return false;
        });

        // Кнопка "вниз", коли відгорнули історію
        View down = findViewById(R.id.btnScrollDown);
        down.setOnClickListener(v -> {
            if (messageAdapter != null && messageAdapter.getItemCount() > 0)
                messagesRecyclerView.smoothScrollToPosition(messageAdapter.getItemCount() - 1);
        });
        messagesRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm == null || rv.getAdapter() == null) return;
                showScrollDown(lm.findLastVisibleItemPosition() < rv.getAdapter().getItemCount() - 4);
                updateDownBadge();
            }
        });

        // Тап по шапці — профіль співрозмовника
        View.OnClickListener openProfile = v -> {
            if (isPrivateChat() && otherUserId != null) {
                expandUserProfile(findViewById(R.id.chatHeaderAvatar), otherUserId, chatAvatarUrl);
            } else if ("group".equals(chatType) || "channel".equals(chatType)) {
                expandGroupProfile();
            }
        };
        findViewById(R.id.avatarWrapper).setOnClickListener(openProfile);
        findViewById(R.id.chatHeaderTitleBlock).setOnClickListener(openProfile);

        // Поява: шапка з'їжджає згори, поле вводу підіймається знизу
        View header = findViewById(R.id.chatHeaderLayout);
        View input = findViewById(R.id.chatInputContainer);
        android.view.animation.PathInterpolator ease = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
        if (sharedTransition || depthTransition) return; // вхід анімує перехід
        long base = 120;
        header.setTranslationY(-dpToPx(30));
        header.setAlpha(0f);
        header.animate().translationY(0f).alpha(1f).setStartDelay(base).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(ease).start();
        input.setTranslationY(dpToPx(40));
        input.setAlpha(0f);
        input.animate().translationY(0f).alpha(1f).setStartDelay(base + 80).setDuration(460).setInterpolator(ease).start();
        // Повідомлення спливають знизу слідом
        messagesRecyclerView.setAlpha(0f);
        messagesRecyclerView.setTranslationY(dpToPx(24));
        messagesRecyclerView.animate().alpha(1f).translationY(0f).setStartDelay(base + 140).setDuration(480).setInterpolator(ease).start();
    }

    /** Є текст — "надіслати", поле порожнє — мікрофон для голосового (іконка змінюється з пружинкою). */
    private void updateSendButton(boolean active, boolean animate) {
        if (btnSend == null || (active == sendActive && animate)) return;
        if (voice != null && voice.isRecording()) return;
        sendActive = active;
        int icon = active ? R.drawable.lu_ic_send : R.drawable.lu_ic_mic;
        float pad = 13 * getResources().getDisplayMetrics().density;
        if (animate) {
            btnSend.animate().cancel();
            btnSend.animate().scaleX(0.6f).scaleY(0.6f).alpha(0.4f).setDuration(90).withEndAction(() -> {
                btnSend.setImageResource(icon);
                setSendPadding(active, pad);
                btnSend.animate().scaleX(1f).scaleY(1f).alpha(1f).rotation(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
            }).start();
        } else {
            btnSend.setImageResource(icon);
            setSendPadding(active, pad);
            btnSend.setScaleX(1f);
            btnSend.setScaleY(1f);
            btnSend.setAlpha(1f);
            btnSend.setRotation(0f);
        }
    }

    /** Літачок трохи зміщений вправо (оптичний центр), мікрофон — рівно по центру. */
    private void setSendPadding(boolean send, float p) {
        int a = Math.round(p), l = send ? Math.round(p * 1.15f) : a, r = send ? Math.round(p * 0.85f) : a;
        btnSend.setPadding(l, a, r, a);
    }

    // ═════════════ Голосові ═════════════

    private VoiceRecorder voice;
    private final androidx.activity.result.ActivityResultLauncher<String> micPermission =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) Toast.makeText(this, L.t("Готово — затисніть мікрофон і говоріть"), Toast.LENGTH_SHORT).show();
                else Toast.makeText(this, L.t("Без доступу до мікрофона голосові не записати"), Toast.LENGTH_SHORT).show();
            });

    /** Записане голосове: одразу зʼявляється в чаті, у фоні вантажиться й надсилається (формат десктопа). */
    private void sendVoice(java.io.File file, long durationMs, String wave) {
        final String replyId = takeReplyId();
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        Message temp = new Message("temp_" + System.currentTimeMillis(), currentUserId, null, time, L.t("Я"), null);
        temp.setRaw("VOICE:" + Uri.fromFile(file) + "|" + durationMs + "|" + wave);
        temp.setChatId(chatId);
        if (messageAdapter != null) {
            messageList.add(temp);
            messageAdapter.notifyItemInserted(messageList.size() - 1);
            messagesRecyclerView.smoothScrollToPosition(messageList.size() - 1);
        }
        byte[] bytes;
        try {
            bytes = java.nio.file.Files.readAllBytes(file.toPath());
        } catch (Exception e) {
            Toast.makeText(this, L.t("Не вдалося прочитати запис"), Toast.LENGTH_SHORT).show();
            return;
        }
        com.linkup.linkupmobile.data.api.CloudinaryUploader.upload(bytes, file.getName(), "audio/mp4",
                com.linkup.linkupmobile.data.api.CloudinaryUploader.FOLDER_CHAT, new com.linkup.linkupmobile.data.api.CloudinaryUploader.UploadCallback() {
                    @Override public void onSuccess(@NonNull String url) {
                        // Cloudinary віддає .mp3 "на льоту" — його грають і телефон, і десктоп
                        String play = url.replaceAll("\\.(m4a|mp4|aac)(\\?.*)?$", ".mp3");
                        String content = "VOICE:" + play + "|" + durationMs + "|" + wave;
                        chatRepository.createChatAndSendMessage(chatId, currentUserId, otherUserId, content, null, replyId,
                                new ChatRepository.SendMessageCallback() {
                                    @Override public void onSuccess() { file.delete(); loadMessagesFromDatabase(true); }
                                    @Override public void onError(String message) {
                                        Toast.makeText(ChatActivity.this, L.t("Помилка: ") + message, Toast.LENGTH_SHORT).show();
                                    }
                                });
                    }
                    @Override public void onError(@NonNull String message) {
                        Toast.makeText(ChatActivity.this, L.t("Не вдалося надіслати голосове: ") + message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    // ── лічильник нових на кнопці «вниз» ──

    /** Останнє повідомлення, яке людина бачила внизу списку; нові від інших після нього — на кнопці «вниз». */
    private String seenLastId;
    private TextView downBadge;

    private void updateDownBadge() {
        if (messagesRecyclerView == null || messageList.isEmpty()) return;
        LinearLayoutManager lm = (LinearLayoutManager) messagesRecyclerView.getLayoutManager();
        if (lm == null) return;
        int last = lm.findLastVisibleItemPosition();
        if (last >= messageList.size() - 1 || seenLastId == null) {
            if (last >= messageList.size() - 1 || last == RecyclerView.NO_POSITION) seenLastId = messageList.get(messageList.size() - 1).getId();
            else if (last >= 0) seenLastId = messageList.get(Math.min(last, messageList.size() - 1)).getId();
        } else if (last >= 0) {
            // догортали до новіших — вони вже побачені
            int seen = indexOfId(seenLastId);
            if (seen >= 0 && last > seen) seenLastId = messageList.get(last).getId();
        }
        int from = indexOfId(seenLastId);
        int n = 0;
        if (from >= 0) {
            for (int i = from + 1; i < messageList.size(); i++) {
                Message m = messageList.get(i);
                if (m.getSenderId() != null && !m.getSenderId().equals(currentUserId)
                        && (messageAdapter == null || !messageAdapter.albumTail(i))) n++;
            }
        }
        showDownBadge(n);
    }

    private void showDownBadge(int n) {
        View down = findViewById(R.id.btnScrollDown);
        if (down == null || !(down.getParent() instanceof androidx.constraintlayout.widget.ConstraintLayout)) return;
        if (downBadge == null) {
            if (n <= 0) return;
            androidx.constraintlayout.widget.ConstraintLayout parent = (androidx.constraintlayout.widget.ConstraintLayout) down.getParent();
            downBadge = new TextView(this);
            downBadge.setBackgroundResource(R.drawable.lu_badge);
            downBadge.setTextColor(0xFFFFFFFF);
            downBadge.setTextSize(11.5f);
            downBadge.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            downBadge.setGravity(android.view.Gravity.CENTER);
            downBadge.setMinWidth((int) dpToPx(20));
            downBadge.setPadding((int) dpToPx(5), 0, (int) dpToPx(5), 0);
            downBadge.setElevation(dpToPx(7));
            downBadge.setVisibility(View.GONE);
            androidx.constraintlayout.widget.ConstraintLayout.LayoutParams lp =
                    new androidx.constraintlayout.widget.ConstraintLayout.LayoutParams(-2, (int) dpToPx(20));
            lp.endToEnd = R.id.btnScrollDown;
            lp.startToStart = R.id.btnScrollDown;
            lp.bottomToTop = R.id.btnScrollDown;
            parent.addView(downBadge, parent.indexOfChild(down) + 1, lp);
        }
        boolean show = n > 0 && scrollDownShown;
        downBadge.setText(n > 99 ? "99+" : String.valueOf(n));
        downBadge.setTranslationY(down.getTranslationY() + dpToPx(10)); // налазить на верх кнопки
        if (show && downBadge.getVisibility() != View.VISIBLE) {
            downBadge.setVisibility(View.VISIBLE);
            downBadge.setScaleX(0.4f);
            downBadge.setScaleY(0.4f);
            downBadge.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        } else if (!show && downBadge.getVisibility() == View.VISIBLE) {
            downBadge.animate().cancel();
            downBadge.setVisibility(View.GONE);
        }
    }

    private void showScrollDown(boolean show) {
        if (show == scrollDownShown) return;
        scrollDownShown = show;
        if (!show) showDownBadge(0);
        View down = findViewById(R.id.btnScrollDown);
        if (show) {
            down.setVisibility(View.VISIBLE);
            down.setScaleX(0.6f);
            down.setScaleY(0.6f);
            down.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        } else {
            down.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                    .withEndAction(() -> { if (!scrollDownShown) down.setVisibility(View.GONE); }).start();
        }
    }

    private void updateEmptyState() {
        View empty = findViewById(R.id.chatEmptyState);
        if (empty == null) return;
        boolean loading = skeletonLayout != null && skeletonLayout.getVisibility() == View.VISIBLE;
        boolean show = messageList.isEmpty() && !loading;
        if (show && empty.getVisibility() != View.VISIBLE) {
            TextView emoji = findViewById(R.id.chatEmptyEmoji);
            TextView title = findViewById(R.id.chatEmptyTitle);
            TextView sub = findViewById(R.id.chatEmptySubtitle);
            if ("notes".equals(chatType)) {
                emoji.setText("📝");
                title.setText(L.t("Тут ваші нотатки"));
                sub.setText(L.t("Пишіть собі — усе збережеться\nі на десктопі теж"));
            } else if ("channel".equals(chatType)) {
                emoji.setText("📢");
                title.setText(L.t("У каналі поки тихо"));
                sub.setText(L.t("Тут з'являтимуться публікації"));
            } else if (botPartner()) {
                fillBotEmpty();
            } else {
                emoji.setText("👋");
                title.setText(L.t("Повідомлень ще немає"));
                sub.setText(L.t("Привітайтесь першим"));
            }
            if (!botPartner()) hideBotStart();
            empty.setVisibility(View.VISIBLE);
            empty.setAlpha(0f);
            empty.setScaleX(0.9f);
            empty.setScaleY(0.9f);
            empty.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        } else if (!show && empty.getVisibility() == View.VISIBLE) {
            empty.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                    .withEndAction(() -> empty.setVisibility(View.GONE)).start();
        }
    }

    /** Онлайн співрозмовника — з messages/sync кожні 15 с (для особистих чатів). */
    private final Runnable presenceTick = new Runnable() {
        @Override
        public void run() {
            presenceHandler.postDelayed(this, 15_000);
            // новий сервер: онлайн приходить із пульсу (presenceLive) — окремий важкий sync не потрібен
            if (!com.linkup.linkupmobile.data.repository.LiveSync.legacyMode()) return;
            if (!isPrivateChat() || otherUserId == null || chatRepository == null) return;
            chatRepository.sync(new ChatRepository.SyncCallback() {
                @Override
                public void onSync(String sig, java.util.Map<String, Boolean> p) {
                    if (isFinishing() || isDestroyed()) return;
                    applyPresence(p != null && Boolean.TRUE.equals(p.get(otherUserId)));
                }
                @Override public void onError(String message) {}
            });
        }
    };

    private void applyPresence(boolean online) {
        if (botPartner()) return; // у бота замість онлайну — «бот»
        if (typingShown) { partnerOnline = online; return; } // поки «друкує…» — не перебиваємо
        if (partnerOnline != null && partnerOnline == online) return;
        partnerOnline = online;
        TextView sub = findViewById(R.id.chatHeaderSubtitle);
        View dot = findViewById(R.id.chatStatusDotContainer);
        sub.setText(online ? L.t("у мережі") : L.t("не в мережі"));
        sub.setTextColor(ContextCompat.getColor(this, online ? R.color.lu_online_text : R.color.lu_text_hint));
        if (online) {
            dot.setVisibility(View.VISIBLE);
            dot.setScaleX(0f);
            dot.setScaleY(0f);
            dot.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        } else {
            dot.animate().scaleX(0f).scaleY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).withEndAction(() -> dot.setVisibility(View.GONE)).start();
        }
    }

    // ═════════════ Медіа: відео, файли, контакти ═════════════

    /** Повідомлення прийшли вже після входу: вилітають з рядка (або вистрибують знизу по черзі зі свого боку). */
    private void popInMessages() {
        if (messagesRecyclerView == null) return;
        messagesRecyclerView.setAlpha(1f);
        messagesRecyclerView.setTranslationY(0f);
        messagesRecyclerView.post(() -> {
            // відкрили з рядка — бульбашки вилітають з його прев'ю
            if (DepthTransition.burst(this, messagesRecyclerView, true) >= 0) return;
            int n = messagesRecyclerView.getChildCount();
            int shown = 0;
            android.view.animation.Interpolator pop = com.linkup.linkupmobile.utils.Motion.POP;
            for (int i = n - 1; i >= 0 && shown < 10; i--, shown++) {
                View c = messagesRecyclerView.getChildAt(i);
                boolean mine = c.findViewById(R.id.cardAvatar) == null; // своє — праворуч
                c.setPivotX(mine ? c.getWidth() : 0);
                c.setPivotY(c.getHeight());
                c.setAlpha(0f);
                c.setScaleX(0.8f);
                c.setScaleY(0.8f);
                c.setTranslationY(dpToPx(14));
                c.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                        .setStartDelay(shown * 45L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(pop).start();
            }
        });
    }

    private void onEnterTransitionDone() {
        if (!transitionRunning) return;
        transitionRunning = false;
        Runnable r = afterTransition;
        afterTransition = null;
        if (r != null) r.run();
    }

    /** Відео у вбудованому плеєрі поверх чату. */
    public void playVideo(String url) {
        if (url == null) return;
        VoicePlayer.get().stop();
        android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);

        View overlay = findViewById(R.id.videoOverlay);
        VideoView vv = findViewById(R.id.videoView);
        View loading = findViewById(R.id.videoLoading);
        overlay.setVisibility(View.VISIBLE);
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
        loading.setVisibility(View.VISIBLE);

        android.widget.MediaController mc = new android.widget.MediaController(this);
        mc.setAnchorView(vv);
        vv.setMediaController(mc);
        vv.setVideoURI(Uri.parse(url));
        vv.setOnPreparedListener(mp -> {
            loading.setVisibility(View.GONE);
            vv.start();
            mc.show(2500);
        });
        vv.setOnCompletionListener(mp -> mc.show(0));
        vv.setOnErrorListener((mp, what, extra) -> {
            loading.setVisibility(View.GONE);
            Toast.makeText(this, L.t("Не вдалося відтворити відео"), Toast.LENGTH_SHORT).show();
            closeVideo();
            return true;
        });
        overlay.setOnClickListener(v -> { if (mc.isShowing()) mc.hide(); else mc.show(2500); });
        findViewById(R.id.btnCloseVideo).setOnClickListener(v -> closeVideo());
    }

    public void closeVideo() {
        View overlay = findViewById(R.id.videoOverlay);
        VideoView vv = findViewById(R.id.videoView);
        try { vv.stopPlayback(); } catch (Exception ignored) { }
        vv.setMediaController(null);
        overlay.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).withEndAction(() -> { overlay.setVisibility(View.GONE); videoBackHome(overlay); }).start();
    }

    /** Файл (або медіа) — у "Завантаження" через DownloadManager; якщо не вийшло — відкриваємо посилання. */
    public void openFile(String url, String name) {
        if (url == null) return;
        String fileName = name != null && !name.isEmpty()
                ? name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("^[.\\s]+", "")
                : android.webkit.URLUtil.guessFileName(url, null, null);
        try {
            android.app.DownloadManager dm = (android.app.DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            android.app.DownloadManager.Request req = new android.app.DownloadManager.Request(Uri.parse(url));
            req.setTitle(fileName);
            req.setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(android.os.Environment.DIRECTORY_DOWNLOADS, fileName);
            dm.enqueue(req);
            Toast.makeText(this, L.t("Завантажуємо «") + fileName + L.t("» у Завантаження"), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            if (!com.linkup.linkupmobile.utils.SafeLinks.open(this, url))
                Toast.makeText(this, L.t("Не вдалося відкрити файл"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Картка контакту → особистий чат із цією людиною. */
    public void openContact(String userId, String name, String avatar) {
        if (userId == null || userId.isEmpty()) return;
        if (userId.equals(currentUserId)) {
            Toast.makeText(this, L.t("Це ваш контакт 🙂"), Toast.LENGTH_SHORT).show();
            return;
        }
        chatRepository.findPrivateChat(currentUserId, userId, new ChatRepository.StringCallback() {
            @Override
            public void onResult(String id) {
                if (isFinishing() || isDestroyed()) return;
                Intent i = new Intent(ChatActivity.this, ChatActivity.class);
                i.putExtra("CHAT_ID", id);
                i.putExtra("CHAT_NAME", name);
                i.putExtra("CHAT_AVATAR", avatar);
                i.putExtra("CURRENT_USER_ID", currentUserId);
                i.putExtra("CHAT_TYPE", "private");
                i.putExtra("OTHER_USER_ID", userId);
                startActivity(i);
                if (Build.VERSION.SDK_INT >= 34) {
                    overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.lu_chat_enter, R.anim.lu_main_exit);
                } else {
                    //noinspection deprecation
                    overridePendingTransition(R.anim.lu_chat_enter, R.anim.lu_main_exit);
                }
            }

            @Override
            public void onError(String error) {
                if (error == null || (!error.contains("PRIVACY_MESSAGES") && !error.contains("ADMIN_INBOX_CLOSED")))
                    Toast.makeText(ChatActivity.this, L.t("Не вдалося відкрити чат"), Toast.LENGTH_SHORT).show();
            }
        });
    }


    /** Посилання-запрошення LinkUp у повідомленні — показуємо групу тут, а не відкриваємо Google Play. */
    @Override
    public void startActivity(Intent intent, android.os.Bundle options) {
        String code = intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null
                ? com.linkup.linkupmobile.utils.Invites.parse(intent.getData().toString()) : null;
        if (code != null) { JoinSheet.show(this, code, this::openJoined); return; }
        super.startActivity(intent, options);
    }

    private void openJoined(String id) {
        if (id == null || id.equals(chatId)) return;
        Intent i = new Intent(this, com.linkup.linkupmobile.ui.main.MainActivity.class);
        i.putExtra(com.linkup.linkupmobile.ui.main.MainActivity.EXTRA_OPEN_CHAT, id);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        super.startActivity(i, null);
    }

    @Override
    protected void onDestroy() {
        presenceHandler.removeCallbacksAndMessages(null);
        if (pinListenerOwner == this) { ChatRepository.setPinListener(null); pinListenerOwner = null; }
        // Голосове грає далі (керування — з міні-плеєра на головному); черга — знімок списку цього чату
        VoicePlayer vp = VoicePlayer.get();
        vp.clearUis();
        if (vp.queue() == chatQueue) {
            List<VoicePlayer.Track> tracks = new ArrayList<>();
            for (Message m : messageList) {
                VoicePlayer.Track t = MediaBinder.track(m, com.linkup.linkupmobile.data.api.MediaInfo.parse(m.getRaw()), isMine(m), chatId);
                if (t != null) tracks.add(t);
            }
            vp.setQueue(VoicePlayer.listQueue(tracks));
        }
        super.onDestroy();
    }
}
