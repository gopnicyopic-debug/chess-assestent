# Preserve JavaScript bridge entry points: their method names are called from panel.html/arrows.html.
-keepattributes *Annotation*
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# These bridge classes are exposed to JavaScript by name from WebView.
-keep class com.example.chessassist.OverlayService$Bridge { *; }
-keep class com.example.chessassist.NativeEngine { *; }
-keep class com.example.chessassist.Music$Bridge { *; }

# Keep useful source/line information in obfuscated crash reports.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
