package com.example.domain.util

import com.example.domain.model.ClauseRecommendation
import com.example.domain.model.MissingClause
import com.example.domain.model.RiskClause
import com.example.domain.model.RiskLevel

/**
 * Plain-language missing clause detector and clause wording recommender.
 * Separates Problem / Why it matters / What to do so non-lawyers understand every risk clearly.
 */
object ClauseRecommendationEngine {

    private data class ExpectedProtection(
        val id: String,
        val title: String,
        val category: String,
        val importance: RiskLevel,
        val detectionPatterns: List<String>,
        val problem: String,
        val whyItMatters: String,
        val actionToTake: String,
        val suggestedWording: String
    )

    private val essentialProtections = listOf(
        ExpectedProtection(
            id = "missing_liability_cap",
            title = "Liability Cap Missing",
            category = "Liability",
            importance = RiskLevel.HIGH,
            detectionPatterns = listOf("shall not exceed", "liability cap", "limited to", "aggregate liability", "capped at"),
            problem = "The contract does not state a maximum rupee or percentage limit on financial liability.",
            whyItMatters = "Without a cap, a single mistake or dispute could leave you exposed to claims far larger than the value of the contract.",
            actionToTake = "Ask to add an aggregate liability cap (for example, 12 months of fees paid) and exclude indirect losses.",
            suggestedWording = "Except for breaches of confidentiality or willful misconduct, either party's total aggregate liability arising out of this Agreement shall not exceed the total fees paid or payable in the twelve (12) months preceding the claim."
        ),
        ExpectedProtection(
            id = "missing_termination_notice",
            title = "Mutual Termination Notice Missing",
            category = "Termination",
            importance = RiskLevel.HIGH,
            detectionPatterns = listOf("days written notice", "days' written notice", "days prior written notice", "notice to terminate", "terminate this agreement"),
            problem = "No clear advance written notice window is specified for ending the agreement.",
            whyItMatters = "Unclear exit rules can trap you in an unwanted contract or let the other side walk away abruptly without settlement.",
            actionToTake = "Insert a balanced 30-to-60 day written notice period and confirm payment for completed work.",
            suggestedWording = "Either party may terminate this Agreement for convenience by providing at least thirty (30) days' prior written notice to the other party. Client shall settle all undisputed invoices for work performed up to the effective termination date."
        ),
        ExpectedProtection(
            id = "missing_cure_period",
            title = "Breach Cure Period Missing",
            category = "Termination",
            importance = RiskLevel.MEDIUM,
            detectionPatterns = listOf("cure period", "days to cure", "remedy the breach", "within 10 days", "within 15 days", "written notice of breach"),
            problem = "There is no grace period allowing you to fix an accidental mistake before penalties or termination take effect.",
            whyItMatters = "Even a small administrative delay could be treated as an immediate default.",
            actionToTake = "Request a 10-to-15 business day written cure period for curable issues.",
            suggestedWording = "In the event of a material breach, the non-breaching party shall issue written notice describing the breach in reasonable detail, and the receiving party shall have fifteen (15) business days from receipt to cure such breach before termination or penalties apply."
        ),
        ExpectedProtection(
            id = "missing_governing_law",
            title = "Governing Law & Dispute Venue Missing",
            category = "Jurisdiction",
            importance = RiskLevel.MEDIUM,
            detectionPatterns = listOf("governing law", "jurisdiction", "courts of", "arbitration", "dispute resolution"),
            problem = "The document does not clearly state which state/country's laws apply or where disputes will be resolved.",
            whyItMatters = "If a disagreement occurs, both sides can waste months and extra legal fees arguing over which court can hear the case.",
            actionToTake = "Specify governing law and a mutually convenient city for courts or arbitration.",
            suggestedWording = "This Agreement shall be governed by and construed in accordance with the laws of India. Any dispute not resolved amicably within fifteen (15) days shall be referred to arbitration in [City] under the Arbitration and Conciliation Act, 1996."
        ),
        ExpectedProtection(
            id = "missing_confidentiality_carveout",
            title = "Confidentiality & Exceptions Missing",
            category = "Privacy",
            importance = RiskLevel.MEDIUM,
            detectionPatterns = listOf("confidential", "non-disclosure", "proprietary information", "public domain", "compelled by law"),
            problem = "The document lacks clear confidentiality terms or standard exclusions for public or legally required disclosures.",
            whyItMatters = "Your sensitive business or personal data could remain unprotected, or overly broad NDA wording could block routine lawful disclosures.",
            actionToTake = "Add balanced confidentiality protection with public-domain and legal-requirement exceptions.",
            suggestedWording = "Confidential Information shall exclude information that becomes publicly available without breach, was already known to the receiving party, or is required to be disclosed by law or court order upon prompt notice."
        ),
        ExpectedProtection(
            id = "missing_force_majeure",
            title = "Force Majeure Protection Missing",
            category = "Obligation",
            importance = RiskLevel.LOW,
            detectionPatterns = listOf("force majeure", "act of god", "beyond reasonable control", "natural disaster"),
            problem = "There is no Force Majeure clause excusing delays caused by emergencies beyond either party's control.",
            whyItMatters = "Natural disasters, power/internet outages, or government restrictions could trigger unfair late penalties.",
            actionToTake = "Include standard Force Majeure protection pausing performance deadlines during major disruptions.",
            suggestedWording = "Neither party shall be liable for failure or delay in performing its obligations to the extent caused by events beyond its reasonable control, including natural disasters, government orders, or widespread utility disruptions, provided prompt notice is given."
        )
    )

