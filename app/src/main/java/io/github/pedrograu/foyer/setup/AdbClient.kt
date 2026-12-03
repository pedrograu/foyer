package io.github.pedrograu.foyer.setup

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

open class AdbException(message: String) : IOException(message)

class AdbNeedsPairing : AdbException("The TV wants wireless debugging with a pairing code")

class AdbMessage(val command: Int, val arg0: Int, val arg1: Int, val data: ByteArray) {

    fun encode(): ByteArray = ByteBuffer.allocate(HEADER + data.size).order(ByteOrder.LITTLE_ENDIAN).apply {
        putInt(command)
        putInt(arg0)
        putInt(arg1)
        putInt(data.size)
        putInt(data.sumOf { it.toInt() and 0xff })
        putInt(command.inv())
        put(data)
    }.array()

    companion object {
        const val CNXN = 0x4e584e43
        const val AUTH = 0x48545541
        const val OPEN = 0x4e45504f
        const val OKAY = 0x59414b4f
        const val CLSE = 0x45534c43
        const val WRTE = 0x45545257
        const val STLS = 0x534c5453
        const val AUTH_TOKEN = 1
        const val AUTH_SIGNATURE = 2
        const val AUTH_PUBLIC_KEY = 3
        private const val HEADER = 24
        private const val MAX_DATA = 1024 * 1024

        fun read(input: DataInputStream): AdbMessage {
            val header = ByteArray(HEADER).also(input::readFully)
            val fields = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
            val command = fields.int
            val arg0 = fields.int
            val arg1 = fields.int
            val length = fields.int
            fields.int
            if (fields.int != command.inv() || length !in 0..MAX_DATA) throw AdbException("Not an adb message")
            return AdbMessage(command, arg0, arg1, ByteArray(length).also(input::readFully))
        }
    }
}

class AdbClient(input: InputStream, private val output: OutputStream, private val key: AdbKey) {

    private val input = DataInputStream(input)
    private var nextId = 1

    fun connect(onAllowPrompt: () -> Unit) {
        send(AdbMessage.CNXN, VERSION, MAX_PAYLOAD, "host::\u0000".toByteArray())
        var signed = false
        var offered = false
        while (true) {
            val message = AdbMessage.read(input)
            when (message.command) {
                AdbMessage.CNXN -> return
                AdbMessage.STLS -> throw AdbNeedsPairing()
                AdbMessage.AUTH -> when {
                    message.arg0 != AdbMessage.AUTH_TOKEN -> throw AdbException("Unexpected adb auth")
                    !signed -> {
                        signed = true
                        send(AdbMessage.AUTH, AdbMessage.AUTH_SIGNATURE, 0, key.sign(message.data))
                    }
                    !offered -> {
                        offered = true
                        onAllowPrompt()
                        send(AdbMessage.AUTH, AdbMessage.AUTH_PUBLIC_KEY, 0, key.publicKeyPayload())
                    }
                    else -> throw AdbException("The TV didn't allow this key")
                }
            }
        }
    }

    fun shell(command: String): String {
        val local = nextId++
        send(AdbMessage.OPEN, local, 0, "shell:$command\u0000".toByteArray())
        val out = ByteArrayOutputStream()
        var remote = 0
        while (true) {
            val message = AdbMessage.read(input)
            if (message.arg1 != local) continue
            when (message.command) {
                AdbMessage.OKAY -> remote = message.arg0
                AdbMessage.WRTE -> {
                    out.write(message.data)
                    send(AdbMessage.OKAY, local, message.arg0, ByteArray(0))
                }
                AdbMessage.CLSE -> {
                    if (remote != 0) send(AdbMessage.CLSE, local, remote, ByteArray(0))
                    return out.toString(Charsets.UTF_8.name())
                }
            }
        }
    }

    private fun send(command: Int, arg0: Int, arg1: Int, data: ByteArray) {
        output.write(AdbMessage(command, arg0, arg1, data).encode())
        output.flush()
    }

    private companion object {
        const val VERSION = 0x01000000
        const val MAX_PAYLOAD = 4096
    }
}
