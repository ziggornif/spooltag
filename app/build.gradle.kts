import com.android.build.api.artifact.SingleArtifact
import groovy.json.JsonSlurper
import org.gradle.api.attributes.Usage
import org.gradle.process.ExecOperations
import java.util.zip.ZipFile
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val releaseKeystore = providers.environmentVariable("SIGNING_KEYSTORE_PATH").orNull
val releaseStorePassword = providers.environmentVariable("SIGNING_KEYSTORE_PASSWORD").orNull
val releaseKeyAlias = providers.environmentVariable("SIGNING_KEY_ALIAS").orNull
val releaseKeyPassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").orNull

android {
    namespace = "io.github.ziggornif.spooltag"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "io.github.ziggornif.spooltag"
        minSdk = 29
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField(
            "String",
            "SNAPSHOT_BASE_URL",
            "\"https://github.com/ziggornif/spooltag/releases/download/db-snapshot/\"",
        )
    }

    buildTypes.named("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }

    if (listOf(releaseKeystore, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).none { it.isNullOrBlank() }) {
        val releaseSigning = signingConfigs.create("release") {
            storeFile = file(requireNotNull(releaseKeystore))
            storePassword = releaseStorePassword
            keyAlias = releaseKeyAlias
            keyPassword = releaseKeyPassword
        }
        buildTypes.named("release") {
            signingConfig = releaseSigning
        }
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
    sourceSets {
        named("debug") { assets.directories.add("src/fakes/fixtures") }
        named("test") { resources.directories.add("src/fakes/fixtures") }
        listOf("debug", "test").forEach { sourceSet ->
            named(sourceSet) { kotlin.directories.add("src/fakes/kotlin") }
        }
    }
}

kotlin {
    jvmToolchain(17)
}

abstract class VerifyReleaseHasNoFakeTags : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val mapping: RegularFileProperty

    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val apkDirectory: DirectoryProperty

    @TaskAction
    fun verify() {
        val markers = listOf("FakeTagReceiver", "io.github.ziggornif.spooltag.nfc.fake", "io/github/ziggornif/spooltag/nfc/fake/")
        fun checkMarkers(content: String, location: String) {
            markers.firstOrNull { it in content }?.let { error("Found $it in $location") }
        }

        checkMarkers(manifest.get().asFile.readText(), "merged release manifest")
        // R8 can rename fake-tag classes before the DEX files are scanned.
        mapping.get().asFile.useLines { lines ->
            lines.forEach { checkMarkers(it, "release R8 mapping") }
        }
        val apks = apkDirectory.get().asFile.walkTopDown().filter { it.extension == "apk" }.toList()
        check(apks.isNotEmpty()) { "No release APK to verify" }
        for (apk in apks) {
            ZipFile(apk).use { archive ->
                val entries = archive.entries().asSequence().toList()
                check(entries.none { it.name.startsWith("assets/fake-tags/") }) {
                    "Found fake-tags assets in ${apk.name}"
                }
                val dex = entries.filter { it.name.matches(Regex("classes[0-9]*\\.dex")) }
                check(dex.isNotEmpty()) { "No dex files in ${apk.name}" }
                for (entry in dex) {
                    val contents = archive.getInputStream(entry).use { it.readBytes().toString(Charsets.ISO_8859_1) }
                    checkMarkers(contents, "${apk.name}/${entry.name}")
                }
            }
            logger.lifecycle("Verified ${apk.name} and merged manifest contain no fake NFC tags")
        }
    }
}

val verifyReleaseHasNoFakeTags = tasks.register<VerifyReleaseHasNoFakeTags>("verifyReleaseHasNoFakeTags")
androidComponents.onVariants(androidComponents.selector().withBuildType("release")) { variant ->
    verifyReleaseHasNoFakeTags.configure {
        manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
        mapping.set(variant.artifacts.get(SingleArtifact.OBFUSCATION_MAPPING_FILE))
        apkDirectory.set(variant.artifacts.get(SingleArtifact.APK))
    }
}
tasks.named("check") { dependsOn(verifyReleaseHasNoFakeTags) }

