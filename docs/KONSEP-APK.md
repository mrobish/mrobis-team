# Konsep mrobis Studio untuk Android

Tanggal: 11 Desember 2026
Status: konsep untuk banyak pengguna, belum dibangun

## Tujuan

Membuat mrobis Studio sebagai APK Android asli yang modern, stabil, aman, cepat digunakan, dan kuat untuk mengelola banyak akun Muse dari HP dan tablet.

Aplikasi Android tidak memporting Electron apa adanya. Kerangka aplikasi dibangun ulang dengan Kotlin dan Jetpack Compose. Halaman Muse tetap dibuka di WebView, tetapi tiap akun mempunyai profil WebView sendiri agar cookie, local storage, dan sesi login tidak tercampur.

## Prinsip produk

1. Satu akun aktif terasa penuh dan cepat.
2. Akun lain tetap terlihat statusnya tanpa semuanya hidup bersamaan.
3. Pindah akun cukup satu ketukan.
4. Kuota dan kebutuhan tindakan terlihat tanpa membuka tiap akun.
5. Tampilan tenang, modern, dan tidak meniru aplikasi desktop secara kaku.
6. Sesi login tidak diekspor, tidak disinkronkan, dan tidak dicatat.
7. Fitur yang membaca halaman Muse harus gagal dengan aman bila tampilan Muse berubah. Aplikasi tetap bisa dipakai membuka akun walaupun pembaca kuota/status sedang rusak.
8. Ukuran APK bukan prioritas. APK 100-300 MB atau lebih besar boleh bila terbukti memberi kestabilan, keamanan, atau pengalaman pakai yang lebih baik. Jangan mengejar APK kecil dengan mengorbankan kestabilan.

## Bentuk tampilan

### HP tegak

- Bilah akun ramping di sisi kiri, mengikuti sidebar mini mrobis Studio desktop yang sudah dinilai bagus.
- Isi bilah: avatar akun, titik status, cincin kuota kecil, tombol Pusat Kendali, tombol tambah akun, dan pengaturan.
- Area utama: halaman Muse akun aktif memenuhi sisa layar.
- Bilah atas sangat tipis: nama akun, status, kuota, cari, dan menu.
- Ketuk lama avatar membuka menu akun: ubah nama/foto/warna, urutan, tidur/bangun, hapus.
- Geser dari tepi kiri membuka daftar akun lebar. Daftar lebar menampilkan nama, email, kuota, sisa token, reset, dan status.
- Mode fokus menyembunyikan bilah akun saat mengetik lama atau saat Bos mengaktifkan layar penuh.

### HP miring dan tablet

- Sidebar mini tetap di kiri.
- Pilihan belah dua: dua akun tampil berdampingan.
- Pusat Kendali memakai petak kartu, bukan daftar panjang.
- Keyboard fisik didukung: Ctrl+K cari, Ctrl+1 sampai Ctrl+9 pindah akun, Ctrl+\ belah dua, Ctrl+F cari di halaman.

### Pusat Kendali

Satu layar berisi kartu semua akun:

- avatar, nama, dan email;
- status: bekerja, selesai/belum dibaca, menunggu persetujuan, diam, tidur, sesi berakhir;
- kuota terpakai, sisa token, dan waktu reset;
- terakhir aktif;
- ketuk kartu untuk membuka akun itu.

Antrean persetujuan hanya menunjukkan akun yang menunggu dan membuka akun asalnya. Persetujuan tetap dilakukan Bos di halaman Muse. Persetujuan otomatis tidak masuk versi awal Android.

## Fitur

### Wajib ada

