package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "ayahs",
    primaryKeys = ["surahNumber", "ayahNumber"],
    indices = [Index(value = ["pageNumber"]), Index(value = ["juzNumber"])]
)
data class AyahEntity(
    val surahNumber: Int,
    val ayahNumber: Int,
    val pageNumber: Int,
    val juzNumber: Int,
    val textUthmani: String,
    val textSimple: String,
    val tafsirMuyassar: String,
    val tafsirTantawi: String,
    val textEn: String = "",
    val tafsirMuyassarEn: String = "",
    val tafsirTantawiEn: String = ""
)

@Entity(tableName = "bookmarks")
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val surahNumber: Int,
    val surahNameAr: String,
    val surahNameEn: String,
    val ayahNumber: Int,
    val pageNumber: Int,
    val bookmarkType: String, // "reading" or "memorization"
    val previewText: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "scholar_messages")
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val isUser: Boolean,
    val text: String,
    val timestampMillis: Long
)
