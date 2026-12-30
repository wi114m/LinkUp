package com.linkup.linkupmobile.ui.main;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.text.SpannableString;
import android.text.TextUtils;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.repository.StoryRepository;
import com.linkup.linkupmobile.ui.ConceptTabBar;
import com.linkup.linkupmobile.ui.adapters.ChatAdapter;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Motion;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Вкладка «Чати» тестового редизайну (лише debug, див. {@link DesignConcept}).
 *
 * <p>Старий головний (привітання, аватар у кільці, бенто-плитки, «Чекають на тебе», закріплені,
 * заголовок «Усі чати», скляна підкладка списку, сяйва) не показується зовсім — і його анімації
 * появи не запускаються. Замість нього: великий заголовок «Чати», поле пошуку, рядок «Зараз онлайн»
 * (лише коли хтось у мережі), фільтри-капсули і список. Знизу — {@link ConceptTabBar}.
 */
final class ConceptHome implements ConceptTabBar.Host {

    private final MainActivity a;
    private final DesignConcept.Pal p;
    private ConceptTabBar tabs;
    private LinearLayout onlineRow;
    private View onlineBlock;
    private LinearLayout waitingRow;
    /** Місце для оголошення чи оновлення (HomeNotice); порожнє — сховане. */
    FrameLayout notice;
    private String onlineKey;
    private boolean revealed;

    ConceptHome(MainActivity a) {
        this.a = a;
        this.p = DesignConcept.pal(a);
    }

