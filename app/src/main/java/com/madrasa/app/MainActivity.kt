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
import androidx.appcompat.app.AlertDialog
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

    // সেন্ট্রালাইজড সার্ভার লিংক (ভবিষ্যতে লাইভ ডোমেইনে গেলে শুধু এই লাইনটি বদলাবেন)
    private val baseUrl = "http://192.168.0.193/binnaguni"
    private val studentUrl = "$baseUrl/student_login.php"
    private val adminUrl = "$baseUrl/admin/login.php"
    private val adminDashboardUrl = "$baseUrl/admin/dashboard.php"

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

    // JavaScript ব্রিজ: A4 প্রিন্ট, লগআউট এবং লগইন অবস্থা শনাক্তকরণ
    inner class WebAppInterface {
        @JavascriptInterface
        fun printPage() {
            runOnUiThread {
                val printManager = getSystemService(Context.PRINT_SERVICE) as PrintManager
                val jobName = "BTQM_Print_" + System.currentTimeMillis()
                val printAdapter = webView.createPrintDocumentAdapter(jobName)
                val attributes = PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300))
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                printManager.print(jobName, printAdapter, attributes)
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

        @JavascriptInterface
        fun setPortalState(loggedIn: Boolean, isAdmin: Boolean) {
            runOnUiThread {
                if (loggedIn) {
                    webView.settings.textZoom = 88
                    btnMainMenu.visibility = View.VISIBLE
                    tvPortalTitle.text = if (isAdmin) "Admin" else "Student"
                } else {
                    webView.settings.textZoom = 100
                    btnMainMenu.visibility = View.GONE
                    tvPortalTitle.text = if (isAdmin) "Admin Login" else "Student Login"
                }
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

        // ১ম স্ক্রিনের দ্রুত স্বাগতম অ্যানিমেশন (১.৫ সেকেন্ড)
        splashContent.translationY = 30f
        splashContent.animate()
            .alpha(1f)
            .translationY(0f)
            .setDuration(700)
            .start()

        Handler(Looper.getMainLooper()).postDelayed({
            roleLayout.alpha = 0f
            roleLayout.visibility = View.VISIBLE
            roleLayout.animate().alpha(1f).setDuration(400).start()

            splashLayout.animate()
                .alpha(0f)
                .setDuration(450)
                .withEndAction {
                    splashLayout.visibility = View.GONE
                }
                .start()
        }, 1500)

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
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW

        webView.addJavascriptInterface(WebAppInterface(), "BTQMAndroid")
        webView.isVerticalScrollBarEnabled = false
        webView.isHorizontalScrollBarEnabled = false
        webView.overScrollMode = View.OVER_SCROLL_NEVER
        webView.isLongClickable = false
        webView.setOnLongClickListener { true }

        webView.webViewClient = object : WebViewClient() {
            // ফোন কল (tel:), হোয়াটসঅ্যাপ (wa.me), ও ইমেইল (mailto:) সরাসরি সংশ্লিষ্ট অ্যাপে ওপেন করা
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                if (url.startsWith("tel:") ||
                    url.startsWith("mailto:") ||
                    url.startsWith("whatsapp:") ||
                    url.contains("wa.me") ||
                    url.contains("api.whatsapp.com")
                ) {
                    return try {
                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                        startActivity(intent)
                        true
                    } catch (e: Exception) {
                        true
                    }
                }
                return false
            }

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
            webView.settings.textZoom = 88
            btnMainMenu.visibility = View.VISIBLE
            tvPortalTitle.text = "Admin"
        } else if (u.contains("student")) {
            isAdminPortal = false
            webView.settings.textZoom = 88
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
            .setDuration(380)
            .withEndAction {
                roleLayout.visibility = View.GONE
                roleLayout.translationX = 0f
            }
            .start()

        webContainer.animate()
            .alpha(1f)
            .translationX(0f)
            .setDuration(400)
            .withEndAction {
                isAnimating = false
            }
            .start()
    }

    private fun showExitConfirmationDialog() {
        AlertDialog.Builder(this)
            .setTitle("BTQM অ্যাপ")
            .setMessage("আপনি কি অ্যাপ থেকে বের হতে চান?")
            .setPositiveButton("হ্যাঁ") { _, _ -> finish() }
            .setNegativeButton("না", null)
            .show()
    }

    private fun handleBackAction() {
        if (isAnimating) return

        if (webContainer.visibility == View.VISIBLE) {
            val u = (webView.url ?: "").lowercase()
            val isAdminDash = u.endsWith("/admin/dashboard.php") || u.endsWith("/admin/index.php") || u.endsWith("/admin/")
            val isStudentDash = u.contains("student")

            if (isAdminDash) {
                webView.evaluateJavascript("document.body.classList.contains('btqm-content-page')") { result ->
                    if (result == "true") {
                        goToMainMenu()
                    } else {
                        closeWebPortalToHome()
                    }
                }
            } else if (isStudentDash) {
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
            showExitConfirmationDialog()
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
            .setDuration(380)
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
            .setDuration(400)
            .start()
    }

    private fun injectAppStyle(view: WebView?, url: String) {
        val js = """
            (function() {
                var bodyText = document.body.innerText || '';
                var hasLogout = bodyText.indexOf('লগআউট') !== -1 || !!document.querySelector('a[href*="logout"], button[href*="logout"]');
                var hasPrintBtn = bodyText.indexOf('প্রিন্ট করুন') !== -1 || !!document.querySelector('button[onclick*="print"], a[onclick*="print"]');
                var hasBackBtn = bodyText.indexOf('ফিরে যান') !== -1;
                var isPrintPage = hasPrintBtn || (hasBackBtn && !hasLogout);
                var curUrl = window.location.href.toLowerCase();
                var isAdmin = curUrl.indexOf('/admin/') !== -1;

                // প্রিন্ট ব্রিজ (লগআউট না থাকলেও সব পেজে প্রিন্ট বাটন কাজ করবে)
                window.print = function() {
                    if (window.BTQMAndroid && window.BTQMAndroid.printPage) {
                        window.BTQMAndroid.printPage();
                    }
                };

                // Android টপ-বার ও জুম আপডেট করা
                if (window.BTQMAndroid && window.BTQMAndroid.setPortalState) {
                    if (isPrintPage) {
                        window.BTQMAndroid.setPortalState(true, isAdmin);
                    } else {
                        window.BTQMAndroid.setPortalState(hasLogout, isAdmin);
                    }
                }

                // আসল লগইন পেজ (যেখানে লগআউটও নেই, প্রিন্ট বাটনও নেই)
                if (!hasLogout && !isPrintPage) {
                    sessionStorage.removeItem('btqm_st_open');
                    return;
                }

                var meta = document.querySelector('meta[name="viewport"]');
                if (!meta) {
                    meta = document.createElement('meta');
                    meta.name = 'viewport';
                    document.head.appendChild(meta);
                }

                // শিক্ষার্থী তালিকা ও শিক্ষক তালিকার মতো প্রিন্ট পেজ হলে পুরো পেজ ফোনের স্ক্রিনে ফিট করা
                if (isPrintPage && !hasLogout) {
                    meta.content = 'width=850, initial-scale=' + (window.screen.width / 860).toFixed(2) + ', minimum-scale=0.3, maximum-scale=3.0, user-scalable=yes';
                    var pStyle = document.getElementById('btqm-print-fit-style');
                    if (!pStyle) {
                        pStyle = document.createElement('style');
                        pStyle.id = 'btqm-print-fit-style';
                        pStyle.innerHTML = `
                            html, body {
                                width: 100% !important;
                                overflow-y: auto !important;
                                -webkit-overflow-scrolling: touch !important;
                                margin: 0 !important;
                                padding: 4px !important;
                            }
                            table {
                                width: 100% !important;
                                border-collapse: collapse !important;
                            }
                            table th, table td {
                                white-space: normal !important;
                                word-wrap: break-word !important;
                            }
                        `;
                        document.head.appendChild(pStyle);
                    }
                    // প্রিন্ট বাটনে সরাসরি ক্লিক ইভেন্ট যুক্ত করা
                    var btns = document.querySelectorAll('button, a');
                    btns.forEach(function(b) {
                        if ((b.innerText || '').indexOf('প্রিন্ট করুন') !== -1 && !b.dataset.btqmPrintBound) {
                            b.dataset.btqmPrintBound = '1';
                            b.addEventListener('click', function(e) {
                                e.preventDefault();
                                if (window.BTQMAndroid && window.BTQMAndroid.printPage) {
                                    window.BTQMAndroid.printPage();
                                }
                            });
                        }
                    });
                    return;
                }

                meta.content = 'width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no';

                var oldPrintBtn = document.getElementById('btqm-auto-print-btn');
                if (oldPrintBtn) oldPrintBtn.remove();

                var style = document.getElementById('btqm-app-style');
                if (!style) {
                    style = document.createElement('style');
                    style.id = 'btqm-app-style';
                    style.innerHTML = `
                        * {
                            -webkit-tap-highlight-color: transparent !important;
                            box-sizing: border-box !important;
                        }
                        html {
                            width: 100% !important;
                            overflow-y: auto !important;
                            -webkit-overflow-scrolling: touch !important;
                        }
                        body {
                            width: 100% !important;
                            max-width: 100vw !important;
                            overflow-x: hidden !important;
                            overflow-y: auto !important;
                            margin: 0 !important;
                            padding: 0 !important;
                            font-size: 12.5px !important;
                        }
                        @media screen and (max-width: 1200px) {
                            /* অ্যাডমিন ৪-কলাম মেনু গ্রিড */
                            body.btqm-menu-page aside,
                            body.btqm-menu-page .sidebar,
                            body.btqm-menu-page nav.sidebar {
                                position: fixed !important;
                                top: 0 !important;
                                left: 0 !important;
                                width: 100vw !important;
                                height: 100vh !important;
                                z-index: 9999 !important;
                                overflow-y: auto !important;
                                background: #F4FAF7 !important;
                                padding: 10px 8px 50px 8px !important;
                            }
                            body.btqm-menu-page aside ul,
                            body.btqm-menu-page .sidebar ul,
                            body.btqm-menu-page nav.sidebar ul {
                                display: grid !important;
                                grid-template-columns: repeat(4, 1fr) !important;
                                gap: 7px !important;
                                padding: 0 !important;
                                list-style: none !important;
                            }
                            body.btqm-menu-page aside ul li a,
                            body.btqm-menu-page .sidebar ul li a,
                            body.btqm-menu-page nav.sidebar ul li a {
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
                                gap: 4px !important;
                                text-decoration: none !important;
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
                            }
                            body.btqm-menu-page main,
                            body.btqm-menu-page .main-content,
                            body.btqm-menu-page .content-wrapper {
                                display: none !important;
                            }

                            /* অ্যাডমিন ড্যাশবোর্ড ও সাব-পেজ */
                            body.btqm-content-page aside,
                            body.btqm-content-page .sidebar,
                            body.btqm-content-page nav.sidebar {
                                display: none !important;
                            }
                            body.btqm-content-page main,
                            body.btqm-content-page .main-content,
                            body.btqm-content-page .content-wrapper,
                            body.btqm-content-page .flex-grow-1,
                            body.btqm-content-page .container,
                            body.btqm-content-page .container-fluid {
                                width: 100% !important;
                                max-width: 100vw !important;
                                min-width: 0 !important;
                                margin-left: 0 !important;
                                margin-right: 0 !important;
                                padding-left: 6px !important;
                                padding-right: 6px !important;
                            }
                            body.btqm-content-page .row {
                                margin-left: 0 !important;
                                margin-right: 0 !important;
                                max-width: 100% !important;
                            }
                            body.btqm-content-page .card,
                            body.btqm-content-page .dash-hero,
                            body.btqm-content-page .hero-banner,
                            body.btqm-content-page form,
                            body.btqm-content-page input,
                            body.btqm-content-page select,
                            body.btqm-content-page textarea {
                                max-width: 100% !important;
                            }

                            /* স্টুডেন্ট প্যানেল ৩-কলাম কার্ড */
                            .btqm-st-grid {
                                display: grid !important;
                                grid-template-columns: repeat(3, 1fr) !important;
                                gap: 8px !important;
                                margin: 8px 0 !important;
                            }
                            .btqm-st-grid > * {
                                width: 100% !important;
                                max-width: 100% !important;
                                margin: 0 !important;
                                padding: 0 !important;
                                flex: none !important;
                            }
                            .btqm-st-grid a,
                            .btqm-st-grid button,
                            .btqm-st-grid .card {
                                display: flex !important;
                                flex-direction: column !important;
                                align-items: center !important;
                                justify-content: center !important;
                                text-align: center !important;
                                min-height: 78px !important;
                                padding: 8px 4px !important;
                                border-radius: 12px !important;
                                font-size: 10.5px !important;
                                font-weight: bold !important;
                                line-height: 1.2 !important;
                                gap: 5px !important;
                                box-shadow: 0 2px 6px rgba(11, 110, 79, 0.1) !important;
                            }
                            .btqm-st-grid i,
                            .btqm-st-grid svg {
                                font-size: 20px !important;
                                margin: 0 !important;
                            }
                            .btqm-st-menu-part img {
                                max-height: 135px !important;
                                width: 100% !important;
                                object-fit: cover !important;
                                border-radius: 12px !important;
                            }
                            .btqm-st-menu-part {
                                margin-bottom: 8px !important;
                            }
                            body.btqm-student-menu .btqm-st-detail {
                                display: none !important;
                            }
                            body.btqm-student-detail .btqm-st-menu-part,
                            body.btqm-student-detail .btqm-st-grid {
                                display: none !important;
                            }
                            body.btqm-student-detail .btqm-st-detail {
                                display: block !important;
                                margin-top: 6px !important;
                            }

                            /* টেবিল শুধু নিজের বক্সের ভেতরে স্ক্রল হবে */
                            .table-responsive {
                                display: block !important;
                                width: 100% !important;
                                max-width: 100% !important;
                                overflow-x: auto !important;
                                -webkit-overflow-scrolling: touch !important;
                            }
                            table {
                                width: max-content !important;
                                min-width: 100% !important;
                                border-collapse: collapse !important;
                            }
                            table th, table td {
                                white-space: nowrap !important;
                                padding: 5px 6px !important;
                                font-size: 11px !important;
                            }
                            .admit-card table th, .admit-card table td {
                                white-space: normal !important;
                                font-size: 10.5px !important;
                            }
                        }
                    `;
                    document.head.appendChild(style);
                }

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
                                sessionStorage.removeItem('btqm_st_open');
                                if (window.BTQMAndroid && window.BTQMAndroid.onLogoutClicked) {
                                    window.BTQMAndroid.onLogoutClicked();
                                }
                            });
                        }
                    }
                });

                if (!isAdmin && curUrl.indexOf('student') !== -1) {
                    var menuTexts = ['প্রোফাইল ও ভর্তি ফর্ম', 'ফলাফল', 'অ্যাডমিট কার্ড', 'রুটিন', 'নোটিশ বোর্ড', 'অভিযোগ বক্স'];

                    var allNavBtns = Array.from(document.querySelectorAll('a, button, .card'));
                    var firstMenuBtn = allNavBtns.find(function(btn) {
                        var t = (btn.innerText || '').trim();
                        return t === 'প্রোফাইল ও ভর্তি ফর্ম' || (t.indexOf('প্রোফাইল ও ভর্তি ফর্ম') !== -1 && t.length < 35);
                    });

                    var gridContainer = null;
                    if (firstMenuBtn) {
                        gridContainer = firstMenuBtn.closest('.row, .grid, .nav, .nav-pills, .nav-tabs');
                        if (gridContainer && !gridContainer.classList.contains('btqm-st-grid')) {
                            gridContainer.classList.add('btqm-st-grid');
                        }
                    }

                    if (gridContainer) {
                        var prev = gridContainer.previousElementSibling;
                        while (prev) {
                            prev.classList.add('btqm-st-menu-part');
                            prev = prev.previousElementSibling;
                        }
                        var next = gridContainer.nextElementSibling;
                        while (next) {
                            if (next.tagName !== 'SCRIPT' && next.tagName !== 'STYLE') {
                                next.classList.add('btqm-st-detail');
                            }
                            next = next.nextElementSibling;
                        }
                    }

                    if (sessionStorage.getItem('btqm_st_open') === '1') {
                        document.body.classList.remove('btqm-student-menu');
                        document.body.classList.add('btqm-student-detail');
                    } else {
                        document.body.classList.add('btqm-student-menu');
                        document.body.classList.remove('btqm-student-detail');
                    }

                    window.btqmStudentShowMenu = function() {
                        sessionStorage.removeItem('btqm_st_open');
                        document.body.classList.add('btqm-student-menu');
                        document.body.classList.remove('btqm-student-detail');
                        window.scrollTo({top: 0, behavior: 'smooth'});
                    };

                    var clickable = document.querySelectorAll('a, button, .card');
                    clickable.forEach(function(btn) {
                        var t = (btn.innerText || '').trim();
                        var isMenuBtn = menuTexts.some(function(m) { return t === m || (t.indexOf(m) !== -1 && t.length < 40); });
                        if (isMenuBtn && !btn.dataset.btqmStBound) {
                            btn.dataset.btqmStBound = '1';
                            btn.addEventListener('click', function() {
                                sessionStorage.setItem('btqm_st_open', '1');
                                setTimeout(function() {
                                    document.body.classList.remove('btqm-student-menu');
                                    document.body.classList.add('btqm-student-detail');
                                    window.scrollTo({top: 0, behavior: 'smooth'});
                                }, 80);
                            });
                        }
                    });
                }

                if (isAdmin) {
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
