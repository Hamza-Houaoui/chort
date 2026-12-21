package app.podium

import android.content.Context
import androidx.core.content.edit
import app.podium.core.designsystem.l10n.AppLanguage
import app.podium.core.designsystem.shell.DeviceAppearance
import app.podium.core.designsystem.shell.FinishPreset
import app.podium.core.designsystem.shell.Glitter
import app.podium.core.designsystem.theme.DisplayBackground
import app.podium.core.designsystem.theme.DisplayTheme
import app.podium.core.designsystem.theme.LyricsTheme
import app.podium.core.designsystem.theme.TextContrast
import app.podium.core.designsystem.theme.VirtualDisplay
import app.podium.core.designsystem.type.DisplayFont
import app.podium.core.designsystem.type.LyricsFont
import app.podium.core.interaction.HapticProfile
import app.podium.feature.settings.DeviceSettingsRepository
import app.podium.player.api.AudioEffects
import app.podium.player.api.EqualizerPreset
import app.podium.player.api.EqualizerSettings
import app.podium.player.api.SoundEffect
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Device settings in a small private SharedPreferences file (a few scalars; no database needed). */
class SharedPrefsDeviceSettings(context: Context) : DeviceSettingsRepository {

    private val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)

    private val _appearance = MutableStateFlow(
        DeviceAppearance(
            preset = prefs.getString(KEY_FINISH, null)
                ?.let { name -> FinishPreset.entries.firstOrNull { it.name == name } }
                ?: FinishPreset.GLASS,
            customArgb = prefs.getInt(KEY_CUSTOM, DeviceAppearance.DEFAULT_CUSTOM),
            grain = prefs.getFloat(KEY_GRAIN, DeviceAppearance.DEFAULT_GRAIN),
            display = prefs.getString(KEY_DISPLAY, null)
                ?.let { name -> DisplayTheme.entries.firstOrNull { it.name == name } }
                ?: DisplayTheme.GLASS,
            glitter = Glitter(
                enabled = prefs.getBoolean(KEY_GLITTER, false),
                amount = prefs.getFloat(KEY_GLITTER_AMOUNT, Glitter.DEFAULT_AMOUNT).coerceIn(0f, 1f),
                density = prefs.getFloat(KEY_GLITTER_DENSITY, Glitter.DEFAULT_DENSITY).coerceIn(0f, 1f),
                size = prefs.getFloat(KEY_GLITTER_SIZE, Glitter.DEFAULT_SIZE).coerceIn(0f, 1f),
                opacity = prefs.getFloat(KEY_GLITTER_OPACITY, Glitter.DEFAULT_OPACITY).coerceIn(0f, 1f),
                glow = prefs.getFloat(KEY_GLITTER_GLOW, Glitter.DEFAULT_GLOW).coerceIn(0f, 1f),
                tilt = prefs.getBoolean(KEY_GLITTER_TILT, true),
            ),
            screen = VirtualDisplay(
                font = enumOf(prefs.getString(KEY_DISPLAY_FONT, null), DisplayFont.CLASSIC),
                lyricsFont = enumOf(prefs.getString(KEY_LYRICS_FONT, null), LyricsFont.SAME_AS_DISPLAY),
                lyricsTheme = enumOf(prefs.getString(KEY_LYRICS_THEME, null), LyricsTheme.CLASSIC),
                lyricsBackground = enumOf(prefs.getString(KEY_LYRICS_BACKGROUND, null), app.podium.core.designsystem.theme.LyricsBackground.AUTOMATIC),
                background = enumOf(prefs.getString(KEY_DISPLAY_BACKGROUND, null), DisplayBackground.NONE),
                solidArgb = prefs.getInt(KEY_DISPLAY_SOLID, VirtualDisplay.DEFAULT_SOLID) or OPAQUE,
                imageUri = prefs.getString(KEY_DISPLAY_IMAGE, null),
                imageOpacity = prefs.getFloat(KEY_DISPLAY_IMAGE_OPACITY, VirtualDisplay.DEFAULT_IMAGE_OPACITY).coerceIn(0f, 1f),
                contrast = enumOf(prefs.getString(KEY_DISPLAY_CONTRAST, null), TextContrast.STANDARD),
                menuGradientEnabled = prefs.getBoolean(KEY_MENU_GRADIENT_ENABLED, false),
                menuGradientArgb = prefs.getInt(KEY_MENU_GRADIENT_ARGB, VirtualDisplay.DEFAULT_MENU_GRADIENT) or OPAQUE,
                subMenuBlurPreview = prefs.getBoolean(KEY_SUBMENU_BLUR_PREVIEW, false),
                breadcrumbArchEnabled = prefs.getBoolean(KEY_BREADCRUMB_ARCH_ENABLED, false),
                showHeaderTitle = prefs.getBoolean(KEY_SHOW_HEADER_TITLE, true),
                showStatusPill = prefs.getBoolean(KEY_SHOW_STATUS_PILL, true),
            ),
        ),
    )
    override val appearance: StateFlow<DeviceAppearance> = _appearance.asStateFlow()

    private val _preview = MutableStateFlow<DeviceAppearance?>(null)
    override val preview: StateFlow<DeviceAppearance?> = _preview.asStateFlow()

    private val _startupSound = MutableStateFlow(prefs.getBoolean(KEY_SOUND, true))
    override val startupSound: StateFlow<Boolean> = _startupSound.asStateFlow()

    private val _language = MutableStateFlow(
        prefs.getString(KEY_LANGUAGE, null)?.let { AppLanguage.fromCode(it) } ?: AppLanguage.SYSTEM
    )
    override val language: StateFlow<AppLanguage> = _language.asStateFlow()

    override fun setLanguage(language: AppLanguage) {
        _language.value = language
        prefs.edit { putString(KEY_LANGUAGE, language.code) }
    }

    // The profile (D-105); before it, a switch: off stays off, on becomes Balanced.
    private val _hapticProfile = MutableStateFlow(
        prefs.getString(KEY_HAPTIC_PROFILE, null)?.let { saved -> HapticProfile.entries.firstOrNull { it.name == saved } }
            ?: if (prefs.getBoolean(KEY_HAPTICS, true)) HapticProfile.BALANCED else HapticProfile.OFF,
    )
    override val hapticProfile: StateFlow<HapticProfile> = _hapticProfile.asStateFlow()

    private val _clicks = MutableStateFlow(prefs.getBoolean(KEY_CLICKS, false))
    override val clicks: StateFlow<Boolean> = _clicks.asStateFlow()

    private val _autoplay = MutableStateFlow(prefs.getBoolean(KEY_AUTOPLAY, true))
    override val autoplay: StateFlow<Boolean> = _autoplay.asStateFlow()
    private val _recommendations = MutableStateFlow(prefs.getBoolean(KEY_RECOMMENDATIONS, true))
    override val onlineRecommendations: StateFlow<Boolean> = _recommendations.asStateFlow()
    private val _avoidRepeats = MutableStateFlow(prefs.getBoolean(KEY_AVOID_REPEATS, true))
    override val avoidRepeats: StateFlow<Boolean> = _avoidRepeats.asStateFlow()

    private val _stayInPodium = MutableStateFlow(prefs.getBoolean(KEY_STAY_IN_PODIUM, true))
    override val stayInPodium: StateFlow<Boolean> = _stayInPodium.asStateFlow()

    override fun setStayInPodium(enabled: Boolean) {
        _stayInPodium.value = enabled
        prefs.edit { putBoolean(KEY_STAY_IN_PODIUM, enabled) }
    }

    private val _onlineLyrics = MutableStateFlow(prefs.getBoolean(KEY_ONLINE_LYRICS, false))
    override val onlineLyrics: StateFlow<Boolean> = _onlineLyrics.asStateFlow()

    override fun setOnlineLyrics(enabled: Boolean) {
        _onlineLyrics.value = enabled
        prefs.edit { putBoolean(KEY_ONLINE_LYRICS, enabled) }
    }

    private val _podiumKeyboard = MutableStateFlow(prefs.getBoolean(KEY_PODIUM_KEYBOARD, true))
    override val podiumKeyboard: StateFlow<Boolean> = _podiumKeyboard.asStateFlow()

    override fun setPodiumKeyboard(enabled: Boolean) {
        _podiumKeyboard.value = enabled
        prefs.edit { putBoolean(KEY_PODIUM_KEYBOARD, enabled) }
    }

    private val _immersive = MutableStateFlow(prefs.getBoolean(KEY_IMMERSIVE, false))
    override val immersive: StateFlow<Boolean> = _immersive.asStateFlow()

    override fun setImmersive(enabled: Boolean) {
        _immersive.value = enabled
        prefs.edit { putBoolean(KEY_IMMERSIVE, enabled) }
    }

    private val _titleBarBattery = MutableStateFlow(prefs.getBoolean(KEY_TITLE_BAR_BATTERY, true))
    override val titleBarBattery: StateFlow<Boolean> = _titleBarBattery.asStateFlow()

    override fun setTitleBarBattery(shown: Boolean) {
        _titleBarBattery.value = shown
        prefs.edit { putBoolean(KEY_TITLE_BAR_BATTERY, shown) }
    }

    private val _hideNowPlayingTray = MutableStateFlow(prefs.getBoolean(KEY_HIDE_TRAY, false))
    override val hideNowPlayingTray: StateFlow<Boolean> = _hideNowPlayingTray.asStateFlow()

    override fun setHideNowPlayingTray(enabled: Boolean) {
        _hideNowPlayingTray.value = enabled
        prefs.edit { putBoolean(KEY_HIDE_TRAY, enabled) }
    }

    private val _nowPlayingStyle = MutableStateFlow(
        prefs.getString(KEY_NOW_PLAYING_STYLE, null)?.let { name ->
            runCatching { app.podium.core.designsystem.shell.NowPlayingStyle.valueOf(name) }.getOrNull()
        } ?: if (prefs.getBoolean(KEY_NOSTALGIC, false)) {
            app.podium.core.designsystem.shell.NowPlayingStyle.NOSTALGIC
        } else {
            app.podium.core.designsystem.shell.NowPlayingStyle.MODERN
        },
    )
    override val nowPlayingStyle: StateFlow<app.podium.core.designsystem.shell.NowPlayingStyle> = _nowPlayingStyle.asStateFlow()

    override fun setNowPlayingStyle(style: app.podium.core.designsystem.shell.NowPlayingStyle) {
        _nowPlayingStyle.value = style
        _nostalgicNowPlaying.value = style == app.podium.core.designsystem.shell.NowPlayingStyle.NOSTALGIC
        prefs.edit {
            putString(KEY_NOW_PLAYING_STYLE, style.name)
            putBoolean(KEY_NOSTALGIC, style == app.podium.core.designsystem.shell.NowPlayingStyle.NOSTALGIC)
        }
    }

    private val _nostalgicNowPlaying = MutableStateFlow(_nowPlayingStyle.value == app.podium.core.designsystem.shell.NowPlayingStyle.NOSTALGIC)
    override val nostalgicNowPlaying: StateFlow<Boolean> = _nostalgicNowPlaying.asStateFlow()

    override fun setNostalgicNowPlaying(enabled: Boolean) {
        setNowPlayingStyle(
            if (enabled) app.podium.core.designsystem.shell.NowPlayingStyle.NOSTALGIC
            else app.podium.core.designsystem.shell.NowPlayingStyle.MODERN,
        )
    }

    override fun setAutoplay(enabled: Boolean) {
        _autoplay.value = enabled
        prefs.edit { putBoolean(KEY_AUTOPLAY, enabled) }
    }

    override fun setOnlineRecommendations(enabled: Boolean) {
        _recommendations.value = enabled
        prefs.edit { putBoolean(KEY_RECOMMENDATIONS, enabled) }
    }

    override fun setAvoidRepeats(enabled: Boolean) {
        _avoidRepeats.value = enabled
        prefs.edit { putBoolean(KEY_AVOID_REPEATS, enabled) }
    }

    override fun setHapticProfile(profile: HapticProfile) {
        _hapticProfile.value = profile
        prefs.edit { putString(KEY_HAPTIC_PROFILE, profile.name) }
    }

    override fun setClicks(enabled: Boolean) {
        _clicks.value = enabled
        prefs.edit { putBoolean(KEY_CLICKS, enabled) }
    }

    override fun setAppearance(appearance: DeviceAppearance) {
        _appearance.value = appearance
        prefs.edit {
            putString(KEY_FINISH, appearance.preset.name)
            putInt(KEY_CUSTOM, appearance.customArgb)
            putFloat(KEY_GRAIN, appearance.grain)
            putString(KEY_DISPLAY, appearance.display.name)
            with(appearance.glitter) {
                putBoolean(KEY_GLITTER, enabled)
                putFloat(KEY_GLITTER_AMOUNT, amount)
                putFloat(KEY_GLITTER_DENSITY, density)
                putFloat(KEY_GLITTER_SIZE, size)
                putFloat(KEY_GLITTER_OPACITY, opacity)
                putFloat(KEY_GLITTER_GLOW, glow)
                putBoolean(KEY_GLITTER_TILT, tilt)
                remove(KEY_GLITTER_ANIMATED) // replaced by tilt (D-44)
            }
            with(appearance.screen) {
                putString(KEY_DISPLAY_FONT, font.name)
                putString(KEY_LYRICS_FONT, lyricsFont.name)
                putString(KEY_LYRICS_THEME, lyricsTheme.name)
                putString(KEY_LYRICS_BACKGROUND, lyricsBackground.name)
                putString(KEY_DISPLAY_BACKGROUND, background.name)
                putInt(KEY_DISPLAY_SOLID, solidArgb)
                // A reference only, never the picture itself (PODIUM_CUSTOMIZATION.md §7).
                if (imageUri != null) putString(KEY_DISPLAY_IMAGE, imageUri) else remove(KEY_DISPLAY_IMAGE)
                putFloat(KEY_DISPLAY_IMAGE_OPACITY, imageOpacity)
                putString(KEY_DISPLAY_CONTRAST, contrast.name)
                putBoolean(KEY_MENU_GRADIENT_ENABLED, menuGradientEnabled)
                putInt(KEY_MENU_GRADIENT_ARGB, menuGradientArgb)
                putBoolean(KEY_SUBMENU_BLUR_PREVIEW, subMenuBlurPreview)
                putBoolean(KEY_BREADCRUMB_ARCH_ENABLED, breadcrumbArchEnabled)
                putBoolean(KEY_SHOW_HEADER_TITLE, showHeaderTitle)
                putBoolean(KEY_SHOW_STATUS_PILL, showStatusPill)
            }
        }
    }

    override fun setPreview(appearance: DeviceAppearance?) {
        _preview.value = appearance
    }

    override fun setStartupSound(enabled: Boolean) {
        _startupSound.value = enabled
        prefs.edit { putBoolean(KEY_SOUND, enabled) }
    }

    private val _effects = MutableStateFlow(
        AudioEffects(
            equalizer = run {
                val preset = enumOf(prefs.getString(KEY_EQ_PRESET, null), EqualizerPreset.FLAT)
                val gains = prefs.getString(KEY_EQ_GAINS, null)?.split(',')?.mapNotNull { it.toFloatOrNull() }
                    ?.takeIf { it.size == EqualizerSettings.BANDS_HZ.size }
                    ?.map { it.coerceIn(-EqualizerSettings.MAX_GAIN_DB, EqualizerSettings.MAX_GAIN_DB) }
                    ?: preset.gainsDb
                EqualizerSettings(prefs.getBoolean(KEY_EQ_ON, false), preset, gains)
            },
            crossfadeSeconds = prefs.getInt(KEY_CROSSFADE, 0).takeIf { it in AudioEffects.CROSSFADE_CHOICES } ?: 0,
            sound = enumOf(prefs.getString(KEY_SOUND_EFFECT, null), SoundEffect.NONE),
        ),
    )
    override val effects: StateFlow<AudioEffects> = _effects.asStateFlow()

    override fun setEqualizer(settings: EqualizerSettings) {
        _effects.value = _effects.value.copy(equalizer = settings)
        prefs.edit {
            putBoolean(KEY_EQ_ON, settings.enabled)
            putString(KEY_EQ_PRESET, settings.preset.name)
            putString(KEY_EQ_GAINS, settings.gainsDb.joinToString(","))
        }
    }

    override fun setCrossfade(seconds: Int) {
        val chosen = seconds.takeIf { it in AudioEffects.CROSSFADE_CHOICES } ?: 0
        _effects.value = _effects.value.copy(crossfadeSeconds = chosen)
        prefs.edit { putInt(KEY_CROSSFADE, chosen) }
    }

    override fun setSoundEffect(effect: SoundEffect) {
        _effects.value = _effects.value.copy(sound = effect)
        prefs.edit { putString(KEY_SOUND_EFFECT, effect.name) }
    }

    private val _winampMode = MutableStateFlow(prefs.getBoolean(KEY_WINAMP_MODE, false))
    override val winampMode: StateFlow<Boolean> = _winampMode.asStateFlow()

    override fun setWinampMode(enabled: Boolean) {
        _winampMode.value = enabled
        if (enabled) {
            if (_foldmanMode.value) _foldmanMode.value = false
            if (_terminalMode.value) _terminalMode.value = false
            if (_winPhoneMode.value) _winPhoneMode.value = false
            prefs.edit {
                putBoolean(KEY_WINAMP_MODE, true)
                putBoolean(KEY_FOLDMAN_MODE, false)
                putBoolean(KEY_TERMINAL_MODE, false)
                putBoolean(KEY_WINPHONE_MODE, false)
            }
        } else {
            prefs.edit { putBoolean(KEY_WINAMP_MODE, false) }
        }
    }

    private val _winampSkin = MutableStateFlow(prefs.getString(KEY_WINAMP_SKIN, "asset:base-2.91.wsz") ?: "asset:base-2.91.wsz")
    override val winampSkin: StateFlow<String> = _winampSkin.asStateFlow()

    override fun setWinampSkin(skinId: String) {
        _winampSkin.value = skinId
        prefs.edit { putString(KEY_WINAMP_SKIN, skinId) }
    }

    private val _foldmanMode = MutableStateFlow(prefs.getBoolean(KEY_FOLDMAN_MODE, false))
    override val foldmanMode: StateFlow<Boolean> = _foldmanMode.asStateFlow()

    override fun setFoldmanMode(enabled: Boolean) {
        _foldmanMode.value = enabled
        if (enabled) {
            if (_winampMode.value) _winampMode.value = false
            if (_terminalMode.value) _terminalMode.value = false
            if (_winPhoneMode.value) _winPhoneMode.value = false
            prefs.edit {
                putBoolean(KEY_FOLDMAN_MODE, true)
                putBoolean(KEY_WINAMP_MODE, false)
                putBoolean(KEY_TERMINAL_MODE, false)
                putBoolean(KEY_WINPHONE_MODE, false)
            }
        } else {
            prefs.edit { putBoolean(KEY_FOLDMAN_MODE, false) }
        }
    }

    private val _foldmanFinish = MutableStateFlow(prefs.getString(KEY_FOLDMAN_FINISH, "BLUE_TPS_L2") ?: "BLUE_TPS_L2")
    override val foldmanFinish: StateFlow<String> = _foldmanFinish.asStateFlow()

    override fun setFoldmanFinish(finishId: String) {
        _foldmanFinish.value = finishId
        prefs.edit { putString(KEY_FOLDMAN_FINISH, finishId) }
    }

    private val _foldmanClicks = MutableStateFlow(prefs.getBoolean(KEY_FOLDMAN_CLICKS, true))
    override val foldmanClicks: StateFlow<Boolean> = _foldmanClicks.asStateFlow()

    override fun setFoldmanClicks(enabled: Boolean) {
        _foldmanClicks.value = enabled
        prefs.edit { putBoolean(KEY_FOLDMAN_CLICKS, enabled) }
    }

    private val _foldmanHaptics = MutableStateFlow(prefs.getBoolean(KEY_FOLDMAN_HAPTICS, true))
    override val foldmanHaptics: StateFlow<Boolean> = _foldmanHaptics.asStateFlow()

    override fun setFoldmanHaptics(enabled: Boolean) {
        _foldmanHaptics.value = enabled
        prefs.edit { putBoolean(KEY_FOLDMAN_HAPTICS, enabled) }
    }

    private val _terminalMode = MutableStateFlow(prefs.getBoolean(KEY_TERMINAL_MODE, false))
    override val terminalMode: StateFlow<Boolean> = _terminalMode.asStateFlow()

    override fun setTerminalMode(enabled: Boolean) {
        _terminalMode.value = enabled
        if (enabled) {
            if (_winampMode.value) _winampMode.value = false
            if (_foldmanMode.value) _foldmanMode.value = false
            if (_winPhoneMode.value) _winPhoneMode.value = false
            prefs.edit {
                putBoolean(KEY_TERMINAL_MODE, true)
                putBoolean(KEY_WINAMP_MODE, false)
                putBoolean(KEY_FOLDMAN_MODE, false)
                putBoolean(KEY_WINPHONE_MODE, false)
            }
        } else {
            prefs.edit { putBoolean(KEY_TERMINAL_MODE, false) }
        }
    }

    private val _terminalTheme = MutableStateFlow(prefs.getString(KEY_TERMINAL_THEME, "MATRIX") ?: "MATRIX")
    override val terminalTheme: StateFlow<String> = _terminalTheme.asStateFlow()

    override fun setTerminalTheme(themeId: String) {
        _terminalTheme.value = themeId
        prefs.edit { putString(KEY_TERMINAL_THEME, themeId) }
    }

    private val _winPhoneMode = MutableStateFlow(prefs.getBoolean(KEY_WINPHONE_MODE, false))
    override val winPhoneMode: StateFlow<Boolean> = _winPhoneMode.asStateFlow()

    override fun setWinPhoneMode(enabled: Boolean) {
        _winPhoneMode.value = enabled
        if (enabled) {
            if (_winampMode.value) _winampMode.value = false
            if (_foldmanMode.value) _foldmanMode.value = false
            if (_terminalMode.value) _terminalMode.value = false
            prefs.edit {
                putBoolean(KEY_WINPHONE_MODE, true)
                putBoolean(KEY_WINAMP_MODE, false)
                putBoolean(KEY_FOLDMAN_MODE, false)
                putBoolean(KEY_TERMINAL_MODE, false)
            }
        } else {
            prefs.edit { putBoolean(KEY_WINPHONE_MODE, false) }
        }
    }

    private val _winPhoneAccent = MutableStateFlow(prefs.getInt(KEY_WINPHONE_ACCENT, 0xFF1BA1E2.toInt()))
    override val winPhoneAccent: StateFlow<Int> = _winPhoneAccent.asStateFlow()

    override fun setWinPhoneAccent(argb: Int) {
        _winPhoneAccent.value = argb
        prefs.edit { putInt(KEY_WINPHONE_ACCENT, argb) }
    }

    private val _winPhoneDark = MutableStateFlow(prefs.getBoolean(KEY_WINPHONE_DARK, true))
    override val winPhoneDark: StateFlow<Boolean> = _winPhoneDark.asStateFlow()

    override fun setWinPhoneDark(dark: Boolean) {
        _winPhoneDark.value = dark
        prefs.edit { putBoolean(KEY_WINPHONE_DARK, dark) }
    }

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val KEY_EQ_ON = "equalizer"
        const val KEY_SOUND_EFFECT = "sound_effect"
        const val KEY_EQ_PRESET = "equalizer_preset"
        const val KEY_EQ_GAINS = "equalizer_gains"
        const val KEY_CROSSFADE = "crossfade_seconds"
        const val KEY_FINISH = "finish"
        const val KEY_CUSTOM = "custom_argb"
        const val KEY_GRAIN = "grain"
        const val KEY_SOUND = "startup_sound"
        const val KEY_HIDE_TRAY = "hide_now_playing_tray"
        const val KEY_NOSTALGIC = "nostalgic_now_playing"
        const val KEY_DISPLAY = "display_theme"
        const val KEY_HAPTICS = "haptics"
        const val KEY_HAPTIC_PROFILE = "haptic_profile"
        const val KEY_CLICKS = "clicks"
        const val KEY_AUTOPLAY = "autoplay"
        const val KEY_RECOMMENDATIONS = "online_recommendations"
        const val KEY_AVOID_REPEATS = "avoid_repeats"
        const val KEY_STAY_IN_PODIUM = "stay_in_podium"
        const val KEY_ONLINE_LYRICS = "online_lyrics"
        const val KEY_PODIUM_KEYBOARD = "podium_keyboard"
        const val KEY_IMMERSIVE = "immersive"
        const val KEY_TITLE_BAR_BATTERY = "title_bar_battery"
        const val KEY_GLITTER = "glitter"
        const val KEY_GLITTER_AMOUNT = "glitter_amount"
        const val KEY_GLITTER_DENSITY = "glitter_density"
        const val KEY_GLITTER_SIZE = "glitter_size"
        const val KEY_GLITTER_OPACITY = "glitter_opacity"
        const val KEY_GLITTER_ANIMATED = "glitter_animated"
        const val KEY_GLITTER_GLOW = "glitter_glow"
        const val KEY_GLITTER_TILT = "glitter_tilt"
        const val KEY_DISPLAY_FONT = "display_font"
        const val KEY_LYRICS_FONT = "lyrics_font"
        const val KEY_LYRICS_THEME = "lyrics_theme"
        const val KEY_LYRICS_BACKGROUND = "lyrics_background"
        const val KEY_DISPLAY_BACKGROUND = "display_background"
        const val KEY_DISPLAY_SOLID = "display_solid"
        const val KEY_DISPLAY_IMAGE = "display_image_uri"
        const val KEY_DISPLAY_IMAGE_OPACITY = "display_image_opacity"
        const val KEY_DISPLAY_CONTRAST = "display_contrast"
        const val KEY_MENU_GRADIENT_ENABLED = "menu_gradient_enabled"
        const val KEY_MENU_GRADIENT_ARGB = "menu_gradient_argb"
        const val KEY_SUBMENU_BLUR_PREVIEW = "submenu_blur_preview"
        const val KEY_BREADCRUMB_ARCH_ENABLED = "breadcrumb_arch_enabled"
        const val KEY_SHOW_HEADER_TITLE = "show_header_title"
        const val KEY_SHOW_STATUS_PILL = "show_status_pill"
        const val KEY_NOW_PLAYING_STYLE = "now_playing_style"
        const val KEY_WINAMP_MODE = "winamp_mode"
        const val KEY_WINAMP_SKIN = "winamp_skin"
        const val KEY_FOLDMAN_MODE = "foldman_mode"
        const val KEY_FOLDMAN_FINISH = "foldman_finish"
        const val KEY_FOLDMAN_CLICKS = "foldman_clicks"
        const val KEY_FOLDMAN_HAPTICS = "foldman_haptics"
        const val KEY_TERMINAL_MODE = "terminal_mode"
        const val KEY_TERMINAL_THEME = "terminal_theme"
        const val KEY_WINPHONE_MODE = "winphone_mode"
        const val KEY_WINPHONE_ACCENT = "winphone_accent"
        const val KEY_WINPHONE_DARK = "winphone_dark"
        const val OPAQUE = 0xFF000000.toInt()

        inline fun <reified E : Enum<E>> enumOf(name: String?, default: E): E =
            name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
    }
}
