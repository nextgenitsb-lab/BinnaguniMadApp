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
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RelativeLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView

class MainActivity : AppCompatActivity() {

    private lateinit var webContainer: LinearLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var splashLayout: RelativeLayout
    private lateinit var splashContent: LinearLayout
    private lateinit var roleLayout: RelativeLayout
    private lateinit var cardStudent: CardView
    private lateinit var cardAdmin: CardView
    private lateinit var btnBack: TextView
    private lateinit var tvPortalTitle: TextView

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var currentUrl = ""
    private var isAnimating = false

    private val studentUrl = "http://192.168.0.193/binnaguni/student_login.php"
    private val adminUrl = "http://192.168.0.193/binnaguni/admin/login.php"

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

        window.statusBarColor = Color.parseColor("#0B6E4F")
        setContentView(R.layout.activity_main)

        webContainer = findViewById(R.id.webContainer)
        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        splashLayout = findViewById(R.id.splashLayout)
        splashContent = findViewById(R.id.splashContent)
        roleLayout = findViewById(R.id.roleLayout)
        cardStudent = findViewById(R.id.cardStudent)
        cardAdmin = findViewById(R.id.cardAdmin)
        btnBack = findViewById(R.id.btnBack)
        tvPortalTitle = findViewById(R.id.tvPortalTitle)

        // ১ম স্ক্রিনের স্বাগতম অ্যানিমেশন
        splashContent.translationY = 40f
        splashContent.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(900)
            .start()

        // ২.৫ সেকেন্ড পর স্লো-মোশনে প্রিমিয়াম হোম স্ক্রিন দেখাবে
        Handler(Looper.getMainLooper()).postDelayed({
            roleLayout.alpha = 0f
            roleLayout.visibility = View.VISIBLE
            roleLayout.animate().alpha(1f).setDuration(500).start()

            splashLayout.animate()
                .alpha(0f)
                .setDuration(550)
                .withEndAction {
                    splashLayout.visibility = View.GONE
                }
                .start()
        }, 2500)

