# Progress: Seven untuk Android (handoff untuk Claude)

Terakhir diperbarui: 15 Des 2026 (sesi A79)
Bahasa user: Indonesia, santai. Balas dalam bahasa Indonesia. SEMUA teks di app (label, tombol, pesan, setting, komentar kode baru) wajib FULL ENGLISH.
File ini KHUSUS proyek Android. Proyek Windows punya file progress sendiri (`progress-bitchord-mochy.md`, repo lain). Jangan dicampur: chat tentang Android memakai file ini, chat tentang Windows memakai file Windows.

ATURAN KIRIM: tiap balasan yang mengubah kode/workflow, kirim ulang file yang berubah bersama file progress ini (+ `build.yml` bila berubah).
ATURAN /n: bila pesan user berisi `/n`, JANGAN ubah atau kirim ulang file progress ini. Hanya hasil kode baru yang mengubah file.

## Tujuan
Membuat Seven (app Windows: Rust, egui/eframe 0.37, rodio, basis BitChord-PC-Official commit 7ed3e48 + `seven.patch`) berjalan sebagai aplikasi Android (APK). GPL-3.0, kredit BitChord + Mochy tetap.

## Struktur repo Android (dibuat user, repo terpisah dari repo Windows)
- `base-src.zip`: sama persis dengan repo Windows (BitChord asli).
- `seven.patch`: salinan patch Windows terbaru (disalin MANUAL dari repo Windows; ganti tiap berubah di sana).
- `icon.png` (A10, root repo): logo Seven putih transparan 546x546, sumber ikon launcher (workflow membuat mipmap + adaptive icon, latar hitam).
- `android.patch`: perubahan khusus Android di atas `seven.patch` (sejak A4; A8 modul stub di `src/android/`; A9 entry point + metadata APK). Workflow menerapkannya hanya bila file ada. Dibuat dengan `git diff` pada pohon yang sudah ber-`seven.patch`, jadi tiap `seven.patch` berubah, patch ini harus dicek masih bisa diterapkan.
- `android-shell/`: crate mandiri tahap 1 (bukan bagian patch): jendela eframe kosong untuk membuktikan toolchain.
- `.github/workflows/build.yml`: dua job.
  1. `shell-apk` (ubuntu-latest): `cargo install cargo-apk`, `cargo apk build` di `android-shell/`, upload artifact `Seven-android-shell` (APK debug).
  2. `port-check` (`continue-on-error`): unpack base + `seven.patch` (+ `android.patch`), `cargo check --target aarch64-linux-android --lib` (sejak A9; sebelumnya `--bin bitchord`) dengan compiler NDK diatur manual (cargo-ndk dibuang di sesi A3), upload `check.log` (artifact `android-port-check-log`) + ringkasan error di Job Summary. Dipakai sebagai daftar pekerjaan tahap 2: user kirim isi `check.log` ke Claude.

  3. `app-apk` (sejak A9, `continue-on-error`): unpack base + kedua patch, buat ikon dari `icon.png` (Pillow, ke `src/res`), `cargo apk build` (debug) di `src/`, salin jadi `SevenMusic.apk`, upload artifact `Seven-Music-android` + `android-app-build-log` (`build.log`). Sebelum A10 artifact bernama `Seven-android-app`. Package id `my.sevenboy.seven` SAMA dengan shell: uninstall shell dulu (tanda tangan debug beda).

## Rencana bertahap
- [ ] Tahap 1: toolchain. APK shell tampil di HP, tombol "Tap me" bekerja. (Baru ditulis, belum dijalankan.)
- [x] Tahap 2: app asli terkompil, terpasang, dan JALAN di HP user (A10: UI Home, Settings, Now Playing, lirik tampil, musik sempat main). Sisa kekurangan: ikon/nama, safe area, layout portrait/landscape, rail (lihat A10).
- [ ] Tahap 3: pemutaran musik + login YouTube Music (WebView Android lewat JNI).
- [ ] Tahap 4: pemutaran di latar belakang (foreground service + notifikasi media), audio focus, tombol media.
- [ ] Tahap 5: layout sentuh (rail kiri, tanpa hover/klik kanan), updater APK, penandatanganan release dengan keystore tetap (simpan di GitHub Secrets supaya update menimpa instalasi lama).

## Peta pekerjaan tahap 2 (dari analisis kode Windows, 3 Des 2026, belum dikompil)
Android = `target_os = "android"`: unix tapi BUKAN linux, jadi cabang `cfg(not(target_os = "linux"))` (mis. `tray-icon`, `OnceLock` di main.rs) ikut terpilih dan salah. Crate/modul yang perlu versi Android atau di-stub:
- Webview login/turnstile: `wry`, `tao` di `login.rs`, `turnstile.rs`, `proxy.rs`, `ui/pages.rs` -> ganti dengan WebView Android (JNI).
- Tray: `tray.rs`, `tray/*` (`tray-icon`, `gio`) -> hapus di Android.
- Kontrol media sistem: `souvlaki` di `media.rs`, `media/thumbbar.rs`, `ui/mod.rs`, `ui/pages.rs`, `ui/responses.rs` -> notifikasi media Android.
- Windows saja: `windows::` di `appicon.rs`, `ui/titlebar.rs`, `downloads.rs`, `grab.rs`, `fullscreen.rs`, `sysvol.rs`, `deeplink.rs`, `lastfm.rs`, `bitperfect.rs` (WASAPI), `motion.rs`, `ytdlp.rs`, `theme.rs`, `proxy.rs`, `update.rs`.
- Penyimpanan rahasia: `vault.rs` (`keyring`) -> Android Keystore atau file terenkripsi.
- Dialog file `rfd` (`ui/fx.rs`, `ui/account.rs`, `ui/lyrics_share.rs`, `ui/pages.rs`, `downloads.rs`) -> picker Android (SAF).
- `discord-rich-presence` (`discord.rs`), `ytdlp.rs` (proses luar `yt-dlp`), `child_process.rs`, `libc` (`ytdlp.rs`, `ytmapi.rs`) -> kemungkinan dibuang/diganti.
- `winit` x11/wayland di Cargo.toml dan `main.rs` -> fitur `android-native-activity`.
- `wgpu` (`renderer.rs`, `shader.rs`, `ui/mod.rs`, `ui/pages.rs`): fitur `metal` di `Cargo.toml` tidak relevan; Android perlu Vulkan/GL (glow).
- C dependency (`rquickjs`, TLS `native-tls` di `tokio-tungstenite`/`reqwest`): perlu cross-compile NDK; `native-tls` butuh OpenSSL, kemungkinan harus pindah ke rustls.
- Jalur data: `directories` di `main.rs`, `downloads.rs`, `vault.rs`, `dash.rs`, `transfer/*` -> `directories` tidak mendukung Android; pakai path dari `AndroidApp::internal_data_path()`.
- Entry point: `[lib] name="bitchord" path="src/main.rs" crate-type=["cdylib"]`, `autobins = false`, tambah `#[unsafe(no_mangle)] fn android_main(app: AndroidApp)` yang memanggil `eframe::run_native` dengan `NativeOptions { android_app: Some(app), .. }` (di `main.rs` argumen `std::env::args` untuk mode child webview tidak berlaku di Android).

## Catatan teknis penting
- eframe 0.37 memakai trait `App` baru: `fn ui(&mut self, ui: &mut Ui, frame)` dan `fn logic(...)` (bukan `update`).
- Edition 2024: `#[unsafe(no_mangle)]`, `std::env::set_var` itu `unsafe`.
- Sandbox Claude TIDAK punya cargo/crate/Android SDK: tidak ada yang dikompil di sini. Satu-satunya bukti adalah build GitHub Actions milik user. Alur kerja: Claude menulis, user build, user kirim log error, Claude memperbaiki.
- `cargo-apk` dipilih karena paling sederhana dan dipakai contoh eframe; build tahap 1 memakai profil debug (ditandatangani keystore debug otomatis). Bila `cargo apk` bermasalah (versi target SDK/platform tidak terpasang di runner, mis. `platforms/android-34`), alternatif: `xbuild` atau `cargo-ndk` + Gradle.
- Tidak ada keystore release dulu; APK debug tidak bisa menimpa APK release di kemudian hari (tanda tangan beda), jadi uninstall dulu saat pindah ke build release.

## Log sesi
### Sesi A1 (3 Des 2026): scaffold tahap 1
- Permintaan user: repo baru berisi base-src + build.yml dari Claude untuk Android; progress Android pakai file md terpisah.
- [x] Ditulis: `.github/workflows/build.yml`, `android-shell/Cargo.toml`, `android-shell/src/lib.rs`, file progress ini.
- [ ] Belum dijalankan. Risiko: nama fitur `android-native-activity` di eframe 0.37, `target_sdk_version = 34` mungkin tidak terpasang di runner, API `eframe::App::ui` mengikuti app Windows, `cargo apk build` mencari `ANDROID_HOME`/NDK dari env yang diisi di langkah "Point the tools".
- [ ] Minta user cek: repo baru -> salin `base-src.zip` + `seven.patch` -> push -> lihat dua job; kirim error log bila `shell-apk` merah; pasang APK dari artifact `Seven-android-shell` di HP.

### Sesi A2 (3 Des 2026): tahap 1 terbukti, perbaikan port-check
- [x] **Tahap 1 BERHASIL:** APK `Seven-android-shell` (88,6 MB, debug) terpasang di HP user dan jalan (judul "Seven", tombol "Tap me" menghitung). Jadi `cargo-apk`, NDK runner, eframe 0.37 `android-native-activity` terbukti benar. Repo Android user: `sevenoct/SevenMusicAPK` (publik), workflow `build-android`.
- Hasil `check.log` pertama: `error: cannot specify two kinds of message-format arguments` (cargo-ndk sudah menambah `--message-format` sendiri) + peringatan `ANDROID_NDK_HOME` (30.0) != `ANDROID_NDK_ROOT` (27.3). Belum ada informasi tentang kode app.
- [x] `build.yml` port-check: hapus `--message-format short`, set `ANDROID_NDK_ROOT` = `ANDROID_NDK_HOME` = `ANDROID_NDK_LATEST_HOME`, ringkasan error memakai `grep -A1 '^error'`.
- [ ] Berikutnya: user menjalankan ulang, kirim `check.log` baru -> itu daftar error nyata untuk tahap 2 (`android.patch`).

### Sesi A3 (3 Des 2026): cargo-ndk dibuang
- Log kedua user masih `cannot specify two kinds of message-format arguments` walau `--message-format` sudah dihapus dari perintah: `cargo-ndk` versi di runner yang menambahkannya sendiri (atau bentrok dengan env). Diganti `cargo check --target aarch64-linux-android --bin bitchord` biasa, `CC/CXX/AR/LINKER` menunjuk toolchain NDK `$ANDROID_NDK_LATEST_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang`. Baris pertama `check.log` sekarang `check-script: plain cargo (no cargo-ndk)...` sebagai penanda versi workflow.
- [ ] Belum dijalankan. Berikutnya: user kirim `check.log` baru.

### Sesi A4 (3 Des 2026): android.patch pertama (Cargo.toml saja)
- `check.log` BELUM dikirim; zip repo hanya berisi isi A3 (build.yml tidak berubah, jadi tidak dikirim ulang). Workflow A3 (tanpa cargo-ndk) belum terbukti jalan.
- [x] `android.patch` baru, hanya mengubah `Cargo.toml` (diuji `git apply` di atas base-src + seven.patch, tanpa kompilasi):
  - `eframe`: buang `wayland`/`x11`, tambah `android-native-activity`. `wgpu`: buang `metal`.
  - TLS: `reqwest` -> `rustls-tls-webpki-roots` (buang `default-tls` dan `rustls-tls-native-roots`); `tokio-tungstenite` -> `rustls-tls-webpki-roots` (buang `native-tls`). Alasan: tidak ada OpenSSL di Android. Perlu dicek: nama fitur ini di tokio-tungstenite 0.30, dan provider crypto rustls (ring vs aws-lc).
  - `tray-icon` kini `not(any(linux, android))`. `discord-rich-presence`, `souvlaki`, `tao`, `wry`, `rfd` dipindah ke `cfg(not(target_os = "android"))`: sengaja, supaya compiler menunjuk semua pemakaian yang perlu versi Android (unresolved import/crate).
  - Tambah dependensi Android: `winit` (`android-native-activity`), `android_logger`.
  - `Cargo.lock` dari base akan berubah (workflow tidak memakai `--locked`).
- Belum disentuh: `[lib]`/`android_main`, gating `cfg` di kode, `keyring` (tidak ada target Android, `vault.rs` akan error), jalur data `directories`.
- [ ] Berikutnya: user push, jalankan, kirim `check.log`. Error yang muncul dikerjakan per kelompok (gating `cfg` modul desktop dulu, lalu `vault.rs`, jalur data, lalu entry point).

### Sesi A5 (3 Des 2026): log pertama diterima, ternyata basi
- User mengirim `check.log` (artifact `android-port-check-log`). Log itu masih dari workflow lama (cargo-ndk, baris pertama `Building arm64-v8a`, tanpa penanda `check-script`) dan TANPA `android.patch` (masih menarik `openssl-sys`). Satu-satunya error: `openssl-sys` gagal (OpenSSL tidak ada untuk Android). Belum ada informasi tentang kode app.
- Catatan: GitHub user sempat tidak menampilkan run baru setelah `android.patch` + `build.yml` dibuat lewat "Create new file" (isi diverifikasi sama persis dengan versi Claude).
- [x] `build.yml`: step unpack menulis `patch-status.txt` (`android.patch: APPLIED` atau `NOT FOUND`), dan `check.log` mencetaknya tepat di bawah baris `check-script`. Jadi tiap log jelas dibuat dengan versi workflow dan patch yang mana.
- [ ] Berikutnya: user menaruh `build.yml` baru, push, kirim `check.log` dari run TERBARU. Log valid bila baris 1 = `check-script: plain cargo...` dan baris 2 = `android.patch: APPLIED`.

### Sesi A6 (3 Des 2026): log valid pertama, error eframe/accesskit
- `check.log` valid pertama: `check-script: plain cargo` ada, `android.patch` terbukti terpasang (Cargo.lock menambah `android_logger`, `webpki-roots`; `openssl-sys` hilang). Baris `patch-status` belum ada karena `build.yml` yang jalan masih versi A3 (versi A5 belum di-commit user).
- Satu-satunya error: `eframe 0.37 compile_error!: accesskit feature is only available with android-game-activity`. Kode app tidak memakai `accesskit` langsung (hanya fitur di `Cargo.toml`).
- [x] `android.patch`: fitur `accesskit` dibuang dari eframe. Tetap `android-native-activity` (terbukti di shell tahap 1).
- [ ] Berikutnya: user ganti `android.patch` (dan `build.yml` versi A5 bila belum), push, kirim `check.log` baru. Karena crate dependensi belum sempat dikompil (eframe gagal duluan), error berikutnya kemungkinan dari crate C (rquickjs, opus, ring) lalu baru kode app.

### Sesi A7 (3 Des 2026): dua error dependensi
- `check.log` terbaru valid (`check-script` + `android.patch: APPLIED`; `build.yml` A5 sudah terpasang). Error:
  1. `eframe` masih `accesskit only with android-game-activity` -> `android.patch` yang terpasang kemungkinan versi A4 (belum yang tanpa `accesskit`). Versi A6+ sudah membuangnya. Verifikasi: `patch-status` kini mencetak baris `eframe`/`rquickjs` dari `Cargo.toml` hasil patch; baris eframe TIDAK boleh mengandung `accesskit`.
  2. `rquickjs-sys 0.14.0` tidak punya bindings untuk `aarch64-linux-android`.
- [x] `android.patch`: `rquickjs = { version = "0.14.0", features = ["bindgen"] }`.
- [x] `build.yml`: `BINDGEN_EXTRA_CLANG_ARGS_aarch64_linux_android` (sysroot + target NDK) di step check; `patch-status` mencetak baris eframe/rquickjs.
- [ ] Risiko: bindgen butuh libclang di runner (biasanya ada di ubuntu-latest). Bila gagal, error akan menyebut `libclang`; solusi: `apt install libclang-dev` atau set `LIBCLANG_PATH`.
- [ ] Berikutnya: user ganti `android.patch` + `build.yml`, push, kirim `check.log`.

### Sesi A8 (3 Des 2026): dependensi lolos, mulai gating kode app
- `check.log` valid (baris 3-4 membuktikan `eframe` tanpa `accesskit`, `rquickjs` dengan `bindgen`; `android.patch: APPLIED`). SEMUA crate dependensi lolos `cargo check` (rquickjs bindgen, rustls, eframe, rusty-opus, dst). Sisa: 43 error di kode app, semuanya "crate desktop tidak ada" (`tao`, `wry`, `souvlaki`, `rfd`, `discord_rich_presence`, `tray_icon`). Rustc berhenti di fase name-resolution, jadi error tipe/cfg (mis. `main.rs`, `bitperfect.rs`, `windows::`, `keyring`) baru muncul setelah ini.
- [x] `android.patch` sekarang berisi modul pengganti di `src/android/` (dipilih lewat `#[cfg_attr(target_os = "android", path = "android/X.rs")] mod X;` di `main.rs`; file desktop tidak disentuh):
  - `login.rs`, `turnstile.rs`: stub; `spawn` langsung memanggil `done(Outcome::Failed("Sign-in is not available on Android yet"))`, `obtain` -> error. (WebView asli = tahap 3.)
  - `media.rs`: stub + enum `MediaControlEvent` sendiri (Play/Pause/Stop/Toggle/Next/Previous); `Media::new` -> `None`. `ui/mod.rs` dan `ui/responses.rs` kini `use crate::media::MediaControlEvent`.
  - `discord.rs`: tipe `Presence/Prefs/ActivityKind` tetap, `Discord::spawn()` -> `None`.
  - `tray.rs`: `Tray::new` selalu `Err`; `Cmd` hanya `Show`/`Quit`; memakai `tray/window.rs` asli lewat `#[path]`.
  - `filedialog.rs`: pengganti `rfd::FileDialog` (semua dialog balas "tidak ada pilihan"); 5 pemanggil (`downloads.rs`, `ui/account.rs`, `ui/fx.rs`, `ui/lyrics_share.rs`, `ui/pages.rs`) diganti ke `crate::filedialog::FileDialog`. `[u8]`-errors di `lyrics_share.rs` adalah efek samping `rfd`, hilang dengan ini.
  - `proxy.rs`: `webview()` diberi `#[cfg(not(target_os = "android"))]`.
- [ ] Belum dikompil. Kemungkinan error berikutnya: `main.rs` (cfg `not(linux)` memilih `OnceLock`/tray), `windows::` di modul Windows-only, `vault.rs` (`keyring`), `directories`, `libc`, `bitperfect.rs`, `ui/integrations.rs` (`Tray::available`).
- [ ] Berikutnya: user ganti `android.patch`, push, kirim `check.log`.

### Sesi A9 (3 Des 2026): cargo check lolos, entry point + APK app asli
- `check.log` valid terbaru (baris 1-4 benar, `android.patch: APPLIED`): `cargo check --target aarch64-linux-android --bin bitchord` SELESAI tanpa error (hanya ~191 warning: deprecated `egui::Id::new`, dead code dari stub). Jadi seluruh app lolos tipe-cek untuk Android. Ini BELUM berarti jalan: tidak ada linking, dan belum ada `android_main`.
- [x] `android.patch` ditulis ulang (diuji `git apply` di atas base-src + seven.patch):
  - `Cargo.toml`: `autobins = false`, `[lib] name="bitchord" path="src/main.rs" crate-type=["cdylib"]`, `[profile.dev] opt-level=2, debug=false`, `[package.metadata.android]` (package `my.sevenboy.seven`, target aarch64, min SDK 26, target SDK 34, label Seven, izin `INTERNET` + `ACCESS_NETWORK_STATE`).
  - `main.rs`: `fn main()` kini hanya non-Android dan memanggil `run()`; `fn run(android_app)` berisi isi main lama. `android_main(app)`: `android_logger::init_once`, ambil `internal_data_path`/`external_data_path`, simpan ke `ANDROID_DATA`, panic hook menulis `seven-crash.txt` ke folder eksternal (`Android/data/my.sevenboy.seven/files/`), lalu `run(app)`. Di Android: `init_logging` dilewati (`LOG_FIXED=true`), renderer dipaksa OpenGL (Glow), `NativeOptions.android_app = Some(app)`, `data_dir()` memakai `ANDROID_DATA` (tanpa `portable_dir`/`directories`), `windows_subsystem` hanya di Windows.
  - `downloads.rs`: `music_dir()` Android = `data_dir()/Music` (`directories::UserDirs` tidak ada di Android).
