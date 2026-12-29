package com.arrbisto.izanami.ui.tabs

import android.annotation.SuppressLint
import android.view.MotionEvent
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.jni.NativeIzanamiBridge.BrowserCmdType
import com.arrbisto.izanami.ui.theme.IzanamiPalette
import com.arrbisto.izanami.ui.theme.JetBrainsMonoFamily
import com.arrbisto.izanami.ui.theme.PersistentHomeBackBar
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.net.URLEncoder

private const val DOM_DISTILL_JS = """
(function(){
  try {
    var clone = document.body ? document.body.cloneNode(true) : null;
    if (!clone) return JSON.stringify({url:location.href,title:document.title,md:'',items:[]});
    clone.querySelectorAll('script,style,noscript,svg,iframe,nav,footer,aside,.cookie,.banner,.ads').forEach(function(e){e.remove();});
    var md = (clone.innerText || '').replace(/\n{3,}/g,'\n\n').trim().slice(0,12000);
    var items = [];
    var els = document.querySelectorAll('a[href],button,input,textarea,select');
    for (var i = 0; i < els.length && items.length < 40; i++) {
      var el = els[i];
      var lbl = (el.innerText || el.placeholder || el.getAttribute('aria-label') || el.name || '').trim().slice(0,48);
      items.push({id:i+1,tag:el.tagName.toLowerCase(),label:lbl,href:el.getAttribute('href')||''});
      el.setAttribute('data-izanami-id', String(i+1));
    }
    return JSON.stringify({url:location.href,title:document.title,md:md,items:items});
  } catch (err) {
    return JSON.stringify({url:location.href,title:document.title,md:'',items:[]});
  }
})();
"""

private fun normalizeBrowserUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "https://developer.android.com"
    val low = trimmed.lowercase()
    return when {
        low.startsWith("javascript:") || low.startsWith("file:") || low.startsWith("data:") -> "https://developer.android.com"
        low.startsWith("http://") || low.startsWith("https://") -> trimmed
        trimmed.contains(".") && !trimmed.contains(" ") -> "https://$trimmed"
        else -> "https://duckduckgo.com/?q=${URLEncoder.encode(trimmed, "UTF-8")}"
    }
}

