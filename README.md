# DuelZ

Perang senjata kamera untuk 2 sampai 6 pemain di Android, lewat Wi-Fi atau hotspot yang sama.
Tampilan orang pertama di atas kamera. Tanpa deteksi, tanpa ARCore, tanpa bot. Landscape.

## Cara bidik tanpa deteksi
Sebelum perang, tiap pemain mengambil posisi lalu menandai arah tiap lawan. Selama perang, sensor arah HP
menentukan apakah bidikanmu mengenai tanda itu. Kalau lawan pindah tempat, tekan **Tandai ulang**.
Kamera hanya menjadi latar; gambarnya tidak diproses, disimpan, atau dikirim.

## Fitur
- Layar loading, lobi dengan barisan operator, dan pengantar VS sebelum perang
- Room dengan kode 4 huruf, mode semua lawan (maksimal 4) atau tim (maksimal 6), waktu 2, 3, atau 5 menit
- 10 senjata, senjata utama dan cadangan, koin untuk membeli senjata
- Granat, tameng, kotak armor, tembakan kepala, bidik (zoom)
- Kartu nama saat menjatuhkan lawan dan podium tiga besar

## Cara main
1. Semua HP di Wi-Fi yang sama, atau satu HP menyalakan hotspot.
2. Satu pemain **Buat room**, yang lain **Gabung room** dan menekan **Siap**.
3. Host menekan **Mulai perang**, semua menandai lawan, lalu hitung mundur.

Host harus tetap membuka aplikasi selama perang.

## Membuat ulang gambar
`python3 tools/build_assets.py <folder OBJ Ultimate Gun Pack> app/src/main/res op icon fp side bg`. Lisensi aset ada di `CREDITS.md`.

## Membuat APK
Setiap push ke `main` menjalankan workflow **Build APK** di tab Actions. Download artifact **DuelZ-apk**,
ekstrak, lalu install `DuelZ-debug.apk`.

Kunci tanda tangan debug dibuat ulang di setiap build, jadi hapus versi lama dari HP sebelum memasang
versi baru (statistik di HP ikut terhapus).
