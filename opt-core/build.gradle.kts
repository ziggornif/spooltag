plugins {
    alias(libs.plugins.kotlin.jvm)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.snakeyaml.engine)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

val specDir = rootProject.layout.projectDirectory.dir("third_party/openprinttag-specification")

tasks.processResources {
    from(specDir.dir("data")) {
        into("opt-spec/data")
    }
}

tasks.test {
    useJUnitPlatform()
    systemProperty("spec.dir", specDir.asFile.absolutePath)
}
