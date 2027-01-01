package com.madrasa.app

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout

class MainActivity : AppCompatActivity() {

    private lateinit var webContainer: LinearLayout
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var splashLayout: RelativeLayout
    private lateinit var splashContent: LinearLayout
    private lateinit var roleLayout: RelativeLayout
    private lateinit var cardStudent: CardView
    private lateinit var cardAdmin: CardView
    private lateinit var btnBack: TextView
    private lateinit var btnMainMenu: TextView
    private lateinit var tvPortalTitle: TextView

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var currentUrl = ""
    private var isAnimating = false
    private var isAdminPortal = false
    private var isLoggingOut = false

    private val studentUrl = "http://192.168.0.193/binnaguni/student_login.php"
    private val adminUrl = "http://192.168.0.193/binnaguni/admin/login.php"
    private val adminDashboardUrl = "http://192.168.0.193/binnaguni/admin/dashboard.php"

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

    // JavaScript ব্রিজ: প্রিন্ট ও লগআউট
    inner class WebAppInterface {
        @JavascriptInterface
        fun printPage() {
            runOnUiThread {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val jobName = "BTQM_Print_" + System.currentTimeMillis()
                val printAdapter = webView.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, printAdapter, PrintAttributes.Builder().build())
            }
        }

        @JavascriptInterface
        fun onLogoutClicked() {
            runOnUiThread {
                isLoggingOut = true
                Handler(Looper.getMainLooper()).postDelayed({
                    closeWebPortalToHome()
                }, 400)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        window.statusBarColor = Color.parseColor("#0B6E4F")
        setContentView(R.layout.activity_main)

        webContainer = findViewById(R.id.webContainer)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        webView = findViewById(R.id.webView)
        progressBar = findViewById(R.id.progressBar)
        splashLayout = findViewById(R.id.splashLayout)
        splashContent = findViewById(R.id.splashContent)
        roleLayout = findViewById(R.id.roleLayout)
        cardStudent = findViewById(R.id.cardStudent)
        cardAdmin = findViewById(R.id.cardAdmin)
        btnBack = findViewById(R.id.btnBack)
        btnMainMenu = findViewById(R.id.btnMainMenu)
        tvPortalTitle = findViewById(R.id.tvPortalTitle)

        // নিচের দিকে টান দিলে রিলোড
        swipeRefresh.setColorSchemeColors(Color.parseColor("#0B6E4F"))
        swipeRefresh.setOnRefreshListener {
            webView.reload()
        }

        // ১ম স্ক্রিনের স্বাগতম অ্যানিমেশন
        splashContent.translationY = 40f
        splashContent.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(900)
            .start()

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

        webView.addJavascriptInterface(WebAppInterface(), "BTQMAndroid")
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isLongClickable = false
        webView.setOnLongClickListener { true }

        webView.webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                progressBar.visibility = View.VISIBLE
                val u = (url ?: "").lowercase()
                if (u.contains("logout")) {
                    isLoggingOut = true
                }
                updateTopBarAndZoom(u)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progressBar.visibility = View.GONE
                swipeRefresh.isRefreshing = false
                CookieManager.getInstance().flush()

                val u = (url ?: "").lowercase()
                // লগআউট হয়ে লগইন পেজে রিডাইরেক্ট হলে সরাসরি স্বাগতম স্ক্রিনে চলে যাবে
                if (isLoggingOut && (u.contains("login.php") || u.contains("student_login.php") || u.contains("logout"))) {
                    isLoggingOut = false
                    closeWebPortalToHome()
                    return
                }

                updateTopBarAndZoom(u)
                injectAppStyle(view, u)
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                swipeRefresh.isRefreshing = false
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

        cardStudent.setOnClickListener {
            animateButtonThenRun(it) {
                isAdminPortal = false
                isLoggingOut = false
                openPortal(studentUrl, "Student Login")
            }
        }

        cardAdmin.setOnClickListener {
            animateButtonThenRun(it) {
                isAdminPortal = true
                isLoggingOut = false
                openPortal(adminUrl, "Admin Login")
            }
        }

        btnBack.setOnClickListener {
            animateButtonThenRun(it) {
                handleBackAction()
            }
        }

        btnMainMenu.setOnClickListener {
            animateButtonThenRun(it) {
                goToMainMenu()
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleBackAction()
            }
        })
    }

