package app.sada.shell

import android.os.ParcelFileDescriptor
import java.io.File

object EngineCli {
    @JvmStatic
    fun main(args: Array<String>) {
        require(args.size == 4) { "Usage: EngineCli <apkPath> <outPath> <seconds> <audioSource>" }
        val (apkPath, outPath, seconds, audioSource) = args
        val outFile = File(outPath)
        outFile.parentFile?.mkdirs()
        val output = ParcelFileDescriptor.open(
            outFile,
            ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_READ_WRITE,
        )
        val session = RecordingSession(apkPath, output, audioSource, 64000)
        val code = session.start()
        if (code == StartCodes.OK) Thread.sleep(seconds.toLong() * 1000)
        val durationMs = session.stop()
        println("RESULT start=$code durationMs=$durationMs bytes=${outFile.length()}")
    }
}
