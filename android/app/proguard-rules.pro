# kotlinx.serialization: los serializadores generados se buscan por reflexión en el companion
-keepattributes *Annotation*, InnerClasses, Signature, Exceptions
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}

# Retrofit usa la firma genérica de las funciones suspend del API
-keep,allowobfuscation,allowshrinking interface retrofit2.Call
-keep,allowobfuscation,allowshrinking class retrofit2.Response
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation

# youtubedl-android deserializa la información de vídeo con Jackson
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**

# jaudiotagger referencia clases de AWT/ImageIO que no existen en Android
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
