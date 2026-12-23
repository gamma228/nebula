import java.security.MessageDigest

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(compose.components.resources)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation("net.java.dev.jna:jna:5.14.0")
    implementation("net.java.dev.jna:jna-platform:5.14.0")
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "app.nebula.vpn.desktop.MainKt"
        jvmArgs(
            "-Dskiko.renderApi=SOFTWARE_FAST",
            "-Dskiko.vsync.enabled=false",
            "-Dsun.java2d.d3d=false",
            "-Dsun.java2d.noddraw=true",
            "-Dsun.java2d.opengl=false"
        )
        nativeDistributions {
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi, org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe)
            packageName = "Nebula"
            packageVersion = "2.0.7"
            description = "Nebula VPN Desktop Client"
            vendor = "Nebula"
            windows {
                iconFile.set(rootProject.file("packaging/windows/app.ico"))
                menuGroup = "Nebula"
                upgradeUuid = "6C31E560-A6E3-4D88-BA54-FA78B0971485"
                dirChooser = true
                perUserInstall = false
            }
        }
    }
}

// The DLL and its expected digest are generated together. The digest lives
// inside the application JAR, separate from the loose native resources.
if (System.getProperty("os.name").startsWith("Windows")) {
    val hashes = layout.buildDirectory.dir("generated/guard")
    val output = file("resources/windows-x64/NebulaGuard.dll")
    val buildWindowsGuard by tasks.registering(Exec::class) {
        val work = layout.buildDirectory.dir("native").get().asFile
        val digest = hashes.get().file("nebula-guard.sha256").asFile
        inputs.files(fileTree("native"))
        outputs.files(output, digest)
        workingDir(work)
        commandLine("cmd.exe", "/d", "/c", "..\\..\\native\\build.cmd")
        doFirst { work.mkdirs() }
        doLast {
            work.resolve("NebulaGuard.dll").copyTo(output, overwrite = true)
            digest.parentFile.mkdirs()
            digest.writeText(MessageDigest.getInstance("SHA-256").digest(output.readBytes())
                .joinToString("") { "%02x".format(it) })
        }
    }
    sourceSets.main { resources.srcDir(hashes) }
    tasks.matching { it.name == "processResources" || it.name == "prepareAppResources" }
        .configureEach { dependsOn(buildWindowsGuard) }
}

// Render the Android phone controls in the desktop test harness using the same Kotlin sources.
// They stay out of the Windows application JAR.
val phonePreviewSources by tasks.registering(Sync::class) {
    from(rootProject.file("app/src/main/java/app/nebula/vpn/ui")) {
        include("phone/*.kt", "theme/NebulaColors.kt", "theme/NebulaTypography.kt", "components/NebulaFormatters.kt")
    }
    into(layout.buildDirectory.dir("generated/phoneTest"))
}
kotlin.sourceSets.named("test") { kotlin.srcDir(phonePreviewSources) }
