package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.PostEntity
import com.example.data.ThemeMode
import com.example.ui.components.VibeBottomBar
import com.example.ui.screens.*
import com.example.ui.state.VibeOverlay
import com.example.ui.state.VibeTab
import com.example.ui.state.VibeUiState
import com.example.ui.state.VibeViewModel
import com.example.ui.theme.VibeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { enableEdgeToEdge() }
        setContent {
            val viewModel: VibeViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            val isDark = when (state.themeMode) {
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            VibeTheme(darkTheme = isDark) {
                val snackbarHostState = remember { SnackbarHostState() }
                LaunchedEffect(state.snackbarMessage) {
                    val msg = state.snackbarMessage
                    if (msg != null) {
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearSnackbar()
                    }
                }

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { _ ->
                    when {
                        !state.isReady -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }

                        state.currentUser == null -> {
                            AuthScreen(state = state, viewModel = viewModel)
                        }

                        else -> {
                            VibeMainShell(state = state, viewModel = viewModel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VibeMainShell(
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    val currentUser = state.currentUser ?: return

    Box(modifier = Modifier.fillMaxSize()) {
        // Primary 5-tab scaffold
        Column(modifier = Modifier.fillMaxSize()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when (state.activeTab) {
                    VibeTab.HOME -> HomeScreen(state = state, viewModel = viewModel)
                    VibeTab.EXPLORE -> ExploreScreen(state = state, viewModel = viewModel)
                    VibeTab.CREATE -> CreateScreen(state = state, viewModel = viewModel)
                    VibeTab.REELS -> ReelsScreen(state = state, viewModel = viewModel)
                    VibeTab.PROFILE -> ProfileScreen(
                        userId = currentUser.id,
                        isOverlay = false,
                        state = state,
                        viewModel = viewModel
                    )
                }
            }
            VibeBottomBar(
                activeTab = state.activeTab,
                onSelectTab = { viewModel.selectTab(it) },
                userAvatarUri = currentUser.avatarUri,
                darkOverlay = state.activeTab == VibeTab.REELS
            )
        }

        // Full-screen overlays with proper BackHandler
        when (val overlay = state.overlay) {
            VibeOverlay.None -> Unit
            VibeOverlay.Notifications -> NotificationsScreen(state = state, viewModel = viewModel)
            VibeOverlay.Messages -> MessagesScreen(state = state, viewModel = viewModel)
            is VibeOverlay.Chat -> ChatDetailScreen(
                peerUserId = overlay.peerUserId,
                state = state,
                viewModel = viewModel
            )
            is VibeOverlay.StoryViewer -> StoryViewerScreen(
                authorId = overlay.authorId,
                state = state,
                viewModel = viewModel
            )
            is VibeOverlay.UserProfile -> ProfileScreen(
                userId = overlay.userId,
                isOverlay = true,
                state = state,
                viewModel = viewModel
            )
            VibeOverlay.AdminDashboard -> AdminDashboardScreen(state = state, viewModel = viewModel)
            is VibeOverlay.PostDetail -> PostDetailOverlay(
                postId = overlay.postId,
                state = state,
                viewModel = viewModel
            )
        }
    }
}

@Composable
private fun PostDetailOverlay(
    postId: String,
    state: VibeUiState,
    viewModel: VibeViewModel
) {
    BackHandler { viewModel.popOverlay() }
    val post = state.activePosts.firstOrNull { it.id == postId }
    val author = post?.let { state.usersById[it.authorId] }
    var commentsPost by remember { mutableStateOf<PostEntity?>(null) }
    var sharePost by remember { mutableStateOf<PostEntity?>(null) }
    var reportPost by remember { mutableStateOf<PostEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { viewModel.popOverlay() }) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
            }
            Text("Post", style = MaterialTheme.typography.titleLarge)
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
        if (post == null || author == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Post unavailable")
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                FeedPostCard(
                    post = post,
                    author = author,
                    isSelf = author.id == state.currentUser?.id,
                    isFollowing = state.isFollowing(author.id),
                    isLiked = state.isLiked(post.id),
                    likesCount = state.likesCount(post.id),
                    commentsCount = state.commentsFor(post.id).size,
                    isSaved = state.isSaved(post.id),
                    onAuthorClick = { viewModel.pushOverlay(VibeOverlay.UserProfile(author.id)) },
                    onFollowClick = { viewModel.toggleFollow(author.id) },
                    onLikeClick = { viewModel.toggleLike(post) },
                    onDoubleTapLike = { viewModel.ensureLiked(post) },
                    onCommentClick = { commentsPost = post },
                    onShareClick = { sharePost = post },
                    onSaveClick = { viewModel.toggleSave(post.id) },
                    onReportClick = { reportPost = post },
                    onOpenReel = { viewModel.selectTab(VibeTab.REELS) }
                )
            }
        }
    }

    commentsPost?.let { p ->
        CommentsSheet(post = p, state = state, onDismiss = { commentsPost = null }, onSend = { viewModel.addComment(p, it) })
    }
    sharePost?.let { p ->
        ShareToDmSheet(post = p, state = state, onDismiss = { sharePost = null }, onShareTo = { viewModel.sharePostToUser(p, it); sharePost = null })
    }
    reportPost?.let { p ->
        ReportDialog(title = "Report post", onDismiss = { reportPost = null }, onSubmit = { viewModel.reportTarget("POST", p.id, it); reportPost = null })
    }
}
