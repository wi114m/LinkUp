package com.linkup.linkupmobile.ui.custom;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.AttributeSet;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.AppCompatTextView;

import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.LuTheme;

/**
 * Текст, що "друкується": по черзі набирає й стирає цитати з акцентним курсором,
 * як заглушка порожнього чату на десктопі (MainController.startTypewriterEffect).
 * Цитати — масив R.array.lu_quotes.
 */
public class TypewriterTextView extends AppCompatTextView {

    private static final long TYPE_MS = 42;
    private static final long ERASE_MS = 18;
    private static final long HOLD_MS = 3200;
    private static final long BLINK_MS = 480;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int caretColor;
    private String[] quotes = new String[0];
    private int quoteIndex = 0;
    private int chars = 0;
    private boolean erasing = false;
    private boolean running = false;

    public TypewriterTextView(Context context) { this(context, null); }

    public TypewriterTextView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        caretColor = LuTheme.accent(context);
        quotes = context.getResources().getStringArray(R.array.lu_quotes);
        if (quotes.length > 0) quoteIndex = (int) (System.currentTimeMillis() / 1000 % quotes.length);
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running || quotes.length == 0) return;
            String q = quotes[quoteIndex];
            if (!erasing) {
                if (chars < q.length()) {
                    chars++;
                    render(q.substring(0, chars), true);
                    // На розділових знаках — природна пауза
                    char c = q.charAt(chars - 1);
                    long d = (c == ',' || c == '—' || c == '.') ? TYPE_MS * 6 : TYPE_MS;
                    handler.postDelayed(this, d);
                } else {
                    erasing = true;
                    blink(q, (int) (HOLD_MS / BLINK_MS));
                }
            } else {
                if (chars > 0) {
                    chars--;
                    render(q.substring(0, chars), true);
                    handler.postDelayed(this, ERASE_MS);
                } else {
                    erasing = false;
                    quoteIndex = (quoteIndex + 1) % quotes.length;
                    handler.postDelayed(this, 350);
                }
            }
        }
    };

    /** Пауза з миготливим курсором після набору цитати. */
    private void blink(String q, int left) {
        if (!running) return;
        render(q, left % 2 == 0);
        if (left <= 0) {
            handler.postDelayed(tick, BLINK_MS);
        } else {
            handler.postDelayed(() -> blink(q, left - 1), BLINK_MS);
        }
    }

    private void render(String text, boolean caretVisible) {
        SpannableStringBuilder sb = new SpannableStringBuilder(text);
        int start = sb.length();
        sb.append('▍');
        sb.setSpan(new ForegroundColorSpan(caretVisible ? caretColor : Color.TRANSPARENT), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new StyleSpan(Typeface.BOLD), start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        setText(sb);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        handler.removeCallbacksAndMessages(null);
        render(quotes.length > 0 ? quotes[quoteIndex].substring(0, Math.min(chars, quotes[quoteIndex].length())) : "", true);
        handler.postDelayed(tick, 700);
    }

    @Override
    protected void onDetachedFromWindow() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        super.onDetachedFromWindow();
    }
}
