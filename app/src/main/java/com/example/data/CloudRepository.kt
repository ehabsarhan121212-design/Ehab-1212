package com.example.data

import android.content.Context
import android.os.Build
import com.example.R
import com.example.model.AppLanguage
import com.example.model.CloudSortingRule
import com.example.model.DevicePlatform
import com.example.model.LocalSortingRule
import com.example.model.PlanTier
import com.example.model.UserDevice
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CloudRepository(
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

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user changed" }
        val docRef = db.collection("users").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeDevices(userId: String): Flow<List<UserDevice>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user changed" }
        val path = "users/$uid/devices"
        emitAll(
            db.collection("users").document(uid).collection("devices")
                .orderBy("lastSeenAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRules(userId: String): Flow<List<CloudSortingRule>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Authenticated user changed" }
        val path = "users/$uid/rules"
        emitAll(
            db.collection("users").document(uid).collection("rules")
                .orderBy("priorityOrder", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(CloudSortingRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    val toLog = fsErr ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String?,
        email: String?,
        preferredLanguage: AppLanguage
    ): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val safeName = displayName?.trim()?.take(80)?.ifBlank { "TidyBoxHub User" } ?: "TidyBoxHub User"
            val safeEmail = email?.trim()?.take(160)?.ifBlank { null }

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "planTier" to PlanTier.FREE.name,
                    "preferredLanguage" to preferredLanguage.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) createPayload["email"] = safeEmail
                docRef.set(createPayload).await()
            } else {
                val updatePayload = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) updatePayload["email"] = safeEmail
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updatePreferredLanguage(language: AppLanguage): Result<Unit> {
        var docPath = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "preferredLanguage" to language.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun registerCurrentDevice(appVersion: String = "1.0"): Result<Unit> {
        var docPath = "users/unknown/devices"
        return try {
            val uid = requireUserId()
            val rawModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim().ifBlank { "Android Device" }
            val safeName = rawModel.take(80)
            val safeDeviceId = "android_${rawModel.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(48)}"
            val safeVersion = appVersion.trim().take(32).ifBlank { "1.0" }

            val docRef = db.collection("users").document(uid).collection("devices").document(safeDeviceId)
            docPath = docRef.path
            val snap = docRef.get().await()
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "deviceName" to safeName,
                        "platform" to DevicePlatform.ANDROID.name,
                        "appVersion" to safeVersion,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "deviceName" to safeName,
                        "platform" to DevicePlatform.ANDROID.name,
                        "appVersion" to safeVersion,
                        "lastSeenAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeDevice(deviceId: String): Result<Unit> {
        var docPath = "users/unknown/devices/$deviceId"
        return try {
            val uid = requireUserId()
            require(deviceId.isNotBlank() && deviceId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Invalid deviceId"
            }
            val docRef = db.collection("users").document(uid).collection("devices").document(deviceId)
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

    suspend fun pushRulesToCloud(localRules: List<LocalSortingRule>): Result<Unit> {
        var basePath = "users/unknown/rules"
        return try {
            val uid = requireUserId()
            val rulesCol = db.collection("users").document(uid).collection("rules")
            basePath = rulesCol.path
            val existingDocs = rulesCol.get().await()
            val batch = db.batch()
            existingDocs.documents.forEach { batch.delete(it.reference) }
            localRules.take(500).forEachIndexed { index, rule ->
                val rawVal = rule.rawValue.trim().take(500)
                val target = rule.targetFolder.trim().take(80)
                if (rawVal.isNotEmpty() && target.isNotEmpty()) {
                    val safeRuleId = rule.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(64).ifBlank {
                        rulesCol.document().id
                    }
                    val ref = rulesCol.document(safeRuleId)
                    batch.set(
                        ref,
                        mapOf(
                            "ruleType" to rule.ruleType.name,
                            "rawValue" to rawVal,
                            "targetFolder" to target,
                            "priorityOrder" to index.toLong(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, basePath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudRule(ruleId: String): Result<Unit> {
        var docPath = "users/unknown/rules/$ruleId"
        return try {
            val uid = requireUserId()
            require(ruleId.isNotBlank() && ruleId.matches(Regex("^[a-zA-Z0-9_\\-]+$"))) {
                "Invalid ruleId"
            }
            val docRef = db.collection("users").document(uid).collection("rules").document(ruleId)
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
}
