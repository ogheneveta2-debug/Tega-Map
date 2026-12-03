package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.local.SavedRouteEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class CloudSavedRouteDto(
    val docId: String = "",
    val ownerUid: String = "",
    val name: String = "",
    val originLabel: String = "",
    val destinationLabel: String = "",
    val originLat: Double = 0.0,
    val originLng: Double = 0.0,
    val destLat: Double = 0.0,
    val destLng: Double = 0.0,
    val travelModeName: String = "DRIVING",
    val distanceMeters: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val geometryJson: String = "[]",
    val pinnedQuickAccess: Boolean = false,
    val usageCount: Int = 0,
    val lastUsedAtMs: Long = 0L
)

class SavedRoutesCloudRepository(context: Context) {

    private val appContext = context.applicationContext
    private val db: FirebaseFirestore =
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    private val auth = Firebase.auth

    fun currentSignedInUid(): String? = auth.currentUser?.uid

    fun observeCloudSavedRoutes(uid: String): Flow<List<CloudSavedRouteDto>> = callbackFlow {
        val reg = db.collection("users").document(uid)
            .collection("savedRoutes")
            .addSnapshotListener { snap, err ->
                if (err != null) {
                    return@addSnapshotListener
                }
                val list = snap?.documents?.mapNotNull { doc ->
                    runCatching {
                        CloudSavedRouteDto(
                            docId = doc.id,
                            ownerUid = doc.getString("ownerUid") ?: uid,
                            name = doc.getString("name") ?: return@runCatching null,
                            originLabel = doc.getString("originLabel") ?: "",
                            destinationLabel = doc.getString("destinationLabel") ?: "",
                            originLat = doc.getDouble("originLat") ?: 0.0,
                            originLng = doc.getDouble("originLng") ?: 0.0,
                            destLat = doc.getDouble("destLat") ?: 0.0,
                            destLng = doc.getDouble("destLng") ?: 0.0,
                            travelModeName = doc.getString("travelModeName") ?: "DRIVING",
                            distanceMeters = doc.getDouble("distanceMeters") ?: 0.0,
                            durationSeconds = doc.getDouble("durationSeconds") ?: 0.0,
                            geometryJson = doc.getString("geometryJson") ?: "[]",
                            pinnedQuickAccess = doc.getBoolean("pinnedQuickAccess") ?: false,
                            usageCount = (doc.getLong("usageCount") ?: 0L).toInt(),
                            lastUsedAtMs = doc.getLong("lastUsedAtMs") ?: 0L
                        )
                    }.getOrNull()
                }.orEmpty()
                trySend(list)
            }
        awaitClose { reg.remove() }
    }

    suspend fun fetchCloudSavedRoutes(uid: String): Result<List<CloudSavedRouteDto>> = runCatching {
        val snap = db.collection("users").document(uid)
            .collection("savedRoutes")
            .get()
            .await()
        snap.documents.mapNotNull { doc ->
            CloudSavedRouteDto(
                docId = doc.id,
                ownerUid = doc.getString("ownerUid") ?: uid,
                name = doc.getString("name") ?: return@mapNotNull null,
                originLabel = doc.getString("originLabel") ?: "",
                destinationLabel = doc.getString("destinationLabel") ?: "",
                originLat = doc.getDouble("originLat") ?: 0.0,
                originLng = doc.getDouble("originLng") ?: 0.0,
                destLat = doc.getDouble("destLat") ?: 0.0,
                destLng = doc.getDouble("destLng") ?: 0.0,
                travelModeName = doc.getString("travelModeName") ?: "DRIVING",
                distanceMeters = doc.getDouble("distanceMeters") ?: 0.0,
                durationSeconds = doc.getDouble("durationSeconds") ?: 0.0,
                geometryJson = doc.getString("geometryJson") ?: "[]",
                pinnedQuickAccess = doc.getBoolean("pinnedQuickAccess") ?: false,
                usageCount = (doc.getLong("usageCount") ?: 0L).toInt(),
                lastUsedAtMs = doc.getLong("lastUsedAtMs") ?: 0L
            )
        }
    }

    suspend fun upsertSavedRoute(uid: String, entity: SavedRouteEntity): Result<String> = runCatching {
        val docId = entity.cloudDocId.ifBlank {
            "route_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        }
        val ref = db.collection("users").document(uid)
            .collection("savedRoutes").document(docId)

        val safeGeom = clampGeometryJson(entity.geometryJson)
        val safeName = entity.name.trim().ifBlank { "Saved Route" }.take(80)
        val safeOrigin = entity.originLabel.trim().ifBlank { "Origin" }.take(160)
        val safeDest = entity.destinationLabel.trim().ifBlank { "Destination" }.take(160)

        val existing = runCatching { ref.get().await() }.getOrNull()
        if (existing != null && existing.exists()) {
            ref.update(
                mapOf(
                    "name" to safeName,
                    "pinnedQuickAccess" to entity.pinnedQuickAccess,
                    "usageCount" to entity.usageCount.coerceIn(0, 1_000_000),
                    "lastUsedAtMs" to entity.lastUsedAt.coerceAtLeast(0L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } else {
            val payload = hashMapOf<String, Any>(
                "ownerUid" to uid,
                "name" to safeName,
                "originLabel" to safeOrigin,
                "destinationLabel" to safeDest,
                "originLat" to entity.originLat.coerceIn(-90.0, 90.0),
                "originLng" to entity.originLng.coerceIn(-180.0, 180.0),
                "destLat" to entity.destLat.coerceIn(-90.0, 90.0),
                "destLng" to entity.destLng.coerceIn(-180.0, 180.0),
                "travelModeName" to entity.travelModeName,
                "distanceMeters" to entity.distanceMeters.coerceIn(0.0, 50_000_000.0),
                "durationSeconds" to entity.durationSeconds.coerceIn(0.0, 10_000_000.0),
                "geometryJson" to safeGeom,
                "pinnedQuickAccess" to entity.pinnedQuickAccess,
                "usageCount" to entity.usageCount.coerceIn(0, 1_000_000),
                "lastUsedAtMs" to entity.lastUsedAt.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
        }
        docId
    }

    suspend fun deleteSavedRoute(uid: String, cloudDocId: String): Result<Unit> = runCatching {
        if (cloudDocId.isBlank()) return@runCatching
        db.collection("users").document(uid)
            .collection("savedRoutes").document(cloudDocId)
            .delete()
            .await()
        Unit
    }

    private fun clampGeometryJson(raw: String): String {
        if (raw.length in 2..240_000) return raw
        if (raw.length < 2) return "[]"
        return runCatching {
            val arr = JSONArray(raw)
            val total = arr.length()
            if (total <= 2) return "[]"
            val stride = ((total / 800) + 1).coerceAtLeast(1)
            val reduced = JSONArray()
            for (i in 0 until total step stride) {
                reduced.put(arr.get(i))
            }
            if ((total - 1) % stride != 0) {
                reduced.put(arr.get(total - 1))
            }
            reduced.toString().take(240_000)
        }.getOrDefault("[]")
    }
}
