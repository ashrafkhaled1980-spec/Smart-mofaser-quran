package com.example.data.network

import android.util.Log
import com.example.data.local.AyahDao
import com.example.data.local.AyahEntity
import com.example.data.seed.QuranStarterData
import com.example.util.ArabicNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val TAG = "QuranOfflineSync"

sealed interface OfflineDownloadState {
    data object Idle : OfflineDownloadState
    data class Downloading(val progressPercent: Int, val stageLabelAr: String, val stageLabelEn: String) : OfflineDownloadState
    data object Completed : OfflineDownloadState
    data class Error(val message: String) : OfflineDownloadState
}

class QuranOfflineSyncRepository(private val ayahDao: AyahDao) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _downloadState = MutableStateFlow<OfflineDownloadState>(OfflineDownloadState.Idle)
    val downloadState: StateFlow<OfflineDownloadState> = _downloadState.asStateFlow()

    val cachedPageCount: Flow<Int> = ayahDao.observeCachedPageCount()
    val totalAyahCount: Flow<Int> = ayahDao.observeTotalAyahCount()

    suspend fun ensureStarterSeeded() {
        withContext(Dispatchers.IO) {
            if (ayahDao.getTotalAyahCount() == 0) {
                ayahDao.insertAll(QuranStarterData.starterAyahs)
                return@withContext
            }
            // Non-destructive backfill for upgraded installs so starter Surahs always have English text & tafsirs
            for (seed in QuranStarterData.starterAyahs) {
                val existing = ayahDao.getAyah(seed.surahNumber, seed.ayahNumber)
                if (existing != null &&
                    (existing.textEn.isBlank() || existing.tafsirMuyassarEn.isBlank() || existing.tafsirTantawiEn.isBlank())
                ) {
                    ayahDao.updateEnglishFields(
                        surahNumber = seed.surahNumber,
                        ayahNumber = seed.ayahNumber,
                        textEn = seed.textEn,
                        tafsirMuyassarEn = seed.tafsirMuyassarEn,
                        tafsirTantawiEn = seed.tafsirTantawiEn
                    )
                }
            }
        }
    }

    suspend fun fetchPageIfMissing(page: Int) {
        withContext(Dispatchers.IO) {
            try {
                val count = ayahDao.getPageAyahCount(page)
                if (count > 0) {
                    if (ayahDao.getPageMissingEnglishCount(page) > 0) {
                        fetchEnglishForPageIfMissing(page)
                    }
                    return@withContext
                }

                val urlUthmani = "https://api.alquran.cloud/v1/page/$page/quran-uthmani"
                val urlMuyassar = "https://api.alquran.cloud/v1/page/$page/ar.muyassar"
                val urlWaseet = "https://api.alquran.cloud/v1/page/$page/ar.waseet"
                val urlSahihEn = "https://api.alquran.cloud/v1/page/$page/en.sahih"

                coroutineScope {
                    val uDeferred = async { fetchJsonString(urlUthmani) }
                    val mDeferred = async { fetchJsonString(urlMuyassar) }
                    val wDeferred = async { fetchJsonString(urlWaseet) }
                    val enDeferred = async { fetchJsonString(urlSahihEn) }

                    val uStr = uDeferred.await() ?: return@coroutineScope
                    val mStr = mDeferred.await()
                    val wStr = wDeferred.await()
                    val enStr = enDeferred.await()

                    val uAyahs = JSONObject(uStr).getJSONObject("data").getJSONArray("ayahs")
                    val mMap = parsePageAyahMap(mStr)
                    val wMap = parsePageAyahMap(wStr)
                    val enMap = parsePageAyahMap(enStr)

                    val entities = mutableListOf<AyahEntity>()
                    for (i in 0 until uAyahs.length()) {
                        val obj = uAyahs.getJSONObject(i)
                        val surahNum = obj.getJSONObject("surah").getInt("number")
                        val ayahNum = obj.getInt("numberInSurah")
                        val juzNum = obj.optInt("juz", 1)
                        val textUthmani = obj.getString("text")
                        val key = "$surahNum:$ayahNum"
                        entities.add(
                            AyahEntity(
                                surahNumber = surahNum,
                                ayahNumber = ayahNum,
                                pageNumber = page,
                                juzNumber = juzNum,
                                textUthmani = textUthmani,
                                textSimple = ArabicNormalizer.stripDiacritics(textUthmani),
                                tafsirMuyassar = mMap[key].orEmpty().ifBlank {
                                    "التفسير الميسر غير متوفر لهذه الآية حالياً."
                                },
                                tafsirTantawi = wMap[key].orEmpty().ifBlank {
                                    "التفسير الوسيط لطنطاوي غير متوفر لهذه الآية حالياً."
                                },
                                textEn = enMap[key].orEmpty()
                            )
                        )
                    }
                    if (entities.isNotEmpty()) {
                        ayahDao.insertAll(entities)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Page $page fetch skipped/failed: ${e.message}")
            }
        }
    }

    suspend fun fetchEnglishForPageIfMissing(page: Int) {
        withContext(Dispatchers.IO) {
            try {
                if (ayahDao.getPageAyahCount(page) == 0) {
                    fetchPageIfMissing(page)
                    return@withContext
                }
                if (ayahDao.getPageMissingEnglishCount(page) == 0) return@withContext
                val enStr = fetchJsonString("https://api.alquran.cloud/v1/page/$page/en.sahih") ?: return@withContext
                val enMap = parsePageAyahMap(enStr)
                for ((key, textEn) in enMap) {
                    if (textEn.isBlank()) continue
                    val parts = key.split(":")
                    val s = parts.getOrNull(0)?.toIntOrNull() ?: continue
                    val a = parts.getOrNull(1)?.toIntOrNull() ?: continue
                    ayahDao.updateEnglishText(s, a, textEn)
                }
            } catch (e: Exception) {
                Log.w(TAG, "English page $page backfill failed: ${e.message}")
            }
        }
    }

    suspend fun fetchEnglishForSurahIfMissing(surahNumber: Int) {
        withContext(Dispatchers.IO) {
            try {
                val surahCount = ayahDao.getSurahAyahCount(surahNumber)
                if (surahCount == 0 || ayahDao.getSurahMissingEnglishCount(surahNumber) == 0) return@withContext
                val enStr = fetchJsonString("https://api.alquran.cloud/v1/surah/$surahNumber/en.sahih") ?: return@withContext
                val ayahs = JSONObject(enStr).getJSONObject("data").getJSONArray("ayahs")
                for (i in 0 until ayahs.length()) {
                    val obj = ayahs.getJSONObject(i)
                    val ayahNum = obj.getInt("numberInSurah")
                    val textEn = obj.optString("text", "")
                    if (textEn.isNotBlank()) {
                        ayahDao.updateEnglishText(surahNumber, ayahNum, textEn)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "English surah $surahNumber backfill failed: ${e.message}")
            }
        }
    }

    suspend fun downloadFullQuranWithTafsirs() {
        if (_downloadState.value is OfflineDownloadState.Downloading) return
        withContext(Dispatchers.IO) {
            try {
                _downloadState.value = OfflineDownloadState.Downloading(
                    5, "جارٍ تحميل المصحف بالرسم العثماني...", "Downloading Uthmani Mushaf..."
                )
                val uthmaniJson = fetchJsonString("https://api.alquran.cloud/v1/quran/quran-uthmani")
                    ?: throw IllegalStateException("تعذر الاتصال لتحميل النص القرآني")

                _downloadState.value = OfflineDownloadState.Downloading(
                    26, "جارٍ تحميل التفسير الميسر...", "Downloading Tafsir Al-Muyassar..."
                )
                val muyassarJson = fetchJsonString("https://api.alquran.cloud/v1/quran/ar.muyassar")
                    ?: throw IllegalStateException("تعذر تحميل التفسير الميسر")

                _downloadState.value = OfflineDownloadState.Downloading(
                    48, "جارٍ تحميل التفسير الوسيط لطنطاوي...", "Downloading Tafsir Al-Wasit (Tantawi)..."
                )
                val waseetJson = fetchJsonString("https://api.alquran.cloud/v1/quran/ar.waseet")
                    ?: throw IllegalStateException("تعذر تحميل التفسير الوسيط لطنطاوي")

                _downloadState.value = OfflineDownloadState.Downloading(
                    68, "جارٍ تحميل الترجمة الإنجليزية للمصحف...", "Downloading English Quran (Sahih International)..."
                )
                val englishJson = fetchJsonString("https://api.alquran.cloud/v1/quran/en.sahih")

                _downloadState.value = OfflineDownloadState.Downloading(
                    84, "جارٍ حفظ 604 صفحة محلياً في قاعدة البيانات...", "Saving 604 pages locally..."
                )

                val muyassarMap = parseFullQuranMap(muyassarJson)
                val waseetMap = parseFullQuranMap(waseetJson)
                val englishMap = if (!englishJson.isNullOrBlank()) parseFullQuranMap(englishJson) else emptyMap()
                val starterByKey = QuranStarterData.starterAyahs.associateBy { "${it.surahNumber}:${it.ayahNumber}" }

                val surahsArr = JSONObject(uthmaniJson).getJSONObject("data").getJSONArray("surahs")
                val batch = mutableListOf<AyahEntity>()
                for (sIdx in 0 until surahsArr.length()) {
                    val surahObj = surahsArr.getJSONObject(sIdx)
                    val surahNum = surahObj.getInt("number")
                    val ayahsArr = surahObj.getJSONArray("ayahs")
                    for (aIdx in 0 until ayahsArr.length()) {
                        val aObj = ayahsArr.getJSONObject(aIdx)
                        val ayahNum = aObj.getInt("numberInSurah")
                        val pageNum = aObj.optInt("page", 1).coerceIn(1, 604)
                        val juzNum = aObj.optInt("juz", 1).coerceIn(1, 30)
                        val textUthmani = aObj.getString("text")
                        val key = "$surahNum:$ayahNum"
                        val seed = starterByKey[key]
                        batch.add(
                            AyahEntity(
                                surahNumber = surahNum,
                                ayahNumber = ayahNum,
                                pageNumber = pageNum,
                                juzNumber = juzNum,
                                textUthmani = textUthmani,
                                textSimple = ArabicNormalizer.stripDiacritics(textUthmani),
                                tafsirMuyassar = muyassarMap[key].orEmpty(),
                                tafsirTantawi = waseetMap[key].orEmpty(),
                                textEn = englishMap[key].orEmpty().ifBlank { seed?.textEn.orEmpty() },
                                tafsirMuyassarEn = seed?.tafsirMuyassarEn.orEmpty(),
                                tafsirTantawiEn = seed?.tafsirTantawiEn.orEmpty()
                            )
                        )
                        if (batch.size >= 600) {
                            ayahDao.insertAll(batch.toList())
                            batch.clear()
                        }
                    }
                }
                if (batch.isNotEmpty()) {
                    ayahDao.insertAll(batch)
                }

                _downloadState.value = OfflineDownloadState.Completed
            } catch (e: Exception) {
                Log.e(TAG, "Full Quran download failed", e)
                _downloadState.value = OfflineDownloadState.Error(
                    e.localizedMessage ?: "Download failed. Please check internet connection."
                )
            }
        }
    }

    fun resetDownloadState() {
        _downloadState.value = OfflineDownloadState.Idle
    }

    private fun fetchJsonString(url: String): String? {
        val req = Request.Builder().url(url).build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return resp.body?.string()
        }
    }

    private fun parsePageAyahMap(jsonStr: String?): Map<String, String> {
        if (jsonStr.isNullOrBlank()) return emptyMap()
        return try {
            val ayahs = JSONObject(jsonStr).getJSONObject("data").getJSONArray("ayahs")
            val map = HashMap<String, String>(ayahs.length())
            for (i in 0 until ayahs.length()) {
                val obj = ayahs.getJSONObject(i)
                val s = obj.getJSONObject("surah").getInt("number")
                val a = obj.getInt("numberInSurah")
                map["$s:$a"] = obj.optString("text", "")
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun parseFullQuranMap(jsonStr: String): Map<String, String> {
        val surahsArr = JSONObject(jsonStr).getJSONObject("data").getJSONArray("surahs")
        val map = HashMap<String, String>(6500)
        for (sIdx in 0 until surahsArr.length()) {
            val surahObj = surahsArr.getJSONObject(sIdx)
            val surahNum = surahObj.getInt("number")
            val ayahsArr = surahObj.getJSONArray("ayahs")
            for (aIdx in 0 until ayahsArr.length()) {
                val aObj = ayahsArr.getJSONObject(aIdx)
                val ayahNum = aObj.getInt("numberInSurah")
                map["$surahNum:$ayahNum"] = aObj.optString("text", "")
            }
        }
        return map
    }
}
