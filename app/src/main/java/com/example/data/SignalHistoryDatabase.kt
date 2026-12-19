package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.core.SignalDirection
import com.example.core.TrackedSignalRecord
import com.example.core.TradeStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Entity(tableName = "tracked_signals")
data class TrackedSignalEntity(
    @PrimaryKey val id: String,
    val brokerName: String,
    val marketId: String,
    val marketSymbol: String,
    val timeframeCode: String,
    val direction: String,
    val accuracyPct: Int,
    val entryPrice: Double,
    val stopLoss: Double,
    val takeProfit: Double,
    val exitPrice: Double?,
    val openedAtMs: Long,
    val expiresAtMs: Long,
    val status: String,
    val geminiAligned: Boolean,
    val noteBn: String,
    val decimals: Int,
) {
    fun toDomain(): TrackedSignalRecord = TrackedSignalRecord(
        id = id,
        brokerName = brokerName,
        marketId = marketId,
        marketSymbol = marketSymbol,
        timeframeCode = timeframeCode,
        direction = runCatching { SignalDirection.valueOf(direction) }.getOrDefault(SignalDirection.WAIT_HOLD),
        accuracyPct = accuracyPct,
        entryPrice = entryPrice,
        stopLoss = stopLoss,
        takeProfit = takeProfit,
        exitPrice = exitPrice,
        openedAtMs = openedAtMs,
        expiresAtMs = expiresAtMs,
        status = runCatching { TradeStatus.valueOf(status) }.getOrDefault(TradeStatus.PENDING),
        geminiAligned = geminiAligned,
        noteBn = noteBn,
        decimals = decimals,
    )

    companion object {
        fun fromDomain(r: TrackedSignalRecord) = TrackedSignalEntity(
            id = r.id,
            brokerName = r.brokerName,
            marketId = r.marketId,
            marketSymbol = r.marketSymbol,
            timeframeCode = r.timeframeCode,
            direction = r.direction.name,
            accuracyPct = r.accuracyPct,
            entryPrice = r.entryPrice,
            stopLoss = r.stopLoss,
            takeProfit = r.takeProfit,
            exitPrice = r.exitPrice,
            openedAtMs = r.openedAtMs,
            expiresAtMs = r.expiresAtMs,
            status = r.status.name,
            geminiAligned = r.geminiAligned,
            noteBn = r.noteBn,
            decimals = r.decimals,
        )
    }
}

@Dao
interface TrackedSignalDao {
    @Query("SELECT * FROM tracked_signals ORDER BY openedAtMs DESC")
    fun observeAll(): Flow<List<TrackedSignalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: TrackedSignalEntity)

    @Query("UPDATE tracked_signals SET status = :status, exitPrice = :exitPrice, noteBn = :noteBn WHERE id = :id")
    suspend fun updateOutcome(id: String, status: String, exitPrice: Double?, noteBn: String)

    @Query("DELETE FROM tracked_signals WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM tracked_signals")
    suspend fun clearAll()
}

@Database(
    entities = [TrackedSignalEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class SignalHistoryDatabase : RoomDatabase() {
    abstract fun trackedSignalDao(): TrackedSignalDao

    companion object {
        @Volatile
        private var INSTANCE: SignalHistoryDatabase? = null

        fun getInstance(context: Context): SignalHistoryDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SignalHistoryDatabase::class.java,
                    "signal_pulse_history.db",
                ).build().also { INSTANCE = it }
            }
    }
}

class SignalHistoryRepository(context: Context) {
    private val dao = SignalHistoryDatabase.getInstance(context).trackedSignalDao()

    val historyFlow: Flow<List<TrackedSignalRecord>> = dao.observeAll().map { list ->
        list.map { it.toDomain() }
    }

    suspend fun save(record: TrackedSignalRecord) {
        dao.upsert(TrackedSignalEntity.fromDomain(record))
    }

    suspend fun updateOutcome(id: String, status: TradeStatus, exitPrice: Double?, noteBn: String) {
        dao.updateOutcome(id, status.name, exitPrice, noteBn)
    }

    suspend fun delete(id: String) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }
}
