package com.linkup.linkupmobile.ui.chat;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.DownloadManager;
import android.app.PictureInPictureParams;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.OvalShape;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ImageSpan;
import android.text.style.StyleSpan;
import android.transition.Transition;
import android.transition.TransitionListenerAdapter;
import android.util.Log;
import android.util.Pair;
import android.util.TypedValue;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.MediaController;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.cardview.widget.CardView;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.core.app.ActivityOptionsCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ContentInfoCompat;
import androidx.core.view.OneShotPreDrawListener;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsAnimationCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.github.chrisbanes.photoview.PhotoView;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.imageview.ShapeableImageView;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.transition.platform.MaterialContainerTransform;
import com.google.android.material.transition.platform.MaterialContainerTransformSharedElementCallback;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.call.CallManager;
import com.linkup.linkupmobile.data.api.ContentFormat;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.api.MediaUploader;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.Poll;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.data.model.Streak;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.Bots;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.LiveSync;
import com.linkup.linkupmobile.data.repository.Outbox;
import com.linkup.linkupmobile.data.repository.Polls;
import com.linkup.linkupmobile.data.repository.RealtimeManager;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.data.repository.VoiceText;
import com.linkup.linkupmobile.service.NotifCenter;
import com.linkup.linkupmobile.service.UploadNotif;
import com.linkup.linkupmobile.ui.ConceptTabBar;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.ui.adapters.MessageAdapter;
import com.linkup.linkupmobile.ui.auth.LoginActivity;
import com.linkup.linkupmobile.ui.custom.LuVector;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.ui.custom.ReportSheet;
import com.linkup.linkupmobile.ui.custom.StreakBadge;
import com.linkup.linkupmobile.ui.custom.TotemView;
import com.linkup.linkupmobile.ui.custom.Verified;
import com.linkup.linkupmobile.ui.custom.WaveformView;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.Accounts;
import com.linkup.linkupmobile.utils.AppPrefs;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Celebrations;
import com.linkup.linkupmobile.utils.ChatLook;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Drafts;
import com.linkup.linkupmobile.utils.EdgeToEdge;
import com.linkup.linkupmobile.utils.FirstUnread;
import com.linkup.linkupmobile.utils.GifShrink;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.HistoryPaging;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.Invites;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Moderation;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.MultiReply;
import com.linkup.linkupmobile.utils.NetState;
import com.linkup.linkupmobile.utils.NextUnread;
import com.linkup.linkupmobile.utils.OutboxQueue;
import com.linkup.linkupmobile.utils.Perf;
import com.linkup.linkupmobile.utils.RemoteConfig;
import com.linkup.linkupmobile.utils.SafeArea;
import com.linkup.linkupmobile.utils.SafeLinks;
import com.linkup.linkupmobile.utils.SecurityUtils;
import com.linkup.linkupmobile.utils.SessionManager;
import com.linkup.linkupmobile.utils.Spoiler;
import com.linkup.linkupmobile.utils.TransitionImageCache;
import com.linkup.linkupmobile.utils.UiSounds;
import com.linkup.linkupmobile.utils.VideoCompressor;
import com.linkup.linkupmobile.utils.theme.ThemeRuntime;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ChatActivity extends LuActivity implements FloatingPlayer.Host {

    // Перехід із головного: рядок чату розгортається у весь екран (container transform)
    public static final String SHARED_NAME = "lu_chat_container";
    public static final String EXTRA_SHARED = "SHARED_TRANSITION";
    public static final String EXTRA_START_COLOR = "SHARED_START_COLOR";
    private boolean sharedTransition = false;
    private boolean transitionRunning = false;
    private boolean depthTransition = false;
    private Runnable afterTransition;

    String chatId;
    private String chatName;
    private String chatAvatarUrl;
    String currentUserId;
    RecyclerView messagesRecyclerView;
    EditText inputMessage;
    private LinearLayout skeletonLayout;
    private ObjectAnimator skeletonAnimator;
    MessageAdapter messageAdapter;
    List<Message> messageList = new ArrayList<>();
    ChatRepository chatRepository;
    private View messageContextMenuOverlay;
    private View contextMenuDimBackground;
    private FrameLayout clonedMessageContainer;
    private View contextMenuPanel;
    private View currentSelectedMessageView;
    private float originalMessageY;
    private Message currentSelectedMessage = null;
    Message messageBeingEdited = null;
    private View editPreviewLayout;
    private TextView tvEditPreviewText;
    ImageView btnSend;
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
    private BottomSheetBehavior<View> bottomSheetBehavior;
    private ExtendedFloatingActionButton btnSendAttachments;
    private View photoPreviewOverlay;
    private PhotoView imgPreviewFull;
    private ImageView btnClosePreview;
    private AttachAdapter attachAdapter;
    private FloatingActionButton btnSendFromPreview;
    private Uri currentlyPreviewedUri;
    String otherUserId;
    private float startScale;
    private int startX;
    private int startY;
    private View currentThumbView;
    private ViewGroup cameraFullContainer;
    private CardView cameraTransitionCard;
    private PreviewView cameraFullPreview;
    private View cameraControlsOverlay;
    private View btnTakePhoto;
    private View btnTakePhotoInner;
    private ImageCapture imageCapture;
    private View currentCameraSourceView;
    public boolean isCameraExpanded = false;
    private RealtimeManager realtimeManager;
    String chatType; // private | group | channel | notes (з MainActivity)
    // Завантаження: мережа вже відповіла / уся історія завантажена / іде догрузка / що вже позначили прочитаним
    private boolean netLoaded, fullHistory, historyLoading;
    // Повідомлення вже показано з пам'яті (без скелета й повторної появи) / застосувати навіть під час анімації
    private boolean instantShown, applyNow;

    // ── Відповіді, пересилання, міні-плеєр ──
    private Message replyingTo;          // на яке повідомлення відповідаємо
    private String flightReplyId;        // відповідь для бульбашки, що зараз "летить" з поля вводу
    private String flightTempId;         // id бульбашки з черги (temp_q_<clientId>)
    private List<String> flightReplyIds; // ...і всі її цитати, якщо відповідь на кілька
    private MultiReply.Stack replyStack; // стопка цитат (відповідь на 2–5) або null
    private final Map<String, Message> replyStackMsgs = new HashMap<>();
    private LinearLayout replyStackBox;
    private String pendingJump;          // перейти до повідомлення, щойно довантажиться історія
    private MiniPlayer miniPlayer;
    /** Черга голосових цього чату: після одного — наступне нижче. */
    private final VoicePlayer.Queue chatQueue = new VoicePlayer.Queue() {
        @Override public VoicePlayer.Track next(VoicePlayer.Track after) { return step(after, 1); }
        @Override public VoicePlayer.Track prev(VoicePlayer.Track before) { return step(before, -1); }
        @Override public List<VoicePlayer.Track> all(VoicePlayer.Track like) {
            List<VoicePlayer.Track> out = new ArrayList<>();
            for (Message m : messageList) {
                VoicePlayer.Track t = MediaBinder.track(m, MediaInfo.parse(m.getRaw()), isMine(m), chatId);
                if (t != null && (like == null || t.voice == like.voice)) out.add(t);
            }
            return out;
        }
        private VoicePlayer.Track step(VoicePlayer.Track from, int dir) {
            int i = indexOfMessage(from.id);
            if (i < 0) return null;
            for (int j = i + dir; j >= 0 && j < messageList.size(); j += dir) {
                Message m = messageList.get(j);
                VoicePlayer.Track t = MediaBinder.track(m, MediaInfo.parse(m.getRaw()), isMine(m), chatId);
                if (t != null && t.voice == from.voice) return t;
            }
            return null;
        }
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
    private RecyclerView recyclerView;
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
        // Екран Edge-to-Edge
        EdgeToEdge.apply(this); // справжні відступи системних панелей

        sharedTransition = getIntent().getBooleanExtra(EXTRA_SHARED, false);
        if (sharedTransition) setupContainerTransform();

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        LuTheme.applyChatBackground(findViewById(R.id.chatRootLayout)); // фон чату з «Оформлення»
        setupGlass();
        if (sharedTransition) findViewById(android.R.id.content).setTransitionName(SHARED_NAME);
        depthTransition = !sharedTransition && getIntent().getBooleanExtra(DepthTransition.EXTRA, false);
        liveOpen = !depthTransition && !sharedTransition && savedInstanceState == null
                && DesignConcept.enabled(this) && DesignConcept.motion()
                && DepthTransition.hasBackdrop() && getIntent().hasExtra("lu_tab_rect");
        if (!depthTransition && !sharedTransition && Build.VERSION.SDK_INT >= 34
                && DesignConcept.enabled(this)) { // редизайн: звичайна сторінка — push / pop
            boolean m = DesignConcept.motion();
            // «живе» відкриття: вікно без системної анімації, чат виїжджає над знімком головного, поле росте з панелі вкладок
            if (liveOpen) overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0);
            else overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, m ? R.anim.lu_v2_push_in : 0, m ? R.anim.lu_v2_push_out : 0);
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, m ? R.anim.lu_v2_pop_in : 0, m ? R.anim.lu_v2_pop_out : 0);
        }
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
            OneShotPreDrawListener.add(findViewById(android.R.id.content), this::startPostponedEnterTransition);
            new Handler(Looper.getMainLooper()).postDelayed(this::startPostponedEnterTransition, 400); // страховка
            new Handler(Looper.getMainLooper()).postDelayed(this::onEnterTransitionDone, 1200); // якщо анімацію перервали
        }

        // Ініціалізація
        SessionManager sessionManager = new SessionManager(this);
        chatRepository = new ChatRepository();

        // Дані з Intent
        chatId = getIntent().getStringExtra("CHAT_ID");
        chatName = getIntent().getStringExtra("CHAT_NAME");
        chatAvatarUrl = getIntent().getStringExtra("CHAT_AVATAR");
        otherUserId = getIntent().getStringExtra("OTHER_USER_ID");
        currentUserId = getIntent().getStringExtra("CURRENT_USER_ID");
        chatType = getIntent().getStringExtra("CHAT_TYPE");
        if (currentUserId == null || currentUserId.isEmpty()) currentUserId = EdgeClient.getMyUserId();

        if (currentUserId == null && sessionManager.getCurrentUser() != null) {
            currentUserId = sessionManager.getCurrentUser().getId();
        }

        // UI
        initViews();
        TextView tvHeaderName = findViewById(R.id.chatHeaderName);
        ImageView ivHeaderAvatar = findViewById(R.id.chatHeaderAvatar);

        // Ім'я й прізвище зашифровані окремо
        if (chatName != null && chatName.contains(" ")) {
            String[] parts = chatName.split(" ");
            StringBuilder decryptedFullName = new StringBuilder();

            for (String part : parts) {
                try {
                    if (part.length() > 10) { // Схоже на зашифрований блок
                        String dec = SecurityUtils.decrypt(part);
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
                String dec = SecurityUtils.decrypt(chatName);
                if (dec != null) chatName = dec;
            } catch (Exception e) {}
        }

        tvHeaderName.setText(chatName != null ? chatName : L.t("Чат"));

        // Пошук профілю (якщо otherUserId все ще null)
        boolean isGlobalChat = "00000000-0000-0000-0000-000000000000".equals(chatId);
        boolean isPersonalChat = chatType == null || "private".equals(chatType);
        if (!isGlobalChat && isPersonalChat) {
            if (otherUserId == null && chatId != null) {
                // Спробуємо отримати останнє повідомлення, щоб витягнути ID відправника
                chatRepository.getChatMessages(chatId, 30, new ChatRepository.LoadMessagesCallback() {
                    @Override
                    public void onSuccess(List<Message> messages) {
                        for (Message m : messages) {
                            if (!m.getSenderId().equals(currentUserId)) {
                                otherUserId = m.getSenderId();
                                loadUserProfile(otherUserId, tvHeaderName, ivHeaderAvatar);
                                break;
                            }
                        }
                    }
                    @Override public void onError(String m) { Log.e("ChatActivity", "Msg load fail: " + m); }
                });
            } else if (otherUserId != null) {
                loadUserProfile(otherUserId, tvHeaderName, ivHeaderAvatar);
            }
        }

        // Realtime (спрощений блок)
        // Нові повідомлення — опитуванням Edge Function messages/list (як на десктопі)
        UiSounds.warmUp(this);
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

                // Текст уже розшифровано на сервері

                // У фото текст не показуємо
                // Це гарантує, що адаптер намалює тільки картинку без зайвих підписів.
                if (imageUrl != null && !imageUrl.isEmpty()) {
                    content = null;
                }

                // Створюємо об'єкт повідомлення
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

                // На своє місце за серверним часом; униз прокручує лише «прилипання» (якщо користувач унизу)
                if (messageAdapter != null) insertByTime(finalMessage);
                if (finalMessage.getSenderId() != null && !finalMessage.getSenderId().equals(currentUserId) && hasWindowFocus())
                    UiSounds.play(this, UiSounds.RECEIVE);
            });
        });
        // Власне повідомлення повернулося із сервера — серверний id і час замість локальних
        realtimeManager.setOwnListener(m -> runOnUiThread(() -> adoptOwn(m)));
        // Нові повідомлення бота — вже з кнопками; кожне друге коло — кнопки, що змінились
        realtimeManager.setGate(this::holdForKeyboards);
        realtimeManager.setTick(round -> { if (round % 2 == 0) pollKeyboards(); refreshPolls(); });
        Polls.addListener(pollListener);

        // Решта ініціалізацій
        initContextMenuViews();
        initUserProfileViews();
        setupInsets();
        if (liveOpen) {
            View dv = getWindow().getDecorView();
            liveOldBg = DepthTransition.prepareLiveOpen(this); // з першого кадру: головний під чатом, чат за краєм
            OneShotPreDrawListener.add(dv, this::runLiveOpen);
        }
        setupBackButton();
        startBackgroundBlobsAnimation();
        LinearLayoutManager messagesLm = new LinearLayoutManager(this) {
            // на час польоту список зсунуто вниз на висоту нового рядка — вгорі мають бути готові рядки, а не порожнеча
            @Override protected void calculateExtraLayoutSpace(@NonNull RecyclerView.State state, @NonNull int[] extra) {
                super.calculateExtraLayoutSpace(state, extra);
                if (flightActive) extra[0] = Math.max(extra[0], flightRoom);
            }
        };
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
        new ItemTouchHelper(new ReplySwipe(this, new ReplySwipe.Host() {
            @Override public boolean canReply(int pos) {
                if (pos < 0 || pos >= messageList.size()) return false;
                if (messageAdapter != null && messageAdapter.isPicking()) return false; // у режимі вибору свайп не відповідає
                Message m = messageList.get(pos);
                String raw = m.getRaw();
                return m.getId() != null && !m.getId().startsWith("temp_") && (raw == null || !raw.startsWith("CALL:") && !raw.startsWith("SECRET_TTL:"));
            }
            @Override public void reply(int pos) { if (pos >= 0 && pos < messageList.size()) startReply(messageList.get(pos)); }
        })).attachToRecyclerView(messagesRecyclerView);
        setupOffline();
        setupNextUnread();
        setupMiniPlayer();
        VoicePlayer.get().setQueue(chatQueue);
        // відкрили з міні-плеєра на головному — до повідомлення, що грає
        final String jumpTo = getIntent().getStringExtra("JUMP_TO");
        if (jumpTo != null) messagesRecyclerView.postDelayed(() -> { if (!isFinishing()) jumpToMessage(jumpTo); }, 900); // розмір списку не залежить від вмісту — без зайвих перерахунків розмітки
        messagesRecyclerView.setItemViewCacheSize(Perf.isLowEnd(this) ? 4 : 12);
        // Догорнули майже до верху — догружаємо всю історію (спершу вантажимо лише останні TAIL)
        messagesRecyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy >= 0 || fullHistory || historyLoading || !netLoaded || messageList.size() < ChatRepository.TAIL) return;
                if (((LinearLayoutManager) rv.getLayoutManager()).findFirstVisibleItemPosition() <= 8) loadOlderPage();
            }
        });
        loadMessagesFromDatabase(false);
    }

    // Допоміжний метод (додай його в клас ChatActivity)
    private void loadUserProfile(String userId, TextView tvName, ImageView ivAvatar) {
        checkBlocked();
        SettingsRepository.cachedProfile("get", r -> {
            JsonObject u = EdgeClient.obj(r, "user");
            if (u == null || isFinishing() || isDestroyed()) return;
            String first = EdgeClient.str(u, "firstName");
            String last = EdgeClient.str(u, "lastName");
            String full = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
            if (!full.isEmpty() && !"null".equals(full)) chatName = full;
            String av = EdgeClient.str(u, "avatar_url");
            if (av != null && !av.isEmpty()) chatAvatarUrl = av;
            // Premium-оформлення імені (градієнт, шрифт, емодзі, значок) — як у шапці чату на десктопі
            ProfileDecor.decorateName(tvName, chatName,
                    ProfileStyle.from(u.get("profile_style")),
                    EdgeClient.bool(u, "premium"),
                    LuFont.extrabold(),
                    getColor(R.color.lu_text_primary));
            if (botPartner()) markBotName();
            bindHeaderAvatar(ivAvatar, chatAvatarUrl, chatName);
            // День народження співрозмовника — конфеті раз на день у цьому чаті (якщо сервер дав дату)
            String birth = EdgeClient.str(u, "birthday");
            if (birth == null) birth = EdgeClient.str(u, "birthDate");
            Celebrations.onPartnerProfile(this, chatId != null ? chatId : userId, chatName, birth);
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
        // Основні UI елементи
        messagesRecyclerView = findViewById(R.id.messagesRecyclerView);
        inputMessage = findViewById(R.id.inputMessage);
        setupSpoilerAction();
        skeletonLayout = findViewById(R.id.skeletonLayout);
        btnSend = findViewById(R.id.btnSend);
        ImageView btnAttach = findViewById(R.id.btnAttach);

        // Хедер чату
        TextView tvHeaderName = findViewById(R.id.chatHeaderName);
        ImageView ivHeaderAvatar = findViewById(R.id.chatHeaderAvatar);
        TextView tvHeaderSubtitle = findViewById(R.id.chatHeaderSubtitle);
        View statusDotContainer = findViewById(R.id.chatStatusDotContainer);

        setupChatHeader(tvHeaderName, ivHeaderAvatar, tvHeaderSubtitle, statusDotContainer);

        // Меню вкладень та BottomSheet
        attachmentMenuLayout = findViewById(R.id.attachmentMenuLayout);
        btnSendAttachments = findViewById(R.id.btnSendAttachments);
        if (btnSendAttachments != null) btnSendAttachments.setContentDescription(L.t("Надіслати вибрані"));
        attachmentDimBackground = findViewById(R.id.attachmentDimBackground);
        attachmentRecyclerView = findViewById(R.id.attachmentRecyclerView);
        tvEmptyGallery = findViewById(R.id.tvEmptyGallery);

        setupBottomSheetLogic();

        // Фото-прев'ю та Камера
        photoPreviewOverlay = findViewById(R.id.photoPreviewOverlay);
        imgPreviewFull = findViewById(R.id.imgPreviewFull);
        btnClosePreview = findViewById(R.id.btnClosePreview);
        cameraFullContainer = findViewById(R.id.cameraFullContainer);
        cameraFullPreview = findViewById(R.id.cameraFullPreview);
        cameraControlsOverlay = findViewById(R.id.cameraControlsOverlay);
        btnTakePhoto = findViewById(R.id.btnTakePhoto);
        if (btnTakePhoto != null) btnTakePhoto.setContentDescription(L.t("Зробити фото"));
        btnTakePhotoInner = findViewById(R.id.btnTakePhotoInner);

        // Налаштування Grid для галереї
        StaggeredGridLayoutManager layoutManager =
                new StaggeredGridLayoutManager(3, StaggeredGridLayoutManager.VERTICAL);
        layoutManager.setGapStrategy(StaggeredGridLayoutManager.GAP_HANDLING_NONE);
        attachmentRecyclerView.setLayoutManager(layoutManager);

        // Слухачі подій

        btnClosePreview.setOnClickListener(v -> closePhotoPreview());
        photoPreviewOverlay.setOnClickListener(v -> closePhotoPreview());
        btnTakePhoto.setOnClickListener(v -> takePhoto());
        attachmentDimBackground.setOnClickListener(v -> toggleAttachmentMenu());

        // Клік по скріпці
        btnAttach.setOnClickListener(v -> openAttachSheet());

        btnSendFromPreview = findViewById(R.id.btnSendFromPreview);
        if (btnSendFromPreview != null) btnSendFromPreview.setContentDescription(L.t("Надіслати"));

        if (btnSendFromPreview != null) {
            btnSendFromPreview.setOnClickListener(v -> {
                if (currentlyPreviewedUri != null) {
                    // Анімація натискання (мікро-відгук)
                    v.animate().scaleX(0.8f).scaleY(0.8f).setDuration(100).withEndAction(() -> {
                        v.animate().scaleX(1f).scaleY(1f).setDuration(100).start();

                        // Відправляємо фотку
                        sendPhotoMessage(currentlyPreviewedUri);

                        // Закриваємо прев'ю
                        closePhotoPreview();

                        // Скидаємо вибрані фотки в адаптері та закриваємо меню
                        if (attachAdapter != null) {
                            attachAdapter.getSelectedPhotos().clear();
                            attachAdapter.notifyDataSetChanged();
                            updateAttachmentSendButton(0);
                        }
                        if (bottomSheetBehavior != null) {
                            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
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
            boolean sq = ThemeRuntime.isConcept() && iv instanceof ShapeableImageView;
            if (sq) DesignConcept.squircle((ShapeableImageView) iv);
            iv.setImageResource(sq ? R.drawable.lu_avatar_notes_sq : R.drawable.lu_avatar_notes);
            return;
        }
        boolean v3 = ThemeRuntime.isConcept();
        if (v3 && iv instanceof ShapeableImageView)
            DesignConcept.squircle((ShapeableImageView) iv);
        if (url != null && !url.isEmpty() && v3) { // v3: поки / якщо фото не завантажилось — приглушена заглушка з літерою
            Drawable fill = DesignConcept.avatarFill(name);
            String n = name != null ? name.trim() : "";
            if (!n.isEmpty() && letter != null) {
                letter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                letter.setVisibility(View.VISIBLE);
            }
            Glide.with(this).load(Img.avatar(url)).placeholder(fill).error(fill).transform(AvatarCrop.square())
                    .listener(new RequestListener<Drawable>() {
                        @Override public boolean onLoadFailed(GlideException e, Object m,
                                @NonNull Target<Drawable> t, boolean f) { return false; }
                        @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                                Target<Drawable> t,
                                @NonNull DataSource s, boolean f) {
                            if (letter != null) letter.setVisibility(View.GONE);
                            return false;
                        }
                    }).into(iv);
        } else if (url != null && !url.isEmpty()) {
            Glide.with(this).load(Img.avatar(url)).placeholder(R.drawable.lu_avatar_placeholder).transform(AvatarCrop.get()).into(iv);
        } else {
            if (v3) iv.setImageDrawable(DesignConcept.avatarFill(name));
            else iv.setImageResource(R.drawable.lu_avatar_placeholder);
            String n = name != null ? name.trim() : "";
            if (!n.isEmpty() && letter != null) {
                letter.setText(n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase());
                letter.setVisibility(View.VISIBLE);
            }
        }
    }

    private void setupBottomSheetLogic() {
        bottomSheetBehavior = BottomSheetBehavior.from(attachmentMenuLayout);
        bottomSheetBehavior.setHideable(true);
        bottomSheetBehavior.setPeekHeight((int) dpToPx(400));
        bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
        bottomSheetBehavior.setSkipCollapsed(false);

        bottomSheetBehavior.addBottomSheetCallback(new BottomSheetBehavior.BottomSheetCallback() {
            @Override
            public void onStateChanged(@NonNull View bottomSheet, int newState) {
                if (newState == BottomSheetBehavior.STATE_HIDDEN) {
                    attachmentDimBackground.setVisibility(View.GONE);
                    if (btnSendAttachments.getVisibility() == View.VISIBLE) {
                        btnSendAttachments.setVisibility(View.GONE);
                    }
                    // Скидаємо стан іконки скріпки, якщо закрили свайпом
                    isAttachmentMenuOpen = false;
                    findViewById(R.id.btnAttach).animate().rotation(0f).setDuration(Motion.SLOW).start();
                    stopAttachCamera();
                } else {
                    attachmentDimBackground.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onSlide(@NonNull View bottomSheet, float slideOffset) {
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

        List<Uri> selectedPhotos = new ArrayList<>(attachAdapter.getSelectedPhotos());
        if (selectedPhotos.isEmpty()) return;

        inputMessage.setText(""); // Очищаємо поле

        // Миттєво чистимо UI вибору
        attachAdapter.getSelectedPhotos().clear();
        attachAdapter.notifyDataSetChanged();
        updateAttachmentSendButton(0);
        toggleAttachmentMenu();

        SimpleDateFormat sdf = new SimpleDateFormat("HH:mm", Locale.getDefault());

        for (Uri photoUri : selectedPhotos) {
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
                cur.setRaw(fullText); // звідси беруть текст цитата, пересилання й нотатки — без цього йшов старий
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

            flightFrom = SendMorph.Start.of(inputMessage, findViewById(R.id.inputCapsule));
            SendMorph.launchPlane(this, btnSend);
            SendMorph.fadeHint(inputMessage);
            btnSend.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            // Очищаємо поле вводу одразу, не чекаючи відповіді
            inputMessage.setText("");
            final List<String> replyIds = takeReplyIds();
            final String replyId = replyIds.isEmpty() ? null : replyIds.get(0);
            // Кожен шматок (до 4000 символів) — у чергу: без мережі він лишається в чаті з годинником
            // і піде сам, щойно мережа повернеться (у порядку написання; clientId — без дублів)
            if (chatId == null && otherUserId == null) {
                inputMessage.setText(fullText); // нікуди надсилати — текст лишається в полі
                Toast.makeText(this, L.t("Чат не визначено"), Toast.LENGTH_SHORT).show();
                return;
            }
            List<String> chunks = splitTextIntoChunks(fullText, 4000);
            boolean undo = AppPrefs.bool(this, PREF_UNDO_SEND, true);
            List<String> sent = new ArrayList<>();
            for (int k = 0; k < chunks.size(); k++) {
                OutboxQueue.Item q = Outbox.enqueue(
                        chatId, chatId == null ? otherUserId : null, chunks.get(k), k == 0 ? replyId : null, k == 0 ? replyIds : null);
                sent.add(q.clientId);
                flightTempId = OutboxQueue.tempId(q.clientId);
                flightReplyId = k == 0 ? replyId : null;
                flightReplyIds = k == 0 && replyIds.size() >= 2 ? replyIds : null;
                animateMessageFlight(chunks.get(k));
            }
            flightFrom = null;
            if (undo) offerUndo(sent, fullText);
        }
    }

    // Скасування надсилання (5 секунд)

    /** Вимикач у Налаштуваннях → Сповіщення → «У застосунку». */
    public static final String PREF_UNDO_SEND = "undo_send";

    // «Скасувати» живе в самому полі вводу: після відправки воно порожнє, тож кнопка нічого не закриває.
    // Заливка кнопки тане — видно, скільки лишилось. Повідомлення тим часом уже летить — скасування його відкликає.
    private TextView undoPill;
    private ValueAnimator undoLeft;
    private List<String> undoIds;
    private final Runnable undoHide = this::hideUndo;

    /** Бульбашки, які realtime «впізнав» раніше за відповідь сервера: clientId → id на сервері. */
    private final Map<String, String> adoptedIds = new HashMap<>();

    /** «Скасувати» 5 секунд: прибираємо повідомлення (і в співрозмовника) й повертаємо текст у поле. */
    private void offerUndo(List<String> clientIds, String text) {
        LinearLayout capsule = findViewById(R.id.inputCapsule);
        if (capsule == null) return;
        if (undoPill == null) {
            int accent = LuTheme.accent(this);
            undoPill = new TextView(this);
            undoPill.setTextSize(13f);
            undoPill.setTypeface(LuFont.semibold());
            undoPill.setTextColor(accent);
            undoPill.setSingleLine(true);
            undoPill.setGravity(Gravity.CENTER);
            undoPill.setPadding((int) dpToPx(12), 0, (int) dpToPx(12), 0);
            undoPill.setContentDescription(L.t("Скасувати"));
            GradientDrawable base = new GradientDrawable();
            base.setCornerRadius(dpToPx(12));
            base.setColor((accent & 0x00FFFFFF) | 0x14000000);
            ColorDrawable left = new ColorDrawable((accent & 0x00FFFFFF) | 0x24000000);
            undoPill.setBackground(new LayerDrawable(new Drawable[]{base,
                    new ClipDrawable(left, Gravity.START, ClipDrawable.HORIZONTAL)}));
            undoPill.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dpToPx(12)); }
            });
            undoPill.setClipToOutline(true);
            undoPill.setOnClickListener(v -> undoClicked());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, (int) dpToPx(34));
            lp.setMarginEnd((int) dpToPx(4));
            lp.gravity = Gravity.CENTER_VERTICAL; // за нижнім краєм його тягнуло б до базової лінії тексту
            capsule.addView(undoPill, lp);
            // почали писати далі — кнопка стискається до стрілки, щоб не забирати місце в тексту
            inputMessage.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence c, int a, int b, int n) { }
                @Override public void onTextChanged(CharSequence c, int a, int b, int n) { }
                @Override public void afterTextChanged(Editable e) { undoLabel(e.length() == 0); }
            });
        }
        undoIds = new ArrayList<>(clientIds);
        undoPill.setTag(text);
        undoLabel(true);
        undoPill.removeCallbacks(undoHide);
        undoPill.animate().cancel();
        undoPill.setVisibility(View.VISIBLE);
        undoPill.setAlpha(0f);
        undoPill.setScaleX(0.8f);
        undoPill.setScaleY(0.8f);
        undoPill.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(260).setDuration(Motion.NORMAL)
                .setInterpolator(Motion.POP).start(); // коли бульбашка вже відлетіла з поля
        if (undoLeft != null) undoLeft.cancel();
        Drawable fill = ((LayerDrawable) undoPill.getBackground()).getDrawable(1);
        fill.setLevel(10000);
        undoLeft = ValueAnimator.ofInt(10000, 0);
        undoLeft.setDuration(OutboxQueue.undoMs);
        undoLeft.setInterpolator(new LinearInterpolator());
        undoLeft.addUpdateListener(an -> fill.setLevel((int) an.getAnimatedValue()));
        undoLeft.start();
        undoPill.postDelayed(undoHide, OutboxQueue.undoMs);
    }

    private void undoLabel(boolean full) {
        if (undoPill != null) undoPill.setText(full ? L.t("Скасувати") : "↩");
    }

    private void undoClicked() {
        List<String> ids = undoIds;
        Object text = undoPill != null ? undoPill.getTag() : null;
        hideUndo();
        if (ids == null) return;
        for (String id : ids) {
            Outbox.undo(id);
            dropBubble(OutboxQueue.tempId(id));
            dropBubble(adoptedIds.get(id));
        }
        updateEmptyState();
        // текст — назад у поле (якщо там уже не почали писати нове)
        if (text instanceof String && (inputMessage.getText() == null || inputMessage.getText().length() == 0)) {
            inputMessage.setText((String) text);
            inputMessage.setSelection(inputMessage.getText().length());
        }
    }

    private void dropBubble(String id) {
        if (id == null || messageAdapter == null) return;
        for (int i = messageList.size() - 1; i >= 0; i--)
            if (id.equals(messageList.get(i).getId())) { messageList.remove(i); messageAdapter.notifyItemRemoved(i); }
    }

    /** Не надіслалось — у бульбашки свої «Повторити» й «Видалити», плашку прибираємо. */
    private void dismissUndo(String clientId) {
        if (undoIds != null && clientId != null && undoIds.contains(clientId)) hideUndo();
    }

    private void hideUndo() {
        undoIds = null;
        if (undoLeft != null) { undoLeft.cancel(); undoLeft = null; }
        if (undoPill == null || undoPill.getVisibility() != View.VISIBLE) return;
        undoPill.removeCallbacks(undoHide);
        undoPill.animate().cancel();
        undoPill.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setStartDelay(0).setDuration(Motion.FAST)
                .withEndAction(() -> { if (undoPill != null && undoIds == null) undoPill.setVisibility(View.GONE); }).start();
    }

    private List<String> splitTextIntoChunks(String text, int chunkSize) {
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < text.length(); i += chunkSize) {
            chunks.add(text.substring(i, Math.min(text.length(), i + chunkSize)));
        }
        return chunks;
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

    // Відкриття фото: з галереї (photoUri) або вже надісланого (imageUrl)
    private void startPhotoTransition(String imageUrl, Uri photoUri, View sourceView) {
        currentThumbView = sourceView;

        // Попередню анімацію кнопки скасовуємо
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
                    .setDuration(Motion.SLOW)
                    .setInterpolator(Motion.POP)
                    .withLayer()
                    .start();

            ObjectAnimator bgAnim = ObjectAnimator.ofInt(photoPreviewOverlay.getBackground(), "alpha", 0, 240);
            bgAnim.setDuration(Motion.SLOW);
            bgAnim.start();

            btnClosePreview.animate().alpha(1f).setDuration(Motion.NORMAL).setStartDelay(150).start();

            // Кнопка надсилання — лише для фото з галереї
            if (photoUri != null && btnSendFromPreview != null) {
                btnSendFromPreview.setVisibility(View.VISIBLE);
                btnSendFromPreview.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .alpha(1f)
                        .setDuration(Motion.SLOW)
                        .setStartDelay(200)
                        .setInterpolator(Motion.POP)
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

        btnClosePreview.animate().alpha(0f).setDuration(Motion.FAST).start();
        animateBackgroundBlur(false);

        ObjectAnimator bgAnim = ObjectAnimator.ofInt(photoPreviewOverlay.getBackground(), "alpha", photoPreviewOverlay.getBackground().getAlpha(), 0);
        bgAnim.setDuration(Motion.NORMAL);
        bgAnim.start();

        // Анімацію кнопки зупиняємо до закриття
        if (btnSendFromPreview != null && btnSendFromPreview.getVisibility() == View.VISIBLE) {
            btnSendFromPreview.animate().cancel();
            btnSendFromPreview.animate()
                    .scaleX(0f)
                    .scaleY(0f)
                    .alpha(0f)
                    .setDuration(Motion.NORMAL)
                    .setInterpolator(new AccelerateInterpolator())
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

            currentThumbView.animate().alpha(1f).setDuration(Motion.FAST).setStartDelay(100).start();

            imgPreviewFull.animate()
                    .translationX(targetX)
                    .translationY(targetY)
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .alpha(0f)
                    .setDuration(Motion.NORMAL)
                    .setInterpolator(new AccelerateDecelerateInterpolator())
                    .withLayer()
                    .withEndAction(this::resetPreviewState)
                    .start();
        } else {
            imgPreviewFull.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(Motion.NORMAL)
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

    void loadMessagesFromDatabase(boolean isSilentArg) {
        // Перевірка безпеки
        if (chatId == null || currentUserId == null) {
            Log.e("ChatActivity", "loadMessages: chatId або currentUserId is NULL");
            return;
        }
        // Є в пам'яті — показуємо одразу (ще до кінця анімації відкриття), мережа лише тихо оновить
        final List<Message> memo = !isSilentArg && messageList.isEmpty() ? ChatRepository.memo(chatId) : null;
        final boolean isSilent = isSilentArg || (memo != null && !memo.isEmpty());

        // Анімація (Скелетон)
        if (!isSilent && !transitionRunning) {
            if (skeletonLayout != null) skeletonLayout.setVisibility(View.VISIBLE);
            if (messagesRecyclerView != null) messagesRecyclerView.setVisibility(View.INVISIBLE);

            if (skeletonLayout != null) {
                skeletonAnimator = ObjectAnimator.ofFloat(skeletonLayout, View.ALPHA, 1f, 0.4f);
                skeletonAnimator.setDuration(600);
                skeletonAnimator.setRepeatCount(ValueAnimator.INFINITE);
                skeletonAnimator.setRepeatMode(ValueAnimator.REVERSE);
                skeletonAnimator.start();
            }
        }

        // Спершу — збережене (миттєво), потім мережа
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
                        messagesRecyclerView.animate().alpha(1f).translationY(0f).setDuration(Motion.SLOW)
                                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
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

                // Очищення та оновлення списку
                final List<String> oldKeys = new ArrayList<>(), oldSigs = new ArrayList<>();
                for (Message m : messageList) {
                    oldKeys.add(String.valueOf(m.getId()));
                    oldSigs.add(messageSig(m));
                }
                boolean wasAtBottom = messagesRecyclerView == null || !messagesRecyclerView.canScrollVertically(1);
                // медіа, що ще вантажаться, лишаються в кінці (інакше альбом "розсипається", поки летить решта)
                final List<Message> keepTemps = new ArrayList<>();
                for (Message m : messageList) if (m.getId() != null && pendingTemps.contains(m.getId())) keepTemps.add(m);
                // довантажене старше (частинами) лишається: фонове оновлення приносить лише хвіст
                final List<Message> keepOlder = HistoryPaging.keepOlder(messageList, messages, !fullHistory);
                messageList.clear();
                messageList.addAll(keepOlder);
                if (messages != null) {
                    for (Message m : messages) {
                        String mid = m.getId();
                        if (mid != null && mid.startsWith("temp_q_")) continue; // черга додасться нижче, свіжа
                        if (mid != null && pendingDeletes.contains(mid)) continue; // сервер ще не підтвердив видалення
                        String pe = mid != null ? pendingEdits.get(mid) : null;
                        if (pe != null) { m.setContent(pe); m.setRaw(pe); m.setEdited(true); }
                        String pr = mid != null ? pendingRaw.get(mid) : null;
                        if (pr != null) {
                            m.setRaw(pr);
                            m.setContent(ContentFormat.caption(pr));
                            m.setEdited(true);
                        }
                        messageList.add(m);
                    }
                    if (realtimeManager != null) realtimeManager.markSeen(messages);
                }
                messageList.addAll(keepTemps);
                appendQueued(); // ненадіслане з черги — в кінці, як і було написано

                // Налаштування адаптера
                if (messageAdapter == null) {
                    ensureAdapter();
                } else {
                    // Адаптер уже є — оновлюємо лише те, що змінилось
                    final List<String> newKeys = new ArrayList<>(), newSigs = new ArrayList<>();
                    for (Message m : messageList) {
                        newKeys.add(String.valueOf(m.getId()));
                        newSigs.add(messageSig(m));
                    }
                    DiffUtil.calculateDiff(new DiffUtil.Callback() {
                        @Override public int getOldListSize() { return oldKeys.size(); }
                        @Override public int getNewListSize() { return newKeys.size(); }
                        @Override public boolean areItemsTheSame(int o, int n) { return oldKeys.get(o).equals(newKeys.get(n)); }
                        @Override public boolean areContentsTheSame(int o, int n) { return oldSigs.get(o).equals(newSigs.get(n)); }
                    }, false).dispatchUpdatesTo(messageAdapter);
                }

                // Скрол до низу (якщо не гортали історію)
                if (messagesRecyclerView != null && !messageList.isEmpty() && (!isSilent || wasAtBottom)) {
                    // Скролимо до останнього елемента
                    messagesRecyclerView.scrollToPosition(messageList.size() - 1);
                }

                // 5½. Перше відкриття з мережі — до першого непрочитаного (з роздільником над ним)
                if (netLoaded) jumpToFirstUnread();

                // Помічаємо як прочитані (лише коли з'явилось нове)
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
                // без мережі й без збереженого — порожній чат, але з чергою (написане не губиться)
                if (messageAdapter == null && !Outbox.forChat(chatId, otherUserId).isEmpty())
                    onSuccess(new ArrayList<>());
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

    /** Адаптер списку повідомлень (один раз на екран). */
    private void ensureAdapter() {
        if (messageAdapter != null) return;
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
    }

    /** Сервер не знає «before» — тоді частинами не вийде, вантажимо всю історію (як раніше). */
    private boolean pagingUnsupported;

    /**
     * Догорнули до верху — наступна порція старших (HistoryPaging.PAGE) над тим, що вже видно;
     * позиція прокрутки не стрибає. Дійшли до початку чату — fullHistory.
     */
    private void loadOlderPage() {
        if (historyLoading || fullHistory || chatId == null) return;
        if (pagingUnsupported) { loadFullHistory(); return; }
        final Message oldest = HistoryPaging.oldest(messageList);
        if (oldest == null) return;
        final long cursorMs = HistoryPaging.ms(oldest);
        final int want = HistoryPaging.PAGE;
        historyLoading = true;
        chatRepository.getOlderMessages(chatId, oldest.getCreatedAt(), want, new ChatRepository.LoadMessagesCallback() {
            @Override
            public void onSuccess(List<Message> page) {
                historyLoading = false;
                if (isFinishing() || isDestroyed() || messageAdapter == null) return;
                HistoryPaging.Page p =
                        HistoryPaging.accept(page, messageList, cursorMs, want);
                if (p.serverIgnoredBefore) { // старий сервер — одразу вся історія
                    pagingUnsupported = true;
                    loadFullHistory();
                    return;
                }
                if (p.reachedStart) fullHistory = true;
                if (p.fresh.isEmpty()) return;
                LinearLayoutManager lm = (LinearLayoutManager) messagesRecyclerView.getLayoutManager();
                int first = lm != null ? lm.findFirstVisibleItemPosition() : RecyclerView.NO_POSITION;
                View fv = lm != null ? lm.findViewByPosition(first) : null;
                int off = fv != null ? fv.getTop() - messagesRecyclerView.getPaddingTop() : 0;
                messageList.addAll(0, p.fresh);
                if (realtimeManager != null) realtimeManager.markSeen(p.fresh);
                messageAdapter.notifyItemRangeInserted(0, p.fresh.size());
                if (p.fresh.size() < messageList.size()) messageAdapter.notifyItemChanged(p.fresh.size(), "GROUP"); // межа порцій: аватар/хвостик
                if (lm != null && first != RecyclerView.NO_POSITION)
                    lm.scrollToPositionWithOffset(first + p.fresh.size(), off);
            }

            @Override
            public void onError(String message) {
                historyLoading = false; // спробуємо ще, коли знову догорнуть
            }
        });
    }

    // Відкриття з першого непрочитаного

    private UnreadDivider unreadDivider;
    private boolean unreadJumpDone;

    /** Раз на відкриття: скільки було непрочитаних (з головного) → прокрутити до першого й позначити роздільником. */
    private void jumpToFirstUnread() {
        if (unreadJumpDone || messageAdapter == null || getIntent().getStringExtra("JUMP_TO") != null) return;
        unreadJumpDone = true;
        int unread = getIntent().getIntExtra("UNREAD", 0);
        final int idx = FirstUnread.index(messageList, currentUserId, unread);
        if (idx < 0) return;
        if (unreadDivider == null) {
            unreadDivider = new UnreadDivider(this, messageList);
            messagesRecyclerView.addItemDecoration(unreadDivider);
        }
        unreadDivider.setMessage(messageList.get(idx).getId());
        messagesRecyclerView.invalidateItemDecorations();
        // усе непрочитане й так влазить на екран унизу — гортати не треба, лише роздільник
        LinearLayoutManager lm = (LinearLayoutManager) messagesRecyclerView.getLayoutManager();
        int firstVisible = lm != null ? lm.findFirstCompletelyVisibleItemPosition() : RecyclerView.NO_POSITION;
        if (lm == null || (firstVisible != RecyclerView.NO_POSITION && firstVisible <= idx)) return;
        stickBottom = false; // не тягнути вниз, поки людина читає
        messagesRecyclerView.post(() -> lm.scrollToPositionWithOffset(idx, (int) dpToPx(44)));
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

    private String lookSig;

    /** Оформлення цього чату (тло й колір своїх бульбашок) — з «Профіль співрозмовника» → «Оформлення». */
    public void applyChatLook() {
        ChatLook.enter(this, chatId);
        String back = ChatLook.back(this, chatId);
        int bubble = ChatLook.bubble(this, chatId);
        String sig = back + "|" + bubble;
        if (sig.equals(lookSig)) return;
        boolean first = lookSig == null;
        lookSig = sig;
        if (messagesRecyclerView != null) messagesRecyclerView.setBackground(ChatLook.backDrawable(this, back));
        if (!first && messageAdapter != null) messageAdapter.notifyDataSetChanged();
    }

    @Override
    protected void onResume() {
        super.onResume();
        visibleChatId = chatId;
        applyChatLook();
        NotifCenter.clear(this, chatId);
        VoicePlayer.get().setQueue(chatQueue); // повернулись у цей чат — черга знову звідси
        presenceHandler.removeCallbacks(presenceTick);
        // онлайн співрозмовника — після історії: messages/sync важкий і не має гальмувати відкриття чату
        presenceHandler.postDelayed(presenceTick, 2500);
        startTypingWatch();

        // Акаунт могли видалити, поки чат був у фоні
        SessionManager sessionManager = new SessionManager(this);
        if (sessionManager.isLoggedIn() && currentUserId != null && System.currentTimeMillis() - lastVerifyAt > 5 * 60_000) {
            lastVerifyAt = System.currentTimeMillis();
            if (chatRepository == null) chatRepository = new ChatRepository();

            chatRepository.verifyUserExists(currentUserId, (exists, isNetworkError) -> {
                runOnUiThread(() -> {
                    if (isNetworkError) return;

                    if (!exists) {
                        sessionManager.logoutUser();
                        Toast.makeText(ChatActivity.this, L.t("Ваш акаунт було видалено або заблоковано."), Toast.LENGTH_LONG).show();
                        if (sessionManager.switchedToOther) { Accounts.relaunch(ChatActivity.this, null, 600); return; }

                        Intent intent = new Intent(ChatActivity.this, LoginActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        finish();
                    }
                });
            });
        }

        try {
            // сигнал лише від самого LinkUp: на Android 12 і старіших його міг надіслати будь-який застосунок
            ContextCompat.registerReceiver(this, messageReceiver, new IntentFilter("NEW_MESSAGE_SIGNAL"), ContextCompat.RECEIVER_NOT_EXPORTED);
        } catch (Exception e) {
            Log.e("ChatActivity", "Помилка реєстрації ресівера", e);
        }

        // Живе оновлення чату
        if (realtimeManager != null && chatId != null) {
            // Токен тут не використовується
            realtimeManager.connect(chatId, null);
        }

        // Після повернення камера сама не відновлюється
        for (Animator a : blobAnimators) if (a.isPaused()) a.resume();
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
        // плаваючий плеєр вимкнено — поза чатом зупинити звук було б нічим
        if (isFinishing() && !RemoteConfig.on(RemoteConfig.PLAYER)) VoicePlayer.get().pause();
        if (voice != null) voice.cancel(false); // вийшли з чату під час запису — запис скасовуємо
        saveDraft();
        if (chatId != null && chatId.equals(visibleChatId)) visibleChatId = null;
        presenceHandler.removeCallbacks(presenceTick);
        stopTypingWatch();
        // що бачили (разом з новими й надісланими) — у пам'ять: повернення в чат буде миттєвим
        if (chatId != null && !messageList.isEmpty()) ChatRepository.memoPut(chatId, new ArrayList<>(messageList));
        if (chatId != null) lastClosedChatId = chatId;
        for (Animator a : blobAnimators) if (a.isRunning()) a.pause();
        VideoView vvp = findViewById(R.id.videoView);
        if (vvp != null && vvp.isPlaying()) vvp.pause();

        // Приймач міг бути вже знятий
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
        if (DesignConcept.enabled(this)) {
            // тестовий концепт дизайну: шапка й поле вводу без скла (лише debug + прихований перемикач)
            DesignConcept.applyScreen(this);
        } else {
        Glass.attach(findViewById(R.id.chatHeaderLayout), content,
                new Glass.Style(getColor(R.color.lu_glass_bar), getColor(R.color.lu_header_glass))
                        .blur(26).corners(0, 0, 28 * d, 28 * d).edge(getColor(R.color.lu_card_edge), 0), null);
        Glass.attach(findViewById(R.id.inputCapsule), content,
                new Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(20).corners(26 * d).edge(getColor(R.color.lu_card_edge), LuTheme.accent(this, 0x99)),
                on -> {
                    View cap = findViewById(R.id.inputCapsule);
                    Glass.Handle g = Glass.of(cap);
                    int pl = cap.getPaddingLeft(), pt = cap.getPaddingTop(), pr = cap.getPaddingRight(), pb = cap.getPaddingBottom();
                    cap.setBackground(on ? g.drawable() : g.original());
                    cap.setPadding(pl, pt, pr, pb);
                    if (messagesRecyclerView != null) clipListBottom(messagesRecyclerView.getPaddingBottom());
                });
        }
        // відповідь / редагування над полем вводу
        Glass.attach(findViewById(R.id.editPreviewLayout), content,
                new Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(20).corners(20 * d).edge(getColor(R.color.lu_card_edge), 0), null);
        // кругла кнопка "вниз": скло + та сама хвиля від дотику
        View down = findViewById(R.id.btnScrollDown);
        Glass.attach(down, content,
                new Glass.Style(getColor(R.color.lu_glass_field), getColor(R.color.lu_card))
                        .blur(16).corners(21 * d).edge(getColor(R.color.lu_card_edge), 0),
                on -> {
                    Glass.Handle g = Glass.of(down);
                    down.setBackground(on ? g.drawable() : g.original());
                    if (Build.VERSION.SDK_INT >= 23) {
                        ShapeDrawable mask = new ShapeDrawable(new OvalShape());
                        down.setForeground(on ? new RippleDrawable(
                                ColorStateList.valueOf(LuTheme.accent(this, 0x33)), null, mask) : null);
                    }
                });
    }

    private void setupInsets() {
        View root = findViewById(R.id.chatRootLayout);
        View header = findViewById(R.id.chatHeaderLayout);
        View inputContainer = findViewById(R.id.chatInputContainer);
        View attachmentMenu = findViewById(R.id.attachmentMenuLayout);
        View photoPreviewOverlay = findViewById(R.id.photoPreviewOverlay);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = SafeArea.of(insets);
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());

            header.setPadding(header.getPaddingLeft(), bars.top + (int) dpToPx(8), header.getPaddingRight(), header.getPaddingBottom());
            // поки клавіатура їде, поле й список рухає imeFollow (translationY) — відступ лише під системну смугу
            int bottom = imeAnimating ? bars.bottom : Math.max(bars.bottom, ime.bottom);
            inputContainer.setPadding(inputContainer.getPaddingLeft(), inputContainer.getPaddingTop(),
                    inputContainer.getPaddingRight(), bottom + (int) dpToPx(10));
            attachmentMenu.setPadding(0, bars.top, 0, 0);
            photoPreviewOverlay.setPadding(bars.left, bars.top, bars.right, bars.bottom);

            // Клавіатура з'явилась — тримаємо останні повідомлення на виду
            if (!imeAnimating && SystemClock.uptimeMillis() - imeAnimEnd > 400 && ime.bottom > 0 && messagesRecyclerView.getAdapter() != null && messagesRecyclerView.getAdapter().getItemCount() > 0) {
                messagesRecyclerView.postDelayed(() -> {
                    if (messagesRecyclerView.getAdapter() != null && messagesRecyclerView.getAdapter().getItemCount() > 0)
                        messagesRecyclerView.scrollToPosition(messagesRecyclerView.getAdapter().getItemCount() - 1);
                }, 120);
            }
            return insets;
        });

        imeFollow(root, inputContainer);

        // Повідомлення гортаються під скляною шапкою та полем вводу — відступи рівно під їхню висоту
        View.OnLayoutChangeListener padder = (v, l, t, r, b, ol, ot, or, ob) -> messagesRecyclerView.post(this::updateListPadding);
        header.addOnLayoutChangeListener(padder);
        inputContainer.addOnLayoutChangeListener(padder);
    }

    private boolean imeAnimating;
    private long imeAnimEnd;

    /**
     * Як у Telegram: поле вводу, список і кнопка «вниз» їдуть разом із клавіатурою кадр у кадр,
     * а не стрибають, коли вона вже відкрилась. Під час руху — translationY за поточною висотою
     * клавіатури; наприкінці — звичайні відступи, і зсув знімається в тому ж кадрі.
     */
    private void imeFollow(View root, View input) {
        if (Build.VERSION.SDK_INT < 30) return; // на старих Android анімацію клавіатури не видно застосунку
        ViewCompat.setWindowInsetsAnimationCallback(root,
                new WindowInsetsAnimationCompat.Callback(
                        WindowInsetsAnimationCompat.Callback.DISPATCH_MODE_CONTINUE_ON_SUBTREE) {
                    private boolean ours;
                    private int barsBottom;

                    private View[] movers() {
                        return new View[]{input, messagesRecyclerView, findViewById(R.id.btnScrollDown), findViewById(R.id.editPreviewLayout)};
                    }

                    @Override public void onPrepare(@NonNull WindowInsetsAnimationCompat an) {
                        ours = (an.getTypeMask() & WindowInsetsCompat.Type.ime()) != 0;
                        if (!ours) return;
                        imeAnimating = true;
                        WindowInsetsCompat now = ViewCompat.getRootWindowInsets(root);
                        barsBottom = now != null ? SafeArea.of(now).bottom : 0;
                    }

                    @NonNull @Override
                    public WindowInsetsCompat onProgress(@NonNull WindowInsetsCompat insets,
                            @NonNull List<WindowInsetsAnimationCompat> running) {
                        if (!ours) return insets;
                        int ime = insets.getInsets(WindowInsetsCompat.Type.ime()).bottom;
                        float off = -Math.max(0, ime - barsBottom);
                        for (View v : movers()) if (v != null) v.setTranslationY(off);
                        return insets;
                    }

                    @Override public void onEnd(@NonNull WindowInsetsAnimationCompat an) {
                        if (!ours) return;
                        ours = false;
                        imeAnimating = false;
                        imeAnimEnd = SystemClock.uptimeMillis(); // список уже на місці — без «стрибка» в кінець
                        boolean atBottom = messagesRecyclerView == null || !messagesRecyclerView.canScrollVertically(1);
                        float was = input.getTranslationY();
                        for (View v : movers()) if (v != null) v.setTranslationY(0f);
                        ViewCompat.requestApplyInsets(root);
                        // не внизу списку — зберігаємо те, що було на екрані: прокручуємо на ту саму відстань
                        if (!atBottom && messagesRecyclerView != null && was != 0f) {
                            int dy = Math.round(-was);
                            messagesRecyclerView.post(() -> messagesRecyclerView.scrollBy(0, dy));
                        }
                    }
                });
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
        Rect cur = rv.getClipBounds();
        int bottom = Math.max(0, h - bottomPad);
        // зі склом повідомлення заходять і під капсулу (розмиті), обрізаємо лише нижче неї
        View in = findViewById(R.id.chatInputContainer);
        Glass.Handle gl = Glass.of(findViewById(R.id.inputCapsule));
        if (gl != null && gl.on() && in != null) bottom = Math.max(bottom, h - in.getPaddingBottom());
        if (cur == null || cur.bottom != bottom || cur.right != w) rv.setClipBounds(new Rect(0, -h, w, bottom));
    }

    private void setupBackButton() {
        View btnBack = findViewById(R.id.btnBack);

        btnBack.setOnClickListener(v -> closeChatWithAnimation());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (messageMenu != null && messageMenu.isOpen()) { messageMenu.close(null); return; }
                if (messageAdapter != null && messageAdapter.isPicking()) { endPicking(); return; }
                if (chatSearch != null && chatSearch.isOpen()) { chatSearch.close(); return; }
                if (userProfileOverlay != null && userProfileOverlay.getVisibility() == View.VISIBLE) { closeUserProfile(); return; }
                // Якщо відкрито меню вкладень -> закриваємо його
                if (bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_EXPANDED) {
                    bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);
                    return;
                }

                // Спершу закриваємо фото, а не чат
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
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && inputMessage != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        if (depthTransition && DepthTransition.exit(this, findViewById(R.id.avatarWrapper))) return;
        if (!sharedTransition && liveClose()) return;
        if (sharedTransition) {
            // Згортаємось назад у рядок, з якого відкрились
            supportFinishAfterTransition();
            return;
        }
        finish();
        if (Build.VERSION.SDK_INT < 34) {
            if (DesignConcept.enabled(this)) ConceptTabBar.pop(this);
            //noinspection deprecation
            else overridePendingTransition(R.anim.lu_main_return, R.anim.lu_chat_exit);
        }
    }

    /** Material container transform: вікно чату "виростає" з рядка/плитки головного екрана. */
    /** Все, що видно в бульбашці: якщо не змінилось — рядок не перемальовуємо. */
    private static String messageSig(Message m) {
        return m.getId() + '\u0001' + m.getContent() + '\u0001' + m.getTimestamp() + '\u0001' + m.isEdited()
                + '\u0001' + m.isRead() + '\u0001' + m.getLocalStatus() + '\u0001' + m.getImageUrl()
                + '\u0001' + m.getSenderName() + '\u0001' + m.getSenderAvatarUrl() + '\u0001' + m.getRaw()
                + '\u0001' + m.reactionsSignature()
                + '\u0001' + m.getReplyToId() + '\u0001' + m.getReplyToIds() + '\u0001' + m.getForwardFromName();
    }

    private void setupContainerTransform() {
        Window w = getWindow();
        w.requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS);
        setEnterSharedElementCallback(new MaterialContainerTransformSharedElementCallback());
        int startColor = getIntent().getIntExtra(EXTRA_START_COLOR, getColor(R.color.lu_g_ff));
        MaterialContainerTransform enterT = buildContainerTransform(true, startColor);
        transitionRunning = true;
        enterT.addListener(new TransitionListenerAdapter() {
            @Override public void onTransitionEnd(Transition t) { onEnterTransitionDone(); }
            @Override public void onTransitionCancel(Transition t) { onEnterTransitionDone(); }
        });
        w.setSharedElementEnterTransition(enterT);
        w.setSharedElementReturnTransition(buildContainerTransform(false, startColor));
        w.setEnterTransition(null);
        w.setReturnTransition(null);
        // Прозоре вікно — щоб під "ростучим" чатом було видно головний екран (фон дає сам layout)
        w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
    }

    private MaterialContainerTransform buildContainerTransform(boolean enter, int startColor) {
        MaterialContainerTransform t =
                new MaterialContainerTransform();
        t.addTarget(android.R.id.content);
        t.setStartContainerColor(startColor);
        t.setEndContainerColor(getColor(R.color.lu_bg_solid)); // тон фону чату
        t.setContainerColor(getColor(R.color.lu_bg_solid));
        t.setScrimColor(0x331B2140);        // головний екран м'яко притемнюється під чатом
        t.setFadeMode(MaterialContainerTransform.FADE_MODE_CROSS);
        t.setDuration(enter ? 430 : 360);
        t.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f)); // стандартна Material-крива, без ривка на старті
        t.setElevationShadowEnabled(true);
        return t;
    }

    // Анімація фону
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
        if (Perf.isLowEnd(this)) return; // слабкий телефон — без вічної анімації
        if (view.getVisibility() != View.VISIBLE) return; // плями сховані (пастельний дизайн) — не крутимо вічний таймер кадрів
        blobAnimators.add(animator);
        animator.start();
    }

    private final List<Animator> blobAnimators = new ArrayList<>();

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

        // Копіювати (Без Toast)
        findViewById(R.id.actionCopy).setOnClickListener(v -> {
            if (currentSelectedMessage != null) {
                ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                ClipData clip = ClipData.newPlainText("Copied Text", currentSelectedMessage.getContent());
                clipboard.setPrimaryClip(clip);
            }
            closeMessageContextMenu();
        });

        // Редагувати
        findViewById(R.id.actionEdit).setOnClickListener(v -> {
            if (currentSelectedMessage != null) {
                messageBeingEdited = currentSelectedMessage;
                replyingTo = null;
                clearReplyStack();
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

                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(inputMessage, InputMethodManager.SHOW_IMPLICIT);
            }
            closeMessageContextMenu();
        });

        // Зберегти фото
        View actionSave = findViewById(R.id.actionSave);
        if (actionSave != null) {
            actionSave.setOnClickListener(v -> {
                if (currentSelectedMessage != null) {
                    MediaInfo mi = MediaInfo.parse(currentSelectedMessage.getRaw());
                    boolean photo = mi.type == MediaInfo.Type.IMAGE
                            || (mi.type == MediaInfo.Type.TEXT && currentSelectedMessage.getImageUrl() != null);
                    if (photo && currentSelectedMessage.getImageUrl() != null) downloadPhoto(currentSelectedMessage.getImageUrl());
                    else if (mi.url != null) openFile(mi.url, mi.name);
                }
                closeMessageContextMenu();
            });
        }

        // Видалити — повідомлення розсипається пилом, сусіди плавно з'їжджають
        findViewById(R.id.actionDelete).setOnClickListener(v -> {
            Message sel = currentSelectedMessage;
            closeMessageContextMenu();
            if (sel != null) confirmDelete(sel);
        });
    }

    /** У меню виділеного тексту в полі вводу — «Спойлер»: обгортає виділене в ||…||. */
    private void setupSpoilerAction() {
        if (inputMessage == null) return;
        final int id = 0x5B01;
        inputMessage.setCustomSelectionActionModeCallback(new ActionMode.Callback() {
            @Override public boolean onCreateActionMode(ActionMode mode, Menu menu) {
                menu.add(Menu.NONE, id, 100, L.t("Спойлер"));
                return true;
            }
            @Override public boolean onPrepareActionMode(ActionMode mode, Menu menu) { return false; }
            @Override public boolean onActionItemClicked(ActionMode mode, MenuItem item) {
                if (item.getItemId() != id) return false;
                Editable e = inputMessage.getText();
                int a = Math.min(inputMessage.getSelectionStart(), inputMessage.getSelectionEnd());
                int b = Math.max(inputMessage.getSelectionStart(), inputMessage.getSelectionEnd());
                if (e != null && a >= 0 && b > a) {
                    String w = Spoiler.wrap(e.subSequence(a, b).toString());
                    e.replace(a, b, w);
                    inputMessage.setSelection(a + w.length());
                }
                mode.finish();
                return true;
            }
            @Override public void onDestroyActionMode(ActionMode mode) { }
        });
    }

    // Видалення й редагування

    /** Видалені мною, але ще не підтверджені сервером: перезавантаження списку їх не повертає. */
    private final Set<String> pendingDeletes = new HashSet<>();
    /** id → новий текст, поки сервер не підтвердив редагування (опитування не відкочує правку). */
    private final Map<String, String> pendingEdits = new HashMap<>();

    /** Позиція за id: після перезавантаження списку старі об'єкти повідомлень у ньому вже інші. */
    private int indexOfId(String id) {
        if (id == null) return -1;
        for (int i = 0; i < messageList.size(); i++) if (id.equals(messageList.get(i).getId())) return i;
        return -1;
    }

    /** Видалення діє в усіх і назавжди, тож один випадковий дотик не має його запускати. */
    private void confirmDelete(Message m) {
        if (m.getId() == null || m.getId().startsWith("temp_")) { deleteMessage(m); return; } // ще не надіслане
        new AlertDialog.Builder(this)
                .setTitle(L.t("Видалити повідомлення?"))
                .setMessage(L.t("Повідомлення зникне в усіх учасників чату. Скасувати це не можна."))
                .setPositiveButton(L.t("Видалити"), (d, w) -> deleteMessage(m))
                .setNegativeButton(L.t("Скасувати"), null)
                .show();
    }

    private void deleteMessage(Message m) {
        if (m == null || m.getId() == null) return;
        final String id = m.getId();
        String qid = OutboxQueue.clientIdOf(id);
        if (qid != null) Outbox.remove(qid); // з черги — і більше не піде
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
            DefaultItemAnimator ia = new DefaultItemAnimator();
            ia.setRemoveDuration(0);
            ia.setAddDuration(0);
            ia.setChangeDuration(0);
            ia.setMoveDuration(Motion.NORMAL);
            messagesRecyclerView.setItemAnimator(ia);
            messageList.remove(i);
            messageAdapter.notifyItemRemoved(i);
            // сусіди могли змінити вигляд (хвостик бульбашки, групування) — перемальовуємо їх без анімації
            if (i > 0) messageAdapter.notifyItemChanged(i - 1, "STATUS");
            messagesRecyclerView.postDelayed(() -> messagesRecyclerView.setItemAnimator(null),
                    Motion.NORMAL + 200);
            updateEmptyState();
        };
        if (holder == null || !holder.itemView.isAttachedToWindow() || Perf.isVeryLow(this)) {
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
        boolean textEdit = nm.isEdited() && MediaInfo.parse(nm.getRaw()).type
                == MediaInfo.Type.TEXT && nm.getImageUrl() == null;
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

    // Боти

    /** Учасники чату (id → людина): імена для цитат і підписів у групах, ~теги ботів для команд. */
    private final Map<String, Mentions.Person> people = new HashMap<>();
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
            Bots.lookup(Collections.singletonList(otherUserId), true, this::onBotsUpdated);
        }
    }

    /** Прийшли учасники чату: імена в цитатах і підписах, а в групі — хто з них бот. */
    private void onParticipants(JsonArray items) {
        if (isFinishing() || isDestroyed() || items == null) return;
        people.clear();
        for (JsonElement e : items) {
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
            botMenuBtn.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL)
                    .setInterpolator(Motion.POP).start();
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
    // Черга без інтернету

    private TextView offlineBar;

    private final NetState.Listener netListener = online -> showOffline(!online);

    private final Outbox.Listener outboxListener = new Outbox.Listener() {
        @Override public void onState(OutboxQueue.Item item) {
            if (item.state == OutboxQueue.State.FAILED) dismissUndo(item.clientId);
            if (messageAdapter == null) return;
            String tid = OutboxQueue.tempId(item.clientId);
            int st = item.state == OutboxQueue.State.FAILED ? Message.STATUS_FAILED : Message.STATUS_SENDING;
            for (int i = 0; i < messageList.size(); i++) {
                Message m = messageList.get(i);
                if (!tid.equals(m.getId()) || m.getLocalStatus() == st) continue;
                m.setLocalStatus(st);
                messageAdapter.notifyItemChanged(i, "STATUS");
            }
        }

        @Override public void onSent(OutboxQueue.Item item, String serverId) {
            // новий особистий чат створено, поки повідомлення було в черзі
            if (chatId == null && item.chatId != null && otherUserId != null && otherUserId.equals(item.otherUserId)) {
                chatId = item.chatId;
                if (realtimeManager != null) realtimeManager.connect(chatId, null);
            }
            if (chatId == null || !chatId.equals(item.chatId) || messageAdapter == null) return;
            botBoost();
            settleSent(OutboxQueue.tempId(item.clientId), serverId);
        }

        @Override public void onWithdrawing(String clientId, String serverId) {
            pendingDeletes.add(serverId); // оновлення списку не поверне його, поки сервер видаляє
            dropBubble(serverId);
        }

        @Override public void onWithdrawn(String clientId, String serverId, String error) {
            boolean here = pendingDeletes.remove(serverId);
            if (error == null || !here || isFinishing()) return;
            Toast.makeText(ChatActivity.this, L.t("Не вдалося видалити: ") + error, Toast.LENGTH_SHORT).show();
            loadMessagesFromDatabase(true); // лишилось на сервері — показуємо чесно
        }
    };

    /**
     * Повідомлення з черги прийняв сервер: перша тимчасова бульбашка стає справжньою (галочка), решта копій
     * (оновлення списку встигло додати ще одну) і дубль поруч зі справжньою, яку вже приніс realtime, — зникають.
     */
    private void settleSent(String tempId, String serverId) {
        boolean haveReal = serverId != null && indexOfId(serverId) >= 0;
        for (int i = messageList.size() - 1; i >= 0; i--) {
            Message m = messageList.get(i);
            if (!tempId.equals(m.getId())) continue;
            boolean lastCopy = indexOfId(tempId) == i; // найраніша копія лишається, якщо справжньої ще нема
            if (haveReal || !lastCopy) {
                messageList.remove(i);
                messageAdapter.notifyItemRemoved(i);
                continue;
            }
            if (serverId != null) m.setId(serverId);
            m.setChatId(chatId);
            m.setLocalStatus(Message.STATUS_SENT); // годинник → галочка
            messageAdapter.notifyItemChanged(i, "STATUS");
            haveReal = serverId != null;
        }
        // realtime уже «впізнав» бульбашку (adoptOwn) — лише галочка
        int j = serverId != null ? indexOfId(serverId) : -1;
        if (j >= 0 && messageList.get(j).getLocalStatus() == Message.STATUS_SENDING) {
            messageList.get(j).setLocalStatus(Message.STATUS_SENT);
            messageAdapter.notifyItemChanged(j, "STATUS");
        }
    }

    private void setupOffline() {
        Outbox.addListener(outboxListener);
        NetState.add(netListener);
        showOffline(!NetState.online());
        Outbox.kick();
    }

    /** Рядок «Немає з'єднання» під шапкою, поки мережі немає. */
    private void showOffline(boolean show) {
        if (offlineBar == null) {
            if (!show) return;
            View header = findViewById(R.id.chatHeaderLayout);
            if (header == null || !(header.getParent() instanceof ConstraintLayout)) return;
            ConstraintLayout parent = (ConstraintLayout) header.getParent();
            offlineBar = new TextView(this);
            offlineBar.setText(L.t("Немає з'єднання · повідомлення надішлються пізніше"));
            offlineBar.setTextSize(12.5f);
            offlineBar.setTypeface(LuFont.semibold());
            offlineBar.setTextColor(getColor(R.color.lu_text_primary));
            offlineBar.setGravity(Gravity.CENTER);
            int ph = (int) dpToPx(14), pv = (int) dpToPx(6);
            offlineBar.setPadding(ph, pv, ph, pv);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dpToPx(16));
            bg.setColor(getColor(R.color.lu_card));
            bg.setStroke(Math.max(1, (int) dpToPx(1)), getColor(R.color.lu_error));
            offlineBar.setBackground(bg);
            offlineBar.setElevation(header.getElevation() + dpToPx(1));
            ConstraintLayout.LayoutParams lp = new ConstraintLayout.LayoutParams(-2, -2);
            lp.topToBottom = R.id.chatHeaderLayout;
            lp.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
            lp.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
            lp.topMargin = (int) dpToPx(8);
            parent.addView(offlineBar, lp);
            offlineBar.setVisibility(View.GONE);
        }
        boolean shown = offlineBar.getVisibility() == View.VISIBLE;
        if (show == shown) return;
        offlineBar.animate().cancel();
        if (show) {
            offlineBar.setVisibility(View.VISIBLE);
            offlineBar.setAlpha(0f);
            offlineBar.setTranslationY(-dpToPx(8));
            offlineBar.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL).start();
        } else {
            offlineBar.animate().alpha(0f).translationY(-dpToPx(8)).setDuration(Motion.NORMAL)
                    .withEndAction(() -> offlineBar.setVisibility(View.GONE)).start();
        }
    }

    /** Ненадіслане з черги цього чату — в кінець списку (і після перезапуску застосунку). */
    private void appendQueued() {
        for (OutboxQueue.Item q : Outbox.forChat(chatId, otherUserId)) {
            String id = OutboxQueue.tempId(q.clientId);
            if (indexOfId(id) >= 0) continue;
            Message m = new Message(id, currentUserId, q.text,
                    new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(q.createdAt)), L.t("Я"), null, null);
            m.setReplyToId(q.replyToId);
            m.setReplyToIds(q.replyToIds);
            if (q.text.startsWith(Poll.PREFIX)) {
                m.setRaw(q.text);
                m.setContent(ContentFormat.displayText(q.text));
            }
            m.setChatId(q.chatId);
            m.setLocalStatus(q.state == OutboxQueue.State.FAILED ? Message.STATUS_FAILED : Message.STATUS_SENDING);
            messageList.add(m);
        }
    }

    /** «Повторити» для не надісланого (тап по бульбашці з червоним значком або пункт меню). */
    public void retryQueued(Message m) {
        String qid = m != null ? OutboxQueue.clientIdOf(m.getId()) : null;
        if (qid == null) return;
        if (!NetState.online())
            Toast.makeText(this, L.t("Немає з'єднання — надішлемо, щойно з'явиться мережа"), Toast.LENGTH_SHORT).show();
        Outbox.retry(qid);
    }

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
        refreshKeyboards(Collections.singletonList(messageId));
        if (realtimeManager != null) realtimeManager.boost(8000);
        Bots.press(messageId, b.data, new Bots.PressDone() {
            @Override public void ok(boolean answered, String text, boolean alert) {
                done();
                if (text == null || isFinishing() || isDestroyed()) return;
                if (alert) {
                    Glass.dialog(new AlertDialog.Builder(ChatActivity.this)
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
                    Bots.markup(chatId, Collections.singletonList(messageId), false, ChatActivity.this::refreshKeyboards);
                }
                if (code != null && code.contains("BOT_DISABLED")) {
                    List<String> ids = new ArrayList<>();
                    for (Bots.Info i : chatBots()) ids.add(i.id);
                    Bots.lookup(ids, true, ChatActivity.this::onBotsUpdated);
                }
            }

            private void done() {
                Bots.setPressing(messageId, b.data, false);
                refreshKeyboards(Collections.singletonList(messageId));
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
            start.setGravity(Gravity.CENTER);
            start.setTextColor(0xFFFFFFFF);
            start.setTextSize(15.5f);
            start.setTypeface(LuFont.bold());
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
            return OffsetDateTime.parse(iso).toInstant().toEpochMilli();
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
            if (t.getLocalStatus() == Message.STATUS_FAILED) continue; // не надіслане — точно не воно
            String cid = OutboxQueue.clientIdOf(t.getId());
            if (cid != null) adoptedIds.put(cid, sm.getId());
            t.setId(sm.getId());
            if (t.getLocalStatus() == Message.STATUS_SENDING) t.setLocalStatus(Message.STATUS_SENT);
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
    /** Скільки рядків (у пікселях) тримати готовими над екраном під час польоту. */
    private int flightRoom;
    private static final Interpolator STICK_EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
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
        String s = new SessionManager(this).getUserName();
        return s != null && !s.trim().isEmpty() && !MessageAdapter.looksEncrypted(s) ? s.trim() : null;
    }

    private void loadMyName() {
        SettingsRepository.cachedProfile("me", r -> {
            JsonObject u = EdgeClient.obj(r, "user");
            if (u == null || isFinishing() || isDestroyed()) return;
            String f = EdgeClient.str(u, "firstName");
            String l = EdgeClient.str(u, "lastName");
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

    // Перегляд медіа (новий)

    /** Фото чи відео повідомлення для переглядача (стікери — ні). */
    private MediaViewer.Item mediaItem(Message x) {
        if (x == null) return null;
        MediaInfo mi = MediaInfo.parse(x.getRaw());
        if (mi.type == MediaInfo.Type.STICKER) return null;
        String author;
        if (isMine(x)) author = L.t("Ви");
        else {
            author = participantName(x.getSenderId());
            if (author == null) author = x.getSenderName() != null && !x.getSenderName().trim().isEmpty() ? x.getSenderName() : chatName;
        }
        if (mi.type == MediaInfo.Type.VIDEO && mi.url != null)
            return new MediaViewer.Item(mi.url, MediaInfo.videoThumb(mi.url), true, x, author);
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
        one.add(new MediaViewer.Item(url, video ? MediaInfo.videoThumb(url) : null, video, null, null));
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

    // «Друкує…» (як на десктопі)

    private View typingView;
    private boolean typingShown, typingWatch;
    private long lastTypingSent;
    private CharSequence typingSavedSub;
    private int typingSavedColor;
    private final List<Animator> typingAnims = new ArrayList<>();

    private boolean canTyping() {
        return isPrivateChat() && !"notes".equals(chatType) && otherUserId != null && !Bots.isBot(otherUserId)
                && chatId != null && !"00000000-0000-0000-0000-000000000000".equals(chatId);
    }

    /** Я друкую — повідомляємо співрозмовника (не частіше ніж раз на 2,5 с). */
    private void setupTypingSend() {
        if (inputMessage == null) return;
        inputMessage.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                LiveSync.activity(); // людина тут — пульс частіше
                if (s.length() == 0 || messageBeingEdited != null || !canTyping()) return;
                long now = System.currentTimeMillis();
                if (now - lastTypingSent < 2500) return;
                lastTypingSent = now;
                EdgeClient.action(EdgeClient.FN_PRESENCE, "typing", null,
                        "partnerId", otherUserId);
            }
        });
    }

    /** Чи друкує співрозмовник — кожні 2 с, поки чат на екрані. */
    private final Runnable typingTick = new Runnable() {
        @Override public void run() {
            if (!typingWatch || messagesRecyclerView == null) return;
            // окремо питаємо лише старий сервер; новий — «друкує» в пульсі або підказкою Realtime
            if (LiveSync.legacyMode() && canTyping() && EdgeClient.hasSession()) {
                EdgeClient.action(EdgeClient.FN_PRESENCE, "is-typing",
                        new EdgeClient.ResultCallback() {
                            @Override public void onSuccess(@NonNull JsonObject r) {
                                if (typingWatch && !isFinishing() && !isDestroyed())
                                    showTyping(EdgeClient.bool(r, "typing"));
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
        LiveSync.setWatcher(chatWatcher);
        LiveSync.addListener(presenceLive);
        LiveSync.kick(); // одразу: онлайн, «зліпок» чату
    }

    private void stopTypingWatch() {
        typingWatch = false;
        if (messagesRecyclerView != null) {
            messagesRecyclerView.removeCallbacks(typingTick);
            messagesRecyclerView.removeCallbacks(typingOff);
        }
        LiveSync.setWatcher(null);
        LiveSync.removeListener(presenceLive);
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
                sub.setTextColor(LuTheme.accent(this));
            }
            View b = typingBubble();
            if (b == null) return;
            b.animate().cancel();
            b.setVisibility(View.VISIBLE);
            b.setAlpha(0f);
            b.setScaleX(0.6f);
            b.setScaleY(0.6f);
            b.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL)
                    .setInterpolator(Motion.POP).start();
            for (Animator an : typingAnims) an.start();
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
            b.animate().alpha(0f).scaleX(0.8f).scaleY(0.8f).setDuration(Motion.FAST).withEndAction(() -> {
                if (typingShown) return;
                b.setVisibility(View.GONE);
                for (Animator an : typingAnims) an.cancel();
                updateListPadding();
            }).start();
        }
    }

    private View typingBubble() {
        if (typingView != null) return typingView;
        View input = findViewById(R.id.chatInputContainer);
        if (input == null || !(input.getParent() instanceof ConstraintLayout)) return null;
        ConstraintLayout parent = (ConstraintLayout) input.getParent();
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackgroundResource(R.drawable.lu_bubble_other);
        b.setElevation(dpToPx(1));
        b.setPadding((int) dpToPx(16), (int) dpToPx(13), (int) dpToPx(16), (int) dpToPx(13));
        b.setPivotX(0f);
        int dot = (int) dpToPx(7);
        typingAnims.clear();
        for (int i = 0; i < 3; i++) {
            View d = new View(this);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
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
            an.setInterpolator(new PathInterpolator(0.4f, 0f, 0.2f, 1f));
            typingAnims.add(an);
            d.setAlpha(0.45f);
        }
        ConstraintLayout.LayoutParams lp =
                new ConstraintLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
        View edit = findViewById(R.id.editPreviewLayout);
        lp.bottomToTop = edit != null && edit.getParent() == parent ? R.id.editPreviewLayout : R.id.chatInputContainer;
        lp.setMarginStart((int) dpToPx(12));
        lp.bottomMargin = (int) dpToPx(6);
        b.setVisibility(View.GONE);
        parent.addView(b, lp);
        typingView = b;
        return b;
    }

    // Живе оновлення чату (LiveSync / Realtime)

    private String lastStamp;
    private long liveTypingUntil;

    /** Відкритий чат для LiveSync: «зліпок» змінився — дотягуємо повідомлення; «друкує» — з пульсу чи Realtime. */
    private final LiveSync.ChatWatcher chatWatcher =
            new LiveSync.ChatWatcher() {
                @Override public String chatId() { return chatId; }
                @Override public String partnerId() { return canTyping() ? otherUserId : null; }
                @Override public void onStamp(String stamp) {
                    if (stamp == null) return;
                    if (lastStamp != null && !stamp.equals(lastStamp)) RealtimeManager.kick(chatId);
                    lastStamp = stamp;
                }
                @Override public void onTyping(boolean typing, boolean live) {
                    if (isFinishing() || isDestroyed() || !typingWatch || messagesRecyclerView == null) return;
                    long now = SystemClock.elapsedRealtime();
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
        if (SystemClock.elapsedRealtime() >= liveTypingUntil) showTyping(false);
    };

    /** Онлайн співрозмовника — з того самого пульсу, що й головний екран (без окремих запитів). */
    private final LiveSync.Listener presenceLive = (sig, p) -> {
        if (isFinishing() || isDestroyed() || !isPrivateChat() || otherUserId == null) return;
        applyPresence(p != null && Boolean.TRUE.equals(p.get(otherUserId)));
    };

    // Android: «Поділитися», клавіатура, картинка в картинці

    public static final String EXTRA_SHARE_TEXT = "lu_share_text";
    public static final String EXTRA_SHARE_URIS = "lu_share_uris";
    /** Картинки, що надсилаються як є (GIF анімується, PNG/WebP зберігають прозорість). */

    /** Тип вкладення за MIME: GIF/PNG/WebP — «сирою» картинкою, решта фото — зі стисненням. */
    private String kindFor(Uri u, @Nullable ClipDescription d) {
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
    // Чернетки

    private String draftKey() {
        if (chatId != null) return chatId;
        return otherUserId != null ? "u:" + otherUserId : null;
    }

    /** Недописане минулого разу — назад у поле (якщо туди нічого не поділилися). */
    private void restoreDraft() {
        if (inputMessage == null || inputMessage.length() > 0) return;
        String d = Drafts.get(this, draftKey());
        if (d == null && chatId != null && otherUserId != null) d = Drafts.get(this, "u:" + otherUserId);
        if (d == null) return;
        inputMessage.setText(d);
        inputMessage.setSelection(inputMessage.getText().length());
    }

    /** Вийшли з чату — що лишилось у полі, те й чернетка (під час редагування — не чіпаємо). */
    private void saveDraft() {
        if (inputMessage == null || messageBeingEdited != null) return;
        String t = inputMessage.getText().toString();
        Drafts.put(this, draftKey(), t);
        if (chatId != null && otherUserId != null) Drafts.clear(this, "u:" + otherUserId);
    }

    private void consumeShare(@Nullable Bundle saved) {
        Intent in = getIntent();
        if (saved != null || in == null) return;
        String text = in.getStringExtra(EXTRA_SHARE_TEXT);
        ArrayList<Uri> uris = Build.VERSION.SDK_INT >= 33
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
    private static ArrayList<Uri> legacyUris(Intent in) { return in.getParcelableArrayListExtra(EXTRA_SHARE_URIS); }

    /** GIF і стікери з клавіатури (Gboard, SwiftKey), вставка картинки з буфера чи перетягування — у чат. */
    private void setupRichInput() {
        if (inputMessage == null) return;
        ViewCompat.setOnReceiveContentListener(inputMessage, new String[]{"image/*", "video/*"}, (view, payload) -> {
            Pair<ContentInfoCompat, ContentInfoCompat> split =
                    payload.partition(item -> item.getUri() != null);
            ContentInfoCompat media = split.first;
            if (media != null) {
                ClipData clip = media.getClip();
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
    @Nullable
    private static String findCode(@Nullable String text) {
        if (text == null || text.length() > 400) return null;
        Matcher m = Pattern.compile("(?<![\\d.,:/-])(\\d{4,8})(?![\\d.,:/-])").matcher(text);
        if (!m.find()) return null;
        String code = m.group(1);
        boolean word = Pattern.compile("(?iu)(код|code|pin|пін|пароль|otp|kod|código|codice|passwort|mot de passe)").matcher(text).find();
        return code.length() >= 5 || word ? code : null;
    }

    private void copyPlain(String s, String toast) {
        ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("LinkUp", s));
        if (Build.VERSION.SDK_INT < 33) Toast.makeText(this, toast, Toast.LENGTH_SHORT).show(); // Android 13+ показує своє
    }

    /** Фото — у буфер обміну (як картинку, а не посилання): вставляється в будь-який застосунок. */
    private void copyPhoto(@Nullable String url) {
        if (url == null || url.isEmpty()) return;
        UPLOAD_IO.execute(() -> {
            try {
                File src = Glide.with(getApplicationContext()).asFile().load(url).submit().get();
                File dir = new File(getCacheDir(), "clip");
                //noinspection ResultOfMethodCallIgnored
                dir.mkdirs();
                File[] old = dir.listFiles();
                if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
                    f.delete();
                String low = url.toLowerCase(Locale.ROOT);
                String ext = low.contains(".png") ? ".png" : low.contains(".gif") ? ".gif" : low.contains(".webp") ? ".webp" : ".jpg";
                File out = new File(dir, "linkup_" + System.currentTimeMillis() + ext);
                Files.copy(src.toPath(), out.toPath(), StandardCopyOption.REPLACE_EXISTING);
                Uri u = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", out);
                runOnUiThread(() -> {
                    ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cb != null) cb.setPrimaryClip(ClipData.newUri(getContentResolver(), "LinkUp", u));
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
                enterPictureInPictureMode(new PictureInPictureParams.Builder()
                        .setAspectRatio(MediaViewer.pipAspect()).build());
            } catch (Exception ignored) { }
        }
    }

    @Override
    public void onPictureInPictureModeChanged(boolean inPip, @NonNull Configuration cfg) {
        super.onPictureInPictureModeChanged(inPip, cfg);
        MediaViewer.pip(inPip);
    }

    // Канали: хто може писати

    /** Моя роль у каналах — щоб поле вводу не блимало, поки сервер відповідає. */
    private static final Map<String, String> CHANNEL_ROLES = new HashMap<>();
    private boolean systemChat;
    /** Моя роль у групі/каналі (owner/admin/member) або null, поки невідома. */
    private String myRole;

    /** Власник і адміни групи чи каналу можуть видаляти чужі повідомлення. */
    private boolean canModerate() {
        return Moderation.isModerator(chatType, myRole);
    }

    private void setupChannelInput() {
        if ("group".equals(chatType) && chatId != null) { // у групі роль потрібна лише для модерації
            myRole = CHANNEL_ROLES.get(chatId);
            chatRepository.chatInfo(chatId, new ChatRepository.JsonObjectCallback() {
                @Override public void onResult(JsonObject r) {
                    String role = EdgeClient.str(r, "myRole");
                    myRole = role != null ? role : "member";
                    CHANNEL_ROLES.put(chatId, myRole);
                }
                @Override public void onError(String message) { }
            });
            return;
        }
        if (!"channel".equals(chatType) || chatId == null) return;
        myRole = CHANNEL_ROLES.get(chatId);
        systemChat = getIntent().getBooleanExtra("CHAT_SYSTEM", false);
        if (systemChat) markVerified();
        String known = CHANNEL_ROLES.get(chatId);
        if (known != null) applyChannelRole(known);
        else if (systemChat) applyChannelRole("member");
        chatRepository.chatInfo(chatId, new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(JsonObject r) {
                if (isFinishing() || isDestroyed()) return;
                JsonObject chat = EdgeClient.obj(r, "chat");
                if (chat != null && EdgeClient.bool(chat, "is_system") && !systemChat) {
                    systemChat = true;
                    markVerified();
                }
                String role = EdgeClient.str(r, "myRole");
                if (role == null) role = "member";
                CHANNEL_ROLES.put(chatId, role);
                myRole = role;
                applyChannelRole(role);
            }
            @Override public void onError(String message) { }
        });
    }

    private void markVerified() {
        TextView n = findViewById(R.id.chatHeaderName);
        if (n == null) return;
        CharSequence cur = n.getText();
        if (cur instanceof Spanned && ((Spanned) cur).getSpans(0, cur.length(), ImageSpan.class).length > 0) return;
        n.setText(Verified.name(this, cur, n.getTextSize()));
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
            bar.setGravity(Gravity.CENTER);
            bar.setTextSize(13.5f);
            bar.setTypeface(LuFont.bold());
            bar.setTextColor(getColor(R.color.lu_text_secondary));
            bar.setMinHeight((int) dpToPx(50));
            bar.setPadding((int) dpToPx(16), (int) dpToPx(10), (int) dpToPx(16), (int) dpToPx(10));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dpToPx(26));
            g.setColor(getColor(R.color.lu_card));
            g.setStroke(Math.max(1, (int) dpToPx(1)), getColor(R.color.lu_card_edge));
            bar.setBackground(g);
            input.addView(bar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        bar.setText(systemChat ? L.t("📢 Офіційний канал LinkUp: новини й оновлення")
                : L.t("📢 Писати в цьому каналі можуть лише адміністратори"));
        bar.setVisibility(View.VISIBLE);
        updateBotMenuButton();
    }

    // Відповідь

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
        clearReplyStack();
        setPanelMode(true);
        String who = isMine(m) ? L.t("Ви") : (m.getSenderName() != null && !m.getSenderName().trim().isEmpty() ? m.getSenderName() : L.t("Користувач"));
        panelTitle().setText(isMine(m) ? L.t("Відповідь на ваше повідомлення") : L.t("Відповідь для") + " " + who);
        tvEditPreviewText.setText(MessageAdapter.quoteText(m));
        if (editPreviewLayout.getVisibility() != View.VISIBLE) {
            editPreviewLayout.setVisibility(View.VISIBLE);
            editPreviewLayout.setAlpha(0f);
            editPreviewLayout.setTranslationY(dpToPx(14));
            editPreviewLayout.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL)
                    .setInterpolator(Motion.POP).start();
        } else {
            tvEditPreviewText.setAlpha(0f);
            tvEditPreviewText.animate().alpha(1f).setDuration(Motion.NORMAL).start();
        }
        messagesRecyclerView.post(this::updateListPadding);
        inputMessage.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(inputMessage, InputMethodManager.SHOW_IMPLICIT);
    }

    /** Скасувати відповідь (набраний текст лишається). */
    private void cancelReply() {
        replyingTo = null;
        replyStack = null; // вигляд стопки прибирається разом із панеллю
        if (messageBeingEdited != null) return;
        editPreviewLayout.animate().alpha(0f).translationY(dpToPx(10)).setDuration(Motion.FAST).withEndAction(() -> {
            if (replyingTo != null || messageBeingEdited != null) {
                editPreviewLayout.setAlpha(1f);
                editPreviewLayout.setTranslationY(0f);
                return;
            }
            editPreviewLayout.setVisibility(View.GONE);
            editPreviewLayout.setAlpha(1f);
            editPreviewLayout.setTranslationY(0f);
            clearReplyStack();
            setPanelMode(false);
            messagesRecyclerView.post(this::updateListPadding);
        }).start();
    }

    /** Усі цитати для відправки (перша — у старе поле) і закрити панель; порожньо — не відповідь. */
    private List<String> takeReplyIds() {
        List<String> ids = new ArrayList<>();
        if (replyStack != null && replyStack.size() > 0) ids.addAll(replyStack.ids());
        else if (replyingTo != null && replyingTo.getId() != null) ids.add(replyingTo.getId());
        if (!ids.isEmpty()) cancelReply();
        return ids;
    }

    // ── відповідь на кілька повідомлень: стопка цитат над полем вводу ──

    private static String shortWho(ChatActivity a, Message m) {
        if (a.isMine(m)) return L.t("Ви");
        String n = m.getSenderName();
        return n != null && !n.trim().isEmpty() ? n.trim() : L.t("Користувач");
    }

    /** Вибрані 2–5 повідомлень → стопка цитат (у порядку чату), фокус у поле вводу. */
    private void startMultiReply(List<Message> picked) {
        List<String> ids = new ArrayList<>(), chatIds = new ArrayList<>();
        replyStackMsgs.clear();
        for (Message m : picked) { ids.add(m.getId()); replyStackMsgs.put(m.getId(), m); }
        for (Message m : messageList) chatIds.add(m.getId());
        List<String> ordered = MultiReply.ordered(ids, chatIds);
        if (ordered.size() == 1) { startReply(replyStackMsgs.get(ordered.get(0))); return; }
        Map<String, Message> keep = new HashMap<>(replyStackMsgs);
        startReply(keep.get(ordered.get(0))); // та сама панель, анімація й клавіатура
        replyStackMsgs.putAll(keep);
        replyStack = new MultiReply.Stack(ordered);
        renderReplyStack();
    }

    private void clearReplyStack() {
        replyStack = null;
        replyStackMsgs.clear();
        if (replyStackBox != null) replyStackBox.setVisibility(View.GONE);
        if (tvEditPreviewText != null) tvEditPreviewText.setVisibility(View.VISIBLE);
        TextView t = tvEditPreviewText != null ? panelTitle() : null;
        if (t != null) t.setOnClickListener(null);
    }

    /** Стопка: заголовок «Відповідь на N» (тап — згорнути/розгорнути) і рядок на кожну цитату з хрестиком. */
    private void renderReplyStack() {
        if (replyStack == null) return;
        if (replyStack.size() == 0) { cancelReply(); return; }
        if (!replyStack.multi()) { // лишилась одна — звичайна відповідь на неї
            Message last = replyStackMsgs.get(replyStack.first());
            replyStack = null;
            startReply(last);
            return;
        }
        replyingTo = replyStackMsgs.get(replyStack.first());
        ViewGroup col = (ViewGroup) tvEditPreviewText.getParent();
        if (replyStackBox == null) {
            replyStackBox = new LinearLayout(this);
            replyStackBox.setOrientation(LinearLayout.VERTICAL);
            col.addView(replyStackBox, col.indexOfChild(tvEditPreviewText) + 1, new LinearLayout.LayoutParams(-1, -2));
        }
        boolean collapsed = replyStack.collapsed();
        TextView title = panelTitle();
        title.setText(L.t("Відповідь на повідомлення:") + " " + replyStack.size() + (collapsed ? "  ▸" : "  ▾"));
        title.setOnClickListener(v -> {
            if (replyStack == null) return;
            replyStack.toggleCollapsed();
            renderReplyStack();
        });
        replyStackBox.removeAllViews();
        if (collapsed) {
            Message f = replyStackMsgs.get(replyStack.first());
            tvEditPreviewText.setText(f != null ? shortWho(this, f) + ": " + MessageAdapter.quoteText(f)
                    + "  ·  +" + (replyStack.size() - 1) : "");
            tvEditPreviewText.setVisibility(View.VISIBLE);
            replyStackBox.setVisibility(View.GONE);
        } else {
            tvEditPreviewText.setVisibility(View.GONE);
            replyStackBox.setVisibility(View.VISIBLE);
            for (String id : replyStack.ids()) {
                Message m = replyStackMsgs.get(id);
                LinearLayout row = new LinearLayout(this);
                row.setGravity(Gravity.CENTER_VERTICAL);
                TextView t = new TextView(this);
                t.setSingleLine(true);
                t.setEllipsize(TextUtils.TruncateAt.END);
                t.setTextSize(13.5f);
                t.setTextColor(getColor(R.color.lu_text_primary));
                String who = m != null ? shortWho(this, m) : L.message();
                SpannableStringBuilder sb = new SpannableStringBuilder(who + ": ");
                sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), 0);
                sb.append(m != null ? MessageAdapter.quoteText(m) : "");
                t.setText(sb);
                row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
                ImageView x = new ImageView(this);
                x.setImageResource(R.drawable.lu_ic_close);
                x.setColorFilter(getColor(R.color.lu_text_secondary));
                int pad = (int) dpToPx(6);
                x.setPadding(pad, pad, pad, pad);
                x.setContentDescription(L.t("Прибрати цитату"));
                x.setOnClickListener(v -> {
                    if (replyStack == null) return;
                    replyStack.remove(id);
                    renderReplyStack();
                });
                row.addView(x, new LinearLayout.LayoutParams((int) dpToPx(28), (int) dpToPx(28)));
                replyStackBox.addView(row, new LinearLayout.LayoutParams(-1, -2));
            }
        }
        messagesRecyclerView.post(this::updateListPadding);
    }

    /** Історія чату завантажена вся: цитата, якої немає в списку, — видалене повідомлення. */
    public boolean historyComplete() {
        return fullHistory || chatId == null || messageList.size() < ChatRepository.TAIL;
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
        lm.scrollToPositionWithOffset(pos, jumpOffset());
        messagesRecyclerView.postDelayed(() -> flashRow(pos), 60);
    }

    private void flashRow(int pos) {
        RecyclerView.ViewHolder vh = messagesRecyclerView.findViewHolderForAdapterPosition(pos);
        if (vh == null) return;
        View row = vh.itemView;
        ColorDrawable tint = new ColorDrawable(
                ColorUtils.setAlphaComponent(LuTheme.accent(this), 0x38));
        row.setForeground(tint);
        ValueAnimator va = ValueAnimator.ofInt(255, 0);
        va.setStartDelay(350);
        va.setDuration(1100);
        va.addUpdateListener(an -> tint.setAlpha((int) an.getAnimatedValue()));
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) { if (row.getForeground() == tint) row.setForeground(null); }
        });
        va.start();
        View b = row.findViewById(R.id.msgBubble);
        if (b == null || b.getVisibility() != View.VISIBLE) b = row.findViewById(R.id.cardMessagePhoto);
        if (b != null) {
            final View bb = b;
            bb.animate().scaleX(1.05f).scaleY(1.05f).setDuration(Motion.FAST).withEndAction(() ->
                    bb.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW)
                            .setInterpolator(Motion.POP).start()).start();
        }
    }

    // Міні-плеєр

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
        if (edit == null || !(edit.getParent() instanceof ConstraintLayout)) return;
        ConstraintLayout parent = (ConstraintLayout) edit.getParent();
        miniPlayer = new MiniPlayer(this);
        ConstraintLayout.LayoutParams lp = new ConstraintLayout.LayoutParams(0, -2);
        lp.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
        lp.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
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

    // Вийти з режиму редагування
    private void cancelEditMode() {
        captionEdit = false;
        messageBeingEdited = null;
        replyingTo = null;
        clearReplyStack();
        editPreviewLayout.setVisibility(View.GONE);
        inputMessage.setText("");
        btnSend.setImageResource(R.drawable.lu_ic_send);
        messagesRecyclerView.post(this::updateListPadding); // Повертаємо іконку паперового літачка
    }

    // Викликає MessageAdapter при довгому натисканні
    private MessageMenu messageMenu;

    // Пошук у чаті

    private ChatSearch chatSearch;

    private void setupSearch() {
        LinearLayout box = findViewById(R.id.chatCallButtons);
        ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
        if (box == null || header == null) return;
        ImageView b = new ImageView(this);
        b.setImageResource(R.drawable.lu_ic_search);
        b.setColorFilter(LuTheme.accent(this));
        int p = (int) dpToPx(9);
        b.setPadding(p, p, p, p);
        TypedValue tv = new TypedValue();
        getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, tv, true);
        b.setBackgroundResource(tv.resourceId);
        b.setContentDescription(L.t("Пошук у чаті"));
        if (DesignConcept.enabled(this)) { // v3: такий самий квадрат, як дзвінки
            b.setBackground(DesignConcept.iconButton(getResources()));
            b.setColorFilter(DesignConcept.pal(this).ink);
            int bp = (int) dpToPx(8);
            b.setPadding(bp, bp, bp, bp);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams((int) dpToPx(34), (int) dpToPx(34));
            sl.setMarginStart((int) dpToPx(6));
            box.addView(b, sl);
        } else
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

    /** Третина видимої частини списку: з клавіатурою вона вдвічі менша, і від повної висоти знайдене ховалось під поле. */
    private int jumpOffset() {
        return Math.max(0, messagesRecyclerView.getHeight() - messagesRecyclerView.getPaddingTop() - messagesRecyclerView.getPaddingBottom()) / 3;
    }

    /** До збігу пошуку: у третину екрана й коротка підсвітка (альбом — його перша картка). */
    private void searchJump(int pos) {
        if (messageAdapter == null || pos < 0 || pos >= messageList.size()) return;
        while (pos > 0 && messageAdapter.albumTail(pos)) pos--;
        LinearLayoutManager lm = (LinearLayoutManager) messagesRecyclerView.getLayoutManager();
        if (lm == null) return;
        stickBottom = false;
        messagesRecyclerView.stopScroll();
        lm.scrollToPositionWithOffset(pos, jumpOffset());
        final int fp = pos;
        messagesRecyclerView.postDelayed(() -> flashRow(fp), 60);
    }

    // Наступний непрочитаний чат

    /** Дочитав до низу й потягнув ще вгору — наступний чат із непрочитаними (вимикається в Налаштуваннях). */
    private void setupNextUnread() {
        // чат відкрили не з головного (сповіщення, ярлик) — порядок беремо зі збереженого списку
        if (NextUnread.order().isEmpty())
            chatRepository.cachedChats(new ChatRepository.ChatsCallback() {
                @Override public void onSuccess(List<Chat> chats) {
                    if (NextUnread.order().isEmpty())
                        NextUnread.publish(chats);
                }
                @Override public void onError(String message) { }
            });
        messagesRecyclerView.addOnItemTouchListener(new NextChatPull(this, messagesRecyclerView, new NextChatPull.Host() {
            @Override public String chatId() { return chatId; }
            @Override public boolean busy() {
                return messageAdapter == null || messageAdapter.isPicking() || (chatSearch != null && chatSearch.isOpen())
                        || messageList.isEmpty() || isFinishing();
            }
            @Override public View anchor() { return findViewById(R.id.chatInputContainer); }
            @Override public void go(Chat next) { goNextUnread(next); }
        }));
    }

    private void goNextUnread(Chat next) {
        if (isFinishing() || next == null) return;
        // поточний — прочитаний (і на сервері, і в рядку списку)
        if (chatId != null) {
            chatRepository.markMessagesAsRead(chatId, currentUserId);
            NextUnread.markRead(chatId);
        }
        saveDraft();
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("CHAT_ID", next.getId());
        i.putExtra("CHAT_NAME", next.getName());
        i.putExtra("CHAT_AVATAR", next.getAvatarUrl());
        i.putExtra("CURRENT_USER_ID", currentUserId);
        i.putExtra("CHAT_TYPE", next.getType() != null ? next.getType() : "private");
        i.putExtra("CHAT_SYSTEM", next.isSystem());
        if (next.getPartnerId() != null) i.putExtra("OTHER_USER_ID", next.getPartnerId());
        DepthTransition.clear(); // знімок головного для «глибини» цьому чату вже не знадобиться
        startActivity(i);
        if (Build.VERSION.SDK_INT >= 34) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, R.anim.lu_next_chat_enter, R.anim.lu_next_chat_exit);
        } else {
            //noinspection deprecation
            overridePendingTransition(R.anim.lu_next_chat_enter, R.anim.lu_next_chat_exit);
        }
        finish();
    }

    // Вибір кількох повідомлень

    private LinearLayout pickBar;
    private TextView pickCount;
    private View pickReply, pickCopy, pickForward, pickDelete;

    private void setupPicking() {
        // тап у режимі вибору — вибрати/зняти (самі рядки при цьому нічого не відкривають)
        final int slop = ViewConfiguration.get(this).getScaledTouchSlop();
        messagesRecyclerView.addOnItemTouchListener(new RecyclerView.SimpleOnItemTouchListener() {
            float x0, y0;
            long t0;

            @Override
            public boolean onInterceptTouchEvent(@NonNull RecyclerView rv, @NonNull MotionEvent e) {
                if (messageAdapter == null || !messageAdapter.isPicking()) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = e.getX();
                        y0 = e.getY();
                        t0 = e.getEventTime();
                        return false;
                    case MotionEvent.ACTION_UP:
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
        ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
        if (header == null) return;
        if (pickBar == null) {
            pickBar = HeaderBar.create(header, R.id.avatarWrapper);
            pickBar.addView(HeaderBar.icon(this, R.drawable.lu_ic_close, 0, L.t("Скасувати"), v -> endPicking()));
            pickCount = new TextView(this);
            pickCount.setTextSize(17);
            pickCount.setTypeface(LuFont.extrabold());
            pickCount.setTextColor(getColor(R.color.lu_text_primary));
            pickCount.setPadding((int) dpToPx(12), 0, 0, 0);
            pickBar.addView(pickCount, new LinearLayout.LayoutParams(0, -2, 1f));
            pickReply = HeaderBar.icon(this, R.drawable.lu_ic_reply, 0, L.t("Відповісти"), v -> replyPicked());
            pickCopy = HeaderBar.icon(this, R.drawable.lu_ic_copy, 0, L.t("Копіювати"), v -> copyPicked());
            pickForward = HeaderBar.icon(this, R.drawable.lu_ic_forward, 0, L.t("Переслати"), v -> forwardPicked());
            pickDelete = HeaderBar.icon(this, R.drawable.lu_ic_delete, 0, L.t("Видалити"), v -> deletePicked());
            for (View v : new View[]{pickReply, pickCopy, pickForward, pickDelete}) {
                LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
                lp.setMarginStart((int) dpToPx(6));
                pickBar.addView(v, lp);
            }
            ((ImageView) pickDelete).setColorFilter(getColor(R.color.lu_error));
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        messageAdapter.setPicking(true);
        HeaderBar.swap(header, pickBar, true);
        int pos = positionOf(first);
        onPickToggled(pos >= 0 ? messageAdapter.togglePick(pos) : 0);
    }

    /** Позиція повідомлення в списку: той самий об'єкт або (після оновлення з сервера) той самий id. */
    private int positionOf(Message m) {
        if (m == null) return -1;
        int p = messageList.indexOf(m);
        return p >= 0 ? p : indexOfId(m.getId());
    }

    private void endPicking() {
        if (messageAdapter == null || !messageAdapter.isPicking()) return;
        messageAdapter.setPicking(false);
        ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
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
        List<String> pickedIds = new ArrayList<>();
        for (Message m : ms) pickedIds.add(m.getId());
        // відповісти на кілька: кнопка з'являється на 2–5 вибраних (у каналі без права писати — ні)
        boolean canWrite = findViewById(R.id.chatInputContainer) != null && findViewById(R.id.chatInputContainer).getVisibility() == View.VISIBLE;
        if (pickReply != null) pickReply.setVisibility(canWrite && MultiReply.canReply(pickedIds) ? View.VISIBLE : View.GONE);
        setEnabledSoft(pickCopy, anyText);
        setEnabledSoft(pickForward, anyForward);
        setEnabledSoft(pickDelete, allMine || canModerate());
    }

    private static void setEnabledSoft(View v, boolean on) {
        if (v == null) return;
        v.setEnabled(on);
        v.setAlpha(on ? 1f : 0.3f);
    }

    /** Текст для копіювання: звичайний текст або підпис до фото/відео. */
    private static String pickText(Message m) {
        MediaInfo mi = MediaInfo.parse(m.getRaw());
        if (mi.type == MediaInfo.Type.TEXT && m.getImageUrl() == null) {
            String t = m.getContent();
            return t != null && !t.trim().isEmpty() ? t : null;
        }
        return mi.type == MediaInfo.Type.IMAGE || mi.type == MediaInfo.Type.VIDEO
                ? mi.caption : null;
    }

    private void copyPicked() {
        List<Message> ms = messageAdapter.pickedMessages();
        Set<String> senders = new HashSet<>();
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

    private void replyPicked() {
        List<Message> ms = messageAdapter.pickedMessages();
        endPicking();
        startMultiReply(ms);
    }

    private void forwardPicked() {
        List<Message> ms = messageAdapter.pickedMessages();
        endPicking();
        ForwardSheet.show(this, ms, currentUserId, myName());
    }

    private void deletePicked() {
        final List<Message> ms = messageAdapter.pickedMessages();
        if (ms.isEmpty()) return;
        new AlertDialog.Builder(this)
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

    /** Адмін видаляє чуже повідомлення: спершу підтвердження з ім'ям автора. */
    private void confirmModeratorDelete(Message m) {
        String who = participantName(m.getSenderId()) != null ? participantName(m.getSenderId()) : m.getSenderName();
        new AlertDialog.Builder(this)
                .setTitle(L.t("Видалити повідомлення?"))
                .setMessage((who != null && !who.isEmpty() ? L.t("Автор:") + " " + who + "\n\n" : "")
                        + L.t("Як адміністратор, ви видалите його в усіх учасників. Скасувати це не можна."))
                .setPositiveButton(L.t("Видалити"), (d, w) -> deleteMessage(m))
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
                String low = error != null ? error.toLowerCase(Locale.ROOT) : "";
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

    // Закріплене повідомлення

    private static Object pinListenerOwner;
    private LinearLayout pinnedBar;
    private TextView pinnedText;
    private String pinnedShownId;

    /** Смужка під шапкою: «📌 Закріплене · текст» (тап — до повідомлення, ✕ — відкріпити). */
    private void setupPinnedBar() {
        ConstraintLayout header = findViewById(R.id.chatHeaderLayout);
        if (header == null || chatId == null) return;
        int acc = LuTheme.accent(this);
        pinnedBar = new LinearLayout(this);
        pinnedBar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable bg = new GradientDrawable();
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
        label.setTypeface(LuFont.bold());
        label.setTextColor(acc);
        col.addView(label);
        pinnedText = new TextView(this);
        pinnedText.setTextSize(13.5f);
        pinnedText.setSingleLine(true);
        pinnedText.setEllipsize(TextUtils.TruncateAt.END);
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
        ConstraintLayout.LayoutParams lp =
                new ConstraintLayout.LayoutParams(0, -2);
        lp.startToStart = ConstraintLayout.LayoutParams.PARENT_ID;
        lp.endToEnd = ConstraintLayout.LayoutParams.PARENT_ID;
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
            pinnedBar.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL)
                    .setInterpolator(Motion.DECEL).start();
        } else {
            pinnedBar.animate().alpha(0f).setDuration(Motion.FAST)
                    .withEndAction(() -> { if (pinnedShownId == null) pinnedBar.setVisibility(View.GONE); }).start();
        }
    }

    private void pinMessage(Message m) {
        if (chatId == null) return;
        chatRepository.pinMessage(chatId, m, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() { }
            @Override public void onError(String error) {
                String low = error != null ? error.toLowerCase(Locale.ROOT) : "";
                Toast.makeText(ChatActivity.this, low.contains("admin") ? L.t("Закріплювати можуть лише адміністратори")
                        : L.t("Не вдалося закріпити: ") + error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // Хто прочитав (групи)

    private void showReaders(Message m) {
        chatRepository.readers(m.getId(), new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(JsonObject r) {
                if (isFinishing() || isDestroyed()) return;
                JsonArray arr = EdgeClient.arr(r, "readers");
                List<String> rows = new ArrayList<>();
                for (JsonElement e : arr) {
                    JsonObject o = e.getAsJsonObject();
                    String n = ((nz(EdgeClient.str(o, "first_name")) + " "
                            + nz(EdgeClient.str(o, "last_name"))).trim());
                    if (n.isEmpty()) n = L.t("Користувач");
                    rows.add(n + "  ·  " + whenShort(EdgeClient.str(o, "read_at")));
                }
                AlertDialog.Builder b = new AlertDialog.Builder(ChatActivity.this)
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

    static String nz(String s) { return s != null ? s : ""; }

    /** «12:30» сьогодні, інакше «13.11 12:30». */
    static String whenShort(String iso) {
        if (iso == null) return "";
        try {
            ZonedDateTime t = OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault());
            boolean today = t.toLocalDate().equals(LocalDate.now());
            return t.format(DateTimeFormatter.ofPattern(today ? "HH:mm" : "dd.MM HH:mm"));
        } catch (Exception e) {
            return "";
        }
    }

    // Відкладені повідомлення — у ChatScheduled

    private final ChatScheduled chatScheduled = new ChatScheduled(this);

    private void setupScheduled() { chatScheduled.setupScheduled(); }

    /** Для ChatScheduled: відповідь, на яку планують (і закрити панель). */
    String scheduledReplyId() { return takeReplyId(); }

    // Підпис до фото/відео

    /** Правка підпису (не тексту): «Надіслати» з порожнім полем прибирає підпис. */
    private boolean captionEdit;
    /** id → новий content медіа, поки сервер не підтвердив (перезавантаження списку не відкочує). */
    private final Map<String, String> pendingRaw = new HashMap<>();

    /** Повідомлення, у якому зберігається підпис: в альбомі — те, що вже має підпис, інакше перше. */
    private Message captionTarget(Message m) {
        if (messageAdapter == null) return m;
        List<Message> all = messageAdapter.albumMembers(m);
        for (Message x : all) if (MediaInfo.parse(x.getRaw()).caption != null) return x;
        return all.isEmpty() ? m : all.get(0);
    }

    private void startCaptionEdit(Message m) {
        Message t = captionTarget(m);
        if (t == null || t.getId() == null) return;
        String cap = MediaInfo.parse(t.getRaw()).caption;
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
        MediaInfo mi = MediaInfo.parse(t.getRaw());
        String old = mi.caption != null ? mi.caption : "";
        if (old.equals(cap)) return;
        String prefix = mi.type == MediaInfo.Type.VIDEO ? "VIDEO:" : "IMAGE:";
        String name = mi.name != null ? mi.name : (mi.type == MediaInfo.Type.VIDEO ? "video.mp4" : "photo.jpg");
        final String raw = prefix + mi.url + "|" + name + MediaInfo.extras(cap, mi.album);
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

    // Дзвінки

    private Boolean pendingCallVideo;
    private final ActivityResultLauncher<String[]> callPerms =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), res -> {
                Boolean v = pendingCallVideo;
                pendingCallVideo = null;
                if (v == null) return;
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED) startCall(v);
                else Toast.makeText(this, L.t("Для дзвінка потрібен доступ до мікрофона"), Toast.LENGTH_SHORT).show();
            });

    private void setupCallButtons() {
        View box = findViewById(R.id.chatCallButtons);
        if (box == null) return;
        boolean can = isPrivateChat() && otherUserId != null && !"notes".equals(chatType) && !Bots.isBot(otherUserId)
                && RemoteConfig.on(RemoteConfig.CALLS);
        box.setVisibility(View.VISIBLE); // тут і кнопка пошуку
        findViewById(R.id.btnVoiceCall).setVisibility(can ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnVideoCall).setVisibility(can ? View.VISIBLE : View.GONE);
        findViewById(R.id.btnVoiceCall).setOnClickListener(v -> requestCall(false));
        findViewById(R.id.btnVideoCall).setOnClickListener(v -> requestCall(true));
    }

    // Ланцюжок і тотем пари (як на десктопі)

    private View streakChip;
    private TotemView streakTotem;
    private ImageView streakCount;
    private Streak streak;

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
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setPadding(Math.round(3 * dp), 0, Math.round(10 * dp), 0);
        FrameLayout holder = new FrameLayout(this);
        GradientDrawable hb = new GradientDrawable();
        hb.setShape(GradientDrawable.OVAL);
        hb.setColor(getColor(R.color.lu_tile_icon_bg));
        holder.setBackground(hb);
        streakTotem = new TotemView(this);
        holder.addView(streakTotem, new FrameLayout.LayoutParams(Math.round(26 * dp), Math.round(26 * dp), Gravity.CENTER));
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
                ChatRepository.STREAKS.put(chatId, s);
                applyStreak(s);
            });
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Math.round(34 * dp));
        lp.setMarginEnd(Math.round(4 * dp));
        box.addView(chip, 0, lp);
        streakChip = chip;
        chip.setVisibility(View.GONE);
        applyStreak(ChatRepository.STREAKS.get(chatId));
        chatRepository.totem(chatId, new ChatRepository.StreakCallback() {
            @Override public void onResult(Streak s) {
                runOnUiThread(() -> {
                    if (isFinishing() || s == null) return;
                    ChatRepository.STREAKS.put(chatId, s);
                    applyStreak(s);
                });
            }
            @Override public void onError(String message) { }
        });
    }

    // ── настрій тотема з розмови ──
    private TotemView.Mood totemMood;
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

    private void applyStreak(Streak s) {
        if (streakChip == null) return;
        if (botPartner()) { streakChip.setVisibility(View.GONE); return; } // у ботів немає ланцюжка й тотема
        streak = s;
        if (s == null || !s.any()) { streakChip.setVisibility(View.GONE); return; }
        float dp = getResources().getDisplayMetrics().density;
        int accent = LuTheme.accent(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(17 * dp);
        if (s.atRisk()) {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(Math.max(1, Math.round(dp)), getColor(R.color.lu_text_hint), 4 * dp, 3 * dp);
        } else {
            bg.setColor(ColorUtils.setAlphaComponent(accent, 0x1A));
            bg.setStroke(Math.max(1, Math.round(dp)), ColorUtils.setAlphaComponent(accent, 0x38));
        }
        streakChip.setBackground(bg);
        streakTotem.set(s, true);
        if (!moodLoop && messagesRecyclerView != null) { moodLoop = true; messagesRecyclerView.postDelayed(moodTick, 1200); }
        if (s.visible()) {
            streakCount.setImageDrawable(new StreakBadge(this, s, null, 13f));
            streakCount.setVisibility(View.VISIBLE);
            streakChip.setPadding(Math.round(3 * dp), 0, Math.round(10 * dp), 0);
        } else {
            streakCount.setVisibility(View.GONE);
            streakChip.setPadding(Math.round(3 * dp), 0, Math.round(3 * dp), 0);
        }
        streakChip.setVisibility(View.VISIBLE);
    }

    // Звернення за ~тегами

    private Mentions mentions;

    private void setupMentions() {
        if (inputMessage == null || chatId == null || "notes".equals(chatType)) return;
        mentions = new Mentions(this, inputMessage, findViewById(R.id.inputCapsule), currentUserId);
        chatRepository.participants(chatId, new ChatRepository.JsonArrayCallback() {
            @Override public void onResult(JsonArray items) { runOnUiThread(() -> { if (mentions != null) mentions.setPeople(items); onParticipants(items); }); }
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
        if (RemoteConfig.blocked(this, RemoteConfig.CALLS)) return;
        CallManager cm = CallManager.get(this);
        if (cm.busy()) { Toast.makeText(this, L.t("Ви вже в дзвінку"), Toast.LENGTH_SHORT).show(); return; }
        if (chatId == null) return;
        List<String> need = new ArrayList<>();
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.RECORD_AUDIO);
        if (video && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) need.add(Manifest.permission.CAMERA);
        if (need.isEmpty()) { startCall(video); return; }
        pendingCallVideo = video;
        callPerms.launch(need.toArray(new String[0]));
    }

    private void startCall(boolean video) {
        CallManager.get(this).startCall(
                new CallManager.Peer(otherUserId, chatId, chatName, chatAvatarUrl, null), video);
    }

    /** Нове контекстне меню: бульбашка над розмитим чатом, панель реакцій зверху, дії знизу. */
    public void showMessageContextMenu(View fullItemRow, View messageBubble, Message message) {
        if (messageMenu != null && messageMenu.isOpen()) return;
        // Рядок міг тримати старий об'єкт: тихе оновлення замінює повідомлення в списку новими, а рядок
        // без змін не перемальовується. Беремо живий об'єкт за id — інакше «Вибрати» тощо його не знаходять.
        int live = positionOf(message);
        showMessageContextMenu(fullItemRow, messageBubble, live >= 0 ? messageList.get(live) : message, live);
    }

    private void showMessageContextMenu(View fullItemRow, View messageBubble, Message message, int live) {
        if (messageAdapter != null && messageAdapter.isPicking()) { // у режимі вибору довге натискання теж просто вибирає
            int pp = live;
            if (pp >= 0) onPickToggled(messageAdapter.togglePick(pp));
            return;
        }
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        currentSelectedMessage = message;
        boolean mine = message.getSenderId() != null && message.getSenderId().equals(currentUserId);
        MediaInfo mi = MediaInfo.parse(message.getRaw());
        MediaInfo.Type type = mi.type;
        boolean photo = message.getImageUrl() != null || type == MediaInfo.Type.IMAGE;
        boolean text = type == MediaInfo.Type.TEXT && message.getImageUrl() == null;
        boolean isCall = type == MediaInfo.Type.CALL;
        boolean savable = photo || (mi.url != null && type != MediaInfo.Type.CONTACT && !isCall);
        boolean real = message.getId() != null && !message.getId().startsWith("temp_");

        List<MessageMenu.Item> items = MessageMenu.list();
        if (mine && message.getLocalStatus() == Message.STATUS_FAILED)
            items.add(new MessageMenu.Item(R.drawable.ic_access_time, L.t("Повторити"), false, () -> retryQueued(message)));
        if (real && !isCall) items.add(new MessageMenu.Item(R.drawable.lu_ic_reply, L.t("Відповісти"), false, () -> startReply(message)));
        if (ForwardSheet.canForward(message)) items.add(new MessageMenu.Item(R.drawable.lu_ic_forward, L.t("Переслати"), false,
                () -> ForwardSheet.show(this, message, currentUserId, myName())));
        if (text) items.add(new MessageMenu.Item(R.drawable.lu_ic_copy, L.t("Копіювати"), false, () -> {
            ClipboardManager cb = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cb != null) cb.setPrimaryClip(ClipData.newPlainText("LinkUp", message.getContent()));
            Toast.makeText(this, L.t("Скопійовано"), Toast.LENGTH_SHORT).show();
        }));
        String said = type == MediaInfo.Type.VOICE ? VoiceText.text(message.getId()) : null;
        if (said != null && !said.isEmpty()) items.add(new MessageMenu.Item(R.drawable.lu_ic_copy, L.t("Копіювати текст"), false,
                () -> copyPlain(said, L.t("Скопійовано"))));
        if (mi.poll != null && real) {
            Poll.Result pr = Polls.get(message.getId());
            if (pr != null && pr.voted() && !pr.closed) items.add(new MessageMenu.Item(R.drawable.lu_ic_close_dark, L.t("Скасувати голос"), false,
                    () -> votePoll(message.getId(), mi.poll, Collections.emptySet())));
            if (pr != null && mine && !pr.closed) items.add(new MessageMenu.Item(R.drawable.lu_ic_lock, L.t("Завершити опитування"), false,
                    () -> confirmClosePoll(message, mi.poll)));
        }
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
        boolean media = type == MediaInfo.Type.IMAGE || type == MediaInfo.Type.VIDEO;
        if (mine && media && real && !"secret".equals(chatType)) {
            boolean hasCap = captionTarget(message) != null && MediaInfo.parse(captionTarget(message).getRaw()).caption != null;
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
        else if (real && canModerate()) items.add(new MessageMenu.Item(R.drawable.lu_ic_delete, L.t("Видалити для всіх"), true, () -> confirmModeratorDelete(message)));
        if (!mine && real) items.add(new MessageMenu.Item(R.drawable.lu_ic_report, L.t("Поскаржитися"), true, () -> ReportSheet.message(this, chatId, message.getId())));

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

    // Реакції

    /** Поставити / зняти реакцію: одразу на екрані, потім звіряємо з сервером. */
    public void toggleReaction(Message m, String emoji) {
        if (m == null || emoji == null || m.getId() == null || m.getId().startsWith("temp_")) return;
        List<Message.Reaction> old = m.getReactions();
        String myOld = m.myReaction();
        boolean adding = !emoji.equals(myOld);
        if (adding) UiSounds.play(this, UiSounds.TAP);
        User cu = new SessionManager(this).getCurrentUser();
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
        if (adding && !present) next.add(new Message.Reaction(emoji, 1, true, Collections.singletonList(me)));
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
        String quick = AppPrefs.quickReaction(this);
        boolean adding = !quick.equals(m.myReaction());
        toggleReaction(m, quick);
        if (!adding) return;
        Drawable e = LuVector.emoji(this, quick);
        if (e == null) return;
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        ImageView burst = new ImageView(this);
        burst.setImageDrawable(e);
        int size = Math.round(dpToPx(64));
        decor.addView(burst, new FrameLayout.LayoutParams(size, size));
        int[] dl = new int[2];
        decor.getLocationOnScreen(dl);
        burst.setX(rawX - dl[0] - size / 2f);
        burst.setY(rawY - dl[1] - size / 2f);
        burst.setScaleX(0.2f);
        burst.setScaleY(0.2f);
        burst.setRotation(-18f);
        burst.animate().scaleX(1.25f).scaleY(1.25f).rotation(8f).setDuration(Motion.NORMAL)
                .setInterpolator(Motion.POP)
                .withEndAction(() -> burst.animate().translationYBy(-dpToPx(46)).alpha(0f).scaleX(0.8f).scaleY(0.8f)
                        .setDuration(Motion.SLOW).setInterpolator(new AccelerateInterpolator())
                        .withEndAction(() -> decor.removeView(burst)).start()).start();
    }

    private void closeMessageContextMenu() {
        contextMenuDimBackground.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        animateBackgroundBlur(false);

        contextMenuPanel.animate()
                .alpha(0f)
                .scaleX(0.8f)
                .scaleY(0.8f)
                .setDuration(Motion.FAST)
                .start();

        clonedMessageContainer.animate()
                .scaleX(1f)
                .scaleY(1f)
                .translationY(originalMessageY)
                .setDuration(Motion.NORMAL)
                .setInterpolator(new DecelerateInterpolator()) // Плавне гальмування
                .withEndAction(() -> {
                    // Спершу проявляємо оригінал, інакше блимає
                    if (currentSelectedMessageView != null) {
                        currentSelectedMessageView.setAlpha(1f);
                        currentSelectedMessageView = null;
                    }
                    // і лише потім ховаємо клон
                    messageContextMenuOverlay.setVisibility(View.GONE);
                    clonedMessageContainer.removeAllViews();
                })
                .start();
    }

    // М'який хардверний блюр (БЕЗ блюру самої фотки)
    private void animateBackgroundBlur(boolean show) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Беремо конкретні елементи заднього плану, а НЕ весь екран
            View messages = findViewById(R.id.messagesRecyclerView);
            View header = findViewById(R.id.chatHeaderLayout);
            View input = findViewById(R.id.chatInputContainer);

            RenderEffect blurEffect = null;

            if (show && !Perf.isLowEnd(this)) {
                // Створюємо блюр тільки якщо треба показати
                blurEffect = RenderEffect.createBlurEffect(15f, 15f, Shader.TileMode.CLAMP);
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
        InputMethodManager imm0 = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm0 != null && inputMessage != null) imm0.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        PartnerProfile.show(this, smallAvatar, userId, avatarUrl, knownName(userId), profileHost());
    }

    /** Картка групи / каналу (тап по шапці). */
    public void expandGroupProfile() {
        InputMethodManager imm0 = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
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
            @Override public Streak streak() { return streak; }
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
            @Override public void pickImage(Consumer<Uri> cb) {
                pickedImage = cb;
                imagePicker.launch(new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build());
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
        decor.addView(photoPreviewOverlay, new FrameLayout.LayoutParams(-1, -1));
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
        decor.addView(ov, new FrameLayout.LayoutParams(-1, -1));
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
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);

        // Зберігаємо посилання на маленьку аватарку
        this.currentHiddenSmallAvatarView = smallAvatar;

        // Що вже знаємо — показуємо одразу (ім'я з шапки чи повідомлень), решта підтягнеться
        String known = knownName(userId);
        profileInfoName.setTypeface(LuFont.extrabold());
        profileInfoName.setText(known != null ? known : L.t("Завантаження…"));
        profileInfoEmail.setText("");
        profileInfoAbout.setText("");
        LinearLayout panel0 = (LinearLayout) profileInfoPanel;
        View oldLinks = panel0.findViewWithTag("profileLinks");
        if (oldLinks != null) panel0.removeView(oldLinks);

        // Ставимо картинку: з маленької (миттєво) → велика; без фото — літера на акцентному тлі
        if (avatarUrl != null && !avatarUrl.isEmpty()) {
            Glide.with(this).load(Img.avatarLarge(avatarUrl))
                    .placeholder(smallAvatar.getDrawable())
                    .into(profileExpandedAvatar);
        } else {
            Glide.with(this).clear(profileExpandedAvatar);
            profileExpandedAvatar.setImageBitmap(letterAvatar(known));
        }

        // Скидаємо координати
        profileExpandedAvatar.setTranslationX(0f);
        profileExpandedAvatar.setTranslationY(0f);
        profileExpandedAvatar.setScaleX(1f);
        profileExpandedAvatar.setScaleY(1f);

        // Робимо оверлей ВИДИМИМ, але повністю ПРОЗОРИМ для розрахунків
        userProfileOverlay.setAlpha(0f);
        userProfileOverlay.setVisibility(View.VISIBLE);

        // Чекаємо ідеального розрахунку розмірів від системи
        userProfileOverlay.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override
            public void onGlobalLayout() {
                userProfileOverlay.getViewTreeObserver().removeOnGlobalLayoutListener(this);

                int largeWidth = profileExpandedAvatar.getWidth();
                int largeHeight = profileExpandedAvatar.getHeight();

                if (largeWidth <= 0 || largeHeight <= 0) {
                    userProfileOverlay.setVisibility(View.GONE);
                    return;
                }

                // Збираємо координати центрів картинок
                int[] smallLoc = new int[2];
                smallAvatar.getLocationInWindow(smallLoc);
                float smallCenterX = smallLoc[0] + smallAvatar.getWidth() / 2f;
                float smallCenterY = smallLoc[1] + smallAvatar.getHeight() / 2f;

                int[] largeLoc = new int[2];
                profileExpandedAvatar.getLocationInWindow(largeLoc);
                float largeCenterX = largeLoc[0] + largeWidth / 2f;
                float largeCenterY = largeLoc[1] + largeHeight / 2f;

                // Відстань між центрами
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

                // Зникнення
                // Перед самим початком анімації робимо оригінал невидимим (INVISIBLE),
                // щоб він продовжував займати місце, але не малювався.
                if (currentHiddenSmallAvatarView != null) {
                    currentHiddenSmallAvatarView.setVisibility(View.INVISIBLE);
                }

                // Запуск анімації
                userProfileOverlay.setAlpha(1f);
                // кругла аватарка плавно стає заокругленим квадратом
                if (profileShape == null && profileExpandedAvatar instanceof ShapeableImageView)
                    profileShape = ((ShapeableImageView) profileExpandedAvatar).getShapeAppearanceModel();
                if (profileShape == null) profileShape = new ShapeAppearanceModel();
                float finalCorner = profileShape.getTopLeftCornerSize().getCornerSize(new RectF(0, 0, largeWidth, largeHeight));
                morphProfileCorners(largeWidth / 2f, finalCorner, 300);

                profileDimBackground.setAlpha(0f);
                profileDimBackground.animate().alpha(1f).setDuration(Motion.NORMAL).start();
                animateBackgroundBlur(true);

                profileExpandedAvatar.animate()
                        .translationX(0f)
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(Motion.SLOW)
                        .setInterpolator(Motion.POP)
                        .start();

                profileInfoPanel.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(100)
                        .setDuration(Motion.NORMAL)
                        .setInterpolator(new DecelerateInterpolator())
                        .start();

                // Дані профілю
                if (userId != null) {
                    SettingsRepository.cachedProfile("get", r -> {
                        JsonObject u = EdgeClient.obj(r, "user");
                        if (u == null || userProfileOverlay.getVisibility() != View.VISIBLE) return;
                        bindProfileOverlay(u);
                    }, err -> profileInfoName.setText(L.t("Помилка завантаження")), "userId", userId);
                }
            }
        });
    }

    /** Профіль співрозмовника з Premium-оформленням: градієнт імені, емодзі, значок, акцент і посилання. */
    private void bindProfileOverlay(JsonObject u) {
        String first = EdgeClient.str(u, "firstName");
        if (first == null) first = EdgeClient.str(u, "first_name");
        String last = EdgeClient.str(u, "lastName");
        if (last == null) last = EdgeClient.str(u, "last_name");
        String full = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
        ProfileStyle st = ProfileStyle.from(u.get("profile_style"));
        boolean premium = EdgeClient.bool(u, "premium");
        ProfileDecor.decorateName(profileInfoName, full.isEmpty() ? L.t("Користувач") : full, st, premium,
                LuFont.extrabold(), getColor(R.color.lu_text_primary));
        String email = EdgeClient.str(u, "email");
        String tag = EdgeClient.str(u, "link_tag");
        StringBuilder sub = new StringBuilder();
        if (tag != null && !tag.isEmpty()) sub.append("~").append(tag);
        if (email != null && !email.isEmpty()) sub.append(sub.length() > 0 ? " · " : "").append(email);
        profileInfoEmail.setText(sub.length() > 0 ? sub : L.t("Пошта прихована"));
        int[] pal = ProfileDecor.palette(st, EdgeClient.str(u, "aura_color"));
        profileInfoEmail.setTextColor(pal[0]);
        String about = EdgeClient.str(u, "aboutMe");
        profileInfoAbout.setText(about != null && !about.isEmpty() ? about : L.t("Немає інформації"));

        // Посилання — пігулки під "Про себе"
        LinearLayout panel = (LinearLayout) profileInfoPanel;
        View old = panel.findViewWithTag("profileLinks");
        if (old != null) panel.removeView(old);
        if (st != null && !st.links.isEmpty()) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setTag("profileLinks");
            for (ProfileStyle.Link l : st.links) {
                TextView t = new TextView(this);
                t.setText("🔗  " + l.title);
                t.setTextColor(pal[0]);
                t.setTextSize(14.5f);
                t.setTypeface(LuFont.bold());
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dpToPx(14));
                g.setColor((pal[0] & 0x00FFFFFF) | 0x1F000000);
                t.setBackground(g);
                t.setPadding((int) dpToPx(14), (int) dpToPx(10), (int) dpToPx(14), (int) dpToPx(10));
                t.setOnClickListener(v -> {
                    SafeLinks.open(this, l.url);
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
                lp.topMargin = (int) dpToPx(8);
                box.addView(t, lp);
            }
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = (int) dpToPx(10);
            panel.addView(box, bl);
        }
    }

    private void closeUserProfile() {
        if (profileClosing || userProfileOverlay.getVisibility() != View.VISIBLE) return;
        profileClosing = true;
        if (profileShape != null && profileExpandedAvatar.getWidth() > 0) {
            float w = profileExpandedAvatar.getWidth();
            morphProfileCorners(profileShape.getTopLeftCornerSize().getCornerSize(new RectF(0, 0, w, w)), w / 2f, 250);
        }
        profileDimBackground.animate().alpha(0f).setDuration(Motion.NORMAL).start();
        animateBackgroundBlur(false);

        profileInfoPanel.animate()
                .alpha(0f)
                .translationY(50f)
                .setDuration(Motion.FAST)
                .start();

        profileExpandedAvatar.animate()
                .translationX(profileAvatarOriginalX)
                .translationY(profileAvatarOriginalY)
                .scaleX(profileAvatarOriginalScale)
                .scaleY(profileAvatarOriginalScale)
                .setDuration(Motion.NORMAL)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> {
                    userProfileOverlay.setVisibility(View.GONE);

                    // Поява
                    // Як тільки анімація завершилася, повертаємо оригінал на місце.
                    if (currentHiddenSmallAvatarView != null) {
                        currentHiddenSmallAvatarView.setVisibility(View.VISIBLE);
                        currentHiddenSmallAvatarView = null; // Очищаємо посилання
                    }

                    profileClosing = false;
                    if (profileShape != null && profileExpandedAvatar instanceof ShapeableImageView)
                        ((ShapeableImageView) profileExpandedAvatar).setShapeAppearanceModel(profileShape);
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
    private ShapeAppearanceModel profileShape;

    /** Кути великої аватарки: від кола (половина ширини) до заокругленого квадрата й назад. */
    private void morphProfileCorners(float from, float to, long ms) {
        if (!(profileExpandedAvatar instanceof ShapeableImageView) || profileShape == null) return;
        ShapeableImageView iv = (ShapeableImageView) profileExpandedAvatar;
        ValueAnimator va = ValueAnimator.ofFloat(from, to);
        va.setDuration(ms);
        va.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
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
    private Bitmap letterAvatar(String name) {
        int s = 480;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, s, s, LuTheme.accent(this),
                LuTheme.accentEnd(this), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, s, s, p);
        String n = name != null ? name.trim() : "";
        String letter = n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase();
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(Color.WHITE);
        t.setTextSize(s * 0.42f);
        t.setTypeface(LuFont.bold());
        t.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = t.getFontMetrics();
        c.drawText(letter, s / 2f, s / 2f - (fm.ascent + fm.descent) / 2f, t);
        return b;
    }

    // Жести (як у Telegram)
    // Свайп вправо — назад (чат їде за пальцем, під ним головний екран); у фото — тягни вгору/вниз, щоб закрити
    // (щипок — зум, його робить PhotoView); у профілі співрозмовника — тягни вниз, щоб закрити.

    private static final int G_NONE = 0, G_BACK = 1, G_PHOTO = 2, G_PROFILE = 3;
    private int gCandidate, gMode, gSlop = -1;
    private float gDownX, gDownY;
    private VelocityTracker gVel;
    private View[] gScene;

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (gesture(e)) return true;
        return super.dispatchTouchEvent(e);
    }

    private boolean gesture(MotionEvent e) {
        if (gSlop < 0) gSlop = ViewConfiguration.get(this).getScaledTouchSlop();
        int act = e.getActionMasked();
        if (act == MotionEvent.ACTION_DOWN) {
            gMode = G_NONE;
            gDownX = e.getRawX();
            gDownY = e.getRawY();
            gCandidate = pickGesture(e);
            if (gVel != null) { gVel.recycle(); gVel = null; }
            if (gCandidate != G_NONE) gVel = VelocityTracker.obtain();
        }
        if (gCandidate == G_NONE && gMode == G_NONE) return false;
        if (gVel != null) gVel.addMovement(e);
        float dx = e.getRawX() - gDownX, dy = e.getRawY() - gDownY;
        switch (act) {
            case MotionEvent.ACTION_POINTER_DOWN:
                if (gMode == G_NONE) gCandidate = G_NONE; // другий палець — це щипок, не наш жест
                return gMode != G_NONE;
            case MotionEvent.ACTION_MOVE: {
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
                    MotionEvent c = MotionEvent.obtain(e);
                    c.setAction(MotionEvent.ACTION_CANCEL);
                    super.dispatchTouchEvent(c); // кнопки й списки під пальцем відпускають дотик
                    c.recycle();
                    onGestureStart();
                }
                onGestureMove(dx, dy);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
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
                onGestureEnd(mode, dx, dy, vx, vy, act == MotionEvent.ACTION_CANCEL);
                return true;
            }
        }
        return gMode != G_NONE;
    }

    private int pickGesture(MotionEvent e) {
        if (userProfileOverlay != null && userProfileOverlay.getVisibility() == View.VISIBLE) return profileClosing ? G_NONE : G_PROFILE;
        if (photoPreviewOverlay != null && photoPreviewOverlay.getVisibility() == View.VISIBLE) return G_PHOTO;
        if (!canSwipeBack()) return G_NONE;
        if (blocksHorizontal(getWindow().getDecorView(), (int) e.getRawX(), (int) e.getRawY())) return G_NONE;
        return G_BACK;
    }

    /** Свайп назад можливий, лише коли поверх чату нічого не відкрито. */
    private static boolean isAncestor(View maybeParent, View child) {
        for (ViewParent p = child != null ? child.getParent() : null; p != null; p = p.getParent())
            if (p == maybeParent) return true;
        return false;
    }

    private boolean canSwipeBack() {
        if (transitionRunning || isFinishing()) return false;
        if (AttachSheet.isOpen()) return false;
        if (messageMenu != null && messageMenu.isOpen()) return false;
        View vo = findViewById(R.id.videoOverlay);
        if (vo != null && vo.getVisibility() == View.VISIBLE) return false;
        if (messageContextMenuOverlay != null && messageContextMenuOverlay.getVisibility() == View.VISIBLE) return false;
        if (attachmentDimBackground != null && attachmentDimBackground.getVisibility() == View.VISIBLE) return false;
        if (bottomSheetBehavior != null && bottomSheetBehavior.getState() == BottomSheetBehavior.STATE_EXPANDED) return false;
        View[] sc = DepthTransition.scene(this);
        if (sc == null && (depthTransition || !DepthTransition.hasBackdrop())) return false; // v3: знімок ставимо під час жесту
        View content = findViewById(android.R.id.content);
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        for (int i = 0; i < decor.getChildCount(); i++) {
            View v = decor.getChildAt(i);
            if (sc != null && (v == sc[0] || v == sc[1] || v == sc[2])) continue;
            if (sc == null && (v == content || isAncestor(v, content))) continue;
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
        if (v instanceof WaveformView || v instanceof SeekBar
                || v instanceof HorizontalScrollView) return true;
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
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && inputMessage != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
            gScene = depthTransition ? DepthTransition.scene(this) : DepthTransition.swipeScene(this);
            if (gScene != null) {
                gScene[2].animate().cancel();
                gScene[2].setElevation(Perf.isVeryLow(this) ? 0f : dpToPx(18));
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
        morphInput(x, p);
        View header = findViewById(R.id.chatHeaderLayout);
        if (header != null && !depthTransition) { // шапка стоїть на місці й тане — під нею проступає шапка головного
            header.setTranslationX(x > 0f ? -x : 0f);
            header.setAlpha(Math.max(0f, 1f - p * 1.6f));
        }
    }

    private boolean liveOpen;
    private Drawable liveOldBg;

    /** Чат виїжджає над знімком головного (як закриття свайпом, тільки навпаки). */
    private void runLiveOpen() {
        if (!liveOpen) return;
        liveOpen = false;
        gScene = DepthTransition.swipeScene(this);
        if (gScene == null) return;
        float W = getWindow().getDecorView().getWidth();
        gScene[2].setElevation(Perf.isVeryLow(this) ? 0f : dpToPx(18));
        applyBack(W);
        View card = gScene[2];
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null); // їде готовою картинкою — без перемальовування щокадру
        ValueAnimator va = ValueAnimator.ofFloat(W, 0f);
        va.setDuration(380);
        va.setInterpolator(new PathInterpolator(0.2f, 0.85f, 0.25f, 1f));
        va.addUpdateListener(an -> applyBack((float) an.getAnimatedValue()));
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) {
                card.setLayerType(View.LAYER_TYPE_NONE, null);
                if (liveOldBg != null) { getWindow().setBackgroundDrawable(liveOldBg); liveOldBg = null; }
                if (gScene != null) { gScene[2].setElevation(0f); gScene[0].setTranslationX(0f); DepthTransition.swipeIdle(gScene); }
            }
        });
        // старт — через два кадри: перший кадр чату важкий (розмітка, список), і анімація на ньому «смикалась»
        card.postOnAnimation(() -> card.postOnAnimation(va::start));
    }

    /** Закриття стрілкою чи «назад»: те саме, що свайп до кінця. false — знімка немає. */
    private boolean liveClose() {
        if (depthTransition || !canSwipeBack() || !DesignConcept.motion()) return false;
        gScene = DepthTransition.swipeScene(this);
        if (gScene == null) return false;
        transitionRunning = true;
        float W = getWindow().getDecorView().getWidth();
        gScene[2].setElevation(Perf.isVeryLow(this) ? 0f : dpToPx(18));
        ValueAnimator va = ValueAnimator.ofFloat(0f, W);
        va.setDuration(330);
        va.setInterpolator(new PathInterpolator(0.3f, 0f, 0.15f, 1f));
        va.addUpdateListener(an -> applyBack((float) an.getAnimatedValue()));
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) {
                if (chatId != null && !messageList.isEmpty()) ChatRepository.memoPut(chatId, new ArrayList<>(messageList));
                DepthTransition.clear();
                if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0);
                finish();
                //noinspection deprecation
                overridePendingTransition(0, 0);
            }
        });
        va.start();
        return true;
    }

    private int[] capHome; // поле вводу у вікні до жесту: x, y, w, h
    private final List<ViewGroup> capUnclipped = new ArrayList<>();

    /**
     * Як у Telegram: поле вводу не їде разом із чатом, а перетікає в панель вкладок головного —
     * на кінці жесту стоїть рівно на її місці й тане, відкриваючи її (вона на знімку під чатом).
     */
    private void morphInput(float x, float p) {
        int[] tab = depthTransition ? null : getIntent().getIntArrayExtra("lu_tab_rect");
        View cap = findViewById(R.id.inputCapsule), send = findViewById(R.id.btnSend);
        if (tab == null || cap == null) return;
        if (x <= 0f) {
            cap.setTranslationX(0f); cap.setTranslationY(0f); cap.setScaleX(1f); cap.setScaleY(1f); cap.setAlpha(1f);
            for (int i = 0; cap instanceof ViewGroup && i < ((ViewGroup) cap).getChildCount(); i++) ((ViewGroup) cap).getChildAt(i).setAlpha(1f);
            if (send != null) send.setAlpha(1f);
            capHome = null;
            for (ViewGroup g : capUnclipped) g.setClipChildren(true);
            capUnclipped.clear();
            return;
        }
        if (capHome == null) {
            // поле виходить за межі чату — предки на час жесту не обрізають
            for (ViewParent q = cap.getParent(); q instanceof ViewGroup; q = q.getParent()) {
                ViewGroup g = (ViewGroup) q;
                if (g.getClipChildren()) { g.setClipChildren(false); capUnclipped.add(g); }
            }
            int[] l = new int[2];
            cap.getLocationInWindow(l);
            capHome = new int[]{l[0] - Math.round(cap.getTranslationX()) - Math.round(x), l[1] - Math.round(cap.getTranslationY()),
                    cap.getWidth(), cap.getHeight()};
        }
        float e = (float) (1 - Math.pow(1 - p, 2)); // швидше на початку — форма міняється ще під пальцем
        float tw = capHome[2] + (tab[2] - capHome[2]) * e, th = capHome[3] + (tab[3] - capHome[3]) * e;
        float tl = capHome[0] + (tab[0] - capHome[0]) * e, tt = capHome[1] + (tab[1] - capHome[1]) * e;
        cap.setPivotX(0f);
        cap.setPivotY(0f);
        cap.setScaleX(tw / Math.max(1, capHome[2]));
        cap.setScaleY(th / Math.max(1, capHome[3]));
        cap.setTranslationX(tl - capHome[0] - x); // компенсуємо зсув чату — поле живе у вікні, не в чаті
        cap.setTranslationY(tt - capHome[1]);
        float inner = Math.max(0f, 1f - p * 2.2f);
        for (int i = 0; cap instanceof ViewGroup && i < ((ViewGroup) cap).getChildCount(); i++) ((ViewGroup) cap).getChildAt(i).setAlpha(inner);
        if (send != null) send.setAlpha(inner);
        cap.setAlpha(Math.max(0f, 1f - p * 1.25f)); // поступово віддає місце панелі вкладок під ним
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
        Interpolator decel = new PathInterpolator(0.2f, 0f, 0f, 1f);
        Interpolator spring = Motion.POP;
        if (mode == G_BACK) {
            if (gScene == null) return;
            float W = getWindow().getDecorView().getWidth();
            float x = Math.max(0f, dx);
            boolean go = !cancel && (x > W * 0.33f || vx > 900 * d) && vx > -250 * d;
            ValueAnimator va = ValueAnimator.ofFloat(x, go ? W : 0f);
            va.setDuration(go ? Math.round(80 + 220 * (1f - x / Math.max(1f, W))) : 320);
            va.setInterpolator(go ? decel : spring);
            va.addUpdateListener(an -> applyBack((float) an.getAnimatedValue()));
            va.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator an) {
                    if (go) {
                        if (chatId != null && !messageList.isEmpty()) ChatRepository.memoPut(chatId, new ArrayList<>(messageList));
                        DepthTransition.clear();
                        if (Build.VERSION.SDK_INT >= 34) overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0); // уже доїхали — без другої анімації
                        finish();
                        //noinspection deprecation
                        overridePendingTransition(0, 0);
                    } else if (gScene != null) {
                        gScene[2].setElevation(0f);
                        gScene[0].setTranslationX(0f);
                        if (!depthTransition) DepthTransition.swipeIdle(gScene);
                    }
                }
            });
            va.start();
        } else if (mode == G_PHOTO) {
            if (!cancel && (Math.abs(dy) > 110 * d || Math.abs(vy) > 1100 * d)) {
                closePhotoPreview();
            } else {
                imgPreviewFull.animate().translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setDuration(Motion.SLOW).setInterpolator(spring).start();
                ObjectAnimator.ofInt(photoPreviewOverlay.getBackground(), "alpha", photoPreviewOverlay.getBackground().getAlpha(), 240).setDuration(Motion.NORMAL).start();
                btnClosePreview.animate().alpha(1f).setDuration(Motion.NORMAL).start();
                if (btnSendFromPreview != null && btnSendFromPreview.getVisibility() == View.VISIBLE) btnSendFromPreview.animate().alpha(1f).setDuration(Motion.NORMAL).start();
            }
        } else if (mode == G_PROFILE) {
            float ty = profileInfoPanel.getTranslationY();
            if (!cancel && (Math.abs(ty) > 100 * d || Math.abs(vy) > 1100 * d)) {
                closeUserProfile();
            } else {
                profileExpandedAvatar.animate().translationY(0f).setDuration(Motion.SLOW).setInterpolator(spring).start();
                profileInfoPanel.animate().translationY(0f).setDuration(Motion.SLOW).setInterpolator(spring).start();
                profileDimBackground.animate().alpha(1f).setDuration(Motion.NORMAL).start();
            }
        }
    }

    // Нова шторка вкладень (галерея + камера)

    private final ActivityResultLauncher<String[]> galleryAccess =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),
                    res -> AttachSheet.reload());

    private final ActivityResultLauncher<String> cameraAccess =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> {
                if (ok) openCameraScreen();
                else Toast.makeText(this, L.t("Без доступу до камери фото не зробити"), Toast.LENGTH_SHORT).show();
            });

    // Вкладення: відео, аудіо, файли

    private final ActivityResultLauncher<String> audioAccess =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), ok -> AttachSheet.reload());

    private String pickKind = "FILE";
    private final ActivityResultLauncher<String[]> filePicker =
            registerForActivityResult(new ActivityResultContracts.OpenMultipleDocuments(), uris -> {
                if (uris == null || uris.isEmpty()) return;
                final String kind = pickKind;
                int n = Math.min(uris.size(), 10);
                if (uris.size() > 10) Toast.makeText(this, L.t("Можна вибрати до 10"), Toast.LENGTH_SHORT).show();
                for (int i = 0; i < n; i++) {
                    final Uri u = uris.get(i);
                    messagesRecyclerView.postDelayed(() -> { if (!isFinishing()) sendAttachment(u, kind); }, i * 150L);
                }
            });

    /** Сховище — 1 ГБ на всіх: файли до 20 МБ, відео до 50 МБ уже ПІСЛЯ стиснення (VideoCompressor). */
    private static final long MAX_UPLOAD = 20L * 1024 * 1024;
    private static final long MAX_VIDEO = 50L * 1024 * 1024;
    /** Вихідне відео довше за ~10 хв усе одно не влізе в 50 МБ навіть стиснутим. */
    private static final long MAX_VIDEO_SOURCE = 2L * 1024 * 1024 * 1024;
    /** Маленькі відео (≈ до 20 с) не перекодовуємо — швидше й без втрати якості. */
    private static final long VIDEO_AS_IS = 3L * 1024 * 1024;
    private static final ExecutorService UPLOAD_IO = Executors.newSingleThreadExecutor();

    /**
     * Фото — як і раніше (стиснення); відео, аудіо чи файл — одразу картка в чаті, у фоні читання,
     * завантаження й надсилання у форматі десктопа (VIDEO:/AUDIO:/FILE:url|назва).
     */
    private void sendAttachment(Uri uri, String kind) {
        if ("IMAGE".equals(kind) || "VIDEO".equals(kind) || "RAWIMG".equals(kind)) sendFromClip(uri, kind, 0);
        else sendAttachment(uri, kind, null, null, false);
    }

    private static final ExecutorService THUMB_IO = Executors.newSingleThreadExecutor();

    /** Фото чи відео не зі шторки (камера, клавіатура, «Поділитися»): мініатюра вилітає зі скріпки. */
    private void sendFromClip(Uri uri, String kind, long delay) {
        THUMB_IO.execute(() -> {
            final Bitmap bm = MediaFlight.thumb(getApplicationContext(), uri, "VIDEO".equals(kind));
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (isFinishing() || isDestroyed()) { sendAttachment(uri, kind, null, null, false); return; }
                AttachSheet.Pick p = new AttachSheet.Pick(uri, kind);
                p.thumb = bm;
                View clip = findViewById(R.id.btnAttach);
                if (clip != null && clip.getWidth() > 0) {
                    int[] l = new int[2];
                    clip.getLocationInWindow(l);
                    float in = dpToPx(6);
                    p.from = new RectF(l[0] + in, l[1] + in, l[0] + clip.getWidth() - in, l[1] + clip.getHeight() - in);
                }
                boolean fly = messageAdapter != null;
                Message t = sendAttachment(uri, kind, null, null, fly);
                if (t != null && fly) flyMedia(Collections.singletonList(t), Collections.singletonList(p));
            }, delay);
        });
    }

    /** @return тимчасове повідомлення в чаті (або null, якщо не надсилаємо) */
    private Message sendAttachment(Uri uri, String kind, String caption, String album, boolean fly) {
        if ("IMAGE".equals(kind)) return sendPhotoMessage(uri, caption, album, takeReplyId(), fly);
        String name = null;
        long size = -1;
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (c != null && c.moveToFirst()) {
                if (!c.isNull(0)) name = c.getString(0);
                if (!c.isNull(1)) size = c.getLong(1);
            }
        } catch (Exception ignored) { }
        String mime = getContentResolver().getType(uri);
        if (mime == null) mime = "VIDEO".equals(kind) ? "video/mp4" : "AUDIO".equals(kind) ? "audio/mpeg" : "application/octet-stream";
        if (name == null || name.trim().isEmpty()) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
            name = ("VIDEO".equals(kind) ? "video" : "AUDIO".equals(kind) ? "audio" : "file") + "_" + System.currentTimeMillis() + (ext != null ? "." + ext : "");
        }
        name = name.replace('|', ' ').replace('\n', ' ').replace('\r', ' ').trim();
        if ("VIDEO".equals(kind) ? size > MAX_VIDEO_SOURCE : size > MAX_UPLOAD) {
            Toast.makeText(this, "VIDEO".equals(kind) ? L.t("Відео задовге — оберіть коротше") : L.t("Файл завеликий — до 20 МБ"),
                    Toast.LENGTH_LONG).show();
            return null;
        }
        final String fName = name, fMime = mime, replyId = takeReplyId();
        final long fSize = size;
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        final boolean rawImg = "RAWIMG".equals(kind);
        final boolean video = "VIDEO".equals(kind);
        final String extras = rawImg || video ? MediaInfo.extras(caption, album) : "";
        final String cap = rawImg || video ? caption : null;
        Message temp = rawImg
                ? new Message(tempId(), currentUserId, cap, time, L.t("Я"), null, uri.toString())
                : new Message(tempId(), currentUserId, cap, time, L.t("Я"), null);
        if (rawImg) temp.setRaw("IMAGE:" + uri + "|" + fName + extras);
        else if (video) temp.setRaw("VIDEO:" + uri + "|" + fName + extras); // обкладинка — кадр із самого файлу
        else temp.setRaw("FILE:" + uri + "|" + fName);
        temp.setChatId(chatId);
        final SendMorph.Start clip = rawImg || video || messageAdapter == null ? null : fromClip();
        final boolean card = clip != null;
        temp.setAnimating(card);
        final MediaSlot slot = mediaSlot(temp, replyId);
        if (messageAdapter != null) {
            if (fly) messageAdapter.setFlying(temp, true);
            messageList.add(temp);
            messageAdapter.notifyItemInserted(messageList.size() - 1);
            stickBottom = true;
            if (card) flyCard(temp, clip);
            else if (!fly) messagesRecyclerView.smoothScrollToPosition(messageList.size() - 1);
        }
        Consumer<String> fail = slot::fail;
        UPLOAD_IO.execute(() -> {
            byte[] bytes = null;
            String err = null;
            // відео — спершу стискаємо (720p), щоб влізти в сховище; не вийшло — пробуємо оригінал
            File squeezed = video && (fSize < 0 || fSize > VIDEO_AS_IS)
                    ? VideoCompressor.compress(getApplicationContext(), uri) : null;
            final String upMime = squeezed != null ? "video/mp4" : fMime;
            final long limit = video ? MAX_VIDEO : MAX_UPLOAD;
            try (InputStream in = squeezed != null ? new FileInputStream(squeezed) : getContentResolver().openInputStream(uri)) {
                if (in == null) throw new IOException("no stream");
                long known = squeezed != null ? squeezed.length() : fSize;
                ByteArrayOutputStream bo = new ByteArrayOutputStream(known > 0 && known <= limit ? (int) known : 64 * 1024);
                byte[] buf = new byte[64 * 1024];
                long total = 0;
                int r;
                while ((r = in.read(buf)) > 0) {
                    total += r;
                    if (total > limit) throw new IOException("too big");
                    bo.write(buf, 0, r);
                }
                bytes = bo.toByteArray();
            } catch (Throwable e) {
                err = !"too big".equals(e.getMessage()) ? L.t("Не вдалося прочитати файл")
                        : video ? L.t("Відео задовге: навіть стиснуте воно більше за 50 МБ. Оберіть коротше")
                        : L.t("Файл завеликий — до 20 МБ");
            } finally {
                //noinspection ResultOfMethodCallIgnored
                if (squeezed != null) squeezed.delete();
            }
            if (bytes != null && rawImg && bytes.length > RemoteConfig.rawImageLimit()) {
                if ("image/gif".equals(fMime)) {
                    bytes = GifShrink.fit(getApplicationContext(), bytes, 720, RemoteConfig.rawImageLimit());
                    if (bytes == null) err = L.t("GIF завеликий: не вдалося стиснути до 5 МБ. Спробуйте коротший");
                } else { // велика статична картинка — звичайним шляхом, зі стисненням (місце в черзі те саме)
                    runOnUiThread(() -> chatRepository.uploadImage(ChatActivity.this, uri,
                            new MediaUploader.UploadCallback() {
                                @Override public void onSuccess(@NonNull String url) {
                                    slot.ready(ContentFormat.image(url, "photo.jpg") + extras);
                                }
                                @Override public void onError(@NonNull String message) { slot.fail(L.t("Помилка: ") + message); }
                            }));
                    return;
                }
            }
            final byte[] data = bytes;
            final String error = err;
            runOnUiThread(() -> {
                if (data == null) { fail.accept(error); return; }
                // великий файл — сповіщення з прогресом (видно, навіть якщо вийти з чату)
                final UploadNotif un = data.length >= UploadNotif.MIN_BYTES
                        ? new UploadNotif(ChatActivity.this, fName) : null;
                MediaUploader.upload(data, fName, upMime,
                        MediaUploader.FOLDER_CHAT, "VIDEO".equals(kind),
                        un != null ? un::progress : null,
                        new MediaUploader.UploadCallback() {
                            @Override public void onSuccess(@NonNull String url) {
                                if (un != null) un.done();
                                // обкладинку відео робить сам телефон (сховище, на відміну від Cloudinary, кадрів не вирізає)
                                if ("VIDEO".equals(kind)) MediaUploader.uploadVideoPoster(
                                        ChatActivity.this, uri, url, MediaUploader.FOLDER_CHAT);
                                String content = rawImg ? ContentFormat.image(url, fName) + extras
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

    // Черга медіа: вантажимо паралельно, на сервер — по порядку

    /** Тимчасові медіа, які ще вантажаться чи стоять у черзі (переживають перезавантаження списку). */
    private final Set<String> pendingTemps = new HashSet<>();
    private final ArrayDeque<MediaSlot> mediaQueue = new ArrayDeque<>();
    private boolean mediaSending;
    private int tempSeq;

    private String tempId() { return "temp_" + System.currentTimeMillis() + "_" + (++tempSeq); }

    /** Місце в черзі: альбом приходить співрозмовнику в тому порядку, у якому фото вибрали. */
    private final class MediaSlot {
        final Message temp;
        final String replyId;
        String content, error;
        boolean failed;
        /** Після успішної відправки (прибрати тимчасовий файл). */
        Runnable sent;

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
        temp.setLocalStatus(Message.STATUS_SENDING); // годинник, поки вантажиться
        mediaQueue.add(s);
        return s;
    }

    private void pumpMedia() {
        if (mediaSending) return; // чат могли вже закрити (чи змінити тему) — надіслане людиною все одно має піти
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
                            if (s.sent != null) s.sent.run();
                            if (!isFinishing() && !isDestroyed()) loadMessagesFromDatabase(true);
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
        if (msg != null) Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show(); // і тоді, коли чат уже закрили
    }

    /**
     * Вибране у шторці: кілька фото/відео — один альбом, підпис — до першого медіа.
     * Мініатюри злітають зі шторки й сідають на свої місця в бульбашці.
     */
    private void sendPicks(List<AttachSheet.Pick> items, String caption) {
        int media = 0;
        for (AttachSheet.Pick p : items) if ("IMAGE".equals(p.kind) || "VIDEO".equals(p.kind)) media++;
        String album = media >= 2 ? Long.toString(System.currentTimeMillis(), 36) + Integer.toString(new Random().nextInt(46656), 36) : null;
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
        flightRoom = (int) dpToPx(340);
        messagesRecyclerView.removeCallbacks(flightGuard);
        messagesRecyclerView.postDelayed(flightGuard, 2200);
        messagesRecyclerView.stopScroll();
        stickBottom = true;
        autoScrolling = false;
        messagesRecyclerView.scrollToPosition(messageList.size() - 1);
        UiSounds.play(this, UiSounds.SEND);
        final int[] left = {temps.size()};
        Runnable oneLanded = () -> {
            if (--left[0] > 0) return;
            flightActive = false;
            keepBottom();
        };
        OneShotPreDrawListener.add(messagesRecyclerView, () -> {
            View first = flightTarget(temps.get(0));
            View row = first != null ? messagesRecyclerView.findContainingItemView(first) : null;
            if (row != null) MediaFlight.part(messagesRecyclerView, row, row.findViewById(R.id.msgBubble));
            for (int i = 0; i < temps.size(); i++) {
                final Message t = temps.get(i);
                final AttachSheet.Pick p = picks.get(i);
                View target = flightTarget(t);
                MediaFlight.fly(this, p.thumb, p.from, target, i * 45L, () -> {
                    messageAdapter.setFlying(t, false);
                    View now = flightTarget(t); // за час польоту рядок могли перемалювати
                    if (now != null) now.setAlpha(1f);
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
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && inputMessage != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
        View attach = findViewById(R.id.btnAttach);
        if (attach != null) attach.animate().rotation(AttachSheet.isOpen() ? 0f : 45f).setDuration(Motion.SLOW)
                .setInterpolator(Motion.POP).start();
        AttachSheet.toggle(this, new AttachSheet.Host() {
            @Override public void send(@NonNull List<AttachSheet.Pick> items) { send(items, null); }
            @Override public void send(@NonNull List<AttachSheet.Pick> items, String caption) {
                if (attach != null) attach.animate().rotation(0f).setDuration(Motion.SLOW).start();
                sendPicks(items, caption);
            }
            @Override public void pickFiles(@NonNull String[] mimes, @NonNull String kind) {
                pickKind = kind;
                AttachSheet.dismiss();
                if (attach != null) attach.animate().rotation(0f).setDuration(Motion.SLOW).start();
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
                if (attach != null) attach.animate().rotation(0f).setDuration(Motion.SLOW).start();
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
            @Override public boolean canPoll() { return !"secret".equals(chatType) && !botPartner() && RemoteConfig.on(RemoteConfig.POLLS); }
            @Override public void openPoll() {
                AttachSheet.dismiss();
                if (attach != null) attach.animate().rotation(0f).setDuration(Motion.SLOW).start();
                Polls.check(err -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (err != null) pollError(err);
                    else PollSheet.show(ChatActivity.this, ChatActivity.this::sendPoll);
                });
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
                else attach.animate().rotation(0f).setDuration(Motion.SLOW).start();
            }
        }, 400);
    }

    // Опитування й текст голосових

    /** Опитування йде тією ж чергою, що й текст: без мережі дочекається її з годинником. */
    private void sendPoll(Poll p) {
        if (chatId == null && otherUserId == null) return;
        String raw = p.encode();
        List<String> replyIds = takeReplyIds();
        OutboxQueue.Item q = Outbox.enqueue(
                chatId, chatId == null ? otherUserId : null, raw, replyIds.isEmpty() ? null : replyIds.get(0), replyIds);
        Message temp = new Message(OutboxQueue.tempId(q.clientId), currentUserId,
                ContentFormat.displayText(raw),
                new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()), L.t("Я"), null, null);
        temp.setRaw(raw);
        temp.setChatId(chatId);
        temp.setReplyToId(q.replyToId);
        temp.setReplyToIds(q.replyToIds);
        temp.setLocalStatus(Message.STATUS_SENDING);
        if (messageAdapter == null) ensureAdapter();
        if (messageAdapter == null) return;
        SendMorph.Start from = fromClip();
        temp.setAnimating(from != null);
        messageList.add(temp);
        messageAdapter.notifyItemInserted(messageList.size() - 1);
        stickBottom = true;
        if (from != null) flyCard(temp, from);
        else messagesRecyclerView.smoothScrollToPosition(messageList.size() - 1);
    }

    private void pollError(String err) {
        String t = Polls.ERR_OFF.equals(err) ? L.t("Опитування ще не ввімкнені на сервері")
                : Polls.ERR_NET.equals(err) ? L.t("Немає з'єднання з сервером")
                : Polls.ERR_CLOSED.equals(err) ? L.t("Опитування вже завершено")
                : L.t("Не вдалося проголосувати");
        Toast.makeText(this, t, Toast.LENGTH_SHORT).show();
    }

    void votePoll(String id, Poll p, Set<Integer> pick) {
        messagesRecyclerView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        Polls.vote(id, p.options.size(), pick, err -> {
            if (err != null && !isFinishing() && !isDestroyed()) pollError(err);
        });
    }

    /** Хто за що проголосував — лише у відкритих опитуваннях. */
    void showPollVotes(Poll p, Poll.Result r) {
        if (p.anonymous || r.who == null || r.voters == 0) return;
        SpannableStringBuilder sb = new SpannableStringBuilder();
        for (int i = 0; i < p.options.size() && i < r.who.size(); i++) {
            List<String> names = r.who.get(i);
            if (r.counts[i] == 0) continue;
            if (sb.length() > 0) sb.append("\n\n");
            int st = sb.length();
            sb.append(p.options.get(i)).append(" — ").append(String.valueOf(r.counts[i]));
            sb.setSpan(new StyleSpan(Typeface.BOLD), st, sb.length(), 0);
            sb.append('\n').append(String.join(", ", names));
            if (r.counts[i] > names.size()) sb.append(" +").append(String.valueOf(r.counts[i] - names.size()));
        }
        new AlertDialog.Builder(this).setTitle(p.question).setMessage(sb)
                .setPositiveButton(L.t("Закрити"), null).show();
    }

    private void confirmClosePoll(Message m, Poll p) {
        new AlertDialog.Builder(this).setTitle(L.t("Завершити опитування") + "?")
                .setMessage(L.t("Голосувати більше не можна буде, результати побачать усі."))
                .setPositiveButton(L.t("Завершити опитування"), (dlg, w) -> Polls.close(m.getId(), p.options.size(), err -> {
                    if (err != null && !isFinishing() && !isDestroyed()) pollError(err);
                }))
                .setNegativeButton(L.t("Скасувати"), null).show();
    }

    private final Polls.Listener pollListener = this::refreshMedia;

    /** Перемалювати лише вміст бульбашки (голоси, текст голосового); низ чату лишається внизу. */
    private void refreshMedia(String id) {
        if (messageAdapter == null || isFinishing() || isDestroyed()) return;
        int i = indexOfId(id);
        if (i < 0) return;
        messageAdapter.notifyItemChanged(i, "MEDIA");
        if (stickBottom) messagesRecyclerView.post(this::keepBottom);
    }

    /** Свіжі голоси для опитувань на екрані. */
    private void refreshPolls() {
        LinearLayoutManager lm = messagesRecyclerView != null ? (LinearLayoutManager) messagesRecyclerView.getLayoutManager() : null;
        if (lm == null || !pageVisible()) return;
        for (int i = Math.max(0, lm.findFirstVisibleItemPosition()); i <= lm.findLastVisibleItemPosition() && i < messageList.size(); i++) {
            Message m = messageList.get(i);
            Poll p = Poll.parse(m.getRaw());
            if (p != null) Polls.request(m.getId(), p.options.size());
        }
    }

    private boolean pageVisible() {
        return getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.STARTED);
    }

    boolean canTranscribe() { return !"secret".equals(chatType); }

    void toggleVoiceText(String id) {
        VoiceText.toggle(id, () -> refreshMedia(id), err -> {
            if (err != null && !isFinishing() && !isDestroyed()) Toast.makeText(this, err, Toast.LENGTH_SHORT).show();
        });
    }

    /** Перезавантажити повідомлення (напр., щойно відкрилась капсула часу). */
    public void refreshMessages() {
        if (!isFinishing() && !isDestroyed()) loadMessagesFromDatabase(true);
    }

    private void openCameraScreen() {
        AttachSheet.dismiss();
        cameraLauncher.launch(new Intent(this, CameraActivity.class));
    }

    // Блокування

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
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding((int) dpToPx(18), 0, (int) dpToPx(8), 0);
        GradientDrawable g = new GradientDrawable();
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
        un.setTypeface(LuFont.bold());
        un.setTextColor(LuTheme.accent(this));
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
        bar.setGravity(Gravity.CENTER);
        bar.setPadding((int) dpToPx(18), 0, (int) dpToPx(18), 0);
        GradientDrawable g = new GradientDrawable();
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

    // Фото для групи (з профілю групи)

    private Consumer<Uri> pickedImage;
    private final ActivityResultLauncher<PickVisualMediaRequest> imagePicker =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                Consumer<Uri> cb = pickedImage;
                pickedImage = null;
                if (cb != null) cb.accept(uri);
            });

    private void launchCameraPermissionRequest() {
        requestPermissionsLauncher.launch(new String[]{Manifest.permission.CAMERA});
    }

    /**
     * Відправка: поле вводу "перетікає" в бульбашку (SendMorph), а попередні повідомлення плавно
     * підіймаються, звільняючи місце. Справжня бульбашка прихована, поки йде анімація.
     */
    private SendMorph.Start flightFrom;

    private void animateMessageFlight(String text) {
        String currentTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        Message tempMessage = new Message(flightTempId != null ? flightTempId : "temp_" + System.currentTimeMillis(),
                currentUserId, text, currentTime, L.t("Я"), null, null);
        tempMessage.setReplyToId(flightReplyId); // цитата з'являється одразу, ще до відповіді сервера
        tempMessage.setReplyToIds(flightReplyIds);
        if (flightTempId != null) tempMessage.setLocalStatus(Message.STATUS_SENDING); // годинник, поки в черзі
        flightReplyId = null;
        flightReplyIds = null;
        flightTempId = null;
        if (messageAdapter == null) ensureAdapter();
        if (messageAdapter == null) return;

        // Звідки «скипає» бульбашка: самі слова в полі (знято до його очищення)
        final SendMorph.Start from = flightFrom != null ? flightFrom : SendMorph.Start.of(inputMessage, findViewById(R.id.inputCapsule));
        SendMorph.squish(findViewById(R.id.inputCapsule));
        UiSounds.play(this, UiSounds.SEND);

        tempMessage.setAnimating(true);
        messageList.add(tempMessage);
        int targetPos = messageList.size() - 1;
        messageAdapter.notifyItemInserted(targetPos);
        stickBottom = true; // власне повідомлення — завжди донизу
        autoScrolling = false;
        flightRoom = (int) dpToPx(140);
        flightActive = true;
        messagesRecyclerView.removeCallbacks(flightGuard);
        messagesRecyclerView.postDelayed(flightGuard, 1500); // страховка, якщо анімація не дійде до кінця
        messagesRecyclerView.stopScroll();
        messagesRecyclerView.scrollToPosition(targetPos);

        messagesRecyclerView.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                messagesRecyclerView.getViewTreeObserver().removeOnPreDrawListener(this);
                RecyclerView.ViewHolder holder = messagesRecyclerView.findViewHolderForAdapterPosition(targetPos);
                View bubble = holder != null ? holder.itemView.findViewById(R.id.msgBubble) : null;
                TextView tv = holder != null ? holder.itemView.findViewById(R.id.textMessageContent) : null;
                if (!(bubble instanceof ViewGroup) || tv == null) {
                    tempMessage.setAnimating(false);
                    flightActive = false;
                    messageAdapter.notifyItemChanged(targetPos);
                    return true;
                }
                bubble.setVisibility(View.INVISIBLE);

                SendMorph.run(ChatActivity.this, messagesRecyclerView, holder.itemView, (ViewGroup) bubble, tv, from, () -> {
                    tempMessage.setAnimating(false);
                    flightActive = false;
                    int pos = messageList.indexOf(tempMessage);
                    if (pos >= 0) messageAdapter.notifyItemChanged(pos, "FLIGHT_FINISHED");
                    keepBottom();
                });
                return true;
            }
        });
    }

    /** Голосове чи файл: форма start виростає в бульбашку, сусіди розступаються — як при відправці тексту. */
    private void flyCard(Message m, SendMorph.Start start) {
        final int pos = messageList.indexOf(m);
        if (pos < 0 || messageAdapter == null) return;
        UiSounds.play(this, UiSounds.SEND);
        stickBottom = true;
        autoScrolling = false;
        flightRoom = (int) dpToPx(110);
        flightActive = true;
        messagesRecyclerView.removeCallbacks(flightGuard);
        messagesRecyclerView.postDelayed(flightGuard, 1500);
        messagesRecyclerView.stopScroll();
        messagesRecyclerView.scrollToPosition(pos);
        OneShotPreDrawListener.add(messagesRecyclerView, () -> {
            RecyclerView.ViewHolder vh = messagesRecyclerView.findViewHolderForAdapterPosition(messageList.indexOf(m));
            View bubble = vh != null ? vh.itemView.findViewById(R.id.msgBubble) : null;
            if (!(bubble instanceof ViewGroup) || bubble.getWidth() == 0) {
                m.setAnimating(false);
                flightActive = false;
                int p = messageList.indexOf(m);
                if (p >= 0) messagesRecyclerView.post(() -> messageAdapter.notifyItemChanged(p));
                return;
            }
            bubble.setVisibility(View.INVISIBLE);
            SendMorph.run(this, messagesRecyclerView, vh.itemView, (ViewGroup) bubble, null, start, () -> {
                m.setAnimating(false);
                flightActive = false;
                keepBottom();
            });
        });
    }

    /** Файл «виймається» зі скріпки. */
    private SendMorph.Start fromClip() {
        View clip = findViewById(R.id.btnAttach);
        return clip == null || clip.getWidth() == 0 ? null
                : SendMorph.Start.of(clip, 0, DesignConcept.pal(this).card, SendMorph.shot(clip));
    }

    // Лаунчер для дозволів (Галерея/Камера)
    private final ActivityResultLauncher<String[]> requestPermissionsLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                Boolean cameraGranted = result.getOrDefault(Manifest.permission.CAMERA, false);
                String galleryPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ?
                        Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;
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
                        attachAdapter = new AttachAdapter(
                                this,
                                count -> updateAttachmentSendButton(count),
                                this::openPhotoPreview,
                                this::launchCameraPermissionRequest
                        );
                        if (attachmentRecyclerView != null) attachmentRecyclerView.setAdapter(attachAdapter);
                    }
                    attachAdapter.setItems(new ArrayList<>());
                }
            });

    // Лаунчер для Камери (отримання фото)
    private final ActivityResultLauncher<Intent> cameraLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Uri photoUri = result.getData().getData();
                    // Якщо камера повернула null (буває на деяких телефонах), треба пробувати через Bitmap (але поки так)
                    if (photoUri == null && result.getData().getExtras() != null) {
                        // Тут можна обробити thumbnail, але краще Uri
                        // Поки ігноруємо складний кейс
                    }
                    if (photoUri != null) {
                        sendFromClip(photoUri, "IMAGE", 260); // камера ще закривається — політ після неї
                    }
                }
            });

    private void toggleAttachmentMenu() {
        if (bottomSheetBehavior.getState() != BottomSheetBehavior.STATE_HIDDEN) {
            // Закриття
            bottomSheetBehavior.setState(BottomSheetBehavior.STATE_HIDDEN);

            attachmentDimBackground.animate()
                    .alpha(0f)
                    .setDuration(Motion.NORMAL)
                    .withEndAction(() -> attachmentDimBackground.setVisibility(View.GONE))
                    .start();

            findViewById(R.id.btnAttach).animate()
                    .rotation(0f)
                    .setDuration(Motion.SLOW)
                    .setInterpolator(new AccelerateDecelerateInterpolator())
                    .start();

            isAttachmentMenuOpen = false;
        } else {
            // Відкриття

            // Спочатку ховаємо клавіатуру і перевіряємо, чи була вона відкрита
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            boolean wasKeyboardOpen = false;
            if (imm != null && getCurrentFocus() != null) {
                wasKeyboardOpen = imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);
            }
            inputMessage.clearFocus();

            // Анімація іконки на 45 градусів
            findViewById(R.id.btnAttach).animate()
                    .rotation(45f)
                    .setDuration(Motion.SLOW)
                    .setInterpolator(Motion.POP)
                    .start();

            // Показуємо затемнення фону
            attachmentDimBackground.setVisibility(View.VISIBLE);
            attachmentDimBackground.setAlpha(0f);
            attachmentDimBackground.animate()
                    .alpha(1f)
                    .setDuration(Motion.SLOW)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();

            // Динамічна затримка: чекаємо довше, тільки якщо треба сховати клавіатуру
            long delay = wasKeyboardOpen ? 200 : 50;

            attachmentMenuLayout.postDelayed(() -> {
                if (isDestroyed() || isFinishing()) return;

                // Анімуємо вміст аркуша, а не сам BottomSheet
                // Це дає той самий ефект живого вильоту, але не ламає систему
                if (attachmentRecyclerView != null) {
                    attachmentRecyclerView.setTranslationY(150f); // Опускаємо контент трохи вниз
                    attachmentRecyclerView.setAlpha(0f);
                    attachmentRecyclerView.animate()
                            .translationY(0f)
                            .alpha(1f)
                            .setDuration(Motion.SLOW)
                            .setInterpolator(Motion.POP) // Пружинка
                            .start();
                }

                // Стандартна команда для виїзду BottomSheet
                bottomSheetBehavior.setState(BottomSheetBehavior.STATE_COLLAPSED);

                // Завантажуємо фотки
                checkAndLoadGallery();

            }, delay);

            isAttachmentMenuOpen = true;
        }
    }

    /** Живе прев'ю камери в шторці вкладень — лише поки шторка відкрита (інакше камера працює у фоні). */
    private void stopAttachCamera() {
        try {
            ListenableFuture<ProcessCameraProvider> f =
                    ProcessCameraProvider.getInstance(this);
            f.addListener(() -> {
                try {
                    if (!isAttachmentMenuOpen) f.get().unbindAll();
                } catch (Exception ignored) { }
            }, ContextCompat.getMainExecutor(this));
        } catch (Exception ignored) { }
    }

    private void checkAndLoadGallery() {
        String galleryPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ?
                Manifest.permission.READ_MEDIA_IMAGES : Manifest.permission.READ_EXTERNAL_STORAGE;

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
        private final LifecycleOwner lifecycleOwner;

        private static final String PAYLOAD_UPDATE_SELECTION = "PAYLOAD_UPDATE_SELECTION";

        public interface OnSelectionChangedListener { void onSelectionChanged(int count); }
        public interface OnPhotoPrevewListener { void onPhotoPreview(Uri uri, View sourceView); }

        private final OnSelectionChangedListener selectionListener;
        private final OnPhotoPrevewListener previewListener;

        // Зберігаємо listener для прав, щоб можна було викликати з адаптера
        private final Runnable requestPermissionAction;

        public AttachAdapter(LifecycleOwner lifecycleOwner,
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

            if (viewType == 0) { // Камера
                View view = getLayoutInflater().inflate(R.layout.item_attach_camera, parent, false);
                ViewGroup.LayoutParams lp = view.getLayoutParams();
                lp.height = (itemSize * 2) + gapHeight;
                if (lp instanceof StaggeredGridLayoutManager.LayoutParams) {
                    ((StaggeredGridLayoutManager.LayoutParams) lp).setFullSpan(false);
                }
                view.setLayoutParams(lp);

                CameraViewHolder cvh = new CameraViewHolder(view);

                cvh.itemView.setOnClickListener(v -> {
                    if (ContextCompat.checkSelfPermission(ChatActivity.this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {

                        // Скріншот
                        Bitmap snapshot = cvh.previewView.getBitmap();
                        if (snapshot != null) {
                            TransitionImageCache.setBitmap(snapshot);
                        }

                        Intent intent = new Intent(ChatActivity.this, CameraActivity.class);

                        // Анімуємо лише картку (без іконки)
                        // Це прибере "політ вгору"
                        ActivityOptionsCompat options =
                                ActivityOptionsCompat.makeSceneTransitionAnimation(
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
            } else { // Фото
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
                pvh.imgPhoto.setContentDescription(L.t("Фото з галереї"));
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
            PreviewView previewView;
            View placeholder;
            View iconContainer;

            CameraViewHolder(@NonNull View itemView) {
                super(itemView);
                previewView = itemView.findViewById(R.id.cameraPreviewView);
                placeholder = itemView.findViewById(R.id.cameraPlaceholder);
                iconContainer = itemView.findViewById(R.id.cameraIconContainer);
            }

            void bindCamera() {
                if (ContextCompat.checkSelfPermission(itemView.getContext(), Manifest.permission.CAMERA)
                        != PackageManager.PERMISSION_GRANTED) {
                    placeholder.setVisibility(View.VISIBLE);
                    return;
                }

                placeholder.setVisibility(View.GONE);

                // Тут ми запускаємо лише ПРЕВ'Ю для списку. Воно автоматично запаузиться, коли ми відкриємо нову Activity.
                ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                        ProcessCameraProvider.getInstance(itemView.getContext());

                cameraProviderFuture.addListener(() -> {
                    try {
                        ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                        Preview preview = new Preview.Builder().build();
                        preview.setSurfaceProvider(previewView.getSurfaceProvider());
                        CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

                        try {
                            cameraProvider.unbindAll();
                            cameraProvider.bindToLifecycle(lifecycleOwner, cameraSelector, preview);
                        } catch (Exception e) {}

                    } catch (Exception e) {}
                }, ContextCompat.getMainExecutor(itemView.getContext()));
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
    // Логіка CAMERAX (Винесена в Activity)
    private void startCameraX(PreviewView previewView) {
        ListenableFuture<ProcessCameraProvider> cameraProviderFuture =
                ProcessCameraProvider.getInstance(this);

        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();

                // Прев'ю
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                imageCapture = new ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build();

                CameraSelector cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA;

                try {
                    cameraProvider.unbindAll(); // Відв'язуємо від адаптера
                    cameraProvider.bindToLifecycle(this, cameraSelector, preview, imageCapture);
                } catch (Exception e) {
                    Log.e("CameraX", "Use case binding failed", e);
                }

            } catch (Exception e) {
                Log.e("CameraX", "Use case binding failed", e);
            }
        }, ContextCompat.getMainExecutor(this));
    }

    // Знімаємо
    private void takePhoto() {
        if (imageCapture == null) return;

        // Анімація натискання кнопки
        btnTakePhotoInner.animate().scaleX(0.8f).scaleY(0.8f).setDuration(100).withEndAction(() -> {
            btnTakePhotoInner.animate().scaleX(1f).scaleY(1f).setDuration(100).start();
        }).start();

        // Створюємо файл
        String fileName = "LinkUp_Cam_" + System.currentTimeMillis() + ".jpg";
        ContentValues contentValues = new ContentValues();
        contentValues.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        contentValues.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
        if(Build.VERSION.SDK_INT > Build.VERSION_CODES.P) {
            contentValues.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/LinkUp");
        }

        ImageCapture.OutputFileOptions outputOptions =
                new ImageCapture.OutputFileOptions.Builder(getContentResolver(),
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        contentValues)
                        .build();

        imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(this),
                new ImageCapture.OnImageSavedCallback() {
                    @Override
                    public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                        Uri savedUri = outputFileResults.getSavedUri();
                        if (savedUri != null) {
                            Toast.makeText(ChatActivity.this, L.t("Фото зроблено!"), Toast.LENGTH_SHORT).show();

                            // Відправляємо фото (або додаємо в список вибраних)
                            sendPhotoMessage(savedUri);
                        }
                    }

                    @Override
                    public void onError(@NonNull ImageCaptureException exception) {
                        Toast.makeText(ChatActivity.this, L.t("Помилка фото: ") + exception.getMessage(), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    // Хелпер для dp -> px
    float dpToPx(int dp) {
        return dp * getResources().getDisplayMetrics().density;
    }

    // Окремий метод для відправки (щоб не дублювати код)
    private void sendPhotoMessage(Uri photoUri) { sendFromClip(photoUri, "IMAGE", 0); }

    /**
     * Фото зі стисненням: одразу тимчасова картка в чаті (з підписом, у своєму альбомі), у фоні — стиснення
     * й завантаження; на сервер іде в черзі, тож альбом приходить у порядку вибору.
     */
    private Message sendPhotoMessage(Uri photoUri, String caption, String album, String replyId, boolean fly) {
        String currentTime = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        final String extras = MediaInfo.extras(caption, album);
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
        chatRepository.uploadImage(this, photoUri, new MediaUploader.UploadCallback() {
            @Override public void onSuccess(@NonNull String url) {
                slot.ready(ContentFormat.image(url, "photo.jpg") + extras);
            }
            @Override public void onError(@NonNull String message) { slot.fail(L.t("Помилка: ") + message); }
        });
        return tempMessage;
    }

    private void loadGalleryImages() {
        List<Uri> images = new ArrayList<>();
        Uri collection;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL);
        } else {
            collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        }

        // Створюємо адаптер, якщо його ще немає
        if (attachAdapter == null) {
            attachAdapter = new AttachAdapter(
                    this,
                    count -> updateAttachmentSendButton(count),
                    this::openPhotoPreview,
                    this::launchCameraPermissionRequest
            );
            if (attachmentRecyclerView != null) attachmentRecyclerView.setAdapter(attachAdapter);
        }

        String[] projection = new String[]{MediaStore.Images.Media._ID};
        String sortOrder = MediaStore.Images.Media.DATE_ADDED + " DESC";

        try (Cursor cursor = getContentResolver().query(collection, projection, null, null, sortOrder)) {
            if (cursor != null) {
                int idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID);
                int count = 0;
                while (cursor.moveToNext() && count < 60) {
                    long id = cursor.getLong(idColumn);
                    Uri contentUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id);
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
                        .setDuration(Motion.NORMAL)
                        .setInterpolator(Motion.POP)
                        .start();
            }
        }
        // Якщо нічого не вибрано - ховаємо
        else {
            if (btnSendAttachments.getVisibility() == View.VISIBLE) {
                btnSendAttachments.animate()
                        .scaleX(0f)
                        .scaleY(0f)
                        .setDuration(Motion.FAST)
                        .setInterpolator(new AccelerateInterpolator())
                        .withEndAction(() -> btnSendAttachments.setVisibility(View.GONE))
                        .start();
            }
        }
    }

    private void downloadPhoto(String url) {
        try {
            DownloadManager downloadManager = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            Uri uri = Uri.parse(url);
            DownloadManager.Request request = new DownloadManager.Request(uri);

            // Показуємо завантаження в шторці сповіщень
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            // Зберігаємо в папку "Pictures" на телефоні
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_PICTURES, "LinkUp_" + System.currentTimeMillis() + ".jpg");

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
        return UUID.nameUUIDFromBytes(combined.getBytes()).toString();
    }

    // Новий інтерфейс чату

    private final Handler presenceHandler = new Handler(Looper.getMainLooper());
    private Boolean partnerOnline = null;
    boolean sendActive = true;
    private boolean scrollDownShown = false;

    private boolean isPrivateChat() {
        return chatType == null || "private".equals(chatType);
    }

    private void setupChatChrome() {
        // Капсула підсвічується у фокусі, кнопка відправки "оживає", коли є текст
        View capsule = findViewById(R.id.inputCapsule);
        inputMessage.setOnFocusChangeListener((v, f) -> capsule.setActivated(f));
        inputMessage.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                updateSendButton(s.toString().trim().length() > 0 || messageBeingEdited != null, true);
            }
        });
        voice = new VoiceRecorder(this, btnSend, capsule, new VoiceRecorder.Host() {
            @Override public void onVoiceReady(File file, long durationMs, String wave, SendMorph.Start from) { sendVoice(file, durationMs, wave, from); }
            @Override public void requestMicPermission() { micPermission.launch(Manifest.permission.RECORD_AUDIO); }
            @Override public boolean hasMicPermission() {
                return ContextCompat.checkSelfPermission(ChatActivity.this, Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED;
            }
        });
        updateSendButton(false, false);
        btnSend.setOnTouchListener((v, e) -> {
            // поле порожнє — кнопка є мікрофоном: затиснути й говорити
            if (voice != null && (voice.isRecording() || (!sendActive && messageBeingEdited == null))) return voice.onTouch(e);
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && sendActive) {
                v.animate().scaleX(0.86f).scaleY(0.86f).setDuration(90).start();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                float t = sendActive ? 1f : 0.9f;
                v.animate().scaleX(t).scaleY(t).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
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
        PathInterpolator ease = new PathInterpolator(0.2f, 0f, 0f, 1f);
        if (sharedTransition || depthTransition) return; // вхід анімує перехід
        long base = 120;
        header.setTranslationY(-dpToPx(30));
        header.setAlpha(0f);
        header.animate().translationY(0f).alpha(1f).setStartDelay(base).setDuration(Motion.SLOW).setInterpolator(ease).start();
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
        // v3: кнопка без підкладки — значок більший (як інші іконки поля)
        float pad = (ThemeRuntime.isConcept() ? 9 : 13) * getResources().getDisplayMetrics().density;
        if (animate) {
            btnSend.animate().cancel();
            btnSend.animate().scaleX(0.6f).scaleY(0.6f).alpha(0.4f).setDuration(90).withEndAction(() -> {
                btnSend.setImageResource(icon);
                setSendPadding(active, pad);
                btnSend.animate().scaleX(1f).scaleY(1f).alpha(1f).rotation(0f).setDuration(Motion.NORMAL)
                        .setInterpolator(Motion.POP).start();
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

    // Голосові

    private VoiceRecorder voice;
    private final ActivityResultLauncher<String> micPermission =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) Toast.makeText(this, L.t("Готово — затисніть мікрофон і говоріть"), Toast.LENGTH_SHORT).show();
                else Toast.makeText(this, L.t("Без доступу до мікрофона голосові не записати"), Toast.LENGTH_SHORT).show();
            });

    /** Записане голосове: одразу зʼявляється в чаті, у фоні вантажиться й надсилається (формат десктопа). */
    private void sendVoice(File file, long durationMs, String wave, SendMorph.Start from) {
        final String replyId = takeReplyId();
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        Message temp = new Message(tempId(), currentUserId, null, time, L.t("Я"), null);
        temp.setRaw("VOICE:" + Uri.fromFile(file) + "|" + durationMs + "|" + wave);
        temp.setChatId(chatId);
        final MediaSlot slot = mediaSlot(temp, replyId); // переживає оновлення списку, поки вантажиться
        slot.sent = file::delete;
        if (messageAdapter != null) {
            temp.setAnimating(from != null);
            messageList.add(temp);
            messageAdapter.notifyItemInserted(messageList.size() - 1);
            stickBottom = true;
            if (from != null) { SendMorph.fadeHint(inputMessage); flyCard(temp, from); }
            else messagesRecyclerView.smoothScrollToPosition(messageList.size() - 1);
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file.toPath());
        } catch (Exception e) {
            slot.fail(L.t("Не вдалося прочитати запис"));
            return;
        }
        MediaUploader.upload(bytes, file.getName(), "audio/mp4",
                MediaUploader.FOLDER_CHAT, new MediaUploader.UploadCallback() {
                    @Override public void onSuccess(@NonNull String url) {
                        // Лише Cloudinary віддає .mp3 «на льоту»; у нашому сховищі файл лежить як є (.m4a)
                        String play = MediaInfo.isCloudinary(url)
                                ? url.replaceAll("\\.(m4a|mp4|aac)(\\?.*)?$", ".mp3") : url;
                        slot.ready("VOICE:" + play + "|" + durationMs + "|" + wave);
                    }
                    @Override public void onError(@NonNull String message) {
                        slot.fail(L.t("Не вдалося надіслати голосове: ") + message);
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
        if (down == null || !(down.getParent() instanceof ConstraintLayout)) return;
        if (downBadge == null) {
            if (n <= 0) return;
            ConstraintLayout parent = (ConstraintLayout) down.getParent();
            downBadge = new TextView(this);
            downBadge.setBackgroundResource(R.drawable.lu_badge);
            downBadge.setTextColor(0xFFFFFFFF);
            downBadge.setTextSize(11.5f);
            downBadge.setTypeface(LuFont.bold());
            downBadge.setGravity(Gravity.CENTER);
            downBadge.setMinWidth((int) dpToPx(20));
            downBadge.setPadding((int) dpToPx(5), 0, (int) dpToPx(5), 0);
            downBadge.setElevation(dpToPx(7));
            downBadge.setVisibility(View.GONE);
            ConstraintLayout.LayoutParams lp =
                    new ConstraintLayout.LayoutParams(-2, (int) dpToPx(20));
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
            downBadge.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL)
                    .setInterpolator(Motion.POP).start();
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
            down.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL)
                    .setInterpolator(Motion.POP).start();
        } else {
            down.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(Motion.FAST)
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
            empty.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.SLOW)
                    .setInterpolator(Motion.POP).start();
        } else if (!show && empty.getVisibility() == View.VISIBLE) {
            empty.animate().alpha(0f).scaleX(0.9f).scaleY(0.9f).setDuration(Motion.FAST)
                    .withEndAction(() -> empty.setVisibility(View.GONE)).start();
        }
    }

    /** Онлайн співрозмовника — з messages/sync кожні 15 с (для особистих чатів). */
    private final Runnable presenceTick = new Runnable() {
        @Override
        public void run() {
            presenceHandler.postDelayed(this, 15_000);
            // новий сервер: онлайн приходить із пульсу (presenceLive) — окремий важкий sync не потрібен
            if (!LiveSync.legacyMode()) return;
            if (!isPrivateChat() || otherUserId == null || chatRepository == null) return;
            chatRepository.sync(new ChatRepository.SyncCallback() {
                @Override
                public void onSync(String sig, Map<String, Boolean> p) {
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
            dot.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW)
                    .setInterpolator(Motion.POP).start();
        } else {
            dot.animate().scaleX(0f).scaleY(0f).setDuration(Motion.NORMAL).withEndAction(() -> dot.setVisibility(View.GONE)).start();
        }
    }

    // Медіа: відео, файли, контакти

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
            Interpolator pop = Motion.POP;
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
                        .setStartDelay(shown * 45L).setDuration(Motion.SLOW).setInterpolator(pop).start();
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
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputMessage.getWindowToken(), 0);

        View overlay = findViewById(R.id.videoOverlay);
        VideoView vv = findViewById(R.id.videoView);
        View loading = findViewById(R.id.videoLoading);
        overlay.setVisibility(View.VISIBLE);
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(Motion.NORMAL).start();
        loading.setVisibility(View.VISIBLE);

        MediaController mc = new MediaController(this);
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
        overlay.animate().alpha(0f).setDuration(Motion.FAST).withEndAction(() -> { overlay.setVisibility(View.GONE); videoBackHome(overlay); }).start();
    }

    /** Файл (або медіа) — у "Завантаження" через DownloadManager; якщо не вийшло — відкриваємо посилання. */
    public void openFile(String url, String name) {
        if (url == null) return;
        String fileName = name != null && !name.isEmpty()
                ? name.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("^[.\\s]+", "")
                : URLUtil.guessFileName(url, null, null);
        try {
            DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setTitle(fileName);
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            dm.enqueue(req);
            Toast.makeText(this, L.t("Завантажуємо «") + fileName + L.t("» у Завантаження"), Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            if (!SafeLinks.open(this, url))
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
    public void startActivity(Intent intent, Bundle options) {
        String code = intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null
                ? Invites.parse(intent.getData().toString()) : null;
        if (code != null) { JoinSheet.show(this, code, this::openJoined); return; }
        super.startActivity(intent, options);
    }

    private void openJoined(String id) {
        if (id == null || id.equals(chatId)) return;
        Intent i = new Intent(this, MainActivity.class);
        i.putExtra(MainActivity.EXTRA_OPEN_CHAT, id);
        i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        super.startActivity(i, null);
    }

    @Override
    protected void onDestroy() {
        ChatLook.leave(chatId);
        Outbox.removeListener(outboxListener);
        Polls.removeListener(pollListener);
        if (undoPill != null) undoPill.removeCallbacks(undoHide);
        NetState.remove(netListener);
        presenceHandler.removeCallbacksAndMessages(null);
        if (pinListenerOwner == this) { ChatRepository.setPinListener(null); pinListenerOwner = null; }
        // Голосове грає далі (керування — з міні-плеєра на головному); черга — знімок списку цього чату
        VoicePlayer vp = VoicePlayer.get();
        vp.clearUis();
        if (vp.queue() == chatQueue) {
            List<VoicePlayer.Track> tracks = new ArrayList<>();
            for (Message m : messageList) {
                VoicePlayer.Track t = MediaBinder.track(m, MediaInfo.parse(m.getRaw()), isMine(m), chatId);
                if (t != null) tracks.add(t);
            }
            vp.setQueue(VoicePlayer.listQueue(tracks));
        }
        super.onDestroy();
    }
}
