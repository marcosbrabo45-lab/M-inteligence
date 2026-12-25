package com.mocriative.intelligence.core

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** Leitura local de datas, horários e valores em português. Não usa IA. */
object Portuguese {
    data class Moment(val at: LocalDateTime?, val repeat: Repeat, val rest: String)
    data class Money(val cents: Long, val rest: String)

    /** Minúsculas sem acentos, com o mesmo comprimento do original, para recortar por posição. */
    fun fold(text: String): String = buildString(text.length) {
        for (char in text) {
            val plain = Normalizer.normalize(char.toString(), Normalizer.Form.NFD).first()
            append(plain.lowercaseChar())
        }
    }

    private const val DAYS = "segunda|terca|quarta|quinta|sexta|sabado|domingo"
    private const val PERIOD = "(?: d[ae] (manha|tarde|noite|madrugada))?"
    private val daily = Regex("\\b(?:todo dia|todos os dias|diariamente)\\b")
    private val weekdays = Regex("\\b(?:(?:em |nos )?dias uteis|de segunda a sexta(?:-feira)?)\\b")
    private val weekly = Regex("\\b(?:toda|todo|todas as|todos os) ($DAYS)s?(?:-feiras?)?\\b")
    private val monthly = Regex("\\b(?:todo mes|mensalmente)\\b")
    private val relative = Regex("\\b(?:em|daqui a) (\\d{1,3}|um|uma|meia) (minuto|hora|dia|semana)s?\\b")
    private val fixedDay = Regex("\\b(depois de amanha|amanha|hoje)\\b")
    private val weekday = Regex("\\b(?:n[ao] |proxim[ao] )?($DAYS)(?:-feira)?\\b")
    private val fullDate = Regex("\\b(?:em |no dia |dia )?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}))?\\b")
    private val monthDay = Regex("\\b(?:no )?dia (\\d{1,2})\\b(?!/)")
    private val clock = Regex("\\b(?:as |a )?(\\d{1,2})(?::(\\d{2})|h(\\d{2})?| horas?)( e meia)?$PERIOD(?![\\w])")
    private val bareHour = Regex("\\bas (\\d{1,2})( e meia)?$PERIOD\\b(?![/:,.]\\d)")
    private val afterHour = Regex("^\\s*(?:$|[,.;]|(?:de|do|da|em|no|na|para|com|todo|toda|todos|todas|amanha|hoje)\\b)")
    private val noon = Regex("\\b(?:ao |a )?(meio|meia)[- ](dia|noite)\\b")
    private val money = Regex(
        "(r\\$ ?)?\\b(\\d{1,3}(?:\\.\\d{3})+|\\d{1,9})(?:[,.](\\d{1,2})(?!\\d))?\\b( mil\\b)?( (?:reais|real)\\b)?",
    )
    private val spaces = Regex("\\s+")
    private val dangling = Regex("(?:\\s+(?:as|a|em|no|na|de|para|dia))+$")

    /** Prefere o número marcado com R$, reais ou centavos: em "2 pizzas 50 reais", o valor é 50. */
    fun money(text: String): Money? {
        val found = money.findAll(fold(text)).toList()
        val match = found.firstOrNull { it.groupValues[1].isNotEmpty() || it.groupValues[5].isNotEmpty() }
            ?: found.firstOrNull { it.groupValues[3].isNotEmpty() } ?: found.firstOrNull() ?: return null
        val whole = match.groupValues[2].replace(".", "").toLong()
        val decimals = match.groupValues[3].padEnd(2, '0').toLong()
        val factor = if (match.groupValues[4].isEmpty()) 1L else 1_000L
        val cents = (whole * 100 + decimals) * factor
        if (cents !in 1..Record.MAX_CENTS) return null
        return Money(cents, tidy(text.removeRange(match.range)))
    }

    fun moment(text: String, now: LocalDateTime): Moment {
        val cutter = Cutter(text)
        var repeat = Repeat.NONE
        var day: LocalDate? = null
        val today = now.toLocalDate()

        cutter.take(relative)?.let { match ->
            val amount = match.groupValues[1]
            val count = amount.toLongOrNull() ?: 1L
            val at = when (match.groupValues[2]) {
                "minuto" -> now.plusMinutes(count)
                "hora" -> if (amount == "meia") now.plusMinutes(30) else now.plusHours(count)
                "dia" -> now.plusDays(count)
                else -> now.plusWeeks(count)
            }
            if (match.groupValues[2] in setOf("minuto", "hora")) return Moment(at, Repeat.NONE, cutter.rest())
            day = at.toLocalDate()
        }

        if (cutter.take(weekdays) != null) {
            repeat = Repeat.WEEKDAYS
        } else if (cutter.take(daily) != null) {
            repeat = Repeat.DAILY
        } else {
            cutter.take(weekly)?.let {
                repeat = Repeat.WEEKLY
                day = nextDay(today, it.groupValues[1], includeToday = true)
            }
        }
        if (cutter.take(monthly) != null) repeat = Repeat.MONTHLY

        val time = time(cutter)
        cutter.take(fixedDay)?.let {
            day = when (it.groupValues[1]) {
                "hoje" -> today
                "amanha" -> today.plusDays(1)
                else -> today.plusDays(2)
            }
        }
        if (day == null) {
            val date = cutter.take(fullDate) { date(it, today) != null }
            if (date != null) day = date(date, today)
        }
        if (day == null) {
            cutter.take(monthDay) { it.groupValues[1].toInt() in 1..31 }?.let {
                day = nextMonthDay(today, it.groupValues[1].toInt())
            }
        }
        if (day == null) cutter.take(weekday)?.let { day = nextDay(today, it.groupValues[1], includeToday = false) }

        val chosenDay = day
        if (chosenDay == null && time == null && repeat == Repeat.NONE) return Moment(null, repeat, cutter.rest())
        var at = LocalDateTime.of(chosenDay ?: today, time ?: DEFAULT_TIME)
        if (repeat != Repeat.NONE) {
            at = Schedule.firstFrom(at, repeat, now)
        } else if (chosenDay == null && !at.isAfter(now)) {
            at = at.plusDays(1)
        }
        return Moment(at, repeat, cutter.rest())
    }

