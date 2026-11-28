package pianoanchor.testing

import kotlinx.coroutines.test.runTest
import pianoanchor.core.ports.SyncPort
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Behaviour every [SyncPort] adapter must satisfy. Subclass it once per adapter, over an empty remote. */
abstract class SyncPortContractTest {
    protected abstract fun createSubject(): SyncPort

    private val first = byteArrayOf(1, 2, 3)
    private val second = byteArrayOf(4, 5)
    private val third = byteArrayOf(9)

    @Test
    fun readOnEmptyGivesNull() =
        runTest {
            assertNull(createSubject().read())
        }

    @Test
    fun writeWithNullExpectedCreates() =
        runTest {
            val remote = createSubject()
            assertTrue(remote.write(first, expectedVersion = null))
            val read = assertNotNull(remote.read())
            assertContentEquals(first, read.bytes)
        }

    @Test
    fun writeWithTheCurrentVersionReplacesAndChangesTheVersion() =
        runTest {
            val remote = createSubject()
            remote.write(first, expectedVersion = null)
            val before = assertNotNull(remote.read())
            assertTrue(remote.write(second, expectedVersion = before.version))
            val after = assertNotNull(remote.read())
            assertContentEquals(second, after.bytes)
            assertNotEquals(before.version, after.version)
        }

    @Test
    fun writeWithStaleVersionReturnsFalse() =
        runTest {
            val remote = createSubject()
            remote.write(first, expectedVersion = null)
            val stale = assertNotNull(remote.read()).version
            remote.write(second, expectedVersion = stale)
            assertFalse(remote.write(third, expectedVersion = stale))
            assertContentEquals(second, assertNotNull(remote.read()).bytes)
        }

    @Test
    fun writeExpectingNoFileReturnsFalseWhenOneExists() =
        runTest {
            val remote = createSubject()
            remote.write(first, expectedVersion = null)
            assertFalse(remote.write(second, expectedVersion = null))
            assertEquals(first.toList(), assertNotNull(remote.read()).bytes.toList())
        }

    @Test
    fun deleteThenReadGivesNull() =
        runTest {
            val remote = createSubject()
            remote.write(first, expectedVersion = null)
            remote.delete()
            assertNull(remote.read())
        }

    @Test
    fun deleteOnEmptyDoesNothing() =
        runTest {
            val remote = createSubject()
            remote.delete()
            assertNull(remote.read())
        }
}
