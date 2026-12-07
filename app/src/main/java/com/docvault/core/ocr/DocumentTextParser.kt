package com.docvault.core.ocr

import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

/**
 * What the form can suggest from a file's text (section 12, D98). Every value is only a
 * suggestion: the user taps it to fill the field.
 */
data class TextSuggestions(
    val expiryDate: LocalDate? = null,
    val issueDate: LocalDate? = null,
    val referenceNumber: String? = null,
    /** Plain decimal text the amount field accepts ("1234.50"). */
    val amount: String? = null,
    /** ISO 4217 code when the text named it (₹ / Rs → INR); null keeps the form's currency. */
    val currency: String? = null,
    val provider: String? = null,
    /** A seeded category id (D12) when the words point clearly at one. */
    val categoryId: Long? = null,
) {
    val isEmpty: Boolean
        get() = expiryDate == null && issueDate == null && referenceNumber == null &&
            amount == null && provider == null && categoryId == null
}

/**
 * Finds likely field values in recognized text with plain rules, tuned for Indian documents
 * (day-first dates, ₹ / Rs amounts with lakh grouping, PAN / vehicle / policy numbers).
 * Labelled values ("Due date: …", "Policy No. …") win over unlabelled ones. No Android calls,
 * so it is cheap and could be unit-tested later.
 */
object DocumentTextParser {

    fun parse(text: String, today: LocalDate = LocalDate.now()): TextSuggestions {
        if (text.isBlank()) return TextSuggestions()
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val dates = findDates(lines)
        val (issue, expiry) = pickDates(dates, today)
        val money = pickAmount(lines)
        return TextSuggestions(
            expiryDate = expiry,
            issueDate = issue,
            referenceNumber = pickReference(lines),
            amount = money?.first,
            currency = money?.second,
            provider = pickProvider(text),
            categoryId = pickCategory(text),
        )
    }

    // ---- Dates ----

    /** What a date is, by its label. A from–to range is weaker than a label ("Due date: …" beats a billing period). */
    private enum class DateRole { ISSUE, EXPIRY, RANGE_START, RANGE_END, IGNORE, NONE }

