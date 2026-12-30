# FrankenLucca Studio — ProGuard / R8 Keep Rules (v5.5.15+)

# Keep Kotlin/Java generic signatures, inner classes, and annotations for reflection & WebView JS bridges.
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,*Annotation*

# 1. All JNI native methods across every class.
-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# Explicit JNI class & loader retention (matches NativeLibs.kt + C++ static lookup).
-keep class com.quixotic7.remotefm1.NativeLibs { *; }
-keep class com.quixotic7.remotefm1.FakeUnit { *; }
-keep class com.quixotic7.remotefm1.RfmEngine { *; }
-keep class com.quixotic7.remotefm1.RfmLink { *; }
-keep class com.quixotic7.remotefm1.RfmMidi { *; }
-keep class com.quixotic7.remotefm1.ai.BasicPitchRunner { *; }
-keep class com.quixotic7.remotefm1.ai.SymbolicGrooveBridge { *; }
-keep class com.quixotic7.remotefm1.data.Lzfse { *; }
-keep class com.quixotic7.remotefm1.dsp.UserDspNative { *; }
-keep class com.quixotic7.remotefm1.folder.RemoteFolderNative { *; }

# 2. C++ FindClass / GetStaticMethodID / GetFieldID targets (verified from native/rfmcore/).
-keep class com.quixotic7.remotefm1.folder.RemoteFolderHost {
    public static int stat(byte[], long[]);
    public static int list(byte[], byte[][]);
    public static int read(byte[], long, java.nio.ByteBuffer, int);
    public static int write(byte[], long, java.nio.ByteBuffer, int);
    public static int delete(byte[]);
    public static int mkdir(byte[]);
}
-keepclassmembers class com.quixotic7.remotefm1.ai.BasicPitchRunner {
    long handle;
}

# 3. WebView @JavascriptInterface bridges (managers/ManagerBridge.kt, ManagerPage.kt).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.quixotic7.remotefm1.managers.** { *; }

# 4. Google AI Edge LiteRT runtime (uses JNI & reflective dispatchers for GPU/NPU plugins).
-keep class com.google.ai.edge.litert.** { *; }
-dontwarn com.google.ai.edge.litert.**

# 5. AndroidX WebKit / Oboe / org.json / test-only reflective lookup guard.
-keep class org.json.** { *; }
-dontwarn androidx.test.platform.app.InstrumentationRegistry

# 6. Transitive AndroidX Room / WorkManager / Startup (pulled by litert-npu-runtime-qualcomm;
#    Room reflectively instantiates *_Impl via canonicalName + "_Impl" on app startup).
-keep class androidx.work.impl.WorkDatabase { *; }
-keep class androidx.work.impl.WorkDatabase_Impl { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}
-keep class * extends androidx.startup.Initializer {
    public <init>();
}
