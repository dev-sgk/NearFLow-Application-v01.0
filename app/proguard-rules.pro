# ProGuard rules for Nerzo
-renamesourcefileattribute SourceFile
-keepattributes SourceFile,LineNumberTable

# Strip verbose debug logs in minified release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Razorpay Checkout SDK requirements
-keepclassmembers class com.nascraft.nerzo.MainActivity {
    public void onPaymentSuccess(...);
    public void onPaymentError(...);
}
-keep class com.razorpay.** { *; }
-dontwarn com.razorpay.**
