# Keep JavascriptInterface methods so they survive any future minification
-keepclassmembers class com.example.naukriupdater.MainActivity$AndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
