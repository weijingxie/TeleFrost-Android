# Keep TeleFrost bridge entrypoints and kotlinx.serialization schemas under R8 full mode.
-keep class com.telefrost.customui.bridge.CustomHookBootstrap {
    public static void install(android.app.Application);
    public static *;
}

-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.telefrost.customui.config.**$$serializer { *; }
-keepclassmembers class com.telefrost.customui.config.** {
    *** Companion;
}
-keepclasseswithmembers class com.telefrost.customui.config.** {
    kotlinx.serialization.KSerializer serializer(...);
}
