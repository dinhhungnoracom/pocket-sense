package com.kotlin_compose_minimal

import com.funkatronics.encoders.Base58

private const val SOLANA_SIGNATURE_SIZE = 64

// MWA returns the message followed by its signature. Some wallets return only the signature.
internal fun encodeDetachedMessageSignature(message: ByteArray, signedPayload: ByteArray): String {
    if (signedPayload.size == SOLANA_SIGNATURE_SIZE) return Base58.encodeToString(signedPayload)

    val signatureOffset = signedPayload.size - SOLANA_SIGNATURE_SIZE
    check(signatureOffset == message.size &&
        signedPayload.copyOfRange(0, signatureOffset).contentEquals(message)
    ) { "The wallet returned a different signed message." }

    return Base58.encodeToString(signedPayload.copyOfRange(signatureOffset, signedPayload.size))
}
