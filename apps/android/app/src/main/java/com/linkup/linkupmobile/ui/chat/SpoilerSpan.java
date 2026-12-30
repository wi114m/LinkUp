package com.linkup.linkupmobile.ui.chat;

import android.text.TextPaint;
import android.text.style.CharacterStyle;
import android.text.style.UpdateAppearance;

/** Затертий спойлер: текст і тло одного кольору; revealed — показати. */
public final class SpoilerSpan extends CharacterStyle implements UpdateAppearance {

    private final int color;
    public boolean revealed;

    public SpoilerSpan(int color) { this.color = color; }

    @Override
    public void updateDrawState(TextPaint tp) {
        if (revealed) return;
        tp.bgColor = color;
        tp.setColor(color);
        tp.linkColor = color;
    }
}