    fun detectMissingClauses(documentText: String, documentType: String? = null): List<MissingClause> {
        if (documentText.isBlank()) return emptyList()
        val validation = LegalDocumentValidator.validate(documentText, "")
        if (!validation.isValidLegal) return emptyList()

        val wordCount = Regex("""[\p{L}\p{N}]+""").findAll(documentText).count()
        if (wordCount < 15) return emptyList()

        val resolvedType = (documentType ?: validation.documentType).lowercase()
        val lower = documentText.lowercase()
        return essentialProtections
            .filter { protection ->
                when {
                    resolvedType.contains("nda") || resolvedType.contains("confidentiality") ->
                        protection.id in setOf(
                            "missing_liability_cap",
                            "missing_termination_notice",
                            "missing_governing_law",
                            "missing_confidentiality_carveout"
                        )
                    else -> true
                }
            }
            .mapNotNull { protection ->
                val present = protection.detectionPatterns.any { lower.contains(it) }
                if (present) {
                    null
                } else {
                    MissingClause(
                        id = protection.id,
                        title = protection.title,
                        category = protection.category,
                        importance = protection.importance,
                        problem = protection.problem,
                        whyItMatters = protection.whyItMatters,
                        actionToTake = protection.actionToTake,
                        suggestedWording = protection.suggestedWording
                    )
                }
            }
    }

    fun recommendForClause(clause: RiskClause): ClauseRecommendation {
        val cat = clause.category.lowercase()
        val excerptLower = clause.clauseExcerpt.lowercase()
        return when {
            cat.contains("liability") || excerptLower.contains("unlimited") || excerptLower.contains("indemnif") ->
                ClauseRecommendation(
                    title = "Cap Liability & Mutualize Indemnity",
                    issueSummary = "This clause exposes one side to uncapped or one-sided financial claims.",
                    alternativeWording = "Each party's aggregate liability under this Agreement shall not exceed the fees paid in the prior twelve (12) months, and neither party shall be liable for indirect or consequential damages.",
                    whyHelpful = "Caps worst-case financial exposure to a predictable contract multiple and removes indirect damage surprises."
                )

            cat.contains("termination") || excerptLower.contains("immediate") || excerptLower.contains("without prior notice") ->
                ClauseRecommendation(
                    title = "Balanced Notice & Cure Rights",
                    issueSummary = "Unilateral or zero-notice cancellation creates sudden income or service disruption.",
                    alternativeWording = "Either party may terminate for convenience with thirty (30) days' written notice, or for material breach uncured after fifteen (15) days' written notice, with payment due for accepted deliverables.",
                    whyHelpful = "Ensures advance warning, a fair chance to fix mistakes, and payment for work already done."
                )

            cat.contains("penalt") || excerptLower.contains("penalty") || excerptLower.contains("forfeit") ->
                ClauseRecommendation(
                    title = "Cap Late Fees & Add Grace Window",
                    issueSummary = "Open-ended penalties or immediate forfeiture can multiply small delays into heavy costs.",
                    alternativeWording = "Late undisputed payments remaining unpaid ten (10) business days after written reminder may accrue simple interest at 1% per month, capped at 5% of the overdue invoice amount.",
                    whyHelpful = "Protects against accidental billing delays and caps total late charges reasonably."
                )

            cat.contains("ip") || excerptLower.contains("intellectual property") || excerptLower.contains("work made for hire") ->
                ClauseRecommendation(
                    title = "Retain Background IP & Condition Transfer on Payment",
                    issueSummary = "Broad IP assignment may accidentally transfer pre-existing tools or assign ownership before you get paid.",
                    alternativeWording = "Upon receipt of full payment, Provider assigns rights in custom deliverables created exclusively under this Agreement, while retaining all ownership in Provider's pre-existing background tools and libraries.",
                    whyHelpful = "Safeguards your reusable templates/code and links final IP transfer to payment settlement."
                )

            cat.contains("renewal") || cat.contains("deadline") || excerptLower.contains("auto-renew") ->
                ClauseRecommendation(
                    title = "Add Renewal Reminder & Opt-Out Window",
                    issueSummary = "Silent automatic renewal can lock you into another billing cycle unintentionally.",
                    alternativeWording = "This Agreement shall renew only upon mutual written confirmation, or if set to auto-renew, Provider shall send a renewal reminder at least thirty (30) days before the cancellation cutoff date.",
                    whyHelpful = "Prevents accidental lock-ins and ensures timely reminder before commitment extends."
                )

            cat.contains("restrictive") || excerptLower.contains("non-compete") || excerptLower.contains("exclusiv") ->
                ClauseRecommendation(
                    title = "Limit Non-Compete to Direct Term Conflicts",
                    issueSummary = "Overbroad non-compete or exclusivity wording can restrict unrelated future clients or projects.",
                    alternativeWording = "During the active Term only, Provider shall not deploy Client's Confidential Information for any directly competing deliverable; no restriction applies after expiration or to unrelated clients.",
                    whyHelpful = "Protects client confidentiality without blocking legitimate future business opportunities."
                )

            cat.contains("privacy") || excerptLower.contains("confidential") ->
                ClauseRecommendation(
                    title = "Define Confidentiality Duration & Exceptions",
                    issueSummary = "Perpetual NDA obligations without exceptions can create ongoing compliance risk.",
                    alternativeWording = "Confidentiality obligations shall survive for three (3) years from disclosure and shall not apply to public information, independently developed materials, or legally required disclosures.",
                    whyHelpful = "Sets a practical sunset timeframe and protects routine lawful disclosures."
                )

            else ->
                ClauseRecommendation(
                    title = "Clarify Deliverable Acceptance & Timeline",
                    issueSummary = "Vague or broad obligations can cause disagreements over scope or completion dates.",
                    alternativeWording = "Deliverables shall be reviewed within ten (10) business days of submission and deemed accepted unless specific written defects are identified within that window.",
                    whyHelpful = "Adds objective acceptance timelines and reduces scope creep."
                )
        }
    }

