package com.turbodl.engine

import java.io.File

/**
 * Destino de escritura abstracto: archivo local o documento SAF. Los
 * descargadores escriben igual en ambos casos.
 *
 * 5.0 (KMP F3): movido de SafStore.kt (:app) al módulo compartido — el
 * Sink es la frontera de E/S del motor. docUri() (solo SAF, solo Android)
 * se queda en SafSink como miembro propio: aquí no hay android.net.Uri.
 */
interface Sink : AutoCloseable {
    fun seekWrite(off: Long, buf: ByteArray, len: Int)
    fun append(buf: ByteArray, len: Int) = seekWrite(-1L, buf, len)
    fun truncate(len: Long)
    fun size(): Long
    override fun close()
}

/** Sink sobre archivo local. */
class FileSink(private val f: File) : Sink {
    private val raf = java.io.RandomAccessFile(f, "rw")
    override fun seekWrite(off: Long, buf: ByteArray, len: Int) {
        if (off >= 0) raf.seek(off) else raf.seek(raf.length())
        raf.write(buf, 0, len)
    }
    override fun append(buf: ByteArray, len: Int) {
        raf.seek(raf.length()); raf.write(buf, 0, len)
    }
    override fun truncate(len: Long) = raf.setLength(len)
    override fun size(): Long = raf.length()
    override fun close() = raf.close()
}
