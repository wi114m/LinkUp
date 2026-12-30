# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# LinkUp
# Стек помилок з номерами рядків
-keepattributes SourceFile,LineNumberTable,Signature,InnerClasses,EnclosingMethod,*Annotation*
-renamesourcefileattribute SourceFile

# Власний код не перейменовуємо й не викидаємо: Gson (User.class), view з XML, класи з маніфесту.
# R8 однаково стискає та оптимізує всі бібліотеки — це і є основний виграш.
# Власний код зберігаємо повністю: агресивний режим R8 (AGP 9) з обфускацією ламав дзвінки
# (WebRTC викликає наші обробники з нативного коду). Журнали з release все одно вирізаються нижче.
-keep class com.linkup.linkupmobile.** { *; }
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
}
-keepattributes Signature, *Annotation*, InnerClasses, EnclosingMethod

# У release-збірці журнали прибираються повністю
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static boolean isLoggable(java.lang.String, int);
}

# WebRTC: нативний код викликає Java-методи за іменами
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

# OkHttp / Gson: необов'язкові залежності
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn javax.annotation.**

# Credential Manager (вхід через Google): провайдер Play Services шукається рефлексією
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Класи, які бібліотеки створюють рефлексією: R8 з AGP 9 без явного <init> викидає конструктор,
# і release падає на старті (WorkManager → Room → WorkDatabase_Impl)
-keep class * extends androidx.room.RoomDatabase { <init>(); }
-keep class * implements androidx.startup.Initializer { <init>(); }
-keep class * extends androidx.work.InputMerger { <init>(); }
-keep class * extends androidx.work.ListenableWorker { <init>(android.content.Context, androidx.work.WorkerParameters); }
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