- [x] `build.yml`: port-check pakai `--lib`; job baru `app-apk`.
- Risiko runtime yang diketahui (belum dicek): (1) dua provider crypto rustls (ring dari reqwest vs aws-lc dari tokio-tungstenite) bisa panic "no process-level CryptoProvider" saat websocket/jam; (2) `cpal`/`oboe` audio belum diuji; (3) layout masih desktop (jendela landscape besar) -> tahap 5; (4) `ytdlp.rs`/`Command` tidak ada di Android; (5) `[lib]` dan `src/main.rs` yang sama dengan `fn main` non-Android hanya jadi dead code, wajar.
- Risiko build: nama API `internal_data_path`/`external_data_path` (android-activity 0.6 via winit 0.30), `cargo apk build` mungkin gagal di linking (simbol Windows/desktop, `libc`), `bindgen` env di job `app-apk`, ukuran APK besar.
- [ ] Berikutnya: user ganti `android.patch` + `build.yml` (+ progress ini) di repo, push, buka job `app-apk`. Bila hijau: uninstall shell, pasang APK `Seven-android-app`, lapor apa yang tampil (crash? layar hitam? UI desktop?) dan kirim `seven-crash.txt` bila ada. Bila merah: kirim artifact `android-app-build-log`.

### Sesi A10 (3 Des 2026): APK jalan, perbaikan ikon/nama/safe area/rail/skala
- Laporan user (+5 screenshot, HP ~360dp lebar, 720px): app BERHASIL masuk dan tampil (Settings portrait, Home landscape, Now Playing, lirik karaoke). Masalah: (1) nama "bitchord" bukan Seven Music; (2) ikon belum logo Seven; (3) UI belum portrait, landscape belum sempurna; (4) rail kiri: ditekan bisa tapi pill kembali ke posisi semula.
- Pengamatan dari screenshot: konten digambar DI BAWAH status bar (jam menimpa panah `<` `>`), di landscape ada strip hitam kiri (notch); portrait: kartu Settings terpotong di kanan, "Sign in with Google" dan chip statistik menumpuk, player bar menimpa konten (lebar logis hanya ~360pt, desain desktop min 760); landscape: tinggi 360pt < MIN 480 jadi hero terpotong player.
- [x] Penyebab rail (tebakan kuat dari kode `tabbar.rs::bar`): tap dibuka lewat `pointer.latest_pos()`, yang `None` sesaat setelah jari diangkat di layar sentuh, jadi `open()` tidak pernah dipanggil dan pill kembali ke tab "lit" lama. Diganti `resp.interact_pointer_pos().or(pointer)`.
- [x] Nama: `label = "Seven Music"`; APK diberi nama file `SevenMusic.apk`. (Bila launcher masih menampilkan "bitchord", activity label perlu diset eksplisit.)
- [x] Ikon: `resources = "res"` + `icon = "@mipmap/ic_launcher"` di `Cargo.toml`; workflow membuat adaptive icon dari `icon.png` (latar hitam, note putih 52%).
- [x] Safe area + skala: modul baru `src/android/layout.rs` (dimuat di `main.rs` lewat `#[path]`, dipanggil dari `ui::App::raw_input_hook`): mengukur inset bar sistem/notch lewat JNI (`getRootWindowInsets`, dependensi `jni = "0.21"`, tiap 500 ms) lalu mengecilkan `raw.screen_rect`; mengatur `zoom_factor`: landscape = tinggi_dp/480 (min 0,75), portrait = 0,75. Portrait BELUM benar-benar responsif: ini hanya mengecilkan desain desktop.
- Belum dikompil. Risiko build: API `vm_as_ptr`/`activity_as_ptr` (android-activity 0.6), tanda tangan fungsi `jni` 0.21, `resources`/`icon` di metadata cargo-apk, Pillow di runner.
- [ ] Berikutnya (tergantung hasil): bila portrait masih rusak, kerjakan layout responsif per halaman (tahap 5 dimajukan): rail jadi tab bar bawah, satu kolom, player bar mini; mulai dari Home, Settings, Search, Library, Now Playing. Minta screenshot tiap halaman.
- [ ] User: ganti `android.patch`, `build.yml`, `progress-android.md`, tambahkan `icon.png` ke ROOT repo (di samping `seven.patch`), push, kirim screenshot/log baru.

### Sesi A11 (3 Des 2026): build A10 hijau, hanya langkah penamaan APK yang gagal
- Log run terbaru (job `app-apk`): `cargo apk build` SUKSES dengan patch A10 (0 error; `layout.rs`/jni terkompil, mipmap ikon masuk APK: `res/mipmap-*-v4/ic_launcher*.png`). Jadi API JNI/android-activity, `resources`, `icon`, dan Pillow terbukti benar di build. `port-check` juga 0 error.
- Yang gagal: langkah "Name the APK": `cp src/target/debug/apk/*.apk SevenMusic.apk` -> `cp: target 'SevenMusic.apk': No such file` (glob cocok >1 file, kemungkinan sisa cache). Karena itu artifact `Seven-Music-android` TIDAK terunggah; hanya `android-app-build-log`.
- [x] `build.yml`: `ls -la` folder apk lalu `cp "$(ls -t .../*.apk | head -n 1)" SevenMusic.apk`.
- Belum terbukti di HP: ikon, nama launcher, safe area, skala, perbaikan rail (APK belum bisa diunduh).
- [ ] Berikutnya: user ganti `build.yml`, push, unduh artifact `Seven-Music-android`, uninstall lama, pasang, kirim screenshot (Home, Settings, Search, Library, Now Playing; portrait + landscape).

### Sesi A12 (3 Des 2026): layout portrait Android, back sistem, login Google, bug landscape
- Laporan user (+ screenshot referensi, 2 rekaman layar): (1) portrait: rail kiri harus jadi tab bar di bawah mini player (seperti referensi), Home disusun ulang seperti app Android dengan carousel referensi; landscape tetap seperti PC tanpa bug; (2) tombol lirik di Now Playing memunculkan kotak merah + tulisan; (3) landscape glitch; (4) hapus panah kiri/kanan di pojok kiri atas, Back pakai gesture/navigasi bawaan HP; (5) login Google gagal "Couldn't open the sign-in window" (itu stub A8).
- Diagnosis dari rekaman: kotak merah = peringatan debug egui "First use of widget ID" / "Second use of widget ID" (APK debug, `debug_assertions` aktif); tombol "..." di header Now Playing memakai ID ganda (ID-nya belum dicari, hanya disembunyikan). Landscape glitch = BUG A10 di `layout.rs`: `dp = rect.size() / zoom` terbalik (harusnya `* zoom`), zoom berosilasi antara 0,75 dan 1,0 tiap frame.
- [x] `Cargo.toml`: `[profile.dev] debug-assertions = false, overflow-checks = false` (kotak merah hilang; tidak ada panic overflow).
- [x] `android/layout.rs`: rumus dp diperbaiki; `portrait()` (tinggi > lebar), skala portrait 0,9, landscape = tinggi_dp/480 (0,75..1,0), hysteresis 0,01; `minimize()` (moveTaskToBack via JNI); `app()`, `raw()`, `insets()` untuk login.
- [x] Portrait (`layout::portrait()`): `tabbar::bottom` (pill kaca di bawah, 4 tab; tab ke-4 = logo Seven -> Settings, persis referensi), `shell::compact_player` (pill di atas tab bar: sampul, judul, artis, play/pause, next, garis progres; tap pill buka Now Playing), `bar_height()` = 136, drawer queue/lyrics tidak dipakai, tanpa margin kiri rail. `hero::compact`: carousel full-bleed (sampul memenuhi lebar, memudar ke latar, "Continue"/judul/tombol Play, titik slide, swipe kiri/kanan + otomatis, tap buka); logo Seven kiri atas, avatar kanan atas (dari `profile_button`). `pages.rs`: Home portrait = carousel + rak (tanpa "Jump back in"), ukuran tile ~2,5 kartu per layar, margin kanan 14, ruang bawah mengikuti `bar_height()`.
- [x] Landscape: tetap layout desktop (rail kiri, player bar lebar), margin atas 16 (panah dihapus), rail mulai dari y=16.
- [x] Panah Back/Forward dihapus (`shell::top_bar`). Back sistem: `App::android_back` dari `raw_input_hook` (event `egui::Key::BrowserBack`, logical atau physical): tutup WebView login -> tutup queue/lirik -> tutup Now Playing / mundur halaman -> di layar pertama `minimize()`.
- [x] Login Google/Spotify: `android/login.rs` ditulis ulang: WebView asli lewat JNI di atas app (dibuat lewat `AndroidApp::run_on_java_main_thread`), UA Chrome biasa (Google menolak UA WebView), `WebViewClient` polos, cookie dibaca dari `CookieManager` tiap 400 ms sampai `SAPISID` (Google, header cookie utuh) atau `sp_dc` (Spotify, nilainya) ada dua kali berturut-turut; Back = batal; cookie WebView dihapus sesudahnya.
- Belum dikompil. Risiko build: (1) `AndroidApp::run_on_java_main_thread` (android-activity 0.6; diberi `Box::new(closure)` supaya cocok dengan dua kemungkinan tanda tangan) bila tidak ada -> error di `login.rs`/`layout.rs`; (2) `egui::Key::BrowserBack`; (3) tanda tangan JNI/`jni` 0.21 di `login.rs`; (4) `hero.rs::compact` memakai `ui.set_clip_rect`.
- Risiko runtime: (1) winit mungkin memetakan tombol Back ke `NamedKey::GoBack` (tidak dikenal egui) -> Back tidak bereaksi; bila begitu, kirim kabar, ganti ke jalur JNI/key lain; (2) Google bisa tetap memblokir login di dalam WebView ("This browser or app may not be secure") walau UA diganti; fallback yang mungkin: tempel cookie manual; (3) halaman selain Home (Search, Library, Settings, album) masih layout desktop pada lebar ~400pt: mungkin ada yang terpotong, minta screenshot per halaman; (4) ID ganda di header Now Playing belum dicari.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml tidak berubah), push, pasang APK baru, kirim screenshot portrait (Home, Search, Library, Settings, Now Playing) + landscape, dan hasil tes Back + login Google.

### Sesi A13 (3 Des 2026): edge-to-edge, ukuran Android
- Laporan user (+2 screenshot): bar hitam di atas (status bar) dan bawah (navigasi) di layar lirik; mau app tembus di belakang status bar seperti referensi, tanpa bar hitam di bawah, dan ukuran tab bar + player disesuaikan Android.
- Penyebab: A10 mengecilkan `screen_rect` sebesar inset bar sistem, dan background hanya digambar di `content_rect`, jadi strip bar tidak tergambar (hitam).
- [x] Tata letak tetap di dalam area aman (tidak ada yang tertimpa status bar), tapi latar sekarang "bleed": `layout::bleed(ctx, rect)` / `layout::inset_pts(ctx)` memperbesar rect ke seluruh jendela. Dipakai oleh `shell::background` (kini memakai `ctx.layer_painter`, clip seluruh jendela) dan backdrop Now Playing (`nowplaying.rs`, termasuk scrim, cover fullbleed, gradient, clock mode). Carousel Home portrait (`hero::compact`) naik ke belakang status bar; logo Seven tetap di bawah status bar.
- [x] Ukuran Android: skala portrait 1,0 (dp asli); pill tab bar dan player 58 dp, jarak sisi 20 dp, antar-pill 10 dp, 8 dp di atas bar navigasi (`COMPACT_STACK` = 144); sampul player 44, judul 15, artis 13.
- Risiko: shape di luar `screen_rect` (area bar) diasumsikan tetap digambar (egui tidak memotong ke screen_rect; GL scissor = ukuran jendela). Bila strip bar masih hitam, kirim screenshot. Dengan skala 1,0 halaman non-Home makin sempit (~360 dp): kirim screenshot Search/Library/Settings/album.
- [ ] User: ganti `android.patch` + `progress-android.md`, push, kirim screenshot lagi.

### Sesi A14 (3 Des 2026): perbaikan error E0308 di nowplaying.rs
- Log run terbaru: `port-check` dan `app-apk` sama-sama gagal dengan satu error: `src/ui/nowplaying.rs:124 mismatched types: expected Rect, found &Background` (`bg.paint(&painter, bg, ...)`).
- Penyebab: A13 menamai rect backdrop `let bg = layout::bleed(ctx, rect)`, tetapi cabang `else if let Some(bg) = app.bg.as_ref()` (objek `Background`) menimpa nama itu, jadi argumen rect ikut menjadi `&Background`.
- [x] `android.patch`: binding `Background` diganti `art_bg` (`art_bg.paint(&painter, bg, ...)`), `bg` tetap rect. Dibuat ulang lewat `git diff` dan diuji `git apply` di atas base-src + seven.patch (21 file, sama seperti sebelumnya). Belum dikompil di sini.
- Risiko: rustc berhenti di satu error tipe, jadi error borrowck/tipe lain di fungsi berikutnya mungkin baru muncul setelah ini.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml tidak berubah), push, kirim log bila masih merah.

### Sesi A15 (3 Des 2026): layout phone untuk Now Playing, Settings, fade Home
- Laporan user (+3 screenshot, 1 rekaman referensi gaya Apple Music): (1) landscape Now Playing: tombol menumpuk (prev/play/next menimpa judul, pill output menimpa volume) karena tinggi aman ~430 pt < desain 480; (2) Now Playing portrait/landscape ada bar hitam atas/bawah (itu build sebelum A13 yang tidak terkompil karena E0308); (3) fade atas Home tidak sampai ke tepi atas; (4) Settings: teks terpotong/tertimpa kontrol, tombol menumpuk; (5) portrait Now Playing diminta seperti rekaman: sampul penuh atas yang memudar, judul + hati + titik tiga, seek, transport besar, volume, baris tombol bawah (shuffle, lirik, queue, repeat); mode lirik = header kecil + lirik.
- [x] File baru `src/ui/nowplaying/phone.rs` (`mod phone;` di `nowplaying.rs`, dipanggil dari awal `body()` bila tidak ada Automix hold; desktop tidak tersentuh):
  - Portrait: sampul full-bleed dari tepi atas jendela, memudar di bawah (24 strip dengan alpha berbeda lewat `paint_cover_fill`), bayangan tipis di belakang status bar, handle di atas (tap atau geser ke bawah menutup, Back sistem tetap jalan), judul 22/artis 17 dengan hati (`Action::Like`) + menu `options_menu`, seek 6-10 dp dengan waktu elapsed/-remaining, transport (prev 44, play/pause 60, next 44, spinner saat buffering), `volume_bar`, baris bawah 4 tombol. Mode Lyrics/Up next: sleeve 52 + judul kecil jadi header, panel `lyrics_panel` / `queue_list` di bawahnya.
  - Landscape (tinggi ~430 pt): sampul persegi di kiri (tombol X di atasnya), kolom kanan: judul + hati + menu di atas, panel lirik/queue di tengah (volume bila panel tertutup), seek, transport, baris tombol bawah. Tidak ada pill output/Sing/clock desktop di Android.
- [x] `pages.rs` `setting_row`/`open_row` (portrait): judul dan deskripsi membungkus (sampai 3 dan 8 baris, tidak dipotong), kontrol sempit (switch, <=76 pt) tetap di kanan, kontrol lebar (dropdown, slider, tombol) pindah ke baris sendiri di bawah teks. Lebar kontrol diingat per judul di `ctx.data` (frame pertama selalu bertumpuk, lalu menyesuaikan sendiri).
- [x] `fx.rs::scrim` (fade "Home" yang diam di atas) kini mulai dari tepi atas jendela (`- inset atas`), bukan dari bawah status bar: itu penyebab garis terang di strip status bar pada screenshot. `hero.rs::compact`: kartu carousel naik sampai tepi atas jendela walau halaman punya margin di atasnya; bayangan atas 130 pt, alpha 170.
- Belum dikompil. Risiko build: `let x0: f32;` dengan inisialisasi di tiap cabang, `Sense::drag()`/`drag_stopped()` egui 0.37, `get_temp_mut_or_default`, `known.is_none_or`, akses `super::*` (impor privat nowplaying) dari `phone.rs`, `shell::queue_list` dan `seek_pointer` visibility. Risiko tampilan: strip fade sampul bisa terlihat berpita bila backdrop sangat terang; Settings baris pertama bertumpuk 1 frame; layout sampul landscape belum dicoba di layar nyata.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml tidak berubah), push, pasang, kirim screenshot Now Playing (art + lyrics + up next, portrait + landscape), Settings, Home atas.

