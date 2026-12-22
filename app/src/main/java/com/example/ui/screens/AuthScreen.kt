package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.UserEntity
import com.example.ui.components.VerifiedBadge
import com.example.ui.components.VibeGradientButton
import com.example.ui.components.VibeMediaView
import com.example.ui.components.VibeModernTextField
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.*

private enum class AuthMode { LOGIN, SIGNUP, FORGOT }

@Composable
fun AuthScreen(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    var mode by remember { mutableStateOf(AuthMode.LOGIN) }
    var fullName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var emailOrUser by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var showGoogleInfoDialog by remember { mutableStateOf(false) }

    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    // Guarantee the keyboard never pops up on initial launch
    LaunchedEffect(Unit) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07070A))
            .pointerInput(Unit) {
                detectTapGestures {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                }
            }
    ) {
        // Ambient radial aurora glow background
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VibeAccentPink.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.12f),
                    radius = size.width * 0.82f
                ),
                center = Offset(size.width * 0.88f, size.height * 0.12f),
                radius = size.width * 0.82f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VibeAccentPurple.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.56f),
                    radius = size.width * 0.78f
                ),
                center = Offset(size.width * 0.12f, size.height * 0.56f),
                radius = size.width * 0.78f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VibeAccentOrange.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(size.width * 0.55f, size.height * 0.96f),
                    radius = size.width * 0.72f
                ),
                center = Offset(size.width * 0.55f, size.height * 0.96f),
                radius = size.width * 0.72f
            )
            // Subtle architectural dot grid
            val step = 34.dp.toPx()
            var x = step / 2f
            while (x < size.width) {
                var y = step / 2f
                while (y < size.height) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.035f),
                        radius = 1.dp.toPx(),
                        center = Offset(x, y)
                    )
                    y += step
                }
                x += step
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(22.dp))

            // Glowing VIBE Emblem
            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(VibePrimaryGradient)
                    .padding(2.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF0B0B0F)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_vibe_icon_fg),
                    contentDescription = "VIBE Logo",
                    modifier = Modifier
                        .size(70.dp)
                        .clip(RoundedCornerShape(20.dp))
                )
            }

            Spacer(Modifier.height(22.dp))

            Text(
                text = when (mode) {
                    AuthMode.LOGIN -> "Welcome to VIBE"
                    AuthMode.SIGNUP -> "Join VIBE"
                    AuthMode.FORGOT -> "Reset Password"
                },
                style = MaterialTheme.typography.displaySmall.copy(
                    fontSize = 27.sp,
                    letterSpacing = (-0.6).sp
                ),
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = when (mode) {
                    AuthMode.LOGIN -> "Connect. Share. Discover."
                    AuthMode.SIGNUP -> "Create your personal space on VIBE."
                    AuthMode.FORGOT -> "Update your local account password."
                },
                style = MaterialTheme.typography.bodyMedium.copy(letterSpacing = 0.4.sp),
                color = Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            // Frosted obsidian auth card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color(0xFF101016).copy(alpha = 0.86f))
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(24.dp)
                    )
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AnimatedContent(
                    targetState = mode,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "auth_mode"
                ) { currentMode ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        when (currentMode) {
                            AuthMode.LOGIN -> {
                                VibeModernTextField(
                                    value = emailOrUser,
                                    onValueChange = { emailOrUser = it; viewModel.clearAuthFeedback() },
                                    placeholder = "Email or username",
                                    leadingIcon = Icons.Outlined.AlternateEmail,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                    darkSurface = true,
                                    modifier = Modifier.testTag("auth_identifier_input")
                                )
                                VibeModernTextField(
                                    value = password,
                                    onValueChange = { password = it; viewModel.clearAuthFeedback() },
                                    placeholder = "Password",
                                    leadingIcon = Icons.Outlined.Lock,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Password,
                                        imeAction = ImeAction.Done
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            focusManager.clearFocus()
                                            viewModel.login(emailOrUser, password)
                                        }
                                    ),
                                    trailing = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (showPassword) "Hide password" else "Show password",
                                                tint = Color.White.copy(alpha = 0.65f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    },
                                    darkSurface = true,
                                    modifier = Modifier.testTag("auth_password_input")
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    Text(
                                        text = "Forgot password?",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable {
                                                viewModel.clearAuthFeedback()
                                                mode = AuthMode.FORGOT
                                            }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }

                                VibeGradientButton(
                                    text = "Sign In",
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.login(emailOrUser, password)
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("auth_login_button")
                                )
                            }

                            AuthMode.SIGNUP -> {
                                VibeModernTextField(
                                    value = fullName,
                                    onValueChange = { fullName = it; viewModel.clearAuthFeedback() },
                                    placeholder = "Full name",
                                    leadingIcon = Icons.Outlined.PersonOutline,
                                    darkSurface = true,
                                    modifier = Modifier.testTag("auth_fullname_input")
                                )
                                VibeModernTextField(
                                    value = username,
                                    onValueChange = { username = it; viewModel.clearAuthFeedback() },
                                    placeholder = "Username",
                                    leadingIcon = Icons.Outlined.AlternateEmail,
                                    darkSurface = true,
                                    modifier = Modifier.testTag("auth_username_input")
                                )
                                VibeModernTextField(
                                    value = emailOrUser,
                                    onValueChange = { emailOrUser = it; viewModel.clearAuthFeedback() },
                                    placeholder = "Email address",
                                    leadingIcon = Icons.Outlined.Email,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    darkSurface = true,
                                    modifier = Modifier.testTag("auth_email_input")
                                )
                                VibeModernTextField(
                                    value = password,
                                    onValueChange = { password = it; viewModel.clearAuthFeedback() },
                                    placeholder = "Password (6+ characters)",
                                    leadingIcon = Icons.Outlined.Lock,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailing = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = "Toggle password",
                                                tint = Color.White.copy(alpha = 0.65f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    },
                                    darkSurface = true,
                                    modifier = Modifier.testTag("auth_signup_password_input")
                                )
                                Spacer(Modifier.height(2.dp))
                                VibeGradientButton(
                                    text = "Create Account",
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.signUp(fullName, username, emailOrUser, password)
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("auth_signup_button")
                                )
                            }

                            AuthMode.FORGOT -> {
                                VibeModernTextField(
                                    value = emailOrUser,
                                    onValueChange = { emailOrUser = it; viewModel.clearAuthFeedback() },
                                    placeholder = "Registered email",
                                    leadingIcon = Icons.Outlined.Email,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    darkSurface = true
                                )
                                VibeModernTextField(
                                    value = newPassword,
                                    onValueChange = { newPassword = it; viewModel.clearAuthFeedback() },
                                    placeholder = "New password (6+ characters)",
                                    leadingIcon = Icons.Outlined.LockReset,
                                    visualTransformation = PasswordVisualTransformation(),
                                    darkSurface = true
                                )
                                Spacer(Modifier.height(2.dp))
                                VibeGradientButton(
                                    text = "Update Password",
                                    onClick = {
                                        focusManager.clearFocus()
                                        viewModel.resetPassword(emailOrUser, newPassword)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // Inline feedback banner
                if (state.authError != null) {
                    Surface(
                        color = VibeDangerRed.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.authError,
                            color = Color(0xFFFF8585),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }
                if (state.authSuccess != null) {
                    Surface(
                        color = VibeOnlineGreen.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = state.authSuccess,
                            color = Color(0xFF6EE7B7),
                            style = MaterialTheme.typography.bodySmall,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                        )
                    }
                }

                if (mode == AuthMode.LOGIN) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color.White.copy(alpha = 0.12f))
                        Text("OR", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.48f))
                        HorizontalDivider(modifier = Modifier.weight(1f), color = Color.White.copy(alpha = 0.12f))
                    }

                    // Honest Google Sign-In option
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.06f))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                            .clickable { showGoogleInfoDialog = true }
                            .testTag("auth_google_button"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "G",
                                color = Color(0xFF0B0B0F),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Continue with Google",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // Mode switch prompt
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                when (mode) {
                    AuthMode.LOGIN -> {
                        Text("Don't have an account?", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Create Account",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.clearAuthFeedback(); mode = AuthMode.SIGNUP }
                        )
                    }
                    else -> {
                        Text("Already have an account?", color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Sign In",
                            color = Color.White,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { viewModel.clearAuthFeedback(); mode = AuthMode.LOGIN }
                        )
                    }
                }
            }

            if (state.users.isNotEmpty()) {
                Spacer(Modifier.height(26.dp))
                Text(
                    text = "QUICK ACCESS · ON-DEVICE PROFILES",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                    color = Color.White.copy(alpha = 0.45f)
                )
                Spacer(Modifier.height(12.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    items(state.users, key = { it.id }) { user ->
                        QuickProfilePill(
                            user = user,
                            onClick = { viewModel.quickSwitchLocalUser(user.id) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }

    if (showGoogleInfoDialog) {
        AlertDialog(
            onDismissRequest = { showGoogleInfoDialog = false },
            containerColor = Color(0xFF14141B),
            titleContentColor = Color.White,
            textContentColor = Color.White.copy(alpha = 0.8f),
            title = { Text("Google Sign-In unavailable") },
            text = {
                Text(
                    "VIBE is running in local on-device mode because Firebase cloud setup was declined. Create a local account, sign in with email/username, or tap a local profile below to enter the app."
                )
            },
            confirmButton = {
                TextButton(onClick = { showGoogleInfoDialog = false }) {
                    Text("Got it", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun QuickProfilePill(user: UserEntity, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(74.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(0.8.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
            .testTag("quick_account_${user.username}")
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .border(1.5.dp, Brush.linearGradient(VibeStoryGradient), CircleShape)
                .padding(2.dp)
        ) {
            VibeMediaView(
                mediaUri = user.avatarUri,
                contentDescription = user.fullName,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = user.fullName.substringBefore(" "),
                color = Color.White,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1
            )
            if (user.isVerified) VerifiedBadge(size = 10.dp)
        }
        Text(
            text = if (user.isAdmin) "Admin" else "@${user.username.substringBefore(".")}",
            color = if (user.isAdmin) VibeAccentOrange else Color.White.copy(alpha = 0.48f),
            style = MaterialTheme.typography.labelSmall,
            fontSize = 9.5.sp,
            maxLines = 1
        )
    }
}