    private int dp(float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    /** Маленький телефон (≈ iPhone SE / 360dp і вужче): трохи менші історії. */
    private boolean narrow() { return a.getResources().getConfiguration().screenWidthDp < 370; }

    /**
     * Різні екрани, як на iPhone від SE до Pro Max і на планшетах: на широких (розкладний, планшет, альбомна)
     * список не розтягується на всю ширину — колонка до 640dp по центру; тонкі роздільники між рядками, як в iOS.
     */
    private void adaptToScreen() {
        int w = a.getResources().getConfiguration().screenWidthDp;
        if (w > 680) {
            int extra = dp((w - 640) / 2f);
            for (int id : new int[]{R.id.mainContent}) {
                View v = a.findViewById(id);
                if (v != null && v.getTag(R.id.mainContent) == null) {
                    v.setTag(R.id.mainContent, Boolean.TRUE);
                    v.setPadding(v.getPaddingLeft() + extra, v.getPaddingTop(), v.getPaddingRight() + extra, v.getPaddingBottom());
                }
            }
        }
        RecyclerView rv = a.findViewById(R.id.chatsRecyclerView);
        if (rv != null && rv.getTag(R.id.chatsRecyclerView) == null) {
            rv.setTag(R.id.chatsRecyclerView, Boolean.TRUE);
            rv.addItemDecoration(new Hairlines());
        }
    }

    /** Тонкі лінії між звичайними рядками від початку тексту (як у списках iOS); закріплені — суцільним блоком без ліній. */
    private final class Hairlines extends RecyclerView.ItemDecoration {
        private final Paint paint = new Paint();
        Hairlines() {
            paint.setColor(p.line);
            paint.setStrokeWidth(Math.max(1f, a.getResources().getDisplayMetrics().density * 0.5f));
        }
        @Override public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent,
                                     @NonNull RecyclerView.State state) {
            if (!(parent.getAdapter() instanceof ChatAdapter)) return;
            ChatAdapter ad = (ChatAdapter) parent.getAdapter();
            boolean rtl = parent.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View ch = parent.getChildAt(i);
                int pos = parent.getChildAdapterPosition(ch);
                Chat cur = ad.itemAt(pos), next = ad.itemAt(pos + 1);
                if (cur == null || next == null || cur.isPinned() || next.isPinned()) continue;
                View text = ch.findViewById(R.id.textContainer);
                int start = text != null ? text.getLeft() : dp(78);
                float y = ch.getBottom() + ch.getTranslationY() - paint.getStrokeWidth() / 2f;
                float x0 = rtl ? ch.getLeft() : ch.getLeft() + start, x1 = rtl ? ch.getRight() - start : ch.getRight();
                paint.setAlpha(Math.round(255 * ch.getAlpha()));
                c.drawLine(x0 + ch.getTranslationX(), y, x1 + ch.getTranslationX(), y, paint);
            }
        }
    }

    void install() {
        // ── старий головний — повністю геть ──
        for (int id : new int[]{R.id.headerBlock, R.id.bentoGrid, R.id.tileSearch, R.id.waitingStrip, R.id.pinnedBlock,
                R.id.glowTop, R.id.glowBottom, R.id.compactBar}) {
            View v = a.findViewById(id);
            if (v != null) v.setVisibility(View.GONE);
        }
        View title = a.findViewById(R.id.textScreenTitle);
        if (title != null && title.getParent() instanceof View) ((View) title.getParent()).setVisibility(View.GONE);
        View root = a.findViewById(R.id.mainRootLayout);
        if (root != null) root.setBackgroundColor(p.bg);
        // старий фон (аврора / сіре тло з дудлами) лежить поверх кореня — у світлій темі поле пошуку й фільтри зливались з ним
        View luBg = a.findViewById(R.id.luBackground);
        if (luBg != null) luBg.setBackgroundColor(p.bg);
        View doodles = a.findViewById(R.id.luDoodles);
        if (doodles != null) doodles.setVisibility(View.GONE);
        View sheet = a.findViewById(R.id.listSheet);
        if (sheet != null) { sheet.setBackground(null); sheet.setElevation(0f); sheet.setPadding(0, sheet.getPaddingTop(), 0, sheet.getPaddingBottom()); }
        styleChips();
        adaptToScreen();
        View so = a.findViewById(R.id.searchOverlay);
        if (so != null) so.setBackgroundColor(p.bg); // v3: пошук і «Контакти» — суцільний екран, без напівпрозорого шару над списком

        // ── новий верх: «Чати», пошук, «чекають», «Зараз онлайн» ──
        LinearLayout content = a.findViewById(R.id.mainContent);
        if (content != null) {
            LinearLayout top = new LinearLayout(a);
            top.setOrientation(LinearLayout.VERTICAL);
            top.addView(headerRow(), new LinearLayout.LayoutParams(-1, dp(44)));
            notice = new FrameLayout(a);
            notice.setVisibility(View.GONE);
            LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-1, -2);
            nl.topMargin = dp(8);
            top.addView(notice, nl);


            LinearLayout block = new LinearLayout(a);
            block.setOrientation(LinearLayout.VERTICAL);
            block.setPadding(0, dp(6), 0, dp(4));
            block.setContentDescription(L.t("Зараз онлайн"));
            HorizontalScrollView hs = new HorizontalScrollView(a);
            hs.setHorizontalScrollBarEnabled(false);
            onlineRow = new LinearLayout(a);
            onlineRow.setOrientation(LinearLayout.HORIZONTAL);
            hs.addView(onlineRow);
            block.addView(hs, new LinearLayout.LayoutParams(-1, -2));
            block.setVisibility(View.GONE); // зʼявляється з першими даними (історії або недавні)
            onlineBlock = block;
            top.addView(block);
            LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2); // висота від шрифту (≥ 36dp) — великий шрифт у системі не обрізається
            sl.topMargin = dp(8);
            top.addView(searchField(), sl); // як на макеті: аватари, під ними пошук, далі фільтри
            waitingRow = waitingCell(); // «чекають на відповідь» — під пошуком, тихіше
            LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(-1, dp(40));
            wl.topMargin = dp(8);
            top.addView(waitingRow, wl);

            int at = 0;
            View header = a.findViewById(R.id.headerBlock);
            if (header != null && header.getParent() == content) at = content.indexOfChild(header) + 1;
            content.addView(top, at, new LinearLayout.LayoutParams(-1, -2));
        }

        tabs = ConceptTabBar.attach(a, ConceptTabBar.CHATS, this);
    }

    // Вкладки

    @Override public void onTab(int tab) {
        if (tab == ConceptTabBar.SEARCH) { contactsMode = true; a.conceptOpenContacts(); } // вкладка «Контакти» — люди
        else if (tab == ConceptTabBar.CHATS) a.conceptCloseSearch();
        else if (tab == ConceptTabBar.SETTINGS) a.conceptOpenSettings();
        else if (tab == ConceptTabBar.PROFILE) a.conceptOpenProfile();
    }

    @Override public void onReselect(int tab) {
        if (tab == ConceptTabBar.CHATS) a.conceptScrollTop();
    }

    @Override public void onCompose() { clickIfPresent(R.id.btnNewChat); }

    /** «Профіль» — картка мого профілю (редагування, оформлення, налаштування); вкладка не змінюється. */
    @Override public void onProfile(View anchor) { a.conceptOpenProfile(); }

    /** «+» — меню створення відкривається над самою кнопкою. */
    @Override public void onCompose(View anchor) { a.conceptCompose(anchor); }

    private View composeBtn;

    View composeButton() { return composeBtn; }

    /** v3: шапка — заголовок по центру, праворуч «написати» (меню створення). */
    private View headerRow() {
        FrameLayout row = new FrameLayout(a);
        TextView title = new TextView(a);
        title.setText(L.t("Чати"));
        title.setTextSize(17f);
        title.setTypeface(LuFont.bold());
        title.setTextColor(p.ink);
        titleView = title;
        row.addView(title, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        // «Змін.» — як на макеті: сіра пігулка зліва; вмикає вибір кількох чатів
        TextView edit = new TextView(a);
        edit.setText(L.t("Змін."));
        edit.setTextSize(14f);
        edit.setTypeface(LuFont.semibold());
        edit.setTextColor(p.ink);
        edit.setGravity(Gravity.CENTER);
        edit.setPadding(dp(12), 0, dp(12), 0);
        GradientDrawable eb = new GradientDrawable();
        eb.setCornerRadius(dp(16));
        eb.setColor(p.card);
        edit.setBackground(eb);
        edit.setOnClickListener(v -> a.conceptToggleEdit());
        editBtn = edit;
        row.addView(edit, new FrameLayout.LayoutParams(-2, dp(32), Gravity.START | Gravity.CENTER_VERTICAL));
        ImageView b = new ImageView(a);
        b.setImageResource(R.drawable.lu_ic_pencil);
        b.setImageTintList(ColorStateList.valueOf(p.ink));
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(9));
        bg.setColor(p.card);
        b.setBackground(bg);
        b.setContentDescription(L.t("Новий чат"));
        b.setOnClickListener(v -> a.conceptCompose(v));
        composeBtn = b;
        row.addView(b, new FrameLayout.LayoutParams(dp(32), dp(32), Gravity.END | Gravity.CENTER_VERTICAL));
        return row;
    }

    /** Пошук відкрили / закрили (будь-яким шляхом — вкладкою, «назад», «Скасувати», результатом). */
    void onSearchShown(boolean shown) {
        if (!shown) contactsMode = false;
        // пошук із поля вгорі — частина «Чатів»; вибрана «Контакти» лише коли відкрили саме їх
        if (tabs != null) tabs.select(shown && contactsMode ? ConceptTabBar.SEARCH : ConceptTabBar.CHATS, true);
    }

    private boolean contactsMode;
    private TextView editBtn, titleView;

    ConceptTabBar tabBar() { return tabs; }

    /** Режим «Змін.»: заголовок — скільки вибрано, кнопка — «Готово», олівець ховається. */
    void onEditMode(boolean on, int count) {
        if (editBtn == null) return;
        editBtn.setText(on ? L.t("Готово") : L.t("Змін."));
        editBtn.setTextColor(on ? p.accent : p.ink);
        titleView.setText(!on ? L.t("Чати") : count == 0 ? L.t("Виберіть чати") : L.t("Вибрано") + ": " + count);
        if (composeBtn != null) composeBtn.setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        if (!on && tabs != null) tabs.hideActions();
    }

    /** Лічильники непрочитаних на фільтрах, як на макеті («Особисті 4»). */
    void bindChipCounts(int all, int personal, int groups, int channels) {
        setCount(R.id.chipAll, all);
        setCount(R.id.chipPrivate, personal);
        setCount(R.id.chipGroups, groups);
        setCount(R.id.chipChannels, channels);
        if (tabs != null) tabs.setUnread(all);
    }

    private void setCount(int id, int n) {
        View v = a.findViewById(id);
        if (v instanceof TextView) setCount((TextView) v, n);
    }

    void setCount(TextView t, int n) {
        Object base = t.getTag(R.id.chipAll);
        if (base == null) { base = t.getText().toString(); t.setTag(R.id.chipAll, base); }
        if (n <= 0) { t.setText((String) base); return; }
        String num = n > 99 ? "99+" : String.valueOf(n);
        SpannableString s = new SpannableString(base + "  " + num);
        int st = s.length() - num.length();
        s.setSpan(new RelativeSizeSpan(0.85f), st, s.length(), 0);
        t.setText(s);
    }

    /** Повернулись на головний: вкладка = те, що видно; виконати натиснуте в іншому вікні. */
    void onResume(boolean searchVisible) {
        int pending = ConceptTabBar.pendingTab;
        ConceptTabBar.pendingTab = -1;
        int was = ConceptTabBar.lastTab;
        boolean fromOther = was == ConceptTabBar.SETTINGS || was == ConceptTabBar.PROFILE; // повернулись з іншого вікна
        int target = pending == ConceptTabBar.SEARCH || (searchVisible && pending != ConceptTabBar.CHATS)
                ? ConceptTabBar.SEARCH : ConceptTabBar.CHATS;
        if (tabs != null) tabs.arrive(target); // пігулка їде від вкладки іншого вікна, а не стрибає
        if (fromOther) ConceptTabBar.slideIn(a, ConceptTabBar.side(was, target)); // вміст — з боку свого пункту
        if (pending == ConceptTabBar.SEARCH && !searchVisible) { contactsMode = true; a.conceptOpenContacts(); }
        else if (pending == ConceptTabBar.CHATS && searchVisible) a.conceptCloseSearch();
        if (pending == ConceptTabBar.PROFILE || ConceptTabBar.pendingProfile) {
            ConceptTabBar.pendingProfile = false;
            a.conceptOpenProfile();
        }
        if (ConceptTabBar.pendingCompose) {
            ConceptTabBar.pendingCompose = false;
            View b = composeButton();
            if (b != null) b.post(() -> a.conceptCompose(b));
        }
    }

    /** Нижній відступ: панель заходить під смужку жестів, список і пошук не ховаються під панеллю. */
    void onInsets(View content, int navBottom) {
        if (tabs != null) tabs.setBottomInset(navBottom);
        int extra = dp(ConceptTabBar.HEIGHT_DP + 12);
        if (content != null)
            content.setPadding(content.getPaddingLeft(), content.getPaddingTop(), content.getPaddingRight(),
                    content.getPaddingBottom() + extra);
        View sr = a.findViewById(R.id.searchRecyclerView);
        if (sr != null) sr.setPadding(sr.getPaddingLeft(), sr.getPaddingTop(), sr.getPaddingRight(), sr.getPaddingBottom() + extra);
    }

    /** «Чекають на тебе» — тихий рядок-комірка з лічильником замість зеленої картки. */
    void bindWaiting(int count) {
        if (waitingRow == null) return;
        boolean show = count > 0;
        if (show && waitingCount != null) waitingCount.setText(String.valueOf(count));
        if (show == (waitingRow.getVisibility() == View.VISIBLE)) return;
        waitingRow.animate().cancel();
        if (show) {
            waitingRow.setVisibility(View.VISIBLE);
            if (DesignConcept.motion()) {
                waitingRow.setAlpha(0f);
                waitingRow.animate().alpha(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
            }
        } else {
            waitingRow.setVisibility(View.GONE);
        }
    }

    private TextView waitingCount;

    private LinearLayout waitingCell() {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), 0, dp(10), 0);
        row.setBackground(DesignConcept.row(a.getResources(), 12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(p.card);
        row.setBackground(bg);
        ImageView ic = new ImageView(a);
        ic.setImageResource(R.drawable.lu_ic_hourglass);
        ic.setImageTintList(ColorStateList.valueOf(p.accent));
        row.addView(ic, new LinearLayout.LayoutParams(dp(20), dp(20)));
        TextView t = new TextView(a);
        t.setText(L.t("Чекають на відповідь"));
        t.setTextSize(14f);
        t.setTextColor(p.ink);
        t.setPadding(dp(10), 0, 0, 0);
        row.addView(t, new LinearLayout.LayoutParams(0, -2, 1f));
        waitingCount = new TextView(a);
        waitingCount.setTextSize(13f);
        waitingCount.setTypeface(LuFont.bold());
        waitingCount.setTextColor(0xFFFFFFFF);
        waitingCount.setGravity(Gravity.CENTER);
        waitingCount.setMinWidth(dp(22));
        waitingCount.setPadding(dp(7), 0, dp(7), 0);
        GradientDrawable badge = new GradientDrawable();
        badge.setCornerRadius(dp(11));
        badge.setColor(p.accent);
        waitingCount.setBackground(badge);
        row.addView(waitingCount, new LinearLayout.LayoutParams(-2, dp(22)));
        ImageView chev = new ImageView(a);
        chev.setImageResource(R.drawable.lu_ic_chevron);
        chev.setImageTintList(ColorStateList.valueOf(p.hint));
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(dp(18), dp(18));
        cl.setMarginStart(dp(6));
        row.addView(chev, cl);
        row.setVisibility(View.GONE);
        row.setContentDescription(L.t("Чекають на відповідь"));
        row.setOnClickListener(v -> clickIfPresent(R.id.waitingStrip));
        return row;
    }

    // Історії (як у Telegram)

    private List<Chat> fbOnline = new ArrayList<>(), fbRecent = new ArrayList<>();
    /** null — історій на сервері ще немає (або не завантажились): тоді рядок — «онлайн» і недавні. */
    private List<StoryRepository.StoryUser> feed;
    private String meId, meName, meAvatar;

    void bindStories(List<StoryRepository.StoryUser> feed, String meId, String meName, String meAvatar) {
        this.feed = feed;
        this.meId = meId;
        this.meName = meName;
        this.meAvatar = meAvatar;
        if (tabs != null) tabs.setMe(meName, meAvatar);
        onlineKey = null;
        render();
    }

    /** Ті самі «онлайн», що й раніше; поки історій немає — вони в рядку замість історій. */
    void bindOnline(List<Chat> online, List<Chat> recent) {
        fbOnline = new ArrayList<>(online);
        fbRecent = new ArrayList<>(recent);
        render();
    }

    private void render() {
        if (onlineBlock == null) return;
        List<Chat> online = fbOnline, recent = fbRecent;
        StringBuilder key = new StringBuilder(String.valueOf(meAvatar)).append('#');
        StoryRepository.StoryUser mine = null;
        if (feed != null) {
            for (StoryRepository.StoryUser u : feed) {
                if (u.me) mine = u;
                key.append(u.userId).append(u.allSeen).append(u.stories.size()).append(u.avatarUrl).append(';');
            }
        }
        if (feed != null && meId != null) {
            if (key.toString().equals(onlineKey)) return;
            onlineKey = key.toString();
            onlineRow.removeAllViews();
            onlineBlock.setVisibility(View.VISIBLE);
            onlineRow.addView(myStoryItem(mine));
            for (StoryRepository.StoryUser u : feed)
                if (!u.me) onlineRow.addView(storyItem(u));
            reveal();
            return;
        }
        // v3: як «історії» на макеті — спершу ті, хто в мережі (з зеленою крапкою), далі недавні співрозмовники
        List<Chat> people = new ArrayList<>(online);
        Set<String> on = new HashSet<>();
        for (Chat c : online) if (c.getPartnerId() != null) on.add(c.getPartnerId());
        for (Chat c : recent) if (people.size() < 12 && (c.getPartnerId() == null || !on.contains(c.getPartnerId()))) people.add(c);
        key = new StringBuilder();
        for (Chat c : people) key.append(c.getId()).append('|').append(c.getAvatarUrl()).append('|').append(on.contains(c.getPartnerId())).append(';');
        if (key.toString().equals(onlineKey)) return;
        onlineKey = key.toString();
        onlineRow.removeAllViews();
        onlineBlock.setVisibility(people.isEmpty() ? View.GONE : View.VISIBLE);
        if (people.isEmpty()) return;
        if (meId != null) onlineRow.addView(myStoryItem(null)); // «Моя історія» — і до того, як сервер їх підтримує
        for (Chat c : people) onlineRow.addView(onlineItem(c, on.contains(c.getPartnerId())));
        reveal();
    }

    /** Єдиний «самостійний» рух на екрані: перша поява рядка — аватарки по черзі. */
    private void reveal() {
        if (!revealed && DesignConcept.motion()) {
            for (int i = 0; i < onlineRow.getChildCount(); i++) {
                View v = onlineRow.getChildAt(i);
                v.setAlpha(0f);
                v.setTranslationY(dp(6));
                v.animate().alpha(1f).translationY(0f).setStartDelay(40L * i)
                        .setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
            }
        }
        revealed = true;
    }

    // будівельні блоки

    private View searchField() {
        LinearLayout f = new LinearLayout(a);
        f.setOrientation(LinearLayout.HORIZONTAL);
        f.setGravity(Gravity.CENTER_VERTICAL);
        f.setPadding(dp(12), dp(6), dp(12), dp(6));
        f.setMinimumHeight(dp(36));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(p.card);
        f.setBackground(bg);
        ImageView icon = new ImageView(a);
        icon.setImageResource(R.drawable.lu_ic_search);
        icon.setImageTintList(ColorStateList.valueOf(p.ink2));
        f.addView(icon, new LinearLayout.LayoutParams(dp(18), dp(18)));
        TextView hint = new TextView(a);
        hint.setText(L.t("Пошук"));
        hint.setTextSize(14f);
        hint.setTextColor(p.ink2);
        hint.setPadding(dp(8), 0, 0, 0);
        f.addView(hint);
        f.setContentDescription(L.t("Пошук"));
        f.setOnClickListener(v -> a.conceptOpenSearch());
        return f;
    }

    /** Тихий рядок-посилання: синя іконка й текст (нотатки тощо). */
    private View linkRow(int icon, String text, Runnable click) {
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(15f);
        t.setTextColor(p.accent);
        t.setTypeface(LuFont.semibold());
        Drawable d = a.getDrawable(icon);
        if (d != null) {
            d = d.mutate();
            d.setTint(p.accent);
            int s = dp(18);
            d.setBounds(0, 0, s, s);
            t.setCompoundDrawablesRelative(d, null, null, null);
            t.setCompoundDrawablePadding(dp(8));
        }
        t.setPadding(dp(4), dp(12), dp(4), 0);
        t.setOnClickListener(v -> click.run());
        return t;
    }

    /** Фільтри: сірі капсули, вибраний — синій. */
    private void styleChips() {
        ViewGroup chips = a.findViewById(R.id.filterChips);
        if (chips == null) return;
        if (chips.getParent() instanceof View) {
            View row = (View) chips.getParent();
            ViewGroup.LayoutParams lp = row.getLayoutParams();
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) lp).topMargin = dp(4);
                ((ViewGroup.MarginLayoutParams) lp).bottomMargin = dp(6);
                ((ViewGroup.MarginLayoutParams) lp).setMarginStart(0);
                row.setLayoutParams(lp);
            }
            row.setPadding(0, row.getPaddingTop(), 0, row.getPaddingBottom()); // фільтри — по одній лінії з заголовком і пошуком
        }
        chips.setPadding(0, chips.getPaddingTop(), 0, chips.getPaddingBottom());
        for (int i = 0; i < chips.getChildCount(); i++) styleChip(chips.getChildAt(i), i == 0);
    }

    /** Один фільтр у стилі редизайну (і папки, що з'являються згодом). */
    void styleChip(View c, boolean first) {
        c.setBackground(DesignConcept.chip(a.getResources()));
        c.setElevation(0f);
        if (c instanceof TextView) {
            TextView t = (TextView) c;
            t.setTextColor(new ColorStateList(new int[][]{{android.R.attr.state_activated}, {}}, new int[]{0xFFFFFFFF, p.ink}));
            t.setTypeface(LuFont.semibold());
            t.setTextSize(13f); // v3: дрібні компактні фільтри, як на макеті
            t.setMinHeight(dp(30)); // не менше 30dp, а з великим шрифтом — вище
            t.setMinimumHeight(0);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(12), 0, dp(12), 0);
        }
        ViewGroup.LayoutParams clp = c.getLayoutParams();
        if (clp != null) {
            clp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            if (clp instanceof ViewGroup.MarginLayoutParams && !first) ((ViewGroup.MarginLayoutParams) clp).setMarginStart(dp(6));
            c.setLayoutParams(clp);
        }
    }

    /** Кільце історії навколо заокругленого квадрата: непереглянуті — фіолетовий градієнт, переглянуті — тонке сіре. */
    private FrameLayout ring(boolean unseen) {
        FrameLayout f = new FrameLayout(a);
        if (unseen) {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFFB07CFF, p.accent, 0xFF4F8CFF});
            g.setCornerRadius(dp(20));
            GradientDrawable hole = new GradientDrawable();
            hole.setCornerRadius(dp(18));
            hole.setColor(p.bg);
            LayerDrawable ld = new LayerDrawable(new Drawable[]{g, hole});
            int w = dp(2.5f);
            ld.setLayerInset(1, w, w, w, w);
            f.setBackground(ld);
        } else {
            GradientDrawable g = new GradientDrawable();
            g.setCornerRadius(dp(20));
            g.setColor(0x00000000);
            g.setStroke(dp(1.5f), ColorUtils.setAlphaComponent(p.ink2, 0x80));
            f.setBackground(g);
        }
        return f;
    }

    /** Аватар 52dp із літерою (зникає, щойно фото завантажилось). */
    private View avatarSquare(String name, String url) {
        FrameLayout frame = new FrameLayout(a);
        ImageView av = new ImageView(a);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable clip = new GradientDrawable();
        clip.setCornerRadius(dp(15));
        clip.setColor(p.card);
        av.setBackground(clip);
        av.setClipToOutline(true);
        frame.addView(av, new FrameLayout.LayoutParams(-1, -1));
        TextView l = new TextView(a);
        String nm = name != null ? name.trim() : "";
        if (!nm.isEmpty()) l.setText(nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase());
        l.setTextColor(0xFFFFFFFF);
        l.setTextSize(19f);
        l.setTypeface(LuFont.semibold());
        l.setGravity(Gravity.CENTER);
        frame.addView(l, new FrameLayout.LayoutParams(-1, -1));
        Drawable fill = DesignConcept.avatarFill(name);
        if (url != null && !url.isEmpty() && !a.isFinishing() && !a.isDestroyed()) {
            Glide.with(a).load(Img.avatar(url)).transform(AvatarCrop.square()).placeholder(fill).error(fill)
                    .listener(new RequestListener<Drawable>() {
                        @Override public boolean onLoadFailed(GlideException e, Object m,
                                @NonNull Target<Drawable> t, boolean f) { return false; }
                        @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                                Target<Drawable> t,
                                @NonNull DataSource s, boolean f) { l.setVisibility(View.GONE); return false; }
                    }).into(av);
        } else {
            av.setImageDrawable(fill);
        }
        return frame;
    }

    private LinearLayout storyCell(View ringed, String label) {
        LinearLayout item = new LinearLayout(a);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setPadding(0, 0, dp(10), 0);
        int cs = narrow() ? 54 : 60;
        item.addView(ringed, new LinearLayout.LayoutParams(dp(cs), dp(cs)));
        TextView name = new TextView(a);
        name.setText(label);
        name.setTextSize(11f);
        name.setTextColor(p.ink);
        name.setMaxWidth(dp(66));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.topMargin = dp(5);
        item.addView(name, nl);
        return item;
    }

    private static String firstWord(String n) {
        n = n != null ? n.trim() : "";
        int sp = n.indexOf(' ');
        return sp > 0 ? n.substring(0, sp) : n;
    }

    /** «Моя історія»: моє фото з «+»; є історії — кільце й тап відкриває їх, «+» додає ще. */
    private View myStoryItem(StoryRepository.StoryUser mine) {
        boolean has = mine != null && !mine.stories.isEmpty();
        FrameLayout r = has ? ring(false) : new FrameLayout(a);
        r.setClipChildren(false);
        int in = has ? dp(4) : dp(4);
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(-1, -1);
        al.setMargins(in, in, in, in);
        r.addView(avatarSquare(meName, meAvatar), al);
        TextView plus = new TextView(a);
        plus.setText("+");
        plus.setTextColor(0xFFFFFFFF);
        plus.setTextSize(15f);
        plus.setTypeface(LuFont.bold());
        plus.setGravity(Gravity.CENTER);
        plus.setIncludeFontPadding(false);
        GradientDrawable pb = new GradientDrawable();
        pb.setShape(GradientDrawable.OVAL);
        pb.setColor(p.accent);
        pb.setStroke(dp(2.5f), p.bg);
        plus.setBackground(pb);
        FrameLayout.LayoutParams pl = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.END | Gravity.BOTTOM);
        pl.setMargins(0, 0, -dp(2), -dp(2));
        r.addView(plus, pl);
        plus.setContentDescription(L.t("Додати історію"));
        plus.setOnClickListener(v -> a.conceptAddStory());
        LinearLayout cell = storyCell(r, L.t("Моя історія"));
        cell.setContentDescription(L.t("Моя історія"));
        cell.setOnClickListener(v -> { if (has) a.conceptOpenStory(mine.userId); else a.conceptAddStory(); });
        cell.setOnLongClickListener(v -> { a.conceptAddStory(); return true; });
        return cell;
    }

    private View storyItem(StoryRepository.StoryUser u) {
        FrameLayout r = ring(!u.allSeen);
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(-1, -1);
        al.setMargins(dp(4), dp(4), dp(4), dp(4));
        r.addView(avatarSquare(u.name, u.avatarUrl), al);
        LinearLayout cell = storyCell(r, firstWord(u.name));
        if (u.allSeen) cell.getChildAt(1).setAlpha(0.6f);
        cell.setContentDescription(u.name + ", " + (u.allSeen ? L.t("історію переглянуто") : L.t("нова історія")));
        cell.setOnClickListener(v -> a.conceptOpenStory(u.userId));
        return cell;
    }

    /** Поки історій немає: та сама комірка 60dp, що й в історії (без кільця), щоб рядок був рівний. */
    private View onlineItem(Chat c, boolean isOnline) {
        FrameLayout r = new FrameLayout(a);
        r.setClipChildren(false);
        FrameLayout.LayoutParams al = new FrameLayout.LayoutParams(-1, -1);
        al.setMargins(dp(4), dp(4), dp(4), dp(4));
        r.addView(avatarSquare(c.getName(), c.getAvatarUrl()), al);
        if (isOnline) {
            View dot = new View(a);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(p.online);
            d.setStroke(dp(2.5f), p.bg);
            dot.setBackground(d);
            FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.END | Gravity.BOTTOM);
            dl.setMargins(0, 0, dp(1), dp(1));
            r.addView(dot, dl);
        }
        String n = c.getName() != null ? c.getName().trim() : "";
        LinearLayout cell = storyCell(r, firstWord(n));
        cell.setOnClickListener(v -> a.conceptOpenChat(c));
        cell.setContentDescription(isOnline ? n + ", " + L.t("в мережі") : n);
        return cell;
    }

    @SuppressWarnings("unused")
    private View onlineItemOld(Chat c, boolean isOnline) {
        LinearLayout item = new LinearLayout(a);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setPadding(0, 0, dp(12), 0);
        FrameLayout frame = new FrameLayout(a);
        ImageView av = new ImageView(a);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        // v3: аватари — заокруглені квадрати, як на макеті
        GradientDrawable clip = new GradientDrawable();
        clip.setCornerRadius(dp(16));
        clip.setColor(p.card);
        av.setBackground(clip);
        av.setClipToOutline(true);
        frame.addView(av, new FrameLayout.LayoutParams(dp(52), dp(52)));
        // літера поверх заглушки; зникає, щойно фото завантажилось
        TextView l = new TextView(a);
        String nm = c.getName() != null ? c.getName().trim() : "";
        if (!nm.isEmpty()) l.setText(nm.substring(0, nm.offsetByCodePoints(0, 1)).toUpperCase());
        l.setTextColor(0xFFFFFFFF);
        l.setTextSize(19f);
        l.setTypeface(LuFont.semibold());
        l.setGravity(Gravity.CENTER);
        frame.addView(l, new FrameLayout.LayoutParams(-1, -1));
        if (c.getAvatarUrl() != null && !c.getAvatarUrl().isEmpty() && !a.isFinishing() && !a.isDestroyed()) {
            Drawable fill = DesignConcept.avatarFill(c.getName());
            Glide.with(a).load(Img.avatar(c.getAvatarUrl())).transform(AvatarCrop.square())
                    .placeholder(fill).error(fill)
                    .listener(new RequestListener<Drawable>() {
                        @Override public boolean onLoadFailed(GlideException e, Object m,
                                @NonNull Target<Drawable> t, boolean f) { return false; }
                        @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m,
                                Target<Drawable> t,
                                @NonNull DataSource s, boolean f) { l.setVisibility(View.GONE); return false; }
                    }).into(av);
        } else {
            av.setImageDrawable(DesignConcept.avatarFill(c.getName()));
        }
        View dot = new View(a);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(p.online);
        d.setStroke(dp(2.5f), p.bg);
        dot.setBackground(d);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(dp(16), dp(16), Gravity.END | Gravity.BOTTOM);
        dl.setMargins(0, 0, -dp(3), -dp(3));
        frame.setClipChildren(false);
        if (isOnline) frame.addView(dot, dl);
        item.addView(frame, new LinearLayout.LayoutParams(dp(52), dp(52)));
        TextView name = new TextView(a);
        String n = c.getName() != null ? c.getName().trim() : "";
        int sp = n.indexOf(' ');
        name.setText(sp > 0 ? n.substring(0, sp) : n);
        name.setTextSize(11f);
        name.setTextColor(p.ink);
        name.setMaxWidth(dp(64));
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(-2, -2);
        nl.topMargin = dp(6);
        item.addView(name, nl);
        item.setOnClickListener(v -> a.conceptOpenChat(c));
        item.setContentDescription(isOnline ? n + ", " + L.t("в мережі") : n);
        return item;
    }

    private void clickIfPresent(int id) {
        View v = a.findViewById(id);
        if (v != null) v.performClick();
    }
}
