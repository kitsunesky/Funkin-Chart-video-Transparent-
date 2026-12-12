package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.AccountProfileDoc
import com.example.data.FirestoreSyncRepository
import com.example.data.SecretCodeUtil
import com.example.data.WorkspaceSnapshot
import com.example.ui.theme.FnfBackground
import com.example.ui.theme.FnfBorder
import com.example.ui.theme.FnfCyan
import com.example.ui.theme.FnfLime
import com.example.ui.theme.FnfMagenta
import com.example.ui.theme.FnfRed
import com.example.ui.theme.FnfSurface
import com.example.ui.theme.FnfSurfaceVariant
import com.example.ui.theme.FnfTextMuted
import com.example.ui.theme.FnfTextPrimary
import com.example.ui.theme.FnfYellow
import com.example.viewmodel.AccountUiState
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private tailrec fun Context?.findActivity(): Activity? = when (this) {
  is Activity -> this
  is ContextWrapper -> baseContext.findActivity()
  else -> null
}

fun attemptAutoSignIn(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onUnauthenticated: () -> Unit,
  scope: CoroutineScope,
) {
  if (Firebase.auth.currentUser != null) {
    onAuthSuccess()
    return
  }
  val activity = context.findActivity() ?: run {
    onUnauthenticated()
    return
  }
  val clientId = try {
    context.getString(R.string.default_web_client_id)
  } catch (_: Exception) {
    onUnauthenticated()
    return
  }
  val googleIdOption = GetGoogleIdOption.Builder()
    .setFilterByAuthorizedAccounts(true)
    .setServerClientId(clientId)
    .setAutoSelectEnabled(true)
    .build()
  val request = GetCredentialRequest.Builder()
    .addCredentialOption(googleIdOption)
    .build()

  scope.launch {
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onUnauthenticated()
      }
    } catch (e: CancellationException) {
      throw e
    } catch (_: Exception) {
      onUnauthenticated()
    }
  }
}

fun onGoogleSignInClicked(
  context: Context,
  credentialManager: CredentialManager,
  onAuthSuccess: () -> Unit,
  onAuthError: (String) -> Unit,
  scope: CoroutineScope,
  onAuthCancelled: () -> Unit = {},
) {
  val activity = context.findActivity() ?: run {
    onAuthError("Unable to launch Google Sign-In without an Activity context")
    return
  }
  val clientId = try {
    context.getString(R.string.default_web_client_id)
  } catch (_: Exception) {
    onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
    return
  }
  val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
  val request = GetCredentialRequest.Builder()
    .addCredentialOption(signInOption)
    .build()

  scope.launch {
    try {
      val cred = credentialManager.getCredential(activity, request).credential
      if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
        onAuthSuccess()
      } else {
        onAuthError("Unexpected credential type returned by Google Sign-In")
      }
    } catch (e: GetCredentialCancellationException) {
      Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
      onAuthCancelled()
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Log.e("Auth", "Google Sign-In failed", e)
      onAuthError(e.localizedMessage ?: "Sign in failed")
    }
  }
}

fun signOutWithCredentialClear(
  context: Context,
  scope: CoroutineScope,
  onSignOutComplete: () -> Unit = {},
) {
  val credentialManager = CredentialManager.create(context)
  scope.launch {
    withContext(NonCancellable) {
      try {
        credentialManager.clearCredentialState(ClearCredentialStateRequest())
      } catch (e: Exception) {
        Log.w("Auth", "Failed to clear credential state: ${e.message}")
      } finally {
        Firebase.auth.signOut()
        onSignOutComplete()
      }
    }
  }
}

