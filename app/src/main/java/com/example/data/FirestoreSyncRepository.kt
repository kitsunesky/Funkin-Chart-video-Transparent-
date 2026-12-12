package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.model.CustomHudConfig
import com.example.model.CustomSkinPack
import com.example.model.FnfChart
import com.example.model.FnfEngineFormat
import com.example.model.FnfNote
import com.example.model.FnfSection
import com.example.model.FnfSongEvent
import com.example.model.HealthDrainConfig
import com.example.model.IconBopStyle
import com.example.model.MiddlescrollOverrideMode
import com.example.model.ModchartBehavior
import com.example.model.ModchartEasing
import com.example.model.ModchartEvent
import com.example.model.ModchartTarget
import com.example.model.NoteskinEnginePreset
import com.example.model.RatingComboAnimStyle
import com.example.model.ScrollOverrideMode
import com.example.model.StatsFontPreset
import com.example.model.WallpaperFitMode
import com.example.model.WallpaperPreset
import com.example.model.WindowConfig
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom

enum class OperationType {
  CREATE, UPDATE, DELETE, GET, LIST
}

@Keep
@IgnoreExtraProperties
data class AccountProfileDoc(
  @DocumentId val id: String = "",
  val userId: String = "",
  val activeCodeHash: String = "",
  val activeCodeHint: String = "",
  val activeSkinPackId: String? = null,
  val dismissedChangelogVersion: String? = null,
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WorkspaceSaveDoc(
  @DocumentId val id: String = "",
  val userId: String = "",
  val codeHash: String = "",
  val codeHint: String = "",
  val songMeta: Map<String, Any?> = emptyMap(),
  val sections: List<Map<String, Any?>> = emptyList(),
  val modchartEvents: List<Map<String, Any?>> = emptyList(),
  val hudConfig: Map<String, Any?> = emptyMap(),
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SkinPackDoc(
  @DocumentId val id: String = "",
  val userId: String = "",
  val packName: String = "",
  val noteskinPreset: String = NoteskinEnginePreset.AUTO.name,
  val includesNoteskin: Boolean = false,
  val includesSplash: Boolean = false,
  val includesRatingPopup: Boolean = false,
  val assetSummary: String = "",
  @ServerTimestamp val createdAt: Timestamp? = null,
  @ServerTimestamp val updatedAt: Timestamp? = null,
)

data class WorkspaceSnapshot(
  val chart: FnfChart,
  val modchartEvents: List<ModchartEvent>,
  val customHud: CustomHudConfig,
  val windowConfig: WindowConfig? = null,
)

object SecretCodeUtil {
  const val CODE_GEN_COOLDOWN_MS: Long = 3L * 24L * 60L * 60L * 1000L

  fun remainingCooldownMs(lastGeneratedAtMs: Long, nowMs: Long): Long {
    if (lastGeneratedAtMs <= 0L) return 0L
    val elapsed = nowMs - lastGeneratedAtMs
    return if (elapsed < 0L) 0L else (CODE_GEN_COOLDOWN_MS - elapsed).coerceAtLeast(0L)
  }

  fun formatCooldown(ms: Long): String {
    if (ms <= 0L) return "Ready"
    val totalSec = (ms / 1000L).coerceAtLeast(1L)
    val days = totalSec / 86_400L
    val hours = (totalSec % 86_400L) / 3_600L
    val mins = (totalSec % 3_600L) / 60L
    val secs = totalSec % 60L
    return when {
      days > 0L -> "${days}d ${hours}h ${mins}m"
      hours > 0L -> "${hours}h ${mins}m"
      mins > 0L -> "${mins}m ${secs}s"
      else -> "${secs}s"
    }
  }
  private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
  private val secureRandom = SecureRandom()

  fun generateAccessCode(): String {
    fun block(len: Int): String = buildString(len) {
      repeat(len) {
        append(ALPHABET[secureRandom.nextInt(ALPHABET.length)])
      }
    }
    return "FC-${block(4)}-${block(4)}-${block(4)}"
  }

  fun normalizeCode(raw: String): String =
    raw.trim().uppercase().replace(" ", "")

  fun isValidCodeFormat(raw: String): Boolean {
    val clean = normalizeCode(raw)
    val alnum = clean.replace("-", "")
    return clean.length in 6..64 && alnum.length >= 6 && clean.all { it in 'A'..'Z' || it in '0'..'9' || it == '-' }
  }

  fun sha256Hex(rawCode: String): String {
    val normalized = normalizeCode(rawCode)
    val bytes = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
    return bytes.joinToString("") { "%02x".format(it) }
  }

  fun maskHint(rawCode: String): String {
    val normalized = normalizeCode(rawCode)
    val tail = normalized.takeLast(4).ifBlank { "CODE" }
    return "FC-****-$tail"
  }
}

class FirestoreSyncRepository(
  private val db: FirebaseFirestore,
  context: Context? = null,
  private val nowMsProvider: () -> Long = { System.currentTimeMillis() },
) {
  constructor(context: Context) : this(
    db = FirebaseFirestore.getInstance(
      context.applicationContext.getString(R.string.firestore_database_id)
    ),
    context = context.applicationContext,
  )

  private val prefs = context?.applicationContext?.getSharedPreferences("funkin_v010_prefs", Context.MODE_PRIVATE)
  private val localAccountsDir = context?.applicationContext?.filesDir?.let { File(it, "local_accounts") }
  private val auth = Firebase.auth

  companion object {
    const val CURRENT_CHANGELOG_VERSION = "0.10"
    const val CODE_GEN_COOLDOWN_MS = SecretCodeUtil.CODE_GEN_COOLDOWN_MS
    private const val PREF_CHANGELOG_VERSION = "dismissed_changelog_version"
    private const val PREF_LAST_HINT = "last_code_hint"
    private const val PREF_LAST_CODE_GEN_AT_MS = "last_code_gen_at_ms"
  }

  fun remainingCodeGenCooldownMs(): Long {
    val lastGen = prefs?.getLong(PREF_LAST_CODE_GEN_AT_MS, 0L) ?: 0L
    return SecretCodeUtil.remainingCooldownMs(lastGen, nowMsProvider())
  }

  fun canGenerateNewCode(): Boolean = remainingCodeGenCooldownMs() == 0L

  fun markCodeGeneratedNow() {
    prefs?.edit()?.putLong(PREF_LAST_CODE_GEN_AT_MS, nowMsProvider())?.apply()
  }

  fun isCloudSignedIn(): Boolean = !auth.currentUser?.uid.isNullOrBlank()

  fun handleFirestoreError(error: Exception, operationType: OperationType, path: String) {
    val uid = auth.currentUser?.uid
    val code = (error as? FirebaseFirestoreException)?.code?.name ?: error.javaClass.simpleName
    Log.e("FirestoreSync", "Firestore $operationType failed at [$path] uid=[$uid] code=[$code]: ${error.message}", error)
  }

  fun isChangelogDismissedLocally(): Boolean =
    prefs?.getString(PREF_CHANGELOG_VERSION, null) == CURRENT_CHANGELOG_VERSION

  fun setChangelogDismissedLocally(version: String) {
    prefs?.edit()?.putString(PREF_CHANGELOG_VERSION, version)?.apply()
  }

  fun getLastLocalHint(): String =
    prefs?.getString(PREF_LAST_HINT, "").orEmpty()

  fun observeProfile(uid: String): Flow<AccountProfileDoc?> = flow {
    if (uid.isBlank()) {
      emit(null)
      return@flow
    }
    val path = "users/$uid/account/profile"
    val ref = db.collection("users").document(uid).collection("account").document("profile")
    emitAll(
      ref.snapshots()
        .map { snap ->
          if (!snap.exists()) null
          else snap.toObject(AccountProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val toLog = firestoreError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.GET, path)
          }
          throw error
        }
    )
  }

  fun observeSkinPacks(uid: String): Flow<List<CustomSkinPack>> = flow {
    if (uid.isBlank()) {
      emit(emptyList())
      return@flow
    }
    val path = "users/$uid/skinPacks"
    val ref = db.collection("users").document(uid).collection("skinPacks")
    emitAll(
      ref.snapshots()
        .map { snap ->
          snap.toObjects(SkinPackDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            .map { doc ->
              val preset = NoteskinEnginePreset.entries.firstOrNull { it.name == doc.noteskinPreset }
                ?: NoteskinEnginePreset.AUTO
              CustomSkinPack(
                id = doc.id,
                name = doc.packName,
                noteskinPreset = preset,
                includesNoteskin = doc.includesNoteskin,
                includesSplash = doc.includesSplash,
                includesRatingPopup = doc.includesRatingPopup,
                includesDigits = doc.assetSummary.contains("Digit", ignoreCase = true),
                assetSummary = doc.assetSummary,
                isBuiltIn = false,
                updatedAtLabel = "Cloud Synced",
              )
            }
        }
        .catch { error ->
          val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
          if (firestoreError == null && error is CancellationException) throw error
          val toLog = firestoreError ?: (error as? Exception)
          if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.LIST, path)
          }
          throw error
        }
    )
  }

  suspend fun signUpWithNewCode(
    snapshot: WorkspaceSnapshot,
    activeSkinPackId: String? = null,
  ): Result<String> {
    val remainingMs = remainingCodeGenCooldownMs()
    if (remainingMs > 0L) {
      return Result.failure(
        IllegalStateException(
          "You can generate a new random code once every 3 days. Wait ${SecretCodeUtil.formatCooldown(remainingMs)} or log in with an existing code."
        )
      )
    }
    val newCode = SecretCodeUtil.generateAccessCode()
    return saveWorkspaceForCode(
      rawCode = newCode,
      snapshot = snapshot,
      activeSkinPackId = activeSkinPackId,
    ).onSuccess {
      markCodeGeneratedNow()
    }.map { newCode }
  }

  suspend fun saveWorkspaceForCode(
    rawCode: String,
    snapshot: WorkspaceSnapshot,
    activeSkinPackId: String? = null,
  ): Result<String> {
    var docPath = "local_accounts"
    return try {
      require(SecretCodeUtil.isValidCodeFormat(rawCode)) {
        "Access code must be at least 6 characters (letters, numbers, or dashes)."
      }
      val codeHash = SecretCodeUtil.sha256Hex(rawCode)
      val codeHint = SecretCodeUtil.maskHint(rawCode)

      val serializedSongMeta = encodeSongMeta(snapshot.chart)
      val serializedSections = encodeSections(snapshot.chart.sections)
      val serializedEvents = encodeModchartEvents(snapshot.modchartEvents)
      val serializedHud = encodeHudConfig(snapshot.customHud, snapshot.windowConfig)

      saveLocalWorkspace(
        codeHash = codeHash,
        codeHint = codeHint,
        songMeta = serializedSongMeta,
        sections = serializedSections,
        modchartEvents = serializedEvents,
        hudConfig = serializedHud,
      )
      prefs?.edit()?.putString(PREF_LAST_HINT, codeHint)?.apply()

      val uid = auth.currentUser?.uid
      if (!uid.isNullOrBlank()) {
        val wsRef = db.collection("users").document(uid).collection("workspaces").document(codeHash)
        docPath = wsRef.path
        val existingWs = wsRef.get().await()
        if (existingWs.exists()) {
          val updateMap = mapOf(
            "codeHint" to codeHint,
            "songMeta" to serializedSongMeta,
            "sections" to serializedSections,
            "modchartEvents" to serializedEvents,
            "hudConfig" to serializedHud,
            "updatedAt" to FieldValue.serverTimestamp(),
          )
          wsRef.update(updateMap).await()
        } else {
          val createMap = mapOf(
            "userId" to uid,
            "codeHash" to codeHash,
            "codeHint" to codeHint,
            "songMeta" to serializedSongMeta,
            "sections" to serializedSections,
            "modchartEvents" to serializedEvents,
            "hudConfig" to serializedHud,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
          wsRef.set(createMap).await()
        }

        upsertProfileCode(
          uid = uid,
          codeHash = codeHash,
          codeHint = codeHint,
          activeSkinPackId = activeSkinPackId,
          dismissedVersion = if (isChangelogDismissedLocally()) CURRENT_CHANGELOG_VERSION else null,
        )
      }
      Result.success(codeHint)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun loginWithAccessCode(rawCode: String): Result<WorkspaceSnapshot> {
    var docPath = "local_accounts"
    return try {
      require(SecretCodeUtil.isValidCodeFormat(rawCode)) {
        "Enter a valid access code (e.g. FC-XXXX-XXXX-XXXX)."
      }
      val codeHash = SecretCodeUtil.sha256Hex(rawCode)
      val codeHint = SecretCodeUtil.maskHint(rawCode)

      val uid = auth.currentUser?.uid
      var decoded: WorkspaceSnapshot? = null
      if (!uid.isNullOrBlank()) {
        val wsRef = db.collection("users").document(uid).collection("workspaces").document(codeHash)
        docPath = wsRef.path
        val snap = wsRef.get().await()
        if (snap.exists()) {
          val doc = snap.toObject(WorkspaceSaveDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
          if (doc != null) {
            decoded = decodeWorkspaceDoc(doc)
            upsertProfileCode(
              uid = uid,
              codeHash = codeHash,
              codeHint = codeHint,
              activeSkinPackId = null,
              dismissedVersion = if (isChangelogDismissedLocally()) CURRENT_CHANGELOG_VERSION else null,
            )
          }
        }
      }

      if (decoded == null) {
        decoded = loadLocalWorkspace(codeHash)
      }
      val resolved = decoded ?: throw IllegalStateException(
        if (uid.isNullOrBlank()) {
          "No saved data found on this device for that code."
        } else {
          "No saved data found for that access code."
        }
      )

      prefs?.edit()?.putString(PREF_LAST_HINT, codeHint)?.apply()
      Result.success(resolved)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.GET, docPath)
      Result.failure(e)
    }
  }

  suspend fun saveWorkspaceUnderActiveHash(
    activeCodeHash: String,
    activeCodeHint: String,
    snapshot: WorkspaceSnapshot,
  ): Result<Unit> {
    var docPath = "local_accounts"
    return try {
      require(activeCodeHash.length == 64) { "Generate or enter an access code first." }

      val serializedSongMeta = encodeSongMeta(snapshot.chart)
      val serializedSections = encodeSections(snapshot.chart.sections)
      val serializedEvents = encodeModchartEvents(snapshot.modchartEvents)
      val serializedHud = encodeHudConfig(snapshot.customHud, snapshot.windowConfig)

      saveLocalWorkspace(
        codeHash = activeCodeHash,
        codeHint = activeCodeHint.take(32).ifBlank { "FC-SAVED" },
        songMeta = serializedSongMeta,
        sections = serializedSections,
        modchartEvents = serializedEvents,
        hudConfig = serializedHud,
      )

      val uid = auth.currentUser?.uid
      if (!uid.isNullOrBlank()) {
        val wsRef = db.collection("users").document(uid).collection("workspaces").document(activeCodeHash)
        docPath = wsRef.path
        val existing = wsRef.get().await()
        if (existing.exists()) {
          wsRef.update(
            mapOf(
              "codeHint" to activeCodeHint.take(32).ifBlank { "FC-SAVED" },
              "songMeta" to serializedSongMeta,
              "sections" to serializedSections,
              "modchartEvents" to serializedEvents,
              "hudConfig" to serializedHud,
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        } else {
          wsRef.set(
            mapOf(
              "userId" to uid,
              "codeHash" to activeCodeHash,
              "codeHint" to activeCodeHint.take(32).ifBlank { "FC-SAVED" },
              "songMeta" to serializedSongMeta,
              "sections" to serializedSections,
              "modchartEvents" to serializedEvents,
              "hudConfig" to serializedHud,
              "createdAt" to FieldValue.serverTimestamp(),
              "updatedAt" to FieldValue.serverTimestamp(),
            )
          ).await()
        }
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun markChangelogDismissed(version: String): Result<Unit> {
    setChangelogDismissedLocally(version)
    var docPath = "users/unauthenticated/account/profile"
    return try {
      val uid = auth.currentUser?.uid ?: return Result.success(Unit)
      val profileRef = db.collection("users").document(uid).collection("account").document("profile")
      docPath = profileRef.path
      val existing = profileRef.get().await()
      if (existing.exists()) {
        profileRef.update(
          mapOf(
            "dismissedChangelogVersion" to version.take(32),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.UPDATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun saveSkinPackMetadata(pack: CustomSkinPack): Result<Unit> {
    var docPath = "users/unauthenticated/skinPacks/${pack.id}"
    return try {
      val uid = auth.currentUser?.uid ?: return Result.success(Unit)
      val cleanId = pack.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128).ifBlank { "pack_custom" }
      val ref = db.collection("users").document(uid).collection("skinPacks").document(cleanId)
      docPath = ref.path
      val existing = ref.get().await()
      if (existing.exists()) {
        ref.update(
          mapOf(
            "packName" to pack.name.take(80).ifBlank { "Custom Skin Pack" },
            "noteskinPreset" to pack.noteskinPreset.name.take(40),
            "includesNoteskin" to pack.includesNoteskin,
            "includesSplash" to pack.includesSplash,
            "includesRatingPopup" to pack.includesRatingPopup,
            "assetSummary" to pack.assetSummary.take(300),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      } else {
        ref.set(
          mapOf(
            "userId" to uid,
            "packName" to pack.name.take(80).ifBlank { "Custom Skin Pack" },
            "noteskinPreset" to pack.noteskinPreset.name.take(40),
            "includesNoteskin" to pack.includesNoteskin,
            "includesSplash" to pack.includesSplash,
            "includesRatingPopup" to pack.includesRatingPopup,
            "assetSummary" to pack.assetSummary.take(300),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
          )
        ).await()
      }
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.CREATE, docPath)
      Result.failure(e)
    }
  }

  suspend fun deleteSkinPackMetadata(packId: String): Result<Unit> {
    var docPath = "users/unauthenticated/skinPacks/$packId"
    return try {
      val uid = auth.currentUser?.uid ?: return Result.success(Unit)
      val cleanId = packId.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(128)
      val ref = db.collection("users").document(uid).collection("skinPacks").document(cleanId)
      docPath = ref.path
      ref.delete().await()
      Result.success(Unit)
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      handleFirestoreError(e, OperationType.DELETE, docPath)
      Result.failure(e)
    }
  }

  private suspend fun upsertProfileCode(
    uid: String,
    codeHash: String,
    codeHint: String,
    activeSkinPackId: String?,
    dismissedVersion: String?,
  ) {
    val profileRef = db.collection("users").document(uid).collection("account").document("profile")
    val existing = profileRef.get().await()
    if (existing.exists()) {
      val updates = linkedMapOf<String, Any?>(
        "activeCodeHash" to codeHash,
        "activeCodeHint" to codeHint,
        "updatedAt" to FieldValue.serverTimestamp(),
      )
      if (activeSkinPackId != null) {
        updates["activeSkinPackId"] = activeSkinPackId.take(128)
      }
      if (dismissedVersion != null) {
        updates["dismissedChangelogVersion"] = dismissedVersion.take(32)
      }
      profileRef.update(updates.filterValues { it != null }).await()
    } else {
      val createMap = linkedMapOf<String, Any?>(
        "userId" to uid,
        "activeCodeHash" to codeHash,
        "activeCodeHint" to codeHint,
        "activeSkinPackId" to activeSkinPackId?.take(128),
        "dismissedChangelogVersion" to dismissedVersion?.take(32),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp(),
      ).filterValues { it != null }
      profileRef.set(createMap).await()
    }
  }

  private fun encodeSongMeta(chart: FnfChart): Map<String, Any?> = mapOf(
    "songName" to chart.songName.ifBlank { "Untitled Song" }.take(120),
    "bpm" to chart.bpm.toDouble(),
    "speed" to chart.speed.toDouble(),
    "player1" to chart.player1.take(64),
    "player2" to chart.player2.take(64),
    "gfVersion" to chart.gfVersion.take(64),
    "stage" to chart.stage.take(64),
    "sourceEngine" to chart.sourceEngine.name,
    "activeDifficulty" to chart.activeDifficulty.take(40),
    "songEvents" to chart.events.take(150).map { ev ->
      mapOf(
        "id" to ev.id,
        "timeMs" to ev.timeMs,
        "eventName" to ev.eventName.take(80),
        "value1" to ev.value1.take(120),
        "value2" to ev.value2.take(120),
      )
    },
  )

  private fun encodeSections(sections: List<FnfSection>): List<Map<String, Any?>> =
    sections.take(200).mapIndexed { idx, sec ->
      mapOf(
        "index" to idx,
        "sectionBeats" to sec.sectionBeats.toDouble(),
        "lengthInSteps" to sec.lengthInSteps,
        "mustHitSection" to sec.mustHitSection,
        "altAnim" to sec.altAnim,
        "changeBpm" to sec.changeBpm,
        "bpm" to sec.bpm.toDouble(),
        "notes" to sec.notes.map { n ->
          mapOf(
            "id" to n.id,
            "strumTimeMs" to n.strumTimeMs,
            "lane" to n.lane,
            "sustainLengthMs" to n.sustainLengthMs,
            "noteType" to n.noteType,
          )
        },
      )
    }

  private fun encodeModchartEvents(events: List<ModchartEvent>): List<Map<String, Any?>> =
    events.take(300).map { ev ->
      mapOf(
        "id" to ev.id,
        "name" to ev.name.take(80),
        "target" to ev.target.name,
        "targetLanes" to ev.targetLanes.toList(),
        "startStep" to ev.startStep.toDouble(),
        "endStep" to ev.endStep.toDouble(),
        "easing" to ev.easing.name,
        "behavior" to ev.behavior.name,
        "offsetX" to ev.offsetX.toDouble(),
        "offsetY" to ev.offsetY.toDouble(),
        "waveAmpX" to ev.waveAmpX.toDouble(),
        "waveAmpY" to ev.waveAmpY.toDouble(),
        "waveSpeed" to ev.waveSpeed.toDouble(),
        "drunkAmp" to ev.drunkAmp.toDouble(),
        "angleDeg" to ev.angleDeg.toDouble(),
        "scaleX" to ev.scaleX.toDouble(),
        "scaleY" to ev.scaleY.toDouble(),
        "alpha" to ev.alpha.toDouble(),
        "noteAlpha" to ev.noteAlpha.toDouble(),
        "strumsVisible" to ev.strumsVisible,
        "notesVisible" to ev.notesVisible,
        "mutualMirror" to ev.mutualMirror,
        "scrollMode" to ev.scrollMode.name,
        "middlescrollMode" to ev.middlescrollMode.name,
        "affectWindow" to ev.affectWindow,
        "winOffsetX" to ev.winOffsetX.toDouble(),
        "winOffsetY" to ev.winOffsetY.toDouble(),
        "winWidthScale" to ev.winWidthScale.toDouble(),
        "winHeightScale" to ev.winHeightScale.toDouble(),
        "winAngleDeg" to ev.winAngleDeg.toDouble(),
        "winAlpha" to ev.winAlpha.toDouble(),
      )
    }

  private fun encodeHudConfig(hud: CustomHudConfig, windowConfig: WindowConfig? = null): Map<String, Any?> = buildMap {
    put("oppBarColorArgb", hud.oppBarColorArgb)
    put("bfBarColorArgb", hud.bfBarColorArgb)
    put("healthBarLengthScale", hud.healthBarLengthScale.toDouble())
    put("healthBarHeightScale", hud.healthBarHeightScale.toDouble())
    put("iconSizeScale", hud.iconSizeScale.toDouble())
    put("iconBopStrength", hud.iconBopStrength.toDouble())
    put("iconBopBeats", hud.iconBopBeats)
    put("iconBopTiltDeg", hud.iconBopTiltDeg.toDouble())
    put("iconBopStyle", hud.iconBopStyle.name)
    put("showScoreText", hud.showScoreText)
    put("showTimeBar", hud.showTimeBar)
    put("showRatingPopup", hud.showRatingPopup)
    put("ratingComboAnim", hud.ratingComboAnim.name)
    put("customHudTitle", hud.customHudTitle.take(80))
    put("statsFontPreset", hud.statsFontPreset.name)
    put("statsFontName", hud.statsFontName ?: "")
    put("statsFontScale", hud.statsFontScale.toDouble())
    put("statsFontColorArgb", hud.statsFontColorArgb)
    put(
      "healthDrain",
      mapOf(
        "enabled" to hud.healthDrain.enabled,
        "opponentDrainEnabled" to hud.healthDrain.opponentDrainEnabled,
        "playerGainPerHit" to hud.healthDrain.playerGainPerHit.toDouble(),
        "holdGainBonus" to hud.healthDrain.holdGainBonus.toDouble(),
        "opponentDrainPerHit" to hud.healthDrain.opponentDrainPerHit.toDouble(),
        "opponentDrainPerHold" to hud.healthDrain.opponentDrainPerHold.toDouble(),
        "missPenalty" to hud.healthDrain.missPenalty.toDouble(),
        "opponentDrainFloor" to hud.healthDrain.opponentDrainFloor.toDouble(),
        "startingHealth" to hud.healthDrain.startingHealth.toDouble(),
      ),
    )
    if (windowConfig != null) {
      put(
        "windowConfig",
        mapOf(
          "enabled" to windowConfig.enabled,
          "title" to windowConfig.title.take(64),
          "accentColorArgb" to windowConfig.accentColorArgb,
          "bgColorArgb" to windowConfig.bgColorArgb,
          "bgAlpha" to windowConfig.bgAlpha.toDouble(),
          "baseX" to windowConfig.baseX.toDouble(),
          "baseY" to windowConfig.baseY.toDouble(),
          "baseWidthScale" to windowConfig.baseWidthScale.toDouble(),
          "baseHeightScale" to windowConfig.baseHeightScale.toDouble(),
          "cornerRadiusDp" to windowConfig.cornerRadiusDp.toDouble(),
          "angleDeg" to windowConfig.angleDeg.toDouble(),
          "alpha" to windowConfig.alpha.toDouble(),
          "showTitleBar" to windowConfig.showTitleBar,
          "showBorder" to windowConfig.showBorder,
          "wallpaperPreset" to windowConfig.wallpaperPreset.name,
          "wallpaperCustomColorArgb" to windowConfig.wallpaperCustomColorArgb,
          "wallpaperDim" to windowConfig.wallpaperDim.toDouble(),
          "wallpaperFitMode" to windowConfig.wallpaperFitMode.name,
        ),
      )
    }
  }

  @Suppress("UNCHECKED_CAST")
  private fun decodeWorkspaceDoc(doc: WorkspaceSaveDoc): WorkspaceSnapshot {
    val meta = doc.songMeta
    val engineName = meta["sourceEngine"] as? String ?: FnfEngineFormat.PSYCH.name
    val engine = FnfEngineFormat.entries.firstOrNull { it.name == engineName } ?: FnfEngineFormat.PSYCH

    val rawSongEvents = meta["songEvents"] as? List<*> ?: emptyList<Any?>()
    val songEvents = rawSongEvents.mapNotNull { entry ->
      val m = entry as? Map<*, *> ?: return@mapNotNull null
      FnfSongEvent(
        id = m["id"] as? String ?: java.util.UUID.randomUUID().toString(),
        timeMs = (m["timeMs"] as? Number)?.toDouble() ?: 0.0,
        eventName = m["eventName"] as? String ?: "",
        value1 = m["value1"] as? String ?: "",
        value2 = m["value2"] as? String ?: "",
      )
    }

    val sections = doc.sections.mapIndexedNotNull { idx, m ->
      val rawNotes = m["notes"] as? List<*> ?: emptyList<Any?>()
      val notes = rawNotes.mapNotNull { ne ->
        val nm = ne as? Map<*, *> ?: return@mapNotNull null
        FnfNote(
          id = nm["id"] as? String ?: java.util.UUID.randomUUID().toString(),
          strumTimeMs = (nm["strumTimeMs"] as? Number)?.toDouble() ?: 0.0,
          lane = (nm["lane"] as? Number)?.toInt() ?: 0,
          sustainLengthMs = (nm["sustainLengthMs"] as? Number)?.toDouble() ?: 0.0,
          noteType = nm["noteType"] as? String ?: "",
        )
      }
      FnfSection(
        index = (m["index"] as? Number)?.toInt() ?: idx,
        sectionBeats = (m["sectionBeats"] as? Number)?.toFloat() ?: 4f,
        lengthInSteps = (m["lengthInSteps"] as? Number)?.toInt() ?: 16,
        mustHitSection = m["mustHitSection"] as? Boolean ?: true,
        altAnim = m["altAnim"] as? Boolean ?: false,
        changeBpm = m["changeBpm"] as? Boolean ?: false,
        bpm = (m["bpm"] as? Number)?.toFloat() ?: ((meta["bpm"] as? Number)?.toFloat() ?: 120f),
        notes = notes,
      )
    }

    val chart = FnfChart(
      songName = (meta["songName"] as? String).orEmpty().ifBlank { "Untitled Song" },
      bpm = (meta["bpm"] as? Number)?.toFloat() ?: 120f,
      speed = (meta["speed"] as? Number)?.toFloat() ?: 2.4f,
      player1 = meta["player1"] as? String ?: "bf",
      player2 = meta["player2"] as? String ?: "dad",
      gfVersion = meta["gfVersion"] as? String ?: "gf",
      stage = meta["stage"] as? String ?: "stage",
      sourceEngine = engine,
      activeDifficulty = meta["activeDifficulty"] as? String ?: "normal",
      sections = sections,
      events = songEvents,
    )

    val modEvents = doc.modchartEvents.map { m ->
      val rawTarget = m["target"] as? String ?: ModchartTarget.ALL.name
      val target = ModchartTarget.entries.firstOrNull { it.name == rawTarget } ?: ModchartTarget.ALL
      val rawEasing = m["easing"] as? String ?: ModchartEasing.SINE_IN_OUT.name
      val easing = ModchartEasing.entries.firstOrNull { it.name == rawEasing } ?: ModchartEasing.SINE_IN_OUT
      val rawBehavior = m["behavior"] as? String ?: ModchartBehavior.ACTIVE_WINDOW.name
      val behavior = ModchartBehavior.entries.firstOrNull { it.name == rawBehavior } ?: ModchartBehavior.ACTIVE_WINDOW
      val rawScroll = m["scrollMode"] as? String ?: ScrollOverrideMode.INHERIT.name
      val scrollMode = ScrollOverrideMode.entries.firstOrNull { it.name == rawScroll } ?: ScrollOverrideMode.INHERIT
      val rawMid = m["middlescrollMode"] as? String ?: MiddlescrollOverrideMode.INHERIT.name
      val middlescrollMode = MiddlescrollOverrideMode.entries.firstOrNull { it.name == rawMid } ?: MiddlescrollOverrideMode.INHERIT
      val rawLanes = (m["targetLanes"] as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.toSet() ?: emptySet()
      ModchartEvent(
        id = m["id"] as? String ?: java.util.UUID.randomUUID().toString(),
        name = m["name"] as? String ?: "Event",
        target = target,
        targetLanes = rawLanes,
        startStep = (m["startStep"] as? Number)?.toFloat() ?: 0f,
        endStep = (m["endStep"] as? Number)?.toFloat() ?: 16f,
        easing = easing,
        behavior = behavior,
        offsetX = (m["offsetX"] as? Number)?.toFloat() ?: 0f,
        offsetY = (m["offsetY"] as? Number)?.toFloat() ?: 0f,
        waveAmpX = (m["waveAmpX"] as? Number)?.toFloat() ?: 0f,
        waveAmpY = (m["waveAmpY"] as? Number)?.toFloat() ?: 0f,
        waveSpeed = (m["waveSpeed"] as? Number)?.toFloat() ?: 1.5f,
        drunkAmp = (m["drunkAmp"] as? Number)?.toFloat() ?: 0f,
        angleDeg = (m["angleDeg"] as? Number)?.toFloat() ?: 0f,
        scaleX = (m["scaleX"] as? Number)?.toFloat() ?: 1f,
        scaleY = (m["scaleY"] as? Number)?.toFloat() ?: 1f,
        alpha = (m["alpha"] as? Number)?.toFloat() ?: 1f,
        noteAlpha = (m["noteAlpha"] as? Number)?.toFloat() ?: 1f,
        strumsVisible = m["strumsVisible"] as? Boolean ?: true,
        notesVisible = m["notesVisible"] as? Boolean ?: true,
        mutualMirror = m["mutualMirror"] as? Boolean ?: false,
        scrollMode = scrollMode,
        middlescrollMode = middlescrollMode,
        affectWindow = m["affectWindow"] as? Boolean ?: false,
        winOffsetX = (m["winOffsetX"] as? Number)?.toFloat() ?: 0f,
        winOffsetY = (m["winOffsetY"] as? Number)?.toFloat() ?: 0f,
        winWidthScale = (m["winWidthScale"] as? Number)?.toFloat() ?: 1f,
        winHeightScale = (m["winHeightScale"] as? Number)?.toFloat() ?: 1f,
        winAngleDeg = (m["winAngleDeg"] as? Number)?.toFloat() ?: 0f,
        winAlpha = (m["winAlpha"] as? Number)?.toFloat() ?: 1f,
      )
    }

    val hm = doc.hudConfig
    val hdMap = hm["healthDrain"] as? Map<*, *> ?: emptyMap<String, Any?>()
    val healthDrain = HealthDrainConfig(
      enabled = hdMap["enabled"] as? Boolean ?: true,
      opponentDrainEnabled = hdMap["opponentDrainEnabled"] as? Boolean ?: true,
      playerGainPerHit = (hdMap["playerGainPerHit"] as? Number)?.toFloat() ?: 0.045f,
      holdGainBonus = (hdMap["holdGainBonus"] as? Number)?.toFloat() ?: 0.04f,
      opponentDrainPerHit = (hdMap["opponentDrainPerHit"] as? Number)?.toFloat() ?: 0.015f,
      opponentDrainPerHold = (hdMap["opponentDrainPerHold"] as? Number)?.toFloat() ?: 0.008f,
      missPenalty = (hdMap["missPenalty"] as? Number)?.toFloat() ?: 0.28f,
      opponentDrainFloor = (hdMap["opponentDrainFloor"] as? Number)?.toFloat() ?: 0.30f,
      startingHealth = (hdMap["startingHealth"] as? Number)?.toFloat() ?: 1.0f,
    )
    val bopStyleName = hm["iconBopStyle"] as? String ?: IconBopStyle.PSYCH_TILT.name
    val bopStyle = IconBopStyle.entries.firstOrNull { it.name == bopStyleName } ?: IconBopStyle.PSYCH_TILT
    val fontPresetName = hm["statsFontPreset"] as? String ?: StatsFontPreset.DEFAULT_MONO.name
    val fontPreset = StatsFontPreset.entries.firstOrNull { it.name == fontPresetName } ?: StatsFontPreset.DEFAULT_MONO
    val ratingAnimName = hm["ratingComboAnim"] as? String ?: RatingComboAnimStyle.CLASSIC_HOP.name
    val ratingAnim = RatingComboAnimStyle.entries.firstOrNull { it.name == ratingAnimName } ?: RatingComboAnimStyle.CLASSIC_HOP

    val hud = CustomHudConfig(
      oppBarColorArgb = (hm["oppBarColorArgb"] as? Number)?.toInt() ?: 0xFFAF66CE.toInt(),
      bfBarColorArgb = (hm["bfBarColorArgb"] as? Number)?.toInt() ?: 0xFF31B0D1.toInt(),
      healthBarLengthScale = (hm["healthBarLengthScale"] as? Number)?.toFloat() ?: 1.0f,
      healthBarHeightScale = (hm["healthBarHeightScale"] as? Number)?.toFloat() ?: 1.0f,
      iconSizeScale = (hm["iconSizeScale"] as? Number)?.toFloat() ?: 1.0f,
      iconBopStrength = (hm["iconBopStrength"] as? Number)?.toFloat() ?: 0.16f,
      iconBopBeats = (hm["iconBopBeats"] as? Number)?.toInt() ?: 1,
      iconBopTiltDeg = (hm["iconBopTiltDeg"] as? Number)?.toFloat() ?: 10f,
      iconBopStyle = bopStyle,
      showScoreText = hm["showScoreText"] as? Boolean ?: true,
      showTimeBar = hm["showTimeBar"] as? Boolean ?: true,
      showRatingPopup = hm["showRatingPopup"] as? Boolean ?: true,
      ratingComboAnim = ratingAnim,
      customHudTitle = hm["customHudTitle"] as? String ?: "",
      healthDrain = healthDrain,
      statsFontPreset = fontPreset,
      statsFontName = (hm["statsFontName"] as? String)?.takeIf { it.isNotBlank() },
      statsFontScale = (hm["statsFontScale"] as? Number)?.toFloat() ?: 1.0f,
      statsFontColorArgb = (hm["statsFontColorArgb"] as? Number)?.toInt() ?: 0xFFFFFFFF.toInt(),
    )

    val wcMap = hm["windowConfig"] as? Map<*, *>
    val windowConfig = if (wcMap != null) {
      val wpName = wcMap["wallpaperPreset"] as? String ?: WallpaperPreset.DARK_GRID.name
      val wpPreset = WallpaperPreset.entries.firstOrNull { it.name == wpName } ?: WallpaperPreset.DARK_GRID
      val wfName = wcMap["wallpaperFitMode"] as? String ?: WallpaperFitMode.COVER.name
      val wfMode = WallpaperFitMode.entries.firstOrNull { it.name == wfName } ?: WallpaperFitMode.COVER
      WindowConfig(
        enabled = wcMap["enabled"] as? Boolean ?: false,
        title = wcMap["title"] as? String ?: "FNF Stage Window",
        accentColorArgb = (wcMap["accentColorArgb"] as? Number)?.toInt() ?: 0xFF00E5FF.toInt(),
        bgColorArgb = (wcMap["bgColorArgb"] as? Number)?.toInt() ?: 0xFF10121E.toInt(),
        bgAlpha = (wcMap["bgAlpha"] as? Number)?.toFloat() ?: 0.88f,
        baseX = (wcMap["baseX"] as? Number)?.toFloat() ?: 0f,
        baseY = (wcMap["baseY"] as? Number)?.toFloat() ?: 0f,
        baseWidthScale = (wcMap["baseWidthScale"] as? Number)?.toFloat() ?: 0.78f,
        baseHeightScale = (wcMap["baseHeightScale"] as? Number)?.toFloat() ?: 0.78f,
        cornerRadiusDp = (wcMap["cornerRadiusDp"] as? Number)?.toFloat() ?: 16f,
        angleDeg = (wcMap["angleDeg"] as? Number)?.toFloat() ?: 0f,
        alpha = (wcMap["alpha"] as? Number)?.toFloat() ?: 1f,
        showTitleBar = wcMap["showTitleBar"] as? Boolean ?: true,
        showBorder = wcMap["showBorder"] as? Boolean ?: true,
        wallpaperPreset = wpPreset,
        wallpaperCustomColorArgb = (wcMap["wallpaperCustomColorArgb"] as? Number)?.toInt() ?: 0xFF14182E.toInt(),
        wallpaperDim = (wcMap["wallpaperDim"] as? Number)?.toFloat() ?: 0.2f,
        wallpaperFitMode = wfMode,
      )
    } else {
      null
    }

    return WorkspaceSnapshot(
      chart = chart,
      modchartEvents = modEvents,
      customHud = hud,
      windowConfig = windowConfig,
    )
  }

  private fun saveLocalWorkspace(
    codeHash: String,
    codeHint: String,
    songMeta: Map<String, Any?>,
    sections: List<Map<String, Any?>>,
    modchartEvents: List<Map<String, Any?>>,
    hudConfig: Map<String, Any?>,
  ) {
    val dir = localAccountsDir ?: return
    if (!dir.exists()) dir.mkdirs()
    val payload = JSONObject().apply {
      put("codeHash", codeHash)
      put("codeHint", codeHint)
      put("songMeta", mapToJsonObject(songMeta))
      put("sections", listToJsonArray(sections))
      put("modchartEvents", listToJsonArray(modchartEvents))
      put("hudConfig", mapToJsonObject(hudConfig))
    }
    File(dir, "$codeHash.json").writeText(payload.toString())
  }

  private fun loadLocalWorkspace(codeHash: String): WorkspaceSnapshot? {
    val dir = localAccountsDir ?: return null
    val file = File(dir, "$codeHash.json")
    if (!file.exists()) return null
    val root = JSONObject(file.readText())
    val doc = WorkspaceSaveDoc(
      id = codeHash,
      userId = "local",
      codeHash = root.optString("codeHash", codeHash),
      codeHint = root.optString("codeHint", ""),
      songMeta = jsonObjectToMap(root.optJSONObject("songMeta") ?: JSONObject()),
      sections = jsonArrayToListOfMaps(root.optJSONArray("sections") ?: JSONArray()),
      modchartEvents = jsonArrayToListOfMaps(root.optJSONArray("modchartEvents") ?: JSONArray()),
      hudConfig = jsonObjectToMap(root.optJSONObject("hudConfig") ?: JSONObject()),
    )
    return decodeWorkspaceDoc(doc)
  }

  private fun toJsonValue(value: Any?): Any? = when (value) {
    null -> JSONObject.NULL
    is Map<*, *> -> mapToJsonObject(value)
    is Iterable<*> -> listToJsonArray(value)
    else -> value
  }

  private fun mapToJsonObject(map: Map<*, *>): JSONObject {
    val obj = JSONObject()
    map.forEach { (k, v) ->
      if (k != null) obj.put(k.toString(), toJsonValue(v))
    }
    return obj
  }

  private fun listToJsonArray(list: Iterable<*>): JSONArray {
    val arr = JSONArray()
    list.forEach { item -> arr.put(toJsonValue(item)) }
    return arr
  }

  private fun fromJsonValue(value: Any?): Any? = when (value) {
    null, JSONObject.NULL -> null
    is JSONObject -> jsonObjectToMap(value)
    is JSONArray -> (0 until value.length()).map { idx -> fromJsonValue(value.opt(idx)) }
    else -> value
  }

  private fun jsonObjectToMap(obj: JSONObject): Map<String, Any?> {
    val out = linkedMapOf<String, Any?>()
    val keys = obj.keys()
    while (keys.hasNext()) {
      val k = keys.next()
      out[k] = fromJsonValue(obj.opt(k))
    }
    return out
  }

  private fun jsonArrayToListOfMaps(arr: JSONArray): List<Map<String, Any?>> =
    (0 until arr.length()).mapNotNull { idx ->
      (arr.opt(idx) as? JSONObject)?.let { jsonObjectToMap(it) }
    }
}
