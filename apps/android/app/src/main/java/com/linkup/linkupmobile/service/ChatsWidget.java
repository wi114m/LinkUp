package com.linkup.linkupmobile.service;

import android.app.Application;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.util.LruCache;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import androidx.annotation.NonNull;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.CenterCrop;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.ui.adapters.ChatAdapter;
import com.linkup.linkupmobile.ui.auth.WelcomeActivity;
import com.linkup.linkupmobile.ui.main.MainActivity;
import com.linkup.linkupmobile.utils.AppLock;
import com.linkup.linkupmobile.utils.AppVisible;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LocalCache;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.SessionManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Віджет на робочий стіл: останні чати й кнопка «Мої нотатки». Показує збережений на телефоні список
 * (той самий, що головний екран малює до відповіді сервера) і оновлюється разом із ним, з пушем і раз на пів години.
 * З код-паролем чатів не показує: робочий стіл бачить кожен, хто взяв телефон.
 */
public class ChatsWidget extends AppWidgetProvider {

    private static final int MAX = 12;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Runnable soon;
    /** Своя черга: аватари можуть чекати на мережу, а кеш чатів застосунку — ні. */
    private static final ExecutorService DRAW = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean queued = new AtomicBoolean();
    private static volatile boolean force;
    /** Що вже намальовано (лише для DRAW): те саме вдруге не надсилаємо. */
    private static String drawn;

    // Оновлення

    public static void install(Application app) {
        redraw(app); // після примусової зупинки (на Xiaomi — і після змахування) система скасовує тапи віджета
        // прочитали чати й згорнули LinkUp — лічильники на робочому столі мають збігатися
        AppVisible.listen(new AppVisible.Listener() {
            @Override public void onHidden() { fetchSoon(app); }
        });
    }