    private fun time(cutter: Cutter): LocalTime? {
        cutter.take(noon)?.let { return if (it.groupValues[2] == "dia") LocalTime.NOON else LocalTime.MIDNIGHT }
        cutter.take(clock) { hour(it.groupValues[1], it.groupValues[5]) != null }?.let {
            val minute = (it.groupValues[2] + it.groupValues[3]).toIntOrNull() ?: if (it.groupValues[4].isEmpty()) 0 else 30
            return LocalTime.of(hour(it.groupValues[1], it.groupValues[5])!!, minute.coerceAtMost(59))
        }
        cutter.take(bareHour) { hour(it.groupValues[1], it.groupValues[3]) != null && cutter.isTime(it) }?.let {
            return LocalTime.of(hour(it.groupValues[1], it.groupValues[3])!!, if (it.groupValues[2].isEmpty()) 0 else 30)
        }
        return null
    }

    private fun hour(text: String, period: String): Int? {
        val hour = text.toInt()
        return when {
            hour > 23 -> null
            hour in 1..11 && period in setOf("tarde", "noite") -> hour + 12
            else -> hour
        }
    }

    private fun date(match: MatchResult, today: LocalDate): LocalDate? {
        val (dayText, monthText, yearText) = match.destructured
        val month = monthText.toInt()
        val day = dayText.toInt()
        if (month !in 1..12) return null
        val year = yearText.toIntOrNull() ?: today.year
        if (day !in 1..YearMonth.of(year, month).lengthOfMonth()) return null
        val date = LocalDate.of(year, month, day)
        return if (yearText.isEmpty() && date.isBefore(today)) date.plusYears(1) else date
    }

    private fun nextMonthDay(today: LocalDate, day: Int): LocalDate {
        var month = YearMonth.from(today)
        while (day > month.lengthOfMonth() || month.atDay(day).isBefore(today)) month = month.plusMonths(1)
        return month.atDay(day)
    }

    private fun nextDay(today: LocalDate, name: String, includeToday: Boolean): LocalDate {
        val target = DayOfWeek.of(DAYS.split('|').indexOf(name) + 1)
        return today.with(if (includeToday) TemporalAdjusters.nextOrSame(target) else TemporalAdjusters.next(target))
    }

    fun tidy(text: String): String {
        val clean = text.replace(spaces, " ").trim(' ', ',', '.', ';', ':', '-', '!')
        val tail = dangling.find(fold(clean)) ?: return clean
        return clean.substring(0, tail.range.first).trim()
    }

    /** Remove do texto original cada trecho reconhecido. */
    private class Cutter(private var text: String) {
        fun take(regex: Regex, accept: (MatchResult) -> Boolean = { true }): MatchResult? {
            val match = regex.findAll(fold(text)).firstOrNull(accept) ?: return null
            text = text.replaceRange(match.range, " ")
            return match
        }

        /** "às 9" é horário; "as 3 peças" não. Sem o acento, só vale no fim ou antes de preposição. */
        fun isTime(match: MatchResult): Boolean {
            if (text[match.range.first].lowercaseChar() == 'à') return true
            return afterHour.containsMatchIn(fold(text.substring(match.range.last + 1)))
        }

        fun rest() = tidy(text)
    }

    private val DEFAULT_TIME: LocalTime = LocalTime.of(9, 0)
}

object Schedule {
    /** Primeira ocorrência válida em [start] ou depois, sempre no futuro. */
    fun firstFrom(start: LocalDateTime, repeat: Repeat, now: LocalDateTime): LocalDateTime {
        var at = start
        if (repeat == Repeat.WEEKDAYS) at = skipWeekend(at)
        return if (at.isAfter(now)) at else next(at, repeat, now)
    }

    /** Próxima ocorrência estritamente depois de [now]; execuções perdidas são puladas. */
    fun next(from: LocalDateTime, repeat: Repeat, now: LocalDateTime): LocalDateTime {
        if (repeat == Repeat.NONE) return from
        var at = from
        if (repeat != Repeat.MONTHLY && at.isBefore(now.minusDays(7))) {
            // Aproxima em semanas inteiras para não percorrer anos dia a dia.
            at = at.plusWeeks(java.time.temporal.ChronoUnit.WEEKS.between(at, now))
        }
        var months = 0L
        do {
            at = when (repeat) {
                Repeat.WEEKLY -> at.plusWeeks(1)
                Repeat.MONTHLY -> from.plusMonths(++months)
                Repeat.WEEKDAYS -> skipWeekend(at.plusDays(1))
                else -> at.plusDays(1)
            }
        } while (!at.isAfter(now))
        return at
    }

    private fun skipWeekend(at: LocalDateTime): LocalDateTime = when (at.dayOfWeek) {
        DayOfWeek.SATURDAY -> at.plusDays(2)
        DayOfWeek.SUNDAY -> at.plusDays(1)
        else -> at
    }
}
