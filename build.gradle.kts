import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.serialization") version "2.4.21"
    kotlin("plugin.compose") version "2.4.21"
    id("org.jetbrains.compose") version "1.12.2"
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation("io.coil-kt.coil3:coil-compose:3.6.3")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.6.3")
    testImplementation(kotlin("test"))
}

kotlin { jvmToolchain(21) }

tasks.test {
    useJUnitPlatform()
    // Each test class gets its own JVM, so the live and screenshot tests run side by side.
    maxParallelForks = 4
    forkEvery = 1
    environment("SEAL_DATA_DIR", layout.buildDirectory.dir("test-data").get().asFile.path)
    // Default download folders are under the home folder, so keep tests away from the real one.
    systemProperty("user.home", layout.buildDirectory.dir("test-home").get().asFile.path)
    environment("SEAL_TOOLS_DIR", file("bundled/windows").path)
    inputs.property("live", System.getenv("SEAL_LIVE") ?: "")
    testLogging { events("passed", "failed", "skipped"); showStandardStreams = true }
}

compose.desktop {
    application {
        mainClass = "com.junkfood.seal.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "Seal"
            packageVersion = "1.13.1"
            description = "Seal for Windows - video and audio downloader"
            licenseFile.set(project.file("LICENSE"))
            appResourcesRootDir.set(project.layout.projectDirectory.dir("bundled"))
            windows { iconFile.set(project.file("icons/seal.ico")) }
            modules("java.naming", "jdk.unsupported", "jdk.crypto.ec", "jdk.accessibility")
        }
    }
}
// The packaging task does not watch the bundled tools by itself and would reuse an old package.
tasks.matching { it.name == "createDistributable" }.configureEach { inputs.dir("bundled") }

/** Copies the packaged app to ../Seal with short library names, so it also starts from deeply nested folders. */
tasks.register("portable") {
    dependsOn("createDistributable")
    val source = layout.buildDirectory.dir("compose/binaries/main/app/Seal").get().asFile
    val target = file("../Seal")
    val license = file("LICENSE")
    val tools = file("bundled/windows")
    doLast {
        target.deleteRecursively()
        source.copyRecursively(target)
        license.copyTo(File(target, "LICENSE.txt"))
        tools.listFiles()!!.forEach {
            check(File(target, "app/resources/${it.name}").length() == it.length()) { "${it.name} is missing from the package" }
        }
        val app = File(target, "app")
        val config = File(app, "Seal.cfg")
        var text = config.readText()
        app.listFiles()!!.filter { it.extension == "jar" }.sortedBy { it.name }.forEachIndexed { i, jar ->
            val short = "lib$i.jar"
            check(jar.renameTo(File(app, short)))
            text = text.replace("\\" + jar.name, "\\" + short)
        }
        config.writeText(text)
    }
}