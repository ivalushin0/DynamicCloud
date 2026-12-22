-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class app.dynamiccloud.** {
    *** Companion;
}
-keepclasseswithmembers class app.dynamiccloud.** {
    kotlinx.serialization.KSerializer serializer(...);
}
