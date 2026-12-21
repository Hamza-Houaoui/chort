package app.podium.ecosystem

import android.content.ContentUris
import android.content.Context
import android.os.UserManager
import android.provider.MediaStore
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.io.Reader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/**
 * Lightweight authenticated HTTP server on port 17191 for syncing music library metadata
 * and streaming/downloading tracks across LAN and Tailscale peers.
 */
object MusicSyncServer {
    const val PORT = 17191
    private val running = AtomicBoolean(false)
    private val pool = Executors.newFixedThreadPool(6)
    @Volatile private var server: ServerSocket? = null

    fun start(context: Context) {
        val app = context.applicationContext
        val um = app.getSystemService(Context.USER_SERVICE) as? UserManager
        if (um != null && !um.isUserUnlocked) return
        if (running.getAndSet(true)) return
        thread(name = "music-sync-http") {
            var ss: ServerSocket? = null
            for (attempt in 1..5) {
                if (!running.get()) return@thread
                ss = runCatching {
                    ServerSocket().apply {
                        reuseAddress = true
                        bind(InetSocketAddress(PORT))
                    }
                }.getOrNull()
                if (ss != null) break
                Thread.sleep(1_500L)
            }
            val bound = ss ?: run {
                running.set(false)
                return@thread
            }
            server = bound
            while (running.get() && !bound.isClosed) {
                val client = runCatching { bound.accept() }.getOrNull() ?: break
                pool.execute {
                    runCatching { handleClient(app, client) }.onFailure {
                        runCatching { client.close() }
                    }
                }
            }
            running.set(false)
        }
    }

    fun stop() {
        running.set(false)
        runCatching { server?.close() }
        server = null
    }

    private class LineTooLongException : Exception()

    private fun readBoundedLine(reader: Reader, maxChars: Int): String? {
        val sb = StringBuilder()
        while (true) {
            val ch = reader.read()
            if (ch == -1) return if (sb.isEmpty()) null else sb.toString()
            if (ch == '\n'.code) return sb.toString().trimEnd('\r')
            if (sb.length >= maxChars) throw LineTooLongException()
            sb.append(ch.toChar())
        }
    }

    private fun handleClient(context: Context, socket: Socket) {
        runCatching { socket.soTimeout = 15_000 }
        socket.use { s ->
            val reader = s.getInputStream().bufferedReader()
            val out = s.getOutputStream()
            val requestLine = try {
                readBoundedLine(reader, MAX_LINE_LENGTH)
            } catch (e: LineTooLongException) {
                writeJson(out, 400, """{"error":"request line too long"}""")
                return
            } ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val path = parts[1]

            val headers = mutableMapOf<String, String>()
            var headerLines = 0
            while (true) {
                val line = try {
                    readBoundedLine(reader, MAX_LINE_LENGTH)
                } catch (e: LineTooLongException) {
                    writeJson(out, 431, """{"error":"header too large"}""")
                    return
                } ?: break
                if (line.isBlank()) break
                if (++headerLines > MAX_HEADERS) {
                    writeJson(out, 431, """{"error":"too many headers"}""")
                    return
                }
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
            }

            val expectedPass = EcosystemClient.state.passphrase
            val provided = headers["x-ecosystem-token"].orEmpty().toByteArray(Charsets.UTF_8)
            val expected = if (expectedPass.isNotEmpty()) EcosystemClient.tokenFor(expectedPass).toByteArray(Charsets.UTF_8) else ByteArray(0)
            if (expected.isEmpty() || !MessageDigest.isEqual(provided, expected)) {
                writeJson(out, 401, """{"error":"unauthorized"}""")
                return
            }

            when {
                path.startsWith("/library") -> writeJson(out, 200, queryLibraryJson(context))
                path.startsWith("/track/") -> {
                    val id = path.substringBefore('?').removePrefix("/track/").toLongOrNull()
                    if (id == null) writeJson(out, 400, """{"error":"bad id"}""") else writeTrackFile(context, out, id)
                }
                else -> writeJson(out, 200, """{"service":"music-pp","port":$PORT}""")
            }
        }
    }

