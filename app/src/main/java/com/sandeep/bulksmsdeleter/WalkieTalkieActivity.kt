package com.sandeep.bulksmsdeleter

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.spec.SecretKeySpec
import kotlin.math.abs

data class WalkiePeer(
    val id: String,
    val name: String,
    val host: String,
    val port: Int
)

/**
 * Offline Walkie-Talkie using Android's built-in NsdManager (mDNS/DNS-SD) discovery
 * and low-latency UDP PCM audio streaming (16 kHz mono), optionally encrypted with
 * AES-256-GCM authenticated encryption when both phones set the same Channel PIN.
 */
class WalkieTalkieActivity : AppCompatActivity() {

    private lateinit var topBar: LinearLayout
    private lateinit var tvStatus: TextView
    private lateinit var tvPeersHeader: TextView
    private lateinit var tvEmptyPeers: TextView
    private lateinit var tvMyIp: TextView
    private lateinit var peersGroup: ChipGroup
    private lateinit var tvChannelState: TextView
    private lateinit var tvSpeaker: TextView
    private lateinit var pttRing: View
    private lateinit var btnPtt: FrameLayout
    private lateinit var ivMic: ImageView
    private lateinit var levelBar: ProgressBar
    private lateinit var btnPin: MaterialButton

    private var nsdManager: NsdManager? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private val peers = ConcurrentHashMap<String, WalkiePeer>()
    private var selectedPeerId: String? = null // null = broadcast to all nearby peers
    private val deviceName: String by lazy { (Build.MODEL ?: "Android").take(22) }
    private val serviceInstanceName: String by lazy { "SMS-${deviceName.replace(" ", "-")}-${(1000..9999).random()}" }

    @Volatile private var channelKey: SecretKeySpec? = null
    private var udpSocket: DatagramSocket? = null
    private var rxThread: Thread? = null
    private var txThread: Thread? = null
    private val running = AtomicBoolean(false)
    private val transmitting = AtomicBoolean(false)
    @Volatile private var lastRxMillis = 0L

    private val micPermLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                Toast.makeText(this, "Microphone permission is needed to talk", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "Ready — hold button to talk", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_walkie_talkie)

        bindViews()
        applyInsets()
        stylePttIdle()
        wireControls()

        val localIp = findLocalIpv4()
        tvMyIp.text = if (localIp != null) "This phone IP: $localIp" else "Connect to Wi-Fi or hotspot for nearby audio"

        startNetworking()
        if (!hasMicPermission()) {
            micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopTransmitting()
        stopNetworking()
    }

    private fun bindViews() {
        topBar = findViewById(R.id.wt_topbar)
        tvStatus = findViewById(R.id.wt_tv_status)
        tvPeersHeader = findViewById(R.id.wt_tv_peers_header)
        tvEmptyPeers = findViewById(R.id.wt_tv_empty_peers)
        tvMyIp = findViewById(R.id.wt_tv_my_ip)
        peersGroup = findViewById(R.id.wt_peers_group)
        tvChannelState = findViewById(R.id.wt_tv_channel_state)
        tvSpeaker = findViewById(R.id.wt_tv_speaker)
        pttRing = findViewById(R.id.wt_ptt_ring)
        btnPtt = findViewById(R.id.wt_btn_ptt)
        ivMic = findViewById(R.id.wt_iv_mic)
        levelBar = findViewById(R.id.wt_level_bar)
        btnPin = findViewById(R.id.wt_btn_pin)
    }

