<div align="center">
  <h1>Seven Music for Android</h1>
  <p><strong>Pemutar musik YouTube Music native untuk Android, ditulis dengan Rust.</strong></p>
  <p>Port Android dari <b>Seven</b> (basis <a href="https://github.com/jackychan4891/BitChord-PC-Official">BitChord PC</a> + skin <a href="https://github.com/realidkroo/Mochy-Music">Mochy Music</a>). Tanpa Electron, tanpa WebView sebagai pemutar.</p>

  <p>
    <img src="https://img.shields.io/badge/platform-Android%208.0%2B-3ddc84?style=flat-square&labelColor=0d1117" alt="Android 8.0+">
    <img src="https://img.shields.io/badge/arsitektur-arm64--v8a-333?style=flat-square&labelColor=0d1117" alt="arm64-v8a">
    <img src="https://img.shields.io/badge/Rust-egui%20%2B%20rodio-dea584?style=flat-square&labelColor=0d1117" alt="Rust, egui, rodio">
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-333?style=flat-square&labelColor=0d1117" alt="GPL-3.0"></a>
  </p>
</div>

> [!IMPORTANT]
> Seven tidak berafiliasi dengan, didukung oleh, atau terhubung dengan YouTube, Google, atau Apple.
> Gunakan atas kebijakanmu sendiri.

