package com.example.data.firebase

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.SavedPromptItem
import com.example.model.TargetAiPlatform
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class PromptDocument(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val targetPlatformId: String = TargetAiPlatform.CHATGPT.id,
    val goalSummary: String = "",
    val craftedPrompt: String = "",
    val artisanNotes: List<String> = emptyList(),
    val techniquesUsed: List<String> = emptyList(),
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): SavedPromptItem {
        val createdMs = createdAt?.toDate()?.time ?: System.currentTimeMillis()
        val updatedMs = (updatedAt ?: createdAt)?.toDate()?.time ?: createdMs
        return SavedPromptItem(
            id = id,
            title = title,
            targetPlatform = TargetAiPlatform.fromId(targetPlatformId),
            goalSummary = goalSummary,
            craftedPrompt = craftedPrompt,
            artisanNotes = artisanNotes,
            techniquesUsed = techniquesUsed,
            isFavorite = favorite,
            createdAt = createdMs,
            updatedAt = updatedMs
        )
    }
}

class FirestoreVaultRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Cloud Vault.")
    }

    fun observePrompts(userId: String): Flow<List<SavedPromptItem>> = flow {
        require(userId.isNotBlank()) { "Authenticated userId is required." }
        val path = "users/$userId/prompts"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("prompts")
                .snapshots()
                .map { querySnapshot ->
                    querySnapshot
                        .toObjects(
                            PromptDocument::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        .map { it.toDomain() }
                        .sortedWith(
                            compareByDescending<SavedPromptItem> { it.isFavorite }
                                .thenByDescending { it.updatedAt }
                        )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePrompt(userId: String, item: SavedPromptItem): Result<String> {
        val promptsCollection = db.collection("users").document(userId).collection("prompts")
        var docPath = "users/$userId/prompts"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user write." }

            val sanitizedTitle = item.title.trim().take(140).ifBlank { "Crafted Master Prompt" }
            val sanitizedGoal = item.goalSummary.trim().take(1000).ifBlank { sanitizedTitle }
            val sanitizedPrompt = item.craftedPrompt.trim().take(12000)
            require(sanitizedPrompt.isNotBlank()) { "Crafted prompt cannot be empty." }

            val sanitizedNotes = item.artisanNotes
                .map { it.trim().take(500) }
                .filter { it.isNotEmpty() }
                .take(10)
            val sanitizedTechniques = item.techniquesUsed
                .map { it.trim().take(100) }
                .filter { it.isNotEmpty() }
                .take(15)

            if (item.id.isBlank()) {
                val docRef = promptsCollection.document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "title" to sanitizedTitle,
                    "targetPlatformId" to item.targetPlatform.id,
                    "goalSummary" to sanitizedGoal,
                    "craftedPrompt" to sanitizedPrompt,
                    "artisanNotes" to sanitizedNotes,
                    "techniquesUsed" to sanitizedTechniques,
                    "favorite" to item.isFavorite,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                Result.success(docRef.id)
            } else {
                val docRef = promptsCollection.document(item.id)
                docPath = docRef.path
                val updatePayload = mapOf(
                    "title" to sanitizedTitle,
                    "targetPlatformId" to item.targetPlatform.id,
                    "goalSummary" to sanitizedGoal,
                    "craftedPrompt" to sanitizedPrompt,
                    "artisanNotes" to sanitizedNotes,
                    "techniquesUsed" to sanitizedTechniques,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.update(updatePayload).await()
                Result.success(item.id)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val op = if (item.id.isBlank()) OperationType.CREATE else OperationType.UPDATE
            handleFirestoreError(e, op, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(
        userId: String,
        promptId: String,
        currentlyFavorite: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user update." }
            require(promptId.isNotBlank()) { "Prompt ID cannot be blank." }

            db.collection("users")
                .document(uid)
                .collection("prompts")
                .document(promptId)
                .update(
                    mapOf(
                        "favorite" to !currentlyFavorite,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deletePrompt(userId: String, promptId: String): Result<Unit> {
        val docPath = "users/$userId/prompts/$promptId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user mismatch; refusing cross-user delete." }
            require(promptId.isNotBlank()) { "Prompt ID cannot be blank." }

            db.collection("users")
                .document(uid)
                .collection("prompts")
                .document(promptId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
