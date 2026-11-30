package com.example.data.network

import android.content.Context
import android.util.Log
import com.example.data.model.QuranReciter
import com.example.data.seed.QuranMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

private const val TAG = "RecitationOfflineRepo"
private const val MIN_VALID_AUDIO_BYTES = 512L

data class ReciterStorageStats(
    val reciter: QuranReciter,
    val downloadedAyahCount: Int,
    val totalBytes: Long,
    val perSurahCount: Map<Int, Int>
)

sealed interface RecitationDownloadState {
    data object Idle : RecitationDownloadState
    data class Downloading(
        val reciter: QuranReciter,
        val scopeLabelAr: String,
        val scopeLabelEn: String,
        val completedCount: Int,
        val totalCount: Int
    ) : RecitationDownloadState {
        val progressPercent: Int
            get() = if (totalCount <= 0) 0 else ((completedCount * 100f) / totalCount).toInt().coerceIn(0, 100)
    }
    data class Completed(
        val reciter: QuranReciter,
        val downloadedCount: Int
    ) : RecitationDownloadState
    data class Error(val message: String) : RecitationDownloadState
}

class RecitationOfflineRepository(context: Context) {

    private val appContext = context.applicationContext
    private val rootDir: File by lazy {
        File(appContext.filesDir, "recitations").apply { mkdirs() }
    }

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeDownloadJob: Job? = null
    private val inFlightAyahs = ConcurrentHashMap.newKeySet<String>()

    private val _downloadState = MutableStateFlow<RecitationDownloadState>(RecitationDownloadState.Idle)
    val downloadState: StateFlow<RecitationDownloadState> = _downloadState.asStateFlow()

    private val _storageVersion = MutableStateFlow(0)
    val storageVersion: StateFlow<Int> = _storageVersion.asStateFlow()

    val totalQuranAyahs: Int = QuranMetadata.surahs.sumOf { it.ayahCount }

    private fun reciterDir(reciter: QuranReciter): File =
        File(rootDir, reciter.id).apply { mkdirs() }

    fun ayahFile(reciter: QuranReciter, surah: Int, ayah: Int): File {
        val s3 = surah.toString().padStart(3, '0')
        val a3 = ayah.toString().padStart(3, '0')
        return File(reciterDir(reciter), "$s3$a3.mp3")
    }

    fun cachedFileOrNull(reciter: QuranReciter, surah: Int, ayah: Int): File? {
        val f = ayahFile(reciter, surah, ayah)
        return if (f.exists() && f.length() > MIN_VALID_AUDIO_BYTES) f else null
    }

    fun isAyahDownloaded(reciter: QuranReciter, surah: Int, ayah: Int): Boolean =
        cachedFileOrNull(reciter, surah, ayah) != null

    fun getReciterStats(reciter: QuranReciter): ReciterStorageStats {
        val dir = File(rootDir, reciter.id)
        if (!dir.exists()) {
            return ReciterStorageStats(reciter, 0, 0L, emptyMap())
        }
        val files = dir.listFiles().orEmpty()
        var count = 0
        var bytes = 0L
        val perSurah = HashMap<Int, Int>(114)
        for (file in files) {
            val name = file.name
            if (!name.endsWith(".mp3") || file.length() <= MIN_VALID_AUDIO_BYTES) continue
            val stem = name.removeSuffix(".mp3")
            if (stem.length == 6) {
                val surahNum = stem.substring(0, 3).toIntOrNull()
                if (surahNum != null && surahNum in 1..114) {
                    count++
                    bytes += file.length()
                    perSurah[surahNum] = (perSurah[surahNum] ?: 0) + 1
                }
            }
        }
        return ReciterStorageStats(
            reciter = reciter,
            downloadedAyahCount = count,
            totalBytes = bytes,
            perSurahCount = perSurah
        )
    }

    fun cacheAyahInBackground(reciter: QuranReciter, surah: Int, ayah: Int) {
        if (cachedFileOrNull(reciter, surah, ayah) != null) return
        val key = "${reciter.id}:$surah:$ayah"
        if (!inFlightAyahs.add(key)) return
        repoScope.launch {
            try {
                if (downloadSingleAyah(reciter, surah, ayah)) {
                    _storageVersion.value = _storageVersion.value + 1
                }
            } finally {
                inFlightAyahs.remove(key)
            }
        }
    }

