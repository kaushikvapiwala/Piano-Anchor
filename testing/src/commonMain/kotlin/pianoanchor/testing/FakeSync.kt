package pianoanchor.testing

import pianoanchor.core.model.SyncFailure
import pianoanchor.core.model.SyncUnavailableException
import pianoanchor.core.ports.RemoteSnapshot
import pianoanchor.core.ports.SyncPort

/**
 * In-memory [SyncPort]: one remote file with a version tag that changes on every write, forgetting everything when
 * the process ends. Tests steer it: [failWith] makes every call throw, [beforeWrite] runs just before a write is
 * checked (another phone writing in between makes the write clash) and [put] plants bytes as another phone's write.
 */
class FakeSync : SyncPort {
    private var bytes: ByteArray? = null
    private var counter = 0

    /** While not null, every call throws a [SyncUnavailableException] with this reason. */
    var failWith: SyncFailure? = null

    /** Runs at the start of every [write], before its version is checked. */
    var beforeWrite: suspend () -> Unit = {}

    /** How many times [write] was called, clashes included. */
    var writeCalls: Int = 0
        private set

    /** The bytes now on the remote, or null when there is no file. */
    val stored: ByteArray? get() = bytes

    /** Writes [content] as if another phone did, giving the file a new version. */
    fun put(content: ByteArray) {
        bytes = content
        counter++
    }

    override suspend fun read(): RemoteSnapshot? {
        failIfFailing()
        return bytes?.let { RemoteSnapshot(it, "v$counter") }
    }

    override suspend fun write(
        bytes: ByteArray,
        expectedVersion: String?,
    ): Boolean {
        failIfFailing()
        writeCalls++
        beforeWrite()
        val current = this.bytes?.let { "v$counter" }
        if (current != expectedVersion) return false
        put(bytes)
        return true
    }

    override suspend fun delete() {
        failIfFailing()
        bytes = null
    }

    private fun failIfFailing() {
        failWith?.let { throw SyncUnavailableException(it, "sync is unavailable: $it") }
    }
}
