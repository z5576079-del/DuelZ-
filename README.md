# DuelZ

Perang senjata kamera untuk 2 sampai 6 pemain di Android, lewat Wi-Fi atau hotspot yang sama.
Tampilan orang pertama di atas kamera. Tanpa ARCore. Landscape.

## Cara kena
Kamera belakang dibaca ML Kit (Pose Detection) di HP itu sendiri. Kalau ada orang tepat di bidik saat
menembak, tembakan dihitung kena. Gambar tidak disimpan atau dikirim. Pendeteksi tidak mengenali siapa
orangnya: pada duel dianggap lawanmu, pada 3 pemain atau lebih dipilih lewat arah yang ditandai sebelum perang.
Orang lewat yang bukan pemain juga bisa terhitung.

## Fitur
- Mode duel 1 vs 1, semua lawan (maksimal 4), atau tim (maksimal 6), target skor 5, 10, 15, 20, atau 25
- Latihan menembak boneka
- Layar loading 10 sampai 100% dengan musik (bisa dilewati), karakter diputar dengan digeser
- 10 senjata dengan scope masing-masing, 10 skin dengan efek tembakan
- HP 100, rompi 20 koin (+50) per perang, tembakan kepala

## Cara main
1. Semua HP di Wi-Fi yang sama, atau satu HP menyalakan hotspot.
2. Satu pemain **Buat room**, yang lain **Gabung room** dan menekan **Siap**.
3. Host menekan **Mulai perang**, lalu hitung mundur (3 pemain atau lebih menandai arah dulu).

Host harus tetap membuka aplikasi selama perang.

## Membuat ulang gambar
`python3 tools/build_assets.py <folder OBJ Ultimate Gun Pack> app/src/main/res op icon fp side bg dummy`, lalu suara tembakan dengan `python3 tools/sound_polish.py third_party/sound_src app/src/main/res/raw`. Lisensi aset ada di `CREDITS.md`.

## ARCore (versi 9.3, cabang `arcore`)
Di HP yang mendukung ARCore, kamera perang dan latihan dijalankan ARCore dan boneka latihan ditaruh di
satu titik nyata. HP lain otomatis memakai kamera biasa. Bagian ARCore belum diuji di HP asli.

## Membuat APK
Setiap push ke `main` menjalankan workflow **Build APK** di tab Actions. Download artifact **DuelZ-apk**,
ekstrak, lalu install `DuelZ-release.apk`.

Untuk link unduhan publik: tab **Actions** > **Build APK** > **Run workflow**, centang *Terbitkan link unduhan*.
APK muncul di halaman **Releases**.

### Kunci tanda tangan tetap (supaya pemain bisa update tanpa hapus aplikasi)
Di GitHub: **Settings** > **Secrets and variables** > **Actions**, buat `KUNCI_B64` (file kunci dalam base64)
dan `KUNCI_SANDI` (sandinya). Tanpa dua secret ini APK memakai kunci debug yang berubah tiap build.
Jangan simpan file kunci di repo.
