package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Poll;
import com.linkup.linkupmobile.ui.custom.SheetFrame;
import com.linkup.linkupmobile.utils.L;

import java.util.ArrayList;
import java.util.List;

/** Нове опитування: питання, 2–10 варіантів (наступне поле з'являється саме), анонімність і кілька відповідей. */
final class PollSheet extends SheetFrame {

    interface Host { void create(Poll p); }

    static void show(Activity a, Host host) { new PollSheet(a, host).show(); }

    private final Host host;
    private final List<EditText> fields = new ArrayList<>();
    private EditText question;
    private LinearLayout box;
    private TextView left;
    private boolean anonymous = true, multi;

    private PollSheet(Activity a, Host host) {
        super(a);
        this.host = host;
    }

    private void show() {
        ScrollView sc = new ScrollView(a);
        sc.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sc.setFillViewport(true);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(18), 0, dp(18), dp(24));
        sc.addView(body);

        body.addView(label(L.t("Питання")));
        question = field(L.t("Про що питаємо?"), null, Poll.MAX_QUESTION);
        question.setInputType(question.getInputType() | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        question.setMaxLines(4);
        question.addTextChangedListener(watch);
        body.addView(question, new LinearLayout.LayoutParams(-1, -2));

        body.addView(label(L.t("Варіанти")));
        box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        body.addView(box);
        left = text("", 12.5f, R.color.lu_text_secondary, false);
        left.setPadding(dp(6), 0, dp(6), 0);
        body.addView(left);
        addOption();
        addOption();

        LinearLayout sw = new LinearLayout(a);
        sw.setOrientation(LinearLayout.VERTICAL);
        sw.setBackground(card(22));
        sw.addView(switchRow(L.t("Анонімне"), L.t("Ніхто не побачить, хто за що проголосував"), anonymous, on -> anonymous = on));
        View line = new View(a);
        line.setBackgroundColor(a.getColor(R.color.lu_card_edge));
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        ll.setMarginStart(dp(14));
        sw.addView(line, ll);
        sw.addView(switchRow(L.t("Кілька відповідей"), L.t("Можна вибрати більше одного варіанта"), multi, on -> multi = on));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(-1, -2);
        sl.topMargin = dp(18);
        body.addView(sw, sl);

        open(L.t("Опитування"), L.t("Створити"), this::submit, sc);
        check();
    }

    private final TextWatcher watch = new TextWatcher() {
        @Override public void beforeTextChanged(CharSequence s, int i, int i1, int i2) { }
        @Override public void onTextChanged(CharSequence s, int i, int i1, int i2) { }
        @Override public void afterTextChanged(Editable s) {
            if (!fields.isEmpty() && fields.size() < Poll.MAX_OPTIONS
                    && !fields.get(fields.size() - 1).getText().toString().trim().isEmpty()) addOption();
            check();
        }
    };

    private void addOption() {
        LinearLayout row = new LinearLayout(a);
        row.setGravity(Gravity.CENTER_VERTICAL);
        EditText e = field(L.t("Варіант") + " " + (fields.size() + 1), null, Poll.MAX_OPTION);
        e.setSingleLine(true);
        row.addView(e, new LinearLayout.LayoutParams(0, -2, 1f));
        ImageView x = new ImageView(a);
        x.setImageResource(R.drawable.lu_ic_close_dark);
        x.setPadding(dp(12), dp(12), dp(12), dp(12));
        x.setAlpha(0.6f);
        x.setContentDescription(L.t("Прибрати варіант"));
        x.setOnClickListener(v -> removeOption(row, e));
        row.addView(x, new LinearLayout.LayoutParams(dp(44), dp(44)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(8);
        fields.add(e);
        box.addView(row, lp);
        e.addTextChangedListener(watch);
        syncOptions();
    }

    private void removeOption(View row, EditText e) {
        if (fields.size() <= Poll.MIN_OPTIONS) { e.setText(""); return; }
        fields.remove(e);
        box.removeView(row);
        watch.afterTextChanged(null); // після десятого порожнє поле знову потрібне
        syncOptions();
    }

    private void syncOptions() {
        for (int i = 0; i < fields.size(); i++) {
            fields.get(i).setHint(L.t("Варіант") + " " + (i + 1));
            ((LinearLayout) fields.get(i).getParent()).getChildAt(1).setVisibility(fields.size() > Poll.MIN_OPTIONS ? View.VISIBLE : View.GONE);
        }
    }

    private List<String> options() {
        List<String> raw = new ArrayList<>();
        for (EditText e : fields) raw.add(e.getText().toString());
        return Poll.cleanOptions(raw);
    }

    private void check() {
        int n = options().size();
        left.setText(n >= Poll.MAX_OPTIONS ? L.t("Це всі 10 варіантів") : L.t("Можна додати ще:") + " " + (Poll.MAX_OPTIONS - n));
        if (action != null) setActionEnabled(!question.getText().toString().trim().isEmpty() && n >= Poll.MIN_OPTIONS);
    }

    private void submit() {
        Poll p = new Poll(question.getText().toString().trim(), options(), multi, anonymous);
        close();
        host.create(p);
    }
}
