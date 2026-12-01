-keep class app.sada.shell.** { *; }

-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

# JNI_OnLoad in libadb registers this class's methods by name
-keep class app.sada.adb.PairingContext {
    native <methods>;
}

-assumenosideeffects class android.util.Log {
    public static *** d(...);
}
