import dev.detekt.gradle.Detekt
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidKotlinMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room3)
}

kotlin {
    // Shared code as an Android library; the installable app shell lives in :androidApp (AGP 9 split).
    android {
        namespace = "de.voculupo.historicalcamplayout.shared"
        compileSdk =
            libs.versions.android.compileSdk
                .get()
                .toInt()
        minSdk =
            libs.versions.android.minSdk
                .get()
                .toInt()
        androidResources {
            // Compose Multiplatform resources (strings, icons, fonts) are packaged as Android resources.
            enable = true
        }
    }

    jvm {
        mainRun {
            mainClass = "de.voculupo.historicalcamplayout.MainKt"
        }
    }

    sourceSets {
        // java.io code both platforms use; the default hierarchy has no shared android+jvm source set.
        androidMain { kotlin.srcDir("src/jvmAndAndroidMain/kotlin") }
        jvmMain { kotlin.srcDir("src/jvmAndAndroidMain/kotlin") }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.koin.android)
            // Signing in with Google, for sync.firebase.
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.play)
            implementation(libs.googleid)
        }
        commonMain.dependencies {
            api(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            api(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            api(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.serialization.json)
            // Already on the classpath through Material 3 (date picker).
            api(libs.kotlinx.datetime)
            implementation(libs.koin.core)
            implementation(libs.koin.compose.viewmodel)
            implementation(libs.navigation3.ui)
            implementation(libs.androidx.room3.runtime)
            implementation(libs.androidx.sqlite.bundled)
            // Only the package sync.firebase may use them; detekt checks that.
            implementation(libs.firebase.auth)
            implementation(libs.firebase.firestore)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.okhttp)
        }
        jvmTest.dependencies {
            implementation(libs.compose.uiTestJunit4)
            implementation(libs.koin.test)
        }
    }
}

dependencies {
    ktlintRuleset(libs.compose.rules.ktlint)
    add("kspAndroid", libs.androidx.room3.compiler)
    add("kspJvm", libs.androidx.room3.compiler)
}

// firebase-java-sdk brings its own copy of four androidx.savedstate classes. They are older than the real ones and would
// take their place, and then no Compose window opens on the desktop.
val foreignClassesRemoved: Attribute<Boolean> = Attribute.of("foreignClassesRemoved", Boolean::class.javaObjectType)

@CacheableTransform
abstract class RemoveForeignClasses : TransformAction<TransformParameters.None> {
    @get:InputArtifact
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val jar: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        val source = jar.get().asFile
        if (!source.name.startsWith("firebase-java-sdk-")) {
            outputs.file(jar)
            return
        }
        ZipFile(source).use { zip ->
            ZipOutputStream(outputs.file("clean-${source.name}").outputStream().buffered()).use { out ->
                zip.entries().asSequence().filterNot { it.isDirectory || it.name.startsWith("androidx/savedstate/") }.forEach {
                    out.putNextEntry(ZipEntry(it.name).apply { time = 0 })
                    zip.getInputStream(it).use { content -> content.copyTo(out) }
                    out.closeEntry()
                }
            }
        }
    }
}

dependencies {
    artifactTypes.named("jar") { attributes.attribute(foreignClassesRemoved, false) }
    registerTransform(RemoveForeignClasses::class) {
        from.attribute(foreignClassesRemoved, false).attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "jar")
        to.attribute(foreignClassesRemoved, true).attribute(ArtifactTypeDefinition.ARTIFACT_TYPE_ATTRIBUTE, "jar")
    }
}

configurations
    .matching { it.name in setOf("jvmRuntimeClasspath", "jvmTestRuntimeClasspath", "jvmCompileClasspath", "jvmTestCompileClasspath") }
    .configureEach { attributes.attribute(foreignClassesRemoved, true) }

room3 {
    // Checked in: a later version of the database is migrated from, and tested against, these.
    schemaDirectory("$projectDir/schemas")
}

