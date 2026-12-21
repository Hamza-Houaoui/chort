package app.podium.feature.settings

import app.podium.core.designsystem.l10n.AppLanguage
import app.podium.core.designsystem.shell.DeviceAppearance
import app.podium.core.interaction.HapticProfile
import app.podium.player.api.AudioEffects
import app.podium.player.api.EqualizerSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The device's own settings: its finish, startup sound and touch feedback (D-26, D-32). */
interface DeviceSettingsRepository {
    val appearance: StateFlow<DeviceAppearance>

    /** A finish being tried on in Settings; the shell shows it instead of [appearance] while set. */
    val preview: StateFlow<DeviceAppearance?>
    val startupSound: StateFlow<Boolean>

    /** How the Wheel and the display answer touch (D-105), within the phone's own touch-feedback setting. */
    val hapticProfile: StateFlow<HapticProfile>

    /** The Wheel's audible click. */
    val clicks: StateFlow<Boolean>

    /** Autoplay (D-34): keep online music going, from the source's recommendations, avoiding repeats. */
    val autoplay: StateFlow<Boolean>
    val onlineRecommendations: StateFlow<Boolean>
    val avoidRepeats: StateFlow<Boolean>

    /**
     * After handing a song to the app that plays online music, bring Podium straight back to the
     * front (true) or leave the app showing (false). YOUTUBE_MUSIC_ARCHITECTURE §8.2.
     */
    val stayInPodium: StateFlow<Boolean>

    fun setStayInPodium(enabled: Boolean)

    /**
     * Online lyrics (D-11): whether Podium may send a song's title, artist, album and length to the
     * lyrics service. Asked once, the first time lyrics are opened; changeable in Settings.
     */
    val onlineLyrics: StateFlow<Boolean>

    fun setOnlineLyrics(enabled: Boolean)

    /**
     * Typing (D-45): the Podium keyboard, which the Wheel turns into (true), or the phone's own
     * keyboard (false).
     */
    val podiumKeyboard: StateFlow<Boolean>

    fun setPodiumKeyboard(enabled: Boolean)

    /** Settings ▸ Equaliser and Crossfade (D-76, D-77): how Podium's own player shapes the sound. */
    val effects: StateFlow<AudioEffects>

    fun setEqualizer(settings: EqualizerSettings)

    /** Seconds of overlap between songs; 0 is off. */
    fun setCrossfade(seconds: Int)

    /** Settings ▸ Equaliser ▸ Effect (D-89). */
    fun setSoundEffect(effect: app.podium.player.api.SoundEffect) {}

    /**
     * Full screen (D-85): Android's status and navigation bars hidden (a swipe from the edge shows
     * them for a moment), and the device's own title bar shows the time and, when [titleBarBattery],
     * the battery.
     */
    val immersive: StateFlow<Boolean> get() = Off

    fun setImmersive(enabled: Boolean) {}

    /** In full screen, whether the title bar shows the battery (the time always shows). */
    val titleBarBattery: StateFlow<Boolean> get() = On

    fun setTitleBarBattery(shown: Boolean) {}

    /**
     * Now Playing's action tray slides away when nothing has been touched for a while (D-108), leaving
     * the cover and the orb. The Wheel's next move only brings it back; nothing else happens until it
     * is up. Off by default: the tray is where Now Playing's actions live.
     */
    val hideNowPlayingTray: StateFlow<Boolean> get() = Off

    fun setHideNowPlayingTray(enabled: Boolean) {}

    /**
     * Now Playing's nostalgic layout (D-109): the cover beside its facts, the song centred under it,
     * the seek bar, and the vinyl's dot visualiser where the transport keys would be — no playback
     * keys at all, so the Wheel does the playing, as it did on the original. Off by default.
     */
    val nostalgicNowPlaying: StateFlow<Boolean> get() = Off

    fun setNostalgicNowPlaying(enabled: Boolean) {}

    /** Now Playing layout model: Modern, Nostalgic, or Arch. */
    val nowPlayingStyle: StateFlow<app.podium.core.designsystem.shell.NowPlayingStyle> get() = DefaultNowPlayingStyle

    fun setNowPlayingStyle(style: app.podium.core.designsystem.shell.NowPlayingStyle) {}

