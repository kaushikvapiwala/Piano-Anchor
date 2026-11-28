package pianoanchor.core.ports

import pianoanchor.core.model.SyncUnavailableException

/**
 * Driven port: the one remote file that holds the progress snapshot of every learner of the account (a hidden Google
 * Drive app-data file in the app). The port moves bytes and a version tag only: what the bytes mean is the engine's
 * business. Every call throws [SyncUnavailableException] when the remote can't be reached or refuses (offline, signed
 * out, a full Drive, a server error); a failed write never leaves a partial file behind.
 * Contract: `pianoanchor.testing.SyncPortContractTest`.
 */
public interface SyncPort {
    /** The remote snapshot bytes and their version tag, or null when no file exists. */
    public suspend fun read(): RemoteSnapshot?

    /**
     * Writes [bytes] if the remote is still at [expectedVersion] (null: the file must not exist yet) and returns true.
     * Returns false, writing nothing, when the remote changed since: its version is not [expectedVersion].
     */
    public suspend fun write(
        bytes: ByteArray,
        expectedVersion: String?,
    ): Boolean

    /** Deletes the remote file; nothing happens when there is none. */
    public suspend fun delete()
}

/** What [SyncPort.read] found: the file's [bytes] and its [version] tag, which changes with every write. */
public class RemoteSnapshot(
    public val bytes: ByteArray,
    public val version: String,
)
