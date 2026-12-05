-keep class androidx.tracing.** { *; }
-keep class kotlin.** { *; }
-keep interface kotlin.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keep interface kotlinx.coroutines.** { *; }
-keep class androidx.lifecycle.ViewModelProvider** { *; }
-keep interface androidx.lifecycle.ViewModelProvider** { *; }
-keep interface javax.inject.** { *; }
-keep class javax.inject.** { *; }
-keep interface com.google.common.util.concurrent.ListenableFuture { *; }
-keep class androidx.lifecycle.ViewTree* { *; }
-keep class androidx.savedstate.ViewTree* { *; }
-keep interface androidx.lifecycle.LifecycleOwner { *; }
-keep class androidx.lifecycle.Lifecycle** { *; }
-keep class androidx.compose.runtime.** { *; }
-keep interface androidx.compose.runtime.** { *; }
-keep class androidx.compose.ui.** { *; }
-keep interface androidx.compose.ui.** { *; }
-keep class androidx.compose.foundation.** { *; }
-keep interface androidx.compose.foundation.** { *; }
-keep class androidx.compose.animation.** { *; }
-keep interface androidx.compose.animation.** { *; }
-keep class androidx.collection.** { *; }
-keep interface androidx.collection.** { *; }
-keep class androidx.activity.BackEventCompat { *; }
-keepclassmembers class androidx.activity.OnBackPressedDispatcher { public *; }

-keep class androidx.core.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.activity.** { *; }
-keep class androidx.savedstate.** { *; }
-keep class androidx.navigation3.** { *; }
-keep class androidx.compose.material3.** { *; }
-keep class com.simad.global_search.** {
    public <fields>;
    protected <fields>;
    public <methods>;
    protected <methods>;
    public <init>(...);
    protected <init>(...);
}
