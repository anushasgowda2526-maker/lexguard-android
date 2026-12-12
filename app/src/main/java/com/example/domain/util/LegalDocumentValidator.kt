package com.example.domain.util

/**
 * Validates whether extracted text represents genuine legal or contractual content,
 * identifies clear legal document types when sufficient evidence exists, and locates
 * page and section references within extracted document text.
 */
object LegalDocumentValidator {

    const val NON_LEGAL_REJECTION_MESSAGE =
        "This document does not appear to contain legal or contractual content. Please upload a relevant legal document."

    const val ZERO_RISKS_NOTICE =
        "No specific risks were identified in the analysed content."

    const val UNABLE_TO_DETERMINE = "Unable to determine"

    data class ValidationResult(
        val isValidLegal: Boolean,
        val documentType: String,
        val legalSignalCount: Int,
        val rejectionMessage: String? = null
    )

    data class ClauseLocation(
        val pageNumber: Int?,
        val sectionRef: String?
    ) {
        fun formatTag(): String? = when {
            pageNumber != null && !sectionRef.isNullOrBlank() -> "Page $pageNumber, $sectionRef"
            pageNumber != null -> "Page $pageNumber"
            !sectionRef.isNullOrBlank() -> sectionRef
            else -> null
        }
    }

    private val strongLegalTerms = listOf(
        "indemnify", "indemnification", "indemnity", "hold harmless",
        "governing law", "arbitration", "jurisdiction", "venue",
        "non-disclosure", "confidentiality", "confidential information",
        "termination", "terminate this agreement", "without prior notice", "cure period",
        "liquidated damages", "unlimited liability", "aggregate liability", "liability cap",
        "shall not exceed", "work made for hire", "intellectual property",
        "force majeure", "non-compete", "non-solicitation", "severability",
        "whereas", "witnesseth", "in witness whereof", "herein", "hereunder", "thereof",
        "covenant", "covenants", "licensor", "licensee", "lessor", "lessee",
        "landlord", "tenant", "employer", "employee", "subcontractor", "warranty",
        "breach", "remedy", "provisions", "effective date", "master vendor agreement",
        "service agreement", "employment agreement", "lease agreement", "loan agreement",
        "power of attorney", "affidavit", "memorandum of understanding", "mou"
    )

    private val generalLegalTerms = listOf(
        "agreement", "contract", "party", "parties", "clause", "clauses",
        "section", "shall", "obligated", "obligation", "obligations",
        "undertakes", "warrants", "liable", "liability", "penalty", "penalties",
        "late fee", "fee", "fees", "invoice", "payment", "retainer", "compensation", "salary",
        "notice", "dispute", "courts", "consent", "executed", "signed", "signature",
        "renewal", "auto-renew", "lock-in", "proprietary", "trade secret",
        "legal", "statutory", "regulation", "compliance", "policy", "terms and conditions",
        "ಕಾನೂನು", "ಒಪ್ಪಂದ", "ಷರತ್ತು", "ಅನುಬಂಧ", "नियम", "अनुबंध", "समझौता", "कानूनी", "ఒప్పందం", "నిబంధన", "చట్టపరమైన"
    )

    private val nonLegalCodeOrAcademicIndicators = listOf(
        "public static void main", "import java.", "import kotlin.", "#include <",
        "def __init__", "console.log(", "select * from", "<!doctype html>",
        "homework", "assignment submission", "roll number", "semester exam",
        "multiple choice question", "ingredients:", "preheat oven", "tablespoon", "teaspoon"
    )

    fun validate(text: String, fileName: String = ""): ValidationResult {
        val trimmed = text.trim()
        if (trimmed.length < 20) {
            return ValidationResult(
                isValidLegal = false,
                documentType = UNABLE_TO_DETERMINE,
                legalSignalCount = 0,
                rejectionMessage = NON_LEGAL_REJECTION_MESSAGE
            )
        }

        val lowerText = trimmed.lowercase()
        val combinedSample = (fileName + "\n" + trimmed).lowercase()

        // Ensure readable text isn't mostly garbled binary symbols
        val letterOrDigitCount = trimmed.count { it.isLetterOrDigit() }
        if (letterOrDigitCount < 10 || letterOrDigitCount.toDouble() / trimmed.length.toDouble() < 0.30) {
            return ValidationResult(
                isValidLegal = false,
                documentType = UNABLE_TO_DETERMINE,
                legalSignalCount = 0,
                rejectionMessage = NON_LEGAL_REJECTION_MESSAGE
            )
        }

        val strongHits = strongLegalTerms.count { term -> containsPhrase(lowerText, term) }
        val generalHits = generalLegalTerms.count { term -> containsPhrase(lowerText, term) }
        val titleLegalHit = listOf(
            "contract", "agreement", "nda", "lease", "deed", "affidavit",
            "policy", "terms", "memorandum", "settlement", "employment", "vendor", "license"
        ).any { combinedSample.substringBefore('\n').contains(it) }

        val nonLegalHits = nonLegalCodeOrAcademicIndicators.count { lowerText.contains(it) }
        val signalScore = strongHits * 2 + generalHits + (if (titleLegalHit) 1 else 0)

        // Reject source code, recipes, college assignments, or random non-legal prose
        val isValid = when {
            nonLegalHits >= 2 && strongHits < 2 -> false
            nonLegalHits >= 1 && strongHits == 0 -> false
            strongHits >= 1 && (strongHits + generalHits) >= 2 -> true
            generalHits >= 3 -> true
            titleLegalHit && generalHits >= 2 && nonLegalHits == 0 -> true
            signalScore >= 4 -> true
            else -> false
        }

        return if (!isValid) {
            ValidationResult(
                isValidLegal = false,
                documentType = UNABLE_TO_DETERMINE,
                legalSignalCount = signalScore,
                rejectionMessage = NON_LEGAL_REJECTION_MESSAGE
            )
        } else {
            val docType = identifyDocumentType(fileName, trimmed)
            ValidationResult(
                isValidLegal = true,
                documentType = docType,
                legalSignalCount = signalScore,
                rejectionMessage = null
            )
        }
    }

