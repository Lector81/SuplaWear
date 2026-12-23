package pl.lector.suplawear

/** Most do czesci C++ (jni.cpp). Wolno uzywac tylko z watku polaczenia. */
class SuplaNative {
    private val h = create()

    fun begin(email: String, guid: ByteArray, auth: ByteArray, name: String, ver: String, server: String) =
        begin(h, email.z(), guid, auth, name.z(), ver.z(), server.z())
    fun end() = end(h)
    fun feed(d: ByteArray) = feed(h, d)
    fun step(nowMs: Long) = step(h, nowMs)
    fun output(): ByteArray = output(h)
    fun snapshot() = String(snapshot(h), Charsets.UTF_8)
    fun command(id: Int, op: Int, param: Int) = String(command(h, id, op, param), Charsets.UTF_8)
    val resultText get() = String(resultText(h), Charsets.UTF_8)
    val state get() = state(h)
    val changes get() = changes(h)
    val listComplete get() = listComplete(h)
    val timeoutSec get() = timeoutSec(h)
    val actionSeq get() = actionSeq(h)
    val actionResult get() = actionResult(h)

    private fun String.z() = toByteArray(Charsets.UTF_8)
    private external fun create(): Long
    private external fun begin(h: Long, email: ByteArray, guid: ByteArray, auth: ByteArray, name: ByteArray, ver: ByteArray, server: ByteArray): Boolean
    private external fun end(h: Long)
    private external fun feed(h: Long, d: ByteArray)
    private external fun step(h: Long, now: Long): Boolean
    private external fun output(h: Long): ByteArray
    private external fun snapshot(h: Long): ByteArray
    private external fun command(h: Long, id: Int, op: Int, param: Int): ByteArray
    private external fun resultText(h: Long): ByteArray
    private external fun state(h: Long): Int
    private external fun changes(h: Long): Long
    private external fun listComplete(h: Long): Boolean
    private external fun timeoutSec(h: Long): Int
    private external fun actionSeq(h: Long): Long
    private external fun actionResult(h: Long): Int

    companion object {
        const val REGISTERING = 1; const val REGISTERED = 2; const val REJECTED = 3; const val VERSION_ERROR = 4
        const val RESULT_OK = 3
        init { System.loadLibrary("suplawear") }
    }
}
