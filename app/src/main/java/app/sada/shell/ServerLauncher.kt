package app.sada.shell

import android.system.Os
import android.util.Log
import java.io.File
import java.io.IOException
import java.util.zip.ZipFile

object ServerLauncher {
    const val WORK_DIR = "/data/local/tmp/sada"
    const val ASSET_ENTRY = "assets/scrcpy-server"
    private const val TAG = "SadaServer"

    fun workDir(): File {
        val dir = File(WORK_DIR)
        if (!dir.isDirectory && !dir.mkdirs()) throw IOException("Cannot create $WORK_DIR")
        // umask may be zero, and the file runs as shell, so nobody else may write to it
        Os.chmod(WORK_DIR, "700".toInt(8))
        return dir
    }

    fun ensureServerJar(apkPath: String): File {
        val jar = File(workDir(), "scrcpy-server-${ServerCommands.SERVER_VERSION}.jar")
        ZipFile(apkPath).use { apk ->
            val entry = apk.getEntry(ASSET_ENTRY) ?: throw IOException("$ASSET_ENTRY missing from $apkPath")
            if (jar.isFile && jar.length() == entry.size) return jar
            apk.getInputStream(entry).use { input -> jar.outputStream().use { input.copyTo(it) } }
        }
        return jar
    }

    fun launch(command: ServerCommand): Process {
        val builder = ProcessBuilder(command.argv).redirectErrorStream(true)
        builder.environment().putAll(command.env)
        val process = builder.start()
        val drain = Thread({
            runCatching { process.inputStream.bufferedReader().forEachLine { Log.i(TAG, it) } }
        }, "SadaServerLog")
        drain.isDaemon = true
        drain.start()
        return process
    }
}
