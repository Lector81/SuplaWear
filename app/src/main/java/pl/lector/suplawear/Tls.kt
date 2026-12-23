package pl.lector.suplawear

import android.annotation.SuppressLint
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

class CertificateChanged : Exception()

/**
 * Szyfrowane polaczenie z serwerem SUPLA. Certyfikat publiczny jest sprawdzany zwyczajnie. Serwery z wlasnym certyfikatem
 * (np. domowe) sa zapamietywane przy pierwszym polaczeniu, a pozniejsza zmiana klucza przerywa polaczenie.
 */
object Tls {
    fun open(host: String, port: Int, store: Store): SSLSocket {
        val system = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
        var trusted = false
        val tm = @SuppressLint("CustomX509TrustManager") object : X509TrustManager {
            override fun checkClientTrusted(c: Array<out X509Certificate>?, t: String?) = throw CertificateException()
            override fun checkServerTrusted(c: Array<out X509Certificate>, t: String) {
                trusted = try { system.checkServerTrusted(c, t); true } catch (e: CertificateException) { false }      // decyzja nizej, po poznaniu klucza
            }
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val ctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf(tm), SecureRandom()) }
        val raw = Socket()
        try {
            raw.connect(InetSocketAddress(host, port), 12000)
            raw.soTimeout = 12000
            raw.tcpNoDelay = true
            val s = ctx.socketFactory.createSocket(raw, host, port, true) as SSLSocket
            s.startHandshake()
            val ok = trusted && HttpsURLConnection.getDefaultHostnameVerifier().verify(host, s.session)
            if (!ok) {
                val key = MessageDigest.getInstance("SHA-256").digest(s.session.peerCertificates[0].publicKey.encoded).joinToString("") { "%02x".format(it) }
                val known = store.pin(host)
                if (known != null && known != key) throw CertificateChanged()
                if (known == null) store.setPin(host, key)
            }
            s.soTimeout = 0
            return s
        } catch (e: Exception) {
            runCatching { raw.close() }
            throw e
        }
    }
}
