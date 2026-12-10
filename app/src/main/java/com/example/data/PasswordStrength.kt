package com.example.data

import com.example.R

data class PasswordStrengthResult(
    val score: Int, // 0 to 4
    val labelKey: Int, // R.string resource ID
    val colorHex: String
)

object PasswordStrength {
    fun evaluate(password: String, title: String = "", username: String = ""): PasswordStrengthResult {
        if (password.isEmpty()) {
            return PasswordStrengthResult(0, R.string.strength_weak, "#F44336")
        }

        var score = 0
        val len = password.length

        // Length checks
        if (len >= 8) score++
        if (len >= 12) score++
        if (len >= 16) score++

        // Variety checks
        val hasUpper = password.any { it.isUpperCase() }
        val hasLower = password.any { it.isLowerCase() }
        val hasDigit = password.any { it.isDigit() }
        val hasSymbol = password.any { !it.isLetterOrDigit() }

        val varietyCount = listOf(hasUpper, hasLower, hasDigit, hasSymbol).count { it }
        if (varietyCount >= 3) score++

        // Penalty for common patterns or containing title/username
        val lowerPass = password.lowercase()
        if (title.isNotEmpty() && lowerPass.contains(title.lowercase())) {
            score = maxOf(0, score - 1)
        }
        if (username.isNotEmpty() && lowerPass.contains(username.lowercase())) {
            score = maxOf(0, score - 1)
        }
        if (listOf("123", "abc", "password", "qwerty", "1111").any { lowerPass.contains(it) }) {
            score = maxOf(0, score - 1)
        }

        val clampedScore = score.coerceIn(0, 4)
        return when {
            clampedScore <= 1 -> PasswordStrengthResult(clampedScore, R.string.strength_weak, "#F44336") // Red
            clampedScore == 2 || clampedScore == 3 -> PasswordStrengthResult(clampedScore, R.string.strength_medium, "#FF9800") // Orange
            else -> PasswordStrengthResult(clampedScore, R.string.strength_strong, "#4CAF50") // Green
        }
    }
}
