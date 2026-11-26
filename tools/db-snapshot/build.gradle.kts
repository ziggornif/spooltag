plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(17)
}

application {
    mainClass = "io.github.ziggornif.spooltag.snapshot.MainKt"
}
