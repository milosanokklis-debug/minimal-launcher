import javax.inject.Inject
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val buildNumber = providers.gradleProperty("versionCode").map(String::toInt).getOrElse(1)
val updateUrl = providers.gradleProperty("updateUrl")
    .getOrElse("https://api.github.com/repos/milosanokklis-debug/minimal-launcher/releases/latest")

val releaseSigning = listOf(
    "RELEASE_KEYSTORE_FILE",
    "RELEASE_KEYSTORE_PASSWORD",
    "RELEASE_KEY_ALIAS",
    "RELEASE_KEY_PASSWORD",
).associateWith { providers.environmentVariable(it).orNull.orEmpty() }
val missingSigning = releaseSigning.filterValues(String::isEmpty).keys.toList()

android {
    namespace = "dev.milo.minimal"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.milo.minimal"
        minSdk = 26
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        buildConfigField("String", "UPDATE_URL", "\"$updateUrl\"")
        manifestPlaceholders["usesCleartextTraffic"] = updateUrl.startsWith("http://")
    }

    if (missingSigning.isEmpty()) {
        signingConfigs.create("release") {
            storeFile = file(releaseSigning.getValue("RELEASE_KEYSTORE_FILE"))
            storePassword = releaseSigning.getValue("RELEASE_KEYSTORE_PASSWORD")
            keyAlias = releaseSigning.getValue("RELEASE_KEY_ALIAS")
            keyPassword = releaseSigning.getValue("RELEASE_KEY_PASSWORD")
        }
        buildTypes.getByName("release").signingConfig = signingConfigs.getByName("release")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

kotlin {
    jvmToolchain(17)
}

val checkReleaseSigning = tasks.register("checkReleaseSigning") {
    val missing = missingSigning
    doLast {
        if (missing.isNotEmpty()) throw GradleException("A release build needs ${missing.joinToString()}")
    }
}
tasks.matching { it.name == "packageRelease" || it.name == "packageReleaseBundle" }
    .configureEach { dependsOn(checkReleaseSigning) }

tasks.withType<Test>().configureEach {
    inputs.files(
        rootProject.fileTree("themes"),
        rootProject.file("docs/theme-schema.json"),
        rootProject.file("docs/themes.md"),
        rootProject.file("docs/victoria.md"),
    )
        .withPropertyName("themeContract")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // Maven Central often refuses the shared addresses of GitHub's runners with a 429.
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
    testLogging {
        events("passed", "failed")
        exceptionFormat = TestExceptionFormat.FULL
    }
}

abstract class CopyThemes : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val themes: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val assets: DirectoryProperty

    @get:Inject
    abstract val files: FileSystemOperations

    @TaskAction
    fun copy() {
        files.sync {
            from(themes) { into("themes") }
            into(assets)
        }
    }
}

androidComponents.onVariants { variant ->
    val copy = tasks.register<CopyThemes>("copy${variant.name.replaceFirstChar(Char::uppercase)}Themes") {
        themes.from(rootProject.fileTree("themes") { include("*.json") })
    }
    variant.sources.assets?.addGeneratedSourceDirectory(copy, CopyThemes::assets)
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.kotlinx.coroutines.test)
}
