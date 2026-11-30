package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.Interpolator;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.core.graphics.ColorUtils;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Perf;

import java.util.ArrayList;
import java.util.List;

/**
 * Профіль співрозмовника (як у Telegram): аватарка з чату розростається у велике фото на всю ширину,
 * поверх фото — ім'я і статус; банер — окремою плиткою під фото. Нижче — швидкі дії
 * (написати, дзвінок, відео, без звуку), інформація (про себе, тег, пошта, посилання, з якого часу в LinkUp)
 * і спільні вкладення (медіа / аудіо / файли). Закривається стрілкою, "Назад" або змахом вниз — фото повертається в аватарку.
 * Той самий екран — картка групи чи каналу (showGroup): опис, учасники з ролями, додати / без звуку / покинути.
 */
public final class PartnerProfile {

    public interface Host {
        /** Це співрозмовник цього особистого чату (тоді є дзвінки й "без звуку"). */
        boolean isPartner(String userId);
        boolean isMe(String userId);
        /** Статус із шапки чату ("у мережі", "був(ла) …") для співрозмовника. */
        String presence();
        String chatId();
        void call(boolean video);
        /** Написати в особистий чат (з групи). */
        void message(String userId, String name, String avatar);
        void openPhoto(String url, View from);
        /** Фото цього чату, найновіші першими. */
        List<String> chatPhotos();
        /** Уже завантажені повідомлення чату (для миттєвого показу вкладень). */
        default List<Message> chatMessages() { return new ArrayList<>(); }
        default void playVideo(String url) { }
        default void openFile(String url, String name) { }
        /** "Назад", поки над профілем відкрите фото чи відео: закрити його. true — оброблено. */
        default boolean backOverlay() { return false; }
        /** Додати учасників у групу (exclude — уже в групі); done — після додавання. */
        default void addMembers(List<String> exclude, Runnable done) { }
        /** Вийшли з групи / відписались від каналу. */
        default void leftChat() { }
        /** Обрати фото з галереї (для фото групи). */
        default void pickImage(java.util.function.Consumer<android.net.Uri> cb) { cb.accept(null); }
        /** Групу змінили: нова назва / фото (null — без змін). */
        default void chatUpdated(String name, String avatarUrl) { }
        /** Людину заблоковано / розблоковано. */
        default void blockChanged(String userId, boolean blocked) { }
        /** Ланцюжок цього чату (для плитки «стрік · тотем») або null. */
        default com.linkup.linkupmobile.data.model.Streak streak() { return null; }
        /** Відкрити картку тотема. */
        default void openTotem() { }
    }

    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator SPRING = com.linkup.linkupmobile.utils.Motion.POP;

    private final Activity a;
    private final ImageView small;
    private final String userId, avatarUrl;
    private final String knownName;
    private final Host host;
    private final float d;
    private final int accent;
    private int W, H, topInset, bottomInset;

    private FrameLayout root, photoBox;
    private int heroW, heroH;                       // розмір картки-фото
    private final float[] clip = new float[4];      // видима частина картки під час польоту аватарки
    private final List<View> cells = new ArrayList<>(); // плитки — для каскаду появи
    private boolean cascaded;                       // каскад — лише при першій побудові
    private View tagCell;                           // плитка, яку підсвітити після копіювання
    private LinearLayout below;
    private View bg, back, rest, nameBlock, dashesBox;
    private ScrollView scroll;
    private ImageView photo;
    private TextView nameView, statusView;
    private LinearLayout infoBox, actions;
    private final List<Object> pages = new ArrayList<>(); // String url або Bitmap
    private int page;
    private float radius;
    private boolean closing, muted;
    private OnBackPressedCallback backCb;
    private JsonObject user;

    // Картка групи / каналу
    private final boolean group;
    private final String chatType;
    private JsonObject chat;
    private String myRole = "member";
    private JsonArray members;
    private int membersCount = -1;
    private boolean leaveArmed, allMembers;
    private Boolean blockedByMe; // null — ще не відомо
    private androidx.core.view.WindowInsetsControllerCompat barCtl;
    private boolean lightBarsBefore = true;
    private final ChatRepository repo = new ChatRepository();

    public static void show(Activity a, ImageView smallAvatar, String userId, String avatarUrl, String knownName, Host host) {
        new PartnerProfile(a, smallAvatar, userId, avatarUrl, knownName, host, null).open();
    }

    /** Картка групи чи каналу (тап по шапці чату). type — group | channel. */
    public static void showGroup(Activity a, ImageView smallAvatar, String chatId, String type, String name, String avatarUrl, Host host) {
        new PartnerProfile(a, smallAvatar, chatId, avatarUrl, name, host, type != null ? type : "group").open();
    }

