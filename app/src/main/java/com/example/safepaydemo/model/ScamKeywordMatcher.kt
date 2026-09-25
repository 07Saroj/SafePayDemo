package com.example.safepaydemo.model

/**
 * Local Threat Cache & Scam Keyword Matcher.
 * Performs sub-millisecond keyword and regex pattern matching on live speech transcripts
 * to identify known vishing and social engineering scam indicators.
 */
object ScamKeywordMatcher {

    enum class Severity(val baseWeight: Float) {
        HIGH(0.85f),
        MEDIUM(0.55f),
        LOW(0.30f),
    }

    data class KeywordRule(
        val name: String,
        val pattern: Regex,
        val severity: Severity,
    )

    data class MatchResult(
        val matchedKeywords: List<String>,
        val hotlistRiskScore: Float,
        val highestSeverity: Severity?,
    )

    private val RULES = listOf(
        // High Severity Triggers (Direct financial / remote access threats)
        KeywordRule("OTP Request", Regex("(?i)\\b(otp|one\\s*time\\s*password|verification\\s*code)\\b"), Severity.HIGH),
        KeywordRule("UPI PIN / CVV", Regex("(?i)\\b(upi\\s*pin|cvv|card\\s*number|atm\\s*pin)\\b"), Severity.HIGH),
        KeywordRule("Remote Access Tool", Regex("(?i)\\b(anydesk|teamviewer|quicksupport|rustdesk|screen\\s*share|screen\\s*sharing)\\b"), Severity.HIGH),
        KeywordRule("APK Malware Link", Regex("(?i)\\b(apk|download\\s*app|install\\s*app|unknown\\s*link|sideload)\\b"), Severity.HIGH),

        // Medium Severity Triggers (Identity / Impersonation / Account threat)
        KeywordRule("KYC Expiry / Verification", Regex("(?i)\\b(kyc|kyc\\s*verification|kyc\\s*update|kyc\\s*expired?)\\b"), Severity.MEDIUM),
        KeywordRule("Identity Document", Regex("(?i)\\b(aadhaar|pan\\s*card|pan\\s*number)\\b"), Severity.MEDIUM),
        KeywordRule("Account Blocked", Regex("(?i)\\b(account\\s*block(ed)?|account\\s*suspend(ed)?|account\\s*freez(e|ed)|unauthorized\\s*transaction)\\b"), Severity.MEDIUM),
        KeywordRule("Bank Impersonation", Regex("(?i)\\b(customer\\s*care|bank\\s*official|refund\\s*department|electricity\\s*bill|lottery)\\b"), Severity.MEDIUM),

        // Low Severity Triggers (Urgency words)
        KeywordRule("Urgency / Pressure", Regex("(?i)\\b(immediately|urgent(ly)?|within\\s*\\d+\\s*minutes?|police|case\\s*filed)\\b"), Severity.LOW),
    )

    /**
     * Evaluates [text] against the local threat cache rules in sub-millisecond time.
     */
    fun evaluate(text: String): MatchResult {
        if (text.isBlank()) {
            return MatchResult(emptyList(), 0f, null)
        }

        val matches = mutableListOf<String>()
        var maxScore = 0f
        var highestSeverity: Severity? = null

        for (rule in RULES) {
            if (rule.pattern.containsMatchIn(text)) {
                matches.add(rule.name)
                if (rule.severity.baseWeight > maxScore) {
                    maxScore = rule.severity.baseWeight
                    highestSeverity = rule.severity
                }
            }
        }

        // Boost score slightly if multiple rules trigger together
        if (matches.size > 1) {
            maxScore = (maxScore + (matches.size - 1) * 0.08f).coerceAtMost(0.99f)
        }

        return MatchResult(
            matchedKeywords = matches.distinct(),
            hotlistRiskScore = maxScore,
            highestSeverity = highestSeverity,
        )
    }
}