@Composable
fun AuthScreen(
  initialSnapshot: WorkspaceSnapshot,
  onContinueAsGuest: () -> Unit,
  onSignUpWithCodeComplete: (generatedCode: String) -> Unit,
  onLoginWithCodeComplete: (code: String, snapshot: WorkspaceSnapshot) -> Unit,
  onAuthSuccess: () -> Unit,
) {
  val context = LocalContext.current
  val clipboardManager = LocalClipboardManager.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }
  val repository = remember(context) { FirestoreSyncRepository(context.applicationContext) }

  var isLoading by remember { mutableStateOf(false) }
  var errorText by remember { mutableStateOf<String?>(null) }
  var generatedCode by remember { mutableStateOf<String?>(null) }
  var copiedToast by remember { mutableStateOf(false) }
  var loginInput by remember { mutableStateOf("") }
  var cooldownMs by remember { mutableStateOf(repository.remainingCodeGenCooldownMs()) }

  LaunchedEffect(Unit) {
    attemptAutoSignIn(
      context = context,
      credentialManager = credentialManager,
      onAuthSuccess = onAuthSuccess,
      onUnauthenticated = {},
      scope = scope,
    )
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .background(FnfBackground)
      .statusBarsPadding()
      .navigationBarsPadding()
      .padding(16.dp),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      color = FnfSurface,
      shape = RoundedCornerShape(14.dp),
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 480.dp)
        .border(2.dp, FnfMagenta, RoundedCornerShape(14.dp)),
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Text(
          text = "FUNKINCHART 2021  |  v0.10",
          style = MaterialTheme.typography.titleLarge,
          color = FnfMagenta,
        )
        Text(
          text = "Sign up or log in with a random secret code (optional), or jump right in as a guest.",
          style = MaterialTheme.typography.bodyMedium,
          color = FnfTextPrimary,
        )

        // Continue as Guest (Primary 1-tap optional entry)
        Button(
          onClick = onContinueAsGuest,
          enabled = !isLoading,
          colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .minimumInteractiveComponentSize()
            .testTag("continue_as_guest_button"),
        ) {
          Icon(Icons.Default.Person, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(
            text = "Continue as Guest",
            color = FnfBackground,
            style = MaterialTheme.typography.labelLarge,
          )
        }

        HorizontalDivider(color = FnfBorder)

        // Optional Sign Up (Generates Random Secret Code - 1 every 3 days, No Email/Password)
        Text("SIGN UP (OPTIONAL — ONCE EVERY 3 DAYS)", style = MaterialTheme.typography.labelSmall, color = FnfMagenta)
        if (generatedCode == null) {
          if (cooldownMs > 0L) {
            Surface(
              color = FnfSurfaceVariant,
              shape = RoundedCornerShape(8.dp),
              modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, FnfYellow.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
            ) {
              Text(
                text = "Random code limit: Next code available in ${SecretCodeUtil.formatCooldown(cooldownMs)}. Log in with your saved code or continue as guest.",
                style = MaterialTheme.typography.bodySmall,
                color = FnfYellow,
                modifier = Modifier.padding(10.dp).testTag("entry_signup_cooldown_text"),
              )
            }
          }
          Button(
            onClick = {
              errorText = null
              isLoading = true
              scope.launch {
                repository.signUpWithNewCode(initialSnapshot).fold(
                  onSuccess = { code ->
                    isLoading = false
                    generatedCode = code
                    copiedToast = false
                    cooldownMs = repository.remainingCodeGenCooldownMs()
                  },
                  onFailure = { err ->
                    isLoading = false
                    cooldownMs = repository.remainingCodeGenCooldownMs()
                    errorText = err.localizedMessage ?: "Failed to create account code"
                  },
                )
              }
            },
            enabled = !isLoading && cooldownMs <= 0L,
            colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("entry_signup_generate_code_button"),
          ) {
            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
              text = if (cooldownMs > 0L) {
                "Cooldown (${SecretCodeUtil.formatCooldown(cooldownMs)})"
              } else {
                "Sign Up: Generate Random Code"
              },
              style = MaterialTheme.typography.labelMedium,
            )
          }
        } else {
          val activeNewCode = generatedCode ?: ""
          Surface(
            color = FnfRed.copy(alpha = 0.14f),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.5.dp, FnfRed, RoundedCornerShape(8.dp)),
          ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Warning, contentDescription = "Do not share warning", tint = FnfYellow, modifier = Modifier.size(18.dp))
                Text("YOUR NEW ACCESS CODE (DO NOT SHARE)", style = MaterialTheme.typography.labelSmall, color = FnfRed, fontWeight = FontWeight.Bold)
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = activeNewCode,
                  style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                  color = FnfYellow,
                  modifier = Modifier.weight(1f).testTag("entry_generated_code_text"),
                )
                IconButton(
                  onClick = {
                    clipboardManager.setText(AnnotatedString(activeNewCode))
                    copiedToast = true
                  },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("entry_copy_generated_code_button"),
                ) {
                  Icon(Icons.Default.ContentCopy, contentDescription = "Copy access code", tint = FnfCyan)
                }
              }
              if (copiedToast) {
                Text("Copied! Save this code privately so you can log back in.", style = MaterialTheme.typography.labelSmall, color = FnfLime)
              }
              Button(
                onClick = { onSignUpWithCodeComplete(activeNewCode) },
                colors = ButtonDefaults.buttonColors(containerColor = FnfLime),
                modifier = Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .testTag("enter_with_generated_code_button"),
              ) {
                Text("Enter Studio with This Code", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
              }
            }
          }
        }

        // Optional Log In with Existing Code
        Text("LOG IN WITH CODE (OPTIONAL)", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
        OutlinedTextField(
          value = loginInput,
          onValueChange = { loginInput = it.uppercase() },
          label = { Text("Enter Access Code (FC-XXXX-XXXX-XXXX)") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FnfCyan,
            unfocusedBorderColor = FnfBorder,
            focusedTextColor = FnfTextPrimary,
            unfocusedTextColor = FnfTextPrimary,
            focusedLabelColor = FnfCyan,
            unfocusedLabelColor = FnfTextMuted,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("entry_login_code_input"),
        )
        OutlinedButton(
          onClick = {
            errorText = null
            isLoading = true
            scope.launch {
              repository.loginWithAccessCode(loginInput).fold(
                onSuccess = { loaded ->
                  isLoading = false
                  onLoginWithCodeComplete(loginInput.trim().uppercase(), loaded)
                },
                onFailure = { err ->
                  isLoading = false
                  errorText = err.localizedMessage ?: "Could not log in with that code"
                },
              )
            }
          },
          enabled = !isLoading && loginInput.trim().length >= 6,
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("entry_login_code_button"),
        ) {
          Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Log In with Code", style = MaterialTheme.typography.labelMedium)
        }

        if (errorText != null) {
          Text(
            text = errorText ?: "",
            style = MaterialTheme.typography.bodySmall,
            color = FnfRed,
            modifier = Modifier.testTag("auth_error_text"),
          )
        }

        if (isLoading) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = FnfCyan, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Working...", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
          }
        }

        HorizontalDivider(color = FnfBorder)

        // Optional Google Cloud Sync
        OutlinedButton(
          onClick = {
            errorText = null
            isLoading = true
            onGoogleSignInClicked(
              context = context,
              credentialManager = credentialManager,
              onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
              },
              onAuthError = { msg ->
                isLoading = false
                errorText = msg
              },
              scope = scope,
              onAuthCancelled = { isLoading = false },
            )
          },
          enabled = !isLoading,
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("google_sign_in_button"),
        ) {
          Text(
            text = "Optional: Sign in with Google (Cloud Sync)",
            color = FnfTextMuted,
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
    }
  }
}

