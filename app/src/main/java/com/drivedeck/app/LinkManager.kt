package com.drivedeck.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.net.wifi.WifiManager
import android.text.format.Formatter
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.Base64

/**
 * Local-only transport. Wi-Fi TCP is preferred; paired Bluetooth RFCOMM is the fallback.
 * Messages are line-framed and Base64 encoded to safely carry notification text.
 */
object LinkManager {
    const val PORT = 47832
    val SERVICE_UUID: UUID = UUID.fromString("8c2f1d40-6b3a-4b3c-9d11-4a6e4b1d2030")
    @Volatile private var writer: PrintWriter? = null
    @Volatile private var running = false
    @Volatile var onEvent: ((String, String, String, String) -> Unit)? = null
    @Volatile var onStatus: ((String) -> Unit)? = null
    private val lock = Any()
    @Volatile private var wifiServer: ServerSocket? = null
    @Volatile private var bluetoothServer: BluetoothServerSocket? = null
    @Volatile private var closeCurrent: (() -> Unit)? = null
    @Volatile private var clientMode: String? = null
    @Volatile private var clientAddress: String? = null
    @Volatile private var reconnecting = false
    @Volatile private var bluetoothStarting = false

    fun dashboardIp(context: Context): String {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            Formatter.formatIpAddress(wm.connectionInfo.ipAddress).takeIf { it != "0.0.0.0" }
                ?: "Connect both phones to the same Wi-Fi"
        } catch (_: Exception) { "Connect both phones to the same Wi-Fi" }
    }

    fun startDashboard() {
        if (!running) {
            running = true
            Thread {
                try {
                    val server = ServerSocket(PORT)
                    wifiServer = server
                    onStatus?.invoke("Wi-Fi dashboard ready on port $PORT")
                    while (running) {
                        val socket = server.accept()
                        attach(socket.getInputStream().bufferedReader(), socket.getOutputStream().writer().buffered()) { socket.close() }
                        onStatus?.invoke("Phone connected over Wi-Fi")
                    }
                } catch (e: Exception) { if (running) onStatus?.invoke("Wi-Fi: ${e.message}") }
            }.start()
        }
        startBluetoothServer()
    }

    private fun attach(reader: BufferedReader, output: java.io.BufferedWriter, close: () -> Unit) {
        synchronized(lock) { writer = PrintWriter(output, true); closeCurrent = close }
        Thread {
            try {
                while (running) {
                    val line = reader.readLine() ?: break
                    decode(line)
                }
            } catch (_: Exception) { }
            synchronized(lock) { writer = null; closeCurrent = null }
            onStatus?.invoke("Connection closed")
            if (running && clientMode != null) reconnectClient()
        }.start()
    }

    private fun decode(line: String) {
        val p = line.split("|")
        if (p.size < 4) return
        try {
            val values = p.drop(1).map { String(Base64.getDecoder().decode(it), Charsets.UTF_8) }
            if (p[0] == "N") onEvent?.invoke(values[0], values[1], values[2], values[3])
            else if (p[0] == "C") onEvent?.invoke("command", values[0], values[1], values.getOrElse(2) { "" })
        } catch (_: Exception) { }
    }

    fun sendNotification(packageName: String, title: String, body: String, key: String = "") {
        send("N", packageName, title, body, key)
    }

    fun sendCommand(command: String, arg: String = "", extra: String = "") {
        send("C", command, arg, extra)
    }

    private fun send(type: String, vararg fields: String) {
        val encoded = fields.joinToString("|") {
            Base64.getEncoder().encodeToString(it.toByteArray(Charsets.UTF_8))
        }
        synchronized(lock) { writer?.println("$type|$encoded") }
    }

    @SuppressLint("MissingPermission")
    fun connectWifi(ip: String) {
        running = true
        clientMode = "wifi"
        clientAddress = ip.trim()
        Thread {
            try {
                val socket = Socket()
                socket.connect(java.net.InetSocketAddress(clientAddress, PORT), 5000)
                attach(socket.getInputStream().bufferedReader(), socket.getOutputStream().writer().buffered()) { socket.close() }
                onStatus?.invoke("Connected over Wi-Fi")
            } catch (e: Exception) {
                onStatus?.invoke("Wi-Fi connection failed; retrying")
                reconnectClient()
            }
        }.start()
    }

    @SuppressLint("MissingPermission")
    private fun startBluetoothServer() {
        if (bluetoothStarting || bluetoothServer != null) return
        bluetoothStarting = true
        Thread {
            try {
                val adapter = BluetoothAdapter.getDefaultAdapter() ?: return@Thread
                val server: BluetoothServerSocket =
                    adapter.listenUsingRfcommWithServiceRecord("DriveDeck Connect", SERVICE_UUID)
                bluetoothServer = server
                while (running) {
                    val socket = server.accept()
                    attach(socket.inputStream.bufferedReader(), socket.outputStream.writer().buffered()) { socket.close() }
                    onStatus?.invoke("Phone connected over Bluetooth")
                }
            } catch (e: Exception) { if (running) onStatus?.invoke("Bluetooth standby: pair phones first") }
            finally { bluetoothStarting = false }
        }.start()
    }

    @SuppressLint("MissingPermission")
    fun connectBluetooth(mac: String) {
        running = true
        clientMode = "bluetooth"
        clientAddress = mac.trim()
        Thread {
            try {
                val adapter = BluetoothAdapter.getDefaultAdapter()
                    ?: throw IllegalStateException("Bluetooth unavailable")
                val device = adapter.getRemoteDevice(clientAddress)
                val socket: BluetoothSocket = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                adapter.cancelDiscovery()
                socket.connect()
                attach(socket.inputStream.bufferedReader(), socket.outputStream.writer().buffered()) { socket.close() }
                onStatus?.invoke("Connected over Bluetooth")
            } catch (_: Exception) {
                onStatus?.invoke("Bluetooth connection failed; retrying")
                reconnectClient()
            }
        }.start()
    }

    private fun reconnectClient() {
        if (!running || clientMode == null || reconnecting) return
        reconnecting = true
        Thread {
            try {
                while (running && clientMode != null) {
                    try {
                        if (clientMode == "wifi") {
                            val socket = Socket()
                            socket.connect(java.net.InetSocketAddress(clientAddress, PORT), 5000)
                            attach(socket.getInputStream().bufferedReader(), socket.getOutputStream().writer().buffered()) { socket.close() }
                            onStatus?.invoke("Reconnected over Wi-Fi")
                        } else if (clientMode == "bluetooth") {
                            val adapter = BluetoothAdapter.getDefaultAdapter()
                                ?: throw IllegalStateException("Bluetooth unavailable")
                            val device = adapter.getRemoteDevice(clientAddress)
                            val socket = device.createRfcommSocketToServiceRecord(SERVICE_UUID)
                            adapter.cancelDiscovery()
                            socket.connect()
                            attach(socket.inputStream.bufferedReader(), socket.outputStream.writer().buffered()) { socket.close() }
                            onStatus?.invoke("Reconnected over Bluetooth")
                        }
                        return@Thread
                    } catch (_: Exception) {
                        onStatus?.invoke("Reconnecting to main/dashboard phone…")
                        try { Thread.sleep(4000) } catch (_: InterruptedException) { return@Thread }
                    }
                }
            } finally {
                reconnecting = false
            }
        }.start()
    }

    fun stop() {
        running = false
        clientMode = null
        clientAddress = null
        try { wifiServer?.close() } catch (_: Exception) { }
        try { bluetoothServer?.close() } catch (_: Exception) { }
        wifiServer = null
        bluetoothServer = null
        bluetoothStarting = false
        synchronized(lock) {
            try { writer?.close() } catch (_: Exception) { }
            writer = null
            try { closeCurrent?.invoke() } catch (_: Exception) { }
            closeCurrent = null
        }
    }
}