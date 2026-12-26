# Nebula VPN ProGuard / R8 Rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod

# kotlinx.serialization
-keep,includedescriptorclasses class app.nebula.vpn.core.model.**$$serializer { *; }
-keepclassmembers class app.nebula.vpn.core.model.** {
    *** Companion;
}
-keepclasseswithmembers class app.nebula.vpn.core.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class app.nebula.vpn.core.model.** { *; }
-keep class app.nebula.vpn.core.theme.** { *; }
-keep,includedescriptorclasses class app.nebula.vpn.core.update.**$$serializer { *; }
-keepclassmembers class app.nebula.vpn.core.update.** {
    *** Companion;
}
-keep class app.nebula.vpn.core.update.** { *; }
-keep,includedescriptorclasses class app.nebula.vpn.core.catalog.**$$serializer { *; }
-keepclassmembers class app.nebula.vpn.core.catalog.** {
    *** Companion;
}
-keep class app.nebula.vpn.core.catalog.** { *; }

# Appearance / Button Studio serializable models
-keep,includedescriptorclasses class app.nebula.vpn.ui.appearance.**$$serializer { *; }
-keepclassmembers class app.nebula.vpn.ui.appearance.** {
    *** Companion;
}
-keep class app.nebula.vpn.ui.appearance.Face { *; }
-keep class app.nebula.vpn.ui.appearance.ButtonDesign { *; }
-keep class app.nebula.vpn.ui.appearance.StudioLibrary { *; }

# Lottie vector animations (custom buttons / TGS stickers)
-keep class com.airbnb.lottie.** { *; }
-dontwarn com.airbnb.lottie.**

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# libbox JNI bindings (sing-box gomobile AAR)
-keep class io.nekohasekai.libbox.** { *; }
-keep class go.** { *; }
-dontwarn io.nekohasekai.libbox.**
-dontwarn go.**
