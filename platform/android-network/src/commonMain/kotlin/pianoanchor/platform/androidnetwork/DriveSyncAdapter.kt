package pianoanchor.platform.androidnetwork

import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.AccountPort
import pianoanchor.core.ports.RemoteSnapshot
import pianoanchor.core.ports.SyncPort

/** The name of the one file in the app-data folder. */
private const val FILE_NAME = "piano-anchor-progress.json"

private const val FILES = "https://www.googleapis.com/drive/v3/files"
private const val UPLOAD = "https://www.googleapis.com/upload/drive/v3/files"

/**
 * The file lookup: only the hidden app-data folder, by name, not in the bin, oldest first (a second copy made by two
 * phones signing in at once is ignored by [read] and [write] and removed by [delete]).
 */
private const val FIND_QUERY =
    "spaces=appDataFolder&q=name%20%3D%20%27$FILE_NAME%27%20and%20trashed%20%3D%20false" +
        "&orderBy=createdTime&pageSize=100&fields=files(id,version)"

/** The metadata of the new file: its name, and the hidden app-data folder as its parent. */
private const val METADATA = """{"name":"$FILE_NAME","parents":["appDataFolder"]}"""

private const val JSON_TYPE = "application/json"
private const val BOUNDARY = "piano_anchor_5f2c9b1e7a"
private const val CRLF = "\r\n"

private const val HTTP_UNAUTHORIZED = 401
private const val HTTP_FORBIDDEN = 403
private const val HTTP_NOT_FOUND = 404
private const val HTTP_TOO_MANY_REQUESTS = 429
private const val HTTP_SERVER_ERROR = 500
private const val HTTP_NO_CONTENT = 204
private const val HUNDRED = 100
private const val SUCCESS_CLASS = 2

/** 403 reasons that mean the Drive is full, that the grant is gone, and that Google asks to slow down. */
private const val REASON_FULL = "storageQuotaExceeded"
private val REASONS_GRANT = setOf("insufficientPermissions", "authError", "forbidden")
private val REASONS_BUSY = setOf("rateLimitExceeded", "userRateLimitExceeded", "quotaExceeded", "dailyLimitExceeded")

private val json = Json { ignoreUnknownKeys = true }

@Serializable
private class FileList(
    val files: List<DriveFile>,
)

@Serializable
private class DriveFile(
    val id: String,
    val version: String,
)

@Serializable
private class ErrorBody(
    val error: ErrorDetail,
)

@Serializable
private class ErrorDetail(
    val errors: List<ErrorReason>,
)

@Serializable
private class ErrorReason(
    val reason: String,
)

/**
 * [SyncPort] over Google Drive REST v3, in the hidden app-data folder: one file `piano-anchor-progress.json`, written
 * whole. The version tag is Drive's own `version` of the file. Drive has no conditional update, so [write] reads the
 * version again just before it updates and returns false when it moved; the small window left is healed by the merge
 * of the next sync (`docs/protocols/drive-sync.md`). Every request carries only a bearer token from [account]; Drive
 * learns nothing else. Failures are [SyncUnavailableException]s: 401 and a lost grant are `SIGNED_OUT`, a full Drive
 * is `REMOTE_FULL`, network trouble, rate limits and 5xx are `OFFLINE` (try again later), anything else is `OTHER`.
 * Create it on Android with `DriveSyncAdapter(account)`.
 * Contract: `SyncPortContractTest`.
 */