private fun decodeJsStringResult(raw: String?): String {
    if (raw.isNullOrBlank() || raw == "null") return ""
    return runCatching {
        if (raw.startsWith("\"") && raw.endsWith("\"")) {
            JSONObject("{\"v\":$raw}").optString("v", "")
        } else raw
    }.getOrDefault(raw)
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun AgentBrowserTab(
    onBack: () -> Unit,
    onHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accent = Color(0xFF00B0FF)
    val botActive by NativeIzanamiBridge.browserBotActive.collectAsStateWithLifecycle()
    val botPaused by NativeIzanamiBridge.browserBotPausedByUser.collectAsStateWithLifecycle()
    val blockedCount by NativeIzanamiBridge.browserBlockedCount.collectAsStateWithLifecycle()
    val bookmarks by NativeIzanamiBridge.browserBookmarks.collectAsStateWithLifecycle()
    val lastSnapshot by NativeIzanamiBridge.browserLastSnapshot.collectAsStateWithLifecycle()

    var activeTabIndex by remember { mutableIntStateOf(1) } // 1 = Interactive User, 0 = Bot Worker
    var urlInput by remember { mutableStateOf("https://developer.android.com") }
    var botMissionUrl by remember { mutableStateOf("https://developer.android.com") }
    var currentTitle by remember { mutableStateOf("Izanami Web") }

    val userWebView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (NativeIzanamiBridge.browserShouldBlockUrl(reqUrl, isBotWorker = false)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val scheme = request?.url?.scheme?.lowercase().orEmpty()
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    if (!url.isNullOrBlank()) urlInput = url
                    currentTitle = view?.title.orEmpty().ifBlank { "Web Page" }
                }
            }
            setOnTouchListener { _, event ->
                if (event.action == MotionEvent.ACTION_DOWN) {
                    NativeIzanamiBridge.browserPauseForManualTakeover()
                }
                false
            }
            loadUrl("https://developer.android.com")
        }
    }

    val botWorkerWebView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.loadsImagesAutomatically = false
            settings.blockNetworkImage = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val reqUrl = request?.url?.toString().orEmpty()
                    if (NativeIzanamiBridge.browserShouldBlockUrl(reqUrl, isBotWorker = true)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val scheme = request?.url?.scheme?.lowercase().orEmpty()
                    return scheme != "http" && scheme != "https"
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    view?.evaluateJavascript(DOM_DISTILL_JS) { raw ->
                        val parsed = decodeJsStringResult(raw)
                        runCatching {
                            val obj = JSONObject(parsed)
                            NativeIzanamiBridge.browserPushDomSnapshot(
                                url = obj.optString("url", url.orEmpty()),
                                title = obj.optString("title", "Bot Page"),
                                cleanMarkdown = obj.optString("md", ""),
                                interactiveElementsJson = obj.optJSONArray("items")?.toString() ?: "[]",
                                autoIngestRag = true
                            )
                        }
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            userWebView.destroy()
            botWorkerWebView.destroy()
        }
    }

    LaunchedEffect(Unit) {
        NativeIzanamiBridge.browserCommands.collect { cmd ->
            val target = botWorkerWebView
            when (cmd.cmd) {
                BrowserCmdType.NAVIGATE -> {
                    val safeUrl = normalizeBrowserUrl(cmd.urlOrSelector)
                    target.loadUrl(safeUrl)
                    if (activeTabIndex == 1 && botActive && !botPaused) {
                        userWebView.loadUrl(safeUrl)
                    }
                }
                BrowserCmdType.CLICK_SELECTOR -> {
                    val quoted = JSONObject.quote(cmd.urlOrSelector)
                    target.evaluateJavascript(
                        "(function(){var el=document.querySelector('[data-izanami-id='+$quoted+']')||document.querySelector($quoted);if(el)el.click();})();",
                        null
                    )
                }
                BrowserCmdType.TYPE_SELECTOR -> {
                    val qSel = JSONObject.quote(cmd.urlOrSelector)
                    val qTxt = JSONObject.quote(cmd.textOrJs)
                    target.evaluateJavascript(
                        "(function(){var el=document.querySelector('[data-izanami-id='+$qSel+']')||document.querySelector($qSel);if(el){el.value=$qTxt;el.dispatchEvent(new Event('input',{bubbles:true}));}})();",
                        null
                    )
                }
                BrowserCmdType.SCROLL -> target.evaluateJavascript("window.scrollBy(0, ${cmd.scrollDy});", null)
                BrowserCmdType.EXTRACT_DOM -> {
                    target.evaluateJavascript(DOM_DISTILL_JS) { raw ->
                        val parsed = decodeJsStringResult(raw)
                        runCatching {
                            val obj = JSONObject(parsed)
                            NativeIzanamiBridge.browserPushDomSnapshot(
                                url = obj.optString("url", ""),
                                title = obj.optString("title", ""),
                                cleanMarkdown = obj.optString("md", ""),
                                interactiveElementsJson = obj.optJSONArray("items")?.toString() ?: "[]",
                                autoIngestRag = false
                            )
                        }
                    }
                }
                BrowserCmdType.EVAL_JS -> target.evaluateJavascript(cmd.textOrJs, null)
                BrowserCmdType.GO_BACK -> if (target.canGoBack()) target.goBack()
                BrowserCmdType.RELOAD -> target.reload()
            }
        }
    }

    fun saveCurrentPageToRag() {
        val activeView = if (activeTabIndex == 0) botWorkerWebView else userWebView
        activeView.evaluateJavascript(DOM_DISTILL_JS) { raw ->
            val parsed = decodeJsStringResult(raw)
            runCatching {
                val obj = JSONObject(parsed)
                val md = obj.optString("md", "")
                val title = obj.optString("title", currentTitle)
                val url = obj.optString("url", urlInput)
                NativeIzanamiBridge.browserPushDomSnapshot(
                    url = url,
                    title = title,
                    cleanMarkdown = md.ifBlank { "Saved page snapshot for $title ($url)" },
                    interactiveElementsJson = obj.optJSONArray("items")?.toString() ?: "[]",
                    autoIngestRag = true
                )
                Toast.makeText(context, "Saved \"$title\" to RAG MEM", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Could not capture page snapshot", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IzanamiPalette.AmoledBlack)
            .statusBarsPadding()
    ) {
        // Frosted URL & Bot Status Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xF0080C12))
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Status Pill: ACTIVE / PAUSED — MANUAL / MANUAL
                val statusLabel = when {
                    botPaused -> "PAUSED — MANUAL"
                    botActive -> "BOT: ACTIVE"
                    else -> "MANUAL"
                }
                val statusColor = when {
                    botPaused -> IzanamiPalette.Gold
                    botActive -> IzanamiPalette.Emerald
                    else -> accent
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = statusColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.72f)),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("browser_bot_status_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = statusLabel,
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = statusColor
                        )
                    }
                }

                if (botPaused) {
                    Surface(
                        onClick = { NativeIzanamiBridge.browserResumeBot() },
                        shape = RoundedCornerShape(10.dp),
                        color = IzanamiPalette.Emerald.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, IzanamiPalette.Emerald),
                        modifier = Modifier
                            .height(34.dp)
                            .testTag("browser_resume_bot_btn")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = "Resume Bot", tint = IzanamiPalette.Emerald, modifier = Modifier.size(16.dp))
                            Text("Resume", fontSize = 10.sp, color = IzanamiPalette.Emerald, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                // Shield Ad/Media Blocker Badge
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(Icons.Filled.Shield, contentDescription = "Blocked trackers", tint = IzanamiPalette.Emerald, modifier = Modifier.size(14.dp))
                    Text(
                        text = "$blockedCount",
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        color = IzanamiPalette.Emerald
                    )
                }

                // Dual Tab Switch: User (Tab 1) vs Bot Worker (Tab 0)
                Surface(
                    onClick = { activeTabIndex = if (activeTabIndex == 1) 0 else 1 },
                    shape = RoundedCornerShape(10.dp),
                    color = if (activeTabIndex == 0) IzanamiPalette.Emerald.copy(alpha = 0.2f) else accent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, if (activeTabIndex == 0) IzanamiPalette.Emerald else accent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .height(34.dp)
                        .testTag("browser_tab_switch")
                ) {
                    Box(modifier = Modifier.padding(horizontal = 9.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (activeTabIndex == 0) "TAB 0: BOT" else "TAB 1: YOU",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (activeTabIndex == 0) IzanamiPalette.Emerald else accent
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // URL/Search Bar + Navigation Icons
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { if (userWebView.canGoBack()) userWebView.goBack() },
                    modifier = Modifier.testTag("browser_back_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back page", tint = accent)
                }
                IconButton(
                    onClick = { if (userWebView.canGoForward()) userWebView.goForward() },
                    modifier = Modifier.testTag("browser_forward_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Forward page", tint = accent)
                }

                OutlinedTextField(
                    value = urlInput,
                    onValueChange = { urlInput = it },
                    singleLine = true,
                    placeholder = { Text("Search or URL", fontSize = 12.sp, color = IzanamiPalette.TextSecondary) },
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = IzanamiPalette.TextPrimary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        val dest = normalizeBrowserUrl(urlInput)
                        urlInput = dest
                        userWebView.loadUrl(dest)
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = IzanamiPalette.BorderSpec,
                        focusedContainerColor = Color(0xFF0E131B),
                        unfocusedContainerColor = Color(0xFF0B0F16)
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .onFocusChanged { if (it.isFocused) NativeIzanamiBridge.browserPauseForManualTakeover() }
                        .testTag("browser_url_input")
                )

                IconButton(
                    onClick = { userWebView.reload() },
                    modifier = Modifier.testTag("browser_reload_btn")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Reload page", tint = IzanamiPalette.TextPrimary)
                }
                IconButton(
                    onClick = { saveCurrentPageToRag() },
                    modifier = Modifier.testTag("browser_save_rag_btn")
                ) {
                    Icon(Icons.Filled.BookmarkAdded, contentDescription = "Save page to RAG MEM", tint = IzanamiPalette.Emerald)
                }
            }

            // Bookmarks Ribbon + Add Bookmark
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        NativeIzanamiBridge.browserAddBookmark(currentTitle, urlInput)
                        Toast.makeText(context, "Bookmarked", Toast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF101620),
                    border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
                    modifier = Modifier.height(36.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.BookmarkAdd, contentDescription = "Add bookmark", tint = accent, modifier = Modifier.size(16.dp))
                    }
                }
                bookmarks.forEach { (label, url) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = accent.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .height(36.dp)
                            .clickable {
                                activeTabIndex = 1
                                urlInput = url
                                userWebView.loadUrl(url)
                            }
                    ) {
                        Box(modifier = Modifier.padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = IzanamiPalette.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Main Dual WebView Stage
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(
                factory = { userWebView },
                modifier = Modifier.fillMaxSize()
            )
            if (activeTabIndex == 0) {
                // Bot Worker status overlay
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xE804080C))
                        .padding(16.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "HEADLESS BOT WORKER // TAB 0",
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = IzanamiPalette.Emerald
                        )
                        Text(
                            text = "Runs autonomous research crawls with images, video, and fonts blocked at the network layer. Last indexed URL:",
                            style = MaterialTheme.typography.bodySmall,
                            color = IzanamiPalette.TextSecondary
                        )
                        Text(
                            text = lastSnapshot.url.ifBlank { "Idle — waiting for Research Lab mission" },
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 11.sp,
                            color = accent
                        )
                        OutlinedTextField(
                            value = botMissionUrl,
                            onValueChange = { botMissionUrl = it },
                            label = { Text("Bot Mission URL", fontSize = 11.sp) },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = IzanamiPalette.TextPrimary),
                            modifier = Modifier.fillMaxWidth().testTag("browser_bot_url_input")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                onClick = {
                                    val dest = normalizeBrowserUrl(botMissionUrl)
                                    val ok = NativeIzanamiBridge.browserDispatch(
                                        NativeIzanamiBridge.BrowserCommand(BrowserCmdType.NAVIGATE, dest)
                                    )
                                    Toast.makeText(
                                        context,
                                        if (ok) "Dispatched crawl: $dest" else "Blocked by browser security guard",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = IzanamiPalette.Emerald.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, IzanamiPalette.Emerald),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("browser_bot_dispatch_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("Crawl", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IzanamiPalette.Emerald)
                                }
                            }
                            Surface(
                                onClick = {
                                    NativeIzanamiBridge.browserDispatch(
                                        NativeIzanamiBridge.BrowserCommand(BrowserCmdType.EXTRACT_DOM)
                                    )
                                    Toast.makeText(context, "Extracting DOM snapshot...", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = accent.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, accent),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("browser_bot_extract_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("Extract", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = accent)
                                }
                            }
                            Surface(
                                onClick = {
                                    NativeIzanamiBridge.browserSetBotIdle()
                                    Toast.makeText(context, "Bot worker set to IDLE", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = IzanamiPalette.Slate.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, IzanamiPalette.BorderSpec),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("browser_bot_idle_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("Set Idle", fontFamily = JetBrainsMonoFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = IzanamiPalette.TextPrimary)
                                }
                            }
                        }
                        if (lastSnapshot.cleanMarkdown.isNotBlank()) {
                            Text(
                                text = lastSnapshot.cleanMarkdown.take(420),
                                style = MaterialTheme.typography.bodySmall,
                                color = IzanamiPalette.TextPrimary,
                                maxLines = 12,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                    }
                }
            }
        }

        PersistentHomeBackBar(
            currentTitle = "Browser",
            accent = accent,
            onBack = onBack,
            onHome = onHome
        )
    }
}
