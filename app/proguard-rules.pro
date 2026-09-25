# Only relevant if you turn on minification for release builds.

# ONNX Runtime uses JNI and reflection.
-keep class ai.onnxruntime.** { *; }

# DJL tokenizers: JNI entry points must keep their exact names/signatures.
-keep class ai.djl.huggingface.tokenizers.** { *; }
-keep class ai.djl.util.** { *; }

-dontwarn ai.djl.**
-dontwarn org.slf4j.**
-dontwarn org.apache.commons.compress.**
-dontwarn com.sun.jna.**