### Sesi A16 (3 Des 2026): header playlist portrait, ukuran cover, onboarding, login Google, sesi media
- Laporan user (+2 screenshot: playlist portrait dengan judul tertulis vertikal satu huruf per baris; onboarding terlalu besar): (1) perbaiki ukuran cover di playlist, Home, dll; (2) login Google hanya loading berputar; (3) app harus terdeteksi sebagai app musik (kartu media/notifikasi/dynamic bar saat diputar di latar belakang); (4) onboarding berantakan dan kebesaran; semua yang kebesaran disesuaikan untuk Android.
- [x] Penyebab playlist: `collection`/`apple_collection`/playlist lokal memakai sampul 300 pt tetap + `horizontal_top` (sampul di kiri, teks di kanan), jadi di lebar ~360 dp kolom teks tinggal sisa kecil dan judul membungkus per huruf. Sekarang `pages.rs`: `cover_side`/`cover_slot`/`header_row`/`header_metrics`: di portrait sampul di tengah atas (74% lebar, 140..260), teks di bawahnya selebar penuh, judul 28 (desktop tetap 42, sampul 300). Skeleton loading memakai `cover_side`.
- [x] `grid_shape` (Library, Search, halaman artis, dll): portrait = 2 kolom sama lebar yang mengisi lebar (1 kolom untuk video), jarak 14. Sebelumnya tile ~2,5 per layar dan kolom kanan kosong. Rak Home tetap 2,5 tile (peek).
- [x] Onboarding (`onboarding.rs`): kartu hampir selebar jendela di HP (lebar < 560), margin dalam 24x28; "Seven" otomatis mengecil agar muat kolom (maks 0,62x di HP), logo maks 84, judul 26, teks bawah 22; "Click anywhere" jadi "Tap anywhere"; baris tombol profil membungkus; teks "your own computer" jadi "your own device".
- [x] Login Google (`android/login.rs`): UA palsu Chrome DIHAPUS (UA bawaan WebView dipakai, tidak cocok dengan client hints jadi halaman Google berputar terus) + URL login gaya aplikasi YT Music lain (`ltmpl=music ... signin?action_handle_signin=true`) + zoom WebView aktif. Tebakan, belum terbukti: bila masih berputar, kirim screenshot layar login dan `adb logcat` bila ada.
- [x] Sesi media Android (tahap 4a): `android/media.rs` ditulis ulang (bukan stub lagi). Kelas Java `MediaBridge.java` (ROOT repo, BARU) dibangun workflow jadi `src/android-assets/media.dex` (javac + d8, step baru di job `app-apk`), masuk APK lewat `assets = "android-assets"` di `Cargo.toml`, dimuat saat jalan dengan `InMemoryDexClassLoader` lewat JNI (tanpa ubah manifest). Isi: `MediaSession` (judul, artis, album, durasi, sampul, posisi), notifikasi `MediaStyle` (channel `seven_playback`, tombol prev/play-pause/next lewat receiver dinamis), izin `POST_NOTIFICATIONS` (manifest + diminta saat start, Android 13+). Tombol dipoll tiap 150 ms oleh thread `media-buttons`. Sampul selalu diunduh sebagai file (`by_url = false` di `playback.rs`); posisi dikirim lewat `Media::set_position` di `run_logic`.
- Tombol saat tidak ada frame digambar (`layout::drawing()` false): Play/Pause langsung ke `AudioHandle` (`media::set_audio` dipanggil dari `main.rs`), event tetap diantre.
- BELUM ADA (jujur): (1) foreground service: tanpa itu Android bisa mematikan/membekukan proses di latar belakang; butuh deklarasi `<service>` di manifest (cargo-apk tidak mendukungnya) jadi perlu pasca-proses APK/manifest; (2) logika app (`run_logic`: lagu berikutnya otomatis, tombol Next/Previous, antrean) berhenti ketika eframe membuang jendela di background, jadi lagu berikutnya TIDAK otomatis jalan dan Next/Previous baru bekerja setelah app dibuka lagi; perbaikan sebenarnya = pindahkan logika antrean ke thread di luar UI (tahap 4b); (3) audio focus; (4) seek dari kartu media.
- Risiko build: `static AUDIO: OnceLock<AudioHandle>` butuh `AudioHandle: Sync`; API jni 0.21 (`new_byte_array`, `as_obj`); step `javac --release 8`/`d8` di runner (path `build-tools/*/d8`); Java: `Notification.MediaStyle`, `registerReceiver(..., RECEIVER_NOT_EXPORTED)` (API 33, di-guard). Risiko runtime: kelas dari dex memori memanggil `new MediaSession` di main thread lewat `run_on_java_main_thread`; bila log memuat `media session unavailable: ...` kirim barisnya.
- Belum dikompil di sini (sandbox tanpa cargo/javac/Android SDK). `android.patch` dibuat ulang lewat `git diff` dan diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch`, `build.yml`, `progress-android.md`; TAMBAHKAN `MediaBridge.java` ke ROOT repo (di samping `icon.png`); push; pasang APK; kirim screenshot playlist/Home/Search/Library portrait, onboarding (hapus data app agar muncul lagi), hasil login Google, dan apakah kartu media muncul saat diputar lalu app dikecilkan (izinkan notifikasi bila diminta).

### Sesi A17 (3 Des 2026): fade atas Home sampai ujung status bar
- Laporan user (+screenshot Home portrait): bayangan hitam di belakang tulisan "Home" terpotong di bawah status bar (status bar tanpa bayangan, bayangan mulai di garis bawahnya); harus mentok ke ujung atas layar. User juga menanyakan apakah app sudah full tanpa bar di status bar, bawah, dan Now Playing.
- Penyebab: A15 memperbesar rect `fx::scrim` ke atas, tapi masih digambar dengan `ui.painter().with_clip_rect(r)`; painter ui sudah dipotong ke area halaman (di bawah status bar) dan `with_clip_rect` hanya memotong lebih kecil. 
- [x] `fx.rs::scrim`: pakai `ctx.layer_painter(ui.layer_id()).with_clip_rect(r)` (clip seluruh jendela, sama seperti `shell::background`/`cover_wash`). Hanya itu yang berubah.
- Belum dikompil. Risiko: bila `layer_painter` di egui 0.37 ternyata ber-clip ke `screen_rect` (yang sudah dikecilkan), fade masih terpotong; kirim screenshot.
- Status "full": latar, carousel Home, dan backdrop Now Playing sudah dibuat tembus ke belakang status bar (A13/A15); strip gelap di bawah pill tab bar di screenshot adalah area gestur, di situ yang tergambar latar app (hitam), isi list berhenti di tepinya. Belum diverifikasi di HP selain lewat screenshot.
- [ ] User: ganti `android.patch` + `progress-android.md`, push, kirim screenshot lagi.

### Sesi A18 (3 Des 2026): log run A16/A17
- `port-check`: 0 error (kode Rust A16/A17 lolos `cargo check`). `app-apk`: gagal di `cargo apk build`: `asset directory .../src/android-assets does not exist`. Penyebab: step "Build the media session" di `build.yml` A16 salah masuk ke job `shell-apk` (penggantian teks mengenai kemunculan pertama) dan di sana gagal (`mine/MediaBridge.java` tidak ada: job itu tidak punya `path: mine`); job `app-apk` tidak punya step itu, jadi folder assets tidak ada.
- [x] `build.yml`: step dipindah ke `app-apk` (sebelum "Build the APK"), `shell-apk` kembali seperti semula; step menampilkan pesan jelas bila `MediaBridge.java` tidak ada di root repo.
- [ ] User: ganti `build.yml`, pastikan `MediaBridge.java` ada di ROOT repo (sejajar `icon.png`), push.

### Sesi A19 (3 Des 2026): login (Dialog), fade atas dihapus, edge-to-edge bawah/samping, lirik rata kiri
- Laporan user (+screenshot Now Playing): login Google masih berputar terus; fade atas dihapus total; bawah belum full (bar abu-abu + home bar) dan samping masih ada gap; lirik di player besar rata kiri; notifikasi/dynamic bar sudah muncul tapi prev/next tidak bekerja (hanya play/pause). Log A16/A17: `port-check` 0 error.
- [x] Login: PENYEBAB SEBENARNYA kemungkinan besar: `NativeActivity` menyerahkan surface jendela ke kode native, jadi View Java yang ditambah lewat `addContentView` (WebView) tidak pernah tergambar; app hanya menampilkan spinner tombol sign-in (`signing_in`) menunggu cookie. Sekarang WebView ada di `android.app.Dialog` (jendela sendiri, layar penuh, tema `Theme_DeviceDefault_NoActionBar`); Back menutup dialog dan `wait` mendeteksinya lewat `isShowing()` jadi Cancelled; `close()` memanggil `dismiss()`. UA bawaan WebView tetap dipakai (A16).
- [x] Fade atas dihapus untuk Android: `fx::scrim` (Home) return lebih awal, bayangan atas carousel `hero.rs` dihapus, bayangan status bar `nowplaying/phone.rs` dihapus.
- [x] Edge-to-edge (`layout.rs::edge_to_edge`, dipanggil dari `init` di main thread Java): bar status/navigasi transparan, `setNavigationBarContrastEnforced(false)` dan `setStatusBarContrastEnforced(false)` (API 29+, hilangkan scrim abu-abu di belakang home bar), `setDecorFitsSystemWindows(false)` (API 30+) atau flag `LAYOUT_*` (di bawahnya), `layoutInDisplayCutoutMode` = ALWAYS (30+) / SHORT_EDGES (28-29) untuk gap samping saat landscape. Tiap langkah dibungkus, kegagalan hanya di-log (`edge-to-edge: ...`).
- [x] Lirik Now Playing HP: `centered=false` di `phone.rs` (rata kiri).
- [ ] BELUM (jujur): prev/next dari notifikasi saat app di latar belakang. Penyebab: logika antrean (`run_logic`) hanya jalan saat eframe menggambar frame; di background eframe membuang jendelanya (`drop_window`), jadi event Next/Previous (sudah sampai ke Rust lewat `media-buttons`) menunggu sampai app dibuka. Play/Pause bekerja karena langsung ke `AudioHandle`. Perbaikan nyata = tahap 4b: jalankan `run_logic(ctx, now, false)` tanpa jendela (pola sudah ada di `tray/wayland.rs`: `context.run_logic` + `has_window=false`) dari timer, plus foreground service. Perlu keputusan/uji user.
- Belum dikompil. Risiko: `Dialog` memakai `Theme_DeviceDefault_NoActionBar` (field `android.R$style`), `set_field` pada `WindowManager$LayoutParams`.
- [ ] User: ganti `android.patch` + `progress-android.md` (+ `build.yml` A18 bila belum), push, tes login, bawah/samping, lirik; kirim screenshot/log bila masih bermasalah.

### Sesi A20 (3 Des 2026): paste di kolom teks
- Laporan user: kolom link playlist Spotify (dan kolom Search) tidak bisa ditahan lama dan opsi Paste tidak muncul.
- Penyebab: eframe di Android tidak punya clipboard sistem (hanya clipboard internal app, `Ctrl+V` tidak ada) dan tekan-tahan pada TextEdit tidak membuka apa pun.
- [x] `android/layout.rs`: `clipboard_text()` (JNI `ClipboardManager.getPrimaryClip().getItemAt(0).coerceToText`), `paste_popup(ctx)` dipanggil di awal `App::ui` (`ui/mod.rs`): tekan-tahan >0,45 dtk tanpa geser di dalam kolom teks yang fokus memunculkan gelembung "Paste" (di atas kolom, di bawahnya bila dekat tepi atas); tombol membaca clipboard, mengantre teks di `PASTE`, mengembalikan fokus ke kolom, dan `apply` (raw input hook) menyuntikkan `egui::Event::Paste` di awal frame berikutnya. Tap di luar menutup gelembung.
- BELUM: Copy/Cut/Select all dari gelembung, dan menyalin teks dari app ke clipboard sistem (output `copied_text` belum diteruskan).
- Belum dikompil. Risiko: `Context::read_response`, `Area::pivot`, `Frame::popup` di egui 0.37; tebakan bahwa fokus TextEdit sudah aktif saat tahan 0,45 dtk.
- [ ] User: ganti `android.patch` + `progress-android.md`, push, tes tahan lama di kolom Search/link Spotify.

### Sesi A21 (3 Des 2026): log A19/A20
- Log: `port-check` dan `app-apk` gagal dengan SATU error: `phone.rs:142: cannot find module shell` (di A19 aku salah menghapus `shell` dari `use` di `nowplaying/phone.rs`; `shell::queue_list` masih dipakai). Step `media.dex` di `app-apk` berhasil. Perbaikan: `use super::super::{fmt_time, fx, shell};` dikembalikan. Pelajaran: sebelum menghapus import, grep `shell::` DAN pemakaian tanpa awalan.
- [ ] User: ganti `android.patch`, push, kirim log lagi bila merah.

### Sesi A22 (3 Des 2026): layar penuh, bar sembunyi otomatis, next/prev di background, bayangan
- Laporan user (+3 screenshot, 2 video): login Google aman. Bawah masih ada strip hitam/ruang di semua layar (portrait dan landscape, juga player; di landscape juga kiri dan atas); next/prev dari dynamic bar/notifikasi tidak bekerja saat keluar app (hanya play/pause); status bar dan tombol (bar sistem) harus hilang sendiri saat tidak disentuh di player besar (video referensi: status bar dan home bar menghilang, latar player tetap penuh); logo dan avatar di atas beri bayangan di belakangnya, juga tulisan "Home" saat scroll.
- Analisis screenshot: pita hitam = persis ukuran inset (status 74 px, home bar 28 px, landscape kiri 74 / atas 42). `shell::background` sudah menggambar ke `bleed`, jadi yang hitam kemungkinan permukaan jendela tidak menutupi pita itu (atau bar sistem menggambar hitam). A19 hanya mengatur warna bar dan `setDecorFitsSystemWindows(false)`; jendela tidak diberi flag layout.
- [x] `layout.rs::edge_to_edge`: sekarang juga `clearFlags(TRANSLUCENT_STATUS|TRANSLUCENT_NAVIGATION)`, `addFlags(DRAWS_SYSTEM_BAR_BACKGROUNDS|LAYOUT_IN_SCREEN|LAYOUT_NO_LIMITS)` dan `setSystemUiVisibility(LAYOUT_STABLE|LAYOUT_HIDE_NAVIGATION|LAYOUT_FULLSCREEN)` di semua versi (bukan hanya <30). Tebakan terbaik; bila pita hitam masih ada, kirim screenshot + log `edge-to-edge:`.
- [x] Bar sistem sembunyi otomatis: `layout::idle_bars(ctx, np_open)` dipanggil di `App::ui`; pemain besar terbuka dan 4 dtk tanpa sentuhan = `IMMERSIVE_STICKY|HIDE_NAVIGATION|FULLSCREEN` (status bar dan home bar hilang); sentuhan berikutnya mengembalikannya. Layout bergeser sedikit saat inset berubah.
- [x] Next/Previous di background: `layout::headless` menjalankan thread `background-logic` yang memanggil `App::run_logic(ctx, now, false)` tiap 100 ms selama tidak ada frame digambar > 1,5 dtk (pola sama dengan tray Wayland). Frame dan tick tidak pernah tumpang tindih (`TICKING` dan penantian di `apply`). `main.rs` memberi thread itu pointer ke App yang di-Box eframe. Ini juga seharusnya membuat lagu berikutnya jalan otomatis di background.
- [x] Bayangan lembut (`widgets::soft_shadow`) di belakang: logo "7" di hero, avatar (`profile_button`), judul Home dan salam saat scroll, dan judul album/playlist yang menempel. Fade penuh lebar tetap dihapus.
- BELUM: foreground service. Tanpa itu Android masih bisa membekukan/mematikan proses beberapa menit di background (service harus dideklarasikan di manifest; cargo-apk tidak mendukungnya, butuh pasca-proses APK). Bila musik berhenti sendiri di background, itu penyebab utamanya.
- Risiko kompilasi/runtime: pointer ke `ui::App` lintas thread (`unsafe impl Send`), `run_logic` tanpa jendela dipanggil dari thread lain (state egui `Context` aman, tetapi bagian App yang tidak thread-safe hanya disentuh saat tidak ada frame), `Window.addFlags` dengan 0x80000000.
- [ ] User: ganti `android.patch` + `progress-android.md`, push; tes: (1) bawah/samping penuh? (2) player besar: bar hilang setelah ~4 dtk? (3) keluar app, tekan next/prev dari notifikasi/dynamic bar dan lihat apakah lagu ganti dan lagu berikutnya jalan sendiri; (4) bayangan logo/avatar/Home.

### Sesi A23 (3 Des 2026): paste memakai menu Android, scan device lokal
- Laporan user (+2 video): paste di kolom link Spotify tetap tidak muncul (tap tahan hanya memunculkan keyboard); minta metode paste bawaan Android; "Scan device" di Local menampilkan "No music found yet".
- Penyebab paste (A20): saat jari ditahan egui tidak menggambar frame (tak ada event), jadi tahan 0,45 dtk tidak pernah terdeteksi. [x] `paste_popup` meminta repaint tiap 80 ms selama kolom teks fokus dan jari ditekan.
- [x] Paste bawaan Android: `MediaBridge.java` (+ `showPaste(x,y)`, `takePaste()`): `android.widget.PopupMenu` ("Paste") ditambatkan ke View 1x1 di DecorView pada titik di bawah kolom; item dipilih = baca `ClipboardManager` di Java. Rust: `media::show_paste`/`take_paste` (poll 150 ms) → `layout::queue_paste` → `Event::Paste` + `request_focus` ke kolom terakhir. Bila bridge belum siap, gelembung egui "Paste" lama dipakai.
- Penyebab scan lokal: (1) crate `directories` tidak mengenal Android, jadi `audio_dir()`/`download_dir()` kosong dan hanya folder unduhan app yang dipindai; (2) izin baca audio tidak pernah diminta. [x] Android memindai `/storage/emulated/0/{Music,Download,Downloads,Documents,Audiobooks,Podcasts}`; `scan_device` memanggil `layout::audio_permission` (JNI `checkSelfPermission`/`requestPermissions`; `READ_MEDIA_AUDIO` di API 33+, `READ_EXTERNAL_STORAGE` di bawahnya), menunggu sampai 90 dtk jawaban user, lalu memindai. Izin ditambahkan ke manifest di `Cargo.toml`.
- Belum dikompil. Risiko: PopupMenu di View yang ditambah ke DecorView (jendela konten milik native, tetapi popup berjendela sendiri; posisi dalam piksel jendela); `new_object_array` JNI; file di luar folder media (mis. `.opus`/`.ogg` di Download) mungkin tak terbaca tanpa izin lain.
- [ ] User: ganti `android.patch`, `progress-android.md`, DAN `MediaBridge.java` (berubah!), push. Tes: tahan di kolom Search/link Spotify, lalu Local > Scan device (izinkan akses audio).

### Sesi A24 (3 Des 2026): inset atas/bawah, tombol player memudar, bayangan, statistik, cover lokal, notifikasi kecil
- Laporan user (+5 screenshot): "full" sudah beres, tapi UI atas terlalu ke atas (kolom Search, judul Settings, chip Library menimpa jam) dan UI bawah terlalu ke bawah (tab bar menempel home bar); di player besar mode calm tombol harus ikut memudar (sisa cover dan lirik); musik lokal tampil tapi tanpa cover; kartu statistik di Settings tak terbaca; ada garis-garis aneh di belakang bayangan avatar, logo, dan tulisan Home; notifikasi (toast, "You're offline", "You're back online") diperkecil lagi.
- Penyebab inset: A22 menambah flag jendela (`LAYOUT_NO_LIMITS`, `LAYOUT_HIDE_NAVIGATION`, `LAYOUT_FULLSCREEN`) supaya latar tembus ke belakang bar; dengan flag itu `getSystemWindowInset*` yang dibaca `layout.rs` jadi 0, jadi `screen_rect` tidak dikecilkan lagi. [x] `layout.rs::read` sekarang mengambil yang TERBESAR per sisi dari: system window insets, stable insets, `getInsetsIgnoringVisibility(systemBars|displayCutout)` (API 30+), `DisplayCutout.getSafeInset*` (API 28+); bila sisi atas masih 0 dipakai resource `status_bar_height`, bila sisi bawah masih 0 dan portrait dipakai `navigation_bar_height`. Efek samping bagus: ukuran inset tidak berubah saat bar disembunyikan otomatis (layout tidak bergeser lagi).
- [x] Mode calm di player besar HP (`nowplaying/phone.rs`): memakai `fx::calm` (3 dtk tanpa sentuhan, memudar 0,8 dtk, kembali 0,12 dtk setelah sentuhan). Yang memudar: handle atas, hati, menu titik tiga, garis seek + waktu, transport, volume, baris tombol bawah, tombol X (landscape). Tersisa: cover dan lirik. Mode lirik/antrean: judul + artis di header juga ikut memudar; mode sampul penuh: judul + artis tetap. Selama memudar (calm < 0,25) kontrol dinonaktifkan (`UiBuilder::disabled`), jadi sentuhan pertama hanya membangunkan, tidak menekan tombol. Waktunya (3 dtk) sejalan dengan bar sistem yang hilang di 4 dtk.
- [x] Garis aneh di bayangan: kemungkinan besar `egui::Shadow` (blur) rusak bila blur lebih lebar dari bentuknya (avatar 30 px dengan blur 24, tulisan "Home" setinggi ~20 px dengan blur 30): tessellator menggambar garis/busur sisa. `widgets::soft_shadow` ditulis ulang sebagai mesh 12 cincin (alpha turun halus dari tepi, sudut membulat, kekuatan puncak dikurangi untuk bentuk kecil); dipakai semua pemanggil (logo, avatar, judul Home, sampul album). `ambient_shadow` (halo berwarna) tidak disentuh.
- [x] Kartu statistik Settings (`pages.rs::settings_profile`): bila satu kartu < 118 pt (4 sejajar), dibuat 2 x 2; teks tidak lagi saling tumpuk.
- [x] Cover musik lokal: `downloads.rs` membaca gambar tersemat (symphonia `visuals()` untuk mp3/flac/ogg, `mp4ameta` `artwork()` untuk m4a), memotongnya jadi JPEG persegi 512 px di `data/local-covers/<id>.jpg` dan mengisi `thumbs` lagu dengan `file://...`. Lagu yang sudah terindeks (tanpa cover) diisi ulang oleh `fill_covers()` setelah scan; file tanpa gambar diberi penanda `.none` supaya tidak dibuka lagi. `images.rs` (Android saja): `HttpImages` dan `Textures` kini juga memuat `file://` (supaya ikut anggaran memori tekstur). `integrations.rs::fetch_media_cover` membaca file langsung untuk `file://` (kartu media/notifikasi). Bonus: logo album (`album_logo`, `file://`) seharusnya ikut tampil di Android.
- [x] Notifikasi lebih kecil: toast (`shell.rs`): font 12, titik 6, margin 12/15 x 7, sudut 16, tanpa bayangan, lebar maks 360, posisinya di atas pill player (portrait: `COMPACT_STACK` + 8). "You're offline": 250..340 lebar, 142 tinggi, judul 15, isi 12, tombol 32 tinggi, muncul 10 pt di bawah status bar (sebelumnya 54). "You're back online": 220..290 x 52, judul 14, isi 11.
- Belum dikompil di sini (sandbox tanpa cargo). `android.patch` dibuat ulang lewat `git diff` dan diuji `git apply` di atas base-src + seven.patch (hasil pohon identik). Risiko build: `jni` 0.21 pada `read` (closure `|env: &mut JNIEnv|`, `get_field`), `mp4ameta::Tag::artwork()` (bila tanda tangannya beda, error ada di `read_tags`), `symphonia::core::meta::{Visual, StandardVisualKey}`, `image::DynamicImage::resize_to_fill`, `egui::UiBuilder::disabled`. Risiko tampilan: bila inset masih 0, kirim screenshot + log `insets ignoring visibility`; kekuatan bayangan mungkin perlu disetel; bila cover lokal tetap kosong, cek log `local scan: covers added` dan apakah file ada di `Android/data/my.sevenboy.seven/files/local-covers/`.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, kirim screenshot: Search/Library/Settings (atas dan bawah), Now Playing lirik lalu diam 3-4 dtk, Local (cover), kartu statistik, bayangan Home, notifikasi offline.

### Sesi A25 (3 Des 2026): bayangan logo/avatar diganti fade atas
- Permintaan user (+screenshot referensi): hapus bayangan di belakang logo Home dan avatar; ganti dengan fade gelap di atas carousel seperti referensi (atas hampir hitam, memudar ke gambar).
- [x] `hero.rs::compact`: `soft_shadow` logo dihapus; ditambah fade 10 strip (smoothstep, alpha 0,96 -> 0) dari tepi atas jendela (di belakang status bar) sepanjang 120..190 pt (30% tinggi kartu), warna `shell::page_ground`. `fx.rs::profile_button`: bayangan avatar dihapus. Glow tulisan "Home" saat scroll (`text_shadow`) tidak diubah.
- Belum dikompil. [ ] User: ganti `android.patch` + `progress-android.md`, push, kirim screenshot Home.


