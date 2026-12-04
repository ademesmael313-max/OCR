# Keep Tesseract4Android & Leptonica JNI classes
-keep class com.googlecode.tesseract.android.** { *; }
-keep class com.googlecode.leptonica.android.** { *; }

# Keep PdfBox-Android internal reflection/font tables
-keep class com.tom_roush.** { *; }
-dontwarn com.tom_roush.**
-dontwarn org.bouncycastle.**

# Keep Kotlinx Serialization generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.amharic.ocr.model.**$$serializer { *; }
-keepclassmembers class com.amharic.ocr.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.amharic.ocr.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
