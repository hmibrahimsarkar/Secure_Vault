package com.example.data

import java.security.SecureRandom

object PasswordGenerator {
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ" // without I, O
    private const val LOWER = "abcdefghijkmnpqrstuvwxyz" // without l, o
    private const val NUMBERS = "23456789" // without 0, 1
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{}|;:,.<>?"
    private const val AMBIGUOUS = "0O1lI|"

    fun generate(
        length: Int = 16,
        useUpper: Boolean = true,
        useLower: Boolean = true,
        useNumbers: Boolean = true,
        useSymbols: Boolean = true,
        avoidAmbiguous: Boolean = false
    ): String {
        var charPool = ""
        val requiredChars = mutableListOf<Char>()
        val secureRandom = SecureRandom()

        val upperChars = if (avoidAmbiguous) UPPER else "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        val lowerChars = if (avoidAmbiguous) LOWER else "abcdefghijklmnopqrstuvwxyz"
        val numChars = if (avoidAmbiguous) NUMBERS else "0123456789"
        val symbolChars = SYMBOLS

        if (useUpper) {
            charPool += upperChars
            requiredChars.add(upperChars[secureRandom.nextInt(upperChars.length)])
        }
        if (useLower) {
            charPool += lowerChars
            requiredChars.add(lowerChars[secureRandom.nextInt(lowerChars.length)])
        }
        if (useNumbers) {
            charPool += numChars
            requiredChars.add(numChars[secureRandom.nextInt(numChars.length)])
        }
        if (useSymbols) {
            charPool += symbolChars
            requiredChars.add(symbolChars[secureRandom.nextInt(symbolChars.length)])
        }

        if (charPool.isEmpty()) {
            charPool = lowerChars
            requiredChars.add(lowerChars[secureRandom.nextInt(lowerChars.length)])
        }

        val passwordChars = mutableListOf<Char>()
        passwordChars.addAll(requiredChars)

        while (passwordChars.size < length) {
            val idx = secureRandom.nextInt(charPool.length)
            passwordChars.add(charPool[idx])
        }

        passwordChars.shuffle(secureRandom)
        return passwordChars.joinToString("")
    }
}
