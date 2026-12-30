package com.linkup.linkupmobile.ui.custom;

import androidx.core.content.pm.PackageInfoCompat;
import android.app.Activity;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.utils.L;

import java.util.ArrayList;
import java.util.List;

/** Скарга: причина зі списку й, за бажанням, пояснення. Одна шторка для повідомлень, людей, чатів, історій і застосунку. */
public final class ReportSheet extends SheetFrame {

    private static final String[] CONTENT = {"Спам або реклама", "Образа або агресія", "Шахрайство / фішинг",
            "Неприйнятний контент", "Інше"};
    private static final String[] PERSON = {"Спам або реклама", "Образа або агресія", "Шахрайство / фішинг",
            "Видає себе за іншу людину", "Неприйнятний контент", "Інше"};
    private static final String[] APP = {"Щось не працює", "Застосунок закривається або гальмує", "Проблема з дизайном",
            "Пропозиція", "Інше"};
    private static final int MAX_DETAILS = 700;

    private final ChatRepository repo = new ChatRepository();
    private final String target, chatId, id;
    private final String[] reasons;
    private final List<ImageView> marks = new ArrayList<>();
    private EditText details;
    private int chosen = -1;
    private boolean blockToo, sending;
    private Runnable onBlocked;

    private ReportSheet(Activity a, String target, String chatId, String id, String[] reasons) {
        super(a);
        this.target = target;
        this.chatId = chatId;
        this.id = id;
        this.reasons = reasons;
    }

    public static void message(Activity a, String chatId, String messageId) {
        new ReportSheet(a, "message", chatId, messageId, CONTENT).show(L.t("Скарга на повідомлення"));
    }

    /** onBlocked != null — у шторці є перемикач «Також заблокувати». */
    public static void user(Activity a, String userId, String chatId, Runnable onBlocked) {
        ReportSheet s = new ReportSheet(a, "user", chatId, userId, PERSON);
        s.onBlocked = onBlocked;
        s.show(L.t("Скарга на користувача"));
    }

    public static void chat(Activity a, String chatId, boolean channel) {
        new ReportSheet(a, "chat", chatId, null, CONTENT).show(channel ? L.t("Скарга на канал") : L.t("Скарга на групу"));
    }

    public static void story(Activity a, String storyId) {
        new ReportSheet(a, "story", null, storyId, CONTENT).show(L.t("Скарга на історію"));
    }

    public static void app(Activity a) {
        new ReportSheet(a, "app", null, null, APP).show(L.t("Проблема із застосунком"));
    }

    private void show(String title) {
        boolean app = "app".equals(target);
        ScrollView sc = new ScrollView(a);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), 0, dp(18), dp(24));
        sc.addView(body);

        body.addView(label(app ? L.t("Що сталося?") : L.t("Причина")));
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setBackground(card(22));
        for (int i = 0; i < reasons.length; i++) {
            if (i > 0) list.addView(line(), lineParams());
            list.addView(reasonRow(i));
        }
        body.addView(list, new LinearLayout.LayoutParams(-1, -2));

        body.addView(label(L.t("Подробиці")));
        details = field(app ? L.t("Що ви робили і що пішло не так?") : L.t("Додайте пояснення, якщо потрібно"), null, MAX_DETAILS);
        details.setInputType(details.getInputType() | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        details.setGravity(Gravity.TOP | Gravity.START);
        details.setMinLines(3);
        details.setMaxLines(6);
        body.addView(details, new LinearLayout.LayoutParams(-1, -2));
        // клавіатура підняла шторку — показуємо поле повністю
        sc.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t < ob - ot && details.hasFocus()) sc.post(() -> sc.smoothScrollTo(0, details.getBottom() + dp(12) - sc.getHeight()));
        });

        if (onBlocked != null) {
            LinearLayout block = new LinearLayout(a);
            block.setOrientation(LinearLayout.VERTICAL);
            block.setBackground(card(22));
            block.addView(switchRow(L.t("Також заблокувати"), L.t("без повідомлень і дзвінків"), false, on -> blockToo = on));
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.topMargin = dp(18);
            body.addView(block, bl);
        }

        TextView note = text(app ? L.t("Разом зі зверненням надішлемо версію застосунку, модель телефона й версію Android.")
                : L.t("Скаргу побачать лише модератори LinkUp."), 13, R.color.lu_text_secondary, false);
        note.setPadding(dp(6), dp(14), dp(6), 0);
        body.addView(note);

        open(title, L.t("Надіслати"), this::submit, sc);
        setActionEnabled(false);
    }

    private View line() {
        View v = new View(a);
        v.setBackgroundColor(a.getColor(R.color.lu_card_edge));
        return v;
    }

    private LinearLayout.LayoutParams lineParams() {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        lp.setMarginStart(dp(16));
        return lp;
    }

    private View reasonRow(int i) {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(50));
        row.setPadding(dp(16), dp(8), dp(14), dp(8));
        row.addView(text(L.t(reasons[i]), 15.5f, R.color.lu_text_primary, false), new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView mark = new ImageView(a);
        mark.setImageResource(R.drawable.lu_ic_check);
        mark.setColorFilter(accent);
        mark.setVisibility(View.INVISIBLE);
        marks.add(mark);
        row.addView(mark, new LinearLayout.LayoutParams(dp(22), dp(22)));
        row.setOnClickListener(v -> {
            chosen = i;
            for (int k = 0; k < marks.size(); k++) {
                marks.get(k).setVisibility(k == i ? View.VISIBLE : View.INVISIBLE);
                ((View) marks.get(k).getParent()).setSelected(k == i);
            }
            setActionEnabled(!sending);
        });
        return row;
    }

    private void submit() {
        if (sending || chosen < 0) return;
        sending = true;
        setActionEnabled(false);
        // причину пишемо українською, якою б не була мова застосунку: скарги читають модератори
        StringBuilder text = new StringBuilder(reasons[chosen]);
        String more = details.getText().toString().trim();
        if (!more.isEmpty()) text.append("\n").append(more);
        if ("app".equals(target)) text.append("\n").append(device());
        boolean block = blockToo;
        repo.report(target, chatId, id, text.toString(), new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(a, "app".equals(target) ? L.t("Дякуємо! Звернення надіслано") : L.t("Скаргу надіслано"), Toast.LENGTH_SHORT).show();
                close();
                if (block && onBlocked != null) onBlocked.run();
            }
            @Override public void onError(String e) {
                sending = false;
                setActionEnabled(true);
                Toast.makeText(a, e != null && e.contains("Too many reports") ? L.t("Забагато скарг поспіль. Спробуйте пізніше.")
                        : L.t("Не вдалося. Спробуйте ще раз."), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private String device() {
        String version = "?";
        try {
            PackageInfo p = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            version = p.versionName + " (" + PackageInfoCompat.getLongVersionCode(p) + ")";
        } catch (Exception ignored) { }
        return "LinkUp " + version + ", " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE;
    }
}
