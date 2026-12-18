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
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.ParcelUuid
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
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
    private val protocolModeId = UUID.fromString("00002a4e-0000-1000-8000-00805f9b34fb")
    private val hidInfoId = UUID.fromString("00002a4a-0000-1000-8000-00805f9b34fb")
    private val controlPointId = UUID.fromString("00002a4c-0000-1000-8000-00805f9b34fb")
    private val reportId = UUID.fromString("00002a4d-0000-1000-8000-00805f9b34fb")
    private val reportReferenceId = UUID.fromString("00002908-0000-1000-8000-00805f9b34fb")
    private val cccdId = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    private val reportMap = byteArrayOf(
        0x05.toByte(),0x01.toByte(), 0x09.toByte(),0x06.toByte(), 0xA1.toByte(),0x01.toByte(), 0x85.toByte(),0x01.toByte(), 0x05.toByte(),0x07.toByte(),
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
        window.statusBarColor = Color.rgb(13, 20, 31)
        window.navigationBarColor = Color.rgb(13, 20, 31)
        buildUi()
        requestPermissionsIfNeeded()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, radius: Int, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.rgb(13, 20, 31))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        val eyebrow = TextView(this).apply {
            text = "CONTROLE BLUETOOTH"
            textSize = 11f
            letterSpacing = 0.16f
            setTextColor(Color.rgb(104, 190, 255))
            gravity = Gravity.CENTER
        }
        root.addView(eyebrow, matchWrap())

        val title = TextView(this).apply {
            text = "AOC T6Plus"
            textSize = 29f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(5), 0, 0)
        }
        root.addView(title, matchWrap())

        val subtitle = TextView(this).apply {
            text = "Transforme seu celular em um controle remoto"
            textSize = 13f
            setTextColor(Color.rgb(164, 177, 194))
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(20))
        }
        root.addView(subtitle, matchWrap())

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(Color.rgb(25, 37, 53), 18, Color.rgb(44, 64, 86))
        }
        val statusLabel = TextView(this).apply {
            text = "STATUS DA CONEXÃO"
            textSize = 10f
            letterSpacing = 0.12f
            setTextColor(Color.rgb(132, 153, 176))
            gravity = Gravity.CENTER
        }
        statusCard.addView(statusLabel, matchWrap())
        status = TextView(this).apply {
            text = "Ainda não iniciado"
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, dp(3))
        }
        statusCard.addView(status, matchWrap())
        val detail = TextView(this).apply {
            text = "Toque no botão abaixo para anunciar o controle via BLE."
            textSize = 12f
            setTextColor(Color.rgb(164, 177, 194))
            gravity = Gravity.CENTER
        }
        statusCard.addView(detail, matchWrap())
        root.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(16) })

        root.addView(actionTile("INICIAR CONTROLE", true) { startPeripheral() },
            LinearLayout.LayoutParams(-1, dp(54)).apply { bottomMargin = dp(20) })

        val remoteTitle = TextView(this).apply {
            text = "CONTROLE REMOTO"
            textSize = 11f
            letterSpacing = 0.14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(132, 153, 176))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(10))
        }
        root.addView(remoteTitle, matchWrap())

        val pad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        pad.addView(padRow(null, "▲", null, centerAction = { sendKey(0x52) }), LinearLayout.LayoutParams(-1, dp(58)))
        pad.addView(padRow("◀", "OK", "▶",
            { sendKey(0x50) }, { sendKey(0x28) }, { sendKey(0x4F) }),
            LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(7) })
        pad.addView(padRow(null, "▼", null, centerAction = { sendKey(0x51) }),
            LinearLayout.LayoutParams(-1, dp(58)).apply { topMargin = dp(7) })
        root.addView(pad, LinearLayout.LayoutParams(-1, -2))

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        actions.addView(actionTile("VOLTAR", false) { sendKey(0x29) },
            LinearLayout.LayoutParams(0, dp(50), 1f).apply { rightMargin = dp(6) })
        actions.addView(actionTile("HOME", false) { sendKey(0x4A) },
            LinearLayout.LayoutParams(0, dp(50), 1f).apply { leftMargin = dp(6) })
        root.addView(actions, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(14); bottomMargin = dp(12)
        })

        val refresh = TextView(this).apply {
            text = "ATUALIZAR STATUS"
            textSize = 12f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(104, 190, 255))
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener { updateStatus() }
        }
        root.addView(refresh, matchWrap())

        val note = TextView(this).apply {
            text = "MODO EXPERIMENTAL\nO projetor precisa aceitar o celular como periférico BLE HID. Os comandos só funcionarão depois que houver conexão e assinatura do relatório."
            textSize = 11f
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
            setTextColor(Color.rgb(132, 153, 176))
            setPadding(dp(8), dp(12), dp(8), dp(4))
        }
        root.addView(note, matchWrap())

        scroll.addView(root)
        setContentView(scroll)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)

    private fun actionTile(label: String, primary: Boolean, action: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = if (primary) 14f else 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER
            setTextColor(if (primary) Color.rgb(8, 24, 39) else Color.WHITE)
            background = rounded(
                if (primary) Color.rgb(104, 190, 255) else Color.rgb(31, 47, 66),
                14,
                if (primary) null else Color.rgb(55, 76, 99)
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }

    private fun padRow(
        left: String?, center: String, right: String?,
        leftAction: (() -> Unit)? = null,
        centerAction: () -> Unit,
        rightAction: (() -> Unit)? = null
    ): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        fun addPad(label: String?, action: (() -> Unit)?) {
            if (label == null) {
                row.addView(View(this), LinearLayout.LayoutParams(0, dp(54), 1f))
            } else {
                val tile = TextView(this).apply {
                    text = label
                    textSize = if (label == "OK") 16f else 23f
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    background = rounded(
                        if (label == "OK") Color.rgb(35, 105, 151) else Color.rgb(31, 47, 66),
                        15, Color.rgb(55, 76, 99)
                    )
                    isClickable = true
                    isFocusable = true
                    setOnClickListener { action?.invoke() }
                }
                row.addView(tile, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    if (row.childCount > 0) { leftMargin = dp(5); rightMargin = dp(5) }
                })
            }
        }
        addPad(left, leftAction)
        addPad(center, centerAction)
        addPad(right, rightAction)
        return row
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
            status.text = "Ative o Bluetooth do celular."
            toast("Ative o Bluetooth do celular.")
            return
        }
        if (!adapter.isMultipleAdvertisementSupported) {
            status.text = "BLE advertising não é suportado neste aparelho."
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
                runOnUiThread { status.text = "Anunciando BLE HID · aguardando projetor" }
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
        val protocolMode = BluetoothGattCharacteristic(protocolModeId,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_WRITE or
                BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_READ or BluetoothGattCharacteristic.PERMISSION_WRITE)
        protocolMode.value = byteArrayOf(0x01)
        service.addCharacteristic(protocolMode)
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
        ref.value = byteArrayOf(0x01, 0x01)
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
                runOnUiThread {
                    status.text = if (notificationsEnabled) "Projetor assinou o relatório HID · Controle pronto"
                    else "Projetor conectado · assinatura HID desativada"
                }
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
                protocolModeId -> byteArrayOf(0x01)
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
            toast("Aguardando conexão BLE HID com o projetor.")
            return
        }
        report.value = byteArrayOf(0x01, 0, 0, key.toByte(), 0, 0, 0, 0, 0)
        gattServer?.notifyCharacteristicChanged(device, report, false)
        report.value = byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0)
        gattServer?.notifyCharacteristicChanged(device, report, false)
    }

    private fun updateStatus() {
        val connection = if (connected != null) "Projetor conectado" else "Aguardando conexão do projetor"
        val notify = if (notificationsEnabled) "Controle pronto" else "Aguardando assinatura HID"
        status.text = "$connection\n$notify"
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