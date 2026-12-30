package com.linkup.linkupmobile.ui.adapters;

import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.model.Chat;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.Motion;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Ряд чатів-кругляшів або плиток (layout item_quick_chat / item_pinned_tile).
 * У кругляша quickRing — кільце; у плитки — крапка непрочитаного.
 */
public class QuickChatAdapter extends RecyclerView.Adapter<QuickChatAdapter.Holder> {

    private final List<Chat> items;
    private final ChatAdapter.OnChatClickListener listener;
    private final int layoutRes;
    private Map<String, Boolean> presence = Collections.emptyMap();

    public QuickChatAdapter(List<Chat> items, ChatAdapter.OnChatClickListener listener) {
        this(items, listener, R.layout.item_quick_chat);
    }

    public QuickChatAdapter(List<Chat> items, ChatAdapter.OnChatClickListener listener, int layoutRes) {
        this.items = items;
        this.listener = listener;
        this.layoutRes = layoutRes;
    }

    public void setPresence(Map<String, Boolean> presence) {
        this.presence = presence != null ? presence : Collections.emptyMap();
        notifyItemRangeChanged(0, getItemCount());
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext()).inflate(layoutRes, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder h, int position) {
        Chat chat = items.get(position);
        boolean unread = chat.getUnreadCount() > 0;

        String name = "notes".equals(chat.getType()) ? L.t("Нотатки") : chat.getName();
        if (name == null) name = L.t("Чат");
        if (name != null && name.contains(" ")) name = name.substring(0, name.indexOf(' ')); // лише ім'я
        h.name.setText(name);
        h.name.setTypeface(unread ? LuFont.bold() : LuFont.regular());

        if (layoutRes == R.layout.item_quick_chat) {
            h.ring.setBackgroundResource(unread ? R.drawable.lu_ring_unread : R.drawable.lu_ring_plain);
        } else {
            h.ring.setVisibility(unread ? View.VISIBLE : View.GONE);
        }
        ChatAdapter.bindAvatar(h.avatar, h.letter, chat);

        boolean online = chat.getPartnerId() != null && Boolean.TRUE.equals(presence.get(chat.getPartnerId()));
        h.online.setVisibility(online ? View.VISIBLE : View.GONE);

        h.itemView.setOnClickListener(v -> { if (listener != null) listener.onChatClick(chat); });
        h.itemView.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) v.animate().scaleX(0.92f).scaleY(0.92f).setDuration(120).start();
            else if (e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL)
                v.animate().scaleX(1f).scaleY(1f).setDuration(Motion.NORMAL).setInterpolator(Motion.POP).start();
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class Holder extends RecyclerView.ViewHolder {
        final View ring, online;
        final ImageView avatar;
        final TextView letter, name;

        Holder(@NonNull View v) {
            super(v);
            ring = v.findViewById(R.id.quickRing);
            online = v.findViewById(R.id.quickOnline);
            avatar = v.findViewById(R.id.quickAvatar);
            letter = v.findViewById(R.id.quickLetter);
            name = v.findViewById(R.id.quickName);
        }
    }
}
