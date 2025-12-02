package home.product.bluetoothserverclient

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.content.Context
import java.io.IOException

class BluetoothManager(
    private val context: Context,
    private val bluetoothAdapter: BluetoothAdapter
) {
    var isServer = false
    var serverSocket: BluetoothServerSocket? = null
    var clientSocket: BluetoothSocket? = null

    fun startAsServer() {
        isServer = true
    }

    fun startAsClient() {
        isServer = false
    }

    fun switchRole() {
        try {
            if (isServer) {
                stopServer()
            } else {
                stopClient()
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    fun stopServer() {
        serverSocket?.close()
        serverSocket = null
    }

    fun stopClient() {
        clientSocket?.close()
        clientSocket = null
    }
}