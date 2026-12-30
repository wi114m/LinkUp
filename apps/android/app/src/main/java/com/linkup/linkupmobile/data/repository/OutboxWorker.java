package com.linkup.linkupmobile.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Черга без інтернету у фоні: WorkManager будить процес, щойно з'являється мережа (і після перезапуску
 * телефона), а цей Worker чекає, поки Outbox надішле все, що може. Саме надсилання — та сама логіка Outbox
 * (порядок у чаті, clientId без дублів, паузи між спробами).
 */
public final class OutboxWorker extends Worker {

    private static final String NAME = "linkup-outbox";
    /** WorkManager дає Worker'у до 10 хв; лишаємо запас. */
    private static final long MAX_RUN_MS = TimeUnit.MINUTES.toMillis(8);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public OutboxWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /** Запланувати (якщо ще не заплановано): виконається, коли буде мережа. */
    static void schedule(Context ctx) {
        try {
            OneTimeWorkRequest req = new OneTimeWorkRequest.Builder(OutboxWorker.class)
                    .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build();
            WorkManager.getInstance(ctx.getApplicationContext()).enqueueUniqueWork(NAME, ExistingWorkPolicy.KEEP, req);
        } catch (Throwable ignored) { } // WorkManager недоступний (рідкісні прошивки) — лишається надсилання, поки застосунок живий
    }

    @NonNull
    @Override
    public Result doWork() {
        Outbox.init(getApplicationContext()); // процес міг стартувати саме заради цього
        long until = System.currentTimeMillis() + MAX_RUN_MS;
        while (System.currentTimeMillis() < until && !isStopped()) {
            Boolean pending = onMain(() -> { Outbox.kick(); return Outbox.hasPending(); });
            if (pending == null || !pending) return Result.success();
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        // ще щось лишилось (пауза між спробами, мережа зникла) — WorkManager повторить пізніше
        return Result.retry();
    }

    private static <T> T onMain(Callable<T> c) {
        FutureTask<T> t = new FutureTask<>(c);
        MAIN.post(t);
        try {
            return t.get(10, TimeUnit.SECONDS);
        } catch (Exception e) {
            return null;
        }
    }
}
