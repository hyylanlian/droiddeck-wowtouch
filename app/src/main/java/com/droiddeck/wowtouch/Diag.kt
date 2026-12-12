package com.droiddeck.wowtouch

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Logcat plus a small file under the app's own storage. Phone builders (Vivo, Xiaomi) drop or rate-limit the
 * debug buffer, and a session's lines are gone by the time anyone reads them; the file survives, and root or
 * `run-as` can copy it out without a debugger.
 */
object Diag {
    private const val FILE = "wowtouch.log"

    /** Past this the file starts over, so a long session cannot fill the app's data. */
    private const val MAX_BYTES = 96 * 1024

    @Volatile private var file: File? = null
    private val stamp = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun open(context: Context) {
        file = File(context.filesDir, FILE)
    }

    fun path(): File? = file

    fun d(tag: String, msg: String) {
        Log.d(tag, msg)
        append(tag, msg)
    }

    fun i(tag: String, msg: String) {
        Log.i(tag, msg)
        append(tag, msg)
    }

    fun w(tag: String, msg: String, error: Throwable? = null) {
        Log.w(tag, msg, error)
        append(tag, if (error == null) msg else "$msg: ${error.javaClass.simpleName}: ${error.message}")
    }

    private fun append(tag: String, msg: String) {
        val out = file ?: return
        runCatching {
            synchronized(this) {
                if (out.length() > MAX_BYTES) out.delete()
                out.appendText("${stamp.format(Date())} $tag: $msg\n")
            }
        }
    }
}
