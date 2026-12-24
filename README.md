# BIT Miner Android — kerangka awal 0.1.0

## Build APK melalui GitHub
1. Unggah seluruh isi ZIP ini ke root repository GitHub (bukan folder ZIP sebagai satu file).
2. Commit ke branch `main`.
3. Buka tab **Actions** pada repository.
4. Pilih workflow **Build BIT Miner APK** lalu tekan **Run workflow** (atau tunggu build otomatis setelah push).
5. Setelah selesai, buka run yang berhasil, lalu unduh artifact **BIT-Miner-debug-APK**.

## Status yang harus dipahami
Ini adalah kerangka Android awal untuk menguji alur build APK. Tombol START NODE/STOP NODE hanya menjalankan/menghentikan layanan foreground contoh. Ini BELUM merupakan node blockchain/P2P BIT yang berfungsi, belum melakukan mining, belum menyinkronkan chain, dan belum menjalankan kanal pembayaran FLASH.

File HTML BIT Miner asli belum disertakan karena perlu diambil dari file sumber pengguna. Setelah tersedia, letakkan sebagai `app/src/main/assets/index.html` (ganti halaman contoh) sebelum build.


## App icon
The Android launcher icon now uses the original purple BIT coin SVG extracted from BIT-Miner-Flash-Network-v7.5. The icon is configured through android:icon and android:roundIcon.


Launcher icon correction: all legacy density icons and Android 8+ adaptive launcher icons are generated directly from the exact inline SVG in BIT-Miner-Flash-Network-v7.5 (header button `btnHeaderLogoInfo`). No recreated or approximate logo is used.
