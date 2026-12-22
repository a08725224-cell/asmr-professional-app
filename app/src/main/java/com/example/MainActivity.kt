package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AppTab
import com.example.ui.AsmrStudioViewModel
import com.example.ui.StudioEvent
import com.example.ui.screens.PromptsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.screens.VideosScreen
import com.example.ui.theme.AsmrStudioTheme
import com.example.ui.theme.BlossomPinkLight
import com.example.ui.theme.GoldenSunlight

class MainActivity : ComponentActivity() {

    private val viewModel: AsmrStudioViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AsmrStudioTheme {
                AsmrProfessionalApp(viewModel = viewModel)
            }
        }
    }
}

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val navItems = listOf(
    NavItem(
        tab = AppTab.STUDIO,
        labelRes = R.string.tab_studio,
        selectedIcon = Icons.Rounded.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_studio"
    ),
    NavItem(
        tab = AppTab.PROMPTS,
        labelRes = R.string.tab_prompts,
        selectedIcon = Icons.Rounded.Description,
        unselectedIcon = Icons.Outlined.Description,
        testTag = "nav_prompts"
    ),
    NavItem(
        tab = AppTab.VIDEOS,
        labelRes = R.string.tab_exports,
        selectedIcon = Icons.Rounded.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary,
        testTag = "nav_videos"
    )
)

@Composable
private fun AsmrProfessionalApp(viewModel: AsmrStudioViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is StudioEvent.Toast -> {
                    snackbarHostState.showSnackbar(event.message)
                }
            }
        }
    }

    // Back press on secondary tabs returns cleanly to Studio
    BackHandler(enabled = state.activeTab != AppTab.STUDIO) {
        viewModel.selectTab(AppTab.STUDIO)
    }

    val bgBase = MaterialTheme.colorScheme.background
    val washTop = BlossomPinkLight.copy(alpha = 0.14f)
    val washCorner = GoldenSunlight.copy(alpha = 0.08f)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBase)
            .background(
                Brush.radialGradient(
                    colors = listOf(washTop, washCorner, Color.Transparent),
                    radius = 900f
                )
            )
    ) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                        tonalElevation = 2.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        navItems.forEach { item ->
                            val selected = state.activeTab == item.tab
                            val badgeCount = when (item.tab) {
                                AppTab.PROMPTS -> state.sceneCount
                                AppTab.VIDEOS -> state.exports.size
                                else -> 0
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (badgeCount > 0) {
                                                Badge(
                                                    containerColor = if (selected) MaterialTheme.colorScheme.secondary
                                                    else MaterialTheme.colorScheme.surfaceContainerHighest,
                                                    contentColor = if (selected) Color.White
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                ) {
                                                    Text("$badgeCount")
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes)
                                        )
                                    }
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        navItems.forEach { item ->
                            val selected = state.activeTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Crossfade(
                        targetState = state.activeTab,
                        label = "tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            AppTab.STUDIO -> StudioScreen(
                                state = state,
                                onSelectPreset = viewModel::applyPreset,
                                onTitleChange = viewModel::updateTitle,
                                onKeywordsChange = viewModel::updateKeywords,
                                onSceneCountChange = viewModel::updateSceneCount,
                                onDurationChange = viewModel::updateSceneDuration,
                                onResolutionChange = viewModel::updateResolution,
                                onFpsChange = viewModel::updateFps,
                                onAspectChange = viewModel::updateAspectRatio,
                                onToggleAmbient = viewModel::toggleAmbientAudio,
                                onSelectAmbient = viewModel::selectAmbientProfile,
                                onToggleAudition = viewModel::toggleAudition,
                                onPhotosPicked = viewModel::addCustomPhotos,
                                onRemovePhoto = viewModel::removeCustomPhoto,
                                onClearPhotos = viewModel::clearCustomPhotos,
                                onGenerateVideo = viewModel::generateVideo,
                                onCancelGeneration = viewModel::cancelGeneration,
                                onOpenPrompts = { viewModel.selectTab(AppTab.PROMPTS) },
                                onOpenPreview = { viewModel.selectTab(AppTab.VIDEOS) }
                            )

                            AppTab.PROMPTS -> PromptsScreen(
                                state = state,
                                onCopyAll = viewModel::copyAllPrompts,
                                onShareAll = { viewModel.shareAllPrompts(context) },
                                onCopyScene = viewModel::copySinglePrompt,
                                onEditScene = viewModel::openSceneEditor,
                                onDismissEdit = viewModel::dismissSceneEditor,
                                onSaveEdit = viewModel::saveScenePrompt,
                                onResetOverrides = viewModel::resetSceneOverrides
                            )

                            AppTab.VIDEOS -> VideosScreen(
                                state = state,
                                onSelectRecord = viewModel::selectVideoForPlayback,
                                onSaveToGallery = viewModel::saveVideoToGallery,
                                onShare = { record -> viewModel.shareVideo(context, record) },
                                onDelete = viewModel::deleteExport,
                                onGenerateFromPreview = viewModel::generateVideo
                            )
                        }
                    }
                }
            }
        }
    }
}
