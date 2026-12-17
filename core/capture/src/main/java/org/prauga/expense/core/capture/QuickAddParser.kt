// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.core.capture

import java.math.BigDecimal
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import org.prauga.expense.core.model.Money
import org.prauga.expense.core.model.TxType

data class QuickEntry(
    val amountMinor: Long?,
    val currency: String,
    val type: TxType,
    val payee: String,
    val categoryHint: String?,
    val accountHint: String?,
    val toAccountHint: String?,
    val date: LocalDate,
)

private const val SIGN = 1
private const val PREFIX = 2
private const val DIGITS = 3
private const val UNIT = 4
private const val SUFFIX = 5
private const val ABBREVIATION = 3
private const val MAX_DAY_OF_MONTH = 31
private const val MONTHS_IN_YEAR = 12
private const val CENTURY = 100
private const val CURRENT_CENTURY = 2000
private const val THOUSAND = 1_000L
private const val LAKH = 100_000L
private const val CRORE = 10_000_000L

/**
 * Reads one line like "250 lunch with ravi #food @hdfc yesterday", "+50k salary", "$12.50 coffee"
 * or "2000 @hdfc > @cash" (a transfer).
 */
object QuickAddParser {
    private val AMOUNT =
        Regex(
            """^([+\-])?$CURRENCY?([0-9][0-9,]*(?:\.[0-9]+)?)(k|l|lakh|cr)?$CURRENCY?$""",
            RegexOption.IGNORE_CASE,
        )
    private val CODE =
        Regex("""^(inr|usd|eur|gbp|aed|sgd|jpy|rs|₹|\$|€|£)$""", RegexOption.IGNORE_CASE)
    private val INCOME_WORDS =
        setOf(
            "salary",
            "received",
            "refund",
            "income",
            "got",
            "bonus",
            "interest",
            "dividend",
            "cashback",
        )
    private val MONTHS =
        Month.entries.associateBy { it.name.take(ABBREVIATION).lowercase(Locale.ROOT) }
    private val DAYS =
        DayOfWeek.entries.associateBy { it.name.take(ABBREVIATION).lowercase(Locale.ROOT) }
    private val SLASH_DATE = Regex("""^(\d{1,2})[/\-.](\d{1,2})(?:[/\-.](\d{2,4}))?$""")
    private val MULTIPLIERS =
        mapOf(
            "k" to BigDecimal.valueOf(THOUSAND),
            "l" to BigDecimal.valueOf(LAKH),
            "lakh" to BigDecimal.valueOf(LAKH),
            "cr" to BigDecimal.valueOf(CRORE),
        )

    fun parse(text: String, today: LocalDate, defaultCurrency: String): QuickEntry {
        val words = text.trim().split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val line = Line(today, defaultCurrency)
        var i = 0
        while (i < words.size) i += line.read(words[i], words.getOrNull(i + 1))
        return line.entry()
    }

    private class Line(private val today: LocalDate, private val defaultCurrency: String) {
        private var amount: BigDecimal? = null
        private var currency: String? = null
        private var sign: String? = null
        private var category: String? = null
        private val accounts = mutableListOf<String>()
        private var transfer = false
        private var date = today
        private val rest = mutableListOf<String>()

        /** Reads [word], and [next] when it belongs to it; returns how many words it used. */
        fun read(word: String, next: String?): Int {
            val lower = word.lowercase(Locale.ROOT)
            val amountMatch = AMOUNT.matchEntire(word)
            return when {
                amount == null && amountMatch != null -> readAmount(amountMatch, next)
                amount == null && CODE.matches(word) && next != null && AMOUNT.matches(next) -> {
                    currency = currencyCode(word, defaultCurrency)
                    1
                }
                word.startsWith("#") && word.length > 1 -> {
                    category = word.drop(1)
                    1
                }
                word.startsWith("@") && word.length > 1 -> {
                    accounts += word.drop(1)
                    1
                }
                word == ">" || lower == "to" && next?.startsWith("@") == true -> {
                    transfer = true
                    1
                }
                else -> readDate(word, lower, next)
            }
        }

        private fun readAmount(match: MatchResult, next: String?): Int {
            val groups = match.groupValues
            sign = groups[SIGN].ifEmpty { null }
            currency =
                groups[PREFIX]
                    .ifEmpty { groups[SUFFIX] }
                    .ifEmpty { null }
                    ?.let { currencyCode(it, defaultCurrency) }
            val base = groups[DIGITS].replace(",", "").toBigDecimal()
            amount = MULTIPLIERS[groups[UNIT].lowercase(Locale.ROOT)]?.let(base::times) ?: base
            if (currency != null || next == null || !CODE.matches(next)) return 1
            currency = currencyCode(next, defaultCurrency)
            return 2
        }

        private fun readDate(word: String, lower: String, next: String?): Int {
            val day = lower.toIntOrNull()?.takeIf { it in 1..MAX_DAY_OF_MONTH }
            val month = next?.lowercase(Locale.ROOT)?.take(ABBREVIATION)?.let(MONTHS::get)
            when {
                lower == "today" -> date = today
                lower == "yesterday" -> date = today.minusDays(1)
                isWeekday(lower) ->
                    date =
                        today.with(
                            TemporalAdjusters.previousOrSame(
                                DAYS.getValue(lower.take(ABBREVIATION))
                            )
                        )
                SLASH_DATE.matches(word) ->
                    date = slashDate(word, today) ?: date.also { rest += word }
                day != null && month != null -> {
                    date = pastDate(month, day, today)
                    return 2
                }
                else -> rest += word
            }
            return 1
        }

        private fun isWeekday(lower: String): Boolean =
            DAYS.containsKey(lower.take(ABBREVIATION)) &&
                (lower.length == ABBREVIATION ||
                    DayOfWeek.entries.any { it.name.lowercase(Locale.ROOT) == lower })

        fun entry(): QuickEntry {
            val cur = currency ?: defaultCurrency
            val type =
                when {
                    transfer && accounts.size >= 2 -> TxType.TRANSFER
                    sign == "+" -> TxType.INCOME
                    rest.any { it.lowercase(Locale.ROOT) in INCOME_WORDS } -> TxType.INCOME
                    else -> TxType.EXPENSE
                }
            return QuickEntry(
                amountMinor = amount?.let { Money.of(it, cur).minor },
                currency = cur,
                type = type,
                payee = rest.joinToString(" ").replaceFirstChar { it.titlecase(Locale.ROOT) },
                categoryHint = category,
                accountHint = accounts.firstOrNull(),
                toAccountHint = if (type == TxType.TRANSFER) accounts[1] else null,
                date = date,
            )
        }
    }

    private fun slashDate(w: String, today: LocalDate): LocalDate? {
        val (d, m, y) = SLASH_DATE.matchEntire(w)?.destructured ?: return null
        val month = m.toInt().takeIf { it in 1..MONTHS_IN_YEAR }
        val year = y.toIntOrNull()?.let { if (it < CENTURY) CURRENT_CENTURY + it else it }
        return month?.let {
            try {
                if (year == null) pastDate(Month.of(it), d.toInt(), today)
                else LocalDate.of(year, it, d.toInt())
            } catch (_: DateTimeException) {
                null
            }
        }
    }

    private fun pastDate(month: Month, day: Int, today: LocalDate): LocalDate {
        val d = LocalDate.of(today.year, month, day.coerceAtMost(month.length(today.isLeapYear)))
        return if (d.isAfter(today)) d.minusYears(1) else d
    }
}
