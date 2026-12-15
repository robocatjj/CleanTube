-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
}

# MediaServiceCore & SharedModules (SmartTube engine)
-keep class com.liskovsoft.** { *; }
-keep class com.eclipsesource.v8.** { *; }
-keep class retrofit2.** { *; }
-keep class com.google.gson.** { *; }
-keep class com.jayway.jsonpath.** { *; }
-keep class okhttp3.** { *; }
-keep class okio.** { *; }

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }

-dontwarn com.liskovsoft.**
-dontwarn org.chromium.net.**
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
-dontwarn com.google.gson.**
-dontwarn com.jayway.jsonpath.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.slf4j.**
-dontwarn sun.net.spi.nameservice.**
