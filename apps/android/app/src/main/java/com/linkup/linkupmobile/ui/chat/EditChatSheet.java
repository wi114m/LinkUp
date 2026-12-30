package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.ComponentActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.bumptech.glide.Glide;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.api.MediaUploader;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.ui.custom.LuSwitch;
import com.linkup.linkupmobile.utils.AvatarCrop;
import com.linkup.linkupmobile.utils.Glass;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LocalCache;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.Motion;
import com.linkup.linkupmobile.utils.Perf;

import java.io.ByteArrayOutputStream;
import java.util.function.Consumer;

/**
 * Редагування групи / каналу: фото, назва, опис (власник і адміни). Власник ще й керує адмінами —
 * тими, кому дає право редагувати й керувати учасниками.
 */
public final class EditChatSheet {

    public interface Host {
        /** Обрати фото з галереї; cb отримає Uri або null. */
        void pickImage(@NonNull Consumer<Uri> cb);
        void saved(String name, String description, String avatarUrl);
    }

    private static final Interpolator SOFT = new PathInterpolator(0.16f, 1f, 0.3f, 1f);
    private static final Interpolator EASE = new PathInterpolator(0.2f, 0f, 0f, 1f);

    public static void show(Activity a, String chatId, boolean channel, boolean owner, JsonObject chat, JsonArray members, String myId, Host host) {
        new EditChatSheet(a, chatId, channel, owner, chat, members, myId, host).open();
    }

    private final Activity a;
    private final String chatId, myId;
    private final boolean channel, owner;
    private final JsonObject chat;
    private final JsonArray members;
    private final Host host;
    private final float d;
    private final int accent;
    private FrameLayout root;
    private LinearLayout sheet;
    private View dim;
    private EditText inName, inDesc;
    private ImageView avatar;
    private TextView save;
    private ProgressBar progress;
    private Uri newAvatar;
    private boolean closing, busy;
    private OnBackPressedCallback back;

    private EditChatSheet(Activity a, String chatId, boolean channel, boolean owner, JsonObject chat, JsonArray members, String myId, Host host) {
        this.a = a;
        this.chatId = chatId;
        this.channel = channel;
        this.owner = owner;
        this.chat = chat != null ? chat : new JsonObject();
        this.members = members;
        this.myId = myId;
        this.host = host;
        this.d = a.getResources().getDisplayMetrics().density;
        this.accent = LuTheme.accent(a);
    }

    private int dp(float v) { return Math.round(v * d); }

