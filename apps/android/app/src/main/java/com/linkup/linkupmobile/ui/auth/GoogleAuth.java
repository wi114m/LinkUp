package com.linkup.linkupmobile.ui.auth;

import android.app.Activity;
import android.os.CancellationSignal;
import androidx.core.content.ContextCompat;
import androidx.credentials.Credential;
import androidx.credentials.CredentialManager;
import androidx.credentials.CredentialManagerCallback;
import androidx.credentials.CredentialOption;
import androidx.credentials.CustomCredential;
import androidx.credentials.GetCredentialRequest;
import androidx.credentials.GetCredentialResponse;
import androidx.credentials.exceptions.GetCredentialCancellationException;
import androidx.credentials.exceptions.GetCredentialException;
import androidx.credentials.exceptions.NoCredentialException;

import com.google.android.libraries.identity.googleid.GetGoogleIdOption;
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption;
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential;
import com.linkup.linkupmobile.R;
import com.linkup.linkupmobile.utils.L;

/**
 * Вхід через Google (Credential Manager): системна шторка вибору акаунта → ID-токен Google.
 * Токен перевіряє сервер (auth/google) і видає такий самий квиток, як код з пошти.
 */
public final class GoogleAuth {

    public interface Callback {
        void onToken(String idToken);
        /** Людина закрила вибір акаунта — нічого не показуємо. */
        void onCanceled();
        void onError(String message);
    }

    private GoogleAuth() { }

    /** Web Client ID з Google Cloud (res/values/google_auth.xml). Порожній — кнопку не показуємо. */
    public static String clientId(Activity a) {
        String id = a.getString(R.string.google_web_client_id);
        return id != null ? id.trim() : "";
    }

    public static boolean available(Activity a) {
        return !clientId(a).isEmpty();
    }

    /**
     * Спершу — компактна шторка знизу "Увійти в LinkUp через Google" (з логотипом і назвою застосунку
     * з налаштувань OAuth). Якщо на телефоні її показати не можна — повний діалог вибору акаунта.
     */
    public static void signIn(Activity a, Callback cb) {
        String clientId = clientId(a);
        if (clientId.isEmpty()) { cb.onError(L.t("Вхід через Google ще не налаштовано")); return; }
        GetGoogleIdOption sheet = new GetGoogleIdOption.Builder()
                .setServerClientId(clientId)
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .build();
        request(a, sheet, cb, () -> request(a, new GetSignInWithGoogleOption.Builder(clientId).build(), cb, null));
    }

    private static void request(Activity a, CredentialOption option, Callback cb, Runnable fallback) {
        GetCredentialRequest request = new GetCredentialRequest.Builder().addCredentialOption(option).build();
        CredentialManager.create(a).getCredentialAsync(a, request, new CancellationSignal(), ContextCompat.getMainExecutor(a),
                new CredentialManagerCallback<GetCredentialResponse, GetCredentialException>() {
                    @Override
                    public void onResult(GetCredentialResponse result) {
                        Credential c = result.getCredential();
                        if (c instanceof CustomCredential && GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL.equals(c.getType())) {
                            try {
                                cb.onToken(GoogleIdTokenCredential.createFrom(c.getData()).getIdToken());
                                return;
                            } catch (Exception ignored) { }
                        }
                        cb.onError(L.t("Не вдалося прочитати відповідь Google"));
                    }

                    @Override
                    public void onError(GetCredentialException e) {
                        if (e instanceof GetCredentialCancellationException) { cb.onCanceled(); return; }
                        if (fallback != null) { fallback.run(); return; } // шторка недоступна — повний вибір
                        if (e instanceof NoCredentialException) { cb.onError(L.t("На телефоні немає акаунта Google")); return; }
                        cb.onError(L.t("Не вдалося увійти через Google"));
                    }
                });
    }
}
