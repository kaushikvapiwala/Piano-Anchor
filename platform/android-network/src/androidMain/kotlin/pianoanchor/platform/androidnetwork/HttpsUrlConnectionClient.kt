package pianoanchor.platform.androidnetwork

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pianoanchor.core.model.ExcludeFromCoverage
import pianoanchor.core.ports.AccountPort
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

private const val GLUE = "thin HttpsURLConnection glue; checked on a device (owner checks M3.6 and M8.3)"

/** Time allowed to connect, and then to wait for data: a sync must never hold anything up for long. */
private const val TIMEOUT_MS = 10_000

/** Logcat tag of the network glue (docs/debugging.md); debug and info lines are stripped from release. */
private const val TAG = "PianoAnchorNet"

private const val HTTP_BAD_REQUEST = 400

/** `HttpURLConnection` can't send PATCH; Google's APIs accept a POST that names the real method in this header. */
private const val METHOD_OVERRIDE = "X-HTTP-Method-Override"

/**
 * Creates the update check for [repository] (`owner/name`), identifying the app as `PianoAnchor/[appVersion]`. It
 * keeps no state, so one instance serves the whole app.
 */
@ExcludeFromCoverage(GLUE)
public fun GitHubUpdateCheckAdapter(
    appVersion: String,
    repository: String,
): GitHubUpdateCheckAdapter = GitHubUpdateCheckAdapter(HttpsUrlConnectionClient(), appVersion, repository)

/**
 * Creates the Google Drive sync, authorised by the token of [account] (docs/protocols/drive-sync.md). It keeps no
 * state, so one instance serves the whole app.
 */
@ExcludeFromCoverage(GLUE)
public fun DriveSyncAdapter(account: AccountPort): DriveSyncAdapter =
    DriveSyncAdapter(HttpsUrlConnectionClient(), account)

/**
 * [HttpClient] over `HttpsURLConnection`: [TIMEOUT_MS] to connect and to read, no cache and no cookies. A PATCH goes
 * out as a POST with [METHOD_OVERRIDE]. Blocks a `Dispatchers.IO` thread for at most the timeouts. Logs each request's
 * method, status or failure under [TAG], never its body or headers.
 */
@ExcludeFromCoverage(GLUE)
internal class HttpsUrlConnectionClient : HttpClient {
    override suspend fun send(request: HttpRequest): HttpResponse =
        withContext(Dispatchers.IO) {
            val connection = URL(request.url).openConnection() as HttpsURLConnection
            val label = "${request.method} ${request.url.substringBefore('?')}"
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.useCaches = false
                if (request.method == "PATCH") {
                    connection.requestMethod = "POST"
                    connection.setRequestProperty(METHOD_OVERRIDE, "PATCH")
                } else {
                    connection.requestMethod = request.method
                }
                request.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
                request.body?.let { body ->
                    connection.doOutput = true
                    connection.setFixedLengthStreamingMode(body.size)
                    connection.outputStream.use { it.write(body) }
                }
                val status = connection.responseCode
                if (status <
                    HTTP_BAD_REQUEST
                ) {
                    Log.i(TAG, "$label: HTTP $status")
                } else {
                    Log.w(TAG, "$label: HTTP $status")
                }
                val stream = if (status < HTTP_BAD_REQUEST) connection.inputStream else connection.errorStream
                HttpResponse(status, stream?.use { it.readBytes() } ?: ByteArray(0))
            } catch (e: IOException) {
                Log.w(TAG, "$label failed", e)
                throw e
            } finally {
                connection.disconnect()
            }
        }
}
