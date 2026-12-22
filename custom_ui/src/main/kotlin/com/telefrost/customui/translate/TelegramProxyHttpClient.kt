package com.telefrost.customui.translate

import org.telegram.messenger.SharedConfig
import org.telegram.utils.proxy.ProxySettings
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.Authenticator
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.URL
import java.nio.charset.StandardCharsets

data class HttpResponseData(
    val statusCode: Int,
    val body: String
)

interface FrostHttpClient {
    fun get(url: String, headers: Map<String, String> = emptyMap()): HttpResponseData
    fun post(
        url: String,
        body: String,
        contentType: String = "application/json; charset=utf-8",
        headers: Map<String, String> = emptyMap()
    ): HttpResponseData
}

/**
 * Lightweight zero-dependency HTTP client that automatically honors Telegram's
 * built-in SOCKS5 proxy (`SharedConfig.currentProxy`) when enabled, and cleanly
 * uses system network / VPN routing otherwise.
 */
object TelegramProxyHttpClient : FrostHttpClient {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    override fun get(url: String, headers: Map<String, String>): HttpResponseData {
        return execute("GET", url, body = null, contentType = null, headers = headers)
    }

    override fun post(
        url: String,
        body: String,
        contentType: String,
        headers: Map<String, String>
    ): HttpResponseData {
        return execute("POST", url, body = body, contentType = contentType, headers = headers)
    }

    private fun execute(
        method: String,
        urlString: String,
        body: String?,
        contentType: String?,
        headers: Map<String, String>
    ): HttpResponseData {
        val url = URL(urlString)
        val proxy = resolveActiveTelegramProxy()
        val conn = (if (proxy != null) url.openConnection(proxy) else url.openConnection()) as HttpURLConnection
        return try {
            conn.requestMethod = method
            conn.connectTimeout = CONNECT_TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", DEFAULT_UA)
            conn.setRequestProperty("Accept", "application/json, text/plain, */*")
            for ((k, v) in headers) {
                conn.setRequestProperty(k, v)
            }
            if (contentType != null) {
                conn.setRequestProperty("Content-Type", contentType)
            }
            if (body != null) {
                conn.doOutput = true
                OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else (conn.errorStream ?: conn.inputStream)
            val responseText = if (stream != null) {
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }
            HttpResponseData(statusCode = code, body = responseText)
        } finally {
            conn.disconnect()
        }
    }

    private fun resolveActiveTelegramProxy(): Proxy? {
        return runCatching {
            if (!SharedConfig.isProxyEnabled()) return null
            val info = SharedConfig.currentProxy ?: return null
            val settings = info.settings
            if (!settings.isValid || settings.type != ProxySettings.Type.SOCKS5) {
                return null // MTProto/Web proxies only tunnel MTProto; let HTTP use system/VPN route.
            }
            val user = settings.user
            val password = settings.password
            if (user.isNotEmpty() || password.isNotEmpty()) {
                Authenticator.setDefault(object : Authenticator() {
                    override fun getPasswordAuthentication(): PasswordAuthentication {
                        return PasswordAuthentication(user, password.toCharArray())
                    }
                })
            }
            Proxy(Proxy.Type.SOCKS, InetSocketAddress.createUnresolved(settings.address, settings.port))
        }.getOrNull()
    }
}
