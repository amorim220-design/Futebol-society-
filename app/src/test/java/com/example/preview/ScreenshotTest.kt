package com.example.preview

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.ComponentActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.example.game.engine.*
import com.example.game.ui.*
import com.example.ui.theme.SocietyTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w832dp-h374dp-land-xhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun load(name: String) = BitmapFactory.decodeStream(javaClass.getResourceAsStream("/preview/$name")!!).asImageBitmap()

    private fun shoot(name: String, back: String, content: @Composable () -> Unit) {
        rule.setContent {
            SocietyTheme {
                CompositionLocalProvider(LocalPortrait provides load("retrato.png")) {
                    Box(Modifier.fillMaxSize()) {
                        Image(load(back), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        content()
                    }
                }
            }
        }
        rule.mainClock.advanceTimeBy(1500)
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(android.graphics.Canvas(bitmap)) }
        val out = File("build/previas").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 90, it) }
    }

    private val season = LeagueSeason.new().playRound(-1, 3, 1, kotlin.random.Random(2)).playRound(-1, 1, 1, kotlin.random.Random(3))
    private val pro = PlayerProfile(name = "CRAQUE 10", level = 6, xp = 210, skillPoints = 3, trophiesWon = 1, bestTimeAttack = 7, shootoutsWon = 4, pendingOfferClubIds = listOf(0, 1), leagueData = season.encode(), careerGoals = 12, ratedMatches = 5, ratingSumTenths = 390, matchesPlayed = 5)
    private val dots = listOf(.1f to .5f, .3f to .3f, .3f to .7f, .4f to .5f, .5f to .2f, .55f to .8f).mapIndexed { i, p -> MinimapDot(p.first, p.second, Team.HOME, i == 0, i == 3) } +
        listOf(.9f to .5f, .7f to .3f, .7f to .7f, .6f to .5f, .62f to .15f, .75f to .5f).mapIndexed { i, p -> MinimapDot(p.first, p.second, Team.AWAY, i == 0, false) }
    private val hud = HudUiState(homeScore = 2, awayScore = 1, remainingSeconds = 105, phase = MatchPhase.PLAYING, p1Stamina = 0.76f, p1HasBall = true, special = 1f, p1ScreenX = 0.77f, p1ScreenY = 0.27f, p1FootScreenY = 0.40f, minimapPlayers = dots, liveMatchRating = 7.8f, p1Goals = 2, p1Assists = 1, p1Passes = 14, p1Dribbles = 6, p1Tackles = 3, homePossessionPct = 54)

    @Composable private fun Play(h: HudUiState) {
        TouchControlsOverlay(h, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
        BroadcastHudOverlay(h, pro, {}, {}, {}, {})
    }

    @Composable private fun Over(h: HudUiState, r: MatchRewardSummary? = null) = MatchOverlays(h, pro, r, {}, {}, {}, {}, {}, {}, {})

    @Test fun menu() = shoot("01_menu", "menu.jpg") { MainMenuOverlay(pro, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}) }
    @Test fun jogo() = shoot("02_jogo", "match.jpg") { Play(hud) }
    @Test fun penaltis() = shoot("03_penaltis", "mira.jpg") { Play(hud.copy(gameMode = GameMode.PENALTIES, showRuleHint = false, shotCharge = 0.8f, shotSweetSpot = true, penalty = PenaltyHud(true, listOf(true, false, true, null, null), listOf(true, false, null, null, null), "MIRE COM O DIRECIONAL E SEGURE CHUTE", true))) }
    @Test fun liga() = shoot("04_liga", "menu.jpg") { LeagueScreen(pro, {}, {}, {}) }
    @Test fun fim() = shoot("05_fim", "match.jpg") { Over(hud.copy(phase = MatchPhase.FULL_TIME, gameMode = GameMode.LEAGUE), MatchRewardSummary(312, 1, 3, 2, 1, 3, 8.7f, true, headline = "VITÓRIA  •  2º NA LIGA", newOfferClubs = listOf(ClubCatalog.rivals[2]))) }
    @Test fun pausa() = shoot("06_pausa", "match.jpg") { Play(hud); Over(hud.copy(phase = MatchPhase.PAUSED)) }
    @Test fun gol() = shoot("07_gol", "goal.jpg") { Play(hud.copy(showRuleHint = false)); Over(hud.copy(phase = MatchPhase.GOAL_CELEBRATION, lastScoringTeam = Team.HOME, lastScorerWasP1 = true)) }
    @Test fun coletivo() = shoot("08_coletivo", "menu.jpg") { QuickMatchSetupScreen(-1, ClubCatalog.rivals[0], Difficulty.PRO, {}, {}, {}, {}) }
    @Test fun copa() = shoot("09_copa", "menu.jpg") { ChampionshipBracketScreen(pro.copy(cupStage = 1, cupHistoryScores = listOf("RUB 3-1")), {}, {}, {}, {}) }
    @Test fun treinos() = shoot("10_treinos", "menu.jpg") { TrainingHubScreen(pro, {}, {}, {}) }
    @Test fun evolucao() = shoot("11_evolucao", "menu.jpg") { PlayerEvolutionScreen(pro, {}, {}) }
    @Test fun propostas() = shoot("12_propostas", "menu.jpg") { TransferMarketScreen(pro, {}, {}, {}) }
    @Test fun jogador() = shoot("13_jogador", "hero.jpg") { PlayerCustomizeScreen(pro, {}, {}, {}) }
}
