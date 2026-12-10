package com.example.security

import java.security.SecureRandom
import java.util.Arrays

object RecoveryManager {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567" // Standard Base32 (RFC 4648)

    /**
     * Generates a 32-byte random recovery key using SecureRandom.
     */
    fun generateRecoveryKeyBytes(): ByteArray {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return bytes
    }

    /**
     * Encodes 32 bytes into Base32 string grouped in blocks of 4 separated by hyphens (e.g., ABCD-EFGH-IJKL-...).
     */
    fun bytesToBase32Formatted(bytes: ByteArray): String {
        val sb = StringBuilder()
        var buffer = 0
        var bitsLeft = 0
        
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xFF)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                val index = (buffer shr bitsLeft) and 0x1F
                sb.append(ALPHABET[index])
            }
        }
        if (bitsLeft > 0) {
            val index = (buffer shl (5 - bitsLeft)) and 0x1F
            sb.append(ALPHABET[index])
        }

        val raw = sb.toString()
        val formatted = StringBuilder()
        for (i in raw.indices) {
            if (i > 0 && i % 4 == 0) {
                formatted.append('-')
            }
            formatted.append(raw[i])
        }
        return formatted.toString()
    }

    /**
     * Parses a Base32 formatted recovery key string back into raw 32 bytes.
     */
    fun parseBase32ToBytes(formattedKey: String): ByteArray {
        val clean = formattedKey.replace("-", "").uppercase()
        val bitString = StringBuilder()
        for (c in clean) {
            val valIndex = ALPHABET.indexOf(c)
            if (valIndex < 0) throw IllegalArgumentException("Invalid Base32 character: $c")
            val bits = valIndex.toString(2).padStart(5, '0')
            bitString.append(bits)
        }

        val byteList = mutableListOf<Byte>()
        var i = 0
        while (i + 8 <= bitString.length) {
            val byteStr = bitString.substring(i, i + 8)
            byteList.add(byteStr.toInt(2).toByte())
            i += 8
        }
        return byteList.toByteArray()
    }

    /**
     * Picks 4 random character positions from the unformatted key string for confirmation challenge.
     * Returns list of Pairs (1-based index, expected character).
     */
    fun generateConfirmationChallenge(formattedKey: String): List<Pair<Int, Char>> {
        val clean = formattedKey.replace("-", "")
        val random = SecureRandom()
        val indices = mutableSetOf<Int>()
        while (indices.size < 4 && indices.size < clean.length) {
            indices.add(random.nextInt(clean.length))
        }
        return indices.sorted().map { idx ->
            Pair(idx + 1, clean[idx])
        }
    }
}
