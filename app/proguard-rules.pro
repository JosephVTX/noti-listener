# Kotlin stdlib se mantiene; todo lo demas es API del sistema.
-keep class com.noti.listener.** { *; }
-keepclassmembers class * extends android.app.Service { *; }
-dontwarn org.jetbrains.annotations.**
