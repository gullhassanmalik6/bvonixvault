package com.example.bvonixvault.ui.components

import com.example.bvonixvault.domain.model.PasswordRejection

/** Plain-language reason a master password or backup passphrase was not accepted. */
fun PasswordRejection.userMessage(): String = when (this) {
    PasswordRejection.TooShort -> "Use at least 12 characters."
    PasswordRejection.TooLong -> "Use 128 characters or fewer."
    PasswordRejection.TooRepetitive -> "Do not use a single repeated character."
    PasswordRejection.Blocklisted -> "That is too common to protect your data."
    PasswordRejection.ConfirmationMismatch -> "The two entries do not match."
}
