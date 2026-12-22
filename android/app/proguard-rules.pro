# Squartor Release R8 / ProGuard Rules
# Preserves JNI, WebView @JavascriptInterface, Vitro/Kyant0 reflection hooks,
# QuickJS bindings, Jsoup selectors, and readable line numbers.

-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# ── QuickJS (io.github.dokar3:quickjs-kt) JNI native <-> Kotlin callbacks ──
-keep class com.dokar.quickjs.** { *; }
-keep interface com.dokar.quickjs.** { *; }
-dontwarn com.dokar.quickjs.**

# ── Vitro & Kyant0 Liquid Glass (reflection accesses GlassBackdrop layer/coords/ctor) ──
# 注：Maven groupId 为 io.github.kyant0，实际源码包名为 com.kyant.backdrop.*
-keep class io.github.itshedimisawi.vitro.** { *; }
-keep interface io.github.itshedimisawi.vitro.** { *; }
-keep class com.kyant.backdrop.** { *; }
-keep interface com.kyant.backdrop.** { *; }
-dontwarn io.github.itshedimisawi.vitro.**
-dontwarn com.kyant.backdrop.**

# ── WebView @JavascriptInterface (FixedLayoutOffscreenRasterizer __sqFxlBridge & LegadoWebViewSessionFetcher) ──
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.squartor.reader.ui.reader.FixedLayoutOffscreenRasterizer$SqFxlPaintBridge { *; }
-keep class com.squartor.reader.novel.LegadoWebViewSessionFetcher$FetchBridgeJsApi { *; }

# ── App model enums & serialization helpers ──
-keepclassmembers enum com.squartor.reader.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
    public static kotlin.enums.EnumEntries getEntries();
}

# ── Jsoup (Legado & Venera HTML DOM selectors) ──
-keep class org.jsoup.** { *; }
-dontwarn org.jsoup.**

# ── Prevent R8 single-callsite re-inlining that pushes mega-composables over ART/R8 register spill limits ──
-keepclassmembers,allowobfuscation class com.squartor.reader.ui.screens.OnlineComicDetailPageKt {
    *** OnlineComicDetailMainBody*(...);
    *** OnlineComicDetailTopHeaderColumn*(...);
    *** OnlineComicDetailSlotAmbientGlowLayer*(...);
    *** OnlineComicDetailFlightOverlays*(...);
    *** OnlineComicDetailShelfSheetHost*(...);
}
-keepclassmembers,allowobfuscation class com.squartor.reader.ui.screens.ShelfScreenKt {
    *** ShelfTopBarOverlaySection*(...);
    *** ShelfHeaderMenusHost*(...);
}

# ── OkHttp 4 & Okio optional platform integrations ──
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-dontwarn java.lang.invoke.**
