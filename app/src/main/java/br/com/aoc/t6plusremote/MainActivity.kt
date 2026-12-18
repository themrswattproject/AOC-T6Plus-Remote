package br.com.aoc.t6plusremote

import android.Manifest
import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.util.UUID

class MainActivity : Activity() {
    private lateinit var status: TextView
    private lateinit var bluetoothManager: BluetoothManager
    private var gattServer: BluetoothGattServer? = null
    private var advertiserCallback: AdvertiseCallback? = null
    private var connected: BluetoothDevice? = null
    private var inputReport: BluetoothGattCharacteristic? = null
    private var notificationsEnabled = false

    private val hidService = UUID.fromString("00001812-0000-1000-8000-00805f9b34fb")
    private val reportMapId = UUID.fromString("00002a4b-0000-1000-8000-00805f9b34fb")
    private val hidInfoId = UUID.fromString("00002a4a-0000-1000-8000-00805f9b34fb")
    private val controlPointId = UUID.fromString("00002a4c-0000-1000-8000-00805f9b34fb")
    private val reportId = UUID.fromString("00002a4d-0000-1000-8000-00805f9b34fb")
    private val reportReferenceId = UUID.fromString("00002908-0000-1000-8000-00805f9b34fb")
    private val cccdId = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    // HID keyboard: modifier, reserved byte, six key slots.
    private val reportMap = byteArrayOf(
        0x05.toByte(),0x01.toByte(), 0x09.toByte(),0x06.toByte(), 0xA1.toByte(),0x01.toByte(), 0x05.toByte(),0x07.toByte(),
        0x19.toByte(),0xE0.toByte(), 0x29.toByte(),0xE7.toByte(), 0x15.toByte(),0x00.toByte(), 0x25.toByte(),0x01.toByte(),
        0x75.toByte(),0x01.toByte(), 0x95.toByte(),0x08.toByte(), 0x81.toByte(),0x02,
        0x95.toByte(),0x01.toByte(), 0x75.toByte(),0x08.toByte(), 0x81.toByte(),0x01,
        0x95.toByte(),0x06.toByte(), 0x75.toByte(),0x08.toByte(), 0x15.toByte(),0x00.toByte(), 0x25.toByte(),0x65.toByte(),
        0x05.toByte(),0x07.toByte(), 0x19.toByte(),0x00.toByte(), 0x29.toByte(),0x65.toByte(), 0x81.toByte(),0x00,
        0xC0.toByte()
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        buildUi()
        requestPermissionsIfNeeded()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 28, 24, 24)
            setBackgroundColor(0xFF101722.toInt())
        }
        status = TextView(this).apply {
            text = "AOC T6Plus Remote\nProtótipo BLE HID"
            textSize = 20f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
            setPadding(8, 12, 8, 22)
        }
        root.addView(status)
        root.addView(makeButton("INICIAR / ANUNCIAR BLE") { startPeripheral() })
        root.addView(makeButton("↑") { sendKey(0x52) })
        val directions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        directions.addView(makeButton("←") { sendKey(0x50) }, LinearLayout.LayoutParams(0, 64, 1f))
        directions.addView(makeButton("OK") { sendKey(0x28) }, LinearLayout.LayoutParams(0, 64, 1f))
        directions.addView(makeButton("→") { sendKey(0x4F) }, LinearLayout.LayoutParams(0, 64, 1f))
        root.addView(directions)
        root.addView(makeButton("↓") { sendKey(0x51) })
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        nav.addView(makeButton("VOLTAR") { sendKey(0x29) }, LinearLayout.LayoutParams(0, 64, 1f))
        nav.addView(makeButton("HOME") { sendKey(0x4A) }, LinearLayout.LayoutParams(0, 64, 1f))
        root.addView(nav)
        root.addView(makeButton("ATUALIZAR STATUS") { updateStatus() })
        val note = TextView(this).apply {
            text = "Experimental: o projetor precisa aceitar o celular como periférico BLE HID. Os botões só funcionarão após conexão e assinatura do relatório."
            textSize = 12f
            gravity = Gravity.CENTER
            setTextColor(0xFFB8C3D1.toInt())
            setPadding(8, 20, 8, 8)
        }
        root.addView(note)
        setContentView(root)
    }

    private fun makeButton(label: String, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 16f
            setOnClickListener { action() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 58
            ).apply { setMargins(0, 5, 0, 5) }
        }

    private fun requestPermissionsIfNeeded() {
        if (Build.VERSION.SDK_INT >= 31) {
            val needed = arrayOf(Manifest.permission.BLUETOOTH_ADVERTISE, Manifest.permission.BLUETOOTH_CONNECT)
                .filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
            if (needed.isNotEmpty()) requestPermissions(needed.toTypedArray(), 41)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.any { it != PackageManager.PERMISSION_GRANTED }) {
            status.text = "Permissões Bluetooth necessárias não foram concedidas."
        }
    }

    private fun startPeripheral() {
        if (Build.VERSION.SDK_INT >= 31 &&
            (checkSelfPermission(Manifest.permission.BLUETOOTH_ADVERTISE) != PackageManager.PERMISSION_GRANTED ||
             checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)) {
            requestPermissionsIfNeeded()
            toast("Conceda as permissões Bluetooth e tente novamente.")
            return
        }
        val adapter: BluetoothAdapter? = bluetoothManager.adapter
        if (adapter == null || !adapter.isEnabled) {
            toast("Ative o Bluetooth do celular.")
            return
        }
        if (!adapter.isMultipleAdvertisementSupported) {
            status.text = "Este celular não informa suporte a BLE advertising múltiplo."
            return
        }
        gattServer?.close()
        gattServer = bluetoothManager.openGattServer(this, gattCallback)
        if (gattServer == null) {
            status.text = "Não foi possível abrir o servidor GATT."
            return
        }
        gattServer?.addService(createHidService())
        val advertiser = adapter.bluetoothLeAdvertiser
        if (advertiser == null) {
            status.text = "Anúncio BLE não disponível neste aparelho."
            return
        }
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(hidService))
            .build()
        advertiserCallback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings) {
                runOnUiThread { status.text = "Anunciando BLE HID (0x1812).\nAguardando conexão do projetor..." }
            }
            override fun onStartFailure(errorCode: Int) {
                runOnUiThread { status.text = "Falha ao anunciar BLE. Código: $errorCode" }
            }
        }
        advertiser.startAdvertising(settings, data, advertiserCallback)
    }

    private fun createHidService(): BluetoothGattService {
        val service = BluetoothGattService(hidService, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        val map = BluetoothGattCharacteristic(reportMapId,
            BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ)
        map.value = reportMap
        service.addCharacteristic(map)

        val info = BluetoothGattCharacteristic(hidInfoId,
            BluetoothGattCharacteristic.PROPERTY_READ, BluetoothGattCharacteristic.PERMISSION_READ)
        info.value = byteArrayOf(0x11, 0x01, 0x00, 0x02)
        service.addCharacteristic(info)

        val control = BluetoothGattCharacteristic(controlPointId,
            BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE, BluetoothGattCharacteristic.PERMISSION_WRITE)
        service.addCharacteristic(control)

        val report = BluetoothGattCharacteristic(reportId,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ)
        report.value = byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0)
        val cccd = BluetoothGattDescriptor(cccdId,
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE)
        report.addDescriptor(cccd)
        val ref = BluetoothGattDescriptor(reportReferenceId, BluetoothGattDescriptor.PERMISSION_READ)
        ref.value = byteArrayOf(0x01, 0x01) // Report ID 1, Input report
        report.addDescriptor(ref)
        inputReport = report
        service.addCharacteristic(report)
        return service
    }

    private val gattCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, statusCode: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) connected = device
            if (newState == BluetoothProfile.STATE_DISCONNECTED && connected == device) {
                connected = null
                notificationsEnabled = false
            }
            runOnUiThread { updateStatus() }
        }

        override fun onDescriptorWriteRequest(
            device: BluetoothDevice, requestId: Int, descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean, responseNeeded: Boolean, offset: Int, value: ByteArray
        ) {
            if (descriptor.uuid == cccdId) {
                notificationsEnabled = value.contentEquals(BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            }
            if (responseNeeded) gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, value)
            runOnUiThread { updateStatus() }
        }

        override fun onCharacteristicReadRequest(
            device: BluetoothDevice, requestId: Int, offset: Int, characteristic: BluetoothGattCharacteristic
        ) {
            val value = when (characteristic.uuid) {
                reportMapId -> reportMap
                hidInfoId -> byteArrayOf(0x11, 0x01, 0x00, 0x02)
                reportId -> byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0)
                else -> byteArrayOf()
            }
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value)
        }
    }

    private fun sendKey(key: Int) {
        val device = connected
        val report = inputReport
        if (device == null || report == null || !notificationsEnabled) {
            toast("Ainda não há um host conectado e inscrito no relatório HID.")
            return
        }
        report.value = byteArrayOf(0, 0, key.toByte(), 0, 0, 0, 0, 0)
        gattServer?.notifyCharacteristicChanged(device, report, false)
        report.value = ByteArray(8)
        gattServer?.notifyCharacteristicChanged(device, report, false)
    }

    private fun updateStatus() {
        val connection = if (connected != null) "Host conectado" else "Aguardando host"
        val notify = if (notificationsEnabled) "Relatório inscrito" else "Relatório ainda não inscrito"
        status.text = "AOC T6Plus Remote\n$connection\n$notify"
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    override fun onDestroy() {
        super.onDestroy()
        try {
            if (advertiserCallback != null) bluetoothManager.adapter.bluetoothLeAdvertiser?.stopAdvertising(advertiserCallback)
            gattServer?.close()
        } catch (_: SecurityException) { }
    }
}
