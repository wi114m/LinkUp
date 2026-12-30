package com.linkup.linkupmobile.ui.chat;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.ValueAnimator;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.util.Log;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.LifecycleOwner;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.recyclerview.widget.StaggeredGridLayoutManager;

import com.bumptech.glide.Glide;
import com.google.common.util.concurrent.ListenableFuture;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.model.User;
import com.linkup.linkupmobile.data.repository.Bots;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.data.repository.RealtimeManager;
import com.linkup.linkupmobile.ui.adapters.MessageAdapter;
import com.linkup.linkupmobile.ui.auth.LoginActivity;
import com.linkup.linkupmobile.utils.L;
import com.linkup.linkupmobile.utils.LuFont;
import com.linkup.linkupmobile.utils.LuTheme;
import com.linkup.linkupmobile.utils.UiSounds;

import java.text.SimpleDateFormat;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutionException;

/**
 * Відкладені повідомлення в чаті (надіслати пізніше): вибір часу, список запланованих, скасування. Винесено з ChatActivity.
 */
final class ChatScheduled {

    private final ChatActivity act;

    ChatScheduled(ChatActivity act) { this.act = act; }

    private TextView scheduledChip;
    private final List<JsonObject> scheduledItems = new ArrayList<>();
    private final Runnable scheduledTick = this::refreshScheduled;

    /** Довге натискання «Надіслати» — надіслати пізніше; годинник у полі — список відкладених. */
    void setupScheduled() {
        if (act.btnSend == null || act.chatId == null || "secret".equals(act.chatType)) return;
        act.btnSend.setOnLongClickListener(v -> {
            String text = act.inputMessage.getText().toString().trim();
            if (!act.sendActive || act.messageBeingEdited != null || text.isEmpty()) return false;
            UiSounds.feedback(v, HapticFeedbackConstants.LONG_PRESS);
            askScheduleTime(text);
            return true;
        });
        LinearLayout capsule = act.findViewById(R.id.inputCapsule);
        if (capsule != null) {
            scheduledChip = new TextView(act);
            scheduledChip.setTextSize(13);
            scheduledChip.setTypeface(LuFont.bold());
            int acc = LuTheme.accent(act);
            scheduledChip.setTextColor(acc);
            Drawable clock = ContextCompat.getDrawable(act, R.drawable.ic_access_time);
            if (clock != null) {
                clock = clock.mutate();
                clock.setTint(acc);
                int sz = (int) act.dpToPx(17);
                clock.setBounds(0, 0, sz, sz);
                scheduledChip.setCompoundDrawablesRelative(clock, null, null, null);
                scheduledChip.setCompoundDrawablePadding((int) act.dpToPx(4));
            }
            scheduledChip.setGravity(Gravity.CENTER_VERTICAL);
            scheduledChip.setPadding((int) act.dpToPx(8), 0, (int) act.dpToPx(10), 0);
            scheduledChip.setContentDescription(L.t("Відкладені повідомлення"));
            scheduledChip.setOnClickListener(v -> showScheduledList());
            scheduledChip.setVisibility(View.GONE);
            capsule.addView(scheduledChip, new LinearLayout.LayoutParams(-2, (int) act.dpToPx(50)));
        }
        refreshScheduled();
    }

    private void refreshScheduled() {
        if (act.chatId == null || scheduledChip == null) return;
        scheduledChip.removeCallbacks(scheduledTick);
        act.chatRepository.scheduled(act.chatId, new ChatRepository.JsonObjectCallback() {
            @Override public void onResult(JsonObject r) {
                if (act.isFinishing() || act.isDestroyed()) return;
                scheduledItems.clear();
                long next = Long.MAX_VALUE;
                for (JsonElement e : EdgeClient.arr(r, "scheduled")) {
                    JsonObject o = e.getAsJsonObject();
                    scheduledItems.add(o);
                    try { next = Math.min(next, OffsetDateTime.parse(EdgeClient.str(o, "sendAt")).toInstant().toEpochMilli()); }
                    catch (Exception ignored) { }
                }
                scheduledChip.setText(String.valueOf(scheduledItems.size()));
                scheduledChip.setVisibility(scheduledItems.isEmpty() ? View.GONE : View.VISIBLE);
                // щойно настане час найближчого — оновимо (сервер надсилає їх щохвилини)
                if (next != Long.MAX_VALUE) {
                    long wait = Math.max(30_000, next - System.currentTimeMillis() + 70_000);
                    if (wait < 6 * 3600_000L) scheduledChip.postDelayed(scheduledTick, wait);
                }
            }
            @Override public void onError(String message) { }
        });
    }

