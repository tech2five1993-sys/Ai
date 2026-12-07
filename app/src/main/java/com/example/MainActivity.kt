package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.YasminDestination
import com.example.core.configureAppCheck
import com.example.ui.components.AnimatedOrbStyleCanvas
import com.example.ui.components.StartupPermissionsDialog
import com.example.ui.components.neumorphicSurface
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ForgeScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiveTalkScreen
import com.example.ui.screens.SettingsNavigationState
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AmethystSurface
import com.example.ui.theme.AmberPending
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.DimIndigoOutline
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.GlowingBorderColor
import com.example.ui.theme.LiaNovaTheme
import com.example.ui.theme.MidnightVelvet
import com.example.ui.theme.MistLavender
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.StarlightWhite
import com.example.viewmodel.YasminViewModel

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: YasminAppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1 (REQUIRED): Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        appContainer = YasminAppContainer(applicationContext)

        setContent {
            val yasminViewModel: YasminViewModel = viewModel(
                factory = YasminViewModel.Factory(appContainer)
            )
            val currentSettings by yasminViewModel.settings.collectAsStateWithLifecycle()
            LiaNovaTheme(themeMode = currentSettings.themeMode) {
                MainAppStructure(viewModel = yasminViewModel)
            }
        }
    }
}

private data class RailTabSpec(
    val destination: YasminDestination,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val RailTabs = listOf(
    RailTabSpec(YasminDestination.HOME, Icons.Filled.Home, Icons.Outlined.Home),
    RailTabSpec(YasminDestination.CHAT, Icons.AutoMirrored.Filled.Chat, Icons.AutoMirrored.Outlined.Chat),
    RailTabSpec(YasminDestination.LIVE_ORB, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    RailTabSpec(YasminDestination.HISTORY, Icons.Filled.History, Icons.Outlined.History),
    RailTabSpec(YasminDestination.SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
fun MainAppStructure(viewModel: YasminViewModel) {
    var currentDestination by rememberSaveable { mutableStateOf(YasminDestination.HOME) }
    var previousDestination by rememberSaveable { mutableStateOf(YasminDestination.HOME) }
    var diagnosticsTrigger by rememberSaveable { mutableStateOf(0) }
    var didShowStartupPermissions by rememberSaveable { mutableStateOf(false) }
    var showStartupPermissionsDialog by rememberSaveable { mutableStateOf(false) }
    val settingsNavState = remember { SettingsNavigationState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val avatarSnapshot by viewModel.avatarSnapshot.collectAsStateWithLifecycle()
    val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
    val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshPermissions()
        if (!didShowStartupPermissions) {
            didShowStartupPermissions = true
            if (viewModel.permissionStatus.value.missingRuntimeCount > 0) {
                showStartupPermissionsDialog = true
            }
        }
    }

    fun navigateTo(target: YasminDestination) {
        if (target == currentDestination) {
            // Re-tapping Settings tab while inside a sub-screen returns cleanly to Settings Hub
            if (target == YasminDestination.SETTINGS && settingsNavState.canGoBack) {
                settingsNavState.resetToHub()
            }
            return
        }
        if (currentDestination != YasminDestination.FORGE) {
            previousDestination = currentDestination
        }
        currentDestination = target
    }

    fun openDiagnostics() {
        diagnosticsTrigger += 1
        navigateTo(YasminDestination.SETTINGS)
    }

    BackHandler(enabled = currentDestination != YasminDestination.HOME) {
        currentDestination = if (currentDestination == YasminDestination.FORGE) {
            previousDestination
        } else {
            YasminDestination.HOME
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        val useNavRail = maxWidth >= 600.dp

        if (useNavRail) {
            Scaffold(
                containerColor = ObsidianVoid,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MidnightVelvet,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        RailTabs.forEach { tab ->
                            val selected = currentDestination == tab.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(tab.destination) },
                                modifier = Modifier.testTag("nav_tab_${tab.destination.route}"),
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.destination.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.destination.label,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = StarlightWhite,
                                    selectedTextColor = ElectricViolet,
                                    indicatorColor = DeepRoyalContainer,
                                    unselectedIconColor = MistLavender,
                                    unselectedTextColor = MistLavender
                                )
                            )
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        DestinationHost(
                            destination = currentDestination,
                            previousDestination = previousDestination,
                            settingsNavState = settingsNavState,
                            viewModel = viewModel,
                            diagnosticsTrigger = diagnosticsTrigger,
                            onConsumeDiagnosticsTrigger = { diagnosticsTrigger = 0 },
                            onOpenDiagnostics = { openDiagnostics() },
                            onNavigate = { navigateTo(it) }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = ObsidianVoid,
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    DestinationHost(
                        destination = currentDestination,
                        previousDestination = previousDestination,
                        settingsNavState = settingsNavState,
                        viewModel = viewModel,
                        diagnosticsTrigger = diagnosticsTrigger,
                        onConsumeDiagnosticsTrigger = { diagnosticsTrigger = 0 },
                        onOpenDiagnostics = { openDiagnostics() },
                        onNavigate = { navigateTo(it) }
                    )

                    // Floating Translucent Capsule Bottom Navigation matching LIA screenshots
                    FloatingCapsuleBottomBar(
                        current = currentDestination,
                        orbStyle = settings.orbStyle,
                        avatarState = avatarSnapshot.state,
                        audioLevel = voiceState.audioLevel,
                        reduceMotion = settings.reduceMotion,
                        onSelect = { navigateTo(it) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (showStartupPermissionsDialog) {
        StartupPermissionsDialog(
            status = permissionStatus,
            onRefreshPermissions = { viewModel.refreshPermissions() },
            onOpenAppSettings = { viewModel.openAppDetailsSettings() },
            onOpenAccessibilitySettings = { viewModel.openAccessibilitySettings() },
            onOpenNotificationListenerSettings = { viewModel.openNotificationSettings() },
            onDismiss = { showStartupPermissionsDialog = false }
        )
    }
}

@Composable
private fun FloatingCapsuleBottomBar(
    current: YasminDestination,
    orbStyle: com.example.core.OrbStyle,
    avatarState: com.example.core.AvatarState,
    audioLevel: Float,
    reduceMotion: Boolean,
    onSelect: (YasminDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .neumorphicSurface(cornerRadius = 999.dp, elevation = 10.dp)
                .border(1.1.dp, GlowingBorderColor, RoundedCornerShape(999.dp)),
            shape = RoundedCornerShape(999.dp),
            color = AmethystSurface.copy(alpha = 0.94f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                CapsuleNavItem(
                    label = "Home",
                    icon = if (current == YasminDestination.HOME) Icons.Filled.Home else Icons.Outlined.Home,
                    selected = current == YasminDestination.HOME,
                    onClick = { onSelect(YasminDestination.HOME) },
                    modifier = Modifier.weight(1f).testTag("nav_tab_home")
                )
                CapsuleNavItem(
                    label = "Chat",
                    icon = if (current == YasminDestination.CHAT) Icons.AutoMirrored.Filled.Chat else Icons.AutoMirrored.Outlined.Chat,
                    selected = current == YasminDestination.CHAT,
                    onClick = { onSelect(YasminDestination.CHAT) },
                    modifier = Modifier.weight(1f).testTag("nav_tab_chat")
                )

                // Spacer slot for center elevated animated Orb
                Spacer(modifier = Modifier.width(68.dp))

                CapsuleNavItem(
                    label = "History",
                    icon = if (current == YasminDestination.HISTORY) Icons.Filled.History else Icons.Outlined.History,
                    selected = current == YasminDestination.HISTORY,
                    onClick = { onSelect(YasminDestination.HISTORY) },
                    modifier = Modifier.weight(1f).testTag("nav_tab_history")
                )
                CapsuleNavItem(
                    label = "Settings",
                    icon = if (current == YasminDestination.SETTINGS) Icons.Filled.Settings else Icons.Outlined.Settings,
                    selected = current == YasminDestination.SETTINGS,
                    onClick = { onSelect(YasminDestination.SETTINGS) },
                    modifier = Modifier.weight(1f).testTag("nav_tab_settings")
                )
            }
        }

        // Center Raised Live Animated Orb Button
        Box(
            modifier = Modifier
                .offset(y = (-12).dp)
                .size(66.dp)
                .neumorphicSurface(cornerRadius = 999.dp, elevation = 10.dp)
                .clip(CircleShape)
                .background(AmethystSurface)
                .border(
                    width = if (current == YasminDestination.LIVE_ORB) 2.2.dp else 1.4.dp,
                    color = if (current == YasminDestination.LIVE_ORB) ElectricViolet else DimIndigoOutline,
                    shape = CircleShape
                )
                .clickable { onSelect(YasminDestination.LIVE_ORB) }
                .testTag("nav_tab_live_orb"),
            contentAlignment = Alignment.Center
        ) {
            AnimatedOrbStyleCanvas(
                style = orbStyle,
                state = avatarState,
                audioLevel = audioLevel,
                reduceMotion = reduceMotion,
                size = 62.dp
            )
        }
    }
}

@Composable
private fun CapsuleNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeTint = if (selected) ElectricViolet else MistLavender.copy(alpha = 0.78f)
    Column(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = activeTint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = activeTint
        )
        if (selected) {
            Box(
                modifier = Modifier
                    .padding(top = 2.dp)
                    .width(16.dp)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(ElectricViolet)
            )
        }
    }
}

@Composable
private fun DestinationHost(
    destination: YasminDestination,
    previousDestination: YasminDestination,
    settingsNavState: SettingsNavigationState,
    viewModel: YasminViewModel,
    diagnosticsTrigger: Int,
    onConsumeDiagnosticsTrigger: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onNavigate: (YasminDestination) -> Unit
) {
    when (destination) {
        YasminDestination.HOME -> HomeScreen(
            viewModel = viewModel,
            onNavigate = onNavigate
        )
        YasminDestination.CHAT -> ChatScreen(
            viewModel = viewModel,
            onOpenLiveTalk = { onNavigate(YasminDestination.LIVE_ORB) }
        )
        YasminDestination.LIVE_ORB -> LiveTalkScreen(
            viewModel = viewModel,
            onClose = { onNavigate(YasminDestination.HOME) },
            onOpenDiagnostics = onOpenDiagnostics
        )
        YasminDestination.HISTORY -> HistoryScreen(
            viewModel = viewModel,
            onOpenChat = { onNavigate(YasminDestination.CHAT) }
        )
        YasminDestination.SETTINGS -> SettingsScreen(
            viewModel = viewModel,
            onNavigateRoot = onNavigate,
            navState = settingsNavState,
            openDiagnosticsTrigger = diagnosticsTrigger,
            onConsumeDiagnosticsTrigger = onConsumeDiagnosticsTrigger
        )
        YasminDestination.FORGE -> ForgeScreen(
            viewModel = viewModel,
            onBack = { onNavigate(previousDestination) }
        )
    }
}
