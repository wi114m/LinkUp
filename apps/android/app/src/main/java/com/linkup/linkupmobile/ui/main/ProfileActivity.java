package com.linkup.linkupmobile.ui.main;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.resource.gif.GifDrawable;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.ProfileStyle;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.SettingsRepository;
import com.linkup.linkupmobile.data.repository.StoryRepository;
import com.linkup.linkupmobile.ui.ConceptTabBar;
import com.linkup.linkupmobile.ui.LuActivity;
import com.linkup.linkupmobile.ui.chat.FloatingPlayer;
import com.linkup.linkupmobile.ui.custom.BannerEffectView;
import com.linkup.linkupmobile.ui.custom.LuVector;
import com.linkup.linkupmobile.ui.custom.ProfileDecor;
import com.linkup.linkupmobile.ui.custom.ProfileFrameView;
import com.linkup.linkupmobile.ui.settings.PremiumActivity;
import com.linkup.linkupmobile.ui.settings.SettingsActivity;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.EdgeToEdge;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.SafeLinks;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Вкладка «Профіль» (редизайн v3): мій профіль на весь екран — банер, фото з рамкою, ім'я з оформленням,
 * тег, про себе, посилання. Нижче — «Історії» (що зараз виставлено, з переглядами) і «Оформлення»:
 * усе міняється одразу на шапці, а зберегти / скасувати можна з панелі, що з'являється лише при змінах.
 */
public class ProfileActivity extends LuActivity implements FloatingPlayer.Host {

    /** Висота плаваючого плеєра внизу: щоб він не закривав вміст і панель збереження. */
    private int playerSpace;

    @Override
    public void onPlayerSpace(int px) {
        if (px == playerSpace) return;
        playerSpace = px;
        if (col != null && saveBar != null && bannerBox != null && mini != null) applyInsets();
    }

    private static final String[][] GRADIENTS = {
            {"#a29bfe", "#00cec9"}, {"#fd79a8", "#fdcb6e"}, {"#ff7675", "#fab1a0"}, {"#74b9ff", "#0984e3"},
            {"#55efc4", "#00b894"}, {"#e84393", "#a29bfe"}, {"#f6d365", "#fda085"}, {"#dfe6e9", "#81ecec"}};
    private static final String[] ACCENTS = {"#7a5cff", "#00b894", "#0984e3", "#e84393", "#e17055", "#fdcb6e", "#00cec9", "#2d3436"};
    private static final int STORIES = 0, STYLE = 1;

    private DesignConcept.Pal p;
    private int pageBg, cell;
    private JsonObject me;
    private ProfileStyle saved;
    /** Прикраси за серії: що вибито (разом із безкоштовними) і бокси, що чекають відкриття. */
    private final Set<String> unlocked = new HashSet<>(ProfileStyle.FREE);
    private final List<JsonObject> boxes = new ArrayList<>();
    private final List<Object[]> lockViews = new ArrayList<>();
    private boolean decorOn;
    private int boxTotal;
    private LinearLayout boxRow;
    private TextView boxCount;
    private ProfileStyle draft = new ProfileStyle();
    private boolean premium;
    private StoryRepository.StoryUser mine;
    private boolean storiesLoaded, storiesOff;
    private final ChatRepository repo = new ChatRepository();

    private ConceptTabBar tabs;
    private int statusTop, navBottom;
    private boolean resumedOnce, leaving;
    private boolean lightIcons = true;
    private boolean bannerLight, scrimSet;
    private View scrim;

    private FrameLayout page;
    private ScrollView scroll;
    private LinearLayout col;
    private FrameLayout bannerBox;
    private ImageView banner;
    private BannerEffectView bannerFx;
    private ImageView avatar;
    private TextView letter;
    private ProfileFrameView frame;
    private View storyRing;
    private TextView nameView, tagView, aboutView;
    private LinearLayout linksRow;
    private HorizontalScrollView linksScroll;
    private LinearLayout mini;
    private ImageView miniAvatar;
    private TextView miniLetter, miniName;
    private FrameLayout seg;
    private View segPill;
    private final TextView[] segLabels = new TextView[2];
    private int segSel = STORIES;
    private LinearLayout storiesPanel, stylePanel;
    private LinearLayout saveBar;
    private TextView saveBtn;
    private boolean saveShown, saving;
    /** Позначити вибране в рядах оформлення (після «Скинути» / «Скасувати»). */
    private final List<Runnable> marks = new ArrayList<>();
    private final List<EditText[]> linkFields = new ArrayList<>();
    private LinearLayout linksCard;
    private TextView addLink;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        EdgeToEdge.apply(this);
        p = DesignConcept.pal(this);
        pageBg = DesignConcept.groupedBg(this);
        cell = DesignConcept.groupedCell(this);

