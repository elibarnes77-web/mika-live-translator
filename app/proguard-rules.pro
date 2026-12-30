# ONNX Runtime runs the Kokoro voice.
-keep class ai.onnxruntime.** { *; }
-dontwarn ai.onnxruntime.**

# sherpa-onnx Whisper recognition.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# JNI entry points.
-keep class com.livetranslator.app.translate.NativeMt { *; }
-keep class io.lumavoice.soft.Speech { *; }
-keep class io.lumavoice.soft.LanguagePhones { *; }
-keep class io.lumavoice.soft.** { *; }
