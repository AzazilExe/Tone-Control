-repackageclasses 'a'
-allowaccessmodification
-mergeinterfacesaggressively
-overloadaggressively
-optimizationpasses 5
-renamesourcefileattribute SourceFile
-keepattributes !SourceFile,!LineNumberTable
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int i(...);
    public static int w(...);
    public static int d(...);
    public static int e(...);
}
