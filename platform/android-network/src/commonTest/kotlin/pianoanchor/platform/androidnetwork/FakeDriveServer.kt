package pianoanchor.platform.androidnetwork

/**
 * An in-memory Google Drive app-data folder behind the [HttpClient] seam: it answers the file lookup, the download,
 * the multipart create, the media update and the delete the way Drive v3 does, with a `version` that grows with every
 * change. [respondWith] and [failure] make the next requests fail instead; every request is kept in [requests].
 */
internal class FakeDriveServer : HttpClient {
    class Stored(
        val id: String,
        var bytes: ByteArray,
        var version: Long,
    )

    val files = mutableListOf<Stored>()
    val requests = mutableListOf<HttpRequest>()

    /** While not null, every request is answered with this status and body instead. */
    var respondWith: HttpResponse? = null

    /** While not null, every request throws it. */
    var failure: Exception? = null

    private var counter = 0L

    /** Puts a file in the folder as if another phone made it. */
    fun plant(bytes: ByteArray): Stored = Stored("file-${++counter}", bytes, ++counter).also { files += it }

    override suspend fun send(request: HttpRequest): HttpResponse {
        requests += request
        failure?.let { throw it }
        respondWith?.let { return it }
        val url = request.url
        val id = url.substringAfter("/files/", "").substringBefore('?')
        return when {
            request.method == "GET" && url.startsWith(FILES_URL + "?") -> list()
            request.method == "GET" && url.endsWith("?alt=media") -> download(id)
            request.method == "POST" && url.startsWith("$UPLOAD_URL?uploadType=multipart") -> create(request)
            request.method == "PATCH" && url.contains("uploadType=media") -> update(id, request)
            request.method == "DELETE" -> delete(id)
            else -> HttpResponse(400, "unexpected ${request.method} $url")
        }
    }

    private fun list(): HttpResponse {
        val items = files.joinToString(",") { """{"id":"${it.id}","version":"${it.version}","kind":"drive#file"}""" }
        return HttpResponse(200, """{"files":[$items]}""")
    }

    private fun download(id: String): HttpResponse =
        files.firstOrNull { it.id == id }?.let { HttpResponse(200, it.bytes) } ?: HttpResponse(404, "{}")

    private fun create(request: HttpRequest): HttpResponse {
        val boundary = request.headers.getValue("Content-Type").substringAfter("boundary=")
        val body = checkNotNull(request.body)
        val delimiter = "\r\n--$boundary".encodeToByteArray()
        val metadataStart = body.indexOf("\r\n\r\n".encodeToByteArray(), 0) + 4
        val metadataEnd = body.indexOf(delimiter, metadataStart)
        val metadata = body.copyOfRange(metadataStart, metadataEnd).decodeToString()
        val mediaStart = body.indexOf("\r\n\r\n".encodeToByteArray(), metadataEnd) + 4
        val mediaEnd = body.lastIndexOf(delimiter)
        check("\"name\":\"piano-anchor-progress.json\"" in metadata && "\"appDataFolder\"" in metadata) { metadata }
        val stored = plant(body.copyOfRange(mediaStart, mediaEnd))
        return HttpResponse(200, """{"id":"${stored.id}"}""")
    }

    private fun update(
        id: String,
        request: HttpRequest,
    ): HttpResponse {
        val file = files.firstOrNull { it.id == id } ?: return HttpResponse(404, "{}")
        file.bytes = checkNotNull(request.body)
        file.version = ++counter
        return HttpResponse(200, """{"id":"$id"}""")
    }

    private fun delete(id: String): HttpResponse =
        if (files.removeAll { it.id == id }) HttpResponse(204, "") else HttpResponse(404, "{}")
}

internal const val FILES_URL = "https://www.googleapis.com/drive/v3/files"
internal const val UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"

private fun ByteArray.indexOf(
    pattern: ByteArray,
    from: Int,
): Int = (from..size - pattern.size).first { start -> pattern.indices.all { this[start + it] == pattern[it] } }

private fun ByteArray.lastIndexOf(pattern: ByteArray): Int =
    (size - pattern.size downTo 0).first { start -> pattern.indices.all { this[start + it] == pattern[it] } }
