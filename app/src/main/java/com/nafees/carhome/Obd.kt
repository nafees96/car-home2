package com.nafees.carhome

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.pm.PackageManager
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/** Talks to an ELM327 Bluetooth OBD2 adapter (classic Bluetooth serial). One connection for the whole app. */
@SuppressLint("MissingPermission")
object Obd {
    @Volatile var status = "Not connected"
    @Volatile var rpm = -1
    @Volatile var speed = -1
    @Volatile var coolant = -999
    @Volatile var load = -1
    @Volatile var intake = -999
    @Volatile var fuel = -1
    @Volatile var throttle = -1
    @Volatile var volts = ""
    @Volatile var codes = ""
    @Volatile private var up = false
    @Volatile private var running = false
    @Volatile private var pending: String? = null
    private var socket: BluetoothSocket? = null
    private var thread: Thread? = null

    fun connected(): Boolean = up

    fun connect(dev: BluetoothDevice) {
        disconnect()
        running = true
        status = "Connecting to ${dev.name ?: dev.address}\u2026"
        val t = Thread { session(dev) }
        t.isDaemon = true
        thread = t
        t.start()
    }

    fun disconnect() {
        running = false
        up = false
        try { socket?.close() } catch (e: Exception) { /* already closed */ }
        socket = null
        status = "Not connected"
        clearValues()
    }

    /** Reconnects to the adapter chosen last time, if Bluetooth is on and nothing is connected yet. */
    @SuppressLint("MissingPermission")
    fun autoConnect(c: android.content.Context) {
        if (up || running) return
        val addr = Prefs.get(c).getString("obd_addr", null) ?: return
        if (android.os.Build.VERSION.SDK_INT >= 31 &&
            c.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != android.content.pm.PackageManager.PERMISSION_GRANTED) return
        try {
            val ad = BluetoothAdapter.getDefaultAdapter() ?: return
            if (!ad.isEnabled) return
            ad.bondedDevices.firstOrNull { it.address == addr }?.let { connect(it) }
        } catch (e: Exception) { /* try again next time */ }
    }

    fun readCodes() { pending = "READ" }
    fun clearCodes() { pending = "CLEAR" }

    private fun clearValues() {
        rpm = -1; speed = -1; coolant = -999; load = -1; intake = -999; fuel = -1; throttle = -1; volts = ""
    }

    private fun session(dev: BluetoothDevice) {
        try {
            val uuid = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
            try { BluetoothAdapter.getDefaultAdapter()?.cancelDiscovery() } catch (e: Exception) { /* ignore */ }
            var s = dev.createRfcommSocketToServiceRecord(uuid)
            try {
                s.connect()
            } catch (e: IOException) {
                try { s.close() } catch (x: Exception) { /* ignore */ }
                // some adapters only accept this older way of opening the serial channel
                val m = dev.javaClass.getMethod("createRfcommSocket", Int::class.javaPrimitiveType)
                s = m.invoke(dev, 1) as BluetoothSocket
                s.connect()
            }
            socket = s
            val inp = s.inputStream
            val out = s.outputStream
            status = "Setting up the adapter\u2026"
            cmd(inp, out, "ATZ", 4000)
            for (c in listOf("ATE0", "ATL0", "ATS1", "ATH0", "ATSP0")) cmd(inp, out, c, 2000)
            val probe = cmd(inp, out, "0100", 9000)
            if (!probe.contains("41")) {
                status = "Adapter found, but the car did not answer. Switch the ignition on."
            }
            up = true
            status = "Connected: ${dev.name ?: dev.address}"
            var n = 0
            while (running) {
                val p = pending
                if (p != null) {
                    pending = null
                    if (p == "READ") codes = readDtc(inp, out) else if (p == "CLEAR") { cmd(inp, out, "04", 4000); codes = "Codes cleared" }
                }
                pid(inp, out, "010C")?.let { if (it.size >= 2) rpm = (it[0] * 256 + it[1]) / 4 }
                pid(inp, out, "010D")?.let { if (it.isNotEmpty()) speed = it[0] }
                pid(inp, out, "0105")?.let { if (it.isNotEmpty()) coolant = it[0] - 40 }
                pid(inp, out, "0104")?.let { if (it.isNotEmpty()) load = it[0] * 100 / 255 }
                if (n % 4 == 0) {
                    pid(inp, out, "010F")?.let { if (it.isNotEmpty()) intake = it[0] - 40 }
                    pid(inp, out, "012F")?.let { if (it.isNotEmpty()) fuel = it[0] * 100 / 255 }
                    pid(inp, out, "0111")?.let { if (it.isNotEmpty()) throttle = it[0] * 100 / 255 }
                    val v = cmd(inp, out, "ATRV", 2000).trim()
                    if (v.endsWith("V")) volts = v
                }
                n++
            }
        } catch (e: Exception) {
            if (running) status = "Connection lost: ${e.message ?: "no answer"}"
        } finally {
            up = false
            running = false
            try { socket?.close() } catch (e: Exception) { /* ignore */ }
            socket = null
            clearValues()
        }
    }