- Banyak akun dengan sesi terpisah.
- Tambah, ubah, urutkan, dan hapus akun. Hapus wajib mengetik nama akun.
- Avatar dari foto, warna, atau galeri bawaan.
- Pindah akun tanpa memuat ulang akun yang baru saja dipakai.
- Kuota tiap akun dan riwayat kuota lokal.
- Status bekerja, selesai/belum dibaca, menunggu persetujuan, tidur, dan sesi berakhir.
- Notifikasi Android saat agent selesai atau menunggu persetujuan, hanya selama keadaan itu benar-benar terpantau. Batasnya dijelaskan pada bagian notifikasi.
- Unggah berkas, foto, dan kamera dari halaman Muse.
- Unduhan ke folder Downloads Android dengan pemberitahuan selesai.
- Cari teks di halaman.
- Mode hemat: akun tidak aktif ditidurkan.
- Cadangan daftar akun tanpa sesi login, cookie, kata sandi, atau token.
- Status kesehatan akun dan pemeriksaan sesi: aktif, kedaluwarsa, bermasalah, atau belum diperiksa.
- Indikator data kedaluwarsa dan waktu pemeriksaan terakhir.
- Pemulihan otomatis WebView dan mode pemulihan tanpa pembaca kuota/status.
- Log diagnostik aman, pengelola penyimpanan per akun, dan pemeriksaan kompatibilitas Android/WebView.
- Tema gelap dan terang yang tenang.
- Kunci aplikasi dengan sidik jari/PIN Android. Bawaan mati atas keputusan Bos 11 Desember 2026; pengguna bisa menghidupkannya di pengaturan.

### Menyusul sesudah fondasi terbukti

- Belah dua akun di tablet dan HP miring.
- Widget Android: status dan kuota akun pilihan, ketuk untuk membuka.
- Pintasan layar utama per akun.
- Bagikan berkas/teks dari aplikasi lain ke akun Muse pilihan.
- Riwayat unduhan per akun.
- Grafik kuota dan perkiraan habis bila data cukup.

### Tidak dibuat

- Ruang Grup atau kirim pesan grup. Fitur itu sudah dihapus dari desktop karena deteksi jawabannya tidak andal.
- Penanda akun dengan sisa kuota terbesar.
- Ekspor sesi login atau cookie.
- Persetujuan otomatis pada versi awal.
- Enam WebView hidup terus bersamaan.

## Cara kerja teknis

### Kerangka

- Kotlin, Jetpack Compose, Material 3.
- Satu Activity, navigasi Compose.
- Room untuk daftar akun, status terakhir, riwayat kuota, dan unduhan.
- DataStore untuk pengaturan.
- WorkManager hanya untuk pekerjaan ringan yang boleh tertunda, bukan memaksa WebView hidup di latar.

### Sesi akun

- AndroidX WebKit multi-profile.
- Satu profil WebView untuk satu akun.
- Cookie, WebStorage, service worker, dan izin lokasi terpisah antarprofil.
- Aplikasi memeriksa dukungan multi-profile saat pertama dibuka. Bila WebView HP tidak mendukungnya, aplikasi berhenti dengan penjelasan, bukan mencampur sesi akun.
- Profil terpisah memisahkan data penjelajahan, tetapi tidak menjamin proses renderer terpisah. Isolasi sesi dan pemulihan crash tetap wajib diuji.
- Cadangan mesin bila multi-profile gagal di HP Bos: GeckoView dengan contextId per akun. APK menjadi jauh lebih besar dan perawatan lebih rumit; ukuran itu diterima bila kestabilan dan isolasinya terbukti lebih baik.

### Hidup dan tidur akun

Tiga keadaan dibedakan dengan tegas:

- **Aktif:** WebView hidup dan halaman berjalan.
- **Hangat:** WebView masih dipertahankan sementara agar pindah balik cepat.
- **Tidur:** WebView dihancurkan untuk menghemat RAM. Profil dan sesi tetap tersimpan, tetapi posisi halaman, formulir belum terkirim, dan keadaan halaman sesaat tidak dijanjikan bertahan.

Aturan:

- Akun aktif selalu hidup.
- Maksimal satu akun hangat tambahan.
- Akun yang sedang bekerja atau menunggu persetujuan tidak pernah ditidurkan otomatis.
- Akun lain ditidurkan sesudah batas mode hemat. Bawaan 15 menit, pilihan 5 sampai 60 menit.
- Saat aplikasi masuk latar, Android boleh menghentikan proses. Status terakhir dan waktu pemeriksaannya disimpan agar Pusat Kendali tidak mengarang keadaan baru.

### Pemulihan WebView

- Tangani `onRenderProcessGone` untuk tiap WebView.
- Hancurkan instance yang rusak, buat instance baru dengan profil akun yang sama, lalu pulihkan halaman dan navigasi sejauh memungkinkan.
- Crash satu akun tidak boleh menutup seluruh mrobis Studio.
- Sediakan mode pemulihan per akun: buka akun tanpa menjalankan pembaca kuota/status.
- Log diagnostik hanya berisi kejadian teknis dan waktu, tanpa isi percakapan, cookie, token, atau kata sandi.

