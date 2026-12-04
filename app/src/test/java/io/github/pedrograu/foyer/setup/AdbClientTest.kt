package io.github.pedrograu.foyer.setup

import io.github.pedrograu.foyer.home.HomeButtonSetting
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.security.spec.RSAPublicKeySpec
import java.util.Base64
import kotlin.concurrent.thread
import kotlin.random.Random

class AdbClientTest {

    private val key = AdbKey.generate()

    @Test
    fun encodesThePublicKeyTheWayAdbdReadsIt() {
        val encoded = AdbKey.encodePublicKey(key.publicKey)
        val fields = ByteBuffer.wrap(encoded).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(524, encoded.size)
        assertEquals(64, fields.int)
        val n0inv = fields.int.toLong() and 0xffffffffL
        val n = key.publicKey.modulus
        assertEquals(BigInteger.ONE.shiftLeft(32).subtract(BigInteger.ONE), n.mod(BigInteger.ONE.shiftLeft(32)).multiply(BigInteger.valueOf(n0inv)).mod(BigInteger.ONE.shiftLeft(32)))
        assertEquals(n, decodePublicKey(encoded).modulus)
        assertEquals(BigInteger.ONE.shiftLeft(4096).mod(n), littleEndian(encoded.copyOfRange(264, 520)))
        assertEquals(65537, ByteBuffer.wrap(encoded, 520, 4).order(ByteOrder.LITTLE_ENDIAN).int)
    }

    @Test
    fun aNewKeyAsksTheUserThenRunsCommands() {
        val tv = FakeAdbd(knownKeys = mutableListOf(), userAllows = true)
        var prompted = false
        val output = tv.session { client ->
            client.connect { prompted = true }
            client.shell("appops set foyer SYSTEM_ALERT_WINDOW allow") + "|" + client.shell("cmd role x")
        }
        assertTrue(prompted)
        assertEquals("ran: appops set foyer SYSTEM_ALERT_WINDOW allow|ran: cmd role x", output)
        assertEquals(listOf("appops set foyer SYSTEM_ALERT_WINDOW allow", "cmd role x"), tv.commands)
    }

    @Test
    fun aKnownKeyGetsInWithoutAsking() {
        val tv = FakeAdbd(knownKeys = mutableListOf(key.publicKey.modulus), userAllows = false)
        var prompted = false
        tv.session { client -> client.connect { prompted = true } }
        assertFalse(prompted)
    }

    @Test(expected = AdbNeedsPairing::class)
    fun aTvThatWantsPairingIsReported() {
        FakeAdbd(mutableListOf(), userAllows = false, wantsTls = true).session { client -> client.connect { } }
    }

    @Test
    fun messagesRoundTrip() {
        val message = AdbMessage(AdbMessage.WRTE, 3, 7, "hello".toByteArray())
        val read = AdbMessage.read(DataInputStream(message.encode().inputStream()))
        assertEquals(AdbMessage.WRTE, read.command)
        assertEquals(3, read.arg0)
        assertEquals(7, read.arg1)
        assertArrayEquals("hello".toByteArray(), read.data)
    }

    @Test
    fun theSetupPlanRunsOnlyWhatsMissingAndTheRestartingStepLast() {
        val nothing = SetupStatus(homeRole = false, opensFoyer = false, overlay = false, installs = false)
        assertEquals(
            listOf(
                "appops set p SYSTEM_ALERT_WINDOW allow",
                "cmd role add-role-holder --user 0 android.app.role.HOME p",
                "settings put secure enabled_accessibility_services 'com.other/.Reader:${HomeButtonSetting.SERVICE}'",
                "settings put secure accessibility_enabled 1",
                "appops set p REQUEST_INSTALL_PACKAGES allow",
            ),
            SetupPlan.commands("p", 30, nothing, "com.other/.Reader"),
        )
        assertEquals(4, SetupPlan.commands("p", 28, nothing, null).size)
        val buttonOnAndroid14 = SetupPlan.commands("p", 34, nothing, null)
        assertEquals(
            "appops set p ACCESS_RESTRICTED_SETTINGS allow",
            buttonOnAndroid14[buttonOnAndroid14.indexOfFirst { "enabled_accessibility_services" in it } - 1],
        )
        val roleWorked = nothing.copy(homeRole = true, opensFoyer = true, overlay = true, installs = true)
        assertEquals(emptyList<String>(), SetupPlan.commands("p", 30, roleWorked, null))
        val buttonOn = nothing.copy(homeRole = true, homeButton = true, overlay = true, installs = true)
        assertEquals(emptyList<String>(), SetupPlan.commands("p", 30, buttonOn, null))
        assertTrue(buttonOn.complete)
        assertFalse(nothing.copy(homeRole = true, overlay = true, installs = true).complete)
        assertFalse(SetupPlan.failed(""))
        assertTrue(SetupPlan.failed("Exception occurred while executing 'add-role-holder'"))
    }