    private PartnerProfile(Activity a, ImageView small, String userId, String avatarUrl, String knownName, Host host, String groupType) {
        this.group = groupType != null;
        this.chatType = groupType;
        this.a = a;
        this.small = small;
        this.userId = userId;
        this.avatarUrl = avatarUrl;
        this.knownName = knownName;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    // ═════════════ Побудова ═════════════

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        W = decor.getWidth();
        H = decor.getHeight();
        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        topInset = com.linkup.linkupmobile.utils.SafeArea.of(wi).top;
        bottomInset = com.linkup.linkupmobile.utils.SafeArea.of(wi).bottom;
        heroW = W - dp(24);
        heroH = Math.round(heroW * 0.86f);

        root = new DragRoot(a);
        root.setTag(FloatingPlayer.OVERLAY_TAG); // у чаті плаваючий плеєр зʼявляється поверх профілю
        root.setClickable(true);
        bg = new View(a);
        bg.setBackgroundColor(a.getColor(R.color.lu_bg_solid));
        bg.setAlpha(0f);
        root.addView(bg, new FrameLayout.LayoutParams(-1, -1));

        scroll = new ScrollView(a);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        LinearLayout content = new LinearLayout(a);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        content.setPadding(dp(12), topInset + dp(8), dp(12), dp(24) + bottomInset);
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));
        root.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        content.addView(buildPhoto(), new LinearLayout.LayoutParams(heroW, heroH));
        below = new LinearLayout(a);
        below.setOrientation(LinearLayout.VERTICAL);
        below.setClipChildren(false);
        content.addView(below, new LinearLayout.LayoutParams(-1, -2));
        rest = below;
        below.setAlpha(0f);
        actions = new LinearLayout(a); // бенто-сітка дій
        actions.setOrientation(LinearLayout.VERTICAL);
        actions.setClipChildren(false);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = dp(8);
        below.addView(actions, al);
        infoBox = new LinearLayout(a);
        infoBox.setOrientation(LinearLayout.VERTICAL);
        below.addView(infoBox, new LinearLayout.LayoutParams(-1, -2));

        buildActions();
        bindInfo();

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        androidx.core.view.OneShotPreDrawListener.add(root, this::cascade);
        barCtl = null; // фото тепер картка з відступом — системні значки лишаються як є
        if (a instanceof ComponentActivity) {
            backCb = new OnBackPressedCallback(true) {
                @Override public void handleOnBackPressed() { if (!host.backOverlay()) close(); }
            };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(backCb);
        }
        load();
        animateIn();
        // Спільні вкладення — важка частина (сітка мініатюр): будуємо вже після першого руху, щоб відкриття не смикалось
        if (host.chatId() != null) root.postDelayed(() -> {
            if (root == null || closing) return;
            String only = group || host.isPartner(userId) ? null : userId;
            View sm = SharedMedia.build(a, host.chatId(), only, host.chatMessages(), W - dp(24), new SharedMedia.Opener() {
                @Override public void photo(String url, View from) { host.openPhoto(url, from); }
                @Override public void video(String url) { host.playVideo(url); }
                @Override public void file(String url, String name) { host.openFile(url, name); }
            });
            sm.setAlpha(0f);
            sm.setTranslationY(dp(12));
            below.addView(sm, cardLp());
            sm.animate().alpha(1f).translationY(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
        }, com.linkup.linkupmobile.utils.Motion.SLOW + 40);
    }

    private View buildPhoto() {
        photoBox = new FrameLayout(a);
        photoBox.setBackgroundColor(a.getColor(R.color.lu_tile_lilac));
        clip[0] = 0; clip[1] = 0; clip[2] = heroW; clip[3] = heroH;
        radius = dp(28);
        photoBox.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(Math.round(clip[0]), Math.round(clip[1]), Math.round(clip[2]), Math.round(clip[3]), radius);
            }
        });
        photoBox.setClipToOutline(true);

        photo = new ImageView(a);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photoBox.addView(photo, new FrameLayout.LayoutParams(-1, -1));
        if (avatarUrl != null && !avatarUrl.isEmpty()) pages.add(avatarUrl);
        else pages.add(letterAvatar(knownName));
        showPage(0, false);

        View shade = new View(a);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x00000000, 0x8C000000}));
        photoBox.addView(shade, new FrameLayout.LayoutParams(-1, Math.round(heroH * 0.45f), Gravity.BOTTOM));
        View topShade = new View(a);
        topShade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x40000000, 0x00000000}));
        photoBox.addView(topShade, new FrameLayout.LayoutParams(-1, dp(72), Gravity.TOP));

        // Смужки сторінок (як у Telegram), якщо фото кілька
        LinearLayout dashes = new LinearLayout(a);
        dashes.setPadding(dp(60), 0, dp(16), 0);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(-1, dp(3), Gravity.TOP);
        dl.topMargin = dp(14);
        photoBox.addView(dashes, dl);
        dashesBox = dashes;

        LinearLayout nb = new LinearLayout(a);
        nb.setOrientation(LinearLayout.VERTICAL);
        nb.setPadding(dp(18), 0, dp(18), dp(16));
        nameView = new TextView(a);
        nameView.setTextSize(25);
        nameView.setTextColor(Color.WHITE);
        nameView.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        nameView.setMaxLines(2);
        nameView.setEllipsize(TextUtils.TruncateAt.END);
        nameView.setShadowLayer(dp(6), 0, dp(1), 0x40000000);
        nameView.setText(knownName != null ? knownName : L.t("Завантаження…"));
        nb.addView(nameView);
        statusView = new TextView(a);
        statusView.setTextSize(14);
        statusView.setTextColor(0xE6FFFFFF);
        statusView.setShadowLayer(dp(4), 0, dp(1), 0x40000000);
        String pr = group ? groupStatus() : host.isPartner(userId) ? host.presence() : null;
        statusView.setText(pr != null ? pr : "");
        statusView.setVisibility(pr == null || pr.isEmpty() ? View.GONE : View.VISIBLE);
        nb.addView(statusView);
        photoBox.addView(nb, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        nameBlock = nb;

        // Стрілка назад — у куті картки
        ImageView b = new ImageView(a);
        b.setImageResource(R.drawable.lu_ic_back);
        b.setColorFilter(Color.WHITE);
        b.setPadding(dp(9), dp(9), dp(9), dp(9));
        GradientDrawable bb = new GradientDrawable();
        bb.setShape(GradientDrawable.OVAL);
        bb.setColor(0x47000000);
        b.setBackground(bb);
        b.setContentDescription(L.t("Назад"));
        b.setOnClickListener(v -> close());
        FrameLayout.LayoutParams bl = new FrameLayout.LayoutParams(dp(38), dp(38));
        bl.leftMargin = dp(10);
        bl.topMargin = dp(10);
        photoBox.addView(b, bl);
        back = b;

        // тап по лівому / правому краю — попереднє / наступне фото
        final float[] tx = {0f};
        photoBox.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) tx[0] = e.getX();
            return false;
        });
        photoBox.setOnClickListener(v -> {
            if (pages.size() < 2) return;
            if (tx[0] > heroW * 0.6f) showPage((page + 1) % pages.size(), true);
            else if (tx[0] < heroW * 0.4f) showPage((page - 1 + pages.size()) % pages.size(), true);
        });
        return photoBox;
    }

    private void showPage(int i, boolean animate) {
        page = i;
        Object p = pages.get(i);
        if (p instanceof Bitmap) {
            Glide.with(a).clear(photo);
            photo.setImageBitmap((Bitmap) p);
        } else if (i == 0) {
            Glide.with(a).load(com.linkup.linkupmobile.utils.Img.avatarLarge((String) p))
                    .thumbnail(Glide.with(a).load(com.linkup.linkupmobile.utils.Img.avatar((String) p)).centerCrop())
                    .centerCrop().dontAnimate().into(photo);
        } else {
            Glide.with(a).load((String) p).centerCrop().into(photo);
        }
        if (animate) {
            photo.setAlpha(0.4f);
            photo.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
        }
        paintDashes();
    }

    private void paintDashes() {
        if (dashesBox == null) return;
        LinearLayout box = (LinearLayout) dashesBox;
        box.removeAllViews();
        if (pages.size() < 2) return;
        for (int i = 0; i < pages.size(); i++) {
            View dsh = new View(a);
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(2));
            g.setColor(i == page ? Color.WHITE : 0x66FFFFFF);
            dsh.setBackground(g);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            lp.setMargins(dp(2), 0, dp(2), 0);
            box.addView(dsh, lp);
        }
    }

    // ═════════════ Дії ═════════════

    private void buildActions() {
        actions.removeAllViews();
        cells.clear();
        tagCell = null;
        if (group) { buildGroupActions(); finishBento(); return; }
        if (host.isMe(userId)) { actions.setVisibility(View.GONE); return; }
        actions.setVisibility(View.VISIBLE);
        boolean partner = host.isPartner(userId);
        boolean canCall = user == null || !user.has("can_call") || EdgeClient.bool(user, "can_call");
        boolean blocked = Boolean.TRUE.equals(blockedByMe);
        boolean bot = com.linkup.linkupmobile.data.repository.Bots.isBot(userId);

        // Велика плитка — головна дія
        View big;
        if (partner && canCall && !blocked && !bot) {
            big = bigCell(R.drawable.lu_ic_phone, L.t("Дзвінок"), L.t("голосовий"), T_MINT, () -> host.call(false),
                    R.drawable.lu_ic_videocam, L.t("Відео"), () -> host.call(true));
        } else {
            big = bigCell(R.drawable.lu_ic_chat_bubble, L.t("Написати"), partner ? L.t("до чату") : L.t("особисто"), T_LILAC, () -> {
                if (partner) close();
                else host.message(userId, nameView.getText().toString().replace("￼", "").trim(), avatarUrl);
            }, 0, null, null);
        }

        // Праворуч — стрік із тотемом і тег (або дата в LinkUp)
        List<View> side = new ArrayList<>();
        com.linkup.linkupmobile.data.model.Streak st = partner && !bot ? host.streak() : null;
        if (st != null && st.any()) side.add(streakCell(st));
        String tag = user != null ? EdgeClient.str(user, "link_tag") : null;
        if (tag != null && !tag.isEmpty()) {
            View tc = cell(0, "~" + tag, L.t("тег · скопіювати"), T_SKY, () -> {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LinkUp", "~" + tag));
                Toast.makeText(a, L.t("Тег скопійовано"), Toast.LENGTH_SHORT).show();
            });
            tagCell = tc;
            side.add(tc);
        }
        String since = since(user != null ? EdgeClient.str(user, "created_at") : null);
        if (side.size() < 2 && since != null) side.add(cell(0, since, L.t("у LinkUp з"), T_PEACH, null));
        if (side.size() < 2 && user == null) side.add(cell(0, "…", L.t("Завантаження…"), T_PEACH, null));

        List<View> small = new ArrayList<>();
        if (partner) small.add(cell(muted ? R.drawable.lu_ic_volume_up : R.drawable.lu_ic_volume_mute,
                muted ? L.t("Зі звуком") : L.t("Без звуку"), L.t("сповіщення"), T_NEUTRAL, this::toggleMute));
        if (partner && !(canCall && !blocked)) {
            // дзвінки недоступні — велика плитка "Написати", а тут нічого зайвого
        } else if (!partner) {
            // з групи: окремої плитки дзвінка немає
        }
        if (blockedByMe != null) {
            if (blockedByMe) small.add(cell(R.drawable.lu_ic_block, L.t("Розблокувати"), L.t("знову писатиме вам"), T_NEUTRAL, this::toggleBlock));
            else small.add(cell(R.drawable.lu_ic_block, blockArmed ? L.t("Точно?") : L.t("Заблокувати"),
                    blockArmed ? L.t("натисніть ще раз") : L.t("без повідомлень і дзвінків"), T_DANGER, this::toggleBlock));
        }
        if (partner && host.chatId() != null && !bot)
            small.add(cell(R.drawable.lu_ic_delete, "chat".equals(armed) ? L.t("Точно?") : L.t("Видалити чат"),
                    "chat".equals(armed) ? L.t("натисніть ще раз") : L.t("для вас обох"), T_DANGER, () -> armed("chat", this::deleteChat)));
        if (EdgeClient.isAdmin() && !bot)
            small.add(cell(R.drawable.lu_ic_person, L.t("Видалити акаунт"), L.t("адміністратор"), T_DANGER, this::adminDeleteAccount));
        layoutBento(big, side, small);
        finishBento();
    }

    private boolean blockArmed;
    private String armed; // яка небезпечна плитка чекає другого натискання

    /** Небезпечна дія — з другого натискання (3 с на підтвердження). */
    private void armed(String key, Runnable go) {
        if (!key.equals(armed)) {
            armed = key;
            buildActions();
            actions.postDelayed(() -> { if (key.equals(armed) && root != null) { armed = null; buildActions(); } }, 3000);
            return;
        }
        armed = null;
        go.run();
    }

    /** Видалити чат (особистий — для обох) або групу / канал. */
    private void deleteChat() {
        String id = group ? userId : host.chatId();
        if (id == null) return;
        repo.deleteChat(id, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(a, group ? (channel() ? L.t("Канал видалено") : L.t("Групу видалено")) : L.t("Чат видалено"), Toast.LENGTH_SHORT).show();
                close();
                host.leftChat();
            }
            @Override public void onError(String message) {
                Toast.makeText(a, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
                if (root != null) buildActions();
            }
        });
    }

    /** Адміністратор: видалити чужий акаунт (з підтвердженням). */
    private void adminDeleteAccount() {
        String name = nameView.getText().toString().replace("\uFFFC", "").trim();
        com.linkup.linkupmobile.utils.Glass.dialog(new com.google.android.material.dialog.MaterialAlertDialogBuilder(a)
                .setTitle(L.t("Видалити акаунт?"))
                .setMessage((name.isEmpty() ? "" : "«" + name + "» — ") + L.t("особисті чати, повідомлення й профіль зникнуть назавжди. Групи, де людина власник, перейдуть іншим учасникам."))
                .setNegativeButton(L.t("Скасувати"), null)
                .setPositiveButton(L.t("Видалити"), (dlg, w) -> repo.deleteAccount(userId, null, new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() {
                        Toast.makeText(a, L.t("Акаунт видалено"), Toast.LENGTH_SHORT).show();
                        boolean wasPartner = host.isPartner(userId);
                        close();
                        if (wasPartner) host.leftChat();
                    }
                    @Override public void onError(String message) {
                        Toast.makeText(a, message != null && message.contains("another admin") ? L.t("Іншого адміністратора видалити не можна")
                                : L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
                    }
                })).create()).show();
    }

    /** Заблокувати (з підтвердженням другим натисканням) / розблокувати. */
    private void toggleBlock() {
        if (blockedByMe == null) return;
        boolean to = !blockedByMe;
        if (to && !blockArmed) {
            blockArmed = true;
            buildActions(); // плитка сама просить підтвердження
            actions.postDelayed(() -> { if (blockArmed && root != null) { blockArmed = false; buildActions(); } }, 3000);
            return;
        }
        blockArmed = false;
        blockedByMe = to;
        buildActions();
        ChatRepository.ActionCallback cb = new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(a, to ? L.t("Користувача заблоковано") : L.t("Користувача розблоковано"), Toast.LENGTH_SHORT).show();
                host.blockChanged(userId, to);
            }
            @Override public void onError(String message) {
                blockedByMe = !to;
                if (root != null) buildActions();
                Toast.makeText(a, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
            }
        };
        if (to) repo.blockUser(userId, cb); else repo.unblockUser(userId, cb);
    }

    // ── Бенто-плитки ──
    private static final int T_LILAC = 0, T_MINT = 1, T_SKY = 2, T_PEACH = 3, T_NEUTRAL = 4, T_DANGER = 5;
    private static final float SMALL_H = 74, GAP = 8;

    private int[] tone(int t) {
        switch (t) {
            case T_MINT: return new int[]{a.getColor(R.color.lu_tile_mint), a.getColor(R.color.lu_tile_mint_ink), a.getColor(R.color.lu_tile_mint_sub)};
            case T_SKY: return new int[]{a.getColor(R.color.lu_tile_sky), a.getColor(R.color.lu_tile_sky_ink), a.getColor(R.color.lu_tile_sky_sub)};
            case T_PEACH: return new int[]{a.getColor(R.color.lu_tile_peach), a.getColor(R.color.lu_tile_peach_ink), a.getColor(R.color.lu_tile_peach_sub)};
            case T_NEUTRAL: return new int[]{a.getColor(R.color.lu_card), a.getColor(R.color.lu_text_primary), a.getColor(R.color.lu_text_secondary)};
            case T_DANGER: {
                int r = 0xFFE5484D;
                return new int[]{ColorUtils.setAlphaComponent(r, 0x24), r, ColorUtils.setAlphaComponent(r, 0xCC)};
            }
            default: return new int[]{a.getColor(R.color.lu_tile_lilac), a.getColor(R.color.lu_tile_lilac_ink), a.getColor(R.color.lu_tile_lilac_sub)};
        }
    }

    private GradientDrawable cellBg(int bgc, boolean edge) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(22));
        g.setColor(bgc);
        if (edge) g.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        return g;
    }

    /** Мала плитка: іконка (необовʼязково), заголовок, підпис. */
    private View cell(int icon, String title, String sub, int t, Runnable run) {
        int[] c = tone(t);
        LinearLayout v = new LinearLayout(a);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.BOTTOM);
        v.setPadding(dp(14), dp(12), dp(12), dp(12));
        v.setBackground(cellBg(c[0], t == T_NEUTRAL));
        if (icon != 0) {
            ImageView ic = new ImageView(a);
            ic.setImageResource(icon);
            ic.setColorFilter(c[1]);
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(dp(20), dp(20));
            il.bottomMargin = dp(4);
            v.addView(ic, il);
        }
        TextView tv = new TextView(a);
        tv.setText(title);
        tv.setTextSize(15f);
        tv.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        tv.setTextColor(c[1]);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        v.addView(tv);
        if (sub != null) {
            TextView sv = new TextView(a);
            sv.setText(sub);
            sv.setTextSize(12f);
            sv.setTextColor(c[2]);
            sv.setSingleLine(true);
            sv.setEllipsize(TextUtils.TruncateAt.END);
            v.addView(sv);
        }
        press(v, run);
        return v;
    }

    /** Велика плитка (на дві висоти): головна дія + маленька кругла дія в куті. */
    private View bigCell(int icon, String title, String sub, int t, Runnable run, int extraIcon, String extraLabel, Runnable extra) {
        int[] c = tone(t);
        FrameLayout f = new FrameLayout(a);
        f.setBackground(cellBg(c[0], false));
        ImageView ic = new ImageView(a);
        ic.setImageResource(icon);
        ic.setColorFilter(c[1]);
        FrameLayout.LayoutParams il = new FrameLayout.LayoutParams(dp(26), dp(26), Gravity.TOP | Gravity.START);
        il.setMargins(dp(16), dp(16), 0, 0);
        f.addView(ic, il);
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(16), 0, dp(12), dp(14));
        TextView tv = new TextView(a);
        tv.setText(title);
        tv.setTextSize(18f);
        tv.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        tv.setTextColor(c[1]);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(tv);
        TextView sv = new TextView(a);
        sv.setText(sub);
        sv.setTextSize(12.5f);
        sv.setTextColor(c[2]);
        sv.setSingleLine(true);
        tx.addView(sv);
        f.addView(tx, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        if (extra != null) {
            ImageView x = new ImageView(a);
            x.setImageResource(extraIcon);
            x.setColorFilter(c[1]);
            x.setPadding(dp(10), dp(10), dp(10), dp(10));
            GradientDrawable xb = new GradientDrawable();
            xb.setShape(GradientDrawable.OVAL);
            xb.setColor(a.getColor(R.color.lu_tile_icon_bg));
            x.setBackground(xb);
            x.setContentDescription(extraLabel);
            FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.TOP | Gravity.END);
            xl.setMargins(0, dp(10), dp(10), 0);
            f.addView(x, xl);
            press(x, extra);
        }
        press(f, run);
        return f;
    }

    /** Плитка ланцюжка: живий тотем + кількість днів. */
    private View streakCell(com.linkup.linkupmobile.data.model.Streak st) {
        int[] c = tone(T_PEACH);
        LinearLayout v = new LinearLayout(a);
        v.setGravity(Gravity.CENTER_VERTICAL);
        v.setPadding(dp(10), dp(8), dp(12), dp(8));
        v.setBackground(cellBg(c[0], false));
        com.linkup.linkupmobile.ui.custom.TotemView tv = new com.linkup.linkupmobile.ui.custom.TotemView(a);
        tv.set(st, !Perf.isLowEnd(a));
        v.addView(tv, new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        tx.setPadding(dp(8), 0, 0, 0);
        TextView n = new TextView(a);
        n.setText(st.visible() ? daysText(st.streak) : st.hatched() ? (st.totemName != null && !st.totemName.isEmpty() ? st.totemName : L.t("Тотем")) : L.t("Яйце"));
        n.setTextSize(15f);
        n.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        n.setTextColor(c[1]);
        n.setSingleLine(true);
        n.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(n);
        TextView sv = new TextView(a);
        sv.setText(L.t("стрік · тотем"));
        sv.setTextSize(12f);
        sv.setTextColor(c[2]);
        sv.setSingleLine(true);
        tx.addView(sv);
        v.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        press(v, host::openTotem);
        return v;
    }

    private static String daysText(int n) {
        int m10 = n % 10, m100 = n % 100;
        String w = m10 == 1 && m100 != 11 ? L.t("день") : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? L.t("дні") : L.t("днів");
        return n + " " + w;
    }

    /** Натискання: коротке стискання (без пружини), дія — одразу. */
    private void press(View v, Runnable run) {
        if (run == null) return;
        v.setOnTouchListener((vv, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    vv.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).setInterpolator(com.linkup.linkupmobile.utils.Motion.EASE).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    vv.animate().scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).setInterpolator(com.linkup.linkupmobile.utils.Motion.EASE).start();
                    break;
            }
            return false;
        });
        v.setOnClickListener(x -> run.run());
    }

    /** Ряд 1: велика плитка ліворуч + стовпчик із двох праворуч. Далі — пари малих. */
    private void layoutBento(View big, List<View> side, List<View> small) {
        int sh = dp(SMALL_H), gap = dp(GAP);
        LinearLayout r1 = new LinearLayout(a);
        r1.setClipChildren(false);
        int h1 = side.size() >= 2 ? sh * 2 + gap : Math.round(sh * 1.5f);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(0, h1, 1f);
        r1.addView(big, bl);
        cells.add(big);
        if (!side.isEmpty()) {
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setClipChildren(false);
            for (int i = 0; i < side.size(); i++) {
                LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-1, 0, 1f);
                if (i > 0) cl.topMargin = gap;
                col.addView(side.get(i), cl);
                cells.add(side.get(i));
            }
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(0, h1, 1f);
            sl.setMarginStart(gap);
            r1.addView(col, sl);
        }
        actions.addView(r1, new LinearLayout.LayoutParams(-1, -2));
        for (int i = 0; i < small.size(); i += 2) {
            LinearLayout r = new LinearLayout(a);
            r.setClipChildren(false);
            for (int k = i; k < Math.min(i + 2, small.size()); k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, sh, 1f);
                if (k > i) lp.setMarginStart(gap);
                r.addView(small.get(k), lp);
                cells.add(small.get(k));
            }
            LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, -2);
            rl.topMargin = gap;
            actions.addView(r, rl);
        }
    }

    // Каскад появи. Плитки можуть перебудуватись посеред анімації (дані профілю, блокування приходять
    // асинхронно) — тоді нові плитки одразу підхоплюють поточну фазу, а не вистрибують повністю видимими.
    private float cascadeT = -1f;     // -1 — ще не почався, 0..1 — іде, 2 — завершився
    private static final float RISE = 44f;

    /** Плитки перебудували: до каскаду — сховати, під час — поставити в поточну фазу, після — як є. */
    private void finishBento() {
        if (cascadeT < 0f) { for (View c : cells) c.setAlpha(0f); return; }
        if (cascadeT <= 1f) applyCascade(cascadeT);
    }

    private void applyCascade(float t) {
        android.view.animation.Interpolator ease = com.linkup.linkupmobile.utils.Motion.DECEL;
        List<View> seq = new ArrayList<>(cells);
        if (infoBox != null) seq.add(infoBox);
        float rise = dp(RISE);
        for (int i = 0; i < seq.size(); i++) {
            View c = seq.get(i);
            float g = t >= 1f ? 1f : ease.getInterpolation(Math.max(0f, Math.min(1f, (t - 0.10f - i * 0.06f) / 0.62f)));
            c.setPivotY(0f);
            c.setPivotX(c.getWidth() / 2f);
            c.setAlpha(Math.min(1f, g * 1.4f));
            c.setTranslationY(-rise * (1f - g));
            float sc = 0.94f + 0.06f * g;
            c.setScaleX(sc);
            c.setScaleY(sc);
        }
    }

    /**
     * Перший кадр: плитки "виїжджають" з-під фото, поки воно розростається — кожна трохи пізніше
     * за попередню. Один спільний таймер, тож рух злагоджений.
     */
    private void cascade() {
        if (cascadeT >= 0f || root == null || closing) return;
        cascadeT = 0f;
        applyCascade(0f);
        below.setAlpha(1f);
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(Perf.isLowEnd(a) ? 460 : 540);
        va.setInterpolator(new LinearInterpolator());
        va.addUpdateListener(an -> {
            if (closing) { an.cancel(); return; }
            cascadeT = (float) an.getAnimatedValue();
            applyCascade(cascadeT);
        });
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (closing) return;
                applyCascade(1f);
                cascadeT = 2f;
            }
        });
        va.start();
    }



    private void toggleMute() {
        String chat = host.chatId();
        if (chat == null) return;
        boolean m = !muted;
        muted = m;
        buildActions();
        new ChatRepository().setMute(chat, m, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(a, m ? L.t("Сповіщення вимкнено") : L.t("Сповіщення увімкнено"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onError(String message) {
                muted = !m;
                if (root != null) buildActions();
                Toast.makeText(a, L.t("Не вдалося змінити сповіщення"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ═════════════ Інформація ═════════════

    private void bindInfo() {
        infoBox.removeAllViews();
        if (group) { bindGroupInfo(); return; }
        int[] pal = ProfileDecor.palette(user != null ? ProfileStyle.from(user.get("profile_style")) : null,
                user != null ? EdgeClient.str(user, "aura_color") : null);
        LinearLayout card = card();
        String about = user != null ? EdgeClient.str(user, "aboutMe") : null;
        if (about != null && !about.trim().isEmpty()) row(card, L.t("Про себе"), about.trim(), 0, null);
        String tag = user != null ? EdgeClient.str(user, "link_tag") : null;
        if (tag != null && !tag.isEmpty() && tagCell == null) row(card, L.t("Тег"), "~" + tag, pal[0], () -> {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LinkUp", "~" + tag));
            Toast.makeText(a, L.t("Тег скопійовано"), Toast.LENGTH_SHORT).show();
        });
        String email = user != null ? EdgeClient.str(user, "email") : null;
        if (email != null && !email.isEmpty()) row(card, L.t("Пошта"), email, 0, null);
        ProfileStyle st = user != null ? ProfileStyle.from(user.get("profile_style")) : null;
        if (st != null) for (ProfileStyle.Link l : st.links) row(card, l.title, l.url, pal[0], () -> {
            com.linkup.linkupmobile.utils.SafeLinks.open(a, l.url);
        });
        String since = since(user != null ? EdgeClient.str(user, "created_at") : null);
        if (since != null) row(card, L.t("У LinkUp з"), since, 0, null);
        if (card.getChildCount() == 0) {
            if (user == null) row(card, L.t("Завантаження…"), "", 0, null);
            else row(card, L.t("Про себе"), L.t("Немає інформації"), 0, null);
        }
        infoBox.addView(card, cardLp());

    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(10), dp(10), dp(10), dp(10));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(22));
        g.setColor(a.getColor(R.color.lu_card));
        g.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
        c.setBackground(g);
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(GAP);
        return lp;
    }

    private void row(LinearLayout card, String label, String value, int valueColor, Runnable click) {
        LinearLayout r = new LinearLayout(a);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(6), dp(6), dp(6), dp(6));
        if (value != null && !value.isEmpty()) {
            TextView v = new TextView(a);
            v.setText(value);
            v.setTextSize(15.5f);
            v.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
            v.setMaxLines(value.length() > 160 ? 8 : 20);
            v.setEllipsize(TextUtils.TruncateAt.END);
            v.setTextColor(valueColor != 0 ? valueColor : a.getColor(R.color.lu_text_primary));
            if (click != null) v.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
            r.addView(v);
        }
        TextView l = new TextView(a);
        l.setText(label);
        l.setTextSize(12.5f);
        l.setSingleLine(true);
        l.setEllipsize(TextUtils.TruncateAt.END);
        l.setTextColor(a.getColor(R.color.lu_text_secondary));
        l.setPadding(0, dp(2), 0, 0);
        r.addView(l);
        if (click != null) {
            r.setBackground(pressBg());
            r.setOnClickListener(v -> click.run());
        }
        if (card.getChildCount() > 0) {
            View div = new View(a);
            div.setBackgroundColor(a.getColor(R.color.lu_k_0a));
            LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.7f)));
            dl.setMargins(dp(6), dp(2), dp(6), dp(2));
            card.addView(div, dl);
        }
        card.addView(r, new LinearLayout.LayoutParams(-1, -2));
    }

    private android.graphics.drawable.Drawable pressBg() {
        GradientDrawable press = new GradientDrawable();
        press.setCornerRadius(dp(16));
        press.setColor(a.getColor(R.color.lu_bg_solid));
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_pressed}, press);
        return sl;
    }

    private static String since(String iso) {
        if (iso == null || iso.isEmpty()) return null;
        try {
            java.time.OffsetDateTime t = java.time.OffsetDateTime.parse(iso);
            return t.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", L.locale()));
        } catch (Exception e) {
            return null;
        }
    }

    // ═════════════ Дані ═════════════

    private void load() {
        if (userId == null) return;
        if (group) { loadGroup(); return; }
        markBot();
        if (!com.linkup.linkupmobile.data.repository.Bots.isKnown(userId) && !host.isMe(userId)) {
            com.linkup.linkupmobile.data.repository.Bots.lookup(java.util.Collections.singletonList(userId), false, () -> {
                if (root == null || closing || !com.linkup.linkupmobile.data.repository.Bots.isBot(userId)) return;
                markBot();
                buildActions();
            });
        }
        SettingsRepository.cachedProfile("get", r -> {
            JsonObject u = EdgeClient.obj(r, "user");
            if (u == null || root == null || closing) return;
            user = u;
            String first = EdgeClient.str(u, "firstName"), last = EdgeClient.str(u, "lastName");
            String full = ((first != null ? first : "") + " " + (last != null ? last : "")).trim();
            ProfileStyle st = ProfileStyle.from(u.get("profile_style"));
            ProfileDecor.decorateName(nameView, full.isEmpty() ? L.t("Користувач") : full, st, false,
                    com.linkup.linkupmobile.utils.LuFont.extrabold(), Color.WHITE);
            markBot();
            if (!host.isPartner(userId)) {
                boolean on = EdgeClient.bool(u, "is_online");
                statusView.setText(on ? L.t("у мережі") : "");
                statusView.setVisibility(on ? View.VISIBLE : View.GONE);
            }
            int[] pal = ProfileDecor.palette(st, EdgeClient.str(u, "aura_color"));
            showBanner(EdgeClient.str(u, "banner_url"), st, pal);
            if (photoBox != null && st != null) { // рамка з оформлення профілю навколо фото
                if (photoFrame == null) {
                    photoFrame = new View(a);
                    photoBox.addView(photoFrame, new FrameLayout.LayoutParams(-1, -1));
                }
                photoFrame.setBackground(ProfileDecor.frameBorder(st.frame(), pal[0], pal[1], radius, dp(4)));
            }
            buildActions(); // дзвінки можуть бути вимкнені налаштуванням людини
            bindInfo();
        }, err -> { if (user == null && root != null) { user = new JsonObject(); bindInfo(); } }, "userId", userId);

        if (!host.isMe(userId)) repo.isBlocked(userId, (mine, theirs) -> {
            if (root == null || closing) return;
            blockedByMe = mine;
            buildActions();
        });

        // "без звуку" — зі збереженого списку чатів
        if (host.isPartner(userId) && host.chatId() != null) {
            new ChatRepository().cachedChats(new ChatRepository.ChatsCallback() {
                @Override public void onSuccess(List<Chat> chats) {
                    for (Chat c : chats) if (host.chatId().equals(c.getId())) {
                        if (c.isMuted() != muted && root != null) { muted = c.isMuted(); buildActions(); }
                        return;
                    }
                }
                @Override public void onError(String message) { }
            });
        }
    }

    private View bannerTile, photoFrame;

    /**
     * Банер людини — широка плитка над діями (тап — переглянути повністю).
     * Без фото банера, але з оформленням — градієнт у кольорах оформлення; ефект (зірки, сніг…) — поверх.
     */
    private void showBanner(String url, ProfileStyle st, int[] pal) {
        boolean hasUrl = url != null && !url.isEmpty();
        boolean styled = st != null && !st.isEmpty() && (st.hasGradient() || st.accent != null || !"none".equals(st.effect()));
        if ((!hasUrl && !styled) || bannerTile != null || root == null || closing) return;
        FrameLayout f = new FrameLayout(a);
        f.setBackground(cellBg(a.getColor(R.color.lu_tile_sky), false));
        f.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(22)); }
        });
        f.setClipToOutline(true);
        ImageView iv = new ImageView(a);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        f.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        if (hasUrl) {
            Glide.with(a).load(url).centerCrop().into(iv);
            press(f, () -> host.openPhoto(url, iv));
        } else {
            iv.setImageDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1]}));
        }
        if (st != null && !"none".equals(st.effect())) {
            com.linkup.linkupmobile.ui.custom.BannerEffectView fx = new com.linkup.linkupmobile.ui.custom.BannerEffectView(a);
            fx.setEffect(st.effect(), pal[0], pal[1]);
            f.addView(fx, new FrameLayout.LayoutParams(-1, -1));
        }
        f.setContentDescription(L.t("Банер"));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.round(heroW * 0.36f));
        lp.topMargin = dp(GAP);
        below.addView(f, 0, lp);
        bannerTile = f;
        // з'являється м'яко, хай коли прийшли дані профілю
        f.setAlpha(0f);
        f.setPivotY(0f);
        f.setScaleY(0.94f);
        f.setTranslationY(-dp(12));
        f.animate().alpha(1f).scaleY(1f).translationY(0f).setStartDelay(cascadeT <= 1f ? 160 : 0)
                .setDuration(com.linkup.linkupmobile.utils.Motion.SLOW).setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
    }

    /** Значок «🤖 БОТ» після імені бота (довге натискання — підказка). */
    private void markBot() {
        if (nameView == null || !com.linkup.linkupmobile.data.repository.Bots.isBot(userId)) return;
        nameView.setText(BotUi.badge(a, nameView.getText(), nameView.getTextSize()));
        nameView.setOnLongClickListener(v -> { BotUi.tooltip(a); return true; });
    }

    // ═════════════ Група / канал ═════════════

    private boolean channel() { return "channel".equals(chatType); }

    private boolean canManage() { return "owner".equals(myRole) || "admin".equals(myRole); }

    private String groupStatus() {
        if (membersCount > 0) return membersText(membersCount);
        return channel() ? L.t("Канал") : L.t("Група");
    }

    private String membersText(int n) {
        int m10 = n % 10, m100 = n % 100;
        String form;
        if (channel()) form = m10 == 1 && m100 != 11 ? L.t("підписник") : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? L.t("підписники") : L.t("підписників");
        else form = m10 == 1 && m100 != 11 ? L.t("учасник") : m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14) ? L.t("учасники") : L.t("учасників");
        return n + " " + form;
    }

    private List<String> memberIds() {
        List<String> ids = new ArrayList<>();
        if (members != null) for (JsonElement e : members) if (e.isJsonObject()) {
            String id = EdgeClient.str(e.getAsJsonObject(), "id");
            if (id != null) ids.add(id);
        }
        return ids;
    }

    private void buildGroupActions() {
        actions.setVisibility(View.VISIBLE);
        boolean canAdd = !channel() || canManage();
        View big = canAdd
                ? bigCell(R.drawable.lu_ic_plus, L.t("Додати"), channel() ? L.t("підписників") : L.t("учасників"), T_MINT,
                        () -> host.addMembers(memberIds(), this::loadGroup), 0, null, null)
                : bigCell(muted ? R.drawable.lu_ic_volume_up : R.drawable.lu_ic_volume_mute, muted ? L.t("Зі звуком") : L.t("Без звуку"),
                        L.t("сповіщення"), T_MINT, this::toggleMute, 0, null, null);
        List<View> side = new ArrayList<>();
        side.add(cell(0, membersCount > 0 ? String.valueOf(membersCount) : "…",
                membersCount > 0 ? membersText(membersCount).replaceFirst("^\\d+\\s*", "") : (channel() ? L.t("підписники") : L.t("учасники")),
                T_PEACH, this::scrollToMembers));
        com.linkup.linkupmobile.data.model.Streak st = host.streak();
        if (canManage()) side.add(cell(R.drawable.lu_ic_edit, L.t("Змінити"), L.t("назва, фото, опис"), T_SKY, this::editGroup));
        else if (st != null && st.any() && !channel()) side.add(streakCell(st));
        List<View> small = new ArrayList<>();
        if (canAdd) small.add(cell(muted ? R.drawable.lu_ic_volume_up : R.drawable.lu_ic_volume_mute,
                muted ? L.t("Зі звуком") : L.t("Без звуку"), L.t("сповіщення"), T_NEUTRAL, this::toggleMute));
        if (canManage() && st != null && st.any() && !channel()) small.add(streakCell(st));
        if (canManage() && !(chat != null && EdgeClient.bool(chat, "is_system")))
            small.add(cell(R.drawable.lu_ic_link, L.t("Посилання"), L.t("запросити людей"), T_LILAC, this::copyInvite));
        if (!"owner".equals(myRole) && !(chat != null && EdgeClient.bool(chat, "is_system"))) small.add(cell(R.drawable.lu_ic_logout,
                leaveArmed ? L.t("Точно?") : channel() ? L.t("Відписатися") : L.t("Покинути"),
                leaveArmed ? L.t("натисніть ще раз") : channel() ? L.t("від каналу") : L.t("групу"), T_DANGER, this::leave));
        if (("owner".equals(myRole) || EdgeClient.isAdmin()) && !(chat != null && EdgeClient.bool(chat, "is_system")))
            small.add(cell(R.drawable.lu_ic_delete, "chat".equals(armed) ? L.t("Точно?") : L.t("Видалити"),
                    "chat".equals(armed) ? L.t("назавжди, для всіх") : channel() ? L.t("канал") : L.t("групу"), T_DANGER,
                    () -> armed("chat", this::deleteChat)));
        layoutBento(big, side, small);
    }

    /** Скопіювати запрошувальне посилання (працює і для тих, у кого ще немає LinkUp). */
    private void copyInvite() {
        repo.inviteLink(userId, new ChatRepository.StringCallback() {
            @Override public void onResult(String code) {
                com.linkup.linkupmobile.utils.Invites.copy(a, com.linkup.linkupmobile.utils.Invites.link(code));
                android.widget.Toast.makeText(a, L.t("Посилання скопійовано. Хто відкриє його — потрапить у групу, навіть якщо ще не має LinkUp"),
                        android.widget.Toast.LENGTH_LONG).show();
            }
            @Override public void onError(String error) {
                android.widget.Toast.makeText(a, L.t("Не вдалося отримати посилання"), android.widget.Toast.LENGTH_SHORT).show();
            }
        });
    }

    private View membersCard;

    private void scrollToMembers() {
        if (membersCard == null || scroll == null) return;
        int[] l = new int[2], s0 = new int[2];
        membersCard.getLocationInWindow(l);
        scroll.getLocationInWindow(s0);
        scroll.smoothScrollBy(0, l[1] - s0[1] - topInset - dp(12));
    }

    private void editGroup() {
        EditChatSheet.show(a, userId, channel(), "owner".equals(myRole), chat, members, memberMeId(), new EditChatSheet.Host() {
            @Override public void pickImage(@androidx.annotation.NonNull java.util.function.Consumer<android.net.Uri> cb) { host.pickImage(cb); }
            @Override public void saved(String name, String description, String avatar) {
                if (chat != null) {
                    chat.addProperty("name", name);
                    chat.addProperty("description", description);
                    if (avatar != null) chat.addProperty("avatar_url", avatar);
                }
                if (root != null) {
                    nameView.setText(name);
                    if (avatar != null && !pages.isEmpty()) { pages.set(0, avatar); showPage(0, true); }
                    bindInfo();
                }
                host.chatUpdated(name, avatar);
            }
        });
    }

    private String memberMeId() {
        if (members != null) for (JsonElement e : members) {
            if (!e.isJsonObject()) continue;
            String id = EdgeClient.str(e.getAsJsonObject(), "id");
            if (host.isMe(id)) return id;
        }
        return EdgeClient.getMyUserId();
    }

    private void leave() {
        if (!leaveArmed) {
            leaveArmed = true;
            buildActions();
            actions.postDelayed(() -> { if (leaveArmed && root != null) { leaveArmed = false; buildActions(); } }, 3000);
            return;
        }
        leaveArmed = false;
        repo.leaveChat(userId, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(a, channel() ? L.t("Ви відписались від каналу") : L.t("Ви вийшли з групи"), Toast.LENGTH_SHORT).show();
                close();
                host.leftChat();
            }
            @Override public void onError(String message) {
                Toast.makeText(a, L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
                if (root != null) buildActions();
            }
        });
    }

    private void bindGroupInfo() {
        String desc = chat != null ? EdgeClient.str(chat, "description") : null;
        String handle = chat != null && channel() ? EdgeClient.str(chat, "handle") : null;
        if ((desc != null && !desc.trim().isEmpty()) || (handle != null && !handle.isEmpty())) {
            LinearLayout card = card();
            if (desc != null && !desc.trim().isEmpty()) row(card, L.t("Опис"), desc.trim(), 0, null);
            if (handle != null && !handle.isEmpty()) row(card, L.t("Адреса"), "@" + handle, accent, () -> {
                ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("LinkUp", "@" + handle));
                Toast.makeText(a, L.t("Адресу скопійовано"), Toast.LENGTH_SHORT).show();
            });
            infoBox.addView(card, cardLp());
        }

        LinearLayout mc = card();
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(6), dp(4), dp(4), dp(8));
        TextView t = new TextView(a);
        t.setText(channel() ? L.t("Підписники") : L.t("Учасники"));
        t.setTextSize(17f);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        t.setTextColor(a.getColor(R.color.lu_text_primary));
        head.addView(t);
        if (membersCount > 0) {
            TextView cnt = new TextView(a);
            cnt.setText(String.valueOf(membersCount));
            cnt.setTextSize(12f);
            cnt.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            cnt.setTextColor(a.getColor(R.color.lu_tile_lilac_ink));
            cnt.setPadding(dp(8), dp(1), dp(8), dp(1));
            GradientDrawable cg = new GradientDrawable();
            cg.setCornerRadius(dp(10));
            cg.setColor(a.getColor(R.color.lu_tile_lilac));
            cnt.setBackground(cg);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.setMarginStart(dp(8));
            head.addView(cnt, cl);
        }
        mc.addView(head);
        if (members == null) {
            TextView w = new TextView(a);
            w.setText(L.t("Завантаження…"));
            w.setTextColor(a.getColor(R.color.lu_text_hint));
            w.setPadding(dp(6), dp(8), 0, dp(8));
            mc.addView(w);
        } else {
            List<JsonObject> list = new ArrayList<>();
            for (JsonElement e : members) if (e.isJsonObject()) list.add(e.getAsJsonObject());
            // власник → адміни → решта, далі за іменем
            java.util.Collections.sort(list, (x, y) -> {
                int c = Integer.compare(rank(EdgeClient.str(x, "role")), rank(EdgeClient.str(y, "role")));
                return c != 0 ? c : fullName(x).compareToIgnoreCase(fullName(y));
            });
            int max = allMembers ? list.size() : Math.min(8, list.size());
            for (int i = 0; i < max; i++) mc.addView(memberRow(list.get(i)));
            if (list.size() > max) {
                TextView more = new TextView(a);
                more.setText(L.t("Показати всіх") + " (" + list.size() + ")");
                more.setTextSize(13.5f);
                more.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
                more.setTextColor(a.getColor(R.color.lu_tile_lilac_ink));
                more.setGravity(Gravity.CENTER);
                GradientDrawable mg = new GradientDrawable();
                mg.setCornerRadius(dp(16));
                mg.setColor(a.getColor(R.color.lu_tile_lilac));
                more.setBackground(mg);
                more.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(42)));
                ((LinearLayout.LayoutParams) more.getLayoutParams()).topMargin = dp(8);
                more.setOnClickListener(v -> { allMembers = true; bindInfo(); });
                mc.addView(more);
            }
        }
        infoBox.addView(mc, cardLp());
        membersCard = mc;
    }

    private static int rank(String role) {
        if ("owner".equals(role)) return 0;
        if ("admin".equals(role)) return 1;
        return 2;
    }

    private static String fullName(JsonObject u) {
        String f = EdgeClient.str(u, "first_name"), l = EdgeClient.str(u, "last_name");
        String n = ((f != null ? f : "") + " " + (l != null ? l : "")).trim();
        if (n.isEmpty()) n = EdgeClient.str(u, "email") != null ? EdgeClient.str(u, "email") : L.t("Користувач");
        return n;
    }

    private View memberRow(JsonObject u) {
        String id = EdgeClient.str(u, "id");
        String name = fullName(u);
        String avatar = EdgeClient.str(u, "avatar_url");
        String role = EdgeClient.str(u, "role");
        String tag = EdgeClient.str(u, "link_tag");
        boolean me = host.isMe(id);

        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(7), dp(6), dp(7));
        r.setBackground(pressBg());

        com.google.android.material.imageview.ShapeableImageView av = new com.google.android.material.imageview.ShapeableImageView(a);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        av.setShapeAppearanceModel(com.google.android.material.shape.ShapeAppearanceModel.builder()
                .setAllCornerSizes(new com.google.android.material.shape.RelativeCornerSize(0.32f)).build());
        if (avatar != null && !avatar.isEmpty()) {
            Glide.with(a).load(com.linkup.linkupmobile.utils.Img.avatar(avatar))
                    .placeholder(R.drawable.lu_avatar_placeholder_sq).centerCrop().into(av);
        } else {
            av.setImageBitmap(letterAvatar(name));
        }
        r.addView(av, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        LinearLayout nr = new LinearLayout(a);
        nr.setGravity(Gravity.CENTER_VERTICAL);
        TextView nv = new TextView(a);
        nv.setText(me ? name + " (" + L.t("ви") + ")" : name);
        nv.setTextSize(15f);
        nv.setTypeface(com.linkup.linkupmobile.utils.LuFont.semibold());
        nv.setTextColor(a.getColor(R.color.lu_text_primary));
        nv.setSingleLine(true);
        nv.setEllipsize(TextUtils.TruncateAt.END);
        nr.addView(nv, new LinearLayout.LayoutParams(0, -2, 1f));
        if ("owner".equals(role) || "admin".equals(role)) {
            TextView b = new TextView(a);
            boolean owner = "owner".equals(role);
            b.setText(owner ? L.t("власник") : L.t("адмін"));
            b.setTextSize(11f);
            b.setTypeface(com.linkup.linkupmobile.utils.LuFont.bold());
            b.setTextColor(a.getColor(owner ? R.color.lu_tile_peach_ink : R.color.lu_tile_lilac_ink));
            b.setPadding(dp(8), dp(2), dp(8), dp(2));
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(9));
            g.setColor(a.getColor(owner ? R.color.lu_tile_peach : R.color.lu_tile_lilac));
            b.setBackground(g);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, -2);
            bl.setMarginStart(dp(6));
            nr.addView(b, bl);
        }
        tx.addView(nr);
        TextView sub = new TextView(a);
        sub.setTextSize(12.5f);
        if (tag != null && !tag.isEmpty()) {
            sub.setText("~" + tag);
            int c = accent;
            try { String ac = EdgeClient.str(u, "aura_color"); if (ac != null && !ac.isEmpty()) c = Color.parseColor(ac); } catch (Exception ignored) { }
            sub.setTextColor(c);
        } else {
            sub.setText(channel() ? L.t("підписник") : L.t("учасник"));
            sub.setTextColor(a.getColor(R.color.lu_text_secondary));
        }
        tx.addView(sub);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(0, -2, 1f);
        tl.setMarginStart(dp(12));
        r.addView(tx, tl);

        if (!me && id != null) {
            r.setOnClickListener(v -> PartnerProfile.show(a, av, id, avatar, name, host));
            if (canManage() && !"owner".equals(role) && (!"admin".equals(role) || "owner".equals(myRole))) {
                r.setOnLongClickListener(v -> { memberMenu(v, id, role); return true; });
            }
        }
        return r;
    }

    /** Довге натискання на учасника: роль і видалення (для власника / адмінів), як правий клік на десктопі. */
    private void memberMenu(View anchor, String id, String role) {
        android.widget.PopupMenu pm = new android.widget.PopupMenu(a, anchor, Gravity.END);
        boolean isAdmin = "admin".equals(role);
        if ("owner".equals(myRole)) pm.getMenu().add(0, 1, 0, isAdmin ? L.t("Зняти права адміна") : L.t("Зробити адміном"));
        pm.getMenu().add(0, 2, 1, channel() ? L.t("Видалити з каналу") : L.t("Видалити з групи"));
        pm.setOnMenuItemClickListener(item -> {
            ChatRepository.ActionCallback cb = new ChatRepository.ActionCallback() {
                @Override public void onSuccess() {
                    Toast.makeText(a, item.getItemId() == 1 ? L.t("Роль змінено") : L.t("Видалено"), Toast.LENGTH_SHORT).show();
                    loadGroup();
                }
                @Override public void onError(String message) { Toast.makeText(a, L.t("Недостатньо прав"), Toast.LENGTH_SHORT).show(); }
            };
            if (item.getItemId() == 1) repo.setRole(userId, id, isAdmin ? "member" : "admin", cb);
            else repo.removeMember(userId, id, cb);
            return true;
        });
        pm.show();
    }

    private void loadGroup() {
        repo.chatInfo(userId, new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(JsonObject r) {
                if (root == null || closing) return;
                chat = EdgeClient.obj(r, "chat");
                String role = EdgeClient.str(r, "myRole");
                myRole = role != null ? role : "member";
                membersCount = EdgeClient.integer(r, "membersCount");
                String nm = chat != null ? EdgeClient.str(chat, "name") : null;
                if (nm != null && !nm.isEmpty()) nameView.setText(nm);
                String av = chat != null ? EdgeClient.str(chat, "avatar_url") : null;
                if (av != null && !av.isEmpty() && (avatarUrl == null || avatarUrl.isEmpty()) && !pages.isEmpty() && pages.get(0) instanceof Bitmap) {
                    pages.set(0, av);
                    showPage(0, true);
                }
                statusView.setText(groupStatus());
                statusView.setVisibility(View.VISIBLE);
                buildActions();
                bindInfo();
            }
            @Override public void onError(String message) { }
        });
        repo.participants(userId, new ChatRepository.JsonArrayCallback() {
            @Override public void onResult(JsonArray items) {
                if (root == null || closing) return;
                members = items != null ? items : new JsonArray();
                if (membersCount <= 0) membersCount = members.size();
                statusView.setText(groupStatus());
                statusView.setVisibility(View.VISIBLE);
                bindInfo();
            }
            @Override public void onError(String message) { if (root != null && members == null) { members = new JsonArray(); bindInfo(); } }
        });
        new ChatRepository().cachedChats(new ChatRepository.ChatsCallback() {
            @Override public void onSuccess(List<Chat> chats) {
                for (Chat c : chats) if (userId.equals(c.getId())) {
                    if (c.isMuted() != muted && root != null) { muted = c.isMuted(); buildActions(); }
                    return;
                }
            }
            @Override public void onError(String message) { }
        });
    }

    // ═════════════ Анімації ═════════════

    /** Положення маленької аватарки: {x, y, розмір} або null, якщо її не видно. */
    private float[] smallRect() {
        if (small == null || !small.isAttachedToWindow() || small.getWidth() == 0) return null;
        int[] l = new int[2];
        small.getLocationInWindow(l);
        if (l[1] + small.getHeight() < 0 || l[1] > H) return null;
        return new float[]{l[0], l[1], small.getWidth()};
    }

    /**
     * f = 0 — фото в маленькій круглій аватарці, 1 — картка на своєму місці.
     * Картку масштабуємо рівномірно, а видиму частину (clip) звужуємо до квадрата по центру — так коло
     * аватарки плавно розкривається в заокруглену картку без розтягування фото.
     */
    private void morph(float f, float[] r) {
        float side = heroH;                        // квадрат по висоті картки
        float l0 = (heroW - side) / 2f;
        clip[0] = l0 * (1f - f);
        clip[1] = 0f;
        clip[2] = heroW - l0 * (1f - f);
        clip[3] = heroH;
        float s0 = r[2] / side;
        float sc = s0 + (1f - s0) * f;
        int[] home = heroHome();
        photoBox.setPivotX(0f);
        photoBox.setPivotY(0f);
        photoBox.setScaleX(sc);
        photoBox.setScaleY(sc);
        photoBox.setTranslationX((r[0] - home[0] - l0 * s0) * (1f - f));
        photoBox.setTranslationY((r[1] - home[1]) * (1f - f));
        radius = (side / 2f) * (1f - f) + dp(28) * f;
        photoBox.invalidateOutline();
        float late = Math.max(0f, (f - 0.6f) / 0.4f);
        nameBlock.setAlpha(late);
        dashesBox.setAlpha(late);
        back.setAlpha(late);
        if (closing) {
            float k = Math.max(0f, Math.min(1f, (f - 0.45f) / 0.55f)); // спершу тане вміст…
            rest.setAlpha(k);
            bg.setAlpha(Math.max(0f, Math.min(1f, f / 0.5f)));          // …потім фон відкриває чат
        } else {
            bg.setAlpha(Math.min(1f, f * 1.6f));
        }
    }

    /** Де картка-фото стоїть у вікні без зсувів (до прокрутки). */
    private int[] heroHome() {
        return new int[]{dp(12), topInset + dp(8) - (scroll != null ? scroll.getScrollY() : 0)};
    }

    private void animateIn() {
        float[] r = smallRect();
        if (r == null) {
            bg.setAlpha(0f);
            photoBox.setAlpha(0f);
            photoBox.setScaleX(0.94f);
            photoBox.setScaleY(0.94f);
            bg.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
            photoBox.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
            return;
        }
        small.setVisibility(View.INVISIBLE);
        morph(0f, r);
        photoBox.setLayerType(View.LAYER_TYPE_HARDWARE, null); // фото летить цілою текстурою — без перемальовування щокадру
        android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(Perf.isLowEnd(a) ? 300 : 340);
        va.setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL);
        va.addUpdateListener(an -> morph((float) an.getAnimatedValue(), r));
        va.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator an) {
                if (photoBox != null) photoBox.setLayerType(View.LAYER_TYPE_NONE, null);
            }
        });
        va.start();
    }

    private void close() {
        if (closing || root == null) return;
        closing = true;
        if (backCb != null) backCb.remove();
        float[] r = smallRect();
        boolean morphBack = r != null && scroll.getScrollY() < dp(2) && Math.abs(scroll.getTranslationY()) < dp(4);
        if (morphBack) {
            for (View c : cells) c.animate().cancel();
            if (infoBox != null) infoBox.animate().cancel();
            photoBox.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            android.animation.ValueAnimator va = android.animation.ValueAnimator.ofFloat(1f, 0f);
            va.setDuration(Perf.isLowEnd(a) ? 240 : 270);
            va.setInterpolator(new android.view.animation.PathInterpolator(0.3f, 0f, 0.1f, 1f));
            va.addUpdateListener(an -> morph((float) an.getAnimatedValue(), r));
            va.addListener(new android.animation.AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(android.animation.Animator an) { finish(); }
            });
            va.start();
        } else {
            // після змаху чи прокрутки — сторінка йде вниз і тане
            rest.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.FAST).start();
            bg.animate().alpha(0f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
            scroll.animate().translationY(scroll.getTranslationY() + dp(120)).alpha(0f)
                    .setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL)
                    .setInterpolator(com.linkup.linkupmobile.utils.Motion.ACCEL).withEndAction(this::finish).start();
        }
    }

    private void finish() {
        if (small != null) small.setVisibility(View.VISIBLE);
        ViewGroup p = root != null ? (ViewGroup) root.getParent() : null;
        if (p != null) p.removeView(root);
        root = null;
    }

    private static Bitmap letterAvatarStatic(Context c, String name) {
        int s = 600;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        int base = c.getColor(R.color.lu_tile_lilac), ink = c.getColor(R.color.lu_tile_lilac_ink);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setShader(new LinearGradient(0, 0, s, s, base, ColorUtils.blendARGB(base, LuTheme.accent(c), 0.18f), Shader.TileMode.CLAMP));
        cv.drawRect(0, 0, s, s, p);
        String n = name != null ? name.trim() : "";
        String letter = n.isEmpty() ? "?" : n.substring(0, n.offsetByCodePoints(0, 1)).toUpperCase();
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setColor(ink);
        t.setTextSize(s * 0.3f);
        t.setTypeface(com.linkup.linkupmobile.utils.LuFont.extrabold());
        t.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = t.getFontMetrics();
        cv.drawText(letter, s / 2f, s * 0.44f - (fm.ascent + fm.descent) / 2f, t);
        return b;
    }

    private Bitmap letterAvatar(String name) { return letterAvatarStatic(a, name); }

    /** Змах вниз (коли сторінка прогорнута до верху) — закрити. */
    private final class DragRoot extends FrameLayout {
        private float downX, downY;
        private boolean dragging;
        private VelocityTracker vel;
        private final int slop;

        DragRoot(Context c) {
            super(c);
            slop = ViewConfiguration.get(c).getScaledTouchSlop();
        }

        @Override
        public boolean onInterceptTouchEvent(MotionEvent e) {
            if (closing) return true;
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    downY = e.getY();
                    dragging = false;
                    if (vel != null) vel.recycle();
                    vel = VelocityTracker.obtain();
                    vel.addMovement(e);
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (vel != null) vel.addMovement(e);
                    float dy = e.getY() - downY;
                    if (scroll.getScrollY() == 0 && dy > slop * 1.5f && dy > Math.abs(e.getX() - downX) * 1.2f) {
                        dragging = true;
                        return true;
                    }
                    return false;
                default:
                    return false;
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (!dragging) return super.onTouchEvent(e);
            if (vel != null) vel.addMovement(e);
            float dy = Math.max(0f, e.getY() - downY);
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_MOVE:
                    scroll.setTranslationY(dy);
                    float k = 1f - Math.min(1f, dy / (H * 0.5f));
                    bg.setAlpha(k);
                    back.setAlpha(k);
                    scroll.setAlpha(1f - Math.min(0.35f, dy / H * 0.6f));
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging = false;
                    float vy = 0f;
                    if (vel != null) { vel.computeCurrentVelocity(1000); vy = vel.getYVelocity(); vel.recycle(); vel = null; }
                    if (dy > dp(110) || vy > 1100 * d) close();
                    else {
                        scroll.animate().translationY(0f).alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).setInterpolator(com.linkup.linkupmobile.utils.Motion.DECEL).start();
                        bg.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
                        back.animate().alpha(1f).setDuration(com.linkup.linkupmobile.utils.Motion.NORMAL).start();
                    }
                    return true;
            }
            return true;
        }
    }
}
