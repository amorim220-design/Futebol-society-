package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.game.engine.AppScreen
import com.example.game.engine.MatchPhase
import com.example.game.gl.SocietyGlView
import com.example.game.gl.SocietyRenderer
import com.example.game.ui.BroadcastHudOverlay
import com.example.game.ui.ChampionshipBracketScreen
import com.example.game.ui.LeagueScreen
import com.example.game.ui.LocalPortrait
import com.example.game.ui.LocalUiClick
import com.example.game.ui.MainMenuOverlay
import com.example.game.ui.MatchOverlays
import com.example.game.ui.PlayerCustomizeScreen
import com.example.game.ui.PlayerEvolutionScreen
import com.example.game.ui.QuickMatchSetupScreen
import com.example.game.ui.SocietyViewModel
import com.example.game.ui.TouchControlsOverlay
import com.example.game.ui.TrainingHubScreen
import com.example.game.ui.TransferMarketScreen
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
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val hud by viewModel.hudState.collectAsStateWithLifecycle()
    val selectedRival by viewModel.selectedRival.collectAsStateWithLifecycle()
    val selectedDifficulty by viewModel.selectedDifficulty.collectAsStateWithLifecycle()
    val lastReward by viewModel.lastReward.collectAsStateWithLifecycle()
    val portrait by viewModel.portrait.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current

    val appContext = LocalContext.current.applicationContext
    val renderer = remember(viewModel) {
        SocietyRenderer(
            engine = viewModel.engine,
            assets = appContext.assets,
            onHudSnapshot = { snapshot -> viewModel.publishHud(snapshot) },
            onPortrait = { pixels, size -> viewModel.publishPortrait(pixels, size) }
        )
    }

    val glViewRef = remember { arrayOfNulls<SocietyGlView>(1) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    glViewRef[0]?.onResume()
                    viewModel.onAppForegrounded()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    viewModel.onAppBackgrounded()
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

    Box(modifier = Modifier.fillMaxSize()) {
        // Always-live 60fps 3D stadium & custom athlete turntable background
        AndroidView(
            factory = { context ->
                SocietyGlView(context, renderer).also { glViewRef[0] = it }
            },
            modifier = Modifier.fillMaxSize()
        )

        CompositionLocalProvider(LocalPortrait provides portrait, LocalUiClick provides viewModel::playClick) {
        when (screen) {
            AppScreen.MENU -> {
                MainMenuOverlay(
                    profile = profile,
                    onOpenTrainingHub = { viewModel.navigateTo(AppScreen.TRAINING_HUB) },
                    onOpenQuickMatch = { viewModel.navigateTo(AppScreen.QUICK_MATCH_SETUP) },
                    onOpenChampionship = { viewModel.navigateTo(AppScreen.CHAMPIONSHIP_BRACKET) },
                    onOpenLeague = { viewModel.navigateTo(AppScreen.LEAGUE) },
                    onStartPenalties = viewModel::startPenalties,
                    onStartTimeAttack = viewModel::startTimeAttack,
                    onOpenCustomize = { viewModel.navigateTo(AppScreen.CUSTOMIZE) },
                    onOpenEvolution = { viewModel.navigateTo(AppScreen.EVOLUTION) },
                    onOpenTransfers = { viewModel.navigateTo(AppScreen.TRANSFERS) },
                    onToggleSound = viewModel::toggleSound,
                    onToggleMusic = viewModel::toggleMusic
                )
            }

            AppScreen.TRAINING_HUB -> {
                TrainingHubScreen(
                    profile = profile,
                    onSelectDrill = viewModel::startTraining,
                    onOpenEvolution = { viewModel.navigateTo(AppScreen.EVOLUTION) },
                    onBack = { viewModel.navigateTo(AppScreen.MENU) }
                )
            }

            AppScreen.LEAGUE -> {
                LeagueScreen(
                    profile = profile,
                    onPlayRound = viewModel::startLeagueMatch,
                    onNewSeason = viewModel::startNewSeason,
                    onBack = { viewModel.navigateTo(AppScreen.MENU) }
                )
            }

            AppScreen.TRANSFERS -> {
                TransferMarketScreen(
                    profile = profile,
                    onAcceptOffer = viewModel::acceptTransferOffer,
                    onDeclineOffer = viewModel::declineTransferOffer,
                    onBack = { viewModel.navigateTo(AppScreen.MENU) }
                )
            }

            AppScreen.CUSTOMIZE -> {
                PlayerCustomizeScreen(
                    profile = profile,
                    onUpdateProfile = viewModel::updateProfile,
                    onRotateCharacter = viewModel::rotateShowcase,
                    onBack = { viewModel.navigateTo(AppScreen.MENU) }
                )
            }

            AppScreen.EVOLUTION -> {
                PlayerEvolutionScreen(
                    profile = profile,
                    onUpgradeAttribute = viewModel::upgradeAttribute,
                    onBack = { viewModel.navigateTo(AppScreen.MENU) }
                )
            }

            AppScreen.QUICK_MATCH_SETUP -> {
                QuickMatchSetupScreen(
                    currentClubId = profile.currentClubId,
                    selectedRival = selectedRival,
                    selectedDifficulty = selectedDifficulty,
                    onSelectRival = viewModel::selectRival,
                    onSelectDifficulty = viewModel::selectDifficulty,
                    onStartMatch = viewModel::startQuickMatch,
                    onBack = { viewModel.navigateTo(AppScreen.MENU) }
                )
            }

            AppScreen.CHAMPIONSHIP_BRACKET -> {
                ChampionshipBracketScreen(
                    profile = profile,
                    onSelectTournament = viewModel::selectTournament,
                    onPlayNextRound = viewModel::startCurrentCupMatch,
                    onStartNewCup = { viewModel.startNewCup(profile.activeTournament) },
                    onBack = { viewModel.navigateTo(AppScreen.MENU) }
                )
            }

            AppScreen.PLAYING -> {
                BackHandler {
                    if (hud.phase == MatchPhase.FULL_TIME) {
                        viewModel.returnToMenu()
                    } else {
                        viewModel.togglePause()
                    }
                }

                TouchControlsOverlay(
                    hud = hud,
                    onJoystickMove = viewModel::onJoystickMove,
                    onSprintChanged = viewModel::onSprintChanged,
                    onPassStart = viewModel::onPassStart,
                    onPassRelease = viewModel::onPassRelease,
                    onSpecialTap = viewModel::onSpecialTap,
                    onDribbleTap = viewModel::onDribbleTap,
                    onShootStart = viewModel::onShootPressStart,
                    onShootRelease = viewModel::onShootRelease
                )

                BroadcastHudOverlay(
                    hud = hud,
                    profile = profile,
                    onPauseClick = viewModel::togglePause,
                    onCameraClick = viewModel::toggleCameraMode,
                    onFinishTraining = viewModel::finishTrainingEarly,
                    onDismissHint = viewModel::toggleRuleHint
                )

                MatchOverlays(
                    hud = hud,
                    profile = profile,
                    reward = lastReward,
                    onResume = viewModel::togglePause,
                    onRestart = viewModel::restartMatch,
                    onBackToMenu = viewModel::returnToMenu,
                    onContinueCompetition = viewModel::continueCompetition,
                    onOpenTransfers = viewModel::openTransfersAfterMatch,
                    onDifficultyChange = viewModel::setDifficulty,
                    onCameraModeChange = viewModel::setCameraMode
                )
            }
        }
        }
    }
}
