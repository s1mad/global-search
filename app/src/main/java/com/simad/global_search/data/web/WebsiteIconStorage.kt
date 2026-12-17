package com.simad.global_search.data.web

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.AtomicFile
import androidx.core.graphics.scale
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume

internal class WebsiteIconStorage
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val client by lazy {
            OkHttpClient
                .Builder()
                .dns(
                    object : Dns {
                        override fun lookup(hostname: String): List<InetAddress> = Dns.SYSTEM
                            .lookup(hostname)
                            .filter(::isPublic)
                            .ifEmpty { throw UnknownHostException(hostname) }
                    },
                ).proxy(Proxy.NO_PROXY)
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(2, TimeUnit.SECONDS)
                .readTimeout(2, TimeUnit.SECONDS)
                .callTimeout(3, TimeUnit.SECONDS)
                .build()
        }

        suspend fun fetch(origin: HttpUrl): Bitmap? {
            val defaultIcon = checkNotNull(origin.resolve("/favicon.ico"))
            val iconUrl = download(origin)
                ?.decodeToString()
                ?.let { WebsiteIconLocation.declaredIcon(origin, it) }
                ?.takeUnless { it == defaultIcon }
            val bitmap = iconUrl?.let { download(it)?.let(::decode) } ?: download(defaultIcon)?.let(::decode) ?: return null
            coroutineContext.ensureActive()
            write(origin, bitmap)
            return bitmap
        }

        private fun write(
            origin: HttpUrl,
            bitmap: Bitmap,
        ) {
            val file = file(origin)
            try {
                val stream = file.startWrite()
                try {
                    val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.PNG
                    if (!bitmap.compress(format, 100, stream)) throw IOException("Could not encode website icon")
                    file.finishWrite(stream)
                } catch (failure: IOException) {
                    file.failWrite(stream)
                    throw failure
                }
                file.baseFile.parentFile
                    ?.listFiles { entry -> entry.extension == "icon" }
                    ?.sortedByDescending { it.lastModified() }
                    ?.drop(MAX_FILES)
                    ?.forEach { it.delete() }
            } catch (_: IOException) {
                return
            }
        }

        private suspend fun download(url: HttpUrl): ByteArray? = suspendCancellableCoroutine { continuation ->
            val call = client.newCall(
                Request
                    .Builder()
                    .url(url)
                    .header("Accept", "image/*, text/html")
                    .build(),
            )
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        continuation.resume(null)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        val bytes = try {
                            response.use(::readResponse)
                        } catch (_: IOException) {
                            null
                        }
                        continuation.resume(bytes)
                    }
                },
            )
        }

        private fun readResponse(response: Response): ByteArray? {
            val body = response.body
            if (!response.isSuccessful || body == null || body.contentLength() > MAX_BYTES) return null
            val source = body.source()
            if (source.request(MAX_BYTES + 1)) return null
            return source.readByteArray()
        }

        private fun decode(bytes: ByteArray): Bitmap? {
            val bitmap = decodeBitmap(bytes) ?: icoPng(bytes)?.let(::decodeBitmap) ?: return null
            val maxDimension = maxOf(bitmap.width, bitmap.height)
            if (maxDimension <= ICON_SIZE) return bitmap
            val width = (bitmap.width * ICON_SIZE / maxDimension).coerceAtLeast(1)
            val height = (bitmap.height * ICON_SIZE / maxDimension).coerceAtLeast(1)
            return bitmap.scale(width, height)
        }

        private fun decodeBitmap(bytes: ByteArray): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth !in 1..MAX_DECODE_SIZE || bounds.outHeight !in 1..MAX_DECODE_SIZE) return null
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }

        private fun icoPng(bytes: ByteArray): ByteArray? {
            if (bytes.size < 22) return null
            val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (data.getShort(0) != 0.toShort() || data.getShort(2) != 1.toShort()) return null
            val count = data.getShort(4).toInt() and 0xFFFF
            if (count !in 1..minOf(64, (bytes.size - 6) / 16)) return null
            return (0 until count)
                .mapNotNull { index ->
                    val entry = 6 + index * 16
                    val size = data.getInt(entry + 8)
                    val offset = data.getInt(entry + 12)
                    if (size < 8 || offset < 6 + count * 16 || offset > bytes.size - size) return@mapNotNull null
                    if (data.getInt(offset) != 0x474E5089) return@mapNotNull null
                    offset to size
                }.maxByOrNull { it.second }
                ?.let { (offset, size) -> bytes.copyOfRange(offset, offset + size) }
        }

        fun read(origin: HttpUrl): Bitmap? = try {
            file(origin).openRead().use(BitmapFactory::decodeStream)
        } catch (_: IOException) {
            null
        }

        private fun file(origin: HttpUrl): AtomicFile {
            val key = MessageDigest.getInstance("SHA-256").digest(origin.toString().encodeToByteArray()).joinToString("") { "%02x".format(it) }
            return AtomicFile(context.cacheDir.resolve("service-icons").resolve("$key.icon"))
        }

        private fun isPublic(address: InetAddress): Boolean {
            if (address.isAnyLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress ||
                address.isSiteLocalAddress || address.isMulticastAddress
            ) {
                return false
            }
            val octets = address.address
            val first = octets[0].toInt() and 0xFF
            val second = octets[1].toInt() and 0xFF
            return if (address is Inet6Address) {
                first in 0x20..0x3F
            } else {
                first in 1..223 && !(first == 100 && second in 64..127)
            }
        }

        private companion object {
            const val MAX_BYTES = 256 * 1024L
            const val MAX_DECODE_SIZE = 1024
            const val ICON_SIZE = 144
            const val MAX_FILES = 64
        }
    }