### Notifikasi dan kesegaran status

- Saat akun aktif atau hangat dan aplikasi masih hidup, status dipantau langsung dan notifikasi selesai/persetujuan boleh dikirim.
- Saat WebView tidur atau proses aplikasi dihentikan Android, aplikasi tidak bisa mengetahui agent selesai tanpa API resmi atau mekanisme notifikasi server. Notifikasi real-time dalam keadaan itu tidak dijanjikan.
- Pusat Kendali wajib menampilkan waktu pemeriksaan terakhir tiap akun. Status lama diberi tanda kedaluwarsa, tidak ditampilkan seolah status terbaru.
- Saat aplikasi dibuka lagi, status diperiksa ulang sebelum dinyatakan segar.

### Kuota dan status

- Pembaca halaman memakai skrip kecil yang disuntikkan ke halaman Muse, sama seperti pola quota-hook desktop.
- Hasil yang diambil hanya angka kuota, waktu reset, dan tanda status yang diperlukan.
- Isi percakapan tidak disimpan aplikasi.
- Bila pola halaman berubah, kuota ditandai "belum terbaca" dan akun tetap bisa dibuka.
- Pemeriksaan berkala hanya untuk akun yang hidup atau hangat. Akun tidur tidak dibangunkan hanya untuk membaca kuota.

### Login dan koneksi Google

- Login Muse dicoba di WebView profil akun.
- Google melarang OAuth di WebView tertanam. Bila Muse mengarahkan login atau koneksi Gmail/Google ke Google, halaman itu dibuka di Chrome Custom Tab atau browser luar.
- Aplikasi tidak mengubah user-agent untuk menyamarkan WebView.
- Keberhasilan login sesudah kembali dari browser luar adalah gerbang prototipe, bukan dianggap pasti. Login di Chrome tidak otomatis membagikan cookie ke profil WebView aplikasi; yang diuji adalah Muse di dalam profil akun benar-benar mengenali sesi yang diharapkan.

### Berkas

- Unggah memakai pemilih berkas Android resmi, termasuk foto dan kamera bila halaman memintanya.
- Unduhan memakai DownloadManager Android.
- Tautan luar Muse dibuka di browser luar, kecuali tautan yang memang bagian dari alur Muse.

## Sasaran kestabilan dan kecepatan

Ukuran APK tidak diberi batas. Kualitas didahulukan: kestabilan, keamanan sesi, kecepatan pakai, dan pemulihan.

- Buka aplikasi ke akun terakhir: sasaran di bawah 2 detik pada HP Bos sesudah aplikasi pernah dibuka.
- Pindah ke akun hangat: sasaran di bawah 1 detik.
- Hanya satu WebView aktif penuh; maksimal satu akun hangat tambahan.
- Konsumsi RAM wajib diukur dengan enam akun terdaftar, termasuk saat RAM hampir habis.
- Renderer crash harus pulih tanpa menutup aplikasi dan tanpa mencampur sesi.
- Tidak ada layanan latar permanen.
- Tidak ada pelacakan, iklan, atau pengiriman data ke server mrobis Studio.

Angka di atas sasaran prototipe, bukan janji sebelum diukur di HP Bos.

## Keamanan

- Sesi tiap akun hanya berada di profil WebView aplikasi.
- Daftar akun cadangan tidak membawa sesi, cookie, kata sandi, atau token.
- Hapus akun menghapus profil WebView akun itu sesudah konfirmasi ketik nama.
- Kunci aplikasi memakai kunci layar Android dan bawaan mati; pengguna menghidupkannya sendiri di pengaturan.
- Skrip pembaca kuota/status dibatasi pada domain Muse dan tidak membaca isi percakapan untuk disimpan.
- Log tidak mencatat cookie, token, kata sandi, atau isi percakapan.
- Android Auto Backup dan transfer perangkat wajib dikecualikan untuk direktori profil WebView dan data autentikasi.
- Yang boleh dicadangkan hanya nama akun, avatar, warna, urutan, preferensi tampilan, dan riwayat kuota yang dipilih disimpan.
- Cookie, token autentikasi, sesi WebView, dan data rahasia halaman tidak boleh masuk cadangan cloud maupun transfer perangkat.

## Build dan rilis di GitHub Actions

