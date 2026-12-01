package app.sada.ui.monthly

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.time.YearMonth

object MonthlyShare {
    private const val DIR = "monthly"

    fun fileName(month: YearMonth): String = "sada-monthly-$month.png"

    fun save(context: Context, bitmap: Bitmap, month: YearMonth): Uri {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        // Earlier cards are not kept around
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName(month))
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    fun chooser(uri: Uri, title: String): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return Intent.createChooser(send, title)
    }
}
