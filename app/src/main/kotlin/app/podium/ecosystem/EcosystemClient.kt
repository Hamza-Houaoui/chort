package app.podium.ecosystem

import android.content.Context
import android.net.Uri
import android.os.Bundle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import kotlin.concurrent.thread

data class MusicPeer(
    val deviceId: String,
    val name: String,
    val lanIp: String,
    val tailscaleIp: String,
    val online: Boolean,
)

data class MusicEcoState(
    val connectedToHub: Boolean = false,
    val passphrase: String = "",
    val syncthingFallback: Boolean = false,
    val peers: List<MusicPeer> = emptyList(),
)

/**
 * Connects Music P&P (CHORT) to MetroWin Launcher's EcosystemProvider,
 * derives the music sync auth token, resolves LAN-first -> Tailscale fallback routes,
 * and publishes Now Playing / library status back to the Hub and Live Tile.
 */
object EcosystemClient {
    private val PROVIDER_URI = Uri.parse("content://com.metrowin.launcher.ecosystem")
    private val TILE_URI = Uri.parse("content://com.metrowin.launcher.tiles")

    private val _state = MutableStateFlow(MusicEcoState())
    val stateFlow: StateFlow<MusicEcoState> = _state.asStateFlow()

    @Volatile private var nowPlayingActive = false

    val state: MusicEcoState
        get() = _state.value

    fun tokenFor(passphrase: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("$passphrase:music".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun syncFromHub(context: Context) {
        val app = context.applicationContext
        thread(name = "music-eco-sync") {
            val bundle = runCatching {
                app.contentResolver.call(PROVIDER_URI, "get_config", null, null)
            }.getOrNull() ?: return@thread
            val raw = bundle.getString("json") ?: return@thread
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@thread
            val arr = json.optJSONArray("peers")
            val peers = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        add(
                            MusicPeer(
                                deviceId = o.optString("deviceId"),
                                name = o.optString("name"),
                                lanIp = o.optString("lanIp"),
                                tailscaleIp = o.optString("tailscaleIp"),
                                online = o.optBoolean("online", false),
                            ),
                        )
                    }
                }
            }
            val passphrase = json.optString("passphrase")
            _state.value = MusicEcoState(
                connectedToHub = true,
                passphrase = passphrase,
                syncthingFallback = json.optBoolean("syncthingFallback", false),
                peers = peers,
            )
            if (passphrase.isNotBlank()) {
                val um = app.getSystemService(Context.USER_SERVICE) as? android.os.UserManager
                if (um == null || um.isUserUnlocked) MusicSyncServer.start(app)
            }
        }
    }

    fun reportStatus(context: Context, trackCount: Int, libraryManifestJson: String) {
        val app = context.applicationContext
        runCatching {
            val extras = Bundle().apply {
                putInt("httpPort", MusicSyncServer.PORT)
                putString("status", "Sync :${MusicSyncServer.PORT} · ${state.peers.size} peers")
                putString("manifestJson", libraryManifestJson)
            }
            app.contentResolver.call(PROVIDER_URI, "report_status", "app.podium", extras)
        }
        if (trackCount > 0 && !nowPlayingActive) {
            runCatching {
                val tileExtras = Bundle().apply {
                    putString("title", "Music")
                    putString("text", "$trackCount tracks synced")
                    putInt("count", trackCount)
                }
                app.contentResolver.call(TILE_URI, "publish", null, tileExtras)
            }
        }
    }

    fun clearNowPlaying() {
        nowPlayingActive = false
    }

    fun publishNowPlaying(context: Context, title: String, artist: String, isPlaying: Boolean) {
        if (title.isBlank()) return
        nowPlayingActive = true
        val app = context.applicationContext
        runCatching {
            val tileExtras = Bundle().apply {
                putString("title", title)
                putString("text", if (artist.isNotBlank()) "$artist · ${if (isPlaying) "playing" else "paused"}" else if (isPlaying) "playing" else "paused")
                putInt("count", if (isPlaying) 1 else 0)
            }
            app.contentResolver.call(TILE_URI, "publish", null, tileExtras)
        }
    }

    fun resolveBestIp(peer: MusicPeer): String {
        if (peer.lanIp.isNotBlank()) {
            val ok = runCatching {
                Socket().use { s -> s.connect(InetSocketAddress(peer.lanIp, MusicSyncServer.PORT), 400) }
                true
            }.getOrDefault(false)
            if (ok) return peer.lanIp
        }
        return peer.tailscaleIp.ifBlank { peer.lanIp }
    }
}
