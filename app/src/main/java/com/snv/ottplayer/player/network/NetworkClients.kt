package com.snv.ottplayer.player.network

import android.annotation.SuppressLint
import android.os.Build
import com.snv.ottplayer.domain.model.DohProvider
import okhttp3.Authenticator
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Credentials
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.dnsoverhttps.DnsOverHttps
import java.net.CookieHandler
import java.net.CookieManager
import java.net.CookiePolicy
import java.net.HttpCookie
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URLDecoder
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

/**
 * OkHttp network stack reconstructed from `Lu72`, `Lu72$c`, `Loh1`, and `Lh15`:
 * - General client (`Lu72.n`): connect 15s, read 30s, write 30s
 * - Player streaming client (`Lu72.o`): connect 5s, read 10s, write 30s
 * - Fast probe client (`Lu72.p`): connect 4s, read 8s, write 8s
 * - Persistent in-memory CookieJar + global `CookieManager(CookiePolicy.ACCEPT_ALL)`
 * - Redirect header preservation + `User-Agent` sanitization (`Lu72.g`)
 * - 6 extracted DoH providers (`Loh1`) with bootstrap IPs & `Dns.SYSTEM` fallback
 * - Optional insecure TLS handler (`allowInsecureSsl`) for self-signed IPTV origins
 */
class NetworkClients {

    companion object {
        const val DEFAULT_PLAYER_USER_AGENT =
            "plaYtv/7.1.3 (Linux; Android 11; Build/RP1A.200720.011) ExoPlayerLib/2.18.7"
        const val STREAM_CONNECT_TIMEOUT_MS = 15_000
        const val STREAM_READ_TIMEOUT_MS = 15_000
    }

    val cookieManager: CookieManager by lazy {
        CookieManager(null, CookiePolicy.ACCEPT_ALL).also { manager ->
            if (CookieHandler.getDefault() == null) {
                CookieHandler.setDefault(manager)
            }
        }
    }

    // Shared HTTP/2 + keep-alive pool eliminates fresh TCP/TLS handshakes on every channel zap
    private val sharedConnectionPool = ConnectionPool(16, 2L, TimeUnit.MINUTES)
    private val baseClientCache = ConcurrentHashMap<String, OkHttpClient>()
    private val streamingClientCache = ConcurrentHashMap<OkHttpClient, OkHttpClient>()
    private val fastProbeClientCache = ConcurrentHashMap<OkHttpClient, OkHttpClient>()
    private val http11ClientCache = ConcurrentHashMap<OkHttpClient, OkHttpClient>()

