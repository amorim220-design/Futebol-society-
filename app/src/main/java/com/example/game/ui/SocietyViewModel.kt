package com.example.game.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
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
import com.example.game.engine.LeagueSeason
import com.example.game.engine.MatchCompletionPayload
import com.example.game.engine.MatchPhase
import com.example.game.engine.MatchRewardSummary
import com.example.game.engine.PlayerProfile
import com.example.game.engine.SocietyEngine
import com.example.game.engine.SoundEngine
import com.example.game.engine.TournamentType
import com.example.game.engine.TrainingDrill
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

enum class PlayerAttribute { PACE, SHOOTING, DRIBBLING, PASSING, STAMINA }

/**
 * Central ViewModel coordinating persistent local PlayerProfile (DataStore),
 * full Player Career Mode (Training Drills, Club Transfers, Multi-Championships,
 * Match Performance Ratings & MOTM), and the 3D OpenGL ES engine.
 */
class SocietyViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = PlayerProfileRepository(application.applicationContext)
    private val soundEngine = SoundEngine()

    val engine: SocietyEngine = SocietyEngine(
        sound = soundEngine,
        onMatchCompleted = { payload -> handleMatchCompleted(payload) }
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

    private val _portrait = MutableStateFlow<ImageBitmap?>(null)
    val portrait: StateFlow<ImageBitmap?> = _portrait.asStateFlow()
    private var passHold: Job? = null

    init {
        soundEngine.setMusicPlaying(true)
        viewModelScope.launch {
            repository.profileFlow.collect { saved ->
                _profile.value = saved
                soundEngine.enabled = saved.soundOn
                soundEngine.musicEnabled = saved.musicOn
                engine.applyProfile(saved)
                ensureValidSelectedRival(saved.currentClubId)
            }
        }
    }

    private fun ensureValidSelectedRival(currentClubId: Int) {
        if (_selectedRival.value.id == currentClubId) {
            val fallback = ClubCatalog.availableOpponentsFor(currentClubId).firstOrNull()
            if (fallback != null) {
                _selectedRival.value = fallback
            }
        }
    }

    /** Called on the render thread whenever Player 1 changes look. */
    fun publishPortrait(argb: IntArray, size: Int) {
        _portrait.value = Bitmap.createBitmap(argb, size, size, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    fun playClick() = soundEngine.playClick()

    fun publishHud(state: HudUiState) {
        _hudState.value = state
    }

    fun navigateTo(target: AppScreen) {
        _screen.value = target
        soundEngine.setMusicPlaying(target != AppScreen.PLAYING)
        when (target) {
            AppScreen.MENU,
            AppScreen.TRAINING_HUB,
            AppScreen.EVOLUTION,
            AppScreen.TRANSFERS,
            AppScreen.LEAGUE,
            AppScreen.QUICK_MATCH_SETUP,
            AppScreen.CHAMPIONSHIP_BRACKET -> {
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

    fun startTraining(drill: TrainingDrill = TrainingDrill.FREE) {
        _lastReward.value = null
        enterMatch()
        val rival = ClubCatalog.availableOpponentsFor(_profile.value.currentClubId).firstOrNull()
            ?: ClubCatalog.rivals[0]
        engine.startSession(GameMode.TRAINING, rival, Difficulty.CASUAL, drill)
    }

    private fun enterMatch() {
        _screen.value = AppScreen.PLAYING
        soundEngine.setMusicPlaying(false)
    }

    /** Modes without a setup screen use the last rival, or the weakest club available. */
    private fun startArcade(mode: GameMode) {
        ensureValidSelectedRival(_profile.value.currentClubId)
        _lastReward.value = null
        enterMatch()
        engine.startSession(mode, _selectedRival.value, _selectedDifficulty.value)
    }

    fun startPenalties() = startArcade(GameMode.PENALTIES)

    fun startTimeAttack() = startArcade(GameMode.TIME_ATTACK)

    fun startLeagueMatch() {
        val prof = _profile.value
        val rivalId = prof.league.opponentOf(prof.currentClubId) ?: return
        val rival = ClubCatalog.findClub(rivalId)
        val level = when {
            rival.rating >= 86 -> Difficulty.LEGEND
            rival.rating >= 76 -> Difficulty.PRO
            else -> Difficulty.CASUAL
        }
        _lastReward.value = null
        enterMatch()
        engine.startSession(GameMode.LEAGUE, rival, level)
    }

    fun startNewSeason() = updateProfile { it.copy(leagueData = LeagueSeason.new().encode()) }

    fun startQuickMatch() {
        ensureValidSelectedRival(_profile.value.currentClubId)
        _lastReward.value = null
        enterMatch()
        engine.startSession(GameMode.QUICK_MATCH, _selectedRival.value, _selectedDifficulty.value)
    }

    fun selectTournament(type: TournamentType) {
        if (_profile.value.activeTournament == type && _profile.value.cupStage in 0..2) return
        startNewCup(type)
    }

    fun startNewCup(type: TournamentType = _profile.value.activeTournament) {
        val pool = ClubCatalog.availableOpponentsFor(_profile.value.currentClubId)
        val picked = when (type) {
            TournamentType.REGIONAL_CUP -> {
                val lowerMid = pool.take(5).shuffled().take(3).sortedBy { it.rating }
                lowerMid
            }
            TournamentType.NATIONAL_LEAGUE -> {
                val midHigh = pool.drop(1).shuffled().take(3).sortedBy { it.rating }
                midHigh
            }
            TournamentType.CHAMPIONS_SUPERCUP -> {
                pool.takeLast(4).shuffled().take(3).sortedBy { it.rating }
            }
        }.ifEmpty { pool.take(3) }

        val rivalIds = picked.map { it.id }
        updateProfile {
            it.copy(
                activeTournamentId = type.id,
                cupStage = 0,
                cupRivalIds = rivalIds,
                cupHistoryScores = emptyList()
            )
        }
    }

    fun startCurrentCupMatch() {
        val prof = _profile.value
        val stage = prof.cupStage.coerceIn(0, 2)
        val rivalId = prof.cupRivalIds.getOrElse(stage) {
            ClubCatalog.availableOpponentsFor(prof.currentClubId).getOrElse(stage) { ClubCatalog.rivals[0] }.id
        }
        val rival = ClubCatalog.findClub(rivalId).let { club ->
            if (club.id == prof.currentClubId) {
                ClubCatalog.availableOpponentsFor(prof.currentClubId).firstOrNull() ?: ClubCatalog.rivals[0]
            } else {
                club
            }
        }
        val cupDiff = when (prof.activeTournament) {
            TournamentType.REGIONAL_CUP -> when (stage) {
                0 -> Difficulty.CASUAL
                1 -> Difficulty.PRO
                else -> Difficulty.PRO
            }
            TournamentType.NATIONAL_LEAGUE -> when (stage) {
                0 -> Difficulty.PRO
                1 -> Difficulty.PRO
                else -> Difficulty.LEGEND
            }
            TournamentType.CHAMPIONS_SUPERCUP -> when (stage) {
                0 -> Difficulty.PRO
                1 -> Difficulty.LEGEND
                else -> Difficulty.LEGEND
            }
        }
        _lastReward.value = null
        enterMatch()
        engine.startSession(GameMode.CHAMPIONSHIP, rival, cupDiff)
    }

    fun acceptTransferOffer(clubId: Int) {
        val cur = _profile.value
        val targetClub = ClubCatalog.findClub(clubId)
        if (targetClub.id == cur.currentClubId) return
        val updated = cur.copy(
            currentClubId = targetClub.id,
            pendingOfferClubIds = cur.pendingOfferClubIds.filter { it != clubId },
            dismissedOfferClubIds = cur.dismissedOfferClubIds.filter { it != clubId }
        )
        soundEngine.playLevelUp()
        _profile.value = updated
        engine.applyProfile(updated)
        ensureValidSelectedRival(updated.currentClubId)
        viewModelScope.launch {
            repository.saveProfile(updated)
        }
    }

    fun declineTransferOffer(clubId: Int) {
        val cur = _profile.value
        val updated = cur.copy(
            pendingOfferClubIds = cur.pendingOfferClubIds.filter { it != clubId },
            dismissedOfferClubIds = (cur.dismissedOfferClubIds + clubId).distinct()
        )
        _profile.value = updated
        engine.applyProfile(updated)
        viewModelScope.launch {
            repository.saveProfile(updated)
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
        val stepped = when (attribute) {
            PlayerAttribute.PACE -> if (cur.paceLevel < 20) cur.copy(paceLevel = cur.paceLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.SHOOTING -> if (cur.shootingLevel < 20) cur.copy(shootingLevel = cur.shootingLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.DRIBBLING -> if (cur.dribblingLevel < 20) cur.copy(dribblingLevel = cur.dribblingLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.PASSING -> if (cur.passingLevel < 20) cur.copy(passingLevel = cur.passingLevel + 1, skillPoints = cur.skillPoints - 1) else return
            PlayerAttribute.STAMINA -> if (cur.staminaLevel < 20) cur.copy(staminaLevel = cur.staminaLevel + 1, skillPoints = cur.skillPoints - 1) else return
        }
        val newOffers = evaluateNewTransferOffers(stepped)
        val updated = if (newOffers.isNotEmpty()) {
            stepped.copy(pendingOfferClubIds = (stepped.pendingOfferClubIds + newOffers.map { it.id }).distinct())
        } else {
            stepped
        }
        soundEngine.playLevelUp()
        _profile.value = updated
        engine.applyProfile(updated)
        viewModelScope.launch {
            repository.saveProfile(updated)
        }
    }

    private fun evaluateNewTransferOffers(prof: PlayerProfile): List<ClubInfo> {
        val currentRating = prof.currentClub.rating
        return ClubCatalog.rivals.filter { club ->
            club.id != prof.currentClubId &&
                club.rating > currentRating &&
                club.id !in prof.pendingOfferClubIds &&
                club.id !in prof.dismissedOfferClubIds &&
                (
                    (prof.overallRating >= club.minPlayerOvr &&
                        prof.careerGoals >= club.minCareerGoals &&
                        prof.trophiesWon >= club.minTrophies) ||
                        (prof.overallRating >= club.minPlayerOvr + 3 &&
                            (club.minTrophies == 0 || prof.trophiesWon >= club.minTrophies))
                    )
        }
    }

    private fun handleMatchCompleted(payload: MatchCompletionPayload) {
        val cur = _profile.value
        val mode = payload.mode
        val drill = payload.drill
        val won = payload.homeScore > payload.awayScore
        var headline = ""
        val drew = payload.homeScore == payload.awayScore

        var drillMedal = ""
        var directBonusSkillPoints = 0

        var baseXp = when (mode) {
            GameMode.TRAINING -> {
                if (drill == TrainingDrill.FREE) {
                    val freePts = payload.p1Goals * 35 + payload.p1Passes * 6 + payload.p1Dribbles * 10
                    if (payload.p1Goals >= 3 || payload.p1Dribbles >= 4 || payload.p1Passes >= 6) {
                        drillMedal = "TREINO"
                        directBonusSkillPoints += 1
                    }
                    freePts.coerceAtLeast(20)
                } else {
                    when {
                        payload.drillScore >= 1200 -> {
                            drillMedal = "OURO"
                            directBonusSkillPoints += 3
                        }
                        payload.drillScore >= 700 -> {
                            drillMedal = "PRATA"
                            directBonusSkillPoints += 2
                        }
                        payload.drillScore >= 300 -> {
                            drillMedal = "BRONZE"
                            directBonusSkillPoints += 1
                        }
                    }
                    (35 + payload.drillScore / 5 + directBonusSkillPoints * 25).coerceAtLeast(25)
                }
            }
            GameMode.QUICK_MATCH, GameMode.LEAGUE -> {
                45 + payload.p1Goals * 45 + payload.p1Assists * 35 +
                    payload.p1Passes * 7 + payload.p1Dribbles * 10 + payload.p1Tackles * 12 +
                    (if (won) 90 else if (drew) 35 else 0) +
                    ((payload.matchRating - 6.0f).coerceAtLeast(0f) * 28f).roundToInt()
            }
            GameMode.TIME_ATTACK -> 25 + payload.homeScore * 24 + payload.p1Dribbles * 5 + payload.p1Tackles * 6
            GameMode.PENALTIES -> 20 + payload.homeScore * 8 + (if (won) 60 else 0)
            GameMode.CHAMPIONSHIP -> {
                70 + payload.p1Goals * 50 + payload.p1Assists * 40 +
                    payload.p1Passes * 8 + payload.p1Dribbles * 12 + payload.p1Tackles * 14 +
                    (if (won) 125 else 0) +
                    ((payload.matchRating - 6.0f).coerceAtLeast(0f) * 32f).roundToInt()
            }
        }

        if (mode != GameMode.TRAINING && payload.isMotm) {
            baseXp += 100
            directBonusSkillPoints += 1
        }

        var newCupStage = cur.cupStage
        var newCupScores = cur.cupHistoryScores
        var newTrophies = cur.trophiesWon
        var wonTrophy = false

        if (mode == GameMode.CHAMPIONSHIP && cur.cupStage in 0..2) {
            val rival = engine.awayClub
            newCupScores = cur.cupHistoryScores + "${rival.code} ${payload.homeScore}-${payload.awayScore}"
            if (won) {
                if (cur.cupStage == 2) {
                    newCupStage = 3 // CHAMPION!
                    newTrophies++
                    wonTrophy = true
                    baseXp += cur.activeTournament.bonusXp
                    directBonusSkillPoints += cur.activeTournament.bonusSkillPoints
                } else {
                    newCupStage = cur.cupStage + 1
                }
            } else {
                newCupStage = -1 // Eliminated
            }
        }

        var leagueData = cur.leagueData
        var leagueTitles = cur.leagueTitles
        if (mode == GameMode.LEAGUE) {
            val season = cur.league.playRound(cur.currentClubId, payload.homeScore, payload.awayScore)
            leagueData = season.encode()
            val place = season.positionOf(cur.currentClubId)
            headline = "${if (won) "VITÓRIA" else if (drew) "EMPATE" else "DERROTA"}  •  ${place}º NA LIGA"
            if (season.finished) {
                headline = "${place}º LUGAR NA LIGA"
                if (place == 1) {
                    headline = "CAMPEÃO DA LIGA!"
                    leagueTitles++
                    newTrophies++
                    wonTrophy = true
                    baseXp += 500
                    directBonusSkillPoints += 4
                }
            }
        }
        if (mode == GameMode.CHAMPIONSHIP) {
            headline = if (wonTrophy) "CAMPEÃO DA COPA!" else if (won) "CLASSIFICADO!" else "ELIMINADO"
        }
        if (mode == GameMode.TIME_ATTACK) {
            headline = if (payload.homeScore > cur.bestTimeAttack) "NOVO RECORDE: ${payload.homeScore} GOLS" else "${payload.homeScore} GOLS  •  RECORDE ${cur.bestTimeAttack}"
        }
        if (mode == GameMode.PENALTIES) headline = if (won) "VITÓRIA NOS PÊNALTIS!" else "DERROTA NOS PÊNALTIS"

        // Apply active club contract XP multiplier
        val clubMultiplier = 1f + (cur.currentClub.xpBonusPct / 100f)
        val xpGained = (baseXp * clubMultiplier).roundToInt()

        var level = cur.level
        var xp = cur.xp + xpGained
        var levelsGained = 0
        var pointsGained = directBonusSkillPoints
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

        if (levelsGained > 0 || wonTrophy || payload.isMotm || drillMedal == "OURO") {
            soundEngine.playLevelUp()
        }

        val isRealMatch = mode == GameMode.QUICK_MATCH || mode.isOfficial
        val ratingTenths = if (isRealMatch) (payload.matchRating * 10f).roundToInt() else 0

        val bestFin = if (mode == GameMode.TRAINING && drill == TrainingDrill.FINISHING) {
            max(cur.bestFinishingScore, payload.drillScore)
        } else cur.bestFinishingScore
        val bestPass = if (mode == GameMode.TRAINING && drill == TrainingDrill.PASSING) {
            max(cur.bestPassingScore, payload.drillScore)
        } else cur.bestPassingScore
        val bestDrib = if (mode == GameMode.TRAINING && drill == TrainingDrill.DRIBBLING) {
            max(cur.bestDribblingScore, payload.drillScore)
        } else cur.bestDribblingScore

        val preOfferProfile = cur.copy(
            level = level,
            xp = xp,
            skillPoints = cur.skillPoints + pointsGained,
            careerGoals = cur.careerGoals + (if (mode == GameMode.PENALTIES) 0 else payload.p1Goals),
            careerAssists = cur.careerAssists + payload.p1Assists,
            careerPasses = cur.careerPasses + payload.p1Passes,
            careerDribbles = cur.careerDribbles + payload.p1Dribbles,
            careerMotm = cur.careerMotm + (if (isRealMatch && payload.isMotm) 1 else 0),
            matchesPlayed = cur.matchesPlayed + (if (isRealMatch) 1 else 0),
            ratingSumTenths = cur.ratingSumTenths + ratingTenths,
            ratedMatches = cur.ratedMatches + (if (isRealMatch) 1 else 0),
            trophiesWon = newTrophies,
            bestFinishingScore = bestFin,
            bestPassingScore = bestPass,
            bestDribblingScore = bestDrib,
            cupStage = newCupStage,
            cupHistoryScores = newCupScores,
            leagueData = leagueData,
            leagueTitles = leagueTitles,
            bestTimeAttack = if (mode == GameMode.TIME_ATTACK) max(cur.bestTimeAttack, payload.homeScore) else cur.bestTimeAttack,
            shootoutsWon = cur.shootoutsWon + (if (mode == GameMode.PENALTIES && won) 1 else 0)
        )

        val newOfferClubs = evaluateNewTransferOffers(preOfferProfile)
        val updated = if (newOfferClubs.isNotEmpty()) {
            preOfferProfile.copy(
                pendingOfferClubIds = (preOfferProfile.pendingOfferClubIds + newOfferClubs.map { it.id }).distinct()
            )
        } else {
            preOfferProfile
        }

        _profile.value = updated
        engine.applyProfile(updated)
        _lastReward.value = MatchRewardSummary(
            xpGained = xpGained,
            levelsGained = levelsGained,
            pointsGained = pointsGained,
            p1Goals = payload.p1Goals,
            p1Assists = payload.p1Assists,
            p1Tackles = payload.p1Tackles,
            matchRating = payload.matchRating,
            isMotm = isRealMatch && payload.isMotm,
            wonCupTrophy = wonTrophy,
            drillScore = payload.drillScore,
            drillMedal = drillMedal,
            newOfferClubs = newOfferClubs,
            headline = headline
        )
        viewModelScope.launch {
            repository.saveProfile(updated)
        }
    }

    fun finishTrainingEarly() = engine.finishTrainingEarly()

    fun rotateShowcase(deltaRadians: Float) = engine.rotateShowcase(deltaRadians)

    fun onJoystickMove(dx: Float, dz: Float) {
        engine.input.moveX = dx
        engine.input.moveZ = dz
    }

    fun onSprintChanged(pressed: Boolean) {
        engine.input.isSprinting = pressed
    }

    /** A quick tap passes to feet; holding the button lofts a long ball. */
    fun onPassStart() {
        passHold?.cancel()
        if (!_hudState.value.p1HasBall) {
            passHold = null
            engine.input.passPressed = true
            return
        }
        passHold = viewModelScope.launch {
            delay(LONG_PASS_HOLD_MS)
            passHold = null
            engine.input.longPassPressed = true
        }
    }

    fun onPassRelease() {
        val waiting = passHold ?: return
        passHold = null
        waiting.cancel()
        engine.input.passPressed = true
    }

    fun onSpecialTap() {
        engine.input.specialPressed = true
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
        soundEngine.setForeground(false)
    }

    fun onAppForegrounded() {
        soundEngine.setForeground(true)
        if (_screen.value == AppScreen.PLAYING &&
            engine.isSoundEnabled() &&
            engine.phase != MatchPhase.PAUSED &&
            engine.phase != MatchPhase.FULL_TIME
        ) {
            soundEngine.setCrowdAmbiencePlaying(true)
        }
    }

    fun restartMatch() {
        _lastReward.value = null
        engine.restartMatch()
    }

    fun returnToMenu() {
        if (engine.gameMode.isOfficial && engine.phase == MatchPhase.PAUSED) {
            // Leaving an official match is a defeat; the report explains it before the menu.
            engine.forfeit()
            _hudState.value = _hudState.value.copy(phase = engine.phase, homeScore = engine.homeScore, awayScore = engine.awayScore)
            return
        }
        _lastReward.value = null
        navigateTo(AppScreen.MENU)
    }

    fun continueCompetition() {
        _lastReward.value = null
        navigateTo(if (engine.gameMode == GameMode.LEAGUE) AppScreen.LEAGUE else AppScreen.CHAMPIONSHIP_BRACKET)
    }

    fun openTransfersAfterMatch() {
        _lastReward.value = null
        navigateTo(AppScreen.TRANSFERS)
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
        val next = !_profile.value.soundOn
        soundEngine.enabled = next
        updateProfile { it.copy(soundOn = next) }
    }

    fun toggleMusic() {
        val next = !_profile.value.musicOn
        soundEngine.musicEnabled = next
        updateProfile { it.copy(musicOn = next) }
    }

    fun toggleRuleHint() {
        val next = !engine.showRuleHint
        engine.showRuleHint = next
        _hudState.value = _hudState.value.copy(showRuleHint = next)
    }

    private companion object {
        const val LONG_PASS_HOLD_MS = 230L
    }

    override fun onCleared() {
        super.onCleared()
        soundEngine.release()
    }
}
