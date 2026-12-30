package com.linkup.linkupmobile.ui.main;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.InputFilter;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.LinearInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.repository.StoryRepository;
import com.linkup.linkupmobile.ui.custom.ReportSheet;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.DesignConcept;
import com.linkup.linkupmobile.utils.Img;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.Motion;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Перегляд історій на весь екран (як у Telegram): смужки прогресу, тап праворуч/ліворуч — далі/назад,
 * утримання — пауза, змах униз — закрити. Свої: хто переглянув, видалити, додати ще.
 * Тут же — екран публікації ({@link #compose}).
 */
public final class StoryViewer {

    public interface Host {
        void addStory();
        /** Щось змінилось (переглянуто / видалено) — оновити рядок історій. */
        void changed();
    }

    private static final long PHOTO_MS = 5000L;

    private final Activity a;
    private final List<StoryRepository.StoryUser> users;
    private final Host host;
    private final float d;
    private final Dialog dialog;

    private final FrameLayout root, media;
    private final ImageView image;
    private VideoView video;
    private final LinearLayout bars;
    private final ImageView avatar;
    private final TextView name, when, caption, views;
    private final View more, addMore, spinner;

    private int ui, si;
    private ValueAnimator progress;
    private boolean paused, dirty;

    private StoryViewer(Activity a, List<StoryRepository.StoryUser> users, int startUser, Host host) {
        this.a = a;
        this.users = users;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
        ui = Math.max(0, Math.min(startUser, users.size() - 1));
        si = users.get(ui).firstUnseen();

        dialog = fullscreen(a);
        root = new FrameLayout(a);
        root.setBackgroundColor(Color.BLACK);

        media = new FrameLayout(a);
        image = new ImageView(a);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        media.addView(image, new FrameLayout.LayoutParams(-1, -1));
        root.addView(media, new FrameLayout.LayoutParams(-1, -1));

        ProgressBar pb = new ProgressBar(a);
        pb.setIndeterminateTintList(ColorStateList.valueOf(0xCCFFFFFF));
        spinner = pb;
        root.addView(pb, new FrameLayout.LayoutParams(dp(36), dp(36), Gravity.CENTER));

        // затемнення згори й знизу — щоб білий текст читався на будь-якому фото
        root.addView(scrim(true), new FrameLayout.LayoutParams(-1, dp(140), Gravity.TOP));
        root.addView(scrim(false), new FrameLayout.LayoutParams(-1, dp(180), Gravity.BOTTOM));

        LinearLayout top = new LinearLayout(a);
        top.setOrientation(LinearLayout.VERTICAL);
        top.setPadding(dp(10), dp(8), dp(6), 0);
        bars = new LinearLayout(a);
        bars.setOrientation(LinearLayout.HORIZONTAL);
        top.addView(bars, new LinearLayout.LayoutParams(-1, dp(2.5f)));
        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        avatar = new ImageView(a);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable ac = new GradientDrawable();
        ac.setCornerRadius(dp(10));
        ac.setColor(0x33FFFFFF);
        avatar.setBackground(ac);
        avatar.setClipToOutline(true);
        head.addView(avatar, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout who = new LinearLayout(a);
        who.setOrientation(LinearLayout.VERTICAL);
        name = text(14.5f, Color.WHITE, LuFont.semibold());
        when = text(12f, 0xB3FFFFFF, LuFont.regular());
        who.addView(name);
        who.addView(when);
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(0, -2, 1f);
        wl.setMarginStart(dp(10));
        head.addView(who, wl);
        more = iconButton(R.drawable.lu_ic_more, L.t("Ще"));
        more.setOnClickListener(v -> { if (user().me) ownMenu(); else othersMenu(); });
        head.addView(more, new LinearLayout.LayoutParams(dp(40), dp(40)));
        View close = iconButton(R.drawable.lu_ic_close, L.t("Закрити"));
        close.setOnClickListener(v -> dismiss());
        head.addView(close, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(10);
        top.addView(head, hl);
        root.addView(top, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));

        LinearLayout bottom = new LinearLayout(a);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setPadding(dp(16), 0, dp(16), dp(14));
        caption = text(15f, Color.WHITE, LuFont.regular());
        caption.setMaxLines(4);
        caption.setEllipsize(TextUtils.TruncateAt.END);
        caption.setShadowLayer(dp(3), 0, dp(1), 0x99000000);
        bottom.addView(caption);
        LinearLayout own = new LinearLayout(a);
        own.setOrientation(LinearLayout.HORIZONTAL);
        own.setGravity(Gravity.CENTER_VERTICAL);
        views = text(14f, Color.WHITE, LuFont.semibold());
        views.setPadding(dp(4), dp(10), dp(12), dp(10));
        views.setOnClickListener(v -> showViewers());
        own.addView(views, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView add = text(14f, Color.WHITE, LuFont.semibold());
        add.setText("+ " + L.t("Додати"));
        add.setGravity(Gravity.CENTER);
        add.setPadding(dp(16), 0, dp(16), 0);
        GradientDrawable ab = new GradientDrawable();
        ab.setCornerRadius(dp(12));
        ab.setColor(0x33FFFFFF);
        add.setBackground(ab);
        add.setOnClickListener(v -> { dismiss(); host.addStory(); });
        addMore = own;
        own.addView(add, new LinearLayout.LayoutParams(-2, dp(38)));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(-1, -2);
        ol.topMargin = dp(8);
        bottom.addView(own, ol);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        // вирізи, «чубчик» і панель жестів — відступи з системних
        final View topBox = top, bottomBox = bottom;
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, in) -> {
            Insets s = in.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            topBox.setPadding(dp(10) + s.left, dp(8) + s.top, dp(6) + s.right, 0);
            bottomBox.setPadding(dp(16) + s.left, 0, dp(16) + s.right, dp(14) + s.bottom);
            return in;
        });

        touch();
        dialog.setContentView(root);
        dialog.setOnDismissListener(x -> {
            stopProgress();
            if (video != null) video.stopPlayback();
            if (dirty) host.changed();
        });
    }

    public static void show(Activity a, List<StoryRepository.StoryUser> users, int startUser, Host host) {
        if (users == null || users.isEmpty() || a.isFinishing()) return;
        StoryViewer v = new StoryViewer(a, users, startUser, host);
        v.dialog.show();
        if (DesignConcept.motion()) {
            v.root.setAlpha(0f);
            v.root.setScaleX(0.94f);
            v.root.setScaleY(0.94f);
            v.root.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
        }
        v.open();
    }

    // показ

    private StoryRepository.StoryUser user() { return users.get(ui); }

    private StoryRepository.Story story() { return user().stories.get(si); }

    private void open() {
        StoryRepository.StoryUser u = user();
        StoryRepository.Story s = story();
        stopProgress();
        buildBars();
        name.setText(u.me ? L.t("Моя історія") : u.name);
        when.setText(ago(s.createdAt));
        bindAvatar(u);
        boolean hasCaption = s.caption != null && !s.caption.trim().isEmpty();
        caption.setText(hasCaption ? s.caption : "");
        caption.setVisibility(hasCaption ? View.VISIBLE : View.GONE);
        addMore.setVisibility(u.me ? View.VISIBLE : View.GONE);
        views.setText(s.views > 0 ? "👁 " + s.views : L.t("Ще ніхто не переглянув"));
        views.setContentDescription(L.t("Переглянули") + ": " + s.views);
        if (!u.me && !s.seen) {
            s.seen = true;
            dirty = true;
            StoryRepository.view(s.id);
            boolean all = true;
            for (StoryRepository.Story x : u.stories) if (!x.seen) { all = false; break; }
            u.allSeen = all;
        }
        spinner.setVisibility(View.VISIBLE);
        if (video != null) { video.stopPlayback(); media.removeView(video); video = null; }
        if (s.isVideo()) {
            Glide.with(a).clear(image);
            image.setImageDrawable(null);
            video = new VideoView(a);
            media.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            video.setVideoURI(Uri.parse(s.mediaUrl));
            video.setOnPreparedListener(mp -> {
                spinner.setVisibility(View.GONE);
                mp.setLooping(false);
                video.start();
                startProgress(Math.max(1000, mp.getDuration()));
            });
            video.setOnErrorListener((mp, w, e) -> { spinner.setVisibility(View.GONE); startProgress(PHOTO_MS); return true; });
        } else {
            Glide.with(a).load(s.mediaUrl).listener(new RequestListener<Drawable>() {
                @Override public boolean onLoadFailed(@Nullable GlideException e, Object m, @NonNull Target<Drawable> t, boolean f) {
                    spinner.setVisibility(View.GONE);
                    startProgress(PHOTO_MS);
                    return false;
                }
                @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object m, Target<Drawable> t, @NonNull DataSource ds, boolean f) {
                    spinner.setVisibility(View.GONE);
                    startProgress(PHOTO_MS);
                    return false;
                }
            }).into(image);
        }
        preloadNext();
    }

    private void preloadNext() {
        StoryRepository.StoryUser u = user();
        StoryRepository.Story n = si + 1 < u.stories.size() ? u.stories.get(si + 1)
                : ui + 1 < users.size() ? users.get(ui + 1).stories.get(users.get(ui + 1).firstUnseen()) : null;
        if (n != null && !n.isVideo()) Glide.with(a).load(n.mediaUrl).preload();
    }

    private void bindAvatar(StoryRepository.StoryUser u) {
        Drawable fill = DesignConcept.avatarFill(u.name);
        if (u.avatarUrl != null && !u.avatarUrl.isEmpty())
            Glide.with(a).load(Img.avatar(u.avatarUrl)).transform(AvatarCrop.square()).placeholder(fill).error(fill).into(avatar);
        else avatar.setImageDrawable(fill);
    }

    private void buildBars() {
        bars.removeAllViews();
        int n = user().stories.size();
        for (int i = 0; i < n; i++) {
            FrameLayout seg = new FrameLayout(a);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(2));
            bg.setColor(0x59FFFFFF);
            seg.setBackground(bg);
            View fill = new View(a);
            GradientDrawable fg = new GradientDrawable();
            fg.setCornerRadius(dp(2));
            fg.setColor(Color.WHITE);
            fill.setBackground(fg);
            fill.setPivotX(0f);
            fill.setScaleX(i < si ? 1f : 0f);
            seg.addView(fill, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i > 0) lp.setMarginStart(dp(3));
            bars.addView(seg, lp);
        }
    }

    private void startProgress(long ms) {
        stopProgress();
        if (si >= bars.getChildCount()) return;
        View fill = ((ViewGroup) bars.getChildAt(si)).getChildAt(0);
        progress = ValueAnimator.ofFloat(0f, 1f);
        progress.setDuration(ms);
        progress.setInterpolator(new LinearInterpolator());
        progress.addUpdateListener(an -> fill.setScaleX((float) an.getAnimatedValue()));
        progress.addListener(new AnimatorListenerAdapter() {
            private boolean cancelled;
            @Override public void onAnimationCancel(Animator x) { cancelled = true; }
            @Override public void onAnimationEnd(Animator x) { if (!cancelled) next(); }
        });
        progress.start();
        if (paused) pause(true);
    }

    private void stopProgress() {
        if (progress != null) { progress.cancel(); progress = null; }
    }

    private void pause(boolean on) {
        paused = on;
        if (progress != null) { if (on) progress.pause(); else progress.resume(); }
        if (video != null) { if (on) video.pause(); else video.start(); }
    }

    private void next() {
        if (si + 1 < user().stories.size()) { si++; open(); return; }
        if (ui + 1 < users.size()) { ui++; si = user().firstUnseen(); switchUser(true); return; }
        dismiss();
    }

    private void prev() {
        if (si > 0) { si--; open(); return; }
        if (ui > 0) { ui--; si = 0; switchUser(false); return; }
        open(); // перша — просто з початку
    }

    /** Інша людина — короткий зсув убік, як перегортання. */
    private void switchUser(boolean forward) {
        if (!DesignConcept.motion()) { open(); return; }
        float w = root.getWidth() * 0.12f;
        media.animate().cancel();
        media.setTranslationX(forward ? w : -w);
        media.setAlpha(0.4f);
        media.animate().translationX(0f).alpha(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
        open();
    }

    private void dismiss() {
        if (!dialog.isShowing()) return;
        if (!DesignConcept.motion()) { dialog.dismiss(); return; }
        root.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).setDuration(Motion.FAST).withEndAction(dialog::dismiss).start();
    }

    // дотики

    private void touch() {
        final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        final long longPress = ViewConfiguration.getLongPressTimeout();
        root.setOnTouchListener(new View.OnTouchListener() {
            float x0, y0;
            long t0;
            boolean drag;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        x0 = e.getRawX(); y0 = e.getRawY(); t0 = e.getEventTime(); drag = false;
                        pause(true);
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = e.getRawY() - y0;
                        if (!drag && dy > slop * 2 && Math.abs(dy) > Math.abs(e.getRawX() - x0)) drag = true;
                        if (drag) {
                            float k = Math.max(0f, dy);
                            root.setTranslationY(k);
                            float s = 1f - Math.min(0.1f, k / (root.getHeight() * 4f));
                            root.setScaleX(s);
                            root.setScaleY(s);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP: {
                        float dy = e.getRawY() - y0, dx = e.getRawX() - x0;
                        if (drag) {
                            if (dy > dp(120)) { dialog.dismiss(); return true; }
                            root.animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.EASE).start();
                            pause(false);
                            return true;
                        }
                        boolean tap = Math.abs(dx) < slop && Math.abs(dy) < slop && e.getEventTime() - t0 < longPress;
                        if (tap) {
                            paused = false;
                            if (e.getX() < root.getWidth() * 0.3f) prev(); else next();
                        } else if (Math.abs(dx) > dp(60) && Math.abs(dx) > Math.abs(dy)) { // змах убік — інша людина
                            paused = false;
                            if (dx < 0 && ui + 1 < users.size()) { ui++; si = user().firstUnseen(); switchUser(true); }
                            else if (dx > 0 && ui > 0) { ui--; si = 0; switchUser(false); }
                            else pause(false);
                        } else pause(false);
                        return true;
                    }
                    case MotionEvent.ACTION_CANCEL:
                        pause(false);
                        return true;
                }
                return false;
            }
        });
    }

    // свої історії

    private void ownMenu() {
        pause(true);
        StoryRepository.Story s = story();
        new AlertDialog.Builder(a)
                .setItems(new CharSequence[]{L.t("Хто переглянув"), L.t("Видалити історію")}, (x, which) -> {
                    if (which == 0) showViewers();
                    else confirmDelete(s);
                })
                .setOnCancelListener(x -> pause(false))
                .show();
    }

    /** Чужа історія: поскаржитися (шторка відкривається вже над екраном під переглядачем). */
    private void othersMenu() {
        pause(true);
        String id = story().id;
        new AlertDialog.Builder(a)
                .setItems(new CharSequence[]{L.t("Поскаржитися")}, (x, which) -> {
                    dismiss();
                    ReportSheet.story(a, id);
                })
                .setOnCancelListener(x -> pause(false))
                .show();
    }

    private void confirmDelete(StoryRepository.Story s) {
        new AlertDialog.Builder(a)
                .setMessage(L.t("Видалити цю історію? Її більше ніхто не побачить."))
                .setNegativeButton(L.t("Скасувати"), (x, w) -> pause(false))
                .setOnCancelListener(x -> pause(false))
                .setPositiveButton(L.t("Видалити"), (x, w) -> StoryRepository.delete(s.id, new StoryRepository.Done() {
                    @Override public void ok() {
                        dirty = true;
                        StoryRepository.StoryUser u = user();
                        u.stories.remove(s);
                        if (u.stories.isEmpty()) {
                            users.remove(u);
                            if (users.isEmpty()) { dismiss(); return; }
                            ui = Math.min(ui, users.size() - 1);
                            si = user().firstUnseen();
                        } else si = Math.min(si, u.stories.size() - 1);
                        paused = false;
                        open();
                    }
                    @Override public void fail(@NonNull String message) {
                        Toast.makeText(a, message, Toast.LENGTH_SHORT).show();
                        pause(false);
                    }
                }))
                .show();
    }

    private void showViewers() {
        pause(true);
        StoryRepository.viewers(story().id, new StoryRepository.ViewersCallback() {
            @Override public void onViewers(@NonNull List<String[]> list) {
                if (!dialog.isShowing()) return;
                CharSequence[] names = new CharSequence[list.size()];
                for (int i = 0; i < list.size(); i++) names[i] = list.get(i)[1] + " · " + ago(list.get(i)[3]);
                AlertDialog.Builder b = new AlertDialog.Builder(a).setTitle(L.t("Переглянули"));
                if (names.length == 0) b.setMessage(L.t("Ще ніхто не переглянув"));
                else b.setItems(names, null);
                b.setOnDismissListener(x -> pause(false)).show();
            }
            @Override public void onError(@NonNull String message) {
                Toast.makeText(a, message, Toast.LENGTH_SHORT).show();
                pause(false);
            }
        });
    }

    // публікація

    /** Екран перед публікацією: превʼю, підпис, «Опублікувати». */
    public static void compose(Activity a, Uri uri, boolean video, Publisher publisher) {
        float d = a.getResources().getDisplayMetrics().density;
        Dialog dlg = fullscreen(a);
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(Color.BLACK);
        if (video) {
            VideoView vv = new VideoView(a);
            vv.setVideoURI(uri);
            vv.setOnPreparedListener(mp -> { mp.setLooping(true); mp.setVolume(0f, 0f); vv.start(); });
            root.addView(vv, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        } else {
            ImageView iv = new ImageView(a);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Glide.with(a).load(uri).into(iv);
            root.addView(iv, new FrameLayout.LayoutParams(-1, -1));
        }
        View topScrim = scrim(a, true, d), bottomScrim = scrim(a, false, d);
        root.addView(topScrim, new FrameLayout.LayoutParams(-1, Math.round(120 * d), Gravity.TOP));
        root.addView(bottomScrim, new FrameLayout.LayoutParams(-1, Math.round(200 * d), Gravity.BOTTOM));

        ImageView close = new ImageView(a);
        close.setImageResource(R.drawable.lu_ic_close);
        close.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        int p = Math.round(9 * d);
        close.setPadding(p, p, p, p);
        GradientDrawable cb = new GradientDrawable();
        cb.setShape(GradientDrawable.OVAL);
        cb.setColor(0x55000000);
        close.setBackground(cb);
        close.setContentDescription(L.t("Скасувати"));
        close.setOnClickListener(v -> dlg.dismiss());
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(Math.round(40 * d), Math.round(40 * d), Gravity.TOP | Gravity.START);
        root.addView(close, cl);

        LinearLayout bottom = new LinearLayout(a);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        EditText cap = new EditText(a);
        cap.setHint(L.t("Додати підпис…"));
        cap.setHintTextColor(0x99FFFFFF);
        cap.setTextColor(Color.WHITE);
        cap.setTextSize(15f);
        cap.setMaxLines(3);
        cap.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200)});
        int hp = Math.round(14 * d);
        cap.setPadding(hp, Math.round(9 * d), hp, Math.round(9 * d));
        GradientDrawable fb = new GradientDrawable();
        fb.setCornerRadius(Math.round(20 * d));
        fb.setColor(0x40FFFFFF);
        cap.setBackground(fb);
        bottom.addView(cap, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView go = new TextView(a);
        go.setText(L.t("Опублікувати"));
        go.setTextColor(Color.WHITE);
        go.setTextSize(14.5f);
        go.setTypeface(LuFont.semibold());
        go.setGravity(Gravity.CENTER);
        go.setPadding(Math.round(16 * d), 0, Math.round(16 * d), 0);
        GradientDrawable gb = new GradientDrawable();
        gb.setCornerRadius(Math.round(20 * d));
        gb.setColor(DesignConcept.pal(a).accent);
        go.setBackground(gb);
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, Math.round(40 * d));
        gl.setMarginStart(Math.round(10 * d));
        bottom.addView(go, gl);
        root.addView(bottom, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, in) -> {
            Insets s = in.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = in.getInsets(WindowInsetsCompat.Type.ime());
            FrameLayout.LayoutParams c = (FrameLayout.LayoutParams) close.getLayoutParams();
            c.setMargins(Math.round(12 * d) + s.left, Math.round(10 * d) + s.top, 0, 0);
            close.setLayoutParams(c);
            bottom.setPadding(Math.round(12 * d) + s.left, 0, Math.round(12 * d) + s.right,
                    Math.round(12 * d) + Math.max(s.bottom, ime.bottom));
            return in;
        });

        go.setOnClickListener(v -> {
            go.setEnabled(false);
            cap.setEnabled(false);
            go.setText(L.t("Публікуємо…"));
            go.setAlpha(0.7f);
            publisher.publish(uri, video, cap.getText().toString(), new StoryRepository.Done() {
                @Override public void ok() {
                    if (dlg.isShowing()) dlg.dismiss();
                    Toast.makeText(a, L.t("Історію опубліковано"), Toast.LENGTH_SHORT).show();
                }
                @Override public void fail(@NonNull String message) {
                    go.setEnabled(true);
                    cap.setEnabled(true);
                    go.setText(L.t("Опублікувати"));
                    go.setAlpha(1f);
                    Toast.makeText(a, message, Toast.LENGTH_LONG).show();
                }
            });
        });
        dlg.setContentView(root);
        dlg.show();
    }

    public interface Publisher {
        void publish(Uri uri, boolean video, String caption, StoryRepository.Done done);
    }

    // дрібниці

    private static Dialog fullscreen(Activity a) {
        Dialog dlg = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        Window w = dlg.getWindow();
        if (w != null) {
            WindowCompat.setDecorFitsSystemWindows(w, false);
            w.setStatusBarColor(Color.TRANSPARENT);
            w.setNavigationBarColor(Color.TRANSPARENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
            if (Build.VERSION.SDK_INT >= 28)
                w.getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return dlg;
    }

    private View scrim(boolean top) { return scrim(a, top, d); }

    private static View scrim(Activity a, boolean top, float d) {
        View v = new View(a);
        v.setBackground(new GradientDrawable(top ? GradientDrawable.Orientation.TOP_BOTTOM : GradientDrawable.Orientation.BOTTOM_TOP,
                new int[]{0x8C000000, 0x00000000}));
        return v;
    }

    private View iconButton(int icon, String desc) {
        ImageView b = new ImageView(a);
        b.setImageResource(icon);
        b.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        b.setPadding(dp(9), dp(9), dp(9), dp(9));
        b.setContentDescription(desc);
        return b;
    }

    private TextView text(float sp, int color, Typeface tf) {
        TextView t = new TextView(a);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(tf);
        t.setSingleLine(false);
        return t;
    }

    /** «щойно», «12 хв», «3 год» — історії живуть добу, днів не буває. */
    static String ago(String iso) {
        if (iso == null) return "";
        try {
            long t = OffsetDateTime.parse(iso).toInstant().toEpochMilli();
            long m = Math.max(0, (System.currentTimeMillis() - t) / 60_000L);
            if (m < 1) return L.t("щойно");
            if (m < 60) return m + " " + L.t("хв");
            return (m / 60) + " " + L.t("год");
        } catch (Exception e) {
            return "";
        }
    }

    private int dp(float v) { return Math.round(v * d); }
}
