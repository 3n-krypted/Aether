# Shizuku UserService & AIDL IPC
-keep class dev.aether.core.shizuku.PrivilegedUserService { *; }
-keep class dev.aether.core.shizuku.IPrivilegedService** { *; }
-keep class dev.aether.core.shizuku.ITaskVisibilityCallback** { *; }
-keep class dev.aether.core.shizuku.ShellResult { *; }
-keep class rikka.shizuku.** { *; }

# Kotlinx Serialization models & polymorphic discriminators
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.aether.feature.**$$serializer { *; }
-keepclassmembers class dev.aether.feature.** {
    *** Companion;
}
-keepclasseswithmembers class dev.aether.feature.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class dev.aether.app.update.**$$serializer { *; }
-keepclassmembers class dev.aether.app.update.** {
    *** Companion;
}
-keepclasseswithmembers class dev.aether.app.update.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# WallpaperService, ThemeGuardService, AppWidgetProviders & Receivers
-keep class dev.aether.feature.wallpapers.service.AetherWallpaperService { *; }
-keep class dev.aether.feature.themes.guard.** { *; }
-keep class dev.aether.feature.widgets.provider.** { *; }