    private inner class FakeAdbd(
        private val knownKeys: MutableList<BigInteger>,
        private val userAllows: Boolean,
        private val wantsTls: Boolean = false,
    ) {
        val commands = mutableListOf<String>()

        fun <T> session(block: (AdbClient) -> T): T {
            val toTv = PipedOutputStream()
            val tvIn = DataInputStream(PipedInputStream(toTv, 1 shl 16))
            val fromTv = PipedOutputStream()
            val clientIn = PipedInputStream(fromTv, 1 shl 16)
            val server = thread { runCatching { serve(tvIn, fromTv) } }
            try {
                return block(AdbClient(clientIn, toTv, key))
            } finally {
                toTv.close()
                server.join(5_000)
            }
        }

        private fun serve(input: DataInputStream, out: OutputStream) {
            fun send(command: Int, arg0: Int, arg1: Int, data: ByteArray = ByteArray(0)) {
                out.write(AdbMessage(command, arg0, arg1, data).encode())
                out.flush()
            }
            assertEquals(AdbMessage.CNXN, AdbMessage.read(input).command)
            if (wantsTls) return send(AdbMessage.STLS, 0x01000000, 0)
            val token = Random.nextBytes(20)
            send(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, token)
            while (true) {
                val auth = AdbMessage.read(input)
                if (auth.arg0 == AdbMessage.AUTH_SIGNATURE) {
                    if (knownKeys.any { verifies(it, token, auth.data) }) break
                    send(AdbMessage.AUTH, AdbMessage.AUTH_TOKEN, 0, token)
                } else {
                    val text = String(auth.data).trimEnd('\u0000')
                    assertTrue(text.endsWith(" foyer@tv"))
                    if (!userAllows) return
                    knownKeys += decodePublicKey(Base64.getDecoder().decode(text.substringBefore(' '))).modulus
                    break
                }
            }
            send(AdbMessage.CNXN, 0x01000000, 4096, "device::ro.product.name=fake;".toByteArray())
            var remote = 100
            while (true) {
                val open = runCatching { AdbMessage.read(input) }.getOrNull() ?: return
                if (open.command != AdbMessage.OPEN) continue
                val command = String(open.data).trimEnd('\u0000').removePrefix("shell:")
                commands += command
                val id = remote++
                send(AdbMessage.OKAY, id, open.arg0)
                send(AdbMessage.WRTE, id, open.arg0, "ran: $command".toByteArray())
                assertEquals(AdbMessage.OKAY, AdbMessage.read(input).command)
                send(AdbMessage.CLSE, id, open.arg0)
                assertEquals(AdbMessage.CLSE, AdbMessage.read(input).command)
            }
        }

        private fun verifies(modulus: BigInteger, token: ByteArray, signature: ByteArray): Boolean = Signature.getInstance("NONEwithRSA").run {
            initVerify(KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, BigInteger.valueOf(65537))))
            update(byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14))
            update(token)
            verify(signature)
        }
    }

    private fun decodePublicKey(encoded: ByteArray): RSAPublicKey {
        val modulus = littleEndian(encoded.copyOfRange(8, 264))
        val exponent = ByteBuffer.wrap(encoded, 520, 4).order(ByteOrder.LITTLE_ENDIAN).int
        return KeyFactory.getInstance("RSA").generatePublic(RSAPublicKeySpec(modulus, BigInteger.valueOf(exponent.toLong()))) as RSAPublicKey
    }

    private fun littleEndian(bytes: ByteArray) = BigInteger(1, bytes.reversedArray())
}
