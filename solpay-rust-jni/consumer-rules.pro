# Keep JNI native bridge symbols intact under R8/ProGuard minification
-keep class com.example.rust.SolPayRustNative {
    native <methods>;
    public static <methods>;
}
