package com.wajahatkarim.pockethog.data

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object Format {
    private val dayFormat = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val timeFormat = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)
    private val clockFormat = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.US)

    fun compact(value: Double): String {
        val size = abs(value)
        return when {
            size >= 1e9 -> scaled(value / 1e9) + "B"
            size >= 1e6 -> scaled(value / 1e6) + "M"
            size >= 1e4 -> scaled(value / 1e3) + "K"
            value == value.roundToLong().toDouble() -> String.format(Locale.US, "%,d", value.toLong())
            else -> scaled(value)
        }
    }

    fun compact(value: Long): String = compact(value.toDouble())

    private fun scaled(value: Double): String =
        String.format(Locale.US, if (abs(value) >= 100) "%.0f" else if (abs(value) >= 1) "%.1f" else "%.2f", value).let {
            if ('.' in it) it.trimEnd('0').trimEnd('.') else it
        }

    fun percent(value: Double): String = String.format(Locale.US, if (abs(value) < 10 && value != 0.0) "%.1f%%" else "%.0f%%", value)

    fun change(percent: Double): String = (if (percent >= 0) "+" else "−") + percent(abs(percent))

    fun duration(seconds: Double): String {
        val total = seconds.roundToLong()
        return when {
            seconds < 1 && seconds > 0 -> "${(seconds * 1000).roundToLong()}ms"
            total < 60 -> "${total}s"
            total < 3600 -> "${total / 60}m ${total % 60}s"
            total < 86400 -> "${total / 3600}h ${total % 3600 / 60}m"
            else -> "${total / 86400}d ${total % 86400 / 3600}h"
        }
    }

    fun clock(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        return if (total >= 3600) String.format(Locale.US, "%d:%02d:%02d", total / 3600, total % 3600 / 60, total % 60)
        else String.format(Locale.US, "%d:%02d", total / 60, total % 60)
    }

    fun ago(instant: Instant?, now: Instant = Instant.now()): String {
        if (instant == null) return "–"
        val seconds = Duration.between(instant, now).seconds
        return when {
            seconds < 60 -> "just now"
            seconds < 3600 -> "${seconds / 60}m ago"
            seconds < 86400 -> "${seconds / 3600}h ago"
            seconds < 86400 * 30 -> "${seconds / 86400}d ago"
            else -> dayFormat.format(instant.atZone(ZoneId.systemDefault()))
        }
    }

    fun dateTime(instant: Instant?): String = instant?.let { timeFormat.format(it.atZone(ZoneId.systemDefault())) } ?: "–"

    fun time(instant: Instant): String = clockFormat.format(instant.atZone(ZoneId.systemDefault()))

    /** Turns `2026-12-01` or `2026-12-01T00:00:00Z` into `Dec 1`, keeping the project's own calendar day. */
    fun day(text: String?): String? = runCatching { dayFormat.format(java.time.LocalDate.parse(text!!.take(10))) }.getOrNull()

    /** Chart labels are days, hours or plain words. */
    fun axisLabel(text: String): String {
        val day = day(text) ?: return text
        val hour = text.drop(11).take(5)
        return if (hour.isEmpty() || hour == "00:00") day else "$day $hour"
    }

    private val generatedId = Regex("[0-9a-fA-F-]{24,}")

    /** Anonymous visitors only have a long generated ID. Its end is what differs between them. */
    fun person(name: String): String = when {
        name.isBlank() -> "Anonymous"
        generatedId.matches(name) -> "Visitor " + name.takeLast(6)
        else -> name
    }

    fun count(value: Long, noun: String): String = compact(value) + " " + if (value == 1L) noun else noun + "s"

    /** `https://example.com/jobs/1?ref=x` becomes `/jobs/1`. */
    fun path(url: String): String = url.substringAfter("://").let { if ('/' in it) "/" + it.substringAfter('/') else it }.substringBefore('?').substringBefore('#')

    private val eventNames = mapOf(
        "\$pageview" to "Pageview",
        "\$pageleave" to "Pageleave",
        "\$autocapture" to "Autocapture",
        "\$screen" to "Screen",
        "\$rageclick" to "Rageclick",
        "\$identify" to "Identify",
        "\$exception" to "Exception",
        "\$set" to "Set person properties",
        "\$web_vitals" to "Web vitals",
        "\$feature_flag_called" to "Feature flag called",
    )

    fun eventName(event: String): String = eventNames[event] ?: event
}
