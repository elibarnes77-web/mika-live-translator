# ML Kit and Play Services ship consumer rules. Keep model entry points that R8
# can otherwise strip when accessed through Play Services.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.**

# ONNX Runtime is the single speech and Lingala runtime.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# These names are referenced by JNI. Merge with the app's release rules.
-keep class io.lumavoice.soft.Speech { *; }
-keep class io.lumavoice.soft.LanguagePhones { *; }
-keep class io.lumavoice.soft.** { *; }
