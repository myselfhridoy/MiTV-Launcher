# Keep Launcher Activities, BootReceiver & Custom TV RecyclerViews safe under R8
-keep class com.tx3mini.mitvlauncher.MainActivity { *; }
-keep class com.tx3mini.mitvlauncher.FakeHomeActivity { *; }
-keep class com.tx3mini.mitvlauncher.BootReceiver { *; }
-keep class com.tx3mini.mitvlauncher.HomeInterceptorService { *; }
-keep class com.tx3mini.mitvlauncher.ui.TvGridRecyclerView { *; }
-keep class com.tx3mini.mitvlauncher.ui.TvHorizontalRecyclerView { *; }
-keep class com.tx3mini.mitvlauncher.util.DefaultLauncherHelper$Api29RoleHelper { *; }

-keepclasseswithmembers class * extends androidx.recyclerview.widget.RecyclerView$ViewHolder {
    public <init>(android.view.View);
}

-keepclasseswithmembers class * extends android.view.View {
    public <init>(android.content.Context);
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
}

# Remove verbose debug logs in release APK
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