### Sesi A26 (3 Des 2026): fullscreen sungguhan + fade atas tanpa garis
- Laporan user (+screenshot Home): setelah inset diperbaiki (A24, UI atas/bawah tidak lagi menempel bar) app tidak fullscreen lagi; fade atas (A25) jadi garis-garis. Mau: app fullscreen, UI atas tetap di tempatnya (tidak mentok), hanya fade yang ikut mentok ke atas layar.
- [x] PENYEBAB "tidak fullscreen": sejak A24 `screen_rect` benar-benar dikecilkan sebesar inset bar. `Context::layer_painter` ber-clip ke `content_rect` (yang kini ikut mengecil), jadi latar/wash/backdrop yang dilukis lewat `layer_painter(...)` terpotong di batas bar: strip hitam di status bar dan di bawah pill (sebelum A24 inset terbaca 0, jadi tidak terlihat). Juga area scroll halaman ber-clip ke area aman, jadi baris daftar berhenti di batas bar.
- [x] `android/layout.rs::window_painter(ctx, layer)`: painter layer dengan clip dibuka ke seluruh jendela (`bleed(content_rect)`). Dipakai di semua tempat yang tadinya `ctx.layer_painter(ui.layer_id())` untuk latar bleed: `shell::background`, `shell::cover_wash`, wash Home (`hero.rs`), `fx::scrim`, backdrop + video Now Playing (`nowplaying.rs`), `nowplaying/phone.rs`. Overlay lain (burst, swipe-nav, fx 664, mini) tidak disentuh.
- [x] `pages.rs::page`: area scroll halaman kini dibuat di `ui.scope_builder` setinggi jendela penuh (clip dibuka ke region itu): naik ke belakang status bar dan turun ke belakang bar gestur. Baris pertama tetap di tempat lama lewat spacer `top_ext` di awal isi, dan spacer akhir ditambah `bottom_ext`. Halaman dengan head di atas scroll (Search, Settings) tidak diperpanjang ke atas (head tidak ditimpa isi), hanya ke bawah. `pinned_head`, `profile_button`, `selection_bar` memakai rect `safe` (tanpa perpanjangan) jadi logo/avatar/judul "Home" tetap di bawah status bar, tidak mentok atas. Fade "di atas" halaman yang sudah discroll (Library/Downloads/Local/Transfer) kini solid di belakang status bar lalu memudar 28 pt.
- [x] Fade atas carousel Home (`hero.rs::compact`): garis-garis = 10 pita `vgradient` bertumpuk (tiap sambungan pita menampakkan garis tipis, jarak ~13 pt sama dengan depth/10). Diganti SATU mesh 24 titik warna (`shell::vgradient_stops`, fungsi baru) dengan kurva smoothstep, mulai dari tepi atas jendela, kedalaman 120..190 pt, alpha puncak 0,96 (tidak diubah).
- Belum dikompil di sini (sandbox tanpa cargo). `android.patch` dibuat ulang lewat `git diff`, diuji `git apply` di atas base-src + seven.patch, pohon hasil identik; kurung/kurawal seimbang. Risiko build: `Ui::scope_builder`/`UiBuilder::layout` (sudah dipakai di `mod.rs`), `Painter::set_clip_rect`, `egui::Mesh::colored_vertex`. Risiko tampilan: (1) bila strip hitam masih ada, kemungkinan eframe/glow membatasi scissor ke ukuran `screen_rect`; kirim screenshot; (2) animasi masuk halaman (`set_opacity`) kini diulang di dalam scope; (3) fade bawah halaman (`below`) kini berada di tepi bawah jendela, bukan di tepi area aman; (4) pita gestur di bawah pill kini menampilkan baris daftar yang lewat di belakangnya (tembus, seperti referensi).
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, kirim screenshot Home (atas dan bawah, juga setelah scroll), Library, Search, Settings, Now Playing.

### Sesi A27 (3 Des 2026): fade bawah, lirik calm, About portrait, landscape = player PC
- Laporan user (+3 screenshot): app hampir sempurna (fullscreen + fade atas OK). Minta: (1) fade bawah ikut mentok ke ujung layar seperti atas; (2) player besar saat calm: baris lirik yang akan datang lebih banyak seperti referensi (Apple Music: baris aktif dekat atas, banyak baris di bawahnya); (3) About Seven di portrait berantakan (teks terpotong kanan, kartu melebar keluar layar); (4) player besar landscape harus sama seperti PC, semua fitur ada.
- [x] Fade bawah/atas halaman (`pages.rs::page`): sebelumnya `ui.painter().with_clip_rect(r)` (terpotong ke area aman, jadi tidak sampai tepi). Kini `layout::window_painter(...).with_clip_rect(r)`, lebar penuh jendela, fade bawah = satu mesh 16 titik smoothstep, kedalaman `bottom_ext + 96` pt, alpha puncak 0,96, berujung SOLID di tepi bawah layar (di belakang bar gestur + pill player/tab). Fade "atas" halaman yang di-scroll juga memakai painter jendela.
- [x] Lirik calm (portrait): `phone.rs`: bila `fx::calm < 0.5` panel lirik/antrean melebar sampai dasar layar (`r.bottom() - 8`) alih-alih berhenti di atas seek bar. `nowplaying.rs::synced`: pada Surface::Player + portrait + calm < 0.5, `LyricStyle` di-clone dengan `anchor = 0.14` (baris aktif naik ke dekat atas; batas bawah clamp `target_ratio` = 0,1). Saat disentuh kembali ke tata letak normal. Landscape tidak diubah.
- [x] About Seven (`pages.rs::settings_credits`): penyebab = baris pill kontak (3 pill ~1000 px) lebih lebar dari kartu, jadi kartu + semua teks tengah ikut melebar keluar layar. Baris pill kini dipecah per baris sesuai lebar tersedia (greedy, tiap baris dipusatkan); baris yang muat tetap satu baris (desktop tak berubah).
- [x] Landscape = player PC: `nowplaying.rs::body`: `phone::show` hanya bila `layout::portrait()`; landscape memakai tata letak desktop penuh (sampul + panel lirik, tombol Sing, jam/clock mode, pill output, volume, dst). `layout.rs`: `MIN_SCALE` 0,75 -> 0,6 supaya tinggi logis landscape tetap >= 480 pt (zoom = tinggi_dp/480, ~0,68): inilah yang dulu membuat tombol menumpuk. Efek: Home/halaman lain di landscape juga sedikit lebih kecil. Tombol Mini player disembunyikan di Android (mode jendela desktop). Kode landscape di `phone.rs` kini tak terpakai (hanya warning dead code).
- Belum dikompil di sini (sandbox tanpa cargo). `android.patch` dibuat ulang lewat `git diff`, diuji `git apply` di atas base-src + seven.patch; kurung/kurawal seimbang. Risiko build: `LyricStyle: Clone` (ada), `let calm_style;` deklarasi tertunda, tipe `Vec<Vec<(&str,&str)>>` di About, `window_painter` di `pages.rs`.
- Risiko runtime: (1) player desktop di sentuh belum pernah diuji sejak A15: header memakai `titlebar::top_margin`, tombol memudar saat calm (sentuhan membangunkan); bila ada elemen yang menimpa/terpotong di landscape, kirim screenshot; (2) anchor lirik loncat saat calm berganti (layout dihitung ulang); (3) fade bawah juga menggelapkan teks di belakang pill saat masih ada konten di bawah (disengaja).
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, kirim screenshot: Home bawah, lirik calm portrait, About Seven portrait, player landscape (art + lirik + queue).

### Sesi A28 (3 Des 2026): player besar landscape tidak lagi menumpuk
- Laporan user (+screenshot landscape, 1600x720 px): di player besar landscape judul lagu tertimpa baris tombol (shuffle/prev/play/next/repeat sangat kecil), ikon volume menimpa waktu 0:34, pill "High/Default" menimpa seek bar.
- Penyebab (dari kode `nowplaying.rs::cover_column`, bukan dari skala): kolom sampul desktop butuh tinggi ~490 pt (sampul min 160 + ~330 pt baris di bawahnya), padahal di HP landscape tingginya hanya ~400 pt (zoom 0,67 -> tinggi logis 480, dikurangi header 44 + margin). `ty_new` (garis tengah transport) dibatasi `col.bottom() - 167`, jadi transport "naik" menimpa judul/seek, dan baris volume + output ikut naik. Sampul tidak bisa mengecil karena `art_side` punya lantai 160.
- [x] `nowplaying.rs`, HANYA Android (`col_room()` = 1.0 di desktop, jadi PC tidak berubah satu piksel): `col_room(tinggi_kolom)` = `((h - 330) / 200).clamp(0, 1)`; 1 = jarak desktop, 0 = paling rapat. `mixf(rapat, normal, k)` menginterpolasi tiap jarak vertikal secara halus:
  - `art_side`: cadangan tinggi 262..402, lantai sampul 96..160 (sampul boleh mengecil di layar pendek).
  - `cover_column`: jarak sampul-judul 14..22, judul-artis 24..26, garis seek 52..72 dari judul (area sentuh seek 22 pt, bukan 16), transport 98..120, baris volume 13..38 di bawah transport, pill output 60..94, tiga tombol (best part/bintang/menu) 96..140. Batas bawah `ty_new` 126..167. Susunan penuh (judul, artis, seek + waktu, badge kualitas, transport, volume, output, tombol lagu) tetap ada semua, hanya lebih rapat.
  - Lebar: di kolom pendek `w` (judul, seek, transport, volume) melebar sampai 80% kolom (maks 380 pt) alih-alih selebar sampul; `x0` = tengah sampul - w/2. Jarak antar tombol transport jadi ~60 pt (dulu ~20 pt, terlalu rapat untuk jari).
  - Ikon transport diberi lantai (tombol tengah >= 24 pt di layar paling pendek, 14 pt = nilai lama di layar tinggi), jadi tidak lagi mengecil mengikuti sampul.
- Angka perhitungan (tinggi kolom h -> sampul S): h=340 S~99; h=360 S~106; h=400 S~118; h=430 S~128; tumpukan di bawah sampul ~240-275 pt, jadi total <= h. Di h >= 530 hasilnya sama persis dengan versi lama.
- Tidak diubah: `layout.rs` (zoom landscape tetap tinggi_dp/480, MIN_SCALE 0,6), mode jam (`clock_body`), header, panel lirik, `phone.rs` (portrait).
- Belum dikompil di sini (sandbox tanpa cargo). `android.patch` dibuat ulang lewat `git diff`, diuji `git apply` di atas base-src + seven.patch (28 file, pohon hasil identik); kurung seimbang. Risiko build rendah (hanya aritmetika f32, dua fungsi baru `col_room`/`mixf`, `f32::min/max` berantai; tidak ada `clamp` dengan batas yang bisa terbalik).
- Risiko tampilan: (1) tinggi kolom nyata belum diukur: bila masih ada yang bersentuhan, kirim screenshot lagi (angka `330/200` di `col_room` dan konstanta `mixf` bisa disetel); (2) saat panel lirik dibuka/ditutup lebar `w` ikut meluncur bersama kolom (disengaja); (3) bila timer tidur aktif, pill hitung mundur berada di kanan pill output dan bisa dekat ke tombol bawah di layar paling pendek.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, kirim screenshot player landscape (sampul + lirik, lalu tutup panel lirik, lalu saat lagu punya badge kualitas).

### Sesi A29 (13 Des 2026): seven.patch Windows baru, updater Android, gradient playlist
- `seven.patch` diganti dengan yang baru dari repo Windows (18.8k -> 24.6k baris; base-src.zip tidak berubah). `android.patch` di-rebase di atas patch baru lewat merge 3 arah (cherry-pick di repo git): 15 konflik di fx.rs, offline.rs, onboarding.rs, pages.rs, shell.rs dan notes.rs diselesaikan; jumlah kurung `{}()[]` tiap file cocok dengan prediksi. TIDAK dikompil (sandbox tanpa cargo): cek hasil build/port-check.
- Yang ikut dari Windows (selain dynamic island): kontrol liquid glass (switch, tombol, menu, dialog, slider), onboarding baru (kartu kecil, bahasa, "I'm new / used before", pilihan outline), Settings berkelompok, Language (English/Indonesia, `i18n.rs`), Backup & restore (`backup.rs`), Weekly recap (`recap.rs`), glass clock, klik kanan -> menu lagu, Specular 26/27 default untuk install baru. Dynamic island tidak aktif di Android (`island.rs` hanya stub di luar Windows; grup dan tautan Settings-nya `cfg!(windows)`).
- Penyesuaian Android saat merge: fade atas (`top_fade`) tetap mati di Android; toast, kartu offline memakai ukuran HP + teks `i18n::t`; Home: `recap::banner` lalu carousel HP; onboarding Windows dipakai utuh, langkah Keyboard shortcuts dilewati di Android (pilihan "new" langsung ke Terms); `rfd::FileDialog/MessageDialog` di recap.rs dan backup (pages.rs) diganti `crate::filedialog::*` (stub `MessageDialog` ditambah di android/filedialog.rs). Karena picker file masih stub, Save backup / Choose backup file / Save image recap belum berfungsi di HP; restore memakai `app.restart` yang belum menyalakan ulang app di Android.
- [x] Gradient playlist/album penuh sampai status bar: `pages.rs::page_wash` memulai wash dari atas jendela (`layout::bleed(content_rect)`), bukan dari batas bawah status bar (sebelumnya strip hitam setinggi status bar).
- [x] Tombol liquid glass di player HP (`nowplaying/phone.rs`): tombol bintang dan tab lirik/antrean aktif memakai `widgets::glass_shape` (aktif saat Specular 26/27).
- Updater dalam aplikasi untuk Android sengaja DIMATIKAN TOTAL (keputusan user, 13 Des): `updatable()` tetap false di Android, jadi kartu/menu update tidak muncul dan tidak ada pengecekan ke GitHub. Semua kode updater yang sempat dibuat di sesi ini (update.rs, media.rs installApk, izin REQUEST_INSTALL_PACKAGES, keystore/rilis di build.yml) DIBUANG; `MediaBridge.java` dan `build.yml` kembali seperti semula. Update APK dilakukan manual dari artifact/release.
- [ ] Belum diuji di HP: gradient status bar dan tombol glass di player.

### Sesi A30 (13 Des 2026): onboarding, update dihapus total, tab bar seperti sidebar
- [x] Onboarding: dim (scrim) kini digambar dengan `layout::window_painter` + `bleed`, jadi menutup status bar juga. Sebelumnya dim berhenti di bawah status bar sehingga bagian atas halaman tampak lebih terang dengan tepi keras (laporan "fade atas kepotong saat onboarding"). Di luar onboarding tidak berubah.
- [x] Update dihapus total di Android (tampilan): catatan versi di kiri bawah sidebar (`update_note`, `check_pressed`) dihapus dari tabbar.rs; grup "Updates" dihapus dari Settings (daftar grup, mode pencarian, ikon, fungsi `settings_updates`); kartu "Updated to" tidak pernah muncul (`whats_new: None` di mod.rs). `updatable()` tetap false, jadi tidak ada pengecekan GitHub. Sisa kode update.rs/notes.rs tidak terpanggil (mati). Kartu "Restart to update" di `cards()` ikut mati karena `app.updater` selalu None.
- [x] Tab bar bawah (portrait) = sidebar yang direbahkan: pil kaca liquid yang sama (`glass_plate`, membengkak saat ditahan, tepi terang seperti lensa, tepi depan lebih cepat dari belakang), tab ke-4 memakai ikon Pengaturan (bukan logo Seven). Fungsi `tabbar::bottom_bar` ditulis ulang mengikuti `tabbar::bar`.
- [x] Pil bisa ditahan dan digeser bebas (bukan loncat per tab): selama jari menekan bar, pil mengikuti posisi jari secara kontinu (sumbu X di tab bar bawah, sumbu Y di sidebar landscape), tab terdekat menyala; saat dilepas pil mengendap di tab itu dan tab dibuka. Berlaku di `bar` (sidebar) dan `bottom_bar`.
- Catatan: belum dikompil/diuji di HP. Yang perlu dilihat: dim onboarding sampai ke tepi atas, tab bar bawah (ikon gear, pil mengikuti jari), tidak ada tulisan versi di sidebar landscape, Settings tanpa grup Updates.

### Sesi A31 (13 Des 2026): pin di tab bar portrait, Play carousel dan Jump back in
- [x] Pin/playlist di tab bar portrait: `tabbar::bottom_bar` kini dua baris dalam satu pil kaca bila sidebar akan punya isi (`rail_len(app) > 0`): baris atas = `pins_strip` (Favourite Songs, lalu sampul tiap pin, lagu yang di-pin, playlist; digeser ke samping), garis tipis, lalu baris tab. Ketuk membuka (lagu diputar), tahan membuka menu "Unpin / Hide from sidebar" seperti sidebar. Urutan mengikuti `rail_order` sidebar. Menyeret untuk MENGATUR ULANG urutan belum ada di portrait (geser = scroll); urutan tetap bisa diubah di landscape.
- Tinggi tumpukan bawah kini dinamis: `tabbar::deck_h(app)` (TAB_H + STRIP_H 58 bila ada pin) dan `tabbar::stack(app)`; dipakai `App::bar_height`, posisi player pill (`shell::compact_player`) dan toast. `COMPACT_STACK` tetap konstanta dasar. Pin yang baru dibuat langsung menaikkan bar (tanpa animasi tinggi).
- [x] Tombol Play/Pause carousel Home portrait (`hero::compact`) memakai `widgets::pressed/pull/glass_plate` seperti `hero::show` (membengkak, miring ke jari, rim Specular 26/27).
- [x] Jump back in kini ada di Home portrait (`pages.rs`, setelah carousel) dan memakai kartu kaca specular yang sama; di portrait maksimal 4 baris (1 kolom) dibanding 2 baris di layar lebar.
- Belum dikompil/diuji di HP: cek tinggi bar saat pin ada/tidak, menu tahan pada sampul, dan tombol Play carousel.

### Sesi A32 (13 Des 2026): judul playlist yang menempel
- [x] `fx::pinned_head` (album, playlist, playlist lokal): judul yang tetap di atas saat scroll tidak lagi teks bertulis bayangan (`text_shadow`, `top_fade` dibuang di cabang ini); kini pil setinggi 38 pt dengan teks semibold 15, dibuat dari `shell::chrome_glass` (kaca hitam tembus yang sama dengan player bar dan tab bar, rim mengikuti Specular), muncul dengan fade dan naik sedikit (mengikuti `k` scroll). Lebar mengikuti judul, dipotong dengan elipsis agar tidak menabrak avatar. Home tidak diubah.
- Pil ini hanya label (tidak bisa diketuk, tanpa panah kembali); pil grup Settings punya panah karena itu tombol kembali.
- Belum dikompil/diuji di HP.

### Sesi A33 (13 Des 2026): daftar pin/playlist di sidebar landscape bisa di-scroll
- Penyebab: baris sidebar memakai `Sense::click_and_drag()` (untuk mengangkat dan memindah baris), jadi geseran jari jatuh ke baris, bukan ke `ScrollArea` daftar, dan daftar tidak pernah bergulir di layar sentuh.
- [x] `tabbar::bar`: baris kini `Sense::click()`; geseran jari menggulung daftar. Pengganti seret-untuk-urut: menu tahan pada baris punya "Move up" / "Move down" (di tab bar portrait: "Move left" / "Move right"), lewat `apply_move` yang menyimpan `rail_order` sama seperti seret di desktop. `carry_row` dibiarkan (tidak terpanggil lagi pada sentuh).
- Belum dikompil/diuji di HP.

### Sesi A30 (13 Des 2026): garis tipis diagonal di tombol bulat liquid glass
- Laporan user (+rekaman layar Home playlist portrait): tombol bulat liquid glass (shuffle, search, titik tiga) punya garis tipis diagonal di dalam lingkaran (kanan: dari atas-tengah ke kanan-tengah, lalu ke bawah-tengah). Pill panjang (Pause, player, tab bar) tidak kena. Bentuk liquid glass boleh berubah.
- Penyebab (dugaan kuat, dari pola: hanya tombol bulat): `widgets::glass_plate` melukis tombol bulat lewat `rect_filled(rect, radius = tinggi/2)`; pada lingkaran sempurna keempat busur sudut bertemu tanpa sisi lurus (panjang 0), jadi titik jalur ganda; di atas isi tembus pandang tessellator egui meninggalkan garis lurus antar titik busur. `specular_rim` juga membuat titik ganda yang sama di cincin rim.
- [x] `widgets.rs`: fungsi baru `disc_of` + `round_fill`: bila rect adalah lingkaran penuh (radius >= setengah sisi pendek, selisih lebar/tinggi < 1) isi digambar `circle_filled`, bukan `rect_filled`; garis tepi gaya Default memakai `circle_stroke`. Dipakai `glass_plate` dan jalur non-specular `glass_shape`. Pill/persegi tidak berubah.
- [x] `shell.rs::specular_rim`: titik ganda di cincin dibuang (`dedup_by`, plus titik penutup), dan keluar bila cincin < 3 titik.
- Tidak diubah: tampilan, ukuran, animasi, warna liquid glass.
- Belum dikompil dan belum diuji di HP (sandbox tanpa cargo/GPU). `android.patch` dibuat ulang lewat `git diff`, diuji `git apply` di atas base-src + seven.patch. Risiko build rendah (`Vec2::length_sq`, `Vec::dedup_by`, `Painter::circle_filled/circle_stroke`).
- Bila garis masih ada setelah ini: berarti penyebabnya isi tembus pandang itu sendiri (sambungan segitiga di GPU). Langkah berikutnya: isi bulat digambar mesh sendiri berupa cincin (bukan kipas), atau isi dibuat hampir tak tembus pandang. Kirim rekaman lagi.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, cek tombol bulat di playlist/album/artist (shuffle, search, titik tiga) dan tombol bintang di player.

### Sesi A30b (13 Des 2026): tab bar portrait tanpa baris pin
- Laporan user (+screenshot Home portrait): di tab bar portrait muncul baris playlist/pin (bintang + sampul) di atas tab. Mau: pin/playlist hanya di sidebar landscape; portrait hanya tab.
- [x] `tabbar.rs::deck_h` kini selalu `TAB_H`, jadi `bottom_bar` tidak menggambar `pins_strip` (cabang `full.height() > TAB_H + 1.0` tidak pernah jalan) dan tinggi tumpukan bawah (`stack`) mengecil. `rail_len` dan `STRIP_H` diberi `#[allow(dead_code)]`. Landscape tidak disentuh.
- Belum dikompil/diuji di HP.

