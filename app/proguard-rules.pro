# ProGuard / R8 rules for ForkAlloy Xposed module.

# Keep serialized fields on reachable protobuf lite messages so RawMessageInfo reflection stays valid,
# without pinning unused generated protobuf classes, builders, or getters.
-keepclassmembers class * extends com.google.protobuf.GeneratedMessageLite {
    <fields>;
}

# Preserve Fingerprint names used by Fingerprint.cacheKey and test reporting.
-keepnames class * extends io.github.nexalloy.morphe.Fingerprint

# Extension views, preferences, drawables, fragments, and static inclusion checks loaded reflectively.
-keep class app.morphe.extension.** extends android.view.View {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class app.morphe.extension.** extends android.preference.Preference {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class app.morphe.extension.** extends android.graphics.drawable.Drawable {
    public <init>(...);
}
-keep class app.morphe.extension.** extends android.app.Fragment {
    public <init>();
}
-keep class app.morphe.extension.youtube.patches.SettingsMenuFilterPatch {
    <clinit>();
}
-keep class app.morphe.extension.music.patches.SettingsMenuFilterPatch {
    <clinit>();
}
-keepclassmembers class app.morphe.extension.** {
    public static boolean isPatchIncluded();
}
-keepclassmembers class app.morphe.extension.shared.Utils {
    public static java.lang.String getPatchesReleaseVersion();
}

# Preserve libxposed module entry points and service bindings.
-adaptresourcefilecontents META-INF/xposed/java_init.list
-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}
