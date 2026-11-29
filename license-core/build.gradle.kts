plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
}
dependencies {
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // Cada consumidor aporta su variante: tink-android (app) o tink (herramienta/tests).
    compileOnly("com.google.crypto.tink:tink:1.15.0")
    testImplementation("com.google.crypto.tink:tink:1.15.0")
    testImplementation(kotlin("test"))
}
tasks.test { useJUnitPlatform() }
