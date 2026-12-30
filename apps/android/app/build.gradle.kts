plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.google.gms.google.services)
    alias(libs.plugins.firebase.crashlytics)
}

android {
    namespace = "com.linkup.linkupmobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.linkup.linkupmobile"
        minSdk = 26
        targetSdk = 36
        versionCode = 20
        versionName = "1.7.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // R8: менший і швидший код (особливо відчутно на старих телефонах). Правила — у proguard-rules.pro
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Таблиця символів нативних бібліотек у бандлі — Play Console читатиме звіти про збої/ANR
            ndk { debugSymbolLevel = "SYMBOL_TABLE" }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)
    implementation(libs.firebase.messaging)
    // Звіти про падіння (Firebase Crashlytics): stack trace, модель телефона, версія Android
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)

    // Мережа: Edge Functions через OkHttp + Gson (Retrofit більше не потрібен)
    implementation("com.google.code.gson:gson:2.11.0")
    // Пружинна фізика анімацій (натискання, поява повідомлень) — як в iOS / Telegram
    implementation("androidx.dynamicanimation:dynamicanimation:1.1.0")
    implementation("com.google.android.gms:play-services-mlkit-barcode-scanning:18.3.1") // QR: підключити комп'ютер (свій екран сканера)
    // Маски у відеодзвінках: розпізнавання обличчя. Модель — з Google Play services (APK майже не росте)
    implementation("com.google.android.gms:play-services-mlkit-face-detection:17.1.0")
    // Фон у відеодзвінках: відокремлення людини від фону (модель вбудована, ~4,5 МБ)
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    implementation("com.github.bumptech.glide:glide:4.16.0")
    // стиснення відео перед надсиланням (720p H.264): сховище медіа — 1 ГБ на всіх
    implementation("androidx.media3:media3-transformer:1.5.1")
    implementation("androidx.media3:media3-effect:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    implementation("com.vanniktech:android-image-cropper:4.6.0")
    val camerax_version = "1.4.1"
    implementation("androidx.camera:camera-core:$camerax_version")
    implementation("androidx.camera:camera-camera2:$camerax_version")
    implementation("androidx.camera:camera-lifecycle:$camerax_version")
    implementation("androidx.camera:camera-view:$camerax_version")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("androidx.work:work-runtime:2.10.0") // черга без інтернету: надсилання у фоні, і після перезапуску телефона
    implementation("com.google.android.gms:play-services-nearby:19.3.0") // «Поруч»: чат без інтернету
    implementation("com.google.android.play:app-update:2.1.0") // «Є оновлення»: нова версія з Google Play просто із застосунку
    implementation("com.android.installreferrer:installreferrer:2.2") // запрошення в групу після встановлення з Google Play
    implementation("com.github.chrisbanes:PhotoView:2.3.0")
    // WebRTC для дзвінків (та сама технологія, що й у десктопного webrtc-java)
    implementation("io.getstream:stream-webrtc-android:1.3.7")
    // Google Play Billing — покупка LinkUp Premium (перевірку робить сервер)
    // Профіль попередньої компіляції (baseline-prof.txt): код запуску, списку й чату компілюється
    // заздалегідь під час встановлення — без "розігріву" на старих процесорах
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    // Вхід через Google: Credential Manager + Google ID
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
}