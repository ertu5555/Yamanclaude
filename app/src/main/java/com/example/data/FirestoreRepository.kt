package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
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

class FirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Firestore erişimi için Google ile giriş yapmalısınız.")
        check(uid == expectedUserId) { "Oturum değişti; farklı kullanıcı verisine yazılamaz." }
        return uid
    }

    fun observeMessages(userId: String): Flow<List<ChatMessage>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/messages"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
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
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun addMessage(
        userId: String,
        role: String,
        text: String,
        actionSummary: String? = null
    ): Result<Unit> {
        var docPath = "users/$userId/messages"
        return try {
            val uid = requireUserId(userId)
            val safeRole = if (role == "assistant") "assistant" else "user"
            val trimmedText = text.trim().take(12000)
            require(trimmedText.isNotEmpty()) { "Mesaj metni boş olamaz." }

            val safeSummary = actionSummary?.trim()?.take(1000)?.takeIf { it.isNotEmpty() }

            val docRef = db.collection("users")
                .document(uid)
                .collection("messages")
                .document()
            docPath = docRef.path

            val payload = mapOf<String, Any?>(
                "userId" to uid,
                "role" to safeRole,
                "text" to trimmedText,
                "actionSummary" to safeSummary,
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun clearMessages(userId: String): Result<Unit> {
        val collectionPath = "users/$userId/messages"
        return try {
            val uid = requireUserId(userId)
            val snapshot = db.collection("users")
                .document(uid)
                .collection("messages")
                .get()
                .await()

            val chunks = snapshot.documents.chunked(400)
            for (chunk in chunks) {
                val batch = db.batch()
                chunk.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, collectionPath)
            Result.failure(e)
        }
    }

    fun observeRoutines(userId: String): Flow<List<SmartRoutine>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/routines"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("routines")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SmartRoutine::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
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

    suspend fun addRoutine(
        userId: String,
        title: String,
        prompt: String,
        category: String,
        iconKey: String
    ): Result<Unit> {
        var docPath = "users/$userId/routines"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().take(80)
            val safePrompt = prompt.trim().take(500)
            val safeCategory = if (category in ALLOWED_CATEGORIES) category else "assistant"
            val safeIcon = if (iconKey in ALLOWED_ICONS) iconKey else "spark"
            require(safeTitle.isNotEmpty()) { "Rutin başlığı boş olamaz." }
            require(safePrompt.isNotEmpty()) { "Rutin komutu boş olamaz." }

            val docRef = db.collection("users")
                .document(uid)
                .collection("routines")
                .document()
            docPath = docRef.path

            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "prompt" to safePrompt,
                "category" to safeCategory,
                "iconKey" to safeIcon,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateRoutine(
        userId: String,
        routineId: String,
        title: String,
        prompt: String,
        category: String,
        iconKey: String
    ): Result<Unit> {
        var docPath = "users/$userId/routines/$routineId"
        return try {
            val uid = requireUserId(userId)
            require(routineId.isNotBlank()) { "Rutin kimliği geçersiz." }
            val safeTitle = title.trim().take(80)
            val safePrompt = prompt.trim().take(500)
            val safeCategory = if (category in ALLOWED_CATEGORIES) category else "assistant"
            val safeIcon = if (iconKey in ALLOWED_ICONS) iconKey else "spark"
            require(safeTitle.isNotEmpty()) { "Rutin başlığı boş olamaz." }
            require(safePrompt.isNotEmpty()) { "Rutin komutu boş olamaz." }

            val docRef = db.collection("users")
                .document(uid)
                .collection("routines")
                .document(routineId)
            docPath = docRef.path

            docRef.update(
                mapOf(
                    "title" to safeTitle,
                    "prompt" to safePrompt,
                    "category" to safeCategory,
                    "iconKey" to safeIcon,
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

    suspend fun deleteRoutine(userId: String, routineId: String): Result<Unit> {
        var docPath = "users/$userId/routines/$routineId"
        return try {
            val uid = requireUserId(userId)
            require(routineId.isNotBlank()) { "Rutin kimliği geçersiz." }
            val docRef = db.collection("users")
                .document(uid)
                .collection("routines")
                .document(routineId)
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

    suspend fun seedStarterRoutinesIfEmpty(userId: String): Result<Unit> {
        val collectionPath = "users/$userId/routines"
        return try {
            val uid = requireUserId(userId)
            val existingSnap = db.collection("users")
                .document(uid)
                .collection("routines")
                .limit(1)
                .get()
                .await()
            if (!existingSnap.isEmpty) return Result.success(Unit)

            val starters = listOf(
                Triple("Salon Işıklarını Aç", "Salon ışıklarını %80 parlaklıkta aç", "lighting" to "light"),
                Triple("Sıcaklığı 22°C Yap", "Evin sıcaklığını 22 derece olarak ayarla", "climate" to "thermostat"),
                Triple("Tüm Işıkları Kapat", "Evdeki tüm ışıkları kapat", "lighting" to "night"),
                Triple("Akşam Rahat Modu", "Salon ışıklarını %35 kısık sıcak moda al ve sıcaklığı 23 derece yap", "scene" to "home")
            )

            val batch = db.batch()
            val col = db.collection("users").document(uid).collection("routines")
            for ((title, prompt, meta) in starters) {
                val ref = col.document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "prompt" to prompt,
                        "category" to meta.first,
                        "iconKey" to meta.second,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, collectionPath)
            Result.failure(e)
        }
    }

    companion object {
        val ALLOWED_CATEGORIES = setOf("lighting", "climate", "scene", "assistant")
        val ALLOWED_ICONS = setOf("light", "thermostat", "night", "home", "bolt", "spark")
    }
}