    /** Winamp 2.x Classic full-screen mode (Main + Equalizer + Playlist stacked). */
    val winampMode: StateFlow<Boolean> get() = Off

    fun setWinampMode(enabled: Boolean) {}

    /** Selected Winamp .wsz skin ("asset:base-2.91.wsz" or "file:<name>.wsz"). */
    val winampSkin: StateFlow<String> get() = DefaultWinampSkin

    fun setWinampSkin(skinId: String) {}

    /** Cassette Walkman / Studio Deck (Foldman) full-screen retro mode. */
    val foldmanMode: StateFlow<Boolean> get() = Off

    fun setFoldmanMode(enabled: Boolean) {}

    /** Cassette Walkman body finish preset id (BLUE_TPS_L2, SPORTS_YELLOW, MATTE_BLACK_DD, ANNIVERSARY_RED, BRUSHED_SILVER). */
    val foldmanFinish: StateFlow<String> get() = DefaultFoldmanFinish

    fun setFoldmanFinish(finishId: String) {}

    /** Mechanical key clack/thunk sound synthesis in Cassette Walkman mode. */
    val foldmanClicks: StateFlow<Boolean> get() = On

    fun setFoldmanClicks(enabled: Boolean) {}

    /** Mechanical key haptic feedback in Cassette Walkman mode. */
    val foldmanHaptics: StateFlow<Boolean> get() = On

    fun setFoldmanHaptics(enabled: Boolean) {}

    /** Linux Terminal TUI (ncmpcpp + cava) full-screen retro mode. */
    val terminalMode: StateFlow<Boolean> get() = Off

    fun setTerminalMode(enabled: Boolean) {}

    /** Selected Terminal TUI theme id (MATRIX, AMBER, TOKYO, GRUVBOX). */
    val terminalTheme: StateFlow<String> get() = DefaultTerminalTheme

    fun setTerminalTheme(themeId: String) {}

    /** Windows Phone 8.1 Xbox Music / Metro UI full-screen mode. */
    val winPhoneMode: StateFlow<Boolean> get() = Off

    fun setWinPhoneMode(enabled: Boolean) {}

    /** Windows Phone 8.1 accent color ARGB (defaults to Metro Cyan #1BA1E2). */
    val winPhoneAccent: StateFlow<Int> get() = DefaultWinPhoneAccent

    fun setWinPhoneAccent(argb: Int) {}

    /** Windows Phone 8.1 OLED dark (true) vs light (false) theme. */
    val winPhoneDark: StateFlow<Boolean> get() = On

    fun setWinPhoneDark(dark: Boolean) {}

    /** Interface language (Arabic, English, French, Turkish, Russian, or System Default). */
    val language: StateFlow<AppLanguage> get() = DefaultLang

    fun setLanguage(language: AppLanguage) {}

    fun setAppearance(appearance: DeviceAppearance)
    fun setPreview(appearance: DeviceAppearance?)
    fun setStartupSound(enabled: Boolean)
    fun setHapticProfile(profile: HapticProfile)
    fun setClicks(enabled: Boolean)
    fun setAutoplay(enabled: Boolean)
    fun setOnlineRecommendations(enabled: Boolean)
    fun setAvoidRepeats(enabled: Boolean)
}

private val Off: StateFlow<Boolean> = MutableStateFlow(false)
private val On: StateFlow<Boolean> = MutableStateFlow(true)
private val DefaultLang: StateFlow<AppLanguage> = MutableStateFlow(AppLanguage.SYSTEM)
private val DefaultWinampSkin: StateFlow<String> = MutableStateFlow("asset:base-2.91.wsz")
private val DefaultWinPhoneAccent: StateFlow<Int> = MutableStateFlow(0xFF1BA1E2.toInt())
private val DefaultFoldmanFinish: StateFlow<String> = MutableStateFlow("BLUE_TPS_L2")
private val DefaultTerminalTheme: StateFlow<String> = MutableStateFlow("MATRIX")
private val DefaultNowPlayingStyle: StateFlow<app.podium.core.designsystem.shell.NowPlayingStyle> =
    MutableStateFlow(app.podium.core.designsystem.shell.NowPlayingStyle.MODERN)