public class DriveSyncAdapter internal constructor(
    private val http: HttpClient,
    private val account: AccountPort,
) : SyncPort {
    override suspend fun read(): RemoteSnapshot? {
        val file = find().firstOrNull() ?: return null
        // The version first, then the content: content newer than its tag only makes the next write clash and retry.
        return RemoteSnapshot(call("GET", "$FILES/${file.id}?alt=media").body, file.version)
    }

    override suspend fun write(
        bytes: ByteArray,
        expectedVersion: String?,
    ): Boolean {
        val file = find().firstOrNull()
        return when {
            file == null && expectedVersion != null -> false
            file == null -> create(bytes)
            file.version != expectedVersion -> false
            else -> update(file, bytes)
        }
    }

    override suspend fun delete() {
        find().forEach { call("DELETE", "$FILES/${it.id}", okStatuses = setOf(HTTP_NO_CONTENT, HTTP_NOT_FOUND)) }
    }

    private suspend fun find(): List<DriveFile> = decode<FileList>(call("GET", "$FILES?$FIND_QUERY").text).files

    private suspend fun create(bytes: ByteArray): Boolean {
        val head = "--$BOUNDARY${CRLF}Content-Type: $JSON_TYPE; charset=UTF-8$CRLF$CRLF$METADATA$CRLF"
        val media = "--$BOUNDARY${CRLF}Content-Type: $JSON_TYPE$CRLF$CRLF"
        val body =
            head.encodeToByteArray() + media.encodeToByteArray() + bytes + "$CRLF--$BOUNDARY--".encodeToByteArray()
        call("POST", "$UPLOAD?uploadType=multipart&fields=id", "multipart/related; boundary=$BOUNDARY", body)
        return true
    }

    private suspend fun update(
        file: DriveFile,
        bytes: ByteArray,
    ): Boolean {
        call("PATCH", "$UPLOAD/${file.id}?uploadType=media&fields=id", JSON_TYPE, bytes)
        return true
    }

    /** One authorised request; throws the [SyncUnavailableException] its failure maps to. */
    private suspend fun call(
        method: String,
        url: String,
        contentType: String? = null,
        body: ByteArray? = null,
        okStatuses: Set<Int> = emptySet(),
    ): HttpResponse {
        val headers =
            buildMap {
                put("Authorization", "Bearer ${account.accessToken()}")
                contentType?.let { put("Content-Type", it) }
            }
        val response = transport(HttpRequest(method, url, headers, body))
        return response.takeIf { it.status / HUNDRED == SUCCESS_CLASS || it.status in okStatuses }
            ?: throw SyncUnavailableException(reasonOf(response), "Drive $method answered ${response.status}")
    }

    @Suppress("TooGenericExceptionCaught") // Whatever the transport throws is network trouble.
    private suspend fun transport(request: HttpRequest): HttpResponse =
        try {
            http.send(request)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw SyncUnavailableException(SyncFailure.OFFLINE, "Drive ${request.method} failed: ${e.message}", e)
        }

    private fun reasonOf(response: HttpResponse): SyncFailure =
        when (response.status) {
            HTTP_UNAUTHORIZED -> SyncFailure.SIGNED_OUT

            HTTP_FORBIDDEN -> forbiddenReason(response)

            // 404: the file went between the lookup and the request (another phone deleted it): look again later.
            HTTP_NOT_FOUND, HTTP_TOO_MANY_REQUESTS -> SyncFailure.OFFLINE

            else -> if (response.status >= HTTP_SERVER_ERROR) SyncFailure.OFFLINE else SyncFailure.OTHER
        }

    private fun forbiddenReason(response: HttpResponse): SyncFailure {
        val reasons =
            try {
                json
                    .decodeFromString<ErrorBody>(response.text)
                    .error
                    .errors
                    .map { it.reason }
            } catch (_: IllegalArgumentException) {
                emptyList()
            }
        return when {
            REASON_FULL in reasons -> SyncFailure.REMOTE_FULL
            reasons.any { it in REASONS_GRANT } -> SyncFailure.SIGNED_OUT
            reasons.any { it in REASONS_BUSY } -> SyncFailure.OFFLINE
            else -> SyncFailure.OTHER
        }
    }

    private inline fun <reified T> decode(text: String): T =
        try {
            json.decodeFromString<T>(text)
        } catch (e: IllegalArgumentException) {
            throw SyncUnavailableException(SyncFailure.OTHER, "Drive answered something unreadable", e)
        }
}
