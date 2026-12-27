# Keep Android manifest components & app models intact under R8 minification
-keep public class com.sandeep.bulksmsdeleter.MainActivity { *; }
-keep public class com.sandeep.bulksmsdeleter.ChatActivity { *; }
-keep public class com.sandeep.bulksmsdeleter.WalkieTalkieActivity { *; }
-keep public class com.sandeep.bulksmsdeleter.SpaceGalaxyView { *; }
-keep public class com.sandeep.bulksmsdeleter.AppSecurity { *; }
-keep public class com.sandeep.bulksmsdeleter.AppPrefs { *; }
-keep public class com.sandeep.bulksmsdeleter.OtpCopyReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.SmsReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.MmsReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.HeadlessSmsSendService { *; }
-keep class com.sandeep.bulksmsdeleter.SmsItem { *; }
-keep class com.sandeep.bulksmsdeleter.SmsRow { *; }
-keep class com.sandeep.bulksmsdeleter.DeleteResult { *; }
-keep class com.sandeep.bulksmsdeleter.WalkiePeer { *; }

# Strip debug/verbose/info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int d(...);
    public static int v(...);
    public static int i(...);
}

# Re-package obfuscated classes cleanly
-repackageclasses ''
-dontwarn kotlin.**
