package pianoanchor.platform.androidnetwork

/** An [HttpClient] that answers [response] or throws [failure], recording each request. */
internal class FakeHttpClient(
    private val response: HttpResponse? = null,
    private val failure: Exception? = null,
) : HttpClient {
    /** Each request as (url, headers). */
    val requests = mutableListOf<Pair<String, Map<String, String>>>()

    override suspend fun send(request: HttpRequest): HttpResponse {
        requests += request.url to request.headers
        failure?.let { throw it }
        return checkNotNull(response)
    }
}
