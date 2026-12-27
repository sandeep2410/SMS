# Keep Android manifest components & app models intact under R8 minification
-keep public class com.sandeep.bulksmsdeleter.MainActivity { *; }
-keep public class com.sandeep.bulksmsdeleter.ChatActivity { *; }
-keep public class com.sandeep.bulksmsdeleter.WalkieTalkieActivity { *; }
-keep public class com.sandeep.bulksmsdeleter.SettingsActivity { *; }
-keep public class com.sandeep.bulksmsdeleter.SpaceGalaxyView { *; }
-keep public class com.sandeep.bulksmsdeleter.AppSecurity { *; }
-keep public class com.sandeep.bulksmsdeleter.AppPrefs { *; }
-keep public class com.sandeep.bulksmsdeleter.FeatureFlags { *; }
-keep public class com.sandeep.bulksmsdeleter.RichTextFormatter { *; }
-keep public class com.sandeep.bulksmsdeleter.FoldersDb { *; }
-keep class com.sandeep.bulksmsdeleter.SmsFolder { *; }
-keep public class com.sandeep.bulksmsdeleter.LinkSafety { *; }
-keep public class com.sandeep.bulksmsdeleter.SmartContextExtractor { *; }
-keep public class com.sandeep.bulksmsdeleter.PinnedAvatarAdapter { *; }
-keep class com.sandeep.bulksmsdeleter.SmartInsight { *; }
-keep public class com.sandeep.bulksmsdeleter.OtpCopyReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.MarkReadReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.DirectReplyReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.SmsStatusReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.ScheduledSmsReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.MessageReminderReceiver { *; }
-keep public class com.sandeep.bulksmsdeleter.SmsWidgetProvider { *; }
-keep public class com.sandeep.bulksmsdeleter.MmsReader { *; }
-keep public class com.sandeep.bulksmsdeleter.SmsSegmentCalculator { *; }
-keep class com.sandeep.bulksmsdeleter.SmsSegmentInfo { *; }
-keep public class com.sandeep.bulksmsdeleter.CsvExporter { *; }
-keep class com.sandeep.bulksmsdeleter.SpendSummary { *; }
-keep class com.sandeep.bulksmsdeleter.ScheduledSms { *; }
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