    private fun cmd(inp: InputStream, out: OutputStream, c: String, timeoutMs: Int): String {
        while (inp.available() > 0) inp.read()   // drop leftovers
        out.write((c + "\r").toByteArray())
        out.flush()
        val sb = StringBuilder()
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end && running) {
            if (inp.available() > 0) {
                val ch = inp.read()
                if (ch < 0) break
                if (ch.toChar() == '>') break
                sb.append(ch.toChar())
            } else {
                Thread.sleep(15)
            }
        }
        return sb.toString().replace('\r', ' ').replace('\n', ' ').trim()
    }

    /** Returns the data bytes of a mode 01 answer, or null when the car says NO DATA. */
    private fun pid(inp: InputStream, out: OutputStream, request: String): List<Int>? {
        val resp = cmd(inp, out, request, 1500)
        val tokens = resp.split(" ").filter { it.isNotEmpty() }
        val want = request.substring(2)
        for (i in 0 until tokens.size - 1) {
            if (tokens[i] == "41" && tokens[i + 1].equals(want, ignoreCase = true)) {
                return tokens.drop(i + 2).mapNotNull { it.toIntOrNull(16) }
            }
        }
        return null
    }

    private fun readDtc(inp: InputStream, out: OutputStream): String {
        val resp = cmd(inp, out, "03", 5000)
        val tokens = resp.split(" ").filter { it.length == 2 && it.toIntOrNull(16) != null }
        val at = tokens.indexOf("43")
        if (at < 0) return "No answer. Is the ignition on?"
        var bytes = tokens.drop(at + 1).map { it.toInt(16) }
        if (bytes.size % 2 == 1) bytes = bytes.drop(1)   // some cars send a count byte first
        val found = ArrayList<String>()
        var i = 0
        while (i + 1 < bytes.size) {
            val a = bytes[i]
            val b = bytes[i + 1]
            if (a != 0 || b != 0) {
                val letter = "PCBU"[(a shr 6) and 3]
                found.add(String.format("%c%d%X%02X", letter, (a shr 4) and 3, a and 15, b))
            }
            i += 2
        }
        return if (found.isEmpty()) "No fault codes stored" else found.joinToString("   ")
    }
}

class ObdActivity : BaseActivity() {
    override val screenTitle = "Car data (OBD2)"
    private lateinit var statusTv: TextView
    private lateinit var values: TextView
    private lateinit var codesTv: TextView
    private lateinit var devList: LinearLayout

