package com.graphos.app.apps.browser

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebResponse
import org.mozilla.geckoview.WebRequestError

private data class BrowserTabState(
    val id: Int,
    val title: String = "New Tab",
    val url: String = "https://example.com",
    val progress: Int = 0,
    val loading: Boolean = false,
    val canBack: Boolean = false,
    val canForward: Boolean = false,
    val session: GeckoSession = GeckoSession(),
)

private object GeckoRuntimeHolder {
    @Volatile private var runtime: GeckoRuntime? = null
    fun get(context: Context): GeckoRuntime {
        return runtime ?: synchronized(this) {
            runtime ?: GeckoRuntime.create(context.applicationContext, GeckoRuntimeSettings.Builder().build()).also { runtime = it }
        }
    }
}

@Composable
fun BrowserApp() {
    val context = LocalContext.current
    val runtime = remember { GeckoRuntimeHolder.get(context) }
    var nextId by remember { mutableIntStateOf(2) }
    val tabs = remember { mutableStateListOf(BrowserTabState(id = 1, title = "Home", url = "https://example.com")) }
    var active by remember { mutableIntStateOf(0) }
    val activeTab = tabs.getOrNull(active)
    var urlInput by remember(activeTab?.id) { mutableStateOf(activeTab?.url ?: "https://example.com") }
    val bookmarks = remember { mutableStateListOf("https://example.com", "https://www.wikipedia.org", "https://ubuntu.com") }
    var status by remember { mutableStateOf("Firefox/GeckoView browser (no WebView).") }
    val opened = remember { mutableSetOf<Int>() }

    fun updateTab(id: Int, transform: (BrowserTabState) -> BrowserTabState) {
        val idx = tabs.indexOfFirst { it.id == id }
        if (idx >= 0) tabs[idx] = transform(tabs[idx])
    }
    fun normalize(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return "https://example.com"
        return if ("://" in t || t.startsWith("about:")) t else "https://$t"
    }

    fun attachDelegates(tab: BrowserTabState) {
        val id = tab.id
        tab.session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(session: GeckoSession, url: String?, perms: MutableList<GeckoSession.PermissionDelegate.ContentPermission>) {
                val u = url ?: return
                updateTab(id) { it.copy(url = u) }
                if (tabs.getOrNull(active)?.id == id) urlInput = u
            }
            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) { updateTab(id) { it.copy(canBack = canGoBack) } }
            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) { updateTab(id) { it.copy(canForward = canGoForward) } }
            override fun onLoadRequest(session: GeckoSession, request: GeckoSession.NavigationDelegate.LoadRequest): GeckoResult<AllowOrDeny>? = GeckoResult.allow()
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                val nid = nextId++
                val nt = BrowserTabState(id = nid, title = uri, url = uri)
                tabs.add(nt); active = tabs.lastIndex
                attachDelegates(nt); nt.session.open(runtime); nt.session.loadUri(uri)
                return GeckoResult.fromValue(null)
            }
            override fun onLoadError(session: GeckoSession, uri: String?, error: WebRequestError): GeckoResult<String>? {
                status = "Load error: ${error.category}/${error.code} ${uri ?: ""}"
                updateTab(id) { it.copy(loading = false) }
                return null
            }
        }
        tab.session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) { updateTab(id) { it.copy(loading = true, url = url, progress = 0) }; if (tabs.getOrNull(active)?.id == id) status = "Loading $url" }
            override fun onPageStop(session: GeckoSession, success: Boolean) { updateTab(id) { it.copy(loading = false, progress = 100) }; if (tabs.getOrNull(active)?.id == id) status = if (success) "Loaded" else "Load failed" }
            override fun onProgressChange(session: GeckoSession, progress: Int) { updateTab(id) { it.copy(progress = progress) } }
        }
        tab.session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) { updateTab(id) { it.copy(title = title?.takeIf { it.isNotBlank() } ?: it.title) } }
            override fun onExternalResponse(session: GeckoSession, response: WebResponse) {
                try {
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                    val req = DownloadManager.Request(Uri.parse(response.uri))
                    val name = response.filename?.ifBlank { null } ?: Uri.parse(response.uri).lastPathSegment ?: "download"
                    req.setTitle(name); req.setDescription("GraphOS browser download")
                    response.contentType?.let { req.setMimeType(it) }
                    req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                    dm.enqueue(req); status = "Download started: $name"
                } catch (e: Exception) { status = "Download failed: ${e.message}" }
            }
        }
    }

    fun ensureOpen(tab: BrowserTabState) {
        if (opened.add(tab.id)) { attachDelegates(tab); tab.session.open(runtime); tab.session.loadUri(tab.url) }
    }

    fun loadInActive(raw: String) {
        val t = activeTab ?: return
        val fixed = normalize(raw)
        urlInput = fixed; updateTab(t.id) { it.copy(url = fixed) }
        ensureOpen(t); t.session.loadUri(fixed)
    }

    LaunchedEffect(Unit) { tabs.firstOrNull()?.let { ensureOpen(it) } }
    LaunchedEffect(activeTab?.id) { urlInput = activeTab?.url ?: "https://example.com"; activeTab?.let { ensureOpen(it) } }
    DisposableEffect(Unit) { onDispose { tabs.forEach { runCatching { it.session.close() } } } }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Browser (Firefox engine)", style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val id = nextId++; val t = BrowserTabState(id = id)
                tabs.add(t); active = tabs.lastIndex; ensureOpen(t)
            }) { Text("New tab") }
            OutlinedButton(onClick = {
                if (tabs.size > 1) { runCatching { tabs[active].session.close() }; opened.remove(tabs[active].id); tabs.removeAt(active); active = active.coerceAtMost(tabs.lastIndex) }
            }) { Text("Close tab") }
            OutlinedButton(onClick = { val u = activeTab?.url ?: return@OutlinedButton; if (!bookmarks.contains(u)) bookmarks.add(u); status = "Bookmarked $u" }) { Text("Bookmark") }
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tabs, key = { _, t -> t.id }) { i, t -> FilterChip(selected = i == active, onClick = { active = i }, label = { Text(t.title.take(18)) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = { activeTab?.session?.goBack() }, enabled = activeTab?.canBack == true) { Text("Back") }
            OutlinedButton(onClick = { activeTab?.session?.goForward() }, enabled = activeTab?.canForward == true) { Text("Forward") }
            OutlinedButton(onClick = { activeTab?.session?.reload() }) { Text("Reload") }
            OutlinedTextField(value = urlInput, onValueChange = { urlInput = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Address") })
            Button(onClick = { loadInActive(urlInput) }) { Text("Go") }
        }
        if (activeTab?.loading == true) {
            LinearProgressIndicator(progress = { ((activeTab?.progress ?: 0) / 100f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Bookmarks:", style = MaterialTheme.typography.labelMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(bookmarks) { _, b -> OutlinedButton(onClick = { loadInActive(b) }) { Text(Uri.parse(b).host ?: b.take(20)) } }
            }
        }
        Spacer(Modifier.height(2.dp))
        val current = activeTab
        if (current != null) {
            key(current.id) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        org.mozilla.geckoview.GeckoView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                            setSession(current.session)
                        }
                    },
                    update = { view -> if (view.session != current.session) view.setSession(current.session) }
                )
            }
        }
    }
}
