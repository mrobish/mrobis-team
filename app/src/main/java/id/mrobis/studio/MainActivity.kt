package id.mrobis.studio

import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog as ComposeAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Calendar
import kotlin.math.roundToInt

/**
 * mrobis Team: Pusat Akun + ruang kerja Muse per akun.
 *
 * Keamanan sesi/cookie (prioritas Bos):
 * - satu profil WebView per akun, cookie tidak pernah dibaca isinya,
 *   tidak diekspor, tidak disinkronkan, tidak dicatat;
 * - user-agent tidak diubah, tidak ada otomasi klik/ketik, tidak ada
 *   polling agresif ke muse.ai;
 * - cadangan aplikasi dimatikan total di manifest;
 * - login Google dibuka di browser luar (larangan OAuth WebView).
 */
class MainActivity : ComponentActivity() {

    private val webViews = mutableMapOf<String, WebView>()
    private val warmOrder = mutableListOf<String>()
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var statusMessage by mutableStateOf("")
    private var currentAccounts: MutableList<Account> = mutableListOf()

    private val fileChooserLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val results = WebChromeClient.FileChooserParams.parseResult(
            result.resultCode, result.data
        )
        filePathCallback?.onReceiveValue(results)
        filePathCallback = null
    }

    val multiProfileSupported: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Ink, background = Canvas, surface = Color.White
                )
            ) {
                AppRoot()
            }
        }
        if (multiProfileSupported) {
            Updater.check(this, manual = false) { statusMessage = it }
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    // ---------- akun ----------

    data class Account(
        val id: String,
        var name: String,
        val profileName: String,
        val colorIndex: Int,
        var photoPath: String? = null,
        var lastOpened: Long = 0L,
        var detectedName: String? = null,
        var quotaPercentUsed: Double? = null,
        var usageLabel: String? = null,
        var topupLabel: String? = null,
        var quotaAt: Long = 0L
    )

    private fun loadAccounts(): MutableList<Account> {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val raw = prefs.getString(KEY_ACCOUNTS, null)
        if (raw.isNullOrBlank()) {
            // Enam slot awal memakai nama profil versi sebelumnya agar
            // sesi yang sudah login tidak hilang saat pembaruan.
            val defaults = (1..6).map { n ->
                Account("akun-$n", "Akun $n", "akun-$n", n - 1)
            }.toMutableList()
            saveAccounts(defaults)
            return defaults
        }
        val array = JSONArray(raw)
        return MutableList(array.length()) { i ->
            val o = array.getJSONObject(i)
            Account(
                id = o.getString("id"),
                name = o.getString("name"),
                profileName = o.getString("profile"),
                colorIndex = o.optInt("color", i),
                photoPath = o.optString("photo").takeIf { it.isNotBlank() },
                lastOpened = o.optLong("lastOpened", 0L),
                detectedName = o.optString("detected").takeIf { it.isNotBlank() },
                quotaPercentUsed = if (o.has("quotaPercent") && !o.isNull("quotaPercent"))
                    o.optDouble("quotaPercent") else null,
                usageLabel = o.optString("usageLabel").takeIf { it.isNotBlank() },
                topupLabel = o.optString("topupLabel").takeIf { it.isNotBlank() },
                quotaAt = o.optLong("quotaAt", 0L)
            )
        }
    }

    private fun saveAccounts(accounts: List<Account>) {
        val array = JSONArray()
        accounts.forEach { a ->
            array.put(JSONObject().apply {
                put("id", a.id); put("name", a.name)
                put("profile", a.profileName); put("color", a.colorIndex)
                put("photo", a.photoPath ?: ""); put("lastOpened", a.lastOpened)
                put("detected", a.detectedName ?: "")
                a.quotaPercentUsed?.let { put("quotaPercent", it) }
                put("usageLabel", a.usageLabel ?: "")
                put("topupLabel", a.topupLabel ?: "")
                put("quotaAt", a.quotaAt)
            })
        }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putString(KEY_ACCOUNTS, array.toString()).apply()
    }

    private fun hasCookie(account: Account): Boolean {
        if (!multiProfileSupported) return false
        val cookie = ProfileStore.getInstance()
            .getOrCreateProfile(account.profileName)
            .cookieManager.getCookie(MUSE_URL)
        return !cookie.isNullOrBlank()
    }

    // ---------- WebView ----------

    private fun obtainWebView(account: Account, onProgress: (Int) -> Unit): WebView {
        webViews[account.id]?.let { existing ->
            touchWarm(account.id)
            (existing.parent as? ViewGroup)?.removeView(existing)
            existing.layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            return existing
        }
        val webView = WebView(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(android.graphics.Color.WHITE)
        }
        val profile = ProfileStore.getInstance()
            .getOrCreateProfile(account.profileName)
        // Profil dipasang sebelum halaman dimuat: cookie terpisah.
        WebViewCompat.setProfile(webView, account.profileName)
        profile.cookieManager.setAcceptCookie(true)
        profile.cookieManager.setAcceptThirdPartyCookies(webView, true)

        if (WebViewFeature.isFeatureSupported(
                WebViewFeature.DOCUMENT_START_SCRIPT
            )
        ) {
            WebViewCompat.addDocumentStartJavaScript(
                webView, QuotaReader.documentStartScript,
                setOf(QuotaReader.ORIGIN)
            )
        }
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            // User-agent bawaan WebView, tidak disamarkan.
        }
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView, request: WebResourceRequest
            ): Boolean {
                val url = request.url
                val host = url.host?.lowercase().orEmpty()
                if (host == "accounts.google.com") {
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                    return true
                }
                if (url.scheme != "https" && url.scheme != "http") {
                    try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                    } catch (_: Exception) {
                    }
                    return true
                }
                return false
            }

            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
                // Sekali baca ringkasan kuota yang halaman sendiri muat.
                view.postDelayed({ readQuota(account) }, 2000)
            }

            override fun onRenderProcessGone(
                view: WebView, detail: RenderProcessGoneDetail?
            ): Boolean {
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
                webViews.remove(account.id)
                warmOrder.remove(account.id)
                statusMessage =
                    "Renderer ${account.name} berhenti, sesi tetap tersimpan. " +
                        "Buka lagi akunnya."
                return true
            }
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                onProgress(newProgress)
            }

            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                return try {
                    fileChooserLauncher.launch(params.createIntent())
                    true
                } catch (_: Exception) {
                    filePathCallback = null
                    false
                }
            }
        }
        webView.setDownloadListener { url, userAgent, disposition, mime, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mime)
                    profile.cookieManager.getCookie(url)?.let {
                        if (it.isNotBlank()) addRequestHeader("Cookie", it)
                    }
                    addRequestHeader("User-Agent", userAgent)
                    setTitle(URLUtil.guessFileName(url, disposition, mime))
                    setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        URLUtil.guessFileName(url, disposition, mime)
                    )
                }
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager)
                    .enqueue(request)
                Toast.makeText(this, "Unduhan dimulai", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Unduhan gagal: ${e.message}",
                    Toast.LENGTH_LONG).show()
            }
        }
        webViews[account.id] = webView
        touchWarm(account.id)
        webView.loadUrl(MUSE_URL)
        return webView
    }

    /** Maksimal tiga WebView hangat; sisanya ditidurkan, sesi tetap ada. */
    private fun touchWarm(id: String) {
        warmOrder.remove(id)
        warmOrder.add(id)
        while (warmOrder.size > MAX_WARM) {
            val victim = warmOrder.first()
            if (victim == id) break
            warmOrder.remove(victim)
            webViews.remove(victim)?.let { old ->
                (old.parent as? ViewGroup)?.removeView(old)
                old.stopLoading()
                old.destroy()
            }
        }
    }

    private fun readQuota(account: Account, notify: Boolean = false) {
        val webView = webViews[account.id] ?: run {
            if (notify) Toast.makeText(
                this, "Buka akunnya dulu, lalu Baca Ulang",
                Toast.LENGTH_SHORT
            ).show()
            return
        }
        webView.evaluateJavascript(QuotaReader.readScript) { raw ->
            try {
                if (raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
                val json = JSONObject(org.json.JSONTokener(raw).nextValue() as String)
                val title = json.optString("title").trim()
                val detected = title
                    .substringBefore(" - Muse").substringBefore(" | Muse")
                    .trim()
                if (detected.length in 2..40 &&
                    !detected.equals("Muse", ignoreCase = true) &&
                    !detected.contains("login", ignoreCase = true)
                ) {
                    account.detectedName = detected
                }
                val quota = json.optJSONObject("quota")
                if (quota != null) {
                    if (!quota.isNull("percentUsed")) {
                        account.quotaPercentUsed = quota.optDouble("percentUsed")
                    }
                    account.usageLabel = quota.optString("usageLabel")
                        .takeIf { it.isNotBlank() } ?: account.usageLabel
                    account.topupLabel = quota.optString("topupLabel")
                        .takeIf { it.isNotBlank() } ?: account.topupLabel
                    account.quotaAt = System.currentTimeMillis()
                    if (notify) Toast.makeText(
                        this, "Kuota ${account.name} terbaca",
                        Toast.LENGTH_SHORT
                    ).show()
                } else if (notify) {
                    Toast.makeText(
                        this,
                        "Kuota belum terbaca dari halaman ini",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                saveAccounts(currentAccounts)
            } catch (_: Exception) {
                if (notify) Toast.makeText(
                    this, "Kuota belum terbaca", Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun deleteAccount(account: Account) {
        webViews.remove(account.id)?.let { webView ->
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
        warmOrder.remove(account.id)
        ProfileStore.getInstance().deleteProfile(account.profileName)
        account.photoPath?.let { File(it).delete() }
    }

    // ---------- tampilan ----------

    @Composable
    private fun AppRoot() {
        if (!multiProfileSupported) {
            Box(
                Modifier.fillMaxSize().background(Canvas).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "WebView HP ini tidak mendukung profil terpisah per akun, " +
                        "jadi mrobis Team berhenti agar sesi tidak tercampur. " +
                        "Perbarui Android System WebView / Chrome lalu coba lagi.",
                    color = Ink, fontSize = 16.sp
                )
            }
            return
        }

        val accounts = remember {
            mutableStateListOf<Account>().apply { addAll(loadAccounts()) }
        }
        currentAccounts = accounts
        var openAccountId by remember { mutableStateOf<String?>(null) }
        var refreshTick by remember { mutableIntStateOf(0) }
        val openAccount = accounts.firstOrNull { it.id == openAccountId }

        if (openAccount == null) {
            HomeScreen(
                accounts = accounts,
                refreshTick = refreshTick,
                status = statusMessage,
                onOpen = { account ->
                    account.lastOpened = System.currentTimeMillis()
                    saveAccounts(accounts)
                    openAccountId = account.id
                },
                onAccountsChanged = {
                    saveAccounts(accounts)
                    refreshTick++
                },
                onDelete = { account ->
                    deleteAccount(account)
                    accounts.remove(account)
                    saveAccounts(accounts)
                    refreshTick++
                },
                onCheckUpdate = {
                    Updater.check(this, manual = true) { statusMessage = it }
                }
            )
        } else {
            WorkspaceScreen(
                account = openAccount,
                accounts = accounts,
                onBackHome = {
                    CookieManager.getInstance().flush()
                    openAccountId = null
                    refreshTick++
                },
                onSwitch = { account ->
                    account.lastOpened = System.currentTimeMillis()
                    saveAccounts(accounts)
                    openAccountId = account.id
                }
            )
        }
    }

    @Composable
    private fun HomeScreen(
        accounts: MutableList<Account>,
        refreshTick: Int,
        status: String,
        onOpen: (Account) -> Unit,
        onAccountsChanged: () -> Unit,
        onDelete: (Account) -> Unit,
        onCheckUpdate: () -> Unit
    ) {
        var renaming by remember { mutableStateOf<Account?>(null) }
        var deleting by remember { mutableStateOf<Account?>(null) }
        var adding by remember { mutableStateOf(false) }
        var photoTarget by remember { mutableStateOf<Account?>(null) }
        val context = LocalContext.current

        val photoPicker = rememberLauncherForActivityResult(
            ActivityResultContracts.GetContent()
        ) { uri ->
            val target = photoTarget
            photoTarget = null
            if (uri != null && target != null) {
                try {
                    val dir = File(context.filesDir, "avatars").apply { mkdirs() }
                    val file = File(dir, "${target.id}.img")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { input.copyTo(it) }
                    }
                    target.photoPath = file.absolutePath
                    onAccountsChanged()
                } catch (e: Exception) {
                    Toast.makeText(context, "Foto gagal disimpan: ${e.message}",
                        Toast.LENGTH_LONG).show()
                }
            }
        }

        BoxWithConstraints(
            Modifier.fillMaxSize().background(Canvas).statusBarsPadding()
        ) {
            val wide = maxWidth > 760.dp
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    Row(
                        Modifier.fillMaxWidth().padding(
                            start = 18.dp, end = 14.dp, top = 14.dp, bottom = 4.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "Pusat Akun", color = Ink, fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                "mrobis Team v" +
                                    Updater.currentVersion(this@MainActivity)
                                        .substringBefore("-"),
                                color = Muted, fontSize = 12.sp
                            )
                        }
                        Text(
                            "${accounts.size} akun (maks $MAX_ACCOUNTS)",
                            color = Muted, fontSize = 12.sp
                        )
                        Spacer(Modifier.width(10.dp))
                        NeoButton("Perbarui") { onCheckUpdate() }
                        Spacer(Modifier.width(8.dp))
                        NeoButton("Tambah", filled = true) {
                            if (accounts.size >= MAX_ACCOUNTS) {
                                Toast.makeText(
                                    context,
                                    "Sudah mencapai batas $MAX_ACCOUNTS akun",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else adding = true
                        }
                    }
                    if (status.isNotBlank()) {
                        Text(
                            status, color = Muted, fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                    }
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(if (wide) 3 else 2),
                        modifier = Modifier.fillMaxSize().padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(accounts, key = { it.id }) { account ->
                            key(refreshTick) {
                                AccountCard(
                                    account = account,
                                    connected = hasCookie(account),
                                    onOpen = { onOpen(account) },
                                    onRename = { renaming = account },
                                    onDelete = { deleting = account },
                                    onPickPhoto = {
                                        photoTarget = account
                                        photoPicker.launch("image/*")
                                    },
                                    onReadQuota = {
                                        if (webViews.containsKey(account.id)) {
                                            readQuota(account, notify = true)
                                        } else onOpen(account)
                                    },
                                    onRemovePhoto = {
                                        account.photoPath?.let { File(it).delete() }
                                        account.photoPath = null
                                        onAccountsChanged()
                                    }
                                )
                            }
                        }
                    }
                }
                if (wide && accounts.isNotEmpty()) {
                    Column(
                        Modifier.width(300.dp).fillMaxHeight().padding(
                            top = 14.dp, end = 14.dp, bottom = 14.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DetailCard(
                            account = accounts.maxByOrNull { it.lastOpened }
                                ?: accounts.first(),
                            connected = hasCookie(
                                accounts.maxByOrNull { it.lastOpened }
                                    ?: accounts.first()
                            ),
                            onOpen = {
                                onOpen(
                                    accounts.maxByOrNull { it.lastOpened }
                                        ?: accounts.first()
                                )
                            }
                        )
                        CalendarCard()
                    }
                }
            }
        }

        renaming?.let { account ->
            NameDialog(
                title = "Ubah Nama",
                initial = account.name,
                onDismiss = { renaming = null },
                onConfirm = { name ->
                    account.name = name
                    renaming = null
                    onAccountsChanged()
                }
            )
        }
        if (adding) {
            NameDialog(
                title = "Tambah Akun",
                initial = "Akun ${accounts.size + 1}",
                onDismiss = { adding = false },
                onConfirm = { name ->
                    val n = System.currentTimeMillis()
                    accounts.add(
                        Account(
                            id = "akun-$n", name = name,
                            profileName = "akun-$n",
                            colorIndex = accounts.size
                        )
                    )
                    adding = false
                    onAccountsChanged()
                }
            )
        }
        deleting?.let { account ->
            ComposeAlertDialog(
                onDismissRequest = { deleting = null },
                title = { Text("Hapus ${account.name}?") },
                text = {
                    Text(
                        "Sesi login dan data penjelajahan akun ini di HP " +
                            "dihapus. Akun lain tidak terpengaruh."
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        deleting = null
                        onDelete(account)
                    }) { Text("Hapus", color = Danger) }
                },
                dismissButton = {
                    TextButton(onClick = { deleting = null }) { Text("Batal") }
                }
            )
        }
    }

    @Composable
    private fun AccountCard(
        account: Account,
        connected: Boolean,
        onOpen: () -> Unit,
        onRename: () -> Unit,
        onDelete: () -> Unit,
        onPickPhoto: () -> Unit,
        onReadQuota: () -> Unit,
        onRemovePhoto: () -> Unit
    ) {
        val color = CardColors[account.colorIndex % CardColors.size]
        Surface(
            modifier = Modifier
                .shadow(4.dp, RoundedCornerShape(18.dp))
                .border(2.dp, Ink, RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp),
            color = color
        ) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(account, 40.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            account.name, color = Ink, fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            account.detectedName ?: "Akun Muse",
                            color = Ink.copy(alpha = 0.65f), fontSize = 11.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        Modifier.size(26.dp)
                            .background(Color.White, RoundedCornerShape(8.dp))
                            .border(1.5.dp, Ink, RoundedCornerShape(8.dp))
                            .clickable { onDelete() },
                        contentAlignment = Alignment.Center
                    ) { Text("×", color = Ink, fontWeight = FontWeight.Bold) }
                }
                Spacer(Modifier.height(8.dp))
                StatusPill(connected)
                Spacer(Modifier.height(8.dp))
                QuotaBox(account)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallNeoButton("Ganti Foto") { onPickPhoto() }
                    if (account.photoPath != null) {
                        SmallNeoButton("Hapus Foto") { onRemovePhoto() }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallNeoButton("Ubah Nama") { onRename() }
                    SmallNeoButton("Baca Ulang") { onReadQuota() }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    if (account.lastOpened > 0)
                        "Terakhir dibuka: ${relativeTime(account.lastOpened)}"
                    else "Belum pernah dibuka",
                    color = Ink.copy(alpha = 0.7f), fontSize = 11.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    NeoButton("Buka", filled = true) { onOpen() }
                }
            }
        }
    }

    @Composable
    private fun DetailCard(account: Account, connected: Boolean, onOpen: () -> Unit) {
        Surface(
            modifier = Modifier
                .shadow(4.dp, RoundedCornerShape(18.dp))
                .border(2.dp, Ink, RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp),
            color = Color.White
        ) {
            Column(
                Modifier.padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Avatar(account, 76.dp)
                Spacer(Modifier.height(8.dp))
                Text(account.name, color = Ink, fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold)
                Text("Akun Muse", color = Muted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                StatusPill(connected)
                Spacer(Modifier.height(12.dp))
                QuotaBox(account)
                Spacer(Modifier.height(12.dp))
                NeoButton("Buka Tab", filled = true) { onOpen() }
            }
        }
    }

    @Composable
    private fun CalendarCard() {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        val today = cal.get(Calendar.DAY_OF_MONTH)
        val monthNames = listOf(
            "Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli",
            "Agustus", "September", "Oktober", "November", "Desember"
        )
        val first = Calendar.getInstance().apply {
            set(year, month, 1)
        }
        val startOffset = first.get(Calendar.DAY_OF_WEEK) - 1
        val days = first.getActualMaximum(Calendar.DAY_OF_MONTH)
        Surface(
            modifier = Modifier
                .shadow(4.dp, RoundedCornerShape(18.dp))
                .border(2.dp, Ink, RoundedCornerShape(18.dp)),
            shape = RoundedCornerShape(18.dp),
            color = Color.White
        ) {
            Column(Modifier.padding(14.dp)) {
                Text(
                    "${monthNames[month]} $year", color = Ink,
                    fontWeight = FontWeight.ExtraBold, fontSize = 15.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth()) {
                    listOf("MIN", "SEN", "SEL", "RAB", "KAM", "JUM", "SAB")
                        .forEach {
                            Text(
                                it, color = Muted, fontSize = 10.sp,
                                modifier = Modifier.weight(1f)
                            )
                        }
                }
                val cells = (0 until startOffset).map { 0 } + (1..days).toList()
                cells.chunked(7).forEach { week ->
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        week.forEach { day ->
                            Box(
                                Modifier.weight(1f).height(26.dp)
                                    .then(
                                        if (day == today) Modifier.background(
                                            Color(0xFFF6C90E), CircleShape
                                        ).border(1.5.dp, Ink, CircleShape)
                                        else Modifier
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (day > 0) Text(
                                    "$day", color = Ink, fontSize = 12.sp,
                                    fontWeight = if (day == today)
                                        FontWeight.ExtraBold else FontWeight.Normal
                                )
                            }
                        }
                        repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }

    @Composable
    private fun QuotaBox(account: Account) {
        // Angka hanya dari pembaca kuota pasif; belum terbaca = jujur
        // ditampilkan belum terbaca, tidak dikarang.
        Surface(
            modifier = Modifier.fillMaxWidth()
                .border(1.5.dp, Ink, RoundedCornerShape(10.dp)),
            shape = RoundedCornerShape(10.dp),
            color = Color.White
        ) {
            Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                val remaining = account.quotaPercentUsed?.let {
                    (100.0 - it).coerceIn(0.0, 100.0)
                }
                QuotaRow(
                    "Free Plan",
                    account.usageLabel ?: remaining?.let {
                        "sisa ${it.roundToInt()}%"
                    } ?: "sisa —%",
                    remaining?.toFloat()?.div(100f)
                )
                Spacer(Modifier.height(4.dp))
                QuotaRow(
                    "Additional",
                    account.topupLabel ?: "sisa — token", null
                )
                Text(
                    if (account.quotaAt > 0)
                        "Terakhir dibaca: ${relativeTime(account.quotaAt)}"
                    else "Kuota belum terbaca",
                    color = Muted, fontSize = 10.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }

    @Composable
    private fun QuotaRow(label: String, value: String, fraction: Float?) {
        Column {
            Row(Modifier.fillMaxWidth()) {
                Text(label, color = Ink, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text(value, color = Ink, fontSize = 12.sp)
            }
            Box(
                Modifier.fillMaxWidth().height(5.dp)
                    .background(Color(0xFFE4E0D2), RoundedCornerShape(3.dp))
            ) {
                if (fraction != null) {
                    Box(
                        Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .background(Ink, RoundedCornerShape(3.dp))
                    )
                }
            }
        }
    }

    @Composable
    private fun StatusPill(connected: Boolean) {
        Box(
            Modifier
                .background(Color.White, RoundedCornerShape(50))
                .border(1.5.dp, Ink, RoundedCornerShape(50))
                .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
            Text(
                if (connected) "Terhubung" else "Belum login",
                color = Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold
            )
        }
    }

    @Composable
    private fun Avatar(account: Account, size: androidx.compose.ui.unit.Dp) {
        val bitmap = remember(account.photoPath) {
            account.photoPath?.let { path ->
                try {
                    BitmapFactory.decodeFile(path)
                } catch (_: Exception) {
                    null
                }
            }
        }
        Box(
            Modifier.size(size).clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .border(1.5.dp, Ink, RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = account.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    account.name.trim().take(1).uppercase().ifBlank { "?" },
                    color = Ink, fontWeight = FontWeight.ExtraBold,
                    fontSize = (size.value * 0.45f).sp
                )
            }
        }
    }

    @Composable
    private fun NeoButton(
        label: String, filled: Boolean = false, onClick: () -> Unit
    ) {
        Button(
            onClick = onClick,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.5.dp, Ink),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (filled) Ink else Color.White,
                contentColor = if (filled) Color.White else Ink
            ),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                horizontal = 14.dp, vertical = 6.dp
            )
        ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
    }

    @Composable
    private fun SmallNeoButton(label: String, onClick: () -> Unit) {
        Box(
            Modifier
                .background(Color.White.copy(alpha = 0.85f), RoundedCornerShape(8.dp))
                .border(1.5.dp, Ink, RoundedCornerShape(8.dp))
                .clickable { onClick() }
                .padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(label, color = Ink, fontSize = 11.sp,
                fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }

    @Composable
    private fun NameDialog(
        title: String, initial: String,
        onDismiss: () -> Unit, onConfirm: (String) -> Unit
    ) {
        var text by remember { mutableStateOf(initial) }
        ComposeAlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = {
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    singleLine = true, label = { Text("Nama akun") }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Batal") }
            }
        )
    }

    @Composable
    private fun WorkspaceScreen(
        account: Account,
        accounts: List<Account>,
        onBackHome: () -> Unit,
        onSwitch: (Account) -> Unit
    ) {
        var progress by remember(account.id) { mutableIntStateOf(0) }
        var menuOpen by remember { mutableStateOf(false) }
        var offsetX by remember { mutableFloatStateOf(0f) }
        var offsetY by remember { mutableFloatStateOf(0f) }

        BackHandler {
            val webView = webViews[account.id]
            if (webView != null && webView.canGoBack()) webView.goBack()
            else onBackHome()
        }

        Box(
            Modifier.fillMaxSize().background(Color(0xFF101210))
                .statusBarsPadding()
        ) {
            key(account.id) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { obtainWebView(account) { progress = it } },
                    update = { webView ->
                        webView.layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        webView.resumeTimers()
                        webView.onResume()
                        webView.requestLayout()
                    },
                    onRelease = { webView ->
                        webView.onPause()
                        (webView.parent as? ViewGroup)?.removeView(webView)
                    }
                )
            }
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(3.dp)
                        .align(Alignment.TopCenter),
                    color = Color(0xFF7BF1A8),
                    trackColor = Color.Transparent
                )
            }

            // Pil akun melayang yang bisa diseret: WebView tetap penuh.
            Box(
                Modifier.align(Alignment.TopEnd)
                    .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
                    .padding(10.dp)
            ) {
                Row(
                    Modifier
                        .shadow(6.dp, RoundedCornerShape(50))
                        .background(Ink, RoundedCornerShape(50))
                        .border(1.5.dp, Color.White.copy(alpha = 0.35f),
                            RoundedCornerShape(50))
                        .pointerInput(account.id) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                offsetX += drag.x
                                offsetY += drag.y
                            }
                        }
                        .clickable { menuOpen = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(26.dp)
                            .background(
                                CardColors[account.colorIndex % CardColors.size],
                                CircleShape
                            )
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            account.name.trim().take(1).uppercase(),
                            color = Ink, fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(Modifier.width(7.dp))
                    Text(
                        account.name, color = Color.White, fontSize = 13.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("▾", color = Color.White, fontSize = 13.sp)
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Pusat Akun") },
                        onClick = { menuOpen = false; onBackHome() }
                    )
                    accounts.forEach { other ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    (if (other.id == account.id) "● " else "○ ") +
                                        other.name
                                )
                            },
                            onClick = {
                                menuOpen = false
                                if (other.id != account.id) onSwitch(other)
                            }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Muat ulang") },
                        onClick = {
                            menuOpen = false
                            webViews[account.id]?.reload()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Perbarui aplikasi") },
                        onClick = {
                            menuOpen = false
                            Updater.check(this@MainActivity, manual = true) {
                                statusMessage = it
                            }
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Info mesin") },
                        onClick = { menuOpen = false; showEngineInfo() }
                    )
                }
            }
        }

        DisposableEffect(account.id) {
            onDispose { CookieManager.getInstance().flush() }
        }
    }

    private fun showEngineInfo() {
        val webViewPackage = WebViewCompat.getCurrentWebViewPackage(this)
        val profiles = ProfileStore.getInstance().allProfileNames
            .sorted().joinToString(", ")
        AlertDialog.Builder(this)
            .setTitle("Info mesin")
            .setMessage(
                "mrobis Team ${Updater.currentVersion(this)}\n" +
                    "Paket: id.mrobis.studio\n" +
                    "Multi-profile WebView: didukung\n" +
                    "Paket WebView: ${webViewPackage?.packageName ?: "?"} " +
                    "${webViewPackage?.versionName ?: ""}\n" +
                    "Profil tersimpan: $profiles\n" +
                    "Cookie tiap akun terpisah, tidak diekspor, " +
                    "tidak dicadangkan."
            )
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun relativeTime(time: Long): String {
        val minutes = (System.currentTimeMillis() - time) / 60000
        return when {
            minutes < 1 -> "baru saja"
            minutes < 60 -> "$minutes mnt lalu"
            minutes < 1440 -> "${minutes / 60} jam lalu"
            else -> "${minutes / 1440} hari lalu"
        }
    }

    companion object {
        private const val MUSE_URL = "https://muse.ai/"
        private const val PREFS = "mrobis_team"
        private const val KEY_ACCOUNTS = "accounts"
        private const val MAX_ACCOUNTS = 10
        private const val MAX_WARM = 3

        private val Canvas = Color(0xFFFAF3DC)
        private val Ink = Color(0xFF1B1B1F)
        private val Muted = Color(0xFF6B675A)
        private val Danger = Color(0xFFB3261E)
        private val CardColors = listOf(
            Color(0xFFF6C90E), // kuning
            Color(0xFFF49AC1), // pink
            Color(0xFF9BE15D), // hijau
            Color(0xFF8EC9E8), // biru
            Color(0xFFB9A7E6), // ungu
            Color(0xFFF5A65B), // oranye
            Color(0xFF7FD1C0), // teal muda
            Color(0xFFF28B82), // merah muda
            Color(0xFFA8D8A8), // hijau muda
            Color(0xFFF9E08A)  // kuning muda
        )
    }
}
