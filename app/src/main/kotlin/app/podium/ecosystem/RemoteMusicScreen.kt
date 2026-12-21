package app.podium.ecosystem

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.podium.AppGraph
import app.podium.core.designsystem.component.LocalScreenInsets
import app.podium.core.designsystem.component.MenuRow
import app.podium.core.designsystem.component.SectionHeader
import app.podium.core.designsystem.component.formatDuration
import app.podium.core.designsystem.theme.PodiumTheme
import app.podium.core.model.TrackId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemoteTrack(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val size: Long,
    val displayName: String,
    val mimeType: String,
) {
    fun signature(): String = "${title.trim().lowercase()}|${artist.trim().lowercase()}|$size"
}

data class RemotePlaylist(
    val name: String,
    val trackIds: List<String>,
)

private data class RemoteLibrary(
    val ip: String,
    val tracks: List<RemoteTrack>,
    val favoriteIds: List<String>,
    val playlists: List<RemotePlaylist>,
    val radio: JSONObject?,
    val localSignatures: Map<String, String>,
)

private val remoteBatchInProgress = java.util.concurrent.atomic.AtomicBoolean(false)

@Composable
fun RemoteMusicScreen(graph: AppGraph) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = PodiumTheme.colors
    val type = PodiumTheme.type
    val insets = LocalScreenInsets.current

    val ecoState by EcosystemClient.stateFlow.collectAsState()
    var selectedPeer by remember { mutableStateOf<MusicPeer?>(null) }
    var activeIp by remember { mutableStateOf("") }
    var remoteTracks by remember { mutableStateOf<List<RemoteTrack>>(emptyList()) }
    var remoteFavIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var remotePlaylists by remember { mutableStateOf<List<RemotePlaylist>>(emptyList()) }
    var remoteRadioJson by remember { mutableStateOf<JSONObject?>(null) }
    var localSignatures by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("") }
    var downloadedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var remoteLocalSignatures by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var loadJob by remember { mutableStateOf<Job?>(null) }
    var batchDownloading by remember { mutableStateOf(false) }

    fun refreshHub() {
        EcosystemClient.syncFromHub(context)
        scope.launch {
            localSignatures = withContext(Dispatchers.IO) { queryLocalSignatures(context) }
        }
    }

    LaunchedEffect(Unit) {
        refreshHub()
    }

    fun loadPeer(peer: MusicPeer) {
        loadJob?.cancel()
        selectedPeer = peer
        loading = true
        statusText = "Connecting to ${peer.name}..."
        remoteTracks = emptyList()
        loadJob = scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val ip = EcosystemClient.resolveBestIp(peer)
                    if (ip.isBlank()) error("No IP for ${peer.name}")
                    val url = URL("http://$ip:${MusicSyncServer.PORT}/library")
                    val conn = (url.openConnection() as HttpURLConnection).apply {
                        connectTimeout = 4000
                        readTimeout = 8000
                        setRequestProperty("X-Ecosystem-Token", EcosystemClient.tokenFor(ecoState.passphrase))
                    }
                    try {
                        val code = conn.responseCode
                        if (code != 200) error("HTTP $code from $ip")
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val json = JSONObject(body)
                        val tArr = json.optJSONArray("tracks")
                        val tracks = buildList {
                            if (tArr != null) {
                                for (i in 0 until tArr.length()) {
                                    val o = tArr.optJSONObject(i) ?: continue
                                    add(
                                        RemoteTrack(
                                            id = o.optLong("id"),
                                            title = o.optString("title"),
                                            artist = o.optString("artist"),
                                            album = o.optString("album"),
                                            durationMs = o.optLong("durationMs"),
                                            size = o.optLong("size"),
                                            displayName = o.optString("displayName"),
                                            mimeType = o.optString("mimeType").ifBlank { "audio/mpeg" },
                                        ),
                                    )
                                }
                            }
                        }
                        val favArr = json.optJSONArray("favorites")
                        val favs = buildList {
                            if (favArr != null) for (i in 0 until favArr.length()) add(favArr.optString(i))
                        }.filter { it.isNotBlank() }
                        val plArr = json.optJSONArray("playlists")
                        val pls = buildList {
                            if (plArr != null) {
                                for (i in 0 until plArr.length()) {
                                    val po = plArr.optJSONObject(i) ?: continue
                                    val name = po.optString("name").takeIf { it.isNotBlank() } ?: continue
                                    val idsArr = po.optJSONArray("trackIds")
                                    val tids = buildList {
                                        if (idsArr != null) for (j in 0 until idsArr.length()) {
                                            idsArr.optString(j).takeIf { it.isNotBlank() }?.let(::add)
                                        }
                                    }
                                    add(RemotePlaylist(name, tids))
                                }
                            }
                        }
                        val radioObj = json.optJSONObject("radio")
                        val sigObj = json.optJSONObject("localSignatures")
                        val localSigs = buildMap {
                            if (sigObj != null) {
                                for (key in sigObj.keys()) {
                                    val sig = sigObj.optString(key)
                                    if (sig.isNotBlank()) put(key, sig)
                                }
                            }
                        }
                        RemoteLibrary(ip, tracks, favs, pls, radioObj, localSigs)
                    } finally {
                        conn.disconnect()
                    }
                }
            }
            if (!isActive) return@launch
            loading = false
            result.onSuccess { lib ->
                activeIp = lib.ip
                remoteTracks = lib.tracks
                remoteFavIds = lib.favoriteIds
                remotePlaylists = lib.playlists
                remoteRadioJson = lib.radio
                remoteLocalSignatures = lib.localSignatures
                val rCount = (lib.radio?.optJSONArray("favorites")?.length() ?: 0) + (lib.radio?.optJSONArray("custom")?.length() ?: 0)
                statusText = "${lib.tracks.size} tracks · ${lib.favoriteIds.size} favs · ${lib.playlists.size} playlists · $rCount radio (${lib.ip})"
            }.onFailure { err ->
                statusText = err.message ?: "Connection failed"
            }
        }
    }

    fun syncMetadata() {
        scope.launch {
            val localIndex = withContext(Dispatchers.IO) { queryLocalTrackIdsBySignature(context) }
            val fallbackSignatures = remoteTracks.associate { "local|${it.id}" to it.signature() }
            fun resolve(raw: String): TrackId? = if (raw.startsWith("local|")) {
                val sig = remoteLocalSignatures[raw] ?: fallbackSignatures[raw] ?: return null
                localIndex[sig]
            } else {
                runCatching { TrackId(raw) }.getOrNull()
            }
            var addedFavs = 0
            var addedPlaylists = 0
            var missingLocal = 0
            val existingFavs = graph.localFavorites.favorites.value
            val toImport = buildList {
                for (raw in remoteFavIds) {
                    val resolved = resolve(raw)
                    if (resolved == null && raw.startsWith("local|")) missingLocal++
                    else if (resolved != null && resolved !in existingFavs) add(resolved)
                }
            }.distinct()
            if (toImport.isNotEmpty()) {
                graph.localFavorites.import(toImport)
                addedFavs = toImport.size
            }
            val existingByName = graph.playlists.playlists.value.orEmpty().associateBy { it.name.lowercase() }
            for (pl in remotePlaylists) {
                val songs = buildList {
                    for (raw in pl.trackIds) {
                        val resolved = resolve(raw)
                        if (resolved == null && raw.startsWith("local|")) missingLocal++
                        else if (resolved != null) add(resolved)
                    }
                }.distinct()
                val existing = existingByName[pl.name.lowercase()]
                if (existing == null) {
                    graph.playlists.create(pl.name, songs)
                    addedPlaylists++
                } else if (songs.isNotEmpty()) {
                    graph.playlists.add(existing.id, songs) { }
                }
            }
            val addedRadio = withContext(Dispatchers.IO) {
                remoteRadioJson?.let { graph.radioRepository.importSyncJson(it) } ?: 0
            }
            val missingNote = if (missingLocal > 0) " ($missingLocal songs not downloaded yet)" else ""
            statusText = "Synced: +$addedFavs favorites, +$addedPlaylists playlists, +$addedRadio radio$missingNote"
        }
    }

    fun downloadTrack(track: RemoteTrack) {
        if (activeIp.isBlank() && selectedPeer == null) return
        scope.launch {
            statusText = "Downloading ${track.title}..."
            var ok = if (activeIp.isNotBlank()) withContext(Dispatchers.IO) {
                downloadRemoteTrack(context, activeIp, ecoState.passphrase, track)
            } else false
            if (!ok) {
                val peer = selectedPeer
                val freshIp = if (peer != null) withContext(Dispatchers.IO) { EcosystemClient.resolveBestIp(peer) } else ""
                if (freshIp.isNotBlank()) {
                    activeIp = freshIp
                    ok = withContext(Dispatchers.IO) {
                        downloadRemoteTrack(context, freshIp, ecoState.passphrase, track)
                    }
                }
            }
            if (ok) {
                downloadedIds = downloadedIds + track.id
                localSignatures = localSignatures + track.signature()
                statusText = "Saved ${track.title} to Music/Podium"
            } else {
                statusText = "Failed downloading ${track.title}"
            }
        }
    }

    val missingTracks = remember(remoteTracks, localSignatures) {
        remoteTracks.filter { it.signature() !in localSignatures }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.canvas)
            .padding(top = insets.top, bottom = insets.bottom),
    ) {
        item {
            SectionHeader("ecosystem sync")
        }
        item {
            MenuRow(
                label = if (ecoState.connectedToHub) "Hub connected (${ecoState.peers.size} peers)" else "Hub not linked",
                focused = false,
                value = "refresh",
                showChevron = false,
                modifier = Modifier.clickable { refreshHub() },
            )
        }
        item {
            BasicText(
                text = "Syncthing fallback: ${if (ecoState.syncthingFallback) "ON" else "OFF"}" +
                    if (statusText.isNotBlank()) "\n$statusText" else "",
                style = type.caption.copy(color = colors.labelSecondary),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
        }

        if (selectedPeer == null) {
            item { SectionHeader("devices") }
            if (ecoState.peers.isEmpty()) {
                item {
                    BasicText(
                        text = "No peers found. Link devices in Win Launcher -> Devices.",
                        style = type.caption.copy(color = colors.labelSecondary),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            } else {
                items(ecoState.peers, key = { it.deviceId }) { peer ->
                    MenuRow(
                        label = peer.name,
                        focused = false,
                        value = peer.lanIp.ifBlank { peer.tailscaleIp }.ifBlank { if (peer.online) "online" else "offline" },
                        modifier = Modifier.clickable { loadPeer(peer) },
                    )
                }
            }
        } else {
            item {
                MenuRow(
                    label = "Back to devices",
                    focused = false,
                    value = selectedPeer?.name.orEmpty(),
                    showChevron = false,
                    modifier = Modifier.clickable {
                        loadJob?.cancel()
                        selectedPeer = null
                        remoteTracks = emptyList()
                        remoteLocalSignatures = emptyMap()
                        statusText = ""
                    },
                )
            }
            if (!loading && (remoteFavIds.isNotEmpty() || remotePlaylists.isNotEmpty() || remoteRadioJson != null)) {
                item {
                    MenuRow(
                        label = "Sync playlists, favs & radio",
                        focused = false,
                        value = "${remotePlaylists.size} pl · ${remoteFavIds.size} fav",
                        showChevron = false,
                        modifier = Modifier.clickable { syncMetadata() },
                    )
                }
            }
            if (!loading && missingTracks.isNotEmpty()) {
                item {
                    MenuRow(
                        label = "Download all missing",
                        focused = false,
                        value = "${missingTracks.size} tracks",
                        showChevron = false,
                        modifier = Modifier.clickable {
                            if (!remoteBatchInProgress.compareAndSet(false, true)) return@clickable
                            batchDownloading = true
                            val targets = missingTracks
                            graph.appScope.launch {
                                try {
                                    var count = 0
                                    for (t in targets) {
                                        statusText = "Downloading ${count + 1}/${targets.size}: ${t.title}"
                                        var ok = if (activeIp.isNotBlank()) withContext(Dispatchers.IO) {
                                            downloadRemoteTrack(context, activeIp, ecoState.passphrase, t)
                                        } else false
                                        if (!ok) {
                                            val peer = selectedPeer
                                            val freshIp = if (peer != null) {
                                                withContext(Dispatchers.IO) { EcosystemClient.resolveBestIp(peer) }
                                            } else ""
                                            if (freshIp.isNotBlank()) {
                                                activeIp = freshIp
                                                ok = withContext(Dispatchers.IO) {
                                                    downloadRemoteTrack(context, freshIp, ecoState.passphrase, t)
                                                }
                                            }
                                        }
                                        if (ok) {
                                            count++
                                            downloadedIds = downloadedIds + t.id
                                            localSignatures = localSignatures + t.signature()
                                        }
                                    }
                                    statusText = "Downloaded $count/${targets.size} tracks"
                                    if (count > 0 && (remotePlaylists.isNotEmpty() || remoteFavIds.isNotEmpty())) {
                                        syncMetadata()
                                    }
                                } finally {
                                    remoteBatchInProgress.set(false)
                                    batchDownloading = false
                                }
                            }
                        },
                    )
                }
            }
            item { SectionHeader(if (loading) "loading..." else "peer tracks (${remoteTracks.size})") }
            items(remoteTracks, key = { it.id }) { track ->
                val isLocal = track.id in downloadedIds || track.signature() in localSignatures
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isLocal) { downloadTrack(track) }
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        BasicText(
                            text = track.title.ifBlank { track.displayName },
                            style = type.body.copy(color = colors.labelPrimary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        BasicText(
                            text = "${track.artist.ifBlank { "Unknown" }} · ${formatDuration(track.durationMs)}",
                            style = type.caption.copy(color = colors.labelSecondary),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    BasicText(
                        text = if (isLocal) "on device" else "download",
                        style = type.caption.copy(color = if (isLocal) colors.labelSecondary else colors.highlight),
                    )
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun queryLocalSignatures(context: Context): Set<String> {
    val set = HashSet<String>()
    val proj = arrayOf(MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.SIZE)
    runCatching {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            proj,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        )?.use { c ->
            val tCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val aCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val sCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            while (c.moveToNext()) {
                val sig = "${c.getString(tCol).orEmpty().trim().lowercase()}|${c.getString(aCol).orEmpty().trim().lowercase()}|${c.getLong(sCol)}"
                set.add(sig)
            }
        }
    }
    return set
}

private fun queryLocalTrackIdsBySignature(context: Context): Map<String, TrackId> {
    val map = HashMap<String, TrackId>()
    val proj = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST,
        MediaStore.Audio.Media.SIZE,
    )
    runCatching {
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            proj,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0",
            null,
            null,
        )?.use { c ->
            val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val tCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val aCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val sCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            while (c.moveToNext()) {
                val sig = "${c.getString(tCol).orEmpty().trim().lowercase()}|${c.getString(aCol).orEmpty().trim().lowercase()}|${c.getLong(sCol)}"
                if (sig !in map) map[sig] = TrackId("local|${c.getLong(idCol)}")
            }
        }
    }
    return map
}

private fun downloadRemoteTrack(context: Context, ip: String, passphrase: String, track: RemoteTrack): Boolean {
    var pendingUri: android.net.Uri? = null
    try {
        val url = URL("http://$ip:${MusicSyncServer.PORT}/track/${track.id}")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 5000
            readTimeout = 30000
            setRequestProperty("X-Ecosystem-Token", EcosystemClient.tokenFor(passphrase))
        }
        try {
            if (conn.responseCode != 200) return false
            val safeName = track.displayName.ifBlank { "${track.title.ifBlank { "track_${track.id}" }}.mp3" }
                .replace(Regex("[/\\\\:*?\"<>|]"), "_")
            val cv = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Audio.Media.TITLE, track.title.ifBlank { safeName })
                put(MediaStore.Audio.Media.ARTIST, track.artist)
                put(MediaStore.Audio.Media.ALBUM, track.album)
                put(MediaStore.Audio.Media.MIME_TYPE, track.mimeType)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/Podium")
                    put(MediaStore.Audio.Media.IS_PENDING, 1)
                }
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cv) ?: return false
            pendingUri = uri
            val outStream = context.contentResolver.openOutputStream(uri)
            if (outStream == null) {
                context.contentResolver.delete(uri, null, null)
                pendingUri = null
                return false
            }
            outStream.use { out ->
                conn.inputStream.use { input -> input.copyTo(out) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cv.clear()
                cv.put(MediaStore.Audio.Media.IS_PENDING, 0)
                context.contentResolver.update(uri, cv, null, null)
            }
            pendingUri = null
            return true
        } finally {
            conn.disconnect()
        }
    } catch (t: Throwable) {
        pendingUri?.let { uri -> runCatching { context.contentResolver.delete(uri, null, null) } }
        if (t is kotlinx.coroutines.CancellationException) throw t
        return false
    }
}
