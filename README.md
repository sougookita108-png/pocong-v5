# Pocong Horror v5 (1.3.0) (Fabric, Minecraft Java 1.21.1)

Hantu pocong yang **hanya meneror di malam hari** (Overworld). Tidak spawn seperti mob biasa — diatur "sutradara teror"
yang memilih kejadian untuk tiap pemain secara acak.

## Kejadian teror (malam)

| Kejadian | Apa yang terjadi |
|---|---|
| **Chat palsu** | Tiba-tiba muncul chat `<namamu> aku di belakang mu` padahal tidak ada siapa-siapa, lalu terdengar langkah kaki mendekat dari belakang. 60% disusul kejadian "di depan mata". |
| **Di depan mata** | Saat kamu sedang jalan, pocong muncul mendadak tepat di depanmu -> jumpscare layar penuh. |
| **Ngintip dari kejauhan** | Pocong berdiri diam jauh (16-26 blok), badan miring seperti mengintip dari balik pohon/dinding. Kalau kamu membuang muka, ia **teleport** pelan-pelan mendekat. Kalau kamu **terus menatapnya (~2 detik)** ia **mengejar dengan melompat** (bukan teleport). Kena = jumpscare + 4 damage. |
| **Ngintip saat tidur** | Saat kamu tidur, pocong muncul di dekat ranjang, teleport makin dekat (detak jantung terdengar), lalu jumpscare dan kamu terbangun paksa. |

Pocong yang diserang saat ngintip/menyergap akan melenyap. Saat mengejar, ia bisa dipukul (HP 30).

## Kutukan Pocong (serangan maut, dirombak v4)
Kalau pocong **berhasil menangkapmu saat mengejar**, kamu dikutuk selama **25 detik**. Pocong berdiri di depanmu dan
merayap mendekat. Kutukan punya **3 fase** yang makin mencekam; kalau waktu habis -> jumpscare -> **kamu mati**.

| Fase | Waktu | Yang terjadi |
|---|---|---|
| **Tanda** | 0-8 dtk | Bisikan samar, langkah palsu di belakangmu, pocong merayap pelan. |
| **Gelap** | 8-16 dtk | Layar menggelap (Darkness), arwah melayang, suara gua, pocong merayap 1,5x lebih cepat. Petunjuk api & kemenyan. |
| **Kafan** | 16-25 dtk | Mual + lambat, jeritan di belakang, pocong 2,5x lebih cepat, 5 detik terakhir ada desir mencekam tiap detik. Petunjuk doa & warkop. |

Cara selamat (salah satu):

| Cara | Syarat |
|---|---|
| **Tatapan** | Berpaling sampai pocong keluar dari pandangan **sambil jongkok (Shift)** ~3 detik. Menatap pocong = waktu habis 2x lebih cepat. |
| **Cahaya** | Berdiri dekat cahaya terang (obor, lentera, lilin; cahaya blok >= 12) ~3 detik. |
| **Warkop** | Dalam radius 12 blok dari NPC mod warkop ~3 detik. |
| **Doa (BARU)** | Ketik doa di chat: `bismillah`, `astaghfirullah`, `audzubillah`, `allahu akbar`, `ayat kursi`, `la ilaha illallah`. Perlu **3 kali** (jeda 2,5 detik antar doa). Tiap doa mendorong pocong mundur 2,5 blok dan mengembalikan 3 detik waktu. |
| **Kemenyan (BARU)** | Berdiri dalam radius 4 blok dari **api unggun menyala** (biasa atau soul) ~3 detik. |

Pocong tidak bisa dipukul selama kutukan. Creative/Spectator tidak terkena. Semua angka ada di `PocongConfig.java` (`CURSE_*`).
Set `CURSE_CHANCE_ON_CATCH = 0` untuk mematikan kematian. Daftar kata doa bisa diubah di `CURSE_DOA_WORDS`.


## Perilaku v5 (pocong tidak menempel terus)
- **Jeda panjang:** setelah satu pertemuan dengan pocong, jeda 2-4 menit (`ENCOUNTER_COOLDOWN_*`). Selamat dari kutukan = jeda 2x lebih lama.
- **Satu pocong per pemain**, dan semua pocong hilang saat fajar (kecuali yang sedang menjalankan kutukan).
- **Muncul jauh** 20-30 blok. Awalnya diam; **merayap pelan (1 blok/detik) hanya saat tidak ditatap**.
- **Mengejar hanya jika:** ditatap ~3 detik, pemain lebih dekat dari 8 blok, atau berisik (lari/sprint dalam 14 blok ~2,5 detik).
- **Menyerah:** mengejar maksimal 35 detik, lalu menghilang.
- **Kecepatan:** lompatan dilambatkan (`HOP_SPEED` 0.50, kira-kira di antara jalan dan sprint) dan 30% lebih lambat saat ditatap.
- **Zona aman** (cahaya >= 12, radius 12 dari NPC warkop, radius 4 dari api unggun menyala): pocong tidak bisa menangkap, berhenti di jarak 6 blok, lalu hilang setelah 10 detik. Kejadian otomatis juga tidak muncul di zona aman.
- **Sekilas (glimpse):** 30% kemunculan hanya jumpscare atmosfer: kalau ditatap ~1 detik langsung hilang, tidak pernah mengejar (`GLIMPSE_CHANCE`).
- Perintah baru: `/pocong glimpse`. Perintah uji lain mengabaikan zona aman.

## Jumpscare
- 3 gambar wajah berbeda (kain kafan menempel di wajah, mulut menganga, mata melotot + senyum robek) berkedip cepat.
- Guncangan, glitch potongan layar, pemisahan warna merah/cyan, static, scanline, kilat putih/merah.
- Suara berlapis (semua suara vanilla), efek Blindness + Darkness + Slowness.
- Setelah jumpscare, wajah muncul sekilas 3 kali + detak jantung.

## Perintah uji (butuh OP)
```
/pocong chat    chat palsu + langkah kaki
/pocong front   pocong di depan mata + jumpscare
/pocong peek    pocong ngintip dari jauh (tatap terus = dikejar)
/pocong chase   langsung dikejar (lompat)
/pocong sleep   ngintip saat tidur (harus sedang tidur di ranjang, malam hari)
/pocong maut    langsung kena Kutukan Pocong
/pocong clear   hapus pocong aktif
```
Perintah ini mengabaikan waktu siang/malam dan mode Creative. Kejadian otomatis hanya jalan malam hari
untuk pemain Survival/Adventure.

## Cara build
**GitHub Actions:** push isi folder ini ke repo; workflow `.github/workflows/build.yml` otomatis build.
Ambil jar dari tab Actions -> artifact `pocong-horror`.

**Lokal:** JDK 21 dan Gradle 8.10+:
```
gradle build
```
Hasil: `build/libs/pocong-horror-1.2.0.jar`. Taruh di folder `mods` bersama **Fabric API**.

## Kustomisasi
- `PocongConfig.java`: jeda kejadian, peluang, kalimat chat, jarak ngintip, lama menatap, kecepatan lompat, damage.
- Gambar jumpscare: `textures/gui/jumpscare_1.png`, `_2.png`, `_3.png` (1024x1024) — boleh diganti gambarmu.
- Pocong spawn egg masih ada untuk uji coba (ia akan mengintip pemain terdekat).
