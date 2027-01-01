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
    @Volatile var maf = -1f            // g/s
    @Volatile var timing = -999f       // degrees
    @Volatile var oil = -999           // C
    @Volatile var ambient = -999       // C
    @Volatile var manifold = -1        // kPa
    @Volatile var baro = -1            // kPa
    @Volatile var trimShort = -999f    // %
    @Volatile var trimLong = -999f     // %
    @Volatile var fuelRate = -1f       // L/h (from the car, or worked out from the air flow)
    @Volatile var rpmPeak = 0
    @Volatile var speedPeak = 0
    @Volatile var coolantPeak = -999
    @Volatile var fuelUsedL = 0f       // litres burnt since connecting
    @Volatile var distKm = 0f          // km driven since connecting
    private var lastTick = 0L
    @Volatile private var rateFromCar = false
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
        maf = -1f; timing = -999f; oil = -999; ambient = -999; manifold = -1; baro = -1
        trimShort = -999f; trimLong = -999f; fuelRate = -1f
    }

    fun resetPeaks() { rpmPeak = 0; speedPeak = 0; coolantPeak = -999; fuelUsedL = 0f; distKm = 0f }

    /** Litres per 100 km right now (or -1 when it cannot be worked out). */
    fun lPer100(): Float = if (fuelRate >= 0f && speed > 5) fuelRate * 100f / speed else -1f

    /** Average litres per 100 km since connecting. */
    fun avgLPer100(): Float = if (distKm > 0.3f) fuelUsedL * 100f / distKm else -1f

    private fun integrate() {
        val now = System.currentTimeMillis()
        if (lastTick != 0L) {
            val dt = ((now - lastTick).coerceAtMost(3000L)) / 3600000f   // hours
            if (fuelRate >= 0f) fuelUsedL += fuelRate * dt
            if (speed > 0) distKm += speed * dt
        }
        lastTick = now
        if (rpm > rpmPeak) rpmPeak = rpm
        if (speed > speedPeak) speedPeak = speed
        if (coolant > coolantPeak) coolantPeak = coolant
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
                pid(inp, out, "0110")?.let { if (it.size >= 2) maf = (it[0] * 256 + it[1]) / 100f }
                if (n % 4 == 0) {
                    pid(inp, out, "015E")?.let { if (it.size >= 2) { fuelRate = (it[0] * 256 + it[1]) / 20f; rateFromCar = true } }
                    pid(inp, out, "010F")?.let { if (it.isNotEmpty()) intake = it[0] - 40 }
                    pid(inp, out, "012F")?.let { if (it.isNotEmpty()) fuel = it[0] * 100 / 255 }
                    pid(inp, out, "0111")?.let { if (it.isNotEmpty()) throttle = it[0] * 100 / 255 }
                    pid(inp, out, "010B")?.let { if (it.isNotEmpty()) manifold = it[0] }
                    pid(inp, out, "0133")?.let { if (it.isNotEmpty()) baro = it[0] }
                    pid(inp, out, "0146")?.let { if (it.isNotEmpty()) ambient = it[0] - 40 }
                    pid(inp, out, "015C")?.let { if (it.isNotEmpty()) oil = it[0] - 40 }
                    pid(inp, out, "010E")?.let { if (it.isNotEmpty()) timing = it[0] / 2f - 64f }
                    pid(inp, out, "0106")?.let { if (it.isNotEmpty()) trimShort = (it[0] - 128) * 100f / 128f }
                    pid(inp, out, "0107")?.let { if (it.isNotEmpty()) trimLong = (it[0] - 128) * 100f / 128f }
                    val v = cmd(inp, out, "ATRV", 2000).trim()
                    if (v.endsWith("V")) volts = v
                }
                // no fuel-rate PID? work it out from the air flow (petrol, air:fuel 14.7, 745 g/L)
                if (maf >= 0f && !rateFromCar) fuelRate = maf * 3600f / (14.7f * 745f)
                integrate()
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

    private val dtcInfo = mapOf(
        "P0011" to "Camshaft timing over-advanced", "P0016" to "Crank and camshaft position mismatch",
        "P0087" to "Fuel rail pressure too low", "P0100" to "Air flow sensor circuit", "P0101" to "Air flow sensor out of range",
        "P0102" to "Air flow sensor low input", "P0103" to "Air flow sensor high input", "P0105" to "Manifold pressure sensor circuit",
        "P0110" to "Intake air temperature sensor circuit", "P0115" to "Coolant temperature sensor circuit",
        "P0116" to "Coolant temperature out of range", "P0117" to "Coolant temperature sensor low", "P0118" to "Coolant temperature sensor high",
        "P0120" to "Throttle position sensor circuit", "P0121" to "Throttle sensor out of range", "P0125" to "Engine slow to warm up",
        "P0128" to "Thermostat stuck open", "P0130" to "Oxygen sensor bank 1 sensor 1 circuit", "P0133" to "Oxygen sensor slow response",
        "P0135" to "Oxygen sensor heater circuit", "P0136" to "Oxygen sensor bank 1 sensor 2 circuit", "P0141" to "Oxygen sensor 2 heater circuit",
        "P0171" to "Fuel mixture too lean (bank 1)", "P0172" to "Fuel mixture too rich (bank 1)", "P0174" to "Fuel mixture too lean (bank 2)",
        "P0191" to "Fuel rail pressure sensor range", "P0201" to "Injector 1 circuit", "P0300" to "Random or multiple misfire",
        "P0301" to "Cylinder 1 misfire", "P0302" to "Cylinder 2 misfire", "P0303" to "Cylinder 3 misfire", "P0304" to "Cylinder 4 misfire",
        "P0325" to "Knock sensor circuit", "P0335" to "Crankshaft position sensor circuit", "P0340" to "Camshaft position sensor circuit",
        "P0400" to "EGR flow problem", "P0401" to "EGR flow too low", "P0420" to "Catalyst efficiency low (bank 1)",
        "P0430" to "Catalyst efficiency low (bank 2)", "P0440" to "Fuel vapour (EVAP) system fault", "P0442" to "EVAP small leak",
        "P0455" to "EVAP large leak, check the fuel cap", "P0456" to "EVAP very small leak", "P0500" to "Vehicle speed sensor",
        "P0505" to "Idle control system", "P0507" to "Idle speed higher than expected", "P0562" to "System voltage low",
        "P0563" to "System voltage high", "P0601" to "Engine computer memory error", "P0606" to "Engine computer processor fault",
        "P0700" to "Transmission control system fault", "P0715" to "Transmission input speed sensor", "P2096" to "Catalyst: post-cat mixture too lean",
        "P2187" to "Mixture too lean at idle", "P2279" to "Air leak in the intake system", "U0100" to "Lost contact with the engine computer",
        "C0035" to "Wheel speed sensor front left", "C0040" to "Wheel speed sensor front right", "B0001" to "Driver airbag circuit"
    )

    fun describe(code: String): String = dtcInfo[code] ?: when {
        code.startsWith("P0") -> "Generic engine / emission fault"
        code.startsWith("P1") -> "Maker-specific engine fault"
        code.startsWith("P2") -> "Generic engine fault (fuel / air)"
        code.startsWith("P3") -> "Engine / transmission fault"
        code.startsWith("C") -> "Chassis fault (brakes, steering)"
        code.startsWith("B") -> "Body fault (airbags, locks, climate)"
        code.startsWith("U") -> "Network / communication fault"
        else -> "Unknown fault"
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
        return if (found.isEmpty()) "No fault codes stored" else found.joinToString("\n") { it + "  " + describe(it) }
    }
}

