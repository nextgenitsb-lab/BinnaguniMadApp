# WebView Safe Rules
-keepclassmembers class * extends android.webkit.WebViewClient {
    public void *(android.webkit.WebView, java.lang.String);
}
-keepattributes *Annotation*
-keepattributes JavascriptInterface