### Sesi A30c (13 Des 2026): "Jump back in" minimalis di portrait
- Laporan user (+screenshot Home): daftar "Jump back in" terlalu panjang/penuh.
- [x] `hero.rs::jump_back_in`, HANYA saat `layout::portrait()` (desktop/landscape tidak berubah): maks 3 baris (dulu 4), tinggi baris 50 (dulu 64), jarak 6 (dulu 12), sampul 36, judul 13,5/artis 11,5, header 18 (dulu 22), kartu hanya wash tipis tanpa rim/outline (`glass(0.045)`), titik "sedang diputar" dan menu titik tiga tetap. `pages.rs`: jarak di sekitar bagian ini dirapatkan (14 atas, 8 bawah).
- Belum dikompil/diuji di HP. Bila masih terasa penuh: kurangi ke 2 baris (angka `3` di `hero.rs`).

### Sesi A30d (13 Des 2026): pill judul playlist/album punya tombol Back
- Laporan user: judul yang menempel di playlist dan album harus punya Back juga, seperti pill di dalam tiap grup Settings.
- [x] `fx.rs::pinned_head` (cabang Album/Playlist/LocalPlaylist): pill kaca judul kini diawali ikon `CHEVRON_LEFT` (seperti pill grup Settings), lebih lebar 20 pt; tap pill (saat sudah terlihat, k > 0,5) memanggil `app.nav_back()`. Tanda tangan `pinned_head` berubah ke `&mut App` (pemanggil di `pages.rs` sudah `&mut`). Berlaku di semua layout yang menampilkan pill ini.
- Belum dikompil/diuji di HP. Risiko build: `nav_back` privat di `ui/mod.rs` (dipakai dari submodul `fx`, seharusnya boleh).

### Sesi A30e (13 Des 2026): mini player bawah (portrait) jadi petak rounded
- Laporan user: ide awal (kecilkan sampul) dibatalkan; bentuk mini player tidak lagi setengah bulat, tapi petak rounded mengikuti artwork.
- Penyebab ketidakrapian lama: sampul persegi 44 pt di pill kapsul (radius 29) menyentuh rim.
- [x] `shell.rs::compact_player`: radius pill `R = 18` (dulu `h/2` = 29), sampul `h - 14` = 44 pt dengan jarak 7 pt di kiri/atas/bawah, radius sampul `R - 7` = 11 (sejajar dengan sudut pill). Ukuran teks seperti semula. Garis progres di tepi bawah kini berinset `R`. Tinggi, tombol, dan posisi tidak berubah. Tab bar bawah tetap kapsul (tidak diminta).
- Belum dikompil/diuji di HP. Bila mau lebih petak/bulat: ubah `R` (12..24); sampul ikut (R - 7).

