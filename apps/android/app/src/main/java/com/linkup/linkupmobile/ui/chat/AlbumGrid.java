package com.linkup.linkupmobile.ui.chat;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.api.MediaInfo;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.utils.AutoDownload;
import com.linkup.linkupmobile.utils.Img;

import java.util.List;
import java.util.function.Predicate;

/**
 * Альбом у чаті: кілька фото/відео, надісланих разом, однією карткою-мозаїкою (як у Telegram).
 * Рядки: 2 → [2], 3 → [1,2], 4 → [2,2], 5 → [2,3], 6 → [3,3], 7 → [2,2,3], 8 → [2,3,3], 9 → [3,3,3], 10 → [2,2,3,3].
 * Плитки перевикористовуються; кожна знає своє повідомлення (tag "alb:" + id) — для польоту при надсиланні.
 */
public final class AlbumGrid extends ViewGroup {

    public interface Tap {
        void open(Message m, View tile);
        void menu(Message m, View tile);
    }

    public static final String TAG = "lu_album";
    private static final int[][] ROWS = {
            {1}, {2}, {1, 2}, {2, 2}, {2, 3}, {3, 3}, {2, 2, 3}, {2, 3, 3}, {3, 3, 3}, {2, 2, 3, 3}
    };

    private final float d;
    private int n;
    private int[] rows = ROWS[0];

    public AlbumGrid(Context c) {
        super(c);
        d = c.getResources().getDisplayMetrics().density;
        setTag(TAG);
    }

    private int dp(float v) { return Math.round(v * d); }

    /** Ширина альбому. */
    public int widthPx() { return dp(260); }

    private int rowHeight(int perRow) {
        return perRow == 1 ? dp(172) : perRow == 2 ? dp(130) : dp(88);
    }

    public void bind(List<Message> items, Predicate<Message> flying, Tap tap) {
        n = Math.min(items.size(), ROWS.length);
        rows = ROWS[Math.max(0, n - 1)];
        while (getChildCount() < n) addView(makeTile());
        for (int i = 0; i < getChildCount(); i++) getChildAt(i).setVisibility(i < n ? VISIBLE : GONE);
        for (int i = 0; i < n; i++) {
            Message m = items.get(i);
            FrameLayout t = (FrameLayout) getChildAt(i);
            ImageView img = (ImageView) t.getChildAt(0);
            View play = t.getChildAt(1);
            MediaInfo mi = MediaInfo.parse(m.getRaw());
            boolean video = mi.type == MediaInfo.Type.VIDEO;
            String url = video ? MediaInfo.videoThumb(mi.url)
                    : (m.getImageUrl() != null ? m.getImageUrl() : mi.url);
            play.setVisibility(video ? VISIBLE : GONE);
            t.setTag("alb:" + m.getId());
            // ще летить із шторки — плитка з'явиться, коли мініатюра "сяде" на місце
            t.setAlpha(flying.test(m) ? 0f : 1f);
            if (url == null) {
                Glide.with(getContext()).clear(img);
                img.setImageDrawable(null);
            } else {
                Object src = MediaInfo.isLocal(url) ? Uri.parse(url)
                        : (video ? url : Img.photo(url));
                loadTile(img, m, src, video);
            }
            t.setOnClickListener(v -> {
                // автозавантаження вимкнено й файлу ще немає — перший дотик завантажує
                if (Boolean.TRUE.equals(img.getTag(R.id.lu_deferred_tag)) && img.getTag(R.id.lu_restore_tag) instanceof String) {
                    String u = (String) img.getTag(R.id.lu_restore_tag);
                    AutoDownload.allow(u);
                    img.setTag(R.id.lu_deferred_tag, null);
                    Glide.with(getContext()).load(u).placeholder(R.drawable.lu_skeleton_bubble).centerCrop().into(img);
                    return;
                }
                tap.open(m, img);
            });
            t.setOnLongClickListener(v -> { tap.menu(m, v); return true; });
        }
        requestLayout();
    }

    /** Мініатюра плитки з урахуванням автозавантаження (Wi-Fi / мобільна мережа). */
    private void loadTile(ImageView img, Message m, Object src, boolean video) {
        img.setTag(R.id.lu_deferred_tag, null);
        img.setTag(R.id.lu_restore_tag, null);
        if (src instanceof String) {
            String u = (String) src;
            boolean mine = m.getSenderId() != null && m.getSenderId().equals(EdgeClient.getMyUserId());
            AutoDownload.Kind k = video
                    ? AutoDownload.Kind.VIDEO : AutoDownload.Kind.PHOTO;
            if (!AutoDownload.shouldLoad(getContext(), k, u, mine)) {
                img.setTag(R.id.lu_deferred_tag, Boolean.TRUE);
                img.setTag(R.id.lu_restore_tag, u);
                Glide.with(getContext()).load(u).onlyRetrieveFromCache(true).centerCrop()
                        .placeholder(R.drawable.lu_media_tap_download).error(R.drawable.lu_media_tap_download)
                        .listener(new RequestListener<Drawable>() {
                            @Override public boolean onLoadFailed(@Nullable GlideException e, Object model,
                                                                  @NonNull Target<Drawable> t, boolean first) {
                                return false;
                            }
                            @Override public boolean onResourceReady(@NonNull Drawable r, @NonNull Object model,
                                                                     Target<Drawable> t,
                                                                     @NonNull DataSource ds, boolean first) {
                                img.setTag(R.id.lu_deferred_tag, null); // уже в кеші
                                return false;
                            }
                        })
                        .into(img);
                return;
            }
        }
        Glide.with(getContext()).load(src).placeholder(R.drawable.lu_skeleton_bubble).centerCrop().into(img);
    }

    /** Плитка повідомлення з таким id (або null). */
    public View tileFor(String id) {
        return id == null ? null : findViewWithTag("alb:" + id);
    }

    private FrameLayout makeTile() {
        FrameLayout t = new FrameLayout(getContext());
        ImageView img = new ImageView(getContext());
        img.setScaleType(ImageView.ScaleType.CENTER_CROP);
        img.setBackgroundColor(0x22808080);
        t.addView(img, new FrameLayout.LayoutParams(-1, -1));
        ImageView play = new ImageView(getContext());
        play.setImageResource(R.drawable.lu_video_play);
        play.setVisibility(GONE);
        t.addView(play, new FrameLayout.LayoutParams(dp(40), dp(40), Gravity.CENTER));
        t.setForeground(null);
        t.setBackgroundColor(Color.TRANSPARENT);
        return t;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = widthPx(), gap = dp(2), h = 0, k = 0;
        for (int r = 0; r < rows.length; r++) {
            int per = rows[r], rh = rowHeight(per);
            int cw = (w - gap * (per - 1)) / per;
            for (int c = 0; c < per && k < n; c++, k++) {
                int cwk = c == per - 1 ? w - (cw + gap) * (per - 1) : cw;
                getChildAt(k).measure(MeasureSpec.makeMeasureSpec(cwk, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(rh, MeasureSpec.EXACTLY));
            }
            h += rh + (r > 0 ? gap : 0);
        }
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = getMeasuredWidth(), gap = dp(2), y = 0, k = 0;
        for (int row = 0; row < rows.length; row++) {
            int per = rows[row], rh = rowHeight(per);
            int cw = (w - gap * (per - 1)) / per, x = 0;
            for (int c = 0; c < per && k < n; c++, k++) {
                int cwk = c == per - 1 ? w - x : cw;
                getChildAt(k).layout(x, y, x + cwk, y + rh);
                x += cwk + gap;
            }
            y += rh + gap;
        }
    }
}
