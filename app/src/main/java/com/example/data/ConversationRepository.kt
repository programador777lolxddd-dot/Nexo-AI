package com.example.data

import android.content.Context
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.example.model.AiAssistantMode
import com.example.model.AllowedUser
import com.example.model.ChatMessage
import com.example.model.Conversation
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

private const val ADMIN_EMAIL = "programador777lolxddd@gmail.com"
private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

class ConversationRepository(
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
            ?: throw IllegalStateException("El usuario debe iniciar sesión con Google para acceder a la nube.")
    }

    fun isAdminEmail(email: String?): Boolean =
        email?.trim()?.lowercase() == ADMIN_EMAIL

    suspend fun checkUserAccess(email: String?): Result<Boolean> {
        val normalized = email?.trim()?.lowercase().orEmpty()
        if (normalized.isBlank()) return Result.success(false)
        if (isAdminEmail(normalized)) return Result.success(true)
        val path = "allowed_users/$normalized"
        return try {
            val snap = db.collection("allowed_users").document(normalized).get().await()
            Result.success(snap.exists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeAllowedUsers(): Flow<List<AllowedUser>> = flow {
        val path = "allowed_users"
        emitAll(
            db.collection("allowed_users")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        AllowedUser::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser != null) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun grantAccess(rawEmail: String, rawNote: String): Result<Unit> {
        val email = rawEmail.trim().lowercase()
        val note = rawNote.trim().take(100)
        val docPath = "allowed_users/$email"
        return try {
            val uid = requireUserId()
            require(email.length in 5..254 && EMAIL_REGEX.matches(email)) {
                "Ingresa un correo electrónico válido."
            }
            db.collection("allowed_users")
                .document(email)
                .set(
                    mapOf(
                        "email" to email,
                        "addedBy" to uid,
                        "note" to note,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun revokeAccess(rawEmail: String): Result<Unit> {
        val email = rawEmail.trim().lowercase()
        val docPath = "allowed_users/$email"
        return try {
            requireUserId()
            require(email.isNotBlank()) { "Correo inválido." }
            db.collection("allowed_users")
                .document(email)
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

    fun observeConversations(userId: String): Flow<List<Conversation>> = flow {
        val path = "users/$userId/conversations"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("conversations")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Conversation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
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

    fun observeMessages(userId: String, conversationId: String): Flow<List<ChatMessage>> = flow {
        val path = "users/$userId/conversations/$conversationId/messages"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("conversations")
                .document(conversationId)
                .collection("messages")
                .orderBy("orderIndex", Query.Direction.ASCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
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

    suspend fun appendUserMessage(
        userId: String,
        existingConversationId: String?,
        promptText: String,
        mode: AiAssistantMode,
        hasAttachment: Boolean,
        deepThinking: Boolean,
        nextOrderIndex: Long,
        fallbackTitle: String
    ): Result<String> {
        var docPath = "users/$userId/conversations"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió; operación cancelada." }
            val safeText = promptText.trim().take(32_000).ifBlank { fallbackTitle }
            val safePreview = safeText.replace('\n', ' ').take(300)
            val safeTitle = safeText.replace('\n', ' ').take(60).ifBlank { fallbackTitle }.take(120)

            val conversationsCol = db.collection("users").document(uid).collection("conversations")
            val convRef = if (existingConversationId.isNullOrBlank()) {
                conversationsCol.document()
            } else {
                conversationsCol.document(existingConversationId)
            }
            val msgRef = convRef.collection("messages").document()
            docPath = msgRef.path

            val batch = db.batch()
            if (existingConversationId.isNullOrBlank()) {
                val convPayload = mapOf(
                    "userId" to uid,
                    "title" to safeTitle,
                    "modeId" to mode.id,
                    "lastMessagePreview" to safePreview,
                    "messageCount" to (nextOrderIndex + 1L),
                    "pinned" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.set(convRef, convPayload)
            } else {
                val convUpdate = mapOf(
                    "modeId" to mode.id,
                    "lastMessagePreview" to safePreview,
                    "messageCount" to (nextOrderIndex + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                batch.update(convRef, convUpdate)
            }

            val msgPayload = mapOf(
                "userId" to uid,
                "role" to ChatMessage.ROLE_USER,
                "text" to safeText,
                "modeId" to mode.id,
                "hasAttachment" to hasAttachment,
                "modelUsed" to "",
                "deepThinking" to deepThinking,
                "orderIndex" to nextOrderIndex,
                "createdAt" to FieldValue.serverTimestamp()
            )
            batch.set(msgRef, msgPayload)
            batch.commit().await()

            Result.success(convRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun appendModelMessage(
        userId: String,
        conversationId: String,
        replyText: String,
        mode: AiAssistantMode,
        modelUsed: String,
        deepThinking: Boolean,
        orderIndex: Long
    ): Result<Unit> {
        var docPath = "users/$userId/conversations/$conversationId/messages"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió; operación cancelada." }
            require(conversationId.isNotBlank()) { "Conversation ID inválido." }
            val safeText = replyText.trim().take(32_000)
            require(safeText.isNotEmpty()) { "La respuesta del modelo está vacía." }
            val safePreview = safeText.replace('\n', ' ').take(300)
            val safeModel = modelUsed.take(64)

            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
            val msgRef = convRef.collection("messages").document()
            docPath = msgRef.path

            val batch = db.batch()
            batch.set(
                msgRef,
                mapOf(
                    "userId" to uid,
                    "role" to ChatMessage.ROLE_MODEL,
                    "text" to safeText,
                    "modeId" to mode.id,
                    "hasAttachment" to false,
                    "modelUsed" to safeModel,
                    "deepThinking" to deepThinking,
                    "orderIndex" to orderIndex,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                convRef,
                mapOf(
                    "lastMessagePreview" to safePreview,
                    "messageCount" to (orderIndex + 1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun renameConversation(
        userId: String,
        conversationId: String,
        newTitle: String
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió; operación cancelada." }
            require(conversationId.isNotBlank()) { "Conversation ID inválido." }
            val safeTitle = newTitle.trim().take(120)
            require(safeTitle.isNotEmpty()) { "El título no puede estar vacío." }
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "title" to safeTitle,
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

    suspend fun togglePinConversation(
        userId: String,
        conversationId: String,
        pinned: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió; operación cancelada." }
            require(conversationId.isNotBlank()) { "Conversation ID inválido." }
            db.collection("users").document(uid)
                .collection("conversations").document(conversationId)
                .update(
                    mapOf(
                        "pinned" to pinned,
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

    suspend fun deleteConversation(
        userId: String,
        conversationId: String
    ): Result<Unit> {
        val docPath = "users/$userId/conversations/$conversationId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió; operación cancelada." }
            require(conversationId.isNotBlank()) { "Conversation ID inválido." }
            val convRef = db.collection("users").document(uid)
                .collection("conversations").document(conversationId)

            val messagesSnap = convRef.collection("messages").get().await()
            val docs = messagesSnap.documents
            docs.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            convRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
