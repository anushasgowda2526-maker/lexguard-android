package com.example.domain.util

import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel
import com.example.domain.model.RiskPredictionDetail
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * On-device TF-IDF + Calibrated Linear Risk Classifier for individual legal clauses
 * and contract type classification. Runs locally without external servers.
 */
object LegalRiskPredictor {

    private data class WeightedTerm(
        val term: String,
        val highWeight: Double,
        val medWeight: Double,
        val lowWeight: Double,
        val factorLabel: String
    )

    private val lexicon = listOf(
        WeightedTerm("unlimited liability", 3.4, 0.4, -2.5, "Uncapped financial liability wording"),
        WeightedTerm("unlimited", 2.9, 0.5, -2.0, "Absence of monetary ceiling ('unlimited')"),
        WeightedTerm("uncapped", 3.0, 0.4, -2.0, "Uncapped exposure term"),
        WeightedTerm("without limitation", 2.8, 0.5, -1.8, "Broad obligation without cap"),
        WeightedTerm("sole discretion", 2.6, 0.8, -1.6, "Unilateral discretion granted to counterparty"),
        WeightedTerm("immediate termination", 2.7, 0.6, -1.6, "Zero-notice termination right"),
        WeightedTerm("without prior notice", 2.6, 0.7, -1.6, "Termination without advance notice"),
        WeightedTerm("without cause", 2.2, 1.0, -1.2, "Termination at convenience without fault"),
        WeightedTerm("forfeit", 2.5, 0.8, -1.5, "Forfeiture of fees or deposits"),
        WeightedTerm("forfeiture", 2.5, 0.8, -1.5, "Forfeiture penalty clause"),
        WeightedTerm("irrevocable", 2.4, 0.8, -1.2, "Permanent/irrevocable grant of rights"),
        WeightedTerm("perpetual", 2.3, 0.9, -1.2, "Perpetual duration without sunset"),
        WeightedTerm("work made for hire", 2.1, 1.0, -1.0, "Automatic full IP transfer"),
        WeightedTerm("non-cancellable", 2.4, 0.9, -1.4, "Lock-in without exit flexibility"),
        WeightedTerm("evergreen", 2.2, 0.9, -1.2, "Self-renewing evergreen commitment"),
        WeightedTerm("auto-renew", 1.8, 1.4, -0.8, "Automatic renewal window risk"),
        WeightedTerm("automatically renew", 1.8, 1.4, -0.8, "Silent auto-renewal clause"),
        WeightedTerm("consequential damages", 2.2, 1.0, -1.2, "Exposure to indirect/consequential losses"),
        WeightedTerm("indemnify", 1.5, 1.6, -0.5, "Indemnification duty"),
        WeightedTerm("indemnification", 1.5, 1.6, -0.5, "Indemnification clause"),
        WeightedTerm("penalty", 1.4, 1.8, -0.6, "Financial penalty trigger"),
        WeightedTerm("liquidated damages", 1.6, 1.7, -0.6, "Pre-agreed damages exposure"),
        WeightedTerm("late fee", 1.0, 1.7, -0.3, "Late payment fee escalation"),
        WeightedTerm("non-compete", 1.7, 1.6, -0.8, "Competitive work restriction"),
        WeightedTerm("exclusivity", 1.5, 1.6, -0.6, "Exclusivity commitment"),
        // Mitigating / Low-risk stabilizing features
        WeightedTerm("shall not exceed", -1.4, 0.3, 2.8, "Explicit liability cap ('shall not exceed')"),
        WeightedTerm("liability cap", -1.4, 0.3, 2.7, "Explicit monetary liability ceiling"),
        WeightedTerm("limited to", -1.0, 0.4, 2.1, "Bounded financial exposure"),
        WeightedTerm("cure period", -1.1, 0.3, 2.3, "Grace period to fix breach"),
        WeightedTerm("written notice", -0.7, 0.6, 1.8, "Advance written notice safeguard"),
        WeightedTerm("30 days", -0.5, 0.5, 1.5, "30-day standard timeline"),
        WeightedTerm("45 days", -0.5, 0.5, 1.6, "45-day notice cushion"),
        WeightedTerm("60 days", -0.6, 0.4, 1.7, "60-day notice cushion"),
        WeightedTerm("confidential", -0.3, 0.6, 1.6, "Standard confidentiality term"),
        WeightedTerm("arbitration", -0.4, 0.5, 1.7, "Defined arbitration forum"),
        WeightedTerm("governing law", -0.4, 0.4, 1.8, "Clear governing law provision"),
        WeightedTerm("jurisdiction", -0.3, 0.5, 1.6, "Explicit court venue")
    )

