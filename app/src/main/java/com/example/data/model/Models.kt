package com.example.data.model

enum class AppLanguage(val code: String) {
    AR("ar"),
    EN("en")
}

enum class PrayerType(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val supportsAdhan: Boolean
) {
    FAJR("fajr", "الفجر", "Fajr", true),
    SUNRISE("sunrise", "الشروق", "Sunrise", false),
    DHUHR("dhuhr", "الظهر", "Dhuhr", true),
    ASR("asr", "العصر", "Asr", true),
    MAGHRIB("maghrib", "المغرب", "Maghrib", true),
    ISHA("isha", "العشاء", "Isha", true)
}

enum class CalculationMethod(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val fajrAngle: Double,
    val ishaAngle: Double?,
    val ishaFixedMinutesAfterMaghrib: Int? = null
) {
    UMM_AL_QURA("umm_al_qura", "أم القرى", "Umm Al-Qura", 18.5, null, 90),
    MWL("mwl", "رابطة العالم الإسلامي", "Muslim World League", 18.0, 17.0),
    EGYPTIAN("egyptian", "الهيئة المصرية", "Egyptian General Authority", 19.5, 17.5),
    KARACHI("karachi", "جامعة كراتشي", "Karachi", 18.0, 18.0),
    ISNA("isna", "ISNA (أمريكا الشمالية)", "ISNA", 15.0, 15.0),
    DUBAI("dubai", "دبي / الإمارات", "Dubai", 18.2, 18.2)
}

enum class AsrMadhab(val id: String, val nameAr: String, val nameEn: String, val shadowFactor: Int) {
    SHAFII("shafii", "الجمهور (الشافعي والمالكي والحنبلي)", "Standard (Shafi'i/Maliki/Hanbali)", 1),
    HANAFI("hanafi", "الحنفي", "Hanafi", 2)
}

enum class MuadhinVoice(val id: String, val nameAr: String, val nameEn: String, val pitch: Float, val rate: Float) {
    MAKKAH("makkah", "الحرم المكي", "Masjid Al-Haram (Makkah)", 0.94f, 0.78f),
    MADINAH("madinah", "الحرم النبوي", "Masjid An-Nabawi (Madinah)", 1.02f, 0.80f),
    EGYPT("egypt", "الأذان المصري", "Egyptian Classic", 0.88f, 0.75f)
}

enum class AdhanFormat(val id: String, val nameAr: String, val nameEn: String) {
    FULL("full", "أذان كامل", "Full Adhan"),
    TWO_TAKBIRS("two_takbirs", "تكبيرتان", "Two Takbirs")
}

data class CityInfo(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val countryAr: String,
    val countryEn: String,
    val latitude: Double,
    val longitude: Double,
    val timezoneOffsetHours: Double
)

data class PrayerTimeEntry(
    val type: PrayerType,
    val hour: Int,
    val minute: Int,
    val epochMillis: Long
)

data class PrayerTimesResult(
    val entries: List<PrayerTimeEntry>,
    val nextPrayer: PrayerType,
    val nextPrayerEpochMillis: Long,
    val qiblaDegrees: Double,
    val midnightHour: Int,
    val midnightMinute: Int,
    val lastThirdHour: Int,
    val lastThirdMinute: Int
)

enum class TafsirType(val id: String, val nameAr: String, val nameEn: String) {
    MUYASSAR("muyassar", "التفسير الميسر", "Al-Muyassar"),
    TANTAWI("tantawi", "التفسير الوسيط لطنطاوي", "Al-Wasit (Tantawi)")
}

enum class BookmarkType(val id: String, val nameAr: String, val nameEn: String) {
    READING("reading", "علامة قراءة", "Reading Mark"),
    MEMORIZATION("memorization", "علامة حفظ", "Memorization Mark")
}

data class SurahMeta(
    val number: Int,
    val nameAr: String,
    val nameEn: String,
    val transliteration: String,
    val ayahCount: Int,
    val isMakki: Boolean,
    val startPage: Int,
    val startJuz: Int
)

data class JuzMeta(
    val number: Int,
    val nameAr: String,
    val nameEn: String,
    val startSurah: Int,
    val startAyah: Int,
    val startPage: Int
)

data class AyahItem(
    val surahNumber: Int,
    val ayahNumber: Int,
    val pageNumber: Int,
    val juzNumber: Int,
    val textUthmani: String,
    val textSimple: String,
    val tafsirMuyassar: String,
    val tafsirTantawi: String
)

enum class DhikrCategory(val id: String, val nameAr: String, val nameEn: String) {
    MORNING("morning", "أذكار الصباح", "Morning"),
    EVENING("evening", "أذكار المساء", "Evening"),
    AFTER_PRAYER("after_prayer", "أذكار بعد الصلاة", "After Prayer"),
    SLEEP("sleep", "أذكار النوم", "Sleep"),
    QURAN_DUA("quran_dua", "أدعية قرآنية", "Quranic Duas"),
    COMPREHENSIVE_DUA("comprehensive_dua", "جوامع الدعاء", "Comprehensive Duas")
}