@Composable
fun ChangelogV010Dialog(
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = FnfSurface,
    titleContentColor = FnfCyan,
    textContentColor = FnfTextPrimary,
    icon = {
      Icon(Icons.Default.NewReleases, contentDescription = "v0.10 Release Notes", tint = FnfYellow)
    },
    title = {
      Text("What's New in FunkinChart v0.10", style = MaterialTheme.typography.titleMedium)
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        ChangelogItem(
          title = "1. Health Drain Editor",
          body = "Tune player HP gain per hit, hold gain bonus, opponent hit/hold drain, opponent drain floor, starting HP, miss penalty, or disable health drain completely.",
        )
        ChangelogItem(
          title = "2. Secret Access Code Account or Guest Mode",
          body = "Sign up to generate a random FC-XXXX-XXXX-XXXX code, log in with just your code (no email or password), or continue as a guest anytime. Keep your code private.",
        )
        ChangelogItem(
          title = "3. Custom Stats Font",
          body = "Switch between built-in fonts or load a .ttf / .otf font file for the score readout, misses, accuracy, and time bar with custom size scale and color.",
        )
        ChangelogItem(
          title = "4. Custom Skin Pack Collection",
          body = "Bundle Noteskins, Note Splashes, Rating Popups, and 0-9 Digits into named collections with built-in Neon/Retro packs plus 1-tap apply and save.",
        )
        ChangelogItem(
          title = "5. Startup Changelog",
          body = "Review v0.10 updates automatically on open or anytime via the v0.10 badge in the top bar.",
        )
      }
    },
    confirmButton = {
      Button(
        onClick = onDismiss,
        colors = ButtonDefaults.buttonColors(containerColor = FnfCyan),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("dismiss_changelog_button"),
      ) {
        Text("Got It", color = FnfBackground, style = MaterialTheme.typography.labelLarge)
      }
    },
  )
}

