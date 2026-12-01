package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AyahDao {
    @Query("SELECT * FROM ayahs WHERE pageNumber = :page ORDER BY surahNumber ASC, ayahNumber ASC")
    fun getAyahsByPage(page: Int): Flow<List<AyahEntity>>

    @Query("SELECT * FROM ayahs WHERE surahNumber = :surahNumber ORDER BY ayahNumber ASC")
    fun getAyahsBySurah(surahNumber: Int): Flow<List<AyahEntity>>

    @Query("SELECT * FROM ayahs WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber LIMIT 1")
    suspend fun getAyah(surahNumber: Int, ayahNumber: Int): AyahEntity?

    @Query("SELECT COUNT(*) FROM ayahs")
    fun observeTotalAyahCount(): Flow<Int>

    @Query("SELECT COUNT(DISTINCT pageNumber) FROM ayahs")
    fun observeCachedPageCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM ayahs")
    suspend fun getTotalAyahCount(): Int

    @Query("SELECT COUNT(*) FROM ayahs WHERE pageNumber = :page")
    suspend fun getPageAyahCount(page: Int): Int

    @Query("SELECT COUNT(*) FROM ayahs WHERE pageNumber = :page AND textEn = ''")
    suspend fun getPageMissingEnglishCount(page: Int): Int

    @Query("SELECT COUNT(*) FROM ayahs WHERE surahNumber = :surahNumber")
    suspend fun getSurahAyahCount(surahNumber: Int): Int

    @Query("SELECT COUNT(*) FROM ayahs WHERE surahNumber = :surahNumber AND textEn = ''")
    suspend fun getSurahMissingEnglishCount(surahNumber: Int): Int

    @Query("UPDATE ayahs SET textEn = :textEn WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber")
    suspend fun updateEnglishText(surahNumber: Int, ayahNumber: Int, textEn: String)

    @Query(
        """
        UPDATE ayahs SET
            textEn = CASE WHEN :textEn != '' THEN :textEn ELSE textEn END,
            tafsirMuyassarEn = CASE WHEN :tafsirMuyassarEn != '' THEN :tafsirMuyassarEn ELSE tafsirMuyassarEn END,
            tafsirTantawiEn = CASE WHEN :tafsirTantawiEn != '' THEN :tafsirTantawiEn ELSE tafsirTantawiEn END
        WHERE surahNumber = :surahNumber AND ayahNumber = :ayahNumber
        """
    )
    suspend fun updateEnglishFields(
        surahNumber: Int,
        ayahNumber: Int,
        textEn: String,
        tafsirMuyassarEn: String,
        tafsirTantawiEn: String
    )

    @Query("SELECT * FROM ayahs WHERE textSimple LIKE '%' || :query || '%' OR textUthmani LIKE '%' || :query || '%' OR LOWER(textEn) LIKE '%' || LOWER(:query) || '%' LIMIT 50")
    suspend fun searchAyahs(query: String): List<AyahEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(ayahs: List<AyahEntity>)
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BookmarkEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface ChatDao {
    @Query("SELECT * FROM scholar_messages ORDER BY timestampMillis ASC")
    fun observeAll(): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: ChatMessageEntity)

    @Query("DELETE FROM scholar_messages")
    suspend fun clearAll()
}
