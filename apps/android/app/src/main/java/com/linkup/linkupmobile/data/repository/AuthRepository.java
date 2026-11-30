package com.linkup.linkupmobile.data.repository;

import com.linkup.linkupmobile.utils.L;

import android.util.Log;

import androidx.annotation.NonNull;

import com.google.gson.JsonObject;
import com.linkup.linkupmobile.data.api.CloudinaryUploader;
import com.linkup.linkupmobile.data.api.EdgeClient;
import com.linkup.linkupmobile.data.model.User;

import java.io.File;
import java.nio.file.Files;

/**
 * Авторизація через Edge Functions (як на десктопі):
 *   1) send-verification-email { email }           — код на пошту
 *   2) auth/verify-code { email, code }            → { ticket, registered }
 *   3a) auth/login { email, ticket, remember }      → { user, sessionToken } | { twoFactorRequired, hint }
 *   3b) auth/register { email, ticket, firstName }  → { user, sessionToken }
 * Токен сесії зберігається в User.token → TokenManager (OtpActivity/RegisterActivity.saveSession).
 */
public class AuthRepository {

    private static final String TAG = "AuthRepo";

    // ==========================================
    // Колбеки
    // ==========================================

    public interface SendOtpCallback {
        void onSuccess();
        void onError(String message);
    }

    public interface VerifyOtpCallback {
        /**
         * isNewUser = true → акаунта ще немає; user.getToken() містить одноразовий квиток
         * (його треба передати в RegisterActivity як "TICKET").
         * isNewUser = false → вхід виконано; user.getToken() — токен сесії.
         */
        void onSuccess(User user, boolean isNewUser);
        void onError(String message);

        /** На акаунті увімкнено хмарний пароль: треба запитати його й викликати loginWithPassword. */
        default void onTwoFactorRequired(String ticket, String hint) {
            onError(L.t("На акаунті увімкнено хмарний пароль"));
        }
    }

    public interface RegisterCallback {
        void onSuccess(User newUser);
        void onError(String message);
    }

    // ==========================================
    // Код з пошти
    // ==========================================

