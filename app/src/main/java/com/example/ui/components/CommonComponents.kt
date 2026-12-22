package com.example.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.VideoView
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.state.VibeTab
import com.example.ui.theme.*

fun resolveBundledDrawable(uri: String): Int? = when (uri) {
    "res:img_post_city" -> R.drawable.img_post_city
    "res:img_post_coffee" -> R.drawable.img_post_coffee
    "res:img_post_coast" -> R.drawable.img_post_coast
    "res:img_post_studio" -> R.drawable.img_post_studio
    "res:ic_vibe_icon_fg" -> R.drawable.ic_vibe_icon_fg
    else -> null
}

fun isVideoFileUri(uri: String): Boolean =
    uri.endsWith(".mp4", ignoreCase = true) ||
        uri.endsWith(".mov", ignoreCase = true) ||
        uri.endsWith(".webm", ignoreCase = true) ||
        uri.contains("vid_")

@Composable
fun VibeMediaView(
    mediaUri: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    animateMotion: Boolean = false
) {
    val bundled = resolveBundledDrawable(mediaUri)
    val motionScale = if (animateMotion) {
        val transition = rememberInfiniteTransition(label = "ken_burns")
        transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.07f,
            animationSpec = infiniteRepeatable(tween(9500, easing = LinearEasing), RepeatMode.Reverse),
            label = "scale"
        ).value
    } else 1f

    val isDataUri = mediaUri.startsWith("data:image/")
    val isMissingLocalFile = remember(mediaUri) {
        if (mediaUri.startsWith("file://")) {
            runCatching {
                val path = Uri.parse(mediaUri).path
                path.isNullOrBlank() || !java.io.File(path).exists()
            }.getOrDefault(true)
        } else false
    }
    var asyncLoadFailed by remember(mediaUri) { mutableStateOf(false) }

    val decodedBitmap = remember(mediaUri) {
        if (isDataUri) {
            runCatching {
                val base64Part = mediaUri.substringAfter("base64,", "")
                if (base64Part.isBlank()) null
                else {
                    val bytes = Base64.decode(base64Part, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                }
            }.getOrNull()
        } else null
    }

    Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (bundled != null) {
            Image(
                painter = painterResource(id = bundled),
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize().scale(motionScale)
            )
        } else if (decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap,
                contentDescription = contentDescription,
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize().scale(motionScale)
            )
        } else if (mediaUri.isNotBlank() && !isDataUri && !isMissingLocalFile && !asyncLoadFailed) {
            val model: Any = if (mediaUri.startsWith("http://") || mediaUri.startsWith("https://")) {
                mediaUri
            } else {
                Uri.parse(mediaUri)
            }
            AsyncImage(
                model = model,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onError = { asyncLoadFailed = true },
                modifier = Modifier.fillMaxSize().scale(motionScale)
            )
        } else {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Photo,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun RealVideoPlayer(
    mediaUri: String,
    isPlaying: Boolean,
    isMuted: Boolean,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            VideoView(ctx).apply {
                setVideoURI(Uri.parse(mediaUri))
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    val vol = if (isMuted) 0f else 1f
                    mp.setVolume(vol, vol)
                    if (isPlaying) start()
                }
                setMediaController(null)
            }
        },
        update = { view ->
            runCatching {
                if (isPlaying && !view.isPlaying) view.start()
                else if (!isPlaying && view.isPlaying) view.pause()
            }
        }
    )
}

@Composable
fun VibeAvatar(
    avatarUri: String,
    size: Dp = 44.dp,
    hasUnseenStory: Boolean = false,
    hasSeenStory: Boolean = false,
    isPrivateStory: Boolean = false,
    isOnline: Boolean = false,
    contentDescription: String = "Profile photo",
    onClick: (() -> Unit)? = null
) {
    val gapColor = MaterialTheme.colorScheme.background
    val ringModifier = when {
        hasUnseenStory -> Modifier
            .border(
                width = 2.4.dp,
                brush = Brush.sweepGradient(
                    if (isPrivateStory) VibeCloseFriendsGradient + listOf(VibeCloseFriendsGradient.first())
                    else VibeStoryGradient + listOf(VibeAccentPink)
                ),
                shape = CircleShape
            )
            .padding(2.8.dp)
            .background(gapColor, CircleShape)
            .padding(1.2.dp)
        hasSeenStory -> Modifier
            .border(
                width = 1.4.dp,
                color = MaterialTheme.colorScheme.outline,
                shape = CircleShape
            )
            .padding(2.8.dp)
        else -> Modifier
    }

    val containerModifier = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
    } else Modifier

    Box(modifier = containerModifier, contentAlignment = Alignment.Center) {
        Box(modifier = ringModifier) {
            VibeMediaView(
                mediaUri = avatarUri,
                contentDescription = contentDescription,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        }
        if (isOnline) {
            val dotSize = (size * 0.25f).coerceIn(11.dp, 16.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = (-1).dp, y = (-1).dp)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(gapColor)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(VibeOnlineGreen)
            )
        }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, size: Dp = 15.dp) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = "Verified account",
        tint = VibeVerifiedBlue,
        modifier = modifier.size(size)
    )
}

@Composable
fun VibeWordmark(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onBackground,
    fontSizeSp: Float = 26f
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "VIBE",
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = fontSizeSp.sp,
                letterSpacing = 1.8.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            color = color
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .offset(y = (-6).dp)
                .clip(CircleShape)
                .background(VibePrimaryGradient)
        )
    }
}

