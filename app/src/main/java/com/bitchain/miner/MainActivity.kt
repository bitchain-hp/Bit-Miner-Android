package com.bitchain.miner

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.Executor

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var pendingWebPermissionRequest: PermissionRequest? = null
    private var pendingQrCallbackName: String? = null

    private val appUrl = "https://bitchain-hp.github.io/Bitchain/"

    private val pickJsonBackupLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
            val callback = filePathCallback
            filePathCallback = null
            if (callback == null) return@registerForActivityResult

            if (uri != null) {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    // Abaikan jika provider tidak mendukung persistable URI
                }
                callback.onReceiveValue(arrayOf(uri))
                sendJsonContentToWeb(uri)
            } else {
                callback.onReceiveValue(null)
            }
        }

    private val requestCameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val req = pendingWebPermissionRequest
            pendingWebPermissionRequest = null
            if (req != null) {
                if (granted) {
                    req.grant(req.resources)
                } else {
                    req.deny()
                }
            }

            val cb = pendingQrCallbackName
            pendingQrCallbackName = null
            if (cb != null) {
                evalJs("window.$cb && window.$cb(${if (granted) "true" else "false"});")
            }
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        setupWebView()
        webView.loadUrl(appUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.mediaPlaybackRequiresUserGesture = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT

        webView.addJavascriptInterface(BitBridge(), "BitNative")

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                return if (url.startsWith("https://bitchain-hp.github.io")) {
                    false
                } else {
                    startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)))
                    true
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback
                pickJsonBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                return true
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                val req = request ?: return
                val wantsCamera = req.resources.any {
                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE
                }
                if (!wantsCamera) {
                    req.deny()
                    return
                }
                if (hasCameraPermission()) {
                    req.grant(req.resources)
                } else {
                    pendingWebPermissionRequest = req
                    requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }

            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean {
                return true
            }
        }
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun sendJsonContentToWeb(uri: Uri) {
        try {
            val content = contentResolver.openInputStream(uri)?.use { input ->
                BufferedReader(InputStreamReader(input)).readText()
            } ?: return

            val escaped = org.json.JSONObject.quote(content)
            evalJs("window.onBitBackupJsonLoaded && window.onBitBackupJsonLoaded($escaped);")
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal membaca backup.json", Toast.LENGTH_SHORT).show()
        }
    }

    private fun triggerBiometric(callbackName: String) {
        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL

        val canAuth = biometricManager.canAuthenticate(authenticators)
        if (canAuth != BiometricManager.BIOMETRIC_SUCCESS) {
            evalJs("window.$callbackName && window.$callbackName(false, 'biometric_unavailable');")
            return
        }

        val executor: Executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    evalJs("window.$callbackName && window.$callbackName(true, 'ok');")
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val escaped = org.json.JSONObject.quote(errString.toString())
                    evalJs("window.$callbackName && window.$callbackName(false, $escaped);")
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Verifikasi Fingerprint BIT")
            .setSubtitle("Konfirmasi akses wallet / backup")
            .setAllowedAuthenticators(authenticators)
            .build()

        prompt.authenticate(info)
    }

    private fun evalJs(js: String) {
        runOnUiThread {
            webView.evaluateJavascript(js, null)
        }
    }

    inner class BitBridge {
        @JavascriptInterface
        fun importBackupJson() {
            runOnUiThread {
                pickJsonBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
            }
        }

        @JavascriptInterface
        fun requestFingerprint(callbackName: String = "onBitAuthResult") {
            runOnUiThread {
                triggerBiometric(callbackName)
            }
        }

        @JavascriptInterface
        fun requestQrCamera(callbackName: String = "onBitCameraPermission") {
            runOnUiThread {
                if (hasCameraPermission()) {
                    evalJs("window.$callbackName && window.$callbackName(true);")
                } else {
                    pendingQrCallbackName = callbackName
                    requestCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                }
            }
        }
    }

    @Deprecated("Use OnBackPressedDispatcher")
    override fun onBackPressed() {
        if (::webView.isInitialized && webView.canGoBack()) {
            webView.goBack()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }
}