        page = new FrameLayout(this);
        page.setBackgroundColor(pageBg);
        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col, new ScrollView.LayoutParams(-1, -2));
        page.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        buildHero();
        buildSegments();
        storiesPanel = new LinearLayout(this);
        storiesPanel.setOrientation(LinearLayout.VERTICAL);
        col.addView(storiesPanel, new LinearLayout.LayoutParams(-1, -2));
        stylePanel = new LinearLayout(this);
        stylePanel.setOrientation(LinearLayout.VERTICAL);
        stylePanel.setVisibility(View.GONE);
        col.addView(stylePanel, new LinearLayout.LayoutParams(-1, -2));
        buildStyle();
        renderStories();
        buildMini();
        buildSaveBar();
        setContentView(page);

        boolean viaTab = DesignConcept.motion() && ConceptTabBar.lastTab >= 0 && ConceptTabBar.lastTab != ConceptTabBar.PROFILE;
        int from = ConceptTabBar.lastTab;
        if (viaTab) page.post(() -> ConceptTabBar.slideIn(this, ConceptTabBar.side(from, ConceptTabBar.PROFILE)));
        tabs = ConceptTabBar.attach(this, ConceptTabBar.PROFILE, new ConceptTabBar.Host() {
            @Override public void onTab(int tab) { leave(tab); }
            @Override public void onReselect(int tab) { scroll.smoothScrollTo(0, 0); }
            @Override public void onCompose() {
                ConceptTabBar.pendingCompose = true;
                leave(ConceptTabBar.CHATS);
            }
        });

        ViewCompat.setOnApplyWindowInsetsListener(page, (v, insets) -> {
            Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            statusTop = b.top;
            navBottom = b.bottom;
            if (tabs != null) tabs.setBottomInset(navBottom);
            applyInsets();
            return insets;
        });
        scroll.getViewTreeObserver().addOnScrollChangedListener(this::onScrolled);
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                if (saveShown) { cancelDraft(); return; } // спершу — відкинути незбережене
                leave(-1);
            }
        });
        setStatusIcons(true);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // у Налаштуваннях (сторінка «Редагувати») натиснули іншу вкладку — вона на головному
        if (ConceptTabBar.pendingTab == ConceptTabBar.CHATS || ConceptTabBar.pendingTab == ConceptTabBar.SEARCH
                || ConceptTabBar.pendingCompose) {
            leaving = true;
            super.finish();
            ConceptTabBar.crossfade(this, false);
            return;
        }
        if (resumedOnce && tabs != null) tabs.arrive(ConceptTabBar.PROFILE);
        resumedOnce = true;
        loadMe();
        loadStories();
        loadDecor();
    }

    /** Перейти на іншу вкладку: вміст іде в бік, протилежний її пункту. -1 — просто назад. */
    private void leave(int tab) {
        if (leaving) return;
        leaving = true;
        int to = tab < 0 ? ConceptTabBar.CHATS : tab;
        if (tab == ConceptTabBar.SETTINGS) startActivity(new Intent(this, SettingsActivity.class));
        else if (tab >= 0) ConceptTabBar.pendingTab = tab;
        ConceptTabBar.slideOut(this, -ConceptTabBar.side(ConceptTabBar.PROFILE, to));
        if (tab == ConceptTabBar.SETTINGS) {
            // «Налаштування» прозорі, поки проявляються: якщо закритись одразу, крізь них на мить видно список чатів.
            // Тож стоїмо під ними й тихо закриваємось, коли вони вже проявились
            ConceptTabBar.crossfade(this, true);
            Runnable close = () -> {
                ConceptTabBar.afterEnter = null;
                if (isFinishing() || isDestroyed()) return;
                super.finish();
                overridePendingTransition(0, 0);
            };
            ConceptTabBar.afterEnter = close; // скажуть самі «Налаштування», коли проявляться
            page.postDelayed(close, 1500);    // запасний шлях
            return;
        }
        super.finish();
        ConceptTabBar.crossfade(this, false);
    }

    // Дані

    private void loadMe() {
        SettingsRepository.cachedProfile("me", r -> {
            JsonObject u = EdgeClient.obj(r, "user");
            if (u == null || isDestroyed()) return;
            me = u;
            premium = EdgeClient.bool(u, "premium");
            ProfileStyle s = ProfileStyle.from(u.get("profile_style"));
            boolean fresh = saved == null && !saveShown;
            saved = s;
            if (!saveShown || fresh) { // незбережену чернетку не перетираємо
                draft = s != null ? s.copy() : new ProfileStyle();
                fillLinks();
                for (Runnable m : marks) m.run();
            }
            bindHero();
            String nm = fullName();
            if (tabs != null) tabs.setMe(nm, EdgeClient.str(u, "avatar_url"));
        }, err -> { });
    }

    // Прикраси за серії

    private static final int[] RARITY_COLORS = {0xFF8E8E99, 0xFF3B82F6, 0xFFA855F7, 0xFFF5A524};

    private static String rarityName(int r) {
        switch (r) {
            case 1: return L.t("Рідкісна");
            case 2: return L.t("Епічна");
            case 3: return L.t("Легендарна");
            default: return L.t("Звичайна");
        }
    }

    /** Сервер ще без боксів (або не відповів) — нічого не замикаємо, як раніше. */
    private boolean locked(String key) {
        if (!decorOn || unlocked.contains(key)) return false;
        if (saved != null) { // уже встановлене до боксів — лишається
            if (key.equals("frame:" + saved.frame()) || key.equals("effect:" + saved.effect())) return false;
        }
        return true;
    }

    private void lockedHint(String key) {
        Toast.makeText(this, rarityName(ProfileStyle.rarity(key)) + " · " + L.t("випадає з боксу за серію"), Toast.LENGTH_SHORT).show();
    }

    private View lockBadge() {
        ImageView v = new ImageView(this);
        v.setImageResource(R.drawable.lu_ic_lock);
        v.setPadding(dp(4), dp(4), dp(4), dp(4));
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xCC1C1C24);
        v.setBackground(g);
        v.setVisibility(View.GONE);
        return v;
    }

    private void rarityLabel(TextView l, String key) {
        l.setTag(key);
        int r = ProfileStyle.rarity(key);
        l.setTextColor(r == 0 ? p.ink2 : RARITY_COLORS[r]);
        if (r >= 2) l.setTypeface(LuFont.semibold());
    }

    private void loadDecor() {
        SettingsRepository.profile("decor", r -> {
            if (isDestroyed()) return;
            decorOn = true;
            unlocked.clear();
            unlocked.addAll(ProfileStyle.FREE);
            if (r.has("unlocked") && r.get("unlocked").isJsonArray())
                for (JsonElement e : r.getAsJsonArray("unlocked")) unlocked.add(e.getAsString());
            boxes.clear();
            if (r.has("boxes") && r.get("boxes").isJsonArray())
                for (JsonElement e : r.getAsJsonArray("boxes")) if (e.isJsonObject()) boxes.add(e.getAsJsonObject());
            for (Runnable m : marks) m.run();
        }, err -> { });
    }

    private int collectedCount() {
        int n = 0, all = 0;
        for (String f : ProfileStyle.FRAMES) if (!f.equals("none")) { all++; if (unlocked.contains("frame:" + f)) n++; }
        for (String f : ProfileStyle.EFFECTS) if (!f.equals("none")) { all++; if (unlocked.contains("effect:" + f)) n++; }
        boxTotal = all;
        return n;
    }

    private void bindBoxes() {
        if (boxRow == null) return;
        boxRow.removeAllViews();
        ((View) boxCount.getParent()).setVisibility(decorOn ? View.VISIBLE : View.GONE);
        if (!decorOn) return;
        int have = collectedCount();
        boxCount.setText(L.t("Зібрано прикрас") + ": " + have + " / " + boxTotal);
        if (boxes.isEmpty()) {
            TextView e = new TextView(this);
            e.setText(L.t("Поки немає боксів — перший за 3 дні поспіль"));
            e.setTextSize(13);
            e.setTextColor(p.ink2);
            e.setTypeface(LuFont.regular());
            e.setPadding(dp(4), dp(2), dp(4), dp(2));
            boxRow.addView(e);
            return;
        }
        for (JsonObject b : boxes) {
            int ms = EdgeClient.integer(b, "milestone");
            int tint = ms >= 30 ? RARITY_COLORS[3] : ms >= 13 ? RARITY_COLORS[2] : ms >= 7 ? RARITY_COLORS[1] : p.accent;
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER_HORIZONTAL);
            t.setPadding(dp(4), dp(4), dp(4), dp(6));
            FrameLayout tile = new FrameLayout(this);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{(tint & 0x00FFFFFF) | 0x40000000, (tint & 0x00FFFFFF) | 0x14000000});
            bg.setCornerRadius(dp(18));
            bg.setStroke(dp(1.5f), (tint & 0x00FFFFFF) | 0x99000000);
            tile.setBackground(bg);
            ImageView gift = new ImageView(this);
            gift.setImageResource(R.drawable.lu_ic_gift);
            gift.setColorFilter(tint);
            tile.addView(gift, new FrameLayout.LayoutParams(dp(34), dp(34), Gravity.CENTER));
            t.addView(tile, new LinearLayout.LayoutParams(dp(76), dp(76)));
            TextView cap = new TextView(this);
            String who = EdgeClient.str(b, "partnerName");
            cap.setText(ms + " " + L.t("дн.") + (who != null ? " · " + who : ""));
            cap.setTextSize(12);
            cap.setMaxWidth(dp(92));
            cap.setSingleLine(true);
            cap.setEllipsize(TextUtils.TruncateAt.END);
            cap.setTextColor(p.ink2);
            cap.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.topMargin = dp(6);
            t.addView(cap, cl);
            if (DesignConcept.motion()) wiggle(gift);
            t.setOnClickListener(x -> openBox(b, gift));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(96), -2);
            boxRow.addView(t, lp);
        }
    }

    /** Бокс, що чекає, раз на кілька секунд коротко хитається. */
    private void wiggle(View v) {
        v.postDelayed(new Runnable() {
            @Override public void run() {
                if (!v.isAttachedToWindow()) return;
                v.animate().rotation(-10f).setDuration(90).withEndAction(() -> v.animate().rotation(8f).setDuration(110)
                        .withEndAction(() -> v.animate().rotation(0f).setDuration(220)
                                .setInterpolator(new OvershootInterpolator(2.5f)).start()).start()).start();
                v.postDelayed(this, 3400);
            }
        }, 900 + (long) (Math.random() * 1200));
    }

    private boolean opening;

    private void openBox(JsonObject b, View gift) {
        if (opening) return;
        opening = true;
        gift.animate().scaleX(1.25f).scaleY(1.25f).setDuration(Motion.NORMAL).start();
        SettingsRepository.profile("decor-open", r -> {
            opening = false;
            if (isDestroyed()) return;
            boxes.remove(b);
            String item = EdgeClient.str(r, "item");
            if (item != null) unlocked.add(item);
            for (Runnable m : marks) m.run();
            reveal(item, EdgeClient.integer(r, "rarity"));
        }, err -> {
            opening = false;
            gift.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).start();
            Toast.makeText(this, err, Toast.LENGTH_LONG).show();
        }, "boxId", EdgeClient.str(b, "id"));
    }

    /** Відкриття: світло кольору рідкості, прикраса виростає з нього, далі «Поставити» або «Пізніше». */
    private void reveal(String item, int rarity) {
        Dialog d = new Dialog(this, android.R.style.Theme_Translucent_NoTitleBar);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xD9000000);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(col, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        int rc = item == null ? p.accent : RARITY_COLORS[Math.max(0, Math.min(3, rarity))];

        FrameLayout stage = new FrameLayout(this);
        View glow = new View(this);
        GradientDrawable gg = new GradientDrawable();
        gg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        gg.setGradientRadius(dp(120));
        gg.setColors(new int[]{(rc & 0x00FFFFFF) | 0x99000000, rc & 0x00FFFFFF});
        glow.setBackground(gg);
        stage.addView(glow, new FrameLayout.LayoutParams(dp(240), dp(240), Gravity.CENTER));
        View preview;
        String kind = item == null ? "" : item.substring(0, item.indexOf(':'));
        String id = item == null ? "" : item.substring(item.indexOf(':') + 1);
        int[] pal = palette();
        if ("frame".equals(kind)) {
            FrameLayout f = new FrameLayout(this);
            TextView ava = new TextView(this);
            String nm = fullName();
            ava.setText(nm.isEmpty() ? "?" : nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase());
            ava.setTextSize(40);
            ava.setTextColor(0xFFFFFFFF);
            ava.setGravity(Gravity.CENTER);
            ava.setTypeface(LuFont.bold());
            ava.setBackground(DesignConcept.avatarFill(nm));
            f.addView(ava, new FrameLayout.LayoutParams(dp(100), dp(100), Gravity.CENTER));
            ProfileFrameView pf = new ProfileFrameView(this);
            pf.setRingInset(dp(12));
            pf.setFrame(id, pal[0], pal[1]);
            f.addView(pf, new FrameLayout.LayoutParams(dp(136), dp(136), Gravity.CENTER));
            preview = f;
            stage.addView(f, new FrameLayout.LayoutParams(dp(136), dp(136), Gravity.CENTER));
        } else if ("effect".equals(kind)) {
            FrameLayout f = new FrameLayout(this);
            f.setClipToOutline(true);
            GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1]});
            bg.setCornerRadius(dp(20));
            f.setBackground(bg);
            BannerEffectView fx = new BannerEffectView(this);
            fx.setEffect(id, pal[0], pal[1]);
            f.addView(fx, new FrameLayout.LayoutParams(-1, -1));
            preview = f;
            stage.addView(f, new FrameLayout.LayoutParams(dp(220), dp(120), Gravity.CENTER));
        } else {
            ImageView g = new ImageView(this);
            g.setImageResource(R.drawable.lu_ic_trophy);
            g.setColorFilter(rc);
            preview = g;
            stage.addView(g, new FrameLayout.LayoutParams(dp(72), dp(72), Gravity.CENTER));
        }
        col.addView(stage, new LinearLayout.LayoutParams(dp(260), dp(240)));

        TextView rar = new TextView(this);
        rar.setText(item == null ? L.t("Колекцію зібрано") : rarityName(rarity));
        rar.setTextSize(14);
        rar.setTypeface(LuFont.bold());
        rar.setTextColor(rc);
        rar.setGravity(Gravity.CENTER);
        col.addView(rar);
        TextView name = new TextView(this);
        name.setText(item == null ? L.t("У вас уже є всі прикраси")
                : ("frame".equals(kind) ? L.t("Рамка") + " «" + ProfileDecor.frameLabel(id) + "»"
                : L.t("Ефект банера") + " «" + ProfileDecor.effectLabel(id) + "»"));
        name.setTextSize(22);
        name.setTypeface(LuFont.bold());
        name.setTextColor(0xFFFFFFFF);
        name.setGravity(Gravity.CENTER);
        name.setPadding(dp(24), dp(4), dp(24), dp(24));
        col.addView(name);

        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.CENTER);
        TextView later = pill(L.t(item == null ? "Гаразд" : "Пізніше"), false);
        later.setOnClickListener(x -> d.dismiss());
        btns.addView(later);
        if (item != null) {
            TextView use = pill(L.t("Поставити"), true);
            use.setOnClickListener(x -> {
                if ("frame".equals(kind)) draft.setFrame(id); else draft.setEffect(id);
                changed(use);
                d.dismiss();
            });
            LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-2, -2);
            ul.setMarginStart(dp(10));
            btns.addView(use, ul);
        }
        col.addView(btns);
        d.setContentView(root);
        d.show();

        if (DesignConcept.motion()) {
            root.setAlpha(0f);
            root.animate().alpha(1f).setDuration(Motion.NORMAL).start();
            glow.setScaleX(0.2f);
            glow.setScaleY(0.2f);
            glow.animate().scaleX(1f).scaleY(1f).setDuration(Motion.SLOW + 300).setInterpolator(Motion.DECEL).start();
            preview.setScaleX(0.3f);
            preview.setScaleY(0.3f);
            preview.setAlpha(0f);
            preview.animate().scaleX(1f).scaleY(1f).alpha(1f).setStartDelay(160).setDuration(Motion.SLOW + 120)
                    .setInterpolator(new OvershootInterpolator(1.6f)).start();
            for (View v : new View[]{rar, name, btns}) {
                v.setAlpha(0f);
                v.setTranslationY(dp(12));
                v.animate().alpha(1f).translationY(0).setStartDelay(380).setDuration(Motion.NORMAL).setInterpolator(Motion.DECEL).start();
            }
        }
        root.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
    }

    private TextView pill(String text, boolean primary) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(15);
        t.setTypeface(LuFont.semibold());
        t.setTextColor(0xFFFFFFFF);
        t.setPadding(dp(22), dp(12), dp(22), dp(12));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(24));
        g.setColor(primary ? p.accent : 0x33FFFFFF);
        t.setBackground(g);
        return t;
    }

    private void loadStories() {
        StoryRepository.feed(new StoryRepository.FeedCallback() {
            @Override public void onFeed(@NonNull List<StoryRepository.StoryUser> users) {
                if (isDestroyed()) return;
                storiesLoaded = true;
                storiesOff = false;
                mine = null;
                for (StoryRepository.StoryUser u : users) if (u.me) { mine = u; break; }
                renderStories();
                bindStoryRing();
            }
            @Override public void onError(@NonNull String message, boolean notDeployed) {
                if (isDestroyed()) return;
                storiesLoaded = true;
                storiesOff = notDeployed;
                renderStories();
            }
        });
    }

    private String fullName() {
        if (me == null) return "";
        String f = EdgeClient.str(me, "firstName"), l = EdgeClient.str(me, "lastName");
        return ((f != null ? f : "") + " " + (l != null ? l : "")).trim();
    }

    private int[] palette() { return ProfileDecor.palette(draft, me != null ? EdgeClient.str(me, "aura_color") : null); }

    // Шапка

    private void buildHero() {
        bannerBox = new FrameLayout(this);
        banner = new ImageView(this);
        banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bannerBox.addView(banner, new FrameLayout.LayoutParams(-1, -1));
        bannerFx = new BannerEffectView(this);
        bannerBox.addView(bannerFx, new FrameLayout.LayoutParams(-1, -1));
        scrim = new View(this); // під значками стану — легке затемнення (на темному банері)
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x55000000, 0x00000000}));
        bannerBox.addView(scrim, new FrameLayout.LayoutParams(-1, dp(96)));
        col.addView(bannerBox, new LinearLayout.LayoutParams(-1, dp(170)));

        // фото заходить на банер; праворуч — дії
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.BOTTOM);
        row.setClipChildren(false);
        row.setPadding(dp(10), 0, dp(16), 0);
        row.setElevation(dp(1)); // над банером
        FrameLayout block = new FrameLayout(this);
        block.setClipChildren(false);
        storyRing = new View(this);
        storyRing.setVisibility(View.GONE);
        block.addView(storyRing, new FrameLayout.LayoutParams(dp(98), dp(98), Gravity.CENTER));
        View disc = new View(this); // підкладка кольору сторінки — фото «вирізане» з банера
        GradientDrawable dg = new GradientDrawable();
        dg.setCornerRadius(dp(28)); // v3: аватари — заокруглені квадрати (кут 30%)
        dg.setColor(pageBg);
        disc.setBackground(dg);
        block.addView(disc, new FrameLayout.LayoutParams(dp(92), dp(92), Gravity.CENTER));
        avatar = new ImageView(this);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable oval = new GradientDrawable();
        oval.setCornerRadius(dp(25));
        oval.setColor(p.card);
        avatar.setBackground(oval);
        avatar.setClipToOutline(true);
        block.addView(avatar, new FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER));
        letter = new TextView(this);
        letter.setTextColor(Color.WHITE);
        letter.setTextSize(32);
        letter.setTypeface(LuFont.bold());
        letter.setGravity(Gravity.CENTER);
        block.addView(letter, new FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER));
        frame = new ProfileFrameView(this);
        frame.setRingInset(dp(10));
        block.addView(frame, new FrameLayout.LayoutParams(dp(112), dp(112), Gravity.CENTER));
        block.setOnClickListener(v -> {
            if (mine != null && !mine.stories.isEmpty()) openStory(0);
            else openEdit();
        });
        row.addView(block, new LinearLayout.LayoutParams(dp(112), dp(112)));
        row.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));
        row.addView(pillButton(L.t("Історія"), R.drawable.lu_ic_plus, false, v -> pickStory()), pillLp(0));
        row.addView(pillButton(L.t("Редагувати"), R.drawable.lu_ic_pencil, true, v -> openEdit()), pillLp(dp(8)));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = -dp(56); // фото наполовину на банері: зсуваємо весь рядок, а не лише фото (інакше банер його обрізає)
        col.addView(row, rowLp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(20), dp(4), dp(20), 0);
        nameView = new TextView(this);
        nameView.setTextSize(27);
        nameView.setTextColor(p.ink);
        nameView.setTypeface(LuFont.extrabold());
        nameView.setLetterSpacing(-0.01f);
        info.addView(nameView, new LinearLayout.LayoutParams(-2, -2));

        tagView = new TextView(this);
        tagView.setTextSize(14);
        tagView.setTypeface(LuFont.semibold());
        tagView.setGravity(Gravity.CENTER_VERTICAL);
        tagView.setCompoundDrawablePadding(dp(6));
        tagView.setPadding(dp(12), 0, dp(10), 0);
        tagView.setVisibility(View.GONE);
        tagView.setOnClickListener(v -> copyTag());
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(-2, dp(30));
        tl.topMargin = dp(8);
        info.addView(tagView, tl);

        aboutView = new TextView(this);
        aboutView.setTextSize(15);
        aboutView.setTypeface(LuFont.regular());
        aboutView.setLineSpacing(dp(2), 1f);
        aboutView.setOnClickListener(v -> openEdit());
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(-1, -2);
        al.topMargin = dp(12);
        info.addView(aboutView, al);

        linksScroll = new HorizontalScrollView(this);
        linksScroll.setHorizontalScrollBarEnabled(false);
        linksScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        linksRow = new LinearLayout(this);
        linksScroll.addView(linksRow);
        linksScroll.setVisibility(View.GONE);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, -2);
        ll.topMargin = dp(12);
        info.addView(linksScroll, ll);
        col.addView(info, new LinearLayout.LayoutParams(-1, -2));
    }

    private void bindHero() {
        if (isDestroyed()) return;
        String nm = fullName();
        int[] pal = palette();
        ProfileDecor.decorateName(nameView, nm.isEmpty() ? L.t("Завантаження…") : nm, draft, premium, LuFont.extrabold(), p.ink);
        ProfileDecor.decorateName(miniName, nm, draft, premium, LuFont.bold(), p.ink);

        String b = me != null ? EdgeClient.str(me, "banner_url") : null;
        if (b != null && !b.isEmpty()) {
            bannerLight = !p.dark && !"none".equals(draft.effect());
            Glide.with(this).load(b).centerCrop().disallowHardwareConfig() // щоб прочитати яскравість
                    .listener(new RequestListener<Drawable>() {
                        @Override public boolean onLoadFailed(GlideException e, Object m,
                                @NonNull Target<Drawable> t, boolean f) { return false; }
                        @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                                Target<Drawable> t,
                                @NonNull DataSource s, boolean f) {
                            // світле фото банера — темні значки стану (як на сторінці), інакше світлі
                            bannerLight = topIsLight(r) || (!p.dark && !"none".equals(draft.effect()));
                            if (mini.getTag() == null || !(boolean) mini.getTag()) setStatusIcons(true);
                            return false;
                        }
                    }).into(banner);
        } else {
            banner.setImageDrawable(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1]}));
            bannerLight = ColorUtils.calculateLuminance(pal[0]) > 0.5
                    && ColorUtils.calculateLuminance(pal[1]) > 0.5;
        }
        // з ефектом банер майже білий угорі — значки стану темні, як на сторінці
        if (!"none".equals(draft.effect())) bannerLight = bannerLight || !p.dark; // ефекти банера світлять його верх
        if (mini.getTag() == null || !(boolean) mini.getTag()) setStatusIcons(true);
        bannerFx.setEffect(draft.effect(), pal[0], pal[1]);
        frame.setFrame(draft.frame(), pal[0], pal[1]);

        String url = me != null ? EdgeClient.str(me, "avatar_url") : null;
        bindAvatar(avatar, letter, url, nm);
        bindAvatar(miniAvatar, miniLetter, url, nm);

        String tag = me != null ? EdgeClient.str(me, "link_tag") : null;
        if (tag != null && !tag.isEmpty()) {
            tagView.setText("~" + tag);
            tagView.setTextColor(pal[0]);
            GradientDrawable tg = new GradientDrawable();
            tg.setCornerRadius(dp(15));
            tg.setColor((pal[0] & 0x00FFFFFF) | 0x1F000000);
            tagView.setBackground(tg);
            Drawable cp = getDrawable(R.drawable.lu_ic_copy);
            if (cp != null) {
                cp = cp.mutate();
                cp.setTint(pal[0]);
                cp.setBounds(0, 0, dp(15), dp(15));
                tagView.setCompoundDrawables(null, null, cp, null);
            }
            tagView.setVisibility(View.VISIBLE);
        } else tagView.setVisibility(View.GONE);

        String about = me != null ? EdgeClient.str(me, "aboutMe") : null;
        boolean has = about != null && !about.trim().isEmpty();
        aboutView.setText(has ? about.trim() : L.t("Розкажіть про себе — натисніть, щоб додати"));
        aboutView.setTextColor(has ? p.ink2 : p.hint);
        bindLinks();
        bindStoryRing();
    }

    private void bindAvatar(ImageView iv, TextView lt, String url, String nm) {
        if (iv == null) return;
        Drawable fill = DesignConcept.avatarFill(nm);
        lt.setText(nm.isEmpty() ? "" : nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase());
        if (url == null || url.isEmpty()) {
            iv.setImageDrawable(fill);
            lt.setVisibility(View.VISIBLE);
            return;
        }
        lt.setVisibility(View.VISIBLE); // літера — доки фото не завантажилось (і якщо не завантажиться)
        Glide.with(this).load(Img.avatarLarge(url)).transform(AvatarCrop.square()).placeholder(fill).error(fill)
                .listener(new RequestListener<Drawable>() {
                    @Override public boolean onLoadFailed(GlideException e, Object m,
                            @NonNull Target<Drawable> t, boolean f) { return false; }
                    @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                            Target<Drawable> t,
                            @NonNull DataSource s, boolean f) {
                        lt.setVisibility(View.GONE);
                        return false;
                    }
                }).into(iv);
    }

    /** Є історії — кільце акценту навколо фото (якщо немає рамки оформлення). */
    private void bindStoryRing() {
        if (storyRing == null) return;
        boolean has = mine != null && !mine.stories.isEmpty();
        if (!has || !"none".equals(draft.frame())) { storyRing.setVisibility(View.GONE); return; }
        int[] pal = palette();
        GradientDrawable r = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1]});
        r.setCornerRadius(dp(31));
        storyRing.setBackground(r);
        storyRing.setVisibility(View.VISIBLE);
    }

    private void bindLinks() {
        linksRow.removeAllViews();
        int[] pal = palette();
        for (ProfileStyle.Link l : draft.links) {
            TextView t = new TextView(this);
            t.setText(l.title);
            t.setTextSize(13.5f);
            t.setTypeface(LuFont.semibold());
            t.setTextColor(p.ink);
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setPadding(dp(10), 0, dp(14), 0);
            t.setCompoundDrawablePadding(dp(6));
            Drawable ic = getDrawable(R.drawable.lu_ic_link);
            if (ic != null) {
                ic = ic.mutate();
                ic.setTint(pal[0]);
                ic.setBounds(0, 0, dp(16), dp(16));
                t.setCompoundDrawables(ic, null, null, null);
            }
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(16));
            g.setColor(cell);
            g.setStroke(dp(1), p.line);
            t.setBackground(g);
            String url = l.url;
            t.setOnClickListener(v -> {
                SafeLinks.open(this, url);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(32));
            lp.setMarginEnd(dp(8));
            linksRow.addView(t, lp);
        }
        linksScroll.setVisibility(draft.links.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void copyTag() {
        String tag = me != null ? EdgeClient.str(me, "link_tag") : null;
        if (tag == null) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("tag", "~" + tag));
        Toast.makeText(this, L.t("Тег скопійовано"), Toast.LENGTH_SHORT).show();
    }

    private void openEdit() {
        Intent i = new Intent(this, SettingsActivity.class);
        i.putExtra("lu_open_page", "edit");
        i.putExtra("lu_only_page", true); // лише сторінка редагування: «назад» — одразу у вкладку «Профіль»
        startActivity(i);
        ConceptTabBar.crossfade(this, true);
    }

    // Згорнута шапка

    private void buildMini() {
        mini = new LinearLayout(this);
        mini.setOrientation(LinearLayout.HORIZONTAL);
        mini.setGravity(Gravity.CENTER_VERTICAL);
        mini.setBackgroundColor(pageBg);
        mini.setElevation(dp(2));
        mini.setAlpha(0f);
        mini.setVisibility(View.INVISIBLE);
        FrameLayout av = new FrameLayout(this);
        miniAvatar = new ImageView(this);
        miniAvatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable o = new GradientDrawable();
        o.setCornerRadius(dp(10));
        o.setColor(p.card);
        miniAvatar.setBackground(o);
        miniAvatar.setClipToOutline(true);
        av.addView(miniAvatar, new FrameLayout.LayoutParams(-1, -1));
        miniLetter = new TextView(this);
        miniLetter.setTextColor(Color.WHITE);
        miniLetter.setTextSize(14);
        miniLetter.setTypeface(LuFont.bold());
        miniLetter.setGravity(Gravity.CENTER);
        av.addView(miniLetter, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(dp(34), dp(34));
        al.setMarginStart(dp(18));
        mini.addView(av, al);
        miniName = new TextView(this);
        miniName.setTextSize(17);
        miniName.setTextColor(p.ink);
        miniName.setSingleLine(true);
        miniName.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
        nl.setMarginStart(dp(12));
        nl.setMarginEnd(dp(18));
        mini.addView(miniName, nl);
        mini.setOnClickListener(v -> scroll.smoothScrollTo(0, 0));
        page.addView(mini, new FrameLayout.LayoutParams(-1, dp(56), Gravity.TOP));
    }

    private void onScrolled() {
        if (mini == null) return;
        int y = scroll.getScrollY();
        int threshold = bannerBox.getHeight() - mini.getHeight() + dp(40);
        boolean show = y > threshold;
        float target = show ? 1f : 0f;
        if (show) mini.setVisibility(View.VISIBLE);
        if (mini.getTag() == null || (boolean) mini.getTag() != show) {
            mini.setTag(show);
            mini.animate().cancel();
            mini.animate().alpha(target).setDuration(Motion.FAST).setInterpolator(Motion.EASE)
                    .withEndAction(() -> { if (!show) mini.setVisibility(View.INVISIBLE); }).start();
            setStatusIcons(!show);
        }
    }

    /** Верхня смуга картинки світла (середня яскравість вище половини)? */
    private static boolean topIsLight(Drawable d) {
        Bitmap bm = d instanceof BitmapDrawable ? ((BitmapDrawable) d).getBitmap()
                : d instanceof GifDrawable ? ((GifDrawable) d).getFirstFrame() : null;
        if (bm == null || bm.isRecycled() || bm.getWidth() == 0) return false;
        int w = bm.getWidth(), h = Math.max(1, bm.getHeight() / 4);
        double sum = 0;
        int n = 0;
        if (bm.getConfig() == Bitmap.Config.HARDWARE) return false;
        for (int y = 0; y < h; y += Math.max(1, h / 6))
            for (int x = 0; x < w; x += Math.max(1, w / 12)) {
                sum += ColorUtils.calculateLuminance(bm.getPixel(x, y) | 0xFF000000);
                n++;
            }
        return n > 0 && sum / n > 0.5;
    }

    /** На банері — світлі значки стану; на згорнутій шапці — як у темі. */
    private void setStatusIcons(boolean overBanner) {
        boolean light = overBanner ? !bannerLight : p.dark;
        if (scrim != null) scrim.setVisibility(bannerLight ? View.GONE : View.VISIBLE);
        if (light == lightIcons && resumedOnce && scrimSet) return; // (вуаль уже оновили вище)
        scrimSet = true;
        lightIcons = light;
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightStatusBars(!light);
        WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView()).setAppearanceLightNavigationBars(!p.dark);
    }

    private void applyInsets() {
        ViewGroup.LayoutParams bl = bannerBox.getLayoutParams();
        bl.height = dp(150) + statusTop;
        bannerBox.setLayoutParams(bl);
        ViewGroup.LayoutParams ml = mini.getLayoutParams();
        ml.height = dp(56) + statusTop;
        mini.setLayoutParams(ml);
        mini.setPadding(0, statusTop, 0, 0);
        int bottom = dp(ConceptTabBar.HEIGHT_DP + 8 + 28) + navBottom + playerSpace;
        col.setPadding(0, 0, 0, bottom + dp(64));
        FrameLayout.LayoutParams sl = (FrameLayout.LayoutParams) saveBar.getLayoutParams();
        sl.bottomMargin = bottom - dp(14);
        saveBar.setLayoutParams(sl);
    }

    // Перемикач «Історії» / «Оформлення»

    private void buildSegments() {
        seg = new FrameLayout(this);
        GradientDrawable tg = new GradientDrawable();
        tg.setCornerRadius(dp(14));
        tg.setColor(cell);
        seg.setBackground(tg);
        seg.setPadding(dp(4), dp(4), dp(4), dp(4));
        segPill = new View(this);
        GradientDrawable pg = new GradientDrawable();
        pg.setCornerRadius(dp(11));
        pg.setColor((p.accent & 0x00FFFFFF) | (p.dark ? 0x33000000 : 0x1F000000));
        segPill.setBackground(pg);
        seg.addView(segPill, new FrameLayout.LayoutParams(0, -1));
        LinearLayout row = new LinearLayout(this);
        String[] names = {L.t("Історії"), L.t("Оформлення")};
        for (int i = 0; i < 2; i++) {
            TextView t = new TextView(this);
            t.setText(names[i]);
            t.setTextSize(15);
            t.setGravity(Gravity.CENTER);
            final int idx = i;
            t.setOnClickListener(v -> showSegment(idx, true));
            segLabels[i] = t;
            row.addView(t, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        seg.addView(row, new FrameLayout.LayoutParams(-1, -1));
        seg.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> placePill(false));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46));
        lp.setMargins(dp(16), dp(22), dp(16), dp(14));
        col.addView(seg, lp);
        paintSegments();
    }

    private void placePill(boolean animate) {
        int inner = seg.getWidth() - seg.getPaddingLeft() - seg.getPaddingRight();
        if (inner <= 0) return;
        int w = inner / 2;
        ViewGroup.LayoutParams lp = segPill.getLayoutParams();
        if (lp.width != w) {
            lp.width = w;
            segPill.setLayoutParams(lp);
        }
        float x = segSel * w;
        if (animate && DesignConcept.motion())
            segPill.animate().translationX(x).setDuration(Motion.SLOW).setInterpolator(Motion.POP).start();
        else segPill.setTranslationX(x);
    }

    private void paintSegments() {
        for (int i = 0; i < 2; i++) {
            boolean on = i == segSel;
            segLabels[i].setTextColor(on ? p.accent : p.ink2);
            segLabels[i].setTypeface(on ? LuFont.bold() : LuFont.semibold());
        }
    }

    private void showSegment(int idx, boolean animate) {
        if (idx == segSel) return;
        int dir = idx > segSel ? 1 : -1;
        segSel = idx;
        paintSegments();
        placePill(animate);
        View in = idx == STORIES ? storiesPanel : stylePanel;
        View out = idx == STORIES ? stylePanel : storiesPanel;
        out.animate().cancel();
        out.setVisibility(View.GONE);
        out.setTranslationX(0f);
        out.setAlpha(1f);
        in.setVisibility(View.VISIBLE);
        if (animate && DesignConcept.motion()) { // список їде з боку вибраного пункту
            in.setAlpha(0f);
            in.setTranslationX(dir * dp(24));
            in.animate().alpha(1f).translationX(0f).setDuration(Motion.SLOW).setInterpolator(Motion.DECEL).start();
        }
    }

    // Історії

    private void renderStories() {
        storiesPanel.removeAllViews();
        if (!storiesLoaded) {
            storiesPanel.addView(note(L.t("Завантаження…")));
            return;
        }
        if (storiesOff) {
            storiesPanel.addView(note(L.t("Історії ще не ввімкнені на сервері")));
            return;
        }
        List<StoryRepository.Story> list = mine != null ? mine.stories : new ArrayList<>();
        if (list.isEmpty()) {
            LinearLayout empty = card();
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(dp(24), dp(26), dp(24), dp(22));
            TextView h = new TextView(this);
            h.setText(L.t("Зараз історій немає"));
            h.setTextSize(17);
            h.setTypeface(LuFont.bold());
            h.setTextColor(p.ink);
            h.setGravity(Gravity.CENTER);
            empty.addView(h);
            TextView s = new TextView(this);
            s.setText(L.t("Фото чи відео в історії бачать ваші контакти протягом 24 годин."));
            s.setTextSize(14);
            s.setTextColor(p.ink2);
            s.setGravity(Gravity.CENTER);
            s.setTypeface(LuFont.regular());
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-2, -2);
            sl.topMargin = dp(6);
            empty.addView(s, sl);
            TextView add = pillButton(L.t("Додати історію"), R.drawable.lu_ic_plus, true, v -> pickStory());
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-2, dp(40));
            bl.topMargin = dp(16);
            empty.addView(add, bl);
            storiesPanel.addView(empty, cardLp());
            return;
        }
        int cols = 3, gap = dp(8);
        int width = getResources().getDisplayMetrics().widthPixels - dp(32);
        int tw = (width - gap * (cols - 1)) / cols, th = Math.round(tw * 16f / 9f);
        List<View> tiles = new ArrayList<>();
        tiles.add(addTile(tw, th));
        for (int i = 0; i < list.size(); i++) tiles.add(storyTile(list.get(i), i, tw, th));
        LinearLayout row = null;
        for (int i = 0; i < tiles.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, th);
                rl.setMargins(dp(16), i == 0 ? 0 : gap, dp(16), 0);
                storiesPanel.addView(row, rl);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(tw, th);
            if (i % cols != 0) lp.setMarginStart(gap);
            row.addView(tiles.get(i), lp);
            if (DesignConcept.motion()) { // плитки з'являються по черзі
                View t = tiles.get(i);
                t.setAlpha(0f);
                t.setScaleX(0.94f);
                t.setScaleY(0.94f);
                t.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(30L * i).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
            }
        }
        TextView n = note(L.t("Історія зникає через 24 години після публікації. Хто її переглянув, бачите лише ви."));
        storiesPanel.addView(n);
    }

    private View addTile(int w, int h) {
        FrameLayout t = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(cell);
        g.setStroke(dp(1.2f), (p.accent & 0x00FFFFFF) | 0x66000000, dp(5), dp(4));
        t.setBackground(g);
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        ImageView plus = new ImageView(this);
        plus.setImageResource(R.drawable.lu_ic_plus);
        plus.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        plus.setPadding(dp(9), dp(9), dp(9), dp(9));
        GradientDrawable pc = new GradientDrawable();
        pc.setShape(GradientDrawable.OVAL);
        pc.setColor(p.accent);
        plus.setBackground(pc);
        c.addView(plus, new LinearLayout.LayoutParams(dp(40), dp(40)));
        TextView l = new TextView(this);
        l.setText(L.t("Нова історія"));
        l.setTextSize(13);
        l.setTypeface(LuFont.semibold());
        l.setTextColor(p.accent);
        l.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
        ll.topMargin = dp(8);
        c.addView(l, ll);
        t.addView(c, new FrameLayout.LayoutParams(-1, -1));
        t.setOnClickListener(v -> pickStory());
        return t;
    }

    private View storyTile(StoryRepository.Story s, int index, int w, int h) {
        FrameLayout t = new FrameLayout(this);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(p.card);
        t.setBackground(g);
        t.setClipToOutline(true);
        ImageView img = new ImageView(this);
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        t.addView(img, new FrameLayout.LayoutParams(-1, -1));
        if (s.mediaUrl != null) Glide.with(this).load(s.mediaUrl).centerCrop().into(img);
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x40000000, 0x00000000, 0x00000000, 0x8C000000}));
        t.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        TextView left = new TextView(this);
        left.setText(timeLeft(s.createdAt));
        left.setTextSize(11.5f);
        left.setTypeface(LuFont.semibold());
        left.setTextColor(Color.WHITE);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        tl.setMargins(dp(8), dp(7), dp(8), 0);
        t.addView(left, tl);
        if (s.isVideo()) {
            ImageView play = new ImageView(this);
            play.setImageResource(R.drawable.lu_ic_play);
            play.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.TOP | Gravity.END);
            pl.setMargins(0, dp(8), dp(8), 0);
            t.addView(play, pl);
        }
        TextView views = new TextView(this);
        views.setText(String.valueOf(s.views));
        views.setTextSize(12.5f);
        views.setTypeface(LuFont.semibold());
        views.setTextColor(Color.WHITE);
        views.setGravity(Gravity.CENTER_VERTICAL);
        views.setCompoundDrawablePadding(dp(4));
        Drawable eye = getDrawable(R.drawable.lu_ic_eye);
        if (eye != null) {
            eye = eye.mutate();
            eye.setTint(Color.WHITE);
            eye.setBounds(0, 0, dp(15), dp(15));
            views.setCompoundDrawables(eye, null, null, null);
        }
        FrameLayout.LayoutParams vl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
        vl.setMargins(dp(8), 0, 0, dp(8));
        t.addView(views, vl);
        t.setContentDescription(L.t("Історія") + ", " + s.views + " " + L.t("переглядів"));
        t.setOnClickListener(v -> openStory(index));
        return t;
    }

    /** «Ще 21 год» / «Ще 40 хв» — скільки історії лишилось. */
    private static String timeLeft(String createdAt) {
        long created = parseTime(createdAt);
        if (created <= 0) return "";
        long left = created + 24L * 3600_000L - System.currentTimeMillis();
        if (left <= 0) return L.t("Зникає");
        long h = left / 3600_000L;
        return h >= 1 ? L.t("Ще") + " " + h + " " + L.t("год") : L.t("Ще") + " " + Math.max(1, left / 60_000L) + " " + L.t("хв");
    }

    private static long parseTime(String s) {
        if (s == null) return 0;
        try { return OffsetDateTime.parse(s).toInstant().toEpochMilli(); } catch (Exception ignored) { }
        try { return Instant.parse(s).toEpochMilli(); } catch (Exception ignored) { }
        return 0;
    }

    /** Мої історії, починаючи з натиснутої. */
    private void openStory(int index) {
        if (mine == null || index >= mine.stories.size()) return;
        StoryRepository.StoryUser u = new StoryRepository.StoryUser();
        u.userId = mine.userId;
        u.name = mine.name;
        u.avatarUrl = mine.avatarUrl;
        u.me = true;
        u.allSeen = true;
        u.stories.addAll(mine.stories.subList(index, mine.stories.size()));
        List<StoryRepository.StoryUser> one = new ArrayList<>();
        one.add(u);
        StoryViewer.show(this, one, 0, new StoryViewer.Host() {
            @Override public void addStory() { pickStory(); }
            @Override public void changed() { loadStories(); }
        });
    }

    private final ActivityResultLauncher<PickVisualMediaRequest> picker = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null) return;
                String mime = getContentResolver().getType(uri);
                boolean video = mime != null && mime.startsWith("video/");
                if (video) {
                    long ms = 0;
                    MediaMetadataRetriever r = new MediaMetadataRetriever();
                    try {
                        r.setDataSource(this, uri);
                        String s = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
                        if (s != null) ms = Long.parseLong(s);
                    } catch (Exception ignored) {
                    } finally {
                        try { r.release(); } catch (Exception ignored) { }
                    }
                    if (ms > StoryRepository.MAX_VIDEO_MS + 500) {
                        Toast.makeText(this, L.t("Відео в історії — до 60 секунд"), Toast.LENGTH_LONG).show();
                        return;
                    }
                }
                StoryViewer.compose(this, uri, video, (u, v, caption, done) ->
                        StoryRepository.publish(this, repo, u, v, caption, new StoryRepository.Done() {
                            @Override public void ok() { done.ok(); loadStories(); }
                            @Override public void fail(@NonNull String message) { done.fail(message); }
                        }));
            });

    private void pickStory() {
        if (storiesOff) {
            Toast.makeText(this, L.t("Історії ще не ввімкнені на сервері"), Toast.LENGTH_LONG).show();
            return;
        }
        picker.launch(new PickVisualMediaRequest.Builder()
                .setMediaType(ActivityResultContracts.PickVisualMedia.ImageAndVideo.INSTANCE).build());
    }

    // Оформлення

    private void buildStyle() {
        // ── Ім'я: колір і шрифт ──
        LinearLayout nameCard = section(L.t("Оформлення імені"), L.t("Колір і шрифт, яким ваше ім'я бачать інші."));
        LinearLayout grads = hrow(nameCard);
        List<View> gradViews = new ArrayList<>();
        for (int i = -1; i < GRADIENTS.length; i++) {
            final int idx = i;
            View v = i < 0 ? plainSwatch() : swatch(GRADIENTS[i][0], GRADIENTS[i][1]);
            v.setOnClickListener(x -> {
                if (idx < 0) { draft.gradientFrom = null; draft.gradientTo = null; }
                else { draft.gradientFrom = GRADIENTS[idx][0]; draft.gradientTo = GRADIENTS[idx][1]; }
                changed(x);
            });
            gradViews.add(v);
            grads.addView(v, swatchLp());
        }
        marks.add(() -> {
            for (int i = 0; i < gradViews.size(); i++) {
                boolean on = i == 0 ? !draft.hasGradient() : draft.hasGradient()
                        && GRADIENTS[i - 1][0].equalsIgnoreCase(draft.gradientFrom) && GRADIENTS[i - 1][1].equalsIgnoreCase(draft.gradientTo);
                markSwatch(gradViews.get(i), on);
            }
        });
        LinearLayout fonts = hrow(nameCard);
        List<TextView> fontViews = new ArrayList<>();
        for (String id : ProfileStyle.FONTS) {
            TextView t = chip(ProfileDecor.fontLabel(id));
            Typeface tf = ProfileDecor.font(this, id);
            if (tf != null) t.setTypeface(tf);
            t.setTag(id);
            t.setOnClickListener(x -> { draft.setFont(id); changed(x); });
            fontViews.add(t);
            fonts.addView(t, chipLp());
        }
        marks.add(() -> { for (TextView t : fontViews) markChip(t, t.getTag().equals(draft.font())); });

        // ── Бокси за серії ──
        LinearLayout boxCard = section(L.t("Бокси за серії"),
                L.t("Пишіть комусь 3, 7, 13 і 30 днів поспіль — за кожну сходинку бокс із прикрасою."));
        boxRow = hrow(boxCard);
        boxCount = new TextView(this);
        boxCount.setTextSize(13);
        boxCount.setTypeface(LuFont.semibold());
        boxCount.setTextColor(p.hint);
        boxCount.setPadding(dp(16), 0, dp(16), dp(8));
        boxCard.addView(boxCount);
        marks.add(this::bindBoxes);
        marks.add(() -> {
            for (Object[] o : lockViews) {
                boolean lk = locked((String) o[0]);
                ((View) o[1]).setVisibility(lk ? View.VISIBLE : View.GONE);
                ((View) o[2]).setAlpha(lk ? 0.45f : 1f);
            }
        });

        // ── Рамка фото ──
        LinearLayout frameCard = section(L.t("Рамка фото"), null);
        LinearLayout frames = hrow(frameCard);
        List<View> frameViews = new ArrayList<>();
        List<ProfileFrameView> frameMinis = new ArrayList<>();
        for (String id : ProfileStyle.FRAMES) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setPadding(dp(4), dp(6), dp(4), dp(8));
            FrameLayout f = new FrameLayout(this);
            View c = new View(this);
            GradientDrawable cg = new GradientDrawable();
            cg.setCornerRadius(dp(12));
            cg.setColor(p.themed ? p.line : p.dark ? 0xFF3A3A46 : 0xFFDCDCE4);
            c.setBackground(cg);
            f.addView(c, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
            ProfileFrameView pf = new ProfileFrameView(this);
            pf.setRingInset(dp(6));
            pf.setTag(id);
            f.addView(pf, new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.CENTER));
            frameMinis.add(pf);
            View lock = lockBadge();
            f.addView(lock, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END));
            box.addView(f, new LinearLayout.LayoutParams(dp(60), dp(60)));
            TextView l = new TextView(this);
            l.setText(ProfileDecor.frameLabel(id));
            l.setTextSize(12);
            l.setGravity(Gravity.CENTER);
            rarityLabel(l, "frame:" + id);
            box.addView(l, new LinearLayout.LayoutParams(-2, -2));
            box.setTag(id);
            lockViews.add(new Object[]{"frame:" + id, lock, f});
            box.setOnClickListener(x -> {
                if (locked("frame:" + id)) { lockedHint("frame:" + id); return; }
                draft.setFrame(id);
                changed(x);
            });
            frameViews.add(box);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(76), -2);
            lp.setMarginEnd(dp(4));
            frames.addView(box, lp);
        }
        marks.add(() -> {
            int[] pal = palette();
            for (ProfileFrameView pf : frameMinis) pf.setFrame((String) pf.getTag(), pal[0], pal[1]);
            for (View b : frameViews) markTile(b, b.getTag().equals(draft.frame()));
        });

        // ── Банер ──
        LinearLayout fxCard = section(L.t("Ефект банера"), L.t("Фото банера міняється в «Редагувати»."));
        LinearLayout fxRow = hrow(fxCard);
        List<View> fxViews = new ArrayList<>();
        List<View[]> fxParts = new ArrayList<>();
        for (String id : ProfileStyle.EFFECTS) {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setPadding(dp(4), dp(4), dp(4), dp(8));
            FrameLayout f = new FrameLayout(this);
            f.setClipToOutline(true);
            View bg = new View(this);
            f.addView(bg, new FrameLayout.LayoutParams(-1, -1));
            BannerEffectView fx = new BannerEffectView(this);
            f.addView(fx, new FrameLayout.LayoutParams(-1, -1));
            GradientDrawable clip = new GradientDrawable();
            clip.setCornerRadius(dp(12));
            clip.setColor(p.card);
            f.setBackground(clip);
            View lock = lockBadge();
            FrameLayout.LayoutParams klp = new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.TOP | Gravity.END);
            klp.setMargins(0, dp(4), dp(4), 0);
            f.addView(lock, klp);
            box.addView(f, new LinearLayout.LayoutParams(dp(92), dp(56)));
            TextView l = new TextView(this);
            l.setText(ProfileDecor.effectLabel(id));
            l.setTextSize(12);
            l.setGravity(Gravity.CENTER);
            rarityLabel(l, "effect:" + id);
            LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-2, -2);
            ll.topMargin = dp(6);
            box.addView(l, ll);
            box.setTag(id);
            lockViews.add(new Object[]{"effect:" + id, lock, f});
            box.setOnClickListener(x -> {
                if (locked("effect:" + id)) { lockedHint("effect:" + id); return; }
                draft.setEffect(id);
                changed(x);
            });
            fxViews.add(box);
            fxParts.add(new View[]{bg, fx});
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
            lp.setMarginEnd(dp(4));
            fxRow.addView(box, lp);
        }
        marks.add(() -> {
            int[] pal = palette();
            for (int i = 0; i < fxViews.size(); i++) {
                View[] parts = fxParts.get(i);
                parts[0].setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{pal[0], pal[1]}));
                ((BannerEffectView) parts[1]).setEffect((String) fxViews.get(i).getTag(), pal[0], pal[1]);
                markTile(fxViews.get(i), fxViews.get(i).getTag().equals(draft.effect()));
            }
        });

        // ── Акцент ──
        LinearLayout accCard = section(L.t("Колір профілю"), L.t("Рамка, банер без фото і тег — у цьому кольорі, якщо ім'я без градієнта."));
        LinearLayout accRow = hrow(accCard);
        List<View> accViews = new ArrayList<>();
        for (int i = -1; i < ACCENTS.length; i++) {
            final int idx = i;
            View v = i < 0 ? plainSwatch() : swatch(ACCENTS[i], ACCENTS[i]);
            v.setOnClickListener(x -> { draft.accent = idx < 0 ? null : ACCENTS[idx]; changed(x); });
            accViews.add(v);
            accRow.addView(v, swatchLp());
        }
        marks.add(() -> {
            for (int i = 0; i < accViews.size(); i++)
                markSwatch(accViews.get(i), i == 0 ? draft.accent == null : ACCENTS[i - 1].equalsIgnoreCase(draft.accent));
        });

        // ── Емодзі-статус ──
        LinearLayout emoCard = section(L.t("Статус біля імені"), null);
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(7);
        grid.setPadding(dp(10), 0, dp(10), dp(10));
        emoCard.addView(grid);
        List<String> emojis = new ArrayList<>();
        emojis.add(null);
        emojis.addAll(LuVector.statusChoices(this));
        List<TextView> emoViews = new ArrayList<>();
        int colW = (getResources().getDisplayMetrics().widthPixels - dp(32) - dp(20)) / 7;
        for (String e : emojis) {
            TextView t = new TextView(this);
            t.setGravity(Gravity.CENTER);
            Drawable vd = e == null ? null : LuVector.status(this, e, p.accent);
            if (vd != null) {
                vd.setBounds(0, 0, dp(24), dp(24));
                t.setCompoundDrawables(vd, null, null, null);
                t.setPadding((colW - dp(24)) / 2, 0, 0, 0);
            } else {
                t.setText(e == null ? "∅" : e);
                t.setTextSize(e == null ? 17 : 21);
                t.setTextColor(p.hint);
            }
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = colW;
            lp.height = dp(44);
            t.setLayoutParams(lp);
            t.setTag(e);
            t.setOnClickListener(x -> { draft.emojiStatus = e; changed(x); });
            emoViews.add(t);
            grid.addView(t);
        }
        marks.add(() -> {
            for (TextView t : emoViews) {
                boolean on = Objects.equals(t.getTag(), draft.emojiStatus);
                GradientDrawable g = new GradientDrawable();
                g.setCornerRadius(dp(12));
                g.setColor(on ? (p.accent & 0x00FFFFFF) | 0x26000000 : 0);
                t.setBackground(g);
            }
        });

        // ── Посилання ──
        linksCard = section(L.t("Посилання в профілі"), L.t("До чотирьох — показуються під іменем."));
        addLink = new TextView(this);
        addLink.setText(L.t("+ Додати посилання"));
        addLink.setTextColor(p.accent);
        addLink.setTextSize(14.5f);
        addLink.setTypeface(LuFont.semibold());
        addLink.setPadding(dp(16), dp(6), dp(16), dp(14));
        addLink.setOnClickListener(v -> {
            addLinkRow(null);
            EditText[] f = linkFields.get(linkFields.size() - 1);
            f[0].requestFocus();
        });
        linksCard.addView(addLink);

        // ── Скинути ──
        TextView reset = new TextView(this);
        reset.setText(L.t("Скинути оформлення"));
        reset.setTextColor(p.red);
        reset.setTextSize(14.5f);
        reset.setTypeface(LuFont.semibold());
        reset.setGravity(Gravity.CENTER);
        reset.setPadding(0, dp(14), 0, dp(10));
        reset.setOnClickListener(v -> {
            draft = new ProfileStyle();
            fillLinks();
            changed(null);
        });
        stylePanel.addView(reset, new LinearLayout.LayoutParams(-1, -2));

        for (Runnable m : marks) m.run();
    }

    /** Поля посилань — з чернетки. */
    private void fillLinks() {
        if (linksCard == null) return;
        for (EditText[] f : linkFields) linksCard.removeView((View) f[0].getParent());
        linkFields.clear();
        for (ProfileStyle.Link l : draft.links) addLinkRow(l);
        addLink.setVisibility(linkFields.size() >= ProfileStyle.MAX_LINKS ? View.GONE : View.VISIBLE);
    }

    private void addLinkRow(ProfileStyle.Link l) {
        if (linkFields.size() >= ProfileStyle.MAX_LINKS) return;
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), 0, dp(6), dp(8));
        LinearLayout fields = new LinearLayout(this);
        fields.setOrientation(LinearLayout.VERTICAL);
        EditText title = field(L.t("Назва, напр. GitHub"), InputType.TYPE_CLASS_TEXT, 24);
        EditText url = field("https://…", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, 200);
        fields.addView(title, new LinearLayout.LayoutParams(-1, dp(44)));
        LinearLayout.LayoutParams ul = new LinearLayout.LayoutParams(-1, dp(44));
        ul.topMargin = dp(6);
        fields.addView(url, ul);
        row.addView(fields, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView del = new ImageView(this);
        del.setImageResource(R.drawable.lu_ic_close);
        del.setImageTintList(ColorStateList.valueOf(p.hint));
        del.setPadding(dp(10), dp(10), dp(10), dp(10));
        del.setContentDescription(L.t("Прибрати посилання"));
        row.addView(del, new LinearLayout.LayoutParams(dp(40), dp(40)));
        EditText[] pair = {title, url};
        if (l != null) {
            title.setText(l.title);
            url.setText(l.url);
        }
        TextWatcher w = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { linksFromFields(); }
        };
        title.addTextChangedListener(w);
        url.addTextChangedListener(w);
        del.setOnClickListener(v -> {
            linksCard.removeView(row);
            linkFields.remove(pair);
            addLink.setVisibility(View.VISIBLE);
            linksFromFields();
        });
        linkFields.add(pair);
        linksCard.addView(row, linksCard.indexOfChild(addLink));
        addLink.setVisibility(linkFields.size() >= ProfileStyle.MAX_LINKS ? View.GONE : View.VISIBLE);
    }

    private void linksFromFields() {
        draft.links.clear();
        for (EditText[] f : linkFields) {
            String t = f[0].getText().toString().trim(), u = f[1].getText().toString().trim();
            if (t.isEmpty() || u.isEmpty()) continue;
            if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
            draft.links.add(new ProfileStyle.Link(t, u));
        }
        bindLinks();
        updateSaveBar();
    }

    /** Щось вибрали: шапка й ряди — одразу, панель збереження — якщо є різниця. */
    private void changed(View tapped) {
        for (Runnable m : marks) m.run();
        bindHero();
        updateSaveBar();
        if (tapped != null && DesignConcept.motion()) {
            tapped.animate().cancel();
            tapped.setScaleX(0.9f);
            tapped.setScaleY(0.9f);
            tapped.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
        }
    }

    private boolean dirty() {
        JsonObject a = draft.toJson(), b = saved != null ? saved.toJson() : new JsonObject();
        return !a.equals(b);
    }

    // Зберегти / скасувати

    private void buildSaveBar() {
        saveBar = new LinearLayout(this);
        saveBar.setOrientation(LinearLayout.HORIZONTAL);
        saveBar.setGravity(Gravity.CENTER_VERTICAL);
        saveBar.setPadding(dp(6), dp(6), dp(6), dp(6));
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(24));
        g.setColor(cell);
        if (p.barLine != 0) g.setStroke(dp(0.7f), p.barLine);
        saveBar.setBackground(g);
        saveBar.setElevation(dp(12));
        TextView cancel = new TextView(this);
        cancel.setText(L.t("Скасувати"));
        cancel.setTextSize(15);
        cancel.setTypeface(LuFont.semibold());
        cancel.setTextColor(p.ink);
        cancel.setGravity(Gravity.CENTER);
        cancel.setOnClickListener(v -> cancelDraft());
        saveBar.addView(cancel, new LinearLayout.LayoutParams(0, dp(44), 1f));
        saveBtn = new TextView(this);
        saveBtn.setText(L.t("Зберегти"));
        saveBtn.setTextSize(15);
        saveBtn.setTypeface(LuFont.bold());
        saveBtn.setTextColor(Color.WHITE);
        saveBtn.setGravity(Gravity.CENTER);
        GradientDrawable sb = new GradientDrawable();
        sb.setCornerRadius(dp(20));
        sb.setColor(p.accent);
        saveBtn.setBackground(sb);
        saveBtn.setOnClickListener(v -> save());
        saveBar.addView(saveBtn, new LinearLayout.LayoutParams(0, dp(44), 1.4f));
        saveBar.setVisibility(View.INVISIBLE);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        lp.setMargins(dp(24), 0, dp(24), dp(100));
        page.addView(saveBar, lp);
    }

    private void updateSaveBar() {
        boolean show = dirty();
        if (show == saveShown) return;
        saveShown = show;
        saveBar.animate().cancel();
        if (show) {
            saveBar.setVisibility(View.VISIBLE);
            saveBar.setAlpha(0f);
            saveBar.setTranslationY(dp(24));
            saveBar.animate().alpha(1f).translationY(0f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
        } else {
            saveBar.animate().alpha(0f).translationY(dp(24)).setDuration(Motion.FAST).setInterpolator(Motion.ACCEL)
                    .withEndAction(() -> saveBar.setVisibility(View.INVISIBLE)).start();
        }
    }

    private void cancelDraft() {
        draft = saved != null ? saved.copy() : new ProfileStyle();
        fillLinks();
        changed(null);
    }

    private void save() {
        if (saving) return;
        if (!premium) {
            Toast.makeText(this, L.t("Зберегти оформлення можна з Premium"), Toast.LENGTH_LONG).show();
            startActivity(new Intent(this, PremiumActivity.class));
            return;
        }
        saving = true;
        saveBtn.setText(L.t("Зберігаємо…"));
        ProfileStyle st = draft.copy();
        Object payload = st.isEmpty() ? JsonNull.INSTANCE : st.toJson();
        SettingsRepository.profile("update-style", r -> {
            saving = false;
            saveBtn.setText(L.t("Зберегти"));
            saved = st.isEmpty() ? null : st;
            if (me != null) {
                if (saved == null) me.add("profile_style", JsonNull.INSTANCE);
                else me.add("profile_style", saved.toJson());
            }
            updateSaveBar();
            Toast.makeText(this, L.t("Оформлення збережено"), Toast.LENGTH_SHORT).show();
        }, err -> {
            saving = false;
            saveBtn.setText(L.t("Зберегти"));
            Toast.makeText(this, err, Toast.LENGTH_LONG).show();
        }, "style", payload);
    }

    // Дрібниці

    private LinearLayout section(String title, String sub) {
        LinearLayout c = card();
        c.setPadding(0, dp(16), 0, dp(6));
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(16);
        t.setTypeface(LuFont.bold());
        t.setTextColor(p.ink);
        t.setPadding(dp(16), 0, dp(16), 0);
        c.addView(t);
        if (sub != null) {
            TextView s = new TextView(this);
            s.setText(sub);
            s.setTextSize(13);
            s.setTextColor(p.hint);
            s.setTypeface(LuFont.regular());
            s.setPadding(dp(16), dp(3), dp(16), 0);
            c.addView(s);
        }
        stylePanel.addView(c, cardLp());
        return c;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(20));
        g.setColor(cell);
        c.setBackground(g);
        return c;
    }

    private LinearLayout.LayoutParams cardLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(16), 0, dp(16), dp(12));
        return lp;
    }

    private LinearLayout hrow(LinearLayout card) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        hs.setClipToPadding(false);
        hs.setPadding(dp(12), dp(12), dp(12), dp(8));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hs.addView(row);
        card.addView(hs, new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private View swatch(String from, String to) {
        View v = new View(this);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{ProfileDecor.parse(from, p.accent), ProfileDecor.parse(to, p.accent)});
        g.setShape(GradientDrawable.OVAL);
        v.setBackground(g);
        return v;
    }

    /** «Без кольору»: кружечок кольору тексту, перекреслений. */
    private View plainSwatch() {
        TextView v = new TextView(this);
        v.setText("Aa");
        v.setTextSize(13);
        v.setTypeface(LuFont.bold());
        v.setTextColor(p.ink);
        v.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(pageBg);
        g.setStroke(dp(1), p.line);
        v.setBackground(g);
        v.setContentDescription(L.t("Без кольору"));
        return v;
    }

    private LinearLayout.LayoutParams swatchLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
        lp.setMarginEnd(dp(12));
        return lp;
    }

    /** Вибраний кружечок — кільце навколо (через foreground, фон не чіпаємо). */
    private void markSwatch(View v, boolean on) {
        if (!on) { v.setForeground(null); return; }
        GradientDrawable r = new GradientDrawable();
        r.setShape(GradientDrawable.OVAL);
        r.setStroke(dp(2.5f), p.ink);
        LayerDrawable ld = new LayerDrawable(new Drawable[]{r});
        v.setForeground(ld);
        GradientDrawable inner = new GradientDrawable();
        inner.setShape(GradientDrawable.OVAL);
        inner.setStroke(dp(2), cell);
        ld = new LayerDrawable(new Drawable[]{r, inner});
        ld.setLayerInset(1, dp(2.5f), dp(2.5f), dp(2.5f), dp(2.5f));
        v.setForeground(ld);
    }

    private TextView chip(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(15);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(16), 0, dp(16), 0);
        return t;
    }

    private LinearLayout.LayoutParams chipLp() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(38));
        lp.setMarginEnd(dp(8));
        return lp;
    }

    private void markChip(TextView t, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(19));
        if (on) {
            g.setColor((p.accent & 0x00FFFFFF) | 0x1F000000);
            g.setStroke(dp(1.5f), p.accent);
        } else {
            g.setColor(pageBg);
        }
        t.setBackground(g);
        t.setTextColor(on ? p.accent : p.ink);
    }

    private void markTile(View box, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(14));
        g.setColor(on ? (p.accent & 0x00FFFFFF) | 0x1F000000 : 0);
        box.setBackground(g);
        if (box instanceof LinearLayout) {
            View l = ((LinearLayout) box).getChildAt(1);
            if (l instanceof TextView) {
                // рідкісні й вище — підпис кольором рідкості (ключ прикраси в тегу підпису)
                Object key = l.getTag();
                int r = key instanceof String ? ProfileStyle.rarity((String) key) : 0;
                ((TextView) l).setTextColor(on ? p.accent : r > 0 ? RARITY_COLORS[r] : p.ink2);
                ((TextView) l).setTypeface(on ? LuFont.bold() : r >= 2 ? LuFont.semibold() : LuFont.regular());
            }
        }
    }

    private EditText field(String hint, int type, int max) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setTextSize(15);
        e.setTextColor(p.ink);
        e.setHintTextColor(p.hint);
        e.setTypeface(LuFont.regular());
        e.setPadding(dp(12), 0, dp(12), 0);
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(pageBg);
        e.setBackground(g);
        return e;
    }

    private TextView pillButton(String text, int icon, boolean filled, View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(text);
        b.setTextSize(14);
        b.setTypeface(LuFont.semibold());
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), 0, dp(16), 0);
        b.setCompoundDrawablePadding(dp(6));
        int fg = filled ? Color.WHITE : p.ink;
        b.setTextColor(fg);
        Drawable ic = getDrawable(icon);
        if (ic != null) {
            ic = ic.mutate();
            ic.setTint(fg);
            ic.setBounds(0, 0, dp(16), dp(16));
            b.setCompoundDrawables(ic, null, null, null);
        }
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(18));
        if (filled) g.setColor(p.accent);
        else {
            g.setColor(cell);
            g.setStroke(dp(1), p.line);
        }
        b.setBackground(g);
        b.setOnClickListener(click);
        return b;
    }

    private LinearLayout.LayoutParams pillLp(int start) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, dp(36));
        lp.setMarginStart(start);
        lp.bottomMargin = dp(2); // нижче краю банера щонайменше на 18dp — кнопки не «прилипають» до нього
        lp.gravity = Gravity.BOTTOM;
        return lp;
    }

    private TextView note(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTextColor(p.hint);
        t.setTypeface(LuFont.regular());
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(28), dp(14), dp(28), dp(8));
        return t;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
