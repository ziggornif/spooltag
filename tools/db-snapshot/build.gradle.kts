plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass = "io.github.ziggornif.spooltag.dbsnapshot.MainKt"
}

dependencies {
    implementation(libs.gson)
    implementation(libs.snakeyaml.engine)
    implementation(libs.sqlite.jdbc)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
    val specDir = rootProject.layout.projectDirectory.dir("third_party/openprinttag-specification/data")
    inputs.files(specDir.file("main_fields.yaml"), specDir.file("material_type_enum.yaml"))
    systemProperty("spec.dir", specDir.asFile.parent)
}
