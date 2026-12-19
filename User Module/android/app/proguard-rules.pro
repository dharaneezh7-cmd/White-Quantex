# Add project specific ProGuard rules here.

# Keep Gson models and Retrofit DTOs
-keep class com.whitequantex.app.data.model.** { *; }
-keepclassmembers class com.whitequantex.app.data.model.** { *; }
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses

# Keep Retrofit services
-keep interface com.whitequantex.app.data.remote.** { *; }

# Socket.IO rules
-keep class io.socket.** { *; }
-keep class org.json.** { *; }
