package pianoanchor.platform.storage

import app.cash.sqldelight.db.SqlDriver
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import pianoanchor.core.model.Instrument
import pianoanchor.core.model.InstrumentIdentity
import pianoanchor.core.model.isStableDeviceId
import pianoanchor.core.ports.InstrumentRepositoryPort
import pianoanchor.platform.storage.db.InstrumentQueries
import pianoanchor.platform.storage.db.PianoAnchorDatabase
import kotlin.time.Instant

/**
 * [InstrumentRepositoryPort] in the on-device SQLite database. [driver] comes from `createPianoAnchorDatabaseDriver`
 * (schema created, foreign keys on); every query runs on [dispatcher] (`Dispatchers.IO` in the app). Instants are
 * stored as epoch milliseconds, so anything finer is dropped.
 */
public class SqlInstrumentRepositoryAdapter(
    driver: SqlDriver,
    private val dispatcher: CoroutineDispatcher,
) : InstrumentRepositoryPort {
    private val queries = PianoAnchorDatabase(driver).instrumentQueries

    override suspend fun upsert(instrument: Instrument): Unit =
        withContext(dispatcher) {
            storage("upsert") { queries.store(instrument, replaceIdentity = !isStableDeviceId(instrument.deviceId)) }
        }

    override suspend fun get(deviceId: String): Instrument? =
        withContext(dispatcher) {
            storage("get") { queries.selectByDeviceId(deviceId, ::toInstrument).executeAsOneOrNull() }
        }

    override suspend fun setSustainPedal(
        deviceId: String,
        sustainPedal: Boolean,
        at: Instant,
    ): Unit =
        withContext(dispatcher) {
            storage("setSustainPedal") {
                queries.setSustainPedal(sustainPedal.toLong(), at.toEpochMilliseconds(), deviceId)
            }
        }

    override suspend fun latest(): Instrument? =
        withContext(dispatcher) {
            storage("latest") { queries.selectLatest(::toInstrument).executeAsOneOrNull() }
        }
}

/**
 * Writes [instrument]. With [replaceIdentity] its identity always replaces a stored one (null clears it); without, a
 * null identity keeps the stored one (`upsert` in `Instrument.sq`).
 */
internal fun InstrumentQueries.store(
    instrument: Instrument,
    replaceIdentity: Boolean,
) {
    val identity = instrument.identity
    val upsert = if (replaceIdentity) ::upsertReplacingIdentity else ::upsert
    upsert(
        instrument.deviceId,
        instrument.name,
        identity?.let { it.manufacturerId.toHex() },
        identity?.family?.toLong(),
        identity?.model?.toLong(),
        identity?.let { it.version.toHex() },
        instrument.firstSeen.toEpochMilliseconds(),
        instrument.lastSeen.toEpochMilliseconds(),
        instrument.updatedAt.toEpochMilliseconds(),
        instrument.sustainPedal.toLong(),
    )
}

// The table's CHECK makes the identity columns all null or all set, so the non-null assertions cannot fail.
@Suppress("LongParameterList")
internal fun toInstrument(
    deviceId: String,
    name: String,
    mfrId: String?,
    family: Long?,
    model: Long?,
    version: String?,
    firstSeenMs: Long,
    lastSeenMs: Long,
    updatedAtMs: Long,
    sustainPedal: Long,
) = Instrument(
    deviceId = deviceId,
    name = name,
    identity =
        mfrId?.let {
            InstrumentIdentity(it.hexToBytes(), family!!.toInt(), model!!.toInt(), version!!.hexToBytes())
        },
    firstSeen = Instant.fromEpochMilliseconds(firstSeenMs),
    lastSeen = Instant.fromEpochMilliseconds(lastSeenMs),
    updatedAt = Instant.fromEpochMilliseconds(updatedAtMs),
    sustainPedal = sustainPedal != 0L,
)

private fun Boolean.toLong() = if (this) 1L else 0L
