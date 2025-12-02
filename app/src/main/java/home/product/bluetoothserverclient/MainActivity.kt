package home.product.bluetoothserverclient

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothServerSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

class MainActivity : AppCompatActivity() {
    private lateinit var bluetoothAdapter: BluetoothAdapter
    private lateinit var bluetoothManager: BluetoothManager
    private val REQUEST_PERMISSIONS = 1001
    private val REQUEST_ENABLE_BT = 1
    private val UUID_STRING = "8989063a-c9af-463a-b3f1-f21d9b2b827b"
    private val discoveredDevices = mutableListOf<BluetoothDevice>()
    private lateinit var listView: ListView
    private lateinit var adapter: ArrayAdapter<String>
    private val deviceNames = mutableListOf<String>()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val action = intent.action
            when (action) {
                BluetoothDevice.ACTION_FOUND -> {
                    val device: BluetoothDevice = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)!!
                    if (!discoveredDevices.contains(device)) {
                        discoveredDevices.add(device)
                        deviceNames.add("${device.name} (${device.address})")
                        adapter.notifyDataSetChanged()
                    }
                }
                BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                    runOnUiThread {
                        hideProgress()
                        Toast.makeText(
                            this@MainActivity,
                            "Поиск завершен. Найдено ${discoveredDevices.size} устройств",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }

                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    when (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                        BluetoothAdapter.STATE_OFF -> {
                            runOnUiThread {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Bluetooth отключен",
                                    Toast.LENGTH_SHORT
                                ).show()
                                finish()
                            }
                        }
                        BluetoothAdapter.STATE_ON -> {
                            runOnUiThread {
                                Toast.makeText(
                                    this@MainActivity,
                                    "Bluetooth включен",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }
            }
        }
    }
    private fun showProgress(message: String) {
        CoroutineScope(Dispatchers.Main).launch {
            Toast.makeText(this@MainActivity, message, Toast.LENGTH_SHORT).show()
        }
    }
    private fun hideProgress() {
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        checkPermissions()
        bluetoothAdapter = BluetoothAdapter.getDefaultAdapter()
        bluetoothManager = BluetoothManager(this, bluetoothAdapter)
        listView = findViewById(R.id.listViewDevices)
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, deviceNames)
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            val selectedDevice = discoveredDevices[position]
            connectToDevice(selectedDevice)
        }
        initUI()
    }
    private fun initUI() {
        findViewById<Button>(R.id.btnStartServer).setOnClickListener {
            bluetoothManager.startAsServer()
            startServer()
        }
        findViewById<Button>(R.id.btnStartClient).setOnClickListener {
            bluetoothManager.startAsClient()
            startDiscovery()
        }
        findViewById<Button>(R.id.btnSwitchRole).setOnClickListener {
            switchRole()
        }
        findViewById<Button>(R.id.btnSend).setOnClickListener {
            sendMessage()
        }
    }
    private fun startServer() {
        if (!checkPermissions()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (bluetoothManager.isServer) {
                    val serverSocket = bluetoothAdapter.listenUsingRfcommWithServiceRecord(
                        "BluetoothMessenger",
                        UUID.fromString(UUID_STRING)
                    )
                    bluetoothManager.serverSocket = serverSocket
                    receiveData(serverSocket)
                }
            } catch (e: IOException) {
                CoroutineScope(Dispatchers.Main).launch {
                 Toast.makeText(this@MainActivity, "Ошибка запуска сервера: ${e.message}", Toast.LENGTH_LONG).show()
               }
                e.printStackTrace()
            }
        }
    }

    private suspend fun receiveData(serverSocket: BluetoothServerSocket?) {
        try {
            val socket = serverSocket?.accept()
            val inputStream = socket?.inputStream
            val buffer = ByteArray(1024)
            var bytes: Int
            while (true) {
                bytes = inputStream?.read(buffer) ?: -1
                if (bytes > 0) {
                    val data = String(buffer, 0, bytes)
                    handleReceivedData(data)
                }
            }
        } catch (e: IOException) {
            e.printStackTrace()
        }
    }

    private fun handleReceivedData(data: String) {
        runOnUiThread {
            Toast.makeText(this, "Получено: $data", Toast.LENGTH_SHORT).show()
        }
    }
    private fun startDiscovery() {
        if (!checkPermissions()) return

        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
        registerReceiver(receiver, filter)

        if (ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.ACCESS_FINE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            bluetoothAdapter.startDiscovery()
            showProgress("Идет поиск устройств...")
        } else {
            hideProgress()
            Toast.makeText(this, "Нет разрешения на сканирование", Toast.LENGTH_SHORT).show()
        }
    }
    private fun connectToDevice(device: BluetoothDevice) {
        if (!checkPermissions()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val socket = device.createRfcommSocketToServiceRecord(
                    UUID.fromString(UUID_STRING)
                )
                    socket.connect()
                    bluetoothManager.clientSocket = socket
            } catch (e: IOException) {
                e.printStackTrace()
                CoroutineScope(Dispatchers.Main).launch {
                    Toast.makeText(this@MainActivity, "Ошибка подключения", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    private fun switchRole() {
        if (!checkPermissions()) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (bluetoothManager.isServer) {
                    bluetoothManager.stopServer()
                    startDiscovery()
                } else {
                    bluetoothManager.stopClient()
                    bluetoothManager.startAsServer()
                    startServer()
                }
            } catch (e: IOException) {
                CoroutineScope(Dispatchers.Main).launch {
                   Toast.makeText(this@MainActivity, "Ошибка переключения роли: ${e.message}", Toast.LENGTH_LONG).show()
                }
                e.printStackTrace()
            }
        }
    }
    private fun sendMessage() {
        if (!checkPermissions()) return

        val message = findViewById<EditText>(R.id.editTextMessage).text.toString()
        if (message.isNotEmpty()) {
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val outputStream = bluetoothManager.clientSocket?.outputStream
                    if (outputStream != null) {
                        withContext(Dispatchers.IO) {
                            outputStream.write(message.toByteArray())
                        }
                        withContext(Dispatchers.IO) {
                            outputStream.flush()
                        }
                    } else {
                        CoroutineScope(Dispatchers.Main).launch {
                            Toast.makeText(this@MainActivity, "Нет активного соединения", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: IOException) {
                    CoroutineScope(Dispatchers.Main).launch {
                        Toast.makeText(this@MainActivity, "Ошибка отправки: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                    e.printStackTrace()
                }
            }
            findViewById<EditText>(R.id.editTextMessage).text.clear()
        }
    }
    override fun onDestroy() {
        super.onDestroy()
        unregisterReceiver(receiver)
        bluetoothManager.stopServer()
        bluetoothManager.stopClient()
        discoveredDevices.clear()
        deviceNames.clear()
    }
private fun checkPermissions(): Boolean {
    val bluetoothPermissions = arrayOf(
        Manifest.permission.BLUETOOTH,
        Manifest.permission.BLUETOOTH_ADMIN,
        Manifest.permission.ACCESS_FINE_LOCATION
    )

    val allGranted = bluetoothPermissions.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }
    if (allGranted) {
        CoroutineScope(Dispatchers.Main).launch {
            Toast.makeText(this@MainActivity, "Есть какие-то разрешения", Toast.LENGTH_SHORT).show()
        }
        return true
    }
    if (ActivityCompat.shouldShowRequestPermissionRationale(
            this,
            Manifest.permission.ACCESS_FINE_LOCATION
        )
    ) {
        AlertDialog.Builder(this)
            .setTitle("Необходимы разрешения")
            .setMessage("Для работы приложения требуются разрешения на сканирование устройств")
            .setPositiveButton("ОК") { _, _ ->
                ActivityCompat.requestPermissions(
                    this,
                    bluetoothPermissions,
                    REQUEST_PERMISSIONS
                )
            }
            .show()
    } else {
        ActivityCompat.requestPermissions(
            this,
            bluetoothPermissions,
            REQUEST_PERMISSIONS
        )
    }
    return false
}


    private fun initBluetooth() {
        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth не поддерживается", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        if (!bluetoothAdapter.isEnabled) {
            val enableBtIntent = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivityForResult(enableBtIntent, REQUEST_ENABLE_BT)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            if (grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                initBluetooth()
            } else {
                Toast.makeText(this, "Разрешения не предоставлены", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_ENABLE_BT) {
            if (resultCode == RESULT_OK) {
                // Bluetooth включен, можно продолжать работу
            } else {
                Toast.makeText(this, "Bluetooth не включен", Toast.LENGTH_SHORT).show()
                finish()
            }
        }
    }

}