> [!NOTE]
> Proyek ini **masih dalam pengembangan aktif**. Build saat ini adalah APK *debug*. Lihat [Status](#status) untuk tahu apa yang sudah jalan dan apa yang belum.

## Fitur

**Pemutaran**
- Pencarian, beranda, album, playlist, halaman artis, radio, dan perpustakaanmu dari YouTube Music.
- Mesin audio native (Rust + rodio + Symphonia). Mendukung MP3, AAC/M4A, FLAC, ALAC, WAV, AIFF, dan Ogg Vorbis.
- Lirik berwaktu (karaoke) dengan beberapa penyedia cadangan.
- Notifikasi media dan kontrol layar kunci (play, pause, next, previous).
- Scan musik lokal di perangkat.

**Antarmuka (dibuat untuk layar sentuh)**
- Tema hitam pekat ala Mochy, font Inter, dan kontrol *liquid glass* (switch, tombol, menu, slider) dengan rim specular.
- Mode **portrait**: tab bar kaca di bawah (Home, Search, Library, Settings) yang bisa ditahan dan digeser, plus baris pin/playlist.
- Mode **landscape**: sidebar dan pemutar besar seperti versi PC.
- Layar penuh *edge-to-edge*, safe area otomatis (status bar, notch), tombol Back sistem, dan animasi pembuka aplikasi.
- Pemutar mini yang menyembunyikan diri saat belum ada lagu.
- Pengaturan berkelompok, pilihan bahasa (English / Indonesia), backup & restore, dan Weekly recap.

**Widget layar utama**
- **Wide (4x1)** dan **Compact (2x2)** dengan latar bening, sampul album, dan tombol play/pause serta next/previous. Tampilan mengikuti gaya kaca Seven.

## Status

| Tahap | Isi | Status |
|---|---|---|
| 1 | Toolchain (shell eframe kosong) | Selesai |
| 2 | Aplikasi asli terkompilasi dan berjalan di HP | Selesai |
| 3 | Pemutaran musik dan login YouTube Music | Sebagian |
| 4 | Pemutaran di latar belakang (foreground service), audio focus | Belum |
| 5 | Penyempurnaan layout sentuh, release bertanda tangan tetap | Berjalan |

Keterbatasan yang diketahui:
- Picker file Android (SAF) masih stub, jadi **Save backup**, **Choose backup file**, dan **Save image recap** belum berfungsi.
- Restore backup memakai `app.restart` yang belum menyalakan ulang aplikasi di Android.
- Tanpa foreground service, proses bisa dibekukan atau dimatikan sistem saat di latar belakang, dan tombol widget bisa tidak merespons.
- Fitur khusus desktop dimatikan: tray, Discord Rich Presence, output bit-perfect WASAPI, `yt-dlp`, dan updater dalam aplikasi.
- Hanya target `arm64-v8a`.

## Instalasi

APK dibuat otomatis oleh GitHub Actions.

1. Buka tab **Actions**, pilih run `build-android` terbaru yang hijau.
2. Unduh artifact **`Seven-Music-android`** (berisi `SevenMusic.apk`), lalu ekstrak.
3. Pasang APK di HP (izinkan *Install unknown apps* untuk aplikasi pengelola file / browser-mu).

Persyaratan: Android 8.0 (API 26) atau lebih baru, perangkat arm64.

> [!WARNING]
> APK ini ditandatangani dengan keystore *debug* milik runner, jadi **tanda tangannya bisa berbeda antar build**. Bila pemasangan ditolak karena tanda tangan tidak cocok, uninstall versi lama dulu. Package id yang sama (`my.sevenboy.seven`) juga dipakai oleh APK *shell* tahap 1, jadi uninstall shell sebelum memasang aplikasi penuh.

## Cara kerja repo ini

Repo ini **tidak menyimpan source aplikasi secara langsung**. Source dirakit saat build dari tiga lapis:

```
base-src.zip   source BitChord PC asli (commit 7ed3e48)
   + seven.patch    perubahan Seven versi Windows (skin Mochy, fitur tambahan)
   + android.patch  perubahan khusus Android (entry point, stub modul, layout HP)
```

Build memakai `git apply` untuk kedua patch di atas `base-src.zip`. Bila `seven.patch` berubah, pastikan `android.patch` masih bisa diterapkan.

### Isi repo

| Path | Fungsi |
|---|---|
| `base-src.zip` | Source BitChord PC asli (GPL-3.0). |
| `seven.patch` | Salinan patch Seven dari repo Windows (disalin manual). |
| `android.patch` | Port Android: `cdylib` + `android_main`, gating `cfg`, TLS ke rustls, modul `src/android/` (media, layout/safe area, file dialog stub), layout portrait. |
| `MediaBridge.java` | Media session + notifikasi, dikompilasi menjadi `media.dex` dan dimuat lewat JNI. |
| `SevenWidget*.java`, `widget-res/` | Widget layar utama (provider, layout, drawable, XML info). |
| `android-shell/` | Crate mandiri tahap 1 untuk membuktikan toolchain. |
| `icon.png` | Sumber ikon peluncur (logo putih transparan 546x546). Mipmap dan adaptive icon dibuat saat build. |
| `.github/workflows/build.yml` | Pipeline build. |
| `progress-android.md` | Catatan teknis dan log sesi pengembangan. |

### Pipeline CI (`build-android`)

| Job | Fungsi |
|---|---|
| `shell-apk` | Membangun APK shell tahap 1 (`Seven-android-shell`). |
| `port-check` | `cargo check --target aarch64-linux-android --lib`, menghasilkan `check.log` sebagai daftar pekerjaan port. |
| `app-apk` | Merakit source, membuat ikon, mengompilasi `MediaBridge` dan widget dengan `javac` + `d8`, membangun APK dengan `cargo apk build`, lalu menyisipkan receiver widget ke manifest. Hasil: `SevenMusic.apk` (`Seven-Music-android`) dan `build.log`. |

## Build lokal

Disarankan lewat GitHub Actions. Bila ingin lokal, kamu butuh:

- Rust stable dengan target `aarch64-linux-android`
- Android SDK + NDK (API 34, min API 26), `ANDROID_HOME` dan `ANDROID_NDK_HOME` terpasang
- `cargo install cargo-apk --locked`
- `javac` (JDK) dan build-tools Android (`d8`, `aapt2`, `zipalign`, `apksigner`) untuk widget dan media bridge
- Python 3 + Pillow untuk membuat ikon

Ikuti langkah di `.github/workflows/build.yml` sebagai acuan urutan yang tepat.

## Berkontribusi

Laporan bug dan pull request dipersilakan. Sertakan model HP, versi Android, langkah mengulang masalah, dan log yang relevan (`build.log`, atau `seven-crash.txt` di `Android/data/my.sevenboy.seven/files/`). **Hapus token dan data pribadi dari log.**

> Semua teks di dalam aplikasi (label, tombol, pesan) ditulis dalam bahasa Inggris.

## Lisensi

Seven Music dirilis di bawah [GPL-3.0](LICENSE), mengikuti lisensi proyek asalnya.

## Kredit

- [BitChord PC](https://github.com/jackychan4891/BitChord-PC-Official) oleh jackychan4891, basis aplikasi (GPL-3.0).
- [Mochy Music](https://github.com/realidkroo/Mochy-Music), sumber desain skin dan tab bar (GPL-3.0).
- [egui](https://github.com/emilk/egui) / eframe untuk antarmuka, [rodio](https://github.com/RustAudio/rodio) dan Symphonia untuk audio.
- [cargo-apk](https://github.com/rust-mobile/cargo-apk) dan [android-activity](https://github.com/rust-mobile/android-activity) untuk toolchain Android.
- [ytm-rs](https://github.com/grapedjuice/ytm-rs) untuk backend Rust dasar.
- Lirik, metadata, dan integrasi bergantung pada layanan pihak ketiga yang bisa berubah sewaktu-waktu.
