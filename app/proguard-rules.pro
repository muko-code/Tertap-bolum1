# Add project specific ProGuard rules here.
# By default, the flags in this file are appended to flags specified
# in android-sdk/tools/proguard/proguard-android.txt
# You can edit the include path and order by changing the proguardFiles
# directive in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable

# Preserve class-relative lookups of the bundled /tertap/ pattern tables.
-keep class com.tertap.core.editor.TurkishHyphenationEngine { *; }
-keep class com.tertap.core.editor.EnglishHyphenationEngine { *; }

# BookStore, TertapAndroidBridge and TertapSerializer persist enum names.
# WriterBar also stores the chosen extra key by name in SharedPreferences.
-keep enum com.tertap.app.writer.Book$Status { *; }
-keep enum com.tertap.app.writer.Book$Type { *; }
-keep enum com.tertap.app.writer.Book$Align { *; }
-keep enum com.tertap.core.document.RunStyle { *; }
-keep enum com.tertap.app.writer.TertapKeyAction { *; }

# Android restores view state by class name and reads the CREATOR field.
-keep class com.tertap.app.writer.TertapEditorView$SavedState {
    public static final android.os.Parcelable$Creator CREATOR;
}
