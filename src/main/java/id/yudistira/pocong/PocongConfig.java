package id.yudistira.pocong;

/** Semua angka pengaturan hantu. Ubah lalu build ulang. (1 detik = 20 tick) */
public final class PocongConfig {
	private PocongConfig() {}

	// ---- Jadwal teror malam ----
	/** Jeda antar kejadian teror untuk satu pemain (detik). */
	public static final int EVENT_MIN_SECONDS = 40;
	public static final int EVENT_MAX_SECONDS = 110;
	/** Jeda pertama setelah malam tiba / pemain masuk (detik). */
	public static final int FIRST_EVENT_MIN_SECONDS = 20;
	public static final int FIRST_EVENT_MAX_SECONDS = 60;

	/** Peluang pocong mengintip saat pemain mulai tidur (0.0 - 1.0). */
	public static final double SLEEP_EVENT_CHANCE = 0.5;
	/** Peluang chat palsu disusul pocong muncul di depan mata. */
	public static final double CHAT_FOLLOWUP_CHANCE = 0.6;
	/** Kecepatan minimal (blok/tick) yang dianggap "sedang jalan". Jalan biasa = ~0.2 */
	public static final double WALK_SPEED = 0.12;

	// ---- Bobot kejadian saat jalan malam (persen) ----
	public static final int WEIGHT_CHAT = 30;
	public static final int WEIGHT_FRONT = 25;   // sisanya = ngintip dari kejauhan

	// ---- Chat palsu ----
	/** Kalimat pertama = yang utama (70%). */
	public static final String[] CHAT_LINES = {
		"aku di belakang mu",
		"aku di belakang mu",
		"aku di belakang mu",
		"jangan noleh",
		"kamu bisa liat aku?",
	};

	// ---- Ngintip dari kejauhan ----
	public static final double PEEK_MIN_DIST = 20.0;
	public static final double PEEK_MAX_DIST = 30.0;
	/** Berapa lama pemain harus terus menatap sebelum pocong mengejar (tick). */
	public static final int STARE_TICKS_TO_CHASE = 60;
	/** Kalau pemain membuang muka segini lama, pocong pindah (teleport) lebih dekat. */
	public static final int RELOCATE_AFTER_LOOKAWAY_TICKS = 200;
	public static final int PEEK_LIFETIME_TICKS = 20 * 75;

	// ---- Mengejar (melompat) ----
	public static final double HOP_SPEED = 0.50;     // dorongan horizontal per lompatan
	public static final double HOP_HEIGHT = 0.42;    // dorongan vertikal
	public static final int HOP_COOLDOWN_TICKS = 4;  // jeda di tanah antar lompatan
	public static final int CHASE_MAX_TICKS = 20 * 35;
	public static final float CATCH_DAMAGE = 4.0f;

