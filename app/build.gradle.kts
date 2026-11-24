import java.io.File
import java.net.URL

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
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = true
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

// ---------------------------------------------------------------------------
// 데모용 예제 모델 준비
//
// 직접 학습한 모델이 나오기 전까지 LiteRT 예제(EfficientNet-Lite0)를 그대로 사용한다.
//  - assets/models/trash_model.tflite 가 없으면 로컬 예제 사본을 복사하고,
//    없으면 원본 URL 에서 내려받는다.
//  - 라벨은 assets/models/labels.txt (앞 N개 인덱스만 사용) 를 쓴다.
//  - 모델이 준비된 뒤에는 아무 일도 하지 않으므로, 이후에는 파일만 교체하면 된다.
// ---------------------------------------------------------------------------
tasks.register("syncTrashModel") {
    // 구성 캐시(configuration cache) 직렬화를 위해 값은 모두 지역 변수로 고정한다.
    val target = file("src/main/assets/models/trash_model.tflite")
    val localSource = File(
        "/home/tmsong/litert-samples/samples/litert/image_classification/kotlin_cpu_gpu/android" +
            "/app/src/main/assets/efficientnet_lite0.tflite"
    )
    val remoteSource =
        "https://storage.googleapis.com/ai-edge/interpreter-samples/image_classification/android/efficientnet_lite0.tflite"

    outputs.file(target)

    doLast {
        if (target.exists() && target.length() > 0L) {
            println("trash_model.tflite 이미 준비됨 (${target.length() / 1024L / 1024L}MB)")
        } else if (localSource.exists()) {
            target.parentFile.mkdirs()
            localSource.copyTo(target, overwrite = true)
            println("trash_model.tflite <- 로컬 예제 모델 복사 완료")
        } else {
            target.parentFile.mkdirs()
            println("trash_model.tflite <- 원본 URL 에서 다운로드")
            val connection = URL(remoteSource).openConnection()
            connection.connectTimeout = 30_000
            connection.readTimeout = 30_000
            connection.getInputStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }
}

tasks.named("preBuild").configure { dependsOn("syncTrashModel") }