    // লগইন পেজে স্বাভাবিক সাইজ (100%) এবং মেইন মেনু বাটন হাইড থাকবে; ভেতরে ঢুকলে ছোট (86%) ও মেইন মেনু বাটন দেখাবে
    private fun updateTopBarAndZoom(u: String) {
        val isLoginPage = u.contains("login.php") || u.contains("student_login.php") || u.contains("register")
        if (isLoginPage) {
            webView.settings.textZoom = 100
            btnMainMenu.visibility = View.GONE
            if (u.contains("/admin/")) {
                isAdminPortal = true
                tvPortalTitle.text = "Admin Login"
            } else {
                isAdminPortal = false
                tvPortalTitle.text = "Student Login"
            }
        } else if (u.contains("/admin/")) {
            isAdminPortal = true
            webView.settings.textZoom = 86
            btnMainMenu.visibility = View.VISIBLE
            tvPortalTitle.text = "Admin"
        } else if (u.contains("student")) {
            isAdminPortal = false
            webView.settings.textZoom = 86
            btnMainMenu.visibility = View.VISIBLE
            tvPortalTitle.text = "Student"
        } else {
            webView.settings.textZoom = 100
            btnMainMenu.visibility = View.GONE
            tvPortalTitle.text = "BTQM Portal"
        }
    }

    private fun goToMainMenu() {
        val u = (webView.url ?: "").lowercase()
        if (u.contains("/admin/")) {
            webView.evaluateJavascript("sessionStorage.removeItem('btqm_show_dashboard');", null)
            if (u.endsWith("/admin/dashboard.php") || u.endsWith("/admin/index.php") || u.endsWith("/admin/")) {
                webView.evaluateJavascript(
                    "document.body.classList.add('btqm-menu-page'); document.body.classList.remove('btqm-content-page');",
                    null
                )
            } else {
                webView.loadUrl(adminDashboardUrl)
            }
        } else {
            // স্টুডেন্ট পোর্টালের অপশন সেকশন বন্ধ করে আবার মূল মেনু স্ক্রিনে ফিরে আসা
            webView.evaluateJavascript(
                "if (window.btqmStudentShowMenu) { window.btqmStudentShowMenu(); } else { window.scrollTo({top: 0, behavior: 'smooth'}); }",
                null
            )
        }
    }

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

    private fun openPortal(url: String, title: String) {
        if (isAnimating) return
        isAnimating = true
        currentUrl = url
        tvPortalTitle.text = title
        webView.settings.textZoom = 100
        btnMainMenu.visibility = View.GONE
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

    private fun handleBackAction() {
        if (isAnimating) return

        if (webContainer.visibility == View.VISIBLE) {
            val u = (webView.url ?: "").lowercase()
            val isAdminDash = u.endsWith("/admin/dashboard.php") || u.endsWith("/admin/index.php") || u.endsWith("/admin/")
            val isStudentDash = u.contains("student") && !u.contains("student_login.php")

            if (isAdminDash) {
                webView.evaluateJavascript("document.body.classList.contains('btqm-content-page')") { result ->
                    if (result == "true") {
                        goToMainMenu()
                    } else {
                        closeWebPortalToHome()
                    }
                }
            } else if (isStudentDash) {
                // স্টুডেন্ট পোর্টালের ভেতরে কোনো ট্যাব/সেকশন খোলা থাকলে প্রথমে মেনুতে ফেরত যাবে
                webView.evaluateJavascript("document.body.classList.contains('btqm-student-detail')") { result ->
                    if (result == "true") {
                        goToMainMenu()
                    } else if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        closeWebPortalToHome()
                    }
                }
            } else if (webView.canGoBack()) {
                webView.goBack()
            } else {
                closeWebPortalToHome()
            }
        } else {
            finish()
        }
    }

    private fun closeWebPortalToHome() {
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
                webView.clearHistory()
                isAnimating = false
            }
            .start()