    fun identifyDocumentType(fileName: String, text: String): String {
        val sample = (fileName + " " + text.take(2500)).lowercase()
        val scores = listOf(
            "NDA & Confidentiality" to listOf("non-disclosure", "nda", "confidentiality agreement", "receiving party", "disclosing party"),
            "Employment & HR" to listOf("employment", "offer letter", "salary", "employee", "employer", "probation", "designation"),
            "Lease & Property" to listOf("lease", "rental", "tenant", "landlord", "lessor", "lessee", "premises", "security deposit"),
            "Vendor & Supply" to listOf("vendor", "supplier", "purchase order", "procurement", "goods supplied", "delivery schedule"),
            "Service Agreement" to listOf("service agreement", "services", "retainer", "consultancy", "statement of work", "deliverables"),
            "Software & IP License" to listOf("software license", "licensee", "licensor", "saas", "subscription", "source code", "end user"),
            "Loan & Financial" to listOf("loan agreement", "borrower", "lender", "principal amount", "promissory", "repayment", "collateral")
        ).map { (type, markers) ->
            type to markers.count { sample.contains(it) }
        }.sortedByDescending { it.second }

        val best = scores.firstOrNull()
        val wordCount = Regex("""[\p{L}\p{N}]+""").findAll(text).count()
        return if (best != null && best.second >= 1) {
            best.first
        } else if (wordCount < 20) {
            UNABLE_TO_DETERMINE
        } else {
            // Check generic legal contract markers before declaring uncertain
            val genericHits = listOf("agreement", "contract", "parties", "clause", "hereby", "governing law")
                .count { sample.contains(it) }
            if (genericHits >= 2) "General Legal Agreement" else UNABLE_TO_DETERMINE
        }
    }

    fun locateReference(fullText: String, charOffset: Int): ClauseLocation {
        if (fullText.isBlank() || charOffset < 0) return ClauseLocation(null, null)
        val safeOffset = charOffset.coerceIn(0, fullText.length)
        val prefix = fullText.substring(0, safeOffset)

        val pageMatches = Regex("""---\s*Page\s+(\d+)(?:\s*\([^)]+\))?\s*---""", RegexOption.IGNORE_CASE)
            .findAll(prefix)
            .toList()
        val pageNum = pageMatches.lastOrNull()?.groupValues?.getOrNull(1)?.toIntOrNull()

        val sectionPattern = Regex("""^(?:(?:Section|Clause|Article)\s+[\dA-Za-z.]+|(?:\d+(?:\.\d+)*)[.)]\s+[A-Z][^:\n]{2,40})""")
        var sectionRef: String? = null

        // Check the line containing charOffset first
        val lineStart = fullText.lastIndexOf('\n', (safeOffset - 1).coerceAtLeast(0)).let { if (it < 0) 0 else it + 1 }
        val lineEnd = fullText.indexOf('\n', safeOffset).let { if (it < 0) fullText.length else it }
        val currentLine = fullText.substring(lineStart, lineEnd.coerceAtMost(lineStart + 80)).trim()
        val currentMatch = sectionPattern.find(currentLine)
        if (currentMatch != null) {
            sectionRef = currentMatch.value.trim().trimEnd(':', '.', ')')
        }

        // Otherwise look at up to 3 preceding lines within the same page
        if (sectionRef == null && lineStart > 0) {
            val windowStart = (lineStart - 240).coerceAtLeast(0)
            val linesBefore = fullText.substring(windowStart, lineStart).lines().takeLast(4).reversed()
            for (line in linesBefore) {
                val trimmedLine = line.trim()
                if (trimmedLine.startsWith("--- Page", ignoreCase = true)) break
                val match = sectionPattern.find(trimmedLine)
                if (match != null) {
                    sectionRef = match.value.trim().trimEnd(':', '.', ')')
                    break
                }
            }
        }

        return ClauseLocation(pageNumber = pageNum, sectionRef = sectionRef)
    }

    private fun containsPhrase(lowerText: String, phrase: String): Boolean {
        return if (phrase.all { it.code < 128 }) {
            Regex("""(?<![\p{L}\p{N}])${Regex.escape(phrase)}(?![\p{L}\p{N}])""").containsMatchIn(lowerText)
        } else {
            lowerText.contains(phrase)
        }
    }
}
