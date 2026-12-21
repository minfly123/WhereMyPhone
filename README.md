# Where my phone?

Aplikasi Android gratis untuk membantu menemukan HP yang tertinggal melalui deteksi tepukan tangan.

## Fitur versi awal
- Tombol utama untuk mengaktifkan/menonaktifkan mode pencari.
- Deteksi tepukan melalui mikrofon.
- Alarm melalui kanal audio alarm Android.
- Lampu flash berkedip dengan jeda 500 ms (opsional).
- Notifikasi foreground dengan tombol berhenti.
- Halaman Tentang aplikasi dan identitas developer PiiZx.

## Catatan privasi dan batasan Android
Mikrofon hanya aktif setelah pengguna menekan tombol Aktifkan dan memberi izin. Layanan berjalan sebagai foreground service dengan notifikasi yang terlihat. Android tetap mengatur prioritas audio dan kebijakan Jangan Ganggu; aplikasi tidak menjamin dapat melewati mode senyap/DND. Volume alarm mengikuti batas yang diizinkan sistem. Izin kamera diperlukan untuk flash.

## Build APK
GitHub Actions membuat APK debug pada setiap push ke branch `main`, atau dapat dijalankan manual dari tab Actions.

Developer: PiiZx
