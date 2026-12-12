package com.example.domain.util

import com.example.domain.model.AppLanguage
import com.example.domain.model.ClauseDiffItem
import com.example.domain.model.ClauseDiffStatus
import com.example.domain.model.ContractComparisonResult
import com.example.domain.model.RiskLevel

/**
 * Compares two contract versions clause-by-clause to identify added, removed,
 * and modified provisions, plus changes in penalties, payment terms, obligations,
 * and overall risk level.
 */
object ContractComparisonEngine {

    fun compare(
        titleA: String,
        textA: String,
        titleB: String,
        textB: String,
        language: AppLanguage = AppLanguage.EN
    ): ContractComparisonResult {
        val analysisA = RuleBasedLegalAnalyzer.analyze(textA, titleA, language)
        val analysisB = RuleBasedLegalAnalyzer.analyze(textB, titleB, language)

        val segsA = RuleBasedLegalAnalyzer.splitIntoSegments(textA).map { it.text }
        val segsB = RuleBasedLegalAnalyzer.splitIntoSegments(textB).map { it.text }

        val matchedBIndices = mutableSetOf<Int>()
        val diffs = mutableListOf<ClauseDiffItem>()

        for (segA in segsA) {
            val normA = normalize(segA)
            val exactIdx = segsB.indexOfFirst { idx -> false }.let { _ ->
                segsB.indices.firstOrNull { idx -> idx !in matchedBIndices && normalize(segsB[idx]) == normA }
            }

            if (exactIdx != null) {
                matchedBIndices += exactIdx
                // Unchanged - omitted from clutter unless needed, keep concise diff view
                continue
            }

            // Look for closest modified clause in Version B
            val tokensA = tokenSet(segA)
            var bestIdx: Int? = null
            var bestSim = 0.0
            for (idx in segsB.indices) {
                if (idx in matchedBIndices) continue
                val sim = jaccard(tokensA, tokenSet(segsB[idx]))
                if (sim > bestSim) {
                    bestSim = sim
                    bestIdx = idx
                }
            }

            if (bestIdx != null && bestSim >= 0.34) {
                matchedBIndices += bestIdx
                val segB = segsB[bestIdx]
                val category = inferCategory("$segA $segB")
                val riskA = inferSegmentRisk(segA)
                val riskB = inferSegmentRisk(segB)
                val impact = when {
                    riskB.weight > riskA.weight -> "Risk escalated (${riskA.name} -> ${riskB.name})"
                    riskB.weight < riskA.weight -> "Risk reduced (${riskA.name} -> ${riskB.name})"
                    else -> "Clause wording/figures modified"
                }
                diffs += ClauseDiffItem(
                    status = ClauseDiffStatus.MODIFIED,
                    category = category,
                    textA = segA,
                    textB = segB,
                    riskA = riskA,
                    riskB = riskB,
                    impactNote = impact
                )
            } else {
                diffs += ClauseDiffItem(
                    status = ClauseDiffStatus.REMOVED,
                    category = inferCategory(segA),
                    textA = segA,
                    textB = null,
                    riskA = inferSegmentRisk(segA),
                    riskB = null,
                    impactNote = "Present in Version A, removed in Version B"
                )
            }
        }

        // Remaining unmatched segments in B are Added
        for (idx in segsB.indices) {
            if (idx !in matchedBIndices) {
                val segB = segsB[idx]
                diffs += ClauseDiffItem(
                    status = ClauseDiffStatus.ADDED,
                    category = inferCategory(segB),
                    textA = null,
                    textB = segB,
                    riskA = null,
                    riskB = inferSegmentRisk(segB),
                    impactNote = "Newly added in Version B"
                )
            }
        }

        val penaltyChanges = diffs.filter { it.category == "Penalties" }
            .map { "[${it.status.label}] ${it.textB ?: it.textA ?: ""}".take(160) }
        val paymentChanges = diffs.filter { it.category == "Financial" }
            .map { "[${it.status.label}] ${it.textB ?: it.textA ?: ""}".take(160) }
        val obligationChanges = diffs.filter {
            it.category == "Obligation" || it.category == "Termination" || it.category == "Liability"
        }.map { "[${it.status.label} • ${it.category}] ${it.textB ?: it.textA ?: ""}".take(160) }

        return ContractComparisonResult(
            docATitle = titleA,
            docBTitle = titleB,
            riskScoreA = analysisA.riskScore,
            riskScoreB = analysisB.riskScore,
            riskDelta = analysisB.riskScore - analysisA.riskScore,
            addedCount = diffs.count { it.status == ClauseDiffStatus.ADDED },
            removedCount = diffs.count { it.status == ClauseDiffStatus.REMOVED },
            modifiedCount = diffs.count { it.status == ClauseDiffStatus.MODIFIED },
            penaltyChanges = penaltyChanges,
            paymentChanges = paymentChanges,
            obligationChanges = obligationChanges,
            diffs = diffs
        )
    }

    private fun normalize(s: String): String =
        s.lowercase().replace(Regex("""\s+"""), " ").trim()

    private fun tokenSet(s: String): Set<String> =
        Regex("""[\p{L}\p{N}-]+""").findAll(s.lowercase()).map { it.value }.filter { it.length >= 2 }.toSet()

    private fun jaccard(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val inter = a.intersect(b).size.toDouble()
        val union = a.union(b).size.toDouble()
        return if (union == 0.0) 0.0 else inter / union
    }

    private fun inferCategory(text: String): String {
        val lower = text.lowercase()
        return when {
            lower.contains("penalty") || lower.contains("late fee") || lower.contains("liquidated") || lower.contains("forfeit") -> "Penalties"
            lower.contains("payment") || lower.contains("invoice") || lower.contains("retainer") || lower.contains("fee") -> "Financial"
            lower.contains("terminat") || lower.contains("notice") -> "Termination"
            lower.contains("liabilit") || lower.contains("indemnif") -> "Liability"
            lower.contains("confidential") || lower.contains("privacy") -> "Privacy"
            lower.contains("intellectual property") || lower.contains("copyright") -> "IP Rights"
            lower.contains("jurisdiction") || lower.contains("arbitration") || lower.contains("governing law") -> "Jurisdiction"
            else -> "Obligation"
        }
    }

    private fun inferSegmentRisk(text: String): RiskLevel {
        val lower = text.lowercase()
        return when {
            lower.contains("unlimited") || lower.contains("without prior notice") || lower.contains("immediate termination") || lower.contains("forfeit") || lower.contains("sole discretion") -> RiskLevel.HIGH
            lower.contains("penalty") || lower.contains("indemnif") || lower.contains("auto-renew") || lower.contains("non-compete") || lower.contains("terminate") -> RiskLevel.MEDIUM
            else -> RiskLevel.LOW
        }
    }
}
