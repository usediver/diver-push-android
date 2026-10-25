package com.usediver.push

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** One request to Diver, as [Transport] sees it. */
public data class TransportRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String>,
    val body: String?,
)

/** What came back. [body] is the text, empty when there was none. */
public data class TransportResponse(val statusCode: Int, val body: String)

/**
 * Sends one request, blocking. [DiverPush] calls it off the main thread.
 * The default is [HttpUrlConnectionTransport]; tests hand in their own.
 */
public fun interface Transport {
    @Throws(IOException::class)
    public fun send(request: TransportRequest): TransportResponse
}

/** [HttpURLConnection], which every Android version has, with short timeouts. */
public class HttpUrlConnectionTransport(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000,
) : Transport {
    override fun send(request: TransportRequest): TransportResponse {
        val connection = URL(request.url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.method
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            request.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            if (request.body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(request.body.toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            // The error stream carries the body of a refusal; the regular one is null then.
            val stream = if (status >= 400) connection.errorStream else connection.inputStream
            val body = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return TransportResponse(status, body)
        } finally {
            connection.disconnect()
        }
    }
}
