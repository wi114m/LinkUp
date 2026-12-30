package com.linkup.linkupmobile.ui.chat;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;

import com.google.gson.GsonBuilder;
import com.linkup.linkupmobile.data.model.Message;
import com.linkup.linkupmobile.data.repository.ChatRepository;
import com.linkup.linkupmobile.utils.ChatExport;
import com.linkup.linkupmobile.utils.L;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;

/**
 * «Експорт чату»: уся історія (скільки віддає сервер) → TXT або JSON у кеш → «Поділитися»
 * (зберегти у Файли, Диск, надіслати собі). Файл лежить лише в кеші застосунку й перезаписується наступним експортом.
 */
public final class ChatExporter {

    private ChatExporter() { }

    private static final ExecutorService IO = Executors.newSingleThreadExecutor();

    public static void start(Activity a, String chatId, String title, Function<String, String> names) {
        if (chatId == null) return;
        String[] opts = {L.t("Текст (.txt) — щоб читати"), L.t("JSON — резервна копія")};
        new AlertDialog.Builder(a)
                .setTitle(L.t("Експорт чату"))
                .setItems(opts, (d, which) -> load(a, chatId, title, names, which == 1))
                .setNegativeButton(L.t("Скасувати"), null)
                .show();
    }

    private static void load(Activity a, String chatId, String title, Function<String, String> names, boolean json) {
        Toast.makeText(a, L.t("Готуємо експорт…"), Toast.LENGTH_SHORT).show();
        new ChatRepository().getChatMessages(chatId, 0, new ChatRepository.LoadMessagesCallback() {
            @Override public void onSuccess(List<Message> all) {
                IO.execute(() -> write(a, chatId, title, names, json, all));
            }
            @Override public void onError(String message) {
                Toast.makeText(a, L.t("Не вдалося завантажити історію"), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static void write(Activity a, String chatId, String title, Function<String, String> names, boolean json, List<Message> all) {
        try {
            File dir = new File(a.getCacheDir(), "exports");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) //noinspection ResultOfMethodCallIgnored
                f.delete();
            String day = LocalDate.now().toString();
            File out = new File(dir, ChatExport.fileName(title, day, json ? "json" : "txt"));
            String body = json
                    ? new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()
                            .toJson(ChatExport.json(chatId, title, Instant.now().toString(), all))
                    : ChatExport.text(title, all, names, ZoneId.systemDefault());
            Files.write(out.toPath(), body.getBytes(StandardCharsets.UTF_8));
            Uri u = FileProvider.getUriForFile(a, a.getPackageName() + ".fileprovider", out);
            a.runOnUiThread(() -> {
                Intent send = new Intent(Intent.ACTION_SEND)
                        .setType(json ? "application/json" : "text/plain")
                        .putExtra(Intent.EXTRA_STREAM, u)
                        .putExtra(Intent.EXTRA_SUBJECT, out.getName())
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                a.startActivity(Intent.createChooser(send, L.t("Експорт чату")));
            });
        } catch (Throwable t) {
            a.runOnUiThread(() -> Toast.makeText(a, L.t("Не вдалося зберегти експорт"), Toast.LENGTH_SHORT).show());
        }
    }
}
