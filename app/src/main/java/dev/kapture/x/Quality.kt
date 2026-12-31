package dev.kapture.x

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.MediaCodecInfo.CodecCapabilities
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Environment
import android.os.StatFs
import android.util.DisplayMetrics
import android.view.Display
import kotlin.math.abs
import kotlin.math.roundToInt

fun outputSize(w: Int, h: Int, height: Int, alignW: Int, alignH: Int): Pair<Int, Int> {
    val scale = if (height == 0) 1.0 else height.toDouble() / minOf(w, h)
    fun aligned(px: Int, step: Int) = ((px * scale / step).roundToInt().coerceAtMost(px / step)) * step
    return aligned(w, alignW) to aligned(h, alignH)
}

fun RecordingSettings.supportedBy(options: List<VideoOption>): RecordingSettings {
    val best = options.minByOrNull {
        abs(it.height - height) * 200 + abs(it.fps - fps)
    } ?: return this
    return copy(height = best.height, fps = best.fps,
        mbps = if (mbps == 0) 0 else mbps.coerceIn(best.minMbps, best.maxMbps))
}

@Suppress("DEPRECATION")
fun videoOptions(context: Context): List<VideoOption> {
    // A service has no activity window. Request the full display, even from split screen.
    val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        ?: return emptyList()
    val metrics = DisplayMetrics().also { display.getRealMetrics(it) }
    val w = metrics.widthPixels
    val h = metrics.heightPixels
    val maxRate = display.supportedModes.maxOfOrNull { it.refreshRate } ?: display.refreshRate
    val mime = MediaFormat.MIMETYPE_VIDEO_AVC
    val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        .filter { it.isEncoder && !it.isAlias && mime in it.supportedTypes }
        .sortedByDescending { it.isHardwareAccelerated }
    val choices = mutableListOf<VideoOption>()
    for (codec in codecs) {
        val caps = runCatching { codec.getCapabilitiesForType(mime) }.getOrNull() ?: continue
        if (CodecCapabilities.COLOR_FormatSurface !in caps.colorFormats) continue
        val video = caps.videoCapabilities ?: continue
        val min = maxOf(1, (video.bitrateRange.lower + 999_999) / 1_000_000)
        val max = minOf(200, video.bitrateRange.upper / 1_000_000)
        if (min > max) continue
        for (height in listOf(360, 480, 720, 1080, 1440, 0)) {
            if (height > minOf(w,h)) continue
            val (x,y) = outputSize(w, h, height, video.widthAlignment, video.heightAlignment)
            for (fps in listOf(15, 24, 30, 45, 60, 90, 120)) {
                if (fps > maxRate + 0.5f || choices.any { it.height == height && it.fps == fps }) continue
                if (!video.areSizeAndRateSupported(x,y,fps.toDouble())) continue
                val auto = (x * y * fps.toDouble() * 0.13 / 1_000_000).roundToInt().coerceIn(min,max)
                choices += VideoOption(height, fps, x, y, codec.isHardwareAccelerated, min, max, auto, codec.name)
            }
        }
    }
    return choices.sortedWith(compareBy({ it.height }, { it.fps }))
}

fun availableBytes(): Long = runCatching {
    StatFs(Environment.getExternalStorageDirectory().absolutePath).availableBytes
}.getOrDefault(0L)
