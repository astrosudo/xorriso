package md.alpinebox

import android.content.Context
import java.io.File
import java.io.RandomAccessFile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** The whole log of the app, kept on disk (the screen only shows the last lines). Two files, about 1 MB in total. */
object LogFile {
    private var file: File? = null
    private val io = Executors.newSingleThreadExecutor()
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
    private const val LIMIT = 512 * 1024L

    fun init(c: Context) {
        if (file == null) file = File(File(c.filesDir, "logs").apply { mkdirs() }, "xorriso.log")
    }

    fun add(line: String) {
        val f = file ?: return
        val text = stamp.format(Date()) + "  " + line + "\n"
        io.execute {
            runCatching {
                if (f.length() > LIMIT) { val old = File(f.path + ".1"); old.delete(); f.renameTo(old) }
                f.appendText(text)
            }
        }
    }

    /** The last [max] bytes (and the older file if needed), cut at a line start. */
    fun tail(max: Int = 200 * 1024): String {
        val f = file ?: return ""
        return runCatching {
            val parts = listOf(File(f.path + ".1"), f).filter { it.exists() }
            val sb = StringBuilder()
            for (p in parts) sb.append(String(p.readBytes(), Charsets.UTF_8))
            val s = sb.toString()
            if (s.length <= max) s else s.substring(s.length - max).substringAfter('\n')
        }.getOrDefault("")
    }

    fun clear() {
        val f = file ?: return
        io.execute { runCatching { f.delete(); File(f.path + ".1").delete() } }
    }

    fun isProblem(line: String) = Regex("error|fail|could not|cannot|stopped|refused|denied|lost", RegexOption.IGNORE_CASE).containsMatchIn(line)
}