    fun startDownloadAyahs(
        reciter: QuranReciter,
        ayahs: List<Pair<Int, Int>>,
        scopeLabelAr: String,
        scopeLabelEn: String
    ) {
        if (ayahs.isEmpty()) return
        activeDownloadJob?.cancel()
        activeDownloadJob = repoScope.launch {
            val total = ayahs.size
            val doneCounter = AtomicInteger(0)
            val failedCounter = AtomicInteger(0)

            // Count already-cached ayahs first for accurate progress
            val missing = ArrayList<Pair<Int, Int>>(total)
            for ((s, a) in ayahs) {
                if (cachedFileOrNull(reciter, s, a) != null) {
                    doneCounter.incrementAndGet()
                } else {
                    missing.add(s to a)
                }
            }

            if (missing.isEmpty()) {
                _downloadState.value = RecitationDownloadState.Completed(reciter, total)
                _storageVersion.value = _storageVersion.value + 1
                return@launch
            }

            _downloadState.value = RecitationDownloadState.Downloading(
                reciter = reciter,
                scopeLabelAr = scopeLabelAr,
                scopeLabelEn = scopeLabelEn,
                completedCount = doneCounter.get(),
                totalCount = total
            )

            try {
                val semaphore = Semaphore(6)
                coroutineScope {
                    missing.map { (surah, ayah) ->
                        async {
                            semaphore.withPermit {
                                val ok = downloadSingleAyah(reciter, surah, ayah)
                                if (ok) {
                                    val done = doneCounter.incrementAndGet()
                                    if (done % 3 == 0 || done == total) {
                                        _downloadState.value = RecitationDownloadState.Downloading(
                                            reciter = reciter,
                                            scopeLabelAr = scopeLabelAr,
                                            scopeLabelEn = scopeLabelEn,
                                            completedCount = done,
                                            totalCount = total
                                        )
                                    }
                                    if (done % 15 == 0) {
                                        _storageVersion.value = _storageVersion.value + 1
                                    }
                                } else {
                                    failedCounter.incrementAndGet()
                                }
                            }
                        }
                    }.awaitAll()
                }

                _storageVersion.value = _storageVersion.value + 1
                val finalDone = doneCounter.get()
                if (failedCounter.get() > 0 && finalDone == 0) {
                    _downloadState.value = RecitationDownloadState.Error(
                        "تعذر تحميل التلاوة. تأكد من اتصال الإنترنت وحاول مجدداً."
                    )
                } else if (failedCounter.get() > 0) {
                    _downloadState.value = RecitationDownloadState.Error(
                        "تم تحميل $finalDone من $total آية، وتعذر تحميل ${failedCounter.get()} آية. اضغط لإعادة المحاولة."
                    )
                } else {
                    _downloadState.value = RecitationDownloadState.Completed(reciter, finalDone)
                }
            } catch (e: CancellationException) {
                _storageVersion.value = _storageVersion.value + 1
                _downloadState.value = RecitationDownloadState.Idle
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Recitation batch download failed", e)
                _storageVersion.value = _storageVersion.value + 1
                _downloadState.value = RecitationDownloadState.Error(
                    e.localizedMessage ?: "تعذر إكمال تحميل التلاوة."
                )
            }
        }
    }

    fun startDownloadSurah(reciter: QuranReciter, surahNumber: Int) {
        val meta = QuranMetadata.surahByNumber(surahNumber)
        val ayahs = (1..meta.ayahCount).map { meta.number to it }
        startDownloadAyahs(
            reciter = reciter,
            ayahs = ayahs,
            scopeLabelAr = "سورة ${meta.nameAr} — ${reciter.nameAr}",
            scopeLabelEn = "${meta.nameEn} — ${reciter.nameEn}"
        )
    }

    fun startDownloadFullQuran(reciter: QuranReciter) {
        val allAyahs = QuranMetadata.surahs.flatMap { s ->
            (1..s.ayahCount).map { s.number to it }
        }
        startDownloadAyahs(
            reciter = reciter,
            ayahs = allAyahs,
            scopeLabelAr = "القرآن الكريم كاملاً — ${reciter.nameAr}",
            scopeLabelEn = "Full Quran — ${reciter.nameEn}"
        )
    }

    fun cancelActiveDownload() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        _downloadState.value = RecitationDownloadState.Idle
    }

    fun resetDownloadState() {
        if (_downloadState.value !is RecitationDownloadState.Downloading) {
            _downloadState.value = RecitationDownloadState.Idle
        }
    }

    suspend fun deleteReciterDownloads(reciter: QuranReciter) = withContext(Dispatchers.IO) {
        if ((_downloadState.value as? RecitationDownloadState.Downloading)?.reciter == reciter) {
            cancelActiveDownload()
        }
        val dir = File(rootDir, reciter.id)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
        _storageVersion.value = _storageVersion.value + 1
    }

    suspend fun deleteSurahDownloads(reciter: QuranReciter, surahNumber: Int) = withContext(Dispatchers.IO) {
        val dir = File(rootDir, reciter.id)
        if (!dir.exists()) return@withContext
        val prefix = surahNumber.toString().padStart(3, '0')
        dir.listFiles()?.forEach { file ->
            if (file.name.startsWith(prefix)) {
                file.delete()
            }
        }
        _storageVersion.value = _storageVersion.value + 1
    }

    private fun downloadSingleAyah(reciter: QuranReciter, surah: Int, ayah: Int): Boolean {
        val target = ayahFile(reciter, surah, ayah)
        if (target.exists() && target.length() > MIN_VALID_AUDIO_BYTES) return true
        val tmp = File(target.parentFile, "${target.name}.tmp")
        for (url in reciter.ayahCandidateUrls(surah, ayah)) {
            val req = Request.Builder().url(url).build()
            try {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val bytes = resp.body?.bytes() ?: return@use
                    if (bytes.size <= MIN_VALID_AUDIO_BYTES) return@use
                    tmp.writeBytes(bytes)
                    if (tmp.renameTo(target)) {
                        return true
                    } else {
                        target.writeBytes(bytes)
                        tmp.delete()
                        return true
                    }
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                tmp.delete()
            }
        }
        return false
    }
}
