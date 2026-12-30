# ML Kit and Play Services ship consumer rules. Keep model entry points that R8
# can otherwise strip when accessed through Play Services.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# ONNX Runtime is loaded only after the optional Lingala pack is downloaded.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# Mika's voice is packaged in the APK. JNI looks up this exact class name.
-keep class io.lumavoice.soft.Speech { *; }
-keep class io.lumavoice.soft.** { *; }
