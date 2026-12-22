# DuelZ

Game duel laser 2 sampai 6 pemain untuk Android dengan sudut pandang orang pertama, lewat Wi-Fi atau hotspot yang sama.
Tanpa AR, tanpa kamera, tanpa bot. Orientasi dikunci landscape.

## Fitur
- Room otomatis terdeteksi di jaringan lokal (atau masuk pakai kode 4 huruf)
- Lobi: 6 slot pemain, pilih warna, status siap, obrolan cepat, ping
- Host mengatur peta (Prisma, Kisi, Lorong), mode (semua lawan, tim 3 lawan 3, atau bertahan terakhir), target skor, item
- Tiga senjata: Prisma, Sebar, Tombak
- Sinar yang memantul di cermin, item perisai, cepat, dan sinar tiga
- Profil: nama, pangkat dan XP, statistik, pencapaian
- Pengaturan: suara, getar, mode kidal

## Cara main
1. Semua HP di Wi-Fi yang sama, atau satu HP menyalakan hotspot.
2. Satu pemain menekan **Buat room**, yang lain menekan **Cari room** lalu **Gabung**.
3. Pemain tamu menekan **Saya siap**, lalu host menekan **Mulai match**.

Host harus tetap membuka aplikasi selama match.

## Membuat APK
Setiap push ke `main` menjalankan workflow **Build APK** di tab Actions. Download artifact **DuelZ-apk**,
ekstrak, lalu install `DuelZ-debug.apk`.

Kunci tanda tangan debug dibuat ulang di setiap build, jadi hapus versi lama dari HP sebelum memasang
versi baru (statistik di HP ikut terhapus).
