package com.frankdavila.yagialign4gpro

import android.app.Activity
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient

class MapsActivity : Activity() {
    private lateinit var mapView: WebView
    private var payload: String = "{}"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        payload = intent.getStringExtra("payload") ?: "{}"
        mapView = WebView(this)
        mapView.settings.javaScriptEnabled = true
        mapView.settings.domStorageEnabled = true
        mapView.settings.javaScriptCanOpenWindowsAutomatically = true
        mapView.settings.loadsImagesAutomatically = true
        mapView.settings.allowFileAccess = true
        mapView.settings.allowContentAccess = false
        mapView.settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
        mapView.webChromeClient = WebChromeClient()
        mapView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val safeJson = org.json.JSONObject.quote(payload)
                view.evaluateJavascript("if(window.setMapData){window.setMapData(JSON.parse($safeJson));}else if(window.showMapError){window.showMapError('No se pudo cargar el motor cartográfico. Comprueba la conexión a Internet.');}", null)
            }
        }
        setContentView(mapView)
        mapView.loadUrl("file:///android_asset/map.html")
    }

    override fun onDestroy() {
        mapView.destroy()
        super.onDestroy()
    }
}
