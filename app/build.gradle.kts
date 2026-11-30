plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.mpteam4.seoulrecyclingguide"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.mpteam4.seoulrecyclingguide"
        minSdk = 24
        targetSdk = 37
        versionCode = 3
        versionName = "1.0.2"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    implementation(libs.litert)
    // litert-support 는 매니페스트 병합이 깨져서(=uses-native-library/Play Asset Delivery) 쓰지 않는다.
    // MetadataExtractor 는 litert-metadata 만으로 사용 가능하다.
    implementation(libs.litert.metadata)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