@Composable
private fun ChangelogItem(title: String, body: String) {
  Surface(
    color = FnfSurfaceVariant,
    shape = RoundedCornerShape(8.dp),
    modifier = Modifier
      .fillMaxWidth()
      .border(1.dp, FnfBorder, RoundedCornerShape(8.dp)),
  ) {
    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Text(title, style = MaterialTheme.typography.labelMedium, color = FnfYellow)
      Text(body, style = MaterialTheme.typography.bodySmall, color = FnfTextMuted)
    }
  }
}

@Composable
fun AccountSecretCodeDialog(
  accountState: AccountUiState,
  activeProfile: AccountProfileDoc?,
  onSignUpGenerateCode: () -> Unit,
  onLoginWithCode: (String) -> Unit,
  onSaveNow: () -> Unit,
  onContinueAsGuest: () -> Unit,
  onLinkGoogleCloud: () -> Unit,
  onDismiss: () -> Unit,
  onSignOut: () -> Unit,
) {
  val clipboardManager = LocalClipboardManager.current
  var loginInput by remember { mutableStateOf("") }
  var revealCode by remember { mutableStateOf(true) }
  var copiedToast by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = FnfSurface,
    titleContentColor = FnfMagenta,
    textContentColor = FnfTextPrimary,
    icon = {
      Icon(Icons.Default.Key, contentDescription = "Secret Code Account", tint = FnfCyan)
    },
    title = {
      Text(
        text = if (accountState.sessionPlainCode != null || activeProfile?.activeCodeHash?.length == 64) {
          "Account (Access Code)"
        } else {
          "Guest Mode & Access Code"
        },
        style = MaterialTheme.typography.titleMedium,
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        // Explicit DO NOT SHARE warning banner
        Surface(
          color = FnfRed.copy(alpha = 0.14f),
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.5.dp, FnfRed, RoundedCornerShape(8.dp)),
        ) {
          Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(Icons.Default.Warning, contentDescription = "Security Warning", tint = FnfYellow, modifier = Modifier.size(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                text = "DO NOT SHARE THIS CODE",
                style = MaterialTheme.typography.labelMedium,
                color = FnfRed,
                fontWeight = FontWeight.Bold,
              )
              Text(
                text = "Sign up and log in are optional. No email or password is required—anyone with your code can load or overwrite your saved workspace data.",
                style = MaterialTheme.typography.bodySmall,
                color = FnfTextPrimary,
              )
            }
          }
        }

        // Current Active Code Status
        val displayCode = accountState.sessionPlainCode
        val activeHint = activeProfile?.activeCodeHint
        Surface(
          color = FnfSurfaceVariant,
          shape = RoundedCornerShape(8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, FnfCyan.copy(alpha = 0.65f), RoundedCornerShape(8.dp)),
        ) {
          Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("ACTIVE SESSION STATUS", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
            if (displayCode != null) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = if (revealCode) displayCode else SecretCodeUtil.maskHint(displayCode),
                  style = MaterialTheme.typography.titleSmall.copy(fontFamily = FontFamily.Monospace),
                  color = FnfYellow,
                  modifier = Modifier.weight(1f).testTag("active_secret_code_text"),
                )
                IconButton(
                  onClick = { revealCode = !revealCode },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector = if (revealCode) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (revealCode) "Hide code" else "Show code",
                    tint = FnfTextMuted,
                  )
                }
                IconButton(
                  onClick = {
                    clipboardManager.setText(AnnotatedString(displayCode))
                    copiedToast = true
                  },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("copy_secret_code_button"),
                ) {
                  Icon(Icons.Default.ContentCopy, contentDescription = "Copy access code", tint = FnfCyan)
                }
              }
              if (copiedToast) {
                Text("Copied to clipboard. Keep it private!", style = MaterialTheme.typography.labelSmall, color = FnfLime)
              }
            } else if (!activeHint.isNullOrBlank()) {
              Text(
                text = "Linked Code: $activeHint (enter full code below to restore or generate a new one)",
                style = MaterialTheme.typography.bodySmall,
                color = FnfYellow,
              )
            } else {
              Text(
                text = "Currently using Guest Mode. Sign up below to generate a random save code, or log in with an existing code.",
                style = MaterialTheme.typography.bodySmall,
                color = FnfTextMuted,
              )
            }
          }
        }

        // Sign Up Section (1 random code every 3 days, no email/password)
        Text("SIGN UP (ONCE EVERY 3 DAYS)", style = MaterialTheme.typography.labelSmall, color = FnfMagenta)
        val cooldownRem = accountState.codeGenCooldownMsRemaining
        if (cooldownRem > 0L) {
          Surface(
            color = FnfSurfaceVariant,
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, FnfYellow.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
          ) {
            Text(
              text = "Code generation cooldown active: next random code in ${SecretCodeUtil.formatCooldown(cooldownRem)}. You can still save data or log in with an existing code.",
              style = MaterialTheme.typography.bodySmall,
              color = FnfYellow,
              modifier = Modifier.padding(10.dp).testTag("dialog_signup_cooldown_text"),
            )
          }
        }
        Button(
          onClick = onSignUpGenerateCode,
          enabled = !accountState.isBusy && cooldownRem <= 0L,
          colors = ButtonDefaults.buttonColors(containerColor = FnfMagenta),
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("signup_generate_code_button"),
        ) {
          Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text(
            text = if (cooldownRem > 0L) {
              "Generate Code (${SecretCodeUtil.formatCooldown(cooldownRem)})"
            } else {
              "Sign Up: Generate Code & Save"
            },
            style = MaterialTheme.typography.labelMedium,
          )
        }

        // Save Current Workspace button
        if (displayCode != null || (activeProfile?.activeCodeHash?.length == 64)) {
          Button(
            onClick = onSaveNow,
            enabled = !accountState.isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = FnfLime),
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("save_workspace_cloud_button"),
          ) {
            Icon(Icons.Default.Save, contentDescription = null, tint = FnfBackground, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Save Current Data Now", color = FnfBackground, style = MaterialTheme.typography.labelMedium)
          }
        }

        // Log In with Existing Code Section
        Text("LOG IN WITH CODE", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
        OutlinedTextField(
          value = loginInput,
          onValueChange = { loginInput = it.uppercase() },
          label = { Text("Enter Access Code (FC-XXXX-XXXX-XXXX)") },
          singleLine = true,
          colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = FnfCyan,
            unfocusedBorderColor = FnfBorder,
            focusedTextColor = FnfTextPrimary,
            unfocusedTextColor = FnfTextPrimary,
            focusedLabelColor = FnfCyan,
            unfocusedLabelColor = FnfTextMuted,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("login_code_input"),
        )
        OutlinedButton(
          onClick = { onLoginWithCode(loginInput) },
          enabled = !accountState.isBusy && loginInput.trim().length >= 6,
          modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag("login_with_code_button"),
        ) {
          Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
          Spacer(Modifier.width(6.dp))
          Text("Log In & Load Saved Data", style = MaterialTheme.typography.labelMedium)
        }

        HorizontalDivider(color = FnfBorder)

        // Optional Google Cloud Sync inside dialog
        if (accountState.isCloudConnected) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              Icon(Icons.Default.CloudDone, contentDescription = null, tint = FnfLime, modifier = Modifier.size(16.dp))
              Text("Google Cloud Sync: Connected", style = MaterialTheme.typography.labelSmall, color = FnfLime)
            }
            TextButton(
              onClick = onSignOut,
              modifier = Modifier.minimumInteractiveComponentSize().testTag("google_sign_out_button"),
            ) {
              Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = FnfRed, modifier = Modifier.size(16.dp))
              Spacer(Modifier.width(4.dp))
              Text("Sign Out", color = FnfRed)
            }
          }
        } else {
          OutlinedButton(
            onClick = onLinkGoogleCloud,
            enabled = !accountState.isBusy,
            modifier = Modifier
              .fillMaxWidth()
              .minimumInteractiveComponentSize()
              .testTag("link_google_cloud_button"),
          ) {
            Text("Optional: Link Google Account for Cloud Sync", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
          }
        }

        if (accountState.isBusy) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = FnfCyan, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text("Saving workspace...", style = MaterialTheme.typography.labelSmall, color = FnfCyan)
          }
        }
        accountState.statusMessage?.let { msg ->
          Text(msg, style = MaterialTheme.typography.bodySmall, color = FnfLime)
        }
        accountState.errorMessage?.let { err ->
          Text(err, style = MaterialTheme.typography.bodySmall, color = FnfRed)
        }
      }
    },
    confirmButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("close_account_dialog_button"),
      ) {
        Text("Close", color = FnfCyan)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onContinueAsGuest,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("dialog_continue_guest_button"),
      ) {
        Icon(Icons.Default.Person, contentDescription = null, tint = FnfTextMuted, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text("Continue as Guest", color = FnfTextMuted)
      }
    },
  )
}
