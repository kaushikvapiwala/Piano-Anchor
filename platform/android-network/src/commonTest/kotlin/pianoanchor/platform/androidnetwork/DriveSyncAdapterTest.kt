package pianoanchor.platform.androidnetwork

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import pianoanchor.core.model.GoogleAccount
import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.SyncPort
import pianoanchor.testing.FakeAccount
import pianoanchor.testing.SyncPortContractTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The adapter over the in-memory Drive: the port contract, then the requests it makes and the failures it maps. */
class DriveSyncAdapterContractTest : SyncPortContractTest() {
    override fun createSubject(): SyncPort = DriveSyncAdapter(FakeDriveServer(), signedIn())
}

private fun signedIn() = FakeAccount().apply { signedIn = GoogleAccount("learner@example.com") }

class DriveSyncAdapterTest {
    private val drive = FakeDriveServer()
    private val adapter = DriveSyncAdapter(drive, signedIn())
    private val first = byteArrayOf(1, 2, 3, 10, 13, 10, 127)
    private val second = "{\"second\":\"é\"}".encodeToByteArray()

    private suspend fun failure(block: suspend () -> Unit): SyncFailure =
        assertFailsWith<SyncUnavailableException> { block() }.reason

    @Test
    fun `read finds the file in appDataFolder by name`() =
        runTest {
            val file = drive.plant(first)
            val read = assertNotNull(adapter.read())
            assertContentEquals(first, read.bytes)
            assertEquals(file.version.toString(), read.version)
            val lookup = drive.requests.first().url
            assertTrue("spaces=appDataFolder" in lookup)
            assertTrue("piano-anchor-progress.json" in lookup)
            assertTrue("trashed%20%3D%20false" in lookup)
            assertEquals("$FILES_URL/${file.id}?alt=media", drive.requests.last().url)
        }

    @Test
    fun `read gives null when there is no file and downloads nothing`() =
        runTest {
            assertNull(adapter.read())
            assertEquals(1, drive.requests.size)
        }

    @Test
    fun `write creates with multipart upload when absent`() =
        runTest {
            assertTrue(adapter.write(first, null))
            val upload = drive.requests.last()
            assertEquals("POST", upload.method)
            assertEquals("$UPLOAD_URL?uploadType=multipart&fields=id", upload.url)
            assertTrue(upload.headers.getValue("Content-Type").startsWith("multipart/related; boundary="))
            assertContentEquals(first, drive.files.single().bytes)
        }

    @Test
    fun `write updates when version matches`() =
        runTest {
            val file = drive.plant(first)
            assertTrue(adapter.write(second, file.version.toString()))
            val upload = drive.requests.last()
            assertEquals("PATCH", upload.method)
            assertEquals("$UPLOAD_URL/${file.id}?uploadType=media&fields=id", upload.url)
            assertEquals("application/json", upload.headers.getValue("Content-Type"))
            assertContentEquals(second, file.bytes)
        }

    @Test
    fun `write returns false when version moved`() =
        runTest {
            val file = drive.plant(first)
            val stale = file.version.toString()
            file.version += 1
            assertFalse(adapter.write(second, stale))
            assertContentEquals(first, file.bytes)
            assertEquals(listOf("GET"), drive.requests.map { it.method })
        }

    @Test
    fun `write returns false when it expected a file that is gone or none that is there`() =
        runTest {
            assertFalse(adapter.write(first, "7"))
            assertTrue(drive.files.isEmpty())
            drive.plant(first)
            assertFalse(adapter.write(second, null))
            assertContentEquals(first, drive.files.single().bytes)
        }

    @Test
    fun `delete removes the file`() =
        runTest {
            val file = drive.plant(first)
            adapter.delete()
            assertTrue(drive.files.isEmpty())
            assertEquals("DELETE", drive.requests.last().method)
            assertEquals("$FILES_URL/${file.id}", drive.requests.last().url)
        }

    @Test
    fun `a second copy is ignored by read and write and removed by delete`() =
        runTest {
            val oldest = drive.plant(first)
            val newer = drive.plant(second)
            assertContentEquals(first, assertNotNull(adapter.read()).bytes)
            assertTrue(adapter.write(second, oldest.version.toString()))
            assertContentEquals(second, oldest.bytes)
            assertEquals(newer.bytes.toList(), second.toList())
            adapter.delete()
            assertTrue(drive.files.isEmpty())
        }

