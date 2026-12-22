package app.dynamiccloud.util

import android.os.IBinder
import android.os.ParcelFileDescriptor

/**
 * Tells a face unlock from fingerprint / PIN. There is no public signal, so this reads the face
 * service's accepted-authentication counter (its dump, which needs DUMP: granted to the module).
 * A counter that grew between locking and unlocking means the face did it.
 */
object Biometrics {
    private val accept = Regex(""""accept":(\d+)""")

    /** Accepted face authentications since boot, or null when it can't be read. */
    fun faceAccepts(): Int? = runCatching {
        val sm = Class.forName("android.os.ServiceManager")
        val binder = sm.getMethod("checkService", String::class.java).invoke(null, "face") as? IBinder ?: return null
        val (read, write) = ParcelFileDescriptor.createPipe()
        // Dumped on another thread: the pipe would block a synchronous dump once it is full.
        Thread {
            try {
                runCatching { binder.dump(write.fileDescriptor, emptyArray()) }
            } finally {
                runCatching { write.close() }
            }
        }.start()
        try {
            val text = ParcelFileDescriptor.AutoCloseInputStream(read).bufferedReader().use { it.readText() }
            accept.findAll(text).sumOf { it.groupValues[1].toInt() }
        } finally {
            runCatching { read.close() }
        }
    }.getOrNull()
}
