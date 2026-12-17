# Fati-X Vid

Editor video untuk Android: potong dan gabung klip, teks, musik, filter, kecepatan, fade, lalu ekspor ke MP4 atau WebM. Semua diproses di HP, tanpa internet dan tanpa watermark.

## Build APK di GitHub

1. Upload seluruh isi folder ini ke repo GitHub (termasuk folder `.github`), di branch `main`.
2. Buka tab **Actions**. Workflow **Build APK** jalan otomatis setiap ada push, atau tekan **Run workflow**.
3. Setelah centang hijau, buka **Releases** di halaman utama repo dan unduh `Fati-X-Vid.apk`.

Kalau langkah Releases gagal karena izin, aktifkan **Settings > Actions > General > Workflow permissions > Read and write permissions**, lalu jalankan ulang. APK juga tersedia di bagian **Artifacts** pada hasil run.

## Build di komputer (Ubuntu 24.04)

```bash
sudo apt-get install -y aapt apksigner zipalign dalvik-exchange android-sdk-platform-23 default-jdk-headless
bash build.sh
# hasil: build/Fati-X-Vid.apk
```

## Struktur

| Folder / file | Isi |
|---|---|
| `web/index.html` | Tampilan dan logika editor (HTML, CSS, JavaScript) |
| `web/` lainnya | Font, mesin ekspor [Mediabunny](https://mediabunny.dev) dan encoder AAC, semuanya offline |
| `android/java/.../MainActivity.java` | WebView, pemilih file, simpan ke Galeri |
| `android/AndroidManifest.xml` | Nama paket, versi Android minimal (7.0) |
| `.github/workflows/build-apk.yml` | Build otomatis di GitHub Actions |

## Catatan

- Butuh Android 7.0 ke atas dengan Android System WebView versi baru.
- Di Android 10+ hasil ekspor masuk ke Galeri, folder `Movies/Fati-X Vid`. Di Android 7 sampai 9 kamu diminta memilih lokasi simpan.
- APK dikompilasi dengan alat Android dari paket Ubuntu (`aapt`, `dalvik-exchange`, `android.jar` API 23), target SDK 34.
- `keystore/fatix.keystore` (password `fatixvid`) adalah kunci tanda tangan untuk instal pribadi, supaya update bisa menimpa versi lama. Kunci ini terbaca oleh siapa pun yang bisa melihat repo. Kalau mau merilis ke publik atau Play Store, buat kunci baru yang dirahasiakan.
- Lisensi pustaka pihak ketiga ada di `web/licenses/`.
