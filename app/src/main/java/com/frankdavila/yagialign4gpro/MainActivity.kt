package com.frankdavila.yagialign4gpro

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Vibrator
import android.os.VibrationEffect
import android.telephony.*
import android.webkit.*
import androidx.webkit.WebViewAssetLoader
import android.view.Surface
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity(), SensorEventListener {
    private lateinit var web: WebView
    private lateinit var assetLoader: WebViewAssetLoader
    private lateinit var sensorManager: SensorManager
    private var rotationSensor: Sensor? = null
    private var locationManager: LocationManager? = null
    private val cellHandler = Handler(Looper.getMainLooper())
    private var cellScanRunning = false
    private val permissionRequest = 41
    private val cellLookupExecutor = Executors.newSingleThreadExecutor()
    private val lookupInFlight = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        setContentView(web)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        locationManager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        assetLoader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
        web.settings.javaScriptEnabled = true
        web.settings.javaScriptCanOpenWindowsAutomatically = true
        web.settings.loadsImagesAutomatically = true
        web.settings.allowFileAccess = false
        web.settings.allowContentAccess = false
        web.settings.domStorageEnabled = true
        web.settings.databaseEnabled = true
        web.settings.setGeolocationEnabled(true)
        web.webChromeClient = object : WebChromeClient() {
            override fun onGeolocationPermissionsShowPrompt(origin: String?, callback: GeolocationPermissions.Callback?) {
                val allowed = hasLocationPermission()
                callback?.invoke(origin, allowed, false)
                if (!allowed) requestRuntimePermissions()
            }
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                return assetLoader.shouldInterceptRequest(request.url)
            }
            override fun onPageFinished(view: WebView, url: String) {
                super.onPageFinished(view, url)
                view.evaluateJavascript("window.dispatchEvent(new Event('nativeBridgeReady'));", null)
            }
        }
        web.addJavascriptInterface(NativeBridge(this), "AndroidBridge")
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        requestRuntimePermissions()
        if (hasLocationPermission()) startLocation()
    }

    private fun hasLocationPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun requestRuntimePermissions() {
        val needed = mutableListOf<String>()
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE).forEach {
            if (ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED) needed.add(it)
        }
        if (needed.isNotEmpty()) ActivityCompat.requestPermissions(this, needed.toTypedArray(), permissionRequest)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == permissionRequest) {
            if (hasLocationPermission()) startLocation()
            if (hasLocationPermission()) startCellSignal()
        }
    }

    private fun startLocation() {
        try {
            val provider = if (locationManager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true)
                LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            if (!hasLocationPermission()) return
            locationManager?.requestLocationUpdates(provider, 1000L, 0f, object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    val js = "window.dispatchEvent(new CustomEvent('nativeLocation',{detail:{latitude:${location.latitude},longitude:${location.longitude},accuracy:${location.accuracy},altitude:${location.altitude}}}));"
                    runOnUiThread { web.evaluateJavascript(js, null) }
                }
            })
        } catch (_: Exception) {}
    }

    fun startCompass() {
        rotationSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
            val matrix = FloatArray(9); val adjusted = FloatArray(9); val orientation = FloatArray(3)
            SensorManager.getRotationMatrixFromVector(matrix, event.values)
            val axisX: Int; val axisY: Int
            when (windowManager.defaultDisplay.rotation) {
                Surface.ROTATION_90 -> { axisX = SensorManager.AXIS_Y; axisY = SensorManager.AXIS_MINUS_X }
                Surface.ROTATION_180 -> { axisX = SensorManager.AXIS_MINUS_X; axisY = SensorManager.AXIS_MINUS_Y }
                Surface.ROTATION_270 -> { axisX = SensorManager.AXIS_MINUS_Y; axisY = SensorManager.AXIS_X }
                else -> { axisX = SensorManager.AXIS_X; axisY = SensorManager.AXIS_Y }
            }
            SensorManager.remapCoordinateSystem(matrix, axisX, axisY, adjusted)
            SensorManager.getOrientation(adjusted, orientation)
            val azimuth = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0)
            val js = "window.dispatchEvent(new CustomEvent('nativeCompass',{detail:{heading:$azimuth,alpha:${(360.0-azimuth+360.0)%360.0},absolute:true}}));"
            runOnUiThread { web.evaluateJavascript(js, null) }
        }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun safeInt(value: Int): Any = if (value == Int.MAX_VALUE || value == Int.MIN_VALUE) JSONObject.NULL else value
    private fun safeLong(value: Long): Any = if (value == Long.MAX_VALUE || value == Long.MIN_VALUE) JSONObject.NULL else value

    private fun cellToJson(info: CellInfo): JSONObject {
        val out = JSONObject()
        val tech: String
        val id = JSONObject()
        val sig = JSONObject()
        var genericDbm = Int.MIN_VALUE
        when (info) {
            is CellInfoLte -> {
                tech = "LTE"; val c = info.cellIdentity; val s = info.cellSignalStrength
                id.put("ci", safeInt(c.ci)).put("tac", safeInt(c.tac)).put("pci", safeInt(c.pci)).put("earfcn", safeInt(c.earfcn)).put("mcc", safeInt(c.mcc)).put("mnc", safeInt(c.mnc))
                genericDbm = s.dbm
                sig.put("rsrp", safeInt(s.rsrp)).put("rsrq", safeInt(s.rsrq)).put("rssnr", safeInt(s.rssnr)).put("rssi", safeInt(s.dbm)).put("timingAdvance", safeInt(s.timingAdvance))
            }
            is CellInfoNr -> {
                tech = "NR5G"; val c = info.cellIdentity as CellIdentityNr; val s = info.cellSignalStrength as CellSignalStrengthNr
                id.put("nci", safeLong(c.nci)).put("tac", safeInt(c.tac)).put("pci", safeInt(c.pci)).put("nrarfcn", safeInt(c.nrarfcn)).put("mcc", c.mccString ?: JSONObject.NULL).put("mnc", c.mncString ?: JSONObject.NULL)
                genericDbm = s.dbm
                sig.put("ssRsrp", safeInt(s.ssRsrp)).put("ssRsrq", safeInt(s.ssRsrq)).put("ssSinr", safeInt(s.ssSinr)).put("rsrp", safeInt(s.ssRsrp)).put("rsrq", safeInt(s.ssRsrq)).put("sinr", safeInt(s.ssSinr)).put("rssi", safeInt(s.dbm))
            }
            is CellInfoWcdma -> {
                tech = "WCDMA"; val c = info.cellIdentity; val s = info.cellSignalStrength
                id.put("cid", safeInt(c.cid)).put("lac", safeInt(c.lac)).put("psc", safeInt(c.psc)).put("uarfcn", safeInt(c.uarfcn)).put("mcc", safeInt(c.mcc)).put("mnc", safeInt(c.mnc))
                genericDbm = s.dbm
                sig.put("rscp", safeInt(s.dbm)).put("rssi", safeInt(s.dbm))
            }
            is CellInfoGsm -> {
                tech = "GSM"; val c = info.cellIdentity; val s = info.cellSignalStrength
                id.put("cid", safeInt(c.cid)).put("lac", safeInt(c.lac)).put("arfcn", safeInt(c.arfcn)).put("bsic", safeInt(c.bsic)).put("mcc", safeInt(c.mcc)).put("mnc", safeInt(c.mnc))
                genericDbm = s.dbm
                sig.put("rssi", safeInt(s.dbm))
            }
            is CellInfoCdma -> {
                tech = "CDMA"; val c = info.cellIdentity; val s = info.cellSignalStrength
                id.put("basestationId", safeInt(c.basestationId)).put("networkId", safeInt(c.networkId)).put("systemId", safeInt(c.systemId))
                genericDbm = s.dbm
                sig.put("dbm", safeInt(s.dbm)).put("ecio", safeInt(s.cdmaEcio))
            }
            else -> { tech = "UNKNOWN" }
        }
        out.put("technology", tech).put("registered", info.isRegistered).put("identity", id).put("signal", sig)
            .put("dbm", safeInt(genericDbm)).put("timestampNanos", info.timeStamp).put("timestampMillis", System.currentTimeMillis())
        return out
    }

    private fun lookupRegisteredCell(cell: JSONObject) {
        val apiKey = BuildConfig.OPENCELLID_API_KEY.trim()
        if (apiKey.isEmpty()) return
        val identity = cell.optJSONObject("identity") ?: return
        val technology = cell.optString("technology", "").uppercase()
        val mcc = identity.optString("mcc", "").toIntOrNull() ?: return
        val mnc = identity.optString("mnc", "").toIntOrNull() ?: return
        val area = if (technology == "NR5G") identity.optString("tac", "") else
            identity.optString("tac", identity.optString("lac", ""))
        val cellId = when (technology) {
            "LTE" -> identity.optString("ci", "")
            "NR5G" -> identity.optString("nci", "")
            else -> identity.optString("cid", "")
        }
        val areaId = area.toLongOrNull() ?: return
        val fullCellId = cellId.toLongOrNull() ?: return
        if (areaId < 0 || fullCellId <= 0) return
        val key = "$technology-$mcc-$mnc-$areaId-$fullCellId"
        val prefs = getSharedPreferences("cell_location_cache", Context.MODE_PRIVATE)
        val cached = prefs.getString(key, null)
        if (cached != null) {
            try {
                val result = JSONObject(cached).put("cache", true).put("cellKey", key)
                dispatchCellLocation(result)
                return
            } catch (_: Exception) { }
        }
        val lastMiss = prefs.getLong("$key:miss", 0L)
        if (System.currentTimeMillis() - lastMiss < 6L * 60L * 60L * 1000L) {
            dispatchCellLocation(JSONObject().put("available", false).put("cellKey", key).put("cache", true))
            return
        }
        synchronized(lookupInFlight) { if (!lookupInFlight.add(key)) return }
        cellLookupExecutor.execute {
            var connection: HttpURLConnection? = null
            try {
                val radio = when (technology) { "LTE" -> "LTE"; "NR5G" -> "NR"; "WCDMA" -> "UMTS"; "GSM" -> "GSM"; else -> "" }
                val query = "key=${URLEncoder.encode(apiKey, "UTF-8")}&mcc=$mcc&mnc=$mnc&lac=$areaId&cellid=$fullCellId" +
                    (if (radio.isNotEmpty()) "&radio=$radio" else "") + "&format=json"
                connection = (URL("https://opencellid.org/cell/get?$query").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000; readTimeout = 10000; requestMethod = "GET"
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val result = JSONObject(body)
                val lat = result.optDouble("lat", Double.NaN)
                val lon = result.optDouble("lon", Double.NaN)
                if (lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0) {
                    result.put("technology", technology).put("cellKey", key).put("cache", false)
                    prefs.edit().putString(key, result.toString()).apply()
                    dispatchCellLocation(result)
                } else {
                    prefs.edit().putLong("$key:miss", System.currentTimeMillis()).apply()
                    dispatchCellLocation(JSONObject().put("available", false).put("cellKey", key))
                }
            } catch (_: Exception) {
                prefs.edit().putLong("$key:miss", System.currentTimeMillis()).apply()
                dispatchCellLocation(JSONObject().put("available", false).put("cellKey", key))
            } finally {
                connection?.disconnect()
                synchronized(lookupInFlight) { lookupInFlight.remove(key) }
            }
        }
    }

    private fun dispatchCellLocation(result: JSONObject) {
        runOnUiThread {
            if (::web.isInitialized) web.evaluateJavascript(
                "window.dispatchEvent(new CustomEvent('nativeCellLocation',{detail:${result}}));", null
            )
        }
    }

    private fun publishCellInfo(infos: List<CellInfo>?, source: String) {
        val cells = JSONArray()
        infos?.forEach { try { cells.put(cellToJson(it)) } catch (_: Exception) {} }
        val registered = (0 until cells.length()).mapNotNull { i -> cells.optJSONObject(i)?.takeIf { it.optBoolean("registered") } }.firstOrNull()
        val payload = JSONObject().put("cells", cells).put("count", cells.length()).put("source", source)
            .put("updatedAt", System.currentTimeMillis()).put("status", if (cells.length() == 0) "SIN CELDAS DISPONIBLES" else "LECTURA ACTUALIZADA")
        if (registered != null) {
            lookupRegisteredCell(registered)
            payload.put("serving", registered)
            val sig = registered.optJSONObject("signal") ?: JSONObject()
            payload.put("rsrp", sig.opt("rsrp")).put("rsrq", sig.opt("rsrq"))
                .put("rssnr", sig.opt("rssnr") ?: sig.opt("sinr")).put("networkType", registered.optString("technology"))
        }
        val js = "window.renderNativeCellInfo && window.renderNativeCellInfo(${JSONObject.quote(payload.toString())});"
        runOnUiThread { if (::web.isInitialized) web.evaluateJavascript(js, null) }
    }

    fun startCellSignal() {
        if (cellScanRunning) return
        if (!hasLocationPermission()) { publishCellInfo(emptyList(), "PERMISO DE UBICACIÓN REQUERIDO"); return }
        cellScanRunning = true
        val tm = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        val scan = object : Runnable {
            override fun run() {
                try {
                    val cached = tm.allCellInfo
                    publishCellInfo(cached, "LECTURA DEL MÓDEM")
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        tm.requestCellInfoUpdate(mainExecutor, object : TelephonyManager.CellInfoCallback() {
                            override fun onCellInfo(infos: MutableList<CellInfo>) { publishCellInfo(infos, "ACTUALIZACIÓN DEL MÓDEM") }
                            override fun onError(errorCode: Int, detail: Throwable?) { publishCellInfo(cached, "DATOS EN CACHÉ · ACTUALIZACIÓN LIMITADA") }
                        })
                    }
                } catch (_: SecurityException) { publishCellInfo(emptyList(), "PERMISO DENEGADO") }
                catch (_: Exception) { publishCellInfo(emptyList(), "MÓDEM NO DISPONIBLE") }
                cellHandler.postDelayed(this, 10000L)
            }
        }
        cellHandler.post(scan)
    }

    override fun onDestroy() {
        sensorManager.unregisterListener(this)
        cellHandler.removeCallbacksAndMessages(null)
        cellLookupExecutor.shutdownNow()
        cellScanRunning = false
        super.onDestroy()
    }

    inner class NativeBridge(private val activity: Activity) {
        @JavascriptInterface fun startCompass() { runOnUiThread { this@MainActivity.startCompass() } }
        @JavascriptInterface fun vibrate() {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            if (vibrator.hasVibrator()) {
                if (Build.VERSION.SDK_INT >= 26) vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 60, 120), -1))
                else { @Suppress("DEPRECATION") vibrator.vibrate(longArrayOf(0, 120, 60, 120), -1) }
            }
        }
        @JavascriptInterface fun stopVibration() { (getSystemService(Context.VIBRATOR_SERVICE) as Vibrator).cancel() }
        @JavascriptInterface fun beep() {
            runOnUiThread {
                try {
                    val tone = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 80)
                    tone.startTone(android.media.ToneGenerator.TONE_PROP_BEEP, 180)
                    Handler(Looper.getMainLooper()).postDelayed({ tone.release() }, 300)
                } catch (_: Exception) { }
            }
        }
        @JavascriptInterface fun startCellSignal() { runOnUiThread { this@MainActivity.startCellSignal() } }
        @JavascriptInterface fun openMap(payload: String) {
            runOnUiThread { val intent = Intent(this@MainActivity, MapsActivity::class.java); intent.putExtra("payload", payload); startActivity(intent) }
        }
    }
}
