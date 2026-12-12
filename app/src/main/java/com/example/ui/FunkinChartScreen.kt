package com.example.ui

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.graphics.Color
import com.example.model.ChartWorkspaceTab
import com.example.model.CustomSkinPack
import com.example.model.ExportFormat
import com.example.model.FnfEngineFormat
import com.example.model.Mp4BackgroundMode
import com.example.ui.components.AccountSecretCodeDialog
import com.example.ui.components.ChangelogV010Dialog
import com.example.ui.components.ChartGridPanel
import com.example.ui.components.EventsPanel
import com.example.ui.components.ExportPanel
import com.example.ui.components.FnfStageCanvas
import com.example.ui.components.ModchartPanel
import com.example.ui.components.NoteskinPanel
import com.example.ui.components.SectionPanel
import com.example.ui.components.SongPanel
import com.example.ui.components.WindowsPanel
import com.example.ui.components.onGoogleSignInClicked
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfPanelElevated
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import com.example.viewmodel.ChartEditorViewModel
import com.example.viewmodel.CloudAccountViewModel
import com.example.viewmodel.CloudProfileUiState
import com.example.viewmodel.EditorUiState
import com.example.viewmodel.HealthIconSlot
import com.example.viewmodel.RatingPopupSlot
import java.util.Locale
import kotlin.math.floor

