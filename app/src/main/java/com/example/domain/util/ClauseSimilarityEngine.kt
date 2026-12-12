package com.example.domain.util

import com.example.domain.model.DocumentAnalysis
import com.example.domain.model.SimilarClauseMatch
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Computes TF-IDF vector cosine similarity with legal synonym expansion across
 * all previously analyzed documents in the user's vault.
 */
object ClauseSimilarityEngine {

    private val synonymGroups = listOf(
        setOf("penalty", "penalties", "liquidated", "damages", "late fee", "fine", "surcharge", "forfeit", "forfeiture"),
        setOf("terminate", "termination", "cancel", "cancellation", "exit", "notice", "revoke"),
        setOf("liability", "liable", "indemnify", "indemnification", "indemnity", "hold harmless", "cap", "unlimited", "uncapped"),
        setOf("payment", "invoice", "fee", "fees", "retainer", "compensation", "billing", "net"),
        setOf("confidential", "confidentiality", "nda", "non-disclosure", "secret", "proprietary", "privacy"),
        setOf("jurisdiction", "governing law", "arbitration", "court", "courts", "venue", "dispute"),
        setOf("intellectual property", "ip", "copyright", "patent", "trademark", "work made for hire", "assignment"),
        setOf("renew", "renewal", "auto-renew", "evergreen", "lock-in", "expiry", "expire")
    )

    private val stopWords = setOf(
        "the", "and", "for", "with", "that", "this", "from", "into", "under", "shall", "must",
        "will", "may", "any", "all", "are", "was", "have", "has", "not", "but", "such", "other",
        "party", "parties", "agreement", "contract", "clause", "section"
    )

    fun findSimilarClauses(
        query: String,
        documents: List<DocumentAnalysis>,
        excludeDocumentId: Long? = null,
        minSimilarityPercent: Int = 12
    ): List<SimilarClauseMatch> {
        val cleanQuery = query.trim()
        if (cleanQuery.length < 3) return emptyList()

        val candidatePairs = documents
            .filter { excludeDocumentId == null || it.id != excludeDocumentId }
            .flatMap { doc -> doc.clauses.map { clause -> doc to clause } }

        if (candidatePairs.isEmpty()) return emptyList()

        val queryTokens = expandSynonyms(tokenize(cleanQuery))
        val docTokenLists = candidatePairs.map { (_, clause) ->
            expandSynonyms(tokenize("${clause.clauseTitle} ${clause.category} ${clause.clauseExcerpt}"))
        }

        val allDocs = docTokenLists + listOf(queryTokens)
        val totalDocs = allDocs.size.toDouble()

        val vocab = allDocs.flatten().distinct()
        val idf = vocab.associateWith { term ->
            val df = allDocs.count { term in it }.coerceAtLeast(1)
            ln((totalDocs + 1.0) / df.toDouble()) + 1.0
        }

        val queryVec = toTfIdfVector(queryTokens, idf)

        return candidatePairs.mapIndexedNotNull { index, (doc, clause) ->
            val clauseTokens = docTokenLists[index]
            val clauseVec = toTfIdfVector(clauseTokens, idf)
            val sim = cosineSimilarity(queryVec, clauseVec)
            val percent = (sim * 100.0).roundToInt().coerceIn(0, 99)
            if (percent >= minSimilarityPercent) {
                val matched = queryTokens.intersect(clauseTokens.toSet())
                    .filter { it.length >= 3 }
                    .distinct()
                    .take(5)
                SimilarClauseMatch(
                    documentId = doc.id,
                    documentName = doc.fileName,
                    clause = clause,
                    similarityPercent = percent,
                    matchedTerms = matched
                )
            } else {
                null
            }
        }
            .sortedByDescending { it.similarityPercent }
            .take(25)
    }

    private fun tokenize(text: String): List<String> =
        Regex("""[\p{L}\p{N}-]+""")
            .findAll(text.lowercase())
            .map { it.value }
            .filter { it.length >= 2 && it !in stopWords }
            .toList()

    private fun expandSynonyms(tokens: List<String>): List<String> {
        val expanded = tokens.toMutableList()
        for (tok in tokens) {
            for (group in synonymGroups) {
                if (group.any { it == tok || it.contains(tok) && tok.length >= 4 }) {
                    // Add canonical group anchor terms with single-word tokens
                    expanded += group.filter { !it.contains(" ") }
                }
            }
        }
        return expanded
    }

    private fun toTfIdfVector(tokens: List<String>, idf: Map<String, Double>): Map<String, Double> {
        if (tokens.isEmpty()) return emptyMap()
        val counts = tokens.groupingBy { it }.eachCount()
        val maxFreq = counts.values.maxOrNull()?.toDouble() ?: 1.0
        return counts.mapValues { (term, count) ->
            val tf = 0.5 + 0.5 * (count.toDouble() / maxFreq)
            tf * (idf[term] ?: 1.0)
        }
    }

    private fun cosineSimilarity(a: Map<String, Double>, b: Map<String, Double>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        var dot = 0.0
        for ((k, va) in a) {
            val vb = b[k] ?: continue
            dot += va * vb
        }
        val normA = sqrt(a.values.sumOf { it * it })
        val normB = sqrt(b.values.sumOf { it * it })
        if (normA == 0.0 || normB == 0.0) return 0.0
        return (dot / (normA * normB)).coerceIn(0.0, 1.0)
    }
}
