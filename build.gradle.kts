plugins {
    kotlin("jvm") version "1.9.24"
    java
    application
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "com.g134.studio"
version = "48.0"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

kotlin {
    jvmToolchain(17)
}

javafx {
    version = "17.0.2"
    modules = listOf(
        "javafx.controls",
        "javafx.graphics",
        "javafx.base",
        "javafx.web"
    )
}

dependencies {
    implementation(kotlin("stdlib"))
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("org.apache.httpcomponents:httpclient:4.5.14")
    implementation("org.apache.httpcomponents:httpmime:4.5.14")
    implementation("com.github.oshi:oshi-core:6.6.5")
}

application {
    mainClass.set("com.g134.studio.app.MainAppKt")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile> {
    kotlinOptions.jvmTarget = "17"
}

tasks.processResources {
    from("python") {
        into("python")
    }
    from("config") {
        into("config")
    }
}

tasks.register<Copy>("copyPythonToBuild") {
    from("python")
    into(layout.buildDirectory.dir("python"))
}

tasks.named("processResources") {
    dependsOn("copyPythonToBuild")
}
