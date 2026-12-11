# mrobis Team untuk Android

Aplikasi Android untuk mengelola banyak akun Muse dari HP dan tablet,
oleh mrobis Studio. Tiap akun punya profil WebView sendiri agar sesi
login tidak tercampur. Status saat ini: prototipe Tahap 0 (pembuktian
mesin), belum rilis umum. Konsep lengkap ada di `docs/KONSEP-APK.md`.

## Pasang dan perbarui

- APK resmi hanya diterbitkan lewat GitHub Releases repo ini.
  Tidak memakai Google Play.
- Sesudah terpasang, pembaruan datang dari dalam aplikasi: aplikasi
  memeriksa rilis GitHub terbaru saat dibuka dan saat tombol
  **Perbarui** ditekan, menampilkan catatan rilis, mengunduh APK,
  memverifikasi digest SHA-256 aset GitHub dan sertifikat tanda
  tangan, lalu membuka pemasang Android. Android tetap meminta
  persetujuan pengguna untuk memasang.
- Nama paket: `id.mrobis.studio`. Android minimum 8.0 (API 26) dan
  WebView harus mendukung multi-profile; bila tidak, aplikasi
  berhenti dengan penjelasan, bukan mencampur sesi.

## Isi prototipe saat ini

- Enam slot akun dengan bilah akun ramping di kiri, warna avatar per
  akun, cincin penanda akun aktif.
- Profil WebView terpisah per akun (AndroidX WebKit multi-profile).
- Ketuk lama avatar atau tombol hapus untuk menghapus profil satu
  akun tanpa memengaruhi akun lain.
- Unggah berkas/foto, unduhan ke folder Downloads.
- Login Google dibuka di browser luar (Google melarang OAuth di
  WebView tertanam).
- Renderer crash satu akun tidak menutup aplikasi.
- Cadangan dimatikan total: sesi tidak masuk cadangan cloud dan
  tidak ikut transfer perangkat.
- Pembaruan dalam aplikasi dari GitHub Releases dengan verifikasi
  digest dan tanda tangan.

Belum ada: Pusat Kendali, pembaca kuota, status bekerja/selesai,
notifikasi, mode hemat tidur/bangun, kunci aplikasi. Itu tahap
berikutnya sesudah gerbang mesin enam akun terbukti di perangkat nyata.

## Build

Build resmi di GitHub Actions: push ke `main` dan pull request
membangun APK debug; tag `vX.Y.Z` membangun APK rilis bertanda
tangan dan menerbitkannya sebagai GitHub Release. Kunci tanda
tangan hanya ada di Actions Secrets dan cadangan pemilik, tidak
pernah masuk repo.

Build lokal: JDK 17, Android SDK 35, lalu `gradle assembleDebug`.

## Lisensi

GPL-3.0. Salinan ubahan yang disebarkan wajib tetap terbuka dengan
lisensi yang sama. Nama dan logo mrobis Team/mrobis Studio adalah
identitas rilis resmi; salinan ubahan tidak boleh mengaku sebagai
rilis resmi. Aplikasi ini bukan aplikasi resmi Muse atau Meta.