	// ---- Kutukan Pocong (serangan maut: tatapan + cahaya + warkop) ----
	/** Peluang tertangkap saat dikejar berubah jadi kutukan maut (1.0 = selalu). */
	public static final double CURSE_CHANCE_ON_CATCH = 1.0;
	/** Lama kutukan sebelum pemain mati (tick). 500 = 25 detik. */
	public static final int CURSE_TICKS = 20 * 25;
	/** Kalau pemain menatap pocong, waktu habis berapa kali lebih cepat. */
	public static final int CURSE_STARE_DRAIN = 2;
	/** Jarak awal pocong di depan pemain (blok) dan kecepatan merayap mendekat (blok/tick). */
	public static final double CURSE_START_DIST = 4.0;
	public static final double CURSE_CREEP_SPEED = 0.02;
	/** Berapa lama syarat selamat harus terpenuhi terus-menerus (tick). */
	public static final int CURSE_BREAK_TICKS = 60;
	/** Cara 2: tingkat cahaya blok (obor=14, lilin menyala sampai 12) di posisi pemain. */
	public static final int CURSE_LIGHT_LEVEL = 12;
	/** Cara 3: ada entity mod "warkop" (NPC warkop) dalam radius ini. */
	public static final double CURSE_WARKOP_RADIUS = 12.0;
	/** Cara 4 (ritual doa): ketik salah satu kata ini di chat. Butuh CURSE_DOA_NEEDED kali. */
	public static final String[] CURSE_DOA_WORDS = {
		"bismillah", "astaghfirullah", "audzubillah", "allahu akbar", "ayat kursi", "la ilaha illallah"
	};
	public static final int CURSE_DOA_NEEDED = 3;
	/** Jeda minimal antar doa yang dihitung (tick) supaya tidak bisa di-spam. */
	public static final int CURSE_DOA_COOLDOWN = 50;
	/** Tiap doa mendorong pocong mundur segini blok dan mengembalikan segini tick waktu. */
	public static final double CURSE_DOA_PUSHBACK = 2.5;
	public static final int CURSE_DOA_REFUND = 60;
	/** Cara 5 (kemenyan): api unggun menyala dalam radius ini dari pemain. */
	public static final int CURSE_FIRE_RADIUS = 4;
	/** Kutukan dibagi 3 fase. Semakin lanjut: kegelapan, mual, pocong merayap lebih cepat. */
	public static final double CURSE_PHASE2_CREEP_MULT = 1.5;
	public static final double CURSE_PHASE3_CREEP_MULT = 2.5;
	public static final String[] CURSE_PHASE_NAMES = {"Tanda", "Gelap", "Kafan"};
	/** Bisikan per fase: [fase][urutan]. Fase awal samar, fase akhir hampir terang-terangan. */
	public static final String[][] CURSE_WHISPERS = {
		{"kamu sudah kutandai...", "jangan tatap aku"},
		{"aku benci terang... aku benci api", "kemenyan... bukan untukku"},
		{"ucapkan namaNya... kalau kamu masih ingat", "atau pulanglah ke warkop... kalau sempat"},
	};

	// ---- v5: pocong tidak menempel terus ----
	/** Jeda setelah satu pertemuan dengan pocong (detik). Kalau pemain selamat dari kutukan, dikali SURVIVE_COOLDOWN_MULT. */
	public static final int ENCOUNTER_COOLDOWN_MIN_SECONDS = 120;
	public static final int ENCOUNTER_COOLDOWN_MAX_SECONDS = 240;
	public static final int SURVIVE_COOLDOWN_MULT = 2;
	/** Peluang pocong cuma "muncul sekilas" (jumpscare atmosfer, tidak mengejar). 0 = mati. */
	public static final double GLIMPSE_CHANCE = 0.3;
	/** Kalau ditatap segini lama, pocong sekilas langsung melenyap (tick). */
	public static final int GLIMPSE_STARE_TICKS = 25;
	public static final int GLIMPSE_LIFETIME_TICKS = 20 * 20;
	/** Kecepatan merayap saat pemain TIDAK menatap (blok/tick; 0.05 = 1 blok/detik). */
	public static final double CREEP_SPEED = 0.05;
	/** Pocong mulai mengejar kalau pemain lebih dekat dari ini (blok). */
	public static final double AGGRO_RANGE = 8.0;
	/** Berisik: berlari (sprint) dalam jarak NOISE_RANGE selama NOISE_TICKS tick -> dikejar. */
	public static final double NOISE_RANGE = 14.0;
	public static final int NOISE_TICKS = 50;
	/** Saat ditatap, kecepatan lompat dikali angka ini (1.0 = tidak melambat). */
	public static final double CHASE_STARE_SLOW = 0.7;
	/** Zona aman (cahaya/warkop/api unggun): pocong berhenti di jarak ini lalu hilang setelah SAFE_LINGER_TICKS. */
	public static final double SAFE_STOP_DIST = 6.0;
	public static final int SAFE_LINGER_TICKS = 200;
}
