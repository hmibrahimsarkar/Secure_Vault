package com.example.data

import java.security.MessageDigest
import java.time.Instant
import java.time.temporal.ChronoUnit

data class SecurityIssue(
    val entryId: String,
    val entryTitle: String,
    val issueType: IssueType
)

enum class IssueType {
    WEAK, REUSED, OLD
}

object HealthReport {
    fun analyze(entries: List<PasswordEntry>): List<SecurityIssue> {
        val issues = mutableListOf<SecurityIssue>()
        val hashCounts = mutableMapOf<String, MutableList<String>>() // hash -> list of entryIds
        val now = Instant.now()

        for (entry in entries) {
            // 1. Weak check
            val strength = PasswordStrength.evaluate(entry.password, entry.title, entry.username)
            if (strength.score < 2) {
                issues.add(SecurityIssue(entry.id, entry.title, IssueType.WEAK))
            }

            // 2. Reused check via SHA-256
            val hash = sha256(entry.password)
            hashCounts.getOrPut(hash) { mutableListOf() }.add(entry.id)

            // 3. Old password check (> 180 days)
            try {
                if (entry.passwordUpdatedAt.isNotEmpty()) {
                    val updatedInstant = Instant.parse(entry.passwordUpdatedAt)
                    val days = ChronoUnit.DAYS.between(updatedInstant, now)
                    if (days > 180) {
                        issues.add(SecurityIssue(entry.id, entry.title, IssueType.OLD))
                    }
                }
            } catch (e: Exception) {
                // fallback if parse fails
            }
        }

        // Add reused issues
        for ((_, ids) in hashCounts) {
            if (ids.size > 1) {
                for (id in ids) {
                    val entry = entries.find { it.id == id }
                    if (entry != null && issues.none { it.entryId == id && it.issueType == IssueType.REUSED }) {
                        issues.add(SecurityIssue(entry.id, entry.title, IssueType.REUSED))
                    }
                }
            }
        }

        return issues
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
