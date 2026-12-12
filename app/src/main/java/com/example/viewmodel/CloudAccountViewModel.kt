package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AccountProfileDoc
import com.example.data.FirestoreSyncRepository
import com.example.data.SkinPackStorage
import com.example.data.WorkspaceSnapshot
import com.example.model.CustomSkinPack
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface CloudProfileUiState {
  data object Loading : CloudProfileUiState
  data class Ready(val profile: AccountProfileDoc?) : CloudProfileUiState
  data class Error(val message: String) : CloudProfileUiState
}

data class AccountUiState(
  val showChangelog: Boolean = true,
  val showAccountDialog: Boolean = false,
  val sessionPlainCode: String? = null,
  val isCloudConnected: Boolean = false,
  val isBusy: Boolean = false,
  val codeGenCooldownMsRemaining: Long = 0L,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class CloudAccountViewModel(
  initialUid: String,
  private val appContext: Context,
  private val repository: FirestoreSyncRepository,
) : ViewModel() {

  private val activeUidFlow = MutableStateFlow(initialUid)

  private val _uiState = MutableStateFlow(
    AccountUiState(
      showChangelog = !repository.isChangelogDismissedLocally(),
      isCloudConnected = initialUid.isNotBlank(),
      codeGenCooldownMsRemaining = repository.remainingCodeGenCooldownMs(),
    )
  )
  val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

  private val localPacksRefresh = MutableStateFlow(SkinPackStorage.listLocalUserPacks(appContext))

  val profileState: StateFlow<CloudProfileUiState> = activeUidFlow
    .flatMapLatest { uid -> repository.observeProfile(uid) }
    .map<AccountProfileDoc?, CloudProfileUiState> { profile ->
      if (profile?.dismissedChangelogVersion == FirestoreSyncRepository.CURRENT_CHANGELOG_VERSION) {
        repository.setChangelogDismissedLocally(FirestoreSyncRepository.CURRENT_CHANGELOG_VERSION)
        _uiState.update { it.copy(showChangelog = false) }
      }
      CloudProfileUiState.Ready(profile)
    }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      val rootError = firestoreError ?: error
      emit(CloudProfileUiState.Error(rootError.message ?: "Failed to sync account profile"))
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = CloudProfileUiState.Loading,
    )

  private val cloudSkinPacks: StateFlow<List<CustomSkinPack>> = activeUidFlow
    .flatMapLatest { uid -> repository.observeSkinPacks(uid) }
    .catch { error ->
      val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
      if (firestoreError == null && error is CancellationException) throw error
      emit(emptyList())
    }
    .stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000L),
      initialValue = emptyList(),
    )

  val skinPacks: StateFlow<List<CustomSkinPack>> = combine(
    localPacksRefresh,
    cloudSkinPacks,
  ) { localList, cloudList ->
    val byId = LinkedHashMap<String, CustomSkinPack>()
    SkinPackStorage.builtInPacks().forEach { byId[it.id] = it }
    localList.forEach { byId[it.id] = it }
    cloudList.forEach { cloudPack ->
      val existing = byId[cloudPack.id]
      if (existing != null) {
        byId[cloudPack.id] = existing.copy(updatedAtLabel = "Local + Cloud")
      } else {
        byId[cloudPack.id] = cloudPack
      }
    }
    byId.values.toList()
  }.stateIn(
    scope = viewModelScope,
    started = SharingStarted.WhileSubscribed(5000L),
    initialValue = SkinPackStorage.builtInPacks() + SkinPackStorage.listLocalUserPacks(appContext),
  )

  fun updateAuthUid(uid: String) {
    activeUidFlow.value = uid
    _uiState.update { it.copy(isCloudConnected = uid.isNotBlank()) }
  }

  fun setSessionPlainCode(code: String?) {
    _uiState.update { it.copy(sessionPlainCode = code?.trim()?.uppercase()) }
  }

  fun continueAsGuest() {
    _uiState.update {
      it.copy(
        sessionPlainCode = null,
        showAccountDialog = false,
        statusMessage = null,
        errorMessage = null,
      )
    }
  }

  fun refreshLocalPacks() {
    localPacksRefresh.value = SkinPackStorage.listLocalUserPacks(appContext)
  }

  fun openChangelog() {
    _uiState.update { it.copy(showChangelog = true) }
  }

  fun dismissChangelog() {
    _uiState.update { it.copy(showChangelog = false) }
    viewModelScope.launch {
      repository.markChangelogDismissed(FirestoreSyncRepository.CURRENT_CHANGELOG_VERSION)
    }
  }

  fun refreshCodeCooldown() {
    _uiState.update { it.copy(codeGenCooldownMsRemaining = repository.remainingCodeGenCooldownMs()) }
  }

  fun openAccountDialog() {
    _uiState.update {
      it.copy(
        showAccountDialog = true,
        codeGenCooldownMsRemaining = repository.remainingCodeGenCooldownMs(),
        errorMessage = null,
        statusMessage = null,
      )
    }
  }

  fun closeAccountDialog() {
    _uiState.update { it.copy(showAccountDialog = false, errorMessage = null) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun signUpGenerateNewCode(
    snapshot: WorkspaceSnapshot,
    activeSkinPackId: String? = null,
    onDone: (String) -> Unit = {},
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      repository.signUpWithNewCode(snapshot, activeSkinPackId).fold(
        onSuccess = { generatedCode ->
          val cloudNote = if (repository.isCloudSignedIn()) " & synced to cloud" else " locally on this device"
          _uiState.update {
            it.copy(
              isBusy = false,
              sessionPlainCode = generatedCode,
              codeGenCooldownMsRemaining = repository.remainingCodeGenCooldownMs(),
              statusMessage = "Account code created and current setup saved$cloudNote. Do not share this code!",
            )
          }
          onDone("Account code generated & data saved")
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isBusy = false,
              codeGenCooldownMsRemaining = repository.remainingCodeGenCooldownMs(),
              errorMessage = err.localizedMessage ?: "Failed to create access code",
            )
          }
        },
      )
    }
  }

  fun loginWithCode(
    rawCode: String,
    onLoaded: (WorkspaceSnapshot) -> Unit,
  ) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      repository.loginWithAccessCode(rawCode).fold(
        onSuccess = { snapshot ->
          onLoaded(snapshot)
          _uiState.update {
            it.copy(
              isBusy = false,
              sessionPlainCode = rawCode.trim().uppercase(),
              statusMessage = "Logged in with code and restored saved workspace!",
            )
          }
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isBusy = false,
              errorMessage = err.localizedMessage ?: "Could not load data for that access code",
            )
          }
        },
      )
    }
  }

  fun saveWorkspaceNow(
    snapshot: WorkspaceSnapshot,
    activeProfile: AccountProfileDoc?,
    onResultMessage: (String) -> Unit = {},
  ) {
    val sessionCode = _uiState.value.sessionPlainCode
    val activeHash = activeProfile?.activeCodeHash.orEmpty()
    val activeHint = activeProfile?.activeCodeHint.orEmpty()

    if (sessionCode == null && activeHash.length != 64) {
      signUpGenerateNewCode(snapshot, activeProfile?.activeSkinPackId, onResultMessage)
      return
    }

    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      val result = if (sessionCode != null) {
        repository.saveWorkspaceForCode(sessionCode, snapshot, activeProfile?.activeSkinPackId).map { Unit }
      } else {
        repository.saveWorkspaceUnderActiveHash(activeHash, activeHint, snapshot)
      }
      result.fold(
        onSuccess = {
          val dest = if (repository.isCloudSignedIn()) "to device & cloud" else "to device"
          _uiState.update {
            it.copy(
              isBusy = false,
              statusMessage = "Saved current chart, events, modchart, HUD, and drain settings $dest.",
            )
          }
          onResultMessage("Saved workspace $dest")
        },
        onFailure = { err ->
          _uiState.update {
            it.copy(
              isBusy = false,
              errorMessage = err.localizedMessage ?: "Save failed",
            )
          }
        },
      )
    }
  }

  fun syncSkinPackMetadata(pack: CustomSkinPack) {
    refreshLocalPacks()
    viewModelScope.launch {
      repository.saveSkinPackMetadata(pack)
    }
  }

  fun deleteCloudSkinPack(packId: String) {
    refreshLocalPacks()
    viewModelScope.launch {
      repository.deleteSkinPackMetadata(packId)
    }
  }

  companion object {
    fun provideFactory(initialUid: String, context: Context): ViewModelProvider.Factory =
      viewModelFactory {
        initializer {
          val appCtx = context.applicationContext
          CloudAccountViewModel(
            initialUid = initialUid,
            appContext = appCtx,
            repository = FirestoreSyncRepository(appCtx),
          )
        }
      }
  }
}
