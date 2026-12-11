package id.mrobis.studio

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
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
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature

/**
 * Prototipe Tahap 0 mrobis Studio Android: pembuktian mesin saja.
 *
 * Yang dibuktikan di HP Bos:
 * - enam slot akun, tiap slot satu profil WebView terpisah (AndroidX WebKit
 *   multi-profile), cookie dan penyimpanan lokal tidak tercampur;
 * - sesi bertahan sesudah aplikasi ditutup dan HP direstart;
 * - pindah akun tanpa login ulang;
 * - hapus profil satu akun tidak memengaruhi akun lain;
 * - unggah berkas/foto dan unduh berkas jalan;
 * - tidak ada sesi yang masuk cadangan (allowBackup=false + aturan
 *   ekstraksi data mengecualikan semua domain).
 *
 * Tampilan final (Jetpack Compose, sidebar mini, Pusat Kendali) dibangun
 * pada tahap berikutnya, sesudah gerbang mesin ini lulus di HP Bos.
 */
class MainActivity : Activity() {

    private lateinit var container: FrameLayout
    private lateinit var statusView: TextView
    private val chips = mutableListOf<Button>()
    private val webViews = mutableMapOf<Int, WebView>()
    private var activeSlot: Int = 0
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    private val multiProfileSupported: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(COLOR_BG)
            // Target SDK 35 menggambar sampai tepi layar; beri ruang
            // untuk bilah status dan navigasi sistem.
            setOnApplyWindowInsetsListener { view, insets ->
                view.setPadding(0, insets.systemWindowInsetTop, 0,
                    insets.systemWindowInsetBottom)
                insets
            }
        }

        // Bilah akun ramping di kiri, mengikuti sidebar mini desktop.
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setBackgroundColor(COLOR_RAIL)
            setPadding(dp(10), dp(12), dp(10), dp(12))
        }
        rail.addView(TextView(this).apply {
            text = "M"
            textSize = 22f
            setTextColor(COLOR_CREAM)
            gravity = Gravity.CENTER
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }, LinearLayout.LayoutParams(dp(48), dp(40)))
        rail.addView(View(this).apply {
            setBackgroundColor(COLOR_DIVIDER)
        }, LinearLayout.LayoutParams(dp(32), dp(1)).apply {
            topMargin = dp(6); bottomMargin = dp(14)
        })
        for (slot in 0 until SLOT_COUNT) {
            val chip = Button(this).apply {
                text = "${slot + 1}"
                textSize = 17f
                isAllCaps = false
                setTextColor(COLOR_CREAM)
                stateListAnimator = null
                setOnClickListener { switchTo(slot) }
                setOnLongClickListener {
                    confirmDeleteProfile(slot); true
                }
                contentDescription = "Akun ${slot + 1}"
            }
            chips.add(chip)
            rail.addView(chip, LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                bottomMargin = dp(12)
            })
        }
        rail.addView(View(this), LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        rail.addView(TextView(this).apply {
            text = "v" + Updater.currentVersion(this@MainActivity).substringBefore("-")
            textSize = 10f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
        })
        root.addView(rail, LinearLayout.LayoutParams(
            dp(68), ViewGroup.LayoutParams.MATCH_PARENT))

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(COLOR_RAIL)
            setPadding(dp(14), dp(8), dp(6), dp(4))
        }
        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        titleBlock.addView(TextView(this).apply {
            text = "mrobis Team"
            textSize = 17f
            setTextColor(COLOR_CREAM)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        })
        statusView = TextView(this).apply {
            setTextColor(COLOR_MUTED)
            textSize = 11f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        titleBlock.addView(statusView)
        topBar.addView(titleBlock, LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setTextColor(COLOR_CREAM)
            setBackgroundColor(Color.TRANSPARENT)
            stateListAnimator = null
            minWidth = 0
            minimumWidth = 0
            setPadding(dp(8), dp(4), dp(8), dp(4))
            setOnClickListener { action() }
        }
        topBar.addView(actionButton("Muat ulang") { webViews[activeSlot]?.reload() })
        topBar.addView(actionButton("Perbarui") {
            Updater.check(this, manual = true) { updateStatus(it) }
        })
        topBar.addView(actionButton("Info") { showEngineInfo() })
        mainColumn.addView(topBar, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT))

        container = FrameLayout(this)
        mainColumn.addView(container, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(mainColumn, LinearLayout.LayoutParams(
            0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        setContentView(root)

        if (!multiProfileSupported) {
            // Berhenti dengan penjelasan, jangan mencampur sesi akun.
            statusView.text =
                "WebView di HP ini TIDAK mendukung profil terpisah per akun. " +
                    "Prototipe berhenti di sini agar sesi akun tidak tercampur."
            AlertDialog.Builder(this)
                .setTitle("Mesin tidak didukung")
                .setMessage(
                    "WebView perangkat ini tidak mendukung multi-profile, " +
                        "jadi sesi enam akun tidak bisa dipisahkan dengan aman. " +
                        "Perbarui Android System WebView / Chrome lalu coba lagi. " +
                        "Bila tetap tidak bisa, jalur cadangan adalah GeckoView."
                )
                .setPositiveButton("Mengerti", null)
                .show()
            return
        }

        val last = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getInt(KEY_LAST_SLOT, 0).coerceIn(0, SLOT_COUNT - 1)
        switchTo(last)
        // Periksa rilis GitHub otomatis; diam bila belum ada yang baru.
        Updater.check(this, manual = false) { updateStatus(it) }
    }

    private fun profileName(slot: Int): String = "akun-${slot + 1}"

    private fun switchTo(slot: Int) {
        if (!multiProfileSupported) return
        activeSlot = slot
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putInt(KEY_LAST_SLOT, slot).apply()

        val webView = webViews.getOrPut(slot) { createWebView(slot) }
        if (webView.parent != container) {
            (webView.parent as? ViewGroup)?.removeView(webView)
            container.addView(
                webView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
        }
        for ((otherSlot, other) in webViews) {
            other.visibility = if (otherSlot == slot) View.VISIBLE else View.GONE
            if (otherSlot == slot) other.onResume() else other.onPause()
        }
        updateChips()
        updateStatus("Akun ${slot + 1} aktif, profil ${profileName(slot)}")
    }

    private fun createWebView(slot: Int): WebView {
        val webView = WebView(this)

        // Profil WAJIB dipasang sebelum WebView dipakai memuat halaman,
        // supaya cookie dan penyimpanan lokalnya benar-benar terpisah.
        val profile = ProfileStore.getInstance().getOrCreateProfile(profileName(slot))
        WebViewCompat.setProfile(webView, profileName(slot))
        profile.cookieManager.setAcceptCookie(true)
        profile.cookieManager.setAcceptThirdPartyCookies(webView, true)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            setSupportMultipleWindows(false)
            javaScriptCanOpenWindowsAutomatically = false
            // User-agent tidak diubah: tidak menyamarkan WebView.
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView,
                request: WebResourceRequest
            ): Boolean {
                val url = request.url
                val host = url.host?.lowercase().orEmpty()
                // Google melarang OAuth di WebView tertanam: buka di luar.
                if (host == "accounts.google.com") {
                    startActivity(Intent(Intent.ACTION_VIEW, url))
                    updateStatus("Login Google dibuka di browser luar (Akun ${slot + 1})")
                    return true
                }
                if (url.scheme != "https" && url.scheme != "http") {
                    return try {
                        startActivity(Intent(Intent.ACTION_VIEW, url))
                        true
                    } catch (e: Exception) {
                        true
                    }
                }
                return false
            }

            override fun onPageFinished(view: WebView, url: String?) {
                CookieManager.getInstance().flush()
                if (slot == activeSlot) {
                    updateStatus("Akun ${slot + 1}: ${url ?: ""}")
                }
            }

            override fun onRenderProcessGone(
                view: WebView,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                // Renderer satu akun mati tidak boleh menutup aplikasi.
                val crashed = detail?.didCrash() == true
                container.removeView(view)
                view.destroy()
                webViews.remove(slot)
                updateStatus(
                    "Renderer Akun ${slot + 1} berhenti (crash=$crashed), " +
                        "profil tetap tersimpan. Ketuk Akun ${slot + 1} untuk membuka lagi."
                )
                return true
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView,
                callback: ValueCallback<Array<Uri>>,
                params: FileChooserParams
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                return try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(params.createIntent(), REQUEST_FILE)
                    true
                } catch (e: Exception) {
                    filePathCallback = null
                    false
                }
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            try {
                val request = DownloadManager.Request(Uri.parse(url)).apply {
                    setMimeType(mimeType)
                    val cookie = profile.cookieManager.getCookie(url)
                    if (!cookie.isNullOrEmpty()) addRequestHeader("Cookie", cookie)
                    addRequestHeader("User-Agent", userAgent)
                    setTitle(URLUtil.guessFileName(url, contentDisposition, mimeType))
                    setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                    )
                    setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS,
                        URLUtil.guessFileName(url, contentDisposition, mimeType)
                    )
                }
                (getSystemService(DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
                Toast.makeText(this, "Unduhan dimulai", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Unduhan gagal: ${e.message}", Toast.LENGTH_LONG).show()
            }
        }

        webView.loadUrl(MUSE_URL)
        return webView
    }

    private fun confirmDeleteProfile(slot: Int) {
        AlertDialog.Builder(this)
            .setTitle("Hapus profil Akun ${slot + 1}?")
            .setMessage(
                "Sesi login dan data penjelajahan Akun ${slot + 1} di HP ini " +
                    "dihapus. Akun lain tidak terpengaruh. " +
                    "Ini bagian dari uji Tahap 0."
            )
            .setNegativeButton("Batal", null)
            .setPositiveButton("Hapus") { _, _ -> deleteProfile(slot) }
            .show()
    }

    private fun deleteProfile(slot: Int) {
        webViews.remove(slot)?.let { webView ->
            container.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
        val deleted = ProfileStore.getInstance().deleteProfile(profileName(slot))
        updateStatus("Profil Akun ${slot + 1} dihapus: $deleted")
        if (slot == activeSlot) {
            // Buat ulang slot yang sama sebagai profil kosong yang bersih.
            switchTo(slot)
        }
    }

    private fun showEngineInfo() {
        val webViewPackage = WebViewCompat.getCurrentWebViewPackage(this)
        val profiles = if (multiProfileSupported) {
            ProfileStore.getInstance().allProfileNames.sorted().joinToString(", ")
        } else {
            "(tidak didukung)"
        }
        AlertDialog.Builder(this)
            .setTitle("Info mesin prototipe")
            .setMessage(
                "Paket: id.mrobis.studio\n" +
                    "Versi: " + Updater.currentVersion(this) + " (Tahap 0)\n" +
                    "Multi-profile WebView: " +
                    (if (multiProfileSupported) "didukung" else "TIDAK didukung") + "\n" +
                    "Paket WebView: ${webViewPackage?.packageName ?: "?"} " +
                    "${webViewPackage?.versionName ?: ""}\n" +
                    "Profil tersimpan: $profiles\n" +
                    "Cadangan: dimatikan, sesi tidak dicadangkan dan " +
                    "tidak ikut transfer perangkat."
            )
            .setPositiveButton("Tutup", null)
            .show()
    }

    private fun updateChips() {
        chips.forEachIndexed { index, chip ->
            val active = index == activeSlot
            chip.background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(ACCOUNT_COLORS[index % ACCOUNT_COLORS.size])
                if (active) setStroke(dp(3), COLOR_CREAM)
            }
            chip.alpha = if (active) 1f else 0.55f
        }
    }

    private fun updateStatus(text: String) {
        statusView.text = text
    }

    @Deprecated("Prototipe memakai jalur hasil aktivitas klasik")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_FILE) {
            val results = WebChromeClient.FileChooserParams.parseResult(resultCode, data)
            filePathCallback?.onReceiveValue(results)
            filePathCallback = null
        }
    }

    @Deprecated("Prototipe: tombol kembali menelusuri riwayat WebView aktif")
    override fun onBackPressed() {
        val webView = webViews[activeSlot]
        if (webView != null && webView.canGoBack()) {
            webView.goBack()
        } else {
            super.onBackPressed()
        }
    }

    override fun onPause() {
        super.onPause()
        CookieManager.getInstance().flush()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        private const val SLOT_COUNT = 6
        private const val MUSE_URL = "https://muse.ai/"
        private const val PREFS = "prototype"
        private const val KEY_LAST_SLOT = "last_slot"
        private const val REQUEST_FILE = 1001
        private val COLOR_BG = Color.rgb(23, 26, 21)
        private val COLOR_RAIL = Color.rgb(32, 38, 29)
        private val COLOR_DIVIDER = Color.rgb(70, 80, 62)
        private val COLOR_CREAM = Color.rgb(242, 239, 230)
        private val COLOR_MUTED = Color.rgb(168, 175, 158)
        private val ACCOUNT_COLORS = intArrayOf(
            Color.rgb(92, 110, 70),   // zaitun
            Color.rgb(79, 160, 143),  // teal
            Color.rgb(217, 164, 65),  // kuning tanah
            Color.rgb(201, 111, 74),  // terakota
            Color.rgb(110, 130, 160), // biru redup
            Color.rgb(150, 110, 150)  // ungu redup
        )
    }
}
