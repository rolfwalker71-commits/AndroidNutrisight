# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class ch.rolfwalker.nutrisight.**$$serializer { *; }
-keepclassmembers class ch.rolfwalker.nutrisight.** {
    *** Companion;
}
-dontwarn org.slf4j.**
-dontwarn com.gemalto.jp2.**
# ML Kit (barcode scanner) finds its components by reflection. Without these rules R8 strips their constructors and
# BarcodeScanning.getClient() throws a NullPointerException in release builds.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
