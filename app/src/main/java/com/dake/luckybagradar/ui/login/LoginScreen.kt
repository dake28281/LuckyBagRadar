package com.dake.luckybagradar.ui.login

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dake.luckybagradar.LuckyBagApp
import com.dake.luckybagradar.data.DouyinSessionStore
import com.dake.luckybagradar.data.DouyinWebDataSource
import com.dake.luckybagradar.ui.theme.Bg
import com.dake.luckybagradar.ui.theme.DouyinCyan
import com.dake.luckybagradar.ui.theme.Amber
import com.dake.luckybagradar.ui.theme.DouyinRed
import com.dake.luckybagradar.ui.theme.Green
import com.dake.luckybagradar.ui.theme.Outline
import com.dake.luckybagradar.ui.theme.Surface
import com.dake.luckybagradar.ui.theme.SurfaceHigh
import com.dake.luckybagradar.ui.theme.TextPrimary
import com.dake.luckybagradar.ui.theme.TextSecondary
import com.dake.luckybagradar.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 抖音登录页：内嵌 WebView 打开抖音网页版，用户扫码/验证码登录后
 * 自动读取 CookieManager 中的登录态 Cookie 并持久化，用于后续实时数据请求。
 */
@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onSessionChanged: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as LuckyBagApp
    val session = app.container.sessionStore
    val cookie by session.cookie.collectAsStateWithLifecycle()
    val loggedIn = DouyinSessionStore.isLoggedInCookie(cookie)

    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var webView by remember { mutableStateOf<WebView?>(null) }
    var showPasteDialog by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var pasteError by remember { mutableStateOf<String?>(null) }
    var webLoading by remember { mutableStateOf(true) }

    fun toast(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    fun collectWebCookies(): String {
        val cm = CookieManager.getInstance()
        val parts = listOf(
            cm.getCookie("https://www.douyin.com"),
            cm.getCookie("https://live.douyin.com"),
            cm.getCookie("https://www.douyin.com/"),
        )
        return DouyinSessionStore.mergeCookies(*parts.toTypedArray())
    }

    // 登录成功后保存 Cookie，回到上一页并触发数据刷新
    fun acceptCookie(raw: String, source: String) {
        val normalized = DouyinSessionStore.normalizeCookie(raw)
        if (!DouyinSessionStore.isLoggedInCookie(normalized)) return
        session.updateCookie(normalized)
        CookieManager.getInstance().flush()
        onSessionChanged()
        toast(if (source == "web") "登录成功，登录态已加密保存" else "Cookie 已加密保存")
        onBack()
    }

    // 退出登录：除删除加密密文与密钥外，彻底清理 WebView 的 Cookie、本地存储与表单数据
    fun clearWebLoginData() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.removeAllCookies { cookieManager.flush() }
        runCatching { WebStorage.getInstance().deleteAllData() }
        runCatching {
            val db = WebViewDatabase.getInstance(context)
            @Suppress("DEPRECATION")
            db.clearFormData()
            db.clearHttpAuthUsernamePassword()
        }
    }

    // 轮询 WebView 的 Cookie，一旦出现登录凭证立即保存（无需用户手动点按钮）
    LaunchedEffect(loggedIn) {
        if (loggedIn) return@LaunchedEffect
        while (true) {
            delay(1500)
            val merged = collectWebCookies()
            if (DouyinSessionStore.isLoggedInCookie(merged)) {
                acceptCookie(merged, "web")
                break
            }
        }
    }

    BackHandler {
        val wv = webView
        if (wv != null && wv.canGoBack()) wv.goBack() else onBack()
    }

    Scaffold(
        containerColor = Bg,
        topBar = { LoginTopBar(onBack = onBack, onPaste = { pasteError = null; showPasteDialog = true }) },
        snackbarHost = {
            SnackbarHost(snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = Color(0xFF2B2D33),
                    contentColor = Color.White,
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            LoginNotice(loggedIn = loggedIn)

            if (loggedIn) {
                LoggedInPanel(
                    onLogout = {
                        session.clear()
                        clearWebLoginData()
                        onSessionChanged()
                        toast("已退出登录，本地 Cookie 与网页数据已清除")
                    },
                    onBack = onBack,
                )
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.White),
                ) {
                    DouyinLoginWebView(
                        modifier = Modifier.fillMaxSize(),
                        onPageFinished = { webLoading = false },
                        onWebViewCreated = { webView = it },
                    )
                    if (webLoading) {
                        Text(
                            text = "正在加载抖音登录页…",
                            fontSize = 12.sp,
                            color = TextSecondary,
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 16.dp),
                        )
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            containerColor = Surface,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = { Text("粘贴 Cookie 登录", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
            text = {
                Column {
                    Text(
                        text = "如果网页登录不方便，可在已登录抖音的浏览器开发者工具中复制 Cookie（需包含 sessionid），粘贴到这里。Cookie 仅加密保存于本机，请勿分享给他人：",
                        fontSize = 12.sp,
                        color = TextSecondary,
                        lineHeight = 18.sp,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = pasteText,
                        onValueChange = {
                            pasteText = it
                            pasteError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                        maxLines = 8,
                        placeholder = { Text("sessionid=...; ttwid=...; msToken=...", fontSize = 12.sp) },
                        isError = pasteError != null,
                        supportingText = pasteError?.let { err -> { Text(err, color = Color(0xFFD9534F)) } },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val normalized = DouyinSessionStore.normalizeCookie(pasteText)
                    if (!DouyinSessionStore.isLoggedInCookie(normalized)) {
                        pasteError = "未找到 sessionid，请粘贴登录抖音后的完整 Cookie"
                    } else {
                        showPasteDialog = false
                        pasteText = ""
                        acceptCookie(normalized, "paste")
                    }
                }) {
                    Text("保存", color = Amber, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) {
                    Text("取消", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun LoginTopBar(onBack: () -> Unit, onPaste: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(Bg)
            .statusBarsPadding()
            .height(52.dp)
            .padding(horizontal = 6.dp),
    ) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回",
                tint = TextPrimary,
            )
        }
        Text(
            text = "登录抖音",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            modifier = Modifier.align(Alignment.Center),
        )
        TextButton(
            onClick = onPaste,
            modifier = Modifier.align(Alignment.CenterEnd),
        ) {
            Icon(
                Icons.Rounded.ContentPaste,
                contentDescription = null,
                tint = Amber,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text("粘贴 Cookie", fontSize = 12.sp, color = Amber, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LoginNotice(loggedIn: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (loggedIn) Green.copy(alpha = 0.10f) else DouyinCyan.copy(alpha = 0.08f)
            )
            .border(
                1.dp,
                if (loggedIn) Green.copy(alpha = 0.35f) else DouyinCyan.copy(alpha = 0.25f),
                RoundedCornerShape(12.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (loggedIn) Icons.Rounded.CheckCircle else Icons.Rounded.Lock,
            contentDescription = null,
            tint = if (loggedIn) Green else DouyinCyan,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (loggedIn) {
                "已登录抖音。登录态 Cookie 已用系统 Keystore 加密，仅保存在本机，仅用于读取福袋明细（奖品、倒计时、参与人数）。"
            } else {
                "建议使用抖音小号登录。登录态 Cookie 会加密保存在本机（系统 Keystore），请勿分享给他人；退出登录会清除本地 Cookie 与网页数据。"
            },
            fontSize = 12.sp,
            color = TextSecondary,
            lineHeight = 17.sp,
        )
    }
}

@Composable
private fun LoggedInPanel(onLogout: () -> Unit, onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(50))
                .background(Green.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = Green,
                modifier = Modifier.size(38.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("登录态已生效", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(
            text = "现在可以读取带签名的福袋明细，首页会自动刷新更多进行中的直播间。",
            fontSize = 12.sp,
            color = TextSecondary,
        )
        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Surface)
                .border(1.dp, Outline, RoundedCornerShape(14.dp))
                .clickable(onClick = onBack)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Person, contentDescription = null, tint = DouyinCyan, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("返回首页", fontSize = 14.sp, color = TextPrimary, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Surface)
                .border(1.dp, Outline, RoundedCornerShape(14.dp))
                .clickable(onClick = onLogout)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text("退出登录（清除本地 Cookie）", fontSize = 14.sp, color = TextSecondary, modifier = Modifier.weight(1f))
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun DouyinLoginWebView(
    modifier: Modifier,
    onPageFinished: () -> Unit,
    onWebViewCreated: (WebView) -> Unit,
) {
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.userAgentString = DouyinWebDataSource.USER_AGENT
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            setBackgroundColor(android.graphics.Color.WHITE)
            webChromeClient = WebChromeClient()
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    onPageFinished()
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val url = request?.url?.toString().orEmpty()
                    // 只允许在 WebView 内加载 HTTPS 页面；明文 HTTP 与其它 App scheme（snssdk:// 等）直接拦截
                    return !url.startsWith("https://")
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onWebViewCreated(webView)
        // 从直播网页版进入：页面会下发 ttwid 等直播域 Cookie，右上角可直接扫码/验证码登录
        webView.loadUrl("https://live.douyin.com/")
        onDispose {
            webView.stopLoading()
            webView.destroy()
        }
    }

    AndroidView(factory = { webView }, modifier = modifier)
}
