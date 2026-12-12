package com.linkup.linkupmobile.ui.main;

import com.linkup.linkupmobile.utils.L;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.AuthRepository;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.ui.adapters.ChatAdapter;
import com.linkup.linkupmobile.ui.adapters.QuickChatAdapter;
import com.linkup.linkupmobile.ui.auth.LoginActivity;
import com.linkup.linkupmobile.ui.chat.ChatActivity;
import com.linkup.linkupmobile.utils.SessionManager;
import com.linkup.linkupmobile.utils.TokenManager;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Головний екран "Бенто": шапка, плитки (непрочитані, нотатки, онлайн, пошук/новий чат),
 * ряд закріплених, а нижче — список чатів у скляному блоці з фільтрами.
 * Оновлення "наживо" через messages/sync.
 */
public class MainActivity extends AppCompatActivity implements com.linkup.linkupmobile.ui.chat.FloatingPlayer.Host {

    private static final PathInterpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final long SYNC_MS = 8_000;
    private static final long HEARTBEAT_MS = 20_000;

    private enum Filter { ALL, UNREAD, PRIVATE, GROUPS, CHANNELS, ONLINE, ARCHIVE }

    private ChatRepository chatRepository;
    private SessionManager sessionManager;
    private User currentUser;

    // Дані
    private final List<Chat> allChats = new ArrayList<>();
    private final List<Chat> shownChats = new ArrayList<>();
    private final List<Chat> pinnedChats = new ArrayList<>();
    private Chat notesChat;
    private final List<Chat> unreadChats = new ArrayList<>();
    private final List<Chat> onlineChats = new ArrayList<>();
    private Map<String, Boolean> presence = new HashMap<>();
    private Filter filter = Filter.ALL;
    private boolean firstLoad = true;

    // Розкладка
    private NestedScrollView mainScroll;
    private ChatAdapter chatAdapter;
    private QuickChatAdapter pinnedAdapter;
    private RecyclerView chatRecyclerView, pinnedRecyclerView;
    private View emptyState, listProgress, pinnedBlock, listTitleRow, compactBar, listSkeleton;

    private boolean prefetchedNet;

    /** Верхні чати — наперед у пам'ять (з диска), а ті, яких ще немає, — тихо з сервера (раз за запуск). */
    private void prefetchChats(boolean withNetwork) {
        if (withNetwork && prefetchedNet) return;
        if (withNetwork) prefetchedNet = true;
        boolean low = com.linkup.linkupmobile.utils.Perf.isLowEnd(this);
        List<String> ids = new ArrayList<>();
        for (Chat c : allChats) {
            if (ids.size() >= (low ? 5 : 12)) break;
            if (c.getId() != null) ids.add(c.getId());
        }
        handler.postDelayed(() -> chatRepository.prefetchMessages(ids, withNetwork ? (low ? 2 : 5) : 0), withNetwork ? 1500 : 0);
    }

    private void hideListSkeleton() {
        listProgress.setVisibility(View.GONE);
        if (listSkeleton != null) { com.linkup.linkupmobile.ui.custom.Skeleton.dismiss(listSkeleton); listSkeleton = null; }
    }
    private TextView emptyTitle, emptySubtitle, textScreenTitle, textChatCount, compactTitle;
    private TextView chipAll, chipUnread, chipPrivate, chipGroups, chipChannels, chipArchive;
    private boolean compactShown = false;

    // Плитки
    private TextView tileUnreadCount, tileUnreadLabel, tileUnreadSub, tileNotesSub, tileOnlineSub;
    private ImageView tileUnreadIcon;
    private LinearLayout tileUnreadAvatars, tileOnlineAvatars;
    private int shownUnread = 0;
    private ObjectAnimator onlinePulse;

    // Пошук
    private View searchOverlay, searchEmptyState;
    private EditText inputGlobalSearch;
    private ProgressBar searchProgressBar;
    private TextView searchSectionTitle;
    private final List<Chat> searchResults = new ArrayList<>();
    private ChatAdapter searchAdapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable searchRunnable;

    // Живе оновлення
    private String lastSig;
    private long lastHeartbeat = 0;
    /** Перший "поштовх" після появи екрана; далі — спільний LiveSync (кожні 3 с і миттєво з пушів). */
    private final Runnable syncLoop = com.linkup.linkupmobile.data.repository.LiveSync::kick;
    private final com.linkup.linkupmobile.data.repository.LiveSync.Listener live = this::onLive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.linkup.linkupmobile.utils.EdgeToEdge.apply(this); // справжні відступи системних панелей
        // Спільні елементи між вікнами: рядок чату "розгортається" у весь екран чату
        getWindow().requestFeature(android.view.Window.FEATURE_ACTIVITY_TRANSITIONS);
        getWindow().setSharedElementsUseOverlay(false);
        // Без системного "fade" решти екрана: інакше рядки, перемальовані під час повернення,
        // лишаються напівпрозорими
        getWindow().setExitTransition(null);
        getWindow().setReenterTransition(null);
        super.onCreate(savedInstanceState);
        com.linkup.linkupmobile.ui.chat.DepthTransition.locator = rowLocator;
        setContentView(R.layout.activity_main);

        sessionManager = new SessionManager(this);
        chatRepository = new ChatRepository();
        restoreUser();
        // сповіщення іншого акаунта цього телефона — перемикаємось на нього (процес перезапуститься)
        if (savedInstanceState == null && switchIfNeeded(getIntent())) return;
        com.linkup.linkupmobile.utils.Accounts.syncActive(this); // запис цього акаунта у списку акаунтів

        bindViews();
        setupInsets();
        setupHeader();
        setupTiles();
        setupLists();
        setupFilters();
        setupStickyHeader();
        setupCompactBar();
        setupSearch();
        setupMiniPlayer();
        playEntrance();

