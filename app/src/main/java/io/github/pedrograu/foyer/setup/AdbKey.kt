package io.github.pedrograu.foyer.setup

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAKeyGenParameterSpec
import java.util.Base64

class AdbKey private constructor(private val pair: KeyPair) {

    val publicKey: RSAPublicKey get() = pair.public as RSAPublicKey

    // adbd checks the token as if it were a SHA-1 digest.
    fun sign(token: ByteArray): ByteArray = Signature.getInstance("NONEwithRSA").run {
        initSign(pair.private)
        update(SHA1_DIGEST_INFO)
        update(token)
        sign()
    }

    fun publicKeyPayload(name: String = "foyer@tv"): ByteArray =
        (Base64.getEncoder().encodeToString(encodePublicKey(publicKey)) + " $name\u0000").toByteArray()

    companion object {
        private const val BITS = 2048
        private const val WORDS = BITS / 32
        private val SHA1_DIGEST_INFO = byteArrayOf(
            0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14,
        )

        fun generate(): AdbKey = AdbKey(
            KeyPairGenerator.getInstance("RSA").apply { initialize(RSAKeyGenParameterSpec(BITS, RSAKeyGenParameterSpec.F4)) }.generateKeyPair(),
        )

        // Android's own RSA key layout (android_pubkey_encode): little-endian words.
        internal fun encodePublicKey(key: RSAPublicKey): ByteArray {
            val n = key.modulus
            val r32 = BigInteger.ONE.shiftLeft(32)
            val n0inv = r32.subtract(n.mod(r32).modInverse(r32))
            val rr = BigInteger.ONE.shiftLeft(BITS * 2).mod(n)
            return ByteBuffer.allocate(4 + 4 + BITS / 8 * 2 + 4).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(WORDS)
                putInt(n0inv.toInt())
                put(littleEndian(n))
                put(littleEndian(rr))
                putInt(key.publicExponent.toInt())
            }.array()
        }

        private fun littleEndian(value: BigInteger): ByteArray {
            val bigEndian = value.toByteArray().takeLast(BITS / 8)
            return bigEndian.reversed().toByteArray() + ByteArray(BITS / 8 - bigEndian.size)
        }
    }
}