dependencies {
    implementation(project(":opt-core"))
    implementation(libs.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.navigation.compose)
    implementation(libs.coroutines.core)
    implementation(libs.okhttp)
    implementation(libs.work.runtime)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.mockwebserver)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    debugImplementation(libs.compose.ui.test.manifest)
}

abstract class GenerateMaterialsDb @Inject constructor(
    private val execOperations: ExecOperations,
) : DefaultTask() {
    @get:Classpath
    abstract val builderClasspath: ConfigurableFileCollection

    @get:Nested
    abstract val launcher: Property<JavaLauncher>

    @get:Internal
    abstract val databaseDir: DirectoryProperty

    @get:Internal
    abstract val specDir: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sourceData: ConfigurableFileCollection

    @get:Input
    abstract val sourceCommits: ListProperty<String>

    @get:OutputDirectory
    abstract val assetsDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val manifest = temporaryDir.resolve("snapshot.json")
        execOperations.javaexec {
            executable = launcher.get().executablePath.asFile.absolutePath
            classpath = builderClasspath
            mainClass.set("io.github.ziggornif.spooltag.dbsnapshot.MainKt")
            args(
                "--db", databaseDir.get().asFile.absolutePath,
                "--spec", specDir.get().asFile.absolutePath,
                "--out", assetsDir.file("materials.db").get().asFile.absolutePath,
                "--manifest-out", manifest.absolutePath,
            )
        }
        val metadata = JsonSlurper().parse(manifest) as Map<*, *>
        assetsDir.file("materials.built_at").get().asFile.writeText(metadata["built_at"] as String)
    }
}

val snapshotRuntime = configurations.create("snapshotRuntime") {
    isCanBeConsumed = false
    attributes.attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
}

dependencies {
    snapshotRuntime(project(":tools:db-snapshot"))
}

val snapshotDatabase = rootProject.layout.projectDirectory.dir("third_party/openprinttag-database")
val snapshotSpec = rootProject.layout.projectDirectory.dir("third_party/openprinttag-specification")
val snapshotCommits = listOf(snapshotDatabase, snapshotSpec).map { source ->
    providers.exec {
        workingDir(source.asFile)
        commandLine("git", "rev-parse", "HEAD")
    }.standardOutput.asText.map { it.trim() }
}
val generateMaterialsDb = tasks.register<GenerateMaterialsDb>("generateMaterialsDb") {
    builderClasspath.from(snapshotRuntime)
    launcher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) })
    databaseDir.set(snapshotDatabase)
    specDir.set(snapshotSpec)
    sourceData.from(
        snapshotDatabase.dir("data"),
        snapshotSpec.file("data/main_fields.yaml"),
        snapshotSpec.file("data/material_type_enum.yaml"),
    )
    snapshotCommits.forEach { sourceCommits.add(it) }
    assetsDir.set(layout.buildDirectory.dir("generated/snapshot/assets"))
}

androidComponents.onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(generateMaterialsDb, GenerateMaterialsDb::assetsDir)
}

val testSnapshotDatabase = rootProject.layout.projectDirectory.dir("tools/db-snapshot/src/test/resources/mini-db")
val generateTestMaterialsDb = tasks.register<GenerateMaterialsDb>("generateTestMaterialsDb") {
    builderClasspath.from(snapshotRuntime)
    launcher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) })
    databaseDir.set(testSnapshotDatabase)
    specDir.set(snapshotSpec)
    sourceData.from(
        testSnapshotDatabase.dir("data"),
        snapshotSpec.file("data/main_fields.yaml"),
        snapshotSpec.file("data/material_type_enum.yaml"),
    )
    sourceCommits.add(snapshotCommits[1])
    assetsDir.set(layout.buildDirectory.dir("generated/snapshot/test-resources"))
}

androidComponents.onVariants { variant ->
    variant.hostTests.values.singleOrNull()?.sources?.resources?.addGeneratedSourceDirectory(
        generateTestMaterialsDb,
        GenerateMaterialsDb::assetsDir,
    )
}
