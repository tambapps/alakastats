import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest

// Reads recordings of Pokémon Champions battles into battle sheets. Only the iOS app uses it (and so the iOS app
// run on a Mac): the other platforms don't even compile it
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    iosArm64()
    iosSimulatorArm64()
    // to run the Apple part on this Mac, on a real video (see appleTest)
    macosArm64()
    // to run the tests of the analysis quickly
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.serialization.json)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// ./gradlew :recorder:macosArm64Test -PrecorderVideo=/path/to/video.mp4 reads that video
tasks.withType<KotlinNativeTest>().configureEach {
    providers.gradleProperty("recorderVideo").orNull?.let { environment("RECORDER_VIDEO", it) }
}
