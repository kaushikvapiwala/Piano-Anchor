package pianoanchor.platform.androidnetwork

/**
 * Seam between the adapters ([GitHubUpdateCheckAdapter], [DriveSyncAdapter]) and the platform's HTTPS client, so the
 * requests and the response handling run on the JVM.
 */
internal interface HttpClient {
    /**
     * Sends [request] with exactly its headers (plus whatever the transport itself adds). Throws when the request
     * can't complete (offline, timeout); a status other than 2xx is a normal [HttpResponse].
     */
    suspend fun send(request: HttpRequest): HttpResponse
}

/** One request: a [method] (`GET`, `POST`, `PATCH`, `DELETE`), an https [url], [headers] and an optional [body]. */
internal class HttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String>,
    val body: ByteArray? = null,
)

/** What a request answered: its [status] code and [body] bytes, exactly as received. */
internal class HttpResponse(
    val status: Int,
    val body: ByteArray,
) {
    constructor(status: Int, text: String) : this(status, text.encodeToByteArray())

    /** The [body] as UTF-8 text. */
    val text: String get() = body.decodeToString()
}

/** A GET of [url] with [headers] and no body. */
internal fun getRequest(
    url: String,
    headers: Map<String, String>,
): HttpRequest = HttpRequest("GET", url, headers)
