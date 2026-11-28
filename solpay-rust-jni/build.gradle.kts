plugins {
  alias(libs.plugins.android.library)
}

android {
  namespace = "com.example.rust"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }

  sourceSets {
    getByName("main") {
      // Prebuilt Rust JNI libraries compiled via `cargo-ndk` are placed here:
      // solpay-rust-jni/src/main/jniLibs/{arm64-v8a,armeabi-v7a,x86_64}/libsolpay_rust_core.so
      jniLibs.srcDirs("src/main/jniLibs")
    }
  }
}

dependencies {
  implementation(libs.bouncycastle.prov)
  testImplementation(libs.junit)
}
