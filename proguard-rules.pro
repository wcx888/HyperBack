# LSPosed loads Module from META-INF/xposed/java_init.list after R8.
# Preserve callbacks, reflective lookups, IPC interfaces and JNI names.
-keep class dev.hyperback.gestures.** { *; }
-keep class com.leaf.hyperdragshare.** { *; }
-keep class org.luckypray.dexkit.** { *; }
-keep class io.github.libxposed.service.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

-keep class com.sevtinge.hyperceiler.libhook.rules.home.other.NativeHomeHooksOS4 { *; }
