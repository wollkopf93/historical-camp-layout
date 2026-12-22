package de.voculupo.historicalcamplayout.update

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The installed app: [launcher] is the executable that started it. */
internal class InstalledApp(
    val version: String,
    val launcher: File,
    val system: DesktopSystem,
) {
    companion object {
        /** Null when the app runs from source: jpackage sets both properties only in an installed app. */
        fun current(): InstalledApp? {
            val version = System.getProperty("jpackage.app-version") ?: return null
            val launcher = System.getProperty("jpackage.app-path") ?: return null
            val system = DesktopSystem.of(System.getProperty("os.name"), System.getProperty("os.arch")) ?: return null
            return InstalledApp(version, File(launcher), system)
        }
    }
}

/**
 * Installs a downloaded update. [prepare] does what is possible while the app runs, and throws if the update cannot be
 * installed. The process it returns is started right before the app exits; it finishes the job and opens the new version.
 */
internal object UpdateInstaller {
    fun prepare(
        app: InstalledApp,
        update: Update,
        installer: File,
    ): ProcessBuilder =
        when (app.system) {
            DesktopSystem.WINDOWS -> windows(app, update, installer)
            DesktopSystem.MAC_ARM, DesktopSystem.MAC_INTEL -> mac(app, update, installer)
            DesktopSystem.LINUX -> linux(app, installer)
        }

    /** Windows locks the files of a running app, so all of the installation happens after the exit. */
    private fun windows(
        app: InstalledApp,
        update: Update,
        installer: File,
    ): ProcessBuilder =
        // The paths go through the environment, so that spaces, quotes and umlauts in them need no escaping.
        helper("powershell.exe", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-Command", WINDOWS_SCRIPT).apply {
            environment()["LAGERPLANER_APP"] = app.launcher.path
            environment()["LAGERPLANER_MSI"] = installer.path
            environment()["LAGERPLANER_PAGE"] = update.page
        }

    /** Copies the new app next to the old one; after the exit the two only have to be swapped. */
    private fun mac(
        app: InstalledApp,
        update: Update,
        installer: File,
    ): ProcessBuilder {
        // <bundle>.app/Contents/MacOS/Lagerplaner
        val bundle = app.launcher.parentFile.parentFile.parentFile
        val folder = bundle.parentFile
        // Not writable: started from the DMG, or a user without administrator rights.
        if (bundle.extension != "app" || !folder.canWrite()) throw IOException("Cannot replace $bundle")
        val staged = File(folder, ".Lagerplaner-update.app")
        staged.deleteRecursively()
        val mount = File(installer.parentFile, "mount").apply { mkdirs() }
        run("/usr/bin/hdiutil", "attach", installer.path, "-nobrowse", "-readonly", "-mountpoint", mount.path)
        try {
            run("/usr/bin/ditto", File(mount, "Lagerplaner.app").path, staged.path)
            run("/usr/bin/codesign", "--verify", "--deep", "--strict", staged.path)
        } catch (e: IOException) {
            staged.deleteRecursively()
            throw e
        } finally {
            runCatching { run("/usr/bin/hdiutil", "detach", mount.path, "-force") }
        }
        return shell(MAC_SCRIPT, bundle.path, staged.path, installer.parent, update.page)
    }

    /**
     * The package manager replaces the files of a running app safely. pkexec asks for the password in a window; doing
     * this before the exit means that a cancelled prompt leaves the app open.
     */
    private fun linux(
        app: InstalledApp,
        installer: File,
    ): ProcessBuilder {
        run("pkexec", "/usr/bin/apt-get", "install", "-y", installer.path)
        return shell(LINUX_SCRIPT, app.launcher.path, installer.parent)
    }

    private fun shell(
        script: String,
        vararg args: String,
    ) = helper("/bin/sh", "-c", script, "lagerplaner-update", ProcessHandle.current().pid().toString(), *args)

    private fun helper(vararg command: String) =
        ProcessBuilder(*command)
            .directory(File(System.getProperty("java.io.tmpdir")))
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)

    private fun run(vararg command: String) {
        val process =
            ProcessBuilder(*command)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
        process.outputStream.close()
        // Long, because the time also covers entering a password.
        if (!process.waitFor(10, TimeUnit.MINUTES)) process.destroyForcibly()
        if (process.waitFor() != 0) throw IOException("${command.first()} failed with ${process.exitValue()}")
    }
}

/** msiexec asks for administrator rights itself. 3010: installed, wants a restart. 1602: the user cancelled. */
private val WINDOWS_SCRIPT =
    $$"""
    Get-Process | Where-Object { $_.Path -eq $env:LAGERPLANER_APP } | Wait-Process -Timeout 60 -ErrorAction SilentlyContinue
    $msi = [char]34 + $env:LAGERPLANER_MSI + [char]34
    $setup = Start-Process msiexec.exe -ArgumentList '/i', $msi, '/passive', '/norestart' -Wait -PassThru
    if (0, 1602, 3010 -notcontains $setup.ExitCode) { Start-Process $env:LAGERPLANER_PAGE }
    Remove-Item -Recurse -Force (Split-Path $env:LAGERPLANER_MSI)
    Start-Process $env:LAGERPLANER_APP
    """.trimIndent().lines().joinToString("; ")

/** Waits up to a minute for the app with the process id $1 to end. */
private const val WAIT_FOR_EXIT =
    $$"""
    n=0
    while kill -0 "$1" 2>/dev/null && [ $n -lt 300 ]; do sleep 0.2; n=$((n + 1)); done
    """

/** $2 the installed app, $3 the new one, $4 the download folder, $5 the release page. */
private const val MAC_SCRIPT =
    WAIT_FOR_EXIT +
        $$"""
    old="$(dirname "$2")/.Lagerplaner-old.app"
    rm -rf "$old"
    if mv "$2" "$old" && mv "$3" "$2"; then
        rm -rf "$old"
    else
        [ -e "$2" ] || mv "$old" "$2"
        rm -rf "$3"
        open "$5"
    fi
    rm -rf "$4"
    open "$2"
    """

/** $2 the installed app, $3 the download folder. */
private const val LINUX_SCRIPT =
    WAIT_FOR_EXIT +
        $$"""
    rm -rf "$3"
    exec "$2"
    """
