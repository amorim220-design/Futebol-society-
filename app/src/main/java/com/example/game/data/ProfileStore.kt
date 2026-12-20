package com.example.game.data

import android.content.Context
import android.content.SharedPreferences
import com.example.game.engine.CameraMode
import com.example.game.engine.CareerProgress
import com.example.game.engine.CustomPlayerAppearance
import com.example.game.engine.Difficulty
import com.example.game.engine.GameSettings
import com.example.game.engine.GraphicsQuality
import com.example.game.engine.HairStyle

/** Persistência local simples, sem dependência nova: aparência, carreira e configurações. */
class ProfileStore(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadAppearance(): CustomPlayerAppearance = CustomPlayerAppearance(
        skinIndex = prefs.getInt(KEY_SKIN, 1),
        hairStyle = enumValueOrDefault(prefs.getString(KEY_HAIR_STYLE, null), HairStyle.SPIKY),
        hairColorIndex = prefs.getInt(KEY_HAIR_COLOR, 0),
        kitIndex = prefs.getInt(KEY_KIT, 0),
        number = prefs.getInt(KEY_NUMBER, 10),
        bootIndex = prefs.getInt(KEY_BOOT, 0)
    )

    fun saveAppearance(appearance: CustomPlayerAppearance) {
        prefs.edit()
            .putInt(KEY_SKIN, appearance.skinIndex)
            .putString(KEY_HAIR_STYLE, appearance.hairStyle.name)
            .putInt(KEY_HAIR_COLOR, appearance.hairColorIndex)
            .putInt(KEY_KIT, appearance.kitIndex)
            .putInt(KEY_NUMBER, appearance.number)
            .putInt(KEY_BOOT, appearance.bootIndex)
            .apply()
    }

    fun loadCareer(): CareerProgress = CareerProgress(
        totalXp = prefs.getInt(KEY_XP, 0).coerceAtLeast(0),
        matches = prefs.getInt(KEY_MATCHES, 0).coerceAtLeast(0),
        wins = prefs.getInt(KEY_WINS, 0).coerceAtLeast(0),
        draws = prefs.getInt(KEY_DRAWS, 0).coerceAtLeast(0),
        goals = prefs.getInt(KEY_GOALS, 0).coerceAtLeast(0),
        assists = prefs.getInt(KEY_ASSISTS, 0).coerceAtLeast(0)
    )

    fun saveCareer(career: CareerProgress) {
        prefs.edit()
            .putInt(KEY_XP, career.totalXp)
            .putInt(KEY_MATCHES, career.matches)
            .putInt(KEY_WINS, career.wins)
            .putInt(KEY_DRAWS, career.draws)
            .putInt(KEY_GOALS, career.goals)
            .putInt(KEY_ASSISTS, career.assists)
            .apply()
    }

    fun loadSettings(): GameSettings = GameSettings(
        difficulty = enumValueOrDefault(prefs.getString(KEY_DIFFICULTY, null), Difficulty.PRO),
        cameraMode = enumValueOrDefault(prefs.getString(KEY_CAMERA, null), CameraMode.BROADCAST),
        soundEnabled = prefs.getBoolean(KEY_SOUND, true),
        showFps = prefs.getBoolean(KEY_SHOW_FPS, true),
        showHints = prefs.getBoolean(KEY_SHOW_HINTS, true),
        graphicsQuality = enumValueOrDefault(
            prefs.getString(KEY_QUALITY, null),
            GraphicsQuality.MEDIUM
        )
    )

    fun saveSettings(settings: GameSettings) {
        prefs.edit()
            .putString(KEY_DIFFICULTY, settings.difficulty.name)
            .putString(KEY_CAMERA, settings.cameraMode.name)
            .putBoolean(KEY_SOUND, settings.soundEnabled)
            .putBoolean(KEY_SHOW_FPS, settings.showFps)
            .putBoolean(KEY_SHOW_HINTS, settings.showHints)
            .putString(KEY_QUALITY, settings.graphicsQuality.name)
            .apply()
    }

    fun resetCareerAndAppearance() {
        saveCareer(CareerProgress())
        saveAppearance(CustomPlayerAppearance())
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default

    private companion object {
        const val PREFS_NAME = "society_player_profile_v1"
        const val KEY_SKIN = "skin_index"
        const val KEY_HAIR_STYLE = "hair_style"
        const val KEY_HAIR_COLOR = "hair_color_index"
        const val KEY_KIT = "kit_index"
        const val KEY_NUMBER = "shirt_number"
        const val KEY_BOOT = "boot_index"
        const val KEY_XP = "career_total_xp"
        const val KEY_MATCHES = "career_matches"
        const val KEY_WINS = "career_wins"
        const val KEY_DRAWS = "career_draws"
        const val KEY_GOALS = "career_goals"
        const val KEY_ASSISTS = "career_assists"
        const val KEY_DIFFICULTY = "settings_difficulty"
        const val KEY_CAMERA = "settings_camera"
        const val KEY_SOUND = "settings_sound"
        const val KEY_SHOW_FPS = "settings_show_fps"
        const val KEY_SHOW_HINTS = "settings_show_hints"
        const val KEY_QUALITY = "settings_graphics_quality"
    }
}
