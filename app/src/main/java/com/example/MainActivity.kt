package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.YasminDestination
import com.example.core.configureAppCheck
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.ForgeScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.DeepRoyalContainer
import com.example.ui.theme.ElectricViolet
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

        enableEdgeToEdge()
        appContainer = YasminAppContainer(applicationContext)

        setContent {
            LiaNovaTheme {
                val yasminViewModel: YasminViewModel = viewModel(
                    factory = YasminViewModel.Factory(appContainer)
                )
                MainAppStructure(viewModel = yasminViewModel)
            }
        }
    }
}

private data class NavTabSpec(
    val destination: YasminDestination,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val YasminNavTabs = listOf(
    NavTabSpec(YasminDestination.HOME, Icons.Filled.Home, Icons.Outlined.Home),
    NavTabSpec(YasminDestination.FORGE, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
    NavTabSpec(YasminDestination.VOICE, Icons.Filled.GraphicEq, Icons.Outlined.GraphicEq),
    NavTabSpec(YasminDestination.SETTINGS, Icons.Filled.Settings, Icons.Outlined.Settings),
    NavTabSpec(YasminDestination.ABOUT, Icons.Filled.Info, Icons.Outlined.Info)
)

@Composable
fun MainAppStructure(viewModel: YasminViewModel) {
    var currentDestination by rememberSaveable { mutableStateOf(YasminDestination.HOME) }

    // Return to Home on system Back from secondary tabs
    BackHandler(enabled = currentDestination != YasminDestination.HOME) {
        currentDestination = YasminDestination.HOME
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
                        YasminNavTabs.forEach { tab ->
                            val selected = currentDestination == tab.destination
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = tab.destination },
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
                            viewModel = viewModel,
                            onNavigate = { currentDestination = it }
                        )
                    }
                }
            }
        } else {
            Scaffold(
                containerColor = ObsidianVoid,
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MidnightVelvet,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        YasminNavTabs.forEach { tab ->
                            val selected = currentDestination == tab.destination
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentDestination = tab.destination },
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
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = StarlightWhite,
                                    selectedTextColor = ElectricViolet,
                                    indicatorColor = DeepRoyalContainer,
                                    unselectedIconColor = MistLavender,
                                    unselectedTextColor = MistLavender
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    DestinationHost(
                        destination = currentDestination,
                        viewModel = viewModel,
                        onNavigate = { currentDestination = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun DestinationHost(
    destination: YasminDestination,
    viewModel: YasminViewModel,
    onNavigate: (YasminDestination) -> Unit
) {
    when (destination) {
        YasminDestination.HOME -> HomeScreen(
            viewModel = viewModel,
            onOpenVoiceTab = { onNavigate(YasminDestination.VOICE) }
        )
        YasminDestination.FORGE -> ForgeScreen(viewModel = viewModel)
        YasminDestination.VOICE -> VoiceAssistantScreen(viewModel = viewModel)
        YasminDestination.SETTINGS -> SettingsScreen(viewModel = viewModel)
        YasminDestination.ABOUT -> AboutScreen(viewModel = viewModel)
    }
}