    private static GradientDrawable round(int color, float r) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(r);
        return g;
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(LuFont.bold());
        return t;
    }

    private EditText field(String hint, String value, int maxLen, boolean multi) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setText(value != null ? value : "");
        e.setTextSize(16);
        e.setTextColor(a.getColor(R.color.lu_text_primary));
        e.setHintTextColor(a.getColor(R.color.lu_text_hint));
        e.setBackgroundResource(R.drawable.lu_input_field);
        e.setPadding(dp(18), dp(14), dp(18), dp(14));
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        if (multi) {
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            e.setMinLines(2);
            e.setMaxLines(6);
            e.setGravity(Gravity.TOP | Gravity.START);
        } else {
            e.setSingleLine(true);
            e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        }
        return e;
    }

    private TextView label(String s) {
        TextView t = text(s, 13, a.getColor(R.color.lu_text_secondary), true);
        t.setPadding(dp(6), dp(16), 0, dp(8));
        return t;
    }

    private void open() {
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        int H = decor.getHeight() > 0 ? decor.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
        WindowInsetsCompat wi = ViewCompat.getRootWindowInsets(decor);
        Insets bars = wi != null ? wi.getInsets(WindowInsetsCompat.Type.systemBars()) : Insets.NONE;

        root = new FrameLayout(a);
        root.setTag(FloatingPlayer.OVERLAY_TAG);
        root.setClickable(true);
        dim = new View(a);
        dim.setBackgroundColor(Color.BLACK);
        dim.setAlpha(0f);
        dim.setOnClickListener(v -> close());
        root.addView(dim, new FrameLayout.LayoutParams(-1, -1));
        Glass.backdrop(dim, 0.45f); // під шторкою — розмитий екран

        sheet = new LinearLayout(a);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable sbg = new GradientDrawable();
        float r = dp(30);
        sbg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sbg.setColor(a.getColor(R.color.lu_bg_solid));
        sheet.setBackground(Glass.frost(a, sbg));
        sheet.setElevation(dp(24));
        sheet.setClickable(true);
        root.addView(sheet, new FrameLayout.LayoutParams(-1, Math.round(H * 0.88f), Gravity.BOTTOM));
        // клавіатура піднімає шторку
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, ins) -> {
            int ime = ins.getInsets(WindowInsetsCompat.Type.ime()).bottom;
            sheet.setPadding(0, 0, 0, Math.max(ime, bars.bottom));
            return ins;
        });

        View grab = new View(a);
        grab.setBackground(round(a.getColor(R.color.lu_k_1f), dp(3)));
        LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(dp(40), dp(5));
        gl.gravity = Gravity.CENTER_HORIZONTAL;
        gl.topMargin = dp(10);
        sheet.addView(grab, gl);

        // шапка: закрити — назва — зберегти
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(10), dp(8), dp(14), dp(4));
        ImageView x = new ImageView(a);
        x.setImageResource(R.drawable.lu_ic_close_dark);
        x.setPadding(dp(9), dp(9), dp(9), dp(9));
        x.setContentDescription(L.t("Закрити"));
        x.setOnClickListener(v -> close());
        head.addView(x, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView title = text(channel ? L.t("Редагувати канал") : L.t("Редагувати групу"), 18, a.getColor(R.color.lu_text_primary), true);
        title.setGravity(Gravity.CENTER);
        title.setSingleLine(true);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        FrameLayout sb = new FrameLayout(a);
        save = text(L.t("Зберегти"), 15, Color.WHITE, true);
        save.setGravity(Gravity.CENTER);
        save.setPadding(dp(16), 0, dp(16), 0);
        save.setBackground(round(accent, dp(20)));
        save.setOnClickListener(v -> submit());
        sb.addView(save, new FrameLayout.LayoutParams(-2, dp(40)));
        progress = new ProgressBar(a);
        progress.setIndeterminateTintList(ColorStateList.valueOf(Color.WHITE));
        progress.setVisibility(View.GONE);
        sb.addView(progress, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        head.addView(sb);
        sheet.addView(head);

        ScrollView sc = new ScrollView(a);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sc.setFillViewport(true);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), dp(6), dp(18), dp(28));
        sc.addView(body, new FrameLayout.LayoutParams(-1, -2));
        sheet.addView(sc, new LinearLayout.LayoutParams(-1, 0, 1f));

        // фото
        FrameLayout av = new FrameLayout(a);
        avatar = new ImageView(a);
        avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avatar.setBackground(round(ColorUtils.setAlphaComponent(accent, 0x26), dp(52)));
        avatar.setClipToOutline(true);
        String url = EdgeClient.str(chat, "avatar_url");
        if (url != null && !url.isEmpty()) Glide.with(avatar).load(url).transform(AvatarCrop.get()).into(avatar);
        else { avatar.setImageResource(R.drawable.lu_ic_group); avatar.setColorFilter(accent); avatar.setPadding(dp(30), dp(30), dp(30), dp(30)); }
        av.addView(avatar, new FrameLayout.LayoutParams(dp(104), dp(104), Gravity.CENTER));
        ImageView cam = new ImageView(a);
        cam.setImageResource(R.drawable.lu_ic_camera);
        cam.setColorFilter(Color.WHITE);
        cam.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable cb = new GradientDrawable();
        cb.setShape(GradientDrawable.OVAL);
        cb.setColor(accent);
        cb.setStroke(dp(3), a.getColor(R.color.lu_bg_solid));
        cam.setBackground(cb);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(dp(38), dp(38), Gravity.CENTER);
        cl.leftMargin = dp(38);
        cl.topMargin = dp(36);
        av.addView(cam, cl);
        av.setOnClickListener(v -> host.pickImage(uri -> {
            if (uri == null || root == null) return;
            newAvatar = uri;
            avatar.clearColorFilter();
            avatar.setPadding(0, 0, 0, 0);
            Glide.with(avatar).load(uri).transform(AvatarCrop.get()).into(avatar);
        }));
        LinearLayout.LayoutParams avl = new LinearLayout.LayoutParams(-1, dp(118));
        avl.topMargin = dp(8);
        body.addView(av, avl);
        TextView change = text(L.t("Змінити фото"), 14, accent, true);
        change.setGravity(Gravity.CENTER);
        change.setPadding(0, dp(4), 0, dp(4));
        change.setOnClickListener(v -> av.performClick());
        body.addView(change, new LinearLayout.LayoutParams(-1, -2));

        body.addView(label(L.t("Назва")));
        inName = field(channel ? L.t("Назва каналу") : L.t("Назва групи"), EdgeClient.str(chat, "name"), 100, false);
        body.addView(inName, new LinearLayout.LayoutParams(-1, -2));
        body.addView(label(L.t("Опис")));
        inDesc = field(L.t("Кілька слів про групу (необов'язково)"), EdgeClient.str(chat, "description"), 255, true);
        if (channel) inDesc.setHint(L.t("Про що цей канал (необов'язково)"));
        body.addView(inDesc, new LinearLayout.LayoutParams(-1, -2));

        // адміністратори — лише власник
        if (owner && members != null && members.size() > 1) {
            body.addView(label(L.t("Адміністратори")));
            TextView hint = text(L.t("Адміни можуть змінювати назву, фото й опис, додавати та видаляти учасників."), 12.5f,
                    a.getColor(R.color.lu_text_secondary), false);
            hint.setPadding(dp(6), 0, dp(6), dp(8));
            body.addView(hint);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(8), dp(6), dp(8), dp(6));
            GradientDrawable g = round(a.getColor(R.color.lu_card), dp(22));
            g.setStroke(Math.max(1, dp(1)), a.getColor(R.color.lu_card_edge));
            card.setBackground(g);
            for (JsonElement e : members) {
                if (!e.isJsonObject()) continue;
                JsonObject u = e.getAsJsonObject();
                String id = EdgeClient.str(u, "id");
                String role = EdgeClient.str(u, "role");
                if (id == null || id.equals(myId) || "owner".equals(role)) continue;
                card.addView(adminRow(u, id, "admin".equals(role)));
            }
            if (card.getChildCount() > 0) body.addView(card, new LinearLayout.LayoutParams(-1, -2));
        }

        decor.addView(root, new FrameLayout.LayoutParams(-1, -1));
        sheet.setTranslationY(H);
        sheet.animate().translationY(0f).setDuration(Motion.SLOW).setInterpolator(SOFT).start();
        dim.animate().alpha(0.45f).setDuration(Motion.SLOW).start();
        if (a instanceof ComponentActivity) {
            back = new OnBackPressedCallback(true) { @Override public void handleOnBackPressed() { close(); } };
            ((ComponentActivity) a).getOnBackPressedDispatcher().addCallback(back);
        }
    }

    private View adminRow(JsonObject u, String id, boolean admin) {
        LinearLayout r = new LinearLayout(a);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(6), dp(8), dp(6), dp(8));
        ImageView av = new ImageView(a);
        av.setScaleType(ImageView.ScaleType.CENTER_CROP);
        String url = EdgeClient.str(u, "avatar_url");
        if (url != null && !url.isEmpty()) Glide.with(av).load(url).transform(AvatarCrop.get()).into(av);
        else av.setImageResource(R.drawable.lu_avatar_placeholder);
        r.addView(av, new LinearLayout.LayoutParams(dp(38), dp(38)));
        String f = EdgeClient.str(u, "first_name"), l = EdgeClient.str(u, "last_name");
        String name = ((f != null ? f : "") + " " + (l != null ? l : "")).trim();
        TextView nv = text(name.isEmpty() ? L.t("Користувач") : name, 15, a.getColor(R.color.lu_text_primary), false);
        nv.setSingleLine(true);
        nv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, -2, 1f);
        nl.setMarginStart(dp(12));
        nl.setMarginEnd(dp(10));
        r.addView(nv, nl);
        LuSwitch sw = new LuSwitch(a);
        sw.setChecked(admin, false);
        sw.setOnChange(on -> new ChatRepository().setRole(chatId, id, on ? "admin" : "member", new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                u.addProperty("role", on ? "admin" : "member");
                Toast.makeText(a, on ? name + " " + L.t("тепер адмін") : name + " " + L.t("більше не адмін"), Toast.LENGTH_SHORT).show();
            }
            @Override public void onError(String message) {
                sw.setChecked(!on, true);
                Toast.makeText(a, L.t("Не вдалося змінити права"), Toast.LENGTH_SHORT).show();
            }
        }));
        r.addView(sw, new LinearLayout.LayoutParams(dp(52), dp(32)));
        r.setOnClickListener(v -> sw.setChecked(!sw.isChecked(), true));
        return r;
    }

    private void setBusy(boolean b) {
        busy = b;
        save.setTextColor(b ? Color.TRANSPARENT : Color.WHITE);
        progress.setVisibility(b ? View.VISIBLE : View.GONE);
    }

    private void submit() {
        if (busy) return;
        String name = inName.getText().toString().trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            inName.setError(L.t("Введіть назву"));
            return;
        }
        setBusy(true);
        if (newAvatar == null) { send(name, null); return; }
        final Uri uri = newAvatar;
        LocalCache.IO.execute(() -> {
            byte[] bytes = null;
            try {
                Bitmap bmp = Perf.decode(a, uri, 640);
                if (bmp != null) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream();
                    bmp.compress(Bitmap.CompressFormat.JPEG, 86, bo);
                    bytes = bo.toByteArray();
                }
            } catch (Exception ignored) { }
            final byte[] data = bytes;
            a.runOnUiThread(() -> {
                if (data == null) { setBusy(false); Toast.makeText(a, L.t("Не вдалося відкрити фото"), Toast.LENGTH_SHORT).show(); return; }
                MediaUploader.upload(data, "chat_" + System.currentTimeMillis() + ".jpg", "image/jpeg",
                        MediaUploader.FOLDER_AVATARS, new MediaUploader.UploadCallback() {
                            @Override public void onSuccess(@NonNull String url) { send(name, url); }
                            @Override public void onError(@NonNull String message) {
                                setBusy(false);
                                Toast.makeText(a, L.t("Не вдалося завантажити фото"), Toast.LENGTH_SHORT).show();
                            }
                        });
            });
        });
    }

    private void send(String name, String avatarUrl) {
        String desc = inDesc.getText().toString().trim();
        new ChatRepository().updateChat(chatId, name, desc, avatarUrl, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                if (root == null) return;
                setBusy(false);
                Toast.makeText(a, L.t("Збережено"), Toast.LENGTH_SHORT).show();
                host.saved(name, desc, avatarUrl);
                close();
            }
            @Override public void onError(String message) {
                if (root == null) return;
                setBusy(false);
                Toast.makeText(a, message != null && message.contains("PROFANITY") ? L.t("Без нецензурних слів, будь ласка")
                        : message != null && message.contains("403") ? L.t("Недостатньо прав") : L.t("Не вдалося зберегти"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void close() {
        if (closing) return;
        closing = true;
        if (back != null) back.remove();
        InputMethodManager imm = (InputMethodManager) a.getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        sheet.animate().translationY(sheet.getHeight() + dp(40)).setDuration(Motion.NORMAL).setInterpolator(EASE)
                .withEndAction(() -> {
                    ViewGroup p = (ViewGroup) root.getParent();
                    if (p != null) p.removeView(root);
                    root = null;
                }).start();
        dim.animate().alpha(0f).setDuration(Motion.NORMAL).start();
    }
}
