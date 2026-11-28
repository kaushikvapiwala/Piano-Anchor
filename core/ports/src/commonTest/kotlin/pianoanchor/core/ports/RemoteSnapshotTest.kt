package pianoanchor.core.ports

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class RemoteSnapshotTest {
    @Test
    fun `holds the bytes and the version it was given`() {
        val snapshot = RemoteSnapshot(byteArrayOf(1, 2), "v1")
        assertContentEquals(byteArrayOf(1, 2), snapshot.bytes)
        assertEquals("v1", snapshot.version)
    }
}