    private fun applyInsets() {
        val root = findViewById<LinearLayout>(R.id.wt_root)
        val topBase = (8 * resources.displayMetrics.density).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            topBar.updatePadding(top = topBase + bars.top)
            root.updatePadding(bottom = bars.bottom)
            insets
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun wireControls() {
        findViewById<ImageButton>(R.id.wt_btn_back).setOnClickListener { finish() }
        findViewById<ImageButton>(R.id.wt_btn_rescan).setOnClickListener {
            restartDiscovery()
            Toast.makeText(this, "Scanning nearby phones…", Toast.LENGTH_SHORT).show()
        }
        btnPin.setOnClickListener { showPinDialog() }
        findViewById<MaterialButton>(R.id.wt_btn_add_ip).setOnClickListener { showAddIpDialog() }

        btnPtt.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (!hasMicPermission()) {
                        micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    } else if (peers.isEmpty()) {
                        Toast.makeText(this, "No nearby phone found yet — open Walkie-Talkie on the other phone", Toast.LENGTH_SHORT).show()
                    } else {
                        startTransmitting()
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    stopTransmitting()
                    true
                }
                else -> false
            }
        }
    }

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun stylePttIdle() {
        pttRing.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(this@WalkieTalkieActivity, R.color.gm_primary_container))
        }
        btnPtt.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(this@WalkieTalkieActivity, R.color.gm_primary))
        }
        ivMic.setColorFilter(ContextCompat.getColor(this, R.color.gm_on_primary))
        tvChannelState.text = "READY"
        tvChannelState.setTextColor(ContextCompat.getColor(this, R.color.gm_primary))
        tvSpeaker.text = if (peers.isEmpty()) "Waiting for nearby phone" else "Hold button to talk"
        levelBar.progress = 0
    }

    private fun stylePttTransmitting() {
        pttRing.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(this@WalkieTalkieActivity, R.color.gm_danger_container))
        }
        btnPtt.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(this@WalkieTalkieActivity, R.color.gm_danger))
        }
        ivMic.setColorFilter(ContextCompat.getColor(this, R.color.gm_on_danger))
        tvChannelState.text = "TRANSMITTING"
        tvChannelState.setTextColor(ContextCompat.getColor(this, R.color.gm_danger))
        val targetName = selectedPeerId?.let { peers[it]?.name } ?: "all nearby"
        tvSpeaker.text = "Talking to $targetName…"
    }

    private fun stylePttReceiving(sender: String) {
        pttRing.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(this@WalkieTalkieActivity, R.color.cat_bank_bg))
        }
        btnPtt.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(ContextCompat.getColor(this@WalkieTalkieActivity, R.color.cat_bank))
        }
        tvChannelState.text = "RECEIVING"
        tvChannelState.setTextColor(ContextCompat.getColor(this, R.color.cat_bank))
        tvSpeaker.text = "$sender is speaking…"
    }

    private fun showPinDialog() {
        val input = EditText(this).apply {
            hint = "4+ char secret PIN"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(48, 32, 48, 32)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Encrypted Channel PIN")
            .setMessage("Enter the same 4+ character PIN on both phones to encrypt voice audio with AES-256-GCM. Tampered or wrong-PIN packets are dropped automatically.")
            .setView(input)
            .setPositiveButton("Set PIN") { _, _ ->
                val pin = input.text.toString().trim()
                val key = AppSecurity.deriveChannelKey(pin)
                if (key == null) {
                    Toast.makeText(this, "PIN must be at least 4 characters", Toast.LENGTH_SHORT).show()
                } else {
                    channelKey = key
                    btnPin.text = "PIN ✓"
                    tvStatus.text = "Encrypted channel active (AES-256-GCM)"
                }
            }
            .setNeutralButton("Clear") { _, _ ->
                channelKey = null
                btnPin.text = "PIN"
                tvStatus.text = if (peers.isEmpty()) "Listening on Wi-Fi / Hotspot…" else "Connected • Ready"
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAddIpDialog() {
        val input = EditText(this).apply {
            hint = "e.g. 192.168.1.42"
            inputType = InputType.TYPE_CLASS_TEXT
            setPadding(48, 32, 48, 32)
        }
        MaterialAlertDialogBuilder(this)
            .setTitle("Add Phone by IP")
            .setMessage("Enter the IP address shown on the other phone's Walkie-Talkie screen.")
            .setView(input)
            .setPositiveButton("Connect") { _, _ ->
                val ip = input.text.toString().trim()
                if (ip.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$"))) {
                    val peer = WalkiePeer("manual:$ip", "Phone $ip", ip, AUDIO_PORT)
                    peers[peer.id] = peer
                    selectedPeerId = peer.id
                    renderPeers()
                } else {
                    Toast.makeText(this, "Enter a valid IPv4 address", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun renderPeers() {
        runOnUiThread {
            if (isFinishing || isDestroyed) return@runOnUiThread
            tvPeersHeader.text = "Nearby phones running SMS (${peers.size})"
            tvEmptyPeers.visibility = if (peers.isEmpty()) View.VISIBLE else View.GONE
            peersGroup.removeAllViews()

            if (peers.isNotEmpty()) {
                val allChip = makePeerChip("All (${peers.size})", selectedPeerId == null) {
                    selectedPeerId = null
                    renderPeers()
                }
                peersGroup.addView(allChip)
            }
            peers.values.sortedBy { it.name }.forEach { peer ->
                val chip = makePeerChip(peer.name, selectedPeerId == peer.id) {
                    selectedPeerId = peer.id
                    renderPeers()
                }
                peersGroup.addView(chip)
            }
            if (!transmitting.get() && System.currentTimeMillis() - lastRxMillis > 700L) {
                stylePttIdle()
            }
            tvStatus.text = if (peers.isEmpty()) "Listening on Wi-Fi / Hotspot…" else "Connected • Ready"
        }
    }

    private fun makePeerChip(label: String, checked: Boolean, onClick: () -> Unit): Chip {
        return Chip(this, null, com.google.android.material.R.attr.chipStyle).apply {
            id = View.generateViewId()
            text = label
            isCheckable = true
            isChecked = checked
            chipBackgroundColor = ContextCompat.getColorStateList(context, R.color.chip_bg_selector)
            setTextColor(ContextCompat.getColorStateList(context, R.color.chip_text_selector))
            chipStrokeWidth = 0f
            shapeAppearanceModel = shapeAppearanceModel.toBuilder()
                .setAllCornerSizes(18f * resources.displayMetrics.density)
                .build()
            isCheckedIconVisible = false
            setEnsureMinTouchTargetSize(false)
            textSize = 13f
            setOnClickListener { onClick() }
        }
    }

    private fun startNetworking() {
        running.set(true)
        try {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wifi?.createMulticastLock("sms_walkie_lock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        } catch (_: Exception) {
            // Safe if Wi-Fi unavailable
        }

        // Start UDP receiver thread for real-time incoming voice
        rxThread = Thread({
            try {
                val socket = DatagramSocket(AUDIO_PORT).apply { reuseAddress = true }
                udpSocket = socket
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(FRAME_BYTES * 2)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(SAMPLE_RATE)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track.play()

                val buf = ByteArray(2048)
                val packet = DatagramPacket(buf, buf.size)
                socket.soTimeout = 400
                while (running.get()) {
                    try {
                        socket.receive(packet)
                        if (packet.length <= 2) continue
                        val activeKey = channelKey
                        val payload: ByteArray
                        val payloadLen: Int
                        if (activeKey != null) {
                            // Require encrypted packet marker (0xE1) when PIN is enabled
                            if (packet.data[0].toInt() and 0xFF != ENCRYPTED_MAGIC) continue
                            val cipherBytes = packet.data.copyOfRange(1, packet.length)
                            val decrypted = AppSecurity.decryptPacket(cipherBytes, cipherBytes.size, activeKey) ?: continue
                            payload = decrypted
                            payloadLen = decrypted.size
                        } else {
                            // Ignore encrypted packets if receiver has no PIN set
                            if (packet.data[0].toInt() and 0xFF == ENCRYPTED_MAGIC) continue
                            payload = packet.data
                            payloadLen = packet.length
                        }
                        if (payloadLen <= 1) continue
                        val nameLen = payload[0].toInt() and 0xFF
                        if (1 + nameLen >= payloadLen) continue
                        val sender = String(payload, 1, nameLen, StandardCharsets.UTF_8)
                        val audioOffset = 1 + nameLen
                        val audioLen = payloadLen - audioOffset

                        // Register sender automatically if not already discovered via mDNS
                        val senderIp = packet.address?.hostAddress
                        if (senderIp != null && senderIp != findLocalIpv4() && peers.values.none { it.host == senderIp }) {
                            val autoPeer = WalkiePeer("udp:$senderIp", sender, senderIp, AUDIO_PORT)
                            peers[autoPeer.id] = autoPeer
                            renderPeers()
                        }

                        if (!transmitting.get()) {
                            lastRxMillis = System.currentTimeMillis()
                            val level = computePcmLevel(payload, audioOffset, audioLen)
                            track.write(payload, audioOffset, audioLen)
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed && !transmitting.get()) {
                                    stylePttReceiving(sender)
                                    levelBar.progress = level
                                }
                            }
                        }
                    } catch (_: java.net.SocketTimeoutException) {
                        if (!transmitting.get() && lastRxMillis > 0L && System.currentTimeMillis() - lastRxMillis > 700L) {
                            lastRxMillis = 0L
                            runOnUiThread {
                                if (!isFinishing && !isDestroyed && !transmitting.get()) {
                                    stylePttIdle()
                                }
                            }
                        }
                    }
                }
                track.stop()
                track.release()
            } catch (e: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        tvStatus.text = "Audio socket error: ${e.message ?: "check Wi-Fi"}"
                    }
                }
            }
        }, "wt-rx").apply { start() }

        // Start mDNS / NsdManager discovery + advertisement
        nsdManager = getSystemService(Context.NSD_SERVICE) as? NsdManager
        registerService()
        startDiscovery()
    }

    private fun stopNetworking() {
        running.set(false)
        try {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        } catch (_: Exception) {}
        try {
            registrationListener?.let { nsdManager?.unregisterService(it) }
        } catch (_: Exception) {}
        try {
            udpSocket?.close()
        } catch (_: Exception) {}
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Exception) {}
        rxThread = null
        udpSocket = null
    }

    private fun registerService() {
        val manager = nsdManager ?: return
        val info = NsdServiceInfo().apply {
            serviceName = serviceInstanceName
            serviceType = SERVICE_TYPE
            port = AUDIO_PORT
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(serviceInfo: NsdServiceInfo) {
                runOnUiThread { tvStatus.text = "Listening on Wi-Fi / Hotspot…" }
            }
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        try {
            manager.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {}
    }

    private fun startDiscovery() {
        val manager = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {}
            override fun onServiceFound(service: NsdServiceInfo) {
                if (service.serviceName == serviceInstanceName) return
                if (!service.serviceType.contains("_smswt")) return
                try {
                    @Suppress("DEPRECATION")
                    manager.resolveService(service, object : NsdManager.ResolveListener {
                        override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
                        override fun onServiceResolved(resolved: NsdServiceInfo) {
                            @Suppress("DEPRECATION")
                            val hostIp = resolved.host?.hostAddress ?: return
                            if (hostIp == findLocalIpv4()) return
                            val display = resolved.serviceName.removePrefix("SMS-").substringBeforeLast("-").replace("-", " ")
                            peers[resolved.serviceName] = WalkiePeer(
                                id = resolved.serviceName,
                                name = display.ifBlank { hostIp },
                                host = hostIp,
                                port = resolved.port.takeIf { it > 0 } ?: AUDIO_PORT
                            )
                            renderPeers()
                        }
                    })
                } catch (_: Exception) {}
            }
            override fun onServiceLost(service: NsdServiceInfo) {
                peers.remove(service.serviceName)
                if (selectedPeerId == service.serviceName) selectedPeerId = null
                renderPeers()
            }
            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {}
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        try {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        } catch (_: Exception) {}
    }

    private fun restartDiscovery() {
        try {
            discoveryListener?.let { nsdManager?.stopServiceDiscovery(it) }
        } catch (_: Exception) {}
        startDiscovery()
    }

    @SuppressLint("MissingPermission")
    private fun startTransmitting() {
        if (transmitting.getAndSet(true)) return
        stylePttTransmitting()

        val nameBytes = deviceName.toByteArray(StandardCharsets.UTF_8).take(40).toByteArray()
        val targets = selectedPeerId?.let { id -> peers[id]?.let { listOf(it) } } ?: peers.values.toList()
        if (targets.isEmpty()) {
            transmitting.set(false)
            stylePttIdle()
            return
        }

        txThread = Thread({
            var recorder: AudioRecord? = null
            try {
                val minBuf = AudioRecord.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(FRAME_BYTES * 2)

                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuf
                )
                recorder.startRecording()

                val pcm = ByteArray(FRAME_BYTES)
                val outBuf = ByteArray(1 + nameBytes.size + FRAME_BYTES)
                outBuf[0] = nameBytes.size.toByte()
                System.arraycopy(nameBytes, 0, outBuf, 1, nameBytes.size)
                val sendSocket = DatagramSocket()
                val addrs = targets.mapNotNull {
                    try { InetAddress.getByName(it.host) to it.port } catch (_: Exception) { null }
                }

                while (transmitting.get() && running.get()) {
                    val read = recorder.read(pcm, 0, pcm.size)
                    if (read > 0) {
                        System.arraycopy(pcm, 0, outBuf, 1 + nameBytes.size, read)
                        val plainLen = 1 + nameBytes.size + read
                        val activeKey = channelKey
                        val wireBytes: ByteArray
                        val wireLen: Int
                        if (activeKey != null) {
                            val plainSlice = outBuf.copyOfRange(0, plainLen)
                            val encrypted = AppSecurity.encryptPacket(plainSlice, activeKey)
                            wireBytes = ByteArray(1 + encrypted.size)
                            wireBytes[0] = ENCRYPTED_MAGIC.toByte()
                            System.arraycopy(encrypted, 0, wireBytes, 1, encrypted.size)
                            wireLen = wireBytes.size
                        } else {
                            wireBytes = outBuf
                            wireLen = plainLen
                        }
                        for ((addr, port) in addrs) {
                            try {
                                sendSocket.send(DatagramPacket(wireBytes, wireLen, addr, port))
                            } catch (_: Exception) {}
                        }
                        val level = computePcmLevel(pcm, 0, read)
                        runOnUiThread {
                            if (!isFinishing && !isDestroyed && transmitting.get()) {
                                levelBar.progress = level
                            }
                        }
                    }
                }
                sendSocket.close()
            } catch (_: Exception) {
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) {
                        Toast.makeText(this, "Could not start microphone", Toast.LENGTH_SHORT).show()
                    }
                }
            } finally {
                try {
                    recorder?.stop()
                    recorder?.release()
                } catch (_: Exception) {}
                transmitting.set(false)
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) stylePttIdle()
                }
            }
        }, "wt-tx").apply { start() }
    }

    private fun stopTransmitting() {
        transmitting.set(false)
    }

    private fun computePcmLevel(data: ByteArray, offset: Int, len: Int): Int {
        var peak = 0
        var i = offset
        while (i + 1 < offset + len) {
            val sample = (data[i].toInt() and 0xFF) or (data[i + 1].toInt() shl 8)
            val amp = abs(sample.toShort().toInt())
            if (amp > peak) peak = amp
            i += 2
        }
        return ((peak / 18000f) * 100f).toInt().coerceIn(0, 100)
    }

    private fun findLocalIpv4(): String? {
        return try {
            NetworkInterface.getNetworkInterfaces()?.toList()?.flatMap { it.inetAddresses.toList() }
                ?.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }
                ?.hostAddress
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val SERVICE_TYPE = "_smswt._tcp."
        private const val AUDIO_PORT = 45455
        private const val SAMPLE_RATE = 16000
        private const val FRAME_BYTES = 1280 // 40ms of 16-bit mono PCM @ 16kHz
        private const val ENCRYPTED_MAGIC = 0xE1
    }
}
