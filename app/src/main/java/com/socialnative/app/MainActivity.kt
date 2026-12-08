package com.socialnative.app

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

private enum class Tab(val title: String, val url: String, val icon: ImageVector) {
    HOME("หน้าหลัก", WebPolicy.HOME, Icons.Default.Home),
    MESSAGES("ข้อความ", WebPolicy.MESSAGES, Icons.Default.ChatBubbleOutline),
    NOTIFICATIONS("แจ้งเตือน", WebPolicy.NOTIFICATIONS, Icons.Default.Notifications),
    MENU("เมนู", WebPolicy.MENU, Icons.Default.Menu)
}

class MainActivity : ComponentActivity() {
    private var browser: WebView? = null
    private var savedBrowser: Bundle? = null
    private var selected by mutableStateOf(Tab.HOME)
    private var pageUrl by mutableStateOf(WebPolicy.HOME)
    private var pageLoadProgress by mutableIntStateOf(0)
    private var error by mutableStateOf<String?>(null)
    private var generation by mutableIntStateOf(0)
    private var loadSequence = 0L
    private var visibleContent = false
    private var requestedUrl = WebPolicy.HOME
    private var pageStatus by mutableStateOf("กำลังเชื่อมต่อ")
    private var useLightSite by mutableStateOf(false)
    private var showSettings by mutableStateOf(false)
    private var darkChoice by mutableIntStateOf(0)
    private var fileCallback: ValueCallback<Array<Uri>>? = null
    private var mediaRequest: PermissionRequest? = null
    private var externalDialog: AlertDialog? = null
    private var fullScreen: View? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null