    @Test
    fun `a file that went while it was being deleted is fine`() =
        runTest {
            drive.plant(first)
            val racing =
                object : HttpClient {
                    override suspend fun send(request: HttpRequest): HttpResponse =
                        if (request.method == "DELETE") HttpResponse(404, "{}") else drive.send(request)
                }
            DriveSyncAdapter(racing, signedIn()).delete()
        }

    @Test
    fun `401 maps to sign-in-again`() =
        runTest {
            drive.respondWith = HttpResponse(401, """{"error":{"code":401}}""")
            assertEquals(SyncFailure.SIGNED_OUT, failure { adapter.read() })
        }

    @Test
    fun `403 storage quota maps to Drive full`() =
        runTest {
            drive.respondWith =
                HttpResponse(403, """{"error":{"code":403,"errors":[{"reason":"storageQuotaExceeded"}]}}""")
            assertEquals(SyncFailure.REMOTE_FULL, failure { adapter.write(first, null) })
        }

    @Test
    fun `other 403 reasons map to sign-in-again, try-later or other`() =
        runTest {
            fun forbidden(reason: String) =
                HttpResponse(403, """{"error":{"errors":[{"reason":"$reason","domain":"usageLimits"}]}}""")
            drive.respondWith = forbidden("insufficientPermissions")
            assertEquals(SyncFailure.SIGNED_OUT, failure { adapter.read() })
            drive.respondWith = forbidden("userRateLimitExceeded")
            assertEquals(SyncFailure.OFFLINE, failure { adapter.read() })
            drive.respondWith = forbidden("somethingElse")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
            drive.respondWith = HttpResponse(403, "<html>nope</html>")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
            drive.respondWith = HttpResponse(403, """{"error":{"code":403}}""")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
        }

    @Test
    fun `5xx and IO map to SyncUnavailableException`() =
        runTest {
            for (status in listOf(500, 503, 429, 404)) {
                drive.respondWith = HttpResponse(status, "{}")
                assertEquals(SyncFailure.OFFLINE, failure { adapter.read() }, "status $status")
            }
            drive.respondWith = null
            drive.failure = RuntimeException("no route to host")
            val thrown = assertFailsWith<SyncUnavailableException> { adapter.delete() }
            assertEquals(SyncFailure.OFFLINE, thrown.reason)
            assertNotNull(thrown.cause)
        }

    @Test
    fun `another client error maps to other`() =
        runTest {
            drive.respondWith = HttpResponse(400, "{}")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
        }

    @Test
    fun `an answer without a file list is unreadable`() =
        runTest {
            drive.respondWith = HttpResponse(200, "{}")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
        }

    @Test
    fun `a 403 whose reasons can't be read maps to other`() =
        runTest {
            drive.respondWith = HttpResponse(403, "{}")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
            drive.respondWith = HttpResponse(403, """{"error":{"errors":[{"domain":"x"}]}}""")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
        }

    @Test
    fun `a file entry without id or version is unreadable`() =
        runTest {
            drive.respondWith = HttpResponse(200, """{"files":[{"version":"3"}]}""")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
            drive.respondWith = HttpResponse(200, """{"files":[{"id":"x"}]}""")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
        }

    @Test
    fun `an unreadable answer maps to other`() =
        runTest {
            drive.respondWith = HttpResponse(200, "<html>captive portal</html>")
            assertEquals(SyncFailure.OTHER, failure { adapter.read() })
        }

    @Test
    fun `signed out fails without any request`() =
        runTest {
            val signedOut = DriveSyncAdapter(drive, FakeAccount())
            assertEquals(SyncFailure.SIGNED_OUT, failure { signedOut.read() })
            assertTrue(drive.requests.isEmpty())
        }

    @Test
    fun `cancellation is not swallowed`() =
        runTest {
            drive.failure = CancellationException("cancelled")
            assertFailsWith<CancellationException> { adapter.read() }
        }

    @Test
    fun `requests carry only the bearer token`() =
        runTest {
            val file = drive.plant(first)
            adapter.read()
            adapter.write(second, file.version.toString())
            adapter.delete()
            adapter.write(first, null)
            drive.requests.forEach { request ->
                assertEquals("Bearer token", request.headers.getValue("Authorization"))
                val extra = request.headers.keys - "Authorization" - "Content-Type"
                assertTrue(extra.isEmpty(), "extra headers on ${request.method}: $extra")
                assertTrue(request.url.startsWith("https://www.googleapis.com/"))
            }
            val withoutBody = drive.requests.filter { it.body == null }
            assertTrue(withoutBody.all { "Content-Type" !in it.headers })
        }
}
