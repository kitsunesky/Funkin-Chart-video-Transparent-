package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FunkinChartScreen
import com.example.ui.components.AuthScreen
import com.example.ui.components.signOutWithCredentialClear
import com.example.ui.theme.FunkinChartTheme
import com.example.viewmodel.ChartEditorViewModel
import com.example.viewmodel.CloudAccountViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      FunkinChartTheme {
        AppContent()
      }
    }
  }
}

@Composable
private fun AppContent() {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
  var enteredStudio by remember { mutableStateOf(Firebase.auth.currentUser != null) }

  DisposableEffect(Unit) {
    val listener = FirebaseAuth.AuthStateListener { auth ->
      currentUser = auth.currentUser
      if (auth.currentUser != null) {
        enteredStudio = true
      }
    }
    Firebase.auth.addAuthStateListener(listener)
    onDispose { Firebase.auth.removeAuthStateListener(listener) }
  }

  val editorViewModel: ChartEditorViewModel = viewModel()
  val cloudAccountViewModel: CloudAccountViewModel = viewModel(
    factory = CloudAccountViewModel.provideFactory(currentUser?.uid.orEmpty(), context),
  )

  LaunchedEffect(currentUser?.uid) {
    cloudAccountViewModel.updateAuthUid(currentUser?.uid.orEmpty())
  }

  if (currentUser == null && !enteredStudio) {
    AuthScreen(
      initialSnapshot = editorViewModel.exportWorkspaceSnapshot(),
      onContinueAsGuest = {
        cloudAccountViewModel.continueAsGuest()
        enteredStudio = true
      },
      onSignUpWithCodeComplete = { generatedCode ->
        cloudAccountViewModel.setSessionPlainCode(generatedCode)
        enteredStudio = true
      },
      onLoginWithCodeComplete = { code, restoredSnapshot ->
        editorViewModel.applyWorkspaceSnapshot(restoredSnapshot)
        cloudAccountViewModel.setSessionPlainCode(code)
        enteredStudio = true
      },
      onAuthSuccess = {
        currentUser = Firebase.auth.currentUser
        enteredStudio = true
      },
    )
  } else {
    FunkinChartScreen(
      viewModel = editorViewModel,
      cloudAccountViewModel = cloudAccountViewModel,
      onSignOut = {
        signOutWithCredentialClear(context = context, scope = scope) {
          currentUser = null
        }
      },
    )
  }
}
