package com.madrasa.app

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import android.widget.RelativeLayout
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var splashLayout: RelativeLayout
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var isSplashHidden = false

    // অ্যাপ ওপেন হলেই প্রথমে লগইন পেজ লোড হবে (আপনার ফাইল admin ফোল্ডারে হলে শেষে /admin/login.php লিখবেন)
    private val serverUrl = "http://192.168.0.193/binnaguni/admin/login.php"

    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            val results = if (result.resultCode == RESULT_OK && data != null) {
                if (data.data != null) {
                    arrayOf(data.data!!)
                } else if (data.clipData != null) {
                    Array(data.clipData!!.itemCount) { i -> data.clipData!!.getItemAt(i).uri }
                } else null
            } else null

            filePathCallback?.onReceiveValue(results)
            filePathCallback = null
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // উপরের স্ট্যাটাস বারের রং সবুজ থিমের সাথে মিলানো
        window.statusBarColor = Color.parseColor("#0B6E4F")

        setContentView(R.layout.activity_main)

        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        splashLayout = findViewById(R.id.splashLayout)

        // লগইন সেশন ও কুকিজ মনে রাখার জন্য
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, true)

        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = true
        settings.allowContentAccess = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progressBar.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progressBar.visibility = View.GONE
                CookieManager.getInstance().flush()
                hideSplash()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    hideSplash()
                    val offlineHtml = """
                        <html>
                        <body style="font-family:sans-serif;text-align:center;padding:60px 20px;background:#f8f9fa;">
                            <h2 style="color:#0B6E4F;">সংযোগ পাওয়া যায়নি</h2>
                            <p style="color:#555;line-height:1.6;">আপনার পিসির XAMPP (Apache & MySQL) চালু আছে কি না এবং ফোন ও পিসি একই Wi-Fi তে কানেক্ট আছে কি না চেক করুন।</p>
                            <button onclick="location.href='$serverUrl'" style="margin-top:20px;padding:12px 28px;font-size:16px;background:#0B6E4F;color:white;border:none;border-radius:8px;">
                                আবার চেষ্টা করুন
                            </button>
                        </body>
                        </html>
                    """.trimIndent()
                    webView.loadDataWithBaseURL(null, offlineHtml, "text/html", "UTF-8", null)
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

                val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                }
                fileChooserLauncher.launch(Intent.createChooser(intent, "ফাইল নির্বাচন করুন"))
                return true
            }
        }

        // ব্যাক বাটন হ্যান্ডলিং
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    finish()
                }
            }
        })

        // সর্বোচ্চ ২.৫ সেকেন্ড পর স্প্ল্যাশ স্ক্রিন অটো-হাইড
        Handler(Looper.getMainLooper()).postDelayed({
            hideSplash()
        }, 2500)

        webView.loadUrl(serverUrl)
    }

    private fun hideSplash() {
        if (!isSplashHidden) {
            isSplashHidden = true
            splashLayout.animate()
                .alpha(0f)
                .setDuration(400)
                .withEndAction {
                    splashLayout.visibility = View.GONE
                }
                .start()
        }
    }
}
