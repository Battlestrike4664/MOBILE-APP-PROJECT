package com.apexapps.safepath

import android.content.Context
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.AuthResult
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import java.util.UUID
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

data class SpotReport(
    val id: String,
    val category: String,
    val description: String,
    val area: String,
    val createdAtMillis: Long,
    val confirmCount: Long
)

data class SpotFeed(val reports: List<SpotReport>, val cached: Boolean = false)

object SpotFields {
    val categories = listOf("Poor lighting", "Isolated path", "Harassment or following", "Other")
    val areas = listOf("Library walkway", "Road to college", "Bus stop", "Faculty walkway", "Other campus area")

    const val minimumDescription = 10
    const val maximumDescription = 300
}

class SpotReportRepository(context: Context) {
    val isDemo: Boolean = FirebaseApp.getApps(context.applicationContext).isEmpty()
    private val firestore = if (isDemo) null else FirebaseFirestore.getInstance()

    fun feed(): Flow<SpotFeed> {
        val db = firestore ?: return DemoSpots.feed
        return flow {
            signedInUid()
            emitAll(callbackFlow {
                val subscription = db.collection("spots")
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(100)
                    .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                        if (error != null) {
                            close(error)
                        } else if (snapshot != null) {
                            val reports = snapshot.documents.mapNotNull { it.toSpot() }
                            trySend(SpotFeed(reports, cached = snapshot.metadata.isFromCache))
                        }
                    }
                awaitClose { subscription.remove() }
            })
        }
    }

    suspend fun create(category: String, description: String, area: String): String {
        require(category in SpotFields.categories) { "Choose a category." }
        require(area in SpotFields.areas) { "Choose a campus area." }
        val cleanDescription = validatedDescription(description)
        val db = firestore ?: return DemoSpots.create(category, cleanDescription, area)
        val uid = signedInUid()
        val report = db.collection("spots").document()
        val owner = db.collection("spotOwners").document(report.id)

        db.runTransaction { transaction ->
            transaction.set(
                report,
                mapOf(
                    "category" to category,
                    "description" to cleanDescription,
                    "area" to area,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "confirmCount" to 0L
                )
            )
            transaction.set(owner, mapOf("uid" to uid))
            report.id
        }.await()

        return report.id
    }

    suspend fun confirm(id: String): Boolean = confirmationMutex.withLock {
        val db = firestore ?: return@withLock DemoSpots.confirm(id)
        val uid = signedInUid()
        val report = db.collection("spots").document(id)
        val confirmation = report.collection("confirmations").document(uid)
        db.runTransaction { transaction ->
            val snapshot = transaction.get(report)
            check(snapshot.exists()) { "This report is no longer available." }
            if (transaction.get(confirmation).exists()) {
                false
            } else {
                val count = checkNotNull(snapshot.getLong("confirmCount"))
                transaction.set(confirmation, mapOf("createdAt" to FieldValue.serverTimestamp()))
                transaction.update(report, "confirmCount", count + 1L)
                true
            }
        }.await()
    }

    suspend fun mine(): List<SpotReport> {
        val db = firestore ?: return DemoSpots.mine()
        val uid = signedInUid()
        val ownerRecords = db.collection("spotOwners").whereEqualTo("uid", uid).get().await()
        return ownerRecords.documents.mapNotNull { record ->
            db.collection("spots").document(record.id).get().await().toSpot()
        }.sortedByDescending { it.createdAtMillis }
    }

    suspend fun edit(id: String, description: String) {
        val cleanDescription = validatedDescription(description)
        val db = firestore ?: return DemoSpots.edit(id, cleanDescription)
        signedInUid()
        val report = db.collection("spots").document(id)
        db.runTransaction { transaction ->
            check(transaction.get(report).exists()) { "This report is no longer available." }
            transaction.update(report, "description", cleanDescription)
            Unit
        }.await()
    }

    suspend fun delete(id: String) {
        val db = firestore ?: return DemoSpots.delete(id)
        signedInUid()
        val report = db.collection("spots").document(id)
        db.runTransaction { transaction ->
            check(transaction.get(report).exists()) { "This report is no longer available." }
            transaction.delete(report)
            Unit
        }.await()
    }

    private suspend fun signedInUid(): String {
        val auth = FirebaseAuth.getInstance()
        val request = authMutex.withLock {
            auth.currentUser?.let { return it.uid }
            pendingSignIn?.takeUnless { it.isComplete }
                ?: auth.signInAnonymously().also { pendingSignIn = it }
        }
        val user = request.await().user
        return checkNotNull(user) { "Could not sign in anonymously." }.uid
    }

    private fun DocumentSnapshot.toSpot(): SpotReport? {
        val category = getString("category") ?: return null
        val description = getString("description") ?: return null
        val area = getString("area") ?: return null
        val createdAt = getTimestamp("createdAt") ?: return null
        val count = getLong("confirmCount") ?: return null
        return SpotReport(id, category, description, area, createdAt.toDate().time, count)
    }

    private companion object {
        val authMutex = Mutex()
        // Keep overlapping requests for this installation from racing on the same confirmation.
        val confirmationMutex = Mutex()
        var pendingSignIn: Task<AuthResult>? = null
    }
}

