package com.example.domain.util

import com.example.data.local.LegalObligationEntity
import com.example.domain.model.ObligationType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Extracts concrete Payment Deadlines, Renewal Dates, Expiry Dates, Notice Periods,
 * and Contractual Responsibilities from analyzed document text.
 */
object ObligationExtractor {

    private val explicitDateRegex = Regex(
        """\b(\d{1,2}[/-]\d{1,2}[/-]\d{2,4}|(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\s+\d{1,2}(?:st|nd|rd|th)?,?\s+\d{4})\b""",
        RegexOption.IGNORE_CASE
    )
    private val daysDurationRegex = Regex(
        """\b(?:net\s*)?(\d{1,3})\s*(?:calendar|business|working)?\s*days?\b""",
        RegexOption.IGNORE_CASE
    )
    private val yearsMonthsRegex = Regex(
        """\b(\d{1,2})\s*(months?|years?)\b""",
        RegexOption.IGNORE_CASE
    )

    fun extractObligations(
        userId: Long,
        documentId: Long,
        documentName: String,
        text: String,
        defaultReminderDays: Int = 3,
        nowMillis: Long = System.currentTimeMillis()
    ): List<LegalObligationEntity> {
        if (text.isBlank()) return emptyList()

        val segments = RuleBasedLegalAnalyzer.splitIntoSegments(text)
        val results = mutableListOf<LegalObligationEntity>()
        val seenTitles = mutableSetOf<String>()

        for (seg in segments) {
            val lower = seg.text.lowercase()
            val explicitDateMatch = explicitDateRegex.find(seg.text)?.value
            val daysMatch = daysDurationRegex.find(seg.text)
            val durationDays = daysMatch?.groupValues?.get(1)?.toIntOrNull()
            val monthsOrYearsMatch = yearsMonthsRegex.find(seg.text)

            val type: ObligationType? = when {
                lower.contains("expir") || lower.contains("end date") || lower.contains("valid until") ->
                    ObligationType.EXPIRY
                lower.contains("renew") || lower.contains("evergreen") ->
                    ObligationType.RENEWAL
                lower.contains("notice") && (lower.contains("terminat") || lower.contains("cancel") || durationDays != null) ->
                    ObligationType.NOTICE
                (lower.contains("payment") || lower.contains("invoice") || lower.contains("retainer") || lower.contains("fee")) &&
                    (durationDays != null || explicitDateMatch != null || lower.contains("monthly") || lower.contains("due")) ->
                    ObligationType.PAYMENT
                lower.contains("shall") || lower.contains("must") || lower.contains("deliver") || lower.contains("agrees to") ->
                    ObligationType.RESPONSIBILITY
                else -> null
            }

            if (type == null) continue
            // Keep extracted obligations focused: either has a clear date/timeline OR is a concrete responsibility (cap responsibilities)
            val hasTimeline = explicitDateMatch != null || durationDays != null || monthsOrYearsMatch != null
            if (type == ObligationType.RESPONSIBILITY && !hasTimeline && results.count { it.obligationType == ObligationType.RESPONSIBILITY.name } >= 2) {
                continue
            }

            val dueDateLabel = when {
                explicitDateMatch != null -> explicitDateMatch
                durationDays != null -> "$durationDays days window"
                monthsOrYearsMatch != null -> monthsOrYearsMatch.value
                lower.contains("monthly") -> "Monthly recurring"
                else -> "Ongoing obligation"
            }

            val dueMillis = computeDueTimestamp(
                explicitDate = explicitDateMatch,
                durationDays = durationDays,
                monthsOrYears = monthsOrYearsMatch?.value,
                type = type,
                nowMillis = nowMillis
            )

            val shortTitle = when (type) {
                ObligationType.PAYMENT -> if (durationDays != null) "Payment due within $durationDays days" else "Payment obligation ($dueDateLabel)"
                ObligationType.RENEWAL -> "Contract renewal checkpoint ($dueDateLabel)"
                ObligationType.EXPIRY -> "Agreement expiry ($dueDateLabel)"
                ObligationType.NOTICE -> if (durationDays != null) "$durationDays-day termination notice required" else "Termination notice condition"
                ObligationType.RESPONSIBILITY -> seg.text.take(56).trimEnd('.', ' ')
            }

            if (seenTitles.add(shortTitle.lowercase())) {
                results += LegalObligationEntity(
                    userId = userId,
                    documentId = documentId,
                    documentName = documentName,
                    obligationType = type.name,
                    title = shortTitle,
                    description = seg.text.take(240),
                    dueDateText = dueDateLabel,
                    dueTimestamp = dueMillis,
                    reminderEnabled = true,
                    reminderDaysBefore = defaultReminderDays.coerceIn(1, 30),
                    isCompleted = false,
                    createdAt = nowMillis
                )
            }
            if (results.size >= 8) break
        }
        return results
    }

    private fun computeDueTimestamp(
        explicitDate: String?,
        durationDays: Int?,
        monthsOrYears: String?,
        type: ObligationType,
        nowMillis: Long
    ): Long {
        if (explicitDate != null) {
            parseDateMillis(explicitDate)?.let { return it }
        }
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        when {
            durationDays != null -> cal.add(Calendar.DAY_OF_YEAR, durationDays.coerceIn(1, 365))
            monthsOrYears != null -> {
                val qty = Regex("""\d+""").find(monthsOrYears)?.value?.toIntOrNull() ?: 1
                if (monthsOrYears.contains("year", ignoreCase = true)) {
                    cal.add(Calendar.YEAR, qty.coerceIn(1, 5))
                } else {
                    cal.add(Calendar.MONTH, qty.coerceIn(1, 24))
                }
            }
            type == ObligationType.PAYMENT -> cal.add(Calendar.DAY_OF_YEAR, 30)
            type == ObligationType.RENEWAL -> cal.add(Calendar.DAY_OF_YEAR, 60)
            type == ObligationType.EXPIRY -> cal.add(Calendar.DAY_OF_YEAR, 90)
            else -> cal.add(Calendar.DAY_OF_YEAR, 14)
        }
        return cal.timeInMillis
    }

    private fun parseDateMillis(raw: String): Long? {
        val cleaned = raw.replace(Regex("""(\d+)(st|nd|rd|th)""", RegexOption.IGNORE_CASE), "$1")
            .replace(",", "")
            .trim()
        val formats = listOf("dd/MM/yyyy", "dd-MM-yyyy", "MM/dd/yyyy", "dd MMM yyyy", "dd MMMM yyyy", "MMMM dd yyyy", "MMM dd yyyy")
        for (pattern in formats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(cleaned)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // try next pattern
            }
        }
        return null
    }
}