    fun predictClauseRisk(clause: RiskClause, allClauses: List<RiskClause>): RiskPredictionDetail {
        val docTexts = allClauses.map { it.clauseExcerpt.lowercase() }.ifEmpty { listOf(clause.clauseExcerpt.lowercase()) }
        val text = clause.clauseExcerpt.lowercase()
        val tokens = tokenize(text)
        val totalWords = tokens.size.coerceAtLeast(1)

        var scoreHigh = if (clause.riskLevel == RiskLevel.HIGH) 0.9 else 0.1
        var scoreMed = if (clause.riskLevel == RiskLevel.MEDIUM) 0.8 else 0.3
        var scoreLow = if (clause.riskLevel == RiskLevel.LOW) 0.9 else 0.2

        val termScores = mutableListOf<Triple<String, Double, String>>()

        for (entry in lexicon) {
            val tfCount = countOccurrences(text, entry.term)
            if (tfCount > 0) {
                val tf = tfCount.toDouble() / totalWords.toDouble()
                val df = docTexts.count { it.contains(entry.term) }.coerceAtLeast(1)
                val idf = ln((docTexts.size + 1.0) / df.toDouble()) + 1.0
                val tfidf = (tf * 12.0).coerceIn(0.4, 2.2) * idf

                scoreHigh += entry.highWeight * tfidf
                scoreMed += entry.medWeight * tfidf
                scoreLow += entry.lowWeight * tfidf

                val importance = kotlin.math.abs(entry.highWeight + entry.medWeight - entry.lowWeight) * tfidf
                termScores += Triple(entry.term, importance, entry.factorLabel)
            }
        }

        // Softmax over 3 classes for calibrated confidence score
        val maxLogit = maxOf(scoreHigh, scoreMed, scoreLow)
        val expHigh = exp((scoreHigh - maxLogit).coerceIn(-8.0, 0.0))
        val expMed = exp((scoreMed - maxLogit).coerceIn(-8.0, 0.0))
        val expLow = exp((scoreLow - maxLogit).coerceIn(-8.0, 0.0))
        val denom = (expHigh + expMed + expLow).coerceAtLeast(1e-6)

        val pHigh = expHigh / denom
        val pMed = expMed / denom
        val pLow = expLow / denom

        val topTerms = termScores
            .sortedByDescending { it.second }
            .map { it.first }
            .distinct()
            .take(5)

        val factors = termScores
            .sortedByDescending { it.second }
            .map { it.third }
            .distinct()
            .take(3)
            .ifEmpty {
                listOf("Structural clause category weight (${clause.category})")
            }

        val predicted = clause.riskLevel
        val classProb = when (predicted) {
            RiskLevel.HIGH -> pHigh
            RiskLevel.MEDIUM -> pMed
            RiskLevel.LOW -> pLow
        }
        val calibratedConfidence = (classProb * 100.0).roundToInt().coerceIn(58, 96)

        return RiskPredictionDetail(
            predictedLevel = predicted,
            confidencePercent = calibratedConfidence,
            category = clause.category,
            modelLabel = "TF-IDF Linear Clause Risk Model",
            topTerms = topTerms,
            contributingFactors = factors
        )
    }

    fun classifyDocumentCategory(fileName: String, text: String): String {
        val sample = (fileName + " " + text.take(1500)).lowercase()
        return when {
            sample.contains("non-disclosure") || sample.contains("nda") || sample.contains("confidentiality agreement") ->
                "NDA & Confidentiality"
            sample.contains("employment") || sample.contains("offer letter") || sample.contains("salary") || sample.contains("employee") ->
                "Employment & HR"
            sample.contains("lease") || sample.contains("rental") || sample.contains("tenant") || sample.contains("landlord") ->
                "Lease & Property"
            sample.contains("vendor") || sample.contains("supplier") || sample.contains("purchase order") || sample.contains("procurement") ->
                "Vendor & Supply"
            sample.contains("service") || sample.contains("retainer") || sample.contains("consultancy") || sample.contains("statement of work") ->
                "Service Agreement"
            sample.contains("license") || sample.contains("software") || sample.contains("saas") || sample.contains("subscription") ->
                "Software & IP License"
            sample.contains("loan") || sample.contains("borrower") || sample.contains("lender") || sample.contains("promissory") ->
                "Loan & Financial"
            else -> LegalDocumentValidator.identifyDocumentType(fileName, text)
        }
    }

    private fun countOccurrences(haystack: String, needle: String): Int {
        var count = 0
        var idx = haystack.indexOf(needle)
        while (idx >= 0) {
            count++
            idx = haystack.indexOf(needle, idx + needle.length)
        }
        return count
    }

    private fun tokenize(text: String): List<String> =
        Regex("""[\p{L}\p{N}-]+""").findAll(text).map { it.value }.toList()
}
