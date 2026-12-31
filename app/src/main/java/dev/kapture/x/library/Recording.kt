package dev.kapture.x.library

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Recording(
    val uri: String,
    val filename: String,
    val path: String,
    val createdMs: Long,
    val durationMs: Long,
    val bytes: Long,
    val width: Int,
    val height: Int,
    val favorite: Boolean = false,
) {
    val title get() = filename.substringBeforeLast('.')
    val dimensions get() = if (width > 0 && height > 0) "$width × $height" else "MP4"
}

internal enum class LibraryOrder(val label: String, val compare: Comparator<Recording>) {
    NEWEST("Newest", compareByDescending { it.createdMs }),
    OLDEST("Oldest", compareBy { it.createdMs }),
    NAME("Name", compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }),
    SIZE("Largest", compareByDescending { it.bytes }),
    DURATION("Longest", compareByDescending { it.durationMs }),
}

internal fun List<Recording>.filtered(query: String, favorites: Boolean, order: LibraryOrder): List<Recording> {
    val term = query.trim()
    return filter { (!favorites || it.favorite) && it.filename.contains(term, ignoreCase = true) }
        .sortedWith(order.compare)
}

private val reserved = Regex("[\\\\/:*?\"<>|\\p{Cc}]+")
private val timestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss_SSS", Locale.US)

// Treat all input as one segment, never an absolute or nested path.
internal fun cleanSegment(input: String): String = input.trim().replace(reserved, "_")
    .take(64).trimEnd { it.isHighSurrogate() }.trim { it.isWhitespace() || it == '.' }

internal fun outputName(prefix: String, fallback: String, time: LocalDateTime): String =
    cleanSegment(prefix).ifEmpty { fallback } + "_" + time.format(timestamp) + ".mp4"

internal fun durationLabel(ms: Long): String {
    val seconds = ms.coerceAtLeast(0) / 1_000
    val base = String.format(Locale.US, "%02d:%02d", seconds / 60 % 60, seconds % 60)
    return if (seconds >= 3600) "${seconds / 3600}:$base" else base
}