        roleLayout.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(450)
            .start()
    }

    private fun injectAppStyle(view: WebView?, url: String) {
        val isLoginPage = url.contains("login.php") || url.contains("student_login.php") || url.contains("register")
        // লগইন পেজে কোনো ছোট করার CSS বা মেনু পরিবর্তন অ্যাপ্লাই হবে না
        if (isLoginPage) {
            return
        }

        val js = """
            (function() {
                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                    meta = document.createElement('meta');
                    meta.name = 'viewport';
                    document.head.appendChild(meta);
                }
                meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';

                // window.print() কল করলে Android PrintManager ওপেন হবে
                window.print = function() {
                    if (window.BTQMAndroid && window.BTQMAndroid.printPage) {
                        window.BTQMAndroid.printPage();
                    }
                };

                var oldPrintBtn = document.getElementById('btqm-auto-print-btn');
                if (oldPrintBtn) oldPrintBtn.remove();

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
                            font-size: 13px !important;
                        }
                        body {
                            overscroll-behavior-y: contain !important;
                            overflow-x: hidden !important;
                            font-size: 12.5px !important;
                        }

                        @media screen and (max-width: 1200px) {
                            /* অ্যাডমিন মূল মেনু গ্রিড */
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
                                padding: 10px 8px 50px 8px !important;
                            }
                            body.btqm-menu-page aside ul,
                            body.btqm-menu-page .sidebar ul,
                            body.btqm-menu-page nav.sidebar ul,
                            body.btqm-menu-page .sidebar .nav {
                                display: grid !important;
                                grid-template-columns: repeat(4, 1fr) !important;
                                gap: 7px !important;
                                padding: 0 !important;
                                margin: 0 !important;
                                list-style: none !important;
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
                                border-radius: 10px !important;
                                padding: 7px 2px !important;
                                min-height: 66px !important;
                                font-size: 10px !important;
                                font-weight: bold !important;
                                line-height: 1.18 !important;
                                box-shadow: 0 2px 4px rgba(11, 110, 79, 0.08) !important;
                                gap: 4px !important;
                                text-decoration: none !important;
                            }
                            body.btqm-menu-page aside ul li a i,
                            body.btqm-menu-page .sidebar ul li a i,
                            body.btqm-menu-page .sidebar .nav-link i {
                                font-size: 17px !important;
                                color: #0B6E4F !important;
                                margin: 0 !important;
                            }
                            body.btqm-menu-page li.btqm-logout-item {
                                grid-column: 1 / -1 !important;
                                margin-top: 10px !important;
                            }
                            body.btqm-menu-page li.btqm-logout-item a {
                                flex-direction: row !important;
                                min-height: 42px !important;
                                background: #DC2626 !important;
                                color: #FFFFFF !important;
                                border: none !important;
                                border-radius: 10px !important;
                                font-size: 13.5px !important;
                                gap: 6px !important;
                            }
                            body.btqm-menu-page li.btqm-logout-item a i {
                                color: #FFFFFF !important;
                            }
                            body.btqm-menu-page main,
                            body.btqm-menu-page .main-content,
                            body.btqm-menu-page .content-wrapper {
                                display: none !important;
                            }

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
                                padding: 5px !important;
                            }

                            /* স্টুডেন্ট পোর্টাল: অপশনে ক্লিক করলে মেনু লুকিয়ে শুধু সেই সেকশন ফুল স্ক্রিনে দেখাবে */
                            body.btqm-student-menu .tab-content {
                                display: none !important;
                            }
                            body.btqm-student-detail .dash-hero,
                            body.btqm-student-detail .hero-banner,
                            body.btqm-student-detail .student-banner,
                            body.btqm-student-detail .nav-pills,
                            body.btqm-student-detail .nav-tabs,
                            body.btqm-student-detail .student-menu-grid {
                                display: none !important;
                            }
                            body.btqm-student-detail .tab-content {
                                display: block !important;
                                margin-top: 6px !important;
                            }

                            /* ড্যাশবোর্ডের কার্ড ছোট করে ৩ কলামে */
                            body.btqm-content-page .row.g-3.mb-4 > [class*="col-6"] {
                                width: 33.333% !important;
                                flex: 0 0 33.333% !important;
                                padding: 3px !important;
                            }
                            body.btqm-content-page .dash-stat { padding: 6px 4px !important; }
                            body.btqm-content-page .dash-stat small { font-size: 9.5px !important; }
                            body.btqm-content-page .dash-stat h3 { font-size: 15px !important; margin-top: 2px !important; }
                            body.btqm-content-page .dash-icon { width: 24px !important; height: 24px !important; font-size: 10px !important; }

                            /* টেবিল ও অ্যাডমিট কার্ড ফিক্স */
                            .table-responsive {
                                width: 100% !important;
                                overflow-x: auto !important;
                                -webkit-overflow-scrolling: touch !important;
                            }
                            table {
                                width: auto !important;
                                min-width: 100% !important;
                                border-collapse: collapse !important;
                            }
                            table th, table td {
                                white-space: nowrap !important;
                                word-break: normal !important;
                                padding: 5px 6px !important;
                                font-size: 11px !important;
                            }
                            .admit-card table th, .admit-card table td {
                                white-space: normal !important;
                                font-size: 10.5px !important;
                                padding: 4px 5px !important;
                            }
                        }

                        @media print {
                            aside, .sidebar, nav.sidebar { display: none !important; }
                            table th, table td { white-space: normal !important; }
                        }
                    `;
                    document.head.appendChild(style);
                }

                // লগআউট বাটন ক্লিক ডিটেক্ট করা
                var allLinks = document.querySelectorAll('a, button');
                allLinks.forEach(function(el) {
                    var href = (el.getAttribute('href') || '').toLowerCase();
                    var text = (el.innerText || '').trim();
                    if (href.indexOf('logout') !== -1 || text === 'লগআউট' || text.toLowerCase() === 'logout') {
                        var li = el.closest('li');
                        if (li) li.classList.add('btqm-logout-item');
                        if (!el.dataset.btqmLogoutBound) {
                            el.dataset.btqmLogoutBound = '1';
                            el.addEventListener('click', function() {
                                sessionStorage.removeItem('btqm_show_dashboard');
                                if (window.BTQMAndroid && window.BTQMAndroid.onLogoutClicked) {
                                    window.BTQMAndroid.onLogoutClicked();
                                }
                            });
                        }
                    }
                });

                var curUrl = window.location.href.toLowerCase();

                // অ্যাডমিন পোর্টাল মেনু/ড্যাশবোর্ড কন্ট্রোল
                if (curUrl.indexOf('/admin/') !== -1) {
                    var isIndex = curUrl.endsWith('/admin/') || curUrl.endsWith('/admin/index.php') || curUrl.endsWith('/admin/dashboard.php');
                    var showContent = sessionStorage.getItem('btqm_show_dashboard') === '1';
                    if (isIndex && !showContent) {
                        document.body.classList.add('btqm-menu-page');
                        document.body.classList.remove('btqm-content-page');
                    } else {
                        document.body.classList.add('btqm-content-page');
                        document.body.classList.remove('btqm-menu-page');
                    }
                }

                // স্টুডেন্ট পোর্টাল: প্রথমে শুধু মেনু দেখাবে, অপশনে ক্লিক করলে আলাদা স্ক্রিনের মতো দেখাবে
                if (curUrl.indexOf('student') !== -1) {
                    var tabContent = document.querySelector('.tab-content');
                    if (tabContent) {
                        document.body.classList.add('btqm-student-menu');
                        document.body.classList.remove('btqm-student-detail');
                        window.btqmStudentShowMenu = function() {
                            document.body.classList.add('btqm-student-menu');
                            document.body.classList.remove('btqm-student-detail');
                            window.scrollTo({top: 0, behavior: 'smooth'});
                        };
                        var tabTriggers = document.querySelectorAll('[data-bs-toggle="tab"], [data-bs-toggle="pill"], .nav-pills a, .nav-tabs a, .nav-pills button, .nav-tabs button');
                        tabTriggers.forEach(function(btn) {
                            if (!btn.dataset.btqmTabBound) {
                                btn.dataset.btqmTabBound = '1';
                                btn.addEventListener('click', function() {
                                    setTimeout(function() {
                                        document.body.classList.remove('btqm-student-menu');
                                        document.body.classList.add('btqm-student-detail');
                                        window.scrollTo({top: 0, behavior: 'smooth'});
                                    }, 60);
                                });
                            }
                        });
                    }
                }

                if (!window.btqmClickBound) {
                    window.btqmClickBound = true;
                    document.addEventListener('click', function(e) {
                        var link = e.target.closest('aside a, .sidebar a, nav.sidebar a');
                        if (!link) return;
                        var href = (link.getAttribute('href') || '').toLowerCase();
                        var text = (link.innerText || '').trim();
                        if (href.indexOf('logout') !== -1 || text.indexOf('লগআউট') !== -1) {
                            return;
                        }
                        var isExactDashboard = text === 'ড্যাশবোর্ড' || text.toLowerCase() === 'dashboard' ||
                                               href.endsWith('/admin/') || href.endsWith('/admin/index.php') || href.endsWith('/admin/dashboard.php');
                        if (isExactDashboard) {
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
