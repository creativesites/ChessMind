package app.chessmind.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.chessmind.auth.AuthBackend
import app.chessmind.auth.GoogleSignIn
import app.chessmind.designsystem.CmColors
import app.chessmind.designsystem.CmTextField
import app.chessmind.designsystem.CmType
import app.chessmind.designsystem.PrimaryButton
import app.chessmind.designsystem.GoogleButton
import app.chessmind.designsystem.Pill
import app.chessmind.designsystem.PillTone
import app.chessmind.designsystem.TextAction
import kotlinx.coroutines.launch

/**
 * Onboarding step O5 "Create your account" (prototype step 4). Also used on its own for "I already have an account".
 */
@Composable
fun AccountStep(
    initialMode: AccountMode,
    onSignedIn: (SignedIn) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: AccountViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(initialMode) { viewModel.setMode(initialMode) }
    LaunchedEffect(state.done) {
        state.done?.let { onSignedIn(it); viewModel.onDoneHandled() }
    }
    AccountContent(
        state = state,
        onEmail = viewModel::onEmail,
        onPassword = viewModel::onPassword,
        onSubmit = viewModel::submit,
        onToggleMode = viewModel::toggleMode,
        onForgot = viewModel::openReset,
        onGoogleToken = viewModel::onGoogleToken,
        modifier = modifier,
    )
    state.reset?.let { reset ->
        ResetPasswordSheet(reset, viewModel::onResetEmail, viewModel::sendReset, viewModel::closeReset)
    }
}

@Composable
internal fun AccountContent(
    state: AccountUiState,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onSubmit: () -> Unit,
    onToggleMode: () -> Unit,
    onForgot: () -> Unit,
    onGoogleToken: (app.chessmind.common.AppResult<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val creating = state.mode == AccountMode.CREATE
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(if (creating) Copy.CREATE_TITLE else Copy.SIGN_IN_TITLE, style = CmType.Title)
        Text(if (creating) Copy.CREATE_LEAD else Copy.SIGN_IN_LEAD, style = CmType.Lead)
        if (state.backend == AuthBackend.LOCAL_DEBUG) {
            Pill(Copy.LOCAL_DEBUG, tone = PillTone.Danger, dot = true)
        }
        GoogleButton(
            Copy.GOOGLE,
            onClick = { scope.launch { onGoogleToken(GoogleSignIn.requestIdToken(context)) } },
            enabled = !state.busy,
        )
        OrDivider()
        CmTextField(
            value = state.email, onValueChange = onEmail, label = "Email", placeholder = "you@example.com",
            keyboardType = KeyboardType.Email, isError = state.emailError != null,
        )
        FieldError(state.emailError)
        CmTextField(
            value = state.password, onValueChange = onPassword, label = "Password",
            placeholder = if (creating) "At least 8 characters" else "Your password",
            password = true, isError = state.passwordError != null, imeAction = ImeAction.Done, onIme = onSubmit,
        )
        FieldError(state.passwordError)
        FieldError(state.formError)
        Spacer8()
        PrimaryButton(
            text = when {
                state.busy -> Copy.WORKING
                creating -> Copy.CREATE_CTA
                else -> Copy.SIGN_IN_CTA
            },
            onClick = onSubmit,
            enabled = !state.busy,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            TextAction(if (creating) Copy.SWITCH_TO_SIGN_IN else Copy.SWITCH_TO_CREATE, onToggleMode)
            if (!creating) TextAction(Copy.FORGOT, onForgot)
        }
        Text(Copy.TERMS, style = CmType.Small.copy(fontSize = 11.5.sp, color = CmColors.Dim), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun Spacer8() = Box(Modifier.height(2.dp))

@Composable
private fun OrDivider() {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).height(1.dp).background(CmColors.Line))
        Text(Copy.OR_EMAIL, style = CmType.Small.copy(color = CmColors.Dim))
        Box(Modifier.weight(1f).height(1.dp).background(CmColors.Line))
    }
}

@Composable
internal fun FieldError(text: String?) {
    AnimatedVisibility(text != null) {
        Text(
            text.orEmpty(),
            style = CmType.Small.copy(color = CmColors.Warn),
            modifier = Modifier.padding(start = 2.dp).semantics { liveRegion = LiveRegionMode.Polite },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResetPasswordSheet(state: ResetState, onEmail: (String) -> Unit, onSend: () -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onClose, containerColor = CmColors.Surface) {
        Column(Modifier.padding(horizontal = 22.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(Copy.RESET_TITLE, style = CmType.display(34))
            if (state.sent) {
                Text(Copy.RESET_SENT, style = CmType.Lead)
                PrimaryButton(Copy.DONE, onClose)
            } else {
                Text(Copy.RESET_LEAD, style = CmType.Lead)
                CmTextField(
                    value = state.email, onValueChange = onEmail, label = "Email", placeholder = "you@example.com",
                    keyboardType = KeyboardType.Email, isError = state.error != null, imeAction = ImeAction.Send, onIme = onSend,
                )
                FieldError(state.error)
                PrimaryButton(if (state.busy) Copy.WORKING else Copy.RESET_CTA, onSend, enabled = !state.busy)
            }
        }
    }
}

/** Screen copy from the approved prototype. Moves to string resources with localisation (tracked in IMPLEMENTATION_ROADMAP). */
internal object Copy {
    const val CREATE_TITLE = "Create your account"
    const val CREATE_LEAD = "Your games, rating and coach, on every device."
    const val SIGN_IN_TITLE = "Welcome back"
    const val SIGN_IN_LEAD = "Sign in to pick up where you left off."
    const val GOOGLE = "Continue with Google"
    const val OR_EMAIL = "or with email"
    const val CREATE_CTA = "Create account"
    const val SIGN_IN_CTA = "Sign in"
    const val WORKING = "One moment…"
    const val SWITCH_TO_SIGN_IN = "Have an account? Sign in"
    const val SWITCH_TO_CREATE = "New here? Create an account"
    const val FORGOT = "Forgot password?"
    const val TERMS = "By continuing you agree to the Terms and Privacy Policy."
    const val RESET_TITLE = "Reset your password"
    const val RESET_LEAD = "We’ll email you a link. It expires in an hour."
    const val RESET_CTA = "Send reset link"
    const val RESET_SENT = "If there’s an account for that address, a reset link is on its way. Check your inbox."
    const val DONE = "Done"
    const val LOCAL_DEBUG = "Test build: accounts stay on this device"
}
