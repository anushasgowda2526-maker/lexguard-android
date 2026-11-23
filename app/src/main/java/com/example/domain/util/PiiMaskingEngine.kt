package com.example.domain.util

import com.example.domain.model.MaskedSpan
import com.example.domain.model.PiiMaskingResult
import com.example.domain.model.PiiType

object PiiMaskingEngine {

    // Aadhaar: 12 digits starting with 2-9, optionally separated by space or hyphen in 4-4-4 groups
    private val AADHAAR_REGEX = Regex("""\b([2-9]\d{3})[\s-]?(\d{4})[\s-]?(\d{4})\b""")

    // Indian PAN: 5 uppercase letters, 4 digits, 1 uppercase letter
    private val PAN_REGEX = Regex("""\b([A-Z]{5})([0-9]{4})([A-Z])\b""")

    // Email address
    private val EMAIL_REGEX = Regex("""\b([A-Za-z0-9._%+\-]+)@([A-Za-z0-9.\-]+\.[A-Za-z]{2,})\b""")

    // Phone numbers: +91 / 0-prefixed Indian 10-digit mobile numbers or international formatted numbers
    private val PHONE_REGEX = Regex(
        """(?<!\d)(?:(\+?\d{1,3}[\s\-]?)?(?:\(?\d{3}\)?[\s\-]?\d{3}[\s\-]?\d{4}|[6-9]\d{9}))(?!\d)"""
    )

    private data class RawMatch(
        val start: Int,
        val end: Int,
        val type: PiiType,
        val original: String,
        val masked: String
    )

    fun mask(input: String): PiiMaskingResult {
        if (input.isBlank()) {
            return PiiMaskingResult(
                originalText = input,
                maskedText = input,
                aadhaarCount = 0,
                panCount = 0,
                phoneCount = 0,
                emailCount = 0,
                spans = emptyList()
            )
        }

        val candidates = mutableListOf<RawMatch>()

        AADHAAR_REGEX.findAll(input).forEach { m ->
            val last4 = m.groupValues[3]
            candidates += RawMatch(
                start = m.range.first,
                end = m.range.last + 1,
                type = PiiType.AADHAAR,
                original = m.value,
                masked = "XXXX-XXXX-$last4"
            )
        }

        PAN_REGEX.findAll(input).forEach { m ->
            val lastChar = m.groupValues[3]
            candidates += RawMatch(
                start = m.range.first,
                end = m.range.last + 1,
                type = PiiType.PAN,
                original = m.value,
                masked = "XXXXX****$lastChar"
            )
        }

        EMAIL_REGEX.findAll(input).forEach { m ->
            val local = m.groupValues[1]
            val domain = m.groupValues[2]
            val prefix = local.take(1)
            candidates += RawMatch(
                start = m.range.first,
                end = m.range.last + 1,
                type = PiiType.EMAIL,
                original = m.value,
                masked = "$prefix***@$domain"
            )
        }

        PHONE_REGEX.findAll(input).forEach { m ->
            val digitsOnly = m.value.filter { it.isDigit() }
            if (digitsOnly.length in 10..13) {
                val last4 = digitsOnly.takeLast(4)
                val prefix = if (m.value.trim().startsWith("+91")) "+91-" else ""
                candidates += RawMatch(
                    start = m.range.first,
                    end = m.range.last + 1,
                    type = PiiType.PHONE,
                    original = m.value,
                    masked = "${prefix}XXXXXX$last4"
                )
            }
        }

        // Resolve overlaps deterministically (earlier start, higher priority: Aadhaar/PAN/Email > Phone)
        val priority = mapOf(
            PiiType.EMAIL to 4,
            PiiType.AADHAAR to 3,
            PiiType.PAN to 2,
            PiiType.PHONE to 1
        )
        val sorted = candidates.sortedWith(
            compareBy<RawMatch> { it.start }.thenByDescending { priority[it.type] ?: 0 }
        )

        val accepted = mutableListOf<RawMatch>()
        var cursor = 0
        for (match in sorted) {
            if (match.start >= cursor) {
                accepted += match
                cursor = match.end
            }
        }

        val builder = StringBuilder()
        val spans = mutableListOf<MaskedSpan>()
        var lastIdx = 0
        var aadhaarCount = 0
        var panCount = 0
        var phoneCount = 0
        var emailCount = 0

        for (match in accepted) {
            builder.append(input, lastIdx, match.start)
            val newStart = builder.length
            builder.append(match.masked)
            val newEnd = builder.length
            spans += MaskedSpan(
                type = match.type,
                originalPreview = match.original,
                maskedValue = match.masked,
                startIndex = newStart,
                endIndex = newEnd
            )
            when (match.type) {
                PiiType.AADHAAR -> aadhaarCount++
                PiiType.PAN -> panCount++
                PiiType.PHONE -> phoneCount++
                PiiType.EMAIL -> emailCount++
            }
            lastIdx = match.end
        }
        builder.append(input, lastIdx, input.length)

        return PiiMaskingResult(
            originalText = input,
            maskedText = builder.toString(),
            aadhaarCount = aadhaarCount,
            panCount = panCount,
            phoneCount = phoneCount,
            emailCount = emailCount,
            spans = spans
        )
    }
}