Build resmi dilakukan di GitHub Actions, bukan bergantung pada laptop Bos.

- **Setiap pull request:** tes unit, lint, dan build debug. Pull request dari luar tidak menerima secret tanda tangan dan tidak bisa menerbitkan rilis.
- **Push ke main:** tes, build APK uji, dan simpan artifact sementara.
- **Tag versi resmi:** tes ulang, build APK rilis, tanda tangan, verifikasi sertifikat dan digest SHA-256, lalu terbitkan GitHub Release beserta catatan rilis.
- **Secret:** keystore dan kata sandinya hanya berada di GitHub Actions Secrets dan cadangan aman Bos. Nilainya tidak masuk repo, log, atau artifact.
- **Lingkungan rilis:** workflow rilis hanya jalan dari tag resmi dan persetujuan Bos. Branch main dilindungi; perubahan masuk lewat pull request dan pemeriksaan hijau.
- **Keamanan rantai build:** versi action dikunci, izin workflow dibuat seminimal mungkin, Dependabot memeriksa pembaruan, dan CodeQL memeriksa kode.
- **Bukti rilis:** tiap rilis mencatat commit sumber, versi aplikasi, digest SHA-256 APK, dan sidik jari sertifikat tanda tangan. Aplikasi memakai digest itu sebelum membuka pemasang Android.

## Tahap pembangunan

### Tahap 0: pembuktian mesin

Belum ada tampilan lengkap. Yang dibuktikan di HP Bos:

1. Enam akun Muse bisa login dan sesinya tidak tercampur. Prototipe awal boleh mulai dua akun, tetapi gerbang mesin tidak lulus sebelum enam akun terbukti.
2. Akun A tidak pernah terbaca sebagai akun B; cookie dan penyimpanan lokal benar-benar terpisah.
3. Tutup aplikasi, buka lagi, semua sesi tetap ada.
4. Restart HP, semua sesi tetap ada.
5. Pindah akun bolak-balik tanpa login ulang.
6. Menghapus satu akun tidak memengaruhi sesi akun lain.
7. Unggah kamera, foto, dan dokumen; unduh berkas besar tanpa membuat aplikasi macet.
8. Kuota satu akun terbaca.
9. Login/koneksi Google lewat browser luar kembali ke profil yang benar dan Muse mengenali sesi yang diharapkan, bila alur itu muncul.
10. Tidak ada sesi yang masuk Auto Backup atau transfer perangkat.

Bila satu saja gagal, berhenti dan nilai ulang mesinnya sebelum membangun fitur lain.

### Tahap 1: ketahanan aplikasi

- Siklus hidup WebView aktif/hangat/tidur.
- Pemulihan `onRenderProcessGone`.
- Akun bekerja atau menunggu persetujuan tidak tertidur otomatis.
- Akun tidur bangun tanpa login ulang.
- Rotasi dan perubahan ukuran layar tidak merusak halaman.
- RAM hampir habis tidak membuat seluruh aplikasi crash.
- Pengamanan data, log diagnostik, dan mode pemulihan.

### Tahap 2: fondasi aplikasi

- Room, DataStore, navigasi, pengelola akun, dan antarmuka dasar.
- Pemeriksaan kompatibilitas Android dan WebView.
- Pembaruan aplikasi tidak merusak profil akun.

### Tahap 3: fitur utama

- Sidebar mini, daftar akun lebar, Pusat Kendali.
- Kuota, status, kesegaran data, unggah, unduh, pencarian, dan notifikasi dalam batas pemantauan yang jujur.
- Mode hemat, tema, kunci aplikasi, cadangan daftar akun tanpa sesi.

### Tahap 4: pengujian enam akun

- Pemakaian panjang, pergantian akun, RAM, baterai, jaringan buruk, dan pemulihan.
- Status lama tidak tampil sebagai status segar.

### Tahap 5: tablet dan penyempurnaan

- Belah dua, widget, pintasan akun, bagikan ke akun pilihan.
- Riwayat unduhan dan grafik kuota.

## Siap untuk banyak pengguna

Keputusan Bos 11 Desember 2026: mrobis Studio Android disiapkan untuk banyak orang, bukan hanya HP dan tablet Bos.

Akibatnya pada rancangan:

