package com.example.cloud

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.core.SignalDirection
import com.example.core.TrackedSignalRecord
import com.example.core.TradeStatus
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class JournalCloudRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val brokerName: String = "Quotex",
    val marketId: String = "",
    val marketSymbol: String = "",
    val timeframeCode: String = "M1",
    val direction: String = SignalDirection.WAIT_HOLD.name,
    val accuracyPct: Long = 0L,
    val entryPrice: Double = 0.0,
    val stopLoss: Double = 0.0,
    val takeProfit: Double = 0.0,
    val exitPrice: Double? = null,
    val openedAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    val status: String = TradeStatus.PENDING.name,
    val geminiAligned: Boolean = false,
    val noteBn: String = "",
    val decimals: Long = 5L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun toDomain(): TrackedSignalRecord = TrackedSignalRecord(
        id = id,
        brokerName = brokerName.ifBlank { "Quotex" },
        marketId = marketId.ifBlank { marketSymbol },
        marketSymbol = marketSymbol.ifBlank { "UNKNOWN" },
        timeframeCode = timeframeCode.ifBlank { "M1" },
        direction = enumValues<SignalDirection>().firstOrNull { it.name == direction }
            ?: SignalDirection.WAIT_HOLD,
        accuracyPct = accuracyPct.toInt().coerceIn(0, 100),
        entryPrice = entryPrice.coerceAtLeast(0.0),
        stopLoss = stopLoss.coerceAtLeast(0.0),
        takeProfit = takeProfit.coerceAtLeast(0.0),
        exitPrice = exitPrice?.takeIf { it >= 0.0 },
        openedAtMs = openedAtMs.coerceAtLeast(0L),
        expiresAtMs = expiresAtMs.coerceAtLeast(0L),
        status = enumValues<TradeStatus>().firstOrNull { it.name == status }
            ?: TradeStatus.PENDING,
        geminiAligned = geminiAligned,
        noteBn = noteBn,
        decimals = decimals.toInt().coerceIn(0, 10),
    )
}

/**
 * Per-user cloud backup repository for SignalPulse trade journal records.
 * Always targets the provisioned named database ID (`R.string.firestore_database_id`)
 * and strictly delegates authentication to the UI layer (Google Sign-In via Credential Manager).
 */
class CloudJournalRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id),
        ),
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Cloud backup requires Google Sign-In.")
        }
        return uid
    }

    private fun sanitizeDocId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100)
        return cleaned.ifBlank { "rec_${UUID.randomUUID().toString().replace("-", "")}" }
    }

    private fun buildCreatePayload(uid: String, record: TrackedSignalRecord): Map<String, Any> {
        val raw = mutableMapOf<String, Any?>(
            "userId" to uid,
            "brokerName" to record.brokerName.trim().ifBlank { "Quotex" }.take(60),
            "marketId" to record.marketId.trim().ifBlank { "UNKNOWN" }.take(60),
            "marketSymbol" to record.marketSymbol.trim().ifBlank { "UNKNOWN" }.take(40),
            "timeframeCode" to record.timeframeCode.trim().ifBlank { "M1" }.take(10),
            "direction" to record.direction.name,
            "accuracyPct" to record.accuracyPct.coerceIn(0, 100),
            "entryPrice" to record.entryPrice.coerceAtLeast(0.0),
            "stopLoss" to record.stopLoss.coerceAtLeast(0.0),
            "takeProfit" to record.takeProfit.coerceAtLeast(0.0),
            "exitPrice" to record.exitPrice?.takeIf { it >= 0.0 },
            "openedAtMs" to record.openedAtMs.coerceAtLeast(0L),
            "expiresAtMs" to record.expiresAtMs.coerceAtLeast(0L),
            "status" to record.status.name,
            "geminiAligned" to record.geminiAligned,
            "noteBn" to record.noteBn.take(500),
            "decimals" to record.decimals.coerceIn(0, 10),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }

    fun observeJournal(): Flow<List<TrackedSignalRecord>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/journal"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("journal")
                .orderBy("openedAtMs", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        JournalCloudRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    suspend fun saveNewOrKeepExisting(record: TrackedSignalRecord): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journal"
        return try {
            val uid = requireUserId()
            val docId = sanitizeDocId(record.id)
            val docRef = db.collection("users").document(uid).collection("journal").document(docId)
            docPath = docRef.path
            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any?>(
                    "status" to record.status.name,
                    "exitPrice" to record.exitPrice?.takeIf { it >= 0.0 },
                    "noteBn" to record.noteBn.take(500),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                @Suppress("UNCHECKED_CAST")
                docRef.update(updates as Map<String, Any>).await()
            } else {
                docRef.set(buildCreatePayload(uid, record)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateOutcome(
        recordId: String,
        status: TradeStatus,
        exitPrice: Double?,
        noteBn: String,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journal/$recordId"
        return try {
            val uid = requireUserId()
            val docId = sanitizeDocId(recordId)
            val docRef = db.collection("users").document(uid).collection("journal").document(docId)
            docPath = docRef.path
            val updates = mutableMapOf<String, Any?>(
                "status" to status.name,
                "exitPrice" to exitPrice?.takeIf { it >= 0.0 },
                "noteBn" to noteBn.take(500),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            @Suppress("UNCHECKED_CAST")
            docRef.update(updates as Map<String, Any>).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecord(recordId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journal/$recordId"
        return try {
            val uid = requireUserId()
            val docId = sanitizeDocId(recordId)
            val docRef = db.collection("users").document(uid).collection("journal").document(docId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Uploads local Room records that are not yet backed up in Firestore.
     * Uses individual safe creates (without mutating `createdAt` of existing docs)
     * and returns count of newly uploaded records.
     */
    suspend fun syncLocalToCloud(localRecords: List<TrackedSignalRecord>): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journal"
        return try {
            val uid = requireUserId()
            val col = db.collection("users").document(uid).collection("journal")
            path = col.path
            val existingIds = col.get().await().documents.map { it.id }.toSet()
            var uploaded = 0
            for (rec in localRecords) {
                val docId = sanitizeDocId(rec.id)
                if (docId !in existingIds) {
                    col.document(docId).set(buildCreatePayload(uid, rec)).await()
                    uploaded++
                }
            }
            Result.success(uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