class ObdActivity : BaseActivity() {
    override val screenTitle = "Car data (OBD2)"
    private lateinit var statusTv: TextView
    private val tiles = ArrayList<Pair<TextView, () -> String>>()
    private lateinit var hint: TextView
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
        hint = label("", 15f, pal.sub)
        hint.setPadding(dp(4), dp(2), dp(4), dp(4))
        right.addView(hint)
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        fun f(v: Float, d: Int = 1) = String.format("%.${d}f", v)
        val defs = listOf<Pair<String, () -> String>>(
            "RPM" to { if (Obd.rpm >= 0) "${Obd.rpm}" else "--" },
            "SPEED km/h" to { if (Obd.speed >= 0) "${Obd.speed}" else "--" },
            "COOLANT \u00B0C" to { if (Obd.coolant > -100) "${Obd.coolant}" else "--" },
            "LOAD %" to { if (Obd.load >= 0) "${Obd.load}" else "--" },
            "THROTTLE %" to { if (Obd.throttle >= 0) "${Obd.throttle}" else "--" },
            "BATTERY" to { if (Obd.volts.isNotEmpty()) Obd.volts else "--" },
            "INTAKE AIR \u00B0C" to { if (Obd.intake > -100) "${Obd.intake}" else "--" },
            "AMBIENT \u00B0C" to { if (Obd.ambient > -100) "${Obd.ambient}" else "--" },
            "OIL \u00B0C" to { if (Obd.oil > -100) "${Obd.oil}" else "--" },
            "FUEL LEVEL %" to { if (Obd.fuel >= 0) "${Obd.fuel}" else "--" },
            "AIR FLOW g/s" to { if (Obd.maf >= 0f) f(Obd.maf) else "--" },
            "MANIFOLD kPa" to { if (Obd.manifold >= 0) "${Obd.manifold}" else "--" },
            "TIMING \u00B0" to { if (Obd.timing > -900f) f(Obd.timing) else "--" },
            "FUEL TRIM S/L %" to { if (Obd.trimShort > -900f) f(Obd.trimShort, 0) + " / " + (if (Obd.trimLong > -900f) f(Obd.trimLong, 0) else "--") else "--" },
            "USE NOW L/100" to { val l = Obd.lPer100(); if (l >= 0f) f(l) else if (Obd.fuelRate >= 0f) f(Obd.fuelRate) + " L/h" else "--" },
            "TRIP AVG L/100" to { val l = Obd.avgLPer100(); if (l >= 0f) f(l) else "--" },
            "TRIP km" to { f(Obd.distKm) },
            "FUEL USED L" to { f(Obd.fuelUsedL, 2) },
            "PEAK RPM" to { "${Obd.rpmPeak}" },
            "PEAK km/h" to { "${Obd.speedPeak}" }
        )
        var row: LinearLayout? = null
        for ((i, d) in defs.withIndex()) {
            if (i % 3 == 0) {
                row = LinearLayout(this)
                grid.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
            val t = label("", 20f, pal.text, true)
            t.gravity = Gravity.CENTER
            t.background = roundBg(pal.card, 12)
            t.setPadding(dp(4), dp(8), dp(4), dp(8))
            val lp = LinearLayout.LayoutParams(0, -2, 1f)
            lp.setMargins(dp(3), dp(3), dp(3), dp(3))
            row!!.addView(t, lp)
            tiles.add(t to { d.second() })
            t.tag = d.first
        }
        val sv2 = ScrollView(this)
        sv2.addView(grid)
        right.addView(sv2, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.6f))
        codesTv = label("", 16f, pal.text)
        codesTv.setPadding(dp(4), dp(6), dp(4), dp(6))
        codesTv.textSize = 14f
        val csv = ScrollView(this)
        csv.addView(codesTv)
        right.addView(csv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 0.9f))
        val btns = LinearLayout(this)
        btns.orientation = LinearLayout.HORIZONTAL
        btns.addView(btn("Read fault codes") { if (Obd.connected()) { codesTv.text = "Reading\u2026"; Obd.readCodes() } else toast("Connect to the adapter first") }, btnLp())
        btns.addView(btn("Clear codes") { confirmClear() }, btnLp())
        btns.addView(btn("Reset trip") { Obd.resetPeaks() }, btnLp())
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
                hint.text = "Unsupported sensors show --  |  Fuel figures are an estimate"
                for ((t, v) in tiles) {
                    val name = t.tag as String
                    val ss = android.text.SpannableString(name + "\n" + v())
                    ss.setSpan(android.text.style.RelativeSizeSpan(0.55f), 0, name.length, 0)
                    ss.setSpan(android.text.style.ForegroundColorSpan(pal.sub), 0, name.length, 0)
                    t.text = ss
                }
            } else {
                hint.text = "Connect to your ELM327 adapter on the left. The ignition must be on."
                for ((t, _) in tiles) t.text = (t.tag as String) + "\n--"
            }
            codesTv.text = Obd.codes
            ui.postDelayed(this, 500)
        }
    }
}