        pendingOpenChat = savedInstanceState == null ? getIntent().getStringExtra(EXTRA_OPEN_CHAT) : null;
        pendingAction = savedInstanceState == null ? getIntent().getStringExtra(EXTRA_ACTION) : null;
        runPendingAction(false);
        askNotificationPermission();
        refreshProfile();
        updateFcmToken();
        showCached();
        loadChats();
    }

    private boolean chatsFromNet = false, decorFromNet = false;

    public static final String EXTRA_OPEN_CHAT = "OPEN_CHAT_ID";
    /** Акаунт, якому належить сповіщення (якщо не активний — спершу перемикаємось). */
    public static final String EXTRA_ACCOUNT = "lu_account";

    private boolean switchIfNeeded(Intent i) {
        String acc = i != null ? i.getStringExtra(EXTRA_ACCOUNT) : null;
        if (acc == null || acc.equals(currentUser != null ? currentUser.getId() : null)) return false;
        if (com.linkup.linkupmobile.utils.Accounts.find(this, acc) == null) return false;
        com.linkup.linkupmobile.utils.Accounts.syncActive(this);
        com.linkup.linkupmobile.utils.Accounts.switchTo(this, acc, i.getStringExtra(EXTRA_OPEN_CHAT));
        return true;
    }
    /** Дія з ярлика іконки чи плитки швидких налаштувань: "notes" | "qr". */
    public static final String EXTRA_ACTION = "lu_action";
    private String pendingAction;

    /** «notes» — мої нотатки, «qr» — підключити комп'ютер. fin — список уже з сервера. */
    private void runPendingAction(boolean fin) {
        String act = pendingAction;
        if (act == null) return;
        if ("qr".equals(act)) {
            pendingAction = null;
            getIntent().removeExtra(EXTRA_ACTION);
            startActivity(new Intent(this, com.linkup.linkupmobile.ui.settings.SettingsActivity.class)
                    .putExtra("lu_open_page", "qr").putExtra("lu_only_page", true));
            return;
        }
        if ("notes".equals(act)) {
            Chat notes = notesChat;
            if (notes == null) for (Chat c : allChats) if ("notes".equals(c.getType())) { notes = c; break; }
            if (notes != null) {
                pendingAction = null;
                getIntent().removeExtra(EXTRA_ACTION);
                openChat(notes, null, getColor(R.color.lu_g_ff));
            } else if (fin) {
                pendingAction = null;
            }
            return;
        }
        pendingAction = null;
    }
    /** Чат, який треба відкрити після тапу по сповіщенню (щойно знайдемо його в списку). */
    private String pendingOpenChat;

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (switchIfNeeded(intent)) return;
        String act = intent.getStringExtra(EXTRA_ACTION);
        if (act != null) { pendingAction = act; runPendingAction(false); }
        String id = intent.getStringExtra(EXTRA_OPEN_CHAT);
        if (id == null || id.isEmpty()) return;
        pendingOpenChat = id;
        if (!openPendingChat(false)) loadChats();
    }

    /** final — список уже з сервера: якщо чату там немає, відкриваємо його напряму. */
    private boolean openPendingChat(boolean fin) {
        String id = pendingOpenChat;
        if (id == null) return true;
        for (Chat c : allChats) {
            if (id.equals(c.getId())) {
                pendingOpenChat = null;
                String jump = getIntent().getStringExtra(com.linkup.linkupmobile.ui.chat.FloatingPlayer.EXTRA_JUMP);
                if (jump != null) jumpOnOpen = jump;
                getIntent().removeExtra(EXTRA_OPEN_CHAT);
                getIntent().removeExtra(com.linkup.linkupmobile.ui.chat.FloatingPlayer.EXTRA_JUMP);
                openChat(c, null, getColor(R.color.lu_g_ff));
                return true;
            }
        }
        if (!fin) return false;
        pendingOpenChat = null;
        getIntent().removeExtra(EXTRA_OPEN_CHAT);
        Intent i = new Intent(this, ChatActivity.class);
        i.putExtra("CHAT_ID", id);
        if (currentUser != null) i.putExtra("CURRENT_USER_ID", currentUser.getId());
        startActivity(i);
        return true;
    }

    /** Миттєвий показ збереженого списку чатів і оформлення, поки сервер відповідає. */
    private void showCached() {
        chatRepository.cachedChats(new ChatRepository.ChatsCallback() {
            @Override
            public void onSuccess(List<Chat> chats) {
                if (isFinishing() || isDestroyed() || chatsFromNet || !allChats.isEmpty() || chats.isEmpty()) return;
                hideListSkeleton();
                allChats.addAll(chats);
                updateTiles();
                applyFilter();
                prefetchChats(false);
                openPendingChat(false);
                runPendingAction(false);
            }

            @Override
            public void onError(String message) { }
        });
        final String key = "decor_" + EdgeClient.getMyUserId();
        com.linkup.linkupmobile.utils.LocalCache.IO.execute(() -> {
            String raw = com.linkup.linkupmobile.utils.LocalCache.read(key);
            if (raw == null) return;
            try {
                com.google.gson.JsonObject o = com.google.gson.JsonParser.parseString(raw).getAsJsonObject();
                handler.post(() -> { if (!decorFromNet && !isFinishing() && !isDestroyed()) applyDecor(o); });
            } catch (Exception ignored) { }
        });
    }

    private void bindViews() {
        mainScroll = findViewById(R.id.mainScroll);
        chatRecyclerView = findViewById(R.id.chatsRecyclerView);
        pinnedRecyclerView = findViewById(R.id.quickRecyclerView);
        pinnedBlock = findViewById(R.id.pinnedBlock);
        emptyState = findViewById(R.id.emptyState);
        emptyTitle = findViewById(R.id.emptyTitle);
        emptySubtitle = findViewById(R.id.emptySubtitle);
        listProgress = findViewById(R.id.listProgress);
        // Замість кружечка — скелет рядків (зникає, щойно з'являться чати з кешу чи з сервера)
        listProgress.setVisibility(View.GONE);
        ViewGroup lpParent = (ViewGroup) listProgress.getParent();
        listSkeleton = com.linkup.linkupmobile.ui.custom.Skeleton.chatRows(this, 7);
        lpParent.addView(listSkeleton, lpParent.indexOfChild(listProgress),
                new android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.TOP));
        textScreenTitle = findViewById(R.id.textScreenTitle);
        textChatCount = findViewById(R.id.textChatCount);
        listTitleRow = (View) textScreenTitle.getParent();
        compactBar = findViewById(R.id.compactBar);
        compactTitle = findViewById(R.id.compactTitle);

        tileUnreadCount = findViewById(R.id.tileUnreadCount);
        tileUnreadLabel = findViewById(R.id.tileUnreadLabel);
        tileUnreadSub = findViewById(R.id.tileUnreadSub);
        tileUnreadIcon = findViewById(R.id.tileUnreadIcon);
        tileUnreadAvatars = findViewById(R.id.tileUnreadAvatars);
        tileNotesSub = findViewById(R.id.tileNotesSub);
        tileOnlineSub = findViewById(R.id.tileOnlineSub);
        tileOnlineAvatars = findViewById(R.id.tileOnlineAvatars);
    }

    // ═════════════ Користувач і сесія ═════════════

    private void restoreUser() {
        TokenManager tokenManager = new TokenManager(this);
        String savedToken = tokenManager.getToken();
        if (savedToken != null) EdgeClient.setSessionToken(savedToken);

        if (getIntent().hasExtra("CURRENT_USER")) {
            currentUser = (User) getIntent().getSerializableExtra("CURRENT_USER");
            if (currentUser != null) {
                tokenManager.saveSession(currentUser.getId(), currentUser.getToken(),
                        currentUser.getFirstName(), currentUser.getAvatarUrl());
            }
        }
        if (currentUser == null) currentUser = sessionManager.getCurrentUser();
        if (currentUser == null) {
            currentUser = new User();
            currentUser.setId(tokenManager.getUserId());
            currentUser.setFirstName(tokenManager.getUserName());
        }
        EdgeClient.setMyUserId(currentUser.getId());
    }

    /** Свіжий профіль із сервера (ім'я, аватар, тег). */
    private void refreshProfile() {
        if (!sessionManager.isLoggedIn()) {
            goToLogin();
            return;
        }
        chatRepository.getUserProfile(currentUser.getId(), new ChatRepository.UsersCallback() {
            @Override
            public void onSuccess(List<User> users) {
                if (users == null || users.isEmpty()) return;
                User remote = users.get(0);
                sessionManager.saveUser(remote);
                currentUser = remote;
                com.linkup.linkupmobile.utils.Accounts.syncActive(MainActivity.this); // свіже ім'я й аватар у списку акаунтів
                EdgeClient.setMyUserId(remote.getId());
                if (chatAdapter != null) chatAdapter.setMyUserId(remote.getId());
                bindProfile();
            }

            @Override
            public void onError(String message) {
                if ("DELETED".equals(message)) showAccountDeletedDialog();
            }
        });
    }

    private void showAccountDeletedDialog() {
        if (isFinishing() || isDestroyed()) return;
        com.linkup.linkupmobile.utils.Glass.dialog(new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(L.t("Акаунт не знайдено"))
                .setMessage(L.t("Цей акаунт видалено або заблоковано. Увійдіть знову."))
                .setCancelable(false)
                .setPositiveButton(L.t("ОК"), (d, w) -> {
                    sessionManager.logoutUser();
                    goToLogin();
                })
                .show());
    }

    private void goToLogin() {
        if (sessionManager.switchedToOther) { com.linkup.linkupmobile.utils.Accounts.relaunch(this, null, 600); return; }
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void askNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                && androidx.core.content.ContextCompat.checkSelfPermission(this, android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            androidx.core.app.ActivityCompat.requestPermissions(this,
                    new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 101);
        }
    }

    private void updateFcmToken() {
        com.google.firebase.messaging.FirebaseMessaging.getInstance().getToken().addOnCompleteListener(task -> {
            if (task.isSuccessful()) new AuthRepository().updateUserToken(currentUser.getId(), task.getResult());
        });
    }

    // ═════════════ Розкладка ═════════════

    // ═════════════ Міні-плеєр ═════════════

    private com.linkup.linkupmobile.ui.chat.MiniPlayer miniPlayer;
    private int navInset, playerSpace;
    private String jumpOnOpen;

    /** Голосове грає далі після виходу з чату — керування плаваючою капсулою знизу; тап — відкрити той чат. */
    /** Міні-плеєр тепер глобальний (FloatingPlayer) — тут лише відступ під списком і відкриття чату. */
    private void setupMiniPlayer() { }

    @Override
    public void onPlayerSpace(int px) {
        playerSpace = px;
        View content = findViewById(R.id.mainContent);
        if (content != null) content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(), dp(28) + navInset + playerSpace);
    }

    @Override
    public boolean onPlayerOpen(com.linkup.linkupmobile.ui.chat.VoicePlayer.Track t) {
        if (t.chatId == null) return true;
        for (Chat c : allChats) {
            if (t.chatId.equals(c.getId())) {
                jumpOnOpen = t.id;
                openChat(c);
                return true;
            }
        }
        return true;
    }

    private void setupInsets() {
        View root = findViewById(R.id.mainRootLayout);
        View content = findViewById(R.id.mainContent);
        View searchHeader = findViewById(R.id.searchHeaderWrapper);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = com.linkup.linkupmobile.utils.SafeArea.of(insets);
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            navInset = bars.bottom;
            content.setPadding(content.getPaddingLeft(), bars.top, content.getPaddingRight(), dp(28) + bars.bottom + playerSpace);
            // список при прокрутці тане під статус-баром, а не налазить на годинник
            com.linkup.linkupmobile.utils.SoftEdges.statusScrim(MainActivity.this, bars.top);
            if (stickyTop != bars.top) { stickyTop = bars.top; updateStickyBg(); }
            if (miniPlayer != null) {
                ViewGroup.MarginLayoutParams ml = (ViewGroup.MarginLayoutParams) miniPlayer.getLayoutParams();
                if (ml.bottomMargin != bars.bottom + dp(12)) { ml.bottomMargin = bars.bottom + dp(12); miniPlayer.setLayoutParams(ml); }
            }
            compactBar.setPadding(compactBar.getPaddingLeft(), bars.top + dp(8), compactBar.getPaddingRight(), dp(10));
            searchHeader.setPadding(searchHeader.getPaddingLeft(), bars.top + dp(12), searchHeader.getPaddingRight(), dp(8));
            View sr = findViewById(R.id.searchRecyclerView);
            sr.setPadding(sr.getPaddingLeft(), sr.getPaddingTop(), sr.getPaddingRight(), dp(40) + Math.max(bars.bottom, ime.bottom));
            return insets;
        });
    }

    // ═════════════ Шапка ═════════════

    private void setupHeader() {
        View avatar = findViewById(R.id.navProfileStandalone);
        avatar.setOnClickListener(v -> showMyProfile(avatar));
        avatar.setOnLongClickListener(v -> { // як у Telegram: затиснути свою аватарку — перемкнути акаунт
            com.linkup.linkupmobile.utils.UiSounds.feedback(v, android.view.HapticFeedbackConstants.LONG_PRESS);
            AccountsSheet.show(this, avatar);
            return true;
        });
        findViewById(R.id.btnHeaderSettings).setOnClickListener(v -> openProfile(v)); // одна сторінка налаштувань (як в iOS), без проміжного меню
        bindProfile();
    }

    /** Вікно ще живе (відповіді мережі можуть прийти після перестворення, напр. при зміні теми). */
    private boolean alive() { return !isFinishing() && !isDestroyed(); }

    private void bindProfile() {
        if (!alive()) return;
        TextView greeting = findViewById(R.id.textGreeting);
        TextView name = findViewById(R.id.textUserName);
        greeting.setText(greetingByTime() + ",");
        String n = currentUser.getFirstName();
        if (n == null || n.isEmpty() || "null".equals(n)) n = currentUser.getName();
        // Ім'я з Premium-оформленням ставить loadMyStyle — не затираємо його звичайним текстом
        if (!headerStyled) name.setText(n != null && !n.isEmpty() ? n : L.t("Користувач"));

        ImageView avatar = findViewById(R.id.navProfileAvatar);
        if (currentUser.getAvatarUrl() != null && !currentUser.getAvatarUrl().isEmpty()) {
            Glide.with(this).load(com.linkup.linkupmobile.utils.Img.avatar(currentUser.getAvatarUrl())).circleCrop().into(avatar);
        }
    }

    private com.linkup.linkupmobile.ui.custom.ProfileFrameView headerFrame;
    private boolean headerStyled = false;

    /** Власне Premium-оформлення в шапці: градієнт імені, емодзі, значок і рамка навколо аватара. */
    private void loadMyStyle() {
        com.linkup.linkupmobile.data.repository.SettingsRepository.cachedProfile("me", r -> {
            com.google.gson.JsonObject u = EdgeClient.obj(r, "user");
            if (u == null || isFinishing() || isDestroyed()) return;
            // ім'я / тег не за новими правилами — 12 годин на зміну (або вже змінено за поштою)
            getWindow().getDecorView().postDelayed(() -> {
                if (!isFinishing() && !isDestroyed() && hasWindowFocus()) com.linkup.linkupmobile.utils.NameFix.check(this, r);
            }, 1800);
            com.linkup.linkupmobile.utils.AppLock.setEnabled(this, EdgeClient.bool(u, "is_app_lock_enabled"));
            EdgeClient.setAdmin("admin".equals(EdgeClient.str(u, "system_role")));
            com.linkup.linkupmobile.data.model.ProfileStyle st = com.linkup.linkupmobile.data.model.ProfileStyle.from(u.get("profile_style"));
            TextView name = findViewById(R.id.textUserName);
            String n = EdgeClient.str(u, "firstName");
            if (n == null || n.isEmpty()) n = name.getText().toString();
            headerStyled = true;
            com.linkup.linkupmobile.ui.custom.ProfileDecor.decorateName(name, n, st, EdgeClient.bool(u, "premium"),
                    com.linkup.linkupmobile.utils.LuFont.extrabold(), getColor(R.color.lu_text_primary));
            View card = findViewById(R.id.navProfileStandalone);
            ViewGroup holder = (ViewGroup) card.getParent();
            if (headerFrame == null) {
                headerFrame = new com.linkup.linkupmobile.ui.custom.ProfileFrameView(this);
                // Рамка більша за аватар, щоб сяйво мало місце і не обрізалось квадратом
                headerFrame.setRingInset(Math.round(5.5f * getResources().getDisplayMetrics().density)); // кільце 23.5dp від центру (аватар — 19dp), сяйво в межах 58dp
                holder.setClipChildren(false);
                if (holder.getParent() instanceof ViewGroup) ((ViewGroup) holder.getParent()).setClipChildren(false);
                // над аватаром (як у профілі в налаштуваннях), під крапкою "онлайн"
                holder.addView(headerFrame, holder.indexOfChild(card) + 1, new android.widget.FrameLayout.LayoutParams(-1, -1));
            }
            int[] pal = com.linkup.linkupmobile.ui.custom.ProfileDecor.palette(st, EdgeClient.str(u, "aura_color"));
            String fr = st != null ? st.frame() : "none";
            headerFrame.setFrame(fr, pal[0], pal[1]);
            String av = EdgeClient.str(u, "avatar_url");
            if (av != null && !av.isEmpty() && alive()) Glide.with(this).load(com.linkup.linkupmobile.utils.Img.avatar(av)).circleCrop().into((ImageView) findViewById(R.id.navProfileAvatar));
            holder.getChildAt(0).setVisibility("none".equals(fr) ? View.VISIBLE : View.INVISIBLE); // звичайне кільце
            // як у профілі в налаштуваннях: тонка біла обвідка відділяє аватар від рамки
            com.google.android.material.imageview.ShapeableImageView ava = findViewById(R.id.navProfileAvatar);
            boolean framed = !"none".equals(fr);
            ava.setStrokeColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE));
            float den = getResources().getDisplayMetrics().density;
            ava.setStrokeWidth(framed ? 1.5f * den : 0);
            int sp = framed ? Math.round(0.75f * den) : 0;
            ava.setPadding(sp, sp, sp, sp);
        }, err -> { });
    }

    private String greetingByTime() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 5 && h < 12) return L.t("Доброго ранку");
        if (h >= 12 && h < 18) return L.t("Добрий день");
        if (h >= 18 && h < 23) return L.t("Добрий вечір");
        return L.t("Доброї ночі");
    }

    // ═════════════ Мій профіль і свайпи рядків ═════════════

    /** Тап по моїй аватарці в шапці — картка профілю (з неї — редагування, оформлення, налаштування). */
    private void showMyProfile(View standalone) {
        View av = findViewById(R.id.navProfileAvatar);
        ProfileCard.show(this, av != null ? av : standalone, new ProfileCard.Host() {
            @Override public void openSettings(View shared) { openProfile(standalone); }
            @Override public void openSettingsPage(String page) {
                Intent i = new Intent(MainActivity.this, com.linkup.linkupmobile.ui.settings.SettingsActivity.class);
                i.putExtra("lu_open_page", page);
                putRevealFrom(i);
                startActivity(i);
                //noinspection deprecation
                overridePendingTransition(0, 0);
            }
        });
    }

    private ChatRowSwipe.Action rowAction(int pos, boolean right) {
        if (pos < 0 || pos >= shownChats.size()) return null;
        Chat c = shownChats.get(pos);
        if (c.getId() == null) return null;
        if (right) {
            if (c.getUnreadCount() > 0)
                return new ChatRowSwipe.Action(L.t("Прочитано"), R.drawable.lu_ic_check,
                        com.linkup.linkupmobile.utils.LuTheme.accent(this), () -> markChatRead(c));
            return new ChatRowSwipe.Action(c.isPinned() ? L.t("Відкріпити") : L.t("Закріпити"), R.drawable.lu_ic_pin,
                    0xFFE58E26, () -> togglePin(c));
        }
        if ("notes".equals(c.getType())) return null;
        // уліво — в архів / з архіву (як у Telegram); «Без звуку» — у профілі чату
        return new ChatRowSwipe.Action(c.isArchived() ? L.t("З архіву") : L.t("В архів"), R.drawable.lu_ic_inbox,
                0xFF7C7F9A, () -> toggleArchive(c));
    }

    private void toggleArchive(Chat c) {
        boolean to = !c.isArchived();
        boolean wasPinned = c.isPinned();
        c.setArchived(to);
        if (to && wasPinned) { c.setPinned(false); placeAfterPinToggle(c); } // архівований — не закріплений
        updateTiles();
        applyFilter();
        chatRepository.setArchived(c.getId(), to, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(MainActivity.this, to ? L.t("Чат в архіві") : L.t("Чат повернуто з архіву"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onError(String message) {
                c.setArchived(!to);
                if (to && wasPinned) { c.setPinned(true); placeAfterPinToggle(c); }
                updateTiles();
                applyFilter();
                Toast.makeText(MainActivity.this, L.t("Не вдалося змінити архів"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void markChatRead(Chat c) {
        chatRepository.markMessagesAsRead(c.getId(), currentUser.getId());
        c.setUnreadCount(0);
        updateTiles();
        applyFilter();
    }

    // ═════════════ Закріплення (як у Telegram) ═════════════

    /** Закріплені йдуть першими; перетягувати можна в «Усі чати». */
    private boolean canDragPin(int pos) {
        return filter == Filter.ALL && pos >= 0 && pos < shownChats.size() && shownChats.get(pos).isPinned();
    }

    private boolean movePin(int from, int to) {
        if (!canDragPin(from) || !canDragPin(to) || from == to) return false;
        Chat a = shownChats.get(from), b = shownChats.get(to);
        shownChats.add(to, shownChats.remove(from));
        if (from < shownKeys.size() && to < shownKeys.size()) {
            shownKeys.add(to, shownKeys.remove(from));
            shownSigs.add(to, shownSigs.remove(from));
        }
        if (allChats.remove(a)) {
            int ib = allChats.indexOf(b);
            if (ib >= 0) allChats.add(to > from ? ib + 1 : ib, a);
            else allChats.add(0, a);
        }
        chatAdapter.notifyItemMoved(from, to);
        return true;
    }

    /** Порядок закріплених — на сервер (однаковий на телефоні й комп'ютері). */
    private void savePinOrder() {
        List<String> ids = new ArrayList<>();
        int i = 0;
        for (Chat c : allChats) if (c.isPinned()) { c.setPinOrder(i++); ids.add(c.getId()); }
        if (ids.isEmpty()) return;
        chatRepository.reorderPins(ids, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() { }
            @Override public void onError(String message) {
                Toast.makeText(MainActivity.this, L.t("Не вдалося зберегти порядок закріплених"), Toast.LENGTH_SHORT).show();
                loadChats();
            }
        });
    }

    /** Одразу на місце: закріплений — нагору, відкріплений — серед решти за часом. */
    private void placeAfterPinToggle(Chat c) {
        allChats.remove(c);
        if (c.isPinned()) {
            Integer top = null;
            for (Chat x : allChats) if (x.isPinned() && x.getPinOrder() != null) top = top == null ? x.getPinOrder() : Math.min(top, x.getPinOrder());
            c.setPinOrder(top == null ? 0 : top - 1);
            allChats.add(0, c);
            return;
        }
        c.setPinOrder(null);
        long t = isoEpoch(c.getTimestamp());
        int to = 0;
        while (to < allChats.size() && allChats.get(to).isPinned()) to++;
        while (to < allChats.size() && isoEpoch(allChats.get(to).getTimestamp()) > t) to++;
        allChats.add(to, c);
    }

    private void togglePin(Chat c) {
        boolean was = c.isPinned();
        Integer wasOrder = c.getPinOrder();
        c.setPinned(!was);
        placeAfterPinToggle(c);
        updateTiles();
        applyFilter();
        chatRepository.togglePin(c.getId(), new ChatRepository.ActionCallback() {
            @Override public void onSuccess() { }
            @Override public void onError(String message) {
                c.setPinned(was);
                placeAfterPinToggle(c);
                c.setPinOrder(wasOrder);
                updateTiles();
                applyFilter();
                Toast.makeText(MainActivity.this, L.t("Не вдалося змінити закріплення"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void toggleMute(Chat c) {
        boolean mute = !c.isMuted();
        c.setMuted(mute);
        applyFilter();
        chatRepository.setMute(c.getId(), mute, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(MainActivity.this, mute ? L.t("Сповіщення вимкнено") : L.t("Сповіщення увімкнено"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onError(String message) {
                c.setMuted(!mute);
                applyFilter();
                Toast.makeText(MainActivity.this, L.t("Не вдалося змінити сповіщення"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    /** Меню під шестернею (як на десктопі); пункт відкриває сторінку налаштувань, що розкривається з нього. */
    private void showSettingsMenu(View gear) {
        SettingsMenu.show(this, gear, new SettingsMenu.Host() {
            @Override public void open(String page, View from, int[] cardRect) {
                Intent i = new Intent(MainActivity.this, com.linkup.linkupmobile.ui.settings.SettingsActivity.class);
                i.putExtra("lu_open_page", page);
                i.putExtra("lu_only_page", true);
                int[] l = new int[2];
                from.getLocationInWindow(l);
                i.putExtra(com.linkup.linkupmobile.ui.settings.SettingsActivity.EXTRA_MORPH, cardRect);
                startActivity(i);
                //noinspection deprecation
                overridePendingTransition(0, 0);
            }
            @Override public void logout() {
                com.linkup.linkupmobile.utils.Glass.dialog(new androidx.appcompat.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle(L.t("Вийти з акаунта?"))
                        .setMessage(L.t("Ви завжди зможете увійти знову за кодом із пошти."))
                        .setPositiveButton(L.t("Вийти"), (d, w) -> {
                            new AuthRepository().logout();
                            sessionManager.logoutUser();
                            goToLogin();
                        })
                        .setNegativeButton(L.t("Скасувати"), null)
                        .show());
            }
            @Override public String myName() { return currentUser != null ? currentUser.getName() : null; }
            @Override public String myTag() { return currentUser != null ? currentUser.getLinkTag() : null; }
            @Override public String myAvatar() { return currentUser != null ? currentUser.getAvatarUrl() : null; }
        });
    }

    /** Звідки розкриваються налаштування: центр шестерні (вона ж робить оберт). */
    private void putRevealFrom(Intent intent) {
        View g = findViewById(R.id.btnHeaderSettings);
        if (g == null || !g.isAttachedToWindow()) return;
        int[] l = new int[2];
        g.getLocationInWindow(l);
        intent.putExtra(com.linkup.linkupmobile.ui.settings.SettingsActivity.EXTRA_REVEAL,
                new int[]{l[0] + g.getWidth() / 2, l[1] + g.getHeight() / 2, g.getWidth() / 2, 1});
        g.animate().rotationBy(120f).setDuration(420).setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
        gearOut = true;
    }

    private boolean gearOut;

    private void openProfile(View sharedAvatar) {
        setExitSharedElementCallback((android.app.SharedElementCallback) null);
        Intent intent = new Intent(this, com.linkup.linkupmobile.ui.settings.SettingsActivity.class);
        putRevealFrom(intent);
        startActivity(intent);
        //noinspection deprecation
        overridePendingTransition(0, 0);
    }

    // ═════════════ Плитки ═════════════

    private TilePanels tilePanels;

    private TilePanels panels() {
        if (tilePanels == null) tilePanels = new TilePanels(this, chatRepository, new TilePanels.Host() {
            @Override public void openChat(Chat chat) { MainActivity.this.openChat(chat); }
            @Override public List<Chat> chats() { return allChats; }
            @Override public Map<String, Boolean> presence() { return presence; }
            @Override public String myName() { return currentUser != null ? currentUser.getName() : null; }
            @Override public String myAvatar() { return currentUser != null ? currentUser.getAvatarUrl() : null; }
            @Override public void refresh() { loadChats(); }
        });
        return tilePanels;
    }

    private void setupTiles() {
        // Непрочитані → історія повідомлень (непрочитані по чатах + стрічка останніх)
        findViewById(R.id.tileUnread).setOnClickListener(v -> panels().showHistory());
        findViewById(R.id.tileUnread).setOnLongClickListener(v -> {
            if (unreadChats.isEmpty()) { nudge(v); return true; }
            setFilter(Filter.UNREAD);
            scrollToList();
            return true;
        });
        findViewById(R.id.tileNotes).setOnClickListener(v -> {
            if (notesChat != null) openChat(notesChat, v, getColor(R.color.lu_g_ff));
            else { nudge(v); Toast.makeText(this, L.t("Нотатки ще завантажуються"), Toast.LENGTH_SHORT).show(); }
        });
        // Онлайн → хто в мережі + видимість мого онлайну
        findViewById(R.id.tileOnline).setOnClickListener(v -> panels().showOnline());
        findViewById(R.id.tileOnline).setOnLongClickListener(v -> {
            if (onlineChats.isEmpty()) { nudge(v); return true; }
            setFilter(Filter.ONLINE);
            scrollToList();
            return true;
        });
        findViewById(R.id.tileSearch).setOnClickListener(v -> openSearch(L.t("Люди"), v));
        findViewById(R.id.btnNewChat).setOnClickListener(v -> createFlow().showMenu(v));

        for (int id : new int[]{R.id.tileUnread, R.id.tileNotes, R.id.tileOnline, R.id.tileSearch, R.id.waitingStrip}) {
            addPressScale(findViewById(id));
        }
        setupWaiting();

        // Зелена крапка "дихає"
        View pulse = findViewById(R.id.tileOnlinePulse);
        onlinePulse = ObjectAnimator.ofPropertyValuesHolder(pulse,
                PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, 1.35f),
                PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, 1.35f));
        onlinePulse.setDuration(900);
        onlinePulse.setRepeatMode(ValueAnimator.REVERSE);
        onlinePulse.setRepeatCount(ValueAnimator.INFINITE);
    }

    /** Плитка трохи "провалюється" під пальцем і пружинить назад. */
    private void addPressScale(View v) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.96f).scaleY(0.96f).setDuration(110).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
                    break;
            }
            return false;
        });
    }

    /** Легке похитування — "тут нічого немає". */
    private void nudge(View v) {
        ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0, dp(6), -dp(5), dp(3), -dp(2), 0).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).start();
    }

    /** Перераховує плитки з поточних даних (після завантаження і кожного sync). */
    private void updateTiles() {
        notesChat = null;
        unreadChats.clear();
        onlineChats.clear();
        pinnedChats.clear();
        int unreadMessages = 0;
        Set<String> seenPartners = new HashSet<>();
        for (Chat c : allChats) {
            if ("notes".equals(c.getType())) { notesChat = c; continue; }
            if (c.isArchived()) continue; // архів не рахується в плитках
            if (c.getUnreadCount() > 0) {
                unreadChats.add(c);
                unreadMessages += c.getUnreadCount();
            }
            if (c.isPinned()) pinnedChats.add(c);
            if (isOnline(c) && seenPartners.add(c.getPartnerId())) onlineChats.add(c);
        }

        // Непрочитані
        animateNumber(tileUnreadCount, shownUnread, unreadMessages);
        shownUnread = unreadMessages;
        tileUnreadLabel.setText(unreadWord(unreadMessages));
        if (unreadChats.isEmpty()) {
            tileUnreadSub.setText(L.t("Все прочитано"));
            tileUnreadIcon.setImageResource(R.drawable.lu_ic_check);
        } else {
            tileUnreadSub.setText(unreadChats.size() == 1
                    ? unreadChats.get(0).getName()
                    : L.t("у ") + unreadChats.size() + " " + chatsWord(unreadChats.size()));
            tileUnreadIcon.setImageResource(R.drawable.lu_ic_inbox);
        }
        fillStack(tileUnreadAvatars, unreadChats, 26, 3);

        // Нотатки
        String note = notesChat != null ? notesChat.getLastMessage() : null;
        tileNotesSub.setText(note != null && !note.isEmpty() ? note : L.t("Збережені повідомлення"));

        // Онлайн
        if (onlineChats.isEmpty()) {
            tileOnlineSub.setText(L.t("Нікого немає"));
            if (onlinePulse.isRunning()) onlinePulse.end();
        } else {
            tileOnlineSub.setText(onlineChats.size() == 1
                    ? firstName(onlineChats.get(0).getName())
                    : onlineChats.size() + " " + peopleWord(onlineChats.size()));
            if (!onlinePulse.isRunning()) onlinePulse.start();
        }
        fillStack(tileOnlineAvatars, onlineChats, 24, 3);

        // Закріплені
        StringBuilder ps = new StringBuilder();
        for (Chat c : pinnedChats) ps.append(chatSig(c)).append('\n');
        if (!ps.toString().equals(lastPinnedSig)) {
            lastPinnedSig = ps.toString();
            pinnedAdapter.notifyDataSetChanged();
        }
        if (presence != lastPinnedPresence) {
            lastPinnedPresence = presence;
            pinnedAdapter.setPresence(presence);
        }
        pinnedBlock.setVisibility(View.GONE); // закріплені — першими у списку зі шпилькою (як у Telegram)
    }

    private String lastPinnedSig;
    private Map<String, Boolean> lastPinnedPresence;
    private List<String> shownKeys = new ArrayList<>(), shownSigs = new ArrayList<>();

    /** Все, що видно в рядку чату: якщо не змінилось — рядок не перемальовуємо. */
    private String chatSig(Chat c) {
        return com.linkup.linkupmobile.utils.Drafts.get(this, c.getId()) + '\u0001' + c.getId() + '\u0001' + c.getName() + '\u0001' + c.getLastMessage() + '\u0001' + c.getTimestamp()
                + '\u0001' + c.getUnreadCount() + '\u0001' + c.getAvatarUrl() + '\u0001' + c.getType()
                + '\u0001' + c.getLastSenderId() + '\u0001' + c.isPinned() + '\u0001' + c.isMuted()
                + '\u0001' + c.getUnreadMentions() + '\u0001' + (c.getStreak() != null ? c.getStreak().sig() : "-");
    }

    private boolean isOnline(Chat c) {
        return c.getPartnerId() != null && Boolean.TRUE.equals(presence.get(c.getPartnerId()));
    }

    /** Аватарки, що накладаються одна на одну (до max штук). */
    private void fillStack(LinearLayout box, List<Chat> chats, int sizeDp, int max) {
        int n = Math.min(max, chats.size());
        StringBuilder key = new StringBuilder();
        for (int i = 0; i < n; i++) key.append(chats.get(i).getId()).append('|').append(chats.get(i).getAvatarUrl()).append(';');
        if (key.toString().equals(box.getTag())) return;
        box.setTag(key.toString());
        box.removeAllViews();
        for (int i = 0; i < n; i++) {
            Chat c = chats.get(i);
            ImageView iv = new ImageView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp));
            if (i > 0) lp.setMarginStart(-dp(sizeDp / 3));
            iv.setLayoutParams(lp);
            iv.setBackgroundResource(R.drawable.lu_avatar_stack_ring);
            int p = dp(2);
            iv.setPadding(p, p, p, p);
            iv.setTranslationZ(n - i); // перший — зверху
            if (c.getAvatarUrl() != null && !c.getAvatarUrl().isEmpty() && alive()) {
                Glide.with(this).load(com.linkup.linkupmobile.utils.Img.avatar(c.getAvatarUrl())).circleCrop().placeholder(R.drawable.lu_avatar_placeholder).into(iv);
            } else {
                iv.setImageResource(R.drawable.lu_avatar_placeholder);
            }
            box.addView(iv);
        }
        box.setVisibility(n > 0 ? View.VISIBLE : View.GONE);
    }

    private void animateNumber(TextView tv, int from, int to) {
        if (from == to) {
            tv.setText(String.valueOf(to));
            return;
        }
        ValueAnimator a = ValueAnimator.ofInt(from, to);
        a.setDuration(Math.min(900, 300 + Math.abs(to - from) * 40L));
        a.setInterpolator(EASE);
        a.addUpdateListener(an -> tv.setText(String.valueOf(an.getAnimatedValue())));
        a.start();
        if (to > from) { // нові повідомлення — плитка підстрибує
            tv.animate().scaleX(1.15f).scaleY(1.15f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                    .withEndAction(() -> tv.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start()).start();
        }
    }

    private static String plural(int n, String one, String few, String many) {
        if (!"uk".equals(L.lang())) return n == 1 ? one : many; // інші мови: 1 / решта
        int m10 = n % 10, m100 = n % 100;
        if (m10 == 1 && m100 != 11) return one;
        if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return few;
        return many;
    }

    private static String unreadWord(int n) { return plural(n, L.t("непрочитане"), L.t("непрочитані"), L.t("непрочитаних")); }
    private static String chatsWord(int n) { return plural(n, L.t("чаті"), L.t("чатах"), L.t("чатах")); }
    private static String peopleWord(int n) { return plural(n, L.t("людина"), L.t("людини"), L.t("людей")); }

    private static String firstName(String full) {
        if (full == null) return "";
        int i = full.indexOf(' ');
        return i > 0 ? full.substring(0, i) : full;
    }

    // ═════════════ Списки ═════════════

    private void setupLists() {
        chatAdapter = new ChatAdapter(shownChats, this::openChat);
        chatAdapter.setMyUserId(currentUser.getId());
        chatRecyclerView.setLayoutManager(new LinearLayoutManager(this));
        chatRecyclerView.setItemAnimator(null); // анімації рядків робимо самі; стандартна перериває їх на півдорозі
        chatRecyclerView.setAdapter(chatAdapter);
        chatRecyclerView.setNestedScrollingEnabled(false);
        // свайпи рядків: вправо — прочитано / закріпити, вліво — без звуку
        new androidx.recyclerview.widget.ItemTouchHelper(new ChatRowSwipe(this, new ChatRowSwipe.Host() {
            @Override public ChatRowSwipe.Action action(int position, boolean right) { return rowAction(position, right); }
            @Override public boolean canDrag(int position) { return canDragPin(position); }
            @Override public boolean move(int from, int to) { return movePin(from, to); }
            @Override public void dragEnded() { savePinOrder(); }
        })).attachToRecyclerView(chatRecyclerView);

        pinnedAdapter = new QuickChatAdapter(pinnedChats, this::openChat, R.layout.item_pinned_tile);
        pinnedRecyclerView.setLayoutManager(new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        pinnedRecyclerView.setItemAnimator(null);
        pinnedRecyclerView.setAdapter(pinnedAdapter);
    }

    private long decorLoadedAt = 0;

    /** Premium-оформлення співрозмовників для рядків списку (одним запитом, не частіше ніж раз на хвилину). */
    private void loadPartnerDecor() {
        long now = System.currentTimeMillis();
        if (now - decorLoadedAt < 60_000) return;
        decorLoadedAt = now;
        com.linkup.linkupmobile.data.repository.SettingsRepository.profile("list", r -> {
            if (isFinishing() || isDestroyed()) return;
            decorFromNet = true;
            com.linkup.linkupmobile.utils.LocalCache.put("decor_" + EdgeClient.getMyUserId(), r.toString());
            applyDecor(r);
        }, err -> decorLoadedAt = 0);
    }

    private void applyDecor(com.google.gson.JsonObject r) {
        {
            Map<String, ChatAdapter.Decor> m = new HashMap<>();
            for (com.google.gson.JsonElement e : EdgeClient.arr(r, "users")) {
                if (!e.isJsonObject()) continue;
                com.google.gson.JsonObject u = e.getAsJsonObject();
                if (!EdgeClient.bool(u, "premium")) continue;
                String id = EdgeClient.str(u, "id");
                if (id == null) continue;
                m.put(id, new ChatAdapter.Decor(com.linkup.linkupmobile.data.model.ProfileStyle.from(u.get("profile_style")),
                        EdgeClient.str(u, "aura_color")));
            }
            chatAdapter.setDecor(m);
            if (searchAdapter != null) searchAdapter.setDecor(m);
        }
    }

    /** Останнє повідомлення чату, з якого щойно вийшли, — у рядок списку без очікування сервера. */
    private void applyReturnPreview() {
        String id = com.linkup.linkupmobile.ui.chat.ChatActivity.lastClosedChatId;
        com.linkup.linkupmobile.ui.chat.ChatActivity.lastClosedChatId = null;
        if (id == null || allChats.isEmpty()) return;
        java.util.List<com.linkup.linkupmobile.data.model.Message> ms =
                com.linkup.linkupmobile.data.repository.ChatRepository.memo(id);
        int idx = -1;
        for (int i = 0; i < allChats.size(); i++) if (id.equals(allChats.get(i).getId())) { idx = i; break; }
        if (idx < 0) return;
        Chat c = allChats.get(idx);
        boolean changed = c.getUnreadCount() != 0;
        c.setUnreadCount(0); // ми щойно все прочитали
        if (ms != null && !ms.isEmpty()) {
            com.linkup.linkupmobile.data.model.Message m = ms.get(ms.size() - 1);
            String src = m.getRaw() != null ? m.getRaw() : m.getContent();
            String text = com.linkup.linkupmobile.data.api.ContentFormat.displayText(src);
            if ((text == null || text.isEmpty()) && m.getImageUrl() != null)
                text = com.linkup.linkupmobile.data.api.ContentFormat.PHOTO_PLACEHOLDER;
            String at = m.getCreatedAt() != null ? m.getCreatedAt() : m.getTimestamp();
            long mt = isoEpoch(at);
            if (mt == 0) { at = java.time.Instant.now().toString(); mt = System.currentTimeMillis(); }
            long ct = isoEpoch(c.getTimestamp());
            if (text != null && !text.isEmpty() && mt >= ct) {
                boolean mine = m.getSenderId() != null && m.getSenderId().equals(EdgeClient.getMyUserId());
                if ("group".equals(c.getType()) && !mine && m.getSenderName() != null && !m.getSenderName().isEmpty())
                    text = m.getSenderName() + ": " + text;
                if (!text.equals(c.getLastMessage()) || mt != ct) {
                    c.setLastMessage(text);
                    c.setTimestamp(at);
                    c.setLastSenderId(m.getSenderId());
                    changed = true;
                    // свіжий чат — нагору (під закріпленими)
                    if (!c.isPinned()) {
                        allChats.remove(idx);
                        int to = 0;
                        while (to < allChats.size() && allChats.get(to).isPinned()) to++;
                        allChats.add(to, c);
                    }
                }
            }
        }
        if (changed) {
            updateTiles();
            applyFilter();
        }
    }

    private static long isoEpoch(String iso) {
        if (iso == null) return 0;
        try { return java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli(); }
        catch (Exception e) { return 0; }
    }

    /** Хто зі співрозмовників — бот (bots.info одним запитом; відповідь — у пам'яті): значок «БОТ» у списку. */
    private void lookupBots() {
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (Chat c : allChats) {
            String t = c.getType();
            if (c.getPartnerId() != null && !"group".equals(t) && !"channel".equals(t) && !"notes".equals(t)) ids.add(c.getPartnerId());
        }
        final boolean[] asked = {false};
        asked[0] = com.linkup.linkupmobile.data.repository.Bots.lookup(ids, false, () -> {
            if (!asked[0] || isFinishing() || isDestroyed() || chatAdapter == null) return;
            chatAdapter.notifyItemRangeChanged(0, chatAdapter.getItemCount(), "decor");
        });
    }

    // ═════════════ «Чекають на тебе» ═════════════

    private WaitingForYou waiting;
    private View waitingStrip;
    private TextView waitingSub, waitingCount;

    private void setupWaiting() {
        waiting = new WaitingForYou(this, chatRepository);
        waitingStrip = findViewById(R.id.waitingStrip);
        waitingSub = findViewById(R.id.waitingSub);
        waitingCount = findViewById(R.id.waitingCount);
        ((TextView) findViewById(R.id.waitingTitle)).setText(L.t("Чекають на тебе"));
        waitingStrip.setOnClickListener(v -> panels().showWaiting(waiting.items(), new TilePanels.WaitingActions() {
            @Override public Chat chat(String chatId) { return waiting.chat(chatId); }
            @Override public void dismiss(com.linkup.linkupmobile.utils.Waiting.Item item) {
                waiting.dismiss(item);
                showWaiting(waiting.items());
            }
        }));
    }

    /** Перерахувати «Чекають на тебе» (не частіше, ніж раз на хвилину, якщо не force). */
    private void refreshWaiting(boolean force) {
        if (waiting == null || currentUser == null) return;
        java.util.List<String> handles = new java.util.ArrayList<>();
        String name = currentUser.getFirstName() != null ? currentUser.getFirstName() : currentUser.getName();
        if (name != null && !name.trim().isEmpty()) handles.add(name.trim().split("\\s+")[0]);
        if (currentUser.getLinkTag() != null) handles.add("@" + currentUser.getLinkTag());
        waiting.refresh(new java.util.ArrayList<>(allChats), currentUser.getId(), handles, force, items -> {
            if (!isFinishing() && !isDestroyed()) showWaiting(items);
        });
    }

    /** Смужка на головному: з'являється, коли є що чекає, і плавно ховається, коли все з відповіддю. */
    private void showWaiting(java.util.List<com.linkup.linkupmobile.utils.Waiting.Item> items) {
        if (waitingStrip == null) return;
        boolean show = items != null && !items.isEmpty();
        if (show) {
            com.linkup.linkupmobile.utils.Waiting.Item first = items.get(0);
            Chat ch = waiting.chat(first.chatId);
            String who = first.group ? (first.msg.senderName != null ? first.msg.senderName : "")
                    : (ch != null && ch.getName() != null ? ch.getName() : "");
            String text = first.msg.text != null ? first.msg.text.replace('\n', ' ') : "";
            waitingSub.setText(who.isEmpty() ? text : who + ": " + text);
            waitingCount.setText(String.valueOf(items.size()));
        }
        boolean visible = waitingStrip.getVisibility() == View.VISIBLE;
        if (show == visible) return;
        waitingStrip.animate().cancel();
        if (show) {
            waitingStrip.setVisibility(View.VISIBLE);
            waitingStrip.setAlpha(0f);
            waitingStrip.setTranslationY(-dp(10));
            waitingStrip.animate().alpha(1f).translationY(0f).setDuration(380)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        } else {
            waitingStrip.animate().alpha(0f).translationY(-dp(10)).setDuration(220)
                    .withEndAction(() -> waitingStrip.setVisibility(View.GONE)).start();
        }
    }

    private void loadChats() {
        handler.postDelayed(this::loadPartnerDecor, decorLoadedAt == 0 && !decorFromNet ? 1500 : 0);
        chatRepository.getUserChats(currentUser.getId(), new ChatRepository.ChatsCallback() {
            @Override
            public void onSuccess(List<Chat> chats) {
                if (isFinishing() || isDestroyed()) return;
                chatsFromNet = true;
                hideListSkeleton();
                allChats.clear();
                if (chats != null) allChats.addAll(chats);
                updateTiles();
                applyFilter();
                refreshWaiting(false);
                prefetchChats(true);
                openPendingChat(true);
                runPendingAction(true);
                // перші чати — у ярлики іконки й «Поділитися»
                java.util.List<Chat> top = new java.util.ArrayList<>();
                if (notesChat != null) top.add(notesChat);
                top.addAll(allChats);
                com.linkup.linkupmobile.utils.ChatShortcuts.publish(MainActivity.this, top);
                lookupBots();
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || isDestroyed()) return;
                hideListSkeleton();
                if (allChats.isEmpty()) {
                    emptyTitle.setText(L.t("Не вдалося завантажити чати"));
                    emptySubtitle.setText(L.t("Перевірте з'єднання — спробуємо ще раз автоматично"));
                    emptyState.setVisibility(View.VISIBLE);
                }
            }
        });
    }

    // ═════════════ Фільтри ═════════════

    private void setupFilters() {
        chipAll = findViewById(R.id.chipAll);
        chipUnread = findViewById(R.id.chipUnread);
        chipPrivate = findViewById(R.id.chipPrivate);
        chipGroups = findViewById(R.id.chipGroups);
        chipChannels = findViewById(R.id.chipChannels);
        chipAll.setOnClickListener(v -> setFilter(Filter.ALL));
        chipUnread.setOnClickListener(v -> setFilter(Filter.UNREAD));
        chipPrivate.setOnClickListener(v -> setFilter(Filter.PRIVATE));
        chipGroups.setOnClickListener(v -> setFilter(Filter.GROUPS));
        chipChannels.setOnClickListener(v -> setFilter(Filter.CHANNELS));
        // «Архів» — останнім, лише коли там щось є
        chipArchive = new TextView(this, null, 0, R.style.LuChip);
        chipArchive.setText(L.t("Архів"));
        chipArchive.setVisibility(View.GONE);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(34));
        al.setMarginStart(dp(8));
        ((ViewGroup) chipChannels.getParent()).addView(chipArchive, al);
        chipArchive.setOnClickListener(v -> setFilter(Filter.ARCHIVE));
        updateChips();
    }

    private void setFilter(Filter f) {
        if (filter == f) return;
        filter = f;
        updateChips();
        // М'яка зміна списку: згасання → новий вміст → поява (попередню анімацію гасимо, щоб не "застрягла")
        chatRecyclerView.animate().cancel();
        chatRecyclerView.animate().alpha(0f).translationY(dp(10)).setDuration(120).withEndAction(() -> {
            applyFilter();
            chatRecyclerView.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        }).start();
    }

    private void updateChips() {
        chipAll.setActivated(filter == Filter.ALL);
        chipUnread.setActivated(filter == Filter.UNREAD);
        chipPrivate.setActivated(filter == Filter.PRIVATE);
        chipGroups.setActivated(filter == Filter.GROUPS);
        chipChannels.setActivated(filter == Filter.CHANNELS);
        if (chipArchive != null) chipArchive.setActivated(filter == Filter.ARCHIVE);
        String title = titleFor(filter);
        textScreenTitle.setText(title);
        compactTitle.setText(title);
    }

    private static String titleFor(Filter f) {
        switch (f) {
            case UNREAD: return L.t("Непрочитані");
            case PRIVATE: return L.t("Особисті");
            case GROUPS: return L.t("Групи");
            case CHANNELS: return L.t("Канали");
            case ONLINE: return L.t("Онлайн зараз");
            case ARCHIVE: return L.t("Архів");
            default: return L.t("Усі чати");
        }
    }

    private boolean matches(Chat c) {
        // архівовані — лише в «Архіві»
        if (filter == Filter.ARCHIVE) return c.isArchived();
        if (c.isArchived()) return false;
        switch (filter) {
            case UNREAD: return c.getUnreadCount() > 0;
            case PRIVATE: return "private".equals(c.getType()) || "notes".equals(c.getType());
            case GROUPS: return "group".equals(c.getType());
            case CHANNELS: return "channel".equals(c.getType());
            case ONLINE: return isOnline(c);
            default: return true;
        }
    }

    /**
     * Список чатів лежить у NestedScrollView, тож RecyclerView створює всі рядки одразу.
     * Тому показуємо порціями: спершу перші N, наступні — коли догорнули до низу.
     */
    private int listLimit;
    private boolean listHasMore;

    private int listPage() { return com.linkup.linkupmobile.utils.Perf.isLowEnd(this) ? 25 : 50; }

    private void applyFilter() {
        if (listLimit == 0) listLimit = listPage();
        shownChats.clear();
        int groups = 0, channels = 0, archived = 0, archivedUnread = 0;
        for (Chat c : allChats) {
            if (c.isArchived()) { archived++; if (c.getUnreadCount() > 0) archivedUnread++; }
            if (matches(c)) shownChats.add(c);
            if ("group".equals(c.getType())) groups++;
            if ("channel".equals(c.getType())) channels++;
        }
        listHasMore = shownChats.size() > listLimit;
        if (listHasMore) shownChats.subList(listLimit, shownChats.size()).clear();
        chipUnread.setText(unreadChats.isEmpty() ? L.t("Непрочитані") : L.t("Непрочитані  ") + unreadChats.size());
        chipUnread.setVisibility(!unreadChats.isEmpty() || filter == Filter.UNREAD ? View.VISIBLE : View.GONE);
        chipGroups.setVisibility(groups > 0 || filter == Filter.GROUPS ? View.VISIBLE : View.GONE);
        chipChannels.setVisibility(channels > 0 || filter == Filter.CHANNELS ? View.VISIBLE : View.GONE);
        if (chipArchive != null) {
            chipArchive.setVisibility(archived > 0 || filter == Filter.ARCHIVE ? View.VISIBLE : View.GONE);
            chipArchive.setText(archivedUnread > 0 ? L.t("Архів") + "  " + archivedUnread : L.t("Архів"));
        }

        final List<String> oldKeys = shownKeys, oldSigs = shownSigs;
        final List<String> newKeys = new ArrayList<>(), newSigs = new ArrayList<>();
        for (Chat c : shownChats) {
            newKeys.add(String.valueOf(c.getId()));
            newSigs.add(chatSig(c));
        }
        androidx.recyclerview.widget.DiffUtil.calculateDiff(new androidx.recyclerview.widget.DiffUtil.Callback() {
            @Override public int getOldListSize() { return oldKeys.size(); }
            @Override public int getNewListSize() { return newKeys.size(); }
            @Override public boolean areItemsTheSame(int o, int n) { return oldKeys.get(o).equals(newKeys.get(n)); }
            @Override public boolean areContentsTheSame(int o, int n) { return oldSigs.get(o).equals(newSigs.get(n)); }
        }, false).dispatchUpdatesTo(chatAdapter);
        shownKeys = newKeys;
        shownSigs = newSigs;
        if (shownChats.isEmpty()) {
            switch (filter) {
                case ALL:
                    emptyTitle.setText(L.t("Тут поки тихо"));
                    emptySubtitle.setText(L.t("Натисніть ✎, щоб почати першу розмову"));
                    break;
                case UNREAD:
                    emptyTitle.setText(L.t("Все прочитано"));
                    emptySubtitle.setText(L.t("Нових повідомлень немає"));
                    break;
                case ONLINE:
                    emptyTitle.setText(L.t("Нікого онлайн"));
                    emptySubtitle.setText(L.t("Тут з'являться ті, хто зараз у мережі"));
                    break;
                case ARCHIVE:
                    emptyTitle.setText(L.t("Архів порожній"));
                    emptySubtitle.setText(L.t("Свайпніть чат уліво, щоб сховати його сюди"));
                    break;
                default:
                    emptyTitle.setText(L.t("Нічого немає"));
                    emptySubtitle.setText(L.t("У цьому розділі ще немає чатів"));
            }
            emptyState.setVisibility(View.VISIBLE);
        } else {
            emptyState.setVisibility(View.GONE);
        }
        if (firstLoad && !shownChats.isEmpty()) {
            firstLoad = false;
            cascadeIn(chatRecyclerView);
            cascadeIn(pinnedRecyclerView);
        }
    }

    /** Перша поява рядків: каскадом знизу (перші 12, решта одразу). */
    private void cascadeIn(RecyclerView rv) {
        rv.post(() -> {
            for (int i = 0; i < Math.min(12, rv.getChildCount()); i++) {
                View c = rv.getChildAt(i);
                c.setAlpha(0f);
                c.setTranslationY(dp(20));
                c.animate().alpha(1f).translationY(0f).setStartDelay(i * 40L).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
            }
            // якщо анімацію перервало оновлення списку — гарантовано повертаємо повну видимість
            rv.postDelayed(this::restoreListAlpha, 12 * 40L + 500);
        });
    }

    private void scrollToList() {
        mainScroll.post(() -> mainScroll.smoothScrollTo(0, Math.max(0, listTitleRow.getTop() - dp(64))));
    }

    /** Відкриття зі списку або закріплених: шукаємо рядок, з якого "виросте" чат. */
    private void openChat(Chat chat) {
        openChat(chat, rowView(chat.getId()), getColor(R.color.lu_g_ff));
    }

    /**
     * Рядок чату на екрані — за id (не за об'єктом: після оновлення з кешу/сервера об'єкти Chat нові).
     * null — рядка не видно.
     */
    private View rowView(String chatId) {
        if (chatId == null) return null;
        View v = rowIn(chatRecyclerView, shownChats, chatId);
        return v != null ? v : rowIn(pinnedRecyclerView, pinnedChats, chatId);
    }

    private static View rowIn(RecyclerView rv, List<Chat> list, String chatId) {
        if (rv == null) return null;
        for (int i = 0; i < list.size(); i++) {
            if (!chatId.equals(list.get(i).getId())) continue;
            RecyclerView.ViewHolder vh = rv.findViewHolderForAdapterPosition(i);
            View v = vh != null ? vh.itemView : null;
            return v != null && v.isAttachedToWindow() && v.getWidth() > 0 ? v : null;
        }
        return null;
    }

    /** Для закриття чату: де зараз рядок цього чату (якщо список прокрутили чи він зсунувся). */
    private final com.linkup.linkupmobile.ui.chat.DepthTransition.RowLocator rowLocator = chatId -> {
        View v = rowView(chatId);
        if (v == null) return null;
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return new int[]{loc[0], loc[1], v.getWidth(), v.getHeight()};
    };

    private View lastSharedView;

    /** Страховка від "напівпрозорих" рядків: повертаємо повну видимість усім рядкам і списку. */
    private void restoreListAlpha() {
        if (chatRecyclerView == null) return;
        chatRecyclerView.animate().cancel();
        chatRecyclerView.setAlpha(1f);
        chatRecyclerView.setTranslationY(0f);
        for (RecyclerView rv : new RecyclerView[]{chatRecyclerView, pinnedRecyclerView}) {
            if (rv == null) continue;
            for (int i = 0; i < rv.getChildCount(); i++) {
                View ch = rv.getChildAt(i);
                if (ch.getAnimation() == null && ch.animate() != null) {
                    ch.setAlpha(1f);
                    ch.setTranslationY(0f);
                    ch.setTransitionAlpha(1f);
                    ch.setVisibility(View.VISIBLE);
                }
            }
        }
    }

    /**
     * Перехід у чат. Якщо є view-джерело — Material container transform: рядок/плитка
     * плавно розростається у вікно чату (і згортається назад при виході).
     * Без джерела (пошук) — чат "виринає з глибини", а головний відступає назад.
     */
    private void openChat(Chat chat, View source, int startColor) {
        Intent intent = new Intent(this, ChatActivity.class);
        intent.putExtra("CHAT_ID", chat.getId());
        if (jumpOnOpen != null) { intent.putExtra("JUMP_TO", jumpOnOpen); jumpOnOpen = null; }
        intent.putExtra("CHAT_NAME", "notes".equals(chat.getType()) ? L.t("Мої нотатки") : chat.getName());
        intent.putExtra("CHAT_AVATAR", chat.getAvatarUrl());
        intent.putExtra("CURRENT_USER_ID", currentUser.getId());
        intent.putExtra("CHAT_TYPE", chat.getType() != null ? chat.getType() : "private");
        intent.putExtra("CHAT_SYSTEM", chat.isSystem());
        if (chat.getPartnerId() != null) intent.putExtra("OTHER_USER_ID", chat.getPartnerId());

        // "Глибина": головний відступає вглиб, чат виїжджає карткою, аватар летить у шапку
        View avatarSrc = null;
        if (source != null && source.isAttachedToWindow()) {
            View av = source.findViewById(R.id.chatAvatar);
            if (av != null) avatarSrc = av; // сам аватар (блок навколо нього тепер ширший — під рамку)
            else {
                av = source.findViewById(R.id.quickAvatar);
                if (av != null && av.getParent() instanceof View) avatarSrc = (View) av.getParent();
            }
        }
        com.linkup.linkupmobile.ui.chat.DepthTransition.launch(this, intent, avatarSrc, source);
    }

    // ═════════════ Компактна шапка ═════════════

    // ═════════════ Закріплена шапка ═════════════
    // Аватар, привітання й налаштування лишаються вгорі при прокрутці. Шапка живе у прокрутці (ніяких
    // перенесень розмітки), але щокадру зсувається на scrollY — тож стоїть на місці; під нею — м'яке тло,
    // що проявляється, щойно вміст поїхав під неї. Кнопки "пошук" і "вгору" з колишньої компактної
    // панелі тепер у цій же шапці й зʼявляються, коли доїхали до списку.

    private View stickyHeader, stickySearch, stickyUp;
    private android.graphics.drawable.Drawable stickyBg;
    private int stickyTop = -1;
    private int[] stickyPad;

    private void setupStickyHeader() {
        stickyHeader = findViewById(R.id.headerBlock);
        ViewGroup hb = (ViewGroup) stickyHeader;
        stickySearch = findViewById(R.id.compactSearch);
        stickyUp = findViewById(R.id.compactUp);
        int si = hb.indexOfChild(findViewById(R.id.btnHeaderSettings));
        for (View b : new View[]{stickyUp, stickySearch}) {
            if (b.getParent() instanceof ViewGroup) ((ViewGroup) b.getParent()).removeView(b);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(dp(40), dp(40));
            l.setMarginEnd(dp(8));
            hb.addView(b, si, l);
            b.setVisibility(View.GONE);
            b.setAlpha(0f);
        }
        stickyHeader.setTranslationZ(dp(2));       // над плитками і списком, що їдуть під неї
        stickyHeader.setOutlineProvider(null);      // без тіні
        // матове скло під шапкою (якщо ввімкнене в Оформленні) — інакше м'яка непрозора вуаль
        com.linkup.linkupmobile.utils.Glass.attach(stickyHeader, findViewById(R.id.mainRootLayout),
                new com.linkup.linkupmobile.utils.Glass.Style(getColor(R.color.lu_glass_bar), getColor(R.color.lu_bg_solid))
                        .blur(26).hairline(getColor(R.color.lu_card_edge)),
                on -> updateStickyBg());
        updateStickyBg();
    }

    private void updateStickyBg() {
        if (stickyHeader == null) return;
        int top = Math.max(0, stickyTop);
        com.linkup.linkupmobile.utils.Glass.Handle glass = com.linkup.linkupmobile.utils.Glass.of(stickyHeader);
        boolean frosted = glass != null && glass.on();
        // тло ширше й вище за саму шапку: до країв екрана й під статус-бар; вуаль знизу м'яко тане, скло — з тонкою лінією
        stickyBg = new android.graphics.drawable.InsetDrawable(
                frosted ? glass.drawable() : com.linkup.linkupmobile.utils.SoftEdges.scrim(getColor(R.color.lu_bg_solid)),
                -dp(16), -(top + dp(2)), -dp(20), frosted ? -dp(6) : -dp(18));
        // зі склом статус-бар накриває сама шапка — окрема вуаль під годинником лише б затуляла скло
        View statusScrim = ((ViewGroup) findViewById(android.R.id.content)).findViewWithTag("lu_status_scrim");
        if (statusScrim != null) statusScrim.setVisibility(frosted ? View.GONE : View.VISIBLE);
        stickyBg.setAlpha(0);
        // InsetDrawable з від'ємними відступами інакше стає ще й від'ємним padding'ом шапки
        // (вміст зсувався під статус-бар і вліво) — повертаємо рідні відступи з розмітки
        int pl = stickyHeader.getPaddingLeft(), pt = stickyHeader.getPaddingTop(), pr = stickyHeader.getPaddingRight(), pb = stickyHeader.getPaddingBottom();
        if (stickyPad == null) stickyPad = new int[]{pl, pt, pr, pb};
        stickyHeader.setBackground(stickyBg);
        stickyHeader.setPadding(stickyPad[0], stickyPad[1], stickyPad[2], stickyPad[3]);
        if (mainScroll != null) pinHeader(mainScroll.getScrollY());
    }

    private void pinHeader(int y) {
        if (stickyHeader == null) return;
        stickyHeader.setTranslationY(Math.max(0, y));
        if (stickyBg != null) stickyBg.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, y / (float) dp(28)))));
    }

    private void setupCompactBar() {
        findViewById(R.id.compactSearch).setOnClickListener(v -> openSearch(L.t("Люди"), v));
        findViewById(R.id.compactUp).setOnClickListener(v -> mainScroll.smoothScrollTo(0, 0));
        mainScroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, x, y, ox, oy) -> {
            pinHeader(y);
            // майже внизу — додаємо наступну порцію чатів
            if (listHasMore) {
                View content = v.getChildAt(0);
                if (content != null && y + v.getHeight() >= content.getHeight() - dp(900)) {
                    listHasMore = false;
                    listLimit += listPage();
                    v.post(this::applyFilter);
                }
            }
            boolean show = y > listTitleRow.getTop() - dp(40);
            if (show == compactShown) return;
            compactShown = show;
            // доїхали до списку — у шапці зʼявляються "пошук" і "вгору"
            for (View b : new View[]{stickySearch, stickyUp}) {
                if (b == null) continue;
                b.animate().cancel();
                if (show) {
                    b.setVisibility(View.VISIBLE);
                    b.setScaleX(0.6f);
                    b.setScaleY(0.6f);
                    b.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
                } else {
                    b.animate().alpha(0f).scaleX(0.6f).scaleY(0.6f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST)
                            .setInterpolator(com.linkup.linkupmobile.utils.Motion.ACCEL)
                            .withEndAction(() -> { if (!compactShown) b.setVisibility(View.GONE); }).start();
                }
            }
        });
    }

    // ═════════════ Живе оновлення ═════════════

    private void onLive(String sig, Map<String, Boolean> p) {
        if (isFinishing() || isDestroyed()) return;
        Map<String, Boolean> np = p != null ? p : new HashMap<>();
        if (!np.equals(presence)) {
            presence = np;
            chatAdapter.setPresence(presence);
            updateTiles();
            if (filter == Filter.ONLINE) applyFilter();
        }
        if (sig != null && !sig.equals(lastSig)) {
            boolean firstSig = lastSig == null;
            lastSig = sig;
            if (!firstSig) loadChats(); // список змінився — перезавантажуємо
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumedNow = true;
        if (appliedNight == -1) appliedNight = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        if (!sessionManager.isLoggedIn()) {
            goToLogin();
            return;
        }
        com.linkup.linkupmobile.utils.AppPrefs.applyDoodles(findViewById(R.id.mainRootLayout));
        com.linkup.linkupmobile.utils.Celebrations.onMainResumed(this);   // сніг на Новий рік, конфеті в день народження
        com.linkup.linkupmobile.utils.CrashLog.offer(this);
        com.linkup.linkupmobile.service.NotifCenter.syncIfChanged(this);
        com.linkup.linkupmobile.mesh.MeshKeys.prepare(this); // ключі «Поруч» — поки є інтернет
        com.linkup.linkupmobile.mesh.MeshSync.flush(this);   // зібране без інтернету — на сервер
        watchNetwork(true);
        if (gearOut) { // повернулись із налаштувань — шестерня докручується назад
            gearOut = false;
            View g = findViewById(R.id.btnHeaderSettings);
            if (g != null) g.animate().rotationBy(-120f).setDuration(380).setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
        }
        // не поверх системного запиту дозволу (тоді вікно без фокусу) і не одразу на старті
        getWindow().getDecorView().postDelayed(() -> {
            if (!isFinishing() && hasWindowFocus()) com.linkup.linkupmobile.utils.PushHealth.check(this, false);
        }, 2500);
        loadMyStyle();
        if (!firstLoad) refreshProfile(); // могли змінити профіль у налаштуваннях
        // Після повернення знімаємо ім'я спільного елемента, щоб його не "успадкував" інший рядок
        handler.postDelayed(() -> {
            if (lastSharedView != null) { lastSharedView.setTransitionName(null); lastSharedView = null; }
            restoreListAlpha();
        }, 700);
        // Повернулись із чату — прев'ю одразу з того, що бачили в чаті, а сервер лише підтверджує
        applyReturnPreview();
        if (!allChats.isEmpty()) applyFilter(); // чернетки могли з'явитись чи зникнути
        if (!firstLoad || !allChats.isEmpty()) handler.postDelayed(this::loadChats, 60);
        com.linkup.linkupmobile.data.repository.LiveSync.addListener(live);
        handler.removeCallbacks(syncLoop);
        handler.postDelayed(syncLoop, firstLoad ? 1200 : 0); // на старті спершу — список чатів
        if (onlinePulse != null && onlinePulse.isPaused()) onlinePulse.resume();
        com.linkup.linkupmobile.utils.SignInAlerts.start(this); // «Новий вхід в акаунт» з інших пристроїв
    }

    // ═════════════ Зміна теми ═════════════
    // Головний екран найважчий, і його перестворення раніше стояло на шляху анімації зміни теми.
    // Тепер Android не перестворює його сам (configChanges="uiMode"): якщо зверху налаштування —
    // оновлюємось тихо, коли коло нової теми вже пробігло; якщо головний на екрані — одразу.

    private int appliedNight = -1;
    private boolean resumedNow;

    @Override
    public void onConfigurationChanged(@androidx.annotation.NonNull android.content.res.Configuration cfg) {
        super.onConfigurationChanged(cfg);
        int night = cfg.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        if (night == appliedNight) return;
        appliedNight = night;
        if (resumedNow) recreate();
        else getWindow().getDecorView().postDelayed(() -> { if (!isFinishing() && !isDestroyed()) recreate(); }, 450);
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumedNow = false;
        handler.removeCallbacks(syncLoop);
        com.linkup.linkupmobile.data.repository.LiveSync.removeListener(live);
        if (onlinePulse != null && onlinePulse.isRunning()) onlinePulse.pause();
        watchNetwork(false);
        com.linkup.linkupmobile.utils.SignInAlerts.stop(this);
    }

    // ───────── немає інтернету → підказка «Поруч» ─────────

    private android.net.ConnectivityManager.NetworkCallback netWatch;
    private View offlinePill;
    private final Runnable showOffline = this::showOfflinePill;

    private void watchNetwork(boolean on) {
        android.net.ConnectivityManager cm = getSystemService(android.net.ConnectivityManager.class);
        if (cm == null) return;
        if (!on) {
            if (netWatch != null) try { cm.unregisterNetworkCallback(netWatch); } catch (Exception ignored) { }
            netWatch = null;
            handler.removeCallbacks(showOffline);
            return;
        }
        if (netWatch != null) return;
        netWatch = new android.net.ConnectivityManager.NetworkCallback() {
            @Override public void onCapabilitiesChanged(@androidx.annotation.NonNull android.net.Network n, @androidx.annotation.NonNull android.net.NetworkCapabilities c) { runOnUiThread(MainActivity.this::checkOffline); }
            @Override public void onLost(@androidx.annotation.NonNull android.net.Network n) { runOnUiThread(MainActivity.this::checkOffline); }
            @Override public void onAvailable(@androidx.annotation.NonNull android.net.Network n) { runOnUiThread(MainActivity.this::checkOffline); }
        };
        try { cm.registerDefaultNetworkCallback(netWatch); } catch (Exception e) { netWatch = null; }
        checkOffline();
    }

    private void checkOffline() {
        handler.removeCallbacks(showOffline);
        if (com.linkup.linkupmobile.mesh.MeshSync.online(this)) {
            if (offlinePill != null) offlinePill.animate().alpha(0f).translationY(20 * getResources().getDisplayMetrics().density)
                    .setDuration(200).withEndAction(() -> { if (offlinePill != null) offlinePill.setVisibility(View.GONE); }).start();
        } else {
            handler.postDelayed(showOffline, 4000); // короткі обриви не чіпаємо
        }
    }

    private void showOfflinePill() {
        if (isFinishing() || com.linkup.linkupmobile.mesh.MeshSync.online(this)) return;
        float d = getResources().getDisplayMetrics().density;
        if (offlinePill == null) {
            TextView pill = new TextView(this);
            pill.setText(L.t("Немає інтернету  ·  Відкрити «Поруч»"));
            pill.setTextSize(14);
            pill.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            pill.setTextColor(android.graphics.Color.WHITE);
            pill.setGravity(android.view.Gravity.CENTER);
            pill.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.lu_ic_nearby, 0, 0, 0);
            pill.setCompoundDrawablePadding(Math.round(8 * d));
            if (pill.getCompoundDrawablesRelative()[0] != null) pill.getCompoundDrawablesRelative()[0].setTint(android.graphics.Color.WHITE);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setCornerRadius(24 * d);
            g.setColor(0xF02B2A3A);
            pill.setBackground(g);
            pill.setElevation(10 * d);
            pill.setPadding(Math.round(18 * d), Math.round(11 * d), Math.round(20 * d), Math.round(11 * d));
            pill.setOnClickListener(v -> com.linkup.linkupmobile.ui.nearby.NearbyActivity.open(this));
            android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-2, -2,
                    android.view.Gravity.BOTTOM | android.view.Gravity.CENTER_HORIZONTAL);
            lp.bottomMargin = Math.round(112 * d);
            ((android.view.ViewGroup) getWindow().getDecorView()).addView(pill, lp);
            offlinePill = pill;
        }
        offlinePill.setVisibility(View.VISIBLE);
        offlinePill.setAlpha(0f);
        offlinePill.setTranslationY(20 * d);
        offlinePill.animate().alpha(1f).translationY(0f).setDuration(260).start();
    }

    // ═════════════ Пошук ═════════════

    private void setupSearch() {
        searchOverlay = findViewById(R.id.searchOverlay);
        // зі склом головний екран під пошуком розмивається, а саме тло пошуку напівпрозоре
        if (com.linkup.linkupmobile.utils.Glass.backdropIn(searchOverlay, (ViewGroup) searchOverlay.getParent(), 1f)) {
            searchOverlay.setBackgroundColor((getColor(R.color.lu_bg_solid) & 0x00FFFFFF)
                    | (com.linkup.linkupmobile.utils.LuTheme.isDark(this) ? 0xB8000000 : 0xA8000000));
        }
        inputGlobalSearch = findViewById(R.id.inputGlobalSearch);
        searchProgressBar = findViewById(R.id.searchProgressBar);
        searchEmptyState = findViewById(R.id.searchEmptyState);
        searchSectionTitle = findViewById(R.id.searchSectionTitle);
        View field = findViewById(R.id.searchField);

        RecyclerView rv = findViewById(R.id.searchRecyclerView);
        spotlight = new SpotlightSearch(this, new SpotlightSearch.Host() {
            @Override public void openChat(Chat chat) { closeSearchNow(); MainActivity.this.openChat(chat); }
            @Override public void openPerson(Chat person) { openSearchResult(person); }
            @Override public void openChannel(Chat channel, boolean joined) {
                if (joined) { closeSearchNow(); MainActivity.this.openChat(channel); return; }
                searchProgressBar.setVisibility(View.VISIBLE);
                chatRepository.joinChannel(channel.getId(), new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() {
                        searchProgressBar.setVisibility(View.GONE);
                        closeSearchNow();
                        loadChats();
                        MainActivity.this.openChat(channel);
                    }
                    @Override public void onError(String message) {
                        searchProgressBar.setVisibility(View.GONE);
                        Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
                    }
                });
            }
            @Override public List<Chat> chats() { return allChats; }
            @Override public Map<String, Boolean> presence() { return presence; }
            @Override public String myEmail() { return currentUser != null ? currentUser.getEmail() : null; }
        }, chatRepository, rv, searchProgressBar, findViewById(R.id.searchChipRow));

        inputGlobalSearch.setOnFocusChangeListener((v, f) -> field.setActivated(f));
        inputGlobalSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { spotlight.onQuery(s.toString()); }
        });
        findViewById(R.id.btnCancelSearch).setOnClickListener(v -> closeSearch());
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (searchOverlay.getVisibility() == View.VISIBLE) closeSearch();
                else if (filter != Filter.ALL) setFilter(Filter.ALL);
                else if (mainScroll.getScrollY() > 0) mainScroll.smoothScrollTo(0, 0);
                else finish();
            }
        });
    }

    private SpotlightSearch spotlight;

    private View searchSource;

    // ═════════════ ✎ Створення групи / каналу ═════════════

    private CreateChatFlow createFlow;
    private CreateChatFlow.UriCallback pendingPick;
    private final androidx.activity.result.ActivityResultLauncher<String> pickChatImage = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
                CreateChatFlow.UriCallback cb = pendingPick;
                pendingPick = null;
                if (cb != null && uri != null) cb.on(uri);
            });

    private CreateChatFlow createFlow() {
        if (createFlow == null) createFlow = new CreateChatFlow(this, chatRepository, new CreateChatFlow.Host() {
            @Override public void newChat() { openSearch(L.t("Кому написати?"), findViewById(R.id.tileSearch)); }
            @Override public void pickImage(CreateChatFlow.UriCallback cb) {
                pendingPick = cb;
                pickChatImage.launch("image/*");
            }
            @Override public List<Chat> contacts() { return allChats; }
            @Override public String myEmail() { return currentUser != null ? currentUser.getEmail() : null; }
            @Override public void onCreated(Chat chat) {
                loadChats();
                MainActivity.this.openChat(chat, null, getColor(R.color.lu_g_ff));
            }
        });
        return createFlow;
    }
    private SpotlightSearch.Scope searchScope = SpotlightSearch.Scope.ALL;

    private void openSearch(String title) { openSearch(title, null); }

    /** Відкриття пошуку: плитка/кнопка-джерело "перетікає" в поле (SearchMorph), далі — чипи й результати. */
    private void openSearch(String title, View source) {
        boolean newChat = L.t("Кому написати?").equals(title);
        inputGlobalSearch.setHint(newChat ? L.t("Кому написати? Ім'я, пошта або ~тег") : L.t("Пошук чатів, людей і каналів"));
        searchEmptyState.setVisibility(View.GONE);
        inputGlobalSearch.setText("");
        searchScope = newChat ? SpotlightSearch.Scope.PEOPLE : SpotlightSearch.Scope.ALL;
        searchSource = source;

        View field = findViewById(R.id.searchField);
        View cancel = findViewById(R.id.btnCancelSearch);
        View chips = findViewById(R.id.searchChipsScroll);
        View list = findViewById(R.id.searchRecyclerView);
        searchOverlay.animate().cancel();
        searchOverlay.setVisibility(View.VISIBLE);
        searchOverlay.setTranslationY(0f);
        searchOverlay.setAlpha(0f);
        searchOverlay.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        for (View v : new View[]{field, cancel, chips, list}) { v.animate().cancel(); v.setAlpha(0f); }
        androidx.core.view.OneShotPreDrawListener.add(searchOverlay, () -> {
            if (!SearchMorph.open(this, source, field, findViewById(R.id.searchFieldIcon), this::afterSearchOpened)) {
                field.setScaleX(0.94f);
                field.setScaleY(0.94f);
                field.setTranslationY(-dp(10));
                field.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW)
                        .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
                afterSearchOpened();
            }
        });
    }

    private void afterSearchOpened() {
        View cancel = findViewById(R.id.btnCancelSearch);
        View chips = findViewById(R.id.searchChipsScroll);
        View list = findViewById(R.id.searchRecyclerView);
        cancel.setTranslationX(dp(18));
        cancel.animate().alpha(1f).translationX(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(EASE).start();
        chips.setTranslationY(-dp(8));
        chips.animate().alpha(1f).translationY(0f).setStartDelay(40).setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(EASE).start();
        list.setAlpha(1f);
        spotlight.open(searchScope); // результати з'являються каскадом
        inputGlobalSearch.requestFocus();
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(inputGlobalSearch, InputMethodManager.SHOW_IMPLICIT);
    }

    /** Скасування / "назад": поле згортається назад у плитку. */
    private void closeSearch() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputGlobalSearch.getWindowToken(), 0);
        inputGlobalSearch.clearFocus();
        View field = findViewById(R.id.searchField);
        for (int id : new int[]{R.id.btnCancelSearch, R.id.searchChipsScroll, R.id.searchRecyclerView}) {
            findViewById(id).animate().alpha(0f).setStartDelay(0).setDuration(120).start();
        }
        final View src = searchSource;
        Runnable gone = () -> { searchOverlay.setVisibility(View.GONE); SearchMorph.restore(src); };
        // клавіатура ховається — чекаємо мить, щоб поле стояло на місці, і згортаємо в джерело
        searchOverlay.postDelayed(() -> {
            boolean morph = SearchMorph.close(this, searchSource, field, findViewById(R.id.searchFieldIcon), null);
            searchOverlay.animate().alpha(0f).setStartDelay(morph ? 60 : 0).setDuration(morph ? 300 : 200)
                    .setInterpolator(EASE).withEndAction(gone).start();
        }, 60);
    }

    /** Відкрили результат: пошук зникає одразу (далі — перехід у чат). */
    private void closeSearchNow() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(inputGlobalSearch.getWindowToken(), 0);
        inputGlobalSearch.clearFocus();
        searchOverlay.animate().cancel();
        searchOverlay.setVisibility(View.GONE);
        SearchMorph.restore(searchSource);
    }

    private void performSearch(String query) {
        chatRepository.searchUsersLocally(currentUser.getEmail(), query, new ChatRepository.UsersCallback() {
            @Override
            public void onSuccess(List<User> users) {
                if (!query.equals(inputGlobalSearch.getText().toString().trim())) return; // застарілий запит
                searchProgressBar.setVisibility(View.GONE);
                searchResults.clear();
                for (User u : users) {
                    String full = ((u.getFirstName() != null ? u.getFirstName() : "") + " "
                            + (u.getLastName() != null ? u.getLastName() : "")).trim();
                    Chat c = new Chat(u.getId(), full.isEmpty() ? L.t("Користувач") : full,
                            u.getLinkTag() != null ? "~" + u.getLinkTag() : u.getEmail(), "", u.getAvatarUrl(), false);
                    c.setType("user");
                    searchResults.add(c);
                }
                searchAdapter.notifyDataSetChanged();
                searchEmptyState.setVisibility(searchResults.isEmpty() ? View.VISIBLE : View.GONE);
            }

            @Override
            public void onError(String message) {
                searchProgressBar.setVisibility(View.GONE);
                searchEmptyState.setVisibility(View.VISIBLE);
            }
        });
    }

    /** Результат пошуку — це людина: відкриваємо (або створюємо) особистий чат. */
    private void openSearchResult(Chat person) {
        searchProgressBar.setVisibility(View.VISIBLE);
        chatRepository.findPrivateChat(currentUser.getId(), person.getId(), new ChatRepository.StringCallback() {
            @Override
            public void onResult(String chatId) {
                searchProgressBar.setVisibility(View.GONE);
                Chat chat = new Chat(chatId, person.getName(), null, null, person.getAvatarUrl(), false);
                chat.setType("private");
                chat.setPartnerId(person.getId());
                closeSearchNow();
                openChat(chat);
            }

            @Override
            public void onError(String error) {
                searchProgressBar.setVisibility(View.GONE);
                Toast.makeText(MainActivity.this, L.t("Не вдалося відкрити чат: ") + error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ═════════════ Поява ═════════════

    /** Шапка спускається, плитки "розкладаються" по черзі, список виїжджає знизу. */
    private void playEntrance() {
        View header = findViewById(R.id.headerBlock);
        header.setAlpha(0f);
        header.setTranslationY(-dp(14));
        header.animate().alpha(1f).translationY(0f).setDuration(460).setInterpolator(EASE).start();

        int[] tiles = {R.id.tileUnread, R.id.tileNotes, R.id.tileOnline, R.id.tileSearch};
        for (int i = 0; i < tiles.length; i++) {
            View t = findViewById(tiles[i]);
            t.setAlpha(0f);
            t.setScaleX(0.88f);
            t.setScaleY(0.88f);
            t.setTranslationY(dp(18));
            t.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f)
                    .setStartDelay(90 + i * 70L).setDuration(520)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.POP).start();
        }

        View list = findViewById(R.id.listSheet);
        list.setAlpha(0f);
        list.setTranslationY(dp(60));
        list.animate().alpha(1f).translationY(0f).setStartDelay(380).setDuration(560).setInterpolator(EASE).start();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    // ───────── запрошення за посиланням ─────────

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) handler.postDelayed(this::checkInvites, 450); // буфер обміну читається лише з фокусом
    }

    /** Запрошення після встановлення / реєстрації або скопійоване в буфер. */
    private void checkInvites() {
        if (isFinishing() || isDestroyed() || !hasWindowFocus() || !sessionManager.isLoggedIn()) return;
        String code = com.linkup.linkupmobile.utils.Invites.takePending(this);
        if (code == null) code = com.linkup.linkupmobile.utils.Invites.fromClipboard(this);
        if (code != null) com.linkup.linkupmobile.ui.chat.JoinSheet.show(this, code, this::openJoined);
    }

    private void openJoined(String chatId) {
        pendingOpenChat = chatId;
        if (!openPendingChat(false)) loadChats();
    }

    /** Посилання-запрошення LinkUp (у профілях, прев'ю) відкриваємо тут, а не в Google Play. */
    @Override
    public void startActivity(Intent intent, android.os.Bundle options) {
        String code = intent != null && Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null
                ? com.linkup.linkupmobile.utils.Invites.parse(intent.getData().toString()) : null;
        if (code != null) { com.linkup.linkupmobile.ui.chat.JoinSheet.show(this, code, this::openJoined); return; }
        super.startActivity(intent, options);
    }

    @Override
    protected void onDestroy() {
        if (com.linkup.linkupmobile.ui.chat.DepthTransition.locator == rowLocator)
            com.linkup.linkupmobile.ui.chat.DepthTransition.locator = null;
        handler.removeCallbacksAndMessages(null);
        if (onlinePulse != null) onlinePulse.cancel();
        super.onDestroy();
    }
}