    override fun buildContent(): View {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.HORIZONTAL
        root.setPadding(dp(10), dp(2), dp(10), dp(10))

        // left: paired adapters
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(label("Pick your adapter", 15f, pal.sub))
        val sv = ScrollView(this)
        devList = LinearLayout(this)
        devList.orientation = LinearLayout.VERTICAL
        sv.addView(devList)
        left.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        left.addView(label("Pair the adapter first in the phone's Bluetooth settings (PIN is usually 1234 or 0000).", 11f, pal.sub))
        root.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))

        // right: live values and fault codes
        val right = LinearLayout(this)
        right.orientation = LinearLayout.VERTICAL
        right.setPadding(dp(10), 0, 0, 0)
        statusTv = label("", 16f, pal.accent, true)
        right.addView(statusTv)
        values = label("", 22f, pal.text)
        values.background = roundBg(pal.card, 14)
        values.setPadding(dp(14), dp(10), dp(14), dp(10))
        right.addView(values, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.6f))
        codesTv = label("", 16f, pal.text)
        codesTv.setPadding(dp(4), dp(6), dp(4), dp(6))
        right.addView(codesTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.7f))
        val btns = LinearLayout(this)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.addView(btn("Read fault codes") { if (Obd.connected()) { codesTv.text = "Reading\u2026"; Obd.readCodes() } else toast("Connect to the adapter first") }, btnLp())
        btns.addView(btn("Clear codes") { confirmClear() }, btnLp())
        btns.addView(btn("Disconnect") { Obd.disconnect() }, btnLp())
        right.addView(btns, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)))
        root.addView(right, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.8f))
        return root
    }

    private fun btnLp(): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        lp.setMargins(dp(3), dp(3), dp(3), dp(3))
        return lp
    }

    private fun btn(text: String, onClick: () -> Unit): TextView {
        val b = label(text, 15f, pal.text, true)
        b.gravity = Gravity.CENTER
        b.background = pressable(pal.card, pal.accent, 12)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun confirmClear() {
        if (!Obd.connected()) { toast("Connect to the adapter first"); return }
        AlertDialog.Builder(this)
            .setTitle("Clear fault codes?")
            .setMessage("This also turns off the check-engine light until the fault comes back. Only do it if you have noted the codes.")
            .setPositiveButton("Clear") { _, _ -> Obd.clearCodes() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun hasBtPermission(): Boolean =
        Build.VERSION.SDK_INT < 31 || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    override fun onResume() {
        super.onResume()
        if (!hasBtPermission()) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), 21)
        } else {
            listDevices()
        }
        ui.post(tick)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (hasBtPermission()) listDevices() else toast("Bluetooth permission is needed to reach the adapter")
    }

    @SuppressLint("MissingPermission")
    private fun listDevices() {
        devList.removeAllViews()
        val adapter = BluetoothAdapter.getDefaultAdapter()
        if (adapter == null) { devList.addView(label("This phone has no Bluetooth", 16f, pal.text)); return }
        if (!adapter.isEnabled) { devList.addView(label("Turn Bluetooth on, then come back here", 16f, pal.text)); return }
        val saved = Prefs.get(this).getString("obd_addr", null)
        val paired = try { adapter.bondedDevices.toList() } catch (e: Exception) { emptyList() }
        if (paired.isEmpty()) devList.addView(label("No paired devices yet", 16f, pal.text))
        for (d in paired) {
            val row = btn((if (d.address == saved) "\u2605 " else "") + (d.name ?: d.address)) {
                Prefs.get(this).edit().putString("obd_addr", d.address).apply()
                Obd.connect(d)
            }
            row.textSize = 17f
            row.setPadding(dp(12), 0, dp(12), 0)
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52))
            lp.setMargins(0, dp(3), 0, dp(3))
            devList.addView(row, lp)
        }
        // reconnect to the adapter used last time
        if (saved != null && !Obd.connected() && Obd.status == "Not connected") {
            paired.firstOrNull { it.address == saved }?.let { Obd.connect(it) }
        }
    }

    private val tick = object : Runnable {
        override fun run() {
            statusTv.text = Obd.status
            if (Obd.connected()) {
                val sb = StringBuilder()
                sb.append("Engine speed   ").append(if (Obd.rpm >= 0) "${Obd.rpm} rpm" else "--").append('\n')
                sb.append("Vehicle speed  ").append(if (Obd.speed >= 0) "${Obd.speed} km/h" else "--").append('\n')
                sb.append("Coolant        ").append(if (Obd.coolant > -100) "${Obd.coolant} \u00B0C" else "--").append('\n')
                sb.append("Engine load    ").append(if (Obd.load >= 0) "${Obd.load} %" else "--").append('\n')
                sb.append("Intake air     ").append(if (Obd.intake > -100) "${Obd.intake} \u00B0C" else "--").append('\n')
                sb.append("Fuel level     ").append(if (Obd.fuel >= 0) "${Obd.fuel} %" else "not reported").append('\n')
                sb.append("Throttle       ").append(if (Obd.throttle >= 0) "${Obd.throttle} %" else "--").append('\n')
                sb.append("Battery        ").append(if (Obd.volts.isNotEmpty()) Obd.volts else "--")
                values.text = sb.toString()
            } else {
                values.text = "Connect to your ELM327 adapter on the left.\nThe car's ignition must be on."
            }
            codesTv.text = Obd.codes
            ui.postDelayed(this, 500)
        }
    }
}