detekt {
    buildUponDefaultConfig = true
    allRules = false
    parallel = true
    config.setFrom(files("$rootDir/detekt.yml"))
}

tasks.withType<Detekt>().configureEach {
    setSource(
        files(
            "src/commonMain/kotlin",
            "src/androidMain/kotlin",
            "src/jvmMain/kotlin",
            "src/jvmAndAndroidMain/kotlin",
            "src/commonTest/kotlin",
        ),
    )
    include("**/*.kt", "**/*.kts")
    exclude("**/build/**")
}

ktlint {
    version.set("1.8.0")
    filter {
        include("**/src/**/*.kt")
        include("**/*.kts")
        exclude("**/build/**")
        exclude { element -> element.file.path.contains("${File.separator}build${File.separator}") }
    }
}

compose.desktop {
    application {
        mainClass = "de.voculupo.historicalcamplayout.MainKt"
        // Google wants it for signing in. The repository is public, so releases get it from the build's environment.
        System.getenv("GOOGLE_DESKTOP_SECRET")?.takeIf { it.isNotBlank() }?.let { jvmArgs("-Dlagerplaner.googleSecret=$it") }

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            // Product name for desktop distributions.
            packageName = "Lagerplaner"
            packageVersion = System.getenv("APP_VERSION") ?: "1.0.0"
            description = "Zelt- und Lagerflaechenplanung fuer Maerkte"
            copyright = "(c) Benedikt Konrad"
            vendor = "Benedikt Konrad"
            // For Firebase, and jdk.httpserver for the way back from the browser after signing in.
            modules("java.compiler", "java.instrument", "java.management", "java.naming", "java.sql", "jdk.httpserver", "jdk.unsupported")

            macOS {
                bundleID = "de.voculupo.historicalcamplayout"
                iconFile.set(project.file("branding/macos/lagerplaner.icns"))
                // For the button on the page of an invitation link, docs/join.html.
                infoPlist {
                    extraKeysRawXml =
                        """
                        <key>CFBundleURLTypes</key>
                        <array><dict>
                          <key>CFBundleURLName</key><string>de.voculupo.historicalcamplayout.join</string>
                          <key>CFBundleURLSchemes</key><array><string>lagerplaner</string></array>
                        </dict></array>
                        """.trimIndent()
                }
            }

            linux {
                debMaintainer = "Benedikt Konrad"
                // Application menu entry; without it the installed app can only be started from a terminal.
                shortcut = true
                menuGroup = "Graphics"
                iconFile.set(project.file("branding/linux/lagerplaner.png"))
            }

            windows {
                // Desktop shortcut and start menu entry (MSI/EXE installer).
                shortcut = true
                menu = true
                menuGroup = "Lagerplaner"
                iconFile.set(project.file("branding/windows/lagerplaner.ico"))
            }
        }
    }
}

// The monkey UI tests run 150 random steps each over a UI with floating, shadowed panels; in the
// software renderer that can take longer than a minute, the coroutine test default, on CI runners.
tasks.withType<Test>().configureEach {
    // Test classes run side by side; half the cores, because rendering and the JVMs need some themselves.
    maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
    systemProperty("kotlinx.coroutines.test.default_timeout", "10m")
    // The UI tests look for German texts; without this they depend on the machine's language (CI runners are English).
    systemProperty("user.language", "de")
    systemProperty("user.country", "DE")
    // Changed reference images must run the comparison again, not reuse the last result.
    inputs.files(fileTree("src/jvmTest/golden")).withPropertyName("goldenImages").withPathSensitivity(PathSensitivity.RELATIVE)
    // Without the pictures of the last run, whose screens may be gone.
    val pictures =
        listOf("visual-diff", "visual-gallery").map {
            layout.buildDirectory
                .dir(it)
                .get()
                .asFile
        }
    doFirst { pictures.forEach { it.deleteRecursively() } }
}
