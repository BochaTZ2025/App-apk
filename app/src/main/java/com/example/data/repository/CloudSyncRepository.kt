package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.model.JournalEntry
import com.example.data.model.JournalStatus
import com.example.data.model.TradeBias
import com.example.data.model.TradeType
import com.example.data.model.TradingSession
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class FirestoreOperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

@Keep
@IgnoreExtraProperties
data class FirestoreJournalDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val pair: String = "XAUUSD",
    val timeframe: String = "M15",
    val bias: String = TradeBias.BULLISH.name,
    val confidence: Long = 80L,
    val entryZone: String = "",
    val stopLoss: String = "",
    val tp1: String = "",
    val tp2: String = "",
    val riskReward: String = "1:2.0",
    val slPips: Double = 25.0,
    val reasoning: List<String> = emptyList(),
    val invalidation: String = "",
    val status: String = JournalStatus.PENDING.name,
    val session: String = TradingSession.LONDON.name,
    val rMultipleResult: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

/**
 * Optional Google Sign-In + Firestore cloud backup repository strictly adhering to
 * Credential Manager (GetSignInWithGoogleOption), named firestore_database_id, and
 * firestore.rules parity.
 */
class CloudSyncRepository(private val appContext: Context) {

    private val auth: FirebaseAuth by lazy { Firebase.auth }
    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(
            appContext.applicationContext.getString(R.string.firestore_database_id)
        )
    }

    fun currentUser(): FirebaseUser? = auth.currentUser

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before syncing to the cloud.")

    suspend fun attemptSilentSignIn(context: Context): Result<FirebaseUser?> {
        auth.currentUser?.let { return Result.success(it) }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(context, request)
            val cred = result.credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authRes = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                authRes.user?.let { ensureUserProfile(it) }
                Result.success(authRes.user)
            } else {
                Result.success(null)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.success(null)
        }
    }

    suspend fun signInWithGoogle(activityContext: Context): Result<FirebaseUser> {
        val clientId = try {
            activityContext.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Google Sign-In client configuration missing.", e))
        }
        val credentialManager = CredentialManager.create(activityContext)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val activity = activityContext as? Activity
                ?: return Result.failure(IllegalStateException("An Activity context is required for Google Sign-In."))
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authRes = auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                val user = authRes.user
                    ?: return Result.failure(IllegalStateException("Firebase authentication returned null user."))
                ensureUserProfile(user)
                Result.success(user)
            } else {
                Result.failure(IllegalStateException("Unexpected Google credential response."))
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w("Auth", "Google Sign-In cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Auth", "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                auth.signOut()
            }
        }
    }

    private suspend fun ensureUserProfile(user: FirebaseUser): Result<Unit> {
        val docPath = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val todayUtc = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.format(Date())
                val payload = mapOf(
                    "userId" to user.uid,
                    "displayName" to (user.displayName?.take(80)?.ifBlank { "FX Trader" } ?: "FX Trader"),
                    "email" to user.email?.take(120),
                    "tier" to "FREE",
                    "dailyAnalysisCount" to 0,
                    "lastAnalysisDate" to todayUtc,
                    "trialActivated" to false,
                    "notificationsEnabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeCloudJournalEntries(): Flow<List<JournalEntry>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/journal_entries"
        emitAll(
            db.collection("users").document(uid).collection("journal_entries")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreJournalDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { doc ->
                        val parsedType = extractTradeTypeFromNotes(doc.notes)
                            ?: TradeType.fromTimeframe(doc.timeframe)
                        JournalEntry(
                            id = doc.id,
                            userId = doc.userId,
                            pair = doc.pair,
                            timeframe = doc.timeframe,
                            bias = doc.bias,
                            confidence = doc.confidence,
                            entryZone = doc.entryZone,
                            stopLoss = doc.stopLoss,
                            tp1 = doc.tp1,
                            tp2 = doc.tp2,
                            riskReward = doc.riskReward,
                            slPips = doc.slPips,
                            reasoning = doc.reasoning,
                            invalidation = doc.invalidation,
                            status = doc.status,
                            session = doc.session,
                            rMultipleResult = doc.rMultipleResult,
                            notes = doc.notes,
                            tradeType = parsedType.name,
                            createdAtMillis = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis(),
                            updatedAtMillis = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, FirestoreOperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncJournalEntriesToCloud(entries: List<JournalEntry>): Result<Int> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/journal_entries"
        return try {
            val uid = requireUserId()
            ensureUserProfile(auth.currentUser!!)
            val colRef = db.collection("users").document(uid).collection("journal_entries")
            val existingIds = colRef.get().await().documents.map { it.id }.toSet()
            var syncedCount = 0

            entries.forEach { entry ->
                val cleanId = entry.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
                if (cleanId.isBlank()) return@forEach
                val docRef = colRef.document(cleanId)
                path = docRef.path

                val typePrefix = "[${entry.tradeTypeEnum.label}] "
                val encodedNotes = if (entry.notes.startsWith("[")) entry.notes else (typePrefix + entry.notes)

                if (!existingIds.contains(cleanId)) {
                    // Create matching firestore.rules exact create contract (status == PENDING first, then partial update if already closed)
                    val createPayload = mapOf(
                        "userId" to uid,
                        "pair" to entry.pair.take(20).ifBlank { "XAUUSD" },
                        "timeframe" to entry.timeframe.take(10).ifBlank { "M15" },
                        "bias" to TradeBias.fromRaw(entry.bias).name,
                        "confidence" to entry.confidence.coerceIn(0L, 100L),
                        "entryZone" to entry.entryZone.take(60).ifBlank { "Market" },
                        "stopLoss" to entry.stopLoss.take(60).ifBlank { "N/A" },
                        "tp1" to entry.tp1.take(60).ifBlank { "N/A" },
                        "tp2" to entry.tp2.take(60).ifBlank { "N/A" },
                        "riskReward" to entry.riskReward.take(24).ifBlank { "1:2.0" },
                        "slPips" to entry.slPips.coerceIn(0.1, 100000.0),
                        "reasoning" to entry.reasoning.take(12).map { it.take(160) },
                        "invalidation" to entry.invalidation.take(300).ifBlank { "Structure break" },
                        "status" to JournalStatus.PENDING.name,
                        "session" to TradingSession.fromRaw(entry.session).name,
                        "rMultipleResult" to entry.rMultipleResult.coerceIn(-20.0, 100.0),
                        "notes" to encodedNotes.take(500),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    docRef.set(createPayload).await()
                    if (entry.statusEnum != JournalStatus.PENDING) {
                        docRef.update(
                            mapOf(
                                "status" to entry.statusEnum.name,
                                "rMultipleResult" to entry.rMultipleResult.coerceIn(-20.0, 100.0),
                                "notes" to encodedNotes.take(500),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                } else {
                    docRef.update(
                        mapOf(
                            "status" to entry.statusEnum.name,
                            "rMultipleResult" to entry.rMultipleResult.coerceIn(-20.0, 100.0),
                            "notes" to encodedNotes.take(500),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                syncedCount++
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, FirestoreOperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun extractTradeTypeFromNotes(notes: String): TradeType? {
        return when {
            notes.startsWith("[Scalp]", ignoreCase = true) -> TradeType.SCALP
            notes.startsWith("[Day Trade]", ignoreCase = true) -> TradeType.DAY_TRADE
            notes.startsWith("[Swing]", ignoreCase = true) -> TradeType.SWING
            else -> null
        }
    }

    private fun handleFirestoreError(
        exception: Throwable,
        operationType: FirestoreOperationType,
        path: String?
    ): String {
        val causes = generateSequence(exception) { it.cause }
        val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
            ?: causes.firstOrNull { it !is CancellationException }
            ?: exception
        val currentUser = auth.currentUser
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
}
