package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.game.gl.SocietyGlView
import com.example.game.gl.SocietyRenderer
import com.example.game.ui.AppScreen
import com.example.game.ui.BroadcastHudOverlay
import com.example.game.ui.MatchOverlays
import com.example.game.ui.MenuScreens
import com.example.game.ui.SocietyViewModel
import com.example.game.ui.TouchControlsOverlay
import com.example.ui.theme.SocietyTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            SocietyTheme {
                SocietyGameScreen()
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
}

@Composable
fun SocietyGameScreen(
    viewModel: SocietyViewModel = viewModel()
) {
    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val appState by viewModel.appState.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    val appContext = LocalContext.current
    val renderer = remember(viewModel) {
        SocietyRenderer(
            engine = viewModel.engine,
            assets = appContext.assets,
            onHudSnapshot = { snapshot -> viewModel.publishHud(snapshot) }
        )
    }

    val glViewRef = remember { arrayOfNulls<SocietyGlView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> glViewRef[0]?.onResume()
                Lifecycle.Event.ON_PAUSE -> {
                    if (viewModel.appState.value.screen == AppScreen.MATCH) {
                        viewModel.setPaused(true)
                    }
                    glViewRef[0]?.onPause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (appState.screen != AppScreen.MATCH) {
        MenuScreens(
            state = appState,
            onPlay = viewModel::startMatch,
            onNavigate = viewModel::navigate,
            onAppearanceChange = viewModel::updateAppearance,
            onSettingsChange = viewModel::updateSettings,
            onResetProgress = viewModel::resetProgress
        )
        return
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                SocietyGlView(
                    context = context,
                    renderer = renderer,
                    qualityScale = appState.settings.graphicsQuality.internalScale
                ).also { glViewRef[0] = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        TouchControlsOverlay(
            hud = hud,
            onJoystickMove = viewModel::onJoystickMove,
            onSprintChanged = viewModel::onSprintChanged,
            onPassTap = viewModel::onPassTap,
            onDribbleTap = viewModel::onDribbleTap,
            onShootStart = viewModel::onShootPressStart,
            onShootRelease = viewModel::onShootRelease
        )

        BroadcastHudOverlay(
            hud = hud,
            appearance = appState.appearance,
            playerLevel = appState.career.level,
            overall = appState.career.attributes.overall,
            onPauseClick = viewModel::togglePause,
            onCameraClick = viewModel::toggleCameraMode,
            onSoundClick = viewModel::toggleSound,
            onDismissHint = viewModel::toggleRuleHint
        )

        MatchOverlays(
            hud = hud,
            reward = appState.lastReward,
            career = appState.career,
            onResume = viewModel::togglePause,
            onRestart = viewModel::restartMatch,
            onExitToMenu = viewModel::exitMatchToHome,
            onDifficultyChange = viewModel::setDifficulty,
            onCameraModeChange = viewModel::setCameraMode
        )
    }
}
