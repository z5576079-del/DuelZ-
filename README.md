# DuelZ

Game duel laser AR untuk Android (Kotlin + ARCore). Dua pemain di ruangan yang sama saling tembak
laser lewat kamera HP. Yang lebih dulu 3 poin menang. Ada juga mode latihan melawan bot.

Tidak ada batasan usia atau age gate di dalam app. Game ini tidak berisi kekerasan grafis.

## Cara membuat APK (paling mudah, tanpa install apa pun)

1. Buat repo baru di GitHub, lalu upload seluruh isi folder ini (termasuk folder `.github`).
2. Buka tab **Actions** di repo, pilih **Build APK**, lalu **Run workflow**
   (atau cukup push ke branch `main`, build jalan otomatis).
3. Tunggu sekitar 3-5 menit. Buka run yang selesai, download artifact **DuelZ-apk**.
4. Ekstrak zip-nya, kirim `DuelZ-debug.apk` ke HP, lalu install
   (izinkan "Install dari sumber tidak dikenal").

APK debug sudah ditandatangani otomatis dan bisa langsung dipasang.

### Build manual (opsional)
Butuh JDK 17 + Android SDK (platform 34). Jalankan `gradle assembleDebug`
(Gradle 8.7+). Hasil: `app/build/outputs/apk/debug/DuelZ-debug.apk`.

## Ganti nama (bebas)

| Yang diganti | Lokasi |
|---|---|
| Nama app di layar HP | `app/src/main/res/values/strings.xml` (`app_name`) |
| Nama file APK | `app/build.gradle.kts` (`base.archivesName`) |
| ID paket | `app/build.gradle.kts` (`applicationId`) |
| Ikon | `app/src/main/res/drawable/ic_launcher.xml` |

## Mode Sensor (HP tanpa ARCore)

Kalau HP tidak mendukung ARCore, game otomatis memakai kamera + gyroscope. Arah bidik mengikuti HP,
tapi langkah kaki tidak dilacak. Latihan vs bot berjalan normal. Untuk 2 pemain, kedua pemain berdiri
berhadapan sekitar 4 meter, saling menghadap, lalu kalibrasi bersamaan.

## Cara main

**Syarat HP:** mendukung ARCore (Google Play Services for AR) dan Android 7.0+.

**Latihan vs bot:** menu > LATIHAN vs BOT > arahkan HP ke depan > KALIBRASI > sentuh layar untuk menembak.

**2 pemain:**
1. Kedua HP terhubung ke Wi-Fi yang sama (atau satu HP menyalakan hotspot, HP lain menyambung).
2. Pemain A: BUAT ROOM (HOST). Layar menampilkan alamat IP.
3. Pemain B: isi IP itu, lalu GABUNG ROOM.
4. Kedua pemain berdiri di titik yang sama, menghadap arah yang sama, lalu ketuk KALIBRASI
   hampir bersamaan. Titik itu menjadi pusat arena bersama.
5. Berpencar dan bertarung. Sentuh/tahan layar untuk menembak. Tiap tembakan kena = 10 damage.

## Cara kerja singkat

- Posisi tiap pemain dilacak ARCore, lalu dikirim lewat TCP (port 8765) dalam koordinat bersama
  hasil kalibrasi.
- Penembak yang menentukan kena atau tidak, korban mengurangi HP dan mengabari balik.

## Keterbatasan

- Kalibrasi manual membuat posisi lawan bisa melenceng sedikit seiring waktu (drift ARCore).
  Kalibrasi ulang dengan KELUAR lalu main lagi.
- Hanya 1 lawan (peer-to-peer di jaringan lokal). Belum ada multiplayer lewat internet.
- Suara memakai nada bawaan Android, belum ada efek suara khusus.