    private fun queryLibraryJson(context: Context): String {
        val arr = JSONArray()
        val localSignatures = JSONObject()
        val uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val proj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
        )
        runCatching {
            context.contentResolver.query(uri, proj, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, "${MediaStore.Audio.Media.TITLE} ASC")?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val nameCol = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val title = c.getString(titleCol).orEmpty()
                    val artist = c.getString(artistCol).orEmpty()
                    val size = c.getLong(sizeCol)
                    arr.put(
                        JSONObject()
                            .put("id", id)
                            .put("title", title)
                            .put("artist", artist)
                            .put("album", c.getString(albumCol).orEmpty())
                            .put("durationMs", c.getLong(durCol))
                            .put("size", size)
                            .put("displayName", if (nameCol >= 0) c.getString(nameCol).orEmpty() else "")
                            .put("mimeType", if (mimeCol >= 0) c.getString(mimeCol).orEmpty() else "audio/mpeg"),
                    )
                    localSignatures.put(
                        "local|$id",
                        "${title.trim().lowercase()}|${artist.trim().lowercase()}|$size",
                    )
                }
            }
        }
        val favArr = JSONArray()
        val plArr = JSONArray()
        var radioJson = JSONObject()
        val app = context.applicationContext as? app.podium.PodiumApplication
        if (app != null) {
            runCatching {
                app.graph.localFavorites.favorites.value.forEach { favArr.put(it.value) }
                app.graph.playlists.playlists.value.orEmpty().forEach { pl ->
                    val trackIds = runCatching {
                        runBlocking {
                            app.graph.playlists.playlist(pl.id).firstOrNull()?.entries.orEmpty().map { it.track.id.value }
                        }
                    }.getOrDefault(emptyList())
                    plArr.put(
                        JSONObject()
                            .put("id", pl.id)
                            .put("name", pl.name)
                            .put("count", pl.trackCount)
                            .put("trackIds", JSONArray(trackIds)),
                    )
                }
                radioJson = app.graph.radioRepository.exportSyncJson()
            }
        }
        return JSONObject()
            .put("tracks", arr)
            .put("favorites", favArr)
            .put("playlists", plArr)
            .put("localSignatures", localSignatures)
            .put("radio", radioJson)
            .toString()
    }

    private fun writeTrackFile(context: Context, out: OutputStream, id: Long) {
        val exists = runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID),
                "${MediaStore.Audio.Media._ID} = ? AND ${MediaStore.Audio.Media.IS_MUSIC} != 0",
                arrayOf(id.toString()),
                null,
            )?.use { it.moveToFirst() } ?: false
        }.getOrDefault(false)
        if (!exists) {
            writeJson(out, 404, """{"error":"not found"}""")
            return
        }
        val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
        val length = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
        val input = runCatching { context.contentResolver.openInputStream(uri) }.getOrNull()
        if (input == null) {
            writeJson(out, 404, """{"error":"not found"}""")
            return
        }
        input.use { stream ->
            val lenHeader = if (length > 0) "Content-Length: $length\r\n" else ""
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\n${lenHeader}Connection: close\r\n\r\n".toByteArray())
            stream.copyTo(out, 16 * 1024)
            out.flush()
        }
    }

    private fun reasonPhrase(code: Int): String = when (code) {
        200 -> "OK"
        400 -> "Bad Request"
        401 -> "Unauthorized"
        404 -> "Not Found"
        431 -> "Request Header Fields Too Large"
        else -> "Error"
    }

    private fun writeJson(out: OutputStream, code: Int, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        out.write("HTTP/1.1 $code ${reasonPhrase(code)}\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(bytes)
        out.flush()
    }

    private const val MAX_HEADERS = 32
    private const val MAX_LINE_LENGTH = 4 * 1024
}
