import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.jetbrains.compose.desktop.application.tasks.AbstractJPackageTask
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig
import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlin.serialization)
}

val generateBuildConfig by tasks.registering(GenerateBuildConfigTask::class) {
    // the web and Mac apps, deployed and installed between two versions, show their commit too (e.g. 1.8+79b1322): given
    // by deploy-web.yml and install-on-mac.sh, rather than read from git here, for a commit not to recompile everything
    // while developing
    versionName.set(
        libs.versions.app.versionName.zip(providers.gradleProperty("appCommit").orElse("")) { version, commit ->
            if (commit.isEmpty()) version else "$version+${commit.take(7)}"
        }
    )
    outputDir.set(layout.buildDirectory.dir("generated/buildconfig/commonMain/kotlin"))
}

// The Mac app's Google client (of the "Desktop app" type), for the cloud sync. In local.properties rather than here, as
// it comes with a secret, which GitHub would flag:
// googleDesktopClientId=....apps.googleusercontent.com
// googleDesktopClientSecret=...
val localProperties = providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText
    .orElse("")
    .map { text -> Properties().apply { load(text.reader()) } }
val generateGoogleDesktopClient by tasks.registering(GenerateGoogleDesktopClientTask::class) {
    clientId.set(localProperties.map { it.getProperty("googleDesktopClientId", "").trim() })
    clientSecret.set(localProperties.map { it.getProperty("googleDesktopClientSecret", "").trim() })
    outputDir.set(layout.buildDirectory.dir("generated/googleclient/desktopMain/kotlin"))
}

kotlin {
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    compilerOptions {
        freeCompilerArgs.apply {
            add("-opt-in=kotlin.uuid.ExperimentalUuidApi")
            add("-opt-in=kotlin.time.ExperimentalTime")
        }
    }
    
    // the app itself is :androidApp
    android {
        namespace = "com.tambapps.pokemon.alakastats.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }
        // for the Compose resources
        androidResources {
            enable = true
        }
        // runs commonTest on the JVM too
        withHostTest {}
    }
    
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }
    
    // the Mac app
    jvm("desktop") {
        compilerOptions {
            // the one of the com.tambapps.pokemon libraries
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    // videoRecorderMain: what the iOS and Mac apps share to read battle videos
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
        common {
            group("videoRecorder") {
                withJvm()
                group("ios") {
                    withIos()
                }
            }
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("composeApp")
        browser {
            val rootDirPath = project.rootDir.path
            val projectDirPath = project.projectDir.path
            commonWebpackConfig {
                outputFileName = "composeApp.js"
                devServer = (devServer ?: KotlinWebpackConfig.DevServer()).apply {
                    static = (static ?: mutableListOf()).apply {
                        // Serve sources to debug inside browser
                        add(rootDirPath)
                        add(projectDirPath)
                    }
                }
            }
            // browser tests need a real browser, e.g. for IndexedDB
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
        }
        binaries.executable()
    }
    
    sourceSets {
        val desktopMain by getting
        val desktopTest by getting

        desktopMain.kotlin.srcDir(generateGoogleDesktopClient)
        commonMain {
            kotlin.srcDir(generateBuildConfig)
        }
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.kstore.file)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.playServices.auth)
        }
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.arrow.core)
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kstore)
            implementation(libs.ktor.client.contentNegotiation)
            implementation(libs.ktor.serialization.kotlinxJson)
            implementation(libs.pokemon.sdReplayLogVisitor)
            implementation(libs.pokemon.pokepasteParser)
            implementation(libs.pokemon.pokeApi.client)
            implementation(libs.pokemon.championsEngine)
            implementation(libs.serialization.json)
            // kstore-file brings an older one, compiled against an older kotlinx-serialization-json: it crashes at launch
            // on iOS (IrLinkageError) when reading the teams
            implementation(libs.serialization.json.io)
            implementation(libs.navigation3.ui)
            implementation(libs.androidx.lifecycle.viewmodelNavigation3)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.ktor.client.core)
            implementation(libs.koalaplot.core)
            implementation(libs.filekit.dialogs)
            implementation(libs.filekit.core)
            implementation(libs.filekit.coil)
            implementation(libs.filekit.dialogs.compose)
            implementation(libs.swmansion.wheelPicker)
        }
        val videoRecorderMain by getting
        videoRecorderMain.dependencies {
            implementation(project(":recorder"))
        }
        iosMain.dependencies {
            implementation(libs.kstore.file)
            implementation(libs.ktor.client.darwin)
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            // Dispatchers.Main, for the view models
            implementation(libs.kotlinx.coroutines.swing)
            // to call macOS, for the web view
            implementation(libs.jna)
            implementation(libs.kstore.file)
            implementation(libs.ktor.client.okhttp)
        }
        desktopTest.dependencies {
            implementation(libs.compose.uiTest)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.client.mock)
        }
        wasmJsMain.dependencies {
            implementation(libs.ktor.client.js)
            implementation(libs.kotlinx.browser)
        }
        wasmJsTest.dependencies {
            implementation(libs.compose.uiTest)
        }
    }
}

dependencies {
    // for the previews in Android Studio
    "androidRuntimeClasspath"(libs.compose.uiTooling)
}

