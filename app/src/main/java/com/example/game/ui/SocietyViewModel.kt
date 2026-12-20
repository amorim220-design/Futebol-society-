package com.example.game.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.example.game.data.ProfileStore
import com.example.game.engine.CameraMode
import com.example.game.engine.CareerProgress
import com.example.game.engine.CareerRules
import com.example.game.engine.CustomPlayerAppearance
import com.example.game.engine.Difficulty
import com.example.game.engine.GameSettings
import com.example.game.engine.GraphicsQuality
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchPerformance
import com.example.game.engine.MatchPhase
import com.example.game.engine.MatchReward
import com.example.game.engine.SocietyEngine
import com.example.game.engine.SoundEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class AppScreen { HOME, CUSTOMIZE, CAREER, SETTINGS, MATCH }

data class AppUiState(
    val screen: AppScreen = AppScreen.HOME,
    val appearance: CustomPlayerAppearance = CustomPlayerAppearance(),
    val career: CareerProgress = CareerProgress(),
    val settings: GameSettings = GameSettings(),
    val lastReward: MatchReward? = null
)

/**
 * Coordena motor, som, menus e o perfil persistente do jogador (aparência + carreira).
 */
class SocietyViewModel(application: Application) : AndroidViewModel(application) {

    private val store = ProfileStore(application)
    private val soundEngine = SoundEngine()
    val engine = SocietyEngine(soundEngine)

    private val _hudState = MutableStateFlow(HudUiState())
    val hudState: StateFlow<HudUiState> = _hudState.asStateFlow()

    private val _appState = MutableStateFlow(
        AppUiState(
            appearance = store.loadAppearance(),
            career = store.loadCareer(),
            settings = store.loadSettings()
        )
    )
    val appState: StateFlow<AppUiState> = _appState.asStateFlow()

    private var rewardClaimedForMatch = true

    init {
        // Aparência salva pode conter item ainda bloqueado se o progresso foi apagado.
        val career = _appState.value.career
        val safeAppearance = _appState.value.appearance.sanitized(career.level)
        _appState.update { it.copy(appearance = safeAppearance) }
        applyProfileToEngine()
        applySettingsToEngine(_appState.value.settings)
        engine.setPaused(true)
    }

    fun publishHud(state: HudUiState) {
        _hudState.value = state
        if (state.phase == MatchPhase.FULL_TIME && !rewardClaimedForMatch) {
            rewardClaimedForMatch = true
            val performance = MatchPerformance(
                homeScore = state.homeScore,
                awayScore = state.awayScore,
                p1Goals = state.p1Goals,
                p1Assists = state.p1Assists,
                p1Passes = state.p1Passes,
                p1Dribbles = state.p1Dribbles
            )
            val (updatedCareer, reward) = CareerRules.applyMatch(_appState.value.career, performance)
            store.saveCareer(updatedCareer)
            _appState.update { it.copy(career = updatedCareer, lastReward = reward) }
            applyProfileToEngine()
        }
    }

    fun navigate(screen: AppScreen) {
        if (screen != AppScreen.MATCH) {
            engine.setPaused(true)
        }
        _appState.update { it.copy(screen = screen) }
    }

    fun startMatch() {
        applyProfileToEngine()
        applySettingsToEngine(_appState.value.settings)
        rewardClaimedForMatch = false
        _appState.update { it.copy(screen = AppScreen.MATCH, lastReward = null) }
        engine.restartMatch()
        _hudState.value = HudUiState(
            difficulty = _appState.value.settings.difficulty,
            cameraMode = _appState.value.settings.cameraMode,
            soundEnabled = _appState.value.settings.soundEnabled,
            showRuleHint = _appState.value.settings.showHints,
            showFps = _appState.value.settings.showFps
        )
    }

    fun exitMatchToHome() {
        engine.setPaused(true)
        _appState.update { it.copy(screen = AppScreen.HOME) }
    }

    fun updateAppearance(appearance: CustomPlayerAppearance) {
        val safe = appearance.sanitized(_appState.value.career.level)
        store.saveAppearance(safe)
        _appState.update { it.copy(appearance = safe) }
        applyProfileToEngine()
    }

    fun updateSettings(settings: GameSettings) {
        store.saveSettings(settings)
        _appState.update { it.copy(settings = settings) }
        applySettingsToEngine(settings)
        _hudState.update {
            it.copy(
                difficulty = settings.difficulty,
                cameraMode = settings.cameraMode,
                soundEnabled = settings.soundEnabled,
                showRuleHint = settings.showHints,
                showFps = settings.showFps
            )
        }
    }

    fun resetProgress() {
        store.resetCareerAndAppearance()
        _appState.update {
            it.copy(
                appearance = CustomPlayerAppearance(),
                career = CareerProgress(),
                lastReward = null
            )
        }
        applyProfileToEngine()
    }

    private fun applyProfileToEngine() {
        val state = _appState.value
        engine.applyPlayerProfile(
            appearance = state.appearance.toPlayerAppearance(state.career.level),
            attributes = state.career.attributes
        )
    }

    private fun applySettingsToEngine(settings: GameSettings) {
        engine.difficulty = settings.difficulty
        engine.cameraMode = settings.cameraMode
        engine.setSoundEnabled(settings.soundEnabled)
        engine.showRuleHint = settings.showHints
        engine.showFps = settings.showFps
        engine.graphicsQuality = settings.graphicsQuality
    }

    fun onJoystickMove(dx: Float, dz: Float) {
        engine.input.moveX = dx
        engine.input.moveZ = dz
    }

    fun onSprintChanged(pressed: Boolean) {
        engine.input.isSprinting = pressed
    }

    fun onPassTap() {
        engine.input.passPressed = true
    }

    fun onDribbleTap() {
        engine.input.dribblePressed = true
    }

    fun onShootPressStart() {
        engine.input.isChargingShot = true
    }

    fun onShootRelease() {
        engine.input.isChargingShot = false
        engine.input.shootReleased = true
    }

    fun togglePause() {
        engine.togglePause()
        _hudState.update { it.copy(phase = engine.phase) }
    }

    fun setPaused(paused: Boolean) {
        engine.setPaused(paused)
        _hudState.update { it.copy(phase = engine.phase) }
    }

    fun restartMatch() {
        startMatch()
    }

    fun setDifficulty(difficulty: Difficulty) {
        updateSettings(_appState.value.settings.copy(difficulty = difficulty))
    }

    fun toggleCameraMode() {
        val next = if (engine.cameraMode == CameraMode.BROADCAST) {
            CameraMode.DYNAMIC
        } else {
            CameraMode.BROADCAST
        }
        setCameraMode(next)
    }

    fun setCameraMode(mode: CameraMode) {
        updateSettings(_appState.value.settings.copy(cameraMode = mode))
    }

    fun toggleSound() {
        updateSettings(
            _appState.value.settings.copy(soundEnabled = !_appState.value.settings.soundEnabled)
        )
    }

    fun toggleRuleHint() {
        updateSettings(
            _appState.value.settings.copy(showHints = !_appState.value.settings.showHints)
        )
    }

    fun setGraphicsQuality(quality: GraphicsQuality) {
        updateSettings(_appState.value.settings.copy(graphicsQuality = quality))
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }
}
