import java.io.DataInputStream
import java.util.zip.ZipFile

plugins {
  java
  id("com.diffplug.spotless") version "8.12.0"
}

group = "com.zenstudios"

version = "2.0.0-alpha.1" // x-release-please-version

val paperApiVersion = providers.gradleProperty("paperApiVersion").getOrElse("1.21-R0.1-SNAPSHOT")
val zenLibVersion = providers.gradleProperty("zenLibVersion").getOrElse("0.1.0-SNAPSHOT")
val buildJava = providers.gradleProperty("buildJava").getOrElse("21").toInt()

repositories {
  mavenCentral()
  maven("https://repo.papermc.io/repository/maven-public/")
  maven("https://repo.extendedclip.com/releases/")
  maven("https://jitpack.io")
  mavenLocal()
}

dependencies {
  compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
  compileOnly("com.zenstudios:zenlib:$zenLibVersion")
  compileOnly("me.clip:placeholderapi:2.12.2")

  testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
  testImplementation("com.zenstudios:zenlib:$zenLibVersion")
  testImplementation("me.clip:placeholderapi:2.12.2")
  testImplementation(platform("org.junit:junit-bom:5.14.5"))
  testImplementation("org.junit.jupiter:junit-jupiter")
  testImplementation("org.mockito:mockito-core:5.25.0")
  testImplementation("com.tngtech.archunit:archunit:1.4.1")
  testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java { toolchain.languageVersion.set(JavaLanguageVersion.of(buildJava)) }

tasks.withType<JavaCompile>().configureEach {
  options.release.set(21)
  options.encoding = "UTF-8"
  options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.test { useJUnitPlatform() }

tasks.processResources {
  val props = mapOf("version" to project.version.toString())
  inputs.properties(props)
  filteringCharset = "UTF-8"
  filesMatching("paper-plugin.yml") { expand(props) }
}

tasks.jar {
  archiveBaseName.set("ZenRTP")
  archiveVersion.set(project.version.toString())
}

tasks.withType<AbstractArchiveTask>().configureEach {
  isPreserveFileTimestamps = false
  isReproducibleFileOrder = true
}

val verifyPluginJar =
    tasks.register("verifyPluginJar") {
      dependsOn(tasks.jar)
      inputs.file(tasks.jar.flatMap { it.archiveFile })
      doLast {
        ZipFile(tasks.jar.get().archiveFile.get().asFile).use { jar ->
          check(jar.getEntry("plugin.yml") == null) { "Legacy plugin.yml must not be packaged" }
          val metadata =
              jar.getInputStream(jar.getEntry("paper-plugin.yml")).bufferedReader().use {
                it.readText()
              }
          check(metadata.contains("version: \"${project.version}\"")) { "Incorrect plugin version" }
          check(metadata.contains("api-version: \"1.21\"")) { "Incorrect api-version" }
          check(metadata.contains("folia-supported: true")) { "Missing Folia opt-in" }
          check(metadata.contains("ZenLib:") && metadata.contains("required: true")) {
            "Missing required ZenLib dependency"
          }
          check(jar.entries().asSequence().none { it.name.startsWith("com/zenstudios/zenlib/") }) {
            "ZenLib must not be shaded into ZenRTP"
          }
          check(jar.entries().asSequence().none { it.name.startsWith("io/papermc/") }) {
            "Paper API must not be shaded into ZenRTP"
          }
          jar.entries()
              .asSequence()
              .filter { it.name.startsWith("com/zenstudios/zenrtp/") && it.name.endsWith(".class") }
              .forEach {
                jar.getInputStream(it).use { stream ->
                  val data = DataInputStream(stream)
                  check(data.readInt() == 0xCAFEBABE.toInt())
                  data.readUnsignedShort()
                  check(data.readUnsignedShort() == 65) { "Plugin must target Java 21: ${it.name}" }
                }
              }
        }
      }
    }

tasks.check { dependsOn(verifyPluginJar) }

spotless {
  java {
    target("src/**/*.java")
    googleJavaFormat("2.0.0")
    removeUnusedImports()
    trimTrailingWhitespace()
    endWithNewline()
  }
  kotlinGradle {
    target("*.gradle.kts")
    ktfmt("0.64")
  }
}
