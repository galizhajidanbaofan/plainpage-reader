package io.github.galizhajidanbaofan.plainpage.data.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import java.io.File

/**
 * 从音频/视频文件里读元信息。
 *
 * 用平台的 [MediaMetadataRetriever]（AOSP，不额外占包体）；它只读文件头，
 * 不解码整段音频，因此对几百 MB 的有声书也很快。
 *
 * 所有取值都可能为 null：容器里没写标签、编码器裁掉了元数据、文件损坏……
 * 这些情况一律降级成「用文件名当书名」，绝不因为元数据缺失让导入失败。
 */
object MediaMetadataReader {

    data class Metadata(
        val title: String?,
        val artist: String?,
        val durationMs: Long?,
    )

    fun read(file: File): Metadata {
        if (!file.isFile || file.length() == 0L) return Metadata(null, null, null)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            Metadata(
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.trim()?.takeIf { it.isNotEmpty() },
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.trim()?.takeIf { it.isNotEmpty() },
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.takeIf { it > 0L },
            )
        } catch (_: RuntimeException) {
            // 部分损坏容器会抛 RuntimeException（IllegalArgumentException 的父类之一），
            // 这里兜住：元数据读不出来是常态，不该让导入中断。
            Metadata(null, null, null)
        } finally {
            runCatching { retriever.release() }
        }
    }

    /**
     * 取一张可用于书架封面的位图。
     *
     * 音频：优先内嵌封面（ID3/MP4 atom），没有再返回 null；
     * 视频：取第 1 秒的一帧（太靠前往往是黑场）。
     */
    fun coverBitmap(file: File, isVideo: Boolean): Bitmap? {
        if (!file.isFile || file.length() == 0L) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            if (isVideo) {
                retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.embeddedPicture?.let { bytes ->
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }
            }
        } catch (_: RuntimeException) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
