package id.mrobis.studio

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Pembaruan dalam aplikasi dari rilis GitHub resmi mrobis Team.
 *
 * Alur: periksa rilis terbaru -> tampilkan catatan rilis -> unduh APK ->
 * verifikasi digest SHA-256 aset GitHub -> verifikasi nama paket dan
 * sertifikat tanda tangan sama dengan aplikasi terpasang -> buka
 * pemasang Android. Android tetap meminta persetujuan pengguna;
 * aplikasi biasa tidak bisa memasang pembaruan diam-diam.
 */
object Updater {

    private const val RELEASES_API =
        "https://api.github.com/repos/mrobish/mrobis-team/releases/latest"

    private data class Release(
        val tag: String,
        val version: String,
        val notes: String,
        val apkUrl: String,
        val apkName: String,
        val sha256: String?
    )

    fun currentVersion(activity: Activity): String =
        activity.packageManager.getPackageInfo(activity.packageName, 0)
            .versionName ?: "0"

    /** [manual] true bila Bos menekan tombol Perbarui sendiri. */
    fun check(activity: Activity, manual: Boolean, onStatus: (String) -> Unit) {
        Thread {
            try {
                val release = fetchLatest()
                val current = currentVersion(activity)
                activity.runOnUiThread {
                    if (isNewer(release.version, current)) {
                        showUpdateDialog(activity, release, onStatus)
                    } else if (manual) {
                        AlertDialog.Builder(activity)
                            .setTitle("Sudah versi terbaru")
                            .setMessage(
                                "mrobis Team $current adalah versi terbaru " +
                                    "di rilis GitHub."
                            )
                            .setPositiveButton("Tutup", null)
                            .show()
                    }
                }
            } catch (e: Exception) {
                if (manual) {
                    activity.runOnUiThread {
                        Toast.makeText(
                            activity,
                            "Periksa pembaruan gagal: ${e.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }.start()
    }

    private fun fetchLatest(): Release {
        val connection = URL(RELEASES_API).openConnection() as HttpURLConnection
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "mrobis-Team-Android")
        connection.connectTimeout = 15000
        connection.readTimeout = 15000
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val tag = json.getString("tag_name")
        val assets = json.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            val name = asset.getString("name")
            if (name.endsWith(".apk", ignoreCase = true)) {
                val digest = asset.optString("digest")
                    .removePrefix("sha256:").takeIf { it.isNotBlank() }
                return Release(
                    tag = tag,
                    version = tag.removePrefix("v"),
                    notes = json.optString("body"),
                    apkUrl = asset.getString("browser_download_url"),
                    apkName = name,
                    sha256 = digest
                )
            }
        }
        throw IllegalStateException("Rilis $tag tidak membawa berkas APK")
    }

    private fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore("-").split(".")
            .map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    private fun showUpdateDialog(
        activity: Activity,
        release: Release,
        onStatus: (String) -> Unit
    ) {
        val notes = release.notes.trim().take(600)
        AlertDialog.Builder(activity)
            .setTitle("Pembaruan tersedia: ${release.tag}")
            .setMessage(
                (if (notes.isBlank()) "Versi baru mrobis Team siap diunduh."
                else notes) +
                    "\n\nAPK diunduh dari rilis GitHub resmi, digest dan " +
                    "tanda tangannya diverifikasi, lalu pemasang Android " +
                    "dibuka untuk persetujuan Bos."
            )
            .setNegativeButton("Nanti", null)
            .setPositiveButton("Unduh & pasang") { _, _ ->
                downloadAndInstall(activity, release, onStatus)
            }
            .show()
    }

    private fun downloadAndInstall(
        activity: Activity,
        release: Release,
        onStatus: (String) -> Unit
    ) {
        Thread {
            try {
                val dir = File(activity.filesDir, "updates").apply { mkdirs() }
                val target = File(dir, release.apkName)
                download(release.apkUrl, target) { percent ->
                    activity.runOnUiThread {
                        onStatus("Mengunduh pembaruan ${release.tag}: $percent%")
                    }
                }

                if (release.sha256 != null) {
                    val actual = sha256Hex(target)
                    if (!actual.equals(release.sha256, ignoreCase = true)) {
                        target.delete()
                        throw IllegalStateException(
                            "Digest APK tidak cocok dengan rilis GitHub, " +
                                "unduhan dibuang."
                        )
                    }
                }
                verifyPackageAndSignature(activity, target)

                activity.runOnUiThread {
                    onStatus("Pembaruan ${release.tag} terverifikasi, membuka pemasang")
                    install(activity, target)
                }
            } catch (e: Exception) {
                activity.runOnUiThread {
                    onStatus("Pembaruan gagal: ${e.message}")
                    Toast.makeText(
                        activity, "Pembaruan gagal: ${e.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }.start()
    }

    private fun download(url: String, target: File, onPercent: (Int) -> Unit) {
        var current = url
        repeat(5) {
            val connection = URL(current).openConnection() as HttpURLConnection
            connection.setRequestProperty("User-Agent", "mrobis-Team-Android")
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            val code = connection.responseCode
            if (code in 300..399) {
                current = connection.getHeaderField("Location")
                    ?: throw IllegalStateException("Pengalihan unduhan tanpa tujuan")
                return@repeat
            }
            if (code != 200) throw IllegalStateException("Unduhan menjawab HTTP $code")
            val total = connection.contentLengthLong
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (total > 0) {
                            val percent = (done * 100 / total).toInt()
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onPercent(percent)
                            }
                        }
                    }
                }
            }
            return
        }
        throw IllegalStateException("Terlalu banyak pengalihan unduhan")
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun signingCertDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners ?: emptyArray()
        } else {
            @Suppress("DEPRECATION")
            info.signatures ?: emptyArray()
        }
        return signatures.map { signature ->
            MessageDigest.getInstance("SHA-256").digest(signature.toByteArray())
                .joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    private fun verifyPackageAndSignature(activity: Activity, apk: File) {
        val pm = activity.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val archive = pm.getPackageArchiveInfo(apk.absolutePath, flags)
            ?: throw IllegalStateException("Berkas APK tidak terbaca")
        if (archive.packageName != activity.packageName) {
            throw IllegalStateException(
                "Paket APK ${archive.packageName} bukan ${activity.packageName}"
            )
        }
        val installed = pm.getPackageInfo(activity.packageName, flags)
        if (signingCertDigests(archive) != signingCertDigests(installed)) {
            throw IllegalStateException(
                "Tanda tangan APK tidak sama dengan aplikasi terpasang"
            )
        }
    }

    private fun install(activity: Activity, apk: File) {
        if (!activity.packageManager.canRequestPackageInstalls()) {
            AlertDialog.Builder(activity)
                .setTitle("Izin memasang aplikasi")
                .setMessage(
                    "Android perlu izin satu kali agar mrobis Team boleh " +
                        "memasang pembaruannya sendiri. Aktifkan izinnya, " +
                        "lalu tekan Perbarui lagi."
                )
                .setNegativeButton("Nanti", null)
                .setPositiveButton("Buka pengaturan") { _, _ ->
                    activity.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${activity.packageName}")
                        )
                    )
                }
                .show()
            return
        }
        val uri = UpdateFileProvider.getUriForFile(activity, apk)
        activity.startActivity(Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }
}
