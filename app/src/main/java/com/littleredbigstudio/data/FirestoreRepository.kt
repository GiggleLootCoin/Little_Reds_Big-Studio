package com.littleredbigstudio.data

import android.content.Context
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import com.littleredbigstudio.R
import com.littleredbigstudio.model.CreatorProfile
import com.littleredbigstudio.model.CreatorProfileDoc
import com.littleredbigstudio.model.StationItem
import com.littleredbigstudio.model.StationItemDoc
import com.littleredbigstudio.model.StudioProject
import com.littleredbigstudio.model.StudioProjectDoc
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Firestore repository bound explicitly to the provisioned named database ID.
 * All paths are strictly owner-scoped under /users/{uid}/... matching firestore.rules.
 */
class FirestoreRepository(context: Context) {
    private val databaseId: String = context.applicationContext.getString(R.string.firestore_database_id)
    private val db: FirebaseFirestore? = runCatching { FirebaseFirestore.getInstance(databaseId) }.getOrNull()
    private val auth: FirebaseAuth? = runCatching { FirebaseAuth.getInstance() }.getOrNull()

    private fun requireUserId(): String =
        auth?.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Please sign in with Google to use cloud sync.")

    private fun requireDatabase(): FirebaseFirestore =
        db ?: throw IllegalStateException("Cloud sync is not configured for this app build.")

    fun currentUid(): String? = auth?.currentUser?.uid?.takeIf { it.isNotBlank() }

    fun observeProfile(uid: String): Flow<CreatorProfileDoc?> {
        require(uid.isNotBlank()) { "Cannot observe profile with blank UID." }
        val database = db ?: return emptyFlow()
        return database.collection("users")
            .document(uid)
            .collection("profile")
            .document("main")
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        CreatorProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                } else {
                    null
                }
            }
    }

    fun observeProjects(uid: String): Flow<List<StudioProjectDoc>> {
        require(uid.isNotBlank()) { "Cannot observe projects with blank UID." }
        val database = db ?: return emptyFlow()
        return database.collection("users")
            .document(uid)
            .collection("projects")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        StudioProjectDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
            }
    }

    fun observeStationItems(uid: String): Flow<List<StationItemDoc>> {
        require(uid.isNotBlank()) { "Cannot observe station items with blank UID." }
        val database = db ?: return emptyFlow()
        return database.collection("users")
            .document(uid)
            .collection("stationItems")
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(
                        StationItemDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
            }
    }

    suspend fun saveProfile(profile: CreatorProfile): Result<Unit> {
        var path: String? = null
        return try {
            val uid = requireUserId()
            val database = requireDatabase()
            path = "users/$uid/profile/main"
            val docRef = database.collection("users").document(uid).collection("profile").document("main")
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(CreatorProfileDoc.toUpdateMap(profile)).await()
            } else {
                docRef.set(CreatorProfileDoc.toCreateMap(uid, profile)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun saveProject(project: StudioProject): Result<Unit> {
        var path: String? = null
        return try {
            val uid = requireUserId()
            val database = requireDatabase()
            val safeId = StudioProjectDoc.sanitizeId(project.id)
            path = "users/$uid/projects/$safeId"
            val docRef = database.collection("users").document(uid).collection("projects").document(safeId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(StudioProjectDoc.toUpdateMap(project)).await()
            } else {
                docRef.set(StudioProjectDoc.toCreateMap(uid, project)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var path: String? = null
        return try {
            val uid = requireUserId()
            val database = requireDatabase()
            val safeId = StudioProjectDoc.sanitizeId(projectId)
            path = "users/$uid/projects/$safeId"
            database.collection("users").document(uid).collection("projects").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun saveStationItem(item: StationItem): Result<Unit> {
        if (!StationItemDoc.isValidAssetUrl(item.assetUrl)) {
            return Result.failure(
                IllegalArgumentException("Asset URL must start with https://, http://, or content://."),
            )
        }
        var path: String? = null
        return try {
            val uid = requireUserId()
            val database = requireDatabase()
            val safeId = StationItemDoc.sanitizeId(item.id)
            path = "users/$uid/stationItems/$safeId"
            val docRef = database.collection("users").document(uid).collection("stationItems").document(safeId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(StationItemDoc.toUpdateMap(item)).await()
            } else {
                docRef.set(StationItemDoc.toCreateMap(uid, item)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStationItem(itemId: String): Result<Unit> {
        var path: String? = null
        return try {
            val uid = requireUserId()
            val database = requireDatabase()
            val safeId = StationItemDoc.sanitizeId(itemId)
            path = "users/$uid/stationItems/$safeId"
            database.collection("users").document(uid).collection("stationItems").document(safeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