- **Kompatibilitas:** tetapkan Android dan WebView minimum dari hasil uji, bukan tebakan. Aplikasi memeriksa dukungan multi-profile saat pertama dibuka dan menjelaskan dengan bahasa umum bila perangkat tidak mendukungnya.
- **Matriks uji:** HP RAM kecil, HP menengah, HP Bos, tablet, Android lama yang masih didukung, dan beberapa versi WebView. Enam akun diuji pada perangkat terlemah yang dinyatakan didukung.
- **Tanpa server akun mrobis Studio:** daftar akun dan sesi tetap di perangkat pengguna. Tidak ada akun mrobis Studio tambahan dan tidak ada sinkronisasi sesi.
- **Privasi:** kebijakan privasi berbahasa umum. Log diagnostik hanya dikirim bila pengguna memilih mengirimnya, sesudah melihat isinya. Tidak ada isi percakapan, cookie, token, kata sandi, atau email akun dalam log.
- **Distribusi:** keputusan Bos 11 Desember 2026, hanya APK resmi mrobis Studio lewat GitHub. Tidak memakai Google Play.
- **Pembaruan dalam aplikasi:** aplikasi memeriksa rilis GitHub resmi secara berkala dan saat pengguna menekan Periksa pembaruan. Bila versi baru ada, aplikasi menampilkan catatan rilis, mengunduh APK, memverifikasi digest SHA-256 aset GitHub dan sertifikat tanda tangan mrobis Studio, lalu membuka pemasang Android. Android tetap meminta persetujuan pengguna untuk memasang; aplikasi biasa tidak bisa memasang pembaruan diam-diam.
- **Sumber terbuka:** keputusan Bos 11 Desember 2026, kode sumber terbuka untuk umum di GitHub dengan lisensi **GPL-3.0**. Salinan ubahan yang disebarkan wajib tetap terbuka dengan lisensi yang sama. Rilis APK berada di repo yang sama atau repo rilis publik yang terhubung jelas.
- **Batas sumber terbuka:** kunci tanda tangan, kata sandi, token, cookie, dan data pengguna tidak pernah masuk repo. Nama dan logo mrobis Studio tetap identitas resmi; salinan hasil ubahan tidak boleh mengaku sebagai rilis resmi mrobis Studio.
- **Kontribusi:** README, panduan kontribusi, kebijakan keamanan, templat laporan masalah, dan petunjuk build dari sumber. Laporan keamanan diterima lewat jalur pribadi GitHub, bukan isu publik berisi rincian celah.
- **Keamanan rilis:** APK bertanda tangan kunci mrobis Studio dan kode diacak. Pembaruan tidak boleh merusak profil akun. Rilis bertahap: uji internal, pengguna awal, lalu umum. Aturan layanan Muse diperiksa sebelum rilis umum; aplikasi tidak boleh mengaku sebagai aplikasi resmi Muse atau Meta.
- **Bahasa dan akses:** Bahasa Indonesia dan Inggris, ukuran huruf mengikuti pengaturan Android, target sentuh cukup besar, label pembaca layar, dan kontras cukup.
- **Bantuan pengguna:** panduan tambah akun, penjelasan batas notifikasi latar, pemulihan sesi berakhir, ekspor log diagnostik aman, dan cara menghapus akun beserta sesinya.
- **Dukungan perubahan Muse:** pembaca kuota/status dibuat sebagai modul terpisah yang bisa diperbaiki cepat. Bila Muse berubah, aplikasi tetap membuka akun dan menandai data lama sebagai kedaluwarsa.

## Keputusan yang perlu dipilih Bos sebelum bangun

1. Nama paket Android. Usulan: `id.mrobis.studio`.
2. Kunci tanda tangan: rekomendasi kunci khusus mrobis Studio Android, terpisah dari siobi miror, dicadangkan Bos di dua tempat aman.


## Rekomendasi

Mulai dari pembuktian mesin, dua akun dulu lalu enam akun. Konsep lengkapnya layak, tetapi nilai aplikasi ini ditentukan oleh bukti di HP Bos: sesi terpisah, login bertahan, alur Google kembali ke profil yang benar, dan pemulihan saat Android menghentikan renderer. Fitur lain tidak ada gunanya dibangun sebelum bukti itu lulus. Nilai mrobis Studio bukan sekadar pembungkus Muse dengan enam WebView, melainkan pengelola banyak akun yang tidak kehilangan sesi, tidak mencampur akun, dan mampu pulih.
