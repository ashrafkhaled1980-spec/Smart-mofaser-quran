package com.example.util

import android.icu.util.IslamicCalendar
import com.example.data.model.AppLanguage
import com.example.data.model.AsrMadhab
import com.example.data.model.CalculationMethod
import com.example.data.model.CityInfo
import com.example.data.model.PrayerTimeEntry
import com.example.data.model.PrayerTimesResult
import com.example.data.model.PrayerType
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object PrayerTimeCalculator {
    private const val KAABA_LAT = 21.4225
    private const val KAABA_LON = 39.8262

    private fun deg2rad(d: Double): Double = d * PI / 180.0
    private fun rad2deg(r: Double): Double = r * 180.0 / PI

    private fun fixAngle(a: Double): Double {
        var res = a - 360.0 * floor(a / 360.0)
        if (res < 0) res += 360.0
        return res
    }

    private fun fixHour(h: Double): Double {
        var res = h - 24.0 * floor(h / 24.0)
        if (res < 0) res += 24.0
        return res
    }

    private fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(deg2rad(g)) + 0.020 * sin(deg2rad(2 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = rad2deg(atan2(cos(deg2rad(e)) * sin(deg2rad(l)), cos(deg2rad(l)))) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = rad2deg(asin(sin(deg2rad(e)) * sin(deg2rad(l))))
        return decl to eqt
    }

    private fun midDay(jd: Double, longitude: Double, tz: Double): Double {
        val (_, eqt) = sunPosition(jd)
        return fixHour(12.0 - eqt + tz - longitude / 15.0)
    }

    private fun sunAngleTime(
        jd: Double,
        latitude: Double,
        longitude: Double,
        tz: Double,
        angle: Double,
        isMorning: Boolean
    ): Double {
        val (decl, _) = sunPosition(jd)
        val noon = midDay(jd, longitude, tz)
        val num = -sin(deg2rad(angle)) - sin(deg2rad(decl)) * sin(deg2rad(latitude))
        val den = cos(deg2rad(decl)) * cos(deg2rad(latitude))
        val cosH = (num / den).coerceIn(-0.999, 0.999)
        val t = rad2deg(acos(cosH)) / 15.0
        return noon + if (isMorning) -t else t
    }

    private fun asrTime(
        jd: Double,
        latitude: Double,
        longitude: Double,
        tz: Double,
        shadowFactor: Int
    ): Double {
        val (decl, _) = sunPosition(jd)
        val angle = -rad2deg(atan(1.0 / (shadowFactor + tan(deg2rad(kotlin.math.abs(latitude - decl))))))
        return sunAngleTime(jd, latitude, longitude, tz, angle, isMorning = false)
    }

    private fun toHourMin(decimalHour: Double): Pair<Int, Int> {
        val fixed = fixHour(decimalHour + 0.5 / 60.0)
        val h = floor(fixed).toInt().coerceIn(0, 23)
        val m = floor((fixed - h) * 60.0).toInt().coerceIn(0, 59)
        return h to m
    }

    fun cityTimeZone(city: CityInfo): TimeZone {
        val offsetMillis = (city.timezoneOffsetHours * 3_600_000.0).roundToInt()
        return SimpleTimeZone(offsetMillis, "CityTZ_${city.id}")
    }

    fun calculateForDate(
        city: CityInfo,
        method: CalculationMethod,
        madhab: AsrMadhab,
        nowMillis: Long = System.currentTimeMillis()
    ): PrayerTimesResult {
        val cityTz = cityTimeZone(city)
        val cal = Calendar.getInstance(cityTz).apply {
            timeInMillis = nowMillis
        }
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)

        val jd = julianDate(year, month, day) - city.longitude / (15.0 * 24.0)
        val lat = city.latitude
        val lon = city.longitude
        val tz = city.timezoneOffsetHours

        val fajrH = sunAngleTime(jd + 5.0 / 24.0, lat, lon, tz, method.fajrAngle, isMorning = true)
        val sunriseH = sunAngleTime(jd + 6.0 / 24.0, lat, lon, tz, 0.833, isMorning = true)
        val dhuhrH = midDay(jd + 12.0 / 24.0, lon, tz) + 2.0 / 60.0
        val asrH = asrTime(jd + 15.0 / 24.0, lat, lon, tz, madhab.shadowFactor)
        val maghribH = sunAngleTime(jd + 18.0 / 24.0, lat, lon, tz, 0.833, isMorning = false)
        val ishaH = if (method.ishaFixedMinutesAfterMaghrib != null) {
            maghribH + method.ishaFixedMinutesAfterMaghrib / 60.0
        } else {
            sunAngleTime(jd + 19.0 / 24.0, lat, lon, tz, method.ishaAngle ?: 17.5, isMorning = false)
        }

        val rawHours = listOf(
            PrayerType.FAJR to fajrH,
            PrayerType.SUNRISE to sunriseH,
            PrayerType.DHUHR to dhuhrH,
            PrayerType.ASR to asrH,
            PrayerType.MAGHRIB to maghribH,
            PrayerType.ISHA to ishaH
        )

        val entries = rawHours.map { (type, decH) ->
            val (h, m) = toHourMin(decH)
            val entryCal = Calendar.getInstance(cityTz).apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            PrayerTimeEntry(type, h, m, entryCal.timeInMillis)
        }

        val upcoming = entries.firstOrNull { it.epochMillis > nowMillis }
        val nextPrayer: PrayerType
        val nextEpoch: Long
        if (upcoming != null) {
            nextPrayer = upcoming.type
            nextEpoch = upcoming.epochMillis
        } else {
            val tomorrow = Calendar.getInstance(cityTz).apply {
                timeInMillis = entries.first().epochMillis
                add(Calendar.DAY_OF_YEAR, 1)
            }
            nextPrayer = PrayerType.FAJR
            nextEpoch = tomorrow.timeInMillis
        }

        // Islamic Midnight & Last Third of the night (between Maghrib and next Fajr)
        val nightDurationHours = fixHour((fajrH + 24.0) - maghribH)
        val midnightDec = fixHour(maghribH + nightDurationHours / 2.0)
        val lastThirdDec = fixHour(maghribH + nightDurationHours * (2.0 / 3.0))
        val (midH, midM) = toHourMin(midnightDec)
        val (lastH, lastM) = toHourMin(lastThirdDec)

        return PrayerTimesResult(
            entries = entries,
            nextPrayer = nextPrayer,
            nextPrayerEpochMillis = nextEpoch,
            qiblaDegrees = calculateQiblaBearing(lat, lon),
            midnightHour = midH,
            midnightMinute = midM,
            lastThirdHour = lastH,
            lastThirdMinute = lastM
        )
    }

    fun calculateQiblaBearing(lat: Double, lon: Double): Double {
        val phi1 = deg2rad(lat)
        val phi2 = deg2rad(KAABA_LAT)
        val dLambda = deg2rad(KAABA_LON - lon)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return fixAngle(rad2deg(atan2(y, x)))
    }

    fun calculateDistanceToKaabaKm(lat: Double, lon: Double): Int {
        val r = 6371.0
        val dLat = deg2rad(KAABA_LAT - lat)
        val dLon = deg2rad(KAABA_LON - lon)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(deg2rad(lat)) * cos(deg2rad(KAABA_LAT)) *
            sin(dLon / 2) * sin(dLon / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (r * c).roundToInt()
    }

    fun formatTime(hour: Int, minute: Int, language: AppLanguage): String {
        val period = if (language == AppLanguage.AR) {
            if (hour < 12) "ص" else "م"
        } else {
            if (hour < 12) "AM" else "PM"
        }
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        val formatted = String.format(Locale.US, "%d:%02d %s", h12, minute, period)
        return formatted
    }

    fun formatCountdown(millisRemaining: Long): String {
        val totalSeconds = (millisRemaining.coerceAtLeast(0L) / 1000L)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun formatCurrentCityTime(
        city: CityInfo,
        language: AppLanguage,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val cal = Calendar.getInstance(cityTimeZone(city)).apply {
            timeInMillis = nowMillis
        }
        return formatTime(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), language)
    }

    fun formatHijriDate(
        language: AppLanguage,
        nowMillis: Long = System.currentTimeMillis(),
        city: CityInfo? = null
    ): String {
        val calTz = city?.let { cityTimeZone(it) } ?: TimeZone.getDefault()
        val offsetMins = calTz.rawOffset / 60_000
        val sign = if (offsetMins >= 0) "+" else "-"
        val absMins = kotlin.math.abs(offsetMins)
        val gmtId = String.format(Locale.US, "GMT%s%02d:%02d", sign, absMins / 60, absMins % 60)
        val islamicCal = IslamicCalendar().apply {
            timeZone = android.icu.util.TimeZone.getTimeZone(gmtId)
            timeInMillis = nowMillis
        }
        val day = islamicCal.get(IslamicCalendar.DAY_OF_MONTH)
        val monthIdx = islamicCal.get(IslamicCalendar.MONTH)
        val year = islamicCal.get(IslamicCalendar.YEAR)
        val monthsAr = arrayOf(
            "محرم", "صفر", "ربيع الأول", "ربيع الآخر",
            "جمادى الأولى", "جمادى الآخرة", "رجب", "شعبان",
            "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
        )
        val monthsEn = arrayOf(
            "Muharram", "Safar", "Rabi' I", "Rabi' II",
            "Jumada I", "Jumada II", "Rajab", "Sha'ban",
            "Ramadan", "Shawwal", "Dhu al-Qi'dah", "Dhu al-Hijjah"
        )
        val monthName = if (language == AppLanguage.AR) {
            monthsAr.getOrElse(monthIdx) { "" }
        } else {
            monthsEn.getOrElse(monthIdx) { "" }
        }
        return if (language == AppLanguage.AR) {
            "$day $monthName $year هـ"
        } else {
            "$day $monthName $year AH"
        }
    }

    fun formatGregorianDate(
        language: AppLanguage,
        nowMillis: Long = System.currentTimeMillis(),
        city: CityInfo? = null
    ): String {
        val calTz = city?.let { cityTimeZone(it) } ?: TimeZone.getDefault()
        val fmt = if (language == AppLanguage.AR) {
            SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar"))
        } else {
            SimpleDateFormat("EEE, d MMM yyyy", Locale.ENGLISH)
        }
        fmt.timeZone = calTz
        return fmt.format(Date(nowMillis))
    }
}