data class DhikrItem(
    val id: String,
    val category: DhikrCategory,
    val textAr: String,
    val referenceAr: String,
    val referenceEn: String,
    val translationEn: String,
    val repeatCount: Int
)

data class AllahName(
    val number: Int,
    val arabic: String,
    val transliteration: String,
    val meaningAr: String,
    val meaningEn: String
)

data class ScholarMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isStreaming: Boolean = false
)

enum class StudioTheme(val id: String, val nameAr: String, val nameEn: String) {
    EMERALD_ILLUMINATION("emerald_art", "زخرفة زمردية", "Emerald Illumination"),
    ANDALUSIAN_TWILIGHT("twilight_art", "أندلسي مسائي", "Andalusian Twilight"),
    ROYAL_SAPPHIRE("sapphire", "أزرق ملكي وذهب", "Royal Sapphire"),
    WARM_PARCHMENT("parchment", "رقّ مخطوط دافئ", "Warm Manuscript"),
    DESERT_SUNSET("desert", "غروب ذهبي", "Golden Dusk"),
    OBSIDIAN_MINIMAL("obsidian", "ليلي أنيق", "Obsidian Minimal")
}

enum class StudioAspectRatio(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val widthPx: Int,
    val heightPx: Int
) {
    SQUARE("1:1", "1:1", "1:1", 1080, 1080),
    PORTRAIT("3:4", "3:4", "3:4", 1080, 1440),
    CLASSIC("4:3", "4:3", "4:3", 1440, 1080),
    LANDSCAPE("16:9", "16:9", "16:9", 1600, 900),
    STORY("9:16", "9:16", "9:16", 1080, 1920)
}

enum class AiImageModelOption(
    val modelId: String,
    val labelAr: String,
    val labelEn: String
) {
    FLASH_IMAGE(
        "gemini-nano-banana-2.1",
        "Gemini Nano Banana 2.1 — فائق السرعة",
        "Gemini Nano Banana 2.1 — Ultra Fast"
    ),
    PRO_IMAGE(
        "gemini-3-pro-image",
        "Gemini 3 Pro Image — جودة عالية",
        "Gemini 3 Pro Image — High Quality"
    ),
    FLASH_LITE(
        "gemini-3.1-flash-lite-image",
        "Gemini 3.1 Flash-Lite Image — متوازن وسريع",
        "Gemini 3.1 Flash-Lite Image — Balanced"
    )
}

enum class QuranReciter(
    val id: String,
    val nameAr: String,
    val nameEn: String,
    val shortNameAr: String,
    val shortNameEn: String,
    val subtitleAr: String,
    val subtitleEn: String,
    val everyAyahFolder: String
) {
    ABDUL_BASIT(
        id = "abdul_basit",
        nameAr = "عبد الباسط عبد الصمد",
        nameEn = "Abdul Basit Abdul Samad",
        shortNameAr = "عبد الباسط",
        shortNameEn = "Abdul Basit",
        subtitleAr = "المصحف المرتل",
        subtitleEn = "Murattal",
        everyAyahFolder = "Abdul_Basit_Murattal_64kbps"
    ),
    ALAFASY(
        id = "alafasy",
        nameAr = "مشاري راشد العفاسي",
        nameEn = "Mishary Rashid Alafasy",
        shortNameAr = "العفاسي",
        shortNameEn = "Alafasy",
        subtitleAr = "تلاوة نقية",
        subtitleEn = "Murattal",
        everyAyahFolder = "Alafasy_128kbps"
    ),
    HUSARY(
        id = "husary",
        nameAr = "محمود خليل الحصري",
        nameEn = "Mahmoud Khalil Al-Husary",
        shortNameAr = "الحصري",
        shortNameEn = "Al-Husary",
        subtitleAr = "المصحف المرتل",
        subtitleEn = "Murattal",
        everyAyahFolder = "Husary_64kbps"
    ),
    MINSHAWI(
        id = "minshawi",
        nameAr = "محمد صديق المنشاوي",
        nameEn = "Mohamed Siddiq Al-Minshawi",
        shortNameAr = "المنشاوي",
        shortNameEn = "Al-Minshawi",
        subtitleAr = "المصحف المرتل",
        subtitleEn = "Murattal",
        everyAyahFolder = "Minshawy_Murattal_128kbps"
    );

    fun ayahUrl(surah: Int, ayah: Int): String {
        val s3 = surah.toString().padStart(3, '0')
        val a3 = ayah.toString().padStart(3, '0')
        return "https://everyayah.com/data/$everyAyahFolder/$s3$a3.mp3"
    }

    fun ayahCandidateUrls(surah: Int, ayah: Int): List<String> {
        val s3 = surah.toString().padStart(3, '0')
        val a3 = ayah.toString().padStart(3, '0')
        return listOf(
            "https://everyayah.com/data/$everyAyahFolder/$s3$a3.mp3",
            "https://verses.everyayah.com/data/$everyAyahFolder/$s3$a3.mp3"
        )
    }
}