    private data class FoundDate(val date: LocalDate, val role: DateRole, val line: Int, val column: Int)

    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "may" to 5, "jun" to 6,
        "jul" to 7, "aug" to 8, "sep" to 9, "oct" to 10, "nov" to 11, "dec" to 12,
    )
    private const val MONTH_WORD = "(jan|feb|mar|apr|may|jun|jul|aug|sept|sep|oct|nov|dec)[a-z]*\\.?"

    private val NUMERIC_DATE = Regex("(?<![\\d/.-])(\\d{1,2})\\s?[./-]\\s?(\\d{1,2})\\s?[./-]\\s?(\\d{4}|\\d{2})(?![\\d/.-]*\\d)")
    private val ISO_DATE = Regex("(?<!\\d)(\\d{4})[./-](\\d{1,2})[./-](\\d{1,2})(?!\\d)")
    private val DAY_MONTH_YEAR = Regex("(?<!\\d)(\\d{1,2})(?:st|nd|rd|th)?[\\s.,-]*$MONTH_WORD[\\s.,'-]*(\\d{4}|\\d{2})(?!\\d)", RegexOption.IGNORE_CASE)
    private val MONTH_DAY_YEAR = Regex("(?<![a-z])$MONTH_WORD\\s+(\\d{1,2})(?:st|nd|rd|th)?,?\\s+(\\d{4})(?!\\d)", RegexOption.IGNORE_CASE)

    private val EXPIRY_WORDS = listOf(
        "expiry", "expires", "expiring", "exp date", "exp.", "valid till", "valid upto", "valid up to", "valid until",
        "valid thru", "valid through", "validity", "due date", "due on", "due by", "pay by", "payment due",
        "last date", "renewal", "date of expiry", "end date", "policy end", "warranty till", "warranty upto",
        "warranty up to", "warranty ends", "next due", "to be renewed",
    )
    private val ISSUE_WORDS = listOf(
        "date of issue", "issue date", "issued on", "issued", "bill date", "invoice date", "date of purchase",
        "purchase date", "start date", "policy start", "commencement", "effective", "dated", "registration date",
        "date of registration", "visit date", "admission", "billing date", "statement date", "date",
    )
    private val IGNORE_WORDS = listOf("birth", "dob", "d.o.b", "born")

    private fun findDates(lines: List<String>): List<FoundDate> {
        val found = mutableListOf<FoundDate>()
        lines.forEachIndexed { index, line ->
            val onLine = mutableListOf<Pair<Int, LocalDate>>()
            NUMERIC_DATE.findAll(line).forEach { m ->
                numericDate(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3])?.let { onLine += m.range.first to it }
            }
            ISO_DATE.findAll(line).forEach { m ->
                dateOrNull(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { onLine += m.range.first to it }
            }
            DAY_MONTH_YEAR.findAll(line).forEach { m ->
                val month = monthOf(m.groupValues[2]) ?: return@forEach
                dateOrNull(year(m.groupValues[3]), month, m.groupValues[1].toInt())?.let { onLine += m.range.first to it }
            }
            MONTH_DAY_YEAR.findAll(line).forEach { m ->
                val month = monthOf(m.groupValues[1]) ?: return@forEach
                dateOrNull(m.groupValues[3].toInt(), month, m.groupValues[2].toInt())?.let { onLine += m.range.first to it }
            }
            onLine.sortedBy { it.first }.distinctBy { it.first }.forEachIndexed { order, (column, date) ->
                found += FoundDate(date, roleFor(lines, index, column, order, onLine.size), index, column)
            }
        }
        return found
    }

    /**
     * The label before the date on its line decides its role; a date alone on its line takes the
     * label of the line above. "From X to Y" on one line: the first is the issue date, the second expiry.
     */
    private fun roleFor(lines: List<String>, index: Int, column: Int, order: Int, countOnLine: Int): DateRole {
        val line = lines[index].lowercase(Locale.ROOT)
        val before = line.substring(0, column)
        val label = before.takeLast(LABEL_WINDOW).ifBlank { lines.getOrNull(index - 1)?.lowercase(Locale.ROOT)?.takeLast(LABEL_WINDOW).orEmpty() }
        if (IGNORE_WORDS.any { it in label }) return DateRole.IGNORE
        if (countOnLine >= 2 && (" to " in line || " till " in line || " - " in line)) {
            if (order == 0 && ("from" in line || "period" in line || "valid" in line || "cover" in line)) return DateRole.RANGE_START
            if (order == 1) return DateRole.RANGE_END
        }
        return when {
            EXPIRY_WORDS.any { it in label } -> DateRole.EXPIRY
            ISSUE_WORDS.any { it in label } -> DateRole.ISSUE
            else -> DateRole.NONE
        }
    }

    private fun pickDates(dates: List<FoundDate>, today: LocalDate): Pair<LocalDate?, LocalDate?> {
        val usable = dates.filter { it.role != DateRole.IGNORE && it.date.year in MIN_YEAR..today.year + MAX_YEARS_AHEAD }
        val issue = (usable.firstOrNull { it.role == DateRole.ISSUE } ?: usable.firstOrNull { it.role == DateRole.RANGE_START })?.date
        val expiry = (usable.firstOrNull { it.role == DateRole.EXPIRY } ?: usable.firstOrNull { it.role == DateRole.RANGE_END })?.date
            // No label: the latest date still ahead is the likeliest renewal / end date.
            ?: usable.filter { it.role == DateRole.NONE && it.date.isAfter(today) }.maxByOrNull { it.date }?.date
        return issue to expiry?.takeIf { issue == null || it.isAfter(issue) }
    }

    private fun numericDate(first: Int, second: Int, yearText: String): LocalDate? {
        val year = year(yearText)
        // Day first (India); month first only when the first number can't be a month... or a day.
        return dateOrNull(year, second, first) ?: dateOrNull(year, first, second)
    }

    private fun year(text: String): Int = if (text.length == 2) 2000 + text.toInt() else text.toInt()

    private fun monthOf(word: String): Int? = MONTHS[word.lowercase(Locale.ROOT).take(3)]

    private fun dateOrNull(year: Int, month: Int, day: Int): LocalDate? = try {
        if (year < MIN_YEAR) null else LocalDate.of(year, month, day)
    } catch (_: DateTimeException) {
        null
    }

    // ---- Amount ----

    /** Labels of the amount, most telling first. */
    private val AMOUNT_LABELS = listOf(
        "total amount payable", "amount payable", "net payable", "total payable", "amount due", "total due",
        "payable amount", "grand total", "total premium", "premium amount", "net premium", "bill amount",
        "invoice total", "total amount", "net amount", "premium", "invoice value", "total", "amount", "price", "mrp", "fee",
    )
    private val MONEY = Regex(
        "(?:(?<![a-z])(₹|rs\\.?|inr|usd|eur|gbp|\\$|€|£))?\\s*(\\d{1,3}(?:,\\d{2,3})+(?:\\.\\d{1,2})?|\\d{1,9}(?:\\.\\d{1,2})?)" +
            "(?:\\s*(/-|₹|(?:inr|rs)(?![a-z])))?(?![\\d,./-]*\\d|\\s*%)",
        RegexOption.IGNORE_CASE,
    )

    private data class Money(val value: BigDecimal, val currency: String?, val marked: Boolean)

    private fun moneyIn(text: String): List<Money> = MONEY.findAll(text).mapNotNull { m ->
        val before = m.groupValues[1]
        val after = m.groupValues[3]
        val digits = m.groupValues[2]
        // Part of a date or a longer code (e.g. "12/03/2026", "HX-1234") isn't money.
        val start = m.groups[2]?.range?.first ?: return@mapNotNull null
        if (before.isEmpty() && start > 0 && (text[start - 1].isLetterOrDigit() || text[start - 1] in "/-.:")) return@mapNotNull null
        val value = digits.replace(",", "").toBigDecimalOrNull() ?: return@mapNotNull null
        if (value.signum() <= 0) return@mapNotNull null
        Money(value, currencyOf(before.ifEmpty { after }), marked = before.isNotEmpty() || after.isNotEmpty())
    }.toList()

    private fun pickAmount(lines: List<String>): Pair<String, String?>? {
        for (label in AMOUNT_LABELS) {
            lines.forEachIndexed { index, line ->
                val lower = line.lowercase(Locale.ROOT)
                val at = lower.indexOf(label)
                if (at < 0) return@forEachIndexed
                // "Total" inside "Subtotal" or "Total items" is not the total.
                if (at > 0 && lower[at - 1].isLetter()) return@forEachIndexed
                val after = line.substring(at + label.length)
                val money = moneyIn(after).firstOrNull { !looksLikeYear(it) && (it.marked || it.value.scale() > 0 || it.value >= BigDecimal.TEN) }
                    ?: lines.getOrNull(index + 1)?.let { next -> moneyIn(next).firstOrNull { it.marked } }
                if (money != null) return money.value.toPlainString() to money.currency
            }
        }
        // No label: the largest amount written with a currency sign.
        return lines.flatMap(::moneyIn).filter { it.marked && it.currency != null }.maxByOrNull { it.value }
            ?.let { it.value.toPlainString() to it.currency }
    }

    private fun looksLikeYear(money: Money): Boolean =
        !money.marked && money.value.scale() == 0 && money.value.toInt() in 1950..2100

    private fun currencyOf(marker: String): String? = when (marker.lowercase(Locale.ROOT).trimEnd('.')) {
        "₹", "rs", "inr", "/-" -> "INR"
        "$", "usd" -> "USD"
        "€", "eur" -> "EUR"
        "£", "gbp" -> "GBP"
        else -> null
    }

    // ---- Reference number ----

    private val REFERENCE_LABELS = listOf(
        "policy number", "policy no", "policy #", "certificate no", "certificate number", "invoice number", "invoice no",
        "bill number", "bill no", "receipt no", "consumer number", "consumer no", "customer id", "account number",
        "account no", "a/c no", "ca no", "k no", "service number", "service no", "serial number", "serial no", "s/n",
        "imei", "registration number", "registration no", "regn no", "reg no", "reg. no", "licence no", "license no",
        "dl no", "passport no", "member id", "uhid", "mrn", "patient id", "folio no", "loan account", "reference number",
        "reference no", "ref no", "ref. no", "order id", "order no", "application no", "enrolment no", "roll no",
        "acknowledgement number", "ack no", "permanent account number",
    )
    private val TOKEN = Regex("[A-Za-z0-9][A-Za-z0-9/-]{3,30}")
    private val PATTERNS = listOf(
        Regex("\\b[A-Z]{5}[0-9]{4}[A-Z]\\b"), // PAN
        Regex("\\b[A-Z]{2}[0-9]{2}[ -]?[0-9]{4}[0-9]{7}\\b"), // driving licence
        Regex("\\b[A-Z]{2}[ -]?[0-9]{1,2}[ -]?[A-Z]{1,3}[ -]?[0-9]{4}\\b"), // vehicle registration
        Regex("\\b[A-Z][0-9]{7}\\b"), // passport
    )

    /** The word that ends most labels: "Referral No.", "Agent Code", "Customer ID", "Proposal Number". */
    private val LABEL_KEYWORD = Regex("(?<![a-z0-9])(no|number|num|code|id|cin|gstin|uin)(?![a-z0-9])\\.?", RegexOption.IGNORE_CASE)

    /**
     * The issuer's own registration numbers, printed in the footer of every page: never the
     * document's number. CIN (also when the recognizer splits it: "U67200TN 2000PLC045611"),
     * GSTIN and an IRDAI product UIN.
     */
    private val ISSUER_IDS = listOf(
        Regex("^[LU][0-9]{5}[A-Z]{2}", RegexOption.IGNORE_CASE),
        Regex("^(19|20)[0-9]{2}[A-Z]{3}[0-9]{6}$", RegexOption.IGNORE_CASE), // a split CIN's second half
        Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][0-9A-Z]Z[0-9A-Z]$", RegexOption.IGNORE_CASE),
        Regex("^IRDAN?[0-9]{3}", RegexOption.IGNORE_CASE),
    )

    /** Letters-only words (the label's name) right before a [LABEL_KEYWORD]. */
    private val LABEL_NAME = Regex("[a-z][a-z.'/&]*(?:\\s+[a-z][a-z.'/&]*){0,3}\\s*$", RegexOption.IGNORE_CASE)

    /** Words before a label that make it another number: "Previous Policy No." is not this policy. */
    private val OTHER_NUMBER = Regex("(?<![a-z])(previous|prev|old|expiring|earlier|last year)(?![a-z])")

    private val POLICY_LABELS = listOf("policy number", "policy no", "policy #")

    /** A policy number's usual look: a short letter prefix at most, then digits ("VPC2059761000100", "3001/1234/00/000"). */
    private val POLICY_SHAPE = Regex("^[A-Z]{0,5}[/-]?[0-9][0-9/-]*$", RegexOption.IGNORE_CASE)
    private val DATE_SHAPE = Regex("^[0-9]{1,2}[/.-][0-9]{1,2}[/.-]([0-9]{4}|[0-9]{2})$")
    private val MASKED = Regex("[xX*]{3,}")

    /** A label right before a value: "Engine No. :", "GST Invoice No", "Customer ID -". */
    private val LABEL_AT_END = Regex("(?<![a-z0-9])(no|number|num|code|id)\\.?$", RegexOption.IGNORE_CASE)

    private fun pickReference(lines: List<String>): String? {
        // The policy number first: a value written next to its label, then (when the schedule's
        // table was read out of order) the number that looks like a policy number.
        labelledValue(lines, POLICY_LABELS, layout = false)?.let { return it }
        if (lines.any { line -> POLICY_LABELS.any { it in line.lowercase(Locale.ROOT) } }) guessPolicyNumber(lines)?.let { return it }
        labelledValue(lines, REFERENCE_LABELS, layout = true)?.let { return it }
        val joined = lines.joinToString("\n")
        return PATTERNS.firstNotNullOfOrNull { it.find(joined)?.value }
    }

    private fun labelledValue(lines: List<String>, labels: List<String>, layout: Boolean): String? {
        for (label in labels) {
            lines.forEachIndexed { index, line ->
                val lower = line.lowercase(Locale.ROOT)
                var at = lower.indexOf(label)
                while (at >= 0) {
                    referenceAt(lines, index, lower, at, label, layout)?.let { return it }
                    at = lower.indexOf(label, at + label.length)
                }
            }
        }
        return null
    }

    /**
     * The policy number when no label sits next to it: in a schedule the recognizer reads label and
     * value columns apart, and a multi-line address shifts the values ("Vehicle Make/Model : VPC…").
     * Takes policy-shaped numbers that no other label claims; the one repeated most wins (schedules
     * print it on several pages), then the first.
     */
    private fun guessPolicyNumber(lines: List<String>): String? {
        val found = lines.flatMap { line ->
            TOKEN.findAll(line).filter { match ->
                val token = match.value.trimEnd('/', '-')
                isReferenceToken(token) && looksLikePolicyNumber(token) && !claimedByOtherLabel(line, match.range.first)
            }.map { it.value.trimEnd('/', '-') }.toList()
        }
        val counts = found.groupingBy { it }.eachCount()
        return found.maxByOrNull { counts.getValue(it) }
    }

    private fun looksLikePolicyNumber(token: String): Boolean {
        val digits = token.count(Char::isDigit)
        if (digits < MIN_POLICY_DIGITS || !POLICY_SHAPE.matches(token)) return false
        // A phone number: a 10-digit mobile number or a toll-free one.
        val phone = digits == token.length && ((token.length == 10 && token[0] in '6'..'9') || token.startsWith("1800"))
        return !phone
    }

    /** True when the text before [start] on [line] ends with a label other than this policy's. */
    private fun claimedByOtherLabel(line: String, start: Int): Boolean {
        val before = line.substring(0, start).trimEnd(' ', ':', '.', '#', '-', '=').lowercase(Locale.ROOT)
        if (!LABEL_AT_END.containsMatchIn(before)) return false
        val name = before.takeLast(LABEL_WINDOW)
        return "policy" !in name || OTHER_NUMBER.containsMatchIn(name)
    }

    /**
     * The value of [label] found at [at] on line [index], or null. Insurance schedules and other
     * forms are tables, and the text recognizer reads them in pieces, so the value is looked for:
     * 1. on the label's own line, but only up to the next label ("Policy No.: 123 Referral No.: 456");
     * 2. under a row of labels, in the same column ("Policy No.  Referral No." / "123  456");
     * 3. after a column of labels, at the same position ("Policy No." / "Referral No." / "123" / "456").
     */
    private fun referenceAt(lines: List<String>, index: Int, lower: String, at: Int, label: String, layout: Boolean): String? {
        val end = at + label.length
        // "policy no" inside "policy nominee", or "Previous Policy No." are other things.
        if (at > 0 && lower[at - 1].isLetter()) return null
        if (end < lower.length && lower[end].isLetter()) return null
        if (OTHER_NUMBER.containsMatchIn(lower.substring(maxOf(0, at - OTHER_NUMBER_WINDOW), at))) return null

        val rest = lines[index].substring(end).trimStart(' ', ':', '.', '#', '-', '=')
        referenceToken(beforeNextLabel(rest))?.let { return it }
        // The line's number belongs to the next label on it; this label's value isn't here.
        if (referenceToken(rest) != null || !layout) return null

        val labelsOnLine = LABEL_KEYWORD.findAll(lower).count()
        if (labelsOnLine >= 2) {
            // A row of labels: take the value in the same column on the next line.
            val column = LABEL_KEYWORD.findAll(lower).count { it.range.first < at }
            val values = lines.getOrNull(index + 1)?.let(::referenceTokens).orEmpty()
            return values.getOrNull(column)?.takeIf { column == 0 || values.size == labelsOnLine }
        }

        // A column of labels with no values among them: the values follow in the same order.
        var first = index
        while (first > 0 && isLabelOnly(lines[first - 1])) first--
        var last = index
        while (last + 1 < lines.size && isLabelOnly(lines[last + 1])) last++
        val valueLine = lines.getOrNull(last + 1 + (index - first)) ?: return null
        return referenceToken(valueLine)?.takeIf { last > index || !startsWithLabel(valueLine) }
    }

    /** [text] up to the next label in it, so another field's value isn't taken as this one's. */
    private fun beforeNextLabel(text: String): String {
        val keyword = LABEL_KEYWORD.find(text) ?: return text
        val head = text.substring(0, keyword.range.first)
        val name = LABEL_NAME.find(head) ?: return head
        return head.substring(0, name.range.first)
    }

    /** A line that names a field but holds no value: "Referral No.", "Intermediary Code :". */
    private fun isLabelOnly(line: String): Boolean =
        referenceToken(line) == null && (LABEL_KEYWORD.containsMatchIn(line) || line.trimEnd().endsWith(':'))

    /** A line whose value belongs to a label of its own ("Referral No. 456"). */
    private fun startsWithLabel(line: String): Boolean = beforeNextLabel(line).isBlank()

    /** The first word-like token with a digit in it, e.g. "PLY/2024/1234" or "HX12345678". */
    private fun referenceToken(text: String): String? = referenceTokens(text).firstOrNull()

    private fun referenceTokens(text: String): List<String> =
        TOKEN.findAll(text).map { it.value.trimEnd('/', '-') }.filter(::isReferenceToken).toList()

    /** Could be a document's number: has digits, and isn't a date, a masked number or the issuer's own ID. */
    private fun isReferenceToken(token: String): Boolean =
        token.length >= 4 && token.any(Char::isDigit) && !DATE_SHAPE.matches(token) && !MASKED.containsMatchIn(token) &&
            ISSUER_IDS.none { it.containsMatchIn(token) }

    // ---- Provider ----

    /** Common issuers in India, by how they appear on documents → how to show them. Longest first matters. */
    private val PROVIDERS = listOf(
        "life insurance corporation" to "LIC", "hdfc ergo" to "HDFC ERGO", "hdfc life" to "HDFC Life", "hdfc bank" to "HDFC Bank",
        "icici lombard" to "ICICI Lombard", "icici prudential" to "ICICI Prudential", "icici bank" to "ICICI Bank",
        "sbi life" to "SBI Life", "sbi general" to "SBI General", "state bank of india" to "State Bank of India",
        "bajaj allianz" to "Bajaj Allianz", "tata aig" to "Tata AIG", "tata aia" to "Tata AIA", "tata power" to "Tata Power",
        "tata play" to "Tata Play", "max life" to "Max Life", "star health" to "Star Health", "niva bupa" to "Niva Bupa",
        "care health" to "Care Health", "aditya birla" to "Aditya Birla", "reliance general" to "Reliance General",
        "new india assurance" to "New India Assurance", "united india insurance" to "United India Insurance",
        "oriental insurance" to "Oriental Insurance", "national insurance" to "National Insurance", "go digit" to "Digit Insurance",
        "acko" to "Acko", "royal sundaram" to "Royal Sundaram", "iffco tokio" to "IFFCO Tokio", "cholamandalam" to "Chola MS",
        "future generali" to "Future Generali", "manipal cigna" to "ManipalCigna", "pnb metlife" to "PNB MetLife",
        "kotak mahindra bank" to "Kotak Mahindra Bank", "kotak life" to "Kotak Life", "axis bank" to "Axis Bank",
        "punjab national bank" to "Punjab National Bank", "bank of baroda" to "Bank of Baroda", "canara bank" to "Canara Bank",
        "union bank of india" to "Union Bank of India", "idfc first" to "IDFC FIRST Bank", "indusind" to "IndusInd Bank",
        "yes bank" to "Yes Bank", "airtel" to "Airtel", "reliance jio" to "Jio", "jio" to "Jio", "vodafone idea" to "Vi",
        "bsnl" to "BSNL", "mtnl" to "MTNL", "act fibernet" to "ACT Fibernet", "hathway" to "Hathway",
        "adani electricity" to "Adani Electricity", "bescom" to "BESCOM", "msedcl" to "MSEDCL", "mahavitaran" to "MSEDCL",
        "tangedco" to "TANGEDCO", "bses" to "BSES", "kseb" to "KSEB", "cesc" to "CESC", "tsspdcl" to "TSSPDCL",
        "torrent power" to "Torrent Power", "uppcl" to "UPPCL", "indane" to "Indane", "bharat gas" to "Bharat Gas",
        "hp gas" to "HP Gas", "mahanagar gas" to "Mahanagar Gas", "indraprastha gas" to "IGL",
        "income tax department" to "Income Tax Department", "unique identification authority" to "UIDAI",
        "election commission" to "Election Commission of India", "samsung" to "Samsung", "apple" to "Apple",
        "lg electronics" to "LG", "sony" to "Sony", "whirlpool" to "Whirlpool", "voltas" to "Voltas", "daikin" to "Daikin",
        "bosch" to "Bosch", "philips" to "Philips", "lenovo" to "Lenovo", "xiaomi" to "Xiaomi", "oneplus" to "OnePlus",
        "croma" to "Croma", "reliance digital" to "Reliance Digital", "amazon" to "Amazon", "flipkart" to "Flipkart",
    ).map { (key, name) -> Regex("(?<![a-z])${Regex.escape(key.lowercase(Locale.ROOT))}(?![a-z])") to name }

    /** The provider named first in the text (letterheads come first). */
    private fun pickProvider(text: String): String? {
        val lower = text.lowercase(Locale.ROOT)
        return PROVIDERS.mapNotNull { (regex, name) -> regex.find(lower)?.let { it.range.first to name } }
            .minByOrNull { it.first }?.second
    }

    // ---- Category ----

    /** Words per seeded category id (D12). Two or more hits, and more than any other, suggest it. */
    private val CATEGORY_WORDS: Map<Long, List<String>> = mapOf(
        1L to listOf("bill", "amount due", "due date", "consumer", "units consumed", "kwh", "meter", "tariff", "billing period", "recharge"),
        2L to listOf("policy", "insurance", "insured", "premium", "sum assured", "nominee", "insurer", "cover"),
        3L to listOf("warranty", "guarantee", "serial no", "serial number", "imei", "model no", "model number"),
        4L to listOf("permanent account number", "aadhaar", "unique identification", "passport", "republic of india", "election commission", "elector", "date of birth", "dob", "year of birth"),
        5L to listOf("patient", "hospital", "doctor", "diagnosis", "prescription", "clinic", "uhid", "laboratory", "pathology", "discharge"),
        6L to listOf("registration certificate", "chassis", "engine no", "driving licence", "driving license", "pollution under control", "rto", "motor vehicle", "fuel type"),
        7L to listOf("sale deed", "property tax", "khata", "rent agreement", "lease", "municipal", "survey no", "plot no"),
        8L to listOf("university", "marks", "degree", "school", "board of", "grade", "semester", "examination", "roll no"),
        9L to listOf("assessment year", "income tax return", "itr", "form 16", "acknowledgement number", "tds", "26as"),
    )

    private val CATEGORY_PATTERNS: Map<Long, List<Regex>> =
        CATEGORY_WORDS.mapValues { (_, words) -> words.map { Regex("(?<![a-z])${Regex.escape(it)}") } }

    private fun pickCategory(text: String): Long? {
        val lower = text.lowercase(Locale.ROOT)
        val scores = CATEGORY_PATTERNS.mapValues { (_, patterns) -> patterns.count { it.containsMatchIn(lower) } }
        val best = scores.maxByOrNull { it.value } ?: return null
        if (best.value < 2 || scores.values.count { it == best.value } > 1) return null
        return best.key
    }

    private const val LABEL_WINDOW = 40
    private const val OTHER_NUMBER_WINDOW = 20
    private const val MIN_POLICY_DIGITS = 8
    private const val MIN_YEAR = 1950
    private const val MAX_YEARS_AHEAD = 40
}
