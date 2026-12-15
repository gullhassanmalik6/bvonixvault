package com.example.bvonixvault.core.security

/**
 * Clears a byte array in place.
 *
 * The JVM and Android runtime may already have copied the contents. Wiping
 * reduces the time secrets remain in this array. It is not a guarantee that
 * every copy is gone.
 */
fun ByteArray.wipe() {
    fill(0)
}

fun CharArray.wipe() {
    fill('\u0000')
}
