package com.example.ymsafesch

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** 특정 날짜의 시간대 예외. holiday=true 면 휴일화, false 면 근무일화 */
data class Override(
    val id: Long,
    val date: LocalDate,
    val start: LocalTime,
    val end: LocalTime,   // 이 분(minute)까지 포함. end < start 이면 다음날 end 까지
    val holiday: Boolean,
    val memo: String,
) {
    val overnight: Boolean get() = end.isBefore(start)
    val endText: String get() = (if (overnight) "익일 " else "") + end
}

class HolidayRepo(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("holiday_settings", Context.MODE_PRIVATE)

    /** assets/holidays.json : {"2027-01-01":"신정", ...} (2026~2049) */
    val names: Map<LocalDate, String> =
        JSONObject(ctx.assets.open("holidays.json").bufferedReader().use { it.readText() }).let { j ->
            j.keys().asSequence().associate { LocalDate.parse(it) to j.getString(it) }
        }

    var saturdayOff: Boolean
        get() = prefs.getBoolean("sat", true)
        set(v) = prefs.edit().putBoolean("sat", v).apply()

    /** 스케줄 파일 0x21 레코드의 시작·종료 시각. 기본값은 스쿨존 시간제 속도제한 기준 07:00~21:00(시속 30km) */
    var schedStart: LocalTime
        get() = LocalTime.parse(prefs.getString("schedStart3", "07:00"))
        set(v) = prefs.edit().putString("schedStart3", v.toString()).apply()
    var schedEnd: LocalTime
        get() = LocalTime.parse(prefs.getString("schedEnd3", "21:00"))
        set(v) = prefs.edit().putString("schedEnd3", v.toString()).apply()

    /** 스케줄 파일 헤더의 저속·고속 값 (km/h, 0~255) */
    var speedLow: Int
        get() = prefs.getInt("speedLow", 30)
        set(v) = prefs.edit().putInt("speedLow", v.coerceIn(0, 255)).apply()
    var speedHigh: Int
        get() = prefs.getInt("speedHigh", 50)
        set(v) = prefs.edit().putInt("speedHigh", v.coerceIn(0, 255)).apply()

    fun holidayName(d: LocalDate): String? = names[d]

    /** 예외를 적용하기 전의 기본 휴일 여부 (일요일, 토요일 설정, 공휴일) */
    fun isBaseHoliday(d: LocalDate): Boolean =
        d.dayOfWeek == DayOfWeek.SUNDAY ||
            (saturdayOff && d.dayOfWeek == DayOfWeek.SATURDAY) ||
            d in names

    fun overrides(): List<Override> {
        val a = JSONArray(prefs.getString("ov", "[]"))
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Override(
                o.getLong("id"), LocalDate.parse(o.getString("date")),
                LocalTime.parse(o.getString("start")), LocalTime.parse(o.getString("end")),
                o.getBoolean("holiday"), o.optString("memo"),
            )
        }.sortedWith(compareBy({ it.date }, { it.start }))
    }

    private fun save(list: List<Override>) {
        val a = JSONArray()
        list.forEach {
            a.put(
                JSONObject().put("id", it.id).put("date", it.date.toString())
                    .put("start", it.start.toString()).put("end", it.end.toString())
                    .put("holiday", it.holiday).put("memo", it.memo)
            )
        }
        prefs.edit().putString("ov", a.toString()).apply()
    }

    /** 이 날짜에 걸쳐 있는 예외 (그날 시작 + 전날 시작해 넘어온 것) */
    fun overridesOn(d: LocalDate, list: List<Override> = overrides()) =
        list.filter { it.date == d || (it.date == d.minusDays(1) && it.overnight) }

    fun add(o: Override) = save(overrides() + o)
    /** 하루 단위 지정: 그 날의 기존 예외를 지우고 새로 넣음 */
    fun setDay(o: Override) = save(overrides().filterNot { it.date == o.date } + o)
    fun delete(id: Long) = save(overrides().filterNot { it.id == id })

    /** 그 시각이 저속(30) 운영인지: 그 날 바꾼 내용 → 전날 밤에서 넘어온 저속 시간대 → 평소 운영 순으로 봄 */
    fun isLowSpeed(t: LocalDateTime = LocalDateTime.now()): Boolean {
        fun mins(x: LocalTime) = if (x == LocalTime.of(23, 59)) 1440 else x.hour * 60 + x.minute
        fun inWin(m: Int, s: Int, e: Int) = if (s < e) m in s until e else m >= s || m < e
        val d = t.toLocalDate(); val m = t.hour * 60 + t.minute
        val all = overrides()
        all.filter { it.date == d }.maxByOrNull { it.id }?.let { o ->
            val s = mins(o.start) % 1440; val e = mins(o.end)
            if (!o.holiday) return inWin(m, s, e)                       // 저속 시간대로 바꾼 날
            if ((o.start == LocalTime.MIDNIGHT && o.end == LocalTime.of(23, 59)) || inWin(m, s, e)) return false  // 종일 고속
        }
        all.firstOrNull { it.date == d.minusDays(1) && !it.holiday && it.overnight }?.let { if (m < mins(it.end)) return true }
        return !isBaseHoliday(d) && inWin(m, mins(schedStart) % 1440, mins(schedEnd))
    }

    /** 해당 시각의 최종 휴일 여부. 시간대가 겹치면 나중에 추가한 예외가 우선 */
    fun isHoliday(t: LocalDateTime = LocalDateTime.now()): Boolean {
        val s = t.toLocalTime().toSecondOfDay()
        val d = t.toLocalDate()
        val endS = { o: Override -> o.end.toSecondOfDay() + 60 }
        overrides().filter {
            (it.date == d && s >= it.start.toSecondOfDay() && (it.overnight || s < endS(it))) ||  // 당일 구간
                (it.date == d.minusDays(1) && it.overnight && s < endS(it))                       // 전날에서 넘어온 구간
        }.maxByOrNull { it.id }?.let { return it.holiday }
        return isBaseHoliday(t.toLocalDate())
    }
}
