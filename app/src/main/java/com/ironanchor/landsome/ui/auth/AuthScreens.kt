package com.ironanchor.landsome.ui.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ironanchor.landsome.R
import com.ironanchor.landsome.data.AppMode
import com.ironanchor.landsome.data.GoogleAuthManager
import com.ironanchor.landsome.data.GoogleSignInOutcome
import com.ironanchor.landsome.data.PasswordResetOutcome
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun LandsomeBrandHeader(
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_brand_landsome),
                contentDescription = "Landsome logo",
                modifier = Modifier.size(56.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = "Landsome",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun LoginScreen(
    promptReason: String?,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onEmailSignIn: suspend (email: String, password: String) -> String?,
    onEmailSignUp: suspend (email: String, password: String, displayName: String) -> Pair<Boolean, String?>,
    onSendPasswordReset: suspend (email: String) -> PasswordResetOutcome,
    onGoogleSignInSuccess: suspend (GoogleSignInOutcome.Success) -> String?,
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier,
    onLaunchBrowserGoogleSignIn: () -> String? = { null },
    isOAuthBrowserPending: Boolean = false,
    authTransientError: String? = null,
    onConsumeAuthTransientError: () -> Unit = {},
    googleSignInInvoker: (suspend () -> GoogleSignInOutcome)? = null,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var isCreateAccountMode by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var confirmPasswordVisible by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var isGoogleSigningIn by remember { mutableStateOf(false) }
    var googleSignInJob by remember { mutableStateOf<Job?>(null) }
    var showBrowserFallbackOption by remember { mutableStateOf(false) }
    var isEmailSubmitting by remember { mutableStateOf(false) }
    var showForgotDialog by remember { mutableStateOf(false) }
    var resetEmail by remember { mutableStateOf("") }
    var isSendingReset by remember { mutableStateOf(false) }
    var resetFeedback by remember { mutableStateOf<String?>(null) }
    var resetIsError by remember { mutableStateOf(false) }

    val googleBusy = isGoogleSigningIn || isOAuthBrowserPending

    LaunchedEffect(authTransientError) {
        if (!authTransientError.isNullOrBlank()) {
            errorMessage = authTransientError
            infoMessage = null
            onConsumeAuthTransientError()
        }
    }

    LaunchedEffect(isGoogleSigningIn) {
        if (isGoogleSigningIn) {
            delay(4_000L)
            showBrowserFallbackOption = true
        } else {
            showBrowserFallbackOption = false
        }
    }

    fun launchBrowserFallback(reason: String? = null) {
        googleSignInJob?.cancel()
        googleSignInJob = null
        isGoogleSigningIn = false
        showBrowserFallbackOption = false
        val browserErr = onLaunchBrowserGoogleSignIn()
        if (browserErr != null) {
            errorMessage = browserErr
            infoMessage = null
        } else if (!reason.isNullOrBlank()) {
            infoMessage = reason
            errorMessage = null
        }
    }

    fun submitEmailForm() {
        if (isEmailSubmitting || googleBusy) return
        focusManager.clearFocus()
        errorMessage = null
        infoMessage = null
        if (isCreateAccountMode && password != confirmPassword) {
            errorMessage = "Passwords do not match."
            return
        }
        passwordVisible = false
        confirmPasswordVisible = false
        isEmailSubmitting = true
        scope.launch {
            try {
                if (isCreateAccountMode) {
                    val (ok, msg) = onEmailSignUp(email, password, displayName)
                    if (ok && msg != null) {
                        infoMessage = msg
                        confirmPassword = ""
                        isCreateAccountMode = false
                    } else if (!ok) {
                        errorMessage = msg
                    }
                } else {
                    errorMessage = onEmailSignIn(email, password)
                }
            } finally {
                isEmailSubmitting = false
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 14.dp)
            .testTag("login-screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("login-theme-toggle"),
            ) {
                Icon(
                    painter = painterResource(
                        id = if (isDarkTheme) R.drawable.ic_light_mode else R.drawable.ic_dark_mode,
                    ),
                    contentDescription = if (isDarkTheme) "Switch to Light Mode" else "Switch to Dark Mode",
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        LandsomeBrandHeader(
            subtitle = "Find your ground in Baybay.",
        )

        Spacer(Modifier.height(18.dp))

        if (promptReason != null) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp)
                    .testTag("signin-prompt-banner"),
            ) {
                Text(
                    text = promptReason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(14.dp),
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isCreateAccountMode) "Create account" else "Log in",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )

                Button(
                    onClick = {
                        if (googleBusy || isEmailSubmitting) return@Button
                        errorMessage = null
                        infoMessage = null
                        isGoogleSigningIn = true
                        googleSignInJob = scope.launch {
                            try {
                                val outcome = if (googleSignInInvoker != null) {
                                    googleSignInInvoker()
                                } else {
                                    GoogleAuthManager.signIn(context)
                                }
                                when (outcome) {
                                    is GoogleSignInOutcome.Success -> {
                                        val cloudErr = onGoogleSignInSuccess(outcome)
                                        if (cloudErr != null) {
                                            errorMessage = cloudErr
                                        }
                                    }
                                    is GoogleSignInOutcome.FallbackToBrowser -> {
                                        isGoogleSigningIn = false
                                        val browserErr = onLaunchBrowserGoogleSignIn()
                                        if (browserErr != null) {
                                            errorMessage = browserErr
                                        } else {
                                            infoMessage = outcome.reason
                                        }
                                    }
                                    GoogleSignInOutcome.Cancelled -> Unit
                                    is GoogleSignInOutcome.NotConfigured -> errorMessage = outcome.message
                                    is GoogleSignInOutcome.Error -> errorMessage = outcome.message
                                }
                            } finally {
                                isGoogleSigningIn = false
                                googleSignInJob = null
                            }
                        }
                    },
                    enabled = !googleBusy && !isEmailSubmitting,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("google-signin-button"),
                ) {
                    if (googleBusy) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (isOAuthBrowserPending) {
                                "Completing sign-in in browser..."
                            } else {
                                "Signing in with Google..."
                            },
                        )
                    } else {
                        Text("Continue with Google")
                    }
                }

                if (showBrowserFallbackOption && isGoogleSigningIn) {
                    TextButton(
                        onClick = {
                            launchBrowserFallback("Continuing Google Sign-In in your browser...")
                        },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("google-browser-fallback-button"),
                    ) {
                        Text("Taking too long? Sign in with browser")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HorizontalDivider(modifier = Modifier.weight(1f))
                    Text(
                        text = "or with email",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(modifier = Modifier.weight(1f))
                }

                if (isCreateAccountMode) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = {
                            displayName = it
                            errorMessage = null
                        },
                        label = { Text("Full name") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login-display-name"),
                    )
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = {
                        email = it
                        errorMessage = null
                        infoMessage = null
                    },
                    label = { Text("Email address") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("login-username"),
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = { Text("Password (6+ characters)") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = { passwordVisible = !passwordVisible },
                            modifier = Modifier.testTag("login-password-visibility-toggle"),
                        ) {
                            Icon(
                                painter = painterResource(
                                    id = if (passwordVisible) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
                                ),
                                contentDescription = if (passwordVisible) "Hide password" else "Show password",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = if (isCreateAccountMode) ImeAction.Next else ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        onDone = { submitEmailForm() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("login-password"),
                )

                if (isCreateAccountMode) {
                    OutlinedTextField(
                        value = confirmPassword,
                        onValueChange = {
                            confirmPassword = it
                            errorMessage = null
                        },
                        label = { Text("Confirm password") },
                        singleLine = true,
                        visualTransformation = if (confirmPasswordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { confirmPasswordVisible = !confirmPasswordVisible },
                                modifier = Modifier.testTag("login-confirm-password-visibility-toggle"),
                            ) {
                                Icon(
                                    painter = painterResource(
                                        id = if (confirmPasswordVisible) {
                                            R.drawable.ic_visibility_off
                                        } else {
                                            R.drawable.ic_visibility
                                        },
                                    ),
                                    contentDescription = if (confirmPasswordVisible) {
                                        "Hide confirm password"
                                    } else {
                                        "Show confirm password"
                                    },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        isError = confirmPassword.isNotEmpty() && confirmPassword != password,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitEmailForm() },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login-confirm-password"),
                    )
                }

                if (!isCreateAccountMode) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(
                            onClick = {
                                resetEmail = email.trim()
                                resetFeedback = null
                                resetIsError = false
                                showForgotDialog = true
                            },
                            modifier = Modifier.testTag("forgot-password-button"),
                        ) {
                            Text("Forgot pass?")
                        }
                    }
                }

                if (errorMessage != null) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .testTag("login-error")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                if (infoMessage != null) {
                    Text(
                        text = infoMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier
                            .testTag("login-info")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                OutlinedButton(
                    onClick = { submitEmailForm() },
                    enabled = !isEmailSubmitting && !googleBusy,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("login-submit-button"),
                ) {
                    if (isEmailSubmitting) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.primary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (isCreateAccountMode) "Creating account..." else "Logging in...")
                    } else {
                        Text(if (isCreateAccountMode) "Create account" else "Log in")
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TextButton(
                        onClick = {
                            isCreateAccountMode = !isCreateAccountMode
                            confirmPassword = ""
                            passwordVisible = false
                            confirmPasswordVisible = false
                            errorMessage = null
                            infoMessage = null
                        },
                        modifier = Modifier.testTag("toggle-create-account"),
                    ) {
                        Text(
                            if (isCreateAccountMode) {
                                "Already have an account? Log in"
                            } else {
                                "Create account"
                            },
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Button(
            onClick = onContinueAsGuest,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("browse-as-guest-button"),
        ) {
            Text("Browse as Guest")
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { if (!isSendingReset) showForgotDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Reset password") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Enter your account email and we will send you a password reset link.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = resetEmail,
                        onValueChange = {
                            resetEmail = it
                            resetFeedback = null
                        },
                        label = { Text("Email address") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { focusManager.clearFocus() },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot-email-input"),
                    )
                    if (resetFeedback != null) {
                        Text(
                            text = resetFeedback.orEmpty(),
                            color = if (resetIsError) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("forgot-feedback"),
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (isSendingReset) return@Button
                        isSendingReset = true
                        resetFeedback = null
                        scope.launch {
                            try {
                                when (val res = onSendPasswordReset(resetEmail)) {
                                    is PasswordResetOutcome.Sent -> {
                                        resetIsError = false
                                        resetFeedback = res.message
                                    }
                                    is PasswordResetOutcome.Error -> {
                                        resetIsError = true
                                        resetFeedback = res.message
                                    }
                                }
                            } finally {
                                isSendingReset = false
                            }
                        }
                    },
                    enabled = !isSendingReset,
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier.testTag("forgot-send-button"),
                ) {
                    Text(if (isSendingReset) "Sending..." else "Send reset link")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showForgotDialog = false },
                    enabled = !isSendingReset,
                ) {
                    Text("Close")
                }
            },
        )
    }
}

@Composable
fun ModeChooserScreen(
    displayName: String,
    onSelectMode: (AppMode) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("mode-chooser-screen"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        LandsomeBrandHeader(
            subtitle = "Welcome, $displayName. What would you like to do today?",
        )

        Spacer(Modifier.height(28.dp))

        Card(
            onClick = { onSelectMode(AppMode.BUYER) },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
            shape = RoundedCornerShape(22.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mode-buy-card"),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_nav_search),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Buyer / Renter",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Buy / Rent",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Text(
                    text = "Browse verified Baybay City land listings for sale or rent, explore the live map, save favorites, compare parcels, and contact owners directly.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Card(
            onClick = { onSelectMode(AppMode.SELLER) },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            shape = RoundedCornerShape(22.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("mode-sell-card"),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_location),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Seller / Landlord",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                        Text(
                            text = "Sell / Rent Out",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                Text(
                    text = "Post land for sale or rent with real photos, live map pins, and your direct phone or Facebook/Messenger contact.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "You can switch between Buyer and Seller modes anytime from your Profile.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onSignOut) {
            Text(
                text = "Switch account / Sign out",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