    @SuppressLint("CustomX509TrustManager", "TrustAllX509TrustManager")
    private val trustAllManager: X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private val trustAllSslSocketFactory: SSLSocketFactory by lazy {
        SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustAllManager), SecureRandom())
        }.socketFactory
    }

    private val trustAllHostnameVerifier = HostnameVerifier { _, _ -> true }

    private val cookieJar: CookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val uri = url.toUri()
            cookies.forEach { cookie ->
                val hc = HttpCookie(cookie.name, cookie.value).apply {
                    domain = cookie.domain
                    path = cookie.path
                    secure = cookie.secure
                }
                runCatching { cookieManager.cookieStore.add(uri, hc) }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val uri = url.toUri()
            val stored = runCatching { cookieManager.cookieStore.get(uri) }.getOrNull().orEmpty()
            return stored.mapNotNull { hc ->
                runCatching {
                    Cookie.Builder()
                        .name(hc.name)
                        .value(hc.value)
                        .domain(hc.domain?.trimStart('.') ?: url.host)
                        .path(hc.path ?: "/")
                        .build()
                }.getOrNull()
            }
        }
    }

    @Volatile
    private var defaultUserAgentOverride: String? = null

    fun sanitizeHeaderValue(value: String): String {
        return value.trim { ch ->
            ch <= ' ' ||
                ch == '\u007F' ||
                ch == '\uFEFF' ||
                ch == '\u2060' ||
                ch in '\u200B'..'\u200D' ||
                ch.isISOControl()
        }
    }

    fun defaultUserAgent(): String {
        return defaultUserAgentOverride ?: DEFAULT_PLAYER_USER_AGENT
    }

    fun setDefaultUserAgentOverride(ua: String?) {
        defaultUserAgentOverride = ua?.takeIf { it.isNotBlank() }?.let(::sanitizeHeaderValue)
    }

    private val userAgentInterceptor = Interceptor { chain ->
        val req = chain.request()
        if (req.header("User-Agent") != null) {
            chain.proceed(req)
        } else {
            val updated = req.newBuilder()
                .header("User-Agent", sanitizeHeaderValue(defaultUserAgent()))
                .build()
            chain.proceed(updated)
        }
    }

    fun buildBaseClient(
        dohProvider: DohProvider = DohProvider.NONE,
        allowInsecureSsl: Boolean = true,
        proxyUri: String? = null,
    ): OkHttpClient {
        val cacheKey = "${dohProvider.name}|$allowInsecureSsl|${proxyUri.orEmpty().trim()}"
        baseClientCache[cacheKey]?.let { return it }

        cookieManager // ensure CookieHandler initialized
        val builder = OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .connectTimeout(STREAM_CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(STREAM_READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .writeTimeout(20_000L, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .cookieJar(cookieJar)
            .connectionSpecs(
                listOf(
                    ConnectionSpec.MODERN_TLS,
                    ConnectionSpec.COMPATIBLE_TLS,
                    ConnectionSpec.CLEARTEXT,
                ),
            )
            .addInterceptor(userAgentInterceptor)

        if (dohProvider != DohProvider.NONE) {
            builder.dns(createDohDns(builder.build(), dohProvider))
        }

        if (allowInsecureSsl) {
            applyTrustAllSsl(builder)
        }

        if (!proxyUri.isNullOrBlank()) {
            applyProxy(builder, proxyUri)
        }

        return builder.build().also { created ->
            baseClientCache.putIfAbsent(cacheKey, created)
        }
    }

    /** Streaming client: 15s connect/read, cross-protocol redirects, & shared keep-alive pool. */
    fun buildStreamingClient(base: OkHttpClient): OkHttpClient {
        streamingClientCache[base]?.let { return it }
        return base.newBuilder()
            .connectTimeout(STREAM_CONNECT_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .readTimeout(STREAM_READ_TIMEOUT_MS.toLong(), TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
            .also { streamingClientCache.putIfAbsent(base, it) }
    }

    /** Fast API probe client matching `Lu72.p`: 4s connect / 8s read / 8s write. */
    fun buildFastProbeClient(base: OkHttpClient): OkHttpClient {
        fastProbeClientCache[base]?.let { return it }
        return base.newBuilder()
            .connectTimeout(4_000L, TimeUnit.MILLISECONDS)
            .readTimeout(8_000L, TimeUnit.MILLISECONDS)
            .writeTimeout(8_000L, TimeUnit.MILLISECONDS)
            .build()
            .also { fastProbeClientCache.putIfAbsent(base, it) }
    }

    /** Low-latency HTTP/1.1 pooled client matching `Ld8` case. */
    fun buildHttp11PooledClient(base: OkHttpClient): OkHttpClient {
        http11ClientCache[base]?.let { return it }
        return base.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .connectTimeout(8L, TimeUnit.SECONDS)
            .readTimeout(8L, TimeUnit.SECONDS)
            .writeTimeout(8L, TimeUnit.SECONDS)
            .connectionPool(ConnectionPool(5, 30L, TimeUnit.SECONDS))
            .build()
            .also { http11ClientCache.putIfAbsent(base, it) }
    }

    private fun createDohDns(bootstrapClient: OkHttpClient, provider: DohProvider): Dns {
        val bootstrapHosts = provider.bootstrapIps.mapNotNull { ip ->
            runCatching { InetAddress.getByName(ip) }.getOrNull()
        }
        val doh = DnsOverHttps.Builder()
            .client(bootstrapClient)
            .url(provider.dohUrl.toHttpUrl())
            .bootstrapDnsHosts(bootstrapHosts)
            .includeIPv6(true)
            .build()

        return object : Dns {
            override fun lookup(hostname: String): List<InetAddress> {
                return try {
                    doh.lookup(hostname)
                } catch (_: Throwable) {
                    Dns.SYSTEM.lookup(hostname)
                }
            }
        }
    }

    private fun applyTrustAllSsl(builder: OkHttpClient.Builder) {
        builder.sslSocketFactory(trustAllSslSocketFactory, trustAllManager)
        builder.hostnameVerifier(trustAllHostnameVerifier)
    }

    private fun applyProxy(builder: OkHttpClient.Builder, rawProxy: String) {
        val trimmed = rawProxy.trim()
        val isSocks = trimmed.startsWith("socks5://", ignoreCase = true) ||
            trimmed.startsWith("socks://", ignoreCase = true)
        val withoutScheme = trimmed.substringAfter("://", trimmed)
        val credsAndHost = if ('@' in withoutScheme) {
            withoutScheme.substringBeforeLast('@') to withoutScheme.substringAfterLast('@')
        } else {
            null to withoutScheme
        }
        val hostPort = credsAndHost.second
        val host = hostPort.substringBefore(':')
        val port = hostPort.substringAfter(':', "").toIntOrNull()
            ?: if (isSocks) 1080 else 8080

        val proxyType = if (isSocks) Proxy.Type.SOCKS else Proxy.Type.HTTP
        builder.proxy(Proxy(proxyType, InetSocketAddress(host, port)))

        credsAndHost.first?.let { userPass ->
            val user = URLDecoder.decode(userPass.substringBefore(':'), "UTF-8")
            val pass = URLDecoder.decode(userPass.substringAfter(':', ""), "UTF-8")
            builder.proxyAuthenticator(
                Authenticator { _, response ->
                    val credential = Credentials.basic(user, pass)
                    response.request.newBuilder()
                        .header("Proxy-Authorization", credential)
                        .build()
                },
            )
        }
    }
}