@Composable
fun VibeGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    leadingIcon: ImageVector? = null
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "btn_scale"
    )

    Box(
        modifier = modifier
            .scale(scale)
            .height(54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                brush = if (enabled) VibePrimaryGradient
                else Brush.linearGradient(listOf(Color.Gray.copy(alpha = 0.4f), Color.Gray.copy(alpha = 0.4f)))
            )
            .clickable(
                interactionSource = interaction,
                indication = ripple(color = Color.White.copy(alpha = 0.3f)),
                enabled = enabled && !isLoading,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.2.dp,
                modifier = Modifier.size(20.dp)
            )
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(leadingIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
                Text(
                    text = text,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp
                    )
                )
            }
        }
    }
}

@Composable
fun VibeModernTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailing: (@Composable () -> Unit)? = null,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    darkSurface: Boolean = false
) {
    var focused by remember { mutableStateOf(false) }
    val bgColor = if (darkSurface) Color(0xFF14141B) else MaterialTheme.colorScheme.surfaceVariant
    val borderColor by animateColorAsState(
        targetValue = when {
            focused -> if (darkSurface) Color.White.copy(alpha = 0.55f) else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
            darkSurface -> Color.White.copy(alpha = 0.1f)
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        label = "field_border"
    )
    val textColor = if (darkSurface) Color.White else MaterialTheme.colorScheme.onSurface
    val hintColor = if (darkSurface) Color.White.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = if (focused) textColor else hintColor,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
        }
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = hintColor
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = singleLine,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = textColor),
                cursorBrush = SolidColor(if (darkSurface) VibeAccentPink else MaterialTheme.colorScheme.primary),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focused = it.isFocused }
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun VibeBottomBar(
    activeTab: VibeTab,
    onSelectTab: (VibeTab) -> Unit,
    userAvatarUri: String,
    darkOverlay: Boolean = false
) {
    val bgColor = if (darkOverlay) Color(0xFF07070A) else MaterialTheme.colorScheme.background
    val activeTint = if (darkOverlay) Color.White else MaterialTheme.colorScheme.onBackground
    val inactiveTint = if (darkOverlay) Color.White.copy(alpha = 0.48f) else MaterialTheme.colorScheme.onSurfaceVariant
    val dividerColor = if (darkOverlay) Color.White.copy(alpha = 0.1f) else MaterialTheme.colorScheme.outlineVariant

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bgColor)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavTabItem(
                selected = activeTab == VibeTab.HOME,
                label = "Home",
                tag = "nav_home",
                activeIcon = Icons.Filled.Home,
                inactiveIcon = Icons.Outlined.Home,
                activeTint = activeTint,
                inactiveTint = inactiveTint,
                onClick = { onSelectTab(VibeTab.HOME) }
            )
            NavTabItem(
                selected = activeTab == VibeTab.EXPLORE,
                label = "Explore",
                tag = "nav_explore",
                activeIcon = Icons.Filled.Search,
                inactiveIcon = Icons.Outlined.Search,
                activeTint = activeTint,
                inactiveTint = inactiveTint,
                onClick = { onSelectTab(VibeTab.EXPLORE) }
            )
            IconButton(
                onClick = { onSelectTab(VibeTab.CREATE) },
                modifier = Modifier.testTag("nav_create")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(11.dp))
                        .background(
                            if (activeTab == VibeTab.CREATE) VibePrimaryGradient
                            else Brush.linearGradient(listOf(activeTint.copy(alpha = 0.08f), activeTint.copy(alpha = 0.08f)))
                        )
                        .border(
                            width = 1.dp,
                            color = if (activeTab == VibeTab.CREATE) Color.Transparent else inactiveTint.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(11.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Create post, reel, or story",
                        tint = if (activeTab == VibeTab.CREATE) Color.White else activeTint,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            NavTabItem(
                selected = activeTab == VibeTab.REELS,
                label = "Reels",
                tag = "nav_reels",
                activeIcon = Icons.Filled.VideoLibrary,
                inactiveIcon = Icons.Outlined.VideoLibrary,
                activeTint = activeTint,
                inactiveTint = inactiveTint,
                onClick = { onSelectTab(VibeTab.REELS) }
            )
            IconButton(
                onClick = { onSelectTab(VibeTab.PROFILE) },
                modifier = Modifier.testTag("nav_profile")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(29.dp)
                            .clip(CircleShape)
                            .then(
                                if (activeTab == VibeTab.PROFILE) {
                                    Modifier.border(2.dp, activeTint, CircleShape).padding(2.dp)
                                } else Modifier
                            )
                    ) {
                        VibeMediaView(
                            mediaUri = userAvatarUri,
                            contentDescription = "Profile tab",
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    }
                    if (activeTab == VibeTab.PROFILE) {
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(activeTint)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NavTabItem(
    selected: Boolean,
    label: String,
    tag: String,
    activeIcon: ImageVector,
    inactiveIcon: ImageVector,
    activeTint: Color,
    inactiveTint: Color,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.08f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "nav_scale"
    )
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = if (selected) activeIcon else inactiveIcon,
                contentDescription = label,
                tint = if (selected) activeTint else inactiveTint,
                modifier = Modifier.size(25.dp).scale(scale)
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(activeTint)
                )
            }
        }
    }
}

@Composable
fun GlassCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(size)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.36f))
            .border(0.8.dp, Color.White.copy(alpha = 0.22f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

fun formatRelativeTime(timestampMs: Long): String {
    val diffSec = ((System.currentTimeMillis() - timestampMs) / 1000L).coerceAtLeast(1L)
    return when {
        diffSec < 60 -> "${diffSec}s"
        diffSec < 3600 -> "${diffSec / 60}m"
        diffSec < 86400 -> "${diffSec / 3600}h"
        diffSec < 604800 -> "${diffSec / 86400}d"
        else -> "${diffSec / 604800}w"
    }
}
