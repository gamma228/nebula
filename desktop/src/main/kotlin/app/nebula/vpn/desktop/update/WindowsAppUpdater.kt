package app.nebula.vpn.desktop.update

import app.nebula.vpn.core.update.AppUpdateManager
import app.nebula.vpn.core.update.WindowsInstallKind
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipInputStream

object WindowsAppUpdater {

    fun resolveAppInstallDir(): File? {
        return try {
            val jarFile = File(WindowsAppUpdater::class.java.protectionDomain.codeSource.location.toURI())
            val dir = if (jarFile.isFile) jarFile.parentFile else jarFile
            // In Compose Desktop packaged layout, JARs live inside <InstallDir>\app\
            if (dir != null && dir.name.equals("app", ignoreCase = true) && dir.parentFile != null &&
                File(dir.parentFile, "Nebula.exe").exists()
            ) {
                dir.parentFile
            } else {
                dir
            }
        } catch (_: Exception) {
            null
        }
    }

    fun detectInstallKind(): WindowsInstallKind {
        return AppUpdateManager.detectWindowsInstallKind(resolveAppInstallDir())
    }

    /**
     * Launches the verified update artifact (.exe Inno Setup, .msi, or Portable .zip self-updater).
     * Returns true if the updater process was successfully spawned and the caller should exit now.
     */
    fun launchUpdate(downloadedFile: File, installDir: File? = resolveAppInstallDir()): Result<Unit> {
        return runCatching {
            require(downloadedFile.exists() && downloadedFile.length() > 0L) {
                "Update file is missing"
            }
            val lower = downloadedFile.name.lowercase()
            when {
                lower.endsWith(".exe") -> {
                    ProcessBuilder(
                        downloadedFile.absolutePath,
                        "/SILENT",
                        "/CLOSEAPPLICATIONS",
                        "/RESTARTAPPLICATIONS"
                    ).directory(downloadedFile.parentFile).start()
                }
                lower.endsWith(".msi") -> {
                    ProcessBuilder(
                        "msiexec.exe",
                        "/i",
                        downloadedFile.absolutePath,
                        "/qb"
                    ).directory(downloadedFile.parentFile).start()
                }
                lower.endsWith(".zip") -> {
                    val targetDir = installDir?.takeIf { it.exists() && File(it, "Nebula.exe").exists() }
                        ?: throw IllegalStateException("Could not determine portable installation directory")
                    launchPortableZipUpdater(downloadedFile, targetDir)
                }
                else -> throw IllegalArgumentException("Unsupported update file type: ${downloadedFile.name}")
            }
            Unit
        }
    }

    private fun launchPortableZipUpdater(zipFile: File, targetDir: File) {
        val stagingRoot = File(zipFile.parentFile, "portable_stage_${System.currentTimeMillis()}")
        stagingRoot.mkdirs()
        val stagingCanonical = stagingRoot.canonicalFile.toPath()

        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val entry = zis.nextEntry ?: break
                val outFile = File(stagingRoot, entry.name)
                if (!outFile.canonicalFile.toPath().startsWith(stagingCanonical)) {
                    throw SecurityException("Zip slip entry rejected: ${entry.name}")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            fos.write(buf, 0, n)
                        }
                    }
                }
                zis.closeEntry()
            }
        }

        // Handle zip with a single top-level folder (e.g. Nebula-Portable-2.0.4/Nebula.exe)
        val children = stagingRoot.listFiles().orEmpty()
        val sourceDir = if (children.size == 1 && children[0].isDirectory && File(children[0], "Nebula.exe").exists()) {
            children[0]
        } else {
            stagingRoot
        }

        val scriptFile = File(zipFile.parentFile, "apply_portable_update.cmd")
        val script = buildString {
            appendLine("@echo off")
            appendLine("setlocal")
            appendLine("ping 127.0.0.1 -n 3 > nul")
            appendLine("xcopy \"${sourceDir.absolutePath}\\*\" \"${targetDir.absolutePath}\\\" /E /Y /I /Q > nul")
            appendLine("start \"\" \"${File(targetDir, "Nebula.exe").absolutePath}\"")
            appendLine("rmdir /S /Q \"${stagingRoot.absolutePath}\" > nul 2>&1")
            appendLine("del /F /Q \"%~f0\" > nul 2>&1")
        }
        scriptFile.writeText(script, Charsets.UTF_8)

        ProcessBuilder("cmd.exe", "/c", "start", "/min", "", scriptFile.absolutePath)
            .directory(zipFile.parentFile)
            .start()
    }
}
