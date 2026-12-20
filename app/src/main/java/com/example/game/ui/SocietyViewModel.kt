package com.example.game.ui

import androidx.lifecycle.ViewModel
import com.example.game.engine.CameraMode
import com.example.game.engine.Difficulty
import com.example.game.engine.HudUiState
import com.example.game.engine.SocietyEngine
import com.example.game.engine.SoundEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates lifecycle-safe game engine, sound engine, and throttled Compose HUD state.
 */
class SocietyViewModel : ViewModel() {

    private val soundEngine = SoundEngine()
    val engine = SocietyEngine(soundEngine)

    private val _hudState = MutableStateFlow(HudUiState())
    val hudState: StateFlow<HudUiState> = _hudState.asStateFlow()

    fun publishHud(state: HudUiState) {
        _hudState.value = state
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
        _hudState.value = _hudState.value.copy(phase = engine.phase)
    }

    fun setPaused(paused: Boolean) {
        engine.setPaused(paused)
        _hudState.value = _hudState.value.copy(phase = engine.phase)
    }

    fun restartMatch() {
        engine.restartMatch()
    }

    fun setDifficulty(difficulty: Difficulty) {
        engine.difficulty = difficulty
        _hudState.value = _hudState.value.copy(difficulty = difficulty)
    }

    fun toggleCameraMode() {
        val next = if (engine.cameraMode == CameraMode.BROADCAST) CameraMode.DYNAMIC else CameraMode.BROADCAST
        engine.cameraMode = next
        _hudState.value = _hudState.value.copy(cameraMode = next)
    }

    fun setCameraMode(mode: CameraMode) {
        engine.cameraMode = mode
        _hudState.value = _hudState.value.copy(cameraMode = mode)
    }

    fun toggleSound() {
        val next = !engine.isSoundEnabled()
        engine.setSoundEnabled(next)
        _hudState.value = _hudState.value.copy(soundEnabled = next)
    }

    fun toggleRuleHint() {
        val next = !engine.showRuleHint
        engine.showRuleHint = next
        _hudState.value = _hudState.value.copy(showRuleHint = next)
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }
}