// The native program reading the videos of the Mac app, put where Compose takes the files to bundle in the app
val macRecorderResources = layout.buildDirectory.dir("macRecorder")
val syncMacRecorder by tasks.registering(Sync::class) {
    dependsOn(":recorder:linkReleaseExecutableMacosArm64")
    from(project(":recorder").layout.buildDirectory.file("bin/macosArm64/releaseExecutable/alakastats-recorder.kexe"))
    rename { it.removeSuffix(".kexe") }
    into(macRecorderResources.map { it.dir("macos-arm64") })
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(syncMacRecorder) }
// jpackage makes the .app, and doesn't keep the permission to execute the files it bundles
tasks.withType<AbstractJPackageTask>().configureEach {
    val directory = destinationDir
    doLast {
        directory.get().asFile.walk().filter { it.name == "alakastats-recorder" }.forEach { it.setExecutable(true) }
    }
}

// The Mac app: ./gradlew :composeApp:run starts it, :composeApp:createDistributable makes a .app with its own Java runtime
compose.desktop {
    application {
        mainClass = "com.tambapps.pokemon.alakastats.MainKt"
        // the Java that runs the app and that the .app bundles, rather than Gradle's: Java 21.0.2, the last 21 of
        // Oracle's OpenJDK builds, crashes on Apple Silicon while compiling some methods (JDK-8310844). Only looked for
        // on a Mac, for the web's CI not to download it
        if (System.getProperty("os.name").startsWith("Mac")) {
            javaHome = javaToolchains.launcherFor {
                languageVersion.set(JavaLanguageVersion.of(25))
                vendor.set(JvmVendorSpec.ADOPTIUM)
            }.get().metadata.installationPath.asFile.absolutePath
        }
        // JNA and Skiko load native libraries, which Java warns about otherwise
        jvmArgs("--enable-native-access=ALL-UNNAMED")
        nativeDistributions {
            // not just Alakastats: it's the name of the iPad app, that may be on the Mac too. Known by
            // iosApp/install-on-mac.sh, which installs this one
            packageName = "Alakastats Desktop"
            packageVersion = libs.versions.app.versionName.get()
            // what :composeApp:suggestRuntimeModules tells
            modules("java.instrument", "java.management", "jdk.httpserver", "jdk.security.auth", "jdk.unsupported")
            appResourcesRootDir.set(macRecorderResources)
            macOS {
                bundleID = "com.tambapps.pokemon.alakastats.desktop"
                iconFile.set(project.file("src/desktopMain/icons/app-icon.icns"))
            }
        }
    }
}

// The development and production executables are synced into the same directory, each sync copying only what changed
// in its own executable: after a build of the other one, some of its files stay (e.g. the JS glue code) and the page
// fails to load (LinkError: function import requires a callable). The directory is cleared when switching
val wasmPackageDir = rootProject.layout.buildDirectory.dir("wasm/packages/${project.name}/kotlin")
listOf("Development", "Production").forEach { mode ->
    val clear = tasks.register<ClearOtherWasmExecutableTask>("wasmJsClearFor${mode}ExecutableSync") {
        this.mode.set(mode)
        syncDirectory.set(wasmPackageDir)
        markerFile.set(rootProject.layout.buildDirectory.file("wasm/packages/${project.name}/synced-executable.txt"))
    }
    tasks.matching { it.name == "wasmJs${mode}ExecutableCompileSync" }.configureEach { dependsOn(clear) }
}

abstract class ClearOtherWasmExecutableTask : DefaultTask() {
    @get:Input
    abstract val mode: Property<String>

    @get:Internal
    abstract val syncDirectory: DirectoryProperty

    @get:Internal
    abstract val markerFile: RegularFileProperty

    init {
        // cheap, and what it checks isn't an input
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun clear() {
        val marker = markerFile.get().asFile
        if (marker.exists() && marker.readText() == mode.get()) return
        // the sync then sees its outputs removed, and copies everything
        syncDirectory.get().asFile.deleteRecursively()
        marker.parentFile.mkdirs()
        marker.writeText(mode.get())
    }
}

abstract class GenerateGoogleDesktopClientTask : DefaultTask() {
    @get:Input
    abstract val clientId: Property<String>

    @get:Input
    abstract val clientSecret: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val file = outputDir.get().asFile
            .resolve("com/tambapps/pokemon/alakastats/GoogleDesktopClient.kt")
        file.parentFile.mkdirs()
        file.writeText(
            """
            package com.tambapps.pokemon.alakastats

            /** Blank when not in local.properties */
            internal object GoogleDesktopClient {
                const val ID = "${clientId.get()}"
                const val SECRET = "${clientSecret.get()}"
            }
            """.trimIndent()
        )
    }
}

abstract class GenerateBuildConfigTask : DefaultTask() {
    @get:Input
    abstract val versionName: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val file = outputDir.get().asFile
            .resolve("com/tambapps/pokemon/alakastats/AppBuildConfig.kt")
        file.parentFile.mkdirs()
        file.writeText(
            """
            package com.tambapps.pokemon.alakastats

            object AppBuildConfig {
                const val VERSION_NAME = "${versionName.get()}"
            }
            """.trimIndent()
        )
    }
}