    /**
     * Produces structured 3-part plain-language explanations for UI rendering:
     * 1. What is the problem?
     * 2. Why does it matter?
     * 3. What should you check or do?
     */
    fun toPlainLanguageBreakdown(clause: RiskClause): Triple<String, String, String> {
        val cat = clause.category.lowercase()
        val lower = clause.clauseExcerpt.lowercase()
        val problem = when {
            cat.contains("liability") && (lower.contains("unlimited") || lower.contains("uncapped") || lower.contains("all claims")) ->
                "This clause has no upper financial limit on how much you might have to pay if a claim arises."
            cat.contains("liability") ->
                "This clause shifts legal or financial responsibility for claims onto one party."
            cat.contains("termination") && (lower.contains("without prior notice") || lower.contains("immediate") || lower.contains("sole discretion")) ->
                "The other party can cancel this agreement immediately or without giving advance notice."
            cat.contains("termination") ->
                "This section sets the rules and notice days required to end the agreement."
            cat.contains("penalt") ->
                "Financial penalties, late fees, or forfeiture apply if deadlines or payments slip."
            cat.contains("ip") ->
                "Ownership rights to work, code, or creative deliverables are transferred under broad terms."
            cat.contains("deadline") || cat.contains("renewal") ->
                "This clause sets strict deadlines or automatic renewal commitments."
            cat.contains("restrictive") ->
                "This restricts working with competing businesses or similar clients."
            cat.contains("financial") ->
                "This defines payment amounts, billing timelines, or refund conditions."
            cat.contains("privacy") ->
                "This governs how sensitive, proprietary, or personal data must be kept secret."
            cat.contains("jurisdiction") ->
                "This selects which city's courts or arbitration rules decide any dispute."
            else -> clause.explanation
        }

        val whyItMatters = when (clause.riskLevel) {
            RiskLevel.HIGH -> "High financial or operational impact: if something goes wrong, you could face unexpected losses, abrupt termination, or blocked rights."
            RiskLevel.MEDIUM -> "Moderate risk: strict timelines or one-sided terms could cost extra fees or limit your flexibility later."
            RiskLevel.LOW -> "Standard term to keep track of so you meet your deadlines and protect your routine rights."
        }

        val whatToDo = clause.recommendation
        return Triple(problem, whyItMatters, whatToDo)
    }
}