@Composable
fun FunkinChartScreen(
  viewModel: ChartEditorViewModel,
  cloudAccountViewModel: CloudAccountViewModel,
  onSignOut: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val accountState by cloudAccountViewModel.uiState.collectAsStateWithLifecycle()
  val profileState by cloudAccountViewModel.profileState.collectAsStateWithLifecycle()
  val skinPacks by cloudAccountViewModel.skinPacks.collectAsStateWithLifecycle()
  val activeProfile = (profileState as? CloudProfileUiState.Ready)?.profile
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val snackbarHostState = remember { SnackbarHostState() }
  var pendingZipAfterWebm by remember { mutableStateOf(false) }
  var pendingIconSlot by remember { mutableStateOf(HealthIconSlot.OPP_MAIN) }
  var pendingRatingSlot by remember { mutableStateOf(RatingPopupSlot.SICK) }
  var pendingDigitSlot by remember { mutableStateOf(0) }

  LaunchedEffect(state.statusMessage) {
    val msg = state.statusMessage
    if (msg != null) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearStatusMessage()
    }
  }

  val jsonImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.importPsychJson(it) } },
  )

  val eventsJsonImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.importEventsJson(it) } },
  )

  val audioImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadAudioUri(it) } },
  )

  val noteskinPngLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadNoteskinSpritesheet(it) } },
  )

  val noteskinXmlLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadNoteskinXml(it) } },
  )

  val splashPngLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadSplashSpritesheet(it) } },
  )

  val splashXmlLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadSplashXml(it) } },
  )

  val iconSlotLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadHealthIconSlot(it, pendingIconSlot) } },
  )

  val ratingPngLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadRatingPopupSpritesheet(it) } },
  )

  val ratingXmlLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadRatingPopupXml(it) } },
  )

  val ratingSlotLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadRatingPopupSlot(it, pendingRatingSlot) } },
  )

  val scoreDigitLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadScoreDigitPng(it, pendingDigitSlot) } },
  )

  val statsFontLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadStatsFont(it) } },
  )

  val wallpaperImageLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.loadWallpaperImage(it) } },
  )

  val zipCreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/zip"),
    onResult = { uri: Uri? ->
      pendingZipAfterWebm = false
      uri?.let { viewModel.exportPngZipToUri(it) }
    },
  )

  val webmCreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("video/webm"),
    onResult = { uri: Uri? ->
      if (uri != null) {
        val chainZip = pendingZipAfterWebm
        pendingZipAfterWebm = false
        viewModel.exportWebmToUri(uri) {
          if (chainZip) {
            val safeName = state.chart.songName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
            zipCreateLauncher.launch("${safeName}_frames.zip")
          }
        }
      } else {
        pendingZipAfterWebm = false
      }
    },
  )

  val movCreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("video/quicktime"),
    onResult = { uri: Uri? ->
      pendingZipAfterWebm = false
      uri?.let { viewModel.exportMovToUri(it) }
    },
  )

  val mp4CreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("video/mp4"),
    onResult = { uri: Uri? ->
      pendingZipAfterWebm = false
      uri?.let { viewModel.exportMp4ToUri(it) }
    },
  )

  val gifCreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("image/gif"),
    onResult = { uri: Uri? ->
      pendingZipAfterWebm = false
      uri?.let { viewModel.exportGifToUri(it) }
    },
  )

  val webpCreateLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("image/webp"),
    onResult = { uri: Uri? ->
      pendingZipAfterWebm = false
      uri?.let { viewModel.exportWebpToUri(it) }
    },
  )

  val jsonExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
    onResult = { uri: Uri? -> uri?.let { viewModel.exportPsychJsonToUri(it) } },
  )

  val eventsJsonExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
    onResult = { uri: Uri? -> uri?.let { viewModel.exportEventsJsonToUri(it) } },
  )

  val vsliceMetaImportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument(),
    onResult = { uri: Uri? -> uri?.let { viewModel.importVSliceMetadata(it) } },
  )

  val vsliceMetaExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json"),
    onResult = { uri: Uri? -> uri?.let { viewModel.exportVSliceMetadataToUri(it) } },
  )

  val luaExportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/plain"),
    onResult = { uri: Uri? -> uri?.let { viewModel.exportPsychLuaToUri(it) } },
  )

  fun launchTransparentDownload() {
    val safeName = state.chart.songName.lowercase(Locale.US)
      .replace(Regex("[^a-z0-9]+"), "_")
      .trim('_')
      .ifBlank { "fnf_chart" }
    when (state.exportFormat) {
      ExportFormat.WEBM_ALPHA -> {
        pendingZipAfterWebm = false
        webmCreateLauncher.launch("${safeName}_alpha.webm")
      }
      ExportFormat.MOV_ALPHA -> {
        pendingZipAfterWebm = false
        movCreateLauncher.launch("${safeName}_alpha.mov")
      }
      ExportFormat.GIF_ALPHA -> {
        pendingZipAfterWebm = false
        gifCreateLauncher.launch("${safeName}_alpha.gif")
      }
      ExportFormat.WEBP_ALPHA -> {
        pendingZipAfterWebm = false
        webpCreateLauncher.launch("${safeName}_alpha.webp")
      }
      ExportFormat.MP4 -> {
        pendingZipAfterWebm = false
        mp4CreateLauncher.launch("${safeName}.mp4")
      }
      ExportFormat.PNG_ZIP -> {
        pendingZipAfterWebm = false
        zipCreateLauncher.launch("${safeName}_frames.zip")
      }
      ExportFormat.BOTH -> {
        pendingZipAfterWebm = true
        webmCreateLauncher.launch("${safeName}_alpha.webm")
      }
    }
  }

  Scaffold(
    modifier = modifier
      .fillMaxSize()
      .background(FnfBackground),
    containerColor = FnfBackground,
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .statusBarsPadding()
        .navigationBarsPadding(),
    ) {
      // Classic 2021 FNF Top Header Bar
      TopEditorBar(
        songName = state.chart.songName,
        bpm = state.chart.bpm,
        engineLabel = state.chart.sourceEngine.shortLabel,
        activeCodeHint = accountState.sessionPlainCode?.let { code -> "CODE: ${code.takeLast(4)}" }
          ?: activeProfile?.activeCodeHint?.takeIf { it.isNotBlank() },
        onOpenChangelog = cloudAccountViewModel::openChangelog,
        onOpenAccount = cloudAccountViewModel::openAccountDialog,
        onImportJson = {
          jsonImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        },
        onOpenExport = { viewModel.selectTab(ChartWorkspaceTab.EXPORT) },
      )

      // Adaptive Body: Side-by-side on wide/tablet screens, stacked on phones
      BoxWithConstraints(
        modifier = Modifier
          .fillMaxWidth()
          .weight(1f)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      ) {
        val isWide = maxWidth >= 720.dp

        if (isWide) {
          Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Column(
              modifier = Modifier
                .weight(0.48f)
                .fillMaxHeight(),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              val mp4PreviewBg = if (state.exportFormat == ExportFormat.MP4) {
                Color(
                  if (state.mp4BackgroundMode == Mp4BackgroundMode.CUSTOM) state.mp4CustomColorArgb
                  else state.mp4BackgroundMode.defaultArgb
                )
              } else {
                null
              }
              FnfStageCanvas(
                chart = state.chart,
                events = state.modchartEvents,
                currentTimeMs = state.currentTimeMs,
                downscroll = state.downscroll,
                showOpponent = state.showOpponent,
                showPlayer = state.showPlayer,
                showTransparencyGrid = state.showTransparencyGrid,
                middlescroll = state.middlescroll,
                showHealthBar = state.showHealthBar,
                showSplashes = state.showSplashes,
                noteskin = state.customNoteskin,
                customSplash = state.customSplash,
                customHud = state.customHud,
                windowConfig = state.windowConfig,
                mp4BackgroundPreviewColor = mp4PreviewBg,
                modifier = Modifier.weight(1f),
              )
              TransportBar(
                state = state,
                onPlayPause = viewModel::togglePlayPause,
                onStop = viewModel::stopPlayback,
                onSeek = viewModel::seekToMs,
                onToggleDownscroll = { viewModel.toggleDownscroll(!state.downscroll) },
                onToggleMiddlescroll = { viewModel.toggleMiddlescroll(!state.middlescroll) },
                onToggleHealthBar = { viewModel.toggleHealthBar(!state.showHealthBar) },
                onToggleSplashes = { viewModel.toggleSplashes(!state.showSplashes) },
                onToggleAlphaGrid = viewModel::toggleTransparencyGrid,
              )
            }

            WorkspacePane(
              state = state,
              viewModel = viewModel,
              skinPacks = skinPacks,
              onImportAudio = { audioImportLauncher.launch(arrayOf("audio/*")) },
              onImportVSliceMeta = { vsliceMetaImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
              onImportEventsJson = { eventsJsonImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
              onPickNoteskinPng = { noteskinPngLauncher.launch(arrayOf("image/png", "image/*")) },
              onPickNoteskinXml = { noteskinXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
              onPickSplashPng = { splashPngLauncher.launch(arrayOf("image/png", "image/*")) },
              onPickSplashXml = { splashXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
              onPickIconSlot = { slot ->
                pendingIconSlot = slot
                iconSlotLauncher.launch(arrayOf("image/png", "image/*"))
              },
              onPickRatingSlot = { slot ->
                pendingRatingSlot = slot
                ratingSlotLauncher.launch(arrayOf("image/png", "image/*"))
              },
              onPickScoreDigit = { digit ->
                pendingDigitSlot = digit
                scoreDigitLauncher.launch(arrayOf("image/png", "image/*"))
              },
              onPickRatingPng = { ratingPngLauncher.launch(arrayOf("image/png", "image/*")) },
              onPickRatingXml = { ratingXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
              onPickStatsFont = { statsFontLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*")) },
              onPickWallpaperImage = { wallpaperImageLauncher.launch(arrayOf("image/*")) },
              onSaveSkinPack = { name ->
                viewModel.saveCurrentSkinPack(name) { saved ->
                  cloudAccountViewModel.syncSkinPackMetadata(saved)
                }
              },
              onDeleteSkinPack = { packId ->
                viewModel.deleteSkinPack(packId) {
                  cloudAccountViewModel.deleteCloudSkinPack(packId)
                }
              },
              onDownloadVideo = ::launchTransparentDownload,
              onExportJson = {
                val safe = state.chart.songName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
                val suffix = if (state.exportTargetEngine == FnfEngineFormat.V_SLICE) "-chart.json" else ".json"
                jsonExportLauncher.launch("${safe}$suffix")
              },
              onExportEventsJson = {
                eventsJsonExportLauncher.launch("events.json")
              },
              onExportVSliceMeta = {
                val safe = state.chart.songName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
                vsliceMetaExportLauncher.launch("${safe}-metadata.json")
              },
              onExportLua = {
                val safe = state.chart.songName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
                luaExportLauncher.launch("${safe}_modchart.lua")
              },
              modifier = Modifier
                .weight(0.52f)
                .fillMaxHeight(),
            )
          }
        } else {
          Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val mp4PreviewBgPhone = if (state.exportFormat == ExportFormat.MP4) {
              Color(
                if (state.mp4BackgroundMode == Mp4BackgroundMode.CUSTOM) state.mp4CustomColorArgb
                else state.mp4BackgroundMode.defaultArgb
              )
            } else {
              null
            }
            FnfStageCanvas(
              chart = state.chart,
              events = state.modchartEvents,
              currentTimeMs = state.currentTimeMs,
              downscroll = state.downscroll,
              showOpponent = state.showOpponent,
              showPlayer = state.showPlayer,
              showTransparencyGrid = state.showTransparencyGrid,
              middlescroll = state.middlescroll,
              showHealthBar = state.showHealthBar,
              showSplashes = state.showSplashes,
              noteskin = state.customNoteskin,
              customSplash = state.customSplash,
              customHud = state.customHud,
              windowConfig = state.windowConfig,
              mp4BackgroundPreviewColor = mp4PreviewBgPhone,
              modifier = Modifier
                .fillMaxWidth()
                .height(210.dp),
            )

            TransportBar(
              state = state,
              onPlayPause = viewModel::togglePlayPause,
              onStop = viewModel::stopPlayback,
              onSeek = viewModel::seekToMs,
              onToggleDownscroll = { viewModel.toggleDownscroll(!state.downscroll) },
              onToggleMiddlescroll = { viewModel.toggleMiddlescroll(!state.middlescroll) },
              onToggleHealthBar = { viewModel.toggleHealthBar(!state.showHealthBar) },
              onToggleSplashes = { viewModel.toggleSplashes(!state.showSplashes) },
              onToggleAlphaGrid = viewModel::toggleTransparencyGrid,
            )

            WorkspacePane(
              state = state,
              viewModel = viewModel,
              skinPacks = skinPacks,
              onImportAudio = { audioImportLauncher.launch(arrayOf("audio/*")) },
              onImportVSliceMeta = { vsliceMetaImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
              onImportEventsJson = { eventsJsonImportLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
              onPickNoteskinPng = { noteskinPngLauncher.launch(arrayOf("image/png", "image/*")) },
              onPickNoteskinXml = { noteskinXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
              onPickSplashPng = { splashPngLauncher.launch(arrayOf("image/png", "image/*")) },
              onPickSplashXml = { splashXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
              onPickIconSlot = { slot ->
                pendingIconSlot = slot
                iconSlotLauncher.launch(arrayOf("image/png", "image/*"))
              },
              onPickRatingSlot = { slot ->
                pendingRatingSlot = slot
                ratingSlotLauncher.launch(arrayOf("image/png", "image/*"))
              },
              onPickScoreDigit = { digit ->
                pendingDigitSlot = digit
                scoreDigitLauncher.launch(arrayOf("image/png", "image/*"))
              },
              onPickRatingPng = { ratingPngLauncher.launch(arrayOf("image/png", "image/*")) },
              onPickRatingXml = { ratingXmlLauncher.launch(arrayOf("text/xml", "application/xml", "*/*")) },
              onPickStatsFont = { statsFontLauncher.launch(arrayOf("font/ttf", "font/otf", "application/x-font-ttf", "application/octet-stream", "*/*")) },
              onPickWallpaperImage = { wallpaperImageLauncher.launch(arrayOf("image/*")) },
              onSaveSkinPack = { name ->
                viewModel.saveCurrentSkinPack(name) { saved ->
                  cloudAccountViewModel.syncSkinPackMetadata(saved)
                }
              },
              onDeleteSkinPack = { packId ->
                viewModel.deleteSkinPack(packId) {
                  cloudAccountViewModel.deleteCloudSkinPack(packId)
                }
              },
              onDownloadVideo = ::launchTransparentDownload,
              onExportJson = {
                val safe = state.chart.songName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
                val suffix = if (state.exportTargetEngine == FnfEngineFormat.V_SLICE) "-chart.json" else ".json"
                jsonExportLauncher.launch("${safe}$suffix")
              },
              onExportEventsJson = {
                eventsJsonExportLauncher.launch("events.json")
              },
              onExportVSliceMeta = {
                val safe = state.chart.songName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
                vsliceMetaExportLauncher.launch("${safe}-metadata.json")
              },
              onExportLua = {
                val safe = state.chart.songName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
                luaExportLauncher.launch("${safe}_modchart.lua")
              },
              modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            )
          }
        }
      }
    }
  }

  if (accountState.showChangelog) {
    ChangelogV010Dialog(onDismiss = cloudAccountViewModel::dismissChangelog)
  }

  if (accountState.showAccountDialog) {
    AccountSecretCodeDialog(
      accountState = accountState,
      activeProfile = activeProfile,
      onSignUpGenerateCode = {
        cloudAccountViewModel.signUpGenerateNewCode(
          snapshot = viewModel.exportWorkspaceSnapshot(),
          activeSkinPackId = state.activeSkinPackId,
        )
      },
      onLoginWithCode = { code ->
        cloudAccountViewModel.loginWithCode(code) { loaded ->
          viewModel.applyWorkspaceSnapshot(loaded)
        }
      },
      onSaveNow = {
        cloudAccountViewModel.saveWorkspaceNow(
          snapshot = viewModel.exportWorkspaceSnapshot(),
          activeProfile = activeProfile,
        )
      },
      onContinueAsGuest = cloudAccountViewModel::continueAsGuest,
      onLinkGoogleCloud = {
        onGoogleSignInClicked(
          context = context,
          credentialManager = credentialManager,
          onAuthSuccess = {
            val uid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
            cloudAccountViewModel.updateAuthUid(uid)
          },
          onAuthError = {},
          scope = scope,
        )
      },
      onDismiss = cloudAccountViewModel::closeAccountDialog,
      onSignOut = {
        cloudAccountViewModel.closeAccountDialog()
        onSignOut()
      },
    )
  }
}

@Composable
private fun TopEditorBar(
  songName: String,
  bpm: Float,
  engineLabel: String,
  activeCodeHint: String?,
  onOpenChangelog: () -> Unit,
  onOpenAccount: () -> Unit,
  onImportJson: () -> Unit,
  onOpenExport: () -> Unit,
) {
  Surface(
    color = FnfSurface,
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfBorder),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = "FUNKINCHART 2021",
          style = MaterialTheme.typography.titleMedium,
          color = FnfMagenta,
        )
        Text(
          text = "${songName.uppercase()} | ${bpm.toInt()} BPM | ${engineLabel.uppercase()}",
          style = MaterialTheme.typography.labelSmall,
          color = FnfCyan,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        OutlinedButton(
          onClick = onOpenChangelog,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("open_changelog_button"),
        ) {
          Icon(Icons.Default.NewReleases, contentDescription = "v0.10 Changelog", tint = FnfYellow, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("v0.10", color = FnfYellow, style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
          onClick = onOpenAccount,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("open_account_code_button"),
        ) {
          Icon(Icons.Default.Key, contentDescription = "Account Code Sync", tint = FnfCyan, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text(activeCodeHint ?: "Guest", color = FnfCyan, style = MaterialTheme.typography.labelMedium)
        }
        OutlinedButton(
          onClick = onImportJson,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("import_psych_json_button"),
        ) {
          Icon(Icons.Default.FileOpen, contentDescription = "Import Psych JSON", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Import .json", style = MaterialTheme.typography.labelMedium)
        }
        Button(
          onClick = onOpenExport,
          colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("top_export_button"),
        ) {
          Icon(Icons.Default.Download, contentDescription = "Open Export", modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(4.dp))
          Text("Export", style = MaterialTheme.typography.labelMedium)
        }
      }
    }
  }
}

@Composable
private fun TransportBar(
  state: EditorUiState,
  onPlayPause: () -> Unit,
  onStop: () -> Unit,
  onSeek: (Double) -> Unit,
  onToggleDownscroll: () -> Unit,
  onToggleMiddlescroll: () -> Unit,
  onToggleHealthBar: () -> Unit,
  onToggleSplashes: () -> Unit,
  onToggleAlphaGrid: () -> Unit,
) {
  val totalMs = state.chart.totalDurationMs().coerceAtLeast(1000.0)
  val curStep = floor(state.chart.timeToStep(state.currentTimeMs)).toInt().coerceAtLeast(0)
  val curBeat = curStep / 4

  Surface(
    color = FnfSurface,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          IconButton(
            onClick = onPlayPause,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("play_pause_button"),
          ) {
            Icon(
              imageVector = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
              contentDescription = if (state.isPlaying) "Pause chart" else "Play chart",
              tint = FnfCyan,
            )
          }
          IconButton(
            onClick = onStop,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("stop_button"),
          ) {
            Icon(
              imageVector = Icons.Default.Stop,
              contentDescription = "Stop and rewind",
              tint = FnfTextPrimary,
            )
          }
          Text(
            text = String.format(
              Locale.US,
              "ST %03d | BT %02d | %.1fs",
              curStep,
              curBeat,
              state.currentTimeMs / 1000.0,
            ),
            style = MaterialTheme.typography.labelMedium,
            color = FnfYellow,
          )
        }

        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          FilterChip(
            selected = state.downscroll,
            onClick = onToggleDownscroll,
            label = { Text("Down", style = MaterialTheme.typography.labelSmall) },
            leadingIcon = {
              Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(14.dp))
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfCyan,
              selectedLabelColor = FnfBackground,
            ),
            modifier = Modifier.testTag("downscroll_chip"),
          )
          FilterChip(
            selected = state.middlescroll,
            onClick = onToggleMiddlescroll,
            label = { Text("Mid", style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfCyan,
              selectedLabelColor = FnfBackground,
            ),
            modifier = Modifier.testTag("middlescroll_chip"),
          )
          FilterChip(
            selected = state.showHealthBar,
            onClick = onToggleHealthBar,
            label = { Text("HP", style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfMagenta,
              selectedLabelColor = FnfTextPrimary,
            ),
            modifier = Modifier.testTag("health_bar_chip"),
          )
          FilterChip(
            selected = state.showSplashes,
            onClick = onToggleSplashes,
            label = { Text("Splash", style = MaterialTheme.typography.labelSmall) },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfCyan,
              selectedLabelColor = FnfBackground,
            ),
            modifier = Modifier.testTag("splashes_chip"),
          )
          FilterChip(
            selected = state.showTransparencyGrid,
            onClick = onToggleAlphaGrid,
            label = { Text("Alpha", style = MaterialTheme.typography.labelSmall) },
            leadingIcon = {
              Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(14.dp))
            },
            colors = FilterChipDefaults.filterChipColors(
              selectedContainerColor = FnfMagenta,
              selectedLabelColor = FnfTextPrimary,
            ),
            modifier = Modifier.testTag("alpha_grid_chip"),
          )
        }
      }

      Slider(
        value = state.currentTimeMs.toFloat().coerceIn(0f, totalMs.toFloat()),
        onValueChange = { onSeek(it.toDouble()) },
        valueRange = 0f..totalMs.toFloat(),
        colors = SliderDefaults.colors(
          thumbColor = FnfCyan,
          activeTrackColor = FnfMagenta,
          inactiveTrackColor = FnfPanelElevated,
        ),
        modifier = Modifier.fillMaxWidth().height(26.dp).testTag("playback_scrubber"),
      )
    }
  }
}

@Composable
private fun WorkspacePane(
  state: EditorUiState,
  viewModel: ChartEditorViewModel,
  skinPacks: List<CustomSkinPack>,
  onImportAudio: () -> Unit,
  onImportVSliceMeta: () -> Unit,
  onImportEventsJson: () -> Unit,
  onPickNoteskinPng: () -> Unit,
  onPickNoteskinXml: () -> Unit,
  onPickSplashPng: () -> Unit,
  onPickSplashXml: () -> Unit,
  onPickIconSlot: (HealthIconSlot) -> Unit,
  onPickRatingSlot: (RatingPopupSlot) -> Unit,
  onPickScoreDigit: (Int) -> Unit,
  onPickRatingPng: () -> Unit,
  onPickRatingXml: () -> Unit,
  onPickStatsFont: () -> Unit,
  onPickWallpaperImage: () -> Unit,
  onSaveSkinPack: (String) -> Unit,
  onDeleteSkinPack: (String) -> Unit,
  onDownloadVideo: () -> Unit,
  onExportJson: () -> Unit,
  onExportEventsJson: () -> Unit,
  onExportVSliceMeta: () -> Unit,
  onExportLua: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .border(2.dp, FnfBorder, RoundedCornerShape(8.dp))
      .background(FnfSurface, RoundedCornerShape(8.dp)),
  ) {
    val tabs = ChartWorkspaceTab.entries
    val selectedIdx = tabs.indexOf(state.selectedTab).coerceAtLeast(0)

    ScrollableTabRow(
      selectedTabIndex = selectedIdx,
      containerColor = FnfPanelElevated,
      contentColor = FnfTextPrimary,
      edgePadding = 4.dp,
      indicator = { tabPositions ->
        TabRowDefaults.SecondaryIndicator(
          modifier = Modifier.tabIndicatorOffset(tabPositions[selectedIdx]),
          color = FnfMagenta,
          height = 3.dp,
        )
      },
    ) {
      tabs.forEach { tab ->
        Tab(
          selected = state.selectedTab == tab,
          onClick = { viewModel.selectTab(tab) },
          text = {
            Text(
              text = tab.label,
              style = MaterialTheme.typography.labelSmall,
              maxLines = 1,
              color = if (state.selectedTab == tab) FnfCyan else FnfTextMuted,
            )
          },
          modifier = Modifier.testTag("workspace_tab_${tab.name.lowercase()}"),
        )
      }
    }

    when (state.selectedTab) {
      ChartWorkspaceTab.GRID -> ChartGridPanel(
        chart = state.chart,
        selectedSectionIndex = state.selectedSectionIndex,
        currentTimeMs = state.currentTimeMs,
        activeNoteType = state.activeNoteType,
        selectedNoteId = state.selectedNoteId,
        onSelectSection = viewModel::selectSection,
        onAddSection = viewModel::addSection,
        onSelectNoteType = viewModel::selectNoteType,
        onToggleCellNote = viewModel::toggleCellNote,
        onAdjustSelectedSustain = viewModel::adjustSelectedSustain,
        onDeleteSelectedNote = viewModel::deleteSelectedNote,
        modifier = Modifier.weight(1f),
      )

      ChartWorkspaceTab.MODCHART -> ModchartPanel(
        events = state.modchartEvents,
        selectedEventId = state.selectedEventId,
        currentStep = state.chart.timeToStep(state.currentTimeMs),
        onSelectEvent = viewModel::selectModchartEvent,
        onAddBlankEvent = viewModel::addBlankModchartEvent,
        onAddPreset = viewModel::addModchartPreset,
        onUpdateEvent = viewModel::updateModchartEvent,
        onDeleteEvent = viewModel::deleteModchartEvent,
        modifier = Modifier.weight(1f),
      )

      ChartWorkspaceTab.WINDOWS -> WindowsPanel(
        windowConfig = state.windowConfig,
        currentStep = floor(state.chart.timeToStep(state.currentTimeMs)).toInt().coerceAtLeast(0),
        onUpdateWindow = viewModel::updateWindowConfig,
        onPickWallpaperImage = onPickWallpaperImage,
        onClearWallpaperImage = viewModel::clearWallpaperImage,
        onResetWindow = viewModel::resetWindowConfig,
        onAddWindowEventPreset = viewModel::addSongEventPreset,
        modifier = Modifier.weight(1f),
      )

      ChartWorkspaceTab.EVENTS -> EventsPanel(
        chart = state.chart,
        currentTimeMs = state.currentTimeMs,
        selectedSongEventId = state.selectedSongEventId,
        onSelectEvent = viewModel::selectSongEvent,
        onAddPreset = viewModel::addSongEventPreset,
        onAddBlank = viewModel::addBlankSongEvent,
        onImportEventsJson = onImportEventsJson,
        onUpdateEvent = viewModel::updateSongEvent,
        onDeleteEvent = viewModel::deleteSongEvent,
        modifier = Modifier.weight(1f),
      )

      ChartWorkspaceTab.NOTESKIN -> NoteskinPanel(
        noteskin = state.customNoteskin,
        customSplash = state.customSplash,
        customHud = state.customHud,
        skinPacks = skinPacks,
        activeSkinPackId = state.activeSkinPackId,
        onPickSpritesheet = onPickNoteskinPng,
        onPickXml = onPickNoteskinXml,
        onSelectEnginePreset = viewModel::selectNoteskinEnginePreset,
        onToggleEnabled = viewModel::toggleCustomNoteskinEnabled,
        onClearNoteskin = viewModel::clearCustomNoteskin,
        onPickSplashPng = onPickSplashPng,
        onPickSplashXml = onPickSplashXml,
        onToggleSplashEnabled = viewModel::toggleCustomSplashEnabled,
        onClearSplash = viewModel::clearCustomSplash,
        onPickIconSlot = onPickIconSlot,
        onClearIconSlot = viewModel::clearHealthIconSlot,
        onPickRatingSlot = onPickRatingSlot,
        onClearRatingSlot = viewModel::clearRatingPopupSlot,
        onPickScoreDigit = onPickScoreDigit,
        onClearScoreDigit = viewModel::clearScoreDigitPng,
        onPickRatingPng = onPickRatingPng,
        onPickRatingXml = onPickRatingXml,
        onToggleRatingPopupEnabled = viewModel::toggleRatingPopupEnabled,
        onClearRatingPopup = viewModel::clearRatingPopup,
        onPickStatsFont = onPickStatsFont,
        onClearStatsFont = viewModel::clearStatsFont,
        onSaveSkinPack = onSaveSkinPack,
        onApplySkinPack = viewModel::applySkinPack,
        onDeleteSkinPack = onDeleteSkinPack,
        onUpdateHudConfig = viewModel::updateHudConfig,
        modifier = Modifier.weight(1f),
      )

      ChartWorkspaceTab.SECTION -> SectionPanel(
        chart = state.chart,
        selectedSectionIndex = state.selectedSectionIndex,
        onToggleMustHit = viewModel::toggleMustHitSection,
        onToggleAltAnim = viewModel::toggleAltAnimSection,
        onToggleChangeBpm = viewModel::updateSectionBpm,
        onCopyPreviousSection = viewModel::copyPreviousSection,
        onSwapSectionSides = viewModel::swapSectionSides,
        onClearSectionNotes = viewModel::clearSectionNotes,
        onAddSection = viewModel::addSection,
        onDeleteSection = viewModel::deleteCurrentSection,
        modifier = Modifier.weight(1f),
      )

      ChartWorkspaceTab.SONG -> SongPanel(
        chart = state.chart,
        audioFileName = state.audioFileName,
        metronomeEnabled = state.metronomeEnabled,
        hasVSliceMetadata = state.hasVSliceMetadata,
        onUpdateSongName = viewModel::updateSongName,
        onUpdateBpm = viewModel::updateBaseBpm,
        onUpdateSpeed = viewModel::updateScrollSpeed,
        onToggleMetronome = viewModel::toggleMetronome,
        onPickAudio = onImportAudio,
        onClearAudio = viewModel::clearAudio,
        onPickVSliceMetadata = onImportVSliceMeta,
        onSelectVSliceDifficulty = viewModel::switchVSliceDifficulty,
        onLoadStarterBundle = viewModel::loadStarterBundle,
        modifier = Modifier.weight(1f),
      )

      ChartWorkspaceTab.EXPORT -> ExportPanel(
        format = state.exportFormat,
        resolution = state.exportResolution,
        fps = state.exportFps,
        rangeMode = state.exportRangeMode,
        targetEngine = state.exportTargetEngine,
        mp4BackgroundMode = state.mp4BackgroundMode,
        mp4CustomColorArgb = state.mp4CustomColorArgb,
        showOpponent = state.showOpponent,
        showPlayer = state.showPlayer,
        downscroll = state.downscroll,
        middlescroll = state.middlescroll,
        showHealthBar = state.showHealthBar,
        showSplashes = state.showSplashes,
        exportState = state.exportState,
        onSelectFormat = viewModel::selectExportFormat,
        onSelectResolution = viewModel::selectExportResolution,
        onSelectFps = viewModel::selectExportFps,
        onSelectRangeMode = viewModel::selectExportRangeMode,
        onSelectTargetEngine = viewModel::selectExportTargetEngine,
        onSelectMp4BackgroundMode = viewModel::selectMp4BackgroundMode,
        onUpdateMp4CustomColor = viewModel::updateMp4CustomColor,
        onToggleOpponent = viewModel::toggleShowOpponent,
        onTogglePlayer = viewModel::toggleShowPlayer,
        onToggleDownscroll = viewModel::toggleDownscroll,
        onToggleMiddlescroll = viewModel::toggleMiddlescroll,
        onToggleHealthBar = viewModel::toggleHealthBar,
        onToggleSplashes = viewModel::toggleSplashes,
        onDownloadVideo = onDownloadVideo,
        onCancelExport = viewModel::cancelExport,
        onExportJson = onExportJson,
        onExportEventsJson = onExportEventsJson,
        onExportVSliceMetadata = onExportVSliceMeta,
        onExportLua = onExportLua,
        modifier = Modifier.weight(1f),
      )
    }
  }
}
