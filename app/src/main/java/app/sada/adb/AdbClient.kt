// Ported from Shizuku 13.6.0 (RikkaApps, Apache-2.0) with modifications
package app.sada.adb

import android.util.Log
import app.sada.adb.AdbProtocol.ADB_AUTH_RSAPUBLICKEY
import app.sada.adb.AdbProtocol.ADB_AUTH_SIGNATURE
import app.sada.adb.AdbProtocol.ADB_AUTH_TOKEN
import app.sada.adb.AdbProtocol.A_AUTH
import app.sada.adb.AdbProtocol.A_CLSE
import app.sada.adb.AdbProtocol.A_CNXN
import app.sada.adb.AdbProtocol.A_MAXDATA
import app.sada.adb.AdbProtocol.A_OKAY
import app.sada.adb.AdbProtocol.A_OPEN
import app.sada.adb.AdbProtocol.A_STLS
import app.sada.adb.AdbProtocol.A_STLS_VERSION
import app.sada.adb.AdbProtocol.A_VERSION
import app.sada.adb.AdbProtocol.A_WRTE
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket

private const val TAG = "AdbClient"

internal const val ADB_CONNECT_TIMEOUT_MS = 5_000
internal const val ADB_READ_TIMEOUT_MS = 15_000

class AdbClient(private val host: String, private val port: Int, private val key: AdbKey) : Closeable {

    // close() is called from another thread on cancel
    @Volatile
    private lateinit var socket: Socket
    private lateinit var plainInputStream: DataInputStream
    private lateinit var plainOutputStream: DataOutputStream

    @Volatile
    private var useTls = false

    @Volatile
    private lateinit var tlsSocket: SSLSocket
    private lateinit var tlsInputStream: DataInputStream
    private lateinit var tlsOutputStream: DataOutputStream

    private val inputStream get() = if (useTls) tlsInputStream else plainInputStream
    private val outputStream get() = if (useTls) tlsOutputStream else plainOutputStream

    fun connect() {
        socket = Socket()
        socket.connect(InetSocketAddress(host, port), ADB_CONNECT_TIMEOUT_MS)
        socket.soTimeout = ADB_READ_TIMEOUT_MS
        socket.tcpNoDelay = true
        plainInputStream = DataInputStream(socket.getInputStream())
        plainOutputStream = DataOutputStream(socket.getOutputStream())

        write(A_CNXN, A_VERSION, A_MAXDATA, "host::")

        var message = read()
        if (message.command == A_STLS) {
            write(A_STLS, A_STLS_VERSION, 0)

            // adbd rejects an unpaired key during the handshake or closes before CNXN; a timeout is a network error
            try {
                val sslContext = key.sslContext
                tlsSocket = sslContext.socketFactory.createSocket(socket, host, port, true) as SSLSocket
                tlsSocket.soTimeout = ADB_READ_TIMEOUT_MS
                tlsSocket.startHandshake()
                Log.d(TAG, "Handshake succeeded.")

                tlsInputStream = DataInputStream(tlsSocket.inputStream)
                tlsOutputStream = DataOutputStream(tlsSocket.outputStream)
                useTls = true

                message = read()
            } catch (e: SSLException) {
                throw AdbAuthException(e)
            } catch (e: EOFException) {
                throw AdbAuthException(e)
            }
        } else if (message.command == A_AUTH) {
            if (message.command != A_AUTH && message.arg0 != ADB_AUTH_TOKEN) error("not A_AUTH ADB_AUTH_TOKEN")
            write(A_AUTH, ADB_AUTH_SIGNATURE, 0, key.sign(message.data))

            message = read()
            if (message.command != A_CNXN) {
                write(A_AUTH, ADB_AUTH_RSAPUBLICKEY, 0, key.adbPublicKey)
                message = read()
            }
        }

        if (message.command != A_CNXN) error("not A_CNXN")
    }

    fun shellCommand(command: String, listener: ((ByteArray) -> Unit)?) {
        val localId = 1
        write(A_OPEN, localId, 0, "shell:$command")

        var message = read()
        when (message.command) {
            A_OKAY -> {
                while (true) {
                    message = read()
                    val remoteId = message.arg0
                    if (message.command == A_WRTE) {
                        if (message.data_length > 0) {
                            listener?.invoke(message.data!!)
                        }
                        write(A_OKAY, localId, remoteId)
                    } else if (message.command == A_CLSE) {
                        write(A_CLSE, localId, remoteId)
                        break
                    } else {
                        error("not A_WRTE or A_CLSE")
                    }
                }
            }
            A_CLSE -> {
                val remoteId = message.arg0
                write(A_CLSE, localId, remoteId)
            }
            else -> {
                error("not A_OKAY or A_CLSE")
            }
        }
    }

    private fun write(command: Int, arg0: Int, arg1: Int, data: ByteArray? = null) = write(AdbMessage(command, arg0, arg1, data))

    private fun write(command: Int, arg0: Int, arg1: Int, data: String) = write(AdbMessage(command, arg0, arg1, data))

    private fun write(message: AdbMessage) {
        outputStream.write(message.toByteArray())
        outputStream.flush()
        Log.d(TAG, "write ${message.toStringShort()}")
    }

    private fun read(): AdbMessage {
        val message = AdbMessage.read(inputStream)
        Log.d(TAG, "read ${message.toStringShort()}")
        return message
    }

    override fun close() {
        try {
            plainInputStream.close()
        } catch (e: Throwable) {
        }
        try {
            plainOutputStream.close()
        } catch (e: Throwable) {
        }
        try {
            socket.close()
        } catch (e: Exception) {
        }

        if (useTls) {
            try {
                tlsInputStream.close()
            } catch (e: Throwable) {
            }
            try {
                tlsOutputStream.close()
            } catch (e: Throwable) {
            }
            try {
                tlsSocket.close()
            } catch (e: Exception) {
            }
        }
    }
}