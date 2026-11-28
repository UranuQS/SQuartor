package com.squartor.reader.model

import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class ReadingSessionSource {
    READ,
    LISTEN;

    companion object {
        fun fromName(raw: String?): ReadingSessionSource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: READ
    }
}

@Immutable
data class ReadingSession(
    val bookId: String,
    val startEpochMs: Long,
    val endEpochMs: Long,
    val durationSec: Int,
    val source: ReadingSessionSource = ReadingSessionSource.READ,
) {
    fun yearMonth(zone: ZoneId = ZoneId.systemDefault()): YearMonth =
        YearMonth.from(Instant.ofEpochMilli(startEpochMs).atZone(zone))

    fun localDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        Instant.ofEpochMilli(startEpochMs).atZone(zone).toLocalDate()

    fun toJsonLine(): String = JSONObject().apply {
        put("bookId", bookId)
        put("startEpochMs", startEpochMs)
        put("endEpochMs", endEpochMs)
        put("durationSec", durationSec)
        put("source", source.name)
    }.toString()

    companion object {
        private val MONTH_FILE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

        fun fileNameFor(ym: YearMonth): String = "sessions-${ym.format(MONTH_FILE_FMT)}.jsonl"

        fun fromJsonLine(line: String): ReadingSession? {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return null
            return runCatching {
                val obj = JSONObject(trimmed)
                val bookId = obj.optString("bookId", "").trim()
                val durationSec = obj.optInt("durationSec", 0)
                val startMs = obj.optLong("startEpochMs", 0L)
                val endMs = obj.optLong("endEpochMs", startMs)
                if (bookId.isEmpty() || durationSec <= 0 || startMs <= 0L) return null
                ReadingSession(
                    bookId = bookId,
                    startEpochMs = startMs,
                    endEpochMs = maxOf(endMs, startMs),
                    durationSec = durationSec,
                    source = ReadingSessionSource.fromName(obj.optString("source")),
                )
            }.getOrNull()
        }
    }
}

object ReadingTimerPolicy {
    const val IDLE_PAUSE_MILLIS: Long = 90_000L
    const val FLUSH_INTERVAL_SEC: Int = 10

    fun isActiveAt(nowElapsedMs: Long, lastActivityElapsedMs: Long): Boolean {
        if (lastActivityElapsedMs <= 0L) return true
        val delta = nowElapsedMs - lastActivityElapsedMs
        return delta in 0L until IDLE_PAUSE_MILLIS
    }
}
