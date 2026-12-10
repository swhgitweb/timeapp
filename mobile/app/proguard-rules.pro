# Retrofit + Gson 反射所需的通用规则
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.focus.mobile.data.model.** { *; }
-dontwarn okhttp3.**
-dontwarn retrofit2.**
