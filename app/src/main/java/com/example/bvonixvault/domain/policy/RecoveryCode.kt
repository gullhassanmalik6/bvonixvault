package com.example.bvonixvault.domain.policy

import com.example.bvonixvault.core.security.SecureBytes

/**
 * The recovery key: 25 random characters from a 32-letter alphabet (125 bits), shown as five
 * groups of five. The alphabet leaves out 0, O, 1 and I so a code written on paper can be read
 * back without guessing. It is random, not chosen by the user, which is why it can stand in for
 * a forgotten password. Questions with personal answers can't.
 */
object RecoveryCode {
    private const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    const val LENGTH = 25
    private const val GROUP = 5

    /** A new code in its plain form, with no dashes. 32 divides 256, so every character is equally likely. */
    fun generate(): CharArray {
        val bytes = SecureBytes.next(LENGTH)
        val code = CharArray(LENGTH) { ALPHABET[(bytes[it].toInt() and 0xFF) % ALPHABET.length] }
        bytes.fill(0)
        return code
    }

    /** The code as people read and write it: ABCDE-FGHJK-... */
    fun display(code: CharArray): String =
        code.concatToString().chunked(GROUP).joinToString("-")

    /**
     * Turns what a person typed into the plain code, ignoring case, spaces and dashes.
     * Returns null if it isn't a well-formed code.
     */
    fun normalize(input: String): CharArray? {
        val cleaned = input.uppercase().filter { it != '-' && !it.isWhitespace() }
        if (cleaned.length != LENGTH || cleaned.any { it !in ALPHABET }) return null
        return cleaned.toCharArray()
    }
}