    public void sendOtp(String email, SendOtpCallback callback) {
        JsonObject body = new JsonObject();
        body.addProperty("email", email.trim().toLowerCase());

        EdgeClient.post(EdgeClient.FN_SEND_CODE, body, new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject result) {
                callback.onSuccess();
            }

            @Override
            public void onError(int status, @NonNull String error) {
                if (status == 429) {
                    callback.onError(L.t("Зачекайте хвилину перед повторною відправкою коду"));
                } else if (status == 400) {
                    callback.onError(L.t("Некоректний email"));
                } else {
                    callback.onError(error);
                }
            }
        });
    }

    public void verifyOtp(String email, String code, VerifyOtpCallback callback) {
        final String safeEmail = email.trim().toLowerCase();

        EdgeClient.action(EdgeClient.FN_AUTH, "verify-code", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                String ticket = EdgeClient.str(r, "ticket");
                if (ticket == null) {
                    callback.onError(L.t("Сервер не видав квиток входу"));
                    return;
                }
                if (EdgeClient.bool(r, "registered")) {
                    login(safeEmail, ticket, null, callback);
                } else {
                    User temp = new User();
                    temp.setEmail(safeEmail);
                    temp.setToken(ticket);
                    callback.onSuccess(temp, true);
                }
            }

            @Override
            public void onError(int status, @NonNull String error) {
                switch (status) {
                    case 401: callback.onError(L.t("Невірний код")); break;
                    case 410: callback.onError(L.t("Термін дії коду минув — надішліть новий")); break;
                    case 429: callback.onError(L.t("Забагато спроб — надішліть новий код")); break;
                    case 404: callback.onError(L.t("Спершу надішліть код на пошту")); break;
                    default: callback.onError(error);
                }
            }
        }, "email", safeEmail, "code", code.trim());
    }

    public interface GoogleCallback {
        void onResult(String email, String ticket, boolean registered, String firstName, String lastName, String picture);
        void onError(String message);
    }

    /** Вхід через Google: сервер перевіряє ID-токен і видає квиток, як після коду з пошти. */
    public void googleAuth(String idToken, GoogleCallback cb) {
        EdgeClient.action(EdgeClient.FN_AUTH, "google", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                String ticket = EdgeClient.str(r, "ticket"), email = EdgeClient.str(r, "email");
                if (ticket == null || email == null) { cb.onError(L.t("Невірний формат відповіді сервера")); return; }
                cb.onResult(email, ticket, EdgeClient.bool(r, "registered"),
                        EdgeClient.str(r, "firstName"), EdgeClient.str(r, "lastName"), EdgeClient.str(r, "picture"));
            }

            @Override
            public void onError(int status, @NonNull String error) {
                if (EdgeClient.ACCOUNT_BANNED.equals(error)) cb.onError(L.t("Акаунт заблоковано"));
                else if (error.startsWith("GOOGLE_EMAIL_NOT_VERIFIED")) cb.onError(L.t("Пошта цього акаунта Google не підтверджена"));
                else if (error.startsWith("GOOGLE")) cb.onError(L.t("Google не підтвердив вхід — спробуйте ще раз"));
                else cb.onError(error);
            }
        }, "idToken", idToken);
    }

    /** Другий крок входу, коли увімкнено хмарний пароль. */
    public void loginWithPassword(String email, String ticket, String password, VerifyOtpCallback callback) {
        login(email.trim().toLowerCase(), ticket, password, callback);
    }

    private void login(String email, String ticket, String password, VerifyOtpCallback callback) {
        EdgeClient.action(EdgeClient.FN_AUTH, "login", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                if (EdgeClient.bool(r, "twoFactorRequired")) {
                    callback.onTwoFactorRequired(ticket, EdgeClient.str(r, "hint"));
                    return;
                }
                User user = activate(r);
                if (user == null) {
                    callback.onError(L.t("Невірний формат відповіді сервера"));
                } else {
                    callback.onSuccess(user, false);
                }
            }

            @Override
            public void onError(int status, @NonNull String error) {
                if (error.startsWith("WRONG_PASSWORD:")) {
                    callback.onError(L.t("Невірний пароль. Залишилось спроб: ") + error.substring(15));
                } else if ("TICKET_INVALID".equals(error)) {
                    callback.onError(L.t("Сесія входу застаріла — надішліть код ще раз"));
                } else if (EdgeClient.ACCOUNT_BANNED.equals(error)) {
                    callback.onError(L.t("Акаунт заблоковано"));
                } else {
                    callback.onError(error);
                }
            }
        }, "email", email, "ticket", ticket, "password", password,
                "remember", true, "deviceInfo", EdgeClient.deviceInfo());
    }

    // ==========================================
    // Реєстрація
    // ==========================================

    /**
     * Реєстрація за квитком з verify-code. Аватар (якщо обрано файл) завантажується
     * вже після створення акаунта — підпис Cloudinary видається лише з сесією.
     */
    public void registerUser(String name, String surname, String email, String ticket,
                             String defaultAvatarUrl, File avatarFile, RegisterCallback callback) {
        EdgeClient.action(EdgeClient.FN_AUTH, "register", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject r) {
                User user = activate(r);
                if (user == null) {
                    callback.onError(L.t("Невірний формат відповіді сервера"));
                    return;
                }
                if (avatarFile == null || !avatarFile.exists()) {
                    callback.onSuccess(user);
                    return;
                }
                uploadAvatarAfterRegister(user, avatarFile, callback);
            }

            @Override
            public void onError(int status, @NonNull String error) {
                if (status == 409) callback.onError(L.t("Цей email вже зареєстровано"));
                else if ("TICKET_INVALID".equals(error)) callback.onError(L.t("Підтвердження застаріло — увійдіть ще раз"));
                else if (error.contains("PROFANITY")) callback.onError(L.t("Без нецензурних слів, будь ласка"));
                else if (error.contains("INVALID_NAME")) callback.onError(L.t("Ім'я: літери, цифри й знаки _ . ' ! ? ( ) -"));
                else callback.onError(L.t("Помилка реєстрації: ") + error);
            }
        }, "email", email.trim().toLowerCase(), "ticket", ticket,
                "firstName", name, "lastName", surname,
                "avatarUrl", defaultAvatarUrl,
                "remember", true, "deviceInfo", EdgeClient.deviceInfo());
    }

    private void uploadAvatarAfterRegister(User user, File avatarFile, RegisterCallback callback) {
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(avatarFile.toPath());
        } catch (Exception e) {
            callback.onSuccess(user); // акаунт уже створено — аватар не критичний
            return;
        }
        CloudinaryUploader.upload(bytes, "avatar.png", "image/png", CloudinaryUploader.FOLDER_AVATARS,
                new CloudinaryUploader.UploadCallback() {
                    @Override
                    public void onSuccess(@NonNull String url) {
                        EdgeClient.action(EdgeClient.FN_PROFILE, "update", new EdgeClient.ResultCallback() {
                            @Override
                            public void onSuccess(@NonNull JsonObject result) {
                                user.setAvatarUrl(url);
                                callback.onSuccess(user);
                            }

                            @Override
                            public void onError(int status, @NonNull String error) {
                                callback.onSuccess(user);
                            }
                        }, "firstName", user.getFirstName(), "lastName", user.getLastName(), "avatarUrl", url);
                    }

                    @Override
                    public void onError(@NonNull String message) {
                        Log.w(TAG, "Avatar upload failed: " + message);
                        callback.onSuccess(user);
                    }
                });
    }

    // ==========================================
    // Сесія
    // ==========================================

    /** Розбирає { user, sessionToken }, вмикає сесію в EdgeClient. */
    private User activate(JsonObject r) {
        String token = EdgeClient.str(r, "sessionToken");
        JsonObject u = EdgeClient.obj(r, "user");
        if (token == null || u == null) return null;
        User user = parseUser(u);
        user.setToken(token);
        EdgeClient.setSessionToken(token);
        return user;
    }

    /** Користувач у форматі toClientUser (firstName/lastName/aboutMe + snake_case-дублі). */
    public static User parseUser(JsonObject u) {
        User user = EdgeClient.gson().fromJson(u, User.class);
        if (user.getFirstName() == null) user.setFirstName(EdgeClient.str(u, "firstName"));
        if (user.getLastName() == null) user.setLastName(EdgeClient.str(u, "lastName"));
        String first = user.getFirstName() != null ? user.getFirstName() : "";
        String last = user.getLastName() != null ? user.getLastName() : "";
        String full = (first + " " + last).trim();
        if (!full.isEmpty()) user.setName(full);
        return user;
    }

    /** FCM-токен для пушів. Потрібна дія set-fcm-token у функції user-profile. */
    /** Токен цього телефона (кілька пристроїв на акаунт: при виході прибираємо лише його). */
    private static volatile String myFcmToken;

    public void updateUserToken(String userId, String fcmToken) {
        if (fcmToken != null) myFcmToken = fcmToken;
        if (!EdgeClient.hasSession() || fcmToken == null) return;
        EdgeClient.action(EdgeClient.FN_PROFILE, "set-fcm-token", new EdgeClient.ResultCallback() {
            @Override
            public void onSuccess(@NonNull JsonObject result) {
                Log.d(TAG, "FCM token updated");
            }

            @Override
            public void onError(int status, @NonNull String error) {
                Log.w(TAG, "FCM token not saved: " + error);
            }
        }, "token", fcmToken, "prefs", EdgeClient.context() != null
                ? com.linkup.linkupmobile.service.NotifCenter.prefs(EdgeClient.context()) : null,
                // інші акаунти цього телефона: сервер лишає їм пуші на цей пристрій
                "keep", EdgeClient.context() != null ? com.linkup.linkupmobile.utils.Accounts.otherIds(EdgeClient.context()) : null);
    }

    /** Завершує сесію на сервері (best effort). */
    public void logout() {
        if (!EdgeClient.hasSession()) return;
        // Відв'язуємо пристрій від пушів цього акаунта, потім закриваємо сесію
        String mine = myFcmToken;
        if (mine != null) EdgeClient.action(EdgeClient.FN_PROFILE, "set-fcm-token", null, "token", com.google.gson.JsonNull.INSTANCE, "drop", mine);
        else EdgeClient.action(EdgeClient.FN_PROFILE, "set-fcm-token", null, "token", com.google.gson.JsonNull.INSTANCE);
        EdgeClient.action(EdgeClient.FN_AUTH, "logout", null);
        EdgeClient.setSessionToken(null);
    }
}
