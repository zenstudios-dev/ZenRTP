
plugins {
    java
    id("com.gradleup.shadow") version "9.3.0"
}

repositories {
    mavenCentral()

    maven { url = uri("https://repo.papermc.io/repository/maven-public/") }
    
    maven {
        name = "jitpack"
        url = uri("https://jitpack.io")
    }
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    testImplementation("io.papermc.paper:paper-api:1.21-R0.1-SNAPSHOT")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1")
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(providers.gradleProperty("buildJava").orElse("21").get().toInt()))
}

tasks.withType<JavaCompile>().configureEach { options.release.set(21) }
tasks.test { useJUnitPlatform() }

val pluginVersion: String = file("src/main/resources/paper-plugin.yml")
    .readLines()
    .find { it.startsWith("version:") }
    ?.removePrefix("version:")
    ?.trim() ?: "1.0.0"

version = pluginVersion

tasks.shadowJar {
  archiveBaseName.set("ZenRTP")
  archiveClassifier.set("")
  archiveVersion.set(pluginVersion)

}

tasks.jar { archiveClassifier.set("plain") }

tasks.build {
  dependsOn(tasks.shadowJar)
}