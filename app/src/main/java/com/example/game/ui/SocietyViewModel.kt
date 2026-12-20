package com.example.game.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.game.data.PlayerProfileRepository
import com.example.game.engine.AppScreen
import com.example.game.engine.CameraMode
import com.example.game.engine.ClubCatalog
import com.example.game.engine.ClubInfo
import com.example.game.engine.Difficulty
import com.example.game.engine.GameMode
import com.example.game.engine.HudUiState
import com.example.game.engine.MatchRewardSummary
import com.example.game.engine.PlayerProfile
import com.example.game.engine.SocietyEngine
import com.example.game.engine.SoundEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PlayerAttribute { PACE, SHOOTING, DRIBBLING, PASSING, STAMINA }

/**
 * Central ViewModel coordinating persistent local PlayerProfile (DataStore),
 * Main Menu / Customizer / Evolution / Championship navigation, and the 3D engine.
 */
class SocietyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PlayerProfileRepository(application.applicationContext)
    private val soundEngine = SoundEngine()

    val engine: SocietyEngine = SocietyEngine(
        sound = soundEngine,
        onMatchCompleted = { mode, homeScore, awayScore, p1Goals, p1Passes, p1Dribbles ->
            handleMatchCompleted(mode, homeScore, awayScore, p1Goals, p1Passes, p1Dribbles)
        }
    )

    private val _screen = MutableStateFlow(AppScreen.MENU)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _profile = MutableStateFlow(PlayerProfile())
    val profile: StateFlow<PlayerProfile> = _profile.asStateFlow()

    private val _hudState = MutableStateFlow(HudUiState())
    val hudState: StateFlow<HudUiState> = _hudState.asStateFlow()

    private val _selectedRival = MutableStateFlow(ClubCatalog.rivals[0])
    val selectedRival: StateFlow<ClubInfo> = _selectedRival.asStateFlow()

    private val _selectedDifficulty = MutableStateFlow(Difficulty.PRO)
    val selectedDifficulty: StateFlow<Difficulty> = _selectedDifficulty.asStateFlow()

    private val _lastReward = MutableStateFlow<MatchRewardSummary?>(null)
    val lastReward: StateFlow<MatchRewardSummary?> = _lastReward.asStateFlow()

    init {
        viewModelScope.launch {
            repository.profileFlow.collect { saved ->
                _profile.value = saved
                engine.applyProfile(saved)
            }
        }
    }

    fun publishHud(state: HudUiState) {
        _hudState.value = state
    }

    fun navigateTo(target: AppScreen) {
        _screen.value = target
        when (target) {
            AppScreen.MENU, AppScreen.EVOLUTION, AppScreen.QUICK_MATCH_SETUP, AppScreen.CHAMPIONSHIP_BRACKET -> {
                engine.enterMenuPreview()
            }
            AppScreen.CUSTOMIZE -> {
                engine.enterCustomizeShowcase()
            }
            AppScreen.PLAYING -> Unit
        }
    }

    fun selectRival(club: ClubInfo) {
        _selectedRival.value = club
    }

    fun selectDifficulty(diff: Difficulty) {
        _selectedDifficulty.value = diff
        engine.difficulty = diff
    }

    fun startTraining() {
        _lastReward.value = null
        _screen.value = AppScreen.PLAYING
        engine.startSession(GameMode.TRAINING, ClubCatalog.rivals[0], Difficulty.CASUAL)
    }

    fun startQuickMatch() {
        _lastReward.value = null
        _screen.value = AppScreen.PLAYING
        engine.startSession(GameMode.QUICK_MATCH, _selectedRival.value, _selectedDifficulty.value)
    }

    fun startCurrentCupMatch() {
        val prof = _profile.value
        val stage = prof.cupStage.coerceIn(0, 2)
        val rivalId = prof.cupRivalIds.getOrElse(stage) { stage }
        val rival = ClubCatalog.rivals.firstOrNull { it.id == rivalId } ?: ClubCatalog.rivals[0]
        val cupDiff = when (stage) {
            0 -> Difficulty.CASUAL
            1 -> Difficulty.PRO
            else -> Difficulty.LEGEND
        }
        _lastReward.value = null
        _screen.value = AppScreen.PLAYING
        engine.startSession(GameMode.CHAMPIONSHIP, rival, cupDiff)
    }

    fun startNewCup() {
        val shuffled = ClubCatalog.rivals.shuffled().take(3).map { it.id }
        updateProfile {
            it.copy(
                cupStage = 0,
                cupRivalIds = shuffled,
                cupHistoryScores = emptyList()
            )
        }
    }

    fun updateProfile(transform: (PlayerProfile) -> PlayerProfile) {
        val updated = transform(_profile.value)
        _profile.value = updated
        engine.applyProfile(updated)
        viewModelScope.launch {
            repository.saveProfile(updated)
        }
    }

    fun upgradeAttribute(attribute: PlayerAttribute) {
        val cur = _profile.value
        if (cur.skillPoints <= 0) return
        val updated = when (attribute) {
            PlayerAttribute.PACE -> if (cur.paceLevel < 20) cur.copy(paceLevel = cur.paceLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.SHOOTING -> if (cur.shootingLevel < 20) cur.copy(shootingLevel = cur.shootingLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.DRIBBLING -> if (cur.dribblingLevel < 20) cur.copy(dribblingLevel = cur.dribblingLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.PASSING -> if (cur.passingLevel < 20) cur.copy(passingLevel = cur.passingLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.STAMINA -> if (cur.staminaLevel < 20) cur.copy(staminaLevel = cur.staminaLevel + 1, skillPoints = cur.skillPoints - 1) else return
        }
        soundEngine.playLevelUp()
        _profile.value = updated
        engine.applyProfile(updated)
        viewModelScope.launch {
            repository.saveProfile(updated)
        }
    }

    private fun handleMatchCompleted(
        mode: GameMode,
        homeScore: Int,
        awayScore: Int,
        p1Goals: Int,
        p1Passes: Int,
        p1Dribbles: Int
    ) {
        val cur = _profile.value
        val won = homeScore > awayScore
        val drew = homeScore == awayScore

        var xpGained = when (mode) {
            GameMode.TRAINING -> (p1Goals * 35 + p1Passes * 6 + p1Dribbles * 10).coerceAtLeast(15)
            GameMode.QUICK_MATCH -> 40 + p1Goals * 45 + p1Passes * 8 + p1Dribbles * 12 + (if (won) 90 else if (drew) 35 else 0)
            GameMode.CHAMPIONSHIP -> 65 + p1Goals * 50 + p1Passes * 10 + p1Dribbles * 14 + (if (won) 120 else 0)
        }

        var newCupStage = cur.cupStage
        var newCupScores = cur.cupHistoryScores
        var newTrophies = cur.trophiesWon
        var wonTrophy = false

        if (mode == GameMode.CHAMPIONSHIP && cur.cupStage in 0..2) {
            val rival = engine.awayClub
            newCupScores = cur.cupHistoryScores + "${rival.code} $homeScore-$awayScore"
            if (won) {
                if (cur.cupStage == 2) {
                    newCupStage = 3 // CHAMPION!
                    newTrophies++
                    wonTrophy = true
                    xpGained += 250
                } else {
                    newCupStage = cur.cupStage + 1
                }
            } else {
                newCupStage = -1 // Eliminated
            }
        }

        var level = cur.level
        var xp = cur.xp + xpGained
        var levelsGained = 0
        var pointsGained = 0
        while (true) {
            val needed = 120 + (level - 1) * 55
            if (xp >= needed && level < 99) {
                xp -= needed
                level++
                levelsGained++
                pointsGained += 2
            } else {
                break
            }
        }

        if (levelsGained > 0 || wonTrophy) {
            soundEngine.playLevelUp()
        }

        val updated = cur.copy(
            level = level,
            xp = xp,
            skillPoints = cur.skillPoints + pointsGained,
            careerGoals = cur.careerGoals + p1Goals,
            careerPasses = cur.careerPasses + p1Passes,
            careerDribbles = cur.careerDribbles + p1Dribbles,
            matchesPlayed = cur.matchesPlayed + (if (mode == GameMode.TRAINING) 0 else 1),
            trophiesWon = newTrophies,
            cupStage = newCupStage,
            cupHistoryScores = newCupScores
        )
        _profile.value = updated
        engine.applyProfile(updated)
        _lastReward.value = MatchRewardSummary(
            xpGained = xpGained,
            levelsGained = levelsGained,
            pointsGained = pointsGained,
            p1Goals = p1Goals,
            wonCupTrophy = wonTrophy
        )
        viewModelScope.launch {
            repository.saveProfile(updated)
        }
    }

    fun finishTrainingEarly() = engine.finishTrainingEarly()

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

    fun onAppBackgrounded() {
        if (_screen.value == AppScreen.PLAYING) {
            setPaused(true)
        }
        soundEngine.setCrowdAmbiencePlaying(false)
    }

    fun onAppForegrounded() {
        if (_screen.value == AppScreen.PLAYING &&
            engine.isSoundEnabled() &&
            engine.phase != com.example.game.engine.MatchPhase.PAUSED &&
            engine.phase != com.example.game.engine.MatchPhase.FULL_TIME
        ) {
            soundEngine.setCrowdAmbiencePlaying(true)
        }
    }

    fun restartMatch() {
        _lastReward.value = null
        engine.restartMatch()
    }

    fun returnToMenu() {
        _lastReward.value = null
        navigateTo(AppScreen.MENU)
    }

    fun openCupBracketAfterMatch() {
        _lastReward.value = null
        navigateTo(AppScreen.CHAMPIONSHIP_BRACKET)
    }

    fun setDifficulty(difficulty: Difficulty) {
        _selectedDifficulty.value = difficulty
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