private fun validatedDescription(description: String): String {
    val trimmed = description.trim()
    require(trimmed.length in SpotFields.minimumDescription..SpotFields.maximumDescription) {
        "Enter a description of 10 to 300 characters."
    }
    return trimmed
}

internal fun reportError(error: Exception): String = when (error) {
    is FirebaseNetworkException -> "Connect to the internet and try again."
    is FirebaseFirestoreException -> when (error.code) {
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED -> "Could not reach Firestore. Check your connection and try again."
        FirebaseFirestoreException.Code.PERMISSION_DENIED -> "This action was denied. Check your account and Firestore rules."
        FirebaseFirestoreException.Code.NOT_FOUND -> "This report is no longer available."
        else -> "The report action failed. Try again."
    }
    is IllegalArgumentException -> error.message ?: "Check the report details."
    is IllegalStateException -> error.message ?: "The report is unavailable."
    else -> "The report action failed. Try again."
}

private object DemoSpots {
    private val now = System.currentTimeMillis()
    private const val hour = 3_600_000L
    private val state = MutableStateFlow(
        SpotFeed(
            listOf(
                SpotReport(
                    "demo-lighting", "Poor lighting", "Two lamps on the walkway near the library are out.",
                    "Library walkway", now - 2 * hour, 7L
                ),
                SpotReport(
                    "demo-isolated", "Isolated path", "The path is quiet with few people after evening classes.",
                    "Road to college", now - 24 * hour, 4L
                ),
                SpotReport(
                    "demo-bus-stop", "Harassment or following", "Example report of a student being followed near the bus stop.",
                    "Bus stop", now - 72 * hour, 2L
                )
            )
        )
    )
    private val owned = mutableSetOf("demo-lighting")
    private val confirmed = mutableSetOf<String>()
    private val mutex = Mutex()
    val feed: Flow<SpotFeed> = state

    suspend fun create(category: String, description: String, area: String): String = mutex.withLock {
        val id = UUID.randomUUID().toString()
        val report = SpotReport(id, category, description, area, System.currentTimeMillis(), 0L)
        owned.add(id)
        state.value = SpotFeed(listOf(report) + state.value.reports)
        id
    }

    suspend fun confirm(id: String): Boolean = mutex.withLock {
        check(state.value.reports.any { it.id == id }) { "This report is no longer available." }
        if (!confirmed.add(id)) return@withLock false
        state.value = SpotFeed(state.value.reports.map { report ->
            if (report.id == id) report.copy(confirmCount = report.confirmCount + 1L) else report
        })
        true
    }

    suspend fun mine(): List<SpotReport> = mutex.withLock {
        state.value.reports.filter { it.id in owned }
    }

    suspend fun edit(id: String, description: String): Unit = mutex.withLock {
        check(id in owned) { "You can only edit your own reports." }
        state.value = SpotFeed(state.value.reports.map { report ->
            if (report.id == id) report.copy(description = description) else report
        })
    }

    suspend fun delete(id: String): Unit = mutex.withLock {
        check(owned.remove(id)) { "You can only delete your own reports." }
        confirmed.remove(id)
        state.value = SpotFeed(state.value.reports.filterNot { it.id == id })
    }
}
