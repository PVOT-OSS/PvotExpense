// SPDX-FileCopyrightText: 2026 Saalim Quadri <danascape@gmail.com>
// SPDX-License-Identifier: Apache-2.0

package org.prauga.expense.core.data

import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale
import org.prauga.expense.core.model.Account
import org.prauga.expense.core.model.Category
import org.prauga.expense.core.model.Money
import org.prauga.expense.core.model.Transaction
import org.prauga.expense.core.model.TxType

data class ImportRow(
    val date: LocalDate,
    val amount: BigDecimal,
    val currency: String?,
    val payee: String,
    val category: String?,
    val account: String?,
    val note: String,
    val type: TxType?,
)

object Csv {
    private val HEADER =
        listOf(
            "date",
            "type",
            "amount",
            "currency",
            "account",
            "to_account",
            "category",
            "payee",
            "note",
            "status",
        )

    fun export(
        transactions: List<Transaction>,
        accounts: List<Account>,
        categories: List<Category>,
        zone: ZoneId,
    ): String {
        val acc = accounts.associate { it.id to it.name }
        val cat = categories.associate { it.id to it.name }
        val rows =
            transactions
                .filter { !it.deleted }
                .sortedBy { it.occurredAt }
                .map { t ->
                    listOf(
                        Instant.ofEpochMilli(t.occurredAt)
                            .atZone(zone)
                            .toLocalDateTime()
                            .toString(),
                        t.type.name.lowercase(Locale.ROOT),
                        Money(t.amountMinor, t.currency).decimal.toPlainString(),
                        t.currency,
                        acc[t.accountId].orEmpty(),
                        t.toAccountId?.let { acc[it] }.orEmpty(),
                        t.categoryId?.let { cat[it] }.orEmpty(),
                        t.payee,
                        t.note,
                        t.status.name.lowercase(Locale.ROOT),
                    )
                }
        return (listOf(HEADER) + rows).joinToString("\n") { row ->
            row.joinToString(",", transform = ::quote)
        } + "\n"
    }

    private fun quote(v: String): String =
        if (v.any { it == ',' || it == '"' || it == '\n' }) "\"" + v.replace("\"", "\"\"") + "\""
        else v

    fun parseLines(text: String): List<List<String>> {
        val header = text.lineSequence().firstOrNull().orEmpty()
        val delimiter = if (header.count { it == ';' } > header.count { it == ',' }) ';' else ','
        return CsvReader(text, delimiter).read()
    }

    private val DATE_FORMATS =
        listOf(
                "yyyy-MM-dd",
                "dd/MM/yyyy",
                "dd-MM-yyyy",
                "dd.MM.yyyy",
                "dd/MM/yy",
                "d MMM yyyy",
                "dd MMM yyyy",
                "MM/dd/yyyy",
            )
            .map { DateTimeFormatter.ofPattern(it, Locale.ENGLISH) }

    private fun date(text: String): LocalDate? {
        val t = text.trim()
        return listOf(t, t.substringBefore('T'), t.substringBefore(' ')).firstNotNullOfOrNull { c ->
            DATE_FORMATS.firstNotNullOfOrNull { f ->
                try {
                    LocalDate.parse(c, f)
                } catch (_: DateTimeParseException) {
                    null
                }
            }
        }
    }

    private fun column(header: List<String>, vararg names: String): Int = header.indexOfFirst { h ->
        names.any { h.trim().lowercase(Locale.ROOT).replace(' ', '_') == it }
    }

    /**
     * Reads a CSV with a header row. Recognises our own export and the usual columns of other apps
     * and bank statements: date, amount (signed) or debit/credit, payee/description, category,
     * account, note.
     */
    fun parse(text: String): List<ImportRow> {
        val lines = parseLines(text.removePrefix("\uFEFF"))
        val columns = lines.firstOrNull()?.let(::Columns)
        if (lines.size < 2 || columns == null || !columns.readable) return emptyList()
        return lines.drop(1).mapNotNull { row(it, columns) }
    }

    private fun row(cells: List<String>, columns: Columns): ImportRow? {
        fun at(i: Int) = if (i in cells.indices) cells[i].trim() else ""
        fun number(s: String) = s.replace(Regex("""[^0-9.\-]"""), "").toBigDecimalOrNull()
        val date = date(at(columns.date))
        val amount =
            if (columns.amount >= 0) number(at(columns.amount))
            else {
                val debit = number(at(columns.debit))?.takeIf { it.signum() != 0 }
                val credit = number(at(columns.credit))?.takeIf { it.signum() != 0 }
                debit?.abs()?.negate() ?: credit
            }
        if (date == null || amount == null || amount.signum() == 0) return null
        val type =
            at(columns.type).lowercase(Locale.ROOT).let { t ->
                TxType.entries.firstOrNull { it.name.lowercase(Locale.ROOT) == t }
            }
        return ImportRow(
            date,
            amount,
            at(columns.currency).ifEmpty { null },
            at(columns.payee),
            at(columns.category).ifEmpty { null },
            at(columns.account).ifEmpty { null },
            at(columns.note),
            type,
        )
    }

    /** Where each field is in a header row: our own export, other apps and bank statements. */
    private class Columns(h: List<String>) {
        val date = column(h, "date", "transaction_date", "txn_date", "value_date", "time")
        val amount = column(h, "amount", "value", "sum")
        val debit =
            column(
                h,
                "debit",
                "withdrawal",
                "withdrawal_amt.",
                "withdrawal_amount",
                "expense",
                "out",
            )
        val credit =
            column(h, "credit", "deposit", "deposit_amt.", "deposit_amount", "income", "in")
        val payee =
            column(
                h,
                "payee",
                "description",
                "narration",
                "merchant",
                "name",
                "title",
                "details",
                "particulars",
            )
        val category = column(h, "category")
        val account = column(h, "account", "wallet")
        val note = column(h, "note", "notes", "memo", "comment")
        val currency = column(h, "currency")
        val type = column(h, "type")

        val readable: Boolean
            get() = date >= 0 && maxOf(amount, debit, credit) >= 0
    }

    private class CsvReader(private val text: String, private val delimiter: Char) {
        private val rows = mutableListOf<List<String>>()
        private var row = mutableListOf<String>()
        private val cell = StringBuilder()
        private var quoted = false

        fun read(): List<List<String>> {
            var i = 0
            while (i < text.length) i += step(text[i], text.getOrNull(i + 1))
            endRow()
            return rows
        }

        /** Takes [c], and [next] when they belong together; returns how many it used. */
        private fun step(c: Char, next: Char?): Int =
            if (quoted) quotedStep(c, next) else plainStep(c, next)

        private fun quotedStep(c: Char, next: Char?): Int =
            when {
                c == '"' && next == '"' -> 2.also { cell.append('"') }
                c == '"' -> 1.also { quoted = false }
                else -> 1.also { cell.append(c) }
            }

        private fun plainStep(c: Char, next: Char?): Int =
            when {
                c == '"' -> 1.also { quoted = true }
                c == delimiter -> 1.also { endCell() }
                c == '\r' && next == '\n' -> 2.also { endRow() }
                c == '\n' || c == '\r' -> 1.also { endRow() }
                else -> 1.also { cell.append(c) }
            }

        private fun endCell() {
            row += cell.toString()
            cell.clear()
        }

        private fun endRow() {
            endCell()
            if (row.any { it.isNotBlank() }) rows += row
            row = mutableListOf()
        }
    }
}