### Sesi A30f (13 Des 2026): animasi pembuka app (launch intro), dua putaran
- Laporan user (+rekaman referensi): saat app dibuka mau logo di tengah yang mengecil + melembut lalu terbang ke logo pojok kiri atas, halaman muncul dari hitam (rak/bar bawah dulu, hero sesudahnya).
- Putaran 2 (rekaman user setelah putaran 1): masih beda karena (1) logo terbang DI ATAS hero yang sudah terang (hitam terangkat dari atas dulu); (2) ada celah hitam tanpa logo antara splash sistem dan overlay; (3) splash sistem abu-abu (#222), overlay hitam; (4) halo putih tampak seperti bayangan; (5) terlalu cepat (0,9 dtk).
- [x] `fx.rs::launch_intro(ctx, ready, now)`, dipanggil dari `ui/mod.rs` setelah `mode_fade`, HANYA Android, sekali per proses. Overlay `Area` order Tooltip. Tahan di tengah sampai `app.home` terisi (min 0,55 dtk, maks 3 dtk). Lalu 1,5 dtk (`TAKES`): u 0..0,5 logo terbang ke `home-mark-at` (disimpan `hero::compact`; cadangan 20,14) sambil mengecil dan melembut (8 salinan tersebar `soft` <= 7 pt = pengganti blur, tajam lagi saat tiba); hitam bawah redup ke 0,8 (bar/player sedikit tampak, seperti skeleton referensi), hitam atas tetap 1,0 sampai u=0,6. u 0,45..0,85 hitam bawah terangkat (rak, player, tab bar dulu), u 0,6..1,0 hitam atas terangkat (hero belakangan); logo overlay pudar u 0,8..0,95 menyatu dengan logo Home asli. Sentuhan diblokir u < 0,5.
- [x] Celah hitam/abu-abu splash: `Cargo.toml` `[package.metadata.android.application] theme = "@style/SevenTheme"`; `build.yml` (langkah ikon) kini menulis `src/res/values/styles.xml` (SevenTheme, parent `Theme.DeviceDefault.NoActionBar`, `windowBackground` hitam) dan `src/res/values-v31/styles.xml` (+ `windowSplashScreenBackground` hitam). Jadi splash sistem hitam seperti overlay.
- Belum bisa diperbaiki dari kode Rust: jeda saat app memuat (sebelum frame pertama) tetap ada; hanya warnanya kini hitam rata. Bila tetap terlihat, langkah berikut: ikon splash animasi (`windowSplashScreenAnimatedIcon`) dan `setKeepOnScreenCondition` (butuh Java/AndroidX).
- Catatan: landscape tidak punya logo Home (rail kiri), logo terbang ke posisi cadangan. Blur asli tidak ada.
- Belum dikompil/diuji di HP. Risiko build: `theme` di metadata cargo-apk, XML style (aapt2), `Area::interactable`, `Option<f64>` di `data.get_temp`.
- [ ] User: ganti `android.patch`, `build.yml`, `progress-android.md`.

### Sesi A34 (13 Des 2026): widget home screen (lebar 4x1 + kompak 2x2), gaya drawable
- Permintaan user (+screenshot referensi widget now-playing kaca): widget seperti itu dengan warna/style/specular Seven; preview dulu (sudah disetujui), lalu pilih: DUA ukuran, cara DRAWABLE (bukan bitmap Canvas). Pertanyaan user: apakah widget tetap ada bila app di-force stop.
- Jawaban jujur yang sudah diberikan: widget digambar launcher, jadi tampilan terakhir biasanya tetap, tapi force stop membatalkan semua PendingIntent app: tombol (bintang/play/prev/next) dan tap-buka mati sampai app dibuka lewat ikon; musik ikut berhenti (proses mati). Perilaku persis beda per launcher/HP, perlu diuji. Tanpa foreground service (tahap 4, masih BELUM) proses bisa dibekukan/dimatikan di background walau tanpa force stop, jadi tombol widget bisa tak merespons.
- Gaya (preview): latar kaca gelap `#E014121A` + rim specular diagonal (gradient putih 60% -> 6% -> 32%, layer-list 1dp), teks `#F2F0F5`/`#B2ACBA`, tombol bulat/pill kaca. Tombol favorit = BINTANG (sama seperti app, bukan hati), berwarna accent app saat aktif.
- [x] File baru di ROOT repo: `SevenWidget.java` (AppWidgetProvider; baca SharedPreferences `seven_widget`: title/artist/playing/liked/accent + `widget_art.png` sampul 192px dibulatkan; tombol = broadcast `my.sevenboy.seven.media.{play,pause,next,prev,like}`, tap root = buka app), `SevenWidgetWide.java`, `SevenWidgetSmall.java` (subclass kosong), folder `widget-res/` (drawable kaca/tombol/ikon vektor Material, layout `widget_wide`/`widget_small`, `xml/seven_widget_{wide,small}_info.xml`, `values/widget_strings.xml`).
- [x] `MediaBridge.java`: aksi `like` -> event 6; `track()`/`state()` memanggil `SevenWidget.track/playing` (dibungkus try/catch Throwable); metode baru `liked(boolean,int accent)`. MediaBridge tetap di `media.dex`, SevenWidget di `classes.dex` APK; MediaBridge menemukannya lewat class loader app (parent InMemoryDexClassLoader).
- [x] `android.patch` (diuji `git apply` di atas base-src + seven.patch): `android/media.rs` varian `MediaControlEvent::Like` (kode poll 6) + `Media::set_liked(liked, accent)` -> JNI `liked(ZI)V` hanya saat berubah; `ui/responses.rs` menangani `Like` (push `Action::Like(track, !liked)`); `ui/mod.rs` memanggil `m.set_liked(...)` tiap frame bersama `set_playing`.
- [x] `build.yml`: langkah media menyusun `jbuild/widget-dex/classes.dex` (widget) dan `media.dex` (MediaBridge, `--classpath` widget-classes); langkah BARU "Add the home screen widgets" (`continue-on-error`): mengambil `AndroidManifest.xml` buatan cargo-apk dari `src/target/debug/apk/`, set `hasCode=true`, menambah 2 `<receiver>` widget, `aapt2 compile/link` ulang (res + widget-res), menyalin `lib/` (stored) dan `assets/` dari APK cargo-apk, menambah `classes.dex`, `zipalign`, tanda tangan debug keystore, hasil `SevenMusic-widgets.apk` (langkah "Name the APK" memilih APK terbaru). Ringkasan job mencetak receiver dari manifest akhir.
- Belum dikompil/diuji (sandbox tanpa cargo/Android SDK). Risiko build: lokasi `AndroidManifest.xml` cargo-apk (diasumsikan di folder apk; bila tidak ada, log langkah menampilkan `ls`), `hasCode=true` pada NativeActivity, `extractNativeLibs`, debug keystore path, atribut `targetCellWidth`/`previewLayout` (API 31), `Option` tipe `Color32::r()` di `ui/mod.rs`. Risiko runtime: status `playing` di widget bisa basi bila proses mati (tidak ada deteksi); tombol widget hanya jalan selama proses app hidup.
- [ ] User: ganti `android.patch`, `build.yml`, `MediaBridge.java`, `progress-android.md`; tambah `SevenWidget.java`, `SevenWidgetWide.java`, `SevenWidgetSmall.java`, folder `widget-res/` ke ROOT repo (di samping `icon.png`); push; bila job `app-apk` merah / langkah widget gagal, kirim `build.log` + log langkah "Add the home screen widgets". Uji: tekan lama home screen -> Widgets -> Seven Music; putar lagu, cek bintang/play/next; lalu force stop dan lihat perilaku di HP-mu.

### Sesi A35 (13 Des 2026): redup saat buka app dipercepat
- Laporan user (+rekaman): layar redup saat membuka app terlalu lama.
- [x] `fx.rs::launch_intro`: `TAKES` 1,5 -> 0,8 dtk; tahan logo di tengah min 0,55 -> 0,25 dtk, maks 3 -> 1,5 dtk; hitam bawah terangkat u 0,35..0,7 (dulu 0,45..0,85), hitam atas u 0,45..0,85 (dulu 0,6..1,0). Halaman terang penuh sekitar 0,7 dtk setelah logo mulai terbang (dulu 1,5 dtk). Gerak logo tidak berubah, hanya lebih cepat.
- Tidak diubah: jeda hitam sebelum frame pertama (waktu muat app).
- Bila feed Home belum datang dalam 1,5 dtk, overlay tetap dibuka (halaman bisa masih kosong sebentar).
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A36 (13 Des 2026): pill tab bar mundur dulu saat pindah tab
- Laporan user (+rekaman): animasi pill kacau saat berpindah tab: setelah jari diangkat pill kembali ke arah tab lama, lalu berbalik ke tab baru.
- Penyebab: halaman baru berganti satu atau beberapa frame setelah tap, sehingga `lit_tab` masih tab lama dan target pill kembali ke sana.
- [x] `tabbar.rs`: fungsi baru `going` menahan tab yang baru diketuk sebagai tab menyala sampai halaman berganti (batas 0,5 dtk). Dipakai tab bar portrait dan rail landscape (ikon terisi ikut benar).
- [x] Arah regangan pill baru berbalik bila target bergeser > 0,2 slot (getaran jari tidak membuatnya melompat).
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A37 (13 Des 2026): keyboard tidak lagi muncul sendiri saat buka tab Search
- Laporan user: membuka Search dari tab bar langsung memunculkan keyboard sebelum kolom search dipencet.
- [x] `tabbar.rs::open`: `app.search_refocus = true` dibuang. Keyboard muncul hanya saat kolom search diketuk (tab bar portrait dan rail landscape).
- Tidak diubah: fokus dari tombol hapus di kolom search, pintasan keyboard Search, dan memilih dari daftar saran/riwayat.
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A38 (13 Des 2026): widget bening, rim specular seperti di app
- Permintaan user (+screenshot widget): buang warna widget jadi bening, specular lebih mirip app.
- [x] Latar dan tombol: putih 6% / 8% (dulu `#E014121A`), tanpa blur (widget tidak bisa blur). Rim 1,3 dp dengan rumus `specular_rim` gaya Specular 26 (0,12 + 0,48 * lit^4), dibuat sebagai nine-patch di `widget-res/drawable-xxhdpi/` (`wg_plate_small`, `wg_plate_wide`, `wg_pill`, `wg_disc`); XML lama di `drawable/` kini hanya menunjuk ke PNG itu.
- [x] Teks putih netral dengan bayangan tipis; sampul kosong (placeholder) abu netral.
- Rim widget tidak mengikuti pilihan Outline di Settings.
- Belum dikompil/diuji di HP (aapt2 tidak tersedia di sandbox).
- [ ] User: salin folder `widget-res` (timpa) + `progress-android.md`.

### Sesi A39 (13 Des 2026): pill masih mundur, mini player kosong disembunyikan, tombol widget lebar
- Laporan user (+rekaman): bug pill masih ada; mini player tanpa lagu (logo + tombol mati) jangan tampil; widget: bintang jadi play/pause, play/pause jadi next.
- Akar bug pill (dicek di sumber egui 0.37.0, `animation_manager.rs`): `animate_value_with_time` menghitung posisi saat ini dengan durasi BARU. Saat jari diangkat durasi ekor naik (0,09 -> 0,30) sehingga ekor pill melompat balik ke tab lama. Perbaikan A36 (`going`) hanya menutup sebagian.
- [x] `tabbar.rs`: fungsi `glide` (easing per frame, tidak melompat saat durasi berubah) menggantikan `theme::anim` untuk start/end pill, portrait dan landscape. Gerak kini ease-out, bukan linear.
- [x] Tanpa lagu: `shell.rs::player_bar` tidak menggambar apa pun, `tabbar::stack` / `bar_height` tidak menyisakan ruang. Muncul begitu ada lagu.
- [x] Widget lebar: `SevenWidget.java` + `widget_wide.xml`: tombol bulat = play/pause, tombol kotak = next; favorit di widget lebar dibuang. Widget kecil tidak diubah.
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch`, `SevenWidget.java`, `widget-res/layout/widget_wide.xml`, `progress-android.md`.

### Sesi A40 (13 Des 2026): garis di artwork, pudar player, swipe ganti lagu
- Laporan user (+screenshot): portrait, lirik mati, artwork bergaris; pudar otomatis hanya boleh saat lirik hidup dan judul/artis tidak ikut pudar; minta swipe next/prev di player penuh dan mini player.
- [x] `phone.rs::faded_cover`: garis berasal dari strip yang tumpang tindih 1 pt (alpha dobel). Strip kini bersambung pas, 24 -> 48 strip.
- [x] `phone.rs` (portrait): tombol/seek/volume hanya pudar saat tab Lirik; judul dan artis tidak pernah pudar. Lirik mati dan Up Next tidak pudar. Status bar + nav bar tetap sembunyi seperti dulu (`idle_bars`, tidak diubah). Landscape tidak diubah.
- [x] `shell.rs::finger_skip`: swipe kanan->kiri = next, kiri->kanan = prev (min 60 pt, dominan horizontal, < 1 dtk) di player penuh portrait (kecuali seek, volume, daftar Up Next) dan mini player bar. Menampilkan bead yang sama dengan swipe touchpad. Tidak mengikuti setting `swipe_skip`.
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A41 (14 Des 2026): logo Home kadang turun
- Laporan user (+screenshot, Senin 00:02): logo kiri atas turun.
- Penyebab: kartu rekap mingguan (`recap::banner`, muncul mulai Senin bila cukup banyak putar) digambar di atas carousel. Gambar carousel menjulang sampai atas jendela dan menutupinya, tetapi ruang 72+16 pt tetap terpakai sehingga logo dan halaman turun.
- [x] `pages.rs::home`: di portrait kartu dipindah ke bawah carousel, di atas Jump back in. Landscape tidak berubah.
- [x] `recap.rs::banner`: di portrait dua baris (tinggi 116 pt), tombol View/Dismiss di baris bawah.
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A42 (14 Des 2026): notif "Kamu online lagi" muncul tanpa jaringan hilang
- Laporan user: memutar musik, buka app lagi, muncul notif online lagi padahal jaringan tidak putus.
- Dugaan penyebab (dari kode, belum dibuktikan di HP): thread `net-watch` gagal menjangkau internet saat app di belakang, verdict offline masih ada saat app dibuka, lalu segera pulih sehingga dianggap "kembali online".
- [x] `offline.rs`: "offline" baru dipercaya bila bertahan 5 dtk selagi app menggambar frame (jeda > 2 dtk mengulang hitungan; watcher disuruh cek ulang segera). Notif hijau hanya muncul setelah offline yang dipercaya.
- Efek: notif offline asli muncul sekitar 5 dtk lebih lambat, begitu juga perpindahan ke lagu unduhan.
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A43 (14 Des 2026): posisi logo Home dipastikan
- User mengirim screenshot acuan (13 Des 19:08): posisi logo dan avatar di situ sudah benar; saat di-scroll berubah jadi "Home". Keduanya tidak diubah.
- Logo turun tiba-tiba = kartu rekap mingguan (A41). Geseran 4 pt yang sempat dicoba dibatalkan.
- [ ] User: ganti `android.patch` + `progress-android.md` (memuat A40 sampai A42).

### Sesi A44 (14 Des 2026): jaringan putus setelah app lama ditinggal
- Temuan user: setelah lama di luar app, app tidak menerima jaringan (sebab notif "online lagi").
- Penyebab (dari kode): tidak ada foreground service, sehingga Android boleh memutus jaringan / membekukan app di belakang.
- [x] Baru: `SevenService.java` (foreground service `mediaPlayback` + partial wake lock + Wi-Fi lock saat memutar; dilepas 10 menit setelah jeda).
- [x] `MediaBridge.java`: menyerahkan notifikasi pemutaran ke service. `build.yml`: compile service, tambah `<service>` + izin FOREGROUND_SERVICE, FOREGROUND_SERVICE_MEDIA_PLAYBACK, WAKE_LOCK di langkah widget.
- Service hanya ada di APK hasil langkah "Add the home screen widgets"; bila langkah itu gagal, APK polos tidak punya perbaikan ini.
- Saat tidak memutar apa pun, Android tetap boleh membatasi jaringan app di belakang; pulih saat app dibuka (notif palsu sudah ditangani A42).
- Java diuji compile terhadap stub saja; belum dibuild/diuji di HP.
- [ ] User: tambah `SevenService.java` (root), ganti `MediaBridge.java`, `.github/workflows/build.yml`, `android.patch`, `progress-android.md`.

### Sesi A45 (14 Des 2026): perbaikan notif (A42) dibatalkan
- Permintaan user: penyebab asli sudah ditangani (A44), jadi perubahan A42 di `offline.rs` dibatalkan. Notif offline/online kembali seperti semula (tanpa tunda 5 dtk).
- Catatan: setelah jeda > 10 menit atau tanpa musik, Android masih bisa membatasi jaringan di belakang; bila notif "online lagi" muncul lagi saat itu, A42 bisa dipasang kembali.
- [ ] User: ganti `android.patch` + `progress-android.md` (berkas A44 lain tetap dipakai).

### Sesi A46 (14 Des 2026): player istirahat lewat tap, scroll lirik tanpa bangun, bar sistem memudar
- Permintaan user (+video referensi). Portrait:
- [x] Swipe next/prev di player penuh dibuang (mini player tetap).
- [x] `phone.rs::rest`: istirahat otomatis 4 dtk, atau langsung lewat tap di luar tombol dan baris lirik. Lirik hidup: tombol + status/nav bar memudar. Lirik mati / Up Next: hanya status/nav bar. Saat istirahat, scroll dan pilih baris tidak membangunkan; tap di tempat lain membangunkan.
- [x] `karaoke.rs`: lirik tersinkron kini bisa di-drag dengan jari (dengan luncuran); sebelumnya hanya mendengar wheel.
- [x] `MediaBridge.bars` + `media::fade_bars`: status bar dan home bar memudar (WindowInsetsController, Android 11+); di bawah itu atau bila ditolak, cara lama.
- Java diuji compile terhadap stub; Rust belum dikompil; belum diuji di HP.
- [ ] User: ganti `android.patch`, `MediaBridge.java`, `progress-android.md`.

### Sesi A47 (14 Des 2026): logo Home diam saat halaman ditarik
- Laporan user (+video): saat ditarik ke bawah, logo ikut turun sedangkan avatar diam.
- [x] `hero.rs::compact`: posisi logo dibatasi tidak lebih rendah dari posisi diamnya (`content_rect().top() + 14`). Saat di-scroll ke atas tetap ikut naik seperti sebelumnya.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md` (`MediaBridge.java` dari A46 tetap dipakai).

### Sesi A48 (14 Des 2026): scroll vertikal tertahan di rak geser samping
- Laporan user (+video): drag ke bawah yang mulai di rak geser samping (Home, hasil Search) malah tertahan / bergeser ke samping.
- Penyebab: `ScrollArea::horizontal` mengambil semua drag yang mulai di atasnya, sehingga halaman tidak menerima drag.
- [x] `widgets.rs::h_scroll`: drag bawaan egui dimatikan; `finger_slide` menunggu gerak 8 pt, hanya bergeser bila dominan horizontal (dengan luncuran); selain itu halaman yang scroll.
- [x] `mod.rs`: menyimpan `shelves-end` agar jari di mini player / tab bar tidak menggeser rak di bawahnya.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A49 (14 Des 2026): ajakan Listen together di halaman Account
- Ide user: di bawah halaman Account ada ajakan dan tombol menuju Listen together.
- [x] `pages.rs::settings_account`: di bawah kartu akun, teks "Wanna listen together with someone?" + tombol "Listen Together" yang langsung membuka room. Tidak muncul saat mencari di Settings.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A50 (14 Des 2026): ukuran tab bar dan pill ala iOS 26
- Permintaan user (+referensi): ukuran tab bar dan pill seperti referensi; gaya liquid glass tetap.
- [x] `tabbar.rs` (portrait): tinggi bar 58 -> 62 dp, pill 44 -> 54 dp dengan jarak 4 dp ke tepi di semua sisi (dulu 7 atas/bawah, 10 samping). Lebar bar, ikon, warna, dan efek tidak diubah; tidak menambah label.
- Mini player otomatis naik 4 dp.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A51 (14 Des 2026): rak tidak bisa digeser ke samping (bug dari A48)
- Laporan user: setelah A48, rak tidak bisa di-scroll ke samping.
- Pendekatan A48 (drag egui dimatikan + gerak manual) dibuang; penyebab pasti di app tidak ditemukan.
- [x] `widgets.rs::h_scroll`: geser samping kembali memakai drag bawaan egui. Bila arah jari atas/bawah, `finger_slide` meneruskannya ke halaman (`scroll_with_delta`, dengan luncuran) dan menahan rak. `shelves-end` di `mod.rs` dibuang.
- Diuji dengan simulasi sentuhan di egui 0.37.0 (rustc 1.97, di luar app): samping menggeser rak, atas/bawah dari rak menggulir halaman. Belum dikompil/diuji di app dan HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A52 (14 Des 2026): tap artwork kecil mematikan lirik
- Permintaan user: saat lirik hidup, tap artwork langsung ke mode tanpa lirik; tombol lirik di bawah tidak diubah.
- [x] `phone.rs` (portrait): sleeve kecil di kiri atas kini bisa diketuk (`NpTab::Lyrics` -> `NpTab::Art`), juga saat player sedang istirahat.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A53 (14 Des 2026): tap logo Home membuka About Seven
- Permintaan user: logo kiri atas diketuk -> halaman About Seven.
- [x] `hero.rs::compact`: logo bisa diketuk (area 56 dp), membuka Settings di grup About Seven, sama seperti logo di rail landscape.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A54 (14 Des 2026): ikon Settings terlalu besar
- Laporan user: ikon tab tidak sama besar.
- [x] `tabbar.rs`: ukuran ikon Settings 24 -> 16,5. Gambar gear mengisi 0,92 kotaknya (lainnya 0,62), sehingga tampak ~22 dp dibanding ~14-15 dp. Berlaku juga di rail landscape.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A55 (14 Des 2026): scroll atas/bawah dari rak tersendat
- Laporan user: menggulir halaman dari area rak tidak lancar.
- Penyebab (dibuktikan lewat simulasi egui 0.37.0): `scroll_with_delta` memakai animasi, tiap frame memulai ulang sehingga halaman tertinggal (46 pt saat jari sudah 120 pt).
- [x] `widgets.rs::finger_slide`: pakai `scroll_with_delta_animation(.., ScrollAnimation::none())`; halaman kini mengikuti jari 10 pt per frame (tertinggal 1 frame).
- Belum dikompil/diuji di app dan HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A56 (15 Des 2026): ikon tab diperbesar setara Settings lama
- Permintaan user: ikon tab kekecilan; samakan dengan ukuran Settings yang besar sebelumnya.
- [x] `tabbar.rs`: Home 33, Search 33, Library 32, Settings 23 (gambar tampak sekitar 20-21 pt, dulu 14-15 pt). Berlaku juga di rail landscape.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A57 (15 Des 2026): nama artis di player membuka halaman artis
- Permintaan user: nama artis bisa diketuk saat lirik hidup dan mati.
- [x] `phone.rs`: tap nama artis menutup player dan membuka halaman artis (bila lebih dari satu, yang diketuk). Tidak memicu istirahat player. Lagu tanpa id artis tidak bisa diketuk.
- Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A58 (15 Des 2026): tab bar dan mini player menyusut saat Home di-scroll (ala iOS 26)
- Permintaan user (+video referensi): scroll Home ke bawah -> tab bar jadi tombol bulat di kiri, mini player turun ke barisnya; scroll ke atas -> keduanya kembali.
- [x] `tabbar.rs`: `follow_scroll` (dipanggil `pages.rs` tiap frame; hanya Home; arah scroll > 24 pt, tarikan lewat ujung tidak dihitung) dan `drawn_in` (animasi 0,28 dtk). `drawn_in_bar`: bar mengecil ke lingkaran setinggi mini player, ikon tab terbuka pindah ke tengah, lainnya memudar; tap lingkaran membuka kembali.
- [x] `shell.rs::compact_player`: mini player turun ke baris yang sama di samping lingkaran dan menyempit. Tinggi area halaman tidak berubah (tidak ada reflow).
- Diperiksa: seluruh app lolos `cargo check` di host (rustc 1.97, dengan stub untuk modul Android). Gerakannya belum dilihat di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A59 (15 Des 2026): Backup & restore berfungsi di Android
- Laporan user: tombol Backup & restore tidak berfungsi.
- Penyebab: `android/filedialog.rs` hanya kerangka yang selalu menjawab "tidak ada file dipilih" (menunggu "stage 5"). Pemilih Android (SAF) tidak bisa dipanggil sinkron (memblokir thread native menahan siklus hidup -> ANR) dan hasilnya hanya sampai lewat `onActivityResult`.
- [x] Baru `PickerActivity.java` (layar transparan yang membuka ACTION_CREATE_DOCUMENT / OPEN_DOCUMENT; menyalin file dari/ke cache) + didaftarkan di manifest dan di-compile oleh `build.yml` (langkah widget, bersama `SevenService`).
- [x] `MediaBridge.java`: `pick` dan `takePick`. Sekaligus memuat `bars()` (fade bar sistem A46) yang ternyata belum ada di repo.
- [x] Rust: `filedialog::{Job, begin, finished, pending}`, `media::{start_picker, picker_result}`; `pages.rs`: Save backup menulis berkas sementara lalu menyimpannya ke tempat pilihan; Restore memilih berkas, lalu `restore_from` seperti sebelumnya (tanpa dialog konfirmasi, sama seperti sebelumnya di Android). `picked` dipanggil tiap frame dari `mod.rs`.
- Pemilih lain (folder unduhan, unggah musik, foto profil, simpan kartu recap/lirik) masih kosong; bisa memakai jalur yang sama.
- Hanya ada di APK hasil langkah widget. Diperiksa: `cargo check` host lolos, Java di-compile terhadap stub. Belum diuji di HP.
- [ ] User: tambah `PickerActivity.java` (root); ganti `MediaBridge.java`, `.github/workflows/build.yml`, `android.patch`, `progress-android.md`.

### Sesi A60 (15 Des 2026): romanisasi dan terjemahan lirik mati secara default
- [x] `mod.rs`: `show_roman` dan `show_trans` default false bila belum pernah disimpan. Pilihan yang sudah tersimpan di HP tidak diubah.
- Belum dikompil (perubahan satu baris).
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A61 (15 Des 2026): seven.patch Windows baru + fitur roll (gacha) di carousel HP
- Permintaan user: roll di carousel seperti di Windows, roll di bawah kolom search (+ ikon mic di kolom search dihapus), dan suaranya.
- Windows `seven.patch` terbaru (dari user) DIGANTI jadi `seven.patch` repo ini; `android.patch` di-rebase di atasnya (3-way, `git cherry-pick`). Isi baru dari Windows: `gacha.rs`, `sfx.rs` (tik dan lonceng dibuat dari sinus, lewat `AudioCmd::Sfx`), roll di hint Search (`gacha::search_roll`), ikon mic Search dibuang, pintu Listen together di Account (versi Windows menggantikan versi Android A49), perbaikan pill Windows (`going`/`glide`).
- Keputusan saat menggabung: pill judul playlist/album saat di-scroll (`fx::note_title`) DIBUANG seperti di Windows (user minta clean di sana). Bila Android mau pill itu lagi, bilang.
- [x] `hero.rs::compact` (carousel HP): slide "Random plays" (urutan kedua), reel sampul di atas kata-kata, penunjuk warna aksen, tombol "roll!!" berdadu yang berputar, tap sampul tengah memutar lagu, carousel tertahan selama undian dan setelahnya (HOLD), swipe/auto-geser mati saat berputar. Latar slide ini = gradien yang berubah mengikuti sampul yang lewat (`mixed_ground`).
- Diperiksa: `cargo check` host lolos (dengan stub modul Android). Visual reel di HP belum dilihat; posisi reel dihitung dari tinggi kartu (band antara logo dan teks).
- [ ] User: ganti `seven.patch`, `android.patch`, `progress-android.md`.

### Sesi A62 (15 Des 2026): kotak garis putih sesaat saat menu titik tiga / opsi dibuka
- Laporan user (+video): saat menu titik tiga dan menu opsi Settings dibuka, sebuah kotak garis putih kosong muncul satu frame.
- Penyebab (dari video, per frame): frame pertama sebuah popup hanya mengukur isinya (isi tidak digambar, kotak belum di tempatnya), tetapi `PopupRim::show_rim` sudah menggambar rim specular dan memulai `bloom` memakai kotak itu.
- [x] `widgets.rs::show_rim`: rim dan bloom baru dimulai dari frame kedua popup yang sama (cek lewat `cumulative_frame_nr` per layer). Berlaku untuk semua menu yang lewat `show_rim` (titik tiga di player/lagu/playlist, menu opsi Settings, dll).
- Windows `seven.patch` punya kode yang sama; perbaikan ini bisa dipakai di sana.
- Diperiksa: `cargo check` host lolos. Belum diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A63 (15 Des 2026): halaman Downloads: Open folder, Show in folder, tombol terpotong, Delete from device
- Laporan user: di tab Downloads, Open folder dan Show in folder tidak berfungsi; tombol Open folder terpotong di portrait; minta opsi "Delete from device" di menu titik tiga.
- Catatan: build `app-apk` gagal karena `seven.patch` di repo versi lama (sebelum A61: tanpa `gacha.rs`/`sfx.rs`, masih ada `fx::note_title`), sedangkan `android.patch` sudah di-rebase di atas versi A61. 4 hunk gagal (`fx.rs`, `mod.rs`, `pages.rs`, `tabbar.rs`). Perbaikannya: user mengganti `seven.patch` dengan versi Windows terbaru. Bagian sesi ini diuji terhadap `seven.patch` lama itu: hanya 4 hunk tadi yang gagal, hunk baru terpasang.
- Penyebab Open/Show in folder: unduhan ada di penyimpanan privat app (`<data>/Music/Seven Music`), tidak bisa dibuka aplikasi lain; kodenya memanggil `xdg-open` yang tidak ada di Android.
- [x] `downloads.rs`: `CAN_OPEN_FOLDER` (false di Android), `open_folder`/`show_file` no-op di Android, baru `remove(video_id)` (hapus file + entri indeks, simpan `downloads.json`).
- [x] `pages.rs`: baris tombol Downloads (kosong dan berisi) memakai `horizontal_wrapped` supaya turun baris di portrait; tombol Open folder (Downloads) dan Open (Settings > Storage) disembunyikan di Android.
- [x] `widgets.rs::song_actions`: di Android "Show in folder" diganti "Save a copy"; semua platform dapat "Delete from device" untuk lagu yang sudah diunduh.
- [x] `mod.rs`/`actions.rs`: `Action::DeleteDownload` (hapus + toast) dan `Action::SaveCopy` (buka picker simpan).
- [x] `android/filedialog.rs`: `Job::SaveSong`; mode picker "save" untuk SaveBackup dan SaveSong. `pages.rs::picked`: SaveSong hanya toast "Saved a copy" (file asli tidak dihapus, beda dengan SaveBackup). `i18n.rs`: tiga teks baru.
- Perubahan ditempel di AKHIR `android.patch` (bagian file yang sama muncul dua kali; `git apply` memprosesnya berurutan). Saat `android.patch` dibuat ulang dengan `git diff`, ini menyatu sendiri.
- Belum ada yang diubah untuk: "Open folder" log di Settings > Diagnostics (`open_log_folder` juga memakai `xdg-open`, jadi tidak jalan di Android).
- Belum dikompil (sandbox tanpa crate) dan belum diuji di HP.
- [ ] User: ganti `seven.patch` (versi Windows terbaru), `android.patch`, `progress-android.md`.

### Sesi A64 (15 Des 2026): Save weekly recap (dan pemilih file lain) tidak berfungsi
- Laporan user: weekly recap tidak bisa disimpan; minta semua yang bermasalah serupa diperbaiki.
- Penyebab: `FileDialog::save_file/pick_file/pick_files` di `android/filedialog.rs` masih stub yang selalu menjawab "tidak ada file". Hanya backup yang sudah memakai picker Android (A59). Terdampak: Save weekly recap, Save lyrics card, Upload music, foto profil, logo judul album kustom.
- [x] `android/filedialog.rs`: `ask` (memulai picker lalu menunggu jawaban; HANYA untuk thread pekerja, semua pemanggil memang di thread sendiri; batas 10 menit), `pick_file`/`pick_files` kini memakai picker "open" (satu file; salinan di cache dengan ekstensi asli), baru `save_copy(name, file)`.
- [x] `recap.rs` dan `lyrics_share.rs`: PNG ditulis dulu ke `data_dir`, lalu `save_copy` menyalinnya ke tempat pilihan user, lalu file sementara dihapus. Kartu lirik: pesan "Saved PNG to Seven lyrics.png".
- [x] `PickerActivity.java`: mode save memakai tipe MIME dari nama file (dulu selalu `application/json`, sehingga PNG/audio bisa diberi akhiran .json); mode open menyimpan ekstensi asli file di cache (upload musik memeriksa ekstensi).
- Masih stub: `pick_folder` (tombol Change di Download folder). SAF folder butuh `ACTION_OPEN_DOCUMENT_TREE` dan izin tetap; folder unduhan juga ada di penyimpanan privat, jadi belum berguna.
- Belum dikompil (sandbox tanpa crate); Java hanya diperiksa sintaksnya. Belum diuji di HP.
- [ ] User: ganti `android.patch`, `PickerActivity.java`, `progress-android.md` (`build.yml` tidak berubah).

### Sesi A65 (15 Des 2026): tutup player dengan tarikan yang mengikuti jari + lempar cepat
- Permintaan user (+video layar): menyentuh garis atas player lalu menarik ke bawah harus menutup player sambil mengikuti jari, atau cepat bila dilempar. Di video, player diam saat ditarik dan baru menutup setelah jari lepas.
- [x] `nowplaying.rs`: `progress(ctx, open)` menggantikan `anim_bool("np-open")` (dipakai `overlay` dan `mod.rs`): posisi player = animasi buka/tutup x faktor jari. Selama jari turun faktornya = 1 - (jarak tarik / tinggi layar); lepas tanpa menutup: pegas kembali naik; lepas dan menutup: lanjut turun dari posisi jari (bukan loncat ke atas dulu). `drag_id()` = jarak tarik (0..1), hanya ada selama jari menyentuh.
- [x] `nowplaying/phone.rs` (zona swipe atas, sama seperti sebelumnya): mengisi `drag_id` tiap frame; saat lepas, menutup bila jarak > 20% tinggi layar, ATAU kecepatan > 700 pt/dtk dengan jarak minimal 24 pt (supaya getar jari saat mengetuk tidak menutup). Dulu: hanya jarak > 70 pt saat lepas, tanpa mengikuti jari.
- Angka 20%, 700, 24, dan kecepatan pegas (14) bisa disetel bila terasa kurang pas.
- Belum dikompil dan belum diuji di HP.
- [ ] User: ganti `android.patch`, `progress-android.md` (`build.yml` tidak berubah). `seven.patch` terbaru dari Windows juga masih perlu diganti.

### Sesi A66 (15 Des 2026): fade Home terpotong di batas status bar (portrait dan landscape)
- Laporan user (+rekaman layar, portrait lalu landscape): saat Home di-scroll, fade di atas terpotong: di portrait gambar sampul tampak mentah (terang) di atas garis batas bawah status bar lalu tiba-tiba gelap di bawahnya, logo "7" ikut terpotong di garis itu; di landscape pita atas (belakang status bar) juga terang dengan tepi keras di kiri/kanan dan kolase sampul di kanan terpotong.
- Penyebab: `fx::home_fade` (fade tebal Home yang muncul saat scroll, `k * 0.96`) memakai `ctx.content_rect()` yang sudah dikecilkan sebesar inset bar sejak A24, dan `Context::layer_painter` yang ber-clip ke rect itu. Rect "solid" dari `screen.min` ke `inner.top()` jadi tinggi 0 (inner = area aman), gradien baru mulai di bawah status bar, dan sisi kanan berhenti di `inner.right()` (margin halaman). Pola yang sama seperti bug A26/A27 untuk fade halaman lain, tapi `home_fade` tidak ikut diperbaiki.
- [x] `fx.rs::home_fade`: di Android memakai `layout::window_painter` + `layout::bleed`; bagian solid kini dari tepi ATAS jendela sampai `inner.top()`, lalu gradien 84 pt; lebar penuh jendela (kiri sampai kanan, termasuk strip notch dan margin kanan). Desktop tidak berubah.
- [x] `fx.rs::mode_fade` (pudar saat ganti mode gelap/terang): dilukis dengan `window_painter` ke seluruh jendela, bukan `content_rect`, supaya status bar tidak tertinggal terang/gelap sendiri.
- [x] `hero.rs::show` (carousel lebar / landscape): wash warna sampul di Android mulai dari tepi atas jendela, lebar penuh jendela (dulu mulai di bawah status bar dan berhenti di margin kanan, jadi ada tepi keras). Desktop tidak berubah.
- Tidak diubah: fade atas carousel portrait (`hero::compact`, sudah dari tepi atas jendela), `top_fade` (tetap mati di Android), `pages.rs::page_wash`.
- Belum dikompil/diuji di HP (sandbox tanpa cargo). `android.patch` dibuat ulang lewat `git diff` (satu diff gabungan, bukan urutan sesi), diuji `git apply` di atas base-src + seven.patch: pohon hasil identik dengan pohon kerja; kurung seimbang. Risiko build rendah: `Context`/`Painter` dipakai seperti di `pages.rs::page`.
- Risiko tampilan: saat scroll > 80 pt, logo "7" di belakang status bar kini ikut tertutup fade (disengaja, ia berubah jadi kata "Home"); bila di landscape fade menutupi sesuatu di strip atas rail yang seharusnya terlihat, kirim screenshot.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, scroll Home sedikit di portrait dan landscape, kirim screenshot/rekaman bagian atas.

### Sesi A67 (15 Des 2026): sudut atas player membulat saat ditarik
- Permintaan user (+rekaman layar): saat player ditarik ke bawah, sudut kiri dan kanan atasnya masih siku; mau rounded, tapi jangan terlalu bulat.
- [x] `nowplaying.rs`: fungsi baru `round_top` + konstanta `PULL_RADIUS = 20.0` pt. Dipanggil di `overlay` setelah backdrop dan scrim (sebelum isi player), juga di cabang clock mode. Radius tumbuh dari 0 ke 20 pt selama ~2,5% pertama jarak turun (`(1 - t) * 40` di-clamp 0..1), jadi tarikan kecil sudah terlihat membulat; saat player sampai penuh di atas (t = 1) sudut kembali siku. Berlaku juga saat player meluncur masuk/keluar lewat animasi buka/tutup.
- Cara kerja: backdrop player digambar lewat beberapa jalur (shader, mesh gradien, cover, isi rata) yang tidak bisa di-clip ke bentuk rounded. Jadi dilukis cincin warna `shell::page_ground` DI LUAR garis rounded (`rect_stroke`, `StrokeKind::Outside`, lebar `r * 0,6 + 2`) dengan painter yang ber-clip ke rect player (`bg`, sudah mencakup area di belakang status bar). Yang tersisa hanya dua potongan sudut atas, dengan lengkung anti-alias. Sudut bawah tidak disentuh.
- Catatan tampilan: potongan sudut berwarna hitam (ground halaman). Bila halaman di belakang sedang terang (mis. gambar carousel Home), sudutnya tampak sedikit gelap. Bila mengganggu, langkah berikut: redupkan halaman di belakang player seiring tarikan, atau ganti warna potongan.
- Radius lebih kecil/besar: ubah `PULL_RADIUS` (16..28 wajar).
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch (pohon hasil identik). Risiko build rendah: `Painter::rect_stroke(rect, CornerRadius, Stroke, StrokeKind)` sama seperti pemakaian lain di `hero.rs`/`nowplaying.rs`.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, tarik player ke bawah pelan-pelan dan cek sudut atas.

### Sesi A68 (15 Des 2026): fade atas Home saat scroll dihapus (portrait dan landscape)
- Permintaan user: hapus fade di atas ketika Home di-scroll, di portrait maupun landscape.
- Penyebab: fade itu `fx::home_fade`, dipanggil dari `fx::pinned_head` (cabang `Page::Home`) dengan kekuatan `k * 0.96` begitu scroll > 20 pt (A66 baru memperbaikinya supaya sampai tepi, tapi user memang tidak mau ada).
- [x] `fx.rs::pinned_head`: panggilan `home_fade(...)` dibungkus `if !cfg!(target_os = "android")`, jadi di Android tidak ada lagi fade tebal di atas Home saat scroll. Windows tidak berubah.
- [x] `fx.rs::home_fade`: dikembalikan ke versi asli desktop (cabang Android dari A66 dibuang karena tak terpakai lagi).
- Tidak diubah: tulisan "Home"/salam beserta glow `text_shadow` yang tetap menempel di atas saat scroll, fade statis carousel portrait (`hero::compact`, A25/A26), wash carousel landscape (`hero::show`, A66), `mode_fade` (A66), `top_fade` (tetap mati di Android), `pages.rs::page_wash`.
- Diuji `git apply` di atas base-src + seven.patch: pohon hasil identik dengan pohon kerja; kurung seimbang. Belum dikompil (sandbox tanpa cargo). Risiko build sangat rendah: hanya menambah `if` dan mengembalikan fungsi ke versi asli.
- Risiko tampilan: tanpa fade, baris rak yang lewat di belakang tulisan "Home" bisa menabrak teks; glow `text_shadow` yang jadi satu-satunya pelindung. Bila kurang terbaca, kirim screenshot.
- [ ] User: ganti `android.patch` + `progress-android.md` (build.yml dan MediaBridge.java tidak berubah), push, pasang, scroll Home di portrait dan landscape, cek bagian atas.

### Sesi A69 (15 Des 2026): Back sistem di dalam group Settings kembali ke Settings
- Permintaan user: masuk ke salah satu group di Settings lalu tekan Back (gestur bawaan HP) jangan langsung ke Home, tapi ke Settings, seperti pill nama group di atas.
- Penyebab: group Settings (`app.settings_group`) bukan entri di riwayat halaman (`app.back`), jadi `android_back` langsung `nav_back()` ke halaman sebelumnya (Home).
- [x] `mod.rs::android_back(ctx)` (kini menerima `ctx`): urutan Back: login dialog, antrean, lirik, player besar, lalu BARU: di Settings dengan room Listen together terbuka -> `jam_open = false`; di Settings dengan `settings_group` terisi -> `settings_group = None` + `settings-to-top` (sama persis dengan pill di `pages.rs::settings_head`); selain itu riwayat halaman; dari layar pertama minimize. Satu Back dari group = ke daftar Settings, Back berikutnya = ke halaman sebelumnya.
- Tidak diubah: pill di atas, pencarian Settings (saat kotak berisi kata, tidak ada "di dalam group"), tombol Back Windows.
- Diuji `git apply` di atas base-src + seven.patch (pohon hasil identik), kurung seimbang. Belum dikompil/diuji di HP. Risiko build sangat rendah (`ctx.data_mut` dan `Page: PartialEq` sudah dipakai di tempat lain).
- [ ] User: ganti `android.patch` + `progress-android.md` (sisanya tidak berubah), push, pasang, buka group Settings (termasuk About Seven dan Listen together), tekan Back dengan gestur.

### Sesi A70 (15 Des 2026): sudut atas player saat ditarik kurang bulat
- Laporan user: sudut atas player saat ditarik masih kurang rounded.
- [x] `nowplaying.rs`: `PULL_RADIUS` 20 -> 32 pt (tetap satu konstanta; wajar 28..40).
- PENDING (belum dikerjakan, menunggu jawaban user): user juga minta sudut itu tidak lagi berupa potongan hitam (`round_top`, A67), tapi rounded sungguhan yang tembus ke halaman di belakang. Itu butuh setiap jalur latar player dibuat bulat sendiri (shader `art_bg.paint`, `paint_grid`, scrim `vgradient`, `paint_cover_fill`/`phone.rs::faded_cover`, klip video `fill`, `rect_filled`), karena egui tidak bisa clip ke bentuk bulat. Ditanyakan ke user: latar player mana yang dipakai sehari-hari (untuk dikerjakan dulu), atau semuanya sekaligus.
- Diuji `git apply` di atas base-src + seven.patch (pohon hasil identik). Belum dikompil/diuji di HP.
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A71 (15 Des 2026): sudut bulat player saat ditarik DIBATALKAN
- Permintaan user: bila tidak bisa dibuat rounded native (tembus ke halaman di belakang), batalkan dan kembalikan seperti yang lama.
- [x] `nowplaying.rs`: `round_top`, `PULL_RADIUS` (A67/A70) dan dua panggilannya di `overlay` dibuang. Sudut atas player kembali siku seperti sebelum A67. Tarikan yang mengikuti jari + lempar cepat (A65) tidak diubah.
- Catatan: pertanyaan A70 (jalur latar mana yang dibulatkan) tidak jadi dikerjakan. Bila nanti mau sudut bulat tembus sungguhan, itu butuh tiap jalur latar player dibulatkan sendiri (shader `art_bg.paint`, `paint_grid`, scrim, `paint_cover_fill`/`faded_cover`, klip video, `rect_filled`).
- Diuji `git apply` di atas base-src + seven.patch (pohon hasil identik), kurung seimbang. Belum dikompil. Risiko build sangat rendah (hanya penghapusan; `page_ground` dan `Color32` masih dipakai di tempat lain).
- [ ] User: ganti `android.patch` + `progress-android.md`.

### Sesi A72 (15 Des 2026): Search portrait: Top Results tak bisa digeser, daftar lagu terpotong
- Laporan user (+screenshot Search "akad", +rekaman layar): baris Top Results tidak bisa digeser ke samping; daftar lagu (Songs) terpotong di kanan (judul panjang dan durasi); minta bagian lain yang terpotong di portrait ikut disesuaikan.
- Penyebab (satu akar): `pages.rs::search` menaruh Top Results di `ui.horizontal_top` biasa dengan tile minimal 260 pt x sampai 3 tile (> lebar HP 360 pt). Baris itu tidak punya scroll, dan egui melebarkan `max_rect` region ke apa pun yang meluber, jadi SEMUA baris di bawahnya (Songs, dst.) ikut dihitung selebar baris itu dan terpotong di tepi layar.
- [x] `pages.rs::search`: di portrait Top Results = `h_scroll("s-tops")` (geser jari, bukan panah), lebar tile 86% lebar halaman (250..340 pt) supaya tile berikutnya mengintip, jarak 12 pt. Desktop/landscape tetap baris lama.
- [x] Artist page (`pages.rs::artist`): "Latest Release" dan "Top songs" berdampingan butuh 2 x 300 pt (meluber di HP); di portrait kini ditumpuk (release dulu, lalu Top songs). Tanda tangan artis di samping bio (min 220 + 120 + 32 pt) dimatikan di portrait (bio saja).
- [x] `browse_grid` (kategori Search kosong): lebar minimal brick 160 -> 100 pt di portrait supaya tidak melebihi layar sempit.
- Tidak diubah: rak lain sudah `h_scroll`/kolom pas lebar (`card_row_shape`, `feed_tile`, grid portrait 2 kolom).
- Tidak jelas: di screenshot, baris di bawah chip "Online/In Library" hanya menampilkan teks tanpa sampul/judul rak; kemungkinan akibat tile yang meluber di atas, belum tentu. Bila setelah build masih begitu, kirim screenshot lagi.
- Diuji `git apply` di atas base-src + seven.patch (pohon hasil identik). Belum dikompil/diuji di HP. Risiko build: `ui.vertical(&mut top_block)` / `ui.horizontal_top(&mut top_block)` dengan closure `FnMut` yang menangkap `acts`, `rows`, `app.liked` (sama seperti sebelum dibungkus; tidak dipakai lagi setelah if/else).
- [ ] User: ganti `android.patch` + `progress-android.md`, push, pasang, cari "akad" di portrait: geser Top Results, cek daftar Songs, buka halaman artis.

### Sesi A73 (15 Des 2026): tab bar dan mini player menyusut saat scroll di SEMUA halaman
- Permintaan user: animasi tab bar + mini player (A58) jangan hanya di Home, tapi di semua tempat.
- [x] `tabbar.rs::follow_scroll(ctx, page, offset, max)`: parameter `home: bool` diganti kunci halaman (`u64`); tidak ada lagi syarat Home. `Follow` punya field `page`: begitu halaman berganti, hitungan dimulai dari awal (`last`, `run`, `drawn_in` direset), supaya offset halaman lama tidak dianggap gerak scroll di halaman baru dan bar langsung keluar penuh di halaman baru.
- [x] `pages.rs::page`: memanggil `follow_scroll` dengan hash `Page` (tiap album/pencarian/playlist = kunci sendiri) untuk SEMUA halaman. Aturan geser tidak berubah: arah > 24 pt, kembali ke atas (offset < 8) = bar keluar, tarikan lewat ujung tidak dihitung, tap lingkaran membuka bar.
- Tidak diubah: `drawn_in_bar`, `shell::compact_player`, animasi 0,28 dtk.
- Diuji `git apply` di atas base-src + seven.patch (pohon hasil identik), kurung seimbang. Belum dikompil/diuji di HP. Risiko build rendah (`Page: Hash` sudah diturunkan; `DefaultHasher` dari std).
- Risiko tampilan: halaman dengan daftar pendek yang bisa di-scroll sedikit akan ikut menyusutkan bar saat digeser > 24 pt; halaman yang tidak bisa di-scroll tidak terpengaruh.
- [ ] User: ganti `android.patch` + `progress-android.md`, pasang, scroll Library, Search, Settings, album/playlist, artis: bar menyusut saat scroll turun, kembali saat scroll naik atau pindah halaman.

### Sesi A74 (15 Des 2026): "You're offline" / "You're back online" muncul tiap kembali dari aplikasi lain
- Laporan user: pindah ke aplikasi lain lalu kembali, selalu muncul "You're offline" lalu "You're back online", seolah internet app putus saat ditinggal.
- Penyebab (dugaan kuat dari kode, belum dibuktikan di HP): `offline.rs` punya thread `net-watch` yang tiap beberapa detik membuka TCP ke 1.1.1.1/8.8.8.8/9.9.9.9 (timeout 1,2 dtk) dan menyatakan offline setelah 2 kegagalan berturut-turut. Saat app di belakang, proses bisa dibekukan/jaringannya dibatasi Android (apalagi bila musik tidak sedang diputar: `SevenService` hanya jalan saat `playing`); begitu kembali, jaringan butuh beberapa detik, dua cek pertama gagal, jadi dinyatakan offline (dan `switch_to_downloads` ikut mengalihkan putaran ke unduhan), lalu cek berikutnya lolos = "back online".
- [x] `offline.rs`: thread `net-watch` kini (1) mengenali kembalinya app ke depan (`in_front()` = `layout::drawing()` di Android, selalu true di desktop) dan lap yang terlalu lama (> 20 dtk = proses dibekukan), lalu memberi masa tenang `SETTLE` 12 dtk: selama itu kegagalan tidak dihitung sebagai offline dan timeout TCP dinaikkan 1,2 -> 2,5 dtk; (2) tidak pernah menyatakan offline selagi jendela tidak di depan (tidak ada yang melihat); (3) sisanya sama: dua kegagalan berturut-turut = offline. Gangguan sungguhan tetap diumumkan, paling lambat ~12 dtk setelah kembali ke depan. `reachable` menerima timeout.
- Tidak diubah: `SevenService.java` (foreground service + wake/wifi lock hanya saat musik main), tampilan notifikasi, tombol Retry.
- Belum dikompil/diuji di HP. Diuji `git apply` di atas base-src + seven.patch (pohon hasil identik). Risiko build rendah (`Instant`, cfg `android`).
- Bila setelah build notif masih muncul tiap kembali, atau data benar-benar tidak termuat (bukan hanya notif): kemungkinan jaringan app memang dicegat Android saat musik tidak main. Langkah berikut: biarkan `SevenService` (foreground + `WifiLock`) hidup juga saat app dibuka tanpa musik, atau minta user mengecualikan Seven dari pembatasan baterai.
- [ ] User: ganti `android.patch` + `progress-android.md`, pasang, tinggalkan app 30 detik sampai beberapa menit (musik main dan musik jeda), kembali: notifikasi offline tidak boleh muncul.

### Sesi A75 (15 Des 2026): notifikasi media: geser waktu (seek bar), tombol repeat dan favorit
- Permintaan user (+video aplikasi Mochy): kartu notifikasi/dynamic bar sebelumnya hanya prev/play/next; harus bisa geser waktu lagu, ada tombol repeat dan favorit seperti Mochy.
- [x] `MediaBridge.java`: `ACTION_SEEK_TO` ditambahkan ke aksi sesi + `onSeekTo(pos)` (simpan di `seekMs`, event 7, posisi bar langsung diperbarui). Tombol khusus sesi `repeat` dan `like` (`PlaybackState.addCustomAction`, `onCustomAction` -> event 8 / 6). `state()` dipecah: `publishState()` membangun PlaybackState (posisi, aksi, tombol khusus), `post()` membangun notifikasi. Notifikasi (Android <13 membangun kartu dari tombol ini): repeat, prev, play/pause, next, favorit; compact view tetap prev/play/next. Metode baru: `takeSeek()` (ms, sekali), `repeatMode(int)` (0 off, 1 all, 2 one), `liked()` kini juga memperbarui kartu (tidak hanya widget). Ikon dicari lewat `getIdentifier("ic_n_*")`; bila tidak ada (APK polos tanpa widget-res) tombolnya dilewati.
- [x] Ikon baru di `widget-res/drawable/`: `ic_n_repeat` (mati, 45% putih), `ic_n_repeat_on` (all), `ic_n_repeat_one`, `ic_n_star` (belum favorit), `ic_n_star_on` (favorit). Tidak perlu ubah `build.yml` (seluruh `widget-res/` sudah disalin ke `src/res/`).
- [x] `android.patch` (`src/android/media.rs`): `MediaControlEvent::Seek(u64 ms)` dan `::Repeat`; `poll_loop` membaca kode 7 (ambil `takeSeek`) dan 8; `Media::set_repeat(mode)` mengirim mode ke Java hanya saat berubah. `ui/mod.rs::run_logic`: `m.set_repeat(...)` dari `queue.repeat` tiap frame (Off/All/One -> 0/1/2). `ui/responses.rs`: `Seek` -> `Action::Seek(detik)` (jalur seek yang sama dengan seek bar di player), `Repeat` -> putar Off -> All -> One -> Off (sama dengan tombol repeat di player; tersimpan lewat `save()`). Favorit memakai event `Like` yang sudah ada (tidak ada kode favorit baru).
- Catatan: seek bar di kartu notifikasi itu sendiri baru ada di Android 13+ (di bawahnya hanya di panel Quick Settings Android 11+). Dari 13 ke atas, tombol kartu dibangun dari sesi (prev/play/next + repeat + favorit); posisi tombol khusus diatur sistem.
- Diuji: `android.patch` baru diterapkan di atas base-src + seven.patch (pohon identik dengan hasil edit). `MediaBridge.java` hanya cek sintaks (tidak ada android.jar di sini). Rust BELUM dikompil (tanpa jaringan/dependensi); risiko build rendah (pola jni sama dengan `poll`: `.j()?` untuk long).
- Risiko runtime: bila setelah build tombol repeat/favorit tidak muncul di kartu, kemungkinan ikon `ic_n_*` tidak ikut ke APK (cek langkah "Add the home screen widgets"); bila geser waktu tidak berpengaruh, kirim log `media`.
- [ ] User: ganti `android.patch`, `MediaBridge.java`, `progress-android.md`; TAMBAHKAN 5 file `widget-res/drawable/ic_n_*.xml` (ke folder `widget-res/drawable/` di repo); `build.yml` tidak berubah. Push, pasang, putar lagu lalu keluar app: geser waktu di kartu, tekan repeat (off -> all -> one), tekan bintang (cek juga di app), dan lihat notifikasi di layar kunci.

### Sesi A76 (15 Des 2026): tulisan numpuk di baris lagu (portrait) + tombol kepotong
- Laporan user (+screenshot Search "billy"): di baris lagu, "526M plays" menimpa durasi ("1:53"); minta cari kemungkinan serupa dan perbaiki tombol yang kepotong di portrait.
- Penyebab: `widgets.rs::track_row` menaruh kolom plays di `x + avail*0.82` tanpa batas lebar; pada HP `avail` ~230 pt, jadi sisa 18% (~40 pt) tak cukup untuk teks ~80 pt dan menimpa durasi.
- [x] `track_row`: kolom plays hanya bila `avail >= 470` pt (desktop/landscape lebar); di bawah itu plays ikut di baris artis ("Artis • 526M plays", dipotong titik-titik oleh `linked_text`). Posisi kolom juga dijepit: tidak pernah melewati `right - dur_w - lebar_teks - 6`. Berlaku untuk semua daftar lagu (Search, album, playlist, Library, antrean).
- [x] Tombol kepotong: `ui.horizontal` yang berisi beberapa pill diganti `horizontal_wrapped` (turun ke baris kedua, bukan meluber): Library > Uploads ("Upload music" + "Shuffle"), halaman Local ("Play", "Shuffle", "Scan device"), tombol Save proxy + keterangannya. Baris tombol kredit di About (pill link terpusat) kini terpusat bila muat, dibungkus bila tidak.
- Diperiksa, tidak diubah (muat di ~330 pt): baris header album/playlist (circle 44 + pill Play), baris playlist Library (shuffle + Play + Select + cari), `setting_row` (sudah menumpuk kontrol di portrait).
- Belum dikompil/diuji di HP (tanpa dependensi di sini). `git apply` di atas base-src + seven.patch: pohon identik. Risiko build rendah: `col_plays: Option<&String>` di `match`, closure `line` di About.
- [ ] User: ganti `android.patch` + `progress-android.md` (MediaBridge.java, ikon `ic_n_*`, build.yml dari A75 tetap), push, pasang. Cek Search "billy" (plays tak menimpa durasi), Library > Uploads, Local, About (tombol kredit). Bila masih ada yang kepotong, kirim screenshot halamannya.

### Sesi A77 (15 Des 2026): seek bar kartu notifikasi mati, bintang tidak berubah
- Laporan user (+screenshot kartu di layar kunci): kartu menampilkan repeat, prev, pause, next, bintang, tapi seek bar mati (garis rata, tidak bisa digeser) dan bintang dipencet tidak mengubah apa pun.
- Penyebab seek bar (dugaan kuat): `Media::set_track` mengirim `track.duration` dari daftar (sering `None` untuk hasil Search), jadi `METADATA_KEY_DURATION` tidak diisi dan sistem menggambar bar tak aktif.
- [x] `media.rs`: `Media::set_length(Option<Duration>)` dipanggil tiap frame dari `ui/mod.rs` (`audio.status.duration()`), mengirim panjang lagu SEBENARNYA ke Java hanya saat berubah (direset tiap `set_track`). `MediaBridge.java`: `duration(long ms)` memperbarui metadata + notifikasi; metadata dipisah ke `publishMetadata()`.
- Bintang: jalur kode tidak berubah (event 6 -> `MediaControlEvent::Like` -> `Action::Like`). `Action::Like` MENOLAK bila `!logged_in` (hanya toast "Sign in to like songs" di dalam app, tak terlihat dari kartu). Belum ada bukti penyebabnya; perlu jawaban user: apakah bintang di player app bekerja dan apakah sudah login Google di build ini.
- Belum dikompil/diuji di HP. `git apply` di atas base-src + seven.patch: pohon identik; Java hanya cek sintaks.
- [ ] User: ganti `android.patch`, `MediaBridge.java`, `progress-android.md`; ikon dan `build.yml` tetap. Tes: putar lagu hasil Search, cek seek bar di kartu (bisa digeser, posisi mengikuti). Jawab soal bintang (login + bintang di app).

### Sesi A78 (15 Des 2026): bintang di kartu notifikasi masih tidak berubah
- Laporan user: seek bar kini muncul dan bisa digeser (muncul setelah ganti-ganti lagu), tetapi bintang favorit dipencet tetap tidak berubah. User belum menjawab: sudah login Google? bintang di app bekerja?
- Penelusuran kode: jalur bintang kartu = event 6 -> `MediaControlEvent::Like` -> `Action::Like`, sama dengan bintang di player app; tak ditemukan bug. Satu-satunya penolakan diam-diam: `Action::Like` return bila `!logged_in` (toast hanya di dalam app).
- [x] Alat diagnosis: `MediaBridge.say(String)` (Toast sistem) + `media::say`. `responses.rs` Like: bila belum login, toast "Sign in to like songs" muncul dari kartu. Jadi: toast muncul = belum login; tidak ada toast tapi bintang tetap = event/pembaruan ikon tak sampai (kirim info + versi Android/HP).
- Belum dikompil/diuji. `git apply` diuji (pohon identik).
- [ ] User: ganti `android.patch`, `MediaBridge.java`, `progress-android.md`; pencet bintang di kartu dan laporkan apakah toast muncul; cek juga bintang di player app.

### Sesi A79 (15 Des 2026): seek bar kartu kembali ke 0 saat bintang/repeat ditekan
- Laporan user: bintang ternyata aman (tadi belum login). Masalah baru: tiap bintang dipencet (sudah/belum favorit) seek bar di notifikasi lompat ke 0.
- Penyebab: `MediaBridge.publishState()` memakai `positionMs` terakhir yang dilaporkan Rust (Rust hanya melapor saat posisi melompat > 1,5 dtk; sisanya sistem menggerakkan bar sendiri). Perubahan favorit/repeat/durasi membangun ulang PlaybackState dengan posisi basi itu + waktu sekarang.
- [x] `MediaBridge.java`: `positionAt` (elapsedRealtime saat posisi dilaporkan / di-seek); `publishState()` menghitung posisi kini = `positionMs + (sekarang - positionAt)` bila sedang main (dibatasi durasi). Dampak sama: perubahan repeat dan durasi tidak lagi mereset bar.
- Hanya `MediaBridge.java` dan `progress-android.md` yang berubah (`android.patch` tetap dari A78). Belum diuji di HP; Java hanya cek sintaks.
- [ ] User: ganti `MediaBridge.java` + `progress-android.md`; tes: lagu main beberapa detik, tekan bintang dan repeat: bar harus lanjut, tidak ke 0.

### Sesi A80 (16 Des 2026): transfer Spotify (onboarding & Settings) kepotong di portrait + audit teks/tombol kepotong
- Laporan user (+screenshot onboarding): kartu "Transfer from Spotify" kepotong di kanan: judul, teks, kotak link, pill "Sign in to Spotify", dan pill "Sign in to YouTube Music" meluber keluar kartu.
- Penyebab utama: judul 30 pt di `ui.horizontal` tidak membungkus. egui melebarkan `max_rect` kolom ke apa pun yang meluber, jadi SEMUA kartu di bawahnya ikut melebar dan terpotong clip area onboarding. Bar bawah (Sign in YTM + Continue) ~293 pt di area ~268 pt.
- [x] `transfer.rs`: helper `narrow(ui)` (portrait atau lebar < 520) dan `dim()` kini membungkus. Setup: judul 22 pt + wrap. Destination: tinggi baris tumbuh sesuai teks (5 baris, bukan 2 lalu "…"). Running: header/tombol menumpuk, kartu progres membungkus, statistik 2 kolom, tab `horizontal_wrapped`, baris lagu versi portrait (cover, nama, hasil match di bawah nama, status di kanan; header kolom disembunyikan). Review: header/tombol menumpuk, "Search Seven" di bawah label, tombol utama selebar baris, kandidat tanpa tag (jenis di depan meta), banner "Back to transfer" di bawah. Done: cover 88 + judul wrap, tombol di bawah, daftar "not added" tanpa kolom alasan (alasan di bawah artis). Settings > Import: baris tinggi 112, teks penuh, tanpa pill Open (tombol bawah sudah ada).
- [x] `onboarding.rs` (langkah import): margin 14 di kartu sempit; bila belum login dan kartu < 520 pt, "Sign in to YouTube Music" dan "Continue" jadi dua baris (Continue di bawah).
- Belum dikompil/diuji di HP (tanpa cargo di sini). Kurung/kurawal seimbang, nama fungsi/tipe dicocokkan dengan kode asli. `git apply` di atas base-src + seven.patch: pohon identik. Risiko build: `egui::Label::wrap()` (dipakai pertama kali di sini; `truncate()` sudah dipakai), `widgets::galley` dipakai di `song_row`.
- Belum diaudit: halaman lain di luar transfer/onboarding (sebelum A76 sudah dicek banyak halaman, lihat A15/A72/A76).
- [ ] User: ganti `android.patch` + `progress-android.md` (file lain tetap dari A79), push, pasang. Cek: onboarding > Import (portrait), Settings > Import, jalankan transfer sampai Review & Done. Bila ada yang masih kepotong, kirim screenshot.

### Sesi A81 (16 Des 2026): transisi mulus lirik -> artwork penuh (portrait), seperti rekaman referensi Apple Music
- Permintaan user (+rekaman referensi iOS): saat lirik hidup dan artwork kecil di header diketuk, lirik memudar, artwork tumbuh dari pojok kiri atas jadi sampul penuh, judul + tombol meluncur turun, kontrol (seek, transport, baris tombol) muncul. Sebelumnya A52 hanya berpindah tab seketika.
- [x] `nowplaying/phone.rs` (portrait): satu angka `k` (0 = header + sleeve, 1 = sampul penuh) dari `theme::anim_bool("np-phone-art", art, 0.6)` (~0,4 dtk, ease-out). Dengan `k`: rect sampul (sleeve 52 -> full-bleed), radius sudut 9 -> 0, posisi judul/artis/bintang/titik tiga, ukuran font judul 18 -> 22 dan artis 14,5 -> 17, lebar teks. Fade kaki sampul (`faded_cover(.., fade, radius, px)`) baru tumbuh di paruh kedua gerakan, jadi akhirnya persis seperti sebelumnya.
- Panel (lirik / Up next) tidak langsung hilang: tab terakhir diingat (`np-phone-last-panel`) dan panel digambar dengan `multiply_opacity(panel_vis)`, `panel_vis = 1 - smoothstep(k / 0.5)` (hilang di paruh pertama; kebalikannya muncul di paruh kedua saat Art -> Lirik). Kontrol: `calm = awake + (1 - awake) * k` saat tab lirik, jadi bangun/naik bersama sampul.
- `widgets.rs`: `paint_cover_morph` (cover crop + sudut bulat + ukuran fetch TETAP, supaya tidak ada unduhan baru/blank di tengah gerakan). Di keadaan header, sampul besar di-`preload_cover` agar siap saat diketuk. Gerak kebalikan (tombol lirik di bawah) memakai gerakan yang sama.
- Landscape tidak diubah. Belum dikompil/diuji di HP (tanpa cargo); kurung seimbang, `git apply` di atas base-src + seven.patch menghasilkan pohon identik. Risiko build: `faded_cover` ganti tanda tangan (satu-satunya pemanggil sudah disesuaikan).
- [ ] User: ganti `android.patch` + `progress-android.md` (file lain tetap), push, pasang. Tes: lirik hidup -> ketuk artwork kecil (harus mulus seperti rekaman), lalu tombol lirik di bawah (gerak balik), juga saat player sedang istirahat (kontrol memudar) dan saat Up next terbuka. Bila sampul sempat blur/kedip di awal, kirim rekaman.

### Sesi A82 (16 Des 2026): lagu berhenti tiba-tiba, lalu semua lagu muter terus tanpa suara
- Laporan user (+rekaman, WiFi aman): lagu berhenti di 0:48, lagu berikutnya (Next) hanya spinner, waktu tetap 0:48, tidak ada suara. Di rekaman, lagu ke-2 dan ke-3 juga menampilkan 0:48 / spinner.
- Penyebab (dari kode, tanpa log HP): `StreamReader::read` menunggu blok dengan `Condvar::wait` TANPA batas waktu, dan dipanggil dari thread callback audio (decoder dibaca di sana). Bila satu blok tidak pernah datang dan tidak ada error (koneksi macet, retry berlapis ~3 menit, worker mati, refresh URL 403 yang menggantung), thread callback tertahan selamanya. Lalu Next/Stop -> `player.clear()` di thread audio menunggu callback itu (rodio `clear` tidur sampai antrean habis) -> thread audio ikut terkunci: `status.set_position(0)` di bawah `clear()` tak pernah jalan (itu sebabnya 0:48 tidak ter-reset) dan `Start` lagu baru tak pernah diproses (spinner selamanya). Mesin audio mati sampai app dimatikan.
- [x] `stream.rs`: (1) `read` kini `wait_timeout` per 1 dtk; bila 25 dtk tak ada blok yang datang di mana pun (`Inner.progress`, diisi tiap `put` dan saat reader dibuka), stream digagalkan (`fail`) dan `read` mengembalikan error. Decoder berhenti, thread callback bebas, dan jalur lama `Interrupted` -> `recover` membuka ulang lagu dari stream baru di posisi terakhir (3 kali, lalu toast "Lost the connection..."). (2) `download`: setelah semua worker selesai tapi blok masih kurang tanpa error (worker mati/panic), stream digagalkan, tidak dibiarkan menunggu. (3) `UrlSlot::renew`: `refresh()` (dipegang semua worker lewat mutex) dibatasi 25 dtk.
- [x] `backend.rs`: `open_stream_within` (batas 45 dtk) untuk pemutaran, jadi pencarian stream yang menggantung berakhir sebagai error (toast + lewati) dan bukan spinner abadi.
- [x] `ui/responses.rs`: pengaman terakhir: bila satu lagu `buffering` > 60 dtk dan belum benar-benar mulai, spinner dihentikan, toast "This song isn't starting. Press play to try again.", dan Play memutarnya dari awal (`resume_at = 0`). Tidak aktif bila lagunya sudah mulai saat app tak tergambar.
- JUJUR: penyebab AWAL macetnya aliran di 0:48 belum terbukti (bisa throttling/403 googlevideo, koneksi putus-nyambung, refresh URL gagal). Perbaikan ini membuat macet seperti itu pulih sendiri (~25 dtk) dan tidak lagi mengunci seluruh mesin audio. Bila masih sering macet, kirim log (cari baris `stream stalled`, `playback interrupted`, `range ...: retry`, `stream URL refresh failed`).
- Belum dikompil/diuji di HP (tanpa cargo). Kurung seimbang; `git apply` di atas base-src + seven.patch menghasilkan pohon identik. Risiko build: `thread_local!` dengan `const {}` dan `Cell::get` (Rust >= 1.73), `Condvar::wait_timeout`.
- [ ] User: ganti `android.patch` + `progress-android.md` (file lain tetap), push, pasang. Tes: putar beberapa lagu; saat macet, lagu harus pulih sendiri (jeda sampai ~25 dtk lalu lanjut dari posisi yang sama) dan Next tidak lagi membuat spinner abadi.

### Sesi A83 (16 Des 2026): teks menumpuk di rak pertama Home (Rain + Feels), portrait
- Laporan user (+screenshot): kartu rak pertama menaruh judul dan artis di atas sampul, padahal sampulnya sendiri sudah bertulisan, jadi tulisannya bertumpuk. Diminta sama seperti rak bawah (Monsoon melancholy: sampul polos, judul dan artis di bawah).
- Penyebab: `pages.rs` Home memberi rak pertama (`lead`) `Shape::Poster` (gaya Apple: nama tenggelam di sampul). Rak lain memakai `shelf_shape(cards)`.
- [x] `pages.rs`: di portrait (`layout::portrait()`) rak pertama juga memakai `shelf_shape`, jadi kartu persegi dengan teks di bawah. Landscape tidak diubah (tetap poster).
- Belum dikompil/diuji (satu baris logika). `git apply` di atas base-src + seven.patch: pohon identik. Catatan: "Jump back in" yang menimpa judul Home di atas screenshot itu soal terpisah, belum disentuh.
- [ ] User: ganti `android.patch` + `progress-android.md`, push, pasang, cek Home portrait. Kirim screenshot bila "Jump back in" di atas masih menimpa "Home".

### Sesi A84 (16 Des 2026): geser baris lagu: kanan = Add to queue, kiri = Play next
- Permintaan user (+rekaman referensi Spotify): di hasil pencarian, baris lagu bisa digeser; muncul tulisan aksi dan lagu masuk antrean. Mapping dari user: geser KANAN = Add to queue, geser KIRI = Play next (diputar tepat setelah lagu yang sedang jalan).
- Di referensi: baris menjadi kapsul gelap yang ikut jari; di sisi yang terbuka muncul pil kecil berikon, lalu membesar berwarna dan bertulisan saat sudah cukup jauh; dilepas = aksi jalan, baris kembali ke tempatnya.
- [x] `widgets.rs`: `track_row` kini pembungkus (`track_row_plain` = isi lama). Jari dibaca dari pointer (`press_origin`/`latest_pos`), BUKAN `Sense::drag`, supaya scroll vertikal daftar tetap jalan (pelajaran A48). Gerak dikunci horizontal bila > 12 pt dan |dx| > 1,5 |dy|; bila vertikal duluan, dibiarkan jadi scroll. Baris digambar di child Ui yang digeser (`slot.translate(dx)`); `swipe_reveal`: kapsul di belakang baris, pil di sisi terbuka (ikon `LIST_MUSIC` untuk Add to queue, `LIST_PLUS` untuk Play next); lewat `SWIPE_ARM` = 84 pt pil memakai warna aksen, dan tulisan ("Add to queue"/"Play next", lewat i18n) muncul begitu pil cukup lebar. Dilepas di atas ambang: `Action::Enqueue` (kanan) atau `Action::PlayNext` (kiri), keduanya sudah ada dan menampilkan toast. Tidak melewati ambang: baris kembali (peluruhan eksponensial, tanpa pantulan).
- `RowOpts.swipe` (baru; `Rows::opts` = true). Dimatikan untuk `song_grid` (Quick picks di Home: geseran sideways di sana menggulir rak) dan otomatis untuk baris pilih Spotify, mode pilih, dan baris antrean (`pick`, `selected`, `queue_move`, `queue_remove`). Berlaku di semua daftar lagu lain (hasil pencarian, playlist, album, artis, Liked, riwayat).
- Belum dikompil/diuji di HP (tanpa cargo). Kurung seimbang; `git apply` di atas base-src + seven.patch menghasilkan pohon identik. Risiko build: let-chain di awal `track_row` (sama gaya dengan kode lain), `UiBuilder::id_salt`, `Pos2: Default` untuk `RowSwipe`.
- Tidak ada getar (haptic) saat melewati ambang: belum ada helper getar di `layout.rs`; bisa ditambah lewat JNI bila diinginkan.
- [ ] User: ganti `android.patch` + `progress-android.md`, push, pasang. Tes di Search: geser kanan (harus Add to queue, toast "Added to queue"), geser kiri (Play next, toast "Playing next"), lepas sebelum ambang (kembali, tidak ada aksi), scroll vertikal biasa di atas baris (tidak boleh tersangkut), dan Quick picks di Home (tetap menggulir rak).

## Sesi 27 Des: perbaikan HLS (lagu berhenti) + font bawaan, sama seperti PC
- Hanya `android.patch` yang berubah; `seven.patch` di repo ini tidak diubah.
- [x] HLS: `src/hls.rs` baru, probe di byte 1.048.576, `Source::VisionOsHls`. Jika YouTube menolak data setelah 1 MiB, lagu diputar dari HLS (AAC 128). Penanganan macet `READ_STALL` tetap ada.
- [x] Font bawaan SF Pro Display; "Inter" tersimpan dipindah sekali; opsi "Theme's font" dihapus; Inter tetap ada.
- [x] PO token (cara Mochy, seperti PC): `src/android/potoken.rs`, WebView tak terlihat lewat JNI, jawaban dibaca dari `document.title` (tanpa file Java baru). Urutan: PO (Opus; AAC untuk download) lalu HLS; istirahat 5 menit bila gagal; token disimpan 1 jam.
- PO token BELUM diuji di HP. Log: `web player with PO token: <id>` atau `PO token route failed (...)`.
- [x] `cargo check --target aarch64-linux-android` lolos di sandbox (tanpa NDK asli, hanya cek). APK belum dibuild dan belum dites di HP.
- [x] Tema bawaan Dark untuk pemasangan baru (theme.rs, Appearance). Pilihan yang sudah tersimpan tidak diubah.

## Sesi 27 Des: fitur Search dari PC dibawa ke Android (android.patch saja)
- [x] Tab All/Songs/Videos/Albums/Artists/Playlists/In Library; kartu teratas (Artist/Song/Album/Playlist, rim Specular 26/27); urutan All: From your library, Songs, Albums, Artists, Playlists, Music Videos.
- [x] Playlist buatan pengguna ikut dicari; In Library mencari lagu disukai + download, playlist, album, artis.
- [x] Judul "Search"; halaman awal: roll, 2 riwayat ketikan, Recently Searched tetap; saat hasil di-scroll hanya tab yang tertahan.
- [x] Potrait: tab satu baris bisa digeser, kartu teratas ringkas, roll dan riwayat ditumpuk, tombol x riwayat selalu tampil.
- Tidak berlaku di Android: taskbar player/clock dan FPS menu dynamic island.
- [x] cargo check aarch64-linux-android lolos. APK BELUM dibuild/dites; filter playlist pengguna belum dites ke YouTube.

## Sesi 27 Des: updater dalam aplikasi (menggantikan keputusan 13 Des yang mematikannya)
- [x] Alur sama seperti Windows: push = artifact `SevenMusic.apk` untuk dites; tag `v*` = rilis otomatis (APK + RELEASE_NOTES.md), versi aplikasi dari tag. Versi awal v2.1.0.
- [x] android.patch: updatable di Android, aset `SevenMusic.apk`, `src/android/apk.rs` (salin ke Downloads lewat MediaStore, buka pemasang; izin REQUEST_INSTALL_PACKAGES; Android < 10 membuka halaman rilis), Settings > Updates, catatan versi di sidebar (landscape), popup + kartu kecil (potrait), "What's new".
- [x] cargo check aarch64-linux-android lolos. APK, workflow, dan pemasangan BELUM dites. Uji: rilis v2.1.0, pasang manual, lalu rilis v2.1.1 dan update dari aplikasi.
- Kunci tanda tangan tetap seven-debug.keystore (ikut di android.patch): kalau repo publik, pertimbangkan kunci baru di GitHub Secrets.
- [x] Kartu What's new ("See all notes") disesuaikan untuk potrait: lebar mengikuti layar, di tengah, di atas tab bar. cargo check lolos, belum dites di HP.
- [x] 28 Des: kembali dari grup Settings tidak lagi menampilkan satu frame daftar di posisi atas (pergantian grup ditunda ke awal frame berikutnya, pages.rs). cargo check lolos, belum dites di HP.
- [x] 28 Des: APK update terhapus sendiri setelah update berhasil (salinan di Downloads dan folder updates), dicek saat aplikasi dibuka dengan versi berbeda (src/android/apk.rs, penanda update-handed). Tidak berlaku untuk APK yang diunduh manual. cargo check lolos, belum dites.
- [x] 28 Des: halaman Downloaded menampilkan progres tiap lagu yang sedang diunduh (sampul, judul, bar, persen). downloads::Active, Shared::percent, downloading_rows. cargo check lolos, belum dites di HP.
- [x] 28 Des: perbaikan riwayat ketikan Search yang tidak pernah tercatat (search_synced sudah diisi page_loaded); sekarang dicatat di page_loaded dan saat saran dipilih. cargo check lolos, belum dites.
- [x] 31 Des: bahasa Spanyol (src/i18n_es.rs, 3 tile di onboarding) dan "Animated player background" (pengganti Power saver, default on HANYA untuk install baru; yang update tetap pilihan tersimpan). cargo check Android lolos, belum dites di HP.
- Belum dibawa dari PC (atas pilihan user): tema di onboarding, opsi 15 detik, riwayat di bawah search bar.

## Sesi 2 Jan 2027: lirik Android disamakan dengan PC
- [x] Penyebab: android/turnstile.rs masih stub, jadi server lirik utama (Better Lyrics dkk) tidak pernah terpakai di HP. Sekarang WebView tak terlihat lewat JNI membuka halaman challenge dan membaca token (tanpa Java baru).
- [x] LyricsPlus + KuGou dipasang seperti PC.
- [ ] cargo check Android lolos; verifikasi Cloudflare dan kedua sumber BELUM dites di HP. Bila gagal, log: "better lyrics: lyrics verification ..." (sumber lain tetap jalan).

## Sesi 2 Jan: lagu tetap menyala setelah dihapus dari recent apps (tablet Redmi)
- Penyebab (dari kode): proses tidak mati saat activity ditutup; winit mengabaikan onDestroy sehingga thread Rust jalan terus, NativeActivity.onDestroy menunggu (notif tak merespons), buka lagi = layar hitam/ANR.
- [x] MediaBridge.java: lifecycle callback (onActivityPreDestroyed; <Android 10: onStop + isFinishing) mematikan proses dan notifikasi. SevenService.onTaskRemoved juga mematikan proses. Dua file Java di folder utama repo berubah; android.patch tidak.
- [ ] Java belum dikompil (tidak ada android.jar di sandbox) dan belum dites. Job app-apk continue-on-error: cek hijau.
- [x] 2 Jan: ikon sidebar landscape kembali ke ukuran PC (RAIL_SIZES); ukuran besar hanya tabbar potrait. Logo aplikasi baru: icon.png + icon_bg.png + build.yml.
