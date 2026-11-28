# Keep Launcher Activity & RecyclerView internals safe under aggressive R8 shrinking
-keep class com.tx3mini.mitvlauncher.MainActivity { *; }
-keepclasseswithmembers class * extends androidx.recyclerview.widget.RecyclerView$ViewHolder {
    public <init>(android.view.View);
}

# Remove verbose debug logs in release APK for smaller size & faster execution on TX3 Mini
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
}
