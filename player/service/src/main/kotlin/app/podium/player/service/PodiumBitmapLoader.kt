@file:OptIn(UnstableApi::class)

package app.podium.player.service

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import app.podium.core.model.ArtworkRef
import app.podium.sources.api.ArtworkPayload
import app.podium.sources.api.ArtworkResolver
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future

/**
 * Notification/lock-screen artwork. `podium-art://` URIs are resolved through the owning source's
 * ArtworkFacet (no provider URLs in the session); anything else goes to Media3's default loader.
 */
class PodiumBitmapLoader(context: Context, private val artwork: ArtworkResolver) : BitmapLoader {
    private val delegate = DataSourceBitmapLoader.Builder(context).build()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun supportsMimeType(mimeType: String): Boolean = delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = delegate.decodeBitmap(data)

    fun release() {
        scope.cancel()
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        if (uri.scheme != ArtworkRef.SCHEME) return delegate.loadBitmap(uri)
        return scope.future {
            when (val payload = artwork.load(uri.toString(), SIZE_PX)) {
                is ArtworkPayload.LocalFile -> decodeFileSampled(payload.path)
                is ArtworkPayload.Bytes -> decodeBytesSampled(payload.bytes)
                null -> null
            } ?: throw IllegalStateException("No artwork for $uri")
        }
    }

    private fun decodeFileSampled(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private fun decodeBytesSampled(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun sampleSize(width: Int, height: Int): Int {
        if (width <= 0 || height <= 0) return 1
        var sample = 1
        while (width / sample > SIZE_PX || height / sample > SIZE_PX) sample *= 2
        return sample
    }

    private companion object {
        const val SIZE_PX = 512
    }
}