    private val files = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        fileCallback?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        fileCallback = null
    }
    private val media = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val request = mediaRequest
        mediaRequest = null
        if (request != null) completeMediaPermission(request)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        savedBrowser = savedInstanceState?.getBundle("browser")
        useLightSite = getPreferences(MODE_PRIVATE).getBoolean("lightSite", true)
        pageUrl = savedInstanceState?.getString("url")?.takeIf(WebPolicy::trusted) ?: WebPolicy.HOME
        if (savedInstanceState == null && useLightSite) pageUrl = "https://web.facebook.com/"
        requestedUrl = pageUrl
        selected = Tab.entries.firstOrNull { it.name == savedInstanceState?.getString("tab") } ?: Tab.HOME
        darkChoice = getPreferences(MODE_PRIVATE).getInt("theme", 0)
        WebView.setWebContentsDebuggingEnabled(false)
        setContent {
            val dark = when (darkChoice) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
            val colors = if (dark) darkColorScheme(primary = Color(0xFF82B6FF), background = Color(0xFF18191A),
                surface = Color(0xFF242526), onSurface = Color(0xFFE4E6EB))
            else lightColorScheme(primary = Color(0xFF1877F2), background = Color(0xFFF0F2F5), surface = Color.White)
            MaterialTheme(colorScheme = colors) {
                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !dark
                    controller.isAppearanceLightNavigationBars = !dark
                }
                SocialScreen()
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun SocialScreen() {
        BackHandler(enabled = true) {
            when {
                fullScreen != null -> closeFullscreen()
                showSettings -> showSettings = false
                browser?.canGoBack() == true -> browser?.goBack()
                selected != Tab.HOME -> navigate(Tab.HOME)
                else -> finish()
            }
        }
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    title = { Text(if (selected == Tab.HOME) "SocialNative" else selected.title,
                        color = if (selected == Tab.HOME) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.headlineSmall) },
                    actions = {
                        IconButton(onClick = { openPage(if (useLightSite) WebPolicy.SEARCH.replace("https://m.facebook.com/", "https://web.facebook.com/") else WebPolicy.SEARCH) }) {
                            Icon(Icons.Default.Search, contentDescription = "ค้นหา")
                        }
                        IconButton(onClick = { navigate(Tab.MESSAGES) }) {
                            Icon(Icons.Default.ChatBubbleOutline, contentDescription = "ข้อความ")
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "ตั้งค่าแอป")
                        }
                    }
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    Tab.entries.forEach { tab ->
                        NavigationBarItem(selected = selected == tab, onClick = { navigate(tab) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.title) })
                    }
                }
            }
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                key(generation) {
                    AndroidView(factory = { createBrowser() }, modifier = Modifier.fillMaxSize())
                }
                if (pageLoadProgress in 0..99 && error == null) {
                    LinearProgressIndicator(progress = { pageLoadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter))
                    if (!visibleContent && pageLoadProgress < 100) {
                        Surface(Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.medium) {
                            Text("กำลังโหลด Facebook…", modifier = Modifier.padding(16.dp))
                        }
                    }
                }
                error?.let { message ->
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Default.CloudOff, null, modifier = Modifier.size(48.dp))
                            Spacer(Modifier.height(16.dp))
                            Text("ไม่สามารถเปิดหน้านี้ได้", style = MaterialTheme.typography.titleLarge)
                            Text(message, modifier = Modifier.padding(vertical = 12.dp))
                            Text(pageStatus, style = MaterialTheme.typography.bodySmall)
                            Button(onClick = { openPage(requestedUrl) }) { Text("ลองอีกครั้ง") }
                            TextButton(onClick = { switchSite() }) {
                                Text(if (useLightSite) "ลองเว็บไซต์หลัก" else "ลองเว็บไซต์แบบเบา")
                            }
                            TextButton(onClick = { openPage("https://www.facebook.com/login/") }) { Text("เปิดหน้าเข้าสู่ระบบ Facebook") }
                            TextButton(onClick = { confirmExternal(Uri.parse(requestedUrl)) }) { Text("ตรวจสอบด้วยเบราว์เซอร์ของเครื่อง") }
                        }
                    }
                }
            }
        }
        if (showSettings) {
            ModalBottomSheet(onDismissRequest = { showSettings = false }) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ตั้งค่า SocialNative", style = MaterialTheme.typography.headlineSmall)
                    Text("ธีมของแอป")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ตามระบบ", "สว่าง", "มืด").forEachIndexed { index, title ->
                            FilterChip(selected = darkChoice == index, onClick = {
                                darkChoice = index
                                getPreferences(MODE_PRIVATE).edit().putInt("theme", index).apply()
                            }, label = { Text(title) })
                        }
                    }
                    HorizontalDivider()
                    Text("เว็บไซต์: " + if (useLightSite) "แบบเบา" else "แบบปกติ")
                    TextButton(onClick = { showSettings = false; switchSite() }) {
                        Text(if (useLightSite) "เปลี่ยนเป็นเว็บไซต์ปกติ" else "เปลี่ยนเป็นเว็บไซต์แบบเบา")
                    }
                    Text("WebView: " + (WebView.getCurrentWebViewPackage()?.versionName ?: "ไม่ทราบ") +
                        " • " + pageStatus, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        browser?.clearCache(true)
                        showSettings = false
                        android.widget.Toast.makeText(this@MainActivity, "ล้างแคชแล้ว", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text("ล้างแคช (ไม่ออกจากบัญชี)") }
                    TextButton(onClick = {
                        showSettings = false
                        openPage(requestedUrl)
                    }) { Text("โหลดหน้าปัจจุบันใหม่") }
                    Text("แอปอิสระที่ไม่เกี่ยวข้องกับ Meta • ข้อมูลบัญชีอยู่ในเว็บไซต์จริง",
                        style = MaterialTheme.typography.bodySmall)
                    Text("การแจ้งเตือนเบื้องหลังและการโทรยังไม่ได้รับการยืนยัน",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }

    private fun navigate(tab: Tab) {
        selected = tab
        openPage(if (useLightSite)
            tab.url.replace("https://m.facebook.com/", "https://web.facebook.com/")
                .replace("https://www.facebook.com/", "https://web.facebook.com/") else tab.url)
    }

    private fun switchSite() {
        useLightSite = !useLightSite
        getPreferences(MODE_PRIVATE).edit().putBoolean("lightSite", useLightSite).apply()
        navigate(selected)
    }

    private fun startLoad(view: WebView, url: String) {
        val token = ++loadSequence
        visibleContent = false
        pageLoadProgress = 0
        error = null
        pageStatus = "กำลังโหลด " + (Uri.parse(url).host ?: "Facebook")
        view.postDelayed({
            if (browser === view && token == loadSequence && !visibleContent && error == null) {
                checkPageContent(view, token, true)
            }
        }, 30_000L)
    }

    private fun checkPageContent(view: WebView, token: Long, finalCheck: Boolean) {
        if (browser !== view || token != loadSequence || error != null) return
        if (!WebPolicy.trusted(view.url.orEmpty())) {
            if (finalCheck) {
                pageStatus = "ไม่พบหน้าเว็บไซต์ที่เชื่อถือได้"
                error = "เว็บไซต์ยังไม่แสดงเนื้อหา กรุณาลองใหม่"
                pageLoadProgress = 100
            }
            return
        }
        // Read only a boolean about document visibility; never read or export account data.
        view.evaluateJavascript(
            "(function(){var b=document.body;if(!b)return false;return !!(b.innerText.trim().length || b.querySelector('input,button,img,video,canvas,[role=button]'));})()"
        ) { result ->
            if (browser !== view || token != loadSequence || error != null) return@evaluateJavascript
            if (result == "true") {
                visibleContent = true
                pageStatus = "พบเนื้อหาของเว็บไซต์"
            } else if (finalCheck) {
                pageStatus = "หน้าเว็บว่าง หรือโหลดไม่ครบ"
                error = "Facebook ยังไม่แสดงเนื้อหา ลองเปลี่ยนเว็บไซต์หรือตรวจสอบ Android System WebView"
                pageLoadProgress = 100
            }
        }
    }

    private fun openPage(url: String) {
        if (!WebPolicy.trusted(url)) return
        requestedUrl = url
        pageUrl = url
        browser?.let {
            it.stopLoading()
            startLoad(it, url)
            it.loadUrl(url)
        }
    }

    @Suppress("SetJavaScriptEnabled")
    private fun createBrowser(): WebView {
        val view = WebView(this)
        browser = view
        view.setBackgroundColor(AndroidColor.WHITE)
        view.setLayerType(View.LAYER_TYPE_NONE, null)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = false
            loadsImagesAutomatically = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            safeBrowsingEnabled = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mediaPlaybackRequiresUserGesture = true
            builtInZoomControls = false
            displayZoomControls = false
        }
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(view, false)
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                if (!request.isForMainFrame) return false
                val url = request.url.toString()
                if (WebPolicy.trusted(url)) return false
                if (request.url.scheme == "https") confirmExternal(request.url)
                return true
            }
            override fun onPageStarted(v: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                if (url != null && WebPolicy.trusted(url)) {
                    pageUrl = url
                    startLoad(v, url)
                }
            }
            override fun onPageCommitVisible(v: WebView, url: String?) {
                if (browser === v && error == null) checkPageContent(v, loadSequence, false)
            }
            override fun onPageFinished(v: WebView, url: String?) {
                if (browser !== v) return
                pageLoadProgress = 100
                CookieManager.getInstance().flush()
                if (error != null) return
                val token = loadSequence
                v.postDelayed({ checkPageContent(v, token, false) }, 1200L)
                v.postDelayed({ if (!visibleContent) checkPageContent(v, token, true) }, 8000L)
            }
            override fun onReceivedError(v: WebView, request: WebResourceRequest, failure: WebResourceError) {
                if (request.isForMainFrame) {
                    pageStatus = "WebView error " + failure.errorCode
                    error = "ตรวจสอบอินเทอร์เน็ตและลองใหม่"
                    pageLoadProgress = 100
                }
            }
            override fun onReceivedHttpError(v: WebView, request: WebResourceRequest, response: android.webkit.WebResourceResponse) {
                if (request.isForMainFrame && response.statusCode >= 400) {
                    pageStatus = "HTTP " + response.statusCode
                    error = "เว็บไซต์ไม่สามารถแสดงหน้านี้ได้"
                    pageLoadProgress = 100
                }
            }
            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                closeFullscreen()
                (v.parent as? ViewGroup)?.removeView(v)
                v.destroy()
                browser = null
                generation++
                error = "ระบบแสดงผลเริ่มใหม่แล้ว"
                return true
            }
        }
        view.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, value: Int) { pageLoadProgress = value }
            override fun onShowFileChooser(v: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                if (!WebPolicy.trusted(v.url.orEmpty())) { callback.onReceiveValue(null); return true }
                fileCallback?.onReceiveValue(null)
                fileCallback = callback
                return try {
                    files.launch(params.createIntent())
                    true
                } catch (_: Exception) {
                    fileCallback = null
                    callback.onReceiveValue(null)
                    true
                }
            }
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread { askMediaPermission(request) }
            }
            override fun onPermissionRequestCanceled(request: PermissionRequest) {
                if (mediaRequest == request) mediaRequest = null
            }
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (fullScreen != null) { callback.onCustomViewHidden(); return }
                fullScreen = view
                fullScreenCallback = callback
                (window.decorView as FrameLayout).addView(view, FrameLayout.LayoutParams(-1, -1))
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            override fun onHideCustomView() { closeFullscreen() }
        }
        view.setDownloadListener { url, _, _, _, _ ->
            val uri = Uri.parse(url)
            if (uri.scheme == "https") confirmExternal(uri)
        }
        val previous = savedBrowser
        savedBrowser = null
        if (previous == null || view.restoreState(previous) == null) {
            val initial = pageUrl.takeIf(WebPolicy::trusted) ?: WebPolicy.HOME
            startLoad(view, initial)
            view.loadUrl(initial)
        } else {
            startLoad(view, pageUrl)
            val token = loadSequence
            view.postDelayed({ checkPageContent(view, token, false) }, 1500L)
        }
        return view
    }

    private fun askMediaPermission(request: PermissionRequest) {
        val allowedResources = setOf(PermissionRequest.RESOURCE_AUDIO_CAPTURE, PermissionRequest.RESOURCE_VIDEO_CAPTURE)
        if (!WebPolicy.trusted(request.origin.toString()) || !WebPolicy.trusted(browser?.url.orEmpty()) ||
            request.resources.any { it !in allowedResources } || mediaRequest != null) {
            request.deny()
            return
        }
        mediaRequest = request
        AlertDialog.Builder(this).setTitle("อนุญาตกล้องหรือไมโครโฟน?")
            .setMessage("เว็บไซต์ " + request.origin.host + " ขอใช้กล้องหรือไมโครโฟนเพื่อการสนทนา")
            .setNegativeButton("ไม่อนุญาต") { _, _ ->
                if (mediaRequest == request) { mediaRequest = null; request.deny() }
            }
            .setOnCancelListener {
                if (mediaRequest == request) { mediaRequest = null; request.deny() }
            }
            .setPositiveButton("อนุญาต") { _, _ ->
                if (mediaRequest == request) {
                    val permissions = request.resources.map {
                        if (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE) Manifest.permission.CAMERA
                        else Manifest.permission.RECORD_AUDIO
                    }.distinct().toTypedArray()
                    media.launch(permissions)
                }
            }.show()
    }

    private fun completeMediaPermission(request: PermissionRequest) {
        if (!WebPolicy.trusted(request.origin.toString()) || !WebPolicy.trusted(browser?.url.orEmpty())) {
            request.deny(); return
        }
        val granted = request.resources.filter {
            val permission = when (it) {
                PermissionRequest.RESOURCE_VIDEO_CAPTURE -> Manifest.permission.CAMERA
                PermissionRequest.RESOURCE_AUDIO_CAPTURE -> Manifest.permission.RECORD_AUDIO
                else -> null
            }
            permission != null && ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED
        }.toTypedArray()
        if (granted.isEmpty()) request.deny() else request.grant(granted)
    }

    private fun confirmExternal(uri: Uri) {
        if (uri.scheme != "https" || externalDialog?.isShowing == true) return
        externalDialog = AlertDialog.Builder(this).setTitle("เปิดลิงก์ภายนอก")
            .setMessage("เปิด " + (uri.host ?: "เว็บไซต์") + " ในเบราว์เซอร์ของเครื่อง?")
            .setNegativeButton("ยกเลิก", null)
            .setPositiveButton("เปิด") { _, _ ->
                try { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                catch (_: Exception) { android.widget.Toast.makeText(this, "ไม่พบแอปที่เปิดลิงก์ได้", android.widget.Toast.LENGTH_SHORT).show() }
            }.show()
    }

    private fun closeFullscreen() {
        val view = fullScreen ?: return
        (view.parent as? ViewGroup)?.removeView(view)
        fullScreen = null
        fullScreenCallback?.onCustomViewHidden()
        fullScreenCallback = null
        WindowCompat.getInsetsController(window, window.decorView).show(WindowInsetsCompat.Type.systemBars())
    }

    override fun onSaveInstanceState(outState: Bundle) {
        val state = Bundle()
        browser?.saveState(state)
        outState.putBundle("browser", state)
        outState.putString("url", pageUrl)
        outState.putString("tab", selected.name)
        super.onSaveInstanceState(outState)
    }
    override fun onResume() { super.onResume(); browser?.onResume() }
    override fun onPause() { browser?.onPause(); CookieManager.getInstance().flush(); super.onPause() }
    override fun onDestroy() {
        closeFullscreen()
        externalDialog?.dismiss()
        fileCallback?.onReceiveValue(null)
        fileCallback = null
        mediaRequest?.deny()
        mediaRequest = null
        browser?.let { (it.parent as? ViewGroup)?.removeView(it); it.destroy() }
        browser = null
        super.onDestroy()
    }
}
