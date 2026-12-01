package ch.rolfwalker.nutrisight.core

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** The app is German only (like the iOS app). Locale de-CH for numbers and dates. */
object Lang {
    val locale: Locale = Locale.forLanguageTag("de-CH")
}

/** Text with optional String.format arguments. Kept as a function so texts can be found and changed in one place. */
fun L(text: String, vararg args: Any?): String = if (args.isEmpty()) text else String.format(Lang.locale, text, *args)

/** German / English pair (only German is used; kept for code copied from the other Android ports). */
fun tr(de: String, @Suppress("UNUSED_PARAMETER") en: String, vararg args: Any?): String = L(de, *args)

/** Swiss formats: dd.MM.yyyy, HH:mm (Fmt.swift). */
object Fmt {
    val zone: ZoneId get() = ZoneId.systemDefault()
    private fun f(p: String) = DateTimeFormatter.ofPattern(p, Lang.locale)
    private val dateF = f("dd.MM.yyyy")
    private val timeF = f("HH:mm")
    private val dateTimeF = f("dd.MM.yyyy HH:mm")
    private val dayMonthF = f("dd.MM.")
    private val weekdayShortF = f("EEEEEE")
    private val weekdayLongF = f("EEEE")
    private val fileF = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    fun zdt(epochMs: Long): ZonedDateTime = Instant.ofEpochMilli(epochMs).atZone(zone)
    fun date(epochMs: Long): String = dateF.format(zdt(epochMs))
    fun date(d: LocalDate): String = dateF.format(d)
    fun time(epochMs: Long): String = timeF.format(zdt(epochMs))
    fun time(t: LocalTime): String = timeF.format(t)
    fun dateTime(epochMs: Long): String = dateTimeF.format(zdt(epochMs))
    fun dateTime(d: LocalDateTime): String = dateTimeF.format(d)
    fun dayMonth(epochMs: Long): String = dayMonthF.format(zdt(epochMs))
    fun dayMonth(d: LocalDate): String = dayMonthF.format(d)
    /** "Mo", "Di" … (two letters, like iOS EEEEEE). */
    fun weekdayShort(d: LocalDate): String = weekdayShortF.format(d).take(2).replaceFirstChar { it.uppercase() }
    fun weekdayLong(d: LocalDate): String = weekdayLongF.format(d)
    fun fileDate(d: LocalDate = LocalDate.now()): String = fileF.format(d)

    /** "06:30" for minutes since midnight. */
    fun clock(minutes: Int): String = "%02d:%02d".format(((minutes / 60) % 24 + 24) % 24, ((minutes % 60) + 60) % 60)
}

/** Number formatting de-CH: up to [digits] fraction digits, apostrophe as thousands separator (like iOS). */
fun Double.fmt(digits: Int = 0): String {
    val sym = DecimalFormatSymbols(Lang.locale)
    val pattern = if (digits <= 0) "#,##0" else "#,##0." + "#".repeat(digits)
    return DecimalFormat(pattern, sym).format(if (abs(this) < 1e-9) 0.0 else this)
}

fun Int.fmt(): String = this.toDouble().fmt(0)

/** Day helpers. */
object Days {
    fun today(): LocalDate = LocalDate.now()
    fun of(epochMs: Long): LocalDate = Fmt.zdt(epochMs).toLocalDate()
    fun startMs(d: LocalDate): Long = d.atStartOfDay(Fmt.zone).toInstant().toEpochMilli()
    fun endMs(d: LocalDate): Long = startMs(d.plusDays(1))
    fun isSameDay(a: Long, b: Long): Boolean = of(a) == of(b)
    /** Monday of the week containing [d] (Swiss week, Monday first). */
    fun weekStart(d: LocalDate): LocalDate = d.minusDays((d.dayOfWeek.value - 1).toLong())
    fun now(): Long = System.currentTimeMillis()
    /** epoch ms for [d] at hh:mm. */
    fun at(d: LocalDate, hour: Int, minute: Int): Long = d.atTime(hour, minute).atZone(Fmt.zone).toInstant().toEpochMilli()
}