    private void askScheduleTime(String text) {
        ZonedDateTime now = ZonedDateTime.now();
        List<String> labels = new ArrayList<>();
        List<ZonedDateTime> times = new ArrayList<>();
        ZonedDateTime inHour = now.plusHours(1).withSecond(0).withNano(0);
        labels.add(L.t("Через годину") + " · " + inHour.format(DateTimeFormatter.ofPattern("HH:mm")));
        times.add(inHour);
        if (now.getHour() < 19) {
            labels.add(L.t("Сьогодні о 20:00"));
            times.add(now.withHour(20).withMinute(0).withSecond(0).withNano(0));
        }
        labels.add(L.t("Завтра о 9:00"));
        times.add(now.plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0));
        labels.add(L.t("Вибрати дату й час…"));
        new AlertDialog.Builder(act)
                .setTitle(L.t("Надіслати пізніше"))
                .setItems(labels.toArray(new String[0]), (d, i) -> {
                    if (i < times.size()) scheduleSend(text, times.get(i));
                    else pickScheduleTime(text);
                })
                .setNegativeButton(L.t("Скасувати"), null)
                .show();
    }

    private void pickScheduleTime(String text) {
        ZonedDateTime n = ZonedDateTime.now().plusMinutes(5);
        new DatePickerDialog(act, (dp, y, mo, day) ->
                new TimePickerDialog(act, (tp, h, mi) -> {
                    ZonedDateTime t = ZonedDateTime.of(y, mo + 1, day, h, mi, 0, 0, ZoneId.systemDefault());
                    if (t.isBefore(ZonedDateTime.now())) {
                        Toast.makeText(act, L.t("Цей час уже минув"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    scheduleSend(text, t);
                }, n.getHour(), n.getMinute(), DateFormat.is24HourFormat(act)).show(),
                n.getYear(), n.getMonthValue() - 1, n.getDayOfMonth()).show();
    }

    private void scheduleSend(String text, ZonedDateTime when) {
        if (act.chatId == null) return;
        final String replyId = act.scheduledReplyId();
        act.inputMessage.setText("");
        act.chatRepository.schedule(act.chatId, text, when.toOffsetDateTime().toString(), replyId, new ChatRepository.ActionCallback() {
            @Override public void onSuccess() {
                Toast.makeText(act, L.t("Буде надіслано") + " " + when.format(DateTimeFormatter.ofPattern("dd.MM HH:mm")),
                        Toast.LENGTH_SHORT).show();
                refreshScheduled();
            }
            @Override public void onError(String error) {
                if (act.inputMessage.length() == 0) { act.inputMessage.setText(text); act.inputMessage.setSelection(text.length()); }
                Toast.makeText(act, L.t("Не вдалося запланувати: ") + error, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void showScheduledList() {
        if (scheduledItems.isEmpty()) return;
        String[] rows = new String[scheduledItems.size()];
        for (int i = 0; i < rows.length; i++) {
            JsonObject o = scheduledItems.get(i);
            String t = act.nz(EdgeClient.str(o, "content")).replace('\n', ' ');
            if (t.length() > 80) t = t.substring(0, 80) + "…";
            rows[i] = act.whenShort(EdgeClient.str(o, "sendAt")) + "  ·  " + t;
        }
        new AlertDialog.Builder(act)
                .setTitle(L.t("Відкладені повідомлення"))
                .setItems(rows, (d, i) -> scheduledActions(scheduledItems.get(i)))
                .setPositiveButton(L.t("Закрити"), null)
                .show();
    }

    private void scheduledActions(JsonObject o) {
        String id = EdgeClient.str(o, "id");
        if (id == null) return;
        new AlertDialog.Builder(act)
                .setTitle(L.t("Відкладене повідомлення"))
                .setMessage(EdgeClient.str(o, "content"))
                .setPositiveButton(L.t("Надіслати зараз"), (d, w) -> act.chatRepository.scheduledNow(id, new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() { refreshScheduled(); act.loadMessagesFromDatabase(true); }
                    @Override public void onError(String e) { Toast.makeText(act, e, Toast.LENGTH_SHORT).show(); }
                }))
                .setNegativeButton(L.t("Не надсилати"), (d, w) -> act.chatRepository.scheduledCancel(id, new ChatRepository.ActionCallback() {
                    @Override public void onSuccess() { refreshScheduled(); }
                    @Override public void onError(String e) { Toast.makeText(act, e, Toast.LENGTH_SHORT).show(); }
                }))
                .setNeutralButton(L.t("Закрити"), null)
                .show();
    }
}
