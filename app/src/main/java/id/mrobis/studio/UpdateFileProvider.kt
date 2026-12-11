package id.mrobis.studio

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Penyedia berkas khusus APK pembaruan yang sudah terverifikasi.
 * Hanya melayani berkas di filesDir/updates, tidak diekspor, dan
 * aksesnya diberikan sesaat ke pemasang Android lewat izin URI.
 */
class UpdateFileProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val name = uri.lastPathSegment
            ?: throw FileNotFoundException("Nama berkas kosong")
        if (name.contains("/") || name.contains("..")) {
            throw FileNotFoundException("Nama berkas tidak sah")
        }
        val dir = File(context!!.filesDir, "updates")
        val file = File(dir, name)
        if (!file.canonicalPath.startsWith(dir.canonicalPath) || !file.isFile) {
            throw FileNotFoundException("Berkas pembaruan tidak ditemukan")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String =
        "application/vnd.android.package-archive"

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
    override fun update(
        uri: Uri, values: ContentValues?, selection: String?,
        args: Array<out String>?
    ): Int = 0

    companion object {
        const val AUTHORITY = "id.mrobis.studio.updatefiles"

        fun getUriForFile(context: Context, file: File): Uri =
            Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(file.name)
                .build()
    }
}