        // কুকিজ ও WebView সেটিংস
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
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.textZoom = 100
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isLongClickable = false
        webView.setOnLongClickListener { true }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progressBar.visibility = View.VISIBLE
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progressBar.visibility = View.GONE
                CookieManager.getInstance().flush()
                injectAppStyle(view)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val offlineHtml = """
                        <html>
                        <body style="font-family:sans-serif;text-align:center;padding:60px 20px;background:#f8f9fa;">
                            <h2 style="color:#0B6E4F;">সংযোগ পাওয়া যায়নি</h2>
                            <p style="color:#555;line-height:1.6;">আপনার পিসির XAMPP (Apache & MySQL) চালু আছে কি না এবং ফোন ও পিসি একই Wi-Fi তে কানেক্ট আছে কি না চেক করুন।</p>
                            <button onclick="location.href='$currentUrl'" style="margin-top:20px;padding:12px 28px;font-size:16px;background:#0B6E4F;color:white;border:none;border-radius:8px;">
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

        // বাটন ক্লিক অ্যাকশন (হালকা প্রেস ও স্লো-মোশন অ্যানিমেশনসহ)
        cardStudent.setOnClickListener {
            animateButtonThenRun(it) {
                openPortal(studentUrl, "Student Portal")
            }
        }

        cardAdmin.setOnClickListener {
            animateButtonThenRun(it) {
                openPortal(adminUrl, "Admin Portal")
            }
        }

        // উপরের ব্যাক বাটন ক্লিক
        btnBack.setOnClickListener {
            animateButtonThenRun(it) {
                handleBackAction()
            }
        }

        // ফোনের হার্ডওয়্যার ব্যাক বাটন হ্যান্ডলিং
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackAction()
            }
        })
    }

    // বাটন ক্লিক করলে হালকা স্লো প্রেস-ইফেক্ট
    private fun animateButtonThenRun(view: View, action: () -> Unit) {
        if (isAnimating) return
        view.animate()
            .scaleX(0.95f)
            .scaleY(0.95f)
            .alpha(0.85f)
            .setDuration(120)
            .withEndAction {
                view.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(140)
                    .withEndAction { action() }
                    .start()
            }
            .start()
    }

    // স্লো-মোশনে পোর্টাল ওপেন করা
    private fun openPortal(url: String, title: String) {
        if (isAnimating) return
        isAnimating = true
        currentUrl = url
        tvPortalTitle.text = title
        webView.clearHistory()
        webView.loadUrl(url)

        webContainer.alpha = 0f
        webContainer.translationX = 80f
        webContainer.visibility = View.VISIBLE

        roleLayout.animate()
            .alpha(0f)
            .translationX(-60f)
            .setDuration(420)
            .withEndAction {
                roleLayout.visibility = View.GONE
                roleLayout.translationX = 0f
            }
            .start()

        webContainer.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(450)
            .withEndAction {
                isAnimating = false
            }
            .start()
    }

    // ব্যাক বাটনের কাজ (আগের পেজ অথবা স্লো-মোশনে হোম স্ক্রিন)
    private fun handleBackAction() {
        if (isAnimating) return

        if (webContainer.visibility == View.VISIBLE) {
            if (webView.canGoBack()) {
                webView.animate()
                    .alpha(0.3f)
                    .translationX(40f)
                    .setDuration(200)
                    .withEndAction {
                        webView.goBack()
                        webView.translationX = -30f
                        webView.animate()
                            .alpha(1f)
                            .translationX(0f)
                            .setDuration(300)
                            .start()
                    }
                    .start()
            } else {
                isAnimating = true
                roleLayout.alpha = 0f
                roleLayout.translationX = -60f
                roleLayout.visibility = View.VISIBLE

                webContainer.animate()
                    .alpha(0f)
                    .translationX(80f)
                    .setDuration(420)
                    .withEndAction {
                        webContainer.visibility = View.GONE
                        webContainer.translationX = 0f
                    }
                    .start()

                roleLayout.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(450)
                    .withEndAction {
                        isAnimating = false
                    }
                    .start()
            }
        } else {
            finish()
        }
    }

    private fun injectAppStyle(view: WebView?) {
        val js = """
            (function() {
                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                    meta = document.createElement('meta');
                    meta.name = 'viewport';
                    document.head.appendChild(meta);
                }
                meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';

                var style = document.getElementById('btqm-app-style');
                if (!style) {
                    style = document.createElement('style');
                    style.id = 'btqm-app-style';
                    style.innerHTML = `
                        * {
                            -webkit-tap-highlight-color: transparent !important;
                            -webkit-touch-callout: none !important;
                            user-select: none !important;
                            -webkit-user-select: none !important;
                            box-sizing: border-box !important;
                        }
                        input, textarea, select {
                            user-select: text !important;
                            -webkit-user-select: text !important;
                            font-size: 15px !important;
                        }
                        body {
                            overscroll-behavior-y: none !important;
                            overflow-x: hidden !important;
                        }

                        /* মোবাইল পোর্ট্রেট ও ল্যান্ডস্কেপ উভয় অবস্থার ফিক্স (1200px পর্যন্ত) */
                        @media (max-width: 1200px) {
                            /* মূল মেনু পেজে সাইডবার ফুল স্ক্রিন গ্রিড হবে */
                            body.btqm-menu-page aside,
                            body.btqm-menu-page .sidebar,
                            body.btqm-menu-page nav.sidebar {
                                position: fixed !important;
                                top: 0 !important;
                                left: 0 !important;
                                width: 100vw !important;
                                max-width: 100vw !important;
                                height: 100vh !important;
                                z-index: 9999 !important;
                                overflow-y: auto !important;
                                background: #F4FAF7 !important;
                                padding: 14px 10px 60px 10px !important;
                            }

                            body.btqm-menu-page aside h2,
                            body.btqm-menu-page aside h3,
                            body.btqm-menu-page aside h4,
                            body.btqm-menu-page .sidebar-brand,
                            body.btqm-menu-page .sidebar-header {
                                text-align: center !important;
                                color: #0B6E4F !important;
                                margin-bottom: 14px !important;
                                padding: 10px !important;
                                border-bottom: 2px solid #D1FAE5 !important;
                            }

                            /* ৪-কলাম গ্রিড মেনু */
                            body.btqm-menu-page aside ul,
                            body.btqm-menu-page .sidebar ul,
                            body.btqm-menu-page nav.sidebar ul,
                            body.btqm-menu-page .sidebar .nav {
                                display: grid !important;
                                grid-template-columns: repeat(4, 1fr) !important;
                                gap: 10px !important;
                                padding: 0 !important;
                                margin: 0 !important;
                                list-style: none !important;
                            }

                            body.btqm-menu-page aside ul li,
                            body.btqm-menu-page .sidebar ul li,
                            body.btqm-menu-page nav.sidebar ul li,
                            body.btqm-menu-page .sidebar .nav-item {
                                margin: 0 !important;
                                padding: 0 !important;
                                width: 100% !important;
                            }

                            body.btqm-menu-page aside ul li a,
                            body.btqm-menu-page .sidebar ul li a,
                            body.btqm-menu-page nav.sidebar ul li a,
                            body.btqm-menu-page .sidebar .nav-link {
                                display: flex !important;
                                flex-direction: column !important;
                                align-items: center !important;
                                justify-content: center !important;
                                text-align: center !important;
                                background: #FFFFFF !important;
                                color: #0B6E4F !important;
                                border: 1px solid #D1FAE5 !important;
                                border-radius: 12px !important;
                                padding: 10px 4px !important;
                                min-height: 78px !important;
                                font-size: 11px !important;
                                font-weight: bold !important;
                                line-height: 1.25 !important;
                                box-shadow: 0 2px 5px rgba(11, 110, 79, 0.08) !important;
                                gap: 6px !important;
                                text-decoration: none !important;
                            }

                            body.btqm-menu-page aside ul li a i,
                            body.btqm-menu-page .sidebar ul li a i,
                            body.btqm-menu-page .sidebar .nav-link i {
                                font-size: 20px !important;
                                color: #0B6E4F !important;
                                margin: 0 !important;
                            }

                            /* লগআউট বাটন: গ্রিডের নিচে আলাদা লাল রঙের ফুল-উইডথ বাটন */
                            body.btqm-menu-page aside ul li.btqm-logout-item,
                            body.btqm-menu-page .sidebar ul li.btqm-logout-item,
                            body.btqm-menu-page nav.sidebar ul li.btqm-logout-item,
                            body.btqm-menu-page .sidebar .nav-item.btqm-logout-item {
                                grid-column: 1 / -1 !important;
                                margin-top: 14px !important;
                            }
                            body.btqm-menu-page li.btqm-logout-item a {
                                flex-direction: row !important;
                                min-height: 48px !important;
                                background: #DC2626 !important;
                                color: #FFFFFF !important;
                                border: none !important;
                                border-radius: 12px !important;
                                font-size: 15px !important;
                                gap: 8px !important;
                                box-shadow: 0 3px 8px rgba(220, 38, 38, 0.25) !important;
                            }
                            body.btqm-menu-page li.btqm-logout-item a i {
                                color: #FFFFFF !important;
                                font-size: 18px !important;
                            }

                            body.btqm-menu-page main,
                            body.btqm-menu-page .main-content,
                            body.btqm-menu-page .content-wrapper {
                                display: none !important;
                            }

                            /* ড্যাশবোর্ড ও সাব-পেজে সাইডবার লুকিয়ে ফুল স্ক্রিন কনটেন্ট দেখাবে */
                            body.btqm-content-page aside,
                            body.btqm-content-page .sidebar,
                            body.btqm-content-page nav.sidebar {
                                display: none !important;
                            }
                            body.btqm-content-page main,
                            body.btqm-content-page .main-content,
                            body.btqm-content-page .content-wrapper,
                            body.btqm-content-page .flex-grow-1 {
                                width: 100% !important;
                                max-width: 100% !important;
                                margin-left: 0 !important;
                                padding: 8px !important;
                            }

                            /* পোর্ট্রেট অবস্থায় রেজাল্ট শিট, শিক্ষার্থী তালিকা, শিক্ষক তালিকা ও অ্যাডমিট কার্ড ছোট করে স্ক্রিনে ফিট করা */
                            body.btqm-content-page .table-responsive,
                            body.btqm-content-page .card-body {
                                padding: 6px !important;
                                max-width: 100% !important;
                                overflow-x: auto !important;
                            }
                            body.btqm-content-page table {
                                width: 100% !important;
                                font-size: 10.5px !important;
                                border-collapse: collapse !important;
                            }
                            body.btqm-content-page table th,
                            body.btqm-content-page table td {
                                padding: 4px 3px !important;
                                font-size: 10.5px !important;
                                line-height: 1.2 !important;
                                word-break: break-word !important;
                            }
                            body.btqm-content-page .admit-card,
                            body.btqm-content-page .result-sheet,
                            body.btqm-content-page .print-area,
                            body.btqm-content-page .card {
                                max-width: 100% !important;
                                width: 100% !important;
                                margin: 0 auto 10px auto !important;
                                font-size: 11px !important;
                            }
                            body.btqm-content-page img {
                                max-width: 100% !important;
                                height: auto !important;
                            }
                            body.btqm-content-page .btn {
                                padding: 5px 8px !important;
                                font-size: 11px !important;
                            }
                        }
                    `;
                    document.head.appendChild(style);
                }

                // লগআউট আইটেমটি খুঁজে আলাদা লাল বাটনের ক্লাস বসানো
                var allLinks = document.querySelectorAll('aside a, .sidebar a, nav.sidebar a');
                allLinks.forEach(function(link) {
                    var href = (link.getAttribute('href') || '').toLowerCase();
                    var text = (link.innerText || '').trim();
                    if (href.indexOf('logout') !== -1 || text.indexOf('লগআউট') !== -1 || text.toLowerCase().indexOf('logout') !== -1) {
                        var li = link.closest('li');
                        if (li) {
                            li.classList.add('btqm-logout-item');
                        }
                    }
                });

                // স্মার্ট মেনু ও ড্যাশবোর্ড কন্ট্রোল
                var url = window.location.href.toLowerCase();
                if (url.indexOf('/admin/') !== -1 && url.indexOf('login.php') === -1) {
                    var isIndex = url.endsWith('/admin/') || url.endsWith('/admin/index.php') || url.endsWith('/admin/dashboard.php');
                    var showContent = sessionStorage.getItem('btqm_show_dashboard') === '1';

                    if (isIndex && !showContent) {
                        document.body.classList.add('btqm-menu-page');
                        document.body.classList.remove('btqm-content-page');
                    } else {
                        document.body.classList.add('btqm-content-page');
                        document.body.classList.remove('btqm-menu-page');
                    }
                }

                // ড্যাশবোর্ড বাটনে ক্লিক করার নির্ভরযোগ্য ইভেন্ট লিসেনার
                if (!window.btqmClickBound) {
                    window.btqmClickBound = true;
                    document.addEventListener('click', function(e) {
                        var link = e.target.closest('aside a, .sidebar a, nav.sidebar a');
                        if (!link) return;
                        var href = (link.getAttribute('href') || '').toLowerCase();
                        var text = (link.innerText || '').trim();
                        if (href.indexOf('logout') !== -1 || text.indexOf('লগআউট') !== -1) {
                            sessionStorage.removeItem('btqm_show_dashboard');
                            return;
                        }
                        if (text.indexOf('ড্যাশবোর্ড') !== -1 || href === '' || href === '#' || href.indexOf('index.php') !== -1 || href.indexOf('dashboard.php') !== -1) {
                            e.preventDefault();
                            sessionStorage.setItem('btqm_show_dashboard', '1');
                            document.body.classList.remove('btqm-menu-page');
                            document.body.classList.add('btqm-content-page');
                        }
                    }, true);
                }
            })();
        """.trimIndent()
        view?.evaluateJavascript(js, null)
    }
}
