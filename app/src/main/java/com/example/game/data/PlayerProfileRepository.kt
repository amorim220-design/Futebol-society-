package com.example.game.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.game.engine.PlayerPosition
import com.example.game.engine.PlayerProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.societyDataStore: DataStore<Preferences> by preferencesDataStore(name = "society_7v7_profile")

/**
 * Persists custom player name, appearance, RPG attributes, XP/Level, career stats,
 * and active 7v7 Championship progress locally using Jetpack DataStore.
 */
class PlayerProfileRepository(private val context: Context) {

    private object Keys {
        val NAME = stringPreferencesKey("player_name")
        val NUMBER = intPreferencesKey("jersey_number")
        val POSITION = stringPreferencesKey("player_position")
        val SKIN = intPreferencesKey("skin_tone")
        val HAIR_COLOR = intPreferencesKey("hair_color")
        val HAIR_STYLE = intPreferencesKey("hair_style")
        val BOOT_COLOR = intPreferencesKey("boot_color")
        val HOME_KIT = intPreferencesKey("home_kit")
        val LEVEL = intPreferencesKey("level")
        val XP = intPreferencesKey("xp")
        val SKILL_POINTS = intPreferencesKey("skill_points")
        val PACE = intPreferencesKey("attr_pace")
        val SHOOTING = intPreferencesKey("attr_shooting")
        val DRIBBLING = intPreferencesKey("attr_dribbling")
        val PASSING = intPreferencesKey("attr_passing")
        val STAMINA = intPreferencesKey("attr_stamina")
        val CAREER_GOALS = intPreferencesKey("career_goals")
        val CAREER_PASSES = intPreferencesKey("career_passes")
        val CAREER_DRIBBLES = intPreferencesKey("career_dribbles")
        val MATCHES_PLAYED = intPreferencesKey("matches_played")
        val TROPHIES = intPreferencesKey("trophies_won")
        val CUP_STAGE = intPreferencesKey("cup_stage")
        val CUP_RIVALS = stringPreferencesKey("cup_rivals")
        val CUP_SCORES = stringPreferencesKey("cup_scores")
    }

    val profileFlow: Flow<PlayerProfile> = context.societyDataStore.data.map { p ->
        val pos = PlayerPosition.entries.firstOrNull { it.name == p[Keys.POSITION] } ?: PlayerPosition.ATK
        val rivals = p[Keys.CUP_RIVALS]
            ?.split(",")
            ?.mapNotNull { it.toIntOrNull() }
            ?.takeIf { it.size == 3 }
            ?: listOf(0, 2, 5)
        val scores = p[Keys.CUP_SCORES]
            ?.takeIf { it.isNotBlank() }
            ?.split("|")
            ?: emptyList()

        PlayerProfile(
            name = p[Keys.NAME] ?: "CRAQUE 10",
            jerseyNumber = p[Keys.NUMBER] ?: 10,
            position = pos,
            skinToneIdx = p[Keys.SKIN] ?: 1,
            hairColorIdx = p[Keys.HAIR_COLOR] ?: 0,
            hairStyleIdx = p[Keys.HAIR_STYLE] ?: 2,
            bootColorIdx = p[Keys.BOOT_COLOR] ?: 0,
            homeKitIdx = p[Keys.HOME_KIT] ?: 0,
            level = p[Keys.LEVEL] ?: 1,
            xp = p[Keys.XP] ?: 0,
            skillPoints = p[Keys.SKILL_POINTS] ?: 3,
            paceLevel = p[Keys.PACE] ?: 1,
            shootingLevel = p[Keys.SHOOTING] ?: 1,
            dribblingLevel = p[Keys.DRIBBLING] ?: 1,
            passingLevel = p[Keys.PASSING] ?: 1,
            staminaLevel = p[Keys.STAMINA] ?: 1,
            careerGoals = p[Keys.CAREER_GOALS] ?: 0,
            careerPasses = p[Keys.CAREER_PASSES] ?: 0,
            careerDribbles = p[Keys.CAREER_DRIBBLES] ?: 0,
            matchesPlayed = p[Keys.MATCHES_PLAYED] ?: 0,
            trophiesWon = p[Keys.TROPHIES] ?: 0,
            cupStage = p[Keys.CUP_STAGE] ?: 0,
            cupRivalIds = rivals,
            cupHistoryScores = scores
        )
    }

    suspend fun saveProfile(profile: PlayerProfile) {
        context.societyDataStore.edit { p ->
            p[Keys.NAME] = profile.name
            p[Keys.NUMBER] = profile.jerseyNumber
            p[Keys.POSITION] = profile.position.name
            p[Keys.SKIN] = profile.skinToneIdx
            p[Keys.HAIR_COLOR] = profile.hairColorIdx
            p[Keys.HAIR_STYLE] = profile.hairStyleIdx
            p[Keys.BOOT_COLOR] = profile.bootColorIdx
            p[Keys.HOME_KIT] = profile.homeKitIdx
            p[Keys.LEVEL] = profile.level
            p[Keys.XP] = profile.xp
            p[Keys.SKILL_POINTS] = profile.skillPoints
            p[Keys.PACE] = profile.paceLevel
            p[Keys.SHOOTING] = profile.shootingLevel
            p[Keys.DRIBBLING] = profile.dribblingLevel
            p[Keys.PASSING] = profile.passingLevel
            p[Keys.STAMINA] = profile.staminaLevel
            p[Keys.CAREER_GOALS] = profile.careerGoals
            p[Keys.CAREER_PASSES] = profile.careerPasses
            p[Keys.CAREER_DRIBBLES] = profile.careerDribbles
            p[Keys.MATCHES_PLAYED] = profile.matchesPlayed
            p[Keys.TROPHIES] = profile.trophiesWon
            p[Keys.CUP_STAGE] = profile.cupStage
            p[Keys.CUP_RIVALS] = profile.cupRivalIds.joinToString(",")
            p[Keys.CUP_SCORES] = profile.cupHistoryScores.joinToString("|")
        }
    }
}