    private static int[] ids(Context c) {
        try {
            return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c, ChatsWidget.class));
        } catch (Exception e) { // пристрій без віджетів
            return new int[0];
        }
    }

    /** Перемалювати зі збереженого списку, якщо щось змінилось. З будь-якого потоку. */
    public static void refresh(Context ctx) {
        Context c = ctx.getApplicationContext();
        if (!queued.compareAndSet(false, true)) return;
        LocalCache.IO.execute(() -> DRAW.execute(() -> { // спершу допишеться список, що зараз у черзі кешу
            queued.set(false);
            try { draw(c); } catch (Exception e) { Log.w("ChatsWidget", "draw", e); } // віджет не вартий падіння застосунку
        }));
    }

    private static void redraw(Context c) {
        force = true;
        refresh(c);
    }

    private static void draw(Context c) {
        int[] ids = ids(c);
        if (ids.length == 0) return;
        Rows data = new Rows(c);
        data.load();
        String sig = data.signature(ids);
        if (!force && sig.equals(drawn)) return;
        force = false;
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (int id : ids) m.updateAppWidget(id, views(c, id, data));
        // До Android 12 список віддає служба. Новішим це не можна: команда «онови список» іде паралельно
        // з оновленням віджета й може записати поверх нього старий вигляд зі скасованими тапами.
        if (Build.VERSION.SDK_INT < 31) m.notifyAppWidgetViewDataChanged(ids, R.id.widgetList);
        drawn = data.missed ? null : sig;
    }

    /** Свіжий список із сервера; кілька подій поспіль — один запит. */
    public static void fetchSoon(Context ctx) {
        Context c = ctx.getApplicationContext();
        MAIN.post(() -> {
            if (soon != null) MAIN.removeCallbacks(soon);
            soon = () -> { soon = null; fetch(c, null); };
            MAIN.postDelayed(soon, 1_200);
        });
    }

    private static void fetch(Context c, Runnable done) {
        if (ids(c).length == 0 || !EdgeClient.hasSession()) { if (done != null) done.run(); return; }
        new ChatRepository().getUserChats(EdgeClient.getMyUserId(), new ChatRepository.ChatsCallback() { // сам покличе refresh
            @Override public void onSuccess(List<Chat> chats) { if (done != null) done.run(); }
            @Override public void onError(String error) { if (done != null) done.run(); }
        });
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        redraw(c);
        BroadcastReceiver.PendingResult r = goAsync();
        boolean[] over = {false};
        Runnable done = () -> { if (!over[0]) { over[0] = true; r.finish(); } };
        MAIN.postDelayed(done, 8_000);
        fetch(c, () -> MAIN.post(done));
    }

    // Вигляд

    private static RemoteViews views(Context c, int id, Rows data) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_chats);
        boolean in = data.in, locked = data.locked;
        v.setTextViewText(R.id.widgetTitle, L.t("Чати"));
        v.setOnClickPendingIntent(R.id.widgetHeader, open(c, id * 4, null));
        v.setViewVisibility(R.id.widgetNotes, in ? View.VISIBLE : View.GONE);
        v.setInt(R.id.widgetNotesBg, "setColorFilter", LuTheme.accent(c));
        v.setContentDescription(R.id.widgetNotes, L.t("Мої нотатки"));
        v.setOnClickPendingIntent(R.id.widgetNotes, open(c, id * 4 + 1, "notes"));

        boolean list = in && !locked;
        v.setViewVisibility(R.id.widgetList, list ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.widgetEmpty, list ? View.GONE : View.VISIBLE);
        v.setTextViewText(R.id.widgetEmpty, !in ? L.t("Увійдіть у LinkUp, щоб бачити тут чати")
                : locked ? L.t("Чати приховано: увімкнено код-пароль") : L.t("Поки немає чатів"));
        v.setOnClickPendingIntent(R.id.widgetEmpty, open(c, id * 4 + 2, null));
        if (list) {
            if (Build.VERSION.SDK_INT >= 31) {
                RemoteViews.RemoteCollectionItems.Builder items = new RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1);
                for (Chat ch : data.chats) items.addItem(ch.getId().hashCode(), data.row(ch));
                v.setRemoteAdapter(R.id.widgetList, items.build());
            } else v.setRemoteAdapter(R.id.widgetList, new Intent(c, RowsService.class).setData(Uri.parse("linkup://widget/" + id)));
            v.setEmptyView(R.id.widgetList, R.id.widgetEmpty);
            // рядки дописують у цей намір лише id чату; екран указано прямо, тож змінити адресата не можна
            v.setPendingIntentTemplate(R.id.widgetList, PendingIntent.getActivity(c, id * 4 + 3, main(c),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)));
        }
        return v;
    }

    private static Intent main(Context c) {
        return new Intent(c, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
    }

    private static PendingIntent open(Context c, int code, String action) {
        Intent i = new SessionManager(c).isLoggedIn() ? main(c)
                : new Intent(c, WelcomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (action != null) i.putExtra(MainActivity.EXTRA_ACTION, action);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // Рядки

    /** Android 8–11: список віджета тягне рядки зі служби. */
    public static class RowsService extends RemoteViewsService {
        @Override public RemoteViewsFactory onGetViewFactory(Intent intent) {
            Rows data = new Rows(getApplicationContext());
            return new RemoteViewsFactory() {
                @Override public void onCreate() { }
                @Override public void onDestroy() { }
                @Override public void onDataSetChanged() { data.load(); } // фоновий потік системи
                @Override public int getCount() { return data.chats.size(); }
                @Override public int getViewTypeCount() { return 1; }
                @Override public long getItemId(int i) { return i < data.chats.size() ? data.chats.get(i).getId().hashCode() : i; }
                @Override public boolean hasStableIds() { return true; }
                @Override public RemoteViews getLoadingView() { return new RemoteViews(getPackageName(), R.layout.widget_chat_loading); }
                @Override public RemoteViews getViewAt(int i) { return i < data.chats.size() ? data.row(data.chats.get(i)) : getLoadingView(); }
            };
        }
    }

    /** Дані віджета й вигляд рядка — лише з фонового потоку. */
    private static final class Rows {
        private static final LruCache<String, Bitmap> AVATARS = new LruCache<>(24);
        private final Context c;
        volatile List<Chat> chats = new ArrayList<>();
        boolean in, locked;
        /** Якесь фото не завантажилось — наступного разу малюємо ще раз. */
        boolean missed;
        private String me;

        Rows(Context c) { this.c = c; }

        void load() {
            List<Chat> out = new ArrayList<>();
            in = new SessionManager(c).isLoggedIn();
            locked = AppLock.enabled(c);
            if (in && !locked) {
                me = EdgeClient.getMyUserId();
                for (Chat ch : ChatRepository.cachedChatsSync()) {
                    if (ch.getId() == null || ch.isArchived()) continue;
                    out.add(ch);
                    if (out.size() == MAX) break;
                }
            }
            chats = out;
        }

        String signature(int[] ids) {
            StringBuilder b = new StringBuilder(Arrays.toString(ids)).append(in).append(locked).append(LuTheme.accent(c)).append(L.lang());
            for (Chat ch : chats) b.append('\n').append(ch.getId()).append('|').append(ch.getName()).append('|').append(ch.getAvatarUrl()).append('|')
                    .append(ch.getUnreadCount()).append(ch.isMuted()).append('|').append(ChatAdapter.previewLine(ch, me)).append('|').append(ChatAdapter.formatTime(ch.getTimestamp()));
            return b.toString();
        }

        RemoteViews row(Chat ch) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_chat_row);
            boolean notes = "notes".equals(ch.getType());
            String name = notes ? L.t("Мої нотатки") : ch.getName() != null ? ch.getName() : "LinkUp";
            v.setTextViewText(R.id.widgetName, name);
            v.setTextViewText(R.id.widgetText, ChatAdapter.previewLine(ch, me));
            v.setTextViewText(R.id.widgetTime, ChatAdapter.formatTime(ch.getTimestamp()));
            int n = ch.getUnreadCount();
            v.setViewVisibility(R.id.widgetBadge, n > 0 ? View.VISIBLE : View.GONE);
            v.setTextViewText(R.id.widgetCount, n > 99 ? "99+" : String.valueOf(n));
            v.setInt(R.id.widgetBadgeBg, "setColorFilter", ch.isMuted() ? c.getColor(R.color.lu_text_hint) : LuTheme.accent(c));
            v.setImageViewBitmap(R.id.widgetAvatar, notes ? notesIcon() : avatar(ch.getAvatarUrl(), name));
            v.setOnClickFillInIntent(R.id.widgetRow, new Intent().putExtra(MainActivity.EXTRA_OPEN_CHAT, ch.getId()));
            return v;
        }

        private Bitmap avatar(String url, String name) {
            boolean photo = url != null && !url.isEmpty();
            String key = photo ? url : "letter:" + name;
            Bitmap b = AVATARS.get(key);
            if (b != null) return b;
            int s = size();
            if (photo) {
                try {
                    b = Glide.with(c).asBitmap().load(url).override(s)
                            .transform(new CenterCrop(),
                                    new RoundedCorners(Math.round(s * 0.3f)))
                            .submit().get(4, TimeUnit.SECONDS);
                } catch (Exception ignored) { } // без мережі — поки літера, у кеш її не кладемо
                if (b != null) { AVATARS.put(key, b); return b; }
                missed = true;
            }
            b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            Drawable d = DesignConcept.avatarFill(name);
            d.setBounds(0, 0, s, s);
            d.draw(cv);
            String t = name.trim();
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(s * 0.42f);
            p.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = p.getFontMetrics();
            if (!t.isEmpty()) cv.drawText(t.substring(0, t.offsetByCodePoints(0, 1)).toUpperCase(Locale.ROOT),
                    s / 2f, s / 2f - (fm.ascent + fm.descent) / 2f, p);
            if (!photo) AVATARS.put(key, b);
            return b;
        }

        private Bitmap notesIcon() {
            int s = size(), in = Math.round(s * 0.28f);
            Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
            Canvas cv = new Canvas(b);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(LuTheme.accent(c));
            cv.drawRoundRect(0, 0, s, s, s * 0.3f, s * 0.3f, p);
            Drawable d = c.getDrawable(R.drawable.lu_ic_bookmark);
            if (d != null) {
                d = d.mutate();
                d.setTint(0xFFFFFFFF);
                d.setBounds(in, in, s - in, s - in);
                d.draw(cv);
            }
            return b;
        }

        private int size() { return Math.min(132, Math.round(44 * c.getResources().getDisplayMetrics().density)); }
    }
}
