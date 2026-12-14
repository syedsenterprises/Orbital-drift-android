package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class OrbitalRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun sanitizeCallsign(raw: String?): String {
        val cleaned = raw.orEmpty().trim().replace(Regex("\\s+"), " ")
        return when {
            cleaned.isEmpty() -> "NovaPilot"
            cleaned.length > 24 -> cleaned.take(24).trim().ifEmpty { "NovaPilot" }
            else -> cleaned
        }
    }

    fun observeProfile(userId: String): Flow<PilotProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PilotProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeRecentRuns(userId: String): Flow<List<RunRecord>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
        val path = "users/$uid/runs"
        emitAll(
            db.collection("users").document(uid).collection("runs")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        RunRecord::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(25)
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
                }
        )
    }

    fun observeLeaderboard(): Flow<List<LeaderboardEntry>> = flow {
        val uid = requireUserId()
        val path = "leaderboard"
        emitAll(
            db.collection("leaderboard")
                .whereEqualTo("visibility", "public")
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeaderboardEntry::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<LeaderboardEntry> { it.bestScore }
                            .thenByDescending { it.bestSector }
                            .thenByDescending { it.bestCombo }
                    ).take(30)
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
                }
        )
    }

    suspend fun ensureProfileExists(userId: String, defaultCallsign: String?): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "callsign" to sanitizeCallsign(defaultCallsign),
                    "bestScore" to 0L,
                    "bestSector" to 1L,
                    "bestCombo" to 0L,
                    "stardust" to 50L,
                    "totalRuns" to 0L,
                    "equippedSkinId" to "nova_dart",
                    "unlockedSkinIds" to listOf("nova_dart"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordRun(
        userId: String,
        currentProfile: PilotProfile?,
        score: Long,
        sector: Long,
        maxCombo: Long,
        stardustEarned: Long,
        skinId: String,
        durationSec: Long
    ): Result<Unit> {
        var activePath = "users/$userId/runs"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }

            val safeScore = score.coerceIn(0L, 10_000_000L)
            val safeSector = sector.coerceIn(1L, 999L)
            val safeCombo = maxCombo.coerceIn(0L, 9999L)
            val safeStardustEarned = stardustEarned.coerceIn(0L, 500_000L)
            val safeDuration = durationSec.coerceIn(0L, 86_400L)
            val safeSkinId = if (skinId in ShipCatalog.allowedIds) skinId else "nova_dart"

            // 1. Ensure user profile exists before partial update
            val userDocRef = db.collection("users").document(uid)
            val profileSnapshot = if (currentProfile != null) null else userDocRef.get().await()
            val resolvedProfile = currentProfile ?: profileSnapshot?.takeIf { it.exists() }
                ?.toObject(PilotProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val callsign = sanitizeCallsign(resolvedProfile?.callsign ?: auth.currentUser?.displayName)
            val newBestScore = maxOf(resolvedProfile?.bestScore ?: 0L, safeScore).coerceAtMost(10_000_000L)
            val newBestSector = maxOf(resolvedProfile?.bestSector ?: 1L, safeSector).coerceAtMost(999L)
            val newBestCombo = maxOf(resolvedProfile?.bestCombo ?: 0L, safeCombo).coerceAtMost(9999L)
            val newStardust = ((resolvedProfile?.stardust ?: 50L) + safeStardustEarned).coerceAtMost(10_000_000L)
            val newTotalRuns = ((resolvedProfile?.totalRuns ?: 0L) + 1L).coerceAtMost(1_000_000L)

            // 2. Write immutable RunRecord
            val runRef = userDocRef.collection("runs").document()
            activePath = runRef.path
            runRef.set(
                mapOf(
                    "userId" to uid,
                    "score" to safeScore,
                    "sector" to safeSector,
                    "maxCombo" to safeCombo,
                    "stardustEarned" to safeStardustEarned,
                    "skinId" to safeSkinId,
                    "durationSec" to safeDuration,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Create or partially update PilotProfile
            activePath = userDocRef.path
            if (resolvedProfile == null) {
                userDocRef.set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to callsign,
                        "bestScore" to newBestScore,
                        "bestSector" to newBestSector,
                        "bestCombo" to newBestCombo,
                        "stardust" to newStardust,
                        "totalRuns" to newTotalRuns,
                        "equippedSkinId" to "nova_dart",
                        "unlockedSkinIds" to listOf("nova_dart"),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                userDocRef.update(
                    mapOf(
                        "callsign" to callsign,
                        "bestScore" to newBestScore,
                        "bestSector" to newBestSector,
                        "bestCombo" to newBestCombo,
                        "stardust" to newStardust,
                        "totalRuns" to newTotalRuns,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // 4. Sync Global Leaderboard entry for this pilot
            val lbRef = db.collection("leaderboard").document(uid)
            activePath = lbRef.path
            val existingLb = lbRef.get().await()
            if (!existingLb.exists()) {
                lbRef.set(
                    mapOf(
                        "userId" to uid,
                        "callsign" to callsign,
                        "bestScore" to newBestScore,
                        "bestSector" to newBestSector,
                        "bestCombo" to newBestCombo,
                        "skinId" to (resolvedProfile?.equippedSkinId ?: safeSkinId),
                        "visibility" to "public",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                lbRef.update(
                    mapOf(
                        "callsign" to callsign,
                        "bestScore" to newBestScore,
                        "bestSector" to newBestSector,
                        "bestCombo" to newBestCombo,
                        "skinId" to (resolvedProfile?.equippedSkinId ?: safeSkinId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, activePath)
            Result.failure(e)
        }
    }

    suspend fun unlockOrEquipSkin(
        userId: String,
        currentProfile: PilotProfile,
        skin: ShipSkin
    ): Result<Unit> {
        var activePath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(skin.id in ShipCatalog.allowedIds) { "Unknown skin ID: ${skin.id}" }

            val alreadyUnlocked = skin.id in currentProfile.unlockedSkinIds
            val updatedUnlocked = if (alreadyUnlocked) {
                currentProfile.unlockedSkinIds
            } else {
                require(currentProfile.stardust >= skin.cost) { "Not enough stardust to unlock ${skin.name}" }
                (currentProfile.unlockedSkinIds + skin.id).distinct().take(10)
            }
            val updatedStardust = if (alreadyUnlocked) {
                currentProfile.stardust
            } else {
                (currentProfile.stardust - skin.cost).coerceAtLeast(0L)
            }

            val userDocRef = db.collection("users").document(uid)
            activePath = userDocRef.path
            userDocRef.update(
                mapOf(
                    "stardust" to updatedStardust,
                    "equippedSkinId" to skin.id,
                    "unlockedSkinIds" to updatedUnlocked,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val lbRef = db.collection("leaderboard").document(uid)
            activePath = lbRef.path
            val lbSnap = lbRef.get().await()
            if (lbSnap.exists()) {
                lbRef.update(
                    mapOf(
                        "skinId" to skin.id,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, activePath)
            Result.failure(e)
        }
    }

    suspend fun updateCallsign(userId: String, rawCallsign: String): Result<Unit> {
        var activePath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val trimmed = rawCallsign.trim()
            require(trimmed.length in 1..24) { "Callsign must be between 1 and 24 characters." }

            val userDocRef = db.collection("users").document(uid)
            activePath = userDocRef.path
            userDocRef.update(
                mapOf(
                    "callsign" to trimmed,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val lbRef = db.collection("leaderboard").document(uid)
            activePath = lbRef.path
            val lbSnap = lbRef.get().await()
            if (lbSnap.exists()) {
                lbRef.update(
                    mapOf(
                        "callsign" to trimmed,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, activePath)
            Result.failure(e)
        }
    }
}
