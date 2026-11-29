plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    application
}
application {
    mainClass.set("com.yemg.licensetool.MainKt")
    applicationName = "yemg-license"
}
dependencies {
    implementation(project(":license-core"))
    implementation("com.google.crypto.tink:tink:1.15.0")
    implementation("com.google.zxing:core:3.5.3")
}
